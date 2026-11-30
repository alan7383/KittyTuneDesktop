@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)

package org.jetbrains.skiko

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Replaces Skiko's own `SwingDispatcher` (same name, so it is the one loaded: the app's classes come first on
 * the classpath and in the native image).
 *
 * Compose Desktop schedules some of its internal work (`postDelayed`, behind `RectManager`'s debounced layout
 * callbacks) on Skiko's `MainUIDispatcher`, which on the JVM is hard-wired to Swing: the first call started the
 * whole AWT toolkit — the `AWT-Windows` thread and its hidden window, the event dispatch thread, Swing's timer
 * thread — in an app that has no AWT window at all. Here the windows run on Tao's event loop, which is
 * `Dispatchers.Main` (Nucleus registers it), and that is also the thread Compose's layout runs on: work posted
 * here now lands on the right thread instead of racing it from the AWT one.
 */
internal object SwingDispatcher : CoroutineDispatcher(), Delay {
    private val main: CoroutineDispatcher get() = Dispatchers.Main

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = main.isDispatchNeeded(context)

    override fun dispatch(context: CoroutineContext, block: Runnable) = main.dispatch(context, block)

    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) =
        (main as Delay).scheduleResumeAfterDelay(timeMillis, continuation)

    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle =
        (main as Delay).invokeOnTimeout(timeMillis, block, context)

    override fun toString(): String = "SwingDispatcher[Tao]"
}
