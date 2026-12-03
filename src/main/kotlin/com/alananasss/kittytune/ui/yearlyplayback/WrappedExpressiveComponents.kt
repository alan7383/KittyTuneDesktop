@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.yearlyplayback.ApiYearlyTrackStub
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.PlayingBars
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Compose wavy / scalloped polygon profiles inspired by Expressive-Keyboard's `WavySpec`.
 */
internal enum class WrappedWaveProfile { SINE, LOBES }

@Immutable
internal data class WrappedWaveSpec(
    val profile: WrappedWaveProfile = WrappedWaveProfile.SINE,
    val waves: Int = 12,
    val amplitude: Float = 0.065f,
) {
    companion object {
        val Cookie12 = WrappedWaveSpec(WrappedWaveProfile.SINE, waves = 12, amplitude = 0.065f)
        val Sunny8 = WrappedWaveSpec(WrappedWaveProfile.SINE, waves = 8, amplitude = 0.085f)
        val Flower6 = WrappedWaveSpec(WrappedWaveProfile.LOBES, waves = 6, amplitude = 0.105f)
        val Clover4 = WrappedWaveSpec(WrappedWaveProfile.LOBES, waves = 4, amplitude = 0.12f)
    }
}

internal fun buildWrappedWavePath(
    spec: WrappedWaveSpec,
    cx: Float,
    cy: Float,
    radius: Float,
    path: Path = Path(),
): Path {
    path.reset()
    val waves = spec.waves.coerceIn(3, 24)
    val amp = spec.amplitude.coerceIn(0f, 0.16f)
    val steps = (waves * 20).coerceIn(120, 360)
    for (i in 0 until steps) {
        val t = i.toDouble() / steps * 2.0 * PI
        val k = when (spec.profile) {
            WrappedWaveProfile.SINE -> 1f - amp + amp * cos(waves * t).toFloat()
            WrappedWaveProfile.LOBES -> 1f - amp + amp * abs(cos(waves / 2.0 * t)).toFloat()
        }
        val a = t - PI / 2.0
        val x = cx + radius * k * cos(a).toFloat()
        val y = cy + radius * k * sin(a).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

internal fun Modifier.wrappedWavyBackground(
    spec: WrappedWaveSpec,
    color: Color,
    rotationDegrees: () -> Float = { 0f },
): Modifier = drawWithCache {
    val path = buildWrappedWavePath(
        spec = spec,
        cx = size.width / 2f,
        cy = size.height / 2f,
        radius = min(size.width, size.height) / 2f,
    )
    onDrawBehind {
        rotate(rotationDegrees(), pivot = center) {
            drawPath(path = path, color = color)
        }
    }
}

/**
 * Cohesive M3 tonal color role pair per slide, guaranteeing legible foreground contrast
 * across dark, light, AMOLED, and wallpaper-seeded themes.
 */
@Immutable
internal data class WrappedPalette(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val cardSurface: Color,
    val onCardSurface: Color,
)

internal val LocalWrappedOnAccent = compositionLocalOf { Color.Unspecified }

/**
 * Rich vibrant accent tuned for the obsidian Story Studio canvas around vertical Rive stages.
 */
internal fun slideStudioAccentFor(block: Block?, index: Int): Color {
    val id = block?.artboardId?.lowercase().orEmpty()
    return when {
        index == 0 || id.contains("intro") || id.contains("cover") -> Color(0xFFFF5500)
        id.contains("track") || id.contains("song") -> Color(0xFFFF6E2E)
        id.contains("artist") -> Color(0xFF8C7DFF)
        id.contains("genre") -> Color(0xFFA78BFA)
        id.contains("scene") -> Color(0xFF34D399)
        id.contains("minute") || id.contains("time") || id.contains("totalplay") || (id.contains("play") && !id.contains("playlist")) -> Color(0xFFFBBF24)
        id.contains("dopp") -> Color(0xFFF472B6)
        id.contains("summary") -> Color(0xFFFF5500)
        block is Block.SavePlaylist || id.contains("personalplaylist") || id.contains("save") || id.contains("playlist") -> Color(0xFF38BDF8)
        else -> Color(0xFFFF6E2E)
    }
}

internal fun slidePaletteFor(block: Block?, index: Int, scheme: ColorScheme): WrappedPalette {
    val id = block?.artboardId?.lowercase().orEmpty()
    return when {
        index == 0 || id.contains("intro") || id.contains("cover") -> WrappedPalette(
            container = scheme.primary,
            onContainer = scheme.onPrimary,
            accent = scheme.primaryContainer,
            onAccent = scheme.onPrimaryContainer,
            cardSurface = scheme.surfaceContainerHigh,
            onCardSurface = scheme.onSurface,
        )
        id.contains("track") || id.contains("song") -> WrappedPalette(
            container = scheme.primaryContainer,
            onContainer = scheme.onPrimaryContainer,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        id.contains("artist") -> WrappedPalette(
            container = scheme.secondaryContainer,
            onContainer = scheme.onSecondaryContainer,
            accent = scheme.secondary,
            onAccent = scheme.onSecondary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        id.contains("genre") -> WrappedPalette(
            container = scheme.tertiaryContainer,
            onContainer = scheme.onTertiaryContainer,
            accent = scheme.tertiary,
            onAccent = scheme.onTertiary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        id.contains("scene") -> WrappedPalette(
            container = scheme.surfaceContainerHigh,
            onContainer = scheme.onSurface,
            accent = scheme.tertiary,
            onAccent = scheme.onTertiary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        id.contains("minute") || id.contains("time") || id.contains("totalplay") || id.contains("play") && !id.contains("playlist") -> WrappedPalette(
            container = scheme.tertiary,
            onContainer = scheme.onTertiary,
            accent = scheme.tertiaryContainer,
            onAccent = scheme.onTertiaryContainer,
            cardSurface = scheme.surfaceContainerHigh,
            onCardSurface = scheme.onSurface,
        )
        id.contains("dopp") -> WrappedPalette(
            container = scheme.inverseSurface,
            onContainer = scheme.inverseOnSurface,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            cardSurface = scheme.surfaceContainerHigh,
            onCardSurface = scheme.onSurface,
        )
        id.contains("summary") -> WrappedPalette(
            container = scheme.surfaceContainerHighest,
            onContainer = scheme.onSurface,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        block is Block.SavePlaylist || id.contains("personalplaylist") || id.contains("save") || id.contains("playlist") -> WrappedPalette(
            container = scheme.secondary,
            onContainer = scheme.onSecondary,
            accent = scheme.secondaryContainer,
            onAccent = scheme.onSecondaryContainer,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        block is Block.OpenInsights || id.contains("upsell") || id.contains("insight") -> WrappedPalette(
            container = scheme.surfaceContainer,
            onContainer = scheme.onSurface,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
        else -> WrappedPalette(
            container = scheme.surfaceContainerHigh,
            onContainer = scheme.onSurface,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            cardSurface = scheme.surfaceBright,
            onCardSurface = scheme.onSurface,
        )
    }
}

internal fun slidePolygonFor(block: Block?, index: Int): RoundedPolygon {
    val id = block?.artboardId?.lowercase().orEmpty()
    return when {
        index == 0 || id.contains("intro") || id.contains("cover") -> MaterialShapes.Cookie12Sided
        id.contains("track") || id.contains("song") -> MaterialShapes.Cookie7Sided
        id.contains("artist") -> MaterialShapes.Flower
        id.contains("genre") -> MaterialShapes.Puffy
        id.contains("scene") -> MaterialShapes.Clover4Leaf
        id.contains("minute") || id.contains("time") || id.contains("totalplay") -> MaterialShapes.Sunny
        id.contains("dopp") -> MaterialShapes.Gem
        id.contains("summary") -> MaterialShapes.SoftBurst
        block is Block.SavePlaylist || id.contains("playlist") -> MaterialShapes.Cookie9Sided
        else -> MaterialShapes.Arch
    }
}

/**
 * Large ambient morphing polygon behind widescreen Wrapped slides, ported from SetupExpressive/RecapStoryScreen.
 */
@Composable
internal fun WrappedMorphingBackdrop(
    targetPolygon: RoundedPolygon,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    var from by remember { mutableStateOf(targetPolygon) }
    var to by remember { mutableStateOf(targetPolygon) }
    val morphProgress = remember { Animatable(1f) }
    LaunchedEffect(targetPolygon) {
        if (targetPolygon == to) return@LaunchedEffect
        from = if (morphProgress.value >= 0.5f) to else from
        to = targetPolygon
        morphProgress.snapTo(0f)
        morphProgress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }
    val morph = remember(from, to) { Morph(from, to) }
    val rotation = rememberAmbientLoop(periodMs = 42_000, from = 0f, to = 360f)
    val path = remember { Path() }

    Canvas(modifier.fillMaxSize()) {
        val primaryGlowRadius = maxOf(size.width, size.height) * 0.58f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.48f),
                radius = primaryGlowRadius,
            ),
            radius = primaryGlowRadius,
            center = Offset(size.width * 0.5f, size.height * 0.48f),
        )

        val secondaryRadius = maxOf(size.width, size.height) * 0.44f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * 0.78f, size.height * 0.22f),
                radius = secondaryRadius,
            ),
            radius = secondaryRadius,
            center = Offset(size.width * 0.78f, size.height * 0.22f),
        )

        val side = minOf(size.width, size.height) * 0.82f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        path.reset()
        var first = true
        morph.forEachCubic(morphProgress.value.coerceIn(0f, 1f)) { c ->
            if (first) {
                path.moveTo(c.anchor0X, c.anchor0Y)
                first = false
            }
            path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
        }
        path.close()
        translate(left, top) {
            rotate(rotation.value, pivot = Offset(side / 2f, side / 2f)) {
                scale(side, side, pivot = Offset.Zero) {
                    drawPath(path, accentColor.copy(alpha = 0.08f))
                }
            }
        }
    }
}

/**
 * Staggered spring rise entrance for slide elements.
 */
@Composable
internal fun WrappedRise(
    order: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        awaitComposeDelay(80L + order * 85L)
        appear.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
    Box(
        modifier.graphicsLayer {
            val v = appear.value
            alpha = v.coerceIn(0f, 1f)
            translationY = (1f - v) * 28.dp.toPx()
            val scale = 0.93f + 0.07f * v
            scaleX = scale
            scaleY = scale
        }
    ) {
        content()
    }
}

private suspend fun awaitComposeDelay(delayMs: Long) {
    if (delayMs <= 0L) return
    val targetNs = delayMs * 1_000_000L
    val startNs = withFrameNanos { it }
    var elapsedNs = 0L
    while (elapsedNs < targetNs) {
        elapsedNs = withFrameNanos { it } - startNs
    }
}

/**
 * Animates from 0 to a numeric target extracted cleanly from strings like `"1,452"` or `"240"`.
 */
@Composable
internal fun rememberAnimatedNumericText(rawValue: String, slideKey: Any): String {
    val digitsOnly = remember(rawValue) { rawValue.filter { it.isDigit() } }
    val numeric = remember(digitsOnly) { digitsOnly.toLongOrNull() }
    if (numeric == null || numeric <= 0L) return rawValue

    val progress = remember(slideKey, rawValue) { Animatable(0f) }
    LaunchedEffect(slideKey, rawValue) {
        progress.snapTo(0f)
        awaitComposeDelay(180L)
        progress.animateTo(1f, tween(1_150, easing = FastOutSlowInEasing))
    }
    val current = (numeric * progress.value).toLong()
    val hasCommas = rawValue.contains(',')
    val hasSpaces = rawValue.contains(' ') || rawValue.contains('\u00A0')
    val formatted = when {
        hasCommas -> "%,d".format(java.util.Locale.US, current)
        hasSpaces -> "%,d".format(java.util.Locale.FRANCE, current)
        else -> current.toString()
    }
    val prefix = rawValue.takeWhile { !it.isDigit() }
    val suffix = rawValue.reversed().takeWhile { !it.isDigit() }.reversed()
    return "$prefix$formatted$suffix"
}

/**
 * Outer container + 2dp inner segmented gap inspired directly by `essentials/RoundedCardContainer`.
 */
@Composable
internal fun WrappedSegmentedContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    spacing: Dp = 3.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/**
 * Grouped item inside [WrappedSegmentedContainer] that morphs its inner corners (`8.dp -> 22.dp`)
 * on press/hover with Expressive-Keyboard physics (`spring(0.6f, 700f)`).
 */
@Composable
internal fun WrappedSegmentedRow(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 22.dp
            hovered -> 14.dp
            else -> 6.dp
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "segmentedRowCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (hovered && onClick != null) containerColor.copy(alpha = 0.92f) else containerColor,
        label = "segmentedRowBg",
    )
    Surface(
        shape = RoundedCornerShape(corner),
        color = bg,
        contentColor = contentColor,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction, 0.985f).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clip(RoundedCornerShape(corner))
            .hoverable(interaction)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        Box(Modifier.padding(contentPadding)) {
            content()
        }
    }
}

/**
 * Rotating scalloped shape frame inspired by `Expressive-Keyboard` `HeroCard` and `essentials` `AboutSection`.
 */
@Composable
internal fun WrappedScallopedBadge(
    spec: WrappedWaveSpec = WrappedWaveSpec.Cookie12,
    containerColor: Color,
    modifier: Modifier = Modifier,
    rotateSlowly: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val rot = if (rotateSlowly) {
        rememberAmbientLoop(periodMs = 24_000, from = 0f, to = 360f).value
    } else {
        0f
    }
    Box(
        modifier = modifier.wrappedWavyBackground(spec = spec, color = containerColor, rotationDegrees = { rot }),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Proportional connected breakdown bar inspired by `essentials`'s `TopAppsBreakdownHeader`.
 */
@Immutable
internal data class WrappedBreakdownSlice(
    val id: String,
    val label: String,
    val valueText: String,
    val weight: Float,
    val containerColor: Color,
    val contentColor: Color,
)

@Composable
internal fun WrappedProportionalBar(
    slices: List<WrappedBreakdownSlice>,
    modifier: Modifier = Modifier,
    onSliceClick: ((WrappedBreakdownSlice) -> Unit)? = null,
) {
    if (slices.isEmpty()) return
    val total = slices.sumOf { it.weight.toDouble().coerceAtLeast(0.05) }.toFloat().coerceAtLeast(1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slices.forEachIndexed { index, slice ->
            val shape: Shape = when {
                slices.size == 1 -> CircleShape
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes().shape
                index == slices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes().shape
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes().shape
            }
            val animatedWeight by animateFloatAsState(
                targetValue = (slice.weight / total).coerceAtLeast(0.08f),
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
                label = "sliceWeight",
            )
            val interaction = remember { MutableInteractionSource() }
            Surface(
                shape = shape,
                color = slice.containerColor,
                contentColor = slice.contentColor,
                modifier = Modifier
                    .weight(animatedWeight)
                    .fillMaxHeight()
                    .pressScale(interaction, 0.96f)
                    .clip(shape)
                    .then(
                        if (onSliceClick != null) {
                            Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSliceClick(slice) },
                            )
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (slice.valueText.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = slice.valueText,
                            style = MaterialTheme.typography.labelSmall,
                            color = slice.contentColor.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact studio playback dock: tightly wraps controls + track snippet + mute with zero dead space.
 */
@Composable
internal fun WrappedFloatingControlPill(
    isStoryMode: Boolean,
    canPrevious: Boolean,
    canNext: Boolean,
    currentStep: Int,
    totalSteps: Int,
    isPaused: Boolean,
    isMuted: Boolean,
    snippetTrack: ApiYearlyTrackStub?,
    isSnippetBuffering: Boolean,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    studioDarkChrome: Boolean = isStoryMode,
    onPrevious: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSnippetTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dockBg = if (studioDarkChrome) Color(0xFF14151D).copy(alpha = 0.94f) else scheme.surfaceContainerHigh
    val dockFg = if (studioDarkChrome) Color(0xFFF4F4F7) else scheme.onSurface
    val dockSubtle = if (studioDarkChrome) Color(0xFF20222E) else scheme.surfaceContainerHighest
    val onAccentInk = if (studioDarkChrome) Color(0xFF0A0B0F) else scheme.onPrimary

    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier
            .border(
                BorderStroke(
                    1.dp,
                    if (studioDarkChrome) Color.White.copy(alpha = 0.12f) else scheme.outlineVariant.copy(alpha = 0.45f),
                ),
                FloatingToolbarDefaults.ContainerShape,
            ),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = dockBg,
            toolbarContentColor = dockFg,
            fabContainerColor = accentColor,
            fabContentColor = onAccentInk,
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isStoryMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tip(str("yearly_playback_previous_slide")) {
                        FilledTonalIconButton(
                            onClick = onPrevious,
                            enabled = canPrevious,
                            shapes = IconButtonDefaults.shapes(
                                shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape,
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = dockSubtle,
                                contentColor = dockFg,
                                disabledContainerColor = dockSubtle.copy(alpha = 0.45f),
                                disabledContentColor = dockFg.copy(alpha = 0.30f),
                            ),
                            modifier = Modifier.size(width = 38.dp, height = 38.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("yearly_playback_previous_slide"), modifier = Modifier.size(17.dp))
                        }
                    }

                    Tip(str(if (isPaused) "recap_resume" else "recap_pause")) {
                        FilledIconToggleButton(
                            checked = isPaused,
                            onCheckedChange = { onTogglePause() },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            colors = IconButtonDefaults.filledIconToggleButtonColors(
                                containerColor = accentColor,
                                contentColor = onAccentInk,
                                checkedContainerColor = accentColor,
                                checkedContentColor = onAccentInk,
                            ),
                            modifier = Modifier.size(width = 46.dp, height = 38.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(
                                if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = str(if (isPaused) "recap_resume" else "recap_pause"),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    Tip(str("yearly_playback_next_slide")) {
                        FilledTonalIconButton(
                            onClick = onNext,
                            enabled = canNext,
                            shapes = IconButtonDefaults.shapes(
                                shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape,
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = dockSubtle,
                                contentColor = dockFg,
                                disabledContainerColor = dockSubtle.copy(alpha = 0.45f),
                                disabledContentColor = dockFg.copy(alpha = 0.30f),
                            ),
                            modifier = Modifier.size(width = 38.dp, height = 38.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = str("yearly_playback_next_slide"), modifier = Modifier.size(17.dp))
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = dockSubtle,
                ) {
                    Text(
                        text = str("yearly_playback_step_of", currentStep + 1, totalSteps),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = dockFg.copy(alpha = 0.90f),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    )
                }
            }

            if (snippetTrack != null) {
                Surface(
                    onClick = onOpenSnippetTrack,
                    shape = CircleShape,
                    color = dockSubtle,
                    contentColor = dockFg,
                    modifier = Modifier.widthIn(max = 230.dp).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = snippetTrack.sizedArtworkUrl("t120x120"),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(Modifier.widthIn(max = 148.dp)) {
                            Text(
                                text = snippetTrack.title.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = dockFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            snippetTrack.user?.displayName?.takeIf { it.isNotBlank() }?.let { artist ->
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dockFg.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        PlayingBars(
                            isPlaying = !isPaused && !isMuted && !isSnippetBuffering,
                            color = accentColor,
                            modifier = Modifier.size(width = 14.dp, height = 13.dp),
                        )
                    }
                }
            }

            Tip(str(if (isMuted) "yearly_playback_sound_muted" else "yearly_playback_sound_on")) {
                FilledTonalIconToggleButton(
                    checked = isMuted,
                    onCheckedChange = { onToggleMute() },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = dockSubtle,
                        contentColor = dockFg,
                        checkedContainerColor = scheme.errorContainer,
                        checkedContentColor = scheme.onErrorContainer,
                    ),
                    modifier = Modifier.size(38.dp).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(
                        if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = str(if (isMuted) "yearly_playback_sound_muted" else "yearly_playback_sound_on"),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/**
 * Authentic Material 3 Expressive connected [ToggleButton] group using
 * [ButtonGroupDefaults.ConnectedSpaceBetween] and morphing connected shapes.
 */
@Composable
internal fun WrappedModeSwitcherPill(
    isStoryMode: Boolean,
    studioDarkChrome: Boolean,
    accentColor: Color,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val unselectedContainer = if (studioDarkChrome) Color(0xFF1A1C26) else scheme.surfaceContainerHigh
    val unselectedContent = if (studioDarkChrome) Color(0xFFD6D8E4) else scheme.onSurfaceVariant
    val checkedContainer = if (studioDarkChrome) accentColor else scheme.primary
    val checkedContent = if (studioDarkChrome) Color(0xFF0A0B0F) else scheme.onPrimary

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val options = listOf(true, false)
        options.forEachIndexed { index, storyOption ->
            val checked = isStoryMode == storyOption
            ToggleButton(
                checked = checked,
                onCheckedChange = { onModeChange(storyOption) },
                shapes = if (index == 0) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = unselectedContainer,
                    contentColor = unselectedContent,
                    checkedContainerColor = checkedContainer,
                    checkedContentColor = checkedContent,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(38.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    imageVector = if (storyOption) Icons.Rounded.AutoAwesome else Icons.Rounded.GridView,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                Text(
                    text = str(if (storyOption) "yearly_playback_mode_story" else "yearly_playback_mode_bento"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
