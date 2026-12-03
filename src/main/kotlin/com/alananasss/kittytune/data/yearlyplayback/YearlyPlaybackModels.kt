package com.alananasss.kittytune.data.yearlyplayback

import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.google.gson.JsonElement
import com.google.gson.JsonObject

enum class YearlyPlaybackTarget {
    FAN,
    CREATOR,
}

enum class YearlyPlaybackVariant {
    CURRENT_YEAR,
    PREVIOUS_YEAR,
    MOCK,
}

enum class ErrorType {
    NETWORK,
    SERVER,
}

data class ArtBoardTextRun(
    val key: String,
    val value: String,
)

sealed interface ArtboardAction {
    val trigger: String

    data class Deeplink(
        override val trigger: String,
        val deeplink: String,
    ) : ArtboardAction

    data class TogglePlaylistLike(
        override val trigger: String,
        val playlistUrn: String,
        val stateBinding: String,
    ) : ArtboardAction
}

data class ApiYearlyPlaybackAsset(
    val assetId: String,
    val url: String,
) {
    fun sizedUrl(size: String = "t500x500"): String = url.replace("{size}", size)
}

data class ApiYearlyUserStub(
    val urn: String? = null,
    val name: String? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
) {
    val numericId: Long
        get() = urn?.substringAfterLast(":")?.toLongOrNull() ?: 0L

    val displayName: String
        get() = name?.takeIf { it.isNotBlank() } ?: username.orEmpty()

    fun sizedAvatarUrl(size: String = "large"): String? = avatarUrl?.replace("{size}", size)
}

data class ApiYearlyTrackStub(
    val urn: String? = null,
    val title: String? = null,
    val fullDuration: Long? = null,
    val snipDuration: Long? = null,
    val waveformUrl: String? = null,
    val artworkUrlTemplate: String? = null,
    val permalinkUrl: String? = null,
    val user: ApiYearlyUserStub? = null,
) {
    val numericId: Long
        get() = urn?.substringAfterLast(":")?.toLongOrNull() ?: 0L

    fun sizedArtworkUrl(size: String = "t500x500"): String? =
        artworkUrlTemplate?.replace("{size}", size)

    fun toDomainTrack(): Track = Track(
        id = numericId,
        title = title,
        artworkUrl = sizedArtworkUrl("t500x500"),
        durationMs = fullDuration ?: snipDuration,
        user = user?.let { stub ->
            User(
                id = stub.numericId,
                username = stub.displayName.ifBlank { null },
                avatarUrl = stub.sizedAvatarUrl("large"),
                urn = stub.urn,
            )
        },
        permalinkUrl = permalinkUrl,
        fullDurationMs = fullDuration,
        source = "soundcloud",
        waveformUrl = waveformUrl,
    )
}

sealed class ApiYearlyPlaybackTimelineItem {
    abstract val backgroundTrackId: String?
    abstract val durationMs: Int?

    data class ArtboardItem(
        override val backgroundTrackId: String? = null,
        override val durationMs: Int? = null,
        val artboardId: String,
        val textRuns: List<ArtBoardTextRun>? = null,
        val shareUrn: String? = null,
        val actions: List<ArtboardAction>? = null,
    ) : ApiYearlyPlaybackTimelineItem()

    data class SavePlaylistItem(
        override val backgroundTrackId: String? = null,
        override val durationMs: Int? = null,
        val artworkUrl: String? = null,
        val backgroundImageUrl: String? = null,
        val text: String? = null,
        val activeTitle: String? = null,
        val inactiveTitle: String? = null,
        val urn: String? = null,
    ) : ApiYearlyPlaybackTimelineItem()

    data class OpenInsightsItem(
        override val backgroundTrackId: String? = null,
        override val durationMs: Int? = null,
        val backgroundImageUrl: String? = null,
        val text: String? = null,
        val title: String? = null,
    ) : ApiYearlyPlaybackTimelineItem()
}

sealed class Block {
    abstract val artboardId: String
    abstract val durationMs: Int
    abstract val index: Int
    abstract val backgroundTrack: ApiYearlyTrackStub?

    data class ArtBoard(
        override val artboardId: String,
        override val durationMs: Int,
        override val index: Int,
        override val backgroundTrack: ApiYearlyTrackStub? = null,
        val textRuns: List<ArtBoardTextRun> = emptyList(),
        val actions: List<ArtboardAction> = emptyList(),
        val shareUrn: String? = null,
    ) : Block() {
        fun textMap(): Map<String, String> = textRuns.associate { it.key to it.value }

        fun text(key: String): String? =
            textRuns.firstOrNull { it.key == key }?.value?.takeIf { it.isNotBlank() }
    }

    data class SavePlaylist(
        override val artboardId: String,
        override val durationMs: Int,
        override val index: Int,
        override val backgroundTrack: ApiYearlyTrackStub? = null,
        val playlistArtwork: String,
        val backgroundImageUrl: String,
        val text: String,
        val activeTitle: String,
        val inactiveTitle: String,
        val playlistUrn: String,
        val isLiked: Boolean,
    ) : Block()

    data class OpenInsights(
        override val artboardId: String,
        override val durationMs: Int,
        override val index: Int,
        override val backgroundTrack: ApiYearlyTrackStub? = null,
        val backgroundImageUrl: String,
        val text: String,
        val title: String,
    ) : Block()
}

data class YearlyPlaybackData(
    val blocks: List<Block>,
    val riveAssetUrl: String? = null,
    val imageAssets: List<ApiYearlyPlaybackAsset> = emptyList(),
) {
    private val imageLookup: Map<String, ApiYearlyPlaybackAsset> by lazy {
        imageAssets.associateBy { it.assetId }
    }

    fun imageUrl(assetId: String, size: String = "t500x500"): String? =
        imageLookup[assetId]?.sizedUrl(size)

    fun imagesWithPrefix(prefix: String, size: String = "t500x500"): List<String> =
        imageAssets
            .filter { it.assetId.startsWith(prefix) }
            .sortedBy { it.assetId }
            .map { it.sizedUrl(size) }
}

sealed interface YearlyPlaybackState {
    sealed interface Prepare : YearlyPlaybackState {
        data object InitData : Prepare
    }

    data object Empty : YearlyPlaybackState

    data class Error(val type: ErrorType = ErrorType.NETWORK) : YearlyPlaybackState

    data class Display(
        val block: Block,
        val totalBlocks: Int,
        val durationMs: Int,
    ) : YearlyPlaybackState
}

sealed interface YearlyPlaybackEvent {
    data object Start : YearlyPlaybackEvent
    data class Next(val fromIndex: Int, val toIndex: Int) : YearlyPlaybackEvent
    data class Previous(val fromIndex: Int, val toIndex: Int) : YearlyPlaybackEvent
    data class Pause(val index: Int) : YearlyPlaybackEvent
    data class Resume(val index: Int) : YearlyPlaybackEvent
    data class Share(val index: Int, val blockId: String) : YearlyPlaybackEvent
    data class LikePlaylist(val urn: String, val liked: Boolean) : YearlyPlaybackEvent
    data object Stop : YearlyPlaybackEvent
    data object Clear : YearlyPlaybackEvent
}

data class WrappedHubAvailability(
    val isChecking: Boolean = true,
    val playlistAvailable: Map<Int, Boolean> = emptyMap(),
    val fanStoryAvailable: Map<Int, Boolean> = emptyMap(),
    val creatorStoryAvailable: Map<Int, Boolean> = emptyMap(),
)

internal fun JsonObject.optString(key: String): String? {
    val el: JsonElement = get(key) ?: return null
    return if (el.isJsonPrimitive && el.asJsonPrimitive.isString) el.asString else null
}

internal fun JsonObject.optInt(key: String): Int? {
    val el: JsonElement = get(key) ?: return null
    return if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) runCatching { el.asInt }.getOrNull() else null
}

internal fun JsonObject.optLong(key: String): Long? {
    val el: JsonElement = get(key) ?: return null
    return if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) runCatching { el.asLong }.getOrNull() else null
}
