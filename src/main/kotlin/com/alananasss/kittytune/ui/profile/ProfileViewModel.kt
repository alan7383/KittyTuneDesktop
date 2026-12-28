    package com.alananasss.kittytune.ui.profile
    
    import com.alananasss.kittytune.core.Application
    import com.alananasss.kittytune.core.str
    import java.util.Base64
    import com.alananasss.kittytune.core.Toaster
        import androidx.compose.runtime.getValue
    import androidx.compose.runtime.mutableStateListOf
    import androidx.compose.runtime.mutableStateOf
    import androidx.compose.runtime.setValue
    import com.alananasss.kittytune.core.AndroidViewModel
    import androidx.lifecycle.viewModelScope
    import com.alananasss.kittytune.data.network.EditProfileLimits
    import com.alananasss.kittytune.data.network.MobileApiPlayableSource
    import com.alananasss.kittytune.data.network.MobileUpdateProfileRequest
    import com.alananasss.kittytune.data.network.RetrofitClient
    import com.alananasss.kittytune.data.network.getMePreferMobile
    import com.alananasss.kittytune.domain.*
    import kotlinx.coroutines.Dispatchers
    import kotlinx.coroutines.async
    import kotlinx.coroutines.coroutineScope
    import kotlinx.coroutines.flow.MutableSharedFlow
    import kotlinx.coroutines.flow.SharedFlow
    import kotlinx.coroutines.flow.asSharedFlow
    import kotlinx.coroutines.launch
    import kotlinx.coroutines.withContext
    import java.io.ByteArrayOutputStream
    
    // Tab enum
    enum class ProfileTab {
        POPULAR,
        TRACKS,
        ALBUMS,
        PLAYLISTS,
        LIKES,
        REPOSTS
    }
    
    class ProfileViewModel(application: Application) : AndroidViewModel(application) {
        companion object {
            /** Profiles opened lately, kept for the next time they are opened. */
            private val snapshots = com.alananasss.kittytune.core.BoundedCache<Long, ProfileSnapshot>(16)

            /** External catalog profiles (Spotify/Deezer/TIDAL/Qobuz) keyed by route id so sub-screens open instantly. */
            private val externalSnapshots = com.alananasss.kittytune.core.BoundedCache<String, ExternalProfileSnapshot>(16)

            /** Maps synthetic numeric [User.id] hashes back to their canonical external artist route id. */
            private val stableIdRoutes = com.alananasss.kittytune.core.BoundedCache<Long, String>(64)

            /** [keepLast] keeps the profiles opened last, the ones "back" leads to; another is asked for again. */
            fun releaseMemory(keepLast: Boolean) {
                val kept = if (keepLast) KEPT_WHILE_AWAY else 0
                snapshots.trimTo(kept)
                externalSnapshots.trimTo(kept)
            }

            private const val KEPT_WHILE_AWAY = 3

            /** A copy younger than this is shown and not asked for again. */
            private const val SNAPSHOT_FRESH_MS = 90_000L

            /** A copy older than this is not shown while the page loads. */
            private const val SNAPSHOT_TTL_MS = 15 * 60_000L

            private val _refreshTrigger = MutableSharedFlow<Long>(extraBufferCapacity = 1)
            val refreshTrigger: SharedFlow<Long> = _refreshTrigger.asSharedFlow()

            fun triggerRefresh(userId: Long = 0L) {
                _refreshTrigger.tryEmit(userId)
            }
        }

        private val api = RetrofitClient.create()
    
        var user by mutableStateOf<User?>(null)
        var isCurrentUser by mutableStateOf(false)
        var isSpotifyProfile by mutableStateOf(false)
        var externalProvider by mutableStateOf<String?>(null)
        val isExternalProfile: Boolean get() = externalProvider != null || isSpotifyProfile
        val providerSource: String get() = externalProvider ?: if (isSpotifyProfile) "spotify" else "soundcloud"
        val externalProviderLabel: String? get() = when (providerSource) {
            "spotify" -> "Spotify"
            "deezer" -> "Deezer"
            "tidal" -> "TIDAL"
            "qobuz" -> "Qobuz"
            else -> null
        }
        val canFollowArtist: Boolean get() = !isExternalProfile || isSpotifyProfile
        var spotifyArtist by mutableStateOf<com.alananasss.kittytune.data.spotify.SpotifyArtist?>(null)
        var isLoading by mutableStateOf(true)
        var selectedTab by mutableStateOf(ProfileTab.POPULAR)
    
        // Content lists
        val popularTracks = mutableStateListOf<Track>()

        /** Titles of the account's own tracks, to tell its streaming profile from a homonym's (see ArtistReach.profileFor). */
        val ownTrackTitles: List<String>
            get() = (popularTracks + allTracks).mapNotNull { it.title?.takeIf(String::isNotBlank) }.distinct().take(80)
        val allTracks = mutableStateListOf<Track>()
        val repostedTracks = mutableStateListOf<Track>()
        /** What the artist wrote when reposting a song, by the song's id: SoundCloud's repost caption. */
        val repostCaptions = androidx.compose.runtime.mutableStateMapOf<Long, String>()
        val popularReleases = mutableStateListOf<Playlist>()
        val albums = mutableStateListOf<Playlist>()
        val singles = mutableStateListOf<Playlist>()
        val compilations = mutableStateListOf<Playlist>()
        val appearsOn = mutableStateListOf<Playlist>()
        val discoveredOn = mutableStateListOf<Playlist>()
        val playlists = mutableStateListOf<Playlist>()
        val likedTracks = mutableStateListOf<Track>()
        val similarArtists = mutableStateListOf<User>()
        val socialMediaLinks = mutableStateListOf<ProfileSocialLink>()
        var supportLink by mutableStateOf<ProfileSocialLink?>(null)
        var isSavingProfile by mutableStateOf(false)
        /** What the artist pinned to the top of their profile, in their order. */
        val spotlight = mutableStateListOf<SpotlightItem>()
        val social = ArtistSocial(viewModelScope, api) { com.alananasss.kittytune.core.Toaster.show(str("error_generic")) }
        val userComments = mutableStateListOf<Comment>()
        private var commentsNextUrl: String? = null
        var isCommentsLoadingMore by mutableStateOf(false)

        private var likesNextUrl: String? = null
        var isLikesLoadingMore by mutableStateOf(false)
            private set

        fun hasMoreLikes(): Boolean = likesNextUrl != null

        fun loadMoreLikes() {
            val next = likesNextUrl ?: return
            if (isLikesLoadingMore) return
            viewModelScope.launch {
                isLikesLoadingMore = true
                try {
                    if (next.contains("api-mobile.soundcloud.com")) {
                        val page = api.getUserLikesMobileNextPage(next)
                        val newTracks = page.collection.mapNotNull(::mobilePlayableTrackOf)
                        val known = likedTracks.mapTo(HashSet()) { it.id }
                        likedTracks.addAll(newTracks.filter { it.id !in known })
                        likesNextUrl = page.nextUrl
                    } else {
                        val urlToFetch = next.replace("limit=50", "limit=200")
                        val page = api.getTrackLikesNextPage(urlToFetch)
                        val newTracks = page.collection.mapNotNull(::likedTrackOf)
                        val known = likedTracks.mapTo(HashSet()) { it.id }
                        likedTracks.addAll(newTracks.filter { it.id !in known })
                        likesNextUrl = page.next_href?.replace("limit=50", "limit=200")
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isLikesLoadingMore = false
                }
            }
        }

        private var tracksNextUrl: String? = null
        var isTracksLoadingMore by mutableStateOf(false)
            private set

        fun hasMoreTracks(): Boolean = tracksNextUrl != null

        /**
         * Every one of the artist's songs, all pages of them, for shuffling the whole of their work rather than the
         * first pages. The pages already loaded are kept; only the rest is asked for.
         */
        suspend fun loadAllTracks(): List<Track> {
            var guard = 0
            while (tracksNextUrl != null && guard < 40) {
                val next = tracksNextUrl ?: break
                val (newTracks, nextHref) = fetchTracksNextPage(next) ?: break
                val known = allTracks.mapTo(HashSet()) { it.id }
                allTracks.addAll(newTracks.filter { it.id !in known })
                tracksNextUrl = nextHref
                guard++
            }
            return allTracks.toList()
        }

        fun loadMoreTracks() {
            val next = tracksNextUrl ?: return
            if (isTracksLoadingMore) return
            viewModelScope.launch {
                isTracksLoadingMore = true
                try {
                    val (newTracks, nextHref) = fetchTracksNextPage(next) ?: return@launch
                    val known = allTracks.mapTo(HashSet()) { it.id }
                    allTracks.addAll(newTracks.filter { it.id !in known })
                    tracksNextUrl = nextHref
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isTracksLoadingMore = false
                }
            }
        }

        private suspend fun fetchTracksNextPage(nextUrl: String): Pair<List<Track>, String?>? = runCatching {
            if (nextUrl.contains("api-mobile.soundcloud.com")) {
                val page = api.getUserTracksMobileNextPage(nextUrl)
                page.collection.mapNotNull(::mobilePlayableTrackOf) to page.nextUrl
            } else {
                val page = api.getUserTracksNextPage(nextUrl)
                page.collection.filterNotNull() to page.next_href
            }
        }.getOrNull()

        private fun mobilePlayableTrackOf(item: MobileApiPlayableSource): Track? {
            val millis = item.createdAt?.let(::parseSoundCloudTime)
            return item.track?.toDomainTrack(
                likedAtMillis = millis,
                fallbackCreatedAt = item.createdAt,
                caption = item.caption?.trim()?.takeIf(String::isNotEmpty),
            )
        }
    
        var artistStationId: Long? = null

        // Full-discography pagination (Spotify catalog artists only).
        private var discographyOffset = 0
        private var discographyTotalCount = 0
        private var discographyExhausted = false
        var isDiscographyLoadingMore by mutableStateOf(false)
            private set

        /** True when more releases can still be paged in via queryArtistDiscographyAll. */
        fun hasMoreDiscography(): Boolean =
            isSpotifyProfile && !discographyExhausted &&
                (discographyTotalCount == 0 || discographyOffset < discographyTotalCount)

        /**
         * Appends the next page of the artist's complete discography, routing
         * each release to its section (albums / singles / compilations) by type
         * and skipping entries already surfaced by the overview.
         */
        fun loadMoreDiscography() {
            val artistId = spotifyArtist?.id ?: return
            if (isDiscographyLoadingMore || !hasMoreDiscography()) return

            viewModelScope.launch {
                isDiscographyLoadingMore = true
                try {
                    val page = com.alananasss.kittytune.data.spotify.SpotifyRepository
                        .getArtistDiscographyPage(artistId, offset = discographyOffset, limit = 50)
                    if (page == null) {
                        discographyExhausted = true
                        return@launch
                    }
                    val (releases, total) = page
                    if (total > 0) discographyTotalCount = total

                    if (releases.isEmpty()) {
                        discographyExhausted = true
                        return@launch
                    }

                    for (release in releases) {
                        val playlist = release.toPlaylist()
                        when (release.releaseType?.uppercase()) {
                            "ALBUM" -> if (albums.none { it.permalink == playlist.permalink }) albums.add(playlist)
                            "SINGLE", "EP" -> if (singles.none { it.permalink == playlist.permalink }) singles.add(playlist)
                            "COMPILATION" -> if (compilations.none { it.permalink == playlist.permalink }) compilations.add(playlist)
                            else -> {
                                // Unknown type: route by track count heuristic.
                                when {
                                    release.totalTracks <= 3 -> if (singles.none { it.permalink == playlist.permalink }) singles.add(playlist)
                                    else -> if (albums.none { it.permalink == playlist.permalink }) albums.add(playlist)
                                }
                            }
                        }
                    }

                    discographyOffset += releases.size
                    if (discographyTotalCount in 1..discographyOffset) discographyExhausted = true
                    saveExternalSnapshot("spotify_artist:$artistId")
                } catch (e: Exception) {
                    println("[ProfileViewModel] Failed to load discography page: ${e.message}")
                } finally {
                    isDiscographyLoadingMore = false
                }
            }
        }

    init {
        viewModelScope.launch {
            _refreshTrigger.collect { targetUserId ->
                val currentId = user?.id
                if (!isExternalProfile && currentId != null && (targetUserId == 0L || targetUserId == currentId)) {
                    loadProfile(currentId, forceReload = true)
                }
            }
        }

        viewModelScope.launch {
            com.alananasss.kittytune.data.RepostRepository.repostedTrackIds.collect { repostedIds ->
                if (isCurrentUser) {
                    repostedTracks.removeAll { track -> !repostedIds.contains(track.id) }
                }
            }
        }

        viewModelScope.launch {
            com.alananasss.kittytune.data.MusicManager.trackUpdatedFlow.collect { updatedTrack ->
                val popIdx = popularTracks.indexOfFirst { it.id == updatedTrack.id }
                if (popIdx != -1) popularTracks[popIdx] = updatedTrack

                val allIdx = allTracks.indexOfFirst { it.id == updatedTrack.id }
                if (allIdx != -1) allTracks[allIdx] = updatedTrack

                val repIdx = repostedTracks.indexOfFirst { it.id == updatedTrack.id }
                if (repIdx != -1) repostedTracks[repIdx] = updatedTrack

                val likeIdx = likedTracks.indexOfFirst { it.id == updatedTrack.id }
                if (likeIdx != -1) likedTracks[likeIdx] = updatedTrack
            }
        }

        viewModelScope.launch {
            com.alananasss.kittytune.data.MusicManager.trackDeletedFlow.collect { deletedTrackId ->
                popularTracks.removeAll { it.id == deletedTrackId }
                allTracks.removeAll { it.id == deletedTrackId }
                repostedTracks.removeAll { it.id == deletedTrackId }
                likedTracks.removeAll { it.id == deletedTrackId }
            }
        }
    }
    
        // Helper to get strings from resources
        private fun getString(resId: String): String = str(resId)
        private fun getString(resId: String, vararg formatArgs: Any): String = str(resId, *formatArgs)
    
    
        // Helper to paginate through all user tracks.
        // Limit to 5 pages (1000 tracks) for fast initial load; users can scroll-to-load more later.
        /** The first page of a user's tracks, and where the next one is. */
        private suspend fun fetchUserTracksFirstPage(userId: Long): Pair<List<Track>, String?> = try {
            val mobilePage = runCatching { api.getUserTracksMobile(userId, limit = 100) }.getOrNull()
            val mobileTracks = mobilePage?.collection?.mapNotNull(::mobilePlayableTrackOf).orEmpty()
            if (mobilePage != null && mobileTracks.isNotEmpty()) {
                mobileTracks to mobilePage.nextUrl
            } else {
                val page = api.getUserTracks(userId, limit = 200)
                page.collection.filterNotNull() to page.next_href
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList<Track>() to null
        }

        /** Older tracks after the first page, a few pages at most, added as they arrive. */
        private suspend fun appendUserTracks(firstNextUrl: String?, maxPages: Int = 5) {
            var nextUrl = firstNextUrl
            var pageCount = 0
            try {
                while (nextUrl != null && pageCount < maxPages) {
                    val (newTracks, nextHref) = fetchTracksNextPage(nextUrl) ?: break
                    val known = allTracks.mapTo(HashSet()) { it.id }
                    allTracks.addAll(newTracks.filter { it.id !in known })
                    nextUrl = nextHref
                    pageCount++
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                tracksNextUrl = nextUrl
            }
        }

        /** The first page of a user's likes, and where the next one is. */
        private suspend fun fetchUserLikesFirstPage(userId: Long): Pair<List<Track>, String?> = try {
            val mobilePage = runCatching { api.getUserLikesMobile(userId, limit = 50) }.getOrNull()
            val mobileLikes = mobilePage?.collection?.mapNotNull(::mobilePlayableTrackOf).orEmpty()
            if (mobilePage != null && mobileLikes.isNotEmpty()) {
                mobileLikes to mobilePage.nextUrl
            } else {
                val page = api.getUserTrackLikes(userId, limit = 50)
                page.collection.mapNotNull(::likedTrackOf) to page.next_href
            }
        } catch (_: Exception) {
            emptyList<Track>() to null
        }

        /** Up to three more pages of likes (150 tracks), added as they arrive. */
        private suspend fun appendUserLikes(firstNextUrl: String?, maxPages: Int = 3) {
            var nextUrl = firstNextUrl
            var pageCount = 0
            try {
                while (nextUrl != null && pageCount < maxPages) {
                    if (nextUrl.contains("api-mobile.soundcloud.com")) {
                        val page = api.getUserLikesMobileNextPage(nextUrl)
                        val known = likedTracks.mapTo(HashSet()) { it.id }
                        likedTracks.addAll(page.collection.mapNotNull(::mobilePlayableTrackOf).filter { it.id !in known })
                        nextUrl = page.nextUrl
                    } else {
                        val urlToFetch = nextUrl.replace("limit=50", "limit=200")
                        val page = api.getTrackLikesNextPage(urlToFetch)
                        val known = likedTracks.mapTo(HashSet()) { it.id }
                        likedTracks.addAll(page.collection.mapNotNull(::likedTrackOf).filter { it.id !in known })
                        nextUrl = page.next_href?.replace("limit=50", "limit=200")
                    }
                    pageCount++
                }
            } catch (_: Exception) {
            } finally {
                likesNextUrl = nextUrl
            }
        }

        // mapNotNull callers: an entry can arrive with no track when the like points at something deleted,
        // private or blocked.
        private fun likedTrackOf(item: com.alananasss.kittytune.domain.TrackLikeItem): Track? {
            val track = item.track ?: return null
            val millis = item.createdAt?.let(::parseSoundCloudTime)
            return track.copy(likedAt = millis ?: track.likedAt, createdAt = item.createdAt ?: track.createdAt)
        }

        private fun parseSoundCloudTime(raw: String): Long? =
            runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
                ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time }.getOrNull()

        /** Artists like this one: prefer SoundCloud's mobile `/related-artists/{urn}`, fall back to station tracks. */
        private suspend fun fetchSimilarArtists(userId: Long, station: com.alananasss.kittytune.domain.Playlist?): List<User> = try {
            val mobileRelated = runCatching {
                api.getRelatedArtistsMobile(userId, limit = 30).collection
                    .map { it.toDomainUser() }
                    .filter { it.id > 0L && it.id != userId }
                    .distinctBy { it.id }
                    .take(10)
            }.getOrDefault(emptyList())
            if (mobileRelated.isNotEmpty()) {
                mobileRelated
            } else {
                val related = api.getRelatedTracks(station?.tracks?.firstOrNull()?.id ?: 0, limit = 20)
                related.collection.mapNotNull { it.user }.filter { it.id != userId }.distinctBy { it.id }.shuffled().take(10)
            }
        } catch (_: Exception) {
            emptyList()
        }

        /**
         * A profile SoundCloud would not return: the Spotify artist it was matched to before, or one found by the
         * name it was last seen under, or nothing.
         */
        private suspend fun loadUnknownProfile(userId: Long, forceReload: Boolean) {
            val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
            val mappedSpotifyId = prefs.getSpotifyArtistIdForStableId(userId)
            if (!mappedSpotifyId.isNullOrBlank()) {
                loadSpotifyArtist(mappedSpotifyId, forceReload)
                return
            }
            val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
            val artistName = dao.getHistoryItemById(userId, "profile:$userId")?.title
            if (!artistName.isNullOrBlank()) {
                val search = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(artistName)
                val match = search.artists.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
                    ?: search.artists.firstOrNull { it.name.contains(artistName, ignoreCase = true) || artistName.contains(it.name, ignoreCase = true) }
                if (match != null) {
                    prefs.saveSpotifyArtistMapping(userId, match.id)
                    loadSpotifyArtist(match.id, forceReload)
                    return
                }
            }
            user = null
        }

        fun loadProfile(userIdStr: String, forceRefresh: Boolean = false) {
            val decoded = runCatching { java.net.URLDecoder.decode(userIdStr, "UTF-8") }.getOrDefault(userIdStr).trim()
            val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(decoded)
            when {
                decoded.startsWith("deezer:artist:") || decoded.startsWith("deezer_artist:") -> {
                    loadExternalArtist("deezer", decoded.removePrefix("deezer:artist:").removePrefix("deezer_artist:"), forceRefresh)
                    return
                }
                decoded.startsWith("tidal:artist:") || decoded.startsWith("tidal_artist:") -> {
                    loadExternalArtist("tidal", decoded.removePrefix("tidal:artist:").removePrefix("tidal_artist:"), forceRefresh)
                    return
                }
                decoded.startsWith("qobuz:artist:") || decoded.startsWith("qobuz_artist:") -> {
                    loadExternalArtist("qobuz", decoded.removePrefix("qobuz:artist:").removePrefix("qobuz_artist:"), forceRefresh)
                    return
                }
                decoded.startsWith("spotify:") || decoded.startsWith("spotify_artist:") || decoded.startsWith("spotify") -> {
                    loadSpotifyArtist(cleanId, forceRefresh)
                    return
                }
            }
            if (cleanId.length == 22 && cleanId.all { it.isLetterOrDigit() }) {
                loadSpotifyArtist(cleanId, forceRefresh)
                return
            }
            val id = decoded.toLongOrNull()
            if (id != null && id > 0L) {
                val cachedRoute = stableIdRoutes[id]
                if (!cachedRoute.isNullOrBlank() && cachedRoute != decoded) {
                    loadProfile(cachedRoute, forceRefresh)
                    return
                }
                val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
                val mappedSpotifyId = prefs.getSpotifyArtistIdForStableId(id)
                if (!mappedSpotifyId.isNullOrBlank()) {
                    loadSpotifyArtist(mappedSpotifyId, forceRefresh)
                    return
                }
                if (id > 1000000000000L) {
                    viewModelScope.launch {
                        isLoading = true
                        val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                        val histItem = dao.getHistoryItemById(id, "profile:$id")
                        val artistName = histItem?.title
                        if (!artistName.isNullOrBlank()) {
                            val search = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(artistName)
                            val match = search.artists.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
                                ?: search.artists.firstOrNull { it.name.contains(artistName, ignoreCase = true) || artistName.contains(it.name, ignoreCase = true) }
                            if (match != null) {
                                prefs.saveSpotifyArtistMapping(id, match.id)
                                loadSpotifyArtist(match.id, forceRefresh)
                                return@launch
                            }
                        }
                        loadProfile(id, forceRefresh)
                    }
                    return
                }
                loadProfile(id, forceRefresh)
            } else if (decoded.isNotBlank() && decoded != "0") {
                resolveAndLoadProfile(decoded, forceRefresh)
            }
        }

        private fun resolveAndLoadProfile(query: String, forceRefresh: Boolean = false) {
            viewModelScope.launch {
                isLoading = true
                user = null
                try {
                    val spotifyResults = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(query)
                    val spotifyArtist = spotifyResults.artists.firstOrNull {
                        it.name.equals(query, ignoreCase = true)
                    } ?: spotifyResults.artists.firstOrNull {
                        it.name.contains(query, ignoreCase = true) || query.contains(it.name, ignoreCase = true)
                    }

                    if (spotifyArtist != null) {
                        loadSpotifyArtist(spotifyArtist.id, forceRefresh)
                        return@launch
                    }

                    val resolved = try {
                        val soundCloudUrl = if (query.startsWith("http")) query else "https://soundcloud.com/$query"
                        api.resolveUrl(soundCloudUrl)
                    } catch (_: Exception) { null }
                    if (resolved != null && resolved.isJsonObject) {
                        val id = resolved.get("id")?.asLong
                        if (id != null && id > 0L) {
                            loadProfile(id, forceRefresh)
                            return@launch
                        }
                    }
                } catch (e: Exception) {
                    println("[ProfileViewModel] Failed to resolve profile: $query ${e.message}")
                } finally {
                    isLoading = false
                }
            }
        }

        private fun clearProfileLists() {
            popularTracks.clear()
            allTracks.clear()
            repostedTracks.clear()
            spotlight.clear()
            repostCaptions.clear()
            popularReleases.clear()
            albums.clear()
            singles.clear()
            compilations.clear()
            appearsOn.clear()
            discoveredOn.clear()
            playlists.clear()
            likedTracks.clear()
            similarArtists.clear()
            socialMediaLinks.clear()
            supportLink = null
            userComments.clear()
            commentsNextUrl = null
        }

        fun loadExternalArtist(provider: String, rawId: String, forceRefresh: Boolean = false) {
            val cleanId = rawId.trim()
            if (cleanId.isBlank()) return
            val routeKey = "${provider}_artist:$cleanId"
            if (!forceRefresh && externalProvider == provider && user?.permalink == cleanId && user != null) {
                isLoading = false
                return
            }
            if (!forceRefresh) {
                val kept = externalSnapshots[routeKey]
                if (kept != null && System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_TTL_MS) {
                    restoreExternalSnapshot(kept)
                    if (System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_FRESH_MS) return
                }
            }
            viewModelScope.launch {
                val hadCached = user?.permalink == cleanId && externalProvider == provider
                isSpotifyProfile = false
                spotifyArtist = null
                externalProvider = provider
                isCurrentUser = false
                if (!hadCached) {
                    isLoading = true
                    user = null
                    clearProfileLists()
                }
                discographyOffset = 0
                discographyTotalCount = 0
                discographyExhausted = true
                try {
                    val payload = when (provider) {
                        "deezer" -> com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getArtistProfile(cleanId)
                        "tidal" -> com.alananasss.kittytune.data.tidal.TidalSearchRepository.getArtistProfile(cleanId)
                        "qobuz" -> com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getArtistProfile(cleanId)
                        else -> null
                    }
                    if (payload != null) {
                        clearProfileLists()
                        val resolvedUser = payload.user.copy(
                            description = payload.biography ?: payload.user.description,
                        )
                        user = resolvedUser
                        stableIdRoutes[resolvedUser.id] = routeKey
                        popularTracks.addAll(payload.topTracks)
                        albums.addAll(payload.albums)
                        singles.addAll(payload.singles)
                        compilations.addAll(payload.compilations)
                        similarArtists.addAll(payload.similarArtists)
                        saveExternalSnapshot(routeKey)
                    }
                } catch (e: Exception) {
                    println("[ProfileViewModel] Failed to load $provider artist: ${e.message}")
                } finally {
                    isLoading = false
                }
            }
        }

        fun loadSpotifyArtist(artistId: String, forceRefresh: Boolean = false) {
            val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(artistId)
            if (cleanId.isBlank()) return
            if (spotifyArtist?.id == cleanId && user != null && !forceRefresh) {
                isLoading = false
                return
            }
            val routeKey = "spotify_artist:$cleanId"
            if (!forceRefresh) {
                val kept = externalSnapshots[routeKey]
                if (kept != null && System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_TTL_MS) {
                    restoreExternalSnapshot(kept)
                    if (System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_FRESH_MS) return
                }
            }

            viewModelScope.launch {
                val hadCached = spotifyArtist?.id == cleanId && user != null
                isSpotifyProfile = true
                externalProvider = "spotify"
                isCurrentUser = false
                if (!hadCached) {
                    isLoading = true
                    user = null
                    clearProfileLists()
                }

                try {
                    val isBase62Id = cleanId.length == 22 && cleanId.all { it.isLetterOrDigit() }
                    var artist = if (isBase62Id) {
                        com.alananasss.kittytune.data.spotify.SpotifyRepository.getArtist(cleanId)
                    } else null

                    if (artist == null && !isBase62Id) {
                        val searchRes = com.alananasss.kittytune.data.spotify.SpotifyRepository.search(cleanId)
                        val match = searchRes.artists.firstOrNull { it.name.trim().equals(cleanId.trim(), ignoreCase = true) }
                            ?: searchRes.artists.firstOrNull { it.name.trim().startsWith(cleanId.trim(), ignoreCase = true) || cleanId.trim().startsWith(it.name.trim(), ignoreCase = true) }
                            ?: searchRes.artists.firstOrNull { it.name.contains(cleanId, ignoreCase = true) || cleanId.contains(it.name, ignoreCase = true) }
                        if (match != null) {
                            artist = com.alananasss.kittytune.data.spotify.SpotifyRepository.getArtist(match.id)
                        }
                    }
                    if (artist != null) {
                        clearProfileLists()
                        spotifyArtist = artist
                        val u = artist.toUser()
                        user = u.copy(
                            description = artist.biography
                        )
                        val canonicalKey = "spotify_artist:${artist.id}"
                        stableIdRoutes[u.id] = canonicalKey
                        popularTracks.addAll(artist.topTracks.map { it.toTrack() })
                        val popRels = artist.popularReleases.map { it.toPlaylist() }
                        val albRels = artist.albums.map { it.toPlaylist() }
                        val sngRels = artist.singles.map { it.toPlaylist() }
                        val compRels = artist.compilations.map { it.toPlaylist() }

                        albums.addAll(albRels)
                        singles.addAll(sngRels)
                        compilations.addAll(compRels)

                        if (popRels.isNotEmpty()) {
                            popularReleases.addAll(popRels)
                        } else {
                            popularReleases.addAll((albRels.take(5) + sngRels.take(5)))
                        }

                        appearsOn.addAll(artist.appearsOn.map { it.toPlaylist() })
                        discoveredOn.addAll(artist.discoveredOn.map { it.toPlaylist() })
                        similarArtists.addAll(
                            artist.relatedArtists
                                .filter { it.id.isNotBlank() }
                                .distinctBy { it.id }
                                .map { rel ->
                                    User(
                                        id = kotlin.math.abs(rel.id.hashCode().toLong() shl 16 or (rel.id.reversed().hashCode().toLong() and 0xFFFFL)),
                                        username = rel.name,
                                        avatarUrl = rel.avatarUrl,
                                        verified = rel.verified,
                                        urn = "spotify:artist:${rel.id}",
                                        permalink = rel.id
                                    )
                                }
                        )
                        socialMediaLinks.addAll(
                            artist.externalLinks
                                .filter { it.url.isNotBlank() }
                                .map { ProfileSocialLink(title = it.name, network = it.name.lowercase(), url = it.url) }
                        )

                        // Reset full-discography pagination state (queryArtistDiscographyAll).
                        discographyOffset = 0
                        discographyTotalCount = 0
                        discographyExhausted = false
                        saveExternalSnapshot(canonicalKey)
                        if (routeKey != canonicalKey) saveExternalSnapshot(routeKey)
                    }
                } catch (e: Exception) {
                    println("[ProfileViewModel] Failed to load Spotify artist: ${e.message}")
                } finally {
                    isLoading = false
                }
            }
        }

        private class ExternalProfileSnapshot(
            val savedAtMs: Long,
            val provider: String,
            val user: User,
            val spotifyArtist: com.alananasss.kittytune.data.spotify.SpotifyArtist?,
            val popular: List<Track>,
            val popularReleases: List<Playlist>,
            val albums: List<Playlist>,
            val singles: List<Playlist>,
            val compilations: List<Playlist>,
            val appearsOn: List<Playlist>,
            val discoveredOn: List<Playlist>,
            val similar: List<User>,
            val socialLinks: List<ProfileSocialLink>,
            val discographyOffset: Int,
            val discographyTotalCount: Int,
            val discographyExhausted: Boolean,
        )

        private fun saveExternalSnapshot(routeKey: String) {
            val u = user ?: return
            val provider = externalProvider ?: if (isSpotifyProfile) "spotify" else return
            externalSnapshots[routeKey] = ExternalProfileSnapshot(
                savedAtMs = System.currentTimeMillis(),
                provider = provider,
                user = u,
                spotifyArtist = spotifyArtist,
                popular = popularTracks.toList(),
                popularReleases = popularReleases.toList(),
                albums = albums.toList(),
                singles = singles.toList(),
                compilations = compilations.toList(),
                appearsOn = appearsOn.toList(),
                discoveredOn = discoveredOn.toList(),
                similar = similarArtists.toList(),
                socialLinks = socialMediaLinks.toList(),
                discographyOffset = discographyOffset,
                discographyTotalCount = discographyTotalCount,
                discographyExhausted = discographyExhausted,
            )
            stableIdRoutes[u.id] = routeKey
        }

        private fun restoreExternalSnapshot(k: ExternalProfileSnapshot) {
            clearProfileLists()
            externalProvider = k.provider
            isSpotifyProfile = k.provider == "spotify"
            spotifyArtist = k.spotifyArtist
            isCurrentUser = false
            user = k.user
            popularTracks.addAll(k.popular)
            popularReleases.addAll(k.popularReleases)
            albums.addAll(k.albums)
            singles.addAll(k.singles)
            compilations.addAll(k.compilations)
            appearsOn.addAll(k.appearsOn)
            discoveredOn.addAll(k.discoveredOn)
            similarArtists.addAll(k.similar)
            socialMediaLinks.addAll(k.socialLinks)
            discographyOffset = k.discographyOffset
            discographyTotalCount = k.discographyTotalCount
            discographyExhausted = k.discographyExhausted
            isLoading = false
        }

        private class ProfileSnapshot(
            val savedAtMs: Long,
            val user: User,
            val isCurrentUser: Boolean,
            val popular: List<Track>,
            val tracks: List<Track>,
            val reposts: List<Track>,
            val repostCaptions: Map<Long, String>,
            val spotlight: List<SpotlightItem>,
            val albums: List<Playlist>,
            val playlists: List<Playlist>,
            val liked: List<Track>,
            val similar: List<User>,
            val socialLinks: List<ProfileSocialLink>,
            val supportLink: ProfileSocialLink?,
            val comments: List<Comment>,
            val commentsNext: String?,
            val stationId: Long?,
            val likesNext: String?,
            val tracksNext: String?,
        )

        private fun saveSnapshot(userId: Long) {
            val u = user ?: return
            if (u.id != userId || isExternalProfile) return
            snapshots[userId] = ProfileSnapshot(
                System.currentTimeMillis(), u, isCurrentUser, popularTracks.toList(), allTracks.toList(), repostedTracks.toList(), repostCaptions.toMap(), spotlight.toList(),
                albums.toList(), playlists.toList(), likedTracks.toList(), similarArtists.toList(),
                socialMediaLinks.toList(), supportLink, userComments.toList(),
                commentsNextUrl, artistStationId, likesNextUrl, tracksNextUrl,
            )
        }

        private fun restoreSnapshot(k: ProfileSnapshot) {
            isSpotifyProfile = false
            externalProvider = null
            spotifyArtist = null
            user = k.user
            isCurrentUser = k.isCurrentUser
            popularTracks.clear(); popularTracks.addAll(k.popular)
            allTracks.clear(); allTracks.addAll(k.tracks)
            repostedTracks.clear(); repostedTracks.addAll(k.reposts)
            repostCaptions.clear(); repostCaptions.putAll(k.repostCaptions)
            spotlight.clear(); spotlight.addAll(k.spotlight)
            albums.clear(); albums.addAll(k.albums)
            playlists.clear(); playlists.addAll(k.playlists)
            likedTracks.clear(); likedTracks.addAll(k.liked)
            similarArtists.clear(); similarArtists.addAll(k.similar)
            socialMediaLinks.clear(); socialMediaLinks.addAll(k.socialLinks)
            supportLink = k.supportLink
            userComments.clear(); userComments.addAll(k.comments)
            popularReleases.clear(); singles.clear(); compilations.clear(); appearsOn.clear(); discoveredOn.clear()
            commentsNextUrl = k.commentsNext
            artistStationId = k.stationId
            likesNextUrl = k.likesNext
            tracksNextUrl = k.tracksNext
            isLoading = false
        }

        fun loadProfile(userId: Long, forceReload: Boolean = false) {
            if (!forceReload && !isSpotifyProfile && user?.id == userId && (allTracks.isNotEmpty() || likedTracks.isNotEmpty() || popularTracks.isNotEmpty() || userComments.isNotEmpty())) {
                isLoading = false
                return
            }
            // An artist opened before is shown from memory at once, and only asked for again when the copy is a
            // minute and a half old (issue #66). It used to load from nothing every time.
            if (!forceReload) {
                val kept = snapshots[userId]
                if (kept != null && System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_TTL_MS) {
                    restoreSnapshot(kept)
                    if (System.currentTimeMillis() - kept.savedAtMs < SNAPSHOT_FRESH_MS) return
                }
            }
            viewModelScope.launch {
                isSpotifyProfile = false
                externalProvider = null
                spotifyArtist = null
                if (user?.id != userId) {
                    // Another artist's page must not stand in while this one loads.
                    user = null
                    isLoading = true
                }
                isCurrentUser = false
                try {
                    // Everything is asked for at once and shown at once (issue #66). The profile used to be
                    // published first and each section as its request came back, so the page assembled itself
                    // in front of the reader: details, then the mixes, then popular, and the latest tracks and
                    // albums seconds later, behind six pages of the track list.
                    coroutineScope {
                        val meDef = async { runCatching { api.getMePreferMobile() }.getOrNull() }
                        val mobileProfileDef = async { runCatching { api.getUserProfileMobile(userId) }.getOrNull() }
                        val mobileProfileInfoDef = async { runCatching { api.getUserProfileInfoMobile(userId) }.getOrNull() }
                        val userDef = async { fetchUser(userId) }
                        val commentsResponseDef = async { runCatching { api.getUserComments(userId, limit = 20) }.getOrNull() }
                        val albumsDef = async { api.loadReleaseAlbums(userId).orEmpty() }
                        val stationDef = async {
                            runCatching {
                                com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                    .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.artistStationUrn(userId))
                                    .playlist
                            }.getOrNull()
                        }

                        val me = meDef.await()
                        if (me?.id == userId) isCurrentUser = true

                        val mobileProfile = mobileProfileDef.await()
                        val mobileProfileInfo = mobileProfileInfoDef.await()
                        val userFetched = userDef.await()

                        val mobileUser = (mobileProfile?.user ?: mobileProfileInfo?.user)?.toDomainUser(
                            fallback = userFetched ?: if (isCurrentUser) me else null,
                            preserveEditableFieldsFromFallback = false,
                        )?.let { mapped ->
                            val fullDescription = mobileProfileInfo?.description
                            if (mapped.description.isNullOrBlank() && !fullDescription.isNullOrBlank()) {
                                mapped.copy(description = fullDescription)
                            } else {
                                mapped
                            }
                        }

                        val freshUser = when {
                            mobileUser != null -> mobileUser
                            isCurrentUser && me != null -> {
                                if (userFetched != null && me.likesCount == 0 && userFetched.likesCount > 0) userFetched else me
                            }
                            else -> userFetched
                        }
                        if (freshUser == null) {
                            coroutineContext[kotlinx.coroutines.Job]?.let { job -> job.children.forEach { it.cancel() } }
                            loadUnknownProfile(userId, forceReload)
                            return@coroutineScope
                        }

                        val mobilePopular = mobileProfile?.topTracks?.collection.orEmpty().mapNotNull { it.track?.toDomainTrack() }
                        val mobileTracks = mobileProfile?.tracks?.collection.orEmpty().mapNotNull { it.track?.toDomainTrack() }
                        val mobileTracksNext = mobileProfile?.tracks?.nextUrl
                        val mobileRepostsPairs = mobileProfile?.reposts?.collection.orEmpty().mapNotNull { item ->
                            val track = mobilePlayableTrackOf(item) ?: return@mapNotNull null
                            track to item.caption?.trim()?.takeIf(String::isNotEmpty)
                        }
                        val mobilePlaylists = mobileProfile?.playlists?.collection.orEmpty().mapNotNull { it.playlist?.toDomainPlaylist() }
                        val mobileLikes = mobileProfile?.likes?.collection.orEmpty().mapNotNull(::mobilePlayableTrackOf)
                        val mobileLikesNext = mobileProfile?.likes?.nextUrl

                        val popDef = async {
                            if (mobilePopular.isNotEmpty()) mobilePopular
                            else runCatching {
                                api.getUserTopTracksMobile(userId).collection.mapNotNull(::mobilePlayableTrackOf)
                            }.getOrDefault(emptyList()).ifEmpty {
                                runCatching { api.getUserTopTracks(userId).collection.filterNotNull() }.getOrDefault(emptyList())
                            }
                        }
                        val tracksDef = async {
                            if (mobileTracks.isNotEmpty()) mobileTracks to mobileTracksNext
                            else fetchUserTracksFirstPage(userId)
                        }
                        val repostsDef = async {
                            if (mobileRepostsPairs.isNotEmpty()) {
                                mobileRepostsPairs
                            } else {
                                val directMobile = runCatching {
                                    api.getUserRepostsMobile(userId, limit = 50).collection.mapNotNull { item ->
                                        val track = mobilePlayableTrackOf(item) ?: return@mapNotNull null
                                        track to item.caption?.trim()?.takeIf(String::isNotEmpty)
                                    }
                                }.getOrDefault(emptyList())
                                if (directMobile.isNotEmpty()) {
                                    directMobile
                                } else {
                                    runCatching {
                                        api.getUserReposts(userId, limit = 50).collection
                                            .filter { it.type == "track-repost" && it.track != null }
                                            .mapNotNull { item ->
                                                val millis = item.createdAt?.let(::parseSoundCloudTime)
                                                item.track?.copy(likedAt = millis ?: item.track.likedAt, createdAt = item.createdAt ?: item.track.createdAt)
                                                    ?.let { it to item.caption?.trim()?.takeIf(String::isNotEmpty) }
                                            }
                                    }.getOrDefault(emptyList())
                                }
                            }
                        }
                        val playDef = async {
                            val base = if (mobilePlaylists.isNotEmpty()) mobilePlaylists
                            else runCatching {
                                api.getUserPlaylistsMobile(userId, limit = 50).collection.mapNotNull { it.playlist?.toDomainPlaylist() }
                            }.getOrDefault(emptyList())
                            if (isCurrentUser) {
                                val own = runCatching {
                                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                        .fetchMyPlaylistsAndReposts(api)
                                        .created
                                        .map { it.playlist }
                                }.getOrDefault(emptyList())
                                (own + base).distinctBy { it.id }
                            } else {
                                base
                            }
                        }
                        val likesDef = async {
                            if (mobileLikes.isNotEmpty()) mobileLikes to mobileLikesNext
                            else fetchUserLikesFirstPage(userId)
                        }

                        val station = stationDef.await()
                        val popular = popDef.await()
                        val (firstTracks, moreTracksUrl) = tracksDef.await()
                        tracksNextUrl = moreTracksUrl
                        val repostsWithCaptions = repostsDef.await()
                        val reposts = repostsWithCaptions.map { it.first }
                        val mobileAlbumsFallback = mobileProfile?.albums?.collection.orEmpty().mapNotNull { it.playlist?.toDomainPlaylist() }
                        val fetchedAlbums = albumsDef.await().ifEmpty { mobileAlbumsFallback }
                        val fetchedPlaylists = playDef.await()
                        val (firstLikes, moreLikesUrl) = likesDef.await()
                        likesNextUrl = moreLikesUrl
                        val commentsRes = commentsResponseDef.await()
                        val fetchedSocialLinks = mobileProfileInfo?.socialMediaLinks?.collection.orEmpty()
                            .mapNotNull { it.toDomain() }
                        val fetchedSupportLink = mobileProfile?.supportLink?.toDomain()

                        // One frame: no suspension between these, so the page appears whole.
                        if (station != null) artistStationId = station.id
                        user = freshUser
                        popularTracks.clear(); popularTracks.addAll(popular)
                        allTracks.clear(); allTracks.addAll(firstTracks)
                        repostedTracks.clear(); repostedTracks.addAll(reposts)
                        spotlight.clear(); spotlight.addAll(mobileProfile?.spotlight?.collection.orEmpty().spotlightItems())
                        repostCaptions.clear()
                        repostsWithCaptions.forEach { (track, caption) -> if (caption != null) repostCaptions[track.id] = caption }
                        // STRICT SEPARATION LOGIC: albums only where isAlbum is true, playlists everything else.
                        albums.clear(); albums.addAll(fetchedAlbums.filter { it.isRealAlbum }.map { it.forProfile() })
                        playlists.clear(); playlists.addAll(fetchedPlaylists.filter { !it.isRealAlbum })
                        // Drop any Spotify catalog leftovers from a previously viewed artist
                        popularReleases.clear()
                        singles.clear()
                        compilations.clear()
                        appearsOn.clear()
                        discoveredOn.clear()
                        likedTracks.clear(); likedTracks.addAll(firstLikes)
                        similarArtists.clear()
                        socialMediaLinks.clear(); socialMediaLinks.addAll(fetchedSocialLinks)
                        supportLink = fetchedSupportLink
                        userComments.clear()
                        if (commentsRes != null) {
                            userComments.addAll(commentsRes.collection.filter { it.track != null })
                            commentsNextUrl = commentsRes.next_href
                        }
                        isLoading = false
                        reposts.forEach { track -> com.alananasss.kittytune.data.RepostRepository.syncLocalState(track.id, true) }

                        // The rest fills in under a page that is already there: older tracks and likes further
                        // down their tabs, and artists like this one at the bottom.
                        launch { appendUserTracks(moreTracksUrl) }
                        launch { appendUserLikes(moreLikesUrl) }
                        launch { similarArtists.addAll(fetchSimilarArtists(userId, station)) }
                    }
                    saveSnapshot(userId)
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isLoading = false
                }
            }
        }
    
        fun loadMoreUserComments() {
            if (isCommentsLoadingMore || commentsNextUrl == null) return
    
            viewModelScope.launch {
                isCommentsLoadingMore = true
                try {
                    val response = api.getUserCommentsNextPage(commentsNextUrl!!)
                    val validComments = response.collection.filter { it.track != null }
    
                    userComments.addAll(validComments)
    
                    commentsNextUrl = response.next_href
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isCommentsLoadingMore = false
                }
            }
        }
    
        var onUserUpdated: ((User) -> Unit)? = null

        fun updateProfile(
            username: String,
            bio: String,
            city: String,
            countryCode: String?
        ) {
            saveProfileChanges(
                username = username,
                bio = bio,
                city = city,
                countryCode = countryCode,
            )
        }

        /**
         * Official SoundCloud mobile profile save flow (`UserInfoUpdater` in the Android APK):
         * 1. Upload or delete avatar (`POST`/`DELETE https://api-mobile.soundcloud.com/you/profile/avatar`)
         * 2. Upload or delete header (`POST`/`DELETE https://api-mobile.soundcloud.com/you/profile/header_image`)
         * 3. Update text metadata (`PUT https://api-mobile.soundcloud.com/you/profile`)
         * 4. Refresh current user (`GET https://api-mobile.soundcloud.com/me`)
         */
        fun saveProfileChanges(
            username: String,
            bio: String,
            city: String,
            countryCode: String?,
            newAvatarBitmap: org.jetbrains.skia.Image? = null,
            deleteAvatar: Boolean = false,
            newBannerBitmap: org.jetbrains.skia.Image? = null,
            deleteBanner: Boolean = false,
            onSuccess: () -> Unit = {},
            onError: (String) -> Unit = {},
        ) {
            val oldUser = user ?: return
            val cleanUsername = username.trim().take(EditProfileLimits.USERNAME_MAX_LENGTH)
            if (cleanUsername.isEmpty()) {
                val msg = str("profile_error_empty_name")
                Toaster.show(msg)
                onError(msg)
                return
            }
            val cleanCity = city.trim().take(EditProfileLimits.CITY_MAX_LENGTH)
            val cleanBio = bio.take(EditProfileLimits.BIO_MAX_LENGTH)
            val cleanCountryCode = countryCode?.trim()?.uppercase(java.util.Locale.US)?.takeIf { it.length == 2 }

            viewModelScope.launch {
                isSavingProfile = true
                try {
                    withContext(Dispatchers.IO) {
                        when {
                            deleteAvatar -> {
                                val res = api.deleteAvatar()
                                if (!res.isSuccessful) throw Exception("Avatar delete failed: ${res.code()}")
                            }
                            newAvatarBitmap != null -> {
                                val base64String = base64(jpegBytes(newAvatarBitmap, 0.80f))
                                val res = api.updateAvatar(AvatarUpdateRequest(imageData = base64String))
                                if (!res.isSuccessful) throw Exception("Avatar upload failed: ${res.code()}")
                            }
                        }

                        when {
                            deleteBanner -> {
                                val res = api.deleteBanner()
                                if (!res.isSuccessful) throw Exception("Banner delete failed: ${res.code()}")
                            }
                            newBannerBitmap != null -> {
                                val base64String = base64(jpegBytes(newBannerBitmap, 0.80f))
                                val res = api.updateBanner(BannerUploadRequest(imageData = base64String))
                                if (!res.isSuccessful) throw Exception("Banner upload failed: ${res.code()}")
                            }
                        }

                        val request = MobileUpdateProfileRequest(
                            username = cleanUsername,
                            city = cleanCity,
                            description = cleanBio,
                            countryCode = cleanCountryCode,
                        )
                        val updatedMobile = api.updateProfileMobile(request)
                        val updatedDomain = updatedMobile.toDomainUser(
                            fallback = oldUser,
                            preserveEditableFieldsFromFallback = false,
                        )
                        val refreshedMe = if (newAvatarBitmap != null || deleteAvatar || newBannerBitmap != null || deleteBanner) {
                            runCatching {
                                api.getMePreferMobile(
                                    fallback = updatedDomain,
                                    preserveEditableFieldsFromFallback = false,
                                )
                            }.getOrDefault(updatedDomain)
                        } else {
                            updatedDomain
                        }

                        withContext(Dispatchers.Main) {
                            user = refreshedMe
                            saveSnapshot(refreshedMe.id)
                            onUserUpdated?.invoke(refreshedMe)
                        }
                    }

                    Toaster.show(str("profile_update_success"))
                    onSuccess()
                } catch (e: Exception) {
                    e.printStackTrace()
                    user = oldUser
                    val err = str("profile_update_error", e.message ?: "")
                    Toaster.show(err)
                    onError(err)
                } finally {
                    isSavingProfile = false
                }
            }
        }
    
        private fun jpegBytes(image: org.jetbrains.skia.Image, quality: Float): ByteArray =
            // Over black, as before: JPEG has no transparency.
            com.alananasss.kittytune.core.image.SkiaImages.encode(
                image, com.alananasss.kittytune.core.image.SkiaImages.Format.JPEG, (quality * 100).toInt(), 0xFF000000.toInt(),
            )

        private fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        fun updateAvatarFromBitmap(bitmap: org.jetbrains.skia.Image) {
            viewModelScope.launch {
                isLoading = true
                try {
                    val base64String = base64(jpegBytes(bitmap, 0.80f))
                    val request = AvatarUpdateRequest(imageData = base64String)
                    val response = api.updateAvatar(request)
                    if (!response.isSuccessful) {
                        throw Exception("Upload failed: ${response.code()}")
                    }
                    val freshMe = api.getMePreferMobile(fallback = user)
                    user = freshMe
                    saveSnapshot(freshMe.id)
                    onUserUpdated?.invoke(freshMe)
                    Toaster.show(str("profile_update_success"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toaster.show(str("profile_update_error", e.message ?: ""))
                } finally {
                    isLoading = false
                }
            }
        }

        fun updateBannerFromBitmap(bitmap: org.jetbrains.skia.Image) {
            viewModelScope.launch {
                isLoading = true
                try {
                    val base64String = base64(jpegBytes(bitmap, 0.80f))
                    val request = BannerUploadRequest(imageData = base64String)
                    val response = api.updateBanner(request)
                    if (!response.isSuccessful) {
                        throw Exception("Upload failed: ${response.code()}")
                    }
                    val freshMe = api.getMePreferMobile(fallback = user)
                    user = freshMe
                    saveSnapshot(freshMe.id)
                    onUserUpdated?.invoke(freshMe)
                    Toaster.show(str("profile_update_success"))
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toaster.show(str("profile_update_error", e.message ?: ""))
                } finally {
                    isLoading = false
                }
            }
        }

        /**
         * Desktop replacement for the Android photo-picker + crop dialog:
         * opens a native file chooser (Swing, off the compose thread), loads the
         * image and feeds it into the existing upload path.
         */
        fun pickLocalImage(onPicked: (org.jetbrains.skia.Image) -> Unit) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    // The system's own dialog (Windows 11 style on Windows), not the Swing one with the Java icon.
                    val file = com.alananasss.kittytune.core.NativeFileDialog.openFile(
                        str("profile_edit"),
                        com.alananasss.kittytune.core.NativeFileDialog.FileType("Images", listOf("jpg", "jpeg", "png", "webp", "bmp")),
                    ) ?: return@launch
                    val image = com.alananasss.kittytune.core.image.SkiaImages.decode(file) ?: run {
                        Toaster.show(str("profile_update_error", file.name))
                        return@launch
                    }
                    withContext(Dispatchers.Main) { onPicked(image) }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        var avatarToCrop by mutableStateOf<org.jetbrains.skia.Image?>(null)
        var bannerToCrop by mutableStateOf<org.jetbrains.skia.Image?>(null)

        fun pickAndUploadAvatar() = pickLocalImage { avatarToCrop = it }

        fun pickAndUploadBanner() = pickLocalImage { bannerToCrop = it }

        fun deleteAvatar() {
            viewModelScope.launch {
                isLoading = true
                try {
                    val response = api.deleteAvatar()
                    if (response.isSuccessful) {
                        val freshMe = api.getMePreferMobile(fallback = user)
                        user = freshMe
                        saveSnapshot(freshMe.id)
                        onUserUpdated?.invoke(freshMe)
                        Toaster.show(str("profile_avatar_deleted"))
                    } else {
                        Toaster.show(str("error_generic"))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toaster.show(str("profile_update_error", e.message ?: ""))
                } finally {
                    isLoading = false
                }
            }
        }

        fun deleteBanner() {
            viewModelScope.launch {
                isLoading = true
                try {
                    val response = api.deleteBanner()
                    if (response.isSuccessful) {
                        val freshMe = api.getMePreferMobile(fallback = user)
                        user = freshMe
                        saveSnapshot(freshMe.id)
                        onUserUpdated?.invoke(freshMe)
                        Toaster.show(str("profile_banner_deleted"))
                    } else {
                        Toaster.show(str("error_generic"))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toaster.show(str("error_generic"))
                } finally {
                    isLoading = false
                }
            }
        }

        private suspend fun fetchUser(userId: Long): User? {
            // Run GraphQL and REST in parallel; cap GraphQL at 1.5 s so a 504/timeout
            // (graph.soundcloud.com regularly returns 504 after 10 s) never blocks the load.
            return kotlinx.coroutines.coroutineScope {
                val graphQlDef = async {
                    kotlinx.coroutines.withTimeoutOrNull(1500L) {
                        try {
                            val req = GraphQlRequest(
                                operationName = "UserProfile",
                                query = """
                                    query UserProfile(${'$'}urn: ID!) {
                                      user(urn: ${'$'}urn) {
                                        urn
                                        username
                                        avatarUrl
                                        city
                                        countryCode
                                        followersCount
                                        followingsCount
                                        tracksCount
                                        description
                                        permalinkUrl
                                        permalink
                                        verified
                                      }
                                    }
                                """.trimIndent(),
                                variables = mapOf("urn" to "soundcloud:users:$userId")
                            )
                            api.getUserProfileGraphQL(req).data?.user?.copy(id = userId)
                        } catch (_: Exception) { null }
                    }
                }
                val restDef = async {
                    try { api.getUser(userId) } catch (_: Exception) { null }
                }

                // REST API has publicFavoritesCount and playlistCount (which GraphQL query omits).
                // Prefer REST result, fall back to GraphQL if REST fails.
                val restUser = restDef.await()
                val graphUser = if (graphQlDef.isCompleted) graphQlDef.await() else null
                restUser ?: graphUser
            }
        }
    
        fun onTabSelected(tab: ProfileTab) { selectedTab = tab }
    }
