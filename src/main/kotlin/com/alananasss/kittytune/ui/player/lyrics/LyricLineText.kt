package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.LyricsDisplayStyle
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * How one line of lyrics looks, in one place (issue #33).
 *
 * The full screen and the right-hand panel drew their lines independently, and they had drifted into
 * disagreeing about what the *same named setting* does. Under "scale" the full screen shrank every other
 * line by a flat 14% while the panel grew the current one by 18%; under "focus" the full screen blurred and
 * the panel did not; and word-by-word karaoke existed only on the full screen, so anyone who preferred the
 * panel never saw the feature they had switched on.
 *
 * Two things live here as a result: the *decision* about how a line at a given distance from the current one
 * should look ([LyricLineStyling]), and the *drawing* of the line itself ([LyricLineText]). The two views
 * still own their own typography and layout — a headline on a full screen is not a title in a side panel —
 * but they can no longer disagree about the things a user chose.
 */
internal data class LyricLineTreatment(
    val scale: Float,
    val alpha: Float,
    val blur: Dp,
)

/**
 * The visual treatment of a line, by how far it is from the one being sung.
 *
 * Graduated rather than on/off. The request that prompted this arrived as a sketch of five stacked lines
 * labelled "more lower / lower / standard / lower / more lower": size falls away with distance in both
 * directions, so the current line reads as the near one rather than merely the bold one. A single step —
 * which is what was implemented — gives none of that; it just makes the other lines smaller.
 */
internal object LyricLineStyling {

    /** One line either side of the current one. */
    const val SCALE_NEAR = 0.90f

    /** Two lines away. */
    const val SCALE_MID = 0.82f

    /** Three or more. It stops falling here: past this, lines are decoration and shrinking them further
     *  only costs legibility. */
    const val SCALE_FAR = 0.78f

    /** How far back "focus" pushes everything that is not the current line. */
    const val FOCUS_ALPHA = 0.18f

    /** Already sung, in the two styles that do not override it. Dimmer than what is coming. */
    const val PAST_ALPHA = 0.45f

    /** Still to come — the half worth reading, so it stays brighter than the half already gone. */
    const val UPCOMING_ALPHA = 0.70f

    /**
     * @param distance `index - activeIndex`; zero is the line being sung, negative is already past.
     * @param focusBlur how much to blur the rest under [LyricsDisplayStyle.FOCUS]. A parameter because it
     *   is the one part of the treatment that cannot be shared blindly: the radius that reads as soft focus
     *   behind a 42 sp headline erases a 16 sp line in a panel.
     * @param blurEnabled whether to apply blur effect for FOCUS/SCALE_FOCUS styles (when false, blur is 0).
     */
    fun treatmentFor(
        style: LyricsDisplayStyle,
        distance: Int,
        focusBlur: Dp = 2.dp,
        blurEnabled: Boolean = true,
    ): LyricLineTreatment {
        val isActive = distance == 0
        val hasScale = style == LyricsDisplayStyle.SCALE || style == LyricsDisplayStyle.SCALE_FOCUS
        val hasFocus = style == LyricsDisplayStyle.FOCUS || style == LyricsDisplayStyle.SCALE_FOCUS
        val scale = when {
            isActive || !hasScale -> 1f
            else -> when (kotlin.math.abs(distance)) {
                1 -> SCALE_NEAR
                2 -> SCALE_MID
                else -> SCALE_FAR
            }
        }
        val alpha = when {
            isActive -> 1f
            hasFocus -> FOCUS_ALPHA
            distance < 0 -> PAST_ALPHA
            else -> UPCOMING_ALPHA
        }
        val blur = if (!isActive && hasFocus && blurEnabled) focusBlur else 0.dp
        return LyricLineTreatment(scale = scale, alpha = alpha, blur = blur)
    }
}

/**
 * The words of one line, drawn the way the reader asked for.
 *
 * Three renderings, in order of how much the source gives us:
 *
 * 1. **Word timings and the fill effect** — the line is drawn twice, dim underneath and bright on top, and
 *    the bright copy is clipped to a path that grows through the characters. That is what makes a word fill
 *    letter by letter instead of snapping on.
 * 2. **Word timings alone** — one pass, each word coloured by whether it has been reached.
 * 3. **Neither** — the plain line.
 *
 * The panel used to have only the third, whatever the setting said. It now shares all three with the full
 * screen, which is the only way "highlight the lyrics word by word" can mean the same thing in both.
 *
 * @param positionMs supplies the playback position the drawing should reflect, already adjusted by
 *   the user's offset. A provider rather than a value so the per-frame interpolation is read where
 *   it lands — in the draw phase for the fill, in a derived state for the word colouring — instead
 *   of recomposing this whole composable sixty times a second.
 * @param inactiveColor a line that is not the current one.
 * @param unsungColor the part of the *current* line that has not been reached yet. A separate colour because
 *   it is a separate thing: text waiting its turn inside the line being sung, not a line out of focus.
 * @param textModifier applied to the text itself, for decoration that has to draw over the glyphs — the
 *   full screen's hover rule. Kept separate from [modifier] because that one lays the line out.
 */
/**
 * The top-to-bottom fill of a line-by-line lyric line (port of Android PR #83): while the line is current, a soft
 * gradient band travels down the text at the pace of playback, lit above and dim below, with a glow that grows
 * as the line goes. Only for lines without word timings.
 */
internal data class LyricSweepSpec(
    val brightColor: Color,
    val dimColor: Color,
    val progress: () -> Float,
)

@Composable
internal fun LyricLineText(
    line: LyricLine,
    isActive: Boolean,
    positionMs: () -> Float,
    wordSync: Boolean,
    fillEffect: Boolean,
    activeStyle: TextStyle,
    inactiveStyle: TextStyle,
    activeColor: Color,
    inactiveColor: Color,
    unsungColor: Color,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    /** Fill the width given. Off, the line is as wide as its words are, up to what it was given. */
    fillWidth: Boolean = true,
    /** The line-by-line sweep, for the current line; ignored when the line has word timings. */
    sweep: LyricSweepSpec? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val words = if (wordSync && isActive) line.words else emptyList()
    val fullWidth = if (fillWidth) Modifier.fillMaxWidth() else Modifier

    // A line changing state fades into it instead of switching colour on the spot: lit to dim as it is left behind,
    // dim to waiting as it becomes the one sung. Both used to snap, on the frame the song reached the next line.
    val litColor by animateColorAsState(
        if (isActive) activeColor else inactiveColor, tween(LINE_STATE_MS, easing = FastOutSlowInEasing), label = "lit",
    )
    val waitingColor by animateColorAsState(
        if (isActive) unsungColor else inactiveColor, tween(LINE_STATE_MS, easing = FastOutSlowInEasing), label = "waiting",
    )

    if (words.isEmpty()) {
        if (sweep != null && isActive) {
            // The band's position is read in a derivedStateOf, so only the current line follows the clock.
            var textHeightPx by remember { mutableFloatStateOf(1f) }
            val sweepProgress by remember(sweep) { derivedStateOf { sweep.progress().coerceIn(0f, 1f) } }
            val bandOrigin = sweepProgress * textHeightPx
            // A finished line is fully lit: the soft band would otherwise leave its last pixels half-dim.
            val sweepDone = sweepProgress >= 1f
            val brush = if (sweepDone) null else Brush.verticalGradient(
                colors = listOf(sweep.brightColor, sweep.dimColor),
                startY = bandOrigin - 10f,
                endY = bandOrigin + 10f,
            )
            Text(
                text = line.text,
                style = activeStyle.copy(
                    brush = brush,
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = sweep.brightColor.copy(alpha = 0.5f),
                        blurRadius = sweepProgress * 20f,
                    ),
                ),
                color = if (sweepDone) sweep.brightColor else Color.White, // ignored while a brush is set
                textAlign = textAlign,
                maxLines = maxLines,
                overflow = overflow,
                modifier = modifier.then(fullWidth).then(textModifier),
                onTextLayout = {
                    textHeightPx = it.size.height.toFloat().coerceAtLeast(1f)
                    onTextLayout(it)
                },
            )
            return
        }
        Text(
            text = line.text,
            style = if (isActive) activeStyle else inactiveStyle,
            color = litColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier.then(fullWidth).then(textModifier),
            onTextLayout = onTextLayout,
        )
        return
    }

    // Rebuilt from the words rather than using line.text: the timings index into this string, and the two
    // can differ by a space.
    val text = remember(words) { words.joinToString("") { it.text } }

    if (!fillEffect) {
        // Derived rather than built during composition: the string only differs from the previous
        // one when a word flips from unsung to sung, so this recomposes on word boundaries instead
        // of every frame.
        val coloured by remember(words, activeColor, unsungColor, positionMs) {
            derivedStateOf {
                buildAnnotatedString {
                    for (word in words) {
                        val reached = positionMs() >= word.startTime
                        withStyle(SpanStyle(color = if (reached) activeColor else unsungColor)) {
                            append(word.text)
                        }
                    }
                }
            }
        }
        Text(
            text = coloured,
            style = activeStyle,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier.then(fullWidth).then(textModifier),
            onTextLayout = onTextLayout,
        )
        return
    }

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val layerPaint = remember { Paint() }

    // Sent back within the line (clicking the line being sung starts it again), the fill used to empty in one frame.
    // It runs back instead: [rewind] is how far behind the playhead the drawing still is, easing to nothing.
    val rewind = remember { Animatable(0f) }
    val currentPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(Unit) {
        val scope = this
        var last = currentPosition()
        snapshotFlow { currentPosition() }.collect { now ->
            val back = last - now
            last = now
            if (back > REWIND_MIN_MS) scope.launch {
                rewind.snapTo(rewind.value + back)
                rewind.animateTo(0f, tween(REWIND_MS, easing = FastOutSlowInEasing))
            }
        }
    }
    val keepPath = remember { Path() }
    val ranges = remember(words) {
        var start = 0
        words.map { word ->
            val range = start to start + word.text.length
            start += word.text.length
            range
        }
    }

    Box(modifier.then(fullWidth)) {
        Text(
            text = text,
            style = activeStyle,
            color = waitingColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = fullWidth.then(textModifier),
            onTextLayout = {
                layout = it
                onTextLayout(it)
            },
        )
        Text(
            text = text,
            style = activeStyle,
            color = activeColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = fullWidth.drawWithContent {
                val result = layout ?: return@drawWithContent
                // Read here, in the draw phase: the frame-clock state write invalidates the draw
                // only, not the composition. Clamped to this line's own end so the fill can only
                // ever complete, never overrun and then snap back when the next line takes over.
                val rawPosition = positionMs() + rewind.value
                val position =
                    if (line.endTime > line.startTime) rawPosition.coerceAtMost(line.endTime.toFloat())
                    else rawPosition
                val region = sungRegion(result, words, ranges, text.length, position)
                // The bright copy is drawn in a layer and the part not sung yet rubbed out of it, with the playhead's
                // edge fading instead of cut straight: the same soft fill the full screen's karaoke has.
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
                    this@drawWithContent.drawContent()
                    keepPath.rewind()
                    keepPath.addPath(region.sung)
                    region.band?.let { keepPath.addRect(it) }
                    // Everything outside the sung part is rubbed out; clipping to the difference needs no extra paths.
                    clipPath(keepPath, clipOp = ClipOp.Difference) {
                        drawRect(Color.White, size = size, blendMode = BlendMode.DstOut)
                    }
                    region.band?.let { band ->
                        drawRect(
                            brush = Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.White, startX = band.left, endX = band.right),
                            topLeft = band.topLeft,
                            size = band.size,
                            blendMode = BlendMode.DstOut,
                        )
                    }
                    canvas.restore()
                }
            },
        )
    }
}

/** What has been sung of a line: [sung] in full, and [band], the soft edge at the playhead, which fades out to the right. */
private class SungRegion(val sung: Path, val band: Rect?)

/**
 * The region of the line that has been sung by [positionMs].
 *
 * Whole characters for words already finished, and a fraction of one character for the word in progress, which is
 * what separates a smooth fill from a word-by-word jump. The edge at the playhead is a band that narrows to nothing
 * at a word's start and end, as the full screen's fill does, so a finished word is never left half faded.
 */
private fun sungRegion(
    layout: TextLayoutResult,
    words: List<LyricWord>,
    ranges: List<Pair<Int, Int>>,
    textLength: Int,
    positionMs: Float,
): SungRegion {
    val path = Path()
    val lastIndex = (textLength - 1).coerceAtLeast(0)
    var band: Rect? = null

    for (i in words.indices) {
        val word = words[i]
        val (from, to) = ranges[i]
        if (from >= to) continue

        if (positionMs >= word.endTime) {
            for (c in from until to) path.addRect(layout.getBoundingBox(c.coerceIn(0, lastIndex)))
            continue
        }
        if (positionMs < word.startTime) continue

        val span = (word.endTime - word.startTime).coerceAtLeast(1L)
        val progress = ((positionMs - word.startTime) / span).coerceIn(0f, 1f)
        val exact = progress * (to - from)
        val whole = exact.toInt()
        for (c in from until from + whole) path.addRect(layout.getBoundingBox(c.coerceIn(0, lastIndex)))

        val partial = from + whole
        if (partial < to) {
            val box = layout.getBoundingBox(partial.coerceIn(0, lastIndex))
            val edge = box.left + (box.right - box.left) * (exact - whole)
            val wordLeft = layout.getBoundingBox(from.coerceIn(0, lastIndex)).left
            val wordRight = layout.getBoundingBox((to - 1).coerceIn(0, lastIndex)).right
            // A word broken across two rows has no single width to fade over.
            val soft = if (wordRight > wordLeft) minOf(box.height * SOFT_EDGE_EMS, (edge - wordLeft) * 2f, (wordRight - edge) * 2f) else 0f
            val half = soft.coerceAtLeast(0f) / 2f
            path.addRect(Rect(box.left, box.top, (edge - half).coerceAtLeast(box.left), box.bottom))
            if (half > 0.5f) band = Rect(edge - half, box.top, edge + half, box.bottom)
        }
    }
    return SungRegion(path, band)
}

/**
 * Where a line sits across its row: [bias] from -1 (start) to 1 (end), and the margins that push a duet line to its
 * singer's side. Animated, so a song whose voices arrive after its lyrics are shown moves its lines apart instead of
 * throwing them to either side in one frame.
 */
internal class LinePlacement(val bias: Float, val start: Dp, val end: Dp) {
    val alignment: androidx.compose.ui.Alignment.Horizontal get() = androidx.compose.ui.BiasAlignment.Horizontal(bias)

    /** The horizontal pivot to scale the line about: the edge it is aligned to. */
    val pivotX: Float get() = (bias + 1f) / 2f
}

@Composable
internal fun animateLinePlacement(textAlign: TextAlign, start: Dp, end: Dp): LinePlacement {
    val target = when (textAlign) {
        TextAlign.Center, TextAlign.Justify -> 0f
        TextAlign.End, TextAlign.Right -> 1f
        else -> -1f
    }
    val spec = tween<Float>(LINE_PLACEMENT_MS, easing = FastOutSlowInEasing)
    val dpSpec = tween<Dp>(LINE_PLACEMENT_MS, easing = FastOutSlowInEasing)
    val bias by androidx.compose.animation.core.animateFloatAsState(target, spec, label = "lineBias")
    val startPad by androidx.compose.animation.core.animateDpAsState(start, dpSpec, label = "lineStart")
    val endPad by androidx.compose.animation.core.animateDpAsState(end, dpSpec, label = "lineEnd")
    return LinePlacement(bias, startPad, endPad)
}

private const val LINE_PLACEMENT_MS = 550

/** How long a line takes to fade from one state to the other as the song moves on. */
private const val LINE_STATE_MS = 420

/** A jump back smaller than this is the position settling, not a seek, and is followed as it is. */
private const val REWIND_MIN_MS = 150f

/** How long the fill takes to run back after a jump back within the line. */
private const val REWIND_MS = 380

/** The widest the fill's soft edge gets, as a multiple of the line's height. */
private const val SOFT_EDGE_EMS = 1.6f

/**
 * The playback position, interpolated between the player's reports (issue #33).
 *
 * The player reports roughly four times a second. A fill driven straight off that advances in visible steps,
 * so this runs a per-frame estimate from the last report — scaled by the playback speed, because at 2× the
 * words arrive twice as fast.
 *
 * Bounded by [MAX_EXTRAPOLATION_MS] on purpose. The player stops reporting while it buffers, seeks or is
 * scrubbed, and an unbounded estimate then ran the highlight off to the end of the line and snapped it back
 * when the real position finally arrived — reported as "one line goes straight to the end and jumps around".
 *
 * Shared so the panel's fill is as smooth as the full screen's rather than stepping four times a second.
 *
 * Returns the raw State on purpose: read it where it is used — inside a draw lambda (redraw only) or a
 * [derivedStateOf] (recomposition only when the derived value changes) — never straight into a composition.
 * The old Float-returning signature forced every caller to read the per-frame value during composition,
 * which recomposed the visible lyric lines and the mini-player at 60 fps for the whole song.
 */
/**
 * Interpolated playback position, updated per frame so word-fill and progress move smoothly between
 * the player's 4–5 Hz position reports.
 *
 * Takes a `() -> Long` lambda (not a `Long`) so the caller's composable doesn't recompose on every
 * position tick. The lambda is read inside the frame loop, where a jump > 200 ms (a seek or a
 * re-sync report) snaps the smooth position to the reported value, and small deltas are
 * extrapolated from the last known anchor. This matches the old `LaunchedEffect(positionMs, …)`
 * restart-on-every-tick behaviour without invalidating the caller's composition.
 */
@Composable
internal fun rememberSmoothPosition(
    positionMs: () -> Long,
    isPlaying: Boolean,
    speed: Float,
    slow: Boolean = false,
): State<Float> {
    val initial = positionMs()
    val smooth = remember { mutableFloatStateOf(initial.toFloat()) }
    var hasBeenPlaying by remember { mutableStateOf(false) }
    // The playback position for the words moves on the shared ambient pulse, not every frame: it is what kept the full
    // player redrawing at the display's rate — 240 times a second on a 240 Hz monitor — for as long as a song played
    // (see AmbientClock). Line changes and scrolls the reader starts are animations of their own and keep the full rate.
    val ambientClock = com.alananasss.kittytune.ui.common.LocalAmbientClock.current
    LaunchedEffect(isPlaying, speed, ambientClock) {
        if (!isPlaying) {
            if (!hasBeenPlaying) {
                smooth.floatValue = positionMs().toFloat()
            }
            val pausedAtWallMs = System.currentTimeMillis()
            var isFirstEmission = true
            snapshotFlow { positionMs() }.collect { reported ->
                if (isFirstEmission) {
                    isFirstEmission = false
                    return@collect
                }
                val reportedF = reported.toFloat()
                val delta = kotlin.math.abs(reportedF - smooth.floatValue)
                val settledAfterPause = (System.currentTimeMillis() - pausedAtWallMs) >= PAUSE_SETTLE_WINDOW_MS
                if (!hasBeenPlaying || reported == 0L || delta > PAUSE_SETTLE_TOLERANCE_MS || settledAfterPause) {
                    smooth.floatValue = reportedF
                }
            }
            return@LaunchedEffect
        }
        hasBeenPlaying = true
        var lastReported = positionMs().toFloat()
        var lastReportedAtMs = System.currentTimeMillis()
        while (isActive) {
            val onTick: (Long) -> Unit = {
                val now = System.currentTimeMillis()
                val reported = positionMs().toFloat()
                if (reported != lastReported) {
                    lastReported = reported
                    lastReportedAtMs = now
                }
                val elapsed = (now - lastReportedAtMs).coerceIn(0L, MAX_EXTRAPOLATION_MS)
                val candidate = lastReported + (elapsed * speed)
                val backwardsLag = smooth.floatValue - candidate
                smooth.floatValue = if (backwardsLag in 0.001f..PAUSE_SETTLE_TOLERANCE_MS) {
                    smooth.floatValue
                } else {
                    candidate
                }
            }
            // [slow]: the half-rate ticks the player bar's seek bar also moves on, so the line beside it costs no
            // frames of its own (each one repaints the whole window).
            if (slow) com.alananasss.kittytune.ui.common.withSlowAmbientFrameNanos(ambientClock, onTick)
            else com.alananasss.kittytune.ui.common.withAmbientFrameNanos(ambientClock, onTick)
        }
    }
    return smooth
}

/** One report interval plus slack. Past this the estimate is guessing, not interpolating. */
private const val MAX_EXTRAPOLATION_MS = 400L
private const val PAUSE_SETTLE_TOLERANCE_MS = 700f
private const val PAUSE_SETTLE_WINDOW_MS = 500L

/**
 * This line with its words timed evenly across it, when it has none of its own timings (a line timed only as a whole).
 *
 * Each word gets a share of the time in proportion to its letters, so the line can fill in smoothly like one timed
 * word by word, if only by a guess. The line's own end is used when it has one, else [fallbackEndMs] (usually where
 * the next line starts), else a few seconds.
 */
internal fun LyricLine.withEvenWords(fallbackEndMs: Long?): LyricLine {
    if (words.isNotEmpty() || text.isBlank()) return this
    val end = when {
        endTime > startTime -> endTime
        fallbackEndMs != null && fallbackEndMs > startTime -> fallbackEndMs
        else -> startTime + DEFAULT_LINE_MS
    }
    val pieces = Regex("""\S+\s*""").findAll(text).map { it.value }.toList()
    if (pieces.isEmpty()) return this
    val weights = pieces.map { it.trimEnd().length.coerceAtLeast(1) }
    val total = weights.sum().toDouble()
    val span = (end - startTime).toDouble()
    var elapsed = 0
    val timed = pieces.mapIndexed { i, piece ->
        val from = startTime + (span * elapsed / total).toLong()
        elapsed += weights[i]
        val to = startTime + (span * elapsed / total).toLong()
        LyricWord(piece, from, to)
    }
    return copy(words = timed, endTime = end)
}

private const val DEFAULT_LINE_MS = 4_000L
