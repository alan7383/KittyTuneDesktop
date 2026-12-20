package com.alananasss.kittytune.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.alananasss.kittytune.core.AndroidViewModel
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.spotify.SpotifyRepository
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.track.TrackDetailOrder
import com.alananasss.kittytune.ui.track.TrackDetailViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class PlaylistInfoViewModel(application: Application) : AndroidViewModel(application) {
    private val api = RetrofitClient.create()

    var isLoading by mutableStateOf(true)
    var playlistDetails by mutableStateOf<Playlist?>(null)

    private val likersArrived = mutableListOf<User>()
    private val repostersArrived = mutableListOf<User>()
    val likers = mutableStateListOf<User>()
    val reposters = mutableStateListOf<User>()

    private var likersNextUrl: String? = null
    private var repostersNextUrl: String? = null

    var isLikersLoadingMore by mutableStateOf(false)
    var isRepostersLoadingMore by mutableStateOf(false)

    var isUsersSortedByFollowers by mutableStateOf(true)
        private set
    var isUsersSortLoading by mutableStateOf(false)
        private set
    var usersSortStartedAtMs by mutableStateOf<Long?>(null)
        private set
    var usersSortScannedCount by mutableStateOf(0)
        private set

    private var currentPlaylistIdStr: String = ""
    private var loadJob: Job? = null
    private var prefetchJob: Job? = null

    fun loadPlaylistDetails(playlistIdStr: String) {
        val isSpotify = playlistIdStr.startsWith("spotify:playlist:") ||
            playlistIdStr.startsWith("spotify:album:") ||
            playlistIdStr.startsWith("spotify_playlist:") ||
            playlistIdStr.startsWith("spotify_album:")

        val isSystemPlaylist = playlistIdStr.startsWith("system_playlist:")
        val systemPlaylistUrn = playlistIdStr.removePrefix("system_playlist:")
        val playlistId = playlistIdStr.toLongOrNull() ?: 0L

        if (!isSpotify && !isSystemPlaylist && playlistId <= 0) {
            isLoading = false
            return
        }
        if (currentPlaylistIdStr == playlistIdStr && (likers.isNotEmpty() || reposters.isNotEmpty()) && playlistDetails != null) {
            isLoading = false
            return
        }

        loadJob?.cancel()
        prefetchJob?.cancel()
        isUsersSortLoading = false
        usersSortStartedAtMs = null
        usersSortScannedCount = 0
        currentPlaylistIdStr = playlistIdStr

        loadJob = viewModelScope.launch {
            isLoading = true
            likersArrived.clear(); likers.clear(); likersNextUrl = null
            repostersArrived.clear(); reposters.clear(); repostersNextUrl = null
            playlistDetails = null

            if (isSpotify) {
                try {
                    val cleanId = playlistIdStr
                        .removePrefix("spotify:playlist:")
                        .removePrefix("spotify:album:")
                        .removePrefix("spotify_playlist:")
                        .removePrefix("spotify_album:")
                    val isAlbum = playlistIdStr.contains("album")
                    playlistDetails = if (isAlbum) {
                        SpotifyRepository.getAlbum(cleanId)?.toPlaylist()
                    } else {
                        SpotifyRepository.getPlaylist(cleanId)?.toPlaylist()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isLoading = false
                }
                return@launch
            }

            try {
                coroutineScope {
                    val playlistDef = async {
                        try {
                            if (isSystemPlaylist) {
                                val decodedUrn = runCatching { java.net.URLDecoder.decode(systemPlaylistUrn, "UTF-8") }.getOrDefault(systemPlaylistUrn)
                                if (decodedUrn.startsWith("http") || decodedUrn.contains("soundcloud.com") || decodedUrn.contains("discover/sets")) {
                                    val fullUrl = if (decodedUrn.startsWith("http")) decodedUrn else "https://soundcloud.com/${decodedUrn.removePrefix("/")}"
                                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.resolvePlaylist(api, fullUrl)
                                } else {
                                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.fetchPlaylistResult(api, decodedUrn).playlist.let { com.alananasss.kittytune.data.DownloadManager.joinPlaylistParts(it) }
                                }
                            } else {
                                com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                    .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.playlistUrnForId(playlistId))
                                    .playlist.let { com.alananasss.kittytune.data.DownloadManager.joinPlaylistParts(it) }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val likersResponseDef = async {
                        if (isSystemPlaylist) null
                        else try {
                            api.getPlaylistLikers(playlistId, limit = TrackDetailViewModel.USERS_PAGE)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val repostersResponseDef = async {
                        if (isSystemPlaylist) null
                        else try {
                            api.getPlaylistReposters(playlistId, limit = TrackDetailViewModel.USERS_PAGE)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }

                    playlistDetails = playlistDef.await()
                    likersResponseDef.await()?.let {
                        likersArrived.addAll(it.collection)
                        likersNextUrl = TrackDetailViewModel.upgradeLimitTo200(it.next_href)
                    }
                    repostersResponseDef.await()?.let {
                        repostersArrived.addAll(it.collection)
                        repostersNextUrl = TrackDetailViewModel.upgradeLimitTo200(it.next_href)
                    }
                }
                showUsers()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isLoading = false
            }

            if (isUsersSortedByFollowers && (likersNextUrl != null || repostersNextUrl != null)) {
                prefetchUsers(playlistIdStr)
            }
        }
    }

    private fun showUsers() {
        val uniqueLikers = likersArrived.distinctBy { it.id }
        val uniqueReposters = repostersArrived.distinctBy { it.id }
        likers.clear(); likers.addAll(TrackDetailOrder.users(uniqueLikers, isUsersSortedByFollowers))
        reposters.clear(); reposters.addAll(TrackDetailOrder.users(uniqueReposters, isUsersSortedByFollowers))
    }

    fun setUsersSortByFollowers(byFollowers: Boolean) {
        if (isUsersSortedByFollowers == byFollowers) return
        isUsersSortedByFollowers = byFollowers
        if (!byFollowers) {
            prefetchJob?.cancel()
            isUsersSortLoading = false
            usersSortStartedAtMs = null
        }
        showUsers()
        if (byFollowers && (likersNextUrl != null || repostersNextUrl != null)) {
            prefetchUsers(currentPlaylistIdStr)
        }
    }

    fun toggleUsersSort() = setUsersSortByFollowers(!isUsersSortedByFollowers)

    private fun prefetchUsers(targetIdStr: String) {
        if (likersNextUrl == null && repostersNextUrl == null) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            isUsersSortLoading = true
            usersSortStartedAtMs = System.currentTimeMillis()
            usersSortScannedCount = likersArrived.size + repostersArrived.size
            try {
                var pagesFetched = 0
                while (pagesFetched < TrackDetailViewModel.PREFETCH_PAGES) {
                    val nextLikers = likersNextUrl
                    val nextReposters = repostersNextUrl
                    if (nextLikers == null && nextReposters == null) break

                    if (nextLikers != null) {
                        try {
                            val page = api.getLikersNextPage(TrackDetailViewModel.upgradeLimitTo200(nextLikers)!!)
                            likersArrived.addAll(page.collection)
                            likersNextUrl = TrackDetailViewModel.upgradeLimitTo200(page.next_href)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            likersNextUrl = null
                        }
                    }
                    if (nextReposters != null) {
                        try {
                            val page = api.getRepostersNextPage(TrackDetailViewModel.upgradeLimitTo200(nextReposters)!!)
                            repostersArrived.addAll(page.collection)
                            repostersNextUrl = TrackDetailViewModel.upgradeLimitTo200(page.next_href)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            repostersNextUrl = null
                        }
                    }
                    pagesFetched++
                    usersSortScannedCount = likersArrived.size + repostersArrived.size
                    if (targetIdStr == currentPlaylistIdStr) {
                        showUsers()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isUsersSortLoading = false
                usersSortStartedAtMs = null
                if (targetIdStr == currentPlaylistIdStr) {
                    showUsers()
                }
            }
        }
    }

    fun loadMoreLikers() {
        val next = likersNextUrl ?: return
        if (isLikersLoadingMore || isUsersSortLoading) return

        viewModelScope.launch {
            isLikersLoadingMore = true
            try {
                val url = TrackDetailViewModel.upgradeLimitTo200(next)!!
                val response = api.getLikersNextPage(url)
                likersArrived.addAll(response.collection)
                likersNextUrl = TrackDetailViewModel.upgradeLimitTo200(response.next_href)
                showUsers()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isLikersLoadingMore = false
            }
        }
    }

    fun loadMoreReposters() {
        val next = repostersNextUrl ?: return
        if (isRepostersLoadingMore || isUsersSortLoading) return

        viewModelScope.launch {
            isRepostersLoadingMore = true
            try {
                val url = TrackDetailViewModel.upgradeLimitTo200(next)!!
                val response = api.getRepostersNextPage(url)
                repostersArrived.addAll(response.collection)
                repostersNextUrl = TrackDetailViewModel.upgradeLimitTo200(response.next_href)
                showUsers()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isRepostersLoadingMore = false
            }
        }
    }
}
