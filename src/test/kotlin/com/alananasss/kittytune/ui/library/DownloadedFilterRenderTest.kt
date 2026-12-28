package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.profile.MissingMusicDialog
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class DownloadedFilterRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    private fun press(name: String, width: Int, height: Int, theme: AppThemeMode, label: String, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) { content() }
            }
        }
        repeat(40) { scene.render(it * 16_000_000L) }
        val image = scene.render(41 * 16_000_000L)
        System.getenv("KT_SHOTS")?.let { File(it, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }.first { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null && node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
        }.config[SemanticsActions.OnClick].action!!()
        scene.close()
    }

    @Test
    fun anEmptyFilterGivesTheWayBack() {
        var shown = 0
        press("downloaded-empty", 280, 420, AppThemeMode.DARK, str("lib_downloaded_show_all")) { NothingDownloadedView({ shown++ }) }
        assertEquals(1, shown)
    }

    @Test
    fun theFormIsExplainedAndCanBeLeft() {
        var closed = 0
        press("missing-music", 460, 520, AppThemeMode.LIGHT, str("btn_cancel")) { MissingMusicDialog(7L, "GODSKI") { closed++ } }
        assertEquals(1, closed)
    }
}
