package com.didiglobal.booster.transform.util

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class StreamedJarTest {

    @Test
    fun `classes after signature entries survive a streamed jar transform`() {
        val source = ByteArrayOutputStream()
        ZipOutputStream(source).use { zip ->
            listOf(
                "META-INF/MANIFEST.MF" to "Manifest-Version: 1.0\r\n\r\n",
                "META-INF/CERT.SF" to "signature",
                "META-INF/CERT.RSA" to "block",
                "demo/MessageProvider.class" to "provider",
                "META-INF/services/demo.Service" to "demo.MessageProvider",
                "META-INF/OTHER.EC" to "another block",
                "demo/Last.class" to "last"
            ).forEach { (name, contents) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(contents.toByteArray())
            }
        }
        val output = ByteArrayOutputStream()
        ZipInputStream(source.toByteArray().inputStream()).use { zip ->
            zip.transform(output) { bytes -> bytes + '!'.code.toByte() }
        }
        val result = ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
        }
        assertEquals(
            mapOf(
                "META-INF/MANIFEST.MF" to "Manifest-Version: 1.0\r\n\r\n",
                "demo/MessageProvider.class" to "provider!",
                "META-INF/services/demo.Service" to "demo.MessageProvider",
                "demo/Last.class" to "last!"
            ),
            result
        )
    }

}
