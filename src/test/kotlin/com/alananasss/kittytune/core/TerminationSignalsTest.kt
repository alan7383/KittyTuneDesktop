package com.alananasss.kittytune.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import sun.misc.Signal

class TerminationSignalsTest {
    private val quits = LinkedBlockingQueue<Unit>()
    private val forced = LinkedBlockingQueue<Int>()

    private fun signals(timeoutMs: Long) = TerminationSignals({ quits.add(Unit) }, { forced.add(it) }, timeoutMs)

    @Test
    fun aRealSignalAsksTheAppToQuit() {
        assumeTrue(isLinuxPlatform())
        // USR2 stands in for TERM, which would also reach whatever else listens for it in the test process.
        val previous = Signal.handle(Signal("USR2")) {}
        try {
            signals(timeoutMs = 60_000).install(listOf("USR2"))
            Signal.raise(Signal("USR2"))
            assertEquals(Unit, quits.poll(5, TimeUnit.SECONDS))
            assertNull("the app is left to quit by itself", forced.poll())
        } finally {
            Signal.handle(Signal("USR2"), previous)
        }
    }

    @Test
    fun aSecondSignalDoesNotWait() {
        val signals = signals(timeoutMs = 60_000)
        signals.onSignal(15)
        assertNull(forced.poll())
        signals.onSignal(15)
        assertEquals(143, forced.poll())
        assertEquals("asked once", 1, quits.size)
    }

    @Test
    fun anInterfaceThatDoesNotAnswerIsForcedToQuit() {
        val asked = CountDownLatch(1)
        TerminationSignals({ asked.countDown() }, { forced.add(it) }, timeoutMs = 50).onSignal(15)
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        assertEquals(143, forced.poll(5, TimeUnit.SECONDS))
    }
}
