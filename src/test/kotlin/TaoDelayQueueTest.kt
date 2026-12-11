import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.jetbrains.skiko.MainUIDispatcher
import java.util.concurrent.ScheduledThreadPoolExecutor
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Long sessions once ran out of memory: our [org.jetbrains.skiko.SwingDispatcher] sends Compose's `postDelayed` to
 * `Dispatchers.Main`, RectManager re-arms and cancels a never-reached deadline on every layout pass, and Nucleus kept
 * each cancelled task until its deadline (3.27 million of them, 224 MB). Nucleus 3.0.5 drops them at once; this
 * fails if a later version, or our dispatcher, brings the pile back.
 */
class TaoDelayQueueTest {
    @Test
    fun `a cancelled never-reached delay leaves Nucleus's queue at once`() {
        val scheduler = Class.forName("dev.nucleusframework.window.tao.dispatch.DelayScheduler")
        val executor = scheduler.getDeclaredField("executor").apply { isAccessible = true }.get(null)
            as ScheduledThreadPoolExecutor
        val scheduledBefore = executor.taskCount
        val worker = Thread {
            runBlocking {
                withContext(MainUIDispatcher) {
                    repeat(TIMEOUTS) { withTimeout(UNREACHABLE_DEADLINE_MS) { } }
                }
            }
        }.apply { isDaemon = true; start() }
        worker.join(30_000)
        assertTrue(!worker.isAlive, "the timeouts did not finish")
        // Other tests of this JVM may leave a few live delays; a leak leaves thousands.
        assertTrue(executor.queue.size < 100, "${executor.queue.size} tasks still queued (scheduled before: $scheduledBefore)")
    }

    private companion object {
        const val TIMEOUTS = 10_000

        /** RectManagerEdtGuard's pinned deadline in Nucleus. */
        const val UNREACHABLE_DEADLINE_MS = Long.MAX_VALUE / 1024
    }
}
