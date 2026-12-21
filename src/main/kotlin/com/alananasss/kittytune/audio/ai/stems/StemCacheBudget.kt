package com.alananasss.kittytune.audio.ai.stems

internal const val STEM_CACHE_LIMIT_BYTES = 8L * 1024 * 1024 * 1024

/** Backpressure, not eviction: never remove existing stem mixes silently. */
internal fun canAllocateStemCache(otherTrackBytes: Long, newTrackBytes: Long, diskFreeBytes: Long): Boolean =
    otherTrackBytes in 0..STEM_CACHE_LIMIT_BYTES &&
        newTrackBytes in 1..(STEM_CACHE_LIMIT_BYTES - otherTrackBytes) &&
        newTrackBytes <= diskFreeBytes
