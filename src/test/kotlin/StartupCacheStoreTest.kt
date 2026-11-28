package com.alananasss.kittytune.core

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class StartupCacheStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private fun store() = StartupCacheStore(temp.newFolder().toPath())
    private fun candidate(store: StartupCacheStore, text: String = "validated cache") =
        Files.createTempFile(store.directory, "candidate-", ".aot").also { Files.writeString(it, text) }

    @Test fun anAbsentCacheIsNotReady() {
        assertFalse(store().isReady("release-one"))
    }

    @Test fun aPublishedCacheIsOnlyReadyForItsBuild() {
        val store = store()
        assertTrue(store.publish(candidate(store), "release-one") { true })
        assertTrue(store.isReady("release-one"))
        assertFalse(store.isReady("release-two"))
        assertEquals("validated cache", Files.readString(store.archive))
    }

    @Test fun cancellationPreservesThePreviousReadyCache() {
        val store = store()
        assertTrue(store.publish(candidate(store, "old cache"), "old") { true })
        assertFalse(store.publish(candidate(store, "new cache"), "new") { false })
        assertTrue(store.isReady("old"))
        assertEquals("old cache", Files.readString(store.archive))
    }

    @Test fun emptyOutputDoesNotReplaceAReadyCache() {
        val store = store()
        assertTrue(store.publish(candidate(store, "old cache"), "old") { true })
        runCatching { store.publish(candidate(store, ""), "new") { true } }
        assertTrue(store.isReady("old"))
        assertEquals("old cache", Files.readString(store.archive))
    }

    @Test fun interruptedOrCorruptMetadataDoesNotCrashReadinessChecks() {
        val store = store()
        Files.writeString(store.archive, "partial")
        assertFalse(store.isReady("release"))
        Files.writeString(store.directory.resolve("manifest.properties"), "identity=\\uZZZZ")
        assertFalse(store.isReady("release"))
    }

    @Test fun removingTheArchiveInvalidatesTheManifest() {
        val store = store()
        assertTrue(store.publish(candidate(store), "release") { true })
        Files.delete(store.archive)
        assertFalse(store.isReady("release"))
    }

    @Test fun disablingRemovesTheReadyCacheAndCanBeRepeated() {
        val store = store()
        assertTrue(store.publish(candidate(store), "release") { true })
        store.clear()
        store.clear()
        assertFalse(Files.exists(store.archive))
        assertFalse(store.isReady("release"))
    }

    @Test fun anotherStoreInstanceCanReadThePublishedManifest() {
        val store = store()
        assertTrue(store.publish(candidate(store), "release") { true })
        assertTrue(StartupCacheStore(store.directory).isReady("release"))
    }

    @Test fun publicationWaitsForOtherOwnersOfTheCacheLock() {
        val store = store()
        val candidate = candidate(store)
        val finished = CountDownLatch(1)
        val errors = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        FileChannel.open(store.directory.resolve("cache.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            val worker = Thread {
                try { store.publish(candidate, "release") { true } } catch (error: Throwable) { errors.set(error) }
                finally { finished.countDown() }
            }
            channel.lock().use {
                worker.start()
                assertFalse("Publication ignored the cross-process lock", finished.await(200, TimeUnit.MILLISECONDS))
            }
            assertTrue(finished.await(2, TimeUnit.SECONDS))
            assertNull(errors.get())
            worker.join()
        }
        assertTrue(store.isReady("release"))
    }
}
