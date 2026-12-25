package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.alananasss.kittytune.data.DownloadBatch
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadPickerRenderTest {
    private val songs = (1L..1900L).map { Track(id = it, title = "Song $it", artworkUrl = null, durationMs = 180_000, user = User(1, "Artist ${it % 7}", null)) }

    private fun texts(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.children.flatMap(::texts)

    private fun click(root: SemanticsNode, label: String) {
        fun find(node: SemanticsNode): SemanticsNode? =
            node.children.firstNotNullOfOrNull(::find) ?: node.takeIf { SemanticsActions.OnClick in it.config && label in texts(it) }
        val node = find(root) ?: throw AssertionError("no \"$label\" in ${texts(root)}")
        node.config[SemanticsActions.OnClick].action!!.invoke()
    }

    @Test
    fun aHundredOfNineteenHundredTakesTwoClicksAndSavedSongsDoNotCount() {
        var downloaded: List<Track> = emptyList()
        val scene = ImageComposeScene(560, 680) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    DownloadPicker("Liked tracks", songs, savedIds = setOf(1L, 3L), onDownload = { downloaded = it }, modifier = Modifier.padding(24.dp))
                }
            }
        }
        try {
            var time = 0L
            fun frames() = repeat(30) { time += 16_000_000; scene.render(time) }
            fun root() = scene.semanticsOwners.first().rootSemanticsNode
            frames()
            click(root(), str("download_pick_first", 100))
            frames()
            click(root(), "Song 2")
            frames()
            click(root(), "Song 2")
            frames()
            time += 16_000_000
            File("build/previews/download-picker.png").apply { parentFile.mkdirs() }
                .writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            click(root(), str("download_pick_action", 100))
            assertEquals(listOf(2L) + (4L..102L), downloaded.map { it.id })
        } finally {
            scene.close()
        }
    }

    @Test
    fun progressCardsRender() {
        val scene = ImageComposeScene(620, 220) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DownloadBatchCard(DownloadBatch(-1, "Liked tracks", null, 100, done = 32, failed = 2), emptyMap())
                        DownloadBatchCard(DownloadBatch(2, "amen break", null, 40, done = 10, paused = true), emptyMap())
                    }
                }
            }
        }
        try {
            repeat(60) { scene.render(it * 16_000_000L) }
            File("build/previews/download-progress.png").apply { parentFile.mkdirs() }
                .writeBytes(scene.render(1_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            scene.close()
        }
    }
}
