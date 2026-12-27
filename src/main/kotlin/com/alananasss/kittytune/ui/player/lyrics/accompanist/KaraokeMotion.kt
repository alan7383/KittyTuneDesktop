package com.alananasss.kittytune.ui.player.lyrics.accompanist

/** How a [KaraokeLyricsView] moves and lights up. The defaults are the look it was tuned to. */
data class KaraokeMotion(
    /** Swell and lift of the letters, and the bounce of a line as it becomes the one being sung. */
    val bounce: Float = 1f,
    /** Whether a line with no word timings bounces as it starts. */
    val bouncesPlainLines: Boolean = true,
    val glow: Float = 1f,
    /** Width of the fill's soft edge. */
    val edge: Float = 1f,
    /** False fills a word whole as it starts. */
    val fillsSmoothly: Boolean = true,
    val blurStrength: Float = 1f,
    val restingOpacity: Float = 0.4f,
    val hidesPassed: Boolean = false,
    val romanizationFirst: Boolean = false,
    /** Move to a word-timed line a moment before its first word; see [focusStarts]. */
    val anticipates: Boolean = false,
    val springSpeed: Float = 1f,
    val cascade: Float = 0f,
)

/** The most a line is brought forward, and the least when the line before runs right up to it. */
private const val ANTICIPATE_MAX_MS = 600
private const val ANTICIPATE_MIN_MS = 160

/**
 * When the view turns to each line: before its first word, by as much of the quiet before it as [ANTICIPATE_MAX_MS]
 * allows, so the line is in place when the voice arrives instead of travelling under its first words.
 *
 * Only the view uses these. The words fill at their own times, and clicking a line still seeks to its real start.
 */
internal fun focusStarts(starts: IntArray, ends: IntArray, anticipates: Boolean): IntArray {
    if (!anticipates) return starts
    val out = IntArray(starts.size)
    var sungUntil = 0
    for (i in starts.indices) {
        val quiet = starts[i] - sungUntil
        // Never before the previous line has turned up itself, or two lines would trade places at once.
        val floor = if (i == 0) 0 else out[i - 1] + 1
        out[i] = maxOf(starts[i] - quiet.coerceIn(ANTICIPATE_MIN_MS, ANTICIPATE_MAX_MS), minOf(floor, starts[i]), 0)
        sungUntil = maxOf(sungUntil, ends[i])
    }
    return out
}
