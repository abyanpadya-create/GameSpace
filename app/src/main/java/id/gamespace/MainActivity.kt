package id.gamespace

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Red = Color(0xFFFF1F1F)
val Bg = Color(0xFF050505)
val CardTop = Color(0xD92A0C0E)
val CardBottom = Color(0xEB0A0405)
val Muted = Color(0xFFB5B5B5)
const val HISTORY = 30

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Bg, surface = CardBottom)) { App() }
        }
    }
}

fun toast(c: Context, msg: String) = Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()

fun startOverlay(c: Context) = c.startForegroundService(Intent(c, OverlayService::class.java))

fun openOverlaySettings(c: Context) =
    c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))

fun launchGame(c: Context, pkg: String) {
    val intent = c.packageManager.getLaunchIntentForPackage(pkg) ?: return toast(c, "Game tidak bisa dibuka")
    if (Prefs.overlay(c) && Settings.canDrawOverlays(c)) startOverlay(c)
    c.startActivity(intent)
}

fun MutableList<Float>.push(v: Float) {
    add(v)
    if (size > HISTORY) removeAt(0)
}

/** Kartu liquid glass: kaca gelap tembus pandang, kilau putih di atas, bingkai merah menyala. */
fun Modifier.glowCard(shape: Shape = RoundedCornerShape(18.dp), glow: Dp = 14.dp) = this
    .shadow(glow, shape, ambientColor = Red, spotColor = Red)
    .clip(shape)
    .background(Brush.verticalGradient(listOf(CardTop, CardBottom)))
    .drawBehind {
        drawRect(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.16f),
                0.45f to Color.White.copy(alpha = 0.03f),
                0.46f to Color.Transparent,
            )
        )
    }
    .border(1.dp, Brush.verticalGradient(listOf(Color(0xFFFF8A8A), Red.copy(alpha = 0.6f), Red.copy(alpha = 0.15f))), shape)

@Composable
fun App() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var games by remember { mutableStateOf<Set<String>?>(null) }

    LaunchedEffect(Unit) {
        val list = withContext(Dispatchers.IO) { installedApps(ctx) }
        apps = list
        games = Prefs.games(ctx, list)
    }

    fun setGames(s: Set<String>) { games = s; Prefs.saveGames(ctx, s) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Red.copy(alpha = 0.30f), Color.Transparent), Offset.Zero, size.width))
                drawRect(
                    Brush.radialGradient(
                        listOf(Red.copy(alpha = 0.22f), Color.Transparent),
                        Offset(size.width, size.height * 0.55f),
                        size.width * 0.9f,
                    )
                )
            }
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.weight(1f)) {
                val list = apps
                val g = games
                when {
                    tab == 0 -> HomeTab(onSettings = { tab = 3 })
                    tab == 3 -> AboutTab()
                    list == null || g == null -> Text("Memuat aplikasi…", Modifier.align(Alignment.Center), color = Muted)
                    tab == 1 -> GamesTab(list.filter { it.pkg in g }, onAdd = { tab = 2 }) { setGames(g - it) }
                    else -> AddTab(list, g) { pkg, on -> setGames(if (on) g + pkg else g - pkg) }
                }
            }
            BottomBar(tab) { tab = it }
        }
    }
}

@Composable
fun Header(onSettings: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("Game ") }
                    withStyle(SpanStyle(color = Red)) { append("Booster") }
                },
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
            )
            Text("Main lancar, tanpa lag", color = Muted, fontStyle = FontStyle.Italic, fontSize = 13.sp)
        }
        if (onSettings != null) {
            val shape = RoundedCornerShape(14.dp)
            Box(
                Modifier
                    .size(48.dp)
                    .glowCard(shape)
                    .clickable(onClickLabel = "Pengaturan", onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Settings, contentDescription = "Pengaturan", tint = Color.White) }
        }
    }
}

@Composable
fun SectionTitle(title: String, sub: String) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
        Box(Modifier.padding(vertical = 4.dp).width(40.dp).height(3.dp).background(Red, CircleShape))
        Text(sub, color = Muted, fontSize = 13.sp)
    }
}

@Composable
fun HomeTab(onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    val cpuH = remember { mutableStateListOf<Float>() }
    val ramH = remember { mutableStateListOf<Float>() }
    val tempH = remember { mutableStateListOf<Float>() }
    val batH = remember { mutableStateListOf<Float>() }
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var dndOk by remember { mutableStateOf(nm.isNotificationPolicyAccessGranted) }
    var dndOn by remember { mutableStateOf(false) }
    var autoPanel by remember { mutableStateOf(Prefs.overlay(ctx)) }
    val running by OverlayService.running

    LaunchedEffect(Unit) {
        while (true) {
            val s = withContext(Dispatchers.IO) { Stats.read(ctx) }
            snap = s
            cpuH.push((s.cpu ?: 0).toFloat())
            ramH.push(s.ramPct.toFloat())
            tempH.push(s.tempTenths / 10f)
            batH.push(s.battery.toFloat())
            delay(1000)
        }
    }
    // Cek ulang izin saat kembali dari layar Pengaturan.
    LifecycleResumeEffect(Unit) {
        canDraw = Settings.canDrawOverlays(ctx)
        dndOk = nm.isNotificationPolicyAccessGranted
        dndOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        onPauseOrDispose { }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(onSettings)
        HeroRing(running, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
        PanelButton(running) {
            when {
                running -> ctx.stopService(Intent(ctx, OverlayService::class.java))
                !canDraw -> { toast(ctx, "Izinkan \"Tampil di atas aplikasi lain\" dulu"); openOverlaySettings(ctx) }
                else -> startOverlay(ctx)
            }
        }
        Text(
            "Ketuk untuk menampilkan panel mengambang",
            Modifier.fillMaxWidth(),
            color = Muted,
            fontSize = 13.sp,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
        )

        val s = snap
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Icons.Filled.Memory, "CPU", s?.cpu?.let { "$it%" } ?: "—", cpuH, 100f, Modifier.weight(1f))
            StatCard(Icons.Filled.DeveloperBoard, "RAM", s?.let { "${it.ramPct}%" } ?: "—", ramH, 100f, Modifier.weight(1f))
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Icons.Filled.Thermostat, "Suhu", s?.let { "%.0f°C".format(it.tempTenths / 10f) } ?: "—", tempH, 60f, Modifier.weight(1f))
            StatCard(Icons.Filled.BatteryFull, "Baterai", s?.let { "${it.battery}%" } ?: "—", batH, 100f, Modifier.weight(1f))
        }

        Column(Modifier.padding(16.dp).fillMaxWidth().glowCard()) {
            ToggleRow(Icons.Filled.RocketLaunch, "Mode Game", "Jangan Ganggu selama bermain", dndOn) { on ->
                if (!dndOk) {
                    toast(ctx, "Izinkan akses Jangan Ganggu dulu")
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                } else {
                    nm.setInterruptionFilter(
                        if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                    dndOn = on
                }
            }
            RowDivider()
            ToggleRow(Icons.Filled.Layers, "Panel Otomatis", "Muncul saat game dibuka dari sini", autoPanel) {
                autoPanel = it
                Prefs.setOverlay(ctx, it)
            }
            RowDivider()
            ActionRow(Icons.Filled.CleaningServices, "Bersihkan Memori", "Tutup aplikasi yang jalan di latar") {
                scope.launch {
                    val mb = withContext(Dispatchers.IO) { Stats.cleanRam(ctx) }
                    toast(ctx, "Memori dibersihkan: $mb MB")
                }
            }
        }
    }
}

@Composable
fun HeroRing(active: Boolean, modifier: Modifier = Modifier) {
    val spin by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (active) 3000 else 9000, easing = LinearEasing)),
        label = "spin",
    )
    Box(modifier.size(230.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(Red.copy(alpha = 0.35f), Color.Transparent), center, r), r)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF2E0707), Color(0xFF080303)), center, r * 0.78f), r * 0.78f)
            drawCircle(Red.copy(alpha = 0.55f), r * 0.78f, style = Stroke(2.dp.toPx()))
            val outer = r * 0.9f
            rotate(spin) {
                for (i in 0 until 4) {
                    drawArc(
                        Red, i * 90f + 10f, 58f, false,
                        topLeft = Offset(center.x - outer, center.y - outer),
                        size = Size(outer * 2, outer * 2),
                        style = Stroke(6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            val thin = r * 0.98f
            rotate(-spin) {
                for (i in 0 until 6) {
                    drawArc(
                        Red.copy(alpha = 0.5f), i * 60f, 30f, false,
                        topLeft = Offset(center.x - thin, center.y - thin),
                        size = Size(thin * 2, thin * 2),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = Red, modifier = Modifier.size(80.dp))
            Text(if (active) "Aktif!" else "Siap!", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
            Text(
                if (active) "Panel sedang tampil" else "Optimalkan performa\nperangkat kamu",
                color = Muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PanelButton(active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .fillMaxWidth()
            .height(68.dp)
            .shadow(24.dp, shape, ambientColor = Red, spotColor = Red)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF4A4A), Color(0xFFC80000), Color(0xFF660000))))
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFA0A0), Color(0x33FF0000))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (active) Icons.Filled.PowerSettingsNew else Icons.Filled.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        Text(
            if (active) "Matikan Panel" else "Aktifkan Panel",
            Modifier.weight(1f),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
    }
}

@Composable
fun StatCard(icon: ImageVector, label: String, value: String, history: List<Float>, max: Float, modifier: Modifier = Modifier) {
    Column(modifier.glowCard().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Red, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, color = Muted, fontSize = 13.sp)
                Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Sparkline(history, max, Modifier.fillMaxWidth().padding(top = 8.dp).height(28.dp))
    }
}

@Composable
fun Sparkline(points: List<Float>, max: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val step = size.width / (HISTORY - 1)
        val startX = size.width - (points.size - 1) * step
        val line = Path()
        points.forEachIndexed { i, v ->
            val x = startX + i * step
            val y = size.height * (1f - (v / max).coerceIn(0f, 1f))
            if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(startX, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(Red.copy(alpha = 0.45f), Color.Transparent)))
        drawPath(line, Red, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

val switchColors: SwitchColors @Composable get() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = Red,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = Color(0xFF2A2A2A),
    uncheckedBorderColor = Color(0xFF4A4A4A),
)

@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Red.copy(alpha = 0.18f))

@Composable
fun ToggleRow(icon: ImageVector, title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Red, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Muted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = null, colors = switchColors)
    }
}

@Composable
fun ActionRow(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Red, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Muted, fontSize = 12.sp)
        }
        Text("Bersihkan", color = Red, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppIcon(app: AppInfo, size: Dp) {
    val bmp = remember(app.pkg) { app.icon.toBitmap(144, 144).asImageBitmap() }
    Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(14.dp)))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesTab(games: List<AppInfo>, onAdd: () -> Unit, onRemove: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        SectionTitle("Game Saya", "Ketuk untuk main, tekan lama untuk opsi")
        if (games.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = Red.copy(alpha = 0.6f), modifier = Modifier.size(72.dp))
                Text("Belum ada game", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Text(
                    "Tambah game",
                    color = Red,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onAdd).padding(12.dp),
                )
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(games, key = { it.pkg }) { app ->
                var menu by remember { mutableStateOf(false) }
                Column(
                    Modifier
                        .glowCard()
                        .combinedClickable(
                            onClickLabel = "Main ${app.label}",
                            onLongClickLabel = "Opsi",
                            onLongClick = { menu = true },
                            onClick = { launchGame(ctx, app.pkg) },
                        )
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AppIcon(app, 60.dp)
                    Text(
                        app.label,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Hapus dari daftar") }, onClick = { menu = false; onRemove(app.pkg) })
                    }
                }
            }
        }
    }
}

@Composable
fun AddTab(apps: List<AppInfo>, games: Set<String>, onToggle: (String, Boolean) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SectionTitle("Tambah Game", "Pilih aplikasi yang mau masuk daftar")
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            items(apps, key = { it.pkg }) { app ->
                val on = app.pkg in games
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Red.copy(alpha = 0.12f) else Color.Transparent)
                        .toggleable(value = on, role = Role.Switch) { onToggle(app.pkg, it) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app, 42.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(app.label, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (app.isGame) Text("Terdeteksi sebagai game", color = Red, fontSize = 12.sp)
                    }
                    Switch(checked = on, onCheckedChange = null, colors = switchColors)
                }
            }
        }
    }
}

@Composable
fun AboutTab() {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var dndOk by remember { mutableStateOf(nm.isNotificationPolicyAccessGranted) }
    LifecycleResumeEffect(Unit) {
        canDraw = Settings.canDrawOverlays(ctx)
        dndOk = nm.isNotificationPolicyAccessGranted
        onPauseOrDispose { }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .padding(top = 32.dp)
                .size(110.dp)
                .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = Red, spotColor = Red)
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.radialGradient(listOf(Color(0xFFB00000), Color(0xFF0A0A0A))))
        ) { Image(painterResource(R.drawable.ic_fg), contentDescription = "Logo", modifier = Modifier.fillMaxSize()) }
        Header()
        Text("Versi 1.0", color = Muted, fontSize = 12.sp)
        Text(
            "Gratis selamanya. Tanpa iklan, tanpa token, tanpa akun.",
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glowCard()) {
            PermissionRow("Tampil di atas aplikasi lain", "Wajib untuk panel mengambang", canDraw) { openOverlaySettings(ctx) }
            RowDivider()
            PermissionRow("Akses Jangan Ganggu", "Untuk Mode Game", dndOk) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        }
    }
}

@Composable
fun PermissionRow(title: String, desc: String, granted: Boolean, onGrant: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !granted, role = Role.Button, onClick = onGrant).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Muted, fontSize = 12.sp)
        }
        Text(if (granted) "Diizinkan" else "Izinkan", color = if (granted) Muted else Red, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "Beranda" to Icons.Filled.Home,
        "Game" to Icons.Filled.SportsEsports,
        "Tambah" to Icons.Filled.AddCircle,
        "Tentang" to Icons.Filled.Info,
    )
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(20.dp, shape, ambientColor = Red, spotColor = Red)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1C0809), Color(0xFF070303))))
            .border(1.dp, Brush.verticalGradient(listOf(Red.copy(alpha = 0.7f), Color.Transparent)), shape)
            .padding(vertical = 10.dp)
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(selected = on, role = Role.Tab) { onSelect(i) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = null, tint = if (on) Red else Muted, modifier = Modifier.size(26.dp))
                Text(label, color = if (on) Red else Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .width(28.dp)
                        .height(3.dp)
                        .background(if (on) Red else Color.Transparent, CircleShape)
                )
            }
        }
    }
}
