package tube.three06.app.data

/** Where one download stands, across every file yt-dlp fetches for it. */
data class DownloadProgress(
    val fraction: Float,
    val bytesPerSecond: Long,
    val etaSeconds: Long?,
    val totalBytes: Long,
)

/**
 * Folds yt-dlp's progress lines into progress for the whole download. A video arrives as a video
 * file and then an audio file, and yt-dlp counts each from 0 to 100% on its own.
 */
class YtDlpProgress(private val durationSeconds: Long?, private val audioFollows: Boolean) {
    private var finishedBytes = 0L
    private var fileBytes = 0L
    private var filePercent = 0f
    private var files = 1
    private val samples = ArrayDeque<Pair<Long, Long>>()

    fun onLine(line: String, nowMs: Long = System.nanoTime() / 1_000_000): DownloadProgress? {
        val percent = PERCENT.find(line)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
        if (percent < filePercent - NEW_FILE_DROP) {
            finishedBytes += fileBytes
            fileBytes = 0
            files++
        }
        filePercent = percent
        SIZE.find(line)?.let { fileBytes = bytes(it.groupValues[1], it.groupValues[2]) }
        val reported = SPEED.find(line)?.let { bytes(it.groupValues[1], it.groupValues[2]) } ?: 0L
        if (fileBytes <= 0) return DownloadProgress(percent / 100f, reported, null, 0)

        // The audio file's size isn't known until the video is done.
        val audioToCome = if (audioFollows && files == 1) (durationSeconds ?: 0) * AUDIO_BYTES_PER_SECOND else 0
        val total = finishedBytes + fileBytes + audioToCome
        val done = finishedBytes + (fileBytes * (percent / 100.0)).toLong()

        // yt-dlp's own speed is near-instant and swings the time left from minutes to hours.
        samples.addLast(nowMs to done)
        while (samples.size > 1 && nowMs - samples.first().first > SPEED_WINDOW_MS) samples.removeFirst()
        val (since, doneThen) = samples.first()
        val speed = if (nowMs - since >= MIN_WINDOW_MS) {
            ((done - doneThen).coerceAtLeast(0) * 1000 / (nowMs - since))
        } else {
            reported
        }
        return DownloadProgress(
            fraction = (done.toFloat() / total).coerceIn(0f, 1f),
            bytesPerSecond = speed,
            etaSeconds = if (speed > 0) (total - done) / speed else null,
            totalBytes = total,
        )
    }

    private fun bytes(number: String, unit: String): Long {
        val scale = when (unit.first()) {
            'K' -> 1L shl 10
            'M' -> 1L shl 20
            'G' -> 1L shl 30
            'T' -> 1L shl 40
            else -> 1L
        }
        return ((number.toDoubleOrNull() ?: 0.0) * scale).toLong()
    }

    companion object {
        // "[download]  42.0% of ~ 10.00MiB at 1.23MiB/s ETA 00:05 (frag 3/40)"
        private val PERCENT = Regex("""\[download]\s+([\d.]+)%""")
        private val SIZE = Regex("""of\s+~?\s*([\d.]+)\s*([KMGT]?i?B)""")
        private val SPEED = Regex("""at\s+([\d.]+)\s*([KMGT]?i?B)/s""")

        // Fragmented downloads estimate their percent and can slip back a little; a new file starts near 0.
        private const val NEW_FILE_DROP = 20f

        private const val SPEED_WINDOW_MS = 30_000L
        private const val MIN_WINDOW_MS = 3_000L

        // YouTube's m4a audio is about 128 kbps.
        private const val AUDIO_BYTES_PER_SECOND = 16_000L
    }
}

/** How far the worker is through everything queued since it last went idle. */
data class DownloadQueue(val finished: Int = 0, val total: Int = 0, val etaSeconds: Long? = null) {
    /** 1-based place of the running download. */
    val position: Int get() = (finished + 1).coerceAtMost(total)
}

/**
 * Time until the queue drains. Sizes of queued videos aren't known, so they are guessed from their
 * length and the bytes per second of video seen so far ([sampleBytes] over [sampleSeconds]).
 */
fun queueEtaSeconds(
    current: DownloadProgress?,
    queuedDurations: List<Long?>,
    sampleBytes: Long,
    sampleSeconds: Long,
): Long? {
    val itemEta = current?.etaSeconds ?: return null
    if (queuedDurations.isEmpty()) return itemEta
    if (current.bytesPerSecond <= 0 || sampleBytes <= 0 || sampleSeconds <= 0) return null
    val known = queuedDurations.filterNotNull().filter { it > 0 }
    if (known.isEmpty()) return null
    val queuedSeconds = known.sum() + (queuedDurations.size - known.size) * known.average()
    return itemEta + (queuedSeconds * sampleBytes / sampleSeconds / current.bytesPerSecond).toLong()
}
