package com.didiglobal.booster.gradle

import com.didiglobal.booster.transform.ClassEmitter
import org.apache.commons.compress.archivers.jar.JarArchiveEntry
import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.objectweb.asm.ClassReader
import java.util.concurrent.ConcurrentHashMap

internal class GeneratedClasses : ClassEmitter {

    private val classes = ConcurrentHashMap<String, ByteArray>()

    override fun emitClass(bytecode: ByteArray) {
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
        classes.toSortedMap().forEach { (path, bytes) ->
            check(path !in inputs) { "Generated class conflicts with input: $path" }
            jar.putArchiveEntry(JarArchiveEntry(path))
            jar.write(bytes)
            jar.closeArchiveEntry()
        }
    }

}
