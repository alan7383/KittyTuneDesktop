package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.rounded.Sell
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.ScrollableLazyRow
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel

/**
 * An artist's page under its header (the artist page redesign): what is played of theirs and what is new side by
 * side, then all their songs newest first with the day each came out, their records, the mixes, what they
 * reposted with what they wrote about it, their videos, and the artists like them. Every section opens with the
 * home's shelf header and its rows are grouped the home's way, so the page reads as part of the same app.
 */
internal fun LazyListScope.artistPageBody(
    user: User,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    context: PlaybackContext?,
    popularTracks: List<Track>,
    allTracks: List<Track>,
    repostedTracks: List<Track>,
    similarArtists: List<User>,
    artistMixes: List<ArtistMix>,
    onNavigate: (String) -> Unit,
) {
    val name = user.username.orEmpty()
    val artistId = user.artistRouteId(profileViewModel.providerSource)
    val openCollection: (String) -> Unit = { section -> onNavigate("profile_collection:$artistId:$section") }

    item(key = "artist_popular") {
        val popular = popularTracks.ifEmpty { allTracks }
        // The newest in full and the two before it compact, as one group, about as tall as the five popular songs.
        val latest = rememberArtistReleases(profileViewModel).take(3)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val popularColumn: @Composable (Modifier) -> Unit = { m ->
                if (popular.isNotEmpty()) Column(m) {
                    ArtistSectionTitle(
                        str("profile_tab_popular"),
                        onOpen = { openCollection("popular") },
                        icon = Icons.Rounded.LocalFireDepartment,
                        accentIndex = 0,
                        subtitle = str("artist_popular_sub"),
                    )
                    ArtistTrackGroup(popular.take(5), popular, playerViewModel, context, showDate = false, showPlays = true)
                }
            }
            val releaseColumn: @Composable (Modifier) -> Unit = { m ->
                if (latest.isNotEmpty()) Column(m) {
                    ArtistSectionTitle(
                        str("artist_new_releases"),
                        onOpen = { onNavigate("profile_collection:$artistId:releases_all") },
                        icon = Icons.Rounded.NewReleases,
                        accentIndex = 1,
                        subtitle = str("artist_releases_sub"),
                    )
                    Column(Modifier.padding(horizontal = ARTIST_GUTTER), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                        latest.forEachIndexed { index, release ->
                            NewReleaseCard(
                                release, playerViewModel, context, onNavigate,
                                Modifier.fillMaxWidth(),
                                previous = index > 0,
                                shape = artistGroupShape(index, latest.size),
                            )
                        }
                    }
                }
            }
            if (maxWidth >= 980.dp && latest.isNotEmpty() && popular.isNotEmpty()) {
                Row(Modifier.fillMaxWidth()) {
                    popularColumn(Modifier.weight(1.45f))
                    releaseColumn(Modifier.weight(1f))
                }
            } else {
                Column {
                    popularColumn(Modifier.fillMaxWidth())
                    releaseColumn(Modifier.fillMaxWidth())
                }
            }
        }
    }

    if (allTracks.isNotEmpty()) {
        item(key = "artist_tracks") {
            Column {
                ArtistSectionTitle(
                    str("profile_tab_tracks"),
                    onOpen = { openCollection("tracks") },
                    icon = Icons.Rounded.MusicNote,
                    accentIndex = 2,
                    subtitle = str("artist_tracks_sub"),
                )
                ArtistTrackGroup(allTracks.take(6), allTracks, playerViewModel, context, showDate = true, showPlays = true)
            }
        }
    }

    val openRelease: (Playlist) -> Unit = { playlist ->
        onNavigate(externalCollectionDestination(playlist))
    }
    fun releaseShelf(key: String, title: String, items: List<Playlist>, icon: ImageVector, accent: Int, section: String?, albumStyle: Boolean = true) {
        if (items.isEmpty()) return
        item(key = key) {
            ProfileHorizontalCarouselRow(
                title = title,
                items = items,
                onTitleClick = section?.let { s -> { openCollection(s) } },
                icon = icon,
                accentIndex = accent,
            ) { playlist ->
                ProfileSquareCard(playlist, isAlbumStyle = albumStyle) { openRelease(playlist) }
            }
        }
    }
    releaseShelf("artist_popular_releases", str("spotify_popular_releases"), profileViewModel.popularReleases, Icons.Rounded.Star, 3, "popular_releases")
    releaseShelf("artist_albums", str("profile_tab_albums"), profileViewModel.albums, Icons.Rounded.Album, 4, "albums")
    releaseShelf("artist_singles", str("spotify_singles_eps"), profileViewModel.singles, Icons.Rounded.LibraryMusic, 5, "singles")
    releaseShelf("artist_compilations", str("spotify_compilations"), profileViewModel.compilations, Icons.AutoMirrored.Rounded.QueueMusic, 6, "compilations")

    if (artistMixes.isNotEmpty()) {
        item(key = "artist_mixes") {
            Column {
                ArtistSectionTitle(str("artist_mixes_title"), onOpen = null, icon = Icons.Rounded.AutoAwesome, accentIndex = 7, subtitle = str("artist_mixes_sub", name))
                ScrollableLazyRow(
                    contentPadding = PaddingValues(horizontal = ARTIST_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(artistMixes.size) { index ->
                        ArtistMixCard(artistMixes[index], accentIndex = index) { tracks ->
                            playerViewModel.playPlaylist(tracks, 0, context, respectShuffle = false)
                        }
                    }
                }
            }
        }
    }

    // What they reposted, with what they wrote about it: SoundCloud shows the words over the song, this page did not.
    if (!profileViewModel.isExternalProfile && repostedTracks.isNotEmpty()) {
        item(key = "artist_reposts") {
            val captions = profileViewModel.repostCaptions
            val shown = repostedTracks.take(20)
            val reserve = shown.any { !captions[it.id].isNullOrBlank() }
            Column {
                ArtistSectionTitle(
                    str("profile_tab_reposts"),
                    onOpen = { openCollection("reposts") },
                    icon = Icons.Rounded.Repeat,
                    accentIndex = 8,
                    subtitle = str("artist_reposts_sub", name),
                )
                ScrollableLazyRow(
                    contentPadding = PaddingValues(horizontal = ARTIST_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(shown, key = { _, t -> t.id }) { index, track ->
                        ArtistRepostCard(track, captions[track.id], reserve, playerViewModel) {
                            playerViewModel.playPlaylist(repostedTracks, startIndex = index)
                        }
                    }
                }
            }
        }
    }

    // What they wrote under songs, right after what they reposted: the two ways an artist talks on SoundCloud.
    if (!profileViewModel.isExternalProfile && profileViewModel.userComments.isNotEmpty()) {
        item(key = "artist_comments") {
            Column {
                ArtistSectionTitle(
                    str("profile_tab_comments"),
                    onOpen = { openCollection("comments") },
                    icon = Icons.AutoMirrored.Rounded.Comment,
                    accentIndex = 2,
                    subtitle = str("artist_comments_sub", name),
                )
                ScrollableLazyRow(
                    contentPadding = PaddingValues(horizontal = ARTIST_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(profileViewModel.userComments.take(20), key = { _, c -> c.id }) { _, comment ->
                        ArtistCommentCard(comment, playerViewModel)
                    }
                }
            }
        }
    }

    item(key = "artist_clips") {
        ArtistClipsSection(
            artistName = name,
            playerViewModel = playerViewModel,
            onSeeAll = { onNavigate("artist_clips:$name") },
            owner = user,
            profileViewModel = profileViewModel,
        )
    }

    releaseShelf("artist_appears_on", str("spotify_appears_on"), profileViewModel.appearsOn, Icons.Rounded.Group, 9, "appears_on")
    releaseShelf("artist_discovered_on", str("spotify_discovered_on"), profileViewModel.discoveredOn, Icons.Rounded.Explore, 10, "discovered_on", albumStyle = false)

    // Low on the page: it is there for those who look for it.
    item(key = "artist_sales") {
        com.alananasss.kittytune.ui.main.ArtistSales(playerViewModel, user.id, Modifier.padding(horizontal = ARTIST_GUTTER)) { title, onAll ->
            ArtistSectionTitle(title, onOpen = onAll, icon = Icons.Rounded.Sell, accentIndex = 8)
        }
    }

    if (similarArtists.isNotEmpty()) {
        item(key = "artist_similar") {
            Column {
                ArtistSectionTitle(str("profile_similar_artists"), onOpen = null, icon = Icons.Rounded.Group, accentIndex = 11)
                ScrollableLazyRow(
                    contentPadding = PaddingValues(horizontal = ARTIST_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // The biggest neighbours first: the order SoundCloud gave read as random (issue #66).
                    val sorted = similarArtists
                        .filter { a -> a.urn != "spotify:artist:" && (!a.urn.isNullOrBlank() || a.id > 0L) }
                        .distinctBy { a -> a.urn ?: a.id.toString() }
                        .sortedByDescending { it.followersCount }
                    itemsIndexed(sorted, key = { _, a -> a.urn ?: a.id.toString() }) { index, artist ->
                        com.alananasss.kittytune.ui.main.ArtistBubble(artist, index) { onNavigate(artist.profileNavId) }
                    }
                }
            }
        }
    }

    // Their playlists and what they liked are rarely what somebody opened their page for: buttons at the foot.
    val entries = if (profileViewModel.isExternalProfile) emptyList() else listOfNotNull(
        (if (user.playlistCount > 0) user.playlistCount else profileViewModel.playlists.size).takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.AutoMirrored.Rounded.QueueMusic, str("artist_more_playlists"), it, "playlists") },
        (if (user.likesCount > 0) user.likesCount else profileViewModel.likedTracks.size).takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.Rounded.FavoriteBorder, str("profile_tab_likes"), it, "likes") },
    )
    if (entries.isNotEmpty()) {
        item(key = "artist_more") {
            ArtistMoreRow(entries) { section -> openCollection(section) }
        }
    }
}
