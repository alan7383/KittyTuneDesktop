package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.cache.OfflineBackup
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.home.SectionType
import com.alananasss.kittytune.ui.player.PlayerViewModel

/** The top of the home page while the network is down: the songs heard lately that still play. */
@Composable
internal fun OfflineShelf(playerViewModel: PlayerViewModel, onDownloads: () -> Unit) {
    val tracks by produceState<List<Track>?>(null) { value = OfflineBackup.tracks() }
    val found = tracks ?: return
    val section = HomeSection(title = str("offline_backup_title"), content = found, type = SectionType.TRACKS_ROW, id = "offline_backup")
    OfflineShelf(found, onPlay = { playFromShelf(section, found.first(), playerViewModel) }, onDownloads = onDownloads) { track ->
        ShelfCard(track, null, section, playerViewModel)
    }
}

@Composable
internal fun OfflineShelf(tracks: List<Track>, onPlay: () -> Unit, onDownloads: () -> Unit, card: @Composable (Track) -> Unit) {
    Column {
        ShelfHeader(
            title = str("offline_backup_title"),
            subtitle = str("offline_backup_sub"),
            icon = Icons.Rounded.CloudOff,
            accent = shelfAccent(0),
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tracks.isNotEmpty()) {
                        Button(onClick = onPlay) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(str("action_play"))
                        }
                    }
                    FilledTonalButton(onClick = onDownloads) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(str("lib_downloads"))
                    }
                }
            },
        )
        if (tracks.isEmpty()) {
            Text(
                str("offline_backup_empty"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = HOME_GUTTER)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(20.dp),
            )
        } else {
            ShelfRow(gap = 16.dp) {
                itemsIndexed(tracks, key = { i, it -> "$i:${it.id}" }) { _, track -> card(track) }
            }
        }
    }
}
