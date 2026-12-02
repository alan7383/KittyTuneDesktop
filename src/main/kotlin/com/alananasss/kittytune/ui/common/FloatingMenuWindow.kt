package com.alananasss.kittytune.ui.common

import com.alananasss.kittytune.core.removeNativeCaption
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import com.alananasss.kittytune.ui.theme.KittyTuneTheme

/**
 * A context menu in a window of its own, placed at a point on screen.
 *
 * Compose's `DropdownMenu` draws inside the window that owns it, so a menu opened from a small window —
 * the mini player is a strip a few dozen dp tall — was cut off at that window's edge and could be neither
 * seen whole nor scrolled. This opens a Nucleus standalone popup instead: a transparent, ownerless,
 * non-activating native panel (the kind built for tray menus), kept on the screen under the point, closed by
 * a click anywhere else or by Escape.
 *
 * @param anchorXDp / [anchorYDp] where the pointer was, in screen dp.
 * @param contentHeight fixed so the menu can open upward when the point is low on the screen.
 */
@Composable
fun FloatingMenuWindow(
    anchorXDp: Float,
    anchorYDp: Float,
    contentHeight: Dp,
    onDismiss: () -> Unit,
    contentWidth: Dp = 256.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The panel itself is composed by [FloatingMenuHost], in the application's composition: a Tao standalone
    // popup is an application-level panel, not something a window's own scene can host.
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestContent by rememberUpdatedState(content)
    val owner: dev.nucleusframework.application.NucleusWindow? = dev.nucleusframework.application.LocalNucleusWindow.current
    val request = remember(anchorXDp, anchorYDp, contentHeight, contentWidth, owner) {
        // Native Wayland windows do not know where they are, so the caller's anchor (window origin + click point)
        // is only the click point: ask the compositor where the pointer is for the X11 panel, when it can say
        // (the Wayland fallback below is placed relative to its parent and keeps the caller's anchor).
        val pointer = if (waylandWindows && popupAvailable) com.alananasss.kittytune.core.ScreenGeometry.pointerDp() else null
        FloatingMenuRequest(
            pointer?.first?.toFloat() ?: anchorXDp,
            pointer?.second?.toFloat() ?: anchorYDp,
            contentHeight, contentWidth, owner, { latestOnDismiss() }, { latestContent() },
        )
    }
    androidx.compose.runtime.DisposableEffect(request) {
        FloatingMenuHostState.request = request
        onDispose { if (FloatingMenuHostState.request === request) FloatingMenuHostState.request = null }
    }
}

internal class FloatingMenuRequest(
    val anchorXDp: Float,
    val anchorYDp: Float,
    val contentHeight: Dp,
    val contentWidth: Dp,
    /** The window the menu was opened from: the parent of the Wayland fallback. */
    val owner: dev.nucleusframework.application.NucleusWindow?,
    val onDismiss: () -> Unit,
    val content: @Composable ColumnScope.() -> Unit,
)

internal object FloatingMenuHostState {
    var request by androidx.compose.runtime.mutableStateOf<FloatingMenuRequest?>(null)
}

private val popupAvailable: Boolean by lazy { runCatching { dev.nucleusframework.window.tao.isTaoStandalonePopupAvailable() }.getOrDefault(false) }

/** The windows are native Wayland ones: Tao picks Wayland whenever WAYLAND_DISPLAY is set, unless GDK_BACKEND says x11. */
private val waylandWindows: Boolean by lazy {
    System.getProperty("os.name").lowercase().contains("linux") &&
        !System.getenv("WAYLAND_DISPLAY").isNullOrEmpty() &&
        System.getenv("GDK_BACKEND")?.trim()?.startsWith("x11") != true
}

/**
 * Native Wayland with no X server to host a standalone panel: the menu becomes a popup window of the window it was
 * opened from (a Wayland subsurface, positioned relative to its parent), closed when it loses the focus.
 */
@Composable
private fun WaylandFloatingMenu(request: FloatingMenuRequest) {
    androidx.compose.runtime.key(request) {
        val width = request.contentWidth + SHADOW_PAD * 2
        val height = request.contentHeight + SHADOW_PAD * 2
        val origin = request.owner?.boundsOnScreen()
        val state = androidx.compose.ui.window.rememberWindowState(
            size = DpSize(width, height),
            position = WindowPosition.Absolute(
                (request.anchorXDp - (origin?.x ?: 0f)).dp,
                (request.anchorYDp - (origin?.y ?: 0f)).dp,
            ),
        )
        dev.nucleusframework.application.DecoratedWindow(
            onCloseRequest = { request.onDismiss() },
            state = state,
            title = "KittyTune",
            resizable = false,
            alwaysOnTop = true,
            undecorated = true,
            hiddenFromDock = true,
            transparent = true,
            popupFor = request.owner,
            onKeyEvent = { event ->
                if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                    event.key == androidx.compose.ui.input.key.Key.Escape
                ) {
                    request.onDismiss()
                    true
                } else {
                    false
                }
            },
        ) {
            val window = nucleusWindow
            androidx.compose.runtime.LaunchedEffect(window) {
                repeat(4) {
                    window.removeNativeCaption()
                    kotlinx.coroutines.delay(150)
                }
            }
            androidx.compose.runtime.LaunchedEffect(window) {
                var hadFocus = false
                window.focusFlow.collect { focused ->
                    if (focused) hadFocus = true else if (hadFocus) request.onDismiss()
                }
            }
            com.alananasss.kittytune.core.ProvideAwtFreePlatform {
                KittyTuneTheme {
                    Box(Modifier.fillMaxSize().padding(SHADOW_PAD)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(Modifier.fillMaxSize().padding(6.dp), content = request.content)
                        }
                    }
                }
            }
        }
    }
}

/** Shows the floating menu asked for by [FloatingMenuWindow]. Call once, in the application's composition. */
@Composable
fun FloatingMenuHost() {
    val request = FloatingMenuHostState.request ?: return
    if (!popupAvailable) {
        WaylandFloatingMenu(request)
        return
    }
    androidx.compose.runtime.key(request) {
        val windowWidth = request.contentWidth + SHADOW_PAD * 2
        val windowHeight = request.contentHeight + SHADOW_PAD * 2
        val position = remember {
            placeOnScreen(request.anchorXDp, request.anchorYDp, windowWidth.value, windowHeight.value)
        }
        dev.nucleusframework.window.tao.TaoStandalonePopup(
            visible = true,
            position = WindowPosition.Absolute(position.first.dp, position.second.dp),
            size = DpSize(windowWidth, windowHeight),
            focusable = true,
            onOutsideClick = { request.onDismiss() },
            onKeyEvent = { event ->
                if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                    event.key == androidx.compose.ui.input.key.Key.Escape
                ) {
                    request.onDismiss()
                    true
                } else {
                    false
                }
            },
        ) {
            com.alananasss.kittytune.core.ProvideAwtFreePlatform {
                KittyTuneTheme {
                    Box(Modifier.fillMaxSize().padding(SHADOW_PAD)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(Modifier.fillMaxSize().padding(6.dp), content = request.content)
                        }
                    }
                }
            }
        }
    }
}

/** One row of a [FloatingMenuWindow]: 36 dp, label-sized, with an eased hover and a ripple on press. */
@Composable
fun FloatingMenuItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val hoverColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0f),
        animationSpec = tween(120),
        label = "floatingMenuItemBg",
    )
    val container = hoverColor
    val contentColor = when {
        hovered && danger -> MaterialTheme.colorScheme.onErrorContainer
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(FLOATING_MENU_ITEM_HEIGHT)
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** Row height of [FloatingMenuItem], for callers sizing a [FloatingMenuWindow]. */
val FLOATING_MENU_ITEM_HEIGHT = 36.dp

/** Vertical space the menu's own padding and a divider take, for the same purpose. */
val FLOATING_MENU_PADDING = 12.dp
val FLOATING_MENU_DIVIDER = 9.dp

private val SHADOW_PAD = 8.dp

/**
 * Top-left corner for a menu of this size at this point: opens down and right, or up / left when that
 * would leave the usable area of the screen the point is on.
 */
private fun placeOnScreen(xDp: Float, yDp: Float, width: Float, height: Float): Pair<Float, Float> {
    val usable = com.alananasss.kittytune.core.ScreenGeometry.usableAt(xDp.toInt(), yDp.toInt())
    val right = (usable.x + usable.width).toFloat()
    val bottom = (usable.y + usable.height).toFloat()
    val left = if (xDp + width <= right) xDp else xDp - width
    val top = if (yDp + height <= bottom) yDp else yDp - height
    return left.coerceIn(usable.x.toFloat(), (right - width).coerceAtLeast(usable.x.toFloat())) to
        top.coerceIn(usable.y.toFloat(), (bottom - height).coerceAtLeast(usable.y.toFloat()))
}
