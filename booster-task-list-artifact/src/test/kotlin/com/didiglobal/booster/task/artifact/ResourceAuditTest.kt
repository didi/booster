package com.didiglobal.booster.task.artifact

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResourceAuditTest {

    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun checksResourceTableStorageAndDataOffset() {
        val compressed = apk { entry("resources.arsc", "table") }
        val aligned = apk { entry("resources.arsc", "table", ZipEntry.STORED, 4) }
        val misaligned = apk {
            entry("x", "ab", ZipEntry.STORED)
            entry("resources.arsc", "table", ZipEntry.STORED)
        }
        assertTrue("resources.arsc — compressed" in compressed.report())
        assertTrue("uncompressed, 4-byte aligned" in aligned.report())
        assertTrue("uncompressed, misaligned" in misaligned.report())
        assertTrue("missing" in apk { entry("res/raw/raw", "data") }.report())
    }

    @Test
    fun verifiesDuplicateContentsIncludingCrcCollisions() {
        val common = "a".repeat(16384)
        val report = apk {
            // These equal-length suffixes share a CRC32.
            entry("assets/one", common + "plumless")
            entry("assets/two", common + "buckeroo")
            entry("classes.dex", common + "buckeroo")
            entry("res/raw/copy", common + "buckeroo", ZipEntry.STORED)
        }.report()
        assertTrue("assets/two" in report)
        assertTrue("res/raw/copy" in report)
        assertTrue("16392 unpacked, 16392 packaged" in report)
        assertFalse("assets/one" in report)
        assertFalse("classes.dex" in report)
    }

    @Test
    fun suggestsAliasesOnlyForBitmapNamesMatchingInEveryConfiguration() {
        val audit = apk {
            listOf("icon", "copy", "partial", "different", "mixed").forEach { name ->
                entry("res/drawable-mdpi/$name.png", "mdpi")
            }
            listOf("icon", "copy", "mixed").forEach { name ->
                entry("res/drawable-hdpi/$name.png", "hdpi")
            }
            entry("res/drawable-hdpi/different.png", "other")
            entry("res/drawable-night/mixed.xml", "night")
            entry("res/drawable/foo.9.png", "nine")
            entry("res/drawable/bar.9.png", "nine")
            entry("assets/icon.png", "mdpi")
        }
        assertEquals(
            """
            <resources>
                <item type="drawable" name="icon">@drawable/copy</item>
            </resources>
            """.trimIndent(), audit.aliasesXml().trim()
        )
    }

    private fun apk(write: ZipArchiveOutputStream.() -> Unit): ResourceAudit {
        val file = temporary.newFile()
        ZipArchiveOutputStream(file).use { it.write() }
        return auditResources(file)
    }

    private fun ZipArchiveOutputStream.entry(name: String, data: String, method: Int = ZipEntry.DEFLATED, alignment: Int = 0) {
        putArchiveEntry(ZipArchiveEntry(name).apply {
            this.method = method
            setAlignment(alignment)
        })
        write(data.toByteArray())
        closeArchiveEntry()
    }

}
