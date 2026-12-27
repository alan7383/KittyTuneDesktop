import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.translation.TranslationConfig
import com.alananasss.kittytune.data.translation.TranslationProvider
import com.alananasss.kittytune.data.translation.TranslationStep
import com.alananasss.kittytune.ui.profile.TranslationAutomaticSection
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import javax.swing.SwingUtilities
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test

/** The automatic choice of a translation service, drawn with a made-up list so that the real settings are left alone. */
class TranslationAutomaticRenderTest {
    private val output = File("build/previews").apply { mkdirs() }

    private fun step(id: String, enabled: Boolean = true) =
        TranslationStep(TranslationConfig(id, endpoint = TranslationProvider.find(id).endpoint), enabled)

    private val steps = listOf(
        step(TranslationProvider.DEEPL_FREE), step(TranslationProvider.GOOGLE), step("Gemini"),
        step(TranslationProvider.MICROSOFT), step(TranslationProvider.YANDEX, enabled = false),
    )

    private fun draw(name: String, automatic: Boolean, theme: AppThemeMode, width: Int, press: Offset? = null) = SwingUtilities.invokeAndWait {
        val previous = Strings.appLanguage
        Strings.appLanguage = "fr"
        val scene = ImageComposeScene(width = width * 2, height = 1700, density = Density(2f)) {
            SoundTuneTheme(themeMode = theme) {
                Surface(Modifier.fillMaxSize()) { Column { TranslationAutomaticSection(automatic, steps, "fr", 16.dp) { _, _ -> } } }
            }
        }
        try {
            repeat(60) { scene.render(it * 16_000_000L).close() }
            if (press != null) {
                scene.sendPointerEvent(PointerEventType.Press, press)
                scene.sendPointerEvent(PointerEventType.Release, press)
            }
            repeat(90) { scene.render(1_000_000_000L + it * 16_000_000L).close() }
            scene.render(4_000_000_000L).use { image ->
                File(output, "translation-$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Test
    fun `with one service, only the choice is there`() = draw("automatic-off", automatic = false, AppThemeMode.DARK, 360)

    @Test
    fun `automatic, the services are listed in their order`() = draw("automatic-dark", automatic = true, AppThemeMode.DARK, 360)

    @Test
    fun `a pressed service shows its settings`() = draw("automatic-open", automatic = true, AppThemeMode.LIGHT, 360, press = Offset(300f, 620f))

    @Test
    fun `it uses the room of a wide window`() = draw("automatic-wide", automatic = true, AppThemeMode.DARK, 760)
}
