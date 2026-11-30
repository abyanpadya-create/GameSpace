package id.gamespace

import android.content.Context
import android.content.Intent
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

/** Daftar game + pengaturan, disimpan di SharedPreferences. Tanpa akun, tanpa token. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("gamespace", Context.MODE_PRIVATE)

    fun games(c: Context, apps: List<AppInfo>): Set<String> {
        // Pertama kali dibuka: isi otomatis dengan app yang ditandai sebagai game oleh Android.
        if (!p(c).contains("games")) saveGames(c, apps.filter { it.isGame }.map { it.pkg }.toSet())
        return p(c).getStringSet("games", emptySet())!!.toSet()
    }

    fun saveGames(c: Context, s: Set<String>) = p(c).edit().putStringSet("games", s).apply()

    fun overlay(c: Context) = p(c).getBoolean("overlay", true)
    fun setOverlay(c: Context, on: Boolean) = p(c).edit().putBoolean("overlay", on).apply()
}
