package id.gamespace

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings

/** Satu sesi main: simpan kondisi HP, terapkan profil game, kembalikan saat panel ditutup. */
object Session {
    private const val ACTIVE = "s_active"

    fun activeGame(c: Context): String? = Prefs.raw(c).getString(ACTIVE, null)

    fun start(c: Context, pkg: String) {
        val sp = Prefs.raw(c)
        if (activeGame(c) == null) {
            val cr = c.contentResolver
            sp.edit()
                .putInt("s_dnd", nm(c).currentInterruptionFilter)
                .putInt("s_bmode", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0))
                .putInt("s_bright", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128))
                .apply()
        }
        sp.edit().putString(ACTIVE, pkg).apply()
        apply(c, Prefs.profile(c, pkg))
    }

    fun apply(c: Context, pr: Profile) {
        val nm = nm(c)
        if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(
                if (pr.dnd) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
            )
        }
        if (pr.brightness >= 0 && Settings.System.canWrite(c)) {
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, pr.brightness)
        }
        if (pr.autoClean) {
            val keep = activeGame(c)
            Thread { Stats.cleanRam(c, keep) }.start()
        }
    }

    /** Ganti preset dari panel: simpan ke profil game yang sedang dimainkan, lalu terapkan. */
    fun setPreset(c: Context, preset: Preset) {
        val pr = Profile.of(preset)
        activeGame(c)?.let { Prefs.saveProfile(c, it, pr) }
        apply(c, pr)
    }

    fun currentPreset(c: Context): Preset = activeGame(c)?.let { Prefs.profile(c, it).preset } ?: Preset.BALANCED

    fun end(c: Context) {
        val sp = Prefs.raw(c)
        if (activeGame(c) == null) return
        val nm = nm(c)
        if (nm.isNotificationPolicyAccessGranted) {
            val saved = sp.getInt("s_dnd", NotificationManager.INTERRUPTION_FILTER_ALL)
            nm.setInterruptionFilter(if (saved in 1..4) saved else NotificationManager.INTERRUPTION_FILTER_ALL)
        }
        if (Settings.System.canWrite(c)) {
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, sp.getInt("s_bmode", 0))
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, sp.getInt("s_bright", 128))
        }
        sp.edit().remove(ACTIVE).apply()
    }

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
}
