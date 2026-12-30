package com.didiglobal.booster.transform.thread

import com.didiglobal.booster.instrument.ShadowExecutors
import com.didiglobal.booster.instrument.ShadowScheduledThreadPoolExecutor
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScheduledPoolTest {

    private val factory = Executors.defaultThreadFactory()
    private val handler = ThreadPoolExecutor.AbortPolicy()

    @Test
    fun `optimized scheduled pools can release every worker without a zero core size`() {
        val pools = listOf(
                ShadowScheduledThreadPoolExecutor(0, "test", true),
                ShadowScheduledThreadPoolExecutor(0, factory, "test", true),
                ShadowScheduledThreadPoolExecutor(0, handler, "test", true),
                ShadowScheduledThreadPoolExecutor(0, factory, handler, "test", true),
                ShadowExecutors.newOptimizedScheduledThreadPool(0, "test") as ScheduledThreadPoolExecutor,
                ShadowExecutors.newOptimizedScheduledThreadPool(0, factory, "test") as ScheduledThreadPoolExecutor
        )
        for (pool in pools) {
            try {
                assertEquals(1, pool.corePoolSize)
                assertTrue(pool.allowsCoreThreadTimeOut())
                assertTrue(pool.getKeepAliveTime(TimeUnit.NANOSECONDS) > 0)
                pool.setKeepAliveTime(20, TimeUnit.MILLISECONDS)
                val worker = pool.schedule<Thread>({ Thread.currentThread() }, 1, TimeUnit.MILLISECONDS)
                        .get(5, TimeUnit.SECONDS)
                worker.join(5000)
                assertFalse(worker.isAlive)
                assertEquals(0, pool.poolSize)
                assertEquals(1, pool.corePoolSize)
            } finally {
                pool.shutdownNow()
            }
        }
    }

    @Test
    fun `naming only preserves zero and optimized constructors preserve positive sizes`() {
        val named = ShadowScheduledThreadPoolExecutor(0, "test", false)
        val optimized = ShadowScheduledThreadPoolExecutor(3, "test", true)
        try {
            assertEquals(0, named.corePoolSize)
            assertFalse(named.allowsCoreThreadTimeOut())
            assertEquals(3, optimized.corePoolSize)
        } finally {
            named.shutdownNow()
            optimized.shutdownNow()
        }
    }

    @Test
    fun `negative pool sizes are rejected`() {
        assertFailsWith<IllegalArgumentException> { ShadowScheduledThreadPoolExecutor(-1, "test", true) }
        assertFailsWith<IllegalArgumentException> { ShadowExecutors.newOptimizedScheduledThreadPool(-1, "test") }
        assertFailsWith<IllegalArgumentException> { ShadowExecutors.newOptimizedScheduledThreadPool(-1, factory, "test") }
    }
}
