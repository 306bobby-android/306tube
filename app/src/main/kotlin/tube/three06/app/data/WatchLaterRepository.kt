package tube.three06.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tube.three06.innertube.model.Video

internal fun watchLaterKey(video: Video): String? = video.setVideoId?.takeIf { it.isNotBlank() }

/** A partial fetch may add entries but cannot prove deletion or ordering outside its fetched prefix. */
internal fun mergeWatchLaterPrefix(
    prefix: List<Video>,
    old: List<Video>,
): List<Video> {
    val known = old.mapNotNull(::watchLaterKey).toMutableSet()
    val keylessCounts =
        old
            .asSequence()
            .filter { watchLaterKey(it) == null }
            .groupingBy(Video::id)
            .eachCount()
            .toMutableMap()
    val additions = mutableListOf<Video>()
    for (video in prefix) {
        val key = watchLaterKey(video)
        if (key != null) {
            if (known.add(key)) additions += video
        } else {
            val remaining = keylessCounts[video.id] ?: 0
            if (remaining > 0) keylessCounts[video.id] = remaining - 1 else additions += video
        }
    }
    return additions + old
}

/** Persisted snapshots are keyed by the stable local account row, never shared across sign-ins. */
class WatchLaterRepository(
    context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val preferences = context.applicationContext.getSharedPreferences("watch_later_cache", Context.MODE_PRIVATE)
    private val lock = Any()
    private val refreshMutex = Mutex()
    private val _snapshots = MutableStateFlow<Map<Long, List<Video>>>(emptyMap())
    val snapshots: StateFlow<Map<Long, List<Video>>> = _snapshots.asStateFlow()

    fun read(accountId: Long): List<Video> = synchronized(lock) { decode(accountId) }

    private fun decode(accountId: Long): List<Video> {
        val encoded = preferences.getString(key(accountId), null) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(Video.serializer()), encoded)
        } catch (e: Exception) {
            if (isComplete(accountId)) throw IllegalStateException("Complete Watch later cache is corrupt", e)
            emptyList()
        }
    }

    /** Commit a complete snapshot in one preferences transaction; callers must not pass partial results. */
    fun replace(
        accountId: Long,
        videos: List<Video>,
    ) {
        require(videos.all { it.id.isNotBlank() })
        val encoded = json.encodeToString(ListSerializer(Video.serializer()), videos)
        synchronized(lock) {
            check(
                preferences
                    .edit()
                    .putString(key(accountId), encoded)
                    .putBoolean(completeKey(accountId), true)
                    .commit(),
            ) {
                "Could not persist Watch later cache"
            }
            _snapshots.value = _snapshots.value + (accountId to videos)
        }
    }

    /** Fetch and atomically merge the first two pages, preserving the complete-cache marker only when already complete. */
    suspend fun refreshFirstTwo(
        accountId: Long,
        isAccountActive: () -> Boolean,
        fetch: suspend (String?) -> tube.three06.innertube.model.Page<Video>,
    ): List<Video>? =
        refreshMutex.withLock {
            fun guard() = check(isAccountActive()) { "Active account changed during Watch later refresh" }
            guard()
            try {
                val first = fetch(null)
                guard()
                val second = first.continuation?.let { fetch(it) }
                guard()
                val prefix = first.items + second?.items.orEmpty()
                if (isComplete(accountId)) {
                    val merged = mergeWatchLaterPrefix(prefix, readOnIo(accountId))
                    guard()
                    replaceOnIo(accountId, merged)
                    merged
                } else {
                    prefix
                }
            } catch (e: CancellationException) {
                throw e
            }
        }

    /** Serialize complete fetches with prefix refreshes and persist only after every page succeeds. */
    suspend fun refreshAll(
        accountId: Long,
        isAccountActive: () -> Boolean,
        fetch: suspend (String?) -> tube.three06.innertube.model.Page<Video>,
    ): List<Video> =
        refreshMutex.withLock {
            check(isAccountActive()) { "Active account changed before Watch later refresh" }
            val all = mutableListOf<Video>()
            val tokens = mutableSetOf<String>()
            var token: String? = null
            var pages = 0
            while (true) {
                check(pages++ < 1000) { "Watch later refresh exceeded the page limit" }
                check(isAccountActive()) { "Active account changed during Watch later refresh" }
                val page = fetch(token)
                all += page.items
                token = page.continuation
                check(token == null || tokens.add(token)) { "Repeated Watch later continuation" }
                if (token == null) break
            }
            check(isAccountActive()) { "Active account changed before Watch later commit" }
            replaceOnIo(accountId, all)
            all
        }

    suspend fun readOnIo(accountId: Long): List<Video> = withContext(Dispatchers.IO) { read(accountId) }

    suspend fun replaceOnIo(
        accountId: Long,
        videos: List<Video>,
    ) = withContext(Dispatchers.IO) { replace(accountId, videos) }

    fun isComplete(accountId: Long): Boolean = preferences.getBoolean(completeKey(accountId), false)

    private fun key(accountId: Long) = "account_$accountId"

    private fun completeKey(accountId: Long) = "complete_$accountId"
}
