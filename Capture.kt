package id.gamespace

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Activity transparan: minta izin rekam layar, lalu serahkan hasilnya ke OverlayService. */
class CaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode") ?: return finish()
        val ask = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val data = r.data
            if (r.resultCode == RESULT_OK && data != null) {
                startForegroundService(
                    Intent(this, OverlayService::class.java).setAction(mode).putExtra("code", r.resultCode).putExtra("data", data)
                )
            }
            finish()
        }
        ask.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }
}

/** Lebar, tinggi, dpi layar asli. */
fun screenSize(c: Context): Triple<Int, Int, Int> {
    val m = DisplayMetrics()
    @Suppress("DEPRECATION")
    c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m)
    return Triple(m.widthPixels, m.heightPixels, m.densityDpi)
}

/** Ukuran video yang aman untuk encoder H.264: sisi panjang ≤ 1920, kelipatan 16. */
fun videoSize(w: Int, h: Int): Pair<Int, Int> {
    val scale = minOf(1f, 1920f / maxOf(w, h))
    return ((w * scale).toInt() / 16 * 16) to ((h * scale).toInt() / 16 * 16)
}

private fun stamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

/** File baru di galeri (Movies/GameBooster atau Pictures/GameBooster). */
private fun newMedia(c: Context, video: Boolean): Pair<Uri?, ParcelFileDescriptor> {
    val name = (if (video) "Rekaman_" else "Screenshot_") + stamp() + (if (video) ".mp4" else ".png")
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/GameBooster")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = c.contentResolver.insert(collection, values) ?: error("Tidak bisa membuat file")
        return uri to (c.contentResolver.openFileDescriptor(uri, "w") ?: error("Tidak bisa membuka file"))
    }
    // shortcut: Android 8-9 simpan di folder aplikasi (Android/data/...) supaya tidak perlu izin penyimpanan.
    val dir = c.getExternalFilesDir(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES)
    val file = File(dir, name)
    return null to ParcelFileDescriptor.open(
        file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE
    )
}

private fun publish(c: Context, uri: Uri?) {
    if (uri != null && Build.VERSION.SDK_INT >= 29) {
        c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }
}

// shortcut: video saja tanpa suara game; suara internal butuh AudioRecord + MediaCodec + MediaMuxer manual.
class ScreenRecorder(private val c: Context, private val mp: MediaProjection) {
    @Suppress("DEPRECATION")
    private val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else MediaRecorder()
    private var display: VirtualDisplay? = null
    private var uri: Uri? = null
    private var pfd: ParcelFileDescriptor? = null

    fun start() {
        val (sw, sh, dpi) = screenSize(c)
        val (w, h) = videoSize(sw, sh)
        val (u, fd) = newMedia(c, video = true)
        uri = u
        pfd = fd
        recorder.apply {
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoSize(w, h)
            setVideoFrameRate(30)
            setVideoEncodingBitRate(8_000_000)
            setOutputFile(fd.fileDescriptor)
            prepare()
        }
        display = mp.createVirtualDisplay(
            "rekam", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.surface, null, null
        )
        recorder.start()
    }

    fun stop() {
        runCatching { recorder.stop() }
        recorder.release()
        display?.release()
        mp.stop()
        pfd?.close()
        publish(c, uri)
    }
}

/** Ambil satu frame layar lalu simpan PNG. [done] dipanggil di main thread. */
fun takeScreenshot(c: Context, mp: MediaProjection, done: (Boolean) -> Unit) {
    val (w, h, dpi) = screenSize(c)
    val handler = Handler(Looper.getMainLooper())
    val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
    var display: VirtualDisplay? = null
    reader.setOnImageAvailableListener({ r ->
        val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
        r.setOnImageAvailableListener(null, null)
        val plane = img.planes[0]
        val full = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(plane.buffer)
        img.close()
        display?.release()
        mp.stop()
        reader.close()
        val ok = runCatching {
            val (uri, pfd) = newMedia(c, video = false)
            FileOutputStream(pfd.fileDescriptor).use { Bitmap.createBitmap(full, 0, 0, w, h).compress(Bitmap.CompressFormat.PNG, 100, it) }
            pfd.close()
            publish(c, uri)
        }.isSuccess
        done(ok)
    }, handler)
    display = mp.createVirtualDisplay(
        "shot", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler
    )
}
