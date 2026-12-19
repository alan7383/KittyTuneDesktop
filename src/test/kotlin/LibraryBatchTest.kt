import com.alananasss.kittytune.audio.*
import com.alananasss.kittytune.data.sync.ConnectStatePublisher
import com.alananasss.kittytune.data.sync.PlaybackSnapshot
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

class LibraryBatchTest {
    private fun song(id: Long) = Track(id, "song$id", null, 1000L, null)

    @Test fun batches() = runBlocking {
        var active = 0
        var peak = 0
        val ids = (1L..201L).toList()
        val result = trackBatches(ids + ids) { csv ->
            val page = csv.split(",").map { it.toLong() }
            assertTrue(page.size <= 50)
            peak = max(peak, ++active)
            yield()
            active--
            if (page.first() == 51L) error("page unavailable")
            page.reversed().map(::song)
        }
        assertEquals(3, peak)
        assertEquals(ids.filterNot { it in 51L..100L }, result.keys.toList())
        try {
            trackBatches(ids) { throw CancellationException() }
            fail("cancelled batch returned")
        } catch (_: CancellationException) {}
    }

}
