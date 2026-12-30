@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.CountryCatalog
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.ScrollableLazyRow
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.viewableCover
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.text.NumberFormat

/*
 * One's own profile, in the language of the artist pages and the home (the profile redesign): the banner as a card
 * in the gutter (or, without one, a field of the theme's Material shapes), the portrait cut to a cookie overlapping
 * it with a pencil badge to edit, the name large, the counts as pills that open what they count, the everyday
 * actions as one row, the passport, the yearly recap and the stats as one group of tiles, and under it one's
 * tracks, likes, playlists, reposts and comments in the same shelves as an artist's. It replaces a blurred header
 * with a column of full-width buttons that looked like nothing else in the app.
 */

private val BANNER_HEIGHT = 260.dp
private val AVATAR_OVERLAP = 92.dp

@Composable
internal fun OwnProfileHero(
    user: User,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    onEdit: () -> Unit,
    onNavigate: (String) -> Unit,
    onFollowers: () -> Unit,
    onFollowings: () -> Unit,
    onAbout: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val portrait = user.avatarUrl.takeIf { !it.isDefaultAvatar() }?.getHighResAvatarUrl()
    val banner = user.bannerUrl
    val locale = com.alananasss.kittytune.core.Strings.locale()
    fun count(n: Int) = NumberFormat.getIntegerInstance(locale).format(n)

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER).padding(top = 8.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = AVATAR_OVERLAP)
                    .height(BANNER_HEIGHT)
                    .clip(RoundedCornerShape(32.dp))
                    .background(scheme.surfaceContainerHigh)
                    .then(if (banner != null) Modifier.pointerHoverIcon(PointerIcon.Hand).viewableCover(banner) else Modifier),
            ) {
                if (banner != null) {
                    AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    // No banner: the theme's own shapes, large, rather than a blurred portrait.
                    Box(Modifier.offset(x = (-40).dp, y = (-90).dp).size(300.dp).rotate(-12f).clip(MaterialShapes.Cookie12Sided.toShape()).background(scheme.primaryContainer))
                    Box(Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-40).dp).size(340.dp).rotate(14f).clip(MaterialShapes.Sunny.toShape()).background(scheme.tertiaryContainer))
                    Box(Modifier.align(Alignment.BottomCenter).offset(y = 70.dp).size(180.dp).rotate(20f).clip(MaterialShapes.Clover4Leaf.toShape()).background(scheme.secondaryContainer))
                }
            }
            Row(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.Bottom) {
                Box {
                    ArtistCookieAvatar(portrait ?: user.avatarUrl, portrait, ring = scheme.background)
                    // The pencil: the profile's own edit, on the picture that is most often changed.
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(46.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(scheme.background)
                            .padding(4.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(scheme.primary)
                            .clickable(onClick = onEdit)
                            .pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Edit, str("profile_edit"), tint = scheme.onPrimary, modifier = Modifier.size(18.dp)) }
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                    Text(
                        str("profile_your_profile").uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        letterSpacing = 1.8.sp,
                        maxLines = 1,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            user.username ?: str("unknown_artist"),
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (user.verified) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER).padding(top = 16.dp).widthIn(max = 1100.dp)) {
            val collection: (String) -> Unit = { section -> onNavigate("profile_collection:${user.id}:$section") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArtistFactPill(Icons.Rounded.Group, "${count(user.followersCount)} ${str("profile_followers")}", onFollowers)
                ArtistFactPill(Icons.Rounded.PersonAdd, "${count(user.followingsCount)} ${str("profile_followings")}", onFollowings)
                val likes = rememberOwnLikesCount(apiCount = if (user.likesCount > 0) user.likesCount else profileViewModel.likedTracks.size)
                if (likes > 0) ArtistFactPill(Icons.Rounded.Favorite, "${count(likes)} ${str("profile_tab_likes")}") { collection("likes") }
                if (user.trackCount > 0) ArtistFactPill(Icons.Rounded.MusicNote, pluralStr("playlist_num_tracks", user.trackCount)) { collection("tracks") }
                CountryCatalog.formatLocation(user.city, user.countryCode, user.country, locale)?.let {
                    ArtistFactPill(Icons.Rounded.Place, it)
                }
            }
            user.description?.takeIf { it.isNotBlank() }?.let(::decodeHtmlEntities)?.let { about ->
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        about.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TextButton(onClick = onAbout, shapes = ButtonDefaults.shapes()) {
                        Text(str("artist_read_more"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            OwnProfileActions(playerViewModel, onEdit, onNavigate)
            Spacer(Modifier.height(18.dp))
            OwnProfileShortcuts(onNavigate)
        }
    }
}

/** Edit, upload, history and messages, in one row of the app's buttons. */
@Composable
private fun OwnProfileActions(playerViewModel: PlayerViewModel, onEdit: () -> Unit, onNavigate: (String) -> Unit) {
    val unread by com.alananasss.kittytune.data.messages.MessagesRepository.unreadCount.collectAsState()
    LaunchedEffect(Unit) { com.alananasss.kittytune.data.messages.MessagesRepository.refreshUnread() }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { onNavigate("upload") }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp), contentPadding = PaddingValues(horizontal = 22.dp)) {
            Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp))
            Text(str("upload_screen_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        FilledTonalButton(onClick = { onNavigate("studio") }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
            Icon(Icons.Rounded.BarChart, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
            Text(str("studio_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        FilledTonalButton(onClick = onEdit, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
            Text(str("profile_edit"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        FilledTonalButton(onClick = { onNavigate("history") }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
            Icon(Icons.Rounded.History, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
            Text(str("history_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        if (com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId)) {
            FilledTonalButton(onClick = { onNavigate("messages") }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
                BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else unread.toString()) } }) {
                    Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(str("messages_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The passport, the yearly recap and the listening stats, as one group of tonal tiles (wide outer corners). */
@Composable
private fun OwnProfileShortcuts(onNavigate: (String) -> Unit) {
    val tiles = listOf(
        Triple(Icons.Rounded.Badge, "passport_title" to "passport_tagline", "music_passport"),
        Triple(Icons.Rounded.Celebration, "profile_wrapped_title" to "profile_wrapped_sub", "wrapped_hub"),
        Triple(Icons.Rounded.Insights, "nav_stats" to "profile_stats_sub", "listening_stats"),
    )
    // Side by side when there is room for their names, one under the other when there is not.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 720.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                tiles.forEachIndexed { i, (icon, texts, destination) ->
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) 24.dp else 8.dp, bottomStart = if (i == 0) 24.dp else 8.dp,
                        topEnd = if (i == tiles.lastIndex) 24.dp else 8.dp, bottomEnd = if (i == tiles.lastIndex) 24.dp else 8.dp,
                    )
                    ShortcutTile(icon, str(texts.first), str(texts.second), i, shape, Modifier.weight(1f)) { onNavigate(destination) }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                tiles.forEachIndexed { i, (icon, texts, destination) ->
                    ShortcutTile(icon, str(texts.first), str(texts.second), i, artistGroupShape(i, tiles.size, outer = 24.dp, inner = 8.dp), Modifier.fillMaxWidth()) { onNavigate(destination) }
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(icon: ImageVector, title: String, subtitle: String, index: Int, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val accent = com.alananasss.kittytune.ui.main.shelfAccent(index)
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = accent.container,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(140),
        label = "ownShortcut",
    )
    Row(
        modifier
            .height(76.dp)
            .pressScale(interaction)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(accent.shape).background(if (hovered) accent.onContainer else accent.container), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (hovered) accent.container else accent.onContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (hovered) accent.onContainer else MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (hovered) accent.onContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One's own profile under its header: one's tracks, likes, playlists, reposts and comments, as an artist's are. */
internal fun LazyListScope.ownProfileBody(
    user: User,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    context: com.alananasss.kittytune.ui.player.PlaybackContext?,
    allTracks: List<com.alananasss.kittytune.domain.Track>,
    likedTracks: List<com.alananasss.kittytune.domain.Track>,
    repostedTracks: List<com.alananasss.kittytune.domain.Track>,
    onNavigate: (String) -> Unit,
) {
    val open: (String) -> Unit = { section -> onNavigate("profile_collection:${user.id}:$section") }

    if (likedTracks.isNotEmpty()) item(key = "own_likes") {
        val notes = remember(likedTracks) { likedTracks.take(6).mapNotNull { t -> agoLabel(t.likedAt)?.let { t.id to it } }.toMap() }
        Column {
            ArtistSectionTitle(str("profile_tab_likes"), onOpen = { open("likes") }, icon = Icons.Rounded.Favorite, accentIndex = 0, subtitle = str("profile_likes_sub"))
            ArtistTrackGroup(likedTracks.take(6), likedTracks, playerViewModel, null, showDate = false, showPlays = true, notes = notes)
        }
    }
    if (allTracks.isNotEmpty()) item(key = "own_tracks") {
        Column {
            ArtistSectionTitle(str("profile_tab_tracks"), onOpen = { open("tracks") }, icon = Icons.Rounded.MusicNote, accentIndex = 1, subtitle = str("artist_tracks_sub"))
            ArtistTrackGroup(allTracks.take(5), allTracks, playerViewModel, context, showDate = true, showPlays = true)
        }
    }
    if (profileViewModel.playlists.isNotEmpty()) item(key = "own_playlists") {
        ProfileHorizontalCarouselRow(
            title = str("lib_playlists"),
            items = profileViewModel.playlists,
            onTitleClick = { open("playlists") },
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            accentIndex = 2,
        ) { playlist -> ProfileSquareCard(playlist) { onNavigate(playlist.id.toString()) } }
    }
    if (repostedTracks.isNotEmpty()) item(key = "own_reposts") {
        val captions = profileViewModel.ownRepostCaptions()
        val shown = repostedTracks.take(20)
        val reserve = shown.any { !captions[it.id].isNullOrBlank() }
        Column {
            ArtistSectionTitle(str("profile_tab_reposts"), onOpen = { open("reposts") }, icon = Icons.Rounded.Repeat, accentIndex = 3, subtitle = str("profile_reposts_sub"))
            ScrollableLazyRow(contentPadding = PaddingValues(horizontal = ARTIST_GUTTER), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(shown, key = { _, t -> t.id }) { index, track ->
                    ArtistRepostCard(track, captions[track.id], reserve, playerViewModel) { playerViewModel.playPlaylist(repostedTracks, startIndex = index) }
                }
            }
        }
    }
    if (profileViewModel.userComments.isNotEmpty()) item(key = "own_comments") {
        Column {
            ArtistSectionTitle(str("profile_tab_comments"), onOpen = { open("comments") }, icon = Icons.AutoMirrored.Rounded.Comment, accentIndex = 4, subtitle = str("profile_comments_sub"))
            ScrollableLazyRow(contentPadding = PaddingValues(horizontal = ARTIST_GUTTER), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(profileViewModel.userComments.take(20), key = { _, c -> c.id }) { _, comment -> ArtistCommentCard(comment, playerViewModel) }
            }
        }
    }
    if (likedTracks.isEmpty() && allTracks.isEmpty() && profileViewModel.playlists.isEmpty() && repostedTracks.isEmpty()) item(key = "own_empty") {
        Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).clip(MaterialShapes.SoftBurst.toShape()).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(str("profile_empty"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The words on the listener's own reposts, with what was just changed from a track's menu on top. */
@Composable
internal fun ProfileViewModel.ownRepostCaptions(): Map<Long, String> {
    val current by com.alananasss.kittytune.data.RepostRepository.repostCaptions.collectAsState()
    return repostCaptions + current
}
