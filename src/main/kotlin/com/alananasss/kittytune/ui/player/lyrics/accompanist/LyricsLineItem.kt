package com.alananasss.kittytune.ui.player.lyrics.accompanist

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** Room around the words inside their layer, for what they draw outside their own box: the glow, the swell, the blur. */
private val LAYER_BLEED = 24.dp

/** Lets what follows be this much larger on every side while taking up no more room. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val edge = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * edge, vertical = 2 * edge))
    layout((placeable.width - 2 * edge).coerceAtLeast(0), (placeable.height - 2 * edge).coerceAtLeast(0)) {
        placeable.place(-edge, -edge)
    }
}

private const val HOVERED_ALPHA = 0.75f

@Composable
fun LyricsLineItem(
    isFocused: Boolean,
    isRightAligned: Boolean,
    isCenterAligned: Boolean = false,
    onLineClicked: () -> Unit,
    onLinePressed: () -> Unit,
    blurRadius: () -> Float,
    modifier: Modifier = Modifier,
    activeAlpha: Float = 1f,
    inactiveAlpha: Float = 0.4f,
    blendMode: BlendMode = BlendMode.SrcOver,
    isInteractive: Boolean = true,
    activeScale: Float = 1.00f,
    contentAlignment: Alignment = Alignment.CenterStart,
    contentMaxWidth: Dp = Dp.Unspecified,
    /** Over 0, the line springs to its size and overshoots by this much instead of easing there. */
    bounce: Float = 0f,
    /** Gone from view and not clickable, but still holding its place. */
    isHidden: Boolean = false,
    content: @Composable () -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    val isHovered by interactions.collectIsHoveredAsState()
    val inactiveScale = if (activeScale <= 1.02f) 0.98f else (activeScale * 0.92f).coerceAtMost(1.0f)
    val scaleState by animateFloatAsState(
        targetValue = if (isFocused) activeScale else inactiveScale,
        animationSpec = if (isFocused) {
            if (bounce > 0f) spring(dampingRatio = (0.85f - 0.2f * bounce).coerceIn(0.4f, 1f), stiffness = 160f)
            else tween(durationMillis = 600, easing = LinearOutSlowInEasing)
        } else {
            tween(durationMillis = 300, easing = EaseInOut)
        },
        label = "scale"
    )

    val alphaState by animateFloatAsState(
        targetValue = when {
            isHidden -> 0f
            isFocused -> activeAlpha
            // A line under the pointer comes forward: it is about to be clicked, so it has to be readable.
            isHovered -> maxOf(inactiveAlpha, HOVERED_ALPHA)
            else -> inactiveAlpha
        },
        label = "alpha"
    )
    val sharpness by animateFloatAsState(if (isHovered) 0f else 1f, tween(200), label = "hoverBlur")

    val originX = when {
        isRightAligned -> 1f
        isCenterAligned -> 0.5f
        else -> 0f
    }

    // The hover highlight lives outside the blurred layer. Inside it, the blur smeared the highlight's
    // rounded rectangle with clamped edges, and what showed on hovering a blurred line was a "+" rather
    // than a box (issue #66).
    //
    // And it is a box of its own under the words rather than around them: its rounded clip cut the glow of a long
    // note and the top of a swelling letter off at the line's edge.
    Box(modifier = modifier.fillMaxWidth()) {
        if (isInteractive && !isHidden) Box(
            Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    interactionSource = interactions,
                    indication = LocalIndication.current,
                    onClick = onLineClicked,
                    onLongClick = onLinePressed
                )
        )
        Box(
            modifier = Modifier
                .align(contentAlignment)
                .then(if (contentMaxWidth != Dp.Unspecified) Modifier.widthIn(max = contentMaxWidth) else Modifier)
                .fillMaxWidth()
                .bleed(LAYER_BLEED)
                .graphicsLayer {
                    scaleX = scaleState
                    scaleY = scaleState
                    alpha = alphaState
                    val edge = LAYER_BLEED.toPx()
                    // The words' own bottom edge, not the layer's.
                    transformOrigin = TransformOrigin(
                        ((edge + originX * (size.width - 2 * edge)) / size.width.coerceAtLeast(1f)),
                        ((size.height - edge) / size.height.coerceAtLeast(1f)),
                    )
                    this.blendMode = blendMode
                    compositingStrategy = CompositingStrategy.Offscreen

                    val radius = blurRadius() * sharpness
                    renderEffect = if (radius > 0f) {
                        BlurEffect(
                            radiusX = radius,
                            radiusY = radius,
                            edgeTreatment = TileMode.Clamp
                        )
                    } else null
                }
                .padding(LAYER_BLEED)
        ) {
            content()
        }
    }
}
