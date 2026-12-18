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

class QueueLikesTest {
    private fun song(id: Long) = Track(id, "song$id", null, 1000L, null)

    @Test fun order() {
        val ids = listOf(4, 3, 3, 1)
        val songs = ids.map { song(it.toLong()).copy(likedAt = it.toLong()) }.reversed()
        val added = song(5).copy(likedAt = 3)
        assertEquals(listOf(4L, 5L, 3L, 3L, 1L), insertByLikeTime(songs, added).map { it.id })
    }
}
