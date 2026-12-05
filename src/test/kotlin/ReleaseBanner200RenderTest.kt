import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.common.appPainterResource
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.scheme.DynamicScheme
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * KittyTune 2.0.0 release banner: Compose Multiplatform, Material 3 Expressive and a MaterialKolor
 * Vibrant dark scheme. Topographic contour background, ring badge and an extra-wide wordmark.
 *
 * Run: ./gradlew :test --tests ReleaseBanner200RenderTest  → build/previews/banner-2.0.0.png
 * Compare seeds: BANNER_SEEDS=1 ./gradlew :test --tests ReleaseBanner200RenderTest --rerun
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)
class ReleaseBanner200RenderTest {

    private companion object {
        const val BANNER_SEED = 0xFF6A3DE8
        const val W = 1920
        const val H = 640
    }

    private val fontBytes by lazy { File("src/main/resources/fonts/kittytune_flex.ttf").readBytes() }

    /** KittyTune Flex at an exact point of its variable axes, always rounded. */
    private fun flex(wght: Int, wdth: Float = 100f): FontFamily = FontFamily(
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

    @Test
    fun renderReleaseBanner() = render(BANNER_SEED, "build/previews/banner-2.0.0.png")

    @Test
    fun renderSeedVariants() {
        if (System.getenv("BANNER_SEEDS") != "1") return
        listOf(0xFF6A3DE8, 0xFF1565C0, 0xFF00897B, 0xFFE91E63, 0xFFFF5A36)
            .forEach { render(it, "build/previews/banner-seeds/%08X.png".format(it)) }
    }

    private fun render(seedArgb: Long, out: String) {
        val scene = ImageComposeScene(width = W, height = H, density = Density(1f)) {
            val scheme = rememberDynamicColorScheme(
                seedColor = Color(seedArgb), isDark = true, isAmoled = false,
                style = PaletteStyle.Vibrant, specVersion = ColorSpec.SpecVersion.SPEC_2025,
                platform = DynamicScheme.Platform.PHONE,
            )
            MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
                Banner()
            }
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

    @Composable
    private fun Banner() {
        val cs = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(cs.surface),
            contentAlignment = Alignment.Center,
        ) {
            Topography(cs.outline.copy(alpha = 0.42f))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingBadge(206.dp)
                    Spacer(Modifier.width(34.dp))
                    Text(
                        "kittytune 2.0",
                        color = cs.primary,
                        style = TextStyle(
                            fontFamily = flex(800, 151f),
                            fontSize = 132.sp,
                            letterSpacing = (-2).sp,
                        ),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    buildAnnotatedString {
                        val light = SpanStyle(fontFamily = flex(380, 100f), color = cs.onSurface.copy(alpha = 0.9f))
                        val accent = SpanStyle(fontFamily = flex(720, 151f), color = cs.primary)
                        val strong = SpanStyle(fontFamily = flex(800, 120f), color = cs.onSurface)
                        withStyle(light) { append("Rebuilt ") }
                        withStyle(accent) { append("100% native") }
                        withStyle(light) { append(" for ") }
                        withStyle(strong) { append("Windows, macOS & Linux") }
                    },
                    fontSize = 42.sp,
                )
                Spacer(Modifier.height(34.dp))
                SpecStrip()
            }
        }
    }

    private data class Spec(val title: String, val caption: String, val icon: ImageVector, val shape: RoundedPolygon, val struck: Boolean = false)

    /** What going native changed, as one connected strip of cards (big outer corners, tight inner ones). */
    @Composable
    private fun SpecStrip() {
        val cs = MaterialTheme.colorScheme
        val specs = listOf(
            Spec("No Java", "No JVM, no AWT inside", Icons.Rounded.Coffee, MaterialShapes.Cookie9Sided, struck = true),
            Spec("−80% RAM", "~150 MB, down from ~1 GB", Icons.Rounded.Memory, MaterialShapes.Clover4Leaf),
            Spec("Instant start", "Opens in a blink", Icons.Rounded.Bolt, MaterialShapes.SoftBurst),
            Spec("Native Wayland", "First-class on Linux", Icons.Rounded.DesktopWindows, MaterialShapes.Cookie6Sided),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            specs.forEachIndexed { i, spec ->
                val outer = 40.dp; val inner = 12.dp
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) outer else inner, bottomStart = if (i == 0) outer else inner,
                    topEnd = if (i == specs.lastIndex) outer else inner, bottomEnd = if (i == specs.lastIndex) outer else inner,
                )
                Row(
                    Modifier
                        .width(412.dp).height(112.dp)
                        .clip(shape)
                        .background(cs.surfaceContainerHigh)
                        .padding(start = 18.dp, end = 22.dp, top = 18.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(76.dp).clip(spec.shape.toShape()).background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(spec.icon, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(38.dp))
                        if (spec.struck) {
                            Canvas(Modifier.size(44.dp)) {
                                val a = Offset(size.width * 0.08f, size.height * 0.08f)
                                val b = Offset(size.width * 0.92f, size.height * 0.92f)
                                drawLine(cs.primaryContainer, a, b, strokeWidth = 11f, cap = StrokeCap.Round)
                                drawLine(cs.onPrimaryContainer, a, b, strokeWidth = 5f, cap = StrokeCap.Round)
                            }
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(spec.title, color = cs.primary, style = TextStyle(fontFamily = flex(820, 112f), fontSize = 28.sp), maxLines = 1, softWrap = false)
                        Spacer(Modifier.height(2.dp))
                        Text(spec.caption, color = cs.onSurfaceVariant, style = TextStyle(fontFamily = flex(450), fontSize = 20.sp), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    /** Ring badge: text running around a thick primary ring, the cat and three dots inside. */
    @Composable
    private fun RingBadge(size: Dp) {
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
                val ring = "KITTYTUNE • 2.0 • KITTYTUNE • 2.0 • "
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
    private fun Topography(color: Color) {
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
