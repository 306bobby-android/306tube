package tube.three06.innertube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal fun playlistRemovalBatches(entries: List<Pair<String, String>>): List<JsonArray> {
    require(entries.isNotEmpty()) { "At least one playlist entry is required" }
    require(entries.all { it.first.isNotBlank() && it.second.isNotBlank() }) {
        "Video and playlist entry IDs are required"
    }
    return entries.distinctBy { it.second }.chunked(50).map { chunk ->
        buildJsonArray {
            chunk.forEach { (_, setVideoId) ->
                add(
                    buildJsonObject {
                        put("action", "ACTION_REMOVE_VIDEO")
                        put("setVideoId", setVideoId)
                    },
                )
            }
        }
    }
}

internal fun requirePlaylistBatchSuccess(response: JsonObject) {
    val status = (response["status"] as? JsonPrimitive)?.contentOrNull
    if (status != "STATUS_SUCCEEDED") {
        throw InnerTubeException("edit_playlist batch: ${status ?: "removal not confirmed"}")
    }
}
