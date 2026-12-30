package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OwnRepostDialogRenderTest {
    private fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)

    @Test
    fun theWordsCanBeChangedAndSaved() {
        for (theme in listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)) {
            var saved: String? = null
            val scene = ImageComposeScene(1200, 800, Density(2f)) {
                SoundTuneTheme(themeMode = theme, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                    Surface(Modifier.fillMaxSize()) { OwnRepostDialog("Mon son du moment", {}, { saved = it }, {}) }
                }
            }
            try {
                var frame = 0L
                fun draw() = repeat(60) { scene.render(frame++ * 16_000_000L).close() }
                fun all() = scene.semanticsOwners.flatMap { nodes(it.rootSemanticsNode) }
                fun save() = all().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == str("btn_save") } }
                draw()
                assertTrue("nothing to save yet", save().config.getOrNull(SemanticsProperties.Disabled) != null)
                all().first { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!(AnnotatedString("Encore meilleur en boucle"))
                draw()
                val image = scene.render(frame++ * 16_000_000L)
                System.getenv("KT_SHOTS")?.let { File(it, "repost-${theme.name.lowercase()}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                save().config[SemanticsActions.OnClick].action!!()
                assertEquals("Encore meilleur en boucle", saved)
            } finally {
                scene.close()
            }
        }
    }
}
