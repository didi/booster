package com.didiglobal.booster.transform.r.inline

import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.asm.AsmTransformer
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RInlineTransformerTest {

    @Test
    fun `stripped library styleable initializes without its fields`() {
        val klass = transformStyleable("library")
        assertTrue(klass.declaredFields.isEmpty())
    }

    @Test
    fun `application styleable still initializes its arrays`() {
        val klass = transformStyleable("app")
        assertEquals(1, (klass.getField("ActionBar").get(null) as IntArray).size)
    }

    private fun transformStyleable(pkg: String): Class<*> {
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {
            override val artifacts = object : ArtifactManager {
                override fun get(type: String) = when (type) {
                    ArtifactManager.SYMBOL_LIST -> listOf(PWD.resolve("src/test/resources/R.txt"))
                    else -> emptyList()
                }
            }
        }
        val name = "$pkg/R\$styleable"
        val transformer = AsmTransformer(listOf(RInlineTransformer()))
        transformer.onPreTransform(context)
        val bytes = try {
            transformer.transform(context, styleableClass(name))
        } finally {
            transformer.onPostTransform(context)
        }
        val loader = object : ClassLoader() {
            override fun findClass(name: String) = defineClass(name, bytes, 0, bytes.size)
        }
        return Class.forName(name.replace('/', '.'), true, loader)
    }

    private fun styleableClass(name: String): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null)
        writer.visitField(ACC_PUBLIC or ACC_STATIC or ACC_FINAL, "ActionBar", "[I", null, null).visitEnd()
        writer.visitMethod(ACC_STATIC, "<clinit>", "()V", null, null).apply {
            visitCode()
            visitInsn(ICONST_1)
            visitIntInsn(NEWARRAY, T_INT)
            visitFieldInsn(PUTSTATIC, name, "ActionBar", "[I")
            visitInsn(RETURN)
            visitMaxs(0, 0)
            visitEnd()
        }
        writer.visitEnd()
        return writer.toByteArray()
    }

}
