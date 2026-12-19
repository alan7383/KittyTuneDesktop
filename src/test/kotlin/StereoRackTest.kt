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
