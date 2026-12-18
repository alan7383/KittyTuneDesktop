package com.alananasss.kittytune.data

import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val pageSlots = Semaphore(3)

internal suspend fun trackBatches(ids: Iterable<Long>, fetch: suspend (String) -> List<Track>): Map<Long, Track> {
    val result = LinkedHashMap<Long, Track>()
    for (group in ids.distinct().chunked(150)) {
        val pages = coroutineScope {
            group.chunked(50).map { page ->
                async {
                    pageSlots.withPermit {
                        try {
                            fetch(page.joinToString(",")).associateBy { it.id }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyMap()
                        }
                    }
                }
            }.awaitAll()
        }
        for ((i, id) in group.withIndex()) pages[i / 50][id]?.let { result[id] = it }
    }
    return result
}
