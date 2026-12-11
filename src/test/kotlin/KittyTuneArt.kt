import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.common.appPainterResource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.scheme.DynamicScheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Shared pieces of the rendered KittyTune artwork (release banner, README board). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)
internal object KittyTuneArt {

    /** Renders [content] with the MaterialKolor Vibrant dark scheme of [seedArgb] and writes it as a PNG. */
    fun renderPng(width: Int, height: Int, seedArgb: Long, out: String, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            val scheme = rememberDynamicColorScheme(
                seedColor = Color(seedArgb), isDark = true, isAmoled = false,
                style = PaletteStyle.Vibrant, specVersion = ColorSpec.SpecVersion.SPEC_2025,
                platform = DynamicScheme.Platform.PHONE,
            )
            MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), content = content)
        }
        try {
            scene.render().use { image ->
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use {
                    File(out).apply { parentFile.mkdirs() }.writeBytes(it.bytes)
                }
            }
        } finally {
            scene.close()
        }
    }

    private val fontBytes by lazy { File("src/main/resources/fonts/kittytune_flex.ttf").readBytes() }

    /** KittyTune Flex at an exact point of its variable axes, always rounded. */
    fun flex(wght: Int, wdth: Float = 100f): FontFamily = FontFamily(
        Font(
            identity = "BannerFlex-$wght-$wdth",
            data = fontBytes,
            weight = FontWeight.Normal,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(wght),
                FontVariation.width(wdth),
                FontVariation.Setting("ROND", 100f),
            ),
        )
    )

    /** Ring badge: [ring] running around a thick primary ring, the cat and three dots inside. */
    @Composable
    fun RingBadge(size: Dp, ring: String) {
        val cs = MaterialTheme.colorScheme
        val measurer = rememberTextMeasurer()
        val ringFamily = flex(860, 112f)
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val outer = this.size.minDimension / 2
                drawCircle(cs.surfaceContainerHigh, outer)            // halo
                val ringOuter = outer * 0.86f
                val ringWidth = outer * 0.25f
                drawCircle(cs.primary, ringOuter)                      // ring
                drawCircle(cs.surfaceContainerLow, ringOuter - ringWidth)

                // Text around the ring, starting at the top-left like a stamp.
                val style = TextStyle(fontFamily = ringFamily, fontSize = (size.value * 0.112f).sp, color = cs.onPrimary)
                val layouts = ring.map { measurer.measure(it.toString(), style) }
                val radius = ringOuter - ringWidth / 2
                val circumference = (2 * PI * radius).toFloat()
                val natural = layouts.sumOf { it.size.width.toDouble() }.toFloat()
                val gap = (circumference - natural) / ring.length
                var along = 0f
                val start = (-PI * 0.95).toFloat()
                layouts.forEach { l ->
                    val w = l.size.width.toFloat()
                    val angle = start + (along + w / 2) / radius
                    val px = center.x + radius * cos(angle)
                    val py = center.y + radius * sin(angle)
                    rotate(Math.toDegrees(angle.toDouble()).toFloat() + 90f, Offset(px, py)) {
                        drawText(l, topLeft = Offset(px - w / 2, py - l.size.height / 2f))
                    }
                    along += w + gap
                }

                // Three dots, bottom-left inside the ring, like a little equaliser trail.
                val inner = ringOuter - ringWidth
                listOf(0.20f to 0.15f, 0.12f to 0.42f, 0.075f to 0.64f).forEach { (r, t) ->
                    val a = (PI * (0.62 + t * 0.34)).toFloat()
                    val d = inner * 0.70f
                    drawCircle(cs.primary, inner * r * 0.55f, Offset(center.x + d * cos(a), center.y + d * sin(a)))
                }
            }
            Image(
                painter = appPainterResource("drawable/ic_kittytune_logo.xml"),
                contentDescription = null,
                modifier = Modifier.size(size * 0.36f).offset(x = size * 0.03f, y = -size * 0.02f),
                colorFilter = ColorFilter.tint(cs.primary),
            )
        }
    }

    /** Contour lines of a smooth pseudo-random height field (marching squares). */
    @Composable
    fun Topography(color: Color) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 6f
            val cols = (size.width / step).toInt() + 2
            val rows = (size.height / step).toInt() + 2
            val field = Array(rows) { j ->
                FloatArray(cols) { i -> height(i * step, j * step) }
            }
            val levels = (-20..20).map { it * 0.15f }
            val path = Path()
            for (level in levels) {
                for (j in 0 until rows - 1) for (i in 0 until cols - 1) {
                    val a = field[j][i]; val b = field[j][i + 1]
                    val c = field[j + 1][i + 1]; val d = field[j + 1][i]
                    var idx = 0
                    if (a > level) idx = idx or 1
                    if (b > level) idx = idx or 2
                    if (c > level) idx = idx or 4
                    if (d > level) idx = idx or 8
                    if (idx == 0 || idx == 15) continue
                    val x = i * step; val y = j * step
                    fun lerp(p: Float, q: Float) = ((level - p) / (q - p)).coerceIn(0f, 1f)
                    val top = Offset(x + step * lerp(a, b), y)
                    val right = Offset(x + step, y + step * lerp(b, c))
                    val bottom = Offset(x + step * lerp(d, c), y + step)
                    val left = Offset(x, y + step * lerp(a, d))
                    fun seg(p: Offset, q: Offset) { path.moveTo(p.x, p.y); path.lineTo(q.x, q.y) }
                    when (idx) {
                        1, 14 -> seg(left, top)
                        2, 13 -> seg(top, right)
                        3, 12 -> seg(left, right)
                        4, 11 -> seg(right, bottom)
                        6, 9 -> seg(top, bottom)
                        7, 8 -> seg(left, bottom)
                        5 -> { seg(left, top); seg(right, bottom) }
                        10 -> { seg(top, right); seg(left, bottom) }
                    }
                }
            }
            drawPath(path, color, style = Stroke(width = 2.2f))
        }
    }

    /** Sum of rotated sine octaves with a little domain warp: smooth, organic, deterministic. */
    private fun height(x: Float, y: Float): Float {
        var v = 0f
        var amp = 1f
        var freq = 0.0016f
        val angles = floatArrayOf(0.3f, 1.4f, 2.2f, 3.1f, 4.0f, 5.3f)
        for (o in 0 until 5) {
            val a = angles[o]; val b = angles[(o + 2) % angles.size]
            val u = x * cos(a) - y * sin(a); val w = x * sin(b) + y * cos(b)
            v += amp * (sin(u * freq + o * 1.7f) * cos(w * freq * 1.3f + o * 0.9f))
            v += amp * 0.6f * sin((u + 140f * sin(w * freq * 0.7f)) * freq * 1.6f)
            amp *= 0.55f
            freq *= 1.9f
        }
        return v
    }
}
