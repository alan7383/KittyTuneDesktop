package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.audio.beat.LiveSpectrum
import com.alananasss.kittytune.audio.openPlaybackLine
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertTrue

/** The Relief map on a file played by the real engine, silently: each kick is felt when it is heard, not when decoded. */
class ReliefSoundTest {
    @Test
    fun each_kick_of_a_playing_file_is_felt_as_it_is_heard() {
        val format = AudioFormat(44_100f, 16, 2, true, false)
        assumeTrue("no audio output here", runCatching { openPlaybackLine(format, 32_768).close() }.isSuccess)
        val seconds = 8
        val pcm = ByteArray(44_100 * seconds * 4)
        for (i in 0 until 44_100 * seconds) {
            val t = i / 44_100.0
            val k = t % KICK_SECONDS
            val s = ((0.6 * sin(2 * PI * 58 * t) * exp(-k * 14) + 0.04 * sin(2 * PI * 440 * t)) * 32_767).toInt()
            for (c in 0..1) {
                pcm[i * 4 + c * 2] = s.toByte()
                pcm[i * 4 + c * 2 + 1] = (s shr 8).toByte()
            }
        }
        val file = File.createTempFile("relief", ".wav")
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(pcm), format, pcm.size / 4L), AudioFileFormat.Type.WAVE, file)
        val engine = AudioEngine(isolated = true)
        val motion = ReliefMotion()
        val spectrum = LiveSpectrum()
        val felt = mutableListOf<Double>()
        try {
            engine.setVolume(0f)
            engine.setMediaItem(file.toURI().toString())
            engine.prepare()
            engine.play()
            var before = 0f
            val end = System.nanoTime() + 6_500_000_000L
            while (System.nanoTime() < end) {
                val now = engine.audiblePositionMs().toDouble()
                for (ago in listOf(16.0, 0.0)) {
                    spectrum.step { engine.liveBeat.readHeard(now - ago, it) }
                    if (spectrum.heard) motion.hear(spectrum.levels, spectrum.bands)
                }
                motion.step(true, spectrum.bands.takeIf { spectrum.heard }, 0.031f)
                // The first second and a half is spent learning the song.
                if (motion.beat > before + 0.15f && now > 1_500 && (felt.isEmpty() || now - felt.last() > 200)) felt += now
                before = motion.beat
                Thread.sleep(31)
            }
        } finally {
            engine.release()
            file.delete()
        }
        assertTrue(felt.size in 6..11, "felt $felt")
        val late = felt.map { (it / 1000.0) % KICK_SECONDS }
        // A few drawings after the kick at the most, and never ahead of it.
        assertTrue(late.count { it < 0.15 } >= felt.size - 1, "kicks every $KICK_SECONDS s were felt at $felt")
    }

    private companion object {
        const val KICK_SECONDS = 0.5
    }
}
