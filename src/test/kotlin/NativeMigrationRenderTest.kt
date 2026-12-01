import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.UpdateStatus
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.migration.NativeMigrationPanel
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertTrue
import org.junit.Test

/** Renders the migration screen in each state into build/previews, and checks it draws. */
class NativeMigrationRenderTest {
    private fun render(name: String, lang: String, dark: Boolean, status: UpdateStatus, progress: Float = 0f) {
        val previous = Strings.appLanguage
        Strings.appLanguage = lang
        try {
            val scene = ImageComposeScene(width = 1000, height = 700) {
                SoundTuneTheme(
                    themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = false, pureBlack = false,
                    keyColor = 0xFFFF7A1A.toInt(), colorStyle = "Expressive",
                    typography = getDynamicTypography(dark, 400, 100f, 0f, 0f, 0f, 14f),
                ) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)) {
                        Box(contentAlignment = Alignment.Center) {
                            NativeMigrationPanel(status, progress, 84L * 1024 * 1024, "2.0.0", onLater = {}, modifier = Modifier.padding(24.dp))
                        }
                    }
                }
            }
            try {
                val output = File("build/previews/native-migration-$name.png").apply { parentFile.mkdirs() }
                // A few frames so the entrance of the animated parts has settled.
                repeat(30) { scene.render(it * 50_000_000L).close() }
                scene.render(1_600_000_000L).use { image ->
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { output.writeBytes(it.bytes) }
                }
                val bitmap = ImageIO.read(output)
                val corner = bitmap.getRGB(2, 2)
                val drawn = (40 until 660 step 6).sumOf { y -> (60 until 940 step 6).count { x -> bitmap.getRGB(x, y) != corner } }
                assertTrue("the migration screen must be drawn", drawn > 2_000)
            } finally { scene.close() }
        } finally { Strings.appLanguage = previous }
    }

    @Test fun introFrenchDark() = render("intro-fr-dark", "fr", true, UpdateStatus.AVAILABLE)
    @Test fun introEnglishLight() = render("intro-en-light", "en", false, UpdateStatus.AVAILABLE)
    @Test fun downloading() = render("downloading-fr-dark", "fr", true, UpdateStatus.DOWNLOADING, 0.42f)
    @Test fun installing() = render("installing-en-dark", "en", true, UpdateStatus.INSTALLING)
    @Test fun ready() = render("ready-fr-light", "fr", false, UpdateStatus.READY_TO_INSTALL)
}
