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

class PeerPitchTest {
    private fun song(id: Long) = Track(id, "song$id", null, 1000L, null)

    @Test fun pitch() {
        val publisher = ConnectStatePublisher()
        val state = PlaybackSnapshot("device", 1L, listOf(song(1)), 0, 0L, false, false, "OFF")
        assertNotNull(publisher.plan(state))
        assertNull(publisher.plan(state))
        val enabled = state.copy(pitchEnabled = true)
        assertNotNull(publisher.plan(enabled))
        assertNotNull(publisher.plan(enabled.copy(fixedPitch = 1.25f)))
    }
}
