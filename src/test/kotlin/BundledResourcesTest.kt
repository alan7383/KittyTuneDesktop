import com.alananasss.kittytune.core.BundledResources
import com.alananasss.kittytune.data.ambient.BundledAmbientPcm
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BundledResourcesTest {
    private inline fun <T> withResourcesDir(dir: File?, block: () -> T): T {
        val key = "compose.application.resources.dir"
        val previous = System.getProperty(key)
        if (dir == null) System.clearProperty(key) else System.setProperty(key, dir.absolutePath)
        return try {
            block()
        } finally {
            if (previous == null) System.clearProperty(key) else System.setProperty(key, previous)
        }
    }

    @Test
    fun externalFileOverridesClasspathAndRejectsTraversal() {
        val tempRoot = Files.createTempDirectory("kittytune-bundled-res-").toFile()
        try {
            val externalText = File(tempRoot, "i18n/strings-test.xml").apply {
                parentFile.mkdirs()
                writeText("<resources><string name=\"hello\">external</string></resources>", Charsets.UTF_8)
            }
            withResourcesDir(tempRoot) {
                assertEquals(externalText, BundledResources.resolveFile("/i18n/strings-test.xml"))
                assertTrue(BundledResources.exists("i18n/strings-test.xml"))
                assertEquals(
                    "<resources><string name=\"hello\">external</string></resources>",
                    BundledResources.readText("i18n/strings-test.xml"),
                )
                assertNull(BundledResources.resolveFile("../outside.txt"))
                assertFalse(BundledResources.exists("../outside.txt"))
                assertNull(BundledResources.openStream(""))
                // Embedded classpath resource still resolves via fallback when absent on disk.
                assertNull(BundledResources.resolveFile("drawable/ic_soundcloud.xml"))
                assertTrue(BundledResources.exists("drawable/ic_soundcloud.xml"))
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun externalAmbientMp3MatchesClasspathDecoding() {
        val tempRoot = Files.createTempDirectory("kittytune-bundled-ambient-").toFile()
        try {
            val externalMp3 = File(tempRoot, "raw/rain.mp3").apply { parentFile.mkdirs() }
            BundledResources::class.java.getResourceAsStream("/raw/rain.mp3")!!.use { input ->
                externalMp3.outputStream().use(input::copyTo)
            }

            val classpathBuf = ByteArray(16 * 1024)
            val classpathCount = withResourcesDir(null) {
                BundledAmbientPcm("rain.mp3").use { it.read(classpathBuf) }
            }
            assertTrue(classpathCount > 0)

            val externalBuf = ByteArray(16 * 1024)
            val externalCount = withResourcesDir(tempRoot) {
                assertNotNull(BundledResources.resolveFile("raw/rain.mp3"))
                BundledAmbientPcm("rain.mp3").use { it.read(externalBuf) }
            }
            assertEquals(classpathCount, externalCount)
            assertContentEquals(
                classpathBuf.copyOf(classpathCount),
                externalBuf.copyOf(externalCount),
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
