package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.audio.providers.AudioProviderOrderItem
import com.alananasss.kittytune.audio.providers.ProviderIsrc
import com.alananasss.kittytune.audio.providers.qobuz.QobuzAudioProvider
import com.alananasss.kittytune.audio.providers.tidal.TidalAudioProvider
import com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality
import com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProvider
import com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality
import com.alananasss.kittytune.data.drm.SoundCloudDrm
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.CookieStore
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.network.toMobileMediaUrl
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.data.spotify.spotifyCatalogTrackId
import com.alananasss.kittytune.utils.Config
import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.SignedUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

private object ExtractorDownloader : Downloader() {
    // Derived from the shared client so the pool and dispatcher are ProxyManager's; the cookie
    // jar and interceptor are this downloader's own (RAM, issue #33).
    private val baseClient by lazy {
        com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient().newBuilder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .cookieJar(object : CookieJar {
                private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    val host = url.host
                    val existing = cookieStore.getOrPut(host) { mutableListOf() }
                    val updated = existing.associateBy { it.name }.toMutableMap()
                    cookies.forEach { updated[it.name] = it }
                    cookieStore[host] = updated.values.toMutableList()
                }

                override fun loadForRequest(url: HttpUrl): List<Cookie> {
                    val host = url.host
                    val validCookies = mutableListOf<Cookie>()
                    cookieStore.forEach { (domain, domainCookies) ->
                        if (host == domain || host.endsWith(".$domain")) {
                            validCookies.addAll(domainCookies)
                        }
                    }
                    return validCookies
                }
            })
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                if (host.contains("youtube.com") || host.contains("youtu.be")) {
                    val existingCookies = request.headers("Cookie").joinToString("; ")
                    if (!existingCookies.contains("CONSENT=")) {
                        val newCookie = if (existingCookies.isNotEmpty()) "$existingCookies; CONSENT=YES+cb" else "CONSENT=YES+cb"
                        val newRequest = request.newBuilder().header("Cookie", newCookie).build()
                        return@addInterceptor chain.proceed(newRequest)
                    }
                }
                chain.proceed(request)
            }
            .build()
    }

    private val client: OkHttpClient
        get() = com.alananasss.kittytune.data.network.ProxyManager.configureOkHttpClient(baseClient.newBuilder()).build()

    @Throws(IOException::class)
    override fun execute(request: Request): Response {
        val okHttpRequest = okhttp3.Request.Builder().url(request.url())
        request.headers().forEach { (key, values) ->
            values.forEach { value -> okHttpRequest.addHeader(key, value) }
        }

        when (request.httpMethod()) {
            "GET" -> okHttpRequest.get()
            "HEAD" -> okHttpRequest.head()
            "POST" -> {
                val body = request.dataToSend()?.toRequestBody() ?: byteArrayOf().toRequestBody()
                okHttpRequest.post(body)
            }
            else -> throw IOException("unsupported http method: ${request.httpMethod()}")
        }

        return client.newCall(okHttpRequest.build()).execute().use { response ->
            Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string(),
                response.request.url.toString()
            )
        }
    }
}

/**
 * Desktop port of the Android StreamResolver.
 * - Context removed; PlayerPreferences()/RetrofitClient.create() take no args.
 * - WebView CookieManager -> CookieStore.
 * - Widevine DRM (ctr-encrypted-hls) is usable only when a Widevine CDM is registered; the
 *   `licenseAuthToken` comes back with the stream URL and is decoded by
 *   [com.alananasss.kittytune.audio.HlsStreamAdapter] via [SoundCloudDrm]. Without a CDM the
 *   protected candidates are dropped, as they were before, so playback falls back to
 *   progressive/plain-HLS. `cbc-encrypted-hls` is FairPlay and is never offered.
 *   FFmpeg reads plain HLS (m3u8) natively.
 */
object StreamResolver {

    // Shares ProxyManager's pool and dispatcher; the cookie jar is this resolver's own.
    private val baseClient by lazy {
        com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient().newBuilder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .cookieJar(CookieStore)
            .build()
    }

    private val client: OkHttpClient
        get() = com.alananasss.kittytune.data.network.ProxyManager.configureOkHttpClient(baseClient.newBuilder()).build()
    /**
     * Resolved stream URLs, bounded (issue #33). Entries go stale within minutes — see
     * [OPAQUE_STREAM_TTL_MS] — but an expired one was only dropped when that same track came round
     * again, so the map still grew by one per track played or previewed for the whole session.
     */
    private val streamCache =
        com.alananasss.kittytune.core.BoundedCache<PlaybackTrackKey, CachedStream>(MAX_CACHED_STREAMS)

    /** Comfortably more than a queue, since a stale entry costs one re-resolve and nothing else. */
    private const val MAX_CACHED_STREAMS = 200

    /** Local files never go stale; only the bookkeeping does. */
    private const val LOCAL_CACHE_TTL_MS = 30 * 60 * 1000L

    /**
     * How long to trust a network URL that carries no readable deadline. SoundCloud's signed
     * links last about three minutes, so nothing opaque is worth keeping past that either.
     */
    private const val OPAQUE_STREAM_TTL_MS = 3 * 60 * 1000L

    /**
     * A resolved stream plus the point it stops being playable.
     *
     * The cache used to hand out anything younger than 30 minutes, but a SoundCloud CDN
     * signature dies after ~3, so sitting on one track long enough to outlive the queue's
     * prefetch meant the next skip (or a seek on the current track) fed FFmpeg a URL the CDN
     * answers 403 to, and playback only came back after its reconnect backoff gave up.
     */
    private class CachedStream(val stream: ResolvedStream) {
        private val cachedAtMs = System.currentTimeMillis()
        private val isNetwork = SignedUrl.isNetworkUrl(stream.url)
        private val expiresAtMs = SignedUrl.expiryEpochMs(stream.url)

        fun isUsable(marginMs: Long = SignedUrl.DEFAULT_MARGIN_MS): Boolean {
            val now = System.currentTimeMillis()
            if (!isNetwork) return now - cachedAtMs < LOCAL_CACHE_TTL_MS
            val deadline = expiresAtMs ?: return now - cachedAtMs < OPAQUE_STREAM_TTL_MS
            return now + marginMs < deadline
        }
    }

    fun evictStream(track: Track) {
        streamCache.remove(track.playbackKey())
    }

    /** Drops every resolved stream, so a changed source policy applies from the next play. */
    fun forgetStreams() {
        streamCache.clear()
    }

    /** The cached URL for [track] while it is still playable, else null. */
    fun cachedStreamUrl(track: Track): String? =
        streamCache[track.playbackKey()]?.takeIf { it.isUsable() }?.stream?.url

    /** Makes the NewPipe downloader available to search and playlist callers. */
    fun init() = Unit

    init {
        try {
            NewPipe.init(ExtractorDownloader)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    /**
     * Whether SoundCloud will refuse to stream this track to us, so the YouTube fallback is the only
     * way to hear it.
     *
     * Judged on the policy fields alone. An absent media block used to count too, and that was wrong in
     * a way that broke ordinary playback: a `Track` with no transcodings is one nobody has asked the API
     * about yet, not one the API refuses. Liked tracks are deliberately slimmed for memory — the signed
     * stream URLs in them expire within minutes of launch and are dead weight — so once that landed,
     * *every liked track* looked restricted and went to YouTube. Reported as a three-minute song playing
     * for twenty seconds (issue #33).
     *
     * Nothing is lost by dropping the clause: [resolveFromSoundCloudWithDrm] re-fetches a track whose
     * transcodings are missing and decides from the fresh data, which is the right place for that
     * decision. And if the fresh data really has no usable candidate, the fallback still runs from there.
     */
    fun isRestricted(track: Track): Boolean {
        return track.policy.equals("SNIP", ignoreCase = true) ||
            track.policy.equals("BLOCK", ignoreCase = true) ||
            track.monetizationModel.equals("SUB_HIGH_TIER", ignoreCase = true) ||
            track.isSnipped
    }

    suspend fun resolveStream(track: Track, forDownload: Boolean = false): String? {
        return resolveStreamWithDrm(track, forDownload)?.url
    }

    suspend fun resolveStreamWithDrm(track: Track, forDownload: Boolean = false): ResolvedStream? =
        resolveStreamWithDrmImpl(track, forDownload).also { resolved ->
            // Tells the play reports whether this SoundCloud track is heard from SoundCloud,
            // a download or another service.
            if (!forDownload && resolved != null) {
                com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.onStreamSource(track.id, resolved.source)
            }
        }

    private suspend fun resolveStreamWithDrmImpl(track: Track, forDownload: Boolean): ResolvedStream? {
        val trackKey = track.playbackKey()
        if (!forDownload) {
            val cached = streamCache[trackKey]
            if (cached != null) {
                if (cached.isUsable() && (!isRestricted(track) || (cached.stream.source != "soundcloud" && cached.stream.source != null))) {
                    return cached.stream
                }
                streamCache.remove(trackKey)
                // One expiry is a good moment to drop the others: they all age on the same clock.
                streamCache.retainWhere { it.isUsable() }
            }
        }
        val result = withContext(Dispatchers.IO) {
            try {
                val localTrack = DownloadManager.getLocalTrack(track.id)?.takeIf { it.matchesPlayback(track) }
                if (localTrack != null && localTrack.localAudioPath.isNotEmpty()) {
                    val fileExists = java.io.File(localTrack.localAudioPath).exists()
                    if (fileExists) {
                        return@withContext ResolvedStream(localTrack.localAudioPath, source = "local")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            var trackToResolve = track
            var alreadyHydrated = false
            suspend fun hydrateIfNeeded() {
                if (alreadyHydrated) return
                if (isNativeSoundCloud(trackToResolve) && trackToResolve.id > 0 &&
                    (trackToResolve.media == null || trackToResolve.media?.transcodings.isNullOrEmpty() || trackToResolve.policy == null)
                ) {
                    alreadyHydrated = true
                    try {
                        RetrofitClient.create()
                            .fetchTrackByIdMobile(trackToResolve.id, trackToResolve.secretToken)
                            ?.let { trackToResolve = it }
                    } catch (_: Exception) {}
                }
            }

            // A track heard before plays from the cache: no network, no stream to expire.
            // Only hydrate a small cached file when the track's policy is unknown so a restricted
            // 30 s preview snippet isn't mistaken for a full song.
            if (!forDownload) {
                val cached = com.alananasss.kittytune.data.cache.AudioCache.lookup(track)
                if (cached != null) {
                    if (cached.length() >= 1_000_000L) {
                        return@withContext ResolvedStream(cached.absolutePath, source = track.source ?: "cache")
                    }
                    if (!isRestricted(trackToResolve) && trackToResolve.policy == null) {
                        hydrateIfNeeded()
                    }
                    val isCachedSnippet = isRestricted(trackToResolve) && cached.length() < 1_000_000L
                    if (isCachedSnippet) {
                        Logger.w("StreamResolver", "Cached file for restricted track '${trackToResolve.title}' is a snippet (${cached.length()} bytes). Evicting from cache.")
                        com.alananasss.kittytune.data.cache.AudioCache.evict(track)
                    } else {
                        return@withContext ResolvedStream(cached.absolutePath, source = trackToResolve.source ?: "cache")
                    }
                }
            }

            hydrateIfNeeded()
            val restricted = isRestricted(trackToResolve)
 
            if (trackKey.source == "local") return@withContext null
            if (isYoutubeTrack(trackToResolve)) {
                val url = resolveFromYoutubeDirect(trackToResolve)
                return@withContext url?.let { ResolvedStream(it, source = if (trackToResolve.source == "youtube_music") "youtube_music" else "youtube") }
                    ?: if (trackToResolve.source == "youtube_music") resolveViaProviders(trackToResolve, forDownload) else null
            }

            if (trackToResolve.source == "spotify" || trackToResolve.spotifyCatalogTrackId() != null) {
                return@withContext resolveViaProviders(trackToResolve, forDownload)
            }

            if (trackToResolve.source in listOf("deezer", "tidal", "qobuz") ||
                trackToResolve.permalink?.startsWith("deezer:") == true ||
                trackToResolve.permalink?.startsWith("tidal:") == true ||
                trackToResolve.permalink?.startsWith("qobuz:") == true) {
                Logger.d("StreamResolver", "Resolving direct provider track (${trackToResolve.source}): ${trackToResolve.title} by ${trackToResolve.displayArtist}")
                val providerStream = resolveViaProviders(trackToResolve, forDownload)
                if (providerStream != null) {
                    return@withContext providerStream
                }
                val allowYoutubeFallback = PlayerPreferences().getYouTubeFallbackEnabled()
                if (allowYoutubeFallback) {
                    Logger.w("StreamResolver", "Provider track (${trackToResolve.source}) resolution failed, trying YouTube fallback for: ${trackToResolve.title}")
                    val ytFallback = resolveViaNewPipe(trackToResolve)
                    if (ytFallback != null) {
                        return@withContext ResolvedStream(ytFallback, source = "youtube")
                    }
                }
                Logger.w("StreamResolver", "Could not resolve provider track (${trackToResolve.source}): ${trackToResolve.title}")
                return@withContext null
            }

            val prefs = PlayerPreferences()
            val allowYoutube = prefs.getYouTubeFallbackEnabled()

            if (restricted) {
                Logger.i("StreamResolver", "Track '${trackToResolve.title}' is restricted on SoundCloud (SNIP/BLOCK/Go+). Resolving via providers/YouTube first.")
                val providerStream = resolveViaProviders(trackToResolve, forDownload)
                if (providerStream != null) {
                    return@withContext providerStream
                }
                if (allowYoutube) {
                    val streamUrl = resolveViaNewPipe(trackToResolve)
                    if (streamUrl != null) {
                        return@withContext ResolvedStream(streamUrl, source = "youtube")
                    }
                }
            }

            val scStream = resolveFromSoundCloudWithDrm(trackToResolve, forDownload, allowSnippet = false, alreadyHydrated = alreadyHydrated)
            if (scStream != null) {
                scStream
            } else {
                val providerFallback = if (!restricted) resolveViaProviders(trackToResolve, forDownload) else null
                if (providerFallback != null) {
                    providerFallback
                } else {
                    val ytFallback = if (!restricted && allowYoutube) {
                        Logger.w("StreamResolver", "All sources failed for '${trackToResolve.title}', trying final YouTube fallback")
                        resolveViaNewPipe(trackToResolve)?.let { ResolvedStream(it, source = "youtube") }
                    } else null

                    if (ytFallback != null) {
                        ytFallback
                    } else if (restricted && !forDownload) {
                        Logger.w("StreamResolver", "All alternatives failed for restricted track '${trackToResolve.title}', using 30s preview snippet as last resort")
                        resolveFromSoundCloudWithDrm(trackToResolve, forDownload, allowSnippet = true, alreadyHydrated = alreadyHydrated)
                    } else {
                        null
                    }
                }
            }
        }
        if (result != null && !forDownload) {
            streamCache[trackKey] = CachedStream(result)
        }
        // Anything that reads this URL later — a karaoke split, the AI detector, the beat analyser —
        // needs the licence token that came with it. Remembering it by URL is what lets those
        // features work on a protected track without every caller having to carry the token around.
        result?.licenseAuthToken?.let { SoundCloudDrm.rememberLicence(result.url, it) }
        return result
    }

    suspend fun resolveViaProviders(
        track: Track,
        forDownload: Boolean = false
    ): ResolvedStream? {
        val prefs = PlayerPreferences()
        val configuredOrder = prefs.getAudioProviderOrder()
        val order = when {
            track.source == "deezer" || track.permalink?.startsWith("deezer:") == true -> {
                listOf(AudioProviderOrderItem.DEEZER) + (configuredOrder - AudioProviderOrderItem.DEEZER)
            }
            track.source == "tidal" || track.permalink?.startsWith("tidal:") == true -> {
                listOf(AudioProviderOrderItem.TIDAL) + (configuredOrder - AudioProviderOrderItem.TIDAL)
            }
            track.source == "qobuz" || track.permalink?.startsWith("qobuz:") == true -> {
                listOf(AudioProviderOrderItem.QOBUZ) + (configuredOrder - AudioProviderOrderItem.QOBUZ)
            }
            else -> configuredOrder
        }
        val mediaId = track.spotifyCatalogTrackId()?.let { "spotify:track:$it" }
            ?: track.permalink?.takeIf { it.isNotBlank() }
            ?: track.permalinkUrl?.takeIf { it.isNotBlank() }
            ?: track.id.toString()
        val title = track.title?.trim().orEmpty()
        val artist = (track.displayArtist.ifBlank { track.user?.username.orEmpty() }).trim()
        val album = (track.publisherMetadata?.albumTitle ?: track.publisherMetadata?.releaseTitle).orEmpty()
        val rawDurationMs = track.effectiveFullDurationMs ?: track.durationMs
        val restricted = isRestricted(track)
        val isSnippetDuration = restricted && (rawDurationMs == null || rawDurationMs <= 45_000L)
        val durationMs: Long? = if (isSnippetDuration) null else rawDurationMs

        val recording = fallbackRecording(track)
        val isrc = ProviderIsrc.normalize(track.publisherMetadata?.isrc)
        val explicitArtists = track.artists?.map { it.name.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val splitArtists = artist.split(Regex(""",\s*|&\s*|\s+feat\.?\s+|\s+ft\.?\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val artists = (explicitArtists + listOf(artist) + splitArtists).filter { it.isNotBlank() }.distinct()

        val enabled = order.distinct().filter { provider ->
            if (restricted && provider == AudioProviderOrderItem.SOUNDCLOUD) {
                // Do not query SoundCloud preview when resolving alternatives for restricted track
                return@filter false
            }
            val disabled = prefs.isAudioProviderDisabled(provider)
            if (disabled) Logger.d("StreamResolver", "Provider $provider is disabled, skipping for '${track.title}'")
            !disabled
        }

        // Every source is asked at once and the first in the user's order that has the track wins. Asked one
        // after another, a track the first sources did not have waited for each of them in turn: up to twenty
        // seconds before a track from search started (issue #66). A lower source's answer is taken once the
        // ones above it have had [PROVIDER_PRIORITY_GRACE_MS] more to answer.
        suspend fun resolveWith(provider: AudioProviderOrderItem): ResolvedStream? {
            try {
                when (provider) {
                    AudioProviderOrderItem.QOBUZ -> {
                        val country = prefs.getQobuzCountry()
                        val customInstances = prefs.getQobuzCustomInstances()
                        val quality = prefs.getQobuzQuality()
                        val query = QobuzAudioProvider.Query(
                            mediaId = mediaId,
                            title = title,
                            artists = artists,
                            album = album.ifBlank { null },
                            isrc = isrc,
                            recording = recording,
                            durationMs = durationMs,
                            countryCode = country,
                            qualityCode = quality,
                            customInstances = customInstances
                        )
                        val resolved = QobuzAudioProvider.resolve(query)
                        if (resolved != null && resolved.mediaUri.isNotBlank()) {
                            Logger.i("StreamResolver", "Using Qobuz stream for '${track.title}': ${resolved.label}")
                            return ResolvedStream(resolved.mediaUri, mimeType = "audio/mp4", source = "qobuz")
                        }
                    }
                    AudioProviderOrderItem.TIDAL -> {
                        val quality = prefs.getTidalAudioQuality()
                        val endpoints = prefs.getTidalResolverEndpoints()
                        val query = TidalAudioProvider.Query(
                            mediaId = mediaId,
                            title = title,
                            artists = artists,
                            album = album.ifBlank { null },
                            isrc = isrc,
                            recording = recording,
                            durationMs = durationMs
                        )
                        val resolved = TidalAudioProvider.resolve(
                            query = query,
                            cacheDir = AppDirs.cacheDir,
                            preferAtmos = false,
                            preferLiveDash = false,
                            audioQuality = quality,
                            resolverEndpoints = endpoints
                        )
                        if (resolved != null && resolved.mediaUri.isNotBlank()) {
                            Logger.i("StreamResolver", "Using Tidal stream for '${track.title}': ${resolved.label}")
                            return ResolvedStream(resolved.mediaUri, mimeType = resolved.mimeType, source = "tidal")
                        }
                    }
                    AudioProviderOrderItem.DEEZER -> {
                        val resolverUrl = prefs.getDeezerResolverUrl()
                        val quality = prefs.getDeezerAudioQuality()
                        val fastMode = prefs.getDeezerFastMode()
                        val configuredProxyUrl = prefs.getDeezerProxyUrl()
                        val proxyMode = prefs.getDeezerProxyMode()
                        val globalProxyEnabled = prefs.getProxyEnabled()
                        val effectiveProxyUrl = DeezerAudioProvider.effectiveProxyUrl(
                            configuredProxyMode = proxyMode,
                            configuredProxyUrl = configuredProxyUrl,
                            globalProxyEnabled = globalProxyEnabled
                        )
                        val cookie = prefs.getDeezerCookie()
                        val useAccount = prefs.getDeezerUseAccount()
                        val query = DeezerAudioProvider.Query(
                            mediaId = mediaId,
                            title = title,
                            artists = artists,
                            album = album.ifBlank { null },
                            isrc = isrc,
                            recording = recording,
                            durationMs = durationMs,
                            resolverUrl = resolverUrl,
                            quality = quality,
                            fastMode = fastMode,
                            proxyUrl = effectiveProxyUrl,
                            cookie = cookie,
                            useAccount = useAccount
                        )
                        val resolved = DeezerAudioProvider.resolve(query)
                        if (resolved != null && resolved.mediaUri.isNotBlank()) {
                            Logger.i("StreamResolver", "Using Deezer stream for '${track.title}': ${resolved.label}")
                            val mimeType = if (resolved.mediaUri.contains(".flac", ignoreCase = true) || resolved.label.contains("FLAC", ignoreCase = true)) "audio/flac" else "audio/mpeg"
                            return ResolvedStream(resolved.mediaUri, mimeType = mimeType, source = "deezer")
                        }
                    }
                    AudioProviderOrderItem.YOUTUBE_MUSIC -> {
                        val ytUrl = resolveViaNewPipe(track)
                        if (ytUrl != null) {
                            Logger.i("StreamResolver", "Using YouTube stream for '${track.title}'")
                            return ResolvedStream(ytUrl, source = "youtube_music")
                        }
                    }
                    AudioProviderOrderItem.SOUNDCLOUD -> {
                        if (restricted) return null
                        if (track.source in listOf("deezer", "tidal", "qobuz")) return null
                        return if (isNativeSoundCloud(track)) {
                            resolveFromSoundCloudWithDrm(track, forDownload, allowSnippet = false)
                        } else {
                            resolveSoundCloudMatch(track, forDownload)
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Logger.w("StreamResolver", "Provider $provider failed for '${track.title}': ${e.message}")
            }
            return null
        }

        return raceInOrder(enabled.map { provider -> suspend { resolveWith(provider) } })
    }

    /**
     * Runs [attempts] at once and returns the result of the first one, in list order, that answers with
     * something, without waiting forever on the ones ahead of an answer: once a later attempt has answered,
     * those ahead of it get [PROVIDER_PRIORITY_GRACE_MS] more. The rest are cancelled.
     */
    internal suspend fun <T : Any> raceInOrder(
        attempts: List<suspend () -> T?>,
        graceMs: Long = PROVIDER_PRIORITY_GRACE_MS,
    ): T? = kotlinx.coroutines.coroutineScope {
        val running = attempts.map { attempt -> async(Dispatchers.IO) { attempt() } }
        var answeredBelowAtMs: Long? = null
        try {
            while (true) {
                var waitingAbove = false
                for (attempt in running) {
                    if (!attempt.isCompleted) {
                        waitingAbove = true
                        continue
                    }
                    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
                    val result = runCatching { attempt.getCompleted() }.getOrNull() ?: continue
                    if (!waitingAbove) return@coroutineScope result
                    val since = answeredBelowAtMs ?: System.currentTimeMillis().also { answeredBelowAtMs = it }
                    if (System.currentTimeMillis() - since >= graceMs) return@coroutineScope result
                    break
                }
                if (running.all { it.isCompleted }) return@coroutineScope null
                kotlinx.coroutines.delay(RACE_POLL_MS)
            }
            null
        } finally {
            running.forEach { it.cancel() }
        }
    }

    /** How long sources above an answer still get to answer, so the user's order mostly holds. */
    private const val PROVIDER_PRIORITY_GRACE_MS = 1_500L

    private const val RACE_POLL_MS = 40L

    private fun fallbackRecording(track: Track): YoutubeFallbackMatcher.Recording {
        val duration = track.effectiveFullDurationMs ?: 0L
        val restricted = isRestricted(track)
        val snippet = restricted && duration in 0..45_000L && track.fullDurationMs == null
        return YoutubeFallbackMatcher.Recording(
            track.title.orEmpty(), track.displayArtist, duration / 1000,
            restricted, snippet, catalogArtists(track),
        )
    }

    internal fun matchYoutubeFallbackVideo(track: Track, videos: List<StreamInfoItem>): StreamInfoItem? {
        val selected = YoutubeAudioResolver.matchedVideos(fallbackRecording(track), videos).firstOrNull()
            ?: return null
        return videos.firstOrNull { it.url == selected }
    }

    private suspend fun resolveViaNewPipe(track: Track): String? =
        YoutubeAudioResolver.resolveMatch(fallbackRecording(track), ::extractYoutube)

    private suspend fun extractYoutube(url: String): String? = try {
        YoutubeAudioResolver.extract(url, client)
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Logger.w("StreamResolver", "Could not open YouTube video $url: ${e.message}")
        null
    }

    internal fun isYoutubeTrack(track: Track): Boolean =
        track.source in listOf("youtube", "youtube_music") ||
            ((track.source.isNullOrBlank() || track.source == "soundcloud") &&
                YoutubeAudioResolver.isYoutubeUrl(track.permalinkUrl))

    private suspend fun resolveFromYoutubeDirect(track: Track): String? {
        val url = YoutubeAudioResolver.videoUrl(track.permalinkUrl)
            ?: YoutubeAudioResolver.videoUrl(track.permalink)
            ?: return null
        return extractYoutube(url)
    }

    private fun isNativeSoundCloud(track: Track): Boolean =
        track.id > 0 && (track.source.isNullOrBlank() || track.source == "soundcloud") &&
            !isYoutubeTrack(track) && track.spotifyCatalogTrackId() == null

    private fun catalogArtists(track: Track): List<String> =
        track.artists.orEmpty().map { it.name }.filter { it.isNotBlank() }.ifEmpty {
            if (track.source == "spotify" || track.spotifyCatalogTrackId() != null) {
                track.displayArtist.split(',').map { it.trim() }.filter { it.isNotBlank() }
            } else emptyList()
        }

    internal fun soundCloudMatches(track: Track, candidates: List<Track>): List<Track> {
        val playable = candidates.filter { !isRestricted(it) }
        val byId = playable.associateBy { it.id.toString() }
        return YoutubeFallbackMatcher.rankedMatches(fallbackRecording(track), playable.map {
            YoutubeFallbackMatcher.Candidate(
                it.id.toString(), it.title.orEmpty(),
                catalogArtists(it).ifEmpty { listOf(it.displayArtist) },
                (it.effectiveFullDurationMs ?: 0L) / 1000,
                it.publisherMetadata?.albumTitle.orEmpty(),
            )
        }).mapNotNull { byId[it.id] }
    }

    private suspend fun resolveSoundCloudMatch(track: Track, forDownload: Boolean): ResolvedStream? {
        val recording = fallbackRecording(track)
        val query = YoutubeFallbackMatcher.queries(recording).firstOrNull() ?: return null
        return try {
            val results = RetrofitClient.create().searchTracks(query, limit = 10)
            for (candidate in soundCloudMatches(track, results.collection).take(3)) {
                resolveFromSoundCloudWithDrm(candidate, forDownload, allowSnippet = false)?.let { return it }
            }
            null
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Logger.w("StreamResolver", "SoundCloud match failed for '${track.title}': ${e.message}")
            null
        }
    }

    private suspend fun resolveFromSoundCloudWithDrm(
        track: Track,
        forDownload: Boolean,
        allowSnippet: Boolean = true,
        alreadyHydrated: Boolean = false
    ): ResolvedStream? {
        if (!isNativeSoundCloud(track)) return null

        val prefs = PlayerPreferences()
        val api = RetrofitClient.create()
        var trackToUse = track

        if (!alreadyHydrated && (track.media == null || track.media.transcodings.isNullOrEmpty() || track.policy == null)) {
            try {
                trackToUse = api.fetchTrackByIdMobile(track.id, track.secretToken) ?: return null
            } catch (e: Exception) {
                return null
            }
        }

        if (!allowSnippet && isRestricted(trackToUse)) {
            return null
        }

        val allTranscodings = trackToUse.media?.transcodings ?: return null
        val transcodings = if (!allowSnippet) {
            allTranscodings.filter { it.snipped != true }
        } else {
            allTranscodings
        }
        if (transcodings.isEmpty()) return null

        val qualityPref = prefs.getAudioQuality()

        // Append legacy mobile /streams/* aliases only when the track's own transcoding list omits
        // progressive MP3 or MP3 HLS: real `/media/.../stream/*` endpoints resolve ~2x faster.
        val mobileTranscodings = if (trackToUse.id > 0) {
            val trackUrn = "soundcloud:tracks:${trackToUse.id}"
            buildList {
                if (transcodings.none { it.format?.protocol == "progressive" }) {
                    add(
                        com.alananasss.kittytune.domain.Transcoding(
                            url = "https://api-mobile.soundcloud.com/tracks/$trackUrn/streams/https",
                            preset = "mp3_128k",
                            duration = trackToUse.durationMs,
                            snipped = false,
                            format = com.alananasss.kittytune.domain.Format(protocol = "progressive", mimeType = "audio/mpeg")
                        )
                    )
                }
                if (transcodings.none { it.format?.protocol == "hls" && it.format.mimeType?.contains("mpeg") == true }) {
                    add(
                        com.alananasss.kittytune.domain.Transcoding(
                            url = "https://api-mobile.soundcloud.com/tracks/$trackUrn/streams/hls",
                            preset = "mp3_128k_hls",
                            duration = trackToUse.durationMs,
                            snipped = false,
                            format = com.alananasss.kittytune.domain.Format(protocol = "hls", mimeType = "audio/mpeg")
                        )
                    )
                }
            }
        } else emptyList()

        val transcodingsWithMobile = (transcodings + mobileTranscodings).distinctBy { it.url }

        // Widevine (`ctr-encrypted-hls`) candidates are only offered once a CDM is registered: the
        // license cannot be answered without one, and a protected fragment without a key is noise.
        // Downloads use them too — DrmStreamDownloader writes a decrypted, clear file — so a track
        // that exists nowhere else can be saved and then played back without any CDM at all.
        //
        // [canLicense] drops out of the first `403` from the licence server: a CDM that is installed
        // but refused would otherwise send every protected track into a licence exchange that cannot
        // succeed. Returning no candidate here is what lets the caller fall through to its providers
        // and its 30 s preview.
        // The user's switch comes first: turned off, not even the CDM is loaded, and the caller moves
        // straight on to its other sources.
        val preferences = PlayerPreferences()
        val protectedEnabled = preferences.getProtectedTracksEnabled()
        // The CDM is only loaded once a protected candidate is actually needed. Without the ktcdm daemon it
        // runs inside this process (a browser's module: ~54 MB of private memory, never unloaded), and most
        // tracks offer a clear stream that is tried first. Encrypted candidates come
        // last in the list, so asking [canLicense] (which loads it) is deferred until the loop reaches
        // one, or until every candidate is encrypted.
        val offersProtected = transcodingsWithMobile.any { isEncrypted(it.format?.protocol) }
        var candidates = buildTranscodingCandidates(
            transcodingsWithMobile, qualityPref, forDownload, allowDrm = protectedEnabled && offersProtected
        )
        if (candidates.isNotEmpty() && candidates.all { isEncrypted(it.format?.protocol) } && !SoundCloudDrm.canLicense) {
            candidates = emptyList()
        }

        if (candidates.isEmpty()) {
            if (protectedEnabled) {
                notifyIfOnlyProtected(transcodingsWithMobile)
            } else if (!forDownload && com.alananasss.kittytune.data.drm.ProtectedTracksNotice.onlyProtected(transcodingsWithMobile)) {
                // Off by default on Windows: offered once, when a track that needed it went elsewhere. A switch
                // the user turned off themselves needs no notice (ProtectedTracksNotice checks).
                com.alananasss.kittytune.data.drm.ProtectedTracksNotice.onProtectedTrackSkipped()
            }
            return null
        }

        val token = SessionManager.awaitFreshAccessToken(
            force = tokenManagerShouldRefresh()
        ) ?: TokenManager.getAccessToken()
        var mutableToken = token

        val streamClient = client.newBuilder().followRedirects(false).build()

        for (candidate in candidates) {
            val protocol = candidate.format?.protocol ?: continue
            // Every clear candidate failed: only now is the CDM worth loading.
            if (isEncrypted(protocol) && !SoundCloudDrm.canLicense) continue
            val apiUrl = toMobileMediaUrl(candidate.url ?: continue)

            val isMobileApi = apiUrl.contains("api-mobile.soundcloud.com")
            if (isMobileApi && candidate.preset == "abr_sq" && protocol == "hls") continue
            fun urlWithClientId(cid: String): String =
                if (apiUrl.contains("?")) "$apiUrl&client_id=$cid" else "$apiUrl?client_id=$cid"

            val primaryClientId = if (isMobileApi || !mutableToken.isNullOrEmpty()) {
                Config.OFFICIAL_CLIENT_ID
            } else {
                Config.CLIENT_ID
            }

            var streamInfoResponse: okhttp3.Response? = null
            try {
                streamInfoResponse = streamClient.newCall(buildStreamInfoRequest(urlWithClientId(primaryClientId), mutableToken)).execute()

                if (!streamInfoResponse.isSuccessful && streamInfoResponse.code !in 300..399 && isAuthFailure(streamInfoResponse.code)) {
                    val refreshedToken = SessionManager.awaitFreshAccessToken(staleToken = mutableToken, force = true)
                    var triedUnauthOfficial = mutableToken.isNullOrEmpty() && primaryClientId == Config.OFFICIAL_CLIENT_ID
                    if (!refreshedToken.isNullOrEmpty() && refreshedToken != mutableToken) {
                        streamInfoResponse.close()
                        streamInfoResponse = null
                        mutableToken = refreshedToken
                        streamInfoResponse = streamClient.newCall(buildStreamInfoRequest(urlWithClientId(Config.OFFICIAL_CLIENT_ID), mutableToken)).execute()
                    } else if (!mutableToken.isNullOrEmpty()) {
                        streamInfoResponse.close()
                        streamInfoResponse = null
                        mutableToken = null
                        val unauthClientId = if (isMobileApi) Config.OFFICIAL_CLIENT_ID else Config.CLIENT_ID
                        if (unauthClientId == Config.OFFICIAL_CLIENT_ID) triedUnauthOfficial = true
                        streamInfoResponse = streamClient.newCall(buildStreamInfoRequest(urlWithClientId(unauthClientId), null)).execute()
                    }
                    if (!triedUnauthOfficial && !streamInfoResponse.isSuccessful && streamInfoResponse.code !in 300..399 && isAuthFailure(streamInfoResponse.code) && Config.CLIENT_ID != Config.OFFICIAL_CLIENT_ID) {
                        streamInfoResponse.close()
                        streamInfoResponse = null
                        streamInfoResponse = streamClient.newCall(buildStreamInfoRequest(urlWithClientId(Config.OFFICIAL_CLIENT_ID), null)).execute()
                    }
                }

                val response = streamInfoResponse
                var streamInfoUrl: String? = null
                var licenseAuthToken: String? = null

                if (response.isRedirect || response.code in 300..399) {
                    val rawLocation = response.header("Location")
                    streamInfoUrl = if (!rawLocation.isNullOrEmpty()) {
                        if (rawLocation.startsWith("/")) {
                            "${response.request.url.scheme}://${response.request.url.host}$rawLocation"
                        } else {
                            rawLocation
                        }
                    } else null
                    licenseAuthToken = response.header("x-sc-license-auth-token")
                    response.close()
                    streamInfoResponse = null
                } else if (response.isSuccessful) {
                    val body = response.body?.string()
                    response.close()
                    streamInfoResponse = null
                    if (!body.isNullOrEmpty()) {
                        try {
                            val json = JSONObject(body)
                            streamInfoUrl = json.optString("url", null)
                            licenseAuthToken = json.optString("licenseAuthToken", null)
                        } catch (_: Exception) {
                            streamInfoUrl = response.request.url.toString()
                        }
                    }
                } else {
                    response.close()
                    streamInfoResponse = null
                    continue
                }

                if (streamInfoUrl.isNullOrEmpty()) continue

                // A protected stream is only playable with the JWT that buys its Widevine license. When
                // the server omits it, this candidate is dead weight: try the next one instead of handing
                // the engine a stream that will fail at the first fragment.
                val needsLicense = protocol.contains("encrypted", ignoreCase = true)
                if (needsLicense && licenseAuthToken.isNullOrEmpty()) {
                    Logger.d("StreamResolver", "Encrypted candidate without a license token, skipping")
                    continue
                }

                val resolvedMime = when {
                    streamInfoUrl.contains(".mp3") -> "audio/mpeg"
                    streamInfoUrl.contains(".m4a") || streamInfoUrl.contains(".mp4") -> "audio/mp4"
                    streamInfoUrl.contains(".ogg") -> "audio/ogg"
                    else -> candidate.format?.mimeType
                }

                val isHlsLike = protocol == "hls" || protocol.contains("encrypted-hls") || streamInfoUrl.contains(".m3u8")
                if (isHlsLike) {
                    com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.onStreamResolved(track.id, candidate.preset, protocol, candidate.quality)
                    return ResolvedStream(streamInfoUrl, licenseAuthToken, mimeType = resolvedMime, source = "soundcloud")
                }

                // Progressive stream: if already a CDN media URL (sndcdn.com or .mp3), return directly without extra network request
                if (streamInfoUrl.contains("sndcdn.com") || streamInfoUrl.contains(".mp3") || streamInfoUrl.contains("media-streaming.soundcloud.cloud")) {
                    com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.onStreamResolved(track.id, candidate.preset, protocol, candidate.quality)
                    return ResolvedStream(streamInfoUrl, licenseAuthToken, mimeType = resolvedMime, source = "soundcloud")
                }

                val finalRequest = okhttp3.Request.Builder().url(streamInfoUrl).head().build()
                val finalResponse = try {
                    client.newCall(finalRequest).execute()
                } catch (_: Exception) {
                    client.newCall(okhttp3.Request.Builder().url(streamInfoUrl).build()).execute()
                }
                val finalUrl = finalResponse.use { resp ->
                    if (!resp.isSuccessful && resp.code !in 300..399) {
                        if (resp.request.method == "HEAD") {
                            client.newCall(okhttp3.Request.Builder().url(streamInfoUrl).build()).execute().use { getResp ->
                                if (!getResp.isSuccessful) null else getResp.request.url.toString()
                            }
                        } else null
                    } else resp.request.url.toString()
                } ?: continue
                val finalMime = when {
                    finalUrl.contains(".mp3") -> "audio/mpeg"
                    finalUrl.contains(".m4a") || finalUrl.contains(".mp4") -> "audio/mp4"
                    finalUrl.contains(".ogg") -> "audio/ogg"
                    else -> resolvedMime
                }
                com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.onStreamResolved(track.id, candidate.preset, protocol, candidate.quality)
                return ResolvedStream(finalUrl, licenseAuthToken, mimeType = finalMime, source = "soundcloud")
            } catch (e: Exception) {
                e.printStackTrace()
                continue
            } finally {
                runCatching { streamInfoResponse?.close() }
            }
        }

        if (prefs.getYouTubeFallbackEnabled()) {
            val url = resolveViaNewPipe(track)
            return url?.let { ResolvedStream(it, source = "youtube") }
        }
        return null
    }

    private fun tokenManagerShouldRefresh(): Boolean = TokenManager.shouldRefreshAccessToken()

    /** `ctr-encrypted-hls`, `cbc-encrypted-hls`: the protocols that need the Widevine CDM. */
    internal fun isEncrypted(protocol: String?): Boolean = protocol?.contains("encrypted", ignoreCase = true) == true

    internal fun buildTranscodingCandidates(
        transcodings: List<com.alananasss.kittytune.domain.Transcoding>,
        qualityPref: String,
        forDownload: Boolean,
        allowDrm: Boolean
    ): List<com.alananasss.kittytune.domain.Transcoding> {
        val candidates = mutableListOf<com.alananasss.kittytune.domain.Transcoding>()
        val playable = transcodings.filter { it.snipped != true }.ifEmpty { transcodings }

        if (qualityPref == "LOW") {
            for (preset in listOf("opus_64k", "aac_64k", "aac_96k")) {
                playable.filter { it.preset == preset && it.format?.protocol == "hls" }.forEach {
                    if (it !in candidates) candidates.add(it)
                }
            }
            playable.filter { it.format?.protocol == "hls" && it.format.mimeType?.contains("mpeg") == true }.forEach {
                if (it !in candidates) candidates.add(it)
            }
            playable.filter { it.format?.protocol == "hls" }.forEach {
                if (it !in candidates) candidates.add(it)
            }
            playable.filter { it.format?.protocol == "progressive" }.forEach {
                if (it !in candidates) candidates.add(it)
            }
        } else {
            // Prefer HQ AAC HLS (256k / 160k "HQ Free") first, then 128k MP3 progressive/HLS, then lower HLS tiers.
            for (preset in listOf("aac_256k", "aac_160k")) {
                playable.filter { it.preset == preset && it.format?.protocol == "hls" }.forEach {
                    if (it !in candidates) candidates.add(it)
                }
            }
            playable.filter { it.format?.protocol == "progressive" }.forEach {
                if (it !in candidates) candidates.add(it)
            }
            playable.filter { it.format?.protocol == "hls" && it.format.mimeType?.contains("mpeg") == true }.forEach {
                if (it !in candidates) candidates.add(it)
            }
            for (preset in listOf("aac_96k", "opus_64k", "abr_sq")) {
                playable.filter { it.preset == preset && it.format?.protocol == "hls" }.forEach {
                    if (it !in candidates) candidates.add(it)
                }
            }
            playable.filter { it.format?.protocol == "hls" }.forEach {
                if (it !in candidates) candidates.add(it)
            }
        }

        if (allowDrm) {
            val cencPresets = if (qualityPref == "LOW") listOf("aac_96k", "aac_160k", "abr_sq") else listOf("aac_256k", "aac_160k", "aac_96k", "abr_sq")
            for (preset in cencPresets) {
                playable.filter { it.preset == preset && it.format?.protocol == "ctr-encrypted-hls" }.forEach {
                    if (it !in candidates) candidates.add(it)
                }
            }
            for (preset in cencPresets) {
                playable.filter { it.preset == preset && it.format?.protocol == "cbc-encrypted-hls" }.forEach {
                    if (it !in candidates) candidates.add(it)
                }
            }
            playable.filter { it.format?.protocol?.contains("encrypted") == true }.forEach {
                if (it !in candidates) candidates.add(it)
            }
        }

        return candidates
    }

    /** When the last "protected track, no CDM" notice was shown, so a queue of them shows one. */
    private val lastDrmNoticeAt = java.util.concurrent.atomic.AtomicLong(0L)
    private const val DRM_NOTICE_INTERVAL_MS = 60_000L

    /**
     * Explains why a track that only exists as CENC-encrypted HLS will not play.
     *
     * Such a track has no plain fallback, so resolution finds nothing and the player skips it, which is
     * indistinguishable from a broken track. Rate limited, because a queue full of protected tracks
     * would otherwise raise a notice per skip.
     */
    private fun notifyIfOnlyProtected(transcodings: List<com.alananasss.kittytune.domain.Transcoding>) {
        if (SoundCloudDrm.isAvailable) return
        if (!com.alananasss.kittytune.data.drm.ProtectedTracksNotice.onlyProtected(transcodings)) return
        val now = System.currentTimeMillis()
        if (now - lastDrmNoticeAt.getAndSet(now) < DRM_NOTICE_INTERVAL_MS) return
        // Shown by the main screen's notice host (the platform-specific advice is chosen there). It went through
        // Toaster before, whose messages nothing on the desktop ever displayed.
        com.alananasss.kittytune.data.drm.ProtectedTracksNotice.onProtectedTrackUnavailable()
    }

    private fun buildStreamInfoRequest(url: String, token: String?): okhttp3.Request {
        val isMobileApi = url.contains("api-mobile.soundcloud.com")
        val userAgent = if (isMobileApi) {
            "SoundCloud/2026.12.04-beta (Android 14; Pixel 8)"
        } else {
            Config.USER_AGENT
        }

        val builder = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", if (isMobileApi) "*/*" else "application/json")

        if (isMobileApi) {
            builder.header("App-Version", "384071")
        }

        if (!isMobileApi) {
            builder.header("Origin", "https://soundcloud.com")
            builder.header("Referer", "https://soundcloud.com/")
        }

        if (!token.isNullOrEmpty() && token != "null") {
            builder.header("Authorization", "OAuth $token")
        }

        if (!isMobileApi) {
            CookieStore.cookieHeader("https://soundcloud.com")?.let {
                builder.header("Cookie", it)
            }
        }

        return builder.build()
    }

    private fun isAuthFailure(code: Int): Boolean = code == 401 || code == 403

    suspend fun resolveStreamForBeatAnalysis(track: Track): ResolvedStream? {
        return withContext(Dispatchers.IO) {
            val cached = cachedStreamUrl(track)
            if (!cached.isNullOrBlank()) {
                Logger.d("StreamResolver", "[BeatAnalysis] Using cached stream for '${track.title}'")
                return@withContext ResolvedStream(cached)
            }

            val scStream = try {
                resolveFromSoundCloudWithDrm(track, forDownload = true)
            } catch (e: Exception) {
                Logger.w("StreamResolver", "[BeatAnalysis] Failed resolving SoundCloud stream: ${e.message}")
                null
            }
            if (scStream != null) {
                Logger.d("StreamResolver", "[BeatAnalysis] Using SoundCloud stream for '${track.title}' (drm=${scStream.isDrmProtected})")
                return@withContext scStream
            }

            val prefs = PlayerPreferences()
            if (prefs.getYouTubeFallbackEnabled()) {
                val ytUrl = try { resolveViaNewPipe(track) } catch (_: Exception) { null }
                if (ytUrl != null) {
                    Logger.d("StreamResolver", "[BeatAnalysis] Got YouTube stream for '${track.title}'")
                    return@withContext ResolvedStream(ytUrl)
                }
            }

            val providerStream = try {
                resolveViaProviders(track, forDownload = true)
            } catch (_: Exception) { null }
            if (providerStream != null) {
                Logger.d("StreamResolver", "[BeatAnalysis] Using provider stream for '${track.title}'")
                return@withContext providerStream
            }

            Logger.d("StreamResolver", "[BeatAnalysis] No stream found for '${track.title}'")
            null
        }
    }
}

