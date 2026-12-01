package com.alananasss.kittytune.ui.player.slider

import com.alananasss.kittytune.core.awaitSeen
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

/** A report further than this from where the bar is drawn is a seek, not drift; the bar slides there. */
private const val SEEK_THRESHOLD_MS = 1_200L

/** How long the bar takes to slide to a seek's target, wheel notches included. */
private const val SEEK_GLIDE_NANOS = 280_000_000L

/** Share of the drift between the drawn position and a fresh report that is taken up per report. */
private const val DRIFT_CORRECTION = 0.35f

/** The bar never runs further than this past the last report, should the reports stop coming. */
private const val MAX_RUN_AHEAD_MS = 1_000L

/** How often a paused bar checks whether it has something to animate. */
private const val IDLE_CHECK_MS = 64L

/**
 * The playhead as the seek bars draw it, moving every frame instead of in the player's steps (issue #66).
 *
 * The player reports its position four or five times a second, and the engine's own figure moves in
 * buffer-sized steps, so a bar bound straight to it advanced in visible jerks, worst in the wide full player.
 * Between reports this runs a clock at the rate the reports have been advancing at (which also covers a
 * changed playback speed), and takes up the difference to each new report a little at a time. A report far
 * from the drawn position is a seek: the bar slides there, which also makes wheel notches one smooth run.
 *
 * @param reportedMs the player's last reported position.
 * @param isRunning whether the playhead is moving: playing, and neither loading nor being dragged.
 * @param followsInput while input owns the playhead or the decoder is seeking: show [reportedMs] directly.
 * @param trackKey a different track starts over from its own position (the mix glide handles that change).
 * @param seekRevision changes on an explicit seek, including when a whole click lands between frames.
 */
@Composable
internal fun rememberSmoothPlayhead(
    reportedMs: () -> Long,
    isRunning: Boolean,
    followsInput: Boolean,
    trackKey: Any?,
    seekRevision: Long,
    msPerPixel: Float = 0f,
    durationMs: Long = 0L,
): Long {
    val isSeen = com.alananasss.kittytune.core.LocalWindowSeen.current
    val clock = remember { PlayheadClock() }
    // The restored window can draw before the frame loop restarts.
    val shown = remember(trackKey, seekRevision, isSeen, followsInput) { mutableLongStateOf(reportedMs()) }
    // A lambda read inside the loop, not a value: reading the player's position during composition recomposed the
    // bar on each of its four or five reports a second, and each of those was a frame of its own.
    val reportedSource by rememberUpdatedState(reportedMs)
    val running by rememberUpdatedState(isRunning)
    val pixelMs by rememberUpdatedState(msPerPixel)
    val duration by rememberUpdatedState(durationMs)
    // With another app in front, the bar moves once a second, with its time label: one frame a second instead of
    // one per pixel, for a window the user is not looking at closely (each frame repaints the whole window).
    val focused by rememberUpdatedState(com.alananasss.kittytune.core.LocalWindowFocused.current)

    val ambientClock = com.alananasss.kittytune.ui.common.LocalAmbientClock.current
    val seenFlow = com.alananasss.kittytune.core.LocalWindowSeenFlow.current
    // A hidden window draws no playhead, so the clock must not keep asking for frames for one: it sat there
    // awaiting the ambient pulse for as long as music played, even minimised (see WindowVisibility).
    LaunchedEffect(shown, ambientClock) {
        shown.longValue = clock.step(reportedSource(), trackKey, direct = true, running = false, now = System.nanoTime())
        if (!isSeen || followsInput) return@LaunchedEffect
        while (isActive) {
            val animate = running || clock.isGliding
            if (!animate) {
                // Follow paused reports without asking for frames, unless a discontinuity starts a slide.
                shown.longValue = clock.step(reportedSource(), trackKey, direct = false, running = false, now = System.nanoTime())
                if (!clock.isGliding) {
                    delay(IDLE_CHECK_MS)
                    // A minimised window recomposes nothing, so isSeen above stays true: wait on the live value.
                    seenFlow.awaitSeen()
                }
                continue
            }
            // Steady playback moves the playhead a few pixels a second, which the shared ambient pulse draws as
            // smoothly as every frame would; a glide after a seek or a drag answers the user, so it keeps the
            // window's full rate (see AmbientClock).
            val step = { now: Long ->
                val next = clock.step(reportedSource(), trackKey, direct = false, running = running, now = now)
                // Only what can be seen: a new pixel of the bar, or a new second in one of its time labels.
                // Every write recomposes the bar and redraws the whole window, and in steady playback the
                // playhead crosses a pixel a few times a second while the pulse ticks ~30 times.
                if (clock.isGliding || playheadMoved(shown.longValue, next, if (focused) pixelMs else Float.MAX_VALUE, duration)) {
                    shown.longValue = next
                }
            }
            // On the same (half-rate) ticks as the seek bar's wave, so the two share their frames instead of each
            // asking for its own.
            if (clock.isGliding) withFrameNanos(step)
            else com.alananasss.kittytune.ui.common.withSlowAmbientFrameNanos(ambientClock, step)
        }
    }
    return if (!isSeen || followsInput) reportedMs() else shown.longValue
}

/**
 * Whether the playhead moved from [old] to [new] in a way the bar shows: across a whole [msPerPixel] (0 = unknown,
 * always), or into another second of the elapsed or remaining time.
 */
internal fun playheadMoved(old: Long, new: Long, msPerPixel: Float, durationMs: Long): Boolean {
    if (msPerPixel <= 0f) return old != new
    if (kotlin.math.abs(new - old) >= msPerPixel) return true
    if (Math.floorDiv(new, 1000L) != Math.floorDiv(old, 1000L)) return true
    if (durationMs > 0L && Math.floorDiv(durationMs - new, 1000L) != Math.floorDiv(durationMs - old, 1000L)) return true
    return false
}

/** The bookkeeping behind [rememberSmoothPlayhead]; plain fields, advanced once per frame. */
internal class PlayheadClock {
    private var lastKey: Any? = UNSET
    private var lastReport = 0L
    private var lastReportNanos = 0L
    private var lastFrameNanos = 0L
    private var drawn = 0.0
    private var rate = 1.0
    private var glideFrom: Double? = null
    private var glideAtNanos = 0L

    val isGliding: Boolean get() = glideFrom != null

    fun step(reported: Long, key: Any?, direct: Boolean, running: Boolean, now: Long): Long {
        val safeReported = reported.coerceAtLeast(0L)
        if (key != lastKey || direct) {
            lastKey = key
            glideFrom = null
            snapTo(safeReported, now)
            return safeReported
        }
        val previousDrawn = drawn
        val frameMs = (now - lastFrameNanos).coerceIn(0L, 200_000_000L) / 1_000_000.0
        lastFrameNanos = now
        if (running) drawn += frameMs * rate

        if (safeReported != lastReport) {
            val sinceReportMs = if (lastReportNanos == 0L) 0.0 else (now - lastReportNanos) / 1_000_000.0
            val jumpedBack = safeReported < lastReport - 50
            if (jumpedBack || abs(safeReported - drawn) > SEEK_THRESHOLD_MS) {
                // A seek, a wheel notch, or a jump back: slide there from wherever the bar is.
                glideFrom = drawn
                glideAtNanos = now
            } else {
                if (sinceReportMs in 80.0..1_000.0) {
                    val observed = (safeReported - lastReport) / sinceReportMs
                    if (observed in 0.2..4.5) rate += (observed - rate) * 0.25
                }
                drawn += (safeReported - drawn) * DRIFT_CORRECTION
            }
            lastReport = safeReported
            lastReportNanos = now
        }

        val from = glideFrom
        if (from != null) {
            val t = (now - glideAtNanos).toFloat() / SEEK_GLIDE_NANOS
            val elapsedMs = if (lastReportNanos > 0L) {
                ((now - lastReportNanos).coerceAtLeast(0L) / 1_000_000.0).coerceAtMost(MAX_RUN_AHEAD_MS.toDouble())
            } else 0.0
            val target = safeReported + if (running) elapsedMs * rate else 0.0
            if (t >= 1f) {
                glideFrom = null
                drawn = target
            } else {
                drawn = from + (target - from) * FastOutSlowInEasing.transform(t)
            }
        } else if (running) {
            drawn = maxOf(previousDrawn, drawn.coerceAtMost(safeReported + MAX_RUN_AHEAD_MS * rate))
        } else {
            drawn = safeReported.toDouble()
        }
        return drawn.toLong().coerceAtLeast(0L)
    }

    internal fun snapTo(reported: Long, now: Long) {
        drawn = reported.toDouble()
        lastReport = reported
        lastReportNanos = now
        lastFrameNanos = now
    }

    private companion object {
        val UNSET = Any()
    }
}
