package com.alananasss.kittytune.ui.account

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.account.AccountSettingsSource
import com.alananasss.kittytune.data.account.AccountDeletion
import com.alananasss.kittytune.data.account.Subscription
import com.alananasss.kittytune.data.account.subscriptions
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.studio.ArtistStudioSource
import com.alananasss.kittytune.data.studio.UploadQuota
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.player.text
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AccountEmail(val address: String, val primary: Boolean, val confirmed: Boolean)

internal fun JsonObject.accountEmail(): AccountEmail? = text("address")?.ifBlank { null }
    ?.let { AccountEmail(it, text("primary") == "true", text("confirmed") == "true") }

/** Content and privacy → SoundCloud account: the settings SoundCloud keeps on the account, the same as in its app. */
@Composable
internal fun AccountPrivacyPage(onOpenProfile: (Long) -> Unit, onOpenNotifications: () -> Unit) {
    val me = remember { TokenManager.activeAccountId() }
    if (TokenManager.isGuestMode() || TokenManager.getAccessToken().isNullOrBlank() || me == 0L) {
        SettingsGroup(items = listOf { shape ->
            SettingsItem(shape = shape, title = str("nav_login"), subtitle = str("scacc_guest_sub"), icon = Icons.AutoMirrored.Rounded.Login,
                onClick = { com.alananasss.kittytune.ui.setup.AccountLauncher.requested = true })
        })
        return
    }
    val api = remember { RetrofitClient.create() }
    val scope = rememberCoroutineScope()
    val source = remember { AccountSettingsSource(api) }
    val settings = remember {
        AccountSettingsState(scope, { source.read(me) }, source::write) { Toaster.show(str("scacc_save_failed")) }.also { it.open(me) }
    }
    var emails by remember { mutableStateOf<List<AccountEmail>>(emptyList()) }
    LaunchedEffect(Unit) {
        try {
            emails = api.getMeEmails().mapNotNull { row -> row.takeIf { it.isJsonObject }?.asJsonObject?.accountEmail() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The rest of the page does not need them.
        }
    }
    // Null until SoundCloud answers: "no subscription" is not something to guess.
    var plans by remember { mutableStateOf<List<Subscription>?>(null) }
    var quota by remember { mutableStateOf<UploadQuota?>(null) }
    LaunchedEffect(Unit) {
        try {
            plans = api.getAndroidConfiguration().subscriptions()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Left out of the page.
        }
        quota = ArtistStudioSource(api).quota()
    }
    var askDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val username = remember { TokenManager.accounts.value.firstOrNull { it.id == me }?.username.orEmpty() }
    if (askDelete) DeleteAccountDialog(username, deleting, onClose = { askDelete = false }, onDelete = {
        deleting = true
        scope.launch {
            // Whatever happens to this page, a deleted account must not stay signed in.
            withContext(NonCancellable) {
                val result = source.deleteAccount(me)
                deleting = false
                if (result == AccountDeletion.DELETED) {
                    AccountFarewell.shown = true
                    TokenManager.logout()
                } else Toaster.show(str(if (result == AccountDeletion.UNKNOWN) "scacc_delete_unknown" else "scacc_delete_failed"))
            }
        }
    }, subscribed = !plans.isNullOrEmpty())

    Column {
        AccountPrivacyGroups(settings, onOpenProfile, onOpenNotifications)
        plans?.let { SubscriptionGroup(it, quota) }
        if (emails.isNotEmpty()) SettingsGroup(title = str("scacc_group_emails"), items = emails.map { email ->
            { shape ->
                var sending by remember { mutableStateOf(false) }
                SettingsItem(
                    shape = shape,
                    title = email.address,
                    subtitle = str(if (!email.confirmed) "scacc_email_resend" else if (email.primary) "scacc_email_primary" else "scacc_email_confirmed"),
                    icon = if (email.confirmed) Icons.Rounded.MarkEmailRead else Icons.Rounded.Email,
                    onClick = if (email.confirmed) null else ({
                        if (!sending) {
                            sending = true
                            scope.launch {
                                val sent = try {
                                    api.resendEmailConfirmation().isSuccessful
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    false
                                }
                                sending = false
                                Toaster.show(str(if (sent) "confirm_primary_email_sent" else "confirm_primary_email_error"))
                            }
                        }
                    }),
                )
            }
        })
        SettingsGroup(title = str("scacc_group_account"), items = listOf { shape ->
            SettingsItem(
                shape = shape,
                title = str("scacc_delete_title"),
                subtitle = str("scacc_delete_sub"),
                icon = Icons.Rounded.DeleteForever,
                titleColor = MaterialTheme.colorScheme.error,
                highlightKey = "scacc_delete_title",
                onClick = { askDelete = true },
            )
        })
    }
}

/** What the account pays for, and what is left to upload. */
@Composable
internal fun SubscriptionGroup(plans: List<Subscription>, quota: UploadQuota?) = SettingsGroup(
    title = str("scacc_group_plan"),
    items = buildList<@Composable (androidx.compose.ui.graphics.Shape) -> Unit> {
        if (plans.isEmpty()) add { shape -> SettingsItem(shape = shape, title = str("account_no_active_subscriptions"), subtitle = str("scacc_plan_free_sub"), icon = Icons.Rounded.MusicNote) }
        plans.forEach { plan ->
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = plan.name,
                    subtitle = str(if (plan.creator) "account_label_creator_sub" else "account_label_consumer_sub"),
                    icon = if (plan.creator) Icons.Rounded.WorkspacePremium else Icons.Rounded.Headphones,
                    trailingText = str("account_status_active"),
                )
            }
        }
        if (quota != null) add { shape ->
            val limit = quota.limitSeconds
            SettingsItem(
                shape = shape,
                title = str("account_stat_quota"),
                subtitle = if (limit == null) str("upload_quota_unlimited") else str("upload_quota", quota.usedSeconds / 60, limit / 60),
                icon = Icons.Rounded.CloudUpload,
            )
        }
        plans.firstOrNull()?.let { plan ->
            add { shape -> SettingsItem(shape = shape, title = str("account_btn_manage_subscription"), icon = Icons.Rounded.CreditCard, onClick = { openUrl(plan.store) }) }
        }
    },
)
