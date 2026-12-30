package com.didiglobal.booster.transform.util

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ExecutionException
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarInputStream
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame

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
            }
            assertEquals(files.keys, names)
        }
    }

    @Test
    fun `input verification failures are preserved`() {
        val source = folder.newFile("invalid.jar")
        JarOutputStream(source.outputStream()).use { jar ->
            jar.putNextEntry(JarEntry("Example.class"))
            jar.write(1)
        }
        val failure = SecurityException("Digest error")
        val input = object : JarFile(source) {
            override fun getInputStream(entry: ZipEntry): InputStream = object : InputStream() {
                override fun read(): Int = throw failure
            }
        }
        val error = assertFailsWith<ExecutionException> {
            input.use { it.transform(ByteArrayOutputStream()) }
        }
        assertSame(failure, error.cause?.cause)
    }

    private fun digest(bytes: ByteArray) =
            Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
}
