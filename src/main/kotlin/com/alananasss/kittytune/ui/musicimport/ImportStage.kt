@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.musicimport

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.common.clearance
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import com.alananasss.kittytune.ui.common.rememberPlayerBarOverlap
import com.alananasss.kittytune.ui.customize.drawMorph
import com.alananasss.kittytune.ui.setup.Accent
import com.alananasss.kittytune.ui.setup.SetupFrame
import com.alananasss.kittytune.ui.setup.StagePill
import com.alananasss.kittytune.ui.setup.contrast
import kotlin.math.PI
import kotlin.math.sin

/** What the screens of the transfer are staged with. They share the setup's window, so both feel like one journey. */

private const val TURN = (2 * PI).toFloat()

/** Black or white, whichever reads better on a service's own colour. */
internal fun inkOn(ground: Color): Color = if (contrast(Color.White, ground) >= contrast(Color.Black, ground)) Color.White else Color.Black

/** One screen of the transfer. The shapes behind it come from where the screen [before] left them. */
@Composable
internal fun ImportPage(
    before: Int, page: Int, accent: Accent, title: String, subtitle: String?, onBack: (() -> Unit)?,
    mark: @Composable () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable BoxScope.() -> Unit,
) {
    var at by remember { mutableIntStateOf(before) }
    LaunchedEffect(page) { at = page }
    val bar = rememberPlayerBarOverlap()
    val clearance = bar.clearance()
    Box(Modifier.fillMaxSize().then(bar.modifier)) {
        SetupFrame(Modifier.padding(bottom = clearance), at, accent, header = {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                if (onBack != null) FilledTonalIconButton(
                    onBack, modifier = Modifier.size(48.dp).testTag("importBack"), shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface),
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str("onboard_back")) }
                mark()
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                actions()
            }
        }, content = content)
    }
}

/** Leaves a screen that has no way back of its own: in the main window, that way is the window's. */
internal fun leaveImport(onBack: (() -> Unit)?) { if (onBack != null) onBack() else DesktopBackDispatcher.onBack() }

/** A mark drawn on [polygon]: the icon of a page that belongs to no service. */
@Composable
internal fun PageMark(polygon: RoundedPolygon, accent: Accent, icon: androidx.compose.ui.graphics.vector.ImageVector) =
    Box(Modifier.size(60.dp).background(accent.container, polygon.toShape()), Alignment.Center) { Icon(icon, null, Modifier.size(26.dp), accent.content) }

/** A service's logo on the ground it is meant to be seen on. */
@Composable
internal fun ServiceBadge(platform: MusicApi, size: Dp, modifier: Modifier = Modifier, polygon: RoundedPolygon = MaterialShapes.Cookie9Sided) {
    val visual = platform.visual()
    Box(modifier.size(size).background(visual.badge, polygon.toShape()), Alignment.Center) {
        Image(appPainterResource(visual.logoRes), null, Modifier.size(size * 0.54f))
    }
}

/** The one button a screen is about. */
@Composable
internal fun ImportButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary, content: Color = MaterialTheme.colorScheme.onPrimary) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    Box(modifier.alpha(if (enabled) 1f else 0.4f).clip(CircleShape).pointerHoverIcon(PointerIcon.Hand).clickable(pointer, ripple(), enabled, role = Role.Button, onClick = onClick)) {
        StagePill(text, hovered && enabled, color, content)
    }
}

private fun DrawScope.drawMark(painter: Painter, middle: Offset, side: Float, tint: Color? = null) {
    val own = painter.intrinsicSize
    val ratio = if (own.width > 0 && own.height > 0) own.width / own.height else 1f
    val wide = if (ratio >= 1f) side else side * ratio
    val high = if (ratio >= 1f) side / ratio else side
    translate(middle.x - wide / 2, middle.y - high / 2) { with(painter) { draw(Size(wide, high), colorFilter = tint?.let(ColorFilter::tint)) } }
}

/**
 * A service on one side, SoundCloud on the other, and the line between them. While they only shake hands, a few dots
 * wait on it; once songs are [moving], they ride it across and are swallowed at the far end.
 */
@Composable
internal fun JourneyScene(platform: MusicApi, moving: Boolean, modifier: Modifier, reached: () -> Float = { 0f }) {
    val cs = MaterialTheme.colorScheme
    val visual = platform.visual()
    val from = appPainterResource(visual.logoRes)
    val to = appPainterResource("icons/soundcloud.svg")
    val loop = rememberAmbientLoop(if (moving) 7_000 else 9_000)
    val turn = rememberAmbientLoop(24_000)
    val body = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf) }
    val home = remember { Morph(MaterialShapes.Cookie12Sided, MaterialShapes.Sunny) }
    val riders = remember { listOf(MaterialShapes.Heart, MaterialShapes.Circle, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided, MaterialShapes.Flower).map { Morph(it, it) } }
    val colors = listOf(cs.primary, cs.tertiary, cs.secondary)
    val path = remember { Path() }
    val line = remember { Path() }
    Canvas(modifier) {
        val side = minOf(size.height * 0.6f, size.width * 0.25f)
        val left = Offset(side * 0.78f, size.height / 2)
        val right = Offset(size.width - side * 0.78f, size.height / 2)
        val swing = minOf(size.height * 0.13f, 30.dp.toPx())
        // Still at both ends, so that it always meets the two shapes in their middle.
        fun point(t: Float) = Offset(left.x + (right.x - left.x) * t, left.y + swing * sin(PI.toFloat() * t) * sin(TURN * (t * 1.5f - loop.value)))
        fun trace(until: Float) {
            line.rewind()
            val steps = 64
            for (i in 0..steps) { val p = point(until * i / steps); if (i == 0) line.moveTo(p.x, p.y) else line.lineTo(p.x, p.y) }
        }
        val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
        trace(1f)
        drawPath(line, cs.surfaceContainerHighest, style = stroke)
        // The part still under the first shape says nothing yet: what is done starts where the line comes out of it.
        val hidden = side * 0.5f / (right.x - left.x)
        val done = reached().coerceIn(0f, 1f)
        if (moving && done > 0f) { trace(hidden + (1 - 2 * hidden) * done); drawPath(line, cs.primary, style = stroke) }

        val count = if (moving) 6 else 3
        repeat(count) { i ->
            val t = (loop.value + i / count.toFloat()) % 1f
            val edge = (minOf(t, 1 - t) / 0.12f).coerceIn(0f, 1f)
            val large = (if (moving) minOf(side * 0.3f, 40.dp.toPx()) else 16.dp.toPx()) * (0.4f + 0.6f * edge)
            drawMorph(riders[if (moving) i else 1], 0f, path, colors[i % 3], point(t), large, if (moving) t * 300f else 0f)
        }

        fun stand(shape: Morph, middle: Offset, ground: Color, ring: Color, beat: Float, way: Float) {
            val pulse = (loop.value * 3 + beat) % 1f
            val spin = turn.value * 360f * way
            val look = 0.5f - 0.5f * kotlin.math.cos(TURN * ((turn.value * 3 + beat) % 1f))
            drawMorph(shape, look, path, ring.copy(alpha = 0.3f * (1 - pulse)), middle, side * (1f + 0.42f * pulse), spin)
            drawMorph(shape, look, path, ground, middle, side, spin)
        }
        stand(body, left, visual.badge, visual.color, 0f, 1f)
        drawMark(from, left, side * 0.46f)
        stand(home, right, cs.primary, cs.primary, 0.5f, -1f)
        drawMark(to, right, side * 0.52f, cs.onPrimary)
    }
}
