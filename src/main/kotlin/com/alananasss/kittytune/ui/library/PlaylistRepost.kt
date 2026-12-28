package com.alananasss.kittytune.ui.library

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.RepostRepository
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.ui.main.RepostDialog

/** Reposting a playlist, or taking the repost back. One host at the top of the window, for every menu that offers it. */
object PlaylistRepost {
    internal var pending by mutableStateOf<Pair<Long, Boolean>?>(null)

    fun ask(playlistId: Long, reposted: Boolean) {
        pending = playlistId to reposted
    }
}

/** Someone else's playlist or album on SoundCloud, seen while signed in. */
internal fun canRepostPlaylist(playlist: Playlist, myId: Long): Boolean =
    myId != 0L && playlist.id > 0L && playlist.user?.id.let { it != null && it > 0L && it != myId } &&
        playlist.permalinkUrl?.contains("soundcloud.com/") == true

/** Whether the listener has reposted [playlistId]. */
@Composable
internal fun isPlaylistReposted(playlistId: Long): Boolean {
    LaunchedEffect(Unit) { RepostRepository.loadPlaylistReposts() }
    val ids by RepostRepository.repostedPlaylistIds.collectAsState()
    return playlistId in ids
}

@Composable
fun PlaylistRepostHost() {
    val (id, reposted) = PlaylistRepost.pending ?: return
    val close = { PlaylistRepost.pending = null }
    if (!reposted) RepostDialog(onDismiss = close, onConfirm = { caption -> close(); RepostRepository.repostPlaylist(id, caption) })
    else EscapableAlertDialog(
        onDismissRequest = close,
        title = { Text(str("dialog_repost_delete_title")) },
        text = { Text(str("playlist_repost_delete_msg")) },
        confirmButton = {
            TextButton(
                onClick = { close(); RepostRepository.removePlaylistRepost(id) },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(str("btn_delete")) }
        },
        dismissButton = { TextButton(onClick = close, shapes = ButtonDefaults.shapes()) { Text(str("btn_cancel")) } },
    )
}
