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

class WaveRankingTest {
    private fun song(id: Long) = Track(id, "song$id", null, 1000L, null)

    @Test fun cancelWaiter() = runBlocking {
        val flights = DecodeFlights<Int>()
        val gate = CompletableDeferred<Int>()
        val owner = async(start = CoroutineStart.UNDISPATCHED) { flights.run(1) { gate.await() } }
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { flights.run(1) { error("duplicate") } }
        waiter.cancelAndJoin()
        val other = async(start = CoroutineStart.UNDISPATCHED) { flights.run(1) { error("lost owner") } }
        gate.complete(4)
        assertEquals(4, owner.await())
        assertEquals(4, other.await())
    }

    @Test fun cancelOwner() = runBlocking {
        val flights = DecodeFlights<Int>()
        val owner = launch(start = CoroutineStart.UNDISPATCHED) { flights.run(1) { awaitCancellation() } }
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { flights.run(1) { 7 } }
        owner.cancelAndJoin()
        assertEquals(7, withTimeout(2000) { waiter.await() })
    }

    @Test fun order() {
        val ids = listOf(4, 3, 3, 1)
        var calls = 0
        assertEquals(ids, MixQueuePlanner.greedyMixOrder(ids) { calls++; null })
        assertEquals(ids.size, calls)
        assertEquals(2, MyWave.recentPair(listOf(song(1), song(2))).distinct().size)
    }
}
