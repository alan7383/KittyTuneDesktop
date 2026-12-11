@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.alananasss.kittytune.ui.player.mini

import com.alananasss.kittytune.ui.player.lyrics.withEvenWords
import com.alananasss.kittytune.core.tao
import androidx.compose.ui.composed
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import com.alananasss.kittytune.ui.theme.withUiScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.alananasss.kittytune.core.Prefs
import androidx.compose.material3.Text
import androidx.compose.runtime.State
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.MiniPlayerContentMode
import com.alananasss.kittytune.data.local.MiniPlayerStyle
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricWord
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.alananasss.kittytune.core.LinuxWindowHelper
import com.alananasss.kittytune.ui.common.FloatingComposeWindow
import com.alananasss.kittytune.ui.theme.KittyTuneTheme

/**
 * Moves a floating window with the pointer. The move is the window manager's own (Tao's `dragWindow`): smooth at
 * the monitor's refresh rate, across monitors with different scales, and the only way at all on native Wayland,
 * where a client cannot place its windows. The system's move loop eats the button release, so the drag is
 * over as far as this handler is concerned as soon as it has been handed over; the new position comes back
 * through the window state.
 */
internal class WindowDragHandler(
    private val window: dev.nucleusframework.application.NucleusWindow,
    private val onDragStart: () -> Unit,
    private val onDragEnd: () -> Unit,
) {
    internal val isDragging: Boolean get() = isDraggingInternal
    private var isDraggingInternal = false

    fun startDrag() {
        if (isDraggingInternal) return
        isDraggingInternal = true
        onDragStart()
        val started = com.alananasss.kittytune.core.LinuxWindowHelper.startNativeMove(window)
        if (!loggedDragPath) {
            loggedDragPath = true
            println("MiniPlayer: drag via " + (if (started) "native WM move" else "nothing (no native window)") +
                " (wayland=${com.alananasss.kittytune.core.LinuxWindowHelper.isWayland})")
        }
        stopDrag()
    }

    fun stopDrag() {
        if (!isDraggingInternal) return
        isDraggingInternal = false
        onDragEnd()
    }

    fun cleanup() {
        stopDrag()
    }
}

private var loggedDragPath = false

/** At most one native resize per frame: faster only churns the compositor. */
private const val MANUAL_MOVE_MIN_INTERVAL_NS = 16_000_000L

/**
 * A floating mini-player for lyrics that stays on top of windows.
 *
 * Designed to be placed near the taskbar, top of the screen or anywhere on the desktop.
 * It shows the single line being sung in real time, with smooth word karaoke fill.
 * When a line is longer than the display width, it breaks it into natural readable chunks
 * and smoothly advances to show the next part of the line as playback progresses through it.
 */
@Composable
fun MiniLyricsPlayerWindow(
    viewModel: PlayerViewModel,
    isAppFullScreen: Boolean = false,
    onOpenMainWindow: () -> Unit = {},
) {
    val prefs = remember { PlayerPreferences() }
    val miniPlayerStyle by prefs.miniPlayerStyleFlow().collectAsState(initial = prefs.getMiniPlayerStyle())
    val contentMode by prefs.miniPlayerContentModeFlow().collectAsState(initial = prefs.getMiniPlayerContentMode())
    val transparentBg by prefs.miniPlayerTransparentBgFlow().collectAsState(initial = prefs.getMiniPlayerTransparentBg())
    val prefsSnapshot by Prefs.flow.collectAsState()
    val blankWhenIdle = remember(prefsSnapshot) { prefs.getMiniPlayerBlankWhenIdle() }
    val isElongated = miniPlayerStyle == MiniPlayerStyle.ELONGATED

    val minW = if (isElongated) PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_WIDTH else PlayerPreferences.MINI_PLAYER_MIN_WIDTH
    val maxW = if (isElongated) PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_WIDTH else PlayerPreferences.MINI_PLAYER_MAX_WIDTH
    val minH = if (isElongated) PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_HEIGHT else PlayerPreferences.MINI_PLAYER_MIN_HEIGHT
    val maxH = if (isElongated) PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_HEIGHT else PlayerPreferences.MINI_PLAYER_MAX_HEIGHT

    val initialX = remember {
        if (prefs.getMiniPlayerStyle() == MiniPlayerStyle.ELONGATED) prefs.getMiniPlayerElongatedX()
        else prefs.getMiniPlayerX()
    }
    val initialY = remember {
        if (prefs.getMiniPlayerStyle() == MiniPlayerStyle.ELONGATED) prefs.getMiniPlayerElongatedY()
        else prefs.getMiniPlayerY()
    }
    val initialWidth = remember {
        if (prefs.getMiniPlayerStyle() == MiniPlayerStyle.ELONGATED) prefs.getMiniPlayerElongatedWidth()
        else prefs.getMiniPlayerWidth()
    }
    val initialHeight = remember {
        if (prefs.getMiniPlayerStyle() == MiniPlayerStyle.ELONGATED) prefs.getMiniPlayerElongatedHeight()
        else prefs.getMiniPlayerHeight()
    }

    val windowState = rememberWindowState(
        size = DpSize(initialWidth.dp, initialHeight.dp),
        position = if (initialX != null && initialY != null) {
            WindowPosition(initialX.dp, initialY.dp)
        } else {
            WindowPosition(Alignment.BottomCenter)
        }
    )

    var isPinned by remember { mutableStateOf(true) }
    var isDragging by remember { mutableStateOf(false) }

    // Debounced, and never mid-drag: a drag moves the window a hundred times a second.
    LaunchedEffect(windowState.position, windowState.size, isElongated, isDragging) {
        if (isDragging) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        val pos = windowState.position
        if (pos.isSpecified) {
            val x = pos.x.value.toInt()
            val y = pos.y.value.toInt()
            val w = windowState.size.width.value.toInt().coerceIn(minW, maxW)
            val h = windowState.size.height.value.toInt().coerceIn(minH, maxH)
            if (isElongated) {
                viewModel.saveMiniPlayerElongatedBounds(x, y, w, h)
            } else {
                viewModel.saveMiniPlayerBounds(x, y, w, h)
            }
        }
    }

    val closeMiniPlayer = { reason: String ->
        println("MiniPlayer: closing (reason=$reason)")
        val pos = windowState.position
        val curX = if (isElongated) prefs.getMiniPlayerElongatedX() else prefs.getMiniPlayerX()
        val curY = if (isElongated) prefs.getMiniPlayerElongatedY() else prefs.getMiniPlayerY()
        val x = if (pos.isSpecified) pos.x.value.toInt() else (curX ?: 0)
        val y = if (pos.isSpecified) pos.y.value.toInt() else (curY ?: 0)
        val w = windowState.size.width.value.toInt().coerceIn(minW, maxW)
        val h = windowState.size.height.value.toInt().coerceIn(minH, maxH)
        if (isElongated) {
            viewModel.saveMiniPlayerElongatedBounds(x, y, w, h)
        } else {
            viewModel.saveMiniPlayerBounds(x, y, w, h)
        }
        viewModel.toggleMiniPlayer(false)
    }

    // Out of the way while the app is full screen, like any overlay, unless the listener asked to keep it up there; it
    // then stays above the full-screen window, which is not topmost, whether or not it is pinned.
    val isFullScreen = isAppFullScreen || com.alananasss.kittytune.core.AppWindowState.fullScreen
    val overFullScreen = remember(prefsSnapshot) { prefs.getMiniPlayerOverFullScreen() }
    val hiddenByFullScreen = isFullScreen && !overFullScreen

    // Opaque on machines where a transparent window froze the app (RTSS); see FloatingWindowCompat. The
    // transparency of a shown window cannot change, so switching the mode builds the window again.
    val compat = com.alananasss.kittytune.core.FloatingWindowCompat.opaque
    androidx.compose.runtime.key(compat) {
    // Marks the opening on disk: if it freezes the app, the next launch opens it in compatibility mode.
    remember { com.alananasss.kittytune.core.FloatingWindowCompat.opening() }
    // Starts hidden: the type and transparency are set before the first map, so tiling
    // compositors (Hyprland) manage the window as a floating utility from the start
    // instead of tiling a briefly-NORMAL window that can never be dragged afterwards.
    // Inside the key, so a window built again is set up again before it shows.
    var windowReady by remember { mutableStateOf(false) }

    FloatingComposeWindow(
        onCloseRequest = { closeMiniPlayer("os-close-request") },
        state = windowState,
        visible = !hiddenByFullScreen && windowReady,
        alwaysOnTop = isPinned || (isFullScreen && overFullScreen),
        transparent = !compat,
        // Bounded resize handles below; the native frame has no limits of ours.
        resizable = false,
        title = "KittyTune Mini Player",
    ) {
        // Out of the taskbar and Alt+Tab from creation (hiddenFromDock), so it is shown at once.
        LaunchedEffect(window) { windowReady = true }

        val density = LocalDensity.current
        val uiScale by prefs.uiScaleFlow().collectAsState(initial = prefs.getUiScale())
        val customDensity = remember(density, uiScale) {
            density.withUiScale(uiScale)
        }

        // Opaque mode: the card's corners (10 dp elongated, 22 dp otherwise) are cut by the window's shape.
        com.alananasss.kittytune.core.KeepRoundedRegion(window, enabled = compat) {
            (if (isElongated) 10.0 else 22.0) * uiScale
        }
        // Up and drawing for a few seconds: the opening did not freeze anything.
        LaunchedEffect(window) {
            kotlinx.coroutines.delay(4_000)
            com.alananasss.kittytune.core.FloatingWindowCompat.opened()
        }

        // Window bounds are logical screen coordinates (dp), as Compose window positions are.
        val widthRange = minW..maxW
        val heightRange = minH..maxH
        val resizeEdge = 6.dp
        val gripSize = if (isElongated) 14.dp else 20.dp

        val saveCurrentBounds: () -> Unit = remember(window, isElongated, widthRange, heightRange) {
            save@{
                val bounds = window.boundsOnScreen() ?: return@save
                val x = bounds.x.toInt()
                val y = bounds.y.toInt()
                val w = windowState.size.width.value.toInt().coerceIn(minW, maxW)
                val h = windowState.size.height.value.toInt().coerceIn(minH, maxH)
                if (isElongated) {
                    viewModel.saveMiniPlayerElongatedBounds(x, y, w, h)
                } else {
                    viewModel.saveMiniPlayerBounds(x, y, w, h)
                }
            }
        }

        var lastAppliedStyle by remember { mutableStateOf(prefs.getMiniPlayerStyle()) }
        LaunchedEffect(miniPlayerStyle) {
            if (miniPlayerStyle != lastAppliedStyle) {
                val prevStyle = lastAppliedStyle
                lastAppliedStyle = miniPlayerStyle

                val curBounds = window.boundsOnScreen()
                val curX = curBounds?.x?.toInt() ?: 0
                val curY = curBounds?.y?.toInt() ?: 0
                val curW = windowState.size.width.value.toInt()
                val curH = windowState.size.height.value.toInt()

                if (prevStyle == MiniPlayerStyle.ELONGATED) {
                    viewModel.saveMiniPlayerElongatedBounds(
                        curX, curY,
                        curW.coerceIn(PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_WIDTH, PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_WIDTH),
                        curH.coerceIn(PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_HEIGHT, PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_HEIGHT)
                    )
                } else {
                    viewModel.saveMiniPlayerBounds(
                        curX, curY,
                        curW.coerceIn(PlayerPreferences.MINI_PLAYER_MIN_WIDTH, PlayerPreferences.MINI_PLAYER_MAX_WIDTH),
                        curH.coerceIn(PlayerPreferences.MINI_PLAYER_MIN_HEIGHT, PlayerPreferences.MINI_PLAYER_MAX_HEIGHT)
                    )
                }

                if (miniPlayerStyle == MiniPlayerStyle.ELONGATED) {
                    val ex = prefs.getMiniPlayerElongatedX()
                    val ey = prefs.getMiniPlayerElongatedY()
                    val ew = prefs.getMiniPlayerElongatedWidth()
                    val eh = prefs.getMiniPlayerElongatedHeight()
                    val newMinW = PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_WIDTH
                    val newMaxW = PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_WIDTH
                    val newMinH = PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_HEIGHT
                    val newMaxH = PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_HEIGHT
                    runCatching {
                        window.tao?.setMinimumSize(newMinW.toDouble(), newMinH.toDouble())
                        window.tao?.setMaximumSize(newMaxW.toDouble(), newMaxH.toDouble())
                        if (ex != null && ey != null) windowState.position = WindowPosition(ex.dp, ey.dp)
                    }
                    windowState.size = DpSize(ew.dp, eh.dp)
                } else {
                    val sx = prefs.getMiniPlayerX()
                    val sy = prefs.getMiniPlayerY()
                    val sw = prefs.getMiniPlayerWidth()
                    val sh = prefs.getMiniPlayerHeight()
                    val newMinW = PlayerPreferences.MINI_PLAYER_MIN_WIDTH
                    val newMaxW = PlayerPreferences.MINI_PLAYER_MAX_WIDTH
                    val newMinH = PlayerPreferences.MINI_PLAYER_MIN_HEIGHT
                    val newMaxH = PlayerPreferences.MINI_PLAYER_MAX_HEIGHT
                    runCatching {
                        window.tao?.setMinimumSize(newMinW.toDouble(), newMinH.toDouble())
                        window.tao?.setMaximumSize(newMaxW.toDouble(), newMaxH.toDouble())
                        if (sx != null && sy != null) windowState.position = WindowPosition(sx.dp, sy.dp)
                    }
                    windowState.size = DpSize(sw.dp, sh.dp)
                }
            }
        }

        // Moved by the window manager itself where it can (smooth at the monitor's refresh rate), by hand otherwise.
        val saveLatestBounds by rememberUpdatedState(saveCurrentBounds)
        val dragHandler = remember(window) {
            WindowDragHandler(
                window = window,
                onDragStart = { isDragging = true },
                onDragEnd = {
                    isDragging = false
                    saveLatestBounds()
                }
            )
        }

        DisposableEffect(window, isElongated) {
            runCatching {
                window.tao?.setMinimumSize(minW.toDouble(), minH.toDouble())
                window.tao?.setMaximumSize(maxW.toDouble(), maxH.toDouble())
            }
            onDispose {
                dragHandler.cleanup()
                saveCurrentBounds()
            }
        }

        // Its own window, so its own "can anyone see this": a mini player left behind a full-screen app, or
        // hidden while the full player shows, must not keep animating for nobody (see LocalWindowSeen).
        val windowSeenFlow = com.alananasss.kittytune.core.rememberWindowSeenFlow(window, !hiddenByFullScreen)
        val windowSeen by windowSeenFlow.collectAsState()
        CompositionLocalProvider(
            LocalDensity provides customDensity,
            com.alananasss.kittytune.core.LocalWindowSeen provides windowSeen,
            com.alananasss.kittytune.core.LocalWindowSeenFlow provides windowSeenFlow,
            // Always "focused": the mini player is watched from other apps, and its small window is cheap to redraw.
            com.alananasss.kittytune.core.LocalWindowFocused provides true,
        ) {
            KittyTuneTheme {
                val prefsSnapshot by Prefs.flow.collectAsState()
                val showCover = remember(prefsSnapshot) { prefs.getMiniPlayerShowCover() }
                val showPlayback = remember(prefsSnapshot) { prefs.getMiniPlayerShowPlaybackControls() }
                val showAdditional = remember(prefsSnapshot) { prefs.getMiniPlayerShowAdditionalControls() }
                val controlsOnHover = remember(prefsSnapshot) { prefs.getMiniPlayerControlsOnHover() }
                val hoverEffect = remember(prefsSnapshot) { prefs.getMiniPlayerHoverEffect() }
                val hoverIllumination = remember(prefsSnapshot) { prefs.getMiniPlayerHoverIllumination() }
                val showProgress = remember(prefsSnapshot) { prefs.getMiniPlayerShowProgress() }
                val coverAsBackground = remember(prefsSnapshot) { prefs.getMiniPlayerCoverAsBackground() }
                val progressFill = remember(prefsSnapshot) { prefs.getMiniPlayerProgressFill() }

                val windowInteractionSource = remember { MutableInteractionSource() }
                val isWindowHovered by windowInteractionSource.collectIsHoveredAsState()
                val isEffectivelyHovered = isWindowHovered || isDragging

                val surfaceAlpha by animateFloatAsState(
                    targetValue = when {
                        // Never fully clear: a pixel with no opacity at all is click-through on Windows, so the transparent look
                    // could not be grabbed anywhere but on its words.
                    transparentBg && (!hoverIllumination || !isEffectivelyHovered) -> 0.02f
                        transparentBg -> 0.35f
                        !hoverIllumination -> if (hoverEffect) 0.82f else 0.96f
                        !hoverEffect || isEffectivelyHovered -> 0.96f
                        else -> 0.82f
                    },
                    animationSpec = tween(200)
                )

                // Nothing shows through an opaque window: a see-through surface would only show black behind it.
                val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = if (compat) 1f else surfaceAlpha
                )
                val surfaceBorder = when {
                    transparentBg && (!isEffectivelyHovered || !hoverIllumination) -> null
                    transparentBg -> androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )
                    else -> androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }

                val surfaceShape = if (isElongated) RoundedCornerShape(10.dp) else RoundedCornerShape(22.dp)
                // No shadow. The card fills its window, so a shadow had nowhere to fall: it was cut off at the
                // window's rectangle, which read as square corners behind the rounded card, and it showed
                // through the translucent surface. The border does the separating instead.
                val shadowElevation = 0.dp

                Box(Modifier.fillMaxSize().background(if (compat) surfaceColor else Color.Transparent)) {
                    Surface(
                        shape = surfaceShape,
                        color = surfaceColor,
                        border = surfaceBorder,
                        shadowElevation = shadowElevation,
                        modifier = Modifier
                            .fillMaxSize()
                            .hoverable(windowInteractionSource)
                            .dragsWindow(window, dragHandler, resizeEdge, gripSize)
                    ) {
                        // Context menu state: opened by right-click anywhere on the mini player
                        var contextMenuVisible by remember { mutableStateOf(false) }
                        var contextMenuOffset by remember { mutableStateOf(DpOffset.Zero) }
                        var settingsVisible by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onPointerEvent(PointerEventType.Press) { event ->
                                    if (event.button == PointerButton.Secondary) {
                                        val pos = event.changes.first().position
                                        contextMenuOffset = with(density) {
                                            DpOffset(pos.x.toDp(), pos.y.toDp())
                                        }
                                        contextMenuVisible = true
                                    }
                                }
                        ) {
                            val smoothPosition = com.alananasss.kittytune.ui.player.lyrics.rememberSmoothPosition(
                                positionMs = { viewModel.uiCurrentPosition },
                                isPlaying = viewModel.uiIsPlaying,
                                speed = 1.0f,
                            )
                            MiniPlayerAppearance(
                                artwork = viewModel.uiCurrentTrack?.fullResArtwork,
                                coverAsBackground = coverAsBackground,
                                progressFill = progressFill && viewModel.uiDuration > 0,
                                progress = { viewModel.progressOf(smoothPosition.value) },
                            ) {
                                if (isElongated) {
                                    MiniLyricsElongatedContent(
                                        viewModel = viewModel,
                                        windowHeight = windowState.size.height,
                                        contentMode = contentMode,
                                        showCover = showCover,
                                        showPlayback = showPlayback,
                                        showAdditional = showAdditional,
                                        controlsOnHover = controlsOnHover,
                                        showProgress = showProgress && !progressFill,
                                        smoothPosition = smoothPosition,
                                        transparentBg = transparentBg,
                                        isDragging = isDragging,
                                        blankWhenIdle = blankWhenIdle,
                                    )
                                } else {
                                    MiniLyricsContent(
                                        viewModel = viewModel,
                                        windowHeight = windowState.size.height,
                                        contentMode = contentMode,
                                        showCover = showCover,
                                        showPlayback = showPlayback,
                                        showAdditional = showAdditional,
                                        controlsOnHover = controlsOnHover,
                                        showProgress = showProgress && !progressFill,
                                        smoothPosition = smoothPosition,
                                        transparentBg = transparentBg,
                                        isDragging = isDragging,
                                        blankWhenIdle = blankWhenIdle,
                                    )
                                }
                            }

                            // Its own window at the pointer: a DropdownMenu is drawn inside the mini player,
                            // a strip a few dozen dp tall, so the old ten-item menu was cut off at its edge and
                            // could not be scrolled. The settings themselves open in a window of their own.
                            if (contextMenuVisible) {
                                com.alananasss.kittytune.ui.common.FloatingMenuWindow(
                                    anchorXDp = (window.boundsOnScreen()?.x ?: 0f) + contextMenuOffset.x.value,
                                    anchorYDp = (window.boundsOnScreen()?.y ?: 0f) + contextMenuOffset.y.value,
                                    contentHeight = com.alananasss.kittytune.ui.common.FLOATING_MENU_PADDING +
                                        com.alananasss.kittytune.ui.common.FLOATING_MENU_DIVIDER +
                                        com.alananasss.kittytune.ui.common.FLOATING_MENU_ITEM_HEIGHT * 4,
                                    contentWidth = 240.dp,
                                    onDismiss = { contextMenuVisible = false },
                                ) {
                                    com.alananasss.kittytune.ui.common.FloatingMenuItem(
                                        icon = Icons.Rounded.OpenInNew,
                                        text = str("menu_show_window"),
                                        onClick = {
                                            contextMenuVisible = false
                                            onOpenMainWindow()
                                        },
                                    )
                                    com.alananasss.kittytune.ui.common.FloatingMenuItem(
                                        icon = Icons.Rounded.PushPin,
                                        text = if (isPinned) str("mini_player_unpin") else str("mini_player_pin"),
                                        onClick = {
                                            isPinned = !isPinned
                                            contextMenuVisible = false
                                        },
                                    )
                                    com.alananasss.kittytune.ui.common.FloatingMenuItem(
                                        icon = Icons.Rounded.Tune,
                                        text = str("mini_player_settings_title"),
                                        onClick = {
                                            contextMenuVisible = false
                                            settingsVisible = true
                                        },
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    )
                                    com.alananasss.kittytune.ui.common.FloatingMenuItem(
                                        icon = Icons.Rounded.Close,
                                        text = str("menu_mini_player_hide"),
                                        danger = true,
                                        onClick = {
                                            contextMenuVisible = false
                                            closeMiniPlayer("context-menu-hide")
                                        },
                                    )
                                }
                            }
                            if (settingsVisible) {
                                MiniPlayerSettingsWindow(onClose = { settingsVisible = false }, nearWindow = window)
                            }

                            Box(
                                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(resizeEdge)
                                    .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeEastWest)
                                    .resizesWindow(window, windowState, widthRange, null, saveCurrentBounds)
                            )
                            Box(
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(resizeEdge)
                                    .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeNorthSouth)
                                    .resizesWindow(window, windowState, null, heightRange, saveCurrentBounds)
                            )

                            var isGripDragging by remember { mutableStateOf(false) }
                            val gripInteraction = remember { MutableInteractionSource() }
                            val isGripHovered by gripInteraction.collectIsHoveredAsState()
                            val gripActive = isGripDragging || isGripHovered

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(gripSize)
                                    .hoverable(gripInteraction)
                                    .pointerHoverIcon(com.alananasss.kittytune.core.NativeCursors.ResizeNwSe)
                                    .resizesWindow(window, windowState, widthRange, heightRange, saveCurrentBounds) {
                                        isGripDragging = it
                                    },
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                val outlineColor = MaterialTheme.colorScheme.onSurfaceVariant
                                Canvas(
                                    modifier = Modifier
                                        .size(if (isElongated) 8.dp else 11.dp)
                                        .padding(end = if (isElongated) 2.dp else 4.dp, bottom = if (isElongated) 2.dp else 4.dp)
                                ) {
                                    val strokeAlpha = if (gripActive) 0.85f else 0.35f
                                    val strokeWidth = 1.5.dp.toPx()
                                    val strokeColor = outlineColor.copy(alpha = strokeAlpha)
                                    drawLine(
                                        color = strokeColor,
                                        start = Offset(size.width * 0.35f, size.height),
                                        end = Offset(size.width, size.height * 0.35f),
                                        strokeWidth = strokeWidth,
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = strokeColor,
                                        start = Offset(size.width * 0.72f, size.height),
                                        end = Offset(size.width, size.height * 0.72f),
                                        strokeWidth = strokeWidth,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun MiniLyricsContent(
    viewModel: PlayerViewModel,
    windowHeight: Dp = 82.dp,
    contentMode: MiniPlayerContentMode = MiniPlayerContentMode.AUTO,
    showCover: Boolean = true,
    showPlayback: Boolean = true,
    showAdditional: Boolean = true,
    controlsOnHover: Boolean = true,
    showProgress: Boolean = true,
    smoothPosition: State<Float>,
    transparentBg: Boolean = false,
    isDragging: Boolean = false,
    blankWhenIdle: Boolean = false,
) {
    val track = viewModel.uiCurrentTrack
    val isPlaying = viewModel.uiIsPlaying
    val lyrics = viewModel.lyricsLines
    // Derived: the frame-clock position is recomputed every frame but observed only when the
    // active line index actually changes. Computing the index from a per-frame value — as the
    // `remember(adjustedPosition, lyrics)` this replaces did — recomposed the whole mini-player
    // sixty times a second for the whole song.
    val wantsLyrics = contentMode != MiniPlayerContentMode.TITLE_AND_ARTIST
    val activeIndex by remember(lyrics, viewModel.lyricsOffset, wantsLyrics) {
        derivedStateOf {
            if (!wantsLyrics || lyrics.isEmpty()) -1 else LyricsUtils.activeLineIndex(lyrics, (smoothPosition.value + viewModel.lyricsOffset).toLong())
        }
    }
    val activeLine = lyrics.getOrNull(activeIndex)
    val lyricLine = activeLine?.takeIf { it.text.isNotBlank() }
    val hasTrackLyrics = lyrics.isNotEmpty() || !viewModel.rawPlainLyrics.isNullOrBlank()
    val textPlan = remember(contentMode, lyricLine != null, isPlaying, blankWhenIdle, hasTrackLyrics) {
        resolveMiniPlayerTextPlan(
            mode = contentMode,
            hasLyrics = lyricLine != null,
            isPlaying = isPlaying,
            blankWhenIdle = blankWhenIdle,
            hasTrackLyrics = hasTrackLyrics,
        )
    }
    val trackInfo = track?.let {
        val artist = it.displayArtist.ifBlank { it.user?.username.orEmpty() }
        val title = it.title.orEmpty()
        if (artist.isNotBlank()) "$title • $artist" else title
    }.orEmpty()

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val vPadding = (windowHeight.value * 0.12f).coerceIn(6f, 14f).dp
    val artSize = (windowHeight.value - 38f).coerceIn(36f, 60f).dp

    val controlsVisible = !controlsOnHover || isHovered || isDragging || track == null

    val textShadow = remember(transparentBg) {
        if (transparentBg) {
            androidx.compose.ui.graphics.Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 1f),
                blurRadius = 4f
            )
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .hoverable(interactionSource)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = vPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail Album Cover or Logo
            if (showCover) {
                Box(
                    modifier = Modifier
                        .size(artSize)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (track?.fullResArtwork != null && track.fullResArtwork.isNotBlank()) {
                        AsyncImage(
                            model = track.fullResArtwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Center Area: The Active Single Lyric Line (with smart chunking for long lines)
            BoxWithConstraints(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                val maxChars = remember(maxWidth) {
                    (maxWidth.value / 9.2f).toInt().coerceIn(18, 90)
                }
                when {
                    track == null -> {
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = "KittyTune",
                                style = MaterialTheme.typography.titleMedium.copy(shadow = textShadow),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = str("mini_player_no_track"),
                                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    lyricLine != null && textPlan.showLyrics && textPlan.showTrackInfo -> {
                        Column(verticalArrangement = Arrangement.Center) {
                            MiniLyricDisplay(
                                line = lyricLine,
                                positionMs = { smoothPosition.value + viewModel.lyricsOffset },
                                wordSync = viewModel.isWordSyncEnabled,
                                fillEffect = viewModel.isAppleMusicEffectEnabled,
                                maxChunkChars = maxChars,
                                textShadow = textShadow,
                            )
                            Text(
                                text = trackInfo,
                                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    lyricLine != null && textPlan.showLyrics -> {
                        MiniLyricDisplay(
                            line = lyricLine,
                            positionMs = { smoothPosition.value + viewModel.lyricsOffset },
                            wordSync = viewModel.isWordSyncEnabled,
                            fillEffect = viewModel.isAppleMusicEffectEnabled,
                            maxChunkChars = maxChars,
                            textShadow = textShadow,
                        )
                    }
                    textPlan.showTrackInfo -> {
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = track.title.orEmpty(),
                                style = MaterialTheme.typography.titleMedium.copy(shadow = textShadow),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.displayArtist.ifBlank { track.user?.username.orEmpty() }.ifBlank { str("mini_player_instrumental") },
                                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    else -> Spacer(Modifier.fillMaxWidth())
                }
            }

            // Action Controls
            if (showAdditional || showPlayback) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(150))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showAdditional && track != null) {
                                IconButton(
                                    onClick = { viewModel.toggleLike() },
                                    modifier = Modifier.size(32.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(
                                        imageVector = if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Like",
                                        tint = if (viewModel.uiIsLiked) MaterialTheme.colorScheme.primary
                                               else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (showPlayback) {
                                IconButton(
                                    onClick = { viewModel.smartPrevious() },
                                    modifier = Modifier.size(32.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.togglePlayPause() },
                                    modifier = Modifier.size(36.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { viewModel.playNext() },
                                    modifier = Modifier.size(32.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Progress bar along the bottom edge
        if (showProgress && viewModel.uiDuration > 0) {
            LinearProgressIndicator(
                // Read inside the indicator's draw phase: the per-frame interpolated position
                // redraws the hairline without recomposing the mini-player around it.
                progress = { viewModel.progressOf(smoothPosition.value) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Clear of the 22 dp corners, for the same reason as the elongated bar's.
                    .padding(start = 24.dp, end = 24.dp, bottom = 6.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(1.dp)),
                color = MaterialTheme.colorScheme.primary,
                // A hairline needs neither Material's gap nor its stop dot, which sat at the right end as
                // a stray white point.
                gapSize = 0.dp,
                drawStopIndicator = {},
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            )
        }
    }
}

/**
 * Compact elongated mini-player layout containing only one line of text.
 * Suitable for placing along taskbars, touchpad panels, or minimal desktop docks.
 */
@Composable
private fun MiniLyricsElongatedContent(
    viewModel: PlayerViewModel,
    windowHeight: Dp = 38.dp,
    contentMode: MiniPlayerContentMode = MiniPlayerContentMode.AUTO,
    showCover: Boolean = true,
    showPlayback: Boolean = true,
    showAdditional: Boolean = true,
    controlsOnHover: Boolean = true,
    showProgress: Boolean = true,
    smoothPosition: State<Float>,
    transparentBg: Boolean = false,
    isDragging: Boolean = false,
    blankWhenIdle: Boolean = false,
) {
    val track = viewModel.uiCurrentTrack
    val isPlaying = viewModel.uiIsPlaying
    val lyrics = viewModel.lyricsLines
    // Derived: the frame-clock position is recomputed every frame but observed only when the
    // active line index actually changes. Computing the index from a per-frame value — as the
    // `remember(adjustedPosition, lyrics)` this replaces did — recomposed the whole mini-player
    // sixty times a second for the whole song.
    val wantsLyrics = contentMode != MiniPlayerContentMode.TITLE_AND_ARTIST
    val activeIndex by remember(lyrics, viewModel.lyricsOffset, wantsLyrics) {
        derivedStateOf {
            if (!wantsLyrics || lyrics.isEmpty()) -1 else LyricsUtils.activeLineIndex(lyrics, (smoothPosition.value + viewModel.lyricsOffset).toLong())
        }
    }
    val activeLine = lyrics.getOrNull(activeIndex)
    val lyricLine = activeLine?.takeIf { it.text.isNotBlank() }
    val hasTrackLyrics = lyrics.isNotEmpty() || !viewModel.rawPlainLyrics.isNullOrBlank()
    val textPlan = remember(contentMode, lyricLine != null, isPlaying, blankWhenIdle, hasTrackLyrics) {
        resolveMiniPlayerTextPlan(
            mode = contentMode,
            hasLyrics = lyricLine != null,
            isPlaying = isPlaying,
            blankWhenIdle = blankWhenIdle,
            hasTrackLyrics = hasTrackLyrics,
        )
    }
    val trackInfo = remember(track?.title, track?.displayArtist, track?.user?.username) {
        val current = track
        if (current == null) "" else {
            val artist = current.displayArtist.ifBlank { current.user?.username.orEmpty() }
            val title = current.title.orEmpty()
            if (artist.isNotBlank()) "$title • $artist" else title
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val controlsVisible = !controlsOnHover || isHovered || isDragging || track == null

    val textShadow = remember(transparentBg) {
        if (transparentBg) {
            androidx.compose.ui.graphics.Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 1f),
                blurRadius = 4f
            )
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .hoverable(interactionSource)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Optional miniature album cover or music note icon
            if (showCover) {
                val coverSize = (windowHeight.value - 12f).coerceIn(18f, 28f).dp
                Box(
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (transparentBg) 0.6f else 1f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track?.fullResArtwork != null && track.fullResArtwork.isNotBlank()) {
                        AsyncImage(
                            model = track.fullResArtwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size((coverSize.value * 0.7f).dp)
                        )
                    }
                }
            }

            // Center: Single line text (Lyrics or Title • Artist or KittyTune)
            BoxWithConstraints(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                val availableWidth = maxWidth
                val maxChars = remember(availableWidth) {
                    (availableWidth.value / 8.5f).toInt().coerceIn(20, 140)
                }

                when {
                    track == null -> {
                        Text(
                            text = "KittyTune",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                shadow = textShadow,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    lyricLine != null && textPlan.showLyrics && textPlan.showTrackInfo -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = trackInfo,
                                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = availableWidth * 0.42f)
                            )
                            Text(
                                text = "  ·  ",
                                style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = 1
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                MiniLyricDisplay(
                                    line = lyricLine,
                                    positionMs = { smoothPosition.value + viewModel.lyricsOffset },
                                    wordSync = viewModel.isWordSyncEnabled,
                                    fillEffect = viewModel.isAppleMusicEffectEnabled,
                                    maxChunkChars = maxChars,
                                    textShadow = textShadow,
                                    compact = true,
                                )
                            }
                        }
                    }
                    lyricLine != null && textPlan.showLyrics -> {
                        MiniLyricDisplay(
                            line = lyricLine,
                            positionMs = { smoothPosition.value + viewModel.lyricsOffset },
                            wordSync = viewModel.isWordSyncEnabled,
                            fillEffect = viewModel.isAppleMusicEffectEnabled,
                            maxChunkChars = maxChars,
                            textShadow = textShadow,
                            compact = true,
                        )
                    }
                    textPlan.showTrackInfo -> {
                        Text(
                            text = trackInfo,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                shadow = textShadow,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> Spacer(Modifier.fillMaxWidth())
                }
            }

            // Compact Action Controls
            if (showAdditional || showPlayback) {
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        if (showAdditional && track != null) {
                            IconButton(
                                onClick = { viewModel.toggleLike() },
                                modifier = Modifier.size(26.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    imageVector = if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (viewModel.uiIsLiked) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        if (showPlayback) {
                            IconButton(
                                onClick = { viewModel.smartPrevious() },
                                modifier = Modifier.size(26.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.togglePlayPause() },
                                modifier = Modifier.size(28.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.playNext() },
                                modifier = Modifier.size(26.dp).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand),
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hairline progress bar along the bottom edge
        if (showProgress && viewModel.uiDuration > 0) {
            LinearProgressIndicator(
                // Read inside the indicator's draw phase: the per-frame interpolated position
                // redraws the hairline without recomposing the mini-player around it.
                progress = { viewModel.progressOf(smoothPosition.value) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Inset past the 10 dp corners and lifted off the edge: laid on the border itself,
                    // its ends ran into the rounding and it read as a line sticking out of the bar.
                    .padding(start = 14.dp, end = 14.dp, bottom = 3.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp)),
                color = MaterialTheme.colorScheme.primary,
                // A hairline needs neither Material's gap nor its stop dot, which sat at the right end as
                // a stray white point.
                gapSize = 0.dp,
                drawStopIndicator = {},
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (transparentBg) 0.25f else 0.4f),
            )
        }
    }
}

/**
 * Displays a single lyric line with smooth karaoke fill.
 * If the line exceeds visible length, it partitions the line into natural readable chunks
 * and seamlessly transitions to the next part of the line when the voice progresses through it.
 */
@Composable
private fun MiniLyricDisplay(
    line: LyricLine,
    positionMs: () -> Float,
    wordSync: Boolean,
    fillEffect: Boolean,
    maxChunkChars: Int = 36,
    textShadow: androidx.compose.ui.graphics.Shadow? = null,
    compact: Boolean = false,
) {
    val chunks = remember(line, wordSync, maxChunkChars) { miniLyricChunks(line, wordSync, maxChunkChars) }

    // Determine which chunk is active based on current playback progress. Derived, so the chunk
    // switch is what recomposes this display, not the per-frame position underneath it.
    val activeChunkIndex by remember(chunks, positionMs) {
        derivedStateOf { resolveActiveChunk(chunks, positionMs()) }
    }
    val currentChunk = chunks.getOrElse(activeChunkIndex) { chunks.first() }

    AnimatedContent(
        targetState = currentChunk,
        transitionSpec = {
            (slideInVertically { height -> height / 2 } + fadeIn(tween(200)))
                .togetherWith(slideOutVertically { height -> -height / 2 } + fadeOut(tween(200)))
        },
        label = "miniLyricChunkAnimation"
    ) { chunk ->
        val chunkWords = chunk.words
        val chunkText = chunk.text

        val baseStyle = if (compact) {
            MaterialTheme.typography.bodyMedium.copy(shadow = textShadow)
        } else {
            MaterialTheme.typography.titleMedium.copy(shadow = textShadow)
        }

        val sweepPrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
        val sweepEnabled by remember { sweepPrefs.lyricsSweepEnabledFlow() }
            .collectAsState(initial = sweepPrefs.getLyricsSweepEnabled())
        if ((chunkWords.isEmpty() || !wordSync) && sweepEnabled && line.endTime > line.startTime) {
            // The Sweep line animation (Android PR #83): the line fills top to bottom as it is sung. Read in the
            // draw phase, so the per-frame position redraws the line without recomposing it.
            val bright = MaterialTheme.colorScheme.onSurface
            val dim = bright.copy(alpha = 0.45f)
            Text(
                text = chunkText,
                style = baseStyle.copy(fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold),
                color = bright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.drawWithContent {
                    val progress = ((positionMs() - line.startTime) / (line.endTime - line.startTime).toFloat()).coerceIn(0f, 1f)
                    drawContent()
                    if (progress < 1f) {
                        val band = progress * size.height
                        // Dim what the band has not reached yet; above it the line keeps its full colour.
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 1f - dim.alpha)),
                                startY = band - 6f,
                                endY = band + 6f,
                            ),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                        )
                    }
                }.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen },
            )
        } else if (chunkWords.isEmpty() || !wordSync) {
            Text(
                text = chunkText,
                style = baseStyle.copy(fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            val ranges = remember(chunkWords) {
                var start = 0
                chunkWords.map { word ->
                    val range = start to start + word.text.length
                    start += word.text.length
                    range
                }
            }

            val activeColor = MaterialTheme.colorScheme.primary
            val unsungColor = if (textShadow != null) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            }
            val style = baseStyle.copy(fontWeight = if (compact) FontWeight.Bold else FontWeight.ExtraBold)

            if (!fillEffect) {
                // Derived: the string only changes when a word flips from unsung to sung, not per frame.
                val coloured by remember(chunkWords, activeColor, unsungColor, positionMs) {
                    derivedStateOf {
                        buildAnnotatedString {
                            for (word in chunkWords) {
                                val reached = positionMs() >= word.startTime
                                withStyle(SpanStyle(color = if (reached) activeColor else unsungColor)) {
                                    append(word.text)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = coloured,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

                Box {
                    Text(
                        text = chunkText,
                        style = style,
                        color = unsungColor,
                        maxLines = 1,
                        onTextLayout = { layout = it }
                    )
                    Text(
                        text = chunkText,
                        style = style,
                        color = activeColor,
                        maxLines = 1,
                        modifier = Modifier.drawWithContent {
                            val res = layout ?: return@drawWithContent
                            // Read in the draw phase: the per-frame position invalidates the draw
                            // only, clamped to the line's end so the fill completes, never overruns.
                            val rawPosition = positionMs()
                            val position = if (line.endTime > line.startTime) {
                                rawPosition.coerceAtMost(line.endTime.toFloat())
                            } else {
                                rawPosition
                            }
                            clipPath(sungPath(res, chunkWords, ranges, chunkText.length, position)) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Which pieces of text the mini player shows for the chosen [MiniPlayerContentMode]. */
internal data class MiniPlayerTextPlan(
    val showLyrics: Boolean,
    val showTrackInfo: Boolean,
)

/**
 * Decides the mini player's text for a track that has lyrics or not.
 *
 * [MiniPlayerContentMode.LYRICS] and [MiniPlayerContentMode.BOTH] fall back to the title and
 * artist when no lyric line is available, so the player never turns into an empty bar during an
 * intro, an instrumental track or a track whose lyrics could not be loaded.
 */
internal fun resolveMiniPlayerTextPlan(
    mode: MiniPlayerContentMode,
    hasLyrics: Boolean,
    isPlaying: Boolean = true,
    blankWhenIdle: Boolean = false,
    hasTrackLyrics: Boolean = hasLyrics,
): MiniPlayerTextPlan {
    if (blankWhenIdle && (!isPlaying || !hasTrackLyrics)) {
        return MiniPlayerTextPlan(showLyrics = false, showTrackInfo = false)
    }
    if (blankWhenIdle && !hasLyrics) {
        return when (mode) {
            MiniPlayerContentMode.TITLE_AND_ARTIST -> MiniPlayerTextPlan(false, true)
            MiniPlayerContentMode.AUTO,
            MiniPlayerContentMode.LYRICS,
            MiniPlayerContentMode.BOTH -> MiniPlayerTextPlan(showLyrics = false, showTrackInfo = false)
        }
    }
    return when (mode) {
        MiniPlayerContentMode.AUTO ->
            if (hasLyrics) MiniPlayerTextPlan(true, false) else MiniPlayerTextPlan(false, true)
        MiniPlayerContentMode.TITLE_AND_ARTIST -> MiniPlayerTextPlan(false, true)
        MiniPlayerContentMode.LYRICS ->
            if (hasLyrics) MiniPlayerTextPlan(true, false) else MiniPlayerTextPlan(false, true)
        MiniPlayerContentMode.BOTH ->
            MiniPlayerTextPlan(showLyrics = hasLyrics, showTrackInfo = true)
    }
}

internal data class LyricChunk(
    val text: String,
    val words: List<LyricWord>,
    val startTime: Long,
    val endTime: Long,
)

internal fun miniLyricChunks(line: LyricLine, wordSync: Boolean, maxChunkChars: Int): List<LyricChunk> {
    // The words time the chunks. A line with no timing of its own words, or shown without word highlighting, used
    // to stay one chunk however long it was, and lost its end behind an ellipsis; its words are spread over the
    // line's time instead (as in the floating card), so it moves on to its next part like any other line.
    val timed = when {
        line.words.isNotEmpty() -> line.words
        line.text.length > maxChunkChars -> line.withEvenWords(null).words
        else -> emptyList()
    }.map { word -> word.copy(text = LyricsUtils.decodeHtmlEntities(word.text)) }
    val text = if (timed.isNotEmpty()) timed.joinToString("") { it.text } else LyricsUtils.decodeHtmlEntities(line.text)
    val chunks = splitIntoChunks(text, timed, maxChunkChars)
    // Without word highlighting the chunks only take their timing from the words, and draw as plain text.
    return if (wordSync) chunks else chunks.map { it.copy(words = emptyList()) }
}

/**
 * Splits a line into sub-chunks of up to [maxChunkChars] length on word boundaries.
 */
internal fun splitIntoChunks(
    fullText: String,
    words: List<LyricWord>,
    maxChunkChars: Int = 36,
): List<LyricChunk> {
    if (fullText.length <= maxChunkChars || words.isEmpty()) {
        val start = words.firstOrNull()?.startTime ?: 0L
        val end = words.lastOrNull()?.endTime ?: 0L
        return listOf(LyricChunk(fullText, words, start, end))
    }

    val chunks = mutableListOf<LyricChunk>()
    var currentChunkWords = mutableListOf<LyricWord>()
    var currentLength = 0

    for (word in words) {
        val nextLength = currentLength + word.text.length
        if (nextLength > maxChunkChars && currentChunkWords.isNotEmpty()) {
            val chunkText = currentChunkWords.joinToString("") { it.text }
            val start = currentChunkWords.first().startTime
            val end = currentChunkWords.last().endTime
            chunks.add(LyricChunk(chunkText, currentChunkWords, start, end))
            currentChunkWords = mutableListOf()
            currentLength = 0
        }
        currentChunkWords.add(word)
        currentLength += word.text.length
    }

    if (currentChunkWords.isNotEmpty()) {
        val chunkText = currentChunkWords.joinToString("") { it.text }
        val start = currentChunkWords.first().startTime
        val end = currentChunkWords.last().endTime
        chunks.add(LyricChunk(chunkText, currentChunkWords, start, end))
    }

    return if (chunks.isEmpty()) {
        listOf(LyricChunk(fullText, emptyList(), 0L, 0L))
    } else {
        chunks
    }
}

internal fun resolveActiveChunk(chunks: List<LyricChunk>, positionMs: Float): Int {
    if (chunks.size <= 1) return 0
    for (i in chunks.indices) {
        val chunk = chunks[i]
        if (positionMs <= chunk.endTime || i == chunks.lastIndex) {
            return i
        }
    }
    return 0
}

private fun sungPath(
    layout: TextLayoutResult,
    words: List<LyricWord>,
    ranges: List<Pair<Int, Int>>,
    textLength: Int,
    positionMs: Float,
): Path {
    val path = Path()
    val lastIndex = (textLength - 1).coerceAtLeast(0)

    for (i in words.indices) {
        val word = words[i]
        val (from, to) = ranges[i]
        if (from >= to) continue

        if (positionMs >= word.endTime) {
            for (c in from until to) path.addRect(layout.getBoundingBox(c.coerceIn(0, lastIndex)))
            continue
        }
        if (positionMs < word.startTime) continue

        val span = (word.endTime - word.startTime).coerceAtLeast(1L)
        val progress = ((positionMs - word.startTime) / span).coerceIn(0f, 1f)
        val exact = progress * (to - from)
        val whole = exact.toInt()
        for (c in from until from + whole) path.addRect(layout.getBoundingBox(c.coerceIn(0, lastIndex)))

        val partial = from + whole
        if (partial < to) {
            val box = layout.getBoundingBox(partial.coerceIn(0, lastIndex))
            val edge = box.left + (box.right - box.left) * (exact - whole)
            path.addRect(Rect(box.left, box.top, edge, box.bottom))
        }
    }
    return path
}

/**
 * Resizes the window from a handle along its right or bottom edge. The pointer is read in window coordinates (the
 * handle's place in the window plus the pointer's place in the handle): the top-left corner stays put while the
 * right and bottom edges follow, so those coordinates do not chase themselves the way handle-local ones would.
 */
private fun Modifier.resizesWindow(
    window: dev.nucleusframework.application.NucleusWindow,
    state: androidx.compose.ui.window.WindowState,
    widthRange: IntRange?,
    heightRange: IntRange?,
    saveBounds: () -> Unit,
    onResizing: (Boolean) -> Unit = {},
): Modifier = composed {
    val origin = remember { floatArrayOf(0f, 0f) }
    this
        .onGloballyPositioned { coordinates ->
            val p = coordinates.positionInWindow()
            origin[0] = p.x
            origin[1] = p.y
        }
        .pointerInput(window, widthRange, heightRange) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                val scale = window.tao?.scaleFactor?.takeIf { it > 0f } ?: 1f
                val initial = state.size
                val startX = origin[0] + down.position.x
                val startY = origin[1] + down.position.y
                var pendingWidth = initial.width.value
                var pendingHeight = initial.height.value
                var lastResizeNanos = 0L
                fun applySize() {
                    val target = DpSize(pendingWidth.dp, pendingHeight.dp)
                    if (state.size != target) state.size = target
                }
                down.consume()
                onResizing(true)
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        val x = origin[0] + change.position.x
                        val y = origin[1] + change.position.y
                        pendingWidth = widthRange?.let { (initial.width.value + (x - startX) / scale).toInt().coerceIn(it).toFloat() } ?: initial.width.value
                        pendingHeight = heightRange?.let { (initial.height.value + (y - startY) / scale).toInt().coerceIn(it).toFloat() } ?: initial.height.value
                        if (!change.pressed) {
                            applySize()
                            break
                        }
                        // Leave time for the renderer to present before issuing another native resize.
                        val now = System.nanoTime()
                        if (now - lastResizeNanos >= MANUAL_MOVE_MIN_INTERVAL_NS) {
                            applySize()
                            lastResizeNanos = now
                        }
                    }
                } finally {
                    onResizing(false)
                    if (state.size != initial) saveBounds()
                }
            }
        }
}

/**
 * Moves [window] when the pointer is pressed on this and dragged, wherever the press lands: on the words, a button or
 * an empty pixel alike.
 *
 * The press is watched on the way down, before the buttons and the text see it, and only once the pointer has gone
 * past a few pixels is it taken as a drag and claimed, so a plain click still reaches what was clicked. The pointer is
 * read in screen coordinates: the window moves under it, so a position relative to the window would chase itself.
 * The strips along the right and bottom edge and the corner belong to the resize handles and are left to them.
 */
internal fun Modifier.dragsWindow(
    window: dev.nucleusframework.application.NucleusWindow,
    handler: WindowDragHandler,
    resizeEdge: Dp = 10.dp,
    resizeCorner: Dp = 0.dp,
): Modifier = pointerInput(window, handler, resizeEdge, resizeCorner) {
    val slopPx = viewConfiguration.touchSlop
    val edgePx = resizeEdge.toPx()
    val cornerPx = resizeCorner.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val fromRight = size.width - down.position.x
        val fromBottom = size.height - down.position.y
        val onResizeHandle = fromRight <= edgePx || fromBottom <= edgePx ||
            (fromRight <= cornerPx && fromBottom <= cornerPx)
        if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed || onResizeHandle) return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            // The window has not moved yet, so window-local positions measure the gesture well enough.
            val moved = change.position - down.position
            if (kotlin.math.hypot(moved.x, moved.y) < slopPx) continue
            change.consume()
            // The window manager moves it from here and keeps the rest of the gesture.
            handler.startDrag()
            break
        }
    }
}
