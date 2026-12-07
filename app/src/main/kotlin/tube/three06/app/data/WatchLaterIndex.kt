package tube.three06.app.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import tube.three06.innertube.model.Video

@Serializable
data class WatchLaterSnapshot(val savedAt: Long, val videos: List<Video>)

/** The whole Watch later list kept on disk per account, so filters don't wait on every page. */
class WatchLaterIndex(context: Context) {
    private val dir = File(context.filesDir, "watch_later")

    suspend fun read(accountId: Long): WatchLaterSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            VideoJson.json.decodeFromString(WatchLaterSnapshot.serializer(), file(accountId).readText())
        }.getOrNull()
    }

    suspend fun write(accountId: Long, snapshot: WatchLaterSnapshot) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        // Written aside and renamed so a kill mid-write can't leave half a list.
        val tmp = File(dir, "$accountId.tmp")
        tmp.writeText(VideoJson.json.encodeToString(WatchLaterSnapshot.serializer(), snapshot))
        tmp.renameTo(file(accountId))
        Unit
    }

    suspend fun clear(accountId: Long) = withContext(Dispatchers.IO) {
        file(accountId).delete()
        Unit
    }

    private fun file(accountId: Long) = File(dir, "$accountId.json")
}

private fun entryKey(video: Video): String = video.setVideoId?.takeIf { it.isNotBlank() } ?: video.id

/**
 * Brings [cached] up to date from the first page alone. Watch later lists newest first, so the
 * page replaces everything down to its last entry the cache already has: additions appear and
 * removals inside the page drop out. With nothing in common the page is simply put in front.
 */
internal fun mergeWatchLaterHead(head: List<Video>, cached: List<Video>, headIsWholeList: Boolean): List<Video> {
    if (headIsWholeList) return head
    val headKeys = head.mapTo(HashSet()) { entryKey(it) }
    val lastShared = cached.indexOfLast { entryKey(it) in headKeys }
    val rest = if (lastShared >= 0) cached.drop(lastShared + 1) else cached
    return head + rest.filterNot { entryKey(it) in headKeys }
}
