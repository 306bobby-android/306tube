package tube.three06.app.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import tube.three06.app.data.db.DownloadDao
import tube.three06.app.data.db.DownloadEntity
import tube.three06.app.data.ytdlp.YtDlp
import tube.three06.innertube.model.Video
import tube.three06.player.offline.OfflineMedia
import java.io.File

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val dir: File =
        (context.getExternalFilesDir("downloads") ?: File(context.filesDir, "downloads")).apply { mkdirs() }

    private val waitingForWifi = MutableStateFlow<Set<String>>(emptySet())
    val idle = MutableStateFlow(true)
    private var worker: Job? = null

    // lives only while yt-dlp runs, so not worth a column
    private val live = MutableStateFlow<Pair<String, DownloadProgress>?>(null)

    /** What the worker has got through since it last went idle. */
    private data class Run(val finished: Int = 0, val bytes: Long = 0, val seconds: Long = 0)
    private val run = MutableStateFlow(Run())

    val items: Flow<List<DownloadItem>> = combine(dao.observeAll(), live) { rows, live ->
        rows.mapNotNull { row -> row.toItem(live?.takeIf { it.first == row.videoId }?.second) }
    }

    val queue: Flow<DownloadQueue> = combine(dao.observeAll(), live, run) { rows, live, run ->
        val pending = rows.filter { it.state == STATE_QUEUED || it.state == STATE_RUNNING }
        val current = pending.firstOrNull { it.videoId == live?.first }
        val progress = live?.second?.takeIf { current != null }
        val currentSeconds = current?.durationSeconds?.takeIf { it > 0 && progress != null && progress.totalBytes > 0 }
        DownloadQueue(
            finished = run.finished,
            total = run.finished + pending.size,
            etaSeconds = queueEtaSeconds(
                progress,
                pending.filter { it !== current }.map { it.durationSeconds },
                run.bytes + if (currentSeconds != null) progress!!.totalBytes else 0,
                run.seconds + (currentSeconds ?: 0),
            ),
        )
    }

    fun hasDownloadsDir(): Boolean = dir.exists()

    suspend fun start(video: Video, maxHeight: Int) {
        dao.upsert(
            DownloadEntity(
                videoId = video.id,
                videoJson = VideoJson.encode(video),
                maxHeight = maxHeight,
                state = STATE_QUEUED,
                percent = 0,
                videoPath = null,
                audioPath = null,
                durationSeconds = video.durationSeconds,
                error = null,
                createdAt = System.currentTimeMillis(),
            ),
        )
        kick()
    }

    /** Stops yt-dlp but keeps its partial files, so [resume] carries on from where it was. */
    suspend fun pause(videoId: String) {
        val row = dao.byId(videoId) ?: return
        if (row.state != STATE_QUEUED && row.state != STATE_RUNNING) return
        dao.setState(videoId, STATE_PAUSED, row.percent)
        YoutubeDL.getInstance().destroyProcessById(videoId)
        DownloadNotifications.showPaused(context, videoId, VideoJson.decode(row.videoJson)?.title.orEmpty())
    }

    suspend fun resume(videoId: String) {
        val row = dao.byId(videoId)?.takeIf { it.state == STATE_PAUSED } ?: return
        DownloadNotifications.clearPaused(context, videoId)
        dao.setState(videoId, STATE_QUEUED, row.percent)
        kick()
    }

    suspend fun retry(videoId: String) {
        dao.setState(videoId, STATE_QUEUED, 0)
        kick()
    }

    suspend fun remove(videoId: String) {
        DownloadNotifications.clearPaused(context, videoId)
        YoutubeDL.getInstance().destroyProcessById(videoId)
        dao.byId(videoId)?.let { row ->
            listOfNotNull(row.videoPath, row.audioPath).forEach { File(it).delete() }
        }
        dir.listFiles { file -> file.name.startsWith("$videoId.") }?.forEach { it.delete() }
        dao.delete(videoId)
    }

    suspend fun offlineMedia(videoId: String): OfflineMedia? {
        val row = dao.byId(videoId)?.takeIf { it.state == STATE_DONE } ?: return null
        val video = File(row.videoPath.orEmpty()).takeIf { row.videoPath != null && it.exists() }
        val audio = File(row.audioPath.orEmpty()).takeIf { row.audioPath != null && it.exists() }
        if (video == null && audio == null) return null
        return OfflineMedia(
            videoId = videoId,
            title = VideoJson.decode(row.videoJson)?.title,
            durationSeconds = row.durationSeconds,
            videoUri = video?.toURI()?.toString(),
            audioUri = audio?.toURI()?.toString(),
        )
    }

    /** Description yt-dlp saved next to the media; older downloads have none. */
    fun description(videoId: String): String? =
        dir.listFiles { file -> file.name.startsWith("$videoId.") && file.extension == "description" }
            ?.firstOrNull()
            ?.let { runCatching { it.readText() }.getOrNull() }
            ?.takeIf { it.isNotBlank() }

    /** Picks up downloads the process died in the middle of; nothing else restarts them. */
    suspend fun resumeInterrupted() {
        if (dao.nextPending() != null) kick()
    }

    fun kick() {
        if (worker?.isActive == true) return
        idle.value = false
        run.value = Run()
        ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        worker = scope.launch(Dispatchers.IO) {
            try {
                YtDlp.ensureReady(context)
                while (true) {
                    val row = dao.nextPending() ?: break
                    if (settings.current.downloadsWifiOnly && !onUnmeteredNetwork()) {
                        waitingForWifi.value += row.videoId
                        delay(15_000)
                        continue
                    }
                    waitingForWifi.value -= row.videoId
                    run(row)
                }
            } catch (e: Exception) {
                Log.w(TAG, "download worker stopped", e)
            } finally {
                idle.value = true
            }
        }
    }

    private suspend fun run(row: DownloadEntity) {
        dao.setState(row.videoId, STATE_RUNNING, row.percent)
        val request = YoutubeDLRequest("https://www.youtube.com/watch?v=${row.videoId}").apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--no-cache-dir")
            addOption("--write-description")
            addOption("-N", 4)
            addOption("-P", dir.absolutePath)
            // format_id stays in the name so audio-only files can be told apart from video ones
            addOption("-o", "%(id)s.%(format_id)s.%(ext)s")
            addOption("-f", formatSelector(row.maxHeight))
        }
        var lastWrite = 0L
        val tracker = YtDlpProgress(row.durationSeconds, audioFollows = row.maxHeight > 0)
        var last: DownloadProgress? = null
        val result = runCatching {
            YoutubeDL.getInstance().execute(request, row.videoId) { _, _, line ->
                val progress = tracker.onLine(line) ?: return@execute
                last = progress
                val now = System.currentTimeMillis()
                if (now - lastWrite > 500) {
                    lastWrite = now
                    live.value = row.videoId to progress
                    runBlocking { dao.setPercent(row.videoId, (progress.fraction * 100).toInt().coerceIn(0, 100)) }
                }
            }
        }
        live.value = null
        // A paused or removed download didn't finish; it is counted when it does.
        val current = dao.byId(row.videoId)
        if (current != null && current.state != STATE_PAUSED) {
            val seconds = row.durationSeconds?.takeIf { result.isSuccess && it > 0 && (last?.totalBytes ?: 0) > 0 }
            run.value = run.value.let {
                Run(it.finished + 1, it.bytes + if (seconds != null) last!!.totalBytes else 0, it.seconds + (seconds ?: 0))
            }
        }
        result.onFailure { e ->
            Log.w(TAG, "yt-dlp failed for ${row.videoId}", e)
            // Removing or pausing a download kills the process; the row is gone or marked paused then.
            if (current != null && current.state != STATE_PAUSED) {
                dao.setState(
                    row.videoId,
                    STATE_FAILED,
                    0,
                    e.message?.lines()?.lastOrNull { it.isNotBlank() }?.take(200) ?: "yt-dlp failed",
                )
            }
            return
        }

        val files = dir.listFiles { file ->
            file.name.startsWith("${row.videoId}.") && !file.name.endsWith(".part")
        } ?: emptyArray()
        val video = files.firstOrNull { it.extension in VIDEO_EXTENSIONS && !isAudioOnly(it) }
        val audio = files.firstOrNull { it.extension in AUDIO_EXTENSIONS || isAudioOnly(it) }
        if (video == null && audio == null) {
            dao.setState(row.videoId, STATE_FAILED, 0, "yt-dlp produced no files")
            return
        }
        dao.byId(row.videoId)
            ?.copy(
                state = STATE_DONE,
                percent = 100,
                videoPath = video?.absolutePath,
                audioPath = audio?.absolutePath,
                error = null,
            )
            ?.let { dao.upsert(it) }
    }

    private fun isAudioOnly(file: File): Boolean =
        file.nameWithoutExtension.substringAfterLast('.').substringBefore('-') in AUDIO_FORMAT_IDS

    private fun formatSelector(maxHeight: Int): String =
        if (maxHeight <= 0) {
            "ba[ext=m4a]/ba"
        } else {
            "bv*[height<=$maxHeight][vcodec^=avc1]+ba[ext=m4a]/bv*[height<=$maxHeight]+ba/b[height<=$maxHeight]/b"
        }

    private fun onUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun DownloadEntity.toItem(progress: DownloadProgress?): DownloadItem? {
        val video = VideoJson.decode(videoJson) ?: return null
        return DownloadItem(
            video = video,
            qualityLabel = if (maxHeight <= 0) "Audio" else "up to ${maxHeight}p",
            state = when (state) {
                STATE_RUNNING -> DownloadItem.State.RUNNING
                STATE_PAUSED -> DownloadItem.State.PAUSED
                STATE_DONE -> DownloadItem.State.DONE
                STATE_FAILED -> DownloadItem.State.FAILED
                else -> if (videoId in waitingForWifi.value) {
                    DownloadItem.State.WAITING_FOR_WIFI
                } else {
                    DownloadItem.State.QUEUED
                }
            },
            percent = percent,
            bytes = listOfNotNull(videoPath, audioPath).sumOf { File(it).length() },
            error = error,
            bytesPerSecond = progress?.bytesPerSecond?.takeIf { it > 0 && state == STATE_RUNNING },
            etaSeconds = progress?.etaSeconds?.takeIf { state == STATE_RUNNING },
        )
    }

    companion object {
        private const val TAG = "DownloadRepository"
        const val STATE_QUEUED = "queued"
        const val STATE_RUNNING = "running"
        const val STATE_PAUSED = "paused"
        const val STATE_DONE = "done"
        const val STATE_FAILED = "failed"

        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mkv")
        private val AUDIO_EXTENSIONS = setOf("m4a", "opus", "ogg", "mp3", "weba")

        private val AUDIO_FORMAT_IDS = setOf("139", "140", "141", "249", "250", "251", "256", "258")
    }
}
