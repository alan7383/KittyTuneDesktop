@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.R
import com.alananasss.kittytune.core.AppClipboard
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.yearlyplayback.ArtboardAction
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackRepository
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget
import com.alananasss.kittytune.ui.common.appPainterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image as SkiaImage
import java.io.File

internal data class WrappedPosterSummary(
    val year: Int,
    val target: YearlyPlaybackTarget,
    val username: String?,
    val headlinePlays: String?,
    val headlineHours: String?,
    val topTracks: List<Pair<String, String>>,
    val topArtists: List<Pair<String, String>>,
    val genres: List<String>,
    val moods: List<String>,
    val topTrackArtworkUrl: String?,
    val topArtistImageUrl: String?,
    val shareUrl: String,
    val shareCaption: String,
)

internal fun buildWrappedPosterSummary(
    year: Int,
    target: YearlyPlaybackTarget,
    blocks: List<Block>,
    imageAssets: Map<String, String>,
    currentUser: com.alananasss.kittytune.domain.User?,
    activeBlock: Block?,
): WrappedPosterSummary {
    val artboards = blocks.filterIsInstance<Block.ArtBoard>()
    val summaryBoard = artboards.firstOrNull { it.artboardId.equals("summary", ignoreCase = true) }
    val tracksBoard = artboards.firstOrNull {
        it.artboardId.contains("topTrack", ignoreCase = true) || it.artboardId.contains("topSongsList", ignoreCase = true)
    }
    val artistsBoard = artboards.firstOrNull {
        it.artboardId.contains("topArtist", ignoreCase = true)
    }
    val genresBoard = artboards.firstOrNull { it.artboardId.contains("genre", ignoreCase = true) }
    val totalsBoard = artboards.firstOrNull {
        it.artboardId.contains("totalPlay", ignoreCase = true) ||
            it.artboardId.contains("ListenedTime", ignoreCase = true)
    }

    val topTracks = (1..5).mapNotNull { idx ->
        val t = summaryBoard?.text("topTrackTrack$idx")
            ?: tracksBoard?.text("track$idx")
            ?: tracksBoard?.text("trackName$idx")
            ?: return@mapNotNull null
        val a = summaryBoard?.text("topTrackArtist$idx")
            ?: tracksBoard?.text("artist$idx")
            ?: tracksBoard?.text("artistName$idx")
            ?: ""
        t to a
    }

    val topArtists = (1..5).mapNotNull { idx ->
        val name = summaryBoard?.text("topArtistTrack$idx")
            ?: artistsBoard?.text("artist$idx")
            ?: artistsBoard?.text("artistName$idx")
            ?: return@mapNotNull null
        val metric = summaryBoard?.text("topArtistArtist$idx")
            ?: artistsBoard?.text("time$idx")
            ?: artistsBoard?.text("plays$idx")
            ?: ""
        name to metric
    }

    val genres = (1..5).mapNotNull { idx ->
        summaryBoard?.text("genre$idx") ?: genresBoard?.text("genre$idx")
    }.distinct()

    val moods = (1..5).mapNotNull { idx ->
        summaryBoard?.text("mood$idx")
    }.distinct()

    val plays = totalsBoard?.text("plays") ?: totalsBoard?.text("textTop")
    val hours = totalsBoard?.text("hours") ?: totalsBoard?.text("textMid")

    val topTrackUrl = imageAssets["summaryTracksImage01"]
        ?: imageAssets["topTrack01"]
        ?: imageAssets["topSongsListImage01"]
        ?: tracksBoard?.backgroundTrack?.sizedArtworkUrl("t500x500")
    val topArtistUrl = imageAssets["summaryArtistsImage01"]
        ?: imageAssets["topArtistImage01"]
        ?: imageAssets["topArtistsImage01"]

    val shareUrl = buildSoundCloudShareUrl(activeBlock)
    val caption = buildSoundCloudShareText(activeBlock, year, shareUrl)

    return WrappedPosterSummary(
        year = year,
        target = target,
        username = currentUser?.username?.takeIf { it.isNotBlank() },
        headlinePlays = plays,
        headlineHours = hours,
        topTracks = topTracks,
        topArtists = topArtists,
        genres = genres,
        moods = moods,
        topTrackArtworkUrl = topTrackUrl,
        topArtistImageUrl = topArtistUrl,
        shareUrl = shareUrl,
        shareCaption = caption,
    )
}

/**
 * Builds the authentic SoundCloud share URL for the active Wrapped slide
 * (matches SoundCloud Android `YearlyPlaybackShareManager.buildShareUrl`).
 */
internal fun buildSoundCloudShareUrl(block: Block?): String {
    val baseUrl = when {
        block is Block.SavePlaylist && block.playlistUrn.startsWith("soundcloud:playlists:") -> {
            val id = YearlyPlaybackRepository.extractPlaylistId(block.playlistUrn)
            "https://soundcloud.com/playlists/$id"
        }
        block?.backgroundTrack?.permalinkUrl?.isNotBlank() == true -> {
            block.backgroundTrack!!.permalinkUrl!!
        }
        block?.backgroundTrack?.urn != null -> {
            val track = block.backgroundTrack!!
            val urn = track.urn.orEmpty()
            val trackId = urn.substringAfterLast(":")
            val userSlug = track.user?.username ?: track.user?.name
            if (!userSlug.isNullOrBlank()) {
                "https://soundcloud.com/$userSlug/$trackId"
            } else {
                "https://soundcloud.com/tracks/$trackId"
            }
        }
        block is Block.ArtBoard -> {
            val likedUrn = block.actions
                .filterIsInstance<ArtboardAction.TogglePlaylistLike>()
                .firstOrNull { it.playlistUrn.startsWith("soundcloud:playlists:") }
                ?.playlistUrn
            if (likedUrn != null) {
                val id = YearlyPlaybackRepository.extractPlaylistId(likedUrn)
                "https://soundcloud.com/playlists/$id"
            } else {
                "https://soundcloud.com/your/playback"
            }
        }
        else -> "https://soundcloud.com/your/playback"
    }
    val separator = if (baseUrl.contains("?")) "&" else "?"
    return "$baseUrl${separator}ref=clipboard&p=a&c=0"
}

internal fun buildSoundCloudShareText(block: Block?, year: Int, shareUrl: String): String {
    return when {
        block?.backgroundTrack != null -> {
            val track = block.backgroundTrack!!
            val title = track.title.orEmpty().ifBlank { "Track" }
            val artist = track.user?.displayName.orEmpty()
            if (artist.isNotBlank()) "$title · $artist on #SoundCloud\n$shareUrl"
            else "$title on #SoundCloud\n$shareUrl"
        }
        block is Block.SavePlaylist -> {
            val title = block.text.ifBlank { "Playback $year" }
            "$title on #SoundCloud\n$shareUrl"
        }
        else -> "SoundCloud Playback $year on #SoundCloud\n$shareUrl"
    }
}

@Composable
internal fun WrappedShareDialog(
    summary: WrappedPosterSummary,
    capturedStorySlidePng: ByteArray? = null,
    isStorySlideMode: Boolean = false,
    activeBlock: Block? = null,
    imageAssets: Map<String, String> = emptyMap(),
    likedPlaylistUrns: Set<String> = emptySet(),
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var renderedPng by remember { mutableStateOf<ByteArray?>(null) }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val showVerticalStoryPreview = capturedStorySlidePng != null || (isStorySlideMode && activeBlock != null)

    LaunchedEffect(summary, capturedStorySlidePng, isStorySlideMode, activeBlock, scheme) {
        renderedPng = null
        previewBitmap = null
        val png = withContext(Dispatchers.IO) {
            when {
                capturedStorySlidePng != null -> capturedStorySlidePng
                isStorySlideMode && activeBlock != null -> renderWrappedStorySlidePng(
                    block = activeBlock,
                    year = summary.year,
                    imageAssets = imageAssets,
                    likedPlaylistUrns = likedPlaylistUrns,
                    scheme = scheme,
                )
                else -> renderWrappedPosterPng(summary, scheme)
            }
        }
        renderedPng = png
        previewBitmap = png?.let { bytes ->
            runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
        }
    }

    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = appPainterResource(R.drawable.ic_actions_share_light),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = str(if (showVerticalStoryPreview) "share_screenshot_title" else "yearly_playback_share_card"),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = str(if (showVerticalStoryPreview) "share_screenshot_subtitle" else "yearly_playback_share_card_subtitle"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (showVerticalStoryPreview) Color(0xFF0B0C10) else scheme.surfaceContainerHighest,
                    shadowElevation = 6.dp,
                    modifier = if (showVerticalStoryPreview) {
                        Modifier
                            .height(340.dp)
                            .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 5f)
                    },
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                // Material 3 Expressive connected action buttons matching Desktop + SoundCloud share targets.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    OutlinedButton(
                        onClick = {
                            val bytes = renderedPng ?: return@OutlinedButton
                            if (busy) return@OutlinedButton
                            busy = true
                            scope.launch {
                                val chosen = NativeFileDialog.saveFile(
                                    str("yearly_playback_save_image"),
                                    "SoundCloud_Playback_${summary.year}.png",
                                    "png",
                                )
                                if (chosen != null) {
                                    val targetFile = if (chosen.name.endsWith(".png", ignoreCase = true)) chosen
                                    else File(chosen.parentFile, "${chosen.name}.png")
                                    withContext(Dispatchers.IO) { targetFile.writeBytes(bytes) }
                                    Toaster.show(str("share_card_saved", targetFile.name))
                                }
                                busy = false
                            }
                        },
                        enabled = renderedPng != null && !busy,
                        shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                        modifier = Modifier.weight(1f).pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("yearly_playback_save_image"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = {
                            val bytes = renderedPng ?: return@Button
                            AppClipboard.setPng(bytes)
                            Toaster.show(str("artist_share_image_copied"))
                        },
                        enabled = renderedPng != null && !busy,
                        shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                        modifier = Modifier.weight(1f).pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("yearly_playback_copy_image"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = {
                        AppClipboard.setText(summary.shareUrl)
                        Toaster.confirm(str("yearly_playback_link_copied"))
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("yearly_playback_copy_link"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) {
                Text(str("btn_close"))
            }
        },
    )
}

internal fun renderWrappedStorySlidePng(
    block: Block,
    year: Int,
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    scheme: ColorScheme,
): ByteArray? = runCatching {
    val palette = slidePaletteFor(block, block.index, scheme)
    val densityScale = 2f
    val widthDp = 360f
    val heightDp = 640f
    val widthPx = (widthDp * densityScale).toInt()
    val heightPx = (heightDp * densityScale).toInt()

    val scene = ImageComposeScene(
        width = widthPx,
        height = heightPx,
        density = Density(densityScale),
    ) {
        MaterialTheme(colorScheme = scheme) {
            Surface(
                modifier = Modifier.size(widthDp.dp, heightDp.dp),
                color = palette.container,
                contentColor = palette.onContainer,
            ) {
                Box(Modifier.fillMaxSize()) {
                    WrappedMorphingBackdrop(
                        targetPolygon = slidePolygonFor(block, block.index),
                        accentColor = palette.accent,
                    )
                    WrappedDesktopSlideStage(
                        block = block,
                        year = year,
                        imageAssets = imageAssets,
                        likedPlaylistUrns = likedPlaylistUrns,
                        callbacks = WrappedSlideCallbacks(),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    try {
        scene.render(0L).close()
        scene.render(1_000_000_000L).use { skImage ->
            skImage.encodeToData(EncodedImageFormat.PNG)!!.use { data -> data.bytes }
        }
    } finally {
        scene.close()
    }
}.getOrNull()

private suspend fun fetchPosterBitmap(url: String?): ImageBitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val req = Request.Builder().url(url).build()
        com.alananasss.kittytune.data.network.RetrofitClient.getOkHttpClient()
            .newCall(req)
            .execute()
            .use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val bytes = resp.body.bytes()
                val img = SkiaImage.makeFromEncoded(bytes)
                img.toComposeImageBitmap()
            }
    }.getOrNull()
}

private suspend fun renderWrappedPosterPng(
    summary: WrappedPosterSummary,
    scheme: ColorScheme,
): ByteArray? = runCatching {
    val trackBmp = fetchPosterBitmap(summary.topTrackArtworkUrl)
    val artistBmp = fetchPosterBitmap(summary.topArtistImageUrl)
    val densityScale = 2.25f
    val widthDp = 420f
    val heightDp = 525f
    val widthPx = (widthDp * densityScale).toInt()
    val heightPx = (heightDp * densityScale).toInt()

    val scene = ImageComposeScene(
        width = widthPx,
        height = heightPx,
        density = Density(densityScale),
    ) {
        MaterialTheme(colorScheme = scheme) {
            WrappedPosterCanvas(
                summary = summary,
                topTrackBitmap = trackBmp,
                topArtistBitmap = artistBmp,
                modifier = Modifier.size(widthDp.dp, heightDp.dp),
            )
        }
    }
    try {
        scene.render(0L).close()
        scene.render(1_000_000_000L).use { skImage ->
            skImage.encodeToData(EncodedImageFormat.PNG)!!.use { data -> data.bytes }
        }
    } finally {
        scene.close()
    }
}.getOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WrappedPosterCanvas(
    summary: WrappedPosterSummary,
    topTrackBitmap: ImageBitmap?,
    topArtistBitmap: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
        modifier = modifier,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            scheme.primaryContainer.copy(alpha = 0.55f),
                            scheme.surfaceContainerLow,
                            scheme.tertiaryContainer.copy(alpha = 0.45f),
                        )
                    )
                )
                .padding(24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = str("yearly_playback_title").uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                        )
                        Text(
                            text = summary.year.toString(),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1).sp,
                        )
                        summary.username?.let { user ->
                            Text(
                                text = "@$user",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(MaterialShapes.Flower.toShape())
                                .background(scheme.secondaryContainer)
                                .border(2.dp, scheme.surfaceContainerLow, MaterialShapes.Flower.toShape()),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (topArtistBitmap != null) {
                                Image(
                                    bitmap = topArtistBitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Rounded.Person, null, tint = scheme.onSecondaryContainer)
                            }
                        }
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(MaterialShapes.Cookie12Sided.toShape())
                                .background(scheme.primaryContainer)
                                .border(2.dp, scheme.surfaceContainerLow, MaterialShapes.Cookie12Sided.toShape()),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (topTrackBitmap != null) {
                                Image(
                                    bitmap = topTrackBitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = scheme.onPrimaryContainer)
                            }
                        }
                    }
                }

                if (!summary.headlinePlays.isNullOrBlank() || !summary.headlineHours.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        summary.headlinePlays?.let { plays ->
                            PosterMetricTile(
                                label = str("yearly_playback_plays_label"),
                                value = plays,
                                container = scheme.primary,
                                content = scheme.onPrimary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        summary.headlineHours?.let { hrs ->
                            PosterMetricTile(
                                label = str("yearly_playback_hours_label"),
                                value = hrs,
                                container = scheme.secondaryContainer,
                                content = scheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (summary.topTracks.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceBright.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = str("yearly_playback_top_tracks_label"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary,
                                )
                                summary.topTracks.take(5).forEachIndexed { i, (t, _) ->
                                    Text(
                                        text = "${i + 1}. $t",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (summary.topArtists.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceBright.copy(alpha = 0.92f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    text = str("yearly_playback_top_artists_label"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.secondary,
                                )
                                summary.topArtists.take(5).forEachIndexed { i, (a, _) ->
                                    Text(
                                        text = "${i + 1}. $a",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if (summary.genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        summary.genres.take(4).forEach { g ->
                            Surface(
                                shape = CircleShape,
                                color = scheme.tertiaryContainer,
                                contentColor = scheme.onTertiaryContainer,
                            ) {
                                Text(
                                    text = g,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            text = str("app_name"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = summary.year.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterMetricTile(
    label: String,
    value: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.85f),
                maxLines = 1,
            )
        }
    }
}
