package id.gamespace

import android.content.pm.PackageManager
import android.os.Parcel
import android.os.SystemClock
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/**
 * FPS layar lewat Shizuku: hitung frame yang ditampilkan SurfaceFlinger per detik.
 * shortcut: menghitung semua frame layar (bukan per-layer game); akurat selama game yang memenuhi layar.
 */
object Fps {
    private var lastFrames = -1
    private var lastTime = 0L

    fun installed() = try { Shizuku.pingBinder() } catch (e: Throwable) { false }

    fun granted() = installed() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    fun request() { if (installed() && !granted()) Shizuku.requestPermission(7) }

    /** FPS sejak panggilan sebelumnya, null jika Shizuku belum siap atau ini sampel pertama. */
    fun read(): Int? {
        if (!granted()) return null
        val frames = frameCount() ?: return null
        val now = SystemClock.elapsedRealtime()
        val fps = rate(lastFrames, lastTime, frames, now)
        lastFrames = frames
        lastTime = now
        return fps
    }

    private fun frameCount(): Int? {
        val sf = SystemServiceHelper.getSystemService("SurfaceFlinger") ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken("android.ui.ISurfaceComposer")
            // 1013 = jumlah page flip SurfaceFlinger; dijalankan sebagai shell lewat Shizuku.
            ShizukuBinderWrapper(sf).transact(1013, data, reply, 0)
            reply.readInt()
        } catch (e: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}

/** Frame per detik dari dua sampel penghitung. */
fun rate(prevFrames: Int, prevMs: Long, frames: Int, ms: Long): Int? {
    if (prevFrames < 0 || ms <= prevMs || frames < prevFrames) return null
    return ((frames - prevFrames) * 1000L / (ms - prevMs)).toInt()
}
