import com.alananasss.kittytune.audio.ai.stems.StemCacheKey
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertNotNull

class StemCacheKeyTest {
    @Test fun samePathReplacementCannotPickAnOldStemDirectory() {
        val path = Files.createTempFile("stem-revision", ".wav")
        try {
            Files.write(path, byteArrayOf(1, 2, 3))
            val first = assertNotNull(StemCacheKey.forSource(-17, path.toString(), true))
            assertEquals(first, StemCacheKey.forSource(-17, path.toUri().toString(), true))
            Files.write(path, byteArrayOf(8, 9, 10))
            Files.setLastModifiedTime(path, FileTime.fromMillis(10_000))
            val second = assertNotNull(StemCacheKey.forSource(-17, path.toString(), true))
            assertEquals(first.trackId, second.trackId)
            assertNotEquals(first.directoryName, second.directoryName)
            assertTrue(first.directoryName.startsWith("-17-local-"))
        } finally {
            Files.deleteIfExists(path)
        }
    }

    @Test fun remoteKeysAreUnchangedAndMissingLocalFilesDoNotFallBackToLegacy() {
        val path = Files.createTempFile("missing-stem-revision", ".wav")
        Files.delete(path)
        assertNull(StemCacheKey.forSource(-17, path.toString(), true))
        assertEquals("17", StemCacheKey.forSource(17, "https://example.invalid/already-downloaded", false)?.directoryName)
    }
}
