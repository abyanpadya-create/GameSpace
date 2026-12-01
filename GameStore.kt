package id.gamespace

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable

data class AppInfo(val pkg: String, val label: String, val icon: Drawable, val isGame: Boolean)

fun launcherPackages(c: Context): List<String> =
    c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != c.packageName }

fun installedApps(c: Context): List<AppInfo> {
    val pm = c.packageManager
    return launcherPackages(c).map { pkg ->
        val ai = pm.getApplicationInfo(pkg, 0)
        AppInfo(pkg, ai.loadLabel(pm).toString(), ai.loadIcon(pm), ai.category == ApplicationInfo.CATEGORY_GAME)
    }.sortedBy { it.label.lowercase() }
}

enum class Preset(val label: String) { SAVER("Hemat"), BALANCED("Seimbang"), PERFORMANCE("Performa") }

/** Pengaturan per game. brightness: 0..255, atau -1 = kecerahan tidak dikunci. */
data class Profile(
    val preset: Preset = Preset.BALANCED,
    val dnd: Boolean = false,
    val autoClean: Boolean = true,
    val brightness: Int = -1,
) {
    fun encode() = "${preset.name}|$dnd|$autoClean|$brightness"

    companion object {
        fun decode(s: String?): Profile {
            val p = s?.split("|")?.takeIf { it.size == 4 } ?: return Profile()
            val preset = Preset.entries.firstOrNull { it.name == p[0] } ?: Preset.BALANCED
            return Profile(preset, p[1].toBoolean(), p[2].toBoolean(), p[3].toIntOrNull() ?: -1)
        }

        /** Isi bawaan tiap preset. Yang bisa diatur aplikasi biasa: Jangan Ganggu, bersihkan memori, kecerahan. */
        fun of(preset: Preset) = when (preset) {
            Preset.SAVER -> Profile(preset, dnd = false, autoClean = false, brightness = 90)
            Preset.BALANCED -> Profile(preset, dnd = false, autoClean = true, brightness = -1)
            Preset.PERFORMANCE -> Profile(preset, dnd = true, autoClean = true, brightness = 255)
        }
    }
}

/** Daftar game + pengaturan, disimpan di SharedPreferences. Tanpa akun, tanpa token. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("gamespace", Context.MODE_PRIVATE)
    fun raw(c: Context): SharedPreferences = p(c)

    fun games(c: Context, apps: List<AppInfo>): Set<String> {
        // Pertama kali dibuka: isi otomatis dengan app yang ditandai sebagai game oleh Android.
        if (!p(c).contains("games")) saveGames(c, apps.filter { it.isGame }.map { it.pkg }.toSet())
        return p(c).getStringSet("games", emptySet())!!.toSet()
    }

    fun saveGames(c: Context, s: Set<String>) = p(c).edit().putStringSet("games", s).apply()

    fun overlay(c: Context) = p(c).getBoolean("overlay", true)
    fun setOverlay(c: Context, on: Boolean) = p(c).edit().putBoolean("overlay", on).apply()

    fun profile(c: Context, pkg: String) = Profile.decode(p(c).getString("profile_$pkg", null))
    fun saveProfile(c: Context, pkg: String, pr: Profile) = p(c).edit().putString("profile_$pkg", pr.encode()).apply()

    fun whitelist(c: Context): Set<String> = p(c).getStringSet("whitelist", emptySet())!!.toSet()
    fun saveWhitelist(c: Context, s: Set<String>) = p(c).edit().putStringSet("whitelist", s).apply()

    fun thermalLimit(c: Context) = p(c).getInt("thermal", 42)
    fun setThermalLimit(c: Context, v: Int) = p(c).edit().putInt("thermal", v).apply()

    fun crossColor(c: Context) = p(c).getInt("cross_color", CROSS_COLORS[0])
    fun crossShape(c: Context) = p(c).getInt("cross_shape", 0)
    fun setCross(c: Context, color: Int, shape: Int) = p(c).edit().putInt("cross_color", color).putInt("cross_shape", shape).apply()
}

/** Warna crosshair (ARGB): merah, hijau, cyan, kuning, putih, magenta. */
val CROSS_COLORS = listOf(0xFFFF1744.toInt(), 0xFF00E676.toInt(), 0xFF00E5FF.toInt(), 0xFFFFEA00.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF40FF.toInt())
val CROSS_SHAPES = listOf("Klasik", "Plus", "Titik", "Cincin", "Silang")
