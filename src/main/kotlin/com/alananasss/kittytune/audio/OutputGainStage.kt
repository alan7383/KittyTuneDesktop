package com.alananasss.kittytune.audio

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Software output gain stage applied to 16-bit PCM right before writing to a [javax.sound.sampled.SourceDataLine].
 *
 * Why playback volume and per-track trim are applied here instead of via `FloatControl.Type.MASTER_GAIN`:
 * OpenJDK's `libjsound` (`DirectAudioDevice.c`, `Java_com_sun_media_sound_DirectAudioDevice_nWrite`)
 * already implements `MASTER_GAIN` in software, and has a native bug whenever `GetByteArrayElements`
 * pins the array without copying (`isCopy == JNI_FALSE` — the default in GraalVM Native Image):
 *   1. For any `vol != 1.0f`, `nWrite` allocates an uninitialized `malloc(len)` conversion buffer and
 *      redirects the output pointer to it.
 *   2. It then only runs `ApplyVolumeAndConvert` when `fabs(vol - 1.0f) >= 0.01`. For any gain in
 *      `(0.99, 1.01) \ {1.0}`, it falls into `Convert(..., conversionSize = 0)`, which is a no-op.
 *   3. `DAUDIO_Write` then streams either raw uninitialized heap memory (a loud periodic buzz at
 *      `sampleRate / frameSamples`, or a DC rail + silence) or the stale previous frame straight to
 *      the speakers until `|vol - 1.0f| >= 0.01`.
 *
 * An equal-power crossfade spends ~9% of its ramp (~300 ms on an 8 s crossfade) inside `(0.99, 1.00)`
 * at both the start of fade-out and the end of fade-in. Leaving `MASTER_GAIN` untouched keeps
 * `leftGain == rightGain == 1.0f` on the native line so `nWrite` stays on its zero-copy fast path on
 * Windows, Linux, and macOS, while scaling here provides click-free per-frame gain ramping and
 * soft-knee headroom for positive per-track trims.
 */
internal class OutputGainStage(
    sampleRate: Int,
    private val channels: Int,
) {
    private val rampFrames = (sampleRate * RAMP_SECONDS).toInt().coerceAtLeast(1)

    // Accessed only on the audio decode thread; [snapNext] crosses from control threads on open/stop/seek.
    private var appliedGain = Float.NaN

    @Volatile
    private var snapNext = true

    /**
     * Makes the next rendered chunk start directly at its target gain instead of ramping from a
     * previous track or line. Prevents an audible transient when a prebuffered crossfade deck begins
     * muted (`0f`) or a new track opens at a non-unity volume.
     */
    fun reset() {
        snapNext = true
    }

    /**
     * Scales [frames] interleaved stereo/multi-channel frames from [samples] starting at
     * [sampleOffset] into little-endian 16-bit PCM bytes in [outBytes] (starting at index 0).
     * Returns the number of bytes written.
     */
    fun renderChunk(
        samples: ShortArray,
        sampleOffset: Int,
        frames: Int,
        targetGain: Float,
        outBytes: ByteArray,
    ): Int {
        if (frames <= 0) return 0
        val totalSamples = frames * channels
        val totalBytes = totalSamples * 2
        val target = targetGain.coerceIn(0f, MAX_GAIN)

        if (snapNext || appliedGain.isNaN()) {
            appliedGain = target
            snapNext = false
        }

        val startGain = appliedGain
        val diff = target - startGain

        if (startGain == 0f && target == 0f) {
            outBytes.fill(0, 0, totalBytes)
            return totalBytes
        }

        if (startGain == 1f && target == 1f) {
            var bi = 0
            val end = sampleOffset + totalSamples
            for (i in sampleOffset until end) {
                val s = samples[i].toInt()
                outBytes[bi++] = (s and 0xFF).toByte()
                outBytes[bi++] = ((s shr 8) and 0xFF).toByte()
            }
            return totalBytes
        }

        if (abs(diff) < STEADY_EPSILON) {
            appliedGain = target
            var bi = 0
            val end = sampleOffset + totalSamples
            if (target <= 1f) {
                for (i in sampleOffset until end) {
                    val s = scaleAttenuated(samples[i].toFloat(), target)
                    outBytes[bi++] = (s and 0xFF).toByte()
                    outBytes[bi++] = ((s shr 8) and 0xFF).toByte()
                }
            } else {
                for (i in sampleOffset until end) {
                    val s = scaleBoosted(samples[i].toFloat(), target)
                    outBytes[bi++] = (s and 0xFF).toByte()
                    outBytes[bi++] = ((s shr 8) and 0xFF).toByte()
                }
            }
            return totalBytes
        }

        val maxScale = maxOf(1f, startGain, target)
        val maxStep = maxScale * (frames.toFloat() / rampFrames)
        val actualDelta = diff.coerceIn(-maxStep, maxStep)
        val endGain = if (abs(diff) <= maxStep) target else startGain + actualDelta
        val stepPerFrame = (endGain - startGain) / frames

        var bi = 0
        var si = sampleOffset
        for (f in 0 until frames) {
            val g = startGain + stepPerFrame * (f + 1)
            if (g <= 1f) {
                for (c in 0 until channels) {
                    val s = scaleAttenuated(samples[si++].toFloat(), g)
                    outBytes[bi++] = (s and 0xFF).toByte()
                    outBytes[bi++] = ((s shr 8) and 0xFF).toByte()
                }
            } else {
                for (c in 0 until channels) {
                    val s = scaleBoosted(samples[si++].toFloat(), g)
                    outBytes[bi++] = (s and 0xFF).toByte()
                    outBytes[bi++] = ((s shr 8) and 0xFF).toByte()
                }
            }
        }
        appliedGain = if (abs(target - endGain) < SNAP_EPSILON) target else endGain
        return totalBytes
    }

    /**
     * Scales little-endian 16-bit PCM bytes from [pcmBytes] at `[offset, offset + byteLength)` into
     * [outBytes] starting at index 0. Returns the number of frame-aligned bytes written.
     */
    fun renderPcmBytes(
        pcmBytes: ByteArray,
        offset: Int,
        byteLength: Int,
        targetGain: Float,
        outBytes: ByteArray,
    ): Int {
        val frameBytes = channels * 2
        val frames = byteLength / frameBytes
        if (frames <= 0) return 0
        val totalBytes = frames * frameBytes
        val target = targetGain.coerceIn(0f, MAX_GAIN)

        if (snapNext || appliedGain.isNaN()) {
            appliedGain = target
            snapNext = false
        }

        val startGain = appliedGain
        val diff = target - startGain

        if (startGain == 0f && target == 0f) {
            outBytes.fill(0, 0, totalBytes)
            return totalBytes
        }

        if (startGain == 1f && target == 1f) {
            pcmBytes.copyInto(outBytes, destinationOffset = 0, startIndex = offset, endIndex = offset + totalBytes)
            return totalBytes
        }

        if (abs(diff) < STEADY_EPSILON) {
            appliedGain = target
            var ri = offset
            var wi = 0
            val end = offset + totalBytes
            if (target <= 1f) {
                while (ri < end) {
                    val lo = pcmBytes[ri++].toInt() and 0xFF
                    val hi = pcmBytes[ri++].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toFloat()
                    val s = scaleAttenuated(sample, target)
                    outBytes[wi++] = (s and 0xFF).toByte()
                    outBytes[wi++] = ((s shr 8) and 0xFF).toByte()
                }
            } else {
                while (ri < end) {
                    val lo = pcmBytes[ri++].toInt() and 0xFF
                    val hi = pcmBytes[ri++].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toFloat()
                    val s = scaleBoosted(sample, target)
                    outBytes[wi++] = (s and 0xFF).toByte()
                    outBytes[wi++] = ((s shr 8) and 0xFF).toByte()
                }
            }
            return totalBytes
        }

        val maxScale = maxOf(1f, startGain, target)
        val maxStep = maxScale * (frames.toFloat() / rampFrames)
        val actualDelta = diff.coerceIn(-maxStep, maxStep)
        val endGain = if (abs(diff) <= maxStep) target else startGain + actualDelta
        val stepPerFrame = (endGain - startGain) / frames

        var ri = offset
        var wi = 0
        for (f in 0 until frames) {
            val g = startGain + stepPerFrame * (f + 1)
            if (g <= 1f) {
                for (c in 0 until channels) {
                    val lo = pcmBytes[ri++].toInt() and 0xFF
                    val hi = pcmBytes[ri++].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toFloat()
                    val s = scaleAttenuated(sample, g)
                    outBytes[wi++] = (s and 0xFF).toByte()
                    outBytes[wi++] = ((s shr 8) and 0xFF).toByte()
                }
            } else {
                for (c in 0 until channels) {
                    val lo = pcmBytes[ri++].toInt() and 0xFF
                    val hi = pcmBytes[ri++].toInt()
                    val sample = ((hi shl 8) or lo).toShort().toFloat()
                    val s = scaleBoosted(sample, g)
                    outBytes[wi++] = (s and 0xFF).toByte()
                    outBytes[wi++] = ((s shr 8) and 0xFF).toByte()
                }
            }
        }
        appliedGain = if (abs(target - endGain) < SNAP_EPSILON) target else endGain
        return totalBytes
    }

    private fun scaleAttenuated(sample: Float, gain: Float): Int =
        (sample * gain).roundToInt().coerceIn(-32768, 32767)

    private fun scaleBoosted(sample: Float, gain: Float): Int {
        // Exact continuity with [scaleAttenuated] up to PeakLimiter.SOFT_KNEE (-0.9 dBFS), then a
        // smooth tanh bend toward full scale so positive track trims never flat-top into crackle.
        val normalized = (sample / 32768f) * gain
        return (PeakLimiter.softKnee(normalized) * 32768f).roundToInt().coerceIn(-32768, 32767)
    }

    companion object {
        /** Upper linear gain ceiling (+6.02 dB), matching [TRACK_GAIN_MAX_DB] (+6 dB). */
        const val MAX_GAIN = 2.0f

        /** Below this linear volume the track is muted regardless of any positive [trackGainDb]. */
        const val MUTE_THRESHOLD = 0.0001f

        /** Sub-chunk size (~11.6 ms at 44.1 kHz) so large decoder blocks track crossfades smoothly. */
        const val CHUNK_FRAMES = 512

        private const val RAMP_SECONDS = 0.010f
        private const val STEADY_EPSILON = 1e-6f
        private const val SNAP_EPSILON = 1e-5f

        /** Combines linear playback [volume] (0..1) and per-track trim [trackGainDb] into a linear factor. */
        fun linearGainFor(volume: Float, trackGainDb: Float): Float {
            if (volume <= MUTE_THRESHOLD) return 0f
            val trim = if (trackGainDb == 0f) 1f else 10.0.pow(trackGainDb.toDouble() / 20.0).toFloat()
            return (volume * trim).coerceIn(0f, MAX_GAIN)
        }
    }
}
