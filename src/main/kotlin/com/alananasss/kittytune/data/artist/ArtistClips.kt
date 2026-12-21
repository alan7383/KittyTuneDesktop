package com.alananasss.kittytune.data.artist

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.lyrics.GeniusVoices
import com.alananasss.kittytune.data.network.ProxyManager
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** A music video on YouTube. */
data class Clip(
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnailUrl: String?,
    val durationSec: Long,
    val viewCount: Long,
    val publishedAtMs: Long = 0L,
)

/**
 * An artist's music videos from YouTube, for watching on their page without leaving the app (tester's list, 5.5).
 *
 * A search for the artist's videos returns everyone who sings with them, covers them or reacts to them, so only
 * videos the artist uploaded, or whose title starts with their name, are kept. Lyric videos, audio uploads and
 * teasers are left out: they are not clips.
 *
 * A duo's page is named for both ("Kai Angel & 9mice", "A / B", "A + B"), and a search for that name finds only
 * what they made together. Each member is looked for too, and the clips of all are taken in turn, so neither
 * member's own videos are missing.
 */
object ArtistClips {

    const val HOME_CLIP_ARTISTS = 4
    const val HOME_CLIPS_EACH = 3
    const val HOME_CLIPS_MAX = 12
    const val HOME_ALL_CLIP_ARTISTS = 8
    const val HOME_ALL_CLIPS_MAX = 60

    private val _homeClips = MutableStateFlow<List<Clip>>(emptyList())
    val homeClips = _homeClips.asStateFlow()

    private val _allHomeClips = MutableStateFlow<List<Clip>>(emptyList())
    val allHomeClips = _allHomeClips.asStateFlow()

    private const val MAX_CLIPS = 10
    private const val MAX_CLIPS_DUO = 14
    private const val MAX_ALL_CLIPS = 60
    private const val MAX_SEARCH_PAGES = 3
    private const val ENOUGH_CLIPS = 6
    private const val MIN_CLIP_SEC = 90L
    private const val MAX_CLIP_SEC = 15 * 60L
    private const val CACHE_SIZE = 32

    suspend fun loadHomeClips(likes: List<Track>): List<Clip> {
        val artists = likes.mapNotNull { it.displayArtist.takeIf { name -> name.isNotBlank() } }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(HOME_CLIP_ARTISTS).map { it.key }
        if (artists.isEmpty()) return emptyList()
        val clips = withContext(Dispatchers.IO) {
            coroutineScope { artists.map { async { clipsFor(it).take(HOME_CLIPS_EACH) } }.awaitAll().flatten() }
        }.distinctBy { it.url }
            .let(::orderHomeClipsByDate)
            .take(HOME_CLIPS_MAX)
        if (clips.isNotEmpty()) {
            _homeClips.value = clips
        }
        return clips
    }

    /** Full list behind the home "Clips" heading: streams clips incrementally as each liked artist resolves. */
    suspend fun loadAllHomeClips(likes: List<Track>): List<Clip> {
        val artists = likes.mapNotNull { it.displayArtist.takeIf { name -> name.isNotBlank() } }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(HOME_ALL_CLIP_ARTISTS).map { it.key }
        if (artists.isEmpty()) return _homeClips.value
        val collected = java.util.Collections.synchronizedList(mutableListOf<Clip>())
        collected.addAll(_homeClips.value)
        if (collected.isNotEmpty() && _allHomeClips.value.isEmpty()) {
            _allHomeClips.value = orderHomeClipsByDate(collected.distinctBy { it.url }).take(HOME_ALL_CLIPS_MAX)
        }
        withContext(Dispatchers.IO) {
            coroutineScope {
                artists.forEach { artist ->
                    launch {
                        val artistClips = clipsFor(artist)
                        if (artistClips.isNotEmpty()) {
                            collected.addAll(artistClips)
                            val merged = synchronized(collected) {
                                orderHomeClipsByDate(collected.distinctBy { it.url }).take(HOME_ALL_CLIPS_MAX)
                            }
                            _allHomeClips.value = merged
                        }
                    }
                }
            }
        }
        return _allHomeClips.value.ifEmpty { _homeClips.value }
    }

    /** Newest clip on the left, oldest on the far right; undated entries stay at the end. */
    internal fun orderHomeClipsByDate(clips: List<Clip>): List<Clip> =
        clips.sortedWith(compareByDescending<Clip> { it.publishedAtMs })

    fun setHomeClipsForTesting(clips: List<Clip>) {
        _homeClips.value = clips
    }

    /** Highest muxed resolution asked for; YouTube rarely offers more than 360p with sound in one file. */

    private data class SearchContinuation(
        val handler: SearchQueryHandler,
        val nextPage: Page,
    )

    private data class ArtistSearchState(
        val names: List<String>,
        val rawFound: List<Clip>,
        val continuations: List<SearchContinuation>,
        val queriedRu: Boolean,
    )

    private val cache = object : LinkedHashMap<String, List<Clip>>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Clip>>) = size > CACHE_SIZE
    }

    private val allCache = object : LinkedHashMap<String, List<Clip>>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Clip>>) = size > CACHE_SIZE
    }

    private val searchStateCache = object : LinkedHashMap<String, ArtistSearchState>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtistSearchState>) = size > CACHE_SIZE
    }

    /** Already-loaded clips for [artistName] (full page-1 harvest when available), so All Clips opens instantly. */
    fun cachedClipsFor(artistName: String): List<Clip> {
        val key = normalize(artistName)
        if (key.isEmpty()) return emptyList()
        synchronized(allCache) { allCache[key] }?.let { return it }
        synchronized(searchStateCache) { searchStateCache[key] }?.let { state ->
            return pickClips(state.names, state.rawFound, limit = MAX_ALL_CLIPS)
        }
        synchronized(cache) { cache[key] }?.let { return it }
        return emptyList()
    }

    /** True once multi-page search for [artistName] has already been cached. */
    fun hasAllClipsCached(artistName: String): Boolean {
        val key = normalize(artistName)
        if (key.isEmpty()) return false
        return synchronized(allCache) { allCache.containsKey(key) }
    }

    suspend fun clipsFor(artistName: String): List<Clip> {
        val key = normalize(artistName)
        if (key.isEmpty()) return emptyList()
        synchronized(cache) { cache[key] }?.let { return it }
        val clips = withContext(Dispatchers.IO) {
            runCatching {
                StreamResolver.init()
                val names = namesOf(artistName)
                val (page1, cont1) = searchAllPage1(names, "official music video")
                var found = page1
                val continuations = cont1.toMutableList()
                var queriedRu = false
                var clips = pickClips(names, found)
                // Artists who sing in Russian rarely title anything "official music video"; their clips are "клип".
                if (clips.size < ENOUGH_CLIPS) {
                    queriedRu = true
                    val (ruPage1, ruCont) = searchAllPage1(names, "клип")
                    found = found + ruPage1
                    continuations += ruCont
                    clips = pickClips(names, found)
                }
                synchronized(searchStateCache) {
                    searchStateCache[key] = ArtistSearchState(names, found, continuations, queriedRu)
                }
                clips
            }.onFailure { Logger.w("ArtistClips", "Clip search failed for $artistName: ${it.message}") }.getOrNull()
        } ?: return emptyList()
        synchronized(cache) { cache[key] = clips }
        return clips
    }

    /**
     * Streams an artist's full clip catalog progressively: emits cached page-1 clips immediately, then continues
     * directly from saved YouTube pagination tokens (without re-fetching page 1) and emits after each page lands.
     */
    fun allClipsFlow(artistName: String): Flow<List<Clip>> = flow {
        val key = normalize(artistName)
        if (key.isEmpty()) return@flow
        synchronized(allCache) { allCache[key] }?.let {
            emit(it)
            return@flow
        }

        val initial = cachedClipsFor(artistName)
        if (initial.isNotEmpty()) emit(initial)

        if (synchronized(searchStateCache) { searchStateCache[key] } == null) {
            clipsFor(artistName)
            val afterPage1 = cachedClipsFor(artistName)
            if (afterPage1.size > initial.size) emit(afterPage1)
        }

        val state = synchronized(searchStateCache) { searchStateCache[key] }
        if (state == null) {
            if (initial.isNotEmpty()) synchronized(allCache) { allCache[key] = initial }
            return@flow
        }

        val allFound = state.rawFound.toMutableList()
        var currentContinuations = state.continuations
        var latestPicked = pickClips(state.names, allFound, limit = MAX_ALL_CLIPS)
        if (latestPicked.size > initial.size) emit(latestPicked)

        var pagesFetched = 1
        while (currentContinuations.isNotEmpty() && pagesFetched < MAX_SEARCH_PAGES && latestPicked.size < MAX_ALL_CLIPS) {
            val (moreClips, nextContinuations) = fetchContinuationBatch(currentContinuations)
            pagesFetched++
            if (moreClips.isNotEmpty()) {
                allFound += moreClips
                val updated = pickClips(state.names, allFound, limit = MAX_ALL_CLIPS)
                if (updated.size > latestPicked.size) {
                    latestPicked = updated
                    emit(latestPicked)
                }
            }
            currentContinuations = nextContinuations
        }

        if (!state.queriedRu && latestPicked.size < MAX_CLIPS_DUO) {
            val (ruPage1, _) = searchAllPage1(state.names, "клип")
            if (ruPage1.isNotEmpty()) {
                allFound += ruPage1
                val updated = pickClips(state.names, allFound, limit = MAX_ALL_CLIPS)
                if (updated.size > latestPicked.size) {
                    latestPicked = updated
                    emit(latestPicked)
                }
            }
        }

        synchronized(allCache) { allCache[key] = latestPicked }
    }.flowOn(Dispatchers.IO)

    /** Full catalog of an artist's clips across several YouTube search pages, for the All Clips screen. */
    suspend fun allClipsFor(artistName: String): List<Clip> {
        var result = cachedClipsFor(artistName)
        allClipsFlow(artistName).collect { result = it }
        return result
    }

    /** The name as written, then each member of a duo: "A & B", "A / B", "A + B", "A, B", "A x B". */
    internal fun namesOf(artistName: String): List<String> {
        val whole = artistName.trim()
        val members = GeniusVoices.splitNames(whole.replace('/', '&')).filter { it.isNotBlank() }
        return (listOf(whole) + members).distinctBy { normalize(it) }.filter { normalize(it).isNotEmpty() }
    }

    /** One page-1 search per name, side by side; returns interleaved items plus next-page continuation tokens. */
    private suspend fun searchAllPage1(names: List<String>, suffix: String): Pair<List<Clip>, List<SearchContinuation>> = coroutineScope {
        val perName = names.map { name ->
            async { runCatching { searchPage1("$name $suffix") }.getOrDefault(emptyList<Clip>() to null) }
        }.awaitAll()
        interleave(perName.map { it.first }) to perName.mapNotNull { it.second }
    }

    private suspend fun fetchContinuationBatch(continuations: List<SearchContinuation>): Pair<List<Clip>, List<SearchContinuation>> = coroutineScope {
        val youtube = ServiceList.YouTube
        val perQuery = continuations.map { cont ->
            async {
                runCatching {
                    val page = SearchInfo.getMoreItems(youtube, cont.handler, cont.nextPage)
                    val clips = page.items.filterIsInstance<StreamInfoItem>().map(::itemToClip)
                    val nextPage = page.nextPage
                    val next = if (page.hasNextPage() && nextPage != null) {
                        SearchContinuation(cont.handler, nextPage)
                    } else null
                    clips to next
                }.getOrDefault(emptyList<Clip>() to null)
            }
        }.awaitAll()
        interleave(perQuery.map { it.first }) to perQuery.mapNotNull { it.second }
    }

    private fun <T> interleave(lists: List<List<T>>): List<T> {
        val longest = lists.maxOfOrNull { it.size } ?: return emptyList()
        return (0 until longest).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    }

    private fun searchPage1(query: String): Pair<List<Clip>, SearchContinuation?> {
        val youtube = ServiceList.YouTube
        val handler = youtube.searchQHFactory.fromQuery(query, listOf("videos"), "")
        val info = SearchInfo.getInfo(youtube, handler)
        val clips = info.relatedItems.filterIsInstance<StreamInfoItem>().map(::itemToClip)
        val next = if (info.hasNextPage() && info.nextPage != null) SearchContinuation(handler, info.nextPage) else null
        return clips to next
    }

    private fun itemToClip(item: StreamInfoItem): Clip = Clip(
        url = item.url,
        title = item.name,
        uploader = item.uploaderName.orEmpty(),
        thumbnailUrl = item.thumbnails.maxByOrNull { it.height }?.url,
        durationSec = item.duration,
        viewCount = item.viewCount,
        publishedAtMs = resolvePublishedAtMs(item),
    )

    private fun resolvePublishedAtMs(item: StreamInfoItem): Long {
        runCatching { item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() }.getOrNull()
            ?.takeIf { it > 0L }
            ?.let { return it }
        return parseTextualUploadDateMs(item.textualUploadDate) ?: 0L
    }

    internal fun parseTextualUploadDateMs(raw: String?, nowMs: Long = System.currentTimeMillis()): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        runCatching { return java.time.Instant.parse(text).toEpochMilli() }
        runCatching { return java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        runCatching { return java.time.LocalDate.parse(text).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
        val match = RELATIVE_AGE.find(text) ?: return null
        val amount = match.groupValues[1].toLongOrNull() ?: return null
        val unitMs = when (match.groupValues[2].lowercase()) {
            "second", "seconds" -> 1_000L
            "minute", "minutes" -> 60_000L
            "hour", "hours" -> 3_600_000L
            "day", "days" -> 86_400_000L
            "week", "weeks" -> 7 * 86_400_000L
            "month", "months" -> 30 * 86_400_000L
            "year", "years" -> 365 * 86_400_000L
            else -> return null
        }
        return (nowMs - amount * unitMs).coerceAtLeast(1L)
    }

    private val RELATIVE_AGE = Regex("""(\d+)\s+(second|seconds|minute|minutes|hour|hours|day|days|week|weeks|month|months|year|years)\b""", RegexOption.IGNORE_CASE)

    internal data class ClipStream(
        val videoUrl: String,
        val height: Int,
        val audioUrl: String? = null,
        val mimeType: String = "",
        val bitrate: Int = 0,
    ) {
        val isH264: Boolean
            get() = mimeType.contains("avc1", ignoreCase = true) ||
                (mimeType.contains("video/mp4", ignoreCase = true) && !mimeType.contains("av01", ignoreCase = true))
        val isAv1: Boolean
            get() = mimeType.contains("av01", ignoreCase = true)
        val isVideoOnlyMp4: Boolean
            get() = audioUrl != null && mimeType.contains("video/mp4", ignoreCase = true)
    }

    internal fun playbackOrder(streams: List<ClipStream>, maxHeight: Int): List<ClipStream> =
        streams.filter { it.height in 1..maxHeight }
            .distinctBy { it.videoUrl to it.audioUrl }
            .sortedWith(
                compareByDescending<ClipStream> { it.height }
                    .thenBy { it.audioUrl != null }
                    .thenByDescending { it.isH264 }
            )

    /**
     * Fastest-starting compact video stream for a card hover preview: H.264 video-only DASH MP4 at 240p/360p
     * puts its moov atom at byte 0, uses ~150-300 kbps, and decodes in <1 ms/frame without audio overhead.
     */
    internal fun previewOrder(streams: List<ClipStream>): List<ClipStream> =
        streams.filter { it.height > 0 }
            .distinctBy { it.videoUrl }
            .sortedWith(
                compareBy<ClipStream>(
                    { when { it.isH264 -> 0; it.isAv1 -> 2; else -> 1 } },
                    { if (it.isVideoOnlyMp4) 0 else 1 },
                    { when (it.height) { in 240..360 -> 0; in 144..480 -> 1; else -> 2 } },
                    { kotlin.math.abs(it.height - 240) },
                    { if (it.bitrate > 0) it.bitrate else Int.MAX_VALUE },
                )
            )

    private class ResolvedStreams(
        val at: Long,
        val streams: kotlinx.coroutines.Deferred<List<ClipStream>>,
        @Volatile var completed: List<ClipStream>? = null,
    )

    private val resolved = java.util.LinkedHashMap<String, ResolvedStreams>()
    private val previewHeadCache = object : LinkedHashMap<String, ByteArray>(PREVIEW_HEAD_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>) = size > PREVIEW_HEAD_CACHE_SIZE
    }
    private val previewHeadInFlight = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val prefetchScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val prefetchGate = Semaphore(permits = 3)

    /** Non-blocking read of prefetched initial MP4 bytes for [videoUrl], enabling instant 0 ms preview startup. */
    internal fun cachedPreviewHead(videoUrl: String): ByteArray? = synchronized(previewHeadCache) {
        previewHeadCache[videoUrl]
    }

    /** Non-blocking read of already-resolved streams for [clip], so hover preview can start with zero delay. */
    internal fun cachedStreams(clip: Clip): List<ClipStream>? = synchronized(resolved) {
        val now = System.currentTimeMillis()
        val known = resolved[clip.url]?.takeIf { now - it.at < STREAMS_FRESH_MS } ?: return@synchronized null
        known.completed?.takeIf { it.isNotEmpty() }
    }

    /**
     * The clip's streams, looked up at most once per [STREAMS_FRESH_MS]. Uses a single VisionOS player POST
     * (skipping NewPipe's slow web metadata + watch-next requests) and falls back to full extraction only if needed.
     */
    internal suspend fun streams(clip: Clip, fresh: Boolean = false): List<ClipStream> {
        val pending = synchronized(resolved) {
            val now = System.currentTimeMillis()
            val known = resolved[clip.url]?.takeIf { !fresh && now - it.at < STREAMS_FRESH_MS }
            if (known != null) {
                known
            } else {
                lateinit var holder: ResolvedStreams
                holder = ResolvedStreams(
                    now,
                    prefetchScope.async {
                        val list = resolveStreams(clip)
                        if (list.isNotEmpty()) holder.completed = list
                        list
                    },
                )
                resolved[clip.url] = holder
                while (resolved.size > CACHE_SIZE) resolved.remove(resolved.keys.first())
                holder
            }
        }
        val result = pending.streams.await()
        // A failed lookup is not kept: the next open tries again.
        if (result.isEmpty()) synchronized(resolved) { if (resolved[clip.url] === pending) resolved.remove(clip.url) }
        return result
    }

    /** Starts looking up [clip]'s streams ahead of a click, as the pointer rests on it. */
    fun prefetchStreams(clip: Clip) {
        prefetchScope.launch { streams(clip) }
    }

    /**
     * Warms FFmpeg native libraries, VisionOS stream URLs, and the first 64 KB of the compact H.264 preview stream
     * for the visible cards so hovering plays almost instantaneously from memory.
     */
    fun prefetchShelf(clips: List<Clip>, maxCount: Int = 6) {
        prefetchScope.launch {
            com.alananasss.kittytune.media.ClipPreviewPlayback.warmUpDecoder()
        }
        clips.take(maxCount).forEach { clip ->
            prefetchScope.launch {
                prefetchGate.withPermit {
                    val list = cachedStreams(clip) ?: streams(clip)
                    val previewStream = previewOrder(list).firstOrNull()
                    if (previewStream != null && previewStream.isVideoOnlyMp4) {
                        prefetchPreviewHead(previewStream)
                    }
                }
            }
        }
    }

    private fun prefetchPreviewHead(stream: ClipStream) {
        val url = stream.videoUrl
        if (cachedPreviewHead(url) != null) return
        if (!previewHeadInFlight.add(url)) return
        try {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-${PREVIEW_HEAD_BYTES - 1}")
                .get()
            com.alananasss.kittytune.data.YoutubeAudioResolver.requestHeaders(url).forEach { (k, v) -> req.header(k, v) }
            ProxyManager.getOkHttpClient().newCall(req.build()).execute().use { resp ->
                if (!resp.isSuccessful) return
                val bytes = resp.body.byteStream().use { input ->
                    val buf = ByteArray(PREVIEW_HEAD_BYTES)
                    var total = 0
                    while (total < buf.size) {
                        val read = input.read(buf, total, buf.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total == buf.size) buf else buf.copyOf(total)
                }
                if (bytes.size >= 4096) {
                    synchronized(previewHeadCache) { previewHeadCache[url] = bytes }
                }
            }
        } catch (_: Exception) {
            // Non-fatal: hover preview simply streams from network on demand.
        } finally {
            previewHeadInFlight.remove(url)
        }
    }

    /** How long resolved stream URLs are reused. YouTube's expire after a few hours; this stays well inside that. */
    private const val STREAMS_FRESH_MS = 20 * 60 * 1000L
    internal const val PREVIEW_HEAD_BYTES = 64 * 1024
    private const val PREVIEW_HEAD_CACHE_SIZE = 12

    private suspend fun resolveStreams(clip: Clip): List<ClipStream> = withContext(Dispatchers.IO) {
        try {
            StreamResolver.init()
            resolveStreamsFast(clip)?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            resolveStreamsFallback(clip)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("ArtistClips", "Could not resolve a clip: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    @Volatile
    private var cachedVisionOsVisitorData: String? = null
    @Volatile
    private var cachedVisionOsVisitorDataAt: Long = 0L
    private val visitorDataLock = Any()
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val VISITOR_DATA_TTL_MS = 30 * 60 * 1000L

    private fun visionOsVisitorData(
        clientRequestInfo: InnertubeClientRequestInfo,
        userAgent: String,
    ): String? {
        val now = System.currentTimeMillis()
        cachedVisionOsVisitorData?.takeIf { now - cachedVisionOsVisitorDataAt < VISITOR_DATA_TTL_MS }?.let { return it }
        return synchronized(visitorDataLock) {
            val freshNow = System.currentTimeMillis()
            cachedVisionOsVisitorData?.takeIf { freshNow - cachedVisionOsVisitorDataAt < VISITOR_DATA_TTL_MS }?.let { return it }
            val headers = mapOf(
                "User-Agent" to listOf(userAgent),
                "X-Goog-Api-Format-Version" to listOf("2"),
            )
            runCatching {
                YoutubeParsingHelper.getVisitorDataFromInnertube(
                    clientRequestInfo,
                    Localization.DEFAULT,
                    ContentCountry.DEFAULT,
                    headers,
                    "https://www.youtube.com/youtubei/v1/",
                    null,
                    false,
                )
            }.getOrNull()?.takeIf { it.isNotBlank() }?.also {
                cachedVisionOsVisitorData = it
                cachedVisionOsVisitorDataAt = freshNow
            }
        }
    }

    /**
     * Single-request VisionOS player lookup directly over OkHttp's warm HTTP/2 pool:
     * skips NewPipe's slow web-metadata + watch-next requests, caches visitorData across clips, and
     * requests only `playabilityStatus.status,streamingData` so the response is ~8 KB instead of ~150 KB.
     */
    private fun resolveStreamsFast(clip: Clip): List<ClipStream>? = runCatching {
        val videoId = ServiceList.YouTube.streamLHFactory.fromUrl(clip.url).id
        if (videoId.isNullOrBlank()) return null
        val cpn = YoutubeParsingHelper.generateContentPlaybackNonce()
        val requestInfo = InnertubeClientRequestInfo.ofVisionOsClient()
        val userAgent = YoutubeParsingHelper.getVisionOsUserAgent(Localization.DEFAULT)
        val visitorData = visionOsVisitorData(requestInfo, userAgent)

        val clientJson = JsonObject().apply {
            addProperty("clientName", requestInfo.clientInfo.clientName)
            addProperty("clientVersion", requestInfo.clientInfo.clientVersion)
            addProperty("clientScreen", requestInfo.clientInfo.clientScreen)
            addProperty("platform", requestInfo.deviceInfo.platform)
            addProperty("deviceMake", requestInfo.deviceInfo.deviceMake)
            addProperty("deviceModel", requestInfo.deviceInfo.deviceModel)
            addProperty("osName", requestInfo.deviceInfo.osName)
            addProperty("osVersion", requestInfo.deviceInfo.osVersion)
            addProperty("hl", Localization.DEFAULT.languageCode)
            addProperty("gl", ContentCountry.DEFAULT.countryCode)
            addProperty("utcOffsetMinutes", 0)
            if (!visitorData.isNullOrBlank()) addProperty("visitorData", visitorData)
        }
        val payload = JsonObject().apply {
            add("context", JsonObject().apply { add("client", clientJson) })
            addProperty("videoId", videoId)
            addProperty("cpn", cpn)
            addProperty("contentCheckOk", true)
            addProperty("racyCheckOk", true)
        }

        val endpoint = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false" +
            "&t=${YoutubeParsingHelper.generateTParameter()}&id=$videoId" +
            "&\$fields=playabilityStatus.status,streamingData"
        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", userAgent)
            .header("X-Goog-Api-Format-Version", "2")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val bodyText = ProxyManager.getOkHttpClient().newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body.string()
        }
        val response = JsonParser.parseString(bodyText).asJsonObject
        val status = response.getAsJsonObject("playabilityStatus")?.get("status")?.asString
        if (status != "OK") return null
        val streamingData = response.getAsJsonObject("streamingData") ?: return null

        fun finalizeUrl(rawUrl: String): String {
            val unthrottled = if (rawUrl.contains("&n=") || rawUrl.contains("?n=")) {
                runCatching {
                    YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, rawUrl)
                }.getOrDefault(rawUrl)
            } else {
                rawUrl
            }
            return if (unthrottled.contains("cpn=")) unthrottled else "$unthrottled&cpn=$cpn"
        }

        fun JsonObject.str(key: String): String? =
            get(key)?.takeIf { !it.isJsonNull }?.asString

        fun JsonObject.int(key: String, default: Int = 0): Int =
            get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asInt }.getOrDefault(default) } ?: default

        val adaptive = streamingData.getAsJsonArray("adaptiveFormats")
        val muxed = streamingData.getAsJsonArray("formats")

        var bestAudioUrl: String? = null
        var bestAudioScore = Long.MIN_VALUE
        if (adaptive != null) {
            for (item in adaptive) {
                val obj = item.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val mime = obj.str("mimeType").orEmpty()
                if (!mime.startsWith("audio/")) continue
                val rawUrl = obj.str("url")?.takeIf { it.startsWith("https://") } ?: continue
                val track = obj.getAsJsonObject("audioTrack")
                val isDefault = track == null || (track.get("audioIsDefault")?.takeIf { !it.isJsonNull }?.asBoolean ?: true)
                val isMp4 = mime.startsWith("audio/mp4")
                val bitrate = obj.int("averageBitrate", obj.int("bitrate", 0)).toLong()
                val score = (if (isDefault) 1_000_000_000_000L else 0L) +
                    (if (isMp4) 1_000_000_000L else 0L) + bitrate
                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudioUrl = rawUrl
                }
            }
        }
        val resolvedAudio = bestAudioUrl?.let(::finalizeUrl)

        val rawCandidates = mutableListOf<ClipStream>()
        fun collectVideo(array: JsonArray?, videoOnly: Boolean) {
            if (array == null) return
            for (item in array) {
                val obj = item.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val mime = obj.str("mimeType").orEmpty()
                if (!mime.startsWith("video/")) continue
                val height = obj.int("height", 0)
                if (height <= 0) continue
                val rawUrl = obj.str("url")?.takeIf { it.startsWith("https://") } ?: continue
                val bitrate = obj.int("averageBitrate", obj.int("bitrate", 0))
                rawCandidates += ClipStream(
                    videoUrl = rawUrl,
                    height = height,
                    audioUrl = if (videoOnly) resolvedAudio else null,
                    mimeType = mime,
                    bitrate = bitrate,
                )
            }
        }
        collectVideo(muxed, videoOnly = false)
        if (resolvedAudio != null) collectVideo(adaptive, videoOnly = true)
        if (rawCandidates.isEmpty()) return null

        val compact = rawCandidates
            .groupBy { Triple(it.height, it.isH264, it.audioUrl != null) }
            .values
            .map { group -> group.minByOrNull { if (it.bitrate > 0) it.bitrate else Int.MAX_VALUE } ?: group.first() }
            .map { it.copy(videoUrl = finalizeUrl(it.videoUrl)) }
        playbackOrder(compact, 2160)
    }.getOrNull()

    private fun resolveStreamsFallback(clip: Clip): List<ClipStream> {
        val extractor = ServiceList.YouTube.getStreamExtractor(clip.url)
        extractor.fetchPage()
        val audio = extractor.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .sortedWith(compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                it.format?.mimeType == "audio/mp4"
            }.thenByDescending { it.averageBitrate })
            .firstNotNullOfOrNull { it.content.takeIf { url -> url.startsWith("https://") } }
        val video = extractor.videoStreams + if (audio == null) emptyList() else extractor.videoOnlyStreams
        val candidates = video.mapNotNull { stream ->
            val height = stream.getResolution().substringBefore('p').toIntOrNull() ?: return@mapNotNull null
            if (stream.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP ||
                !stream.isUrl || !stream.content.startsWith("https://")
            ) return@mapNotNull null
            val mime = buildString {
                append(stream.format?.mimeType.orEmpty())
                stream.codec?.takeIf { it.isNotBlank() }?.let { append("; codecs=\"").append(it).append('"') }
            }
            ClipStream(
                videoUrl = stream.content,
                height = height,
                audioUrl = if (stream.isVideoOnly()) audio else null,
                mimeType = mime,
                bitrate = stream.bitrate,
            )
        }
        return playbackOrder(candidates, 2160)
    }

    /**
     * The clips among [found], for [names] (the whole name, then each member): one that an artist uploaded, or whose
     * title starts with one of them. Ones the title says are a video go first, since a clip is what is wanted
     * and a lyric card or a stretched audio upload is not.
     */
    internal fun pickClips(names: List<String>, found: List<Clip>, limit: Int? = null): List<Clip> {
        val wanted = names.map { normalize(it) }.filter { it.isNotEmpty() }.toSet()
        val seenSongs = mutableSetOf<String>()
        val seenUrls = mutableSetOf<String>()
        val picked = found.filter { clip ->
            val title = clip.title.lowercase()
            // "Artist - Topic" is YouTube's own channel of audio uploads over a still cover, never a clip.
            val isTheirs = !TOPIC_CHANNEL.containsMatchIn(clip.uploader) &&
                (isTheirChannel(wanted, clip.uploader) || namesIn(clip.title.substringBefore(" - ", missingDelimiterValue = "")).any { it in wanted })
            isTheirs &&
                clip.durationSec in MIN_CLIP_SEC..MAX_CLIP_SEC &&
                NOT_CLIPS.none { it in title } &&
                seenUrls.add(clip.url) &&
                seenSongs.add(songOf(clip.title))
        }
        val cap = limit ?: if (wanted.size > 2) MAX_CLIPS_DUO else MAX_CLIPS
        return picked.sortedByDescending { isMarkedAsVideo(it.title) }.take(cap)
    }

    /**
     * The clips among [clips] of a song in [trackTitles], for an account whose name may be a homonym's: the clips
     * are found by name, and "ginius", an account of Russian rap uploads, showed the British singer's videos. Only
     * a video of one of the account's own songs says it is theirs.
     */
    internal fun ofOwnSongs(clips: List<Clip>, trackTitles: Collection<String>): List<Clip> {
        val songs = trackTitles.map(::songOf).filter { it.length >= MIN_SONG_KEY }.toSet()
        if (songs.isEmpty()) return emptyList()
        return clips.filter { clip ->
            val song = songOf(clip.title)
            song.length >= MIN_SONG_KEY && songs.any { own ->
                own == song || (own.length >= MIN_CONTAINED_SONG && song.contains(own)) ||
                    (song.length >= MIN_CONTAINED_SONG && own.contains(song))
            }
        }
    }

    private const val MIN_SONG_KEY = 2
    private const val MIN_CONTAINED_SONG = 5

    private fun isMarkedAsVideo(title: String): Boolean = VIDEO_MARKS.any { it in title.lowercase() }

    /** The artists named in the part of a title before the dash: "A ft. B", "A & B", "A, B". */
    private fun namesIn(artistsPart: String): List<String> =
        GeniusVoices.splitNames(artistsPart.replace('/', '&')).map { normalize(it) }.filter { it.isNotEmpty() } + normalize(artistsPart)

    private fun isTheirChannel(wanted: Set<String>, uploader: String): Boolean {
        val channel = normalize(uploader)
        return wanted.any { channel == it || channel == it + "vevo" || channel == it + "official" }
    }

    /** The song a video is of, so two versions of one video count once. */
    private fun songOf(title: String): String =
        normalize(title.substringAfter(" - ").replace(BRACKETS, "").split(FEATURING).first())

    private fun normalize(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    private val NOT_CLIPS = listOf(
        "lyric", "official audio", "(audio)", "[audio]", "audio only", "visualizer", "visualiser", "teaser", "trailer",
        "#shorts", "текст", "караоке", "karaoke", "slowed", "sped up", "speed up", "nightcore", "reverb", "8d audio",
        "instrumental", "type beat", "reaction", "реакция", "cover", "кавер",
    )

    /** Words a title carries when it is a video, not just a song on a still picture. */
    private val VIDEO_MARKS = listOf("official video", "music video", "(video)", "[video]", "клип", "(mv)", "[mv]", "official clip")
    private val FEATURING = Regex("""(?i)\s(ft\.?|feat\.?|featuring)\s""")
    private val BRACKETS = Regex("""\(.*?\)|\[.*?]""")
    private val TOPIC_CHANNEL = Regex("""(?i)\s-\stopic$""")
}
