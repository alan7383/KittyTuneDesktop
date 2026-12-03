@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.yearlyplayback.ApiYearlyTrackStub
import com.alananasss.kittytune.data.yearlyplayback.ArtboardAction
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.ui.common.pressScale

internal data class WrappedSlideCallbacks(
    val onPlayTrack: (title: String, artist: String, stub: ApiYearlyTrackStub?) -> Unit = { _, _, _ -> },
    val onOpenArtist: (artistName: String, stub: ApiYearlyTrackStub?) -> Unit = { _, _ -> },
    val onSavePlaylistToggle: (Block.SavePlaylist) -> Unit = {},
    val onArtboardAction: (ArtboardAction) -> Unit = {},
    val onOpenPlaylistUrn: (String) -> Unit = {},
    val onOpenStats: () -> Unit = {},
    val onOpenPassport: () -> Unit = {},
    val onShare: () -> Unit = {},
)

internal fun formatMinutesLabel(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return trimmed
    return if (trimmed.contains("min", ignoreCase = true)) trimmed else str("recap_minutes_short", trimmed)
}

internal fun slideTitleForBlock(block: Block, year: Int): String {
    if (block is Block.SavePlaylist) return str("yearly_playback_personal_playlist_title", year)
    if (block is Block.OpenInsights) return str("yearly_playback_explore_detailed_stats")
    val id = block.artboardId.lowercase()
    return when {
        id.contains("intro") || id.contains("cover") -> str("yearly_playback_year_title", year)
        id.contains("track") || id.contains("song") -> str("yearly_playback_top_tracks_label")
        id.contains("artist") -> str("yearly_playback_top_artists_label")
        id.contains("genre") -> str("yearly_playback_top_genres_label")
        id == "topscenes" -> str("yearly_playback_top_scenes_label")
        id.contains("scene") -> str("yearly_playback_scene_spotlight_label")
        id.contains("totalplay") || id.contains("listenedtime") -> str("yearly_playback_total_plays_label")
        id.contains("dopp") -> str("yearly_playback_doppelganger_label")
        id.contains("summary") -> str("yearly_playback_summary_label")
        id.contains("personalplaylist") -> str("yearly_playback_personal_playlist_title", year)
        else -> str("yearly_playback_year_title", year)
    }
}

@Composable
internal fun WrappedDesktopSlideStage(
    block: Block,
    year: Int,
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val isWide = maxWidth >= 820.dp
        val contentModifier = Modifier.widthIn(max = 1040.dp).fillMaxWidth()

        when (block) {
            is Block.SavePlaylist -> {
                SavePlaylistDesktopSlide(
                    block = block,
                    year = year,
                    isWide = isWide,
                    callbacks = callbacks,
                    modifier = contentModifier,
                )
            }
            is Block.OpenInsights -> {
                OpenInsightsDesktopSlide(
                    block = block,
                    callbacks = callbacks,
                    modifier = contentModifier,
                )
            }
            is Block.ArtBoard -> {
                val id = block.artboardId.lowercase()
                when {
                    id == "intro" || id == "fansintro" || id.contains("cover") -> {
                        IntroDesktopSlide(block, year, imageAssets, callbacks, contentModifier)
                    }
                    id == "toptracks" || id == "topsongslist" || id == "topsongsintro" -> {
                        TopTracksDesktopSlide(block, imageAssets, isWide, callbacks, contentModifier)
                    }
                    id == "topartists" || id == "topartistslist" || id == "topartistintro" -> {
                        TopArtistsDesktopSlide(block, imageAssets, isWide, callbacks, contentModifier)
                    }
                    id == "topgenres" || id.contains("genre") -> {
                        TopGenresDesktopSlide(block, isWide, contentModifier)
                    }
                    id == "topscenes" -> {
                        TopScenesDesktopSlide(block, imageAssets, isWide, contentModifier)
                    }
                    id == "sceneindividual" -> {
                        SceneSpotlightDesktopSlide(block, imageAssets, isWide, contentModifier)
                    }
                    id == "summary" -> {
                        SummaryDesktopSlide(block, year, imageAssets, isWide, callbacks, contentModifier)
                    }
                    id == "totalplays" || id == "fanslistenedtime" || id.contains("minute") -> {
                        TotalPlaysDesktopSlide(block, isWide, contentModifier)
                    }
                    id == "doppleganger" || id.contains("dopp") -> {
                        DoppelgangerDesktopSlide(block, imageAssets, isWide, callbacks, contentModifier)
                    }
                    id == "personalplaylist" -> {
                        PersonalPlaylistArtboardSlide(
                            block = block,
                            year = year,
                            imageAssets = imageAssets,
                            likedPlaylistUrns = likedPlaylistUrns,
                            isWide = isWide,
                            callbacks = callbacks,
                            modifier = contentModifier,
                        )
                    }
                    else -> {
                        GenericArtboardDesktopSlide(block, imageAssets, isWide, callbacks, contentModifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedPicture(
    url: String?,
    modifier: Modifier = Modifier,
    placeholder: ImageVector = Icons.Rounded.MusicNote,
) {
    val content = LocalContentColor.current
    Box(
        modifier = modifier.background(content.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = placeholder,
            contentDescription = null,
            tint = content.copy(alpha = 0.55f),
            modifier = Modifier.size(28.dp),
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun IntroDesktopSlide(
    block: Block.ArtBoard,
    year: Int,
    imageAssets: Map<String, String>,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primaryContainer
    val onAccent = MaterialTheme.colorScheme.onPrimaryContainer
    val content = LocalContentColor.current
    val headline = block.text("title1")
        ?: block.text("title")
        ?: str("yearly_playback_year_title", year)
    val subtitle = block.text("title2")
        ?: block.text("subtitle")
        ?: str("yearly_playback_hub_subtitle")
    val previewArts = remember(imageAssets) {
        listOfNotNull(
            imageAssets["topTrack01"],
            imageAssets["topArtistImage01"],
            imageAssets["topScene01"],
        )
    }

    Column(
        modifier = modifier.padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        WrappedRise(0) {
            Box(contentAlignment = Alignment.Center) {
                WrappedScallopedBadge(
                    spec = WrappedWaveSpec.Cookie12,
                    containerColor = accent,
                    modifier = Modifier.size(220.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Celebration,
                            contentDescription = null,
                            tint = onAccent.copy(alpha = 0.85f),
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "'${year.toString().takeLast(2)}",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                            fontWeight = FontWeight.Black,
                            color = onAccent,
                            letterSpacing = (-2).sp,
                        )
                    }
                }
            }
        }

        WrappedRise(1) {
            Surface(
                shape = CircleShape,
                color = content.copy(alpha = 0.14f),
                contentColor = content,
            ) {
                Text(
                    text = str("yearly_playback_title").uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        WrappedRise(2) {
            Text(
                text = headline,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                letterSpacing = (-1).sp,
            )
        }

        WrappedRise(3) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleLarge,
                color = content.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
            )
        }

        if (previewArts.isNotEmpty()) {
            WrappedRise(4) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-12).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shapes = listOf(
                        MaterialShapes.Cookie12Sided.toShape(),
                        MaterialShapes.Flower.toShape(),
                        MaterialShapes.Clover4Leaf.toShape(),
                    )
                    previewArts.forEachIndexed { i, art ->
                        WrappedPicture(
                            url = art,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(shapes[i % shapes.size])
                                .border(2.dp, content.copy(alpha = 0.35f), shapes[i % shapes.size]),
                        )
                    }
                }
            }
        }

        block.backgroundTrack?.let { bg ->
            WrappedRise(5) {
                OutlinedButton(
                    onClick = { callbacks.onPlayTrack(bg.title.orEmpty(), bg.user?.displayName.orEmpty(), bg) },
                    shapes = ButtonDefaults.shapes(),
                    border = BorderStroke(1.dp, content.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${bg.title.orEmpty()} — ${bg.user?.displayName.orEmpty()}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        WrappedRise(6) {
            Text(
                text = str("yearly_playback_shortcuts_hint"),
                style = MaterialTheme.typography.labelLarge,
                color = content.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TopTracksDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val content = LocalContentColor.current
    val tracks = remember(block.textRuns, imageAssets) {
        (1..5).mapNotNull { idx ->
            val title = block.text("track$idx") ?: block.text("trackName$idx") ?: return@mapNotNull null
            val artist = block.text("artist$idx") ?: block.text("artistName$idx") ?: ""
            val art = imageAssets["topTrack0$idx"]
                ?: imageAssets["topSongsListImage0$idx"]
                ?: imageAssets["summaryTracksImage0$idx"]
                ?: if (idx == 1) block.backgroundTrack?.sizedArtworkUrl("t500x500") else null
            Triple(title, artist, art)
        }
    }

    if (tracks.isEmpty()) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(str("yearly_playback_top_tracks_label"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            block.backgroundTrack?.let { bg ->
                Text("${bg.title.orEmpty()} — ${bg.user?.displayName.orEmpty()}", style = MaterialTheme.typography.titleLarge)
            }
        }
        return
    }

    val topTrack = tracks.first()

    val heroPedestal: @Composable (Modifier) -> Unit = { colMod ->
        Column(
            modifier = colMod,
            horizontalAlignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WrappedRise(0) {
                Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                    Text(
                        text = str("yearly_playback_top_tracks_label").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            WrappedRise(1) {
                Box(modifier = Modifier.size(if (isWide) 250.dp else 210.dp), contentAlignment = Alignment.Center) {
                    WrappedScallopedBadge(
                        spec = WrappedWaveSpec.Sunny8,
                        containerColor = palette.accent.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxSize(),
                    ) {}
                    WrappedPicture(
                        url = topTrack.third,
                        modifier = Modifier
                            .size(if (isWide) 196.dp else 168.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .border(3.dp, palette.accent, RoundedCornerShape(32.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                callbacks.onPlayTrack(topTrack.first, topTrack.second, block.backgroundTrack)
                            },
                    )
                    Surface(
                        shape = MaterialShapes.Cookie9Sided.toShape(),
                        color = palette.accent,
                        contentColor = palette.onAccent,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("#1", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            WrappedRise(2) {
                Text(
                    text = topTrack.first,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isWide) TextAlign.Start else TextAlign.Center,
                )
            }
            if (topTrack.second.isNotBlank()) {
                WrappedRise(3) {
                    Text(
                        text = topTrack.second,
                        style = MaterialTheme.typography.titleMedium,
                        color = content.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            WrappedRise(4) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { callbacks.onPlayTrack(topTrack.first, topTrack.second, block.backgroundTrack) },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("yearly_playback_play_in_player"), maxLines = 1)
                    }
                    if (topTrack.second.isNotBlank()) {
                        FilledTonalButton(
                            onClick = { callbacks.onOpenArtist(topTrack.second, block.backgroundTrack) },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = content.copy(alpha = 0.14f),
                                contentColor = content,
                            ),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.Rounded.Person, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("recap_open_artist"), maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    val listPane: @Composable (Modifier) -> Unit = { listMod ->
        WrappedSegmentedContainer(modifier = listMod) {
            tracks.forEachIndexed { idx, (title, artist, art) ->
                WrappedRise(order = idx + 1) {
                    WrappedSegmentedRow(
                        onClick = {
                            callbacks.onPlayTrack(title, artist, if (idx == 0) block.backgroundTrack else null)
                        },
                        containerColor = palette.cardSurface,
                        contentColor = palette.onCardSurface,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(MaterialShapes.Cookie9Sided.toShape())
                                    .background(if (idx == 0) palette.accent else MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black,
                                    color = if (idx == 0) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            WrappedPicture(
                                url = art,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)),
                            )

                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (artist.isNotBlank()) {
                                    Text(
                                        text = artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.onCardSurface.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            heroPedestal(Modifier.weight(0.9f))
            listPane(Modifier.weight(1.1f))
        }
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            heroPedestal(Modifier.fillMaxWidth())
            listPane(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TopArtistsDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val content = LocalContentColor.current
    val artists = remember(block.textRuns, imageAssets) {
        (1..5).mapNotNull { idx ->
            val name = block.text("artist$idx") ?: block.text("artistName$idx") ?: return@mapNotNull null
            val timeOrPlays = block.text("time$idx") ?: block.text("plays$idx")
            val art = imageAssets["topArtistImage0$idx"]
                ?: imageAssets["topArtistsImage0$idx"]
                ?: imageAssets["summaryArtistsImage0$idx"]
            Triple(name, timeOrPlays, art)
        }
    }

    if (artists.isEmpty()) {
        Text(str("yearly_playback_top_artists_label"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        return
    }

    val topArtist = artists.first()
    val maxMetric = artists.mapNotNull { it.second?.filter(Char::isDigit)?.toFloatOrNull() }.maxOrNull()?.coerceAtLeast(1f) ?: 1f

    val heroPedestal: @Composable (Modifier) -> Unit = { colMod ->
        Column(
            modifier = colMod,
            horizontalAlignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WrappedRise(0) {
                Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                    Text(
                        text = str("yearly_playback_top_artists_label").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            WrappedRise(1) {
                Box(modifier = Modifier.size(if (isWide) 248.dp else 210.dp), contentAlignment = Alignment.Center) {
                    WrappedScallopedBadge(
                        spec = WrappedWaveSpec.Flower6,
                        containerColor = palette.accent.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxSize(),
                    ) {}
                    WrappedPicture(
                        url = topArtist.third,
                        placeholder = Icons.Rounded.Person,
                        modifier = Modifier
                            .size(if (isWide) 192.dp else 164.dp)
                            .clip(MaterialShapes.Flower.toShape())
                            .border(3.dp, palette.accent, MaterialShapes.Flower.toShape())
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { callbacks.onOpenArtist(topArtist.first, block.backgroundTrack) },
                    )
                }
            }

            WrappedRise(2) {
                Text(
                    text = topArtist.first,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isWide) TextAlign.Start else TextAlign.Center,
                )
            }

            topArtist.second?.takeIf { it.isNotBlank() }?.let { metric ->
                WrappedRise(3) {
                    Surface(shape = CircleShape, color = content.copy(alpha = 0.14f), contentColor = content) {
                        Text(
                            text = formatMinutesLabel(metric),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            WrappedRise(4) {
                Button(
                    onClick = { callbacks.onOpenArtist(topArtist.first, block.backgroundTrack) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Person, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("recap_open_artist"))
                }
            }
        }
    }

    val listPane: @Composable (Modifier) -> Unit = { listMod ->
        WrappedSegmentedContainer(modifier = listMod) {
            artists.forEachIndexed { idx, (name, metric, art) ->
                val rawNum = metric?.filter(Char::isDigit)?.toFloatOrNull()
                val ratio = if (rawNum != null) (rawNum / maxMetric).coerceIn(0.18f, 1f) else (1f - idx * 0.16f).coerceIn(0.25f, 1f)
                WrappedRise(order = idx + 1) {
                    WrappedSegmentedRow(
                        onClick = { callbacks.onOpenArtist(name, if (idx == 0) block.backgroundTrack else null) },
                        containerColor = palette.cardSurface,
                        contentColor = palette.onCardSurface,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(MaterialShapes.Cookie9Sided.toShape())
                                        .background(if (idx == 0) palette.accent else MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Black,
                                        color = if (idx == 0) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                WrappedPicture(
                                    url = art,
                                    placeholder = Icons.Rounded.Person,
                                    modifier = Modifier.size(50.dp).clip(CircleShape),
                                )

                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (idx == 0) FontWeight.ExtraBold else FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )

                                if (!metric.isNullOrBlank()) {
                                    Surface(shape = CircleShape, color = palette.accent.copy(alpha = 0.16f)) {
                                        Text(
                                            text = formatMinutesLabel(metric),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.cardSurface.let { palette.onCardSurface },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }

                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.onCardSurface.copy(alpha = 0.10f))
                            ) {
                                val animatedRatio by animateFloatAsState(
                                    targetValue = ratio,
                                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 250f),
                                    label = "artistBar",
                                )
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedRatio)
                                        .clip(CircleShape)
                                        .background(if (idx == 0) palette.accent else palette.accent.copy(alpha = 0.65f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            heroPedestal(Modifier.weight(0.88f))
            listPane(Modifier.weight(1.12f))
        }
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            heroPedestal(Modifier.fillMaxWidth())
            listPane(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TopGenresDesktopSlide(
    block: Block.ArtBoard,
    isWide: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = slidePaletteFor(block, block.index, scheme)
    val content = LocalContentColor.current
    val genres = remember(block.textRuns) {
        (1..5).mapNotNull { idx -> block.text("genre$idx") }.distinct()
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        WrappedRise(0) {
            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                Text(
                    text = str("yearly_playback_top_genres_label").uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        if (genres.isNotEmpty()) {
            WrappedRise(1) {
                Text(
                    text = genres.first(),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-1.5).sp,
                )
            }

            WrappedRise(2) {
                val weights = listOf(0.45f, 0.30f, 0.25f, 0.16f, 0.12f)
                val colors = listOf(
                    scheme.primary to scheme.onPrimary,
                    scheme.secondary to scheme.onSecondary,
                    scheme.tertiary to scheme.onTertiary,
                    scheme.surfaceBright to scheme.onSurface,
                    scheme.surfaceContainerHighest to scheme.onSurface,
                )
                WrappedProportionalBar(
                    slices = genres.mapIndexed { idx, g ->
                        WrappedBreakdownSlice(
                            id = g,
                            label = g,
                            valueText = "#${idx + 1}",
                            weight = weights.getOrElse(idx) { 0.15f },
                            containerColor = colors[idx % colors.size].first,
                            contentColor = colors[idx % colors.size].second,
                        )
                    },
                    modifier = Modifier.widthIn(max = 820.dp),
                )
            }

            WrappedRise(3) {
                val shapes = listOf(
                    MaterialShapes.Cookie12Sided.toShape(),
                    MaterialShapes.Puffy.toShape(),
                    MaterialShapes.Clover4Leaf.toShape(),
                )
                Row(
                    modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    genres.take(3).forEachIndexed { idx, genre ->
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = palette.cardSurface,
                            contentColor = palette.onCardSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(if (isWide) 22.dp else 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(shapes[idx % shapes.size])
                                        .background(if (idx == 0) palette.accent else MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = if (idx == 0) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopScenesDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val scenes = remember(block.textRuns, imageAssets) {
        (1..5).mapNotNull { idx ->
            val name = block.text("scene$idx") ?: return@mapNotNull null
            val art = imageAssets["topScene0$idx"]
            name to art
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WrappedRise(0) {
            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                Text(
                    text = str("yearly_playback_top_scenes_label").uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        if (scenes.isNotEmpty()) {
            WrappedRise(1) {
                Text(
                    text = scenes.first().first,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    scenes.forEachIndexed { idx, (sceneName, artUrl) ->
                        WrappedRise(idx + 1, modifier = Modifier.weight(1f)) {
                            SceneCardTile(
                                rank = idx + 1,
                                sceneName = sceneName,
                                artworkUrl = artUrl,
                                palette = palette,
                                modifier = Modifier.fillMaxWidth().height(250.dp),
                            )
                        }
                    }
                }
            } else {
                WrappedSegmentedContainer {
                    scenes.forEachIndexed { idx, (sceneName, artUrl) ->
                        WrappedRise(idx + 1) {
                            WrappedSegmentedRow(
                                onClick = null,
                                containerColor = palette.cardSurface,
                                contentColor = palette.onCardSurface,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = palette.accent)
                                    WrappedPicture(
                                        url = artUrl,
                                        placeholder = Icons.Rounded.Explore,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                                    )
                                    Text(
                                        text = sceneName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneCardTile(
    rank: Int,
    sceneName: String,
    artworkUrl: String?,
    palette: WrappedPalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.cardSurface,
        contentColor = palette.onCardSurface,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize()) {
            WrappedPicture(
                url = artworkUrl,
                placeholder = Icons.Rounded.Explore,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.85f),
                            )
                        )
                    )
            )
            Surface(
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = if (rank == 1) palette.accent else MaterialTheme.colorScheme.surfaceBright,
                contentColor = if (rank == 1) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp).size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("#$rank", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
                }
            }
            Text(
                text = sceneName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
            )
        }
    }
}

@Composable
private fun SceneSpotlightDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val sceneName = block.text("sceneName") ?: block.text("scene1") ?: str("yearly_playback_scene_spotlight_label")
    val artUrl = imageAssets["topScene01"]

    val stats = remember(block.textRuns) {
        listOfNotNull(
            block.text("minutes")?.let { str("recap_minutes_label").replaceFirstChar(Char::uppercase) to it },
            block.text("likes")?.let { str("stat_likes") to it },
            block.text("comments")?.let { str("stat_comments") to it },
            block.text("reposts")?.let { str("stat_reposts") to it },
        )
    }

    val leftSpotlight: @Composable (Modifier) -> Unit = { m ->
        Column(
            modifier = m,
            horizontalAlignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WrappedRise(0) {
                Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                    Text(
                        text = str("yearly_playback_scene_spotlight_label").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            WrappedRise(1) {
                WrappedPicture(
                    url = artUrl,
                    placeholder = Icons.Rounded.Explore,
                    modifier = Modifier
                        .size(if (isWide) 240.dp else 190.dp)
                        .clip(MaterialShapes.Clover4Leaf.toShape())
                        .border(3.dp, palette.accent, MaterialShapes.Clover4Leaf.toShape()),
                )
            }
            WrappedRise(2) {
                Text(
                    text = sceneName,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    textAlign = if (isWide) TextAlign.Start else TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    val rightStatsGrid: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            stats.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEachIndexed { colIdx, (label, value) ->
                        WrappedRise(rowIdx * 2 + colIdx + 1, modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = palette.cardSurface,
                                contentColor = palette.onCardSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = rememberAnimatedNumericText(value, block.artboardId + label),
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Black,
                                        color = palette.accent,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.onCardSurface.copy(alpha = 0.78f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leftSpotlight(Modifier.weight(0.9f))
            rightStatsGrid(Modifier.weight(1.1f))
        }
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            leftSpotlight(Modifier.fillMaxWidth())
            rightStatsGrid(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TotalPlaysDesktopSlide(
    block: Block.ArtBoard,
    isWide: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = slidePaletteFor(block, block.index, scheme)
    val metrics = remember(block.textRuns) {
        listOfNotNull(
            (block.text("plays") ?: block.text("textTop"))?.let {
                Triple(str("yearly_playback_plays_label"), it, MaterialShapes.SoftBurst)
            },
            (block.text("hours") ?: block.text("textMid"))?.let {
                Triple(str("yearly_playback_hours_label"), it, MaterialShapes.Sunny)
            },
            (block.text("days") ?: block.text("textBot"))?.let {
                Triple(str("yearly_playback_days_label"), it, MaterialShapes.Cookie9Sided)
            },
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        WrappedRise(0) {
            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                Text(
                    text = str("yearly_playback_total_plays_label").uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        val cardColors = listOf(
            scheme.primaryContainer to scheme.onPrimaryContainer,
            scheme.secondaryContainer to scheme.onSecondaryContainer,
            scheme.surfaceBright to scheme.onSurface,
        )

        if (isWide && metrics.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                metrics.forEachIndexed { idx, (label, value, shapePoly) ->
                    val (bg, fg) = cardColors[idx % cardColors.size]
                    WrappedRise(idx + 1, modifier = Modifier.weight(1f)) {
                        TotalMetricCard(
                            label = label,
                            rawValue = value,
                            slideKey = block.artboardId + label,
                            shapePoly = shapePoly,
                            containerColor = bg,
                            contentColor = fg,
                            modifier = Modifier.fillMaxWidth().height(230.dp),
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                metrics.forEachIndexed { idx, (label, value, shapePoly) ->
                    val (bg, fg) = cardColors[idx % cardColors.size]
                    WrappedRise(idx + 1) {
                        TotalMetricCard(
                            label = label,
                            rawValue = value,
                            slideKey = block.artboardId + label,
                            shapePoly = shapePoly,
                            containerColor = bg,
                            contentColor = fg,
                            modifier = Modifier.fillMaxWidth().height(170.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalMetricCard(
    label: String,
    rawValue: String,
    slideKey: String,
    shapePoly: androidx.graphics.shapes.RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxSize().padding(24.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(72.dp)
                    .clip(shapePoly.toShape())
                    .background(contentColor.copy(alpha = 0.12f)),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = rememberAnimatedNumericText(rawValue, slideKey),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, lineHeight = 60.sp),
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor.copy(alpha = 0.80f),
                )
            }
        }
    }
}

@Composable
private fun DoppelgangerDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val content = LocalContentColor.current
    val matchPct = block.text("musicTaste") ?: ""
    val doppelgangerName = block.text("textUsername") ?: ""
    val avatarA = imageAssets["musicDoppleganger01"]
    val avatarB = imageAssets["musicDoppleganger02"]

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        WrappedRise(0) {
            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                Text(
                    text = str("yearly_playback_doppelganger_label").uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        WrappedRise(1) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isWide) 24.dp else 12.dp),
            ) {
                WrappedPicture(
                    url = avatarA,
                    placeholder = Icons.Rounded.Person,
                    modifier = Modifier
                        .size(if (isWide) 170.dp else 118.dp)
                        .clip(MaterialShapes.Cookie12Sided.toShape())
                        .border(3.dp, palette.accent, MaterialShapes.Cookie12Sided.toShape()),
                )

                val rawMatch = matchPct.ifBlank { "100%" }.trim()
                val shortBadgeText = Regex("""\d+%""").find(rawMatch)?.value ?: rawMatch.take(5)
                WrappedScallopedBadge(
                    spec = WrappedWaveSpec.Sunny8,
                    containerColor = palette.accent,
                    modifier = Modifier.size(if (isWide) 128.dp else 96.dp),
                ) {
                    Text(
                        text = rememberAnimatedNumericText(shortBadgeText, block.artboardId),
                        style = if (isWide) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = palette.onAccent,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }

                WrappedPicture(
                    url = avatarB,
                    placeholder = Icons.Rounded.Person,
                    modifier = Modifier
                        .size(if (isWide) 170.dp else 118.dp)
                        .clip(MaterialShapes.Flower.toShape())
                        .border(3.dp, palette.accent, MaterialShapes.Flower.toShape())
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(enabled = doppelgangerName.isNotBlank()) {
                            callbacks.onOpenArtist(doppelgangerName, null)
                        },
                )
            }
        }

        if (doppelgangerName.isNotBlank()) {
            WrappedRise(2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "@$doppelgangerName",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                    )
                    val subline = matchPct.takeIf { it.isNotBlank() } ?: str("yearly_playback_doppelganger_label")
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.titleMedium,
                        color = content.copy(alpha = 0.78f),
                    )
                }
            }

            WrappedRise(3) {
                FilledTonalButton(
                    onClick = { callbacks.onOpenArtist(doppelgangerName, null) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Person, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("recap_open_artist"))
                }
            }
        }
    }
}

@Composable
private fun SummaryDesktopSlide(
    block: Block.ArtBoard,
    year: Int,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    val topTracks = remember(block.textRuns, imageAssets) {
        (1..5).mapNotNull { idx ->
            val t = block.text("topTrackTrack$idx") ?: return@mapNotNull null
            val a = block.text("topTrackArtist$idx") ?: ""
            Triple(t, a, imageAssets["summaryTracksImage0$idx"] ?: imageAssets["topTrack0$idx"])
        }
    }
    val topArtists = remember(block.textRuns, imageAssets) {
        (1..5).mapNotNull { idx ->
            val name = block.text("topArtistTrack$idx") ?: return@mapNotNull null
            val mins = block.text("topArtistArtist$idx") ?: ""
            Triple(name, mins, imageAssets["summaryArtistsImage0$idx"] ?: imageAssets["topArtistImage0$idx"])
        }
    }
    val genres = remember(block.textRuns) { (1..5).mapNotNull { block.text("genre$it") } }
    val moods = remember(block.textRuns) { (1..5).mapNotNull { block.text("mood$it") } }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        WrappedRise(0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = str("yearly_playback_summary_label").uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                    )
                    Text(
                        text = str("yearly_playback_year_title", year),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                    )
                }
                Button(
                    onClick = callbacks.onShare,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("yearly_playback_share_card"))
                }
            }
        }

        val tracksSummaryCard: @Composable (Modifier) -> Unit = { m ->
            WrappedSegmentedContainer(modifier = m) {
                WrappedSegmentedRow(onClick = null, containerColor = palette.cardSurface, contentColor = palette.onCardSurface) {
                    Text(str("yearly_playback_top_tracks_label"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                }
                topTracks.forEachIndexed { idx, (t, a, art) ->
                    WrappedSegmentedRow(
                        onClick = { callbacks.onPlayTrack(t, a, null) },
                        containerColor = palette.cardSurface,
                        contentColor = palette.onCardSurface,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${idx + 1}", fontWeight = FontWeight.Black, color = palette.accent)
                            WrappedPicture(art, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(t, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (a.isNotBlank()) Text(a, style = MaterialTheme.typography.bodySmall, color = palette.onCardSurface.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        val artistsSummaryCard: @Composable (Modifier) -> Unit = { m ->
            WrappedSegmentedContainer(modifier = m) {
                WrappedSegmentedRow(onClick = null, containerColor = palette.cardSurface, contentColor = palette.onCardSurface) {
                    Text(str("yearly_playback_top_artists_label"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                }
                topArtists.forEachIndexed { idx, (name, mins, art) ->
                    WrappedSegmentedRow(
                        onClick = { callbacks.onOpenArtist(name, null) },
                        containerColor = palette.cardSurface,
                        contentColor = palette.onCardSurface,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${idx + 1}", fontWeight = FontWeight.Black, color = palette.accent)
                            WrappedPicture(art, Modifier.size(40.dp).clip(CircleShape), Icons.Rounded.Person)
                            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (mins.isNotBlank()) {
                                Text(formatMinutesLabel(mins), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = palette.onCardSurface.copy(alpha = 0.75f))
                            }
                        }
                    }
                }
            }
        }

        WrappedRise(1) {
            if (isWide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    tracksSummaryCard(Modifier.weight(1f))
                    artistsSummaryCard(Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    tracksSummaryCard(Modifier.fillMaxWidth())
                    artistsSummaryCard(Modifier.fillMaxWidth())
                }
            }
        }

        if (genres.isNotEmpty() || moods.isNotEmpty()) {
            WrappedRise(2) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.cardSurface,
                    contentColor = palette.onCardSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FlowRow(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        genres.forEach { g ->
                            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                                Text(g, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        moods.forEach { m ->
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                                Text(m, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalPlaylistArtboardSlide(
    block: Block.ArtBoard,
    year: Int,
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val toggleAction = remember(block.actions) {
        block.actions.filterIsInstance<ArtboardAction.TogglePlaylistLike>().firstOrNull()
    }
    val playlistUrn = toggleAction?.playlistUrn
    val isLiked = playlistUrn != null && playlistUrn in likedPlaylistUrns
    val coverArts = remember(imageAssets, block.backgroundTrack) {
        listOfNotNull(
            imageAssets["topTrack01"] ?: imageAssets["summaryTracksImage01"] ?: block.backgroundTrack?.sizedArtworkUrl("t500x500"),
            imageAssets["topTrack02"] ?: imageAssets["summaryTracksImage02"],
            imageAssets["topTrack03"] ?: imageAssets["summaryTracksImage03"],
            imageAssets["topTrack04"] ?: imageAssets["summaryTracksImage04"],
        )
    }

    PersonalPlaylistStageContent(
        title = str("yearly_playback_personal_playlist_title", year),
        subtitle = str("yearly_playback_personal_playlist_desc"),
        coverArts = coverArts,
        isLiked = isLiked,
        saveLabel = str(if (isLiked) "yearly_playback_playlist_saved" else "yearly_playback_save_playlist"),
        isWide = isWide,
        onToggleSave = {
            if (toggleAction != null) {
                callbacks.onArtboardAction(toggleAction)
            }
        },
        onOpenPlaylist = if (playlistUrn != null) {
            { callbacks.onOpenPlaylistUrn(playlistUrn) }
        } else null,
        onOpenStats = callbacks.onOpenStats,
        onOpenPassport = callbacks.onOpenPassport,
        modifier = modifier,
    )
}

@Composable
private fun SavePlaylistDesktopSlide(
    block: Block.SavePlaylist,
    year: Int,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val artwork = block.playlistArtwork.replace("{size}", "t500x500")
        .ifBlank { block.backgroundTrack?.sizedArtworkUrl("t500x500").orEmpty() }
    PersonalPlaylistStageContent(
        title = block.text.ifBlank { str("yearly_playback_personal_playlist_title", year) },
        subtitle = str("yearly_playback_personal_playlist_desc"),
        coverArts = listOfNotNull(artwork.takeIf { it.isNotBlank() }),
        isLiked = block.isLiked,
        saveLabel = if (block.isLiked) block.inactiveTitle else block.activeTitle,
        isWide = isWide,
        onToggleSave = { callbacks.onSavePlaylistToggle(block) },
        onOpenPlaylist = if (block.playlistUrn.isNotBlank()) {
            { callbacks.onOpenPlaylistUrn(block.playlistUrn) }
        } else null,
        onOpenStats = callbacks.onOpenStats,
        onOpenPassport = callbacks.onOpenPassport,
        modifier = modifier,
    )
}

@Composable
private fun PersonalPlaylistStageContent(
    title: String,
    subtitle: String,
    coverArts: List<String>,
    isLiked: Boolean,
    saveLabel: String,
    isWide: Boolean,
    onToggleSave: () -> Unit,
    onOpenPlaylist: (() -> Unit)?,
    onOpenStats: () -> Unit,
    onOpenPassport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = LocalContentColor.current
    val scheme = MaterialTheme.colorScheme
    val coverBlock: @Composable (Modifier) -> Unit = { m ->
        WrappedRise(0, modifier = m) {
            Box(
                modifier = Modifier.size(if (isWide) 280.dp else 220.dp),
                contentAlignment = Alignment.Center,
            ) {
                WrappedScallopedBadge(
                    spec = WrappedWaveSpec.Cookie12,
                    containerColor = content.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxSize(),
                ) {}
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = scheme.surfaceContainerHigh,
                    shadowElevation = 14.dp,
                    modifier = Modifier.size(if (isWide) 216.dp else 172.dp),
                ) {
                    if (coverArts.size >= 4) {
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                WrappedPicture(coverArts[0], Modifier.weight(1f).fillMaxSize())
                                WrappedPicture(coverArts[1], Modifier.weight(1f).fillMaxSize())
                            }
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                WrappedPicture(coverArts[2], Modifier.weight(1f).fillMaxSize())
                                WrappedPicture(coverArts[3], Modifier.weight(1f).fillMaxSize())
                            }
                        }
                    } else {
                        WrappedPicture(coverArts.firstOrNull(), Modifier.fillMaxSize(), Icons.Rounded.Headphones)
                    }
                }
            }
        }
    }

    val actionsBlock: @Composable (Modifier) -> Unit = { m ->
        Column(
            modifier = m,
            horizontalAlignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WrappedRise(1) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    textAlign = if (isWide) TextAlign.Start else TextAlign.Center,
                )
            }
            WrappedRise(2) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = content.copy(alpha = 0.82f),
                    textAlign = if (isWide) TextAlign.Start else TextAlign.Center,
                )
            }
            WrappedRise(3) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onToggleSave,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiked) scheme.primaryContainer else content,
                            contentColor = if (isLiked) scheme.onPrimaryContainer else scheme.surface,
                        ),
                        modifier = Modifier.height(48.dp).pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            if (isLiked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(saveLabel, fontWeight = FontWeight.Bold)
                    }

                    if (onOpenPlaylist != null) {
                        FilledTonalButton(
                            onClick = onOpenPlaylist,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = content.copy(alpha = 0.16f),
                                contentColor = content,
                            ),
                            modifier = Modifier.height(48.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.Rounded.Headphones, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(str("yearly_playback_open_playlist"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            WrappedRise(4) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onOpenStats,
                        shapes = ButtonDefaults.shapes(),
                        border = BorderStroke(1.dp, content.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("yearly_playback_explore_detailed_stats"))
                    }
                    OutlinedButton(
                        onClick = onOpenPassport,
                        shapes = ButtonDefaults.shapes(),
                        border = BorderStroke(1.dp, content.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.Badge, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("yearly_playback_open_passport"))
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            coverBlock(Modifier)
            actionsBlock(Modifier.weight(1f))
        }
    } else {
        Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            coverBlock(Modifier)
            actionsBlock(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OpenInsightsDesktopSlide(
    block: Block.OpenInsights,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val content = LocalContentColor.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        WrappedRise(0) {
            WrappedScallopedBadge(
                spec = WrappedWaveSpec.Flower6,
                containerColor = content.copy(alpha = 0.16f),
                modifier = Modifier.size(160.dp),
            ) {
                Icon(Icons.Rounded.Equalizer, null, tint = content, modifier = Modifier.size(64.dp))
            }
        }
        WrappedRise(1) {
            Text(
                text = block.title.ifBlank { str("yearly_playback_explore_detailed_stats") },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        }
        if (block.text.isNotBlank()) {
            WrappedRise(2) {
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = content.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        WrappedRise(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = callbacks.onOpenStats,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.height(48.dp).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str("yearly_playback_explore_detailed_stats"))
                }
                FilledTonalButton(
                    onClick = callbacks.onOpenPassport,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.height(48.dp).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Badge, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str("yearly_playback_open_passport"))
                }
            }
        }
    }
}

@Composable
private fun GenericArtboardDesktopSlide(
    block: Block.ArtBoard,
    imageAssets: Map<String, String>,
    isWide: Boolean,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = slidePaletteFor(block, block.index, MaterialTheme.colorScheme)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        WrappedRise(0) {
            Surface(shape = CircleShape, color = palette.accent, contentColor = palette.onAccent) {
                Text(
                    text = block.artboardId.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        if (block.textRuns.isNotEmpty()) {
            WrappedRise(1) {
                WrappedSegmentedContainer(modifier = Modifier.widthIn(max = 720.dp)) {
                    block.textRuns.forEach { run ->
                        WrappedSegmentedRow(
                            onClick = null,
                            containerColor = palette.cardSurface,
                            contentColor = palette.onCardSurface,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = run.key,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.onCardSurface.copy(alpha = 0.72f),
                                )
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text = run.value,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.End,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (block.actions.isNotEmpty()) {
            WrappedRise(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    block.actions.forEach { action ->
                        Button(
                            onClick = { callbacks.onArtboardAction(action) },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (action) {
                                    is ArtboardAction.TogglePlaylistLike -> str("yearly_playback_save_playlist")
                                    is ArtboardAction.Deeplink -> str("yearly_playback_open_playlist")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-page Material 3 Expressive Bento Dashboard showing all highlights at once on desktop.
 */
@Composable
internal fun WrappedBentoOverviewBoard(
    blocks: List<Block>,
    year: Int,
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    onSelectSlide: (Int) -> Unit,
    callbacks: WrappedSlideCallbacks,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val bentoBlocks = remember(blocks) {
        blocks.mapIndexedNotNull { idx, b ->
            val id = b.artboardId.lowercase()
            if (idx == 0 && (id == "intro" || id == "fansintro")) null else idx to b
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 360.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "bento_header") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        WrappedScallopedBadge(
                            spec = WrappedWaveSpec.Cookie12,
                            containerColor = scheme.primary,
                            modifier = Modifier.size(60.dp),
                        ) {
                            Text(
                                text = "'${year.toString().takeLast(2)}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = scheme.onPrimary,
                            )
                        }
                        Column {
                            Text(
                                text = str("yearly_playback_year_title", year),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                text = str("yearly_playback_hub_subtitle"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = callbacks.onOpenStats,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.surfaceBright,
                                contentColor = scheme.onSurface,
                            ),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("yearly_playback_explore_detailed_stats"))
                        }
                        Button(
                            onClick = callbacks.onShare,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("yearly_playback_share_card"))
                        }
                    }
                }
            }
        }

        itemsIndexed(bentoBlocks, key = { _, pair -> "${pair.first}_${pair.second.artboardId}" }) { _, (slideIndex, block) ->
            val palette = slidePaletteFor(block, slideIndex, scheme)
            BentoHighlightCard(
                block = block,
                year = year,
                palette = palette,
                imageAssets = imageAssets,
                likedPlaylistUrns = likedPlaylistUrns,
                onOpenSlide = { onSelectSlide(slideIndex) },
                callbacks = callbacks,
            )
        }
    }
}

@Composable
private fun BentoHighlightCard(
    block: Block,
    year: Int,
    palette: WrappedPalette,
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    onOpenSlide: () -> Unit,
    callbacks: WrappedSlideCallbacks,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.99f),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(slidePolygonFor(block, block.index).toShape())
                            .background(palette.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = palette.onAccent, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = slideTitleForBlock(block, year),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalIconButton(
                    onClick = onOpenSlide,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(34.dp).pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp))
                }
            }

            when (block) {
                is Block.ArtBoard -> {
                    val id = block.artboardId.lowercase()
                    when {
                        id == "toptracks" || id == "topsongslist" -> {
                            WrappedSegmentedContainer(cornerRadius = 18.dp) {
                                (1..5).forEach { i ->
                                    val t = block.text("track$i") ?: block.text("trackName$i") ?: return@forEach
                                    val a = block.text("artist$i") ?: block.text("artistName$i") ?: ""
                                    val art = imageAssets["topTrack0$i"] ?: imageAssets["topSongsListImage0$i"]
                                    WrappedSegmentedRow(
                                        onClick = { callbacks.onPlayTrack(t, a, if (i == 1) block.backgroundTrack else null) },
                                        containerColor = scheme.surfaceBright,
                                        contentPadding = PaddingValues(10.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("$i", fontWeight = FontWeight.Black, color = scheme.primary)
                                            WrappedPicture(art, Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)))
                                            Column(Modifier.weight(1f)) {
                                                Text(t, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (a.isNotBlank()) Text(a, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Icon(Icons.Rounded.PlayArrow, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        id == "topartists" || id == "topartistslist" -> {
                            WrappedSegmentedContainer(cornerRadius = 18.dp) {
                                (1..5).forEach { i ->
                                    val name = block.text("artist$i") ?: block.text("artistName$i") ?: return@forEach
                                    val m = block.text("time$i") ?: block.text("plays$i")
                                    val art = imageAssets["topArtistImage0$i"] ?: imageAssets["topArtistsImage0$i"]
                                    WrappedSegmentedRow(
                                        onClick = { callbacks.onOpenArtist(name, null) },
                                        containerColor = scheme.surfaceBright,
                                        contentPadding = PaddingValues(10.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("$i", fontWeight = FontWeight.Black, color = scheme.secondary)
                                            WrappedPicture(art, Modifier.size(36.dp).clip(CircleShape), Icons.Rounded.Person)
                                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            if (!m.isNullOrBlank()) {
                                                Text(formatMinutesLabel(m), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        id == "topgenres" || id == "topscenes" -> {
                            val labels = (1..5).mapNotNull {
                                if (id == "topscenes") block.text("scene$it") else block.text("genre$it")
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                labels.forEachIndexed { idx, label ->
                                    Surface(
                                        shape = CircleShape,
                                        color = if (idx == 0) palette.accent else scheme.surfaceBright,
                                        contentColor = if (idx == 0) palette.onAccent else scheme.onSurface,
                                    ) {
                                        Text(
                                            text = "${idx + 1}. $label",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                        id == "sceneindividual" -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                WrappedPicture(imageAssets["topScene01"], Modifier.size(72.dp).clip(MaterialShapes.Clover4Leaf.toShape()), Icons.Rounded.Explore)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(block.text("sceneName").orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, maxLines = 2)
                                    val statsSummary = listOfNotNull(
                                        block.text("minutes")?.let { formatMinutesLabel(it) },
                                        block.text("likes")?.let { "$it ${str("stat_likes")}" },
                                    ).joinToString(" · ")
                                    if (statsSummary.isNotBlank()) {
                                        Text(statsSummary, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        id == "totalplays" || id == "fanslistenedtime" -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOfNotNull(
                                    (block.text("plays") ?: block.text("textTop"))?.let { str("yearly_playback_plays_label") to it },
                                    (block.text("hours") ?: block.text("textMid"))?.let { str("yearly_playback_hours_label") to it },
                                    (block.text("days") ?: block.text("textBot"))?.let { str("yearly_playback_days_label") to it },
                                ).forEach { (lbl, v) ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = scheme.surfaceBright,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(v, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = scheme.primary)
                                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        id == "doppleganger" || id.contains("dopp") -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                                    WrappedPicture(imageAssets["musicDoppleganger01"], Modifier.size(48.dp).clip(CircleShape), Icons.Rounded.Person)
                                    WrappedPicture(imageAssets["musicDoppleganger02"], Modifier.size(48.dp).clip(CircleShape), Icons.Rounded.Person)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = block.text("textUsername")?.let { "@$it" }.orEmpty(),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Black,
                                    )
                                    block.text("musicTaste")?.let {
                                        Text(it, style = MaterialTheme.typography.labelLarge, color = scheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                block.text("textUsername")?.let { name ->
                                    FilledTonalButton(
                                        onClick = { callbacks.onOpenArtist(name, null) },
                                        shapes = ButtonDefaults.shapes(),
                                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                    ) { Text(str("recap_open_artist")) }
                                }
                            }
                        }
                        id == "personalplaylist" -> {
                            val act = block.actions.filterIsInstance<ArtboardAction.TogglePlaylistLike>().firstOrNull()
                            val isLiked = act?.playlistUrn != null && act.playlistUrn in likedPlaylistUrns
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(str("yearly_playback_personal_playlist_desc"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (act != null) {
                                        Button(
                                            onClick = { callbacks.onArtboardAction(act) },
                                            shapes = ButtonDefaults.shapes(),
                                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                        ) {
                                            Icon(if (isLiked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(str(if (isLiked) "yearly_playback_playlist_saved" else "yearly_playback_save_playlist"))
                                        }
                                        FilledTonalButton(
                                            onClick = { callbacks.onOpenPlaylistUrn(act.playlistUrn) },
                                            shapes = ButtonDefaults.shapes(),
                                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                                        ) { Text(str("yearly_playback_open_playlist")) }
                                    }
                                }
                            }
                        }
                        else -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                block.textRuns.take(8).forEach { run ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = scheme.surfaceBright) {
                                        Text(
                                            text = run.value,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is Block.SavePlaylist -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(block.text.ifBlank { str("yearly_playback_personal_playlist_desc") }, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { callbacks.onSavePlaylistToggle(block) }, shapes = ButtonDefaults.shapes()) {
                                Text(if (block.isLiked) block.inactiveTitle else block.activeTitle)
                            }
                            if (block.playlistUrn.isNotBlank()) {
                                FilledTonalButton(onClick = { callbacks.onOpenPlaylistUrn(block.playlistUrn) }, shapes = ButtonDefaults.shapes()) {
                                    Text(str("yearly_playback_open_playlist"))
                                }
                            }
                        }
                    }
                }
                is Block.OpenInsights -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = callbacks.onOpenStats, shapes = ButtonDefaults.shapes()) {
                            Text(str("yearly_playback_explore_detailed_stats"))
                        }
                        FilledTonalButton(onClick = callbacks.onOpenPassport, shapes = ButtonDefaults.shapes()) {
                            Text(str("yearly_playback_open_passport"))
                        }
                    }
                }
            }
        }
    }
}
