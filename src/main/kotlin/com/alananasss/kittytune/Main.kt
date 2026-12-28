@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.alananasss.kittytune

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.ui.theme.withUiScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import coil3.compose.setSingletonImageLoaderFactory
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.TogetherJoinNotification
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.raise
import com.alananasss.kittytune.core.isShowingOnScreen
import com.alananasss.kittytune.core.tao
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.together.Together
import com.alananasss.kittytune.ui.ImageLoaderFactory
import com.alananasss.kittytune.ui.main.MainScreen
import com.alananasss.kittytune.ui.main.WindowsCustomTitleBar
import dev.nucleusframework.window.WindowScaffold
import com.alananasss.kittytune.ui.setup.SetupScreen
import com.alananasss.kittytune.ui.theme.KittyTuneTheme
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.BackgroundPlaybackShortcuts
import com.alananasss.kittytune.core.PlaybackShortcut
import com.alananasss.kittytune.ui.player.PlayerViewModel

import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed

enum class AppState { ACCOUNT, SETUP, MAIN }

internal fun initialAppState(hasCompletedSetup: Boolean, hasSession: Boolean): AppState = when {
    !hasCompletedSetup -> AppState.SETUP
    hasSession -> AppState.MAIN
    else -> AppState.ACCOUNT
}

@Composable
fun AppRouter(playerViewModel: PlayerViewModel? = null) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val curtain = remember { com.alananasss.kittytune.ui.setup.SetupCurtain(scope) }
    com.alananasss.kittytune.ui.setup.CurtainHost(curtain) { AppRoutes(playerViewModel, curtain) }
}

@Composable
private fun AppRoutes(playerViewModel: PlayerViewModel?, curtain: com.alananasss.kittytune.ui.setup.SetupCurtain) {
    com.alananasss.kittytune.utils.StartupTimeline.mark("router: first composition")
    val tokenManager = remember { TokenManager }
    val isLoggedIn = !tokenManager.getAccessToken().isNullOrEmpty()
    val isGuestMode = tokenManager.isGuestMode()

    var appState by remember {
        val hasCompletedSetup = PlayerPreferences().getHasCompletedSetup()
        val initialState = initialAppState(hasCompletedSetup, isLoggedIn || isGuestMode)
        mutableStateOf(initialState)
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        TokenManager.logoutFlow.collect {
            playerViewModel?.resetAccountProfile()
            com.alananasss.kittytune.ui.setup.SetupLauncher.requested = false
            com.alananasss.kittytune.ui.setup.AccountLauncher.requested = false
            appState = initialAppState(PlayerPreferences().getHasCompletedSetup(), false)
        }
    }

    if (com.alananasss.kittytune.ui.account.AccountFarewell.shown) {
        com.alananasss.kittytune.ui.account.AccountDeletedDialog { com.alananasss.kittytune.ui.account.AccountFarewell.shown = false }
    }

    // Whoever is signed in may have changed on the way out of the account screen, so the profile is read again.
    val accountChosen = {
        playerViewModel?.resetAccountProfile()
        com.alananasss.kittytune.ui.setup.AccountLauncher.requested = false
        appState = AppState.MAIN
    }
    // "Switch account" from inside the app: the same screen, but it can be closed and nobody is signed out.
    if (com.alananasss.kittytune.ui.setup.AccountLauncher.requested && appState == AppState.MAIN) {
        com.alananasss.kittytune.ui.setup.AccountScreen(
            onDone = accountChosen,
            onCancel = { com.alananasss.kittytune.ui.setup.AccountLauncher.requested = false }
        )
        return
    }

    if (com.alananasss.kittytune.ui.setup.SetupLauncher.requested) {
        SetupScreen(
            onSetupComplete = { curtain.pass { playerViewModel?.adoptSetupChoices(); com.alananasss.kittytune.ui.setup.SetupLauncher.requested = false } },
            onCancel = { playerViewModel?.adoptSetupChoices(); com.alananasss.kittytune.ui.setup.SetupLauncher.requested = false }
        )
        return
    }

    when (appState) {
        // Setup is shown once. Signing out, or a guest asking to sign in, only asks for the account again.
        AppState.ACCOUNT -> com.alananasss.kittytune.ui.setup.AccountScreen(onDone = accountChosen)
        AppState.SETUP -> SetupScreen(
            onSetupComplete = { curtain.pass { playerViewModel?.adoptSetupChoices(); appState = AppState.MAIN } }
        )
        AppState.MAIN -> {
            com.alananasss.kittytune.utils.StartupTimeline.mark("router: composing main screen")
            if (playerViewModel != null) MainScreen(playerViewModel = playerViewModel) else MainScreen()
        }
    }
}

/** How long the main window stays built after being closed to the tray, so a quick reopen is instant. */
private const val DROP_HIDDEN_WINDOW_AFTER_MS = 20_000L

/** The main window while it exists, for what lives outside its composition (raising it, dialog owners). */
internal object MainWindowHandle {
    @Volatile
    var window: dev.nucleusframework.application.NucleusWindow? = null
}

/**
 * Who the app is, for Nucleus: the Windows AppUserModelID (taskbar grouping, toasts), the Linux desktop entry
 * (Wayland app_id / X11 WM_CLASS, so docks show our icon) and the name the platform shows. The Nucleus Gradle
 * plugin bakes these into packages it builds; the jpackage build passes them here, before anything reads them.
 */
private fun declareAppIdentity() {
    fun default(key: String, value: String) {
        if (System.getProperty(key) == null) System.setProperty(key, value)
    }
    default("nucleus.app.id", "KittyTune")
    default("nucleus.app.name", "KittyTune")
    default("nucleus.app.vendor", "KittyTune")
    default("nucleus.app.version", BuildConfig.VERSION_NAME)
    default("nucleus.app.aumid", com.alananasss.kittytune.core.WindowsAppIdHelper.APP_ID)
    default("nucleus.app.linux.desktop.entry.id", com.alananasss.kittytune.core.LinuxAppIdHelper.APP_ID)
    default("nucleus.app.linux.startup.wm.class", com.alananasss.kittytune.core.LinuxAppIdHelper.APP_ID)
}

@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    // First: on macOS the native build starts this thread (which then runs the event loop) without a
    // context class loader, and every thread created from it inherits that. See AppClassLoader.
    com.alananasss.kittytune.core.AppClassLoader.ensureOnCurrentThread()
    // Before anything reads a library path: the native build loads its libraries from beside the program.
    com.alananasss.kittytune.core.NativeRuntime.configure()
    // Before the first window: Nucleus reads it once, when its first window attaches.
    com.alananasss.kittytune.data.theme.WindowsFullScreen.turnOffFrameMirror()
    declareAppIdentity()
    // Before GTK starts: the window identity docks match against kittytune.desktop.
    com.alananasss.kittytune.core.LinuxAppIdHelper.setProgramName()
    // The Windows cache preparation script runs this with a disposable guest profile.
    val trainStartupCache = System.getProperty("kittytune.trainStartupCache") == "true"
    com.alananasss.kittytune.utils.StartupTimeline.mark("main() entered")
    // Before anything heavy loads: a second launch only has to wake the first one up.
    // Arguments are files the OS asked us to open ("Open with", a double-click on an associated file).
    // The alarm timer's argument is not one of them: it starts the app in the tray, a minute before it rings.
    val startedForAlarm = com.alananasss.kittytune.data.alarm.AlarmWakeTimer.ARGUMENT in args
    val filesToOpen = args.filterNot { it == com.alananasss.kittytune.data.alarm.AlarmWakeTimer.ARGUMENT }
    if (!com.alananasss.kittytune.core.SingleInstance.acquire(filesToOpen, quiet = startedForAlarm)) return
    com.alananasss.kittytune.utils.NativeMemoryManager.skipNativeCleanupOnExit()
    com.alananasss.kittytune.core.StateTrace.installIfRequested()
    com.alananasss.kittytune.core.PerformanceSettings.applyAtStartup()
    if (!trainStartupCache && System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        com.alananasss.kittytune.core.ProtocolHandlerInstaller.registerAsync()
        // Off the startup path: moves an install the MSI would delete, or redoes one an update deleted.
        com.alananasss.kittytune.data.drm.NativeCdmSetup.repairIfLost()
    }
    // Skiko's native library (13 MB to map and relocate) is needed by the first window and by nothing before
    // it: loading it here, off the main thread, overlaps it with the rest of the startup.
    Thread({
        runCatching { org.jetbrains.skiko.Library.load() }
        com.alananasss.kittytune.utils.StartupTimeline.mark("skiko native library loaded")
    }, "startup-preload").apply { isDaemon = true; start() }
    com.alananasss.kittytune.utils.StartupTimeline.mark("single instance (lock + listener)")
    com.alananasss.kittytune.audio.LinuxAudioIntegration.initialize()
    com.alananasss.kittytune.audio.ai.OnnxHelper.disableNativeTelemetry()
    com.alananasss.kittytune.core.LinuxAppIdHelper.apply()
    runCatching {
        androidx.compose.ui.platform.registerSkikoComposeImplementation()
    }
    com.alananasss.kittytune.data.MacSoundCloudOAuth.installUriHandler()
    com.alananasss.kittytune.utils.StartupTimeline.mark("platform init")
    AppBootstrap.init(trainStartupCache = trainStartupCache)
    com.alananasss.kittytune.utils.StartupTimeline.mark("AppBootstrap.init")
    // Opaque floating windows when RTSS is running or a floating window froze the app last time.
    com.alananasss.kittytune.core.FloatingWindowCompat.init()
    com.alananasss.kittytune.utils.StartupTimeline.mark("floating window compat")

    // ThemeState's snapshot states must exist before the first composition. Otherwise PlayerViewModel can
    // create them from a background thread after the window's snapshot was taken, and that composition
    // fails with "Reading a state that was created after the snapshot was taken".
    com.alananasss.kittytune.ui.theme.ThemeState.previewKeyColor
    com.alananasss.kittytune.utils.StartupTimeline.mark("entering nucleusApplication{}")

    // KittyTune keeps its own single-instance lock (it also forwards files and kittytune:// links), so
    // Nucleus' is off.
    dev.nucleusframework.application.nucleusApplication(args, enableSingleInstance = false) {
        // The thread composing the windows, in case Nucleus ever composes on another one than main().
        com.alananasss.kittytune.core.AppClassLoader.ensureOnCurrentThread()
        // kittytune:// and sc:// arriving as Apple events while the app runs (macOS). Windows and Linux hand
        // them over as arguments to a second launch, which SingleInstance forwards.
        onDeepLink { uri -> com.alananasss.kittytune.data.MacSoundCloudOAuth.handleUri(uri.toString()) }

        val playerViewModel = remember { PlayerViewModel(AppInstance.application) }
        androidx.compose.runtime.DisposableEffect(playerViewModel) {
            onDispose { playerViewModel.stopDiscordPresence() }
        }
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("PlayerViewModel created")
        val prefsForTray = remember { PlayerPreferences() }
        val stopOnTaskClear by prefsForTray.stopOnTaskClearFlow().collectAsState(initial = prefsForTray.getStopOnTaskClear())
        LaunchedEffect(playerViewModel) {
            if (!trainStartupCache) {
                BackgroundPlaybackShortcuts.listen(prefsForTray.backgroundPlaybackShortcutsFlow()) { shortcut ->
                    when (shortcut) {
                        PlaybackShortcut.PLAY_PAUSE -> playerViewModel.togglePlayPause()
                        PlaybackShortcut.PREVIOUS -> playerViewModel.smartPrevious()
                        PlaybackShortcut.NEXT -> playerViewModel.playNext()
                        PlaybackShortcut.VOLUME_UP -> playerViewModel.volumeUp(0.05f)
                        PlaybackShortcut.VOLUME_DOWN -> playerViewModel.volumeDown(0.05f)
                    }
                }
            }
        }

        // Alternate icon switcher (issue #27): the selected variant drives both the
        // window/taskbar icon and the tray icon, live.
        val appIconVariant by prefsForTray.appIconVariantFlow().collectAsState(initial = prefsForTray.getAppIconVariant())
        val appIcon = remember(appIconVariant) {
            com.alananasss.kittytune.core.AppIconRuntime.loadAppPainter(appIconVariant)
        }
        var mainWindowDrawn by remember { mutableStateOf(false) }
        var isWindowVisible by remember { mutableStateOf(!startedForAlarm) }

        // Whether the main window exists at all. Closed to the tray it used to be merely hidden, keeping its
        // whole interface, its GPU surfaces and every screen's state alive: measured, the app held the same
        // half a gigabyte in the tray as with the window open (issue #66). Playback, the mini player and the
        // tray menu live outside the window, so once it has been away for a while it is dropped and built
        // again when it is opened. Its size and position are hoisted below and survive that.
        var isWindowComposed by remember { mutableStateOf(true) }
        var windowGeneration by remember { mutableStateOf(0) }
        LaunchedEffect(isWindowVisible) {
            if (isWindowVisible) {
                com.alananasss.kittytune.core.restoreMemorySizing()
                isWindowComposed = true
            } else {
                kotlinx.coroutines.delay(DROP_HIDDEN_WINDOW_AFTER_MS)
                isWindowComposed = false
                // Let Compose dispose the window and tear down its scene/GPU layer before collecting & trimming.
                kotlinx.coroutines.delay(250)
                com.alananasss.kittytune.core.releaseMemoryNow()
            }
        }

        val osName = remember { System.getProperty("os.name").lowercase() }
        val isWindowsHost = remember { osName.contains("win") }
        val isMacHost = remember { osName.contains("mac") }

        // New direct messages as system notifications, for as long as the app runs (window shown or in the tray).
        LaunchedEffect(Unit) { com.alananasss.kittytune.data.messages.MessagesNotifier.run() }
        // And new likes, reposts, follows, comments and reactions, the same way.
        LaunchedEffect(Unit) { com.alananasss.kittytune.data.notifications.ActivityNotifier.run() }
        // And what followed artists put out, by the level chosen for each with the bell on their page.
        LaunchedEffect(Unit) { com.alananasss.kittytune.data.notifications.ReleaseNotifier.run() }
        // The music alarms: they ring with the window shown or in the tray.
        LaunchedEffect(playerViewModel) {
            if (!trainStartupCache) com.alananasss.kittytune.data.alarm.AlarmCenter.run(playerViewModel)
        }

        LaunchedEffect(Unit) {
            Together.listenerJoined.collect { name ->
                TogetherJoinNotification.show(osName, str("together_listener_joined", name))
            }
        }

        fun showMainWindow() {
            // On Linux a window that was hidden and is shown again stays black: under Wayland its drawing waits for
            // a frame the compositor never asks for. It is made anew instead, as it is after a while in the tray.
            if (!isWindowVisible && !isWindowsHost && !isMacHost) windowGeneration++
            isWindowVisible = true
            isWindowComposed = true
            MainWindowHandle.window?.raise()
        }

        // Zapret, once: find it if it is running, and add the domains of whichever services are blocked.
        LaunchedEffect(Unit) {
            if (trainStartupCache) return@LaunchedEffect
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val zapret = com.alananasss.kittytune.data.zapret.ZapretManager
                    if (zapret.folder == null) zapret.detect()?.let { zapret.folder = it }
                    zapret.autoConfigureOnce()
                }
            }
        }

        LaunchedEffect(Unit) {
            com.alananasss.kittytune.core.OpenFileRequests.requests.collect { files ->
                playerViewModel.playLocalFiles(files)
            }
        }

        androidx.compose.runtime.DisposableEffect(Unit) {
            com.alananasss.kittytune.core.MainWindowRaiser.handler = { showMainWindow() }
            if (com.alananasss.kittytune.core.MainWindowRaiser.pendingShow) {
                com.alananasss.kittytune.core.MainWindowRaiser.pendingShow = false
                showMainWindow()
            }
            onDispose { com.alananasss.kittytune.core.MainWindowRaiser.handler = null }
        }

        // The window already carries its own icon; the tray's is prepared after the first draw, off the UI thread.
        val trayReady = mainWindowDrawn || !isWindowVisible
        val trayIcon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.painter.Painter?>(
            null, appIconVariant, trayReady
        ) {
            if (trayReady) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.alananasss.kittytune.core.AppIconRuntime.loadTrayPainter(appIconVariant)
                } ?: appIcon
            }
        }

        val iconIntegrationReady = isMacHost || mainWindowDrawn
        LaunchedEffect(appIconVariant, iconIntegrationReady) {
            if (iconIntegrationReady && !trainStartupCache) {
                if (isMacHost) com.alananasss.kittytune.core.AppIconRuntime.applyMacDockIcon(appIconVariant)
                runCatching { com.alananasss.kittytune.core.AppIconInstaller.apply(appIconVariant) }
                if (!isWindowsHost) com.alananasss.kittytune.core.ProtocolHandlerInstaller.registerAsync()
            }
        }

        fun openSettings() {
            showMainWindow()
            playerViewModel.navigateToPlaylistId = "settings"
        }
        fun exitApp() {
            AppInstance.isShuttingDown = true
            exitApplication()
        }
        LaunchedEffect(Unit) {
            if (com.alananasss.kittytune.core.isLinuxPlatform()) {
                com.alananasss.kittytune.core.TerminationSignals(
                    quit = { com.alananasss.kittytune.core.UiThread.post { exitApp() } },
                ).install()
            }
        }

        // The tray: a native menu on every system (Win32 menu, NSMenu in the menu bar, a StatusNotifierItem
        // with its DBus menu on Linux), drawn by the OS in its own theme. No AWT tray icon behind it.
        val currentTrayIcon = trayIcon
        if (currentTrayIcon != null) {
            dev.nucleusframework.tray.Tray(
                icon = currentTrayIcon,
                tooltip = "KittyTune",
                primaryAction = { showMainWindow() },
            ) {
                val track = playerViewModel.currentTrack
                if (track != null) {
                    val artist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }
                    Item(listOfNotNull(track.title, artist.takeIf { it.isNotBlank() }).joinToString(" — "), isEnabled = false)
                    Item(if (playerViewModel.isPlaying) str("action_pause") else str("action_play")) { playerViewModel.togglePlayPause() }
                    Item(str("player_next")) { playerViewModel.playNext() }
                    Item(str("player_previous")) { playerViewModel.smartPrevious() }
                    Divider()
                }
                Item(str("menu_show_window")) { showMainWindow() }
                if (isMacHost) Item(str("profile_menu_settings")) { openSettings() }
                CheckableItem(
                    str("menu_mini_player_show"),
                    checked = playerViewModel.isMiniPlayerVisible,
                    onCheckedChange = { playerViewModel.toggleMiniPlayer() },
                )
                CheckableItem(
                    str("pet_desk_tray_show"),
                    checked = com.alananasss.kittytune.ui.pet.PetWindowState.visible,
                    onCheckedChange = { com.alananasss.kittytune.ui.pet.PetWindowState.toggle() },
                )
                Divider()
                Item(str("menu_exit")) { exitApp() }
            }
        }

        var showMacAbout by remember { mutableStateOf(false) }
        if (isMacHost) {
            // The application menu and the menu bar, as AppKit menus (Nucleus' NSMenu bridge). Without AWT
            // there is no `Desktop` about/preferences handler: these items are those handlers.
            val hasTrack = playerViewModel.uiCurrentTrack != null
            dev.nucleusframework.menu.macos.NativeMenuBar {
                Menu("KittyTune") {
                    Item(str("profile_about")) { showMainWindow(); showMacAbout = true }
                    Separator()
                    Item(str("profile_menu_settings"), shortcut = dev.nucleusframework.menu.macos.NativeKeyShortcut(",")) { openSettings() }
                    Separator()
                    Item(str("menu_exit"), shortcut = dev.nucleusframework.menu.macos.NativeKeyShortcut("q")) { exitApp() }
                }
                Menu(str("menu_go")) {
                    Item(str("nav_home")) { playerViewModel.navigateToPlaylistId = "home" }
                    Item(str("nav_search"), shortcut = dev.nucleusframework.menu.macos.NativeKeyShortcut("f")) { playerViewModel.navigateToPlaylistId = "search" }
                    Item(str("history_title")) { playerViewModel.navigateToPlaylistId = "history" }
                }
                Menu(str("settings_cat_playback")) {
                    Item(str("player_play_pause"), enabled = hasTrack) { playerViewModel.togglePlayPause() }
                    Item(str("player_previous"), enabled = hasTrack) { playerViewModel.smartPrevious() }
                    Item(str("player_next"), enabled = hasTrack) { playerViewModel.playNext() }
                    Separator()
                    CheckboxItem(str("menu_shuffle"), checked = playerViewModel.uiShuffleEnabled, onCheckedChange = { playerViewModel.toggleShuffle() })
                    Item(str(when (playerViewModel.uiRepeatMode.name) {
                        "ALL" -> "menu_repeat_all"
                        "ONE" -> "menu_repeat_one"
                        else -> "menu_repeat"
                    })) { playerViewModel.toggleRepeatMode() }
                    Separator()
                    CheckboxItem(str("shortcut_mute"), checked = playerViewModel.uiVolume <= 0.001f, onCheckedChange = { playerViewModel.toggleMute() })
                }
                Menu(str("menu_window")) {
                    Item(str("player_queue")) { playerViewModel.navigateToPlaylistId = "expanded_queue" }
                    CheckboxItem(
                        str("player_lyrics"),
                        checked = playerViewModel.showLyricsSheet,
                        enabled = hasTrack,
                        onCheckedChange = { playerViewModel.showLyricsSheet = it },
                    )
                    Item(str(if (playerViewModel.isMiniPlayerVisible) "menu_mini_player_hide" else "menu_mini_player_show")) { playerViewModel.toggleMiniPlayer() }
                    Separator()
                    Item(str("btn_fullscreen")) {
                        val state = com.alananasss.kittytune.core.AppWindowState
                        state.fullScreen = !state.fullScreen
                    }
                }
            }
        }

        // The main window's place, hoisted so it survives the window being dropped while in the tray.
        val windowState = remember {
            val usable = com.alananasss.kittytune.core.ScreenGeometry.usableAt()
            val w = minOf(1440, usable.width)
            val h = minOf(900, usable.height)
            androidx.compose.ui.window.WindowState(
                size = DpSize(w.dp, h.dp),
                position = androidx.compose.ui.window.WindowPosition(
                    (usable.x + (usable.width - w) / 2).dp,
                    (usable.y + (usable.height - h) / 2).dp,
                ),
            )
        }

        // A real full screen rather than an overlay that covers the window (issue #33). Tao does it natively
        // (borderless, sized to the monitor, kept under DWM on Windows). The placement it came from is put back
        // on the way out: maximised for somebody who had it maximised, floating otherwise.
        var placementBeforeFullScreen by remember { mutableStateOf(androidx.compose.ui.window.WindowPlacement.Floating) }
        val isAppFullScreen = com.alananasss.kittytune.core.AppWindowState.fullScreen

        CompositionLocalProvider(
            dev.nucleusframework.window.tao.LocalWindowExceptionHandlerFactory provides dev.nucleusframework.window.tao.WindowExceptionHandlerFactory { _ ->
                androidx.compose.ui.window.WindowExceptionHandler { throwable ->
                    if (!isBenignWindowFailure(throwable)) {
                        com.alananasss.kittytune.core.NativeRuntime.dumpHeapOnOutOfMemory(throwable)
                        throw throwable
                    }
                }
            }
        ) {
        // Keys whose press was taken as a shortcut, so their release is taken too. A focused button clicks on
        // the release of Space or Enter without asking whether it saw the press: after the play button in the
        // full player had been clicked with the mouse it kept the focus, and Space then paused on the press and
        // played again on the release — the pause that "only works every other time".
        val shortcutKeysHeld = remember { mutableSetOf<Key>() }
        val mainWindowClose: () -> Unit = {
            if (stopOnTaskClear && com.alananasss.kittytune.data.alarm.AlarmCenter.hasUpcoming()) {
                // Quitting here would silence the alarm. The music stops as it would have, the app waits in the tray.
                playerViewModel.pause()
                isWindowVisible = false
                com.alananasss.kittytune.data.alarm.AlarmCenter.explainTray()
            } else if (stopOnTaskClear) {
                exitApp()
            } else {
                isWindowVisible = false
            }
        }
        val mainPreviewKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
            handleMainWindowKey(event, shortcutKeysHeld)
        }
        val mainKeyEvent: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
            if (com.alananasss.kittytune.ui.game.GameKeys.active) {
                false
            } else if (!com.alananasss.kittytune.core.TextInputTracker.isFocused()) {
                com.alananasss.kittytune.core.GlobalShortcutDispatcher.dispatch(event)
            } else false
        }

        val windowsTitleBarStyle by prefsForTray.windowsTitleBarStyleFlow()
            .collectAsState(initial = prefsForTray.getWindowsTitleBarStyle())

        // Below this the three-panel layout breaks down and the app can crash (issue #27). Given to the window itself:
        // set afterwards with setMinimumSize, it was wiped by the window's own minimumSize (none) on its next pass,
        // so the window could be dragged down to almost nothing (tester round, item 12).
        val mainMinimumSize = remember {
            val usable = com.alananasss.kittytune.core.ScreenGeometry.usableAt()
            DpSize(minOf(960, usable.width).dp, minOf(600, usable.height).dp)
        }

        if (isWindowComposed) androidx.compose.runtime.key(windowGeneration) {
            // On Windows, always host the app in a single DecoratedWindow so switching between all
            // 4 title bar styles (Windows Themed, Windows System, KittyTune Material 3, Colored dots)
            // updates in-place with zero window recreation and zero UI reset (#56).
            if (isWindowsHost) {
                dev.nucleusframework.application.DecoratedWindow(
                    visible = isWindowVisible,
                    onCloseRequest = mainWindowClose,
                    title = "KittyTune",
                    icon = appIcon,
                    state = windowState,
                    minimumSize = mainMinimumSize,
                    onPreviewKeyEvent = mainPreviewKey,
                    onKeyEvent = mainKeyEvent,
                ) {
                    MainWindowBody(
                        window = nucleusWindow,
                        decoratedScope = this,
                        windowsTitleBarStyle = windowsTitleBarStyle,
                        appIcon = appIcon,
                        windowState = windowState,
                        placementBeforeFullScreen = placementBeforeFullScreen,
                        onPlacementBeforeFullScreen = { placementBeforeFullScreen = it },
                        isAppFullScreen = isAppFullScreen,
                        isWindowVisible = isWindowVisible,
                        mainWindowDrawn = mainWindowDrawn,
                        onMainWindowDrawn = { mainWindowDrawn = true },
                        trainStartupCache = trainStartupCache,
                        onExitApplication = { exitApplication() },
                        showMacAbout = showMacAbout,
                        onDismissMacAbout = { showMacAbout = false },
                        playerViewModel = playerViewModel,
                        onWindowFocusLost = { shortcutKeysHeld.clear() },
                    )
                }
            } else {
                dev.nucleusframework.application.Window(
                    visible = isWindowVisible,
                    onCloseRequest = mainWindowClose,
                    title = "KittyTune",
                    icon = appIcon,
                    state = windowState,
                    onPreviewKeyEvent = mainPreviewKey,
                    onKeyEvent = mainKeyEvent,
                ) {
                    MainWindowBody(
                        window = nucleusWindow,
                        decoratedScope = null,
                        windowsTitleBarStyle = windowsTitleBarStyle,
                        appIcon = appIcon,
                        windowState = windowState,
                        placementBeforeFullScreen = placementBeforeFullScreen,
                        onPlacementBeforeFullScreen = { placementBeforeFullScreen = it },
                        isAppFullScreen = isAppFullScreen,
                        isWindowVisible = isWindowVisible,
                        mainWindowDrawn = mainWindowDrawn,
                        onMainWindowDrawn = { mainWindowDrawn = true },
                        trainStartupCache = trainStartupCache,
                        onExitApplication = { exitApplication() },
                        showMacAbout = showMacAbout,
                        onDismissMacAbout = { showMacAbout = false },
                        playerViewModel = playerViewModel,
                        onWindowFocusLost = { shortcutKeysHeld.clear() },
                    )
                }
            }
        } // End Main Window
        } // End CompositionLocalProvider

        // Menus of the floating windows, as standalone native panels (see FloatingMenuWindow).
        com.alananasss.kittytune.ui.common.FloatingMenuHost()

        if (playerViewModel.isMiniPlayerVisible) {
            com.alananasss.kittytune.ui.player.mini.MiniLyricsPlayerWindow(
                viewModel = playerViewModel,
                isAppFullScreen = isAppFullScreen,
                onOpenMainWindow = { showMainWindow() },
            )
        }

        // The Kitty pet: the Android home-screen widget as a floating window, always on top. When it
        // is set to live inside the app instead, MainScreen draws it there and no window is created.
        if (
            com.alananasss.kittytune.ui.pet.PetWindowState.visible &&
            com.alananasss.kittytune.ui.pet.PetWindowState.placement == com.alananasss.kittytune.ui.pet.PetPlacement.DESKTOP
        ) {
            com.alananasss.kittytune.ui.pet.PetDesktopWindow(
                isAppFullScreen = isAppFullScreen,
                onOpenMainWindow = { showMainWindow() },
                onOpenSettings = {
                    showMainWindow()
                    playerViewModel.navigateToPlaylistId = "pet_settings"
                },
                onPlayPause = { playerViewModel.togglePlayPause() },
            )
        }
    } // End application
} // End main

@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun MainWindowBody(
    window: dev.nucleusframework.application.NucleusWindow,
    decoratedScope: dev.nucleusframework.window.DecoratedWindowScope?,
    windowsTitleBarStyle: com.alananasss.kittytune.data.local.WindowsTitleBarStyle,
    appIcon: androidx.compose.ui.graphics.painter.Painter?,
    windowState: androidx.compose.ui.window.WindowState,
    placementBeforeFullScreen: androidx.compose.ui.window.WindowPlacement,
    onPlacementBeforeFullScreen: (androidx.compose.ui.window.WindowPlacement) -> Unit,
    isAppFullScreen: Boolean,
    isWindowVisible: Boolean,
    mainWindowDrawn: Boolean,
    onMainWindowDrawn: () -> Unit,
    trainStartupCache: Boolean,
    onExitApplication: () -> Unit,
    showMacAbout: Boolean,
    onDismissMacAbout: () -> Unit,
    playerViewModel: PlayerViewModel,
    onWindowFocusLost: () -> Unit = {},
) {
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("window content composing")
    androidx.compose.runtime.DisposableEffect(window) {
        MainWindowHandle.window = window
        com.alananasss.kittytune.core.NativeFileDialog.owner = window
        onDispose {
            if (MainWindowHandle.window === window) MainWindowHandle.window = null
            if (com.alananasss.kittytune.core.NativeFileDialog.owner === window) com.alananasss.kittytune.core.NativeFileDialog.owner = null
        }
    }
    com.alananasss.kittytune.core.AppClipboard.attach(androidx.compose.ui.platform.LocalClipboard.current)
    com.alananasss.kittytune.ui.theme.TextCaches.attach(androidx.compose.ui.platform.LocalFontFamilyResolver.current)
    LaunchedEffect(window) {
        val timeline = com.alananasss.kittytune.utils.StartupTimeline
        if (timeline.isEnabled) {
            androidx.compose.runtime.withFrameNanos { timeline.markOnce("first frame callback") }
            timeline.traceUntilWindowVisible({ window.isShowingOnScreen() })
        }
    }
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("coil: start")
    setSingletonImageLoaderFactory { ImageLoaderFactory.create() }
    com.alananasss.kittytune.utils.StartupTimeline.markOnce("coil: done")

    // Coming back to the app re-reads where a synced session stands, and releases/re-engages the
    // Windows fullscreen taskbar hint so taskbar apps can surface cleanly on top of fullscreen (#10).
    LaunchedEffect(window) {
        window.focusFlow.collect { focused ->
            if (focused) com.alananasss.kittytune.core.LinuxWorkingSet.repaintWindows()
            if (com.alananasss.kittytune.data.theme.WindowsFullScreen.isWindows) {
                com.alananasss.kittytune.data.theme.WindowsFullScreen.onFocusChanged(window, focused)
            }
            if (focused) playerViewModel.refreshSyncedPlaybackOnForeground()
        }
    }

    // The plain Window (macOS, Linux) takes no minimum size of its own and keeps this one; the Windows
    // DecoratedWindow is given it directly, see mainMinimumSize.
    if (decoratedScope == null) {
        LaunchedEffect(window) {
            val usable = com.alananasss.kittytune.core.ScreenGeometry.usableAt(window = window.tao)
            window.setMinimumSize(DpSize(minOf(960, usable.width).dp, minOf(600, usable.height).dp))
        }
    }

    // Full screen, asked by the full player or the lyrics.
    LaunchedEffect(isAppFullScreen) {
        val placement = windowState.placement
        if (isAppFullScreen) {
            if (placement != androidx.compose.ui.window.WindowPlacement.Fullscreen) {
                onPlacementBeforeFullScreen(placement)
            }
            if (com.alananasss.kittytune.data.theme.WindowsFullScreen.isWindows) {
                com.alananasss.kittytune.data.theme.WindowsFullScreen.enter(window)
            }
            windowState.placement = androidx.compose.ui.window.WindowPlacement.Fullscreen
        } else if (placement == androidx.compose.ui.window.WindowPlacement.Fullscreen) {
            if (com.alananasss.kittytune.data.theme.WindowsFullScreen.isWindows) {
                com.alananasss.kittytune.data.theme.WindowsFullScreen.exit(window)
            }
            windowState.placement = placementBeforeFullScreen
        }
    }
    // Left by the system (Escape in the macOS full-screen Space, a minimise): the app follows.
    LaunchedEffect(window) {
        window.fullscreenFlow.collect { fullscreen ->
            if (!fullscreen && com.alananasss.kittytune.core.AppWindowState.fullScreen) {
                com.alananasss.kittytune.core.AppWindowState.fullScreen = false
            }
        }
    }

    val prefs = remember { PlayerPreferences() }
    val uiScale by prefs.uiScaleFlow().collectAsState(initial = prefs.getUiScale())
    val currentDensity = LocalDensity.current
    val customDensity = currentDensity.withUiScale(uiScale)

    val windowSeenFlow = com.alananasss.kittytune.core.rememberWindowSeenFlow(window, isWindowVisible)
    val windowSeen by windowSeenFlow.collectAsState()
    com.alananasss.kittytune.core.TrimMemoryWhileHidden(window, isWindowVisible)

    val windowFocused = com.alananasss.kittytune.core.rememberWindowFocused(window)
    LaunchedEffect(windowFocused) {
        if (!windowFocused) onWindowFocusLost()
    }

    CompositionLocalProvider(
        LocalDensity provides customDensity,
        com.alananasss.kittytune.core.LocalWindowSeen provides windowSeen,
        com.alananasss.kittytune.core.LocalWindowSeenFlow provides windowSeenFlow,
        com.alananasss.kittytune.core.LocalWindowFocused provides windowFocused,
        *com.alananasss.kittytune.core.awtFreeLocals(),
    ) {
        KittyTuneTheme {
            if (showMacAbout) {
                com.alananasss.kittytune.ui.profile.AboutDialog(
                    onDismiss = onDismissMacAbout,
                    onCreditsClick = { playerViewModel.navigateToPlaylistId = "credits" }
                )
            }
            // Keeps DWM caption / border & immersive dark mode synced with the chosen title bar style.
            ThemedTitleBarEffect(window, windowsTitleBarStyle)
            com.alananasss.kittytune.core.CaptureGraphicsInUseEffect()

            val windowContent: @Composable () -> Unit = {
                androidx.compose.foundation.layout.Box(
                    modifier = if (mainWindowDrawn) Modifier else Modifier.drawWithContent {
                        drawContent()
                        if (!mainWindowDrawn) {
                            com.alananasss.kittytune.core.UiThread.post {
                                if (!mainWindowDrawn) {
                                    com.alananasss.kittytune.utils.StartupTimeline.markOnce("window content drawn")
                                    onMainWindowDrawn()
                                    if (trainStartupCache) {
                                        println("KittyTune startup cache training finished")
                                        onExitApplication()
                                    }
                                }
                            }
                        }
                    },
                    propagateMinConstraints = true,
                ) {
                    Surface {
                        if (System.getProperty("kittytune.splashProbe") == "true") {
                            androidx.compose.material3.Text("KittyTune")
                        } else {
                            AppRouter(playerViewModel = playerViewModel)
                        }
                    }
                    com.alananasss.kittytune.ui.alarm.AlarmRingingOverlay(playerViewModel)
                    // Closing dialogs fade out over the app, drawn above it.
                    com.alananasss.kittytune.core.DialogExitHost()
                }
            }

            com.alananasss.kittytune.ui.theme.ProvideWallpaper {
            if (decoratedScope != null) {
                with(decoratedScope) {
                    WindowScaffold(
                        titleBar = {
                            if (!isAppFullScreen) {
                                WindowsCustomTitleBar(
                                    window = window,
                                    title = "KittyTune",
                                    appIcon = appIcon,
                                    style = windowsTitleBarStyle,
                                )
                            }
                        },
                        titleBarPlacement = dev.nucleusframework.window.TitleBarPlacement.Docked,
                        controlButtonsDirection = dev.nucleusframework.window.ControlButtonsDirection.Ltr,
                    ) {
                        windowContent()
                    }
                }
            } else {
                windowContent()
            }
            }
        }
    }
}

/** Failures of a window being torn down while a frame was still in flight: nothing to report. */
private fun isBenignWindowFailure(throwable: Throwable): Boolean {
    var curr: Throwable? = throwable
    while (curr != null) {
        val msg = curr.message.orEmpty()
        if (msg.contains("RootNodeOwner is already disposed", ignoreCase = true) ||
            (msg.contains("ComposeScene", ignoreCase = true) && msg.contains("disposed", ignoreCase = true)) ||
            msg.contains("Owner is already disposed", ignoreCase = true)
        ) {
            return true
        }
        curr = curr.cause
    }
    return false
}

/** The main window's keyboard shortcuts, seen before the focused element gets the key. */
private fun handleMainWindowKey(event: androidx.compose.ui.input.key.KeyEvent, shortcutKeysHeld: MutableSet<Key>): Boolean {
    if (com.alananasss.kittytune.ui.game.GameKeys.active) {
        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
            com.alananasss.kittytune.ui.game.GameKeys.escape()
            return true
        }
        return com.alananasss.kittytune.ui.game.GameKeys.handle(event)
    }
    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
        DesktopBackDispatcher.onBack()
        return true
    }
    if (event.type == KeyEventType.KeyDown && !com.alananasss.kittytune.core.TextInputTracker.isFocused()) {
        val isShift = event.isShiftPressed
        val isCtrl = event.isCtrlPressed
        val isAlt = event.isAltPressed
        val isMeta = event.isMetaPressed
        val noModifiers = !isShift && !isCtrl && !isAlt && !isMeta
        if (noModifiers && event.key == Key.F11) {
            if (shortcutKeysHeld.add(event.key)) {
                val windowState = com.alananasss.kittytune.core.AppWindowState
                windowState.fullScreen = !windowState.fullScreen
            }
            return true
        }
        val char = event.utf16CodePoint.toChar()
        // Ignore OS key-repeat while M is held so deliberate rapid taps toggle freely without strobing.
        if (noModifiers && event.key == Key.M && event.key in shortcutKeysHeld) return true

        if (isCtrl) {
            when (event.key) {
                Key.Equals, Key.NumPadAdd -> {
                    val prefs = PlayerPreferences()
                    prefs.setUiScale((prefs.getUiScale() + 0.1f).coerceAtMost(1.3f))
                    return true
                }
                Key.Minus, Key.NumPadSubtract -> {
                    val prefs = PlayerPreferences()
                    prefs.setUiScale((prefs.getUiScale() - 0.1f).coerceAtLeast(0.7f))
                    return true
                }
                else -> if (char == '0' || char == 'à') {
                    PlayerPreferences().setUiScale(1.0f)
                    return true
                }
            }
        }
        val isNumberKey = when (event.key) {
            Key.Zero, Key.One, Key.Two, Key.Three, Key.Four,
            Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine,
            Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4,
            Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9 -> true
            else -> char in '0'..'9' || char in listOf('à', '&', 'é', '"', '\'', '(', '-', 'è', '_', 'ç')
        }

        val isShortcutKey = when {
            !isCtrl && !isAlt && !isMeta -> when {
                isNumberKey -> true
                noModifiers -> when (event.key) {
                    Key.Spacebar, Key.M, Key.L, Key.R, Key.S, Key.P, Key.H, Key.Q,
                    Key.DirectionLeft, Key.DirectionRight, Key.G -> true
                    else -> false
                }
                isShift -> when (event.key) {
                    Key.DirectionRight, Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown, Key.L, Key.S -> true
                    else -> false
                }
                else -> false
            }
            else -> false
        }

        return if (isShortcutKey) {
            com.alananasss.kittytune.core.GlobalShortcutDispatcher.dispatch(event)
            shortcutKeysHeld += event.key
            true
        } else {
            false
        }
    }
    return event.type == KeyEventType.KeyUp && shortcutKeysHeld.remove(event.key)
}

/**
 * Keeps the native Windows title bar in step with the palette while retaining the system controls (DWM caption
 * colours on the window's HWND). macOS and Linux keep the system's own title bar.
 */
@Composable
private fun ThemedTitleBarEffect(
    window: dev.nucleusframework.application.NucleusWindow,
    style: com.alananasss.kittytune.data.local.WindowsTitleBarStyle,
) {
    val enabled = style != com.alananasss.kittytune.data.local.WindowsTitleBarStyle.NATIVE_SYSTEM

    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val caption = if (style.usesCustomChrome) scheme.surfaceContainerLowest else scheme.surfaceContainerLow
    val captionText = scheme.onSurface
    val dark = caption.luminance() < 0.5f

    // Retry once after window realization without cancelling/restarting a 400ms delay on every
    // color frame while the dynamic theme cross-fades.
    val latestCaption by androidx.compose.runtime.rememberUpdatedState(caption)
    val latestCaptionText by androidx.compose.runtime.rememberUpdatedState(captionText)
    val latestDark by androidx.compose.runtime.rememberUpdatedState(dark)

    androidx.compose.runtime.LaunchedEffect(window, enabled) {
        kotlinx.coroutines.delay(400)
        if (enabled) {
            com.alananasss.kittytune.data.theme.WindowsTitleBar.apply(window, latestCaption, latestCaptionText, latestDark)
        } else {
            com.alananasss.kittytune.data.theme.WindowsTitleBar.reset(window)
        }
    }

    androidx.compose.runtime.LaunchedEffect(enabled, caption, captionText, dark) {
        if (enabled) {
            com.alananasss.kittytune.data.theme.WindowsTitleBar.apply(window, caption, captionText, dark)
        } else {
            com.alananasss.kittytune.data.theme.WindowsTitleBar.reset(window)
        }
    }
}

internal data class ScreenMetricsDp(
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val usableBoundsDp: com.alananasss.kittytune.core.ScreenRect,
    val scaleX: Float,
    val scaleY: Float,
)

/** The monitor at a dp point (or the primary one), in dp, from [com.alananasss.kittytune.core.ScreenGeometry]. */
internal fun getScreenMetricsDp(
    x: Int? = null,
    y: Int? = null,
): ScreenMetricsDp {
    val geometry = com.alananasss.kittytune.core.ScreenGeometry
    val screen = geometry.screenAt(x, y)
    val usable = geometry.usableAt(x, y)
    val scale = geometry.scaleAt(x, y)
    return ScreenMetricsDp(
        screenWidthDp = screen.width,
        screenHeightDp = screen.height,
        usableBoundsDp = com.alananasss.kittytune.core.ScreenRect(usable.x, usable.y, usable.width.coerceAtLeast(600), usable.height.coerceAtLeast(400)),
        scaleX = scale,
        scaleY = scale,
    )
}

internal fun isFullOrMaximizedDimension(
    curW: Int,
    curH: Int,
    metrics: ScreenMetricsDp,
): Boolean {
    val isNearScreen = curW >= metrics.screenWidthDp - 24 && curH >= metrics.screenHeightDp - 24
    val isNearUsable = curW >= metrics.usableBoundsDp.width - 24 && curH >= metrics.usableBoundsDp.height - 24
    return isNearScreen || isNearUsable
}

internal fun clampFloatingBounds(
    requestedW: Int,
    requestedH: Int,
    requestedX: Int?,
    requestedY: Int?,
    usable: com.alananasss.kittytune.core.ScreenRect,
): com.alananasss.kittytune.core.ScreenRect {
    val minW = minOf(960, usable.width)
    val minH = minOf(600, usable.height)
    val w = requestedW.coerceIn(minW, usable.width)
    val h = requestedH.coerceIn(minH, usable.height)

    val usableMaxX = usable.x + usable.width
    val usableMaxY = usable.y + usable.height

    var x = requestedX ?: (usable.x + (usable.width - w) / 2)
    var y = requestedY ?: (usable.y + (usable.height - h) / 2)

    if (x + w > usableMaxX) x = usableMaxX - w
    if (x < usable.x) x = usable.x
    if (y + h > usableMaxY) y = usableMaxY - h
    if (y < usable.y) y = usable.y

    return com.alananasss.kittytune.core.ScreenRect(x, y, w, h)
}
