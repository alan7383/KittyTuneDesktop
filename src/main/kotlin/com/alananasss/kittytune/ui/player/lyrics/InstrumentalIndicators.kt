package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.alananasss.kittytune.core.str
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

object InstrumentalIndicators {

    // The last 650 ms of the gap are trimmed so the indicator is gone before the vocal.
    const val EARLY_CUT_MS = 650L
}

// The classic interval indicator: a wavy circular ring whose sweep follows the gap's progress.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IntervalIndicatorCircle(
    gapStartMs: Long,
    gapEndMs: Long,
    positionProvider: () -> Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    val visibleState = remember(gapStartMs, gapEndMs) {
        derivedStateOf { positionProvider() in gapStartMs..(gapEndMs - InstrumentalIndicators.EARLY_CUT_MS) }
    }
    val progressState = remember(gapStartMs, gapEndMs) {
        derivedStateOf {
            val span = (gapEndMs - InstrumentalIndicators.EARLY_CUT_MS - gapStartMs).coerceAtLeast(1L)
            ((positionProvider() - gapStartMs).toFloat() / span).coerceIn(0f, 1f)
        }
    }

    val alpha = remember { Animatable(0f) }
    val rowHeight = remember { Animatable(0f) }

    LaunchedEffect(visibleState.value) {
        if (visibleState.value) {
            rowHeight.animateTo(1f, tween(200))
            alpha.animateTo(1f, tween(200))
        } else {
            alpha.animateTo(0f, tween(200))
            rowHeight.animateTo(0f, tween(200))
        }
    }

    val targetHeight = 72.dp

    val animatedProgress by animateFloatAsState(
        targetValue = progressState.value,
        animationSpec = tween(durationMillis = 100, easing = LinearEasing),
        label = "intervalProgress"
    )

    Box(
        modifier = modifier
            .height(targetHeight * rowHeight.value)
            .padding(top = 16.dp * rowHeight.value)
            .graphicsLayer {
                this.alpha = alpha.value
                clip = true
            },
        contentAlignment = Alignment.Center
    ) {
        CircularWavyProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .size(36.dp)
                .alpha(alpha.value),
            color = color,
            trackColor = color.copy(alpha = 0.2f),
        )
    }
}

/** A rounded note whose fill follows the playhead through the instrumental gap. */
@Composable
private fun InterludeNote(
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
) {
    val durationMs = (endMs - startMs).coerceAtLeast(1L)
    val fillDurationMs = (durationMs - InstrumentalIndicators.EARLY_CUT_MS).coerceAtLeast(1L)
    val fadeOutMs = 250L
    val position by rememberUpdatedState(positionProvider)
    val elapsedMs by remember(startMs, durationMs) {
        derivedStateOf(structuralEqualityPolicy()) {
            (position() - startMs).coerceIn(0L, durationMs + fadeOutMs)
        }
    }
    val note = rememberVectorPainter(Icons.Rounded.MusicNote)
    val label = str("mini_player_instrumental")

    Canvas(
        modifier = modifier
            .padding(vertical = 12.dp)
            .size(36.dp)
            .semantics { contentDescription = label }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val progress = (elapsedMs.toFloat() / fillDurationMs).coerceAtMost(1f)
        val fadeOut = ((elapsedMs - durationMs).toFloat() / fadeOutMs).coerceAtLeast(0f)
        val fillColor = lerp(activeColor, inactiveColor, fadeOut)
        val halfBand = size.height * 0.08f
        val edge = (size.height + 2f * halfBand) * (1f - progress) - halfBand

        with(note) { draw(size) }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(inactiveColor, fillColor),
                startY = edge - halfBand,
                endY = edge + halfBand,
            ),
            blendMode = BlendMode.SrcIn,
        )
    }
}

// Convenience wrapper: picks the configured indicator look for a gap.
@Composable
fun InstrumentalGapIndicator(
    kind: InstrumentalIndicatorStyleKind,
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    accentColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    when (kind) {
        InstrumentalIndicatorStyleKind.DOTS -> Unit
        InstrumentalIndicatorStyleKind.CIRCLE -> IntervalIndicatorCircle(
            gapStartMs = startMs,
            gapEndMs = endMs,
            positionProvider = positionProvider,
            color = accentColor,
            modifier = modifier
        )
        InstrumentalIndicatorStyleKind.NOTE -> InterludeNote(
            startMs = startMs,
            endMs = endMs,
            positionProvider = positionProvider,
            activeColor = accentColor,
            inactiveColor = contentColor,
            modifier = modifier
        )
        InstrumentalIndicatorStyleKind.OFF -> Unit
    }
}

// Local enum so the indicator composables do not depend on the preferences layer.
enum class InstrumentalIndicatorStyleKind { DOTS, CIRCLE, NOTE, OFF }

/**
 * The indicator of one instrumental gap in the line-by-line lyrics, in the style chosen in the settings: the
 * breathing dots, the countdown circle, the filling note, or nothing.
 */
@Composable
fun InstrumentalLineIndicator(
    style: com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle,
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    textAlign: androidx.compose.ui.text.style.TextAlign,
    accentColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val boxAlignment = when (textAlign) {
        androidx.compose.ui.text.style.TextAlign.Left, androidx.compose.ui.text.style.TextAlign.Start ->
            androidx.compose.ui.Alignment.CenterStart
        androidx.compose.ui.text.style.TextAlign.Right, androidx.compose.ui.text.style.TextAlign.End ->
            androidx.compose.ui.Alignment.CenterEnd
        else -> androidx.compose.ui.Alignment.Center
    }
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth(), contentAlignment = boxAlignment) {
        when (style) {
            com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.OFF -> Unit
            com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.DOTS ->
                com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeBreathingDots(
                    alignment = when (boxAlignment) {
                        androidx.compose.ui.Alignment.CenterStart -> com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment.Start
                        androidx.compose.ui.Alignment.CenterEnd -> com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment.End
                        else -> com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment.Unspecified
                    },
                    startTimeMs = startMs.toInt(),
                    endTimeMs = endMs.toInt(),
                    currentTimeProvider = { positionProvider().toInt() },
                    defaults = com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeBreathingDotsDefaults(breathingDotsColor = accentColor),
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            else -> InstrumentalGapIndicator(
                kind = if (style == com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.CIRCLE)
                    InstrumentalIndicatorStyleKind.CIRCLE else InstrumentalIndicatorStyleKind.NOTE,
                startMs = startMs,
                endMs = endMs,
                positionProvider = positionProvider,
                accentColor = accentColor,
                contentColor = contentColor,
            )
        }
    }
}
