import com.alananasss.kittytune.core.BundledLibrary
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class BundledLibraryTest {
    @get:Rule val folder = TemporaryFolder()

    private fun identity(file: File) = Files.getAttribute(file.toPath(), "lastModifiedTime") to Files.readAttributes(file.toPath(), "*")["fileKey"]

    @Test fun `a second app leaves the file the first one loaded alone`() {
        val first = BundledLibrary.unpack("lib.so", byteArrayOf(1, 2, 3), folder.root)
        val before = identity(first)
        Thread.sleep(20)
        assertEquals(first, BundledLibrary.unpack("lib.so", byteArrayOf(1, 2, 3), folder.root))
        assertEquals(before, identity(first))
    }

    @Test fun `another build does not touch the library of this one`() {
        val first = BundledLibrary.unpack("lib.so", byteArrayOf(1, 2, 3), folder.root)
        val other = BundledLibrary.unpack("lib.so", byteArrayOf(4, 5, 6), folder.root)
        assertNotEquals(first, other)
        assertArrayEquals(byteArrayOf(1, 2, 3), first.readBytes())
        assertArrayEquals(byteArrayOf(4, 5, 6), other.readBytes())
    }

    @Test fun `a damaged file is replaced and nothing else stays behind`() {
        val file = BundledLibrary.unpack("lib.so", byteArrayOf(1, 2, 3), folder.root)
        file.writeBytes(byteArrayOf(9))
        BundledLibrary.unpack("lib.so", byteArrayOf(1, 2, 3), folder.root)
        assertArrayEquals(byteArrayOf(1, 2, 3), file.readBytes())
        assertEquals(listOf("lib.so"), file.parentFile.list()!!.toList())
    }
}
