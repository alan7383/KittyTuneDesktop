@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.PlayingBars
import com.alananasss.kittytune.ui.common.ScrollableLazyRow
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.home.HomeFilter
import com.alananasss.kittytune.ui.home.HomeItemNote
import com.alananasss.kittytune.ui.home.HomeLayout
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.home.SectionType
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.utils.SoundCloudLocalizationUtils
import kotlinx.coroutines.delay

/*
 * The home page's shelves (issue #66, round 4: "pas un homescreen monotone").
 *
 * The page used to draw every shelf the same way, a row of 160-dp squares, so twenty shelves read as one long
 * strip. SoundCloud's own home tells its sections apart — a wall of songs with genre chips, two big tiles, a
 * pick of the day, reposts with who reposted them — and the GraphQL page says which is which, so each kind has
 * a shape of its own here, in the language of the end-4 "ii" shell this app's theme already follows: large
 * outer corners with tight inner joins for anything grouped (22 / 6, three dp apart), Material cookie and clover
 * shapes as accents, and an entrance that fades and settles in one at a time, once.
 *
 * Nothing here runs an animation on its own: hover and press move things, the page does not.
 */

internal val HOME_GUTTER = 20.dp
private val CARD = 172.dp
private val OUTER = 22.dp
private val INNER = 6.dp
private val GROUP_GAP = 3.dp

// ── Accent and header ──────────────────────────────────────────────────────────────────────────────────

/** A shelf's accent: which container colours and which shape its badge wears. Picked by place, so it is stable. */
@Immutable
internal data class ShelfAccent(val container: Color, val onContainer: Color, val shape: Shape)

@Composable
internal fun shelfAccent(index: Int): ShelfAccent {
    val scheme = MaterialTheme.colorScheme
    val shape = shelfShape(index)
    return when (index % 3) {
        0 -> ShelfAccent(scheme.primaryContainer, scheme.onPrimaryContainer, shape)
        1 -> ShelfAccent(scheme.secondaryContainer, scheme.onSecondaryContainer, shape)
        else -> ShelfAccent(scheme.tertiaryContainer, scheme.onTertiaryContainer, shape)
    }
}

@Composable
private fun shelfShape(index: Int): Shape = when (index % 8) {
    0 -> MaterialShapes.Cookie9Sided.toShape()
    1 -> MaterialShapes.Clover4Leaf.toShape()
    2 -> MaterialShapes.Sunny.toShape()
    3 -> MaterialShapes.Cookie6Sided.toShape()
    4 -> MaterialShapes.Pentagon.toShape()
    5 -> MaterialShapes.Flower.toShape()
    6 -> MaterialShapes.Gem.toShape()
    else -> MaterialShapes.SoftBurst.toShape()
}

@Composable
private fun bubbleShape(index: Int): Shape = when (index % 6) {
    0 -> MaterialShapes.Cookie12Sided.toShape()
    1 -> MaterialShapes.Clover8Leaf.toShape()
    2 -> MaterialShapes.Sunny.toShape()
    3 -> MaterialShapes.Cookie9Sided.toShape()
    4 -> MaterialShapes.Flower.toShape()
    else -> MaterialShapes.VerySunny.toShape()
}

/**
 * A shelf's title: a shaped badge with the shelf's icon, the title, and what it is under it.
 *
 * When the shelf opens onto more, the whole title is the button, the way "From your artists" does it: the badge,
 * the words and a chevron right after them light up together under the pointer, in a pill of the accent colour.
 * There used to be a separate round arrow beside the title, a small target off to the side.
 */
@Composable
internal fun ShelfHeader(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    accent: ShelfAccent,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showBadge: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val active = hovered && onSeeAll != null
    val titleColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = active,
        selectedColor = MaterialTheme.colorScheme.primary,
        unselectedColor = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(120),
        label = "shelfHeaderTitle",
    )
    val pill = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = active,
        selectedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        unselectedColor = Color.Transparent,
        animationSpec = tween(120),
        label = "shelfHeaderPill",
    )
    val shift by animateDpAsState(if (active) 4.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "shelfHeaderChevron")
    // A header that is not a button may take the whole width, which leaves its actions at the very end.
    val pushes = trailing != null && onSeeAll == null
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = HOME_GUTTER - 8.dp).padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f, fill = pushes)
                .then(if (onSeeAll != null) Modifier.pressScale(interaction, pressedScale = 0.97f) else Modifier)
                .clip(RoundedCornerShape(20.dp))
                .background(pill)
                .then(
                    if (onSeeAll != null) Modifier
                        .hoverable(interaction)
                        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onSeeAll)
                        .pointerHoverIcon(PointerIcon.Hand)
                    else Modifier
                )
                .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBadge) {
                Box(
                    Modifier.size(40.dp).clip(accent.shape).background(accent.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = accent.onContainer, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (onSeeAll != null) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = str("btn_see_all"),
                            tint = titleColor,
                            modifier = Modifier.padding(start = 2.dp).offset(x = shift).size(28.dp),
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (trailing != null) {
            if (!pushes) Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

// ── Entrance ───────────────────────────────────────────────────────────────────────────────────────

/** Shelves that have already made their entrance this session: scrolling back to one does not replay it. */
private val enteredShelves: MutableSet<String> =
    java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())

/**
 * A shelf's arrival: it fades in, rises a little and settles, a beat after the one above it — the "ii" shell's
 * StaggeredEntrance, on an expressive spring. Only the first time the shelf is shown.
 */
@Composable
internal fun Modifier.shelfEntrance(key: String, index: Int): Modifier {
    val firstTime = remember(key) { enteredShelves.add(key) }
    val progress = remember(key) { Animatable(if (firstTime) 0f else 1f) }
    LaunchedEffect(key) {
        if (progress.value < 1f) {
            delay(index.coerceIn(0, 7) * 55L)
            progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        val s = 0.965f + 0.035f * p
        scaleX = s
        scaleY = s
        translationY = (1f - p) * 28.dp.toPx()
    }
}

// ── Actions ────────────────────────────────────────────────────────────────────────────────────────

/** Plays the shelf's songs from [track], so a shelf of songs keeps going instead of stopping after one. */
internal fun playFromShelf(section: HomeSection, track: Track, playerViewModel: PlayerViewModel) {
    val tracks = section.content.filterIsInstance<Track>()
    val index = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
    playerViewModel.playPlaylist(
        tracks = tracks.ifEmpty { listOf(track) },
        startIndex = index,
        context = PlaybackContext(displayText = section.title.ifBlank { str("nav_home") }, navigationId = "home"),
    )
}

internal fun openHomeItem(item: Any, section: HomeSection, playerViewModel: PlayerViewModel) {
    when (item) {
        is Track -> playFromShelf(section, item, playerViewModel)
        is Playlist -> playerViewModel.navigateToPlaylistId = getStationNavId(item)
        is User -> playerViewModel.navigateToPlaylistId = item.profileNavId
    }
}

internal fun showHomeItemOptions(item: Any, playerViewModel: PlayerViewModel) {
    when (item) {
        is Track -> playerViewModel.showTrackOptions(item)
        is Playlist -> playerViewModel.showPlaylistOptions(item)
    }
}

private fun Modifier.secondaryClick(onClick: (() -> Unit)?): Modifier =
    if (onClick == null) this else this.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onClick)

private fun itemTitle(item: Any): String = when (item) {
    is Track -> item.title.orEmpty()
    is Playlist -> item.title.orEmpty()
    is User -> item.username.orEmpty()
    else -> ""
}

private fun itemSubtitle(item: Any): String = when (item) {
    is Track -> item.displayArtist.ifBlank { item.user?.username.orEmpty() }
    is Playlist -> item.user?.username.orEmpty()
    is User -> item.city ?: ""
    else -> ""
}

private fun itemArtwork(item: Any): String? = when (item) {
    is Track -> item.fullResArtwork
    is Playlist -> item.usableArtwork ?: item.artworkUrl?.replace("large", "t500x500")
    is User -> item.avatarUrl.getHighResAvatarUrl()
    else -> null
}

private fun homeCount(count: Long): String = when {
    count >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 1_000 -> String.format(java.util.Locale.ROOT, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> count.toString()
}

private fun formatDuration(ms: Long?): String {
    if (ms == null || ms <= 0) return ""
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "3 h ago" for SoundCloud's "2026/12/11 22:49:40 +0000". */
private fun relativeTime(raw: String?): String? {
    raw ?: return null
    val millis = runCatching {
        java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time
    }.getOrNull() ?: return null
    val minutes = ((System.currentTimeMillis() - millis).coerceAtLeast(0)) / 60_000
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> str("time_now")
        minutes < 60 -> str("time_minutes_ago", minutes.toInt())
        hours < 24 -> str("time_hours_ago", hours.toInt())
        days < 7 -> str("time_days_ago", days.toInt())
        days < 35 -> str("time_weeks_ago", (days / 7).toInt())
        else -> str("time_months_ago", (days / 30).toInt().coerceAtLeast(1))
    }
}

/** The four corners of one member of a vertical group: wide at the group's ends, tight where members meet. */
private fun groupShape(index: Int, count: Int, outer: Dp = OUTER, inner: Dp = INNER): Shape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

// ── Shelf dispatcher ───────────────────────────────────────────────────────────────────────────────

/**
 * One shelf of the page, drawn the way its kind is meant to be.
 *
 * @param variant for this app's own song shelves, which have no kind from SoundCloud: alternating between a row
 *   of covers and a wall of rows, so two such shelves in a row do not look like one.
 */
@Composable
internal fun HomeShelf(
    section: HomeSection,
    index: Int,
    variant: Int,
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    showSubtitles: Boolean = true,
    showSectionBadges: Boolean = true,
) {
    val content = section.content
    if (content.isEmpty()) return
    val accent = shelfAccent(index)
    val title = SoundCloudLocalizationUtils.localizeSectionTitle(section.title)
    val subtitle = if (showSubtitles) SoundCloudLocalizationUtils.localizeSectionSubtitle(section.subtitle) else null
    val urn = section.urn.orEmpty()

    Column {
        when (section.layout) {
            HomeLayout.CONTENT_WALL -> {
                val tracks = content.filterIsInstance<Track>()
                ShelfHeader(title, subtitle, if (urn.contains("crew")) Icons.Rounded.Groups else Icons.Rounded.TrendingUp, accent, showBadge = showSectionBadges)
                ContentWall(
                    section = section,
                    tracks = tracks,
                    rows = section.rows ?: 3,
                    filters = section.filters.orEmpty(),
                    replacing = vm.replacingSectionKey == section.key,
                    onFilter = { vm.applyHomeFilter(section, it) },
                    playerViewModel = playerViewModel,
                )
            }
            HomeLayout.PAIR -> {
                ShelfHeader(title, subtitle, if (urn.contains("favorites")) Icons.Rounded.Favorite else Icons.Rounded.AutoAwesome, accent, showBadge = showSectionBadges)
                PairShelf(section, playerViewModel)
            }
            HomeLayout.SPOTLIGHT -> {
                ShelfHeader(title, null, Icons.Rounded.LocalFireDepartment, accent, showBadge = showSectionBadges)
                SpotlightCard(section, playerViewModel)
            }
            HomeLayout.REPOSTS -> {
                ShelfHeader(title, subtitle, Icons.Rounded.Repeat, accent, showBadge = showSectionBadges)
                ShelfRow(gap = 16.dp) {
                    itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                        RepostCard(item, section.notes?.getOrNull(i), section, playerViewModel)
                    }
                }
            }
            HomeLayout.UPDATES -> {
                ShelfHeader(title, subtitle, Icons.Rounded.NewReleases, accent, showBadge = showSectionBadges)
                ShelfRow(gap = 16.dp) {
                    itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                        UpdateCard(item, section.notes?.getOrNull(i), i, section, playerViewModel)
                    }
                }
            }
            HomeLayout.LIST_PREVIEW -> {
                if (title.isNotBlank()) {
                    ShelfHeader(title, subtitle, Icons.Rounded.LibraryMusic, accent, showBadge = showSectionBadges)
                }
                ListPreviewShelf(section, accent, playerViewModel)
            }
            HomeLayout.PROMO -> PromoBanner(section, playerViewModel)
            HomeLayout.SHORTCUTS -> Unit // drawn in the page's header, beside the greeting
            HomeLayout.CAROUSEL, null -> CarouselShelf(section, title, subtitle, accent, variant, playerViewModel, showSectionBadges)
        }
    }
}

@Composable
private fun ListPreviewShelf(
    section: HomeSection,
    accent: ShelfAccent,
    playerViewModel: PlayerViewModel,
) {
    val main = section.content.firstOrNull { it !is Track }
    val tracks = section.content.filterIsInstance<Track>().take(4)
    if (main == null && tracks.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HOME_GUTTER)
            .clip(RoundedCornerShape(OUTER))
            .background(scheme.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(GROUP_GAP),
    ) {
        if (main != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainerHigh)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { openHomeItem(main, section, playerViewModel) }
                    .secondaryClick { showHomeItemOptions(main, playerViewModel) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = itemArtwork(main),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(if (main is User) CircleShape else RoundedCornerShape(12.dp))
                        .background(accent.container),
                )
                Column(Modifier.weight(1f)) {
                    Text(itemTitle(main), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = itemSubtitle(main)
                    if (sub.isNotBlank()) {
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                FilledTonalIconButton(onClick = { openHomeItem(main, section, playerViewModel) }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
            if (tracks.isNotEmpty()) Spacer(Modifier.height(6.dp))
        }
        tracks.forEachIndexed { idx, track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape(idx, tracks.size, outer = 14.dp, inner = INNER))
                    .background(scheme.surfaceContainerLow)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { playFromShelf(section, track, playerViewModel) }
                    .secondaryClick { playerViewModel.showTrackOptions(track) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncImage(
                    model = itemArtwork(track),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainerHighest),
                )
                Column(Modifier.weight(1f)) {
                    Text(itemTitle(track), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(itemSubtitle(track), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val dur = formatDuration(track.durationMs)
                if (dur.isNotEmpty()) {
                    Text(dur, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A carousel: SoundCloud's classic shelves and this app's own, each picking the tile its content suits. */
@Composable
private fun CarouselShelf(
    section: HomeSection,
    title: String,
    subtitle: String?,
    accent: ShelfAccent,
    variant: Int,
    playerViewModel: PlayerViewModel,
    showSectionBadges: Boolean = true,
) {
    val content = section.content
    val urn = section.urn.orEmpty()
    val notes = section.notes
    val allUsers = content.all { it is User }
    val allTracks = content.all { it is Track }
    val playlists = content.filterIsInstance<Playlist>()
    val isMoods = urn.contains("your-moods") || urn.contains("made-for-you")
    val isStations = urn.contains("artist-stations") ||
        (playlists.isNotEmpty() && playlists.all { it.permalinkUrl == "artist_station_marker" || it.permalinkUrl == "track_station_marker" || it.isArtistStation || it.isTrackStation || it.permalinkUrl?.startsWith("yt_radio:") == true || it.permalinkUrl?.startsWith("spotify_radio:") == true })
    val isLikedBy = playlists.isNotEmpty() && playlists.all { it.permalinkUrl == "liked_by_marker" }
    val isAlbums = playlists.isNotEmpty() && playlists.all { it.isRealAlbum }

    val icon = when {
        allUsers -> Icons.Rounded.Groups
        isMoods -> Icons.Rounded.Waves
        isStations -> Icons.Rounded.Radio
        isLikedBy -> Icons.Rounded.Favorite
        isAlbums -> Icons.Rounded.Album
        section.type == SectionType.DISCOVERY_ROW -> Icons.Rounded.Explore
        section.type == SectionType.HIGHLIGHT_ROW -> Icons.Rounded.NewReleases
        allTracks -> Icons.Rounded.Star
        else -> Icons.Rounded.LibraryMusic
    }
    ShelfHeader(title, subtitle, icon, accent, showBadge = showSectionBadges)

    when {
        section.type == SectionType.DISCOVERY_ROW && allTracks && content.size >= 3 ->
            BentoShelf(section, content.filterIsInstance<Track>(), playerViewModel)
        section.type == SectionType.HIGHLIGHT_ROW && allTracks -> ShelfRow(gap = 12.dp) {
            items(content.filterIsInstance<Track>(), key = { it.id }) { track -> WideTrackCard(track, section, playerViewModel) }
        }
        // This app's own song shelves alternate with walls of rows; SoundCloud's say what they are.
        allTracks && section.layout == null && variant % 2 == 1 ->
            ContentWall(section, content.filterIsInstance<Track>(), rows = 3, filters = emptyList(), replacing = false, onFilter = {}, playerViewModel = playerViewModel)
        allUsers -> ShelfRow(gap = 8.dp) {
            itemsIndexed(content.filterIsInstance<User>(), key = { _, it -> it.id }) { i, user ->
                ArtistBubble(user, i, onClick = { playerViewModel.navigateToPlaylistId = user.profileNavId })
            }
        }
        isMoods -> ShelfRow(gap = 14.dp) {
            itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                MoodCard(item, notes?.getOrNull(i)?.text, i, section, playerViewModel)
            }
        }
        isLikedBy -> ShelfRow(gap = 8.dp) {
            itemsIndexed(playlists, key = { _, it -> it.id }) { i, p ->
                ArtistBubble(
                    user = p.user ?: User(p.id, p.title, p.artworkUrl),
                    index = i,
                    label = p.title,
                    badge = Icons.Rounded.Favorite,
                    onClick = { playerViewModel.navigateToPlaylistId = getStationNavId(p) },
                )
            }
        }
        // Two station shelves of this app's in a row would look like one: every other one is drawn as tall covers.
        isStations && section.layout == null && variant % 2 == 1 -> ShelfRow(gap = 14.dp) {
            itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                MoodCard(item, notes?.getOrNull(i)?.text, i, section, playerViewModel, badge = Icons.Rounded.Radio)
            }
        }
        isStations -> ShelfRow(gap = 14.dp) {
            itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                StationCard(item, notes?.getOrNull(i)?.text, section, playerViewModel)
            }
        }
        else -> ShelfRow(gap = 14.dp) {
            itemsIndexed(content, key = { i, it -> "$i:${itemTitle(it)}" }) { i, item ->
                ShelfCard(item, notes?.getOrNull(i)?.text, section, playerViewModel)
            }
        }
    }
}

@Composable
internal fun ShelfRow(gap: Dp, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    ScrollableLazyRow(
        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(gap),
        fadeColor = MaterialTheme.colorScheme.surfaceContainerLow,
        content = content,
    )
}

// ── Tiles ──────────────────────────────────────────────────────────────────────────────────────────

/** The round play button that grows out of a cover's corner on hover: a cookie, like the rest of the page's accents. */
@Composable
private fun HoverPlay(visible: Boolean, playing: Boolean, modifier: Modifier = Modifier, size: Dp = 46.dp, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible || playing,
        enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), initialScale = 0.4f) + fadeIn(tween(120)),
        exit = scaleOut(tween(140), targetScale = 0.6f) + fadeOut(tween(120)),
        modifier = modifier,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (playing) PlayingBars(true, Modifier.size(size * 0.42f), color = MaterialTheme.colorScheme.onPrimary)
            else Icon(Icons.Rounded.PlayArrow, contentDescription = str("action_play"), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.55f))
        }
    }
}

@Composable
private fun isPlayingTrack(item: Any, playerViewModel: PlayerViewModel): Boolean =
    item is Track && playerViewModel.isPlaying && playerViewModel.uiCurrentTrack?.id == item.id

/** The common tile: a cover whose corners open up on hover, its title and what it is under it. */
@Composable
internal fun ShelfCard(item: Any, note: String?, section: HomeSection, playerViewModel: PlayerViewModel, width: Dp = CARD) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 30.dp else 18.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "cardCorner")
    val playing = isPlayingTrack(item, playerViewModel)
    Column(
        Modifier
            .width(width)
            .pressScale(interaction)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null) { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
    ) {
        Box {
            AsyncImage(
                model = itemArtwork(item),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            if (item is Track) {
                HoverPlay(hovered, playing, Modifier.align(Alignment.BottomEnd).padding(10.dp)) { playFromShelf(section, item, playerViewModel) }
            }
            if (item is Playlist && item.isRealAlbum && !item.releaseDate.isNullOrBlank()) {
                Pill(item.releaseDate!!.take(4), Modifier.align(Alignment.TopStart).padding(10.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(itemTitle(item), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            note ?: itemSubtitle(item),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f), content: Color = MaterialTheme.colorScheme.onSurface, icon: ImageVector? = null) {
    Row(
        modifier.clip(CircleShape).background(container).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = content, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = content, maxLines = 1)
    }
}

/** A mix: tall, the cover filling it, the name over the cover. Their "Mixed for you" and "Made for you" shelves. */
@Composable
private fun MoodCard(item: Any, note: String?, index: Int, section: HomeSection, playerViewModel: PlayerViewModel, badge: ImageVector? = null) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val zoom by animateFloatAsState(if (hovered) 1.06f else 1f, spring(stiffness = Spring.StiffnessLow), label = "moodZoom")
    val shape = RoundedCornerShape(if (index % 2 == 0) 32.dp else 24.dp)
    Box(
        Modifier
            .size(width = 212.dp, height = 268.dp)
            .pressScale(interaction)
            .clip(shape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
    ) {
        AsyncImage(
            model = itemArtwork(item),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
        if (badge != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(badge, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp)) }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(itemTitle(item), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = note ?: itemSubtitle(item)
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A station: the cover with a "station" pill, which is what tells it from a playlist at a glance. */
@Composable
private fun StationCard(item: Any, note: String?, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val rotation by animateFloatAsState(if (hovered) 18f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow), label = "stationRot")
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(CARD)
            .pressScale(interaction)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null) { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(CARD), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = rotation }.clip(MaterialShapes.Cookie12Sided.toShape()).background(scheme.secondaryContainer))
            AsyncImage(
                model = itemArtwork(item),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(CARD - 26.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
            )
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(40.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(scheme.secondary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Radio, contentDescription = str("lib_stations"), tint = scheme.onSecondary, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            (item as? Playlist)?.title?.takeIf { it.isNotBlank() } ?: itemTitle(item),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!note.isNullOrBlank()) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** A person: their picture over a Material shape that turns when the pointer is on it. */
@Composable
internal fun ArtistBubble(user: User, index: Int, label: String? = null, badge: ImageVector? = null, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val rotation by animateFloatAsState(if (hovered) 30f else 0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow), label = "bubbleRot")
    val accent = shelfAccent(index + 1)
    val shape = bubbleShape(index)
    Column(
        Modifier
            .width(150.dp)
            .pressScale(interaction)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(148.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = rotation }.clip(shape).background(accent.container))
            AsyncImage(
                model = if (user.avatarUrl.isDefaultAvatar()) null else user.avatarUrl.getHighResAvatarUrl(),
                contentDescription = null,
                error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(118.dp).clip(CircleShape),
            )
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(accent.onContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(badge, null, tint = accent.container, modifier = Modifier.size(17.dp)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label ?: user.username.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (label == null && user.followersCount > 0) {
            Text(
                pluralFollowers(user.followersCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun pluralFollowers(count: Int): String =
    com.alananasss.kittytune.core.pluralStr("home_followers_count", count, homeCount(count.toLong()))

// ── Content wall ───────────────────────────────────────────────────────────────────────────────────

/**
 * SoundCloud's content wall: songs in columns of three that scroll sideways, each column one group with wide
 * outer corners and tight joins, and the genre chips over it when the shelf has them.
 */
@Composable
private fun ContentWall(
    section: HomeSection,
    tracks: List<Track>,
    rows: Int,
    filters: List<HomeFilter>,
    replacing: Boolean,
    onFilter: (HomeFilter) -> Unit,
    playerViewModel: PlayerViewModel,
) {
    if (filters.isNotEmpty()) {
        ScrollableLazyRow(
            contentPadding = PaddingValues(horizontal = HOME_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            fadeColor = MaterialTheme.colorScheme.surfaceContainerLow,
            showsArrows = false,
        ) {
            items(filters, key = { it.params }) { filter ->
                FilterChip(
                    selected = filter.selected,
                    onClick = { onFilter(filter) },
                    label = { Text(filter.caption, fontWeight = if (filter.selected) FontWeight.Bold else FontWeight.Medium) },
                    leadingIcon = if (filter.selected) {
                        { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else null,
                    shape = if (filter.selected) RoundedCornerShape(12.dp) else CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(10.dp).padding(horizontal = HOME_GUTTER), contentAlignment = Alignment.Center) {
            if (replacing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    val columns = remember(tracks, rows) { tracks.chunked(rows.coerceIn(1, 5)) }
    AnimatedContent(
        targetState = columns,
        contentKey = { cols -> cols.firstOrNull()?.firstOrNull()?.id },
        transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
        label = "wall",
    ) { cols ->
        ScrollableLazyRow(
            contentPadding = PaddingValues(horizontal = HOME_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            fadeColor = MaterialTheme.colorScheme.surfaceContainerLow,
            itemsPerJump = 2,
        ) {
            itemsIndexed(cols, key = { i, col -> "$i:${col.first().id}" }) { colIndex, col ->
                Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                    col.forEachIndexed { i, track ->
                        WallRow(track, colIndex * rows + i + 1, groupShape(i, col.size), section, playerViewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun WallRow(track: Track, position: Int, shape: Shape, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val current = playerViewModel.uiCurrentTrack?.id == track.id
    val scheme = MaterialTheme.colorScheme
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered || current,
        selectedColor = if (current) scheme.secondaryContainer else scheme.surfaceContainerHighest,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "wallRow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playFromShelf(section, track, playerViewModel) }
            .secondaryClick { playerViewModel.showTrackOptions(track) }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = track.fullResArtwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHighest),
            )
            if (hovered || current) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    if (current && playerViewModel.isPlaying) PlayingBars(true, Modifier.size(20.dp))
                    else Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
        Text(
            position.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            color = scheme.primary,
            modifier = Modifier.width(36.dp),
            textAlign = TextAlign.Center,
        )
        Column(Modifier.weight(1f)) {
            Text(track.title.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(formatDuration(track.durationMs), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
    }
}

// ── Pair, spotlight, promo ─────────────────────────────────────────────────────────────────────────

/** Two big tiles side by side: "Your discoveries", "Your favorites", "Made for you". */
@Composable
private fun PairShelf(section: HomeSection, playerViewModel: PlayerViewModel) {
    val items = section.content.take(2)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = HOME_GUTTER)) {
        if (maxWidth >= 760.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { i, item ->
                    PairCard(item, section.notes?.getOrNull(i), i, section, playerViewModel, Modifier.weight(1f))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { i, item ->
                    PairCard(item, section.notes?.getOrNull(i), i, section, playerViewModel, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PairCard(item: Any, note: HomeItemNote?, index: Int, section: HomeSection, playerViewModel: PlayerViewModel, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tilt by animateFloatAsState(if (hovered) 0f else if (index == 0) -5f else 5f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow), label = "pairTilt")
    val scheme = MaterialTheme.colorScheme
    val surface = if (index == 0) scheme.primaryContainer else scheme.tertiaryContainer
    val onSurface = if (index == 0) scheme.onPrimaryContainer else scheme.onTertiaryContainer
    // Outer corners wide, the two inner ones tight: one group, the "ii" way.
    val shape = if (index == 0) RoundedCornerShape(topStart = 36.dp, bottomStart = 36.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    else RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 36.dp, bottomEnd = 36.dp)
    Box(
        modifier
            .height(204.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(shape)
            .background(surface)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
    ) {
        if (note?.image != null) {
            AsyncImage(
                model = note.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.35f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(Modifier.fillMaxSize().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = itemArtwork(item),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(150.dp)
                    .graphicsLayer { rotationZ = tilt }
                    .clip(RoundedCornerShape(26.dp))
                    .background(scheme.surfaceContainerHighest),
            )
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Text(itemTitle(item), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!note?.text.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(note!!.text!!, style = MaterialTheme.typography.bodyMedium, color = onSurface.copy(alpha = 0.82f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(onSurface),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, null, tint = surface, modifier = Modifier.size(24.dp)) }
            }
        }
    }
}

/** "Hot for you": one song, given the whole width — its own cover blurred behind it, and why it was picked. */
@Composable
private fun SpotlightCard(section: HomeSection, playerViewModel: PlayerViewModel) {
    val item = section.content.first()
    val note = section.notes?.firstOrNull()
    val track = item as? Track
    val playing = isPlayingTrack(item, playerViewModel)
    val art = itemArtwork(item)
    Box(
        Modifier
            .padding(horizontal = HOME_GUTTER)
            .fillMaxWidth()
            .height(256.dp)
            .clip(RoundedCornerShape(40.dp))
            .background(Color(0xFF111114))
            .clickable { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
    ) {
        AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }.blur(56.dp),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.25f)))))
        Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(208.dp).clip(RoundedCornerShape(30.dp)),
            )
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                Pill(
                    section.subtitle?.takeIf { it.isNotBlank() } ?: str("sc_selection_todays_pick"),
                    container = MaterialTheme.colorScheme.tertiary,
                    content = MaterialTheme.colorScheme.onTertiary,
                    icon = Icons.Rounded.LocalFireDepartment,
                )
                Spacer(Modifier.height(12.dp))
                Text(itemTitle(item), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(itemSubtitle(item), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!note?.text.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (note?.image != null) {
                            AsyncImage(note.image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(24.dp).clip(CircleShape))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(note!!.text!!, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (playing) playerViewModel.togglePlayPause() else openHomeItem(item, section, playerViewModel)
                        },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    ) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (playing) str("action_pause") else str("action_play"), fontWeight = FontWeight.Bold)
                    }
                    if (track != null) {
                        FilledTonalIconButton(
                            onClick = { playerViewModel.showTrackOptions(track) },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
                        ) { Icon(Icons.Rounded.MoreHoriz, null) }
                    }
                }
            }
        }
    }
}

/**
 * A campaign of theirs ("Your 2026 Playback", an editorial show): its picture to the right, its logo and words to
 * the left, the things it is about as pills under them. Always dark, as their artwork is made for a dark ground.
 */
@Composable
private fun PromoBanner(section: HomeSection, playerViewModel: PlayerViewModel) {
    val promo = section.promo ?: return
    val items = section.content
    val main = if (promo.hasMain) items.firstOrNull() else null
    val rest = if (promo.hasMain) items.drop(1) else items
    val ink = Color(0xFF0F0F12)
    Box(
        Modifier
            .padding(horizontal = HOME_GUTTER)
            .fillMaxWidth()
            .heightIn(min = 216.dp)
            .clip(RoundedCornerShape(40.dp))
            .background(ink)
            .let { m -> if (main != null) m.clickable { openHomeItem(main, section, playerViewModel) } else m },
    ) {
        AsyncImage(
            model = promo.mainImage ?: promo.background,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().padding(start = 180.dp),
        )
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0.3f to ink, 0.75f to ink.copy(alpha = 0.35f), 1f to Color.Transparent)))
        Column(Modifier.fillMaxWidth(0.62f).padding(26.dp)) {
            when {
                promo.headerImage != null -> AsyncImage(
                    promo.headerImage,
                    contentDescription = promo.headerText,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier.height(46.dp).widthIn(max = 300.dp),
                )
                !promo.headerText.isNullOrBlank() -> Text(promo.headerText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
                section.title.isNotBlank() -> Text(section.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            }
            if (!promo.description.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(promo.description, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (rest.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxLines = 2,
                ) {
                    rest.take(6).forEach { item ->
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.13f))
                                .clickable { openHomeItem(item, section, playerViewModel) }
                                .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(itemArtwork(item), null, contentScale = ContentScale.Crop, modifier = Modifier.size(32.dp).clip(CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(itemTitle(item), style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                        }
                    }
                }
            }
        }
    }
}

// ── Reposts and updates ────────────────────────────────────────────────────────────────────────────

/** A repost: who reposted it and when on top, what they said as a speech bubble, then the song. */
@Composable
private fun RepostCard(item: Any, note: HomeItemNote?, section: HomeSection, playerViewModel: PlayerViewModel) {
    val actor = note?.actor
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.width(212.dp)) {
        Row(
            Modifier.clip(CircleShape).clickable(enabled = actor != null) { actor?.let { playerViewModel.navigateToPlaylistId = it.profileNavId } }.padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = actor?.avatarUrl?.takeUnless { it.isDefaultAvatar() },
                contentDescription = null,
                error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(32.dp).clip(MaterialShapes.Cookie9Sided.toShape()),
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(actor?.username.orEmpty(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(str("sc_reposted"), relativeTime(note?.date)).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // The bubble's place is kept when there is nothing to say, so the covers of a row line up.
        Box(Modifier.height(44.dp), contentAlignment = Alignment.CenterStart) {
            if (!note?.text.isNullOrBlank()) Text(
                note!!.text!!,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                    .background(scheme.secondaryContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        ShelfCard(item, null, section, playerViewModel, width = 212.dp)
        if (note?.repostUrn != null && note.repostOf != null) {
            RepostReactionsRow(
                playerViewModel,
                com.alananasss.kittytune.ui.player.Repost(note.repostUrn, note.repostOf),
                com.alananasss.kittytune.ui.player.RepostEmoji(note.reactions.orEmpty(), note.myReactions.orEmpty().toSet()),
                Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** A new upload: the cover, what it is as a pill on it, and the artist's picture overlapping its corner. */
@Composable
private fun UpdateCard(item: Any, note: HomeItemNote?, index: Int, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 30.dp else 20.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "updCorner")
    val scheme = MaterialTheme.colorScheme
    val actor = note?.actor ?: (item as? Track)?.user ?: (item as? Playlist)?.user
    val playing = isPlayingTrack(item, playerViewModel)
    val avatarShape = bubbleShape(index)
    Column(
        Modifier
            .width(CARD)
            .pressScale(interaction)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null) { openHomeItem(item, section, playerViewModel) }
            .secondaryClick { showHomeItemOptions(item, playerViewModel) },
    ) {
        Box(Modifier.size(width = CARD, height = CARD + 14.dp)) {
            AsyncImage(
                model = itemArtwork(item),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(CARD).clip(RoundedCornerShape(corner)).background(scheme.surfaceContainerHighest),
            )
            if (!note?.text.isNullOrBlank()) {
                Pill(note!!.text!!.uppercase(), Modifier.align(Alignment.TopStart).padding(10.dp), container = scheme.tertiaryContainer, content = scheme.onTertiaryContainer)
            }
            AsyncImage(
                model = actor?.avatarUrl?.takeUnless { it.isDefaultAvatar() },
                contentDescription = null,
                error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp)
                    .size(44.dp)
                    .clip(avatarShape)
                    .background(scheme.surfaceContainerLow)
                    .border(BorderStroke(3.dp, scheme.surfaceContainerLow), avatarShape),
            )
            if (item is Track) {
                HoverPlay(hovered, playing, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 24.dp), size = 42.dp) {
                    playFromShelf(section, item, playerViewModel)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(itemTitle(item), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(actor?.username.orEmpty(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── This app's own shelves ─────────────────────────────────────────────────────────────────────────

/** Discovery: one big cover and the rest two to a column beside it, a bento box instead of another row. */
@Composable
private fun BentoShelf(section: HomeSection, tracks: List<Track>, playerViewModel: PlayerViewModel) {
    val lead = tracks.first()
    val pairs = remember(tracks) { tracks.drop(1).chunked(2) }
    ScrollableLazyRow(
        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        fadeColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        item(key = "lead") { BentoLead(lead, section, playerViewModel) }
        items(pairs, key = { it.first().id }) { pair ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { i, t -> BentoSmall(t, i, section, playerViewModel) }
            }
        }
    }
}

@Composable
private fun BentoLead(track: Track, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val zoom by animateFloatAsState(if (hovered) 1.05f else 1f, spring(stiffness = Spring.StiffnessLow), label = "bentoZoom")
    val playing = isPlayingTrack(track, playerViewModel)
    Box(
        Modifier
            .size(344.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(40.dp))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playFromShelf(section, track, playerViewModel) }
            .secondaryClick { playerViewModel.showTrackOptions(track) },
    ) {
        AsyncImage(track.fullResArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(track.title.orEmpty(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.displayArtist.ifBlank { track.user?.username.orEmpty() }, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            HoverPlay(true, playing, size = 56.dp) { playFromShelf(section, track, playerViewModel) }
        }
    }
}

@Composable
private fun BentoSmall(track: Track, index: Int, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val playing = isPlayingTrack(track, playerViewModel)
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .size(width = 300.dp, height = 166.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(groupShape(index, 2, outer = 32.dp, inner = 10.dp))
            .background(if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainer)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playFromShelf(section, track, playerViewModel) }
            .secondaryClick { playerViewModel.showTrackOptions(track) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AsyncImage(track.fullResArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.size(142.dp).clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHighest))
            HoverPlay(hovered, playing, Modifier.align(Alignment.Center), size = 48.dp) { playFromShelf(section, track, playerViewModel) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(track.displayArtist.ifBlank { track.user?.username.orEmpty() }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A song from the stream: wide, cover to the left, its numbers under the title. */
@Composable
private fun WideTrackCard(track: Track, section: HomeSection, playerViewModel: PlayerViewModel) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val playing = isPlayingTrack(track, playerViewModel)
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .size(width = 330.dp, height = 112.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(28.dp))
            .background(if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainer)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { playFromShelf(section, track, playerViewModel) }
            .secondaryClick { playerViewModel.showTrackOptions(track) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AsyncImage(track.fullResArtwork, null, contentScale = ContentScale.Crop, modifier = Modifier.size(92.dp).clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHighest))
            HoverPlay(hovered, playing, Modifier.align(Alignment.Center), size = 40.dp) { playFromShelf(section, track, playerViewModel) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.displayArtist.ifBlank { track.user?.username.orEmpty() }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (track.playbackCount > 0) Pill("▶ ${homeCount(track.playbackCount.toLong())}", container = scheme.secondaryContainer, content = scheme.onSecondaryContainer)
                if (track.likesCount > 0) Pill("♥ ${homeCount(track.likesCount.toLong())}", container = scheme.tertiaryContainer, content = scheme.onTertiaryContainer)
            }
        }
    }
}

// ── Header shortcuts ───────────────────────────────────────────────────────────────────────────────

/**
 * SoundCloud's "get back in" grid — the four things last played and the liked songs — as one group of tiles with
 * the group's corners wide and the joins tight.
 */
@Composable
internal fun ShortcutsGrid(section: HomeSection, playerViewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val columns = (section.columns ?: 2).coerceIn(1, 4)
    val action = section.action
    val tiles: List<Any?> = section.content.take(columns * (section.rows ?: 2)) + listOfNotNull(action)
    val rows = tiles.chunked(columns)
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(GROUP_GAP + 1.dp)) {
        rows.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(GROUP_GAP + 1.dp)) {
                row.forEachIndexed { c, tile ->
                    val top = if (r == 0) OUTER else INNER
                    val bottom = if (r == rows.lastIndex) OUTER else INNER
                    val start = if (c == 0) 1f else 0f
                    val end = if (c == row.lastIndex) 1f else 0f
                    val shape = RoundedCornerShape(
                        topStart = if (start > 0) top else INNER,
                        topEnd = if (end > 0) top else INNER,
                        bottomStart = if (start > 0) bottom else INNER,
                        bottomEnd = if (end > 0) bottom else INNER,
                    )
                    val interaction = remember { MutableInteractionSource() }
                    val hovered by interaction.collectIsHoveredAsState()
                    val isAction = tile is com.alananasss.kittytune.ui.home.HomeLink
                    Row(
                        Modifier
                            .weight(1f)
                            .height(64.dp)
                            .pressScale(interaction, pressedScale = 0.98f)
                            .clip(shape)
                            .background(
                                when {
                                    isAction -> scheme.primaryContainer
                                    hovered -> scheme.surfaceContainerHighest
                                    else -> scheme.surfaceContainerHigh
                                }
                            )
                            .hoverable(interaction)
                            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                                when (tile) {
                                    is com.alananasss.kittytune.ui.home.HomeLink -> {
                                        if (tile.url?.contains("likes") == true) playerViewModel.navigateToPlaylistId = "likes"
                                    }
                                    null -> Unit
                                    else -> openHomeItem(tile, section, playerViewModel)
                                }
                            }
                            .let { m -> if (tile != null && !isAction) m.secondaryClick { showHomeItemOptions(tile, playerViewModel) } else m },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (tile is com.alananasss.kittytune.ui.home.HomeLink) {
                            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(40.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.onPrimaryContainer), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Favorite, null, tint = scheme.primaryContainer, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                tile.caption?.takeIf { it.isNotBlank() }?.let { if (it.equals("Your likes", true)) str("lib_liked_tracks") else it } ?: str("lib_liked_tracks"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        } else if (tile != null) {
                            AsyncImage(
                                model = itemArtwork(tile),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp).background(scheme.surfaceContainerHighest),
                            )
                            Text(
                                itemTitle(tile),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
