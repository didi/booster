package com.didiglobal.booster.gradle

import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
