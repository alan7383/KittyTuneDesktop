package com.alananasss.kittytune.data.lyrics.providers

import com.alananasss.kittytune.data.lyrics.clients.BetterLyricsClient
import com.alananasss.kittytune.data.lyrics.clients.KuGouClient
import com.alananasss.kittytune.data.lyrics.clients.MegalobizClient
import com.alananasss.kittytune.data.lyrics.clients.PaxsenixClient
import com.alananasss.kittytune.data.lyrics.clients.SimpMusicClient
import com.alananasss.kittytune.data.lyrics.clients.UnisonClient
import com.alananasss.kittytune.data.lyrics.clients.YouLyPlusClient
import com.alananasss.kittytune.data.network.GeniusClient
import com.alananasss.kittytune.data.network.LrcLibClient
import com.alananasss.kittytune.data.network.MusixmatchClient
import com.alananasss.kittytune.data.LyricsMatcher
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.zionhuang.innertube.YouTube
import com.zionhuang.innertube.models.SongItem
import java.util.Locale
import kotlin.math.abs

/** Returns a valid 11-char YouTube video ID for [title]+[artist], or null if search fails. */
internal suspend fun resolveYouTubeVideoId(
    fallbackId: String,
    title: String,
    artist: String,
    durationSec: Int,
): String? {
    val isYtId = fallbackId.length == 11 && fallbackId.matches(Regex("^[a-zA-Z0-9_-]{11}$"))
    if (isYtId) return fallbackId
    if (title.isBlank()) return null

    val query = if (artist.isNotBlank()) "$title $artist" else title
    val target = LyricsMatcher.Target(
        title = title,
        artist = artist,
        durationMs = durationSec * 1000L,
    )
    return runCatching {
        val songs = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
            .getOrNull()?.items
            ?.filterIsInstance<SongItem>()
            ?: return@runCatching null
        if (songs.isEmpty()) return@runCatching null
        songs.minByOrNull { song ->
            val score = LyricsMatcher.score(
                song.title, song.artists.joinToString(", ") { it.name },
                (song.duration ?: 0).toDouble(), target
            )
            val durDiff = if (durationSec > 0 && (song.duration ?: 0) > 0)
                abs((song.duration ?: 0) - durationSec).toFloat() else 0f
            -score + durDiff * 0.001f
        }?.id
    }.getOrNull()
}

object BetterLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.BETTER_LYRICS
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = BetterLyricsClient.getLyrics(title = title, artist = artist, album = album, durationSeconds = duration)
}

object BetterLyricsPortatoProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.BETTER_LYRICS_PORTATO
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = BetterLyricsClient.getPortatoLyrics(title = title, artist = artist, album = album, durationSeconds = duration)
}

object YouLyPlusLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.YOULY_PLUS
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = YouLyPlusClient.getLyrics(title = title, artist = artist, album = album, durationSeconds = duration)
}

object LrcLibLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.LRCLIB
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = runCatching {
        val direct = runCatching {
            LrcLibClient.api.getLyrics(
                trackName = title,
                artistName = artist,
                duration = duration.toLong(),
            )
        }.getOrNull()

        val durationMs = duration * 1000L
        val directLyrics = direct?.let { LyricsUtils.parseLrcLibPayload(it, durationMs).rawContent }
        if (directLyrics != null) return@runCatching directLyrics

        val search = LrcLibClient.api.searchLyrics("$artist $title".trim())
        val match = search.firstOrNull() ?: throw IllegalStateException("Lyrics not found on LrcLib")
        LyricsUtils.parseLrcLibPayload(match, durationMs).rawContent
            ?: throw IllegalStateException("Lyrics not found on LrcLib")
    }
}

object KuGouLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.KUGOU
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = KuGouClient.getLyrics(title, artist, duration)
}

object MegalobizLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.MEGALOBIZ
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = MegalobizClient.getLyrics(title = title, artist = artist)
}

object SimpMusicLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.SIMPMUSIC
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = runCatching {
        val ytId = resolveYouTubeVideoId(id, title, artist, duration)
        if (ytId != null) {
            SimpMusicClient.getLyrics(videoId = ytId, duration = duration)
                .getOrNull()
                ?.let { return@runCatching it }
        }
        // A SoundCloud/local track has no YouTube ID: fall back to SimpMusic's search, bounded to one lookup.
        SimpMusicClient.getLyrics(
            title = title,
            artist = artist,
            duration = duration,
        ).getOrThrow()
    }
}

object UnisonLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.UNISON
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = UnisonClient.getLyrics(videoId = id, title = title, artist = artist, album = album, durationSeconds = duration)
}

object PaxsenixAppleMusicLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.PAXSENIX_APPLE_MUSIC
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = PaxsenixClient.getAppleMusicLyrics(title, artist, duration)
}

object PaxsenixSpotifyLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.PAXSENIX_SPOTIFY
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = PaxsenixClient.getSpotifyLyrics(title, artist, duration)
}

object PaxsenixMusixmatchLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.PAXSENIX_MUSIXMATCH
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = PaxsenixClient.getMusixmatchLyrics(title, artist, duration)
}

object YouTubeSubtitleLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.YOUTUBE_SUBTITLE
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = runCatching {
        val ytId = resolveYouTubeVideoId(id, title, artist, duration)
            ?: throw IllegalStateException("Could not resolve YouTube video ID")
        YouTube.transcript(ytId).getOrThrow()
    }
}

object MusixmatchLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.MUSIXMATCH
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = runCatching {
        val query = "$artist $title".trim()
        val results = MusixmatchClient.search(query)
        val pick = results.firstOrNull() ?: throw IllegalStateException("Song not found on Musixmatch")
        val data = MusixmatchClient.getLyricsData(
            pick.trackId,
            (duration * 1000L).coerceAtLeast(0L),
        )
        if (data.first.isNotEmpty()) {
            data.first.joinToString("\n") { line ->
                val min = line.startTime / 60000L
                val sec = (line.startTime % 60000L) / 1000L
                val ms = (line.startTime % 1000L) / 10L
                val time = String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, ms)
                "$time${line.text}"
            }
        } else {
            data.second ?: throw IllegalStateException("Lyrics unavailable from Musixmatch")
        }
    }
}

object GeniusLyricsProvider : LyricsProvider {
    override val id = PreferredLyricsProvider.GENIUS
    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = runCatching {
        val query = "$artist $title".trim()
        val pick = GeniusClient.search(query).firstOrNull() ?: throw IllegalStateException("Song not found on Genius")
        GeniusClient.lyrics(pick.id) ?: throw IllegalStateException("Lyrics unavailable on Genius")
    }
}

object LyricsProviders {
    val all: Map<PreferredLyricsProvider, LyricsProvider> = listOf(
        BetterLyricsProvider,
        BetterLyricsPortatoProvider,
        YouLyPlusLyricsProvider,
        LrcLibLyricsProvider,
        KuGouLyricsProvider,
        MegalobizLyricsProvider,
        SimpMusicLyricsProvider,
        UnisonLyricsProvider,
        PaxsenixAppleMusicLyricsProvider,
        PaxsenixSpotifyLyricsProvider,
        PaxsenixMusixmatchLyricsProvider,
        YouTubeSubtitleLyricsProvider,
        MusixmatchLyricsProvider,
        GeniusLyricsProvider,
    ).associateBy { it.id }

    fun get(id: PreferredLyricsProvider): LyricsProvider? = all[id]
}
