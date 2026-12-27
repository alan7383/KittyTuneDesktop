import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.alarm.AlarmSource
import com.alananasss.kittytune.data.alarm.AlarmSourceKind
import com.alananasss.kittytune.data.alarm.MusicAlarm
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.ui.alarm.AlarmActions
import com.alananasss.kittytune.ui.alarm.AlarmEditor
import com.alananasss.kittytune.ui.alarm.AlarmFormat
import com.alananasss.kittytune.ui.alarm.AlarmGrid
import com.alananasss.kittytune.ui.alarm.AlarmMusicPickerContent
import com.alananasss.kittytune.ui.alarm.AlarmNotice
import com.alananasss.kittytune.ui.alarm.AlarmRingingScreen
import com.alananasss.kittytune.ui.alarm.AlarmSwitch
import com.alananasss.kittytune.ui.alarm.AlarmsHeader
import com.alananasss.kittytune.ui.alarm.RingingSong
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import androidx.compose.ui.unit.dp
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test

/** Renders the alarm screens to build/previews. */
class AlarmRenderTest {
    private val now = System.currentTimeMillis()
    private val alarms = listOf(
        MusicAlarm(1, 7, 30, days = AlarmFormat.WEEKDAYS, label = "Boulot").armed(now),
        MusicAlarm(2, 20, 0, days = AlarmFormat.EVERY_DAY, source = AlarmSource(AlarmSourceKind.LIKES), enabled = false),
        MusicAlarm(3, 10, 15, days = AlarmFormat.WEEKEND, source = AlarmSource(AlarmSourceKind.PLAYLIST, 5, "Dimanche au lit", "moi")).armed(now),
        MusicAlarm(4, 8, 45, source = AlarmSource(AlarmSourceKind.CHIME), enabled = false),
    )
    private val actions = AlarmActions({}, {}, { _, _ -> }, {}, {}, {})

    private fun render(name: String, width: Int, height: Int, dark: Boolean = true, density: Float = 1f, language: String = "fr", content: @Composable () -> Unit) {
        val previous = Strings.appLanguage
        Strings.appLanguage = language
        val scene = ImageComposeScene(width, height, androidx.compose.ui.unit.Density(density)) {
            SoundTuneTheme(
                themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT, dynamicColor = false, pureBlack = false,
                keyColor = 0xFF829ADF.toInt(), colorStyle = "Expressive",
                typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
            ) { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
        }
        try {
            // Effects (the wake of a lazy list, animations) need a few frames to settle.
            for (frame in 0L..8L) scene.render(frame * 250_000_000L).close()
            val out = File("build/previews/alarm-$name.png").apply { parentFile.mkdirs() }
            scene.render(3_000_000_000L).use { image -> image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) } }
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Composable
    private fun Page(list: List<MusicAlarm>, wide: Boolean = true) = AlarmGrid(
        list, null, now, actions, PaddingValues(24.dp), minTile = if (wide) 240.dp else 150.dp,
        header = { AlarmsHeader(list, null, now, {}) },
        notices = { AlarmNotice(Icons.Rounded.Bedtime, str("alarm_wake_computer"), str("alarm_wake_computer_text")) { AlarmSwitch(true, "") {} } },
    )

    @Test fun page() { render("page-dark", 1100, 780) { Page(alarms) }; render("page-light", 1100, 780, dark = false) { Page(alarms) } }
    @Test fun fullWidthPage() = render("page-full-width", 1920, 900) { Page(alarms) }
    @Test fun narrowPage() = render("page-narrow", 720, 1500, density = 2f) { Page(alarms, wide = false) }
    @Test fun empty() = render("empty", 900, 700, dark = false) { Page(emptyList()) }

    @Test
    fun editor() {
        render("editor", 600, 1420) { AlarmEditor(alarms[0], false, { _, _ -> }, {}, {}, {}) }
        render("editor-once-ru", 600, 1420, dark = false, language = "ru") { AlarmEditor(MusicAlarm(9, 7, 0).armed(now), true, { _, _ -> }, {}, {}, {}) }
    }

    @Test
    fun picker() = render("picker", 600, 860) {
        val songs = List(4) { AlarmSource(AlarmSourceKind.TRACK, it + 1L, "Midnight City ${it + 1}", "M83") }
        AlarmMusicPickerContent(AlarmSource(AlarmSourceKind.LIKES), "", {}, listOf(alarms[2].source, AlarmSource(AlarmSourceKind.PLAYLIST, 6, "Roadtrip", "moi")), songs, {}, {})
    }

    @Test
    fun ringing() {
        val song = RingingSong("Midnight City", "M83", "")
        render("ringing-wide", 1280, 800) { AlarmRingingScreen(alarms[0], song, false, now, {}) }
        render("ringing-wide-light", 1280, 800, dark = false) { AlarmRingingScreen(alarms[0], song, false, now, {}) }
        render("ringing-tall", 824, 1830, dark = false, density = 2f) { AlarmRingingScreen(alarms[2], song, false, now, {}) }
        render("ringing-bell", 720, 1280, density = 2f, language = "vi") { AlarmRingingScreen(alarms[2], null, true, now, {}) }
        render("ringing-min", 960, 600, language = "de") { AlarmRingingScreen(alarms[0], song, false, now, {}) }
    }
}
