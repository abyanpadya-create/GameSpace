package id.gamespace

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** State jendela mengambang, dipegang OverlayService dan dibaca Compose. */
class PanelState {
    var expanded by mutableStateOf(false)
    var recording by mutableStateOf(false)
    var hot by mutableStateOf(false)
    var ringing by mutableStateOf(false)
    var crosshair by mutableStateOf(false)
    var browser by mutableStateOf(false)
    var hidden by mutableStateOf(false)
    var fps by mutableStateOf<Int?>(null)
}

/** Aksi yang butuh WindowManager atau izin service. Diimplementasikan OverlayService. */
interface PanelActions {
    fun expand(open: Boolean)
    fun move(delta: Offset)
    fun close()
    fun openApp()
    fun lockTouch()
    fun toggleCrosshair()
    fun toggleBrowser()
    fun record()
    fun screenshot()
    fun answerCall()
    fun rejectCall()
}

private val gloss = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.22f),
    0.5f to Color.White.copy(alpha = 0.03f),
    0.51f to Color.Transparent,
)

private val BarShape = CutCornerShape(topStart = 30.dp, topEnd = 30.dp)

private fun Modifier.dragToMove(onDrag: (Offset) -> Unit) =
    pointerInput(Unit) { detectDragGestures { change, delta -> change.consume(); onDrag(delta) } }

/** Buka layar Pengaturan Android dari service (butuh task baru). */
fun openSystemSettings(c: Context, action: String, withPackage: Boolean = false) {
    val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (withPackage) i.data = Uri.parse("package:${c.packageName}")
    c.startActivity(i)
}

@Composable
fun OverlayPanel(s: PanelState, act: PanelActions) {
    if (s.hidden) return
    Column {
        if (s.ringing) CallBar(act)
        if (s.expanded) GamePanel(s, act) else Bubble(s, act)
    }
}

@Composable
private fun Bubble(s: PanelState, act: PanelActions) {
    val ring = if (s.hot) Color(0xFFFFA000) else Red
    Box(
        Modifier
            .padding(10.dp)
            .size(58.dp)
            .dragToMove(act::move)
            .shadow(16.dp, CircleShape, ambientColor = ring, spotColor = ring)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFB00000), Color(0xFF140404))))
            .drawBehind { drawRect(gloss) }
            .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFA0A0), ring)), CircleShape)
            .clickable(onClickLabel = "Buka panel game") { act.expand(true) },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_fg), contentDescription = "Panel game", modifier = Modifier.fillMaxSize())
        s.fps?.let {
            Text(
                "$it", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 5.dp),
            )
        }
        if (s.recording) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(12.dp).background(Color.Red, CircleShape).border(2.dp, Color.White, CircleShape))
    }
}

@Composable
private fun CallBar(act: PanelActions) {
    Row(
        Modifier.padding(10.dp).glowCard(RoundedCornerShape(50), glow = 14.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White)
        Text("Panggilan masuk", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        RoundAction(Icons.Filled.Call, "Angkat (speaker)", Color(0xFF1FAA59), act::answerCall)
        RoundAction(Icons.Filled.CallEnd, "Tolak", Color(0xFFD50000), act::rejectCall)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(color).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White) }
}

private class Tool(val icon: ImageVector, val label: String, val active: Boolean, val onClick: () -> Unit)

@Composable
private fun GamePanel(s: PanelState, act: PanelActions) {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    var ping by remember { mutableStateOf<Int?>(null) }
    var preset by remember { mutableStateOf(Session.currentPreset(ctx)) }
    var dndOn by remember { mutableStateOf(false) }
    var brightLocked by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(false) }

    fun refresh() {
        dndOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        brightLocked = Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
    }
    LaunchedEffect(Unit) {
        while (true) {
            snap = withContext(Dispatchers.IO) { Stats.read(ctx) }
            refresh()
            delay(1000)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            ping = withContext(Dispatchers.IO) { Stats.ping() }
            delay(3000)
        }
    }

    val left = listOf(
        Tool(Icons.Filled.Lock, "Kunci Sentuh", false, act::lockTouch),
        Tool(Icons.Filled.DoNotDisturbOn, "Jangan Ganggu", dndOn) {
            if (!nm.isNotificationPolicyAccessGranted) {
                toast(ctx, "Izinkan akses Jangan Ganggu")
                openSystemSettings(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            } else {
                nm.setInterruptionFilter(
                    if (dndOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                )
                refresh()
            }
        },
        Tool(Icons.Filled.GpsFixed, "Crosshair", s.crosshair, act::toggleCrosshair),
        Tool(Icons.Filled.BrightnessHigh, "Kunci Terang", brightLocked) {
            if (!Settings.System.canWrite(ctx)) {
                toast(ctx, "Izinkan \"Ubah setelan sistem\"")
                openSystemSettings(ctx, Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackage = true)
            } else {
                Settings.System.putInt(
                    ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (brightLocked) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                refresh()
            }
        },
        Tool(Icons.Filled.Public, "Browser", s.browser, act::toggleBrowser),
        Tool(Icons.Filled.VolumeUp, "Volume", volume) { volume = !volume },
    )
    val right = listOf(
        Tool(Icons.Filled.Videocam, if (s.recording) "Stop Rekam" else "Rekam", s.recording, act::record),
        Tool(Icons.Filled.CameraAlt, "Screenshot", false, act::screenshot),
        Tool(Icons.Filled.DeleteSweep, "Bersihkan", false) {
            scope.launch {
                val mb = withContext(Dispatchers.IO) { Stats.cleanRam(ctx, Session.activeGame(ctx)) }
                toast(ctx, "Memori dibersihkan: $mb MB")
            }
        },
        Tool(Icons.Filled.Apps, "Aplikasi", false, act::openApp),
        Tool(Icons.Filled.Remove, "Kecilkan", false) { act.expand(false) },
        Tool(Icons.Filled.PowerSettingsNew, "Tutup", false, act::close),
    )

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Hud(snap, ping, s.fps) { act.expand(false) }
            if (volume) VolumePanel()
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .glowCard(BarShape, glow = 20.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                val center: @Composable (Modifier) -> Unit = { m ->
                    CenterBlock(snap, preset, s.hot, m) { p ->
                        preset = p
                        Session.setPreset(ctx, p)
                        refresh()
                    }
                }
                if (wide) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToolGrid(left, Modifier.weight(1f))
                        center(Modifier.width(280.dp).padding(horizontal = 12.dp))
                        ToolGrid(right, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        center(Modifier.fillMaxWidth())
                        ToolGrid(left, Modifier.fillMaxWidth())
                        ToolGrid(right, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun Hud(snap: Snapshot?, ping: Int?, fps: Int?, onCollapse: () -> Unit) {
    Row(
        Modifier.glowCard(RoundedCornerShape(50), glow = 10.dp).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HudItem("FPS", fps?.toString() ?: "—")
        HudItem("CPU", snap?.cpu?.let { "$it%" } ?: "—")
        HudItem("GPU", snap?.gpu?.let { "$it%" } ?: "—")
        HudItem("RAM", snap?.let { "${it.ramPct}%" } ?: "—")
        HudItem("Suhu", snap?.let { "%.0f°".format(it.tempTenths / 10f) } ?: "—")
        HudItem("Ping", ping?.let { "$it ms" } ?: "—")
        Box(
            Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "Kecilkan panel", onClick = onCollapse),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Kecilkan panel", tint = Color.White) }
    }
}

@Composable
private fun HudItem(label: String, value: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("$label ", color = Muted, fontSize = 10.sp)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CenterBlock(snap: Snapshot?, preset: Preset, hot: Boolean, modifier: Modifier, onPreset: (Preset) -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()), color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.width(10.dp))
            Text(snap?.let { "Baterai ${it.battery}%" } ?: "", color = Color.White, fontSize = 12.sp)
        }
        Text(
            "GAME BOOSTER",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Gauge("CPU", snap?.cpu?.toFloat(), 100f, snap?.cpu?.let { "$it%" } ?: "—")
            Gauge("GPU", snap?.gpu?.toFloat(), 100f, snap?.gpu?.let { "$it%" } ?: "—")
            Gauge("Suhu", snap?.let { it.tempTenths / 10f }, 60f, snap?.let { "%.0f°".format(it.tempTenths / 10f) } ?: "—")
        }
        if (hot) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Color(0xFFFFA000), modifier = Modifier.size(16.dp))
                Text(" HP panas, istirahat sebentar", color = Color(0xFFFFA000), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        PresetChips(preset, onPreset)
    }
}

@Composable
private fun Gauge(label: String, value: Float?, max: Float, text: String) {
    Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Color.White.copy(alpha = 0.10f), 135f, 270f, false, style = stroke)
            if (value != null) {
                drawArc(
                    Brush.sweepGradient(listOf(Color(0xFFFF8A3A), Red, Color(0xFFFF8A3A))),
                    135f, 270f * (value / max).coerceIn(0f, 1f), false, style = stroke,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
            Text(label, color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun ToolGrid(tools: List<Tool>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> ToolCell(t, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ToolCell(t: Tool, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .height(62.dp)
            .glowCard(shape, glow = if (t.active) 12.dp else 4.dp)
            .background(if (t.active) Red.copy(alpha = 0.30f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = t.onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(t.icon, contentDescription = null, tint = if (t.active) Color.White else Red, modifier = Modifier.size(22.dp))
        Text(t.label, color = Color.White, fontSize = 10.sp, lineHeight = 11.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun VolumePanel() {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    Column(
        Modifier.padding(top = 6.dp).widthIn(max = 460.dp).fillMaxWidth().glowCard(RoundedCornerShape(20.dp), glow = 8.dp).padding(12.dp)
    ) {
        listOf(
            "Game & Media" to AudioManager.STREAM_MUSIC,
            "Panggilan" to AudioManager.STREAM_VOICE_CALL,
            "Dering" to AudioManager.STREAM_RING,
        ).forEach { (label, stream) ->
            var v by remember { mutableFloatStateOf(am.getStreamVolume(stream).toFloat()) }
            val max = am.getStreamMaxVolume(stream).toFloat().coerceAtLeast(1f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(100.dp))
                Slider(
                    value = v,
                    onValueChange = {
                        v = it
                        // Dering bisa ditolak sistem saat Jangan Ganggu aktif.
                        runCatching { am.setStreamVolume(stream, it.roundToInt(), 0) }
                    },
                    valueRange = 0f..max,
                    colors = sliderColors,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Titik bidik di tengah layar. Jendelanya tidak menerima sentuhan. */
@Composable
fun Crosshair(color: Color, shape: Int, modifier: Modifier = Modifier.size(56.dp)) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2 - 4.dp.toPx()
        val w = 2.dp.toPx()
        val gap = 6.dp.toPx()
        val dot = 2.5.dp.toPx()
        fun cross(len: Float) {
            drawLine(color, Offset(c.x, c.y - len), Offset(c.x, c.y - gap), w)
            drawLine(color, Offset(c.x, c.y + gap), Offset(c.x, c.y + len), w)
            drawLine(color, Offset(c.x - len, c.y), Offset(c.x - gap, c.y), w)
            drawLine(color, Offset(c.x + gap, c.y), Offset(c.x + len, c.y), w)
        }
        when (shape) {
            1 -> cross(r)
            2 -> drawCircle(color, dot * 1.6f, c)
            3 -> { drawCircle(color, r * 0.6f, c, style = Stroke(w)); drawCircle(color, dot, c) }
            4 -> {
                val d = r * 0.7f
                val g = gap * 0.7f
                listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f).forEach { (x, y) ->
                    drawLine(color, Offset(c.x + x * g, c.y + y * g), Offset(c.x + x * d, c.y + y * d), w)
                }
            }
            else -> { drawCircle(color, r, c, style = Stroke(w)); cross(size.minDimension / 2); drawCircle(color, dot, c) }
        }
    }
}

/** Layar penuh yang menelan semua sentuhan. Tekan lama tombolnya untuk membuka. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TouchLock(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.12f)), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .padding(28.dp)
                .glowCard(RoundedCornerShape(50), glow = 14.dp)
                .combinedClickable(onClick = {}, onLongClickLabel = "Buka kunci", onLongClick = onUnlock)
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = Red)
            Text("Layar terkunci", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Tekan lama untuk membuka", color = Muted, fontSize = 11.sp)
        }
    }
}

/** Browser kecil mengambang. Jendelanya bisa difokus supaya keyboard muncul. */
@Composable
fun MiniBrowser(onDrag: (Offset) -> Unit, onClose: () -> Unit) {
    var url by remember { mutableStateOf("") }
    val webs = remember { mutableListOf<WebView>() }
    DisposableEffect(Unit) { onDispose { webs.forEach { it.destroy() } } }
    fun go() {
        val u = url.trim()
        if (u.isEmpty()) return
        webs.firstOrNull()?.loadUrl(
            if (u.startsWith("http")) u
            else if (u.contains('.') && !u.contains(' ')) "https://$u"
            else "https://www.google.com/search?q=" + Uri.encode(u)
        )
    }

    Column(Modifier.fillMaxSize().glowCard(RoundedCornerShape(20.dp), glow = 12.dp).padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(28.dp).dragToMove(onDrag), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).background(Color.White.copy(alpha = 0.8f), CircleShape))
            }
            Box(
                Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "Tutup browser", onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, contentDescription = "Tutup browser", tint = Color.White) }
        }
        BasicTextField(
            value = url,
            onValueChange = { url = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(Red),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Red.copy(alpha = 0.5f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 9.dp),
            decorationBox = { inner ->
                Box {
                    if (url.isEmpty()) Text("Cari atau ketik alamat", color = Muted, fontSize = 14.sp)
                    inner()
                }
            },
        )
        AndroidView(
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl("https://www.google.com")
                    webs += this
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)),
        )
    }
}
