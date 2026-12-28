@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.AvatarCropDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

/** Following the artist, liking the track, having a picture: what it takes to be listed, each one click away. */
@Composable
internal fun TopFanStepsRow(vm: PlayerViewModel, track: Track) {
    val artist = track.user?.id?.takeIf { it > 0L } ?: return
    val me = vm.currentUser
    // An artist is not a fan of their own.
    if (artist == vm.currentUserId) return
    val steps = vm.topFanSteps
    // From the followed artists the app keeps in step with SoundCloud. Asking about one of them is refused after a few
    // times, which looked like not following them. Null until it is read.
    LaunchedEffect(artist) { DownloadManager.refreshFollowings() }
    val follows by remember(artist) { DownloadManager.isArtistSavedFlow(artist).map { it != null } }.collectAsState(initial = null as Boolean?)
    val likes by LikeRepository.likedTracks.collectAsState()
    val liked = remember(likes, track.id) { LikeRepository.isTrackLiked(track.id) }
    val scope = rememberCoroutineScope()
    var toCrop by remember { mutableStateOf<Image?>(null) }
    TopFanStepButtons(
        follows = follows,
        following = steps.following,
        liked = liked,
        // Nothing to say about the picture until the account is known.
        hasPicture = me == null || !me.avatarUrl.isDefaultAvatar(),
        sendingPicture = steps.sendingPicture,
        onFollow = { track.user?.let(steps::follow) },
        onLike = {
            if (vm.uiCurrentTrack?.id == track.id && !vm.uiIsLiked) vm.toggleLike() else LikeRepository.addLike(track)
        },
        onPicture = {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    NativeFileDialog.openFile(str("top_fans_step_picture"), NativeFileDialog.FileType("Images", listOf("jpg", "jpeg", "png", "webp", "bmp")))
                        ?.let { file -> SkiaImages.decode(file) ?: null.also { Toaster.show(str("profile_update_error", file.name)) } }
                }
                if (picked != null) toCrop = picked
            }
        },
    )
    toCrop?.let { picture ->
        AvatarCropDialog(
            bitmap = picture,
            username = me?.username.orEmpty(),
            onDismiss = { toCrop = null },
            onSave = { toCrop = null; steps.setPicture(it) },
        )
    }
}

@Composable
internal fun TopFanStepButtons(
    follows: Boolean?,
    following: Boolean,
    liked: Boolean,
    hasPicture: Boolean,
    sendingPicture: Boolean,
    onFollow: () -> Unit,
    onLike: () -> Unit,
    onPicture: () -> Unit,
) {
    val ready = follows == true && liked && hasPicture
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            str(if (ready) "top_fans_ready" else "top_fans_rule"),
            style = MaterialTheme.typography.labelLarge,
            color = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (!ready) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Step(str("top_fans_step_follow"), Icons.Rounded.PersonAdd, done = follows == true, busy = follows == null || following, onFollow)
            Step(str("top_fans_step_like"), Icons.Rounded.Favorite, done = liked, busy = false, onLike)
            Step(str("top_fans_step_picture"), Icons.Rounded.AddAPhoto, done = hasPicture, busy = sendingPicture, onPicture)
        }
    }
}

@Composable
private fun RowScope.Step(label: String, icon: ImageVector, done: Boolean, busy: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = !done && !busy,
        shapes = ButtonDefaults.shapes(shape = MaterialTheme.shapes.largeIncreased, pressedShape = MaterialTheme.shapes.small),
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = if (done) scheme.secondaryContainer else scheme.surfaceContainerHighest,
            disabledContentColor = if (done) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier = Modifier.weight(1f).height(84.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (busy) LoadingIndicator(Modifier.size(24.dp), color = scheme.onSurfaceVariant)
                else Icon(if (done) Icons.Rounded.Check else icon, contentDescription = null)
            }
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
