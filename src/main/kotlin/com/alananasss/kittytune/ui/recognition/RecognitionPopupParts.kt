@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.recognition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.music.recognition.RecognitionState

/**
 * A song found, laid out for the 400 × 560 popup so all of it is seen at once, with no scrolling: the cover and
 * the name side by side rather than stacked, the facts in one line, the stats, and the buttons. The full screen
 * keeps its large, centred layout.
 */
@Composable
internal fun CompactSuccessView(state: RecognitionState.Success, onPlayClick: () -> Unit, onRetry: () -> Unit) {
    val result = state.result
    val track = state.soundcloudTrack
    val imageUrl = result.coverArtHqUrl ?: track?.fullResArtwork ?: result.coverArtUrl
    val title = result.title.ifBlank { track?.title.orEmpty() }
    val artist = result.artist.ifBlank { track?.displayArtist.orEmpty() }
    val leadArtist = remember(artist) { com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(artist).firstOrNull() ?: artist }
    val released = (result.releaseDate ?: track?.releaseDate)?.takeIf { it.isNotBlank() }
    val likedTracks by LikeRepository.likedTracks.collectAsStateWithLifecycle()
    val isLiked = track?.let { t -> likedTracks.any { it.id == t.id } } == true
    val scheme = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceVariant), contentAlignment = Alignment.Center) {
                if (imageUrl != null) AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Rounded.MusicNote, null, Modifier.size(48.dp), tint = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(str("recognition_found").uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = scheme.primary, maxLines = 1)
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(artist, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                com.alananasss.kittytune.ui.common.MonthlyListenersText(
                    artistName = leadArtist,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        val facts = listOfNotNull(
            result.album?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) },
            released?.let { com.alananasss.kittytune.ui.main.formatReleaseDate(it) },
            result.genre?.takeIf { it.isNotBlank() },
        )
        if (facts.isNotEmpty()) {
            Text(
                facts.joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (track != null) TrackStatsRow(track)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                shapes = ButtonDefaults.shapes(),
                onClick = if (track != null) onPlayClick else onRetry,
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(if (track != null) Icons.Rounded.PlayArrow else Icons.Rounded.Refresh, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (track != null) str("recognition_listen_on_kittytune") else str("btn_retry"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (track != null) {
                FilledTonalIconButton(
                    shapes = IconButtonDefaults.shapes(),
                    onClick = { if (isLiked) LikeRepository.removeLike(track.id) else LikeRepository.addLike(track) },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        str("player_like_action"),
                        tint = if (isLiked) scheme.primary else LocalContentColor.current,
                    )
                }
                FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = onRetry, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Refresh, str("btn_retry"))
                }
            }
        }
    }
}

/** The song found last time, as a pill over the listening screen: a click shows its result again. */
@Composable
internal fun LastResultPill(last: RecognitionState.Success, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val art = last.result.coverArtUrl ?: last.soundcloudTrack?.fullResArtwork
    Row(
        modifier
            .widthIn(max = 320.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.surfaceVariant)) {
            if (art != null) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(str("recognition_last_found"), style = MaterialTheme.typography.labelSmall, color = scheme.primary, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                listOf(last.result.title, last.result.artist).filter { it.isNotBlank() }.joinToString(" — "),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.History, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
