package com.alananasss.kittytune.data

/** Queued writers check a monotonic generation instead of holding stale snapshots across a clear. */
internal class SaveGeneration {
    private val latest = java.util.concurrent.atomic.AtomicLong()
    fun request(): Long = latest.incrementAndGet()
    fun isCurrent(ticket: Long): Boolean = latest.get() == ticket
}
