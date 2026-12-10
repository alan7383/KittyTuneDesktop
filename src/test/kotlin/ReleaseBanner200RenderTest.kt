import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Test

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

    @Test
    fun renderReleaseBanner() = render(BANNER_SEED, "build/previews/banner-2.0.0.png")

    @Test
    fun renderSeedVariants() {
        if (System.getenv("BANNER_SEEDS") != "1") return
        listOf(0xFF6A3DE8, 0xFF1565C0, 0xFF00897B, 0xFFE91E63, 0xFFFF5A36)
            .forEach { render(it, "build/previews/banner-seeds/%08X.png".format(it)) }
    }

    private fun render(seedArgb: Long, out: String) =
        KittyTuneArt.renderPng(W, H, seedArgb, out) { Banner() }

    @Composable
    private fun Banner() {
        val cs = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(cs.surface),
            contentAlignment = Alignment.Center,
        ) {
            KittyTuneArt.Topography(cs.outline.copy(alpha = 0.42f))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KittyTuneArt.RingBadge(206.dp, "KITTYTUNE • 2.0 • KITTYTUNE • 2.0 • ")
                    Spacer(Modifier.width(34.dp))
                    Text(
                        "kittytune 2.0",
                        color = cs.primary,
                        style = TextStyle(
                            fontFamily = KittyTuneArt.flex(800, 151f),
                            fontSize = 132.sp,
                            letterSpacing = (-2).sp,
                        ),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    buildAnnotatedString {
                        val light = SpanStyle(fontFamily = KittyTuneArt.flex(380, 100f), color = cs.onSurface.copy(alpha = 0.9f))
                        val accent = SpanStyle(fontFamily = KittyTuneArt.flex(720, 151f), color = cs.primary)
                        val strong = SpanStyle(fontFamily = KittyTuneArt.flex(800, 120f), color = cs.onSurface)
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
                        Text(spec.title, color = cs.primary, style = TextStyle(fontFamily = KittyTuneArt.flex(820, 112f), fontSize = 28.sp), maxLines = 1, softWrap = false)
                        Spacer(Modifier.height(2.dp))
                        Text(spec.caption, color = cs.onSurfaceVariant, style = TextStyle(fontFamily = KittyTuneArt.flex(450), fontSize = 20.sp), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
