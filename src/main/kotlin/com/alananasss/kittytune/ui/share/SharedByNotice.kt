@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.share

import com.alananasss.kittytune.data.AccountBlocks
import com.alananasss.kittytune.data.followed
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.BlockManager
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.sharing.ShareLinks
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.UserAvatar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "<someone> shared this track with you", shown when a link that carries a sharing id (`si`) is
 * opened. The official app looks the id up with `sharer-id/identify-sharer` and puts the sharer,
 * with a Follow button, on the track or playlist page (SharerController, shared_by_item); here it is
 * a card over the window, since a link can land on the player, a playlist or a profile.
 */
object SharedByNotice {
    data class Notice(
        val sharer: User,
        val kind: ShareLinks.Kind,
        /** The link says the sharer owns what was shared: "shared this track." instead of "with you". */
        val byOwner: Boolean,
        val alreadyFollowing: Boolean,
    )

    var current by mutableStateOf<Notice?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Looks up who shared [url] and shows them, if the link has a sharing id SoundCloud knows. */
    fun announce(url: String, kind: ShareLinks.Kind) {
        val sharingId = ShareLinks.sharingIdOf(url) ?: return
        val byOwner = ShareLinks.sharedByOwner(url)
        scope.launch {
            val sharer = ShareLinks.identifySharer(sharingId) ?: return@launch
            val sharerId = sharer.numericId
            val me = PlayerPreferences().getCachedUserId()
            // Nobody needs to be told they shared something themselves, nor about someone they blocked.
            if (sharerId == me || BlockManager.isArtistBlocked(sharerId) || AccountBlocks.isBlocked(sharerId)) return@launch
            val following = !TokenManager.isGuestMode() &&
                withContext(Dispatchers.IO) { runCatching { DownloadManager.isArtistSaved(sharerId) }.getOrDefault(false) }
            current = Notice(sharer, kind, byOwner, following)
        }
    }

    fun dismiss() {
        current = null
    }

    internal fun follow(notice: Notice, onDone: (Boolean) -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val response = RetrofitClient.create().followUser(notice.sharer.numericId)
                    val followed = response.followed(notice.sharer.username)
                    if (followed) {
                        DownloadManager.saveArtist(notice.sharer)
                        DownloadManager.refreshFollowings()
                    }
                    followed
                }.getOrDefault(false)
            }
            if (ok && current == notice) current = notice.copy(alreadyFollowing = true)
            onDone(ok)
        }
    }

    internal fun message(notice: Notice): String = str(
        when (notice.kind) {
            ShareLinks.Kind.TRACK -> if (notice.byOwner) "shared_by_creator_track" else "shared_by_friend_track"
            ShareLinks.Kind.PLAYLIST -> if (notice.byOwner) "shared_by_creator_playlist" else "shared_by_friend_playlist"
            ShareLinks.Kind.USER -> "shared_by_friend_profile"
        }
    )
}

/** The sharer card, floating at the top of the window until it is closed. */
@Composable
fun SharedByNoticeHost(onOpenProfile: (Long) -> Unit, modifier: Modifier = Modifier) {
    val notice = SharedByNotice.current
    var lastShown by androidx.compose.runtime.remember { mutableStateOf<SharedByNotice.Notice?>(null) }
    if (notice != null) lastShown = notice
    val shown = notice ?: lastShown
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        if (shown != null) SharedByCard(shown, onOpenProfile)
    }
}

@Composable
private fun SharedByCard(notice: SharedByNotice.Notice, onOpenProfile: (Long) -> Unit) {
    var following by androidx.compose.runtime.remember(notice) { mutableStateOf(notice.alreadyFollowing) }
    var busy by androidx.compose.runtime.remember(notice) { mutableStateOf(false) }
    val signedIn = !TokenManager.isGuestMode()
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 520.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        ) {
            UserAvatar(
                url = notice.sharer.avatarUrl,
                contentDescription = notice.sharer.username,
                modifier = Modifier.size(44.dp).clickable {
                    SharedByNotice.dismiss()
                    onOpenProfile(notice.sharer.numericId)
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f, fill = false).widthIn(min = 120.dp, max = 260.dp)) {
                Text(
                    notice.sharer.username ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    SharedByNotice.message(notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            if (signedIn) {
                if (following) {
                    FilledTonalButton(onClick = {}, enabled = false, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("shared_by_following"))
                    }
                } else {
                    Button(
                        onClick = {
                            busy = true
                            SharedByNotice.follow(notice) { ok ->
                                busy = false
                                if (ok) following = true
                                else com.alananasss.kittytune.core.Toaster.show(str("shared_by_follow_failed"))
                            }
                        },
                        enabled = !busy,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(str("shared_by_follow")) }
                }
            }
            IconButton(onClick = { SharedByNotice.dismiss() }) {
                Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
            }
        }
    }
}
