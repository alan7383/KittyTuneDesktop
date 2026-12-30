package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.network.RelatedLikersGraphQl
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Social proof for track rows: which of the people you follow have liked a given track (issue #33).
 *
 * Ported from the Android app, and batched for the same reason. A scrolling list asks about every
 * row it draws, so the ids are collected for 60 ms and sent as one request for up to fifty tracks
 * instead of one request per row. Ids are remembered once asked — including when the answer was
 * "nobody" — so scrolling back over a row costs nothing.
 */
object SocialProofRepository {

    private const val BATCH_DEBOUNCE_MS = 60L
    private const val MAX_BATCH_SIZE = 50

    /**
     * How many tracks' likers to keep (issue #33).
     *
     * One entry is a handful of users, so this is small in bytes — but it was keyed by track and
     * never emptied, which over a long session with a lot of scrolling is one entry per track ever
     * seen. Well past what any screen shows at once, and the ones evicted are the ones nobody has
     * looked at in the longest time.
     */
    private const val MAX_CACHED_TRACKS = 600

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * The likers themselves, bounded. The flow still publishes a plain map so nothing downstream has
     * to know about the eviction; it is republished from the cache after every change.
     */
    private val likers = com.alananasss.kittytune.core.BoundedCache<Long, List<User>>(MAX_CACHED_TRACKS)

    private val _socialLikersMap = MutableStateFlow<Map<Long, List<User>>>(emptyMap())
    val socialLikersMap: StateFlow<Map<Long, List<User>>> = _socialLikersMap.asStateFlow()

    /**
     * Asked about already, answered or not: the guard against re-requesting on every scroll. Bounded
     * to the same size as the answers, so forgetting a key and forgetting its answer coincide.
     */
    private val requestedTrackIds = com.alananasss.kittytune.core.BoundedSet<Long>(MAX_CACHED_TRACKS)
    private val pendingBatchIds = ConcurrentHashMap.newKeySet<Long>()
    private var batchJob: Job? = null

    /** Own urn, so the listener is not shown as social proof of their own taste. */
    private var myUrn: String? = null

    private val api: SoundCloudApi by lazy { RetrofitClient.create() }

    @Synchronized
    fun clear() {
        myUrn = null
        likers.clear()
        _socialLikersMap.value = emptyMap()
        requestedTrackIds.clear()
        pendingBatchIds.clear()
        val oldJob = batchJob
        batchJob = null
        oldJob?.cancel()
    }

    @Synchronized
    fun getLikersForTrack(trackId: Long): List<User>? = likers[trackId]

    /** Records likers resolved elsewhere (the player sheet), so a row does not ask again. */
    @Synchronized
    fun putLikersForTrack(trackId: Long, users: List<User>) {
        if (trackId <= 0) return
        requestedTrackIds.add(trackId)
        likers[trackId] = users
        publish()
    }

    /** Mirrors the cache into the flow the rows collect. */
    private fun publish() {
        _socialLikersMap.value = likers.snapshot()
    }

    @Synchronized
    fun requestSocialProof(trackId: Long) {
        if (trackId <= 0 || trackId in requestedTrackIds) return
        requestSocialProof(listOf(trackId))
    }

    @Synchronized
    fun requestSocialProof(trackIds: List<Long>) {
        for (id in trackIds) {
            if (id > 0 && requestedTrackIds.add(id)) pendingBatchIds.add(id)
        }
        scheduleBatchFetch()
    }

    // One owner drains the queue. Arrivals during HTTP must not cancel an in-flight batch.
    private fun scheduleBatchFetch() {
        if (batchJob != null || pendingBatchIds.isEmpty()) return
        val owner = scope.launch(start = CoroutineStart.LAZY) {
            delay(BATCH_DEBOUNCE_MS)
            while (isActive) {
                val ids = synchronized(this@SocialProofRepository) {
                    if (batchJob !== coroutineContext[Job]) return@launch
                    pendingBatchIds.take(MAX_BATCH_SIZE).also { pendingBatchIds.removeAll(it) }
                }
                if (ids.isEmpty()) return@launch
                processBatch(ids)
            }
        }
        batchJob = owner
        owner.invokeOnCompletion {
            synchronized(this) {
                if (batchJob === owner) {
                    batchJob = null
                    scheduleBatchFetch()
                }
            }
        }
        owner.start()
    }

    private suspend fun processBatch(idsToFetch: List<Long>) {
        val owner = currentCoroutineContext()[Job]
        try {
            if (myUrn == null) {
                val myId = runCatching { api.getMePreferMobile().id }.getOrDefault(0L)
                synchronized(this) {
                    if (batchJob !== owner) return
                    myUrn = if (myId > 0) "soundcloud:users:$myId" else ""
                }
            }

            val response = api.getRelatedLikersGraphQL(
                RelatedLikersGraphQl.request(idsToFetch.map { "soundcloud:tracks:$it" })
            )
            val tracks = response.data?.allTracks
            if (tracks == null) {
                // A failed batch has to be forgotten, or those rows would stay silent for the rest
                // of the session even once the network came back.
                synchronized(this) {
                    if (batchJob === owner) idsToFetch.forEach { requestedTrackIds.remove(it) }
                }
                return
            }

            val selfUrn = myUrn
            val resolved = mutableMapOf<Long, List<User>>()
            for (node in tracks) {
                val trackId = node.urn?.substringAfterLast(':')?.toLongOrNull() ?: continue
                resolved[trackId] = node.relatedLikers?.users.orEmpty()
                    .filter { !it.urn.isNullOrEmpty() && it.urn != selfUrn }
                    .mapNotNull { apiUser ->
                        val userId = apiUser.urn?.substringAfterLast(':')?.toLongOrNull() ?: 0L
                        if (userId <= 0 || apiUser.username.isNullOrEmpty()) return@mapNotNull null
                        User(
                            id = userId,
                            username = apiUser.username,
                            avatarUrl = apiUser.avatarUrl,
                            verified = apiUser.verified ?: false,
                            urn = apiUser.urn,
                        )
                    }
            }
            // Tracks the response said nothing about have no likers among your follows; recording
            // that keeps them out of the next batch.
            idsToFetch.forEach { resolved.putIfAbsent(it, emptyList()) }
            synchronized(this) {
                if (batchJob !== owner) return
                resolved.forEach { (id, users) -> likers[id] = users }
                publish()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            synchronized(this) {
                if (batchJob === owner) idsToFetch.forEach { requestedTrackIds.remove(it) }
            }
        }
    }
}
