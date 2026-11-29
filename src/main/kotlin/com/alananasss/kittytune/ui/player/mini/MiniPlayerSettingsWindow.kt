package com.alananasss.kittytune.ui.player.mini

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import com.alananasss.kittytune.core.tao
import com.alananasss.kittytune.core.raiseAboveTopmost
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.FloatingComposeWindow
import com.alananasss.kittytune.ui.profile.MiniPlayerSettingsList
import com.alananasss.kittytune.ui.theme.KittyTuneTheme
import androidx.compose.material3.IconButtonDefaults

private const val SETTINGS_WIDTH = 480
private const val SETTINGS_HEIGHT = 620

/** The middle of the usable area of the monitor [window] is on, for a window of this size. */
private fun centredOnScreenOf(window: dev.nucleusframework.application.NucleusWindow?, width: Int, height: Int): WindowPosition {
    val near = window?.boundsOnScreen() ?: return WindowPosition(Alignment.Center)
    val usable = com.alananasss.kittytune.core.ScreenGeometry.usableAt(near.x.toInt(), near.y.toInt(), window.tao)
    val x = usable.x + (usable.width - width) / 2
    val y = usable.y + (usable.height - height) / 2
    return WindowPosition(x.dp, y.dp)
}

/** Material's emphasized-decelerate curve: arrives quickly and settles. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private const val ENTER_MS = 260
private const val EXIT_MS = 150

/**
 * The mini player's settings, opened from its right-click menu, in a window of their own — a dialog
 * inside the mini player would be clipped to its few dozen dp just as the old menu was.
 *
 * Drawn as the app's own card rather than an OS dialog, so it can open the way the app's dialogs do:
 * fading in while it grows from 92 %, and reversing on close. The title row drags the window.
 *
 * A tool window from creation (no taskbar button, no Alt+Tab entry). Once it is showing it is raised above
 * the mini player's topmost window with `SetForegroundWindow` on Windows, so it actually takes clicks
 * (issue #76).
 */
@Composable
fun MiniPlayerSettingsWindow(onClose: () -> Unit, nearWindow: dev.nucleusframework.application.NucleusWindow? = null) {
    val prefs = remember { PlayerPreferences() }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    // On the monitor the mini player is on, not on the main one: opened from a mini player on a second screen,
    // the settings came up on the first (issue #66).
    val state = rememberWindowState(
        position = remember(nearWindow) { centredOnScreenOf(nearWindow, SETTINGS_WIDTH, SETTINGS_HEIGHT) },
        size = DpSize(SETTINGS_WIDTH.dp, SETTINGS_HEIGHT.dp),
    )

    // Starts hidden: the tool-window style and transparent background are set before the first map,
    // so there is no hide/show cycle (which froze the window, issue #66) and no taskbar button flash.
    var windowReady by remember { mutableStateOf(false) }

    // Closing plays the exit first; the window goes once the card has gone.
    LaunchedEffect(shown.currentState, shown.isIdle) {
        if (shown.isIdle && !shown.currentState && !shown.targetState) onClose()
    }
    val requestClose = { shown.targetState = false }
    // Opaque where a transparent window froze the app (RTSS); see FloatingWindowCompat.
    val compat = remember { com.alananasss.kittytune.core.FloatingWindowCompat.opaque }

    FloatingComposeWindow(
        onCloseRequest = requestClose,
        state = state,
        visible = windowReady,
        transparent = !compat,
        // Above its own mini player: that window is TOPMOST while pinned, so a normal
        // settings window could open underneath it and take clicks meant for it.
        alwaysOnTop = true,
        resizable = false,
        title = str("mini_player_settings_title"),
        closeOnEscape = true,
    ) {
        com.alananasss.kittytune.core.KeepRoundedRegion(window, enabled = compat, inset = 12.0) { 24.0 }
        LaunchedEffect(window) { windowReady = true }

        // Above the mini player's topmost window, and with the keyboard: the user just clicked in our process,
        // so the foreground is ours to give.
        LaunchedEffect(window) {
            kotlinx.coroutines.delay(30)
            runCatching { window.raiseAboveTopmost() }
            // Refused on the first try while the shell still sees the dismissed menu as the foreground.
            kotlinx.coroutines.delay(60)
            runCatching { window.raiseAboveTopmost() }
        }

        KittyTuneTheme {
            Box(Modifier.fillMaxSize().padding(12.dp)) {
                AnimatedVisibility(
                    visibleState = shown,
                    enter = fadeIn(tween(ENTER_MS / 2)) +
                        scaleIn(tween(ENTER_MS, easing = EmphasizedDecelerate), initialScale = 0.92f),
                    exit = fadeOut(tween(EXIT_MS)) + scaleOut(tween(EXIT_MS), targetScale = 0.96f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)) {
                            Box(Modifier.pointerInput(window) { awaitEachGesture { awaitFirstDown(); com.alananasss.kittytune.core.LinuxWindowHelper.startNativeMove(window) } }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(str("mini_player_settings_title"), style = MaterialTheme.typography.headlineSmall)
                                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = requestClose) {
                                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                                    }
                                }
                            }
                            MiniPlayerSettingsList(prefs, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
