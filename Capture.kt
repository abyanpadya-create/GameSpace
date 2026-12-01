package id.gamespace

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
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
import java.nio.ByteBuffer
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

/** Rekam layar + suara. Android 10+: suara internal game. Android 8-9: suara mikrofon. Tanpa izin mikrofon: video saja. */
class ScreenRecorder(private val c: Context, private val mp: MediaProjection) {
    private val video = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private var audio: MediaCodec? = null
    private var mic: AudioRecord? = null
    private var display: VirtualDisplay? = null
    private var muxer: MediaMuxer? = null
    private var uri: Uri? = null
    private var pfd: ParcelFileDescriptor? = null
    private val threads = mutableListOf<Thread>()
    @Volatile private var running = false
    private val lock = Any()
    private var videoTrack = -1
    private var audioTrack = -1
    private var muxing = false
    private var gotKey = false

    val hasAudio get() = audio != null

    fun start() {
        val (sw, sh, dpi) = screenSize(c)
        val (w, h) = videoSize(sw, sh)
        val (u, fd) = newMedia(c, video = true)
        uri = u
        pfd = fd
        muxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        video.configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 8_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 60)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        display = mp.createVirtualDisplay(
            "rekam", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, video.createInputSurface(), null, null
        )
        mic = openAudio()
        audio = mic?.let {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, BUF)
                }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
        }

        running = true
        video.start()
        threads += Thread { while (running) drain(video, true, 10_000) ; drainToEnd(video, true) }
        audio?.let { enc ->
            enc.start()
            mic!!.startRecording()
            threads += Thread { audioLoop(enc, mic!!) }
        }
        threads.forEach { it.start() }
    }

    @SuppressLint("MissingPermission")
    private fun openAudio(): AudioRecord? {
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val fmt = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        return try {
            val b = AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(BUF * 2)
            if (Build.VERSION.SDK_INT >= 29) {
                b.setAudioPlaybackCaptureConfig(
                    AudioPlaybackCaptureConfiguration.Builder(mp)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                )
            } else {
                b.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            b.build().takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        } catch (e: Exception) {
            null
        }
    }

    private fun audioLoop(enc: MediaCodec, rec: AudioRecord) {
        val buf = ByteArray(BUF)
        while (running) {
            val n = rec.read(buf, 0, buf.size)
            if (n > 0) {
                val i = enc.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val inBuf = enc.getInputBuffer(i)!!
                    inBuf.clear()
                    val len = minOf(n, inBuf.remaining())
                    inBuf.put(buf, 0, len)
                    enc.queueInputBuffer(i, 0, len, System.nanoTime() / 1000, 0)
                }
            }
            drain(enc, false, 0)
        }
        val i = enc.dequeueInputBuffer(10_000)
        if (i >= 0) enc.queueInputBuffer(i, 0, 0, System.nanoTime() / 1000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drainToEnd(enc, false)
    }

    /** Keluarkan data hasil encoder. Return true jika ketemu akhir stream. */
    private fun drain(codec: MediaCodec, isVideo: Boolean, timeoutUs: Long): Boolean {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val i = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                i == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> addTrack(codec.outputFormat, isVideo)
                i >= 0 -> {
                    write(codec.getOutputBuffer(i)!!, info, isVideo)
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
            }
        }
    }

    private fun drainToEnd(codec: MediaCodec, isVideo: Boolean) {
        val until = System.currentTimeMillis() + 2000
        while (System.currentTimeMillis() < until && !drain(codec, isVideo, 10_000)) Unit
    }

    private fun addTrack(f: MediaFormat, isVideo: Boolean) {
        synchronized(lock) {
            val m = muxer ?: return
            if (isVideo) videoTrack = m.addTrack(f) else audioTrack = m.addTrack(f)
            if (videoTrack >= 0 && (audio == null || audioTrack >= 0)) {
                m.start()
                muxing = true
                // Frame pertama di file harus keyframe.
                video.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
            }
        }
    }

    private fun write(buf: ByteBuffer, info: MediaCodec.BufferInfo, isVideo: Boolean) {
        synchronized(lock) {
            if (!muxing || info.size == 0 || info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) return
            if (isVideo && !gotKey) {
                if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0) return
                gotKey = true
            }
            if (!gotKey) return // suara mulai bareng video
            buf.position(info.offset)
            buf.limit(info.offset + info.size)
            muxer!!.writeSampleData(if (isVideo) videoTrack else audioTrack, buf, info)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { video.signalEndOfInputStream() }
        threads.forEach { it.join(3000) }
        runCatching { mic?.stop() }
        mic?.release()
        listOfNotNull(video, audio).forEach { runCatching { it.stop() }; it.release() }
        display?.release()
        mp.stop()
        synchronized(lock) { if (muxing) runCatching { muxer?.stop() }; muxer?.release(); muxer = null }
        pfd?.close()
        publish(c, uri)
    }

    private companion object {
        const val RATE = 44_100
        const val BUF = 8192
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
