package com.didiglobal.booster.transform.thread

import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.asm.AsmTransformer
import com.didiglobal.booster.transform.asm.asClassNode
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import org.objectweb.asm.tree.TypeInsnNode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class ThreadIgnoreTest {

    private val generated = "io/rong/imkit/MessageItemLongClickActionManager\$_lancet"

    @Test
    fun `ignore a Lancet generated class without excluding its enclosing class`() {
        val ignores = " , other.package.*, $generated.class, "
        assertContentEquals(input(generated), transform(generated, ignores))
        assertRewritten(generated.substringBefore('$'), ignores)
    }

    @Test
    fun `match dotted names and wildcard suffixes only when configured`() {
        assertContentEquals(input(generated), transform(generated, generated.replace('/', '.')))
        assertContentEquals(input(generated), transform(generated, "*\$_lancet"))
        assertContentEquals(input(generated), transform(generated, "io.rong.imkit.*"))
        assertRewritten(generated, "")
        assertRewritten(generated, "  ,   ")
    }

    @Test
    fun `ignored application skips AsyncTask optimization too`() {
        val manifest = File.createTempFile("thread-ignores", ".xml")
        try {
            manifest.writeText("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application android:name="app.Main"/>
            </manifest>""")
            assertContentEquals(input("app/Main"), transform("app/Main", "app.Main", manifest))
            assertTrue(transform("app/Main", "", manifest).asClassNode().methods.any { it.name == "<clinit>" })
        } finally {
            manifest.delete()
        }
    }

    private fun assertRewritten(name: String, ignores: String) {
        val klass = transform(name, ignores).asClassNode()
        assertTrue(klass.methods.single().instructions.any { it is TypeInsnNode && it.desc == SHADOW_THREAD })
    }

    private fun transform(name: String, ignores: String, manifest: File? = null): ByteArray {
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {
            override val artifacts = object : ArtifactManager {
                override fun get(type: String) = if (type == ArtifactManager.MERGED_MANIFESTS) listOfNotNull(manifest) else emptyList()
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T> getProperty(name: String, default: T): T =
                    if (name == "booster.transform.thread.ignores") ignores as T else default
        }
        val transformer = AsmTransformer(listOf(ThreadTransformer()))
        transformer.onPreTransform(context)
        return try {
            transformer.transform(context, input(name))
        } finally {
            transformer.onPostTransform(context)
        }
    }

    private fun input(name: String): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null)
        writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null).apply {
            visitCode()
            visitVarInsn(ALOAD, 0)
            visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
            visitTypeInsn(NEW, THREAD)
            visitInsn(DUP)
            visitMethodInsn(INVOKESPECIAL, THREAD, "<init>", "()V", false)
            visitMethodInsn(INVOKEVIRTUAL, THREAD, "start", "()V", false)
            visitInsn(RETURN)
            visitMaxs(0, 0)
            visitEnd()
        }
        writer.visitEnd()
        return writer.toByteArray()
    }
}
