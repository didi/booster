package com.didiglobal.booster.gradle

import com.didiglobal.booster.transform.ClassEmitter
import org.apache.commons.compress.archivers.jar.JarArchiveEntry
import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.objectweb.asm.ClassReader

internal class GeneratedClasses : ClassEmitter {

    private var pending: MutableMap<String, ByteArray>? = mutableMapOf()

    @Synchronized
    override fun emitClass(bytecode: ByteArray) {
        val classes = checkNotNull(pending) {
            "Class output is closed. Call emitClass during transform, before onPostTransform."
        }
        val name = ClassReader(bytecode).className
        require(name.split('/').all { it.isNotEmpty() && it.none { c -> c in ".;[\\\u0000" } }) {
            "Invalid generated class name: $name"
        }
        val path = "$name.class"
        check(classes.putIfAbsent(path, bytecode.copyOf()) == null) {
            "Duplicate generated class: $path"
        }
    }

    // All parallel transformations must finish before checking the input names.
    fun writeTo(jar: JarArchiveOutputStream, inputs: Set<String>) {
        // Detach the map under the same lock as emitClass before writing any entries.
        val classes = synchronized(this) {
            checkNotNull(pending) { "Class output is already closed" }.also { pending = null }
        }
        classes.toSortedMap().forEach { (path, bytes) ->
            check(path !in inputs) { "Generated class conflicts with input: $path" }
            jar.putArchiveEntry(JarArchiveEntry(path))
            jar.write(bytes)
            jar.closeArchiveEntry()
        }
    }

}
