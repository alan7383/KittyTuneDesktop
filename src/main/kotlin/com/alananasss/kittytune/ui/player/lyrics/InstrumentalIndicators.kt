package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.graphics.drawscope.scale
import com.alananasss.kittytune.core.str
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

object InstrumentalIndicators {

    /** How long after the line ends the indicator starts to show: the last word rings out first. */
    const val APPEAR_DELAY_MS = 350L

    /** How long it takes to fade in. */
    const val FADE_IN_MS = 500L

    /** How long it takes to swell and fade out. */
    const val FADE_OUT_MS = 450L

    /**
     * How long before the next line it is gone. Spotify and Apple Music leave about a second of nothing between the
     * indicator and the vocal, so the singer's entry is not crowded by a shape still on screen (tester round, item 4).
     */
    const val LEAD_MS = 1000L

    /** Kept for the callers that trim a gap by hand: the indicator is gone this long before the vocal. */
    const val EARLY_CUT_MS = LEAD_MS
}

/**
 * Where an instrumental indicator is in its life over one gap: it fades in shortly after the line ends, fills at an
 * even speed, swells a touch and fades out, and is gone about a second before the next line.
 *
 * A short gap scales every phase down together, so it still goes through all of them.
 */
internal class GapEnvelope(private val startMs: Long, private val endMs: Long) {
    private val span = (endMs - startMs).coerceAtLeast(1L)
    private val nominal = InstrumentalIndicators.APPEAR_DELAY_MS + InstrumentalIndicators.FADE_IN_MS +
        InstrumentalIndicators.FADE_OUT_MS + InstrumentalIndicators.LEAD_MS + MIN_FILL_MS
    private val factor = if (span < nominal) span.toFloat() / nominal else 1f
    private val appearAt = startMs + (InstrumentalIndicators.APPEAR_DELAY_MS * factor).toLong()
    private val fadeInMs = (InstrumentalIndicators.FADE_IN_MS * factor).coerceAtLeast(1f)
    private val fadeOutMs = (InstrumentalIndicators.FADE_OUT_MS * factor).coerceAtLeast(1f)

    /** When it is fully gone. */
    val goneAtMs: Long = endMs - (InstrumentalIndicators.LEAD_MS * factor).toLong()
    private val fadeOutAt = goneAtMs - fadeOutMs.toLong()

    /** How visible it is, 0 to 1, eased both ways. */
    fun alpha(t: Long): Float = when {
        t < appearAt || t >= goneAtMs -> 0f
        t < appearAt + fadeInMs -> FastOutSlowInEasing.transform((t - appearAt) / fadeInMs)
        t >= fadeOutAt -> 1f - FastOutSlowInEasing.transform((t - fadeOutAt) / fadeOutMs)
        else -> 1f
    }

    /** How full it is, 0 to 1, rising at an even speed from when it appears to when it starts to leave. */
    fun fill(t: Long): Float = ((t - appearAt).toFloat() / (fadeOutAt - appearAt).coerceAtLeast(1L)).coerceIn(0f, 1f)

    /** Its size: grows in, then a small swell before it shrinks away, as the others do. */
    fun scale(t: Long): Float = when {
        t < appearAt || t >= goneAtMs -> 0f
        t < appearAt + fadeInMs -> 0.6f + 0.4f * FastOutSlowInEasing.transform((t - appearAt) / fadeInMs)
        t >= fadeOutAt -> {
            val p = ((t - fadeOutAt) / fadeOutMs).coerceIn(0f, 1f)
            // Up to 1.12 in the first third, then down to 0.5 as it fades.
            if (p < 0.33f) 1f + 0.12f * FastOutSlowInEasing.transform(p / 0.33f)
            else 1.12f - 0.62f * FastOutSlowInEasing.transform((p - 0.33f) / 0.67f)
        }
        else -> 1f
    }

    private companion object {
        const val MIN_FILL_MS = 1500L
    }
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
    val envelope = remember(gapStartMs, gapEndMs) { GapEnvelope(gapStartMs, gapEndMs) }
    val position by rememberUpdatedState(positionProvider)
    val time by remember { derivedStateOf { position() } }

    Box(
        modifier = modifier
            .height(72.dp)
            .padding(top = 16.dp)
            .graphicsLayer {
                alpha = envelope.alpha(time)
                val s = envelope.scale(time)
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center
    ) {
        CircularWavyProgressIndicator(
            progress = { envelope.fill(position()) },
            modifier = Modifier.size(36.dp),
            color = color,
            trackColor = color.copy(alpha = 0.2f),
        )
    }
}

/** A rounded note whose fill follows the playhead through the instrumental gap; see [GapEnvelope]. */
@Composable
private fun InterludeNote(
    startMs: Long,
    endMs: Long,
    positionProvider: () -> Long,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
) {
    val envelope = remember(startMs, endMs) { GapEnvelope(startMs, endMs) }
    val position by rememberUpdatedState(positionProvider)
    val note = rememberVectorPainter(Icons.Rounded.MusicNote)
    val label = str("mini_player_instrumental")

    Canvas(
        modifier = modifier
            .padding(vertical = 12.dp)
            .size(36.dp)
            .semantics { contentDescription = label }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val t = position()
        val alpha = envelope.alpha(t)
        if (alpha <= 0f) return@Canvas
        val progress = envelope.fill(t)
        val halfBand = size.height * 0.08f
        val edge = (size.height + 2f * halfBand) * (1f - progress) - halfBand

        scale(envelope.scale(t)) {
            with(note) { draw(size, alpha = alpha) }
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(inactiveColor, activeColor),
                    startY = edge - halfBand,
                    endY = edge + halfBand,
                ),
                blendMode = BlendMode.SrcIn,
            )
        }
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
