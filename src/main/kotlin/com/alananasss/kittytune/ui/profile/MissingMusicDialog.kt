package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.runtime.Composable
import com.alananasss.kittytune.core.openUrl
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.main.ConfirmCommentAction
import com.alananasss.kittytune.ui.player.missingMusicUrl
import java.util.Locale

/** Says what SoundCloud's form is for before opening it: the menu's few words cannot. */
@Composable
internal fun MissingMusicDialog(artistId: Long, artistName: String?, onClose: () -> Unit) = ConfirmCommentAction(
    icon = Icons.Rounded.LibraryMusic,
    title = str("missing_music_title"),
    text = str("missing_music_msg", artistName.orEmpty()),
    action = str("missing_music_action"),
    onConfirm = { openUrl(missingMusicUrl(artistId, artistName, Locale.getDefault().country)) },
    onClose = onClose,
    danger = false,
)
