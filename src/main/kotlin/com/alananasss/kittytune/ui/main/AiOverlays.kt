package com.alananasss.kittytune.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.PlaylistAddNotice
import com.alananasss.kittytune.data.TrackRemovalNotice
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.ai.AiDetectionDialog
import com.alananasss.kittytune.ui.profile.SettingsNavigation
import com.alananasss.kittytune.ui.profile.SettingsSubPage
import kotlinx.coroutines.delay

/** Says which playlist a track went to, and offers another one. */
@Composable
private fun PlaylistAddBar(notice: PlaylistAddNotice, viewModel: PlayerViewModel) {
    // A new add restarts the countdown, even for the same track.
    key(notice.number) {
        com.alananasss.kittytune.ui.player.pixel.DismissUndoBar(
            text = str(
                if (notice.alreadyThere) "playlist_add_already_there" else "playlist_add_done",
                PlaylistAddNotice.shorten(notice.track.title ?: str("untitled_track"), 26),
                PlaylistAddNotice.shorten(notice.playlistTitle, 24),
            ),
            leadingIcon = Icons.Rounded.CheckCircle,
            undoLabel = str("playlist_add_change"),
            onUndo = { viewModel.changePlaylistOfNotice() },
            onClose = { viewModel.hidePlaylistAddNotice(notice) },
            durationMillis = 6000L,
            modifier = Modifier.widthIn(min = 380.dp, max = 640.dp),
        )
    }
}

/** Says that a track left a playlist, and offers to put it back. */
@Composable
internal fun TrackRemovalBar(notice: TrackRemovalNotice, onUndo: () -> Unit, onClose: () -> Unit) {
    // Another removal restarts the countdown, even for the same track.
    key(notice.number) {
        com.alananasss.kittytune.ui.player.pixel.DismissUndoBar(
            text = str("playlist_remove_done", PlaylistAddNotice.shorten(notice.track.title ?: str("untitled_track"), 32)),
            leadingIcon = Icons.Rounded.PlaylistRemove,
            onUndo = onUndo,
            onClose = onClose,
            durationMillis = 6000L,
            modifier = Modifier.widthIn(min = 380.dp, max = 640.dp),
        )
    }
}

/** How every one of these bars comes up from the bottom and leaves. */
@Composable
private fun NoticeSlot(visible: Boolean, layer: Float, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        ) + fadeIn(animationSpec = tween(durationMillis = 300)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        ) + fadeOut(animationSpec = tween(durationMillis = 250)),
        modifier = Modifier.zIndex(layer),
    ) { content() }
}

/**
 * Desktop hosts for the content-filtering overlays (issue #41):
 * the AI-detection details dialog and the post-auto-skip undo bar
 * (Android: bottom sheet + snackbar).
 */
@Composable
fun AiDetectionOverlays(viewModel: PlayerViewModel, navController: NavController) {
    // The share card (Android PR #83), hosted with the other app-wide overlays.
    viewModel.shareCardTrack?.let { cardTrack ->
        com.alananasss.kittytune.ui.share.ShareCardSheet(
            artwork = viewModel.shareCardArtwork,
            title = cardTrack.title ?: com.alananasss.kittytune.core.str("untitled_track"),
            artist = cardTrack.displayArtist.ifBlank { com.alananasss.kittytune.core.str("unknown_artist") },
            trackUrl = cardTrack.permalinkUrl,
            lyrics = viewModel.shareCardLyrics,
            allLyrics = viewModel.shareCardAllLyrics,
            onDismiss = { viewModel.dismissShareCard() },
        )
    }
    if (viewModel.showAiDetectionSheet) {
        AiDetectionDialog(
            viewModel = viewModel,
            onDismissRequest = { viewModel.showAiDetectionSheet = false },
            onOpenSettings = {
                viewModel.showAiDetectionSheet = false
                SettingsNavigation.go(SettingsSubPage.CONTENT_FILTER.place)
                navController.navigate("settings")
            },
        )
    }

    val bottomClearance by animateDpAsState(
        targetValue = if (viewModel.isPlayerExpanded) 32.dp else 116.dp,
        label = "aiSkipClearance",
    )
    Box(
        modifier = Modifier.fillMaxSize().padding(bottom = bottomClearance),
        contentAlignment = Alignment.BottomCenter,
    ) {
        var lastTrackTitle by remember { mutableStateOf<String?>(null) }
        val skipped = viewModel.aiSkippedTrack
        if (skipped != null && !skipped.title.isNullOrBlank()) {
            lastTrackTitle = skipped.title
        }
        val currentTitle = skipped?.title ?: lastTrackTitle
        val baseMsg = str("ai_skip_undo_message")
        val message = if (!currentTitle.isNullOrBlank()) "$baseMsg • $currentTitle" else baseMsg

        NoticeSlot(
            visible = viewModel.showAiSkipUndoBar,
            layer = 20f,
        ) {
            com.alananasss.kittytune.ui.player.pixel.DismissUndoBar(
                text = message,
                leadingIcon = Icons.Rounded.SmartToy,
                onUndo = { viewModel.undoAiSkip() },
                onClose = { viewModel.hideAiSkipUndoBar() },
                durationMillis = 6000L,
                modifier = Modifier.widthIn(min = 380.dp, max = 640.dp),
            )
        }

        NoticeSlot(
            visible = viewModel.showQueueArchivedUndoBar,
            layer = 21f,
        ) {
            com.alananasss.kittytune.ui.player.pixel.DismissUndoBar(
                text = str("queue_archived_message"),
                leadingIcon = Icons.Rounded.History,
                onUndo = { viewModel.undoQueueArchived() },
                onClose = { viewModel.hideQueueArchivedUndoBar() },
                durationMillis = 4500L,
                modifier = Modifier.widthIn(min = 380.dp, max = 640.dp),
            )
        }

        val addNotice = viewModel.playlistAddNotice
        // Keeps its text while it slides out.
        var lastAddNotice by remember { mutableStateOf(addNotice) }
        if (addNotice != null) lastAddNotice = addNotice
        NoticeSlot(
            visible = addNotice != null,
            layer = 22f,
        ) {
            lastAddNotice?.let { PlaylistAddBar(it, viewModel) }
        }

        val removalNotice = viewModel.trackRemovalNotice
        var lastRemovalNotice by remember { mutableStateOf(removalNotice) }
        if (removalNotice != null) lastRemovalNotice = removalNotice
        NoticeSlot(
            visible = removalNotice != null,
            layer = 23f,
        ) {
            lastRemovalNotice?.let { notice ->
                TrackRemovalBar(notice, onUndo = { viewModel.undoTrackRemoval() }, onClose = { viewModel.hideTrackRemovalNotice(notice) })
            }
        }
    }
}
