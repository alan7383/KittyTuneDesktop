import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerSliderStyle
import com.alananasss.kittytune.ui.main.PlaybackProgressRowContent
import com.alananasss.kittytune.ui.player.slider.PlayerSlider
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import com.alananasss.kittytune.ui.theme.withUiScale
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBarProgressRowTest {

    private data class RenderedRow(
        val image: java.awt.image.BufferedImage,
        val rowLeft: Float,
        val rowRight: Float,
        val sliderLeft: Float,
        val sliderRight: Float,
    )

    private fun renderProgressRow(
        name: String,
        positionMs: Long = 61_000L,
        durationMs: Long = 156_000L,
        showRemaining: Boolean = false,
        style: PlayerSliderStyle = PlayerSliderStyle.WAVY,
        isPlaying: Boolean = false,
        onToggleRemaining: (Boolean) -> Unit = {},
    ): RenderedRow {
        val previousLanguage = Strings.appLanguage
        Strings.appLanguage = "en"
        val width = 600
        val height = 80
        var rowLeft = 0f
        var rowRight = 0f
        var sliderLeft = 0f
        var sliderRight = 0f
        try {
            val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                CompositionLocalProvider(LocalDensity provides LocalDensity.current.withUiScale(1f)) {
                    SoundTuneTheme(
                        themeMode = AppThemeMode.DARK,
                        dynamicColor = false,
                        pureBlack = false,
                        keyColor = 0xFF5B8CFF.toInt(),
                        colorStyle = "Expressive",
                        typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0A0A26))
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PlaybackProgressRowContent(
                                position = positionMs,
                                duration = durationMs,
                                showRemaining = showRemaining,
                                onToggleRemaining = onToggleRemaining,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned {
                                        val b = it.boundsInRoot()
                                        rowLeft = b.left
                                        rowRight = b.right
                                    },
                                slider = { mod ->
                                    PlayerSlider(
                                        value = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
                                        onValueChange = {},
                                        onValueChangeFinished = {},
                                        sliderStyle = style,
                                        isPlaying = isPlaying,
                                        modifier = mod.onGloballyPositioned {
                                            val b = it.boundsInRoot()
                                            sliderLeft = b.left
                                            sliderRight = b.right
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
            try {
                val output = File("build/previews/player-bar-progress-$name.png").apply { parentFile.mkdirs() }
                scene.render(0L).use { image ->
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { data -> output.writeBytes(data.bytes) }
                }
                return RenderedRow(
                    image = ImageIO.read(output),
                    rowLeft = rowLeft,
                    rowRight = rowRight,
                    sliderLeft = sliderLeft,
                    sliderRight = sliderRight,
                )
            } finally {
                scene.close()
            }
        } finally {
            Strings.appLanguage = previousLanguage
        }
    }

    private fun drawnSegments(image: java.awt.image.BufferedImage): List<IntRange> {
        val bg = image.getRGB(2, 2)
        val bgR = (bg shr 16) and 0xFF
        val bgG = (bg shr 8) and 0xFF
        val bgB = bg and 0xFF
        val activeXs = (0 until image.width).filter { x ->
            (0 until image.height).any { y ->
                val rgb = image.getRGB(x, y)
                val dr = abs(((rgb shr 16) and 0xFF) - bgR)
                val dg = abs(((rgb shr 8) and 0xFF) - bgG)
                val db = abs((rgb and 0xFF) - bgB)
                max(dr, max(dg, db)) > 20
            }
        }
        val segments = mutableListOf<IntRange>()
        for (x in activeXs) {
            if (segments.isEmpty() || x > segments.last().last + 8) {
                segments += x..x
            } else {
                segments[segments.lastIndex] = segments.last().first..x
            }
        }
        return segments
    }

    @Test
    fun `left and right time labels sit at equal distance from the slider`() {
        val rendered = renderProgressRow("wavy-total", positionMs = 61_000L, durationMs = 156_000L, showRemaining = false)
        val segments = drawnSegments(rendered.image)
        assertEquals("Expected left time, slider track, and right time segments: $segments", 3, segments.size)

        val leftLabel = segments[0]
        val track = segments[1]
        val rightLabel = segments[2]

        val leftGap = track.first - leftLabel.last
        val rightGap = rightLabel.first - track.last
        assertTrue(
            "Left gap ($leftGap px) and right gap ($rightGap px) should match within 3 px",
            abs(leftGap - rightGap) <= 3,
        )

        val outerLeftInset = leftLabel.first - rendered.rowLeft
        val outerRightInset = rendered.rowRight - rightLabel.last
        assertTrue(
            "Outer left inset ($outerLeftInset px) and outer right inset ($outerRightInset px) should match within 3 px",
            abs(outerLeftInset - outerRightInset) <= 3,
        )
    }

    @Test
    fun `remaining mode also keeps symmetric gap on both sides of the slider`() {
        val rendered = renderProgressRow("wavy-remaining", positionMs = 61_000L, durationMs = 156_000L, showRemaining = true)
        val segments = drawnSegments(rendered.image)
        assertEquals("Expected left time, slider track, and right time segments: $segments", 3, segments.size)

        val leftGap = segments[1].first - segments[0].last
        val rightGap = segments[2].first - segments[1].last
        assertTrue(
            "Remaining-time left gap ($leftGap px) and right gap ($rightGap px) should match within 3 px",
            abs(leftGap - rightGap) <= 3,
        )
    }

    @Test
    fun `tabular figures keep slider bounds steady across digit changes`() {
        val ones = renderProgressRow("digits-ones", positionMs = 71_000L, durationMs = 71_000L) // 01:11
        val eights = renderProgressRow("digits-eights", positionMs = 528_000L, durationMs = 528_000L) // 08:48

        assertEquals(ones.sliderLeft, eights.sliderLeft, 0.5f)
        assertEquals(ones.sliderRight, eights.sliderRight, 0.5f)
    }

    @Test
    fun `clicking the right time label toggles remaining mode`() {
        var toggledTo: Boolean? = null
        val scene = ImageComposeScene(width = 600, height = 80, density = Density(1f)) {
            SoundTuneTheme(
                themeMode = AppThemeMode.DARK,
                dynamicColor = false,
                pureBlack = false,
                keyColor = 0xFF5B8CFF.toInt(),
                colorStyle = "Expressive",
                typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PlaybackProgressRowContent(
                        position = 61_000L,
                        duration = 156_000L,
                        showRemaining = false,
                        onToggleRemaining = { toggledTo = it },
                        modifier = Modifier.fillMaxWidth(),
                        slider = { mod ->
                            PlayerSlider(
                                value = 0.4f,
                                onValueChange = {},
                                onValueChangeFinished = {},
                                sliderStyle = PlayerSliderStyle.WAVY,
                                isPlaying = false,
                                modifier = mod,
                            )
                        },
                    )
                }
            }
        }
        try {
            scene.render(0L).close()
            val clickPoint = Offset(580f, 40f)
            scene.sendPointerEvent(PointerEventType.Press, clickPoint)
            scene.sendPointerEvent(PointerEventType.Release, clickPoint)
            assertEquals(true, toggledTo)
        } finally {
            scene.close()
        }
    }
}
