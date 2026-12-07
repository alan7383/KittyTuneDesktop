package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import java.util.concurrent.ScheduledThreadPoolExecutor

/**
 * Nucleus runs every `delay`/`withTimeout` of the Tao main dispatcher on one `ScheduledThreadPoolExecutor`
 * (`DelayScheduler`, thread "Nucleus-Tao-Delay") that keeps a cancelled task in its queue until the task's
 * deadline. Compose's `RectManager` (behind `onLayoutRectChanged`/`onVisibilityChanged`, used inside the
 * libraries) re-posts a callback with a never-reached deadline on every layout pass and cancels the previous
 * one, so those tasks were never dropped: ~1,000 a second, 3.2 million (224 MB) after a few hours, then
 * "Garbage-collected heap size exceeded". On Android and Swing a cancelled post is removed at once.
 *
 * Turning on the executor's remove-on-cancel policy restores that. Done by reflection until Nucleus does it
 * itself; it needs `java.util.concurrent` opened to the app (build.gradle.kts: the JVM run's jvmArgs and
 * the native image's `--add-opens`, plus native/config/static/config-nucleus for the two fields).
 */
object TaoDelaySchedulerFix {
    fun apply() {
        runCatching {
            val scheduler = Class.forName("dev.nucleusframework.window.tao.dispatch.DelayScheduler")
            val wrapped = scheduler.getDeclaredField("executor").apply { isAccessible = true }.get(null)
            val stpe = wrapped as? ScheduledThreadPoolExecutor ?: run {
                // Executors.newSingleThreadScheduledExecutor wraps it: the delegate is the field "e".
                var type: Class<*>? = wrapped.javaClass
                while (type != null && type.declaredFields.none { it.name == "e" }) type = type.superclass
                type?.getDeclaredField("e")?.apply { isAccessible = true }?.get(wrapped) as ScheduledThreadPoolExecutor
            }
            stpe.removeOnCancelPolicy = true
            stpe.purge()
        }.onFailure {
            Logger.w("TaoDelayScheduler", "Could not make cancelled delays leave the queue", it)
            System.err.println("KittyTune: Tao delay queue fix not applied: $it")
        }
    }
}
