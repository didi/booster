package com.didiglobal.booster.task.artifact

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.util.zip.ZipEntry

internal fun auditResources(apk: File): ResourceAudit = ZipFile(apk).use { zip ->
    val table = zip.getEntry("resources.arsc")
    val status = when {
        table == null -> "missing"
        table.method != ZipEntry.STORED -> "compressed"
        table.dataOffset % 4 != 0L -> "uncompressed, misaligned at byte ${table.dataOffset}"
        else -> "uncompressed, 4-byte aligned"
    }

    val entries = zip.entries.asSequence().filter {
        !it.isDirectory && (it.name.startsWith("res/") || it.name.startsWith("assets/"))
    }.sortedBy { it.name }.toList()

    val duplicates = entries.groupBy { it.size to it.crc }.values.filter { it.size > 1 }.flatMap { candidates ->
        val groups = mutableListOf<MutableList<ZipArchiveEntry>>()
        candidates.forEach { entry ->
            val group = groups.find { zip.sameContents(it.first(), entry) }
            if (group == null) groups.add(mutableListOf(entry)) else group.add(entry)
        }
        groups.filter { it.size > 1 }
    }

    ResourceAudit(status, entries, duplicates)
}

private fun ZipFile.sameContents(first: ZipArchiveEntry, second: ZipArchiveEntry): Boolean {
    getInputStream(first).use { left ->
        getInputStream(second).use { right ->
            val a = ByteArray(DEFAULT_BUFFER_SIZE)
            val b = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = left.readNBytes(a, 0, a.size)
                if (count != right.readNBytes(b, 0, b.size) || !a.contentEquals(b)) return false
                if (count < a.size) return true
            }
        }
    }
}

private val drawable = Regex("""res/(drawable(?:-[^/]+)?)/([a-z][a-z0-9_]*)\.(.+)""")
private val bitmaps = setOf("png", "webp", "jpg", "jpeg")

internal class ResourceAudit(
    private val tableStatus: String,
    private val entries: List<ZipArchiveEntry>,
    private val duplicates: List<List<ZipArchiveEntry>>
) {

    fun report() = buildString {
        appendLine("resources.arsc — $tableStatus")
        val copies = duplicates.flatMap { it.drop(1) }
        appendLine("${duplicates.size} groups of identical files, ${copies.size} extra copies")
        appendLine("Extra payload in bytes — ${copies.sumOf { it.size }} unpacked, ${copies.sumOf { it.compressedSize }} packaged")
        duplicates.forEach { group ->
            appendLine("Identical contents (${group.first().size} bytes)")
            group.forEach { appendLine("    ${it.name}") }
        }
    }

    fun aliasesXml() = buildString {
        appendLine("<resources>")
        // Use the same identity only for byte-for-byte matches. Unique configurations must
        // participate too, otherwise a partial match could discard a density or night mode.
        val identities = duplicates.flatMap { group -> group.map { it.name to group.first().name } }.toMap()
        val names = entries.mapNotNull { drawable.matchEntire(it.name) }.groupBy { it.groupValues[2] }
        val compatible = names.filterValues { files -> files.all { it.groupValues[3] in bitmaps } }
        val groups = compatible.keys.groupBy { name ->
            compatible.getValue(name).associate { file ->
                val (folder, _, extension) = file.destructured
                (folder to extension) to (identities[file.value] ?: file.value)
            }
        }
        groups.values.forEach { group ->
            val sorted = group.sorted()
            val target = sorted.first()
            sorted.drop(1).forEach { alias ->
                appendLine("""    <item type="drawable" name="$alias">@drawable/$target</item>""")
            }
        }
        appendLine("</resources>")
    }

}
