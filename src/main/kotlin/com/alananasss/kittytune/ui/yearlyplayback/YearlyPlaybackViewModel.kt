package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.yearlyplayback.ApiYearlyPlaybackAsset
import com.alananasss.kittytune.data.yearlyplayback.ApiYearlyTrackStub
import com.alananasss.kittytune.data.yearlyplayback.ArtboardAction
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.data.yearlyplayback.ErrorType
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackAudioPlayer
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackData
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackEvent
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackRepository
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackState
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackVariant
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WrappedDisplayMode {
    STORY,
    BENTO,
}

data class WrappedSlideTimingState(
    val generation: Int = 0,
    val slideIndex: Int = 0,
    val durationMs: Long = 7000L,
    val initialProgress: Float = 0f,
    val remainingMs: Long = 7000L,
    val isRunning: Boolean = false,
    val resetRiveTimeline: Boolean = true,
)

class YearlyPlaybackViewModel(
    private val repository: YearlyPlaybackRepository = YearlyPlaybackRepository(),
    audioEnabled: Boolean = true,
    private val observeLikedPlaylists: Boolean = true,
    private val scopeOverride: CoroutineScope? = null,
    private val monoMillisClock: () -> Long = { System.nanoTime() / 1_000_000L },
) : ViewModel() {

    private val effectiveScope: CoroutineScope
        get() = scopeOverride ?: viewModelScope

    private val audioPlayer = YearlyPlaybackAudioPlayer(effectiveScope, enabled = audioEnabled)

    private val _state = MutableStateFlow<YearlyPlaybackState>(YearlyPlaybackState.Prepare.InitData)
    val state: StateFlow<YearlyPlaybackState> = _state.asStateFlow()

    private val _blocks = MutableStateFlow<List<Block>>(emptyList())
    val blocks: StateFlow<List<Block>> = _blocks.asStateFlow()

    private val _imageAssets = MutableStateFlow<Map<String, String>>(emptyMap())
    val imageAssets: StateFlow<Map<String, String>> = _imageAssets.asStateFlow()

    private val _allAssets = MutableStateFlow<List<ApiYearlyPlaybackAsset>>(emptyList())
    val allAssets: StateFlow<List<ApiYearlyPlaybackAsset>> = _allAssets.asStateFlow()

    private val _rivBytes = MutableStateFlow<ByteArray?>(null)
    val rivBytes: StateFlow<ByteArray?> = _rivBytes.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _displayMode = MutableStateFlow(WrappedDisplayMode.STORY)
    val displayMode: StateFlow<WrappedDisplayMode> = _displayMode.asStateFlow()

    private val _slideGeneration = MutableStateFlow(0)
    val slideGeneration: StateFlow<Int> = _slideGeneration.asStateFlow()

    private val _slideTiming = MutableStateFlow(WrappedSlideTimingState())
    val slideTiming: StateFlow<WrappedSlideTimingState> = _slideTiming.asStateFlow()

    private val _likedPlaylistUrns = MutableStateFlow<Set<String>>(emptySet())
    val likedPlaylistUrns: StateFlow<Set<String>> = _likedPlaylistUrns.asStateFlow()

    private val _events = MutableSharedFlow<YearlyPlaybackEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<YearlyPlaybackEvent> = _events.asSharedFlow()

    val currentSnippetTrack: StateFlow<ApiYearlyTrackStub?> = audioPlayer.currentTrackStub
    val isSnippetBuffering: StateFlow<Boolean> = audioPlayer.isBuffering

    var target: YearlyPlaybackTarget by mutableStateOf(YearlyPlaybackTarget.FAN)
        private set
    var variant: YearlyPlaybackVariant by mutableStateOf(YearlyPlaybackVariant.CURRENT_YEAR)
        private set
    var currentYear: Int by mutableStateOf(2026)
        private set

    private var trackedPlaylistUrns: Set<String> = emptySet()
    private var autoAdvanceJob: Job? = null
    private var loadDataJob: Job? = null
    private var rivFetchJob: Job? = null
    private var fontPreloadJob: Job? = null
    private var waitingForInitialRender: Boolean = false
    private var stageReady: Boolean = true
    private var slideTotalMs: Long = 7000L
    private var slideElapsedMs: Long = 0L
    private var activeRunStartedAtMs: Long? = null
    private var loadedKey: Triple<YearlyPlaybackTarget, YearlyPlaybackVariant, Int>? = null

    init {
        if (observeLikedPlaylists) {
            effectiveScope.launch {
                LikeRepository.likedPlaylists.collect {
                    if (trackedPlaylistUrns.isNotEmpty()) {
                        refreshLikedPlaylistUrns()
                    }
                }
            }
        }
    }

    fun loadData(
        target: YearlyPlaybackTarget = YearlyPlaybackTarget.FAN,
        variant: YearlyPlaybackVariant = YearlyPlaybackVariant.CURRENT_YEAR,
        year: Int = 2026,
        force: Boolean = false,
    ) {
        val requestKey = Triple(target, variant, year)
        if (!force && requestKey == loadedKey && _blocks.value.isNotEmpty()) return

        this.target = target
        this.variant = variant
        this.currentYear = year
        loadedKey = requestKey

        loadDataJob?.cancel()
        rivFetchJob?.cancel()
        fontPreloadJob?.cancel()
        cancelAutoAdvance()
        audioPlayer.stop()
        _blocks.value = emptyList()
        _allAssets.value = emptyList()
        _imageAssets.value = emptyMap()
        _rivBytes.value = null
        _currentIndex.value = 0
        _isPaused.value = false
        waitingForInitialRender = false
        slideTotalMs = 7000L
        slideElapsedMs = 0L
        activeRunStartedAtMs = null
        trackedPlaylistUrns = emptySet()
        _likedPlaylistUrns.value = emptySet()

        fontPreloadJob = effectiveScope.launch(Dispatchers.IO) {
            if (NativeRiveBridge.ensureLoaded()) {
                NativeRiveBridge.registerBundledFallbackFontOnce()
                NativeRiveBridge.preloadSystemFallbackFontsOnce()
            }
        }

        loadDataJob = effectiveScope.launch {
            _state.value = YearlyPlaybackState.Prepare.InitData
            // Kick off speculative `.riv` fetch/cache check in parallel with GraphQL so the phone
            // stage starts preparing right away without leaving an empty frame.
            val predictedRivJob = async(Dispatchers.IO) {
                repository.fetchOrLoadCachedRivBytes(null, year, target)
            }
            val result = repository.fetchData(target, variant, year)
            result.onSuccess { data ->
                val resolvedRiv = if (data.riveAssetUrl.isNullOrBlank()) {
                    predictedRivJob.await()
                } else {
                    withContext(Dispatchers.IO) {
                        val specific = repository.fetchOrLoadCachedRivBytes(data.riveAssetUrl, year, target)
                        specific ?: predictedRivJob.await()
                    }
                }
                applyLoadedData(data, resolvedRiv)
            }.onFailure { err ->
                predictedRivJob.cancel()
                Logger.e("YearlyPlaybackVM", "Failed fetching yearly playback: ${err.message}")
                loadedKey = null
                _state.value = YearlyPlaybackState.Error(ErrorType.NETWORK)
            }
        }
    }

    internal fun applyLoadedDataForTest(
        data: YearlyPlaybackData,
        preloadedRivBytes: ByteArray? = null,
    ) = applyLoadedData(data, preloadedRivBytes)

    private fun applyLoadedData(
        data: YearlyPlaybackData,
        preloadedRivBytes: ByteArray? = null,
    ) {
        val loadedBlocks = data.blocks.map { block ->
            if (
                observeLikedPlaylists &&
                block is Block.SavePlaylist &&
                LikeRepository.isPlaylistLiked(extractPlaylistId(block.playlistUrn))
            ) {
                block.copy(isLiked = true)
            } else {
                block
            }
        }
        if (loadedBlocks.isEmpty()) {
            _state.value = YearlyPlaybackState.Empty
            return
        }

        _allAssets.value = data.imageAssets
        _imageAssets.value = data.imageAssets.associate { it.assetId to it.sizedUrl("t500x500") }
        trackedPlaylistUrns = extractPlaylistUrns(loadedBlocks)
        refreshLikedPlaylistUrns()
        _blocks.value = loadedBlocks
        _currentIndex.value = 0
        _rivBytes.value = preloadedRivBytes

        val firstBlock = loadedBlocks[0]
        resetClockForBlock(firstBlock, incrementGeneration = true)
        stageReady = !(preloadedRivBytes != null && firstBlock is Block.ArtBoard)
        waitingForInitialRender = !stageReady && _displayMode.value == WrappedDisplayMode.STORY
        _state.value = YearlyPlaybackState.Display(
            block = firstBlock,
            totalBlocks = loadedBlocks.size,
            durationMs = firstBlock.durationMs,
        )
        _events.tryEmit(YearlyPlaybackEvent.Start)
        audioPlayer.playTrackSnippet(firstBlock.backgroundTrack)
        if (_displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value && !waitingForInitialRender && stageReady) {
            startAutoAdvanceRemaining(resetRiveTimeline = true)
        } else {
            emitTiming(isRunning = false, resetRiveTimeline = true)
        }
    }

    fun setStageReady(ready: Boolean) {
        if (stageReady == ready) return
        stageReady = ready
        if (!ready) {
            waitingForInitialRender = true
            if (_displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value) {
                commitElapsedMs()
                cancelAutoAdvance()
                emitTiming(isRunning = false, resetRiveTimeline = false)
            }
        } else {
            waitingForInitialRender = false
            if (_displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value && _blocks.value.isNotEmpty()) {
                if (slideElapsedMs >= slideTotalMs - 80L) {
                    if (_currentIndex.value < _blocks.value.lastIndex) nextBlock() else selectBlock(_currentIndex.value)
                } else {
                    startAutoAdvanceRemaining(resetRiveTimeline = false)
                }
            }
        }
    }

    fun onStageFirstFrameReady() {
        stageReady = true
        if (!waitingForInitialRender) return
        waitingForInitialRender = false
        if (_blocks.value.getOrNull(_currentIndex.value) == null) return
        if (_displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value) {
            startAutoAdvanceRemaining(resetRiveTimeline = false)
        }
    }

    fun selectBlock(index: Int) {
        val list = _blocks.value
        if (list.isEmpty()) return
        waitingForInitialRender = false
        val clamped = index.coerceIn(0, list.lastIndex)
        val cur = _currentIndex.value
        val block = list[clamped]
        _currentIndex.value = clamped
        resetClockForBlock(block, incrementGeneration = true)

        if (clamped != cur) {
            _state.value = YearlyPlaybackState.Display(
                block = block,
                totalBlocks = list.size,
                durationMs = block.durationMs,
            )
            _events.tryEmit(
                if (clamped > cur) YearlyPlaybackEvent.Next(cur, clamped)
                else YearlyPlaybackEvent.Previous(cur, clamped)
            )
            audioPlayer.playTrackSnippet(block.backgroundTrack)
        } else {
            // Re-selecting the active slide (e.g. from Bento or timeline tap) must restart both Rive & progress.
            _state.value = YearlyPlaybackState.Display(
                block = block,
                totalBlocks = list.size,
                durationMs = block.durationMs,
            )
        }

        if (_displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value) {
            startAutoAdvanceRemaining(resetRiveTimeline = true)
        } else {
            cancelAutoAdvance()
            emitTiming(isRunning = false, resetRiveTimeline = true)
        }
    }

    fun nextBlock() {
        val list = _blocks.value
        if (list.isEmpty()) return
        val cur = _currentIndex.value
        if (cur < list.lastIndex) {
            selectBlock(cur + 1)
        } else {
            slideElapsedMs = slideTotalMs
            activeRunStartedAtMs = null
            cancelAutoAdvance()
            _isPaused.value = true
            emitTiming(isRunning = false, resetRiveTimeline = false)
        }
    }

    fun previousBlock() {
        val list = _blocks.value
        if (list.isEmpty()) return
        val cur = _currentIndex.value
        if (cur > 0) {
            selectBlock(cur - 1)
        } else {
            selectBlock(0)
        }
    }

    fun togglePause() {
        if (_isPaused.value) resumePlayback() else pausePlayback()
    }

    fun pausePlayback() {
        if (_isPaused.value) return
        _isPaused.value = true
        commitElapsedMs()
        cancelAutoAdvance()
        emitTiming(isRunning = false, resetRiveTimeline = false)
        audioPlayer.pause()
        _events.tryEmit(YearlyPlaybackEvent.Pause(_currentIndex.value))
    }

    fun resumePlayback() {
        if (!_isPaused.value) return
        _isPaused.value = false
        _events.tryEmit(YearlyPlaybackEvent.Resume(_currentIndex.value))
        audioPlayer.resume()
        if (_displayMode.value == WrappedDisplayMode.STORY) {
            when {
                waitingForInitialRender -> emitTiming(isRunning = false, resetRiveTimeline = false)
                slideElapsedMs >= slideTotalMs - 80L -> {
                    if (_currentIndex.value < _blocks.value.lastIndex) nextBlock() else selectBlock(_currentIndex.value)
                }
                else -> startAutoAdvanceRemaining(resetRiveTimeline = false)
            }
        } else {
            emitTiming(isRunning = false, resetRiveTimeline = false)
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        audioPlayer.setMuted(next)
    }

    fun setDisplayMode(mode: WrappedDisplayMode) {
        if (_displayMode.value == mode) return
        if (mode == WrappedDisplayMode.BENTO) {
            commitElapsedMs()
            cancelAutoAdvance()
            waitingForInitialRender = false
            _displayMode.value = WrappedDisplayMode.BENTO
            emitTiming(isRunning = false, resetRiveTimeline = false)
        } else {
            _displayMode.value = WrappedDisplayMode.STORY
            val block = _blocks.value.getOrNull(_currentIndex.value) ?: return
            if (!stageReady) {
                waitingForInitialRender = true
                emitTiming(isRunning = false, resetRiveTimeline = false)
            } else {
                when {
                    _isPaused.value || waitingForInitialRender -> {
                        emitTiming(isRunning = false, resetRiveTimeline = false)
                    }
                    slideElapsedMs >= slideTotalMs - 80L -> {
                        if (_currentIndex.value < _blocks.value.lastIndex) {
                            nextBlock()
                        } else {
                            selectBlock(_currentIndex.value)
                        }
                    }
                    else -> {
                        startAutoAdvanceRemaining(resetRiveTimeline = false)
                    }
                }
            }
            if (slideTotalMs <= 0L) slideTotalMs = block.durationMs.coerceAtLeast(2500).toLong()
        }
    }

    fun jumpToSlideFromBento(index: Int) {
        _displayMode.value = WrappedDisplayMode.STORY
        if (_isPaused.value) {
            _isPaused.value = false
            audioPlayer.resume()
        }
        selectBlock(index)
    }

    fun toggleSavePlaylist(savePlaylist: Block.SavePlaylist) {
        togglePlaylistLike(savePlaylist.playlistUrn, savePlaylist.isLiked)
    }

    fun togglePlaylistLike(playlistUrn: String, currentState: Boolean? = null) {
        effectiveScope.launch {
            val isCurrentlyLiked = currentState
                ?: (_likedPlaylistUrns.value.contains(playlistUrn) ||
                    (observeLikedPlaylists && LikeRepository.isPlaylistLiked(extractPlaylistId(playlistUrn))))
            val updatedLike = !isCurrentlyLiked

            val currentList = _blocks.value.toMutableList()
            var updatedIndex = -1
            currentList.forEachIndexed { index, block ->
                if (block is Block.SavePlaylist && block.playlistUrn == playlistUrn) {
                    currentList[index] = block.copy(isLiked = updatedLike)
                    updatedIndex = index
                }
            }
            if (updatedIndex >= 0) {
                _blocks.value = currentList
                if (_currentIndex.value == updatedIndex) {
                    val updatedBlock = currentList[updatedIndex]
                    _state.value = YearlyPlaybackState.Display(
                        block = updatedBlock,
                        totalBlocks = currentList.size,
                        durationMs = updatedBlock.durationMs,
                    )
                }
            }

            _likedPlaylistUrns.value = if (updatedLike) {
                _likedPlaylistUrns.value + playlistUrn
            } else {
                _likedPlaylistUrns.value - playlistUrn
            }

            val plId = extractPlaylistId(playlistUrn)
            if (observeLikedPlaylists) {
                LikeRepository.togglePlaylistLike(plId, updatedLike, urn = playlistUrn)
                if (updatedLike) {
                    val fetched = repository.fetchPlaylistByUrn(playlistUrn)
                    if (fetched != null) {
                        val normalized = fetched.copy(
                            id = plId,
                            urn = fetched.urn ?: playlistUrn,
                        )
                        DownloadManager.importPlaylistToLibrary(
                            playlist = normalized,
                            tracks = fetched.tracks.orEmpty(),
                            syncToCloud = false,
                            likePlaylist = false,
                        )
                    }
                }
            }
            _events.tryEmit(YearlyPlaybackEvent.LikePlaylist(playlistUrn, updatedLike))
        }
    }

    fun handleArtboardAction(
        action: ArtboardAction,
        onNavigateToPlaylist: (String) -> Unit,
    ) {
        when (action) {
            is ArtboardAction.TogglePlaylistLike -> togglePlaylistLike(action.playlistUrn)
            is ArtboardAction.Deeplink -> {
                val link = action.deeplink.trim()
                when {
                    link.startsWith("soundcloud://playlists/") -> {
                        val rawId = link.removePrefix("soundcloud://playlists/").substringBefore('?').trim('/')
                        if (rawId.isNotEmpty()) onNavigateToPlaylist("soundcloud:playlists:$rawId")
                    }
                    link.startsWith("soundcloud://system-playlists/") -> {
                        val suffix = link.removePrefix("soundcloud://system-playlists/").substringBefore('?').trim('/')
                        if (suffix.isNotEmpty()) onNavigateToPlaylist("soundcloud:system-playlists:$suffix")
                    }
                    link.startsWith("https://") || link.startsWith("http://") -> {
                        runCatching { com.alananasss.kittytune.core.DesktopShell.open(link) }
                    }
                }
            }
        }
    }

    fun releaseForNavigationHandoff() {
        loadDataJob?.cancel()
        rivFetchJob?.cancel()
        fontPreloadJob?.cancel()
        cancelAutoAdvance()
        audioPlayer.stop(restoreMainIfPaused = false)
    }

    fun stop(restoreMainIfPaused: Boolean = true) {
        loadDataJob?.cancel()
        rivFetchJob?.cancel()
        fontPreloadJob?.cancel()
        cancelAutoAdvance()
        audioPlayer.stop(restoreMainIfPaused = restoreMainIfPaused)
    }

    override fun onCleared() {
        super.onCleared()
        loadDataJob?.cancel()
        rivFetchJob?.cancel()
        fontPreloadJob?.cancel()
        cancelAutoAdvance()
        audioPlayer.release(restoreMainIfPaused = false)
    }

    private fun computeElapsedMs(): Long {
        val started = activeRunStartedAtMs ?: return slideElapsedMs.coerceIn(0L, slideTotalMs)
        val delta = (monoMillisClock() - started).coerceAtLeast(0L)
        return (slideElapsedMs + delta).coerceIn(0L, slideTotalMs)
    }

    private fun commitElapsedMs(): Long {
        val elapsed = computeElapsedMs()
        slideElapsedMs = elapsed
        activeRunStartedAtMs = null
        return elapsed
    }

    private fun emitTiming(isRunning: Boolean, resetRiveTimeline: Boolean) {
        val total = slideTotalMs.coerceAtLeast(2500L)
        val elapsed = slideElapsedMs.coerceIn(0L, total)
        val remaining = (total - elapsed).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        _slideTiming.value = WrappedSlideTimingState(
            generation = _slideGeneration.value,
            slideIndex = _currentIndex.value,
            durationMs = total,
            initialProgress = progress,
            remainingMs = remaining,
            isRunning = isRunning,
            resetRiveTimeline = resetRiveTimeline,
        )
    }

    private fun resetClockForBlock(block: Block, incrementGeneration: Boolean = true) {
        if (incrementGeneration) {
            _slideGeneration.value = _slideGeneration.value + 1
        }
        slideTotalMs = block.durationMs.coerceAtLeast(2500).toLong()
        slideElapsedMs = 0L
        activeRunStartedAtMs = null
    }

    private fun startAutoAdvanceRemaining(resetRiveTimeline: Boolean) {
        cancelAutoAdvance()
        val total = slideTotalMs.coerceAtLeast(2500L)
        val elapsed = slideElapsedMs.coerceIn(0L, total)
        val remaining = (total - elapsed).coerceAtLeast(1L)
        activeRunStartedAtMs = monoMillisClock()
        emitTiming(isRunning = true, resetRiveTimeline = resetRiveTimeline)
        autoAdvanceJob = effectiveScope.launch {
            delay(remaining)
            if (isActive && _displayMode.value == WrappedDisplayMode.STORY && !_isPaused.value) {
                nextBlock()
            }
        }
    }

    private fun cancelAutoAdvance() {
        autoAdvanceJob?.cancel()
        autoAdvanceJob = null
    }

    private fun extractPlaylistUrns(blocks: List<Block>): Set<String> = buildSet {
        blocks.forEach { block ->
            when (block) {
                is Block.SavePlaylist -> add(block.playlistUrn)
                is Block.ArtBoard -> block.actions
                    .filterIsInstance<ArtboardAction.TogglePlaylistLike>()
                    .forEach { add(it.playlistUrn) }
                is Block.OpenInsights -> Unit
            }
        }
    }

    private fun refreshLikedPlaylistUrns() {
        if (!observeLikedPlaylists) return
        _likedPlaylistUrns.value = trackedPlaylistUrns.filterTo(mutableSetOf()) { urn ->
            LikeRepository.isPlaylistLiked(extractPlaylistId(urn))
        }
    }

    companion object {
        fun extractPlaylistId(urn: String): Long = YearlyPlaybackRepository.extractPlaylistId(urn)
    }
}
