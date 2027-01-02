package com.alananasss.kittytune.audio.beat

import com.alananasss.kittytune.audio.automix.BeatAnalyzer
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The last few seconds of decoded sound, kept only while something on screen reads it.
 *
 * The decoder runs ahead of the speakers, so what is heard now was decoded a moment ago: the samples are kept by
 * their place in the stream and asked for by it. Written on the audio thread and read on another without a lock: a
 * window caught mid-write is one wrong frame of a smoothed animation.
 */
class PcmTail {
    @Volatile private var ring: FloatArray? = null
    /** The place of the next sample, and of the first one kept since the last seek or since reading began. */
    @Volatile private var written = 0L
    @Volatile private var first = 0L
    @Volatile private var lastRead = 0L

    /** Audio thread: one sample. */
    fun push(sample: Float) {
        val to = ring
        if (to != null) to[(written and MASK).toInt()] = sample
        written++
    }

    /** Audio thread, once a buffer: lets go of the memory once nobody has read for a while. */
    fun onBufferDone() {
        if (ring != null && System.nanoTime() - lastRead > KEEP_NANOS) ring = null
    }

    /** Audio thread: a seek or a new stream. */
    fun reset() {
        written = 0L
        first = 0L
    }

    /** Fills [into] with the samples around [centre]; false when they are not (or no longer) there. */
    fun read(centre: Long, into: FloatArray): Boolean {
        lastRead = System.nanoTime()
        val from = ring ?: run {
            first = written
            ring = FloatArray(SIZE)
            return false
        }
        val end = min(centre + into.size / 2, written)
        val start = end - into.size
        if (start < first || written - start > SIZE - MARGIN) return false
        for (i in into.indices) into[i] = from[((start + i) and MASK).toInt()]
        return true
    }

    private companion object {
        /** About three seconds at 44.1 kHz; the decoder is at most a second and a half ahead. */
        const val SIZE = 1 shl 17
        const val MASK = (SIZE - 1).toLong()
        const val MARGIN = 8_192
        const val KEEP_NANOS = 5_000_000_000L
    }
}

/**
 * The sound heard now in [BANDS] bands from low to high, 0 to 1, as cava gives them: what the Relief map was tuned
 * to in ii (its `MusicSpectrum.qml`, which runs cava), worked out here from the app's own samples. Call [step] about
 * sixty times a second.
 *
 * [levels] are the bands as they are; in [bands] each is partly measured against its own recent peak, so quiet ones
 * move too and one loud region does not flatten the rest.
 */
class LiveSpectrum(private val sampleRate: Int = 44_100) {
    var levels = FloatArray(BANDS)
        private set
    var bands = FloatArray(BANDS)
        private set

    /** False after about a second and a half of silence, or while there is nothing to hear. */
    val heard: Boolean get() = quietFrames < QUIET_FRAMES

    private val pcm = FloatArray(LONG)
    private val long = Transform(LONG)
    private val short = Transform(SHORT)
    private val peaks = FloatArray(BANDS)
    private val held = FloatArray(BANDS)
    private val fall = FloatArray(BANDS)
    private val memory = FloatArray(BANDS)
    private val last = FloatArray(BANDS)
    private var gain = 0f
    private var quietFrames = QUIET_FRAMES

    private class Band(val isLong: Boolean, val from: Int, val to: Int, val weight: Float)

    private val cuts: List<Band> = run {
        fun cut(n: Int) = LOWEST_HZ * (HIGHEST_HZ / LOWEST_HZ).pow(n / BANDS.toFloat())
        var next = 0
        var wasLong = true
        List(BANDS) { n ->
            val isLong = cut(n + 1) < SPLIT_HZ
            if (isLong != wasLong) next = 0
            wasLong = isLong
            val hz = sampleRate.toFloat() / if (isLong) LONG else SHORT
            // Each band has a bin of its own, however narrow it is.
            val from = max((cut(n) / hz).roundToInt(), next)
            val to = max(from, (cut(n + 1) / hz).roundToInt() - 1)
            next = to + 1
            Band(isLong, from, to, cut(n + 1).pow(TILT) / (to - from + 1))
        }
    }

    /** One frame; [read] fills an array with the samples around the moment heard, or says there are none. */
    fun step(read: (FloatArray) -> Boolean) {
        if (!read(pcm)) pcm.fill(0f)
        var loudest = 0f
        for (v in pcm) loudest = max(loudest, kotlin.math.abs(v))
        val silent = loudest < SILENCE
        quietFrames = if (silent) min(quietFrames + 1, QUIET_FRAMES) else 0
        if (!silent) {
            long.run(pcm, 0)
            short.run(pcm, (LONG - SHORT) / 2)
        }
        val next = FloatArray(BANDS)
        var top = 0f
        for (n in 0 until BANDS) {
            val band = cuts[n]
            var sum = 0f
            if (!silent) {
                val of = if (band.isLong) long else short
                for (bin in band.from..band.to) sum += of.magnitude(bin)
            }
            next[n] = sum * band.weight
            top = max(top, next[n])
        }
        if (gain == 0f && top > 0f) gain = 0.5f / top
        var over = false
        for (n in 0 until BANDS) {
            var v = next[n] * gain
            // Up at once, down like something falling.
            if (v < last[n]) {
                v = (held[n] * (1f - fall[n] * fall[n] * GRAVITY)).coerceAtLeast(0f)
                fall[n] += FALL
            } else {
                held[n] = v
                fall[n] = 0f
            }
            last[n] = v
            v += memory[n] * SMOOTHING
            memory[n] = v
            if (v > 1f) { over = true; v = 1f }
            next[n] = v
        }
        // The loudest band is kept just under the top, whatever the song was mastered at.
        if (over) gain *= 0.98f else if (!silent) gain *= 1.002f
        levels = next
        bands = FloatArray(BANDS) { n ->
            peaks[n] = max(next[n], peaks[n] * 0.997f)
            min(1f, next[n] / max(0.05f, peaks[n].pow(0.75f)))
        }
    }

    private class Transform(private val size: Int) {
        private val window = FloatArray(size) { 0.5f - 0.5f * cos(2.0 * Math.PI * it / size).toFloat() }
        private val re = FloatArray(size)
        private val im = FloatArray(size)

        fun run(samples: FloatArray, at: Int) {
            for (i in 0 until size) {
                re[i] = samples[at + i] * window[i]
                im[i] = 0f
            }
            BeatAnalyzer.fft(re, im)
        }

        fun magnitude(bin: Int): Float = if (bin >= size / 2) 0f else sqrt(re[bin] * re[bin] + im[bin] * im[bin]) * 4f / size
    }

    companion object {
        const val BANDS = 32
        private const val LOWEST_HZ = 45f
        private const val HIGHEST_HZ = 12_000f
        /** Under it a long window tells the lows apart; over it a short one keeps the hits sharp. */
        private const val SPLIT_HZ = 320f
        private const val LONG = 4_096
        private const val SHORT = 1_024
        /** How much the highs are lifted, as music has less and less of them. */
        private const val TILT = 0.85f
        private const val SMOOTHING = 0.45f
        private const val GRAVITY = 1.54f / 0.45f
        private const val FALL = 0.028f
        private const val SILENCE = 1e-4f
        private const val QUIET_FRAMES = 90
    }
}
