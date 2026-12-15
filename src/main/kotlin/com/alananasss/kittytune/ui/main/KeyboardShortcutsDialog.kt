@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.BackgroundPlaybackShortcuts
import com.alananasss.kittytune.core.PlaybackShortcut
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.profile.artistGroupShape

/** One shortcut: its keys ("shift + →", "G then L") and what it does. */
private data class Shortcut(val keys: String, val actionKey: String)

/** A group of shortcuts with the icon of what they are about. */
private data class ShortcutSection(val titleKey: String, val icon: ImageVector, val shortcuts: List<Shortcut>)

private val SECTIONS = listOf(
    ShortcutSection("shortcut_section_playback", Icons.Rounded.PlayArrow, listOf(
        Shortcut("shortcut_key_space", "shortcut_play_pause"),
        Shortcut("shift + →", "shortcut_next_track"),
        Shortcut("shift + ←", "shortcut_prev_track"),
        Shortcut("→", "shortcut_seek_forward"),
        Shortcut("←", "shortcut_seek_backward"),
        Shortcut("0…9", "shortcut_seek_position"),
        Shortcut("shift + S", "shortcut_shuffle"),
        Shortcut("shift + L", "shortcut_repeat"),
    )),
    ShortcutSection("shortcut_section_volume", Icons.Rounded.VolumeUp, listOf(
        Shortcut("shift + ↑", "shortcut_vol_up"),
        Shortcut("shift + ↓", "shortcut_vol_down"),
        Shortcut("M", "shortcut_mute"),
    )),
    ShortcutSection("shortcut_section_track", Icons.Rounded.MusicNote, listOf(
        Shortcut("L", "shortcut_like"),
        Shortcut("R", "shortcut_repost"),
        Shortcut("P", "shortcut_nav_now_playing"),
        Shortcut("Q", "shortcut_show_queue"),
    )),
    ShortcutSection("shortcut_section_navigation", Icons.Rounded.Explore, listOf(
        Shortcut("S", "shortcut_search"),
        Shortcut("G then L", "shortcut_nav_likes"),
        Shortcut("G then C", "shortcut_nav_library"),
        Shortcut("G then H", "shortcut_nav_history"),
        Shortcut("G then S", "shortcut_nav_feed"),
        Shortcut("G then P", "shortcut_nav_profile"),
        Shortcut("H", "shortcut_show_shortcuts"),
    )),
)

/**
 * The keyboard shortcuts, in the app's language: a header with the keyboard in a cookie, the shortcuts that work
 * with the window in the background first (a settings row to switch them on, then their keys), and the others in
 * four groups, playback, volume, the track and getting around, each opened by its shelf badge and laid out as one
 * block of rows with wide outer corners. Keys are drawn as keycaps.
 */
@Composable
fun KeyboardShortcutsDialog(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.widthIn(max = 920.dp).padding(24.dp),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Keyboard, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp)) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(str("keyboard_shortcuts_title"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Keycap("H")
                            Spacer(Modifier.width(6.dp))
                            Text(str("shortcut_show_shortcuts"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }
                if (BackgroundPlaybackShortcuts.isSupported) {
                    Spacer(Modifier.height(8.dp))
                    BackgroundShortcutSettings()
                }
                Spacer(Modifier.height(12.dp))
                // Two columns of groups, balanced by length: playback and the track on the left, the rest on the right.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        SectionBlock(SECTIONS[0], 0)
                        SectionBlock(SECTIONS[2], 2)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        SectionBlock(SECTIONS[1], 1)
                        SectionBlock(SECTIONS[3], 3)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionBlock(section: ShortcutSection, accentIndex: Int) {
    val accent = shelfAccent(accentIndex)
    Column {
        Row(Modifier.padding(start = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(accent.shape).background(accent.container), contentAlignment = Alignment.Center) {
                Icon(section.icon, null, tint = accent.onContainer, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(str(section.titleKey), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            section.shortcuts.forEachIndexed { i, s -> ShortcutRow(s.keys, str(s.actionKey), artistGroupShape(i, section.shortcuts.size, outer = 20.dp)) }
        }
    }
}

/** A key, drawn as a keycap: a raised tonal tile with a darker lip at its foot. */
@Composable
private fun Keycap(label: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 28.dp)
            .widthIn(min = 28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.outlineVariant)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.surfaceContainerHighest)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1)
    }
}

/** The keys of a shortcut as keycaps, "+" between keys pressed together and "then" between keys in turn. */
@Composable
private fun KeyCombo(keys: String) {
    val then = " then " in keys
    val parts = keys.split(" + ", " then ").map { if (it.startsWith("shortcut_key_")) str(it) else if (it == "shift") str("shortcut_key_shift") else it }
    Row(verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, p ->
            Keycap(p)
            if (i < parts.lastIndex) {
                Text(
                    if (then) str("shortcut_key_then") else "+",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ShortcutRow(keys: String, description: String, shape: Shape) {
    Row(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        KeyCombo(keys)
    }
}

/** The shortcuts that work while the window is in the background (Windows), behind a settings row. */
@Composable
private fun BackgroundShortcutSettings() {
    val prefs = remember { PlayerPreferences() }
    val enabled by prefs.backgroundPlaybackShortcutsFlow().collectAsState(initial = prefs.getBackgroundPlaybackShortcuts())
    val unavailable by BackgroundPlaybackShortcuts.unavailable.collectAsState()
    com.alananasss.kittytune.ui.common.SettingsGroup(
        horizontalPadding = 0.dp,
        items = listOf { shape ->
            com.alananasss.kittytune.ui.common.SettingsItem(
                shape = shape,
                title = str("shortcut_background_title"),
                subtitle = str("shortcut_background_sub"),
                icon = Icons.Rounded.Window,
                hasSwitch = true,
                switchState = enabled,
                onSwitchChange = prefs::setBackgroundPlaybackShortcuts,
            )
        },
    )
    if (enabled) {
        val modifiers = "Ctrl + Alt + ${str("shortcut_key_shift")}"
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            PlaybackShortcut.entries.forEachIndexed { i, shortcut ->
                ShortcutRow("$modifiers + ${str(shortcut.keyLabel)}", str(shortcut.actionLabel), artistGroupShape(i, PlaybackShortcut.entries.size, outer = 20.dp))
            }
        }
        if (unavailable.isNotEmpty()) {
            Text(
                text = str("shortcut_background_unavailable", unavailable.joinToString(", ") { str(it.keyLabel) }),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }
    }
}
