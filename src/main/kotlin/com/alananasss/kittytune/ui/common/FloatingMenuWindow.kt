package com.alananasss.kittytune.ui.common

import com.alananasss.kittytune.core.LinuxWindowHelper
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
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestContent by rememberUpdatedState(content)
    val owner: dev.nucleusframework.application.NucleusWindow? = dev.nucleusframework.application.LocalNucleusWindow.current
    if (LinuxWindowHelper.nativeWaylandWindows) {
        // A press in the owner itself dismisses the popup; one in any other window only takes the focus away.
        androidx.compose.runtime.LaunchedEffect(owner) {
            var hadFocus = false
            owner?.focusFlow?.collect { focused ->
                if (focused) hadFocus = true else if (hadFocus) latestOnDismiss()
            }
        }
        val origin = owner?.boundsOnScreen()
        WaylandFloatingMenu(
            xDp = anchorXDp - (origin?.x ?: 0f),
            yDp = anchorYDp - (origin?.y ?: 0f),
            size = DpSize(contentWidth, contentHeight),
            onDismiss = { latestOnDismiss() },
            content = { latestContent() },
        )
        return
    }
    // Elsewhere the panel is composed by [FloatingMenuHost], in the application's composition: a Tao standalone
    // popup is an application-level panel, not something a window's own scene can host.
    val request = remember(anchorXDp, anchorYDp, contentHeight, contentWidth, owner) {
        FloatingMenuRequest(
            anchorXDp, anchorYDp,
            contentHeight, contentWidth, { latestOnDismiss() }, { latestContent() },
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
    val onDismiss: () -> Unit,
    val content: @Composable ColumnScope.() -> Unit,
)

internal object FloatingMenuHostState {
    var request by androidx.compose.runtime.mutableStateOf<FloatingMenuRequest?>(null)
}

/**
 * The menu on native Wayland: a popup of the window it was opened from, which may reach outside that window. The
 * compositor keeps it on screen: only it knows where the window is.
 *
 * Not the standalone panel, which is an X11 window even there: XWayland never tells it about a click on a Wayland
 * window, so it could not be closed by clicking elsewhere, and opening it a second time ended the whole app on an
 * X_DestroyWindow BadWindow error.
 */
@Composable
private fun WaylandFloatingMenu(
    xDp: Float,
    yDp: Float,
    size: DpSize,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val position = remember(xDp, yDp, density) {
        val point = with(density) { androidx.compose.ui.unit.IntOffset(xDp.dp.roundToPx(), yDp.dp.roundToPx()) }
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect,
                windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                popupContentSize: androidx.compose.ui.unit.IntSize,
            ) = point
        }
    }
    dev.nucleusframework.window.tao.NativePopupLayers {
        androidx.compose.ui.window.Popup(
            popupPositionProvider = position,
            onDismissRequest = onDismiss,
            properties = androidx.compose.ui.window.PopupProperties(focusable = true, clippingEnabled = false),
        ) {
            Box(Modifier.size(size.width + SHADOW_PAD * 2, size.height + SHADOW_PAD * 2)) { MenuCard(content) }
        }
    }
}

@Composable
private fun MenuCard(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(SHADOW_PAD)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize().padding(6.dp), content = content)
        }
    }
}

/** Shows the floating menu asked for by [FloatingMenuWindow]. Call once, in the application's composition. */
@Composable
fun FloatingMenuHost() {
    val request = FloatingMenuHostState.request ?: return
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
                    MenuCard(request.content)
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
