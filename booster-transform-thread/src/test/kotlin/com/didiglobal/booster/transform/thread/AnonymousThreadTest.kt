package com.didiglobal.booster.transform.thread

import com.didiglobal.booster.instrument.ShadowThread
import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.asm.AsmTransformer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnonymousThreadTest {

    @Test
    fun `anonymous thread keeps its run override and captured state`() {
        val ran = AtomicBoolean()
        val original = object : Thread() {
            override fun run() {
                super.run()
                ran.set(true)
            }
        }
        val type = transform(original)
        val thread = type.getDeclaredConstructor(AtomicBoolean::class.java).apply { isAccessible = true }.newInstance(ran)
        assertTrue(thread is ShadowThread)
        assertTrue(thread.name.endsWith(original.javaClass.name))
        thread.run()
        assertTrue(ran.get())
    }

    @Test
    fun `anonymous thread keeps its explicit name`() {
        val type = transform(object : Thread("worker") {})
        val thread = type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        assertTrue(thread is ShadowThread)
        assertTrue(thread.name.endsWith("${type.name}#worker"))
    }

    @Test
    fun `anonymous thread with a stack size preserves the target and name`() {
        val ran = AtomicBoolean()
        val target = Runnable { ran.set(true) }
        val original = object : Thread(null, target, "worker", 0L) {}
        val type = transform(original)
        val thread = type.getDeclaredConstructor(Runnable::class.java).apply { isAccessible = true }.newInstance(target)
        assertTrue(thread is ShadowThread)
        assertTrue(thread.name.endsWith("${type.name}#worker"))
        thread.run()
        assertTrue(ran.get())
    }

    @Test
    fun `unsupported thread constructor keeps the original superclass`() {
        val type = transform(object : Thread(null, null, "worker", 0L, false) {})
        assertEquals(Thread::class.java, type.superclass)
        val thread = type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        assertEquals("worker", thread.name)
    }

    @Test
    fun `named thread subclasses keep their superclass`() {
        assertEquals(Thread::class.java, transform(NamedThread()).superclass)
    }

    private class NamedThread : Thread()

    private fun transform(original: Thread): Class<out Thread> {
        val type = original.javaClass
        val input = type.getResourceAsStream("/" + type.name.replace('.', '/') + ".class")!!.use { it.readBytes() }
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {}
        val transformer = AsmTransformer(listOf(ThreadTransformer()))
        transformer.onPreTransform(context)
        val bytes = try {
            transformer.transform(context, input)
        } finally {
            transformer.onPostTransform(context)
        }
        return object : ClassLoader(type.classLoader) {
            fun load() = defineClass(type.name, bytes, 0, bytes.size).asSubclass(Thread::class.java)
        }.load()
    }
}
