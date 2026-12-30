package com.didiglobal.booster.gradle

import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConsumerRulesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `keeps rules from both jars and class directories without visiting them as bytecode`() {
        val path = "META-INF/proguard/library.pro"
        val jar = temp.newFile("library.jar")
        ZipOutputStream(jar.outputStream()).use { zip ->
            fun entry(name: String, contents: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(contents.toByteArray())
            }
            entry("lib/Api.class", "class")
            entry(path, "-keep class lib.Api")
            entry("META-INF/MANIFEST.MF", "Manifest-Version: 1.0")
            entry("assets/message.txt", "resource")
        }
        val directory = temp.newFolder("classes")
        directory.resolve(path).apply {
            parentFile.mkdirs()
            writeText("-keep class app.Api")
        }
        val task = ProjectBuilder.builder().build().tasks.create("merge", BoosterTransformTask::class.java)
        val creator = ParallelScatterZipCreator()
        with(task) {
            for (input in listOf(jar, directory)) {
                input.transform("", creator) { bytes ->
                    check(String(bytes) == "class")
                    "transformed".toByteArray()
                }
            }
            writeConsumerRules(creator)
        }

        val output = temp.newFile("merged.jar")
        JarArchiveOutputStream(output.outputStream()).use(creator::writeTo)
        ZipFile(output).use { zip ->
            val files = zip.entries().asSequence().filterNot { it.isDirectory }.associate { entry ->
                entry.name to zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
            assertEquals("transformed", files["lib/Api.class"])
            assertEquals(setOf("-keep class lib.Api", "-keep class app.Api"),
                    files.filterKeys { it.startsWith("META-INF/proguard/") && it.endsWith(".pro") }.values.toSet())
            assertEquals(3, files.size)
        }
    }

    @Test
    fun `targeted rules do not suppress another input's legacy fallback`() {
        val legacy = "META-INF/proguard/library.pro"
        val tools = "META-INF/com.android.tools"
        val first = temp.newFolder("first")
        first.rule(legacy, "legacy-first")
        first.rule("$tools/r8-from-8.0.0/rules.txt", "targeted-first")
        first.rule("$tools/other/metadata", "metadata")
        val second = temp.newFile("second.jar")
        ZipOutputStream(second.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(legacy))
            zip.write("legacy-second".toByteArray())
        }
        val forward = merge(first, second)
        val reverse = merge(second, first)
        assertTrue(forward.contentEquals(reverse), "Rule output depends on input arrival order")
        val rules = contents(forward)
        assertEquals("targeted-first", rules["$tools/r8-from-8.0.0/rules.txt"])
        assertEquals("metadata", rules["$tools/other/metadata"])
        assertEquals("legacy-second", rules["$tools/r8/library.pro"])
        assertEquals("legacy-first", rules["$tools/r8-upto-8.0.0/library.pro"])
        assertEquals("legacy-first", rules[legacy])
        assertEquals("legacy-second", rules["META-INF/proguard/library-1.pro"])
        assertEquals(6, rules.size)
    }

    @Test
    fun `overlapping ranges and unbounded endpoints leave only the missing version interval`() {
        val tools = "META-INF/com.android.tools"
        val folder = temp.newFolder("ranges")
        folder.rule("META-INF/proguard/old.pro", "old")
        folder.rule("$tools/r8-upto-8.2.0/lower", "low")
        folder.rule("$tools/r8-from-8.1.0-upto-8.10.0/middle", "mid")
        folder.rule("$tools/r8-from-9.0.0/upper", "high")
        val peer = temp.newFolder("unbounded")
        peer.rule("$tools/r8/all", "all")
        peer.rule("META-INF/proguard/peer.pro", "peer")
        val result = contents(merge(folder, peer))
        assertEquals("old", result["$tools/r8-from-8.10.0-upto-9.0.0/old.pro"])
        assertEquals(7, result.size)
    }

    @Test
    fun `qualified versions and extensionless files preserve peers and reserve existing names`() {
        val tools = "META-INF/com.android.tools"
        val legacy = "META-INF/proguard/nested"
        val first = temp.newFolder("qualified")
        first.rule("$tools/r8-from-8.0.0-dev/keep", "target")
        first.rule("$legacy/keep", "legacy")
        val second = temp.newFolder("legacy")
        second.rule("$legacy/keep", "peer")
        second.rule("$legacy/keep-1", "reserved")
        val result = contents(merge(second, first))
        assertEquals("legacy", result["$tools/r8-upto-8.0.0/nested/keep"])
        assertEquals("peer", result["$tools/r8/nested/keep"])
        assertEquals("reserved", result["$legacy/keep-1"])
        assertEquals("peer", result["$legacy/keep-2"])
        assertEquals(7, result.size)
    }

    private fun File.rule(name: String, contents: String) {
        resolve(name).apply {
            parentFile.mkdirs()
            writeText(contents)
        }
    }

    private fun merge(vararg inputs: File): ByteArray {
        val task = ProjectBuilder.builder().build().tasks.create("merge", BoosterTransformTask::class.java)
        val output = ByteArrayOutputStream()
        val creator = ParallelScatterZipCreator()
        with(task) {
            inputs.forEach { it.transform("", creator) { error("Rule was passed to the class visitor") } }
            writeConsumerRules(creator)
        }
        JarArchiveOutputStream(output).use(creator::writeTo)
        return output.toByteArray()
    }

    private fun contents(bytes: ByteArray): Map<String, String> {
        val file = temp.newFile().apply { writeBytes(bytes) }
        return ZipFile(file).use { zip ->
            zip.entries().asSequence().associate { entry ->
                entry.name to zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
        }
    }
}
