package com.alananasss.kittytune.core

import com.alananasss.kittytune.ui.common.appPainterResource

/**
 * The class loader that sees the app's resources, for threads that have none.
 *
 * In the native build on macOS, threads can reach Java code with no context class loader: the thread that runs
 * `main()`, every thread created from it, and Cocoa's main thread, which calls into the program from native code
 * to deliver window events (and with them every composition and frame). Anything that reads
 * `Thread.currentThread().contextClassLoader` without a fallback crashes there; Compose's
 * `painterResource("…")` did, at launch, which is why the app uses [appPainterResource] instead.
 */
object AppClassLoader {

    val loader: ClassLoader =
        AppClassLoader::class.java.classLoader ?: ClassLoader.getSystemClassLoader()

    /** Gives the current thread [loader] as its context class loader if it has none. Cheap; call freely. */
    fun ensureOnCurrentThread() {
        val thread = Thread.currentThread()
        if (thread.contextClassLoader == null) {
            runCatching { thread.contextClassLoader = loader }
        }
    }

    /** The current thread's context class loader, or [loader] when it has none. */
    fun current(): ClassLoader = Thread.currentThread().contextClassLoader ?: loader
}
