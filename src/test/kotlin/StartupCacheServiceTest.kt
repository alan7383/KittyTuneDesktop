package com.alananasss.kittytune.core

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class StartupCacheServiceTest {
    @get:Rule val temp = TemporaryFolder()
    private val busy = AtomicBoolean(false)
    private val block = AtomicBoolean(false)
    private val started = CountDownLatch(1)
    private val cancelled = CountDownLatch(1)
    private val store by lazy { StartupCacheStore(temp.newFolder().toPath()) }
    private fun service() = StartupCacheService(store, "version", { stop, _ ->
        started.countDown()
        while (block.get()) {
            if (stop()) { cancelled.countDown(); throw CancellationException() }
            Thread.sleep(5)
        }
        val directory = Files.createTempDirectory(store.directory, "prepare-")
        val cache = directory.resolve("candidate.aot")
        Files.writeString(cache, "validated fixture")
        PreparedStartupCache(cache, directory)
    }, { busy.get() }, idleMillis = 0)

    @Test fun preparationDoesNotStartWhilePlaybackOrForegroundWorkIsActive() {
        busy.set(true)
        service().use {
            it.setEnabled(true)
            assertFalse(started.await(200, TimeUnit.MILLISECONDS))
        }
    }

    @Test fun idlePreparationPublishesTheCacheAndStopsAtReady() {
        service().use {
            it.setEnabled(true)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (it.status.value != StartupCacheStage.READY && System.nanoTime() < deadline) Thread.sleep(5)
            assertEquals(StartupCacheStage.READY, it.status.value)
            assertTrue(store.isReady("version"))
        }
        assertTrue(store.isReady("version"))
    }

    @Test fun resumedPlaybackCancelsTheWorkerBeforePublication() {
        block.set(true)
        service().use {
            it.setEnabled(true)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            busy.set(true)
            assertTrue(cancelled.await(2, TimeUnit.SECONDS))
            assertFalse(store.isReady("version"))
        }
    }

    @Test fun disablingCancelsPreparationAndRemovesReadyData() {
        block.set(true)
        service().use {
            it.setEnabled(true)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            it.setEnabled(false)
            assertTrue(cancelled.await(2, TimeUnit.SECONDS))
            assertEquals(StartupCacheStage.OFF, it.status.value)
            assertFalse(Files.exists(store.archive))
        }
    }
}
