package com.didiglobal.booster.gradle

import com.google.common.primitives.UnsignedBytes
import org.apache.commons.compress.archivers.jar.JarArchiveEntry
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import java.util.zip.ZipEntry

private const val LEGACY = "META-INF/proguard/"
private const val TOOLS = "META-INF/com.android.tools/"

internal fun String.isConsumerRule() = startsWith(LEGACY) || startsWith(TOOLS)

internal data class ConsumerRule(val path: String, val bytes: ByteArray)

/** Each input archive (or classes directory) has its own R8 fallback policy. */
internal class ConsumerRules {
    private val inputs = mutableListOf<List<ConsumerRule>>()

    @Synchronized
    fun add(rules: List<ConsumerRule>) {
        if (rules.isNotEmpty()) inputs.add(rules)
    }

    // Called once, after the input workers have joined.
    fun writeTo(creator: ParallelScatterZipCreator) {
        val rules = inputs.flatten().toMutableList()
        // A matching targeted rule disables *all* legacy rules in the output archive.
        // Promote each input's legacy rules only where that input has no matching target.
        if (rules.any { target(it.path) != null }) {
            for (input in inputs) {
                val legacy = input.filter { it.path.startsWith(LEGACY) }
                if (legacy.isEmpty()) continue
                for (gap in gaps(input.mapNotNull { target(it.path) })) {
                    for (rule in legacy) {
                        rules.add(ConsumerRule(gap.directory + rule.path.removePrefix(LEGACY), rule.bytes))
                    }
                }
            }
        }

        // Reserve original names before assigning suffixes, including paths like "x-1.pro".
        val reserved = rules.mapTo(mutableSetOf()) { it.path }
        val nextSuffix = mutableMapOf<String, Int>()
        val byBytes = UnsignedBytes.lexicographicalComparator()
        rules.sortWith(compareBy<ConsumerRule> { it.path }.thenComparator { a, b -> byBytes.compare(a.bytes, b.bytes) })
        for ((path, bytes) in rules) {
            var name = path
            if (path in nextSuffix) {
                var index = nextSuffix.getValue(path)
                val dot = path.lastIndexOf('.').takeIf { it > path.lastIndexOf('/') } ?: path.length
                do {
                    name = path.substring(0, dot) + "-" + index++ + path.substring(dot)
                } while (!reserved.add(name))
                nextSuffix[path] = index
            } else {
                nextSuffix[path] = 1
            }
            val entry = JarArchiveEntry(name).apply {
                method = ZipEntry.DEFLATED
                time = 0L
            }
            creator.addArchiveEntry(entry) { bytes.inputStream() }
        }
    }
}

private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
    override fun toString() = "$major.$minor.$patch"
}

private data class Target(val from: Version?, val until: Version?) {
    val directory get() = buildString {
        append(TOOLS).append("r8")
        if (from != null) append("-from-").append(from)
        if (until != null) append("-upto-").append(until)
        append('/')
    }
}

private const val VERSION = """(\d+\.\d+\.\d+)"""
// R8 compares the numeric components and tolerates version qualifiers such as "-dev".
private val TARGET = Regex("r8(?:-from-$VERSION)?(?:-upto-$VERSION)?(?:-.*)?")

private fun target(path: String): Target? {
    if (!path.startsWith(TOOLS)) return null
    val directory = path.removePrefix(TOOLS).substringBefore('/', "")
    val match = TARGET.matchEntire(directory) ?: return null
    fun version(text: String): Version? {
        val (major, minor, patch) = text.split('.').map { it.toIntOrNull() ?: return null }
        return Version(major, minor, patch)
    }
    if (directory != "r8" && match.groups[1] == null && match.groups[2] == null) return null
    val from = match.groups[1]?.let { version(it.value) ?: return null }
    val until = match.groups[2]?.let { version(it.value) ?: return null }
    if (from != null && until != null && from >= until) return null
    return Target(from, until)
}

/** Complement of the union of half-open [from, until) intervals. Null endpoints are unbounded. */
private fun gaps(targets: List<Target>): List<Target> {
    val result = mutableListOf<Target>()
    var start: Version? = null
    for ((from, until) in targets.sortedBy { it.from }) {
        if (from != null && (start == null || start < from)) result.add(Target(start, from))
        if (until == null) return result
        if (start == null || start < until) start = until
    }
    result.add(Target(start, null))
    return result
}
