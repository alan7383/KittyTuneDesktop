package com.alananasss.kittytune.data.yearlyplayback

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.domain.GraphQlRequest
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.utils.Logger
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * SoundCloud Wrapped / Yearly Playback repository for KittyTune Desktop.
 *
 * Queries SoundCloud's live GraphQL endpoints (`yearlyFanPlayback2026`, `yearlyCreatorPlayback2026`,
 * `yearlyFanPlayback2025`, `yearlyCreatorPlayback2025`, `yourSc2024`) and probes official
 * archive system-playlists (`soundcloud:system-playlists:your-playback:<userId>:<year>`).
 */
class YearlyPlaybackRepository(
    private val api: SoundCloudApi = RetrofitClient.create(),
) {

    suspend fun isPlaybackAvailable(
        year: Int = 2026,
        target: YearlyPlaybackTarget = YearlyPlaybackTarget.FAN,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val (fieldKey, queryStr, vars) = when {
                year >= 2026 -> {
                    val key = if (target == YearlyPlaybackTarget.FAN) "yearlyFanPlayback2026" else "yearlyCreatorPlayback2026"
                    val q = """
                        query YearlyPlayback(${'$'}includeUpsell: Boolean!) {
                            $key(includeUpsell: ${'$'}includeUpsell) {
                                assets { assetId }
                            }
                        }
                    """.trimIndent()
                    Triple(key, q, mapOf<String, Any>("includeUpsell" to false))
                }
                year == 2025 -> {
                    val key = if (target == YearlyPlaybackTarget.FAN) "yearlyFanPlayback2025" else "yearlyCreatorPlayback2025"
                    val q = """
                        query YearlyPlayback {
                            $key {
                                assets { assetId }
                            }
                        }
                    """.trimIndent()
                    Triple(key, q, emptyMap<String, Any>())
                }
                else -> return@withContext false
            }

            val resp = api.postGraphQl(
                "https://graph.soundcloud.com/graphql",
                GraphQlRequest("YearlyPlayback", queryStr, vars),
            )
            val dataObj = resp.getAsJsonObject("data") ?: return@runCatching false
            if (!dataObj.has(fieldKey) || dataObj.get(fieldKey).isJsonNull) return@runCatching false
            val playbackObj = dataObj.getAsJsonObject(fieldKey) ?: return@runCatching false
            val assets = playbackObj.getAsJsonArray("assets")
            assets != null && assets.size() > 0
        }.getOrDefault(false)
    }

    suspend fun fetchHubAvailability(
        userId: String,
        featuredYear: Int,
        isGuest: Boolean,
    ): WrappedHubAvailability = withContext(Dispatchers.IO) {
        if (isGuest || userId.isBlank()) {
            return@withContext WrappedHubAvailability(isChecking = false)
        }

        val playlistYears = (featuredYear downTo 2023).toList()
        val storyYears = buildList {
            add(featuredYear)
            if (featuredYear > 2026) add(2026)
            add(2025)
        }.distinct()

        val playlistJobs = playlistYears.map { yr ->
            async {
                val exists = runCatching {
                    val pl = com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                        .fetchPlaylistResult(api, "soundcloud:system-playlists:your-playback:$userId:$yr")
                        .playlist
                    pl.id > 0 || (pl.trackCount ?: 0) > 0 || pl.tracks?.isNotEmpty() == true
                }.getOrDefault(false)
                yr to exists
            }
        }
        val fanJobs = storyYears.map { yr ->
            async { yr to isPlaybackAvailable(yr, YearlyPlaybackTarget.FAN) }
        }
        val creatorJobs = storyYears.filter { it >= 2026 }.map { yr ->
            async { yr to isPlaybackAvailable(yr, YearlyPlaybackTarget.CREATOR) }
        }

        WrappedHubAvailability(
            isChecking = false,
            playlistAvailable = playlistJobs.awaitAll().toMap(),
            fanStoryAvailable = fanJobs.awaitAll().toMap(),
            creatorStoryAvailable = creatorJobs.awaitAll().toMap(),
        )
    }

    suspend fun fetchData(
        target: YearlyPlaybackTarget = YearlyPlaybackTarget.FAN,
        variant: YearlyPlaybackVariant = YearlyPlaybackVariant.CURRENT_YEAR,
        year: Int = 2026,
    ): Result<YearlyPlaybackData> = withContext(Dispatchers.IO) {
        val requestedYear = when {
            year >= 2026 || (year == -1 && variant == YearlyPlaybackVariant.CURRENT_YEAR) -> 2026
            year == 2025 || (year == -1 && variant == YearlyPlaybackVariant.PREVIOUS_YEAR) -> 2025
            year in 2023..2024 -> year
            else -> 2026
        }

        if (requestedYear == 2026 || requestedYear == 2025) {
            val remoteResult = fetchFromSoundCloud(target, requestedYear)
            return@withContext remoteResult.map { data ->
                if (data.blocks.isNotEmpty()) {
                    Logger.e(TAG, "Loaded SoundCloud Wrapped $requestedYear ($target): ${data.blocks.size} blocks, ${data.imageAssets.size} assets")
                    data
                } else {
                    YearlyPlaybackData(emptyList())
                }
            }
        }
        Result.success(YearlyPlaybackData(emptyList()))
    }

    private suspend fun fetchFromSoundCloud(
        target: YearlyPlaybackTarget,
        requestedYear: Int,
    ): Result<YearlyPlaybackData> = runCatching {
        val (queryStr, variables) = if (requestedYear >= 2026) {
            val q = if (target == YearlyPlaybackTarget.FAN) FAN_QUERY_2026 else CREATOR_QUERY_2026
            q to mapOf<String, Any>("includeUpsell" to false)
        } else {
            val q = if (target == YearlyPlaybackTarget.FAN) FAN_QUERY_2025 else CREATOR_QUERY_2025
            q to emptyMap()
        }

        val request = GraphQlRequest(
            operationName = "YearlyPlayback",
            query = queryStr,
            variables = variables,
        )
        val responseJson = api.postGraphQl("https://graph.soundcloud.com/graphql", request)
        parseSoundCloudResponse(responseJson, target, requestedYear)
            ?: YearlyPlaybackData(emptyList())
    }

    suspend fun fetchOrLoadCachedRivBytes(
        riveUrl: String?,
        year: Int,
        target: YearlyPlaybackTarget,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val candidateUrls = buildList {
            riveUrl?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            if (year >= 2026) {
                add(FALLBACK_RIVE_2026_FAN_URL)
            } else if (year == 2025) {
                val slug = if (target == YearlyPlaybackTarget.CREATOR) "creators" else "fans"
                add("https://assets.web.soundcloud.cloud/n/animations/ysc2025-$slug-v1.riv")
            }
        }.distinct()

        val cacheDir = File(AppDirs.cacheDir, "wrapped_rive").apply { mkdirs() }
        for (url in candidateUrls) {
            val cacheFile = File(cacheDir, "${sha256Hex(url)}.riv")
            if (cacheFile.isFile && cacheFile.length() > 16L) {
                val cached = runCatching { cacheFile.readBytes() }.getOrNull()
                if (cached != null && hasRiveHeader(cached)) {
                    return@withContext cached
                }
            }
            val downloaded = fetchBinaryUrl(url)
            if (downloaded != null && hasRiveHeader(downloaded)) {
                runCatching { cacheFile.writeBytes(downloaded) }
                return@withContext downloaded
            }
        }
        null
    }

    suspend fun fetchPlaylistByUrn(urn: String): Playlist? = withContext(Dispatchers.IO) {
        val trimmed = urn.trim()
        if (trimmed.isEmpty()) return@withContext null
        runCatching {
            when {
                trimmed.startsWith("soundcloud:system-playlists:") ->
                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                        .fetchPlaylistResult(api, trimmed).playlist
                else -> {
                    val id = extractPlaylistId(trimmed)
                    if (id > 0L) com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                        .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.playlistUrnForId(id)).playlist else null
                }
            }
        }.onFailure { err ->
            Logger.e(TAG, "Failed fetching playlist for URN $trimmed: ${err.message}")
        }.getOrNull()
    }

    companion object {
        private const val TAG = "YearlyPlaybackRepo"
        private const val FALLBACK_RIVE_2026_FAN_URL =
            "https://assets.web.soundcloud.cloud/n/animations/fans2026-2026.11.30-90ec78.riv"

        private val assetHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun fetchBinaryUrl(url: String): ByteArray? = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "*/*")
                .build()
            assetHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body.bytes()
            }
        }.getOrNull()

        private fun hasRiveHeader(bytes: ByteArray): Boolean =
            bytes.size >= 4 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'V'.code.toByte() &&
                bytes[3] == 'E'.code.toByte()

        private fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(24)

        private val TIMELINE_SCHEMA = """
            __typename
            ... on ArtboardItem {
                backgroundTrackId
                durationMs
                artboardId
                shareUrn
                textRuns {
                    key
                    value
                }
                actions {
                    __typename
                    ... on DeeplinkAction {
                        trigger
                        deeplink
                    }
                    ... on TogglePlaylistLikeAction {
                        trigger
                        playlistUrn
                        stateBinding
                    }
                }
            }
            ... on SavePlaylistItem {
                backgroundTrackId
                durationMs
                artworkUrl
                backgroundImageUrl
                text
                activeTitle
                inactiveTitle
                urn
            }
            ... on OpenInsightsItem {
                backgroundTrackId
                durationMs
                backgroundImageUrl
                text
                title
            }
        """.trimIndent()

        private val BACKGROUND_TRACKS_SCHEMA = """
            backgroundTrackId
            track {
                __typename
                ... on Track {
                    urn
                    title
                    fullDuration
                    snipDuration
                    waveformUrl
                    artworkUrlTemplate
                    permalinkUrl
                    user {
                        urn
                        name
                        username
                        avatarUrl
                    }
                }
            }
        """.trimIndent()

        val FAN_QUERY_2026 = """
            query YearlyPlayback(${'$'}includeUpsell: Boolean!) {
                yearlyFanPlayback2026(includeUpsell: ${'$'}includeUpsell) {
                    assets {
                        assetId
                        url
                    }
                    timeline {
                        $TIMELINE_SCHEMA
                    }
                    backgroundTracks {
                        $BACKGROUND_TRACKS_SCHEMA
                    }
                }
            }
        """.trimIndent()

        val CREATOR_QUERY_2026 = """
            query YearlyPlayback(${'$'}includeUpsell: Boolean!) {
                yearlyCreatorPlayback2026(includeUpsell: ${'$'}includeUpsell) {
                    assets {
                        assetId
                        url
                    }
                    timeline {
                        $TIMELINE_SCHEMA
                    }
                    backgroundTracks {
                        $BACKGROUND_TRACKS_SCHEMA
                    }
                }
            }
        """.trimIndent()

        val FAN_QUERY_2025 = """
            query YearlyPlayback {
                yearlyFanPlayback2025 {
                    assets {
                        assetId
                        url
                    }
                    timeline {
                        $TIMELINE_SCHEMA
                    }
                    backgroundTracks {
                        $BACKGROUND_TRACKS_SCHEMA
                    }
                }
            }
        """.trimIndent()

        val CREATOR_QUERY_2025 = """
            query YearlyPlayback {
                yearlyCreatorPlayback2025 {
                    assets {
                        assetId
                        url
                    }
                    timeline {
                        $TIMELINE_SCHEMA
                    }
                    backgroundTracks {
                        $BACKGROUND_TRACKS_SCHEMA
                    }
                }
            }
        """.trimIndent()

        fun extractPlaylistId(urn: String): Long {
            val simpleMatch = Regex("soundcloud:playlists:(\\d+)").find(urn)
            if (simpleMatch != null) {
                return simpleMatch.groupValues[1].toLongOrNull() ?: fallbackPlaylistId(urn)
            }
            return fallbackPlaylistId(urn)
        }

        private fun fallbackPlaylistId(urn: String): Long =
            kotlin.math.abs(urn.hashCode().toLong())

        fun parseTrackStub(trackObj: JsonObject): ApiYearlyTrackStub {
            val userObj = trackObj.get("user")?.takeIf { it.isJsonObject }?.asJsonObject
            val user = userObj?.let { u ->
                ApiYearlyUserStub(
                    urn = u.optString("urn"),
                    name = u.optString("name"),
                    username = u.optString("username"),
                    avatarUrl = u.optString("avatarUrl"),
                )
            }
            return ApiYearlyTrackStub(
                urn = trackObj.optString("urn"),
                title = trackObj.optString("title"),
                fullDuration = trackObj.optLong("fullDuration"),
                snipDuration = trackObj.optLong("snipDuration"),
                waveformUrl = trackObj.optString("waveformUrl"),
                artworkUrlTemplate = trackObj.optString("artworkUrlTemplate"),
                permalinkUrl = trackObj.optString("permalinkUrl"),
                user = user,
            )
        }

        fun parseTimeline(
            timelineArray: JsonArray,
            bgTracksArray: JsonArray,
            isLikedCheck: (Long) -> Boolean = { plId ->
                runCatching { LikeRepository.isPlaylistLiked(plId) }.getOrDefault(false)
            },
        ): List<Block> {
            val bgTracksMap = mutableMapOf<String, ApiYearlyTrackStub>()
            bgTracksArray.forEach { elem ->
                if (elem.isJsonObject) {
                    val obj = elem.asJsonObject
                    val id = obj.optString("backgroundTrackId").orEmpty()
                    val trackObj = obj.get("track")?.takeIf { it.isJsonObject }?.asJsonObject
                    if (id.isNotEmpty() && trackObj != null) {
                        bgTracksMap[id] = parseTrackStub(trackObj)
                    }
                }
            }

            val blocks = mutableListOf<Block>()
            timelineArray.forEachIndexed { index, elem ->
                if (!elem.isJsonObject) return@forEachIndexed
                val item = elem.asJsonObject
                val typename = item.optString("__typename").orEmpty()
                val duration = item.optInt("durationMs") ?: 7000
                val bgId = item.optString("backgroundTrackId")
                val bgTrack = if (!bgId.isNullOrEmpty()) bgTracksMap[bgId] else null

                when (typename) {
                    "ArtboardItem" -> {
                        val artboardId = item.optString("artboardId") ?: "artboard_$index"
                        val shareUrn = item.optString("shareUrn")
                        val runsEl = item.get("textRuns")
                        val textRuns = if (runsEl != null && runsEl.isJsonArray) {
                            runsEl.asJsonArray.mapNotNull { r ->
                                if (!r.isJsonObject) return@mapNotNull null
                                val rObj = r.asJsonObject
                                val key = rObj.optString("key") ?: return@mapNotNull null
                                val value = rObj.optString("value") ?: ""
                                ArtBoardTextRun(key, value)
                            }
                        } else {
                            emptyList()
                        }

                        val actionsEl = item.get("actions")
                        val actions = if (actionsEl != null && actionsEl.isJsonArray) {
                            actionsEl.asJsonArray.mapNotNull { actionElem ->
                                if (!actionElem.isJsonObject) return@mapNotNull null
                                val a = actionElem.asJsonObject
                                val actionType = a.optString("__typename").orEmpty()
                                val trigger = a.optString("trigger")?.takeIf { it.isNotBlank() }
                                    ?: return@mapNotNull null
                                when (actionType) {
                                    "DeeplinkAction" -> {
                                        val deeplink = a.optString("deeplink")
                                        if (!deeplink.isNullOrBlank()) ArtboardAction.Deeplink(trigger, deeplink) else null
                                    }
                                    "TogglePlaylistLikeAction" -> {
                                        val playlistUrn = a.optString("playlistUrn")
                                        val stateBinding = a.optString("stateBinding")
                                        if (!playlistUrn.isNullOrBlank() && !stateBinding.isNullOrBlank()) {
                                            ArtboardAction.TogglePlaylistLike(trigger, playlistUrn, stateBinding)
                                        } else {
                                            null
                                        }
                                    }
                                    else -> null
                                }
                            }
                        } else {
                            emptyList()
                        }

                        blocks.add(
                            Block.ArtBoard(
                                artboardId = artboardId,
                                durationMs = duration,
                                index = index,
                                backgroundTrack = bgTrack,
                                textRuns = textRuns,
                                actions = actions,
                                shareUrn = shareUrn,
                            )
                        )
                    }
                    "SavePlaylistItem" -> {
                        val rawArtwork = item.optString("artworkUrl").orEmpty()
                        val artworkUrl = if (rawArtwork.isNotEmpty() && rawArtwork != "null") {
                            rawArtwork
                        } else {
                            bgTrack?.artworkUrlTemplate.orEmpty()
                        }
                        val backgroundImageUrl = item.optString("backgroundImageUrl").orEmpty()
                        val text = item.optString("text").orEmpty()
                        val activeTitle = item.optString("activeTitle") ?: "Save to Your Library"
                        val inactiveTitle = item.optString("inactiveTitle") ?: "Saved to Library"
                        val urn = item.optString("urn").orEmpty()
                        val plId = extractPlaylistId(urn)
                        blocks.add(
                            Block.SavePlaylist(
                                artboardId = "SavePlaylist_$index",
                                durationMs = duration,
                                index = index,
                                backgroundTrack = bgTrack,
                                playlistArtwork = artworkUrl,
                                backgroundImageUrl = backgroundImageUrl,
                                text = text,
                                activeTitle = activeTitle,
                                inactiveTitle = inactiveTitle,
                                playlistUrn = urn,
                                isLiked = isLikedCheck(plId),
                            )
                        )
                    }
                    "OpenInsightsItem" -> {
                        val title = item.optString("title").orEmpty()
                        val text = item.optString("text").orEmpty()
                        val backgroundImageUrl = item.optString("backgroundImageUrl").orEmpty()
                        blocks.add(
                            Block.OpenInsights(
                                artboardId = "FinalSlide",
                                durationMs = duration,
                                index = index,
                                backgroundTrack = bgTrack,
                                backgroundImageUrl = backgroundImageUrl,
                                text = text,
                                title = title,
                            )
                        )
                    }
                }
            }
            return blocks
        }

        fun parseSoundCloudResponse(
            json: JsonObject,
            target: YearlyPlaybackTarget,
            requestedYear: Int,
            isLikedCheck: (Long) -> Boolean = { plId ->
                runCatching { LikeRepository.isPlaylistLiked(plId) }.getOrDefault(false)
            },
        ): YearlyPlaybackData? {
            val dataObj = json.get("data")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
            val key = if (requestedYear >= 2026) {
                if (target == YearlyPlaybackTarget.FAN) "yearlyFanPlayback2026" else "yearlyCreatorPlayback2026"
            } else {
                if (target == YearlyPlaybackTarget.FAN) "yearlyFanPlayback2025" else "yearlyCreatorPlayback2025"
            }

            if (!dataObj.has(key) || dataObj.get(key).isJsonNull) {
                return YearlyPlaybackData(emptyList())
            }

            val playbackData = dataObj.getAsJsonObject(key) ?: return YearlyPlaybackData(emptyList())
            val timelineArray = playbackData.get("timeline")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: return YearlyPlaybackData(emptyList())
            val bgTracksArray = playbackData.get("backgroundTracks")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: JsonArray()
            val assetsArray = playbackData.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: JsonArray()

            var riveUrl: String? = null
            val imageAssets = mutableListOf<ApiYearlyPlaybackAsset>()

            assetsArray.forEach { elem ->
                if (elem.isJsonObject) {
                    val obj = elem.asJsonObject
                    val id = obj.optString("assetId").orEmpty()
                    val url = obj.optString("url").orEmpty()
                    val isRiveAsset = url.substringBefore('?').endsWith(".riv", ignoreCase = true) ||
                        (id.startsWith("ysc", ignoreCase = true) && url.isNotEmpty())
                    if (isRiveAsset) {
                        riveUrl = url
                    } else if (url.isNotEmpty()) {
                        imageAssets.add(ApiYearlyPlaybackAsset(id, url))
                    }
                }
            }

            val blocks = parseTimeline(timelineArray, bgTracksArray, isLikedCheck)
            return YearlyPlaybackData(
                blocks = blocks,
                riveAssetUrl = riveUrl,
                imageAssets = imageAssets,
            )
        }
    }
}
