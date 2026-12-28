@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.launch
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.onClick
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.text.BasicTextField
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.ScrollableLazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.alananasss.kittytune.core.pluralStr
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton

import com.alananasss.kittytune.ui.common.pressScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.shimmerCardSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerCardTitleFraction
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.common.escapeDismisses
import com.alananasss.kittytune.ui.common.focusLossDismisses
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.ui.library.*
import com.alananasss.kittytune.ui.library.LibraryViewModel
import com.alananasss.kittytune.ui.library.OwnershipFilter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.material.icons.rounded.*
import com.alananasss.kittytune.ui.player.PlayerViewModel
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.alananasss.kittytune.ui.modifiers.squish

import com.alananasss.kittytune.ui.home.HomeViewModel
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Album

/**
 * Left panel: primary navigation on top, then "Your Library" — search, create,
 * filter chips, four display modes (compact list / list / cover grid / titled grid),
 * a collapsed icon rail, and a full-screen mode (see [LibraryPanel]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sidebar(
    navController: NavController,
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    homeViewModel: HomeViewModel? = null,
    onToggleCollapse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    com.alananasss.kittytune.ui.debug.TraceRecompositions("Sidebar")
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Whole sections of the app somebody may never open; Home always stays (issue #33).
    val navPrefs = remember { PlayerPreferences() }
    val navLayout by navPrefs.sidebarNavLayoutFlow()
        .collectAsState(initial = navPrefs.getSidebarNavLayout())

    // How far into a collapse the panel is, read from the width it is actually being laid out at rather
    // than from an animation of this file's own. `MainScreen` puts that width on a spring; a second
    // schedule here could only ever finish too early or too late, which is the "doesn't look smooth, it
    // looks abrupt" half of the report. See [SidebarMorph] for the rest of the reasoning.
    BoxWithConstraints(modifier) {
    val expandedWidth = libraryViewModel.sidebarWidth.dp
    val collapse = SidebarMorph.progressFor(
        expanded = expandedWidth,
        actual = maxWidth,
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(PANEL_GUTTER.dp),
    ) {

        // --- top card: Home / Explore ------------------------------------------------
        Surface(
            shape = PanelShape,
            color = com.alananasss.kittytune.ui.theme.panelColor(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Laid out at the panel's real width now, not pinned to one of the two end states. The
            // pinning existed because a label re-wrapped as the panel narrowed; the labels are single
            // non-wrapping lines that leave through [pushedBack], so there is nothing left to re-wrap
            // and the rows can simply follow the edge (issue #33).
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // The rest, in the order and with the rows the settings page arranged.
                // No inbox without an account: Messages is left out in guest mode, whatever the layout says.
                val canMessage = com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId)
                navLayout.filter {
                    it.isVisible && (canMessage || (it.key != PlayerPreferences.SIDEBAR_NAV_MESSAGES && it.key != PlayerPreferences.SIDEBAR_NAV_NOTIFICATIONS))
                }.forEach { entry ->
                    val destination = SidebarDestinations.ALL[entry.key] ?: return@forEach
                    key(destination.key) {
                        val isSearchRow = destination.key == PlayerPreferences.SIDEBAR_NAV_SEARCH
                        val isHomeRow = destination.key == PlayerPreferences.SIDEBAR_NAV_HOME
                        val isPetRow = destination.key == PlayerPreferences.SIDEBAR_NAV_PET
                        val isSettingsRow = destination.key == PlayerPreferences.SIDEBAR_NAV_SETTINGS
                        val isMessagesRow = destination.key == PlayerPreferences.SIDEBAR_NAV_MESSAGES
                        val isNotificationsRow = destination.key == PlayerPreferences.SIDEBAR_NAV_NOTIFICATIONS
                        val unreadMessages by com.alananasss.kittytune.data.messages.MessagesRepository.unreadCount.collectAsState()
                        val newActivities by com.alananasss.kittytune.data.notifications.NotificationsRepository.unreadCount.collectAsState()
                        val onPetPage = com.alananasss.kittytune.ui.profile.SettingsNavigation.current.pages.firstOrNull() ==
                            com.alananasss.kittytune.ui.profile.SettingsSubPage.PET
                        val searching = homeViewModel?.isSearching == true
                        SidebarNavItem(
                            label = str(destination.labelKey),
                            selected = (currentRoute == destination.route || (isMessagesRow && currentRoute?.startsWith("chat/") == true)) && when {
                                isSearchRow -> searching
                                isHomeRow -> !searching
                                // both live on the settings route: the pet row owns its page
                                isPetRow -> onPetPage
                                isSettingsRow -> !onPetPage
                                else -> true
                            },
                            iconSelected = destination.iconSelected,
                            iconUnselected = destination.iconUnselected,
                            collapse = collapse,
                            expandedWidth = expandedWidth,
                            badge = when {
                                isMessagesRow -> unreadMessages
                                isNotificationsRow -> newActivities
                                else -> 0
                            },
                        ) {
                            playerViewModel.showLyricsSheet = false
                            when {
                                isSearchRow -> homeViewModel?.activateSearch()
                                isHomeRow -> homeViewModel?.clearSearch()
                                isPetRow -> com.alananasss.kittytune.ui.profile.SettingsNavigation.go(com.alananasss.kittytune.ui.profile.SettingsSubPage.PET.place)
                            }
                            if (currentRoute != destination.route) {
                                navController.navigate(destination.route) { launchSingleTop = true }
                            }
                        }
                    }
                }
            }
        }

        // --- library card ------------------------------------------------------------
        LibraryPanel(
            libraryViewModel = libraryViewModel,
            playerViewModel = playerViewModel,
            fullScreen = false,
            collapse = collapse,
            onImport = {
                playerViewModel.showLyricsSheet = false
                navController.navigate("music_import")
            },
            onHistory = {
                playerViewModel.showLyricsSheet = false
                navController.navigate("history")
            },
            onUpload = {
                playerViewModel.showLyricsSheet = false
                navController.navigate("upload")
            },
            onStudio = {
                playerViewModel.showLyricsSheet = false
                navController.navigate("studio")
            },
            onToggleCollapse = onToggleCollapse,
            modifier = Modifier.weight(1f),
        )

        SidebarProfileRow(
            playerViewModel = playerViewModel,
            navController = navController,
            libraryViewModel = libraryViewModel,
            collapse = collapse,
            expandedWidth = expandedWidth,
        )
    }
    }
}

@Composable
private fun TrackSidebarPopup(isOpen: Boolean, libraryViewModel: LibraryViewModel) {
    DisposableEffect(isOpen) {
        if (isOpen) {
            libraryViewModel.registerSidebarPopup()
        }
        onDispose {
            if (isOpen) {
                libraryViewModel.unregisterSidebarPopup()
            }
        }
    }
}

/**
 * The account, at the bottom of the panel where it is always in the same place (issue #33).
 *
 * "You can have an avatar with all the buttons (profile, upload, settings, support, etc.), move it to the
 * bottom of the left panel so that it is already in place, because now it is not always easy to get to
 * it, but it is always there — a visible and convenient location."
 *
 * It lived at the right end of the top bar, which is the part of that bar the search field pushes around:
 * at a narrow window or a large UI scale it was the thing that moved. The bottom of the sidebar does not
 * move, and it is where every other desktop player keeps the account.
 *
 * Same geometry as everything else in this panel — the avatar is 24 dp at [SidebarMorph.ICON_INSET], so
 * its centre is on the line the navigation icons and every entry's artwork stand on, and the name beside
 * it leaves through [pushedBack] like any other label.
 */
@Composable
private fun SidebarProfileRow(
    playerViewModel: PlayerViewModel,
    navController: NavController,
    libraryViewModel: LibraryViewModel,
    collapse: Float,
    expandedWidth: Dp = 300.dp,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    TrackSidebarPopup(showMenu || showAboutDialog, libraryViewModel)

    if (showAboutDialog) {
        com.alananasss.kittytune.ui.profile.AboutDialog(
            onDismiss = { showAboutDialog = false },
            onCreditsClick = {
                showAboutDialog = false
                playerViewModel.isPlayerExpanded = false
                playerViewModel.showLyricsSheet = false
                navController.navigate("credits")
            }
        )
    }

    LaunchedEffect(Unit) {
        if (playerViewModel.currentUser == null) playerViewModel.fetchUserProfile()
    }

    val rawAvatar = playerViewModel.currentUser?.avatarUrl
    val avatarUrl = rawAvatar.getHighResAvatarUrl()
    val name = playerViewModel.currentUser?.username ?: str("profile_menu_login")

    Surface(
        shape = PanelShape,
        color = com.alananasss.kittytune.ui.theme.panelColor(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
            Tip(name, enabled = collapse >= 1f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMenu = true }
                        .padding(start = SidebarMorph.ICON_INSET, end = 8.dp)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!avatarUrl.isNullOrEmpty() && !rawAvatar.isDefaultAvatar()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = null,
                            error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                            fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(SidebarMorph.ICON_SIZE).clip(CircleShape),
                        )
                    } else {
                        androidx.compose.foundation.Image(
                            painter = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(SidebarMorph.ICON_SIZE).clip(CircleShape),
                        )
                    }
                    val maxLabelWidth = (expandedWidth - SidebarMorph.ICON_INSET - SidebarMorph.ICON_SIZE - 8.dp).coerceAtLeast(0.dp)
                    Box(Modifier.pushedBack(collapse, maxWidth = maxLabelWidth).padding(start = SidebarMorph.LABEL_GAP)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            softWrap = false,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            ProfileMenu(
                expanded = showMenu,
                onDismiss = { showMenu = false },
                playerViewModel = playerViewModel,
                navController = navController,
                onAbout = { showAboutDialog = true },
            )
        }
    }
}

/**
 * The same four destinations the top bar's avatar offered, plus signing in or out — in reverse reading order,
 * deliberately (issue #33).
 *
 * "Previously the 'Log Out' button was at the very bottom, and it was impossible to accidentally click on it since
 * it was so low. I think we should do it like this: at the bottom, there should be a 'Profile' button, then
 * 'Upload', then 'Settings', 'Support', and only then 'Log Out'."
 *
 * The anchor is the last row of the sidebar, so this menu has no room beneath it and Compose flips it upward: its
 * *bottom* edge lands on the avatar the pointer just clicked. Listing the items in reading order therefore put
 * "Log Out" directly under the cursor — one careless second click and the session was gone. Reversed, the item
 * against the cursor is "Profile" and signing out is the furthest thing in the menu from it, which is the property
 * the account controls had when they lived at the bottom of the panel as plain rows.
 *
 * So the source reads bottom-to-top on purpose. It is not a list somebody put in backwards.
 */
@Composable
private fun ProfileMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    playerViewModel: PlayerViewModel,
    navController: NavController,
    onAbout: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        val isGuest = playerViewModel.currentUserId == 0L
        ProfileMenuItem(
            label = if (isGuest) str("profile_menu_login") else str("profile_menu_logout"),
            icon = if (isGuest) Icons.AutoMirrored.Rounded.Login else Icons.AutoMirrored.Rounded.Logout,
            tint = if (isGuest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        ) {
            onDismiss()
            com.alananasss.kittytune.data.TokenManager.logout()
        }
        if (!isGuest) ProfileMenuItem(str("onboard_account_switch"), Icons.Rounded.SwapHoriz) {
            onDismiss()
            com.alananasss.kittytune.ui.setup.AccountLauncher.requested = true
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
        ProfileMenuItem(str("menu_about"), Icons.Rounded.Info) {
            onDismiss()
            onAbout()
        }
        if (!isGuest) ProfileMenuItem(str("yearly_playback_title"), androidx.compose.material.icons.Icons.Rounded.Celebration) {
            onDismiss()
            playerViewModel.showLyricsSheet = false
            navController.navigate("wrapped_hub")
        }
        ProfileMenuItem(str("profile_menu_settings"), Icons.Rounded.Settings) {
            onDismiss()
            playerViewModel.showLyricsSheet = false
            navController.navigate("settings")
        }
        ProfileMenuItem(str("nav_profile"), Icons.Rounded.AccountCircle) {
            onDismiss()
            playerViewModel.showLyricsSheet = false
            playerViewModel.navigateToPlaylistId = "profile:${playerViewModel.currentUserId}"
        }
    }
}

@Composable
private fun ProfileMenuItem(
    label: String,
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) },
        onClick = onClick,
    )
}


/** Left/right click handling shared by all library entry composables. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.libClicks(onClick: () -> Unit, onRightClick: (() -> Unit)?): Modifier =
    if (onRightClick != null) {
        this
            .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onRightClick)
            .clickable(onClick = onClick)
    } else {
        this.clickable(onClick = onClick)
    }

/**
 * A single item shown in the library, regardless of display mode: either a
 * pinned collection (icon over a gradient) or a playlist/album/artist artwork.
 */
internal data class LibEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String? = null,
    val icon: ImageVector? = null,
    /** An imported image standing in for [icon]. See [LibraryTileIcons]. */
    val iconPath: String? = null,
    val gradient: List<Color>? = null,
    /**
     * A single tonal fill, used instead of [gradient] when set.
     *
     * Material 3 tiles are flat tonal surfaces; a two-stop gradient between a role and its container
     * is what made these look cheap next to the rest of the app (issue #33).
     */
    val flatColor: Color? = null,
    /** Colour of [icon] over the fill. White when the fill is one of the fixed gradients. */
    val iconTint: Color = Color.White,
    val round: Boolean = false,
    val destination: String,
    val playlist: com.alananasss.kittytune.domain.Playlist? = null,
    val folder: com.alananasss.kittytune.data.local.LibraryFolder? = null,
    val track: com.alananasss.kittytune.domain.Track? = null,
    val isPinned: Boolean = false,
)

/**
 * The library card itself. Used at sidebar width inside [Sidebar] and at full
 * content width by MainScreen when [LibraryViewModel.isLibraryFullScreen] is on
 * (it then replaces the center panel but never covers the Now Playing panel).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryPanel(
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    fullScreen: Boolean,
    /** How far into a collapse the panel is: 0 open, 1 a rail. See [SidebarMorph]. */
    collapse: Float = 0f,
    onImport: () -> Unit = {},
    onHistory: () -> Unit = {},
    onUpload: () -> Unit = {},
    onStudio: () -> Unit = {},
    onToggleCollapse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderForMenu by remember { mutableStateOf<com.alananasss.kittytune.data.local.LibraryFolder?>(null) }
    var folderToRename by remember { mutableStateOf<com.alananasss.kittytune.data.local.LibraryFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<com.alananasss.kittytune.data.local.LibraryFolder?>(null) }
    var playlistForMenu by remember { mutableStateOf<com.alananasss.kittytune.domain.Playlist?>(null) }
    // Hidden from the library (tester's list, 68): an upload's own menu and the folder entry the folder menu hides.
    var uploadForMenu by remember { mutableStateOf<LibEntry?>(null) }
    var folderEntryForMenu by remember { mutableStateOf<LibEntry?>(null) }

    var movingItemKey by remember { mutableStateOf<String?>(null) }
    var playlistForDetails by remember { mutableStateOf<com.alananasss.kittytune.domain.Playlist?>(null) }

    val isAnyDialogOpen = showCreatePlaylistDialog || showCreateFolderDialog || folderForMenu != null ||
            folderToRename != null || folderToDelete != null || playlistForMenu != null ||
            movingItemKey != null || playlistForDetails != null
    TrackSidebarPopup(isAnyDialogOpen, libraryViewModel)
    // Esc folds the expanded library back, after any dialog or search on top of it has taken its own Esc.
    com.alananasss.kittytune.core.BackHandler(enabled = fullScreen) { libraryViewModel.isLibraryFullScreen = false }

    val purchases = rememberPurchases(playerViewModel)
    val openEntry: (LibEntry) -> Unit = { entry ->
        playerViewModel.showLyricsSheet = false
        if (entry.destination == PURCHASES) {
            purchases?.second?.invoke()
        } else if (entry.track != null) {
            val tracks = libraryViewModel.uploadedTracks.toList()
            val idx = tracks.indexOfFirst { it.id == entry.track.id }.coerceAtLeast(0)
            playerViewModel.playPlaylist(tracks, idx)
        } else if (entry.destination.startsWith("folder_")) {
            val fId = entry.destination.removePrefix("folder_").toLongOrNull()
            val folderItem = libraryViewModel.displayedItems.filterIsInstance<LibraryItem.FolderItem>().find { it.folder.id == fId }
            if (folderItem != null) {
                libraryViewModel.navigateToFolder(folderItem.folder)
            }
        } else {
            playerViewModel.navigateToPlaylistId = entry.destination
            if (fullScreen) libraryViewModel.isLibraryFullScreen = false
        }
    }
    // Right-click on a playlist/album/station = Android 3-dot options sheet. On folder = folder menu.
    val rightClickEntry: (LibEntry) -> (() -> Unit)? = { entry ->
        when {
            entry.folder != null -> {
                { folderForMenu = entry.folder; folderEntryForMenu = entry }
            }
            entry.track != null -> {
                { uploadForMenu = entry }
            }
            entry.playlist != null -> {
                { playlistForMenu = entry.playlist }
            }
            else -> null
        }
    }

    val entries = buildLibraryEntries(libraryViewModel, purchases?.first ?: 0)

    Surface(shape = PanelShape, color = com.alananasss.kittytune.ui.theme.panelColor(), modifier = modifier) {
        // One layout, at every width between open and a rail (issue #33).
        //
        // "The collapsed icon and the expanded one are at different heights, because of this, the
        // animation also looks like a curve." / "The icon of favorites, downloaded, etc. again crooked."
        //
        // There used to be two: the full panel and a separate icon rail, cross-faded into each other at
        // nine tenths of the travel. Every attempt to make their geometry agree was a measurement of one
        // fed to the other — the rail pinned to the measured height of the block it stood in for, that
        // measurement taken from a layout which a session starting collapsed never composes, and a
        // constant standing in when it had not been taken. Each fix was correct and the next report was
        // the same, because two layouts *can* disagree, and anything that can disagree eventually does.
        //
        // One layout cannot. The panel narrows, the labels leave by [pushedBack], the search row recedes
        // and hands its place to the two actions a rail needs, and the entries stay exactly where they
        // were because they are the same entries. No measurement, no stand-in constant, no handover, and
        // nothing left for a fade to cover up.
        Column(
            // The panel's real width, never one of the two end states pinned. That pinning existed
            // because labels re-wrapped as the panel narrowed; they are single non-wrapping lines that
            // leave through [pushedBack] now, so there is nothing to re-wrap.
            Modifier.fillMaxWidth().fillMaxHeight()
        ) {
            LibraryHeader(
                libraryViewModel = libraryViewModel,
                playerViewModel = playerViewModel,
                fullScreen = fullScreen,
                collapse = collapse,
                onCreatePlaylist = { showCreatePlaylistDialog = true },
                onCreateFolder = { showCreateFolderDialog = true },
                onImport = onImport,
                onHistory = onHistory,
                onUpload = onUpload,
                onStudio = onStudio,
                onToggleCollapse = onToggleCollapse,
            )

            // One slot for both: the search row recedes in it and the rail's actions arrive in it. They
            // used to be stacked — the search row shrank to nothing while the actions appeared at full
            // height in a single frame part-way through, so every entry below slid up and then jumped
            // down. With the slot's height moving only between the two rows' own heights, the entries
            // hardly move at all.
            // With both of the rail's buttons switched off there is nothing to show in it: its height eases to
            // zero so the entries below move up instead of leaving a gap, and back when one is switched on.
            val slotPrefs = remember { PlayerPreferences() }
            val hiddenRailButtons by slotPrefs.hiddenLibraryButtonsFlow().collectAsState(initial = slotPrefs.getHiddenLibraryButtons())
            val railHasButtons = PlayerPreferences.LIBRARY_BUTTONS.any { it !in hiddenRailButtons }
            val railHeight by androidx.compose.animation.core.animateDpAsState(
                if (railHasButtons) RAIL_ACTIONS_HEIGHT else 0.dp,
                androidx.compose.animation.core.tween(260),
                label = "railActionsHeight",
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(
                        if (fullScreen) SEARCH_ROW_HEIGHT
                        else androidx.compose.ui.unit.lerp(SEARCH_ROW_HEIGHT, railHeight, collapse)
                    )
                    .clipToBounds()
            ) {
                if (collapse < 1f) {
                    Box(Modifier.fillMaxWidth().receded(collapse)) {
                        LibrarySearchRow(libraryViewModel)
                    }
                }
                if (!fullScreen && collapse > 0f) {
                    RailActions(
                        collapse = collapse,
                        onCreate = { showCreatePlaylistDialog = true },
                        onHistory = onHistory,
                    )
                }
            }

            LibraryContent(
                libraryViewModel = libraryViewModel,
                entries = entries,
                fullScreen = fullScreen,
                collapse = collapse,
                onOpen = openEntry,
                onRightClick = rightClickEntry,
            )
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            isCreating = libraryViewModel.isCreatingPlaylist,
            error = libraryViewModel.playlistCreateError,
            onEdited = libraryViewModel::clearPlaylistCreateError,
            onDismiss = {
                if (!libraryViewModel.isCreatingPlaylist) {
                    libraryViewModel.clearPlaylistCreateError()
                    showCreatePlaylistDialog = false
                }
            },
            onCreate = { name, isPublic ->
                libraryViewModel.createPlaylist(name, isPublic) { id ->
                    showCreatePlaylistDialog = false
                    playerViewModel.navigateToPlaylistId = id.toString()
                    if (fullScreen) libraryViewModel.isLibraryFullScreen = false
                }
            },
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name ->
                libraryViewModel.createFolder(name)
                showCreateFolderDialog = false
            }
        )
    }

    folderToRename?.let { folder ->
        RenameFolderDialog(
            folder = folder,
            onDismiss = { folderToRename = null },
            onRename = { newName ->
                libraryViewModel.renameFolder(folder.id, newName)
                folderToRename = null
            }
        )
    }

    folderToDelete?.let { folder ->
        DeleteFolderDialog(
            folder = folder,
            onDismiss = { folderToDelete = null },
            onDelete = {
                libraryViewModel.deleteFolder(folder)
                folderToDelete = null
            }
        )
    }

    uploadForMenu?.let { entry ->
        UploadMenu(
            entry = entry,
            onDismiss = { uploadForMenu = null },
            onPlay = {
                val tracks = libraryViewModel.uploadedTracks.toList()
                playerViewModel.playPlaylist(tracks, tracks.indexOfFirst { it.id == entry.track?.id }.coerceAtLeast(0))
            },
            onPlayNext = { entry.track?.let { playerViewModel.insertNext(listOf(it)) } },
            onAddToQueue = { entry.track?.let { playerViewModel.addToQueue(listOf(it)) } },
            onHide = {
                com.alananasss.kittytune.ui.library.hideFromLibrary(
                    com.alananasss.kittytune.data.LibraryHidden.Entry(entry.key, entry.title, entry.subtitle, entry.artworkUrl, com.alananasss.kittytune.data.LibraryHidden.Kind.UPLOAD)
                )
            },
        )
    }
    val pickFolderCover = com.alananasss.kittytune.ui.library.rememberFolderCoverPicker(libraryViewModel)

    folderForMenu?.let { folder ->
        FolderOptionsMenu(
            folder = folder,
            onDismiss = { folderForMenu = null; folderEntryForMenu = null },
            onHide = {
                val entry = folderEntryForMenu
                com.alananasss.kittytune.ui.library.hideFromLibrary(
                    com.alananasss.kittytune.data.LibraryHidden.Entry(
                        entry?.key ?: "folder_${folder.id}",
                        folder.name,
                        entry?.subtitle,
                        com.alananasss.kittytune.data.local.FolderCovers.existingFile(folder.localCoverPath)?.absolutePath,
                        com.alananasss.kittytune.data.LibraryHidden.Kind.FOLDER
                    )
                )
            },
            onPlayOrdered = {
                libraryViewModel.playFolder(folder.id, playerViewModel, shuffle = false)
            },
            onPlayShuffle = {
                libraryViewModel.playFolder(folder.id, playerViewModel, shuffle = true)
            },
            onPlayRecursiveOrdered = {
                libraryViewModel.playFolder(folder.id, playerViewModel, shuffle = false, recursive = true)
            },
            onPlayRecursiveShuffle = {
                libraryViewModel.playFolder(folder.id, playerViewModel, shuffle = true, recursive = true)
            },
            onTogglePin = {
                libraryViewModel.togglePinFolder(folder.id)
            },
            onRename = {
                folderToRename = folder
            },
            onChangeCover = {
                pickFolderCover(folder)
            },
            onRemoveCover = {
                libraryViewModel.removeFolderCover(folder.id)
            },
            onDelete = {
                folderToDelete = folder
            }
        )
    }

    playlistForMenu?.let { playlist ->
        LibraryPlaylistOptionsDialog(
            playlist = playlist,
            libraryViewModel = libraryViewModel,
            playerViewModel = playerViewModel,
            onDismiss = { playlistForMenu = null },
            onShowDetails = { playlistForDetails = it },
            onMoveToFolder = { key -> movingItemKey = key }
        )
    }

    movingItemKey?.let { itemKey ->
        val availableFolders = libraryViewModel.getAvailableTargetFolders(null)
        MoveToFolderDialog(
            availableFolders = availableFolders,
            isInsideFolder = libraryViewModel.currentFolderId != null,
            onDismiss = { movingItemKey = null },
            onMoveToRoot = {
                libraryViewModel.moveItemToFolder(itemKey, null)
                movingItemKey = null
            },
            onMoveToFolder = { targetFolderId ->
                libraryViewModel.moveItemToFolder(itemKey, targetFolderId)
                movingItemKey = null
            },
            onCreateNewFolder = {
                movingItemKey = null
                showCreateFolderDialog = true
            }
        )
    }

    if (playlistForDetails != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { playlistForDetails = null }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(620.dp).heightIn(max = 680.dp),
            ) {
                PlaylistDetailsSheet(
                    playlistId = playlistForDetails!!.id.toString(),
                    onDismiss = { playlistForDetails = null },
                    onViewAll = { tabIndex ->
                        val pid = playlistForDetails!!.id
                        playlistForDetails = null
                        playerViewModel.navigateToPlaylistId = "playlist_fans/$pid?tab=$tabIndex"
                    },
                    onNavigate = { id ->
                        playlistForDetails = null
                        playerViewModel.navigateToPlaylistId = id
                    },
                    onMentionClick = { username ->
                        playlistForDetails = null
                        playerViewModel.resolveAndNavigateToArtist(username)
                    }
                )
            }
        }
    }
}

/**
 * The fixed library tiles as configured in settings
 * (issue #33).
 *
 * Hidden ones are dropped, and one with an imported icon carries its path instead of a vector.
 *
 * The dynamic theme gives these tiles tonal fills. The fixed theme uses a gradient for each tile.
 */
@Composable
internal fun rememberFixedLibraryTiles(): List<LibEntry> {
    val prefs = remember { PlayerPreferences() }
    val hidden by prefs.hiddenLibraryTilesFlow()
        .collectAsState(initial = prefs.getHiddenLibraryTiles())
    // Tied to the dynamic theme rather than a switch of its own, which is how it was asked for:
    // the tiles follow the cover while it is on, and fall back to their fixed colours when it is
    // off (issue #33).
    val themed by prefs.dynamicThemeFlow().collectAsState(initial = prefs.getDynamicTheme())

    val likesIcon by prefs.libraryTileIconFlow(PlayerPreferences.LIBRARY_TILE_LIKES)
        .collectAsState(initial = prefs.getLibraryTileIcon(PlayerPreferences.LIBRARY_TILE_LIKES))
    val downloadsIcon by prefs.libraryTileIconFlow(PlayerPreferences.LIBRARY_TILE_DOWNLOADS)
        .collectAsState(initial = prefs.getLibraryTileIcon(PlayerPreferences.LIBRARY_TILE_DOWNLOADS))
    val togetherIcon by prefs.libraryTileIconFlow(PlayerPreferences.LIBRARY_TILE_TOGETHER)
        .collectAsState(initial = prefs.getLibraryTileIcon(PlayerPreferences.LIBRARY_TILE_TOGETHER))
    val localIcon by prefs.libraryTileIconFlow(PlayerPreferences.LIBRARY_TILE_LOCAL)
        .collectAsState(initial = prefs.getLibraryTileIcon(PlayerPreferences.LIBRARY_TILE_LOCAL))

    val scheme = MaterialTheme.colorScheme
    val likesSubtitle = rememberLikedTracksSubtitle()
    // Built-in collection tiles stay at the top by structure and keep their own leading icons;
    // reserve the pin badge for items the user pinned.
    return buildList {
        if (PlayerPreferences.LIBRARY_TILE_LIKES !in hidden) {
            add(
                LibEntry(
                    key = "pin_likes",
                    title = str("lib_liked_tracks"),
                    subtitle = likesSubtitle,
                    icon = Icons.Filled.Favorite,
                    iconPath = likesIcon,
                    gradient = if (themed) null else listOf(Color(0xFF7C4DFF), Color(0xFFB388FF)),
                    flatColor = if (themed) scheme.primaryContainer else null,
                    iconTint = if (themed) scheme.onPrimaryContainer else Color.White,
                    destination = "likes",
                )
            )
        }
        if (PlayerPreferences.LIBRARY_TILE_DOWNLOADS !in hidden) {
            add(
                LibEntry(
                    key = "pin_downloads",
                    title = str("lib_downloads"),
                    subtitle = str("lib_liked_subtitle_local"),
                    icon = Icons.Outlined.DownloadForOffline,
                    iconPath = downloadsIcon,
                    gradient = if (themed) null else listOf(Color(0xFF00C853), Color(0xFF69F0AE)),
                    flatColor = if (themed) scheme.secondaryContainer else null,
                    iconTint = if (themed) scheme.onSecondaryContainer else Color.White,
                    destination = "downloads",
                )
            )
        }
        if (PlayerPreferences.LIBRARY_TILE_TOGETHER !in hidden) {
            val look = sharedPlaylistTileLook(scheme)
            add(
                LibEntry(
                    key = "pin_together",
                    title = str(look.labelKey),
                    subtitle = str("together_library_subtitle"),
                    icon = look.icon,
                    iconPath = togetherIcon,
                    gradient = if (themed) null else look.gradient,
                    flatColor = if (themed) look.flat else null,
                    iconTint = if (themed) look.onFlat else Color.White,
                    destination = "together",
                )
            )
        }
        if (PlayerPreferences.LIBRARY_TILE_LOCAL !in hidden) {
            add(
                LibEntry(
                    key = "pin_local",
                    title = str("lib_local_media"),
                    subtitle = str("lib_local_media_subtitle"),
                    icon = Icons.Outlined.FolderOpen,
                    iconPath = localIcon,
                    gradient = if (themed) null else listOf(Color(0xFF0091EA), Color(0xFF40C4FF)),
                    flatColor = if (themed) scheme.tertiaryContainer else null,
                    iconTint = if (themed) scheme.onTertiaryContainer else Color.White,
                    destination = "local_files",
                )
            )
        }
    }
}

/** Opens the list of what was bought instead of a page. */
private const val PURCHASES = "purchases"

/** Only there for those who bought something on SoundCloud. */
@Composable
private fun purchasesTile(count: Int) = LibEntry(
    key = "pin_purchases",
    title = str("purchases_title"),
    subtitle = pluralStr("playlist_num_tracks", count),
    icon = Icons.Rounded.Verified,
    flatColor = MaterialTheme.colorScheme.secondaryContainer,
    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
    destination = PURCHASES,
)

@Composable
private fun buildLibraryEntries(libraryViewModel: LibraryViewModel, purchases: Int): List<LibEntry> {
    val query = libraryViewModel.searchQuery
    val isInsideFolder = libraryViewModel.currentFolderId != null

    val hiddenKeys = com.alananasss.kittytune.data.LibraryHidden.entries.collectAsState().value.mapTo(HashSet()) { it.key }
    if (libraryViewModel.selectedFilter == str("lib_your_uploads")) {
        return libraryViewModel.displayedUploads.filter { "upload_track_${it.id}" !in hiddenKeys }.map { track ->
            LibEntry(
                key = "upload_track_${track.id}",
                title = track.title ?: str("untitled_track"),
                subtitle = track.displayArtist.ifBlank { str("unknown_artist") },
                artworkUrl = track.fullResArtwork,
                destination = "track_${track.id}",
                track = track
            )
        }
    }

    val pinned = if (libraryViewModel.selectedFilter == null && !isInsideFolder && !libraryViewModel.downloadedOnly) {
        (rememberFixedLibraryTiles() + listOfNotNull(if (purchases > 0) purchasesTile(purchases) else null))
            .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
    } else emptyList()

    // What the listener hid stays out of the panel; HiddenItemsDialog brings it back.
    val items = libraryViewModel.displayedItems.filter { it.key !in hiddenKeys }.map { item ->
        val showPin = item.isPinned && !isInsideFolder
        when (item) {
            is LibraryItem.FolderItem -> {
                val folder = item.folder
                val subtitleText = if (item.playlistCount == 0 && item.folderCount == 0) str("lib_folder_empty")
                else "${item.playlistCount} ${str("lib_playlists")}" +
                        (if (item.folderCount > 0) " • ${item.folderCount} ${str("lib_folders")}" else "")
                LibEntry(
                    key = item.key,
                    title = folder.name,
                    subtitle = subtitleText,
                    icon = Icons.Rounded.Folder,
                    iconPath = com.alananasss.kittytune.data.local.FolderCovers.existingFile(folder.localCoverPath)?.absolutePath,
                    gradient = listOf(Color(0xFF5C6BC0), Color(0xFF9FA8DA)),
                    destination = "folder_${folder.id}",
                    folder = folder,
                    isPinned = showPin,
                )
            }
            is LibraryItem.PlaylistItem -> {
                val pl = item.playlist
                val permalink = pl.permalinkUrl
                val isYoutubeShortcut = permalink != null && permalink.startsWith("yt_radio:")
                val isSpotifyRadioShortcut = permalink != null && permalink.startsWith("spotify_radio:")
                val isTrackStation = pl.isTrackStation || permalink?.contains("track-stations") == true || pl.urn?.contains("track-stations") == true
                val isArtistStation = pl.isArtistStation || permalink?.contains("artist-stations") == true || pl.urn?.contains("artist-stations") == true

                val dest = when {
                    isYoutubeShortcut || isSpotifyRadioShortcut -> permalink.orEmpty()
                    isTrackStation -> "station:${pl.numericId}"
                    isArtistStation -> "station_artist:${pl.numericId}"
                    pl.urn?.startsWith("soundcloud:system-playlists:") == true -> "system_playlist:${pl.urn}"
                    pl.id < 0 -> "local_playlist:${pl.id}"
                    else -> pl.id.toString()
                }

                val typeLabel = if (pl.isRealAlbum) str("release_kind_album") else str("search_kind_playlist")
                val trackCount = pl.trackCount ?: pl.tracks?.size
                LibEntry(
                    key = "pl_${pl.id}_${pl.permalinkUrl ?: ""}",
                    title = pl.title ?: "",
                    subtitle = when {
                        isYoutubeShortcut -> str("radio") + " • YouTube"
                        isSpotifyRadioShortcut -> str("radio") + " • Spotify"
                        isTrackStation || isArtistStation -> str("lib_stations")
                        trackCount != null -> "$typeLabel • ${pluralStr("playlist_num_tracks", trackCount)}"
                        else -> listOfNotNull(typeLabel, pl.user?.username).joinToString(" • ")
                    },
                    // Deliberately not fullResArtwork: EntryArtwork resolves the real
                    // first-track cover instead of falling back to a stock image.
                    artworkUrl = pl.usableArtwork,
                    destination = dest,
                    playlist = pl,
                    isPinned = showPin,
                )
            }
            is LibraryItem.ArtistItem -> {
                val artist = item.artist
                LibEntry(
                    key = "ar_${artist.id}",
                    title = artist.username,
                    subtitle = str("lib_artists"),
                    artworkUrl = artist.avatarUrl,
                    round = true,
                    destination = "profile:${artist.id}",
                    isPinned = showPin,
                )
            }
        }
    }
    return pinned + items
}

// ---------------------------------------------------------------------------
// Header: collapse affordance + title, create + enlarge buttons
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryHeader(
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    fullScreen: Boolean,
    /** How far into a collapse the panel is: 0 open, 1 a rail. See [SidebarMorph]. */
    collapse: Float = 0f,
    onCreatePlaylist: () -> Unit,
    onCreateFolder: () -> Unit,
    onImport: () -> Unit,
    onHistory: () -> Unit,
    onUpload: () -> Unit = {},
    onStudio: () -> Unit = {},
    onToggleCollapse: (() -> Unit)? = null,
) {
    var showCreateMenu by remember { mutableStateOf(false) }
    TrackSidebarPopup(showCreateMenu, libraryViewModel)

    val headerPrefs = remember { PlayerPreferences() }
    val hiddenButtons by headerPrefs.hiddenLibraryButtonsFlow()
        .collectAsState(initial = headerPrefs.getHiddenLibraryButtons())

    val startPadding = if (fullScreen) 12.dp else SidebarMorph.ICON_INSET - 4.dp
    val endPadding = 8.dp
    val actionsVisibility = SidebarMorph.outgoingAlpha(collapse)
    AdaptiveLibraryHeader(
        modifier = Modifier
            .fillMaxWidth()
            // Inset so this header's icon sits on the same vertical line as the rail's toggle, the
            // navigation icons above and the artwork of every entry below — the line at the middle of
            // [SidebarMorph.RAIL_WIDTH].
            .padding(
                start = startPadding,
                end = endPadding,
                top = 10.dp,
                bottom = 4.dp,
            ),
        expandedWidth = if (fullScreen) null else libraryViewModel.sidebarWidth.dp - startPadding - endPadding,
        actionsVisibility = actionsVisibility,
        title = { measuring ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val currentFolder = libraryViewModel.currentFolder
                if (currentFolder != null) {
                    IconButton(
                        onClick = { libraryViewModel.navigateUp() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = str("btn_back"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = currentFolder.name,
                        style = if (fullScreen) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))

                } else if (fullScreen) {
                    Icon(
                        Icons.Filled.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = str("nav_library"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    // One control for both directions now that there is one layout: the same icon in the same
                    // place, saying which way it will go.
                    val isVisuallyCollapsed = collapse > 0.5f
                    val toggleTip =
                        if (isVisuallyCollapsed) str("lib_open_tooltip")
                        else str("lib_collapse_tooltip")
                    Tip(toggleTip) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (onToggleCollapse != null) {
                                        onToggleCollapse()
                                    } else {
                                        if (isVisuallyCollapsed) {
                                            libraryViewModel.expandSidebar()
                                        } else {
                                            libraryViewModel.collapseSidebar()
                                        }
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.LibraryMusic,
                                contentDescription = toggleTip,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(SidebarMorph.ICON_SIZE),
                            )
                            // Leaves the way the navigation labels above it do, so the whole panel closes with
                            // one gesture instead of the top half receding and the library card cutting.
                            Box(Modifier.pushedBack(if (measuring) 0f else collapse).padding(start = 10.dp)) {
                                Text(
                                    text = str("nav_library"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    softWrap = false,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        actions = { extendedCreate, measuring ->
            // Only while they can be seen: past FADE_DONE_AT they have faded out, so leaving or arriving there is
            // invisible. They keep their full size throughout and give up room instead of being squeezed into it,
            // which is what made them shrink and pop while the panel was still narrow.
            if (actionsVisibility > 0f) {
                Row(Modifier.receded(collapse), verticalAlignment = Alignment.CenterVertically) {
                    libraryViewModel.currentFolder?.let { folder ->
                        FolderPlaySplitButton(folder, libraryViewModel, playerViewModel, showMenu = !measuring)
                        Spacer(Modifier.width(6.dp))
                    }
                    // Extended "+ Créer" with dropdown menu. Outlined rather than filled tonal: next to a row
                    // of plain icon buttons the tonal fill made it the loudest thing in the header, which is
                    // not what a secondary action should be (issue #33).
                    val showCreate = PlayerPreferences.LIBRARY_BUTTON_CREATE !in hiddenButtons
                    Box {
                        if (showCreate) Tip(str("lib_create_playlist_tooltip")) {
                            if (extendedCreate) {
                                OutlinedButton(
                                    onClick = { showCreateMenu = true },
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(str("lib_create"), maxLines = 1, softWrap = false)
                                }
                            } else {
                                IconButton(
                                    onClick = { showCreateMenu = true },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = str("lib_create_playlist_tooltip"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showCreateMenu && !measuring,
                            onDismissRequest = { showCreateMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(str("lib_create_playlist_title")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                onClick = {
                                    showCreateMenu = false
                                    onCreatePlaylist()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(str("lib_create_folder_title")) },
                                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    showCreateMenu = false
                                    onCreateFolder()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(str("upload_screen_title")) },
                                leadingIcon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
                                onClick = {
                                    showCreateMenu = false
                                    onUpload()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(str("studio_title")) },
                                leadingIcon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
                                onClick = {
                                    showCreateMenu = false
                                    onStudio()
                                }
                            )
                        }
                    }
                    if (PlayerPreferences.LIBRARY_BUTTON_HISTORY !in hiddenButtons) {
                        Spacer(Modifier.width(4.dp))
                        Tip(str("history_title")) {
                            IconButton(
                                shapes = IconButtonDefaults.shapes(),
                                onClick = onHistory,
                                modifier = Modifier.size(32.dp),
                            ) {
                                // A plain clock rather than the clock-with-arrow: the arrow read as an undo or a
                                // refresh next to the other header icons (issue #33).
                                Icon(
                                    Icons.Rounded.Schedule,
                                    contentDescription = str("history_title"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Tip(str("lib_import_playlist")) {
                        IconButton(
                            shapes = IconButtonDefaults.shapes(),
                            onClick = onImport,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ImportExport,
                                contentDescription = str("lib_import_playlist"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    val enlargeTip = if (fullScreen) str("lib_restore_tooltip") else str("lib_enlarge_tooltip")
                    Tip(enlargeTip) {
                        IconButton(
                            shapes = IconButtonDefaults.shapes(),
                            onClick = { libraryViewModel.isLibraryFullScreen = !libraryViewModel.isLibraryFullScreen },

                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                if (fullScreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = enlargeTip,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Search + sort/view-mode row
// ---------------------------------------------------------------------------

/**
 * The library's search: one long field that is always there, in Material's search-bar shape, with the filter and
 * sort buttons after it (issue #66). It used to be an icon that unfolded into a small box. The field says nothing
 * until it is used: its hint only shows once it has the focus, so the panel does not carry a line of grey text
 * all the time.
 */
@Composable
private fun LibrarySearchRow(libraryViewModel: LibraryViewModel) {
    val query = libraryViewModel.searchQuery
    TrackSidebarPopup(query.isNotBlank(), libraryViewModel)
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    val clear = {
        libraryViewModel.searchQuery = ""
        focusManager.clearFocus()
    }
    val scheme = MaterialTheme.colorScheme
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isFocused,
        selectedColor = scheme.surfaceContainerHighest,
        unselectedColor = scheme.surfaceContainerHigh,
        label = "librarySearchContainer",
    )

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = container,
            // No hard outline when focused: the thin accent line was what read as a stripe. The field lifts a shade
            // and its icon takes the accent instead.
            border = null,
            modifier = Modifier.weight(1f).height(40.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = str("lib_search_tooltip"),
                    tint = if (isFocused) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isFocused && query.isEmpty(),
                        enter = androidx.compose.animation.fadeIn(),
                        exit = androidx.compose.animation.fadeOut(),
                    ) {
                        Text(
                            str("lib_search_hint"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { libraryViewModel.searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .trackTextInput()
                            .onFocusChanged { isFocused = it.isFocused }
                            .escapeDismisses(clear),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(),
                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(),
                ) {
                    IconButton(
                        shapes = IconButtonDefaults.shapes(),
                        onClick = clear,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = str("btn_cancel"),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(6.dp))
        // Beside the library's own tools rather than at the end of a long list: only there when something is hidden.
        com.alananasss.kittytune.ui.library.HiddenItemsButton(Modifier.padding(end = 2.dp))
        if (!libraryViewModel.isGuestUser) {
            LibraryRefreshButton(libraryViewModel.isLoading) { libraryViewModel.loadData(forceRefresh = true) }
            Spacer(Modifier.width(2.dp))
        }
        LibraryCategoryButton(libraryViewModel)
        Spacer(Modifier.width(2.dp))
        SortAndViewMenuButton(libraryViewModel)
    }
}

/** For what changed elsewhere (the website, a phone): what changes here shows on its own. Turns while it loads. */
@Composable
internal fun LibraryRefreshButton(isLoading: Boolean, onRefresh: () -> Unit) {
    val label = str(if (isLoading) "lib_refreshing" else "lib_refresh")
    Tip(label) {
        FilledTonalIconButton(
            // Not disabled while loading: that would grey out the one thing showing that it works.
            onClick = { if (!isLoading) onRefresh() },
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(32.dp),
        ) {
            val turn = if (isLoading) com.alananasss.kittytune.ui.common.rememberAmbientLoop(periodMs = 1_000, to = 360f) else null
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = label,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn?.value ?: 0f },
            )
        }
    }
}

/**
 * Playlists / Albums / Artists / Stations, as one button instead of a row of five (issue #33).
 *
 * "I think they can be moved below and do it as a filter, you can click and select what you need, by
 * default it is there as 'all' […] because now these filters take up a lot of space, they are spacious,
 * but they are used infrequently and stand out too much from the rest."
 *
 * All three observations hold. They were filled buttons, which in Material's hierarchy is the loudest
 * thing you can draw, sitting above a library where nothing else asks for attention at all; they were a
 * horizontally scrolling row with its own gradient shadows and arrow buttons, for five entries; and they
 * cost a whole row of a panel whose vertical space is the thing in shortest supply. As one button beside
 * the search field they cost nothing until they are used, and the panel loses a row — which the collapsed
 * rail follows on its own, since it is pinned to the measured height of what it replaces.
 *
 * The absence of a filter is a choice with a name here, rather than the state of nothing being pressed:
 * "All" is what a reader looks for, and a menu has room to say it.
 */
@Composable
private fun LibraryCategoryButton(libraryViewModel: LibraryViewModel) {
    var expanded by remember { mutableStateOf(false) }
    TrackSidebarPopup(expanded, libraryViewModel)
    val all = str("search_filter_all")
    // null is "All": no filter is a choice with a name and an icon of its own, like the others.
    val categories = buildList<Pair<String?, ImageVector>> {
        add(null to Icons.Rounded.LibraryMusic)
        add(str("lib_playlists") to Icons.Rounded.QueueMusic)
        add(str("lib_albums") to Icons.Rounded.Album)
        add(str("lib_artists") to Icons.Rounded.Person)
        add(str("lib_stations") to Icons.Rounded.Radio)
        if (libraryViewModel.uploadedTracks.isNotEmpty()) {
            add(str("lib_your_uploads") to Icons.Rounded.CloudUpload)
        }
    }
    val selected = categories.firstOrNull { it.first == libraryViewModel.selectedFilter } ?: categories.first()

    com.alananasss.kittytune.ui.common.IconChoiceButton(
        options = categories,
        selected = selected,
        onSelect = { libraryViewModel.selectedFilter = it.first },
        icon = { it.second },
        label = { it.first ?: all },
        tooltip = { str("lib_filter_tooltip") + ": " + (it.first ?: all) },
        size = 32.dp,
        iconSize = 18.dp,
        onExpandedChange = { expanded = it },
    )
}

private fun viewModeIcon(mode: LibraryViewMode): ImageVector = when (mode) {
    LibraryViewMode.COMPACT_LIST -> Icons.Rounded.ViewHeadline
    LibraryViewMode.LIST -> Icons.AutoMirrored.Rounded.ViewList
    LibraryViewMode.COMPACT_GRID -> Icons.Rounded.GridView
    LibraryViewMode.GRID -> Icons.Rounded.ViewModule
}

private fun viewModeLabel(mode: LibraryViewMode): String = when (mode) {
    LibraryViewMode.COMPACT_LIST -> str("lib_view_compact_list")
    LibraryViewMode.LIST -> str("lib_view_list")
    LibraryViewMode.COMPACT_GRID -> str("lib_view_compact_grid")
    LibraryViewMode.GRID -> str("lib_view_grid")
}

/**
 * What the library shows, in what order and how: one button, with the view mode's icon on it.
 *
 * It used to read "Recent" whatever was chosen, over a menu offering "All / Created / Liked" with no "Recent"
 * among them (issue #66). The menu is now three headed groups of the same rows every filter menu uses.
 */
@Composable
private fun SortAndViewMenuButton(libraryViewModel: LibraryViewModel) {
    var menuOpen by remember { mutableStateOf(false) }
    TrackSidebarPopup(menuOpen, libraryViewModel)
    val shouldShowOwnershipFilter = libraryViewModel.selectedFilter == null ||
            libraryViewModel.selectedFilter == str("lib_playlists") ||
            libraryViewModel.selectedFilter == str("lib_albums")
    val ownership = listOf(
        Triple(OwnershipFilter.ALL, str("filter_all"), Icons.Rounded.LibraryMusic),
        Triple(OwnershipFilter.CREATED, str("filter_created"), Icons.Rounded.Edit),
        Triple(OwnershipFilter.LIKED, str("filter_liked"), Icons.Rounded.Favorite),
    )
    val canFilterDownloads = shouldShowOwnershipFilter || libraryViewModel.selectedFilter == str("lib_stations")
    val sortLabel = if (libraryViewModel.isSortDescending) str("sort_recently_added") else str("sort_first_added")
    val tooltip = listOfNotNull(
        ownership.first { it.first == libraryViewModel.ownershipFilter }.second.takeIf { shouldShowOwnershipFilter },
        str("lib_downloaded_only").takeIf { canFilterDownloads && libraryViewModel.downloadedOnly },
        sortLabel,
        viewModeLabel(libraryViewModel.viewMode),
    ).joinToString(" · ")

    com.alananasss.kittytune.ui.common.IconMenuButton(
        icon = viewModeIcon(libraryViewModel.viewMode),
        tooltip = tooltip,
        size = 32.dp,
        iconSize = 18.dp,
        onExpandedChange = { menuOpen = it },
    ) { dismiss ->
        if (canFilterDownloads) {
            com.alananasss.kittytune.ui.common.ChoiceMenuHeader(str("lib_menu_show"))
            if (shouldShowOwnershipFilter) ownership.forEach { (filter, text, icon) ->
                com.alananasss.kittytune.ui.common.ChoiceMenuItem(text, icon, libraryViewModel.ownershipFilter == filter) {
                    libraryViewModel.ownershipFilter = filter
                    dismiss()
                }
            }
            com.alananasss.kittytune.ui.common.ChoiceMenuItem(str("lib_downloaded_only"), Icons.Rounded.DownloadDone, libraryViewModel.downloadedOnly) {
                libraryViewModel.downloadedOnly = !libraryViewModel.downloadedOnly
                dismiss()
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        com.alananasss.kittytune.ui.common.ChoiceMenuHeader(str("lib_sort_by_title"))
        com.alananasss.kittytune.ui.common.ChoiceMenuItem(str("sort_recently_added"), Icons.Rounded.ArrowDownward, libraryViewModel.isSortDescending) {
            libraryViewModel.isSortDescending = true
            dismiss()
        }
        com.alananasss.kittytune.ui.common.ChoiceMenuItem(str("sort_first_added"), Icons.Rounded.ArrowUpward, !libraryViewModel.isSortDescending) {
            libraryViewModel.isSortDescending = false
            dismiss()
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        com.alananasss.kittytune.ui.common.ChoiceMenuHeader(str("lib_view_mode"))
        LibraryViewMode.entries.forEach { mode ->
            com.alananasss.kittytune.ui.common.ChoiceMenuItem(viewModeLabel(mode), viewModeIcon(mode), libraryViewModel.viewMode == mode) {
                libraryViewModel.viewMode = mode
                dismiss()
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Content: the four display modes + empty state
// ---------------------------------------------------------------------------

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LibraryContent(
    libraryViewModel: LibraryViewModel,
    entries: List<LibEntry>,
    fullScreen: Boolean,
    /**
     * How far into a collapse the panel is: 0 open, 1 a rail. The two list modes hand their text back
     * over this, so that by the time the rail takes over there is nothing left beside the artwork for
     * the handover to cut (issue #33). See [SidebarMorph].
     */
    collapse: Float = 0f,
    expandedWidth: Dp? = if (fullScreen) null else libraryViewModel.sidebarWidth.dp,
    onOpen: (LibEntry) -> Unit,
    onRightClick: (LibEntry) -> (() -> Unit)?,
) {
    if (entries.isEmpty() && libraryViewModel.searchQuery.isNotBlank()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                str("lib_no_results"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                str("lib_no_results_hint"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        return
    }

    if (entries.isEmpty() && libraryViewModel.downloadedOnly && libraryViewModel.selectedFilter !in listOf(str("lib_artists"), str("lib_your_uploads"))) {
        com.alananasss.kittytune.ui.library.NothingDownloadedView(onShowAll = { libraryViewModel.downloadedOnly = false }, modifier = Modifier.weight(1f))
        return
    }

    if (entries.isEmpty() && libraryViewModel.currentFolderId != null && !libraryViewModel.isPreparingFolder) {
        EmptyFolderView(modifier = Modifier.weight(1f))
        return
    }

    val isUploadsFilter = libraryViewModel.selectedFilter == str("lib_your_uploads")
    val isArtistsFilter = libraryViewModel.selectedFilter == str("lib_artists")
    val hasDynamicItems = if (isUploadsFilter) {
        libraryViewModel.displayedUploads.isNotEmpty()
    } else {
        libraryViewModel.displayedItems.isNotEmpty()
    }
    val showLoadingPlaceholders = libraryViewModel.isLoadingItems &&
        !hasDynamicItems &&
        !libraryViewModel.isGuestUser &&
        libraryViewModel.currentFolderId == null &&
        libraryViewModel.searchQuery.isBlank()

    androidx.compose.runtime.key(
        libraryViewModel.isSortDescending,
        libraryViewModel.sortOption,
        libraryViewModel.selectedFilter,
        libraryViewModel.ownershipFilter,
        libraryViewModel.downloadedOnly,
        libraryViewModel.currentFolderId
    ) {
        val compactListState = rememberLazyListState()
        val listState = rememberLazyListState()
        val compactGridState = rememberLazyGridState()
        val gridState = rememberLazyGridState()

        when (libraryViewModel.viewMode) {
            LibraryViewMode.COMPACT_LIST -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp),
                state = compactListState
            ) {
                items(entries, key = { it.key }) { entry ->
                    CompactListRow(entry, collapse = collapse, expandedWidth = expandedWidth, onRightClick = onRightClick(entry)) { onOpen(entry) }
                }
                if (showLoadingPlaceholders) {
                    item(key = "lib_shimmer_compact") {
                        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                repeat(if (fullScreen) 14 else 9) { index ->
                                    CompactListRowShimmer(index = index, collapse = collapse, expandedWidth = expandedWidth)
                                }
                            }
                        }
                    }
                }
            }

            LibraryViewMode.LIST -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp),
                state = listState
            ) {
                items(entries, key = { it.key }) { entry ->
                    LibraryRow(entry, collapse = collapse, expandedWidth = expandedWidth, onRightClick = onRightClick(entry)) { onOpen(entry) }
                }
                if (showLoadingPlaceholders) {
                    item(key = "lib_shimmer_list") {
                        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                repeat(if (fullScreen) 12 else 8) { index ->
                                    val isRound = isArtistsFilter || (!isUploadsFilter && index % 5 == 3)
                                    LibraryRowShimmer(
                                        index = index,
                                        round = isRound,
                                        collapse = collapse,
                                        expandedWidth = expandedWidth,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryViewMode.COMPACT_GRID -> ScrollableLazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (fullScreen) 128.dp else 96.dp),
                modifier = Modifier.weight(1f),
                state = compactGridState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries.size, key = { entries[it].key }) { index ->
                    val entry = entries[index]
                    Tip(entry.title) {
                        EntryArtwork(
                            entry = entry,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                            iconFraction = 0.4f,
                            cornerRadius = 8.dp,
                            onClick = { onOpen(entry) },
                            onRightClick = onRightClick(entry),
                        )
                    }
                }
                if (showLoadingPlaceholders) {
                    items(if (fullScreen) 16 else 10, key = { "lib_shimmer_cgrid_$it" }) { index ->
                        val isRound = isArtistsFilter || (!isUploadsFilter && index % 5 == 3)
                        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                            ShimmerBox(
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                shape = if (isRound) CircleShape else RoundedCornerShape(8.dp),
                            )
                        }
                    }
                }
            }

            LibraryViewMode.GRID -> ScrollableLazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (fullScreen) 160.dp else 116.dp),
                modifier = Modifier.weight(1f),
                state = gridState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                items(entries.size, key = { entries[it].key }) { index ->
                    val entry = entries[index]
                    GridCell(entry, onRightClick = onRightClick(entry)) { onOpen(entry) }
                }
                if (showLoadingPlaceholders) {
                    items(if (fullScreen) 14 else 8, key = { "lib_shimmer_grid_$it" }) { index ->
                        val isRound = isArtistsFilter || (!isUploadsFilter && index % 5 == 3)
                        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                            GridCellShimmer(index = index, round = isRound)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One-line row: title • type (no artwork).
 *
 * @param collapse hands the text back as the panel closes. This mode has no artwork to leave behind, so
 *   what is left at the end is the small leading icon — which is as close as a text-only row gets to the
 *   rail that replaces it (issue #33).
 */
@Composable
private fun CompactListRow(
    entry: LibEntry,
    collapse: Float = 0f,
    expandedWidth: Dp? = null,
    onRightClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .libClicks(onClick, onRightClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry.isPinned) {
            Icon(
                Icons.Rounded.PushPin,
                contentDescription = "Pinned",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
        } else {
            entry.icon?.let { icon ->
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        val leadingWidth = if (entry.isPinned) 17.dp else if (entry.icon != null) 20.dp else 0.dp
        val maxLabelWidth = expandedWidth?.let { (it - 24.dp - leadingWidth).coerceAtLeast(0.dp) } ?: Dp.Unspecified
        Box(modifier = Modifier.pushedBack(collapse, maxWidth = maxLabelWidth)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "• ${entry.subtitle.substringBefore(" • ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Default row: 48dp artwork + title + subtitle.
 *
 * The artwork is 48 dp inside 8 dp of row padding inside a list inset by 4 dp, which puts its centre on the rail's
 * centre line (12 dp from each edge in a 72 dp rail) so the artwork stays completely stationary.
 * The text leaves smoothly through [pushedBack] without re-wrapping or jumping.
 *
 * @param collapse 0 when the panel is open, 1 when it is a rail.
 */
@Composable
private fun LibraryRow(
    entry: LibEntry,
    collapse: Float = 0f,
    expandedWidth: Dp? = null,
    onRightClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Tip(entry.title, enabled = collapse >= 1f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .libClicks(onClick, onRightClick)
                .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EntryArtwork(entry, Modifier.size(48.dp), iconFraction = 0.5f)
            val maxLabelWidth = expandedWidth?.let { (it - 72.dp).coerceAtLeast(0.dp) } ?: Dp.Unspecified
            Box(
                modifier = Modifier
                    .pushedBack(collapse, maxWidth = maxLabelWidth)
                    .padding(start = 12.dp)
            ) {
                Column {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (entry.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Grid cell with artwork + title + subtitle underneath. */
@Composable
private fun GridCell(entry: LibEntry, onRightClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .libClicks(onClick, onRightClick)
            .padding(6.dp),
    ) {
        EntryArtwork(
            entry,
            Modifier.fillMaxWidth().aspectRatio(1f),
            iconFraction = 0.4f,
            cornerRadius = 8.dp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            entry.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (entry.isPinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                entry.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Artwork (or icon-on-gradient for pinned collections), square or round. */
@Composable
private fun EntryArtwork(
    entry: LibEntry,
    modifier: Modifier,
    iconFraction: Float = 0.5f,
    cornerRadius: Dp = 6.dp,
    onClick: (() -> Unit)? = null,
    onRightClick: (() -> Unit)? = null,
) {
    val shape = if (entry.round) CircleShape else RoundedCornerShape(cornerRadius)
    var boxModifier = modifier.clip(shape)
    if (onClick != null) boxModifier = boxModifier.libClicks(onClick, onRightClick)

    val resolvedCover = com.alananasss.kittytune.ui.common.rememberPlaylistCover(entry.playlist)
    val artwork = entry.artworkUrl ?: resolvedCover

    val tileFill: Modifier? = when {
        entry.flatColor != null -> Modifier.background(entry.flatColor)
        entry.gradient != null -> Modifier.background(Brush.linearGradient(entry.gradient))
        else -> null
    }

    if (tileFill != null && entry.icon != null) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = boxModifier.then(tileFill),
            contentAlignment = Alignment.Center,
        ) {
            // An imported icon is drawn as an image, not tinted: someone who picked their own
            // artwork picked its colours too. It also fills the tile rather than sitting at
            // iconFraction, which is sized for a line-art vector (issue #33).
            val imported = entry.iconPath?.let { path -> remember(path) { java.io.File(path) } }
            if (imported != null && imported.isFile) {
                AsyncImage(
                    model = imported,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Icon(
                    entry.icon,
                    contentDescription = null,
                    tint = entry.iconTint,
                    modifier = Modifier.size(maxWidth * iconFraction),
                )
            }
        }
    } else if (!artwork.isNullOrBlank()) {
        AsyncImage(
            model = artwork,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = boxModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = boxModifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Collapsed icon rail
// ---------------------------------------------------------------------------






// ---------------------------------------------------------------------------
// Shared bits
// ---------------------------------------------------------------------------

/**
 * The two actions a rail still needs, arriving in the place the search field is leaving.
 *
 * These are the one thing a narrowing panel cannot produce by itself: creating a playlist and opening
 * the history live in the header when there is room for a header, and there is not at 80 dp. So they
 * come forward here — inside the search row's own box, so they cost no height, which is what keeps every
 * entry below at exactly the height it had while the panel was open.
 *
 * Side by side rather than stacked, for the same reason: two 30 dp buttons and the gap between them come
 * to 64 dp, which fits the rail across rather than down. Stacking them is what used to make this block
 * taller than the one it replaced, and everything under it drop by the difference (issue #33).
 *
 * They begin only once the search field has finished fading, so the two are never both legible, and they
 * do not exist at all before then — an invisible button that can still be clicked is worse than no
 * animation.
 */
@Composable
private fun RailActions(collapse: Float, onCreate: () -> Unit, onHistory: () -> Unit) {
    val appearance = SidebarMorph.arrivalOf(collapse)
    if (appearance <= 0f) return

    val railPrefs = remember { PlayerPreferences() }
    val hiddenButtons by railPrefs.hiddenLibraryButtonsFlow()
        .collectAsState(initial = railPrefs.getHiddenLibraryButtons())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = appearance }
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (PlayerPreferences.LIBRARY_BUTTON_CREATE !in hiddenButtons) {
            Tip(str("lib_create_playlist_tooltip")) {
                IconButton(
                    onClick = onCreate,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = str("lib_create_playlist_tooltip"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (PlayerPreferences.LIBRARY_BUTTON_HISTORY !in hiddenButtons) {
            Tip(str("history_title")) {
                IconButton(
                    onClick = onHistory,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(30.dp),
                ) {
                    // A plain clock rather than the clock-with-arrow: the arrow read as an undo next to
                    // the other icons (issue #33).
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = str("history_title"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * One navigation row, in every state between open and collapsed to a rail.
 *
 * ## One layout, not two
 *
 * This was written twice — `if (compact) { centred icon } else { icon and label }` — and that is the
 * whole of "the text doesn't shrink, it's just removed, and the icons are moved to the centre"
 * (issue #33). Two layouts cannot animate into each other: at best they can be cross-dissolved, which
 * is a cut with a fade over it, and the icon still arrives 12 dp from where it left.
 *
 * There is one row now. The icon is inset by [SidebarMorph.ICON_INSET], which is exactly the inset that
 * puts it on the centre line of the rail, so as the panel closes around it the icon does not move at
 * all — not by a pixel, and not at any point along the way. The label leaves through [pushedBack].
 *
 * `softWrap = false` is load-bearing rather than cosmetic: the row now follows the panel's real width,
 * and a wrapping label re-flows on every frame of a resize. That is what turned "Explorer" into one
 * letter per line, and it is why the previous fix had to pin these rows to a fixed width instead.
 *
 * @param collapse 0 when the panel is open, 1 when it is a rail, and every value in between while it
 *   travels.
 */
/** Heights of the two rows that share the slot above the library list. */
private val SEARCH_ROW_HEIGHT = 44.dp
private val RAIL_ACTIONS_HEIGHT = 40.dp

/** How far a destination's highlight sits in from the card's edges. */
private val NAV_ITEM_INSET = 6.dp

@Composable
internal fun SidebarNavItem(
    label: String,
    selected: Boolean,
    iconSelected: ImageVector,
    iconUnselected: ImageVector,
    collapse: Float = 0f,
    expandedWidth: Dp = 300.dp,
    /** A count to show on the row (unread messages); 0 shows nothing. */
    badge: Int = 0,
    onClick: () -> Unit,
) {
    // Material's navigation indicator: the current destination sits on a secondary-container pill,
    // eased in and out, instead of being told apart only by bold text.
    val scheme = MaterialTheme.colorScheme
    val indicator = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = selected,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = scheme.secondaryContainer.copy(alpha = 0f),
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "navIndicator",
    )
    val color = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = selected,
        selectedColor = scheme.onSecondaryContainer,
        unselectedColor = scheme.onSurfaceVariant,
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "navContent",
    )
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    // Present in every state so the tree does not change shape part-way through the animation, but only
    // able to open once the label it would be repeating has actually gone.
    Tip(label, enabled = collapse >= 1f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Inset from the card's edges, and (with the 2 dp gap in the column) apart from the
                // neighbours: flush against each other, the selected pill and a hovered row's highlight
                // touched and read as one shape spilling onto the next item. The icon keeps its place.
                .padding(horizontal = NAV_ITEM_INSET)
                .pressScale(interaction, pressedScale = 0.97f)
                .clip(RoundedCornerShape(12.dp))
                .background(indicator)
                .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                    focusManager.clearFocus()
                    onClick()
                }
                .padding(start = SidebarMorph.ICON_INSET - NAV_ITEM_INSET, end = 8.dp)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.BadgedBox(
                badge = {
                    // On the icon, so a collapsed sidebar still shows that something is waiting.
                    if (badge > 0) androidx.compose.material3.Badge { Text(if (badge > 99) "99+" else badge.toString()) }
                },
            ) {
                Icon(
                    if (selected) iconSelected else iconUnselected,
                    contentDescription = label,
                    tint = color,
                    modifier = Modifier.size(SidebarMorph.ICON_SIZE),
                )
            }
            // The gap goes inside the part that is leaving, so the row closes up completely rather
            // than keeping 14 dp of nothing beside the icon.
            val maxLabelWidth = (expandedWidth - NAV_ITEM_INSET - SidebarMorph.ICON_INSET - SidebarMorph.ICON_SIZE - 8.dp).coerceAtLeast(0.dp)
            Box(Modifier.pushedBack(collapse, maxWidth = maxLabelWidth).padding(start = SidebarMorph.LABEL_GAP)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = color,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** An upload's menu in the library: play it, queue it, or hide it from the panel. */
@Composable
private fun UploadMenu(
    entry: LibEntry,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onHide: () -> Unit,
) {
    com.alananasss.kittytune.ui.common.MenuAtPointer(onDismiss = onDismiss, width = 300.dp) { _ ->
        Column(Modifier.padding(vertical = 10.dp)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            listOf(
                str("btn_play") to onPlay,
                str("menu_play_next") to onPlayNext,
                str("menu_add_queue") to onAddToQueue,
                str("lib_hide") to onHide,
            ).forEach { (label, action) ->
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { action(); onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
    }
}


@Composable
private fun CompactListRowShimmer(
    index: Int,
    collapse: Float = 0f,
    expandedWidth: Dp? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(
            modifier = Modifier.size(14.dp),
            shape = RoundedCornerShape(4.dp),
        )
        Spacer(Modifier.width(6.dp))
        val maxLabelWidth = expandedWidth?.let { (it - 44.dp).coerceAtLeast(0.dp) } ?: Dp.Unspecified
        Box(modifier = Modifier.pushedBack(collapse, maxWidth = maxLabelWidth)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index) * 0.68f).height(13.dp))
                ShimmerLine(Modifier.width(42.dp).height(10.dp))
            }
        }
    }
}

@Composable
private fun LibraryRowShimmer(
    index: Int,
    round: Boolean,
    collapse: Float = 0f,
    expandedWidth: Dp? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(
            modifier = Modifier.size(48.dp),
            shape = if (round) CircleShape else RoundedCornerShape(6.dp),
        )
        val maxLabelWidth = expandedWidth?.let { (it - 72.dp).coerceAtLeast(0.dp) } ?: Dp.Unspecified
        Box(
            modifier = Modifier
                .pushedBack(collapse, maxWidth = maxLabelWidth)
                .padding(start = 12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index) * 0.88f).height(14.dp))
                ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(index) * 0.95f).height(11.dp))
            }
        }
    }
}

@Composable
private fun GridCellShimmer(index: Int, round: Boolean) {
    Column(modifier = Modifier.padding(6.dp)) {
        ShimmerBox(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = if (round) CircleShape else RoundedCornerShape(8.dp),
        )
        Spacer(Modifier.height(6.dp))
        ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(index)).height(13.dp))
        Spacer(Modifier.height(5.dp))
        ShimmerLine(Modifier.fillMaxWidth(shimmerCardSubtitleFraction(index)).height(10.dp))
    }
}
