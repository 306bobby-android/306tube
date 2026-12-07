package tube.three06.app.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tube.three06.app.data.WatchLaterSnapshot
import tube.three06.app.data.mergeWatchLaterHead
import tube.three06.app.di.AppGraph
import tube.three06.app.ui.common.ErrorBox
import tube.three06.app.ui.common.Load
import tube.three06.app.ui.common.LoadingBox
import tube.three06.app.ui.common.LocalNavigator
import tube.three06.app.ui.common.LocalPlay
import tube.three06.app.ui.common.Paged
import tube.three06.app.ui.common.PagedColumn
import tube.three06.app.ui.common.PlaylistThumb
import tube.three06.app.ui.common.VideoRow
import tube.three06.app.ui.common.best
import tube.three06.app.ui.common.describe
import tube.three06.app.ui.common.graphViewModel
import tube.three06.app.ui.nav.TubeTopBar
import tube.three06.innertube.model.Page
import tube.three06.innertube.model.PlaylistPage
import tube.three06.innertube.model.Video
import tube.three06.recommend.WatchEvent

@Composable
private fun <T> FilterMenu(label: String, options: List<T>, text: (T) -> String, onPick: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(label, maxLines = 1) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(text(option)) }, onClick = {
                    onPick(option)
                    expanded = false
                })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatchLaterControls(
    sort: WatchLaterSort,
    duration: WatchLaterDuration,
    progress: WatchLaterProgress,
    creator: WatchLaterCreator,
    creators: List<CreatorCount>,
    onSort: (WatchLaterSort) -> Unit,
    onDuration: (WatchLaterDuration) -> Unit,
    onProgress: (WatchLaterProgress) -> Unit,
    onCreator: (WatchLaterCreator) -> Unit,
    onStar: (String, Boolean) -> Unit,
) {
    var creatorExpanded by remember { mutableStateOf(false) }
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterMenu(sort.label, WatchLaterSort.entries, { it.label }, onSort)
        FilterMenu(duration.label, WatchLaterDuration.entries, { it.label }, onDuration)
        FilterMenu(progress.label, WatchLaterProgress.entries, { it.label }, onProgress)
        Box {
            val label = when (creator) {
                WatchLaterCreator.All -> "All creators"
                WatchLaterCreator.OneOff -> "One-video creators"
                is WatchLaterCreator.Channel -> creators.firstOrNull { it.channel.id == creator.id }?.channel?.name ?: "Creator"
            }
            OutlinedButton(onClick = { creatorExpanded = true }) { Text(label, maxLines = 1) }
            DropdownMenu(expanded = creatorExpanded, onDismissRequest = { creatorExpanded = false }) {
                DropdownMenuItem(text = { Text("All creators") }, onClick = {
                    onCreator(WatchLaterCreator.All)
                    creatorExpanded = false
                })
                DropdownMenuItem(text = { Text("One-video creators") }, onClick = {
                    onCreator(WatchLaterCreator.OneOff)
                    creatorExpanded = false
                })
                creators.forEach { c ->
                    val id = c.channel.id ?: return@forEach
                    DropdownMenuItem(
                        text = { Text("${c.channel.name} · ${c.count}", maxLines = 1) },
                        onClick = {
                            onCreator(WatchLaterCreator.Channel(id))
                            creatorExpanded = false
                        },
                        trailingIcon = {
                            IconButton(onClick = { onStar(id, !c.starred) }) {
                                Icon(
                                    if (c.starred) Icons.Default.Star else Icons.Default.StarBorder,
                                    if (c.starred) "Unstar" else "Star",
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

sealed interface WatchLaterIndexing {
    data object Off : WatchLaterIndexing
    data class Loading(val videos: Int) : WatchLaterIndexing
    data object Ready : WatchLaterIndexing
    data class Failed(val message: String) : WatchLaterIndexing
}

sealed interface WatchedCleanup {
    data object Idle : WatchedCleanup
    data class Scanning(val pages: Int) : WatchedCleanup
    data class Confirm(val entries: List<Video>, val skipped: Int) : WatchedCleanup
    data class Removing(val completed: Int, val total: Int) : WatchedCleanup
    data class Result(val message: String) : WatchedCleanup
}

class PlaylistViewModel(private val graph: AppGraph, private val playlistId: String) : ViewModel() {
    val page = MutableStateFlow<Load<PlaylistPage>>(Load.Loading)
    val cleanup = MutableStateFlow<WatchedCleanup>(WatchedCleanup.Idle)
    val indexing = MutableStateFlow<WatchLaterIndexing>(WatchLaterIndexing.Off)
    val settings get() = graph.settings

    private val isWatchLater = playlistId.removePrefix("VL") == "WL"
    private var indexJob: Job? = null

    val videos = Paged<Video>(viewModelScope, { System.identityHashCode(it) }) { continuation ->
        val result = graph.youTube.playlist(playlistId, continuation)
        if (continuation == null) page.value = Load.Ready(result)
        result.videos
    }

    /** Progress recorded on this device for the listed videos, in percent. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val localProgress: StateFlow<Map<String, Int>> =
        videos.state.map { state -> state.items.map { it.id }.distinct() }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                // SQLite caps the size of an IN list.
                val chunks = ids.chunked(500).map { graph.history.observeProgress(it) }
                if (chunks.isEmpty()) flowOf(emptyMap()) else combine(chunks) { parts -> parts.fold(emptyMap<String, Int>()) { a, b -> a + b } }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        if (isWatchLater) {
            viewModelScope.launch {
                graph.accounts.active.map { it?.id }.distinctUntilChanged().collect { load() }
            }
        } else {
            load()
        }
    }

    fun star(channelId: String, starred: Boolean) {
        viewModelScope.launch {
            graph.settings.update {
                it.copy(starredWatchLaterCreators = if (starred) it.starredWatchLaterCreators + channelId else it.starredWatchLaterCreators - channelId)
            }
        }
    }

    /**
     * Watch later is shown from the saved index and topped up from the first page. A missing or
     * day-old index, or [full], walks every page instead.
     */
    private fun loadWatchLater(accountId: Long, full: Boolean) {
        indexJob?.cancel()
        indexJob = viewModelScope.launch {
            fun stillActive() = graph.accounts.active.value?.id == accountId
            val cached = if (full) null else graph.watchLaterIndex.read(accountId)
            if (cached != null) {
                videos.seed(Page(cached.videos))
            } else if (!full) {
                page.value = Load.Loading
            }
            try {
                val first = graph.youTube.playlist(playlistId)
                if (!stillActive()) return@launch
                page.value = Load.Ready(first)
                val now = System.currentTimeMillis()
                val fresh = cached != null && now - cached.savedAt in 0 until INDEX_MAX_AGE_MS
                val all: List<Video>
                if (fresh) {
                    all = mergeWatchLaterHead(first.videos.items, cached!!.videos, first.videos.continuation == null)
                } else {
                    val collected = first.videos.items.toMutableList()
                    val seen = mutableSetOf<String>()
                    var token = first.videos.continuation
                    if (cached == null) videos.seed(Page(collected.toList()))
                    while (token != null) {
                        indexing.value = WatchLaterIndexing.Loading(collected.size)
                        check(seen.add(token)) { "Watch later repeated a page" }
                        val next = graph.youTube.playlist(playlistId, token).videos
                        collected += next.items
                        token = next.continuation
                        if (cached == null) videos.seed(Page(collected.toList()))
                    }
                    all = collected
                }
                if (!stillActive()) return@launch
                videos.seed(Page(all))
                graph.watchLaterIndex.write(accountId, WatchLaterSnapshot(if (fresh) cached!!.savedAt else now, all))
                indexing.value = WatchLaterIndexing.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (page.value is Load.Ready) {
                    indexing.value = WatchLaterIndexing.Failed(e.describe())
                } else {
                    page.value = Load.Error(e.describe())
                }
            }
        }
    }

    fun scanWatched() {
        if (playlistId.removePrefix("VL") != "WL" || cleanup.value != WatchedCleanup.Idle) return
        cleanup.value = WatchedCleanup.Scanning(0)
        viewModelScope.launch {
            try {
                val candidates = linkedMapOf<String, Video>()
                val seenTokens = mutableSetOf<String>()
                var skipped = 0
                var continuation: String? = null
                var pages = 0
                do {
                    check(pages < 1000) { "Playlist scan exceeded the page limit" }
                    cleanup.value = WatchedCleanup.Scanning(++pages)
                    val result = graph.youTube.playlist(playlistId, continuation).videos
                    result.items.filter { it.isWatched }.forEach { video ->
                        val entryId = video.setVideoId
                        if (entryId.isNullOrBlank()) skipped++ else candidates.putIfAbsent(entryId, video)
                    }
                    continuation = result.continuation
                    check(continuation == null || seenTokens.add(continuation)) { "Playlist scan encountered a repeated continuation" }
                } while (continuation != null)
                cleanup.value = if (candidates.isEmpty()) {
                    WatchedCleanup.Result("No removable watched entries found. $skipped watched entries had no playlist entry ID.")
                } else {
                    WatchedCleanup.Confirm(candidates.values.toList(), skipped)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cleanup.value = WatchedCleanup.Result("Scan failed; nothing was removed: ${e.describe()}")
            }
        }
    }

    fun removeWatched(entries: List<Video>) {
        if ((cleanup.value as? WatchedCleanup.Confirm)?.entries != entries) return
        cleanup.value = WatchedCleanup.Removing(0, entries.size)
        viewModelScope.launch {
            var completed = 0
            try {
                for (chunk in entries.chunked(REMOVE_BATCH)) {
                    try {
                        graph.youTube.removeFromPlaylist(playlistId, chunk.map { requireNotNull(it.setVideoId) })
                        completed += chunk.size
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A refused batch says nothing about which entry was at fault, so go one by one.
                        for (video in chunk) {
                            graph.youTube.removeFromPlaylist(playlistId, video.id, requireNotNull(video.setVideoId))
                            completed++
                            cleanup.value = WatchedCleanup.Removing(completed, entries.size)
                        }
                    }
                    cleanup.value = WatchedCleanup.Removing(completed, entries.size)
                }
                cleanup.value = WatchedCleanup.Result("YouTube confirmed removal of $completed watched entries.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cleanup.value = WatchedCleanup.Result(
                    "YouTube confirmed $completed removals. The next removal was not confirmed; refresh to check its state. ${e.describe()}",
                )
            }
            load(full = true)
        }
    }

    fun dismissCleanup() {
        if (cleanup.value is WatchedCleanup.Confirm || cleanup.value is WatchedCleanup.Result) {
            cleanup.value = WatchedCleanup.Idle
        }
    }

    fun refresh() = load(full = true)

    fun load(full: Boolean = false) {
        val accountId = graph.accounts.active.value?.id
        if (isWatchLater && accountId != null) {
            loadWatchLater(accountId, full)
            return
        }
        indexing.value = WatchLaterIndexing.Off
        page.value = Load.Loading
        viewModelScope.launch {
            runCatching { graph.youTube.playlist(playlistId) }
                .onSuccess {
                    page.value = Load.Ready(it)
                    videos.seed(it.videos)
                }
                .onFailure { page.value = Load.Error(it.describe()) }
        }
    }

    private companion object {
        const val INDEX_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        const val REMOVE_BATCH = 50
    }
}

@Composable
fun PlaylistScreen(playlistId: String) {
    val vm = graphViewModel(key = "playlist:$playlistId") { PlaylistViewModel(it, playlistId) }
    val page by vm.page.collectAsStateWithLifecycle()
    val videos by vm.videos.state.collectAsStateWithLifecycle()
    val play = LocalPlay.current
    val nav = LocalNavigator.current
    val cleanup by vm.cleanup.collectAsStateWithLifecycle()
    val isWatchLater = playlistId.removePrefix("VL") == "WL"
    var sort by remember(playlistId) { mutableStateOf(WatchLaterSort.PLAYLIST) }
    var duration by remember(playlistId) { mutableStateOf(WatchLaterDuration.ALL) }
    var progress by remember(playlistId) { mutableStateOf(WatchLaterProgress.ALL) }
    var creator by remember(playlistId) { mutableStateOf<WatchLaterCreator>(WatchLaterCreator.All) }
    val indexing by vm.indexing.collectAsStateWithLifecycle()
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val localProgress by vm.localProgress.collectAsStateWithLifecycle()
    val creators = remember(videos.items, isWatchLater, settings.starredWatchLaterCreators) {
        if (isWatchLater) watchLaterCreators(videos.items, settings.starredWatchLaterCreators) else emptyList()
    }
    val visibleVideos = remember(videos.items, isWatchLater, sort, duration, progress, creator, localProgress) {
        if (isWatchLater) filterWatchLater(videos.items, sort, duration, progress, creator, localProgress) else videos.items
    }

    when (val state = cleanup) {
        WatchedCleanup.Idle -> Unit
        is WatchedCleanup.Scanning -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Scanning Watch later") },
            text = { Text("Checking page ${state.pages} for videos YouTube marks watched…") },
            confirmButton = {},
        )
        is WatchedCleanup.Confirm -> AlertDialog(
            onDismissRequest = vm::dismissCleanup,
            title = { Text("Remove watched videos?") },
            text = {
                Text(
                    "Remove ${state.entries.size} watched playlist entries from YouTube Watch later? " +
                        "Only entries marked watched or 100% complete are selected. ${state.skipped} watched entries without an entry ID will be skipped.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.removeWatched(state.entries) }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = vm::dismissCleanup) { Text("Cancel") } },
        )
        is WatchedCleanup.Removing -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Removing watched videos") },
            text = { Text("${state.completed} of ${state.total} confirmed") },
            confirmButton = {},
        )
        is WatchedCleanup.Result -> AlertDialog(
            onDismissRequest = vm::dismissCleanup,
            title = { Text("Watch later cleanup") },
            text = { Text(state.message) },
            confirmButton = { TextButton(onClick = vm::dismissCleanup) { Text("OK") } },
        )
    }

    Scaffold(
        topBar = { TubeTopBar((page as? Load.Ready)?.value?.playlist?.title ?: "Playlist", showBack = true) },
    ) { padding ->
        when (val p = page) {
            Load.Loading -> LoadingBox(Modifier.fillMaxSize().padding(padding))
            is Load.Error -> ErrorBox(p.message, Modifier.fillMaxSize().padding(padding)) { vm.load() }
            is Load.Ready -> {
                val playlist = p.value.playlist
                PagedColumn(
                    state = videos,
                    onRefresh = vm::refresh,
                    onLoadMore = vm.videos::loadMore,
                    onRetry = vm::refresh,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    emptyTitle = "This playlist is empty",
                    header = {
                        item(key = "header") {
                            Column(Modifier.padding(16.dp)) {
                                PlaylistThumb(
                                    playlist.thumbnails.best(640),
                                    playlist.videoCountText,
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                                )
                                Text(
                                    playlist.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                                val meta = listOfNotNull(playlist.channel?.name, playlist.videoCountText).joinToString(" · ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.clickable(enabled = playlist.channel?.id != null) {
                                            playlist.channel?.id?.let(nav::openChannel)
                                        },
                                    )
                                }
                                playlist.description?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val items = visibleVideos
                                    Button(
                                        onClick = { play.play(items.first(), items, WatchEvent.Source.PLAYLIST) },
                                        enabled = items.isNotEmpty(),
                                    ) {
                                        Icon(Icons.Default.PlayArrow, null)
                                        Text("Play all")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val shuffled = items.shuffled()
                                            play.play(shuffled.first(), shuffled, WatchEvent.Source.PLAYLIST)
                                        },
                                        enabled = items.isNotEmpty(),
                                    ) {
                                        Icon(Icons.Default.Shuffle, null)
                                        Text("Shuffle")
                                    }
                                }
                                if (isWatchLater) {
                                    WatchLaterControls(
                                        sort, duration, progress, creator, creators,
                                        { sort = it }, { duration = it }, { progress = it }, { creator = it }, vm::star,
                                    )
                                    OutlinedButton(
                                        onClick = vm::scanWatched,
                                        enabled = cleanup == WatchedCleanup.Idle,
                                        modifier = Modifier.padding(top = 8.dp),
                                    ) { Text("Remove watched videos") }
                                    Text(
                                        "${visibleVideos.size} of ${videos.items.size} loaded videos" + when (val i = indexing) {
                                            is WatchLaterIndexing.Loading -> " · loading the rest (${i.videos})…"
                                            is WatchLaterIndexing.Failed -> " · the rest could not be loaded: ${i.message}"
                                            WatchLaterIndexing.Ready -> " · pull down to reload the whole list"
                                            WatchLaterIndexing.Off -> if (videos.continuation != null) " · scroll to load more" else ""
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                    if (visibleVideos.isEmpty() && videos.items.isNotEmpty()) {
                                        Text("No loaded videos match these filters", modifier = Modifier.padding(top = 8.dp))
                                    }
                                }
                            }
                        }
                    },
                ) {
                    itemsIndexed(visibleVideos, key = { i, v -> "${v.id}:$i" }) { _, v ->
                        VideoRow(v, onClick = { play.play(v, visibleVideos, WatchEvent.Source.PLAYLIST) })
                    }
                }
            }
        }
    }
}
