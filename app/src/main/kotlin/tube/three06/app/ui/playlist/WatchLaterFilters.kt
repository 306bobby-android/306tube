package tube.three06.app.ui.playlist

import tube.three06.innertube.model.Video

internal enum class WatchLaterProgress(
    val label: String,
) {
    ALL("All progress"),
    UNFINISHED("Unfinished (10–80%)"),
}

internal enum class WatchLaterSort(
    val label: String,
) {
    PLAYLIST("Playlist order"),
    SHORTEST("Shortest first"),
    LONGEST("Longest first"),
}

internal enum class WatchLaterDuration(
    val label: String,
    val min: Long,
    val maxExclusive: Long?,
) {
    ALL("Any duration", 0, null),
    UNDER_15("Under 15 minutes", 0, 15 * 60),
    FROM_15_TO_30("15–30 minutes", 15 * 60, 30 * 60),
    FROM_30_TO_45("30–45 minutes", 30 * 60, 45 * 60),
    FROM_45_TO_60("45–60 minutes", 45 * 60, 60 * 60),
    OVER_60("1 hour or more", 60 * 60, null),
}

private fun Video.creatorIds(): Set<String> = (listOfNotNull(channel?.id) + additionalCreators.mapNotNull { it.id }).toSet()

internal fun countWatchLaterCreators(videos: List<Video>): Map<String, Int> =
    videos.flatMap { it.creatorIds() }.groupingBy { it }.eachCount()

internal fun eligibleWatchLaterCreators(counts: Map<String, Int>): Set<String> = counts.filterValues { it >= 2 }.keys

internal fun watchLaterSummary(
    sort: WatchLaterSort,
    duration: WatchLaterDuration,
    progress: WatchLaterProgress,
    creatorName: String?,
    oneShotsOnly: Boolean,
): String = listOf(
    sort.label,
    duration.label,
    progress.label,
    if (oneShotsOnly) "One-shot creators" else creatorName ?: "All creators",
).joinToString(" · ")

internal fun filterWatchLater(
    videos: List<Video>,
    sort: WatchLaterSort,
    duration: WatchLaterDuration,
    progress: WatchLaterProgress = WatchLaterProgress.ALL,
    creator: String? = null,
    localProgressByVideoId: Map<String, Int> = emptyMap(),
    oneShotsOnly: Boolean = false,
    creatorCounts: Map<String, Int> = countWatchLaterCreators(videos),
): List<Video> {
    val filtered =
        videos.filter { video ->
            val seconds = video.durationSeconds
            val durationMatches =
                duration == WatchLaterDuration.ALL ||
                    (seconds != null && seconds >= duration.min && (duration.maxExclusive == null || seconds < duration.maxExclusive))
            // Local playback history is authoritative when available; video.id is the stable video key,
            // not the playlist-entry ID (which differs for duplicate entries).
            val percent = localProgressByVideoId[video.id] ?: video.progressPercent
            val progressMatches = progress == WatchLaterProgress.ALL || (percent != null && percent in 10..80)
            durationMatches && progressMatches && (creator == null || creator in video.creatorIds()) &&
                (!oneShotsOnly || video.creatorIds().any { creatorCounts[it] == 1 })
        }
    return when (sort) {
        WatchLaterSort.PLAYLIST -> {
            filtered
        }

        WatchLaterSort.SHORTEST -> {
            filtered.sortedWith(compareBy<Video> { it.durationSeconds == null }.thenBy { it.durationSeconds })
        }

        WatchLaterSort.LONGEST -> {
            filtered.sortedWith(
                compareBy<Video> { it.durationSeconds == null }.thenByDescending { it.durationSeconds },
            )
        }
    }
}
