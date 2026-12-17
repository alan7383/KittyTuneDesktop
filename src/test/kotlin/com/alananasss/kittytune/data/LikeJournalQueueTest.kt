package com.alananasss.kittytune.data

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LikeJournalQueueTest {
    @Test fun invalidatedPendingWritesAreDroppedWhileSubsequentWritesRun() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val queue = LikeJournalQueue(scope)
            val block = CountDownLatch(1)
            val afterClear = CountDownLatch(1)
            val recorded = mutableListOf<String>()
            queue.enqueue { block.await(5, TimeUnit.SECONDS); recorded += "before" }
            queue.enqueue { recorded += "stale" }
            queue.invalidate()
            queue.enqueue { recorded += "fresh"; afterClear.countDown() }
            block.countDown()
            assertTrue(afterClear.await(5, TimeUnit.SECONDS))
            assertEquals(listOf("before", "fresh"), recorded)
        } finally {
            scope.cancel()
        }
    }
}
