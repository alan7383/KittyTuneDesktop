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

    private const val KEY_TRANSITIONS = "automix_stem_transitions"

    /**
     * Automix transitions made with the separated parts (tester's list, 76): both songs are separated ahead, and the
     * transition swaps parts instead of fading whole songs ([StemTransition]).
     */
    var transitionsEnabled by mutableStateOf(Prefs.getBoolean(KEY_TRANSITIONS, false))
        private set

    fun setTransitions(on: Boolean) {
        transitionsEnabled = on
        Prefs.putBoolean(KEY_TRANSITIONS, on)
    }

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
 * An automix transition made with the separated parts (tester's list, 76), the way a DJ swaps parts rather than
 * fading two whole records: the outgoing song's vocals leave first, its bass is swapped for the incoming one's at
 * the middle, its drums leave after; the incoming song comes in drums first, then its bass at the swap, then the
 * rest, its vocals last. Levels in [Stem] order (drums, bass, other, vocals), for [progress] 0 to 1.
 */
object StemTransition {

    private fun ramp(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

    /** Equal-power, so a part handed over keeps the loudness up through the middle. */
    private fun up(p: Float, from: Float, to: Float): Float = kotlin.math.sin(ramp(p, from, to) * (Math.PI.toFloat() / 2f))
    private fun down(p: Float, from: Float, to: Float): Float = kotlin.math.cos(ramp(p, from, to) * (Math.PI.toFloat() / 2f))

    /** The bass swap: a short exchange at the middle, never both basses at once. */
    private const val SWAP = 0.5f
    private const val SWAP_WIDTH = 0.04f

    fun outgoing(progress: Float): FloatArray = floatArrayOf(
        down(progress, 0.45f, 0.8f),               // drums
        down(progress, SWAP - SWAP_WIDTH, SWAP),   // bass
        down(progress, 0.3f, 1f),                  // other
        down(progress, 0f, 0.45f),                 // vocals
    )

    fun incoming(progress: Float): FloatArray = floatArrayOf(
        up(progress, 0f, 0.45f),                   // drums
        up(progress, SWAP, SWAP + SWAP_WIDTH),     // bass
        up(progress, 0.2f, 0.75f),                 // other
        up(progress, 0.55f, 1f),                   // vocals
    )
}

/**
 * Plays the song as the sum of its four separated parts, each at the level [StemMixer] holds, wherever that stretch
 * has been separated; elsewhere, and while the mixer changes nothing, the song passes through untouched. Levels
 * glide between blocks so a slider never clicks.
 */
class StemMixerAudioProcessor : BaseAudioProcessor() {

    @Volatile private var cacheKey: StemCacheKey? = null

    /** Levels an automix transition sets for this deck, on top of the listener's own ([StemTransition]). */
    @Volatile var transitionGains: FloatArray? = null
    @Volatile private var position = 0L
    private val current = FloatArray(4) { 1f }
    private var bufL = FloatArray(4096)
    private var bufR = FloatArray(4096)

    fun setTrack(id: Long?) = setStemKey(id?.let { StemCacheKey(it) })

    internal fun setStemKey(key: StemCacheKey?) {
        cacheKey = key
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
        val key = cacheKey
        val user = StemMixer.gainsSnapshot
        val transition = transitionGains
        // The listener's levels (when the mixer is on) times the transition's (while one runs).
        val goals = FloatArray(4) { i -> (if (StemMixer.enabled) user[i] else 1f) * (transition?.get(i) ?: 1f) }
        if (key == null || inputAudioFormat.channelCount != 2 || (goals.all { it == 1f } && current.all { it == 1f })) {
            passThrough(inputBuffer, remaining, frames)
            return
        }
        // Glide towards the levels asked for; a transition sets its own pace, so it is followed closely.
        val pace = if (transition != null) 0.8f else 0.35f
        for (i in 0 until 4) {
            val d = goals[i] - current[i]
            current[i] = if (kotlin.math.abs(d) < 0.01f) goals[i] else current[i] + d * pace
        }
        if (bufL.size < frames) {
            bufL = FloatArray(frames)
            bufR = FloatArray(frames)
        }
        val ok = StemSeparator.mix(key, position, frames, current, bufL, bufR)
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
