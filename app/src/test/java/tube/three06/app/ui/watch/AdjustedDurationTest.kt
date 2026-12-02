package tube.three06.app.ui.watch

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.player.SkipSegment

class AdjustedDurationTest {
    @Test
    fun subtractsMergedEnabledSegmentsAndClampsToDuration() {
        val segments =
            listOf(
                SkipSegment(10_000, 30_000, "sponsor", "a", skip = true),
                SkipSegment(20_000, 40_000, "intro", "b", skip = true),
                SkipSegment(50_000, 60_000, "sponsor", "c", skip = false),
                SkipSegment(-5_000, 5_000, "outro", "d", skip = true),
                SkipSegment(95_000, 110_000, "intro", "e", skip = true),
            )

        // The clipped enabled ranges are [0, 5), [10, 40), and [95, 100): 40s removed.
        assertEquals(60_000L, adjustedDurationMs(100_000, segments))
    }

    @Test
    fun leavesDurationUnchangedWhenNoEnabledRanges() {
        assertEquals(100_000L, adjustedDurationMs(100_000, emptyList()))
        assertEquals(100_000L, adjustedDurationMs(100_000, listOf(SkipSegment(0, 20, "x", "x", false))))
    }

    @Test
    fun zeroLengthAndInvalidRangesDoNotChangeDuration() {
        val segments =
            listOf(
                SkipSegment(10, 10, "sponsor", "zero", skip = true),
                SkipSegment(20, 10, "sponsor", "reversed", skip = true),
            )

        assertEquals(100L, adjustedDurationMs(100, segments))
    }
}
