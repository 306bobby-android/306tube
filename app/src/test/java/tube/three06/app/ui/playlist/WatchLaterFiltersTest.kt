package tube.three06.app.ui.playlist

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.innertube.model.ChannelRef
import tube.three06.innertube.model.Video

class WatchLaterFiltersTest {
    private val videos =
        listOf(
            Video("a", "A", channel = ChannelRef("channel-a", "Creator A"), durationSeconds = 600, progressPercent = 10),
            Video("b", "B", channel = ChannelRef("channel-b", "Creator B"), durationSeconds = 900, progressPercent = 80),
            Video("c", "C", channel = ChannelRef("channel-a", "Renamed creator"), durationSeconds = 1800, progressPercent = 81),
            Video("d", "D", channel = ChannelRef(null, "Unknown"), durationSeconds = null, progressPercent = null),
        )

    @Test fun summaryShowsAllSelections() {
        assertEquals(
            "Playlist order · Any duration · All progress · All creators",
            watchLaterSummary(WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.ALL, null, false),
        )
        assertEquals(
            "Shortest first · Under 15 minutes · Unfinished (10–80%) · Creator A",
            watchLaterSummary(WatchLaterSort.SHORTEST, WatchLaterDuration.UNDER_15, WatchLaterProgress.UNFINISHED, "Creator A", false),
        )
        assertEquals(
            "Playlist order · Any duration · All progress · One-shot creators",
            watchLaterSummary(WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.ALL, null, true),
        )
    }

    @Test fun progressFilterIncludesTenThroughEightyOnly() {
        assertEquals(
            listOf(
                "a",
                "b",
            ),
            filterWatchLater(videos, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.UNFINISHED).map {
                it.id
            },
        )
    }

    @Test fun creatorFilterUsesStableChannelIdRatherThanDisplayName() {
        assertEquals(
            listOf(
                "a",
                "c",
            ),
            filterWatchLater(videos, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, creator = "channel-a").map {
                it.id
            },
        )
    }

    @Test fun durationAndProgressFiltersComposeAndSort() {
        assertEquals(
            listOf(
                "b",
                "a",
            ),
            filterWatchLater(videos, WatchLaterSort.LONGEST, WatchLaterDuration.ALL, WatchLaterProgress.UNFINISHED).map {
                it.id
            },
        )
    }

    @Test fun localHistoryOverlaysServerProgressByStableVideoIdAndKeepsDuplicateEntries() {
        val duplicateEntries =
            listOf(
                Video("same-video", "First entry", durationSeconds = 600, progressPercent = 90),
                Video("same-video", "Second entry", durationSeconds = 600, progressPercent = 90),
            )

        val result =
            filterWatchLater(
                duplicateEntries,
                WatchLaterSort.PLAYLIST,
                WatchLaterDuration.ALL,
                WatchLaterProgress.UNFINISHED,
                localProgressByVideoId = mapOf("same-video" to 80),
            )

        assertEquals(listOf("First entry", "Second entry"), result.map { it.title })
    }

    @Test fun localHistoryCanExcludeServerProgressInRange() {
        assertEquals(
            listOf("b"),
            filterWatchLater(
                videos,
                WatchLaterSort.PLAYLIST,
                WatchLaterDuration.ALL,
                WatchLaterProgress.UNFINISHED,
                localProgressByVideoId = mapOf("a" to 81),
            ).map { it.id },
        )
    }

    @Test fun creatorCountsCountEachDistinctCreatorOncePerVideo() {
        val collab =
            Video(
                "collab",
                "Collab",
                channel = ChannelRef("channel-a", "A"),
                additionalCreators = listOf(ChannelRef("channel-b", "B"), ChannelRef("channel-a", "A")),
            )
        val counts = countWatchLaterCreators(videos + videos[0] + collab)
        assertEquals(mapOf("channel-a" to 4, "channel-b" to 2), counts)
    }

    @Test fun creatorFilterAndOneShotRecognizeAdditionalCreators() {
        val collab =
            Video("collab", "Collab", channel = ChannelRef("channel-a", "A"), additionalCreators = listOf(ChannelRef("channel-b", "B")))
        assertEquals(
            listOf(
                "collab",
            ),
            filterWatchLater(listOf(collab), WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, creator = "channel-b").map {
                it.id
            },
        )
        assertEquals(
            listOf(
                "collab",
            ),
            filterWatchLater(listOf(collab), WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, oneShotsOnly = true).map {
                it.id
            },
        )
    }

    @Test fun oneShotFilterComposesWithOtherFiltersAndIgnoresMissingCreator() {
        assertEquals(
            listOf("b"),
            filterWatchLater(
                videos,
                WatchLaterSort.PLAYLIST,
                WatchLaterDuration.ALL,
                WatchLaterProgress.UNFINISHED,
                oneShotsOnly = true,
            ).map { it.id },
        )
    }

    @Test fun allDurationRetainsVideosWithUnknownDuration() {
        assertEquals(
            listOf(
                "d",
            ),
            filterWatchLater(videos, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, creator = null).takeLast(1).map {
                it.id
            },
        )
    }
}
