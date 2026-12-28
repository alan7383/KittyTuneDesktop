package com.alananasss.kittytune.ui.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.network.fetchTracksByIdsMobile
import com.alananasss.kittytune.data.studio.StudioTrack
import com.alananasss.kittytune.data.upload.UploadRepository
import com.alananasss.kittytune.ui.library.CreatePlaylistDialog
import com.alananasss.kittytune.ui.library.LibraryViewModel
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ProfileViewModel
import com.alananasss.kittytune.ui.share.CopyLink
import com.alananasss.kittytune.ui.upload.UploadLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.net.URLEncoder

/** The Studio's state outlives its pages, so going to a track and back finds the list where it was. */
private object Studio {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var held: Pair<Long, ArtistStudio>? = null

    fun of(userId: Long): ArtistStudio = held?.takeIf { it.first == userId }?.second
        ?: ArtistStudio(scope, RetrofitClient.create(), userId, ::applyChange, ::toldChange) { Toaster.show(str("studio_action_failed")) }.also { held = userId to it }
}

private suspend fun applyChange(track: StudioTrack, change: TrackChange): Boolean = when (change) {
    TrackChange.Delete -> UploadRepository().deleteTrack(track.id.toString()).isSuccess.also { if (it) MusicManager.notifyTrackDeleted(track.id) }
    is TrackChange.Access -> UploadRepository().changeAccess(track.id, change.access.name).isSuccess
    is TrackChange.Details -> UploadRepository().changeDetails(track.id, change.edit::inputFor, withContext(Dispatchers.Default) { change.edit.artworkJpeg }).isSuccess
}

private fun toldChange(change: TrackChange, done: Int, refused: Int) {
    if (done > 0) ProfileViewModel.triggerRefresh()
    Toaster.show(
        when {
            refused > 0 -> str("studio_change_refused", refused)
            change != TrackChange.Delete -> str("studio_tracks_changed", done)
            done == 1 -> str("edit_track_deleted_success")
            else -> str("studio_tracks_deleted", done)
        },
    )
}

// A path segment cannot be empty, so every title carries a mark in front.
internal fun encodeTitle(title: String): String = URLEncoder.encode("-$title", "UTF-8").replace("+", "%20")

internal fun decodeTitle(segment: String): String = runCatching { URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8") }.getOrDefault(segment).removePrefix("-")

private fun playTrack(playerViewModel: PlayerViewModel, id: Long) {
    Studio.scope.launch {
        try {
            playerViewModel.playPlaylist(listOf(RetrofitClient.create().fetchTrackByIdMobile(id) ?: error("no track")))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toaster.show(str("studio_action_failed"))
        }
    }
}

private fun playTracks(playerViewModel: PlayerViewModel, ids: List<Long>, shuffled: Boolean) {
    Studio.scope.launch {
        try {
            // SoundCloud answers in its own order.
            val found = RetrofitClient.create().fetchTracksByIdsMobile(ids).associateBy { it.id }
            val tracks = ids.mapNotNull(found::get).ifEmpty { error("no track") }
            if (shuffled) playerViewModel.playPlaylistShuffled(tracks) else playerViewModel.playPlaylist(tracks, respectShuffle = false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toaster.show(str("studio_action_failed"))
        }
    }
}

/** Whether there is an upload to show on the home; asks SoundCloud again each time the home opens. */
@Composable
internal fun hasLatestUpload(playerViewModel: PlayerViewModel): Boolean {
    val userId = playerViewModel.currentUserId
    if (userId <= 0L) return false
    val studio = remember(userId) { Studio.of(userId) }
    LaunchedEffect(studio) { studio.loadHome() }
    return !studio.home?.tracks.isNullOrEmpty()
}

private fun shareTrack(id: Long) {
    Studio.scope.launch {
        try {
            CopyLink.track(RetrofitClient.create().fetchTrackByIdMobile(id) ?: error("no track"))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toaster.show(str("studio_action_failed"))
        }
    }
}

/** Where the upload page leads. What was changed there is read again on the way out. */
fun uploadLinks(playerViewModel: PlayerViewModel, libraryViewModel: LibraryViewModel, navigate: (String) -> Unit, back: () -> Unit): UploadLinks = UploadLinks(
    back = {
        libraryViewModel.loadData(forceRefresh = true)
        back()
    },
    studio = { navigate("studio") },
    track = { playerViewModel.navigateToTrackDetails(it) },
    share = ::shareTrack,
    login = { navigate("profile") },
    web = { openUrl(it) },
)

/** Gives a Studio page its state and its ways out. Without a [libraryViewModel] it cannot make a playlist. */
@Composable
fun StudioRoute(playerViewModel: PlayerViewModel, libraryViewModel: LibraryViewModel?, navigate: (String) -> Unit, page: @Composable (ArtistStudio, StudioLinks) -> Unit) {
    val userId = playerViewModel.currentUserId
    val studio = remember(userId) { Studio.of(userId) }
    var newPlaylist by remember { mutableStateOf(false) }
    val links = remember(userId) {
        StudioLinks(
            back = null,
            tracks = { navigate("studio_tracks/${it?.name ?: "all"}") },
            insights = { metric, window, trackId, title -> navigate("studio_insights/${metric.name}/${window.name}/$trackId/${encodeTitle(title)}") },
            track = { playerViewModel.navigateToTrackDetails(it) },
            edit = { navigate("edit_track/$it") },
            share = ::shareTrack,
            user = { navigate("profile/$it") },
            message = { navigate("chat/$it") },
            messages = { navigate("messages") },
            upload = { navigate("upload") },
            newPlaylist = { newPlaylist = true },
            web = { openUrl(it) },
            play = { playTrack(playerViewModel, it) },
            playAll = { ids, shuffled -> playTracks(playerViewModel, ids, shuffled) },
        )
    }
    page(studio, links)
    if (newPlaylist && libraryViewModel != null) {
        CreatePlaylistDialog(
            isCreating = libraryViewModel.isCreatingPlaylist,
            error = libraryViewModel.playlistCreateError,
            onEdited = libraryViewModel::clearPlaylistCreateError,
            onDismiss = { if (!libraryViewModel.isCreatingPlaylist) { libraryViewModel.clearPlaylistCreateError(); newPlaylist = false } },
            onCreate = { name, isPublic ->
                libraryViewModel.createPlaylist(name, isPublic) { id ->
                    newPlaylist = false
                    playerViewModel.navigateToPlaylistId = id.toString()
                }
            },
        )
    }
}
