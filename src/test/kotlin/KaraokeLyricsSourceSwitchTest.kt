import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeLyricsView
import com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Playback moves from this computer to a phone (or back) while the same lyrics stay on screen: the view is
 * handed a different position source and must follow it. It used to keep reading the first one, so the sung
 * line froze while the rest of the page moved on.
 */
class KaraokeLyricsSourceSwitchTest {
    @Test
    fun followsTheNewPositionSourceWithoutBeingRecreated() {
        val lines = (0 until 12).map { LyricLine("Line number $it of the song", it * 4_000L, it * 4_000L + 3_500L) }
        val lyrics = buildSyncedLyrics(lines, isWordSynced = false)
        val local = mutableStateOf(0)
        val remote = mutableStateOf(44_000)
        val source = mutableStateOf<() -> Int>({ local.value })
        val listState = LazyListState()
        val scene = ImageComposeScene(width = 700, height = 600, density = Density(1f)) {
            Box(Modifier.fillMaxSize().background(Color(0xFF14141C))) { KaraokeLyricsView(
                listState = listState,
                lyrics = lyrics,
                currentPosition = source.value,
                onLineClicked = {},
                onLinePressed = {},
            ) }
        }
        fun frames(seconds: Int, from: Long): Long {
            var t = from
            repeat(seconds * 60) { scene.render(t).close(); t += 1_000_000_000L / 60 }
            return t
        }
        fun shot(name: String, at: Long) {
            val dir = File(System.getProperty("e2e.shots") ?: "build/lyrics-shots").apply { mkdirs() }
            File(dir, "$name.png").writeBytes(scene.render(at).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        try {
            var t = frames(2, 0L)
            val before = listState.firstVisibleItemIndex
            shot("1-local", t)
            assertTrue(before <= 1, "playing at the start should show the top, was $before")
            source.value = { remote.value }
            t = frames(5, t)
            shot("2-after-switch", t)
            assertTrue(listState.firstVisibleItemIndex >= 8,
                "after switching source to 0:44 the view must follow, first visible = ${listState.firstVisibleItemIndex}")
        } finally { scene.close() }
    }
}
