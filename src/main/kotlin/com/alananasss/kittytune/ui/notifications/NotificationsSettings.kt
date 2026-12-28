package com.alananasss.kittytune.ui.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.notifications.ActivityFilter
import com.alananasss.kittytune.data.notifications.NotificationPreference
import com.alananasss.kittytune.data.notifications.NotificationsRepository
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.messages.setSidebarRowVisible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun prefIcon(key: String): ImageVector = when (key) {
    "likes" -> Icons.Rounded.Favorite
    "reposts" -> Icons.Rounded.Repeat
    "follows" -> Icons.Rounded.PersonAdd
    "comments" -> Icons.AutoMirrored.Rounded.Comment
    "messages" -> Icons.Rounded.Forum
    "newContent" -> Icons.Rounded.NewReleases
    "recommendations" -> Icons.Rounded.Recommend
    "productUpdates" -> Icons.Rounded.Update
    "surveys" -> Icons.Rounded.Poll
    "tips" -> Icons.Rounded.Lightbulb
    else -> Icons.Rounded.Campaign
}

/**
 * Everything about notifications that can be set, in the settings pages' own rows and switches:
 *  - on this computer: system notifications, which kinds come up, and the sidebar row;
 *  - what SoundCloud itself sends by e-mail and to its phone app, the same switches as in its app
 *    (api-mobile /notification_preferences), saved on the account.
 */
@Composable
internal fun NotificationsSettings(modifier: Modifier = Modifier) {
    val prefs = remember { PlayerPreferences() }
    val scope = rememberCoroutineScope()
    val notify by prefs.activityNotificationsFlow().collectAsState(initial = prefs.getActivityNotificationsEnabled())
    val releases by prefs.releaseNotificationsFlow().collectAsState(initial = prefs.getReleaseNotificationsEnabled())
    val kinds by prefs.activityNotificationKindsFlow().collectAsState(initial = prefs.getActivityNotificationKinds())
    val layout by prefs.sidebarNavLayoutFlow().collectAsState(initial = prefs.getSidebarNavLayout())
    val inSidebar = layout.firstOrNull { it.key == PlayerPreferences.SIDEBAR_NAV_NOTIFICATIONS }?.isVisible == true
    var remote by remember { mutableStateOf<List<NotificationPreference>?>(null) }
    var remoteSaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { remote = NotificationsRepository.preferences() }

    fun setRemote(key: String, mail: Boolean? = null, mobile: Boolean? = null) {
        if (remoteSaving) return
        val before = remote ?: return
        val after = before.map { if (it.key == key) it.copy(mail = mail ?: it.mail, mobile = mobile ?: it.mobile) else it }
        if (after == before) return
        remote = after
        remoteSaving = true
        scope.launch {
            try {
                if (!NotificationsRepository.savePreferences(after)) {
                    remote = before
                    com.alananasss.kittytune.core.Toaster.show(str("notifications_settings_save_failed"))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                remoteSaving = false
            }
        }
    }

    val kindRows = listOf(
        Triple(ActivityFilter.LIKE, Icons.Rounded.Favorite, "notifications_filter_likes"),
        Triple(ActivityFilter.REPOST, Icons.Rounded.Repeat, "notifications_filter_reposts"),
        Triple(ActivityFilter.FOLLOW, Icons.Rounded.PersonAdd, "notifications_filter_follows"),
        Triple(ActivityFilter.COMMENT, Icons.AutoMirrored.Rounded.Comment, "notifications_filter_comments"),
        Triple(ActivityFilter.REACTION, Icons.Rounded.EmojiEmotions, "notifications_filter_reactions"),
    )

    Column(modifier.fillMaxWidth()) {
        SettingsGroup(
            title = str("notifications_settings_computer"),
            horizontalPadding = 0.dp,
            items = buildList<@Composable (Shape) -> Unit> {
                add { shape ->
                    SettingsItem(shape, str("notifications_setting_system"), str("notifications_setting_system_sub"),
                        icon = Icons.Rounded.Notifications, hasSwitch = true, switchState = notify,
                        onSwitchChange = { prefs.setActivityNotificationsEnabled(it) })
                }
                add { shape ->
                    SettingsItem(shape, str("notifications_filter_releases"), str("notifications_filter_releases_sub"),
                        icon = Icons.Rounded.NewReleases, hasSwitch = true, enabled = notify, switchState = releases,
                        onSwitchChange = { prefs.setReleaseNotificationsEnabled(it) })
                }
                kindRows.forEach { (f, icon, label) ->
                    add { shape ->
                        SettingsItem(shape, str(label), null, icon = icon, hasSwitch = true, enabled = notify,
                            switchState = f.name in kinds,
                            onSwitchChange = { on -> prefs.setActivityNotificationKinds(if (on) kinds + f.name else kinds - f.name) })
                    }
                }
                add { shape ->
                    SettingsItem(shape, str("messages_setting_sidebar"), str("notifications_setting_sidebar_sub"),
                        icon = Icons.Rounded.ViewSidebar, hasSwitch = true, switchState = inSidebar,
                        onSwitchChange = { show -> setSidebarRowVisible(prefs, PlayerPreferences.SIDEBAR_NAV_NOTIFICATIONS, show) })
                }
            },
        )
        val loaded = remote
        if (loaded != null) {
            val mail = loaded.filter { it.mail != null }
            if (mail.isNotEmpty()) SettingsGroup(
                title = str("notifications_settings_mail"),
                horizontalPadding = 0.dp,
                items = mail.map { p ->
                    { shape: Shape ->
                        SettingsItem(shape, str("notifications_pref_${p.key}"), null, icon = prefIcon(p.key),
                            hasSwitch = true, enabled = !remoteSaving, switchState = p.mail == true, onSwitchChange = { setRemote(p.key, mail = it) })
                    }
                },
            )
            val mobile = loaded.filter { it.mobile != null }
            if (mobile.isNotEmpty()) SettingsGroup(
                title = str("notifications_settings_phone"),
                horizontalPadding = 0.dp,
                items = mobile.map { p ->
                    { shape: Shape ->
                        SettingsItem(shape, str("notifications_pref_${p.key}"), null, icon = prefIcon(p.key),
                            hasSwitch = true, enabled = !remoteSaving, switchState = p.mobile == true, onSwitchChange = { setRemote(p.key, mobile = it) })
                    }
                },
            )
        }
    }
}

