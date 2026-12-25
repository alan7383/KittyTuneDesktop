package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.DownloadBatch
import com.alananasss.kittytune.data.DownloadManager
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str

/** Everything downloading at the moment, on top of the Downloads page. */
@Composable
fun DownloadsInProgress(modifier: Modifier = Modifier) {
    val batches by DownloadManager.batches.collectAsState()
    val singles by DownloadManager.singleDownloads.collectAsState()
    val progress by DownloadManager.downloadProgress.collectAsState()
    if (batches.isEmpty() && singles.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            str("download_in_progress"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        batches.values.forEach { DownloadBatchCard(it, progress) }
        singles.values.forEach { track ->
            DownloadCard(
                title = track.title.orEmpty(),
                cover = track.artworkUrl,
                status = track.displayArtist,
                progress = (progress[track.id] ?: 0) / 100f,
                onStop = { DownloadManager.cancelDownload(track.id) },
            )
        }
    }
}

/** One list being downloaded: how far it is, pause and stop. */
@Composable
fun DownloadBatchCard(batch: DownloadBatch, trackProgress: Map<Long, Int>, modifier: Modifier = Modifier) {
    val count = if (batch.paused) str("download_progress_paused", batch.done, batch.total)
    else str("download_progress_count", batch.done, batch.total)
    DownloadCard(
        title = batch.title,
        cover = batch.cover,
        status = if (batch.failed > 0) count + " • " + str("download_progress_failed", batch.failed) else count,
        progress = batch.progress(trackProgress),
        paused = batch.paused,
        onPauseToggle = {
            if (batch.paused) DownloadManager.resumeBatch(batch.id) else DownloadManager.pauseBatch(batch.id)
        },
        onStop = { DownloadManager.cancelBatch(batch.id) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadCard(
    title: String,
    cover: String?,
    status: String,
    progress: Float,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    onPauseToggle: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                LinearWavyProgressIndicator(
                    progress = { progress },
                    // A still line while nothing moves.
                    amplitude = { if (paused) 0f else 1f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            if (onPauseToggle != null) {
                FilledTonalIconButton(onClick = onPauseToggle, shapes = IconButtonDefaults.shapes()) {
                    if (paused) Icon(Icons.Rounded.PlayArrow, str("download_resume"))
                    else Icon(Icons.Rounded.Pause, str("download_pause"))
                }
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalIconButton(onClick = onStop, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Close, str("playlist_menu_cancel_download"))
            }
        }
    }
}
