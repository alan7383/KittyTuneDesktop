package com.alananasss.kittytune.ui.player.slider

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.alananasss.kittytune.audio.automix.AutomixManager
import com.alananasss.kittytune.core.LocalWindowSeen
import com.alananasss.kittytune.core.LocalWindowSeenFlow
import com.alananasss.kittytune.core.awaitSeen
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.PlaybackTrackKey
import com.alananasss.kittytune.media.CrossfadePlayback
import kotlin.math.exp
import kotlin.math.pow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.StateFlow

/** The countdown starts this many beats before a mix; see the automix loop in PlayerViewModel. */
private const val COUNTDOWN_BEATS = 16

/** How closely the bar follows the crossfade's published progress: the time constant of the follow, in seconds. */
private const val PROGRESS_FOLLOW_SECONDS = 0.07f

/**
 * The countdown lights the current playhead. Once the incoming track takes over, its playhead
 * glides for as long as the corresponding audio transition owns it.
 */
@Stable
class MixTransition internal constructor(
    private val playback: State<CrossfadePlayback?>,
    private val beatsLeft: State<Int?>,
    private val countdown: State<Float>,
    private val beatPulse: State<Float>,
    private val enabled: Boolean = true,
) {
    private var lastTrackKey: PlaybackTrackKey? = null
    private var lastShown = 0f
    private var glideFrom: Float? = null
    private var glideId: Long? = null
    private var smoothed by mutableStateOf<CrossfadePlayback?>(null)

    /**
     * Record the playhead while dragging so a subsequent mix starts from the position the user saw.
     */
    internal fun noteShown(fraction: Float, trackKey: PlaybackTrackKey? = lastTrackKey) {
        lastTrackKey = trackKey
        lastShown = fraction
        glideFrom = null
        glideId = null
    }

    internal fun shownFraction(actualFraction: Float, trackKey: PlaybackTrackKey?): Float {
        val fade = if (enabled && trackKey != null) playback.value?.takeIf { it.incomingTrack == trackKey } else null
        if (trackKey != lastTrackKey) {
            glideFrom = lastShown.takeIf { lastTrackKey != null && fade != null }
            glideId = fade?.id
            lastTrackKey = trackKey
        }

        val from = glideFrom
        if (from == null || fade == null || glideId != fade.id) {
            noteShown(actualFraction, trackKey)
            return actualFraction
        }
        val eased = FastOutSlowInEasing.transform(progressOf(fade))
        return lerp(from, actualFraction, eased).also { lastShown = it }
    }

    internal fun follow(fade: CrossfadePlayback, seconds: Float) {
        val previous = smoothed?.takeIf { it.id == fade.id }?.progress ?: fade.progress
        smoothed = fade.copy(progress = lerp(previous, fade.progress, 1f - exp(-seconds / PROGRESS_FOLLOW_SECONDS)))
    }

    private fun progressOf(fade: CrossfadePlayback) = smoothed?.takeIf { it.id == fade.id }?.progress ?: fade.progress

    /** How strongly the glow shows, 0..1. */
    internal fun glowIntensity(): Float {
        if (!enabled || lastTrackKey == null) return 0f
        val live = playback.value
        if (live != null) {
            if (live.incomingTrack != lastTrackKey) return 0f
            val fade = progressOf(live)
            val rise = (fade / 0.1f).coerceAtMost(1f)
            return rise * (1f - fade).pow(0.6f)
        }
        if (beatsLeft.value == null) return 0f
        // Breathes with the beat, as a smooth swell: the beat clock is a ramp that starts over on every beat, and drawn as it
        // is it made the glow jump brighter once a beat.
        val swell = 0.5f + 0.5f * kotlin.math.cos((1f - beatPulse.value) * 2f * Math.PI.toFloat())
        return FastOutSlowInEasing.transform(countdown.value) * (0.88f + 0.12f * swell)
    }
}

@Composable
internal fun rememberMixTransition(
    isLocal: Boolean,
    liveMix: StateFlow<CrossfadePlayback?> = MusicManager.player.crossfadePlayback,
): MixTransition {
    val playback = liveMix.collectAsState()
    val mixId by remember(playback) { derivedStateOf { playback.value?.id } }
    val beatsLeft = AutomixManager.mixBeatsLeft.collectAsState()
    val debug by AutomixManager.automixDebugInfo.collectAsState()
    val enabled = isLocal && LocalWindowSeen.current
    val seenFlow = LocalWindowSeenFlow.current
    val beats = beatsLeft.value.takeIf { enabled }

    // 0 sixteen beats out, 1 on the last one; eased so the change between beats is not a step.
    val countdown = animateFloatAsState(
        targetValue = beats?.let { 1f - (it - 1).toFloat() / COUNTDOWN_BEATS }?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = if (beats == null) snap() else tween(400, easing = FastOutSlowInEasing),
        label = "mixCountdown",
    )
    val beatMs = debug?.outBpm?.takeIf { it > 0f }?.let { 60_000f / it }?.toInt()?.coerceIn(250, 1000) ?: 500
    // Runs only through the countdown. An infinite transition asked for a frame sixty times a second for as long as the
    // player was open, mixing or not, which is the steady cost the heavy full-screen player did not need.
    val beatPulse = remember { mutableFloatStateOf(1f) }
    val counting = beats != null
    LaunchedEffect(counting, beatMs, seenFlow) {
        if (!counting) {
            beatPulse.floatValue = 1f
            return@LaunchedEffect
        }
        val startedAt = System.nanoTime()
        while (isActive) {
            seenFlow.awaitSeen()
            withFrameNanos { now ->
                val phase = ((now - startedAt) / 1_000_000L % beatMs).toFloat() / beatMs
                beatPulse.floatValue = 1f - phase
            }
        }
    }
    val mix = remember(enabled, playback) {
        MixTransition(playback, beatsLeft, countdown, beatPulse, enabled)
    }
    LaunchedEffect(mix, mixId, seenFlow) {
        val id = mixId ?: return@LaunchedEffect
        if (!enabled) return@LaunchedEffect
        var last = 0L
        while (isActive) {
            if (!seenFlow.value) {
                last = 0L
                seenFlow.awaitSeen()
            }
            withFrameNanos { now ->
                val fade = playback.value?.takeIf { it.id == id } ?: return@withFrameNanos
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                last = now
                mix.follow(fade, dt)
            }
        }
    }
    return mix
}

/**
 * Draws the mix glow behind a seek bar: a soft band that starts at the playhead and spreads towards the end
 * of the bar.
 *
 * While counting down it reaches further on every beat and gets to the end on the last one; while the bar
 * glides home it stretches from the moving playhead to the end and fades with the old track.
 *
 * @param shownFraction where the playhead is drawn, 0..1, as returned by [MixTransition.shownFraction].
 */
fun Modifier.mixGlow(mix: MixTransition, color: Color, shownFraction: () -> Float): Modifier = drawBehind {
    val intensity = mix.glowIntensity()
    if (intensity <= 0.01f) return@drawBehind
    drawMixGlowBand(startX = shownFraction().coerceIn(0f, 1f) * size.width, endX = size.width, centerY = size.height / 2f, color = color, intensity = intensity)
}

/**
 * The glow itself: a soft band from the middle of the thumb to the end of the bar, brightest at the thumb. The seek bars that
 * draw their own thumb call this with its real position, so the glow starts where the thumb is drawn and not where the value
 * says it should be.
 */
internal fun DrawScope.drawMixGlowBand(startX: Float, endX: Float, centerY: Float, color: Color, intensity: Float) {
    if (endX - startX < 1f) return
    // Three strokes of falling strength and growing width read as one soft band, without a blur pass.
    for ((width, alpha) in GLOW_LAYERS) {
        drawLine(
            brush = Brush.horizontalGradient(
                0f to color.copy(alpha = alpha * intensity),
                0.6f to color.copy(alpha = alpha * intensity * 0.45f),
                1f to Color.Transparent,
                startX = startX,
                endX = endX,
            ),
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = width.dp.toPx(),
            cap = StrokeCap.Butt,
        )
    }
}

/** Width in dp and peak alpha of each stroke of the glow, widest and faintest first. */
private val GLOW_LAYERS = listOf(18f to 0.10f, 10f to 0.18f, 4f to 0.42f)
