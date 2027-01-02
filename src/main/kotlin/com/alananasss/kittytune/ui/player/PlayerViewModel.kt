package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.ai.stems.StemMixer
import com.alananasss.kittytune.audio.ai.stems.StemSeparator
import com.alananasss.kittytune.data.translation.LyricsToTranslate
import com.alananasss.kittytune.data.translation.LyricsTranslation
import com.alananasss.kittytune.data.translation.LyricsTranslationStatus
import com.alananasss.kittytune.data.translation.TranslationAsk
import com.alananasss.kittytune.data.translation.TranslationConfig
import com.alananasss.kittytune.data.translation.TranslationFailure
import com.alananasss.kittytune.data.translation.TranslationLanguages
import com.alananasss.kittytune.data.translation.TranslationSettings
import com.alananasss.kittytune.data.translation.Translator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Update
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.Application
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.alananasss.kittytune.core.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alananasss.kittytune.media.MediaItem
import com.alananasss.kittytune.media.MediaMetadata
import com.alananasss.kittytune.media.Player
import com.alananasss.kittytune.media.Player as ExoPlayer
import com.alananasss.kittytune.R
import com.alananasss.kittytune.audio.ai.AiDetectionManager
import com.alananasss.kittytune.data.*
import com.alananasss.kittytune.data.discord.DiscordPresenceStatus
import com.alananasss.kittytune.data.discord.DiscordRPC
import com.alananasss.kittytune.data.discord.discordActivity
import com.alananasss.kittytune.data.sync.*
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.savedArtworkUri
import com.alananasss.kittytune.data.local.LyricsAlignment
import com.alananasss.kittytune.data.local.RadioEligibility
import com.alananasss.kittytune.data.local.LyricsDisplayStyle
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.together.TOGETHER_SYNC_TOLERANCE_MS
import com.alananasss.kittytune.data.together.TogetherSyncPlayback
import com.alananasss.kittytune.data.together.Together
import com.alananasss.kittytune.data.together.TogetherLinks
import com.alananasss.kittytune.data.together.togetherDiscordParty
import com.alananasss.kittytune.data.audio.AutoEqProfileData
import com.alananasss.kittytune.data.audio.ConnectedHeadphone
import com.alananasss.kittytune.data.audio.HeadphoneDetector
import com.alananasss.kittytune.data.audio.SavedEqProfile
import com.alananasss.kittytune.data.network.LrcLibClient
import com.alananasss.kittytune.data.ListeningStatsRepository
import com.alananasss.kittytune.data.network.LrcLibResponse
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.data.PlaybackTrackKey
import com.alananasss.kittytune.data.matchesPlayback
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.data.spotify.spotifyCatalogTrackId
import com.alananasss.kittytune.domain.*
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.alananasss.kittytune.ui.player.lyrics.LyricSinger
import com.alananasss.kittytune.ui.player.lyrics.isLeadVocal
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import com.alananasss.kittytune.data.cover.AnimatedCoverResolver
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URLEncoder
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import com.alananasss.kittytune.data.network.MAX_SOUNDCLOUD_COMMENT_LENGTH
import com.alananasss.kittytune.data.network.MobileCreateCommentRequest
import com.alananasss.kittytune.data.network.MusixmatchClient
import com.alananasss.kittytune.data.network.SoundCloudCommentError
import com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker
import com.alananasss.kittytune.data.network.classifySoundCloudCommentError
import com.alananasss.kittytune.data.network.ensureReplyMention
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.network.fetchTracksByIdStringMobile
import com.alananasss.kittytune.data.network.normalizeMobileCommentBody
import com.alananasss.kittytune.data.network.parseSoundCloudUrnId
import com.alananasss.kittytune.data.network.resolveMobileCommentTrackTime
import com.alananasss.kittytune.data.network.fetchTracksByIdStringMobile
import com.alananasss.kittytune.utils.Logger
import kotlin.time.Duration.Companion.milliseconds

import com.alananasss.kittytune.data.lyrics.providers.*
import com.alananasss.kittytune.data.lyrics.clients.*

enum class CommentSort(
    val value: String,
    val labelResId: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    NEWEST("newest", "sort_newest", Icons.Rounded.Update),
    TIMESTAMP("track-timestamp", "sort_timestamp", Icons.Rounded.Timeline),
    OLDEST("oldest", "sort_oldest", Icons.Rounded.History),
    POPULAR("popular", "profile_tab_popular", Icons.Rounded.Whatshot),
}

enum class LyricsMode { SYNCED, PLAIN }

/** A held mix starts this long before the last line is done, so the line's end is the start of the fade. */
private const val LYRICS_MIX_LEAD_MS = 2_500L

/** How long a lyrics source gets before the others are judged without it. */
private const val LYRICS_SOURCE_TIMEOUT_MS = 7_000L

/** How long after a seek the automix waits before it may start a mix. */
private const val MIX_AFTER_SEEK_MS = 2_000L

/** How long after a track's lyrics settle the search-by-hand starts on its own, so it never competes with them. */
private const val BACKGROUND_LYRICS_SEARCH_DELAY_MS = 1_500L

data class UnifiedLyricResult(
    val id: String,
    val name: String,
    val artistName: String,
    val albumName: String?,
    val durationSec: Double,
    val hasLineSync: Boolean,
    val hasWordSync: Boolean,
    val provider: String,
    val rawContent: String? = null,
    val previewText: String? = null
) {
    val key: String get() = "${PreferredLyricsProvider.fromName(provider)?.name ?: provider}/$id"
}

class PlayerViewModel(application: Application) : AndroidViewModel(application), com.alananasss.kittytune.data.together.TogetherPlayer {
    // configure() captures state synchronously in init, including a restored nonempty queue.
    // The whole queue: Connect carries any length, and cuts it itself for an older peer.
    private val connectQueueWindow = com.alananasss.kittytune.data.sync.ConnectQueueWindow(Int.MAX_VALUE)

    private var remotePeer by mutableStateOf<ConnectPeerState?>(null)
    private var connectAiVerdict by mutableStateOf<Pair<PlaybackTrackKey, ConnectAiVerdict>?>(null)
    private var localAiResult by mutableStateOf<AiDetectionManager.Result?>(null)
    private var remoteDeviceId by mutableStateOf<String?>(null)
    private var remotePosition by mutableLongStateOf(0L)
    private var remoteTrackLiked by mutableStateOf(false)
    private var remoteTicker: Job? = null
    private var remoteVolumeJob: Job? = null
    private var applyingConnectCommand = false
    private val connectCommandMutex = kotlinx.coroutines.sync.Mutex()
    val isRemotePlayback: Boolean get() = remoteDeviceId != null
    val uiIsLoading: Boolean get() = !isRemotePlayback && isLoading
    val uiClipWindow get() = clipWindow.takeUnless { isRemotePlayback }
    val uiCurrentAnimatedCoverUrl get() = currentAnimatedCoverUrl.takeUnless { isRemotePlayback }
    val uiCurrentStreamSource get() = if (isRemotePlayback) uiCurrentTrack?.source.orEmpty() else currentStreamSource
    val uiIsYourMixActive: Boolean get() = if (isRemotePlayback) remotePeer?.snapshot?.isYourMixActive == true else isYourMixActive
    val uiCurrentContext: PlaybackContext? get() = (autoplayContext() ?: currentContext).takeUnless { isRemotePlayback }
    val playbackDeviceLabel: String?
        get() = remoteDeviceId?.let { id ->
            val peer = remotePeer
            val name = peer?.name ?: com.alananasss.kittytune.data.sync.SyncPeers.find(id)?.label.orEmpty()
            val ru = com.alananasss.kittytune.core.Strings.resolvedLanguage == "ru"
            val fr = com.alananasss.kittytune.core.Strings.resolvedLanguage == "fr"
            if (peer?.connected == true) {
                if (fr) "Écoute sur $name" else if (ru) "Играет на $name" else "Playing on $name"
            } else {
                name + if (fr) " · Hors ligne" else if (ru) " · Не в сети" else " · Offline"
            }
        }
    val uiIsLiked: Boolean get() = if (isRemotePlayback) remotePeer?.snapshot?.isLiked ?: remoteTrackLiked else isLiked
    val uiCurrentTrack: Track?
        get() = if (isRemotePlayback) com.alananasss.kittytune.data.sync.RemoteQueueArtwork.withCover(remotePeer?.track) else currentTrack
    /** Playing here, or about to: a skip stops the old track before the new one opens, so [isPlaying] alone reads as paused. */
    private val isPlayingOrStarting: Boolean get() = isPlaying || (isLoading && playWhenReady)
    val uiIsPlaying: Boolean
        get() = if (isRemotePlayback) remotePeer?.isPlaying == true else isPlayingOrStarting
    val uiDuration: Long
        get() = if (isRemotePlayback) remotePeer?.snapshot?.playbackDurationMs ?: 0L else duration
    internal val uiPlaybackPosition: Long
        get() = if (isRemotePlayback) remotePosition else currentPosition
    val uiCurrentPosition: Long
        get() = uiScrubPosition ?: uiPlaybackPosition
    val uiQueueState: List<Track>
        get() = if (isRemotePlayback) com.alananasss.kittytune.data.sync.RemoteQueueArtwork.withCovers(remotePeer?.snapshot?.queue.orEmpty()) else queueState
    val uiCurrentQueueIndex: Int
        get() = if (isRemotePlayback) remotePeer?.snapshot?.currentIndex ?: -1 else currentQueueIndex
    val uiShuffleEnabled: Boolean
        get() = if (isRemotePlayback) remotePeer?.snapshot?.shuffleEnabled == true else shuffleEnabled
    val uiRepeatMode: RepeatMode
        get() = if (isRemotePlayback) remotePeer?.snapshot?.repeatMode?.let {
            runCatching { RepeatMode.valueOf(it) }.getOrDefault(RepeatMode.NONE)
        } ?: RepeatMode.NONE else repeatMode

    val uiAiDetectionResult: AiDetectionManager.Result?
        get() = aiVerdictFor(uiCurrentTrack)?.let {
            AiDetectionManager.Result(it.score, it.isAi, AiDetectionManager.Status.DONE)
        } ?: localAiResult.takeUnless { isRemotePlayback || it?.status == AiDetectionManager.Status.DONE }

    private fun aiVerdictFor(track: Track?): ConnectAiVerdict? =
        connectAiVerdict?.takeIf { it.first == track?.playbackKey() }?.second

    private fun rememberAiVerdict(track: Track?, verdict: ConnectAiVerdict?) {
        if (track != null && verdict != null && verdict.score in 0f..1f) {
            connectAiVerdict = track.playbackKey() to verdict
        }
    }

    internal fun remotePositionForLyrics(): Long =
        if (isScrubbing) uiCurrentPosition else remotePeer?.position() ?: 0L

    private fun routeRemote(action: String, value: Long = 0, value2: Long = 0, state: PlaybackSnapshot? = null): Boolean {
        if (applyingConnectCommand || applyingTogether) return false
        val id = ConnectManager.selectedDevice.value ?: return false
        // The phone went quiet: dial it again now, so the next press finds it instead of the backoff.
        if (ConnectManager.peers.value[id]?.connected != true) ConnectManager.reconnectNow(id, probe = false)
        ConnectManager.command(id, action, value, state, value2, remotePeer?.takeIf { it.deviceId == id })
        return true
    }

    private fun observeConnectPlayer() {
        viewModelScope.launch {
            AiDetectionManager.result.collect { result ->
                localAiResult = result
                if (result?.status == AiDetectionManager.Status.DONE && ConnectManager.selectedDevice.value == null) {
                    val track = currentTrack ?: return@collect
                    rememberAiVerdict(track, ConnectAiVerdict(result.score, result.isAi))
                    ConnectManager.publish(connectSnapshot())
                }
            }
        }
        viewModelScope.launch {
            ConnectManager.feedback.collect { message ->
                if (message.isNotBlank() && message != "✓") _uiEvent.emit(message)
            }
        }
        viewModelScope.launch {
            DownloadManager.playlistEditEvents.collect { event ->
                // Full, or not ours to edit: the next track must not be sent there too.
                if (event !is DownloadManager.PlaylistEditEvent.SpilledToPart) stopQuickAdding(event.playlistId)
                // Through the toaster: nothing on the desktop shows uiEvent, so these used to say nothing.
                when {
                    // Full with the 500+ option off: say so, with a way to the toggle (issue #128).
                    event is DownloadManager.PlaylistEditEvent.Full &&
                        !com.alananasss.kittytune.data.local.PlayerPreferences().getPlaylistOverflowPartsEnabled() ->
                        com.alananasss.kittytune.core.Toaster.showAction(
                            pluralStr("playlist_full_enable_parts", event.rejected),
                            str("playlist_full_enable_parts_action"),
                        ) {
                            com.alananasss.kittytune.ui.profile.SettingsNavigation.openAt(
                                com.alananasss.kittytune.ui.profile.SettingsPlace(com.alananasss.kittytune.ui.profile.SettingsCategory.GENERAL),
                                com.alananasss.kittytune.ui.profile.PLAYLIST_OVERFLOW_HIGHLIGHT_KEY,
                            )
                        }
                    event is DownloadManager.PlaylistEditEvent.Full ->
                        com.alananasss.kittytune.core.Toaster.show(pluralStr("playlist_full_tracks_not_added", event.rejected))
                    event is DownloadManager.PlaylistEditEvent.SpilledToPart ->
                        com.alananasss.kittytune.core.Toaster.show(str("playlist_spilled_to_part", event.partTitle))
                    else -> com.alananasss.kittytune.core.Toaster.show(str("playlist_sync_failed"))
                }
            }
        }
        viewModelScope.launch {
            combine(ConnectManager.peers, ConnectManager.selectedDevice, ConnectManager.visible) { peers, id, visible ->
                Triple(id, id?.let(peers::get), visible)
            }.distinctUntilChanged().collect { (id, peer, visible) ->
                val outputChanged = remoteDeviceId != id || remotePeer != peer
                val previousTrack = uiCurrentTrack
                val previousDuration = uiDuration
                remoteDeviceId = id
                remotePeer = peer
                peer?.snapshot?.let { remote ->
                    viewModelScope.launch(Dispatchers.IO) {
                        com.alananasss.kittytune.data.sync.RemoteQueueArtwork.fill(remote.queue, remote.currentIndex) { ids -> api.fetchTracksByIdStringMobile(ids) }
                    }
                }
                remotePosition = peer?.position() ?: 0L
                if (id != null && isPlaying) MusicManager.player.pause()
                val displayedTrack = uiCurrentTrack
                rememberAiVerdict(peer?.track, peer?.snapshot?.aiVerdict)
                val remoteLiked = peer?.snapshot?.isLiked
                remoteTrackLiked = remoteLiked ?: (displayedTrack?.let { LikeRepository.isTrackLiked(it.id) } == true)
                if (remoteLiked != null && displayedTrack != null) {
                    val localLiked = LikeRepository.isTrackLiked(displayedTrack.id)
                    if (remoteLiked != localLiked) {
                        if (remoteLiked) LikeRepository.addLike(displayedTrack) else LikeRepository.removeLike(displayedTrack.id)
                    }
                }
                val learnedFullDuration = isRemotePlayback && previousDuration <= 45_000L && uiDuration > 45_000L &&
                    (displayedTrack?.effectiveFullDurationMs ?: 0L) <= 45_000L
                if (displayedTrack?.playbackKey() != previousTrack?.playbackKey() || learnedFullDuration) {
                    loadLyrics(displayedTrack)
                }
                if (outputChanged) {
                    updateMprisPlayback()
                    updateNativeMedia()
                }
                remoteTicker?.cancel()
                if (visible && peer?.connected == true && peer.snapshot?.isPlaying == true) {
                    remoteTicker = viewModelScope.launch {
                        while (isActive) { if (!isScrubbing) remotePosition = peer.position(); delay(250) }
                    }
                }
            }
        }
    }

    private val gson = Gson()
    private val lyricsOverridesPrefs =
        com.alananasss.kittytune.core.NamedPrefs("lyrics_overrides")
    private val trackGainPrefs =
        com.alananasss.kittytune.core.NamedPrefs("track_gain")

    var trackGainDb by mutableIntStateOf(com.alananasss.kittytune.audio.TrackGain.NONE)
        private set

    /**
     * Manual lyrics persistence (issue #27): when the user picks a lyric result by
     * hand, remember it per track so future plays reuse that exact choice.
     */
    private fun saveLyricsOverride(trackId: Long, result: UnifiedLyricResult) {
        if (trackId <= 0L) return
        try {
            lyricsOverridesPrefs.putString("override_$trackId", gson.toJson(result))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getLyricsOverride(trackId: Long): UnifiedLyricResult? {
        if (trackId <= 0L) return null
        return try {
            val raw = lyricsOverridesPrefs.getString("override_$trackId", null)
            raw?.takeIf { it.isNotBlank() }?.let { gson.fromJson(it, UnifiedLyricResult::class.java) }
        } catch (e: Exception) {
            null
        }
    }
    private val api = RetrofitClient.create()
    val playerPrefs = PlayerPreferences()
    private val tokenManager = TokenManager

    private val _uiEvent = MutableSharedFlow<String>()
    val uiEvent = _uiEvent.asSharedFlow()

    private var profileJob: Job? = null
    var currentUserId by mutableLongStateOf(0L)
    var currentUser by mutableStateOf<User?>(null)
    private val initialTrack = if (playerPrefs.getPersistentQueueEnabled()) playerPrefs.getLastTrack() else null
    var currentTrack by mutableStateOf<Track?>(initialTrack)
    var currentStreamSource by mutableStateOf<String?>(initialTrack?.source)
    var isPlaying by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var playWhenReady by mutableStateOf(false)
    var duration by mutableLongStateOf(initialTrack?.effectiveFullDurationMs ?: initialTrack?.durationMs ?: 0L)
    var currentPosition by mutableLongStateOf(
        if (playerPrefs.getPersistentQueueEnabled() && playerPrefs.getSavePositionEnabled()) playerPrefs.getLastPosition() else 0L
    )
    private data class ScrubPreview(val owner: Any, val positionMs: Long)
    private var scrubPreview by mutableStateOf<ScrubPreview?>(null)
    internal val uiScrubPosition: Long? get() = scrubPreview?.positionMs
    val isScrubbing: Boolean get() = scrubPreview != null
    internal var seekBarRevision by mutableLongStateOf(0L)
        private set
    private var isLocalSeekPending by mutableStateOf(false)
    internal val uiSeekPending: Boolean get() = !isRemotePlayback && isLocalSeekPending
    var isPlayerExpanded by mutableStateOf(false)
    var isLiked by mutableStateOf(false)

    /**
     * Whether the player is filling the window.
     *
     * Separate from [showLyricsSheet] on purpose. The sheet is the lyrics inside the centre panel, which is
     * one of three columns; this is an overlay over the whole window, raised from that sheet by a button on
     * it. Two flags because they are two places, and because closing the big one should put you back on the
     * lyrics rather than back on the library (issue #33).
     */
    var isLyricsFullScreen by mutableStateOf(false)
    var isMiniPlayerVisible by mutableStateOf(playerPrefs.getMiniPlayerEnabled())

    fun toggleMiniPlayer(enabled: Boolean = !isMiniPlayerVisible) {
        isMiniPlayerVisible = enabled
        playerPrefs.setMiniPlayerEnabled(enabled)
    }

    /** Takes up what the setup wrote while this player was already there: it only reads these when it is created. */
    fun adoptSetupChoices() {
        isMiniPlayerVisible = playerPrefs.getMiniPlayerEnabled()
        val normalized = playerPrefs.getLastEffects().isNormalizationEnabled
        if (normalized != effectsState.isNormalizationEnabled) toggleNormalization(normalized)
    }

    fun saveMiniPlayerBounds(x: Int, y: Int, width: Int, height: Int) {
        playerPrefs.setMiniPlayerBounds(x, y, width, height)
    }

    fun saveMiniPlayerBounds(x: Int, y: Int, width: Int) {
        playerPrefs.setMiniPlayerBounds(x, y, width)
    }

    fun saveMiniPlayerElongatedBounds(x: Int, y: Int, width: Int, height: Int) {
        playerPrefs.setMiniPlayerElongatedBounds(x, y, width, height)
    }
    var backgroundColor by mutableStateOf(Color(0xFF1E1E1E))
    var currentAnimatedCoverUrl by mutableStateOf<String?>(null)
    var currentAnimatedCoverTallUrl by mutableStateOf<String?>(null)
    val hasLyrics by derivedStateOf { lyricsLines.isNotEmpty() || !rawPlainLyrics.isNullOrBlank() }
    var commentSort by mutableStateOf(CommentSort.NEWEST)

    /** The lyrics as their source sent them. The app's own translation is laid over them on the way to [lyricsLines]. */
    private val rawLyricsLines = mutableListOf<LyricLine>()

    private fun setAndFilterLyricsLines(lines: List<LyricLine>) {
        rawLyricsLines.clear()
        rawLyricsLines.addAll(lines)
        val words = LyricWords(
            texts = lines.map { it.text.trim() }.filter { it.isNotEmpty() }.distinct(),
            translations = lines.filter { !it.translation.isNullOrBlank() }.associate { it.text.trim() to it.translation!!.trim() },
        )
        if (words != lyricWords) {
            lyricWords = words
            lyricTranslations = emptyMap()
            lyricRomanizations = emptyMap()
        }
        applyTrimToLyricsLines()
    }

    private fun clearLyricsLinesAll() {
        setAndFilterLyricsLines(emptyList())
    }

    private fun applyTrimToLyricsLines() {
        val duration = (uiDuration.takeIf { it > 0L }
            ?: uiCurrentTrack?.effectiveFullDurationMs
            ?: uiCurrentTrack?.durationMs
            ?: 0L)
        val filtered = LyricsUtils.filterLyricsForTrim(rawLyricsLines, currentTrim, duration).map { line ->
            val text = line.text.trim()
            line.copy(
                translation = lyricTranslations[text],
                romanization = if (anyRomanizationEnabled) line.romanization ?: lyricRomanizations[text] else null,
            )
        }
        if (filtered.size == lyricsLines.size) {
            // Translations arriving: the lines stay the same ones, so nothing on screen jumps.
            filtered.forEachIndexed { i, line -> if (lyricsLines[i] != line) lyricsLines[i] = line }
        } else {
            lyricsLines.clear()
            lyricsLines.addAll(filtered)
        }
    }

    private fun reapplyTrimToLyricsLines(trackId: Long?) {
        if (trackId != null && uiCurrentTrack?.id == trackId && rawLyricsLines.isNotEmpty()) {
            applyTrimToLyricsLines()
            lyricsRevision++
        }
    }

    var currentContext by mutableStateOf<PlaybackContext?>(null)
    val automixDebugInfo = com.alananasss.kittytune.audio.automix.AutomixManager.automixDebugInfo
    val isAutomixing = com.alananasss.kittytune.audio.automix.AutomixManager.isAutomixing
    val mixBeatsLeft = com.alananasss.kittytune.audio.automix.AutomixManager.mixBeatsLeft
    private var isRestoringSession = true
    private var sessionSuperseded = false
    private var syncPlaybackReady = false
    private var lastAppliedRemotePlaybackAtMs = 0L

    private var playerInitialized = false
    val player: ExoPlayer
        get() {
            if (!playerInitialized) {
                playerInitialized = true
                MusicManager.init()
                // Push whatever level the UI is already showing into the freshly built engine.
                // Reading the pref again here would undo a change the user made before the
                // first track started playing.
                MusicManager.setVolume(volume)
                MusicManager.player.addListener(playerListener)
                MusicManager.applyEffects(effectsState)
            }
            return MusicManager.player
        }

    var effectsState by mutableStateOf(playerPrefs.getLastEffects())
    var equalizerState by mutableStateOf(playerPrefs.getEqualizerState())
        private set

    var audioFxPresets by mutableStateOf(playerPrefs.getAudioFxPresets())
        private set
    private var audioFxPresetActivation by mutableStateOf(playerPrefs.getAudioFxPresetActivation())

    val currentAudioFxPreset: AudioFxPreset
        get() = AudioFxPreset(effectsState, equalizerState)

    /**
     * The preset that sounds like what is playing now: the one last turned on when it still matches,
     * otherwise any preset with the same sound (saving the current sound makes that preset active).
     */
    val activeAudioFxPresetName: String?
        get() {
            val current = currentAudioFxPreset.portable()
            audioFxPresetActivation?.name?.let { if (audioFxPresets[it] == current) return it }
            return audioFxPresets.entries.firstOrNull { it.value == current }?.key
        }

    fun isAudioFxPresetActive(name: String): Boolean = audioFxPresets[name] == currentAudioFxPreset.portable()

    /** Line-by-line lyrics fill top to bottom as they are sung (the "Sweep" line animation). */
    var lyricsSweepEnabled by mutableStateOf(playerPrefs.getLyricsSweepEnabled())
        private set
    var lyricsFullScreenSweepEnabled by mutableStateOf(playerPrefs.getLyricsSweepEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarSweepEnabled by mutableStateOf(playerPrefs.getLyricsSweepEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    /** What long instrumental gaps in the lyrics show. */
    var instrumentalIndicatorStyle by mutableStateOf(playerPrefs.getInstrumentalIndicatorStyle())
        private set
    var lyricsFullScreenInstrumentalIndicatorStyle by mutableStateOf(playerPrefs.getInstrumentalIndicatorStyle(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarInstrumentalIndicatorStyle by mutableStateOf(playerPrefs.getInstrumentalIndicatorStyle(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    init {
        viewModelScope.launch { playerPrefs.lyricsSweepEnabledFlow().collect { lyricsSweepEnabled = it } }
        viewModelScope.launch { playerPrefs.instrumentalIndicatorStyleFlow().collect { instrumentalIndicatorStyle = it } }
    }
    var connectedHeadphone by mutableStateOf<ConnectedHeadphone?>(null)
        private set
    var autoEqAutoApplyEnabled by mutableStateOf(playerPrefs.getAutoEqAutoApply())
        private set
    private var lastAutoEqDeviceKey: String? = null
    var speedIntervals by mutableStateOf(playerPrefs.getSpeedSteps())
        private set
    val isPreciseSpeedEnabled get() = speedIntervals != 15
    var isQueuePreserveUpcomingEnabled by mutableStateOf(playerPrefs.getQueuePreserveUpcomingOnJump())
    var isQueueAutoArchiveEnabled by mutableStateOf(playerPrefs.getQueueAutoArchiveEnabled())
    /** How the Apple Music background is drawn; see [com.alananasss.kittytune.data.local.FluidLook]. */
    var fluidLook by mutableStateOf(com.alananasss.kittytune.data.local.FluidLook.load())
        private set

    fun updateFluidLook(look: com.alananasss.kittytune.data.local.FluidLook) {
        fluidLook = look.coerced()
        com.alananasss.kittytune.data.local.FluidLook.save(fluidLook)
    }

    /** How the map of the Relief full player is drawn. */
    var reliefLook by mutableStateOf(com.alananasss.kittytune.data.local.ReliefLook.load())
        private set

    fun updateReliefLook(look: com.alananasss.kittytune.data.local.ReliefLook) {
        reliefLook = look.coerced()
        com.alananasss.kittytune.data.local.ReliefLook.save(reliefLook)
    }

    var fullPlayerBgStyle by mutableStateOf(playerPrefs.getFullPlayerBgStyle())
        private set
    var fullPlayerLayout by mutableStateOf(playerPrefs.getFullPlayerLayout())
        private set
    /** The look of the whole full-screen player. */
    var fullPlayerTheme by mutableStateOf(playerPrefs.getFullPlayerTheme())
        private set
    var fullPlayerTransitionEnabled by mutableStateOf(playerPrefs.getFullPlayerTransitionEnabled())
        private set
    var fullPlayerAdaptiveTransitionColor by mutableStateOf(playerPrefs.getFullPlayerAdaptiveTransitionColor())
        private set
    var fullPlayerTransitionColor by mutableStateOf(playerPrefs.getFullPlayerTransitionColor())
        private set
    /** The Material 3 full player in the app's own colours instead of the sleeve's. */
    var fullPlayerMaterialAppColors by mutableStateOf(com.alananasss.kittytune.core.Prefs.getBoolean(KEY_FULL_PLAYER_MATERIAL_APP_COLORS, false))
        private set
    var fullPlayerInfoAlign by mutableStateOf(playerPrefs.getFullPlayerInfoAlign())
        private set
    var fullPlayerHeartSide by mutableStateOf(playerPrefs.getFullPlayerHeartSide())
        private set
    var fullPlayerCoverScale by mutableFloatStateOf(playerPrefs.getFullPlayerCoverScale())
    var fullPlayerCoverFeather by mutableStateOf(playerPrefs.getFullPlayerCoverFeather())
    var fullPlayerCoverFeatherAmount by mutableFloatStateOf(playerPrefs.getFullPlayerCoverFeatherAmount())
        private set
    var fullPlayerLyricsAlign by mutableStateOf(playerPrefs.getFullPlayerLyricsAlign())
        private set
    var fullPlayerScreensaverEnabled by mutableStateOf(playerPrefs.getFullPlayerScreensaverEnabled())
        private set
    var fullPlayerScreensaverTimeoutSeconds by mutableIntStateOf(playerPrefs.getFullPlayerScreensaverTimeout())
        private set
    var fullPlayerSourceIndicatorEnabled by mutableStateOf(playerPrefs.getFullPlayerSourceIndicatorEnabled())
        private set
    var oneLineIdleNote by mutableStateOf(playerPrefs.getOneLineIdleNote())
        private set
    var hidePlainSectionTags by mutableStateOf(playerPrefs.getHidePlainSectionTags())
        private set

    /**
     * Seeded straight from preferences rather than from the engine: [player] is a lazy getter,
     * and until something touches it the engine still reports its default of 1.0 — which is why
     * the slider used to come up at maximum after every restart (issue #27).
     */
    var volume by mutableFloatStateOf(playerPrefs.getSavedVolume())
        private set

    private var volumeBeforeMute: Float = 1.0f
    private var volumePersistJob: Job? = null

    val uiVolume: Float get() = if (isRemotePlayback) remotePeer?.snapshot?.volume ?: 1f else volume
    /** Sets the volume directly on the audio engine (debounced only when controlling a remote Connect peer). */
    fun updateVolume(v: Float) {
        if (!applyingConnectCommand && ConnectManager.selectedDevice.value != null) {
            val id = ConnectManager.selectedDevice.value!!
            remoteVolumeJob?.cancel()
            remoteVolumeJob = viewModelScope.launch {
                delay(120)
                ConnectManager.command(id, "volume", (v.coerceIn(0f, 1f) * 1000).toLong())
            }
            return
        }
        applyVolume(v)
    }

    private fun applyVolume(v: Float) {
        val newVol = if (v <= 0.001f) 0f else v.coerceIn(0f, 1f)
        volume = newVol
        MusicManager.setVolume(newVol)
        ConnectManager.publish(connectSnapshot())
        mprisService?.updateVolume(newVol.toDouble())
    }

    /** Called when the user finishes a volume interaction; persists across restarts. */
    fun persistVolume() {
        if (!applyingConnectCommand && ConnectManager.selectedDevice.value != null) return
        volumePersistJob?.cancel()
        volumePersistJob = null
        playerPrefs.saveVolume(volume)
    }

    /**
     * For continuous input like the scroll wheel. Every pref write re-serialises the whole
     * file, so writing once per wheel notch would stutter the UI.
     */
    fun persistVolumeSoon() {
        if (!applyingConnectCommand && ConnectManager.selectedDevice.value != null) return
        volumePersistJob?.cancel()
        volumePersistJob = viewModelScope.launch {
            delay(400)
            playerPrefs.saveVolume(volume)
        }
    }

    fun toggleMute() {
        if (routeRemote("volume", if (uiVolume > 0.001f) 0 else 1000)) return
        val target = if (volume > 0.001f) {
            volumeBeforeMute = volume
            0f
        } else {
            if (volumeBeforeMute > 0.001f) volumeBeforeMute else 1.0f
        }
        applyVolume(target)
    }

    fun volumeUp(delta: Float = 0.1f) {
        updateVolume(uiVolume + delta)
        persistVolume()
    }

    fun volumeDown(delta: Float = 0.1f) {
        updateVolume(uiVolume - delta)
        persistVolume()
    }

    fun changeOutputDevice(deviceName: String) {
        playerPrefs.setAudioDevice(deviceName)
        MusicManager.hotSwapDevice()
    }

    var repeatMode by mutableStateOf(playerPrefs.getLastRepeatMode())
    var shuffleEnabled by mutableStateOf(playerPrefs.getLastShuffleEnabled())
    private val radioOwner = QueueRadioOwner()

    var repostedTrackIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var showMenuSheet by mutableStateOf(false)
    var navigateToPlaylistId by mutableStateOf<String?>(null)
    var trackForMenu by mutableStateOf<Track?>(null)
    var menuContextPlaylistId by mutableStateOf<Long?>(null)
    var menuContextQueueIndex by mutableStateOf<Int?>(null)
    var isMenuContextFromPlayer by mutableStateOf(false)

    // ─── Content filtering + AI detection (issue #41, ported from Android) ────

    /** Desktop-adapted details dialog for the AI badge (Android: bottom sheet). */
    var showAiDetectionSheet by mutableStateOf(false)

    /** Undo bar shown after an AI auto-skip, with a session-whitelist Undo action. */
    var showAiSkipUndoBar by mutableStateOf(false)

    var showQueueHistoryDialog by mutableStateOf(false)
    var showQueueArchivedUndoBar by mutableStateOf(false)
    var lastArchivedQueueId by mutableStateOf<String?>(null)
    private var queueArchivedUndoJob: kotlinx.coroutines.Job? = null

    /**
     * Bumps on every auto-skip so the undo bar's auto-dismiss timer restarts
     * when a second skip lands while it is still visible.
     */
    var aiSkipUndoNonce by mutableIntStateOf(0)
        private set
    var aiSkippedTrack: Track? = null
        private set
    private var aiSkippedQueueIndex: Int = -1
    private var aiSkippedWasBlocked: Boolean = false

    /** Tracks the user restored via Undo: never auto-skip them again this session. */
    val whitelistedAiTrackIds = mutableSetOf<Long>()

    fun onAiTrackSkipped(track: Track, queueIndex: Int, wasBlocked: Boolean) {
        aiSkippedTrack = track
        aiSkippedQueueIndex = queueIndex
        aiSkippedWasBlocked = wasBlocked
        showAiSkipUndoBar = true
        aiSkipUndoNonce++
    }

    fun undoAiSkip() {
        val track = aiSkippedTrack ?: return
        val queueIdx = aiSkippedQueueIndex
        showAiSkipUndoBar = false
        whitelistedAiTrackIds.add(track.id)
        viewModelScope.launch {
            if (aiSkippedWasBlocked) {
                com.alananasss.kittytune.data.BlockManager.unblockTrack(track.id)
            }
            val existingIdx = _queue.indexOfFirst { it.id == track.id }
            val targetIdx = if (existingIdx != -1) {
                existingIdx
            } else {
                val insertAt = queueIdx.coerceIn(0, _queue.size)
                _queue.add(insertAt, track)
                val origInsertAt = queueIdx.coerceIn(0, _originalQueue.size)
                _originalQueue.add(origInsertAt, track)
                queueState = _queue.toList()
                insertAt
            }
            skipToQueueItem(targetIdx)
        }
        aiSkippedTrack = null
    }

    fun hideAiSkipUndoBar() {
        showAiSkipUndoBar = false
        aiSkippedTrack = null
    }

    fun hideQueueArchivedUndoBar() {
        showQueueArchivedUndoBar = false
        queueArchivedUndoJob?.cancel()
        queueArchivedUndoJob = null
    }

    fun undoQueueArchived() {
        val id = lastArchivedQueueId ?: return
        hideQueueArchivedUndoBar()
        restoreQueueFromHistory(id)
    }

    private fun triggerQueueArchivedUndoBar(id: String) {
        lastArchivedQueueId = id
        showQueueArchivedUndoBar = true
        queueArchivedUndoJob?.cancel()
        queueArchivedUndoJob = viewModelScope.launch {
            kotlinx.coroutines.delay(4500L)
            showQueueArchivedUndoBar = false
        }
    }

    /**
     * Content filtering wiring (issue #41, ported from Android).
     *
     * - A block that lands on the current track (manual or AI) skips forward and
     *   purges the queue, so hidden content never plays and never reappears.
     * - ArtifactNet verdicts drive auto-skip / auto-block when the user enabled them,
     *   sparing liked tracks and session-whitelisted (Undo) tracks.
     */
    private fun initContentFiltering() {
        com.alananasss.kittytune.data.BlockManager.init()

        var lastSkipTime = 0L
        fun safePlayNextOnBlock() {
            val now = System.currentTimeMillis()
            if (now - lastSkipTime < 800) return
            lastSkipTime = now
            playNext(manual = false, isCrossfade = false, ignoreRepeatOne = true)
        }

        // Auto-skip when the current track is blocked
        com.alananasss.kittytune.data.BlockManager.onCurrentTrackBlocked = {
            viewModelScope.launch(Dispatchers.Main) {
                safePlayNextOnBlock()
            }
        }

        com.alananasss.kittytune.data.BlockManager.onTrackBlocked = { blockedTrackId ->
            viewModelScope.launch(Dispatchers.Main) {
                if (currentTrack?.id == blockedTrackId) {
                    safePlayNextOnBlock()
                }
                val removed = _queue.removeAll { it.id == blockedTrackId }
                _originalQueue.removeAll { it.id == blockedTrackId }
                if (removed) {
                    currentQueueIndex = _queue.indexOfFirst { it.id == currentTrack?.id }
                    queueState = _queue.toList()
                }
            }
        }

        com.alananasss.kittytune.data.BlockManager.onArtistBlocked = { blockedArtistId ->
            viewModelScope.launch(Dispatchers.Main) {
                if (currentTrack?.user?.id == blockedArtistId) {
                    safePlayNextOnBlock()
                }
                val removed = _queue.removeAll { it.user?.id == blockedArtistId }
                _originalQueue.removeAll { it.user?.id == blockedArtistId }
                if (removed) {
                    currentQueueIndex = _queue.indexOfFirst { it.id == currentTrack?.id }
                    queueState = _queue.toList()
                }
            }
        }

        // Observe ArtifactNet results: auto-skip + block if user enabled it
        viewModelScope.launch {
            com.alananasss.kittytune.audio.ai.AiDetectionManager.result
                .filterNotNull()
                .filter { it.status == com.alananasss.kittytune.audio.ai.AiDetectionManager.Status.DONE }
                .collect { result ->
                    val isAi = result.score >= playerPrefs.aiScoreThreshold
                    if (isAi && playerPrefs.aiAutoSkip) {
                        val track = currentTrack ?: return@collect
                        // Check if whitelisted for this session (e.g. user previously clicked Undo)
                        if (whitelistedAiTrackIds.contains(track.id)) {
                            return@collect
                        }
                        // Spare favorite / liked tracks (default true)
                        if (playerPrefs.aiSpareFavorites &&
                            (isLiked || com.alananasss.kittytune.data.LikeRepository.isTrackLiked(track.id))
                        ) {
                            return@collect
                        }

                        val skippedTrack = track
                        val queueIdx = currentQueueIndex
                        val wasBlocked = playerPrefs.aiAutoBlock
                        if (wasBlocked) {
                            com.alananasss.kittytune.data.BlockManager.blockTrack(
                                skippedTrack,
                                reason = com.alananasss.kittytune.data.BlockManager.REASON_AI_GENERATED,
                                skipIfCurrent = true,
                                currentlyPlayingId = skippedTrack.id,
                            )
                        } else {
                            playNext(manual = false, isCrossfade = false, ignoreRepeatOne = true)
                        }
                        onAiTrackSkipped(skippedTrack, queueIdx, wasBlocked)
                    }
                }
        }
    }

    var showPlaylistMenuSheet by mutableStateOf(false)
    var playlistForMenu by mutableStateOf<Playlist?>(null)

    var selectedTrackForSheet by mutableStateOf<Track?>(null)

    var showDetailsSheet by mutableStateOf(false)
    var showTrackActionOfflineDialog by mutableStateOf(false)

    var showCommentsSheet by mutableStateOf(false)
    val commentsList = mutableStateListOf<Comment>()
    var isCommentsLoading by mutableStateOf(false)
    var commentsErrorMessage by mutableStateOf<String?>(null)
    var commentsErrorNeedsLogin by mutableStateOf(false)
    var commentsActionError by mutableStateOf<String?>(null)
    var commentsActionErrorNeedsLogin by mutableStateOf(false)
    var showConfirmEmailDialog by mutableStateOf(false)
    var isResendingConfirmationEmail by mutableStateOf(false)
    var confirmEmailErrorMessage by mutableStateOf<String?>(null)
    var commentNextHref: String? = null
    private var commentNextCursor: String? = null
    private val commentPageRequests = CommentPageRequests()
    internal var commentPageTrack by mutableStateOf<Track?>(null)
        private set
    private val commentWrites = mutableSetOf<Long>()
    private val postsDuringLoad = mutableListOf<Pair<Comment, Long?>>()
    private val deletedComments = mutableSetOf<Long>()
    private val confirmedLikes = mutableMapOf<Long, Pair<Boolean, Int>>()
    var isPostingComment by mutableStateOf(false)

    var socialLikerUser by mutableStateOf<User?>(null)
    var isSocialLikerLoading by mutableStateOf(false)
    private var socialProofTrackId: Long? = null

    var replyingToComment by mutableStateOf<Comment?>(null)
    val reactions = TrackReactions(viewModelScope, api)
    val repostReactions = RepostReactions(viewModelScope, api)
    val popularComments = PopularComments(viewModelScope) { api.postGraphQl("https://graph.soundcloud.com/graphql", it) }
    val playingMoments = PlayingMoments(viewModelScope, api)
    val topFanSteps = TopFanSteps(
        viewModelScope, api,
        onMe = { currentUser = it },
        onFailed = { com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("error_generic")) },
    )
    val trackHonours = TrackHonours(viewModelScope, api) {
        com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("error_generic"))
    }
    @Volatile
    private var pendingSupport: PendingSupport? = null
    val artistSupport: ArtistSupport = ArtistSupport(
        viewModelScope, api,
        openPage = ::openSupportPage,
        pending = { pendingSupport },
        keepPending = { pendingSupport = it },
        onEnd = { end ->
            sayHowSupportEnded(end)
            if (reactions.trackId > 0L) reactions.load(reactions.trackId)
        },
    )

    private fun sayHowSupportEnded(end: ArtistSupport.Outcome) {
        val text = when (end) {
            ArtistSupport.Outcome.NOT_OPENED -> "error_generic"
            ArtistSupport.Outcome.PAID -> "support_thanks"
            ArtistSupport.Outcome.NOT_PAID -> "support_not_paid"
            ArtistSupport.Outcome.FAILED -> "support_unchecked"
        }
        com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str(text))
    }

    @Volatile
    private var pendingPurchase: String? = null
    val trackSupport: TrackSupport = TrackSupport(
        viewModelScope, api,
        openPage = ::openSupportPage,
        pending = { pendingPurchase },
        keepPending = { pendingPurchase = it },
        onEnd = ::sayHowSupportEnded,
        onDownloadFailed = ::trackSupportFailed,
    )

    internal fun trackSupportFailed() = com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("error_generic"))

    /** Opens the payment page for a track its artist sells, unless signed out. */
    fun buyTrack(trackId: Long, extra: Int, onOpened: () -> Unit) {
        if (requireSignedInForCommentAction()) trackSupport.buy(trackId, extra, onOpened)
    }

    private fun openSupportPage(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            com.alananasss.kittytune.ui.musicimport.MusicApiAuthLauncher.openSupportPage(url) { artistSupport.onReturn(it) || trackSupport.onReturn(it) }
        }
    }

    /** Opens the payment page for [amount], unless signed out. The emoji goes on the second being played, as [reactToTrack]'s do. */
    fun supportArtist(creatorId: Long, trackId: Long, amount: Int, onOpened: () -> Unit) {
        if (!requireSignedInForCommentAction()) return
        val second = if (trackId > 0L && trackId == uiCurrentTrack?.id) (currentPosition / 1000L).coerceAtLeast(0L) else 0L
        artistSupport.pay(PendingSupport(creatorId, trackId, second), amount, onOpened)
    }

    private var _showAddToPlaylistSheet by mutableStateOf(false)
    var showAddToPlaylistSheet: Boolean
        get() = _showAddToPlaylistSheet
        set(value) {
            _showAddToPlaylistSheet = value
            if (value) {
                fetchOnlinePlaylistsForAdd()
            } else {
                // Left behind, these tracks would go in instead of the next track the sheet is opened for.
                tracksToAddInBulk = null
                noticeToMove = null
            }
        }

    private val quickAddPlaylist = com.alananasss.kittytune.data.QuickAddPlaylist()
    var playlistAddNotice by mutableStateOf<PlaylistAddNotice?>(null)
        private set
    private var playlistAddCount = 0

    /** The last track taken out of a playlist, for as long as that can be undone. */
    var trackRemovalNotice by mutableStateOf<com.alananasss.kittytune.data.TrackRemovalNotice?>(null)
        private set
    private var trackRemovalCount = 0

    /** The add being corrected from its notice, while the sheet asks where the track should go instead. */
    private var noticeToMove: PlaylistAddNotice? = null
    var tracksToAddInBulk by mutableStateOf<List<Track>?>(null)
    val userPlaylists = mutableStateListOf<LocalPlaylist>()

    private fun fetchOnlinePlaylistsForAdd() {
        if (TokenManager.isGuestMode() || !com.alananasss.kittytune.utils.NetworkUtils.isInternetAvailable()) return
        viewModelScope.launch {
            try {
                val api = RetrofitClient.create()
                val online = com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                    .fetchMyPlaylistsAndReposts(api)
                    .created
                    .map { it.playlist }
                val currentLocalIds = userPlaylists.map { it.id }.toSet()
                val newPlaylists = online.filter { !currentLocalIds.contains(it.id) }.map {
                    LocalPlaylist(
                        id = it.id,
                        title = it.title ?: "",
                        artist = it.user?.username ?: "",
                        artworkUrl = it.fullResArtwork,
                        trackCount = it.trackCount ?: 0,
                        isUserCreated = true
                    )
                }
                userPlaylists.addAll(newPlaylists)
            } catch (_: Exception) {
            }
        }
    }

    private val _originalQueue = mutableListOf<Track>()
    private val _queue = mutableListOf<Track>()
    val queue: List<Track> get() = _queue
    /**
     * Which tracks in this queue have actually started playing (issue #33).
     *
     * Position in the queue is not the same thing as having been listened to, and the queue view had
     * been treating them as one: jump forward to the sixth track and the five you skipped were drawn
     * as "already played", jump back and the ones you had really heard were drawn as still to come.
     * Reported as the queue counting tracks it had no business counting.
     *
     * Filled where a listen session begins, so it says exactly what the statistics say, and cleared
     * with the queue it describes.
     */
    var playedTrackIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var queueState by mutableStateOf<List<Track>>(emptyList(), referentialEqualityPolicy())
        private set
    var currentQueueIndex by mutableIntStateOf(-1)
    private var telemetryPauseJob: Job? = null

    var isPreciseSpeedSearchTemp = false
    var isPreciseLyricsSearchEnabled by mutableStateOf(playerPrefs.getPreciseLyricsSearchEnabled())
    var isAppleMusicEffectEnabled by mutableStateOf(playerPrefs.getLyricsAppleEffectEnabled())
        private set
    var lyricsFullScreenAppleMusicEffectEnabled by mutableStateOf(playerPrefs.getLyricsAppleEffectEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarAppleMusicEffectEnabled by mutableStateOf(playerPrefs.getLyricsAppleEffectEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    var isWordSyncEnabled by mutableStateOf(playerPrefs.getLyricsWordSyncEnabled())
        private set
    var lyricsFullScreenWordSyncEnabled by mutableStateOf(playerPrefs.getLyricsWordSyncEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarWordSyncEnabled by mutableStateOf(playerPrefs.getLyricsWordSyncEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    fun toggleAppleMusicEffect(enabled: Boolean) {
        isAppleMusicEffectEnabled = enabled
        playerPrefs.setLyricsAppleEffectEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun toggleFullScreenAppleMusicEffect(enabled: Boolean) {
        lyricsFullScreenAppleMusicEffectEnabled = enabled
        playerPrefs.setLyricsAppleEffectEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun toggleSidebarAppleMusicEffect(enabled: Boolean) {
        lyricsSidebarAppleMusicEffectEnabled = enabled
        playerPrefs.setLyricsAppleEffectEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun toggleWordSync(enabled: Boolean) {
        isWordSyncEnabled = enabled
        playerPrefs.setLyricsWordSyncEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun toggleFullScreenWordSync(enabled: Boolean) {
        lyricsFullScreenWordSyncEnabled = enabled
        playerPrefs.setLyricsWordSyncEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun toggleSidebarWordSync(enabled: Boolean) {
        lyricsSidebarWordSyncEnabled = enabled
        playerPrefs.setLyricsWordSyncEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    var isDuetViewEnabled by mutableStateOf(playerPrefs.getLyricsDuetViewEnabled())
        private set
    var lyricsFullScreenDuetViewEnabled by mutableStateOf(playerPrefs.getLyricsDuetViewEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarDuetViewEnabled by mutableStateOf(playerPrefs.getLyricsDuetViewEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    fun toggleDuetView(enabled: Boolean) {
        isDuetViewEnabled = enabled
        playerPrefs.setLyricsDuetViewEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
        if (enabled) currentTrack?.let { refineLyricVoices(it) }
    }

    fun toggleFullScreenDuetView(enabled: Boolean) {
        lyricsFullScreenDuetViewEnabled = enabled
        playerPrefs.setLyricsDuetViewEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
        if (enabled) currentTrack?.let { refineLyricVoices(it) }
    }

    fun toggleSidebarDuetView(enabled: Boolean) {
        lyricsSidebarDuetViewEnabled = enabled
        playerPrefs.setLyricsDuetViewEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
        if (enabled) currentTrack?.let { refineLyricVoices(it) }
    }

    var duetBlacklist by mutableStateOf(playerPrefs.getLyricsDuetBlacklist())

    fun isTrackDuetBlacklisted(trackId: Long): Boolean = duetBlacklist.contains(trackId.toString())

    fun toggleTrackDuetBlacklist(trackId: Long) {
        val currentlyBlacklisted = isTrackDuetBlacklisted(trackId)
        playerPrefs.setTrackDuetBlacklisted(trackId, !currentlyBlacklisted)
        duetBlacklist = playerPrefs.getLyricsDuetBlacklist()
    }

    fun isDuetActiveForTrack(track: Track?, isFullScreen: Boolean = false, isSidebar: Boolean = false): Boolean =
        duetViewEnabledFor(isFullScreen, isSidebar) && (track == null || !isTrackDuetBlacklisted(track.id))

    var lyricsUiStyle by mutableStateOf(playerPrefs.getLyricsUiStyle())
        private set
    var lyricsFullScreenUiStyle by mutableStateOf(playerPrefs.getLyricsFullScreenUiStyle())
        private set
    var lyricsSidebarUiStyle by mutableStateOf(playerPrefs.getLyricsSidebarUiStyle())
        private set
    var lyricsFont by mutableStateOf(playerPrefs.getLyricsFont())
        private set
    var lyricsFullScreenFont by mutableStateOf(playerPrefs.getLyricsFont(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarFont by mutableStateOf(playerPrefs.getLyricsFont(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var playerSliderStyle by mutableStateOf(playerPrefs.getPlayerSliderStyle())
        private set
    var lyricsLineBlurEnabled by mutableStateOf(playerPrefs.getLyricsLineBlurEnabled())
        private set
    var lyricsFullScreenLineBlurEnabled by mutableStateOf(playerPrefs.getLyricsFullScreenLineBlurEnabled())
        private set
    var lyricsSidebarLineBlurEnabled by mutableStateOf(playerPrefs.getLyricsSidebarLineBlurEnabled())
        private set
    var lyricsLrcBounceEnabled by mutableStateOf(playerPrefs.getLyricsLrcBounceEnabled())
        private set
    var lyricsFullScreenLrcBounceEnabled by mutableStateOf(playerPrefs.getLyricsLrcBounceEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarLrcBounceEnabled by mutableStateOf(playerPrefs.getLyricsLrcBounceEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsSplitBackingVocals by mutableStateOf(playerPrefs.getLyricsSplitBackingVocals())
        private set
    var lyricsFullScreenSplitBackingVocals by mutableStateOf(playerPrefs.getLyricsSplitBackingVocals(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarSplitBackingVocals by mutableStateOf(playerPrefs.getLyricsSplitBackingVocals(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsRevealWords by mutableStateOf(playerPrefs.getLyricsRevealWords())
        private set
    var lyricsFullScreenRevealWords by mutableStateOf(playerPrefs.getLyricsRevealWords(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarRevealWords by mutableStateOf(playerPrefs.getLyricsRevealWords(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsBounceFactor by mutableFloatStateOf(playerPrefs.getLyricsBounceFactor())
        private set
    var lyricsFullScreenBounceFactor by mutableFloatStateOf(playerPrefs.getLyricsBounceFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarBounceFactor by mutableFloatStateOf(playerPrefs.getLyricsBounceFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsGlowFactor by mutableFloatStateOf(playerPrefs.getLyricsGlowFactor())
        private set
    var lyricsFullScreenGlowFactor by mutableFloatStateOf(playerPrefs.getLyricsGlowFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarGlowFactor by mutableFloatStateOf(playerPrefs.getLyricsGlowFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsFillTransitionWidth by mutableFloatStateOf(playerPrefs.getLyricsFillTransitionWidth())
        private set
    var lyricsFullScreenFillTransitionWidth by mutableFloatStateOf(playerPrefs.getLyricsFillTransitionWidth(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarFillTransitionWidth by mutableFloatStateOf(playerPrefs.getLyricsFillTransitionWidth(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    var lyricsLineSpacing by mutableFloatStateOf(playerPrefs.getLyricsLineSpacing())
        private set
    var lyricsFullScreenLineSpacing by mutableFloatStateOf(playerPrefs.getLyricsFullScreenLineSpacing())
        private set
    var lyricsSidebarLineSpacing by mutableFloatStateOf(playerPrefs.getLyricsSidebarLineSpacing())
        private set
    var lyricsActiveScale by mutableFloatStateOf(playerPrefs.getLyricsActiveScale())
        private set
    var lyricsFullScreenActiveScale by mutableFloatStateOf(playerPrefs.getLyricsFullScreenActiveScale())
        private set
    var lyricsSidebarActiveScale by mutableFloatStateOf(playerPrefs.getLyricsSidebarActiveScale())
        private set
    var lyricsHorizontalMargin by mutableFloatStateOf(playerPrefs.getLyricsHorizontalMargin())
        private set
    var lyricsFullScreenHorizontalMargin by mutableFloatStateOf(playerPrefs.getLyricsFullScreenHorizontalMargin())
        private set
    var lyricsSidebarHorizontalMargin by mutableFloatStateOf(playerPrefs.getLyricsSidebarHorizontalMargin())
        private set
    var lyricsVerticalOffset by mutableFloatStateOf(playerPrefs.getLyricsVerticalOffset())
        private set
    var lyricsFullScreenVerticalOffset by mutableFloatStateOf(playerPrefs.getLyricsFullScreenVerticalOffset())
        private set
    var lyricsSidebarVerticalOffset by mutableFloatStateOf(playerPrefs.getLyricsSidebarVerticalOffset())
        private set

    fun updateLyricsUiStyle(style: com.alananasss.kittytune.data.local.LyricsUiStyle) {
        lyricsUiStyle = com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED
        playerPrefs.setLyricsUiStyle(com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED)
    }

    fun updateLyricsFullScreenUiStyle(style: com.alananasss.kittytune.data.local.LyricsUiStyle) {
        lyricsFullScreenUiStyle = com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED
        playerPrefs.setLyricsFullScreenUiStyle(com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED)
    }

    fun updateLyricsSidebarUiStyle(style: com.alananasss.kittytune.data.local.LyricsUiStyle) {
        lyricsSidebarUiStyle = com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED
        playerPrefs.setLyricsSidebarUiStyle(com.alananasss.kittytune.data.local.LyricsUiStyle.ENHANCED)
    }

    fun updateLyricsFont(font: com.alananasss.kittytune.data.local.LyricsFont) {
        lyricsFont = font
        playerPrefs.setLyricsFont(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, font)
    }

    fun updateLyricsFullScreenFont(font: com.alananasss.kittytune.data.local.LyricsFont) {
        lyricsFullScreenFont = font
        playerPrefs.setLyricsFont(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, font)
    }

    fun updateLyricsSidebarFont(font: com.alananasss.kittytune.data.local.LyricsFont) {
        lyricsSidebarFont = font
        playerPrefs.setLyricsFont(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, font)
    }

    fun updatePlayerSliderStyle(style: com.alananasss.kittytune.data.local.PlayerSliderStyle) {
        playerSliderStyle = style
        playerPrefs.setPlayerSliderStyle(style)
    }

    fun updateLyricsLineBlurEnabled(enabled: Boolean) {
        lyricsLineBlurEnabled = enabled
        playerPrefs.setLyricsLineBlurEnabled(enabled)
    }

    fun updateLyricsFullScreenLineBlurEnabled(enabled: Boolean) {
        lyricsFullScreenLineBlurEnabled = enabled
        playerPrefs.setLyricsFullScreenLineBlurEnabled(enabled)
    }

    fun updateLyricsSidebarLineBlurEnabled(enabled: Boolean) {
        lyricsSidebarLineBlurEnabled = enabled
        playerPrefs.setLyricsSidebarLineBlurEnabled(enabled)
    }

    fun updateLyricsLrcBounceEnabled(enabled: Boolean) {
        lyricsLrcBounceEnabled = enabled
        playerPrefs.setLyricsLrcBounceEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun updateLyricsFullScreenLrcBounceEnabled(enabled: Boolean) {
        lyricsFullScreenLrcBounceEnabled = enabled
        playerPrefs.setLyricsLrcBounceEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun updateLyricsSidebarLrcBounceEnabled(enabled: Boolean) {
        lyricsSidebarLrcBounceEnabled = enabled
        playerPrefs.setLyricsLrcBounceEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun updateLyricsSplitBackingVocals(enabled: Boolean) {
        lyricsSplitBackingVocals = enabled
        playerPrefs.setLyricsSplitBackingVocals(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun updateLyricsFullScreenSplitBackingVocals(enabled: Boolean) {
        lyricsFullScreenSplitBackingVocals = enabled
        playerPrefs.setLyricsSplitBackingVocals(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun updateLyricsSidebarSplitBackingVocals(enabled: Boolean) {
        lyricsSidebarSplitBackingVocals = enabled
        playerPrefs.setLyricsSplitBackingVocals(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun updateLyricsRevealWords(enabled: Boolean) {
        lyricsRevealWords = enabled
        playerPrefs.setLyricsRevealWords(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun updateLyricsFullScreenRevealWords(enabled: Boolean) {
        lyricsFullScreenRevealWords = enabled
        playerPrefs.setLyricsRevealWords(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun updateLyricsSidebarRevealWords(enabled: Boolean) {
        lyricsSidebarRevealWords = enabled
        playerPrefs.setLyricsRevealWords(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun updateLyricsBounceFactor(factor: Float) {
        lyricsBounceFactor = factor
        playerPrefs.setLyricsBounceFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, factor)
    }

    fun updateLyricsFullScreenBounceFactor(factor: Float) {
        lyricsFullScreenBounceFactor = factor
        playerPrefs.setLyricsBounceFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, factor)
    }

    fun updateLyricsSidebarBounceFactor(factor: Float) {
        lyricsSidebarBounceFactor = factor
        playerPrefs.setLyricsBounceFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, factor)
    }

    fun updateLyricsGlowFactor(factor: Float) {
        lyricsGlowFactor = factor
        playerPrefs.setLyricsGlowFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, factor)
    }

    fun updateLyricsFullScreenGlowFactor(factor: Float) {
        lyricsFullScreenGlowFactor = factor
        playerPrefs.setLyricsGlowFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, factor)
    }

    fun updateLyricsSidebarGlowFactor(factor: Float) {
        lyricsSidebarGlowFactor = factor
        playerPrefs.setLyricsGlowFactor(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, factor)
    }

    fun updateLyricsFillTransitionWidth(width: Float) {
        lyricsFillTransitionWidth = width
        playerPrefs.setLyricsFillTransitionWidth(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, width)
    }

    fun updateLyricsFullScreenFillTransitionWidth(width: Float) {
        lyricsFullScreenFillTransitionWidth = width
        playerPrefs.setLyricsFillTransitionWidth(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, width)
    }

    fun updateLyricsSidebarFillTransitionWidth(width: Float) {
        lyricsSidebarFillTransitionWidth = width
        playerPrefs.setLyricsFillTransitionWidth(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, width)
    }

    fun updateLyricsSweepEnabled(enabled: Boolean) {
        lyricsSweepEnabled = enabled
        playerPrefs.setLyricsSweepEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun updateLyricsFullScreenSweepEnabled(enabled: Boolean) {
        lyricsFullScreenSweepEnabled = enabled
        playerPrefs.setLyricsSweepEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun updateLyricsSidebarSweepEnabled(enabled: Boolean) {
        lyricsSidebarSweepEnabled = enabled
        playerPrefs.setLyricsSweepEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun updateInstrumentalIndicatorStyle(style: com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle) {
        instrumentalIndicatorStyle = style
        playerPrefs.setInstrumentalIndicatorStyle(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, style)
    }

    fun updateLyricsFullScreenInstrumentalIndicatorStyle(style: com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle) {
        lyricsFullScreenInstrumentalIndicatorStyle = style
        playerPrefs.setInstrumentalIndicatorStyle(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, style)
    }

    fun updateLyricsSidebarInstrumentalIndicatorStyle(style: com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle) {
        lyricsSidebarInstrumentalIndicatorStyle = style
        playerPrefs.setInstrumentalIndicatorStyle(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, style)
    }

    fun lyricsFontFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenFont
        isSidebar -> lyricsSidebarFont
        else -> lyricsFont
    }

    fun fontSizeFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenFontSize
        isSidebar -> lyricsSidebarFontSize
        else -> lyricsFontSize
    }

    fun alignmentFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenAlignment
        isSidebar -> lyricsSidebarAlignment
        else -> lyricsAlignment
    }

    fun lineBlurFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenLineBlurEnabled
        isSidebar -> lyricsSidebarLineBlurEnabled
        else -> lyricsLineBlurEnabled
    }

    fun lineSpacingFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenLineSpacing
        isSidebar -> lyricsSidebarLineSpacing
        else -> lyricsLineSpacing
    }

    fun activeScaleFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenActiveScale
        isSidebar -> lyricsSidebarActiveScale
        else -> lyricsActiveScale
    }

    fun horizontalMarginFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenHorizontalMargin
        isSidebar -> lyricsSidebarHorizontalMargin
        else -> lyricsHorizontalMargin
    }

    fun verticalOffsetFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenVerticalOffset
        isSidebar -> lyricsSidebarVerticalOffset
        else -> lyricsVerticalOffset
    }

    fun wordSyncEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenWordSyncEnabled
        isSidebar -> lyricsSidebarWordSyncEnabled
        else -> isWordSyncEnabled
    }

    fun appleMusicEffectEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenAppleMusicEffectEnabled
        isSidebar -> lyricsSidebarAppleMusicEffectEnabled
        else -> isAppleMusicEffectEnabled
    }

    fun duetViewEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenDuetViewEnabled
        isSidebar -> lyricsSidebarDuetViewEnabled
        else -> isDuetViewEnabled
    }

    fun splitBackingVocalsFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenSplitBackingVocals
        isSidebar -> lyricsSidebarSplitBackingVocals
        else -> lyricsSplitBackingVocals
    }

    fun revealWordsFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenRevealWords
        isSidebar -> lyricsSidebarRevealWords
        else -> lyricsRevealWords
    }

    fun sweepEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenSweepEnabled
        isSidebar -> lyricsSidebarSweepEnabled
        else -> lyricsSweepEnabled
    }

    fun instrumentalIndicatorStyleFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenInstrumentalIndicatorStyle
        isSidebar -> lyricsSidebarInstrumentalIndicatorStyle
        else -> instrumentalIndicatorStyle
    }

    fun lrcBounceEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenLrcBounceEnabled
        isSidebar -> lyricsSidebarLrcBounceEnabled
        else -> lyricsLrcBounceEnabled
    }

    fun bounceFactorFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenBounceFactor
        isSidebar -> lyricsSidebarBounceFactor
        else -> lyricsBounceFactor
    }

    private val lyricsLooks = androidx.compose.runtime.mutableStateMapOf<com.alananasss.kittytune.data.local.LyricsSurfaceMode, com.alananasss.kittytune.data.local.LyricsLook>().apply {
        com.alananasss.kittytune.data.local.LyricsSurfaceMode.entries.forEach { put(it, com.alananasss.kittytune.data.local.LyricsLook.load(it)) }
    }

    fun lyricsLook(mode: com.alananasss.kittytune.data.local.LyricsSurfaceMode): com.alananasss.kittytune.data.local.LyricsLook = lyricsLooks.getValue(mode)

    fun lyricsLookFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = lyricsLook(
        when {
            isFullScreen -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN
            isSidebar -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR
            else -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL
        }
    )

    fun updateLyricsLook(mode: com.alananasss.kittytune.data.local.LyricsSurfaceMode, look: com.alananasss.kittytune.data.local.LyricsLook) {
        val kept = look.coerced()
        lyricsLooks[mode] = kept
        com.alananasss.kittytune.data.local.LyricsLook.save(mode, kept)
    }

    fun glowFactorFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenGlowFactor
        isSidebar -> lyricsSidebarGlowFactor
        else -> lyricsGlowFactor
    }

    fun fillTransitionWidthFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenFillTransitionWidth
        isSidebar -> lyricsSidebarFillTransitionWidth
        else -> lyricsFillTransitionWidth
    }

    fun translationEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenTranslationEnabled
        isSidebar -> lyricsSidebarTranslationEnabled
        else -> isLyricsTranslationEnabled
    }

    fun romanizationEnabledFor(isFullScreen: Boolean = false, isSidebar: Boolean = false) = when {
        isFullScreen -> lyricsFullScreenRomanizationEnabled
        isSidebar -> lyricsSidebarRomanizationEnabled
        else -> isRomanizationEnabled
    }

    fun updateLyricsLineSpacing(spacing: Float) {
        val clamped = spacing.coerceIn(0f, 48f)
        lyricsLineSpacing = clamped
        playerPrefs.setLyricsLineSpacing(clamped)
    }

    fun updateLyricsFullScreenLineSpacing(spacing: Float) {
        val clamped = spacing.coerceIn(0f, 64f)
        lyricsFullScreenLineSpacing = clamped
        playerPrefs.setLyricsFullScreenLineSpacing(clamped)
    }

    fun updateLyricsSidebarLineSpacing(spacing: Float) {
        val clamped = spacing.coerceIn(0f, 48f)
        lyricsSidebarLineSpacing = clamped
        playerPrefs.setLyricsSidebarLineSpacing(clamped)
    }

    fun updateLyricsActiveScale(scale: Float) {
        val clamped = scale.coerceIn(1.00f, 1.30f)
        lyricsActiveScale = clamped
        playerPrefs.setLyricsActiveScale(clamped)
    }

    fun updateLyricsFullScreenActiveScale(scale: Float) {
        val clamped = scale.coerceIn(1.00f, 1.30f)
        lyricsFullScreenActiveScale = clamped
        playerPrefs.setLyricsFullScreenActiveScale(clamped)
    }

    fun updateLyricsSidebarActiveScale(scale: Float) {
        val clamped = scale.coerceIn(1.00f, 1.30f)
        lyricsSidebarActiveScale = clamped
        playerPrefs.setLyricsSidebarActiveScale(clamped)
    }

    fun updateLyricsHorizontalMargin(margin: Float) {
        val clamped = margin.coerceIn(0f, 64f)
        lyricsHorizontalMargin = clamped
        playerPrefs.setLyricsHorizontalMargin(clamped)
    }

    fun updateLyricsFullScreenHorizontalMargin(margin: Float) {
        val clamped = margin.coerceIn(0f, 160f)
        lyricsFullScreenHorizontalMargin = clamped
        playerPrefs.setLyricsFullScreenHorizontalMargin(clamped)
    }

    fun updateLyricsSidebarHorizontalMargin(margin: Float) {
        val clamped = margin.coerceIn(0f, 64f)
        lyricsSidebarHorizontalMargin = clamped
        playerPrefs.setLyricsSidebarHorizontalMargin(clamped)
    }

    fun updateLyricsVerticalOffset(offset: Float) {
        val clamped = offset.coerceIn(0.20f, 0.60f)
        lyricsVerticalOffset = clamped
        playerPrefs.setLyricsVerticalOffset(clamped)
    }

    fun updateLyricsFullScreenVerticalOffset(offset: Float) {
        val clamped = offset.coerceIn(0.20f, 0.60f)
        lyricsFullScreenVerticalOffset = clamped
        playerPrefs.setLyricsFullScreenVerticalOffset(clamped)
    }

    fun updateLyricsSidebarVerticalOffset(offset: Float) {
        val clamped = offset.coerceIn(0.20f, 0.60f)
        lyricsSidebarVerticalOffset = clamped
        playerPrefs.setLyricsSidebarVerticalOffset(clamped)
    }

    fun resetLyricsTypography(isFullScreen: Boolean, isSidebar: Boolean = false) {
        val fresh = com.alananasss.kittytune.data.local.LyricsLook.DEFAULT
        val surface = when {
            isFullScreen -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN
            isSidebar -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR
            else -> com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL
        }
        updateLyricsLook(
            surface,
            lyricsLook(surface).copy(
                fontWeight = fresh.fontWeight,
                letterSpacing = fresh.letterSpacing,
                subSize = fresh.subSize,
                backingSize = fresh.backingSize,
            ),
        )
        when {
            isFullScreen -> {
                updateLyricsFullScreenFontSize(42f)
                updateLyricsFullScreenLineSpacing(0f)
                updateLyricsFullScreenHorizontalMargin(0f)
                updateLyricsFullScreenVerticalOffset(0.38f)
                updateLyricsFullScreenActiveScale(1.00f)
            }
            isSidebar -> {
                updateLyricsSidebarFontSize(22f)
                updateLyricsSidebarLineSpacing(0f)
                updateLyricsSidebarHorizontalMargin(0f)
                updateLyricsSidebarVerticalOffset(0.36f)
                updateLyricsSidebarActiveScale(1.00f)
            }
            else -> {
                updateLyricsFontSize(42f)
                updateLyricsLineSpacing(0f)
                updateLyricsHorizontalMargin(0f)
                updateLyricsVerticalOffset(0.38f)
                updateLyricsActiveScale(1.00f)
            }
        }
    }

    fun resetAllLyricsTypography() {
        resetLyricsTypography(isFullScreen = false, isSidebar = false)
        resetLyricsTypography(isFullScreen = true, isSidebar = false)
        resetLyricsTypography(isFullScreen = false, isSidebar = true)
    }

    var isRomanizationEnabled by mutableStateOf(playerPrefs.getLyricsRomanizationEnabled())
        private set
    var lyricsFullScreenRomanizationEnabled by mutableStateOf(playerPrefs.getLyricsRomanizationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarRomanizationEnabled by mutableStateOf(playerPrefs.getLyricsRomanizationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set

    val anyRomanizationEnabled: Boolean
        get() = isRomanizationEnabled || lyricsFullScreenRomanizationEnabled || lyricsSidebarRomanizationEnabled

    /** Auto-scroll for lyrics with no timings, and its rate. See [PlainLyricsView]. */
    var isPlainAutoScrollEnabled by mutableStateOf(playerPrefs.getLyricsPlainAutoScroll())
        private set
    var plainAutoScrollSpeed by mutableFloatStateOf(playerPrefs.getLyricsPlainAutoScrollSpeed())
        private set

    fun togglePlainAutoScroll(enabled: Boolean) {
        isPlainAutoScrollEnabled = enabled
        playerPrefs.setLyricsPlainAutoScroll(enabled)
    }

    fun updatePlainAutoScrollSpeed(speed: Float) {
        plainAutoScrollSpeed = speed.coerceIn(0.25f, 4f)
        playerPrefs.setLyricsPlainAutoScrollSpeed(plainAutoScrollSpeed)
    }

    /**
     * This track's own auto-scroll speed, or null when it follows the global one (issue #33).
     *
     * Loaded on every track change from [com.alananasss.kittytune.data.LyricsScrollSpeedRepository],
     * which caches misses as well as hits — almost no track has one.
     */
    var trackAutoScrollSpeed by mutableStateOf<Float?>(null)
        private set

    /** What the untimed views actually scroll at: the track's own speed if it has one. */
    val effectivePlainAutoScrollSpeed: Float
        get() = trackAutoScrollSpeed ?: plainAutoScrollSpeed

    fun setTrackAutoScrollSpeed(speed: Float) {
        val track = currentTrack ?: return
        val clamped = speed.coerceIn(
            com.alananasss.kittytune.data.LyricsScrollSpeedRepository.MIN_SPEED,
            com.alananasss.kittytune.data.LyricsScrollSpeedRepository.MAX_SPEED,
        )
        trackAutoScrollSpeed = clamped
        viewModelScope.launch(Dispatchers.IO) {
            com.alananasss.kittytune.data.LyricsScrollSpeedRepository.put(track.id, clamped)
        }
    }

    /** Hands this track back to the global speed. */
    fun clearTrackAutoScrollSpeed() {
        val track = currentTrack ?: return
        trackAutoScrollSpeed = null
        viewModelScope.launch(Dispatchers.IO) {
            com.alananasss.kittytune.data.LyricsScrollSpeedRepository.remove(track.id)
        }
    }

    /** How far one wheel notch moves the lyrics, in lines. */
    var lyricsWheelLines by mutableFloatStateOf(playerPrefs.getLyricsWheelLines())
        private set

    fun updateLyricsWheelLines(lines: Float) {
        lyricsWheelLines = lines.coerceIn(
            PlayerPreferences.LYRICS_WHEEL_LINES_MIN,
            PlayerPreferences.LYRICS_WHEEL_LINES_MAX,
        )
        playerPrefs.setLyricsWheelLines(lyricsWheelLines)
    }

    fun toggleRomanization(enabled: Boolean) {
        isRomanizationEnabled = enabled
        playerPrefs.setLyricsRomanizationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun toggleFullScreenRomanization(enabled: Boolean) {
        lyricsFullScreenRomanizationEnabled = enabled
        playerPrefs.setLyricsRomanizationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun toggleSidebarRomanization(enabled: Boolean) {
        lyricsSidebarRomanizationEnabled = enabled
        playerPrefs.setLyricsRomanizationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    var lyricsProvider by mutableStateOf(playerPrefs.getLyricsProvider())
        private set

    fun updateLyricsProvider(provider: LyricsProvider) {
        lyricsProvider = provider
        playerPrefs.setLyricsProvider(provider)
        reloadLyrics()
    }

    var isLyricsTranslationEnabled by mutableStateOf(playerPrefs.getLyricsTranslationEnabled())
    var lyricsFullScreenTranslationEnabled by mutableStateOf(playerPrefs.getLyricsTranslationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN))
        private set
    var lyricsSidebarTranslationEnabled by mutableStateOf(playerPrefs.getLyricsTranslationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR))
        private set
    val anyTranslationEnabled: Boolean
        get() = isLyricsTranslationEnabled || lyricsFullScreenTranslationEnabled || lyricsSidebarTranslationEnabled

    var lyricsTranslationLang by mutableStateOf(playerPrefs.getLyricsTranslationLang())
    /** The words on screen, and the translations that came with them. What the translation follows. */
    private data class LyricWords(val texts: List<String> = emptyList(), val translations: Map<String, String> = emptyMap())

    private var lyricWords by mutableStateOf(LyricWords())

    /** The song's Musixmatch id when its lyrics are from there, to look its community translations up. */
    private var lyricsMxmTrackId by mutableStateOf<Long?>(null)

    /** What is shown under each line, by its trimmed text. The views of untimed lyrics read it from here. */
    var lyricTranslations by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private var lyricRomanizations = emptyMap<String, String>()

    var lyricsTranslationStatus by mutableStateOf(LyricsTranslationStatus())
        private set

    private var translationJob: Job? = null

    /** Everything the translation of the lyrics depends on. When any of it changes, they are translated again. */
    private data class TranslationInput(
        val words: LyricWords,
        val plain: String?,
        val target: String?,
        val own: Boolean,
        val mxmTrackId: Long?,
        val config: TranslationConfig,
    ) {
        val texts: List<String>
            get() = words.texts.ifEmpty {
                plain?.let { LyricsUtils.formatPlainLyricsForDisplay(it, hideSectionTags = true).lines().map(String::trim).filter(String::isNotEmpty).distinct() }.orEmpty()
            }
    }

    private fun translationInput() = TranslationInput(
        words = lyricWords,
        plain = rawPlainLyrics.takeIf { lyricWords.texts.isEmpty() },
        target = lyricsTranslationLang.takeIf { anyTranslationEnabled },
        own = currentLyricsSource == "custom",
        mxmTrackId = lyricsMxmTrackId,
        config = translationConfig,
    )

    private var translationConfig by mutableStateOf(TranslationSettings.config.value)

    /**
     * Follows the lyrics, wherever they come from (a search, the cache, the file, a pick by hand, the listener's own), and
     * the settings. One place for all of them: lyrics picked by hand or tagged in the file used to never be translated,
     * and a change of settings only reached some of the others (issue #215).
     */
    private fun followLyricsForTranslation() {
        viewModelScope.launch { TranslationSettings.config.collect { translationConfig = it } }
        viewModelScope.launch {
            snapshotFlow { translationInput() }.distinctUntilChanged().collect { translateLyrics(it, ask = null) }
        }
        viewModelScope.launch {
            snapshotFlow { Triple(translationInput().texts, anyRomanizationEnabled, translationConfig) }
                .distinctUntilChanged()
                .collectLatest { (texts, enabled, _) ->
                    lyricRomanizations = emptyMap()
                    applyTrimToLyricsLines()
                    if (!enabled || texts.isEmpty()) return@collectLatest
                    val show: suspend (Map<String, String>) -> Unit = { lines ->
                        withContext(Dispatchers.Main) {
                            lyricRomanizations = lines.filter { (line, reading) -> !LyricsUtils.isDuplicateTranslation(line, reading) }
                            applyTrimToLyricsLines()
                        }
                    }
                    show(Translator.engine.romanize(texts, onPartial = show).lines)
                }
        }
    }

    private fun translateLyrics(input: TranslationInput, ask: TranslationAsk?) {
        translationJob?.cancel()
        val texts = input.texts
        if (input.target == null || texts.isEmpty()) {
            showTranslations(emptyMap(), LyricsTranslationStatus(providerId = input.config.providerId))
            return
        }
        translationJob = viewModelScope.launch {
            LyricsTranslation.run(lyricsToTranslate(texts, input.words.translations, input.own, input.mxmTrackId, input.target), input.target, ask) { lines, status ->
                withContext(Dispatchers.Main) {
                    // Asked for again: what is there stays until something better arrives, also when nothing does.
                    val keepsOld = ask != null && lines.isEmpty() && status.stage != LyricsTranslationStatus.Stage.NOTHING
                    showTranslations(if (keepsOld) lyricTranslations else lines, status)
                    noticeTranslationFailure(status, asked = ask != null)
                }
            }
        }
    }

    private fun lyricsToTranslate(texts: List<String>, source: Map<String, String>, own: Boolean, mxmTrackId: Long?, target: String) =
        LyricsToTranslate(texts, source, own) {
            mxmTrackId?.let { MusixmatchClient.communityTranslations(it, TranslationLanguages.base(target)) }.orEmpty()
        }

    private fun showTranslations(lines: Map<String, String>, status: LyricsTranslationStatus) {
        lyricsTranslationStatus = status
        if (lyricTranslations == lines) return
        lyricTranslations = lines
        applyTrimToLyricsLines()
    }

    private var noticedFailure: Pair<String, TranslationFailure>? = null

    /** Says why once, not on every song: a service that is out stays out for a while. */
    private fun noticeTranslationFailure(status: LyricsTranslationStatus, asked: Boolean) {
        val failure = status.failure
        if (failure == null) {
            if (status.stage == LyricsTranslationStatus.Stage.DONE && !status.allFromSource) noticedFailure = null
            return
        }
        val notice = status.providerId to failure
        if (!asked && noticedFailure == notice) return
        noticedFailure = notice
        com.alananasss.kittytune.core.Toaster.show(str(failure.messageKey, status.serviceLabel))
    }

    /** The button next to the status: finish what is missing, or, when all is there, translate every line afresh. */
    fun translateLyricsNow() {
        translateLyrics(translationInput(), lyricsTranslationStatus.nextAsk)
    }

    fun toggleLyricsTranslation(enabled: Boolean) {
        isLyricsTranslationEnabled = enabled
        playerPrefs.setLyricsTranslationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.CENTRAL, enabled)
    }

    fun toggleFullScreenLyricsTranslation(enabled: Boolean) {
        lyricsFullScreenTranslationEnabled = enabled
        playerPrefs.setLyricsTranslationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN, enabled)
    }

    fun toggleSidebarLyricsTranslation(enabled: Boolean) {
        lyricsSidebarTranslationEnabled = enabled
        playerPrefs.setLyricsTranslationEnabled(com.alananasss.kittytune.data.local.LyricsSurfaceMode.SIDEBAR, enabled)
    }

    fun setLyricsTranslationLanguage(lang: String) {
        lyricsTranslationLang = lang
        playerPrefs.setLyricsTranslationLang(lang)
    }

    var showLyricsSheet by mutableStateOf(false)
    var showEqualizerScreen by mutableStateOf(false)
    var lyricsLines = mutableStateListOf<LyricLine>()
    var lyricsRevision by mutableIntStateOf(0)
        private set
    var isLyricsLoading by mutableStateOf(false)
    var isSearchingLyrics by mutableStateOf(false)
    var isManualSearchLoading by mutableStateOf(false)
    var manualSearchQuery by mutableStateOf("")
    val lyricSearchResults = mutableStateListOf<LrcLibResponse>()
    var manualSearchProvider by mutableStateOf("ALL") // Par défaut sur Toutes les sources !
    val unifiedLyricSearchResults = mutableStateListOf<UnifiedLyricResult>()

    /** The sources the running lyrics search is still waiting on, in the order they were asked. */
    val pendingLyricSources = mutableStateListOf<PreferredLyricsProvider>()

    /** The track [unifiedLyricSearchResults] were found for, so another track's results are never offered. */
    private var lyricSearchTrackId: Long? = null

    /** Which source the lyrics on screen came from, or null when there are none or they were loaded from a file. */
    var currentLyricsSource by mutableStateOf<String?>(null)
        private set

    var currentLyricsResultKey by mutableStateOf<String?>(null)
        private set

    var lyricsFontSize by mutableFloatStateOf(playerPrefs.getLyricsFontSize())
    var lyricsFullScreenFontSize by mutableFloatStateOf(playerPrefs.getLyricsFullScreenFontSize())
    var lyricsSidebarFontSize by mutableFloatStateOf(playerPrefs.getLyricsSidebarFontSize())
    var lyricsAlignment by mutableStateOf(playerPrefs.getLyricsAlignment())
    var lyricsCentralPosition by mutableStateOf(playerPrefs.getLyricsCentralPosition())
    var lyricsFullScreenAlignment by mutableStateOf(playerPrefs.getLyricsFullScreenAlignment())
    var lyricsSidebarAlignment by mutableStateOf(playerPrefs.getLyricsSidebarAlignment())

    /** How the line being sung is set apart. See [LyricsDisplayStyle]. */
    var lyricsDisplayStyle by mutableStateOf(playerPrefs.getLyricsDisplayStyle())
    var lyricsFullScreenDisplayStyle by mutableStateOf(playerPrefs.getLyricsFullScreenDisplayStyle())
    var lyricsSidebarDisplayStyle by mutableStateOf(playerPrefs.getLyricsSidebarDisplayStyle())

    var lyricsMode by mutableStateOf(LyricsMode.SYNCED)
    private var plainLyricsState by mutableStateOf<String?>(null)

    /** The words as plain text, cleaned of timestamps and watermark lines whichever provider they came from. */
    var rawPlainLyrics: String?
        get() = plainLyricsState
        set(value) {
            plainLyricsState = value?.let(LyricsUtils::cleanPlainLyrics)
        }

    /** How the lyrics are shifted against the audio, one offset or two points (see [LyricsSync]). */
    var lyricsSync by mutableStateOf(com.alananasss.kittytune.data.LyricsSync.NONE)
        private set

    /** The lyrics offset at the playhead: what to add to [currentPosition] to get the lyrics' time. */
    val lyricsOffset: Long get() = lyricsSync.offsetAt(uiCurrentPosition)

    /** The offset that applies where the lyrics reach [lyricTimeMs], for seeking to a line. */
    fun lyricsOffsetAtLyricTime(lyricTimeMs: Long): Long =
        lyricTimeMs - lyricsSync.audioPositionFor(lyricTimeMs)
    var showLyricsOffsetControls by mutableStateOf(false)

    var rightPanelWidth by mutableFloatStateOf(playerPrefs.getRightPanelWidth())
    private var rightPanelDragRaw = 0f

    fun rightPanelDragStart() {
        rightPanelDragRaw = rightPanelWidth
    }

    fun rightPanelDragBy(deltaDp: Float) {
        rightPanelDragRaw = (rightPanelDragRaw - deltaDp).coerceIn(
            com.alananasss.kittytune.data.local.RIGHT_PANEL_MIN_WIDTH,
            com.alananasss.kittytune.data.local.RIGHT_PANEL_MAX_WIDTH
        )
        rightPanelWidth = rightPanelDragRaw
    }

    fun rightPanelDragEnd() {
        playerPrefs.setRightPanelWidth(rightPanelWidth)
    }

    /**
     * The listen in progress, and the track it belongs to (issue #33).
     *
     * Replaces a bare counter that was incremented by 250 ms per progress tick and then written only
     * when the track ended in one of three specific ways. Anything else — closing the app, stopping,
     * loading something else — discarded it, which is why whole listening sessions went unrecorded.
     * Every ending now goes through [flushListenSession].
     */
    private var listenSession: com.alananasss.kittytune.data.stats.ListenSessionAccumulator? = null
    private var listenSessionTrack: Track? = null

    /** Media milliseconds heard in the current listen. Exposed for the player's own displays. */
    val currentSessionListenMs: Long get() = listenSession?.listenedMs ?: 0L

    // --- Cumulative Session Stats (since app start / listening session) ---
    private var _sessionListenMs = mutableLongStateOf(0L)
    private var _sessionPlaysCount = mutableIntStateOf(0)

    /** Total media ms heard during this app session (including current track's progress). */
    val sessionTotalListenMs: Long
        get() = _sessionListenMs.longValue + (listenSession?.listenedMs ?: 0L)

    /** Whether the current track has accumulated enough listen time to count as a play. */
    val currentTrackCountsAsPlay: Boolean
        get() = currentTrack?.let {
            com.alananasss.kittytune.data.stats.ListenRules.countsAsPlay(
                listenSession?.listenedMs ?: 0L,
                it.durationMs ?: 0L
            )
        } ?: false

    /** Total tracks that reached a valid play during this app session. */
    val effectiveSessionPlays: Int
        get() = _sessionPlaysCount.intValue + if (currentTrackCountsAsPlay) 1 else 0

    /**
     * Makes sure the track that is playing has a session, whichever code path started it.
     *
     * Auto-advance inside the player does not always go through [playTrackAtIndex], so relying on the
     * explicit calls alone left some transitions unrecorded. Called from the progress loop, where
     * "something is playing" is known to be true.
     */
    private fun ensureListenSession() {
        val track = currentTrack ?: return
        if (listenSession != null && listenSessionTrack?.id == track.id) return
        beginListenSession(track, currentPosition)
        listenSession?.onPlaying(currentPosition)
    }

    /**
     * Starts accounting for [track] from [startPositionMs], writing out whatever was in progress first.
     */
    private fun beginListenSession(track: Track?, startPositionMs: Long = 0L) {
        flushListenSession("TRACK_CHANGE")
        listenSessionTrack = track
        listenSession = track?.let {
            com.alananasss.kittytune.data.stats.ListenSessionAccumulator(startPositionMs)
        }
    }

    /**
     * Writes the listen in progress, if enough of it was heard, and clears it.
     *
     * Safe to call repeatedly and from anywhere: the session is cleared first, so two callers racing to
     * end the same listen cannot record it twice.
     *
     * @param reason how the listen ended, kept for detail only — no aggregate depends on it any more.
     */
    fun flushListenSession(reason: String, blocking: Boolean = false) {
        val session = listenSession ?: return
        val track = listenSessionTrack
        listenSession = null
        listenSessionTrack = null
        if (track == null) return
        val wasPlay = com.alananasss.kittytune.data.stats.ListenRules.countsAsPlay(session.listenedMs, track.durationMs ?: 0L)
        if (wasPlay) {
            _sessionPlaysCount.intValue += 1
        }
        _sessionListenMs.longValue += session.listenedMs

        // Heard for real: worth keeping for next time, whether or not statistics are on.
        if (wasPlay) {
            com.alananasss.kittytune.data.cache.AudioCache.offer(track)
        }
        if (!playerPrefs.getListeningStatsEnabled()) return
        if (playerPrefs.getPauseListenHistory()) return

        // Nothing heard at all is not a listen and not a skip — it is a track that was loaded. Recording
        // it would put a row in the table that every aggregate then has to exclude, and would make the
        // skip rate a measure of how often the next button was pressed while something loaded.
        if (session.listenedMs <= 0L) return

        ListeningStatsRepository.recordEvent(
            track = track,
            eventType = reason,
            listenDurationMs = session.listenedMs,
            furthestPositionMs = session.furthestPositionMs,
            blocking = blocking,
        )
    }

    // --- trim / smart skip -----------------------------------------------------------------------

    /**
     * The current track's trim, if it has one (issue #33).
     *
     * SoundCloud is full of re-uploads that exist only because someone wanted a song without its guest verse
     * or without a long intro. This is that, done in the player: a few remembered timestamps, skipped over on
     * the fly. The audio file is never touched, so clearing the trim gives the original back.
     */
    var currentTrim by mutableStateOf(com.alananasss.kittytune.audio.TrackTrim.none())
        private set

    /** Whether the trim editor is open. */
    var showTrimDialog by mutableStateOf(false)

    private var trimJob: Job? = null
    private var trimWatchJob: Job? = null

    /** Set while a trim jump is fading, so the watcher does not fire again mid-jump. */
    @Volatile
    private var trimJumpInProgress = false

    /** Loads the trim for [trackId], or clears it. Cheap enough to call on every track change. */
    private fun loadTrimFor(trackId: Long?) {
        trimJob?.cancel()
        if (trackId == null) {
            currentTrim = com.alananasss.kittytune.audio.TrackTrim.none()
            reapplyTrimToLyricsLines(null)
            return
        }
        trimJob = viewModelScope.launch {
            currentTrim = com.alananasss.kittytune.data.TrackTrimRepository.get(trackId)
            reapplyTrimToLyricsLines(trackId)
        }
    }

    /** Replaces the trim for the track playing now, and applies it immediately. */
    fun saveCurrentTrim(trim: com.alananasss.kittytune.audio.TrackTrim) {
        val trackId = currentTrack?.id ?: return
        currentTrim = trim
        reapplyTrimToLyricsLines(trackId)
        viewModelScope.launch {
            com.alananasss.kittytune.data.TrackTrimRepository.put(trackId, trim)
            // Applied at once rather than at the next track: editing a trim while listening to the part you
            // are removing and having it keep playing is a confusing way to find out it worked.
            applyTrimNow()
        }
    }

    fun clearCurrentTrim() {
        val trackId = currentTrack?.id ?: return
        currentTrim = com.alananasss.kittytune.audio.TrackTrim.none()
        reapplyTrimToLyricsLines(trackId)
        viewModelScope.launch { com.alananasss.kittytune.data.TrackTrimRepository.remove(trackId) }
    }

    /**
     * Watches the clock for the moment a trim applies.
     *
     * Its own loop rather than a hook in the progress updater, which reports four times a second: a quarter of
     * a second of the verse you asked to remove is exactly the thing that would make this feel unfinished. The
     * tick reads one volatile long, so running it twenty times faster costs nothing measurable.
     */
    private fun startTrimWatcher() {
        if (trimWatchJob != null) return
        trimWatchJob = viewModelScope.launch {
            while (isActive) {
                // Parked until a trimmed track plays: polling at 50 Hz on the main thread for the whole life
                // of the app woke the window's event loop fifty times a second, paused or not, trim or not.
                if (!isPlaying || currentTrim.isEmpty) {
                    androidx.compose.runtime.snapshotFlow { isPlaying && !currentTrim.isEmpty }.first { it }
                }
                delay(TRIM_TICK_MS)
                if (!isPlaying || trimJumpInProgress || currentTrim.isEmpty) continue
                applyTrimNow()
            }
        }
    }

    private suspend fun applyTrimNow() {
        val trim = currentTrim
        if (trim.isEmpty) return
        when (val action = trim.actionFor(player.currentPosition, player.duration)) {
            is com.alananasss.kittytune.audio.TrimAction.Continue -> Unit

            is com.alananasss.kittytune.audio.TrimAction.JumpTo -> jumpWithFade(action.positionMs)

            is com.alananasss.kittytune.audio.TrimAction.Finished -> {
                // Treated as the track running out, so repeat, the queue and the listening statistics all see
                // what they would have seen if the file itself had ended here.
                trimJumpInProgress = true
                try {
                    fadeVolumeTo(0f)
                    flushListenSession("PLAY_COMPLETE")
                    playNext(manual = false)
                } finally {
                    player.volume = volume
                    trimJumpInProgress = false
                }
            }
        }
    }

    /**
     * Seeks to [positionMs] with a short fade either side.
     *
     * The fade is the whole reason this sounds like an edit rather than a fault: a bare seek cuts the waveform
     * mid-cycle and clicks.
     *
     * Measured on a real jump, the transition is about 316 ms end to end — 136 ms of true silence while the
     * seek drains and re-primes the decoder, then the ramp back. Most of that is the seek's cost, not the
     * fade's, and none of it is a hard edge. The earlier claim in this comment was ninety milliseconds, which
     * was the ramp's own duration and not what anyone hears (issue #33).
     */
    private suspend fun jumpWithFade(positionMs: Long) {
        trimJumpInProgress = true
        try {
            // A sleep-timer fade is already driving the volume; taking it over would leave the timer's own
            // restore fighting ours. The jump still happens, just without the ramp.
            val canFade = preFadeVolume == null

            // Fading *out* of something nobody has heard yet is a stutter, not a transition. A trim that
            // moves the start of the track fires within twenty milliseconds of playback beginning, and
            // ramping down from there would make every play of the track open with a wobble. Fading back
            // in still happens, which is what keeps the seek itself silent.
            val fromTheTop = player.currentPosition < TRIM_SILENT_SEEK_MS
            if (canFade && !fromTheTop) fadeVolumeTo(0f) else if (canFade) player.volume = 0f
            player.seekTo(positionMs)
            currentPosition = positionMs
            listenSession?.onSeek(positionMs)

            // Waited for, not assumed. Measuring this on a real jump is what caught the bug: the seek
            // drains and re-primes the decoder, so no audio comes out for roughly 120 ms — and a ramp on
            // the wall clock finished during that silence. The volume was already back at full when the
            // first sample returned, so the fade-in existed in the code and nowhere in the sound: the
            // audio resumed at full level in a single frame, which is precisely the edge the fade was
            // added to remove.
            if (canFade) {
                awaitPlaybackResumed(positionMs)
                fadeVolumeTo(volume)
            }
        } finally {
            if (preFadeVolume == null) player.volume = volume
            trimJumpInProgress = false
        }
    }

    /**
     * Waits until the engine is actually producing audio again after a seek to [seekedToMs].
     *
     * "Producing audio" is read as the reported position having moved past where we seeked to. Bounded,
     * because a seek that never completes — a dead stream URL, a stall — must not leave the track muted:
     * past the deadline the fade runs anyway and the worst case is the hard edge we had before.
     */
    private suspend fun awaitPlaybackResumed(seekedToMs: Long) {
        val deadline = System.currentTimeMillis() + TRIM_RESUME_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (!isPlaying) return
            if (player.currentPosition > seekedToMs) return
            delay(TRIM_TICK_MS)
        }
    }

    private suspend fun fadeVolumeTo(target: Float) {
        val from = player.volume
        val steps = TRIM_FADE_STEPS
        for (step in 1..steps) {
            val fraction = step.toFloat() / steps
            player.volume = (from + (target - from) * fraction).coerceIn(0f, 1f)
            delay(TRIM_FADE_MS / steps)
        }
        player.volume = target.coerceIn(0f, 1f)
    }

    private var hasPushedRecentlyPlayed = false

    var sleepTimerRemainingMs by mutableLongStateOf(0L)
    var sleepTimerEndOfTrack by mutableStateOf(false)
    var showSleepTimerDialog by mutableStateOf(false)
    val isSleepTimerActive: Boolean
        get() = if (isRemotePlayback) {
            (remotePeer?.snapshot?.sleepTimerRemainingMs ?: 0L) > 0L || remotePeer?.snapshot?.sleepTimerEndOfTrack == true
        } else {
            sleepTimerRemainingMs > 0L || sleepTimerEndOfTrack
        }
    private var sleepTimerJob: Job? = null
    /** Level to put back when a sleep-timer fade ends. Null means no fade is running. */
    private var preFadeVolume: Float? = null

    private var pendingSeekPosition: Long? = null
    private var lastSeekTimestamp: Long = 0L
    private var saveQueueJob: Job? = null
    private var progressUpdateJob: Job? = null
    private var lyricsJob: Job? = null

    /**
     * Kept apart from [lyricsJob] so cancelling the current lookup — every track change does —
     * does not throw away a prefetch that has already paid for its requests.
     */
    private var lyricsPrefetchJob: Job? = null
    private var queueChunkingJob: Job? = null
    private var trackInitJob: Job? = null
    private var playJob: Job? = null
    private var preloadJob: Job? = null
    private var prefetchWarmJob: Job? = null
    private var discordJob: Job? = null
    private val discordRpc = DiscordRPC()
    private val discordArtwork = com.alananasss.kittytune.data.discord.DiscordArtwork(
        loads = { com.alananasss.kittytune.data.discord.DiscordArtwork.loads(com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient(), it) },
        current = { com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.fetchTracksByIds(api, listOf(it)).firstOrNull() },
        saved = { com.alananasss.kittytune.data.local.AppDatabase.downloadDao.getTrack(it)?.artworkUrl },
    )
    private var discordPresenceJob: Job? = null
    private var discordBrowsingContext = com.alananasss.kittytune.data.discord.DiscordBrowsingContext(
        com.alananasss.kittytune.data.discord.DiscordBrowsingKind.HOME
    )
    private var discordBrowsingStartSec: Long = System.currentTimeMillis() / 1_000L
    private val discordAnonymousClock = com.alananasss.kittytune.data.discord.DiscordAnonymousClock()
    internal val discordPresenceStatus get() = discordRpc.status
    internal fun discordConnectionLog() = discordRpc.copyLog()
    var showLiveListenDialog by mutableStateOf(false)
    var pendingTogetherInviteCode by mutableStateOf<String?>(null)
    /** Consecutive engine failures on the current track, bounding the retry in onPlayerError. */
    private var consecutivePlayerErrors = 0
    private var failedPlaybackKey: PlaybackTrackKey? = null

    /** Songs passed over in a row because they could not be played, see [PlaybackFailureSkip]. */
    private var skippedFailuresInARow = 0
    private var playbackErrorPositionMs = 0L
    private var playbackFailureJob: Job? = null
    private var mprisService: com.alananasss.kittytune.data.MprisService? = null
    private var windowsSmtcService: com.alananasss.kittytune.data.WindowsSmtcService? = null
    private var macNowPlayingService: MacNowPlayingService? = null

    companion object {
        const val MY_WAVE_NAV_ID = "my_wave"
        const val TRAILER_NAV_PREFIX = "trailer:"
        const val TOGETHER_NAV_PREFIX = "together:"

        /** A listener further than this from the host's position is moved to it. */

        private const val TRAILER_SONGS = 10
        private const val TRAILER_SNIPPET_MS = 20_000L

        /** How often a trailer looks at where its song is. */
        private const val TRAILER_TICK_MS = 100L

        /** After moving on or seeking, the trailer leaves the player alone this long: it has not answered yet. */
        private const val TRAILER_SETTLE_MS = 900L

        /** A song counts as being before its window only when it is this far before it. */
        private const val TRAILER_SLACK_MS = 1_500L

        /** Where in a song its trailer snippet starts, as a share of its length. */
        private const val TRAILER_START = 0.3

        /** Fewer songs than this left after the current one, and the wave fetches more. */
        private const val WAVE_LOW_WATER = 4
        private const val AUTOPLAY_AHEAD_DELAY_MS = 1_200L

        const val TRACK_PREFIX = "track:"
        const val CONTEXT_SEPARATOR = ":context:"

        /**
         * Weight given to the lyrics provider listed first in the settings, when two results are
         * otherwise equally good. Far below the gap between sync tiers, and below any meaningful
         * difference in match quality: a preference should settle a tie, not override a better
         * match or a genuinely synced result from the other provider (issue #33).
         */
        private const val PROVIDER_PREFERENCE_BONUS = 0.05f

        /** What [Track.fullResArtwork] falls back to when a track has no cover at all. */
        private const val PLACEHOLDER_ARTWORK_PREFIX = "https://picsum.photos"

        /**
         * Retries for one selection after an engine error, before leaving the track paused.
         */
        private const val MAX_CONSECUTIVE_PLAYER_RETRIES = 3

        /** Played this far, a song ends the run of failures before it. */
        private const val PLAYBACK_HEALTHY_MS = 3_000L

        /** Played this far past an error, a song gets its retries back: a long mix can meet several. */
        private const val RETRIES_RESTORED_MS = 30_000L

        /**
         * How often the queue's prefetched stream URLs are topped up. Well under the few
         * minutes a SoundCloud CDN signature lasts, and a cache hit whenever one still holds.
         */
        private const val PREFETCH_REWARM_INTERVAL_MS = 45_000L

        /**
         * How often the trim watcher looks at the clock (issue #33).
         *
         * Twenty milliseconds, not the progress loop's 250: a quarter of a second of the verse you asked to
         * remove is precisely what would make this feel half-finished. The tick reads one volatile long, so
         * running it twelve times more often costs nothing worth measuring.
         */
        private const val TRIM_TICK_MS = 20L

        /**
         * How long each ramp takes.
         *
         * Ninety milliseconds of ramp reaches full level in about 56 ms of audible signal once the device
         * buffer is accounted for — measured, not assumed. Long enough to leave no transient, short enough
         * that the ramp itself is not the thing you notice about the transition.
         */
        private const val TRIM_FADE_MS = 90L

        /** Steps in that fade. Enough to be smooth at 90 ms, few enough to cost nothing. */
        private const val TRIM_FADE_STEPS = 9

        /**
         * Below this, a jump is treated as "playback had not really started" and the fade-out is skipped.
         *
         * Covers the case that would otherwise be the most noticeable of all: a kept range that begins at
         * 00:30 fires on the first tick, and a ramp-down from an intro nobody heard is just a wobble at the
         * top of every play.
         */
        private const val TRIM_SILENT_SEEK_MS = 600L

        /**
         * How long to wait for audio to come back after a trim seek before fading in regardless.
         *
         * Measured at about 120 ms on a healthy stream; this leaves generous room for a slow one without
         * letting a stalled seek mute the track indefinitely.
         */
        private const val TRIM_RESUME_TIMEOUT_MS = 1_500L
    }

    private val syncReceiver = Any()

    private fun getString(resId: String): String = str(resId)
    private fun getString(resId: String, vararg args: Any): String = str(resId, *args)

    private fun parseIdFromMediaId(mediaId: String): Long {
        var cleanId = mediaId
        if (cleanId.startsWith(TRACK_PREFIX)) {
            cleanId = cleanId.removePrefix(TRACK_PREFIX)
        }
        if (cleanId.contains(CONTEXT_SEPARATOR)) {
            cleanId = cleanId.substringBefore(CONTEXT_SEPARATOR)
        }
        return cleanId.toLongOrNull() ?: mediaId.hashCode().toLong()
    }

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReadyState: Boolean, reason: Int) {
            if (MusicManager.isLoadingTrack) return
            if (playWhenReady == playWhenReadyState && MusicManager.playWhenReadyRequested == playWhenReadyState) return
            playWhenReady = playWhenReadyState
            MusicManager.playWhenReadyRequested = playWhenReadyState
        }

        override fun onIsPlayingChanged(isPlayingState: Boolean) {
            if (MusicManager.isLoadingTrack && !isPlayingState) {
                return
            }
            isPlaying = isPlayingState
            saveStateAsync(saveQueue = false)
            // The gap while paused is not listening, and the position after a resume is the new
            // baseline rather than a jump (issue #33).
            if (isPlayingState) listenSession?.onPlaying(currentPosition) else listenSession?.onPaused()
            if (isPlayingState) {
                if (MusicManager.playWhenReadyRequested) {
                    playWhenReady = true
                    startProgressUpdate()
                    telemetryPauseJob?.cancel()
                    SoundCloudTelemetryTracker.onPlaying(currentPosition)
                } else {
                    try { player.pause() } catch (_: Exception) {}
                }
            } else {
                // The engine reports "not playing" before it reports the end of the track: wait
                // a moment so a finished track is reported as finished, not paused. Still
                // wanting audio while it stopped is a buffer underrun, as in the official app.
                val pausedAt = currentPosition
                val stalled = MusicManager.playWhenReadyRequested
                telemetryPauseJob?.cancel()
                telemetryPauseJob = viewModelScope.launch {
                    delay(600)
                    SoundCloudTelemetryTracker.onPaused(
                        pausedAt,
                        if (stalled) SoundCloudTelemetryTracker.StopReason.BUFFERING
                        else SoundCloudTelemetryTracker.StopReason.PAUSE
                    )
                }
            }
            updateDiscordPresence()
            updateMprisMedia(windowsPositionMs = player.currentPosition)
            ConnectManager.publish(connectSnapshot())
        }


        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                isLoading = false
                if (MusicManager.player.duration > 0) {
                    // The engine length backfills tracks whose API metadata had none: push it
                    // so mpris:length appears instead of staying missing for the whole track.
                    if (duration != MusicManager.player.duration) {
                        duration = MusicManager.player.duration
                        updateMprisMedia()
                    }
                }
                pendingSeekPosition?.let { MusicManager.player.seekTo(it); pendingSeekPosition = null }
                ConnectManager.publish(connectSnapshot())
            }
            if (state == Player.STATE_BUFFERING) isLoading = true

            if (state == Player.STATE_ENDED) {
                if (player.currentMediaItem?.track?.playbackKey() != currentTrack?.playbackKey()) return
                telemetryPauseJob?.cancel()
                SoundCloudTelemetryTracker.onTrackCompleted(
                    hasNext = repeatMode != RepeatMode.NONE || currentQueueIndex < _queue.size - 1
                )
                if (com.alananasss.kittytune.core.AppInstance.isShuttingDown) return

                flushListenSession(
                    if (repeatMode == RepeatMode.ONE) "REPEAT_ONE_LOOP" else "PLAY_COMPLETE"
                )

                if (sleepTimerEndOfTrack) {
                    cancelSleepTimer()
                    MusicManager.player.pause()
                    showSleepTimerIslandNotification(isStarted = false)
                    emitUiEvent(str("sleep_timer_cancelled"))
                    return
                }

                if (repeatMode == RepeatMode.ONE) {
                    currentPosition = 0L
                    mprisService?.updatePosition(0L, emitSeeked = true)
                    MusicManager.player.seekTo(0)
                    MusicManager.player.play()
                } else {
                    if (!MusicManager.player.isCrossfadingOut) {
                        playNext(manual = false, isCrossfade = playerPrefs.getCrossfadeEnabled())
                    }
                }
            }
        }

        override fun onPlayerError(error: Throwable) {
            val track = currentTrack ?: return
            val index = currentQueueIndex
            if (player.currentMediaItem?.track?.playbackKey() != track.playbackKey()) return
            Logger.w("PlayerViewModel", "Playback error for ${track.id}: ${error.message}")
            telemetryPauseJob?.cancel()
            SoundCloudTelemetryTracker.onPlaybackError(currentPosition)
            StreamResolver.evictStream(track)
            playbackErrorPositionMs = currentPosition

            val message = error.message.orEmpty().lowercase()
            val retryable = error is java.io.IOException || listOf(
                "403", "401", "network", "timeout", "connection", "format"
            ).any(message::contains)
            val file = player.currentMediaItem?.uri?.let(::localAudioFile)
            val position = currentPosition
            playbackFailureJob?.cancel()
            playbackFailureJob = viewModelScope.launch {
                // The same file would fail the same way: leave it aside, so that the retry streams the song. One's own
                // file has no other source, so there is nothing to retry.
                val setAside = file != null && setAsideDamagedFile(track, file)
                if (currentQueueIndex != index || currentTrack?.playbackKey() != track.playbackKey()) return@launch
                if ((if (file == null) retryable else setAside) && MusicManager.playWhenReadyRequested &&
                    ++consecutivePlayerErrors <= MAX_CONSECUTIVE_PLAYER_RETRIES &&
                    _queue.getOrNull(index)?.playbackKey() == track.playbackKey()
                ) {
                    playRobustly(index, startPosition = position)
                } else {
                    reportPlaybackFailure(track)
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            super.onPositionDiscontinuity(oldPosition, newPosition, reason)

            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                isLocalSeekPending = player.isSeekPending
                currentPosition = newPosition.positionMs
                seekBarRevision++

                saveStateAsync(saveQueue = false)
                updateWindowsMedia()
                updateDiscordPresence()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            super.onMediaItemTransition(mediaItem, reason)
            if (mediaItem == null) return

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                if (repeatMode == RepeatMode.ALL && MusicManager.player.mediaItemCount == 1) {
                    MusicManager.player.pause()
                    playNext(manual = false)
                    return
                }
            }

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                val shiftCount = MusicManager.player.currentMediaItemIndex
                if (shiftCount > 0) {
                    currentQueueIndex += shiftCount
                    if (currentQueueIndex >= _queue.size && repeatMode == RepeatMode.ALL && _queue.isNotEmpty()) {
                        currentQueueIndex %= _queue.size
                    }
                    repeat(shiftCount) {
                        try {
                            MusicManager.player.removeMediaItem(0)
                        } catch (_: Exception) {
                        }
                    }
                    preloadNextTrack(currentQueueIndex + 1)
                    keepAutoplayAhead()
                }
            }

            val trackId = parseIdFromMediaId(mediaItem.mediaId)

            // Auto-skip when the incoming track is blocked (issue #41).
            // ignoreRepeatOne guarantees forward progress under Repeat-One.
            if (trackId != 0L && com.alananasss.kittytune.data.BlockManager.isTrackBlocked(trackId)) {
                playNext(manual = false, ignoreRepeatOne = true)
                return
            }

            val expectedTrackId = _queue.getOrNull(currentQueueIndex)?.id
            if (expectedTrackId != null && expectedTrackId != trackId) {
                return
            }

            // Capture the change flag before currentTrack is overwritten below so the
            // AUTO-advance loadLyrics call can use the same boolean without re-comparing.
            val trackActuallyChanged = currentTrack?.id != trackId

            if (trackActuallyChanged) {
                // Was a silent reset: whatever had been listened to went missing here.
                flushListenSession("TRACK_CHANGE")
                loadTrimFor(MusicManager.currentTrack?.id)
                hasPushedRecentlyPlayed = false
                com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                com.alananasss.kittytune.audio.automix.AutomixManager.setIsAutomixing(false)
            }

            if (MusicManager.currentTrack?.id == trackId) {
                currentTrack = MusicManager.currentTrack
            } else if (currentTrack?.id != trackId) {
                val meta = mediaItem.mediaMetadata
                val source = if (mediaItem.mediaId.startsWith("yt_") || mediaItem.requestMetadata.mediaUri?.toString()
                        ?.contains("youtube") == true
                ) "youtube" else "soundcloud"

                currentTrack = Track(
                    id = trackId,
                    title = meta.title?.toString() ?: "Unknown",
                    durationMs = 0L,
                    artworkUrl = meta.artworkUri?.toString(),
                    user = User(0, meta.artist?.toString() ?: "Unknown", null),
                    permalinkUrl = "",
                    playbackCount = 0,
                    likesCount = 0,
                    repostsCount = 0,
                    commentCount = 0,
                    source = source
                )
            }

            // AUTO transitions are driven entirely by the media engine (prebuffered crossfade,
            // gapless playback). They bypass playTrackAtIndex, so loadLyrics is never called
            // for the incoming track through the normal path — leaving all three lyrics views
            // frozen on the previous track's text until a manual reload.
            //
            // loadLyrics cancels the previous job and clears lyricsLines synchronously, so
            // stale lyrics disappear the moment the track changes, and the new fetch begins.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && trackActuallyChanged) {
                currentTrack?.let { loadLyrics(it) }
            }

            if (trackActuallyChanged || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                currentTrack?.let { checkAndTriggerKaraokeSeparation(it) }
            }

            updateMprisMedia()
        }
    }

    init {
        // Sends what the last run queued but could not deliver.
        SoundCloudTelemetryTracker.init()
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: fields initialised")
        MusicManager.init()
        playerInitialized = true
        MusicManager.player.addListener(playerListener)
        MusicManager.applyEffects(effectsState)
        MusicManager.applyEqualizer(equalizerState)
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: audio engine")
        HeadphoneDetector.start()
        followLyricsForTranslation()
        viewModelScope.launch {
            MusicManager.playWhenReadyRequestedFlow.collect { req ->
                playWhenReady = req
            }
        }
        viewModelScope.launch {
            HeadphoneDetector.device.collect { headphone ->
                val previous = connectedHeadphone
                connectedHeadphone = headphone
                maybeRestoreAutoEq(headphone)
                // Follow the system default across a jack or Bluetooth switch. Without this the
                // already-open SourceDataLine keeps playing into the old device; reopening it is
                // the only portable way to move the stream on Windows, macOS and PulseAudio.
                val changed = previous?.key != headphone?.key ||
                    previous?.isBluetooth != headphone?.isBluetooth
                if (changed && playerPrefs.getAudioDevice().isEmpty() && playerInitialized &&
                    (isPlaying || previous != null)
                ) {
                    viewModelScope.launch {
                        delay(500)
                        runCatching { MusicManager.hotSwapDevice() }
                    }
                }
            }
        }
        applyRepeatMode()
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: repeat mode")
        fetchUserProfile()
        observeArtworkColors()
        observeAnimatedCovers()
        observePlayerSliderStyle()
        observeTrackGain()
        startTrimWatcher()
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: observers")
        com.alananasss.kittytune.data.together.Together.start(this)
        startDiscordPresence()
        viewModelScope.launch {
            combine(Together.active, Together.rooms) { code, rooms ->
                val party = code?.takeIf { playerPrefs.getDiscordListenAlongEnabled() }
                    ?.let { togetherDiscordParty(it, rooms[it], Together.memberId) }
                code to party
            }.distinctUntilChanged().drop(1).collect { updateDiscordPresence() }
        }
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: together")

        if (System.getProperty("os.name").lowercase().contains("win")) {
            viewModelScope.launch {
                playerPrefs.appIconVariantFlow().drop(1).collectLatest {
                    restartWindowsSmtc()
                }
            }
        }

        // The listen in progress when the app exits used to be lost outright — the single most common
        // way for a track to end, and the one nobody was recording (issue #33). The hook runs on a
        // normal exit and on a termination signal; it writes synchronously because the process is on
        // its way out. A hard kill still loses the current track and nothing else.
        runCatching {
            Runtime.getRuntime().addShutdownHook(
                Thread { runCatching { flushListenSession("APP_EXIT", blocking = true) } }
            )
        }

        MusicManager.onNextClick = {
            val crossfadeEnabled = playerPrefs.getCrossfadeEnabled()
            playNext(manual = true, isCrossfade = crossfadeEnabled)
        }
        initContentFiltering()
        com.alananasss.kittytune.utils.StartupTimeline.markOnce("player vm: content filtering")
        MusicManager.onPreviousClick = {
            val crossfadeEnabled = playerPrefs.getCrossfadeEnabled()
            smartPrevious(isCrossfade = crossfadeEnabled)
        }

        MusicManager.onTrackChange = trackChangeHandler@{ newTrack ->
            if (sleepTimerEndOfTrack) {
                cancelSleepTimer()
                viewModelScope.launch(Dispatchers.Main) {
                    MusicManager.player.pause()
                    isPlaying = false
                    showSleepTimerIslandNotification(isStarted = false)
                }
                emitUiEvent(str("sleep_timer_cancelled"))
                return@trackChangeHandler
            }

            val expectedTrackId = _queue.getOrNull(currentQueueIndex)?.id
            if (expectedTrackId != null && expectedTrackId != newTrack.id) {
                return@trackChangeHandler
            }

            var finalTrack = newTrack

            val currentMediaItem = MusicManager.player.currentMediaItem
            if (currentMediaItem != null) {
                val realId = parseIdFromMediaId(currentMediaItem.mediaId)
                if (realId != newTrack.id) {
                    finalTrack = newTrack.copy(id = realId)
                }
            }

            val foundInQueue = _queue.find { it.id == finalTrack.id }
            if (foundInQueue != null) {
                finalTrack = foundInQueue
            }

            currentTrack = finalTrack
            MusicManager.currentTrack = finalTrack

            // Colours are not extracted from here any more: this callback only fires for direct
            // URI launches, so hanging the dynamic theme off it meant normal playback never
            // updated it at all (issue #33). [observeArtworkColors] watches currentTrack instead.
            updateDiscordPresence()

            viewModelScope.launch {
                isLiked = LikeRepository.isTrackLiked(finalTrack.id)
                loadLyrics(finalTrack)

                if (finalTrack.source == "soundcloud" && finalTrack.id > 0 && (finalTrack.permalinkUrl.isNullOrEmpty() || finalTrack.user?.avatarUrl.isNullOrEmpty() || finalTrack.playbackCount == 0)) {
                    try {
                        val fullTrack = api.fetchTrackByIdMobile(finalTrack.id, finalTrack.secretToken)

                        if (fullTrack != null) {
                            currentTrack = fullTrack
                            MusicManager.currentTrack = fullTrack
                        }
                    } catch (_: Exception) {
                    }
                }
            }

            try {
                if (MusicManager.player.isPlaying) {
                    isPlaying = true
                    duration = MusicManager.player.duration.coerceAtLeast(0L)
                    currentPosition = MusicManager.player.currentPosition
                    startProgressUpdate()
                    saveStateAsync(saveQueue = false)
                }
            } catch (_: Exception) {
            }

            checkAndTriggerKaraokeSeparation(finalTrack)
        }

        viewModelScope.launch {
            MusicManager.contextFlow.collect { ctx ->
                currentContext = ctx
                saveStateAsync(saveQueue = false)
            }
        }

        viewModelScope.launch {
            LikeRepository.likedTracks.collect { likedList ->
                currentTrack?.let { track ->
                    isLiked = likedList.any { it.id == track.id }
                }
            }
        }

        viewModelScope.launch {
            RepostRepository.repostedTrackIds.collect { ids ->
                repostedTrackIds = ids
            }
        }

        viewModelScope.launch {
            DownloadManager.getUserPlaylistsFlow().collect { playlists ->
                userPlaylists.clear()
                val sorted =
                    playlists.sortedWith(compareByDescending<LocalPlaylist> { it.isUserCreated || it.id < 0 }.thenByDescending { it.addedAt })
                userPlaylists.addAll(sorted)
            }
        }

        viewModelScope.launch {
            MusicManager.playlistDeletedFlow.collect { stopQuickAdding(it) }
        }

        viewModelScope.launch {
            MusicManager.trackDeletedFlow.collect { deletedTrackId: Long ->
                val removal = QueueRemoval.of(_queue.map { it.id }, currentQueueIndex, deletedTrackId)
                _originalQueue.removeAll { it.id == deletedTrackId }
                if (removal.removed.isEmpty()) return@collect
                removal.removed.forEach { _queue.removeAt(it) }
                currentQueueIndex = removal.currentIndex.coerceAtLeast(0)
                updateQueueState()

                if (_queue.isEmpty()) {
                    MusicManager.stop()
                    currentTrack = null
                    MusicManager.currentTrack = null
                    currentStreamSource = null
                    currentPosition = 0L
                    duration = 0L
                    isPlaying = false
                    updateMprisMedia()
                } else if (removal.currentRemoved) {
                    playTrackAtIndex(currentQueueIndex, addToHistory = false, autoPlay = playWhenReady)
                }
                refreshPreloadedNext()
                saveStateAsync(saveQueue = true)
            }
        }
        try {
            Runtime.getRuntime().addShutdownHook(Thread {
                com.alananasss.kittytune.core.AppInstance.isShuttingDown = true
                val t = currentTrack
                val p = currentPosition
                val c = currentContext
                val s = shuffleEnabled
                val r = repeatMode
                val q = _originalQueue.toList()
                if (t != null && p > 0) {
                    val index = matchingQueueIndex(_queue, currentQueueIndex, q)
                    val order = if (s) com.alananasss.kittytune.data.local.QueueOrderSnapshot.permutation(q, _queue.toList()) else null
                    playerPrefs.savePlaybackState(t, p, q, c, s, r, queueIndex = index, playbackOrder = order)
                    com.alananasss.kittytune.core.Prefs.flush(force = true)
                }
            })
        } catch (_: Exception) {
        }

        com.alananasss.kittytune.data.sync.RemoteQueueArtwork.prepare()
        ConnectManager.configure(::connectSnapshot, ::handleConnectCommand)
        observeConnectPlayer()
        viewModelScope.launch {
            StemSeparator.model.collect { state ->
                if (state is StemSeparator.ModelState.Ready) ensureStemsFor()
            }
        }
        restoreSession()
        syncWithCurrentPlayback()

        // Publish the restored track right away. The OS media integrations used to start on the first
        // playback change, so after a launch the media keys and the Windows flyout did nothing until
        // play was pressed inside the app.
        updateMprisMedia()
    }


    private fun startDiscordPresence() {
        if (System.getProperty("kittytune.trainStartupCache") == "true") return
        discordPresenceJob = viewModelScope.launch {
            launch(Dispatchers.IO) { discordRpc.run(playerPrefs.discordRpcEnabledFlow()) }
            launch {
                combine(playerPrefs.discordSettingsFlow(), discordRpc.status, ::Pair)
                    .collect { updateDiscordPresence() }
            }
            launch { discordRpc.avatar.collect { Together.discordAvatarUrl = it } }
        }
    }

    internal fun stopDiscordPresence() {
        discordPresenceJob?.cancel()
        discordPresenceJob = null
        discordJob?.cancel()
        discordJob = null
        discordRpc.setActivity(null)
        Together.discordAvatarUrl = null
    }

    private fun initMprisService() {
        if (mprisService != null || !com.alananasss.kittytune.core.isLinuxPlatform()) return
        mprisService = runCatching {
            com.alananasss.kittytune.data.MprisService(
                onRaise = { com.alananasss.kittytune.core.MainWindowRaiser.raise() },
                onPlay = { play() },
                onPause = { pause() },
                onPlayPause = { togglePlayPause() },
                onNext = { mprisNext() },
                onPrevious = { mprisPrevious() },
                onStop = { pause(); seekTo(0) },
                onSeek = { seekTo(it) },
                onVolume = { v -> updateVolume(v.toFloat()) },
                onShuffle = { s -> if (s != uiShuffleEnabled) toggleShuffle() },
                onLoopStatus = { status ->
                    val target = when (status) {
                        com.alananasss.kittytune.data.MprisService.LoopStatus.None -> RepeatMode.NONE
                        com.alananasss.kittytune.data.MprisService.LoopStatus.Track -> RepeatMode.ONE
                        com.alananasss.kittytune.data.MprisService.LoopStatus.Playlist -> RepeatMode.ALL
                    }
                    if (uiRepeatMode != target && !routeRemote("repeat", when (target) {
                            RepeatMode.NONE -> 0L
                            RepeatMode.ALL -> 1L
                            RepeatMode.ONE -> 2L
                        })) {
                        repeatMode = target
                        applyRepeatMode()
                        repeatChanged()
                        saveStateAsync(saveQueue = false)
                    }
                },
                onRate = { speed -> setExactSpeed(speed.toFloat()) },
            )
        }.onFailure { e -> println("MPRIS service init failed: ${e.message}") }.getOrNull()
    }

    private fun initWindowsSmtcService() {
        if (windowsSmtcService == null) {
            try {
                windowsSmtcService = com.alananasss.kittytune.data.WindowsSmtcService(
                    onPlay = { play() },
                    onPause = { pause() },
                    onPlayPause = { togglePlayPause() },
                    onNext = { playNext() },
                    onPrevious = { smartPrevious() },
                    onSeek = { seekTo(it) },
                )
            } catch (e: Exception) {
                println("Windows SMTC service init exception: ${e.message}")
            }
        }
    }

    fun restartWindowsSmtc() {
        windowsSmtcService?.restart()
    }

    private fun initMacNowPlayingService() {
        if (macNowPlayingService == null && System.getProperty("os.name").lowercase().contains("mac")) {
            try {
                macNowPlayingService = MacNowPlayingService(
                    onPlay = { play() },
                    onPause = { pause() },
                    onPlayPause = { togglePlayPause() },
                    onNext = { playNext() },
                    onPrevious = { smartPrevious() },
                    onSeek = { seekTo(it) }
                )
            } catch (e: Exception) {
                println("Mac Now Playing service init exception: ${e.message}")
            }
        }
    }

    private fun updateMprisPlayback() {
        initMprisService()
        mprisService?.let { service ->
            val peer = remotePeer
            val speed = if (isRemotePlayback) peer?.snapshot?.playbackSpeed ?: 1f else effectsState.speed
            service.updateRate(speed.toDouble())
            service.updateMedia(
                uiCurrentTrack,
                if (isRemotePlayback) peer?.isPlaying == true else isPlaying,
                if (isRemotePlayback) peer?.position() ?: 0L else currentPosition,
                uiDuration.takeIf { it > 0L },
            )
            service.updateVolume(uiVolume.toDouble())
            service.updateShuffle(uiShuffleEnabled)
            service.updateLoopStatus(uiRepeatMode.toMprisLoopStatus())
        }
    }

    fun updateMprisMedia(windowsPositionMs: Long = currentPosition) {
        updateMprisPlayback()

        updateNativeMedia(windowsPositionMs)
        updateDiscordPresence()
    }

    private fun updateNativeMedia(windowsPositionMs: Long = currentPosition) {
        initWindowsSmtcService()
        updateWindowsMedia(windowsPositionMs)
        initMacNowPlayingService()
        val peer = remotePeer
        macNowPlayingService?.updateMedia(uiCurrentTrack, if (isRemotePlayback) peer?.isPlaying == true else isPlaying,
            if (isRemotePlayback) peer?.position() ?: 0L else currentPosition, uiDuration, playbackControls.speed)
    }

    private fun updateWindowsMedia(positionMs: Long = currentPosition, periodic: Boolean = false) {
        val peer = remotePeer
        windowsSmtcService?.updateMedia(uiCurrentTrack, if (isRemotePlayback) peer?.isPlaying == true else isPlaying,
            if (isRemotePlayback) peer?.position() ?: 0L else positionMs, uiDuration, playbackControls.speed, periodic)
    }

    fun startLiveListenAlong(lockControls: Boolean? = null): String {
        val current = currentTrack?.let { listOf(com.alananasss.kittytune.data.together.SharedTrack.of(it)) }.orEmpty()
        val seeds = current + sharedUpcoming()
        val code = com.alananasss.kittytune.data.together.Together.startLiveBroadcast(
            seedTracks = seeds,
            lockControls = lockControls,
        )
        updateDiscordPresence()
        return code
    }

    internal fun updateDiscordBrowsingContext(
        kind: com.alananasss.kittytune.data.discord.DiscordBrowsingKind,
        detail: String? = null,
    ) {
        val next = com.alananasss.kittytune.data.discord.DiscordBrowsingContext(kind, detail)
        if (next == discordBrowsingContext) return
        if (next.kind != discordBrowsingContext.kind) {
            discordBrowsingStartSec = System.currentTimeMillis() / 1_000L
        }
        discordBrowsingContext = next
        updateDiscordPresence()
    }

    fun updateDiscordPresence() {
        if (discordPresenceJob == null) return
        val track = currentTrack
        discordJob?.cancel()
        if (!playerPrefs.getDiscordRpcEnabled()) {
            discordAnonymousClock.reset()
            discordRpc.setActivity(null)
            return
        }
        val showSong = playerPrefs.getDiscordShowSong()
        val showBrowsing = playerPrefs.getDiscordShowBrowsing()
        val hidePaused = playerPrefs.getDiscordHidePaused()
        val showTimestamps = playerPrefs.getDiscordShowTimestamps()
        val anonymousMode = playerPrefs.getDiscordAnonymousMode()
        val mode = playerPrefs.getDiscordStatusDisplay()

        if (!anonymousMode || track == null || !showSong) {
            if (!anonymousMode || track == null) discordAnonymousClock.reset() else discordAnonymousClock.onPaused()
        }

        if (!anonymousMode && track != null && isPlaying && playerPrefs.getDiscordAutoLiveEnabled() &&
            discordRpc.status.value == DiscordPresenceStatus.READY && Together.active.value == null
        ) {
            startLiveListenAlong()
            return
        }

        val showingTrack = track != null && (isPlaying || !showBrowsing) && showSong
        if (showingTrack && track != null) {
            if (!isPlaying && hidePaused) {
                discordAnonymousClock.onPaused()
                discordRpc.setActivity(null)
                return
            }
            val anonymousStartSec = if (anonymousMode && isPlaying) {
                discordAnonymousClock.startTimestampSec()
            } else {
                discordAnonymousClock.onPaused()
                null
            }
            // Debounce playback/seek bursts and sample the final position once the player settles.
            discordJob = viewModelScope.launch {
                delay(500.milliseconds)
                val effectiveDuration = duration.takeIf { it > 0L } ?: track.effectiveFullDurationMs ?: 0L
                val liveCode = if (anonymousMode) null else Together.active.value?.takeIf { playerPrefs.getDiscordListenAlongEnabled() }
                val fxSummary = if (!anonymousMode && playerPrefs.getDiscordShowEffects()) {
                    com.alananasss.kittytune.data.discord.summarizeDiscordEffects(effectsState, equalizerState)
                } else {
                    null
                }
                fun publish(cover: String?) = discordRpc.setActivity(discordActivity(
                    track = track,
                    contextName = uiCurrentContext?.displayText,
                    isPlaying = isPlaying,
                    positionMs = currentPosition,
                    durationMs = effectiveDuration,
                    mode = mode,
                    liveInviteUrl = liveCode?.let(TogetherLinks::inviteUrl),
                    party = liveCode?.let { togetherDiscordParty(it, Together.rooms.value[it], Together.memberId) },
                    showCover = playerPrefs.getDiscordShowCover(),
                    showTimestamps = showTimestamps,
                    showLinks = playerPrefs.getDiscordShowLinks(),
                    effectsSummary = fxSummary,
                    anonymous = anonymousMode,
                    anonymousStartSec = anonymousStartSec,
                    cover = cover,
                ))
                if (anonymousMode || !playerPrefs.getDiscordShowCover()) {
                    publish(null)
                    return@launch
                }
                // A slow search does not hold the status back; the cover follows.
                var searched = false
                var found = withTimeoutOrNull(1_500) { discordArtwork.resolve(track).also { searched = true } }
                var shown = if (searched) found else com.alananasss.kittytune.data.discord.DiscordArtwork.named(track)
                publish(shown)
                for (wait in longArrayOf(0, 5_000, 20_000, 60_000)) {
                    if (found != null) break
                    if (wait == 0L && searched) continue
                    delay(wait)
                    found = discordArtwork.resolve(track)
                    if (found != shown) publish(found)
                    shown = found
                }
            }
        } else if (showBrowsing) {
            discordAnonymousClock.onPaused()
            discordJob = viewModelScope.launch {
                delay(300.milliseconds)
                discordRpc.setActivity(
                    com.alananasss.kittytune.data.discord.discordBrowsingActivity(
                        context = discordBrowsingContext,
                        mode = mode,
                        showSearchQuery = playerPrefs.getDiscordShowSearchQuery(),
                        showTimestamps = showTimestamps,
                        anonymous = anonymousMode,
                        sessionStartSec = discordBrowsingStartSec,
                    )
                )
            }
        } else {
            discordAnonymousClock.onPaused()
            discordRpc.setActivity(null)
        }
    }

    override fun onCleared() {
        remoteTicker?.cancel()
        remoteVolumeJob?.cancel()
        if (effectSaveJob?.isCompleted == false) {
            effectSaveJob?.cancel()
            playerPrefs.saveEffects(effectsState)
        }
        super.onCleared()
        stopDiscordPresence()
        try {
            mprisService?.close()
        } catch (_: Exception) {
        }
        mprisService = null

        try {
            windowsSmtcService?.close()
        } catch (_: Exception) {
        }
        windowsSmtcService = null
        macNowPlayingService?.close()
        macNowPlayingService = null

        try {
            MusicManager.player.removeListener(playerListener)
        } catch (_: IllegalStateException) {
        }
    }

    private fun syncStateFromPreferences() {
        viewModelScope.launch {
            val lastTrack = playerPrefs.getLastTrack()
            val snapshot = playerPrefs.getQueueOrderSnapshot()
            val lastQueue = snapshot.canonical
            val lastContext = playerPrefs.getLastContext()
            val lastShuffle = playerPrefs.getLastShuffleEnabled()
            val lastRepeat = playerPrefs.getLastRepeatMode()

            _queue.clear()
            _queue.addAll(snapshot.playback(lastShuffle))
            _originalQueue.clear()
            _originalQueue.addAll(lastQueue)
            updateQueueState()

            currentTrack = lastTrack
            currentContext = lastContext
            shuffleEnabled = lastShuffle
            repeatMode = lastRepeat
            applyRepeatMode()

            if (lastTrack != null) {
                isLiked = LikeRepository.isTrackLiked(lastTrack.id)
                currentQueueIndex = resolveQueueIndex(_queue, lastTrack.id, snapshot.playbackIndex(playerPrefs.getLastQueueIndex(), lastShuffle)).coerceAtLeast(0)
            }
            if (shuffleEnabled && snapshot.order == null && _queue.size > 1) {
                applyShuffle(currentQueueIndex)
                updateQueueState()
            }

            try {
                isPlaying = player.isPlaying
                duration = player.duration.coerceAtLeast(0L)
                currentPosition = player.currentPosition
                if (isPlaying) startProgressUpdate()
            } catch (_: Exception) {
            }
        }
    }

    fun isTrackReposted(trackId: Long): Boolean {
        return repostedTrackIds.contains(trackId)
    }

    fun repostTrack(track: Track, caption: String?) {
        RepostRepository.repostTrack(track.id, caption)
        emitUiEvent(str("repost_success"))
    }

    fun deleteRepost(trackId: Long) {
        RepostRepository.removeRepost(trackId)
        emitUiEvent(str("success_generic"))
    }

    fun updateLyricsFontSize(size: Float) {
        lyricsFontSize = size
        playerPrefs.setLyricsFontSize(size)
    }

    fun updateLyricsFullScreenFontSize(size: Float) {
        lyricsFullScreenFontSize = size
        playerPrefs.setLyricsFullScreenFontSize(size)
    }

    fun updateLyricsSidebarFontSize(size: Float) {
        lyricsSidebarFontSize = size
        playerPrefs.setLyricsSidebarFontSize(size)
    }

    fun updateLyricsAlignment(alignment: LyricsAlignment) {
        lyricsAlignment = alignment
        playerPrefs.setLyricsAlignment(alignment)
    }

    fun updateLyricsCentralPosition(position: LyricsAlignment) {
        lyricsCentralPosition = position
        playerPrefs.setLyricsCentralPosition(position)
    }

    fun updateLyricsFullScreenAlignment(alignment: LyricsAlignment) {
        lyricsFullScreenAlignment = alignment
        playerPrefs.setLyricsFullScreenAlignment(alignment)
    }

    fun updateLyricsSidebarAlignment(alignment: LyricsAlignment) {
        lyricsSidebarAlignment = alignment
        playerPrefs.setLyricsSidebarAlignment(alignment)
    }

    fun updateLyricsDisplayStyle(style: LyricsDisplayStyle) {
        lyricsDisplayStyle = style
        playerPrefs.setLyricsDisplayStyle(style)
    }

    fun updateLyricsFullScreenDisplayStyle(style: LyricsDisplayStyle) {
        lyricsFullScreenDisplayStyle = style
        playerPrefs.setLyricsFullScreenDisplayStyle(style)
    }

    fun updateLyricsSidebarDisplayStyle(style: LyricsDisplayStyle) {
        lyricsSidebarDisplayStyle = style
        playerPrefs.setLyricsSidebarDisplayStyle(style)
    }


    fun togglePreciseLyricsSearch(enabled: Boolean) {
        isPreciseLyricsSearchEnabled = enabled
        playerPrefs.setPreciseLyricsSearchEnabled(enabled)
        uiCurrentTrack?.let { loadLyrics(it) }
    }

    fun openLyrics(targetTrack: Track? = null) {
        val target = targetTrack ?: uiCurrentTrack ?: return
        val isDifferentTrack = target.id != uiCurrentTrack?.id
        if (isDifferentTrack) playPlaylist(listOf(target), 0)

        lyricsMode = if (lyricsLines.isNotEmpty()) LyricsMode.SYNCED else LyricsMode.PLAIN
        showMenuSheet = false
        showLyricsSheet = if (isDifferentTrack) true else !showLyricsSheet
    }

    private fun parseArtistAndTitle(title: String, uploader: String): Pair<String, String> =
        LyricsMatcher.splitArtistAndTitle(title, uploader)

    /**
     * What to type into a lyrics search for this track, best first. A title naming two songs
     * ("your love / narcotic") is searched by its first song right after the whole title: lyrics
     * sites list the songs one by one, so the whole title alone found nothing.
     */
    private fun generateSearchQueries(title: String, uploader: String, rawUploader: String? = null): List<String> {
        val queries = mutableSetOf<String>()
        val decoration = Regex("""[^\p{L}\p{Nd}\s\-&'$]""")
        val uploaderArtist = uploader.replace(decoration, "").trim()
        val withoutAsides = title.replace('–', '-').replace('—', '-')
            .replace(Regex("""(?i)\[.*?]|\(.*?\)"""), "").trim()
        val (parsedArtist, parsedTitle) = parseArtistAndTitle(title, uploader)
        val titleParts = LyricsMatcher.titleParts(parsedTitle)

        fun withArtist(songTitle: String, artist: String) {
            if (songTitle.isNotBlank() && artist.isNotBlank()) queries.add("$songTitle $artist")
        }
        withArtist(parsedTitle, parsedArtist)
        titleParts.forEach { withArtist(it, parsedArtist) }
        if (uploaderArtist != parsedArtist) withArtist(parsedTitle, uploaderArtist)
        if (parsedTitle.isNotBlank()) queries.add(parsedTitle)
        titleParts.firstOrNull()?.let { queries.add(it) }
        if (withoutAsides.isNotBlank()) queries.add(withoutAsides)

        if (!rawUploader.isNullOrBlank()) {
            val rawArtist = rawUploader.replace(decoration, "").trim()
            if (rawArtist != uploaderArtist && rawArtist != parsedArtist) withArtist(parsedTitle, rawArtist)
        }

        // Each query again with its hyphens spaced: "New-York" is two words to LrcLib's search.
        queries.toList().forEach { q ->
            val spaced = q.replace(Regex("""[-–—]+"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (spaced != q) queries.add(spaced)
        }

        return queries.filter { it.length > 2 }.toList()
    }

    private fun lyricsOrderSignature(): String {
        val ordered = playerPrefs.getLyricsProviderOrder()
            .filter { playerPrefs.getLyricsProviderEnabled(it) }
            .ifEmpty { DefaultLyricsProviderOrder }
        return "${lyricsProvider.name}:" + ordered.joinToString(",") { it.name }
    }

    /** A resolved lookup, ready either to be shown or to be parked in the cache. */
    private data class LyricsPayload(
        val lines: List<LyricLine>,
        val plain: String?,
        val provider: String?,
        val mxmTrackId: Long? = null,
    ) {
        val isEmpty: Boolean get() = lines.isEmpty() && plain.isNullOrBlank()
    }

    /**
     * One provider result in the running, with its lyrics and its plain text kept together.
     *
     * They travel as a pair on purpose. The previous pass reused a single `finalPlain` across
     * every generated query, so a query that only turned up plain text left it behind for a later
     * query that found synced lines but no plain text — and the lyrics screen then showed the
     * words of one song beside the timings of another (issue #33).
     */
    private data class LyricsCandidate(
        val lines: List<LyricLine>,
        val plain: String?,
        val provider: String,
        val matchScore: Float,
        val titleSimilarity: Float = matchScore,
        /**
         * Small nudge for the provider named first in the settings, deliberately smaller than any
         * meaningful difference in [matchScore]: it decides a genuine tie, it does not let the
         * preferred provider win with lyrics that fit the track less well.
         */
        val providerBonus: Float = 0f,
        val mxmTrackId: Long? = null,
    ) {
        /**
         * Identity first, then sync, then match quality — see [LyricsMatcher.rank] for why that order
         * had to change.
         */
        val rank: Float get() = LyricsMatcher.rank(syncTier, matchScore, titleSimilarity, providerBonus)

        /** See [LyricsMatcher.syncTier]: real timings first, provider second. */
        val syncTier: Int get() = LyricsMatcher.syncTier(lines, plain)

        val isUsable: Boolean get() = syncTier > LyricsMatcher.SYNC_TIER_NONE
    }

    private fun loadLyrics(displayedTrack: Track?, retryMiss: Boolean = false) {
        if (displayedTrack?.playbackKey() != uiCurrentTrack?.playbackKey()) return
        val track = displayedTrack?.let {
            if (isRemotePlayback && uiDuration > (it.effectiveFullDurationMs ?: 0L)) {
                it.copy(fullDurationMs = uiDuration)
            } else it
        }
        lyricsJob?.cancel()
        lyricsSync = com.alananasss.kittytune.data.LyricsSync.NONE
        trackAutoScrollSpeed = null
        showLyricsOffsetControls = false
        isLyricsLoading = track != null
        isSearchingLyrics = false
        if (lyricSearchTrackId != track?.id || track == null) {
            manualLyricSearchJob?.cancel()
            unifiedLyricSearchResults.clear()
            pendingLyricSources.clear()
            isManualSearchLoading = false
            lyricSearchTrackId = null
        }
        if (track == null) {
            clearLyricsLinesAll()
            rawPlainLyrics = null
            currentLyricsSource = null
            currentLyricsResultKey = null
            lyricsRevision++
            manualSearchQuery = ""
            return
        }

        val effectiveArtist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }
        val queries = generateSearchQueries(track.title ?: "", effectiveArtist, track.user?.username)
        val (parsedArtist, parsedTitle) = parseArtistAndTitle(track.title ?: "", effectiveArtist)
        // The first song of a two-song title: the whole title is not what any lyrics site calls it.
        val searchTitle = LyricsMatcher.titleParts(parsedTitle).firstOrNull() ?: parsedTitle
        manualSearchQuery = if (searchTitle.isNotBlank() && parsedArtist.isNotBlank()) "$searchTitle $parsedArtist" else (queries.firstOrNull() ?: "")
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            val speed = com.alananasss.kittytune.data.LyricsScrollSpeedRepository.get(track.id)
            val sync = com.alananasss.kittytune.data.LyricsOffsetRepository.get(track.id)
            withContext(Dispatchers.Main) {
                trackAutoScrollSpeed = speed
                lyricsSync = sync
            }

            // Lyrics the listener made or imported for this track win over everything (tester's list, 28 and 29).
            val custom = com.alananasss.kittytune.data.lyrics.CustomLyricsStore.get(track.id)
            if (custom != null) {
                withContext(Dispatchers.Main) {
                    loadCustomLyrics(custom, persist = false)
                    currentLyricsSource = "custom"
                }
                return@launch
            }

            // A previously chosen manual search result wins over automatic matching.
            val storedOverride = getLyricsOverride(track.id)
            if (storedOverride != null) {
                withContext(Dispatchers.Main) { selectUnifiedLyricResult(storedOverride) }
                return@launch
            }

            val preference = lyricsOrderSignature()

            // Cache first: a hit puts the lyrics on screen in this frame instead of after a
            // dozen HTTP round trips, which is what made them arrive ten seconds into the song
            // and flash "unavailable" until then (issue #33).
            val cached = LyricsCache.get(track.id, preference)
            if (cached != null && cached.found) {
                withContext(Dispatchers.Main) {
                    applyLyricsPayload(LyricsPayload(cached.lines, cached.plain, cached.provider, cached.mxmTrackId))
                }
                prefetchQueueLyrics()
                return@launch
            }

            val local = loadEmbeddedLyrics(track)
            if (local != null) {
                withContext(Dispatchers.Main) { applyLyricsPayload(local) }
                prefetchQueueLyrics()
                return@launch
            }

            // Debounce misses briefly so repeated track starts don't keep hammering providers,
            // while an offline lookup doesn't suppress retries for the full 12-hour TTL.
            if (cached != null && !retryMiss && System.currentTimeMillis() - cached.savedAtMs in 0L..60_000L) {
                withContext(Dispatchers.Main) {
                    applyLyricsPayload(LyricsPayload(emptyList(), null, null))
                }
                prefetchQueueLyrics()
                return@launch
            }

            withContext(Dispatchers.Main) {
                if (isActive && track.playbackKey() == uiCurrentTrack?.playbackKey()) {
                    clearLyricsLinesAll()
                    rawPlainLyrics = null
                    currentLyricsSource = null
                    currentLyricsResultKey = null
                    lyricsRevision++
                }
            }

            val payload = resolveLyrics(track, queries)
            if (!isActive) return@launch

            LyricsCache.put(
                track.id,
                LyricsCache.Entry(
                    found = payload != null && !payload.isEmpty,
                    lines = payload?.lines.orEmpty(),
                    plain = payload?.plain,
                    provider = payload?.provider,
                    providerPreference = preference,
                    mxmTrackId = payload?.mxmTrackId,
                ),
            )

            withContext(Dispatchers.Main) {
                applyLyricsPayload(payload ?: LyricsPayload(emptyList(), null, null))
            }
            prefetchQueueLyrics()
        }
        searchLyricsInBackground(track, manualSearchQuery)
    }

    /** Publishes a resolved lookup to the screen. Main thread only. */
    private fun applyLyricsPayload(payload: LyricsPayload) {
        val sanitizedPlain = payload.plain?.let { plain ->
            if (com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.isYamlContent(plain)) {
                com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.extractPlainLyricsFromYaml(plain)
            } else {
                plain
            }
        }?.takeIf { it.isNotBlank() }
            // Last line of defence: never publish an unparsed XML document as plain lyrics.
            ?.takeUnless { LyricsUtils.looksLikeTtml(it) }
        setAndFilterLyricsLines(payload.lines)
        rawPlainLyrics = sanitizedPlain
        currentLyricsSource = payload.provider.takeUnless { payload.isEmpty }
        lyricsMxmTrackId = payload.mxmTrackId
        uiCurrentTrack?.let { refineLyricVoices(it) }
        lyricsMode = if (payload.lines.isNotEmpty()) LyricsMode.SYNCED else LyricsMode.PLAIN
        isLyricsLoading = false
        lyricsRevision++
    }

    /** Genius attributes voices to a particular recording and sequence of lead lyrics. */
    private val lyricVoicesCache = com.alananasss.kittytune.core.BoundedCache<Pair<PlaybackTrackKey, List<String?>>, List<LyricSinger>>(64)
    private var lyricVoicesJob: Job? = null

    /**
     * Gives the synced lines on screen the voice Genius says sings each of them, for the duet view: two artists
     * on two sides, and no duet for a song one artist sings throughout. Runs after the lyrics are shown and only
     * touches them if they are still the ones it looked at. See [com.alananasss.kittytune.data.lyrics.GeniusVoices].
     */
    private fun refineLyricVoices(track: Track) {
        lyricVoicesJob?.cancel()
        if (rawLyricsLines.isEmpty() || isTrackDuetBlacklisted(track.id)) return
        if (!isDuetViewEnabled && !lyricsFullScreenDuetViewEnabled && !lyricsSidebarDuetViewEnabled) return
        val lines = rawLyricsLines.toList()
        val trackKey = track.playbackKey()
        val key = lyricVoicesKey(trackKey, lines)
        // Already known, usually because the track was looked up while the one before it played (see
        // prefetchQueueLyrics): the lines take their sides before they are first shown, instead of appearing in one
        // column and moving apart a second later.
        lyricVoicesCache[key]?.let { voices ->
            if (voices.size == lines.size) setAndFilterLyricsLines(lines.mapIndexed { i, line -> line.copy(singer = voices[i], agent = null) })
            return
        }
        lyricVoicesJob = viewModelScope.launch(Dispatchers.IO) {
            val voices = lyricVoicesCache[key] ?: findLyricVoices(track, lines).also { lyricVoicesCache[key] = it }
            if (voices.size != lines.size) return@launch
            withContext(Dispatchers.Main) {
                if (uiCurrentTrack?.playbackKey() != trackKey || rawLyricsLines.toList() != lines) return@withContext
                val voiced = lines.mapIndexed { i, line -> line.copy(singer = voices[i], agent = null) }
                setAndFilterLyricsLines(voiced)
            }
        }
    }

    private fun lyricVoicesKey(trackKey: PlaybackTrackKey, lines: List<LyricLine>) =
        trackKey to lines.map { line -> line.text.takeIf { line.isLeadVocal() } }

    /** Whether any lyrics view would show [track] as a duet, so working out its voices is worth a Genius lookup. */
    private fun wantsLyricVoices(track: Track): Boolean =
        !isTrackDuetBlacklisted(track.id) && (isDuetViewEnabled || lyricsFullScreenDuetViewEnabled || lyricsSidebarDuetViewEnabled)

    /** The voices for [lines] from the track's Genius page, or an empty list when there is no page or no answer. */
    private suspend fun findLyricVoices(track: Track, lines: List<LyricLine>): List<LyricSinger> {
        val effectiveArtist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }
        val (artist, title) = parseArtistAndTitle(track.title ?: "", effectiveArtist)
        val songTitle = LyricsMatcher.titleParts(title).firstOrNull() ?: title
        val target = LyricsMatcher.Target(
            title = songTitle,
            artist = artist,
            durationMs = track.effectiveFullDurationMs ?: 0L,
            alternativeArtists = listOfNotNull(track.displayArtist, track.user?.username).filter { it.isNotBlank() },
        )
        val hit = com.alananasss.kittytune.data.network.GeniusClient.search("$songTitle $artist".trim())
            .filter { LyricsMatcher.isAcceptable(it.title, it.artist, target) }
            .maxByOrNull { LyricsMatcher.score(it.title, it.artist, 0.0, target) }
            ?: return emptyList()
        // The HTML, for the formatting that says who sings each line of a shared part; plain text as a fallback.
        val page = com.alananasss.kittytune.data.network.GeniusClient.lyricsHtml(hit.id)
            ?.let(com.alananasss.kittytune.data.lyrics.GeniusVoices::parseHtml)
            ?: com.alananasss.kittytune.data.network.GeniusClient.lyrics(hit.id)
                ?.let(com.alananasss.kittytune.data.lyrics.GeniusVoices::parsePlain)
            ?: return emptyList()
        // Who is credited, in order: the artist part of the title ("OD1NOKO + Kai Angel - song"), the account, the
        // Genius credit, and anyone the title adds with "feat." — some uploads name the second artist only there.
        val featured = Regex("""(?i)(?:\(|\[|\s)(?:feat\.?|ft\.?|featuring|with)\s+([^)\]]+)""")
            .findAll(track.title.orEmpty()).flatMap { com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(it.groupValues[1]).asSequence() }.toList()
        val credited = com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(artist) +
            com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(effectiveArtist) +
            com.alananasss.kittytune.data.lyrics.GeniusVoices.splitNames(hit.artistNames.orEmpty()) + featured
        return com.alananasss.kittytune.data.lyrics.GeniusVoices.voicesFor(lines, page, credited).orEmpty()
    }

    /** Lyrics tagged into the downloaded file, when the user asked for those to come first. */
    private suspend fun loadEmbeddedLyrics(track: Track): LyricsPayload? {
        if (!playerPrefs.getLyricsPreferLocal()) return null
        val localTrack = DownloadManager.getLocalTrack(track.id) ?: return null
        if (localTrack.localAudioPath.isEmpty()) return null
        val raw = LyricsUtils.extractLocalLyrics(localTrack.localAudioPath)
        if (raw.isNullOrBlank()) return null
        val trackDurationMs = track.effectiveFullDurationMs ?: 0L
        val parsed = LyricsUtils.parseLyricsContent(raw, trackDurationMs)
        // Embedded TTML that failed to parse must not be shown as raw tags; let the online
        // providers try instead.
        if (parsed.isEmpty() && LyricsUtils.looksLikeTtml(raw)) return null
        return LyricsPayload(
            lines = parsed.ifEmpty { listOf(LyricLine(raw, 0, trackDurationMs)) },
            plain = raw.takeIf { parsed.isEmpty() },
            provider = "LOCAL",
        )
    }

    /**
     * Warms the cache for the track queued after this one, so moving to it shows its lyrics
     * immediately rather than starting the whole search over. Runs detached from [lyricsJob]:
     * cancelling the current lookup should not throw away work already paid for.
     */
    private fun prefetchQueueLyrics() {
        lyricsPrefetchJob?.cancel()
        val next = uiQueueState.getOrNull(uiCurrentQueueIndex + 1) ?: return
        if (next.id == uiCurrentTrack?.id) return
        val preference = lyricsOrderSignature()
        if (getLyricsOverride(next.id) != null) return
        val cached = LyricsCache.get(next.id, preference)
        val wantsVoices = wantsLyricVoices(next)
        // Lyrics already known may still want translating, which is as good a reason to go on as the voices are.
        val wantsWords = anyTranslationEnabled || anyRomanizationEnabled
        if (cached != null && (!wantsWords || cached.lines.isEmpty()) && (!wantsVoices || cached.lines.isEmpty() || lyricVoicesCache[lyricVoicesKey(next.playbackKey(), cached.lines)] != null)) {
            return
        }

        lyricsPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
            var nextMxmTrackId = cached?.mxmTrackId
            val lines = if (cached != null) cached.lines else {
                val effectiveArtist = next.displayArtist.ifBlank { next.user?.username.orEmpty() }
                val queries = generateSearchQueries(next.title ?: "", effectiveArtist, next.user?.username)
                val payload = runCatching { resolveLyrics(next, queries) }.getOrNull()
                if (!isActive) return@launch
                LyricsCache.put(
                    next.id,
                    LyricsCache.Entry(
                        found = payload != null && !payload.isEmpty,
                        lines = payload?.lines.orEmpty(),
                        plain = payload?.plain,
                        provider = payload?.provider,
                        providerPreference = preference,
                        mxmTrackId = payload?.mxmTrackId,
                    ),
                )
                nextMxmTrackId = payload?.mxmTrackId
                payload?.lines.orEmpty()
            }
            // Translated ahead as well, so it is there when the song starts. What is already known costs nothing.
            val words = lines.map { it.text.trim() }.filter { it.isNotEmpty() }.distinct()
            if (words.isNotEmpty()) launch {
                val target = lyricsTranslationLang.takeIf { anyTranslationEnabled }
                val source = lines.filter { !it.translation.isNullOrBlank() }.associate { it.text.trim() to it.translation!!.trim() }
                if (target != null) LyricsTranslation.run(lyricsToTranslate(words, source, own = false, nextMxmTrackId, target), target) { _, _ -> }
                if (anyRomanizationEnabled) Translator.engine.romanize(words)
            }
            // The duet sides too, so the next song opens already split between its singers.
            if (wantsVoices && lines.isNotEmpty()) {
                val key = lyricVoicesKey(next.playbackKey(), lines)
                if (lyricVoicesCache[key] == null) {
                    val voices = runCatching { findLyricVoices(next, lines) }.getOrNull() ?: return@launch
                    if (isActive) lyricVoicesCache[key] = voices
                }
            }
        }
    }

    private suspend fun searchKuGouCandidate(
        target: LyricsMatcher.Target,
        trackDurationMs: Long,
    ): LyricsCandidate? {
        val candidates = LyricsMatcher.generateCandidatePairs(target.title, target.artist).take(3)
        for ((candTitle, candArtist) in candidates) {
            if (!currentCoroutineContext().isActive) return null
            val match = com.alananasss.kittytune.data.lyrics.clients.KuGouClient.searchMatch(
                title = candTitle,
                artist = candArtist,
                durationSeconds = (trackDurationMs / 1000).toInt(),
                target = target,
            ).getOrNull() ?: continue
            if (match.metadataVerified && !LyricsMatcher.isAcceptable(match.title, match.artist, target)) continue
            val parsed = LyricsUtils.parseLyricsContent(match.lyrics, trackDurationMs)
            val plain = if (parsed.isEmpty()) match.lyrics else null
            val score = if (match.metadataVerified) {
                LyricsMatcher.score(match.title, match.artist, match.durationSec, target)
            } else {
                // Metadata missing from API and LRC tags: usable only if no strong verified source answers.
                0.70f
            }
            val titleSim = if (match.metadataVerified) {
                LyricsMatcher.titleSimilarity(match.title, target)
            } else {
                0.70f
            }
            return LyricsCandidate(
                lines = parsed,
                plain = plain,
                provider = PreferredLyricsProvider.KUGOU.name,
                matchScore = score,
                titleSimilarity = titleSim,
            )
        }
        return null
    }

    private suspend fun searchGenericProviderCandidate(
        prefProvider: PreferredLyricsProvider,
        target: LyricsMatcher.Target,
        trackDurationMs: Long,
        trackId: String,
        albumTitle: String?,
    ): LyricsCandidate? {
        val provider = LyricsProviders.all[prefProvider] ?: return null
        val candidates = LyricsMatcher.generateCandidatePairs(target.title, target.artist)
        for ((candTitle, candArtist) in candidates) {
            if (!currentCoroutineContext().isActive) return null
            try {
                val result = provider.getLyrics(
                    id = trackId,
                    title = candTitle,
                    artist = candArtist,
                    album = albumTitle,
                    duration = (trackDurationMs / 1000).toInt(),
                )
                val raw = result.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                val lrcMeta = LyricsMatcher.extractLrcHeaderMetadata(raw)
                val effectiveTitle = lrcMeta?.first?.takeIf { it.isNotBlank() } ?: candTitle
                val effectiveArtist = lrcMeta?.second?.takeIf { it.isNotBlank() } ?: candArtist
                if (lrcMeta != null && lrcMeta.first.isNotBlank() &&
                    !LyricsMatcher.isAcceptable(lrcMeta.first, lrcMeta.second, target)
                ) {
                    continue
                }
                val parsed = LyricsUtils.parseLyricsContent(raw, trackDurationMs)
                // A TTML payload that failed to parse is unusable: showing the raw <tt> markup
                // is worse than letting the next provider answer.
                if (parsed.isEmpty() && LyricsUtils.looksLikeTtml(raw)) continue
                val plain = if (parsed.isEmpty()) raw else null
                var matchScore = LyricsMatcher.score(effectiveTitle, effectiveArtist, (trackDurationMs / 1000.0), target)
                var titleSim = LyricsMatcher.titleSimilarity(effectiveTitle, target)
                // Providers that do not expose candidate metadata in their response (e.g. HTML scrapers)
                // must not outrank metadata-verified strong matches unless their own LRC header confirms it.
                if (lrcMeta == null && prefProvider == PreferredLyricsProvider.MEGALOBIZ) {
                    matchScore = matchScore.coerceAtMost(0.72f)
                    titleSim = titleSim.coerceAtMost(0.72f)
                }
                return LyricsCandidate(
                    lines = parsed,
                    plain = plain,
                    provider = prefProvider.name,
                    matchScore = matchScore,
                    titleSimilarity = titleSim,
                )
            } catch (e: Exception) {
                // Continue to next candidate pair
            }
        }
        return null
    }

    /**
     * Runs the whole provider search for [track] without touching any UI state, so the same code
     * serves the track being played and the prefetch of the one after it.
     *
     * @return the best result found, or null when no provider had anything usable.
     */
    private suspend fun resolveLyrics(
        track: Track,
        queries: List<String>,
    ): LyricsPayload? = coroutineScope {
        PaxsenixClient.setApiKey(playerPrefs.getPaxsenixApiKey())
        val effectiveArtist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }
        val (parsedArtist, parsedTitle) = parseArtistAndTitle(track.title ?: "", effectiveArtist)
        val target = LyricsMatcher.Target(
            title = parsedTitle.ifBlank { track.title ?: "" },
            artist = parsedArtist.ifBlank { effectiveArtist },
            durationMs = track.effectiveFullDurationMs ?: 0L,
            alternativeTitles = (
                listOfNotNull(track.title, parsedTitle, track.title?.let { cleanTitleNoise(it) }) +
                    LyricsMatcher.titleParts(parsedTitle)
                ).filter { it.isNotBlank() }.distinct(),
            alternativeArtists = listOfNotNull(
                track.displayArtist,
                parsedArtist,
                track.publisherMetadata?.artist,
                track.user?.username,
            ).filter { it.isNotBlank() }.distinct(),
        )
        val trackDurationMs = target.durationMs
        val orderedProviders = playerPrefs.getLyricsProviderOrder()
            .filter { playerPrefs.getLyricsProviderEnabled(it) }
            .ifEmpty { DefaultLyricsProviderOrder }

        // Every source is asked at once, and the best answer wins: word timings, then line timings, then plain
        // text, among results that are about this song. Asked one after another and stopped at the first usable
        // answer, a plain text from the first source beat line-timed lyrics from the fifth (issue #66).
        suspend fun candidateFrom(providerId: PreferredLyricsProvider): LyricsCandidate? {
        return when (providerId) {
            PreferredLyricsProvider.MUSIXMATCH -> {
                val query = queries.firstOrNull() ?: "${target.title} ${target.artist}".trim()
                var found: LyricsCandidate? = null
                for (spelling in LyricsMatcher.queryVariants(query, track.title.orEmpty())) {
                    found = searchMusixmatchCandidates(spelling, target, trackDurationMs).firstOrNull()
                    if (found != null) break
                }
                found ?: com.alananasss.kittytune.data.lyrics.TitleSpellings.respelled(query)?.let { respelled ->
                    searchMusixmatchCandidates(respelled, target, trackDurationMs).firstOrNull()
                }
            }
            PreferredLyricsProvider.LRCLIB -> {
                // The whole title first, then each song of a two-song title on its own.
                val lrcLibQueries = (queries.firstOrNull()?.let { LyricsMatcher.queryVariants(it, track.title.orEmpty()) }.orEmpty() +
                    LyricsMatcher.titleParts(target.title).map { "$it ${target.artist}".trim() })
                    .ifEmpty { listOf("${target.title} ${target.artist}".trim()) }
                var found: LyricsCandidate? = null
                for (query in lrcLibQueries) {
                    found = searchLrcLibCandidates(query, target, trackDurationMs)
                        .filter { it.isUsable }
                        .maxByOrNull { it.rank }
                    if (found != null) break
                }
                // "NEWYORK" as SoundCloud titles it is only found as "NEW YORK": the spelling Genius gives it.
                found ?: queries.firstOrNull()
                    ?.let { com.alananasss.kittytune.data.lyrics.TitleSpellings.respelled(it) }
                    ?.let { respelled ->
                        searchLrcLibCandidates(respelled, target, trackDurationMs).filter { it.isUsable }.maxByOrNull { it.rank }
                    }
            }
            PreferredLyricsProvider.SIMPMUSIC -> {
                val results = ManualLyricsSearch.searchSimpMusic(
                    query = "${target.title} ${target.artist}",
                    durationMs = trackDurationMs,
                    target = target,
                    videoId = track.id.toString(),
                )
                ManualLyricsSearch.merge(emptyList(), results, target).firstOrNull()?.let { result ->
                    val raw = requireNotNull(result.rawContent)
                    val lines = LyricsUtils.parseLyricsContent(raw, trackDurationMs)
                    LyricsCandidate(
                        lines = lines,
                        plain = raw.takeIf { lines.isEmpty() },
                        provider = providerId.name,
                        matchScore = LyricsMatcher.score(result.name, result.artistName, result.durationSec, target),
                        titleSimilarity = LyricsMatcher.titleSimilarity(result.name, target),
                    )
                } ?: searchGenericProviderCandidate(
                    providerId, target, trackDurationMs, track.id.toString(), track.publisherMetadata?.albumTitle,
                )
            }
            PreferredLyricsProvider.KUGOU -> {
                searchKuGouCandidate(target, trackDurationMs)
            }
            PreferredLyricsProvider.GENIUS -> {
                null
            }
            else -> {
                searchGenericProviderCandidate(
                    prefProvider = providerId,
                    target = target,
                    trackDurationMs = trackDurationMs,
                    trackId = track.id.toString(),
                    albumTitle = track.publisherMetadata?.albumTitle,
                )
            }
        }
        }

        val answers = orderedProviders.map { providerId ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(LYRICS_SOURCE_TIMEOUT_MS) { runCatching { candidateFrom(providerId) }.getOrNull() }
            }
        }.awaitAll()
        var best: LyricsCandidate? = answers.withIndex()
            .mapNotNull { (i, c) ->
                c?.takeIf { it.isUsable }?.let { candidate ->
                    val bonus = LyricsMatcher.priorityBonus(i, orderedProviders.size)
                    i to candidate.copy(providerBonus = bonus)
                }
            }
            .maxWithOrNull(
                compareBy<Pair<Int, LyricsCandidate>> { (_, c) -> if (c.matchScore >= LyricsMatcher.CONFIDENT_MATCH) 1 else 0 }
                    .thenBy { (_, c) -> c.rank }
                    .thenByDescending { (i, _) -> i }
            )?.second

        if (best == null && playerPrefs.getLyricsProviderEnabled(PreferredLyricsProvider.GENIUS)) {
            best = searchGeniusCandidate(queries, target)
        }

        val candidate = best ?: return@coroutineScope null
        val syncedLines =
            if (candidate.syncTier >= LyricsMatcher.SYNC_TIER_LINE) candidate.lines else emptyList()
        LyricsPayload(
            lines = syncedLines,
            plain = candidate.plain
                ?: candidate.lines.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text },
            provider = candidate.provider,
            mxmTrackId = candidate.mxmTrackId,
        )
    }

    /**
     * LrcLib hits for one query. Every hit keeps its own plain text alongside its own timings, so
     * the two can never be mixed between songs.
     */
    private suspend fun searchLrcLibCandidates(
        query: String,
        target: LyricsMatcher.Target,
        trackDurationMs: Long,
    ): List<LyricsCandidate> {
        val directResults = if (target.title.isNotBlank() && target.artist.isNotBlank()) {
            try {
                LrcLibClient.api.searchLyricsStructured(target.title, target.artist)
            } catch (e: Exception) {
                emptyList()
            }
        } else emptyList()

        val queryResults = try {
            LrcLibClient.api.searchLyrics(query)
        } catch (e: Exception) {
            emptyList()
        }

        val allResults = (directResults + queryResults).distinctBy { it.id }
        return allResults
            .mapNotNull { result ->
                val candTitle = result.trackName?.takeIf { it.isNotBlank() } ?: result.name
                val altTitle = if (candTitle != result.name) result.name else null

                val titleSim = maxOf(
                    LyricsMatcher.titleSimilarity(candTitle, target),
                    altTitle?.let { LyricsMatcher.titleSimilarity(it, target) } ?: 0f
                )
                val isAcceptable = LyricsMatcher.isAcceptable(candTitle, result.artistName, target) ||
                    (altTitle != null && LyricsMatcher.isAcceptable(altTitle, result.artistName, target))
                if (!isAcceptable) return@mapNotNull null

                val parsed = LyricsUtils.parseLrcLibPayload(result, trackDurationMs)
                LyricsCandidate(
                    lines = parsed.lines,
                    plain = parsed.plain,
                    provider = "LRCLIB",
                    matchScore = LyricsMatcher.score(candTitle, result.artistName, result.duration, target),
                    titleSimilarity = titleSim,
                )
            }
    }

    /**
     * Musixmatch hits for one query.
     *
     * Search returns metadata only, so the actual lyrics cost a second round trip per track —
     * which is why exactly one entry gets fetched: the one that both matches best and advertises
     * the richest sync.
     */
    private suspend fun searchMusixmatchCandidates(
        query: String,
        target: LyricsMatcher.Target,
        trackDurationMs: Long,
    ): List<LyricsCandidate> {
        val results = try {
            MusixmatchClient.search(query)
        } catch (e: Exception) {
            emptyList()
        }
        // Exactly one hit is fetched, so this choice is final: whatever loses here never gets a second
        // chance from this provider. It used to be ranked tier-first, which meant that when the response
        // held both the right song and a better-synchronised wrong one, the wrong one was the only entry
        // the app ever downloaded — and no amount of ranking further down could recover from that
        // (issue #33). Same order as everywhere else now.
        val pick = results
            .filter { LyricsMatcher.isAcceptable(it.trackName, it.artistName, target) }
            .maxByOrNull { hit ->
                val syncTier = when {
                    hit.hasRichSync == 1 -> LyricsMatcher.SYNC_TIER_WORD
                    hit.hasSubtitles == 1 -> LyricsMatcher.SYNC_TIER_LINE
                    else -> LyricsMatcher.SYNC_TIER_PLAIN
                }
                val score = LyricsMatcher.score(
                    hit.trackName, hit.artistName, hit.trackLength.toDouble(), target
                )
                val titleSim = LyricsMatcher.titleSimilarity(hit.trackName, target)
                LyricsMatcher.rank(
                    syncTier = syncTier,
                    matchScore = score,
                    titleSimilarity = titleSim,
                )
            } ?: return emptyList()

        val data = try {
            MusixmatchClient.getLyricsData(pick.trackId, trackDurationMs)
        } catch (e: Exception) {
            return emptyList()
        }
        return listOf(
            LyricsCandidate(
                lines = data.first,
                plain = data.second,
                provider = "MUSIXMATCH",
                matchScore = LyricsMatcher.score(
                    pick.trackName,
                    pick.artistName,
                    pick.trackLength.toDouble(),
                    target,
                ),
                titleSimilarity = LyricsMatcher.titleSimilarity(pick.trackName, target),
                mxmTrackId = pick.trackId,
            )
        )
    }

    /** The best Genius page for any of the generated queries, as plain text. */
    private suspend fun searchGeniusCandidate(
        queries: List<String>,
        target: LyricsMatcher.Target,
    ): LyricsCandidate? {
        // The first few queries are the tightest; the looser tail is not worth another round trip
        // against a provider that cannot give timings anyway.
        for (query in queries.take(3)) {
            if (!currentCoroutineContext().isActive) return null
            val pick = com.alananasss.kittytune.data.network.GeniusClient.search(query)
                .filter { LyricsMatcher.isAcceptable(it.title, it.artist, target) }
                .maxByOrNull { LyricsMatcher.score(it.title, it.artist, 0.0, target) }
                ?: continue
            val plain = com.alananasss.kittytune.data.network.GeniusClient.lyrics(pick.id) ?: continue
            val titleSim = LyricsMatcher.titleSimilarity(pick.title, target)
            return LyricsCandidate(
                lines = emptyList(),
                plain = plain,
                provider = "GENIUS",
                matchScore = LyricsMatcher.score(pick.title, pick.artist, 0.0, target),
                titleSimilarity = titleSim,
            )
        }
        return null
    }

    fun reloadLyrics() {
        uiCurrentTrack?.let { loadLyrics(it, retryMiss = true) }
    }

    /** Nudges the offset here: the single one, or with two points the one nearer the playhead. */
    fun adjustLyricsOffset(amount: Long) {
        updateLyricsSync(lyricsSync.adjustedAt(uiCurrentPosition, amount))
    }

    fun resetLyricsOffset() {
        updateLyricsSync(com.alananasss.kittytune.data.LyricsSync.NONE)
    }

    /** Puts the first sync point at the playhead, keeping the offset the lyrics have there. */
    fun pinLyricsSyncStart() {
        updateLyricsSync(lyricsSync.withStartAt(uiCurrentPosition))
    }

    /**
     * Puts the second sync point at the playhead. Returns false, changing nothing, when it is too close to the
     * first one or the two would make the lyrics drift implausibly fast.
     */
    fun pinLyricsSyncEnd(): Boolean {
        val pinned = lyricsSync.withEndAt(uiCurrentPosition) ?: return false
        updateLyricsSync(pinned)
        return true
    }

    /** Back to a single offset, the one the lyrics have at the playhead. */
    fun clearLyricsSyncEnd() {
        updateLyricsSync(lyricsSync.singleAt(uiCurrentPosition))
    }

    private fun updateLyricsSync(sync: com.alananasss.kittytune.data.LyricsSync) {
        lyricsSync = sync
        val trackId = uiCurrentTrack?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            com.alananasss.kittytune.data.LyricsOffsetRepository.put(trackId, sync)
        }
    }

    // ─── Lyrics editor ─────────────────────────────────────────────────────────────────────────────
    // See [com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorState]. Kept here so the preview can leave the editor and come back to it.

    var lyricsEditor by mutableStateOf<com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorState?>(null)
        private set

    /** The editor is hidden while its lyrics play in the real views. */
    var lyricsEditorPreview by mutableStateOf(false)
        private set

    /** While the editor is open, the song plays alone: no automix, no crossfade, no next song at its end. */
    val lyricsEditorHold: Boolean get() = lyricsEditor != null

    /**
     * Opens the editor on the playing track: on its current synced lyrics when it has some (to correct them, or to
     * set who sings what, tester's list 87), else on its plain lyrics cleaned of section labels.
     */
    fun openLyricsEditor() {
        val track = currentTrack ?: return
        val synced = lyricsLines.filter { !it.isInstrumental }
        lyricsEditor = if (lyricsMode == LyricsMode.SYNCED && synced.isNotEmpty()) {
            val lines = com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorText.fromLyrics(synced)
            com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorState(track.id, lines.joinToString("\n") { if (it.isBackground) "(${it.text})" else it.text }, lines)
        } else {
            com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorState(track.id, com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorText.clean(rawPlainLyrics.orEmpty()))
        }
        lyricsEditorPreview = false
        isSearchingLyrics = false
        refreshPreloadedNext()
    }

    fun closeLyricsEditor(keepPreview: Boolean = false) {
        val wasPreviewing = lyricsEditorPreview
        lyricsEditor = null
        lyricsEditorPreview = false
        refreshPreloadedNext()
        // A preview left unsaved: the track's own lyrics come back.
        if (wasPreviewing && !keepPreview) loadLyrics(uiCurrentTrack)
    }

    /** Plays the lyrics being made in the app's own lyrics views, to check them (tester's list, 29). */
    fun previewLyricsEditor() {
        val editor = lyricsEditor ?: return
        val lines = editor.build(duration)
        if (lines.isEmpty()) return
        setAndFilterLyricsLines(lines)
        rawPlainLyrics = lines.joinToString("\n") { it.text }
        lyricsMode = LyricsMode.SYNCED
        lyricsEditorPreview = true
        showLyricsSheet = true
    }

    fun endLyricsPreview() {
        lyricsEditorPreview = false
    }

    /** Keeps the lyrics for the track and shows them; they win over every provider from now on. */
    fun saveLyricsEditor() {
        val editor = lyricsEditor ?: return
        if (!editor.prepareOutput(requireComplete = false)) {
            lyricsEditorPreview = false
            com.alananasss.kittytune.core.Toaster.show(str("lyrics_editor_retime_before_save"))
            return
        }
        val lines = editor.build(duration)
        if (lines.isEmpty()) return
        val yaml = com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorExport.toYaml(lines)
        val trackId = editor.trackId
        viewModelScope.launch {
            com.alananasss.kittytune.data.lyrics.CustomLyricsStore.put(trackId, yaml)
            if (uiCurrentTrack?.id == trackId) {
                setAndFilterLyricsLines(lines)
                rawPlainLyrics = lines.joinToString("\n") { it.text }
                lyricsMode = LyricsMode.SYNCED
                currentLyricsSource = "custom"
            }
            closeLyricsEditor(keepPreview = true)
            com.alananasss.kittytune.core.Toaster.confirm(str("lyrics_editor_saved"))
        }
    }

    /** Removes the listener's own lyrics for the playing track; the providers' come back. */
    fun deleteCustomLyrics() {
        val track = uiCurrentTrack ?: return
        viewModelScope.launch {
            com.alananasss.kittytune.data.lyrics.CustomLyricsStore.remove(track.id)
            loadLyrics(track)
        }
    }

    fun loadCustomLyrics(content: String, persist: Boolean = true) {
        val forTrack = uiCurrentTrack
        viewModelScope.launch {
            val trackDuration = uiCurrentTrack?.effectiveFullDurationMs ?: uiCurrentTrack?.durationMs ?: 0L
            // SRT is read through LRC; the other formats (LRC, enhanced LRC, TTML, QRC, lyricsfile YAML) as they are.
            val readable = if (Regex("""^\s*\d+\s*\n\s*\d{1,2}:\d{2}:\d{2}[,.]\d+\s*-->""").containsMatchIn(content.replace("\r\n", "\n")))
                com.alananasss.kittytune.ui.player.lyrics.editor.LyricsEditorExport.srtToLrc(content) ?: content else content
            val resultLines = LyricsUtils.parseLyricsContent(readable, trackDuration)
            // Kept for the track: imported or made here, they come back the next time it plays (tester's list, 28).
            if (persist && forTrack != null && resultLines.isNotEmpty()) {
                com.alananasss.kittytune.data.lyrics.CustomLyricsStore.put(forTrack.id, readable)
            }
            withContext(Dispatchers.Main) {
                setAndFilterLyricsLines(resultLines)
                rawPlainLyrics = when {
                    resultLines.isNotEmpty() -> resultLines.joinToString("\n") { it.text }
                    // Unparsed TTML stays hidden rather than dumped as raw XML tags.
                    LyricsUtils.looksLikeTtml(content) -> null
                    else -> content
                }
                lyricsMode = if (resultLines.isNotEmpty()) LyricsMode.SYNCED else LyricsMode.PLAIN
                isSearchingLyrics = false
                isLyricsLoading = false
            }
        }
    }

    private suspend fun processLyricsResponse(response: LrcLibResponse?, trackDuration: Long) {
        val parsed = if (response != null) {
            LyricsUtils.parseLrcLibPayload(response, trackDuration)
        } else {
            LyricsUtils.ParsedLrcLibLyrics(emptyList(), null, null)
        }
        val resultLines = parsed.lines

        withContext(Dispatchers.Main) {
            setAndFilterLyricsLines(resultLines)

            rawPlainLyrics = (parsed.plain ?: if (resultLines.isNotEmpty()) {
                resultLines.joinToString("\n") { it.text }
            } else {
                response?.syncedLyrics
            })?.takeUnless { LyricsUtils.looksLikeTtml(it) }

            lyricsMode = if (resultLines.isNotEmpty()) {
                LyricsMode.SYNCED
            } else {
                LyricsMode.PLAIN
            }

            isLyricsLoading = false
        }
    }

    /**
     * Searches a provider for lyrics to pick by hand.
     *
     * Only one search runs at a time, and the results replace rather than accumulate. Both halves of that
     * were needed: pressing the button twice used to start two searches that each cleared the list and then
     * appended to it, so the second one's results landed on top of the first one's — and since both searched
     * the same thing, every row appeared twice. `LazyColumn` keys rows by id, two rows with one id is a
     * duplicate key, and a duplicate key takes the window down: `Key "205071906MUSIXMATCH" was already used`
     * (issue #33).
     *
     * The de-duplication is a second, independent guard. A provider is entitled to return the same track
     * twice, and when it does, the list must not be able to crash the app.
     */
    private var manualLyricSearchJob: Job? = null

    /**
     * Searches for lyrics to pick by hand, [provider] being one source's name or "ALL".
     *
     * Every source is asked on its own and its results join the list as soon as it answers, so the fast
     * sources are on screen while LrcLib is still thinking; the list used to stay empty until the slowest
     * source was done. Results belong to the track they were searched for and are dropped with it.
     */
    fun searchLyricsManual(query: String, provider: String = manualSearchProvider) =
        startManualLyricsSearch(query, provider, onSettled = null)

    /**
     * Which search the list belongs to. A search cancelled by the next one (a chip clicked while the first was
     * still running) used to clear the spinners and the "searching" flag on its way out, after the new search had
     * set them: the panel then showed nothing, and stayed empty until the slow source answered (issue #66).
     */
    private var manualSearchGeneration = 0

    private fun startManualLyricsSearch(query: String, provider: String, onSettled: ((LyricsMatcher.Target) -> Unit)?) {
        manualSearchProvider = provider
        if (query.isBlank()) return
        val track = uiCurrentTrack ?: return
        manualLyricSearchJob?.cancel()
        val generation = ++manualSearchGeneration
        unifiedLyricSearchResults.clear()
        lyricSearchTrackId = track.id
        val sources = ManualLyricsSearch.providersFor(provider, playerPrefs)
        pendingLyricSources.clear()
        pendingLyricSources.addAll(sources)
        isManualSearchLoading = sources.isNotEmpty()

        val effectiveArtist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }
        val searchTrack = LyricsSearchTrack(
            id = track.id.toString(),
            title = track.title.orEmpty(),
            artist = effectiveArtist.trim(),
            album = track.publisherMetadata?.albumTitle,
            durationMs = track.effectiveFullDurationMs ?: 0L,
        )
        val (parsedArtist, parsedTitle) = parseArtistAndTitle(track.title ?: "", effectiveArtist)
        val target = LyricsMatcher.Target(
            title = parsedTitle.ifBlank { track.title.orEmpty() },
            artist = parsedArtist.ifBlank { effectiveArtist },
            durationMs = searchTrack.durationMs,
            alternativeTitles = (listOfNotNull(track.title) + LyricsMatcher.titleParts(parsedTitle)).filter { it.isNotBlank() },
            alternativeArtists = listOfNotNull(track.displayArtist, track.user?.username).filter { it.isNotBlank() },
        )

        manualLyricSearchJob = viewModelScope.launch {
            PaxsenixClient.setApiKey(playerPrefs.getPaxsenixApiKey())
            val merger = ProgressiveLyricsMerger()
            try {
                supervisorScope {
                    sources.forEach { source ->
                        launch(Dispatchers.IO) {
                            val found = withTimeoutOrNull(ManualLyricsSearch.PROVIDER_TIMEOUT_MS) {
                                ManualLyricsSearch.search(source, query, searchTrack)
                            }.orEmpty()
                            withContext(Dispatchers.Main) {
                                merger.merge(
                                    incoming = found,
                                    target = target,
                                    current = { unifiedLyricSearchResults.toList() },
                                    activeKey = { currentLyricsResultKey },
                                    isCurrent = { generation == manualSearchGeneration },
                                ) { merged ->
                                    unifiedLyricSearchResults.clear()
                                    unifiedLyricSearchResults.addAll(merged)
                                    pendingLyricSources.remove(source)
                                }
                            }
                        }
                    }
                }
                onSettled?.invoke(target)
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    if (generation == manualSearchGeneration) {
                        pendingLyricSources.clear()
                        isManualSearchLoading = false
                    }
                }
            }
        }
    }

    /**
     * Runs the search-by-hand for [track] in the background once its lyrics are settled, so the manual search
     * opens on results already there instead of starting from nothing (issue #66).
     */
    private fun searchLyricsInBackground(track: Track, query: String) {
        viewModelScope.launch {
            lyricsJob?.join()
            delay(BACKGROUND_LYRICS_SEARCH_DELAY_MS)
            if (uiCurrentTrack?.id != track.id) return@launch
            if (lyricSearchTrackId == track.id && unifiedLyricSearchResults.isNotEmpty()) return@launch
            startManualLyricsSearch(query, ManualLyricsSearch.ALL) { target -> upgradeToSyncedLyrics(track, target) }
        }
    }

    /**
     * The automatic lookup settled on plain text or nothing, while the search for the manual list found this song
     * with timings: those are used. The lookup and the list rank differently, and a song that played unsynced
     * while LrcLib's line-timed copy sat at the top of the list made no sense (issue #66).
     */
    private fun upgradeToSyncedLyrics(track: Track, target: LyricsMatcher.Target) {
        if (uiCurrentTrack?.id != track.id || lyricsMode == LyricsMode.SYNCED || isLyricsLoading) return
        if (getLyricsOverride(track.id) != null) return
        val best = unifiedLyricSearchResults.firstOrNull {
            (it.hasLineSync || it.hasWordSync) && ManualLyricsSearch.isConfidentMatch(it, target)
        } ?: return
        selectUnifiedLyricResult(best, isManualPick = false)
    }

    fun selectUnifiedLyricResult(result: UnifiedLyricResult, isManualPick: Boolean = true) {
        // The automatic search has to be cut dead here. It was left running, so a slow resolution —
        // and it is slow once Genius is in the chain — finished after the manual pick and overwrote
        // it with whatever it had found, which is the "after some time it adds synchronised text
        // that does not match this song" report in issue #33.
        lyricsJob?.cancel()
        lyricsPrefetchJob?.cancel()
        val pickedForTrackId = uiCurrentTrack?.id
        viewModelScope.launch(Dispatchers.IO) {
            isLyricsLoading = true
            var finalLines = emptyList<LyricLine>()
            var finalPlain: String? = null
            val mxmTrackId = result.id.toLongOrNull().takeIf { result.provider.equals("MUSIXMATCH", ignoreCase = true) }

            if (result.rawContent != null) {
                val parsedLines = LyricsUtils.parseLyricsContent(result.rawContent, duration)
                finalLines = if (result.provider.equals("LRCLIB", ignoreCase = true)) {
                    LyricsUtils.validateLrcLibWordTimings(parsedLines)
                } else {
                    parsedLines
                }
                if (finalLines.isEmpty()) {
                    finalPlain = LyricsUtils.extractPlainLyricsFromYaml(result.rawContent)
                        ?: result.rawContent.takeUnless {
                            LyricsUtils.isYamlContent(it) || LyricsUtils.looksLikeTtml(it)
                        }
                }
            } else {
                when (result.provider.uppercase()) {
                    "LRCLIB" -> {
                        try {
                            val lrcData = LrcLibClient.api.getLyricsById(result.id.toLong())
                            val parsed = LyricsUtils.parseLrcLibPayload(lrcData, duration)
                            finalLines = parsed.lines
                            finalPlain = parsed.plain
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }

                    "GENIUS" -> {
                        finalPlain = com.alananasss.kittytune.data.network.GeniusClient
                            .lyrics(result.id.toLongOrNull() ?: 0L)
                    }

                    "MUSIXMATCH" -> {
                        val data = MusixmatchClient.getLyricsData(result.id.toLong(), duration)
                        finalLines = data.first
                        finalPlain = data.second
                    }

                    else -> {
                        val p = LyricsProviders.all[PreferredLyricsProvider.fromName(result.provider)]
                        if (p != null) {
                            val raw = p.getLyrics(
                                id = result.id,
                                title = result.name,
                                artist = result.artistName,
                                album = result.albumName,
                                duration = (duration / 1000).toInt()
                            ).getOrNull()
                            if (!raw.isNullOrBlank()) {
                                finalLines = LyricsUtils.parseLyricsContent(raw, duration)
                                if (finalLines.isEmpty() && !LyricsUtils.looksLikeTtml(raw)) finalPlain = raw
                            }
                        }
                    }
                }
            }

            if (!isManualPick && uiCurrentTrack?.id != pickedForTrackId) {
                withContext(Dispatchers.Main) { isLyricsLoading = false }
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (finalLines.isNotEmpty()) {
                    setAndFilterLyricsLines(finalLines)
                    rawPlainLyrics = finalPlain
                    lyricsMode = LyricsMode.SYNCED
                    uiCurrentTrack?.let { refineLyricVoices(it) }
                } else if (!finalPlain.isNullOrBlank()) {
                    // Picked by hand, so shown, even over synced lyrics: keeping the synced ones on screen
                    // made a click on a plain LrcLib result look like it did nothing (issue #66).
                    clearLyricsLinesAll()
                    rawPlainLyrics = finalPlain
                    lyricsMode = LyricsMode.PLAIN
                } else {
                    clearLyricsLinesAll()
                    rawPlainLyrics = null
                    lyricsMode = LyricsMode.PLAIN
                }
                isLyricsLoading = false
                isSearchingLyrics = false
                lyricsRevision++
                currentLyricsSource = result.provider.takeIf { finalLines.isNotEmpty() || !finalPlain.isNullOrBlank() }
                lyricsMxmTrackId = mxmTrackId
                currentLyricsResultKey = result.key.takeIf { finalLines.isNotEmpty() || !finalPlain.isNullOrBlank() }
            }

            // Remember the manual pick for the current track (issue #27), and drop the cached
            // automatic match so it cannot come back on the next play.
            if (isManualPick && (finalLines.isNotEmpty() || !finalPlain.isNullOrBlank())) {
                uiCurrentTrack?.id?.let {
                    saveLyricsOverride(it, result)
                    LyricsCache.invalidate(it)
                }
            } else if (!isManualPick && finalLines.isNotEmpty() && pickedForTrackId != null) {
                // Found for the track rather than chosen by the listener: cached like an automatic match, so the
                // timed copy is there from the start next time.
                val preference = lyricsOrderSignature()
                LyricsCache.put(
                    pickedForTrackId,
                    LyricsCache.Entry(
                        found = true,
                        lines = finalLines,
                        plain = finalPlain,
                        provider = result.provider,
                        providerPreference = preference,
                        mxmTrackId = mxmTrackId,
                    ),
                )
            }
        }
    }

    fun selectLyricResult(result: LrcLibResponse) {
        viewModelScope.launch(Dispatchers.IO) { processLyricsResponse(result, duration) }
    }

    private fun cleanTitleNoise(title: String): String = title.replace(Regex("\\(.*?\\)|\\[.*?]"), "")
        .replace(Regex("(?i)(official video|lyrics|ft\\.|feat\\.|prod\\.)"), "").trim()

    fun navigateToTrackDetails(trackId: Long, initialTab: Int = 0) {
        showMenuSheet = false; showDetailsSheet = false; navigateToPlaylistId = "track_detail:$trackId?tab=$initialTab"
    }

    /** The track whose share card is open (port of Android PR #83), or null when none is. */
    var shareCardTrack by mutableStateOf<Track?>(null)
        private set

    /** Its artwork, loaded once when the card opens. */
    var shareCardArtwork by mutableStateOf<org.jetbrains.skia.Image?>(null)
        private set

    /** Up to two lines from where playback stands: the card's default lyrics, captured when it opens. */
    var shareCardLyrics by mutableStateOf<List<String>>(emptyList())
        private set

    /** Every sung line, for the card's line picker. */
    var shareCardAllLyrics by mutableStateOf<List<String>>(emptyList())
        private set

    fun openShareCard(track: Track) {
        shareCardTrack = track
        shareCardArtwork = null
        // Lyrics only belong on the card of the track they were loaded for.
        val isPlaying = uiCurrentTrack?.id == track.id
        val sung = if (isPlaying) lyricsLines.filter { it.text.isNotBlank() } else emptyList()
        shareCardAllLyrics = sung.map { it.text }
        val start = sung.indexOfLast { it.startTime <= uiCurrentPosition }.coerceAtLeast(0)
        shareCardLyrics = sung.drop(start).take(2).map { it.text }
        showMenuSheet = false
        viewModelScope.launch {
            val image = withContext(Dispatchers.IO) {
                runCatching {
                    track.fullResArtwork?.let { url ->
                        com.alananasss.kittytune.core.image.SkiaImages.decode(java.net.URI(url).toURL().openStream().use { it.readBytes() })
                    }
                }.getOrNull()
            }
            // A slow artwork for a card that was closed or replaced in the meantime is dropped.
            if (shareCardTrack?.id == track.id) shareCardArtwork = image
        }
    }

    fun dismissShareCard() {
        shareCardTrack = null
        shareCardArtwork = null
        shareCardLyrics = emptyList()
        shareCardAllLyrics = emptyList()
    }

    fun shareTrack(track: Track) {
        // SoundCloud tracks get the copy dialog (short link, "show it's me"); anything else is copied as is.
        com.alananasss.kittytune.ui.share.CopyLink.request(
            com.alananasss.kittytune.ui.share.CopyLink.shareableOf(track),
            track.permalinkUrl ?: "https://soundcloud.com/tracks/${track.id}",
        )
        showMenuSheet = false
    }

    fun openTrackDetails(target: Track) {
        viewModelScope.launch {
            val isLocalFile = target.source == "local" || target.id < 0
            val isOnline = com.alananasss.kittytune.utils.NetworkUtils.isInternetAvailable()
            if (!isLocalFile && isOnline) {
                navigateToTrackDetails(target.id)
                return@launch
            }
            if (!isLocalFile && DownloadManager.getLocalTrack(target.id)?.localAudioPath.isNullOrEmpty()) {
                showTrackActionOfflineDialog = true
                return@launch
            }

            selectedTrackForSheet = target
            showMenuSheet = false
            showDetailsSheet = true
        }
    }

    fun openComments(targetTrack: Track? = null) {
        val target = targetTrack ?: selectedTrackForSheet ?: trackForMenu ?: currentTrack ?: return
        if (!target.hasSoundCloudComments()) return
        selectedTrackForSheet = target
        showMenuSheet = false
        showDetailsSheet = false
        showCommentsSheet = true
        if (currentUserId == 0L || currentUser == null) fetchUserProfile()
        loadComments(true, target)
    }

    fun onCommentSortChanged(sort: CommentSort) {
        if (commentSort == sort) return
        commentSort = sort
        loadComments(refresh = true)
    }

    fun navigateToExpandedQueue() {
        showMenuSheet = false
        showDetailsSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "expanded_queue"
    }

    fun resolveAndNavigateToArtist(username: String, artistId: Long? = null) {
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false

        if (artistId != null && artistId > 0) {
            navigateToPlaylistId = "profile:$artistId"
            return
        }

        val cleanName = username.replace("@", "")
            .replace(Regex("[\\p{C}\\p{Zl}\\p{Zp}]"), "")
            .trim()

        if (cleanName.isBlank()) return

        viewModelScope.launch {
            try {
                val resolvedObject = api.resolveUrl("https://soundcloud.com/$cleanName")
                val user = gson.fromJson(resolvedObject, User::class.java)
                if (user.id > 0) {
                    navigateToPlaylistId = "profile:${user.id}"
                    return@launch
                }
            } catch (_: Exception) {
                try {
                    val search = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(cleanName)
                    val match = search.artists.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                        ?: search.artists.firstOrNull()
                    if (match != null && match.id.isNotBlank()) {
                        navigateToSpotifyArtist(match.id)
                        return@launch
                    }
                } catch (_: Exception) {}
                emitUiEvent(str("error_generic"))
            }
        }
    }

    fun navigateToTag(tagName: String) {
        showDetailsSheet = false; isPlayerExpanded = false; navigateToPlaylistId = "tag:$tagName"
    }

    fun navigateToArtist(userId: Long) {
        if (userId <= 0) return
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "profile:$userId"
    }

    /** True when the track comes from the Spotify catalog (metadata-only source). */
    fun isSpotifyTrack(track: Track?): Boolean = track?.source == "spotify" || track?.spotifyCatalogTrackId() != null

    fun getSpotifyTrackId(track: Track?): String? = track?.spotifyCatalogTrackId()

    /** Resolves the primary Spotify artist id of a catalog track, if any. */
    fun getSpotifyTrackArtistId(track: Track?): String? {
        if (!isSpotifyTrack(track)) return null
        track?.artists?.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let { return it }
        return track?.user?.urn
            ?.takeIf { it.startsWith("spotify:artist:") }
            ?.removePrefix("spotify:artist:")
            ?.ifBlank { null }
            ?: track?.user?.permalink?.takeIf { it.isNotBlank() }
    }

    fun navigateToSpotifyArtist(artistId: String) {
        if (artistId.isBlank()) return
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "spotify_artist:$artistId"
    }

    fun navigateToAlbum(albumId: String) {
        val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(albumId)
        if (cleanId.isBlank()) return
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "spotify:album:$cleanId"
    }

    // ---- Multi-artist selection (tracks credited to several Spotify artists) ----

    var showSelectArtistDialog by mutableStateOf(false)
        private set
    var selectedArtistDialogTrack by mutableStateOf<Track?>(null)
        private set

    /**
     * Artists the selection dialog offers. Held separately from the track so a
     * caller without one — an album or radio header — can open the same dialog.
     */
    var selectArtistOptions by mutableStateOf<List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef>>(emptyList())
        private set

    /**
     * Entry point for any "open artist" action on a track: with a single
     * catalog artist it navigates directly, with several ones it opens the
     * selection dialog (same behavior as the Android player).
     */
    fun navigateToTrackArtist(
        track: Track?,
        artist: com.alananasss.kittytune.data.spotify.SpotifyArtistRef? = null
    ) {
        if (track == null) return
        if (artist != null) {
            navigateToCreditedArtist(artist)
            return
        }
        val artists = navigableArtists(track.artists)
        when {
            artists.size > 1 -> openSelectArtistDialog(artists, track)
            artists.size == 1 -> navigateToCreditedArtist(artists.first())
            isSpotifyTrack(track) -> {
                val fallbackId = getSpotifyTrackArtistId(track)
                if (!fallbackId.isNullOrBlank()) navigateToSpotifyArtist(fallbackId)
                else track.user?.id?.takeIf { it > 0 }?.let { navigateToArtist(it) }
            }
            else -> {
                val urn = track.user?.urn
                val externalArtistUrn = when {
                    urn?.startsWith("deezer:artist:") == true ||
                        urn?.startsWith("tidal:artist:") == true ||
                        urn?.startsWith("qobuz:artist:") == true ||
                        urn?.startsWith("vk:artist:") == true -> urn
                    urn?.startsWith("spotify:artist:") == true -> "spotify_artist:${com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(urn)}"
                    else -> null
                }
                val userId = track.user?.id
                if (!externalArtistUrn.isNullOrBlank()) {
                    showDetailsSheet = false
                    showMenuSheet = false
                    showCommentsSheet = false
                    isPlayerExpanded = false
                    navigateToPlaylistId = externalArtistUrn
                } else if (userId != null && userId > 0) {
                    navigateToArtist(userId)
                } else if (track.displayArtist.isNotBlank()) {
                    resolveAndNavigateToArtist(track.displayArtist)
                }
            }
        }
    }

    /**
     * Same routing for a bare artist list (Spotify album / radio headers, where
     * the credited artists don't hang off a single track): one artist opens the
     * profile, several open the picker, none falls back to the SoundCloud user.
     */
    fun navigateToArtistChoice(
        artists: List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef>?,
        fallbackUserId: Long? = null
    ) {
        val navigable = navigableArtists(artists)
        when {
            navigable.size > 1 -> openSelectArtistDialog(navigable, null)
            navigable.size == 1 -> navigateToCreditedArtist(navigable.first())
            else -> fallbackUserId?.takeIf { it > 0 }?.let { navigateToArtist(it) }
        }
    }

    private fun openSelectArtistDialog(
        artists: List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef>,
        track: Track?
    ) {
        // The sheet the click came from is stale once the picker is up.
        showMenuSheet = false
        showDetailsSheet = false
        showCommentsSheet = false
        selectArtistOptions = artists
        selectedArtistDialogTrack = track
        showSelectArtistDialog = true
    }

    /** Artists we can actually open a profile for, without duplicates. */
    private fun navigableArtists(
        artists: List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef>?
    ): List<com.alananasss.kittytune.data.spotify.SpotifyArtistRef> =
        artists.orEmpty()
            .filter { it.id.isNotBlank() || !it.uri.isNullOrBlank() }
            .distinctBy { it.id.ifBlank { it.uri.orEmpty() } }

    fun navigateToCreditedArtist(artist: com.alananasss.kittytune.data.spotify.SpotifyArtistRef) {
        val id = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(artist.id.ifBlank { artist.uri.orEmpty() })
        navigateToSpotifyArtist(id)
    }

    fun dismissSelectArtistDialog() {
        showSelectArtistDialog = false
        selectedArtistDialogTrack = null
        selectArtistOptions = emptyList()
    }

    /** The Artist Studio's statistics for one of the listener's own tracks. */
    fun navigateToTrackInsights(track: Track) {
        if (track.id <= 0) return
        showDetailsSheet = false
        showMenuSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "studio_insights/PLAYS/ALL_TIME/${track.id}/${com.alananasss.kittytune.ui.studio.encodeTitle(track.title.orEmpty())}"
    }

    fun navigateToEditTrack(trackId: Long) {
        if (trackId <= 0) return
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "edit_track:$trackId"
    }

    fun navigateToUpload() {
        showDetailsSheet = false
        showMenuSheet = false
        showCommentsSheet = false
        isPlayerExpanded = false
        navigateToPlaylistId = "upload"
    }

    fun canNavigateToContext(): Boolean {
        val id = (autoplayContext() ?: currentContext)?.navigationId ?: return false
        if (id.isBlank()) return false
        if (id == "your_mix" || id == "expanded_queue") return false
        return true
    }

    fun navigateToContext() {
        if (!canNavigateToContext()) return
        (autoplayContext() ?: currentContext)?.let { context ->
            var destination = context.navigationId
            // Defensive: if a navigationId ever arrives already route-prefixed,
            // normalize it. Every other prefix ("playlist_fans/", "local_playlist:",
            // "system_playlist:", ...) is a valid destination as-is and stays untouched.
            if (destination.startsWith("playlist_detail:")) {
                destination = destination.removePrefix("playlist_detail:")
            }
            // A trailer leads back to what it was cut from; My Wave lives on the home page.
            destination = destination.removePrefix(TRAILER_NAV_PREFIX)
            if (destination == MY_WAVE_NAV_ID) destination = "home"
            navigateToPlaylistId = destination
        }
    }

    fun onNavigationHandled() {
        navigateToPlaylistId = null
    }

    fun loadSocialProof(specificTrack: Track? = null) {
        val t = specificTrack ?: selectedTrackForSheet ?: trackForMenu ?: currentTrack ?: return
        val trackId = t.id
        if (trackId <= 0) {
            socialLikerUser = null
            return
        }
        if (socialProofTrackId == trackId) return
        socialProofTrackId = trackId
        viewModelScope.launch {
            try {
                isSocialLikerLoading = true
                socialLikerUser = null
                val trackUrn = "soundcloud:tracks:$trackId"
                val request = com.alananasss.kittytune.data.network.RelatedLikersGraphQl.request(
                    trackUris = listOf(trackUrn)
                )
                val response = com.alananasss.kittytune.data.network.RetrofitClient.create()
                    .getRelatedLikersGraphQL(request)
                val me = com.alananasss.kittytune.data.network.RetrofitClient.create().getMe()
                val myUrn = "soundcloud:users:${me.id}"
                val users = response.data?.allTracks
                    ?.flatMap { it.relatedLikers?.users.orEmpty() }
                    ?.filter { it.urn != myUrn }
                    .orEmpty()
                    .mapNotNull { u ->
                        val userId = u.urn?.substringAfterLast(':')?.toLongOrNull() ?: 0L
                        if (userId <= 0) return@mapNotNull null
                        User(
                            id = userId,
                            username = u.username,
                            avatarUrl = u.avatarUrl,
                            verified = u.verified ?: false,
                            urn = u.urn
                        )
                    }
                socialLikerUser = users.firstOrNull()
                // Hand the answer to the shared cache so the track's rows show the same faces
                // without asking for them again (issue #33).
                SocialProofRepository.putLikersForTrack(trackId, users)
            } catch (e: Exception) {
                e.printStackTrace()
                socialLikerUser = null
            } finally {
                isSocialLikerLoading = false
            }
        }
    }

    fun loadComments(refresh: Boolean = false, specificTrack: Track? = null) {
        val t = specificTrack ?: commentPageTrack ?: selectedTrackForSheet ?: trackForMenu ?: currentTrack ?: return
        val switchingTrack = commentPageTrack?.id != t.id
        if (refresh || switchingTrack) {
            commentsList.clear()
            commentNextHref = null
            commentNextCursor = null
            postsDuringLoad.clear()
            if (switchingTrack) {
                deletedComments.clear()
                confirmedLikes.clear()
                replyingToComment = null
            }
            commentPageTrack = t
        } else if (isCommentsLoading || commentNextCursor.isNullOrBlank()) {
            return
        }

        val requestId = commentPageRequests.start()
        val cursor = if (refresh || switchingTrack) null else commentNextCursor
        val sort = commentSort
        isCommentsLoading = true
        commentsErrorMessage = null
        if (refresh || switchingTrack) {
            commentsErrorNeedsLogin = false
            clearCommentsActionError()
            loadBlockedUsers()
            reactions.load(t.id)
        }

        viewModelScope.launch {
            try {
                val trackUrn = "soundcloud:tracks:${t.id}"
                val creatorId = t.user?.id?.takeIf { it > 0L } ?: parseSoundCloudUrnId(t.user?.urn)
                val creatorUrn = if (creatorId > 0L) "soundcloud:users:$creatorId" else null
                val creatorArtwork = t.user?.avatarUrl ?: t.artworkUrl
                val creatorName = t.displayArtist.ifBlank { t.user?.username ?: "" }
                val gqlSort = when (sort) {
                    CommentSort.NEWEST -> "NEWEST"
                    CommentSort.OLDEST -> "OLDEST"
                    CommentSort.TIMESTAMP -> "TIMESTAMP"
                    CommentSort.POPULAR -> null
                }

                val options = GraphQlCommentsOptionsInput(
                    sort = gqlSort,
                    first = 20,
                    repliesSort = "DESCENDING",
                    repliesFirst = 5,
                    after = cursor,
                    token = t.secretToken
                )
                val variables = GraphQlCommentsVariables(
                    trackUrn = trackUrn,
                    creatorUrn = creatorUrn,
                    options = options
                )
                val request = commentsRequest(sort, variables, replies = sort != CommentSort.POPULAR || popularComments.withReplies)
                val responseJson = api.postGraphQl("https://graph.soundcloud.com/graphql", request)
                if (!commentPageRequests.isCurrent(requestId)) return@launch
                val data = gson.fromJson(responseJson, GraphQlCommentsResponse::class.java)
                val trackComments = data.data?.trackComments
                val rawComments = trackComments?.comments

                if (rawComments != null) {
                    val mappedComments = rawComments.map { it.toComment(creatorArtwork, creatorName) }
                    val newComments = unseenComments(mappedComments)
                    commentsList.addAll(newComments)
                    if (rawComments.isNotEmpty()) popularComments.check(trackUrn, t.secretToken)

                    val pageInfo = trackComments.pageInfo
                    if (pageInfo?.hasNextPage == true && !pageInfo.endCursor.isNullOrBlank()) {
                        commentNextCursor = pageInfo.endCursor
                        commentNextHref = "graphql_cursor:${pageInfo.endCursor}"
                    } else {
                        commentNextCursor = null
                        commentNextHref = null
                    }
                } else {
                    val error = classifyGraphQlCommentError(data.errors)
                    val msg = commentErrorText(error)
                    if (commentsList.isEmpty()) {
                        commentsErrorMessage = msg
                        commentsErrorNeedsLogin = (error == SoundCloudCommentError.Unauthorized)
                    } else {
                        setCommentActionError(error)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                val error = classifySoundCloudCommentError(e, t)
                val msg = commentErrorText(error)
                if (commentsList.isEmpty()) {
                    commentsErrorMessage = msg
                    commentsErrorNeedsLogin = (error == SoundCloudCommentError.Unauthorized)
                } else {
                    setCommentActionError(error)
                }
            } finally {
                if (commentPageRequests.finish(requestId)) {
                    isCommentsLoading = false
                    for ((posted, parent) in postsDuringLoad) {
                        if (posted.id !in deletedComments && (parent == null || parent !in deletedComments)) {
                            commentsList.acceptPost(posted, parent, sort, commentNextHref != null)
                        }
                    }
                    postsDuringLoad.clear()
                }
            }
        }
    }

    private fun unseenComments(mappedComments: List<Comment>): List<Comment> {
        val existingIds = commentsList.mapTo(HashSet()) { it.id }
        return mappedComments.mapNotNull { c ->
            if (c.id in deletedComments || !existingIds.add(c.id)) return@mapNotNull null
            val likedState = confirmedLikes[c.id]
            val updatedReplies = c.replies
                ?.filter { it.id !in deletedComments }
                ?.map { r ->
                    val rLiked = confirmedLikes[r.id]
                    if (rLiked != null) r.copy(isLiked = rLiked.first, likesCount = rLiked.second) else r
                }
            c.copy(
                isLiked = likedState?.first ?: c.isLiked,
                likesCount = likedState?.second ?: c.likesCount,
                replies = updatedReplies
            )
        }
    }

    private fun updateCommentInList(commentId: Long, isLiked: Boolean, count: Int?) {
        val artist = commentPageTrack?.user
        val byArtist = currentUserId != 0L && artist?.id == currentUserId
        val change = { c: Comment ->
            c.copy(
                isLiked = isLiked,
                likesCount = count ?: c.likesCount,
                isLikedByCreator = if (byArtist) isLiked else c.isLikedByCreator,
                creatorArtworkUrl = if (byArtist) artist?.avatarUrl else c.creatorArtworkUrl,
                creatorUsername = if (byArtist) artist?.username else c.creatorUsername,
            )
        }
        commentsList.updateComment(commentId, change)
    }

    fun startReplying(comment: Comment) {
        replyingToComment = comment
        clearCommentsActionError()
    }

    fun cancelReplying() {
        replyingToComment = null
        clearCommentsActionError()
    }

    fun dismissConfirmEmailDialog() {
        showConfirmEmailDialog = false
        confirmEmailErrorMessage = null
    }

    fun clearCommentsActionError() {
        commentsActionError = null
        commentsActionErrorNeedsLogin = false
    }

    fun requestLogin() {
        showCommentsSheet = false
        showConfirmEmailDialog = false
        confirmEmailErrorMessage = null
        clearCommentsActionError()
        com.alananasss.kittytune.ui.setup.AccountLauncher.requested = true
    }

    private fun setCommentActionError(error: SoundCloudCommentError) {
        val msg = commentErrorText(error)
        commentsActionError = msg
        commentsActionErrorNeedsLogin = (error == SoundCloudCommentError.Unauthorized)
        if (error == SoundCloudCommentError.Unauthorized) {
            com.alananasss.kittytune.core.Toaster.showAction(msg, str("nav_login")) { requestLogin() }
        } else {
            com.alananasss.kittytune.core.Toaster.show(msg)
        }
        viewModelScope.launch { _uiEvent.emit(msg) }
    }

    fun promptLoginForComment(message: String = str("login_to_comment")) {
        commentsActionError = message
        commentsActionErrorNeedsLogin = true
        com.alananasss.kittytune.core.Toaster.showAction(message, str("nav_login")) { requestLogin() }
        viewModelScope.launch { _uiEvent.emit(message) }
    }

    private fun requireSignedInForCommentAction(): Boolean {
        if (!tokenManager.isGuestMode() && (currentUserId != 0L || !tokenManager.getAccessToken().isNullOrEmpty())) {
            return true
        }
        promptLoginForComment()
        return false
    }

    fun resendConfirmationEmail() {
        if (isResendingConfirmationEmail) return
        isResendingConfirmationEmail = true
        confirmEmailErrorMessage = null
        viewModelScope.launch {
            try {
                val response = api.resendEmailConfirmation()
                if (response.isSuccessful) {
                    showConfirmEmailDialog = false
                    confirmEmailErrorMessage = null
                    val sentMsg = str("confirm_primary_email_sent")
                    com.alananasss.kittytune.core.Toaster.confirm(sentMsg)
                    viewModelScope.launch { _uiEvent.emit(sentMsg) }
                } else {
                    val errMsg = str("confirm_primary_email_error")
                    confirmEmailErrorMessage = errMsg
                    com.alananasss.kittytune.core.Toaster.show(errMsg)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                val msg = if (e is java.io.IOException) {
                    str("error_comment_network")
                } else {
                    str("confirm_primary_email_error")
                }
                confirmEmailErrorMessage = msg
                com.alananasss.kittytune.core.Toaster.show(msg)
            } finally {
                isResendingConfirmationEmail = false
            }
        }
    }

    private fun commentErrorText(error: SoundCloudCommentError): String = when (error) {
        SoundCloudCommentError.Network -> str("error_comment_network")
        SoundCloudCommentError.Disabled -> str("error_comments_disabled")
        SoundCloudCommentError.NotAllowed -> str("error_comment_not_allowed")
        SoundCloudCommentError.SecurityCheck -> str("error_comment_security_check")
        SoundCloudCommentError.RateLimited -> str("error_comment_rate_limited")
        SoundCloudCommentError.TooLong -> str("error_comment_too_long")
        SoundCloudCommentError.Unauthorized -> str("error_comment_auth")
        SoundCloudCommentError.Server -> str("error_generic")
    }

    private fun classifyGraphQlCommentError(errors: List<GraphQlError>?): SoundCloudCommentError {
        val first = errors?.firstOrNull()
        val combined = listOfNotNull(first?.extensions?.code, first?.message).joinToString(" ")
        val isAuth = combined.contains("LOGIN_REQUIRED", ignoreCase = true) ||
            combined.contains("UNAUTHENTICATED", ignoreCase = true)
        return if (isAuth) SoundCloudCommentError.Unauthorized else SoundCloudCommentError.Server
    }

    fun postComment(
        body: String,
        timestamp: Long?,
        targetTrack: Track?,
        reply: Comment?,
        onSuccess: () -> Unit = {},
    ): Boolean {
        clearCommentsActionError()
        if (!requireSignedInForCommentAction()) return false
        val t = targetTrack ?: commentPageTrack ?: selectedTrackForSheet ?: trackForMenu ?: currentTrack ?: return false
        if (t.commentable == false) {
            setCommentActionError(SoundCloudCommentError.Disabled)
            return false
        }
        val normalizedBody = normalizeMobileCommentBody(body)
        if (normalizedBody.isBlank() || isPostingComment) return false
        if (reply != null && (commentPageTrack?.id != t.id || reply.user?.username.isNullOrBlank())) {
            setCommentActionError(SoundCloudCommentError.NotAllowed)
            return false
        }
        if (ensureReplyMention(normalizedBody, reply).length > MAX_SOUNDCLOUD_COMMENT_LENGTH) {
            setCommentActionError(SoundCloudCommentError.TooLong)
            return false
        }
        val request = composerRequest(t.id, t.secretToken, body, timestamp, uiCurrentTrack?.id,
            uiCurrentPosition, reply, commentsList)
        isPostingComment = true
        viewModelScope.launch {
            try {
                val wireBody = ensureReplyMention(request.body, reply)
                val wireTrackTime = resolveMobileCommentTrackTime(request.timestamp)
                val response = api.postComment(
                    trackId = request.trackId,
                    body = MobileCreateCommentRequest(body = wireBody, trackTime = wireTrackTime),
                    secretToken = request.secretToken,
                )
                val newComment = response.toDomainComment(
                    sentTrackTimeMs = wireTrackTime,
                    fallbackUser = currentUser,
                ) ?: Comment(
                    id = System.currentTimeMillis(),
                    body = wireBody,
                    createdAt = java.time.Instant.now().toString(),
                    trackTimestamp = wireTrackTime,
                    user = currentUser,
                    _likesCount = 0,
                    isLiked = false,
                    replies = emptyList(),
                )
                onSuccess()
                clearCommentsActionError()
                if (commentPageTrack?.id == request.trackId) {
                    if (isCommentsLoading) {
                        postsDuringLoad.add(newComment to request.parentId)
                    } else if (!commentsList.acceptPost(newComment, request.parentId, commentSort, commentNextHref != null)) {
                        loadComments(refresh = true, specificTrack = commentPageTrack)
                    }
                }

                val okMsg = str("success_generic")
                com.alananasss.kittytune.core.Toaster.confirm(okMsg)
                viewModelScope.launch { _uiEvent.emit(okMsg) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                val error = classifySoundCloudCommentError(e, t)
                if (error == SoundCloudCommentError.NotAllowed) {
                    confirmEmailErrorMessage = null
                    showConfirmEmailDialog = true
                } else {
                    setCommentActionError(error)
                }
            } finally {
                isPostingComment = false
            }
        }
        return true
    }

    var loadingReplies by mutableStateOf<Set<Long>>(emptySet())
        private set
    var reportedComments by mutableStateOf(playerPrefs.getReportedComments())
        private set
    val blockedUsers: Set<Long> get() = com.alananasss.kittytune.data.AccountBlocks.ids

    private fun creatorUrn(t: Track): String? =
        (t.user?.id?.takeIf { it > 0L } ?: parseSoundCloudUrnId(t.user?.urn)).takeIf { it > 0L }?.let { "soundcloud:users:$it" }

    private suspend fun commentsQuery(request: GraphQlRequest): GraphQlCommentsResponse =
        gson.fromJson(api.postGraphQl("https://graph.soundcloud.com/graphql", request), GraphQlCommentsResponse::class.java)

    private fun GraphQlApiComment.onTrack(t: Track): Comment =
        toComment(t.user?.avatarUrl ?: t.artworkUrl, t.displayArtist.ifBlank { t.user?.username ?: "" })

    internal fun rightsOver(comment: Comment): CommentRights =
        commentRights(if (tokenManager.isGuestMode()) 0L else currentUserId, comment.user?.id, commentPageTrack?.user?.id)

    fun playFromComment(positionMs: Long) {
        val t = commentPageTrack
        if (t != null && t.id != uiCurrentTrack?.id) playTrackAtPosition(t, positionMs) else seekTo(positionMs)
    }

    fun loadMoreReplies(comment: Comment) {
        val t = commentPageTrack ?: return
        val cursor = comment.repliesCursor ?: return
        if (comment.id in loadingReplies) return
        loadingReplies = loadingReplies + comment.id
        viewModelScope.launch {
            try {
                val response = commentsQuery(
                    commentRepliesRequest("soundcloud:tracks:${t.id}", comment.id, creatorUrn(t), cursor, t.secretToken),
                )
                if (commentPageTrack?.id != t.id) return@launch
                val page = response.data?.trackCommentReplies
                val rows = page?.comments
                if (rows == null) {
                    setCommentActionError(classifyGraphQlCommentError(response.errors))
                    return@launch
                }
                commentsList.updateComment(comment.id) {
                    it.withMoreReplies(rows.map { row -> row.onTrack(t) }, page.pageInfo?.nextCursor(), deletedComments)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                setCommentActionError(classifySoundCloudCommentError(e, t))
            } finally {
                loadingReplies = loadingReplies - comment.id
            }
        }
    }

    private fun loadBlockedUsers() =
        com.alananasss.kittytune.data.AccountBlocks.load(if (tokenManager.isGuestMode()) 0L else currentUserId)

    /** Runs one change to a comment on SoundCloud, then [onDone] once it is accepted. */
    private fun changeComment(comment: Comment, send: suspend () -> retrofit2.Response<Unit>, onDone: () -> Unit) {
        if (!requireSignedInForCommentAction()) return
        if (!commentWrites.add(comment.id)) return
        clearCommentsActionError()
        viewModelScope.launch {
            try {
                val response = send()
                if (!response.isSuccessful) throw retrofit2.HttpException(response)
                onDone()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                setCommentActionError(classifySoundCloudCommentError(e, commentPageTrack))
            } finally {
                commentWrites.remove(comment.id)
            }
        }
    }

    private fun dropComment(comment: Comment) {
        deletedComments.add(comment.id)
        commentsList.removeComment(comment.id)
        if (replyingToComment?.id == comment.id) cancelReplying()
    }

    fun deleteComment(comment: Comment) = changeComment(comment, { api.deleteComment(comment.id) }) {
        dropComment(comment)
        com.alananasss.kittytune.core.Toaster.confirm(str("comment_deleted"))
    }

    fun reportComment(comment: Comment) {
        val delete = rightsOver(comment).reportDeletes
        val request = com.alananasss.kittytune.data.network.ReportCommentRequest("soundcloud:comments:${comment.id}", delete)
        changeComment(comment, { api.reportComment(request) }) {
            reportedComments = reportedComments + comment.id.toString()
            playerPrefs.setReportedComments(reportedComments)
            if (delete) dropComment(comment)
            com.alananasss.kittytune.core.Toaster.confirm(str("comment_reported"))
        }
    }

    fun setCommentAuthorBlocked(comment: Comment, blocked: Boolean) {
        val author = comment.user?.id?.takeIf { it > 0L } ?: return
        if (requireSignedInForCommentAction()) com.alananasss.kittytune.data.AccountBlocks.set(author, blocked)
    }

    /** Leaves an emoji on the second being played, or at the start of a track that is not the one playing. False when signed out. */
    fun reactToTrack(emoji: String): Boolean {
        if (!requireSignedInForCommentAction()) return false
        val second = if (reactions.trackId == uiCurrentTrack?.id) currentPosition / 1000L else 0L
        reactions.add(emoji, second.coerceAtLeast(0L)) { setCommentActionError(classifySoundCloudCommentError(it, commentPageTrack)) }
        return true
    }

    fun toggleRepostReaction(repost: Repost, loaded: RepostEmoji, emoji: String) {
        if (!requireSignedInForCommentAction()) return
        repostReactions.toggle(repost, loaded, emoji) { com.alananasss.kittytune.core.Toaster.show(commentErrorText(classifySoundCloudCommentError(it, null))) }
    }

    fun removeTrackReaction(emoji: String, reaction: TrackReaction) {
        if (!requireSignedInForCommentAction()) return
        reactions.remove(emoji, reaction) { setCommentActionError(classifySoundCloudCommentError(it, commentPageTrack)) }
    }

    fun toggleCommentLike(comment: Comment) {
        if (!requireSignedInForCommentAction()) return
        val trackId = commentPageTrack?.id ?: selectedTrackForSheet?.id ?: currentTrack?.id ?: return
        if (!commentWrites.add(comment.id)) return
        clearCommentsActionError()
        val wasLiked = comment.isLiked
        val prevCount = comment.likesCount
        val newLikedState = !wasLiked
        val newCount = if (newLikedState) prevCount + 1 else (prevCount - 1).coerceAtLeast(0)
        updateCommentInList(comment.id, newLikedState, newCount)
        viewModelScope.launch {
            try {
                val parentUrn = "soundcloud:tracks:$trackId"
                val targetUrn = "soundcloud:comments:${comment.id}"
                val input = InteractionInput(parentUrn, targetUrn)
                val result = if (newLikedState) {
                    val query =
                        "mutation UpsertInteraction(" + '$' + "input: InteractionInput!) { upsertInteraction(input: " + '$' + "input) { interactionTypeUrn } }"
                    val request = GraphQlRequest("UpsertInteraction", query, GraphQlVariablesInteraction(input))
                    api.postGraphQl("https://graph.soundcloud.com/graphql", request)
                } else {
                    val query =
                        "mutation RemoveInteraction(" + '$' + "input: InteractionInput!) { removeInteraction(input: " + '$' + "input) }"
                    val request = GraphQlRequest("RemoveInteraction", query, GraphQlVariablesInteraction(input))
                    api.postGraphQl("https://graph.soundcloud.com/graphql", request)
                }
                check(result.commentLikeAccepted(newLikedState))
                confirmedLikes[comment.id] = newLikedState to newCount
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                updateCommentInList(comment.id, wasLiked, prevCount)
                setCommentActionError(classifySoundCloudCommentError(e, commentPageTrack))
            } finally {
                commentWrites.remove(comment.id)
            }
        }
    }

    fun resetAccountProfile() {
        profileJob?.cancel()
        currentUser = null
        currentUserId = 0L
        com.alananasss.kittytune.data.AccountBlocks.load(0L)
        com.alananasss.kittytune.data.together.Together.soundCloudAvatarUrl = null
        SoundCloudTelemetryTracker.updateCurrentUserId(0L)
        fetchUserProfile()
    }

    fun fetchUserProfile() {
        if (tokenManager.isGuestMode() || tokenManager.getAccessToken().isNullOrEmpty()) {
            com.alananasss.kittytune.data.together.Together.soundCloudAvatarUrl = null
            return
        }

        tokenManager.activeAccountAvatarUrl()?.let { savedAvatar ->
            if (com.alananasss.kittytune.data.together.Together.soundCloudAvatarUrl.isNullOrBlank()) {
                com.alananasss.kittytune.data.together.Together.soundCloudAvatarUrl = savedAvatar
            }
        }
        val activeId = tokenManager.activeAccountId()
        if (activeId != 0L) {
            tokenManager.accounts.value.firstOrNull { it.id == activeId }?.username?.takeIf { it.isNotBlank() }?.let {
                com.alananasss.kittytune.data.together.Together.defaultName = it
            }
        }

        val sessionToken = tokenManager.getAccessToken()
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            try {
                val me = api.getMePreferMobile()
                if (tokenManager.isGuestMode() || tokenManager.getAccessToken() != sessionToken) return@launch
                currentUserId = me.id
                loadBlockedUsers()
                currentUser = me
                tokenManager.rememberActiveAccount(me.id, me.username.orEmpty(), me.avatarUrl)
                me.username?.let { com.alananasss.kittytune.data.together.Together.defaultName = it }
                com.alananasss.kittytune.data.together.Together.soundCloudAvatarUrl = me.avatarUrl
                SoundCloudTelemetryTracker.updateCurrentUserId(me.id)
                com.alananasss.kittytune.data.RepostRepository.refreshReposts()
            } catch (_: Exception) {
            }
        }
    }

    fun startRadioFromTrack(track: Track) {
        showMenuSheet = false
        when (RadioEligibility.radioKind(track)) {
            RadioEligibility.Kind.SPOTIFY -> {
                // Spotify seeds have no SoundCloud station; use the catalog radio.
                val spotifyId = getSpotifyTrackId(track)
                if (!spotifyId.isNullOrBlank()) {
                    navigateToPlaylistId = "spotify_radio:$spotifyId"
                }
            }
            RadioEligibility.Kind.TIDAL -> {
                val tidalId = com.alananasss.kittytune.data.tidal.TidalSearchRepository.extractTrackId(track)
                if (!tidalId.isNullOrBlank()) {
                    navigateToPlaylistId = "tidal_radio:$tidalId"
                }
            }
            RadioEligibility.Kind.DEEZER -> {
                val artistId = deezerArtistId(track)
                if (!artistId.isNullOrBlank()) {
                    navigateToPlaylistId = "deezer_radio:$artistId"
                }
            }
            RadioEligibility.Kind.QOBUZ -> {
                val trackId = qobuzTrackId(track)
                if (!trackId.isNullOrBlank()) {
                    navigateToPlaylistId = "qobuz_radio:$trackId"
                }
            }
            RadioEligibility.Kind.YOUTUBE -> startYoutubeRadio(track)
            RadioEligibility.Kind.SOUND_CLOUD -> {
                navigateToPlaylistId = "station:${track.id}"
            }
            RadioEligibility.Kind.NONE -> return
        }
    }

    /** The Deezer artist a track belongs to: the radio is built around them. */
    private fun deezerArtistId(track: Track): String? {
        track.user?.urn?.removePrefix("deezer:artist:")?.trim()
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { return it }
        val id = track.user?.id ?: 0L
        return if (id > 0L) id.toString() else null
    }

    /** The Qobuz id of a track, from its permalink or its share link. */
    private fun qobuzTrackId(track: Track): String? {
        track.permalink?.removePrefix("qobuz:track:")?.trim()
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { return it }
        val candidate = track.permalinkUrl?.substringAfterLast('/')?.substringBefore('?')?.trim().orEmpty()
        return candidate.takeIf { it.isNotBlank() }
    }

    fun startYoutubeRadio(track: Track) {
        showMenuSheet = false
        track.permalinkUrl?.let {
            navigateToPlaylistId = "yt_radio:${URLEncoder.encode(it, "UTF-8")}"
        }
    }

    fun playPlaylist(
        tracks: List<Track>,
        startIndex: Int = 0,
        context: PlaybackContext? = null,
        maintainPlayerState: Boolean = false,
        /** False for a stream whose order is the point, like My Wave: shuffle mode leaves it as it is. */
        respectShuffle: Boolean = true,
        autoPlay: Boolean = true,
        startAtPositionMs: Long? = null,
    ) {
        if (tracks.isEmpty()) return
        // Apply the current master's content filter before sending a remote queue as well.
        val cleanTracks = BlockManager.filterBlocked(tracks).map { it.copy() }
        if (cleanTracks.isEmpty()) return
        val effectiveStartIndex = filteredQueueIndex(tracks, startIndex) { !BlockManager.isBlocked(it) }
            .takeIf { it != -1 } ?: (if (startIndex in cleanTracks.indices) startIndex else 0)
        if (!applyingConnectCommand && !applyingTogether && autoPlay && ConnectManager.selectedDevice.value != null) {
            val state = PlaybackSnapshot(SyncLog.deviceId, System.currentTimeMillis(), cleanTracks,
                effectiveStartIndex, startAtPositionMs ?: pendingSeekPosition ?: 0L, true, false, uiRepeatMode.name)
            ConnectManager.command(ConnectManager.selectedDevice.value!!, "transfer", state = state)
            pendingSeekPosition = null
            return
        }

        // Playing something of one's own leaves the shared playlist when following someone else;
        // when we are hosting a live session, keep broadcasting the newly selected track/queue.
        val activeTogetherCode = com.alananasss.kittytune.data.together.Together.active.value
        val isHostingTogether = activeTogetherCode != null &&
            com.alananasss.kittytune.data.together.Together.isHostOf(activeTogetherCode)
        if (!applyingTogether && !isHostingTogether && context?.navigationId?.startsWith(TOGETHER_NAV_PREFIX) != true) {
            com.alananasss.kittytune.data.together.Together.stopListening()
        }
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        if (!maintainPlayerState) {
            isPlayerExpanded = false
        }
        SoundCloudTelemetryTracker.onQueueReset()
        notePicked(null)
        archiveQueueIfNeeded(cleanTracks)
        playedTrackIds = emptySet()
        _originalQueue.clear(); _originalQueue.addAll(cleanTracks)
        _queue.clear()
        this.currentContext = context
        MusicManager.updateContext(context)

        val isHistoryContext = context?.navigationId == "history" || context?.navigationId?.startsWith("history") == true

        if (shuffleEnabled && respectShuffle) {
            val clickedTrack = cleanTracks[effectiveStartIndex]
            val rest =
                cleanTracks.filterIndexed { index, _ -> index != effectiveStartIndex }.shuffled()
            _queue.add(clickedTrack)
            _queue.addAll(rest)
            // Always record the track in history when the user explicitly plays it. The previous
            // gate `(context == null || isHistoryContext)` prevented tracks from being recorded
            // when played from any context (search, playlist, album) — only the context itself
            // was recorded (line ~3956), leaving the "Listening History" tab empty. Station/yt_radio
            // exclusion is already handled inside playTrackAtIndex (line ~4085).
            playTrackAtIndex(0, addToHistory = true, autoPlay = autoPlay, startAtPositionMs = startAtPositionMs)
        } else {
            _queue.addAll(cleanTracks)
            playTrackAtIndex(effectiveStartIndex, addToHistory = true, autoPlay = autoPlay, startAtPositionMs = startAtPositionMs)
        }

        updateQueueState(); saveStateAsync(saveQueue = true)

        if (context != null && !isHistoryContext) {
            val isStation =
                context.navigationId.contains("station") || context.navigationId.contains("yt_radio")
            val isProfile = context.navigationId.contains("profile")
            val idLong = when (context.navigationId) {
                "likes" -> -1L
                "downloads" -> -2L
                else -> context.navigationId.substringAfter(":").toLongOrNull() ?: 0L
            }
            val cleanTitle = when {
                context.displayText.contains("•") -> context.displayText.substringAfter("•").trim()
                context.displayText.contains("•") -> context.displayText.substringAfter("•").trim()
                else -> context.displayText.trim()
            }

            val playlistCreator = if (context.artistName != null) User(
                0,
                context.artistName,
                null,
                verified = context.isVerified
            ) else null
            val safePermalink =
                if (context.navigationId.startsWith("yt_radio:")) context.navigationId else null
            val safeArtworkUrl = if (idLong == -1L || context.navigationId == "likes" || idLong == -2L || context.navigationId == "downloads") null else context.imageUrl
            val historyPlaylist = Playlist(
                id = idLong,
                title = cleanTitle,
                artworkUrl = safeArtworkUrl,
                calculatedArtworkUrl = null,
                trackCount = cleanTracks.size,
                user = playlistCreator,
                tracks = null,
                permalinkUrl = safePermalink
            )
            HistoryRepository.addToHistory(historyPlaylist, isStation, isProfile)
        }
    }

    /**
     * A collection's Shuffle button. It turns shuffle mode on rather than handing over a pre-shuffled copy:
     * with the copy, the original order was lost and shuffle stayed off, so the next tap on a track of the
     * same list played straight down from it instead of jumping in ahead of a shuffled queue (issue #66).
     */
    fun playPlaylistShuffled(tracks: List<Track>, context: PlaybackContext? = null) {
        if (tracks.isEmpty()) return
        val selected = ConnectManager.selectedDevice.value
        if (!applyingConnectCommand && !applyingTogether && selected != null) {
            val playable = BlockManager.filterBlocked(tracks).filterNot { it.source == "local" }
            if (playable.isEmpty()) return
            val seed = kotlin.random.Random.nextLong()
            val remoteOrder = remoteShuffleIndices(playable.size, seed).map(playable::get)
            ConnectManager.command(selected, "transfer", value = seed, value2 = playable.size.toLong(), state = PlaybackSnapshot(
                SyncLog.deviceId, System.currentTimeMillis(), remoteOrder, 0, 0L, true, true, uiRepeatMode.name,
            ))
            return
        }
        if (!shuffleEnabled) {
            shuffleEnabled = true
            mprisService?.updateShuffle(true)
        }
        playPlaylist(tracks, startIndex = tracks.indices.random(), context = context)
    }

    private fun areTrackListsEquivalent(list1: List<Track>, list2: List<Track>): Boolean {
        if (list1.size != list2.size) return false
        for (i in list1.indices) {
            if (list1[i].id != list2[i].id) return false
        }
        return true
    }

    private fun archiveQueueIfNeeded(incomingTracks: List<Track>) {
        if (!playerPrefs.getQueueAutoArchiveEnabled()) return
        val currentTracks = if (_queue.isNotEmpty()) _queue.toList() else _originalQueue.toList()
        if (currentTracks.isNotEmpty() && !areTrackListsEquivalent(currentTracks, incomingTracks)) {
            if (currentTracks.size >= 2 || currentContext != null) {
                com.alananasss.kittytune.data.QueueHistoryRepository.saveQueue(
                    queue = currentTracks,
                    currentIndex = currentQueueIndex,
                    currentPositionMs = currentPosition,
                    context = currentContext
                ) { savedId ->
                    triggerQueueArchivedUndoBar(savedId)
                }
            }
        }
    }

    fun restoreQueueFromHistory(historyId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val entry = com.alananasss.kittytune.data.QueueHistoryRepository.getQueueById(historyId) ?: return@launch
            val tracks = com.alananasss.kittytune.data.QueueHistoryRepository.deserializeTracks(entry.tracksJson)
            val cleanTracks = com.alananasss.kittytune.data.BlockManager.filterBlocked(tracks)
            if (cleanTracks.isEmpty()) return@launch
            val context = com.alananasss.kittytune.data.QueueHistoryRepository.deserializeContext(entry.contextJson)
            val (targetIndex, targetPosition) = historyPlaybackTarget(tracks, entry.currentIndex, entry.currentPositionMs) {
                !BlockManager.isBlocked(it)
            } ?: return@launch

            withContext(Dispatchers.Main) {
                val currentTracks = if (_queue.isNotEmpty()) _queue.toList() else _originalQueue.toList()
                if (currentTracks.isNotEmpty() && !areTrackListsEquivalent(currentTracks, cleanTracks)) {
                    if (currentTracks.size >= 2 || currentContext != null) {
                        com.alananasss.kittytune.data.QueueHistoryRepository.saveQueue(
                            queue = currentTracks,
                            currentIndex = currentQueueIndex,
                            currentPositionMs = currentPosition,
                            context = currentContext
                        )
                    }
                }

                SoundCloudTelemetryTracker.onQueueReset()
                notePicked(null)
                _originalQueue.clear()
                _originalQueue.addAll(cleanTracks)
                _queue.clear()
                _queue.addAll(cleanTracks)
                playedTrackIds = emptySet()
                currentContext = context
                MusicManager.updateContext(context)

                playTrackAtIndex(targetIndex, addToHistory = false, autoPlay = true, startAtPositionMs = targetPosition)
                updateQueueState()
                saveStateAsync(saveQueue = true)
                showQueueHistoryDialog = false
            }
        }
    }

    fun saveCurrentQueueToHistory(customTitle: String? = null) {
        val tracks = if (_queue.isNotEmpty()) _queue.toList() else _originalQueue.toList()
        if (tracks.isEmpty()) return
        com.alananasss.kittytune.data.QueueHistoryRepository.saveQueue(
            queue = tracks,
            currentIndex = currentQueueIndex,
            currentPositionMs = currentPosition,
            context = currentContext,
            customTitle = customTitle
        )
    }

    fun playTrackAtPosition(track: Track, position: Long) {
        pendingSeekPosition = position; playPlaylist(listOf(track), 0); showCommentsSheet = false; isPlayerExpanded =
            true
    }

    fun skipToQueueItem(index: Int) {
        if (routeRemote("queue", index.toLong())) return
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        val keepsUpcoming = isQueuePreserveUpcomingEnabled
        if (keepsUpcoming && index > currentQueueIndex && currentQueueIndex >= 0 && index < _queue.size) {
            val targetIndex = currentQueueIndex + 1
            moveQueueItem(index, targetIndex)
            playTrackAtIndex(targetIndex, addToHistory = false)
        } else {
            playTrackAtIndex(index, addToHistory = false)
        }
    }

    /** Selects a swallowed cover in the existing queue. The game can restore its playlist if needed. */
    internal fun playTrackInQueue(track: Track, startAtPositionMs: Long): Boolean {
        if (!applyingConnectCommand && !applyingTogether && ConnectManager.selectedDevice.value != null) return false
        val key = track.playbackKey()
        val index = _queue.indexOfFirst { it.playbackKey() == key }
        if (index < 0 || com.alananasss.kittytune.data.BlockManager.isBlocked(_queue[index])) return false
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        playTrackAtIndex(index, startAtPositionMs = startAtPositionMs)
        return true
    }

    private fun playTrackAtIndex(
        index: Int,
        addToHistory: Boolean = true,
        isCrossfade: Boolean = false,
        autoPlay: Boolean = true,
        startAtPositionMs: Long? = null,
    ) {
        if (index < 0 || index >= _queue.size) {
            MusicManager.cancelCrossfade()
            currentContext = null; return
        }
        radioOwner.invalidate()
        val candidate = _queue[index]
        if (com.alananasss.kittytune.data.BlockManager.isBlocked(candidate)) {
            _queue.removeAt(index)
            _originalQueue.removeAll { it.id == candidate.id }
            queueState = _queue.toList()
            playTrackAtIndex(index, addToHistory, isCrossfade, autoPlay, startAtPositionMs)
            return
        }
        if (startAtPositionMs != null) pendingSeekPosition = null
        val startPosition = startAtPositionMs ?: 0L
        preloadJob?.cancel()
        prebufferJob?.cancel()
        playJob?.cancel()
        playbackFailureJob?.cancel()
        progressUpdateJob?.cancel()
        currentQueueIndex = index
        val trackToPlay = _queue[index]
        consecutivePlayerErrors = 0
        skippedFailuresInARow = 0
        failedPlaybackKey = null

        val canCrossfade = isCrossfade && autoPlay && startPosition == 0L && player.isPlaying && player.isReadyForPlayback &&
            player.crossfadePlayback.value == null && MusicManager.isPrebuffered(trackToPlay)
        playWhenReady = autoPlay
        MusicManager.playWhenReadyRequested = autoPlay
        MusicManager.isLoadingTrack = true
        if (!canCrossfade) {
            MusicManager.stop()
            isPlaying = false
        }

        isLoading = true; duration = trackToPlay.effectiveFullDurationMs ?: trackToPlay.durationMs ?: 0L; currentPosition = startPosition
        beginListenSession(trackToPlay, startPosition)
        // Alongside the session rather than anywhere else, so "played" means the same to the queue as
        // it does to the statistics.
        playedTrackIds = playedTrackIds + trackToPlay.id
        // Loaded before the stream is handed to the engine, so a trim that moves the starting point can be
        // applied as a start position rather than as a jump the listener hears (issue #33).
        loadTrimFor(trackToPlay.id)
        hasPushedRecentlyPlayed = false
        currentTrack = trackToPlay; MusicManager.currentTrack = trackToPlay
        currentStreamSource = trackToPlay.source

        playRobustly(index, autoPlay = autoPlay, startPosition = startPosition, isCrossfade = canCrossfade)
        refillWaveIfLow()
        keepAutoplayAhead()
        togetherNextOffset = 0
        com.alananasss.kittytune.data.together.Together.onHostPlaybackChanged()

        // A paused prepare emits no engine state change, so nothing else would announce
        // the new track: push it here. Delta-suppressed when nothing actually changed.
        updateMprisMedia()

        trackInitJob?.cancel()
        trackInitJob = viewModelScope.launch {
            val selectedKey = trackToPlay.playbackKey()
            var finalTrack = trackToPlay
            val (isDownloaded, artwork) = withContext(Dispatchers.IO) {
                val saved = findLocalTrack(trackToPlay)
                (saved?.localAudioPath?.isNotEmpty() == true) to saved?.savedArtworkUri()
            }
            if (!isDownloaded && selectedKey.source == "soundcloud" && trackToPlay.id > 0 &&
                (trackToPlay.user?.id == 0L || trackToPlay.media == null || trackToPlay.playbackCount == 0)
            ) {
                try {
                    val fetched = api.fetchTrackByIdMobile(trackToPlay.id, trackToPlay.secretToken)
                    if (fetched != null) {
                        finalTrack = fetched
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            } else if ((finalTrack.source == "spotify" || finalTrack.user?.urn?.startsWith("spotify") == true) && finalTrack.user != null) {
                // Spotify catalog tracks: backfill the synthetic user with the
                // primary artist's identity so the profile is clickable and
                // correctly badged from the player.
                val firstArtist = finalTrack.artists?.firstOrNull()
                if (firstArtist != null && firstArtist.id.isNotBlank()) {
                    val updatedUser = finalTrack.user!!.copy(
                        verified = firstArtist.verified || finalTrack.user!!.verified,
                        avatarUrl = firstArtist.avatarUrl ?: finalTrack.user!!.avatarUrl,
                        urn = "spotify:artist:${firstArtist.id}",
                        permalink = firstArtist.id
                    )
                    finalTrack = finalTrack.copy(user = updatedUser)
                }
            }
            val playingIndex = currentQueueIndex
            if (!isActive || _queue.getOrNull(playingIndex) !== trackToPlay || currentTrack?.playbackKey() != selectedKey) return@launch
            val metadataChanged = finalTrack !== trackToPlay
            if (finalTrack.localArtworkUri != artwork) finalTrack = finalTrack.copy(localArtworkUri = artwork)
            if (finalTrack !== trackToPlay) {
                val originalIndex = matchingQueueIndex(_queue, playingIndex, _originalQueue)
                _queue[playingIndex] = finalTrack
                if (originalIndex >= 0) _originalQueue[originalIndex] = finalTrack
                updateQueueState()
            }
            currentTrack = finalTrack
            MusicManager.currentTrack = finalTrack
            val effectiveDuration = finalTrack.effectiveFullDurationMs ?: finalTrack.durationMs ?: 0L
            if (effectiveDuration > 0L && (duration == 0L || duration < effectiveDuration)) {
                duration = effectiveDuration
            }
            isLiked = LikeRepository.isTrackLiked(finalTrack.id)
            loadLyrics(finalTrack)
            loadSocialProof(finalTrack)
            saveStateAsync(saveQueue = metadataChanged)
            // Hydration backfills title/artwork the queue entry lacked: re-announce it.
            updateMprisMedia()
            checkAndTriggerKaraokeSeparation(finalTrack)

            SoundCloudTelemetryTracker.onTrackStarted(
                track = finalTrack,
                context = currentContext,
                isManual = true,
                startPositionMs = if (isCrossfade) currentPosition else startPosition,
                positionInContext = if (shuffleEnabled) null else index,
                isPreview = isTrailerActive
            )

            if (addToHistory && currentContext?.navigationId?.startsWith("station:") != true && currentContext?.navigationId?.startsWith(
                    "yt_radio:"
                ) != true
            ) {
                HistoryRepository.addToHistory(finalTrack)
            }
        }
    }

    fun playNext(manual: Boolean = true, isCrossfade: Boolean = playerPrefs.getCrossfadeEnabled(), ignoreRepeatOne: Boolean = false, autoPlay: Boolean = true) {
        // While lyrics are being timed the song stops at its end instead of handing over (tester's list, 29).
        if (!manual && lyricsEditorHold) {
            MusicManager.player.isCrossfadingOut = false
            MusicManager.player.pause()
            return
        }
        if (manual && routeRemote("next")) return
        if (radioOwner.busy) return
        if (manual) {
            SyncPlayback.claimLocal()
            sessionSuperseded = true
        }
        SoundCloudTelemetryTracker.setNextTrigger(manual)

        if (manual && !applyingTogether && com.alananasss.kittytune.data.together.Together.active.value != null) {
            com.alananasss.kittytune.data.together.Together.control(com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_NEXT, currentPosition)
        }
        if (manual) {
            currentTrack?.let { track ->
                // The pet notices; a favourite skipped this early may get a "go back?" from it.
                com.alananasss.kittytune.ui.pet.PetEvents.emit(
                    com.alananasss.kittytune.ui.pet.PetEvent.Skip(track.id, currentPosition, isLiked)
                )
                flushListenSession("SKIP_NEXT")
            }
            noteWaveSkip()
        } else if (isMyWaveActive) {
            currentTrack?.let {
                com.alananasss.kittytune.data.wave.WaveFeedback.onCompleted(it)
                // Heard again on repeat says more than heard to the end.
                waveEvent(it, if (!ignoreRepeatOne && repeatMode == RepeatMode.ONE) com.alananasss.kittytune.data.wave.WaveTaste.Event.REPEATED else com.alananasss.kittytune.data.wave.WaveTaste.Event.COMPLETED)
            }
        }

        if (!manual && !ignoreRepeatOne && repeatMode == RepeatMode.ONE) {
            flushListenSession("REPEAT_ONE_LOOP")
            playTrackAtIndex(currentQueueIndex, addToHistory = false, isCrossfade = isCrossfade)
            return
        }

        if (!manual && !playerPrefs.getContinuousPlaybackEnabled()) {
            MusicManager.cancelCrossfade()
            MusicManager.player.pause()
            MusicManager.player.seekTo(0)
            currentPosition = 0L
            updateMprisMedia()
            saveStateAsync()
            return
        }


        val blend = isCrossfade && !(manual && isMixPendingOrPlaying())
        val nextIndex = currentQueueIndex + 1

        if (nextIndex < _queue.size) {
            playTrackAtIndex(nextIndex, addToHistory = false, isCrossfade = blend, autoPlay = autoPlay)
        } else {
            if (repeatMode == RepeatMode.ALL) {
                playTrackAtIndex(0, addToHistory = false, isCrossfade = blend, autoPlay = autoPlay)
            } else {
                val autoPlayEnabled = playerPrefs.getAutoplayEnabled()
                val radioKind = RadioEligibility.radioKind(currentTrack)
                if (RadioEligibility.mayAutoplay(autoPlayEnabled, radioKind)) {
                    val ticket = radioOwner.begin()
                    val seed = currentTrack
                    fun stillCurrent() = radioOwner.owns(ticket) && currentTrack === seed &&
                        ConnectManager.selectedDevice.value == null
                    viewModelScope.launch {
                        try {
                            if (!stillCurrent()) return@launch
                            when (radioKind) {
                                RadioEligibility.Kind.SPOTIFY -> fetchAndQueueSpotifyRadio(::stillCurrent)
                                RadioEligibility.Kind.TIDAL -> fetchAndQueueTidalRadio(::stillCurrent)
                                RadioEligibility.Kind.DEEZER -> fetchAndQueueDeezerRadio(::stillCurrent)
                                RadioEligibility.Kind.QOBUZ -> fetchAndQueueQobuzRadio(::stillCurrent)
                                RadioEligibility.Kind.YOUTUBE -> fetchAndPlayYoutubeRadio(::stillCurrent)
                                RadioEligibility.Kind.SOUND_CLOUD -> fetchAndQueueRadio(::stillCurrent)
                                RadioEligibility.Kind.NONE -> Unit
                            }

                            if (!stillCurrent()) return@launch
                            val newNextIndex = currentQueueIndex + 1
                            if (newNextIndex < _queue.size) {
                                playTrackAtIndex(newNextIndex, addToHistory = false, isCrossfade = blend, autoPlay = autoPlay)
                            } else {
                                MusicManager.cancelCrossfade()
                                MusicManager.player.pause()
                                MusicManager.player.seekTo(0)
                                currentPosition = 0L
                                updateMprisMedia()
                                saveStateAsync()
                            }
                        } finally {
                            radioOwner.finish(ticket)
                        }
                    }
                } else {
                    MusicManager.cancelCrossfade()
                    MusicManager.player.pause()
                    MusicManager.player.seekTo(0)
                    currentPosition = 0L
                    updateMprisMedia()
                }
            }
        }
    }

    private fun isMixPendingOrPlaying() = MusicManager.isCrossfadingOut || mixBeatsLeft.value != null

    private suspend fun fetchAndPlayYoutubeRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        try {
            val videoId = AutoplayStation.youtubeVideoId(lastTrack.permalinkUrl) ?: return
            val radioUrl = "https://www.youtube.com/watch?v=$videoId&list=RD$videoId"

            val youtubeService = ServiceList.YouTube
            val extractor = youtubeService.getPlaylistExtractor(radioUrl)

            withContext(Dispatchers.IO) {
                extractor.fetchPage()
            }

            val streamItems = extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
            val radioTracks = streamItems.map {
                Track(
                    id = kotlin.math.abs(it.url.hashCode().toLong()),
                    title = it.name,
                    user = User(
                        id = it.uploaderUrl?.hashCode()?.toLong() ?: 0L,
                        username = it.uploaderName,
                        avatarUrl = it.uploaderAvatars.firstOrNull()?.url
                    ),
                    artworkUrl = it.thumbnails.firstOrNull()?.url,
                    durationMs = it.duration * 1000,
                    permalinkUrl = it.url,
                    source = if (lastTrack.source == "youtube_music") "youtube_music" else "youtube"
                )
            }

            if (!stillCurrent()) return
            if (radioTracks.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    if (!stillCurrent()) return@withContext
                    val encodedUrl = if (lastTrack.permalinkUrl != null) URLEncoder.encode(lastTrack.permalinkUrl, "UTF-8") else ""
                    val ctx = PlaybackContext(
                        displayText = "YouTube Mix • ${lastTrack.title}",
                        navigationId = "yt_radio:$encodedUrl",
                        imageUrl = lastTrack.fullResArtwork,
                        artistName = lastTrack.user?.username,
                        isVerified = false
                    )
                    currentContext = ctx
                    MusicManager.updateContext(ctx)
                    saveStateAsync(saveQueue = false)

                    val historyPlaylist = Playlist(
                        id = kotlin.math.abs((lastTrack.permalinkUrl ?: lastTrack.title ?: "").hashCode().toLong()),
                        title = "YouTube Mix • ${lastTrack.title}",
                        artworkUrl = lastTrack.fullResArtwork,
                        calculatedArtworkUrl = null,
                        trackCount = 0,
                        user = lastTrack.user,
                        tracks = null,
                        permalinkUrl = "yt_radio:$encodedUrl"
                    )
                    HistoryRepository.addToHistory(historyPlaylist, isStation = true)
                }

                val newTracks = com.alananasss.kittytune.data.BlockManager.filterBlocked(
                    radioTracks.filter { track -> _queue.none { it.id == track.id } },
                )

                _queue.addAll(newTracks)
                _originalQueue.addAll(newTracks)
                updateQueueState()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** The songs autoplay put in the queue, as opposed to those the listener picked. Kept with the saved queue. */
    private val autoplayAddedIds by lazy { LinkedHashSet(playerPrefs.getAutoplayAddedIds()) }
    private var autoplayAheadJob: Job? = null

    /** Autoplay as the queue shows it: whether it is on, what it added, and whether it is looking for more. */
    var autoplayEnabled by mutableStateOf(playerPrefs.getAutoplayEnabled())
        private set
    var autoplaySongIds by mutableStateOf(playerPrefs.getAutoplayAddedIds())
        private set
    var isAutoplaySearching by mutableStateOf(false)
        private set

    /**
     * Whether autoplay has a say in this queue. Another device's queue does not tell what was added to it, a repeated
     * queue never ends, and a mix or a listening party goes on by itself.
     */
    val showsAutoplaySection: Boolean
        get() = !isRemotePlayback && repeatMode != RepeatMode.ALL && !isYourMixActive &&
            com.alananasss.kittytune.data.together.Together.active.value == null

    /** The setting can be changed on screens that do not go through the player. */
    fun refreshAutoplaySetting() { autoplayEnabled = playerPrefs.getAutoplayEnabled() }

    private fun autoplayAddedChanged() {
        playerPrefs.setAutoplayAddedIds(autoplayAddedIds)
        autoplaySongIds = autoplayAddedIds.toSet()
    }

    /** The station the playing song comes from when autoplay added it: it is no part of the playlist before it. */
    private fun autoplayContext(): PlaybackContext? {
        val playing = currentTrack?.takeUnless { isRemotePlayback || isYourMixActive } ?: return null
        val from = AutoplayStation.followedFrom(_queue, playing.id, autoplayAddedIds) ?: return null
        return PlaybackContext(str("context_station", from.title ?: ""), "station:${from.id}", from.fullResArtwork)
    }

    private fun noteAutoplayAdded(tracks: List<Track>) {
        if (autoplayAddedIds.addAll(tracks.map { it.id })) autoplayAddedChanged()
    }

    /** [tracks] were picked by the listener, or with null the whole queue is a new one. */
    private fun notePicked(tracks: List<Track>?) {
        val changed = if (tracks == null) autoplayAddedIds.isNotEmpty().also { autoplayAddedIds.clear() }
        else autoplayAddedIds.removeAll(tracks.mapTo(HashSet()) { it.id })
        if (changed) autoplayAddedChanged()
    }

    private suspend fun autoplaySongs(): List<Track> = AutoplayStation.fetch(
        _queue.toList(), autoplayAddedIds.toSet(),
        station = { seed ->
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.trackStationUrn(seed.id))
                .playlist.tracks.orEmpty()
        },
        related = { seed -> api.getRelatedTracks(seed.id, limit = 30).collection },
    )

    /**
     * Keeps [AutoplayStation.AHEAD] songs after the one playing, so what comes next is in sight before the queue runs
     * out. Not while the whole queue repeats: it ends where the listener ended it. Queues of another service's songs
     * are only continued once they end.
     */
    private fun keepAutoplayAhead() {
        stopAutoplaySearch()
        if (!playerPrefs.getAutoplayEnabled() || !playerPrefs.getAutoplayAheadEnabled() || repeatMode == RepeatMode.ALL) return
        if (isYourMixActive || com.alananasss.kittytune.data.together.Together.active.value != null) return
        if (_queue.size - currentQueueIndex - 1 >= AutoplayStation.AHEAD) return
        val lastPicked = _queue.lastOrNull { it.id !in autoplayAddedIds } ?: _queue.lastOrNull()
        if (RadioEligibility.radioKind(lastPicked) != RadioEligibility.Kind.SOUND_CLOUD) return
        val playing = _queue.getOrNull(currentQueueIndex)?.id
        isAutoplaySearching = true
        val search = viewModelScope.launch {
            // Someone skipping through the queue asks for nothing until they settle on a song.
            delay(AUTOPLAY_AHEAD_DELAY_MS)
            val known = _queue.mapTo(HashSet()) { it.id }
            val found = com.alananasss.kittytune.data.BlockManager.filterBlocked(autoplaySongs())
                .filter { it.id !in known && !it.title.isNullOrBlank() }
            if (_queue.getOrNull(currentQueueIndex)?.id != playing || repeatMode == RepeatMode.ALL) return@launch
            val queued = _queue.mapTo(HashSet()) { it.id }
            val room = AutoplayStation.AHEAD_REFILL - (_queue.size - currentQueueIndex - 1)
            val songs = found.filter { it.id !in queued }.take(room.coerceAtLeast(0))
            if (songs.isEmpty()) return@launch
            noteAutoplayAdded(songs)
            _queue.addAll(songs)
            _originalQueue.addAll(songs)
            updateQueueState()
            refreshPreloadedNext()
            saveStateAsync(saveQueue = true)
        }
        autoplayAheadJob = search
        search.invokeOnCompletion { viewModelScope.launch { if (autoplayAheadJob === search) isAutoplaySearching = false } }
    }

    private fun stopAutoplaySearch() {
        autoplayAheadJob?.cancel()
        autoplayAheadJob = null
        isAutoplaySearching = false
    }

    /** Takes out the songs autoplay put after the one playing. */
    private fun dropAutoplayAhead(): Boolean {
        stopAutoplaySearch()
        val upcoming = _queue.drop(currentQueueIndex + 1).filter { it.id in autoplayAddedIds }.mapTo(HashSet()) { it.id }
        if (upcoming.isEmpty()) return false
        val kept = _queue.filterIndexed { i, track -> i <= currentQueueIndex || track.id !in upcoming }
        val heard = kept.mapTo(HashSet()) { it.id }
        _queue.clear(); _queue.addAll(kept)
        _originalQueue.removeAll { it.id in upcoming && it.id !in heard }
        autoplayAddedIds -= upcoming - heard
        autoplayAddedChanged()
        updateQueueState()
        refreshPreloadedNext()
        saveStateAsync(saveQueue = true)
        return true
    }

    /** The whole queue repeating is the listener's songs over and over, without what autoplay had added after them. */
    private fun repeatChanged() {
        if (repeatMode == RepeatMode.ALL) dropAutoplayAhead() else keepAutoplayAhead()
    }

    fun setAutoplay(enabled: Boolean) {
        playerPrefs.setAutoplayEnabled(enabled)
        autoplayEnabled = enabled
        if (enabled) keepAutoplayAhead() else dropAutoplayAhead()
    }

    fun setAutoplayAhead(enabled: Boolean) {
        playerPrefs.setAutoplayAheadEnabled(enabled)
        if (enabled) keepAutoplayAhead() else dropAutoplayAhead()
    }

    private suspend fun fetchAndQueueRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        if (!RadioEligibility.canStartRadio(lastTrack)) return
        try {
            val partialTracks = autoplaySongs()
            if (!stillCurrent()) return
            if (partialTracks.isNotEmpty()) {
                if (!stillCurrent() || currentTrack !== lastTrack) return
                val seen = _queue.mapTo(HashSet()) { it.id }
                val newTracks = partialTracks.filter { seen.add(it.id) }
                if (newTracks.isNotEmpty()) {
                    val missingIds = newTracks.filter { it.title.isNullOrBlank() || it.user == null }.map { it.id }.distinct()
                    val hydratedMap = if (missingIds.isNotEmpty()) {
                        com.alananasss.kittytune.data.trackBatches(missingIds) { ids ->
                            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                .fetchTracksByIds(api, ids.split(",").map(String::toLong))
                        }
                    } else emptyMap()
                    if (!stillCurrent() || currentTrack !== lastTrack) return
                    val queued = _queue.mapTo(HashSet()) { it.id }
                    val orderedFullTracks = com.alananasss.kittytune.data.BlockManager.filterBlocked(
                        newTracks
                            .filterNot { it.id in queued }
                            .mapNotNull { hydratedMap[it.id] ?: it.takeIf { t -> !t.title.isNullOrBlank() } },
                    )
                    noteAutoplayAdded(orderedFullTracks)
                    _queue.addAll(orderedFullTracks); _originalQueue.addAll(orderedFullTracks); updateQueueState()
                }
                if (currentContext == null) {
                    val stationTitle = str("context_station", lastTrack.title ?: "")
                    val ctx = PlaybackContext(
                        stationTitle,
                        "station:${lastTrack.id}",
                        lastTrack.fullResArtwork
                    )
                    currentContext = ctx
                    MusicManager.updateContext(ctx)

                    val historyPlaylist = Playlist(
                        id = lastTrack.id,
                        title = stationTitle,
                        artworkUrl = lastTrack.fullResArtwork,
                        calculatedArtworkUrl = null,
                        trackCount = 0,
                        user = lastTrack.user,
                        tracks = null,
                        permalinkUrl = "station:${lastTrack.id}"
                    )
                    HistoryRepository.addToHistory(historyPlaylist, isStation = true)
                }
            }
        } catch (_: Exception) {
        }
    }

    /**
     * End-of-queue autoplay for Spotify catalog tracks: resolve the Spotify
     * radio playlist for the seed, append its tracks (skipping the seed) and
     * register the station context so it lands in history like other radios.
     */
    private suspend fun fetchAndQueueSpotifyRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        try {
            val spotifyId = getSpotifyTrackId(lastTrack) ?: return

            val radioPlaylist =
                com.alananasss.kittytune.data.spotify.SpotifyRepository.getRadio(spotifyId, isArtist = false)
            val rawTracks = radioPlaylist?.tracks
                ?: com.alananasss.kittytune.data.spotify.SpotifyRepository.getRadioTracks(spotifyId)

            if (!stillCurrent()) return
            val tracksToAdd = com.alananasss.kittytune.data.BlockManager.filterBlocked(
                rawTracks.drop(1).map { it.toTrack() },
            ).filter { track -> _queue.none { it.id == track.id } }

            if (tracksToAdd.isNotEmpty()) {
                _queue.addAll(tracksToAdd)
                _originalQueue.addAll(tracksToAdd)
                updateQueueState()
            }
            if (currentContext == null) {
                val ctx = PlaybackContext(
                    displayText = str("context_station", lastTrack.title ?: ""),
                    navigationId = "spotify_radio:$spotifyId",
                    imageUrl = lastTrack.fullResArtwork,
                    artistName = lastTrack.user?.username,
                    isVerified = lastTrack.user?.verified == true
                )
                currentContext = ctx
                MusicManager.updateContext(ctx)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * End-of-queue autoplay for TIDAL catalogue tracks: ask TIDAL for the radio
     * around the seed, append its tracks (skipping the seed itself) and register
     * the station context so it lands in history like the other radios.
     */
    private suspend fun fetchAndQueueTidalRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        val tidalId = com.alananasss.kittytune.data.tidal.TidalSearchRepository.extractTrackId(lastTrack) ?: return
        try {
            val radioTracks = com.alananasss.kittytune.data.tidal.TidalSearchRepository.getRadio(tidalId)

            if (!stillCurrent()) return
            val tracksToAdd = radioTracks
                .filter { it.id != lastTrack.id }
                .distinctBy { it.id }
                .filter { track -> _queue.none { it.id == track.id } }
                .filter { !com.alananasss.kittytune.data.BlockManager.isBlocked(it) }

            if (tracksToAdd.isNotEmpty()) {
                _queue.addAll(tracksToAdd)
                _originalQueue.addAll(tracksToAdd)
                updateQueueState()
            }
            if (currentContext == null) {
                val ctx = PlaybackContext(
                    displayText = str("context_station", lastTrack.title ?: ""),
                    navigationId = "tidal_radio:$tidalId",
                    imageUrl = lastTrack.fullResArtwork,
                    artistName = lastTrack.user?.username,
                    isVerified = false
                )
                currentContext = ctx
                MusicManager.updateContext(ctx)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * End-of-queue autoplay for Deezer catalogue tracks: ask Deezer for the
     * artist radio around the seed and append its tracks, so the queue keeps
     * playing music of the same kind instead of stopping dead.
     */
    private suspend fun fetchAndQueueDeezerRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        val artistId = deezerArtistId(lastTrack) ?: return
        try {
            val radioTracks = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getRadio(artistId)

            if (!stillCurrent()) return
            val tracksToAdd = radioTracks
                .filter { it.id != lastTrack.id }
                .distinctBy { it.id }
                .filter { track -> _queue.none { it.id == track.id } }
                .filter { !com.alananasss.kittytune.data.BlockManager.isBlocked(it) }

            if (tracksToAdd.isNotEmpty()) {
                _queue.addAll(tracksToAdd)
                _originalQueue.addAll(tracksToAdd)
                updateQueueState()
            }
            if (currentContext == null) {
                val ctx = PlaybackContext(
                    displayText = str("context_station", lastTrack.title ?: ""),
                    navigationId = "deezer_radio:$artistId",
                    imageUrl = lastTrack.fullResArtwork,
                    artistName = lastTrack.user?.username,
                    isVerified = false
                )
                currentContext = ctx
                MusicManager.updateContext(ctx)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * End-of-queue autoplay for Qobuz catalogue tracks: build a station around
     * the seed from Qobuz's own catalogue (the album it belongs to, the artist,
     * and the artists Qobuz lists as similar) and append it to the queue.
     */
    private suspend fun fetchAndQueueQobuzRadio(stillCurrent: () -> Boolean) {
        val lastTrack = currentTrack ?: return
        val trackId = qobuzTrackId(lastTrack) ?: return
        try {
            val radioTracks = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getRadio(trackId)

            if (!stillCurrent()) return
            val tracksToAdd = radioTracks
                .filter { it.id != lastTrack.id }
                .distinctBy { it.id }
                .filter { track -> _queue.none { it.id == track.id } }
                .filter { !com.alananasss.kittytune.data.BlockManager.isBlocked(it) }

            if (tracksToAdd.isNotEmpty()) {
                _queue.addAll(tracksToAdd)
                _originalQueue.addAll(tracksToAdd)
                updateQueueState()
            }
            if (currentContext == null) {
                val ctx = PlaybackContext(
                    displayText = str("context_station", lastTrack.title ?: ""),
                    navigationId = "qobuz_radio:$trackId",
                    imageUrl = lastTrack.fullResArtwork,
                    artistName = lastTrack.user?.username,
                    isVerified = false
                )
                currentContext = ctx
                MusicManager.updateContext(ctx)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun smartPrevious(isCrossfade: Boolean = playerPrefs.getCrossfadeEnabled(), autoPlay: Boolean = true) {
        if (routeRemote("previous")) return
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        com.alananasss.kittytune.ui.pet.PetEvents.emit(com.alananasss.kittytune.ui.pet.PetEvent.Previous)
        if (!applyingTogether && com.alananasss.kittytune.data.together.Together.active.value != null) {
            com.alananasss.kittytune.data.together.Together.control(com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PREVIOUS, currentPosition)
        }
        // If more than 3 seconds have played, rewind to the start of the current track.
        // Otherwise, skip to the previous track in the queue (or restart if at the beginning).
        val prev = currentQueueIndex - 1
        if (currentPosition > 3000L || prev < 0) {
            MusicManager.cancelCrossfade()
            flushListenSession("MANUAL_REPLAY")
            // The same track from the top is a new listen, not a continuation of the old one.
            beginListenSession(currentTrack)
            currentPosition = 0L
            mprisService?.updatePosition(0L, emitSeeked = true)
            player.seekTo(0)
            if (autoPlay) {
                player.play()
                isPlaying = true
            }
            currentTrack?.let { checkAndTriggerKaraokeSeparation(it) }
        } else {
            if (currentTrack != null) flushListenSession("SKIP_PREVIOUS")
            playTrackAtIndex(prev, addToHistory = false, isCrossfade = isCrossfade && !isMixPendingOrPlaying(), autoPlay = autoPlay)
        }
        // Restarts and rewinds emit no engine state change when paused: refresh the baseline.
        updateMprisMedia()
    }

    /**
     * MPRIS Next/Previous: a paused or stopped player stays that way, per spec —
     * unlike the on-screen buttons, which always start playback. Crossfading a paused
     * source is meaningless, so it is only used when playing. A skip that is still loading
     * counts as playing, or a second one sent right after it would leave the player paused.
     */
    fun mprisNext() {
        if (routeRemote("next")) return
        if (isPlayingOrStarting) playNext(manual = true)
        else playNext(manual = true, isCrossfade = false, autoPlay = false)
    }

    fun mprisPrevious() {
        if (routeRemote("previous")) return
        if (isPlayingOrStarting) smartPrevious()
        else smartPrevious(isCrossfade = false, autoPlay = false)
    }

    fun play() {
        if (routeRemote("play")) return
        if (!uiIsPlaying) togglePlayPause()
    }

    fun pause() {
        if (routeRemote("pause")) return
        if (isPlayingOrStarting) togglePlayPause()
    }

    /** Plays files handed over by the OS, adding them to the local library on the way. */
    fun playLocalFiles(files: List<java.io.File>) {
        viewModelScope.launch {
            val tracks = files.mapNotNull { com.alananasss.kittytune.data.LocalMediaRepository.importFile(it) }
            if (tracks.isNotEmpty()) playPlaylist(tracks, startIndex = 0)
        }
    }

    fun toggleShuffle() {
        if (routeRemote("shuffle", if (uiShuffleEnabled) 0 else 1)) return
        shuffleEnabled = !shuffleEnabled
        // Only what the listener picked is mixed up; autoplay goes on after it.
        if (shuffleEnabled) { dropAutoplayAhead(); applyShuffle() } else revertShuffle()
        updateQueueState()
        keepAutoplayAhead()
        refreshPreloadedNext()
        saveStateAsync(saveQueue = true)

        mprisService?.updateShuffle(shuffleEnabled)
    }

    private fun applyShuffle(startIndex: Int = currentQueueIndex, sourceList: List<Track> = _originalQueue) {
        if (sourceList.isEmpty() || startIndex !in sourceList.indices) return

        val played = sourceList.subList(0, startIndex + 1)
        val upcoming =
            if (startIndex + 1 < sourceList.size) sourceList.subList(startIndex + 1, sourceList.size) else emptyList()

        val shuffledUpcoming = upcoming.shuffled()

        _queue.clear()
        _queue.addAll(played)
        _queue.addAll(shuffledUpcoming)
    }

    private fun revertShuffle() {
        if (currentTrack == null) return
        val originalIndex = matchingQueueIndex(_queue, currentQueueIndex, _originalQueue)
        _queue.clear()
        _queue.addAll(_originalQueue)
        currentQueueIndex = originalIndex.coerceAtLeast(0)
    }

    private fun applyRepeatMode() {
        val exoMode = when (repeatMode) {
            RepeatMode.NONE -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        MusicManager.player.repeatMode = exoMode
    }

    /**
     * Back to the previous song even well into this one (the pet's "go back?" bubble): unlike [smartPrevious], which
     * rewinds the current song after its first three seconds.
     */
    fun previousTrack() {
        val prev = currentQueueIndex - 1
        if (isRemotePlayback || prev < 0 || currentPosition <= 3000L) {
            smartPrevious()
            return
        }
        com.alananasss.kittytune.ui.pet.PetEvents.emit(com.alananasss.kittytune.ui.pet.PetEvent.Previous)
        if (!applyingTogether && com.alananasss.kittytune.data.together.Together.active.value != null) {
            com.alananasss.kittytune.data.together.Together.control(com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PREVIOUS, 0L)
        }
        if (currentTrack != null) flushListenSession("SKIP_PREVIOUS")
        playTrackAtIndex(prev, addToHistory = false, isCrossfade = playerPrefs.getCrossfadeEnabled(), autoPlay = true)
        updateMprisMedia()
    }

    /** Repeat this one song (the pet's "once more?" bubble), whatever the repeat mode was. */
    fun repeatCurrentTrack() {
        repeat(3) { if (uiRepeatMode != RepeatMode.ONE) toggleRepeatMode() }
    }

    fun toggleRepeatMode() {
        if (routeRemote("repeat", when (uiRepeatMode) { RepeatMode.NONE -> 1; RepeatMode.ALL -> 2; RepeatMode.ONE -> 0 })) return
        repeatMode = when (repeatMode) {
            RepeatMode.NONE -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.NONE
        }
        applyRepeatMode()
        repeatChanged()
        saveStateAsync(saveQueue = false)
        com.alananasss.kittytune.ui.pet.PetEvents.emit(com.alananasss.kittytune.ui.pet.PetEvent.Repeat(repeatMode == RepeatMode.ONE))

        mprisService?.updateLoopStatus(repeatMode.toMprisLoopStatus())
    }

    private fun RepeatMode.toMprisLoopStatus() = when (this) {
        RepeatMode.NONE -> com.alananasss.kittytune.data.MprisService.LoopStatus.None
        RepeatMode.ALL -> com.alananasss.kittytune.data.MprisService.LoopStatus.Playlist
        RepeatMode.ONE -> com.alananasss.kittytune.data.MprisService.LoopStatus.Track
    }

    fun updateQueueState() {
        queueState = _queue.toList()
    }

    fun moveQueueItem(from: Int, to: Int) {
        if (routeRemote("move", from.toLong(), to.toLong())) return
        if (from == to || from !in _queue.indices || to !in _queue.indices) return
        // A suggestion put among the picked songs is one of them from then on.
        val picked = AutoplayStation.endOfPicked(_queue, currentQueueIndex, autoplayAddedIds)
        if (from >= picked && to < picked) notePicked(listOf(_queue[from]))

        val item = _queue.removeAt(from)
        _queue.add(to, item)

        if (!shuffleEnabled && from in _originalQueue.indices && to in _originalQueue.indices) {
            val originalItem = _originalQueue.removeAt(from)
            _originalQueue.add(to, originalItem)
        }

        if (currentQueueIndex == from) {
            currentQueueIndex = to
        } else if (from < currentQueueIndex && to >= currentQueueIndex) {
            currentQueueIndex--
        } else if (from > currentQueueIndex && to <= currentQueueIndex) {
            currentQueueIndex++
        }

        updateQueueState()
        refreshPreloadedNext()

        saveStateAsync(saveQueue = true)
    }

    fun removeTrackFromQueue(index: Int) {
        if (routeRemote("remove", index.toLong())) return
        if (index !in _queue.indices) return

        val originalIndex = matchingQueueIndex(_queue, index, _originalQueue)
        val wasCurrent = index == currentQueueIndex
        _queue.removeAt(index)
        if (originalIndex >= 0) _originalQueue.removeAt(originalIndex)
        if (index < currentQueueIndex) currentQueueIndex--
        currentQueueIndex = currentQueueIndex.coerceAtMost(_queue.lastIndex)
        updateQueueState()
        if (wasCurrent) {
            if (_queue.isEmpty()) {
                MusicManager.stop()
                currentTrack = null
                MusicManager.currentTrack = null
                currentPosition = 0L
                duration = 0L
                updateMprisMedia()
            } else {
                playTrackAtIndex(currentQueueIndex, addToHistory = false, autoPlay = playWhenReady)
            }
        }
        refreshPreloadedNext()

        saveStateAsync(saveQueue = true)
    }

    /** Drops every track after the one playing, from the shuffled order and the original one alike. */
    fun clearUpcoming() {
        // Connect v2.2 has no atomic clear-upcoming command. Never mutate the hidden PC queue.
        if (ConnectManager.selectedDevice.value != null || isRemotePlayback) return
        if (currentQueueIndex !in _queue.indices || currentQueueIndex == _queue.lastIndex) return
        val upcoming = _queue.subList(currentQueueIndex + 1, _queue.size)
        val droppedByIdentity = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Track, Boolean>())
        droppedByIdentity.addAll(upcoming)
        upcoming.clear()
        _originalQueue.removeAll { it in droppedByIdentity }
        updateQueueState()
        refreshPreloadedNext()
        saveStateAsync(saveQueue = true)
    }

    fun playQueueItemNext(index: Int) {
        if (routeRemote("queue_next", index.toLong())) return
        when (val action = queueNextAction(_queue.size, currentQueueIndex, index)) {
            is QueueNextAction.Move -> moveQueueItem(action.from, action.to)
            is QueueNextAction.Replay -> insertNext(listOf(_queue[action.index]))
            QueueNextAction.None -> Unit
        }
    }

    /** Resolve the selected occurrence again if the queue changed while its menu was open. */
    fun playMenuTrackNext() {
        val track = trackForMenu ?: return
        val index = menuContextQueueIndex
        if (index == null) {
            insertNext(listOf(track))
        } else {
            val queue = uiQueueState
            val selected = menuQueueIndex(queue, index, track)
            if (selected >= 0) playQueueItemNext(selected)
        }
        showMenuSheet = false
    }

    fun insertNext(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val cleanTracks = com.alananasss.kittytune.data.BlockManager.filterBlocked(tracks)
        if (cleanTracks.isEmpty()) return
        val portable = cleanTracks
        if (routeRemote("insert_next", state = PlaybackSnapshot(
                SyncLog.deviceId, System.currentTimeMillis(), portable, 0, 0L, false, false, "NONE"
            ))) return
        insertNextLocally(cleanTracks)
    }

    private fun insertNextLocally(cleanTracks: List<Track>) {
        val insertIndex = (currentQueueIndex + 1).coerceIn(0, _queue.size)

        val uniqueTracks = cleanTracks.map { it.copy() }

        val playingInOriginal = matchingQueueIndex(_queue, currentQueueIndex, _originalQueue)
        val originalInsertIndex = if (playingInOriginal >= 0) playingInOriginal + 1 else _originalQueue.size
        notePicked(uniqueTracks)
        _queue.addAll(insertIndex, uniqueTracks)
        _originalQueue.addAll(originalInsertIndex, uniqueTracks)
        updateQueueState()
        refreshPreloadedNext()

        saveStateAsync(saveQueue = true)
        emitUiEvent(str("menu_play_next"))
    }

    fun togglePlayPause() {
        if (routeRemote(if (uiIsPlaying) "pause" else "play")) return
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        if (!applyingTogether && com.alananasss.kittytune.data.together.Together.active.value != null) {
            com.alananasss.kittytune.data.together.Together.control(
                if (player.isPlaying) com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PAUSE
                else com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PLAY,
                currentPosition,
            )
        }
        if (uiIsPlaying) {
            playWhenReady = false
            MusicManager.playWhenReadyRequested = false
            try {
                player.playWhenReady = false
                player.pause()
            } catch (_: Exception) {}
            saveStateAsync(savePositionOnly = true)
        } else {
            playWhenReady = true
            MusicManager.playWhenReadyRequested = true
            if (failedPlaybackKey != null && currentTrack?.playbackKey() == failedPlaybackKey &&
                _queue.getOrNull(currentQueueIndex)?.playbackKey() == failedPlaybackKey
            ) {
                consecutivePlayerErrors = 0
                playRobustly(currentQueueIndex, startPosition = currentPosition)
                return
            }
            try {
                player.playWhenReady = true
            } catch (_: Exception) {}
            if (player.currentMediaItem == null && currentTrack != null) {
                pendingSeekPosition = currentPosition
                playPlaylist(
                    tracks = queueState.toList(),
                    startIndex = currentQueueIndex,
                    context = currentContext,
                    maintainPlayerState = true
                )
            } else {
                player.play()
            }
        }
    }

    /**
     * Moves the playhead to [position], clamped to the track when its length is known.
     *
     * Only when it is known. [duration] starts at the track's metadata length, which the API leaves
     * out often enough to matter, and is not corrected until the stream opens and the engine reports
     * one. `coerceIn(0, duration)` against a zero duration is `coerceIn(0, 0)`: every seek arrived at
     * the start of the track instead of where it was aimed, which is the whole of "playback starts
     * from the very beginning" for anyone whose track came in without a duration (issue #33).
     */
    fun seekTo(position: Long) = seekTo(position, fromTogetherSync = false)

    private fun seekTo(position: Long, fromTogetherSync: Boolean) {
        scrubPreview = null
        if (routeRemote("seek", position)) return
        SyncPlayback.claimLocal()
        sessionSuperseded = true
        if (!applyingTogether && com.alananasss.kittytune.data.together.Together.active.value != null) {
            com.alananasss.kittytune.data.together.Together.control(com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_SEEK, position)
        }
        val known = duration.takeIf { it > 0L }
        val target =
            if (known != null) position.coerceIn(0L, known) else position.coerceAtLeast(0L)
        lastSeekTimestamp = System.currentTimeMillis()
        currentPosition = target

        // If seeking to the very end of the track (within 500ms of duration or at duration),
        // cleanly advance to the next track in the queue or loop instead of freezing (issue #33).
        if (!fromTogetherSync && player.isPlaying && known != null && target >= known - 500L) {
            listenSession?.onSeek(target)
            SoundCloudTelemetryTracker.onTrackSeeked(target)
            saveStateAsync(savePositionOnly = true)
            if (repeatMode == RepeatMode.ONE) {
                currentPosition = 0L
                player.seekTo(0)
                mprisService?.updatePosition(0L, emitSeeked = true)
                player.play()
            } else {
                playNext(manual = false, isCrossfade = playerPrefs.getCrossfadeEnabled())
            }
            return
        }

        // Crossing the track deliberately is not listening to what was crossed (issue #33).
        listenSession?.onSeek(target)
        player.seekTo(target)
        SoundCloudTelemetryTracker.onTrackSeeked(target)
        saveStateAsync(savePositionOnly = true)
        mprisService?.updatePosition(target, emitSeeked = true)
        updateDiscordPresence()
    }

    fun toggleLike() {
        if (routeRemote("like", if (uiIsLiked) 0L else 1L)) {
            val t = uiCurrentTrack
            if (t != null) {
                remoteTrackLiked = !uiIsLiked
                if (!uiIsLiked) LikeRepository.addLike(t) else LikeRepository.removeLike(t.id)
            }
            return
        }
        val t = currentTrack ?: return
        isLiked = !isLiked
        com.alananasss.kittytune.ui.pet.PetEvents.emit(
            if (isLiked) com.alananasss.kittytune.ui.pet.PetEvent.Like else com.alananasss.kittytune.ui.pet.PetEvent.Unlike
        )

        if (isLiked) {
            LikeRepository.addLike(t)
            if (isMyWaveActive) {
                com.alananasss.kittytune.data.wave.WaveFeedback.onLiked(t)
                waveEvent(t, com.alananasss.kittytune.data.wave.WaveTaste.Event.LIKED)
            }
        } else {
            LikeRepository.removeLike(t.id)
        }
        ConnectManager.publish(connectSnapshot())
    }

    val isYourMixActive: Boolean
        get() = currentContext?.navigationId == "your_mix" || isMyWaveActive

    // ─── My Wave ───────────────────────────────────────────────────────────────────────────────────────
    // See [com.alananasss.kittytune.data.wave.MyWave]: started from the home page, refilled whenever the queue
    // runs low, and told about every skip, like and thumb down.

    val isMyWaveActive: Boolean
        get() = currentContext?.navigationId == MY_WAVE_NAV_ID

    var waveMode by mutableStateOf(
        runCatching { com.alananasss.kittytune.data.wave.WaveMode.valueOf(playerPrefs.getWaveMode()) }
            .getOrDefault(com.alananasss.kittytune.data.wave.WaveMode.BALANCED)
    )
        private set

    var isWaveLoading by mutableStateOf(false)
        private set

    private var waveRefillJob: Job? = null

    /** Starts the wave, or changes its mode while it plays: what is up next is replaced, the song playing stays. */
    fun startMyWave(mode: com.alananasss.kittytune.data.wave.WaveMode = waveMode) {
        val changingMode = isMyWaveActive && mode != waveMode
        waveMode = mode
        playerPrefs.setWaveMode(mode.name)
        if (isMyWaveActive && !changingMode) {
            if (!isPlaying) togglePlayPause()
            return
        }
        waveRefillJob?.cancel()
        com.alananasss.kittytune.data.wave.WaveTaste.startSession()
        waveQueuedIds.clear()
        waveRefillJob = viewModelScope.launch {
            isWaveLoading = true
            try {
                val exclude = playedTrackIds + _queue.map { it.id }
                // Starts from a quick handful and lets the full batch follow into the queue; waiting for the full one
                // took the better part of half a minute. A change of mode does the same and moves on from the song
                // playing too: it used to wait for a full batch and change only what came after the current song, so
                // the new mode was not heard until that song ended.
                val batch = com.alananasss.kittytune.data.wave.MyWave.quickBatch(mode, exclude)
                    .ifEmpty { com.alananasss.kittytune.data.wave.MyWave.nextBatch(mode, exclude) }
                if (batch.isEmpty()) {
                    emitUiEvent(str("wave_nothing_yet"))
                } else {
                    waveQueuedIds += batch.map { it.id }
                    playPlaylist(
                        tracks = batch,
                        startIndex = 0,
                        context = PlaybackContext(displayText = str("wave_title"), navigationId = MY_WAVE_NAV_ID),
                        maintainPlayerState = true,
                        respectShuffle = false,
                    )
                    isWaveLoading = false
                    val more = runCatching {
                        com.alananasss.kittytune.data.wave.MyWave.nextBatch(mode, playedTrackIds + _queue.map { it.id })
                    }.getOrDefault(emptyList())
                    if (isMyWaveActive && more.isNotEmpty()) appendToQueue(more)
                }
            } finally {
                isWaveLoading = false
            }
        }
    }

    /**
     * My Wave started from [seeds] (an album, a playlist) and labelled with [label]: songs related to them first, then
     * the wave goes on as usual (tester's list, 37).
     */
    fun startWaveFrom(seeds: List<Track>, label: String) {
        if (seeds.isEmpty()) return
        waveRefillJob?.cancel()
        com.alananasss.kittytune.data.wave.WaveTaste.startSession()
        com.alananasss.kittytune.data.wave.WaveTaste.noteQueued(seeds)
        waveQueuedIds.clear()
        waveRefillJob = viewModelScope.launch {
            isWaveLoading = true
            try {
                val exclude = playedTrackIds + seeds.map { it.id }
                val batch = com.alananasss.kittytune.data.wave.MyWave.seededBatch(seeds, exclude)
                    .ifEmpty { com.alananasss.kittytune.data.wave.MyWave.quickBatch(waveMode, exclude) }
                if (batch.isEmpty()) {
                    emitUiEvent(str("wave_nothing_yet"))
                } else {
                    waveQueuedIds += batch.map { it.id }
                    playPlaylist(
                        tracks = batch,
                        startIndex = 0,
                        context = PlaybackContext(displayText = str("wave_title") + " · " + label, navigationId = MY_WAVE_NAV_ID),
                        maintainPlayerState = true,
                        respectShuffle = false,
                    )
                }
            } finally {
                isWaveLoading = false
            }
        }
    }

    /** More of the wave once fewer than [WAVE_LOW_WATER] songs are left after the current one. */
    private fun refillWaveIfLow() {
        if (!isMyWaveActive || waveRefillJob?.isActive == true) return
        if (_queue.size - currentQueueIndex - 1 >= WAVE_LOW_WATER) return
        waveRefillJob = viewModelScope.launch {
            val exclude = playedTrackIds + _queue.map { it.id }
            val batch = runCatching { com.alananasss.kittytune.data.wave.MyWave.nextBatch(waveMode, exclude) }.getOrDefault(emptyList())
            if (isMyWaveActive && batch.isNotEmpty()) appendToQueue(batch)
        }
    }

    private fun appendToQueue(tracks: List<Track>) {
        val known = _queue.map { it.id }.toHashSet()
        val fresh = com.alananasss.kittytune.data.BlockManager.filterBlocked(
            tracks.filter { it.id !in known },
        )
        _queue.addAll(fresh)
        _originalQueue.addAll(fresh)
        if (isMyWaveActive) waveQueuedIds += fresh.map { it.id }
        updateQueueState()
        saveStateAsync(saveQueue = true)
        if (MusicManager.player.mediaItemCount <= 1) preloadNextTrack(currentQueueIndex + 1)
    }

    /** The songs the wave put in the queue, as opposed to ones the listener added; only these are reordered. */
    private val waveQueuedIds = HashSet<Long>()

    /**
     * One thing the listener did to a song of the wave (tester's list, 48 and 51): the wave's reading of them moves,
     * and what is left of the wave is put in the order it now wants, the songs that no longer fit taken out, instead
     * of playing on through a batch chosen before the listener said anything.
     */
    private fun waveEvent(track: Track, event: com.alananasss.kittytune.data.wave.WaveTaste.Event) {
        viewModelScope.launch {
            val bpm = runCatching {
                com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profilesFor(listOf(track))[track.id]?.bpm?.takeIf { it > 0 }
            }.getOrNull()
            com.alananasss.kittytune.data.wave.WaveTaste.record(track, bpm, event)
            reshapeWave()
        }
    }

    private suspend fun reshapeWave() {
        if (!isMyWaveActive || com.alananasss.kittytune.audio.automix.AutomixManager.isAutomixing.value) return
        val from = currentQueueIndex + 1
        val slots = (from until _queue.size).filter { _queue[it].id in waveQueuedIds }
        if (slots.isEmpty()) return
        val before = slots.map { _queue[it] }
        val profiles = runCatching { com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profilesFor(before) }.getOrDefault(emptyMap())
        val bpmOf: (Track) -> Int? = { profiles[it.id]?.bpm?.takeIf { b -> b > 0 } }
        // Tempo is learned from analysed songs: the next few get analysed in the background.
        before.take(3).filter { profiles[it.id] == null }.forEach {
            com.alananasss.kittytune.audio.automix.AutomixManager.maybeAnalyzeBeat(it, com.alananasss.kittytune.audio.automix.BeatAnalysisPriority.LOOKAHEAD)
        }
        val (ordered, dropped) = withContext(Dispatchers.Default) {
            com.alananasss.kittytune.data.wave.WaveTaste.reshape(before, bpmOf)
        }
        // The queue may have moved while the profiles were read: only apply to the queue they were read from.
        if (!isMyWaveActive || currentQueueIndex + 1 != from || slots.any { it !in _queue.indices } ||
            slots.indices.any { _queue[slots[it]] !== before[it] || before[it].id !in waveQueuedIds }
        ) return
        if (ordered == before && dropped.isEmpty()) return
        ordered.forEachIndexed { i, t -> _queue[slots[i]] = t }
        if (ordered.size < slots.size) {
            var index = 0
            var next = ordered.size
            _queue.removeAll {
                val remove = next < slots.size && index == slots[next]
                index++
                if (remove) next++
                remove
            }
        }
        if (dropped.isNotEmpty()) {
            val gone = java.util.IdentityHashMap<Track, Int>()
            for (track in dropped) gone[track] = (gone[track] ?: 0) + 1
            _originalQueue.removeAll { track ->
                val count = gone[track] ?: return@removeAll false
                if (count == 1) gone.remove(track) else gone[track] = count - 1
                true
            }
            waveQueuedIds.removeAll(dropped.map { it.id }.toSet() - ordered.map { it.id }.toSet())
        }
        updateQueueState()
        refreshPreloadedNext()
        saveStateAsync(saveQueue = true)
        refillWaveIfLow()
    }

    // ─── Shared playlist ─────────────────────────────────────────────────────────────────────────────
    // See [com.alananasss.kittytune.data.together.Together]. While the player follows the host, its own actions
    // are not sent back out.

    private var applyingTogether = false

    // Bumped by every incoming host State so a stale deferred action knows it was overtaken; see
    // followHost's 600 ms pause for why that matters.
    private var togetherFollowGeneration = 0

    /** How many "play next" requests have gone in after the song playing, so the next one goes after them. */
    private var togetherNextOffset = 0

    private fun togetherContext(): PlaybackContext {
        val code = com.alananasss.kittytune.data.together.Together.active.value.orEmpty()
        val name = com.alananasss.kittytune.data.together.Together.rooms.value[code]?.name.orEmpty()
        return PlaybackContext(displayText = name.ifBlank { str("together_title") }, navigationId = TOGETHER_NAV_PREFIX + code)
    }

    override fun sharedCurrent() = currentTrack?.let { com.alananasss.kittytune.data.together.SharedTrack.of(it) }
    override fun sharedPositionMs() = currentPosition
    override fun sharedIsPlaying() = isPlaying
    override fun sharedPlaybackForSync(): TogetherSyncPlayback? {
        val track = currentTrack ?: return null
        val engine = player
        if (isRemotePlayback || !engine.isReadyForPlayback || isLoading) return null
        val playingId = engine.currentMediaItem?.mediaId?.removePrefix("yt_")
        if (playingId != track.id.toString()) return null
        return TogetherSyncPlayback(track.id, track.source, engine.currentPosition, engine.isPlaying)
    }
    override fun sharedUpcoming() = _queue.drop(currentQueueIndex + 1).map { com.alananasss.kittytune.data.together.SharedTrack.of(it) }
    override fun sharedAutomix() = playerPrefs.getAutomixEnabled()

    override fun followHost(
        track: com.alananasss.kittytune.data.together.SharedTrack,
        positionMs: Long,
        isPlaying: Boolean,
        upcoming: List<com.alananasss.kittytune.data.together.SharedTrack>?,
        automix: Boolean,
    ) {
        applyingTogether = true
        try {
            // Every State bumps this: a pending deferred pause from an older State is overtaken by
            // any newer one, whether it pauses (l.4674 applies it immediately) or resumes (the
            // stale pause must not fire after it).
            val generation = ++togetherFollowGeneration
            if (track.isLocalOnly) {
                if (player.playWhenReady) pause()
                return
            }
            if (playerPrefs.getAutomixEnabled() != automix) playerPrefs.setAutomixEnabled(automix)
            if (currentTrack?.id != track.id || currentTrack?.source != track.source) {
                pendingSeekPosition = positionMs
                val tracks = listOf(track) + upcoming.orEmpty().filter { it.id != track.id }
                playPlaylist(tracks.map { it.toTrack() }, 0, togetherContext(), maintainPlayerState = true, respectShuffle = false)
                // The 600 ms grace lets playPlaylist spin up before pausing into the host's state.
                // It must not outlive a newer State: a host that resumed within the window had its
                // older "paused" State still pause the follower afterwards, contradicting the
                // fresher one — so the deferred pause only fires when no newer State has arrived.
                if (!isPlaying) {
                    viewModelScope.launch {
                        delay(600)
                        if (generation == togetherFollowGeneration) {
                            applyingTogether = true
                            pause()
                            applyingTogether = false
                        }
                    }
                }
                return
            }
            if (kotlin.math.abs(player.currentPosition - positionMs) > TOGETHER_SYNC_TOLERANCE_MS) {
                seekTo(positionMs, fromTogetherSync = true)
            }
            if (isPlaying != this.isPlaying) togglePlayPause()
            if (upcoming != null) {
                val mine = _queue.drop(currentQueueIndex + 1).map { it.id }
                if (mine != upcoming.map { it.id }) {
                    clearUpcoming()
                    appendToQueue(upcoming.map { it.toTrack() })
                }
            }
        } finally {
            applyingTogether = false
        }
    }

    override fun hostControl(action: String, positionMs: Long) {
        applyingTogether = true
        try {
            when (action) {
                com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PAUSE -> if (isPlaying) togglePlayPause()
                com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PLAY -> if (!isPlaying) togglePlayPause()
                com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_SEEK -> seekTo(positionMs)
                com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_NEXT -> playNext(manual = true)
                com.alananasss.kittytune.data.together.TogetherMessage.CONTROL_PREVIOUS -> smartPrevious()
            }
        } finally {
            applyingTogether = false
        }
        com.alananasss.kittytune.data.together.Together.onHostPlaybackChanged()
    }

    override fun hostPlayNext(track: com.alananasss.kittytune.data.together.SharedTrack) = hostPlayNext(listOf(track))

    override fun hostPlayNext(tracks: List<com.alananasss.kittytune.data.together.SharedTrack>) {
        if (tracks.isEmpty()) return
        val at = (currentQueueIndex + 1 + togetherNextOffset).coerceIn(0, _queue.size)
        val items = tracks.map { it.toTrack() }
        _queue.addAll(at, items)
        _originalQueue.addAll(items)
        togetherNextOffset += items.size
        updateQueueState()
        if (MusicManager.player.mediaItemCount > 1) runCatching { MusicManager.player.removeMediaItem(1) }
        preloadNextTrack(currentQueueIndex + 1)
        com.alananasss.kittytune.data.together.Together.onHostPlaybackChanged()
    }

    override fun hostPlay(tracks: List<com.alananasss.kittytune.data.together.SharedTrack>, index: Int) {
        applyingTogether = true
        try {
            playPlaylist(tracks.map { it.toTrack() }, index, togetherContext(), maintainPlayerState = true, respectShuffle = false)
        } finally {
            applyingTogether = false
        }
    }

    /** Whether automix may be switched here: not by a listener following someone else's shared playlist. */
    val mayChangeAutomix: Boolean get() = com.alananasss.kittytune.data.together.Together.mayChangeAutomix()

    // ─── Artist trailer ──────────────────────────────────────────────────────────────────────────────
    private var trailerJob: Job? = null

    /**
     * An artist's trailer: twenty seconds of each of their top songs, from the part a third of the way in where the
     * hook usually is, one after another, for a first impression of someone new (issue #66). Ends on the last song;
     * pressing anything else leaves it.
     */
    fun playTrailer(tracks: List<Track>, context: PlaybackContext) {
        if (tracks.isEmpty()) return
        val trailerContext = context.copy(navigationId = TRAILER_NAV_PREFIX + context.navigationId)
        // The first song opens at its window, not at its start and then jumping there once its length is known.
        tracks.first().durationMs?.takeIf { it > 0L }?.let { total ->
            pendingSeekPosition = ClipWindow.forTrailer(total, TRAILER_SNIPPET_MS, TRAILER_START).startMs
        }
        playPlaylist(tracks.take(TRAILER_SONGS), 0, trailerContext, maintainPlayerState = true, respectShuffle = false)
        trailerJob?.cancel()
        trailerJob = viewModelScope.launch {
            // Held to the song's place, not to a timer: every song of the queue is its window, so the next and
            // previous buttons, a click in the queue and the end of a snippet all land the same way. A timer
            // kept running through a skip, and the song skipped to played in full until the old one ran out.
            var settledAt = 0L
            while (isActive && currentContext?.navigationId == trailerContext.navigationId) {
                delay(TRAILER_TICK_MS)
                val window = clipWindow ?: continue
                if (isLoading || System.currentTimeMillis() < settledAt) continue
                val position = player.currentPosition
                when {
                    position < window.startMs - TRAILER_SLACK_MS -> {
                        settledAt = System.currentTimeMillis() + TRAILER_SETTLE_MS
                        seekTo(window.startMs)
                    }
                    position >= window.endMs -> {
                        settledAt = System.currentTimeMillis() + TRAILER_SETTLE_MS
                        if (currentQueueIndex >= _queue.lastIndex) {
                            seekTo(window.startMs)
                            pause()
                        } else {
                            playNext(manual = true, isCrossfade = false)
                        }
                    }
                }
            }
        }
    }

    /** Whether the queue is a trailer, every song of it only its window. */
    val isTrailerActive: Boolean get() = currentContext?.navigationId?.startsWith(TRAILER_NAV_PREFIX) == true

    /**
     * The part of the song playing now that is shown as the song, or null when all of it is. Known once the song's
     * length is; until then it is shown whole.
     */
    val clipWindow: ClipWindow?
        get() {
            if (!isTrailerActive || duration <= 0L) return null
            return ClipWindow.forTrailer(duration, TRAILER_SNIPPET_MS, TRAILER_START)
        }

    /** How long [track] is shown to be: its window in a trailer, null when it is shown at its own length. */
    fun clipLengthOf(track: Track): Long? {
        if (!isTrailerActive) return null
        val total = track.durationMs?.takeIf { it > 0L } ?: return null
        return ClipWindow.forTrailer(total, TRAILER_SNIPPET_MS, TRAILER_START).lengthMs
    }

    /** How far through what is shown as the song a moment is, 0 to 1. */
    fun progressOf(songMs: Float): Float {
        val window = clipWindow
        if (window != null) return ((songMs - window.startMs) / window.lengthMs).coerceIn(0f, 1f)
        return if (duration > 0L) (songMs / duration).coerceIn(0f, 1f) else 0f
    }

    /** A song of the wave left by hand: how early decides how much it counts against its artist. */
    private fun noteWaveSkip() {
        val track = currentTrack ?: return
        if (isMyWaveActive) {
            com.alananasss.kittytune.data.wave.WaveFeedback.onSkipped(track, currentPosition, duration)
            val share = if (duration > 0) currentPosition.toFloat() / duration else 1f
            when {
                currentPosition < 10_000 || share < 0.1f -> waveEvent(track, com.alananasss.kittytune.data.wave.WaveTaste.Event.SKIPPED_EARLY)
                currentPosition < 30_000 || share < 0.3f -> waveEvent(track, com.alananasss.kittytune.data.wave.WaveTaste.Event.SKIPPED)
            }
        }
    }

    fun dislikeCurrentTrackInMix() {
        if (routeRemote("dislike")) return
        val track = currentTrack ?: return
        com.alananasss.kittytune.ui.pet.PetEvents.emit(com.alananasss.kittytune.ui.pet.PetEvent.Dislike)
        if (isMyWaveActive) {
            com.alananasss.kittytune.data.wave.WaveFeedback.onDisliked(track)
            waveEvent(track, com.alananasss.kittytune.data.wave.WaveTaste.Event.DISLIKED)
        }
        playerPrefs.addMixDislikedTrack(track.id)
        if (isLiked) {
            isLiked = false
            LikeRepository.removeLike(track.id)
        }
        val currentIndex = currentQueueIndex
        if (_queue.size > 1 && currentIndex in _queue.indices) {
            playNext(manual = true)
            removeTrackFromQueue(currentIndex)
        } else {
            playNext(manual = true)
        }
    }

    fun togglePreciseSpeedEnabled(enabled: Boolean) {
        selectSpeedStep(if (enabled) 30 else 15)
    }

    fun selectSpeedStep(intervals: Int) {
        require(intervals in listOf(15, 30, 60))
        speedIntervals = intervals
        playerPrefs.saveSpeedSteps(intervals)
    }

    fun toggleQueuePreserveUpcoming(enabled: Boolean) {
        isQueuePreserveUpcomingEnabled = enabled
        playerPrefs.setQueuePreserveUpcomingOnJump(enabled)
    }

    fun toggleQueueAutoArchive(enabled: Boolean) {
        isQueueAutoArchiveEnabled = enabled
        playerPrefs.setQueueAutoArchiveEnabled(enabled)
    }

    /** The full screen's Apple Music background as it comes, whatever was changed about it. */
    fun restoreAppleMusicBackground() {
        updateFullPlayerBgStyle(com.alananasss.kittytune.data.local.FullPlayerBgStyle.APPLE_MUSIC)
        updateFluidLook(com.alananasss.kittytune.data.local.FluidLook.DEFAULT)
        val surface = com.alananasss.kittytune.data.local.LyricsSurfaceMode.FULLSCREEN
        updateLyricsLook(surface, lyricsLook(surface).copy(isLuminous = com.alananasss.kittytune.data.local.LyricsLook.DEFAULT.isLuminous))
    }

    fun updateFullPlayerBgStyle(style: com.alananasss.kittytune.data.local.FullPlayerBgStyle) {
        fullPlayerBgStyle = style
        playerPrefs.setFullPlayerBgStyle(style)
    }

    /** The sleeve's source logo beside the title in the full screen only; the rest of the app keeps its own setting. */
    var fullPlayerShowSourceLogo by mutableStateOf(com.alananasss.kittytune.core.Prefs.getBoolean(KEY_FULL_PLAYER_SHOW_SOURCE_LOGO, true))
        private set
    /** The codec badge beside the title in the full screen only. */
    var fullPlayerShowCodec by mutableStateOf(com.alananasss.kittytune.core.Prefs.getBoolean(KEY_FULL_PLAYER_SHOW_CODEC, true))
        private set

    fun updateFullPlayerShowSourceLogo(enabled: Boolean) {
        fullPlayerShowSourceLogo = enabled
        com.alananasss.kittytune.core.Prefs.putBoolean(KEY_FULL_PLAYER_SHOW_SOURCE_LOGO, enabled)
    }

    /** Comments and emoji going by over the cover of the full screen. */
    var fullPlayerShowMoments by mutableStateOf(com.alananasss.kittytune.core.Prefs.getBoolean(KEY_FULL_PLAYER_SHOW_MOMENTS, false))
        private set

    fun updateFullPlayerShowMoments(enabled: Boolean) {
        fullPlayerShowMoments = enabled
        com.alananasss.kittytune.core.Prefs.putBoolean(KEY_FULL_PLAYER_SHOW_MOMENTS, enabled)
    }

    fun loadPlayingMoments(track: Track?) {
        loadBlockedUsers()
        playingMoments.load(track)
    }

    fun updateFullPlayerShowCodec(enabled: Boolean) {
        fullPlayerShowCodec = enabled
        com.alananasss.kittytune.core.Prefs.putBoolean(KEY_FULL_PLAYER_SHOW_CODEC, enabled)
    }

    fun updateFullPlayerMaterialAppColors(enabled: Boolean) {
        fullPlayerMaterialAppColors = enabled
        com.alananasss.kittytune.core.Prefs.putBoolean(KEY_FULL_PLAYER_MATERIAL_APP_COLORS, enabled)
    }

    fun updateFullPlayerTheme(theme: com.alananasss.kittytune.data.local.FullPlayerTheme) {
        fullPlayerTheme = theme
        playerPrefs.setFullPlayerTheme(theme)
    }

    fun updateFullPlayerTransitionEnabled(enabled: Boolean) {
        fullPlayerTransitionEnabled = enabled
        playerPrefs.setFullPlayerTransitionEnabled(enabled)
    }

    fun updateFullPlayerAdaptiveTransitionColor(enabled: Boolean) {
        fullPlayerAdaptiveTransitionColor = enabled
        playerPrefs.setFullPlayerAdaptiveTransitionColor(enabled)
    }

    fun updateFullPlayerTransitionColor(color: com.alananasss.kittytune.data.local.FullPlayerTransitionColor) {
        fullPlayerTransitionColor = color
        playerPrefs.setFullPlayerTransitionColor(color)
    }

    fun updateFullPlayerLayout(layout: com.alananasss.kittytune.data.local.FullPlayerLayout) {
        fullPlayerLayout = layout
        playerPrefs.setFullPlayerLayout(layout)
    }

    fun updateFullPlayerInfoAlign(align: com.alananasss.kittytune.data.local.FullPlayerInfoAlign) {
        fullPlayerInfoAlign = align
        playerPrefs.setFullPlayerInfoAlign(align)
    }

    fun updateFullPlayerHeartSide(side: com.alananasss.kittytune.data.local.FullPlayerHeartSide) {
        fullPlayerHeartSide = side
        playerPrefs.setFullPlayerHeartSide(side)
    }

    fun updateFullPlayerCoverFeather(enabled: Boolean) {
        fullPlayerCoverFeather = enabled
        playerPrefs.setFullPlayerCoverFeather(enabled)
    }

    fun updateFullPlayerCoverFeatherAmount(amount: Float) {
        val clamped = amount.coerceIn(0f, 1f)
        fullPlayerCoverFeatherAmount = clamped
        playerPrefs.setFullPlayerCoverFeatherAmount(clamped)
    }

    fun updateFullPlayerCoverScale(scale: Float) {
        val clamped = scale.coerceIn(0.9f, 2.0f)
        fullPlayerCoverScale = clamped
        playerPrefs.setFullPlayerCoverScale(clamped)
    }

    fun updateFullPlayerLyricsAlign(align: com.alananasss.kittytune.data.local.LyricsAlignment) {
        fullPlayerLyricsAlign = align
        playerPrefs.setFullPlayerLyricsAlign(align)
    }

    fun updateFullPlayerScreensaverEnabled(enabled: Boolean) {
        fullPlayerScreensaverEnabled = enabled
        playerPrefs.setFullPlayerScreensaverEnabled(enabled)
    }

    fun updateFullPlayerScreensaverTimeout(seconds: Int) {
        fullPlayerScreensaverTimeoutSeconds = seconds
        playerPrefs.setFullPlayerScreensaverTimeout(seconds)
    }

    fun updateFullPlayerSourceIndicatorEnabled(enabled: Boolean) {
        fullPlayerSourceIndicatorEnabled = enabled
        playerPrefs.setFullPlayerSourceIndicatorEnabled(enabled)
    }

    fun updateOneLineIdleNote(enabled: Boolean) {
        oneLineIdleNote = enabled
        playerPrefs.setOneLineIdleNote(enabled)
    }

    fun updateHidePlainSectionTags(enabled: Boolean) {
        hidePlainSectionTags = enabled
        playerPrefs.setHidePlainSectionTags(enabled)
    }

    fun toggleRain() {
        val n = !effectsState.isRainEnabled; effectsState = effectsState.copy(isRainEnabled = n); applyEffectsAndSave()
    }

    fun setRainVolume(volume: Float) {
        effectsState = effectsState.copy(rainVolume = volume)
        applyEffectsAndSave()
    }

    val supportsPitchControl: Boolean get() = !isRemotePlayback || remotePeer?.snapshot?.pitchEnabled != null

    /** Display the selected renderer's speed without changing the saved Desktop effects. */
    val uiPlaybackSpeed: Float
        get() = if (isRemotePlayback) remotePeer?.snapshot?.playbackSpeed ?: 1f else effectsState.speed

    val playbackControls: AudioEffectsState get() {
        if (!isRemotePlayback) return effectsState
        val peer = remotePeer?.snapshot
        return effectsState.copy(
            speed = uiPlaybackSpeed,
            isPitchEnabled = peer?.pitchEnabled == true,
            fixedPitch = peer?.fixedPitch?.takeIf { it in 0.5f..2f },
        )
    }

    private fun sendSpeed(speed: Float) = routeRemote(
        "speed", (speed * 100f).roundToInt().toLong(), (speed * 1000f).roundToInt().toLong()
    )

    private fun routePitch(action: String, value: Long): Boolean {
        if (!isRemotePlayback || applyingConnectCommand) return false
        if (supportsPitchControl) routeRemote(action, value)
        return true
    }

    fun setCustomSpeed(speed: Float) {
        if (sendSpeed(speed)) return
        setExactSpeed(snapRatio(speed))
    }

    fun snapRatio(value: Float): Float {
        val factor = speedIntervals / 1.5f
        return (value * factor).roundToInt() / factor
    }

    // A manually entered ratio can sit between ticks and must not snap while untouched.
    fun multiplierSteps(value: Float): Int =
        if (snapRatio(value) == value) speedIntervals - 1 else 0

    fun setExactSpeed(value: Float) {
        if (value !in 0.5f..2f || sendSpeed(value)) return
        if (effectsState.speed == value) return
        effectsState = effectsState.copy(speed = value)
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
    }

    fun togglePitchEnabled(e: Boolean) {
        if (routePitch("pitch_enabled", if (e) 1L else 0L)) return
        effectsState = effectsState.copy(isPitchEnabled = e)
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
    }

    fun linkPitch(link: Boolean) {
        if (routePitch("pitch_link", if (link) 1L else 0L)) return
        effectsState = effectsState.withPitchLink(link)
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
    }

    fun changePitch(value: Float) {
        if (value !in 0.5f..2f || routePitch("pitch", (value * 1000f).roundToInt().toLong())) return
        effectsState = effectsState.withPitch(value)
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
    }

    fun resetPlaybackRatios() {
        if (routePitch("pitch_reset", 0L)) return
        effectsState = effectsState.copy(speed = 1f, isPitchEnabled = true, fixedPitch = null)
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
    }

    fun toggle8D() {
        effectsState = effectsState.copy(is8DEnabled = !effectsState.is8DEnabled); applyEffectsAndSave()
    }

    fun setEightDSpeed(v: Float) {
        effectsState = effectsState.copy(eightDSpeed = v); applyEffectsAndSave()
    }

    fun toggleMuffled() {
        val n = !effectsState.isMuffledEnabled; effectsState =
            effectsState.copy(isMuffledEnabled = n); applyEffectsAndSave()
    }

    fun setMuffledIntensity(v: Float) {
        effectsState = effectsState.copy(muffledIntensity = v); applyEffectsAndSave()
    }

    fun toggleBassBoost() {
        val n = !effectsState.isBassBoostEnabled; effectsState =
            effectsState.copy(isBassBoostEnabled = n); applyEffectsAndSave()
    }

    fun setBassBoostIntensity(v: Float) {
        effectsState = effectsState.copy(bassBoostIntensity = v); applyEffectsAndSave()
    }

    fun toggleReverb() {
        effectsState = effectsState.copy(isReverbEnabled = !effectsState.isReverbEnabled); applyEffectsAndSave()
    }

    fun setReverbIntensity(v: Float) {
        effectsState = effectsState.copy(reverbIntensity = v); applyEffectsAndSave()
    }

    fun toggleEarrape() {
        val n = !effectsState.isEarrapeEnabled; effectsState =
            effectsState.copy(isEarrapeEnabled = n); applyEffectsAndSave()
    }

    fun toggleMono() {
        val n = !effectsState.isMonoEnabled; effectsState = effectsState.copy(isMonoEnabled = n); applyEffectsAndSave()
    }

    fun toggleNormalization(enabled: Boolean = !effectsState.isNormalizationEnabled) {
        effectsState = effectsState.copy(isNormalizationEnabled = enabled); applyEffectsAndSave()
        updateLoudnessPlan()
    }

    fun setNormalizationLevel(level: NormalizationLevel) {
        effectsState = effectsState.copy(normalizationLevel = level); applyEffectsAndSave()
    }

    fun setAmbientType(type: String) {
        effectsState = effectsState.copy(ambientType = type); applyEffectsAndSave()
    }

    fun setEarrapeIntensity(v: Float) {
        effectsState = effectsState.copy(earrapeIntensity = v); applyEffectsAndSave()
    }

    fun toggleVintageMp3() { val n = !effectsState.isVintageMp3Enabled; effectsState = effectsState.copy(isVintageMp3Enabled = n); applyEffectsAndSave() }
    fun setVintageMp3Compression(v: Float) { effectsState = effectsState.copy(vintageMp3Compression = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleVocalRemover() {
        val n = !effectsState.isVocalRemoverEnabled
        effectsState = effectsState.copy(isVocalRemoverEnabled = n)
        applyEffectsAndSave()
        if (n) {
            val track = currentTrack
            val prefs = PlayerPreferences()
            if (track != null) {
                if (com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()) {
                    if (prefs.karaokeEngineMode != com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER) {
                        prefs.karaokeEngineMode = com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER
                    }
                    if (com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasStem(track.id)) {
                        com.alananasss.kittytune.core.Toaster.show(str("karaoke_stem_active_toast"))
                    } else {
                        com.alananasss.kittytune.core.Toaster.show(str("karaoke_processing_cool_toast"))
                    }
                }
                checkAndTriggerKaraokeSeparation(track, force = true)
            }
        }
    }
    fun setVocalRemoverLevel(v: Float) { effectsState = effectsState.copy(vocalRemoverLevel = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    /**
     * The stem mixer (tester's list, 95): separates [track] into its four parts when the mixer is on, from where the
     * listener is, so the mixer has something to play within seconds. Same sources as the karaoke separation.
     */
    private fun wantsStemSeparation(): Boolean =
        StemMixer.enabled || (StemMixer.transitionsEnabled && playerPrefs.getAutomixEnabled())

    fun setStemMixerEnabled(enabled: Boolean) {
        StemMixer.enabled = enabled
        if (enabled) ensureStemsFor()
        else if (!wantsStemSeparation()) StemSeparator.cancel()
    }

    fun setStemTransitionsEnabled(enabled: Boolean) {
        StemMixer.setTransitions(enabled)
        if (enabled) {
            if (!StemSeparator.isModelReady()) StemSeparator.downloadModel()
            ensureStemsFor()
        } else if (!wantsStemSeparation()) StemSeparator.cancel()
    }

    fun ensureStemsFor(track: Track? = currentTrack) {
        val t = track ?: return
        if (!wantsStemSeparation() || !StemSeparator.isModelReady()) return
        val isCurrent = t.id == currentTrack?.id
        val startMs = if (isCurrent) currentPosition else 0L
        val item = MusicManager.player.currentMediaItem
        val rendererUrl = if (isCurrent && item?.track?.playbackKey() == t.playbackKey()) {
            val engineUrl = MusicManager.player.activeEngine.currentUrl
            listOfNotNull(item?.uri, engineUrl).firstOrNull {
                it.startsWith("http") || it.startsWith("file:") || java.io.File(it).exists()
            }
        } else null
        // Once the playing song is separated, the next one of the queue follows, so it plays mixed from its start.
        StemSeparator.onReady = { doneKey ->
            viewModelScope.launch(Dispatchers.Main) {
                if (doneKey != MusicManager.player.activeEngine.stemTrackKey()) return@launch
                _queue.getOrNull(currentQueueIndex + 1)?.takeIf { it.id != doneKey.trackId }?.let { next ->
                    ensureStemsFor(next)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            // The player's own source only stands for the song it is playing.
            val localFile = com.alananasss.kittytune.data.DownloadManager.getLocalTrack(t.id)
                ?.takeIf { it.matchesPlayback(t) }?.localAudioPath?.takeIf { java.io.File(it).exists() }
            val url = if (t.source == "local") rendererUrl ?: localFile else
                com.alananasss.kittytune.data.cache.AudioCache.lookup(t)?.absolutePath
                    ?: localFile
                    ?: rendererUrl
                    ?: com.alananasss.kittytune.data.StreamResolver.cachedStreamUrl(t)
                    ?: com.alananasss.kittytune.data.StreamResolver.resolveStream(t)
            if (url.isNullOrEmpty()) return@launch
            withContext(Dispatchers.Main) {
                val relevant = t.playbackKey() == currentTrack?.playbackKey() ||
                    t.playbackKey() == _queue.getOrNull(currentQueueIndex + 1)?.playbackKey()
                if (relevant && wantsStemSeparation()) {
                    StemSeparator.ensure(t, url, MusicManager.player.buildHeaders(t), startMs)
                }
            }
        }
    }

    fun checkAndTriggerKaraokeSeparation(track: Track, force: Boolean = false, requireVocalStem: Boolean = false) {
        ensureStemsFor(track)
        val prefs = PlayerPreferences()
        val isModelReady = com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()
        val isVocalEffectActive = effectsState.isVocalRemoverEnabled || effectsState.isVocalBoostEnabled
        // Only when something uses the parts: the separation keeps the GPU busy for the whole song, and doing it
        // for every song played "just in case" made the whole computer crawl.
        val shouldTrigger = isModelReady && (force || isVocalEffectActive)
        val needVocals = requireVocalStem || effectsState.isVocalBoostEnabled
        if (!shouldTrigger) {
            // Nothing uses the parts any more (the song changed, or the vocal effect was turned off): a separation
            // still running for another song would only keep the GPU busy for nothing.
            val km = com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager
            if (km.processingTrackId != null && km.processingTrackId != track.id) km.cancelSeparation()
        }
        if (shouldTrigger) {
            if (prefs.karaokeEngineMode != com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER) {
                prefs.karaokeEngineMode = com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER
            }
            viewModelScope.launch(Dispatchers.IO) {
                // 1. Check local cache and download first (instant, offline, zero latency)
                var url: String? = com.alananasss.kittytune.data.cache.AudioCache.lookup(track)?.absolutePath
                if (url == null) {
                    url = com.alananasss.kittytune.data.DownloadManager.getLocalTrack(track.id)?.takeIf { it.matchesPlayback(track) }?.localAudioPath?.takeIf { java.io.File(it).exists() }
                }
                if (url == null) {
                    val mediaItem = MusicManager.player.currentMediaItem
                    url = mediaItem?.uri?.takeIf {
                        it.startsWith("http://") || it.startsWith("https://") || it.startsWith("file:") || java.io.File(it).exists()
                    }
                }
                if (url == null) {
                    url = MusicManager.player.activeEngine.currentUrl?.takeIf {
                        it.startsWith("http://") || it.startsWith("https://") || it.startsWith("file:") || java.io.File(it).exists()
                    }
                }
                if (url == null) {
                    url = com.alananasss.kittytune.data.StreamResolver.cachedStreamUrl(track)
                        ?: com.alananasss.kittytune.data.StreamResolver.resolveStream(track)
                }
                if (!url.isNullOrEmpty()) {
                    val headers = MusicManager.player.buildHeaders(track)
                    com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.triggerAutoSeparationIfNeeded(
                        track = track,
                        audioSourceUrl = url,
                        headers = headers,
                        force = force,
                        requireVocalStem = needVocals,
                        onCompleted = { trackId ->
                            MusicManager.onKaraokeStemReady(trackId)
                            if (currentTrack?.id == trackId) {
                                if (effectsState.isVocalRemoverEnabled) {
                                    com.alananasss.kittytune.core.Toaster.show(str("karaoke_separation_complete_toast"))
                                } else if (effectsState.isVocalBoostEnabled) {
                                    com.alananasss.kittytune.core.Toaster.show(str("karaoke_stem_vocal_ready"))
                                }
                            }
                        }
                    )
                } else {
                    com.alananasss.kittytune.utils.Logger.w("PlayerViewModel", "checkAndTriggerKaraokeSeparation: could not resolve URL for track ${track.id}")
                    com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.reportSeparationError(track.id, "Source audio inaccessible")
                }
            }
        }
    }

    fun toggleVocalBoost() {
        val n = !effectsState.isVocalBoostEnabled
        effectsState = effectsState.copy(isVocalBoostEnabled = n)
        applyEffectsAndSave()
        if (n) {
            val track = currentTrack
            val prefs = PlayerPreferences()
            if (track != null) {
                if (com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()) {
                    if (prefs.karaokeEngineMode != com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER) {
                        prefs.karaokeEngineMode = com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER
                    }
                    if (com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasVocalStem(track.id)) {
                        com.alananasss.kittytune.core.Toaster.show(str("karaoke_stem_vocal_ready"))
                    } else {
                        com.alananasss.kittytune.core.Toaster.show(str("karaoke_processing_cool_toast"))
                    }
                }
                checkAndTriggerKaraokeSeparation(track, force = true, requireVocalStem = true)
            }
        }
    }
    fun setVocalBoostIntensity(v: Float) { effectsState = effectsState.copy(vocalBoostIntensity = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleFlanger() { val n = !effectsState.isFlangerEnabled; effectsState = effectsState.copy(isFlangerEnabled = n); applyEffectsAndSave() }
    fun setFlangerIntensity(v: Float) { effectsState = effectsState.copy(flangerIntensity = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setFlangerSpeed(v: Float) { effectsState = effectsState.copy(flangerSpeed = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun togglePartyNextDoor() { val n = !effectsState.isPartyNextDoorEnabled; effectsState = effectsState.copy(isPartyNextDoorEnabled = n); applyEffectsAndSave() }
    fun setPartyNextDoorIsolation(v: Float) { effectsState = effectsState.copy(partyNextDoorIsolation = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setPartyNextDoorReverb(v: Float) { effectsState = effectsState.copy(partyNextDoorReverb = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setPartyNextDoorBassRumble(v: Float) { effectsState = effectsState.copy(partyNextDoorBassRumble = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleSuperWide() { val n = !effectsState.isSuperWideEnabled; effectsState = effectsState.copy(isSuperWideEnabled = n); applyEffectsAndSave() }
    fun setSuperWideWidth(v: Float) { effectsState = effectsState.copy(superWideWidth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setSuperWideDepth(v: Float) { effectsState = effectsState.copy(superWideDepth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleVinylLoFi() { val n = !effectsState.isVinylLoFiEnabled; effectsState = effectsState.copy(isVinylLoFiEnabled = n); applyEffectsAndSave() }
    fun setVinylCrackles(v: Float) { effectsState = effectsState.copy(vinylCrackles = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setVinylFlutter(v: Float) { effectsState = effectsState.copy(vinylFlutter = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun togglePhaser() { val n = !effectsState.isPhaserEnabled; effectsState = effectsState.copy(isPhaserEnabled = n); applyEffectsAndSave() }
    fun setPhaserSpeed(v: Float) { effectsState = effectsState.copy(phaserSpeed = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setPhaserFeedback(v: Float) { effectsState = effectsState.copy(phaserFeedback = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleMegaphone() { val n = !effectsState.isMegaphoneEnabled; effectsState = effectsState.copy(isMegaphoneEnabled = n); applyEffectsAndSave() }
    fun setMegaphoneTone(v: Float) { effectsState = effectsState.copy(megaphoneTone = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setMegaphoneDrive(v: Float) { effectsState = effectsState.copy(megaphoneDrive = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleRobotVocoder() { val n = !effectsState.isRobotVocoderEnabled; effectsState = effectsState.copy(isRobotVocoderEnabled = n); applyEffectsAndSave() }
    fun setRobotFrequency(v: Float) { effectsState = effectsState.copy(robotFrequency = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setRobotMix(v: Float) { effectsState = effectsState.copy(robotMix = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleChorus() { val n = !effectsState.isChorusEnabled; effectsState = effectsState.copy(isChorusEnabled = n); applyEffectsAndSave() }
    fun setChorusRate(v: Float) { effectsState = effectsState.copy(chorusRate = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setChorusDepth(v: Float) { effectsState = effectsState.copy(chorusDepth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleUnderwater() { val n = !effectsState.isUnderwaterEnabled; effectsState = effectsState.copy(isUnderwaterEnabled = n); applyEffectsAndSave() }
    fun setUnderwaterDepth(v: Float) { effectsState = effectsState.copy(underwaterDepth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setUnderwaterBubbles(v: Float) { effectsState = effectsState.copy(underwaterBubbles = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleTranceGate() { val n = !effectsState.isTranceGateEnabled; effectsState = effectsState.copy(isTranceGateEnabled = n); applyEffectsAndSave() }
    fun setTranceGateSpeed(v: Float) { effectsState = effectsState.copy(tranceGateSpeed = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setTranceGatePattern(v: Float) { effectsState = effectsState.copy(tranceGatePattern = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setTranceGateMix(v: Float) { effectsState = effectsState.copy(tranceGateMix = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun togglePingPongDelay() { val n = !effectsState.isPingPongDelayEnabled; effectsState = effectsState.copy(isPingPongDelayEnabled = n); applyEffectsAndSave() }
    fun setPingPongDelayTime(v: Float) { effectsState = effectsState.copy(pingPongDelayTime = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setPingPongFeedback(v: Float) { effectsState = effectsState.copy(pingPongFeedback = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleChiptune() { val n = !effectsState.isChiptuneEnabled; effectsState = effectsState.copy(isChiptuneEnabled = n); applyEffectsAndSave() }
    fun setChiptuneBits(v: Float) { effectsState = effectsState.copy(chiptuneBits = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setChiptuneSampleRate(v: Float) { effectsState = effectsState.copy(chiptuneSampleRate = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleShimmerReverb() { val n = !effectsState.isShimmerReverbEnabled; effectsState = effectsState.copy(isShimmerReverbEnabled = n); applyEffectsAndSave() }
    fun setShimmerSize(v: Float) { effectsState = effectsState.copy(shimmerSize = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setShimmerMix(v: Float) { effectsState = effectsState.copy(shimmerMix = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleRotarySpeaker() { val n = !effectsState.isRotarySpeakerEnabled; effectsState = effectsState.copy(isRotarySpeakerEnabled = n); applyEffectsAndSave() }
    fun setRotarySpeed(v: Float) { effectsState = effectsState.copy(rotarySpeed = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setRotaryDepth(v: Float) { effectsState = effectsState.copy(rotaryDepth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleTapeSaturation() { val n = !effectsState.isTapeSaturationEnabled; effectsState = effectsState.copy(isTapeSaturationEnabled = n); applyEffectsAndSave() }
    fun setTapeWarmth(v: Float) { effectsState = effectsState.copy(tapeWarmth = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setTapeExciter(v: Float) { effectsState = effectsState.copy(tapeExciter = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleSubOctaver() { val n = !effectsState.isSubOctaverEnabled; effectsState = effectsState.copy(isSubOctaverEnabled = n); applyEffectsAndSave() }
    fun setSubOctaverLevel(v: Float) { effectsState = effectsState.copy(subOctaverLevel = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setSubOctaverCutoff(v: Float) { effectsState = effectsState.copy(subOctaverCutoff = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleEmptyMall() { val n = !effectsState.isEmptyMallEnabled; effectsState = effectsState.copy(isEmptyMallEnabled = n); applyEffectsAndSave() }
    fun setEmptyMallDistance(v: Float) { effectsState = effectsState.copy(emptyMallDistance = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setEmptyMallReverb(v: Float) { effectsState = effectsState.copy(emptyMallReverb = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleGramophone() { val n = !effectsState.isGramophoneEnabled; effectsState = effectsState.copy(isGramophoneEnabled = n); applyEffectsAndSave() }
    fun setGramophoneAge(v: Float) { effectsState = effectsState.copy(gramophoneAge = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setGramophoneHorn(v: Float) { effectsState = effectsState.copy(gramophoneHorn = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleReverseEcho() { val n = !effectsState.isReverseEchoEnabled; effectsState = effectsState.copy(isReverseEchoEnabled = n); applyEffectsAndSave() }
    fun setReverseEchoTime(v: Float) { effectsState = effectsState.copy(reverseEchoTime = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setReverseEchoFeedback(v: Float) { effectsState = effectsState.copy(reverseEchoFeedback = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleStadium() { val n = !effectsState.isStadiumEnabled; effectsState = effectsState.copy(isStadiumEnabled = n); applyEffectsAndSave() }
    fun setStadiumSize(v: Float) { effectsState = effectsState.copy(stadiumSize = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setStadiumAtmosphere(v: Float) { effectsState = effectsState.copy(stadiumAtmosphere = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleWalkman() { val n = !effectsState.isWalkmanEnabled; effectsState = effectsState.copy(isWalkmanEnabled = n); applyEffectsAndSave() }
    fun setWalkmanDrive(v: Float) { effectsState = effectsState.copy(walkmanDrive = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setWalkmanHiss(v: Float) { effectsState = effectsState.copy(walkmanHiss = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleAsmrVocal() { val n = !effectsState.isAsmrVocalEnabled; effectsState = effectsState.copy(isAsmrVocalEnabled = n); applyEffectsAndSave() }
    fun setAsmrProximity(v: Float) { effectsState = effectsState.copy(asmrProximity = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setAsmrAir(v: Float) { effectsState = effectsState.copy(asmrAir = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    fun toggleNightDrive() { val n = !effectsState.isNightDriveEnabled; effectsState = effectsState.copy(isNightDriveEnabled = n); applyEffectsAndSave() }
    fun setNightDriveCabin(v: Float) { effectsState = effectsState.copy(nightDriveCabin = v.coerceIn(0f, 1f)); applyEffectsAndSave() }
    fun setNightDriveRoad(v: Float) { effectsState = effectsState.copy(nightDriveRoad = v.coerceIn(0f, 1f)); applyEffectsAndSave() }

    var pinnedAudioFx by mutableStateOf(
        // The stem mixer (tester's list, 95) is put in the grid once, last, so it can be found; moved or removed
        // after that, it stays where the listener put it.
        playerPrefs.getPinnedAudioFx().let { pinned ->
            if (com.alananasss.kittytune.core.Prefs.getBoolean("stem_mixer_pinned_once", false) || "stem_mixer" in pinned) pinned
            else (pinned + "stem_mixer").also {
                com.alananasss.kittytune.core.Prefs.putBoolean("stem_mixer_pinned_once", true)
                playerPrefs.setPinnedAudioFx(it)
            }
        }
    )
        private set

    /** Why a name cannot be used for a preset, or null when it can. [except] is the preset being renamed. */
    fun audioFxPresetNameError(name: String, except: String? = null): AudioFxPresetNameError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> AudioFxPresetNameError.EMPTY
            trimmed.length > AudioFxPreset.MAX_NAME_LENGTH -> AudioFxPresetNameError.TOO_LONG
            audioFxPresets.keys.any { it.equals(trimmed, ignoreCase = true) && !it.equals(except, ignoreCase = false) } ->
                AudioFxPresetNameError.TAKEN
            else -> null
        }
    }

    /** Saves the current sound under [name]. It plays already, so it is the active preset from now on. */
    fun saveAudioFxPreset(name: String, preset: AudioFxPreset = currentAudioFxPreset): Boolean {
        val trimmedName = name.trim()
        if (audioFxPresetNameError(trimmedName) != null) return false
        storeAudioFxPresets(audioFxPresets + (trimmedName to preset.portable()))
        return true
    }

    /** Renames a preset in place, keeping its position, and keeps it active when it was. */
    fun renameAudioFxPreset(name: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (name !in audioFxPresets || audioFxPresetNameError(trimmed, except = name) != null) return false
        if (trimmed == name) return true
        storeAudioFxPresets(audioFxPresets.entries.associate { (key, value) -> (if (key == name) trimmed else key) to value })
        audioFxPresetActivation?.takeIf { it.name == name }?.let { updateAudioFxPresetActivation(it.copy(name = trimmed)) }
        return true
    }

    /** Replaces a preset's sound with what is playing now. */
    fun updateAudioFxPreset(name: String): Boolean {
        if (name !in audioFxPresets) return false
        val activation = audioFxPresetActivation
        storeAudioFxPresets(audioFxPresets + (name to currentAudioFxPreset.portable()))
        // Turning it off later should still go back to what played before the presets, not to itself.
        if (activation != null && activation.name != name) updateAudioFxPresetActivation(activation.copy(name = name))
        return true
    }

    fun deleteAudioFxPreset(name: String) {
        if (name !in audioFxPresets) return
        storeAudioFxPresets(audioFxPresets - name)
        clearModifiedAudioFxPreset()
    }

    private fun storeAudioFxPresets(presets: Map<String, AudioFxPreset>) {
        playerPrefs.saveAudioFxPresets(presets)
        audioFxPresets = presets
    }

    /**
     * Turns a preset on, or off when it is what plays now. Off goes back to what played before the first
     * preset of the sequence, or to no effects when that is unknown (a preset saved from the current sound).
     * Returns false when the result needs the loud-volume warning first; nothing changes then.
     */
    fun toggleAudioFxPreset(name: String): Boolean {
        val preset = audioFxPresets[name] ?: return true
        val current = currentAudioFxPreset
        val isOn = preset == current.portable()
        val activation = audioFxPresetActivation?.takeIf { audioFxPresets[it.name] == current.portable() }
        val target = if (isOn) activation?.previous ?: AudioFxPreset.neutral(current) else preset
        if (target.effects.isEarrapeEnabled && !hasSeenEarrapeWarning()) return false
        if (uiPlaybackSpeed != target.effects.speed) {
            sendSpeed(target.effects.speed)
        }

        effectsState = target.effects
        equalizerState = target.equalizer
        // Switching presets keeps the settings from before the first preset in this sequence.
        updateAudioFxPresetActivation(
            if (isOn) null else AudioFxPresetActivation(name, activation?.previous ?: current)
        )
        applyEqualizerAndSave()
        applyEffectsAndSave()
        ConnectManager.publish(connectSnapshot())
        return true
    }

    private fun clearModifiedAudioFxPreset() {
        val activation = audioFxPresetActivation ?: return
        if (audioFxPresets[activation.name] != currentAudioFxPreset.portable()) updateAudioFxPresetActivation(null)
    }

    private fun updateAudioFxPresetActivation(activation: AudioFxPresetActivation?) {
        audioFxPresetActivation = activation
        playerPrefs.saveAudioFxPresetActivation(activation)
    }

    fun disableEffects(fxIds: Collection<String>) {
        if (fxIds.isEmpty()) return
        var state = effectsState
        var changed = false
        for (fxId in fxIds) {
            val updated = when (fxId) {
                "bass_boost" -> if (state.isBassBoostEnabled) state.copy(isBassBoostEnabled = false) else null
                "sub_octaver" -> if (state.isSubOctaverEnabled) state.copy(isSubOctaverEnabled = false) else null
                "tape_saturation" -> if (state.isTapeSaturationEnabled) state.copy(isTapeSaturationEnabled = false) else null
                "vocal_boost" -> if (state.isVocalBoostEnabled) state.copy(isVocalBoostEnabled = false) else null
                "vocal_remover" -> if (state.isVocalRemoverEnabled) state.copy(isVocalRemoverEnabled = false) else null
                "normalization" -> if (state.isNormalizationEnabled) state.copy(isNormalizationEnabled = false) else null
                "earrape" -> if (state.isEarrapeEnabled) state.copy(isEarrapeEnabled = false) else null
                "eight_d" -> if (state.is8DEnabled) state.copy(is8DEnabled = false) else null
                "super_wide" -> if (state.isSuperWideEnabled) state.copy(isSuperWideEnabled = false) else null
                "chorus" -> if (state.isChorusEnabled) state.copy(isChorusEnabled = false) else null
                "flanger" -> if (state.isFlangerEnabled) state.copy(isFlangerEnabled = false) else null
                "phaser" -> if (state.isPhaserEnabled) state.copy(isPhaserEnabled = false) else null
                "ping_pong" -> if (state.isPingPongDelayEnabled) state.copy(isPingPongDelayEnabled = false) else null
                "reverse_echo" -> if (state.isReverseEchoEnabled) state.copy(isReverseEchoEnabled = false) else null
                "reverb" -> if (state.isReverbEnabled) state.copy(isReverbEnabled = false) else null
                "shimmer_reverb" -> if (state.isShimmerReverbEnabled) state.copy(isShimmerReverbEnabled = false) else null
                "stadium" -> if (state.isStadiumEnabled) state.copy(isStadiumEnabled = false) else null
                "rotary_speaker" -> if (state.isRotarySpeakerEnabled) state.copy(isRotarySpeakerEnabled = false) else null
                "asmr_vocal" -> if (state.isAsmrVocalEnabled) state.copy(isAsmrVocalEnabled = false) else null
                "mono" -> if (state.isMonoEnabled) state.copy(isMonoEnabled = false) else null
                "rain" -> if (state.isRainEnabled) state.copy(isRainEnabled = false) else null
                "underwater" -> if (state.isUnderwaterEnabled) state.copy(isUnderwaterEnabled = false) else null
                "empty_mall" -> if (state.isEmptyMallEnabled) state.copy(isEmptyMallEnabled = false) else null
                "party_next_door" -> if (state.isPartyNextDoorEnabled) state.copy(isPartyNextDoorEnabled = false) else null
                "night_drive" -> if (state.isNightDriveEnabled) state.copy(isNightDriveEnabled = false) else null
                "muffled" -> if (state.isMuffledEnabled) state.copy(isMuffledEnabled = false) else null
                "cassette_walkman" -> if (state.isWalkmanEnabled) state.copy(isWalkmanEnabled = false) else null
                "vinyl_lofi" -> if (state.isVinylLoFiEnabled) state.copy(isVinylLoFiEnabled = false) else null
                "gramophone" -> if (state.isGramophoneEnabled) state.copy(isGramophoneEnabled = false) else null
                "vintage_mp3" -> if (state.isVintageMp3Enabled) state.copy(isVintageMp3Enabled = false) else null
                "chiptune" -> if (state.isChiptuneEnabled) state.copy(isChiptuneEnabled = false) else null
                "megaphone" -> if (state.isMegaphoneEnabled) state.copy(isMegaphoneEnabled = false) else null
                "robot_vocoder" -> if (state.isRobotVocoderEnabled) state.copy(isRobotVocoderEnabled = false) else null
                "trance_gate" -> if (state.isTranceGateEnabled) state.copy(isTranceGateEnabled = false) else null
                else -> null
            }
            if (updated != null) {
                state = updated
                changed = true
            }
        }
        if (changed) {
            effectsState = state
            applyEffectsAndSave()
            ConnectManager.publish(connectSnapshot())
        }
    }

    fun disableEffect(fxId: String) {
        disableEffects(listOf(fxId))
    }

    fun togglePinAudioFx(fxId: String): Boolean {
        val pinned = pinnedAudioFx
        updatePinnedAudioFx(if (fxId in pinned) pinned - fxId else pinned + fxId)
        return true
    }

    /**
     * Sets which effects the grid shows, in order. Only the grid changes: an effect taken off it keeps
     * playing, and stays on in the full list, where it can be turned off.
     */
    fun updatePinnedAudioFx(fxIds: List<String>) {
        storePinnedAudioFx(fxIds.filterNot(AudioFxPreset::isTileId).distinct())
    }

    private fun storePinnedAudioFx(fxIds: List<String>) {
        pinnedAudioFx = fxIds
        playerPrefs.setPinnedAudioFx(fxIds)
    }

    fun resetPinnedAudioFx() {
        updatePinnedAudioFx(PlayerPreferences.DEFAULT_PINNED_AUDIO_FX)
    }

    fun isAudioFxPinned(fxId: String): Boolean = pinnedAudioFx.contains(fxId)

    fun hasSeenEarrapeWarning(): Boolean = playerPrefs.hasSeenEarrapeWarning()
    fun setHasSeenEarrapeWarning(seen: Boolean) {
        playerPrefs.setHasSeenEarrapeWarning(seen)
    }

    fun resetAllEffects() {
        equalizerState = EqualizerState()
        applyEqualizerAndSave()
        effectsState = AudioEffectsState(
            speed = effectsState.speed,
            isPitchEnabled = effectsState.isPitchEnabled,
            fixedPitch = effectsState.fixedPitch,
            ambientType = effectsState.ambientType
        )
        applyEffectsAndSave()
    }

    private var effectSaveJob: Job? = null

    private fun applyEffectsAndSave() {
        clearModifiedAudioFxPreset()
        MusicManager.applyEffects(effectsState)
        if (!isRemotePlayback) {
            mprisService?.updateRate(effectsState.speed.toDouble())
            updateNativeMedia()
        }
        updateDiscordPresence()
        val snapshot = effectsState
        effectSaveJob?.cancel()
        effectSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(150)
            playerPrefs.saveEffects(snapshot)
        }
    }

    private var equalizerSaveJob: Job? = null

    private fun applyEqualizerAndSave() {
        clearModifiedAudioFxPreset()
        MusicManager.applyEqualizer(equalizerState)
        updateDiscordPresence()
        val snapshot = equalizerState
        equalizerSaveJob?.cancel()
        equalizerSaveJob = viewModelScope.launch(Dispatchers.IO) {
            // Dragging a band produces one state per pixel; only the resting value needs to reach disk.
            delay(250)
            playerPrefs.saveEqualizerState(snapshot)
        }
    }

    fun toggleEqualizer() {
        equalizerState = equalizerState.copy(isEnabled = !equalizerState.isEnabled)
        applyEqualizerAndSave()
    }

    fun setEqualizerBand(bandIndex: Int, gainDb: Float) {
        val gain = gainDb.coerceIn(-12f, 12f)
        if (bandIndex !in equalizerState.bandGainsDb.indices || equalizerState.bandGainsDb[bandIndex] == gain) return
        val currentGains = equalizerState.bandGainsDb.toMutableList()
        currentGains[bandIndex] = gain
        equalizerState = equalizerState.copy(
            isEnabled = true,
            bandGainsDb = currentGains,
            selectedPreset = "Custom",
            autoProfileId = null,
            autoProfileName = null,
            autoProfileSource = null,
            autoProfileDeviceKey = null,
            autoProfileDeviceName = null,
        )
        applyEqualizerAndSave()
    }

    fun setEqualizerPreamp(preampDb: Float) {
        val gain = preampDb.coerceIn(-12f, 12f)
        if (equalizerState.preampDb == gain) return
        equalizerState = equalizerState.copy(
            isEnabled = true,
            preampDb = gain, selectedPreset = "Custom",
            autoProfileId = null, autoProfileName = null, autoProfileSource = null,
            autoProfileDeviceKey = null, autoProfileDeviceName = null,
        )
        applyEqualizerAndSave()
    }

    fun applyEqualizerPreset(preset: EqualizerPreset) {
        equalizerState = equalizerState.copy(
            bandGainsDb = preset.bandGainsDb,
            preampDb = preset.preampDb,
            selectedPreset = preset.name,
            autoProfileId = null,
            autoProfileName = null,
            autoProfileSource = null,
            autoProfileDeviceKey = null,
            autoProfileDeviceName = null,
        )
        applyEqualizerAndSave()
    }

    fun resetEqualizer() = applyEqualizerPreset(EqualizerPresets.Flat)

    fun applyAutoEqProfile(data: AutoEqProfileData, device: ConnectedHeadphone?) {
        equalizerState = equalizerState.copy(
            isEnabled = true,
            bandGainsDb = data.gainsDb,
            preampDb = data.preampDb,
            selectedPreset = data.profile.name,
            autoProfileId = data.profile.id,
            autoProfileName = data.profile.name,
            autoProfileSource = data.profile.attribution,
            autoProfileDeviceKey = device?.key,
            autoProfileDeviceName = device?.name,
        )
        applyEqualizerAndSave()
        if (device != null) {
            playerPrefs.saveEqProfileForDevice(
                SavedEqProfile(
                    profileId = data.profile.id,
                    profileName = data.profile.name,
                    source = data.profile.attribution,
                    deviceKey = device.key,
                    deviceName = device.name,
                    gainsDb = data.gainsDb,
                    preampDb = data.preampDb,
                )
            )
            lastAutoEqDeviceKey = device.key
        }
    }

    fun removeAutoEqProfile(deviceKey: String? = null) {
        val key = deviceKey ?: equalizerState.autoProfileDeviceKey
        if (!key.isNullOrBlank()) playerPrefs.clearSavedEqProfileForDevice(key)
        applyEqualizerPreset(EqualizerPresets.Flat)
    }

    fun setAutoEqAutoApply(enabled: Boolean) {
        autoEqAutoApplyEnabled = enabled
        playerPrefs.setAutoEqAutoApply(enabled)
        if (enabled) {
            lastAutoEqDeviceKey = null
            maybeRestoreAutoEq(connectedHeadphone)
        }
    }

    fun refreshConnectedHeadphone() {
        viewModelScope.launch {
            val device = HeadphoneDetector.refresh()
            connectedHeadphone = device
            maybeRestoreAutoEq(device)
        }
    }

    /**
     * Reopens the AutoEq profile remembered for this pair. It is deliberately keyed by the model
     * name, so the same profile follows the headset from a 3.5 mm jack to USB or Bluetooth.
     */
    private fun maybeRestoreAutoEq(device: ConnectedHeadphone?) {
        if (device == null) {
            lastAutoEqDeviceKey = null
            return
        }
        if (device.key == lastAutoEqDeviceKey) return
        lastAutoEqDeviceKey = device.key
        if (!autoEqAutoApplyEnabled) return
        val saved = playerPrefs.getSavedEqProfileForDevice(device.key) ?: return
        if (equalizerState.isEnabled &&
            equalizerState.autoProfileId == saved.profileId &&
            equalizerState.autoProfileDeviceKey == device.key
        ) return
        equalizerState = equalizerState.copy(
            isEnabled = true,
            bandGainsDb = saved.gainsDb,
            preampDb = saved.preampDb,
            selectedPreset = saved.profileName,
            autoProfileId = saved.profileId,
            autoProfileName = saved.profileName,
            autoProfileSource = saved.source,
            autoProfileDeviceKey = device.key,
            autoProfileDeviceName = device.name,
        )
        applyEqualizerAndSave()
        viewModelScope.launch { _uiEvent.emit(str("equalizer_auto_restored", saved.profileName)) }
    }

    fun showTrackOptions(track: Track, playlistContextId: Long? = null, fromPlayer: Boolean = false, queueIndex: Int? = null) {
        menuContextQueueIndex = queueIndex
        trackForMenu = track; menuContextPlaylistId = playlistContextId; isMenuContextFromPlayer =
            fromPlayer; showMenuSheet = true
    }

    /** Desktop right-click on a playlist card = the Android playlist 3-dot sheet. */
    fun showPlaylistOptions(playlist: Playlist) {
        playlistForMenu = playlist; showPlaylistMenuSheet = true
    }

    fun sharePlaylist(playlist: Playlist) {
        // Desktop "share" = the copy dialog for a SoundCloud playlist, the plain link otherwise.
        com.alananasss.kittytune.ui.share.CopyLink.request(
            com.alananasss.kittytune.ui.share.CopyLink.shareableOf(playlist),
            playlist.permalinkUrl ?: "https://soundcloud.com/playlists/${playlist.id}",
        )
        showPlaylistMenuSheet = false
    }

    fun prepareBulkAdd(tracks: List<Track>) {
        tracksToAddInBulk = tracks; trackForMenu = null; showAddToPlaylistSheet = true
    }

    private val accountForQuickAdd: Long
        get() = if (TokenManager.isGuestMode()) 0L else TokenManager.activeAccountId()

    /** Adds [track] to the playlist the last one went to, or asks which one when there is none to reuse. */
    fun startAddToPlaylist(track: Track) {
        showMenuSheet = false
        val target = quickAddPlaylist.current(accountForQuickAdd)
            ?.takeIf { it.id !in DownloadManager.deletedPlaylistIds.value }
        if (target != null) {
            // The playlist may have been renamed since.
            val title = userPlaylists.firstOrNull { it.id == target.id }?.title ?: target.title
            addToPlaylist(target.id, track, title)
        } else {
            askPlaylistFor(track)
        }
    }

    private fun askPlaylistFor(track: Track) {
        tracksToAddInBulk = null
        trackForMenu = track
        showAddToPlaylistSheet = true
    }

    fun addToPlaylist(playlistId: Long, track: Track, playlistTitle: String) {
        val moved = noticeToMove?.takeIf { it.track.id == track.id }
        showAddToPlaylistSheet = false
        quickAddPlaylist.remember(playlistId, playlistTitle, accountForQuickAdd)
        viewModelScope.launch {
            if (moved?.playlistId == playlistId) return@launch
            val alreadyThere = DownloadManager.isTrackInPlaylist(playlistId, track.id)
            val added = DownloadManager.addTrackToPlaylist(playlistId, track)
            val notice = PlaylistAddNotice(track, playlistId, playlistTitle, alreadyThere, ++playlistAddCount, added)
            trackRemovalNotice = null
            playlistAddNotice = notice
            if (moved != null) launch { undoPlaylistAdd(moved) }
            if (track.id !in added.await() && playlistAddNotice == notice) {
                playlistAddNotice = notice.copy(alreadyThere = true)
            }
        }
    }

    /** Only what that add put there: a track that was already in the playlist stays. */
    private suspend fun undoPlaylistAdd(notice: PlaylistAddNotice) {
        if (notice.track.id in notice.added.await()) {
            DownloadManager.removeTrackFromPlaylist(notice.playlistId, notice.track.id)
        }
    }

    fun changePlaylistOfNotice() {
        val notice = playlistAddNotice ?: return
        playlistAddNotice = null
        askPlaylistFor(notice.track)
        noticeToMove = notice
    }

    /** Takes [track] out of [playlistId] and offers to undo it. */
    fun removeFromPlaylist(playlistId: Long, track: Track, syncToCloud: Boolean = true) {
        playlistAddNotice = null
        val removal = DownloadManager.removeTrackFromPlaylist(playlistId, track.id, syncToCloud)
        val notice = com.alananasss.kittytune.data.TrackRemovalNotice(track, removal, ++trackRemovalCount)
        trackRemovalNotice = notice
    }

    fun undoTrackRemoval() {
        val notice = trackRemovalNotice ?: return
        trackRemovalNotice = null
        DownloadManager.undoTrackRemoval(notice.removal, notice.track)
    }

    fun hideTrackRemovalNotice(notice: com.alananasss.kittytune.data.TrackRemovalNotice) {
        if (trackRemovalNotice?.number == notice.number) trackRemovalNotice = null
    }

    fun hidePlaylistAddNotice(notice: PlaylistAddNotice) {
        if (playlistAddNotice?.number == notice.number) playlistAddNotice = null
    }

    private fun stopQuickAdding(playlistId: Long) {
        quickAddPlaylist.forget(playlistId)
        if (playlistAddNotice?.playlistId == playlistId) playlistAddNotice = null
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>, playlistTitle: String) {
        quickAddPlaylist.remember(playlistId, playlistTitle, accountForQuickAdd)
        DownloadManager.addTracksToPlaylistBulk(playlistId, tracks)
        viewModelScope.launch {
            showAddToPlaylistSheet = false
            emitUiEvent(str("success_generic"))
        }
    }

    fun createAndAddToPlaylist(name: String, track: Track) {
        viewModelScope.launch {
            val id = createPlaylistOrReport(name) ?: return@launch
            addToPlaylist(id, track, name)
        }
    }

    fun createAndAddTracksToPlaylist(name: String, tracks: List<Track>) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = createPlaylistOrReport(name) ?: return@launch
            DownloadManager.addTracksToPlaylistBulk(id, tracks)
            withContext(Dispatchers.Main) {
                quickAddPlaylist.remember(id, name, accountForQuickAdd)
                showAddToPlaylistSheet = false
                emitUiEvent(str("success_generic"))
            }
        }
    }

    /** Signed in, a playlist SoundCloud refused is not made at all: the user is told and nothing is added. */
    private suspend fun createPlaylistOrReport(name: String): Long? = try {
        withContext(Dispatchers.IO) { DownloadManager.createUserPlaylist(name) }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.e("PlayerVM", "Playlist creation failed", e)
        withContext(Dispatchers.Main) {
            emitUiEvent(
                str(
                    if ((e as? DownloadManager.PlaylistCreateException)?.blockedBySoundCloud == true) "lib_playlist_create_blocked_sc"
                    else "lib_playlist_create_failed_sc"
                )
            )
        }
        null
    }

    fun toggleTrackLike(track: Track) {
        if (isRemotePlayback && track.id == uiCurrentTrack?.id) {
            toggleLike()
            return
        }
        val isCurrentlyLiked = LikeRepository.isTrackLiked(track.id)
        if (isCurrentlyLiked) {
            LikeRepository.removeLike(track.id)
        } else {
            LikeRepository.addLike(track)
        }
        if (track.id == uiCurrentTrack?.id) remoteTrackLiked = !isCurrentlyLiked
        if (track.id == currentTrack?.id) {
            isLiked = !isCurrentlyLiked
            ConnectManager.publish(connectSnapshot())
        }
    }

    fun removeFromContextPlaylist(playlistId: Long, track: Track) {
        if (playlistId == -2L) {
            DownloadManager.deleteTrack(track.id)
        } else {
            val syncToCloud = playlistId > 0 && currentContext?.navigationId?.startsWith("downloaded_section:") != true && currentContext?.navigationId != "downloads"
            // Its own notice says it, with the way back.
            removeFromPlaylist(playlistId, track, syncToCloud)
            showMenuSheet = false
            return
        }
        showMenuSheet = false
        emitUiEvent(str("success_generic"))
    }

    fun addToQueue(tracks: List<Track>) {
        if (!applyingConnectCommand && ConnectManager.selectedDevice.value != null && tracks.isNotEmpty()) {
            ConnectManager.command(ConnectManager.selectedDevice.value!!, "append", state = PlaybackSnapshot(
                SyncLog.deviceId, System.currentTimeMillis(), tracks, 0, 0, false, false, "NONE"))
            return
        }

        if (tracks.isEmpty()) return
        val cleanTracks = com.alananasss.kittytune.data.BlockManager.filterBlocked(tracks)
        if (cleanTracks.isEmpty()) return

        val uniqueTracks = cleanTracks.map { it.copy() }

        // Before the songs autoplay is keeping ready, which come after everything that was picked.
        val playingInOriginal = matchingQueueIndex(_queue, currentQueueIndex, _originalQueue)
        val end = AutoplayStation.endOfPicked(_queue, currentQueueIndex, autoplayAddedIds)
        val originalEnd = AutoplayStation.endOfPicked(_originalQueue, playingInOriginal, autoplayAddedIds)
        notePicked(uniqueTracks)
        _queue.addAll(end, uniqueTracks)
        _originalQueue.addAll(originalEnd, uniqueTracks)
        updateQueueState()
        refreshPreloadedNext()
        saveStateAsync(saveQueue = true)
        emitUiEvent(str("menu_add_queue"))
    }

    fun downloadTrack(track: Track) {
        if (DownloadManager.isTrackDownloading(track.id)) return; DownloadManager.downloadTrack(track)
    }

    /**
     * Says something to the user, through the same channel the sleep timer uses.
     *
     * Public because a press can now fail for a reason worth saying out loud: an Apple Music result is a
     * catalogue entry, and finding it on a source that streams is a search that can come back empty. A
     * press that silently does nothing is the complaint the whole feature came from (issue #33).
     */
    fun notify(message: String) = emitUiEvent(message)

    private fun emitUiEvent(msg: String) {
        if (msg.isNotBlank() && msg != "✓") {
            com.alananasss.kittytune.core.Toaster.show(msg)
        }
        viewModelScope.launch { _uiEvent.emit(msg) }
    }

    /** Captured on the UI thread; a live controller never overwrites the local player. */
    private fun connectSnapshot(): PlaybackSnapshot? {
        val window = connectQueueWindow.capture(queueState, currentQueueIndex) ?: return null
        val track = window.queue[window.index]
        return PlaybackSnapshot(
            SyncLog.deviceId, System.currentTimeMillis(), window.queue,
            window.index, currentPosition.coerceAtLeast(0L), isPlaying, shuffleEnabled, repeatMode.name,
            volume = volume, isLiked = isLiked, isYourMixActive = isYourMixActive,
            speed = effectsState.speed,
            pitchEnabled = effectsState.isPitchEnabled,
            fixedPitch = effectsState.fixedPitch,
            sleepTimerRemainingMs = sleepTimerRemainingMs.takeIf { isSleepTimerActive && !sleepTimerEndOfTrack },
            sleepTimerEndOfTrack = sleepTimerEndOfTrack.takeIf { isSleepTimerActive },
            durationMs = duration.takeIf { it > 0L && track.playbackKey() == currentTrack?.playbackKey() },
            aiVerdict = aiVerdictFor(track),
        )
    }

    private suspend fun handleConnectCommand(command: ConnectMessage) {
        connectCommandMutex.lock()
        try {
        require(SyncPlayback.enabled) { "Playback sync is disabled" }
        applyingConnectCommand = true
        ConnectManager.activateLocalRenderer()
        SyncPlayback.claimLocal()
        when (command.action) {
            "play" -> { if (!isPlaying) togglePlayPause() }
            "pause" -> pause()
            "next" -> playNext(manual = true)
            "previous" -> smartPrevious()
            "volume" -> { updateVolume(command.value.coerceIn(0, 1000) / 1000f); persistVolume() }
            "seek" -> seekTo(command.value.coerceAtLeast(0L))
            "shuffle" -> if (shuffleEnabled != (command.value == 1L)) toggleShuffle()
            "repeat" -> {
                val target = when (command.value) { 0L -> RepeatMode.NONE; 1L -> RepeatMode.ALL; 2L -> RepeatMode.ONE; else -> error("Invalid repeat mode") }
                repeatMode = target
                applyRepeatMode()
                repeatChanged()
            }
            "like" -> {
                val shouldLike = command.value == 1L
                val t = currentTrack ?: uiCurrentTrack
                if (t != null && isLiked != shouldLike) {
                    isLiked = shouldLike
                    if (shouldLike) {
                        LikeRepository.addLike(t)
                        if (isMyWaveActive) {
                            com.alananasss.kittytune.data.wave.WaveFeedback.onLiked(t)
                            waveEvent(t, com.alananasss.kittytune.data.wave.WaveTaste.Event.LIKED)
                        }
                    } else {
                        LikeRepository.removeLike(t.id)
                    }
                    ConnectManager.publish(connectSnapshot())
                }
            }
            "dislike" -> {
                dislikeCurrentTrackInMix()
                ConnectManager.publish(connectSnapshot())
            }
            "pitch_enabled" -> togglePitchEnabled(command.value == 1L)
            "pitch_link" -> linkPitch(command.value == 1L)
            "pitch" -> if (command.value in 500L..2000L) changePitch(command.value / 1000f)
            "pitch_reset" -> resetPlaybackRatios()
            "speed" -> {
                val exact = command.value2.takeIf {
                    it in 250L..3000L && kotlin.math.abs(it / 10f - command.value) <= 0.51f
                }
                setExactSpeed((exact?.let { it / 1000f } ?: (command.value / 100f)).coerceIn(0.5f, 2f))
                ConnectManager.publish(connectSnapshot())
            }
            "sleep_timer" -> {
                when (command.value) {
                    0L -> cancelSleepTimer()
                    -1L -> startSleepTimerEndOfTrack()
                    else -> if (command.value > 0L) startSleepTimer(command.value)
                }
                ConnectManager.publish(connectSnapshot())
            }
            "queue", "remove", "queue_next" -> {
                val state = connectSnapshot() ?: error("Queue is empty")
                require(command.value in 0L until state.queue.size.toLong()) { "Invalid queue item" }
                val index = command.value.toInt()
                when (command.action) {
                    "queue" -> skipToQueueItem(index)
                    "queue_next" -> playQueueItemNext(index)
                    else -> {
                        require(index != currentQueueIndex) { "Cannot remove the playing track" }
                        removeTrackFromQueue(index)
                    }
                }
            }
            "move" -> {
                val state = connectSnapshot() ?: error("Queue is empty")
                require(command.value in 0L until state.queue.size.toLong() && command.value2 in 0L until state.queue.size.toLong())
                moveQueueItem(command.value.toInt(), command.value2.toInt())
            }
            "append", "insert_next" -> {
                val tracks = command.state?.queue ?: error("No tracks")
                require(tracks.size in 1..com.alananasss.kittytune.data.sync.ConnectQueueParts.MAX_TRACKS && tracks.none { it.source == "local" })
                if (command.action == "insert_next") {
                    val playable = BlockManager.filterBlocked(tracks)
                    require(playable.isNotEmpty()) { "No playable tracks" }
                    insertNextLocally(playable)
                } else {
                    addToQueue(tracks)
                }
            }
            "transfer" -> {
                ConnectManager.selectDevice(null)
                val remote = requireNotNull(command.state) { "No playback state" }
                require(remote.queue.size in 1..com.alananasss.kittytune.data.sync.ConnectQueueParts.MAX_TRACKS && remote.currentIndex in remote.queue.indices) { "Invalid queue" }
                require(remote.positionMs >= 0 && remote.repeatMode in listOf("NONE", "ALL", "ONE")) { "Invalid playback state" }
                val track = remote.queue[remote.currentIndex]
                require(track.source != "local") { "Local files are unavailable on another device" }
                require(!BlockManager.isBlocked(track)) { "Track is blocked" }
                rememberAiVerdict(track, remote.aiVerdict)
                val portable = remote.queue.filter { it.source != "local" }
                val index = filteredQueueIndex(remote.queue, remote.currentIndex) { it.source != "local" }
                require(index >= 0)
                shuffleEnabled = false
                pendingSeekPosition = remote.positionMs
                sessionSuperseded = true
                playPlaylist(portable, index, maintainPlayerState = true, autoPlay = remote.isPlaying)
                // Optional shuffle handoff: the same seed rebuilds canonical order without a second queue
                // on the wire. A size mismatch is a legacy truncated window, not a full permutation.
                if (remote.shuffleEnabled && command.value2 == remote.queue.size.toLong()) {
                    val ranks = remoteShuffleIndices(remote.queue.size, command.value)
                        .filterIndexed { i, _ -> remote.queue[i].source != "local" && !BlockManager.isBlocked(remote.queue[i]) }
                    if (ranks.size == _queue.size) {
                        val canonical = _queue.indices.sortedBy { ranks[it] }.map(_queue::get)
                        _originalQueue.clear()
                        _originalQueue.addAll(canonical)
                    }
                }
                currentPosition = remote.positionMs
                shuffleEnabled = remote.shuffleEnabled
                repeatMode = RepeatMode.valueOf(remote.repeatMode)
                applyRepeatMode()
                var preparationError: Throwable? = null
                com.alananasss.kittytune.data.sync.awaitConnectPreparation(
                    ready = { player.activeEngine.state == com.alananasss.kittytune.audio.AudioEngine.State.READY &&
                        player.currentMediaItem?.mediaId?.removePrefix("yt_") == track.id.toString() },
                    failure = { preparationError },
                    observe = { changed ->
                        val listener = object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) = changed()
                            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = changed()
                            override fun onPlayerError(error: Throwable) { preparationError = error; changed() }
                        }
                        player.addListener(listener)
                        val remove: () -> Unit = { player.removeListener(listener) }
                        remove
                    },
                )
                player.seekTo(remote.positionMs)
                currentPosition = remote.positionMs
            }
            else -> error("Unknown player command")
        }
        saveStateAsync(saveQueue = true)
        } finally {
            applyingConnectCommand = false
            connectCommandMutex.unlock()
        }
    }

    private fun saveStateAsync(saveQueue: Boolean = false, savePositionOnly: Boolean = false) {
        if (isRestoringSession) return
        ConnectManager.publish(connectSnapshot())
        if (syncPlaybackReady && SyncPlayback.enabled && ConnectManager.selectedDevice.value == null) {
            val q = queueState
            val index = resolveQueueIndex(q, currentTrack?.id, currentQueueIndex)
            if (index >= 0) {
                val position = currentPosition
                val playing = isPlaying
                val shuffle = shuffleEnabled
                val repeat = repeatMode.name
                val liked = isLiked
                val mix = isYourMixActive
                val spd = effectsState.speed
                val timerMs = sleepTimerRemainingMs.takeIf { isSleepTimerActive && !sleepTimerEndOfTrack }
                val timerEnd = sleepTimerEndOfTrack.takeIf { isSleepTimerActive }
                viewModelScope.launch(Dispatchers.IO) {
                    if (ConnectManager.selectedDevice.value == null) {
                        SyncPlayback.publish(q, index, position, playing, shuffle, repeat, liked, mix, spd, timerMs, timerEnd)
                    }
                }
            }
        }
        val t = currentTrack
        val p = currentPosition
        val c = currentContext
        val s = shuffleEnabled
        val r = repeatMode
        val index = matchingQueueIndex(_queue, currentQueueIndex, _originalQueue)
        if (savePositionOnly) {
            playerPrefs.savePosition(p)
            return
        }
        if (saveQueue) {
            saveQueueJob?.cancel()
            saveQueueJob = viewModelScope.launch(Dispatchers.Main) {
                delay(500.milliseconds)
                val freshT = currentTrack
                val freshP = currentPosition
                val freshC = currentContext
                val freshS = shuffleEnabled
                val freshR = repeatMode
                val freshIndex = matchingQueueIndex(_queue, currentQueueIndex, _originalQueue)
                val qSnapshot = _originalQueue.toList()
                val order = if (freshS) com.alananasss.kittytune.data.local.QueueOrderSnapshot.permutation(qSnapshot, _queue) else null
                withContext(Dispatchers.IO) {
                    playerPrefs.savePlaybackState(freshT, freshP, qSnapshot, freshC, freshS, freshR, queueIndex = freshIndex, playbackOrder = order)
                }
            }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                playerPrefs.savePlaybackState(t, p, emptyList(), c, s, r, saveQueue = false, queueIndex = index)
            }
        }
    }

    private var prebufferJob: Job? = null

    private fun triggerPrebuffer(nextTrack: Track, plan: com.alananasss.kittytune.audio.automix.AutomixPlan?) {
        if (MusicManager.isPrebuffered(nextTrack)) return
        prebufferJob?.cancel()
        prebufferJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                var resolvedUrl: String? = null
                var offlineKeySetId: ByteArray? = null

                val localTrack = findLocalTrack(nextTrack)
                val savedAudio = localTrack?.let(DownloadHealth::playablePath)
                if (savedAudio != null) {
                    if (savedAudio.startsWith("exo_cache://")) {
                        val parts = savedAudio.removePrefix("exo_cache://").split("::", limit = 3)
                        val cachedStreamUrl = parts.getOrNull(1)
                        val tokenStr = parts.getOrNull(2)

                        if (!cachedStreamUrl.isNullOrEmpty()) {
                            resolvedUrl = cachedStreamUrl
                            if (!tokenStr.isNullOrEmpty()) {
                                offlineKeySetId = java.util.Base64.getDecoder().decode(tokenStr)
                                MusicManager.putDrmToken(nextTrack.id, tokenStr)
                            }
                        }
                    } else {
                        resolvedUrl = savedAudio
                    }
                }

                if (resolvedUrl == null) {
                    val resolved = StreamResolver.resolveStreamWithDrm(nextTrack)
                    resolvedUrl = resolved?.url
                    if (resolved?.isDrmProtected == true && resolved.licenseAuthToken != null) {
                        MusicManager.putDrmToken(nextTrack.id, resolved.licenseAuthToken)
                    }
                }

                if (resolvedUrl != null) {
                    val artwork = localTrack?.savedArtworkUri()
                    val bufferedTrack = if (artwork == nextTrack.localArtworkUri) nextTrack else nextTrack.copy(localArtworkUri = artwork)
                    val mediaItem = buildMediaItem(bufferedTrack, null, resolvedUrl, offlineKeySetId)
                    withContext(Dispatchers.Main) {
                        MusicManager.prebufferTransition(mediaItem, bufferedTrack, plan)
                    }
                    prefetchTrackColors(bufferedTrack)
                } else {
                    prefetchTrackColors(nextTrack)
                }
            } catch (e: Exception) {
                Logger.e("PlayerViewModel", "triggerPrebuffer failed for track ${nextTrack.id}: ${e.message}")
            }
        }
    }

    private fun startProgressUpdate() {
        progressUpdateJob?.cancel()
        progressUpdateJob = viewModelScope.launch {
            val tokenManager = TokenManager
            val isGuest = tokenManager.isGuestMode()
            var lastSaveTime = System.currentTimeMillis()
            var lastAutomixCheckTime = 0L
            while (isActive && isPlaying) {
                try {
                    isLocalSeekPending = player.isSeekPending
                    if (!isLoading) {
                        updateWindowsMedia(MusicManager.player.currentPosition, periodic = true)
                    }
                    if (!isScrubbing && !isLoading) {
                        val now = System.currentTimeMillis()
                        if (now - lastSaveTime > 5000L) {
                            lastSaveTime = now
                            saveStateAsync(savePositionOnly = true)
                        }

                        val rawEnginePos = MusicManager.player.currentPosition.coerceAtLeast(0L)
                        val enginePos = if (duration > 0L) rawEnginePos.coerceIn(0L, duration) else rawEnginePos
                        if (!isLocalSeekPending) currentPosition = enginePos
                        if (!isRemotePlayback) mprisService?.syncPosition(enginePos)
                        ensureListenSession()
                        listenSession?.onPosition(currentPosition)
                        notePlaybackHealthy(currentPosition)

                        // Dispatch progress to SoundCloud Telemetry Tracker (handles 5s threshold and 30s checkpoints)
                        SoundCloudTelemetryTracker.onProgressUpdate(currentPosition)

                        // No automix and no crossfade while lyrics are being timed (tester's list, 29).
                        val crossfadeEnabled = playerPrefs.getCrossfadeEnabled() && !lyricsEditorHold
                        val automixEnabled = playerPrefs.getAutomixEnabled() && !lyricsEditorHold
                        val debugOverlayEnabled = playerPrefs.getAutomixDebugOverlayEnabled()
                        val crossfadeMs = playerPrefs.getCrossfadeDuration() * 1000L
                        val exoDur = if (MusicManager.player.duration > 0) MusicManager.player.duration else 0L
                        val trackDur = currentTrack?.effectiveFullDurationMs ?: currentTrack?.durationMs ?: 0L
                        val dur = if (exoDur > 0L) exoDur else trackDur
                        if (exoDur > 0L && exoDur != duration) {
                            duration = exoDur
                            val ct = currentTrack
                            if (ct != null && exoDur > 45_000L && (ct.effectiveFullDurationMs ?: ct.durationMs ?: 0L) in 1L..45_000L) {
                                val healed = ct.copy(fullDurationMs = exoDur, durationMs = exoDur)
                                currentTrack = healed
                                MusicManager.currentTrack = healed
                                LikeRepository.healSnippetDuration(ct.id, exoDur)
                                viewModelScope.launch(Dispatchers.IO) {
                                    runCatching {
                                        val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                                        dao.getTrack(ct.id)?.takeIf { it.duration in 1L..45_000L }?.let { local ->
                                            dao.updateTrack(local.copy(duration = exoDur))
                                        }
                                    }
                                }
                            }
                        }

                        val currTrack = currentTrack
                        val nextIdx = if (repeatMode == RepeatMode.ONE) currentQueueIndex else currentQueueIndex + 1
                        val nextTrack = if (nextIdx in _queue.indices) _queue[nextIdx] else if (repeatMode == RepeatMode.ALL && _queue.isNotEmpty()) _queue[0] else null

                        val isGaplessAlbum = playerPrefs.getCrossfadeGapless() && currTrack != null && nextTrack != null && run {
                            val currAlbum = currTrack.publisherMetadata?.albumTitle?.takeIf { it.isNotBlank() }
                                ?: currTrack.publisherMetadata?.releaseTitle?.takeIf { it.isNotBlank() }
                                ?: currTrack.publisherMetadata?.albumId?.takeIf { it.isNotBlank() }
                            val nextAlbum = nextTrack.publisherMetadata?.albumTitle?.takeIf { it.isNotBlank() }
                                ?: nextTrack.publisherMetadata?.releaseTitle?.takeIf { it.isNotBlank() }
                                ?: nextTrack.publisherMetadata?.albumId?.takeIf { it.isNotBlank() }
                            currAlbum != null && currAlbum == nextAlbum
                        }

                        val canSchedule = canScheduleEarlyTransition(nextTrack != null, sleepTimerEndOfTrack, playerPrefs.getContinuousPlaybackEnabled())
                        val shouldRunBeatAnalysis = (automixEnabled || debugOverlayEnabled) && currTrack != null
                        if (shouldRunBeatAnalysis) {
                            if (now - lastAutomixCheckTime > 2000L && !MusicManager.isCrossfadingOut) {
                                lastAutomixCheckTime = now
                                com.alananasss.kittytune.audio.automix.AutomixManager.maybeAnalyzeBeat(currTrack, com.alananasss.kittytune.audio.automix.BeatAnalysisPriority.IMMEDIATE)
                                if (nextTrack != null) {
                                    if (nextTrack.id != currTrack.id) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.maybeAnalyzeBeat(nextTrack, com.alananasss.kittytune.audio.automix.BeatAnalysisPriority.IMMEDIATE)
                                    }
                                    val lookaheadTrack1 = _queue.getOrNull(currentQueueIndex + 2)
                                    if (lookaheadTrack1 != null) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.maybeAnalyzeBeat(lookaheadTrack1, com.alananasss.kittytune.audio.automix.BeatAnalysisPriority.LOOKAHEAD)
                                    }
                                    val lookaheadTrack2 = _queue.getOrNull(currentQueueIndex + 3)
                                    if (lookaheadTrack2 != null) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.maybeAnalyzeBeat(lookaheadTrack2, com.alananasss.kittytune.audio.automix.BeatAnalysisPriority.LOOKAHEAD)
                                    }
                                    if (isGaplessAlbum) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.clearPlan()
                                    } else if (dur > 0L) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.computeAutomixPlan(
                                            currTrack, nextTrack, currentPosition, dur, playerPrefs,
                                            playlistKey = currentContext?.navigationId,
                                        )
                                    }
                                }
                            }

                            val plan = if (isGaplessAlbum || !canSchedule) null else
                                com.alananasss.kittytune.audio.automix.AutomixManager.currentAutomixPlan?.takeIf {
                                    it.matchesTracks(currTrack?.id, nextTrack?.id)
                                }
                            if (plan != null && dur > 0L) {
                                val triggerTime = holdMixForLyrics(plan.triggerTimeMs, dur, plan.overlapMs)
                                val remainingToTrigger = triggerTime - currentPosition
                                val outBpm = com.alananasss.kittytune.audio.automix.AutomixManager.automixDebugInfo.value?.outBpm ?: 0f
                                if (outBpm > 0f) {
                                    val periodMs = 60000f / outBpm
                                    val beatsLeft = kotlin.math.ceil(remainingToTrigger / periodMs).toInt()
                                    if (!MusicManager.player.isCrossfadingOut && beatsLeft in 1..16) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(beatsLeft)
                                    } else {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                                    }
                                }

                                if (automixEnabled) {
                                    if (nextTrack != null && remainingToTrigger in 1000L..12000L && !MusicManager.player.isCrossfadingOut && !MusicManager.isPrebuffered(nextTrack)) {
                                        triggerPrebuffer(nextTrack, plan)
                                    }

                                    // Not in the moment after a seek: the position is the seek's target until the
                                    // engine has caught up, and a mix set off then is one nobody asked for.
                                    val settledAfterSeek = System.currentTimeMillis() - lastSeekTimestamp > MIX_AFTER_SEEK_MS
                                    if (currentPosition >= triggerTime && settledAfterSeek && !MusicManager.player.isCrossfadingOut) {
                                        MusicManager.player.isCrossfadingOut = true
                                        com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                                        playNext(manual = false, isCrossfade = true)
                                    }
                                } else if (canSchedule && !isGaplessAlbum && crossfadeEnabled) {
                                    val remainingToCrossfade = (dur - crossfadeMs) - currentPosition
                                    if (nextTrack != null && remainingToCrossfade in 1000L..12000L && !MusicManager.player.isCrossfadingOut && !MusicManager.isPrebuffered(nextTrack)) {
                                        triggerPrebuffer(nextTrack, null)
                                    }
                                    if (currentPosition >= (dur - crossfadeMs) && !MusicManager.player.isCrossfadingOut) {
                                        com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                                        MusicManager.player.isCrossfadingOut = true
                                        playNext(manual = false, isCrossfade = true)
                                    }
                                }
                            } else if (canSchedule && !isGaplessAlbum && crossfadeEnabled && dur > 0L) {
                                val remainingToCrossfade = (dur - crossfadeMs) - currentPosition
                                if (nextTrack != null && remainingToCrossfade in 1000L..12000L && !MusicManager.player.isCrossfadingOut && !MusicManager.isPrebuffered(nextTrack)) {
                                    triggerPrebuffer(nextTrack, null)
                                }
                                if (currentPosition >= (dur - crossfadeMs) && !MusicManager.player.isCrossfadingOut) {
                                    com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                                    MusicManager.player.isCrossfadingOut = true
                                    playNext(manual = false, isCrossfade = true)
                                }
                            } else {
                                com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                            }
                        } else if (canSchedule && !isGaplessAlbum && crossfadeEnabled && dur > 0L) {
                            val remainingToCrossfade = (dur - crossfadeMs) - currentPosition
                            if (nextTrack != null && remainingToCrossfade in 1000L..12000L && !MusicManager.player.isCrossfadingOut && !MusicManager.isPrebuffered(nextTrack)) {
                                triggerPrebuffer(nextTrack, null)
                            }
                            if (currentPosition >= (dur - crossfadeMs) && !MusicManager.player.isCrossfadingOut) {
                                com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                                MusicManager.player.isCrossfadingOut = true
                                playNext(manual = false, isCrossfade = true)
                            }
                        } else {
                            com.alananasss.kittytune.audio.automix.AutomixManager.setMixBeatsLeft(null)
                        }
                    }
                } catch (_: Exception) {
                }
                val durForDelay = if (MusicManager.player.duration > 0) MusicManager.player.duration else duration
                val sleepTime = if (durForDelay > 0 && (durForDelay - currentPosition) < 25000L) 200L else 250L
                delay(sleepTime)
            }
        }
    }

    /**
     * Moves a mix's start later while the song still has words to sing, so the mix does not fade out the last
     * verse (issue #66). The analysis finds where the loud part of the track ends, which can be a verse short of
     * the last line. Never later than the latest start that still leaves room for the overlap, and only with
     * lyrics that are timed.
     */
    private fun holdMixForLyrics(planTrigger: Long, durationMs: Long, overlapMs: Long): Long {
        if (lyricsLines.isEmpty() || lyricsMode != LyricsMode.SYNCED) return planTrigger
        val last = lyricsLines.lastOrNull { !it.isInstrumental && it.text.isNotBlank() } ?: return planTrigger
        val lastEnd = if (last.words.isNotEmpty()) last.words.maxOf { it.endTime }
        else last.startTime + minOf((last.endTime - last.startTime).coerceAtLeast(0L), 5_000L)
        // Lyrics time to audio time.
        val lastEndInAudio = lastEnd - lyricsOffsetAtLyricTime(lastEnd)
        val wanted = lastEndInAudio - LYRICS_MIX_LEAD_MS
        val latest = durationMs - overlapMs.coerceAtLeast(3_000L)
        return if (wanted > planTrigger && latest > planTrigger) minOf(wanted, latest) else planTrigger
    }

    internal fun updateScrubPosition(owner: Any, positionMs: Long) {
        scrubPreview = ScrubPreview(owner, positionMs)
    }

    internal fun finishScrub(owner: Any): Long? {
        val position = scrubPreview?.takeIf { it.owner === owner }?.positionMs ?: return null
        seekTo(position)
        if (isRemotePlayback) seekBarRevision++
        return position
    }

    internal fun cancelScrub(owner: Any) {
        if (scrubPreview?.owner === owner) scrubPreview = null
    }

    // â”€â”€â”€ Sleep Timer â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    fun startSleepTimer(durationMs: Long) {
        if (routeRemote("sleep_timer", durationMs)) {
            showSleepTimerDialog = false
            return
        }
        cancelSleepTimer()

        val isFadeEnabled = playerPrefs.getSleepTimerFadeEnabled()
        val fadeDurationSec = if (isFadeEnabled) playerPrefs.getSleepTimerFadeDuration() else 0
        val fadeDurationMs = fadeDurationSec * 1000L

        // Save current volume before any fade
        preFadeVolume = player.volume

        val startTime = System.currentTimeMillis()
        val endTime = startTime + durationMs
        sleepTimerEndOfTrack = false

        showSleepTimerDialog = false
        showSleepTimerIslandNotification(isStarted = true, durationText = formatRemaining(durationMs))
        emitUiEvent(str("sleep_timer_started"))
        ConnectManager.publish(connectSnapshot())

        sleepTimerJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                val now = System.currentTimeMillis()
                val remaining = endTime - now

                if (remaining <= 0) {
                    // Timer elapsed: smooth cut to 0 then pause
                    player.volume = 0f
                    player.pause()
                    // Restore original volume (playback is paused = no sound)
                    player.volume = preFadeVolume ?: volume
                    preFadeVolume = null
                    sleepTimerRemainingMs = 0L
                    showSleepTimerIslandNotification(isStarted = false)
                    break
                }

                // Progressive fade-out zone
                if (fadeDurationMs > 0L && remaining <= fadeDurationMs) {
                    val fraction = (remaining.toFloat() / fadeDurationMs).coerceIn(0f, 1f)
                    // Quadratic curve: perceived volume decreases naturally
                    val volumeFraction = fraction * fraction
                    player.volume = ((preFadeVolume ?: volume) * volumeFraction).coerceIn(0f, 1f)
                }

                sleepTimerRemainingMs = remaining
                delay(
                    sleepTimerTickMs(
                        remaining,
                        fadeDurationMs,
                        PlayerPreferences.SLEEP_TIMER_FADE_UPDATE_INTERVAL_MS,
                    ).milliseconds,
                )
            }
        }
    }

    /** Whether the current song was given up on, after every source and retry. */
    internal val playbackFailed: Boolean get() = failedPlaybackKey != null

    /**
     * An alarm drives the engine's volume from here to [endAlarmPlayback], as a sleep timer's fade does: the
     * volume the listener chose is neither changed nor used, and comes back afterwards.
     */
    internal fun beginAlarmPlayback() {
        cancelSleepTimer()
        preFadeVolume = volume
    }

    internal fun setAlarmLevel(level: Float) {
        if (preFadeVolume != null) player.volume = level.coerceIn(0f, 1f)
    }

    internal fun endAlarmPlayback() {
        if (preFadeVolume == null) return
        preFadeVolume = null
        player.volume = volume
    }

    private fun formatRemaining(durationMs: Long): String {
        val totalSeconds = (durationMs + 999) / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return when {
            hours > 0 -> str("sleep_timer_hours_minutes_format", hours.toInt(), minutes.toInt())
            minutes > 0 -> str("sleep_timer_minutes_seconds_format", minutes.toInt(), seconds.toInt())
            else -> str("sleep_timer_seconds_format", seconds.toInt())
        }
    }

    fun startSleepTimerEndOfTrack() {
        if (routeRemote("sleep_timer", -1L)) {
            showSleepTimerDialog = false
            return
        }
        cancelSleepTimer()
        sleepTimerRemainingMs = 0L
        sleepTimerEndOfTrack = true
        showSleepTimerDialog = false
        showSleepTimerIslandNotification(isStarted = true, durationText = str("sleep_timer_end_of_track"))
        emitUiEvent(str("sleep_timer_started"))
        ConnectManager.publish(connectSnapshot())
    }

    fun cancelSleepTimer() {
        if (routeRemote("sleep_timer", 0L)) {
            showSleepTimerDialog = false
            return
        }
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        // Only if a fade actually lowered the volume. This used to compare against a field that
        // defaulted to 1.0, so cancelling — or merely *arming* a timer, which calls this first —
        // slammed the engine to full volume while the slider stayed where the user left it.
        preFadeVolume?.let { player.volume = it }
        preFadeVolume = null
        sleepTimerRemainingMs = 0L
        sleepTimerEndOfTrack = false
        ConnectManager.publish(connectSnapshot())
    }

    fun formatSleepTimerRemaining(): String {
        if (isRemotePlayback) {
            if (remotePeer?.snapshot?.sleepTimerEndOfTrack == true) return str("sleep_timer_end_of_track")
            val ms = remotePeer?.snapshot?.sleepTimerRemainingMs ?: 0L
            return formatRemaining(ms)
        }
        if (sleepTimerEndOfTrack) return str("sleep_timer_end_of_track")
        return formatRemaining(sleepTimerRemainingMs)
    }

    private fun showSleepTimerIslandNotification(isStarted: Boolean, durationText: String? = null) {
        viewModelScope.launch {
            val subtitle = if (isStarted) {
                str("sleep_timer_island_started_subtitle", durationText ?: "")
            } else {
                str("sleep_timer_island_finished_subtitle")
            }
            emitUiEvent(subtitle)
        }
    }


    private suspend fun findLocalTrack(track: Track): LocalTrack? =
        try {
            AppDatabase.downloadDao.getTrack(track.id)?.takeIf { it.matchesPlayback(track) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun restoreSession() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val snapshot = playerPrefs.getQueueOrderSnapshot()
                val lastShuffle = playerPrefs.getLastShuffleEnabled()
                val savedQueue = snapshot.playback(lastShuffle)
                val lastQueue = BlockManager.filterBlocked(savedQueue)
                val canonical = BlockManager.filterBlocked(snapshot.canonical)
                val savedIndex = filteredQueueIndex(savedQueue, snapshot.playbackIndex(playerPrefs.getLastQueueIndex(), lastShuffle)) { !BlockManager.isBlocked(it) }
                val lastTrack = playerPrefs.getLastTrack()?.takeUnless {
                    com.alananasss.kittytune.data.BlockManager.isBlocked(it)
                }?.let { saved ->
                    val artwork = findLocalTrack(saved)?.savedArtworkUri()
                    if (artwork == null) saved else saved.copy(localArtworkUri = artwork)
                }
                val lastPosition = playerPrefs.getLastPosition()
                val lastContext = playerPrefs.getLastContext()
                val lastRepeat = playerPrefs.getLastRepeatMode()
                withContext(Dispatchers.Main) {
                    if (!sessionSuperseded) {
                        if (lastQueue.isNotEmpty()) {
                            _queue.clear(); _queue.addAll(lastQueue); _originalQueue.clear(); _originalQueue.addAll(
                                canonical
                            ); updateQueueState()
                        }
                        if (lastTrack != null) {
                            shuffleEnabled = lastShuffle; repeatMode = lastRepeat; currentContext = lastContext
                            MusicManager.updateContext(lastContext)

                            currentTrack = lastTrack
                            MusicManager.currentTrack = lastTrack; isLiked =
                                LikeRepository.isTrackLiked(lastTrack.id); loadLyrics(lastTrack)
                            currentQueueIndex = resolveQueueIndex(_queue, lastTrack.id, savedIndex)
                            if (currentQueueIndex == -1) {
                                _queue.add(0, lastTrack); _originalQueue.add(
                                    0,
                                    lastTrack
                                ); updateQueueState(); currentQueueIndex = 0
                            }
                            if (shuffleEnabled && snapshot.order == null && _queue.size > 1) {
                                applyShuffle(currentQueueIndex)
                                updateQueueState()
                            }
                            val currentPlayerMediaId = MusicManager.player.currentMediaItem?.mediaId
                            Logger.e(
                                "PlayerViewModel",
                                "restoring session. lastPosition = $lastPosition, currentPlayerMediaId = $currentPlayerMediaId, lastTrackId = ${lastTrack.id}"
                            )
                            if (currentPlayerMediaId == lastTrack.id.toString() && MusicManager.player.isPlaying) {
                                isPlaying = true
                                duration = MusicManager.player.duration.coerceAtLeast(lastTrack.effectiveFullDurationMs ?: lastTrack.durationMs ?: 0L)
                                currentPosition = MusicManager.player.currentPosition
                                MusicManager.applyEffects(effectsState)
                                Logger.e(
                                    "PlayerViewModel",
                                    "player already has track and is playing. currentPosition set to $currentPosition"
                                )
                            } else {
                                currentPosition = lastPosition
                                duration = lastTrack.effectiveFullDurationMs ?: lastTrack.durationMs ?: 0L
                                Logger.e("PlayerViewModel", "calling playRobustly with startPosition = $lastPosition")
                                if (currentQueueIndex >= 0) {
                                    playRobustly(currentQueueIndex, autoPlay = false, startPosition = lastPosition)
                                    SoundCloudTelemetryTracker.onTrackRestored(
                                        lastTrack, lastContext, lastPosition,
                                        positionInContext = if (lastShuffle) null else currentQueueIndex,
                                    )
                                }
                            }
                            updateMprisMedia()
                            delay(200.milliseconds)
                        }
                    }
                    isRestoringSession = false
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { isRestoringSession = false }
            }
            restoreSyncedPlayback()
        }
    }

    /** Refresh when a backgrounded window becomes active again. */
    fun refreshSyncedPlaybackOnForeground() {
        ConnectManager.reconnectNow()
        if (!syncPlaybackReady || !SyncPlayback.enabled ||
            ConnectManager.selectedDevice.value != null || ConnectManager.hasLivePeer()) return
        viewModelScope.launch { restoreSyncedPlayback() }
    }

    /** An active local play always takes precedence over a remote restore. */
    private suspend fun restoreSyncedPlayback() {
        runCatching { SyncScheduler.syncAll("playback restore") }
        withContext(Dispatchers.Main) {
            val wasReady = syncPlaybackReady
            val skipInitialRemote = !wasReady && sessionSuperseded
            var appliedRemote = false
            val remote = SyncPlayback.current()?.takeIf {
                it.deviceId != SyncLog.deviceId && it.updatedAtMs > lastAppliedRemotePlaybackAtMs
            }
            if (!skipInitialRemote && !isPlaying && ConnectManager.selectedDevice.value == null && !ConnectManager.hasLivePeer() &&
                com.alananasss.kittytune.data.together.Together.active.value == null && remote != null) {
                val track = remote.queue.getOrNull(remote.currentIndex)
                if (track != null && track.source != "local" && !BlockManager.isBlocked(track)) {
                    val portable = remote.queue.filter { it.source != "local" }
                    val index = filteredQueueIndex(remote.queue, remote.currentIndex) { it.source != "local" }
                    if (index >= 0) {
                        val shouldPlay = false // Live playback moves only through an explicit device selection.
                        val position = if (shouldPlay) remote.projectedPosition(System.currentTimeMillis())
                            else remote.positionMs
                        shuffleEnabled = false // preserve the sender's exact queue order
                        pendingSeekPosition = position
                        // Loaded, not taken over: see SyncPlayback.adopt.
                        SyncPlayback.adopt { playPlaylist(portable, index, autoPlay = shouldPlay) }
                        currentPosition = position
                        appliedRemote = true
                        lastAppliedRemotePlaybackAtMs = remote.updatedAtMs
                        shuffleEnabled = remote.shuffleEnabled
                        repeatMode = runCatching { RepeatMode.valueOf(remote.repeatMode) }
                            .getOrDefault(RepeatMode.NONE)
                        applyRepeatMode()
                    }
                }
            }
            syncPlaybackReady = true
            if (!appliedRemote && !wasReady) saveStateAsync(saveQueue = true)
        }
    }

    fun syncWithCurrentPlayback() {
        viewModelScope.launch(Dispatchers.Main) {
            val playing = try {
                MusicManager.player.isPlaying
            } catch (_: Exception) {
                false
            }
            if (MusicManager.currentTrack != null && playing) {
                currentTrack = MusicManager.currentTrack
                isPlaying = true
                duration = MusicManager.player.duration.coerceAtLeast(0L)
                currentPosition = MusicManager.player.currentPosition
            }

            withContext(Dispatchers.IO) {
                val snapshot = playerPrefs.getQueueOrderSnapshot()
                val shuffled = playerPrefs.getLastShuffleEnabled()
                val storedQueue = snapshot.playback(shuffled)
                val savedQueue = BlockManager.filterBlocked(storedQueue)
                val canonical = BlockManager.filterBlocked(snapshot.canonical)
                val savedIndex = filteredQueueIndex(storedQueue, snapshot.playbackIndex(playerPrefs.getLastQueueIndex(), shuffled)) { !BlockManager.isBlocked(it) }
                val savedContext = playerPrefs.getLastContext()

                withContext(Dispatchers.Main) {
                    if (_queue.isNotEmpty() || sessionSuperseded) return@withContext
                    if (savedQueue.isNotEmpty()) {
                        _queue.clear()
                        _queue.addAll(savedQueue)
                        _originalQueue.clear()
                        _originalQueue.addAll(canonical)
                        updateQueueState()

                        if (currentTrack != null) {
                            currentQueueIndex = resolveQueueIndex(_queue, currentTrack?.id, savedIndex).coerceAtLeast(0)
                        }
                        if (shuffleEnabled && snapshot.order == null && _queue.size > 1) {
                            applyShuffle(currentQueueIndex)
                            updateQueueState()
                        }
                    }
                    if (savedContext != null) {
                        currentContext = savedContext
                        MusicManager.updateContext(savedContext)
                    }
                }
            }
        }
    }

    /**
     * Keeps the dynamic theme on the cover of whatever is playing.
     *
     * Watches [currentTrack] rather than a playback callback. The colours used to be extracted
     * from `MusicManager.onTrackChange`, which only fires from `MusicManager.playTrack` — the
     * direct-URI path — while normal playback goes through `playTrackAtIndex`/`playRobustly`.
     * The dynamic theme therefore never updated during ordinary listening and the palette sat on
     * its default seed forever (issue #33). One watcher on the state every one of those paths
     * assigns covers them all, session restore and the metadata backfill included.
     *
     * Keyed on the artwork rather than the track, so the whole of an album costs one extraction
     * and the backfill that swaps in fuller metadata does not pay for a second.
     */
    /**
     * The current track's own volume trim (issue #33).
     *
     * Stored per track and applied the moment the track becomes current, which is the whole point:
     * normalisation was rejected because it measures as it plays and only reaches the right level a
     * few seconds in. Kept in its own file rather than the main preferences, which is rewritten
     * whole on every change and would grow a key per track.
     */
    private fun trackGainKey(trackId: Long) = "gain_$trackId"

    private fun observeTrackGain() {
        viewModelScope.launch {
            snapshotFlow { currentTrack?.id }
                .distinctUntilChanged()
                .collect { id ->
                    val stored = if (id == null || id == 0L) {
                        com.alananasss.kittytune.audio.TrackGain.NONE
                    } else {
                        trackGainPrefs.getInt(trackGainKey(id), com.alananasss.kittytune.audio.TrackGain.NONE)
                    }
                    trackGainDb = com.alananasss.kittytune.audio.TrackGain.clamp(stored)
                    MusicManager.setTrackGainDb(trackGainDb.toFloat())
                }
        }
    }

    /** Moves the current track's trim by [delta] steps and remembers it. */
    fun adjustTrackGain(delta: Int) {
        val track = currentTrack ?: return
        val next = com.alananasss.kittytune.audio.TrackGain.adjust(trackGainDb, delta)
        if (next == trackGainDb) return
        trackGainDb = next
        MusicManager.setTrackGainDb(next.toFloat())
        // Nothing stored means no trim, so the common case leaves no key behind.
        if (next == com.alananasss.kittytune.audio.TrackGain.NONE) {
            trackGainPrefs.remove(trackGainKey(track.id))
        } else {
            trackGainPrefs.putInt(trackGainKey(track.id), next)
        }
    }

    /** Back to no trim for the current track. */
    fun resetTrackGain() = adjustTrackGain(-trackGainDb)

    private fun observeArtworkColors() {
        viewModelScope.launch {
            snapshotFlow { uiCurrentTrack }
                .distinctUntilChangedBy { it?.fullResArtwork }
                .collectLatest { track ->
                    if (track == null) {
                        com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor = null
                        com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors = emptyList()
                        backgroundColor = Color(0xFF1E1E1E)
                    } else {
                        updatePlayerColors(track)
                    }
                }
        }
    }

    private fun observePlayerSliderStyle() {
        viewModelScope.launch {
            playerPrefs.playerSliderStyleFlow().collectLatest { style ->
                playerSliderStyle = style
            }
        }
    }

    private fun observeAnimatedCovers() {
        viewModelScope.launch {
            combine(
                snapshotFlow { currentTrack },
                playerPrefs.getAnimatedCoversFlow()
            ) { track: Track?, enabled: Boolean ->
                track to enabled
            }
            .distinctUntilChanged()
            .collectLatest { (track, enabled) ->
                currentAnimatedCoverUrl = null
                currentAnimatedCoverTallUrl = null
                if (!enabled || track == null) return@collectLatest

                val title = track.title?.trim().orEmpty()
                val artist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }.trim()
                val album = track.publisherMetadata?.albumTitle ?: track.publisherMetadata?.releaseTitle
                val durationSec = (((track.effectiveFullDurationMs ?: track.durationMs) ?: 0L) / 1000L).toInt().takeIf { it > 0 }
                val isrc = track.publisherMetadata?.isrc

                val resolved = AnimatedCoverResolver.resolve(
                    title = title,
                    artist = artist,
                    album = album,
                    durationSeconds = durationSec,
                    isrc = isrc
                )
                if (currentTrack?.id == track.id) {
                    currentAnimatedCoverUrl = resolved.squareUrl
                    currentAnimatedCoverTallUrl = resolved.tallUrl
                }
            }
        }
    }

    private fun artCacheFileFor(track: Track): File =
        File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "art_${track.id}.jpg")

    private fun applyTrackArtworkColors(colors: TrackArtworkColors, isDarkMode: Boolean) {
        backgroundColor = if (isDarkMode) colors.dominantDark else colors.dominantLight
        com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor = colors.seedColor
        com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors = colors.meshColors
    }

    private fun applyCachedPlayerColorsIfAvailable(track: Track, isDarkMode: Boolean): Boolean {
        if (track.fullResArtwork.startsWith(PLACEHOLDER_ARTWORK_PREFIX)) {
            com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor = null
            com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors = emptyList()
            backgroundColor = Color(0xFF1E1E1E)
            return true
        }
        if (isSpotifyTrack(track)) {
            val cachedSpotify = com.alananasss.kittytune.data.spotify.SpotifyRepository
                .cachedExtractedColors(track.artworkUrl)
            if (cachedSpotify != null && !cachedSpotify.isFallback) {
                val chosen = if (isDarkMode) cachedSpotify.light else cachedSpotify.dark
                val color = parseHexColor(chosen)
                if (color != null) {
                    backgroundColor = color
                    com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor = color.toArgb()
                    com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors =
                        ArtworkPalette.cachedTrackColors(track.fullResArtwork)?.meshColors ?: emptyList()
                    return true
                }
            }
        }
        val cachedArtwork = ArtworkPalette.cachedTrackColors(track.fullResArtwork) ?: return false
        applyTrackArtworkColors(cachedArtwork, isDarkMode)
        return true
    }

    private suspend fun prefetchTrackColors(track: Track) {
        if (track.fullResArtwork.startsWith(PLACEHOLDER_ARTWORK_PREFIX)) return
        if (isSpotifyTrack(track)) {
            com.alananasss.kittytune.data.spotify.SpotifyRepository.getExtractedColors(track.artworkUrl)
        }
        if (ArtworkPalette.cachedTrackColors(track.fullResArtwork) == null) {
            ArtworkPalette.extractTrackColors(track.fullResArtwork, localFallbackFile = artCacheFileFor(track))
        }
    }

    private suspend fun updatePlayerColors(track: Track) {
        val isDarkMode = playerPrefs.getThemeMode() != com.alananasss.kittytune.data.local.AppThemeMode.LIGHT
        if (applyCachedPlayerColorsIfAvailable(track, isDarkMode)) return

        if (isSpotifyTrack(track)) {
            val extracted = withContext(Dispatchers.IO) {
                com.alananasss.kittytune.data.spotify.SpotifyRepository.getExtractedColors(track.artworkUrl)
            }
            if (!currentCoroutineContext().isActive) return
            if (extracted != null && !extracted.isFallback) {
                val chosen = if (isDarkMode) extracted.light else extracted.dark
                val color = parseHexColor(chosen)
                if (color != null) {
                    backgroundColor = color
                    com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor = color.toArgb()
                    com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors =
                        ArtworkPalette.cachedTrackColors(track.fullResArtwork)?.meshColors ?: emptyList()
                    return
                }
            }
        }

        val extracted = withContext(Dispatchers.IO) {
            ArtworkPalette.extractTrackColors(track.fullResArtwork, localFallbackFile = artCacheFileFor(track))
        }
        if (!currentCoroutineContext().isActive) return
        if (extracted != null) {
            applyTrackArtworkColors(extracted, isDarkMode)
        } else {
            backgroundColor = Color(0xFF1E1E1E)
        }
    }

    private fun parseHexColor(hex: String): Color? {
        val clean = hex.removePrefix("#")
        if (clean.length != 6) return null
        return runCatching { Color(0xFF000000.toInt() or clean.toInt(16)) }.getOrNull()
    }

    /**
     * The transition saved in Mix Mode for the pair (playing track -> [next]), so a crossfade with no automix
     * plan to carry it (a manual skip, a plain crossfade) still performs what was drawn in the editor.
     */
    private fun savedPairPlanTo(next: Track): com.alananasss.kittytune.audio.automix.TransitionPlan? {
        val outgoing = MusicManager.player.currentMediaItem?.track ?: return null
        if (outgoing.id == next.id) return null
        val navId = currentContext?.navigationId ?: return null
        return runCatching {
            com.alananasss.kittytune.audio.automix.TransitionStore.loadAny(navId, outgoing.id, next.id)
        }.getOrNull()?.takeUnless { it.isAuto }
    }

    private fun playRobustly(
        index: Int,
        autoPlay: Boolean = true,
        startPosition: Long = 0L,
        isCrossfade: Boolean = false
    ) {
        if (index !in _queue.indices) return

        val trackToPlay = _queue[index]
        val selectedKey = trackToPlay.playbackKey()
        failedPlaybackKey = null
        MusicManager.isLoadingTrack = true
        isLoading = true
        currentStreamSource = trackToPlay.source

        if (isCrossfade && MusicManager.isPrebuffered(trackToPlay)) {
            val emptyItem = com.alananasss.kittytune.media.MediaItem.Builder()
                .setMediaId(trackToPlay.id.toString())
                .setTrack(trackToPlay)
                .build()
            playJob?.cancel()
            playJob = viewModelScope.launch(Dispatchers.Main.immediate) {
                try {
                    // A skip may have replaced this load while it was resolving. The newer
                    // selection owns the player now; starting this one would play two tracks.
                    if (currentQueueIndex != index || currentTrack?.playbackKey() != selectedKey) return@launch
                    val shouldPlay = autoPlay && MusicManager.playWhenReadyRequested && playWhenReady
                    if (shouldPlay) {
                        val crossfadeDurationMs = playerPrefs.getCrossfadeDuration() * 1000L
                        val automixPlan = if (playerPrefs.getAutomixEnabled()) com.alananasss.kittytune.audio.automix.AutomixManager.currentAutomixPlan else null
                        MusicManager.crossfadeToMediaItem(emptyItem, startPosition, crossfadeDurationMs, automixPlan, savedPairPlanTo(trackToPlay))
                        isLoading = MusicManager.player.isLoading
                        isPlaying = MusicManager.player.isPlaying
                        currentPosition = MusicManager.player.currentPosition.coerceAtLeast(0L)
                        if (MusicManager.player.duration > 0) duration = MusicManager.player.duration
                        startProgressUpdate()
                        preloadNextTrack(index + 1)
                    } else {
                        playRobustly(index, autoPlay = autoPlay, startPosition = startPosition)
                        return@launch
                    }
                    MusicManager.isLoadingTrack = false
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Logger.w("PlayerViewModel", "Could not start transition: ${e.message}")
                    reportPlaybackFailure(trackToPlay)
                }
            }
            return
        }

        if (!isCrossfade) {
            MusicManager.releasePrebuffered()
        }

        playJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.IO) {
            Logger.e(
                "PlayerViewModel",
                "playRobustly started for trackId=${trackToPlay.id} with startPosition=$startPosition, autoPlay=$autoPlay"
            )
            var resolvedUrl: String? = null
            var offlineKeySetId: ByteArray? = null
            val localTrack = findLocalTrack(trackToPlay)

            try {
                val savedAudio = localTrack?.let(DownloadHealth::playablePath)
                if (savedAudio != null) {
                    if (savedAudio.startsWith("exo_cache://")) {
                        val parts = savedAudio.removePrefix("exo_cache://").split("::", limit = 3)
                        val cachedStreamUrl = parts.getOrNull(1)
                        val tokenStr = parts.getOrNull(2)

                        if (!cachedStreamUrl.isNullOrEmpty()) {
                            resolvedUrl = cachedStreamUrl
                            if (!tokenStr.isNullOrEmpty()) {
                                offlineKeySetId = java.util.Base64.getDecoder().decode(tokenStr)
                            }
                        }
                    } else {
                        resolvedUrl = savedAudio
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            var resolvedMimeType: String? = null
            var resolvedStream: com.alananasss.kittytune.data.ResolvedStream? = null
            val isLocal = trackToPlay.source == "local" || (resolvedUrl != null && !resolvedUrl.startsWith("http"))

            if (resolvedUrl == null) {
                // Not downloaded, resolve from network / streamCache
                try {
                    val resolved = StreamResolver.resolveStreamWithDrm(trackToPlay)
                    resolvedStream = resolved
                    resolvedUrl = resolved?.url
                    resolvedMimeType = resolved?.mimeType

                    // Cache DRM token if present (streaming JWT)
                    if (resolved?.isDrmProtected == true && resolved.licenseAuthToken != null) {
                        MusicManager.putDrmToken(trackToPlay.id, resolved.licenseAuthToken)
                        println("DRM token pre-cached for track ${trackToPlay.id}")
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Logger.e("PlayerViewModel", "Failed to resolve stream for track ${trackToPlay.id}: ${e.message}")
                }
            }

            val finalStreamSource = if (isLocal) {
                "local"
            } else {
                resolvedStream?.source ?: trackToPlay.source ?: "soundcloud"
            }

            if (resolvedUrl == null) {
                withContext(Dispatchers.Main) {
                    if (currentQueueIndex == index && currentTrack?.playbackKey() == selectedKey) {
                        reportPlaybackFailure(trackToPlay)
                    }
                }
                return@launch
            }

            val artwork = localTrack?.savedArtworkUri()
            val playbackTrack = if (artwork == trackToPlay.localArtworkUri) trackToPlay else trackToPlay.copy(localArtworkUri = artwork)
            val newMediaItem = buildMediaItem(playbackTrack, null, resolvedUrl, offlineKeySetId, resolvedMimeType)

            withContext(Dispatchers.Main) {
                try {
                    // The resolution above can outlive a quick skip. Never let a stale result
                    // overwrite the track that is selected now.
                    if (currentQueueIndex != index || currentTrack?.playbackKey() != selectedKey) return@withContext
                    currentStreamSource = finalStreamSource
                    queueChunkingJob?.cancel()

                    val shouldPlay = autoPlay && MusicManager.playWhenReadyRequested && playWhenReady
                    val crossfadeDurationMs = playerPrefs.getCrossfadeDuration() * 1000L
                    val automixPlan = if (playerPrefs.getAutomixEnabled()) com.alananasss.kittytune.audio.automix.AutomixManager.currentAutomixPlan else null
                    if (shouldPlay && isCrossfade && (automixPlan != null || crossfadeDurationMs > 0) && MusicManager.player.isPlaying && startPosition == 0L) {
                        MusicManager.crossfadeToMediaItem(newMediaItem, startPosition, crossfadeDurationMs, automixPlan, savedPairPlanTo(trackToPlay))
                        startProgressUpdate()
                    } else {
                        if (!shouldPlay) MusicManager.player.playWhenReady = false
                        MusicManager.player.setMediaItem(newMediaItem, startPosition)
                        MusicManager.player.prepare()
                        if (shouldPlay) {
                            MusicManager.player.play()
                        } else {
                            MusicManager.player.pause()
                            progressUpdateJob?.cancel()
                        }
                        MusicManager.applyEffects(effectsState)
                    }
                    isLoading = MusicManager.player.isLoading
                    isPlaying = MusicManager.player.isPlaying
                    MusicManager.isLoadingTrack = false

                    preloadNextTrack(index + 1)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Logger.w("PlayerViewModel", "Could not prepare ${trackToPlay.id}: ${e.message}")
                    reportPlaybackFailure(trackToPlay)
                }
            }
        }
    }

    private fun localAudioFile(uri: String): File? = when {
        uri.startsWith("file:") -> runCatching { File(java.net.URI(uri)) }.getOrNull()
        uri.contains("://") || com.alananasss.kittytune.utils.SignedUrl.isNetworkUrl(uri) -> null
        else -> File(uri)
    }

    /**
     * Stops using [file], which [track] just failed to play from. True when the song has another source.
     *
     * A damaged download is fetched again in the background; a damaged cache file is dropped. A file of the user's
     * own is all there is of that song.
     */
    private suspend fun setAsideDamagedFile(track: Track, file: File): Boolean = withContext(Dispatchers.IO) {
        val local = findLocalTrack(track)
        when {
            local?.isUserLocalMedia == true || track.source == "local" -> false
            local != null && local.localAudioPath.isNotEmpty() && File(local.localAudioPath) == file -> {
                // Gone rather than damaged: it is streamed anyway, and the drive it is on may come back.
                if (file.exists()) {
                    DownloadHealth.markBroken(track.id)
                    DownloadManager.repairDownload(track)
                }
                true
            }
            else -> {
                com.alananasss.kittytune.data.cache.AudioCache.evict(track)
                true
            }
        }
    }

    /** Real playback again: earlier failures no longer count against the queue or this song. */
    private fun notePlaybackHealthy(positionMs: Long) {
        if (skippedFailuresInARow > 0 && positionMs >= PLAYBACK_HEALTHY_MS) skippedFailuresInARow = 0
        if (consecutivePlayerErrors > 0 && positionMs - playbackErrorPositionMs >= RETRIES_RESTORED_MS) consecutivePlayerErrors = 0
    }

    /** [track] cannot be played: goes on to the next song that can, or stops here and says so. */
    private fun reportPlaybackFailure(track: Track) {
        if (currentTrack?.playbackKey() != track.playbackKey() ||
            com.alananasss.kittytune.core.AppInstance.isShuttingDown
        ) return
        val index = currentQueueIndex
        val together = com.alananasss.kittytune.data.together.Together
        val followsAnother = together.active.value?.let { !together.isHostOf(it) } == true
        val wanted = playWhenReady && MusicManager.playWhenReadyRequested
        if (!wanted || followsAnother || lyricsEditorHold || !playerPrefs.getContinuousPlaybackEnabled()) {
            stopOnPlaybackFailure(track)
            return
        }
        playbackFailureJob?.cancel()
        playbackFailureJob = viewModelScope.launch {
            val online = com.alananasss.kittytune.core.NetworkMonitor.check()
            val queue = _queue.toList()
            val next = PlaybackFailureSkip.next(queue.size, index, repeatMode, skippedFailuresInARow) { candidate ->
                val song = queue[candidate]
                !com.alananasss.kittytune.data.BlockManager.isBlocked(song) &&
                    (online || withContext(Dispatchers.IO) {
                        findLocalTrack(song)?.let(DownloadHealth::playablePath) != null ||
                            com.alananasss.kittytune.data.cache.AudioCache.lookup(song) != null
                    })
            }
            if (currentQueueIndex != index || currentTrack?.playbackKey() != track.playbackKey()) return@launch
            val target = next?.takeIf { _queue.getOrNull(it) === queue[it] }
            if (target == null || !playWhenReady || !MusicManager.playWhenReadyRequested) {
                stopOnPlaybackFailure(track)
                return@launch
            }
            val inARow = skippedFailuresInARow + 1
            emitUiEvent(str("track_playback_skipped", track.title?.takeIf { it.isNotBlank() } ?: str("untitled_track")))
            // This job is cancelled by the selection below; nothing suspends after it.
            playTrackAtIndex(target, addToHistory = false)
            skippedFailuresInARow = inARow
        }
    }

    private fun stopOnPlaybackFailure(track: Track) {
        skippedFailuresInARow = 0
        failedPlaybackKey = track.playbackKey()
        playWhenReady = false
        MusicManager.playWhenReadyRequested = false
        player.playWhenReady = false
        MusicManager.stop()
        MusicManager.isLoadingTrack = false
        isLoading = false
        isPlaying = false
        currentStreamSource = track.source
        emitUiEvent(str("track_playback_unavailable"))
        updateMprisMedia()
    }

    private fun refreshPreloadedNext() {
        while (player.mediaItemCount > player.currentMediaItemIndex + 1) {
            player.removeMediaItem(player.mediaItemCount - 1)
        }
        preloadNextTrack(currentQueueIndex + 1)
    }

    private fun updateLoudnessPlan(nextIndex: Int = currentQueueIndex + 1) {
        if (!effectsState.isNormalizationEnabled) {
            com.alananasss.kittytune.data.TrackLoudnessRepository.cancelPrefetch()
            return
        }
        val upcoming = (0 until 3).mapNotNull { offset ->
            val index = nextIndex + offset
            when {
                index < _queue.size -> _queue[index]
                repeatMode == RepeatMode.ALL && _queue.isNotEmpty() -> _queue[index % _queue.size]
                else -> null
            }
        }
        com.alananasss.kittytune.data.TrackLoudnessRepository.prefetch(upcoming)
    }

    private fun preloadNextTrack(nextIndex: Int) {
        // Nothing waits behind the song while its lyrics are being timed: it must stop at its end.
        if (lyricsEditorHold) return
        preloadJob?.cancel()
        prefetchWarmJob?.cancel()
        val playingIndex = currentQueueIndex
        val playingTrack = _queue.getOrNull(playingIndex) ?: return

        // Measure the coming tracks' loudness now, so normalization has each one's gain the moment
        // it starts instead of learning it on air.
        updateLoudnessPlan(nextIndex)

        if (repeatMode == RepeatMode.ONE) return
        val targetIndex = if (nextIndex >= _queue.size) {
            if (repeatMode == RepeatMode.ALL && _queue.isNotEmpty()) 0 else return
        } else nextIndex

        val nextTrack = _queue[targetIndex]
        if (com.alananasss.kittytune.data.BlockManager.isBlocked(nextTrack)) return

        preloadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                var resolvedUrl: String? = null
                var offlineKeySetId: ByteArray? = null

                val db = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                val localTrack = db.getTrack(nextTrack.id)?.takeIf { it.matchesPlayback(nextTrack) }
                val savedAudio = localTrack?.let(DownloadHealth::playablePath)
                if (savedAudio != null) {
                    if (savedAudio.startsWith("exo_cache://")) {
                        val parts = savedAudio.removePrefix("exo_cache://").split("::", limit = 3)
                        resolvedUrl = parts.getOrNull(1)
                        val tokenStr = parts.getOrNull(2)
                        if (!tokenStr.isNullOrEmpty()) offlineKeySetId = java.util.Base64.getDecoder().decode(tokenStr)
                    } else {
                        resolvedUrl = savedAudio
                    }
                }

                var resolvedMimeType: String? = null
                if (resolvedUrl == null) {
                    val resolved = StreamResolver.resolveStreamWithDrm(nextTrack)
                    resolvedUrl = resolved?.url
                    resolvedMimeType = resolved?.mimeType
                    if (resolved?.isDrmProtected == true && resolved.licenseAuthToken != null) {
                        MusicManager.putDrmToken(nextTrack.id, resolved.licenseAuthToken)
                    }
                    resolved?.url?.let { warmHlsHead(it, nextTrack) }
                }

                if (resolvedUrl != null) {
                    val nextMediaItem = buildMediaItem(nextTrack, null, resolvedUrl, offlineKeySetId, resolvedMimeType)
                    withContext(Dispatchers.Main) {
                        if (isActive && currentQueueIndex == playingIndex &&
                            _queue.getOrNull(targetIndex) === nextTrack &&
                            player.currentMediaItem?.track?.playbackKey() == playingTrack.playbackKey() &&
                            player.mediaItemCount == player.currentMediaItemIndex + 1) {
                            player.addMediaItem(nextMediaItem)
                        }
                    }
                }
                prefetchTrackColors(nextTrack)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Second stage: warm the StreamResolver cache for the track AFTER next, so
        // skipping forward never waits on stream resolution (issue #27). No media
        // item is appended — only the resolved URL is cached.
        val warmUpIndex = when {
            nextIndex + 1 < _queue.size -> nextIndex + 1
            repeatMode == RepeatMode.ALL && _queue.isNotEmpty() -> 0
            else -> null
        }?.takeIf { it in _queue.indices }
        val warmUpTrack = warmUpIndex?.let { _queue[it] }

        // Third stage: keep those URLs alive. They are CDN links signed for about three
        // minutes, so staying on one track longer than that used to leave the whole prefetch
        // holding dead links — and the skip that followed spent FFmpeg's reconnect backoff on
        // a certain 403 before anything re-resolved. Topping them up costs a cache lookup
        // until one actually lapses.
        prefetchWarmJob = viewModelScope.launch(Dispatchers.IO) {
            warmUpTrack?.let {
                warmStreamCache(it)
                prefetchTrackColors(it)
            }
            while (isActive) {
                delay(PREFETCH_REWARM_INTERVAL_MS)
                if (!MusicManager.player.isPlaying) continue
                // The playing track is on the list too: a seek is a fresh range request, so the
                // engine needs a live URL for it as much as the queue needs one for the skip.
                listOfNotNull(currentTrack, nextTrack, warmUpTrack)
                    .distinctBy { it.id }
                    .forEach { warmStreamCache(it) }
            }
        }
    }

    /** Resolves [track] into the StreamResolver cache, unless it is already a local file. */
    private suspend fun warmStreamCache(track: Track) {
        try {
            val local = com.alananasss.kittytune.data.local.AppDatabase.downloadDao.getTrack(track.id)
            if (local != null && local.localAudioPath.isNotEmpty() &&
                !local.localAudioPath.startsWith("exo_cache://")
            ) return // local file — nothing to resolve

            val stream = StreamResolver.resolveStreamWithDrm(track)
            // The tracks up next also get their first seconds fetched, so a skip plays at once.
            if (track.id != currentTrack?.id) stream?.url?.let { warmHlsHead(it, track) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun warmHlsHead(url: String, track: Track) {
        val headers = MusicManager.player.buildHeaders(track)
        com.alananasss.kittytune.audio.HlsHeadCache.warm(url, headers)
        com.alananasss.kittytune.audio.ProgressiveHeadCache.warm(url, headers)
    }

    private fun isColorDark(color: Int): Boolean {
        val r = (color shr 16) and 0xFF;
        val g = (color shr 8) and 0xFF;
        val b = color and 0xFF
        val darkness = 1 - (0.299 * r + 0.587 * g + 0.114 * b) / 255
        return darkness >= 0.5
    }

    private fun buildMediaItem(
        track: Track,
        bitmap: com.alananasss.kittytune.core.image.ArgbImage?,
        urlOverride: String? = null,
        offlineKeySetId: ByteArray? = null,
        mimeTypeOverride: String? = null,
    ): MediaItem {
        // The desktop engine resolves the real stream URL itself; pass an override if we have one,
        // else attach the Track so the Player shim resolves via StreamResolver at load time.
        val uri = urlOverride ?: "soundtune://track/${track.id}"

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title ?: str("untitled_track"))
            .setArtist(track.displayArtist.ifBlank { track.user?.username ?: str("unknown_artist") })
            .setArtworkUri(track.fullResArtwork)

        if (bitmap != null) {
            try {
                val jpeg = com.alananasss.kittytune.core.image.SkiaImages.encode(
                    com.alananasss.kittytune.core.image.SkiaImages.fromArgb(bitmap), com.alananasss.kittytune.core.image.SkiaImages.Format.JPEG,
                )
                metadataBuilder.setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            } catch (_: Exception) {
            }
        }

        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(track.id.toString())
            .setMediaMetadata(metadataBuilder.build())
            .setTrack(track)

        val resolvedMimeType = when {
            mimeTypeOverride != null -> mimeTypeOverride
            urlOverride != null && (urlOverride.contains(".m3u8") || urlOverride.contains("m3u8")) -> "application/x-mpegURL"
            urlOverride != null && (urlOverride.contains(".mpd") || urlOverride.contains("mpd") || com.alananasss.kittytune.audio.providers.tidal.TidalAudioProvider.isLiveManifestUri(urlOverride)) -> "application/dash+xml"
            else -> null
        }
        if (resolvedMimeType != null) {
            builder.setMimeType(resolvedMimeType)
        }

        return builder.build()
    }
}

private const val KEY_FULL_PLAYER_MATERIAL_APP_COLORS = "full_player_material_app_colors"
private const val KEY_FULL_PLAYER_SHOW_SOURCE_LOGO = "full_player_show_source_logo"
private const val KEY_FULL_PLAYER_SHOW_CODEC = "full_player_show_codec"
private const val KEY_FULL_PLAYER_SHOW_MOMENTS = "full_player_show_moments"
