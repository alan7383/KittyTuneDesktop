@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.ui.common.PlayingBars
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.main.HOME_GUTTER
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel

/*
 * The pieces of an artist's page, in the home page's language (issue #66, the artist page redesign): grouped rows
 * with wide outer corners and tight joins (22 / 6, three dp apart), Material cookie shapes for the accents, a
 * shaped badge on each section's title, and the page's gutter. The page used to be drawn in a language of its own
 * (a table of songs under a darkened banner, titles with a bare arrow), which is what made it look apart from
 * the rest of the app.
 */

internal val ARTIST_GUTTER: Dp = HOME_GUTTER
private val GROUP_OUTER = 22.dp
private val GROUP_INNER = 6.dp
internal val GROUP_GAP = 3.dp

/** The four corners of one member of a vertical group: wide at the group's ends, tight where members meet. */
internal fun artistGroupShape(index: Int, count: Int, outer: Dp = GROUP_OUTER, inner: Dp = GROUP_INNER): Shape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

/** "1,2 M" for a play count, the way the rest of the app writes big numbers. */
internal fun compactCount(count: Long): String = when {
    count >= 1_000_000_000 -> String.format(java.util.Locale.ROOT, "%.1fB", count / 1_000_000_000.0).replace(".0B", "B")
    count >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 1_000 -> String.format(java.util.Locale.ROOT, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> count.toString()
}

private fun durationLabel(ms: Long?): String {
    if (ms == null || ms <= 0) return ""
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** A song's day out: its release date when the catalogue knows it, the day it was uploaded otherwise. */
@Composable
internal fun trackDayLabel(track: Track): String? {
    val releaseDate = com.alananasss.kittytune.ui.common.rememberReleaseDate(track)
    return remember(releaseDate, track.createdAt) {
        com.alananasss.kittytune.ui.library.formatApiDate(releaseDate ?: track.createdAt).takeIf { it.isNotBlank() }
    }
}

/** "3 d" for SoundCloud's "2026/12/11 22:49:40 +0000" or an ISO time; null when it cannot be read. */
internal fun agoLabel(millis: Long?): String? {
    if (millis == null || millis <= 0L) return null
    val minutes = ((System.currentTimeMillis() - millis).coerceAtLeast(0)) / 60_000
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> str("time_now")
        minutes < 60 -> str("time_minutes_ago", minutes.toInt())
        hours < 24 -> str("time_hours_ago", hours.toInt())
        days < 7 -> str("time_days_ago", days.toInt())
        days < 35 -> str("time_weeks_ago", (days / 7).toInt())
        days < 365 -> str("time_months_ago", (days / 30).toInt().coerceAtLeast(1))
        else -> str("time_years_ago", (days / 365).toInt().coerceAtLeast(1))
    }
}

/**
 * One of the artist's songs, as a member of a group of rows: its cover (a play button on it under the pointer, the
 * bars while it plays), its place, its title and who made it, then when it came out, how much it is played and how
 * long it is. A right click or the button at the end opens the song's menu.
 */
@Composable
internal fun ArtistTrackRow(
    track: Track,
    position: Int,
    shape: Shape,
    playerViewModel: PlayerViewModel,
    showDate: Boolean,
    showPlays: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    note: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val current = playerViewModel.uiCurrentTrack?.id == track.id
    val scheme = MaterialTheme.colorScheme
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered || current,
        selectedColor = if (current) scheme.secondaryContainer else scheme.surfaceContainerHighest,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "artistTrackRow",
    )
    val onBg = if (current) scheme.onSecondaryContainer else scheme.onSurface
    val onBgVariant = if (current) scheme.onSecondaryContainer.copy(alpha = 0.75f) else scheme.onSurfaceVariant
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onPlay)
            .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { playerViewModel.showTrackOptions(track) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        // The title comes first: in a narrow window the date goes, then the plays, rather than the name being cut.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val showDate = showDate && maxWidth >= 640.dp
        val showPlays = showPlays && maxWidth >= 470.dp
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHighest),
                )
                if (hovered || current) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        if (current && playerViewModel.isPlaying) PlayingBars(true, Modifier.size(20.dp), color = Color.White)
                        else Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
            Text(
                position.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = if (current) scheme.onSecondaryContainer else scheme.primary,
                modifier = Modifier.width(44.dp),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        track.title ?: str("untitled_track"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                        color = onBg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.isGoPlus) {
                        Spacer(Modifier.width(6.dp))
                        com.alananasss.kittytune.ui.common.GoPlusBadge(compact = true)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtistLinkText(track = track, onArtistClick = playerViewModel::navigateToTrackArtist, modifier = Modifier.weight(1f, fill = false))
                    com.alananasss.kittytune.ui.common.TrackRowSocialMarkers(track, true)
                    if (note != null) {
                        Text(
                            "  ·  $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = onBgVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (showDate) {
                val day = trackDayLabel(track)
                Text(
                    day.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onBgVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 12.dp).width(116.dp),
                )
            }
            if (showPlays) {
                val plays = track.playbackCount?.takeIf { it > 0 }
                Row(
                    Modifier.padding(start = 12.dp).width(84.dp).clip(CircleShape).clickable(enabled = plays != null) {
                        playerViewModel.navigateToTrackDetails(track.id)
                    },
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (plays != null) {
                        Icon(Icons.Rounded.Headphones, null, tint = onBgVariant, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            compactCount(plays.toLong()),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = onBgVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                durationLabel(track.effectiveFullDurationMs ?: track.durationMs),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = onBgVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp).width(52.dp),
                maxLines = 1,
            )
            Box(Modifier.padding(start = 4.dp).size(40.dp), contentAlignment = Alignment.Center) {
                if (hovered) {
                    IconButton(onClick = { playerViewModel.showTrackOptions(track) }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = str("artist_more"), tint = onBgVariant)
                    }
                }
            }
        }
        }
        if (!caption.isNullOrBlank()) {
            RepostCaptionBubble(caption, Modifier.padding(start = 96.dp, end = 52.dp, top = 6.dp, bottom = 4.dp))
        }
    }
}

/**
 * What the artist wrote with a repost, in a speech bubble: the corner that points at the song is tight, the others
 * round. SoundCloud shows it over the reposted song; it used to be dropped here.
 */
@Composable
internal fun RepostCaptionBubble(caption: String, modifier: Modifier = Modifier, maxLines: Int = 4) {
    val scheme = MaterialTheme.colorScheme
    Text(
        caption,
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSecondaryContainer,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
            .background(scheme.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

/** A group of the artist's songs, one row each, numbered from 1. */
@Composable
internal fun ArtistTrackGroup(
    tracks: List<Track>,
    queue: List<Track>,
    playerViewModel: PlayerViewModel,
    context: PlaybackContext?,
    showDate: Boolean,
    showPlays: Boolean,
    modifier: Modifier = Modifier,
    captions: Map<Long, String> = emptyMap(),
    notes: Map<Long, String> = emptyMap(),
) {
    Column(modifier.padding(horizontal = ARTIST_GUTTER), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
        tracks.forEachIndexed { index, track ->
            ArtistTrackRow(
                track = track,
                position = index + 1,
                shape = artistGroupShape(index, tracks.size),
                playerViewModel = playerViewModel,
                showDate = showDate,
                showPlays = showPlays,
                caption = captions[track.id],
                note = notes[track.id],
                onPlay = {
                    val start = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    playerViewModel.playPlaylist(queue.ifEmpty { tracks }, startIndex = start, context = context)
                },
            )
        }
    }
}

/**
 * A song the artist reposted, for the row of reposts: what they wrote with it first, in its bubble, then the cover,
 * whose corners open up under the pointer, the song and whose it is, and how long ago they shared it.
 */
@Composable
internal fun ArtistRepostCard(
    track: Track,
    caption: String?,
    reserveCaption: Boolean,
    playerViewModel: PlayerViewModel,
    size: Dp = REPOST_CARD,
    onPlay: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 30.dp else 18.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "repostCorner")
    val playing = playerViewModel.isPlaying && playerViewModel.uiCurrentTrack?.id == track.id
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(size)) {
        if (reserveCaption) {
            // The bubble's place is kept when there is nothing to say, so the covers of the row line up.
            Box(Modifier.height(64.dp).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                if (!caption.isNullOrBlank()) RepostCaptionBubble(caption, maxLines = 2)
            }
            Spacer(Modifier.height(8.dp))
        }
        Column(
            Modifier
                .pressScale(interaction)
                .hoverable(interaction)
                .clip(RoundedCornerShape(corner))
                .clickable(interactionSource = interaction, indication = null, onClick = onPlay)
                .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { playerViewModel.showTrackOptions(track) },
        ) {
            Box {
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(RoundedCornerShape(corner)).background(scheme.surfaceContainerHighest),
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = hovered || playing,
                    enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), initialScale = 0.4f) + fadeIn(tween(120)),
                    exit = scaleOut(tween(140), targetScale = 0.6f) + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                ) {
                    Box(
                        Modifier.size(46.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playing) PlayingBars(true, Modifier.size(19.dp), color = scheme.onPrimary)
                        else Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(25.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(track.title.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtistLinkText(track = track, onArtistClick = playerViewModel::navigateToTrackArtist, modifier = Modifier.weight(1f, fill = false))
        }
        agoLabel(track.likedAt)?.let { ago ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Rounded.Repeat, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(ago, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private val REPOST_CARD = 188.dp

/**
 * Every song the artist reposted, newest first, each with what they wrote with it under its title. A table (the
 * list this used to be) has no room for a sentence, so the reposts have a page of their own.
 */
@Composable
internal fun ArtistRepostsScreen(
    title: String,
    tracks: List<Track>,
    captions: Map<Long, String>,
    playerViewModel: PlayerViewModel,
    onBack: () -> Unit,
    emptyText: String? = null,
) {
    val visible = rememberFilteredTracks(tracks)
    val notes = remember(visible) { visible.mapNotNull { t -> agoLabel(t.likedAt)?.let { t.id to it } }.toMap() }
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
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "actions") {
                PlayShuffleRow(
                    onPlay = { playerViewModel.playPlaylist(visible, 0) },
                    onShuffle = { playerViewModel.playPlaylistShuffled(visible) },
                    enabled = visible.isNotEmpty(),
                    modifier = Modifier.padding(horizontal = ARTIST_GUTTER, vertical = 12.dp),
                )
            }
            if (visible.isEmpty() && emptyText != null) item(key = "empty") {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ARTIST_GUTTER, vertical = 12.dp),
                )
            }
            itemsIndexed(visible, key = { _, t -> t.id }) { index, track ->
                ArtistTrackRow(
                    track = track,
                    position = index + 1,
                    shape = artistGroupShape(index, visible.size),
                    playerViewModel = playerViewModel,
                    showDate = false,
                    showPlays = true,
                    caption = captions[track.id],
                    note = notes[track.id],
                    onPlay = { playerViewModel.playPlaylist(visible, startIndex = index) },
                    modifier = Modifier.padding(horizontal = ARTIST_GUTTER).padding(bottom = GROUP_GAP),
                )
            }
        }
    }
}

/**
 * Play and shuffle as one connected pair: the left one round on its left, the right one round on its right, tight
 * where they meet, and each squeezing its corners in when pressed.
 */
@Composable
internal fun PlayShuffleRow(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    playLabel: String = str("btn_play"),
    playContent: (@Composable () -> Unit)? = null,
    shuffleContent: (@Composable () -> Unit)? = null,
    height: Dp = 52.dp,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween)) {
        Button(
            onClick = onPlay,
            enabled = enabled,
            shapes = leadingShapes(),
            contentPadding = PaddingValues(start = 20.dp, end = 24.dp),
            modifier = Modifier.height(height),
        ) {
            if (playContent != null) playContent() else {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(playLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        FilledTonalButton(
            onClick = onShuffle,
            enabled = enabled,
            shapes = trailingShapes(),
            contentPadding = PaddingValues(start = 18.dp, end = 22.dp),
            modifier = Modifier.height(height),
        ) {
            if (shuffleContent != null) shuffleContent() else {
                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(str("btn_shuffle"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun leadingShapes() = ButtonDefaults.shapes(
    shape = RoundedCornerShape(topStart = CornerSize(50), bottomStart = CornerSize(50), topEnd = CornerSize(8.dp), bottomEnd = CornerSize(8.dp)),
    pressedShape = RoundedCornerShape(12.dp),
)

@Composable
private fun trailingShapes() = ButtonDefaults.shapes(
    shape = RoundedCornerShape(topStart = CornerSize(8.dp), bottomStart = CornerSize(8.dp), topEnd = CornerSize(50), bottomEnd = CornerSize(50)),
    pressedShape = RoundedCornerShape(12.dp),
)
