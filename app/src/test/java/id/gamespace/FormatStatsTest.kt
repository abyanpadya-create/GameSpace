package id.gamespace

import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotTest {
    @Test
    fun ramPct() {
        assertEquals(43, Snapshot(null, 3_500_000_000, 8_000_000_000, 0, 0, 60f).ramPct)
        assertEquals(0, Snapshot(null, 1, 0, 0, 0, 60f).ramPct)
    }
}
