package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.audio.OutputDevice
import com.alananasss.kittytune.audio.listOutputDevices
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.sync.ConnectManager
import com.alananasss.kittytune.data.sync.SyncPeers
import com.alananasss.kittytune.ui.profile.PairDeviceDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wraps a speaker button so a right click on it lists both local audio output devices and paired
 * KittyTune Connect devices (phone / other PCs) in one compact menu (#78).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OutputDevicePicker(
    onSelect: (deviceId: String) -> Unit,
    onOpenSyncSettings: (() -> Unit)? = null,
    externalExpanded: Boolean = false,
    onExternalDismiss: () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    var localExpanded by remember { mutableStateOf(false) }
    var showPairDialog by remember { mutableStateOf(false) }
    val expanded = localExpanded || externalExpanded

    if (showPairDialog) {
        PairDeviceDialog(
            onDismiss = { showPairDialog = false },
            onPaired = {
                showPairDialog = false
                ConnectManager.refresh()
            },
        )
    }

    Box {
        content(Modifier.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { localExpanded = true })
        OutputDeviceMenu(
            expanded = expanded,
            onDismiss = {
                localExpanded = false
                onExternalDismiss()
            },
            onSelect = {
                localExpanded = false
                onExternalDismiss()
                onSelect(it)
            },
            onPairDevice = {
                localExpanded = false
                onExternalDismiss()
                showPairDialog = true
            },
            onOpenSyncSettings = onOpenSyncSettings?.let { open ->
                {
                    localExpanded = false
                    onExternalDismiss()
                    open()
                }
            },
        )
    }
}

@Composable
internal fun OutputDeviceMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onPairDevice: () -> Unit = {},
    onOpenSyncSettings: (() -> Unit)? = null,
) {
    // Asked for each time the menu opens: headphones and paired devices come and go.
    val devices by produceState<List<OutputDevice>?>(initialValue = null, expanded) {
        value = if (expanded) withContext(Dispatchers.IO) { listOutputDevices() } else null
    }
    LaunchedEffect(expanded) {
        if (expanded) ConnectManager.refresh()
    }
    val peers by ConnectManager.peers.collectAsState()
    val selectedRemote by ConnectManager.selectedDevice.collectAsState()
    val transferring by ConnectManager.transferring.collectAsState()
    val reconnecting by ConnectManager.reconnecting.collectAsState()
    val independent by ConnectManager.independent.collectAsState()
    val knownPeers = remember(peers, expanded) { SyncPeers.all() }

    val current = remember(expanded) { PlayerPreferences().getAudioDevice() }
    val scheme = MaterialTheme.colorScheme

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.widthIn(min = 260.dp, max = 360.dp),
    ) {
        // --- Local Audio Output Devices ---
        Text(
            text = str("pref_audio_device_title"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        DeviceItem(
            label = str("pref_audio_device_default"),
            icon = Icons.Rounded.SettingsSuggest,
            isCurrent = current.isEmpty(),
            onClick = { onSelect("") },
        )
        devices?.forEach { device ->
            DeviceItem(
                label = device.label,
                icon = if (device.isHeadphones) Icons.Rounded.Headphones else Icons.Rounded.Speaker,
                isCurrent = device.id == current,
                onClick = { onSelect(device.id) },
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 6.dp))

        // --- Connected Devices (KittyTune Connect: Phone & other PCs) (#78) ---
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = str("connect_devices"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (transferring) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                )
            }
        }

        ConnectDeviceMenuItem(
            label = str("connect_this_device"),
            subtitle = if (independent) str("connect_independent_playback") else str("connect_local_playback"),
            icon = Icons.Rounded.Computer,
            isCurrent = selectedRemote == null,
            isOnline = true,
            enabled = !transferring && (!independent || selectedRemote != null),
            onClick = {
                if (!independent && selectedRemote != null) {
                    ConnectManager.switchOutput(null)
                }
                onDismiss()
            },
        )

        knownPeers.sortedByDescending { peers[it.deviceId]?.connected == true }.forEach { peer ->
            val live = peers[peer.deviceId]
            val isOnline = live?.connected == true
            val isReconnecting = peer.deviceId in reconnecting
            val status = when {
                independent -> str("connect_disable_independent_hint")
                isReconnecting -> str("connect_reconnecting")
                !isOnline -> str("connect_tap_to_reconnect")
                live.transport == "LAN" -> str("connect_lan")
                else -> str("connect_internet")
            }
            ConnectDeviceMenuItem(
                label = peer.label,
                subtitle = status,
                icon = if (peer.platform == "android") Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer,
                isCurrent = selectedRemote == peer.deviceId,
                isOnline = isOnline,
                enabled = !transferring && !independent && !isReconnecting,
                onClick = {
                    if (isOnline) {
                        ConnectManager.switchOutput(peer.deviceId)
                        onDismiss()
                    } else {
                        // Stays open: the row shows the attempt, and playback moves there once it answers.
                        ConnectManager.connectOffline(peer.deviceId)
                    }
                },
            )
        }

        DropdownMenuItem(
            text = {
                Text(
                    text = str("connect_pair_device"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.Add, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            },
            onClick = onPairDevice,
        )

        if (onOpenSyncSettings != null) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = str("connect_settings"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = scheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Settings, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                },
                onClick = onOpenSyncSettings,
            )
        }
    }
}

@Composable
private fun DeviceItem(label: String, icon: ImageVector, isCurrent: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = {
            Text(
                label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isCurrent) scheme.primary else scheme.onSurface,
            )
        },
        leadingIcon = { Icon(icon, null, tint = if (isCurrent) scheme.primary else scheme.onSurfaceVariant) },
        trailingIcon = if (isCurrent) {
            { Icon(Icons.Rounded.Check, null, tint = scheme.primary, modifier = Modifier.size(18.dp)) }
        } else null,
        onClick = onClick,
    )
}

@Composable
private fun ConnectDeviceMenuItem(
    label: String,
    subtitle: String,
    icon: ImageVector,
    isCurrent: Boolean,
    isOnline: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenuItem(
        enabled = enabled,
        text = {
            Column {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isCurrent -> scheme.primary
                        enabled -> scheme.onSurface
                        else -> scheme.onSurface.copy(alpha = 0.5f)
                    },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOnline) Color(0xFF4CAF50)
                                else scheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant.copy(alpha = if (enabled) 0.9f else 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingIcon = {
            Icon(
                icon,
                null,
                tint = when {
                    isCurrent -> scheme.primary
                    enabled -> scheme.onSurfaceVariant
                    else -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
                },
            )
        },
        trailingIcon = if (isCurrent) {
            { Icon(Icons.Rounded.Check, null, tint = scheme.primary, modifier = Modifier.size(18.dp)) }
        } else null,
        onClick = onClick,
    )
}
