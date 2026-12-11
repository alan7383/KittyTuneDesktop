package com.alananasss.kittytune.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/**
 * A menu where it was asked for: at the pointer, as a context menu, instead of a dialog in the middle of the window,
 * a long way from the row that was right-clicked (issue #66). It grows out of the pointer and shrinks back into it,
 * and closes on a click outside or Escape. The track menu and the library's playlist menu both open this way.
 */
@Composable
fun MenuAtPointer(
    onDismiss: () -> Unit,
    width: androidx.compose.ui.unit.Dp = 400.dp,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val anchor = remember {
        val press = com.alananasss.kittytune.ui.common.PointerAnchor.lastPress.value
        androidx.compose.ui.unit.IntOffset(press.x.toInt(), press.y.toInt())
    }
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    val close = { if (!closing) { closing = true; shown.targetState = false } }
    LaunchedEffect(shown.currentState, shown.isIdle) {
        if (closing && shown.isIdle && !shown.currentState) onDismiss()
    }
    var openedLeft by remember(anchor) { mutableStateOf(false) }
    val origin = androidx.compose.ui.graphics.TransformOrigin(if (openedLeft) 1f else 0f, 0f)
    androidx.compose.ui.window.Popup(
        popupPositionProvider = remember(anchor) {
            com.alananasss.kittytune.ui.common.AtPointPositionProvider(anchor) { openedLeft = it }
        },
        onDismissRequest = close,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
        onKeyEvent = { event ->
            if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && event.key == androidx.compose.ui.input.key.Key.Escape) { close(); true } else false
        },
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visibleState = shown,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(200), initialScale = 0.9f, transformOrigin = origin),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110)) +
                androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(140), targetScale = 0.94f, transformOrigin = origin),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 12.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.padding(6.dp).width(width).heightIn(max = 600.dp),
            ) {
                Box(Modifier.verticalScroll(rememberScrollState())) { content(close) }
            }
        }
    }
}
