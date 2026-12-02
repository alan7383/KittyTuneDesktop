package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import coil3.PlatformContext
import coil3.SingletonImageLoader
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
 * Hands back what can be rebuilt cheaply: the decoded covers, and every heap page the live data does not need.
 *
 * The covers in Coil's memory cache are native memory the heap limit never sees, and they come back from the
 * disk cache in milliseconds. The heap is the larger part: G1 only shrinks it at the end of a collection
 * cycle, and only down to about three times the live data (`MaxHeapFreeRatio`, 70% free by default) — so a
 * collection alone, measured, gave back nothing at all. While nobody is looking the ratio is tightened, then a
 * cycle is requested. That cycle runs concurrently (the app is launched with `-XX:+ExplicitGCInvokesConcurrent`),
 * so music playing in the background never waits on it.
 *
 * The tight ratio is only safe out of sight. Kept on while the interface allocates it was what forced G1 into
 * full, stop-the-world collections twice a minute (see build.gradle.kts), and a hidden player that is only
 * decoding audio allocates next to nothing. [restoreMemorySizing] puts the defaults back on the way in.
 */
fun releaseMemoryNow() {
    com.alananasss.kittytune.utils.Logger.i("MemoryTrim", "Window put away: releasing memory")
    SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.clear()
    HeapSizing.tighten()
    System.gc()
    com.alananasss.kittytune.utils.NativeMemoryManager.trim()
    WorkingSet.trimSoon()
}

/**
 * Hands the physical pages of a put-away window back to Windows.
 *
 * What the Task Manager shows as an app's memory is its private working set: the pages of it actually in RAM.
 * Hidden, almost none of those are touched — the interface is not drawing, the heap is idle — yet they stayed
 * resident. Emptying the working set moves them to the standby list, from which Windows hands them to whoever
 * needs RAM, or back to us in a soft fault if we touch them first. Music playing in the tray faults back the
 * few pages the decoder uses within a second; the rest only returns when the window is shown again.
 *
 * Delayed because the collection [releaseMemoryNow] asks for runs concurrently: trimming before it finishes
 * would only have the collector fault the heap straight back in.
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
                }.onFailure { com.alananasss.kittytune.utils.Logger.w("MemoryTrim", "Working set trim failed: ${it.message}") }
            } else {
                // Reclaim native buffers freed by Cleaners / JavaCPP once the concurrent GC settles.
                com.alananasss.kittytune.utils.NativeMemoryManager.trim()
            }
        }, "working-set-trim").apply { isDaemon = true; start() }
    }

    fun cancel() {
        pending?.interrupt()
        pending = null
    }
}

/** Gives G1 its usual headroom back, for an interface that is about to allocate again. */
fun restoreMemorySizing() {
    WorkingSet.cancel()
    HeapSizing.restore()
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

    // HotSpot only: the shipped native image has no such bean (it is null there), see NativeYoungGen.
    private val bean: HotSpotDiagnosticMXBean? =
        if (NativeImageFlag.ACTIVE) null
        else runCatching { ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean::class.java) }.getOrNull()
    private val defaultMinFree = runCatching { bean?.getVMOption(MIN_FREE)?.value }.getOrNull()
    private val defaultMaxFree = runCatching { bean?.getVMOption(MAX_FREE)?.value }.getOrNull()

    @Volatile
    private var isTight = false

    @Synchronized
    fun tighten() {
        if (isTight) return
        if (NativeImageFlag.ACTIVE) NativeYoungGen.tighten() else {
            set(MIN_FREE, TIGHT_MIN_FREE)
            set(MAX_FREE, TIGHT_MAX_FREE)
        }
        isTight = true
    }

    @Synchronized
    fun restore() {
        if (!isTight) return
        if (NativeImageFlag.ACTIVE) NativeYoungGen.restore() else {
            defaultMaxFree?.let { set(MAX_FREE, it) }
            defaultMinFree?.let { set(MIN_FREE, it) }
        }
        isTight = false
    }

    private fun set(name: String, value: String) {
        runCatching { bean?.setVMOption(name, value) }
            .onFailure { com.alananasss.kittytune.utils.Logger.w("MemoryTrim", "Could not set $name=$value: ${it.message}") }
    }
}

/**
 * The native image's counterpart of the free ratios. The shipped executable is a GraalVM native image with no
 * HotSpot diagnostic bean, so tightening the ratios did nothing there and a minimised window kept every heap page
 * (seen on macOS). Its Serial collector keeps free heap chunks around up to about the size of the young
 * generation, so the young generation is narrowed while nobody is looking: the full collection that follows then
 * unmaps the excess. A hidden player decoding audio allocates very little, so the small eden costs nothing.
 * [NativeHeapTuning] changes the same option at runtime, which is how we know it can be changed.
 */
private object NativeYoungGen {
    private const val OPTION = "MaxNewSize"
    private const val HIDDEN_BYTES = 8L * 1024 * 1024
    private var before: Long? = null

    fun tighten() {
        runCatching {
            before = org.graalvm.nativeimage.RuntimeOptions.get<Long>(OPTION)
            org.graalvm.nativeimage.RuntimeOptions.set(OPTION, HIDDEN_BYTES)
        }.onFailure { com.alananasss.kittytune.utils.Logger.w("MemoryTrim", "Could not narrow $OPTION: ${it.message}") }
    }

    fun restore() {
        val value = before ?: return
        before = null
        runCatching { org.graalvm.nativeimage.RuntimeOptions.set(OPTION, value) }
            .onFailure { com.alananasss.kittytune.utils.Logger.w("MemoryTrim", "Could not restore $OPTION: ${it.message}") }
    }
}
