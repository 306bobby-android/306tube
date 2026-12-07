package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YtDlpProgressTest {
    private val mib = 1L shl 20

    @Test
    fun ignoresLinesWithoutProgress() {
        assertNull(YtDlpProgress(100, true).onLine("[info] abc: Downloading 1 format(s): 136+140"))
    }

    @Test
    fun videoFileLeavesRoomForTheAudio() {
        // 1000 s of audio is guessed at 16 MB, so the 84 MiB video is most of the whole.
        val p = YtDlpProgress(1000, true).onLine("[download]  50.0% of 84.00MiB at 2.00MiB/s ETA 00:21")!!
        val total = 84 * mib + 16_000_000
        assertEquals(total, p.totalBytes)
        assertEquals(42f * mib / total, p.fraction, 0.001f)
        assertEquals(2 * mib, p.bytesPerSecond)
        assertEquals((total - 42 * mib) / (2 * mib), p.etaSeconds)
    }

    @Test
    fun audioFileCarriesOnFromTheVideo() {
        val t = YtDlpProgress(1000, true)
        t.onLine("[download] 100% of 90.00MiB in 00:00:45 at 2.00MiB/s")
        val p = t.onLine("[download]  50.0% of ~ 10.00MiB at 1.00MiB/s ETA 00:05 (frag 2/4)")!!
        assertEquals(100 * mib, p.totalBytes)
        assertEquals(0.95f, p.fraction, 0.001f)
        assertEquals(5L, p.etaSeconds)
    }

    @Test
    fun audioOnlyIsOneFile() {
        val p = YtDlpProgress(1000, false).onLine("[download]  25.0% of 8.00MiB at 512.00KiB/s ETA 00:12")!!
        assertEquals(0.25f, p.fraction, 0.001f)
        assertEquals(12L, p.etaSeconds)
    }

    @Test
    fun speedIsAveragedOverTheLastHalfMinute() {
        val t = YtDlpProgress(1000, false)
        t.onLine("[download]  10.0% of 100.00MiB at 9.00MiB/s ETA 00:10", 0)
        // 10 MiB in 10 s, whatever yt-dlp says about this instant.
        val p = t.onLine("[download]  20.0% of 100.00MiB at 20.00KiB/s ETA 59:59", 10_000)!!
        assertEquals(mib, p.bytesPerSecond)
        assertEquals(80L, p.etaSeconds)
    }

    @Test
    fun unknownSpeedHasNoEta() {
        val p = YtDlpProgress(1000, false).onLine("[download]   0.0% of 8.00MiB at Unknown B/s ETA Unknown")!!
        assertNull(p.etaSeconds)
    }

    @Test
    fun queueEtaScalesQueuedVideosByLength() {
        val current = DownloadProgress(0.5f, 1000, 10, 60_000)
        // 100 bytes per second of video, so 600 s queued is 60 000 bytes: a minute at this speed.
        assertEquals(70L, queueEtaSeconds(current, listOf(200, 400), 60_000, 600))
        assertEquals(10L, queueEtaSeconds(current, emptyList(), 60_000, 600))
        // A video of unknown length counts as an average one.
        assertEquals(70L, queueEtaSeconds(current, listOf(300, null), 60_000, 600))
        assertNull(queueEtaSeconds(null, listOf(200), 60_000, 600))
    }
}
