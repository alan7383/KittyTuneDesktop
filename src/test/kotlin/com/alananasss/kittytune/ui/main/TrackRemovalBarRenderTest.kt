package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TrackRemoval
import com.alananasss.kittytune.data.TrackRemovalNotice
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TrackRemovalBarRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    @Test
    fun theBarNamesTheTrackAndUndoes() {
        val notice = TrackRemovalNotice(Track(1L, "Ariana Grande - 7 Rings (Fade Slowed Remix)", null, 1000L, null), TrackRemoval(1L, 1L), 1)
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            var undone = 0
            val scene = ImageComposeScene(1400, 200, Density(2f)) {
                SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                    Surface(Modifier.fillMaxSize()) { Box(contentAlignment = Alignment.Center) { TrackRemovalBar(notice, { undone++ }, {}) } }
                }
            }
            try {
                repeat(100) { scene.render(it * 16_000_000L).close() }
                val image = scene.render(100 * 16_000_000L)
                System.getenv("KT_SHOTS")?.let { File(it, "undo-${theme.name.lowercase()}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                val all = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
                fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                assertTrue(all.any { n -> texts(n).any { "7 Rings" in it } })
                all.first { it.config.getOrNull(SemanticsActions.OnClick) != null && str("common_undo") in texts(it) }.config[SemanticsActions.OnClick].action!!()
                assertEquals(1, undone)
            } finally {
                scene.close()
            }
        }
    }
}
