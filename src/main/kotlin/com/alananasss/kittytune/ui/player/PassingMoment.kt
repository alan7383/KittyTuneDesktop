package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.ui.common.UserAvatar
import com.alananasss.kittytune.ui.main.FlyingEmoji

/** [cover] with the comments and emoji of the track going by over its lower edge, unless that is switched off. */
@Composable
internal fun CoverWithMoments(viewModel: PlayerViewModel, modifier: Modifier = Modifier, cover: @Composable () -> Unit) {
    Box(modifier) {
        cover()
        if (viewModel.fullPlayerShowMoments && !viewModel.isRemotePlayback) {
            PassingMoments(viewModel, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp))
        }
    }
}

@Composable
private fun PassingMoments(viewModel: PlayerViewModel, modifier: Modifier) {
    val moments = viewModel.playingMoments
    val track = viewModel.uiCurrentTrack
    LaunchedEffect(track?.id) { viewModel.loadPlayingMoments(track) }

    var comment by remember(track?.id) { mutableStateOf<PassingComment?>(null) }
    val flying = remember { mutableStateListOf<Pair<Int, String>>() }
    if (LocalWindowInfo.current.isWindowFocused && viewModel.uiIsPlaying) {
        LaunchedEffect(track?.id) {
            var sent = 0
            var last = Long.MIN_VALUE / 2
            snapshotFlow { viewModel.uiCurrentPosition / 500L }.collect { half ->
                val ms = half * 500L
                val shown = moments.comments.filter { it.userId !in viewModel.blockedUsers && it.id.toString() !in viewModel.reportedComments }
                comment = shown.passingAt(ms, comment)
                val second = ms / 1000L
                val emoji = moments.reactions.atSecond(second)
                if (emoji != null && second !in last until last + EMOJI_GAP_SECONDS) {
                    last = second
                    flying += sent++ to emoji
                }
            }
        }
    }
    PassingMomentRow(comment, flying, onOpen = { viewModel.openComments(track) }, modifier)
}

@Composable
internal fun PassingMomentRow(comment: PassingComment?, flying: MutableList<Pair<Int, String>>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            comment,
            Modifier.weight(1f),
            transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() },
            contentAlignment = Alignment.BottomStart,
            contentKey = { it?.id },
            label = "passingComment",
        ) { shown ->
            // An empty box and not nothing, so that leaving is animated too.
            if (shown == null) Box(Modifier) else Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(onClick = onOpen)
                    .padding(start = 5.dp, top = 5.dp, bottom = 5.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UserAvatar(url = shown.avatarUrl, modifier = Modifier.size(26.dp).clip(CircleShape))
                Text(shown.text, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            flying.forEach { (id, emoji) -> key(id) { FlyingEmoji(emoji, id) { flying.removeAll { it.first == id } } } }
        }
    }
}

/** Each emoji redraws the window for a second: busy tracks have one on every second, which nobody needs to see. */
private const val EMOJI_GAP_SECONDS = 4L
