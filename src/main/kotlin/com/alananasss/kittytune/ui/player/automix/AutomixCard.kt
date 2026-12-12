package com.alananasss.kittytune.ui.player.automix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.audio.automix.AutomixManager
import com.alananasss.kittytune.audio.automix.MixTransitionPresets
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.mix.MixModePref
import com.alananasss.kittytune.data.together.Together
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.core.str
import kotlinx.coroutines.delay

/**
 * Automix, in the effects (tester's list, 75 and 70). It replaces the floating "AUTOMIX HUD" that sat over the
 * page and the full-screen player in debug monospace: here it covers nothing, and it is something to use:
 *
 *  - the switch, with what Automix is doing right now in words (analysing, transition in 12 s, mixing);
 *  - the two decks, what is playing and what comes in, each with its tempo and Camelot key;
 *  - the transition style, Auto or one picked for every transition (the engine had the override, nothing set it);
 *  - Mix mode on your own playlists, which was a toggle in each playlist's toolbar.
 *
 * The technical numbers (confidence, overlap, tempo and pitch ratios) stay behind the existing "Automix details"
 * setting.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AutomixCard(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val prefs = remember { PlayerPreferences() }
    val enabled by remember { prefs.automixEnabledFlow() }.collectAsState(initial = prefs.getAutomixEnabled())
    val showDetails by AutomixManager.isDebugOverlayVisible.collectAsState()
    val dbg by AutomixManager.automixDebugInfo.collectAsState()
    val isAutomixing by AutomixManager.isAutomixing.collectAsState()
    val beatsLeft by AutomixManager.mixBeatsLeft.collectAsState()
    val mixMode by MixModePref.enabled.collectAsState()
    val scheme = MaterialTheme.colorScheme

    // The countdown is the only thing here that changes by itself; it is read four times a second, not every frame.
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled, dbg?.triggerTimeMs) {
        while (enabled && dbg?.triggerTimeMs != null) {
            positionMs = viewModel.uiCurrentPosition
            delay(250)
        }
    }

    val info = dbg
    val mixing = isAutomixing || (beatsLeft ?: 0) > 0
    val trigger = info?.triggerTimeMs
    val ready = trigger != null && !mixing
    val analyzing = info?.status?.startsWith("Analyzing", ignoreCase = true) == true
    val remainingS = if (trigger != null) ((trigger - positionMs) / 1000).coerceAtLeast(0) else null

    val statusText = when {
        !enabled -> str("automix_state_off")
        mixing -> str("automix_state_mixing")
        ready && remainingS != null -> str("automix_state_ready", remainingS.toInt())
        analyzing -> str("automix_state_analyzing")
        else -> str("automix_state_waiting")
    }
    val accent by animateColorAsState(
        when {
            !enabled -> scheme.outline
            mixing -> scheme.tertiary
            ready -> scheme.primary
            else -> scheme.secondary
        },
        label = "automixAccent",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(str("automix"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { if (Together.mayChangeAutomix()) prefs.setAutomixEnabled(it) },
                )
            }

            AnimatedVisibility(
                visible = enabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    // The two decks.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AutomixDeck(
                            label = str("automix_deck_now"),
                            title = info?.outTitle ?: viewModel.uiCurrentTrack?.title,
                            bpm = info?.outBpm,
                            camelot = info?.outCamelot,
                            highlighted = !mixing,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.padding(horizontal = 6.dp).size(18.dp),
                        )
                        AutomixDeck(
                            label = str("automix_deck_next"),
                            title = info?.inTitle,
                            bpm = info?.inBpm,
                            camelot = info?.inCamelot,
                            highlighted = mixing,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // How far the transition is: a wave while it plays, the last 30 s counting down before it.
                    val progress by animateFloatAsState(
                        when {
                            mixing -> 1f
                            remainingS != null -> 1f - (remainingS.coerceAtMost(30) / 30f)
                            else -> 0f
                        },
                        label = "automixProgress",
                    )
                    if (mixing || ready) {
                        Spacer(Modifier.height(14.dp))
                        if (mixing) {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
                        } else {
                            LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = accent)
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(str("automix_style"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    var override by remember { mutableStateOf(AutomixManager.transitionStyleOverride) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MixTransitionPresets.MixTransitionStyle.entries.forEach { style ->
                            val selected = if (style == MixTransitionPresets.MixTransitionStyle.AUTO) override == null || override == style else override == style
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (style == MixTransitionPresets.MixTransitionStyle.AUTO) null else style
                                    AutomixManager.setTransitionStyleOverride(next)
                                    override = next
                                },
                                label = { Text(style.title) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                } else null,
                            )
                        }
                    }

                    if (showDetails && info != null) {
                        Spacer(Modifier.height(12.dp))
                        val details = listOfNotNull(
                            info.status.takeIf { it.isNotBlank() },
                            info.outConfidence?.let { "out %.0f%%".format(it * 100f) },
                            info.inConfidence?.let { "in %.0f%%".format(it * 100f) },
                            info.overlapMs?.let { "overlap %.1fs".format(it / 1000f) },
                            info.tempoRatio?.takeIf { it != 1f }?.let { "tempo ×%.3f".format(it) },
                            info.pitchRatio?.takeIf { it != 1f }?.let { "pitch ×%.3f".format(it) },
                            beatsLeft?.let { "$it beats" },
                        ).joinToString(" · ")
                        Text(
                            details,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(str("mix_mode_setting"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(str("mix_mode_setting_desc"), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = mixMode, onCheckedChange = { MixModePref.set(it) })
            }
        }
    }
}

/** One side of the transition: what it is, its tempo and its Camelot key, in the wheel's colour. */
@Composable
private fun AutomixDeck(
    label: String,
    title: String?,
    bpm: Float?,
    camelot: String?,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(if (highlighted) scheme.secondaryContainer else scheme.surfaceContainerHighest, label = "deck")
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            title ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                bpm?.let { "%.0f BPM".format(it) } ?: "— BPM",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            if (camelot != null) {
                Spacer(Modifier.width(6.dp))
                val wheel = camelotColor(camelot)
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(wheel.copy(alpha = 0.22f)).padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(camelot, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = wheel)
                }
            }
        }
    }
}

/** The Camelot wheel's usual colours: one hue per hour, 1 to 12. */
private fun camelotColor(code: String): Color {
    val hour = code.dropLast(1).toIntOrNull() ?: return Color(0xFF9E9E9E)
    val hue = ((hour - 1) * 30f + 150f) % 360f
    return Color.hsv(hue, 0.55f, 0.95f)
}
