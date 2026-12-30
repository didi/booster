package com.didiglobal.booster.transform.util

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.JarInputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class StreamedManifestTest {

    @Test
    fun `refresh mixed class digests even when the manifest follows the class`() {
        val name = "demo/Example.class"
        val bytes = byteArrayOf(1, 2)
        val algorithms = listOf("SHA1", "SHA-256", "SHA-384", "SHA-512")
        fun digest(algorithm: String, data: ByteArray) =
                Base64.getEncoder().encodeToString(MessageDigest.getInstance(algorithm).digest(data))

        val manifest = Manifest().apply {
            mainAttributes.putValue("Manifest-Version", "1.0")
            entries[name] = Attributes().apply {
                putValue("X-Source", "demo")
                algorithms.forEach { putValue("$it-Digest", digest(it, bytes)) }
            }
        }
        val source = ByteArrayOutputStream()
        ZipOutputStream(source).use { zip ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(JarFile.MANIFEST_NAME))
            manifest.write(zip)
        }
        val result = ByteArrayOutputStream()
        ZipInputStream(source.toByteArray().inputStream()).use { zip ->
            zip.transform(result) { it + 3.toByte() }
        }
        JarInputStream(result.toByteArray().inputStream()).use { jar ->
            val attrs = assertNotNull(jar.manifest).getAttributes(name)
            assertEquals("demo", attrs.getValue("X-Source"))
            assertEquals(name, jar.nextJarEntry.name)
            val transformed = jar.readBytes()
            assertEquals(listOf<Byte>(1, 2, 3), transformed.toList())
            algorithms.forEach { assertEquals(digest(it, transformed), attrs.getValue("$it-Digest")) }
            assertEquals(null, jar.nextJarEntry)
        }
    }
}
