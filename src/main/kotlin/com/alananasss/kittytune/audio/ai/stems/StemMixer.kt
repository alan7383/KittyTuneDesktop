package com.alananasss.kittytune.audio.ai.stems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.audio.AudioFormat
import com.alananasss.kittytune.audio.BaseAudioProcessor
import com.alananasss.kittytune.core.Prefs
import java.nio.ByteBuffer

/**
 * The stem mixer the listener sees (tester's list, 95): on or off, and a level for each of the four parts, 0 to
 * 150 %. Read by [StemMixerAudioProcessor] on the audio thread through [gainsSnapshot].
 */
object StemMixer {

    private const val KEY_GAINS = "stem_mixer_levels"

    var enabled by mutableStateOf(false)

    /** One level per [Stem], in Stem order. */
    var gains by mutableStateOf(load())
        private set

    @Volatile
    var gainsSnapshot: FloatArray = gains.toFloatArray()
        private set

    /** Whether the mixer changes anything: on, and some part not at 100 %. */
    val isShaping: Boolean get() = enabled && gains.any { it != 1f }

    fun setGain(stem: Stem, value: Float) {
        val next = gains.toMutableList().also { it[stem.ordinal] = value.coerceIn(0f, 1.5f) }
        apply(next)
    }

    fun setAll(values: List<Float>) = apply(values.map { it.coerceIn(0f, 1.5f) })

    private fun apply(values: List<Float>) {
        gains = values
        gainsSnapshot = values.toFloatArray()
        Prefs.putString(KEY_GAINS, values.joinToString(","))
    }

    private fun load(): List<Float> =
        Prefs.getString(KEY_GAINS, null)?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 4 }
            ?: listOf(1f, 1f, 1f, 1f)

    /** Ready-made mixes, levels in [Stem] order: drums, bass, other, vocals. */
    enum class Preset(val values: List<Float>) {
        ALL(listOf(1f, 1f, 1f, 1f)),
        KARAOKE(listOf(1f, 1f, 1f, 0f)),
        ACAPELLA(listOf(0f, 0f, 0f, 1f)),
        NO_DRUMS(listOf(0f, 1f, 1f, 1f)),
        NO_BASS(listOf(1f, 0f, 1f, 1f)),
        RHYTHM(listOf(1f, 1f, 0f, 0f)),
    }
}

/**
 * Plays the song as the sum of its four separated parts, each at the level [StemMixer] holds, wherever that stretch
 * has been separated; elsewhere, and while the mixer changes nothing, the song passes through untouched. Levels
 * glide between blocks so a slider never clicks.
 */
class StemMixerAudioProcessor : BaseAudioProcessor() {

    @Volatile private var trackId: Long? = null
    @Volatile private var position = 0L
    private val current = FloatArray(4) { 1f }
    private var bufL = FloatArray(4096)
    private var bufR = FloatArray(4096)

    fun setTrack(id: Long?) {
        trackId = id
        position = 0L
    }

    fun seekToPositionMs(ms: Long) {
        position = ms * StemSeparator.SAMPLE_RATE / 1000L
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat = inputAudioFormat

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val frames = remaining / 4
        val id = trackId
        val target = StemMixer.gainsSnapshot
        val shaping = StemMixer.enabled && target.any { it != 1f } || current.any { it != 1f }
        if (id == null || inputAudioFormat.channelCount != 2 || !shaping || !StemMixer.enabled && current.all { it == 1f }) {
            passThrough(inputBuffer, remaining, frames)
            return
        }
        // Glide towards the levels asked for (or back to 100 % when the mixer is switched off).
        for (i in 0 until 4) {
            val goal = if (StemMixer.enabled) target[i] else 1f
            val d = goal - current[i]
            current[i] = if (kotlin.math.abs(d) < 0.01f) goal else current[i] + d * 0.35f
        }
        if (bufL.size < frames) {
            bufL = FloatArray(frames)
            bufR = FloatArray(frames)
        }
        val ok = StemSeparator.mix(id, position, frames, current, bufL, bufR)
        if (!ok) {
            passThrough(inputBuffer, remaining, frames)
            return
        }
        val out = replaceOutputBuffer(remaining)
        var f = 0
        while (inputBuffer.remaining() >= 4 && f < frames) {
            inputBuffer.getShort(); inputBuffer.getShort()
            out.putShort((bufL[f] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            out.putShort((bufR[f] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            f++
        }
        out.flip()
        position += frames
    }

    private fun passThrough(input: ByteBuffer, remaining: Int, frames: Int) {
        val out = replaceOutputBuffer(remaining)
        out.put(input)
        out.flip()
        position += frames
    }
}
