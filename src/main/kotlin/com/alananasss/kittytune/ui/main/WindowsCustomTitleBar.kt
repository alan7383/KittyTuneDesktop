package com.alananasss.kittytune.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.alananasss.kittytune.ui.theme.wallpaperBackdrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.LocalWindowFocused
import com.alananasss.kittytune.core.UiThread
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.tao
import com.alananasss.kittytune.data.local.WindowsTitleBarStyle
import com.alananasss.kittytune.ui.common.pressScale
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.window.ControlButtonsDirection
import dev.nucleusframework.window.DecoratedWindowScope
import dev.nucleusframework.window.DecoratedWindowState
import dev.nucleusframework.window.WindowControlType
import dev.nucleusframework.window.WindowControls
import dev.nucleusframework.window.WindowControlsRenderer
import dev.nucleusframework.window.noWindowDrag
import dev.nucleusframework.window.tao.TaoWindow
import kotlin.math.hypot

private const val DRAG_THRESHOLD_PX = 2f

/**
 * Shared height for all 4 Windows title bar styles. Keeping custom styles (`CUSTOM_MATERIAL`,
 * `CUSTOM_TRAFFIC_LIGHTS`) at the standard 32 dp native caption height avoids stealing 6 dp from
 * the docked window content and pushing the right panel below its compact cover breakpoint.
 */
internal val WINDOWS_TITLE_BAR_HEIGHT: Dp = 32.dp

private val isWindowsOs: Boolean = System.getProperty("os.name").lowercase().contains("win")

private val taoPointerButtonListenerField by lazy {
    runCatching {
        TaoWindow::class.java.getDeclaredField("pointerButtonListener").apply {
            isAccessible = true
        }
    }.getOrNull()
}

/**
 * Releases `PointerButton.Primary` (button `0`) inside `TaoComposeSceneHostWindows` without posting
 * any Win32 `WM_LBUTTONUP` message.
 *
 * Mirrors Nucleus' own Linux fix (`TaoComposeSceneHostLinux.onNativeWindowDragStarted`):
 * Windows' modal move loop swallows the physical `WM_LBUTTONUP` when a drag finishes, leaving
 * `Primary` stuck inside `TaoComposeSceneHostWindows.pressedButtons` so every second grab on the
 * title bar fails. Calling `pointerButtonListener(0, false)` on the next UI tick clears Compose's
 * button state cleanly (and is idempotent if a real `WM_LBUTTONUP` arrives later) without ever
 * interfering with Windows' active drag loop or blocking Tao's event loop.
 */
@Suppress("UNCHECKED_CAST")
internal fun releaseStuckTaoPrimaryButton(tao: TaoWindow): Boolean {
    val listener = runCatching {
        taoPointerButtonListenerField?.get(tao) as? ((Int, Boolean) -> Unit)
    }.getOrNull() ?: return false
    runCatching { listener.invoke(0, false) }
    return true
}

/** Exposes reflective discovery check for unit tests. */
internal fun hasTaoPointerButtonListenerField(): Boolean = taoPointerButtonListenerField != null

/**
 * Starts a native window drag via Tao's non-blocking [TaoWindow.dragWindow] and enqueues a
 * Kotlin-side primary-button release on the next UI tick so Compose never stays stuck with
 * `PointerButton.Primary` pressed after Windows' modal move loop consumes `WM_LBUTTONUP`.
 *
 * Never call synchronous Win32 `SendMessage(WM_NCLBUTTONDOWN, ...)` inside Compose pointer events:
 * re-entering Win32's modal loop on top of `TaoComposeSceneHostWindows.onPointerMove` stalls Tao's
 * event loop and trips `TaoEventLoopWatchdog`.
 */
internal fun startReliableWindowsDrag(window: NucleusWindow) {
    val tao = window.tao ?: return
    runCatching { tao.dragWindow() }
    if (isWindowsOs) {
        UiThread.post {
            releaseStuckTaoPrimaryButton(tao)
        }
    }
}

/**
 * Dedicated drag + double-click maximize handler for the custom title bar strip.
 *
 * Uses a continuous [awaitPointerEventScope] (never [awaitEachGesture], which stalls whenever a
 * native move loop swallows the release event) and lives exclusively on the left/center drag area
 * so window-control button clicks never interfere with drag tracking.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.reliableWindowsTitleBarDrag(
    window: NucleusWindow,
    doubleTapTimeoutMs: Long,
): Modifier = pointerInput(window, doubleTapTimeoutMs) {
    var primaryArmed = false
    var pressOrigin = Offset.Zero
    var lastPressMs = 0L
    var lastPressPos = Offset.Zero

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull() ?: continue
            if (change.isConsumed) {
                primaryArmed = false
                continue
            }

            when (event.type) {
                PointerEventType.Press -> {
                    val isPrimary = event.button == PointerButton.Primary || event.buttons.isPrimaryPressed
                    if (isPrimary) {
                        val now = System.currentTimeMillis()
                        val pos = change.position
                        val isDoubleClick = lastPressMs > 0L &&
                            (now - lastPressMs) in 35L..doubleTapTimeoutMs &&
                            hypot(pos.x - lastPressPos.x, pos.y - lastPressPos.y) <= 12f
                        if (isDoubleClick && !window.isFullscreen) {
                            primaryArmed = false
                            lastPressMs = 0L
                            change.consume()
                            runCatching { window.setMaximized(!window.isMaximized) }
                        } else {
                            primaryArmed = true
                            pressOrigin = pos
                            lastPressMs = now
                            lastPressPos = pos
                        }
                    } else {
                        primaryArmed = false
                    }
                }

                PointerEventType.Move -> {
                    if (!primaryArmed) continue
                    if (!event.buttons.isPrimaryPressed) {
                        primaryArmed = false
                        continue
                    }
                    val pos = change.position
                    val moved = hypot(pos.x - pressOrigin.x, pos.y - pressOrigin.y)
                    if (moved >= DRAG_THRESHOLD_PX) {
                        primaryArmed = false
                        lastPressMs = 0L
                        change.consume()
                        if (!window.isFullscreen) {
                            startReliableWindowsDrag(window)
                        }
                    }
                }

                PointerEventType.Release, PointerEventType.Exit -> {
                    primaryArmed = false
                }
            }
        }
    }
}

/**
 * Unified live-switchable Windows title bar supporting all 4 KittyTune styles (#56):
 * - [WindowsTitleBarStyle.NATIVE_THEMED] (default): authentic Windows 11 bar tinted with the app theme.
 * - [WindowsTitleBarStyle.NATIVE_SYSTEM]: authentic Windows 11 system bar matching OS dark/light mode.
 * - [WindowsTitleBarStyle.CUSTOM_MATERIAL]: Material 3 seamless bar with tonal rounded-pill controls.
 * - [WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS]: seamless bar with colored circular dot controls.
 *
 * All 4 styles render inside one single [dev.nucleusframework.application.DecoratedWindow] so
 * switching styles animates smoothly in-place with zero window recreation or UI reset.
 */
@Composable
internal fun DecoratedWindowScope.WindowsCustomTitleBar(
    window: NucleusWindow,
    title: String,
    appIcon: Painter?,
    style: WindowsTitleBarStyle,
    modifier: Modifier = Modifier,
) {
    val viewConfig = LocalViewConfiguration.current
    WindowsTitleBarStrip(
        title = title,
        appIcon = appIcon,
        style = style,
        dragModifier = Modifier.reliableWindowsTitleBarDrag(
            window = window,
            doubleTapTimeoutMs = viewConfig.doubleTapTimeoutMillis,
        ),
        modifier = modifier,
    ) { clusterHovered, labelColor, nativeHoverBg ->
        val renderer = remember(style) {
            KittyWindowControlsRenderer(
                style = style,
                isClusterHovered = clusterHovered,
                nativeIconTint = labelColor,
                nativeHoverBg = nativeHoverBg,
            )
        }
        WindowControls(
            direction = ControlButtonsDirection.Ltr,
            renderer = renderer,
        )
    }
}

/**
 * Title bar chrome layout shared by the live [WindowsCustomTitleBar] and headless layout tests.
 */
@Composable
internal fun WindowsTitleBarStrip(
    title: String,
    appIcon: Painter?,
    style: WindowsTitleBarStyle,
    dragModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
    controls: @Composable (
        isClusterHovered: () -> Boolean,
        nativeIconTint: () -> Color,
        nativeHoverBg: () -> Color,
    ) -> Unit,
) {
    val focused = LocalWindowFocused.current
    val systemDark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme

    val isNativeLook = !style.usesCustomChrome
    val barHeight = WINDOWS_TITLE_BAR_HEIGHT

    val targetBg = when (style) {
        WindowsTitleBarStyle.NATIVE_THEMED -> scheme.surfaceContainerLow
        WindowsTitleBarStyle.NATIVE_SYSTEM -> when {
            systemDark && focused -> Color(0xFF202020)
            systemDark -> Color(0xFF2B2B2B)
            focused -> Color(0xFFF3F3F3)
            else -> Color(0xFFEBEBEB)
        }
        WindowsTitleBarStyle.CUSTOM_MATERIAL,
        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> scheme.surfaceContainerLowest
    }
    val targetFg = when (style) {
        WindowsTitleBarStyle.NATIVE_SYSTEM -> {
            val base = if (systemDark) Color(0xFFF2F2F2) else Color(0xFF1A1A1A)
            base.copy(alpha = if (focused) 0.92f else 0.50f)
        }
        WindowsTitleBarStyle.NATIVE_THEMED -> scheme.onSurface.copy(alpha = if (focused) 0.92f else 0.50f)
        WindowsTitleBarStyle.CUSTOM_MATERIAL,
        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> scheme.onSurface.copy(alpha = if (focused) 0.86f else 0.52f)
    }
    val nativeHoverBg = when (style) {
        WindowsTitleBarStyle.NATIVE_SYSTEM -> if (systemDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
        else -> scheme.onSurface.copy(alpha = 0.08f)
    }

    val barBackground by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(180),
        label = "windowsTitleBarBg",
    )
    val labelColor by animateColorAsState(
        targetValue = targetFg,
        animationSpec = tween(150),
        label = "windowsTitleBarText",
    )
    val controlsClusterInteraction = remember { MutableInteractionSource() }
    val clusterHovered by controlsClusterInteraction.collectIsHoveredAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .then(
                // The system look keeps the system's own colour; the others carry the wallpaper on up.
                if (style == WindowsTitleBarStyle.NATIVE_SYSTEM) Modifier.background(barBackground)
                else Modifier.wallpaperBackdrop(barBackground)
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Dedicated drag + double-click strip covering the entire left & center area.
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(dragModifier)
                .padding(start = if (isNativeLook) 10.dp else 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (appIcon != null) {
                Image(
                    painter = appIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(if (isNativeLook) 3.dp else 4.dp)),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isNativeLook) FontWeight.Normal else FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right-side window buttons isolated from the drag strip so clicks never interfere.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .noWindowDrag()
                .hoverable(controlsClusterInteraction)
                .padding(
                    end = when (style) {
                        WindowsTitleBarStyle.NATIVE_THEMED,
                        WindowsTitleBarStyle.NATIVE_SYSTEM -> 0.dp
                        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> 10.dp
                        WindowsTitleBarStyle.CUSTOM_MATERIAL -> 6.dp
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            controls({ clusterHovered }, { labelColor }, { nativeHoverBg })
        }
    }
}

private class KittyWindowControlsRenderer(
    private val style: WindowsTitleBarStyle,
    private val isClusterHovered: () -> Boolean,
    private val nativeIconTint: () -> Color,
    private val nativeHoverBg: () -> Color,
) : WindowControlsRenderer {

    @Composable
    override fun Control(
        type: WindowControlType,
        state: DecoratedWindowState,
        onClick: () -> Unit,
    ) {
        TitleBarControlButton(
            style = style,
            type = type,
            focused = LocalWindowFocused.current || state.isActive,
            clusterHovered = isClusterHovered(),
            nativeIconTint = nativeIconTint(),
            nativeHoverBg = nativeHoverBg(),
            onClick = onClick,
        )
    }
}

@Composable
internal fun TitleBarControlButton(
    style: WindowsTitleBarStyle,
    type: WindowControlType,
    focused: Boolean,
    clusterHovered: Boolean,
    nativeIconTint: Color,
    nativeHoverBg: Color,
    onClick: () -> Unit,
) {
    val description = when (type) {
        WindowControlType.Minimize -> str("window_minimize")
        WindowControlType.Maximize -> str("window_maximize")
        WindowControlType.Restore -> str("window_restore")
        WindowControlType.ExitFullscreen -> str("btn_exit_fullscreen")
        WindowControlType.Close -> str("btn_close")
    }

    when (style) {
        WindowsTitleBarStyle.NATIVE_THEMED,
        WindowsTitleBarStyle.NATIVE_SYSTEM -> NativeWindowsTitleBarButton(
            type = type,
            iconTint = nativeIconTint,
            hoverBg = nativeHoverBg,
            description = description,
            onClick = onClick,
        )

        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> TrafficLightWindowButton(
            type = type,
            focused = focused,
            clusterHovered = clusterHovered,
            description = description,
            onClick = onClick,
        )

        WindowsTitleBarStyle.CUSTOM_MATERIAL -> MaterialPillWindowButton(
            type = type,
            focused = focused,
            description = description,
            onClick = onClick,
        )
    }
}

@Composable
internal fun MaterialPillWindowButton(
    type: WindowControlType,
    focused: Boolean,
    description: String,
    onClick: () -> Unit,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val isClose = type == WindowControlType.Close

    val containerColor by animateColorAsState(
        targetValue = when {
            isClose && hovered -> scheme.error
            hovered -> scheme.surfaceContainerHighest
            focused -> scheme.surfaceContainerHigh.copy(alpha = if (compact) 0.85f else 0.56f)
            else -> scheme.surfaceContainerHigh.copy(alpha = 0.28f)
        },
        animationSpec = tween(130),
        label = "winCtrlBg",
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            isClose && hovered -> scheme.onError
            hovered -> scheme.onSurface
            focused -> scheme.onSurfaceVariant.copy(alpha = 0.92f)
            else -> scheme.onSurfaceVariant.copy(alpha = 0.48f)
        },
        animationSpec = tween(130),
        label = "winCtrlFg",
    )
    val minimizeShift by animateDpAsState(
        targetValue = if (type == WindowControlType.Minimize && hovered) 1.dp else 0.dp,
        animationSpec = tween(130),
        label = "winCtrlMinShift",
    )

    val btnWidth = if (compact) 22.dp else 34.dp
    val btnHeight = if (compact) 16.dp else 24.dp
    val glyphSize = if (compact) 8.dp else 11.dp

    Box(
        modifier = Modifier
            .padding(horizontal = if (compact) 1.5.dp else 2.dp)
            .size(width = btnWidth, height = btnHeight)
            .pressScale(interactionSource, pressedScale = 0.90f)
            .clip(RoundedCornerShape(if (compact) 5.dp else 8.dp))
            .background(containerColor)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        WindowControlGlyph(
            type = type,
            tint = iconColor,
            strokeDp = if (compact) 1.3f else 1.55f,
            modifier = Modifier
                .size(glyphSize)
                .offset(y = minimizeShift),
        )
    }
}

@Composable
internal fun TrafficLightWindowButton(
    type: WindowControlType,
    focused: Boolean,
    clusterHovered: Boolean,
    description: String,
    onClick: () -> Unit,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val dotBaseColor = when (type) {
        WindowControlType.Minimize -> Color(0xFFFEBC2E)
        WindowControlType.Maximize, WindowControlType.Restore, WindowControlType.ExitFullscreen -> Color(0xFF28C840)
        WindowControlType.Close -> Color(0xFFFF5F57)
    }
    val glyphTint = when (type) {
        WindowControlType.Minimize -> Color(0xFF6B4800)
        WindowControlType.Maximize, WindowControlType.Restore, WindowControlType.ExitFullscreen -> Color(0xFF00550D)
        WindowControlType.Close -> Color(0xFF6B0800)
    }
    val dotColor by animateColorAsState(
        targetValue = if (focused || clusterHovered || hovered) dotBaseColor else scheme.outlineVariant.copy(alpha = 0.65f),
        animationSpec = tween(140),
        label = "trafficDotColor",
    )
    val glyphAlpha by animateFloatAsState(
        targetValue = if (clusterHovered || hovered) 0.92f else 0f,
        animationSpec = tween(120),
        label = "trafficGlyphAlpha",
    )

    val hitSize = if (compact) 18.dp else 24.dp
    val dotSize = if (compact) 10.dp else 13.dp
    val glyphSize = if (compact) 5.5.dp else 7.dp

    Box(
        modifier = Modifier
            .size(hitSize)
            .pressScale(interactionSource, pressedScale = 0.88f)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(dotColor),
            contentAlignment = Alignment.Center,
        ) {
            if (glyphAlpha > 0.01f) {
                WindowControlGlyph(
                    type = type,
                    tint = glyphTint,
                    strokeDp = if (compact) 1.2f else 1.45f,
                    modifier = Modifier
                        .size(glyphSize)
                        .alpha(glyphAlpha),
                )
            }
        }
    }
}

/**
 * Authentic Windows 11 native caption button used both in the live title bar (`NATIVE_THEMED` and
 * `NATIVE_SYSTEM`) and in the Settings style cards (`compact = true`).
 */
@Composable
internal fun NativeWindowsTitleBarButton(
    type: WindowControlType,
    iconTint: Color,
    hoverBg: Color,
    description: String = "",
    onClick: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val isClose = type == WindowControlType.Close

    val bg by animateColorAsState(
        targetValue = when {
            isClose && hovered -> Color(0xFFC42B1C)
            hovered -> hoverBg
            else -> Color.Transparent
        },
        animationSpec = tween(110),
        label = "nativeBtnBg",
    )
    val fg by animateColorAsState(
        targetValue = if (isClose && hovered) Color.White else iconTint,
        animationSpec = tween(110),
        label = "nativeBtnFg",
    )

    val width = if (compact) 22.dp else 46.dp
    val glyph = if (compact) 7.5.dp else 10.dp

    val baseModifier = if (compact) {
        Modifier.size(width = width, height = 26.dp)
    } else {
        Modifier.width(width).fillMaxHeight()
    }

    Box(
        modifier = baseModifier
            .background(bg)
            .hoverable(interactionSource)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics { contentDescription = description }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(glyph)) {
            val w = size.width
            val h = size.height
            val stroke = 1.dp.toPx()
            when (type) {
                WindowControlType.Minimize -> {
                    drawLine(fg, Offset(0f, h * 0.52f), Offset(w, h * 0.52f), strokeWidth = stroke)
                }

                WindowControlType.Maximize -> {
                    drawRect(
                        color = fg,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(w - stroke, h - stroke),
                        style = Stroke(width = stroke),
                    )
                }

                WindowControlType.Restore, WindowControlType.ExitFullscreen -> {
                    val shift = w * 0.20f
                    val boxSize = w - shift - stroke
                    val frontTop = shift + stroke / 2f
                    val frontLeft = stroke / 2f
                    drawRect(
                        color = fg,
                        topLeft = Offset(frontLeft, frontTop),
                        size = Size(boxSize, boxSize),
                        style = Stroke(width = stroke),
                    )
                    val backLeft = frontLeft + shift
                    val backTop = stroke / 2f
                    val backRight = backLeft + boxSize
                    val backBottom = backTop + boxSize
                    val backPath = Path().apply {
                        moveTo(backLeft, frontTop)
                        lineTo(backLeft, backTop)
                        lineTo(backRight, backTop)
                        lineTo(backRight, backBottom)
                        lineTo(frontLeft + boxSize, backBottom)
                    }
                    drawPath(backPath, fg, style = Stroke(width = stroke))
                }

                WindowControlType.Close -> {
                    drawLine(fg, Offset(0f, 0f), Offset(w, h), strokeWidth = stroke)
                    drawLine(fg, Offset(w, 0f), Offset(0f, h), strokeWidth = stroke)
                }
            }
        }
    }
}

/**
 * Rounded-stroke Material 3 glyphs for Minimize, Maximize, Restore, ExitFullscreen, and Close (#56).
 */
@Composable
internal fun WindowControlGlyph(
    type: WindowControlType,
    tint: Color,
    modifier: Modifier = Modifier,
    strokeDp: Float = 1.65f,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokePx = strokeDp.dp.toPx()
        val roundStroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (type) {
            WindowControlType.Minimize -> {
                val inset = w * 0.12f
                val y = h * 0.56f
                drawLine(
                    color = tint,
                    start = Offset(inset, y),
                    end = Offset(w - inset, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }

            WindowControlType.Maximize -> {
                val inset = strokePx * 0.85f
                val boxSize = minOf(w, h) - inset * 2f
                val corner = (boxSize * 0.26f).coerceAtLeast(1.4.dp.toPx())
                drawRoundRect(
                    color = tint,
                    topLeft = Offset((w - boxSize) / 2f, (h - boxSize) / 2f),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(corner, corner),
                    style = roundStroke,
                )
            }

            WindowControlType.Restore -> {
                val thinStroke = Stroke(width = (strokeDp * 0.9f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shift = (w * 0.2f).coerceAtLeast(1.6.dp.toPx())
                val frontSize = minOf(w, h) - shift - 1.2.dp.toPx()
                val frontLeft = 0.6.dp.toPx()
                val frontTop = h - frontSize - 0.6.dp.toPx()
                val corner = (frontSize * 0.24f).coerceAtLeast(1.2.dp.toPx())

                drawRoundRect(
                    color = tint,
                    topLeft = Offset(frontLeft, frontTop),
                    size = Size(frontSize, frontSize),
                    cornerRadius = CornerRadius(corner, corner),
                    style = thinStroke,
                )

                val backLeft = frontLeft + shift
                val backTop = frontTop - shift
                val backRight = backLeft + frontSize
                val backBottom = backTop + frontSize
                val backPath = Path().apply {
                    moveTo(backLeft + corner * 0.4f, backTop)
                    lineTo(backRight - corner, backTop)
                    quadraticTo(backRight, backTop, backRight, backTop + corner)
                    lineTo(backRight, backBottom - corner * 0.4f)
                }
                drawPath(path = backPath, color = tint, style = thinStroke)
            }

            WindowControlType.ExitFullscreen -> {
                val pad = w * 0.14f
                val mid = w * 0.42f
                val arm = w * 0.24f
                val p1 = Path().apply {
                    moveTo(pad, mid)
                    lineTo(mid, mid)
                    lineTo(mid, pad)
                }
                val p2 = Path().apply {
                    moveTo(w - pad, h - mid)
                    lineTo(w - mid, h - mid)
                    lineTo(w - mid, h - pad)
                }
                drawPath(p1, tint, style = roundStroke)
                drawPath(p2, tint, style = roundStroke)
                drawLine(tint, Offset(pad, pad), Offset(mid - arm * 0.15f, mid - arm * 0.15f), strokePx, StrokeCap.Round)
                drawLine(tint, Offset(w - pad, h - pad), Offset(w - mid + arm * 0.15f, h - mid + arm * 0.15f), strokePx, StrokeCap.Round)
            }

            WindowControlType.Close -> {
                val inset = w * 0.18f
                val closeStroke = (strokeDp * 1.05f).dp.toPx()
                drawLine(
                    color = tint,
                    start = Offset(inset, inset),
                    end = Offset(w - inset, h - inset),
                    strokeWidth = closeStroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w - inset, inset),
                    end = Offset(inset, h - inset),
                    strokeWidth = closeStroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
