@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.translation.LyricsTranslationStatus
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsSwitch
import com.alananasss.kittytune.ui.common.Slider
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import com.alananasss.kittytune.ui.customize.ShapeIcon
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlin.math.abs

/** Whether a slider has room beside its title. Under it otherwise, in a narrow window. */
internal val LocalQuickIsWide = staticCompositionLocalOf { true }

/** One row of a group. [shape] rounds the outside of the group and barely the inside, so its rows read as one block. */
@Composable
internal fun QuickRow(shape: Shape, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    val body: @Composable () -> Unit = {
        Column(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = color, modifier = Modifier.fillMaxWidth(), content = body)
    else Surface(shape = shape, color = color, modifier = Modifier.fillMaxWidth(), content = body)
}

@Composable
internal fun RowScope.QuickTitle(icon: ImageVector, title: String, subtitle: String? = null, isOn: Boolean = false, share: Float = 1f) {
    val scheme = MaterialTheme.colorScheme
    Icon(icon, null, tint = animatePaletteColor(isOn, scheme.primary, scheme.onSurfaceVariant, label = "quickIcon"), modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(share)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun QuickSwitch(shape: Shape, icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    QuickRow(shape, onClick = { onChange(!checked) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuickTitle(icon, title, subtitle, isOn = checked)
            Spacer(Modifier.width(16.dp))
            SettingsSwitch(checked = checked, onCheckedChange = onChange)
        }
    }
}

/** A setting that opens something, with what is chosen now. */
@Composable
internal fun QuickLink(shape: Shape, icon: ImageVector, title: String, value: String?, onClick: () -> Unit) {
    QuickRow(shape, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuickTitle(icon, title)
            if (value != null) Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp).widthIn(max = 260.dp),
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** An amount. The way back to the default only shows once there is something to go back from. */
@Composable
internal fun QuickSlider(
    shape: Shape,
    icon: ImageVector,
    title: String,
    subtitle: String?,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    val slider: @Composable (Modifier) -> Unit = {
        Slider(
            value.coerceIn(range.start, range.endInclusive), onChange, it, valueRange = range, steps = steps.coerceAtLeast(0),
            // It still stops at every step, without forty dots to say so.
            track = { state -> SliderDefaults.Track(state, drawStopIndicator = null, drawTick = { _, _ -> }, trackCornerSize = Dp.Unspecified) },
        )
    }
    val reading: @Composable () -> Unit = {
        Text(
            valueText,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.padding(start = 12.dp).widthIn(min = 52.dp),
        )
        val isChanged = abs(value - default) > (range.endInclusive - range.start) * 0.004f
        val shown by animateFloatAsState(if (isChanged) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "quickReset")
        Box(Modifier.size(36.dp)) {
            if (shown > 0.01f) IconButton(
                onClick = { onChange(default) },
                enabled = isChanged,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp).graphicsLayer {
                    scaleX = shown
                    scaleY = shown
                    alpha = shown.coerceIn(0f, 1f)
                    rotationZ = (shown - 1f) * 120f
                },
            ) {
                Icon(Icons.Rounded.RestartAlt, str("pref_lyrics_reset"), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    QuickRow(shape) {
        if (LocalQuickIsWide.current) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuickTitle(icon, title, subtitle)
                Spacer(Modifier.width(16.dp))
                slider(Modifier.weight(1.1f))
                reading()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QuickTitle(icon, title, subtitle)
                reading()
            }
            slider(Modifier.fillMaxWidth())
        }
    }
}

/** A choice between a few things, under its title. */
@Composable
internal fun QuickChoice(shape: Shape, icon: ImageVector, title: String, content: @Composable () -> Unit) {
    QuickRow(shape) {
        Row(verticalAlignment = Alignment.CenterVertically) { QuickTitle(icon, title) }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
internal fun <T> QuickButtons(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    icon: ((T) -> ImageVector)? = null,
    onSelect: (T) -> Unit,
) {
    ExpressiveConnectedButtonGroup(
        options = options,
        selectedOption = selected,
        onOptionSelected = onSelect,
        fillMaxWidth = true,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        iconProvider = icon?.let { pick -> { Icon(pick(it), null, Modifier.size(18.dp)) } },
        labelProvider = {
            Text(
                label(it),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/** A thing to turn on or off at a glance: round and filled once it is on, squarer and quiet while it is off. */
@Composable
internal fun QuickTile(icon: ImageVector, title: String, isOn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val isHovered by interaction.collectIsHoveredAsState()
    val corner by animateDpAsState(
        when {
            isPressed -> 12.dp
            isOn -> 36.dp
            isHovered -> 24.dp
            else -> 18.dp
        },
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        label = "quickTile",
    )
    Surface(
        checked = isOn,
        onCheckedChange = { onClick() },
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = animatePaletteColor(isOn, scheme.primary, scheme.surfaceContainerHigh, label = "quickTileFill"),
        contentColor = animatePaletteColor(isOn, scheme.onPrimary, scheme.onSurface, label = "quickTileInk"),
        modifier = modifier.semantics { role = Role.Switch },
    ) {
        Column(
            Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(26.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The offset: what this panel is opened for most. The value sits between the steps that move it either way. */
@Composable
internal fun QuickSync(viewModel: PlayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    val offsetMs = viewModel.lyricsOffset
    val sync = viewModel.lyricsSync
    val hasPoints = sync.isTwoPoint || sync.anchorMs > 0L
    var isDriftOpen by remember { mutableStateOf(hasPoints) }
    val drift: @Composable () -> Unit = {
        val turn by animateFloatAsState(if (isDriftOpen) 180f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "drift")
        TextButton(onClick = { isDriftOpen = !isDriftOpen }, shapes = ButtonDefaults.shapes()) {
            Text(str("lyrics_sync_drift_title"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.padding(start = 4.dp).size(18.dp).graphicsLayer { rotationZ = turn })
        }
    }
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp).animateContentSize(spring(0.8f, Spring.StiffnessMediumLow))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(Icons.Rounded.Timer, MaterialShapes.Cookie9Sided.toShape(), size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Text(str("lyrics_sync"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (LocalQuickIsWide.current) drift()
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable
                fun step(ms: Long, label: String) = FilledTonalButton(
                    onClick = { viewModel.adjustLyricsOffset(ms) },
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false) }
                step(-1000L, "−1 s")
                step(-100L, String.format("−%.1f s", 0.1f))
                Surface(
                    onClick = { viewModel.resetLyricsOffset() },
                    enabled = offsetMs != 0L,
                    shape = RoundedCornerShape(16.dp),
                    color = animatePaletteColor(offsetMs != 0L, scheme.primary, scheme.surfaceContainerHighest, label = "offset"),
                    contentColor = animatePaletteColor(offsetMs != 0L, scheme.onPrimary, scheme.onSurface, label = "offsetInk"),
                    modifier = Modifier.weight(1.4f).height(52.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (offsetMs > 0) "+" else "") + String.format("%.2f s", offsetMs / 1000f),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (offsetMs != 0L) Icon(Icons.Rounded.RestartAlt, str("pref_lyrics_reset"), Modifier.padding(start = 6.dp).size(18.dp))
                    }
                }
                step(100L, String.format("+%.1f s", 0.1f))
                step(1000L, "+1 s")
            }
            if (!LocalQuickIsWide.current) drift()
            if (isDriftOpen) {
                Spacer(Modifier.height(14.dp))
                DriftSync(viewModel)
            }
        }
    }
}

/**
 * Two points for lyrics that drift apart over the song (issue #66): synced at the start, seconds off by the end.
 *
 * Pinning keeps whatever offset the lyrics have at that moment, so the steps are the natural ones: sync the start
 * with the buttons above and pin it, go near the end, pin it, sync it there. Between the points the offset moves
 * evenly. Once both are set, the buttons above change the point nearer to where you are, so fixing the end later
 * does not undo the start.
 */
@Composable
private fun DriftSync(viewModel: PlayerViewModel) {
    val sync = viewModel.lyricsSync
    val format = { ms: Long -> (if (ms > 0) "+" else "") + String.format("%.1f s", ms / 1000f) }
    Text(
        str("lyrics_sync_drift_hint"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val startSet = sync.isTwoPoint || sync.anchorMs > 0L
        OutlinedButton(
            onClick = { viewModel.pinLyricsSyncStart() },
            shapes = ButtonDefaults.shapes(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (startSet) str("lyrics_sync_point_start", com.alananasss.kittytune.utils.makeTimeString(sync.anchorMs))
                else str("lyrics_sync_pin_start"),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
        val endAt = sync.endAtMs
        val tooClose = str("lyrics_sync_end_too_close")
        if (endAt != null) {
            Button(
                onClick = { if (!viewModel.pinLyricsSyncEnd()) com.alananasss.kittytune.core.Toaster.show(tooClose) },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    str("lyrics_sync_point_end", com.alananasss.kittytune.utils.makeTimeString(endAt)),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        } else {
            OutlinedButton(
                onClick = { if (!viewModel.pinLyricsSyncEnd()) com.alananasss.kittytune.core.Toaster.show(tooClose) },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(str("lyrics_sync_pin_end"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        AnimatedVisibility(sync.isTwoPoint) {
            com.alananasss.kittytune.ui.common.Tip(str("lyrics_sync_single")) {
                IconButton(onClick = { viewModel.clearLyricsSyncEnd() }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Close, str("lyrics_sync_single"))
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    // What the two points are doing, shown only while they are set.
    if (sync.isTwoPoint) {
        Text(
            text = str(
                "lyrics_sync_drift_active",
                format(sync.offsetMs),
                com.alananasss.kittytune.utils.makeTimeString(sync.anchorMs),
                format(sync.endOffsetMs ?: 0L),
                com.alananasss.kittytune.utils.makeTimeString(sync.endAtMs ?: 0L),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
    }
}

/** Where the translation of this song stands and the button to have it done, finished or done again (issue #215). */
@Composable
internal fun QuickTranslationStatus(shape: Shape, icon: ImageVector, viewModel: PlayerViewModel) {
    val status = viewModel.lyricsTranslationStatus
    val service = status.serviceLabel
    val line = when (status.stage) {
        LyricsTranslationStatus.Stage.OFF -> str("translation_status_nolyrics")
        LyricsTranslationStatus.Stage.WAITING -> str("translation_status_waiting")
        LyricsTranslationStatus.Stage.WORKING ->
            if (status.done > 0) str("translation_status_working_count", service, status.done, status.wanted) else str("translation_status_working", service)
        LyricsTranslationStatus.Stage.NOTHING -> str("translation_status_nothing")
        LyricsTranslationStatus.Stage.DONE -> when {
            status.allFromSource -> str("translation_status_source")
            status.fromSource > 0 -> str("translation_status_mixed", service)
            else -> str("translation_status_done", service)
        }
        LyricsTranslationStatus.Stage.PARTIAL -> str("translation_status_partial", status.done, status.wanted)
        LyricsTranslationStatus.Stage.FAILED -> str("translation_status_failed")
    }
    QuickRow(shape) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuickTitle(icon, str("translation_status_title"), line)
            if (status.stage != LyricsTranslationStatus.Stage.OFF && status.stage != LyricsTranslationStatus.Stage.WORKING) {
                Spacer(Modifier.width(12.dp))
                FilledTonalButton(onClick = { viewModel.translateLyricsNow() }, shapes = ButtonDefaults.shapes()) {
                    Text(
                        str(
                            when (status.stage) {
                                LyricsTranslationStatus.Stage.PARTIAL, LyricsTranslationStatus.Stage.FAILED -> "btn_retry"
                                LyricsTranslationStatus.Stage.DONE -> "translation_again"
                                else -> "translation_now"
                            },
                        ),
                    )
                }
            }
        }
        status.failure?.let {
            Text(
                str(it.messageKey, service),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 38.dp, top = 4.dp),
            )
        }
    }
}
