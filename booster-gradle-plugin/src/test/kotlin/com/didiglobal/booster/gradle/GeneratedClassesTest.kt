package com.didiglobal.booster.gradle

import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ClassEmitter
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.TransformListener
import com.didiglobal.booster.transform.emitClass
import org.apache.commons.compress.archivers.jar.JarArchiveOutputStream
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GeneratedClassesTest {

    private val generated = GeneratedClasses()
    private val context: TransformContext = object : AbstractTransformContext("app", "debug", emptyList()),
        ClassEmitter by generated {}

    @Test
    fun `a transformer can emit multiple helper classes from worker threads`() {
        val names = (1..20).map { "demo/Outer\$$it" }
        names.parallelStream().forEach { name ->
            val bytes = classFile(name)
            context.emitClass(bytes)
            bytes.fill(0)
        }
        val output = ByteArrayOutputStream()
        JarArchiveOutputStream(output).use { generated.writeTo(it, setOf("demo/Outer.class")) }
        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            val paths = generateSequence { zip.nextEntry }.map {
                assertContentEquals(classFile(it.name.removeSuffix(".class")), zip.readBytes())
                it.name
            }.toList()
            assertEquals(names.sorted().map { "$it.class" }, paths)
        }
    }

    @Test
    fun `conflicts with inputs and other generated classes fail the build`() {
        val bytes = classFile("demo/Helper")
        context.emitClass(bytes)
        assertFailsWith<IllegalStateException> { context.emitClass(bytes) }
        JarArchiveOutputStream(ByteArrayOutputStream()).use { jar ->
            assertFailsWith<IllegalStateException> {
                generated.writeTo(jar, setOf("demo/Helper.class"))
            }
        }
    }

    @Test
    fun `post-transform emissions fail even if the jar had no generated classes`() {
        val listener = object : TransformListener {
            override fun onPostTransform(context: TransformContext) {
                context.emitClass(classFile("demo/Registry"))
            }
        }
        JarArchiveOutputStream(ByteArrayOutputStream()).use { generated.writeTo(it, emptySet()) }
        assertFailsWith<IllegalStateException> { listener.onPostTransform(context) }
    }

    @Test
    fun `flushing generated classes is a one-way operation`() {
        context.emitClass(classFile("demo/Helper"))
        JarArchiveOutputStream(ByteArrayOutputStream()).use { generated.writeTo(it, emptySet()) }
        assertFailsWith<IllegalStateException> { context.emitClass(classFile("demo/LateHelper")) }
        JarArchiveOutputStream(ByteArrayOutputStream()).use { jar ->
            assertFailsWith<IllegalStateException> { generated.writeTo(jar, emptySet()) }
        }
    }

    @Test
    fun `invalid internal names cannot become output paths`() {
        for (name in listOf("../Other", "/tmp/Name", "demo//Helper", "a.b", "a\\b")) {
            assertFailsWith<IllegalArgumentException> { context.emitClass(classFile(name)) }
        }
    }

    @Test
    fun `a context without class output rejects generation`() {
        val unsupported = object : AbstractTransformContext("app", "debug", emptyList()) {}
        assertFailsWith<IllegalStateException> { unsupported.emitClass(classFile("demo/Helper")) }
    }

    private fun classFile(name: String): ByteArray = ClassWriter(0).apply {
        visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null)
        visitEnd()
    }.toByteArray()

}
