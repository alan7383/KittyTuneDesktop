package com.alananasss.kittytune.core

import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

internal class StartupCacheService(
    private val store: StartupCacheStore,
    private val identity: String,
    private val prepare: (() -> Boolean, (StartupCacheStage) -> Unit) -> PreparedStartupCache,
    private val busy: () -> Boolean,
    private val idleMillis: Long = 10_000,
    val status: MutableStateFlow<StartupCacheStage> = MutableStateFlow(StartupCacheStage.OFF),
) : AutoCloseable {
    private val enabled = AtomicBoolean(false)
    private val generation = AtomicLong()
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "startup-cache").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }

    fun setEnabled(value: Boolean) {
        enabled.set(value)
        val token = generation.incrementAndGet()
        if (!value) {
            store.clear()
            status.value = StartupCacheStage.OFF
            return
        }
        status.value = StartupCacheStage.WAITING
        executor.execute {
            fun current() = enabled.get() && generation.get() == token && !Thread.currentThread().isInterrupted
            fun mark(stage: StartupCacheStage) { if (current()) status.value = stage }
            fun busyNow() = runCatching(busy).getOrDefault(true)
            var idleSince = System.nanoTime()
            try {
                if (!current()) return@execute
                if (store.isReady(identity)) { mark(StartupCacheStage.READY); return@execute }
                while (current()) {
                    if (busyNow()) idleSince = System.nanoTime()
                    if (busyNow() || TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - idleSince) < idleMillis) {
                        Thread.sleep(100)
                        continue
                    }
                    try {
                        prepare({ !current() || busyNow() }, ::mark).use { candidate ->
                            if (store.publish(candidate.archive, identity) { current() && !busyNow() }) {
                                mark(StartupCacheStage.READY)
                                return@execute
                            }
                        }
                    } catch (_: CancellationException) {
                        if (!current()) return@execute
                    }
                    idleSince = System.nanoTime()
                    mark(StartupCacheStage.WAITING)
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (error: Exception) {
                System.err.println("Startup cache preparation: ${error.message}")
                mark(StartupCacheStage.FAILED)
            }
        }
    }

    override fun close() {
        enabled.set(false)
        generation.incrementAndGet()
        executor.shutdownNow()
        executor.awaitTermination(2, TimeUnit.SECONDS)
    }
}
