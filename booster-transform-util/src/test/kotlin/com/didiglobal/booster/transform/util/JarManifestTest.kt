package com.didiglobal.booster.transform.util

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ExecutionException
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarInputStream
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JarManifestTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `class digests describe transformed bytes and other manifest attributes survive`() {
        val source = folder.newFile("source.jar")
        val result = folder.newFile("result.jar")
        val files = (1..32).associate { "pkg/C$it.class" to byteArrayOf(it.toByte()) } +
                ("config.properties" to "enabled=true".toByteArray())
        val manifest = Manifest().apply {
            mainAttributes.putValue("Manifest-Version", "1.0")
            mainAttributes.putValue("Automatic-Module-Name", "example")
            files.forEach { (name, bytes) ->
                entries[name] = Attributes().apply {
                    putValue("SHA-256-Digest", digest(bytes))
                    putValue("SHA1-Digest", digest(bytes, "SHA-1"))
                    putValue("SHA-384-Digest", digest(bytes, "SHA-384"))
                    putValue("X-Source", name)
                }
            }
        }
        JarOutputStream(source.outputStream(), manifest).use { jar ->
            files.forEach { (name, bytes) ->
                jar.putNextEntry(JarEntry(name))
                jar.write(bytes)
                jar.closeEntry()
            }
        }
        source.transform(result) { it + 42.toByte() }

        JarInputStream(result.inputStream()).use { jar ->
            val output = assertNotNull(jar.manifest)
            assertEquals("example", output.mainAttributes.getValue("Automatic-Module-Name"))
            val names = mutableSetOf<String>()
            while (true) {
                val name = jar.nextJarEntry?.name ?: break
                names.add(name)
                val attributes = output.getAttributes(name)
                val bytes = jar.readBytes()
                val input = files.getValue(name)
                assertEquals((if (name.endsWith(".class")) input + 42.toByte() else input).toList(), bytes.toList())
                assertEquals(name, attributes.getValue("X-Source"))
                assertEquals(digest(bytes), attributes.getValue("SHA-256-Digest"), name)
                assertEquals(digest(bytes, "SHA-1"), attributes.getValue("SHA1-Digest"), name)
                assertEquals(digest(bytes, "SHA-384"), attributes.getValue("SHA-384-Digest"), name)
            }
            assertEquals(files.keys, names)
        }
    }

    @Test
    fun `signed input is verified before publishing the new manifest or classes`() {
        val source = folder.newFile("source.jar")
        JarOutputStream(source.outputStream()).use { jar ->
            jar.putNextEntry(JarEntry("Example.class"))
            jar.write(1)
        }
        val store = File(folder.root, "test.p12").absolutePath
        val password = java.util.UUID.randomUUID().toString()
        jdkTool("keytool", "-genkeypair", "-alias", "test", "-keyalg", "RSA", "-dname", "CN=Test",
                "-storetype", "PKCS12", "-keystore", store, "-storepass", password)
        jdkTool("jarsigner", "-keystore", store, "-storepass", password, "-digestalg", "SHA-512",
                source.absolutePath, "test")

        val verified = folder.newFile("verified.jar")
        source.transform(verified) { it + 2.toByte() }
        JarFile(verified).use { jar ->
            assertEquals(digest(byteArrayOf(1, 2), "SHA-512"),
                    jar.manifest.getAttributes("Example.class").getValue("SHA-512-Digest"))
        }

        // Make a negative test fixture with a mismatched payload under the test signature.
        val invalid = folder.newFile("invalid.jar")
        JarFile(source).use { signed ->
            JarOutputStream(invalid.outputStream()).use { jar ->
                signed.entries().asSequence().forEach { entry ->
                    jar.putNextEntry(JarEntry(entry.name))
                    signed.getInputStream(entry).use { it.copyTo(jar) }
                    if (entry.name == "Example.class") {
                        assertNotNull(entry.codeSigners)
                        jar.write(42)
                    }
                    jar.closeEntry()
                }
            }
        }
        val result = ByteArrayOutputStream()
        val error = assertFailsWith<ExecutionException> {
            JarFile(invalid).use { it.transform(result) }
        }
        assertTrue(error.cause?.cause is SecurityException, error.toString())
        JarInputStream(result.toByteArray().inputStream()).use { jar ->
            assertEquals(null, jar.manifest)
            assertEquals(null, jar.nextJarEntry)
        }
    }

    private fun jdkTool(tool: String, vararg args: String) {
        val executable = if (File.separatorChar == '\\') "$tool.exe" else tool
        val path = File(System.getProperty("java.home"), "bin/$executable")
        val process = ProcessBuilder(path.absolutePath, *args).redirectErrorStream(true).start()
        val log = process.inputStream.bufferedReader().use { it.readText() }
        assertEquals(0, process.waitFor(), log)
    }

    private fun digest(bytes: ByteArray, algorithm: String = "SHA-256") =
            Base64.getEncoder().encodeToString(MessageDigest.getInstance(algorithm).digest(bytes))
}
