@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.customize.drawMorph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * The way from the setup to the app: a shape grows from the button that was pressed until its colour fills the window,
 * the cat lands in the middle, and the colour opens on the home page, which comes forward to meet you.
 *
 * The home page is built while the window is covered. That is the slowest frame of the app's life, and here nobody
 * sees it: the curtain only opens once frames come regularly again.
 */
@Stable
internal class SetupCurtain(private val scope: CoroutineScope) {
    var running by mutableStateOf(false)
        private set
    internal var pressed = Offset.Unspecified
    internal var from = Offset.Unspecified
        private set
    internal val cover = Animatable(0f)
    internal val mark = Animatable(0f)
    internal val open = Animatable(0f)

    /** Closes over what is shown, calls [change] once nothing of it can be seen, and opens on what replaced it. */
    fun pass(change: () -> Unit) {
        if (running) return
        running = true
        from = pressed
        scope.launch {
            var changed = false
            try {
                cover.snapTo(0f); mark.snapTo(0f); open.snapTo(0f)
                coroutineScope {
                    launch { waitFrames(300); mark.animateTo(1f, spring(0.5f, 240f)) }
                    cover.animateTo(1f, tween(760, easing = CubicBezierEasing(0.5f, 0f, 0.2f, 1f)))
                }
                changed = true
                change()
                awaitSteadyFrames()
                open.animateTo(1f, tween(1_050, easing = CubicBezierEasing(0.6f, 0f, 0.15f, 1f)))
            } finally {
                // Whatever interrupts the show, the setup is over.
                if (!changed) change()
                running = false
            }
        }
    }

    /** A few frames in a row at a normal pace, or two seconds, whichever comes first. */
    private suspend fun awaitSteadyFrames() {
        val start = withFrameNanos { it }
        var last = start
        var steady = 0
        while (steady < 6 && last - start < 2_000_000_000L) {
            val now = withFrameNanos { it }
            steady = if (now - last < 45_000_000L) steady + 1 else 0
            last = now
        }
    }
}

/** Shows [content], and the [curtain] over it while it passes. */
@Composable
internal fun CurtainHost(curtain: SetupCurtain, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
        event.changes.firstOrNull()?.let { curtain.pressed = it.position }
    }) {
        // The layer is only there for the passage: the app itself is drawn straight to the window.
        Box(
            if (!curtain.running) Modifier else Modifier.graphicsLayer {
                val near = 1.16f - 0.16f * curtain.open.value
                if (curtain.cover.value >= 1f) { scaleX = near; scaleY = near }
            },
            propagateMinConstraints = true,
        ) { content() }
        if (curtain.running) Curtain(curtain)
    }
}

@Composable
private fun Curtain(curtain: SetupCurtain) {
    val cs = MaterialTheme.colorScheme
    val stage = cs.stage()
    // Kept from the first frame: the home page may dress itself in the cover of what is playing meanwhile.
    val colors = remember { listOf(cs.tertiary, cs.secondary, stage.ground) }
    val badge = remember { stage.mark to stage.onMark }
    val shape = remember { Morph(MaterialShapes.SoftBurst, MaterialShapes.Cookie12Sided) }
    val plate = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val cat = appPainterResource("icons/kittytune.svg")
    val path = remember { Path() }
    // Nothing under it answers while it passes.
    Canvas(Modifier.fillMaxSize().testTag("setupCurtain").pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }) {
        val origin = if (curtain.from.isSpecified) curtain.from else center
        val cover = curtain.cover.value
        val open = curtain.open.value
        val far = hypot(maxOf(origin.x, size.width - origin.x), maxOf(origin.y, size.height - origin.y))
        if (cover < 1f) {
            // Three colours after one another; the last one is the one that stays.
            colors.forEachIndexed { i, color ->
                val at = ((cover - i * 0.13f) / 0.74f).coerceIn(0f, 1f)
                if (at > 0f) { path.shape(shape, at, origin, far * at * REACH, at * 70f); drawPath(path, color) }
            }
        } else {
            val half = hypot(size.width, size.height) / 2
            // The same three open again, the staying one first.
            colors.asReversed().withIndex().reversed().forEach { (i, color) ->
                val at = ((open - i * 0.1f) / 0.8f).coerceIn(0f, 1f)
                if (at <= 0f) drawRect(color)
                else if (at < 1f) { path.shape(shape, 1f - at, center, half * at * REACH, at * 90f); clipPath(path, ClipOp.Difference) { drawRect(color) } }
            }
        }
        val gone = (open / 0.22f).coerceIn(0f, 1f)
        val shown = curtain.mark.value * (1f + gone * 0.5f)
        if (curtain.mark.value > 0f && gone < 1f) {
            val side = 176.dp.toPx() * shown
            drawMorph(plate, curtain.mark.value.coerceIn(0f, 1f), path, badge.first.copy(alpha = 1f - gone), center, side, (1f - curtain.mark.value) * -140f + gone * 60f)
            val logo = side * 0.54f
            translate(center.x - logo / 2, center.y - logo / 2) { with(cat) { draw(androidx.compose.ui.geometry.Size(logo, logo), 1f - gone, ColorFilter.tint(badge.second)) } }
        }
    }
}

/** How wide a shape must be, in radiuses, for the dips between its petals to clear the furthest corner too. */
private const val REACH = 2.7f

private fun Path.shape(morph: Morph, progress: Float, middle: Offset, side: Float, turn: Float) {
    rewind()
    var first = true
    morph.forEachCubic(progress) { c ->
        if (first) moveTo(c.anchor0X, c.anchor0Y)
        first = false
        cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    close()
    transform(Matrix().apply { translate(middle.x, middle.y); rotateZ(turn); scale(side, side); translate(-0.5f, -0.5f) })
}
