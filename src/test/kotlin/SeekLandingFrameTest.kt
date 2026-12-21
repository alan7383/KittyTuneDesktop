import com.alananasss.kittytune.audio.SeekLandingFrame
import com.alananasss.kittytune.audio.TimeStretcher
import org.junit.Assert.*
import org.junit.Test

class SeekLandingFrameTest {
    @Test fun flushOldTimelineAndEmitLandingBeforeFirstSubsequentGrab() {
        val slot = SeekLandingFrame<ShortArray>()
        val stretcher = TimeStretcher(44_100, 2)
        val old = shortArrayOf(1, 1)
        val marker = ShortArray(1024 * 2) { if (it % 2 == 0) 12000 else -12000 }
        val next = shortArrayOf(3, 3)
        stretcher.queue(old, old.size)
        stretcher.flush()
        assertTrue(slot.commit(marker) { true })
        var grabs = 0
        repeat(2) {
            val block = slot.next { grabs++; next }!!
            stretcher.queue(block, block.size)
        }
        val out = ShortArray(stretcher.available())
        stretcher.drain(out, out.size)
        assertArrayEquals(marker + next, out)
        assertEquals(1, grabs)
    }

    @Test fun pausedLandingRemainsUnreadAndNewSeekSupersedesIt() {
        val slot = SeekLandingFrame<Int>()
        assertTrue(slot.commit(10) { true })
        slot.clear() // second seek before resume
        assertTrue(slot.commit(20) { true })
        assertEquals(20, slot.next { error("must not grab before consuming landing") })
        assertEquals(30, slot.next { 30 })
    }

    @Test fun rejectedOrMissingLandingDoesNotLeakOldSamples() {
        val slot = SeekLandingFrame<Int>()
        assertTrue(slot.commit(1) { true })
        assertFalse(slot.commit(2) { false })
        assertEquals(3, slot.next { 3 })
        assertTrue(slot.commit(null) { true })
        assertNull(slot.next { null })
    }
}
