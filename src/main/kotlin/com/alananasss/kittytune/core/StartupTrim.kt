package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger

/**
 * Gives back, once, what the start of the app leaves behind (native build).
 *
 * Starting reads the library, the home page, the sync log and some forty artists' releases: most of it is thrown
 * away at once, but whatever was still in use when a collection passed had moved to the old generation, and
 * nothing collects that again until it has doubled. A session that only plays music kept it for hours.
 *
 * One full collection settles it, when nothing is going on: after the loading, and not while something
 * (scrolling, a page opening) is allocating. It stops the app for a few hundredths of a second, far inside the
 * sound already queued on the output line.
 */
internal object StartupTrim {
    private const val NOT_BEFORE_MS = 25_000L
    private const val GIVE_UP_AFTER_MS = 5 * 60_000L
    private const val SAMPLE_MS = 1_000L
    private const val QUIET_SAMPLES = 4

    /** Playing with the window open allocates well under this each second; loading and scrolling, well over. */
    private const val QUIET_BYTES = 24L * 1024 * 1024

    fun start() {
        if (!NativeImageFlag.ACTIVE) return
        Thread({
            try {
                Thread.sleep(NOT_BEFORE_MS)
                val runtime = Runtime.getRuntime()
                fun used() = runtime.totalMemory() - runtime.freeMemory()
                val quiet = QuietDetector(QUIET_BYTES, QUIET_SAMPLES)
                val deadline = System.nanoTime() + GIVE_UP_AFTER_MS * 1_000_000
                while (!quiet.sample(used())) {
                    if (System.nanoTime() > deadline) return@Thread // busy all along: the next trim is the window's
                    Thread.sleep(SAMPLE_MS)
                }
                val before = used()
                val from = System.nanoTime()
                NativeHeapTuning.collectIdleHeap()
                val tookMs = (System.nanoTime() - from) / 1_000_000
                com.alananasss.kittytune.utils.NativeMemoryManager.trim()
                Logger.i("StartupTrim", "Heap ${before shr 20} -> ${used() shr 20} MB in $tookMs ms")
            } catch (_: InterruptedException) {
            } catch (_: Throwable) {
                // Only a saving: never a reason to take the app down.
            }
        }, "kittytune-startup-trim").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }
}

/** True once [samples] readings in a row grew by less than [limit]. A drop is a collection passing: not counted. */
internal class QuietDetector(private val limit: Long, private val samples: Int) {
    private var last = -1L
    private var calm = 0

    fun sample(used: Long): Boolean {
        val growth = used - last
        if (last >= 0 && growth >= 0) calm = if (growth < limit) calm + 1 else 0
        last = used
        return calm >= samples
    }
}
