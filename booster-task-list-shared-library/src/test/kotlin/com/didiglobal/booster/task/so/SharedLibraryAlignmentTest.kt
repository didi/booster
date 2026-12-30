package com.didiglobal.booster.task.so

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedLibraryAlignmentTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `compressed libraries still require every ELF load segment to be aligned`() {
        val results = inspect {
            library("lib/arm64-v8a/libbad.so", elf(secondAlignment = 4096))
            library("lib/x86_64/libgood.so", elf(secondAlignment = 65536))
        }
        assertEquals(2, results.size)
        assertTrue(results.first().problems.single().contains("PT_LOAD #1"))
        assertTrue(results.last().problems.isEmpty())
    }

    @Test
    fun `stored libraries require aligned ZIP data independently of ELF alignment`() {
        val results = inspect {
            library("lib/arm64-v8a/libbad.so", elf(), zipAlignment = 4096)
            library("lib/arm64-v8a/libgood.so", elf(), zipAlignment = 16384)
        }
        assertTrue(results.first().problems.single().contains("ZIP data offset 4096"))
        assertTrue(results.last().problems.isEmpty())
    }

    @Test
    fun `ELF file and virtual addresses must agree within a page`() {
        val bytes = elf()
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(64 + 56 + 8, 4096)
        val result = inspect { library("lib/arm64-v8a/libdemo.so", bytes) }
        assertTrue(result.single().problems.single().contains("PT_LOAD #1"))
    }

    @Test
    fun `a partial RELRO page must not include subsequent writable data`() {
        val results = inspect {
            library("lib/arm64-v8a/libpartial.so", elf(relroSize = 4096))
            library("lib/arm64-v8a/libwhole.so", elf(relroSize = 8192))
        }
        assertTrue(results.first().problems.single().contains("GNU_RELRO"))
        assertTrue(results.last().problems.isEmpty())
    }

    @Test
    fun `unreadable headers are reported without treating assets or 32 bit libraries as targets`() {
        val results = inspect {
            library("lib/armeabi-v7a/liblegacy.so", byteArrayOf())
            library("assets/libdemo.so", byteArrayOf())
            library("lib/x86_64/libtruncated.so", elf().copyOf(65))
            library("lib/arm64-v8a/libinvalid.so", ByteArray(64))
        }
        assertEquals(2, results.size)
        assertTrue(results.all { it.problems.single().contains("Cannot read ELF") })
    }

    private fun inspect(write: ZipArchiveOutputStream.() -> Unit): List<LibraryAlignment> {
        val file = folder.newFile("app.apk")
        ZipArchiveOutputStream(file).use(write)
        return inspectSharedLibraries(file)
    }

    private fun ZipArchiveOutputStream.library(path: String, bytes: ByteArray, zipAlignment: Int? = null) {
        putArchiveEntry(ZipArchiveEntry(path).apply {
            method = if (zipAlignment == null) ZipEntry.DEFLATED else ZipEntry.STORED
            zipAlignment?.let { setAlignment(it) }
        })
        write(bytes)
        closeArchiveEntry()
    }

    private fun elf(secondAlignment: Long = 16384, relroSize: Long = 8192): ByteArray {
        val bytes = ByteBuffer.allocate(64 + 3 * 56).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(0, 0x464c457f).put(4, 2).put(5, 1)
        bytes.putLong(32, 64).putShort(54, 56).putShort(56, 3)
        val first = 64
        val second = first + 56
        val relro = second + 56
        bytes.putInt(first, 1).putLong(first + 48, 16384)
        bytes.putInt(second, 1).putInt(second + 4, 6).putLong(second + 16, 65536)
        bytes.putLong(second + 40, 8192).putLong(second + 48, secondAlignment)
        bytes.putInt(relro, 0x6474e552).putLong(relro + 16, 65536).putLong(relro + 40, relroSize)
        return bytes.array()
    }

}
