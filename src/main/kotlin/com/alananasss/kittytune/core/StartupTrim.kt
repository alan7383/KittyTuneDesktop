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
 *
 * Later, playing alone slowly fills the young generation again, whose pages then stay resident. The same
 * collection runs while another app has the focus: KittyTune's decorations are frozen there already, so nobody
 * can see it stop. Never with a floating window of ours on screen, which keeps moving.
 */
internal object StartupTrim {
    private const val NOT_BEFORE_MS = 25_000L
    private const val GIVE_UP_AFTER_MS = 5 * 60_000L
    private const val SAMPLE_MS = 1_000L
    private const val QUIET_SAMPLES = 4

    private const val AWAY_CHECK_MS = 20_000L
    private const val AWAY_INTERVAL_MS = 60_000L
    private const val AWAY_GARBAGE_BYTES = 12L * 1024 * 1024

    /** Playing with the window open allocates well under this each second; loading and scrolling, well over. */
    private const val QUIET_BYTES = 24L * 1024 * 1024

    fun start() {
        if (!NativeImageFlag.ACTIVE) return
        Thread({
            try {
                Thread.sleep(NOT_BEFORE_MS)
                if (waitForQuiet()) collect("after startup")
                var last = System.nanoTime()
                var kept = used()
                while (true) {
                    Thread.sleep(AWAY_CHECK_MS)
                    val now = used()
                    if (now < kept) kept = now // someone else collected
                    if (now - kept < AWAY_GARBAGE_BYTES) continue
                    if ((System.nanoTime() - last) / 1_000_000 < AWAY_INTERVAL_MS || !isUnseen()) continue
                    if (!waitForQuiet() || !isUnseen()) continue
                    collect("while away")
                    last = System.nanoTime()
                    kept = used()
                }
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

    private fun used(): Long = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }

    /** False when the app stayed busy all along. */
    private fun waitForQuiet(): Boolean {
        val quiet = QuietDetector(QUIET_BYTES, QUIET_SAMPLES)
        val deadline = System.nanoTime() + GIVE_UP_AFTER_MS * 1_000_000
        while (!quiet.sample(used())) {
            if (System.nanoTime() > deadline) return false
            Thread.sleep(SAMPLE_MS)
        }
        return true
    }

    private fun collect(reason: String) {
        val before = used()
        val from = System.nanoTime()
        NativeHeapTuning.collectIdleHeap()
        val tookMs = (System.nanoTime() - from) / 1_000_000
        com.alananasss.kittytune.utils.NativeMemoryManager.trim()
        Logger.i("StartupTrim", "Heap ${before shr 20} -> ${used() shr 20} MB in $tookMs ms, $reason")
    }

    private val isWindows = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)

    /** Another app has the focus, and neither the mini player nor the desktop pet is out. */
    private fun isUnseen(): Boolean {
        if (com.alananasss.kittytune.data.local.PlayerPreferences().getMiniPlayerEnabled()) return false
        with(com.alananasss.kittytune.ui.pet.PetWindowState) {
            // In the player bar or inside the app, the cat is frozen along with the rest.
            if (visible && placement == com.alananasss.kittytune.ui.pet.PetPlacement.DESKTOP) return false
        }
        if (isWindows) {
            // Asked of Windows itself: Tao reports a window that opened behind another one as focused.
            val user32 = com.sun.jna.platform.win32.User32.INSTANCE
            val foreground = user32.GetForegroundWindow() ?: return false
            val owner = com.sun.jna.ptr.IntByReference()
            user32.GetWindowThreadProcessId(foreground, owner)
            return owner.value.toLong() != ProcessHandle.current().pid()
        }
        return com.alananasss.kittytune.MainWindowHandle.window?.focusFlow?.value == false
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
