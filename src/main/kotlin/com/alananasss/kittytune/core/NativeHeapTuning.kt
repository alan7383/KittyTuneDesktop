package com.alananasss.kittytune.core

/**
 * Narrows the native image's young generation once start-up is over.
 *
 * The Serial collector of the native image sizes its young generation for throughput, and with it the eden it
 * cycles through: every page of that eden ends up resident, about 55 MB more than the app needs once it sits on a
 * screen (measured, home page: ~190 MB in Task Manager with the default, ~134 MB with a 32 MB young generation).
 * A small young generation from the first instruction cost ~80 ms before the window showed, because start-up
 * allocates heavily and collected several hundred times; so start-up keeps the default, and the limit is lowered
 * once the window has been up for a while, followed by a full collection that hands the excess back.
 *
 * `KITTYTUNE_YOUNG_MB` overrides the size (0 leaves the default), for measuring.
 */
object NativeHeapTuning {
    private const val DEFAULT_YOUNG_MB = 32L
    private const val AFTER_STARTUP_MS = 20_000L

    @Volatile
    private var scheduled = false

    fun narrowAfterStartup() {
        if (!NativeImageFlag.ACTIVE || scheduled) return
        scheduled = true
        val mb = System.getenv("KITTYTUNE_YOUNG_MB")?.toLongOrNull() ?: DEFAULT_YOUNG_MB
        if (mb <= 0) return
        Thread({
            runCatching { Thread.sleep(AFTER_STARTUP_MS) }
            runCatching {
                org.graalvm.nativeimage.RuntimeOptions.set("MaxNewSize", mb * 1024 * 1024)
                System.gc()
            }.onFailure { println("NativeHeapTuning: ${it.message}") }
        }, "heap-tuning").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }
}
