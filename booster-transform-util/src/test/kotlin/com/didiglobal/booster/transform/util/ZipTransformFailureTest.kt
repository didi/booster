package com.didiglobal.booster.transform.util

import java.io.ByteArrayOutputStream
import java.nio.file.Files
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
        val input = Files.createTempFile("transform", ".zip")
        try {
            ZipOutputStream(Files.newOutputStream(input)).use {
                it.putNextEntry(ZipEntry("example/Example.class"))
                it.write(byteArrayOf(1, 2, 3))
            }
            val failure = IllegalStateException("visitor failed")
            val error = ZipFile(input.toFile()).use { zip ->
                assertFailsWith<ExecutionException> {
                    zip.transform(ByteArrayOutputStream()) { throw failure }
                }
            }
            assertSame(failure, generateSequence<Throwable>(error) { it.cause }.last())
            assertTrue(error.message.orEmpty().contains("$input!/example/Example.class"), error.message)
        } finally {
            Files.delete(input)
        }
    }

}
