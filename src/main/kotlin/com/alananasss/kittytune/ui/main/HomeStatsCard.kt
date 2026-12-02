@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.ListeningStatsRepository
import com.alananasss.kittytune.data.local.DownloadDao
import com.alananasss.kittytune.data.local.ListeningStatsEvent
import com.alananasss.kittytune.data.local.TopArtistResult
import com.alananasss.kittytune.data.stats.ListeningReports
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

/**
 * The week's listening, on the home page (issue #33; redesigned in round 2 of the tester's list, item 10.1).
 *
 * Statistics were recorded and had a screen, but nothing led to it. The card is what listening this week adds up
 * to at a glance: the time as the big figure, a bar for each of the last seven days, how many songs and artists
 * it was, and the top artists (1st–3rd on wide layouts, 1st on compact layouts), on a tonal surface from the theme.
 * Absent until there is something to show: a card reading zero minutes on a fresh install is noise.
 */
private val STATS_CARD_PLACEHOLDER_HEIGHT = 170.dp
private val WIDE_CARD_MIN_WIDTH = 640.dp
private val EXTRA_WIDE_CARD_MIN_WIDTH = 960.dp
private const val HOME_TOP_ARTISTS_LIMIT = 3

@Composable
internal fun ListeningStatsCard(
    navController: NavController,
    playerViewModel: PlayerViewModel? = null,
) {
    val repo = ListeningStatsRepository
    val revision by repo.revision.collectAsState()
    val summary by produceState<HomeStatsSummary?>(initialValue = null, key1 = revision) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val zone = ZoneId.systemDefault()
                val now = System.currentTimeMillis()
                val window = ListeningReports.recentWeek(now, zone)
                val snapshot = repo.getSnapshot(window.startMs, window.endMs)
                val events = repo.getRecentEventsBetween(window.startMs, window.endMs, Int.MAX_VALUE)
                val topArtists = resolveTopArtistCovers(
                    artists = repo.getTopArtistsBetween(window.startMs, window.endMs, limit = HOME_TOP_ARTISTS_LIMIT),
                    events = events,
                )
                HomeStatsSummary(
                    listenedMs = snapshot.totalListenMs,
                    uniqueTracks = snapshot.uniqueTracks,
                    uniqueArtists = snapshot.uniqueArtists,
                    topArtists = topArtists,
                    days = HomeStatsDays.lastSeven(
                        events.map { it.timestamp to it.listenDurationMs },
                        today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate(),
                        zone = zone,
                    ),
                )
            }.getOrNull()
        }
    }

    // While the numbers are read, a card-sized blank holds the place: the card used to arrive late and push everything under
    // it down, which showed as the page jumping while it was being scrolled.
    val stats = summary ?: run {
        Box(
            Modifier
                .fillMaxWidth()
                .height(STATS_CARD_PLACEHOLDER_HEIGHT)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)),
        )
        return
    }
    if (stats.listenedMs <= 0L) return
    StatsCardContent(
        stats = stats,
        onClick = { navController.navigate("listening_stats") },
        onArtistClick = playerViewModel?.let { vm ->
            { artist -> navigateToStatsArtist(vm, artist) }
        },
    )
}

private fun navigateToStatsArtist(playerViewModel: PlayerViewModel, artist: TopArtistResult) {
    val permalink = artist.artistPermalink
    if (artist.source == "spotify" && !permalink.isNullOrBlank()) {
        playerViewModel.navigateToSpotifyArtist(permalink.removePrefix("spotify:artist:"))
    } else {
        playerViewModel.resolveAndNavigateToArtist(artist.artistName, artist.artistId)
    }
}

@Composable
internal fun StatsCardContent(
    stats: HomeStatsSummary,
    onClick: () -> Unit,
    onArtistClick: ((TopArtistResult) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val topArtists = stats.topArtists.take(HOME_TOP_ARTISTS_LIMIT)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            when {
                maxWidth >= EXTRA_WIDE_CARD_MIN_WIDTH && topArtists.isNotEmpty() ->
                    WideThreeZoneStatsCard(stats, topArtists, onArtistClick)
                maxWidth >= WIDE_CARD_MIN_WIDTH && topArtists.isNotEmpty() ->
                    WideTwoColumnStatsCard(stats, topArtists, onArtistClick)
                else ->
                    CompactStatsCard(stats, topArtists.firstOrNull(), onArtistClick, wideBars = maxWidth >= WIDE_CARD_MIN_WIDTH)
            }
        }
    }
}

@Composable
private fun CompactStatsCard(
    stats: HomeStatsSummary,
    topArtist: TopArtistResult?,
    onArtistClick: ((TopArtistResult) -> Unit)?,
    wideBars: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
        StatsCardTitleRow()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            StatsDurationBlock(stats.listenedMs, modifier = Modifier.weight(1f))
            DayBars(
                days = stats.days,
                color = scheme.primary,
                modifier = Modifier
                    .width(if (wideBars) 172.dp else DAY_BARS_WIDTH)
                    .height(DAY_BARS_HEIGHT),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FigurePill(stats.uniqueTracks.toString(), str("listening_stats_unique_tracks"))
            FigurePill(stats.uniqueArtists.toString(), str("listening_stats_unique_artists"))
            topArtist?.let { artist ->
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = if (onArtistClick != null) {
                        Modifier
                            .clip(CircleShape)
                            .clickable { onArtistClick(artist) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    },
                ) {
                    ArtistAvatar(artist.artworkUrl, size = 26.dp, containerColor = scheme.surfaceVariant)
                    Text(
                        artist.artistName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WideTwoColumnStatsCard(
    stats: HomeStatsSummary,
    topArtists: List<TopArtistResult>,
    onArtistClick: ((TopArtistResult) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            StatsCardTitleRow()
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatsDurationBlock(
                    listenedMs = stats.listenedMs,
                    style = MaterialTheme.typography.headlineLarge,
                    maxFontSize = 32.sp,
                    modifier = Modifier.weight(1f),
                )
                DayBars(stats.days, scheme.primary, Modifier.width(108.dp).height(54.dp))
            }
            Spacer(Modifier.height(14.dp))
            StatsPillsRow(stats.uniqueTracks, stats.uniqueArtists)
        }
        VerticalDivider(
            modifier = Modifier.fillMaxHeight().padding(horizontal = 18.dp, vertical = 4.dp),
            color = scheme.outlineVariant.copy(alpha = 0.45f),
        )
        TopArtistsPanel(
            artists = topArtists,
            onArtistClick = onArtistClick,
            showPeriodHint = false,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun WideThreeZoneStatsCard(
    stats: HomeStatsSummary,
    topArtists: List<TopArtistResult>,
    onArtistClick: ((TopArtistResult) -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(0.88f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            StatsCardTitleRow()
            Spacer(Modifier.height(10.dp))
            StatsDurationBlock(stats.listenedMs)
            Spacer(Modifier.height(14.dp))
            StatsPillsRow(stats.uniqueTracks, stats.uniqueArtists)
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainer,
            modifier = Modifier.weight(0.88f).fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                DayBars(
                    days = stats.days,
                    color = scheme.primary,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    maxBarWidth = 22.dp,
                )
                Spacer(Modifier.height(8.dp))
                DayBarLabels(stats.days)
            }
        }

        TopArtistsPanel(
            artists = topArtists,
            onArtistClick = onArtistClick,
            showPeriodHint = true,
            modifier = Modifier.weight(1.24f).fillMaxHeight(),
        )
    }
}

@Composable
private fun StatsDurationBlock(
    listenedMs: Long,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displaySmall,
    maxFontSize: androidx.compose.ui.unit.TextUnit = 36.sp,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            listenedLabel(listenedMs),
            style = style,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = maxFontSize),
        )
        Text(
            str("listening_stats_period_week_current"),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatsPillsRow(uniqueTracks: Int, uniqueArtists: Int) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FigurePill(uniqueTracks.toString(), str("listening_stats_unique_tracks"))
        FigurePill(uniqueArtists.toString(), str("listening_stats_unique_artists"))
    }
}

@Composable
private fun StatsCardTitleRow() {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            str("listening_stats_title"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TopArtistsPanel(
    artists: List<TopArtistResult>,
    onArtistClick: ((TopArtistResult) -> Unit)?,
    showPeriodHint: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = str("listening_stats_top_artists"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (showPeriodHint) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = str("listening_stats_period_week_current"),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            artists.forEachIndexed { index, artist ->
                TopArtistRankRow(
                    rank = index + 1,
                    artist = artist,
                    onClick = onArtistClick?.let { callback -> { callback(artist) } },
                )
            }
        }
    }
}

@Composable
private fun TopArtistRankRow(
    rank: Int,
    artist: TopArtistResult,
    onClick: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val featured = rank == 1
    val containerColor = if (featured) scheme.primaryContainer else scheme.surfaceContainerHighest
    val contentColor = if (featured) scheme.onPrimaryContainer else scheme.onSurface
    val secondaryColor = if (featured) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant
    val shape = RoundedCornerShape(if (featured) 16.dp else 14.dp)
    val badgeSize = if (featured) 26.dp else 22.dp

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (featured) 7.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = badgeSize, minHeight = badgeSize)
                    .background(
                        color = if (featured) scheme.onPrimaryContainer else scheme.surfaceContainer,
                        shape = if (featured) MaterialShapes.Cookie7Sided.toShape() else CircleShape,
                    )
                    .padding(2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (featured) scheme.primaryContainer else scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            ArtistAvatar(
                url = artist.artworkUrl,
                size = if (featured) 28.dp else 24.dp,
                containerColor = if (featured) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceContainer,
                placeholderTint = if (featured) scheme.onPrimaryContainer.copy(alpha = 0.7f) else scheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = artist.artistName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (featured) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val durationText = artistDurationLabel(artist.totalListenMs)
            if (durationText.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (featured) FontWeight.Bold else FontWeight.Medium,
                    color = secondaryColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand),
            content = rowContent,
        )
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.fillMaxWidth(),
            content = rowContent,
        )
    }
}

@Composable
private fun ArtistAvatar(
    url: String?,
    size: Dp,
    containerColor: Color,
    placeholderTint: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
) {
    val usableUrl = url?.takeUnless { it.isDefaultAvatar() }?.let {
        if (it.contains("sndcdn.com")) it.getHighResAvatarUrl() else it
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = null,
            tint = placeholderTint,
            modifier = Modifier.size(size * 0.6f),
        )
        if (!usableUrl.isNullOrBlank()) {
            AsyncImage(
                model = usableUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A number and what it counts, in one small pill. */
@Composable
private fun FigurePill(value: String, label: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = scheme.surfaceContainerHighest, contentColor = scheme.onSurface) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** A bar for each of the last seven days, today's last and brightest, the others a step below it. */
@Composable
private fun DayBars(
    days: List<HomeStatsDays.Day>,
    color: Color,
    modifier: Modifier = Modifier,
    maxBarWidth: Dp? = null,
) {
    val longest = (days.maxOfOrNull { it.listenedMs } ?: 0L).coerceAtLeast(1L)
    Canvas(modifier) {
        if (days.isEmpty()) return@Canvas
        if (maxBarWidth != null) {
            val slot = size.width / days.size
            val barWidth = (slot * 0.62f).coerceAtMost(maxBarWidth.toPx())
            val radius = CornerRadius(barWidth / 2f)
            days.forEachIndexed { i, day ->
                val share = day.listenedMs.toFloat() / longest
                val height = (size.height * share).coerceAtLeast(barWidth.coerceAtMost(8.dp.toPx()))
                val left = slot * i + (slot - barWidth) / 2f
                val alpha = if (i == days.lastIndex) 0.95f else 0.38f
                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(left, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = radius,
                )
            }
        } else {
            val gap = 6.dp.toPx()
            val barWidth = (size.width - gap * (days.size - 1)) / days.size
            val radius = CornerRadius(barWidth / 2f)
            days.forEachIndexed { i, day ->
                val share = day.listenedMs.toFloat() / longest
                // A day without listening is a stub, so the row still reads as seven days.
                val height = (size.height * share).coerceAtLeast(barWidth)
                val alpha = if (i == days.lastIndex) 0.95f else 0.38f
                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(i * (barWidth + gap), size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = radius,
                )
            }
        }
    }
}

@Composable
private fun DayBarLabels(days: List<HomeStatsDays.Day>) {
    val scheme = MaterialTheme.colorScheme
    val locale = Strings.locale()
    Row(Modifier.fillMaxWidth()) {
        days.forEachIndexed { i, day ->
            val isToday = i == days.lastIndex
            val label = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isToday) scheme.primary else scheme.onSurfaceVariant,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun artistDurationLabel(ms: Long): String {
    if (ms <= 0L) return ""
    return if (ms < 60_000L) {
        str("listening_stats_duration_sec", (ms / 1000L).coerceAtLeast(1L))
    } else {
        listenedLabel(ms)
    }
}

/**
 * Fills in missing or SoundCloud-default artist avatars with their top track artwork from the same window.
 */
internal fun resolveTopArtistCovers(
    artists: List<TopArtistResult>,
    events: List<ListeningStatsEvent>,
): List<TopArtistResult> {
    if (artists.isEmpty() || events.isEmpty()) return artists
    val realAvatarByArtist = HashMap<String, String>()
    val trackMsByArtist = HashMap<String, MutableMap<Long, Pair<Long, String>>>()

    for (event in events) {
        val names = DownloadDao.splitArtistNames(event.artistName).ifEmpty { listOf(event.artistName) }
        val primary = names.firstOrNull()?.lowercase()
        val avatar = event.artistAvatarUrl?.takeUnless { it.isDefaultAvatar() }
        if (primary != null && avatar != null) {
            realAvatarByArtist.putIfAbsent(primary, avatar)
        }
        val cover = event.artworkUrl.takeIf { it.isNotBlank() } ?: continue
        for (name in names) {
            val map = trackMsByArtist.getOrPut(name.lowercase()) { HashMap() }
            val existing = map[event.trackId]
            map[event.trackId] = ((existing?.first ?: 0L) + event.listenDurationMs) to (existing?.second ?: cover)
        }
    }

    return artists.map { artist ->
        if (!artist.artworkUrl.isDefaultAvatar()) return@map artist
        val key = artist.artistName.lowercase()
        val fallback = realAvatarByArtist[key]
            ?: trackMsByArtist[key]?.values?.maxByOrNull { it.first }?.second
        if (fallback != null) artist.copy(artworkUrl = fallback) else artist
    }
}

/** What the card needs, fetched in one pass so the card appears whole rather than in pieces. */
internal data class HomeStatsSummary(
    val listenedMs: Long,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val topArtists: List<TopArtistResult>,
    val days: List<HomeStatsDays.Day>,
) {
    constructor(
        listenedMs: Long,
        uniqueTracks: Int,
        uniqueArtists: Int,
        topArtist: TopArtistResult?,
        days: List<HomeStatsDays.Day>,
    ) : this(listenedMs, uniqueTracks, uniqueArtists, listOfNotNull(topArtist), days)

    val topArtist: TopArtistResult? get() = topArtists.firstOrNull()
}

/** The listening of the last seven days, one entry per day, oldest first, today last. */
internal object HomeStatsDays {

    data class Day(val date: LocalDate, val listenedMs: Long)

    /**
     * @param events (when it happened in epoch millis, how long was listened) of the week's plays.
     */
    fun lastSeven(
        events: List<Pair<Long, Long>>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Day> {
        val byDay = events.groupBy { (at, _) -> Instant.ofEpochMilli(at).atZone(zone).toLocalDate() }
            .mapValues { (_, plays) -> plays.sumOf { it.second } }
        return (6 downTo 0L).map { back ->
            val date = today.minusDays(back)
            Day(date, byDay[date] ?: 0L)
        }
    }
}

private val DAY_BARS_WIDTH = 124.dp
private val DAY_BARS_HEIGHT = 56.dp
