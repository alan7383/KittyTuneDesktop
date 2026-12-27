package com.alananasss.kittytune.core

import coil3.PlatformContext
import coil3.SingletonImageLoader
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
 *
 * On Linux it also runs with the window in use, as soon as nothing moves: browsing leaves behind covers that only a
 * collection frees, and up to 100 MB of them stayed for as long as the page was then read or music listened to.
 */
internal object StartupTrim {
    private const val NOT_BEFORE_MS = 25_000L
    private const val GIVE_UP_AFTER_MS = 5 * 60_000L
    private const val SAMPLE_MS = 1_000L
    private const val QUIET_SAMPLES = 4

    private const val AWAY_CHECK_MS = 20_000L
    private const val AWAY_INTERVAL_MS = 60_000L
    private const val AWAY_GARBAGE_BYTES = 12L * 1024 * 1024

    /** Linux: resident code and library pages above which they are given back (playing alone needs about 60 MB). */
    private const val AWAY_FILE_BYTES = 75L * 1024 * 1024

    /**
     * Linux: growth since the last collection that is worth one even with the window in use. Covers pushed out of the
     * image cache wait for a collection to be freed, and being native memory they never bring one about.
     */
    private const val IN_USE_GROWTH_BYTES = 40L * 1024 * 1024
    private const val IN_USE_INTERVAL_MS = 120_000L

    /** Linux: the same, for when nothing is going on ([waitForStill]): worth doing for less, and sooner. */
    private const val STILL_GROWTH_BYTES = 10L * 1024 * 1024
    private const val STILL_INTERVAL_MS = 20_000L
    private const val STILL_CHECK_MS = 5_000L
    private const val STILL_SAMPLES = 4

    /** Share of one core. Playing with the window open takes about 12 %, scrolling 50 %. */
    private const val STILL_CPU = 0.25

    /** Linux: covers kept once the page has settled, on top of those it shows: the last screens to scroll back to. */
    private const val STILL_COVER_BYTES = 12L * 1024 * 1024

    /** Linux: private memory above which the idle part is moved to swap again. Playing brings back about 20 MB. */
    private const val AWAY_PRIVATE_BYTES = 24L * 1024 * 1024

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
                var lastRelease = last
                var lastPageOut = last
                var awayHandled = false
                var keptPrivate = LinuxWorkingSet.residentPrivateBytes()
                while (true) {
                    if (isLinuxPlatform()) {
                        repeat((AWAY_CHECK_MS / STILL_CHECK_MS).toInt()) {
                            Thread.sleep(STILL_CHECK_MS)
                            val now = LinuxWorkingSet.residentPrivateBytes()
                            if (now < keptPrivate) keptPrivate = now
                            if (now - keptPrivate > STILL_GROWTH_BYTES &&
                                (System.nanoTime() - last) / 1_000_000 >= STILL_INTERVAL_MS && !isUnseen() && waitForStill()
                            ) {
                                SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.trimToSize(STILL_COVER_BYTES)
                                collect("in use, still")
                                last = System.nanoTime()
                                lastRelease = last
                                kept = used()
                                keptPrivate = LinuxWorkingSet.residentPrivateBytes()
                            }
                        }
                    } else {
                        Thread.sleep(AWAY_CHECK_MS)
                    }
                    if (!isUnseen()) {
                        awayHandled = false
                        NativeHeapTuning.restoreYoungGeneration() // normally done already, as the focus came back
                    } else if (!awayHandled && waitForQuiet() && isUnseen()) {
                        // Once each time the app is left: what was kept in case the user went back to it.
                        releaseCaches()
                        releaseIdleResources()
                        shrinkWhileUnseen()
                        collect("left")
                        LinuxWorkingSet.eraseWindowBuffers(::isUnseen)
                        LinuxWorkingSet.pageOut(::isUnseen)
                        awayHandled = true
                        last = System.nanoTime()
                        lastPageOut = last
                        lastRelease = last
                        kept = used()
                        keptPrivate = LinuxWorkingSet.residentPrivateBytes()
                        continue
                    }
                    // Again each time: a visit shorter than this loop's step restores the size without being seen here.
                    if (awayHandled) shrinkWhileUnseen()
                    if (isLinuxPlatform() && !awayHandled &&
                        LinuxWorkingSet.residentPrivateBytes() - keptPrivate > IN_USE_GROWTH_BYTES &&
                        (System.nanoTime() - last) / 1_000_000 >= IN_USE_INTERVAL_MS && waitForQuiet()
                    ) {
                        collect("in use")
                        last = System.nanoTime()
                        lastRelease = last
                        kept = used()
                        keptPrivate = LinuxWorkingSet.residentPrivateBytes()
                        continue
                    }
                    val now = used()
                    if (now < kept) kept = now // someone else collected
                    if (isLinuxPlatform() && LinuxWorkingSet.residentFileBytes() > AWAY_FILE_BYTES &&
                        (System.nanoTime() - lastRelease) / 1_000_000 >= AWAY_INTERVAL_MS && isUnseen()
                    ) {
                        LinuxWorkingSet.release()
                        lastRelease = System.nanoTime()
                    }
                    // Not before "left" is done: a window that has just lost the focus is often about to get it back.
                    if (isLinuxPlatform() && awayHandled && LinuxWorkingSet.residentPrivateBytes() > AWAY_PRIVATE_BYTES &&
                        (System.nanoTime() - lastPageOut) / 1_000_000 >= AWAY_INTERVAL_MS && isUnseen()
                    ) {
                        LinuxWorkingSet.pageOut(::isUnseen)
                        lastPageOut = System.nanoTime()
                    }
                    if (now - kept < AWAY_GARBAGE_BYTES) continue
                    if ((System.nanoTime() - last) / 1_000_000 < AWAY_INTERVAL_MS || !isUnseen()) continue
                    if (!waitForQuiet() || !isUnseen()) continue
                    releaseCaches() // what a page still loading, or a new track, has brought since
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

    private fun shrinkWhileUnseen() {
        NativeHeapTuning.shrinkYoungGeneration()
        if (!isUnseen()) NativeHeapTuning.restoreYoungGeneration() // came back in between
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

    /** False at the first sign of anything going on: scrolling, a page loading, an animation at full speed. */
    private fun waitForStill(): Boolean {
        repeat(STILL_SAMPLES) {
            if (SmoothMotion.onScreen) return false
            val usedBefore = used()
            val cpuBefore = LinuxWorkingSet.cpuTimeMs()
            Thread.sleep(SAMPLE_MS)
            if (used() - usedBefore > QUIET_BYTES) return false
            if (LinuxWorkingSet.cpuTimeMs() - cpuBefore > SAMPLE_MS * STILL_CPU) return false
        }
        return !SmoothMotion.onScreen
    }

    /** Nothing here is lost: covers, playlists and glyphs are read back from disk, an older profile asked for again. */
    internal fun releaseCaches() {
        // The covers on screen are held by what draws them: only those kept for scrolling back go.
        SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.clear()
        com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.cache.releaseMemory()
        com.alananasss.kittytune.ui.library.PlaylistDetailCache.releaseMemory()
        // Without a window, there is no "back" to come from.
        val windowGone = com.alananasss.kittytune.MainWindowHandle.window == null
        com.alananasss.kittytune.ui.profile.ProfileViewModel.releaseMemory(keepLast = !windowGone)
        if (windowGone) com.alananasss.kittytune.ui.pet.PetBarFrames.clear()
        com.alananasss.kittytune.ui.theme.TextCaches.release()
    }

    /** Once each time the app is left: these cost a little to have again (a TLS handshake, some pages of the database). */
    internal fun releaseIdleResources() {
        // Closing a TLS connection writes to it: never on the thread that draws.
        Thread({ com.alananasss.kittytune.data.network.ProxyManager.closeIdleConnections() }, "close-idle-connections")
            .apply { isDaemon = true; start() }
        com.alananasss.kittytune.data.local.AppDatabase.releaseMemory()
    }

    private fun collect(reason: String) {
        val before = used()
        val from = System.nanoTime()
        NativeHeapTuning.collectIdleHeap()
        val tookMs = (System.nanoTime() - from) / 1_000_000
        com.alananasss.kittytune.utils.NativeMemoryManager.trim()
        LinuxWorkingSet.refuseHugePages()
        LinuxWorkingSet.release()
        Logger.i("StartupTrim", "Heap ${before shr 20} -> ${used() shr 20} MB in $tookMs ms, $reason")
    }

    private val isWindows = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)

    /** Another app has the focus or the window is in the tray, and neither the mini player nor the desktop pet is out. */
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
        // Closed to the tray, the window is gone altogether.
        val window = com.alananasss.kittytune.MainWindowHandle.window ?: return true
        return !window.focusFlow.value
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
