package app.localmind.assistant

import app.localmind.assistant.data.inference.whenAbandoned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** 2.95.11: a reply nobody waits for any more is told to stop, even while it blocks its thread. */
class AbandonedUnitTests {

    /** Stands in for a native call: blocks its thread until told to stop, whatever coroutines say. */
    private class Prompt {
        val started = CountDownLatch(1)
        val told = CountDownLatch(1)
        val stoppedInTime = AtomicBoolean(false)
        fun read() {
            started.countDown()
            stoppedInTime.set(told.await(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun `cancelling the collector stops a blocked read, and the lock is freed after it`() = runBlocking {
        val prompt = Prompt()
        val lock = Mutex()
        val reply = flow { prompt.read(); emit("never collected") }.flowOn(Dispatchers.IO).whenAbandoned { prompt.told.countDown() }
        val job = launch(Dispatchers.Default) { lock.withLock { reply.collect { } } }
        assertTrue(prompt.started.await(5, TimeUnit.SECONDS))
        withTimeout(5_000) { job.cancelAndJoin() }
        assertTrue("the read was told, not timed out", prompt.stoppedInTime.get())
        assertFalse(lock.isLocked)
    }

    @Test
    fun `a reply that ends by itself isn't told to stop`() = runBlocking {
        val stops = AtomicInteger()
        assertEquals(listOf(1, 2, 3), flowOf(1, 2, 3).flowOn(Dispatchers.IO).whenAbandoned { stops.incrementAndGet() }.toList())
        assertEquals(0, stops.get())
    }

    @Test
    fun `one that fails still fails, and a collector that has enough stops it`() = runBlocking {
        val stops = AtomicInteger()
        val failed = runCatching { flow<Int> { error("broken") }.whenAbandoned { stops.incrementAndGet() }.toList() }
        assertEquals("broken", failed.exceptionOrNull()?.message)
        assertEquals(7, flowOf(7, 8, 9).whenAbandoned { stops.incrementAndGet() }.first())
        assertEquals(2, stops.get())
    }
}
