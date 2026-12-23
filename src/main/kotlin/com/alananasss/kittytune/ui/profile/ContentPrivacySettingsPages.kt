package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicVideo
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem

/** One switch whose texts and highlight key all come from [key]. */
private class PreferenceSwitch(
    val key: String,
    val icon: ImageVector,
    val initial: Boolean,
    val save: (Boolean) -> Unit,
)

@Composable
private fun PreferenceSwitches(switches: List<PreferenceSwitch>) {
    SettingsGroup(
        items = switches.map { switch ->
            { shape ->
                var checked by remember { mutableStateOf(switch.initial) }
                SettingsItem(
                    shape = shape,
                    title = str(switch.key),
                    subtitle = str("${switch.key}_sub"),
                    icon = switch.icon,
                    hasSwitch = true,
                    switchState = checked,
                    onSwitchChange = {
                        checked = it
                        switch.save(it)
                    },
                    highlightKey = switch.key,
                )
            }
        },
    )
}

/** Content and privacy → Search results: what a search leaves out. */
@Composable
internal fun SearchResultsSettingsPage() {
    val prefs = remember { PlayerPreferences() }
    PreferenceSwitches(
        listOf(
            PreferenceSwitch("pref_verified_filter", Icons.Rounded.Verified, prefs.getVerifiedFilterEnabled(), prefs::setVerifiedFilterEnabled),
            PreferenceSwitch("pref_hide_video_songs", Icons.Rounded.MusicVideo, prefs.getHideVideoSongs(), prefs::setHideVideoSongs),
            PreferenceSwitch("pref_hide_youtube_shorts", Icons.Rounded.VisibilityOff, prefs.getHideYoutubeShorts(), prefs::setHideYoutubeShorts),
        ),
    )
}

/** Content and privacy → History: what the app stops remembering. */
@Composable
internal fun HistorySettingsPage() {
    val prefs = remember { PlayerPreferences() }
    PreferenceSwitches(
        listOf(
            PreferenceSwitch("pref_pause_listen_history", Icons.Rounded.History, prefs.getPauseListenHistory(), prefs::setPauseListenHistory),
            PreferenceSwitch("pref_pause_search_history", Icons.Rounded.SearchOff, prefs.getPauseSearchHistory(), prefs::setPauseSearchHistory),
        ),
    )
}
