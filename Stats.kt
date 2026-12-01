package id.gamespace

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.view.Display
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

data class Snapshot(
    val cpu: Int?,
    val ramUsed: Long,
    val ramTotal: Long,
    val tempTenths: Int,
    val battery: Int,
    val hz: Float,
    val gpu: Int? = null,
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
        return Snapshot(cpuPct(), mi.totalMem - mi.availMem, mi.totalMem, temp, level * 100 / scale, hz, gpuPct())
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

    // Sebagian HP (Adreno) membuka file ini; kalau diblokir, GPU tampil "—".
    private fun gpuPct(): Int? = listOf("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "/sys/kernel/gpu/gpu_busy")
        .firstNotNullOfOrNull { path ->
            runCatching { File(path).readText().trim().takeWhile { it.isDigit() }.toInt() }.getOrNull()
        }

    /** Waktu sambung TCP ke DNS Cloudflare, dalam ms. Blocking. */
    fun ping(): Int? = runCatching {
        val t = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 1500) }
        ((System.nanoTime() - t) / 1_000_000).toInt()
    }.getOrNull()

    /** Status panas dari sistem (0 = normal ... 6 = shutdown). Android 10+. */
    fun thermal(c: Context): Int =
        if (Build.VERSION.SDK_INT >= 29) c.getSystemService(PowerManager::class.java).currentThermalStatus else 0

    /** Tutup proses latar yang diizinkan Android, kecuali whitelist dan [keep]. Blocking. Hasil: MB yang bebas. */
    fun cleanRam(c: Context, keep: String? = null): Long {
        val am = c.getSystemService(ActivityManager::class.java)
        fun avail() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val before = avail()
        val skip = Prefs.whitelist(c) + listOfNotNull(keep)
        launcherPackages(c).filter { it !in skip }.forEach { am.killBackgroundProcesses(it) }
        return ((avail() - before) / 1_000_000).coerceAtLeast(0)
    }

    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Event masuk (true) / keluar (false) layar depan sejak [since]. Butuh akses penggunaan. */
    fun usageEvents(c: Context, since: Long): List<Triple<String, Long, Boolean>> {
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(since, System.currentTimeMillis())
        val e = UsageEvents.Event()
        val out = mutableListOf<Triple<String, Long, Boolean>>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> out += Triple(e.packageName, e.timeStamp, true)
                UsageEvents.Event.MOVE_TO_BACKGROUND -> out += Triple(e.packageName, e.timeStamp, false)
            }
        }
        return out
    }
}

data class PlaySession(val pkg: String, val start: Long, val end: Long) {
    val ms: Long get() = end - start
}

/**
 * Pasangkan event masuk/keluar jadi sesi. Jeda < 30 detik digabung (pindah layar di dalam game),
 * sesi < 1 menit dibuang. Event harus urut waktu.
 */
fun buildSessions(events: List<Triple<String, Long, Boolean>>, games: Set<String>): List<PlaySession> {
    val open = mutableMapOf<String, Long>()
    val raw = mutableListOf<PlaySession>()
    for ((pkg, t, fg) in events) {
        if (pkg !in games) continue
        if (fg) open.putIfAbsent(pkg, t) else open.remove(pkg)?.let { raw += PlaySession(pkg, it, t) }
    }
    val merged = mutableListOf<PlaySession>()
    for (s in raw.sortedBy { it.start }) {
        val last = merged.lastOrNull()
        if (last != null && last.pkg == s.pkg && s.start - last.end < 30_000) {
            merged[merged.lastIndex] = last.copy(end = maxOf(last.end, s.end))
        } else {
            merged += s
        }
    }
    return merged.filter { it.ms >= 60_000 }
}

fun formatDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60} j ${m % 60} m" else "$m m"
}
