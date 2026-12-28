package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.UserAvatar

private val ReleaseNotices.icon
    get() = when (this) {
        ReleaseNotices.NEW_RELEASES -> Icons.Rounded.NotificationsActive
        ReleaseNotices.PERSONALIZED -> Icons.Rounded.Notifications
        ReleaseNotices.NONE -> Icons.Rounded.NotificationsOff
    }

private val ReleaseNotices.label
    get() = when (this) {
        ReleaseNotices.NEW_RELEASES -> "artist_notify_all"
        ReleaseNotices.PERSONALIZED -> "artist_notify_some"
        ReleaseNotices.NONE -> "artist_notify_off"
    }

/** Which of the artist's releases to be told about. There once the artist is followed. */
@Composable
internal fun ArtistNoticesButton(social: ArtistSocial) {
    LaunchedEffect(social.artistId) { social.loadNotices() }
    val level = social.notices ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        Tip(str("artist_notify")) {
            FilledTonalIconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
                Icon(level.icon, contentDescription = str("artist_notify"))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(16.dp)) {
            ReleaseNotices.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(str(choice.label)) },
                    leadingIcon = { Icon(choice.icon, contentDescription = null) },
                    trailingIcon = { if (choice == level) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { open = false; social.chooseNotices(choice) },
                )
            }
        }
    }
}

/** "Followed by …", in the row of the artist's facts, when someone the listener follows is among their followers. */
@Composable
internal fun KnownFollowersPill(social: ArtistSocial, onPerson: (Long) -> Unit) {
    val first = social.known.firstOrNull() ?: return
    var open by remember(social.artistId) { mutableStateOf(false) }
    val others = social.knownTotal - 1
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.clip(CircleShape).clickable { open = true }) {
        Row(
            Modifier.padding(start = 8.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                social.known.take(3).forEach { UserAvatar(it.avatarUrl, Modifier.size(22.dp).clip(CircleShape)) }
            }
            Text(
                if (others <= 0) str("known_followers_one", first.name) else str("known_followers_more", first.name, others),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (open) KnownFollowersDialog(social.known, onEnd = social::loadMoreKnown, onPerson = { open = false; onPerson(it) }, onClose = { open = false })
}

@Composable
internal fun KnownFollowersDialog(people: List<KnownFollower>, onEnd: () -> Unit, onPerson: (Long) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.width(440.dp).heightIn(max = 580.dp)) {
            Column(Modifier.padding(vertical = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(str("known_followers_title"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(str("known_followers_sub"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }
                Spacer(Modifier.size(12.dp))
                LazyColumn(Modifier.padding(horizontal = 12.dp)) {
                    items(people, key = { it.id }) { person ->
                        // The next page is asked for as the end comes into view.
                        if (person == people.last()) LaunchedEffect(people.size) { onEnd() }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onPerson(person.id) }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            UserAvatar(person.avatarUrl, Modifier.size(44.dp).clip(CircleShape))
                            Text(person.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
