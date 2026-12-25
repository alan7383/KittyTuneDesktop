package com.alananasss.kittytune.ui.player

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.alananasss.kittytune.audio.ai.stems.Stem
import com.alananasss.kittytune.audio.ai.stems.StemMixer
import com.alananasss.kittytune.audio.ai.stems.StemSeparator
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.SettingsSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The stem mixer (tester's list, 95): the song split into vocals, drums, bass and the rest, each with its own
 * level, like the stem-splitting sites but live, on the song that plays.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun StemMixerDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val state by StemSeparator.state.collectAsState()
    val download by StemSeparator.model.collectAsState()
    val trackId = viewModel.currentTrack?.id
    val modelReady = download is StemSeparator.ModelState.Ready
    val available = remember { StemSeparator.hasEnoughMemory() }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    // State progresses once per inference chunk; remeasure only when its stage changes.
    LaunchedEffect(state::class, trackId) { cacheBytes = withContext(Dispatchers.IO) { StemSeparator.cacheBytes() } }
    val key = com.alananasss.kittytune.data.MusicManager.player.activeEngine.stemTrackKey()?.takeIf { it.trackId == trackId }
    val completedKey by produceState<com.alananasss.kittytune.audio.ai.stems.StemCacheKey?>(null, key, state::class) {
        value = key?.takeIf { withContext(Dispatchers.IO) { StemSeparator.isComplete(it) } }
    }
    val complete = key != null && completedKey == key

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(32.dp), color = scheme.surfaceContainer, modifier = Modifier.width(520.dp)) {
            Column(Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Waves, null, tint = scheme.onTertiaryContainer) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(str("stems_title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(statusText(state, trackId, modelReady, available, complete), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    SettingsSwitch(
                        checked = StemMixer.enabled,
                        onCheckedChange = viewModel::setStemMixerEnabled,
                        enabled = available && modelReady,
                    )
                    IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, str("btn_close")) }
                }

                val s = state
                if (s is StemSeparator.State.Separating && s.trackId == trackId) {
                    Spacer(Modifier.height(12.dp))
                    LinearWavyProgressIndicator(progress = { s.done.toFloat() / s.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
                } else if (s is StemSeparator.State.Preparing && s.trackId == trackId) {
                    Spacer(Modifier.height(12.dp))
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (!available) {
                    Spacer(Modifier.height(16.dp))
                    Text(str("stems_unavailable"), color = scheme.error)
                } else if (!modelReady) {
                    Spacer(Modifier.height(16.dp))
                    Text(str("stems_model_needed"), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    val d = download
                    if (d is StemSeparator.ModelState.Downloading) {
                        LinearWavyProgressIndicator(progress = { d.progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        if (d is StemSeparator.ModelState.Failed) {
                            Text(d.message, color = scheme.error, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                        }
                        Button(onClick = { StemSeparator.downloadModel() }, shapes = ButtonDefaults.shapes()) {
                            Text(str("stems_download_model"))
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Stem.entries.forEach { stem -> StemRow(stem, enabled = StemMixer.enabled) }

                Spacer(Modifier.height(10.dp))
                Text(str("stems_presets"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StemMixer.Preset.entries.forEach { preset ->
                        val selected = StemMixer.gains == preset.values
                        FilterChip(
                            selected = selected,
                            onClick = {
                                StemMixer.setAll(preset.values)
                                if (!StemMixer.enabled && available && modelReady) {
                                    viewModel.setStemMixerEnabled(true)
                                }
                            },
                            label = { Text(str("stems_preset_" + preset.name.lowercase())) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                            } else null,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        str("stems_cache", "%.0f".format(cacheBytes / 1_048_576.0)),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { StemSeparator.clearCache(); cacheBytes = 0 }, shapes = ButtonDefaults.shapes()) {
                        Text(str("stems_clear_cache"))
                    }
                }
            }
        }
    }
}

private fun statusText(state: StemSeparator.State, trackId: Long?, modelReady: Boolean, available: Boolean, complete: Boolean): String = when {
    !available -> str("stems_unavailable_short")
    !modelReady -> str("stems_model_needed_short")
    !StemMixer.enabled -> str("stems_off")
    complete -> str("stems_ready")
    state is StemSeparator.State.Preparing && state.trackId == trackId -> str("stems_preparing")
    state is StemSeparator.State.Separating && state.trackId == trackId -> str("stems_separating", state.done, state.total)
    state is StemSeparator.State.Failed && state.trackId == trackId -> str("stems_failed", state.message)
    else -> str("stems_waiting")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StemRow(stem: Stem, enabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val level = StemMixer.gains[stem.ordinal]
    val (icon, label) = stemLook(stem)
    val muted = level == 0f
    val tint by animateColorAsState(if (muted) scheme.outline else scheme.primary, label = "stemTint")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(90.dp))
        Slider(
            value = level,
            onValueChange = { StemMixer.setGain(stem, (it * 20).toInt() / 20f) },
            valueRange = 0f..1.5f,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text("${(level * 100).toInt()} %", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(48.dp).padding(start = 6.dp))
        IconToggleButton(
            checked = muted,
            onCheckedChange = { StemMixer.setGain(stem, if (it) 0f else 1f) },
            enabled = enabled,
        ) {
            Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, str("stems_mute"))
        }
    }
}

private fun stemLook(stem: Stem): Pair<ImageVector, String> = when (stem) {
    Stem.VOCALS -> Icons.Rounded.Mic to str("stems_vocals")
    Stem.DRUMS -> Icons.Rounded.Album to str("stems_drums")
    Stem.BASS -> Icons.Rounded.Waves to str("stems_bass")
    Stem.OTHER -> Icons.Rounded.Piano to str("stems_other")
}
