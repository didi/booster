package com.didiglobal.booster.gradle

import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.gradle.testfixtures.ProjectBuilder
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoosterTransformCompressionTest {

    @Test
    fun `classes stored without compression are deflated in the merged jar`() {
        val task = ProjectBuilder.builder().build().tasks.create("merge", BoosterTransformTask::class.java)
        val original = ByteArray(64 * 1024) { it.toByte() }
        val input = ByteArrayOutputStream()
        ZipOutputStream(input).use { zip ->
            zip.putNextEntry(ZipEntry("lib/Example.class").apply {
                method = ZipEntry.STORED
                size = original.size.toLong()
                crc = CRC32().apply { update(original) }.value
            })
            zip.write(original)
        }

        val transformed = original + 42.toByte()
        val creator = ParallelScatterZipCreator()
        val output = ByteArrayOutputStream()
        ZipInputStream(input.toByteArray().inputStream()).use { zip ->
            with(task) { zip.transform(creator) { transformed } }
        }
        JarArchiveOutputStream(output).use(creator::writeTo)

        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            val entry = zip.nextEntry
            assertEquals("lib/Example.class", entry.name)
            assertContentEquals(transformed, zip.readBytes())
            assertEquals(ZipEntry.DEFLATED, entry.method)
            assertTrue(output.size() < original.size)
        }
    }

}
