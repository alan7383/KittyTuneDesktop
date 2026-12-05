package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.stats.ListeningReport
import com.alananasss.kittytune.data.stats.ReportArtist
import com.alananasss.kittytune.data.stats.ReportPeriod
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn

/**
 * The span as a recap: big cards on the palette's colours — the time, the artists, the tracks, when, and
 * the habits — each with its top five or its breakdown. The recaps carousel is not shown here: this tab
 * is already the recap of the period, and the past recaps have their own page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StoryStats(
    report: ListeningReport,
    period: ReportPeriod,
    onOpen: (StatsList) -> Unit,
    onTrackClick: (Long) -> Unit,
    onArtistClick: (ReportArtist) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val storyCards = buildList<@Composable (Modifier) -> Unit> {
        add { cardModifier ->
            StoryCard(
                background = Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer)),
                contentColor = scheme.onPrimaryContainer,
                index = 0,
                modifier = cardModifier,
            ) {
                Text(str("stats_story_you_listened"), style = MaterialTheme.typography.titleMedium)
                Text(
                    formatDurationShort(report.totalListenMs),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 70.sp),
                    fontWeight = FontWeight.Black,
                )
                Text(
                    str("listening_stats_activity_avg_day", formatDurationShort(report.averagePerDayMs)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.clickable { onOpen(StatsList.PLAYS) },
                ) {
                    BigFigure(report.plays.toString(), str("listening_stats_plays"), small = true)
                    BigFigure(report.uniqueTracks.toString(), str("listening_stats_unique_tracks"), small = true)
                    BigFigure(report.uniqueArtists.toString(), str("listening_stats_unique_artists"), small = true)
                }
                report.change?.let {
                    Spacer(Modifier.height(16.dp))
                    ChangeChip(it, period)
                }
            }
        }
        report.topArtists.firstOrNull()?.let { artist ->
            add { cardModifier ->
                StoryCard(
                    background = Brush.linearGradient(listOf(scheme.secondaryContainer, scheme.primaryContainer)),
                    contentColor = scheme.onSecondaryContainer,
                    index = 1,
                    modifier = cardModifier,
                ) {
                    Text(str("stats_story_top_artist"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatsCover(
                            artist.imageUrl,
                            Modifier.size(128.dp).clip(CircleShape).clickable { onArtistClick(artist) },
                            placeholder = Icons.Rounded.Person,
                        )
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text(artist.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(str("stats_story_track_times", artist.plays, formatDuration(artist.listenMs)), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    RankedRows(
                        rows = report.topArtists.drop(1).take(4),
                        cover = { it.imageUrl },
                        coverShape = CircleShape,
                        title = { it.name },
                        subtitle = { formatDuration(it.listenMs) },
                        onClick = onArtistClick,
                        onSeeAll = if (report.topArtists.size > 5) ({ onOpen(StatsList.ARTISTS) }) else null,
                    )
                }
            }
        }
        report.topTracks.firstOrNull()?.let { track ->
            add { cardModifier ->
                StoryCard(
                    background = Brush.linearGradient(listOf(scheme.tertiaryContainer, scheme.secondaryContainer)),
                    contentColor = scheme.onTertiaryContainer,
                    index = 2,
                    modifier = cardModifier,
                ) {
                    Text(str("stats_story_top_track"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatsCover(
                            track.artworkUrl,
                            Modifier.size(128.dp).clip(RoundedCornerShape(20.dp)).clickable(enabled = track.source == "soundcloud") { onTrackClick(track.trackId) },
                        )
                        Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(track.artistName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(8.dp))
                            Text(str("stats_story_track_times", track.plays, formatDuration(track.listenMs)), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    RankedRows(
                        rows = report.topTracks.drop(1).take(4),
                        cover = { it.artworkUrl },
                        coverShape = RoundedCornerShape(10.dp),
                        title = { it.title },
                        subtitle = { "${it.artistName} · ${formatDuration(it.listenMs)}" },
                        onClick = { if (it.source == "soundcloud") onTrackClick(it.trackId) },
                        onSeeAll = if (report.topTracks.size > 5) ({ onOpen(StatsList.TRACKS) }) else null,
                    )
                }
            }
        }
        report.peakHour?.let { hour ->
            add { cardModifier ->
                StoryCard(
                    background = Brush.linearGradient(listOf(scheme.surfaceContainerHighest, scheme.primaryContainer)),
                    contentColor = scheme.onSurface,
                    index = 3,
                    modifier = cardModifier,
                ) {
                    Text(str("stats_story_when"), style = MaterialTheme.typography.titleMedium)
                    Text(hourLabel(hour), style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 70.sp), fontWeight = FontWeight.Black)
                    report.busiestWeekday?.let {
                        Text(str("listening_stats_busiest_day", weekdayName(it)), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(20.dp))
                    HourBars(report.hours, hour, scheme.primary)
                    Spacer(Modifier.height(16.dp))
                    PartsOfDay(
                        report.partsOfDay,
                        listOf(
                            str("listening_stats_night"),
                            str("listening_stats_morning"),
                            str("listening_stats_afternoon"),
                            str("listening_stats_evening"),
                        ),
                    )
                }
            }
        }
        add { cardModifier ->
            StoryCard(
                background = Brush.linearGradient(listOf(scheme.primary, scheme.tertiary)),
                contentColor = scheme.onPrimary,
                index = 4,
                modifier = cardModifier,
            ) {
                Text(str("stats_story_habits"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    BigFigure(report.longestStreakDays.toString(), str("listening_stats_streak"))
                    BigFigure(report.activeDays.toString(), str("stats_story_active_days"))
                    BigFigure("${(report.completionRate * 100).toInt()} %", str("listening_stats_completion_rate"))
                    BigFigure("${(report.skipRate * 100).toInt()} %", str("listening_stats_skip_rate"))
                    BigFigure(formatDurationShort(report.averageListenMs), str("listening_stats_avg_play"))
                }
            }
        }
        add { cardModifier -> GamesPlaytimeCard(report.window, cardModifier) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 960.dp) 2 else 1
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (columns == 2 && storyCards.size % 2 == 1) {
                item(key = "story-hero") { storyCards.first()(Modifier) }
                item(key = "story-grid") {
                    com.alananasss.kittytune.ui.common.MorphingGrid(columns = 2, spacing = 16.dp) {
                        storyCards.drop(1).forEach { it(Modifier) }
                    }
                }
            } else {
                item(key = "story-grid") {
                    com.alananasss.kittytune.ui.common.MorphingGrid(columns = columns, spacing = 16.dp) {
                        storyCards.forEach { it(Modifier) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigFigure(value: String, label: String, small: Boolean = false) {
    Column {
        Text(
            value,
            style = if (small) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Black,
        )
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/** Ranks 2 to 5 under a card's headline entry, each with its cover and time. */
@Composable
private fun <T> RankedRows(
    rows: List<T>,
    cover: (T) -> String?,
    coverShape: androidx.compose.ui.graphics.Shape,
    title: (T) -> String,
    subtitle: @Composable (T) -> String,
    onClick: (T) -> Unit,
    onSeeAll: (() -> Unit)?,
) {
    if (rows.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalContentColor.current.copy(alpha = 0.08f))
            .padding(vertical = 6.dp)
    ) {
        rows.forEachIndexed { index, row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onClick(row) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${index + 2}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.width(26.dp))
                StatsCover(cover(row), Modifier.size(42.dp).clip(coverShape), placeholder = Icons.Rounded.Person)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title(row), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        subtitle(row),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onSeeAll != null) {
            Text(
                str("listening_stats_show_all"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onSeeAll() }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** The day hour by hour as 24 bars, the peak hour in the accent colour. */
@Composable
private fun HourBars(hours: List<Long>, peak: Int, accent: Color) {
    val max = (hours.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val muted = LocalContentColor.current.copy(alpha = 0.22f)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(80.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            hours.forEachIndexed { index, value ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((value.toFloat() / max).coerceAtLeast(0.04f))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                        .background(if (index == peak) accent else muted)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf(0, 6, 12, 18).forEach { h ->
                Text(
                    hourLabel(h),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalContentColor.current.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Night, morning, afternoon and evening as shares of the time listened. */
@Composable
private fun PartsOfDay(parts: List<Long>, labels: List<String>) {
    val total = parts.sum().coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEachIndexed { index, value ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalContentColor.current.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("${(value * 100 / total).toInt()} %", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                Text(labels[index], style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One recap card: a gradient, big type, and a short rise-in as it first appears. */
@Composable
private fun StoryCard(
    background: Brush,
    contentColor: Color,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(420, delayMillis = 70 * index)) }
    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 24.dp.toPx()
            }
            .clip(RoundedCornerShape(32.dp))
            .background(background)
            .padding(28.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(content = content)
        }
    }
}
