package tube.three06.app.ui.watch

import tube.three06.player.SkipSegment

/** [durationMs] less the segments that will be skipped, counting overlaps once. */
internal fun adjustedDurationMs(durationMs: Long, segments: List<SkipSegment>): Long {
    if (durationMs <= 0L) return durationMs
    var skipped = 0L
    var coveredTo = 0L
    for (s in segments.filter { it.skip }.sortedBy { it.startMs }) {
        val start = s.startMs.coerceIn(coveredTo, durationMs)
        val end = s.endMs.coerceIn(coveredTo, durationMs)
        if (end > start) {
            skipped += end - start
            coveredTo = end
        }
    }
    return durationMs - skipped
}
