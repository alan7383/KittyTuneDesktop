package com.alananasss.kittytune.audio

import com.alananasss.kittytune.media.CROSSFADE_SPAN_END
import com.alananasss.kittytune.media.CROSSFADE_SPAN_START
import com.alananasss.kittytune.media.equalPowerIn
import com.alananasss.kittytune.media.equalPowerOut
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Regression suite for software output gain scaling ([OutputGainStage]).
 *
 * Covers the crossfade corruption in KittyTune 2.0 (GraalVM Native Image), where calling
 * `SourceDataLine`'s `FloatControl.Type.MASTER_GAIN` caused OpenJDK's `DirectAudioDevice.nWrite`
 * to stream ~310 ms of uninitialized heap memory (loud 43 Hz buzz or DC burst + silence) or stale
 * frames whenever the linear gain passed through `(0.99, 1.01) \ {1.0}`.
 */
class OutputGainStageTest {

    private fun decodeShorts(bytes: ByteArray, length: Int = bytes.size): ShortArray {
        val out = ShortArray(length / 2)
        for (i in out.indices) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = bytes[i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    private fun encodeShorts(samples: ShortArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val s = samples[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    @Test
    fun unityGainIsBitExact() {
        val stage = OutputGainStage(44100, 2)
        val input = ShortArray(OutputGainStage.CHUNK_FRAMES * 2) { i ->
            ((i * 137) % 65536 - 32768).toShort()
        }
        val out = ByteArray(input.size * 2)
        val written = stage.renderChunk(input, 0, OutputGainStage.CHUNK_FRAMES, 1f, out)
        assertEquals(out.size, written)
        assertArrayEquals(input, decodeShorts(out))
    }

    @Test
    fun mutedStartProducesPureSilenceEvenWithPositiveTrackTrim() {
        val stage = OutputGainStage(44100, 2)
        val input = ShortArray(OutputGainStage.CHUNK_FRAMES * 2) { 20000 }
        val out = ByteArray(input.size * 2)

        val gain = OutputGainStage.linearGainFor(volume = 0f, trackGainDb = TRACK_GAIN_MAX_DB)
        assertEquals(0f, gain, 0f)

        stage.renderChunk(input, 0, OutputGainStage.CHUNK_FRAMES, gain, out)
        val rendered = decodeShorts(out)
        assertTrue("Prebuffered muted deck must output exact zeros on its very first frame", rendered.all { it == 0.toShort() })
    }

    @Test
    fun equalPowerCrossfadeThroughDangerZoneHasNoSpikesDropoutsOrStaleFrames() {
        // Simulate an 8-second crossfade at 100% volume (matching both bug-report videos):
        // outgoing stays at 1.0 until progress=0.3, then passes slowly through (0.99, 1.00) for ~300 ms;
        // incoming ramps from 0.0 -> 1.0 and passes slowly through (0.99, 1.00) for ~300 ms at progress~0.7.
        val sampleRate = 44100
        val outDeck = OutputGainStage(sampleRate, 2)
        val inDeck = OutputGainStage(sampleRate, 2)
        val chunkFrames = OutputGainStage.CHUNK_FRAMES
        val outBytes = ByteArray(chunkFrames * 4)
        val inBytes = ByteArray(chunkFrames * 4)

        val totalSteps = 533
        var phase = 0.0
        val freq = 440.0
        var prevOutAmp = 10000f
        var prevInAmp = 0f

        for (step in 0..totalSteps) {
            val progress = step.toFloat() / totalSteps
            val fadeOut = equalPowerOut(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, progress)
            val fadeIn = equalPowerIn(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, progress)

            // Constant-amplitude 440 Hz stereo sine wave (peak = 10000)
            val pcm = ShortArray(chunkFrames * 2)
            for (f in 0 until chunkFrames) {
                val v = (sin(2.0 * PI * freq * phase / sampleRate) * 10000.0).roundToInt().toShort()
                pcm[f * 2] = v
                pcm[f * 2 + 1] = v
                phase += 1.0
            }

            outDeck.renderChunk(pcm, 0, chunkFrames, fadeOut, outBytes)
            inDeck.renderChunk(pcm, 0, chunkFrames, fadeIn, inBytes)

            val renderedOut = decodeShorts(outBytes)
            val renderedIn = decodeShorts(inBytes)

            // Every sample must remain strictly bounded by the input peak (no heap-garbage spikes or DC rails).
            val outPeak = renderedOut.maxOf { abs(it.toInt()) }
            val inPeak = renderedIn.maxOf { abs(it.toInt()) }
            assertTrue("Outgoing peak spiked to $outPeak at progress=$progress (fadeOut=$fadeOut)", outPeak <= 10005)
            assertTrue("Incoming peak spiked to $inPeak at progress=$progress (fadeIn=$fadeIn)", inPeak <= 10005)

            // Inside the exact OpenJDK danger zone (0.99, 1.00), output must track input accurately (no silence dropout).
            if (fadeOut in 0.99f..0.99999f) {
                assertTrue("Outgoing dropped out in (0.99, 1.00) at progress=$progress: peak=$outPeak", outPeak in 9700..10005)
            }
            if (fadeIn in 0.99f..0.99999f) {
                assertTrue("Incoming dropped out in (0.99, 1.00) at progress=$progress: peak=$inPeak", inPeak in 9700..10005)
            }

            // Envelopes must move monotonically without sudden jumps.
            val outPeakF = outPeak.toFloat()
            val inPeakF = inPeak.toFloat()
            assertTrue("Outgoing jumped up unexpectedly ($prevOutAmp -> $outPeakF) at progress=$progress", outPeakF <= prevOutAmp + 150f)
            assertTrue("Incoming dropped unexpectedly ($prevInAmp -> $inPeakF) at progress=$progress", inPeakF + 150f >= prevInAmp)
            prevOutAmp = outPeakF
            prevInAmp = inPeakF
        }
    }

    @Test
    fun stereoChannelsShareIdenticalRampGainAndHaveNoStepClick() {
        val stage = OutputGainStage(44100, 2)
        val frames = OutputGainStage.CHUNK_FRAMES
        val dc = ShortArray(frames * 2) { 10000 }
        val buf = ByteArray(frames * 4)

        // Start steady at 1.0
        stage.renderChunk(dc, 0, frames, 1f, buf)
        assertEquals(10000, decodeShorts(buf).last().toInt())

        // Sudden mute to 0.0 must ramp smoothly over ~10 ms (~441 frames), not step in 1 sample
        stage.renderChunk(dc, 0, frames, 0f, buf)
        val ramped = decodeShorts(buf)
        var maxSampleDelta = 0
        for (f in 0 until frames) {
            val l = ramped[f * 2].toInt()
            val r = ramped[f * 2 + 1].toInt()
            assertEquals("Stereo L and R must share identical gain at frame $f", l, r)
            if (f > 0) {
                val d = abs(l - ramped[(f - 1) * 2].toInt())
                if (d > maxSampleDelta) maxSampleDelta = d
            }
        }
        assertTrue("Sudden mute step per frame ($maxSampleDelta) should be smoothly ramped", maxSampleDelta <= 30)
        assertEquals("Ramp must finish at exact silence after >10 ms", 0, ramped.last().toInt())
    }

    @Test
    fun trackGainTrimBoostsCleanlyWithSoftKneeHeadroomAndNeverWraps() {
        val stage = OutputGainStage(44100, 2)
        val plus6 = OutputGainStage.linearGainFor(volume = 1f, trackGainDb = TRACK_GAIN_MAX_DB)
        val minus12 = OutputGainStage.linearGainFor(volume = 1f, trackGainDb = TRACK_GAIN_MIN_DB)
        assertEquals(1.99526f, plus6, 0.001f)
        assertEquals(0.25119f, minus12, 0.001f)

        // Quiet signal (+6 dB) stays exact linear 2x.
        val quiet = ShortArray(8) { 4000 }
        val quietOut = ByteArray(16)
        stage.renderChunk(quiet, 0, 4, plus6, quietOut)
        assertEquals((4000 * plus6).roundToInt(), decodeShorts(quietOut)[0].toInt())

        // Hot signal (+6 dB) soft-clips cleanly without overflowing or flipping sign.
        stage.reset()
        val hot = ShortArray(8) { i -> if (i % 2 == 0) 30000 else -30000 }
        val hotOut = ByteArray(16)
        stage.renderChunk(hot, 0, 4, plus6, hotOut)
        val renderedHot = decodeShorts(hotOut)
        assertTrue("Positive hot peak must stay positive and below hard wrap", renderedHot[0] in 31000..32767)
        assertTrue("Negative hot peak must stay negative and above hard wrap", renderedHot[1] in -32768..-31000)
    }

    @Test
    fun renderPcmBytesMatchesRenderChunk() {
        val shortStage = OutputGainStage(44100, 2)
        val byteStage = OutputGainStage(44100, 2)
        val pcmShorts = ShortArray(OutputGainStage.CHUNK_FRAMES * 2) { i ->
            (sin(i * 0.13) * 18000.0).roundToInt().toShort()
        }
        val pcmBytes = encodeShorts(pcmShorts)
        val outFromShorts = ByteArray(pcmBytes.size)
        val outFromBytes = ByteArray(pcmBytes.size)

        for (gain in floatArrayOf(1f, 0.995f, 0.72f, 1.005f, 1.5f, 0f)) {
            shortStage.renderChunk(pcmShorts, 0, OutputGainStage.CHUNK_FRAMES, gain, outFromShorts)
            byteStage.renderPcmBytes(pcmBytes, 0, pcmBytes.size, gain, outFromBytes)
            assertArrayEquals("Mismatch between renderChunk and renderPcmBytes at gain=$gain", outFromShorts, outFromBytes)
        }
    }

    @Test
    fun productionAudioCodeNeverMutatesSourceDataLineMasterGain() {
        val mainSrc = File("src/main")
        assertTrue(mainSrc.isDirectory)
        val blockComments = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
        val offenders = mainSrc.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .filter { file ->
                val withoutBlocks = blockComments.replace(file.readText(), "")
                withoutBlocks.lineSequence().any { line ->
                    line.substringBefore("//").contains("FloatControl.Type.MASTER_GAIN")
                }
            }
            .map { it.path }
            .toList()
        assertFalse(
            "Production code must not touch MASTER_GAIN (triggers OpenJDK DirectAudioDevice.nWrite heap-leak bug on GraalVM Native Image): $offenders",
            offenders.isNotEmpty(),
        )
    }
}
