import com.alananasss.kittytune.audio.ai.stems.STEM_CACHE_LIMIT_BYTES
import com.alananasss.kittytune.audio.ai.stems.canAllocateStemCache
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StemCacheBudgetTest {
    @Test fun permitsAnExactFitButDoesNotEvictWhenFull() {
        assertTrue(canAllocateStemCache(STEM_CACHE_LIMIT_BYTES - 1024, 1024, 4096))
        assertFalse(canAllocateStemCache(STEM_CACHE_LIMIT_BYTES - 1023, 1024, 4096))
        assertFalse(canAllocateStemCache(STEM_CACHE_LIMIT_BYTES + 1, 1, Long.MAX_VALUE))
    }

    @Test fun requiresSpaceAndRejectsAnOverflowingRequest() {
        assertFalse(canAllocateStemCache(0, 1024, 1023))
        assertFalse(canAllocateStemCache(STEM_CACHE_LIMIT_BYTES - 1, Long.MAX_VALUE, Long.MAX_VALUE))
    }
}
