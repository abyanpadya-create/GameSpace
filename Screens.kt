package id.gamespace

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val sliderColors: SliderColors @Composable get() = SliderDefaults.colors(
    thumbColor = Red,
    activeTrackColor = Red,
    inactiveTrackColor = Color.White.copy(alpha = 0.15f),
)

@Composable
fun LinkButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Red,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
fun PresetChips(selected: Preset, onSelect: (Preset) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Red.copy(alpha = 0.4f), shape).padding(3.dp)
    ) {
        Preset.entries.forEach { p ->
            val on = p == selected
            Text(
                p.label,
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFFFF4A4A), Color(0xFF8A0000))) else SolidColor(Color.Transparent))
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(p) }
                    .padding(vertical = 8.dp),
                color = if (on) Color.White else Muted,
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun AppPicker(apps: List<AppInfo>, selected: Set<String>, onToggle: (String, Boolean) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        items(apps, key = { it.pkg }) { app ->
            val on = app.pkg in selected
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesTab(apps: List<AppInfo>, games: Set<String>, setGames: (Set<String>) -> Unit) {
    val ctx = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AppInfo?>(null) }
    val mine = apps.filter { it.pkg in games }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (adding) {
                SectionTitle("Tambah Game", "Pilih aplikasi yang mau masuk daftar", Modifier.weight(1f))
                LinkButton("Selesai") { adding = false }
            } else {
                SectionTitle("Game Saya", "Ketuk untuk main, tekan lama untuk profil", Modifier.weight(1f))
                LinkButton("+ Tambah") { adding = true }
            }
        }
        if (adding) {
            AppPicker(apps, games) { pkg, on -> setGames(if (on) games + pkg else games - pkg) }
            return@Column
        }
        if (mine.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = Red.copy(alpha = 0.6f), modifier = Modifier.size(72.dp))
                Text("Belum ada game", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                LinkButton("Tambah game") { adding = true }
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(mine, key = { it.pkg }) { app ->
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
                    Text(Prefs.profile(ctx, app.pkg).preset.label, color = Red, fontSize = 10.sp)
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Profil game") }, onClick = { menu = false; editing = app })
                        DropdownMenuItem(text = { Text("Hapus dari daftar") }, onClick = { menu = false; setGames(games - app.pkg) })
                    }
                }
            }
        }
    }
    editing?.let { app -> ProfileDialog(app) { editing = null } }
}

@Composable
fun ProfileDialog(app: AppInfo, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var pr by remember { mutableStateOf(Prefs.profile(ctx, app.pkg)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF160808),
        title = { Text("Profil ${app.label}", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PresetChips(pr.preset) { pr = Profile.of(it) }
                ToggleRow(Icons.Filled.DoNotDisturbOn, "Jangan Ganggu", "Aktif saat game ini dibuka", pr.dnd) { pr = pr.copy(dnd = it) }
                ToggleRow(Icons.Filled.DeleteSweep, "Bersihkan memori", "Tutup aplikasi latar saat mulai", pr.autoClean) {
                    pr = pr.copy(autoClean = it)
                }
                ToggleRow(Icons.Filled.BrightnessHigh, "Kunci kecerahan", "Matikan kecerahan otomatis", pr.brightness >= 0) {
                    pr = pr.copy(brightness = if (it) 200 else -1)
                }
                if (pr.brightness >= 0) {
                    Slider(
                        value = pr.brightness.toFloat(),
                        onValueChange = { pr = pr.copy(brightness = it.roundToInt()) },
                        valueRange = 10f..255f,
                        colors = sliderColors,
                    )
                }
            }
        },
        confirmButton = {
            LinkButton("Simpan") {
                Prefs.saveProfile(ctx, app.pkg, pr)
                onDismiss()
            }
        },
        dismissButton = { LinkButton("Batal", onDismiss) },
    )
}

@Composable
fun StatsTab(apps: List<AppInfo>, games: Set<String>) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(Stats.hasUsageAccess(ctx)) }
    var sessions by remember { mutableStateOf<List<PlaySession>?>(null) }
    LifecycleResumeEffect(Unit) {
        granted = Stats.hasUsageAccess(ctx)
        onPauseOrDispose { }
    }
    LaunchedEffect(granted, games) {
        if (granted) {
            val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            sessions = withContext(Dispatchers.IO) { buildSessions(Stats.usageEvents(ctx, since), games) }
        }
    }
    val labels = remember(apps) { apps.associate { it.pkg to it.label } }

    Column(Modifier.fillMaxSize()) {
        SectionTitle("Statistik", "Waktu bermain 7 hari terakhir")
        if (!granted) {
            Column(Modifier.padding(16.dp).fillMaxWidth().glowCard()) {
                PermissionRow("Akses penggunaan", "Dibutuhkan untuk menghitung waktu bermain", false) {
                    openSystemSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS)
                }
            }
            return@Column
        }
        val list = sessions
        if (list == null) {
            Text("Menghitung…", color = Muted, modifier = Modifier.padding(20.dp))
            return@Column
        }
        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val perGame = list.groupBy { it.pkg }.mapValues { (_, v) -> v.sumOf { it.ms } }.toList().sortedByDescending { it.second }
        val top = perGame.firstOrNull()?.second?.coerceAtLeast(1L) ?: 1L
        val fmt = SimpleDateFormat("EEE d MMM, HH:mm", Locale.forLanguageTag("id"))

        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCard("Hari ini", formatDuration(list.filter { it.start >= midnight }.sumOf { it.ms }), Modifier.weight(1f))
            SummaryCard("7 hari", formatDuration(list.sumOf { it.ms }), Modifier.weight(1f))
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty()) item { Text("Belum ada sesi bermain tercatat.", color = Muted) }
            if (perGame.isNotEmpty()) item { Text("Per game", color = Color.White, fontWeight = FontWeight.Bold) }
            items(perGame) { (pkg, ms) ->
                Column {
                    Row {
                        Text(labels[pkg] ?: pkg, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatDuration(ms), color = Muted, fontSize = 13.sp)
                    }
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).background(Color.White.copy(alpha = 0.08f), CircleShape)) {
                        Box(Modifier.fillMaxWidth(ms.toFloat() / top).height(6.dp).background(Red, CircleShape))
                    }
                }
            }
            if (list.isNotEmpty()) item { Text("Riwayat sesi", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)) }
            items(list.sortedByDescending { it.start }.take(30)) { s ->
                Row(Modifier.fillMaxWidth().glowCard(RoundedCornerShape(14.dp), glow = 4.dp).padding(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(labels[s.pkg] ?: s.pkg, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fmt.format(Date(s.start)), color = Muted, fontSize = 11.sp)
                    }
                    Text(formatDuration(s.ms), color = Red, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier) {
    Column(modifier.glowCard().padding(14.dp)) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}

private val phonePerms = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)

private fun hasMic(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun hasPhone(c: Context) = phonePerms.all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

@Composable
fun SettingsTab(apps: List<AppInfo>?) {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var dndOk by remember { mutableStateOf(nm.isNotificationPolicyAccessGranted) }
    var canWrite by remember { mutableStateOf(Settings.System.canWrite(ctx)) }
    var usage by remember { mutableStateOf(Stats.hasUsageAccess(ctx)) }
    var phone by remember { mutableStateOf(hasPhone(ctx)) }
    var thermal by remember { mutableFloatStateOf(Prefs.thermalLimit(ctx).toFloat()) }
    var whitelist by remember { mutableStateOf(Prefs.whitelist(ctx)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { phone = hasPhone(ctx) }
    var mic by remember { mutableStateOf(hasMic(ctx)) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic = hasMic(ctx) }
    var shizuku by remember { mutableStateOf(Fps.granted()) }
    var crossColor by remember { mutableStateOf(Prefs.crossColor(ctx)) }
    var crossShape by remember { mutableStateOf(Prefs.crossShape(ctx)) }

    LifecycleResumeEffect(Unit) {
        canDraw = Settings.canDrawOverlays(ctx)
        dndOk = nm.isNotificationPolicyAccessGranted
        canWrite = Settings.System.canWrite(ctx)
        usage = Stats.hasUsageAccess(ctx)
        phone = hasPhone(ctx)
        mic = hasMic(ctx)
        shizuku = Fps.granted()
        onPauseOrDispose { }
    }

    if (picking && apps != null) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Pengecualian Memori", "Aplikasi ini tidak ikut ditutup", Modifier.weight(1f))
                LinkButton("Selesai") { picking = false }
            }
            AppPicker(apps, whitelist) { pkg, on ->
                whitelist = if (on) whitelist + pkg else whitelist - pkg
                Prefs.saveWhitelist(ctx, whitelist)
            }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .padding(top = 24.dp)
                .size(96.dp)
                .shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = Red, spotColor = Red)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.radialGradient(listOf(Color(0xFFB00000), Color(0xFF0A0A0A))))
        ) { Image(painterResource(R.drawable.ic_fg), contentDescription = "Logo", modifier = Modifier.fillMaxSize()) }
        Header()
        Text("Versi 1.0 · Gratis, tanpa iklan, tanpa token", color = Muted, fontSize = 12.sp)

        SettingsGroup("Izin") {
            PermissionRow("Tampil di atas aplikasi lain", "Wajib untuk panel mengambang", canDraw) {
                openSystemSettings(ctx, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, withPackage = true)
            }
            RowDivider()
            PermissionRow("Akses Jangan Ganggu", "Untuk Mode Game", dndOk) {
                openSystemSettings(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
            RowDivider()
            PermissionRow("Ubah setelan sistem", "Untuk kunci kecerahan", canWrite) {
                openSystemSettings(ctx, Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackage = true)
            }
            RowDivider()
            PermissionRow("Akses penggunaan", "Untuk statistik bermain", usage) {
                openSystemSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS)
            }
            RowDivider()
            PermissionRow("Telepon", "Angkat atau tolak panggilan dari panel", phone) { askPhone.launch(phonePerms) }
            RowDivider()
            PermissionRow("Mikrofon", "Supaya rekaman layar ada suaranya", mic) { askMic.launch(Manifest.permission.RECORD_AUDIO) }
            RowDivider()
            PermissionRow("Shizuku", "Untuk menampilkan FPS. Buka app Shizuku dan jalankan dulu", shizuku) {
                if (Fps.installed()) Fps.request() else toast(ctx, "Shizuku belum berjalan. Pasang & jalankan app Shizuku dulu")
            }
        }

        SettingsGroup("Crosshair") {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).background(Color(0xFF303030), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Crosshair(Color(crossColor), crossShape)
                }
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CROSS_COLORS.forEach { col ->
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(col))
                                    .border(if (col == crossColor) 3.dp else 1.dp, if (col == crossColor) Color.White else Muted, CircleShape)
                                    .clickable(onClickLabel = "Pilih warna") { crossColor = col; Prefs.setCross(ctx, crossColor, crossShape) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CROSS_SHAPES.forEachIndexed { i, name ->
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (i == crossShape) Red.copy(alpha = 0.35f) else Color(0xFF202020))
                                    .border(1.dp, if (i == crossShape) Red else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable(onClickLabel = name) { crossShape = i; Prefs.setCross(ctx, crossColor, crossShape) },
                                contentAlignment = Alignment.Center,
                            ) { Crosshair(Color(crossColor), i, Modifier.size(30.dp)) }
                        }
                    }
                }
            }
            Text(
                "Nyalakan ulang crosshair di panel untuk melihat perubahan",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }

        SettingsGroup("Game") {
            ActionRow(Icons.Filled.DeleteSweep, "Pengecualian memori", "${whitelist.size} aplikasi tidak ikut ditutup", "Atur") {
                picking = true
            }
            RowDivider()
            Column(Modifier.padding(16.dp)) {
                Text("Batas suhu: ${thermal.roundToInt()}°C", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Panel memberi peringatan dan membersihkan memori jika lewat", color = Muted, fontSize = 12.sp)
                Slider(
                    value = thermal,
                    onValueChange = { thermal = it },
                    onValueChangeFinished = { Prefs.setThermalLimit(ctx, thermal.roundToInt()) },
                    valueRange = 35f..50f,
                    steps = 14,
                    colors = sliderColors,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        color = Red,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp, bottom = 8.dp),
    )
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glowCard()) { content() }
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
