@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.BackupManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.login.LoginScreen
import com.alananasss.kittytune.ui.profile.DrmSetupWizard
import com.alananasss.kittytune.ui.profile.DrmWizardStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Replay is explicit and never clears the completed flag or the user's preferences. */
object SetupLauncher {
    var requested by mutableStateOf(false)
}

/** The pages, in order. [labelKey] is also what the button of the page before says. */
internal enum class SetupStep(
    val labelKey: String, val titleKey: String, val bodyKey: String, val icon: ImageVector, val accent: Accent, val canSkip: Boolean = false,
) {
    HELLO("onboard_welcome_label", "app_name", "onboard_welcome_label", Icons.Rounded.WavingHand, Accent.PRIMARY),
    LANGUAGE("setup_lets_go", "onboard_language_title", "onboard_language_body", Icons.Rounded.Language, Accent.SECONDARY),
    LOOK("onboard_appearance_label", "onboard_appearance_title", "onboard_appearance_body", Icons.Rounded.Palette, Accent.TERTIARY),
    ACCOUNT("onboard_account_label", "onboard_account_title", "onboard_account_body", Icons.Rounded.AccountCircle, Accent.PRIMARY),
    SOUND("onboard_sound_label", "onboard_sound_title", "onboard_sound_body", Icons.Rounded.GraphicEq, Accent.TERTIARY),
    DESKTOP("onboard_desktop_label", "onboard_desktop_title", "onboard_desktop_body", Icons.Rounded.DesktopWindows, Accent.SECONDARY),
    LIBRARY("onboard_library_label", "onboard_library_title", "onboard_library_body", Icons.Rounded.FolderOpen, Accent.TERTIARY, canSkip = true),
    DISCORD("onboard_discord_label", "onboard_discord_title", "onboard_discord_body", Icons.Rounded.Forum, Accent.PRIMARY),
    PROTECTED("onboard_protected_label", "onboard_protected_title", "onboard_protected_body", Icons.Rounded.LockOpen, Accent.SECONDARY, canSkip = true),
    FINISH("onboard_ready_label", "onboard_ready_label", "onboard_ready_body", Icons.Rounded.Celebration, Accent.PRIMARY);

    val polygon: RoundedPolygon
        get() = when (this) {
            HELLO -> MaterialShapes.Cookie12Sided
            LANGUAGE -> MaterialShapes.Circle
            LOOK -> MaterialShapes.SoftBurst
            ACCOUNT -> MaterialShapes.Clover4Leaf
            SOUND -> MaterialShapes.Sunny
            DESKTOP -> MaterialShapes.Cookie7Sided
            LIBRARY -> MaterialShapes.Gem
            DISCORD -> MaterialShapes.Cookie9Sided
            PROTECTED -> MaterialShapes.Flower
            FINISH -> MaterialShapes.SoftBurst
        }
}

/** The step's mark. SoundCloud and Discord keep their own logos, which Material's icon set does not have. */
@Composable
internal fun StepIcon(step: SetupStep, size: Dp, tint: Color) = when (step) {
    SetupStep.ACCOUNT -> Icon(appPainterResource("icons/soundcloud.svg"), null, Modifier.size(size, size * 0.625f), tint)
    SetupStep.DISCORD -> Icon(appPainterResource("icons/discord.svg"), null, Modifier.size(size), tint)
    SetupStep.HELLO -> Icon(appPainterResource("icons/kittytune.svg"), null, Modifier.size(size * 1.6f), tint)
    else -> Icon(step.icon, null, Modifier.size(size), tint)
}

/**
 * Subscribes the calling composable to every preference change.
 *
 * [PlayerPreferences] reads are plain function calls that Compose cannot observe, so a page that shows a
 * preference reads this first and is recomposed when one is written.
 */
@Composable
internal fun observePreferences(): Any = Prefs.flow.collectAsState().value

/** What the account page knows. It outlives the page, so coming back to it finds everything as it was. */
internal class AccountState(private val loadProfile: suspend () -> User) {
    var connected by mutableStateOf(TokenManager.hasAccessToken())
    var guest by mutableStateOf(TokenManager.isGuestMode() && !TokenManager.hasAccessToken())
    var loggingIn by mutableStateOf(false)
    var profile by mutableStateOf<User?>(null)
    var failed by mutableStateOf(false)
    var revision by mutableIntStateOf(0)
    /** Whether the transfer from another music service is open over the setup, and whether it brought something. */
    var importing by mutableStateOf(false)
    var imported by mutableStateOf(false)
    val chosen get() = connected || guest

    suspend fun refresh() {
        failed = false
        try {
            profile = loadProfile().also { TokenManager.rememberActiveAccount(it.id, it.username.orEmpty(), it.avatarUrl) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    fun loggedIn() {
        loggingIn = false; connected = true; guest = false; profile = null; revision++
    }

    fun continueAsGuest() {
        // Someone signed in is leaving an account behind; otherwise there is nothing to leave.
        if (connected) TokenManager.continueAsGuest() else TokenManager.setGuestMode(true)
        connected = false; guest = true; profile = null; failed = false
    }
}

@Composable
fun SetupScreen(
    onSetupComplete: () -> Unit,
    onCancel: (() -> Unit)? = null,
    initialStep: Int = 0,
    soundCloudLoginContent: @Composable (onSuccess: () -> Unit, onCancel: () -> Unit) -> Unit = { success, cancel ->
        LoginScreen(onLoginSuccess = success, onBackClick = cancel, embedded = true)
    },
    loadSoundCloudProfile: suspend () -> User = {
        com.alananasss.kittytune.data.network.RetrofitClient.create().getMe()
    },
) {
    val prefs = remember { PlayerPreferences() }
    val steps = SetupStep.entries
    var index by rememberSaveable { mutableIntStateOf(initialStep.coerceIn(0, steps.lastIndex)) }
    val step = steps[index]
    val account = remember { AccountState(loadSoundCloudProfile) }
    var drmWizard by remember { mutableStateOf(false) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(step, account.connected, account.loggingIn, account.revision) {
        // Discord's page shows the profile too, and may be reached without passing by the account.
        if ((step == SetupStep.ACCOUNT || step == SetupStep.DISCORD && account.profile == null) && account.connected && !account.loggingIn) account.refresh()
    }
    if (drmWizard) DrmSetupWizard(DrmWizardStart.INTRO) { drmWizard = false }

    fun go(target: Int) {
        account.loggingIn = false
        index = target.coerceIn(0, steps.lastIndex)
    }
    fun finish() {
        if (!TokenManager.hasAccessToken() && !TokenManager.isGuestMode()) return go(SetupStep.ACCOUNT.ordinal)
        if (!prefs.getHasCompletedSetup() && !prefs.hasStoredPlayerBarButtons()) {
            prefs.setPlayerBarButtons(PlayerPreferences.PLAYER_BAR_BUTTONS_DEFAULT)
        }
        prefs.setHasCompletedSetup(true)
        Prefs.flush()
        onSetupComplete()
    }
    fun back() {
        if (account.loggingIn) account.loggingIn = false else if (index > 0) go(index - 1) else onCancel?.invoke()
    }
    fun restore() {
        scope.launch {
            val title = str("storage_backup_restore")
            val file = NativeFileDialog.openFile(title, NativeFileDialog.FileType(title, listOf(NativeFileDialog.ANY_FILE))) ?: return@launch
            restoreMessage = runCatching { BackupManager.restoreBackup(file) }.fold(
                { Strings.appLanguage = prefs.getAppLanguage().code; str("storage_backup_restored") },
                { str("storage_backup_failed", it.message ?: "") },
            )
        }
    }
    BackHandler(enabled = !drmWizard && !account.importing && (index > 0 || onCancel != null)) { back() }

    val nextButton = remember { MutableInteractionSource() }
    val nextHovered by nextButton.collectIsHoveredAsState()
    Box(Modifier.fillMaxSize()) {
    SetupFrame(
        Modifier.testTag("setupFrame"),
        page = step.ordinal,
        accent = step.accent,
        header = {
            StepContent(step) { shown ->
                FrameHeader(shown.polygon, shown.accent, str(shown.titleKey), str(shown.bodyKey)) { size, tint -> StepIcon(shown, size, tint) }
            }
        },
        onClose = onCancel,
        progress = index / steps.lastIndex.toFloat(),
        navigation = {
            Leading(index > 0) {
                FilledTonalIconButton(::back, modifier = Modifier.size(56.dp).testTag("setupBack"), shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, str("onboard_back"), Modifier.size(26.dp))
                }
            }
            // Before anything else is asked, and only then: later on it would undo the answers already given.
            Leading(index == 0 && onCancel == null) {
                FilledTonalButton(::restore, modifier = Modifier.height(56.dp).testTag("setupRestore"), shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 24.dp)) {
                    Icon(Icons.Rounded.SettingsBackupRestore, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(str("storage_backup_restore"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            Leading(step.canSkip) {
                OutlinedButton({ go(index + 1) }, modifier = Modifier.height(56.dp).testTag("setupSkip"), shapes = ButtonDefaults.shapes(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), contentPadding = PaddingValues(horizontal = 28.dp)) {
                    Text(str("onboard_skip"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            NextButton(step, nextHovered, nextButton, enabled = !account.loggingIn && (step != SetupStep.ACCOUNT || account.chosen)) {
                if (step == SetupStep.FINISH) finish() else go(index + 1)
            }
        },
    ) {
        StepContent(step, Modifier.fillMaxSize()) { shown ->
            when (shown) {
                SetupStep.HELLO -> HelloPage(restoreMessage)
                SetupStep.LANGUAGE -> LanguagePage(prefs)
                SetupStep.LOOK -> LookPage(prefs)
                SetupStep.ACCOUNT -> AccountPage(account, soundCloudLoginContent, onGuest = { account.continueAsGuest(); go(SetupStep.SOUND.ordinal) })
                SetupStep.SOUND -> SoundPage(prefs)
                SetupStep.DESKTOP -> DesktopPage(prefs)
                SetupStep.LIBRARY -> LibraryPage(prefs, account)
                SetupStep.DISCORD -> DiscordPage(prefs, account)
                SetupStep.PROTECTED -> ProtectedPage { drmWizard = true }
                SetupStep.FINISH -> FinishPage(prefs, account, nextHovered)
            }
        }
    }
    AnimatedVisibility(account.importing, enter = fadeIn() + slideInVertically { it / 6 }, exit = fadeOut() + slideOutVertically { it / 6 }) {
        SetupImport(onClose = { account.importing = false }, onImported = { account.imported = true })
    }
    }
}

/** A button that makes room for itself when it is needed and gives it back afterwards. */
@Composable
private fun RowScope.Leading(visible: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(visible, enter = fadeIn() + expandHorizontally(clip = false), exit = fadeOut() + shrinkHorizontally(clip = false)) { content() }

/** Says where it leads rather than "next"; under the pointer, the mark of that page turns into an arrow. */
@Composable
private fun NextButton(step: SetupStep, hovered: Boolean, interaction: MutableInteractionSource, enabled: Boolean, onClick: () -> Unit) {
    val following = SetupStep.entries.getOrNull(step.ordinal + 1)
    Button(
        onClick, modifier = Modifier.height(56.dp).widthIn(min = 148.dp).animateContentSize().testTag("setupNext"), enabled = enabled,
        shapes = ButtonDefaults.shapes(), interactionSource = interaction, contentPadding = PaddingValues(start = 26.dp, end = 20.dp),
    ) {
        Text(str(following?.labelKey ?: "onboard_finish"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(12.dp))
        AnimatedContent(following?.takeUnless { hovered }, transitionSpec = { swapInPlace() }, label = "setupNextIcon") { mark ->
            Box(Modifier.size(24.dp), androidx.compose.ui.Alignment.Center) {
                when {
                    mark != null -> StepIcon(mark, 24.dp, LocalContentColor.current)
                    following == null -> Icon(Icons.Rounded.PlayArrow, null)
                    else -> Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                }
            }
        }
    }
}
