package tube.three06.app.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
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
import tube.three06.innertube.model.ChannelRef
import tube.three06.innertube.model.PlaylistPage
import tube.three06.innertube.model.Video
import tube.three06.recommend.WatchEvent

@Composable
private fun WatchLaterControls(
    sort: WatchLaterSort,
    duration: WatchLaterDuration,
    onSort: (WatchLaterSort) -> Unit,
    onDuration: (WatchLaterDuration) -> Unit,
    progress: WatchLaterProgress,
    onProgress: (WatchLaterProgress) -> Unit,
) {
    var filtersExpanded by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { filtersExpanded = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Watch later filters")
    }
    if (filtersExpanded) {
        AlertDialog(
            onDismissRequest = { filtersExpanded = false },
            title = { Text("Watch later filters") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text("Sort by", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        WatchLaterSort.entries.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().selectable(selected = sort == option, role = Role.RadioButton) { onSort(option) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(option.label, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                                RadioButton(selected = sort == option, onClick = null)
                            }
                        }
                    }
                    Text("Progress", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        WatchLaterProgress.entries.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().selectable(
                                    selected = progress == option,
                                    role = Role.RadioButton,
                                ) { onProgress(option) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(option.label, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                                RadioButton(selected = progress == option, onClick = null)
                            }
                        }
                    }
                    Text("Duration", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        WatchLaterDuration.entries.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().selectable(
                                    selected = duration == option,
                                    role = Role.RadioButton,
                                ) { onDuration(option) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(option.label, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                                RadioButton(selected = duration == option, onClick = null)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { filtersExpanded = false }) { Text("Done") } },
        )
    }
}

sealed interface PlaylistIndexState {
    data object Idle : PlaylistIndexState

    data class Loading(
        val pages: Int,
        val videos: Int,
    ) : PlaylistIndexState

    data class Complete(
        val videos: Int,
    ) : PlaylistIndexState

    data class Error(
        val message: String,
    ) : PlaylistIndexState
}

sealed interface WatchedCleanup {
    data object Idle : WatchedCleanup

    data class Scanning(
        val pages: Int,
    ) : WatchedCleanup

    data class Confirm(
        val entries: List<Video>,
        val skipped: Int,
    ) : WatchedCleanup

    data class Removing(
        val completed: Int,
        val total: Int,
    ) : WatchedCleanup

    data class Result(
        val message: String,
    ) : WatchedCleanup
}

class PlaylistViewModel(
    private val graph: AppGraph,
    private val playlistId: String,
) : ViewModel() {
    val page = MutableStateFlow<Load<PlaylistPage>>(Load.Loading)
    val cleanup = MutableStateFlow<WatchedCleanup>(WatchedCleanup.Idle)
    val indexing = MutableStateFlow<PlaylistIndexState>(PlaylistIndexState.Idle)
    val partialRefreshError = MutableStateFlow<String?>(null)

    fun observeProgress(ids: List<String>) = graph.history.observeProgress(ids)

    private var indexJob: kotlinx.coroutines.Job? = null

    val settings get() = graph.settings

    val videos =
        Paged<Video>(viewModelScope, { System.identityHashCode(it) }) { continuation ->
            val result = graph.youTube.playlist(playlistId, continuation)
            if (continuation == null) page.value = Load.Ready(result)
            result.videos
        }

    init {
        if (playlistId.removePrefix("VL") == "WL") {
            viewModelScope.launch {
                combine(graph.accounts.active, graph.session.credentials) { account, _ ->
                    account?.id?.takeIf(graph.accounts::isActiveSession)
                }.distinctUntilChanged().collectLatest { accountId ->
                    indexJob?.cancel()
                    indexJob = null
                    videos.seed(
                        tube.three06.innertube.model
                            .Page(emptyList()),
                    )
                    indexing.value = PlaylistIndexState.Idle
                    accountId ?: return@collectLatest
                    val cached = graph.watchLater.readOnIo(accountId)
                    if (!graph.accounts.isActiveSession(accountId)) {
                        return@collectLatest
                    }
                    videos.seed(
                        tube.three06.innertube.model
                            .Page(cached),
                    )
                    load()
                    partialRefreshError.value = null
                    if (graph.watchLater.isComplete(accountId)) {
                        indexing.value = PlaylistIndexState.Complete(cached.size)
                        refreshWatchLaterFirstTwo(accountId)
                    } else {
                        loadEntirePlaylist(accountId)
                    }
                    graph.watchLater.snapshots.collectLatest { snapshots ->
                        if (graph.accounts.isActiveSession(accountId)) {
                            snapshots[accountId]?.let { updated ->
                                videos.seed(
                                    tube.three06.innertube.model
                                        .Page(updated),
                                )
                                if (graph.watchLater.isComplete(accountId)) {
                                    indexing.value = PlaylistIndexState.Complete(updated.size)
                                }
                            }
                        }
                    }
                }
            }
        }
        load()
    }

    private fun refreshWatchLaterFirstTwo(accountId: Long) {
        viewModelScope.launch {
            try {
                graph.watchLater.refreshFirstTwo(accountId, {
                    graph.accounts.isActiveSession(accountId)
                }) { continuation ->
                    graph.youTube.playlist(playlistId, continuation).videos
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (graph.accounts.isActiveSession(accountId)) {
                    if (indexing.value is PlaylistIndexState.Complete) {
                        partialRefreshError.value = e.describe()
                    } else {
                        indexing.value = PlaylistIndexState.Error(e.describe())
                    }
                }
            }
        }
    }

    fun loadEntirePlaylist(
        accountId: Long? =
            graph.accounts.active.value
                ?.id,
    ) {
        if (playlistId.removePrefix("VL") != "WL" || indexing.value is PlaylistIndexState.Loading || accountId == null) return
        indexJob?.cancel()
        indexing.value = PlaylistIndexState.Loading(0, 0)
        indexJob =
            viewModelScope.launch {
                try {
                    val all =
                        graph.watchLater.refreshAll(accountId, {
                            graph.accounts.isActiveSession(accountId)
                        }) { continuation ->
                            graph.youTube.playlist(playlistId, continuation).videos
                        }
                    if (graph.accounts.isActiveSession(accountId)) {
                        videos.seed(
                            tube.three06.innertube.model
                                .Page(all),
                        )
                        indexing.value = PlaylistIndexState.Complete(all.size)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (graph.accounts.isActiveSession(accountId)) {
                        indexing.value = PlaylistIndexState.Error(e.describe())
                    }
                }
            }
    }

    fun scanWatched() {
        if (playlistId.removePrefix("VL") != "WL" || cleanup.value != WatchedCleanup.Idle) return
        indexJob?.cancel()
        indexJob = null
        indexing.value = PlaylistIndexState.Idle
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
                    result.items.filter { it.isWatched || (it.progressPercent ?: 0) >= 81 }.forEach { video ->
                        val entryId = video.setVideoId
                        if (entryId.isNullOrBlank()) skipped++ else candidates.putIfAbsent(entryId, video)
                    }
                    continuation = result.continuation
                    check(continuation == null || seenTokens.add(continuation)) { "Playlist scan encountered a repeated continuation" }
                } while (continuation != null)
                cleanup.value =
                    if (candidates.isEmpty()) {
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
            try {
                graph.youTube.removeFromPlaylist(
                    playlistId,
                    entries.map { video -> video.id to requireNotNull(video.setVideoId) },
                )
                cleanup.value = WatchedCleanup.Result("YouTube confirmed removal of ${entries.size} watched entries.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cleanup.value =
                    WatchedCleanup.Result(
                        "Batch removal was not confirmed. Some entries may have been removed; refresh Watch later to check its state. ${e.describe()}",
                    )
            }
            load()
            loadEntirePlaylist()
        }
    }

    fun dismissCleanup() {
        if (cleanup.value is WatchedCleanup.Confirm || cleanup.value is WatchedCleanup.Result) {
            cleanup.value = WatchedCleanup.Idle
        }
    }

    fun load() {
        page.value = Load.Loading
        viewModelScope.launch {
            runCatching { graph.youTube.playlist(playlistId) }
                .onSuccess {
                    page.value = Load.Ready(it)
                    if (playlistId.removePrefix("VL") != "WL") videos.seed(it.videos)
                }.onFailure { page.value = Load.Error(it.describe()) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(playlistId: String) {
    val vm = graphViewModel(key = "playlist:$playlistId") { PlaylistViewModel(it, playlistId) }
    val page by vm.page.collectAsStateWithLifecycle()
    val videos by vm.videos.state.collectAsStateWithLifecycle()
    val play = LocalPlay.current
    val nav = LocalNavigator.current
    val cleanup by vm.cleanup.collectAsStateWithLifecycle()
    val indexing by vm.indexing.collectAsStateWithLifecycle()
    val partialRefreshError by vm.partialRefreshError.collectAsStateWithLifecycle()
    val isWatchLater = playlistId.removePrefix("VL") == "WL"
    var sort by remember(playlistId) { mutableStateOf(WatchLaterSort.PLAYLIST) }
    var duration by remember(playlistId) { mutableStateOf(WatchLaterDuration.ALL) }
    var progress by remember(playlistId) { mutableStateOf(WatchLaterProgress.ALL) }
    var creator by remember(playlistId) { mutableStateOf<String?>(null) }
    var oneShotsOnly by remember(playlistId) { mutableStateOf(false) }
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var creatorExpanded by remember { mutableStateOf(false) }
    val creatorCounts =
        remember(videos.items, indexing) {
            if (indexing is PlaylistIndexState.Complete) countWatchLaterCreators(videos.items) else emptyMap()
        }
    val eligibleCreatorIds = remember(creatorCounts) { eligibleWatchLaterCreators(creatorCounts) }
    val creators =
        remember(videos.items, eligibleCreatorIds, settings.starredWatchLaterCreators) {
            videos.items
                .flatMap { video -> listOfNotNull(video.channel) + video.additionalCreators }
                .distinctBy { it.id }
                .filter { it.id != null && it.id in eligibleCreatorIds }
                .sortedWith(compareByDescending<ChannelRef> { it.id in settings.starredWatchLaterCreators }.thenBy { it.name })
        }
    val indexedVideoIds = remember(videos.items) { videos.items.map { it.id }.distinct() }
    val localProgress by remember(indexedVideoIds) { vm.observeProgress(indexedVideoIds) }
        .collectAsStateWithLifecycle(emptyMap())
    val visibleVideos =
        remember(videos.items, isWatchLater, sort, duration, progress, creator, localProgress, oneShotsOnly, creatorCounts) {
            if (isWatchLater) {
                filterWatchLater(
                    videos.items,
                    sort,
                    duration,
                    progress,
                    creator,
                    localProgress,
                    oneShotsOnly,
                    creatorCounts,
                )
            } else {
                videos.items
            }
        }

    when (val state = cleanup) {
        WatchedCleanup.Idle -> {}

        is WatchedCleanup.Scanning -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Scanning Watch later") },
                text = { Text("Checking page ${state.pages} for videos YouTube marks watched…") },
                confirmButton = {},
            )
        }

        is WatchedCleanup.Confirm -> {
            AlertDialog(
                onDismissRequest = vm::dismissCleanup,
                title = { Text("Remove watched videos?") },
                text = {
                    Text(
                        "Remove ${state.entries.size} watched playlist entries from YouTube Watch later? " +
                            "Only entries marked watched or at least 81% complete are selected. ${state.skipped} watched entries without an entry ID will be skipped.",
                    )
                },
                confirmButton = { TextButton(onClick = { vm.removeWatched(state.entries) }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = vm::dismissCleanup) { Text("Cancel") } },
            )
        }

        is WatchedCleanup.Removing -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Removing watched videos") },
                text = { Text("${state.completed} of ${state.total} confirmed") },
                confirmButton = {},
            )
        }

        is WatchedCleanup.Result -> {
            AlertDialog(
                onDismissRequest = vm::dismissCleanup,
                title = { Text("Watch later cleanup") },
                text = { Text(state.message) },
                confirmButton = { TextButton(onClick = vm::dismissCleanup) { Text("OK") } },
            )
        }
    }

    Scaffold(
        topBar = { TubeTopBar((page as? Load.Ready)?.value?.playlist?.title ?: "Playlist", showBack = true) },
    ) { padding ->
        when (val p = page) {
            Load.Loading -> {
                LoadingBox(Modifier.fillMaxSize().padding(padding))
            }

            is Load.Error -> {
                ErrorBox(p.message, Modifier.fillMaxSize().padding(padding), vm::load)
            }

            is Load.Ready -> {
                val playlist = p.value.playlist
                PagedColumn(
                    state = videos,
                    onRefresh = vm::load,
                    onLoadMore = vm.videos::loadMore,
                    onRetry = vm::load,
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
                                        modifier =
                                            Modifier.clickable(enabled = playlist.channel?.id != null) {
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
                                    WatchLaterControls(sort, duration, { sort = it }, { duration = it }, progress, { progress = it })
                                    Text(
                                        "Showing: " + watchLaterSummary(
                                            sort, duration, progress,
                                            creator?.let { id -> creators.firstOrNull { it.id == id }?.name ?: "Selected creator" },
                                            oneShotsOnly,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            oneShotsOnly = !oneShotsOnly
                                            if (oneShotsOnly) creator = null
                                        },
                                        enabled = indexing is PlaylistIndexState.Complete,
                                    ) {
                                        Text(if (oneShotsOnly) "One-shot creators: on" else "One-shot creators: off")
                                    }
                                    if (indexing !is PlaylistIndexState.Complete) {
                                        Text(
                                            "One-shot filtering is unavailable until the full playlist index completes.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    Box(Modifier.padding(top = 8.dp)) {
                                        OutlinedButton(onClick = { creatorExpanded = true }) {
                                            Text(creators.firstOrNull { it.id == creator }?.name ?: "All creators")
                                        }
                                        DropdownMenu(expanded = creatorExpanded, onDismissRequest = { creatorExpanded = false }) {
                                            DropdownMenuItem(text = { Text("All creators") }, onClick = {
                                                creator = null
                                                creatorExpanded =
                                                    false
                                            })
                                            creators.forEach { channel ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text("${channel.name} (${creatorCounts[channel.id] ?: 0})")
                                                    },
                                                    trailingIcon = {
                                                        IconButton(
                                                            onClick = {
                                                                channel.id?.let { id ->
                                                                    scope.launch {
                                                                        vm.settings.update { current ->
                                                                            current.copy(
                                                                                starredWatchLaterCreators =
                                                                                    if (id in
                                                                                        current.starredWatchLaterCreators
                                                                                    ) {
                                                                                        current.starredWatchLaterCreators -
                                                                                            id
                                                                                    } else {
                                                                                        current.starredWatchLaterCreators + id
                                                                                    },
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                        ) {
                                                            val starred = channel.id in settings.starredWatchLaterCreators
                                                            Icon(
                                                                if (starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                                                contentDescription = if (starred) "Unstar ${channel.name}" else "Star ${channel.name}",
                                                            )
                                                        }
                                                    },
                                                    onClick = {
                                                        creator = channel.id
                                                        oneShotsOnly = false
                                                        creatorExpanded = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = vm::loadEntirePlaylist,
                                        enabled = indexing !is PlaylistIndexState.Loading,
                                        modifier = Modifier.padding(top = 8.dp),
                                    ) {
                                        Text(
                                            if (indexing is PlaylistIndexState.Loading) "Refreshing full playlist…" else "Full refresh",
                                        )
                                    }
                                    partialRefreshError?.let { message ->
                                        Text("Recent playlist refresh failed; showing the saved complete index: $message")
                                    }
                                    when (val state = indexing) {
                                        is PlaylistIndexState.Loading -> Text("Indexed ${state.videos} videos across ${state.pages} pages…")
                                        is PlaylistIndexState.Complete -> Text("Indexed all ${state.videos} videos")
                                        is PlaylistIndexState.Error -> Text("Could not index entire playlist: ${state.message}")
                                        PlaylistIndexState.Idle -> Unit
                                    }
                                    OutlinedButton(
                                        onClick = vm::scanWatched,
                                        enabled = cleanup == WatchedCleanup.Idle,
                                        modifier = Modifier.padding(top = 8.dp),
                                    ) { Text("Remove watched videos") }
                                    Text(
                                        "${visibleVideos.size} of ${videos.items.size} loaded videos" +
                                            if (videos.continuation != null) " · scroll to load more" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                    if (visibleVideos.isEmpty() && videos.items.isNotEmpty()) {
                                        Text("No loaded videos match this duration", modifier = Modifier.padding(top = 8.dp))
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
