package id.gamespace

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import kotlin.math.abs

/** Panel mengambang ala game assistant: gelembung yang bisa digeser, ketuk untuk buka panel. */
class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var am: ActivityManager
    private lateinit var nm: NotificationManager
    private lateinit var root: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var stats: TextView
    private lateinit var dndBtn: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 300 }

    private val tick = object : Runnable {
        override fun run() {
            if (panel.visibility == View.VISIBLE) stats.text = readStats()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        startForegroundNotice()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        buildViews()
        wm.addView(root, params)
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        if (::root.isInitialized && root.isAttachedToWindow) wm.removeView(root)
        super.onDestroy()
    }

    private fun startForegroundNotice() {
        nm.createNotificationChannel(NotificationChannel("panel", "Panel game", NotificationManager.IMPORTANCE_MIN))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "panel")
            .setSmallIcon(R.drawable.ic_fg)
            .setContentTitle("Panel game aktif")
            .setContentText("Ketuk untuk menyembunyikan panel")
            .setContentIntent(stop)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, n, type)
    }

    private fun buildViews() {
        val bubble = TextView(this).apply {
            text = "▶"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xE6E53935.toInt()) }
            layoutParams = LinearLayout.LayoutParams(48.dp(), 48.dp())
            contentDescription = "Panel game"
        }

        stats = TextView(this).apply {
            setTextColor(Color.WHITE)
            typeface = Typeface.MONOSPACE
            textSize = 12f
        }
        dndBtn = action("") { toggleDnd() }
        refreshDndLabel()

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            background = GradientDrawable().apply { cornerRadius = 16.dp().toFloat(); setColor(0xEE17171A.toInt()) }
            addView(stats)
            addView(action("Bersihkan RAM") { cleanRam() })
            addView(dndBtn)
            addView(action("Tutup panel") { stopSelf() })
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(bubble)
            addView(panel, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = 8.dp() })
        }

        bubble.setOnClickListener {
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            stats.text = readStats()
            refreshDndLabel()
        }
        bubble.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0; var startY = 0; var downX = 0f; var downY = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { startX = params.x; startY = params.y; downX = e.rawX; downY = e.rawY; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                        if (abs(dx) + abs(dy) > 12) moved = true
                        params.x = startX + dx; params.y = startY + dy
                        wm.updateViewLayout(root, params)
                    }
                    MotionEvent.ACTION_UP -> if (!moved) v.performClick()
                }
                return true
            }
        })
    }

    private fun action(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 13f
        setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
        background = GradientDrawable().apply { cornerRadius = 10.dp().toFloat(); setColor(0x33FFFFFF) }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8.dp() }
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun readStats(): String {
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val hz = (getSystemService(DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY).refreshRate
        return formatStats(mi.totalMem - mi.availMem, mi.totalMem, temp, level * 100 / scale, hz)
    }

    private fun cleanRam() {
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        Thread {
            // shortcut: Android hanya mengizinkan menutup proses latar yang sudah di-cache; root/Shizuku bisa lebih agresif.
            launcherPackages(this).forEach { am.killBackgroundProcesses(it) }
            val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
            val freedMb = ((after - before) / 1_000_000).coerceAtLeast(0)
            handler.post {
                Toast.makeText(this, "RAM dibersihkan: $freedMb MB", Toast.LENGTH_SHORT).show()
                stats.text = readStats()
            }
        }.start()
    }

    private fun toggleDnd() {
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(this, "Beri izin Jangan Ganggu di tab Lab dulu", Toast.LENGTH_LONG).show()
            return
        }
        val on = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        refreshDndLabel()
    }

    private fun refreshDndLabel() {
        val on = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        dndBtn.text = if (on) "Jangan Ganggu: AKTIF" else "Jangan Ganggu: MATI"
    }

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()

    companion object { const val ACTION_STOP = "id.gamespace.STOP" }
}
