package com.didiglobal.booster.transform.util

import com.didiglobal.booster.kotlinx.NCPU
import com.didiglobal.booster.kotlinx.redirect
import com.didiglobal.booster.kotlinx.search
import com.didiglobal.booster.kotlinx.touch
import org.apache.commons.compress.archivers.jar.JarArchiveEntry
import org.apache.commons.compress.archivers.zip.ParallelScatterZipCreator
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.parallel.InputStreamSupplier
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionHandler
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Transform this file or directory to the output by the specified transformer
 *
 * @param output The output location
 * @param transformer The byte data transformer
 */
fun File.transform(output: File, transformer: (ByteArray) -> ByteArray = { it -> it }) {
    when {
        isDirectory -> this.toURI().let { base ->
            this.search().parallelStream().forEach {
                it.transform(File(output, base.relativize(it.toURI()).path), transformer)
            }
        }
        isFile -> when (extension.lowercase()) {
            "jar" -> JarFile(this).use {
                it.transform(output, ::JarArchiveEntry, transformer)
            }
            "class" -> this.inputStream().use {
                it.transform(transformer).redirect(output)
            }
            else -> this.copyTo(output, true)
        }
        else -> throw IOException("Unexpected file: ${this.canonicalPath}")
    }
}

fun InputStream.transform(transformer: (ByteArray) -> ByteArray): ByteArray {
    return transformer(readBytes())
}

fun ZipFile.transform(
        output: OutputStream,
        entryFactory: (ZipEntry) -> ZipArchiveEntry = ::ZipArchiveEntry,
        transformer: (ByteArray) -> ByteArray = { it -> it }
) {
    val entries = mutableSetOf<String>()
    // Keep verification on the input JarFile. Only edit a separate manifest for the new archive.
    val manifest = if (this is JarFile) getJarEntry(JarFile.MANIFEST_NAME)?.let { entry ->
        getInputStream(entry).use(::Manifest).takeIf { mf ->
            mf.entries.any { (name, attrs) -> name.endsWith(".class") && attrs.getValue(SHA256_DIGEST) != null }
        }
    } else null
    val executor = ThreadPoolExecutor(NCPU, NCPU, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue<Runnable>(), Executors.defaultThreadFactory(), RejectedExecutionHandler { runnable, _ ->
        runnable.run()
    })
    val creator = ParallelScatterZipCreator(executor)

    entries().asSequence().filterNot {
        isJarSignatureRelatedFiles(it.name) || (manifest != null && it.name == JarFile.MANIFEST_NAME)
    }.forEach { entry ->
        if (!entries.contains(entry.name)) {
            val zae = entryFactory(entry)
            val stream = InputStreamSupplier {
                if (entry.name.endsWith(".class")) {
                    getInputStream(entry).use { src ->
                        val bytes = src.transform(transformer)
                        manifest?.getAttributes(entry.name)?.let { attrs ->
                            if (attrs.getValue(SHA256_DIGEST) != null) {
                                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                                attrs.putValue(SHA256_DIGEST, Base64.getEncoder().encodeToString(digest))
                            }
                        }
                        bytes.inputStream()
                    }
                } else {
                    getInputStream(entry)
                }
            }

            // Resource streams are consumed by the scatter worker after the supplier returns.
            val work = creator.createCallable(zae, stream)
            creator.submitStreamAwareCallable {
                try {
                    work.call()
                } catch (e: Error) {
                    e.addSuppressed(IOException("Failed to transform ${this.name}!/${entry.name}"))
                    throw e
                } catch (e: Exception) {
                    throw IOException("Failed to transform ${this.name}!/${entry.name}", e)
                }
            }
            entries.add(entry.name)
        } else {
            System.err.println("Duplicated jar entry: ${this.name}!/${entry.name}")
        }
    }

    ZipArchiveOutputStream(output).use { zip ->
        if (manifest != null) {
            // JarInputStream expects the manifest before the first class. Wait for the
            // scatter phase to finish without holding all transformed classes in memory.
            executor.shutdown()
            check(executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS))
            val header = ZipEntry(JarFile.MANIFEST_NAME).apply {
                method = ZipEntry.DEFLATED
                time = getEntry(name).time
            }
            zip.putArchiveEntry(entryFactory(header))
            manifest.write(zip)
            zip.closeArchiveEntry()
        }
        creator.writeTo(zip)
    }
}

private const val SHA256_DIGEST = "SHA-256-Digest"

fun ZipFile.transform(
        output: File,
        entryFactory: (ZipEntry) -> ZipArchiveEntry = ::ZipArchiveEntry,
        transformer: (ByteArray) -> ByteArray = { it -> it }
) = output.touch().outputStream().buffered().use {
    transform(it, entryFactory, transformer)
}

/**
 * Transforms only `.class` entries. Resources, including service descriptors, are
 * copied without invoking [transformer]. Signature files do not belong to the new
 * archive. Existing class digest attributes are recalculated for the output bytes.
 */
fun ZipInputStream.transform(
        output: OutputStream,
        entryFactory: (ZipEntry) -> ZipArchiveEntry = ::ZipArchiveEntry,
        transformer: (ByteArray) -> ByteArray
) {
    val creator = ParallelScatterZipCreator()
    val entries = mutableSetOf<String>()
    var manifest: OutputManifest? = null

    while (true) {
        val entry = nextEntry ?: break
        if (isJarSignatureRelatedFiles(entry.name) || !entries.add(entry.name)) {
            continue
        }
        val data = readBytes()
        if (entry.name == JarFile.MANIFEST_NAME) {
            manifest = OutputManifest.read(data.inputStream(), entry.time)
            if (manifest != null) continue
        }
        val stream = InputStreamSupplier {
            if (entry.name.endsWith(".class")) transformer(data).inputStream() else data.inputStream()
        }
        creator.addArchiveEntry(entryFactory(entry), stream)
    }

    creator.writeArchive(output, manifest, entryFactory)
}

/** Like the stream overload, calls [transformer] only for class entries. */
fun ZipInputStream.transform(
        output: File,
        entryFactory: (ZipEntry) -> ZipArchiveEntry = ::ZipArchiveEntry,
        transformer: (ByteArray) -> ByteArray
) = output.touch().outputStream().buffered().use {
    transform(it, entryFactory, transformer)
}

private val JAR_SIGNATURE_EXTENSIONS = setOf("SF", "RSA", "DSA", "EC")

private fun isJarSignatureRelatedFiles(name: String): Boolean {
    return name.startsWith("META-INF/") && name.substringAfterLast('.') in JAR_SIGNATURE_EXTENSIONS
}

private const val DEFAULT_BUFFER_SIZE = 8 * 1024

private fun InputStream.readBytes(estimatedSize: Int = DEFAULT_BUFFER_SIZE): ByteArray {
    val buffer = ByteArrayOutputStream(maxOf(estimatedSize, this.available()))
    copyTo(buffer)
    return buffer.toByteArray()
}

private fun InputStream.copyTo(out: OutputStream, bufferSize: Int = DEFAULT_BUFFER_SIZE): Long {
    var bytesCopied: Long = 0
    val buffer = ByteArray(maxOf(bufferSize, this.available()))
    var bytes = read(buffer)
    while (bytes >= 0) {
        out.write(buffer, 0, bytes)
        bytesCopied += bytes
        bytes = read(buffer)
    }
    return bytesCopied
}
