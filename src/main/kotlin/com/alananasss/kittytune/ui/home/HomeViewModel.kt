    package com.alananasss.kittytune.ui.home

import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.SearchSourceOrder
import com.alananasss.kittytune.core.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.core.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alananasss.kittytune.data.HistoryRepository
import com.alananasss.kittytune.data.search.isYoutubeShort
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.RecentSearchRepository
import com.alananasss.kittytune.data.SearchCategory
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.search.ProviderLinks
import com.alananasss.kittytune.data.search.TrackVerification
import com.alananasss.kittytune.data.search.TrackVerifier
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.HistoryItem
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchUserAlbumsPageMobile
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.data.network.getPlaylistsPageMobile
import com.alananasss.kittytune.data.network.searchAlbumsPageMobile
import com.alananasss.kittytune.data.network.searchPlaylistsPageMobile
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.network.fetchTracksByIdsMobile
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.utils.Logger
    import com.alananasss.kittytune.data.SessionManager
    import com.google.gson.Gson
    import com.google.gson.reflect.TypeToken
    import kotlinx.coroutines.Dispatchers
    import kotlinx.coroutines.flow.MutableSharedFlow
    import kotlinx.coroutines.flow.asSharedFlow
    import kotlinx.coroutines.CancellationException
    import kotlinx.coroutines.Job
    import kotlinx.coroutines.async
    import kotlinx.coroutines.coroutineScope
    import kotlinx.coroutines.currentCoroutineContext
    import kotlinx.coroutines.delay
    import kotlinx.coroutines.ensureActive
    import com.alananasss.kittytune.data.DownloadManager
    import com.alananasss.kittytune.data.spotify.SpotifyRepository
    import com.alananasss.kittytune.ui.profile.ArtistRelease
    import com.alananasss.kittytune.ui.profile.forShelf
    import com.alananasss.kittytune.ui.profile.fetchReleaseData
    import com.alananasss.kittytune.ui.profile.loadReleaseAlbums
    import java.time.LocalDate
    import kotlinx.coroutines.flow.MutableStateFlow
    import kotlinx.coroutines.flow.collectLatest
    import kotlinx.coroutines.flow.combine
    import kotlinx.coroutines.flow.distinctUntilChanged
    import kotlinx.coroutines.flow.map
    import kotlinx.coroutines.flow.update
    import kotlinx.coroutines.flow.first
    import kotlinx.coroutines.launch
    import kotlinx.coroutines.sync.withLock
    import kotlinx.coroutines.withContext
    import okhttp3.Request
    import java.net.URLDecoder
    import java.util.Locale
    import java.util.regex.Pattern
    import androidx.compose.material.icons.Icons
    import androidx.compose.material.icons.rounded.*
    import androidx.compose.ui.graphics.vector.ImageVector
    import kotlinx.coroutines.awaitAll
    import com.alananasss.kittytune.utils.NetworkUtils

    data class HomeSection(
        val title: String,
        val subtitle: String? = null,
        val content: List<Any>,
        val type: SectionType,
        /** Stable key for app-built sections so custom ordering survives language/seed-title changes. */
        val id: String? = null,
        /** SoundCloud's id for the section, when it is one of theirs; also what a genre chip replaces. */
        val urn: String? = null,
        /** How SoundCloud draws it. Null for the sections this app builds itself, drawn by [type]. */
        val layout: HomeLayout? = null,
        /** One per item of [content], in the same order: "Based on …", who reposted it, why it is picked. */
        val notes: List<HomeItemNote?>? = null,
        /** The genre chips over a content wall. */
        val filters: List<HomeFilter>? = null,
        val promo: HomePromo? = null,
        /** Rows per column of a content wall, rows of a shortcut grid. */
        val rows: Int? = null,
        val columns: Int? = null,
        /** The extra tile of the shortcut grid ("Your likes"). */
        val action: HomeLink? = null,
    ) {
        /** Unique on one page, unlike the title: two shelves can share a name. */
        val key: String get() = urn ?: id ?: "own:$title"
    }

    enum class SectionType {
        TRACKS_ROW, ARTISTS_ROW, STATIONS_ROW, DISCOVERY_ROW, HIGHLIGHT_ROW
    }

    /** The section kinds of SoundCloud's GraphQL home ([com.alananasss.kittytune.data.sections.HomeSdui]). */
    enum class HomeLayout { CAROUSEL, CONTENT_WALL, PAIR, SPOTLIGHT, REPOSTS, UPDATES, PROMO, SHORTCUTS, LIST_PREVIEW }

    data class HomeItemNote(
        val text: String? = null,
        val actor: User? = null,
        val image: String? = null,
        val date: String? = null,
        /** For a repost: its own name, that of what was reposted, and the emoji left on it. */
        val repostUrn: String? = null,
        val repostOf: String? = null,
        val reactions: Map<String, Int>? = null,
        val myReactions: List<String>? = null,
    )

    data class HomeFilter(val caption: String, val selected: Boolean, val params: String, val color: String?)

    data class HomePromo(
        val headerImage: String?,
        val headerText: String?,
        val description: String?,
        val mainImage: String?,
        val background: String?,
        val hasMain: Boolean,
    )

    data class HomeLink(val caption: String?, val url: String?, val icon: String?)

    data class HomeCacheData(
        val user: User?,
        val sections: List<HomeSectionCache>
    )

    /** Every field past [users] is nullable: Gson leaves what an older cache lacks as null, whatever Kotlin says. */
    data class HomeSectionCache(
        val title: String,
        val subtitle: String?,
        val type: SectionType,
        val tracks: List<Track> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        val users: List<User> = emptyList(),
        val id: String? = null,
        val urn: String? = null,
        val layout: HomeLayout? = null,
        val notes: List<HomeItemNote?>? = null,
        val filters: List<HomeFilter>? = null,
        val promo: HomePromo? = null,
        val rows: Int? = null,
        val columns: Int? = null,
        val action: HomeLink? = null,
        /** The content's kinds in order ("TPU…"), so a mixed shelf comes back in its own order. */
        val order: String? = null,
    )
    
    enum class SearchFilter {
        ALL, TRACKS, ARTISTS, PLAYLISTS
    }
    
    enum class SearchSource {
        SOUNDCLOUD, YOUTUBE, YOUTUBE_MUSIC, SPOTIFY,

        /**
         * Catalogue only — see [com.alananasss.kittytune.data.applemusic.AppleMusicClient]. Apple's own
         * streams are DRM-protected, so a result here is a name to go and find on a source that plays:
         * "many artists don't upload their music to soundcloud, youtube, spotify" (issue #33).
         */
        APPLE_MUSIC,

        /**
         * Also catalogue only, and for a second reason on top of Apple's: reaching Yandex's audio needs a
         * signing secret out of their own client. See [com.alananasss.kittytune.data.yandex.YandexMusicClient].
         */
        YANDEX_MUSIC,

        DEEZER,
        TIDAL,
        QOBUZ,
    }

    /**
     * Why a Yandex search produced nothing, when the answer is not "nothing matched".
     *
     * Three states that all look like an empty list and are not the same thing to the person looking at it.
     */
    enum class YandexNotice { NOT_CONNECTED, REGION_BLOCKED, FAILED }
    
    class HomeViewModel(application: Application) : AndroidViewModel(application) {
        private val api = RetrofitClient.create()
        private val playerPrefs = PlayerPreferences()
        private val gson = com.alananasss.kittytune.core.SharedStrings.gson
        private val tokenManager = TokenManager
    
        private val _navigateTo = MutableSharedFlow<String>()
        val navigateTo = _navigateTo.asSharedFlow()
    
        private val _playTrack = MutableSharedFlow<Track>()
        val playTrack = _playTrack.asSharedFlow()
    
        private fun getString(resId: String): String = com.alananasss.kittytune.core.str(resId)
        private fun getString(resId: String, vararg args: Any): String = com.alananasss.kittytune.core.str(resId, *args)
    
        var userProfile by mutableStateOf<User?>(null)
    
        val homeSections = mutableStateListOf<HomeSection>()
        val historyFlow = HistoryRepository.getHistory()
    
        var isSearching by mutableStateOf(false)
        var searchQuery by mutableStateOf("")
        var activeFilter by mutableStateOf(SearchFilter.ALL)
        var isSearchLoading by mutableStateOf(false)
        var activeSearchSource by mutableStateOf(SearchSource.SOUNDCLOUD)

        /**
         * Master switch for the Verified filter, set in Settings. Off by default: comparing against
         * four catalogues is extra network work, so it stays out of search unless enabled.
         */
        var verifiedFilterEnabled by mutableStateOf(playerPrefs.getVerifiedFilterEnabled())
            private set

        /** Whether the current search is applying the Verified filter. */
        var verifiedOnly by mutableStateOf(verifiedFilterEnabled)
            private set

        /** Source-scoped identity of the rows the verifier could fully confirm. */
        var verifiedTrackKeys by mutableStateOf<Set<String>>(emptySet())
            private set

        var trackVerificationStatus by mutableStateOf(TrackVerification.Status.IDLE)
            private set

        /**
         * "All": every source the reader has switched on is asked at once, and the results come back grouped by source
         * (round 3 of the tester's list, 26). Apple Music and Yandex are left out: their results are names to find
         * elsewhere, not songs that play from here.
         */
        var searchAllPlatforms by mutableStateOf(false)

        fun onSearchAllPlatforms() {
            if (searchAllPlatforms) return
            searchAllPlatforms = true
            if (searchQuery.isNotBlank()) {
                searchPageJob?.cancel()
                searchJob?.cancel()
                searchJob = viewModelScope.launch { performSearch(searchQuery) }
            }
        }
    
    
        var isLoading by mutableStateOf(true)
        var isRefreshing by mutableStateOf(false)
        var isOfflineMode by mutableStateOf(!NetworkUtils.isInternetAvailable())
    
        val searchResultsTracks = mutableStateListOf<Track>()
        val searchResultsArtists = mutableStateListOf<User>()
        val searchResultsAlbums = mutableStateListOf<Playlist>()
        val searchResultsPlaylists = mutableStateListOf<Playlist>()
        val searchResultsYoutube = mutableStateListOf<Track>()
        val searchResultsYoutubeMusic = mutableStateListOf<Track>()
        private var youtubeMusicContinuation: String? = null
        val searchResultsSpotify = mutableStateListOf<Track>()

        val searchResultsDeezerTracks = mutableStateListOf<Track>()
        val searchResultsDeezerAlbums = mutableStateListOf<Playlist>()
        val searchResultsDeezerPlaylists = mutableStateListOf<Playlist>()
        val searchResultsDeezerArtists = mutableStateListOf<User>()

        val searchResultsTidalTracks = mutableStateListOf<Track>()
        val searchResultsTidalAlbums = mutableStateListOf<Playlist>()
        val searchResultsTidalPlaylists = mutableStateListOf<Playlist>()
        val searchResultsTidalArtists = mutableStateListOf<User>()

        val searchResultsQobuzTracks = mutableStateListOf<Track>()
        val searchResultsQobuzAlbums = mutableStateListOf<Playlist>()
        val searchResultsQobuzPlaylists = mutableStateListOf<Playlist>()
        val searchResultsQobuzArtists = mutableStateListOf<User>()

        /**
         * Apple Music hits, kept as catalogue entries rather than as tracks.
         *
         * Deliberately not `mutableStateListOf<Track>` like the others: nothing here can be handed to the
         * player, and a list whose type says so is what stops one reaching the queue by accident. Pressing
         * one goes through [com.alananasss.kittytune.data.applemusic.AppleMusicFallback] first (issue #33).
         */
        val searchResultsApple =
            mutableStateListOf<com.alananasss.kittytune.data.catalog.CatalogSong>()

        /** Why a Yandex search came back with nothing, when that was not simply "nothing matched". */
        var yandexNotice by mutableStateOf<YandexNotice?>(null)
            private set

        /** The spelling a SoundCloud search was retried with when what was typed found nothing; see [SearchQueryRepair]. */
        /** The last YouTube search failed (refused, offline...): not the same thing as finding nothing. */
        var youtubeSearchFailed by mutableStateOf(false)
            private set
        var searchCorrectedQuery by mutableStateOf<String?>(null)
            private set

        /** The Apple result currently being looked for on a source that streams, if any. */
        var resolvingAppleSongId by mutableStateOf<String?>(null)
            private set
        val searchResultsSpotifyAlbums = mutableStateListOf<com.alananasss.kittytune.data.spotify.SpotifyAlbum>()
        val searchResultsSpotifyPlaylists = mutableStateListOf<com.alananasss.kittytune.data.spotify.SpotifyPlaylist>()
        val searchResultsSpotifyTopUris = mutableStateListOf<String>()
        val searchResultsSpotifyArtists = mutableStateListOf<com.alananasss.kittytune.data.spotify.SpotifyArtist>()
    
        private var tracksNextUrl: String? = null
        private var artistsNextUrl: String? = null
        private var albumsNextUrl: String? = null
        private var playlistsNextUrl: String? = null
        var isSearchLoadingMore by mutableStateOf(false)
    
        private var searchJob: Job? = null
        private var searchPageJob: Job? = null
        private var searchGeneration = 0L
        val personalizedCategories = mutableStateListOf<SearchCategory>()
    
        // ── Search landing (issue #56) ──
        // What the search screen shows when the field is empty. Moods and genres used to be here as
        // two long chip walls; they are static lists of taste categories, and neither of them changes
        // with the listener, so they took the two most valuable rows on the screen to say nothing.
        // What is here instead is per-listener and either a chart or something already known: the
        // queries just run, the songs in the chart, and what the artists you liked have put out.

        /** What is proposed between the field and the results while words are being typed. */
        internal val suggester = com.alananasss.kittytune.data.search.SearchSuggester(
            scope = viewModelScope,
            loadIndex = { com.alananasss.kittytune.data.search.SearchLibrary.load(api, signedInToken()) },
            // Guests get them too: SoundCloud only wants its own app's client id for these.
            propose = { words -> if (isOfflineMode) emptyList() else api.autocomplete(words).collection.orEmpty().mapNotNull { it.query } },
        )

        private fun signedInToken(): String? =
            tokenManager.getAccessToken()?.takeIf { it.isNotEmpty() && !tokenManager.isGuestMode() && !isOfflineMode }

        /** The queries already run, newest first. */
        val recentSearches = mutableStateListOf<String>()
        private var recentSearchesJob: Job? = null

        /** Newest songs from the artists whose work is already in the liked list. */
        internal var artistReleases by mutableStateOf<List<ArtistRelease>>(emptyList())
            private set
        private val releaseRefresh = MutableStateFlow(0)

        private fun observeRecentSearches() {
            if (recentSearchesJob != null) return
            recentSearchesJob = viewModelScope.launch {
                RecentSearchRepository.recent().collect { terms ->
                    recentSearches.clear()
                    recentSearches.addAll(terms)
                }
            }
        }

        /** Called when a search is actually run, so a half-typed word never becomes history. */
        private fun recordSearch(query: String) {
            // Pause search history: nothing is written while the setting is on.
            if (playerPrefs.getPauseSearchHistory()) return
            viewModelScope.launch { RecentSearchRepository.record(query) }
        }

        fun forgetSearch(query: String) {
            viewModelScope.launch { RecentSearchRepository.forget(query) }
        }

        fun clearRecentSearches() {
            viewModelScope.launch { RecentSearchRepository.clear() }
            com.alananasss.kittytune.data.search.RecentVisits.clear()
        }

        /** Artists, tracks and playlists opened from search, newest first; see [RecentVisits]. */
        val recentVisits = com.alananasss.kittytune.data.search.RecentVisits.visits

        fun forgetVisit(visit: com.alananasss.kittytune.data.search.RecentVisits.Visit) =
            com.alananasss.kittytune.data.search.RecentVisits.forget(visit)

        /**
         * Something was opened from the results: it takes the place of the words typed to find it in the recent
         * list, and an artist picked for this query counts towards making them its best result next time.
         */
        private fun noteOpened(visit: com.alananasss.kittytune.data.search.RecentVisits.Visit) {
            // Queries, artists, tracks and playlists alike stay out of the recent searches.
            if (playerPrefs.getPauseSearchHistory()) return
            com.alananasss.kittytune.data.search.RecentVisits.record(visit)
            searchQuery.trim().takeIf { it.isNotEmpty() }?.let(::forgetSearch)
        }

        fun noteOpenedArtist(user: User) {
            if (playerPrefs.getPauseSearchHistory()) return
            com.alananasss.kittytune.data.search.SearchPicks.record(searchQuery, user.id)
            com.alananasss.kittytune.data.search.SearchPicks.recordKey(
                searchQuery,
                com.alananasss.kittytune.domain.TopResultRanker.pickKeyForArtist(user),
            )
            noteOpened(
                com.alananasss.kittytune.data.search.RecentVisits.Visit(
                    kind = com.alananasss.kittytune.data.search.RecentVisits.Kind.ARTIST,
                    key = user.profileNavId,
                    title = user.username.orEmpty(),
                    subtitle = null,
                    imageUrl = user.avatarUrl,
                    destination = user.profileNavId,
                    track = null,
                    isVerified = user.verified,
                    at = System.currentTimeMillis(),
                )
            )
        }

        fun noteOpenedTrack(track: Track) {
            if (!playerPrefs.getPauseSearchHistory()) {
                com.alananasss.kittytune.data.search.SearchPicks.recordKey(
                    searchQuery,
                    com.alananasss.kittytune.domain.TopResultRanker.pickKeyForTrack(track),
                )
            }
            noteOpened(
                com.alananasss.kittytune.data.search.RecentVisits.Visit(
                    kind = com.alananasss.kittytune.data.search.RecentVisits.Kind.TRACK,
                    key = track.id.toString(),
                    title = track.title.orEmpty(),
                    subtitle = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                    imageUrl = track.fullResArtwork,
                    destination = null,
                    // Without what goes stale or weighs a lot; the player fetches the rest again.
                    track = track.copy(description = null, tagList = null, caption = null, waveformUrl = null, media = null),
                    isVerified = track.user?.verified == true,
                    at = System.currentTimeMillis(),
                )
            )
        }

        fun noteOpenedPlaylist(playlist: Playlist, destination: String) {
            if (!playerPrefs.getPauseSearchHistory()) {
                com.alananasss.kittytune.data.search.SearchPicks.recordKey(
                    searchQuery,
                    com.alananasss.kittytune.domain.TopResultRanker.pickKeyForPlaylist(playlist),
                )
            }
            noteOpened(
                com.alananasss.kittytune.data.search.RecentVisits.Visit(
                    kind = com.alananasss.kittytune.data.search.RecentVisits.Kind.PLAYLIST,
                    key = destination,
                    title = playlist.title.orEmpty(),
                    subtitle = playlist.user?.username,
                    imageUrl = playlist.artworkUrl ?: playlist.calculatedArtworkUrl,
                    destination = destination,
                    track = null,
                    isVerified = false,
                    at = System.currentTimeMillis(),
                )
            )
        }

        /**
         * Re-runs a stored query: puts it in the field and searches it, which is what pressing a
         * recent search is expected to do.
         */
        fun runRecentSearch(query: String) {
            suggester.close()
            searchQuery = query
            searchPageJob?.cancel()
            searchJob?.cancel()
            searchJob = viewModelScope.launch { performSearch(query) }
        }

        private sealed interface FavoriteArtistTarget {
            val cacheKey: String
            data class SoundCloud(val artistId: Long) : FavoriteArtistTarget {
                override val cacheKey: String get() = "sc:$artistId"
            }
            data class Spotify(val spotifyId: String) : FavoriteArtistTarget {
                override val cacheKey: String get() = "sp:$spotifyId"
            }
        }

        private val streamReleasesSignal = MutableSharedFlow<List<com.alananasss.kittytune.domain.StreamItem>>(extraBufferCapacity = 4)
        private val releasesMutex = kotlinx.coroutines.sync.Mutex()
        private val releasesByTarget = mutableMapOf<String, ArtistReleasesCache.Entry>()
        @Volatile
        private var currentSoundCloudArtistIds: Set<Long> = emptySet()

        private fun buildFavoriteArtistTargets(
            savedIds: List<Long>,
            likedSpotifyIds: Set<String>,
            includeSoundCloud: Boolean,
        ): List<FavoriteArtistTarget> {
            val targets = linkedSetOf<FavoriteArtistTarget>()
            for (artistId in savedIds) {
                val mappedSpotifyId = playerPrefs.getSpotifyArtistIdForStableId(artistId)
                if (!mappedSpotifyId.isNullOrBlank()) {
                    targets.add(FavoriteArtistTarget.Spotify(mappedSpotifyId))
                } else if (includeSoundCloud) {
                    targets.add(FavoriteArtistTarget.SoundCloud(artistId))
                }
            }
            for (spotifyId in likedSpotifyIds) {
                val cleanId = SpotifyRepository.extractId(spotifyId)
                if (cleanId.isNotBlank()) targets.add(FavoriteArtistTarget.Spotify(cleanId))
            }
            return targets.toList()
        }

        private fun observeArtistReleases() {
            val cacheReady = kotlinx.coroutines.CompletableDeferred<Unit>()
            viewModelScope.launch {
                try {
                    val cachedEntries = withContext(Dispatchers.IO) { ArtistReleasesCache.read() }
                    if (cachedEntries.isNotEmpty()) {
                        releasesMutex.withLock {
                            releasesByTarget.putAll(cachedEntries)
                        }
                        publishArtistReleasesLocked()
                    }
                } finally {
                    cacheReady.complete(Unit)
                }
            }

            viewModelScope.launch {
                streamReleasesSignal.collect { rawStream ->
                    cacheReady.await()
                    val artistIds = currentSoundCloudArtistIds
                    if (rawStream.isEmpty() || artistIds.isEmpty()) return@collect
                    var changed = false
                    releasesMutex.withLock {
                        changed = ArtistReleasesCache.mergeStreamItems(
                            streamItems = rawStream,
                            knownSoundCloudIds = artistIds,
                            entries = releasesByTarget,
                        )
                    }
                    if (changed) {
                        publishArtistReleasesLocked()
                        persistReleasesCacheLocked()
                    }
                }
            }

            viewModelScope.launch {
                val savedIds = DownloadManager.getSavedArtists()
                    .map { artists -> artists.map { it.id }.filter { it > 0L }.distinct() }
                    .distinctUntilChanged()
                var lastRefresh = 0
                combine(
                    savedIds,
                    PlayerPreferences.likedSpotifyArtistsVersion,
                    SessionManager.isClientIdValid,
                    releaseRefresh,
                ) { ids, _, ready, refresh ->
                    Triple(ids, ready, refresh)
                }.collectLatest { (ids, ready, refresh) ->
                    cacheReady.await()
                    val targets = buildFavoriteArtistTargets(
                        savedIds = ids,
                        likedSpotifyIds = playerPrefs.getLikedSpotifyArtists(),
                        includeSoundCloud = ready,
                    )
                    currentSoundCloudArtistIds = targets.filterIsInstance<FavoriteArtistTarget.SoundCloud>()
                        .mapTo(HashSet()) { it.artistId }
                    val targetKeys = targets.mapTo(HashSet(targets.size)) { it.cacheKey }

                    val targetsToLoad = releasesMutex.withLock {
                        if (ready) {
                            releasesByTarget.keys.retainAll(targetKeys)
                        } else {
                            // Keep cached SoundCloud releases while client_id is still initializing.
                            releasesByTarget.keys.retainAll { key -> key.startsWith("sc:") || key in targetKeys }
                        }
                        val now = System.currentTimeMillis()
                        val forceAll = refresh != lastRefresh
                        targets.filter { target ->
                            if (forceAll) {
                                true
                            } else {
                                val cached = releasesByTarget[target.cacheKey]
                                cached == null || (now - cached.fetchedAtMs) >= ArtistReleasesCache.REFRESH_TTL_MS
                            }
                        }
                    }
                    publishArtistReleasesLocked()
                    if (targets.isEmpty() || targetsToLoad.isEmpty() || !NetworkUtils.isInternetAvailable()) {
                        lastRefresh = refresh
                        return@collectLatest
                    }

                    var dirty = false
                    var batchesDone = 0
                    try {
                        for (batch in targetsToLoad.chunked(4)) {
                            val results = coroutineScope {
                                batch.map { target -> async { target to fetchFavoriteArtistReleases(target) } }
                                    .awaitAll()
                            }
                            val fetchedAt = System.currentTimeMillis()
                            releasesMutex.withLock {
                                for ((target, releases) in results) {
                                    if (releases != null) {
                                        releasesByTarget[target.cacheKey] = ArtistReleasesCache.Entry(
                                            fetchedAtMs = fetchedAt,
                                            releases = releases,
                                        )
                                        dirty = true
                                    }
                                }
                            }
                            publishArtistReleasesLocked()
                            batchesDone++
                            if (dirty && batchesDone % 8 == 0) {
                                persistReleasesCacheLocked()
                                dirty = false
                            }
                        }
                        lastRefresh = refresh
                    } finally {
                        if (dirty) {
                            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                                persistReleasesCacheLocked()
                            }
                        }
                    }
                }
            }
        }

        private suspend fun publishArtistReleasesLocked() {
            val all = releasesMutex.withLock { releasesByTarget.values.flatMap { it.releases } }
            publishArtistReleases(all)
        }

        private suspend fun persistReleasesCacheLocked() {
            val snapshot = releasesMutex.withLock { HashMap(releasesByTarget) }
            withContext(Dispatchers.IO) { ArtistReleasesCache.write(snapshot) }
        }

        private fun publishArtistReleases(releases: List<ArtistRelease>) {
            val today = LocalDate.now()
            val tracks = releases.filterIsInstance<ArtistRelease.Song>().map { it.track }
            val records = releases.filterIsInstance<ArtistRelease.Record>().map { it.playlist }
            artistReleases = ArtistRelease.latestOf(tracks, records)
                .filter { release -> release.day?.isAfter(today.plusDays(1)) != true }
        }

        private suspend fun fetchFavoriteArtistReleases(target: FavoriteArtistTarget): List<ArtistRelease>? {
            val today = LocalDate.now()
            return when (target) {
                is FavoriteArtistTarget.Spotify -> fetchSpotifyArtistReleases(target.spotifyId, today)
                is FavoriteArtistTarget.SoundCloud -> fetchSoundCloudArtistReleases(target.artistId, today)
            }
        }

        private suspend fun fetchSpotifyArtistReleases(spotifyId: String, today: LocalDate): List<ArtistRelease>? = coroutineScope {
            val discographyDef = async {
                fetchReleaseData { SpotifyRepository.getArtistDiscographyPage(spotifyId, offset = 0, limit = 100)?.first }
            }
            val overviewDef = async {
                fetchReleaseData { SpotifyRepository.getArtist(spotifyId) }
            }
            val discography = discographyDef.await()
            val artist = overviewDef.await()
            if (discography == null && artist == null) return@coroutineScope null

            val artistFallback = artist?.name?.takeIf { it.isNotBlank() }
            val albums = buildList {
                addAll(discography.orEmpty())
                if (artist != null) {
                    addAll(artist.albums)
                    addAll(artist.singles)
                    addAll(artist.compilations)
                    addAll(artist.popularReleases)
                }
            }
                .sortedByDescending { com.alananasss.kittytune.ui.profile.ReleaseDate.parse(it.releaseDate) != null }
                .distinctBy { it.id }
                .map { album ->
                    val pl = album.toPlaylist()
                    val artistDisplay = album.artistName.takeIf { it.isNotBlank() && it != "Unknown Artist" } ?: artistFallback
                    if (artistDisplay != null) pl.copy(user = pl.user?.copy(username = artistDisplay)) else pl
                }

            ArtistRelease.latestOf(emptyList(), albums)
                .filter { it.day?.isAfter(today.plusDays(1)) != true }
        }

        private suspend fun fetchSoundCloudArtistReleases(artistId: Long, today: LocalDate): List<ArtistRelease>? = coroutineScope {
            val tracksDef = async {
                fetchReleaseData {
                    api.getUserTracks(artistId, limit = 20).collection
                        .filterNotNull()
                        .filter { it.user == null || it.user.id == artistId }
                        .distinctBy { it.id }
                }
            }
            val albumsDef = async {
                api.loadReleaseAlbums(
                    artistId = artistId,
                    limit = 15,
                    recentCutoff = today.minusDays(180),
                )
            }
            val loadedTracks = tracksDef.await()
            val loadedRecords = albumsDef.await()
            if (loadedTracks == null && loadedRecords == null) return@coroutineScope null

            ArtistRelease.latestOf(loadedTracks.orEmpty(), loadedRecords.orEmpty())
                .filter { it.day?.isAfter(today.plusDays(1)) != true }
                .forShelf()
        }

        companion object {
            /** How many of the first search results have their stream looked up ahead of a press. */
            private const val WARMED_RESULTS = 2

            /** How long a query has to stand still before its results' streams are looked up. */
            private const val WARM_AFTER_IDLE_MS = 700L


        }

        init {
            observeArtistReleases()
            viewModelScope.launch {
                playerPrefs.verifiedFilterEnabledFlow().collect { enabled ->
                    val changed = verifiedFilterEnabled != enabled
                    verifiedFilterEnabled = enabled
                    if (!enabled) {
                        verifiedOnly = false
                        verifiedTrackKeys = emptySet()
                        trackVerificationStatus = TrackVerification.Status.IDLE
                    } else if (changed) {
                        verifiedOnly = true
                    }
                    if (changed && searchQuery.isNotBlank()) {
                        searchPageJob?.cancel()
                        searchJob?.cancel()
                        searchJob = viewModelScope.launch { performSearch(searchQuery) }
                    }
                }
            }
            loadFromCache()
            if (isOfflineMode) {
                isLoading = false
            }

            observeRecentSearches()

            viewModelScope.launch {
                SessionManager.isClientIdValid.collect { isReady ->
                    if (isReady && !isOfflineMode) {
                        loadData()
                    }
                }
            }
            viewModelScope.launch {
                LikeRepository.likedTracks.map { tracks ->
                    tracks.take(20).map { Triple(it.id, it.genre, it.tagList) }
                }.distinctUntilChanged().collectLatest { tags ->
                    generatePersonalizedCategories(tags)
                }
            }
        }

        fun onSearchQueryChanged(query: String) {
            suggester.close()
            searchQuery = query
            searchPageJob?.cancel()
            searchJob?.cancel()

            val trimmed = query.trim()

            val isSoundCloudUrl = trimmed.contains("soundcloud.com") || trimmed.startsWith("soundcloud:") ||
                com.alananasss.kittytune.data.sharing.ShareLinks.isSoundCloudLink(trimmed)
            val isSpotifyUrl = trimmed.contains("open.spotify.com") || trimmed.contains("spotify.link") ||
                    trimmed.startsWith("spotify:") || trimmed.startsWith("spotify_") || trimmed.startsWith("station_spotify:")
            val isYoutubeUrl = trimmed.contains("youtube.com") || trimmed.contains("youtu.be") || trimmed.startsWith("yt_radio:")
            val isProviderUrl = ProviderLinks.looksLikeProviderUrl(trimmed)

            val isTogetherUrl = com.alananasss.kittytune.data.together.TogetherLinks.extractCode(trimmed, allowRawCode = false) != null

            if (isTogetherUrl) {
                com.alananasss.kittytune.core.TogetherUriRequests.submitUri(trimmed)
                clearSearch()
            } else if (isSoundCloudUrl) {
                handleSoundCloudUrl(trimmed)
            } else if (isSpotifyUrl) {
                handleSpotifyUrl(trimmed)
            } else if (isYoutubeUrl) {
                handleYoutubeUrl(trimmed)
            } else if (isProviderUrl) {
                handleProviderUrl(trimmed)
            } else {
                suggester.typed(trimmed)
                if (trimmed.isBlank()) {
                    clearSearchResults()
                    return
                }
                searchJob = viewModelScope.launch {
                    delay(500)
                    performSearch(trimmed)
                }
            }
        }

        fun refreshData(forceReleases: Boolean = false) {
            if (isRefreshing) return
            
            // Network check before loading
            if (!NetworkUtils.isInternetAvailable()) {
                isOfflineMode = true
                isRefreshing = false
                return
            }
            
            isOfflineMode = false
            
            if (forceReleases) releaseRefresh.update { it + 1 }
            viewModelScope.launch {
                isRefreshing = true
                val token = tokenManager.getAccessToken()
                if (token.isNullOrEmpty()) loadGuestData() else loadAuthenticatedData()
                isRefreshing = false
            }
        }

        private suspend fun unshortenUrl(shortUrl: String): String = withContext(Dispatchers.IO) {
            try {
                // The shared client already follows redirects; the response is closed so its
                // pooled connection goes back instead of leaking.
                val client = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient()
                val request = Request.Builder().url(shortUrl).head().build()
                client.newCall(request).execute().use { response -> response.request.url.toString() }
            } catch (e: Exception) {
                shortUrl
            }
        }
    
        /** Opens a SoundCloud link that came from outside the search box (command line, another launch). */
        fun openSoundCloudLink(url: String) {
            val trimmed = url.trim()
            handleSoundCloudUrl(com.alananasss.kittytune.data.sharing.ShareLinks.appUriToUrn(trimmed) ?: trimmed)
        }

        private fun handleSoundCloudUrl(url: String) {
            isSearchLoading = true
            clearSearchResults()
            viewModelScope.launch {
                try {
                    // on.soundcloud.com and the old soundcloud.app.goo.gl links stand for a long link,
                    // expanded through shrinklink like the official app's LinkResolver.
                    var processedUrl = com.alananasss.kittytune.data.sharing.ShareLinks.expand(url)
                    if (processedUrl == url && url.contains("on.soundcloud.com")) {
                        processedUrl = unshortenUrl(url)
                    }
                    // m.soundcloud.com and www. pages are the same items as soundcloud.com.
                    processedUrl = processedUrl.replace(Regex("""^(https?://)(m\.|www\.)soundcloud\.com""", RegexOption.IGNORE_CASE), "$1soundcloud.com")
                    val sharedUrl = processedUrl
                    val decodedUrl = try { URLDecoder.decode(processedUrl, "UTF-8") } catch (e: Exception) { processedUrl }
                    val stationTrackRegex = Regex("track-stations:(\\d+)")
                    val stationArtistRegex = Regex("artist-stations:(\\d+)")
                    val scTrackUriRegex = Regex("soundcloud:tracks:(\\d+)")
                    val scPlaylistUriRegex = Regex("soundcloud:playlists:(\\d+)")
                    val scUserUriRegex = Regex("soundcloud:users:(\\d+)")

                    stationTrackRegex.find(decodedUrl)?.groupValues?.get(1)?.let { id ->
                        _navigateTo.emit("station:$id"); clearSearch(); isSearchLoading = false; return@launch
                    }
                    stationArtistRegex.find(decodedUrl)?.groupValues?.get(1)?.let { id ->
                        _navigateTo.emit("station_artist:$id"); clearSearch(); isSearchLoading = false; return@launch
                    }
                    scTrackUriRegex.find(decodedUrl)?.groupValues?.get(1)?.toLongOrNull()?.let { trackId ->
                        val track = withContext(Dispatchers.IO) {
                            try { api.fetchTrackByIdMobile(trackId) } catch (e: Exception) { null }
                        }
                        if (track != null) {
                            _playTrack.emit(track); clearSearch(); isSearchLoading = false; return@launch
                        }
                    }
                    scPlaylistUriRegex.find(decodedUrl)?.groupValues?.get(1)?.let { plId ->
                        plId.toLongOrNull()?.let { id ->
                            com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.rememberFromUrl(id, decodedUrl)
                        }
                        _navigateTo.emit("playlist_detail/$plId"); clearSearch(); isSearchLoading = false; return@launch
                    }
                    scUserUriRegex.find(decodedUrl)?.groupValues?.get(1)?.let { userId ->
                        _navigateTo.emit("profile/$userId"); clearSearch(); isSearchLoading = false; return@launch
                    }

                    val urlSecretToken = com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.extractFromUrl(decodedUrl)
                    val cleanUrl = com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.sanitizeResolveUrl(decodedUrl)
                    val resolvedObject = api.resolveUrl(cleanUrl)
                    val kind = resolvedObject.get("kind")?.asString ?: ""
                    when (kind) {
                        "track" -> {
                            val track = gson.fromJson(resolvedObject, Track::class.java); _playTrack.emit(track); clearSearch()
                            com.alananasss.kittytune.ui.share.SharedByNotice.announce(sharedUrl, com.alananasss.kittytune.data.sharing.ShareLinks.Kind.TRACK)
                        }
                        "playlist", "album" -> {
                            com.alananasss.kittytune.ui.share.SharedByNotice.announce(sharedUrl, com.alananasss.kittytune.data.sharing.ShareLinks.Kind.PLAYLIST)
                            val playlist = gson.fromJson(resolvedObject, Playlist::class.java)
                            com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.remember(playlist.id, playlist.secretToken ?: urlSecretToken)
                            com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.rememberFromPlaylist(playlist)
                            _navigateTo.emit("playlist_detail/${playlist.id}")
                        }
                        "user" -> {
                            com.alananasss.kittytune.ui.share.SharedByNotice.announce(sharedUrl, com.alananasss.kittytune.data.sharing.ShareLinks.Kind.USER)
                            val user = gson.fromJson(resolvedObject, User::class.java); _navigateTo.emit("profile/${user.id}")
                        }
                        "system-playlist" -> {
                            val uri = resolvedObject.get("uri")?.asString ?: ""
                            val trackStationId = stationTrackRegex.find(uri)?.groupValues?.get(1)
                            val artistStationId = stationArtistRegex.find(uri)?.groupValues?.get(1)
                            if (trackStationId != null) {
                                _navigateTo.emit("station:$trackStationId"); clearSearch()
                            } else if (artistStationId != null) {
                                _navigateTo.emit("station_artist:$artistStationId"); clearSearch()
                            } else {
                                performSearch(url)
                            }
                        }
                        else -> performSearch(url)
                    }
                } catch (e: Exception) {
                    e.printStackTrace(); performSearch(url)
                }
            }
        }

        /**
         * Pasted Qobuz/Tidal/Deezer links point at an exact object. Resolve the id
         * instead of sending the URL through text search, which is what made a
         * pasted link return an arbitrary page of songs.
         *
         * When the link cannot be resolved the search stays empty on purpose: a
         * provider link is not a title, so searching for its text would only
         * produce something unrelated.
         */
        private fun handleProviderUrl(url: String) {
            isSearchLoading = true
            clearSearchResults()
            viewModelScope.launch {
                try {
                    var processedUrl = url
                    var link = ProviderLinks.parse(processedUrl)
                    if (link == null && ProviderLinks.isShortLink(processedUrl)) {
                        processedUrl = unshortenUrl(processedUrl)
                        link = ProviderLinks.parse(processedUrl)
                    }
                    if (link == null) return@launch

                    when (link.kind) {
                        ProviderLinks.Kind.TRACK -> {
                            val track = withContext(Dispatchers.IO) {
                                when (link.provider) {
                                    ProviderLinks.Provider.DEEZER ->
                                        com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getTrack(link.id)
                                    ProviderLinks.Provider.TIDAL ->
                                        com.alananasss.kittytune.data.tidal.TidalSearchRepository.getTrack(link.id)
                                    ProviderLinks.Provider.QOBUZ ->
                                        com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getTrack(link.id)
                                }
                            }
                            if (track != null) {
                                _playTrack.emit(track)
                                clearSearch()
                            }
                        }
                        else -> {
                            _navigateTo.emit(link.urn)
                            clearSearch()
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isSearchLoading = false
                }
            }
        }

        private fun handleSpotifyUrl(url: String) {
            isSearchLoading = true
            clearSearchResults()
            viewModelScope.launch {
                try {
                    var processedUrl = url
                    if (processedUrl.contains("spotify.link")) {
                        processedUrl = unshortenUrl(processedUrl)
                    }
                    val decodedUrl = try { URLDecoder.decode(processedUrl, "UTF-8") } catch (e: Exception) { processedUrl }
                    val cleanUrl = decodedUrl.substringBefore("?")

                    val stationTrackRegex = Regex("(?:spotify:station:track:|station/track/|spotify_radio:|station_spotify:)([a-zA-Z0-9]+)")
                    val stationArtistRegex = Regex("(?:spotify:station:artist:|station/artist/)([a-zA-Z0-9]+)")
                    stationTrackRegex.find(cleanUrl)?.groupValues?.get(1)?.let { id ->
                        _navigateTo.emit("playlist_detail/spotify_radio:$id")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }
                    stationArtistRegex.find(cleanUrl)?.groupValues?.get(1)?.let { id ->
                        _navigateTo.emit("playlist_detail/spotify_radio:$id")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }

                    // Regionalized share URLs (open.spotify.com/intl-fr/track/...)
                    // are matched by the optional intl-xx path segment.
                    val trackRegex = Regex("(?:spotify:track:|spotify_track:|open\\.spotify\\.com/(?:intl-[a-zA-Z]+/)?track/)([a-zA-Z0-9]+)")
                    trackRegex.find(cleanUrl)?.groupValues?.get(1)?.let { trackId ->
                        val spotifyTrack = withContext(Dispatchers.IO) {
                            com.alananasss.kittytune.data.spotify.SpotifyRepository.getTrack(trackId)
                        }
                        if (spotifyTrack != null) {
                            _playTrack.emit(spotifyTrack.toTrack())
                            clearSearch()
                            isSearchLoading = false
                            return@launch
                        }
                    }

                    val playlistRegex = Regex("(?:spotify:playlist:|spotify_playlist:|open\\.spotify\\.com/(?:intl-[a-zA-Z]+/)?playlist/)([a-zA-Z0-9]+)")
                    playlistRegex.find(cleanUrl)?.groupValues?.get(1)?.let { playlistId ->
                        _navigateTo.emit("playlist_detail/spotify:playlist:$playlistId")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }

                    val albumRegex = Regex("(?:spotify:album:|spotify_album:|open\\.spotify\\.com/(?:intl-[a-zA-Z]+/)?album/)([a-zA-Z0-9]+)")
                    albumRegex.find(cleanUrl)?.groupValues?.get(1)?.let { albumId ->
                        _navigateTo.emit("playlist_detail/spotify:album:$albumId")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }

                    val artistRegex = Regex("(?:spotify:artist:|spotify_artist:|open\\.spotify\\.com/(?:intl-[a-zA-Z]+/)?artist/)([a-zA-Z0-9]+)")
                    artistRegex.find(cleanUrl)?.groupValues?.get(1)?.let { artistId ->
                        _navigateTo.emit("spotify_artist:$artistId")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }

                    performSearch(url)
                } catch (e: Exception) {
                    e.printStackTrace()
                    performSearch(url)
                } finally {
                    isSearchLoading = false
                }
            }
        }
    
        var searchTrigger by mutableStateOf(0)
        fun activateSearch() {
            isSearching = true
            verifiedOnly = verifiedFilterEnabled
            searchTrigger++
        }
        fun clearSearch() {
            searchPageJob?.cancel()
            searchJob?.cancel()
            warmStreamsJob?.cancel()
            isSearchLoading = false
            suggester.reset()
            searchQuery = ""
            isSearching = false
            verifiedOnly = verifiedFilterEnabled
            clearSearchResults()
        }

        val canReturnToSearchOverview: Boolean
            get() = isSearching && activeFilter != SearchFilter.ALL

        fun returnToSearchOverview() = onFilterChanged(SearchFilter.ALL)

        fun onFilterChanged(filter: SearchFilter) { activeFilter = filter; if (searchQuery.isNotBlank()) { searchPageJob?.cancel(); searchJob?.cancel(); searchJob = viewModelScope.launch { performSearch(searchQuery) } } }

        /** Whether [track] may show the verified badge in the current result list. */
        fun isVerifiedMatch(track: Track): Boolean =
            verifiedFilterEnabled && verifiedOnly && TrackVerification.keyOf(track) in verifiedTrackKeys

        /** Toggles the Verified filter for the current search; the feature must be enabled in Settings. */
        fun onVerifiedFilterChanged(enabled: Boolean) {
            if (!verifiedFilterEnabled || verifiedOnly == enabled) return
            verifiedOnly = enabled
            if (!enabled) {
                verifiedTrackKeys = emptySet()
                trackVerificationStatus = TrackVerification.Status.IDLE
            }
            if (searchQuery.isNotBlank()) {
                searchPageJob?.cancel()
                searchJob?.cancel()
                searchJob = viewModelScope.launch { performSearch(searchQuery) }
            }
        }
    
        fun onSearchSourceChanged(source: SearchSource) {
            if (activeSearchSource == source && !searchAllPlatforms) return
            activeSearchSource = source
            searchAllPlatforms = false
            if (searchQuery.isNotBlank()) {
                searchPageJob?.cancel()
                searchJob?.cancel()
                searchJob = viewModelScope.launch { performSearch(searchQuery) }
            }
        }
    
        private fun clearSearchResults() {
            searchGeneration++
            searchPageJob?.cancel()
            searchPageJob = null
            isSearchLoadingMore = false
            isSearchLoading = false
            searchResultsTracks.clear(); searchResultsArtists.clear(); searchResultsAlbums.clear(); searchResultsPlaylists.clear(); searchResultsYoutube.clear(); searchResultsYoutubeMusic.clear()
            youtubeMusicContinuation = null
            searchResultsSpotify.clear(); searchResultsSpotifyAlbums.clear(); searchResultsSpotifyPlaylists.clear(); searchResultsSpotifyArtists.clear(); searchResultsSpotifyTopUris.clear()
            searchResultsDeezerTracks.clear(); searchResultsDeezerAlbums.clear(); searchResultsDeezerPlaylists.clear(); searchResultsDeezerArtists.clear()
            searchResultsTidalTracks.clear(); searchResultsTidalAlbums.clear(); searchResultsTidalPlaylists.clear(); searchResultsTidalArtists.clear()
            searchResultsQobuzTracks.clear(); searchResultsQobuzAlbums.clear(); searchResultsQobuzPlaylists.clear(); searchResultsQobuzArtists.clear()
            searchResultsApple.clear()
            verifiedTrackKeys = emptySet()
            trackVerificationStatus = TrackVerification.Status.IDLE
            yandexNotice = null
            searchCorrectedQuery = null
            youtubeSearchFailed = false
            tracksNextUrl = null; artistsNextUrl = null; albumsNextUrl = null; playlistsNextUrl = null
        }
    
        private fun hasPrimarySearchResults(): Boolean =
            searchResultsTracks.isNotEmpty() ||
                searchResultsArtists.isNotEmpty() ||
                searchResultsAlbums.isNotEmpty() ||
                searchResultsPlaylists.isNotEmpty() ||
                searchResultsYoutube.isNotEmpty() ||
                searchResultsYoutubeMusic.isNotEmpty() ||
                searchResultsSpotify.isNotEmpty() ||
                searchResultsSpotifyAlbums.isNotEmpty() ||
                searchResultsSpotifyPlaylists.isNotEmpty() ||
                searchResultsSpotifyArtists.isNotEmpty() ||
                searchResultsApple.isNotEmpty() ||
                searchResultsDeezerTracks.isNotEmpty() ||
                searchResultsDeezerAlbums.isNotEmpty() ||
                searchResultsTidalTracks.isNotEmpty() ||
                searchResultsTidalAlbums.isNotEmpty() ||
                searchResultsQobuzTracks.isNotEmpty() ||
                searchResultsQobuzAlbums.isNotEmpty()

        private suspend fun performSearch(query: String) {
            isSearchLoading = true; clearSearchResults()
            // clearSearchResults resets the flag for direct clears; mark loading active now for this run.
            isSearchLoading = true
            // The field searches as you type, so this is the first moment a query becomes a search
            // rather than a prefix. Recording it here is what keeps "lo" out of the history.
            recordSearch(query)
            verifiedFilterEnabled = playerPrefs.getVerifiedFilterEnabled()
            if (!verifiedFilterEnabled) verifiedOnly = false
            try {
                try {
                    if (searchAllPlatforms) {
                        coroutineScope {
                            SearchSourceOrder.visible()
                                .filter { it != SearchSource.APPLE_MUSIC && it != SearchSource.YANDEX_MUSIC && it != SearchSource.YOUTUBE }
                                .map { source ->
                                    async {
                                        runCatching { performOneSource(source, query) }
                                        if (hasPrimarySearchResults()) {
                                            withContext(Dispatchers.Main) { isSearchLoading = false }
                                        }
                                    }
                                }
                                .awaitAll()
                        }
                    } else {
                        performOneSource(activeSearchSource, query)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                // Stop the top loading indicator as soon as search hits arrive (#83) rather than
                // keeping it running during secondary cross-platform reference checks.
                if (hasPrimarySearchResults()) {
                    isSearchLoading = false
                }
                try {
                    applyTrackVerification(query)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    if (verifiedOnly) trackVerificationStatus = TrackVerification.Status.UNAVAILABLE
                }
            } finally {
                isSearchLoading = false
            }
            warmTopResults(query)
        }

        private fun currentTrackResults(source: SearchSource): MutableList<Track>? = when (source) {
            SearchSource.SOUNDCLOUD -> searchResultsTracks
            SearchSource.YOUTUBE -> searchResultsYoutube
            SearchSource.YOUTUBE_MUSIC -> searchResultsYoutubeMusic
            SearchSource.SPOTIFY -> searchResultsSpotify
            SearchSource.DEEZER -> searchResultsDeezerTracks
            SearchSource.TIDAL -> searchResultsTidalTracks
            SearchSource.QOBUZ -> searchResultsQobuzTracks
            SearchSource.APPLE_MUSIC, SearchSource.YANDEX_MUSIC -> null
        }

        private fun excludedPlatform(source: SearchSource): String? = when (source) {
            SearchSource.SPOTIFY -> "spotify"
            SearchSource.DEEZER -> "deezer"
            SearchSource.TIDAL -> "tidal"
            SearchSource.QOBUZ -> "qobuz"
            else -> null
        }

        private fun trackSectionVisible(): Boolean =
            activeFilter == SearchFilter.ALL ||
                activeFilter == SearchFilter.TRACKS ||
                activeSearchSource == SearchSource.YOUTUBE ||
                activeSearchSource == SearchSource.YOUTUBE_MUSIC

        /**
         * Replaces the current track list(s) with the verified ranking. When nothing can be
         * compared, the lists are left alone and the UI explains that verification was unavailable.
         */
        private suspend fun applyTrackVerification(query: String) {
            if (!verifiedFilterEnabled || !verifiedOnly) {
                verifiedTrackKeys = emptySet()
                trackVerificationStatus = TrackVerification.Status.IDLE
                return
            }

            if (searchAllPlatforms) {
                val lists = listOf(
                    searchResultsTracks,
                    searchResultsYoutube,
                    searchResultsYoutubeMusic,
                    searchResultsSpotify,
                    searchResultsDeezerTracks,
                    searchResultsTidalTracks,
                    searchResultsQobuzTracks,
                )
                val keys = linkedSetOf<String>()
                var anyReference = false
                var anyVisible = false
                var anyVerified = false
                for (list in lists) {
                    if (list.isEmpty()) continue
                    val outcome = TrackVerifier.verify(query, list.toList(), excludedPlatform = null)
                    list.clear()
                    list.addAll(outcome.tracks)
                    keys += outcome.verifiedKeys
                    anyReference = anyReference || outcome.referencesAvailable
                    anyVisible = anyVisible || outcome.tracks.isNotEmpty()
                    anyVerified = anyVerified || outcome.verifiedKeys.isNotEmpty()
                }
                verifiedTrackKeys = keys
                trackVerificationStatus = when {
                    !anyReference -> TrackVerification.Status.UNAVAILABLE
                    anyVerified -> TrackVerification.Status.VERIFIED
                    !anyVisible -> TrackVerification.Status.NO_MATCHES
                    else -> TrackVerification.Status.INCONCLUSIVE
                }
                return
            }

            if (!trackSectionVisible()) {
                verifiedTrackKeys = emptySet()
                trackVerificationStatus = TrackVerification.Status.IDLE
                return
            }
            val list = currentTrackResults(activeSearchSource)
            if (list == null || list.isEmpty()) {
                verifiedTrackKeys = emptySet()
                trackVerificationStatus = TrackVerification.Status.IDLE
                return
            }

            val outcome = TrackVerifier.verify(
                query = query,
                tracks = list.toList(),
                excludedPlatform = excludedPlatform(activeSearchSource),
            )
            list.clear()
            list.addAll(outcome.tracks)
            verifiedTrackKeys = outcome.verifiedKeys
            trackVerificationStatus = outcome.status
        }

        private suspend fun performOneSource(source: SearchSource, query: String) {
            when (source) {
                SearchSource.SOUNDCLOUD -> performSoundCloudSearch(query)
                SearchSource.YOUTUBE -> performYoutubeSearch(query)
                SearchSource.YOUTUBE_MUSIC -> performYoutubeMusicSearch(query)
                SearchSource.SPOTIFY -> performSpotifySearch(query)
                SearchSource.APPLE_MUSIC -> performAppleMusicSearch(query)
                SearchSource.YANDEX_MUSIC -> performYandexSearch(query)
                SearchSource.DEEZER -> performDeezerSearch(query)
                SearchSource.TIDAL -> performTidalSearch(query)
                SearchSource.QOBUZ -> performQobuzSearch(query)
            }
        }

        private var warmStreamsJob: kotlinx.coroutines.Job? = null

        /**
         * Looks up where the first results stream from while the reader is still reading the list, so pressing
         * one starts at once instead of after the sources have been asked (issue #66). Only once the query has
         * stood still for a moment, so typing does not set it off at every letter.
         */
        private fun warmTopResults(query: String) {
            warmStreamsJob?.cancel()
            val top = when (activeSearchSource) {
                SearchSource.SOUNDCLOUD -> searchResultsTracks
                SearchSource.SPOTIFY -> searchResultsSpotify
                SearchSource.DEEZER -> searchResultsDeezerTracks
                SearchSource.TIDAL -> searchResultsTidalTracks
                SearchSource.QOBUZ -> searchResultsQobuzTracks
                SearchSource.YOUTUBE -> searchResultsYoutube
                SearchSource.YOUTUBE_MUSIC -> searchResultsYoutubeMusic
                SearchSource.APPLE_MUSIC, SearchSource.YANDEX_MUSIC -> emptyList()
            }.take(WARMED_RESULTS).toList()
            if (top.isEmpty()) return
            warmStreamsJob = viewModelScope.launch {
                delay(WARM_AFTER_IDLE_MS)
                if (searchQuery.trim() != query.trim()) return@launch
                withContext(Dispatchers.IO) {
                    top.forEach { track ->
                        runCatching { com.alananasss.kittytune.data.StreamResolver.resolveStreamWithDrm(track) }
                    }
                }
            }
        }

        /**
         * When none of the tracks found looks like what was typed, asks Deezer, whose search forgives a missing
         * space or dash, how the song is spelt, and searches SoundCloud again with that; see [SearchQueryRepair].
         */
        private suspend fun retryWithRepairedQuery(query: String) {
            val found = searchResultsTracks.map { (it.title.orEmpty()) to it.displayArtist.ifBlank { it.user?.username.orEmpty() } }
            if (!SearchQueryRepair.needsRepair(query, found)) return
            val candidates = runCatching {
                com.alananasss.kittytune.data.deezer.DeezerSearchRepository.searchTracks(query, limit = 10)
            }.getOrDefault(emptyList()).map { it.title.orEmpty() to it.displayArtist.ifBlank { it.user?.username.orEmpty() } }
            val repaired = SearchQueryRepair.repairedQuery(query, candidates) ?: return
            if (searchQuery.trim() != query.trim()) return
            searchResultsTracks.clear(); searchResultsArtists.clear(); searchResultsAlbums.clear(); searchResultsPlaylists.clear()
            tracksNextUrl = null; artistsNextUrl = null; albumsNextUrl = null; playlistsNextUrl = null
            searchCorrectedQuery = repaired
            performSoundCloudSearch(repaired, isRetry = true)
        }

        private suspend fun performDeezerSearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    val result = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.search(query, limit = 50)
                    withContext(Dispatchers.Main) {
                        searchResultsDeezerTracks.clear()
                        searchResultsDeezerTracks.addAll(result.tracks)
                        searchResultsDeezerAlbums.clear()
                        searchResultsDeezerAlbums.addAll(result.albums)
                        searchResultsDeezerPlaylists.clear()
                        searchResultsDeezerPlaylists.addAll(result.playlists)
                        searchResultsDeezerArtists.clear()
                        searchResultsDeezerArtists.addAll(result.artists)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        private suspend fun performTidalSearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    val result = com.alananasss.kittytune.data.tidal.TidalSearchRepository.search(query, limit = 50)
                    withContext(Dispatchers.Main) {
                        searchResultsTidalTracks.clear()
                        searchResultsTidalTracks.addAll(result.tracks)
                        searchResultsTidalAlbums.clear()
                        searchResultsTidalAlbums.addAll(result.albums)
                        searchResultsTidalPlaylists.clear()
                        searchResultsTidalPlaylists.addAll(result.playlists)
                        searchResultsTidalArtists.clear()
                        searchResultsTidalArtists.addAll(result.artists)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        private suspend fun performQobuzSearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    val result = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.search(query, limit = 50)
                    withContext(Dispatchers.Main) {
                        searchResultsQobuzTracks.clear()
                        searchResultsQobuzTracks.addAll(result.tracks)
                        searchResultsQobuzAlbums.clear()
                        searchResultsQobuzAlbums.addAll(result.albums)
                        searchResultsQobuzPlaylists.clear()
                        searchResultsQobuzPlaylists.addAll(result.playlists)
                        searchResultsQobuzArtists.clear()
                        searchResultsQobuzArtists.addAll(result.artists)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        /**
         * Apple Music hits for [query].
         *
         * No failure handling of its own beyond an empty list, because the client already answers null for
         * everything that can go wrong — the token expiring, the web player changing shape, the network.
         * An Apple failure looks the same as Apple having nothing, which is the only safe way for a source
         * that depends on scraping to behave (issue #33).
         */
        private suspend fun performAppleMusicSearch(query: String) {
            val songs = com.alananasss.kittytune.data.applemusic.AppleMusicClient.searchSongs(query, limit = 25)
            withContext(Dispatchers.Main) {
                searchResultsApple.clear()
                searchResultsApple.addAll(songs)
            }
        }

        /**
         * Finds [song] on a source that streams and hands the result to [onResolved].
         *
         * The id of the row being worked on is published so it can show that something is happening: this
         * is a search inside a click, and it takes as long as a search does. [onResolved] is called with
         * null when nothing close enough was found, which the caller should say out loud rather than
         * swallow — a press that silently does nothing is the complaint this whole feature came from.
         */
        fun resolveAppleSong(
            song: com.alananasss.kittytune.data.catalog.CatalogSong,
            onResolved: (Track?) -> Unit,
        ) {
            if (resolvingAppleSongId != null) return
            resolvingAppleSongId = song.key
            viewModelScope.launch {
                val track = try {
                    com.alananasss.kittytune.data.catalog.CatalogFallback.resolve(song)
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
                resolvingAppleSongId = null
                onResolved(track)
            }
        }

        /**
         * Yandex hits for [query].
         *
         * The only search here that can fail in a way worth saying out loud. Apple's either answers or does
         * not; Yandex has two states that look identical as an empty list and are not — no token stored, and
         * a country it does not serve (HTTP 451, which it returns with or without a token). Somebody searching
         * from Berlin and getting silence would reasonably conclude the feature is broken (issue #33).
         */
        private suspend fun performYandexSearch(query: String) {
            val result = com.alananasss.kittytune.data.yandex.YandexMusicClient.searchSongs(query)
            withContext(Dispatchers.Main) {
                searchResultsApple.clear()
                yandexNotice = when (result) {
                    is com.alananasss.kittytune.data.yandex.YandexMusicClient.Result.Found -> {
                        searchResultsApple.addAll(result.songs)
                        null
                    }
                    com.alananasss.kittytune.data.yandex.YandexMusicClient.Result.NotConnected ->
                        YandexNotice.NOT_CONNECTED
                    com.alananasss.kittytune.data.yandex.YandexMusicClient.Result.RegionBlocked ->
                        YandexNotice.REGION_BLOCKED
                    com.alananasss.kittytune.data.yandex.YandexMusicClient.Result.Failed ->
                        YandexNotice.FAILED
                }
            }
        }

        private suspend fun performSpotifySearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    val results = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(query, limit = 30)
                    val artistMap = results.artists.associateBy { it.id }
                    val mappedTracks = results.tracks.map { track ->
                        val enrichedArtists = track.artists.map { a ->
                            val matched = artistMap[a.id]
                            if (matched != null) {
                                a.copy(
                                    verified = matched.verified,
                                    avatarUrl = matched.avatarUrl ?: a.avatarUrl
                                )
                            } else a
                        }
                        val firstA = enrichedArtists.firstOrNull()
                        val baseTrack = track.copy(artists = enrichedArtists).toTrack()
                        if (firstA != null) {
                            baseTrack.copy(
                                artists = enrichedArtists,
                                user = baseTrack.user?.copy(
                                    verified = firstA.verified,
                                    avatarUrl = firstA.avatarUrl ?: baseTrack.user?.avatarUrl
                                )
                            )
                        } else {
                            baseTrack.copy(artists = enrichedArtists)
                        }
                    }
                    withContext(Dispatchers.Main) {
                        searchResultsSpotify.clear()
                        searchResultsSpotify.addAll(mappedTracks)
                        searchResultsSpotifyAlbums.clear()
                        searchResultsSpotifyAlbums.addAll(results.albums)
                        searchResultsSpotifyPlaylists.clear()
                        searchResultsSpotifyPlaylists.addAll(results.playlists)
                        searchResultsSpotifyArtists.clear()
                        searchResultsSpotifyArtists.addAll(results.artists)
                        searchResultsSpotifyTopUris.clear()
                        searchResultsSpotifyTopUris.addAll(results.topResultUris)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    
        private suspend fun fetchYoutubeRecommendations(seedTrack: Track): List<Track> {
            return withContext(Dispatchers.IO) {
                try {
                    val cleanTitle = seedTrack.title?.replace(Regex("(?i)(\\[.*?\\]|\\(.*?\\))"), "")?.trim() ?: ""
                    val artistName = seedTrack.user?.username ?: ""
                    val query = "$cleanTitle $artistName audio"
    
                    com.alananasss.kittytune.data.StreamResolver.init()
                    val result = try {
                        val youtubeService = org.schabi.newpipe.extractor.ServiceList.YouTube
                        val searchInfo = org.schabi.newpipe.extractor.search.SearchInfo.getInfo(
                            youtubeService, 
                            youtubeService.searchQHFactory.fromQuery(query, listOf("videos"), "")
                        )
                        searchInfo.relatedItems.filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
                    } catch (e: Exception) {
                        emptyList()
                    }
                    
                    result.mapNotNull { item ->
                        Track(
                            id = item.url.hashCode().toLong(),
                            title = item.name,
                            user = User(0L, item.uploaderName ?: "YouTube", null),
                            artworkUrl = item.thumbnails.firstOrNull()?.url,
                            durationMs = item.duration * 1000L,
                            permalinkUrl = item.url,
                            source = "youtube"
                        )
                    }.take(5)
                } catch (e: Exception) {
                    e.printStackTrace()
                    emptyList()
                }
            }
        }
    
        private suspend fun performYoutubeSearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    // "Hide video songs": the YouTube tab lists YouTube Music songs instead of videos.
                    if (playerPrefs.getHideVideoSongs()) {
                        val songs = com.zionhuang.innertube.YouTube.search(
                            query,
                            com.zionhuang.innertube.YouTube.SearchFilter.FILTER_SONG
                        ).getOrThrow().items.filterIsInstance<com.zionhuang.innertube.models.SongItem>()
                        val mappedSongs = songs.map { song ->
                            val videoUrl = "https://www.youtube.com/watch?v=${song.id}"
                            Track(
                                id = videoUrl.hashCode().toLong(),
                                title = song.title,
                                user = User(0L, song.artists.joinToString(", ") { it.name }, null),
                                artworkUrl = song.thumbnail,
                                durationMs = (song.duration ?: 0) * 1000L,
                                permalinkUrl = videoUrl,
                                source = "youtube"
                            )
                        }
                        withContext(Dispatchers.Main) {
                            searchResultsYoutube.clear()
                            searchResultsYoutube.addAll(mappedSongs)
                        }
                        return@withContext
                    }
                    com.alananasss.kittytune.data.StreamResolver.init()
                    val youtubeService = org.schabi.newpipe.extractor.ServiceList.YouTube
                    val searchInfo = org.schabi.newpipe.extractor.search.SearchInfo.getInfo(
                        youtubeService, 
                        youtubeService.searchQHFactory.fromQuery(query, listOf("videos"), "")
                    )
    
                    val hideShorts = playerPrefs.getHideYoutubeShorts()
                    val mappedTracks = searchInfo.relatedItems.filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
                        .filterNot { hideShorts && isYoutubeShort(it.isShortFormContent, it.url) }
                        .mapNotNull { item ->
                        Track(
                            id = item.url.hashCode().toLong(),
                            title = item.name,
                            user = User(0L, item.uploaderName ?: "YouTube", null),
                            artworkUrl = item.thumbnails.firstOrNull()?.url,
                            durationMs = item.duration * 1000L,
                            permalinkUrl = item.url,
                            source = "youtube"
                        )
                    }
    
                    withContext(Dispatchers.Main) {
                        searchResultsYoutube.clear()
                        searchResultsYoutube.addAll(mappedTracks)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    youtubeSearchFailed = true
                }
            }
        }

        private suspend fun performYoutubeMusicSearch(query: String) {
            withContext(Dispatchers.IO) {
                try {
                    val result = com.zionhuang.innertube.YouTube.search(
                        query,
                        com.zionhuang.innertube.YouTube.SearchFilter.FILTER_SONG
                    ).getOrThrow()
                    youtubeMusicContinuation = result.continuation
                    val songs = result.items.filterIsInstance<com.zionhuang.innertube.models.SongItem>()
                    val mappedTracks = songs.map { song ->
                        val videoUrl = "https://www.youtube.com/watch?v=${song.id}"
                        Track(
                            id = kotlin.math.abs(videoUrl.hashCode().toLong()).coerceAtLeast(1L),
                            title = song.title,
                            user = User(0L, song.artists.joinToString(", ") { it.name }, null),
                            artworkUrl = song.thumbnail,
                            durationMs = (song.duration ?: 0) * 1000L,
                            permalinkUrl = videoUrl,
                            source = "youtube_music"
                        )
                    }

                    withContext(Dispatchers.Main) {
                        searchResultsYoutubeMusic.clear()
                        searchResultsYoutubeMusic.addAll(mappedTracks)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    youtubeSearchFailed = true
                }
            }
        }
        private suspend fun performSoundCloudSearch(query: String, isRetry: Boolean = false) {
            coroutineScope {
                when (activeFilter) {
                    SearchFilter.ALL -> {
                        val tracksDef = async { try { api.searchTracks(query, limit = 15) } catch (e: Exception) { null } }
                        val usersDef = async { try { api.searchUsers(query, limit = 10) } catch (e: Exception) { null } }
                        val albumsDef = async { try { api.searchAlbumsPageMobile(query, limit = 12) } catch (e: Exception) { null } }
                        val playlistsDef = async { try { api.searchPlaylistsPageMobile(query, limit = 8) } catch (e: Exception) { null } }
    
                        tracksDef.await()?.let { searchResultsTracks.addAll(it.collection); tracksNextUrl = it.next_href }
                        usersDef.await()?.let { searchResultsArtists.addAll(it.collection); artistsNextUrl = it.next_href }
                        albumsDef.await()?.let { res ->
                            searchResultsAlbums.addAll(res.collection.map { if (it.isRealAlbum) it else it.copy(isAlbum = true) })
                            albumsNextUrl = res.next_href
                        }
                        playlistsDef.await()?.let { searchResultsPlaylists.addAll(it.collection); playlistsNextUrl = it.next_href }
                    }
                    SearchFilter.TRACKS -> {
                        val response = api.searchTracks(query, limit = 30); searchResultsTracks.addAll(response.collection); tracksNextUrl = response.next_href
                    }
                    SearchFilter.ARTISTS -> {
                        val response = api.searchUsers(query, limit = 30); searchResultsArtists.addAll(response.collection); artistsNextUrl = response.next_href
                    }
                    SearchFilter.PLAYLISTS -> {
                        val albumsDef = async { try { api.searchAlbumsPageMobile(query, limit = 15) } catch (e: Exception) { null } }
                        val playlistsDef = async { try { api.searchPlaylistsPageMobile(query, limit = 25) } catch (e: Exception) { null } }
                        albumsDef.await()?.let { res ->
                            searchResultsAlbums.addAll(res.collection.map { if (it.isRealAlbum) it else it.copy(isAlbum = true) })
                            albumsNextUrl = res.next_href
                        }
                        playlistsDef.await()?.let { res ->
                            searchResultsPlaylists.addAll(res.collection)
                            playlistsNextUrl = res.next_href
                        }
                    }
                }
            }
            if (!isRetry && activeFilter != SearchFilter.ARTISTS && activeFilter != SearchFilter.PLAYLISTS) {
                retryWithRepairedQuery(query)
            }
        }
    
        fun loadMoreSearchResults() {
            if (isSearchLoadingMore) return
            val generation = searchGeneration
            val query = searchQuery
            val source = activeSearchSource
            val filter = activeFilter
            val allPlatforms = searchAllPlatforms
            isSearchLoadingMore = true
            searchPageJob = viewModelScope.launch {
                suspend fun checkRequest() {
                    currentCoroutineContext().ensureActive()
                    check(
                        generation == searchGeneration &&
                            searchQuery == query &&
                            activeSearchSource == source &&
                            activeFilter == filter &&
                            searchAllPlatforms == allPlatforms,
                    ) { "Search changed" }
                }
                try {
                    when (activeFilter) {
                        SearchFilter.TRACKS -> {
                            if (tracksNextUrl != null) {
                                val response = api.getSearchTracksNextPage(tracksNextUrl!!)
                                checkRequest()
                                searchResultsTracks.addAll(response.collection)
                                tracksNextUrl = response.next_href
                            }
                        }
                        SearchFilter.ARTISTS -> {
                            if (artistsNextUrl != null) {
                                val response = api.getSearchUsersNextPage(artistsNextUrl!!)
                                checkRequest()
                                searchResultsArtists.addAll(response.collection)
                                artistsNextUrl = response.next_href
                            }
                        }
                        SearchFilter.PLAYLISTS -> {
                            if (albumsNextUrl != null) {
                                val response = api.getPlaylistsPageMobile(albumsNextUrl!!)
                                checkRequest()
                                searchResultsAlbums.addAll(response.collection.map { if (it.isRealAlbum) it else it.copy(isAlbum = true) })
                                albumsNextUrl = response.next_href
                            }
                            if (playlistsNextUrl != null) {
                                val response = api.getPlaylistsPageMobile(playlistsNextUrl!!)
                                checkRequest()
                                searchResultsPlaylists.addAll(response.collection)
                                playlistsNextUrl = response.next_href
                            }
                        }
                        else -> {}
                    }
                    if (activeSearchSource == SearchSource.YOUTUBE_MUSIC && youtubeMusicContinuation != null) {
                        val cont = youtubeMusicContinuation ?: return@launch
                        val res = withContext(Dispatchers.IO) {
                            com.zionhuang.innertube.YouTube.searchContinuation(cont).getOrNull()
                        }
                        checkRequest()
                        youtubeMusicContinuation = res?.continuation
                        val moreSongs = res?.items?.filterIsInstance<com.zionhuang.innertube.models.SongItem>().orEmpty()
                        val moreMapped = moreSongs.map { song ->
                            val videoUrl = "https://www.youtube.com/watch?v=${song.id}"
                            Track(
                                id = kotlin.math.abs(videoUrl.hashCode().toLong()).coerceAtLeast(1L),
                                title = song.title,
                                user = User(0L, song.artists.joinToString(", ") { it.name }, null),
                                artworkUrl = song.thumbnail,
                                durationMs = (song.duration ?: 0) * 1000L,
                                permalinkUrl = videoUrl,
                                source = "youtube_music"
                            )
                        }
                        searchResultsYoutubeMusic.addAll(moreMapped)
                    }
                    checkRequest()
                    if (verifiedFilterEnabled && verifiedOnly) applyTrackVerification(searchQuery)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    if (generation == searchGeneration) isSearchLoadingMore = false
                }
            }
        }
    
        private fun homeCacheLanguage(): String = com.alananasss.kittytune.core.Strings.resolvedLanguage

        private fun loadFromCache() {
            try {
                val data: HomeCacheData? = HomeCacheFiles.read(homeCacheLanguage()) { reader ->
                    gson.fromJson(reader, object : TypeToken<HomeCacheData>() {}.type)
                }
                if (data != null) {
                    userProfile = data.user
                    if (data.sections.isNotEmpty()) {
                        homeSections.clear()
                        data.sections.forEach { section ->
                            // The old track-only shelf was also cached as an ordinary home row.
                            if (section.type == SectionType.TRACKS_ROW && section.subtitle == str("home_from_your_artists_sub")) {
                                return@forEach
                            }
                            val order = section.order
                            val content: List<Any> = if (order != null) {
                                val t = (section.tracks ?: emptyList()).iterator()
                                val p = (section.playlists ?: emptyList()).iterator()
                                val u = (section.users ?: emptyList()).iterator()
                                order.mapNotNull { c ->
                                    when (c) {
                                        'T' -> if (t.hasNext()) t.next() else null
                                        'P' -> if (p.hasNext()) p.next() else null
                                        'U' -> if (u.hasNext()) u.next() else null
                                        else -> null
                                    }
                                }
                            } else when (section.type) {
                                SectionType.TRACKS_ROW -> section.tracks
                                SectionType.STATIONS_ROW -> section.playlists
                                SectionType.ARTISTS_ROW -> section.users
                                SectionType.DISCOVERY_ROW -> section.tracks
                                SectionType.HIGHLIGHT_ROW -> section.tracks
                            }
                            val notes = section.notes?.takeIf { it.size == content.size }
                            if (content.isNotEmpty()) homeSections.add(
                                HomeSection(
                                    section.title, section.subtitle, content, section.type,
                                    id = section.id, urn = section.urn, layout = section.layout, notes = notes, filters = section.filters,
                                    promo = section.promo, rows = section.rows, columns = section.columns, action = section.action,
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
    
        private fun saveToCache() {
            viewModelScope.launch {
                try {
                    val sectionsCache = homeSections.map { section ->
                        HomeSectionCache(
                            section.title, section.subtitle, section.type,
                            section.content.filterIsInstance<Track>(),
                            section.content.filterIsInstance<Playlist>(),
                            section.content.filterIsInstance<User>(),
                            id = section.id, urn = section.urn, layout = section.layout, notes = section.notes, filters = section.filters,
                            promo = section.promo, rows = section.rows, columns = section.columns, action = section.action,
                            order = section.content.joinToString("") { item ->
                                when (item) { is Track -> "T"; is Playlist -> "P"; is User -> "U"; else -> "?" }
                            },
                        )
                    }
                    val data = HomeCacheData(userProfile, sectionsCache)
                    HomeCacheFiles.write(homeCacheLanguage(), gson.toJson(data))
                } catch (e: Exception) { e.printStackTrace() }
            }
        }

        private fun extractYoutubeVideoId(url: String): String? {
            val pattern = "(?<=watch\\?v=|/videos/|embed/|youtu.be/|/v/|/e/|watch\\?v%3D|watch\\?feature=player_embedded&v=|%2Fvideos%2F|embed%\u200C\u200B2F|youtu.be%2F|%2Fv%2F)[^#&?\\n]*"
            val compiledPattern = Pattern.compile(pattern)
            val matcher = compiledPattern.matcher(url)
            return if (matcher.find()) matcher.group() else null
        }

        private fun handleYoutubeUrl(url: String) {
            isSearchLoading = true
            clearSearchResults()
            viewModelScope.launch {
                try {
                    if (url.contains("list=") || url.contains("radio")) {
                        val encodedUrl = java.net.URLEncoder.encode(url, "UTF-8")
                        _navigateTo.emit("playlist_detail/yt_radio:$encodedUrl")
                        clearSearch()
                        isSearchLoading = false
                        return@launch
                    }

                    val videoId = extractYoutubeVideoId(url)
                    if (videoId != null) {
                        val track = withContext(Dispatchers.IO) {
                            try {
                                com.alananasss.kittytune.data.StreamResolver.init()
                                val youtubeService = org.schabi.newpipe.extractor.ServiceList.YouTube
                                val streamInfo = org.schabi.newpipe.extractor.stream.StreamInfo.getInfo(
                                    youtubeService, 
                                    "https://youtube.com/watch?v=$videoId"
                                )
        
                                val title = streamInfo.name ?: "YouTube Track"
                                val author = streamInfo.uploaderName ?: "YouTube"
                                val art = streamInfo.thumbnails.firstOrNull()?.url ?: "https://img.youtube.com/vi/$videoId/maxresdefault.jpg"
                                val durationMs = streamInfo.duration * 1000L
        
                                Track(
                                    id = videoId.hashCode().toLong(),
                                    title = title,
                                    user = User(0L, author, null),
                                    artworkUrl = art,
                                    durationMs = durationMs,
                                    permalinkUrl = url,
                                    source = "youtube"
                                )
                            } catch (e: Exception) {
                                e.printStackTrace()
                                null
                            }
                        }

                        if (track != null) {
                            _playTrack.emit(track)
                            clearSearch()
                        } else {
                            performSearch(url)
                        }
                    } else {
                        performSearch(url)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    performSearch(url)
                } finally {
                    isSearchLoading = false
                }
            }
        }

        fun loadData() {
            if (!NetworkUtils.isInternetAvailable()) {
                isOfflineMode = true
                isLoading = false
                return
            }
            isOfflineMode = false
            
            viewModelScope.launch {
                val token = tokenManager.getAccessToken()
                if (token.isNullOrEmpty()) loadGuestData() else loadAuthenticatedData()
            }
        }
    
        private suspend fun fetchDiscoverySection(localLikes: List<Track>): HomeSection? {
            return try {
                val seedTrack = if (localLikes.isNotEmpty()) {
                    localLikes.random()
                } else {
                    api.getCharts(limit = 10).collection.mapNotNull { it.track }.randomOrNull()
                }
    
                if (seedTrack == null) return null
    
                val related = api.getRelatedTracks(seedTrack.id, limit = 20)
                val discoveryTracks = related.collection
                    .filter { it.id != seedTrack.id }
                    .shuffled()
                    .take(8)
    
                if (discoveryTracks.isNotEmpty()) {
                    HomeSection(
                        title = str("home_discovery_title"),
                        subtitle = str("home_discovery_subtitle"),
                        content = discoveryTracks,
                        type = SectionType.DISCOVERY_ROW,
                        id = "discovery",
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }
    
        private suspend fun readHomeHistory(): List<HistoryItem> = try {
            historyFlow.first()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            emptyList()
        }

        private suspend fun fetchHistoryBasedSection(history: List<HistoryItem>): HomeSection? {
            return try {
                val recentTracks = history.filter { it.type == "TRACK" }.take(10)
                if (recentTracks.isEmpty()) return null
    
                val seedItem = recentTracks.random()
                val seedTrack = Track(
                    id = seedItem.numericId,
                    title = seedItem.title,
                    user = User(0L, seedItem.subtitle, null),
                    artworkUrl = seedItem.imageUrl,
                    durationMs = 0L,
                    source = (seedItem.source as? String) ?: "soundcloud",
                    permalinkUrl = seedItem.originalUrl
                )
    
                coroutineScope {
                    val relatedSCDef = async {
                        try {
                            if (seedTrack.source == "soundcloud") {
                                api.getRelatedTracks(seedTrack.id, limit = 10).collection
                            } else {
                                api.searchTracks(seedTrack.title ?: "", limit = 10).collection
                            }
                        } catch (e: Exception) { emptyList() }
                    }
                    val relatedYTDef = async {
                        fetchYoutubeRecommendations(seedTrack)
                    }
    
                    val relatedSC = relatedSCDef.await()
                    val relatedYT = relatedYTDef.await()
                    val mixed = (relatedSC + relatedYT).shuffled()
    
                    if (mixed.isNotEmpty()) {
                        HomeSection(
                            title = str("home_section_similar", seedItem.title),
                            subtitle = str("home_section_similar_sub"),
                            content = mixed,
                            type = SectionType.TRACKS_ROW,
                            id = "similar_history",
                        )
                    } else null
                }
            } catch (e: Exception) { null }
        }

        private suspend fun fetchPersonalizedSections(sourceTracks: List<Track>, username: String, historyItems: List<HistoryItem>): List<HomeSection> {
            val sections = mutableStateListOf<HomeSection>()

            val recentTracks = historyItems.filter { it.type == "TRACK" }.take(20).map {
                Track(
                    id = it.numericId,
                    title = it.title,
                    artworkUrl = it.imageUrl,
                    durationMs = 0L,
                    user = User(0, it.subtitle, null),
                    source = it.source,
                    permalinkUrl = it.originalUrl
                )
            }

            try {
                coroutineScope {
                    if (recentTracks.isNotEmpty()) {
                        val habitSeeds = recentTracks.distinctBy { it.id }.take(10)
                        val habitStations = habitSeeds.map { track ->
                            val isYoutube = track.source == "youtube" && !track.permalinkUrl.isNullOrEmpty()
                            val isSpotify = track.source == "spotify" || (track.permalinkUrl != null && track.permalinkUrl!!.contains("spotify"))
                            val spotifyTrackId = if (isSpotify) {
                                track.permalink?.ifBlank { null }
                                    ?: track.permalinkUrl?.substringAfter("track/")?.substringBefore("?")?.substringBefore("/")
                                    ?: track.user?.urn?.removePrefix("spotify:track:")
                                    ?: track.id.toString()
                            } else null
                            val permalink = if (isYoutube) {
                                "yt_radio:${track.permalinkUrl}"
                            } else if (isSpotify && spotifyTrackId != null) {
                                "spotify_radio:$spotifyTrackId"
                            } else {
                                "track_station_marker"
                            }
                            Playlist(
                                id = track.id,
                                title = str("home_station_track_title", track.title ?: ""),
                                artworkUrl = track.fullResArtwork,
                                calculatedArtworkUrl = null,
                                trackCount = 0,
                                user = track.user,
                                permalinkUrl = permalink
                            )
                        }
                        if (habitStations.isNotEmpty()) {
                            sections.add(HomeSection(str("home_habits_title"), str("home_habits_sub"), habitStations, SectionType.STATIONS_ROW, id = "habits"))
                        }
                    }

                    if (sourceTracks.isNotEmpty()) {
                        val rediscoverySeeds = sourceTracks.shuffled().take(10)
                        val rediscoveryStations = rediscoverySeeds.map { track ->
                            val isYoutube = track.source == "youtube" && !track.permalinkUrl.isNullOrEmpty()
                            val isSpotify = track.source == "spotify" || (track.permalinkUrl != null && track.permalinkUrl!!.contains("spotify"))
                            val spotifyTrackId = if (isSpotify) {
                                track.permalink?.ifBlank { null }
                                    ?: track.permalinkUrl?.substringAfter("track/")?.substringBefore("?")?.substringBefore("/")
                                    ?: track.user?.urn?.removePrefix("spotify:track:")
                                    ?: track.id.toString()
                            } else null
                            val permalink = if (isYoutube) {
                                "yt_radio:${track.permalinkUrl}"
                            } else if (isSpotify && spotifyTrackId != null) {
                                "spotify_radio:$spotifyTrackId"
                            } else {
                                "track_station_marker"
                            }
                            Playlist(
                                id = track.id,
                                title = str("home_station_track_title", track.title ?: ""),
                                artworkUrl = track.fullResArtwork,
                                calculatedArtworkUrl = null,
                                trackCount = 0,
                                user = track.user,
                                permalinkUrl = permalink
                            )
                        }
                        if (rediscoveryStations.isNotEmpty()) {
                            sections.add(HomeSection(str("home_rediscovery_title"), str("home_rediscovery_sub"), rediscoveryStations, SectionType.STATIONS_ROW, id = "rediscovery"))
                        }
                    }

                    val recommendedAlbumsDef = async {
                        val finalAlbumList = mutableListOf<Playlist>()
                        try {
                            val favoriteArtistIds = sourceTracks.mapNotNull { it.user?.id }.distinct().shuffled().take(5)
                            if (favoriteArtistIds.isNotEmpty()) {
                                val artistAlbums = favoriteArtistIds.map { artistId ->
                                    async { try { api.fetchUserAlbumsPageMobile(artistId).collection } catch (e: Exception) { emptyList() } }
                                }.map { it.await() }.flatten()
                                finalAlbumList.addAll(artistAlbums)
                            }

                            val topGenres = sourceTracks.mapNotNull { it.genre }.filter { it.isNotBlank() }
                                .groupingBy { it }.eachCount()
                                .toList().sortedByDescending { it.second }.take(2).map { it.first }

                            if (topGenres.isNotEmpty()) {
                                val genreAlbums = topGenres.map { genre ->
                                    async { try { api.searchAlbumsPageMobile(genre, limit = 5).collection } catch (e: Exception) { emptyList() } }
                                }.map { it.await() }.flatten()
                                finalAlbumList.addAll(genreAlbums)
                            }
                        } catch (e: Exception) {
                            finalAlbumList.addAll(api.searchAlbumsPageMobile(str("home_top_albums_query"), limit = 10).collection)
                        }
                        finalAlbumList.distinctBy { it.id }.shuffled().take(10)
                    }

                    val artistStationsDef = async {
                        val artistCandidates = sourceTracks.mapNotNull { it.user }
                            .distinctBy { it.id }
                            .filter { it.id > 0 }
                            .shuffled()
                            .take(5)

                        if (artistCandidates.isNotEmpty()) {
                            artistCandidates.map { artist ->
                                Playlist(
                                    id = artist.id,
                                    title = str("home_station_artist_title", artist.username ?: ""),
                                    artworkUrl = artist.avatarUrl,
                                    calculatedArtworkUrl = null,
                                    trackCount = 0,
                                    user = artist,
                                    permalinkUrl = "artist_station_marker"
                                )
                            }
                        } else {
                            emptyList()
                        }
                    }

                    val likedByDef = async {
                        val candidateIds = sourceTracks.mapNotNull { it.user?.id }.distinct().shuffled().take(10)
                        val validatedUsersDeferred = candidateIds.map { userId ->
                            async { try { val userFull = api.getUser(userId); if (userFull.likesCount > 0) userFull else null } catch (e: Exception) { null } }
                        }
                        val validatedUsers = validatedUsersDeferred.mapNotNull { it.await() }

                        if (validatedUsers.isNotEmpty()) {
                            validatedUsers.map { user ->
                                Playlist(
                                    id = user.id,
                                    title = str("home_liked_by_user_title", user.username ?: ""),
                                    artworkUrl = user.avatarUrl,
                                    calculatedArtworkUrl = null,
                                    trackCount = user.likesCount,
                                    user = user,
                                    permalinkUrl = "liked_by_marker"
                                )
                            }
                        } else {
                            emptyList()
                        }
                    }

                    val seed1 = sourceTracks.take(10).randomOrNull() ?: sourceTracks.first()
                    val relatedDef1 = async {
                        try {
                            if (seed1.source == "soundcloud") {
                                api.getRelatedTracks(seed1.id, limit = 10).collection
                            } else {
                                api.searchTracks(seed1.title ?: "", limit = 10).collection
                            }
                        } catch (e: Exception) { emptyList() }
                    }

                    val newCrewDef = async {
                        val artists = sourceTracks.mapNotNull { it.user }.distinctBy { it.id }.shuffled().take(8)
                        val similarArtists = try {
                            val randomLike = sourceTracks.shuffled().first()
                            api.getRelatedTracks(randomLike.id, limit=10).collection.mapNotNull { it.user }
                        } catch(e:Exception) { emptyList() }
                        (artists + similarArtists).distinctBy { it.id }.shuffled().take(10)
                    }

                    val recommendedAlbums = recommendedAlbumsDef.await()
                    if (recommendedAlbums.isNotEmpty()) {
                        sections.add(HomeSection(str("home_albums_for_you"), null, recommendedAlbums, SectionType.STATIONS_ROW, id = "albums"))
                    }

                    val artistStations = artistStationsDef.await()
                    if(artistStations.isNotEmpty()){
                        sections.add(HomeSection(str("home_discover_stations"), str("home_section_new_crew_sub"), artistStations, SectionType.STATIONS_ROW, id = "stations"))
                    }

                    val likedByItems = likedByDef.await()
                    if (likedByItems.isNotEmpty()) {
                        sections.add(HomeSection(str("home_liked_by_section_title"), str("home_liked_by_section_subtitle"), likedByItems, SectionType.STATIONS_ROW, id = "liked_by"))
                    }

                    val related1 = relatedDef1.await()
                    if (related1.isNotEmpty()) sections.add(HomeSection(str("home_section_similar", seed1.title ?: ""), str("home_section_similar_sub"), related1, SectionType.TRACKS_ROW, id = "similar_seed"))

                    val newCrew = newCrewDef.await()
                    if (newCrew.isNotEmpty()) sections.add(HomeSection(str("home_section_new_crew"), str("home_section_new_crew_sub"), newCrew, SectionType.ARTISTS_ROW, id = "new_crew"))
                }
            } catch (e: Exception) { e.printStackTrace() }
            return sections
        }

        private suspend fun loadGuestData() {
            try {
                userProfile = null
                val localLikes = LikeRepository.likedTracks.value
                val historyItems = readHomeHistory()
                val allSections = mutableListOf<HomeSection>()
    
                coroutineScope {
                    val genericSectionsDef = async { fetchGenericGuestSections() }
                    val personalSectionsDef = async {
                        if (localLikes.isNotEmpty()) fetchPersonalizedSections(localLikes, str("guest_user"), historyItems) else emptyList()
                    }
                    val historySectionDef = async { fetchHistoryBasedSection(historyItems) }
                    val discoverySectionDef = async { fetchDiscoverySection(localLikes) }
                    val recommendationsDef = async { fetchTrackRecommendations(localLikes, historyItems) }

                    val genericSections = genericSectionsDef.await()
                    val personalSections = personalSectionsDef.await()
                    val historySection = historySectionDef.await()
                    val discoverySection = discoverySectionDef.await()
                    val recommendationsSection = recommendationsDef.await()

                    if (discoverySection != null) allSections.add(discoverySection)
                    if (recommendationsSection != null) allSections.add(recommendationsSection)
                    if (historySection != null) allSections.add(historySection)
                    allSections.addAll(personalSections)
                    allSections.addAll(genericSections)
                }
    
                if (allSections.isNotEmpty()) {
                    val seenTitles = HashSet<String>()
                    val seenKeys = HashSet<String>()
                    val distinct = allSections.filter { s ->
                        seenKeys.add(s.key) && (s.title.isBlank() || seenTitles.add(s.title.lowercase()))
                    }
                    homeSections.clear(); homeSections.addAll(distinct); saveToCache()
                } else {
                    delay(2000)
                    if (homeSections.isEmpty()) loadGuestData()
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
    
        private suspend fun fetchGenericGuestSections(): List<HomeSection> {
            val sections = mutableStateListOf<HomeSection>()
            try {
                coroutineScope {
                    val mixedDef = async { runCatching { fetchMixedSelections() }.getOrDefault(emptyList()) }
                    val trendingDef = async { try { api.getCharts(kind = "trending", genre = "soundcloud:genres:all-music").collection.mapNotNull { it.track } } catch(e:Exception){ emptyList() } }
                    val topDef = async { try { api.getCharts(kind = "top", genre = "soundcloud:genres:all-music").collection.mapNotNull { it.track } } catch(e:Exception){ emptyList() } }
                    val albumsDef = async { try { api.searchAlbumsPageMobile(str("home_top_albums_query") + " 2026", limit = 10).collection } catch(e:Exception){ emptyList() } }
                    val hiphopDef = async { try { api.searchTracks("Hip-Hop & Rap", limit = 20).collection } catch(e:Exception){ emptyList() } }
                    val popDef = async { try { api.searchTracks("Pop Music Trending", limit = 20).collection } catch(e:Exception){ emptyList() } }
                    val electroDef = async { try { api.searchPlaylistsPageMobile("Electro House 2026", limit = 10).collection } catch(e:Exception){ emptyList() } }
                    val artistsDef = async { try { val l1 = api.searchUsers("Billboard", limit = 5).collection; val l2 = api.searchUsers("Official Music", limit = 5).collection; (l1+l2).distinctBy{it.id}.shuffled() } catch(e:Exception){ emptyList() } }
    
                    val mixed = mixedDef.await()
                    if (mixed.isNotEmpty()) sections.addAll(mixed)

                    val trending = trendingDef.await()
                    if (trending.isNotEmpty()) sections.add(HomeSection(str("home_trending"), null, trending, SectionType.TRACKS_ROW, id = "trending"))

                    val top = topDef.await()
                    if (top.isNotEmpty()) sections.add(HomeSection(str("home_top_charts"), null, top, SectionType.TRACKS_ROW, id = "top_charts"))
    
                    val albums = albumsDef.await()
                    if (albums.isNotEmpty()) sections.add(HomeSection(str("home_albums_for_you"), null, albums, SectionType.STATIONS_ROW, id = "albums"))
    
                    val hiphop = hiphopDef.await()
                    if (hiphop.isNotEmpty()) sections.add(HomeSection(str("home_hiphop"), null, hiphop, SectionType.TRACKS_ROW, id = "guest_hiphop"))
    
                    val techno = electroDef.await()
                    if (techno.isNotEmpty()) sections.add(HomeSection(str("home_electro"), null, techno, SectionType.STATIONS_ROW, id = "guest_electro"))
    
                    val artists = artistsDef.await()
                    if (artists.isNotEmpty()) sections.add(HomeSection(str("lib_artists"), null, artists, SectionType.ARTISTS_ROW, id = "guest_artists"))
    
                    val pop = popDef.await()
                    if (pop.isNotEmpty()) sections.add(HomeSection(str("home_pop"), null, pop, SectionType.TRACKS_ROW, id = "guest_pop"))
                }
            } catch (e: Exception) { e.printStackTrace() }
            return sections
        }
    
        private suspend fun loadAuthenticatedData() {
            try {
                val me = api.getMePreferMobile()
                userProfile = me
                val allSections = mutableListOf<HomeSection>()
    
                coroutineScope {
                    val rawStreamDef = async {
                        try {
                            api.getMyStream(limit = 30).collection
                        } catch (e: Exception) { emptyList() }
                    }

                    LikeRepository.awaitReady()
                    val localLikes = LikeRepository.likedTracks.value
                    val sourceLikes = if (localLikes.size > 20) localLikes else {
                        try { api.getUserTrackLikes(me.id, limit = 50).collection.mapNotNull { it.track } } catch(e:Exception) { emptyList() }
                    }

                    val historySnapshot = async { readHomeHistory() }

                    val historySectionDef = async { fetchHistoryBasedSection(historySnapshot.await()) }
                    val discoverySectionDef = async { fetchDiscoverySection(sourceLikes) }
                    val recommendationsDef = async { fetchTrackRecommendations(localLikes, historySnapshot.await()) }
                    val sduiDef = async { com.alananasss.kittytune.data.sections.HomeSdui.fetch() }

                    val discoverySection = discoverySectionDef.await()
                    if (discoverySection != null) allSections.add(discoverySection)

                    val rawStream = rawStreamDef.await()
                    if (rawStream.isNotEmpty()) {
                        streamReleasesSignal.tryEmit(rawStream)
                    }
                    val streamTracks = rawStream
                        .filter { it.type == "track" || it.type == "track-repost" }
                        .mapNotNull { it.track }
                        .distinctBy { it.id }
                    if (streamTracks.isNotEmpty()) {
                        allSections.add(HomeSection(str("home_stream"), null, streamTracks, SectionType.HIGHLIGHT_ROW, id = "stream"))
                    }

                    val recommendationsSection = recommendationsDef.await()
                    if (recommendationsSection != null) allSections.add(recommendationsSection)

                    val historySection = historySectionDef.await()
                    if (historySection != null) allSections.add(historySection)


                    if (sourceLikes.isNotEmpty()) {
                        val personalSections = fetchPersonalizedSections(sourceLikes, me.username ?: str("unknown_user"), historySnapshot.await())
                        allSections.addAll(personalSections)
                    }

                    // SoundCloud's own home, as their Android app asks for it (GraphQL); the older
                    // mixed-selections when that fails. Either way it goes after the discovery shelf.
                    val soundCloudSections = sduiDef.await()
                        ?: fetchMixedSelections()
                    if (soundCloudSections.isNotEmpty()) {
                        allSections.addAll(allSections.size.coerceAtMost(1), soundCloudSections)
                    }
                }

                // One shelf per name: where SoundCloud has a shelf this app also builds itself ("Albums for you",
                // "New crew", the latest from followed artists…), theirs is the real one and comes first.
                val seenTitles = HashSet<String>()
                val seenKeys = HashSet<String>()
                val distinct = allSections.filter { section ->
                    seenKeys.add(section.key) && (section.title.isBlank() || seenTitles.add(section.title.lowercase()))
                }

                if (distinct.isNotEmpty()) {
                    homeSections.clear()
                    homeSections.addAll(distinct)
                    saveToCache()
                }

                syncServerHistory()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        private fun syncServerHistory() {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val response = api.getPlayHistory(limit = 50)
                    if (response.isSuccessful && response.body() != null) {
                        val entries = response.body()!!.collection
                        val trackIds = entries.mapNotNull { entry ->
                            entry.urn.substringAfterLast(":").toLongOrNull()
                        }.distinct()

                        if (trackIds.isNotEmpty()) {
                            val fetchedTracksMap = com.alananasss.kittytune.data.trackBatches(trackIds) { ids ->
                                api.fetchTracksByIdsMobile(ids.split(",").map(String::toLong))
                            }

                            val dbItemsToCache = mutableListOf<HistoryItem>()
                            for (entry in entries) {
                                val id = entry.urn.substringAfterLast(":").toLongOrNull() ?: continue
                                val track = fetchedTracksMap[id] ?: continue

                                val effectiveArtwork = track.artworkUrl?.takeIf { it.isNotBlank() }
                                    ?: track.fullResArtwork.takeIf { it.isNotBlank() && !it.contains("picsum.photos") }
                                    ?: track.user?.avatarUrl?.takeIf { it.isNotBlank() }
                                    ?: ""

                                dbItemsToCache.add(
                                    HistoryItem(
                                        id = "track:${track.id}",
                                        numericId = track.id,
                                        title = track.title ?: str("history_untitled_track"),
                                        subtitle = track.displayArtist.ifBlank { track.user?.username.orEmpty() }.ifBlank { str("history_unknown_artist") },
                                        imageUrl = effectiveArtwork,
                                        type = "TRACK",
                                        isVerified = track.user?.verified == true,
                                        source = (track.source as? String) ?: "soundcloud",
                                        originalUrl = track.permalinkUrl,
                                        timestamp = entry.playedAt
                                    )
                                )
                            }

                            if (dbItemsToCache.isNotEmpty()) {
                                HistoryRepository.insertHistoryList(dbItemsToCache)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("HomeViewModel", "Background history sync error: ${e.message}")
                }
            }
        }
    
        private suspend fun fetchTrackRecommendations(localLikes: List<Track>, historyItems: List<HistoryItem>): HomeSection? {
            return try {
                val seedTracks = mutableListOf<Track>()
                seedTracks.addAll(localLikes)
                seedTracks.addAll(historyItems
                    .filter { it.type == "TRACK" }
                    .map {
                        Track(id = it.numericId, title = it.title, user = null, artworkUrl = null, durationMs = 0L)
                    }
                )
    
                if (seedTracks.isEmpty()) return null
    
                val seedsToUse = seedTracks.shuffled().take(5)
    
                val recommendedTracks = coroutineScope {
                    val tasks = seedsToUse.map { seed ->
                        async {
                            try {
                                api.getRelatedTracks(seed.id, limit = 20).collection
                            } catch (e: Exception) {
                                emptyList<Track>()
                            }
                        }
                    }
                    tasks.awaitAll().flatten()
                }
    
                val likedIds = localLikes.map { it.id }.toSet()
                val historyIds = historyItems.map { it.numericId }.toSet()
    
                val finalTracks = recommendedTracks
                    .distinctBy { it.id }
                    .filter { !likedIds.contains(it.id) && !historyIds.contains(it.id) }
                    .shuffled()
                    .take(20)
    
                if (finalTracks.isNotEmpty()) {
                    HomeSection(
                        title = str("home_recommended_tracks"),
                        subtitle = str("home_recommended_tracks_sub"),
                        content = finalTracks,
                        type = SectionType.TRACKS_ROW,
                        id = "recommended",
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    
        /** The section whose genre chip is being applied, so its chips can show it is loading. */
        var replacingSectionKey by mutableStateOf<String?>(null)
            private set

        /**
         * A genre chip of SoundCloud's "Trending by genre": the same section, asked again with the chip's params,
         * replaces the one on the page. Nothing changes if the answer does not come.
         */
        fun applyHomeFilter(section: HomeSection, filter: HomeFilter) {
            if (filter.selected || replacingSectionKey != null) return
            replacingSectionKey = section.key
            viewModelScope.launch {
                try {
                    val fresh = com.alananasss.kittytune.data.sections.HomeSdui.replace(filter.params) ?: return@launch
                    val index = homeSections.indexOfFirst { it.key == section.key }
                    if (index >= 0) {
                        // The answer carries the section's own title; keep the one already shown.
                        homeSections[index] = fresh.copy(title = section.title, subtitle = section.subtitle)
                        saveToCache()
                    }
                } finally {
                    replacingSectionKey = null
                }
            }
        }

        private suspend fun fetchMixedSelections(): List<HomeSection> {
            val sections = mutableListOf<HomeSection>()
            try {
                val response = api.getMixedSelections(limit = 20)
                for (selection in response.collection) {
                    if (selection.items?.collection.isNullOrEmpty()) continue
                    if (selection.urn?.contains("recently-played", ignoreCase = true) == true || 
                        selection.id?.contains("recently-played", ignoreCase = true) == true ||
                        selection.title?.equals("Recently Played", ignoreCase = true) == true) {
                        continue
                    }
                    val parsedItems = mutableListOf<Any>()
                    
                    for (itemJson in selection.items.collection ?: emptyList()) {
                        try {
                            val jsonObj = itemJson.asJsonObject
                            val actualObj = if (jsonObj.has("item")) jsonObj.getAsJsonObject("item") else jsonObj
                            
                            val kind = actualObj.get("kind")?.asString
                            when (kind) {
                                "track" -> parsedItems.add(gson.fromJson(actualObj, Track::class.java))
                                "playlist", "system-playlist" -> parsedItems.add(gson.fromJson(actualObj, Playlist::class.java))
                                "user" -> parsedItems.add(gson.fromJson(actualObj, User::class.java))
                            }
                        } catch (e: Exception) { e.printStackTrace() }
                    }
                    
                    if (parsedItems.isNotEmpty()) {
                        val tracks = parsedItems.filterIsInstance<Track>()
                        val playlists = parsedItems.filterIsInstance<Playlist>()
                        val users = parsedItems.filterIsInstance<User>()
                        
                        // Our own name for the selection where we have one: their titles come back
                        // English whatever Accept-Language says (issue #33).
                        val selectionUrn = selection.urn ?: selection.id
                        val label = com.alananasss.kittytune.data.SoundCloudSelectionLabels
                            .title(selectionUrn, selection.title) ?: "Selection"
                        val labelSub = com.alananasss.kittytune.data.SoundCloudSelectionLabels
                            .subtitle(selectionUrn, selection.description)

                        val isLatest = selection.title?.contains("follow", ignoreCase = true) == true || 
                                       selection.id?.contains("follow", ignoreCase = true) == true ||
                                       selection.urn?.contains("follow", ignoreCase = true) == true

                        if (tracks.isNotEmpty() && playlists.isEmpty() && users.isEmpty()) {
                            sections.add(HomeSection(label, labelSub, tracks, if (isLatest) SectionType.HIGHLIGHT_ROW else SectionType.TRACKS_ROW, urn = selectionUrn))
                        } else if (playlists.isNotEmpty() && tracks.isEmpty() && users.isEmpty()) {
                            sections.add(HomeSection(label, labelSub, playlists, SectionType.STATIONS_ROW, urn = selectionUrn))
                        } else if (users.isNotEmpty() && tracks.isEmpty() && playlists.isEmpty()) {
                            sections.add(HomeSection(label, labelSub, users, SectionType.ARTISTS_ROW, urn = selectionUrn))
                        } else {
                            if (tracks.isNotEmpty()) {
                                sections.add(HomeSection(label, labelSub, tracks, if (isLatest) SectionType.HIGHLIGHT_ROW else SectionType.TRACKS_ROW, urn = selectionUrn))
                            } else if (playlists.isNotEmpty()) {
                                sections.add(HomeSection(label, labelSub, playlists, SectionType.STATIONS_ROW, urn = selectionUrn))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return sections
        }

        private fun getIconForGenre(genre: String): ImageVector {
            val lowerCaseGenre = genre.lowercase(Locale.ROOT)
            return when {
                "phonk" in lowerCaseGenre -> Icons.Rounded.TimeToLeave
                "rock" in lowerCaseGenre -> Icons.Rounded.Whatshot
                "hip hop" in lowerCaseGenre || "rap" in lowerCaseGenre -> Icons.Rounded.Mic
                "house" in lowerCaseGenre || "techno" in lowerCaseGenre || "edm" in lowerCaseGenre -> Icons.Rounded.Nightlife
                "ambient" in lowerCaseGenre || "lo-fi" in lowerCaseGenre || "lofi" in lowerCaseGenre -> Icons.Rounded.Spa
                else -> Icons.Rounded.MusicNote
            }
        }
    
        private fun parseSoundCloudTags(tagList: String?): List<String> {
            if (tagList.isNullOrBlank()) return emptyList()
            val tags = mutableListOf<String>()
            val pattern = Pattern.compile("\"([^\"]*)\"|(\\S+)")
            val matcher = pattern.matcher(tagList)
            while (matcher.find()) {
                if (matcher.group(1) != null) {
                    tags.add(matcher.group(1)!!)
                } else {
                    tags.add(matcher.group(2)!!)
                }
            }
            return tags
        }
    
        private suspend fun generatePersonalizedCategories(
            tags: List<Triple<Long, String?, String?>>,
        ) {
            if (tags.isEmpty()) {
                withContext(Dispatchers.Main) { personalizedCategories.clear() }
                return
            }
            // HistoryItem has neither genre nor tags. Only the first 20 likes contribute.
            withContext(Dispatchers.Default) {
                val allTags = mutableListOf<String>()
                val excludedTags = setOf("music", "audio", "soundcloud", "song", "trap", "remix")
    
                tags.forEach { (_, genreTag, tagList) ->
                    genreTag?.let { genre ->
                        if (genre.isNotBlank() && genre.length > 2 && !excludedTags.contains(genre.lowercase(Locale.ROOT))) {
                            allTags.add(genre.trim())
                        }
                    }
                    tagList?.let { tagsStr ->
                        parseSoundCloudTags(tagsStr).forEach { tag ->
                            if (tag.isNotBlank() && tag.length > 2 && !excludedTags.contains(tag.lowercase(Locale.ROOT))) {
                                allTags.add(tag.trim())
                            }
                        }
                    }
                }
    
                val topTags = allTags
                    .groupingBy { it.lowercase(Locale.ROOT) }
                    .eachCount()
                    .toList()
                    .sortedByDescending { it.second }
                    .take(10)
                    .map { it.first }
    
                val newCategories = topTags.map { tag ->
                    SearchCategory(
                        id = tag,
                        title = tag.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
                        query = tag,
                        icon = getIconForGenre(tag)
                    )
                }
                withContext(Dispatchers.Main) {
                    personalizedCategories.clear()
                    personalizedCategories.addAll(newCategories)
                }
            }
        }
    }




