@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.main

import androidx.compose.material.icons.rounded.BarChart
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.ui.library.PlaylistRepost
import com.alananasss.kittytune.ui.library.canRepostPlaylist
import com.alananasss.kittytune.ui.library.isPlaylistReposted
import com.alananasss.kittytune.ui.player.hasSoundCloudComments
import com.alananasss.kittytune.ui.player.reportUrl
import com.alananasss.kittytune.data.playbackSource

import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.Slider
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.alananasss.kittytune.core.trackTextInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.onClick
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import com.alananasss.kittytune.core.EscapableAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.RadioEligibility
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * One tile of an options menu.
 *
 * [id] is the tile's identity for the arrangement stored in the preferences, so it is never shown and
 * never translated. It also replaced what the grid used to do, which was to recognise the tiles
 * needing a highlight by comparing their *labels* — a test against translated text, in a menu whose
 * labels change with state ("Repeat" becoming "Repeat one"). See [MenuTiles].
 *
 * @param tint overrides the default, for the tiles that are on rather than merely available.
 * @param iconContent drawn instead of [icon] where a tile needs more than one, which is the download
 *   tile and its progress ring.
 */
private data class MenuOptionItem(
    val id: String,
    val icon: ImageVector,
    val text: String,
    val tint: androidx.compose.ui.graphics.Color? = null,
    val iconContent: (@Composable (androidx.compose.ui.graphics.Color) -> Unit)? = null,
    val onClick: () -> Unit,
)

/** Spotify brand green, used for catalog badges and verified marks. */
private val SpotifyAccentGreen = androidx.compose.ui.graphics.Color(0xFF1DB954)

/**
 * Desktop replacements for the Android modal bottom sheets: track options menu,
 * add-to-playlist picker, repost dialog, comments sheet and sleep timer. Rendered once at the
 * root of MainScreen; each shows as a centered dialog card.
 */
@Composable
fun TrackOptionsOverlays(viewModel: PlayerViewModel) {
    if (viewModel.showMenuSheet) {
        BackHandler(onBack = { viewModel.showMenuSheet = false })
        com.alananasss.kittytune.ui.common.MenuAtPointer(onDismiss = { viewModel.showMenuSheet = false }) { close ->
            MenuSheetContent(viewModel, onRequestClose = close)
        }
    }
    if (viewModel.showTrackActionOfflineDialog) {
        val dismiss = { viewModel.showTrackActionOfflineDialog = false }
        EscapableAlertDialog(
            onDismissRequest = dismiss,
            title = { Text(str("lib_offline_mode")) },
            confirmButton = { TextButton(onClick = dismiss) { Text(str("btn_ok")) } },
        )
    }
    if (viewModel.showCommentsSheet) {
        BackHandler(onBack = { viewModel.showCommentsSheet = false })
        Dialog(onDismissRequest = { viewModel.showCommentsSheet = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(540.dp).heightIn(max = 640.dp),
            ) {
                CommentsSheetContent(viewModel)
            }
        }
    }
    if (viewModel.showConfirmEmailDialog) {
        EscapableAlertDialog(
            onDismissRequest = { viewModel.dismissConfirmEmailDialog() },
            title = { Text(str("confirm_primary_email_title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str("confirm_primary_email_body"))
                    viewModel.confirmEmailErrorMessage?.let { errorMsg ->
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resendConfirmationEmail() },
                    enabled = !viewModel.isResendingConfirmationEmail,
                ) {
                    if (viewModel.isResendingConfirmationEmail) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text(str("btn_resend_email_confirmation"))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissConfirmEmailDialog() },
                    enabled = !viewModel.isResendingConfirmationEmail,
                ) {
                    Text(str("btn_cancel"))
                }
            },
        )
    }
    if (viewModel.showDetailsSheet) {
        viewModel.selectedTrackForSheet?.let { track ->
            val dismiss = { viewModel.showDetailsSheet = false }
            EscapableAlertDialog(
                onDismissRequest = dismiss,
                title = { Text(track.title ?: str("untitled_track")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(track.displayArtist.ifBlank { str("unknown_artist") })
                        val duration = com.alananasss.kittytune.utils.makeTimeString(track.effectiveFullDurationMs ?: track.durationMs ?: 0L)
                        Text("${str("detail_duration")} · $duration")
                    }
                },
                confirmButton = { TextButton(onClick = dismiss) { Text(str("btn_ok")) } },
            )
        }
    }
    if (viewModel.showAddToPlaylistSheet) {
        BackHandler(onBack = { viewModel.showAddToPlaylistSheet = false })
        Dialog(onDismissRequest = { viewModel.showAddToPlaylistSheet = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(420.dp),
            ) {
                AddToPlaylistContent(viewModel)
            }
        }
    }
    if (viewModel.showPlaylistMenuSheet) {
        BackHandler(onBack = { viewModel.showPlaylistMenuSheet = false })
        Dialog(onDismissRequest = { viewModel.showPlaylistMenuSheet = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(420.dp),
            ) {
                PlaylistMenuSheetContent(viewModel)
            }
        }
    }
    if (viewModel.showSelectArtistDialog) {
        SelectArtistDialog(viewModel)
    }
    SleepTimerDialog(viewModel)
    TrackTrimDialog(viewModel)
}

/**
 * Shown when the user opens an artist from a track credited to several
 * Spotify artists (feat / duets): pick which artist profile to open.
 */
@Composable
private fun SelectArtistDialog(viewModel: PlayerViewModel) {
    // The artist list is authoritative: headers open the dialog without a track.
    val track = viewModel.selectedArtistDialogTrack
    val artistsList = (viewModel.selectArtistOptions.takeIf { it.isNotEmpty() }
        ?: track?.artists?.takeIf { it.isNotEmpty() }
        ?: listOfNotNull(
            track?.user?.let { u ->
                com.alananasss.kittytune.data.spotify.SpotifyArtistRef(
                    id = u.permalink ?: u.urn?.removePrefix("spotify:artist:") ?: "",
                    name = u.username ?: str("unknown_artist"),
                    avatarUrl = u.avatarUrl,
                    verified = u.verified
                )
            }
        )).distinctBy { it.id.ifBlank { it.name } }
    if (artistsList.isEmpty()) return

    EscapableAlertDialog(
        onDismissRequest = { viewModel.dismissSelectArtistDialog() },
        title = { Text(str("select_artist_title")) },
        text = {
            // A plain Column, not a lazy list: there are only ever a handful of credited
            // artists, and ScrollableLazyColumn fills its constraints — which is what made
            // this dialog claim 360dp of height and near-max width for two rows.
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 320.dp)
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                artistsList.forEach { artist ->
                    ArtistPickerRow(artist = artist, viewModel = viewModel)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { viewModel.dismissSelectArtistDialog() }, shapes = ButtonDefaults.shapes()) {
                Text(str("btn_cancel"))
            }
        }
    )
}

/**
 * One row of the artist picker. The artist refs come from track/album payloads, which
 * carry no images, so the avatar is fetched on demand (memoized in the repository) and
 * the silhouette only stays if there is genuinely nothing to show.
 */
@Composable
private fun ArtistPickerRow(
    artist: com.alananasss.kittytune.data.spotify.SpotifyArtistRef,
    viewModel: PlayerViewModel
) {
    val avatar by produceState(artist.avatarUrl, artist.id) {
        if (value.isNullOrBlank() && artist.id.isNotBlank()) {
            value = runCatching {
                com.alananasss.kittytune.data.spotify.SpotifyRepository.getArtistAvatar(artist.id)
            }.getOrNull()
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                com.alananasss.kittytune.ui.theme.animatePaletteColor(
                    selected = hovered,
                    selectedColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unselectedColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0f),
                    animationSpec = androidx.compose.animation.core.tween(120),
                    label = "artistRowHover",
                )
            )
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                viewModel.dismissSelectArtistDialog()
                viewModel.navigateToCreditedArtist(artist)
            }
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!avatar.isNullOrBlank()) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (artist.verified) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.Verified,
                contentDescription = null,
                tint = SpotifyAccentGreen,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private enum class TrackMenuPage { ACTIONS, LIVE_LISTEN }

@Composable
private fun MenuSheetContent(viewModel: PlayerViewModel, onRequestClose: () -> Unit) {
    val track = viewModel.trackForMenu ?: viewModel.uiCurrentTrack ?: return
    fun withInternet(action: () -> Unit) {
        if (com.alananasss.kittytune.utils.NetworkUtils.isInternetAvailable()) action()
        else viewModel.showTrackActionOfflineDialog = true
    }
    var activePage by remember(track.id) { mutableStateOf(TrackMenuPage.ACTIONS) }
    val downloadProgress by DownloadManager.downloadProgress.collectAsState()
    val storageTrigger by DownloadManager.storageTrigger.collectAsState()
    val likedTracks by com.alananasss.kittytune.data.LikeRepository.likedTracks.collectAsState()
    val isTrackLiked = remember(track.id, likedTracks) { com.alananasss.kittytune.data.LikeRepository.isTrackLiked(track.id) }
    val isLocalFile = track.source == "local" || (track.id < 0 && track.source != "youtube")
    val isSpotify = viewModel.isSpotifyTrack(track)

    val isReposted = viewModel.isTrackReposted(track.id) || track.userReposted
    if (track.userReposted) {
        com.alananasss.kittytune.data.RepostRepository.syncLocalState(track.id, true)
    }
    var showRepostDialog by remember { mutableStateOf(false) }
    var showOwnRepost by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val isDownloaded by produceState(initialValue = false, track.id, storageTrigger) {
        val localTrack = DownloadManager.getLocalTrack(track.id)
        value = localTrack?.localAudioPath?.isNotEmpty() == true
    }

    if (showDeleteDialog) {
        EscapableAlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(if (isLocalFile) str("menu_remove_local_q") else str("menu_remove_download_q")) },
            text = { Text(if (isLocalFile) str("menu_remove_local_body") else str("menu_remove_download_body")) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = { DownloadManager.deleteTrack(track.id); showDeleteDialog = false; viewModel.showMenuSheet = false }) {
                    Text(str("btn_delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { showDeleteDialog = false }) { Text(str("btn_cancel")) } }
        )
    }

    if (showRepostDialog) {
        RepostDialog(
            onDismiss = { showRepostDialog = false },
            onConfirm = { caption -> viewModel.repostTrack(track, caption); showRepostDialog = false; viewModel.showMenuSheet = false }
        )
    }

    if (showOwnRepost) {
        val captions by com.alananasss.kittytune.data.RepostRepository.repostCaptions.collectAsState()
        OwnRepostDialog(
            current = captions[track.id].orEmpty(),
            onDismiss = { showOwnRepost = false },
            onSave = { com.alananasss.kittytune.data.RepostRepository.editRepostCaption(track.id, it); showOwnRepost = false; viewModel.showMenuSheet = false },
            onRemove = { viewModel.deleteRepost(track.id); showOwnRepost = false; viewModel.showMenuSheet = false },
        )
    }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = {
            val forward = targetState == TrackMenuPage.LIVE_LISTEN
            val direction = if (forward) 1 else -1
            (slideInHorizontally(tween(220)) { width -> direction * width / 4 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(tween(180)) { width -> -direction * width / 4 } + fadeOut(tween(120)))
        },
        label = "trackMenuPage",
    ) { page ->
        if (page == TrackMenuPage.LIVE_LISTEN) {
            com.alananasss.kittytune.ui.together.LiveListenContent(
                playerViewModel = viewModel,
                onOpenRoom = { code ->
                    viewModel.showMenuSheet = false
                    viewModel.isLyricsFullScreen = false
                    viewModel.navigateToPlaylistId = "together:$code"
                },
                onDismissRequest = onRequestClose,
                onBack = { activePage = TrackMenuPage.ACTIONS },
                modifier = Modifier.fillMaxWidth().padding(20.dp),
            )
            return@AnimatedContent
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 20.dp).padding(horizontal = 4.dp)) {
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title ?: str("untitled_track"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.alananasss.kittytune.ui.common.ArtistLinkText(
                            track = track,
                            onArtistClick = { selectedTrack, artist ->
                                withInternet { viewModel.navigateToTrackArtist(selectedTrack, artist) }
                            }
                        )
                        if (track.user?.verified == true) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            val activeColor = MaterialTheme.colorScheme.primary

            val gridItems = mutableListOf<MenuOptionItem>().apply {
                if (!isLocalFile) {
                    add(
                        MenuOptionItem(
                            id = "like",
                            icon = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            text = if (isTrackLiked) str("action_unlike") else str("player_like_action"),
                            tint = activeColor.takeIf { isTrackLiked },
                        ) {
                            viewModel.toggleTrackLike(track)
                        }
                    )
                }
                if ((!viewModel.isMenuContextFromPlayer || viewModel.menuContextQueueIndex != null) &&
                    viewModel.menuContextQueueIndex != viewModel.uiCurrentQueueIndex) {
                    add(MenuOptionItem("play_next", Icons.AutoMirrored.Rounded.PlaylistPlay, str("menu_play_next")) { viewModel.playMenuTrackNext() })
                    add(MenuOptionItem("add_queue", Icons.AutoMirrored.Rounded.QueueMusic, str("menu_add_queue")) { viewModel.addToQueue(listOf(track)); viewModel.showMenuSheet = false })
                }
                // In a shared playlist a song can go next for everyone, or be offered to the playlist itself.
                val togetherCode = com.alananasss.kittytune.data.together.Together.active.collectAsState().value
                if (viewModel.isMenuContextFromPlayer) {
                    add(MenuOptionItem(
                        id = "together_live",
                        icon = Icons.Rounded.Podcasts,
                        text = str("together_live_title"),
                        tint = activeColor.takeIf { togetherCode != null },
                    ) {
                        activePage = TrackMenuPage.LIVE_LISTEN
                    })
                }
                if (togetherCode != null) {
                    val shared = com.alananasss.kittytune.data.together.SharedTrack.of(track)
                    if (!shared.isLocalOnly) {
                        add(MenuOptionItem("together_next", Icons.Rounded.Groups, str("together_propose_session")) {
                            com.alananasss.kittytune.data.together.Together.playNext(shared, togetherCode)
                            viewModel.showMenuSheet = false
                        })
                        add(MenuOptionItem("together_suggest", Icons.Rounded.Groups, str("together_suggest")) {
                            com.alananasss.kittytune.data.together.Together.suggest(togetherCode, shared)
                            viewModel.showMenuSheet = false
                        })
                    }
                }
                if (track.source != "youtube" && !isSpotify && !isLocalFile) {
                    if (isReposted) {
                        add(
                            MenuOptionItem("repost", Icons.Rounded.Repeat, str("menu_reposted"), tint = activeColor) {
                                withInternet { showOwnRepost = true }
                            }
                        )
                    } else {
                        add(MenuOptionItem("repost", Icons.Rounded.Repeat, str("menu_repost")) {
                            withInternet { showRepostDialog = true }
                        })
                    }
                }
                if (track.source != "youtube" && !isSpotify) {
                    add(MenuOptionItem("details", Icons.Rounded.Info, str("menu_details")) {
                        viewModel.openTrackDetails(track)
                    })
                }
                add(MenuOptionItem("add_playlist", Icons.Rounded.Add, str("menu_add_playlist")) { viewModel.startAddToPlaylist(track) })

                // Catalog tracks carry their album id: jump straight to it.
                val albumId = track.publisherMetadata?.albumId?.takeIf { it.isNotBlank() }
                if (!isLocalFile && albumId != null && (isSpotify || albumId.length == 22)) {
                    add(MenuOptionItem("go_album", Icons.Rounded.Album, str("menu_go_album")) {
                        withInternet {
                            viewModel.showMenuSheet = false
                            viewModel.navigateToAlbum(albumId)
                        }
                    })
                }
                if (track.source != "youtube" && !isLocalFile) {
                    val isOwnTrack = track.user?.id != null && track.user?.id == viewModel.currentUserId && track.id > 0
                    if (isOwnTrack) {
                        add(MenuOptionItem("edit_track", Icons.Rounded.Edit, str("menu_edit_track")) {
                            withInternet {
                                viewModel.showMenuSheet = false
                                viewModel.navigateToEditTrack(track.id)
                            }
                        })
                        add(MenuOptionItem("track_insights", Icons.Rounded.BarChart, str("menu_track_insights")) {
                            withInternet { viewModel.navigateToTrackInsights(track) }
                        })
                    }
                }
                if (!isLocalFile) {
                    if (RadioEligibility.canStartRadio(track)) {
                        add(MenuOptionItem("track_radio", Icons.Rounded.Radio, str("menu_track_radio")) {
                            withInternet {
                                if (RadioEligibility.radioKind(track) == RadioEligibility.Kind.YOUTUBE) {
                                    viewModel.startYoutubeRadio(track)
                                } else {
                                    viewModel.startRadioFromTrack(track)
                                }
                            }
                        })
                    }
                    add(MenuOptionItem("share", Icons.Outlined.Link, str("cover_copy_link")) { viewModel.shareTrack(track) })
                    // In a direct message, to someone one talks to or anyone found with @ (not in guest mode).
                    val trackLink = track.permalinkUrl?.takeIf { it.contains("soundcloud.com") }
                    if (trackLink != null && com.alananasss.kittytune.data.messages.messagingAvailable(viewModel.currentUserId)) {
                        add(MenuOptionItem("send_message", Icons.AutoMirrored.Rounded.Send, str("messages_send_in_message")) {
                            viewModel.showMenuSheet = false
                            com.alananasss.kittytune.ui.messages.MessageShare.open(
                                com.alananasss.kittytune.ui.messages.ShareInMessage(
                                    track.title.orEmpty(), track.user?.username, track.fullResArtwork, trackLink,
                                    shareable = com.alananasss.kittytune.ui.share.CopyLink.shareableOf(track),
                                )
                            )
                        })
                    }
                    add(MenuOptionItem("share_card", Icons.Outlined.PhotoLibrary, str("share_card_title")) { viewModel.openShareCard(track) })
                }
                if (track.hasSoundCloudComments() && viewModel.currentUserId != 0L && track.user?.id != viewModel.currentUserId) {
                    add(MenuOptionItem("report", Icons.Rounded.Flag, str("menu_report")) {
                        openUrl(reportUrl(viewModel.currentUserId, "soundcloud:tracks:${track.id}", track.secretToken))
                        viewModel.showMenuSheet = false
                    })
                }
                // Content filtering (issue #41): hide track / hide artist.
                run {
                    val blockedTrackIds by com.alananasss.kittytune.data.BlockManager.blockedTrackIdsFlow.collectAsState()
                    val blockedArtistIds by com.alananasss.kittytune.data.BlockManager.blockedArtistIdsFlow.collectAsState()
                    val isTrackBlocked = track.id in blockedTrackIds
                    val menuArtistId = track.user?.id
                    val menuArtistName = track.user?.username
                    val isArtistBlocked = menuArtistId != null && menuArtistId in blockedArtistIds
                    add(
                        MenuOptionItem(
                            id = "block_track",
                            icon = if (isTrackBlocked) Icons.Outlined.VisibilityOff else Icons.Rounded.VisibilityOff,
                            text = if (isTrackBlocked) str("menu_unblock_track") else str("menu_block_track"),
                        ) {
                            if (isTrackBlocked) {
                                com.alananasss.kittytune.data.BlockManager.unblockTrack(track.id)
                            } else {
                                com.alananasss.kittytune.data.BlockManager.blockTrack(
                                    track,
                                    currentlyPlayingId = viewModel.currentTrack?.id,
                                )
                            }
                            viewModel.showMenuSheet = false
                        }
                    )
                    if (menuArtistId != null && menuArtistId != 0L && !menuArtistName.isNullOrBlank()) {
                        add(
                            MenuOptionItem(
                                id = "block_artist",
                                icon = if (isArtistBlocked) Icons.Rounded.Person else Icons.Rounded.PersonOff,
                                text = if (isArtistBlocked) str("menu_unblock_artist") else str("menu_block_artist"),
                            ) {
                                if (isArtistBlocked) {
                                    com.alananasss.kittytune.data.BlockManager.unblockArtist(menuArtistId)
                                } else {
                                    com.alananasss.kittytune.data.BlockManager.blockArtist(
                                        artistId = menuArtistId,
                                        artistName = menuArtistName,
                                        avatarUrl = track.user?.avatarUrl,
                                        source = track.source ?: "soundcloud",
                                        currentlyPlayingTrack = viewModel.currentTrack,
                                    )
                                }
                                viewModel.showMenuSheet = false
                            }
                        )
                    }
                }
                if (viewModel.menuContextPlaylistId != null) {
                    add(MenuOptionItem("remove_from_playlist", Icons.Outlined.Delete, str("menu_remove")) { viewModel.removeFromContextPlaylist(viewModel.menuContextPlaylistId!!, track) })
                }
                add(MenuOptionItem("alarm", Icons.Rounded.Alarm, str("alarm_wake_up_with")) {
                    viewModel.showMenuSheet = false
                    com.alananasss.kittytune.data.alarm.AlarmCenter.draftSource.value =
                        com.alananasss.kittytune.ui.alarm.AlarmLibrary.source(track)
                    viewModel.navigateToPlaylistId = "alarms"
                })
                if (viewModel.isMenuContextFromPlayer) {
                    add(
                        MenuOptionItem(
                            id = "sleep_timer",
                            icon = Icons.Rounded.Bedtime,
                            text = if (viewModel.isSleepTimerActive) viewModel.formatSleepTimerRemaining()
                            else str("sleep_timer_title"),
                            tint = activeColor.takeIf { viewModel.isSleepTimerActive },
                        ) { viewModel.showSleepTimerDialog = true }
                    )
                    // Only for the track that is playing: the editor's whole method is "listen, mark here", so
                    // it needs a playhead to mark from (issue #33).
                    add(MenuOptionItem("trim", Icons.Rounded.ContentCut, str("trim_title")) {
                        viewModel.showMenuSheet = false
                        viewModel.showTrimDialog = true
                    })
                }
                if (!isLocalFile) {
                    val trackId = track.id
                    val isDownloading = DownloadManager.isTrackDownloading(trackId)
                    val downloadProgressVal = downloadProgress[trackId]
                    add(
                        MenuOptionItem(
                            id = "download",
                            icon = if (isDownloaded) Icons.Rounded.Delete else Icons.Rounded.Download,
                            text = when {
                                isDownloaded -> str("btn_delete")
                                isDownloading -> "${downloadProgressVal ?: 0}%"
                                else -> str("btn_download")
                            },
                            tint = MaterialTheme.colorScheme.error.takeIf { isDownloaded },
                            iconContent = { tint ->
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(26.dp)) {
                                    if (isDownloading) {
                                        val animatedProgress by animateFloatAsState(
                                            targetValue = (downloadProgressVal ?: 0) / 100f,
                                            label = "progress",
                                        )
                                        CircularWavyProgressIndicator(
                                            progress = { animatedProgress },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Icon(Icons.Outlined.Cancel, null, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(
                                            if (isDownloaded) Icons.Rounded.Delete else Icons.Rounded.Download,
                                            null,
                                            modifier = Modifier.size(26.dp),
                                            tint = tint,
                                        )
                                    }
                                }
                            },
                        ) {
                            if (isDownloaded) showDeleteDialog = true
                            else if (isDownloading) DownloadManager.cancelDownload(trackId)
                            else viewModel.downloadTrack(track)
                        }
                    )
                }
            }

            MenuTileGrid(menu = PlayerPreferences.MENU_TRACK, items = gridItems)
        }
    }
}

@Composable
private fun AddToPlaylistContent(viewModel: PlayerViewModel) {
    val singleTrack = viewModel.trackForMenu
    val bulkTracks = viewModel.tracksToAddInBulk
    if (singleTrack == null && bulkTracks == null) return
    var showCreateInput by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var holding by remember(singleTrack?.id) { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(singleTrack?.id) {
        com.alananasss.kittytune.data.DownloadManager.trackPutBack.collect { if (it.track.id == singleTrack?.id) holding = holding + it.playlistId }
    }
    LaunchedEffect(singleTrack?.id, viewModel.userPlaylists) {
        if (singleTrack != null && bulkTracks == null) {
            holding = DownloadManager.playlistsHolding(singleTrack.id, viewModel.userPlaylists.map { it.id })
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
        Text(
            if (bulkTracks != null) pluralStr("add_to_playlist_title_multi", bulkTracks.size) else str("add_to_playlist_title_single"),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 16.dp)
        )
        if (showCreateInput) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(str("lib_create_playlist_hint")) },
                    modifier = Modifier.weight(1f).trackTextInput(),
                    singleLine = true
                )
                Spacer(Modifier.width(8.dp))
                Button(shapes = ButtonDefaults.shapes(), onClick = {
                    if (newName.isNotBlank()) {
                        if (bulkTracks != null) viewModel.createAndAddTracksToPlaylist(newName, bulkTracks)
                        else if (singleTrack != null) viewModel.createAndAddToPlaylist(newName, singleTrack)
                    }
                }) { Text(str("btn_ok")) }
            }
            Spacer(Modifier.height(16.dp))
        } else {
            Surface(
                onClick = { showCreateInput = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        str("add_to_playlist_new"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            itemsIndexed(items = viewModel.userPlaylists) { _, playlist ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        if (bulkTracks != null) viewModel.addTracksToPlaylist(playlist.id, bulkTracks, playlist.title)
                        else if (singleTrack != null) viewModel.addToPlaylist(playlist.id, singleTrack, playlist.title)
                    }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = playlist.localCoverPath ?: playlist.artworkUrl.ifEmpty { null },
                        contentDescription = null,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playlist.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                        Text(
                            pluralStr("playlist_num_tracks", playlist.trackCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (bulkTracks == null && singleTrack != null && playlist.id in holding) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = str("playlist_already_added"),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                            viewModel.removeFromPlaylist(playlist.id, singleTrack)
                            holding = holding - playlist.id
                        }) { Text(str("menu_remove")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepostCaptionField(caption: String, onChange: (String) -> Unit) {
    val maxChars = 140
    OutlinedTextField(
        value = caption,
        onValueChange = { if (it.length <= maxChars || it.length < caption.length) onChange(it) },
        placeholder = { Text(str("dialog_repost_caption_hint")) },
        modifier = Modifier.fillMaxWidth().trackTextInput(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        trailingIcon = {
            Text(
                text = "${caption.length}/$maxChars",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    )
}

/** One's own repost: its words can be changed, or the repost taken back. */
@Composable
internal fun OwnRepostDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit, onRemove: () -> Unit) {
    var caption by remember(current) { mutableStateOf(current) }
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("repost_caption_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RepostCaptionField(caption) { caption = it }
                TextButton(
                    onClick = onRemove,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(str("repost_remove")) }
            }
        },
        confirmButton = { Button(onClick = { onSave(caption) }, shapes = ButtonDefaults.shapes(), enabled = caption.trim() != current.trim()) { Text(str("btn_save")) } },
        dismissButton = { TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(str("btn_cancel")) } },
    )
}

@Composable
internal fun RepostDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var caption by remember { mutableStateOf("") }
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("dialog_repost_title")) },
        text = {
            Column {
                RepostCaptionField(caption) { caption = it }
            }
        },
        confirmButton = { Button(shapes = ButtonDefaults.shapes(), onClick = { onConfirm(caption) }) { Text(str("dialog_repost_confirm")) } },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_cancel")) } }
    )
}

@Composable
private fun SleepTimerDialog(viewModel: PlayerViewModel) {
    if (!viewModel.showSleepTimerDialog) return

    // Preset steps in minutes — slider snaps to these values
    val steps = remember { listOf(5, 10, 15, 20, 30, 45, 60, 90, 120) }
    var selectedIndex by remember { mutableStateOf(steps.indexOf(30).coerceAtLeast(0)) }
    val selectedMinutes = steps[selectedIndex]

    val stopTimeText = remember(selectedMinutes) {
        val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.MINUTE, selectedMinutes) }
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(cal.time)
    }

    EscapableAlertDialog(
        onDismissRequest = { viewModel.showSleepTimerDialog = false },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(
                Icons.Rounded.Bedtime, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text(str("sleep_timer_title")) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {

                // Active timer: show remaining time + cancel
                if (viewModel.isSleepTimerActive) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = viewModel.formatSleepTimerRemaining(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(8.dp))
                            TextButton(shapes = ButtonDefaults.shapes(),
                                onClick = {
                                    viewModel.cancelSleepTimer()
                                    viewModel.showSleepTimerDialog = false
                                }
                            ) {
                                Text(str("sleep_timer_cancel"), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }

                // Large minute display
                Text(
                    text = str("sleep_timer_slider_minutes", selectedMinutes),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = str("sleep_timer_stop_at", stopTimeText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(20.dp))

                // Discrete slider — one step per preset
                Slider(
                    value = selectedIndex.toFloat(),
                    onValueChange = { selectedIndex = it.toInt().coerceIn(steps.indices) },
                    valueRange = 0f..(steps.lastIndex.toFloat()),
                    steps = steps.size - 2, // internal steps count = total ticks - 2 (endpoints excluded)
                )

                Spacer(Modifier.height(12.dp))

                // Quick-select chips row
                val chipsState = androidx.compose.foundation.lazy.rememberLazyListState()
                com.alananasss.kittytune.ui.common.ScrollableLazyRow(
                    state = chipsState,
                    showsArrows = false,
                    fadeLength = 20.dp,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                ) {
                    items(steps) { min ->
                        val idx = steps.indexOf(min)
                        val isSelected = idx == selectedIndex
                        androidx.compose.material3.FilterChip(
                            selected = isSelected,
                            onClick = { selectedIndex = idx },
                            label = { Text("${min}m", style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // End of track option
                TextButton(shapes = ButtonDefaults.shapes(),
                    onClick = {
                        viewModel.startSleepTimerEndOfTrack()
                        viewModel.showSleepTimerDialog = false
                    }
                ) { Text(str("sleep_timer_end_of_track")) }
            }
        },
        confirmButton = {
            Button(shapes = ButtonDefaults.shapes(),
                onClick = {
                    viewModel.startSleepTimer(selectedMinutes * 60_000L)
                    viewModel.showSleepTimerDialog = false
                }
            ) { Text(str("btn_ok")) }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = { viewModel.showSleepTimerDialog = false }) {
                Text(str("btn_cancel"))
            }
        }
    )
}

// ---------------------------------------------------------------------------
// Playlist context menu (right-click on a playlist card) — desktop version of
// the Android PlaylistOptionsSheet.
// ---------------------------------------------------------------------------

@Composable
private fun PlaylistMenuSheetContent(viewModel: PlayerViewModel) {
    val playlist = viewModel.playlistForMenu ?: return
    val togetherCode by com.alananasss.kittytune.data.together.Together.active.collectAsState()
    val isLocal = playlist.id < 0
    val permalink = playlist.permalinkUrl ?: ""
    val isStation = permalink.contains("artist-stations") || permalink.contains("track-stations")
    // Someone else's playlist on SoundCloud: the only kind that can be reposted or reported.
    val canRepost = canRepostPlaylist(playlist, viewModel.currentUserId) && !isStation
    val isReposted = canRepost && isPlaylistReposted(playlist.id)

    var showRemoveDownloadDialog by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }

    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val storageTrigger by DownloadManager.storageTrigger.collectAsState()

    // Cards usually carry stub tracks (or none), so the full list has to be fetched. What changed is
    // when that fetch is allowed to hold anything up (issue #33).
    //
    // "If I right-click on the mixes in the main channel, it takes a couple of seconds to load, and
    // this doesn't happen anywhere except the main channel." Only there because only there do the
    // cards carry stubs: a library playlist comes from SQLite or is already hydrated, so its menu
    // opens instantly. Every tile that needs the list was gated on having it, so for those two
    // seconds the menu was three tiles and a spinner, and then it reflowed into nine.
    //
    // The tiles are drawn immediately now and a click waits instead, which is the right place for the
    // wait: by the time anybody has read the menu and aimed at a tile, the fetch has almost always
    // landed, and when it has not, waiting after a deliberate click is what every other button in the
    // app already does.
    val scope = rememberCoroutineScope()
    val tracksReady = remember(playlist.id) {
        kotlinx.coroutines.CompletableDeferred<List<com.alananasss.kittytune.domain.Track>>()
    }
    LaunchedEffect(playlist.id) {
        val fetched = try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadPlaylistTracksForMenu(playlist) }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
        tracksReady.complete(fetched)
    }
    val loadedTracks by produceState<List<com.alananasss.kittytune.domain.Track>?>(initialValue = null, playlist.id) {
        value = tracksReady.await()
    }
    val tracks = loadedTracks ?: emptyList()
    val isLoadingTracks = loadedTracks == null

    /**
     * Whether to offer the tiles that act on the track list.
     *
     * True while the answer is unknown, because it is almost always yes and guessing wrong costs a
     * click that does nothing rather than two seconds of everyone's time. A playlist that turns out to
     * be genuinely empty takes them away, which is a reflow — in the one case where it is deserved.
     */
    val offerTrackActions = isLoadingTracks || tracks.isNotEmpty()

    /**
     * Set only while a click is genuinely waiting for the track list.
     *
     * The menu used to spin the whole time the fetch was in flight, which made sense when the fetch
     * was the reason there was nothing to look at. Now that the tiles are drawn immediately, an
     * indicator for work nobody is waiting on is just something moving in the corner of the eye
     * (issue #33). It appears only in the case it was ever for: a tile pressed before the list landed.
     */
    var waitingOnClick by remember(playlist.id) { mutableStateOf(false) }

    /** Runs [action] once the list is in, so a tile can be pressed before the fetch has landed. */
    fun withTracks(action: (List<com.alananasss.kittytune.domain.Track>) -> Unit) {
        val already = loadedTracks
        if (already != null) {
            if (already.isNotEmpty()) action(already)
            return
        }
        waitingOnClick = true
        scope.launch {
            val fetched = tracksReady.await()
            waitingOnClick = false
            if (fetched.isNotEmpty()) action(fetched)
        }
    }

    val isFullyDownloaded = remember(tracks, downloadedIds, storageTrigger) {
        tracks.isNotEmpty() && tracks.all { it.id < 0 || downloadedIds.contains(it.id) }
    }
    val isPlaylistDownloading = DownloadManager.isPlaylistDownloading(playlist.id)
    val shareUrl = if (!isLocal) permalink.ifEmpty { "https://soundcloud.com/playlists/${playlist.id}" } else ""

    if (showRemoveDownloadDialog) {
        EscapableAlertDialog(
            onDismissRequest = { showRemoveDownloadDialog = false },
            title = { Text(str("dialog_remove_download_title")) },
            text = { Text(str("dialog_remove_download_msg")) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    DownloadManager.removePlaylistDownloads(playlist.id)
                    showRemoveDownloadDialog = false
                    viewModel.showPlaylistMenuSheet = false
                }) { Text(str("btn_delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { showRemoveDownloadDialog = false }) { Text(str("btn_cancel")) } }
        )
    }

    if (showDetailsSheet) {
        BackHandler(onBack = { showDetailsSheet = false })
        Dialog(onDismissRequest = { showDetailsSheet = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(620.dp).heightIn(max = 680.dp),
            ) {
                com.alananasss.kittytune.ui.library.PlaylistDetailsSheet(
                    playlistId = playlist.id.toString(),
                    onDismiss = { showDetailsSheet = false },
                    onViewAll = { tabIndex ->
                        showDetailsSheet = false
                        viewModel.showPlaylistMenuSheet = false
                        viewModel.navigateToPlaylistId = "playlist_fans/${playlist.id}?tab=$tabIndex"
                    },
                    onNavigate = { id ->
                        showDetailsSheet = false
                        viewModel.showPlaylistMenuSheet = false
                        viewModel.navigateToPlaylistId = id
                    },
                    onMentionClick = { username ->
                        showDetailsSheet = false
                        viewModel.showPlaylistMenuSheet = false
                        viewModel.resolveAndNavigateToArtist(username)
                    },
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 20.dp).padding(horizontal = 4.dp)) {
            AsyncImage(
                model = playlist.fullResArtwork,
                contentDescription = null,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = playlist.title ?: str("generic_title"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleParts = mutableListOf<String>()
                playlist.user?.username?.let { subtitleParts.add(it) }
                val count = if (tracks.isNotEmpty()) tracks.size else (playlist.trackCount ?: 0)
                if (count > 0) subtitleParts.add(pluralStr("playlist_num_tracks", count))
                Text(
                    text = subtitleParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // In the header, where it cannot move the grid, and only while a click is waiting.
            if (waitingOnClick) {
                Spacer(Modifier.width(12.dp))
                CircularWavyProgressIndicator(modifier = Modifier.size(18.dp))
            }
        }

        val gridItems = mutableListOf<MenuOptionItem>().apply {
            if (offerTrackActions) {
                add(MenuOptionItem("play", Icons.Rounded.PlayArrow, str("btn_play")) {
                    withTracks { viewModel.playPlaylist(it, 0); viewModel.showPlaylistMenuSheet = false }
                })
                add(MenuOptionItem("shuffle", Icons.Rounded.Shuffle, str("btn_shuffle")) {
                    withTracks { viewModel.playPlaylistShuffled(it); viewModel.showPlaylistMenuSheet = false }
                })
                add(MenuOptionItem("play_next", Icons.AutoMirrored.Rounded.PlaylistPlay, str("menu_play_next")) {
                    withTracks { viewModel.insertNext(it); viewModel.showPlaylistMenuSheet = false }
                })
                add(MenuOptionItem("add_queue", Icons.AutoMirrored.Rounded.QueueMusic, str("menu_add_queue")) {
                    withTracks { viewModel.addToQueue(it); viewModel.showPlaylistMenuSheet = false }
                })
                togetherCode?.let { code ->
                    add(MenuOptionItem("together_next", Icons.Rounded.Groups, str("together_propose_playlist")) {
                        withTracks {
                            com.alananasss.kittytune.data.together.Together.proposePlaylist(code, it)
                            viewModel.showPlaylistMenuSheet = false
                        }
                    })
                }
                add(MenuOptionItem("add_playlist", Icons.Rounded.Add, str("menu_add_playlist")) {
                    withTracks {
                        viewModel.showPlaylistMenuSheet = false
                        viewModel.prepareBulkAdd(it)
                    }
                })
            }
            if (!isLocal && playlist.id > 0 && !isStation) {
                add(MenuOptionItem("details", Icons.Rounded.Info, str("menu_playlist_details")) { showDetailsSheet = true })
            }
            playlist.user?.id?.takeIf { it > 0 }?.let { ownerId ->
                add(MenuOptionItem("go_artist", Icons.Rounded.Person, str("menu_go_artist")) {
                    viewModel.showPlaylistMenuSheet = false
                    viewModel.navigateToPlaylistId = "profile:$ownerId"
                })
            }
            if (shareUrl.isNotEmpty()) {
                add(MenuOptionItem("share", Icons.Outlined.Link, str("cover_copy_link")) { viewModel.sharePlaylist(playlist) })
                val playlistLink = playlist.permalinkUrl?.takeIf { it.contains("soundcloud.com") }
                if (playlistLink != null && com.alananasss.kittytune.data.messages.messagingAvailable(viewModel.currentUserId)) {
                    add(MenuOptionItem("send_message", Icons.AutoMirrored.Rounded.Send, str("messages_send_in_message")) {
                        viewModel.showPlaylistMenuSheet = false
                        com.alananasss.kittytune.ui.messages.MessageShare.open(
                            com.alananasss.kittytune.ui.messages.ShareInMessage(
                                playlist.title.orEmpty(), playlist.user?.username,
                                playlist.usableArtwork ?: playlist.artworkUrl?.replace("large", "t500x500"), playlistLink,
                                shareable = com.alananasss.kittytune.ui.share.CopyLink.shareableOf(playlist),
                            )
                        )
                    })
                }
            }
            if (canRepost) {
                add(MenuOptionItem("repost", Icons.Rounded.Repeat, str(if (isReposted) "menu_reposted" else "menu_repost"), tint = MaterialTheme.colorScheme.primary.takeIf { isReposted }) {
                    viewModel.showPlaylistMenuSheet = false
                    PlaylistRepost.ask(playlist.id, isReposted)
                })
                add(MenuOptionItem("report", Icons.Rounded.Flag, str("menu_report")) {
                    viewModel.showPlaylistMenuSheet = false
                    openUrl(reportUrl(viewModel.currentUserId, "soundcloud:playlists:${playlist.id}", com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.getForId(playlist.id)))
                })
            }
            if (!isLocal && offerTrackActions && !isStation) {
                add(
                    MenuOptionItem(
                        id = "download",
                        icon = if (isFullyDownloaded) Icons.Rounded.Delete else if (isPlaylistDownloading) Icons.Rounded.Close else Icons.Rounded.Download,
                        text = when {
                            isFullyDownloaded -> str("btn_delete")
                            isPlaylistDownloading -> str("playlist_menu_cancel_download")
                            else -> str("btn_download")
                        },
                        tint = MaterialTheme.colorScheme.error.takeIf { isFullyDownloaded },
                    ) {
                        if (isFullyDownloaded) {
                            showRemoveDownloadDialog = true
                        } else if (isPlaylistDownloading) {
                            DownloadManager.cancelBatch(playlist.id)
                            viewModel.showPlaylistMenuSheet = false
                        } else {
                            withTracks {
                                com.alananasss.kittytune.ui.library.DownloadPrompt.ask(playlist, it)
                                viewModel.showPlaylistMenuSheet = false
                            }
                        }
                    }
                )
            }
        }

        MenuTileGrid(menu = PlayerPreferences.MENU_PLAYLIST, items = gridItems)
    }
}

/**
 * Fetches the complete track list for the right-clicked playlist: local playlists
 * from SQLite, stations/system playlists/regular playlists from the API — with the
 * same stub-hydration as PlaylistDetailScreen.
 */
internal suspend fun loadPlaylistTracksForMenu(
    playlist: com.alananasss.kittytune.domain.Playlist,
): List<com.alananasss.kittytune.domain.Track> {
    val db = com.alananasss.kittytune.data.local.AppDatabase.downloadDao

    if (playlist.id < 0) {
        val addedAtMap = db.getAddedAtForPlaylist(playlist.id)
        return db.getTracksForPlaylistSync(playlist.id).map { local ->
            com.alananasss.kittytune.domain.Track(
                id = local.id,
                title = local.title,
                artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                durationMs = local.duration,
                user = com.alananasss.kittytune.domain.User(0, local.artist, null),
                likedAt = addedAtMap[local.id]?.takeIf { it > 0 },
                source = local.playbackSource,
                permalinkUrl = local.permalinkUrl,
            )
        }
    }

    val api = com.alananasss.kittytune.data.network.RetrofitClient.create()
    val permalink = playlist.permalinkUrl ?: ""

    // Spotify catalog playlists/albums resolve through the Pathfinder repository.
    if (permalink.contains("spotify") || playlist.urn?.startsWith("spotify:") == true) {
        val cleanId = playlist.permalink?.let { com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(it) }
            ?: com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(playlist.urn ?: permalink)
        if (cleanId.isBlank()) return emptyList()
        val spotifyTracks = if (playlist.isAlbum) {
            com.alananasss.kittytune.data.spotify.SpotifyRepository.getAlbum(cleanId)?.tracks
        } else {
            com.alananasss.kittytune.data.spotify.SpotifyRepository.getPlaylist(cleanId)?.tracks
        }
        return spotifyTracks?.map { it.toTrack() } ?: emptyList()
    }

    val stationId = permalink.substringAfterLast(":").toLongOrNull()
    com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.rememberFromPlaylist(playlist)
    val playlistObj = when {
        permalink.contains("artist-stations") && stationId != null ->
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.artistStationUrn(stationId)).playlist
        permalink.contains("track-stations") && stationId != null ->
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.trackStationUrn(stationId)).playlist
        playlist.urn?.startsWith("soundcloud:system-playlists") == true ->
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                .fetchPlaylistResult(api, playlist.urn!!).playlist
        else ->
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.playlistUrnForId(playlist.id), playlist.secretToken).playlist.let { com.alananasss.kittytune.data.DownloadManager.joinPlaylistParts(it) }
    }

    val rawTracks = playlistObj.tracks ?: emptyList()
    val incompleteIds = rawTracks.filter { it.title.isNullOrBlank() || it.user == null }.map { it.id }
    if (incompleteIds.isEmpty()) return rawTracks

    val fetchedMap = try {
        com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
            .fetchTracksByIds(api, incompleteIds)
            .associateBy { it.id }
    } catch (e: Exception) {
        e.printStackTrace()
        emptyMap()
    }
    return rawTracks.map { track ->
        if (track.title.isNullOrBlank() || track.user == null) fetchedMap[track.id] ?: track else track
    }
}

@Composable
private fun CommentsSheetContent(viewModel: PlayerViewModel) {
    val track = viewModel.selectedTrackForSheet ?: viewModel.trackForMenu ?: viewModel.uiCurrentTrack
    var newCommentText by remember { mutableStateOf("") }
    val isPosting = viewModel.isPostingComment

    LaunchedEffect(viewModel.replyingToComment) {
        if (viewModel.replyingToComment != null) {
            val username = viewModel.replyingToComment?.user?.username ?: ""
            if (username.isNotBlank() && !newCommentText.startsWith("@$username")) {
                newCommentText = com.alananasss.kittytune.data.network.sanitizeCommentInput("@$username ")
            }
        }
    }

    val organizedComments = remember(viewModel.commentsList.toList()) {
        com.alananasss.kittytune.ui.player.commentRoots(viewModel.commentsList)
    }
    val isGuest = viewModel.currentUserId == 0L || com.alananasss.kittytune.data.TokenManager.isGuestMode()

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                if (track != null) {
                    AsyncImage(
                        model = track.fullResArtwork,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop
                    )
                }
                Column {
                    Text(
                        text = str("menu_comments"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (track != null) {
                        Text(
                            text = track.title ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(shapes = IconButtonDefaults.shapes(), onClick = { viewModel.showCommentsSheet = false }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
            }
        }

        Spacer(Modifier.height(12.dp))

        // Sort Filter Header
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = str("menu_comments") + " (${track?.commentCount ?: organizedComments.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (viewModel.isCommentsLoading) {
                    CircularWavyProgressIndicator(modifier = Modifier.size(18.dp))
                }
            }

            com.alananasss.kittytune.ui.common.IconChoiceButton(
                options = viewModel.popularComments.sorts,
                selected = viewModel.commentSort,
                onSelect = viewModel::onCommentSortChanged,
                icon = { it.icon },
                label = { str(it.labelResId) },
                tooltip = { str("sorted_by", str(it.labelResId)) },
            )
            TrackReactionsRow(viewModel)
        }

        Spacer(Modifier.height(8.dp))

        // Comments Content List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (viewModel.isCommentsLoading && viewModel.commentsList.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            } else if (viewModel.commentsList.isEmpty()) {
                val emptyError = viewModel.commentsErrorMessage
                val emptyText = when {
                    track?.commentable == false -> str("comments_disabled")
                    emptyError != null -> emptyError
                    track?.revealComments == false -> str("comments_private")
                    else -> str("comment_no_comments")
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (track?.commentable == false) {
                            Text(
                                text = str("comments_disabled_sub"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (emptyError != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.loadComments(refresh = true, specificTrack = track) }) {
                                    Text(str("btn_retry"))
                                }
                                if (viewModel.commentsErrorNeedsLogin) {
                                    Button(onClick = { viewModel.requestLogin() }) {
                                        Text(str("nav_login"))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(organizedComments, key = { _, comment -> comment.id }) { index, comment ->
                        if (index >= organizedComments.size - 3 && !viewModel.isCommentsLoading && viewModel.commentNextHref != null) {
                            LaunchedEffect(index) {
                                viewModel.loadComments(refresh = false)
                            }
                        }
                        CommentItemUI(comment, viewModel)
                    }

                    if (viewModel.isCommentsLoading && viewModel.commentsList.isNotEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Replying Banner
        if (viewModel.replyingToComment != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                val targetUser = viewModel.replyingToComment?.user?.username ?: str("comment_anonymous")
                Text(
                    text = str("comment_replying_to", targetUser),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).clickable { viewModel.cancelReplying() },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        CommentActionErrorBanner(
            errorMessage = viewModel.commentsActionError,
            needsLogin = viewModel.commentsActionErrorNeedsLogin,
            onLoginClick = { viewModel.requestLogin() },
            onDismiss = { viewModel.clearCommentsActionError() },
            modifier = Modifier.padding(bottom = 8.dp),
        )

        // Comment Input Row
        val commentsDisabled = track?.commentable == false
        if (isGuest) {
            CommentGuestLoginPill(onLoginClick = { viewModel.requestLogin() })
        } else {
            CommentLengthIndicator(length = newCommentText.length, modifier = Modifier.padding(bottom = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newCommentText,
                    onValueChange = {
                        viewModel.clearCommentsActionError()
                        newCommentText = com.alananasss.kittytune.data.network.sanitizeCommentInput(it)
                    },
                    placeholder = {
                        Text(
                            when {
                                commentsDisabled -> str("comments_disabled")
                                viewModel.replyingToComment != null -> str("comment_write_reply")
                                else -> str("add_comment_hint")
                            }
                        )
                    },
                    modifier = Modifier.weight(1f).trackTextInput(),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    enabled = !commentsDisabled && !isPosting
                )
                IconButton(shapes = IconButtonDefaults.shapes(),
                    onClick = {
                        if (newCommentText.isNotBlank()) {
                            viewModel.postComment(newCommentText, null, track) {
                                newCommentText = ""
                            }
                        }
                    },
                    enabled = !commentsDisabled && !isPosting && newCommentText.isNotBlank(),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    if (isPosting) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(20.dp))
                    } else {
                        Icon(
                            Icons.Rounded.Send,
                            contentDescription = str("comment_send_action"),
                            tint = if (newCommentText.isNotBlank()) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}


/**
 * The tile grid an options menu is made of, arranged the way the reader arranged it (issue #33).
 *
 * "As in gboard, that you can move the tiles: if you need one thing in the first place, then just
 * move it." A long press picks a tile up — the one gesture that adds reordering without taking the
 * tile's normal click away — and a right-click offers to hide it. Both menus use this, so neither can
 * grow the feature without the other.
 *
 * The arrangement is stored over the whole catalogue rather than over the tiles on screen: a menu
 * shows a subset that depends on the track, and writing that subset back would be read later as
 * "these come first and everything else after", quietly reordering tiles nobody touched. See
 * [MenuTiles].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuTileGrid(menu: String, items: List<MenuOptionItem>) {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    val prefs = remember { PlayerPreferences() }
    val order = remember(prefsSnapshot, menu) { prefs.getMenuTileOrder(menu) }
    val hidden = remember(prefsSnapshot, menu) { prefs.getHiddenMenuTiles(menu) }
    val arranged = remember(items, order, hidden) {
        MenuTiles.arrange(items, MenuTiles.withNewTiles(menu, order), hidden) { it.id }
    }

    val gridState = rememberLazyGridState()
    val reorderableState = rememberReorderableLazyGridState(
        lazyGridState = gridState,
        // Read fresh rather than closed over: a second drag before this composition has caught up
        // would otherwise splice into the arrangement as it was two moves ago.
        onMove = { from, to ->
            val fromId = from.key as? String
            val toId = to.key as? String
            if (fromId != null && toId != null) {
                prefs.setMenuTileOrder(menu, MenuTiles.moved(menu, prefs.getMenuTileOrder(menu), fromId, toId))
            }
        },
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.heightIn(max = 420.dp)
    ) {
        items(arranged, key = { it.id }) { item ->
            ReorderableItem(state = reorderableState, key = item.id) { isDragging ->
                MenuTile(
                    item = item,
                    isDragging = isDragging,
                    onHide = { prefs.setHiddenMenuTiles(menu, prefs.getHiddenMenuTiles(menu) + item.id) },
                )
            }
        }
    }
}

/** One tile: its normal click, a long press to move it, and a right-click to take it out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.MenuTile(
    item: MenuOptionItem,
    isDragging: Boolean,
    onHide: () -> Unit,
) {
    var contextMenuOpen by remember { mutableStateOf(false) }
    val tint = item.tint ?: MaterialTheme.colorScheme.onSurface
    // Lifted rather than shadowed: the tile has no container of its own to cast one.
    val scale by animateFloatAsState(if (isDragging) 1.12f else 1f, label = "menuTileScale")

    Box(modifier = Modifier.fillMaxWidth().height(88.dp)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                // Fills its cell with uniform width and height for every tile in the grid.
                //
                // A grid cell hands its item an exact width, and giving every tile a matching fixed
                // height (88.dp) ensures all tiles have identical size and rounded container boundaries
                // regardless of whether their label is 1 or 2 lines. Icons line up in straight rows
                // and labels sit vertically centered in their allocated slot.
                .fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (item.tint != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                .longPressDraggableHandle()
                .onClick(
                    matcher = PointerMatcher.mouse(PointerButton.Secondary),
                    onClick = { contextMenuOpen = true },
                )
                .clickable { item.onClick() }
                .pointerHoverIcon(PointerIcon.Hand)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            // One size and one tone for every icon: 26.dp centered in a matching slot.
            val icon = item.iconContent
            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                if (icon != null) {
                    icon(tint)
                } else {
                    Icon(item.icon, null, modifier = Modifier.size(26.dp), tint = tint)
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    color = tint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        DropdownMenu(expanded = contextMenuOpen, onDismissRequest = { contextMenuOpen = false }) {
            DropdownMenuItem(
                text = { Text(str("menu_tile_hide")) },
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    onHide()
                    contextMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text(str("menu_tiles_reorder_hint")) },
                enabled = false,
                onClick = {},
            )
        }
    }
}
