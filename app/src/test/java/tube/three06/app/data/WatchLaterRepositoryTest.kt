package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.innertube.model.Video

class WatchLaterRepositoryTest {
    private fun video(
        id: String,
        key: String? = id,
    ) = Video(id = id, title = id, setVideoId = key)

    @Test fun newPrefixEntriesPrecedeOldEntriesAndOldOrderIsPreserved() {
        val old = listOf(video("old-a"), video("shared"), video("old-b"))
        assertEquals(
            listOf("new", "old-a", "shared", "old-b"),
            mergeWatchLaterPrefix(listOf(video("new"), video("shared")), old).map { it.id },
        )
    }

    @Test fun repeatedKeylessOccurrencesMatchOldByVideoIdWithoutLosingDuplicates() {
        val old = listOf(video("legacy", null), video("legacy", null), video("keep"))
        assertEquals(
            listOf("legacy", "legacy", "keep"),
            mergeWatchLaterPrefix(listOf(video("legacy", null), video("legacy", null)), old).map { it.id },
        )
        assertEquals(
            listOf("legacy", "legacy", "legacy", "keep"),
            mergeWatchLaterPrefix(listOf(video("legacy", null), video("legacy", null), video("legacy", null)), old).map { it.id },
        )
    }

    @Test fun repeatedStableIdsInPrefixOnlyAddFirstOccurrenceAndEmptyPrefixPreservesSnapshot() {
        val old = listOf(video("old"))
        assertEquals(listOf("new", "old"), mergeWatchLaterPrefix(listOf(video("new"), video("new")), old).map { it.id })
        assertEquals(old, mergeWatchLaterPrefix(emptyList(), old))
    }
}
