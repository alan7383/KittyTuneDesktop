import com.alananasss.kittytune.audio.*
import com.alananasss.kittytune.data.sync.ConnectStatePublisher
import com.alananasss.kittytune.data.sync.PlaybackSnapshot
import com.alananasss.kittytune.ui.player.equalizerGainAt
import com.alananasss.kittytune.data.*
import com.alananasss.kittytune.data.mix.MixQueuePlanner
import com.alananasss.kittytune.data.wave.MyWave
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class StereoRackTest {
    private fun song(id: Long) = Track(id, "song$id", null, 1000L, null)

    /** The bass boost as it sounded up to 2.1: one filter run over interleaved stereo, hard clipped. */
    private fun classicBassBoost(input: ShortArray, intensity: Float, rate: Int): ShortArray {
        val a = 10.0.pow((4 + intensity * 12) / 40.0)
        val w = 2 * PI * 100 / rate
        val c = cos(w)
        val beta = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
        val a0 = (a + 1) + (a - 1) * c + beta
        val b0 = a * ((a + 1) - (a - 1) * c + beta) / a0
        val b1 = 2 * a * ((a - 1) - (a + 1) * c) / a0
        val b2 = a * ((a + 1) - (a - 1) * c - beta) / a0
        val a1 = -2 * ((a - 1) + (a + 1) * c) / a0
        val a2 = ((a + 1) + (a - 1) * c - beta) / a0
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        return ShortArray(input.size) { i ->
            val x = input[i].toDouble()
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            y.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
    }

    @Test fun `bass boost keeps its classic sound`() {
        fun level(pcm: ShortArray) = 20 * log10(sqrt(pcm.drop(pcm.size / 2).sumOf { it.toDouble() * it } / (pcm.size / 2)))
        for (rate in listOf(44100, 48000)) for (intensity in listOf(0.25f, 0.5f, 1f, 2f, 5f)) for (hz in listOf(40, 60, 100, 150, 200, 300, 1000)) {
            val input = ShortArray(rate) { i -> (6000 * sin(2 * PI * hz * (i / 2) / rate)).toInt().toShort() }
            val fx = FxAudioProcessor()
            fx.setEffects(false, true)
            fx.setBassBoostGain(intensity)
            fx.configure(AudioFormat(rate, 2))
            fx.flush()
            val bytes = ByteBuffer.allocate(input.size * 2).order(ByteOrder.nativeOrder())
            bytes.asShortBuffer().put(input)
            fx.queueInput(bytes)
            val pcm = fx.getOutput().order(ByteOrder.nativeOrder()).asShortBuffer()
            val out = ShortArray(pcm.remaining()).also { pcm.get(it) }
            assertEquals("$rate Hz, $intensity, $hz Hz", level(classicBassBoost(input, intensity, rate)), level(out), 0.3)
        }
    }

    @Test fun stereo() {
        val fx = FxAudioProcessor()
        val distortion = EarrapeAudioProcessor()
        val original = ShortArray(24000) { i ->
            if (i % 2 == 0) (3000 * sin(PI * 60 * i / 48000)).toInt().toShort() else 0
        }
        fun render(processor: AudioProcessor): ShortArray {
            val input = ByteBuffer.allocate(original.size * 2).order(ByteOrder.nativeOrder())
            input.asShortBuffer().put(original)
            processor.queueInput(input)
            val pcm = processor.getOutput().order(ByteOrder.nativeOrder()).asShortBuffer()
            return ShortArray(pcm.remaining()).also { pcm.get(it) }
        }
        for (processor in listOf(fx, distortion)) {
            processor.configure(AudioFormat(48000, 2))
            fx.setEffects(false, true)
            distortion.setEnabled(true)
            var last = 0
            for (level in listOf(0f, 0.05f, 0.1f, 5f)) {
                fx.setBassBoostGain(level)
                distortion.setIntensity(level)
                processor.flush()
                val out = render(processor)
                if (level == 0f) assertArrayEquals(original, out)
                assertTrue(out.indices.all { it % 2 == 0 || out[it].toInt() == 0 })
                val peak = out.maxOf { abs(it.toInt()) }
                if (level <= 0.1f) assertTrue(peak > last && peak < 32767)
                last = peak
                processor.flush()
                assertArrayEquals(out, render(processor))
                println("processor=${processor.javaClass.simpleName} level=$level peak=$peak")
            }
        }
    }
    @Test fun thumb() {
        assertEquals(12f, equalizerGainAt(10f, 140f, 20f), 0f)
        assertEquals(0f, equalizerGainAt(70.5f, 140f, 20f), 0f)
        assertEquals(-12f, equalizerGainAt(130f, 140f, 20f), 0f)
    }

    @Test fun earrapeIsMonotonicAcrossOldBreakpoint() {
        val fx = EarrapeAudioProcessor()
        fx.setEnabled(true)
        fx.configure(AudioFormat(48000, 2))
        var last = 0
        for (i in 0..500) {
            fx.setIntensity(i / 100f)
            fx.flush()
            val input = ByteBuffer.allocate(4).order(ByteOrder.nativeOrder())
            input.asShortBuffer().put(shortArrayOf(3000, 0))
            fx.queueInput(input)
            val sample = fx.getOutput().order(ByteOrder.nativeOrder()).asShortBuffer().get(0).toInt()
            assertTrue("intensity=${i / 100f} sample=$sample last=$last", sample in last..16057)
            if (i == 100) assertTrue("100% sample=$sample", sample in 8000..8192)
            if (i == 500) assertTrue("500% sample=$sample", sample in 15900..16057)
            last = sample
        }
    }
}
