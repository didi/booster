package com.didiglobal.booster.transform.asm

import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.TransformException
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import org.objectweb.asm.tree.ClassNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AsmVerificationTest {

    private val dropOperand = object : ClassTransformer {
        override fun transform(context: TransformContext, klass: ClassNode): ClassNode {
            val instructions = klass.methods.single().instructions
            instructions.remove(instructions.first)
            return klass
        }
    }

    @Test
    fun `verification locates the invalid output instruction`() {
        val failure = assertFailsWith<TransformException> {
            AsmTransformer(listOf(dropOperand)).transform(context(true), sample())
        }
        assertTrue(failure.message.orEmpty().contains("test/Example.answer()I"))
        assertTrue(failure.message.orEmpty().contains("instruction 0"))
    }

    @Test
    fun `verification is off by default`() {
        val output = AsmTransformer(listOf(dropOperand)).transform(context(), sample())
        assertEquals(IRETURN, output.asClassNode().methods.single().instructions.first.opcode)
    }

    @Test
    fun `verification does not require the Android classpath`() {
        val output = AsmTransformer(emptyList()).transform(context(true), sample())
        assertEquals("android/app/Activity", output.asClassNode().superName)
    }

    private fun context(verify: Boolean? = null) = object : AbstractTransformContext("test", "debug", emptyList()) {
        @Suppress("UNCHECKED_CAST")
        override fun <T> getProperty(name: String, default: T): T =
            if (name == "booster.transform.verify" && verify != null) verify as T else default
    }

    private fun sample(): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(V1_8, ACC_PUBLIC, "test/Example", null, "android/app/Activity", null)
        writer.visitMethod(ACC_PUBLIC or ACC_STATIC, "answer", "()I", null, null).apply {
            visitCode()
            visitInsn(ICONST_1)
            visitInsn(IRETURN)
            visitMaxs(0, 0)
            visitEnd()
        }
        writer.visitEnd()
        return writer.toByteArray()
    }

}
