@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.core.tween
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.ui.common.PlayingBars
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.player.PlayerViewModel

/*
 * What the artist wrote under songs, told apart from their reposts at a glance: a repost is a song with a few words
 * above it, a comment is the words, large, in the theme's tertiary colour with a quote mark, and the song they were
 * written under small at the foot, with the moment of the song they point at. A click plays the song from there.
 */

/** "1:23", the moment of the song a comment is pinned to. */
private fun momentLabel(ms: Long?): String? {
    val t = ms?.takeIf { it > 0 } ?: return null
    val s = t / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun playComment(comment: Comment, playerViewModel: PlayerViewModel) {
    val track = comment.track ?: return
    val at = comment.trackTimestamp
    if (at != null && at > 0) playerViewModel.playTrackAtPosition(track, at) else playerViewModel.playPlaylist(listOf(track), 0)
}

@Composable
private fun MomentPill(ms: Long?, onColor: androidx.compose.ui.graphics.Color, container: androidx.compose.ui.graphics.Color) {
    val moment = momentLabel(ms) ?: return
    Row(
        Modifier.clip(CircleShape).background(container).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = onColor, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(str("artist_comment_at", moment), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = onColor, maxLines = 1)
    }
}

/** One comment in the artist's row of comments. */
@Composable
internal fun ArtistCommentCard(comment: Comment, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val corner by androidx.compose.animation.core.animateDpAsState(if (hovered) 34.dp else 26.dp, label = "commentCorner")
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = scheme.tertiaryContainer,
        unselectedColor = scheme.tertiaryContainer.copy(alpha = 0.72f),
        animationSpec = tween(120),
        label = "commentCard",
    )
    val track = comment.track
    val playing = track != null && playerViewModel.isPlaying && playerViewModel.uiCurrentTrack?.id == track.id
    Column(
        Modifier
            .width(COMMENT_CARD)
            .height(COMMENT_CARD_HEIGHT)
            .pressScale(interaction)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playComment(comment, playerViewModel) }
            .let { m -> if (track != null) m.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { playerViewModel.showTrackOptions(track) } else m }
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(scheme.tertiary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.FormatQuote, null, tint = scheme.onTertiary, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f))
            MomentPill(comment.trackTimestamp, scheme.onTertiaryContainer, scheme.tertiary.copy(alpha = 0.16f))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            com.alananasss.kittytune.ui.profile.decodeHtmlEntities(comment.body),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onTertiaryContainer,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (track != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLowest.copy(alpha = 0.55f)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    AsyncImage(track.fullResArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHighest))
                    if (hovered || playing) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        if (playing) PlayingBars(true, Modifier.size(16.dp)) else Icon(Icons.Rounded.PlayArrow, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title.orEmpty(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(track.user?.username, getRelativeTime(comment.createdAt).takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val COMMENT_CARD = 300.dp
private val COMMENT_CARD_HEIGHT = 236.dp

/** One comment in the full list: the song as a row, the words under it in the tertiary bubble, the moment beside. */
@Composable
private fun ArtistCommentRow(comment: Comment, shape: Shape, playerViewModel: PlayerViewModel, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val track = comment.track
    val playing = track != null && playerViewModel.isPlaying && playerViewModel.uiCurrentTrack?.id == track.id
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = scheme.surfaceContainerHighest,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "commentRow",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playComment(comment, playerViewModel) }
            .let { m -> if (track != null) m.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { playerViewModel.showTrackOptions(track) } else m }
            .padding(12.dp),
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            AsyncImage(track?.fullResArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHighest))
            if (hovered || playing) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                if (playing) PlayingBars(true, Modifier.size(18.dp)) else Icon(Icons.Rounded.PlayArrow, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(track?.user?.username, getRelativeTime(comment.createdAt).takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                MomentPill(comment.trackTimestamp, scheme.onTertiaryContainer, scheme.tertiaryContainer)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.FormatQuote, null, tint = scheme.tertiary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    com.alananasss.kittytune.ui.profile.decodeHtmlEntities(comment.body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onTertiaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                        .background(scheme.tertiaryContainer)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** Every comment of the artist, newest first, more coming in as the end is reached. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistCommentsScreen(
    title: String,
    comments: List<Comment>,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
            itemsIndexed(comments, key = { _, c -> c.id }) { index, comment ->
                if (index >= comments.size - 5 && !profileViewModel.isCommentsLoadingMore) {
                    LaunchedEffect(comments.size) { profileViewModel.loadMoreUserComments() }
                }
                ArtistCommentRow(
                    comment,
                    artistGroupShape(index, comments.size),
                    playerViewModel,
                    Modifier.padding(horizontal = ARTIST_GUTTER).padding(bottom = GROUP_GAP),
                )
            }
            if (profileViewModel.isCommentsLoadingMore) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
            }
        }
    }
}
