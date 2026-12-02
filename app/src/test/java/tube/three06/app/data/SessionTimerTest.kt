package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTimerTest {
    @Test
    fun foregroundAndBackgroundPlaybackAccumulateButIdlePauses() {
        val timer = SessionTimer()
        assertEquals(0L, timer.update(0, foreground = true, playing = false))
        assertEquals(5_000L, timer.update(5_000, foreground = true, playing = false))
        assertEquals(10_000L, timer.update(10_000, foreground = false, playing = false, locked = true))
        assertEquals(10_000L, timer.update(20_000, foreground = false, playing = true))
        assertEquals(20_000L, timer.update(30_000, foreground = false, playing = false, locked = true))
        assertEquals(20_000L, timer.update(40_000, foreground = true, playing = false))
    }

    @Test
    fun lockedScreenDoesNotCountForegroundWithoutPlayback() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        assertEquals(5_000L, timer.update(5_000, foreground = false, playing = false, locked = true))
        assertEquals(5_000L, timer.update(15_000, foreground = false, playing = false, locked = true))
    }

    @Test
    fun idleLongerThanTenMinutesResetsSession() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = false, locked = true)
        assertEquals(0L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS + 1, foreground = true, playing = false))
    }

    @Test
    fun leavingUnlockedAppGetsTenMinuteGraceWithoutCountingWaitingTime() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = false)
        assertEquals(60_000L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS, foreground = true, playing = false))
    }

    @Test
    fun pausedUnlockedPlaybackGetsTenMinuteGrace() {
        val timer = SessionTimer()
        timer.update(0, foreground = false, playing = true)
        timer.update(60_000, foreground = false, playing = false)
        assertEquals(60_000L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS, foreground = true, playing = false))
    }

    @Test
    fun activeBackgroundPlaybackContinuesCounting() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = true)
        assertEquals(120_000L, timer.update(120_000, foreground = false, playing = true))
    }

    @Test
    fun unlockedIdleLongerThanTenMinutesResetsSession() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = false)
        assertEquals(0L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS + 1, foreground = true, playing = false))
    }

    @Test
    fun lockedIdleGraceDoesNotCountWaitingTime() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = false, locked = true)
        assertEquals(60_000L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS, foreground = true, playing = false))
    }

    @Test
    fun exactlyTenMinutesRetainsSession() {
        val timer = SessionTimer()
        timer.update(0, foreground = true, playing = false)
        timer.update(60_000, foreground = false, playing = false, locked = true)
        assertEquals(60_000L, timer.update(60_000 + SessionTimer.IDLE_GRACE_MS, foreground = true, playing = false))
    }
}
