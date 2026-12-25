package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.data.LyricsMatcher
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.lyrics.clients.KuGouClient
import com.alananasss.kittytune.data.lyrics.clients.SimpMusicClient
import com.alananasss.kittytune.data.lyrics.providers.LyricsProviders
import com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider
import com.alananasss.kittytune.data.lyrics.providers.resolveYouTubeVideoId
import com.alananasss.kittytune.data.network.GeniusClient
import com.alananasss.kittytune.data.network.LrcLibClient
import com.alananasss.kittytune.data.network.LrcLibResponse
import com.alananasss.kittytune.data.network.MusixmatchClient
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The track a manual lyrics search is for, as far as the providers need to know it. */
internal data class LyricsSearchTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
)

/**
 * The lyrics search the user runs by hand: every source asked separately, so each one's results can be shown
 * as soon as they arrive instead of after the slowest source has answered.
 */
internal object ManualLyricsSearch {

    /** How long one source gets. Long enough for LrcLib on a bad day: the others are shown meanwhile. */
    const val PROVIDER_TIMEOUT_MS = 10_000L

    /** The sources to ask for [selection]: one source by name, or every enabled one, in the user's order. */
    fun providersFor(selection: String, prefs: PlayerPreferences): List<PreferredLyricsProvider> {
        if (!selection.equals(ALL, ignoreCase = true)) {
            return listOfNotNull(PreferredLyricsProvider.fromName(selection))
        }
        val all = (prefs.getLyricsProviderOrder() + PreferredLyricsProvider.entries).distinct()
        return all.filter { prefs.getLyricsProviderEnabled(it) }.ifEmpty { all }
    }

    suspend fun search(
        provider: PreferredLyricsProvider,
        query: String,
        track: LyricsSearchTrack,
    ): List<UnifiedLyricResult> {
        // The query as typed, then with its punctuation spaced and run-together words spelled out: "NEWYORK" found
        // nothing on LrcLib or Musixmatch and "NEW YORK" found it at once (issue #66).
        suspend fun searchAs(variant: String): List<UnifiedLyricResult> = runCatching {
            when (provider) {
                PreferredLyricsProvider.LRCLIB -> searchLrcLib(variant, track)
                PreferredLyricsProvider.GENIUS -> searchGenius(variant)
                PreferredLyricsProvider.MUSIXMATCH -> searchMusixmatch(variant)
                PreferredLyricsProvider.SIMPMUSIC -> searchSimpMusic(variant, track.durationMs)
                PreferredLyricsProvider.KUGOU -> searchKuGou(variant, track)
                else -> searchByTitle(provider, variant, track)
            }
        }.getOrDefault(emptyList())

        for (variant in LyricsMatcher.queryVariants(query, track.title)) {
            val found = searchAs(variant)
            if (found.isNotEmpty()) return found
        }
        // Nothing under any spelling of ours: the one Genius gives the title, which spells out run-together words.
        val respelled = com.alananasss.kittytune.data.lyrics.TitleSpellings.respelled(query) ?: return emptyList()
        return searchAs(respelled)
    }

    /**
     * [incoming] added to [current], with repeats dropped and the whole list ordered: the right song first,
     * then the best timings, then the closest match.
     *
     * LrcLib in particular holds the same song many times over, uploaded by different people with slightly
     * different lengths; only the entry closest to the track's length is kept for each title, artist and kind
     * of timing.
     */
    fun merge(
        current: List<UnifiedLyricResult>,
        incoming: List<UnifiedLyricResult>,
        target: LyricsMatcher.Target,
        activeKey: String? = null,
    ): List<UnifiedLyricResult> {
        val targetSec = target.durationMs / 1000.0
        val candidates = (current + incoming)
            .distinctBy { it.key }
            .groupBy { duplicateKey(it) }
            .values
            .map { copies ->
                copies.firstOrNull { it.key == activeKey } ?: copies.minBy { lengthMiss(it, targetSec) }
            }
        if (candidates.size < 2) return candidates

        class Scored(val result: UnifiedLyricResult) {
            val matchesSong = isAboutThisSong(result, target)
            val tier = syncTier(result)
            val score by lazy(LazyThreadSafetyMode.NONE) { rank(result, target) }
        }

        return candidates.map(::Scored)
            // Word timings first, then line timings, then plain text, whoever the source is; within a kind the
            // closest to this song. An unrelated song never outranks the right one by its timings alone.
            .sortedWith(
                compareByDescending<Scored> { it.matchesSong }
                    .thenByDescending { it.tier }
                    .thenByDescending { it.score },
            )
            .map { it.result }
    }

    fun syncTier(result: UnifiedLyricResult): Int = when {
        result.hasWordSync -> LyricsMatcher.SYNC_TIER_WORD
        result.hasLineSync -> LyricsMatcher.SYNC_TIER_LINE
        else -> LyricsMatcher.SYNC_TIER_PLAIN
    }

    fun cleanPreview(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        // TTML must be parsed as XML, not tag-stripped: its attributes span lines and the
        // unparsed markup would leak into the result list.
        if (LyricsUtils.looksLikeTtml(raw)) {
            val lines = LyricsUtils.parseTtml(raw, 0L)
                .asSequence()
                .map { it.text.trim() }
                .filter { it.isNotBlank() }
                .take(2)
                .toList()
            return lines.joinToString(" • ").ifBlank { null }
        }
        val lines = LyricsUtils.cleanPlainLyrics(raw).lines()
            .map { it.replace(Regex("<[^>]+>"), "").replace(Regex("""\(\d+:\d+\)"""), "").trim() }
            .filter { it.isNotBlank() && !it.startsWith("[") && !it.startsWith("{") }
            .take(2)
        return lines.joinToString(" • ").ifBlank { null }
    }

    const val ALL = "ALL"

    private fun duplicateKey(result: UnifiedLyricResult): String =
        listOf(
            result.provider,
            LyricsMatcher.normalize(result.name),
            LyricsMatcher.normalize(result.artistName),
            syncTier(result).toString(),
        ).joinToString("|")

    private fun lengthMiss(result: UnifiedLyricResult, targetSec: Double): Double =
        if (result.durationSec <= 0.0 || targetSec <= 0.0) Double.MAX_VALUE / 2
        else kotlin.math.abs(result.durationSec - targetSec)

    private fun isAboutThisSong(result: UnifiedLyricResult, target: LyricsMatcher.Target): Boolean =
        LyricsMatcher.titleSimilarity(result.name, target) >= LyricsMatcher.CONFIDENT_MATCH

    /** Sure enough to be used without asking: this song's title, and its length when both lengths are known. */
    fun isConfidentMatch(result: UnifiedLyricResult, target: LyricsMatcher.Target): Boolean {
        if (!isAboutThisSong(result, target)) return false
        val targetSec = target.durationMs / 1000.0
        return result.durationSec <= 0.0 || targetSec <= 0.0 || lengthMiss(result, targetSec) <= MAX_LENGTH_MISS_SEC
    }

    /** Further off the track's length than this, a timed copy is probably another cut of the song. */
    private const val MAX_LENGTH_MISS_SEC = 6.0

    private fun rank(result: UnifiedLyricResult, target: LyricsMatcher.Target): Float {
        val score = LyricsMatcher.score(result.name, result.artistName, result.durationSec, target)
        val titleSimilarity = LyricsMatcher.titleSimilarity(result.name, target)
        return LyricsMatcher.rank(syncTier(result), score, titleSimilarity)
    }

    /** What timings [raw] really has, read from the parsed lines rather than guessed from its characters. */
    private fun timingsOf(raw: String, durationMs: Long): Pair<Boolean, Boolean> {
        val lines = LyricsUtils.parseLyricsContent(raw, durationMs)
        return lines.isNotEmpty() to lines.any { it.words.size > 1 }
    }

    private suspend fun searchLrcLib(query: String, track: LyricsSearchTrack): List<UnifiedLyricResult> =
        searchLrcLibWithFallbacks(
            query = query,
            track = track,
            searchByQuery = { q -> runCatching { LrcLibClient.api.searchLyrics(q) }.getOrDefault(emptyList()) },
            searchStructured = { trackName, artistName ->
                runCatching { LrcLibClient.api.searchLyricsStructured(trackName, artistName) }.getOrDefault(emptyList())
            },
        ).map { hit ->
            val parsed = LyricsUtils.parseLrcLibPayload(hit, track.durationMs)
            val plainPreview = parsed.plain ?: parsed.rawContent?.takeUnless { LyricsUtils.isYamlContent(it) }
            UnifiedLyricResult(
                id = hit.id.toString(),
                name = hit.trackName?.takeIf { it.isNotBlank() } ?: hit.name,
                artistName = hit.artistName,
                albumName = hit.albumName,
                durationSec = hit.duration,
                hasLineSync = parsed.lines.isNotEmpty(),
                hasWordSync = parsed.lines.any { it.words.isNotEmpty() },
                provider = "LRCLIB",
                rawContent = parsed.rawContent,
                previewText = plainPreview?.let { cleanPreview(it) }.orEmpty(),
            )
        }

    /**
     * LrcLib's `/api/search?q=` uses strict token matching: a SoundCloud uploader handle, bracketed
     * video tag, or `Artist - Title` dash inside a manual query can return zero rows even when the
     * song exists. Falls back through cleaned/structured queries before dropping uploader noise.
     */
    internal suspend fun searchLrcLibWithFallbacks(
        query: String,
        track: LyricsSearchTrack,
        searchByQuery: suspend (String) -> List<LrcLibResponse>,
        searchStructured: suspend (trackName: String, artistName: String) -> List<LrcLibResponse>,
    ): List<LrcLibResponse> {
        val direct = searchByQuery(query)
        if (direct.isNotEmpty()) return direct

        val tried = hashSetOf(query)
        val cleanedQuery = LyricsMatcher.cleanNoiseAndBrackets(query)
        if (cleanedQuery.isNotBlank() && tried.add(cleanedQuery)) {
            val hits = searchByQuery(cleanedQuery)
            if (hits.isNotEmpty()) return hits
        }

        val variantSeed = cleanedQuery.ifBlank { query }
        for (variant in LyricsMatcher.queryVariants(variantSeed, track.title)) {
            if (!tried.add(variant)) continue
            val hits = searchByQuery(variant)
            if (hits.isNotEmpty()) return hits
        }

        val (qArtist, qTitle) = LyricsMatcher.splitArtistAndTitle(query, "")
        if (qArtist.isNotBlank() && qTitle.isNotBlank() && qTitle != query) {
            val forward = searchStructured(qTitle, qArtist)
            if (forward.isNotEmpty()) return forward
            val reversed = searchStructured(qArtist, qTitle)
            if (reversed.isNotEmpty()) return reversed
        }

        if (track.title.isNotBlank()) {
            val (parsedArtist, parsedTitle) = LyricsMatcher.splitArtistAndTitle(track.title, track.artist)
            val cleanTitle = LyricsMatcher.cleanNoiseAndBrackets(parsedTitle).ifBlank { parsedTitle }
            val normQuery = LyricsMatcher.normalize(query)
            val normUploader = LyricsMatcher.normalize(track.artist)
            val normTrackTitle = LyricsMatcher.normalize(cleanTitle)
            val matchesTrackContext = (normUploader.isNotEmpty() && normUploader in normQuery) ||
                (normTrackTitle.isNotEmpty() && normTrackTitle in normQuery)

            if (matchesTrackContext && cleanTitle.isNotBlank()) {
                val splitArtists = (
                    LyricsMatcher.artistSegments(parsedArtist) +
                        LyricsMatcher.artistSegments(track.artist)
                    ).filter { it.isNotBlank() }
                val trackTarget = LyricsMatcher.Target(
                    title = cleanTitle,
                    artist = parsedArtist.ifBlank { track.artist },
                    durationMs = track.durationMs,
                    alternativeTitles = listOfNotNull(track.title, parsedTitle).filter { it.isNotBlank() },
                    alternativeArtists = (listOfNotNull(parsedArtist, track.artist).filter { it.isNotBlank() } + splitArtists).distinct(),
                )
                val artistCandidates = (listOf(parsedArtist) + splitArtists)
                    .filter { it.isNotBlank() }
                    .distinct()
                for (artistCand in artistCandidates) {
                    val structured = searchStructured(cleanTitle, artistCand)
                    if (structured.isNotEmpty()) return structured
                }
                val titleHits = searchByQuery(cleanTitle)
                val matchedTitleHits = titleHits.filter { hit ->
                    val hitTitle = hit.trackName?.takeIf { it.isNotBlank() } ?: hit.name
                    LyricsMatcher.isAcceptable(hitTitle, hit.artistName, trackTarget)
                }
                if (matchedTitleHits.isNotEmpty()) return matchedTitleHits
                if (titleHits.isNotEmpty()) return titleHits
            }
        }

        return emptyList()
    }

    private suspend fun searchKuGou(query: String, track: LyricsSearchTrack): List<UnifiedLyricResult> {
        val (parsedArtist, parsedTitle) = LyricsMatcher.splitArtistAndTitle(track.title, track.artist)
        val matchesCurrentTrack = LyricsMatcher.normalize(query) == LyricsMatcher.normalize("$parsedTitle $parsedArtist")
        val target = LyricsMatcher.Target(
            title = if (matchesCurrentTrack) parsedTitle else query,
            artist = if (matchesCurrentTrack) parsedArtist else "",
            durationMs = track.durationMs,
        )
        val pairs = if (matchesCurrentTrack) {
            LyricsMatcher.generateCandidatePairs(parsedTitle, parsedArtist)
        } else {
            LyricsMatcher.generateCandidatePairs(query, track.artist)
        }.take(3)
        for ((candTitle, candArtist) in pairs) {
            if (candTitle.isBlank()) continue
            val match = KuGouClient.searchMatch(
                title = candTitle,
                artist = candArtist,
                durationSeconds = (track.durationMs / 1000L).toInt(),
                target = if (matchesCurrentTrack) target else null,
            ).getOrNull() ?: continue
            val lines = LyricsUtils.parseLyricsContent(match.lyrics, track.durationMs)
            return listOf(
                UnifiedLyricResult(
                    id = "${match.title}|${match.artist}|${match.durationSec}",
                    name = match.title.ifBlank { candTitle },
                    artistName = match.artist.ifBlank { candArtist },
                    albumName = track.album,
                    durationSec = if (match.durationSec > 0.0) match.durationSec else track.durationMs / 1000.0,
                    hasLineSync = lines.isNotEmpty(),
                    hasWordSync = lines.any { it.words.size > 1 },
                    provider = PreferredLyricsProvider.KUGOU.displayName,
                    rawContent = match.lyrics,
                    previewText = cleanPreview(match.lyrics),
                )
            )
        }
        return emptyList()
    }

    private suspend fun searchGenius(query: String): List<UnifiedLyricResult> =
        GeniusClient.search(query).map {
            UnifiedLyricResult(
                id = it.id.toString(),
                name = it.title ?: "",
                artistName = it.artist,
                albumName = it.releaseDate,
                durationSec = 0.0,
                hasLineSync = false,
                hasWordSync = false,
                provider = "GENIUS",
            )
        }

    private suspend fun searchMusixmatch(query: String): List<UnifiedLyricResult> =
        MusixmatchClient.search(query).map {
            UnifiedLyricResult(
                id = it.trackId.toString(),
                name = it.trackName,
                artistName = it.artistName,
                albumName = it.albumName,
                durationSec = it.trackLength.toDouble(),
                hasLineSync = it.hasSubtitles == 1,
                hasWordSync = it.hasRichSync == 1,
                provider = "MUSIXMATCH",
            )
        }

    internal suspend fun searchSimpMusic(
        query: String,
        durationMs: Long,
        target: LyricsMatcher.Target? = null,
        videoId: String? = null,
    ): List<UnifiedLyricResult> = coroutineScope {
        val preferredId = videoId?.trim().orEmpty()
        val resolvedVideoId = when {
            preferredId.length == 11 && preferredId.matches(Regex("^[a-zA-Z0-9_-]{11}$")) -> preferredId
            videoId != null && target != null -> resolveYouTubeVideoId(
                fallbackId = preferredId,
                title = target.title,
                artist = target.artist,
                durationSec = (durationMs / 1000L).toInt(),
            )
            else -> null
        }
        if (resolvedVideoId != null) {
            val raw = SimpMusicClient.getLyrics(
                videoId = resolvedVideoId,
                duration = (durationMs / 1000L).toInt(),
            ).getOrNull()
            if (!raw.isNullOrBlank()) {
                val lines = LyricsUtils.parseLyricsContent(raw, durationMs)
                if (lines.isNotEmpty() || !LyricsUtils.looksLikeTtml(raw)) {
                    return@coroutineScope listOf(
                        UnifiedLyricResult(
                            id = resolvedVideoId,
                            name = target?.title?.ifBlank { query } ?: query,
                            artistName = target?.artist.orEmpty(),
                            albumName = null,
                            durationSec = durationMs / 1000.0,
                            hasLineSync = lines.isNotEmpty(),
                            hasWordSync = lines.any { it.words.size > 1 },
                            provider = "SIMPMUSIC",
                            rawContent = raw,
                            previewText = cleanPreview(raw),
                        ),
                    )
                }
            }
        }

        val candidateQueries = LyricsMatcher.queryVariants(query, target?.title.orEmpty())
        val recordings = candidateQueries.firstNotNullOfOrNull { q ->
            SimpMusicClient.search(q)
                .filter { hit ->
                    !hit.videoId.isNullOrBlank() && (target == null ||
                        (LyricsMatcher.isAcceptable(hit.title, hit.artist, target) &&
                            LyricsMatcher.durationMatches((hit.duration ?: 0).toDouble(), durationMs)))
                }
                .distinctBy { it.videoId }
                .takeIf { it.isNotEmpty() }
        } ?: emptyList()
        recordings.take(if (videoId != null) 1 else 3).map { hit ->
            async {
                val videoId = requireNotNull(hit.videoId)
                val raw = SimpMusicClient.lyricsText(hit)
                    ?: SimpMusicClient.getLyricsByVideoId(videoId)
                        .sortedBy { kotlin.math.abs((it.duration ?: 0) - (hit.duration ?: 0)) }
                        .firstNotNullOfOrNull(SimpMusicClient::lyricsText)
                    ?: return@async null
                val lines = LyricsUtils.parseLyricsContent(raw, durationMs)
                if (lines.isEmpty() && LyricsUtils.looksLikeTtml(raw)) return@async null
                UnifiedLyricResult(
                    id = videoId,
                    name = hit.title ?: query,
                    artistName = hit.artist.orEmpty(),
                    albumName = hit.album,
                    durationSec = (hit.duration ?: 0).toDouble(),
                    hasLineSync = lines.isNotEmpty(),
                    hasWordSync = lines.any { it.words.size > 1 },
                    provider = "SIMPMUSIC",
                    rawContent = raw,
                    previewText = cleanPreview(raw),
                )
            }
        }.awaitAll().filterNotNull()
    }

    /**
     * Sources that look a song up by title and artist rather than search: the query is split into the
     * likely pairs and the first pair that finds anything wins.
     */
    private suspend fun searchByTitle(
        provider: PreferredLyricsProvider,
        query: String,
        track: LyricsSearchTrack,
    ): List<UnifiedLyricResult> {
        val source = LyricsProviders.all[provider] ?: return emptyList()
        val (artist, title) = LyricsMatcher.splitArtistAndTitle(track.title, track.artist)
        val matchesCurrentTrack = LyricsMatcher.normalize(query) == LyricsMatcher.normalize("$title $artist")
        val pairs = if (matchesCurrentTrack) LyricsMatcher.generateCandidatePairs(title, artist)
            else LyricsMatcher.generateCandidatePairs(query, track.artist)
        for ((title, artist) in pairs.distinct()) {
            if (title.isBlank()) continue
            val raw = source.getLyrics(
                id = track.id,
                title = title,
                artist = artist,
                album = track.album,
                duration = (track.durationMs / 1000L).toInt(),
            ).getOrNull()?.takeIf { it.isNotBlank() } ?: continue
            if (LyricsUtils.looksLikeTtml(raw) && LyricsUtils.parseLyricsContent(raw, track.durationMs).isEmpty()) continue
            val (lineSync, wordSync) = timingsOf(raw, track.durationMs)
            return listOf(
                UnifiedLyricResult(
                    id = query,
                    name = title,
                    artistName = artist.ifBlank { track.artist },
                    albumName = track.album,
                    durationSec = track.durationMs / 1000.0,
                    hasLineSync = lineSync,
                    hasWordSync = wordSync,
                    provider = provider.displayName,
                    rawContent = raw,
                    previewText = cleanPreview(raw),
                )
            )
        }
        return emptyList()
    }
}
