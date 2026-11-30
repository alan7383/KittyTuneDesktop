import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import com.alananasss.kittytune.ui.common.appPainterResource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The macOS native build composes on a thread with no context class loader, where Compose's
 * `painterResource(path)` throws a NullPointerException (the 2.0 launch crash on Intel Macs).
 */
class AppPainterResourceTest {

    @Test
    fun `draws svg, vector xml and bitmap resources on a thread without a context class loader`() {
        var failure: Throwable? = null
        val thread = Thread {
            try {
                assertEquals(null, Thread.currentThread().contextClassLoader)
                ImageComposeScene(64, 64).use { scene ->
                    scene.setContent {
                        Column {
                            Image(appPainterResource("icons/lyrics.svg"), null)
                            Image(appPainterResource("drawable/ic_discord.xml"), null)
                            Image(appPainterResource("icons/kittytune.png"), null)
                        }
                    }
                    scene.render()
                }
            } catch (t: Throwable) {
                failure = t
            }
        }
        thread.contextClassLoader = null
        thread.start()
        thread.join()
        failure?.let { throw it }
    }

    @Test
    fun `no code calls Compose's painterResource directly`() {
        val offenders = File("src/main/kotlin").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { i, line ->
                    val code = line.substringBefore("//").trimStart()
                    val calls = Regex("""(?<![\w`])painterResource\(""").containsMatchIn(code)
                    if (calls && !code.startsWith("*")) "${file.path}:${i + 1}: ${line.trim()}" else null
                }
            }
            .toList()
        assertTrue(offenders.isEmpty(), "Use appPainterResource instead:\n" + offenders.joinToString("\n"))
    }
}
