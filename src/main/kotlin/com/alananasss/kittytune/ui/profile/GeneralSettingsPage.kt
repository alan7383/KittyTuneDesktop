package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.runtime.*
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppLanguage
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem

/** Settings → General: the language, updates, the first-run setup, and what is still experimental. */
@Composable
fun GeneralSettingsPage() {
    val prefs = remember { PlayerPreferences() }
    var appLanguage by remember { mutableStateOf(prefs.getAppLanguage()) }
    var autoUpdate by remember { mutableStateOf(prefs.getAutoUpdateEnabled()) }
    var playlistOverflowParts by remember { mutableStateOf(prefs.getPlaylistOverflowPartsEnabled()) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val languages = listOf(
        AppLanguage.SYSTEM,
        AppLanguage.ENGLISH,
        AppLanguage.RUSSIAN,
        AppLanguage.FRENCH,
        AppLanguage.GERMAN,
        AppLanguage.HUNGARIAN,
        AppLanguage.VIETNAMESE,
        AppLanguage.TURKISH,
        AppLanguage.BRAZILIAN_PORTUGUESE,
    ).map { it to str(it.labelKey) }

    if (showLanguageDialog) {
        ChoiceDialog(
            title = str("pref_language"),
            options = languages,
            selected = appLanguage,
            onSelect = {
                prefs.setAppLanguage(it)
                appLanguage = it
                Strings.appLanguage = it.code
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    SettingsGroup(
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_language"),
                    highlightKey = "pref_language",
                    subtitle = languages.first { it.first == appLanguage }.second,
                    icon = Icons.Rounded.Translate,
                    onClick = { showLanguageDialog = true },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_auto_update"),
                    subtitle = str("pref_auto_update_subtitle"),
                    icon = Icons.Rounded.SystemUpdate,
                    hasSwitch = true,
                    switchState = autoUpdate,
                    onSwitchChange = {
                        autoUpdate = it
                        prefs.setAutoUpdateEnabled(it)
                    },
                    highlightKey = "pref_auto_update",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("onboard_replay"),
                    highlightKey = "onboard_replay",
                    subtitle = str("onboard_replay_body"),
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    onClick = { com.alananasss.kittytune.ui.setup.SetupLauncher.requested = true },
                )
            },
        ),
    )

    SettingsGroup(
        title = str("settings_experimental_title"),
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_playlist_overflow_parts"),
                    subtitle = str("pref_playlist_overflow_parts_sub"),
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    hasSwitch = true,
                    switchState = playlistOverflowParts,
                    onSwitchChange = {
                        playlistOverflowParts = it
                        prefs.setPlaylistOverflowPartsEnabled(it)
                    },
                    highlightKey = PLAYLIST_OVERFLOW_HIGHLIGHT_KEY,
                )
            },
        ),
    )
}

/** The settings row of the experimental 500+ playlists toggle, which the "playlist is full" notice opens. */
const val PLAYLIST_OVERFLOW_HIGHLIGHT_KEY = "pref_playlist_overflow_parts"
