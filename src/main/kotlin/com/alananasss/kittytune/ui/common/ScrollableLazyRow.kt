package com.alananasss.kittytune.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

import com.alananasss.kittytune.ui.utils.fadedHorizontalEdges

/**
 * A horizontal row you can actually move with a mouse (issue #33).
 *
 * A `LazyRow` is built for a thumb. On a desktop there is nothing to swipe with: the row simply sat there
 * with its remaining items off-screen and no way to reach them — the top tracks and top artists on the
 * statistics screen were unreachable past whatever the window happened to fit.
 *
 * Two ways in, because people reach for both:
 *
 * - **Arrows**, at each end, shown only while there is something in that direction. Behind a soft gradient mask that
 *   fades the row out beneath them, so the button sits on a soft edge instead of on top of a half-cut card.
 * - **Shift + wheel, or a touchpad's sideways swipe.** Compose already scrolls a row with those, animated.
 *   The plain vertical wheel is left to the page: it used to be turned into sideways motion whenever the
 *   pointer crossed a row, so scrolling down the home screen stalled on every carousel and the row jumped
 *   a card at a time instead.
 *
 * The arrow half already existed, written inline and twice over in the home screen. This is that pattern
 * extracted, with the wheel added, so a third caller does not mean a third copy.
 */
@Composable
fun ScrollableLazyRow(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    /** What the edges fade into. Should match whatever the row is drawn on. */
    fadeColor: Color = MaterialTheme.colorScheme.background,
    /** How far one press of an arrow travels. Three cards is a screenful on most window widths. */
    itemsPerJump: Int = 3,
    /** Off for a short row of chips, which is plainly dragged and where arrows only crowd it (issue #66). */
    showsArrows: Boolean = true,
    /** Whether to softly fade edges that still have content beyond them. */
    fadeEdges: Boolean = true,
    /** Width of the fade on each edge. */
    fadeLength: androidx.compose.ui.unit.Dp = 36.dp,
    content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()

    val canScrollBackward by remember(state) { derivedStateOf { state.canScrollBackward } }
    val canScrollForward by remember(state) { derivedStateOf { state.canScrollForward } }

    val alphaLeft by animateFloatAsState(if (showsArrows && canScrollBackward) 1f else 0f, label = "rowArrowLeft")
    val alphaRight by animateFloatAsState(if (showsArrows && canScrollForward) 1f else 0f, label = "rowArrowRight")

    Box(modifier) {
        LazyRow(
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalMouseSwipe(state)
                .fadedHorizontalEdges(state, fadeLength = fadeLength, enabled = fadeEdges),
            content = content,
        )

        if (alphaLeft > 0f) {
            EdgeArrow(
                alpha = alphaLeft,
                alignment = Alignment.CenterStart,
                fadeColor = fadeColor,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                onClick = {
                    scope.launch {
                        state.animateScrollToItem((state.firstVisibleItemIndex - itemsPerJump).coerceAtLeast(0))
                    }
                },
            )
        }
        if (alphaRight > 0f) {
            EdgeArrow(
                alpha = alphaRight,
                alignment = Alignment.CenterEnd,
                fadeColor = fadeColor,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                onClick = {
                    scope.launch {
                        state.animateScrollToItem(state.firstVisibleItemIndex + itemsPerJump)
                    }
                },
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.EdgeArrow(
    alpha: Float,
    alignment: Alignment,
    fadeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    // Just the button: no strip of fade behind it, which showed as a black bar on coloured covers. It is lifted by a
    // shadow and an outline instead, so it stands out from whatever row it sits on.
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier
            .align(alignment)
            .padding(horizontal = 8.dp)
            .graphicsLayer { this.alpha = alpha }
            .size(40.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape),
    ) {
        Icon(icon, contentDescription = null)
    }
}

