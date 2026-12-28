package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.data.followed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.domain.AvatarUpdateRequest
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.util.Base64

/** What SoundCloud asks of a listener before it lists them among an artist's top fans, done from here. */
class TopFanSteps(
    private val scope: CoroutineScope,
    private val api: SoundCloudApi,
    private val onMe: (User) -> Unit,
    private val onFailed: () -> Unit,
) {
    var following by mutableStateOf(false)
        private set
    var sendingPicture by mutableStateOf(false)
        private set

    fun follow(artist: User) {
        if (following || artist.id <= 0L) return
        following = true
        attempt(onEnd = { following = false }) {
            check(api.followUser(artist.id).followed(artist.username))
            // Said at once: SoundCloud's own list can take a moment to have it.
            DownloadManager.saveArtist(artist)
        }
    }

    fun setPicture(picture: Image) {
        if (sendingPicture) return
        sendingPicture = true
        attempt(onEnd = { sendingPicture = false }) {
            // Over black: JPEG has no transparency.
            val data = withContext(Dispatchers.Default) {
                Base64.getEncoder().encodeToString(SkiaImages.encode(picture, SkiaImages.Format.JPEG, 80, 0xFF000000.toInt()))
            }
            check(api.updateAvatar(AvatarUpdateRequest(imageData = data)).isSuccessful)
            onMe(api.getMePreferMobile())
        }
    }

    private fun attempt(onEnd: () -> Unit, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFailed()
            } finally {
                onEnd()
            }
        }
    }
}
