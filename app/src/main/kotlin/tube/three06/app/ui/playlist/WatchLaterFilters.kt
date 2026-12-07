package tube.three06.app.ui.playlist

import tube.three06.innertube.model.ChannelRef
import tube.three06.innertube.model.Video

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

internal enum class WatchLaterProgress(
    val label: String,
) {
    ALL("Any progress"),
    UNSTARTED("Not started"),
    UNFINISHED("Unfinished"),
}

internal sealed interface WatchLaterCreator {
    data object All : WatchLaterCreator

    /** Creators with a single video in the list. */
    data object OneOff : WatchLaterCreator

    data class Channel(val id: String) : WatchLaterCreator
}

internal class CreatorCount(val channel: ChannelRef, val count: Int, val starred: Boolean)

// Started but not watched to the end; the same band the feeds use for "watched".
private val UNFINISHED = 3..80

/** Creators with more than one video, starred ones first, then by how many they have. */
internal fun watchLaterCreators(videos: List<Video>, starred: Set<String>): List<CreatorCount> =
    videos.mapNotNull { it.channel?.takeIf { c -> c.id != null } }
        .groupBy { it.id!! }
        .filterValues { it.size > 1 }
        .map { (id, refs) -> CreatorCount(refs.first(), refs.size, id in starred) }
        .sortedWith(compareByDescending<CreatorCount> { it.starred }.thenByDescending { it.count }.thenBy { it.channel.name.lowercase() })

internal fun filterWatchLater(
    videos: List<Video>,
    sort: WatchLaterSort,
    duration: WatchLaterDuration,
    progress: WatchLaterProgress = WatchLaterProgress.ALL,
    creator: WatchLaterCreator = WatchLaterCreator.All,
    localProgress: Map<String, Int> = emptyMap(),
): List<Video> {
    val perCreator = if (creator == WatchLaterCreator.OneOff) videos.groupingBy { it.channel?.id }.eachCount() else emptyMap()
    val filtered = videos.filter { video ->
        val seconds = video.durationSeconds
        val durationOk = duration == WatchLaterDuration.ALL ||
            (seconds != null && seconds >= duration.min && (duration.maxExclusive == null || seconds < duration.maxExclusive))
        // What was played here is newer than the percentage on YouTube's card.
        val percent = localProgress[video.id] ?: video.progressPercent ?: 0
        val progressOk = when (progress) {
            WatchLaterProgress.ALL -> true
            WatchLaterProgress.UNSTARTED -> percent < UNFINISHED.first && !video.isWatched
            WatchLaterProgress.UNFINISHED -> percent in UNFINISHED && !video.isWatched
        }
        val creatorOk = when (creator) {
            WatchLaterCreator.All -> true
            WatchLaterCreator.OneOff -> video.channel?.id != null && perCreator[video.channel?.id] == 1
            is WatchLaterCreator.Channel -> video.channel?.id == creator.id
        }
        durationOk && progressOk && creatorOk
    }
    return when (sort) {
        WatchLaterSort.PLAYLIST -> filtered
        WatchLaterSort.SHORTEST -> filtered.sortedWith(compareBy<Video> { it.durationSeconds == null }.thenBy { it.durationSeconds })
        WatchLaterSort.LONGEST -> filtered.sortedWith(compareBy<Video> { it.durationSeconds == null }.thenByDescending { it.durationSeconds })
    }
}
