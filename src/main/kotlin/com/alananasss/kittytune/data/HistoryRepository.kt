package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.HistoryItem
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object HistoryRepository {
    private val dao get() = AppDatabase.downloadDao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init() {
        // Database is initialized globally; nothing to wire here.
    }

    /** Matches current and legacy saved titles for the Likes collection across locales. */
    fun isLikesEntry(id: String, title: String, numericId: Long = 0L): Boolean =
        id == "likes" || numericId == -1L || id == "pin_likes" ||
            title.equals(str("lib_liked_tracks"), ignoreCase = true) ||
            title.equals(str("history_title_likes"), ignoreCase = true) ||
            title.equals("Titres Likés", ignoreCase = true) ||
            title.equals("Liked Tracks", ignoreCase = true) ||
            title.equals("Любимые треки", ignoreCase = true)

    fun addToHistory(track: Track) {
        // "Pause listening history" silences every row written here while it is on.
        if (com.alananasss.kittytune.data.local.PlayerPreferences().getPauseListenHistory()) return
        scope.launch {
            val safeSource = (track.source as? String) ?: "soundcloud"

            val item = HistoryItem(
                id = "track:${track.id}",
                numericId = track.id,
                title = track.title ?: str("history_untitled_track"),
                subtitle = track.displayArtist.ifBlank { track.user?.username.orEmpty() }.ifBlank { str("history_unknown_artist") },
                imageUrl = track.fullResArtwork,
                type = "TRACK",
                isVerified = track.user?.verified == true,
                source = safeSource,
                originalUrl = track.permalinkUrl
            )
            dao.insertHistory(item)
        }
    }

    fun addToHistory(playlist: Playlist, isStation: Boolean = false, isProfile: Boolean = false) {
        // "Pause listening history" silences every row written here while it is on.
        if (com.alananasss.kittytune.data.local.PlayerPreferences().getPauseListenHistory()) return
        if ((playlist.id == 0L && playlist.permalinkUrl.isNullOrBlank() && playlist.urn.isNullOrBlank()) || playlist.title.equals(
                "history",
                ignoreCase = true
            ) || playlist.permalinkUrl == "history"
        ) {
            return
        }
        scope.launch {
            val isYoutubeRadio = playlist.permalinkUrl?.startsWith("yt_radio:") == true
            val rawNav = playlist.permalinkUrl ?: playlist.urn ?: ""
            val isSpotifyArtist = isProfile && (rawNav.contains("spotify") || rawNav.startsWith("spotify_artist:"))
            val isSpotifyRadio = isStation && (rawNav.contains("spotify") || rawNav.startsWith("spotify_radio:"))
            val isSpotifyItem = rawNav.contains("spotify") || rawNav.startsWith("spotify_")

            val (stringId, type) = when {
                isSpotifyArtist -> {
                    "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(rawNav)}" to "PROFILE"
                }
                isSpotifyRadio -> {
                    "spotify_radio:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(rawNav)}" to "STATION"
                }
                isSpotifyItem -> {
                    val clean = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(rawNav)
                    if (rawNav.contains("album")) "spotify:album:$clean" to "PLAYLIST"
                    else "spotify:playlist:$clean" to "PLAYLIST"
                }
                isProfile -> "profile:${playlist.id}" to "PROFILE"
                isYoutubeRadio -> playlist.permalinkUrl!! to "STATION"
                isStation -> "station:${playlist.id}" to "STATION"
                playlist.id == -1L -> "likes" to "PLAYLIST"
                playlist.id == -2L -> "downloads" to "PLAYLIST"
                playlist.id < 0 -> "playlist:${playlist.id}" to "PLAYLIST"
                else -> "playlist:${playlist.id}" to "PLAYLIST"
            }

            val finalSubtitle = when {
                isProfile -> str("history_type_artist")
                isYoutubeRadio -> "YouTube"
                isSpotifyRadio || isSpotifyItem -> "Spotify"
                isStation -> playlist.user?.username ?: str("history_type_station")
                playlist.id == -1L || playlist.id == -2L -> str("history_source_library")
                playlist.id < 0 -> str("history_type_local_playlist")
                else -> playlist.user?.username ?: str("history_source_soundcloud")
            }

            val finalTitle = when (playlist.id) {
                -1L -> str("history_title_likes")
                -2L -> str("history_title_downloads")
                else -> playlist.title ?: str("history_default_playlist_title")
            }

            val finalArtwork = if (playlist.id == -1L || stringId == "likes" || playlist.id == -2L || stringId == "downloads") "" else playlist.fullResArtwork

            val item = HistoryItem(
                id = stringId,
                numericId = playlist.id,
                title = finalTitle,
                subtitle = finalSubtitle,
                imageUrl = finalArtwork,
                type = type,
                isVerified = playlist.user?.verified == true
            )
            dao.insertHistory(item)
        }
    }

    fun removeFromHistory(playlistId: Long) {
        scope.launch {
            dao.deleteHistoryItem("playlist:$playlistId")
            dao.deleteHistoryItem("station:$playlistId")
        }
    }

    fun getHistory() = dao.getHistoryUnlimited()

    suspend fun insertHistoryList(items: List<com.alananasss.kittytune.data.local.HistoryItem>) {
        dao.insertHistoryList(items)
    }

    fun clearAllHistory() {
        scope.launch { dao.clearHistory() }
    }

    fun clearTracksHistory() {
        scope.launch { dao.clearTracksHistory() }
    }

    fun clearContextsHistory() {
        scope.launch { dao.clearContextsHistory() }
    }
}
