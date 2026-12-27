package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Lets a closed window be freed.
 *
 * Compose's RectManager means "never" by a delay of 146 years, and does not cancel it when its window goes. The task
 * waited in this queue with the whole window behind it (scene, GPU context, home page): about 13 MB more each time
 * the app was closed to the tray and opened again. What cannot come due keeps its place but holds nothing.
 */
@TargetClass(className = "dev.nucleusframework.window.tao.dispatch.DelayScheduler")
final class Target_dev_nucleusframework_window_tao_dispatch_DelayScheduler {

    @Alias
    private static ScheduledThreadPoolExecutor executor;

    @Substitute
    public ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit) {
        return executor.schedule(NeverDue.isNever(delay, unit) ? NeverDue.NOTHING : task, delay, unit);
    }
}
