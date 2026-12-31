import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.main.NowPlayingPanel
import com.alananasss.kittytune.ui.main.NowPlayingTab
import com.alananasss.kittytune.ui.player.AutoplayQueueTest
import com.alananasss.kittytune.ui.player.RepeatMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueAutoplaySectionTest {
    private val queues = AutoplayQueueTest()

    /** The queue panel says which songs are autoplay's, and turns it off and on from there. */
    @Test(timeout = 60_000) fun theQueueShowsWhereAutoplayBeginsAndSwitchesIt() {
        queues.dress = { id -> (id % SUGGESTED.size).toInt().let { Triple(SUGGESTED[it].first, SUGGESTED[it].second, cover(it + 5)) } }
        check()
    }

    private fun check() = queues.withQueue(PICKED.mapIndexed { i, (title, artist) ->
        queues.song(i + 1L).copy(title = title, user = User(i + 1L, artist, null), artworkUrl = cover(i))
    }, ahead = true) { player ->
        fun <T> onMain(block: () -> T): T = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.Main) { block() }
        var dark by androidx.compose.runtime.mutableStateOf(true)
        val scene = onMain { ImageComposeScene(800, 1720, Density(2f)) {
            SoundTuneTheme(themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = false, keyColor = 0xFF829ADF.toInt(), colorStyle = "Expressive") {
                Box(Modifier.background(MaterialTheme.colorScheme.background).padding(8.dp)) { NowPlayingPanel(player, NowPlayingTab.QUEUE, {}, {}, modifier = Modifier.fillMaxSize()) }
            }
        } }
        val driver = SceneDriver(scene)
        fun shows(text: String) = onMain { driver.settle(2); driver.find { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true } }
        fun settled(name: String) { repeat(30) { onMain { driver.settle(2) }; Thread.sleep(12) }; onMain { driver.save(name) } }
        fun toggle() = onMain { driver.click(checkNotNull(driver.find { n -> n.config.getOrNull(SemanticsProperties.Role) == Role.Switch }) { "no switch" }) }
        try {
            while (player.repeatMode != RepeatMode.NONE) player.toggleRepeatMode()
            player.updateQueueState()
            player.skipToQueueItem(0)
            player.setAutoplayAhead(false)
            settled("queue-autoplay-default")
            assertTrue("the line closes the queue", shows(str("pref_autoplay")) != null)
            assertEquals(PICKED.size, player.queue.size)
            player.setAutoplayAhead(true)
            queues.await("the search shows") { player.isAutoplaySearching }
            settled("queue-autoplay-searching")
            queues.await("songs ahead") { player.queue.size > PICKED.size }
            settled("queue-autoplay-on")
            assertTrue("the line is after what was picked", shows(str("pref_autoplay")) != null)
            dark = false; settled("queue-autoplay-on-light"); dark = true

            player.moveQueueItem(PICKED.size + 1, 1)
            val moved = player.queue[1].id
            assertTrue("a suggestion put among the picked songs is one of them", moved !in player.autoplaySongIds)

            toggle()
            settled("queue-autoplay-off")
            assertEquals("only what was picked is left", PICKED.size + 1, player.queue.size)
            assertEquals(moved, player.queue[1].id)
            assertTrue("the line stays, to turn it back on", shows(str("pref_autoplay")) != null)
            assertTrue(!player.autoplayEnabled && !com.alananasss.kittytune.data.local.PlayerPreferences().getAutoplayEnabled())

            toggle()
            queues.await("songs back") { player.queue.size > PICKED.size + 1 }
            player.toggleRepeatMode()
            assertTrue("a repeated queue has no autoplay", shows(str("pref_autoplay")) == null)
        } finally {
            while (player.repeatMode != RepeatMode.NONE) player.toggleRepeatMode()
            onMain { scene.close() }
            com.alananasss.kittytune.data.local.PlayerPreferences().setAutoplayEnabled(true)
        }
    }

    private fun cover(i: Int): String {
        val image = java.awt.image.BufferedImage(200, 200, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val hue = i * 0.17f
        image.createGraphics().apply {
            paint = java.awt.GradientPaint(0f, 0f, java.awt.Color.getHSBColor(hue, 0.6f, 0.9f), 200f, 200f, java.awt.Color.getHSBColor(hue + 0.2f, 0.8f, 0.45f))
            fillRect(0, 0, 200, 200); dispose()
        }
        val file = java.io.File.createTempFile("cover", ".png").apply { deleteOnExit() }
        javax.imageio.ImageIO.write(image, "png", file)
        return file.toURI().toString()
    }

    private companion object {
        val SUGGESTED = listOf("Afterglow" to "Neon Harbour", "Low Tide" to "Kavi", "Soft Static" to "Juno Park", "Violet Hour" to "Mira Sol",
            "Undertow" to "Halden", "Window Seat" to "Otto", "Night Bus" to "Sable", "Echo Park" to "Lune", "Second Sun" to "Arlo Finch")
        val PICKED = listOf("Night Drive" to "Kavi", "Paper Planes" to "Low Tide", "Glasshouse" to "Mira Sol", "Slow Motion" to "Otto")
    }
}
