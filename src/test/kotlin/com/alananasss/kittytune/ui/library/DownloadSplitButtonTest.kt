package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadSplitButtonTest {
    private val songs = (1L..1900L).map { Track(id = it, title = "Song $it", artworkUrl = null, durationMs = 180_000, user = User(1, "Artist", null)) }

    @Test
    fun theArrowSetsHowManySongsAClickDownloadsAndItIsRemembered() {
        val prefs = PlayerPreferences()
        val before = prefs.getDownloadCount()
        prefs.setDownloadCount(0)
        val started = mutableListOf<List<Track>>()
        val scene = ImageComposeScene(420, 640) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    DownloadSplitButton("Likes", songs, setOf(1L), null, isFullyDownloaded = false, canRemove = true,
                        start = { started += it }, onRemove = {}, onOpenSettings = {}, modifier = Modifier.padding(16.dp))
                }
            }
        }
        try {
            var time = 0L
            fun frames() = repeat(40) { time += 16_000_000; scene.render(time) }
            fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.children.flatMap(::texts)
            fun find(node: SemanticsNode, label: String): SemanticsNode? = node.children.firstNotNullOfOrNull { find(it, label) }
                ?: node.takeIf { SemanticsActions.OnClick in it.config && label in texts(it) }
            fun click(label: String) {
                val roots = scene.semanticsOwners.map { it.rootSemanticsNode }
                val node = roots.firstNotNullOfOrNull { find(it, label) } ?: throw AssertionError("no \"$label\" in ${roots.flatMap(::texts)}")
                node.config[SemanticsActions.OnClick].action!!.invoke()
                frames()
            }
            frames()
            click(str("btn_download"))
            assertEquals((2L..1900L).toList(), started.last().map { it.id })
            click(str("download_menu_options"))
            time += 16_000_000
            File("build/previews/download-split-button.png").apply { parentFile.mkdirs() }
                .writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            click(str("download_pick_first", 100))
            assertEquals(100, prefs.getDownloadCount())
            click(str("download_pick_action", 100))
            assertEquals((2L..101L).toList(), started.last().map { it.id })
        } finally {
            scene.close()
            prefs.setDownloadCount(before)
        }
    }

    @Test
    fun theListCanBeKeptDownloadedFromTheSameMenu() {
        var auto: Boolean? = false
        val state = androidx.compose.runtime.mutableStateOf(auto)
        val scene = ImageComposeScene(420, 640) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    DownloadSplitButton("Likes", songs, setOf(1L), null, isFullyDownloaded = false, canRemove = true,
                        start = {}, onRemove = {}, onOpenSettings = {}, modifier = Modifier.padding(16.dp),
                        auto = state.value, onAutoChange = { auto = it; state.value = it })
                }
            }
        }
        try {
            var time = 0L
            fun frames() = repeat(40) { time += 16_000_000; scene.render(time) }
            fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.children.flatMap(::texts)
            fun find(node: SemanticsNode, label: String): SemanticsNode? = node.children.firstNotNullOfOrNull { find(it, label) }
                ?: node.takeIf { SemanticsActions.OnClick in it.config && label in texts(it) }
            fun node(label: String) = scene.semanticsOwners.map { it.rootSemanticsNode }.firstNotNullOfOrNull { find(it, label) }
            fun click(label: String) { node(label)!!.config[SemanticsActions.OnClick].action!!.invoke(); frames() }
            val keep = str("auto_download_playlist")
            frames()
            click(str("download_menu_options")); click(keep)
            assertEquals(true, auto)
            if (node(keep) == null) click(str("download_menu_options"))
            System.getenv("KT_SHOTS")?.let { time += 16_000_000; File(it, "split-auto.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            click(keep)
            assertEquals(false, auto)
            // A radio or another service's list cannot be kept.
            state.value = null; frames()
            if (node(str("download_pick_first", 100)) == null) click(str("download_menu_options"))
            assertEquals(null, node(keep))
        } finally {
            scene.close()
        }
    }
}
