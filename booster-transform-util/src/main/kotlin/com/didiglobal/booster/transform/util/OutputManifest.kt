package com.didiglobal.booster.transform.util

import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import java.util.jar.Attributes
import java.util.jar.JarFile
import java.util.jar.Manifest
import java.util.zip.ZipEntry

/**
 * Digest attributes belong to the transformed class bytes in the new archive.
 * Read a separate manifest so an input JarFile can still verify the original bytes.
 */
internal class OutputManifest private constructor(private val manifest: Manifest, private val timestamp: Long) {

    companion object {
        fun read(source: InputStream, timestamp: Long): OutputManifest? {
            val manifest = Manifest(source)
            return if (manifest.entries.any { (name, attributes) ->
                name.endsWith(".class") && attributes.digestNames().isNotEmpty()
            }) OutputManifest(manifest, timestamp) else null
        }
    }

    fun write(archive: ZipFile, output: ZipArchiveOutputStream, entryFactory: (ZipEntry) -> ZipArchiveEntry) {
        manifest.entries.forEach { (name, attributes) ->
            if (!name.endsWith(".class")) return@forEach
            val entry = archive.getEntry(name) ?: return@forEach
            val digests = attributes.digestNames().associateWith {
                MessageDigest.getInstance(it.substringBeforeLast('-'))
            }
            if (digests.isNotEmpty()) {
                archive.getInputStream(entry).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digests.values.forEach { it.update(buffer, 0, count) }
                    }
                }
                digests.forEach { (key, digest) ->
                    attributes.putValue(key, Base64.getEncoder().encodeToString(digest.digest()))
                }
            }
        }
        val header = ZipEntry(JarFile.MANIFEST_NAME).apply {
            method = ZipEntry.DEFLATED
            time = timestamp
        }
        output.putArchiveEntry(entryFactory(header))
        manifest.write(output)
        output.closeArchiveEntry()
        archive.copyRawEntries(output) { true }
    }
}

private fun Attributes.digestNames() = keys.map { it.toString() }.filter { it.endsWith("-Digest", ignoreCase = true) }

internal fun ParallelScatterZipCreator.writeArchive(
        output: OutputStream,
        manifest: OutputManifest?,
        entryFactory: (ZipEntry) -> ZipArchiveEntry
) {
    ZipArchiveOutputStream(output).use { destination ->
        if (manifest == null) {
            writeTo(destination)
            return
        }
        // A streamed manifest may arrive after the classes it describes. Stage only
        // archives with class digests, then copy the compressed entries without recompression.
        val staged = Files.createTempFile("booster-classes-", ".zip")
        try {
            ZipArchiveOutputStream(staged.toFile()).use(::writeTo)
            ZipFile(staged.toFile()).use { manifest.write(it, destination, entryFactory) }
        } finally {
            Files.deleteIfExists(staged)
        }
    }
}
