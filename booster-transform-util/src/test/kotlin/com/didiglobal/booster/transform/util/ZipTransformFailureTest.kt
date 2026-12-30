package com.didiglobal.booster.transform.util

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ExecutionException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ZipTransformFailureTest {

    @Test
    fun `a failed class transform fails the archive instead of copying the original class`() {
        withArchive("example/Example.class") { input ->
            val failure = IllegalStateException("visitor failed")
            val error = ZipFile(input.toFile()).use { zip ->
                assertFailsWith<ExecutionException> {
                    zip.transform(ByteArrayOutputStream()) { throw failure }
                }
            }
            assertSame(failure, generateSequence<Throwable>(error) { it.cause }.last())
            assertTrue(error.message.orEmpty().contains("$input!/example/Example.class"), error.message)
        }
    }

    @Test
    fun `linkage errors keep their identity and report their entry`() {
        val failure = NoClassDefFoundError("missing/Transformer")
        withArchive("example/Example.class") { path ->
            ZipFile(path.toFile()).use { zip ->
                val error = assertFailsWith<ExecutionException> {
                    zip.transform(ByteArrayOutputStream()) { throw failure }
                }
                assertSame(failure, error.cause)
                assertTrue(failure.suppressed.any { it.message.orEmpty().contains("$path!/example/Example.class") })
            }
        }
    }

    @Test
    fun `reading a resource reports the entry even when the stream was opened successfully`() {
        val failure = IOException("broken resource")
        withArchive("example/message.txt") { path ->
            val zip = object : ZipFile(path.toFile()) {
                override fun getInputStream(entry: ZipEntry) = object : InputStream() {
                    override fun read(): Int = throw failure
                }
            }
            zip.use {
                val error = assertFailsWith<ExecutionException> { it.transform(ByteArrayOutputStream()) }
                assertSame(failure, error.cause?.cause)
                assertTrue(error.message.orEmpty().contains("$path!/example/message.txt"))
            }
        }
    }

    private fun withArchive(name: String, block: (Path) -> Unit) {
        val input = Files.createTempFile("transform", ".zip")
        try {
            ZipOutputStream(Files.newOutputStream(input)).use {
                it.putNextEntry(ZipEntry(name))
                it.write(byteArrayOf(1, 2, 3))
            }
            block(input)
        } finally {
            Files.delete(input)
        }
    }

}
