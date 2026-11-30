package com.alananasss.kittytune.core

/**
 * The class loader that sees the app's resources, for threads that have none.
 *
 * In the native build on macOS the thread that runs `main()` (and with it the Tao event loop that composes
 * and draws every window) has no context class loader, nor does any thread created from it. Compose's
 * `painterResource("…")` asserts it is not null, so the first icon drawn crashed the app at launch. The
 * JVM and the other systems set one, which is why it only showed there.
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
