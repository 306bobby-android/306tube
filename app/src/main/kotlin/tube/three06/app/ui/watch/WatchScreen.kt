package tube.three06.app.ui.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import tube.three06.app.ui.common.Avatar
import tube.three06.app.ui.common.ErrorBox
import tube.three06.app.ui.common.ItemView
import tube.three06.app.ui.common.LinkedText
import tube.three06.app.ui.common.Load
import tube.three06.app.ui.common.LoadingBox
import tube.three06.app.ui.common.LoadingRow
import tube.three06.app.ui.common.LocalGraph
import tube.three06.app.ui.common.LocalIsTv
import tube.three06.app.ui.common.LocalWide
import tube.three06.app.ui.common.focusHighlight
import tube.three06.app.ui.common.LocalMessages
import tube.three06.app.ui.common.LocalNavigator
import tube.three06.app.ui.common.LocalPlay
import tube.three06.app.ui.common.LocalVideoMenu
import tube.three06.app.ui.common.Thumb
import tube.three06.app.ui.common.TubeSheet
import tube.three06.app.ui.common.VideoRow
import tube.three06.app.ui.common.avatarUrl
import tube.three06.app.ui.common.formatCount
import tube.three06.app.ui.common.formatDuration
import tube.three06.app.ui.common.formatMillis
import tube.three06.app.ui.common.hidingShorts
import tube.three06.app.ui.common.hidingWatchedAndMixes
import tube.three06.app.ui.common.itemKey
import tube.three06.app.ui.common.shareVideo
import tube.three06.app.ui.common.thumbnailUrl
import tube.three06.app.ui.nav.LocalShell
import tube.three06.innertube.model.Channel
import tube.three06.innertube.model.Comment
import tube.three06.innertube.model.LinkTarget
import tube.three06.innertube.model.LikeStatus
import tube.three06.innertube.model.Playlist
import tube.three06.innertube.model.Video
import tube.three06.innertube.model.VideoDetails
import tube.three06.recommend.WatchEvent

private enum class Sheet { DESCRIPTION, COMMENTS, QUEUE }

/** [player] is placed by this layout: above the list, or above the left column on a wide window. */
@Composable
fun WatchDetails(vm: WatchViewModel, modifier: Modifier = Modifier, player: @Composable (Modifier) -> Unit) {
    val graph = LocalGraph.current
    val playerState by vm.playerState.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()
    val ryd by vm.ryd.collectAsStateWithLifecycle()
    val branding by vm.branding.collectAsStateWithLifecycle()
    val likeStatus by vm.likeStatus.collectAsStateWithLifecycle()
    val subscribed by vm.subscribed.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val related by vm.related.state.collectAsStateWithLifecycle()
    val relatedItems = related.items.hidingShorts().hidingWatchedAndMixes()
    val resumeOffer by graph.overlay.resumeOffer.collectAsStateWithLifecycle()
    val savedDescription by vm.savedDescription.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val play = LocalPlay.current
    val videoMenu = LocalVideoMenu.current
    val messages = LocalMessages.current
    val shell = LocalShell.current
    val context = LocalContext.current
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }

    val current = playerState.current ?: return
    val d = (details as? Load.Ready)?.value
    val title = d?.title ?: current.title
    var showOriginalTitle by remember { mutableStateOf(false) }
    val shownTitle = branding?.title?.takeIf { !showOriginalTitle } ?: title

    when (sheet) {
        Sheet.DESCRIPTION -> d?.let {
            DescriptionSheet(
                d = it,
                onSeek = { seconds -> graph.player.seekTo(seconds * 1000) },
                onDismiss = { sheet = null },
            )
        }
        Sheet.COMMENTS -> CommentsSheet(vm) { sheet = null }
        Sheet.QUEUE -> QueueSheet(vm) { sheet = null }
        null -> {}
    }

    val listState = rememberLazyListState()
    val sideState = rememberLazyListState()
    HoldUpNextWhileScrolling(listState, sideState)

    val wide = LocalWide.current
    val comments by vm.comments.state.collectAsStateWithLifecycle()
    val replies by vm.replies.collectAsStateWithLifecycle()
    if (wide) {
        LaunchedEffect(d?.id, d?.commentsContinuation) {
            if (d?.commentsContinuation != null) vm.loadComments()
        }
    }
    val listPadding = PaddingValues(
        bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )

    val main: LazyListScope.() -> Unit = {
        item("title") {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        shownTitle,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (branding?.title != null) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = if (showOriginalTitle) "Show DeArrow title" else "Show original title",
                            modifier = Modifier
                                .padding(start = 6.dp, top = 2.dp)
                                .size(20.dp)
                                .clickable { showOriginalTitle = !showOriginalTitle },
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    listOfNotNull(
                        d?.viewCountText ?: current.viewCountText,
                        d?.publishedText ?: current.publishedText,
                    ).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (resumeOffer != null) {
                    AssistChip(
                        onClick = {
                            graph.player.seekTo(resumeOffer!!)
                            graph.overlay.resumeOffer.value = null
                        },
                        label = { Text("Resume from ${formatMillis(resumeOffer!!)}") },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        item("actions") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    val likes = d?.likeCount ?: ryd?.likes
                    FilterChip(
                        selected = likeStatus == LikeStatus.LIKE,
                        onClick = {
                            if (signedIn) {
                                vm.setLike(LikeStatus.LIKE, messages)
                            } else {
                                messages("Sign in to like videos")
                            }
                        },
                        label = { Text(likes?.let { formatCount(it) } ?: d?.likeCountText ?: "Like") },
                        leadingIcon = {
                            Icon(
                                if (likeStatus == LikeStatus.LIKE) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = null,
                            )
                        },
                    )
                }
                item {
                    FilterChip(
                        selected = likeStatus == LikeStatus.DISLIKE,
                        onClick = {
                            if (signedIn) {
                                vm.setLike(LikeStatus.DISLIKE, messages)
                            } else {
                                messages("Sign in to dislike videos")
                            }
                        },
                        label = { Text(ryd?.dislikes?.let { formatCount(it) } ?: "Dislike") },
                        leadingIcon = {
                            Icon(
                                if (likeStatus == LikeStatus.DISLIKE) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = null,
                            )
                        },
                    )
                }
                item {
                    var choosing by remember { mutableStateOf(false) }
                    val seconds = playerState.positionMs / 1000
                    val timed = !playerState.isLive && seconds > 0
                    Box {
                        AssistChip(
                            onClick = { if (timed) choosing = true else shareVideo(context, current) },
                            label = { Text("Share") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        )
                        DropdownMenu(choosing, onDismissRequest = { choosing = false }) {
                            DropdownMenuItem(
                                text = { Text("Share video") },
                                onClick = {
                                    choosing = false
                                    shareVideo(context, current)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share at ${formatDuration(seconds)}") },
                                onClick = {
                                    choosing = false
                                    shareVideo(context, current, seconds)
                                },
                            )
                        }
                    }
                }
                item {
                    AssistChip(
                        onClick = { videoMenu(current) },
                        label = { Text("Save") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                    )
                }
                item {
                    AssistChip(
                        onClick = { sheet = Sheet.QUEUE },
                        label = { Text("Queue (${queue.items.size})") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                    )
                }
                item {
                    AssistChip(
                        onClick = { shell.openCast() },
                        label = { Text("Cast") },
                        leadingIcon = { Icon(Icons.Default.Cast, contentDescription = null) },
                    )
                }
            }
        }

        item("channel") {
            val channel = d?.channel ?: current.channel
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(
                    channel?.avatarUrl,
                    40.dp,
                    Modifier.clickable(enabled = channel?.id != null) {
                        channel?.id?.let { navigator.openChannel(it) }
                    },
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(enabled = channel?.id != null) {
                            channel?.id?.let { navigator.openChannel(it) }
                        },
                ) {
                    val others = (d?.collaborators?.size ?: 0) - 1
                    Text(
                        (channel?.name ?: "") + if (others > 0) " and $others more" else "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    channel?.subscriberCountText?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (channel?.id != null) {
                    if (subscribed) {
                        OutlinedButton(onClick = { vm.toggleSubscribe(messages) }) { Text("Subscribed") }
                    } else {
                        Button(onClick = { vm.toggleSubscribe(messages) }) { Text("Subscribe") }
                    }
                }
            }
        }

        item("description") {
            when (val load = details) {
                null, Load.Loading -> LoadingRow()
                is Load.Error -> {
                    val saved = savedDescription
                    if (saved != null) {
                        var expanded by remember(saved) { mutableStateOf(false) }
                        Card(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clickable { expanded = !expanded },
                        ) {
                            Text(
                                saved,
                                Modifier.padding(12.dp),
                                maxLines = if (expanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        ErrorBox(
                            load.message,
                            Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                        ) { vm.load() }
                    }
                }
                is Load.Ready -> Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clickable { sheet = Sheet.DESCRIPTION },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            load.value.description.ifBlank { "No description" },
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (load.value.chapters.isNotEmpty()) {
                            Text(
                                "${load.value.chapters.size} chapters",
                                modifier = Modifier.padding(top = 4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Row(
                            Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "...more",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Icon(
                                Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.height(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (d != null && wide) {
            item("comments-header") {
                Row(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Comments", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (d.commentsContinuation == null) "Comments are turned off" else d.commentCountText ?: "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            when {
                d.commentsContinuation == null -> {}
                comments.error != null && comments.items.isEmpty() -> item("comments-error") {
                    ErrorBox(comments.error!!, Modifier.fillMaxWidth().height(120.dp), vm.comments::load)
                }
                comments.items.isEmpty() && !comments.isEmpty -> item("comments-loading") { LoadingRow() }
                else -> {
                    itemsIndexed(comments.items, key = { _, c -> "comment:${c.id}" }) { _, c ->
                        CommentRow(
                            c,
                            replies[c.id],
                            onLoadReplies = { vm.loadReplies(c) },
                            videoId = d.id,
                            onSeek = { seconds -> graph.player.seekTo(seconds * 1000) },
                        )
                    }
                    if (comments.continuation != null) {
                        item("comments-more") {
                            if (comments.loadingMore) {
                                LoadingRow()
                            } else {
                                TextButton(onClick = vm.comments::loadMore, modifier = Modifier.fillMaxWidth()) {
                                    Text("Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
        if (d != null && !wide) {
            item("comments") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clickable(enabled = d.commentsContinuation != null) { sheet = Sheet.COMMENTS },
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Comments", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (d.commentsContinuation == null) {
                                "Comments are turned off"
                            } else {
                                d.commentCountText ?: ""
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

    }

    val side: LazyListScope.() -> Unit = {
        // The queue has its own sheet behind the Queue chip; this is only YouTube's playlist for the video.
        val panel = d?.playlistPanel?.videos?.takeIf { queue.items.size <= 1 } ?: emptyList()
        if (panel.size > 1) {
            item("panel-header") {
                var expanded by rememberSaveable { mutableStateOf(true) }
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                d?.playlistPanel?.title ?: "Playlist",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "${(d?.playlistPanel?.currentIndex ?: 0) + 1} / ${panel.size}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Icon(
                            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                        )
                    }
                    if (expanded) {
                        Column(Modifier.height(240.dp)) {
                            LazyColumn {
                                itemsIndexed(panel, key = { i, v -> "${v.id}:$i" }) { _, video ->
                                    VideoRow(
                                        video,
                                        onClick = { play.play(video, panel, WatchEvent.Source.PLAYLIST) },
                                        highlighted = video.id == current.id,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item("autoplay") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Up next", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("Autoplay", style = MaterialTheme.typography.labelMedium)
                Switch(
                    checked = playerState.autoplay,
                    onCheckedChange = vm::setAutoplay,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        items(relatedItems, key = { itemKey(it) }) { item ->
            if (wide && item is Video) {
                VideoRow(item, onClick = { play.play(item, source = WatchEvent.Source.RELATED) })
            } else {
                ItemView(item, onClick = { clicked ->
                    when (clicked) {
                        is Video -> play.play(clicked, source = WatchEvent.Source.RELATED)
                        is Channel -> navigator.openChannel(clicked.id)
                        is Playlist -> navigator.openPlaylist(clicked.id)
                        else -> {}
                    }
                })
            }
        }
        if (related.loadingMore) {
            item("related-loading") { LoadingRow() }
        }
        if (related.continuation != null && !related.loadingMore) {
            item("related-more") {
                TextButton(onClick = vm.related::loadMore, modifier = Modifier.fillMaxWidth()) {
                    Text("Show more")
                }
            }
        }
    }

    if (!wide) {
        Column(modifier.fillMaxSize()) {
            player(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            LazyColumn(Modifier.fillMaxSize(), listState, listPadding) {
                main()
                side()
            }
        }
    } else {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val sideWidth = (maxWidth * 0.36f).coerceIn(300.dp, 420.dp)
            // Capped so a landscape tablet keeps room for the description and comments underneath.
            val playerHeight = minOf((maxWidth - sideWidth) * 9f / 16f, maxHeight * 0.6f)
            Row {
                Column(Modifier.weight(1f)) {
                    player(Modifier.fillMaxWidth().height(playerHeight))
                    LazyColumn(Modifier.fillMaxSize(), listState, listPadding) { main() }
                }
                LazyColumn(Modifier.width(sideWidth).fillMaxHeight(), sideState, listPadding) { side() }
            }
        }
    }
}

@Composable
private fun DescriptionSheet(d: VideoDetails, onSeek: (Long) -> Unit, onDismiss: () -> Unit) {
    val listState = rememberLazyListState()
    HoldUpNextWhileScrolling(listState)
    TubeSheet(onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxHeight(0.85f),
            state = listState,
            contentPadding = PaddingValues(16.dp),
        ) {
            item {
                Text(d.title, style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    listOfNotNull(
                        d.viewCountText,
                        d.likeCountText?.let { "$it likes" },
                        d.publishedText,
                    ).forEach {
                        Text(it, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (d.chapters.isNotEmpty()) {
                item {
                    Text(
                        "Chapters",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(d.chapters, key = { it.startSeconds }) { chapter ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSeek(chapter.startSeconds)
                                onDismiss()
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chapter.thumbnails.isNotEmpty()) {
                            Thumb(
                                chapter.thumbnails.maxByOrNull { it.width ?: 0 }?.url,
                                Modifier
                                    .width(96.dp)
                                    .height(54.dp),
                                shape = RoundedCornerShape(6.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(chapter.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                formatDuration(chapter.startSeconds),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Description",
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            item {
                LinkedText(
                    d.description,
                    d.descriptionLinks,
                    currentVideoId = d.id,
                    onSeek = {
                        onSeek(it)
                        onDismiss()
                    },
                    onNavigate = onDismiss,
                )
            }
            if (d.keywords.isNotEmpty()) {
                item {
                    Text(
                        d.keywords.joinToString("  ") { "#$it" },
                        modifier = Modifier.padding(top = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsSheet(vm: WatchViewModel, onDismiss: () -> Unit) {
    TubeSheet(onDismiss) {
        CommentsList(vm, Modifier.fillMaxHeight(0.85f))
    }
}

/** [firstFocus] is attached to the first comment and focused once comments arrive (TV panel). */
@Composable
fun CommentsList(vm: WatchViewModel, modifier: Modifier = Modifier, firstFocus: FocusRequester? = null) {
    val state by vm.comments.state.collectAsStateWithLifecycle()
    val replies by vm.replies.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()
    val videoId = (details as? Load.Ready)?.value?.id
    val player = LocalGraph.current.player
    val listState = rememberLazyListState()
    HoldUpNextWhileScrolling(listState)
    LaunchedEffect(Unit) { vm.loadComments() }
    if (firstFocus != null) {
        LaunchedEffect(state.items.isNotEmpty()) {
            if (state.items.isNotEmpty()) runCatching { firstFocus.requestFocus() }
        }
    }
    Box(modifier) {
        when {
            state.loading && state.items.isEmpty() -> LoadingBox()
            state.error != null && state.items.isEmpty() -> ErrorBox(state.error!!, onRetry = vm.comments::load)
            state.isEmpty -> Text("No comments yet", modifier = Modifier.align(Alignment.Center))
            else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Text(
                        "Comments",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                itemsIndexed(state.items, key = { _, c -> c.id }) { index, c ->
                    CommentRow(
                        c,
                        replies[c.id],
                        onLoadReplies = { vm.loadReplies(c) },
                        videoId = videoId,
                        onSeek = { seconds -> player.seekTo(seconds * 1000) },
                        modifier = if (index == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
                if (state.continuation != null) {
                    item("more") {
                        if (state.loadingMore) {
                            LoadingRow()
                        } else {
                            TextButton(
                                onClick = vm.comments::loadMore,
                                modifier = Modifier.fillMaxWidth().focusHighlight(color = MaterialTheme.colorScheme.onSurface),
                            ) {
                                Text("Load more")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    c: Comment,
    replies: WatchViewModel.Replies?,
    onLoadReplies: () -> Unit,
    videoId: String?,
    onSeek: (Long) -> Unit,
    level: Int = 0,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val canLoadReplies = c.replyCount > 0 && c.repliesContinuation != null && replies == null
    // Comments have nothing to focus, and a D-pad only scrolls by moving focus. On TV each one
    // is a focus stop, and OK opens its replies.
    val tv = LocalIsTv.current
    Column(
        modifier
            .fillMaxWidth()
            .then(if (tv) Modifier.clickable { if (canLoadReplies) onLoadReplies() } else Modifier)
            .padding(start = 16.dp + 32.dp * level, top = 8.dp, end = 16.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Avatar(
                c.author.avatarUrl,
                if (level == 0) 32.dp else 24.dp,
                Modifier.clickable(enabled = !tv && c.author.id != null) {
                    c.author.id?.let { navigator.openChannel(it) }
                },
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.author.name,
                        color = if (c.byOwner) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                    c.publishedText?.let {
                        Text(
                            " · $it",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (c.pinned) {
                        Text(
                            " · Pinned",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                LinkedText(c.text, c.links, currentVideoId = videoId, onSeek = onSeek)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.ThumbUp,
                        contentDescription = null,
                        modifier = Modifier.height(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        " ${c.likeCountText ?: ""}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (c.hearted) {
                        Text(
                            "  ♥ by creator",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (canLoadReplies) {
                    if (tv) {
                        Text(
                            "${c.replyCount} replies",
                            Modifier.padding(top = 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    } else {
                        TextButton(onClick = onLoadReplies, contentPadding = PaddingValues(0.dp)) {
                            Text("${c.replyCount} replies")
                        }
                    }
                }
            }
        }
    }
    if (replies != null) {
        threadReplies(replies.items).forEach { reply ->
            CommentRow(reply.comment, null, {}, videoId, onSeek, level = reply.depth + 1)
        }
        if (replies.loading) {
            LoadingRow()
        } else if (replies.continuation != null) {
            TextButton(onClick = onLoadReplies, modifier = Modifier.padding(start = 48.dp)) {
                Text("Show more replies")
            }
        }
    }
}

private class ThreadedReply(val comment: Comment, val depth: Int)

private const val MAX_REPLY_DEPTH = 2

/**
 * Replies arrive flat and in time order; the leading @mention is the only sign of who answers
 * whom. Each reply goes under the latest earlier reply by the channel it mentions.
 */
private fun threadReplies(replies: List<Comment>): List<ThreadedReply> {
    val latestBy = HashMap<String, Int>()
    val children = HashMap<Int, MutableList<Int>>()
    replies.forEachIndexed { i, reply ->
        val parent = mentionKey(reply)?.let { latestBy[it] } ?: -1
        children.getOrPut(parent) { ArrayList() }.add(i)
        reply.author.id?.let { latestBy[it] = i }
        reply.author.handle?.let { latestBy[it.lowercase()] = i }
    }
    val out = ArrayList<ThreadedReply>(replies.size)
    fun walk(parent: Int, depth: Int) {
        children[parent]?.forEach { i ->
            out.add(ThreadedReply(replies[i], depth))
            walk(i, minOf(depth + 1, MAX_REPLY_DEPTH))
        }
    }
    walk(-1, 0)
    return out
}

// YouTube pads mentions with zero-width and no-break spaces.
private fun Char.isPadding() = isWhitespace() || this == '\u200B'

/** Channel id of the leading mention, or its lowercased handle when the text carries no link. */
private fun mentionKey(c: Comment): String? {
    val lead = c.links.minByOrNull { it.start }
    val target = lead?.target
    if (target is LinkTarget.Channel && c.text.take(lead.start).all { it.isPadding() }) return target.browseId
    val t = c.text.trimStart { it.isPadding() }
    if (!t.startsWith("@")) return null
    val token = t.takeWhile { !it.isPadding() }.trimEnd(',', ':', '.', '!', '?')
    return token.takeIf { it.length > 1 }?.lowercase()
}

/** Keeps the up next countdown paused while any of [states] scrolls, and for a moment after. */
@Composable
private fun HoldUpNextWhileScrolling(vararg states: LazyListState) {
    val player = LocalGraph.current.player
    LaunchedEffect(*states) {
        try {
            snapshotFlow { states.any { it.isScrollInProgress } }.collectLatest { scrolling ->
                if (scrolling) {
                    player.holdUpNext(true)
                } else {
                    delay(5000)
                    player.holdUpNext(false)
                }
            }
        } finally {
            // A sheet dismissed mid-scroll would leave the countdown held.
            player.holdUpNext(false)
        }
    }
}

@Composable
private fun QueueSheet(vm: WatchViewModel, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val queue by vm.queue.collectAsStateWithLifecycle()
    TubeSheet(onDismiss) {
        Text("Queue", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        if (queue.items.isEmpty()) {
            Text(
                "Queue is empty",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxHeight(0.7f),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            itemsIndexed(queue.items, key = { i, v -> "${v.id}:$i" }) { index, video ->
                ListItem(
                    headlineContent = {
                        Text(
                            video.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    modifier = Modifier.clickable { graph.player.playQueue(queue.items, index) },
                    supportingContent = { Text(video.channel?.name ?: "", maxLines = 1) },
                    leadingContent = {
                        Thumb(
                            video.thumbnailUrl,
                            Modifier
                                .width(80.dp)
                                .height(45.dp),
                            durationSeconds = video.durationSeconds,
                            shape = RoundedCornerShape(6.dp),
                        )
                    },
                    trailingContent = {
                        Row {
                            IconButton(
                                onClick = { if (index > 0) graph.player.moveInQueue(index, index - 1) },
                                enabled = index > 0,
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = {
                                    if (index < queue.items.lastIndex) graph.player.moveInQueue(index, index + 1)
                                },
                                enabled = index < queue.items.lastIndex,
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down")
                            }
                            IconButton(onClick = { graph.player.removeFromQueue(index) }) {
                                Icon(Icons.Default.Clear, contentDescription = "Remove")
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (index == queue.currentIndex) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                )
            }
        }
    }
}
