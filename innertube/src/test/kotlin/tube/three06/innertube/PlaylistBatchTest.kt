package tube.three06.innertube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistBatchTest {
    @Test
    fun serializesOnlyExactEntryRemovalActionsAndDeduplicatesEntries() {
        val batches = playlistRemovalBatches(listOf("video-a" to "set-a", "video-b" to "set-b", "other-video" to "set-a"))

        assertEquals(1, batches.size)
        assertEquals(
            """[{"action":"ACTION_REMOVE_VIDEO","setVideoId":"set-a"},{"action":"ACTION_REMOVE_VIDEO","setVideoId":"set-b"}]""",
            batches.single().toString(),
        )
        batches.single().forEach { action ->
            assertEquals(setOf("action", "setVideoId"), action.jsonObject.keys)
        }
    }

    @Test
    fun splitsLargeRemovalIntoAtMostFiftyActions() {
        val batches = playlistRemovalBatches((1..51).map { "video-$it" to "set-$it" })

        assertEquals(listOf(50, 1), batches.map { it.size })
    }

    @Test
    fun rejectsEmptyOrIncompleteEntryLists() {
        assertThrows(IllegalArgumentException::class.java) { playlistRemovalBatches(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { playlistRemovalBatches(listOf("video" to " ")) }
    }

    @Test
    fun acceptsSuccessAndRejectsFailedOrUnconfirmedResponses() {
        requirePlaylistBatchSuccess(Json.parseToJsonElement("""{"status":"STATUS_SUCCEEDED"}""").jsonObject)

        for (response in listOf("""{"status":"STATUS_FAILED"}""", "{}")) {
            assertThrows(InnerTubeException::class.java) {
                requirePlaylistBatchSuccess(Json.parseToJsonElement(response).jsonObject)
            }
        }
    }
}
