@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import com.alananasss.kittytune.ui.customize.drawMorph
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How the setup moves: what lives behind its pages, how a page's parts come in, and how they answer the pointer. */

private const val TURN = (2 * PI).toFloat()

// ---------------------------------------------------------------- behind the pages

/** Where one of the shapes rests on one page: its middle and its size, as parts of the window, and what it looks like. */
private class Rest(val x: Float, val y: Float, val side: Float, val polygon: RoundedPolygon, val turn: Float)

/**
 * One shape's rests, page after page. They keep to the edges, where the pages leave room, and trade corners from one
 * page to the next, so that every step sends them across the window while its page changes.
 */
private val journeys: List<List<Rest>> by lazy {
    with(MaterialShapes) {
        listOf(
            listOf(
                Rest(0.04f, 0.18f, 0.62f, Cookie12Sided, -12f), Rest(0.98f, 0.06f, 0.44f, Clover4Leaf, 30f), Rest(0.02f, 0.92f, 0.46f, SoftBurst, 60f),
                Rest(0.02f, 0.05f, 0.5f, Cookie9Sided, 20f), Rest(0.97f, 0.95f, 0.48f, Sunny, 80f), Rest(0.99f, 0.1f, 0.42f, Cookie7Sided, 40f),
                Rest(0.03f, 0.95f, 0.5f, Gem, 100f), Rest(0.04f, 0.08f, 0.44f, Cookie9Sided, 130f), Rest(0.97f, 0.9f, 0.5f, Flower, 90f),
                Rest(0.05f, 0.2f, 0.62f, SoftBurst, 150f),
            ),
            listOf(
                Rest(0.94f, 0.98f, 0.66f, Circle, 0f), Rest(0.03f, 0.96f, 0.46f, Pentagon, -30f), Rest(0.98f, 0.06f, 0.4f, Flower, -60f),
                Rest(0.99f, 0.94f, 0.42f, Ghostish, -8f), Rest(0.02f, 0.06f, 0.44f, Clover8Leaf, -90f), Rest(0.02f, 0.94f, 0.46f, Cookie4Sided, -50f),
                Rest(0.98f, 0.06f, 0.4f, Clover4Leaf, -100f), Rest(0.98f, 0.95f, 0.46f, Cookie12Sided, -130f), Rest(0.02f, 0.06f, 0.42f, Cookie6Sided, -80f),
                Rest(0.95f, 0.94f, 0.66f, Cookie12Sided, -150f),
            ),
            listOf(
                Rest(0.84f, 0.12f, 0.1f, Heart, 14f), Rest(0.5f, 0.02f, 0.09f, Sunny, 40f), Rest(0.6f, 0.99f, 0.1f, Cookie6Sided, 80f),
                Rest(0.7f, 0.03f, 0.09f, Heart, -16f), Rest(0.36f, 0.99f, 0.1f, SoftBurst, 60f), Rest(0.62f, 0.02f, 0.08f, Gem, 20f),
                Rest(0.45f, 0.99f, 0.1f, Clover4Leaf, 90f), Rest(0.7f, 0.02f, 0.09f, Heart, 12f), Rest(0.4f, 0.98f, 0.09f, Cookie9Sided, 50f),
                Rest(0.86f, 0.16f, 0.12f, Heart, -12f),
            ),
            listOf(
                Rest(0.15f, 0.82f, 0.09f, Clover4Leaf, 0f), Rest(0.72f, 0.98f, 0.08f, Heart, -20f), Rest(0.34f, 0.02f, 0.08f, Clover8Leaf, 50f),
                Rest(0.3f, 0.98f, 0.09f, Sunny, 90f), Rest(0.8f, 0.02f, 0.08f, Cookie4Sided, 120f), Rest(0.7f, 0.98f, 0.09f, Flower, 150f),
                Rest(0.3f, 0.02f, 0.08f, Pentagon, 170f), Rest(0.26f, 0.98f, 0.09f, SoftBurst, 200f), Rest(0.76f, 0.02f, 0.08f, Heart, 340f),
                Rest(0.13f, 0.84f, 0.1f, Clover4Leaf, 300f),
            ),
        )
    }
}

private fun DrawScope.drawShape(morph: Morph, progress: Float, path: Path, color: Color, middle: Offset, side: Float, turn: Float, line: Float?) {
    path.rewind()
    var first = true
    morph.forEachCubic(progress) { c ->
        if (first) path.moveTo(c.anchor0X, c.anchor0Y)
        first = false
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
    withTransform({
        translate(middle.x - side / 2, middle.y - side / 2)
        rotate(turn, Offset(side / 2, side / 2))
        scale(side, side, Offset.Zero)
    }) { drawPath(path, color, style = if (line == null) Fill else Stroke(line / side)) }
}

/**
 * The shapes the whole setup happens in front of. They never leave: each step sends them somewhere else and turns them
 * into something else, the nearer ones faster than the far ones, and all of them lean a little after the pointer.
 */
@Composable
internal fun Scenery(page: Int, accent: Accent, pointer: () -> Offset) {
    val cs = MaterialTheme.colorScheme
    val drift = rememberAmbientLoop(26_000)
    val lean by animateOffsetAsState(pointer(), spring(1f, 40f), label = "sceneryLean")
    val tint by animateColorAsState(accent.container, tween(900), label = "sceneryTint")
    // A theme may put a pale container on a dark window: far shapes stay a whisper of it whatever it is.
    val far = androidx.compose.ui.graphics.lerp(cs.background, tint, 0.16f)
    // The small ones drift behind titles, which have to stay readable over them.
    val near = androidx.compose.ui.graphics.lerp(cs.background, tint, 0.3f)
    val line = cs.surfaceContainerHighest
    val at = page.coerceIn(0, journeys[0].lastIndex)
    journeys.forEachIndexed { i, journey ->
        val rest = journey[at]
        val place = remember { Animatable(Offset(rest.x, rest.y), Offset.VectorConverter) }
        val size = remember { Animatable(rest.side) }
        val turn = remember { Animatable(rest.turn) }
        val change = remember { Animatable(1f) }
        var morph by remember { mutableStateOf(Morph(rest.polygon, rest.polygon)) }
        var shown by remember { mutableStateOf(rest.polygon) }
        LaunchedEffect(rest) {
            val pace = listOf(26f, 34f, 60f, 78f)[i]
            if (shown !== rest.polygon) {
                morph = Morph(shown, rest.polygon)
                shown = rest.polygon
                change.snapTo(0f)
            }
            launch { place.animateTo(Offset(rest.x, rest.y), spring(0.78f, pace)) }
            launch { size.animateTo(rest.side, spring(0.7f, pace)) }
            launch { turn.animateTo(rest.turn, spring(0.7f, pace)) }
            change.animateTo(1f, spring(0.72f, pace * 1.6f))
        }
        val path = remember { Path() }
        Canvas(Modifier.fillMaxSize()) {
            val large = this.size.maxDimension
            val phase = TURN * (drift.value + i * 0.27f)
            val depth = listOf(14f, 20f, 38f, 46f)[i].dp.toPx()
            val middle = Offset(place.value.x * this.size.width, place.value.y * this.size.height) +
                Offset(cos(phase), sin(phase * if (i % 2 == 0) 1f else 2f)) * (if (i < 2) 26.dp else 12.dp).toPx() + lean * depth
            val side = size.value * large * 0.86f
            val spin = turn.value + sin(phase) * 9f
            if (i < 2) {
                drawShape(morph, change.value, path, far, middle, side, spin, null)
                drawShape(morph, change.value, path, line, middle, side * 1.12f, spin - 8f, 2.5.dp.toPx())
            } else drawShape(morph, change.value, path, near, middle, side, spin, null)
        }
    }
}

/** Where the pointer is over the window, from -1 to 1 on both sides of its middle. */
@Composable
internal fun Modifier.trackPointer(onMove: (Offset) -> Unit): Modifier {
    var size by remember { mutableStateOf(IntSize.Zero) }
    return onSizeChanged { size = it }.onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
        val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
        if (size.width > 0 && size.height > 0) onMove(Offset(at.x / size.width * 2 - 1, at.y / size.height * 2 - 1))
    }
}

// ---------------------------------------------------------------- the parts of a page

/** Waits by the clock the animations run on, so that a beat lasts the same however busy the first frames are. */
internal suspend fun waitFrames(ms: Long) {
    val from = withFrameNanos { it }
    while (withFrameNanos { it } - from < ms * 1_000_000) Unit
}

/** Comes up into place with the page it is on, a beat after the part before it. */
internal fun Modifier.arrive(order: Int): Modifier = composed {
    val at = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        waitFrames(50L + order * 70L)
        at.animateTo(1f, spring(0.74f, 210f))
    }
    graphicsLayer {
        alpha = (at.value * 1.6f).coerceIn(0f, 1f)
        translationY = (1 - at.value) * 64.dp.toPx()
        val grown = 0.9f + 0.1f * at.value
        scaleX = grown
        scaleY = grown
        rotationZ = (1 - at.value) * if (order % 2 == 0) -2f else 2f
    }
}

/** Tips towards the pointer while it is over it, like a card held by its middle. */
internal fun Modifier.tilt(): Modifier = composed {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var target by remember { mutableStateOf(Offset.Zero) }
    val at by animateOffsetAsState(target, spring(0.55f, 180f, Offset(0.001f, 0.001f)), label = "tilt")
    onSizeChanged { size = it }
        .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
            val p = event.changes.first().position
            if (size.width > 0 && size.height > 0) target = Offset(p.x / size.width * 2 - 1, p.y / size.height * 2 - 1)
        }
        .onPointerEvent(PointerEventType.Exit, PointerEventPass.Initial) { target = Offset.Zero }
        .graphicsLayer {
            cameraDistance = 18f
            rotationY = at.x * 2.6f
            rotationX = -at.y * 2.6f
        }
}

// ---------------------------------------------------------------- hello

/** A word whose letters drop in one after the other, then keep riding a slow wave. */
@Composable
internal fun BouncingWord(word: String, style: TextStyle) {
    val wave = rememberAmbientLoop(3_600)
    // By code point: a letter written with a surrogate pair is still one letter.
    val letters = remember(word) { word.codePoints().toArray().map { String(Character.toChars(it)) } }
    Row(Modifier.clearAndSetSemantics { contentDescription = word }) {
        letters.forEachIndexed { i, letter ->
            val at = remember(word) { Animatable(0f) }
            LaunchedEffect(word) {
                waitFrames(i * 55L)
                at.animateTo(1f, spring(0.42f, 190f))
            }
            Text(letter, Modifier.graphicsLayer {
                alpha = (at.value * 2f).coerceIn(0f, 1f)
                translationY = (1 - at.value) * -size.height * 0.7f + sin(TURN * (wave.value - i * 0.09f)) * size.height * 0.022f
                rotationZ = (1 - at.value) * if (i % 2 == 0) -24f else 24f
            }, style = style, maxLines = 1, softWrap = false)
        }
    }
}

/** A song that rises where the pointer runs over it. */
@Composable
internal fun PlayableWave(modifier: Modifier, color: Color, rest: Color) {
    val phase = rememberAmbientLoop(6_000)
    var pointed by remember { mutableStateOf(Offset.Unspecified) }
    var last by remember { mutableStateOf(0.5f) }
    val touch = remember { Animatable(0f) }
    val finger = remember { Animatable(0.42f) }
    LaunchedEffect(pointed) {
        if (pointed.isSpecified) {
            last = pointed.x
            launch { finger.animateTo(last, spring(0.8f, 300f)) }
            touch.animateTo(1f, spring(0.6f, 200f))
        } else {
            launch { finger.animateTo(0.42f, spring(0.9f, Spring.StiffnessVeryLow)) }
            touch.animateTo(0f, spring(0.6f, 120f))
        }
    }
    var width by remember { mutableStateOf(1) }
    Canvas(
        modifier.onSizeChanged { width = it.width.coerceAtLeast(1) }
            .onPointerEvent(PointerEventType.Move) { pointed = Offset(it.changes.first().position.x / width, 0f) }
            .onPointerEvent(PointerEventType.Exit) { pointed = Offset.Unspecified },
    ) {
        drawWave(phase.value, 1f, color, 8.dp.toPx(), 6.dp.toPx(), playedUntil = finger.value, rest = rest, touched = finger.value, touch = touch.value)
    }
}

// ---------------------------------------------------------------- done

/** Shapes thrown from the middle when everything is ready. They slow down, sink, turn and fade. */
@Composable
internal fun ShapeBurst(modifier: Modifier, colors: List<Color>) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        waitFrames(260L)
        time.animateTo(1f, tween(2_800, easing = LinearEasing))
    }
    val marks = remember { listOf(MaterialShapes.Heart, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided, MaterialShapes.Flower, MaterialShapes.Circle).map { Morph(it, it) } }
    // The same throw every time: one evenly spread position for each piece, then a little chance around it.
    val throws = remember {
        val chance = kotlin.random.Random(7)
        List(34) { i ->
            val across = (i + chance.nextFloat()) / 34 * 2 - 1
            Triple((if (across < 0) -1 else 1) * (0.2f + 0.8f * kotlin.math.abs(across)), 0.1f + 0.9f * chance.nextFloat(), 0.35f + 0.4f * chance.nextFloat())
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        val t = time.value
        if (t <= 0f || t >= 1f) return@Canvas
        val from = Offset(center.x, size.height * 0.34f)
        val flight = 1f - (1f - t) * (1f - t) * (1f - t) * (1f - t)
        repeat(34) { i ->
            // Thrown upwards, so that they rain down on both sides of the words and not over them.
            val (outward, upward, sink) = throws[i]
            val middle = from + Offset(outward * size.width * 0.52f * flight, -upward * size.height * 0.42f * flight + sink * size.height * t * t)
            val side = (14f + (i * 13) % 20).dp.toPx() * (0.4f + 0.6f * (t * 8f).coerceAtMost(1f))
            drawMorph(marks[i % marks.size], 0f, path, colors[i % colors.size].copy(alpha = ((1f - t) * 2.4f).coerceIn(0f, 1f)), middle, side, i * 40f + t * 420f * if (i % 2 == 0) 1f else -1f)
        }
    }
}

/** A check that is written rather than shown. */
@Composable
internal fun WrittenCheck(color: Color, modifier: Modifier) {
    val at = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        waitFrames(240L)
        at.animateTo(1f, tween(460, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Canvas(modifier) {
        if (at.value <= 0f) return@Canvas
        val points = listOf(Offset(0.2f, 0.53f), Offset(0.42f, 0.74f), Offset(0.81f, 0.29f)).map { Offset(it.x * size.width, it.y * size.height) }
        val down = (points[1] - points[0]).getDistance()
        val up = (points[2] - points[1]).getDistance()
        val done = at.value * (down + up)
        val line = Path().apply {
            moveTo(points[0].x, points[0].y)
            val first = points[0] + (points[1] - points[0]) * (done / down).coerceAtMost(1f)
            lineTo(first.x, first.y)
            if (done > down) { val second = points[1] + (points[2] - points[1]) * ((done - down) / up); lineTo(second.x, second.y) }
        }
        drawPath(line, color, style = Stroke(size.width * 0.12f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}
