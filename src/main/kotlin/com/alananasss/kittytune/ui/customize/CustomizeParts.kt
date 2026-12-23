@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.customize

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.KittyTheme
import com.alananasss.kittytune.data.theme.ThemeStore
import com.alananasss.kittytune.data.theme.Wallpapers
import com.alananasss.kittytune.ui.common.Slider
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The look in use, kept up to date with the settings. */
@Composable
internal fun currentTheme(): State<KittyTheme> =
    remember { Prefs.flow.map { ThemeStore.current() }.distinctUntilChanged() }
        .collectAsState(initial = remember { ThemeStore.current() })

/** [theme] with the wallpaper and the colours in use, whatever they come from: the cover, Windows, a palette. */
@Composable
internal fun rememberCurrentLook(theme: KittyTheme): ThemeLook {
    val file = PlayerPreferences().getWallpaperFile()
    return rememberThemeLook(theme, file, MaterialTheme.colorScheme) { Wallpapers.file(file)?.readBytes() }
}

/** Whether two themes look the same, whatever they are called and wherever they come from. */
internal fun KittyTheme.looksLike(other: KittyTheme): Boolean =
    copy(name = "") == other.copy(name = "")

/** The common frame of these pages: one readable column, evenly spaced. */
@Composable
internal fun StudioPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1040.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), content = content)
    }
}

@Composable
internal fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(start = 8.dp, top = 12.dp), Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An icon on a Material shape. */
@Composable
internal fun ShapeIcon(
    icon: ImageVector,
    shape: Shape,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
    size: Dp = 48.dp,
    turn: Float = 0f,
) {
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).graphicsLayer { rotationZ = turn }.clip(shape).background(container))
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * 0.46f))
    }
}

/** As many equal columns of at least [minWidth] as fit. Not lazy: these pages already scroll as one. */
@Composable
internal fun <T> AdaptiveGrid(
    items: List<T>,
    minWidth: Dp,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    maxColumns: Int = Int.MAX_VALUE,
    /** Makes every item as tall as the tallest of its row. Not for items that measure themselves while composing. */
    evenRows: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth + spacing) / (minWidth + spacing)).toInt().coerceIn(1, maxColumns)
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            items.chunked(columns).forEach { row ->
                Row(if (evenRows) Modifier.height(IntrinsicSize.Max) else Modifier, Arrangement.spacedBy(spacing)) {
                    row.forEach { Box(if (evenRows) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f), propagateMinConstraints = evenRows) { content(it) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A clickable block whose corners tighten under the pointer; [content] gets how far a decorative shape should turn. */
@Composable
internal fun MorphTile(
    color: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(turn: Float) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed) 16.dp else if (hovered) 24.dp else 32.dp,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tileCorner",
    )
    val turn by animateFloatAsState(if (hovered) 45f else 0f, spring(0.6f, Spring.StiffnessLow), label = "tileTurn")
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner),
        color = color,
        contentColor = contentColor,
        modifier = modifier.pointerHoverIcon(PointerIcon.Hand),
    ) { Box { content(turn) } }
}

/** A theme in a list: its picture fills the card, and the one in use is tinted and checked. */
@Composable
internal fun ThemeCard(
    name: String,
    isActive: Boolean,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val s = MaterialTheme.colorScheme
    val container = animatePaletteColor(isActive, s.primaryContainer, s.surfaceContainerHigh, label = "themeCard")
    MorphTile(container, if (isActive) s.onPrimaryContainer else s.onSurface, onClick, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
                picture()
                if (isActive) {
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                        ShapeIcon(Icons.Rounded.Check, MaterialShapes.Cookie9Sided.toShape(), size = 38.dp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                actions()
            }
        }
    }
}

@Composable
internal fun PillButton(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), colors = colors,
        contentPadding = PaddingValues(start = 18.dp, end = 22.dp), modifier = modifier.height(48.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun tonalButton() = ButtonDefaults.filledTonalButtonColors()

/** Rows that read as one block: large corners outside, small ones between. */
@Composable
internal fun ControlGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)), Arrangement.spacedBy(3.dp), content = content)
}

@Composable
internal fun ControlRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )
}

/**
 * A setting on a thick slider. [onDrag] follows the pointer, for the preview; [onChange] is the setting itself,
 * written once when it is let go, since each write redraws the whole app.
 */
@Composable
internal fun SliderRow(
    title: String,
    value: Int,
    range: IntRange,
    suffix: String = " %",
    leading: @Composable (Int) -> Unit,
    onDrag: (Int) -> Unit = {},
    onChange: (Int) -> Unit,
) {
    var dragged by remember(value) { mutableFloatStateOf(value.toFloat()) }
    ControlRow {
        leading(dragged.roundToInt())
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${dragged.roundToInt()}$suffix", style = MaterialTheme.typography.titleMediumEmphasized,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = dragged,
                onValueChange = { dragged = it; onDrag(it.roundToInt()) },
                onValueChangeFinished = { onChange(dragged.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                track = { state ->
                    SliderDefaults.Track(sliderState = state, modifier = Modifier.height(28.dp), drawStopIndicator = null, trackCornerSize = 10.dp)
                },
            )
        }
    }
}

/** A colour track: what each position would give is painted on the track itself. */
@Composable
internal fun GradientSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, colors: List<Color>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range,
            thumb = { Box(Modifier.width(6.dp).height(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface)) },
            track = { state ->
                val share = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxWidth().height(28.dp)
                        // A gap around the thumb, as on every expressive slider.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .clip(RoundedCornerShape(10.dp))
                        .drawTrack(colors, share)
                )
            },
        )
    }
}

private fun Modifier.drawTrack(colors: List<Color>, share: Float) = drawBehind {
    drawRect(Brush.horizontalGradient(colors))
    val gap = 16.dp.toPx()
    drawRect(Color.Black, Offset(size.width * share - gap / 2, 0f), Size(gap, size.height), blendMode = BlendMode.Clear)
}

/** What a page shows while it has nothing: a big shape, a sentence and the way out. */
@Composable
internal fun EmptyState(icon: ImageVector, shape: Shape, text: String, action: @Composable () -> Unit = {}) {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(s.surfaceContainerHigh).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ShapeIcon(icon, shape, s.tertiaryContainer, s.onTertiaryContainer, 112.dp)
        Text(
            text, style = MaterialTheme.typography.bodyLarge, color = s.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp),
        )
        action()
    }
}

/** A small colour that can be picked, with a ring when it is the one being edited. */
@Composable
internal fun ColorBlob(color: Color, label: String, isSelected: Boolean, isCustom: Boolean, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val ground = animatePaletteColor(isSelected, s.secondaryContainer, s.surfaceContainerHighest.copy(alpha = 0f), label = "blobGround")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ground).clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand).padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (isSelected) s.primary else s.outlineVariant).padding(if (isSelected) 3.dp else 1.dp).clip(CircleShape).background(color))
        Text(
            label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (isCustom) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) s.onSecondaryContainer else if (isCustom) s.primary else s.onSurfaceVariant,
        )
    }
}
