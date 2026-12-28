@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.musicimport

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alananasss.kittytune.R
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.data.musicimport.MusicImportCoordinator
import com.alananasss.kittytune.ui.customize.drawMorph
import com.alananasss.kittytune.ui.setup.Accent
import com.alananasss.kittytune.ui.setup.ImportScene
import com.alananasss.kittytune.ui.setup.ScrollingPage
import com.alananasss.kittytune.ui.setup.StagePill
import com.alananasss.kittytune.ui.setup.arrive
import com.alananasss.kittytune.ui.setup.stage
import com.alananasss.kittytune.ui.setup.tilt
import kotlin.math.hypot

@Composable
fun MusicImportScreen(
    onBackClick: (() -> Unit)? = null,
    onPlatformSelected: (String) -> Unit,
    onAuthRequested: (String) -> Unit,
    onLoginClick: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    viewModel: MusicImportViewModel = viewModel { MusicImportViewModel(AppInstance.application) }
) {
    val isLoggedIn = TokenManager.hasAccessToken() && !TokenManager.isGuestMode()

    LaunchedEffect(Unit) {
        viewModel.refreshConnection()
    }

    val pendingAuth by MusicImportCoordinator.pendingAuth.collectAsState()

    LaunchedEffect(pendingAuth) {
        val auth = pendingAuth
        if (auth != null) {
            val provider = auth.integration?.type
            viewModel.markConnecting(false)
            viewModel.checkPendingAuth()
            if (provider != null) {
                onPlatformSelected(provider)
            }
        }
    }

    var showVkImport by remember { mutableStateOf(false) }
    if (showVkImport) {
        VkImportDialog(
            onDismiss = { showVkImport = false },
            onOpenPlaylist = {
                showVkImport = false
                onOpenPlaylist(it)
            },
        )
    }

    var showImportedLikes by remember { mutableStateOf(false) }
    val services = viewModel.connectedServices().map { (platform, uuid) -> ConnectedService(platform, str(platform.labelRes()), uuid) }
    if (showImportedLikes) ImportedLikesPanel(services) { showImportedLikes = false }

    val vk by VkImportSession.state.collectAsState()
    ServicesStage(
        onImportedLikes = if (isLoggedIn && services.isNotEmpty()) ({ showImportedLikes = true }) else null,
        isLoggedIn = isLoggedIn, platforms = viewModel.platforms, isConnected = viewModel::isConnected,
        vkBusy = vk is VkImportState.Importing || vk is VkImportState.Loading,
        onBack = onBackClick, onLogin = onLoginClick, onVk = { showVkImport = true },
        onPlatform = { if (viewModel.isConnected(it)) onPlatformSelected(it.providerName) else onAuthRequested(it.providerName) },
    )
}

/** Every service has a tile of its own. Without a SoundCloud account there is nowhere to go, but VK, which needs none. */
@Composable
internal fun ServicesStage(
    isLoggedIn: Boolean, platforms: List<MusicApi>, isConnected: (MusicApi) -> Boolean, vkBusy: Boolean,
    onBack: (() -> Unit)?, onLogin: () -> Unit, onVk: () -> Unit, onImportedLikes: (() -> Unit)? = null, onPlatform: (MusicApi) -> Unit,
) = ImportPage(
    0, 1, Accent.PRIMARY, str("music_import_title"), str("music_import_subtitle"), onBack,
    mark = { PageMark(MaterialShapes.Cookie7Sided, Accent.PRIMARY, Icons.AutoMirrored.Rounded.QueueMusic) },
    actions = {
        if (onImportedLikes != null) FilledTonalButton(onImportedLikes, shapes = ButtonDefaults.shapes(), modifier = Modifier.testTag("importedLikes")) { Text(str("imported_likes_title")) }
    },
) {
    // An import from VK keeps running with its window closed; the tile says so and is the way back to it.
    val vk = @Composable { order: Int, modifier: Modifier ->
        ServiceTile("importVk", str("vk_import_platform"), str("vk_import_platform_sub"), VkBlue, false, vkBusy, order, modifier, onVk) { VkBadge(it) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (!isLoggedIn) {
            if (maxWidth >= 640.dp) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                LoginCard(Modifier.weight(2.2f).fillMaxHeight(), onLogin)
                vk(1, Modifier.weight(1f).fillMaxHeight())
            } else ScrollingPage {
                LoginCard(Modifier.fillMaxWidth().height(380.dp), onLogin)
                vk(1, Modifier.fillMaxWidth().height(180.dp))
            }
            return@BoxWithConstraints
        }
        val columns = if (maxWidth >= 860.dp) 4 else if (maxWidth >= 600.dp) 3 else 2
        val rows = (platforms + null).chunked(columns)
        val height = maxOf(maxHeight - 34.dp, (if (columns == 4) 176.dp else 196.dp) * rows.size)
        ScrollingPage {
            Column(Modifier.fillMaxWidth().height(height), Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { y, row ->
                    // The tile under the pointer takes a little of its neighbours' room.
                    var pointed by remember { mutableStateOf(-1) }
                    Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { x, platform ->
                            val wide by animateFloatAsState(if (pointed == x) 1.22f else 1f, spring(0.7f, 260f), label = "serviceWidth")
                            val place = Modifier.weight(wide).fillMaxHeight()
                            val onPoint = { on: Boolean -> if (on) pointed = x else if (pointed == x) pointed = -1 }
                            if (platform == null) CompositionLocalProvider(LocalOnPoint provides onPoint) { vk(x + y, place) }
                            else CompositionLocalProvider(LocalOnPoint provides onPoint) {
                                val connected = isConnected(platform)
                                ServiceTile(
                                    "import-${platform.name}", str(platform.labelRes()), str(if (connected) "music_import_connected" else "music_import_connect"),
                                    platform.visual().color, connected, false, x + y, place, { onPlatform(platform) },
                                ) { ServiceBadge(platform, it) }
                            }
                        }
                    }
                }
            }
            Text(str("music_import_footnote"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val LocalOnPoint = compositionLocalOf<(Boolean) -> Unit> { {} }

/** A service. Its colour waits behind its logo and floods the tile under the pointer, or for good once connected. */
@Composable
private fun ServiceTile(
    tag: String, name: String, note: String, brand: Color, connected: Boolean, busy: Boolean, order: Int, modifier: Modifier,
    onClick: () -> Unit, badge: @Composable (androidx.compose.ui.unit.Dp) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val onPoint = LocalOnPoint.current
    LaunchedEffect(hovered) { onPoint(hovered) }
    val flood = animateFloatAsState(if (hovered || connected) 1f else 0f, spring(0.9f, 170f), label = "serviceFlood")
    val lift = animateFloatAsState(if (hovered) 1f else 0f, spring(0.55f, 300f), label = "serviceLift")
    val corner by animateDpAsState(if (hovered) 44.dp else 30.dp, spring(0.65f, 380f), label = "serviceCorner")
    val ink by animateColorAsState(if (hovered || connected) inkOn(brand) else cs.onSurface, label = "serviceInk")
    val morph = remember(tag) { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf) }
    val path = remember { Path() }
    Surface(
        onClick, modifier.arrive(order).tilt().pointerHoverIcon(PointerIcon.Hand).testTag(tag),
        shape = RoundedCornerShape(corner), color = cs.surfaceContainerHigh, contentColor = ink, interactionSource = pointer,
    ) {
        Box(Modifier.fillMaxSize().drawBehind {
            val from = Offset(50.dp.toPx(), 50.dp.toPx())
            if (flood.value > 0.001f) drawCircle(brand, hypot(size.width, size.height) * flood.value, from)
            val side = size.minDimension * (0.9f + 0.3f * lift.value)
            val mark = androidx.compose.ui.graphics.lerp(brand.copy(alpha = 0.2f), ink.copy(alpha = 0.14f), flood.value.coerceIn(0f, 1f))
            drawMorph(morph, lift.value.coerceIn(0f, 1f), path, mark, Offset(size.width - side * 0.2f, size.height - side * 0.24f), side, 80f * lift.value)
        }.padding(20.dp)) {
            Box(Modifier.graphicsLayer {
                val grown = 1f + 0.1f * lift.value
                scaleX = grown
                scaleY = grown
                rotationZ = -8f * lift.value
            }) { badge(60.dp) }
            when {
                busy -> LoadingIndicator(Modifier.align(Alignment.TopEnd).size(38.dp), color = ink)
                connected -> Box(Modifier.align(Alignment.TopEnd).size(38.dp).background(ink, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), brand)
                }
                else -> Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.align(Alignment.TopEnd).size(26.dp).graphicsLayer {
                    alpha = lift.value.coerceIn(0f, 1f)
                    translationX = (lift.value - 1) * 24.dp.toPx()
                })
            }
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(note, color = if (hovered || connected) ink else cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LoginCard(modifier: Modifier, onLogin: () -> Unit) {
    val stage = MaterialTheme.colorScheme.stage()
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 52.dp else 36.dp, spring(0.65f, 380f), label = "loginCorner")
    Surface(onLogin, modifier.arrive(0).tilt().testTag("importLogin"), shape = RoundedCornerShape(corner), color = stage.ground, contentColor = stage.ink, interactionSource = pointer) {
        Column(Modifier.padding(24.dp)) {
            ImportScene(stage.mark, Modifier.weight(1f).fillMaxWidth())
            Text(str("music_import_login_required"), Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 4, overflow = TextOverflow.Ellipsis)
            StagePill(str("profile_menu_login"), hovered, stage.mark, stage.onMark)
        }
    }
}

fun MusicApi.labelRes(): String = when (this) {
    MusicApi.SPOTIFY -> R.string.music_provider_spotify
    MusicApi.APPLE_MUSIC -> R.string.music_provider_apple_music
    MusicApi.YOUTUBE_MUSIC -> R.string.music_provider_youtube_music
    MusicApi.DEEZER -> R.string.music_provider_deezer
    MusicApi.TIDAL -> R.string.music_provider_tidal
    MusicApi.AMAZON_MUSIC -> R.string.music_provider_amazon_music
    MusicApi.BOOMPLAY -> R.string.music_provider_boomplay
}
