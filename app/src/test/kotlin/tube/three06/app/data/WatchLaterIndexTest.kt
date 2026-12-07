package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.innertube.model.Video

class WatchLaterIndexTest {
    private fun v(id: String) = Video(id = id, title = id, setVideoId = "set-$id")
    private fun ids(list: List<Video>) = list.map { it.id }

    @Test
    fun newEntriesGoInFront() {
        val merged = mergeWatchLaterHead(listOf(v("n"), v("a"), v("b")), listOf(v("a"), v("b"), v("c"), v("d")), false)
        assertEquals(listOf("n", "a", "b", "c", "d"), ids(merged))
    }

    @Test
    fun removalsInsideThePageDropOut() {
        val merged = mergeWatchLaterHead(listOf(v("a"), v("c")), listOf(v("a"), v("b"), v("c"), v("d")), false)
        assertEquals(listOf("a", "c", "d"), ids(merged))
    }

    @Test
    fun nothingInCommonKeepsTheCache() {
        val merged = mergeWatchLaterHead(listOf(v("x"), v("y")), listOf(v("a"), v("b")), false)
        assertEquals(listOf("x", "y", "a", "b"), ids(merged))
    }

    @Test
    fun singlePageListReplacesTheCache() {
        val merged = mergeWatchLaterHead(listOf(v("a")), listOf(v("a"), v("b")), true)
        assertEquals(listOf("a"), ids(merged))
    }

    @Test
    fun sameVideoTwiceIsTwoEntries() {
        val twice = Video(id = "a", title = "a", setVideoId = "set-other")
        val merged = mergeWatchLaterHead(listOf(twice, v("a")), listOf(v("a"), v("b")), false)
        assertEquals(listOf("set-other", "set-a", "set-b"), merged.map { it.setVideoId })
    }
}
