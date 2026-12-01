package id.gamespace

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Jendela-jendela mengambang di atas game. Isinya digambar Compose (lihat OverlayPanel.kt). */
class OverlayService : Service(), SavedStateRegistryOwner, PanelActions {
    // ComposeView di luar Activity butuh lifecycle + saved state sendiri.
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private val ui = PanelState()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var main: ComposeView? = null
    private var crossView: ComposeView? = null
    private var lockView: ComposeView? = null
    private var browserView: ComposeView? = null
    private var recorder: ScreenRecorder? = null
    private var phoneCallback: Any? = null
    private var lastHotAction = 0L
    private var bubbleX = 0
    private var bubbleY = 200

    private val mainParams = params(WRAP, WRAP, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, Gravity.TOP or Gravity.START)
        .apply { x = bubbleX; y = bubbleY }
    private val browserParams by lazy {
        params(dp(320), dp(460), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, Gravity.CENTER)
    }

    // Pelindung suhu: cek tiap 5 detik selama panel hidup.
    private val thermalGuard = object : Runnable {
        override fun run() {
            val c = this@OverlayService
            val s = Stats.read(c)
            val hot = s.tempTenths >= Prefs.thermalLimit(c) * 10 || Stats.thermal(c) >= PowerManager.THERMAL_STATUS_SEVERE
            ui.hot = hot
            val now = System.currentTimeMillis()
            if (hot && now - lastHotAction > 180_000) {
                lastHotAction = now
                toast("HP panas (${s.tempTenths / 10}°C). Memori dibersihkan, istirahat sebentar ya.")
                val keep = Session.activeGame(c)
                Thread { Stats.cleanRam(c, keep) }.start()
            }
            handler.postDelayed(this, 5000)
        }
    }

    // FPS lewat Shizuku, tiap 1 detik.
    private val fpsLoop = object : Runnable {
        override fun run() {
            Thread { val f = Fps.read(); handler.post { ui.fps = f } }.start()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotice(projection = false)
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }

        main = window(mainParams) { OverlayPanel(ui, this) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        listenCalls()
        handler.post(thermalGuard)
        handler.post(fpsLoop)
        running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            ACTION_RECORD, ACTION_SHOT -> onCaptureGranted(intent)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running.value = false
        handler.removeCallbacksAndMessages(null)
        stopRecording()
        unlistenCalls()
        listOf(main, crossView, lockView, browserView).forEach { remove(it) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        Session.end(this)
        super.onDestroy()
    }

    // ---- PanelActions ----

    override fun expand(open: Boolean) {
        val v = main ?: return
        ui.expanded = open
        if (open) {
            bubbleX = mainParams.x
            bubbleY = mainParams.y
            mainParams.width = WindowManager.LayoutParams.MATCH_PARENT
            mainParams.gravity = Gravity.BOTTOM
            mainParams.x = 0
            mainParams.y = 0
        } else {
            mainParams.width = WRAP
            mainParams.gravity = Gravity.TOP or Gravity.START
            mainParams.x = bubbleX
            mainParams.y = bubbleY
        }
        wm.updateViewLayout(v, mainParams)
    }

    override fun move(delta: Offset) {
        val v = main ?: return
        if (ui.expanded) return
        mainParams.x += delta.x.toInt()
        mainParams.y += delta.y.toInt()
        wm.updateViewLayout(v, mainParams)
    }

    override fun close() = stopSelf()

    override fun openApp() {
        expand(false)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun lockTouch() {
        expand(false)
        lockView = window(
            params(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                Gravity.CENTER,
            )
        ) {
            TouchLock {
                remove(lockView)
                lockView = null
            }
        }
    }

    override fun toggleCrosshair() {
        if (crossView != null) {
            remove(crossView)
            crossView = null
        } else {
            val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            crossView = window(params(WRAP, WRAP, flags, Gravity.CENTER)) { Crosshair(Color(Prefs.crossColor(this@OverlayService)), Prefs.crossShape(this@OverlayService)) }
        }
        ui.crosshair = crossView != null
    }

    override fun toggleBrowser() {
        if (browserView != null) {
            remove(browserView)
            browserView = null
        } else {
            expand(false)
            browserView = window(browserParams) {
                MiniBrowser(
                    onDrag = { d ->
                        browserParams.x += d.x.toInt()
                        browserParams.y += d.y.toInt()
                        browserView?.let { wm.updateViewLayout(it, browserParams) }
                    },
                    onClose = ::toggleBrowser,
                )
            }
        }
        ui.browser = browserView != null
    }

    override fun record() {
        if (recorder != null) {
            stopRecording()
            toast("Rekaman disimpan di galeri (Movies/GameBooster)")
            return
        }
        expand(false)
        askCapture(ACTION_RECORD)
    }

    override fun screenshot() {
        expand(false)
        askCapture(ACTION_SHOT)
    }

    override fun answerCall() {
        if (!hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)) {
            toast("Beri izin Telepon di Setelan aplikasi")
            return
        }
        try {
            getSystemService(TelecomManager::class.java).acceptRingingCall()
        } catch (e: SecurityException) {
            toast("Gagal mengangkat panggilan")
            return
        }
        handler.postDelayed({ speakerOn() }, 1000)
    }

    override fun rejectCall() {
        if (Build.VERSION.SDK_INT < 28 || !hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)) {
            toast("Tolak panggilan butuh Android 9+ dan izin Telepon")
            return
        }
        try {
            getSystemService(TelecomManager::class.java).endCall()
        } catch (e: SecurityException) {
            toast("Gagal menolak panggilan")
        }
    }

    // ---- Rekam & screenshot ----

    private fun askCapture(mode: String) {
        startActivity(
            Intent(this, CaptureActivity::class.java).putExtra("mode", mode)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }

    private fun onCaptureGranted(i: Intent) {
        val data = IntentCompat.getParcelableExtra(i, "data", Intent::class.java) ?: return
        // Android 14: service harus berjenis mediaProjection SEBELUM projection dibuat.
        startForegroundNotice(projection = true)
        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data) ?: return
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stopRecording()
        }, handler)

        if (i.action == ACTION_RECORD) {
            recorder = try {
                ScreenRecorder(this, mp).also { it.start() }
            } catch (e: Exception) {
                toast("Gagal merekam: ${e.message}")
                mp.stop()
                null
            }
            ui.recording = recorder != null
            if (recorder?.hasAudio == false) toast("Rekaman tanpa suara: izinkan Mikrofon di Setelan")
        } else {
            ui.hidden = true
            // Tunggu dialog izin hilang dari layar dulu.
            handler.postDelayed({
                takeScreenshot(this, mp) { ok ->
                    ui.hidden = false
                    toast(if (ok) "Screenshot disimpan di galeri (Pictures/GameBooster)" else "Screenshot gagal")
                }
            }, 400)
        }
    }

    private fun stopRecording() {
        val r = recorder ?: return
        recorder = null
        ui.recording = false
        r.stop()
    }

    // ---- Panggilan ----

    private fun listenCalls() {
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) return
        val tel = getSystemService(TelephonyManager::class.java)
        val onState = { state: Int -> ui.ringing = state == TelephonyManager.CALL_STATE_RINGING }
        if (Build.VERSION.SDK_INT >= 31) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = onState(state)
            }
            tel.registerTelephonyCallback(mainExecutor, cb)
            phoneCallback = cb
        } else {
            @Suppress("DEPRECATION")
            val l = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) = onState(state)
            }
            tel.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
            phoneCallback = l
        }
    }

    private fun unlistenCalls() {
        val cb = phoneCallback ?: return
        val tel = getSystemService(TelephonyManager::class.java)
        if (Build.VERSION.SDK_INT >= 31) {
            tel.unregisterTelephonyCallback(cb as TelephonyCallback)
        } else {
            tel.listen(cb as PhoneStateListener, PhoneStateListener.LISTEN_NONE)
        }
        phoneCallback = null
    }

    private fun speakerOn() {
        val am = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 31) {
            am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?.let { am.setCommunicationDevice(it) }
        } else {
            am.isSpeakerphoneOn = true
        }
    }

    // ---- Utilitas ----

    private fun window(lp: WindowManager.LayoutParams, content: @Composable () -> Unit): ComposeView =
        ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OverlayService)
            setViewTreeSavedStateRegistryOwner(this@OverlayService)
            setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Red)) { content() } }
        }.also { wm.addView(it, lp) }

    private fun remove(v: View?) {
        if (v != null && v.isAttachedToWindow) wm.removeView(v)
    }

    private fun params(w: Int, h: Int, flags: Int, gravity: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
    ).apply { this.gravity = gravity }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun hasPermission(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun startForegroundNotice(projection: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("panel", "Panel game", NotificationManager.IMPORTANCE_MIN))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "panel")
            .setSmallIcon(R.drawable.ic_fg)
            .setContentTitle("Panel game aktif")
            .setContentText("Ketuk untuk menutup panel")
            .setContentIntent(stop)
            .build()
        var type = 0
        if (Build.VERSION.SDK_INT >= 34) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        if (projection && Build.VERSION.SDK_INT >= 29) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        val mic = projection && Build.VERSION.SDK_INT >= 30 && hasPermission(Manifest.permission.RECORD_AUDIO)
        try {
            ServiceCompat.startForeground(this, 1, n, if (mic) type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else type)
        } catch (e: SecurityException) {
            ServiceCompat.startForeground(this, 1, n, type) // jenis mikrofon ditolak sistem: tetap rekam video
        }
    }

    companion object {
        const val ACTION_STOP = "id.gamespace.STOP"
        const val ACTION_RECORD = "id.gamespace.RECORD"
        const val ACTION_SHOT = "id.gamespace.SHOT"
        private const val WRAP = WindowManager.LayoutParams.WRAP_CONTENT
        /** Dibaca UI untuk tombol Aktifkan/Matikan Panel. */
        val running = mutableStateOf(false)
    }
}
