@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.AppClipboard
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker
import com.alananasss.kittytune.data.sharing.ShareLinks
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * "Copy link" for SoundCloud tracks, playlists and profiles. The link is copied straight away,
 * made the way Settings › Sharing says: shortened to on.soundcloud.com, with a sharing id so
 * whoever opens it sees who sent it, with the "Listen to … on #SoundCloud" text. "Ask each time"
 * shows those choices in a dialog on every copy instead.
 */
object CopyLink {
    /** The item whose choices are being asked for (only with "ask each time"). */
    var pending by mutableStateOf<ShareLinks.Shareable?>(null)
        private set

    private val prefs by lazy { NamedPrefs("share_links") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val reportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var shorten: Boolean
        get() = prefs.getBoolean("shorten", false)
        set(value) = prefs.putBoolean("shorten", value)

    var attachName: Boolean
        get() = prefs.getBoolean("attach_name", false)
        set(value) = prefs.putBoolean("attach_name", value)

    var withText: Boolean
        get() = prefs.getBoolean("with_text", false)
        set(value) = prefs.putBoolean("with_text", value)

    var askEachTime: Boolean
        get() = prefs.getBoolean("ask_each_time", false)
        set(value) = prefs.putBoolean("ask_each_time", value)

    /** Copies the link of [item], or the plain [fallbackUrl] when it is not a SoundCloud item. */
    fun request(item: ShareLinks.Shareable?, fallbackUrl: String? = null) {
        if (item == null) {
            fallbackUrl?.let {
                AppClipboard.setText(it)
                Toaster.confirm(str("artist_link_copied"))
            }
            return
        }
        if (askEachTime) {
            pending = item
            return
        }
        scope.launch { copy(item, shorten, attachName, withText) }
    }

    fun track(track: Track) = request(shareableOf(track), track.permalinkUrl)
    fun playlist(playlist: Playlist) = request(shareableOf(playlist), playlist.permalinkUrl)
    fun user(user: User) = request(shareableOf(user), user.permalinkUrl)

    fun dismiss() {
        pending = null
    }

    fun shareableOf(track: Track): ShareLinks.Shareable? {
        val url = track.permalinkUrl?.takeIf { ShareLinks.isSoundCloudLink(it) } ?: return null
        if (track.id <= 0) return null
        return ShareLinks.Shareable(
            ShareLinks.Kind.TRACK, track.id, url, track.user?.numericId, track.secretToken,
            title = track.title, artist = track.user?.username,
        )
    }

    fun shareableOf(playlist: Playlist): ShareLinks.Shareable? {
        val url = playlist.permalinkUrl?.takeIf { ShareLinks.isSoundCloudLink(it) } ?: return null
        if (playlist.id <= 0) return null
        return ShareLinks.Shareable(
            ShareLinks.Kind.PLAYLIST, playlist.id, url, playlist.user?.numericId, playlist.secretToken,
            title = playlist.title, artist = playlist.user?.username, isAlbum = playlist.isAlbum,
        )
    }

    fun shareableOf(user: User): ShareLinks.Shareable? {
        val url = user.permalinkUrl?.takeIf { ShareLinks.isSoundCloudLink(it) } ?: return null
        val id = user.numericId.takeIf { it > 0 } ?: return null
        return ShareLinks.Shareable(ShareLinks.Kind.USER, id, url, id, title = user.username)
    }

    internal suspend fun copy(item: ShareLinks.Shareable, shorten: Boolean, attachName: Boolean, withText: Boolean) {
        val (link, asAsked) = linkFor(item, shorten, attachName)
        AppClipboard.setText(if (withText) shareText(item, link) else link)
        Toaster.confirm(str(if (asAsked) "artist_link_copied" else "share_link_short_failed"))
    }

    /** The app's share text (ShareTextBuilder): "Listen to <title> by <artist> on #SoundCloud" and the link. */
    internal fun shareText(item: ShareLinks.Shareable, link: String): String {
        val title = item.title?.takeIf { it.isNotBlank() } ?: return link
        val artist = item.artist?.takeIf { it.isNotBlank() }
        val line = when (item.kind) {
            ShareLinks.Kind.TRACK -> if (artist != null) str("share_text_track_by", title, artist) else str("share_text_track", title)
            ShareLinks.Kind.PLAYLIST -> when {
                artist == null -> str("share_text_track", title)
                item.isAlbum -> str("share_text_album_by", title, artist)
                else -> str("share_text_playlist_by", title, artist)
            }
            ShareLinks.Kind.USER -> str("share_text_profile", title)
        }
        return "$line\n$link"
    }

    /**
     * The link to copy for [item] with the given choices; the second value is false when the short
     * link could not be made and the long one is returned instead. A sharing id is only added when
     * the share can be reported for the signed-in user; the report runs alongside the shortening.
     */
    internal suspend fun linkFor(item: ShareLinks.Shareable, shorten: Boolean, attachName: Boolean): Pair<String, Boolean> {
        val signedIn = !TokenManager.isGuestMode() && !TokenManager.getAccessToken().isNullOrBlank()
        val me = PlayerPreferences().getCachedUserId().takeIf { it > 0 }
        val withName = attachName && signedIn && me != null
        val built = ShareLinks.build(item, me, withSharingId = withName)
        if (withName && built.sharingId != null) {
            // The name only shows once SoundCloud has the share; it does not hold up the copy.
            reportScope.launch { SoundCloudTelemetryTracker.reportShare(item.urn, built.sharingId) }
        }
        if (!shorten) return (if (withName) built.longUrl else ShareLinks.plain(item)) to true
        return try {
            ShareLinks.shorten(built.longUrl, authenticated = withName) to true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            built.longUrl to false
        }
    }
}

/** The choices dialog, shown only when "ask each time" is on. */
@Composable
fun CopyLinkDialogHost() {
    val item = CopyLink.pending ?: return
    CopyLinkDialog(item)
}

@Composable
private fun CopyLinkDialog(item: ShareLinks.Shareable) {
    val scope = rememberCoroutineScope()
    var shorten by remember(item) { mutableStateOf(CopyLink.shorten) }
    var attachName by remember(item) { mutableStateOf(CopyLink.attachName) }
    var withText by remember(item) { mutableStateOf(CopyLink.withText) }
    var busy by remember(item) { mutableStateOf(false) }
    val signedIn = !TokenManager.isGuestMode()
    val username = remember { PlayerPreferences().getCachedUsername() }
    val preview = sharePreview(item, shorten, attachName && signedIn)

    fun copy() {
        if (busy) return
        busy = true
        scope.launch {
            CopyLink.copy(item, shorten, attachName, withText)
            busy = false
            CopyLink.dismiss()
        }
    }

    EscapableAlertDialog(
        onDismissRequest = { if (!busy) CopyLink.dismiss() },
        icon = { Icon(Icons.Rounded.Link, contentDescription = null) },
        title = {
            Text(
                str(
                    when (item.kind) {
                        ShareLinks.Kind.TRACK -> "share_link_title_track"
                        ShareLinks.Kind.PLAYLIST -> "share_link_title_playlist"
                        ShareLinks.Kind.USER -> "share_link_title_profile"
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                ShareOptionRow(str("share_link_shorten"), str("share_link_shorten_desc"), shorten, !busy) { shorten = it }
                ShareOptionRow(
                    str("share_link_attach_name"),
                    if (signedIn) str("share_link_attach_name_desc", username ?: str("me_artist")) else str("share_link_attach_name_guest"),
                    attachName && signedIn,
                    signedIn && !busy,
                ) { attachName = it }
                ShareOptionRow(str("share_link_with_text"), str("share_link_with_text_desc"), withText, !busy) { withText = it }
            }
        },
        confirmButton = {
            Button(onClick = ::copy, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                if (busy) {
                    ContainedLoadingIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(str("share_link_copy"))
            }
        },
        dismissButton = {
            TextButton(onClick = { CopyLink.dismiss() }, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                Text(str("btn_cancel"))
            }
        },
    )
}

/** What a link made with these choices looks like, before it is made. */
internal fun sharePreview(item: ShareLinks.Shareable, shorten: Boolean, withName: Boolean): String = when {
    shorten -> "https://on.soundcloud.com/…"
    withName -> ShareLinks.build(item, PlayerPreferences().getCachedUserId().takeIf { it > 0 }, withSharingId = false).longUrl + "&si=…"
    else -> ShareLinks.plain(item)
}

@Composable
internal fun ShareOptionRow(title: String, description: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
