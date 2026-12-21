import com.alananasss.kittytune.audio.automix.AutomixPlan
import com.alananasss.kittytune.ui.player.canScheduleEarlyTransition
import com.alananasss.kittytune.ui.player.matchesTracks
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScheduledTransitionsTest {
    @Test fun anEarlyTransitionNeedsASuccessorAndPermissionToAdvance() {
        assertTrue(canScheduleEarlyTransition(true, false, true))
        assertFalse(canScheduleEarlyTransition(false, false, true))
        assertFalse(canScheduleEarlyTransition(true, true, true))
        assertFalse(canScheduleEarlyTransition(true, false, false))
    }

    @Test fun aPlanIsNotReusedWhenEitherTrackChanges() {
        val plan = AutomixPlan("11", "22", triggerTimeMs = 100_000, incomingStartMs = 400, overlapMs = 4_000)
        assertTrue(plan.matchesTracks(11, 22))
        assertFalse(plan.matchesTracks(11, 33))
        assertFalse(plan.matchesTracks(44, 22))
        assertFalse(plan.matchesTracks(11, null))
        assertFalse(plan.matchesTracks(null, 22))
    }
}
