package com.didiglobal.booster.aapt2

import com.didiglobal.booster.aapt2.legacy.ResourcesInternalLegacy
import com.google.protobuf.ByteString
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FlatMetadataTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `legacy files use the length in the first twelve bytes`() {
        val flat = folder.newFile("legacy.flat")
        val message = ResourcesInternalLegacy.CompiledFileLegacy.newBuilder().apply {
            resourceName = "drawable/icon"
            sourcePath = "res/drawable/icon.png"
            configBuilder.data = ByteString.copyFrom(ByteArray(28))
        }.build().toByteArray()
        val bytes = ByteBuffer.allocate(12 + message.size).order(LITTLE_ENDIAN)
        bytes.putInt(RES_FILE).putLong(message.size.toLong()).put(message)
        flat.writeBytes(bytes.array())
        assertEquals("drawable/icon", flat.metadata.resourceName)
        assertEquals("res/drawable/icon.png", flat.metadata.sourcePath)
    }

    @Test
    fun `a flat file can be overwritten immediately after reading metadata`() {
        val flat = folder.newFile("drawable_icon.png.flat")
        val fixture = "3.3.1/mipmap-hdpi_ic_launcher_round.png.flat"
        javaClass.getResourceAsStream(fixture)!!.use { input ->
            flat.outputStream().use { input.copyTo(it) }
        }
        assertTrue(flat.metadata.resourceName.contains("ic_launcher_round"))
        flat.writeText("replacement")
        assertEquals("replacement", flat.readText())
        assertTrue(flat.delete())
    }

    @Test
    fun `reject metadata lengths beyond the available bytes before allocating`() {
        val flat = folder.newFile("truncated.flat")
        val header = ByteBuffer.allocate(36).order(LITTLE_ENDIAN)
        header.putInt(MAGIC).putInt(1).putInt(1)
        header.putInt(RES_FILE).putLong(12).putInt(4096).putLong(0)
        flat.writeBytes(header.array())
        assertFailsWith<Aapt2ParseException> { flat.metadata }
    }

}
