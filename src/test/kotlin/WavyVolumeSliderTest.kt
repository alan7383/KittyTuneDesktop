import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.PlayerSliderStyle
import com.alananasss.kittytune.ui.main.VolumeTrackSpec
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WavyVolumeSliderTest {

    @Test
    fun `wavy volume track spec defines circle thumb and wave amplitude`() {
        val spec = VolumeTrackSpec.of(PlayerSliderStyle.WAVY)
        assertEquals(7.dp, spec.thumbRadius, "Wavy volume slider must have circle thumb radius")
        assertEquals(20.dp, spec.thumbLength, "Wavy volume slider must define morph thumb height")
        assertEquals(2.5.dp, spec.amplitude, "Wavy volume slider must have wave amplitude")
        assertTrue(spec.amplitude > 0.dp)
    }

    @Test
    fun `other styles maintain their expected specs`() {
        val barSpec = VolumeTrackSpec.of(PlayerSliderStyle.BAR)
        assertEquals(0.dp, barSpec.amplitude)
        assertEquals(0.dp, barSpec.thumbRadius)
        assertTrue(barSpec.gapAroundThumb)

        val slimSpec = VolumeTrackSpec.of(PlayerSliderStyle.SLIM)
        assertEquals(0.dp, slimSpec.amplitude)
        assertEquals(0.dp, slimSpec.thumbRadius)
        assertEquals(0.dp, slimSpec.thumbLength)
    }

    @Test
    fun `full player seekBar uses PlayerSlider with styled slider`() {
        val fullPlayerSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/player/FullPlayer.kt").readText()
        val seekBarSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/PlaybackSeekBar.kt").readText()
        assertTrue(
            fullPlayerSource.contains("PlaybackSeekBar("),
            "FullPlayerSeekBar must use the shared playback seek bar",
        )
        assertTrue(
            seekBarSource.contains("PlayerSlider(") && seekBarSource.contains("sliderStyle = sliderStyle"),
            "PlaybackSeekBar must use PlayerSlider with the selected style",
        )
        assertTrue(
            seekBarSource.contains("Prefs.flow.collectAsState()") && seekBarSource.contains(".getPlayerSliderStyle()"),
            "PlaybackSeekBar must observe the slider style preference",
        )
    }

    @Test
    fun `full player volume bar uses volumeWheel for smooth mouse wheel adjustments`() {
        val fullPlayerSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/player/FullPlayer.kt").readText()
        assertTrue(
            fullPlayerSource.contains(".volumeWheel("),
            "FullPlayerVolumeBar must use volumeWheel modifier for smooth scrolling identical to player bar",
        )
    }

    @Test
    fun `volume icon and labels reflect mute down and up states`() {
        assertEquals(Icons.AutoMirrored.Filled.VolumeOff, com.alananasss.kittytune.ui.main.volumeIcon(0f))
        assertEquals(Icons.AutoMirrored.Filled.VolumeOff, com.alananasss.kittytune.ui.main.volumeIcon(0.001f))
        assertEquals(Icons.AutoMirrored.Filled.VolumeDown, com.alananasss.kittytune.ui.main.volumeIcon(0.25f))
        assertEquals(Icons.AutoMirrored.Filled.VolumeUp, com.alananasss.kittytune.ui.main.volumeIcon(0.5f))
        assertEquals(Icons.AutoMirrored.Filled.VolumeUp, com.alananasss.kittytune.ui.main.volumeIcon(1.0f))

        assertEquals("0%", com.alananasss.kittytune.ui.main.volumePercentLabel(0f))
        assertEquals("50%", com.alananasss.kittytune.ui.main.volumePercentLabel(0.5f))
    }

    @Test
    fun `speaker icon is lit only while sound is on`() {
        val volumeControlSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/VolumeControl.kt").readText()
        // Unconditionally accented, a muted speaker looked switched on (issue #66, first report); never accented,
        // muting barely showed (second report). The accent has to follow the mute state.
        assertTrue(
            !volumeControlSource.contains("tint = MaterialTheme.colorScheme.primary"),
            "VolumeControl must not tint the speaker or mute icon with the accent unconditionally",
        )
        assertTrue(
            volumeControlSource.contains(
                "if (isMuted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary"
            ),
            "The speaker must be accented while sound is on and greyed out when muted",
        )
    }

    @Test
    fun `volume controls use IconButton with expressive shapes`() {
        val volumeControlSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/VolumeControl.kt").readText()
        assertTrue(
            volumeControlSource.contains("shapes: IconButtonShapes = IconButtonDefaults.shapes()"),
            "VolumeControl must support expressive shapes defaulting to IconButtonDefaults.shapes()",
        )
        val playerBarSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/PlayerBar.kt").readText()
        assertTrue(
            playerBarSource.contains("shapes = iconShapes"),
            "PlayerBar must pass iconShapes to VolumeControl",
        )
    }

    @Test
    fun `wavy slider connects track to thumb without idle gap`() {
        val wavyExpressiveSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/player/slider/WavySliderExpressive.kt").readText()
        assertTrue(
            wavyExpressiveSource.contains("val idleGap = 6.dp"),
            "WavySliderExpressive must maintain idleGap at 6.dp so track connects to 8.dp thumb",
        )
        val volumeSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/VolumeControl.kt").readText()
        assertTrue(
            volumeSource.contains("val idleGap = 5.dp.toPx()"),
            "VolumeControl must maintain idleGap at 5.dp so track connects to 7.dp thumb",
        )
    }

    @Test
    fun `toggleMute applies target volume immediately without a stepped glide`() {
        val vmSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/player/PlayerViewModel.kt").readText()
        assertTrue(
            !vmSource.contains("fun glideVolumeTo("),
            "toggleMute must not glide volume over a delayed coroutine loop",
        )
        val muteBlock = vmSource.substringAfter("fun toggleMute()").substringBefore("\n    fun ")
        assertTrue(
            muteBlock.contains("applyVolume(target)"),
            "toggleMute must call applyVolume(target) immediately",
        )
        val playerSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/media/PlayerCompat.kt").readText()
        assertTrue(
            playerSource.contains("fading.setVolume(0f)") && playerSource.contains("fading.setVolume(amp * crossfadeOutGain)"),
            "Muting and unmuting during a crossfade must update fadingEngine immediately",
        )
    }

    @Test
    fun `volume slider snaps immediately on mute and unmute without animation`() {
        val volumeSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/VolumeControl.kt").readText()
        assertTrue(
            volumeSource.contains("if (isDragging || muteChanged) shownLevel.snapTo(volume)"),
            "VolumeTrack must snap shownLevel on mute/unmute transitions instead of animating",
        )
        assertTrue(
            volumeSource.contains("val level = if (isDragging || isMuteTransition) volume else shownLevel.value"),
            "VolumeTrack must render the target volume on the very first frame of a mute/unmute transition",
        )
        assertTrue(
            volumeSource.contains("val animatedAmplitude = if (isMuted) 0f else dragAmplitude"),
            "VolumeTrack wave amplitude must switch immediately on mute/unmute",
        )
    }

    @Test
    fun `mute shortcut is not throttled by 250ms debounce and suppresses OS hold repeat`() {
        val mainScreenSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/ui/main/MainScreen.kt").readText()
        assertTrue(
            mainScreenSource.contains("event.key != Key.M && debounceNow - lastShortcutTime < 250"),
            "Key.M must bypass the 250 ms repeat debounce so rapid mute/unmute taps work",
        )
        val mainSource = java.io.File("src/main/kotlin/com/alananasss/kittytune/Main.kt").readText()
        assertTrue(
            mainSource.contains("event.key == Key.M && event.key in shortcutKeysHeld"),
            "Holding M must suppress OS auto-repeat until KeyUp",
        )
    }
}

