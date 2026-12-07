package tube.three06.app.data

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tube.three06.player.PlayerController

/** Adds up time in use; a gap longer than [idleResetMs] starts a new session. */
internal class SessionClock(private val idleResetMs: Long = 10 * 60_000L) {
    var elapsedMs = 0L
        private set
    private var lastMs = 0L
    private var wasActive = false
    private var idleSinceMs: Long? = null

    fun tick(nowMs: Long, active: Boolean): Long {
        if (active) {
            val idleSince = idleSinceMs
            if (idleSince != null && nowMs - idleSince > idleResetMs) elapsedMs = 0L
            if (wasActive) elapsedMs += (nowMs - lastMs).coerceAtLeast(0L)
            idleSinceMs = null
        } else if (idleSinceMs == null) {
            idleSinceMs = nowMs
        }
        lastMs = nowMs
        wasActive = active
        return elapsedMs
    }
}

/**
 * Time spent with the app on screen or playing in the background. Past the chosen limit the
 * player stops moving on to the next video, like a sleep timer.
 */
class SessionTimer(
    private val settings: SettingsRepository,
    private val player: PlayerController,
    scope: CoroutineScope,
) {
    @Volatile
    var foreground = false

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        scope.launch {
            settings.flow.map { it.sessionTimer || it.sessionStopAutoplayMinutes > 0 }
                .distinctUntilChanged()
                .collectLatest { enabled -> if (enabled) run() }
        }
    }

    private suspend fun run() {
        val clock = SessionClock()
        var stopped = false
        try {
            while (true) {
                val elapsed = clock.tick(SystemClock.elapsedRealtime(), foreground || player.state.value.isPlaying)
                _elapsedMs.value = elapsed
                val limit = settings.current.sessionStopAutoplayMinutes * 60_000L
                val over = limit > 0 && elapsed >= limit
                if (over != stopped) {
                    stopped = over
                    player.setAutoAdvance(!over)
                    if (over) _messages.tryEmit("Session limit reached. Playback will stop after this video.")
                }
                delay(1_000)
            }
        } finally {
            player.setAutoAdvance(true)
            _elapsedMs.value = 0L
        }
    }
}
