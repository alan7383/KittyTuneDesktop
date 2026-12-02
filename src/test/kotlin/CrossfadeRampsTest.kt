package com.alananasss.kittytune

import androidx.compose.runtime.mutableStateOf
import com.alananasss.kittytune.data.PlaybackTrackKey
import com.alananasss.kittytune.media.CROSSFADE_SPAN_END
import com.alananasss.kittytune.media.CROSSFADE_SPAN_START
import com.alananasss.kittytune.media.CrossfadePlayback
import com.alananasss.kittytune.media.equalPowerIn
import com.alananasss.kittytune.media.equalPowerOut
import com.alananasss.kittytune.ui.player.slider.MixTransition
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The crossfade's two gain ramps, and the progress the engine publishes for the seek bar's mix glide.
 *
 * Kept from the cover glow's tests when the glow went (issue #66): the seek bar reads the same progress.
 */
class CrossfadeRampsTest {

    private val sample = List(101) { it / 100f }

    @Test
    fun playheadGlidesOnlyForTheMatchingLiveFade() {
        val outgoing = PlaybackTrackKey("soundcloud", "1")
        val incoming = PlaybackTrackKey("soundcloud", "2")
        val selected = PlaybackTrackKey("local", "2")
        val playback = mutableStateOf<CrossfadePlayback?>(null)
        val beatsLeft = mutableStateOf<Int?>(4)
        val mix = MixTransition(playback, beatsLeft, mutableStateOf(0.8f), mutableStateOf(1f))

        assertEquals(0.94f, mix.shownFraction(0.94f, outgoing))
        assertTrue(mix.glowIntensity() > 0f)
        beatsLeft.value = null
        playback.value = CrossfadePlayback(1L, incoming)
        assertEquals(0.94f, mix.shownFraction(0.02f, incoming))
        playback.value = CrossfadePlayback(1L, incoming, progress = 0.4f)
        mix.follow(playback.value!!, 0.1f)
        assertTrue(mix.shownFraction(0.03f, incoming) in 0.03f..0.93f)
        assertTrue(mix.glowIntensity() > 0f)

        assertEquals(0.05f, mix.shownFraction(0.05f, selected))
        assertEquals(0f, mix.glowIntensity())
        playback.value = null
        assertEquals(0.06f, mix.shownFraction(0.06f, selected))
        assertEquals(0f, mix.glowIntensity())
    }

    @Test
    fun cancelledCountdownAndFadeClearWithoutWaitingForAnimation() {
        val outgoing = PlaybackTrackKey("soundcloud", "1")
        val incoming = PlaybackTrackKey("soundcloud", "2")
        val playback = mutableStateOf<CrossfadePlayback?>(null)
        val beatsLeft = mutableStateOf<Int?>(1)
        val mix = MixTransition(playback, beatsLeft, mutableStateOf(1f), mutableStateOf(1f))

        mix.shownFraction(0.99f, outgoing)
        assertTrue(mix.glowIntensity() > 0f)
        beatsLeft.value = null
        assertEquals(0.02f, mix.shownFraction(0.02f, incoming))
        assertEquals(0f, mix.glowIntensity())

        playback.value = CrossfadePlayback(1L, outgoing, progress = 0.45f)
        mix.follow(playback.value!!, 0.1f)
        mix.shownFraction(0.8f, outgoing)
        assertTrue(mix.glowIntensity() > 0f)
        playback.value = null
        assertEquals(0.81f, mix.shownFraction(0.81f, outgoing))
        assertEquals(0f, mix.glowIntensity())
        playback.value = CrossfadePlayback(2L, incoming)
        mix.shownFraction(0.03f, incoming)
        assertEquals(0f, mix.glowIntensity())
    }

    /**
     * The mix has to hold its level through the whole fade: with an equal-power crossfade the sum of the
     * two gains squared is constant. Two ramps over different spans sagged by about 9 dB halfway through.
     */
    @Test
    fun testTheMixHoldsItsLevelThroughTheFade() {
        val power = sample.map { p ->
            val o = equalPowerOut(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, p)
            val i = equalPowerIn(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, p)
            o * o + i * i
        }
        val spread = power.max() - power.min()
        assertTrue(spread < 0.01f, "The summed level moved by $spread across the fade")

        val mismatched = sample.map { p ->
            val o = equalPowerOut(0f, 0.6f, p)
            val i = equalPowerIn(0.4f, 1f, p)
            o * o + i * i
        }
        assertTrue(1f - mismatched.min() > 0.5f, "Ramps over different spans must still sag")
    }

    @Test
    fun testTheTwoRampsShareOneSpan() {
        val player = source("media/PlayerCompat.kt")
        assertTrue(player.contains("internal const val CROSSFADE_SPAN_START"))
        assertTrue(player.contains("internal const val CROSSFADE_SPAN_END"))
        assertTrue(
            player.contains("equalPowerOut(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, progress)"),
            "The engine must use the shared span it publishes",
        )
        assertTrue(CROSSFADE_SPAN_START < 0.5f && CROSSFADE_SPAN_END > 0.5f)
        val out = equalPowerOut(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, 0.5f)
        val inn = equalPowerIn(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, 0.5f)
        assertEquals(out, inn, 0.02f, "The two tracks are equally loud at the halfway point")
    }

    private fun source(path: String): String {
        val file = File("src/main/kotlin/com/alananasss/kittytune/$path")
        assertTrue(file.exists(), "$path should exist")
        return file.readText()
    }
}
