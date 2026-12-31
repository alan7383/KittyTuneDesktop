package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.ThumbDown
import com.alananasss.kittytune.ui.common.BlockPersonDialog
import com.alananasss.kittytune.data.AccountBlocks
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.onClick
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import com.alananasss.kittytune.ui.common.PlayingBars
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.mix.ArtistMixes
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.monthlyListenersLabel
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.common.rememberArtistProfile
import com.alananasss.kittytune.ui.common.viewableCover
import com.alananasss.kittytune.ui.library.LibraryViewModel
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * The top of an artist's page (issue #66).
 *
 * The banner is shown as it is, full size: it used to be fetched at 128 px and blurred, which is the "pixelated
 * header" from the report. When SoundCloud has none, the artist's header from their streaming profile is used,
 * and only when neither exists does the blurred portrait stand in. The name, the monthly listeners and a few
 * lines about the artist sit over its lower edge, with the actions under them: listen, a trailer of the top
 * songs, follow, pin to the library, and a menu with the rest.
 */
/**
 * The stand-in banner for an artist with none (tester's list, 40): a field of the colour of their best song's sleeve,
 * deep enough for the name to read on it, and their best songs' sleeves fanned out across its right side, sharp, as
 * records laid on a table. The blurred row of covers it replaces read as a smudge.
 */
@Composable
private fun ArtistCoverCollage(covers: List<String>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val lead = covers.first()
    var extracted by remember(lead) { mutableStateOf<Color?>(null) }
    androidx.compose.runtime.LaunchedEffect(lead) {
        extracted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.alananasss.kittytune.ui.player.ArtworkPalette.dominantColorCached(lead, preferLight = false)
        }?.let(::collageTone)
    }
    val base by androidx.compose.animation.animateColorAsState(extracted ?: scheme.surfaceContainerHigh, androidx.compose.animation.core.tween(450), label = "collageTone")
    BoxWithConstraints(
        modifier
            .clipToBounds()
            .background(Brush.linearGradient(listOf(base, androidx.compose.ui.graphics.lerp(base, Color.Black, 0.6f)))),
    ) {
        val side = maxHeight * 0.6f
        val shown = covers.take(4)
        val middle = (shown.size - 1) / 2f
        Box(Modifier.align(Alignment.CenterEnd).padding(end = side * 0.55f).offset(y = -maxHeight * 0.08f)) {
            // Outermost first, so the middle ones lie on top.
            shown.indices.sortedByDescending { kotlin.math.abs(it - middle) }.forEach { i ->
                val step = i - middle
                AsyncImage(
                    model = shown[i],
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(side)
                        .graphicsLayer {
                            translationX = step * side.toPx() * 0.52f
                            translationY = kotlin.math.abs(step) * side.toPx() * 0.06f
                            rotationZ = step * 7f
                        }
                        .shadow(18.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
        }
    }
}

/** The sleeve's colour, deep and not dull: the field the artist's name sits on. */
private fun collageTone(color: Color): Color {
    val hsv = com.alananasss.kittytune.core.Hsb.fromRgb(
        (color.red * 255).toInt(),
        (color.green * 255).toInt(),
        (color.blue * 255).toInt(),
    )
    val saturation = if (hsv[1] < 0.08f) hsv[1] else hsv[1].coerceIn(0.4f, 0.75f)
    return Color.hsv(hsv[0] * 360f, saturation, hsv[2].coerceIn(0.3f, 0.5f))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistHero(
    user: User,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    artistContext: PlaybackContext?,
    onNavigate: (String) -> Unit,
    onAbout: () -> Unit,
) {
    val ownTitles = remember(profileViewModel.popularTracks.size, profileViewModel.allTracks.size, user.id) { profileViewModel.ownTrackTitles }
    val profile = com.alananasss.kittytune.ui.common.rememberArtistProfileFor(user, ownTitles, profileViewModel.isExternalProfile)
    val streamingBanner = com.alananasss.kittytune.ui.common.rememberArtistBannerFor(user, ownTitles, profileViewModel.isExternalProfile)
    val banner = user.bannerUrl ?: profileViewModel.spotifyArtist?.headerImageUrl ?: streamingBanner
    val portrait = user.avatarUrl.takeIf { !it.isDefaultAvatar() }?.getHighResAvatarUrl() ?: profile?.avatarUrl
    val heroCovers = remember(profileViewModel.popularTracks.size) {
        profileViewModel.popularTracks.mapNotNull { it.fullResArtwork.takeIf { url -> url.isNotBlank() } }.distinct().take(4)
    }
    val scheme = MaterialTheme.colorScheme
    val about = (user.description?.takeIf { it.isNotBlank() } ?: profile?.biography)?.let(::decodeHtmlEntities)
    val verified = user.verified || profile?.isVerified == true

    Column(Modifier.fillMaxWidth()) {
        // The banner as a card in the page's gutter, like every other surface of the app, with the portrait cut to
        // a cookie overlapping its lower edge and the name beside it, on the page rather than on the picture.
        Box(Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER).padding(top = 8.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = AVATAR_OVERLAP)
                    .height(BANNER_HEIGHT)
                    .clip(RoundedCornerShape(BANNER_CORNER))
                    .background(scheme.surfaceContainerHigh)
                    // The banner opens large in the app's picture viewer, with its copy and save.
                    .then(if (banner != null) Modifier.pointerHoverIcon(PointerIcon.Hand).viewableCover(banner) else Modifier),
            ) {
                when {
                    banner != null -> AsyncImage(
                        model = banner,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    heroCovers.size >= 3 -> ArtistCoverCollage(heroCovers, Modifier.fillMaxSize())
                    portrait != null -> AsyncImage(
                        model = portrait,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(48.dp),
                    )
                    else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer))))
                }
                // A little shade at the top, where the bar's buttons sit, and at the foot, under the portrait.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.28f),
                            0.3f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.3f),
                        )
                    )
                )
            }
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                ArtistCookieAvatar(portrait ?: user.avatarUrl, portrait, ring = scheme.background)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val eyebrow = profileViewModel.externalProviderLabel?.let {
                            "${str("generic_artist").uppercase()} • ${it.uppercase()}"
                        } ?: str("generic_artist").uppercase()
                        Text(
                            eyebrow,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                            letterSpacing = 1.8.sp,
                            maxLines = 1,
                        )
                        if (verified) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = user.username ?: str("unknown_artist"),
                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
                        color = scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER).padding(top = 16.dp).widthIn(max = 1100.dp)) {
            val me = playerViewModel.currentUserId
            val signedIn = com.alananasss.kittytune.data.messages.messagingAvailable(me)
            val socialId = if (signedIn && !profileViewModel.isExternalProfile && !profileViewModel.isCurrentUser && user.id != me) user.id else 0L
            LaunchedEffect(socialId) { profileViewModel.social.load(socialId) }
            val locale = com.alananasss.kittytune.core.Strings.locale()
            val listeners = profileViewModel.spotifyArtist?.monthlyListeners?.takeIf { it > 0 } ?: profile?.monthlyListeners
            val followerCount = when {
                profileViewModel.isSpotifyProfile -> profileViewModel.spotifyArtist?.followers?.takeIf { it > 0 }
                else -> user.followersCount.takeIf { it > 0 }?.toLong()
            }
            val facts = listOfNotNull(
                listeners?.let { Icons.Rounded.Headphones to monthlyListenersLabel(it) },
                profileViewModel.spotifyArtist?.worldRank?.takeIf { it > 0 }?.let {
                    Icons.Rounded.AutoAwesome to str("spotify_world_rank", it)
                },
                followerCount?.let {
                    Icons.Rounded.Group to "${NumberFormat.getIntegerInstance(locale).format(it)} ${str("profile_followers")}"
                },
                user.trackCount.takeIf { it > 0 && !profileViewModel.isExternalProfile }?.let {
                    Icons.Rounded.MusicNote to pluralStr("playlist_num_tracks", it)
                },
                com.alananasss.kittytune.domain.CountryCatalog.formatLocation(
                    city = user.city,
                    countryCode = user.countryCode,
                    countryName = user.country,
                    displayLocale = locale,
                )?.let { Icons.Rounded.Place to it },
            )
            val likedByYou = rememberLikedByYou(if (profileViewModel.isExternalProfile || profileViewModel.isCurrentUser) 0L else user.id)
            if (facts.isNotEmpty() || likedByYou.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    facts.forEach { (icon, text) -> ArtistFactPill(icon, text) }
                    KnownFollowersPill(profileViewModel.social, onPerson = playerViewModel::navigateToArtist)
                    LikedByYouSection(likedByYou.size, user.avatarUrl, onOpen = { onNavigate("profile_collection:${user.id}:$LIKED_BY_YOU") })
                }
            }
            if (about != null) {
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
            ArtistActions(user, profileViewModel, playerViewModel, artistContext, onNavigate, onAbout)
        }
    }
}

/** "&#x1f3a7;" and "&amp;" as the characters they stand for: some bios come with their emoji escaped. */
internal fun decodeHtmlEntities(text: String): String {
    if ('&' !in text) return text
    return Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|#39);").replace(text) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            else -> {
                val code = if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                code?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: m.value
            }
        }
    }
}

/** The portrait cut to a cookie, in a ring of the page's colour; it turns a little under the pointer, as on the home. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistCookieAvatar(avatar: String?, viewable: String?, ring: Color) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val turn by androidx.compose.animation.core.animateFloatAsState(
        if (hovered) 24f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow),
        label = "artistAvatarTurn",
    )
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    Box(
        Modifier
            .size(AVATAR_SIZE)
            .graphicsLayer { rotationZ = turn }
            .clip(cookie)
            .background(ring)
            .hoverable(interaction),
        contentAlignment = Alignment.Center,
    ) {
        ArtistAvatar(
            avatarUrl = avatar,
            modifier = Modifier
                .size(AVATAR_SIZE - AVATAR_RING * 2)
                .graphicsLayer { rotationZ = -turn }
                .clip(cookie)
                .viewableCover(viewable),
        )
    }
}

/** One fact about the artist (listeners, followers, songs, where they are from), as a tonal pill with its icon. */
@Composable
internal fun ArtistFactPill(icon: ImageVector, text: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .padding(start = 12.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/**
 * The artist's buttons: listen and shuffle as one connected pair, the trailer, follow, pin, and a menu with the rest.
 *
 * "Listen" plays their songs in the order the page lists them, newest first, from the first one: it used to start on
 * the most popular, which is not where an artist's songs begin. "Shuffle" mixes every song they have put out, all
 * pages of them, not only the ones loaded with the page.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistActions(
    user: User,
    profileViewModel: ProfileViewModel,
    playerViewModel: PlayerViewModel,
    artistContext: PlaybackContext?,
    onNavigate: (String) -> Unit,
    onAbout: () -> Unit,
) {
    val libraryViewModel: LibraryViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        LibraryViewModel(com.alananasss.kittytune.core.AppInstance.application)
    }
    val isSaved by DownloadManager.isArtistSavedFlow(user.id).collectAsState(initial = null)
    val pinKey = "artist_${user.id}"
    // Read from the library's own state, so the pin shows what is true once the library has loaded and follows
    // a change made anywhere, instead of being a copy taken at the first frame.
    val itemMetas by libraryViewModel.allItemMetas.collectAsState()
    val isPinned = itemMetas[pinKey]?.isPinned == true
    var menuOpen by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var shuffling by remember { mutableStateOf(false) }
    // On SoundCloud, unlike "Hide artist" which only concerns this app. The social part is loaded for signed-in people only.
    val canBlock = profileViewModel.social.artistId == user.id && user.id > 0L
    val blocked = canBlock && AccountBlocks.isBlocked(user.id)
    var askBlock by remember { mutableStateOf(false) }
    if (askBlock) BlockPersonDialog(user.id, user.username) { askBlock = false }
    // Asking SoundCloud for a track or an album this artist does not have there.
    var askMissing by remember { mutableStateOf(false) }
    if (askMissing) MissingMusicDialog(user.id, user.username) { askMissing = false }
    val scope = rememberCoroutineScope()
    // Content filtering (issue #41): the queues skip blocked tracks.
    val popular = rememberFilteredTracks(profileViewModel.popularTracks.ifEmpty { profileViewModel.allTracks })
    val inOrder = rememberFilteredTracks(profileViewModel.allTracks.ifEmpty { profileViewModel.popularTracks })
    val context = artistContext ?: PlaybackContext(user.username.orEmpty(), "profile:${user.id}")

    // What is playing says what these buttons are: listening to this artist, or their trailer. They show it, and a
    // press pauses and resumes it instead of starting it over.
    val playingContext = playerViewModel.currentContext?.navigationId
    val isListening = playingContext == context.navigationId
    val isTrailer = playingContext == PlayerViewModel.TRAILER_NAV_PREFIX + context.navigationId
    val isPlaying = playerViewModel.isPlaying

    if (showShare) ArtistShareDialog(rememberArtistShareCard(user, profileViewModel), onDismiss = { showShare = false }, canMessage = com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId))
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (blocked) {
            FilledTonalButton(
                onClick = { askBlock = true },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
                modifier = Modifier.height(56.dp),
            ) {
                Icon(Icons.Rounded.Block, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(str("blocked_label"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!blocked) PlayShuffleRow(
            onPlay = {
                if (isListening) playerViewModel.togglePlayPause()
                else if (inOrder.isNotEmpty()) playerViewModel.playPlaylist(inOrder.toList(), 0, context, respectShuffle = false)
            },
            onShuffle = {
                if (shuffling) return@PlayShuffleRow
                scope.launch {
                    shuffling = true
                    try {
                        val all = if (profileViewModel.isExternalProfile) profileViewModel.allTracks.toList() else profileViewModel.loadAllTracks()
                        val pool = com.alananasss.kittytune.ui.common.filterBlockedTracks(
                            (all + profileViewModel.popularTracks).distinctBy { it.id }
                        )
                        playerViewModel.playPlaylistShuffled(pool, context)
                    } finally {
                        shuffling = false
                    }
                }
            },
            enabled = inOrder.isNotEmpty() || isListening,
            height = 56.dp,
            playContent = {
                if (isListening) {
                    PlayingBars(isPlaying = isPlaying, color = LocalContentColor.current, modifier = Modifier.size(22.dp))
                } else {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    str(if (!isListening) "artist_listen" else if (isPlaying) "artist_listening" else "artist_resume"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            shuffleContent = {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    if (shuffling) androidx.compose.material3.LoadingIndicator(Modifier.size(26.dp), color = LocalContentColor.current)
                    else Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(str("btn_shuffle"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            },
        )
        if (!blocked) Tip(str("artist_trailer_tip")) {
            FilledTonalButton(
                onClick = {
                    if (isTrailer) playerViewModel.togglePlayPause()
                    else playerViewModel.playTrailer(popular.toList(), context)
                },
                enabled = popular.isNotEmpty() || isTrailer,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.height(56.dp),
            ) {
                if (isTrailer) {
                    PlayingBars(isPlaying = isPlaying, color = LocalContentColor.current, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Rounded.SlowMotionVideo, null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    str(if (!isTrailer) "artist_trailer" else if (isPlaying) "artist_trailer_playing" else "artist_resume"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (profileViewModel.canFollowArtist && !blocked) {
            val following = isSaved != null
            androidx.compose.material3.ToggleButton(
                checked = following,
                onCheckedChange = {
                    if (following) profileViewModel.social.forgetNotices()
                    DownloadManager.toggleSaveArtist(user)
                },
                modifier = Modifier.height(56.dp),
            ) {
                Icon(if (following) Icons.Rounded.Check else Icons.Rounded.PersonAdd, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(str(if (following) "artist_following" else "btn_follow"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            if (following) ArtistNoticesButton(profileViewModel.social)
            // A direct message, through SoundCloud's own messaging (see data/messages); not in guest mode or external catalogs.
            if (!profileViewModel.isExternalProfile && com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId)) Tip(str("messages_send_to", user.username.orEmpty())) {
                FilledTonalIconButton(
                    onClick = { onNavigate("chat:${user.id}") },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(Icons.Rounded.Forum, contentDescription = str("messages_send_to", user.username.orEmpty()))
                }
            }
            // Pinned in the library's list at the top of the left panel; following comes with it, since only a
            // followed artist is in the library at all.
            Tip(if (isPinned) str("artist_unpin") else str("artist_pin")) {
                androidx.compose.material3.FilledTonalIconToggleButton(
                    checked = isPinned,
                    onCheckedChange = {
                        if (isSaved == null) DownloadManager.toggleSaveArtist(user)
                        libraryViewModel.togglePinItem(pinKey)
                    },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = null)
                }
            }
        }
        Box {
            Tip(str("artist_more")) {
                FilledTonalIconButton(onClick = { menuOpen = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = str("artist_more"))
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, shape = RoundedCornerShape(16.dp)) {
                ArtistMenuItem(Icons.Rounded.AutoAwesome, str("artist_mix_style", user.username.orEmpty())) {
                    menuOpen = false
                    scope.launch {
                        val tracks = ArtistMixes.inTheStyleOf(user.id.takeIf { !profileViewModel.isExternalProfile }, user.username.orEmpty())
                        if (tracks.isNotEmpty()) playerViewModel.playPlaylist(tracks, 0, context, respectShuffle = false)
                    }
                }
                val radioDest = artistRadioDestination(user, profileViewModel)
                if (radioDest != null) {
                    ArtistMenuItem(Icons.Rounded.Radio, str("artist_mix_radio", user.username.orEmpty())) {
                        menuOpen = false
                        onNavigate(radioDest)
                    }
                }
                ArtistMenuItem(Icons.Rounded.Share, str("btn_share")) {
                    menuOpen = false
                    showShare = true
                }
                val artistLink = user.permalinkUrl?.takeIf { it.contains("soundcloud.com") }
                if (artistLink != null && com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId)) {
                    ArtistMenuItem(Icons.Rounded.Forum, str("messages_send_in_message")) {
                        menuOpen = false
                        com.alananasss.kittytune.ui.messages.MessageShare.open(
                            com.alananasss.kittytune.ui.messages.ShareInMessage(
                                user.username.orEmpty(), str("generic_artist"), user.avatarUrl?.getHighResAvatarUrl(), artistLink, roundArtwork = true,
                                shareable = com.alananasss.kittytune.ui.share.CopyLink.shareableOf(user),
                            )
                        )
                    }
                }
                ArtistMenuItem(Icons.Rounded.Info, str("artist_about")) {
                    menuOpen = false
                    onAbout()
                }
                if (!profileViewModel.isExternalProfile && user.id > 0L && user.id != playerViewModel.currentUserId) {
                    ArtistMenuItem(Icons.Rounded.LibraryMusic, str("missing_music_menu")) {
                        menuOpen = false
                        askMissing = true
                    }
                }
                if (profileViewModel.social.artistId == user.id && user.id > 0L) {
                    ArtistMenuItem(Icons.Rounded.Flag, str("menu_report")) {
                        menuOpen = false
                        com.alananasss.kittytune.core.openUrl(
                            com.alananasss.kittytune.ui.player.reportUrl(playerViewModel.currentUserId, "soundcloud:users:${user.id}")
                        )
                    }
                }
                if (canBlock) {
                    ArtistMenuItem(
                        icon = if (blocked) Icons.Rounded.PersonAdd else Icons.Rounded.Block,
                        text = str(if (blocked) "comment_unblock_user" else "comment_block_user"),
                        danger = !blocked,
                    ) {
                        menuOpen = false
                        askBlock = true
                    }
                }
                val blockedArtistIds by com.alananasss.kittytune.data.BlockManager.blockedArtistIdsFlow.collectAsState()
                val isArtistBlocked = user.id in blockedArtistIds
                ArtistMenuItem(
                    icon = if (isArtistBlocked) Icons.Rounded.Person else Icons.Rounded.PersonOff,
                    text = if (isArtistBlocked) str("menu_unblock_artist") else str("menu_block_artist"),
                    danger = !isArtistBlocked,
                ) {
                    menuOpen = false
                    if (isArtistBlocked) {
                        com.alananasss.kittytune.data.BlockManager.unblockArtist(user.id)
                    } else {
                        com.alananasss.kittytune.data.BlockManager.blockArtist(
                            artistId = user.id,
                            artistName = user.username.orEmpty(),
                            avatarUrl = user.avatarUrl,
                            source = profileViewModel.providerSource,
                            currentlyPlayingTrack = playerViewModel.currentTrack,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ArtistMenuItem(Icons.Rounded.ThumbDown, str("artist_dislike"), danger = true) {
                    menuOpen = false
                    com.alananasss.kittytune.data.wave.WaveFeedback.dislikeArtist(user.username.orEmpty())
                    Toaster.show(str("artist_disliked"))
                }
            }
        }
    }
}

@Composable
private fun ArtistMenuItem(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(text, color = color) },
        leadingIcon = { Icon(icon, null, tint = if (danger) color else MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}

/** One of the buttons at the foot of an artist's page: what it is called, how many there are, and where it goes. */
internal data class ArtistMoreEntry(val icon: ImageVector, val label: String, val count: Int, val section: String)

/** The small things beside an artist's music, as buttons that open them (round 2 of the tester's list, item 8.2). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ArtistMoreRow(entries: List<ArtistMoreEntry>, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        ArtistSectionTitle(str("artist_more_title"), onOpen = null, icon = Icons.Rounded.Apps, accentIndex = 2)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(horizontal = ARTIST_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                FilledTonalButton(
                    onClick = { onOpen(entry.section) },
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(entry.icon, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(entry.label, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        NumberFormat.getIntegerInstance(com.alananasss.kittytune.core.Strings.locale()).format(entry.count),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Canonical route identifier for an artist profile or its sub-collection screens (never a fake hash for external catalogs). */
internal fun User.artistRouteId(provider: String? = null): String {
    val rawUrn = urn.orEmpty()
    return when {
        rawUrn.startsWith("spotify:artist:") -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(rawUrn)}"
        rawUrn.startsWith("deezer:artist:") -> "deezer_artist:${rawUrn.removePrefix("deezer:artist:")}"
        rawUrn.startsWith("tidal:artist:") -> "tidal_artist:${rawUrn.removePrefix("tidal:artist:")}"
        rawUrn.startsWith("qobuz:artist:") -> "qobuz_artist:${rawUrn.removePrefix("qobuz:artist:")}"
        provider == "spotify" && !permalink.isNullOrBlank() -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(permalink)}"
        provider in setOf("deezer", "tidal", "qobuz") && !permalink.isNullOrBlank() -> "${provider}_artist:$permalink"
        else -> id.toString()
    }
}

/** Destination id for an album or playlist card across SoundCloud and external catalogs. */
internal fun externalCollectionDestination(playlist: Playlist): String {
    val rawUrn = playlist.urn
    return if (rawUrn != null && (
            rawUrn.startsWith("spotify:") ||
                rawUrn.startsWith("deezer:") ||
                rawUrn.startsWith("tidal:") ||
                rawUrn.startsWith("qobuz:") ||
                rawUrn.startsWith("vk:")
            )
    ) {
        rawUrn
    } else {
        playlist.id.toString()
    }
}

/** Where an artist's radio opens: the catalogue's for a streaming profile, SoundCloud's station otherwise, or null when unsupported. */
internal fun artistRadioDestination(user: User, profileViewModel: ProfileViewModel): String? =
    when (profileViewModel.providerSource) {
        "spotify" -> {
            val id = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(user.permalink ?: user.urn ?: "")
            id.takeIf { it.isNotBlank() }?.let { "spotify_radio:$it" }
        }
        "deezer" -> {
            val id = (user.permalink ?: user.urn?.removePrefix("deezer:artist:")).orEmpty().trim()
            id.takeIf { it.isNotBlank() }?.let { "deezer_radio:$it" }
        }
        "tidal" -> {
            val seed = profileViewModel.popularTracks.firstOrNull()?.permalink?.removePrefix("tidal:track:")?.trim()
            seed?.takeIf { it.isNotBlank() }?.let { "tidal_radio:$it" }
        }
        "qobuz" -> {
            val seed = profileViewModel.popularTracks.firstOrNull()?.permalink?.removePrefix("qobuz:track:")?.trim()
            seed?.takeIf { it.isNotBlank() }?.let { "qobuz_radio:$it" }
        }
        else -> "station_artist:${user.id}"
    }

/**
 * A section's title, the way the home page draws its shelves: a badge in one of the theme's container colours, cut
 * to a Material shape and carrying the section's icon, the title, a line about it, and the way into all of it as
 * a round arrow right after the words. [accentIndex] picks the badge's colour and shape, so neighbours differ.
 */
@Composable
internal fun ArtistSectionTitle(
    title: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.MusicNote,
    accentIndex: Int = 0,
    subtitle: String? = null,
) {
    com.alananasss.kittytune.ui.main.ShelfHeader(
        title = title,
        subtitle = subtitle,
        icon = icon,
        accent = com.alananasss.kittytune.ui.main.shelfAccent(accentIndex),
        modifier = modifier.padding(top = 28.dp),
        onSeeAll = onOpen,
    )
}

/**
 * A release for the right of the artist's popular songs: its cover, whether it is a song or a record, who made it,
 * and when. The newest one is shown in full; the ones before it are [previous], in a compact card of the same kind:
 * the same tonal surface and shapes, a smaller sleeve and title. They used to be a small sleeve on the page's own
 * colour, which melted into the background and did not belong with the card above (tester's list, 42).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun NewReleaseCard(
    release: ArtistRelease,
    playerViewModel: PlayerViewModel,
    context: PlaybackContext?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    previous: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(if (previous) 20.dp else 24.dp),
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = scheme.surfaceContainerHigh,
        unselectedColor = scheme.surfaceContainer,
        label = "newReleaseContainer",
    )
    val cover = if (previous) 72.dp else 132.dp
    Surface(
        shape = shape,
        color = container,
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.98f)
            .hoverable(interaction)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                playerViewModel.openArtistRelease(release, context, onNavigate)
            }
            .onClick(matcher = androidx.compose.foundation.PointerMatcher.mouse(androidx.compose.ui.input.pointer.PointerButton.Secondary)) { playerViewModel.showArtistReleaseOptions(release) },
    ) {
        Row(Modifier.padding(if (previous) 12.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = release.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(cover).clip(RoundedCornerShape(if (previous) 14.dp else 16.dp)).background(scheme.surfaceVariant),
            )
            Spacer(Modifier.width(if (previous) 14.dp else 16.dp))
            Column(Modifier.weight(1f)) {
                val today = java.time.LocalDate.now()
                // Only the newest says how fresh it is; on the others it would only crowd a smaller card.
                if (!previous) release.freshness(today)?.let {
                    ReleaseFreshnessBadge(it)
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    release.title,
                    style = if (previous) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = if (previous) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                release.artist.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val released = release.day?.let { formatReleaseDay(it, today) }
                val facts = listOfNotNull(released, release.sizeLabel())
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReleaseKindBadge(release)
                    if (facts.isNotEmpty()) {
                        Text(
                            text = facts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistRelease.sizeLabel(): String? = when (this) {
    is ArtistRelease.Song -> track.durationMs?.takeIf { it > 0 }?.let {
        val seconds = it / 1000
        String.format("%d:%02d", seconds / 60, seconds % 60)
    }
    is ArtistRelease.Record -> playlist.trackCount?.takeIf { it > 0 }?.let { pluralStr("playlist_num_tracks", it) }
}

/** One of the artist's mixes, as the row of mixes shows it. */
internal data class ArtistMix(
    val label: String,
    val title: String,
    val imageUrl: String?,
    val icon: ImageVector,
    val load: suspend () -> List<Track>,
)

/**
 * The mixes for an artist's page: the best of the artist (of each member, for a duo), one in their style, their
 * rare tracks and their radio.
 */
@Composable
internal fun rememberArtistMixes(user: User, profileViewModel: ProfileViewModel): List<ArtistMix> {
    val name = user.username.orEmpty()
    val members = remember(name) { ArtistMixes.membersOf(name) }
    val avatar = user.avatarUrl?.takeIf { !it.isDefaultAvatar() }
    return remember(user.id, members, profileViewModel.popularTracks.size, profileViewModel.allTracks.size) {
        buildList {
            if (members.size >= 2) {
                members.forEach { member ->
                    add(ArtistMix(str("artist_mix_label_best"), str("artist_mix_best", member), null, Icons.Rounded.LocalFireDepartment) {
                        ArtistMixes.bestOf(member)
                    })
                }
            } else {
                val bestCover = profileViewModel.popularTracks.firstOrNull()?.fullResArtwork?.takeIf { it.isNotBlank() } ?: avatar
                add(ArtistMix(str("artist_mix_label_best"), str("artist_mix_best", name), bestCover, Icons.Rounded.LocalFireDepartment) {
                    (profileViewModel.popularTracks + profileViewModel.allTracks).distinctBy { it.id }.sortedByDescending { it.playbackCount }
                })
            }
            add(ArtistMix(str("artist_mix_label_style"), str("artist_mix_style", name), avatar, Icons.Rounded.AutoAwesome) {
                ArtistMixes.inTheStyleOf(user.id.takeIf { !profileViewModel.isExternalProfile }, name)
            })
            if (profileViewModel.allTracks.size > 8) {
                val rareCover = profileViewModel.allTracks.lastOrNull()?.fullResArtwork?.takeIf { it.isNotBlank() } ?: avatar
                add(ArtistMix(str("artist_mix_label_rare"), str("artist_mix_rare"), rareCover, Icons.Rounded.Diamond) {
                    ArtistMixes.rareTracks(profileViewModel.allTracks.toList())
                })
            }
        }
    }
}

/**
 * One of the artist's mixes, as a tonal card in one of the theme's three container colours: a picture cut to the
 * mix's own Material shape (a sun for the best of, a clover for the style, a gem for the rare ones) that turns
 * under the pointer, what kind of mix it is above its name, and a cookie play button that becomes the loading
 * indicator while the mix is put together. The dark washed squares it replaces were the one thing on the page
 * that did not follow the theme.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistMixCard(mix: ArtistMix, accentIndex: Int = 0, onPlay: (List<Track>) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val (container, onContainer, strong, onStrong) = when (Math.floorMod(accentIndex, 3)) {
        0 -> listOf(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, scheme.onPrimary)
        1 -> listOf(scheme.tertiaryContainer, scheme.onTertiaryContainer, scheme.tertiary, scheme.onTertiary)
        else -> listOf(scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary, scheme.onSecondary)
    }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val turn by androidx.compose.animation.core.animateFloatAsState(
        if (hovered) 30f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow),
        label = "mixTurn",
    )
    val corner by animateDpAsState(if (hovered) 36.dp else 28.dp, label = "mixCorner")
    val shape = when (mix.icon) {
        Icons.Rounded.LocalFireDepartment -> MaterialShapes.Sunny
        Icons.Rounded.AutoAwesome -> MaterialShapes.Clover4Leaf
        Icons.Rounded.Diamond -> MaterialShapes.Gem
        else -> MaterialShapes.Cookie9Sided
    }.toShape()
    val play: () -> Unit = {
        if (!isLoading) scope.launch {
            isLoading = true
            try {
                val tracks = mix.load()
                if (tracks.isNotEmpty()) onPlay(tracks)
            } finally {
                isLoading = false
            }
        }
    }
    Row(
        Modifier
            .width(MIX_CARD_WIDTH)
            .height(MIX_CARD_HEIGHT)
            .pressScale(interaction)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = play)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(MIX_ART), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = turn }.clip(shape).background(strong.copy(alpha = 0.22f)))
            if (mix.imageUrl != null) {
                AsyncImage(
                    model = mix.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(MIX_ART - 18.dp).graphicsLayer { rotationZ = turn }.clip(shape).background(scheme.surfaceContainerHighest),
                )
            } else {
                Icon(mix.icon, null, tint = onContainer, modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(mix.icon, null, tint = onContainer.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    mix.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = onContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                mix.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = onContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer { rotationZ = if (hovered) 45f else 0f }
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(strong)
                    .clickable(onClick = play),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.graphicsLayer { rotationZ = if (hovered) -45f else 0f }, contentAlignment = Alignment.Center) {
                    if (isLoading) androidx.compose.material3.LoadingIndicator(Modifier.size(30.dp), color = onStrong)
                    else Icon(Icons.Rounded.PlayArrow, contentDescription = str("action_play"), tint = onStrong, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

private val MIX_CARD_WIDTH = 330.dp
private val MIX_CARD_HEIGHT = 156.dp
private val MIX_ART = 124.dp

private val BANNER_HEIGHT = 300.dp
private val BANNER_CORNER = 32.dp
private val AVATAR_SIZE = 164.dp
private val AVATAR_RING = 7.dp
private val AVATAR_OVERLAP = 92.dp
