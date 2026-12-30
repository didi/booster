package com.didiglobal.booster.gradle

import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.parallel.InputStreamSupplier
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParallelTransformTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a class shared by a directory and a jar is scheduled once under contention`() {
        val task = ProjectBuilder.builder().build().tasks.create("merge", BoosterTransformTask::class.java)
        val name = "test/Example.class"
        val file = folder.newFile("Example.class").apply { writeBytes(byteArrayOf(1)) }
        val jar = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use {
                it.putNextEntry(ZipEntry(name))
                it.write(byteArrayOf(2))
            }
        }
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val creator = object : ParallelScatterZipCreator() {
            override fun addArchiveEntry(entry: ZipArchiveEntry, source: InputStreamSupplier) {
                super.addArchiveEntry(entry, source)
                if (started.count > 0) {
                    started.countDown()
                    check(release.await(10, TimeUnit.SECONDS))
                }
            }
        }
        val executor = Executors.newSingleThreadExecutor()
        val output = ByteArrayOutputStream()
        try {
            val first = executor.submit { with(task) { file.transform(creator, name) { it } } }
            try {
                assertTrue(started.await(10, TimeUnit.SECONDS))
                ZipInputStream(jar.toByteArray().inputStream()).use { zip ->
                    with(task) { zip.transform(creator) { it } }
                }
            } finally {
                release.countDown()
            }
            first.get()
        } finally {
            executor.shutdownNow()
            JarArchiveOutputStream(output).use(creator::writeTo)
        }
        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            assertEquals(listOf(name), generateSequence { zip.nextEntry?.name }.toList())
        }
    }

}
