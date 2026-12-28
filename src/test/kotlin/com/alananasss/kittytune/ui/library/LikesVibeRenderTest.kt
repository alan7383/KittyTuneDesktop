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
import com.alananasss.kittytune.domain.Vibe
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The filters stay out of the way until asked for, and never filter without showing it. */
class LikesVibeRenderTest {
    private val choices = listOf(
        "Electronic" to 104, "Hip Hop" to 51, "frantic" to 50,
        "restless" to 29, "seductive" to 24, "rage" to 23,
        "dancy" to 18, "bold" to 12, "confident" to 11,
        "Pop" to 11, "R&B" to 9,
    ).mapIndexed { index, (id, count) -> VibeChoice(Vibe(id, id, emptySet()), count, index) }

    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    @Test
    fun wideDark() = page("wide-dark", 1000, 330, AppThemeMode.DARK)

    @Test
    fun narrowLight() = page("narrow-light", 400, 330, AppThemeMode.LIGHT)

    private fun page(name: String, width: Int, height: Int, theme: AppThemeMode) {
        var open by mutableStateOf(false)
        var selected by mutableStateOf<String?>(null)
        val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
            SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp)) {
                        Row { LikesVibeButton(open, choices.firstOrNull { it.vibe.id == selected }, { open = !open }) }
                        LikesVibePanel(open, choices, selected, { selected = it })
                    }
                }
            }
        }
        var time = 0L
        fun settle(shot: String) {
            repeat(90) { time += 16_000_000; scene.render(time) }
            time += 16_000_000
            val image = scene.render(time)
            System.getenv("KT_SHOTS")?.let { File(it, "vibes-$name-$shot.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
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
            assertFalse(shows(str("vibe_electronic")))
            press(str("likes_vibes_show")); settle("open")
            assertTrue(shows(str("vibe_electronic")) && shows(str("vibe_rnb")))
            press(str("vibe_electronic")); settle("chosen")
            assertEquals("Electronic", selected)
            press(str("likes_vibes_show")); settle("folded")
            assertTrue(shows(str("vibe_electronic")))
            assertFalse(shows(str("vibe_rnb")))
            press(str("vibe_electronic")); settle("cleared")
            assertEquals(null, selected)
            assertFalse(shows(str("vibe_electronic")))
        } finally {
            scene.close()
        }
    }
}
