package com.alananasss.kittytune.data.notifications

import com.alananasss.kittytune.core.DesktopNotifications
import com.alananasss.kittytune.core.PendingNavigation
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.ui.profile.releaseNoticesOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** "Just released: Habits", the words under the artist's name. */
internal fun ReleaseNews.sentence(): String =
    if (alone) str("release_notification_one", lead.title) else str("release_notification_more", releases.size, lead.title)

/** Runs [ReleaseWatch] for as long as the app does, window shown or in the tray; a click opens what came out. */
object ReleaseNotifier {
    private const val POLL_MS = 5 * 60_000L

    private val prefs by lazy { PlayerPreferences() }
    private val api by lazy { RetrofitClient.create() }
    private val watch by lazy {
        ReleaseWatch(
            page = { next -> if (next == null) api.getMyStream(limit = 20) else api.getStreamNextPage(next) },
            level = { api.releaseNoticesOf(it) },
            listened = { runCatching { api.getListenedTracks().use { listenedArtists(it.charStream()) } }.getOrNull() },
            load = prefs::getReleasesSeen,
            save = prefs::setReleasesSeen,
        )
    }
    private var token: String? = null
    private var myId = 0L

    suspend fun run() {
        while (true) {
            try {
                check()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No network: the next look goes back to where the last good one stopped.
            }
            delay(POLL_MS)
        }
    }

    private suspend fun check() {
        if (!prefs.getActivityNotificationsEnabled() || !prefs.getReleaseNotificationsEnabled()) return watch.forget()
        val session = TokenManager.getAccessToken()
        if (TokenManager.isGuestMode() || session.isNullOrBlank()) return
        val news = withContext(Dispatchers.IO) {
            if (session != token || myId == 0L) {
                myId = api.getMePreferMobile().id
                token = session
            }
            watch.check(myId)
        }
        news.forEach {
            DesktopNotifications.show(
                title = it.lead.artist,
                message = it.sentence(),
                icon = ActivityNotifier.avatarFile(it.lead.avatarUrl),
                onActivated = { PendingNavigation.go(it.destination) },
            )
        }
    }
}
