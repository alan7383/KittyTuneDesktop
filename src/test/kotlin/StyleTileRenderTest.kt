import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.customize.AdaptiveGrid
import com.alananasss.kittytune.ui.customize.StyleTile
import com.alananasss.kittytune.ui.customize.styleShapes
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.previewScheme
import com.materialkolor.PaletteStyle
import java.io.File
import javax.swing.SwingUtilities
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import kotlin.test.assertEquals

/** The nine Material 3 styles, each drawn as a small player in its own colours. */
class StyleTileRenderTest {
    private fun draw(name: String, seed: Int, isDark: Boolean, width: Int, language: String) = SwingUtilities.invokeAndWait {
        val previous = Strings.appLanguage
        Strings.appLanguage = language
        val schemes = PaletteStyle.entries.associateWith { previewScheme(isDark, false, seed, it.name, null, emptyMap()) }
        var clicked: PaletteStyle? = null
        val scene = ImageComposeScene(width = width, height = if (width < 600) 1180 else 820, density = Density(1f)) {
            SoundTuneTheme(if (isDark) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = false, keyColor = seed, colorStyle = "TonalSpot") {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp)) {
                        AdaptiveGrid(PaletteStyle.entries, minWidth = 210.dp, spacing = 10.dp, maxColumns = 3, evenRows = true) { style ->
                            StyleTile(
                                style.name.replace(Regex("(?<=[a-z])(?=[A-Z])"), " "), com.alananasss.kittytune.core.str("theme_style_" + style.name.lowercase()),
                                schemes.getValue(style), styleShapes.getValue(style), style == PaletteStyle.TonalSpot,
                            ) { clicked = style }
                        }
                    }
                }
            }
        }
        try {
            repeat(90) { scene.render(it * 16_000_000L).close() }
            scene.render(1_500_000_000L).use { image ->
                File("build/previews").mkdirs()
                File("build/previews/style-tiles-$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            scene.sendPointerEvent(PointerEventType.Press, Offset(40f, 40f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(40f, 40f))
            assertEquals(PaletteStyle.entries.first(), clicked)
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Test fun `dark, with a warm colour`() = draw("dark", 0xFFFFB300.toInt(), true, 1080, "en")
    @Test fun `light, with a blue`() = draw("light", 0xFF2962FF.toInt(), false, 1080, "fr")
    @Test fun `narrow window`() = draw("narrow", 0xFFD81B60.toInt(), true, 480, "de")
}
