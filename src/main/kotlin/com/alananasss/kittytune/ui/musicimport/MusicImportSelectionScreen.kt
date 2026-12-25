@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.musicimport

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.data.musicimport.MusicImportGraphQL.ExternalPlaylist
import com.alananasss.kittytune.ui.common.ScrollableLazyVerticalGrid
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import com.alananasss.kittytune.ui.customize.drawMorph
import com.alananasss.kittytune.ui.setup.Accent
import com.alananasss.kittytune.ui.setup.ScrollingPage
import com.alananasss.kittytune.ui.setup.SwitchMark
import com.alananasss.kittytune.ui.setup.arrive
import com.alananasss.kittytune.ui.setup.waitFrames
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun MusicImportSelectionScreen(
    platformProviderName: String,
    onBackClick: (() -> Unit)? = null,
    onStartTransfer: () -> Unit,
    viewModel: MusicImportSelectionViewModel = viewModel { MusicImportSelectionViewModel(AppInstance.application) }
) {
    LaunchedEffect(platformProviderName) { viewModel.init(platformProviderName) }
    val platform = viewModel.platform ?: return
    SelectionStage(
        platform,
        Offer(viewModel.playlists, viewModel.likedTracksCount, viewModel.selectedPlaylistIds, viewModel.includeLikes, viewModel.isLoading, viewModel.isImporting, viewModel.error, viewModel.retryAfter),
        onBack = onBackClick,
        onLogout = { viewModel.logout { leaveImport(onBackClick) } },
        onRetry = viewModel::loadExternalContent,
        onPlaylist = viewModel::togglePlaylist,
        onLikes = viewModel::toggleLikes,
        onAll = viewModel::toggleSelectAll,
        onStart = { viewModel.importSelected(onStartTransfer) },
    )
}

/** What a service has to give, and what was taken of it so far. */
internal class Offer(
    val playlists: List<ExternalPlaylist>, val likes: Int, val taken: Set<String>, val takesLikes: Boolean,
    val loading: Boolean = false, val starting: Boolean = false, val error: String? = null, val retryAfter: Long? = null,
) {
    val count get() = taken.size + if (takesLikes) 1 else 0
    val takesAll get() = playlists.isNotEmpty() && taken.size == playlists.size
}

/** The records of a shelf: each one is picked up with a click, and what was picked gathers at the bottom. */
@Composable
internal fun SelectionStage(
    platform: MusicApi, offer: Offer, onBack: (() -> Unit)?, onLogout: () -> Unit, onRetry: () -> Unit,
    onPlaylist: (String) -> Unit, onLikes: () -> Unit, onAll: () -> Unit, onStart: () -> Unit,
) = ImportPage(
    3, 7, Accent.SECONDARY, str(platform.labelRes()), str("music_import_pick"), onBack, mark = { ServiceBadge(platform, 60.dp) },
    actions = {
        FilledTonalIconButton(
            onLogout, modifier = Modifier.size(48.dp).pointerHoverIcon(PointerIcon.Hand).testTag("importLogout"), shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer),
        ) { Icon(Icons.AutoMirrored.Rounded.Logout, str("btn_logout")) }
    },
) {
    val nothing = offer.playlists.isEmpty() && offer.likes == 0
    when {
        offer.loading -> EmptyShelf()
        nothing && offer.error == null -> Message(false, str("music_import_empty"), null, null)
        nothing -> Message(true, problem(offer), offer.error.takeIf { it != "authentication_required" }, onRetry)
        else -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
            if (offer.error != null) Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) {
                Row(Modifier.padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(problem(offer), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onRetry, shapes = ButtonDefaults.shapes()) { Text(str("btn_retry"), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold) }
                }
            }
            // Only the first records come in one by one; those met while scrolling are simply there.
            var opened by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { waitFrames(1_400); opened = true }
            ScrollableLazyVerticalGrid(
                GridCells.Adaptive(168.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (offer.likes > 0) item("likes", span = { GridItemSpan(maxLineSpan) }) {
                    LikesTile(platform, offer.likes, offer.takesLikes, Modifier.let { if (opened) it else it.arrive(0) }, onLikes)
                }
                itemsIndexed(offer.playlists, { _, it -> it.id }) { i, playlist ->
                    RecordTile(playlist, playlist.id in offer.taken, Modifier.let { if (opened) it else it.arrive(1 + minOf(i, 10)) }) { onPlaylist(playlist.id) }
                }
            }
            Basket(offer, Modifier.arrive(4), onAll, onStart)
        }
    }
}

private fun problem(offer: Offer): String =
    if (offer.error == "authentication_required") str("music_import_auth_required")
    else str("music_import_load_error") + (offer.retryAfter?.let { " ($it s)" } ?: "")

private fun Modifier.togglesTo(on: Boolean) = semantics { role = Role.Checkbox; toggleableState = ToggleableState(on) }

/** The liked songs, which go together and wear the service's colour. */
@Composable
private fun LikesTile(platform: MusicApi, count: Int, taken: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val visual = platform.visual()
    val ink = inkOn(visual.color)
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val corner by animateDpAsState(if (taken) 48.dp else if (hovered) 40.dp else 30.dp, spring(0.6f, 380f), label = "likesCorner")
    val lift = animateFloatAsState(if (taken) 1f else if (hovered) 0.5f else 0f, spring(0.5f, 240f), label = "likesLift")
    val beat = rememberAmbientLoop(2_400)
    val heart = remember { Morph(MaterialShapes.Heart, MaterialShapes.Heart) }
    val path = remember { Path() }
    Surface(
        onClick, modifier.fillMaxWidth().height(128.dp).pointerHoverIcon(PointerIcon.Hand).togglesTo(taken).testTag("importLikes"),
        shape = RoundedCornerShape(corner), color = visual.color, contentColor = ink, interactionSource = pointer,
    ) {
        Row(Modifier.fillMaxSize().drawBehind {
            val pulse = 1f + 0.05f * sin(2 * PI.toFloat() * beat.value)
            listOf(0.72f to 1.3f, 0.86f to 0.7f, 0.6f to 0.5f).forEachIndexed { i, (x, side) ->
                drawMorph(heart, 0f, path, ink.copy(alpha = 0.12f), Offset(size.width * x, size.height * (0.6f - 0.25f * i)), size.height * side * pulse * (0.8f + 0.35f * lift.value), -14f + 18f * i + 10f * lift.value)
            }
        }.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Image(appPainterResource(visual.likedArtworkRes), null, Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(str("music_import_likes_title"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(str("music_import_likes_subtitle", count), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            SwitchMark(taken, ink, visual.color)
        }
    }
}

/** A playlist as the sleeve it comes in. Picked, it is lifted off the shelf and ringed. */
@Composable
private fun RecordTile(playlist: ExternalPlaylist, taken: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val ground by animateColorAsState(if (taken) cs.primaryContainer else cs.surfaceContainerHigh, label = "recordGround")
    val ink = if (taken) cs.onPrimaryContainer else cs.onSurface
    val corner by animateDpAsState(if (taken) 40.dp else if (hovered) 32.dp else 24.dp, spring(0.6f, 380f), label = "recordCorner")
    val lift = animateFloatAsState(if (hovered) 1f else 0f, spring(0.5f, 300f), label = "recordLift")
    Surface(
        onClick, modifier.pointerHoverIcon(PointerIcon.Hand).togglesTo(taken).testTag("import-${playlist.id}"),
        shape = RoundedCornerShape(corner), color = ground, contentColor = ink, interactionSource = pointer,
    ) {
        Column(Modifier.padding(10.dp)) {
            val sleeve = RoundedCornerShape((corner - 8.dp).coerceAtLeast(8.dp))
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                Cover(playlist, Modifier.fillMaxSize().then(if (taken) Modifier.border(4.dp, ink, sleeve) else Modifier).clip(sleeve).graphicsLayer {
                    scaleX = 1f + 0.07f * lift.value
                    scaleY = 1f + 0.07f * lift.value
                    rotationZ = 1.6f * lift.value
                })
                androidx.compose.animation.AnimatedVisibility(
                    taken, Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    enter = androidx.compose.animation.scaleIn(spring(0.45f, 420f)), exit = androidx.compose.animation.scaleOut(),
                ) { SwitchMark(true, ink, ground) }
            }
            Text(playlist.name, Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val songs = playlist.totalItems ?: 0
            Text(pluralStr("music_import_playlist_count", songs, songs), Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp), if (taken) ink else cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
    }
}

/** Always the same shape for the same playlist when it has no picture. */
private val blankSleeves = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Flower, MaterialShapes.Gem, MaterialShapes.Heart)

@Composable
private fun Cover(playlist: ExternalPlaylist, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.background(cs.secondaryContainer), Alignment.Center) {
        Box(Modifier.fillMaxSize(0.62f).background(cs.onSecondaryContainer.copy(alpha = 0.14f), blankSleeves[Math.floorMod(playlist.id.hashCode(), blankSleeves.size)].toShape()))
        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, Modifier.fillMaxSize(0.3f), cs.onSecondaryContainer)
        if (playlist.imageUrl != null) AsyncImage(playlist.imageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** What was picked so far: the last sleeves fanned out, how many there are, and the way on. */
@Composable
private fun Basket(offer: Offer, modifier: Modifier, onAll: () -> Unit, onStart: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(40.dp), cs.surfaceContainerHighest, cs.onSurface) {
        BoxWithConstraints {
            val roomy = maxWidth >= 620.dp
            Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp).heightIn(min = 60.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                val fan = offer.playlists.filter { it.id in offer.taken }.takeLast(3)
                if (roomy && fan.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy((-22).dp)) {
                    fan.forEachIndexed { i, playlist ->
                        key(playlist.id) {
                            Cover(playlist, Modifier.arrive(0).graphicsLayer { rotationZ = (i - (fan.size - 1) / 2f) * 9f }.size(52.dp).border(2.dp, cs.surfaceContainerHighest, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)))
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    AnimatedContent(offer.count, transitionSpec = {
                        val up = if (targetState > initialState) 1 else -1
                        slideInVertically { it * up } togetherWith slideOutVertically { -it * up }
                    }, label = "basketCount") { Text(str("music_import_selected_count", it), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1) }
                    if (offer.playlists.isNotEmpty()) TextButton(
                        onAll, modifier = Modifier.offset(x = (-12).dp).height(32.dp).pointerHoverIcon(PointerIcon.Hand).testTag("importAll"),
                        shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 12.dp),
                    ) { Text(str(if (offer.takesAll) "music_import_deselect_all" else "music_import_select_all"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                ImportButton(str("music_import_start"), onStart, Modifier.widthIn(max = if (roomy) 420.dp else 260.dp).testTag("importStart"), enabled = offer.count > 0 && !offer.starting)
            }
        }
    }
}

/** The shelf while it is being filled: a light runs over the empty places. */
@Composable
private fun EmptyShelf() {
    val light = rememberAmbientLoop(1_800)
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth + 12.dp) / 180.dp).toInt().coerceAtLeast(2)
        val rows = (maxHeight / 240.dp).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(rows) { y ->
                Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                    repeat(columns) { x ->
                        Box(Modifier.weight(1f).fillMaxHeight().arrive(x + y).graphicsLayer {
                            alpha = 0.55f + 0.45f * sin(2 * PI.toFloat() * (light.value - (x + y) * 0.09f))
                        }.background(cs.surfaceContainerHigh, RoundedCornerShape(24.dp)))
                    }
                }
            }
        }
        ContainedLoadingIndicator(Modifier.align(Alignment.Center).size(88.dp))
    }
}

@Composable
private fun Message(isProblem: Boolean, text: String, detail: String?, onRetry: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    ScrollingPage(centered = true, spacing = 18.dp) {
        Box(Modifier.fillMaxWidth().arrive(0), Alignment.Center) {
            Box(
                Modifier.size(150.dp).background(if (isProblem) cs.errorContainer else cs.secondaryContainer, (if (isProblem) MaterialShapes.SoftBurst else MaterialShapes.Ghostish).toShape()), Alignment.Center,
            ) { Icon(if (isProblem) Icons.Rounded.PriorityHigh else Icons.Rounded.SearchOff, null, Modifier.size(64.dp), if (isProblem) cs.onErrorContainer else cs.onSecondaryContainer) }
        }
        Text(text, Modifier.fillMaxWidth().arrive(1), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (detail != null) Text(detail, Modifier.fillMaxWidth().arrive(2), cs.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (onRetry != null) Box(Modifier.fillMaxWidth().arrive(3), Alignment.Center) { ImportButton(str("btn_retry"), onRetry, Modifier.testTag("importRetry")) }
    }
}
