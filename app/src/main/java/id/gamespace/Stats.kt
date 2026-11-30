package id.gamespace

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.view.Display
import java.io.File

data class Snapshot(
    val cpu: Int?,
    val ramUsed: Long,
    val ramTotal: Long,
    val tempTenths: Int,
    val battery: Int,
    val hz: Float,
) {
    val ramPct: Int get() = if (ramTotal > 0) (ramUsed * 100 / ramTotal).toInt() else 0
}

object Stats {
    fun read(c: Context): Snapshot {
        val am = c.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val bat = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val hz = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).refreshRate
        return Snapshot(cpuPct(), mi.totalMem - mi.availMem, mi.totalMem, temp, level * 100 / scale, hz)
    }

    // shortcut: Android 8+ menutup /proc/stat, jadi "CPU" = clock saat ini dibanding clock maksimum; beban asli butuh root/Shizuku.
    private fun cpuPct(): Int? = runCatching {
        var cur = 0L
        var max = 0L
        File("/sys/devices/system/cpu").listFiles { f -> f.name.matches(Regex("cpu\\d+")) }?.forEach { d ->
            val cf = File(d, "cpufreq/scaling_cur_freq")
            val mf = File(d, "cpufreq/cpuinfo_max_freq")
            if (cf.canRead() && mf.canRead()) {
                cur += cf.readText().trim().toLong()
                max += mf.readText().trim().toLong()
            }
        }
        if (max == 0L) null else (cur * 100 / max).toInt()
    }.getOrNull()

    /** Tutup proses latar yang diizinkan Android. Blocking: panggil di luar main thread. Hasil: MB yang bebas. */
    fun cleanRam(c: Context): Long {
        val am = c.getSystemService(ActivityManager::class.java)
        fun avail() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val before = avail()
        launcherPackages(c).forEach { am.killBackgroundProcesses(it) }
        return ((avail() - before) / 1_000_000).coerceAtLeast(0)
    }
}
