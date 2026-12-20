import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.common.appPainterResource
import org.junit.Test

/**
 * KittyTune 2.2.0 release banner, "Faster everywhere": contour lines on the night, the name and what the version
 * brings as pills on the left, and on the right a dot-matrix screen where "2.2" rushes in, its dots leaving trails.
 *
 * Run: ./gradlew :test --tests ReleaseBanner220RenderTest  → build/previews/banner-2.2.0.png
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
class ReleaseBanner220RenderTest {

    private companion object {
        const val SEED = 0xFF6A3DE8
        const val W = 1920
        const val H = 640
        val Ink = Color(0xFF120A26)
        val Night = Color(0xFF1E1240)
        val Violet = Color(0xFF6546C3)
        val Lilac = Color(0xFFD3C2FF)
        val PillInk = Color(0xFF1B0B3C)

        /** 5×7 glyphs, one string per row. */
        val Two = listOf("11110", "00001", "00001", "01110", "10000", "10000", "11111")
        val Dot = listOf("0", "0", "0", "0", "0", "0", "1")
    }

    @Test
    fun renderReleaseBanner() = KittyTuneArt.renderPng(W, H, SEED, "build/previews/banner-2.2.0.png") { Banner() }

    @Composable
    private fun Banner() = Box(Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(Ink)) {
        KittyTuneArt.Topography(Lilac.copy(alpha = 0.09f))
        Row(Modifier.fillMaxSize().padding(start = 80.dp, end = 44.dp, top = 44.dp, bottom = 44.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(112.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Lilac),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            appPainterResource("drawable/ic_kittytune_logo.xml"), null, Modifier.size(70.dp),
                            colorFilter = ColorFilter.tint(PillInk),
                        )
                    }
                    Spacer(Modifier.width(26.dp))
                    Label("KittyTune", Lilac, 124.sp, 900, 112f)
                }
                Spacer(Modifier.height(6.dp))
                Label("Faster everywhere", Color.White, 66.sp, 260, 140f)
                Spacer(Modifier.weight(0.8f))
                FlowRow(
                    Modifier.padding(end = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Pill("Instant playlists", Lilac, PillInk)
                    Pill("Likes in seconds", Lilac, PillInk)
                    Pill("Messages", Violet, Color.White)
                    Pill("Stems", Violet, Color.White)
                    Pill("Lyrics editor", Violet, Color.White)
                    Pill("+ lots more", Color.White.copy(alpha = 0.12f), Color.White)
                }
                Spacer(Modifier.weight(1f))
            }
            Screen(Modifier.width(800.dp).fillMaxHeight())
        }
    }

    @Composable
    private fun Pill(text: String, back: Color, ink: Color) =
        Box(Modifier.height(60.dp).clip(CircleShape).background(back).padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
            Label(text, ink, 29.sp, 820, 106f)
        }

    /** A dot-matrix screen: every dot dim, the ones of "2.2" lit, each lit row trailing off to the left. */
    @Composable
    private fun Screen(modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(44.dp)).background(Night)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(
                    0f to Violet.copy(alpha = 0.55f), 0.6f to Violet.copy(alpha = 0.15f), 1f to Color.Transparent,
                    center = Offset(size.width * 0.66f, size.height * 0.46f), radius = size.width * 0.55f,
                ),
                size.width * 0.55f, Offset(size.width * 0.66f, size.height * 0.46f),
            )
            val pitch = 14f
            val cell = 3                                   // screen dots per glyph pixel
            val glyphs = listOf(Two, Dot, Two)
            val gaps = 1                                   // glyph pixels between glyphs
            val pixelCols = glyphs.sumOf { it[0].length } + gaps * (glyphs.size - 1)
            val cols = (size.width / pitch).toInt()
            val rows = (size.height / pitch).toInt()
            val ox = (size.width - (cols - 1) * pitch) / 2
            val oy = (size.height - (rows - 1) * pitch) / 2
            val textCols = pixelCols * cell
            val textRows = 7 * cell
            val startCol = cols - textCols - 2
            val startRow = (rows - textRows) / 2 - 1

            // Which screen dots are lit by the text.
            val lit = Array(rows) { BooleanArray(cols) }
            var gx = 0
            glyphs.forEach { g ->
                for (py in 0 until 7) for (px in g[0].indices) if (g[py][px] == '1') {
                    for (dy in 0 until cell) for (dx in 0 until cell) {
                        val r = startRow + py * cell + dy
                        val c = startCol + (gx + px) * cell + dx
                        if (r in 0 until rows && c in 0 until cols) lit[r][c] = true
                    }
                }
                gx += g[0].length + gaps
            }

            for (r in 0 until rows) {
                // Trail: from the first lit dot of the row, fading towards the left.
                val first = lit[r].indexOfFirst { it }
                for (c in 0 until cols) {
                    val at = Offset(ox + c * pitch, oy + r * pitch)
                    when {
                        lit[r][c] -> drawCircle(Lilac, pitch * 0.40f, at)
                        first > 0 && c < first && first - c <= 18 -> {
                            val t = 1f - (first - c) / 19f
                            drawCircle(Lilac.copy(alpha = 0.06f + 0.5f * t * t), pitch * (0.16f + 0.16f * t), at)
                        }
                        else -> drawCircle(Color.White.copy(alpha = 0.06f), pitch * 0.16f, at)
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 34.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Lilac))
            Spacer(Modifier.width(12.dp))
            Label("Windows  ·  macOS  ·  Linux", Lilac, 24.sp, 640, 118f)
        }
        Label("v2.2.0", Color.White, 24.sp, 820, 112f, Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 28.dp))
    }

    @Composable
    private fun Label(text: String, color: Color, size: TextUnit, weight: Int, width: Float = 100f, modifier: Modifier = Modifier) =
        Text(text, modifier, color = color, style = TextStyle(fontFamily = KittyTuneArt.flex(weight, width), fontSize = size), maxLines = 1, softWrap = false)
}
