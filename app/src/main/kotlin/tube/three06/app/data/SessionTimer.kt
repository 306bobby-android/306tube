package tube.three06.app.data

/** Tracks time spent in the foreground or actively playing in the background. */
class SessionTimer(
    private val idleGraceMs: Long = IDLE_GRACE_MS,
) {
    private var accumulatedMs = 0L
    private var runningSinceMs: Long? = null
    private var idleSinceMs: Long? = null

    @Synchronized
    fun update(
        nowMs: Long,
        foreground: Boolean,
        playing: Boolean,
        locked: Boolean = false,
    ): Long {
        val active = foreground || playing
        val running = runningSinceMs
        if (running != null) {
            accumulatedMs += (nowMs - running).coerceAtLeast(0L)
            runningSinceMs = if (active) nowMs else null
            if (!active) idleSinceMs = nowMs
        } else if (active) {
            val idleSince = idleSinceMs
            if (idleSince != null && nowMs - idleSince > idleGraceMs) accumulatedMs = 0L
            runningSinceMs = nowMs
            idleSinceMs = null
        }
        if (!active && runningSinceMs == null && idleSinceMs == null) idleSinceMs = nowMs
        return accumulatedMs
    }

    companion object {
        const val IDLE_GRACE_MS = 10 * 60 * 1000L
    }
}
