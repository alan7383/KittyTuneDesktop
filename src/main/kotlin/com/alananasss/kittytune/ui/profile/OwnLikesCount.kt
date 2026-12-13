package com.alananasss.kittytune.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.ui.common.rememberFilteredTracks

/**
 * The number of liked tracks to show on the listener's own profile: the same one as the Liked
 * Tracks tile of the library, so the two never disagree.
 *
 * SoundCloud's `likes_count` counts every track ever liked, deleted ones included: it is never
 * lowered when a liked track is removed or taken down. `track_likes` (what the library walks) only
 * returns tracks that still exist. On a real account with 5 152 for `likes_count`, the library had
 * 4 776 tracks, and the 376 ids in between (from `me/track_likes/ids`) no longer resolve through
 * `/tracks` at all: nothing can be played or opened behind them.
 *
 * The counter is still the fallback while the library is empty (first sync, not loaded yet), and on
 * somebody else's profile, where nobody walks their likes.
 */
internal fun ownLikesCount(libraryCount: Int, apiCount: Int): Int =
    if (libraryCount > 0) libraryCount else apiCount

@Composable
internal fun rememberOwnLikesCount(apiCount: Int): Int {
    val liked by LikeRepository.likedTracks.collectAsState()
    return ownLikesCount(libraryCount = rememberFilteredTracks(liked).size, apiCount = apiCount)
}
