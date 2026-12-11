import com.alananasss.kittytune.core.QuietDetector
import kotlin.test.Test
import kotlin.test.assertEquals

class QuietDetectorTest {
    @Test
    fun `waits for a run of calm readings and is not fooled by a collection`() {
        val detector = QuietDetector(limit = 10, samples = 3)
        //                 start, loading, calm, burst, calm, calm, collection, calm
        val readings = listOf(0L, 50, 55, 90, 95, 99, 20, 25, 30)
        assertEquals(listOf(false, false, false, false, false, false, false, true, true), readings.map(detector::sample))
    }
}
