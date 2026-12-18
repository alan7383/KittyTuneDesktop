package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.share.CopyLink

/**
 * Settings › Sharing › Share links: how "Copy link" builds a SoundCloud link. The choices are the
 * ones the official app makes on every share (it always shortens and always signs), here left to
 * the user, plus the share text the app puts in front of the link and whether to ask each time.
 */
@Composable
internal fun SharingLinksPage() {
    var shorten by remember { mutableStateOf(CopyLink.shorten) }
    var attachName by remember { mutableStateOf(CopyLink.attachName) }
    var withText by remember { mutableStateOf(CopyLink.withText) }
    var askEachTime by remember { mutableStateOf(CopyLink.askEachTime) }
    val signedIn = !TokenManager.isGuestMode()
    val username = remember { PlayerPreferences().getCachedUsername() }

    SettingsGroup(
        title = str("settings_sharing_links"),
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("share_link_shorten"),
                    subtitle = str("share_link_shorten_desc"),
                    icon = Icons.Rounded.Link,
                    hasSwitch = true,
                    switchState = shorten,
                    onSwitchChange = { shorten = it; CopyLink.shorten = it },
                    highlightKey = "share_link_shorten",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("share_link_attach_name"),
                    subtitle = if (signedIn) str("share_link_attach_name_desc", username ?: str("me_artist")) else str("share_link_attach_name_guest"),
                    icon = Icons.Rounded.Badge,
                    hasSwitch = true,
                    switchState = attachName && signedIn,
                    onSwitchChange = { attachName = it; CopyLink.attachName = it },
                    enabled = signedIn,
                    highlightKey = "share_link_attach_name",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("share_link_with_text"),
                    subtitle = str("share_link_with_text_desc"),
                    icon = Icons.Rounded.Notes,
                    hasSwitch = true,
                    switchState = withText,
                    onSwitchChange = { withText = it; CopyLink.withText = it },
                    highlightKey = "share_link_with_text",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("share_link_ask"),
                    subtitle = str("share_link_ask_desc"),
                    icon = Icons.Rounded.TouchApp,
                    hasSwitch = true,
                    switchState = askEachTime,
                    onSwitchChange = { askEachTime = it; CopyLink.askEachTime = it },
                    highlightKey = "share_link_ask",
                )
            },
        ),
    )
}
