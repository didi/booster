package com.didiglobal.booster.task.so

import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry

private const val PAGE_SIZE = 16 * 1024
private const val PT_LOAD = 1
private const val PT_GNU_RELRO = 0x6474e552
private const val PF_W = 2
private val NATIVE_LIBRARY = Regex("lib/(arm64-v8a|x86_64)/[^/]+\\.so")

internal data class LibraryAlignment(val path: String, val problems: List<String>)

internal fun inspectSharedLibraries(apk: File): List<LibraryAlignment> = ZipFile(apk).use { zip ->
    zip.entries.asSequence().filter { NATIVE_LIBRARY.matches(it.name) }.map { entry ->
        val problems = mutableListOf<String>()
        try {
            DataInputStream(zip.getInputStream(entry)).use {
                it.checkElfAlignment(entry.size, problems)
            }
        } catch (e: IOException) {
            problems += "Cannot read ELF headers (${e.message ?: e.javaClass.simpleName})"
        }
        // Compressed libraries are extracted before loading. Their ELF headers still matter.
        if (entry.method == ZipEntry.STORED && entry.dataOffset % PAGE_SIZE != 0L) {
            problems += "ZIP data offset ${entry.dataOffset} is not 16 KB aligned. Update the APK packaging."
        }
        LibraryAlignment(entry.name, problems)
    }.toList()
}

private data class Segment(val start: Long, val end: Long)

private fun DataInputStream.checkElfAlignment(size: Long, problems: MutableList<String>) {
    // Both supported Android ABIs use little-endian ELF64. Read only the program header table.
    val header = readHeader(64)
    if (header.getInt(0) != 0x464c457f || header.get(4).toInt() != 2 || header.get(5).toInt() != 1) {
        throw IOException("expected little-endian ELF64")
    }
    val table = header.getLong(32)
    val stride = header.getShort(54).toInt() and 0xffff
    val count = header.getShort(56).toInt() and 0xffff
    if (table < 64 || stride != 56 || count !in 1..0xfffe || table > size - stride * count) {
        throw IOException("invalid ELF64 program header table")
    }
    skipNBytes(table - 64)
    val writable = mutableListOf<Segment>()
    val relro = mutableListOf<Segment>()
    var loads = 0
    repeat(count) { index ->
        val program = readHeader(stride)
        val type = program.getInt(0)
        if (type != PT_LOAD && type != PT_GNU_RELRO) return@repeat
        val start = program.getLong(16)
        val length = program.getLong(40)
        if (start < 0 || length < 0 || start > Long.MAX_VALUE - length) {
            throw IOException("invalid ELF segment range")
        }
        val segment = Segment(start, start + length)
        if (type == PT_GNU_RELRO) {
            relro += segment
        } else {
            loads++
            if (program.getInt(4) and PF_W != 0) writable += segment
            val offset = program.getLong(8)
            val alignment = program.getLong(48)
            if (alignment < PAGE_SIZE || alignment.countOneBits() != 1 || offset % PAGE_SIZE != start % PAGE_SIZE) {
                problems += "ELF PT_LOAD #$index cannot map on 16 KB pages (p_align=$alignment, p_offset=$offset, p_vaddr=$start). Rebuild or update the library."
            }
        }
    }
    if (loads == 0) throw IOException("no ELF PT_LOAD segments")
    // Rounding a RELRO end up to a page boundary can protect following writable data.
    for (range in relro) {
        if (range.end % PAGE_SIZE != 0L && writable.any { it.start <= range.start && range.end < it.end }) {
            problems += "ELF GNU_RELRO ends at ${range.end} before writable data on the same 16 KB page. Rebuild or update the library."
        }
    }
}

private fun DataInputStream.readHeader(size: Int): ByteBuffer =
    ByteBuffer.wrap(ByteArray(size).also { readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)
