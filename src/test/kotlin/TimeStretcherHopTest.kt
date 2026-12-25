import com.alananasss.kittytune.audio.TimeStretcher
import org.junit.Assert.*
import org.junit.Test

class TimeStretcherHopTest {
    private val frames = 44_100 * 4
    private val input = ShortArray(frames * 2) { ((it * 113) % 32000 - 16000).toShort() }

    private fun render(speed: Float, pitch: Float, vararg chunkSizes: Int): ShortArray {
        val stretcher = TimeStretcher(44_100, 2).apply { setParameters(speed, pitch) }
        var pos = 0
        var i = 0
        while (pos < frames) {
            val end = (pos + chunkSizes[i++ % chunkSizes.size]).coerceAtMost(frames)
            val chunk = input.copyOfRange(pos * 2, end * 2)
            stretcher.queue(chunk, chunk.size)
            pos = end
        }
        return ShortArray(stretcher.available()).also { stretcher.drain(it, it.size) }
    }

    @Test fun highRatioIsIndependentOfDecoderPacketBoundaries() {
        val whole = render(2f, .5f, frames)
        assertTrue(whole.size > 0)
        for (block in listOf(128, 256, 960, 1024, 1152, 4096)) {
            assertArrayEquals("block=$block", whole, render(2f, .5f, block))
        }
        assertArrayEquals(whole, render(2f, .5f, 160, 1024, 3072, 1152))
    }

    @Test fun fractionalHopsRemainIndependentOfPacketBoundaries() {
        assertArrayEquals(render(1.95f, .55f, frames), render(1.95f, .55f, 128, 960, 2048))
    }

    @Test fun flushForgetsAnyRemainingHopAtSeekOrTrackChange() {
        val s = TimeStretcher(44_100, 2)
        s.setParameters(2f, .5f)
        s.queue(ShortArray(2048 * 2), 2048 * 2)
        s.flush()
        s.setParameters(1f, 1f)
        val marker = shortArrayOf(1234, -1234, 567, -567)
        s.queue(marker, marker.size)
        val actual = ShortArray(s.available())
        s.drain(actual, actual.size)
        assertArrayEquals(marker, actual)
    }
}
