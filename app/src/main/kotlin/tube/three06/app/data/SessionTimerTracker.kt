package tube.three06.app.data

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import tube.three06.app.di.AppGraph

/** Process-lifetime owner for the timer; UI disposal must not stop background-playback accounting. */
class SessionTimerTracker private constructor(
    private val graph: AppGraph,
) {
    private val timer = SessionTimer()
    private val mutableElapsed = MutableStateFlow(0L)
    val elapsed: StateFlow<Long> = mutableElapsed

    init {
        graph.scope.launch {
            val keyguard = graph.context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            while (true) {
                val locked = keyguard.isDeviceLocked
                val foreground =
                    ProcessLifecycleOwner
                        .get()
                        .lifecycle.currentState
                        .isAtLeast(Lifecycle.State.STARTED) && !locked
                mutableElapsed.value =
                    timer.update(
                        nowMs = SystemClock.elapsedRealtime(),
                        foreground = foreground,
                        playing = graph.player.state.value.isPlaying,
                        locked = locked,
                    )
                delay(TICK_MS)
            }
        }
    }

    companion object {
        private const val TICK_MS = 1_000L

        @Volatile private var instance: SessionTimerTracker? = null

        fun get(graph: AppGraph): SessionTimerTracker =
            instance ?: synchronized(this) {
                instance ?: SessionTimerTracker(graph).also { instance = it }
            }
    }
}
