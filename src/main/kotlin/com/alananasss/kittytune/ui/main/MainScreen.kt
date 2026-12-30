@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.ui.input.pointer.onPointerEvent

import com.alananasss.kittytune.ui.common.notePointerPresses
import com.alananasss.kittytune.ui.profile.openArtistRelease
import com.alananasss.kittytune.ui.profile.showArtistReleaseOptions
import androidx.compose.animation.*
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.alananasss.kittytune.core.str
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.savedstate.read
import androidx.compose.foundation.layout.*
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.alananasss.kittytune.ui.common.clearance
import androidx.compose.material3.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alananasss.kittytune.ui.common.clearFocusOnEmptyClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.AppWindowState
import com.alananasss.kittytune.data.local.FullPlayerTransitionColor
import com.alananasss.kittytune.ui.home.ChartsViewModel
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.library.LibraryViewModel
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.fullPlayerBackgroundTransitionColor
import com.alananasss.kittytune.ui.player.rememberFullPlayerPalette
import com.alananasss.kittytune.ui.theme.SeeThroughPages
import com.alananasss.kittytune.ui.theme.ThemeState
import com.alananasss.kittytune.ui.theme.panelColor
import com.alananasss.kittytune.ui.theme.wallpaperBackdrop
import com.alananasss.kittytune.ui.common.CoverViewerOverlay

/**
 * Desktop app shell — Spotify-style three-panel layout in Material 3 Expressive:
 *
 *  ┌────────────┬──────────────────────────────┬───────────────┐
 *  │  Sidebar   │   Content (NavHost + TopBar) │  Now Playing  │
 *  │ (library)  │                              │  (toggleable) │
 *  ├────────────┴──────────────────────────────┴───────────────┤
 *  │                        PlayerBar                          │
 *  └───────────────────────────────────────────────────────────┘
 *
 * Panels are rounded surfaces floating on the window background, separated by
 * small gutters — same structure as the reference, themed with KittyTune colors.
 */

val PanelShape get() = androidx.compose.foundation.shape.RoundedCornerShape(com.alananasss.kittytune.ui.theme.PanelLook.corners.dp)
val PANEL_GUTTER: Int get() = com.alananasss.kittytune.ui.theme.PanelLook.gap

/**
 * How long the centre panel takes to hand over between the lyrics and everything else.
 *
 * Shorter than the panels' own springs: this is one rectangle's contents changing, not an edge
 * travelling, and a fade that outlasts the click reads as lag rather than as motion.
 */
private const val SHEET_SWAP_MS = 260

/** How long the side being left takes to fade: a shorter beat than the arrival, so the two do not overlap. */
private const val SHEET_EXIT_MS = 120

/** How long the full player takes to arrive and to leave: see [FullPlayerShapeTransition]. */
private const val FULLSCREEN_ENTER_MS = FullPlayerShapeTransition.ENTER_MS
private const val FULLSCREEN_EXIT_MS = FullPlayerShapeTransition.EXIT_MS

/** The longest the full player is given to get ready before its transition starts regardless. */
private const val FULLSCREEN_WARMUP_CAP_NS = 400_000_000L

/** The full player's alpha before it fades in: drawn, so that its pictures reach the GPU, but not seen. */
private const val PLAYER_HIDDEN_ALPHA = 1f / 255f

/** Points of the transition whose shapes are drawn, hidden, while the full player gets ready. */
private val FULLSCREEN_WARM_PROGRESS = floatArrayOf(0.25f, 0.5f, 0.7f, 0.85f, 0.95f)

/**
 * Waits until three frames in a row have come at the screen's own pace, or until [FULLSCREEN_WARMUP_CAP_NS] has
 * gone by.
 *
 * The pace is the shortest frame seen so far (a frame under 2.5 ms is two presents in a row, not a frame), and a
 * frame is at that pace when it is under 1.6 times as long: 6.7 ms at 240 Hz, 27 ms at 60 Hz. A fixed 25 ms let the
 * first way in start on frames of 22 ms, at 240 Hz, with a 37 ms one right behind.
 */
private suspend fun awaitSettledFrames(drawnSize: () -> Size) {
    val start = withFrameNanos { it }
    var last = start
    var size = Size.Zero
    var shortest = Long.MAX_VALUE
    var calm = 0
    while (true) {
        val now = withFrameNanos { it }
        if (now - start >= FULLSCREEN_WARMUP_CAP_NS) return
        val currentSize = drawnSize()
        if (currentSize != size) {
            size = currentSize
            last = now
            shortest = Long.MAX_VALUE
            calm = 0
        }
        val frame = now - last
        if (size.isEmpty() || frame < 2_500_000L) continue
        last = now
        shortest = minOf(frame, shortest)
        calm = if (frame * 10 < shortest * 16) calm + 1 else 0
        if (calm >= 3) return
    }
}

@Composable
fun MainScreen(
    playerViewModel: PlayerViewModel = viewModel { PlayerViewModel(AppInstance.application) },
) {
    // Leaving MAIN cancels work and drops the state of every account screen.
    val accountOwner = remember {
        object : androidx.lifecycle.ViewModelStoreOwner {
            override val viewModelStore = androidx.lifecycle.ViewModelStore()
        }
    }
    androidx.compose.runtime.DisposableEffect(accountOwner) {
        onDispose { accountOwner.viewModelStore.clear() }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides accountOwner
    ) {
        MainAccountScreen(playerViewModel)
    }
}

@Composable
private fun MainAccountScreen(playerViewModel: PlayerViewModel) {
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: composition start")
    com.alananasss.kittytune.ui.debug.TraceRecompositions("MainScreen")
    val homeViewModel: HomeViewModel = viewModel { HomeViewModel(AppInstance.application) }
    val chartsViewModel: ChartsViewModel = viewModel { ChartsViewModel(AppInstance.application) }
    val libraryViewModel: LibraryViewModel = viewModel { LibraryViewModel(AppInstance.application) }
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: view models created")
    LaunchedEffect(playerViewModel) { playerViewModel.resetAccountProfile() }
    val windowFocused = com.alananasss.kittytune.core.LocalWindowFocused.current
    LaunchedEffect(windowFocused) { if (windowFocused) libraryViewModel.refreshPlaylistsIfStale() }

    val navController = rememberNavController()
    // A notice's button can ask for a settings row (issue #128): show settings, the row glows there.
    LaunchedEffect(navController) {
        com.alananasss.kittytune.ui.profile.SettingsNavigation.openRequests.collect {
            if (navController.currentDestination?.route != "settings") navController.navigate("settings")
        }
    }
    val playerPrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    val hiddenPanelTabs by playerPrefs.hiddenPanelTabsFlow().collectAsState(initial = playerPrefs.getHiddenPanelTabs())
    val devicesPanelTabEnabled = com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_DEVICES !in hiddenPanelTabs
    var showNowPlayingPanel by remember { mutableStateOf(playerPrefs.getRightPanelOpen()) }
    var nowPlayingTab by remember { mutableStateOf(NowPlayingTab.TRACK) }
    // The panel's tabs keep a history of their own for the mouse's side buttons.
    LaunchedEffect(nowPlayingTab) { PanelHistory.noteTab(nowPlayingTab) }
    LaunchedEffect(PanelHistory.movedTick) {
        if (PanelHistory.movedTick > 0) nowPlayingTab = PanelHistory.present.tab
    }


    // Close full-screen lyrics when navigation happens (e.g. sidebar click)
    val backStackEntry by navController.currentBackStackEntryAsState()
    androidx.compose.runtime.LaunchedEffect(backStackEntry) {
        playerViewModel.showLyricsSheet = false
        // An empty search left open does not follow you around: leaving home closes it.
        val route = backStackEntry?.destination?.route
        if (route != null && route != "home" && homeViewModel.isSearching && homeViewModel.searchQuery.isBlank()) {
            homeViewModel.clearSearch()
        }
    }

    androidx.compose.runtime.LaunchedEffect(
        backStackEntry,
        homeViewModel.isSearching,
        homeViewModel.searchQuery,
        playerViewModel.showLyricsSheet,
        playerViewModel.currentTrack,
    ) {
        val kind: com.alananasss.kittytune.data.discord.DiscordBrowsingKind
        val detail: String?
        if (playerViewModel.showLyricsSheet) {
            kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.LYRICS
            detail = playerViewModel.currentTrack?.title
        } else if (homeViewModel.isSearching) {
            kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.SEARCHING
            detail = homeViewModel.searchQuery.trim().takeIf { it.isNotEmpty() }
        } else {
            val route = backStackEntry?.destination?.route.orEmpty()
            when {
                route.startsWith("charts") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.CHARTS
                    detail = null
                }
                route.startsWith("feed") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.FEED
                    detail = null
                }
                route.startsWith("genres") || route.startsWith("genre_detail") || route.startsWith("genre_playlists") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.GENRES
                    detail = null
                }
                route.startsWith("new_releases") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.NEW_RELEASES
                    detail = null
                }
                route.startsWith("upload") || route.startsWith("edit_track") || route.startsWith("studio") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.UPLOAD
                    detail = null
                }
                route.startsWith("recognition") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.RECOGNITION
                    detail = null
                }
                route.startsWith("listening_stats") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.STATS
                    detail = null
                }
                route.startsWith("music_passport") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.PASSPORT
                    detail = null
                }
                route.startsWith("recaps") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.RECAPS
                    detail = null
                }
                route.startsWith("wrapped_hub") || route.startsWith("yearly_playback") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.WRAPPED
                    detail = null
                }
                route.startsWith("equalizer") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.EQUALIZER
                    detail = null
                }
                route.startsWith("together") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.TOGETHER
                    detail = null
                }
                route.startsWith("profile") || route.startsWith("followers") || route.startsWith("followings") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.PROFILE
                    detail = null
                }
                route.startsWith("playlist_detail") || route.startsWith("playlist_fans") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.PLAYLIST
                    detail = null
                }
                route.startsWith("history") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.HISTORY
                    detail = null
                }
                route.startsWith("settings") || route.startsWith("sync_settings") || route.startsWith("proxy_settings") ||
                    route.startsWith("provider_order") || route.startsWith("qobuz_settings") ||
                    route.startsWith("tidal_settings") || route.startsWith("deezer_settings") ||
                    route.startsWith("color_palette") || route.startsWith("player_design") || route.startsWith("credits") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.SETTINGS
                    detail = null
                }
                route.startsWith("music_import") -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.IMPORT
                    detail = null
                }
                else -> {
                    kind = com.alananasss.kittytune.data.discord.DiscordBrowsingKind.HOME
                    detail = null
                }
            }
        }
        playerViewModel.updateDiscordBrowsingContext(kind, detail)
    }

    // Same navigation protocol as the Android MainScreen: PlayerViewModel exposes
    // destination ids ("likes", "profile:<id>", numeric playlist ids, ...) that we
    // translate into NavHost routes.
    // Somewhere asked for from outside the window, such as a message notification that was clicked.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.alananasss.kittytune.core.PendingNavigation.target.collect { target ->
            if (target != null) {
                playerViewModel.navigateToPlaylistId = target
                com.alananasss.kittytune.core.PendingNavigation.target.value = null
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(playerViewModel.navigateToPlaylistId) {
        playerViewModel.navigateToPlaylistId?.let { requested ->
            // A part of a longer playlist opens as that playlist, the one the library shows (issue #128).
            val destinationId = requested.toLongOrNull()
                ?.let { com.alananasss.kittytune.data.PlaylistPartsStore.headOf(it)?.toString() } ?: requested
            // the Kitty pet window's "settings": settings, opened on the pet's page
            if (destinationId == "pet_settings") {
                com.alananasss.kittytune.ui.profile.SettingsNavigation.go(com.alananasss.kittytune.ui.profile.SettingsSubPage.PET.place)
            }
            // the "what's new" carousel's Discord slide: settings, opened on the Discord page
            if (destinationId == "discord_settings") {
                com.alananasss.kittytune.ui.profile.SettingsNavigation.go(com.alananasss.kittytune.ui.profile.SettingsSubPage.SOURCES_DISCORD.place)
            }
            if (destinationId == "download_settings") {
                com.alananasss.kittytune.ui.profile.SettingsNavigation.go(com.alananasss.kittytune.ui.profile.SettingsSubPage.STORAGE_DOWNLOADS.place)
            }
            val targetRoute = when {
                destinationId == "pet_settings" || destinationId == "discord_settings" || destinationId == "download_settings" || destinationId == "settings" -> "settings"
                destinationId == "history" -> "history"
                    destinationId == "alarms" -> "alarms"
                destinationId == "home" || destinationId == "search" -> "home"
                destinationId == "charts" -> "charts"
                destinationId == "upload" -> "upload"
                destinationId == "studio" -> "studio"
                destinationId == "recognition" -> "recognition"
                destinationId == "recognition_history" -> "recognition_history"
                destinationId == "credits" -> "credits"
                destinationId == "wrapped_hub" -> "wrapped_hub"
                destinationId.startsWith("yearly_playback") -> destinationId
                destinationId == "together" -> "together_home"
                destinationId == "messages" -> "messages"
                destinationId == "notifications" -> "notifications"
                destinationId.startsWith("chat:") -> "chat/${java.net.URLEncoder.encode(destinationId.removePrefix("chat:"), "UTF-8")}"
                destinationId.startsWith("together:") -> "together/${destinationId.removePrefix("together:")}"
                destinationId.startsWith("studio_insights/") -> destinationId
                destinationId.startsWith("edit_track:") -> "edit_track/${destinationId.removePrefix("edit_track:")}"
                destinationId.startsWith("profile:") -> {
                    val target = destinationId.removePrefix("profile:")
                    "profile/${java.net.URLEncoder.encode(target, "UTF-8")}"
                }
                // External catalog artist profiles route to the redesigned profile screen.
                destinationId.startsWith("spotify_artist:") -> "profile/${java.net.URLEncoder.encode(destinationId.removePrefix("spotify_artist:"), "UTF-8")}"
                destinationId.startsWith("spotify:artist:") -> "profile/${java.net.URLEncoder.encode(com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(destinationId), "UTF-8")}"
                destinationId.startsWith("deezer:artist:") || destinationId.startsWith("deezer_artist:") ||
                    destinationId.startsWith("tidal:artist:") || destinationId.startsWith("tidal_artist:") ||
                    destinationId.startsWith("qobuz:artist:") || destinationId.startsWith("qobuz_artist:") ->
                    "profile/${java.net.URLEncoder.encode(destinationId, "UTF-8")}"
                destinationId.startsWith("profile_collection:") -> encodeProfileCollectionRoute(destinationId)
                destinationId.startsWith("tag:") -> "tag/${java.net.URLEncoder.encode(destinationId.removePrefix("tag:"), "UTF-8")}"
                destinationId.startsWith("track_detail:") -> "track_detail/${destinationId.removePrefix("track_detail:")}"
                destinationId.startsWith("playlist_fans/") -> destinationId
                destinationId.startsWith("soundcloud:system-playlists:") -> wrappedPlaylistDetailRoute(destinationId)
                else -> "playlist_detail/${java.net.URLEncoder.encode(destinationId, "UTF-8")}"
            }

            if (destinationId == "expanded_queue") {
                showNowPlayingPanel = true
                playerPrefs.setRightPanelOpen(true)
                nowPlayingTab = NowPlayingTab.QUEUE
            } else {
                playerViewModel.isPlayerExpanded = false
                playerViewModel.showLyricsSheet = false
                if (!isSameRoute(navController, targetRoute)) {
                    navController.navigate(targetRoute)
                }
                if (destinationId == "search") homeViewModel.activateSearch()
            }
            playerViewModel.onNavigationHandled()
        }
    }

    // The home view model answers a pasted link with either a destination or a
    // track. The desktop has no navigation bus of its own, so those answers are
    // handed to the player, which owns the route protocol (same wiring the
    // Android app does through HomeScreen).
    androidx.compose.runtime.LaunchedEffect(Unit) {
        homeViewModel.navigateTo.collect { route ->
            playerViewModel.navigateToPlaylistId = desktopHomeDestination(route)
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.alananasss.kittytune.core.TogetherUriRequests.requests.collect { code ->
            playerViewModel.pendingTogetherInviteCode = code
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.alananasss.kittytune.core.SoundCloudLinkRequests.requests.collect { url ->
            homeViewModel.openSoundCloudLink(url)
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        homeViewModel.playTrack.collect { track ->
            playerViewModel.playPlaylist(listOf(track), 0)
        }
    }

    androidx.compose.runtime.LaunchedEffect(playerViewModel.showEqualizerScreen) {
        if (playerViewModel.showEqualizerScreen) {
            playerViewModel.showEqualizerScreen = false
            if (navController.currentDestination?.route != "equalizer") {
                navController.navigate("equalizer")
            }
        }
    }

    var showShortcutsDialog by remember { mutableStateOf(false) }

    // Sync the user's SoundCloud followings into the local DB at app startup.
    // This enables the social proof "liked by" feature in the player to correctly
    // detect followed users among track likers (same as Android KittyTune).
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.alananasss.kittytune.data.DownloadManager.refreshFollowings()
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {

        var gPressedTime = 0L
        var lastShortcutTime = 0L
        var lastShortcutKey: androidx.compose.ui.input.key.Key? = null
        com.alananasss.kittytune.core.GlobalShortcutDispatcher.keyEvents.collect { event ->
            if (event.type == KeyEventType.KeyDown) {
                if (com.alananasss.kittytune.core.TextInputTracker.isFocused()) return@collect

                val debounceNow = System.currentTimeMillis()
                // Mute must respond to every deliberate rapid tap; OS key-repeat while holding M is filtered in Main.kt.
                if (event.key != Key.M && debounceNow - lastShortcutTime < 250 && event.key == lastShortcutKey) return@collect
                lastShortcutTime = debounceNow
                lastShortcutKey = event.key

                val isShift = event.isShiftPressed
                val isCtrl = event.isCtrlPressed
                val isAlt = event.isAltPressed
                val isMeta = event.isMetaPressed
                val noModifiers = !isShift && !isCtrl && !isAlt && !isMeta

                if (noModifiers && event.key == Key.Escape) {
                    if (playerViewModel.showEqualizerScreen) {
                        playerViewModel.showEqualizerScreen = false
                        return@collect
                    }
                    if (navController.currentDestination?.route == "equalizer") {
                        navController.popBackStack()
                        return@collect
                    }
                }

                val now = System.currentTimeMillis()

                if (noModifiers && event.key == Key.G) {
                    gPressedTime = now
                    return@collect
                }

                val isGSequence = (now - gPressedTime) < 1000 // 1 second window
                
                if (isGSequence && noModifiers) {
                    when (event.key) {
                        Key.L -> navController.navigate("playlist_detail/likes")
                        Key.C -> navController.navigate("home") // Actually, navigating to library root? I'll use home for now. Or maybe there is no library route, Sidebar has it.
                        Key.H -> navController.navigate("history")
                        Key.S -> navController.navigate("feed")
                        Key.P -> {
                            val selfId = playerViewModel.currentUserId.takeIf { it != 0L }?.toString()
                            if (selfId != null) navController.navigate("profile/$selfId")
                        }
                    }
                    gPressedTime = 0L
                    return@collect
                }
                
                gPressedTime = 0L

                if (!isCtrl && !isAlt && !isMeta) {
                    val char = event.utf16CodePoint.toChar()
                    val numberSeekFraction = when {
                        event.key == Key.Zero || event.key == Key.NumPad0 || char == '0' || char == 'à' -> 0.0
                        event.key == Key.One || event.key == Key.NumPad1 || char == '1' || char == '&' -> 0.1
                        event.key == Key.Two || event.key == Key.NumPad2 || char == '2' || char == 'é' -> 0.2
                        event.key == Key.Three || event.key == Key.NumPad3 || char == '3' || char == '"' -> 0.3
                        event.key == Key.Four || event.key == Key.NumPad4 || char == '4' || char == '\'' -> 0.4
                        event.key == Key.Five || event.key == Key.NumPad5 || char == '5' || char == '(' -> 0.5
                        event.key == Key.Six || event.key == Key.NumPad6 || char == '6' || char == '-' -> 0.6
                        event.key == Key.Seven || event.key == Key.NumPad7 || char == '7' || char == 'è' -> 0.7
                        event.key == Key.Eight || event.key == Key.NumPad8 || char == '8' || char == '_' -> 0.8
                        event.key == Key.Nine || event.key == Key.NumPad9 || char == '9' || char == 'ç' -> 0.9
                        else -> null
                    }
                    if (numberSeekFraction != null) {
                        val duration = playerViewModel.uiDuration
                        if (duration > 0) {
                            playerViewModel.seekTo((duration * numberSeekFraction).toLong())
                        }
                        return@collect
                    }
                }

                if (isShift && noModifiers.not()) {
                    // Only shift pressed
                    if (isShift && !isCtrl && !isAlt && !isMeta) {
                        when (event.key) {
                            Key.DirectionRight -> playerViewModel.playNext()
                            Key.DirectionLeft -> playerViewModel.smartPrevious()
                            Key.L -> playerViewModel.toggleRepeatMode()
                            Key.S -> playerViewModel.toggleShuffle()
                            Key.DirectionDown -> playerViewModel.volumeDown()
                            Key.DirectionUp -> playerViewModel.volumeUp()
                        }
                    }
                } else if (noModifiers) {
                    when (event.key) {
                        Key.Spacebar -> playerViewModel.togglePlayPause()
                        Key.DirectionRight -> playerViewModel.seekTo((playerViewModel.uiCurrentPosition + 5000).coerceAtMost(playerViewModel.uiDuration))
                        Key.DirectionLeft -> playerViewModel.seekTo((playerViewModel.uiCurrentPosition - 5000).coerceAtLeast(0))
                        Key.L -> playerViewModel.toggleLike()
                        Key.R -> {
                            playerViewModel.uiCurrentTrack?.let { playerViewModel.repostTrack(it, null) }
                        }
                        Key.S -> {
                            navController.navigate("home")
                            homeViewModel.activateSearch()
                        }
                        Key.M -> playerViewModel.toggleMute()
                        Key.P -> {
                            val track = playerViewModel.uiCurrentTrack
                            if (track != null) {
                                navController.navigate("track_detail/${track.id}")
                            }
                        }
                        Key.H -> showShortcutsDialog = true
                        Key.Q -> {
                            if (showNowPlayingPanel && nowPlayingTab == NowPlayingTab.QUEUE) {
                                showNowPlayingPanel = false
                                playerPrefs.setRightPanelOpen(false)
                            } else {
                                showNowPlayingPanel = true
                                playerPrefs.setRightPanelOpen(true)
                                nowPlayingTab = NowPlayingTab.QUEUE
                            }
                        }
                    }
                }
            }
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    // The mouse's side buttons, on the root so they work wherever the pointer happens to be.
    val historyNavigator = rememberHistoryNavigator(navController, playerViewModel, homeViewModel)
    com.alananasss.kittytune.core.BackHandler(
        enabled = com.alananasss.kittytune.ui.profile.isSettingsRoute(backStackEntry?.destination?.route) &&
            historyNavigator.canGoBack,
        isNavigationFallback = true,
        onBack = historyNavigator::back,
    )

    val playerBarStyle by playerPrefs.playerBarStyleFlow().collectAsState(initial = playerPrefs.getPlayerBarStyle())
    val isBarFloating = playerBarStyle == com.alananasss.kittytune.data.local.PlayerBarStyle.FLOATING
    val barOverlay = remember { com.alananasss.kittytune.ui.common.PlayerBarOverlay() }
    LaunchedEffect(isBarFloating) { if (!isBarFloating) barOverlay.bounds = null }

    val playerBarModifier = when (playerBarStyle) {
        com.alananasss.kittytune.data.local.PlayerBarStyle.FLOATING -> Modifier.fillMaxWidth()
        com.alananasss.kittytune.data.local.PlayerBarStyle.ROUNDED -> Modifier
            .fillMaxWidth()
            .padding(top = PANEL_GUTTER.dp)
        com.alananasss.kittytune.data.local.PlayerBarStyle.DEFAULT -> Modifier
            .fillMaxWidth()
            .padding(top = PANEL_GUTTER.dp)
    }
    val playerBar: @Composable (Modifier) -> Unit = { barModifier ->
    PlayerBar(
        playerViewModel = playerViewModel,
        onToggleNowPlaying = {
            val next = !showNowPlayingPanel
            showNowPlayingPanel = next
            playerPrefs.setRightPanelOpen(next)
        },
        onOpenQueue = {
            if (showNowPlayingPanel && nowPlayingTab == NowPlayingTab.QUEUE) {
                showNowPlayingPanel = false
                playerPrefs.setRightPanelOpen(false)
            } else {
                showNowPlayingPanel = true
                playerPrefs.setRightPanelOpen(true)
                nowPlayingTab = NowPlayingTab.QUEUE
            }
        },
        onOpenLyrics = {
            playerViewModel.showLyricsSheet = !playerViewModel.showLyricsSheet
        },
        onOpenDevices = if (devicesPanelTabEnabled) {
            {
                if (showNowPlayingPanel && nowPlayingTab == NowPlayingTab.DEVICES) {
                    showNowPlayingPanel = false
                    playerPrefs.setRightPanelOpen(false)
                } else {
                    showNowPlayingPanel = true
                    playerPrefs.setRightPanelOpen(true)
                    nowPlayingTab = NowPlayingTab.DEVICES
                }
            }
        } else null,
        onOpenSyncSettings = {
            navController.navigate("sync_settings") {
                launchSingleTop = true
            }
        },
        // Straight to the big one, which is what he asked for: "I think you can do this when you click
        // on it, the player opens in full." The lyrics button beside it still opens the panel-sized
        // lyrics, which has its own way up here (issue #33).
        onOpenFullPlayer = { playerViewModel.isLyricsFullScreen = true },
        isNowPlayingOpen = showNowPlayingPanel && nowPlayingTab != NowPlayingTab.QUEUE && nowPlayingTab != NowPlayingTab.DEVICES,
        isQueueOpen = showNowPlayingPanel && nowPlayingTab == NowPlayingTab.QUEUE,
        isDevicesOpen = showNowPlayingPanel && nowPlayingTab == NowPlayingTab.DEVICES,
        modifier = barModifier,
        onBarPlaced = if (isBarFloating) { coordinates ->
            if (coordinates.isAttached) {
                barOverlay.bounds = coordinates.boundsInWindow()
            }
        } else null,
    )
    }

    // Everything below is covered while the full player is open: it is opaque and fills the window. Its own moving
    // parts — the "My Wave" card, the player bar's wave and playhead, the playing bars, canvas videos — kept running
    // underneath all the same, and with the full player's they had the window redrawn well past the screen's own
    // needs. They are told they are unseen once the full player has finished coming in, and seen again the moment it
    // starts going, so its fade in and out still shows them moving (issue #33).
    val windowSeen = com.alananasss.kittytune.core.LocalWindowSeen.current
    // The full player's shape transition. Declared up here because the app itself takes part in it: it is what
    // shows through the shape, and it settles from 1.0 to 0.94 inside it as the shape closes.
    val fullPlayerTransition = remember { FullPlayerShapeTransition() }
    val reveal = fullPlayerTransition.progress
    // The shapes are built and the drawing code run once off the UI thread now, not on the first way in.
    LaunchedEffect(playerViewModel.fullPlayerTransitionEnabled) {
        if (!playerViewModel.fullPlayerTransitionEnabled) return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { FullPlayerShapeTransition.prewarm() }
        }
    }
    // Set by the full player's own transition below, once it has finished coming in: a fixed delay from the click
    // could run out while the first way in was still waiting for the player to be ready, and pause the app showing
    // through the shape.
    var coveredByFullPlayer by remember { mutableStateOf(false) }
    androidx.compose.runtime.CompositionLocalProvider(
        com.alananasss.kittytune.ui.common.LocalPlayerBarOverlay provides barOverlay.takeIf { isBarFloating },
        com.alananasss.kittytune.core.LocalWindowSeen provides (windowSeen && !coveredByFullPlayer),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                fullPlayerTransition.applyContentScale(this, reveal.value)
            }
            .notePointerPresses()
            .mouseHistoryButtons(historyNavigator)
            .clearFocusOnEmptyClick(focusManager) {
                if (homeViewModel.isSearching && homeViewModel.searchQuery.isBlank()) {
                    homeViewModel.isSearching = false
                }
            }
            .wallpaperBackdrop(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(PANEL_GUTTER.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f)
        ) {
            // Full-screen library replaces the sidebar + content panels but always
            // stops before the Now Playing panel (rendered after this block).
            if (libraryViewModel.isLibraryFullScreen) {
                Box(Modifier.weight(1f).fillMaxSize()) {
                    LibraryPanel(
                        libraryViewModel = libraryViewModel,
                        playerViewModel = playerViewModel,
                        fullScreen = true,
                        onImport = {
                            libraryViewModel.isLibraryFullScreen = false
                            playerViewModel.showLyricsSheet = false
                            navController.navigate("music_import")
                        },
                        onHistory = {
                            libraryViewModel.isLibraryFullScreen = false
                            playerViewModel.showLyricsSheet = false
                            navController.navigate("history")
                        },
                        onUpload = {
                            libraryViewModel.isLibraryFullScreen = false
                            playerViewModel.showLyricsSheet = false
                            navController.navigate("upload")
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (!playerViewModel.isLyricsFullScreen) {
                        com.alananasss.kittytune.ui.together.WindowedTogetherReactionOverlay(Modifier.matchParentSize())
                    }
                }
            } else {

            var draggingSidebar by remember { mutableStateOf(false) }
            val isHoverExpandEnabled by playerPrefs.sidebarHoverExpandFlow().collectAsState(initial = playerPrefs.isSidebarHoverExpandEnabled())
            var isSidebarHovered by remember { mutableStateOf(false) }
            val hoverScope = rememberCoroutineScope()
            var exitHoverJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            var wasHoverExpandedOnDragStart by remember { mutableStateOf(false) }
            var isHoverSuppressedUntilExit by remember { mutableStateOf(false) }

            val isHoverExpanded = libraryViewModel.isSidebarCollapsed && isHoverExpandEnabled && !isHoverSuppressedUntilExit &&
                    (isSidebarHovered || libraryViewModel.isSidebarPopupOpen || (draggingSidebar && wasHoverExpandedOnDragStart))

            // Keep hover active while a popup/dropdown is open, and grant a 600ms grace period on close
            // so that if the cursor is still resting on the sidebar, it stays open.
            LaunchedEffect(libraryViewModel.isSidebarPopupOpen) {
                if (libraryViewModel.isSidebarPopupOpen) {
                    exitHoverJob?.cancel()
                    exitHoverJob = null
                    isSidebarHovered = true
                } else if (isSidebarHovered) {
                    exitHoverJob?.cancel()
                    exitHoverJob = hoverScope.launch {
                        kotlinx.coroutines.delay(600L)
                        isSidebarHovered = false
                    }
                }
            }

            val targetSidebarWidth =
                if (libraryViewModel.isSidebarCollapsed && !isHoverExpanded) com.alananasss.kittytune.ui.library.SIDEBAR_COLLAPSED_WIDTH
                else libraryViewModel.sidebarWidth
            // Keep the displayed width in sync with the drag so the spring can start there on release.
            val animatedSidebarWidth by androidx.compose.animation.core.animateDpAsState(
                targetValue = targetSidebarWidth.dp,
                animationSpec = if (draggingSidebar) {
                    androidx.compose.animation.core.snap()
                } else {
                    androidx.compose.animation.core.spring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                    )
                },
                label = "sidebarWidth"
            )

            // The hover detection wraps both the sidebar and the resize handle with full height so that the cursor
            // can move anywhere on the left panel or cross the handle gap without triggering an unexpected exit.
            // When exiting, a 400 ms grace period prevents jittery collapse when swiping across boundaries.
            // The sidebar's own rows end above a floating bar; its card still reaches the bottom behind it.
            val sidebarOverlap = com.alananasss.kittytune.ui.common.rememberPlayerBarOverlap()
            val sidebarClearance = sidebarOverlap.clearance()
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(sidebarOverlap.modifier)
                    .pointerInput(isHoverExpandEnabled) {
                        if (!isHoverExpandEnabled) return@pointerInput
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                when (event.type) {
                                    androidx.compose.ui.input.pointer.PointerEventType.Enter,
                                    androidx.compose.ui.input.pointer.PointerEventType.Move -> {
                                        exitHoverJob?.cancel()
                                        exitHoverJob = null
                                        if (!isHoverSuppressedUntilExit && !isSidebarHovered) {
                                            isSidebarHovered = true
                                        }
                                    }
                                    androidx.compose.ui.input.pointer.PointerEventType.Exit -> {
                                        isHoverSuppressedUntilExit = false
                                        if (!libraryViewModel.isSidebarPopupOpen && !draggingSidebar) {
                                            exitHoverJob?.cancel()
                                            exitHoverJob = hoverScope.launch {
                                                kotlinx.coroutines.delay(400L)
                                                isSidebarHovered = false
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                Row(modifier = Modifier.fillMaxHeight().padding(bottom = sidebarClearance)) {

            // When hover-expand is active for the collapsed sidebar, hovering expands the panel
            // directly to show the real labels. Tooltips are suppressed so that popup scenes
            // are not spawned and destroyed in quick succession.
            val suppressTooltips = isHoverExpandEnabled && libraryViewModel.isSidebarCollapsed
            androidx.compose.runtime.CompositionLocalProvider(
                com.alananasss.kittytune.ui.common.LocalSuppressTooltips provides suppressTooltips
            ) {
                Sidebar(
                    navController = navController,
                    libraryViewModel = libraryViewModel,
                    playerViewModel = playerViewModel,
                    homeViewModel = homeViewModel,
                    onToggleCollapse = {
                        val isVisuallyCollapsed = animatedSidebarWidth < ((libraryViewModel.sidebarWidth + com.alananasss.kittytune.ui.library.SIDEBAR_COLLAPSED_WIDTH) / 2).dp
                        if (isVisuallyCollapsed) {
                            isHoverSuppressedUntilExit = false
                            libraryViewModel.expandSidebar()
                        } else {
                            isHoverSuppressedUntilExit = true
                            exitHoverJob?.cancel()
                            exitHoverJob = null
                            isSidebarHovered = false
                            libraryViewModel.collapseSidebar()
                        }
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(animatedSidebarWidth)
                )
                com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: sidebar composed")
            }

            // Resize handle: drag to resize the library, drag far left to snap it
            // into the icon rail. Shows a divider line on hover, like the reference.
            val handleInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val handleHovered by handleInteraction.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(PANEL_GUTTER.dp)
                    .hoverable(handleInteraction)
                    .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeEastWest)
                    .draggable(
                        orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                        state = androidx.compose.foundation.gestures.rememberDraggableState { deltaPx ->
                            libraryViewModel.sidebarDragBy(
                                deltaDp = with(density) { deltaPx.toDp().value },
                                isHoverExpanded = wasHoverExpandedOnDragStart
                            )
                        },
                        onDragStarted = {
                            wasHoverExpandedOnDragStart = isHoverExpanded
                            draggingSidebar = true
                            exitHoverJob?.cancel()
                            exitHoverJob = null
                            libraryViewModel.sidebarDragStart(isHoverExpanded = isHoverExpanded)
                        },
                        onDragStopped = {
                            val wasHover = wasHoverExpandedOnDragStart
                            draggingSidebar = false
                            wasHoverExpandedOnDragStart = false
                            libraryViewModel.sidebarDragEnd(keepCollapsed = wasHover)
                            if (wasHover && !libraryViewModel.isSidebarPopupOpen) {
                                exitHoverJob?.cancel()
                                exitHoverJob = hoverScope.launch {
                                    kotlinx.coroutines.delay(400L)
                                    isSidebarHovered = false
                                }
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (handleHovered || draggingSidebar) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = if (draggingSidebar) 0.5f else 0.25f),
                                androidx.compose.foundation.shape.RoundedCornerShape(1.dp)
                            )
                    )
                }
            }

                } // End Row inside hover Box
            } // End hover detection Box

            // The lyrics screen and the whole NavHost are the two branches of one `if`, so opening
            // the lyrics takes every destination out of the composition. `rememberSaveable` state
            // inside them — every list's scroll position included — was registered in a holder that
            // went away with the branch, so coming back rebuilt each screen from scratch and every
            // tab reopened at the top (issue #33). Holding the branch state here, above the `if`,
            // is what lets it survive the swap.
            val branchStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            Surface(
                modifier = Modifier.weight(1f),
                shape = PanelShape,
                color = panelColor(),
            ) {
                SeeThroughPages {
                // The words arrive rather than replace (issue #33).
                //
                // "I think it would be nice to do this for the entire interface, for opening text, etc."
                //
                // A fade with a little depth, and the size snapped: the two branches are the same
                // rectangle, so there is nothing to resize, and animating the size would only make the
                // whole window breathe. The state holder stays outside this, which is what lets the
                // NavHost keep every list's scroll position across the swap — it survived the plain `if`
                // and it survives being cross-faded for the same reason.
                androidx.compose.animation.AnimatedContent(
                    targetState = playerViewModel.showLyricsSheet,
                    // The outgoing side leaves quickly and the incoming one starts just after, easing out: both
                    // at full length at once smeared two busy screens into each other (issue #33, round 5).
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(
                            androidx.compose.animation.core.tween(
                                SHEET_SWAP_MS, delayMillis = SHEET_EXIT_MS / 2,
                                easing = androidx.compose.animation.core.LinearOutSlowInEasing,
                            )
                        ) + androidx.compose.animation.scaleIn(
                            androidx.compose.animation.core.tween(
                                SHEET_SWAP_MS + SHEET_EXIT_MS / 2,
                                easing = androidx.compose.animation.core.LinearOutSlowInEasing,
                            ),
                            initialScale = 0.97f,
                        )) togetherWith androidx.compose.animation.fadeOut(
                            androidx.compose.animation.core.tween(SHEET_EXIT_MS)
                        ) using androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                            androidx.compose.animation.core.snap()
                        }
                    },
                    label = "lyricsSheet",
                ) { showLyrics ->
                if (showLyrics) {
                    com.alananasss.kittytune.ui.player.lyrics.LyricsScreen(
                        viewModel = playerViewModel,
                        onClose = { playerViewModel.showLyricsSheet = false }
                    )
                } else branchStateHolder.SaveableStateProvider("main_content") {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.alananasss.kittytune.ui.common.LocalMainNavigationVisible provides true,
                    ) {
                    Column(Modifier.fillMaxSize()) {
                        MainTopBar(
                            navController = navController,
                            homeViewModel = homeViewModel,
                            playerViewModel = playerViewModel,
                            historyNavigator = historyNavigator,
                            isRightPanelOpen = showNowPlayingPanel,
                            onToggleRightPanel = {
                                val next = !showNowPlayingPanel
                                showNowPlayingPanel = next
                                playerPrefs.setRightPanelOpen(next)
                            }
                        )
                        val navSlidePx = with(androidx.compose.ui.platform.LocalDensity.current) { NavSlideDistance.roundToPx() }
                        NavHost(
                            navController = navController,
                        startDestination = "home",
                        modifier = Modifier.weight(1f),
                        enterTransition = { navEnter(navSlidePx) },
                        exitTransition = { navExit(navSlidePx) },
                        popEnterTransition = { navPopEnter(navSlidePx) },
                        popExitTransition = { navPopExit(navSlidePx) },
                    ) {
                        composable("home") {
                            HomeContent(
                                homeViewModel = homeViewModel,
                                chartsViewModel = chartsViewModel,
                                playerViewModel = playerViewModel,
                                navController = navController,
                            )
                            com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: home composed")
                        }
                        composable("genres") {
                            com.alananasss.kittytune.ui.home.GenresScreen(
                                onNavigate = { dest -> navController.navigate(dest) },
                                playerViewModel = playerViewModel,
                            )
                        }
                        // One category, rendered from SoundCloud's own sections API — the same request their
                        // Android client makes, so the shelves are theirs and in their order (issue #33).
                        composable("sdui_category/{title}/{query}") { entry ->
                            val args = entry.arguments
                            val title = runCatching {
                                java.net.URLDecoder.decode(
                                    args?.read { getString("title") } ?: "",
                                    "UTF-8",
                                )
                            }.getOrDefault("")
                            val query = runCatching {
                                java.net.URLDecoder.decode(
                                    args?.read { getString("query") } ?: "",
                                    "UTF-8",
                                )
                            }.getOrDefault("")
                            com.alananasss.kittytune.ui.home.SduiCategoryScreen(
                                title = title,
                                query = query,
                                onNavigate = { dest -> navController.navigate(dest) },
                                playerViewModel = playerViewModel,
                            )
                        }
                        composable("feed") {
                            com.alananasss.kittytune.ui.feed.FeedScreen(
                                playerViewModel = playerViewModel,
                                navController = navController,
                            )
                        }
                        composable("profile") {
                            // Own profile (avatar click / sidebar): resolve to the logged-in user.
                            val selfId = playerViewModel.currentUserId.takeIf { it != 0L }?.toString()
                            if (selfId != null) {
                                com.alananasss.kittytune.ui.profile.ProfileScreen(
                                    userId = selfId,
                                    onBackClick = { navController.popBackStack() },
                                    playerViewModel = playerViewModel,
                                    onNavigate = { id ->
                                        when {
                                            id == "upload" -> navController.navigate("upload")
                                            id == "studio" -> navController.navigate("studio")
                                            id == "history" -> navController.navigate("history")
                                            id == "recognition_history" -> navController.navigate("recognition_history")
                                            id == "listening_stats" -> navController.navigate("listening_stats")
                                            id == "music_passport" -> navController.navigate("music_passport")
                                            id == "wrapped_hub" && playerViewModel.currentUserId != 0L -> navController.navigate("wrapped_hub")
                                            id == "settings" -> navController.navigate("settings")
                                            id.startsWith("profile:") -> {
                                                val target = id.removePrefix("profile:")
                                                if (target.startsWith("spotify:artist:") || target.startsWith("spotify_artist:")) {
                                                    navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(target)}")
                                                } else {
                                                    navController.navigate("profile/${java.net.URLEncoder.encode(target, "UTF-8")}")
                                                }
                                            }
                                            id.startsWith("spotify_artist:") -> navController.navigate("profile/${id.removePrefix("spotify_artist:")}")
                                            id.startsWith("spotify:artist:") -> navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(id)}")
                                            id.startsWith("deezer:artist:") || id.startsWith("deezer_artist:") ||
                                                id.startsWith("tidal:artist:") || id.startsWith("tidal_artist:") ||
                                                id.startsWith("qobuz:artist:") || id.startsWith("qobuz_artist:") ->
                                                navController.navigate("profile/${java.net.URLEncoder.encode(id, "UTF-8")}")
                                            id.startsWith("followers:") -> navController.navigate("followers/${id.removePrefix("followers:")}")
                                            id.startsWith("followings:") -> navController.navigate("followings/${id.removePrefix("followings:")}")
                                            id.startsWith("artist_clips:") -> navController.navigate("artist_clips/${java.net.URLEncoder.encode(id.removePrefix("artist_clips:"), "UTF-8")}")
                                            id.startsWith("profile_collection:") -> navController.navigate(encodeProfileCollectionRoute(id))
                                            id == "messages" -> navController.navigate("messages")
                                            id == "notifications" -> navController.navigate("notifications")
                                            id.startsWith("chat:") -> navController.navigate("chat/${java.net.URLEncoder.encode(id.removePrefix("chat:"), "UTF-8")}")
                                            else -> navController.navigate("playlist_detail/${java.net.URLEncoder.encode(id, "UTF-8")}")
                                        }
                                    }
                                )
                            } else {
                                PlaceholderScreen(com.alananasss.kittytune.core.str("nav_login"))
                            }
                        }
                        composable("notifications") {
                            com.alananasss.kittytune.ui.notifications.NotificationsScreen(
                                playerViewModel = playerViewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("messages") {
                            com.alananasss.kittytune.ui.messages.InboxScreen(
                                playerViewModel = playerViewModel,
                                onOpen = { target -> navController.navigate("chat/${java.net.URLEncoder.encode(target, "UTF-8")}") },
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("chat/{target}") { backStackEntry ->
                            val target = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("target") } }.getOrNull()
                            }?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: ""
                            com.alananasss.kittytune.ui.messages.ConversationScreen(
                                target = target,
                                playerViewModel = playerViewModel,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("settings") {
                            com.alananasss.kittytune.ui.profile.SettingsScreen(
                                navController = navController,
                                onBackClick = null,
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("credits") {
                            com.alananasss.kittytune.ui.profile.CreditsScreen(
                                onBackClick = null
                            )
                        }
                        composable("color_palette") { 
                            com.alananasss.kittytune.ui.profile.ColorPaletteScreen(
                                onBackClick = { navController.popBackStack() }
                            ) 
                        }
                        composable("player_design") {
                            com.alananasss.kittytune.ui.profile.PlayerDesignScreen(
                                playerViewModel = playerViewModel,
                                onBackClick = { navController.popBackStack() }
                            )
                        }
                        composable("home_design") {
                            HomeCustomizerScreen(
                                homeViewModel = homeViewModel,
                                playerViewModel = playerViewModel,
                            )
                        }
                        // The listening statistics screen existed but nothing navigated to it, so
                        // the events being recorded had nowhere to be seen (issue #33).
                        composable("listening_stats") {
                            com.alananasss.kittytune.ui.profile.ListeningStatsScreen(
                                onBackClick = { navController.popBackStack() },
                                onTrackClick = { trackId -> playerViewModel.navigateToTrackDetails(trackId) },
                                onArtistClick = { artist ->
                                    val permalink = artist.permalink
                                    if (artist.source == "spotify" && !permalink.isNullOrBlank()) {
                                        playerViewModel.navigateToSpotifyArtist(permalink.removePrefix("spotify:artist:"))
                                    } else {
                                        // The stats keep the name always and the id only sometimes.
                                        playerViewModel.resolveAndNavigateToArtist(artist.name, artist.artistId)
                                    }
                                },
                                onOpenRecap = { id -> navController.navigate("recap/$id") },
                                onOpenRecaps = { navController.navigate("recaps") },
                            )
                        }
                        composable("music_passport") {
                            com.alananasss.kittytune.ui.profile.passport.MusicPassportScreen(
                                onBackClick = { navController.popBackStack() },
                                currentUser = playerViewModel.currentUser,
                            )
                        }
                        composable("recaps") {
                            com.alananasss.kittytune.ui.profile.recap.RecapsScreen(
                                onBackClick = { navController.popBackStack() },
                                onOpenRecap = { id -> navController.navigate("recap/$id") },
                                onOpenWrappedHub = {
                                    if (playerViewModel.currentUserId != 0L) navController.navigate("wrapped_hub")
                                },
                                showWrappedBanner = playerViewModel.currentUserId != 0L,
                            )
                        }
                        composable("wrapped_hub") {
                            if (playerViewModel.currentUserId == 0L) {
                                PlaceholderScreen(com.alananasss.kittytune.core.str("nav_login"))
                            } else {
                                com.alananasss.kittytune.ui.yearlyplayback.WrappedHubScreen(
                                    user = playerViewModel.currentUser,
                                    isGuest = false,
                                    onBackClick = { navController.popBackStack() },
                                    onLaunchStory = { yr, tgt ->
                                        navController.navigate("yearly_playback?year=$yr&target=${tgt.name}")
                                    },
                                    onOpenPlaylist = { rawUrn ->
                                        navController.navigate(wrappedPlaylistDetailRoute(rawUrn))
                                    },
                                )
                            }
                        }
                        composable(
                            route = "yearly_playback?year={year}&target={target}",
                            arguments = listOf(
                                androidx.navigation.navArgument("year") {
                                    type = androidx.navigation.NavType.IntType
                                    defaultValue = 2026
                                },
                                androidx.navigation.navArgument("target") {
                                    type = androidx.navigation.NavType.StringType
                                    defaultValue = com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget.FAN.name
                                },
                            ),
                        ) { backStackEntry ->
                            if (playerViewModel.currentUserId == 0L) {
                                PlaceholderScreen(com.alananasss.kittytune.core.str("nav_login"))
                            } else {
                                val year = backStackEntry.arguments?.let { args ->
                                    runCatching { args.read { getInt("year") } }.getOrNull()
                                } ?: 2026
                                val targetName = backStackEntry.arguments?.let { args ->
                                    runCatching { args.read { getString("target") } }.getOrNull()
                                } ?: com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget.FAN.name
                                val target = runCatching {
                                    com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget.valueOf(targetName)
                                }.getOrDefault(com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget.FAN)
                                com.alananasss.kittytune.ui.yearlyplayback.YearlyPlaybackScreen(
                                    onClose = { navController.popBackStack() },
                                    onOpenStats = { navController.navigate("listening_stats") },
                                    onOpenPassport = { navController.navigate("music_passport") },
                                    onNavigateToPlaylist = { rawUrn ->
                                        navController.navigate(wrappedPlaylistDetailRoute(rawUrn))
                                    },
                                    playerViewModel = playerViewModel,
                                    year = year,
                                    target = target,
                                )
                            }
                        }
                        composable(
                            route = "recap/{id}",
                            arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.StringType }),
                        ) { backStackEntry ->
                            val recapId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("id") } }.getOrNull()
                            }.orEmpty()
                            com.alananasss.kittytune.ui.profile.recap.RecapStoryScreen(
                                recapId = recapId,
                                onClose = { navController.popBackStack() },
                                onTrackClick = { track -> playerViewModel.navigateToTrackDetails(track.trackId) },
                                onArtistClick = { artist ->
                                    navController.popBackStack()
                                    val permalink = artist.permalink
                                    if (artist.source == "spotify" && !permalink.isNullOrBlank()) {
                                        playerViewModel.navigateToSpotifyArtist(permalink.removePrefix("spotify:artist:"))
                                    } else {
                                        playerViewModel.resolveAndNavigateToArtist(artist.name, artist.artistId)
                                    }
                                },
                            )
                        }
                        composable("sync_settings") {
                            // No back arrow: sync is a sidebar destination now, and the app already has its
                            // own navigation. The scaffold's arrow was a second one pointing at the same
                            // place (issue #33).
                            com.alananasss.kittytune.ui.profile.SyncSettingsScreen(onBackClick = null)
                        }
                        composable("proxy_settings") {
                            com.alananasss.kittytune.ui.profile.ProxySettingsScreen(
                                onBackClick = { navController.popBackStack() }
                            )
                        }
                        composable("provider_order") { entry ->
                            com.alananasss.kittytune.ui.profile.SettingsSearchDestination(entry) {
                                com.alananasss.kittytune.ui.profile.integrations.ProviderOrderScreen(
                                    onBackClick = { navController.popBackStack() }
                                )
                            }
                        }
                        composable("qobuz_settings") { entry ->
                            com.alananasss.kittytune.ui.profile.SettingsSearchDestination(entry) {
                                com.alananasss.kittytune.ui.profile.integrations.QobuzSettingsScreen(
                                    onBackClick = { navController.popBackStack() }
                                )
                            }
                        }
                        composable("tidal_settings") { entry ->
                            com.alananasss.kittytune.ui.profile.SettingsSearchDestination(entry) {
                                com.alananasss.kittytune.ui.profile.integrations.TidalSettingsScreen(
                                    onBackClick = { navController.popBackStack() }
                                )
                            }
                        }
                        composable("deezer_settings") { entry ->
                            com.alananasss.kittytune.ui.profile.SettingsSearchDestination(entry) {
                                com.alananasss.kittytune.ui.profile.integrations.DeezerSettingsScreen(
                                    onBackClick = { navController.popBackStack() }
                                )
                            }
                        }
                        composable("equalizer") {
                            com.alananasss.kittytune.ui.player.EqualizerScreen(
                                viewModel = playerViewModel,
                                onBack = null
                            )
                        }
                        // Settings sub-pages are now handled within SettingsScreen's Split Pane layout
                        composable("playlist_detail/{playlistId}") { backStackEntry ->
                            val id = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("playlistId") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.library.PlaylistDetailScreen(
                                playlistId = id,
                                onBackClick = { navController.popBackStack() },
                                onNavigate = { dest ->
                                    when {
                                        dest == "history" -> navController.navigate("history")
                                        dest == "recognition_history" -> navController.navigate("recognition_history")
                                        dest.startsWith("tag:") -> navController.navigate("tag/${java.net.URLEncoder.encode(dest.removePrefix("tag:"), "UTF-8")}")
                                        dest.startsWith("profile:") -> {
                                            val target = dest.removePrefix("profile:")
                                            if (target.startsWith("spotify:artist:") || target.startsWith("spotify_artist:")) {
                                                navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(target)}")
                                            } else {
                                                navController.navigate("profile/${java.net.URLEncoder.encode(target, "UTF-8")}")
                                            }
                                        }
                                        dest.startsWith("spotify_artist:") -> navController.navigate("profile/${dest.removePrefix("spotify_artist:")}")
                                        dest.startsWith("spotify:artist:") -> navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(dest)}")
                                        dest.startsWith("deezer:artist:") || dest.startsWith("deezer_artist:") ||
                                            dest.startsWith("tidal:artist:") || dest.startsWith("tidal_artist:") ||
                                            dest.startsWith("qobuz:artist:") || dest.startsWith("qobuz_artist:") ->
                                            navController.navigate("profile/${java.net.URLEncoder.encode(dest, "UTF-8")}")
                                        dest.startsWith("playlist_fans/") -> navController.navigate(dest)
                                        else -> navController.navigate("playlist_detail/${java.net.URLEncoder.encode(dest, "UTF-8")}")
                                    }
                                },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("profile/{userId}") { backStackEntry ->
                            val rawUserId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("userId") } }.getOrNull()
                            } ?: ""
                            val userId = runCatching { java.net.URLDecoder.decode(rawUserId, "UTF-8") }.getOrDefault(rawUserId)
                            com.alananasss.kittytune.ui.profile.ProfileScreen(
                                userId = userId,
                                onBackClick = { navController.popBackStack() },
                                playerViewModel = playerViewModel,
                                onNavigate = { id ->
                                    when {
                                        id == "upload" -> navController.navigate("upload")
                                        id == "studio" -> navController.navigate("studio")
                                        id == "history" -> navController.navigate("history")
                                        id == "recognition_history" -> navController.navigate("recognition_history")
                                        id == "listening_stats" -> navController.navigate("listening_stats")
                                        id == "music_passport" -> navController.navigate("music_passport")
                                        id == "wrapped_hub" && playerViewModel.currentUserId != 0L -> navController.navigate("wrapped_hub")
                                        id == "settings" -> navController.navigate("settings")
                                        id.startsWith("profile:") -> {
                                            val target = id.removePrefix("profile:")
                                            if (target.startsWith("spotify:artist:") || target.startsWith("spotify_artist:")) {
                                                navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(target)}")
                                            } else {
                                                navController.navigate("profile/${java.net.URLEncoder.encode(target, "UTF-8")}")
                                            }
                                        }
                                        id.startsWith("spotify_artist:") -> navController.navigate("profile/${id.removePrefix("spotify_artist:")}")
                                        id.startsWith("spotify:artist:") -> navController.navigate("profile/${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(id)}")
                                        id.startsWith("deezer:artist:") || id.startsWith("deezer_artist:") ||
                                            id.startsWith("tidal:artist:") || id.startsWith("tidal_artist:") ||
                                            id.startsWith("qobuz:artist:") || id.startsWith("qobuz_artist:") ->
                                            navController.navigate("profile/${java.net.URLEncoder.encode(id, "UTF-8")}")
                                        id.startsWith("followers:") -> navController.navigate("followers/${id.removePrefix("followers:")}")
                                        id.startsWith("followings:") -> navController.navigate("followings/${id.removePrefix("followings:")}")
                                        id.startsWith("artist_clips:") -> navController.navigate("artist_clips/${java.net.URLEncoder.encode(id.removePrefix("artist_clips:"), "UTF-8")}")
                                        id.startsWith("profile_collection:") -> navController.navigate(encodeProfileCollectionRoute(id))
                                            id == "messages" -> navController.navigate("messages")
                                            id == "notifications" -> navController.navigate("notifications")
                                            id.startsWith("chat:") -> navController.navigate("chat/${java.net.URLEncoder.encode(id.removePrefix("chat:"), "UTF-8")}")
                                        else -> navController.navigate("playlist_detail/${java.net.URLEncoder.encode(id, "UTF-8")}")
                                    }
                                }
                            )
                        }
                        composable("followers/{userId}") { backStackEntry ->
                            val uidStr = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("userId") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.profile.UserListScreen(
                                userId = uidStr.toLongOrNull() ?: 0L,
                                type = "followers",
                                onBack = { navController.popBackStack() },
                                onUserClick = { uid -> navController.navigate("profile/$uid") }
                            )
                        }
                        composable("followings/{userId}") { backStackEntry ->
                            val uidStr = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("userId") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.profile.UserListScreen(
                                userId = uidStr.toLongOrNull() ?: 0L,
                                type = "followings",
                                onBack = { navController.popBackStack() },
                                onUserClick = { uid -> navController.navigate("profile/$uid") }
                            )
                        }
                        composable("profile_collection/{userId}/{section}") { backStackEntry ->
                            val rawUserId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("userId") } }.getOrNull()
                            } ?: ""
                            val userId = runCatching { java.net.URLDecoder.decode(rawUserId, "UTF-8") }.getOrDefault(rawUserId)
                            val section = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("section") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.profile.ProfileCollectionScreen(
                                userId = userId,
                                section = section,
                                onBackClick = { navController.popBackStack() },
                                playerViewModel = playerViewModel
                            )
                        }

                        composable("tag/{tagName}") { backStackEntry ->
                            val rawTagName = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("tagName") } }.getOrNull()
                            } ?: ""
                            val tagName = runCatching { java.net.URLDecoder.decode(rawTagName, "UTF-8") }.getOrDefault(rawTagName)
                            com.alananasss.kittytune.ui.home.TagScreen(
                                tagName = tagName,
                                onBackClick = { navController.popBackStack() },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("track_detail/{trackId}?tab={tabIndex}") { backStackEntry ->
                            val rawTrackId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("trackId") } }.getOrNull()
                            } ?: ""
                            val cleanTrackId = rawTrackId.substringBefore("?").substringBefore("&")
                            val trackId = cleanTrackId.toLongOrNull() ?: 0L

                            val rawTab = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("tabIndex") } }.getOrNull()
                            }
                            val tabIndex = rawTab?.toIntOrNull()
                                ?: if (rawTrackId.contains("tab=")) rawTrackId.substringAfter("tab=").substringBefore("&").toIntOrNull() ?: 0
                                else 0

                            com.alananasss.kittytune.ui.track.TrackDetailScreen(
                                trackId = trackId,
                                initialTab = tabIndex,
                                onBackClick = { navController.popBackStack() },
                                onNavigate = { id ->
                                    when {
                                        id.startsWith("profile:") -> navController.navigate("profile/${id.removePrefix("profile:")}")
                                        id.startsWith("tag:") -> navController.navigate("tag/${java.net.URLEncoder.encode(id.removePrefix("tag:"), "UTF-8")}")
                                        else -> navController.navigate("playlist_detail/${java.net.URLEncoder.encode(id, "UTF-8")}")
                                    }
                                },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("playlist_fans/{playlistId}?tab={tabIndex}") { backStackEntry ->
                            val playlistId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("playlistId") } }.getOrNull()
                            } ?: ""
                            val tabIndex = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("tabIndex") } }.getOrNull()
                            }?.toIntOrNull() ?: 0
                            com.alananasss.kittytune.ui.library.PlaylistFansScreen(
                                playlistId = playlistId,
                                initialTab = tabIndex,
                                onBackClick = { navController.popBackStack() },
                                onNavigate = { id ->
                                    if (id.startsWith("profile:")) navController.navigate("profile/${id.removePrefix("profile:")}")
                                }
                            )
                        }
                        composable("charts") {
                            com.alananasss.kittytune.ui.home.ChartsScreen(
                                viewModel = chartsViewModel,
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("new_releases") {
                            com.alananasss.kittytune.ui.home.NewReleasesScreen(
                                onBackClick = { navController.popBackStack() },
                                onPlaylistClick = { playlistId ->
                                    navController.navigate("playlist_detail/$playlistId")
                                },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("artist_clips/{artistName}") { backStackEntry ->
                            val rawName = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("artistName") } }.getOrNull()
                            } ?: ""
                            val artistName = runCatching { java.net.URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
                            var clips by remember(artistName) { mutableStateOf(com.alananasss.kittytune.data.artist.ArtistClips.cachedClipsFor(artistName)) }
                            var loading by remember(artistName) {
                                mutableStateOf(artistName.isNotBlank() && !com.alananasss.kittytune.data.artist.ArtistClips.hasAllClipsCached(artistName))
                            }
                            LaunchedEffect(artistName) {
                                if (artistName.isBlank()) {
                                    loading = false
                                    return@LaunchedEffect
                                }
                                loading = !com.alananasss.kittytune.data.artist.ArtistClips.hasAllClipsCached(artistName)
                                com.alananasss.kittytune.data.artist.ArtistClips.allClipsFlow(artistName).collect { clips = it }
                                loading = false
                            }
                            com.alananasss.kittytune.ui.profile.AllClipsScreen(
                                title = str("artist_clips_title"),
                                clips = clips,
                                playerViewModel = playerViewModel,
                                onBack = { navController.popBackStack() },
                                isLoading = loading,
                            )
                        }
                        composable("home_clips") {
                            val likes by com.alananasss.kittytune.data.LikeRepository.likedTracks.collectAsState()
                            val artists = remember(likes) {
                                com.alananasss.kittytune.data.artist.ArtistClips.homeClipArtists(
                                    likes, com.alananasss.kittytune.data.artist.ArtistClips.HOME_ALL_CLIP_ARTISTS,
                                )
                            }
                            val expandedClips by com.alananasss.kittytune.data.artist.ArtistClips.allHomeClips.collectAsState()
                            var loading by remember { mutableStateOf(expandedClips.isEmpty()) }
                            LaunchedEffect(artists) {
                                loading = true
                                com.alananasss.kittytune.data.artist.ArtistClips.loadAllHomeClips(likes)
                                loading = false
                            }
                            com.alananasss.kittytune.ui.profile.AllClipsScreen(
                                title = str("home_clips_title"),
                                clips = expandedClips,
                                playerViewModel = playerViewModel,
                                onBack = { navController.popBackStack() },
                                isLoading = loading,
                            )
                        }
                        composable("artist_releases") {
                            com.alananasss.kittytune.ui.profile.AllReleasesScreen(
                                title = str("home_from_your_artists"),
                                releases = com.alananasss.kittytune.ui.profile.rememberVisibleArtistReleases(homeViewModel.artistReleases),
                                onOptions = playerViewModel::showArtistReleaseOptions,
                                onBack = { navController.popBackStack() },
                                onOpen = { release ->
                                    playerViewModel.openArtistRelease(
                                        release,
                                        com.alananasss.kittytune.ui.player.PlaybackContext(
                                            displayText = str("home_from_your_artists"),
                                            navigationId = "artist_releases",
                                        ),
                                    )
                                },
                            )
                        }
                        composable("genre_detail/{genreName}/{genreQuery}") { backStackEntry ->
                            val genreName = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("genreName") } }.getOrNull()
                            } ?: ""
                            val genreQuery = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("genreQuery") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.home.GenreDetailScreen(
                                genreName = java.net.URLDecoder.decode(genreName, "UTF-8"),
                                genreQuery = java.net.URLDecoder.decode(genreQuery, "UTF-8"),
                                onBackClick = { navController.popBackStack() },
                                onNavigate = { dest -> navController.navigate(dest) },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("genre_playlists/{genreName}/{genreQuery}") { backStackEntry ->
                            val genreName = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("genreName") } }.getOrNull()
                            } ?: ""
                            val genreQuery = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("genreQuery") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.home.GenrePlaylistsScreen(
                                genreTitle = java.net.URLDecoder.decode(genreName, "UTF-8"),
                                query = java.net.URLDecoder.decode(genreQuery, "UTF-8"),
                                onBackClick = { navController.popBackStack() },
                                onPlaylistClick = { id -> navController.navigate("playlist_detail/$id") }
                            )
                        }
                        composable("recognition") {
                            com.alananasss.kittytune.ui.recognition.RecognitionScreen(
                                onBackClick = { navController.popBackStack() },
                                playerViewModel = playerViewModel,
                                onNavigate = { dest -> navController.navigate(dest) }
                            )
                        }
                        composable("recognition_history") {
                            com.alananasss.kittytune.ui.recognition.RecognitionHistoryScreen(
                                onBackClick = null,
                                onNavigate = { dest -> navController.navigate(dest) },
                                playerViewModel = playerViewModel
                            )
                        }
                        composable("together_home") {
                            com.alananasss.kittytune.ui.together.TogetherHomeScreen(
                                onOpen = { code -> navController.navigate("together/$code") },
                                playerViewModel = playerViewModel,
                            )
                        }
                        composable("together/{code}") { backStackEntry ->
                            val code = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("code") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.together.TogetherScreen(
                                code = code,
                                playerViewModel = playerViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("history") {
                            val historyViewModel: com.alananasss.kittytune.ui.history.HistoryViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
                                com.alananasss.kittytune.ui.history.HistoryViewModel(com.alananasss.kittytune.core.AppInstance.application)
                            }
                            com.alananasss.kittytune.ui.history.HistoryScreen(
                                onBackClick = null,
                                onNavigate = { dest -> navController.navigate(dest) },
                                playerViewModel = playerViewModel,
                                historyViewModel = historyViewModel
                            )
                        }
                        composable("alarms") { com.alananasss.kittytune.ui.alarm.DesktopAlarmsScreen() }
                        composable("music_import") {
                            com.alananasss.kittytune.ui.musicimport.MusicImportScreen(
                                onBackClick = null,
                                onPlatformSelected = { provider ->
                                    navController.navigate("music_import_selection/$provider")
                                },
                                onAuthRequested = { provider ->
                                    navController.navigate("music_import_auth/$provider")
                                },
                                onLoginClick = { playerViewModel.requestLogin() },
                                onOpenPlaylist = { id -> playerViewModel.navigateToPlaylistId = id.toString() },
                            )
                        }
                        composable("music_import_auth/{provider}") { backStackEntry ->
                            val provider = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("provider") } }.getOrNull()
                            } ?: ""
                            val platform = com.alananasss.kittytune.data.musicimport.MusicApi.fromProviderName(provider)
                            if (platform != null) {
                                com.alananasss.kittytune.ui.musicimport.MusicApiAuthScreen(
                                    platform = platform,
                                    onAuthSuccess = { successProvider ->
                                        navController.navigate("music_import_selection/$successProvider") {
                                            popUpTo("music_import_auth/$provider") { inclusive = true }
                                        }
                                    },
                                    onBackClick = null
                                )
                            }
                        }
                        composable("music_import_selection/{provider}") { backStackEntry ->
                            val provider = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("provider") } }.getOrNull()
                            } ?: ""
                            com.alananasss.kittytune.ui.musicimport.MusicImportSelectionScreen(
                                platformProviderName = provider,
                                onBackClick = null,
                                onStartTransfer = {
                                    navController.navigate("music_import_transfer") {
                                        popUpTo("music_import_selection/$provider") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable("music_import_transfer") {
                            com.alananasss.kittytune.ui.musicimport.MusicImportTransferScreen(
                                onBackClick = null,
                                onDone = {
                                    com.alananasss.kittytune.data.DownloadManager.notifyLibraryUpdated()
                                    navController.popBackStack("music_import", inclusive = false)
                                }
                            )
                        }
                        composable("studio") {
                            com.alananasss.kittytune.ui.studio.StudioRoute(playerViewModel, libraryViewModel, navController::navigate) { studio, links ->
                                com.alananasss.kittytune.ui.studio.ArtistStudioScreen(studio, links)
                            }
                        }
                        composable("studio_tracks/{access}") { entry ->
                            val access = entry.arguments?.let { args -> runCatching { args.read { getString("access") } }.getOrNull() }
                            com.alananasss.kittytune.ui.studio.StudioRoute(playerViewModel, libraryViewModel, navController::navigate) { studio, links ->
                                com.alananasss.kittytune.ui.studio.StudioTracksScreen(studio, links, com.alananasss.kittytune.data.studio.StudioAccess.entries.firstOrNull { it.name == access })
                            }
                        }
                        composable("studio_insights/{metric}/{window}/{trackId}/{title}") { entry ->
                            fun arg(name: String) = entry.arguments?.let { args -> runCatching { args.read { getString(name) } }.getOrNull() }.orEmpty()
                            com.alananasss.kittytune.ui.studio.StudioRoute(playerViewModel, libraryViewModel, navController::navigate) { studio, links ->
                                com.alananasss.kittytune.ui.studio.InsightsScreen(
                                    studio, links,
                                    startMetric = com.alananasss.kittytune.data.studio.StudioMetric.entries.firstOrNull { it.name == arg("metric") } ?: com.alananasss.kittytune.data.studio.StudioMetric.PLAYS,
                                    startWindow = com.alananasss.kittytune.data.studio.StudioWindow.entries.firstOrNull { it.name == arg("window") } ?: com.alananasss.kittytune.data.studio.StudioWindow.DAYS_7,
                                    trackId = arg("trackId").toLongOrNull() ?: 0L,
                                    trackTitle = com.alananasss.kittytune.ui.studio.decodeTitle(arg("title")),
                                )
                            }
                        }
                        composable("upload") {
                            val links = com.alananasss.kittytune.ui.studio.uploadLinks(playerViewModel, libraryViewModel, navController::navigate) { navController.popBackStack() }
                            com.alananasss.kittytune.ui.upload.UploadScreen(com.alananasss.kittytune.ui.upload.UploadViewModel.current(), links = links)
                        }
                        composable("edit_track/{trackId}") { backStackEntry ->
                            val trackId = backStackEntry.arguments?.let { args ->
                                runCatching { args.read { getString("trackId") } }.getOrNull()
                            }
                            val links = com.alananasss.kittytune.ui.studio.uploadLinks(playerViewModel, libraryViewModel, navController::navigate) { navController.popBackStack() }
                            com.alananasss.kittytune.ui.upload.UploadScreen(remember { com.alananasss.kittytune.ui.upload.UploadViewModel() }, trackId, links)
                        }
                    }
                }
                }
                }
            }
                // Draw within the content surface so the right panel remains clear during its resize.
                if (!playerViewModel.isLyricsFullScreen) {
                    com.alananasss.kittytune.ui.together.WindowedTogetherReactionOverlay(Modifier.fillMaxSize())
                }
                } // end SeeThroughPages
            }
            } // end if (!isLibraryFullScreen)

            // Slides out instead of appearing (issue #33).
            //
            // "I also think that I can add the same opening animation as on the left panel, only for the
            // right panel, when clicked, it also slides out smoothly and beautifully."
            //
            // Its *width* was already on the same spring the left panel uses, but only once it existed:
            // the whole panel was behind a plain `if`, so it arrived at full width in one frame and the
            // spring had nothing left to do. Expanding from zero is what makes the click open something
            // rather than reveal it, and the same stiffness on both sides means the two panels feel like
            // one interface.
            androidx.compose.animation.AnimatedVisibility(
                visible = showNowPlayingPanel && (playerViewModel.uiCurrentTrack != null || nowPlayingTab == NowPlayingTab.DEVICES),
                enter = androidx.compose.animation.fadeIn(
                    androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)
                ) + androidx.compose.animation.expandHorizontally(
                    animationSpec = androidx.compose.animation.core.spring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        visibilityThreshold = androidx.compose.ui.unit.IntSize.VisibilityThreshold,
                    ),
                    // Anchored to the window's edge, so the panel's inner edge is the one that travels and
                    // the content does not slide sideways underneath itself.
                    expandFrom = Alignment.End,
                ),
                exit = androidx.compose.animation.fadeOut(
                    androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)
                ) + androidx.compose.animation.shrinkHorizontally(
                    animationSpec = androidx.compose.animation.core.spring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        visibilityThreshold = androidx.compose.ui.unit.IntSize.VisibilityThreshold,
                    ),
                    shrinkTowards = Alignment.End,
                ),
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                var draggingRightPanel by remember { mutableStateOf(false) }
                val targetRightPanelWidth = playerViewModel.rightPanelWidth
                val animatedRightPanelWidth by androidx.compose.animation.core.animateDpAsState(
                    targetValue = targetRightPanelWidth.dp,
                    animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                    label = "rightPanelWidth"
                )
                val rightPanelWidth = if (draggingRightPanel) targetRightPanelWidth.dp else animatedRightPanelWidth

                // Resize handle: drag to resize the right panel (NowPlayingPanel / TrackInfoTab)
                val rightHandleInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val rightHandleHovered by rightHandleInteraction.collectIsHoveredAsState()
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(PANEL_GUTTER.dp)
                        .hoverable(rightHandleInteraction)
                        .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeEastWest)
                        .draggable(
                            orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                            state = androidx.compose.foundation.gestures.rememberDraggableState { deltaPx ->
                                playerViewModel.rightPanelDragBy(with(density) { deltaPx.toDp().value })
                            },
                            onDragStarted = {
                                draggingRightPanel = true
                                playerViewModel.rightPanelDragStart()
                            },
                            onDragStopped = {
                                draggingRightPanel = false
                                playerViewModel.rightPanelDragEnd()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (rightHandleHovered || draggingRightPanel) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = if (draggingRightPanel) 0.5f else 0.25f),
                                    androidx.compose.foundation.shape.RoundedCornerShape(1.dp)
                                )
                        )
                    }
                }

                NowPlayingPanel(
                    playerViewModel = playerViewModel,
                    tab = nowPlayingTab,
                    onTabChange = { nowPlayingTab = it },
                    onClose = {
                        showNowPlayingPanel = false
                        playerPrefs.setRightPanelOpen(false)
                    },
                    onOpenFullLyrics = { playerViewModel.showLyricsSheet = !playerViewModel.showLyricsSheet },
                    modifier = Modifier
                        .width(rightPanelWidth)
                        .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Enter) { PanelHistory.pointerInside = true }
                        .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Exit) { PanelHistory.pointerInside = false }
                )
                com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: right panel composed")
            }
            }
        }

        // Docked styles sit below the panels; the floating one is drawn over them, further down.
        if (!isBarFloating) playerBar(playerBarModifier)
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: player bar composed")
    }

    if (isBarFloating) {
        val floatLook = rememberFloatingBarLook()
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    fullPlayerTransition.applyContentScale(this, reveal.value)
                }
                .padding(horizontal = PANEL_GUTTER.dp)
                .padding(bottom = floatLook.marginDp.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            playerBar(Modifier.fillMaxWidth())
        }
    }
    }

    // The Kitty pet, when it is set to live inside the app's own window: drawn over the panels but
    // held by the window's edges, never floating over another app the way its desktop window does.
    // It is drawn here, above the app and under every menu, the full player and the dialogs.
    com.alananasss.kittytune.ui.pet.PetInAppOverlay(
        onOpenSettings = { playerViewModel.navigateToPlaylistId = "pet_settings" },
        onPlayPause = { playerViewModel.togglePlayPause() },
    )
    // Or on the player bar: a small cat on the bar's top edge, dancing, wandering or asleep.
    com.alananasss.kittytune.ui.pet.PetThemeSync()
    val petPlayer = remember(playerViewModel) {
        com.alananasss.kittytune.ui.pet.PetPlayerLink(
            track = { playerViewModel.uiCurrentTrack },
            positionMs = { playerViewModel.uiCurrentPosition },
            durationMs = { playerViewModel.uiDuration },
            liked = { playerViewModel.uiIsLiked },
            repeatOn = { playerViewModel.uiRepeatMode != com.alananasss.kittytune.ui.player.RepeatMode.NONE },
            play = { playerViewModel.play() },
            next = { playerViewModel.playNext() },
            previous = { playerViewModel.previousTrack() },
            repeatOne = { playerViewModel.repeatCurrentTrack() },
        )
    }
    com.alananasss.kittytune.ui.pet.PetBarOverlay(
        onOpenSettings = { playerViewModel.navigateToPlaylistId = "pet_settings" },
        onPlayPause = { playerViewModel.togglePlayPause() },
        player = petPlayer,
    )

    TrackOptionsOverlays(playerViewModel)
    com.alananasss.kittytune.ui.library.LikeAllPromptHost()
    com.alananasss.kittytune.ui.library.PlaylistRepostHost()
    com.alananasss.kittytune.ui.library.DownloadPromptHost()
    com.alananasss.kittytune.ui.game.SnakeGameHost(playerViewModel)
    com.alananasss.kittytune.ui.game.ArcadeHost(playerViewModel)

    CoverViewerOverlay()
    // "Send in a message" from any menu: the conversations to pick from, or someone found with @.
    com.alananasss.kittytune.ui.messages.SendToOverlay(playerViewModel.currentUserId)
    com.alananasss.kittytune.ui.profile.passport.PassportViewerOverlay()

    // "Copy link" with its short-link and "show it's me" choices, and who shared an opened link.
    com.alananasss.kittytune.ui.share.CopyLinkDialogHost()
    Box(
        modifier = Modifier.fillMaxSize().padding(top = 56.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        com.alananasss.kittytune.ui.share.SharedByNoticeHost(onOpenProfile = { id -> playerViewModel.navigateToArtist(id) })
    }

    // Short messages, floating above the player bar.
    Box(
        modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 112.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            com.alananasss.kittytune.ui.common.ToastNoticeHost()
        }
    }
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("main screen: overlays composed")

    // The lyrics editor, over everything while it is open (tester's list, 28, 29 and 87).
    com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorHost(playerViewModel)

    if (playerViewModel.isSearchingLyrics && !playerViewModel.isLyricsFullScreen) {
        com.alananasss.kittytune.ui.player.lyrics.SearchLyricsDialog(
            viewModel = playerViewModel,
            onDismiss = { playerViewModel.isSearchingLyrics = false },
        )
    }

    // The whole window, above everything — the sidebar, the player bar, the lot (issue #33).
    //
    // "Quand on ouvre les lyrics, ça remet comme avant mais tu mets un bouton plein écran […] et elle prend
    // TOUT l'écran avec animations."
    //
    // Which is why it lives out here rather than inside the centre panel: the panel is one of three columns,
    // so a full player rendered in it can only ever be a third of the window. Placed alongside the other two
    // overlays it covers the window, and the lyrics screen goes back to being what it was — with a button
    // that brings this up.
    //
    // The transition is illogical-impulse's "material shape" overview carried through to the end (see
    // [FullPlayerShapeTransition]): on the way in the app is cut down to a random Material 3 shape that shrinks from
    // past the corners to nothing, turning back to 0° while the app settles to 0.94 inside it, over the user's
    // Material You colour, which the full player then fades in over; on the way out the app grows back as the shape from the middle. The window changes size
    // while the app still shows everywhere, and the shape is a hole punched in one offscreen layer, so it moves no
    // layout.
    var fullPlayerShown by remember { mutableStateOf(false) }
    // From the first frame of each way in to its last, and the same for each way out: see
    // [RaiseGpuCacheForTransition].
    var fullPlayerMoving by remember { mutableStateOf(false) }
    LaunchedEffect(playerViewModel.isLyricsFullScreen) {
        val animate = playerViewModel.fullPlayerTransitionEnabled
        if (playerViewModel.isLyricsFullScreen) {
            if (!fullPlayerShown && playerViewModel.uiCurrentTrack == null) {
                playerViewModel.isLyricsFullScreen = false
                return@LaunchedEffect
            }
            if (!animate) {
                reveal.snapTo(1f)
                fullPlayerShown = true
                coveredByFullPlayer = true
                return@LaunchedEffect
            }
            fullPlayerShown = true
            fullPlayerMoving = true
            // Before the clock starts, the player is composed, laid out at the window's full-screen size and drawn
            // once for real, hidden by the shape, which at 0 is past every corner. Its first frames are the costly
            // ones (the window resizing, the player's first composition, its pictures and shaders reaching the GPU,
            // and on a JVM fresh from start-up, code still interpreted): started straight away, the animation ran
            // into them and skipped ahead each time, which is what made the first way in stutter and only the
            // first. So it waits for the frames to come at an even pace again, as long as that takes up to a cap:
            // a few frames when everything is warm, a short pause before a smooth start when it is not.
            try {
                if (reveal.value == 0f) {
                    fullPlayerTransition.warmedSize = Size.Zero
                    fullPlayerTransition.warming = true
                    try {
                        awaitSettledFrames { fullPlayerTransition.warmedSize }
                    } finally {
                        fullPlayerTransition.warming = false
                    }
                }
                reveal.animateTo(
                    1f,
                    androidx.compose.animation.core.tween(FULLSCREEN_ENTER_MS, easing = FullPlayerShapeTransition.EnterEasing),
                )
            } finally {
                fullPlayerMoving = false
            }
            coveredByFullPlayer = true
        } else if (fullPlayerShown) {
            coveredByFullPlayer = false
            if (!animate) {
                reveal.snapTo(0f)
                fullPlayerShown = false
                return@LaunchedEffect
            }
            // The same curve as the way in, run backwards: the app grows back from the middle over the theme's
            // colour, and the shape is past every corner exactly as the animation ends.
            fullPlayerMoving = true
            try {
                reveal.animateTo(
                    0f,
                    androidx.compose.animation.core.tween(FULLSCREEN_EXIT_MS, easing = FullPlayerShapeTransition.ExitEasing),
                )
                // Draw the fully revealed app at fullscreen size before restoring the window.
                withFrameNanos { }
            } finally {
                fullPlayerMoving = false
            }
            fullPlayerShown = false
            // A fresh shape and angle for next time, only now that this one is over.
            fullPlayerTransition.pickRandomShape()
        }
    }
    if (fullPlayerShown) {
        DisposableEffect(Unit) {
            AppWindowState.fullScreen = true
            onDispose { AppWindowState.fullScreen = false }
        }
        if (fullPlayerMoving) RaiseGpuCacheForTransition()
        val cutout = remember { androidx.compose.ui.graphics.Path() }
        val palette = rememberFullPlayerPalette()
        val themeColor = MaterialTheme.colorScheme.primaryContainer
        val transitionColor = if (fullPlayerMoving && playerViewModel.fullPlayerAdaptiveTransitionColor) {
            when (playerViewModel.fullPlayerTransitionColor) {
                FullPlayerTransitionColor.BACKGROUND -> fullPlayerBackgroundTransitionColor(playerViewModel, palette)
                FullPlayerTransitionColor.COVER -> ThemeState.coverSeedColor?.let { Color(it) }
            }
        } else null
        // Out here it is not under the root that notes where the pointer pressed, so the track menu opened at the
        // last press made somewhere else: to the left of its three dots, as if the player were not full screen.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = reveal.value
                    // Offscreen only while there is a hole to punch: it costs a little on every frame.
                    compositingStrategy = if (fullPlayerTransition.hasCutout(progress)) {
                        androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                }
                .drawWithContent {
                    drawContent()
                    val progress = reveal.value
                    if (fullPlayerTransition.hasCutout(progress)) {
                        fullPlayerTransition.cutout(size, progress, cutout)
                        drawPath(
                            cutout,
                            androidx.compose.ui.graphics.Color.Black,
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                        )
                        // While warming, the shape at 0 has already punched out the whole layer, so the smaller
                        // shapes the transition will pass through can be drawn too without showing. Skia draws a
                        // shape that fits on screen differently from one past the corners, and the GPU programs for
                        // that were made on the transition's first run, half-way in: a 160-180 ms frame there, in
                        // the native build (ANGLE compiles each new one). Drawn here, they are made beforehand.
                        if (fullPlayerTransition.warming) {
                            for (warm in FULLSCREEN_WARM_PROGRESS) {
                                fullPlayerTransition.cutout(size, warm, cutout)
                                drawPath(
                                    cutout,
                                    androidx.compose.ui.graphics.Color.Black,
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                                )
                            }
                            fullPlayerTransition.warmedSize = size
                        }
                    }
                }
                .notePointerPresses()
                .drawBehind {
                    drawRect(fullPlayerTransition.backdropColor(themeColor, transitionColor, reveal.value))
                }
        ) {
        // The player itself fades in over the colour once the shape has mostly closed, and out first on the way back.
        // While warming it is drawn half-opaque rather than not at all, so that every picture, shader and layer is
        // made, through the same layered path as the fade; the shape still hides all of it.
        Box(Modifier.fillMaxSize().graphicsLayer {
            // Never quite 0 before the fade: at an alpha of 0 Skia skips the player, and its pictures, loading in
            // the background meanwhile, all went to the GPU on the fade's first frame, the first time: 37 ms there.
            // At 1/255 the player shows nothing (less than one step of colour) but each picture goes up as it comes.
            alpha = if (fullPlayerTransition.warming) 0.5f else
                maxOf(fullPlayerTransition.playerAlpha(reveal.value), PLAYER_HIDDEN_ALPHA)
        }) {
        com.alananasss.kittytune.ui.player.FullPlayerScreen(
            viewModel = playerViewModel,
            palette = palette,
            onExitFullScreen = { playerViewModel.isLyricsFullScreen = false },
        )
        }
        }
    }

    AiDetectionOverlays(playerViewModel, navController)

    if (playerViewModel.showLiveListenDialog) {
        com.alananasss.kittytune.ui.together.LiveListenDialog(
            playerViewModel = playerViewModel,
            onOpenRoom = { code ->
                playerViewModel.showLiveListenDialog = false
                playerViewModel.navigateToPlaylistId = "together:$code"
            },
            onDismissRequest = { playerViewModel.showLiveListenDialog = false },
        )
    }

    playerViewModel.pendingTogetherInviteCode?.let { inviteCode ->
        com.alananasss.kittytune.ui.together.TogetherInviteDialog(
            code = inviteCode,
            onJoinAndListen = { code, nickname ->
                com.alananasss.kittytune.data.together.Together.joinAndListen(code, nickname)?.let { joined ->
                    playerViewModel.pendingTogetherInviteCode = null
                    playerViewModel.isPlayerExpanded = false
                    playerViewModel.showLyricsSheet = false
                    playerViewModel.navigateToPlaylistId = "together:${joined.code}"
                }
            },
            onOpenRoomOnly = { code ->
                playerViewModel.pendingTogetherInviteCode = null
                playerViewModel.isPlayerExpanded = false
                playerViewModel.showLyricsSheet = false
                com.alananasss.kittytune.data.together.Together.join(code)
                playerViewModel.navigateToPlaylistId = "together:$code"
            },
            onDismissRequest = { playerViewModel.pendingTogetherInviteCode = null },
        )
    }

    if (playerViewModel.showQueueHistoryDialog) {
        com.alananasss.kittytune.ui.player.QueueHistoryDialog(
            viewModel = playerViewModel,
            onDismiss = { playerViewModel.showQueueHistoryDialog = false }
        )
    }

    if (showShortcutsDialog) {
        KeyboardShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.alananasss.kittytune.data.UpdateManager.checkOnStartup()
    }

    val updateStatus by com.alananasss.kittytune.data.UpdateManager.status.collectAsState()
    val isDialogVisible by com.alananasss.kittytune.data.UpdateManager.isDialogVisible.collectAsState()
    val downloadProgress by com.alananasss.kittytune.data.UpdateManager.downloadProgress.collectAsState()
    val downloadSize by com.alananasss.kittytune.data.UpdateManager.downloadSize.collectAsState()
    val releaseInfo = com.alananasss.kittytune.data.UpdateManager.releaseInfo

    if (isDialogVisible) {
        UpdateDialog(
            release = releaseInfo,
            status = updateStatus,
            progress = downloadProgress,
            totalSize = downloadSize,
            onDismiss = { com.alananasss.kittytune.data.UpdateManager.hideDialog() }
        )
    }

}

/**
 * The tabs the Now Playing panel can show.
 *
 * [prefKey] is what [com.alananasss.kittytune.data.local.PlayerPreferences.getHiddenPanelTabs]
 * stores, so a tab can be taken out of the row without the panel having to know why (issue #33).
 */
enum class NowPlayingTab(val prefKey: String) {
    TRACK(com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_TRACK),
    QUEUE(com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_QUEUE),
    LYRICS(com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_LYRICS),
    EFFECTS(com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_EFFECTS),
    DEVICES(com.alananasss.kittytune.data.local.PlayerPreferences.PANEL_TAB_DEVICES),
}

@Composable
fun PlaceholderScreen(name: String) {
    Box(Modifier.fillMaxSize()) {
        androidx.compose.material3.Text(
            text = name,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(24.dp)
        )
    }
}

/**
 * Translates a destination the home view model asked for into the player's route
 * protocol. Provider urns (`deezer:album:123`, `qobuz:playlist:7`) travel as they
 * are; a route that already names a screen keeps only its id.
 */
private fun desktopHomeDestination(route: String): String = when {
    route.startsWith("playlist_detail/") -> route.removePrefix("playlist_detail/")
    route.startsWith("profile/") -> "profile:${route.removePrefix("profile/")}"
    else -> route
}

/** Splits `profile_collection:<userId>:<section>` on the LAST colon so catalog ids containing colons survive intact. */
private fun encodeProfileCollectionRoute(raw: String): String {
    val rest = raw.removePrefix("profile_collection:")
    val sep = rest.lastIndexOf(':')
    if (sep <= 0) return "profile_collection/${java.net.URLEncoder.encode(rest, "UTF-8")}/"
    val userId = rest.substring(0, sep)
    val section = rest.substring(sep + 1)
    return "profile_collection/${java.net.URLEncoder.encode(userId, "UTF-8")}/${java.net.URLEncoder.encode(section, "UTF-8")}"
}

private fun isSameRoute(navController: androidx.navigation.NavController, targetRoute: String): Boolean {
    val currentEntry = navController.currentBackStackEntry ?: return false
    val pattern = currentEntry.destination.route ?: return false

    return when {
        pattern == "playlist_detail/{playlistId}" -> {
            val rawId = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("playlistId") } }.getOrNull()
            } ?: ""
            val currentPlaylistId = java.net.URLDecoder.decode(rawId, "UTF-8")
            val targetPlaylistId = if (targetRoute.startsWith("playlist_detail/")) {
                java.net.URLDecoder.decode(targetRoute.removePrefix("playlist_detail/"), "UTF-8")
            } else {
                targetRoute
            }
            currentPlaylistId == targetPlaylistId
        }
        pattern == "profile/{userId}" -> {
            val rawCurrent = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("userId") } }.getOrNull()
            } ?: ""
            val currentId = runCatching { java.net.URLDecoder.decode(rawCurrent, "UTF-8") }.getOrDefault(rawCurrent)
            val rawTarget = targetRoute.removePrefix("profile:").removePrefix("profile/")
            val targetId = runCatching { java.net.URLDecoder.decode(rawTarget, "UTF-8") }.getOrDefault(rawTarget)
            currentId == targetId
        }
        pattern == "followers/{userId}" -> {
            val currentId = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("userId") } }.getOrNull()
            } ?: ""
            val targetId = targetRoute.removePrefix("followers/")
            currentId == targetId
        }
        pattern == "followings/{userId}" -> {
            val currentId = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("userId") } }.getOrNull()
            } ?: ""
            val targetId = targetRoute.removePrefix("followings/")
            currentId == targetId
        }
        pattern == "tag/{tagName}" -> {
            val rawCurrentTag = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("tagName") } }.getOrNull()
            } ?: ""
            val currentTag = runCatching { java.net.URLDecoder.decode(rawCurrentTag, "UTF-8") }.getOrDefault(rawCurrentTag)
            val rawTargetTag = targetRoute.removePrefix("tag:").removePrefix("tag/")
            val targetTag = runCatching { java.net.URLDecoder.decode(rawTargetTag, "UTF-8") }.getOrDefault(rawTargetTag)
            currentTag == targetTag
        }
        pattern.startsWith("track_detail/{trackId}") || pattern.startsWith("track_detail") -> {
            val currentTrackId = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("trackId") } }.getOrNull()
            } ?: ""
            val targetTrackId = targetRoute.removePrefix("track_detail:").removePrefix("track_detail/").substringBefore("?")
            currentTrackId == targetTrackId
        }
        pattern == "together/{code}" -> {
            val currentCode = currentEntry.arguments?.let { args ->
                runCatching { args.read { getString("code") } }.getOrNull()
            } ?: ""
            val targetCode = targetRoute.removePrefix("together:").removePrefix("together/")
            currentCode == targetCode
        }
        else -> pattern == targetRoute
    }
}

private fun wrappedPlaylistDetailRoute(rawId: String): String {
    val normalized = when {
        rawId.startsWith("system_playlist:") -> rawId
        rawId.startsWith("soundcloud:system-playlists:") -> "system_playlist:$rawId"
        rawId.startsWith("soundcloud:playlists:") -> {
            val suffix = rawId.removePrefix("soundcloud:playlists:")
            if (suffix.toLongOrNull() != null) suffix else "system_playlist:$rawId"
        }
        else -> rawId
    }
    return "playlist_detail/${java.net.URLEncoder.encode(normalized, "UTF-8")}"
}


