package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionClockTest {
    @Test
    fun countsOnlyWhileActive() {
        val clock = SessionClock(idleResetMs = 1_000)
        clock.tick(0, true)
        clock.tick(500, true)
        clock.tick(700, false)
        clock.tick(900, false)
        assertEquals(700, clock.tick(1_000, true))
        assertEquals(800, clock.tick(1_100, true))
    }

    @Test
    fun longIdleStartsOver() {
        val clock = SessionClock(idleResetMs = 1_000)
        clock.tick(0, true)
        clock.tick(500, true)
        clock.tick(600, false)
        assertEquals(0, clock.tick(5_000, true))
        assertEquals(100, clock.tick(5_100, true))
    }

    @Test
    fun pauseRewindGrowsWithThePause() {
        assertEquals(0, pauseRewindMs(5_000))
        assertEquals(2_000, pauseRewindMs(10_000))
        assertEquals(5_000, pauseRewindMs(60_000))
        assertEquals(10_000, pauseRewindMs(300_000))
    }
}
