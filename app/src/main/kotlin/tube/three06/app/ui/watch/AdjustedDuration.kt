package tube.three06.app.ui.watch

import tube.three06.player.SkipSegment

/** Duration remaining after subtracting the union of enabled SponsorBlock segments. */
internal fun adjustedDurationMs(
    durationMs: Long,
    segments: List<SkipSegment>,
): Long {
    if (durationMs <= 0L) return durationMs
    val ranges =
        segments
            .asSequence()
            .filter { it.skip }
            .mapNotNull { segment ->
                val start = segment.startMs.coerceIn(0L, durationMs)
                val end = segment.endMs.coerceIn(0L, durationMs)
                if (end > start) start..end else null
            }.sortedBy { it.first }
            .toList()
    var removed = 0L
    var start: Long? = null
    var end = 0L
    for (range in ranges) {
        if (start == null) {
            start = range.first
            end = range.last
        } else if (range.first <= end) {
            end = maxOf(end, range.last)
        } else {
            removed += end - start
            start = range.first
            end = range.last
        }
    }
    if (start != null) removed += end - start
    return durationMs - removed
}
