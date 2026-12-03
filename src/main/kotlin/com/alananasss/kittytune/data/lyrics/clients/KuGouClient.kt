package com.alananasss.kittytune.data.lyrics.clients

import com.alananasss.kittytune.data.LyricsMatcher
import com.github.houbb.opencc4j.util.ZhConverterUtil
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.ContentType
import io.ktor.http.encodeURLParameter
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.decodeBase64String
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** Android's KuGou lookup, originally derived from ViMusic through InnerTune. */
internal object KuGouClient {
    internal data class Match(
        val title: String,
        val artist: String,
        val durationSec: Double,
        val lyrics: String,
        val metadataVerified: Boolean,
    )

    private val client by lazy {
        HttpClient(OkHttp) {
            expectSuccess = true
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 15_000
            }
            install(ContentNegotiation) {
                val parser = Json { ignoreUnknownKeys = true }
                json(parser)
                json(parser, ContentType.Text.Html)
                json(parser, ContentType.Text.Plain)
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
        }
    }

    suspend fun getLyrics(title: String, artist: String, durationSeconds: Int): Result<String> =
        searchMatch(title, artist, durationSeconds).map { it.lyrics }

    suspend fun searchMatch(
        title: String,
        artist: String,
        durationSeconds: Int,
        target: LyricsMatcher.Target? = null,
    ): Result<Match> {
        val song = title.replace(titleAsides, "").trim()
        val performer = artist.replace(", ", "、").replace(" & ", "、").replace("和", "、")
            .replace(".", "").replace(artistAsides, "").trim()
        val keyword = "$song - $performer".encodeURLParameter(spaceToPlus = false)
        val matchTarget = target ?: LyricsMatcher.Target(
            title = title,
            artist = artist,
            durationMs = durationSeconds.coerceAtLeast(0) * 1000L,
        )
        return try {
            val hits = filterAcceptableSongHits(searchSongs(keyword), durationSeconds, matchTarget)
            var picked: Pair<Candidate, Pair<String, String>>? = null
            for (hit in hits) {
                val cand = pickBestCandidate(
                    candidates = findCandidates(hash = hit.hash),
                    durationSeconds = durationSeconds,
                    target = matchTarget,
                    fallbackTitle = hit.resolvedTitle,
                    fallbackArtist = hit.resolvedArtist,
                    fallbackDurationSec = hit.duration.toDouble(),
                )
                if (cand != null) {
                    picked = cand
                    break
                }
            }
            if (picked == null) {
                picked = pickBestCandidate(
                    candidates = findCandidates(keyword = keyword, durationSeconds = durationSeconds),
                    durationSeconds = durationSeconds,
                    target = matchTarget,
                )
            }
            val (candidate, candMeta) = picked ?: error("No KuGou lyrics candidate")
            val raw = download(candidate).decodeBase64String()
            val headerTitle = lrcTitleRegex.find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val headerArtist = lrcArtistRegex.find(raw)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val resolvedTitle = candMeta.first.ifBlank { headerTitle }
            val resolvedArtist = candMeta.second.ifBlank { headerArtist }
            if (resolvedTitle.isNotBlank() && !LyricsMatcher.isAcceptable(resolvedTitle, resolvedArtist, matchTarget)) {
                error("KuGou candidate metadata rejected: $resolvedTitle - $resolvedArtist")
            }
            val lines = normalize(raw, song, performer) ?: error("No synced KuGou lyrics")
            val candDurSec = candidateDurationSec(candidate)
            Result.success(
                Match(
                    title = resolvedTitle.ifBlank { song },
                    artist = resolvedArtist.ifBlank { performer },
                    durationSec = if (candDurSec > 0.0) candDurSec else durationSeconds.coerceAtLeast(0).toDouble(),
                    lyrics = lines,
                    metadataVerified = resolvedTitle.isNotBlank(),
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    private suspend fun searchSongs(keyword: String): List<SongHit> =
        client.get("https://mobileservice.kugou.com/api/v3/search/song") {
            parameter("version", 9108)
            parameter("plat", 0)
            parameter("pagesize", 8)
            parameter("showtype", 0)
            url.encodedParameters.append("keyword", keyword)
        }.body<SongSearch>().data.info

    private suspend fun findCandidates(hash: String? = null, keyword: String? = null, durationSeconds: Int = 0): List<Candidate> =
        client.get("https://lyrics.kugou.com/search") {
            parameter("ver", 1)
            parameter("man", "yes")
            parameter("client", "pc")
            if (hash != null) parameter("hash", hash)
            if (keyword != null) url.encodedParameters.append("keyword", keyword)
            if (durationSeconds > 0) parameter("duration", durationSeconds * 1_000L)
        }.body<LyricsSearch>().candidates

    private suspend fun download(candidate: Candidate): String =
        client.get("https://lyrics.kugou.com/download") {
            parameter("fmt", "lrc")
            parameter("charset", "utf8")
            parameter("client", "pc")
            parameter("ver", 1)
            parameter("id", candidate.id)
            parameter("accesskey", candidate.accesskey)
        }.body<LyricsDownload>().content

    private fun normalize(raw: String, title: String, artist: String): String? {
        val timed = raw.replace("&apos;", "'").lines().filter { it matches timedLine }
        val header = timed.take(31).indexOfLast { it matches creditLine }
        val afterHeader = timed.drop(header + 1)
        val footer = (29 until afterHeader.size).firstOrNull { afterHeader[it] matches creditLine }
        val lines = footer?.let(afterHeader::take) ?: afterHeader
        val first = lines.firstOrNull()?.takeUnless { "纯音乐，请欣赏" in it } ?: return null
        val heading = ZhConverterUtil.toSimple(first)
        val credits = listOf(title) + artist.split('、')
        val lyrics = if (credits.any { it.isNotBlank() && ZhConverterUtil.toSimple(it) in heading }) {
            lines.drop(1)
        } else lines
        return lyrics.joinToString("\n").takeIf { it.isNotBlank() }
    }

    internal fun filterAcceptableSongHits(
        hits: List<SongHit>,
        durationSeconds: Int,
        target: LyricsMatcher.Target,
    ): List<SongHit> = hits.asSequence()
        .filter { it.hash.isNotBlank() }
        .filter { durationSeconds <= 0 || it.duration <= 0 || abs(it.duration - durationSeconds) <= MAX_DURATION_DELTA_SEC }
        .filter { hit ->
            val hitTitle = hit.resolvedTitle
            hitTitle.isBlank() || LyricsMatcher.isAcceptable(hitTitle, hit.resolvedArtist, target)
        }
        .sortedByDescending { hit ->
            val hitTitle = hit.resolvedTitle
            if (hitTitle.isBlank()) 0f
            else LyricsMatcher.score(hitTitle, hit.resolvedArtist, hit.duration.toDouble(), target)
        }
        .toList()

    internal fun pickBestCandidate(
        candidates: List<Candidate>,
        durationSeconds: Int,
        target: LyricsMatcher.Target,
        fallbackTitle: String = "",
        fallbackArtist: String = "",
        fallbackDurationSec: Double = 0.0,
    ): Pair<Candidate, Pair<String, String>>? = candidates.asSequence()
        .filter { it.id != 0L && it.accesskey.isNotBlank() }
        .mapNotNull { cand ->
            val candDurationSec = candidateDurationSec(cand).takeIf { it > 0.0 } ?: fallbackDurationSec
            if (durationSeconds > 0 && candDurationSec > 0.0 && abs(candDurationSec - durationSeconds) > MAX_DURATION_DELTA_SEC) {
                return@mapNotNull null
            }
            val candTitle = cand.song.trim().ifBlank { fallbackTitle }
            val candArtist = cand.singer.trim().ifBlank { fallbackArtist }
            if (candTitle.isNotBlank() && !LyricsMatcher.isAcceptable(candTitle, candArtist, target)) {
                return@mapNotNull null
            }
            val score = if (candTitle.isNotBlank()) {
                LyricsMatcher.score(candTitle, candArtist, candDurationSec, target)
            } else {
                0f
            }
            Triple(cand, candTitle to candArtist, score)
        }
        .maxByOrNull { it.third }
        ?.let { it.first to it.second }

    private fun candidateDurationSec(candidate: Candidate): Double =
        when {
            candidate.duration >= 1_000L -> candidate.duration / 1000.0
            candidate.duration > 0L -> candidate.duration.toDouble()
            else -> 0.0
        }

    private const val MAX_DURATION_DELTA_SEC = 8
    private val titleAsides = Regex("""\(.*\)|（.*）|「.*」|『.*』|<.*>|《.*》|〈.*〉|＜.*＞""")
    private val artistAsides = Regex("""\(.*\)|（.*）""")
    private val timedLine = Regex("""\[\d\d:\d\d\.\d{2,3}\].*""")
    private val creditLine = Regex(""".+].+[:：].+""")
    private val lrcTitleRegex = Regex("""(?im)^\[ti:([^\]]*)]""")
    private val lrcArtistRegex = Regex("""(?im)^\[ar:([^\]]*)]""")

    @Serializable private data class SongSearch(val data: SongData = SongData())
    @Serializable private data class SongData(val info: List<SongHit> = emptyList())
    @Serializable
    internal data class SongHit(
        val duration: Int = 0,
        val hash: String = "",
        val songname: String = "",
        val singername: String = "",
        val filename: String = "",
    ) {
        val resolvedTitle: String
            get() = songname.trim().ifBlank {
                if (" - " in filename) filename.substringAfter(" - ").trim() else ""
            }

        val resolvedArtist: String
            get() = singername.trim().ifBlank {
                if (" - " in filename) filename.substringBefore(" - ").trim() else ""
            }
    }
    @Serializable private data class LyricsSearch(val candidates: List<Candidate> = emptyList())
    @Serializable
    internal data class Candidate(
        val id: Long = 0L,
        val accesskey: String = "",
        val song: String = "",
        val singer: String = "",
        val duration: Long = 0L,
    )
    @Serializable private data class LyricsDownload(val content: String)
}
