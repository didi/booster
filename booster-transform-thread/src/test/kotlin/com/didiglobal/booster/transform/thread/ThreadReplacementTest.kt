package com.didiglobal.booster.transform.thread

import com.didiglobal.booster.instrument.ShadowThread
import com.didiglobal.booster.instrument.ShadowTimer
import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.asm.AsmTransformer
import java.util.Timer
import java.util.TimerTask
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThreadReplacementTest {

    @Test
    fun `direct allocations create shadow instances and report both replacements`() {
        val (type, report) = transform(Factory::class.java)
        val factory = type.getDeclaredConstructor().newInstance() as Allocation
        val thread = factory.thread()
        assertTrue(thread is ShadowThread)
        assertTrue(thread.name.endsWith("${type.name}#worker"))
        val timer = factory.timer()
        assertTrue(timer.workerName().endsWith("${type.name}#cleanup"))
        assertTrue(timer is ShadowTimer)
        assertTrue(report.contains("NEW $THREAD => $SHADOW_THREAD"))
        assertTrue(report.contains("NEW $TIMER => $SHADOW_TIMER"))
    }

    @Test
    fun `starting an existing thread only sets its name`() {
        val (type, report) = transform(Factory::class.java)
        val factory = type.getDeclaredConstructor().newInstance() as Allocation
        val thread = Thread("original")
        factory.start(thread)
        thread.join(5000)
        assertEquals(Thread::class.java, thread.javaClass)
        assertTrue(thread.name.endsWith("${type.name}#original"))
        assertTrue(report.contains("$SHADOW_THREAD.setThreadName"))
    }

    @Test
    fun `timer super calls retain the subclass and report naming`() {
        val (type, report) = transform(CustomTimer::class.java)
        val timer = type.getDeclaredConstructor().newInstance() as Timer
        assertTrue(timer.workerName().endsWith("${type.name}#cleanup"))
        assertEquals(Timer::class.java, type.superclass)
        assertTrue(report.contains("name $TIMER.<init>"))
        assertTrue("NEW $TIMER" !in report)
    }

    private fun Timer.workerName(): String {
        val name = CompletableFuture<String>()
        try {
            schedule(object : TimerTask() {
                override fun run() {
                    name.complete(Thread.currentThread().name)
                }
            }, 0)
            return name.get(5, TimeUnit.SECONDS)
        } finally {
            cancel()
        }
    }

    interface Allocation {
        fun thread(): Thread
        fun timer(): Timer
        fun start(thread: Thread)
    }

    class Factory : Allocation {
        override fun thread() = Thread("worker")
        override fun timer() = Timer("cleanup")
        override fun start(thread: Thread) = thread.start()
    }

    class CustomTimer : Timer("cleanup")

    private fun transform(type: Class<*>): Pair<Class<*>, String> {
        val input = type.getResourceAsStream("/" + type.name.replace('.', '/') + ".class")!!.use { it.readBytes() }
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {}
        val delegate = ThreadTransformer()
        val transformer = AsmTransformer(listOf(delegate))
        transformer.onPreTransform(context)
        val bytes = try {
            transformer.transform(context, input)
        } finally {
            transformer.onPostTransform(context)
        }
        val transformed = object : ClassLoader(type.classLoader) {
            fun load() = defineClass(type.name, bytes, 0, bytes.size)
        }.load()
        return transformed to delegate.getReport(context, "report.txt").readText()
    }
}
