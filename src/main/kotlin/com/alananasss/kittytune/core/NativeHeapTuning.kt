package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import org.graalvm.nativeimage.RuntimeOptions

internal object NativeHeapTuning {
    private const val MAX_HEAP_FREE = "MaxHeapFree"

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
