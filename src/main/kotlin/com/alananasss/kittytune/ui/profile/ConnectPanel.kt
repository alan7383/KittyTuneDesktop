@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.audio.OutputDevice
import com.alananasss.kittytune.audio.listOutputDevices
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.sync.ConnectManager
import com.alananasss.kittytune.data.sync.ConnectPlatform
import com.alananasss.kittytune.data.sync.SyncPeers
import com.alananasss.kittytune.ui.common.SettingsSwitch
import com.alananasss.kittytune.ui.common.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Material 3 Expressive Devices panel uniting local audio output selection and KittyTune Connect
 * (phone / other PCs) in one cohesive side panel (#78).
 */
@Composable
fun ConnectPanel(
    onSelectOutputDevice: ((String) -> Unit)? = null,
) {
    val prefs = remember { PlayerPreferences() }
    val peers by ConnectManager.peers.collectAsState()
    val feedback by ConnectManager.feedback.collectAsState()
    val selectedRemote by ConnectManager.selectedDevice.collectAsState()
    val busy by ConnectManager.transferring.collectAsState()
    val reconnecting by ConnectManager.reconnecting.collectAsState()
    val independent by ConnectManager.independent.collectAsState()
    val currentAudioDevice by prefs.audioDeviceFlow().collectAsState(initial = prefs.getAudioDevice())

    var refreshTick by remember { mutableIntStateOf(0) }
    val audioDevices by produceState<List<OutputDevice>>(initialValue = emptyList(), refreshTick) {
        value = withContext(Dispatchers.IO) { runCatching { listOutputDevices() }.getOrDefault(emptyList()) }
    }

    var url by remember { mutableStateOf(ConnectManager.relayUrl) }
    var error by remember { mutableStateOf("") }
    var localRelay by remember { mutableStateOf(ConnectPlatform.localRelayUrl.isNotBlank()) }
    var showSettings by remember { mutableStateOf(false) }
    var showPairDialog by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTick) { ConnectManager.refresh() }

    if (showPairDialog) {
        PairDeviceDialog(
            onDismiss = { showPairDialog = false },
            onPaired = {
                showPairDialog = false
                refreshTick++
            },
        )
    }

    val selectLocalOutput: (String) -> Unit = { deviceId ->
        if (onSelectOutputDevice != null) {
            onSelectOutputDevice(deviceId)
        } else {
            prefs.setAudioDevice(deviceId)
        }
        // Picking a local audio output while targeting a remote peer brings playback back here.
        if (!independent && selectedRemote != null && !busy) {
            ConnectManager.switchOutput(null)
        }
    }

    val known = remember(peers, refreshTick) { SyncPeers.all() }
    val activeAudioDevice = remember(audioDevices, currentAudioDevice) {
        audioDevices.firstOrNull { it.id == currentAudioDevice }
    }
    val activeRemotePeer = remember(known, selectedRemote) {
        selectedRemote?.let { id -> known.firstOrNull { it.deviceId == id } }
    }

    val heroIcon: ImageVector = when {
        activeRemotePeer != null -> if (activeRemotePeer.platform == "android") Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer
        activeAudioDevice?.isHeadphones == true -> Icons.Rounded.Headphones
        activeAudioDevice != null -> Icons.Rounded.Speaker
        else -> Icons.Rounded.SettingsSuggest
    }
    val heroTitle: String = when {
        activeRemotePeer != null -> activeRemotePeer.label
        activeAudioDevice != null -> activeAudioDevice.label
        else -> str("pref_audio_device_default")
    }
    val heroSubtitle: String = when {
        activeRemotePeer != null -> {
            val live = peers[activeRemotePeer.deviceId]
            when {
                live?.connected != true -> str("connect_offline")
                live.transport == "LAN" -> str("connect_lan")
                else -> str("connect_internet")
            }
        }
        independent -> str("connect_independent_playback")
        else -> str("connect_local_playback")
    }

    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // --- Expressive Active Output Hero Card ---
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.onPrimaryContainer.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = heroTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4CAF50))
                        )
                        Text(
                            text = heroSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(
                        onClick = { refreshTick++ },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = scheme.onPrimaryContainer.copy(alpha = 0.12f),
                            contentColor = scheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = str("btn_retry"),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { showSettings = !showSettings },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (showSettings) scheme.primary else scheme.onPrimaryContainer.copy(alpha = 0.12f),
                            contentColor = if (showSettings) scheme.onPrimary else scheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = str("connect_settings"),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // --- Expandable Relay Settings Card ---
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(tween(180)) + expandVertically(spring()),
            exit = fadeOut(tween(140)) + shrinkVertically(spring()),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.secondaryContainer,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Cloud,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = str("connect_relay_title"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = str("connect_relay_desc"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = str("connect_relay_local"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        SettingsSwitch(
                            checked = localRelay,
                            onCheckedChange = { value ->
                                localRelay = value
                                ConnectPlatform.localRelayUrl = if (value) "ws://127.0.0.1:8787" else ""
                                ConnectManager.relayUrl = ConnectManager.relayUrl
                            },
                        )
                    }

                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            error = ""
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        label = { Text(str("connect_relay_url")) },
                        placeholder = { Text(str("connect_relay_url_hint")) },
                        isError = error.isNotBlank(),
                        supportingText = if (error.isNotBlank()) {
                            { Text(error, color = scheme.error) }
                        } else null,
                        modifier = Modifier.fillMaxWidth().trackTextInput(),
                    )

                    Button(
                        onClick = {
                            runCatching { ConnectManager.relayUrl = url }.onFailure {
                                error = str("connect_relay_url_error")
                            }
                        },
                        modifier = Modifier.align(Alignment.End),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(str("connect_save"))
                    }
                }
            }
        }

        // --- Section 1: Local Audio Output Devices (Direct selection) ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = str("pref_audio_device_title"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = scheme.secondaryContainer.copy(alpha = 0.7f),
                ) {
                    Text(
                        text = "${audioDevices.size + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            val totalAudioItems = audioDevices.size + 1
            Column(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ExpressiveDeviceRow(
                    name = str("pref_audio_device_default"),
                    status = if (currentAudioDevice.isEmpty() && selectedRemote == null) str("connect_active") else null,
                    icon = Icons.Rounded.SettingsSuggest,
                    shape = panelGroupShape(totalAudioItems, 0),
                    isSelected = currentAudioDevice.isEmpty() && selectedRemote == null,
                    isEnabled = true,
                    isOnline = true,
                    showStatusDot = currentAudioDevice.isEmpty() && selectedRemote == null,
                    onClick = { selectLocalOutput("") },
                )

                audioDevices.forEachIndexed { idx, device ->
                    val isSelected = device.id == currentAudioDevice && selectedRemote == null
                    ExpressiveDeviceRow(
                        name = device.label,
                        status = if (isSelected) str("connect_active") else null,
                        icon = if (device.isHeadphones) Icons.Rounded.Headphones else Icons.Rounded.Speaker,
                        shape = panelGroupShape(totalAudioItems, idx + 1),
                        isSelected = isSelected,
                        isEnabled = true,
                        isOnline = true,
                        showStatusDot = isSelected,
                        onClick = { selectLocalOutput(device.id) },
                    )
                }
            }
        }

        // --- Section 2: KittyTune Connect (This PC + Paired Phones / PCs) ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.padding(horizontal = 6.dp)) {
                Text(
                    text = str("connect_available_devices"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.primary,
                )
                Text(
                    text = str("connect_devices_subtitle"),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            val sortedPeers = remember(known, peers) {
                known.sortedByDescending { peers[it.deviceId]?.connected == true }
            }
            val connectCount = 1 + sortedPeers.size

            Column(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ExpressiveDeviceRow(
                    name = str("connect_this_device"),
                    status = if (independent) str("connect_independent_playback") else str("connect_local_playback"),
                    icon = Icons.Rounded.Computer,
                    shape = panelGroupShape(connectCount, 0),
                    isSelected = selectedRemote == null,
                    isEnabled = !busy && (!independent || selectedRemote != null),
                    isOnline = true,
                    showStatusDot = true,
                    onClick = {
                        if (!independent && selectedRemote != null) ConnectManager.switchOutput(null)
                    },
                )

                sortedPeers.forEachIndexed { idx, peer ->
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
                    ExpressiveDeviceRow(
                        name = peer.label,
                        status = status,
                        icon = if (peer.platform == "android") Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer,
                        shape = panelGroupShape(connectCount, idx + 1),
                        isSelected = selectedRemote == peer.deviceId,
                        isEnabled = !busy && !independent && !isReconnecting,
                        isOnline = isOnline,
                        showStatusDot = true,
                        onClick = {
                            if (isOnline) ConnectManager.switchOutput(peer.deviceId)
                            else ConnectManager.connectOffline(peer.deviceId)
                        },
                    )
                }
            }

            if (sortedPeers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = scheme.secondaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Devices,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                    tint = scheme.onSecondaryContainer,
                                )
                            }
                        }
                        Text(
                            text = str("connect_no_devices"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = str("connect_no_devices_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = { showPairDialog = true },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("connect_pair_device"))
                        }
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = { showPairDialog = true },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str("connect_pair_device"))
                }
            }
        }

        // --- Connection error alert ---
        val failedPeer = peers.values.firstOrNull { !it.connected && it.error.isNotBlank() }
        val connectionError = failedPeer?.let { connectErrorText(it.error, it.name) }
        if (!independent && connectionError != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = scheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = connectionError,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onErrorContainer,
                    )
                }
            }
        }

        // --- Transferring progress ---
        if (busy) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onSecondaryContainer,
                    )
                    Text(
                        text = str("connect_moving_playback"),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSecondaryContainer,
                    )
                }
            }
        }

        // --- Feedback error if any ---
        if (feedback.isNotBlank() && feedback != "✓") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = scheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = friendlyFeedback(feedback),
                        color = scheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // --- Section 3: Play independently expressive switch card ---
        val cardBg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = independent,
            selectedColor = scheme.primaryContainer,
            unselectedColor = scheme.surfaceContainerHigh,
            animationSpec = spring(),
            label = "cardBg",
        )
        val titleColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = independent,
            selectedColor = scheme.onPrimaryContainer,
            unselectedColor = scheme.onSurface,
            animationSpec = spring(),
            label = "titleColor",
        )
        val descColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = independent,
            selectedColor = scheme.onPrimaryContainer.copy(alpha = 0.82f),
            unselectedColor = scheme.onSurfaceVariant,
            animationSpec = spring(),
            label = "descColor",
        )

        val switchInteractionSource = remember { MutableInteractionSource() }

        Surface(
            onClick = { ConnectManager.setIndependent(!independent) },
            enabled = !busy,
            shape = RoundedCornerShape(24.dp),
            color = cardBg,
            interactionSource = switchInteractionSource,
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(switchInteractionSource, pressedScale = 0.98f)
                .pointerHoverIcon(if (busy) PointerIcon.Default else PointerIcon.Hand),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = str("connect_play_independently"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = titleColor,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = str("connect_play_independently_desc"),
                        style = MaterialTheme.typography.bodySmall,
                        color = descColor,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = independent,
                    enabled = !busy,
                    onCheckedChange = null,
                    interactionSource = switchInteractionSource,
                    thumbContent = {
                        Icon(
                            imageVector = if (independent) Icons.Rounded.Check else Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                            tint = if (independent) scheme.primary else scheme.surfaceContainerHighest,
                        )
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = scheme.onPrimary,
                        checkedTrackColor = scheme.primary,
                        uncheckedThumbColor = scheme.outline,
                        uncheckedTrackColor = scheme.surfaceContainerHighest,
                        uncheckedBorderColor = scheme.outline,
                    ),
                )
            }
        }
    }
}

private fun panelGroupShape(groupSize: Int, index: Int): Shape {
    if (groupSize <= 1) return RoundedCornerShape(20.dp)
    val large = 20.dp
    val small = 5.dp
    return when (index) {
        0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomEnd = small, bottomStart = small)
        groupSize - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomEnd = large, bottomStart = large)
        else -> RoundedCornerShape(small)
    }
}

@Composable
private fun ExpressiveDeviceRow(
    name: String,
    status: String?,
    icon: ImageVector,
    shape: Shape,
    isSelected: Boolean,
    isEnabled: Boolean,
    isOnline: Boolean,
    showStatusDot: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> scheme.secondaryContainer
            isHovered && isEnabled -> scheme.surfaceContainerHighest
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = tween(150),
        label = "deviceRowBg",
    )
    val iconContainer by animateColorAsState(
        targetValue = if (isSelected) scheme.primary else scheme.surfaceContainerHighest,
        animationSpec = tween(150),
        label = "deviceIconBg",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isSelected -> scheme.onPrimary
            isEnabled -> scheme.onSurfaceVariant
            else -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(150),
        label = "deviceIconFg",
    )

    Surface(
        onClick = onClick,
        enabled = isEnabled,
        shape = shape,
        color = containerColor,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.98f)
            .hoverable(interactionSource)
            .pointerHoverIcon(if (isEnabled) PointerIcon.Hand else PointerIcon.Default),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(if (isSelected) 12.dp else 18.dp))
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = when {
                        isSelected -> scheme.onSecondaryContainer
                        isEnabled -> scheme.onSurface
                        else -> scheme.onSurface.copy(alpha = 0.5f)
                    },
                )
                if (!status.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (showStatusDot) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isOnline) Color(0xFF4CAF50)
                                        else scheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                            )
                        }
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) scheme.onSecondaryContainer.copy(alpha = 0.85f)
                            else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = str("connect_active"),
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun friendlyFeedback(message: String): String = when {
    message.contains("Timed out") -> str("connect_feedback_timeout")
    message == "Device is offline" || message == "Source is unavailable" -> str("connect_feedback_offline")
    message == "Automatic transfer cancelled" -> str("connect_feedback_cancelled")
    message == "Local files are unavailable on another device" -> str("connect_feedback_local_only")
    message == "Track changed; choose the device again" -> str("connect_feedback_track_changed")
    message == "Unable to prepare this track" -> str("connect_feedback_unable_to_open")
    else -> message
}

/** A Connect failure in words: what it most likely means and what to do, not an exception name. */
internal fun connectErrorText(code: String, peerName: String): String {
    val error = com.alananasss.kittytune.data.sync.ConnectErrors.parse(code)
    val name = peerName.ifBlank { "?" }
    return when {
        error.kind == com.alananasss.kittytune.data.sync.ConnectErrors.Kind.UNAUTHORIZED -> str("connect_error_unauthorized", name)
        error.transport == "LAN" -> str("connect_error_lan", name)
        error.transport == "Internet" -> str("connect_error_relay", error.raw)
        else -> error.raw
    }
}
