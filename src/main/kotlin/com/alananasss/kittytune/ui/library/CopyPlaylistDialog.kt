package com.alananasss.kittytune.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.PlaylistCopy
import kotlinx.coroutines.launch

/** Names the copy and says who may see it; private unless asked, as in the official app. Stays open on an error. */
@Composable
internal fun CopyPlaylistDialog(
    title: String,
    /** False in guest mode, where the copy stays on this device. */
    onSoundCloud: Boolean,
    onDismiss: () -> Unit,
    onCopied: (Long) -> Unit,
    copy: suspend (name: String, isPublic: Boolean) -> PlaylistCopy.Outcome,
) {
    val scope = rememberCoroutineScope()
    var copying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    CreatePlaylistDialog(
        isCreating = copying,
        error = error,
        onEdited = { error = null },
        onDismiss = { if (!copying) onDismiss() },
        onCreate = { name, isPublic ->
            if (!copying) {
                copying = true
                error = null
                scope.launch {
                    when (val outcome = copy(name, isPublic)) {
                        is PlaylistCopy.Outcome.Copied -> {
                            Toaster.confirm(str("playlist_copied", outcome.title))
                            onCopied(outcome.id)
                        }
                        PlaylistCopy.Outcome.Offline -> error = str("playlist_copy_offline")
                        PlaylistCopy.Outcome.Refused -> error = str("playlist_copy_failed")
                    }
                    copying = false
                }
            }
        },
        title = str("playlist_copy"),
        confirm = str("playlist_copy_action"),
        icon = Icons.Rounded.ContentCopy,
        initialName = if (title.isBlank()) "" else str("playlist_copy_name", title),
        initiallyPublic = false,
        offerPublic = onSoundCloud,
    )
}
