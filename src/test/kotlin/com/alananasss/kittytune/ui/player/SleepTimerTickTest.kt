package com.alananasss.kittytune.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerTickTest {
    @Test fun alignedCountdownStepsOncePerSecondUntilFade() {
        assertEquals(1000L, sleepTimerTickMs(60_000L, 15_000L, 50L))
        assertEquals(350L, sleepTimerTickMs(60_350L, 15_000L, 50L))
        assertEquals(500L, sleepTimerTickMs(15_500L, 15_000L, 50L))
        assertEquals(50L, sleepTimerTickMs(15_000L, 15_000L, 50L))
    }

    @Test fun shortWaitClampsToFadeInterval() {
        assertEquals(50L, sleepTimerTickMs(15_010L, 15_000L, 50L))
        assertEquals(1000L, sleepTimerTickMs(10_000L, 0L, 50L))
        assertEquals(50L, sleepTimerTickMs(20L, 0L, 50L))
    }
}
