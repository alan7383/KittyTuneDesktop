package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsGroupTitle
import com.alananasss.kittytune.ui.common.SettingsItem
import java.text.DateFormat
import java.util.Date

/**
 * What KittyTune tells SoundCloud about the user's listening, one switch per kind of data,
 * with the queue and a log of what actually went out. The desktop sends generic device values,
 * so it has no device switch.
 */
@Composable
fun TelemetrySettingsPage() {
    val prefs = remember { PlayerPreferences() }
    val isGuest = remember { TokenManager.isGuestMode() }
    remember { SoundCloudTelemetryTracker.init() }

    var plays by remember { mutableStateOf(prefs.getSoundCloudHistorySyncEnabled()) }
    var contexts by remember { mutableStateOf(prefs.getScTelemetryContextsEnabled()) }
    var source by remember { mutableStateOf(prefs.getScTelemetrySourceEnabled()) }
    var link by remember { mutableStateOf(prefs.getScTelemetryLinkAccountEnabled()) }
    var downloads by remember { mutableStateOf(prefs.getScTelemetryDownloadsEnabled()) }
    var alt by remember { mutableStateOf(prefs.getScTelemetryAltSourcesEnabled()) }
    var previews by remember { mutableStateOf(prefs.getScTelemetryPreviewsEnabled()) }
    val privateSession by SoundCloudTelemetryTracker.privateSession.collectAsState()

    val pending by SoundCloudTelemetryTracker.pendingCount.collectAsState()
    val sent by SoundCloudTelemetryTracker.sentCount.collectAsState()
    val lastError by SoundCloudTelemetryTracker.lastError.collectAsState()
    val log by SoundCloudTelemetryTracker.log.collectAsState()
    var logExpanded by remember { mutableStateOf(false) }
    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.MEDIUM) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Text(
            text = str("sc_telemetry_intro"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }

    SettingsGroup(
        items = listOf<@Composable (Shape) -> Unit>(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_private_title"),
                    subtitle = str("sc_telemetry_private_sub"),
                    icon = Icons.Rounded.VisibilityOff,
                    hasSwitch = true,
                    switchState = privateSession,
                    onSwitchChange = { SoundCloudTelemetryTracker.setPrivateSession(it) },
                    highlightKey = "sc_telemetry_private_title",
                )
            }
        ),
    )

    SettingsGroup(
        title = str("sc_telemetry_group_what"),
        items = buildList<@Composable (Shape) -> Unit> {
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_plays_title"),
                    subtitle = str(if (isGuest) "sc_telemetry_guest_sub" else "sc_telemetry_plays_sub"),
                    enabled = !privateSession,
                    icon = Icons.Rounded.PlayCircle,
                    hasSwitch = true,
                    switchState = plays,
                    onSwitchChange = { plays = it; prefs.setSoundCloudHistorySyncEnabled(it) },
                    highlightKey = "sc_telemetry_plays_title",
                )
            }
            if (plays && !isGuest) add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_link_title"),
                    subtitle = str("sc_telemetry_link_sub"),
                    icon = Icons.Rounded.AccountCircle,
                    hasSwitch = true,
                    switchState = link,
                    onSwitchChange = { link = it; prefs.setScTelemetryLinkAccountEnabled(it) },
                    highlightKey = "sc_telemetry_link_title",
                    enabled = !privateSession,
                )
            }
            if (plays) {
                if (!isGuest) add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("sc_telemetry_contexts_title"),
                        subtitle = str("sc_telemetry_contexts_sub"),
                        icon = Icons.Rounded.History,
                        hasSwitch = true,
                        switchState = contexts,
                        onSwitchChange = { contexts = it; prefs.setScTelemetryContextsEnabled(it) },
                        highlightKey = "sc_telemetry_contexts_title",
                    enabled = !privateSession,
                    )
                }
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("sc_telemetry_source_title"),
                        subtitle = str("sc_telemetry_source_sub"),
                        icon = Icons.Rounded.Route,
                        hasSwitch = true,
                        switchState = source,
                        onSwitchChange = { source = it; prefs.setScTelemetrySourceEnabled(it) },
                        highlightKey = "sc_telemetry_source_title",
                    enabled = !privateSession,
                    )
                }
            }
        },
    )

    if (plays) SettingsGroup(
        title = str("sc_telemetry_group_which"),
        items = listOf<@Composable (Shape) -> Unit>(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_downloads_title"),
                    subtitle = str("sc_telemetry_downloads_sub"),
                    icon = Icons.Rounded.DownloadDone,
                    hasSwitch = true,
                    switchState = downloads,
                    onSwitchChange = { downloads = it; prefs.setScTelemetryDownloadsEnabled(it) },
                    highlightKey = "sc_telemetry_downloads_title",
                    enabled = !privateSession,
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_alt_title"),
                    subtitle = str("sc_telemetry_alt_sub"),
                    icon = Icons.Rounded.SwapHoriz,
                    hasSwitch = true,
                    switchState = alt,
                    onSwitchChange = { alt = it; prefs.setScTelemetryAltSourcesEnabled(it) },
                    highlightKey = "sc_telemetry_alt_title",
                    enabled = !privateSession,
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_previews_title"),
                    subtitle = str("sc_telemetry_previews_sub"),
                    icon = Icons.Rounded.Movie,
                    hasSwitch = true,
                    switchState = previews,
                    onSwitchChange = { previews = it; prefs.setScTelemetryPreviewsEnabled(it) },
                    highlightKey = "sc_telemetry_previews_title",
                    enabled = !privateSession,
                )
            },
        ),
    )

    SettingsGroup(
        title = str("sc_telemetry_group_delivery"),
        items = buildList<@Composable (Shape) -> Unit> {
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("sc_telemetry_sent", sent.toInt()),
                    subtitle = lastError?.let { str("sc_telemetry_last_error", it) },
                    icon = Icons.Rounded.CloudUpload,
                )
            }
            if (pending > 0) {
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("sc_telemetry_pending", pending),
                        subtitle = str("sc_telemetry_pending_sub"),
                        trailingText = str("sc_telemetry_flush"),
                        icon = Icons.Rounded.CloudUpload,
                        onClick = { SoundCloudTelemetryTracker.flushNow() },
                    )
                }
                add { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str("sc_telemetry_clear"),
                        icon = Icons.Rounded.Delete,
                        onClick = { SoundCloudTelemetryTracker.clearPending() },
                    )
                }
            }
        },
    )

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsGroupTitle(str("sc_telemetry_group_log"))
        if (log.isEmpty()) {
            Text(
                text = str("sc_telemetry_log_empty"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        (if (logExpanded) log else log.take(LOG_PREVIEW)).forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = timeFormat.format(Date(entry.timestamp)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(entry.action)
                            entry.detail?.let { append(" · ").append(it) }
                            val total = entry.positionMs / 1000
                            append(" · ").append("%d:%02d".format(total / 60, total % 60))
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = listOf(entry.trackTitle, entry.artist).filter { it.isNotBlank() }.joinToString(" — "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (log.size > LOG_PREVIEW) {
            androidx.compose.material3.TextButton(onClick = { logExpanded = !logExpanded }) {
                Text(if (logExpanded) str("detail_show_less") else "${str("listening_stats_show_all")} (${log.size})")
            }
        }
    }
}

/** The log keeps the last 100 reports in memory; the page shows the newest few unless expanded. */
private const val LOG_PREVIEW = 8
