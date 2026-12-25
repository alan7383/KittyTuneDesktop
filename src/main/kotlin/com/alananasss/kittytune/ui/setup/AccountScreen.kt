@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.setup

import com.alananasss.kittytune.ui.common.appPainterResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.getSettingsShape
import com.alananasss.kittytune.ui.login.LoginScreen
import kotlinx.coroutines.launch

/** Opens [AccountScreen] over the app to switch account, without signing anyone out. */
object AccountLauncher {
    var requested by mutableStateOf(false)
}

private enum class AccountStage { CHOICE, LOGIN, FINISHING }

/**
 * Asks who is listening, and nothing else.
 *
 * The setup is shown once. Someone who has been through it and then signs out, a guest who now wants to sign in,
 * or anyone switching account lands here instead: the accounts already on this computer, one click each, and
 * the two ways of adding to them, then straight back into the app.
 *
 * [onCancel] is given when the screen was opened from inside the app, where leaving without choosing is fine.
 */
@Composable
fun AccountScreen(
    onDone: () -> Unit,
    onCancel: (() -> Unit)? = null,
    soundCloudLoginContent: @Composable (onSuccess: () -> Unit, onCancel: () -> Unit) -> Unit = { success, cancel ->
        LoginScreen(onLoginSuccess = success, onBackClick = cancel, embedded = true)
    },
    loadSoundCloudProfile: suspend () -> com.alananasss.kittytune.domain.User = {
        com.alananasss.kittytune.data.network.RetrofitClient.create().getMe()
    },
) {
    var stage by remember { mutableStateOf(AccountStage.CHOICE) }
    val accounts by TokenManager.accounts.collectAsState()
    val scope = rememberCoroutineScope()
    com.alananasss.kittytune.core.BackHandler(enabled = stage == AccountStage.LOGIN || onCancel != null) {
        if (stage == AccountStage.LOGIN) stage = AccountStage.CHOICE else onCancel?.invoke()
    }
    SetupFrame(
        Modifier.testTag("accountFrame"),
        page = SetupStep.ACCOUNT.ordinal,
        accent = SetupStep.ACCOUNT.accent,
        header = {
            val step = SetupStep.ACCOUNT
            // Nobody is coming back when the screen was opened to switch: it says what it is for instead.
            FrameHeader(step.polygon, step.accent, str(if (onCancel != null) "onboard_account_switch" else "account_return_title"),
                if (onCancel == null) str("account_return_body") else null) { size, tint -> StepIcon(step, size, tint) }
        },
        onClose = onCancel,
        closeTag = "accountClose",
    ) {
        ScrollingPage(centered = true) {
            AnimatedContent(stage, transitionSpec = { swapInPlace() }, label = "accountStage") { shown ->
                when (shown) {
                    AccountStage.LOGIN -> soundCloudLoginContent({
                        // The login only left tokens behind; the profile says whose they are.
                        stage = AccountStage.FINISHING
                        scope.launch {
                            try {
                                val me = loadSoundCloudProfile()
                                TokenManager.rememberActiveAccount(me.id, me.username.orEmpty(), me.avatarUrl)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // The app reads the profile again once it opens, and files the account then.
                            }
                            onDone()
                        }
                    }, { stage = AccountStage.CHOICE })
                    AccountStage.FINISHING -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        LoadingIndicator(Modifier.size(64.dp))
                    }
                    AccountStage.CHOICE -> Column(Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 400f)),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (accounts.isNotEmpty()) Column(Modifier.clip(RoundedCornerShape(28.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val active = TokenManager.activeAccountId()
                            accounts.forEachIndexed { i, account ->
                                key(account.id) {
                                    SavedAccountRow(account, active = account.id == active, shape = getSettingsShape(accounts.size, i),
                                        onClick = {
                                            // Picking the account already in use changes nothing, so nothing is reloaded.
                                            if (account.id == active && onCancel != null) onCancel()
                                            else if (TokenManager.switchToAccount(account.id)) onDone()
                                        },
                                        onForget = {
                                            if (account.id == active) TokenManager.logout() else TokenManager.forgetAccount(account.id)
                                        })
                                }
                            }
                        }
                        AccountChoices(
                            onSoundCloud = { stage = AccountStage.LOGIN },
                            onGuest = {
                                // Someone signed in is leaving an account behind; after a sign-out there is nothing to leave.
                                if (TokenManager.hasAccessToken()) TokenManager.continueAsGuest() else TokenManager.setGuestMode(true)
                                onDone()
                            },
                            height = 380.dp,
                            soundCloudTitle = str(if (accounts.isEmpty()) "login_soundcloud" else "onboard_account_change"))
                    }
                }
            }
        }
    }
}

/** One saved account: who it is, whether it is the one in use, and a way to remove it from this computer. */
@Composable
private fun SavedAccountRow(account: TokenManager.SavedAccount, active: Boolean, shape: Shape, onClick: () -> Unit, onForget: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = active,
        selectedColor = cs.secondaryContainer,
        unselectedColor = cs.surfaceContainerHigh,
        animationSpec = spring(),
        label = "accountRow",
    )
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("account-${account.id}"), shape = shape, color = container,
        contentColor = if (active) cs.onSecondaryContainer else cs.onSurface) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(if (active) cs.secondaryStage().mark else cs.secondaryContainer),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, null, Modifier.size(28.dp), tint = if (active) cs.secondaryStage().onMark else cs.onSecondaryContainer)
                if (!account.avatarUrl.isNullOrBlank()) coil3.compose.AsyncImage(
                    model = account.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(account.username.ifBlank { "SoundCloud" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (active) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = cs.onSecondaryContainer)
                    else Icon(appPainterResource("icons/soundcloud.svg"), null, Modifier.size(20.dp, 12.dp), tint = cs.onSurfaceVariant)
                    Text(if (active) str("setup_discord_connected") else "SoundCloud", style = MaterialTheme.typography.bodyMedium,
                        color = if (active) quieter(cs.onSecondaryContainer, cs.secondaryContainer) else cs.onSurfaceVariant)
                }
            }
            Tip(str("setup_discord_disconnect")) {
                IconButton(onClick = onForget, modifier = Modifier.testTag("forget-${account.id}"), shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Close, str("setup_discord_disconnect"), tint = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant)
                }
            }
        }
    }
}
