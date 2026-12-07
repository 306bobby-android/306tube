package tube.three06.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TransferRateTest {
    @Test
    fun noRateBeforeAFullSecond() {
        val rate = TransferRate(0)
        rate.update(500_000, 900)
        assertEquals(0, rate.bytesPerSecond)
    }

    @Test
    fun firstSampleIsTakenAsIs() {
        val rate = TransferRate(0)
        rate.update(2_000_000, 2000)
        assertEquals(1_000_000, rate.bytesPerSecond)
    }

    @Test
    fun laterSamplesAreSmoothed() {
        val rate = TransferRate(0)
        rate.update(1_000_000, 1000)
        rate.update(1_000_000, 2000)
        assertEquals(700_000, rate.bytesPerSecond)
    }
}
