package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import org.graalvm.nativeimage.RuntimeOptions

internal object NativeHeapTuning {
    private const val MAX_HEAP_FREE = "MaxHeapFree"
    private const val YOUNG_PERCENT = "MaximumYoungGenerationSizePercent"

    /** The smallest the collector accepts, about 4 MB. */
    private const val AWAY_YOUNG_PERCENT = 0

    private var normalYoungPercent: Int? = null

    /**
     * Makes the young generation small while nobody looks at the app (Linux). Its size is what garbage may occupy
     * before it is collected, so playing music kept nearly all of it resident. Opening a page with so little would
     * push short-lived objects into the old generation, hence [restoreYoungGeneration].
     *
     * The collector resizes itself when this option changes. `MaxNewSize` cannot change once the app runs, and takes
     * precedence when set: the build sets the percentage instead on Linux.
     */
    @Synchronized
    fun shrinkYoungGeneration() {
        if (!NativeImageFlag.ACTIVE || !isLinuxPlatform() || normalYoungPercent != null) return
        runCatching {
            val normal = RuntimeOptions.get<Int>(YOUNG_PERCENT)
            RuntimeOptions.set(YOUNG_PERCENT, AWAY_YOUNG_PERCENT)
            normalYoungPercent = normal
            Logger.i("MemoryTrim", "Young generation: small")
        }.onFailure { Logger.w("MemoryTrim", "Could not shrink the young generation: ${it.message}") }
    }

    @Synchronized
    fun restoreYoungGeneration() {
        val normal = normalYoungPercent ?: return
        runCatching { RuntimeOptions.set(YOUNG_PERCENT, normal) }
            .onSuccess {
                normalYoungPercent = null
                Logger.i("MemoryTrim", "Young generation: normal")
            }
            .onFailure { Logger.w("MemoryTrim", "Could not restore the young generation: ${it.message}") }
    }

    /** Caps the Serial GC's free chunk reserve during one synchronous full collection. */
    @Synchronized
    fun collectIdleHeap() {
        val previousReserve = runCatching {
            if (RuntimeOptions.getDescriptor(MAX_HEAP_FREE) == null) return@runCatching null
            val previous = RuntimeOptions.get<Long>(MAX_HEAP_FREE)
            // Zero selects the automatic reserve. One byte is smaller than a heap chunk.
            RuntimeOptions.set(MAX_HEAP_FREE, 1L)
            previous
        }.onFailure { Logger.w("MemoryTrim", "Could not limit the native heap reserve: ${it.message}") }.getOrNull()

        try {
            System.gc()
        } finally {
            if (previousReserve != null) {
                runCatching { RuntimeOptions.set(MAX_HEAP_FREE, previousReserve) }
                    .onFailure { Logger.w("MemoryTrim", "Could not restore the native heap reserve: ${it.message}") }
            }
        }
    }
}
