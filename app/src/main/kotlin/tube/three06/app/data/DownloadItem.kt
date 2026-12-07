package tube.three06.app.data

import tube.three06.innertube.model.Video

data class DownloadItem(
    val video: Video,
    val qualityLabel: String,
    val state: State,
    val percent: Int,
    val bytes: Long,
    val error: String?,
    val bytesPerSecond: Long? = null,
    val etaSeconds: Long? = null,
) {
    enum class State { QUEUED, WAITING_FOR_WIFI, RUNNING, PAUSED, DONE, FAILED }
}

/** "42% · 2.1 MB/s · 40 s left" for a running download. */
fun DownloadItem.progressLine(): String = listOfNotNull(
    "$percent%",
    bytesPerSecond?.let { String.format(java.util.Locale.US, "%.1f MB/s", it / (1L shl 20).toDouble()) },
    etaSeconds?.let { "${timeLeft(it)} left" },
).joinToString(" · ")

fun timeLeft(seconds: Long): String = when {
    seconds < 60 -> "${seconds.coerceAtLeast(1)} s"
    seconds < 600 -> "${seconds / 60} min ${seconds % 60} s"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
}
