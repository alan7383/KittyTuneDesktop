package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.alananasss.kittytune.utils.Logger
import com.sun.management.HotSpotDiagnosticMXBean
import java.lang.management.ManagementFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** How long the window has to stay put away before its memory is given back, so a quick minimise costs nothing. */
private const val TRIM_AFTER_HIDDEN_MS = 10_000L

/**
 * Gives memory back while the window is minimised or closed to the tray.
 *
 * A player spends most of its life out of sight, and it held on to about a gigabyte there all the same
 * (issue #66). See [releaseMemoryNow] for what is returned, and [restoreMemorySizing] for undoing it.
 *
 * Only minimising and hiding count. A window merely covered by another is a click away and keeps its caches.
 */
@Composable
fun TrimMemoryWhileHidden(window: dev.nucleusframework.application.NucleusWindow, visible: Boolean) {
    TrackWindowShown(window, visible)
    val currentVisible by rememberUpdatedState(visible)
    // Worked out in one coroutine from flows and native queries, never from composition: a minimised window
    // draws no frames, so it does not recompose either, and an effect keyed on "put away" would only restart
    // once the window came back — the trim never ran while minimised. Tao's minimise callback is not reliable
    // on every system either, so while the window has no focus (minimising always takes it) the system is
    // asked directly once a second, as rememberWindowSeenFlow does.
    LaunchedEffect(window) {
        val shown = WindowShownRegistry.flowOf(window)
        combine(shown, window.focusFlow) { s, f -> s && f }
            .distinctUntilChanged()
            .collectLatest { onScreenAndFocused ->
                if (onScreenAndFocused) {
                    restoreMemorySizing()
                    return@collectLatest
                }
                var awaySince = -1L
                var trimmed = false
                while (true) {
                    val putAway = !currentVisible || !window.isShowingOnScreen()
                    val now = System.currentTimeMillis()
                    if (!putAway) {
                        if (trimmed) restoreMemorySizing()
                        awaySince = -1L
                        trimmed = false
                    } else if (awaySince < 0) {
                        awaySince = now
                    } else if (!trimmed && now - awaySince >= TRIM_AFTER_HIDDEN_MS) {
                        releaseMemoryNow()
                        trimmed = true
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
    }
}

private const val POLL_INTERVAL_MS = 1_000L

/**
 * Clears decoded covers, then collects the heap and releases unused native allocations.
 *
 * The native image caps the Serial GC's free chunk reserve for the collection only. On HotSpot,
 * the free ratios stay tightened until [restoreMemorySizing] gives the visible window its headroom back.
 */
fun releaseMemoryNow() {
    Logger.i("MemoryTrim", "Window put away: releasing memory")
    // Again even if the app was left before: closing the window has just freed what they were kept for.
    runCatching {
        StartupTrim.releaseCaches()
        StartupTrim.releaseIdleResources()
    }.onFailure { Logger.w("MemoryTrim", "Could not release every cache: ${it.message}") }
    if (NativeImageFlag.ACTIVE) {
        NativeHeapTuning.shrinkYoungGeneration()
        val committedBefore = if (Logger.isDebug) committedHeapMiB() else null
        NativeHeapTuning.collectIdleHeap()
        if (committedBefore != null) {
            committedHeapMiB()?.let { committedAfter ->
                Logger.i("MemoryTrim", "Committed Java heap: $committedBefore -> $committedAfter MiB")
            }
        }
    } else {
        HeapSizing.tighten()
        System.gc()
    }
    com.alananasss.kittytune.utils.NativeMemoryManager.trim()
    WorkingSet.trimSoon()
}

private fun committedHeapMiB(): Long? = runCatching {
    ManagementFactory.getMemoryMXBean().heapMemoryUsage.committed / (1024 * 1024)
}.getOrNull()

/**
 * Hands the physical pages of a put-away window back to Windows.
 *
 * What the Task Manager shows as an app's memory is its private working set: the pages of it actually in RAM.
 * Hidden, almost none of those are touched — the interface is not drawing, the heap is idle — yet they stayed
 * resident. Emptying the working set moves them to the standby list, from which Windows hands them to whoever
 * needs RAM, or back to us in a soft fault if we touch them first. Music playing in the tray faults back the
 * few pages the decoder uses within a second; the rest only returns when the window is shown again.
 *
 * The delay gives concurrent collection and native reference cleanup time to finish.
 */
private object WorkingSet {
    private const val TRIM_DELAY_MS = 8_000L
    private val isWindows = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)
    private val isLinux = System.getProperty("os.name", "").lowercase().contains("linux")
    private val isMac = System.getProperty("os.name", "").lowercase().let { it.contains("mac") || it.contains("darwin") }

    /** jna-platform's Kernel32 does not map this one. */
    private interface WorkingSetApi : com.sun.jna.win32.StdCallLibrary {
        fun SetProcessWorkingSetSize(process: com.sun.jna.Pointer, minimum: Long, maximum: Long): Boolean
    }

    @Volatile
    private var pending: Thread? = null

    fun trimSoon() {
        if ((!isWindows && !isLinux && !isMac) || pending?.isAlive == true) return
        pending = Thread({
            try {
                Thread.sleep(TRIM_DELAY_MS)
            } catch (_: InterruptedException) {
                return@Thread // shown again before the trim: leave its pages where they are
            }
            if (isWindows) {
                runCatching {
                    val api = com.sun.jna.Native.load("kernel32", WorkingSetApi::class.java)
                    // GetCurrentProcess() is the pseudo-handle -1, and (SIZE_T)-1 for both bounds is the documented
                    // way to empty the working set. SIZE_T is 64-bit on the only Windows we ship for.
                    api.SetProcessWorkingSetSize(com.sun.jna.Pointer(-1L), -1L, -1L)
                }.onFailure { Logger.w("MemoryTrim", "Working set trim failed: ${it.message}") }
            } else {
                // Reclaim native buffers freed by Cleaners / JavaCPP once the concurrent GC settles.
                com.alananasss.kittytune.utils.NativeMemoryManager.trim()
                LinuxWorkingSet.release()
                val worker = Thread.currentThread()
                LinuxWorkingSet.pageOut { !worker.isInterrupted } // interrupted when the window is shown again
            }
        }, "working-set-trim").apply { isDaemon = true; start() }
    }

    fun cancel() {
        pending?.interrupt()
        pending = null
    }
}

/** Cancels pending reclamation and restores the HotSpot heap ratios for the visible window. */
fun restoreMemorySizing() {
    WorkingSet.cancel()
    NativeHeapTuning.restoreYoungGeneration()
    if (!NativeImageFlag.ACTIVE) HeapSizing.restore()
}

/**
 * The two heap free ratios, which HotSpot lets a running process change. Min is lowered before Max on the
 * way down and raised after it on the way up, since the JVM refuses a minimum above the maximum.
 */
private object HeapSizing {
    private const val MIN_FREE = "MinHeapFreeRatio"
    private const val MAX_FREE = "MaxHeapFreeRatio"
    private const val TIGHT_MIN_FREE = "5"
    private const val TIGHT_MAX_FREE = "15"

    private val bean = runCatching {
        ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean::class.java)
    }.getOrNull()
    private val defaultMinFree = runCatching { bean?.getVMOption(MIN_FREE)?.value }.getOrNull()
    private val defaultMaxFree = runCatching { bean?.getVMOption(MAX_FREE)?.value }.getOrNull()

    @Volatile
    private var isTight = false

    @Synchronized
    fun tighten() {
        if (isTight) return
        set(MIN_FREE, TIGHT_MIN_FREE)
        set(MAX_FREE, TIGHT_MAX_FREE)
        isTight = true
    }

    @Synchronized
    fun restore() {
        if (!isTight) return
        defaultMaxFree?.let { set(MAX_FREE, it) }
        defaultMinFree?.let { set(MIN_FREE, it) }
        isTight = false
    }

    private fun set(name: String, value: String) {
        runCatching { bean?.setVMOption(name, value) }
            .onFailure { Logger.w("MemoryTrim", "Could not set $name=$value: ${it.message}") }
    }
}
