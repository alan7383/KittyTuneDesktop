import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.common.appPainterResource
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * KittyTune 2.1.0 release banner: a violet glow seen through a halftone screen, and what the version brings as a
 * bento of Material 3 Expressive tiles.
 *
 * Run: ./gradlew :test --tests ReleaseBanner210RenderTest  → build/previews/banner-2.1.0.png
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class ReleaseBanner210RenderTest {

    private companion object {
        const val SEED = 0xFF6A3DE8
        const val W = 1920
        const val H = 640
        val Ink = Color(0xFF12022E)
        val Night = Color(0xFF1B0B3C)
        val Violet = Color(0xFF6546C3)
        val Lilac = Color(0xFFD3C2FF)
        val Amber = Color(0xFFFFB95C)
        val AmberInk = Color(0xFF3A2100)
    }

    @Test
    fun renderReleaseBanner() = KittyTuneArt.renderPng(W, H, SEED, "build/previews/banner-2.1.0.png") { Banner() }

    @Composable
    private fun Banner() = Box(Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(Ink)) {
        Glow()
        Row(Modifier.fillMaxSize().padding(start = 76.dp, end = 52.dp, top = 52.dp, bottom = 52.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Spacer(Modifier.weight(0.8f))
                Label("KittyTune", Color.White, 142.sp, 900, 116f)
                Label("Made for long nights", Color.White, 56.sp, 230, 151f)
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(CircleShape).background(Color.White).padding(start = 10.dp, end = 34.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cat(58.dp, Night, Lilac, CircleShape)
                    Spacer(Modifier.width(18.dp))
                    Label("Windows  ·  macOS  ·  Linux", Violet, 30.sp, 640, 128f)
                }
                Spacer(Modifier.weight(0.25f))
            }
            Bento(Modifier.width(880.dp).fillMaxHeight())
        }
    }

    /** Two soft lights, and the same lights again as dots that grow where it is bright. */
    @Composable
    private fun Glow() = Canvas(Modifier.fillMaxSize()) {
        val lights = listOf(
            Triple(Offset(1240f, 60f), 640f, 1f),
            Triple(Offset(1900f, 620f), 560f, 0.8f),
            Triple(Offset(120f, 700f), 420f, 0.55f),
        )
        lights.forEach { (at, radius, power) ->
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFF8A5CFF).copy(alpha = 0.75f * power),
                    0.55f to Color(0xFF6A3DE8).copy(alpha = 0.3f * power),
                    1f to Color.Transparent, center = at, radius = radius,
                ),
                radius, at,
            )
        }
        val step = 15f
        var row = 0
        var y = step / 2
        while (y < size.height) {
            var x = if (row % 2 == 0) step / 2 else step
            while (x < size.width) {
                val light = lights.fold(0f) { best, (at, radius, power) ->
                    max(best, power * (1f - hypot(x - at.x, y - at.y) / radius).coerceAtLeast(0f))
                }
                if (light > 0.04f) drawCircle(Color(0xFFC9B2FF).copy(alpha = 0.10f + 0.34f * light), 1.2f + 4.2f * light, Offset(x, y))
                x += step
            }
            y += step * 0.87f
            row++
        }
    }

    @Composable
    private fun Bento(modifier: Modifier) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // The playlist being filled.
        Column(
            Modifier.width(322.dp).fillMaxHeight().clip(RoundedCornerShape(44.dp)).background(Violet).padding(30.dp),
        ) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Cat(212.dp, Color.White, Violet, MaterialShapes.Clover4Leaf.toShape())
            }
            Wave(Lilac, Modifier.fillMaxWidth().height(34.dp))
            Spacer(Modifier.height(18.dp))
            Label("Night drive", Color.White, 40.sp, 850, 106f)
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Label("Next one goes here", Color.White, 19.sp, 560)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().weight(1.22f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(44.dp)).background(Lilac),
                    contentAlignment = Alignment.Center,
                ) { Label("2.1", Night, 190.sp, 900, 112f) }
                Column(
                    Modifier.width(176.dp).fillMaxHeight().clip(RoundedCornerShape(88.dp)).background(Amber).padding(vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.size(124.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(AmberInk), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Sync, null, tint = Amber, modifier = Modifier.size(66.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Label("In step", AmberInk, 29.sp, 850, 112f)
                        Label("with your phone", AmberInk, 17.sp, 560)
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
            // Memory through a long session: flat, where it used to climb.
            Row(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(44.dp)).background(Night).padding(horizontal = 32.dp, vertical = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Box(Modifier.size(68.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(Violet), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Memory, null, tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    Column {
                        Label("Leak fixed", Color.White, 36.sp, 850, 112f)
                        Label("Hours in, still light", Lilac, 21.sp, 480)
                    }
                }
                Spacer(Modifier.width(22.dp))
                Canvas(Modifier.weight(1f).fillMaxHeight()) {
                    val before = listOf(0.30f, 0.38f, 0.49f, 0.62f, 0.78f, 1f)
                    val gap = 10f
                    val w = (size.width - gap * (before.size - 1)) / before.size
                    before.forEachIndexed { i, high ->
                        val x = i * (w + gap)
                        val corner = androidx.compose.ui.geometry.CornerRadius(15f)
                        drawRoundRect(Violet.copy(alpha = 0.34f), Offset(x, size.height * (1 - high)), Size(w, size.height * high), corner)
                        val now = 0.29f + if (i % 2 == 0) 0f else 0.02f
                        drawRoundRect(Lilac, Offset(x, size.height * (1 - now)), Size(w, size.height * now), corner)
                    }
                }
            }
        }
    }

    @Composable
    private fun Cat(size: Dp, back: Color, tint: Color, shape: Shape) =
        Box(Modifier.size(size).clip(shape).background(back), contentAlignment = Alignment.Center) {
            Image(appPainterResource("drawable/ic_kittytune_logo.xml"), null, Modifier.size(size * 0.62f), colorFilter = ColorFilter.tint(tint))
        }

    @Composable
    private fun Wave(color: Color, modifier: Modifier) = Canvas(modifier) {
        val path = Path()
        var x = 0f
        while (x <= size.width) {
            val y = size.height / 2 + sin(x / size.width * 2 * PI * 6).toFloat() * size.height * 0.3f
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 2f
        }
        drawPath(path, color, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    @Composable
    private fun Label(text: String, color: Color, size: TextUnit, weight: Int, width: Float = 100f) =
        Text(text, color = color, style = TextStyle(fontFamily = KittyTuneArt.flex(weight, width), fontSize = size), maxLines = 1, softWrap = false)
}
