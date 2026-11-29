package id.gamespace

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatStatsTest {
    @Test
    fun formatsAllFields() {
        val s = formatStats(3_500_000_000, 8_000_000_000, 372, 81, 119.6f)
        assertEquals("RAM     3.5 / 8.0 GB\nSuhu    37.2°C\nBaterai 81%\nLayar   120 Hz", s)
    }
}
