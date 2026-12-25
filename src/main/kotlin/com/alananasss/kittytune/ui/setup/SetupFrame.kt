@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.str

/** From this width on, a page may lay its parts side by side. */
internal val WideSetup = 820.dp

/** Which of the theme's three accents a page wears. */
internal enum class Accent {
    PRIMARY, SECONDARY, TERTIARY;

    val container: Color
        @Composable get() = with(MaterialTheme.colorScheme) {
            when (this@Accent) { PRIMARY -> primaryContainer; SECONDARY -> secondaryContainer; TERTIARY -> tertiaryContainer }
        }
    val content: Color
        @Composable get() = with(MaterialTheme.colorScheme) {
            when (this@Accent) { PRIMARY -> onPrimaryContainer; SECONDARY -> onSecondaryContainer; TERTIARY -> onTertiaryContainer }
        }
}

/**
 * The window of the setup and of the account screen: what the page is about on top, the page, and the way on at the
 * bottom. The page is all there is to look at; nothing sits beside it.
 */
@Composable
internal fun SetupFrame(
    modifier: Modifier = Modifier,
    /** Which page this is, for the shapes behind it: they travel when it changes. */
    page: Int = 0,
    accent: Accent = Accent.PRIMARY,
    header: @Composable () -> Unit,
    onClose: (() -> Unit)? = null,
    closeTag: String = "setupClose",
    /** How far along, from 0 to 1, or null where there is no way to go. */
    progress: Float? = null,
    navigation: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    // One Surface for the whole window, so that every text on it has the theme's own colour.
    Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
        var pointer by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(Modifier.clipToBounds().trackPointer { pointer = it }) {
            Scenery(page, accent) { pointer }
            val edge = if (maxWidth >= WideSetup) 32.dp else 16.dp
            Column(
                modifier.widthIn(max = 1160.dp).heightIn(max = 880.dp).fillMaxSize().align(Alignment.Center).padding(edge),
                Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 88.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { header() }
                    if (onClose != null) FilledTonalIconButton(
                        onClick = onClose, modifier = Modifier.size(48.dp).testTag(closeTag), shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = cs.surfaceContainerHigh, contentColor = cs.onSurface),
                    ) { Icon(Icons.Rounded.Close, str("btn_close")) }
                }
                if (progress != null) ProgressLine(progress)
                Box(Modifier.weight(1f).fillMaxWidth(), content = content)
                if (navigation != null) Row(
                    Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content = navigation,
                )
            }
        }
    }
}

/** What a page is about: its mark on its own shape, its title, and one sentence. */
@Composable
internal fun FrameHeader(polygon: RoundedPolygon, accent: Accent, title: String, subtitle: String?, icon: @Composable (Dp, Color) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(60.dp).background(accent.container, polygon.toShape()), Alignment.Center) { icon(26.dp, accent.content) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The way so far, as a wave that lies flat at both ends of it. */
@Composable
private fun ProgressLine(progress: Float) {
    val cs = MaterialTheme.colorScheme
    val shown = animateFloatAsState(progress, spring(0.8f, 90f), label = "setupProgress")
    LinearWavyProgressIndicator({ shown.value.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = cs.primary, trackColor = cs.surfaceContainerHighest, waveSpeed = 14.dp)
}

// ---------------------------------------------------------------- moving from page to page

private const val STEP_MS = 420
private val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Pages slide a tenth of the way, out of focus, in the direction the setup is going. */
private fun AnimatedContentTransitionScope<*>.stepTransform(forward: Boolean): ContentTransform {
    val way = if (forward) 1 else -1
    return (slideInHorizontally(tween(STEP_MS, easing = Emphasized)) { it / 10 * way } +
        scaleIn(tween(STEP_MS, easing = Emphasized), 0.985f) + fadeIn(tween(200, 60))) togetherWith
        (slideOutHorizontally(tween(STEP_MS, easing = Emphasized)) { -it / 10 * way } +
            scaleOut(tween(STEP_MS, easing = Emphasized), 0.985f) + fadeOut(tween(140))) using SizeTransform(clip = false)
}

@Composable
internal fun <S : Comparable<S>> StepContent(step: S, modifier: Modifier = Modifier, content: @Composable AnimatedVisibilityScope.(S) -> Unit) {
    AnimatedContent(step, modifier, transitionSpec = { stepTransform(targetState > initialState) }, label = "setupStep") { shown ->
        val blur = transition.animateFloat({ tween(STEP_MS, easing = Emphasized) }, "setupBlur") { if (it == EnterExitState.Visible) 0f else 14f }
        Box(Modifier.graphicsLayer {
            renderEffect = if (blur.value > 0.3f) BlurEffect(blur.value, blur.value, TileMode.Decal) else null
        }) { content(shown) }
    }
}

/** For content replaced where it stands rather than moved across the page. */
internal fun AnimatedContentTransitionScope<*>.swapInPlace(): ContentTransform =
    (fadeIn(tween(200, 60)) + scaleIn(tween(300, easing = Emphasized), 0.97f)) togetherWith fadeOut(tween(100)) using SizeTransform(clip = false)

// ---------------------------------------------------------------- what pages are made of

/** A page taller than the window scrolls; a shorter one sits in the middle when [centered]. */
@Composable
internal fun ScrollingPage(centered: Boolean = false, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = height).padding(end = if (scroll.maxValue in 1 until Int.MAX_VALUE) 14.dp else 0.dp),
            Arrangement.spacedBy(spacing, if (centered) Alignment.CenterVertically else Alignment.Top), content = content,
        )
        if (scroll.maxValue in 1 until Int.MAX_VALUE) {
            VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** The plain rounded block the parts of a page sit in. */
@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainerHigh, content = content)
}

@Composable
internal fun PanelLabel(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
