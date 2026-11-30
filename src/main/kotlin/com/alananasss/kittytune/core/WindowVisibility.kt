package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Whether anyone can currently see the window this composition is in.
 *
 * Decorative animations that run for as long as music plays (the wavy seek bar) read this to stop when
 * nobody can see them: every frame they request repaints the whole window, so a hidden player was
 * still rendering at 60 fps. Defaults to true, so a window that does not provide it animates as before.
 */
val LocalWindowSeen = compositionLocalOf { true }

/**
 * The same answer as [LocalWindowSeen], live: it changes even while the window composes nothing.
 *
 * A minimised window draws no frames, and so recomposes nothing either: a [LocalWindowSeen] going false at that
 * moment never reaches the effects keyed on it, and everything it was meant to park (the ambient pulse, the
 * pet, the playhead) went on running for as long as the window stayed minimised. Loops that tick on their own
 * wait on this instead.
 */
val LocalWindowSeenFlow = staticCompositionLocalOf<StateFlow<Boolean>> { MutableStateFlow(true) }

/**
 * Whether the window has the keyboard focus (from Nucleus's own focus flow). Decorations that are pleasant but
 * costly, like the moving wave of the seek bar, hold still while another app is in front.
 */
val LocalWindowFocused = compositionLocalOf { true }

/**
 * [window]'s focus as Nucleus reports it, corrected once at start-up on Windows.
 *
 * Nucleus starts the flow at "active" and only changes it on a focus event, so a window that never came to the
 * front (opened behind another app, or from the tray) read as focused until the user clicked it.
 */
@Composable
fun rememberWindowFocused(window: dev.nucleusframework.application.NucleusWindow): Boolean {
    val focused = remember(window) { androidx.compose.runtime.mutableStateOf(window.focusFlow.value) }
    LaunchedEffect(window) {
        launch { window.focusFlow.collect { focused.value = it } }
        if (isWindows) {
            delay(1_000)
            val ours = window.hwnd()
            if (ours != null && window.focusFlow.value) {
                val foreground = runCatching { User32.INSTANCE.GetForegroundWindow() }.getOrNull()
                if (foreground != null && foreground != ours) focused.value = false
            }
        }
    }
    return focused.value
}

/** Suspends until the window can be seen again (at once when it can). */
suspend fun StateFlow<Boolean>.awaitSeen() {
    if (!value) first { it }
}

private const val RECHECK_INTERVAL_MS = 1_000L

/**
 * Tracks [window]'s visibility to the user, deliberately erring towards "seen".
 *
 * Losing focus is *not* enough to count as hidden: with two monitors the player commonly sits on one
 * while the user works on the other. Hidden means minimised, closed to the tray, or — on Windows — the
 * foreground window sits above this one in z-order and covers it completely.
 *
 * Worked out in one coroutine from flows rather than from composition, so that it keeps up while the window
 * draws nothing (see [LocalWindowSeenFlow]). Provide both: `LocalWindowSeen provides flow.collectAsState()`.
 */
@Composable
fun rememberWindowSeenFlow(window: dev.nucleusframework.application.NucleusWindow, visible: Boolean = true): StateFlow<Boolean> {
    TrackWindowShown(window, visible)
    val seen = remember(window) { MutableStateFlow(true) }
    LaunchedEffect(window) {
        val shown = WindowShownRegistry.flowOf(window)
        val notCovered = MutableStateFlow(true)
        coroutineScope {
            // Another app being moved over us or maximised raises no event on our side, so while we are in the
            // background the answer is refreshed once a second. A handful of Win32 calls, nothing more. Minimising
            // takes the focus away, so this is also what notices a minimise every callback missed.
            launch {
                combine(shown, window.focusFlow) { s, f -> s && !f }
                    .distinctUntilChanged()
                    .collectLatest { inBackground ->
                        if (!inBackground) {
                            notCovered.value = true
                            return@collectLatest
                        }
                        while (true) {
                            notCovered.value = !window.isMinimizedNow() && !isCoveredByForegroundWindow(window)
                            delay(RECHECK_INTERVAL_MS)
                        }
                    }
            }
            combine(shown, window.focusFlow, notCovered) { s, f, nc -> s && (f || nc) }
                .collect { seen.value = it }
        }
    }
    return seen
}

private val isWindows = System.getProperty("os.name").lowercase().contains("win")

/**
 * True when the foreground window is above [window] in z-order and its bounds contain [window]'s —
 * a maximised browser on the same monitor, say. A foreground window on another monitor, or one that
 * only overlaps, leaves the player visible. The desktop is never "above": it sits at the bottom of
 * the z-order even while it has focus, which the walk below accounts for.
 */
private fun isCoveredByForegroundWindow(window: dev.nucleusframework.application.NucleusWindow): Boolean {
    if (!isWindows) return false
    return runCatching {
        val user32 = User32.INSTANCE
        val ours = window.hwnd() ?: return false
        val foreground = user32.GetForegroundWindow() ?: return false
        if (foreground == ours || !user32.IsWindowVisible(foreground)) return false
        if (!isAbove(foreground, ours)) return false

        val fgRect = WinDef.RECT().also { user32.GetWindowRect(foreground, it) }
        val ourRect = WinDef.RECT().also { user32.GetWindowRect(ours, it) }
        // Windows adds invisible resize borders to GetWindowRect; a few pixels of slack absorbs them.
        val slack = 16
        fgRect.left <= ourRect.left + slack && fgRect.top <= ourRect.top + slack &&
            fgRect.right >= ourRect.right - slack && fgRect.bottom >= ourRect.bottom - slack
    }.getOrDefault(false)
}

private fun isAbove(upper: WinDef.HWND, lower: WinDef.HWND): Boolean {
    val user32 = User32.INSTANCE
    var next = user32.GetWindow(upper, WinDef.DWORD(WinUser.GW_HWNDNEXT.toLong()))
    // Bounded: a desktop has a few hundred top-level windows at most.
    repeat(4_096) {
        if (next == null) return false
        if (next == lower) return true
        next = user32.GetWindow(next, WinDef.DWORD(WinUser.GW_HWNDNEXT.toLong()))
    }
    return false
}
