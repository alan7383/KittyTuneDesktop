@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import com.alananasss.kittytune.ui.customize.drawMorph
import com.alananasss.kittytune.ui.musicimport.visual
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The pictures the setup's pages are staged with. Each one acts out what the choice beside it does. */

private const val TURN = (2 * PI).toFloat()
private fun mix(from: Float, to: Float, at: Float) = from + (to - from) * at
/** Where [at] is between [start] and [end], held at 0 before and at 1 after. */
private fun span(at: Float, start: Float, end: Float) = ((at - start) / (end - start)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** The height of a bar, always the same for the same bar, so that the wave looks like a song and not like noise. */
private fun barHeight(i: Int) = 0.22f + 0.78f * abs(sin(i * 0.53f) * 0.6f + sin(i * 0.19f + 1.3f) * 0.4f)

/** A song as SoundCloud draws it. [alive] is how much it sounds: at 0 the bars lie flat. */
internal fun DrawScope.drawWave(
    phase: Float, alive: Float, color: Color, bar: Float, gap: Float, fromBottom: Boolean = false, playedUntil: Float = 1f, rest: Color = color,
    /** Where the pointer is on it, and how much that raises the bars around. */
    touched: Float = 0f, touch: Float = 0f,
) {
    val count = ((size.width + gap) / (bar + gap)).toInt()
    val inset = (size.width - (count * (bar + gap) - gap)) / 2
    repeat(count) { i ->
        val breath = 0.8f + 0.2f * sin(TURN * (phase * 2 + i * 0.07f)) * sin(TURN * (phase + i * 0.031f))
        val x = inset + i * (bar + gap)
        val near = (1f - abs((x + bar / 2) / size.width - touched) / 0.14f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } * touch
        val height = mix(bar, size.height * mix(barHeight(i) * breath, 1f, near), alive).coerceAtLeast(bar)
        drawRoundRect(
            if (x + bar / 2 <= size.width * playedUntil) color else rest,
            Offset(x, if (fromBottom) size.height - height else (size.height - height) / 2), Size(bar, height), CornerRadius(bar / 2),
        )
    }
}

@Composable
internal fun Wave(modifier: Modifier, color: Color, rest: Color = color, playedUntil: Float = 1f, alive: Float = 1f, bar: Dp = 7.dp, gap: Dp = 5.dp, fromBottom: Boolean = false) {
    val phase = rememberAmbientLoop(6_000)
    Canvas(modifier) { drawWave(phase.value, alive, color, bar.toPx(), gap.toPx(), fromBottom, playedUntil, rest) }
}

/** The words of a card that leads somewhere, drawn as its button: the whole card is what is pressed. */
@Composable
internal fun StagePill(text: String, hovered: Boolean, color: Color, content: Color, modifier: Modifier = Modifier) {
    val pushed by animateFloatAsState(if (hovered) 1f else 0f, spring(0.55f, 420f), label = "pillArrow")
    Row(
        modifier.heightIn(min = 60.dp).background(color, CircleShape).padding(start = 26.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f, fill = false), content, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.size(40.dp).graphicsLayer { translationX = pushed * 3.dp.toPx() }
                .background(content.copy(alpha = 0.16f), (if (hovered) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape()),
            Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(22.dp), content) }
    }
}

// ---------------------------------------------------------------- the account

/** Whoever has no account: a small ghost that floats, looks towards the pointer's arrival and blinks. */
@Composable
internal fun GuestGhost(color: Color, eyes: Color, awake: Boolean, modifier: Modifier = Modifier) {
    val float = rememberAmbientLoop(4_800)
    val look = animateFloatAsState(if (awake) 1f else 0f, spring(0.5f, 300f), label = "ghostLook")
    val morph = remember { Morph(MaterialShapes.Ghostish, MaterialShapes.Ghostish) }
    val path = remember { Path() }
    Canvas(modifier) {
        val side = size.minDimension * 0.86f
        val sway = sin(TURN * float.value)
        val middle = center + Offset(0f, sway * side * 0.035f)
        drawOval(color.copy(alpha = 0.18f), Offset(center.x - side * (0.3f - sway * 0.03f), center.y + side * 0.53f), Size(side * (0.6f - sway * 0.06f), side * 0.06f))
        drawMorph(morph, 0f, path, color, middle, side, sway * 3f + look.value * 5f)
        val blink = if (float.value in 0.62f..0.645f) 0.12f else 1f
        val eye = Size(side * 0.1f, side * mix(0.15f, 0.19f, look.value) * blink)
        for (way in listOf(-1, 1)) drawOval(
            eyes, middle + Offset(way * side * 0.13f + look.value * side * 0.05f - eye.width / 2, -side * (0.08f + 0.03f * look.value) - eye.height / 2), eye,
        )
    }
}

// ---------------------------------------------------------------- the desktop

/**
 * A computer whose KittyTune window gets closed, over and over: the window folds into the tray, and the music behind it
 * either goes on or falls silent.
 */
@Composable
internal fun ClosingWindowScene(keeps: Boolean, screen: Color, window: Color, accent: Color, onAccent: Color, modifier: Modifier) {
    val loop = rememberAmbientLoop(7_000)
    val kept = animateFloatAsState(if (keeps) 1f else 0f, spring(1f, 200f), label = "keepsPlaying")
    val cat = appPainterResource("icons/kittytune.svg")
    Canvas(modifier) {
        val unit = size.minDimension / 100f
        val round = CornerRadius(8 * unit)
        // Folded while the loop is in its middle, whatever the choice.
        val at = loop.value
        val folded = span(at, 0.24f, 0.34f) * (1f - span(at, 0.88f, 0.97f))
        val sound = mix(1f - folded, 1f, kept.value)

        drawRoundRect(screen, cornerRadius = round)
        val bar = 13 * unit
        translate(5 * unit, 14 * unit) {
            val inner = Size(size.width - 10 * unit, size.height - bar - 22 * unit)
            val previous = drawContext.size
            drawContext.size = inner
            drawWave(loop.value, sound, accent.copy(alpha = mix(0.3f, 0.75f, sound)), 3.2f * unit, 2.4f * unit, fromBottom = true)
            drawContext.size = previous
        }
        drawRoundRect(window, Offset(4 * unit, size.height - bar - 4 * unit), Size(size.width - 8 * unit, bar), CornerRadius(bar / 2))
        repeat(3) { i -> drawCircle(accent.copy(alpha = 0.3f), 2.6f * unit, Offset((14 + i * 9) * unit, size.height - bar / 2 - 4 * unit)) }

        val tray = Offset(size.width - 13 * unit, size.height - bar / 2 - 4 * unit)
        val trayShown = folded * kept.value
        val pulse = 1f + 0.12f * sin(TURN * loop.value * 6) * trayShown
        drawCircle(accent.copy(alpha = 0.22f * trayShown), 8.5f * unit * pulse, tray)
        drawCircle(accent, 5.4f * unit * trayShown, tray)
        if (trayShown > 0.05f) translate(tray.x - 3.6f * unit * trayShown, tray.y - 3.6f * unit * trayShown) {
            with(cat) { draw(Size(7.2f * unit * trayShown, 7.2f * unit * trayShown), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(onAccent)) }
        }

        val open = 1f - folded
        if (open > 0.02f) {
            val wide = Size(size.width * 0.62f, size.height * 0.56f)
            val home = Offset(size.width * 0.19f, size.height * 0.13f)
            val corner = Offset(mix(tray.x, home.x, open), mix(tray.y, home.y, open))
            translate(corner.x, corner.y) {
                scale(open, open, Offset.Zero) {
                    drawRoundRect(window, size = wide, cornerRadius = CornerRadius(6 * unit), alpha = span(open, 0f, 0.4f))
                    val dot = 2.4f * unit
                    // The cross is what gets pressed, so it is the one that lights up right before the window goes.
                    val pressed = span(at, 0.16f, 0.22f)
                    drawCircle(lerp(accent.copy(alpha = 0.35f), accent, pressed), dot * (1 + pressed * 0.5f), Offset(wide.width - 7 * unit, 7 * unit))
                    drawRoundRect(accent, Offset(6 * unit, 15 * unit), Size(wide.height * 0.44f, wide.height * 0.44f), CornerRadius(4 * unit))
                    val text = 6 * unit + wide.height * 0.44f + 5 * unit
                    drawRoundRect(accent.copy(alpha = 0.55f), Offset(text, 19 * unit), Size((wide.width - text) * 0.72f, 4 * unit), CornerRadius(2 * unit))
                    drawRoundRect(accent.copy(alpha = 0.28f), Offset(text, 27 * unit), Size((wide.width - text) * 0.46f, 3 * unit), CornerRadius(2 * unit))
                    drawRoundRect(accent.copy(alpha = 0.22f), Offset(6 * unit, wide.height - 8 * unit), Size(wide.width - 12 * unit, 2.6f * unit), CornerRadius(2 * unit))
                    drawRoundRect(accent, Offset(6 * unit, wide.height - 8 * unit), Size((wide.width - 12 * unit) * mix(0.3f, 0.6f, loop.value), 2.6f * unit), CornerRadius(2 * unit))
                }
            }
        }
    }
}

/** What is queued: held as a hand of cards when it is kept, dropped when it is not. */
@Composable
internal fun QueueScene(kept: Boolean, colors: List<Pair<Color, Color>>, modifier: Modifier) {
    val held = animateFloatAsState(if (kept) 1f else 0f, spring(0.62f, 180f), label = "queueHeld")
    val marks = remember { listOf(MaterialShapes.Flower, MaterialShapes.Heart, MaterialShapes.SoftBurst, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided).map { Morph(it, it) } }
    val path = remember { Path() }
    Canvas(modifier.clipToBounds()) {
        val side = minOf(size.height * 0.78f, size.width / 3.4f)
        val fallen = listOf(-38f, 21f, -12f, 33f, -24f)
        marks.forEachIndexed { i, mark ->
            val from = i - (marks.size - 1) / 2f
            val h = held.value
            val x = center.x + from * side * mix(0.66f, 0.56f, h)
            val y = center.y + mix(side * (0.26f + 0.1f * (i % 2)), abs(from) * abs(from) * side * 0.045f, h)
            val (ground, mine) = colors[i % colors.size]
            val fade = mix(0.35f, 1f, h.coerceIn(0f, 1f))
            rotate(mix(fallen[i], from * 9f, h), Offset(x, y)) {
                drawRoundRect(ground, Offset(x - side / 2, y - side / 2), Size(side, side), CornerRadius(side * 0.2f), alpha = fade)
                drawMorph(mark, 0f, path, mine.copy(alpha = fade), Offset(x, y), side * 0.56f, 0f)
            }
        }
    }
}

/** The small player over somebody else's window: it hovers there, or has gone back below the screen. */
@Composable
internal fun MiniPlayerScene(shown: Boolean, screen: Color, window: Color, accent: Color, onAccent: Color, modifier: Modifier) {
    val loop = rememberAmbientLoop(6_000)
    val up = animateFloatAsState(if (shown) 1f else 0f, spring(0.55f, 180f), label = "miniUp")
    val cat = appPainterResource("icons/kittytune.svg")
    Canvas(modifier.clip(RoundedCornerShape(18.dp))) {
        drawRect(screen)
        val unit = size.minDimension / 100f
        // Work in progress: a page with its lines, none of our business.
        val page = Offset(size.width * 0.08f, 12 * unit)
        drawRoundRect(window, page, Size(size.width * 0.66f, size.height), CornerRadius(7 * unit))
        val lines = listOf(0.4f, 0.86f, 0.74f, 0.9f, 0.58f, 0.8f)
        lines.forEachIndexed { i, wide ->
            drawRoundRect(accent.copy(alpha = if (i == 0) 0.4f else 0.18f), page + Offset(7 * unit, (10 + i * 13) * unit), Size((size.width * 0.66f - 14 * unit) * wide, (if (i == 0) 5 else 4) * unit), CornerRadius(3 * unit))
        }
        val pill = Size(minOf(size.width * 0.74f, 150 * unit), 32 * unit)
        val rest = size.height - pill.height - 9 * unit
        val at = Offset(size.width - pill.width - 6 * unit, mix(size.height + 6 * unit, rest + sin(TURN * loop.value) * 1.6f * unit, up.value))
        drawRoundRect(Color.Black.copy(alpha = 0.18f), at + Offset(0f, 2.5f * unit), pill, CornerRadius(12 * unit))
        drawRoundRect(accent, at, pill, CornerRadius(12 * unit))
        val cover = 22 * unit
        drawRoundRect(onAccent.copy(alpha = 0.2f), at + Offset(5 * unit, 5 * unit), Size(cover, cover), CornerRadius(8 * unit))
        translate(at.x + 5 * unit + cover * 0.16f, at.y + 5 * unit + cover * 0.16f) { with(cat) { draw(Size(cover * 0.68f, cover * 0.68f), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(onAccent)) } }
        val inner = Size(pill.width - cover - 18 * unit, 15 * unit)
        translate(at.x + cover + 11 * unit, at.y + (pill.height - inner.height) / 2) {
            val previous = drawContext.size
            drawContext.size = inner
            drawWave(loop.value, 1f, onAccent, 2.4f * unit, 2f * unit, playedUntil = 0.25f + 0.5f * loop.value, rest = onAccent.copy(alpha = 0.35f))
            drawContext.size = previous
        }
    }
}

// ---------------------------------------------------------------- from song to song

/**
 * Two songs, the first above the line and the second below it, and a playhead going from one to the other. The cover at
 * their side is what is heard: cut, it becomes the other all at once; faded, it turns into it along the way.
 */
@Composable
internal fun SongChangeScene(fades: Boolean, first: Color, onFirst: Color, second: Color, onSecond: Color, line: Color, modifier: Modifier) {
    val loop = rememberAmbientLoop(6_500)
    val overlap = animateFloatAsState(if (fades) 0.24f else 0.004f, spring(0.6f, 110f), label = "songOverlap")
    val ground = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf) }
    val mark = remember { Morph(MaterialShapes.Heart, MaterialShapes.Sunny) }
    val path = remember { Path() }
    fun head() = 0.01f + loop.value * 0.98f
    fun crossed(o: Float) = span(head(), 0.5f - o, 0.5f + o)
    Row(modifier, Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Canvas(Modifier.fillMaxHeight().widthIn(max = 190.dp).aspectRatio(1f, matchHeightConstraintsFirst = true)) {
            val at = crossed(overlap.value.coerceAtLeast(0.004f))
            val beat = 1f + 0.035f * sin(TURN * loop.value * 12)
            val side = size.minDimension * 0.96f * beat
            drawMorph(ground, at, path, lerp(first, second, at), center, side, loop.value * 120f)
            drawMorph(mark, at, path, lerp(onFirst, onSecond, at), center, side * 0.46f, at * 90f)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val bar = 7.dp.toPx()
            val gap = 5.dp.toPx()
            val count = ((size.width + gap) / (bar + gap)).toInt()
            val inset = (size.width - (count * (bar + gap) - gap)) / 2
            val middle = size.height / 2
            val reach = middle - 5.dp.toPx()
            val o = overlap.value.coerceAtLeast(0.004f)
            val head = head()
            repeat(count) { i ->
                val x = inset + i * (bar + gap)
                val at = (x + bar / 2) / size.width
                val near = 1f + 0.35f * (1f - abs(at - head) / 0.06f).coerceIn(0f, 1f)
                val into = span(at, 0.5f - o, 0.5f + o)
                val tall = (barHeight(i) * near * (1f - into) * reach).coerceIn(bar, reach)
                val deep = (barHeight(i + 37) * near * into * reach).coerceIn(bar, reach)
                val alpha = if (at <= head) 1f else 0.42f
                if (into < 0.98f) drawRoundRect(first.copy(alpha = alpha), Offset(x, middle - 3.dp.toPx() - tall), Size(bar, tall), CornerRadius(bar / 2))
                if (into > 0.02f) drawRoundRect(second.copy(alpha = alpha), Offset(x, middle + 3.dp.toPx()), Size(bar, deep), CornerRadius(bar / 2))
            }
            drawLine(line, Offset(size.width * head, 0f), Offset(size.width * head, size.height), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(line, 7.dp.toPx(), Offset(size.width * head, middle))
        }
    }
}

/** Songs of every loudness, brought to the same line or left as they came. */
@Composable
internal fun LevelScene(even: Boolean, color: Color, line: Color, modifier: Modifier) {
    val loop = rememberAmbientLoop(5_000)
    val level = animateFloatAsState(if (even) 1f else 0f, spring(0.5f, 150f), label = "level")
    val loud = remember { listOf(0.36f, 0.98f, 0.52f, 0.8f, 0.22f, 0.66f) }
    Canvas(modifier) {
        val gap = 10.dp.toPx()
        val wide = (size.width - gap * (loud.size - 1)) / loud.size
        loud.forEachIndexed { i, own ->
            val breath = 0.03f * sin(TURN * (loop.value * 2 + i * 0.21f))
            val height = size.height * (mix(own, 0.68f, level.value) + breath).coerceIn(0.1f, 1f)
            drawRoundRect(color, Offset(i * (wide + gap), size.height - height), Size(wide, height), CornerRadius(minOf(wide / 2, 14.dp.toPx())), alpha = mix(0.45f + 0.5f * own, 1f, level.value.coerceIn(0f, 1f)))
        }
        val y = size.height * (1 - 0.68f) - 8.dp.toPx()
        drawLine(line.copy(alpha = level.value.coerceIn(0f, 1f)), Offset(0f, y), Offset(size.width * level.value.coerceIn(0f, 1f), y), 2.5.dp.toPx(), StrokeCap.Round,
            androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 7.dp.toPx())))
    }
}

/** A queue that keeps finding its next song, or that runs out after the second. */
@Composable
internal fun EndlessScene(endless: Boolean, colors: List<Pair<Color, Color>>, modifier: Modifier) {
    val loop = rememberAmbientLoop(9_000)
    val on = animateFloatAsState(if (endless) 1f else 0f, spring(0.8f, 160f), label = "endless")
    val marks = remember { listOf(MaterialShapes.Heart, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided).map { Morph(it, it) } }
    val path = remember { Path() }
    Canvas(modifier.clipToBounds()) {
        val side = minOf(size.height * 0.84f, size.width * 0.3f)
        val step = side * 1.14f
        val moved = if (on.value > 0.01f) loop.value * marks.size * step * on.value else 0f
        val shown = (size.width / step).toInt() + 2 + marks.size
        repeat(shown) { i ->
            val x = i * step - moved
            if (x < size.width && x > -side) {
                val (ground, ink) = colors[i % marks.size % colors.size]
                val there = if (i < 2) 1f else mix(0.14f, 1f, on.value.coerceIn(0f, 1f))
                drawRoundRect(ground, Offset(x, (size.height - side) / 2), Size(side, side), CornerRadius(side * 0.22f), alpha = there)
                drawMorph(marks[i % marks.size], 0f, path, ink.copy(alpha = there), Offset(x + side / 2, size.height / 2), side * 0.54f, 0f)
            }
        }
    }
}

/** The services people come from, each on its own way down to SoundCloud's cloud, which takes them in one by one. */
@Composable
internal fun ImportScene(cloud: Color, modifier: Modifier) {
    val loop = rememberAmbientLoop(9_000)
    val logo = appPainterResource("icons/soundcloud.svg")
    val services = listOf(MusicApi.SPOTIFY, MusicApi.DEEZER, MusicApi.APPLE_MUSIC, MusicApi.YOUTUBE_MUSIC).map { appPainterResource(it.visual().logoRes) }
    val shapes = remember { listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Circle, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie7Sided).map { Morph(it, it) } }
    val path = remember { Path() }
    Canvas(modifier.clipToBounds()) {
        val upright = size.height > size.width * 0.8f
        // Across is where they are spread out, along is the way to the cloud.
        val across = if (upright) size.width else size.height
        val along = if (upright) size.height else size.width
        val wide = if (upright) minOf(size.width * 0.58f, size.height * 0.5f) else minOf(size.width * 0.34f, size.height * 1.1f)
        val high = wide / 1.6f
        val home = if (upright) Offset(size.width / 2, size.height - high * 0.62f) else Offset(size.width - wide * 0.56f, size.height / 2)
        val badge = minOf(across * 0.24f, along * 0.17f, 76.dp.toPx())
        services.forEachIndexed { i, service ->
            val at = (loop.value + i / services.size.toFloat()) % 1f
            // From one side and the other in turn, at an even pace, so that no two of them ever touch on the way.
            val gone = at * (0.8f + 0.2f * at)
            val lane = listOf(0.12f, 0.88f, 0.2f, 0.8f)[i]
            val start = badge * 0.6f + lane * (across - badge * 1.2f)
            val sway = sin(TURN * (at + i * 0.3f)) * badge * 0.08f * (1 - at)
            val end = if (upright) home.x else home.y
            val side = mix(start, end, span(gone, 0.25f, 0.95f)) + sway
            val way = mix(badge * 0.6f, if (upright) home.y else home.x, gone)
            val middle = if (upright) Offset(side, way) else Offset(way, side)
            // Pops up at the edge rather than sliding in from behind it.
            val born = span(at, 0f, 0.1f)
            val large = badge * mix(1f, 0.45f, span(gone, 0.55f, 1f)) * mix(0.3f, 1f, born)
            val seen = born * (1f - span(gone, 0.86f, 0.97f))
            drawMorph(shapes[i], 0f, path, Color.White.copy(alpha = seen), middle, large, at * 50f - 20f)
            val mark = large * 0.54f
            translate(middle.x - mark / 2, middle.y - mark / 2) { with(service) { draw(Size(mark, mark), alpha = seen) } }
        }
        val gulp = 1f + 0.03f * sin(TURN * loop.value * services.size)
        translate(home.x - wide * gulp / 2, home.y - high * gulp / 2) { with(logo) { draw(Size(wide * gulp, high * gulp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(cloud)) } }
    }
}

// ---------------------------------------------------------------- local music

/** A folder of records. [open] tips its front and lets them rise out of it. */
@Composable
internal fun RecordFolder(open: () -> Float, back: Color, front: Color, mark: Color, records: List<Pair<Color, Color>>, modifier: Modifier) {
    val turn = rememberAmbientLoop(9_000)
    val cat = appPainterResource("icons/kittytune.svg")
    Canvas(modifier) {
        val h = minOf(size.height, size.width * 0.8f)
        val w = h * 1.25f
        val at = open()
        translate((size.width - w) / 2, (size.height - h) / 2) {
            val round = CornerRadius(h * 0.09f)
            drawRoundRect(back, Offset(0f, h * 0.22f), Size(w * 0.46f, h * 0.4f), round)
            drawRoundRect(back, Offset(0f, h * 0.32f), Size(w, h * 0.68f), round)
            listOf(0.26f to 0.44f, 0.74f to 0.46f, 0.5f to 0.36f).forEachIndexed { i, (x, y) ->
                val radius = h * 0.235f
                val middle = Offset(w * x + (x - 0.5f) * w * 0.12f * at, h * (y - 0.12f * at) + sin(TURN * (turn.value + i / 3f)) * h * 0.008f)
                val (disc, label) = records[i % records.size]
                drawCircle(disc, radius, middle)
                for (groove in listOf(0.84f, 0.68f, 0.54f)) drawCircle(label.copy(alpha = 0.22f), radius * groove, middle, style = Stroke(h * 0.006f))
                drawCircle(label, radius * 0.36f, middle)
                // Off its centre, so that the record is seen turning.
                rotate(360f * turn.value + i * 120f, middle) { drawCircle(disc, radius * 0.07f, middle + Offset(radius * 0.2f, 0f)) }
                drawCircle(disc, radius * 0.07f, middle)
            }
            val lean = w * 0.05f * at
            val top = h * mix(0.5f, 0.57f, at)
            val face = Path().apply {
                val r = round.x
                moveTo(-lean + r, top); lineTo(w + lean - r, top)
                quadraticTo(w + lean, top, w + lean - lean * 0.1f, top + r)
                lineTo(w, h - r); quadraticTo(w, h, w - r, h)
                lineTo(r, h); quadraticTo(0f, h, 0f, h - r)
                lineTo(-lean + lean * 0.1f, top + r); quadraticTo(-lean, top, -lean + r, top)
                close()
            }
            drawPath(face, front)
            val logo = h * 0.24f
            translate((w - logo) / 2, (top + h - logo) / 2) { with(cat) { draw(Size(logo, logo), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(mark)) } }
        }
    }
}

// ---------------------------------------------------------------- protected tracks

/** A song behind a padlock. Opening it is what gives the song its shape and colour back. */
@Composable
internal fun PadlockScene(unlocked: Boolean, body: Color, onBody: Color, shackle: Color, silent: Color, modifier: Modifier) {
    val open = animateFloatAsState(if (unlocked) 1f else 0f, spring(0.5f, 170f), label = "padlock")
    val phase = rememberAmbientLoop(6_000)
    val song by animateColorAsState(if (unlocked) body else silent, label = "songColor")
    val cat = appPainterResource("icons/kittytune.svg")
    val morph = remember { Morph(MaterialShapes.Cookie4Sided, MaterialShapes.Cookie9Sided) }
    val path = remember { Path() }
    Canvas(modifier) {
        val at = open.value
        drawWave(phase.value, mix(0.12f, 0.9f, at.coerceIn(0f, 1f)), song.copy(alpha = 0.55f), 9.dp.toPx(), 7.dp.toPx())
        val side = size.minDimension * 0.52f
        val middle = Offset(center.x, center.y + side * 0.2f)
        rotate(-7f * at, middle) {
            val ring = side * 0.56f
            val thick = side * 0.135f
            val lift = side * 0.17f * at
            val top = middle.y - side * 0.78f - lift
            // Hinged on its right leg: the left one is what comes out.
            rotate(16f * at, Offset(middle.x + ring / 2, middle.y - side * 0.3f)) {
                val bow = Path().apply {
                    moveTo(middle.x - ring / 2, middle.y - side * mix(0.2f, 0.42f, at))
                    lineTo(middle.x - ring / 2, top + ring / 2)
                    arcTo(androidx.compose.ui.geometry.Rect(middle.x - ring / 2, top, middle.x + ring / 2, top + ring), 180f, 180f, false)
                    lineTo(middle.x + ring / 2, middle.y - side * 0.2f)
                }
                drawPath(bow, shackle, style = Stroke(thick, cap = StrokeCap.Round))
            }
            drawMorph(morph, at.coerceIn(0f, 1f), path, body, middle, side * 1.06f, 0f)
            val logo = side * 0.46f
            translate(middle.x - logo / 2, middle.y - logo / 2) { with(cat) { draw(Size(logo, logo), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(onBody)) } }
        }
    }
}
