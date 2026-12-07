package tube.three06.app.ui.playlist

import org.junit.Assert.assertEquals
import org.junit.Test
import tube.three06.innertube.model.ChannelRef
import tube.three06.innertube.model.Video

class WatchLaterFiltersTest {
    private fun v(id: String, channel: String, minutes: Long = 10, percent: Int? = null, watched: Boolean = false) =
        Video(
            id = id,
            title = id,
            channel = ChannelRef(id = channel, name = channel),
            durationSeconds = minutes * 60,
            progressPercent = percent,
            isWatched = watched,
        )

    private val list = listOf(
        v("a", "x", minutes = 5),
        v("b", "x", minutes = 40, percent = 50),
        v("c", "y", minutes = 20, percent = 95),
        v("d", "z", minutes = 70, watched = true),
    )

    private fun ids(l: List<Video>) = l.map { it.id }

    @Test
    fun creatorFilters() {
        val all = WatchLaterSort.PLAYLIST to WatchLaterDuration.ALL
        assertEquals(listOf("a", "b"), ids(filterWatchLater(list, all.first, all.second, creator = WatchLaterCreator.Channel("x"))))
        assertEquals(listOf("c", "d"), ids(filterWatchLater(list, all.first, all.second, creator = WatchLaterCreator.OneOff)))
    }

    @Test
    fun progressFilters() {
        val unfinished = filterWatchLater(list, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.UNFINISHED)
        assertEquals(listOf("b"), ids(unfinished))
        val unstarted = filterWatchLater(list, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.UNSTARTED)
        assertEquals(listOf("a"), ids(unstarted))
    }

    @Test
    fun localProgressWins() {
        val unfinished = filterWatchLater(
            list, WatchLaterSort.PLAYLIST, WatchLaterDuration.ALL, WatchLaterProgress.UNFINISHED,
            localProgress = mapOf("a" to 30, "b" to 99),
        )
        assertEquals(listOf("a"), ids(unfinished))
    }

    @Test
    fun creatorsNeedTwoVideosAndStarredComeFirst() {
        val more = list + v("e", "y")
        val creators = watchLaterCreators(more, starred = setOf("y"))
        assertEquals(listOf("y", "x"), creators.map { it.channel.id })
    }

    @Test
    fun sortAndDuration() {
        val longest = filterWatchLater(list, WatchLaterSort.LONGEST, WatchLaterDuration.UNDER_15)
        assertEquals(listOf("a"), ids(longest))
        assertEquals(listOf("d", "b", "c", "a"), ids(filterWatchLater(list, WatchLaterSort.LONGEST, WatchLaterDuration.ALL)))
    }
}
