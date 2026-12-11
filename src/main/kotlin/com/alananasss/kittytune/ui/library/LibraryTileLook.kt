package com.alananasss.kittytune.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.materialkolor.hct.Hct

internal class LibraryTileLook(
    val key: String,
    val labelKey: String,
    val icon: ImageVector,
    val gradient: List<Color>,
    val flat: Color,
    val onFlat: Color,
)

private val SharedPlaylistGradient = listOf(Color(0xFF51478C), Color(0xFF7F6BB0))

internal fun sharedPlaylistTileLook(scheme: ColorScheme): LibraryTileLook {
    val primaryContainer = Hct.fromInt(scheme.primaryContainer.toArgb())
    val mutedContainer = primaryContainer.withChroma(primaryContainer.chroma * 0.6)
    return LibraryTileLook(
        key = PlayerPreferences.LIBRARY_TILE_TOGETHER,
        labelKey = "together_title",
        icon = Icons.Rounded.Group,
        gradient = SharedPlaylistGradient,
        flat = Color(mutedContainer.toInt()).copy(alpha = scheme.primaryContainer.alpha),
        onFlat = scheme.onPrimaryContainer,
    )
}

/**
 * Subtitle shown under the Liked Tracks collection tile: shows the syncing label only while
 * empty during initial sync, otherwise the pluralized track count.
 */
internal fun likedTracksSubtitle(trackCount: Int, isSyncing: Boolean): String =
    if (isSyncing && trackCount == 0) str("lib_liked_subtitle_syncing")
    else pluralStr("playlist_num_tracks", trackCount)

/** Reactive Liked Tracks tile subtitle excluding tracks/artists blocked by ContentFilter. */
@Composable
internal fun rememberLikedTracksSubtitle(): String {
    val likedTracks by LikeRepository.likedTracks.collectAsState()
    val isSyncing by LikeRepository.isSyncing.collectAsState()
    val visibleCount = rememberFilteredTracks(likedTracks).size
    return likedTracksSubtitle(trackCount = visibleCount, isSyncing = isSyncing)
}
