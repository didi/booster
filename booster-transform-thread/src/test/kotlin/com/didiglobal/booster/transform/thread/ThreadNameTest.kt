package com.didiglobal.booster.transform.thread

import com.didiglobal.booster.instrument.NamedThreadFactory
import com.didiglobal.booster.instrument.ShadowThread
import com.didiglobal.booster.transform.AbstractTransformContext
import org.objectweb.asm.Opcodes.*
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.LdcInsnNode
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThreadNameTest {

    @Test
    fun `native thread names can be truncated to the last 15 bytes`() {
        val prefix = transformedPrefix("com/uyumao/l")
        val worker = NamedThreadFactory(prefix).newThread {}
        val bytes = worker.name.toByteArray()
        val tail = bytes.takeLast(15).toByteArray()
        // A partial UTF-8 character at the start of the native name breaks NewStringUTF.
        val name = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(tail)).toString()
        assertTrue(name.endsWith("com.uyumao.l#1"))
    }

    @Test
    fun `starting a thread preserves the original prefix and caller supplied name`() {
        val prefix = transformedPrefix("mgtv/qt/x")
        val thread = ShadowThread("worker", prefix)
        ShadowThread.setThreadName(thread, transformedPrefix("app/Caller"))
        assertEquals("$prefix#worker", thread.name)
        assertEquals(prefix, ShadowThread(prefix).name)
        assertTrue(prefix.all { it in ' '..'~' })
    }

    @Test
    fun `prebuilt libraries keep their original owner without embedding a legacy marker`() {
        val legacy = "\u200Bcom.uyumao.l#1"
        val thread = Thread(legacy)
        ShadowThread.setThreadName(thread, transformedPrefix("app/Caller"))
        assertEquals("[B]com.uyumao.l#1", thread.name)
        assertEquals(thread.name, ShadowThread.makeThreadName(legacy))
        assertEquals(thread.name, ShadowThread.makeThreadName(thread.name, "other"))
        val tail = thread.name.toByteArray().takeLast(15).toByteArray()
        assertTrue(Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(tail)).toString().endsWith("com.uyumao.l#1"))
    }

    @Test
    fun `legacy owner prefixes are upgraded before joining worker names`() {
        val prefix = "\u200Bsdk.Owner"
        assertEquals("[B]sdk.Owner", ShadowThread.newThread(prefix).name)
        assertEquals("[B]sdk.Owner#worker", ShadowThread("worker", prefix).name)
        assertEquals("[B]sdk.Owner#1", NamedThreadFactory(prefix).newThread {}.name)
        assertEquals("[B]custom", ShadowThread.makeThreadName("[B]custom", prefix))
        assertEquals("custom#worker", ShadowThread.makeThreadName("worker", "custom"))
    }

    private fun transformedPrefix(owner: String): String {
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {}
        val klass = ClassNode().apply {
            visit(V1_8, ACC_PUBLIC, owner, null, "java/lang/Object", null)
            visitMethod(ACC_STATIC, "create", "()Ljava/util/concurrent/ThreadFactory;", null, null).apply {
                visitMethodInsn(INVOKESTATIC, "java/util/concurrent/Executors", "defaultThreadFactory", "()Ljava/util/concurrent/ThreadFactory;", false)
                visitInsn(ARETURN)
            }
        }
        val transformer = ThreadTransformer()
        transformer.onPreTransform(context)
        try {
            transformer.transform(context, klass)
            return (klass.methods.single().instructions.first as LdcInsnNode).cst as String
        } finally {
            transformer.onPostTransform(context)
        }
    }
}
