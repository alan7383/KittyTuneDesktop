@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.messages

import androidx.compose.material.icons.rounded.Block
import com.alananasss.kittytune.ui.common.BlockedAccountsDialog
import com.alananasss.kittytune.data.AccountBlocks
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.messages.MessagesRepository
import com.alananasss.kittytune.ui.profile.artistGroupShape
import kotlinx.coroutines.launch

/**
 * Everything about messages that can be set, in one group of rows: who may write to you (SoundCloud's own
 * setting, the same as in its app), whether new messages come up as system notifications and whether those show
 * what was written, and whether Messages has a row in the sidebar. The sidebar row can also be moved with the
 * others in the settings' sidebar page.
 */
@Composable
internal fun MessagesSettingsCard(onOpenProfile: (Long) -> Unit, modifier: Modifier = Modifier) {
    var showBlocked by remember { mutableStateOf(false) }
    if (showBlocked) BlockedAccountsDialog(onOpenProfile) { showBlocked = false }
    val prefs = remember { PlayerPreferences() }
    val scope = rememberCoroutineScope()
    var fromAnyone by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { fromAnyone = MessagesRepository.allowsMessagesFromAnyone() }
    val notify by prefs.messageNotificationsFlow().collectAsState(initial = prefs.getMessageNotificationsEnabled())
    val preview by prefs.messageNotificationPreviewFlow().collectAsState(initial = prefs.getMessageNotificationPreview())
    val layout by prefs.sidebarNavLayoutFlow().collectAsState(initial = prefs.getSidebarNavLayout())
    val inSidebar = layout.firstOrNull { it.key == PlayerPreferences.SIDEBAR_NAV_MESSAGES }?.isVisible == true

    // The same rows and switches as the settings pages, so a setting looks like a setting wherever it is.
    Column(modifier.fillMaxWidth()) {
        com.alananasss.kittytune.ui.common.SettingsGroup(
            horizontalPadding = 0.dp,
            items = listOf(
                { shape ->
                    com.alananasss.kittytune.ui.common.SettingsItem(
                        shape = shape,
                        title = str("messages_setting_anyone"),
                        subtitle = str("messages_setting_anyone_sub"),
                        icon = Icons.Rounded.Lock,
                        hasSwitch = true,
                        switchState = fromAnyone == true,
                        enabled = fromAnyone != null,
                        onSwitchChange = { value ->
                            val before = fromAnyone
                            fromAnyone = value
                            scope.launch { if (!MessagesRepository.setAllowsMessagesFromAnyone(value)) fromAnyone = before }
                        },
                    )
                },
                { shape ->
                    com.alananasss.kittytune.ui.common.SettingsItem(
                        shape = shape,
                        title = str("blocked_accounts_title") + AccountBlocks.ids.size.let { if (it > 0) " ($it)" else "" },
                        subtitle = str("blocked_accounts_sub"),
                        icon = Icons.Rounded.Block,
                        onClick = { showBlocked = true },
                    )
                },
                { shape ->
                    com.alananasss.kittytune.ui.common.SettingsItem(
                        shape = shape,
                        title = str("messages_setting_notify"),
                        subtitle = str("messages_setting_notify_sub"),
                        icon = Icons.Rounded.Notifications,
                        hasSwitch = true,
                        switchState = notify,
                        onSwitchChange = { prefs.setMessageNotificationsEnabled(it) },
                    )
                },
                { shape ->
                    com.alananasss.kittytune.ui.common.SettingsItem(
                        shape = shape,
                        title = str("messages_setting_preview"),
                        subtitle = str("messages_setting_preview_sub"),
                        icon = Icons.Rounded.Visibility,
                        hasSwitch = true,
                        switchState = preview,
                        enabled = notify,
                        onSwitchChange = { prefs.setMessageNotificationPreview(it) },
                    )
                },
                { shape ->
                    com.alananasss.kittytune.ui.common.SettingsItem(
                        shape = shape,
                        title = str("messages_setting_sidebar"),
                        subtitle = str("messages_setting_sidebar_sub"),
                        icon = Icons.Rounded.ViewSidebar,
                        hasSwitch = true,
                        switchState = inSidebar,
                        onSwitchChange = { show -> setSidebarRowVisible(prefs, PlayerPreferences.SIDEBAR_NAV_MESSAGES, show) },
                    )
                },
            ),
        )
    }
}

/** Shows or hides one row of the sidebar; hiding the last visible row is refused, so the sidebar never goes empty. */
internal fun setSidebarRowVisible(prefs: PlayerPreferences, key: String, show: Boolean) {
    val updated = prefs.getSidebarNavLayout().map { if (it.key == key) it.copy(isVisible = show) else it }
    if (updated.any { it.isVisible }) prefs.setSidebarNavLayout(updated)
}
