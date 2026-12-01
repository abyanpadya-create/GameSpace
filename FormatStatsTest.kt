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

class ProfileTest {
    @Test
    fun roundTrip() {
        val p = Profile(Preset.PERFORMANCE, dnd = true, autoClean = false, brightness = 200)
        assertEquals(p, Profile.decode(p.encode()))
    }

    @Test
    fun badInputGivesDefault() {
        assertEquals(Profile(), Profile.decode(null))
        assertEquals(Profile(), Profile.decode("rusak"))
        assertEquals(Preset.BALANCED, Profile.decode("ANEH|true|true|5").preset)
    }

    @Test
    fun presetDefaults() {
        assertEquals(true, Profile.of(Preset.PERFORMANCE).dnd)
        assertEquals(-1, Profile.of(Preset.BALANCED).brightness)
    }
}

class SessionsTest {
    private val min = 60_000L

    @Test
    fun pairsMergesAndDropsShort() {
        val ev = listOf(
            Triple("game", 0L, true),
            Triple("game", 5 * min, false),
            Triple("game", 5 * min + 10_000, true), // jeda 10 detik: gabung
            Triple("game", 9 * min, false),
            Triple("chat", 9 * min, true), // bukan game
            Triple("game", 20 * min, true),
            Triple("game", 20 * min + 20_000, false), // 20 detik: buang
        )
        assertEquals(listOf(PlaySession("game", 0, 9 * min)), buildSessions(ev, setOf("game")))
    }

    @Test
    fun durationText() {
        assertEquals("5 m", formatDuration(5 * min))
        assertEquals("1 j 30 m", formatDuration(90 * min))
    }
}

class FpsRateTest {
    @Test fun rate() {
        assertEquals(null, rate(-1, 0, 100, 1000))
        assertEquals(60, rate(100, 1000, 160, 2000))
        assertEquals(null, rate(200, 1000, 100, 2000))
    }
}
