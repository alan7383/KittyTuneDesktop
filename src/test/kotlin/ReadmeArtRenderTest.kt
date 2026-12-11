import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.audio.EqualizerAudioProcessor
import com.alananasss.kittytune.ui.pet.PetComposer
import com.alananasss.kittytune.ui.pet.PetIvy
import com.alananasss.kittytune.ui.pet.PetPattern
import com.alananasss.kittytune.ui.pet.PetSettings
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The README's illustrations, next to the memory board of [ReadmeMemoryBoardRenderTest]. The cats are the app's
 * own sprites, the EQ has its real bands and the reactions are Together's.
 *
 * Run: ./gradlew :test --tests "Readme*RenderTest"  → build/previews/readme-*.png
 * Then copy them to images/.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class ReadmeArtRenderTest {

    private companion object {
        const val VIOLET = 0xFF6A3DE8
        const val ORCHID = 0xFFC23DE8
        const val PINK = 0xFFE83D8A
        const val BLUE = 0xFF3D6BE8
    }

    /** No seasonal hat: the pictures must not depend on the day they are rendered. */
    private val plain = PetSettings(seasonal = false, holidays = false)
    private val ivy = PetIvy.apply(plain)

    private fun render(name: String, w: Int, h: Int, seed: Long, content: @Composable () -> Unit) =
        KittyTuneArt.renderPng(w, h, seed, "build/previews/readme-$name.png", content)

    private fun type(wght: Int, size: Int, wdth: Float = 100f) =
        TextStyle(fontFamily = KittyTuneArt.flex(wght, wdth), fontSize = size.sp)

    // ---------------------------------------------------------------- shared pieces

    @Composable
    private fun Board(title: String, pillX: Dp = 0.dp, top: Dp = 76.dp, content: @Composable BoxScope.() -> Unit) {
        val cs = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(48.dp)).background(cs.surface)) {
            KittyTuneArt.Topography(cs.outline.copy(alpha = 0.42f))
            Box(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = top, bottom = 40.dp), content = content)
            Box(
                Modifier.align(Alignment.TopCenter).offset(x = pillX, y = 32.dp)
                    .clip(CircleShape).background(cs.primary).padding(horizontal = 40.dp, vertical = 12.dp),
            ) { Text(title, color = cs.onPrimary, style = type(800, 46, 151f), maxLines = 1, softWrap = false) }
        }
    }

    @Composable
    private fun ShapeIcon(icon: ImageVector, shape: RoundedPolygon, size: Dp, container: Color, content: Color) {
        Box(Modifier.size(size).clip(shape.toShape()).background(container), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(size * 0.5f), tint = content)
        }
    }

    /** A pet sprite (46×32 pixels) at [scale] screen pixels per sprite pixel. */
    @Composable
    private fun Cat(frame: String, scale: Int, modifier: Modifier = Modifier, look: PetSettings = ivy) {
        Image(
            PetComposer.scene(frame, look, null, null), null,
            modifier.size((46 * scale).dp, (32 * scale).dp), filterQuality = FilterQuality.None,
        )
    }

    /** Empty pixel rows under the cat in [frame], so it can be put down on a surface. */
    private fun emptyRowsBelow(frame: String): Int {
        val pixels = PetComposer.cat(frame, ivy)
        return 31 - pixels.indices.last { pixels[it] ushr 24 != 0 } / 46
    }

    @Composable
    private fun Reaction(name: String, size: Dp, modifier: Modifier = Modifier) {
        Picture("src/main/resources/together/reactions/$name.png", modifier.size(size))
    }

    @Composable
    private fun Picture(path: String, modifier: Modifier) {
        val bitmap = org.jetbrains.skia.Image.makeFromEncoded(File(path).readBytes()).toComposeImageBitmap()
        Image(bitmap, null, modifier, filterQuality = FilterQuality.High)
    }

    @Composable
    private fun Wave(color: Color, modifier: Modifier, amplitude: Float, length: Float, stroke: Float) {
        Canvas(modifier) {
            val path = Path()
            var x = stroke
            while (x <= size.width - stroke) {
                val y = size.height / 2 + amplitude * sin(x / length * 2 * PI).toFloat()
                if (x == stroke) path.moveTo(x, y) else path.lineTo(x, y)
                x += 2f
            }
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }

    // ---------------------------------------------------------------- audio fx

    private class Fx(val name: String, val icon: ImageVector, val shape: RoundedPolygon, val on: Boolean = false, val danger: Boolean = false)

    private val effects = listOf(
        Fx("Bass Boost", Icons.Rounded.Bolt, MaterialShapes.SoftBurst, on = true),
        Fx("8D Audio", Icons.Rounded.SurroundSound, MaterialShapes.Clover4Leaf),
        Fx("Vinyl Lo-Fi", Icons.Rounded.Album, MaterialShapes.Cookie12Sided),
        Fx("Underwater", Icons.Rounded.WaterDrop, MaterialShapes.Pill),
        Fx("Night Drive", Icons.Rounded.DirectionsCar, MaterialShapes.Cookie4Sided),
        Fx("Reverb", Icons.Rounded.BlurOn, MaterialShapes.Cookie9Sided, on = true),
        Fx("Empty Mall", Icons.Rounded.Storefront, MaterialShapes.Cookie6Sided),
        Fx("8-Bit Retro", Icons.Rounded.SportsEsports, MaterialShapes.Gem),
        Fx("Earrape", Icons.AutoMirrored.Rounded.VolumeUp, MaterialShapes.Burst, danger = true),
    )

    @Test
    fun fx() = render("fx", 1920, 1040, VIOLET) {
        Board("Play with the sound", top = 136.dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SpeedCard(Modifier.width(700.dp).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    effects.chunked(3).forEachIndexed { row, tiles ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            tiles.forEachIndexed { col, fx ->
                                FxTile(fx, Modifier.weight(1f).fillMaxHeight(), topEnd = if (row == 0 && col == 2) 56.dp else 16.dp)
                            }
                        }
                    }
                    val cs = MaterialTheme.colorScheme
                    Row(
                        Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 16.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShapeIcon(Icons.Rounded.SaveAlt, MaterialShapes.Cookie9Sided, 88.dp, cs.primary, cs.onPrimary)
                        Spacer(Modifier.width(24.dp))
                        Column {
                            Text("Export your version", color = cs.onSurface, style = type(820, 40, 110f))
                            Text("MP3, FLAC, or WAV, effects included", color = cs.onSurfaceVariant, style = type(480, 30))
                        }
                    }
                }
            }
        }
    }

    /** The app's speed control: one slider from 0.5× to 2×, and a Pitch button that lets the key follow. */
    @Composable
    private fun SpeedCard(modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        val on = cs.onPrimaryContainer
        val speed = 0.85f
        Column(modifier.clip(RoundedCornerShape(56.dp, 16.dp, 16.dp, 56.dp)).background(cs.primaryContainer).padding(start = 48.dp, end = 48.dp, top = 56.dp, bottom = 48.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Speed", color = on, style = type(820, 58, 114f))
                Row(Modifier.clip(CircleShape).background(on).padding(horizontal = 30.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(38.dp), tint = cs.primaryContainer)
                    Spacer(Modifier.width(10.dp))
                    Text("Pitch", color = cs.primaryContainer, style = type(760, 38, 108f))
                }
            }
            Spacer(Modifier.weight(1f))
            Text("0.85×", color = on, style = type(900, 236, 84f).copy(lineHeight = 220.sp, letterSpacing = (-4).sp), maxLines = 1, softWrap = false)
            Spacer(Modifier.height(34.dp))
            Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                val x = size.width * (speed - 0.5f) / 1.5f
                val mid = size.height / 2
                val path = Path().apply {
                    moveTo(9f, mid)
                    var px = 9f
                    while (px < x - 24f) { px += 2f; lineTo(px, mid + 16f * sin((px - 9f) / 78f * 2 * PI).toFloat()) }
                }
                drawPath(path, on, style = Stroke(16f, cap = StrokeCap.Round))
                drawLine(on.copy(alpha = 0.22f), Offset(x + 26f, mid), Offset(size.width - 9f, mid), 16f, StrokeCap.Round)
                drawLine(on, Offset(x, mid - 44f), Offset(x, mid + 44f), 14f, StrokeCap.Round)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("0.5×", color = on, style = type(640, 32)); Text("2×", color = on, style = type(640, 32))
            }
            Spacer(Modifier.weight(1f))
            Text("Pitch can follow,\nor stay put", color = on, style = type(780, 48, 110f).copy(lineHeight = 58.sp))
        }
    }

    @Composable
    private fun FxTile(fx: Fx, modifier: Modifier, topEnd: Dp) {
        val cs = MaterialTheme.colorScheme
        val tile = when { fx.danger -> cs.errorContainer; fx.on -> cs.primary; else -> cs.surfaceContainerHigh }
        val badge = when { fx.danger -> cs.onErrorContainer; fx.on -> cs.onPrimary; else -> cs.primaryContainer }
        Column(
            modifier.clip(RoundedCornerShape(16.dp, topEnd, 16.dp, 16.dp)).background(tile).padding(26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ShapeIcon(fx.icon, fx.shape, 92.dp, badge, if (fx.on || fx.danger) tile else cs.onPrimaryContainer)
            Text(fx.name, color = if (fx.on || fx.danger) badge else cs.onSurface, style = type(780, 40, 104f), maxLines = 1, softWrap = false)
        }
    }

    // ---------------------------------------------------------------- arcade

    @Test
    fun arcade() = render("arcade", 1920, 860, BLUE) {
        val cs = MaterialTheme.colorScheme
        Board("Arcade", pillX = (-327).dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(56.dp, 16.dp, 16.dp, 56.dp)).background(cs.surfaceContainerHigh)) {
                    Column(Modifier.padding(start = 44.dp, top = 48.dp)) {
                        Text("Lyric Run", color = cs.onSurface, style = type(860, 66, 118f))
                        Text("Run on the lyrics of the song that's playing", color = cs.onSurfaceVariant, style = type(480, 33))
                    }
                    listOf(640 to 330, 800 to 270, 960 to 330).forEach { (x, y) ->
                        Icon(Icons.Rounded.Star, null, Modifier.offset(x.dp, y.dp).size(68.dp), tint = cs.primary)
                    }
                    Cat("trot_2", 8, Modifier.offset(250.dp, (516 - 256 + 8 * emptyRowsBelow("trot_2")).dp), look = plain)
                    Row(Modifier.offset((-30).dp, 516.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Word("little", true); Word("paws", true); Word("jump", true)
                    }
                    Row(Modifier.offset(690.dp, 610.dp).wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Word("mind", false); Word("the", false); Word("gap", false)
                    }
                }
                Column(Modifier.width(640.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val games = listOf(
                        "Snake" to listOf("#####", "....#", "###.#", "#...#", "#####"),
                        "Kitty Blocks" to listOf("##...", "##.#.", "...##", ".#..#", "###.."),
                        "Kitty Stack" to listOf("..#..", ".###.", ".....", "#.###", "#####"),
                        "Minesweeper" to listOf("..#..", ".###.", "#####", ".###.", "..#.."),
                        "Ball Blast" to listOf("#####", "##.##", ".....", "..#..", ".###."),
                        "2048" to listOf("##.##", "##.##", ".....", "##.##", "##.##"),
                    )
                    games.chunked(2).forEachIndexed { row, pair ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            pair.forEachIndexed { col, (name, art) ->
                                val bright = (row + col) % 2 == 0
                                GameTile(
                                    name, art, bright, Modifier.weight(1f).fillMaxHeight(),
                                    RoundedCornerShape(16.dp, if (row == 0 && col == 1) 56.dp else 16.dp, if (row == 2 && col == 1) 56.dp else 16.dp, 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Word(text: String, sung: Boolean) {
        val cs = MaterialTheme.colorScheme
        Box(Modifier.height(92.dp).clip(RoundedCornerShape(30.dp)).background(if (sung) cs.primary else cs.surfaceContainerLow).padding(horizontal = 34.dp), contentAlignment = Alignment.Center) {
            Text(text, color = if (sung) cs.onPrimary else cs.onSurface, style = type(820, 48, 108f), maxLines = 1, softWrap = false)
        }
    }

    @Composable
    private fun GameTile(name: String, art: List<String>, bright: Boolean, modifier: Modifier, shape: RoundedCornerShape) {
        val cs = MaterialTheme.colorScheme
        val ink = if (bright) cs.onPrimaryContainer else cs.primary
        Column(modifier.clip(shape).background(if (bright) cs.primaryContainer else cs.surfaceContainerHigh).padding(26.dp), Arrangement.SpaceBetween) {
            Canvas(Modifier.size(116.dp)) {
                val cell = size.width / 5
                art.forEachIndexed { y, line ->
                    line.forEachIndexed { x, c ->
                        if (c == '#') drawRoundRect(ink, Offset(x * cell + 1.5f, y * cell + 1.5f), androidx.compose.ui.geometry.Size(cell - 3f, cell - 3f), androidx.compose.ui.geometry.CornerRadius(6f))
                    }
                }
            }
            Text(name, color = if (bright) cs.onPrimaryContainer else cs.onSurface, style = type(800, 35, 98f), maxLines = 1, softWrap = false)
        }
    }

    // ---------------------------------------------------------------- discover

    @Test
    fun discover() = render("discover", 940, 1000, ORCHID) {
        val cs = MaterialTheme.colorScheme
        Board("Find new music") {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(56.dp, 56.dp, 16.dp, 16.dp)).background(cs.surfaceContainerHigh).padding(start = 40.dp, end = 40.dp, top = 56.dp, bottom = 38.dp)) {
                    Text("My Wave", color = cs.onSurface, style = type(860, 70, 118f))
                    Text("Endless music that learns from your likes", color = cs.onSurfaceVariant, style = type(480, 32), maxLines = 1, softWrap = false)
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        listOf(0.25f, 0.5f, 1f).forEachIndexed { i, alpha ->
                            Wave(cs.primary.copy(alpha = alpha), Modifier.fillMaxSize().offset(y = ((i - 1) * 34).dp), 26f, 190f + i * 46f, 13f)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        listOf("Mixed", "Favourites", "Discover", "Popular").forEachIndexed { i, mode ->
                            val on = i == 2
                            Box(Modifier.clip(CircleShape).background(cs.primary.copy(alpha = if (on) 1f else 0.16f)).padding(horizontal = 24.dp, vertical = 14.dp)) {
                                Text(mode, color = if (on) cs.onPrimary else cs.onSurface, style = type(720, 32, 96f), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().height(290.dp).clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 56.dp)).background(cs.primaryContainer).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("What's this song?", color = cs.onPrimaryContainer, style = type(860, 52, 106f), maxLines = 1, softWrap = false)
                        Spacer(Modifier.height(6.dp))
                        Text("ShazamKit listens to the room\nor to your other apps", color = cs.onPrimaryContainer, style = type(540, 32).copy(lineHeight = 42.sp))
                    }
                    Box(contentAlignment = Alignment.Center) {
                        Box(Modifier.size(216.dp).clip(MaterialShapes.SoftBurst.toShape()).background(cs.onPrimaryContainer.copy(alpha = 0.18f)))
                        ShapeIcon(Icons.Rounded.Mic, MaterialShapes.Cookie9Sided, 142.dp, cs.onPrimaryContainer, cs.primaryContainer)
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- stats

    @Test
    fun stats() = render("stats", 940, 1000, VIOLET) {
        val cs = MaterialTheme.colorScheme
        Board("Look back") {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(56.dp, 56.dp, 16.dp, 16.dp)).background(cs.surfaceContainerHigh).padding(start = 40.dp, end = 40.dp, top = 52.dp, bottom = 26.dp)) {
                    Text("Listening stats", color = cs.onSurface, style = type(860, 56, 112f))
                    Text("Your week, your artists, your hours", color = cs.onSurfaceVariant, style = type(480, 32))
                    Spacer(Modifier.height(26.dp))
                    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.SpaceBetween, Alignment.Bottom) {
                        listOf("M" to .45f, "T" to .72f, "W" to .3f, "T" to .86f, "F" to .6f, "S" to 1f, "S" to .78f).forEach { (day, level) ->
                            Column(Modifier.width(96.dp).fillMaxHeight(), Arrangement.Bottom, Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                                    Box(Modifier.fillMaxWidth().fillMaxHeight(level).background(if (level == 1f) cs.primary else cs.primary.copy(alpha = 0.4f), RoundedCornerShape(24.dp)))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(day, color = cs.onSurfaceVariant, style = type(700, 30))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().height(330.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1.25f).fillMaxHeight().clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 56.dp)).background(cs.primaryContainer).padding(34.dp)) {
                        Text("Music Passport", color = cs.onPrimaryContainer, style = type(840, 44, 104f), maxLines = 1, softWrap = false)
                        Text("Your history on a card", color = cs.onPrimaryContainer, style = type(540, 31), maxLines = 1, softWrap = false)
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(130.dp).clip(RoundedCornerShape(28.dp)).background(cs.onPrimaryContainer), contentAlignment = Alignment.Center) { Cat("idle_happy", 3) }
                            Spacer(Modifier.width(20.dp))
                            KittyTuneArt.RingBadge(130.dp, "NIGHT VOYAGER • NIGHT VOYAGER • ")
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 16.dp)).background(cs.primary).padding(34.dp)) {
                        Text("Wrapped", color = cs.onPrimary, style = type(840, 44, 112f), maxLines = 1, softWrap = false)
                        Text("Your year in music", color = cs.onPrimary, style = type(540, 31, 88f), maxLines = 1, softWrap = false)
                        Spacer(Modifier.weight(1f))
                        Text("2026", color = cs.onPrimary, style = type(900, 122, 76f).copy(lineHeight = 120.sp), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- style

    @Test
    fun style() = render("style", 1920, 950, PINK) {
        val cs = MaterialTheme.colorScheme
        Board("Make it yours") {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // The app's ready-made themes, each with its own seed and palette style.
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val themes = listOf("Ocean" to 0xFF1565C0, "Forest" to 0xFF2E7D32, "Sunset" to 0xFFE64A19, "Rose" to 0xFFD81B60, "Lavender" to 0xFF7E57C2, "Mint" to 0xFF00A884)
                    themes.forEachIndexed { i, (name, seed) ->
                        val scheme = rememberDynamicColorScheme(seedColor = Color(seed), isDark = true, isAmoled = false, style = PaletteStyle.TonalSpot)
                        MaterialTheme(colorScheme = scheme) {
                            ThemeCard(name, Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(if (i == 0) 56.dp else 16.dp, if (i == 5) 56.dp else 16.dp, 16.dp, 16.dp))
                        }
                    }
                }
                // The same pink through the app's colour styles.
                Row(
                    Modifier.fillMaxWidth().height(216.dp).clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerHigh).padding(start = 44.dp, end = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("More in the app", color = cs.onSurface, style = type(860, 54, 112f), maxLines = 1, softWrap = false)
                        Text("One color, lots of styles", color = cs.onSurfaceVariant, style = type(480, 32), maxLines = 1, softWrap = false)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            listOf("Vibrant" to PaletteStyle.Vibrant, "Expressive" to PaletteStyle.Expressive, "Rainbow" to PaletteStyle.Rainbow),
                            listOf("Fruit Salad" to PaletteStyle.FruitSalad, "Fidelity" to PaletteStyle.Fidelity, "Monochrome" to PaletteStyle.Monochrome),
                        ).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { (name, style) -> StyleChip(name, style) } }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(232.dp).clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 56.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("App icons", color = cs.onSurface, style = type(860, 54, 112f))
                        Text("These ones are drawn by shiro", color = cs.onSurfaceVariant, style = type(480, 32), maxLines = 1, softWrap = false)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf("headphones", "cap_purple", "cozy_nap", "cool_cat", "kt_logo", "cap_red", "musical_dream", "pastel_cat").forEach {
                            Picture("src/main/resources/icons/variants/shiro_$it.png", Modifier.size(142.dp).clip(RoundedCornerShape(34.dp)))
                        }
                    }
                }
            }
        }
    }

    /** A colour style of the app: its container colour behind the name, its three accents as dots. */
    @Composable
    private fun StyleChip(name: String, style: PaletteStyle) {
        val scheme = rememberDynamicColorScheme(
            seedColor = Color(PINK), isDark = true, isAmoled = false, style = style,
            specVersion = com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025,
        )
        Row(
            Modifier.size(400.dp, 84.dp).clip(CircleShape).background(scheme.primaryContainer).padding(start = 30.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), color = scheme.onPrimaryContainer, style = type(780, 34, 84f), maxLines = 1, softWrap = false)
            Row(Modifier.clip(CircleShape).background(scheme.surfaceContainerLow).padding(9.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(scheme.primary, scheme.secondary, scheme.tertiary).forEach { Box(Modifier.size(30.dp).clip(CircleShape).background(it)) }
            }
        }
    }

    @Composable
    private fun ThemeCard(name: String, modifier: Modifier, shape: RoundedCornerShape) {
        val cs = MaterialTheme.colorScheme
        Column(modifier.clip(shape).background(cs.surfaceContainerHigh).padding(start = 28.dp, end = 28.dp, top = 52.dp, bottom = 28.dp)) {
            Text(name, color = cs.onSurface, style = type(800, 42, 106f), maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            Wave(cs.primary, Modifier.fillMaxWidth().height(50.dp), 11f, 62f, 10f)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(26.dp)).background(cs.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Pause, null, Modifier.size(44.dp), tint = cs.onPrimary)
                }
                Box(Modifier.size(84.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SkipNext, null, Modifier.size(44.dp), tint = cs.onSecondaryContainer)
                }
            }
        }
    }

    // ---------------------------------------------------------------- sound

    @Test
    fun sound() = render("sound", 1920, 900, ORCHID) {
        Board("Tune it your way", pillX = (-317).dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                EqCard(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(620.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    AutomixCard(Modifier.fillMaxWidth().weight(1.25f))
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        DialCard("FLAC", "Lossless", Icons.Rounded.GraphicEq, MaterialShapes.Clover4Leaf, Modifier.weight(1f).fillMaxHeight(), 16.dp, 16.dp)
                        DialCard("8000+", "AutoEQ", Icons.Rounded.Headphones, MaterialShapes.SoftBurst, Modifier.weight(1f).fillMaxHeight(), 16.dp, 56.dp)
                    }
                }
            }
        }
    }

    @Composable
    private fun EqCard(modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        val bands = EqualizerAudioProcessor.BAND_FREQUENCIES
        val levels = floatArrayOf(.80f, .86f, .78f, .66f, .54f, .44f, .40f, .46f, .56f, .62f, .58f, .64f, .74f, .80f, .72f, .60f)
        Column(modifier.clip(RoundedCornerShape(56.dp)).background(cs.surfaceContainerHigh).padding(start = 40.dp, end = 40.dp, top = 56.dp, bottom = 30.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(Icons.Rounded.Equalizer, MaterialShapes.Cookie9Sided, 104.dp, cs.primaryContainer, cs.onPrimaryContainer)
                Spacer(Modifier.width(26.dp))
                Column {
                    Text("16-band EQ", color = cs.onSurface, style = type(820, 52, 112f))
                    Text("From 32 Hz to 20 kHz", color = cs.onSurfaceVariant, style = type(480, 32))
                }
            }
            Spacer(Modifier.height(34.dp))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                bands.forEachIndexed { i, hz ->
                    Column(Modifier.width(62.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(42.dp).weight(1f).clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerLow), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(levels[i]).background(cs.primary, RoundedCornerShape(16.dp)))
                        }
                        Spacer(Modifier.height(12.dp))
                        val label = if (hz < 1000) hz.toInt().toString() else (hz / 1000).let { if (it % 1f == 0f) "${it.toInt()}k" else "${"%.2f".format(java.util.Locale.ROOT, it).trimEnd('0')}k" }
                        Text(label, color = cs.onSurfaceVariant, style = type(600, 25, 78f), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    @Composable
    private fun AutomixCard(modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        Column(modifier.clip(RoundedCornerShape(16.dp, 56.dp, 16.dp, 16.dp)).background(cs.primaryContainer).padding(start = 40.dp, end = 40.dp, top = 52.dp, bottom = 34.dp)) {
            Text("DJ Automix", color = cs.onPrimaryContainer, style = type(860, 58, 118f))
            Text("One track slides into the next, on beat", color = cs.onPrimaryContainer, style = type(540, 30), maxLines = 1, softWrap = false)
            Spacer(Modifier.height(20.dp))
            // Outgoing track fading down, incoming one fading up.
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                val n = 34
                val slot = size.width / n
                for (i in 0 until n) {
                    val t = i / (n - 1f)
                    val fade = ((t - 0.3f) / 0.4f).coerceIn(0f, 1f)
                    val beat = 0.55f + 0.45f * kotlin.math.abs(sin(i * 1.15f + cos(i * 0.6f)))
                    val x = slot * (i + 0.5f)
                    val mid = size.height / 2
                    val up = (mid - 14f) * beat * (1f - fade)
                    val down = (mid - 14f) * beat * fade
                    if (up > 3f) drawLine(cs.onPrimaryContainer, Offset(x, mid - 8f), Offset(x, mid - 8f - up), slot * 0.5f, StrokeCap.Round)
                    if (down > 3f) drawLine(cs.onPrimaryContainer.copy(alpha = 0.55f), Offset(x, mid + 8f), Offset(x, mid + 8f + down), slot * 0.5f, StrokeCap.Round)
                }
            }
        }
    }

    @Composable
    private fun DialCard(value: String, label: String, icon: ImageVector, shape: RoundedPolygon, modifier: Modifier, bottomStart: Dp, bottomEnd: Dp) {
        val cs = MaterialTheme.colorScheme
        Column(modifier.clip(RoundedCornerShape(16.dp, 16.dp, bottomEnd, bottomStart)).background(cs.surfaceContainerHigh).padding(32.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(icon, shape, 72.dp, cs.primary, cs.onPrimary)
                Spacer(Modifier.width(14.dp))
                Text(label, color = cs.onSurface, style = type(760, 36, 100f), maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.weight(1f))
            Text(value, color = cs.onSurface, style = type(860, 84, 70f), maxLines = 1, softWrap = false)
        }
    }

    // ---------------------------------------------------------------- lyrics

    @Test
    fun lyrics() = render("lyrics", 940, 1000, PINK) {
        val cs = MaterialTheme.colorScheme
        Board("Sing along") {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(56.dp, 56.dp, 16.dp, 16.dp)).background(cs.surfaceContainerHigh)
                        .padding(start = 44.dp, end = 30.dp, top = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    // Our own words, on purpose: no real song is quoted here.
                    Text("soft paws on the keys", color = cs.onSurface.copy(alpha = 0.32f), style = type(780, 56, 108f), maxLines = 1, softWrap = false)
                    val swept = Brush.horizontalGradient(0f to cs.primary, 0.60f to cs.primary, 0.68f to cs.onSurface.copy(alpha = 0.4f), 1f to cs.onSurface.copy(alpha = 0.4f))
                    Text("humming all night", style = type(880, 74, 110f).copy(brush = swept), maxLines = 1, softWrap = false)
                    Text("till the sun comes up", color = cs.onSurface.copy(alpha = 0.32f), style = type(780, 56, 108f), maxLines = 1, softWrap = false)
                    Text("and we play it again", color = cs.onSurface.copy(alpha = 0.16f), style = type(780, 56, 108f), maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 56.dp)).background(cs.primaryContainer)) {
                    Column(Modifier.fillMaxSize().padding(40.dp)) {
                        Text("Karaoke", color = cs.onPrimaryContainer, style = type(860, 58, 118f))
                        Text("Vocals down, you up", color = cs.onPrimaryContainer, style = type(540, 32))
                        Spacer(Modifier.weight(1f))
                        Level(Icons.Rounded.Mic, 0.12f)
                        Spacer(Modifier.height(14.dp))
                        Level(Icons.Rounded.MusicNote, 0.92f)
                    }
                    Cat("hum_1", 6, Modifier.align(Alignment.TopEnd).padding(end = 20.dp).offset(y = 6.dp))
                }
            }
        }
    }

    @Composable
    private fun Level(icon: ImageVector, level: Float) {
        val on = MaterialTheme.colorScheme.onPrimaryContainer
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(44.dp), tint = on)
            Spacer(Modifier.width(18.dp))
            Box(Modifier.fillMaxWidth().height(36.dp).background(on.copy(alpha = 0.2f), RoundedCornerShape(14.dp))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(level).background(on, RoundedCornerShape(14.dp)))
            }
        }
    }

    // ---------------------------------------------------------------- together

    @Test
    fun together() = render("together", 940, 1000, BLUE) {
        val cs = MaterialTheme.colorScheme
        Board("Better together") {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(56.dp, 56.dp, 16.dp, 16.dp)).background(cs.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 56.dp, bottom = 34.dp)) {
                        Text("One room, one queue", color = cs.onSurface, style = type(860, 54, 114f), maxLines = 1, softWrap = false)
                        Text("Send the code to your friends", color = cs.onSurfaceVariant, style = type(480, 32))
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Listener("dance_bob_1", plain.copy(colorId = "cream", pattern = PetPattern.CALICO), MaterialShapes.Cookie9Sided)
                            Listener("idle_happy", ivy, MaterialShapes.Clover4Leaf)
                            Listener("love_1", plain.copy(colorId = "cream", pattern = PetPattern.BICOLOR), MaterialShapes.Cookie6Sided)
                        }
                    }
                    Reaction("fire", 76.dp, Modifier.align(Alignment.Center).offset(x = (-128).dp, y = 2.dp))
                    Reaction("heart", 64.dp, Modifier.align(Alignment.Center).offset(x = 118.dp, y = (-8).dp))
                    Reaction("party", 76.dp, Modifier.align(Alignment.CenterEnd).offset(x = (-28).dp, y = (-20).dp))
                }
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(16.dp, 16.dp, 56.dp, 56.dp)).background(cs.primaryContainer).padding(40.dp)) {
                    Text("Connect", color = cs.onPrimaryContainer, style = type(860, 54, 114f))
                    Text("Start on the PC, finish on your phone", color = cs.onPrimaryContainer, style = type(540, 32), maxLines = 1, softWrap = false)
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShapeIcon(Icons.Rounded.DesktopWindows, MaterialShapes.Cookie4Sided, 116.dp, cs.onPrimaryContainer, cs.primaryContainer)
                        Wave(cs.onPrimaryContainer, Modifier.weight(1f).height(60.dp).padding(horizontal = 22.dp), 14f, 74f, 11f)
                        ShapeIcon(Icons.Rounded.PhoneAndroid, MaterialShapes.SoftBurst, 116.dp, cs.onPrimaryContainer, cs.primaryContainer)
                    }
                }
            }
        }
    }

    @Composable
    private fun Listener(frame: String, look: PetSettings, shape: RoundedPolygon) {
        Box(Modifier.size(234.dp).clip(shape.toShape()).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Cat(frame, 4, look = look)
        }
    }

    // ---------------------------------------------------------------- Ivy

    @Test
    fun ivyStrip() = render("ivy", 1920, 560, VIOLET) {
        val cs = MaterialTheme.colorScheme
        Board("This is Ivy") {
            Box(Modifier.fillMaxWidth().height(150.dp).align(Alignment.BottomCenter).clip(RoundedCornerShape(56.dp)).background(cs.surfaceContainerHigh)) {
                Row(Modifier.fillMaxSize().padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShapeIcon(Icons.Rounded.MusicNote, MaterialShapes.Cookie9Sided, 92.dp, cs.primaryContainer, cs.onPrimaryContainer)
                    Spacer(Modifier.width(24.dp))
                    Text("He lives on your desktop and dances to your music", color = cs.onSurface, style = type(740, 40, 108f), maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(30.dp))
                    Wave(cs.primary, Modifier.weight(1f).height(60.dp), 13f, 74f, 11f)
                    Spacer(Modifier.width(24.dp))
                    Box(Modifier.size(150.dp, 84.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Pause, null, Modifier.size(50.dp), tint = cs.onPrimary)
                    }
                }
            }
            // Sitting on the player bar, like in the app.
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 150.dp, start = 20.dp, end = 20.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
                listOf("trot_1", "dance_dj_1", "dance_hb_2", "dance_guitar_2", "sleep_1").forEach { Cat(it, 7, Modifier.offset(y = (7 * emptyRowsBelow(it)).dp)) }
            }
        }
    }

    // ---------------------------------------------------------------- downloads

    @Test
    fun downloads() {
        download("download-windows", "Windows", "MSI or portable ZIP", Icons.Rounded.DesktopWindows, MaterialShapes.Cookie4Sided, BLUE)
        download("download-macos", "macOS", "DMG, Intel or Apple silicon", Icons.Rounded.LaptopMac, MaterialShapes.Clover4Leaf, VIOLET)
        download("download-linux", "Linux", "AppImage, deb, rpm, AUR, Nix", Icons.Rounded.Terminal, MaterialShapes.Cookie9Sided, ORCHID)
    }

    private fun download(name: String, os: String, formats: String, icon: ImageVector, shape: RoundedPolygon, seed: Long) = render(name, 620, 230, seed) {
        val cs = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize().clip(RoundedCornerShape(52.dp)).background(cs.primaryContainer).padding(horizontal = 34.dp, vertical = 30.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(icon, shape, 104.dp, cs.onPrimaryContainer, cs.primaryContainer)
                Spacer(Modifier.width(24.dp))
                Text(os, Modifier.weight(1f), color = cs.onPrimaryContainer, style = type(860, 60, 118f), maxLines = 1, softWrap = false)
                Icon(Icons.Rounded.Download, null, Modifier.size(56.dp), tint = cs.onPrimaryContainer)
            }
            Spacer(Modifier.height(12.dp))
            Text(formats, color = cs.onPrimaryContainer, style = type(600, 36, 92f), maxLines = 1, softWrap = false)
        }
    }
}
