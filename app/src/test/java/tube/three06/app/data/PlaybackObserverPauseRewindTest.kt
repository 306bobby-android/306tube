package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackObserverPauseRewindTest {
    @Test
    fun keepsResumePointsAtOrAboveEightyPercentWhenNotNearlyComplete() {
        assertEquals(true, isResumeProgressEligible(80))
        assertEquals(true, isResumeProgressEligible(97))
        assertEquals(false, isResumeProgressEligible(98))
    }

    @Test
    fun rewindScalesWithPauseDuration() {
        assertEquals(0L, pauseRewindMs(9_999L))
        assertEquals(2_000L, pauseRewindMs(10_000L))
        assertEquals(2_000L, pauseRewindMs(59_999L))
        assertEquals(5_000L, pauseRewindMs(60_000L))
        assertEquals(5_000L, pauseRewindMs(299_999L))
        assertEquals(10_000L, pauseRewindMs(300_000L))
    }
}
