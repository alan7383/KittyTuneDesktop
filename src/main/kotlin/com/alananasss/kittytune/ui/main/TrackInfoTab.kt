@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.*

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lyrics
import com.alananasss.kittytune.ui.common.pressScale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.vector.ImageVector
import coil3.compose.AsyncImage
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.hasSoundCloudComments
import com.alananasss.kittytune.core.str
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import java.net.URI
import com.alananasss.kittytune.ui.profile.ExpandableDescription
import com.alananasss.kittytune.ui.profile.getRelativeTime
import com.alananasss.kittytune.ui.modifiers.squish
import com.alananasss.kittytune.utils.makeTimeString
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.material3.IconButtonDefaults

@Composable
fun TrackInfoTab(vm: PlayerViewModel) {
    val currentTrack = vm.uiCurrentTrack ?: return
    val trackId = currentTrack.id

    val isSpotifyTrack = vm.isSpotifyTrack(currentTrack)
    val spotifyId = vm.getSpotifyTrackId(currentTrack)
    val trackKey = currentTrack.playbackKey()
    val supportsComments = currentTrack.hasSoundCloudComments()
    var fullTrack by remember(trackKey) { mutableStateOf<Track?>(null) }
    var isLoading by remember(trackKey) { mutableStateOf(trackKey.source == "soundcloud") }
    var spotifyCredits by remember(spotifyId) {
        mutableStateOf<com.alananasss.kittytune.data.spotify.SpotifyCredits?>(null)
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(trackId, trackKey, isSpotifyTrack, spotifyId) {
        if (trackId == 0L) return@LaunchedEffect
        if (isSpotifyTrack) {
            // Catalog tracks have no SoundCloud entity: fetch credits instead.
            spotifyCredits = spotifyId?.let { id ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.alananasss.kittytune.data.spotify.SpotifyRepository.getCredits(id)
                }
            }
            return@LaunchedEffect
        }
        if (trackKey.source != "soundcloud") return@LaunchedEffect
        isLoading = true
        scope.launch {
            try {
                val api = RetrofitClient.create()
                fullTrack = api.fetchTrackByIdMobile(trackId)
            } catch (e: Exception) { e.printStackTrace() }
            finally {
                isLoading = false
            }
        }
        vm.loadSocialProof(currentTrack)
    }

    // The comments sheet and this panel share one list, and the sheet can be open on another song: it keeps the list
    // while it is open, and the panel takes it back for its own song afterwards.
    val commentsAsked = remember(trackKey) { booleanArrayOf(false) }
    LaunchedEffect(trackKey, supportsComments, vm.showCommentsSheet) {
        if (!supportsComments || vm.showCommentsSheet) return@LaunchedEffect
        if (commentsAsked[0] && vm.commentPageTrack?.id == trackId) return@LaunchedEffect
        commentsAsked[0] = true
        vm.loadComments(refresh = true, specificTrack = currentTrack)
    }

    val displayTrack = fullTrack ?: currentTrack

    val listState = rememberLazyListState()
    var commentsScrollRequest by remember { mutableStateOf(0) }
    val panelPrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    val reactionsShown by remember { panelPrefs.panelReactionsShownFlow() }.collectAsState(panelPrefs.getPanelReactionsShown())

    val ownsComments = vm.commentPageTrack?.id == trackId
    val organizedComments = remember(vm.commentsList.toList(), ownsComments) {
        if (ownsComments) com.alananasss.kittytune.ui.player.commentRoots(vm.commentsList) else emptyList()
    }
    val commentsLoading = !ownsComments || vm.isCommentsLoading
    val isGuest = vm.currentUserId == 0L || com.alananasss.kittytune.data.TokenManager.isGuestMode()

    /**
     * Which half the panel shows below the track details (issue #33).
     *
     * It was a `rememberSaveable`, which sounds like it survives the panel closing and does not: the
     * saved-state registry belongs to the composition the panel is part of, so choosing the lyrics
     * and closing the panel gave the comments back on the next open. Reported as "the comments
     * button and the text don't remember my choice".
     *
     * It reads a preference now, which also answers the request for a default: Comments, Lyrics, or
     * whichever was last picked. Never keyed on the track — someone who opened the panel for the
     * lyrics wants the lyrics on the next track too.
     *
     * Tracks of other services and local files have no comments at all, so there is nothing to toggle between: the
     * lyrics are the only half they have.
     */
    val playerPrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    var showLyricsHalf by remember { mutableStateOf(PanelHistory.present.lyricsHalf ?: playerPrefs.infoPanelOpensOnLyrics()) }
    val lyricsHalf = !supportsComments || showLyricsHalf
    // Comments or lyrics is part of where the panel is, for the mouse's back and forward buttons.
    LaunchedEffect(showLyricsHalf) { PanelHistory.noteHalf(showLyricsHalf) }
    LaunchedEffect(PanelHistory.movedTick) {
        if (PanelHistory.movedTick > 0) PanelHistory.present.lyricsHalf?.let { showLyricsHalf = it }
    }

    val selectHalf: (Boolean) -> Unit = {
        showLyricsHalf = it
        // Written whatever the setting says. Someone who switches the setting to
        // "last choice" later should find the choice they had already been making.
        playerPrefs.setInfoPanelLastLyrics(it)
    }

    // Index of the Comments/Lyrics toggle for SoundCloud tracks: header + tags/details
    // are always one item each, then the conditional social-proof and description items.
    // The comments pill (which only exists for SoundCloud) scrolls here.
    val commentsToggleIndex = remember(displayTrack, vm.socialLikerUser) {
        var index = 2
        if (vm.socialLikerUser != null) index++
        if (!displayTrack.description.isNullOrBlank()) index++
        index
    }

    val onCommentsClick: () -> Unit = {
        if (lyricsHalf) selectHalf(false)
        commentsScrollRequest++
    }

    LaunchedEffect(commentsScrollRequest, lyricsHalf) {
        if (commentsScrollRequest == 0 || lyricsHalf) return@LaunchedEffect
        listState.animateScrollToItem(commentsToggleIndex)
        commentsScrollRequest = 0
    }

    // Where the lyrics half starts when the list is at its top, so it can reach down to the panel's bottom edge
    // instead of stopping at a fixed height with room to spare under it (issue #66).
    var lyricsTopPx by remember { mutableStateOf(-1) }
    LaunchedEffect(listState, lyricsHalf) {
        androidx.compose.runtime.snapshotFlow { listState.layoutInfo }.collect { info ->
            if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                info.visibleItemsInfo.firstOrNull { it.key == LYRICS_HALF_KEY }?.let { lyricsTopPx = it.offset }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelHeight = maxHeight
        // The header's size follows the panel's height alone. Tied to the lyrics half as well, it went small
        // on Lyrics and back to full size on Comments, and everything under it jumped at each switch (issue #66).
        // Kept slightly below 1080p maximised's ~780 dp panel height so minor OS/chrome differences never flip the cover to thumbnail.
        val isCompact = panelHeight < TRACK_INFO_COMPACT_HEIGHT
        val isUltraCompact = panelHeight < TRACK_INFO_ULTRA_COMPACT_HEIGHT

        val density = androidx.compose.ui.platform.LocalDensity.current
        val dynamicLyricsHeight = if (lyricsTopPx > 0) {
            (panelHeight - with(density) { lyricsTopPx.toDp() } - LIST_TOP_PADDING - LYRICS_BOTTOM_GAP)
                .coerceAtLeast(LYRICS_MIN_HEIGHT)
        } else {
            LYRICS_HALF_HEIGHT
        }

        LazyColumn(
            // The horizontal inset belongs to the content, not to the container: applied to the
            // container it also pushed the scrollbar 16.dp inwards, which parked it against the text
            // instead of at the panel edge (issue #33).
            Modifier.fillMaxSize(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = LIST_TOP_PADDING, bottom = LYRICS_BOTTOM_GAP)
        ) {
            item {
                TrackInfoHeader(vm, displayTrack, isSpotifyTrack, isCompact, isUltraCompact, onCommentsClick)
            }

        if (isSpotifyTrack) spotifyCreditsSection(vm, displayTrack, spotifyCredits)

        // Release date, genre, and tags — kept in a stable position above the toggle
        // so switching between Comments and Lyrics doesn't cause the buttons to jump (issue #33).
        if (!isSpotifyTrack) trackTagsAndDetails(vm, displayTrack, scope)

        // Social Liked Proof Banner (e.g. "Mandra and 1,400 others liked this track")
        val socialLiker = vm.socialLikerUser
        if (supportsComments && socialLiker != null) {
            item {
                Surface(
                    onClick = { vm.navigateToArtist(socialLiker.id) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        com.alananasss.kittytune.ui.common.UserAvatar(
                            url = socialLiker.avatarUrl,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        val totalLikes = displayTrack.likesCount ?: 1
                        val otherCount = (totalLikes - 1).coerceAtLeast(0)
                        val text = if (otherCount > 0) {
                            val formattedOthers = NumberFormat.getNumberInstance(Locale.getDefault()).format(otherCount)
                            str("social_proof_liked_multiple", socialLiker.username ?: str("comment_anonymous"), formattedOthers)
                        } else {
                            str("social_proof_liked_single", socialLiker.username ?: str("comment_anonymous"))
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Description (SoundCloud only): the artist's own words, set off by a line beside them rather than boxed in a
        // card, which next to the numbers' pills looked like a different app.
        if (!isSpotifyTrack && !displayTrack.description.isNullOrBlank()) {
            item {
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        ExpandableDescription(
                            text = displayTrack.description!!,
                            onUrlClick = { url ->
                                com.alananasss.kittytune.core.openUrl(url)
                            },
                            onMentionClick = { username ->
                                vm.resolveAndNavigateToArtist(username.removePrefix("@"))
                            }
                        )
                    }
                }
            }
        }

        // The switch between the two halves. Only for SoundCloud tracks: the others have no
        // comments, so there would be only one side to switch to (issue #33).
        if (supportsComments) item {
            InfoHalfToggle(
                lyricsSelected = lyricsHalf,
                commentCount = displayTrack.commentCount ?: organizedComments.size,
                onSelect = {
                    selectHalf(it)
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        // Sorting and writing, in one row: a round sort button, then one long field with the send button
        // inside it (SoundCloud only).
        if (supportsComments && !lyricsHalf) item {
            var newCommentText by remember(trackKey) { mutableStateOf("") }
            val send = {
                if (newCommentText.isNotBlank()) {
                    vm.postComment(newCommentText, null, displayTrack, reply = null) {
                        newCommentText = ""
                    }
                }
            }
            val commentsDisabled = displayTrack.commentable == false
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.alananasss.kittytune.ui.common.IconChoiceButton(
                        options = vm.popularComments.sorts,
                        selected = vm.commentSort,
                        onSelect = vm::onCommentSortChanged,
                        icon = { it.icon },
                        label = { str(it.labelResId) },
                        tooltip = { str("sorted_by", str(it.labelResId)) },
                        size = 44.dp,
                        iconSize = 20.dp,
                    )
                    if (isGuest) {
                        CommentGuestLoginPill(
                            onLoginClick = { vm.requestLogin() },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        OutlinedTextField(
                            value = newCommentText,
                            onValueChange = {
                                vm.clearCommentsActionError()
                                newCommentText = com.alananasss.kittytune.data.network.sanitizeCommentInput(it)
                            },
                            modifier = Modifier.weight(1f).trackTextInput(),
                            placeholder = {
                                Text(
                                    if (commentsDisabled) str("comments_disabled") else str("add_comment_hint"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            singleLine = true,
                            enabled = !commentsDisabled && !vm.isPostingComment,
                            shape = RoundedCornerShape(28.dp),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send() }),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                            trailingIcon = {
                                IconButton(shapes = IconButtonDefaults.shapes(),
                                    onClick = send,
                                    enabled = !commentsDisabled && !vm.isPostingComment && newCommentText.isNotBlank(),
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier.padding(end = 4.dp).size(40.dp),
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            },
                        )
                    }
                }
                if (!isGuest && !commentsDisabled) {
                    CommentLengthIndicator(length = newCommentText.length, modifier = Modifier.padding(top = 4.dp))
                }
                if (reactionsShown) TrackReactionsRow(vm, Modifier.padding(top = 8.dp))
                if (vm.replyingToComment == null) {
                    CommentActionErrorBanner(
                        errorMessage = vm.commentsActionError,
                        needsLogin = vm.commentsActionErrorNeedsLogin,
                        onLoginClick = { vm.requestLogin() },
                        onDismiss = { vm.clearCommentsActionError() },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }

        if (!lyricsHalf && commentsLoading && organizedComments.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }
        }

        if (!lyricsHalf) itemsIndexed(organizedComments, key = { _, comment -> comment.id }) { index, comment ->
            if (index >= organizedComments.size - 3 && !vm.isCommentsLoading && vm.commentNextHref != null) {
                LaunchedEffect(index) {
                    vm.loadComments(refresh = false)
                }
            }
            // Faded in and out with the switch to the lyrics and back, not only when they first appear.
            // Closer to its neighbours than the page's other blocks are: the list's gap suits sections, and between
            // comment cards it read as empty bands. The box reports a little less height, so the cards sit nearer.
            val pullUp = if (isCompact) 6.dp else 10.dp
            Box(
                Modifier.animateItem().layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val trim = pullUp.roundToPx().coerceAtMost(placeable.height)
                    layout(placeable.width, placeable.height - trim) { placeable.place(0, 0) }
                },
            ) { CommentItemUI(comment, vm) }
        }

        if (!lyricsHalf && commentsLoading && organizedComments.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }

        if (!lyricsHalf && !commentsLoading && organizedComments.isEmpty()) {
            item {
                val emptyError = vm.commentsErrorMessage
                val emptyText = when {
                    displayTrack.commentable == false -> str("comments_disabled")
                    emptyError != null -> emptyError
                    displayTrack.revealComments == false -> str("comments_private")
                    else -> str("comment_no_comments")
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (displayTrack.commentable == false) {
                        Text(
                            str("comments_disabled_sub"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    } else if (emptyError != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.loadComments(refresh = true, specificTrack = displayTrack) }) {
                                Text(str("btn_retry"))
                            }
                            if (vm.commentsErrorNeedsLogin) {
                                Button(onClick = { vm.requestLogin() }) {
                                    Text(str("nav_login"))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (lyricsHalf) trackLyricsHalf(vm, showHeader = !supportsComments, lyricsHeight = dynamicLyricsHeight)
    }
    }
}

/**
 * The Comments / Lyrics switch in the middle of the info panel (issue #33).
 *
 * The same pill as the lyrics screen's own mode switch, so the two read as one control rather than
 * two conventions. Both halves take the same width and ellipsize: "Commentaires" is a third longer
 * than "Comments" and the panel can be dragged narrow.
 */
@Composable
private fun InfoHalfToggle(
    lyricsSelected: Boolean,
    commentCount: Int,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = remember(commentCount) {
        NumberFormat.getCompactNumberInstance(Strings.locale(), NumberFormat.Style.SHORT)
            .format(commentCount)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(38.dp)
    ) {
        Row(Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoHalfChip(
                text = str("menu_comments"),
                icon = if (!lyricsSelected) Icons.Rounded.Forum else Icons.Outlined.Forum,
                badge = count.takeIf { commentCount > 0 },
                isSelected = !lyricsSelected,
                onClick = { onSelect(false) },
                modifier = Modifier.weight(1f)
            )
            InfoHalfChip(
                text = str("player_lyrics"),
                icon = if (lyricsSelected) Icons.Rounded.Lyrics else Icons.Outlined.Lyrics,
                isSelected = lyricsSelected,
                onClick = { onSelect(true) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * One half of the switch, drawn like the panel's tab buttons: an icon, filled when chosen, on the tonal pill the
 * open tab sits on, so the panel speaks one language from the tabs down (issue #66).
 */
@Composable
private fun InfoHalfChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val background = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = Color.Transparent,
        animationSpec = tween(250),
        label = "infoHalfBackground",
    )
    val textColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = scheme.onSecondaryContainer,
        unselectedColor = scheme.onSurfaceVariant,
        animationSpec = tween(250),
        label = "infoHalfText",
    )
    Row(
        modifier = modifier
            .fillMaxHeight()
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(CircleShape)
            .background(background)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }
    }
}

/**
 * The lyrics half of the info panel (issue #33).
 *
 * The same pane the panel's own Lyrics tab uses, so it follows the song and scrolls itself rather
 * than being a second, stiller copy of the lyrics. It gets a bounded height instead of filling the
 * panel: the cover and the track's details above it are the point of this tab, and a lyrics view
 * that pushed them off the top would have replaced the tab rather than shared it.
 *
 * @param showHeader whether to name the section. Only needed where no toggle names it, which is
 *   tracks of other services and local files: they have no comments to switch between.
 */
private fun LazyListScope.trackLyricsHalf(
    vm: PlayerViewModel,
    showHeader: Boolean,
    lyricsHeight: androidx.compose.ui.unit.Dp = LYRICS_HALF_HEIGHT,
) {
    item(key = LYRICS_HALF_KEY) {
        Column(
            modifier = Modifier.fillMaxWidth().animateItem(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val source = vm.currentLyricsSource?.let {
                com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider.fromName(it)?.displayName ?: it
            }
            val nowShowing = source?.let {
                com.alananasss.kittytune.ui.player.lyrics.formatNowShowingWithSyncMode(
                    str("lyrics_search_now_showing", it),
                    com.alananasss.kittytune.ui.player.lyrics.localizedLyricsSyncLabel(vm.lyricsLines, vm.rawPlainLyrics),
                )
            }
            if (showHeader || nowShowing != null || vm.hasLyrics) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = nowShowing ?: if (showHeader) str("player_lyrics") else "",
                        style = if (nowShowing != null) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
                        fontWeight = if (nowShowing != null) FontWeight.Normal else FontWeight.Bold,
                        color = if (nowShowing != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    PanelToolButton(
                        icon = Icons.Rounded.Search,
                        label = str("lyrics_manual_search"),
                        onClick = { vm.isSearchingLyrics = true },
                    )
                }
            }

            // Still searching, and nothing to show yet. A result already on screen stays there: the
            // search also runs while a better match is being looked for.
            if (vm.isLyricsLoading && !vm.hasLyrics) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            } else {
                // Down to the panel's bottom edge. The lyrics tab and the full screen are a click away anyway, so
                // the button that opened them here only took room from the words (issue #66).
                PanelLyrics(vm, Modifier.fillMaxWidth().height(lyricsHeight))
            }
        }
    }
}

private const val LYRICS_HALF_KEY = "info_lyrics_half"
internal val TRACK_INFO_COMPACT_HEIGHT = 760.dp
internal val TRACK_INFO_ULTRA_COMPACT_HEIGHT = 580.dp
private val LIST_TOP_PADDING = 16.dp
private val LYRICS_BOTTOM_GAP = 16.dp
private val LYRICS_MIN_HEIGHT = 240.dp

/**
 * Height of the lyrics pane inside the info tab. Tall enough for the current line to sit a third of
 * the way down with lines either side of it, short enough to leave the cover and the details above
 * it on screen.
 */
/**
 * How tall the lyrics are inside the info tab.
 *
 * "Make the text higher." It was 320 dp, chosen when the release date, the genre and the tag chips sat
 * above it and took the difference; they are below it now, so the words get the height back (issue #33).
 */
private val LYRICS_HALF_HEIGHT = 440.dp

/**
 * One comment thread: the comment and, under it, its replies.
 *
 * The thread is one card. Replies used to be cards inside the comment's own text column, so each level of reply was
 * narrower than the last until the time chip wrapped one digit to a line. Now they sit flat under the comment, in the
 * card's full width, beside a thin line that says whose they are; only a top-level comment has the card.
 */
@Composable
fun CommentItemUI(comment: Comment, vm: PlayerViewModel, isReply: Boolean = false, sheetReply: ((Comment) -> Unit)? = null) {
    if (isReply) {
        CommentThread(comment, vm, isReply = true, sheetReply = sheetReply)
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) { CommentThread(comment, vm, isReply = false, sheetReply = sheetReply) }
        }
    }
}

@Composable
private fun CommentThread(comment: Comment, vm: PlayerViewModel, isReply: Boolean, sheetReply: ((Comment) -> Unit)?) {
    val avatar = if (isReply) 26.dp else 38.dp
    val folded = foldedComment(comment, vm)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.alananasss.kittytune.ui.common.UserAvatar(
                url = comment.user?.avatarUrl,
                modifier = Modifier.size(avatar).clip(androidx.compose.foundation.shape.CircleShape).clickable { comment.user?.id?.let { vm.navigateToArtist(it) } },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (folded != null) FoldedComment(folded, comment, vm)
                else {
                    CommentHeader(comment, vm)
                    CommentContent(comment, vm)
                    CommentActions(comment, vm, sheetReply)
                }
            }
        }

        if (!comment.replies.isNullOrEmpty() || comment.repliesCursor != null) {
            // The thread line runs under the comment's avatar, so the replies read as hanging off it.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(avatar).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier.width(2.dp).fillMaxHeight()
                            .clip(RoundedCornerShape(1.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    comment.replies.orEmpty().forEach { reply -> androidx.compose.runtime.key(reply.id) { CommentItemUI(reply, vm, isReply = true, sheetReply = sheetReply) } }
                    MoreReplies(comment, vm)
                }
            }
        }

        if (sheetReply == null && vm.replyingToComment?.id == comment.id) ReplyField(comment, vm)
    }
}

/** Name, verified mark, the moment of the track it was left at, and how long ago, on one line that never wraps. */
@Composable
private fun CommentHeader(comment: Comment, vm: PlayerViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = comment.user?.username ?: str("comment_anonymous"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(4.dp)).clickable { comment.user?.id?.let { vm.navigateToArtist(it) } },
        )
        if (comment.user?.verified == true) {
            Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
        }
        val at = comment.trackTimestamp
        if (at != null && at > 0) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.playFromComment(at) },
            ) {
                Text(
                    String.format(Locale.getDefault(), "%d:%02d", at / 60000, (at % 60000) / 1000),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        val relTime = getRelativeTime(comment.createdAt)
        if (relTime.isNotBlank()) {
            Text(
                text = relTime,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** The words, the foreign words glossed under them, and the translate link when the comment is in another language. */
@Composable
private fun CommentContent(comment: Comment, vm: PlayerViewModel) {
    val translation = com.alananasss.kittytune.ui.common.rememberCommentTranslation(comment.body)
    CommentBodyText(body = translation.text, onMentionClick = { vm.resolveAndNavigateToArtist(it) })
    // A comment that mixes the reader's language with another one: the foreign words, each with its meaning, under it.
    translation.gloss?.let {
        Text(text = it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    com.alananasss.kittytune.ui.common.CommentTranslationLink(translation)
}

/** Like and reply, as quiet pills under the words. */
@Composable
private fun CommentActions(comment: Comment, vm: PlayerViewModel, sheetReply: ((Comment) -> Unit)?) {
    val isGuest = vm.currentUserId == 0L || com.alananasss.kittytune.data.TokenManager.isGuestMode()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val liked = comment.isLiked
        CommentActionPill(
            onClick = { if (isGuest) vm.promptLoginForComment() else vm.toggleCommentLike(comment) },
            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            container = if (liked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent,
        ) {
            Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, modifier = Modifier.size(15.dp))
            if ((comment.likesCount ?: 0) > 0) {
                Spacer(Modifier.width(4.dp))
                Text(comment.likesCount.toString(), style = MaterialTheme.typography.labelSmall)
            }
        }
        CommentActionPill(
            onClick = { if (isGuest) vm.promptLoginForComment() else if (sheetReply != null) sheetReply(comment) else vm.startReplying(comment) },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            container = Color.Transparent,
        ) {
            Text(str("comment_reply"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        if (comment.isLikedByCreator) CreatorLikedBadge(comment)
        CommentMenu(comment, vm)
    }
}

@Composable
private fun CommentActionPill(onClick: () -> Unit, tint: Color, container: Color, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides tint) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .background(container)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            content = content,
        )
    }
}

@Composable
private fun ReplyField(comment: Comment, vm: PlayerViewModel) {
    var replyText by remember(vm.commentPageTrack?.id, comment.id) { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val targetUser = comment.user?.username ?: str("comment_anonymous")
            Text(str("comment_replying_to", targetUser), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp).clickable { vm.cancelReplying() }, tint = MaterialTheme.colorScheme.primary)
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = replyText,
                onValueChange = {
                    vm.clearCommentsActionError()
                    replyText = com.alananasss.kittytune.data.network.sanitizeCommentInput(it)
                },
                modifier = Modifier.weight(1f).trackTextInput().focusRequester(focusRequester),
                placeholder = { Text(str("comment_write_reply")) },
                singleLine = true,
                enabled = !vm.isPostingComment,
                shape = RoundedCornerShape(24.dp),
            )
            IconButton(
                shapes = IconButtonDefaults.shapes(),
                enabled = !vm.isPostingComment && replyText.isNotBlank(),
                onClick = {
                    if (replyText.isNotBlank()) {
                        vm.postComment(replyText, null, vm.uiCurrentTrack, reply = comment) {
                            if (vm.replyingToComment?.id == comment.id) vm.cancelReplying()
                            replyText = ""
                        }
                    }
                },
                colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(Icons.Rounded.Send, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        CommentLengthIndicator(length = replyText.length, modifier = Modifier.padding(top = 4.dp))
        CommentActionErrorBanner(
            errorMessage = vm.commentsActionError,
            needsLogin = vm.commentsActionErrorNeedsLogin,
            onLoginClick = { vm.requestLogin() },
            onDismiss = { vm.clearCommentsActionError() },
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@Composable
private fun CommentBodyText(body: String, onMentionClick: (String) -> Unit) {
    val mentionPattern = remember { """@[\w-]+""".toRegex() }
    val urlPattern = remember { """https?://[^\s]+""".toRegex() }
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val primaryColor = MaterialTheme.colorScheme.primary

    val annotatedString = remember(body, tertiaryColor, primaryColor) {
        buildAnnotatedString {
            append(body)
            for (match in mentionPattern.findAll(body)) {
                val username = match.value.removePrefix("@")
                addLink(
                    LinkAnnotation.Clickable(
                        tag = "MENTION",
                        styles = TextLinkStyles(style = SpanStyle(color = tertiaryColor, fontWeight = FontWeight.SemiBold)),
                        linkInteractionListener = { onMentionClick(username) }
                    ),
                    match.range.first, match.range.last + 1
                )
            }
            for (match in urlPattern.findAll(body)) {
                addLink(
                    LinkAnnotation.Url(
                        url = match.value,
                        styles = TextLinkStyles(style = SpanStyle(color = primaryColor, textDecoration = TextDecoration.Underline))
                    ),
                    match.range.first, match.range.last + 1
                )
            }
        }
    }

    SelectionContainer {
        Text(text = annotatedString, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun parseTags(tagListStr: String): List<String> {
    val regex = """"([^"]*)"|(\S+)""".toRegex()
    return regex.findAll(tagListStr).mapNotNull { it.groupValues[1].takeIf { it.isNotEmpty() } ?: it.groupValues[2].takeIf { it.isNotEmpty() } }.toList()
}

internal fun formatReleaseDate(raw: String?): String {
    if (raw.isNullOrBlank()) return str("detail_unknown")
    // Spotify sometimes gives precision that stops at the year or the month; those used to
    // fall through every pattern below and come out as "Unknown".
    Regex("^(\\d{4})(?:-(\\d{2}))?$").find(raw.trim())?.let { m ->
        val year = m.groupValues[1]
        val month = m.groupValues[2]
        if (month.isBlank()) return year
        val monthDate = runCatching {
            java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).parse("$year-$month")
        }.getOrNull() ?: return year
        return java.text.SimpleDateFormat("MMMM yyyy", com.alananasss.kittytune.core.Strings.locale()).format(monthDate)
    }
    val date = runCatching { java.time.Instant.parse(raw).let { java.util.Date.from(it) } }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).parse(raw) }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).parse(raw) }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw) }.getOrNull()
        ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(raw) }.getOrNull()
        ?: return str("detail_unknown")

    val displayFormat = java.text.SimpleDateFormat("d MMMM yyyy", com.alananasss.kittytune.core.Strings.locale())
    return displayFormat.format(date)
}

/**
 * The release date, the genre and the tags (issue #33).
 *
 * Kept in a stable position above the Comments / Lyrics toggle rather than swapping between
 * top (in comments) and bottom (in lyrics), which caused the toggle buttons to jump up and down.
 *
 * One line for the date and the genre, not two rows twelve dp apart, and no labels: a calendar before a
 * date and a note before a genre say the same thing in no horizontal space at all.
 */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.trackTagsAndDetails(
    vm: PlayerViewModel,
    displayTrack: com.alananasss.kittytune.domain.Track,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // The date is with the numbers at the top now; the genre stays here, with the tags.
            val genre = displayTrack.genre
            val hasGenre = !genre.isNullOrBlank()

            if (hasGenre) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (hasGenre) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { vm.navigateToTag(genre) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = str("detail_genre"),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
                
                if (!displayTrack.tagList.isNullOrBlank()) {
                    val tags = parseTags(displayTrack.tagList)
                    if (tags.isNotEmpty()) {
                        val scrollState = rememberScrollState()
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.type == PointerEventType.Scroll) {
                                                    val delta = event.changes.first().scrollDelta.y
                                                    scope.launch {
                                                        scrollState.scrollBy(delta * 50f)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    .horizontalScroll(scrollState),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tags.forEach { tag ->
                                    SuggestionChip(
                                        onClick = { vm.navigateToTag(tag) },
                                        label = { Text(tag) }
                                    )
                                }
                            }

                            // Left shadow & arrow
                            androidx.compose.animation.AnimatedVisibility(
                                visible = scrollState.value > 0,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .height(32.dp)
                                        .background(
                                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.surface,
                                                    androidx.compose.ui.graphics.Color.Transparent
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 4.dp)
                                            .size(22.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .clickable { scope.launch { scrollState.animateScrollBy(-200f) } },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }

                            // Right shadow & arrow
                            androidx.compose.animation.AnimatedVisibility(
                                visible = scrollState.value < scrollState.maxValue,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .height(32.dp)
                                        .background(
                                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                listOf(
                                                    androidx.compose.ui.graphics.Color.Transparent,
                                                    MaterialTheme.colorScheme.surface
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(22.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .clickable { scope.launch { scrollState.animateScrollBy(200f) } },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }
}