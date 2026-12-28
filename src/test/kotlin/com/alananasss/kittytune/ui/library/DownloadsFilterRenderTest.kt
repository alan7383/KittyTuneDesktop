package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The downloads filter: folded until asked for, never filtering without showing it, and easy to take off. */
class DownloadsFilterRenderTest {
    private val counts = mapOf(DownloadsFilter.ALL to 184, DownloadsFilter.TRACKS to 161, DownloadsFilter.PLAYLISTS to 14, DownloadsFilter.ALBUMS to 9, DownloadsFilter.STATIONS to 0)

    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    @Test
    fun wideDark() = page("wide-dark", 1000, AppThemeMode.DARK)

    @Test
    fun narrowLight() = page("narrow-light", 400, AppThemeMode.LIGHT)

    private fun page(name: String, width: Int, theme: AppThemeMode) {
        var open by mutableStateOf(false)
        var filter by mutableStateOf(DownloadsFilter.ALL)
        val scene = ImageComposeScene(width * 2, 1240, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp)) {
                        Row { DownloadsFilterButton(open, filter, { open = !open }) }
                        DownloadsFilterPanel(open, filter, counts, { filter = it })
                        if (filter == DownloadsFilter.ALL || filter == DownloadsFilter.TRACKS) DownloadedLikesRow("42 tracks", {})
                        if (filter != DownloadsFilter.ALL) DownloadsFilteredNote(filter, nothing = counts[filter] == 0, onClear = { filter = DownloadsFilter.ALL })
                    }
                }
            }
        }
        var time = 0L
        fun settle(shot: String) {
            repeat(90) { time += 16_000_000; scene.render(time) }
            time += 16_000_000
            val image = scene.render(time)
            System.getenv("KT_SHOTS")?.let { File(it, "downloads-$name-$shot.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        }
        fun all() = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
        fun shows(text: String) = all().any { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
        fun press(label: String) {
            val node = all().first { n ->
                n.config.getOrNull(SemanticsActions.OnClick) != null &&
                    (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
                        n.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true)
            }
            node.config[SemanticsActions.OnClick].action!!()
        }
        try {
            settle("closed")
            assertFalse(shows(str("lib_albums")))
            press(str("downloads_filter_show")); settle("open")
            assertTrue(DownloadsFilter.entries.all { shows(str(it.label)) })
            press(str("lib_albums")); settle("albums")
            assertEquals(DownloadsFilter.ALBUMS, filter)
            press(str("downloads_filter_show")); settle("folded")
            assertTrue(shows(str("lib_albums")) && !shows(str("lib_stations")))
            press(str("lib_albums")); settle("cleared")
            assertEquals(DownloadsFilter.ALL, filter)
            filter = DownloadsFilter.STATIONS; settle("nothing")
            assertTrue(shows(str("lib_downloaded_empty")))
            press(str("downloads_clear_filters")); settle("back")
            assertEquals(DownloadsFilter.ALL, filter)
        } finally {
            scene.close()
        }
    }
}
