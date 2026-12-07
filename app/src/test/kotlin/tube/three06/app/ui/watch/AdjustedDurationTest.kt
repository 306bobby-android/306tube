package tube.three06.app.ui.watch

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.player.SkipSegment

class AdjustedDurationTest {
    private fun seg(start: Long, end: Long, skip: Boolean = true) = SkipSegment(start, end, "sponsor", "$start-$end", skip)

    @Test
    fun overlapsCountOnce() {
        assertEquals(70_000, adjustedDurationMs(100_000, listOf(seg(10_000, 30_000), seg(20_000, 40_000))))
    }

    @Test
    fun unskippedAndOutOfRangeAreIgnored() {
        assertEquals(90_000, adjustedDurationMs(100_000, listOf(seg(0, 5_000, skip = false), seg(95_000, 200_000), seg(50_000, 55_000))))
    }

    @Test
    fun containedSegmentAddsNothing() {
        assertEquals(60_000, adjustedDurationMs(100_000, listOf(seg(10_000, 50_000), seg(20_000, 30_000))))
    }
}
