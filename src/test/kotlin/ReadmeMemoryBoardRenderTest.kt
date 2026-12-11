import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import org.junit.Test

/**
 * README board comparing KittyTune's memory with one SoundCloud tab in Chrome: the readings of the README's
 * "Memory on Windows" section, all three bars on one scale.
 *
 * Run: ./gradlew :test --tests ReadmeMemoryBoardRenderTest  → build/previews/ram-comparison.png
 * Then copy it to images/ram-comparison.png.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class ReadmeMemoryBoardRenderTest {

    private companion object {
        const val SEED = 0xFF6A3DE8
        const val W = 1920
        const val H = 1090
        /** Right end of every bar, in MiB: the highest reading on the board. */
        const val SCALE_MAX = 560f
    }

    /** One measured situation. [low] to [high] is the range of the readings, in MiB. */
    private data class Reading(
        val title: String, val caption: String, val value: String,
        val low: Float, val high: Float,
        val icon: ImageVector, val shape: RoundedPolygon, val ours: Boolean,
    )

    private val readings = listOf(
        Reading("KittyTune, window open", "Playing a local track", "120–150", 120f, 150f,
            Icons.Rounded.DesktopWindows, MaterialShapes.Cookie9Sided, ours = true),
        Reading("KittyTune, in the tray", "Same track, still playing", "~9", 9f, 9f,
            Icons.Rounded.VisibilityOff, MaterialShapes.Clover4Leaf, ours = true),
        Reading("Google Chrome", "One SoundCloud tab", "490–560", 490f, 560f,
            Icons.Rounded.Public, MaterialShapes.Cookie6Sided, ours = false),
    )

    @Test
    fun renderMemoryBoard() = KittyTuneArt.renderPng(W, H, SEED, "build/previews/ram-comparison.png") { Board() }

    private fun type(wght: Int, size: Int, wdth: Float = 100f) =
        TextStyle(fontFamily = KittyTuneArt.flex(wght, wdth), fontSize = size.sp)

    @Composable
    private fun Board() {
        val cs = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(cs.surface)) {
            KittyTuneArt.Topography(cs.outline.copy(alpha = 0.42f))
            Row(
                Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 76.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Hero(Modifier.width(540.dp).fillMaxHeight())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    readings.forEachIndexed { i, reading ->
                        ReadingCard(reading, first = i == 0, last = i == readings.lastIndex, Modifier.weight(1f))
                    }
                }
            }
            Text(
                "Bars share one scale. The lighter tip is the range measured. Windows 11, private working set.",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
                    .clip(CircleShape).background(cs.surfaceContainerHigh).padding(horizontal = 32.dp, vertical = 9.dp),
                color = cs.onSurfaceVariant, style = type(520, 29), maxLines = 1,
            )
            // Title pill straddling the top edge of the cards.
            Box(
                Modifier.align(Alignment.TopCenter).offset(x = 277.dp, y = 32.dp)
                    .clip(CircleShape).background(cs.primary).padding(horizontal = 40.dp, vertical = 12.dp),
            ) {
                Text("RAM while music plays", color = cs.onPrimary, style = type(800, 46, 151f), maxLines = 1)
            }
        }
    }

    @Composable
    private fun Hero(modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        Column(
            modifier.clip(RoundedCornerShape(56.dp)).background(cs.primaryContainer).padding(44.dp),
        ) {
            KittyTuneArt.RingBadge(176.dp, "KITTYTUNE • 2.0 • KITTYTUNE • 2.0 • ")
            Spacer(Modifier.weight(1f))
            Text("About", Modifier.offset(y = 44.dp), color = cs.onPrimaryContainer, style = type(650, 50))
            Text("4×", color = cs.onPrimaryContainer, style = type(900, 270, 110f).copy(lineHeight = 250.sp, letterSpacing = (-8).sp))
            Text("less RAM than a\nSoundCloud tab\nin Chrome", color = cs.onPrimaryContainer, style = type(780, 52, 108f).copy(lineHeight = 60.sp))
            Spacer(Modifier.height(20.dp))
            Text("with the KittyTune window open", color = cs.onPrimaryContainer, style = type(560, 30))
        }
    }

    @Composable
    private fun ReadingCard(reading: Reading, first: Boolean, last: Boolean, modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        val outer = 56.dp
        val inner = 16.dp
        val accent = if (reading.ours) cs.primary else cs.outline
        Column(
            modifier.fillMaxWidth()
                .clip(RoundedCornerShape(if (first) outer else inner, if (first) outer else inner, if (last) outer else inner, if (last) outer else inner))
                .background(cs.surfaceContainerHigh)
                .padding(start = 40.dp, end = 40.dp, top = if (first) 44.dp else 24.dp, bottom = 32.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(104.dp).clip(reading.shape.toShape())
                        .background(if (reading.ours) cs.primaryContainer else cs.outlineVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(reading.icon, null, Modifier.size(52.dp), tint = if (reading.ours) cs.onPrimaryContainer else cs.onSurface)
                }
                Spacer(Modifier.width(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(reading.title, color = cs.onSurface, style = type(780, 42, 108f), maxLines = 1, softWrap = false)
                    Text(reading.caption, color = cs.onSurfaceVariant, style = type(480, 31), maxLines = 1, softWrap = false)
                }
                Text(reading.value, Modifier.alignByBaseline(), color = cs.onSurface, style = type(850, 112, 72f), maxLines = 1, softWrap = false)
                Spacer(Modifier.width(12.dp))
                Text("MiB", Modifier.alignByBaseline(), color = cs.onSurfaceVariant, style = type(650, 36))
            }
            Spacer(Modifier.height(14.dp))
            Bar(reading, accent)
        }
    }

    /** Solid up to the lowest reading, lighter up to the highest. */
    @Composable
    private fun Bar(reading: Reading, color: Color) {
        val track = MaterialTheme.colorScheme.surfaceContainerLow
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.fillMaxWidth().height(52.dp).background(track, shape)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(reading.high / SCALE_MAX).background(color.copy(alpha = 0.45f), shape))
            Box(Modifier.fillMaxHeight().fillMaxWidth(reading.low / SCALE_MAX).background(color, shape))
        }
    }
}
