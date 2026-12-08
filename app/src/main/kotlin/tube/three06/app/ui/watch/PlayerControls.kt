package tube.three06.app.ui.watch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.delay
import tube.three06.app.ui.common.LocalGraph
import tube.three06.app.ui.common.SessionTimerChip
import tube.three06.app.ui.common.LocalIsTv
import tube.three06.app.ui.common.LocalMessages
import tube.three06.app.ui.common.LocalPlaylistChooser
import tube.three06.app.ui.common.Thumb
import tube.three06.app.ui.common.focusHighlight
import tube.three06.app.ui.common.formatMillis
import tube.three06.app.ui.common.thumbnailUrl
import tube.three06.app.ui.nav.LocalShell
import tube.three06.innertube.model.Chapter
import tube.three06.innertube.model.Video
import tube.three06.player.CaptionOption
import tube.three06.player.PlayerController
import tube.three06.player.PlayerState
import tube.three06.player.QualitySelection
import tube.three06.player.SkipSegment

private enum class Menu { NONE, MAIN, QUALITY, SPEED, CAPTIONS }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerControls(
    state: PlayerState,
    controller: PlayerController,
    title: String?,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onPip: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    chapters: List<Chapter> = emptyList(),
    vm: WatchViewModel? = null,
) {
    var visible by remember { mutableStateOf(true) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(Menu.NONE) }
    var seekHint by remember { mutableStateOf<String?>(null) }
    val settings by LocalGraph.current.settings.state.collectAsStateWithLifecycle()
    val shell = LocalShell.current

    val swipe = rememberPlayerSwipe(controller)
    val isTv = LocalIsTv.current
    val swipeEnabled = !isTv && (fullscreen || settings.swipeInPortrait)
    swipe.settings = settings
    swipe.positionMs = state.positionMs
    swipe.durationMs = state.durationMs

    DisposableEffect(swipe, swipeEnabled) {
        if (swipeEnabled) swipe.applySavedBrightness() else swipe.resetBrightness()
        onDispose { swipe.resetBrightness() }
    }

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    var rootFocused by remember { mutableStateOf(false) }
    var keyPresses by remember { mutableIntStateOf(0) }
    val upNextShown = state.upNext != null
    // Likes, comments and related live in the player on TV, which has no details page.
    val tvVm = vm.takeIf { isTv }
    var panel by remember { mutableStateOf(TvPanel.NONE) }
    val panelFocus = remember { FocusRequester() }
    var seekFocused by remember { mutableStateOf(false) }
    val controlsShown = visible && panel == TvPanel.NONE
    var chaptersOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val overlayState = LocalGraph.current.overlay
    val resumeOffer by overlayState.resumeOffer.collectAsStateWithLifecycle()
    val resumeShown = isTv && resumeOffer != null
    val popupOpen = menu != Menu.NONE || chaptersOpen || saving

    LaunchedEffect(visible, state.isPlaying, popupOpen, keyPresses, panel) {
        if (visible && state.isPlaying && !popupOpen && panel == TvPanel.NONE) {
            delay(if (isTv) 5000 else 3500)
            visible = false
        }
    }
    if (isTv) {
        // Whatever was focused before the player opened is now underneath it.
        LaunchedEffect(Unit) { if (!resumeShown) runCatching { playFocus.requestFocus() } }
        // Hiding the controls or the up-next card removes the focused button; park focus on the
        // root so keys keep arriving. Outside fullscreen, don't pull focus out of the details pane.
        LaunchedEffect(controlsShown, upNextShown, resumeShown, panel) {
            if (upNextShown || resumeShown || !(fullscreen || hasFocus)) return@LaunchedEffect
            runCatching { (if (controlsShown) playFocus else rootFocus).requestFocus() }
        }
        BackHandler(enabled = fullscreen && visible) { visible = false }
    }

    fun seekStep(deltaMs: Long) {
        controller.seekBy(deltaMs)
        seekHint = if (deltaMs < 0) "-10 s" else "+10 s"
    }

    fun onKey(key: Key): Boolean {
        keyPresses++
        when (key) {
            Key.MediaPlayPause -> controller.togglePlayPause()
            Key.MediaPlay -> controller.resume()
            Key.MediaPause -> controller.pause()
            Key.MediaFastForward -> seekStep(10_000)
            Key.MediaRewind -> seekStep(-10_000)
            Key.MediaNext -> controller.next()
            Key.MediaPrevious -> controller.previous()
            else -> {
                if (panel != TvPanel.NONE) {
                    val leaving = (panel == TvPanel.RELATED && key == Key.DirectionUp) ||
                        (panel != TvPanel.RELATED && key == Key.DirectionLeft)
                    if (leaving) {
                        panel = TvPanel.NONE
                        visible = true
                        return true
                    }
                    // Root only holds focus while the panel is still loading its content.
                    if (!rootFocused) return false
                    runCatching { panelFocus.requestFocus() }
                    return true
                }
                if (tvVm != null && visible && seekFocused && key == Key.DirectionDown) {
                    panel = TvPanel.RELATED
                    return true
                }
                // Only the bare player takes D-pad keys; a focused control handles its own.
                if (!rootFocused) return false
                when (key) {
                    Key.DirectionLeft -> seekStep(-10_000)
                    Key.DirectionRight -> seekStep(10_000)
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionUp, Key.DirectionDown -> {
                        visible = true
                        runCatching { playFocus.requestFocus() }
                    }
                    else -> return false
                }
            }
        }
        return true
    }

    // Left/Right off the end of a row would otherwise jump to whatever is nearest in another row.
    val rowFocus = if (!isTv) {
        Modifier
    } else {
        Modifier
            .focusProperties {
                exit = { direction ->
                    if (direction == FocusDirection.Left || direction == FocusDirection.Right) {
                        FocusRequester.Cancel
                    } else {
                        FocusRequester.Default
                    }
                }
            }
            .focusGroup()
    }

    val tvKeys = if (!isTv) {
        Modifier
    } else {
        Modifier
            .onFocusChanged {
                hasFocus = it.hasFocus
                rootFocused = it.isFocused
            }
            // Everything under a fullscreen player is still composed and focusable.
            .focusProperties { exit = { if (fullscreen) FocusRequester.Cancel else FocusRequester.Default } }
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Back) {
                    // Left to the system, the first Back only clears focus.
                    if (event.type == KeyEventType.KeyUp) {
                        when {
                            panel != TvPanel.NONE -> {
                                panel = TvPanel.NONE
                                visible = true
                            }
                            fullscreen && visible -> visible = false
                            else -> onCollapse()
                        }
                    }
                    true
                } else {
                    event.type == KeyEventType.KeyDown && onKey(event.key)
                }
            }
            .focusable()
    }
    LaunchedEffect(seekHint) {
        val hint = seekHint
        if (hint != null) {
            // Also carries messages like "Sign in to like videos" on TV.
            delay(if (hint.length > 8) 2500 else 700)
            seekHint = null
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .then(tvKeys)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        val third = size.width / 3f
                        if (offset.x < third) {
                            controller.seekBy(-10_000)
                            seekHint = "-10 s"
                        } else if (offset.x > 2 * third) {
                            controller.seekBy(10_000)
                            seekHint = "+10 s"
                        } else {
                            controller.togglePlayPause()
                        }
                    },
                    onTap = { visible = !visible },
                )
            }
            .playerSwipe(swipe, swipeEnabled),
    ) {
        SwipeIndicatorView(swipe, Modifier.align(Alignment.Center))

        seekHint?.let {
            Text(
                it,
                Modifier
                    // Clear of the transport buttons when they are showing.
                    .align(if (controlsShown) Alignment.TopCenter else Alignment.Center)
                    .padding(top = if (controlsShown) 72.dp else 0.dp)
                    .background(Color(0x99000000), MaterialTheme.shapes.small)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (state.status == PlayerState.Status.BUFFERING || state.status == PlayerState.Status.RESOLVING) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Color.White)
        }

        val error = state.error
        if (state.status == PlayerState.Status.ERROR && error != null) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .background(Color(0xDD000000), MaterialTheme.shapes.medium)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Playback failed", color = Color.White, style = MaterialTheme.typography.titleSmall)
                Text(
                    error.message,
                    Modifier.padding(top = 6.dp),
                    color = Color(0xDDFFFFFF),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 4,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (error.recoverable) {
                    TextButton(onClick = controller::resume) { Text("Retry", color = Color.White) }
                }
            }
        }

        state.upNext?.let { next ->
            UpNextCard(
                video = next,
                startsAtMillis = state.upNextAtMillis,
                totalMillis = state.autoplayCountdownMs,
                paused = state.upNextPaused,
                onPlay = controller::playUpNext,
                onCancel = controller::cancelUpNext,
                modifier = Modifier.align(Alignment.Center),
                grabFocus = isTv && (fullscreen || hasFocus),
            )
        }

        AnimatedVisibility(controlsShown, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(4.dp).then(rowFocus),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCollapse, modifier = Modifier.focusHighlight()) {
                        Icon(Icons.Default.KeyboardArrowDown, "Collapse", tint = Color.White)
                    }
                    if (fullscreen && title != null) {
                        Text(
                            title,
                            Modifier.weight(1f),
                            color = Color.White,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    SessionTimerChip(Modifier.padding(horizontal = 4.dp), overVideo = true)
                    val current = state.current
                    if (tvVm != null && current != null) {
                        IconButton(onClick = { panel = TvPanel.DESCRIPTION }, modifier = Modifier.focusHighlight()) {
                            Icon(Icons.Outlined.Info, "Description", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                tvVm.setAutoplay(!state.autoplay)
                                seekHint = if (state.autoplay) "Autoplay off" else "Autoplay on"
                            },
                            modifier = Modifier.focusHighlight(),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistPlay,
                                if (state.autoplay) "Autoplay off" else "Autoplay on",
                                tint = if (state.autoplay) MaterialTheme.colorScheme.primary else Color(0xB3FFFFFF),
                            )
                        }
                        IconButton(onClick = { saving = true }, modifier = Modifier.focusHighlight()) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Save to playlist", tint = Color.White)
                        }
                        if (saving) {
                            // The app's snackbar is hidden under a fullscreen player.
                            CompositionLocalProvider(LocalMessages provides { seekHint = it }) {
                                LocalPlaylistChooser(current) { saving = false }
                            }
                        }
                    }
                    if (state.captions.isNotEmpty()) {
                        val on = state.selectedCaption != null
                        IconButton(
                            onClick = { controller.setCaptions(if (on) null else defaultCaption(state.captions)) },
                            modifier = Modifier.focusHighlight(),
                        ) {
                            Icon(
                                Icons.Default.ClosedCaption,
                                if (on) "Captions off" else "Captions on",
                                tint = if (on) MaterialTheme.colorScheme.primary else Color(0xB3FFFFFF),
                            )
                        }
                    }
                    if (!isTv) {
                        IconButton(onClick = shell::openCast) {
                            Icon(
                                if (shell.casting) Icons.Default.CastConnected else Icons.Default.Cast,
                                "Cast",
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = onPip) {
                            Icon(Icons.Default.PictureInPictureAlt, "Picture in picture", tint = Color.White)
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = Menu.MAIN }, modifier = Modifier.focusHighlight()) {
                            Icon(Icons.Default.MoreVert, "Options", tint = Color.White)
                        }
                        SettingsMenu(menu, state, controller) { menu = it }
                    }
                }

                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = controller::previous, modifier = Modifier.size(48.dp).focusHighlight()) {
                        Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(36.dp), tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            if (state.status == PlayerState.Status.ENDED) {
                                controller.seekTo(0)
                                controller.resume()
                            } else {
                                controller.togglePlayPause()
                            }
                        },
                        modifier = Modifier.size(64.dp).focusRequester(playFocus).focusHighlight(),
                    ) {
                        val icon = when {
                            state.status == PlayerState.Status.ENDED -> Icons.Default.Replay
                            state.isPlaying -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        }
                        // The spinner occupies the centre while buffering.
                        if (state.status != PlayerState.Status.BUFFERING && state.status != PlayerState.Status.RESOLVING) {
                            Icon(icon, "Play/pause", Modifier.size(52.dp), tint = Color.White)
                        }
                    }
                    IconButton(onClick = controller::next, modifier = Modifier.size(48.dp).focusHighlight()) {
                        Icon(Icons.Default.SkipNext, "Next", Modifier.size(36.dp), tint = Color.White)
                    }
                }

                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 8.dp)) {
                    Row(rowFocus, verticalAlignment = Alignment.CenterVertically) {
                        val shown = scrubMs ?: state.positionMs
                        val adjusted = if (settings.adjustedDuration && settings.sponsorBlock) {
                            adjustedDurationMs(state.durationMs, state.segments)
                                .takeIf { it < state.durationMs }?.let { " (${formatMillis(it)})" } ?: ""
                        } else {
                            ""
                        }
                        Text(
                            if (state.isLive) "LIVE" else "${formatMillis(shown)} / ${formatMillis(state.durationMs)}$adjusted",
                            Modifier.padding(start = 8.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        val chapter = chapters.lastOrNull { it.startSeconds * 1000 <= shown }
                        Box(Modifier.weight(1f).padding(start = 4.dp), contentAlignment = Alignment.CenterStart) {
                            if (isTv && chapters.isNotEmpty()) {
                                TextButton(onClick = { chaptersOpen = true }, modifier = Modifier.focusHighlight()) {
                                    Text(
                                        chapter?.title ?: "Chapters",
                                        Modifier.weight(1f, fill = false),
                                        color = Color.White,
                                        overflow = TextOverflow.Ellipsis,
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    Icon(Icons.Default.ArrowDropDown, null, tint = Color.White)
                                }
                                DropdownMenu(expanded = chaptersOpen, onDismissRequest = { chaptersOpen = false }) {
                                    chapters.forEach { c ->
                                        MenuChoice("${formatMillis(c.startSeconds * 1000)}  ${c.title}", c == chapter) {
                                            controller.seekTo(c.startSeconds * 1000)
                                            chaptersOpen = false
                                        }
                                    }
                                }
                            } else if (chapter != null) {
                                Text(
                                    " · ${chapter.title}",
                                    color = Color(0xDDFFFFFF),
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        if (tvVm != null) {
                            TvPlayerActions(tvVm, onComments = { panel = TvPanel.COMMENTS }, onMessage = { seekHint = it })
                        }
                        if (state.availableQualities.isNotEmpty() && !state.isLive) {
                            QualityButton(state, controller)
                        }
                        if (!isTv) {
                            IconButton(onClick = onToggleFullscreen, modifier = Modifier.focusHighlight()) {
                                Icon(
                                    if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    "Fullscreen",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    SeekBar(
                        positionMs = state.positionMs,
                        bufferedMs = state.bufferedPositionMs,
                        durationMs = state.durationMs,
                        onSeek = controller::seekTo,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        segments = state.segments,
                        chapters = chapters,
                        onScrub = { scrubMs = it },
                        keySeek = isTv,
                        onFocus = { seekFocused = it },
                    )
                }
            }
        }

        if (tvVm != null) {
            AnimatedVisibility(
                panel == TvPanel.RELATED,
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                TvRelatedTray(tvVm, panelFocus, onPicked = {
                    panel = TvPanel.NONE
                    visible = false
                })
            }
            AnimatedVisibility(
                panel == TvPanel.COMMENTS,
                Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
            ) {
                TvCommentsPanel(tvVm, panelFocus)
            }
            AnimatedVisibility(
                panel == TvPanel.DESCRIPTION,
                Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
            ) {
                TvDescriptionPanel(tvVm, panelFocus)
            }
        }

        val offer = resumeOffer
        if (isTv && offer != null) {
            val resumeFocus = remember { FocusRequester() }
            LaunchedEffect(offer) {
                runCatching { resumeFocus.requestFocus() }
                delay(5000)
                overlayState.resumeOffer.value = null
            }
            Button(
                onClick = {
                    controller.seekTo(offer)
                    overlayState.resumeOffer.value = null
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 96.dp)
                    .focusRequester(resumeFocus),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                Text("Resume from ${formatMillis(offer)}")
            }
        }
    }
}

private fun defaultCaption(options: List<CaptionOption>): String {
    val language = Locale.getDefault().language
    val matching = options.filter { it.languageCode.substringBefore('-') == language }
    val pick = matching.firstOrNull { !it.autoGenerated }
        ?: matching.firstOrNull()
        ?: options.firstOrNull { !it.autoGenerated }
        ?: options.first()
    return pick.languageCode
}

@Composable
private fun UpNextCard(
    video: Video,
    startsAtMillis: Long,
    totalMillis: Long,
    paused: Boolean,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    grabFocus: Boolean = false,
) {
    val playNow = remember { FocusRequester() }
    if (grabFocus) LaunchedEffect(Unit) { runCatching { playNow.requestFocus() } }
    var remaining by remember(startsAtMillis) {
        mutableLongStateOf((startsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L))
    }
    LaunchedEffect(startsAtMillis) {
        while (remaining > 0) {
            delay(100)
            remaining = (startsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        }
    }
    Column(
        modifier
            .background(Color(0xDD000000), MaterialTheme.shapes.medium)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (paused) "Up next · paused while you browse" else "Up next",
            color = Color(0xB3FFFFFF),
            style = MaterialTheme.typography.labelMedium,
        )
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.pointerInput(Unit) { detectTapGestures { onPlay() } },
                contentAlignment = Alignment.Center,
            ) {
                Thumb(video.thumbnailUrl, Modifier.width(96.dp).height(54.dp), shape = RoundedCornerShape(6.dp))
                CircularProgressIndicator(
                    progress = { if (paused || totalMillis <= 0) 0f else 1f - remaining.toFloat() / totalMillis },
                    modifier = Modifier.size(36.dp),
                    color = Color.White,
                    trackColor = Color(0x55FFFFFF),
                )
                Icon(Icons.Default.PlayArrow, "Play now", Modifier.size(22.dp), tint = Color.White)
            }
            Column(Modifier.padding(start = 12.dp).width(170.dp)) {
                Text(
                    video.title,
                    color = Color.White,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium,
                )
                video.channel?.name?.let {
                    Text(it, color = Color(0xB3FFFFFF), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onCancel, modifier = Modifier.focusHighlight(CircleShape)) {
                Text("Cancel", color = Color.White)
            }
            TextButton(onClick = onPlay, modifier = Modifier.focusRequester(playNow).focusHighlight(CircleShape)) {
                Text("Play now", color = Color.White)
            }
        }
    }
}

private fun autoLabel(state: PlayerState): String =
    if (state.activeHeight > 0) "Auto (${state.activeHeight}p)" else "Auto"

private fun qualityLabel(state: PlayerState): String = when (val q = state.quality) {
    QualitySelection.Auto -> autoLabel(state)
    is QualitySelection.Height -> "${q.maxHeight}p"
}

@Composable
private fun QualityButton(state: PlayerState, controller: PlayerController) {
    var open by remember { mutableStateOf(false) }
    val label = qualityLabel(state)
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.focusHighlight()) {
            Icon(Icons.Default.HighQuality, null, Modifier.size(18.dp), tint = Color.White)
            Text(" $label", color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuChoice(autoLabel(state), state.quality == QualitySelection.Auto) {
                controller.setQuality(QualitySelection.Auto)
                open = false
            }
            state.availableQualities.distinctBy { it.height }.sortedByDescending { it.height }.forEach { option ->
                MenuChoice(option.label, (state.quality as? QualitySelection.Height)?.maxHeight == option.height) {
                    controller.setQuality(QualitySelection.Height(option.height))
                    open = false
                }
            }
        }
    }
}

@Composable
private fun SettingsMenu(menu: Menu, state: PlayerState, controller: PlayerController, setMenu: (Menu) -> Unit) {
    // Closing sets the menu to NONE; keep drawing the last page or the popup empties mid-animation.
    var page by remember { mutableStateOf(menu) }
    if (menu != Menu.NONE) page = menu
    // Not a DropdownMenu: that one only fades out, and this should close back into its button.
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = menu != Menu.NONE
    if (!visible.currentState && !visible.targetState) return
    val origin = TransformOrigin(1f, 0f)
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(LocalDensity.current) { 48.dp.roundToPx() }),
        onDismissRequest = { setMenu(Menu.NONE) },
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.6f, transformOrigin = origin),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.6f, transformOrigin = origin),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 3.dp,
            ) {
                Column(
                    Modifier
                        .width(IntrinsicSize.Max)
                        .widthIn(min = 112.dp, max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                ) {
                    SettingsMenuPage(page, state, controller, setMenu)
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuPage(page: Menu, state: PlayerState, controller: PlayerController, setMenu: (Menu) -> Unit) {
    when (page) {
        Menu.MAIN -> {
            DropdownMenuItem(
                text = { Text("Quality · ${qualityLabel(state)}") },
                onClick = { setMenu(Menu.QUALITY) },
                leadingIcon = { Icon(Icons.Default.HighQuality, null) },
            )
            DropdownMenuItem(
                text = { Text("Speed · ${state.speed}x") },
                onClick = { setMenu(Menu.SPEED) },
                leadingIcon = { Icon(Icons.Default.Speed, null) },
            )
            DropdownMenuItem(
                text = {
                    val current = state.captions.firstOrNull { it.languageCode == state.selectedCaption }
                    // Track names such as "Bangla (auto-generated)" wrapped onto a second line.
                    val name = current?.name?.replace(" (auto-generated)", " (auto)") ?: "Off"
                    Text("Captions · $name", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                onClick = { setMenu(Menu.CAPTIONS) },
                leadingIcon = { Icon(Icons.Default.ClosedCaption, null) },
            )
            DropdownMenuItem(
                text = { Text(if (state.audioOnly) "Audio only · On" else "Audio only · Off") },
                onClick = {
                    controller.setAudioOnly(!state.audioOnly)
                    setMenu(Menu.NONE)
                },
                leadingIcon = { Icon(Icons.Default.Headphones, null) },
            )
        }
        Menu.QUALITY -> {
            MenuChoice(autoLabel(state), state.quality == QualitySelection.Auto) {
                controller.setQuality(QualitySelection.Auto)
                setMenu(Menu.NONE)
            }
            state.availableQualities.distinctBy { it.height }.sortedByDescending { it.height }.forEach { option ->
                MenuChoice(option.label, (state.quality as? QualitySelection.Height)?.maxHeight == option.height) {
                    controller.setQuality(QualitySelection.Height(option.height))
                    setMenu(Menu.NONE)
                }
            }
        }
        Menu.SPEED -> listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
            MenuChoice("${speed}x", state.speed == speed) {
                controller.setSpeed(speed)
                setMenu(Menu.NONE)
            }
        }
        Menu.CAPTIONS -> {
            MenuChoice("Off", state.selectedCaption == null) {
                controller.setCaptions(null)
                setMenu(Menu.NONE)
            }
            state.captions.forEach { option ->
                MenuChoice(
                    if (option.autoGenerated) "${option.name} (auto)" else option.name,
                    state.selectedCaption == option.languageCode,
                ) {
                    controller.setCaptions(option.languageCode)
                    setMenu(Menu.NONE)
                }
            }
        }
        Menu.NONE -> {}
    }
}

@Composable
private fun MenuChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        trailingIcon = if (selected) {
            { Icon(Icons.Default.Check, null) }
        } else {
            null
        },
    )
}

@Composable
fun SeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    segments: List<SkipSegment> = emptyList(),
    chapters: List<Chapter> = emptyList(),
    onScrub: (Long?) -> Unit = {},
    keySeek: Boolean = false,
    onFocus: (Boolean) -> Unit = {},
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var focused by remember { mutableStateOf(false) }
    val keys = if (!keySeek) {
        Modifier
    } else {
        Modifier
            .onFocusChanged {
                focused = it.isFocused
                onFocus(it.isFocused)
            }
            .onKeyEvent { event ->
                val delta = when (event.key) {
                    Key.DirectionLeft -> -10_000L
                    Key.DirectionRight -> 10_000L
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && durationMs > 0) {
                    onSeek((positionMs + delta).coerceIn(0L, durationMs))
                }
                true
            }
            .focusable()
    }

    fun scrubTo(fraction: Float) {
        dragFraction = fraction
        if (durationMs > 0) onScrub((fraction * durationMs).toLong())
    }

    val played = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val buffered = if (durationMs > 0) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val accent = MaterialTheme.colorScheme.primary

    Canvas(
        modifier
            .height(24.dp)
            .then(keys)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0) {
                        onSeek((offset.x / size.width * durationMs).toLong().coerceIn(0L, durationMs))
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { scrubTo((it.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = {
                        dragFraction?.let { if (durationMs > 0) onSeek((it * durationMs).toLong()) }
                        dragFraction = null
                        onScrub(null)
                    },
                    onDragCancel = {
                        dragFraction = null
                        onScrub(null)
                    },
                ) { change, _ ->
                    scrubTo((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
    ) {
        val cy = size.height / 2
        val stroke = 3.dp.toPx()
        drawLine(Color(0x55FFFFFF), Offset(0f, cy), Offset(size.width, cy), stroke, StrokeCap.Round)
        drawLine(Color(0x99FFFFFF), Offset(0f, cy), Offset(size.width * buffered, cy), stroke, StrokeCap.Round)
        drawLine(accent, Offset(0f, cy), Offset(size.width * played, cy), stroke, StrokeCap.Round)
        if (durationMs > 0) {
            segments.forEach { segment ->
                val start = size.width * (segment.startMs / durationMs.toFloat()).coerceIn(0f, 1f)
                val end = size.width * (segment.endMs / durationMs.toFloat()).coerceIn(0f, 1f)
                if (end > start) {
                    drawLine(
                        sponsorBlockColor(segment.category).copy(alpha = if (segment.skip) 0.95f else 0.5f),
                        Offset(start, cy),
                        Offset(end, cy),
                        stroke,
                    )
                }
            }
            chapters.forEach { chapter ->
                if (chapter.startSeconds > 0) {
                    val x = size.width * (chapter.startSeconds * 1000f / durationMs).coerceIn(0f, 1f)
                    drawLine(Color(0xCC000000), Offset(x, cy - stroke), Offset(x, cy + stroke), 2.dp.toPx())
                }
            }
        }
        drawCircle(
            accent,
            (if (focused) 11.dp else if (dragFraction != null) 8.dp else 6.dp).toPx(),
            Offset(size.width * played, cy),
        )
    }
}

fun sponsorBlockColor(category: String): Color = when (category) {
    "sponsor" -> Color(0xFF00D400)
    "selfpromo" -> Color(0xFFFFFF00)
    "interaction" -> Color(0xFFCC00FF)
    "intro" -> Color(0xFF00FFFF)
    "outro" -> Color(0xFF0202ED)
    "preview" -> Color(0xFF008FD6)
    "music_offtopic" -> Color(0xFFFF9900)
    "filler" -> Color(0xFF7300FF)
    "poi_highlight" -> Color(0xFFFF1684)
    else -> Color(0xFFBBBBBB)
}
