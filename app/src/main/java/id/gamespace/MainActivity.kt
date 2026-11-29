package id.gamespace

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE53935),
                    secondary = Color(0xFFFF7043),
                    background = Color(0xFF0E0E10),
                    surface = Color(0xFF17171A),
                )
            ) { App() }
        }
    }
}

fun startOverlay(c: Context) = c.startForegroundService(Intent(c, OverlayService::class.java))

fun launchGame(c: Context, pkg: String) {
    val intent = c.packageManager.getLaunchIntentForPackage(pkg)
    if (intent == null) {
        Toast.makeText(c, "Game tidak bisa dibuka", Toast.LENGTH_SHORT).show()
        return
    }
    if (Prefs.overlay(c) && Settings.canDrawOverlays(c)) startOverlay(c)
    c.startActivity(intent)
}

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = { TopAppBar(title = { Text("Game Space", fontWeight = FontWeight.Bold) }) },
        bottomBar = {
            NavigationBar {
                listOf("Game" to Icons.Default.PlayArrow, "Tambah" to Icons.Default.Add, "Lab" to Icons.Default.Settings)
                    .forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) },
                        )
                    }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val list = apps
            val g = games
            if (list == null || g == null) {
                Text("Memuat aplikasi…", Modifier.align(Alignment.Center))
            } else when (tab) {
                0 -> GamesTab(list.filter { it.pkg in g }) { setGames(g - it) }
                1 -> AddTab(list, g) { pkg, on -> setGames(if (on) g + pkg else g - pkg) }
                else -> LabTab()
            }
        }
    }
}

@Composable
fun AppIcon(app: AppInfo, size: Dp) {
    val bmp = remember(app.pkg) { app.icon.toBitmap(144, 144).asImageBitmap() }
    Image(bmp, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(14.dp)))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesTab(games: List<AppInfo>, onRemove: (String) -> Unit) {
    val ctx = LocalContext.current
    if (games.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text("Belum ada game.\nTambahkan dari tab Tambah.", textAlign = TextAlign.Center)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(games, key = { it.pkg }) { app ->
            var menu by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClickLabel = "Main ${app.label}",
                        onLongClickLabel = "Opsi",
                        onLongClick = { menu = true },
                        onClick = { launchGame(ctx, app.pkg) },
                    )
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppIcon(app, 64.dp)
                Text(
                    app.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Hapus dari Game Space") },
                        onClick = { menu = false; onRemove(app.pkg) },
                    )
                }
            }
        }
    }
}

@Composable
fun AddTab(apps: List<AppInfo>, games: Set<String>, onToggle: (String, Boolean) -> Unit) {
    LazyColumn {
        items(apps, key = { it.pkg }) { app ->
            val on = app.pkg in games
            ListItem(
                headlineContent = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { if (app.isGame) Text("Terdeteksi sebagai game") },
                leadingContent = { AppIcon(app, 40.dp) },
                trailingContent = { Switch(checked = on, onCheckedChange = null) },
                modifier = Modifier.toggleable(value = on, role = Role.Switch) { onToggle(app.pkg, it) },
            )
        }
    }
}

@Composable
fun LabTab() {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    var overlay by remember { mutableStateOf(Prefs.overlay(ctx)) }
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var dndOk by remember { mutableStateOf(nm.isNotificationPolicyAccessGranted) }

    // Cek ulang izin saat kembali dari layar Pengaturan.
    LifecycleResumeEffect(Unit) {
        canDraw = Settings.canDrawOverlays(ctx)
        dndOk = nm.isNotificationPolicyAccessGranted
        onPauseOrDispose { }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .toggleable(value = overlay, role = Role.Switch) { overlay = it; Prefs.setOverlay(ctx, it) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Panel mengambang", fontWeight = FontWeight.Bold)
                    Text("Muncul otomatis saat game dibuka dari sini", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = overlay, onCheckedChange = null)
            }
        }

        PermissionCard(
            title = "Tampil di atas aplikasi lain",
            desc = "Wajib untuk panel mengambang",
            granted = canDraw,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
        PermissionCard(
            title = "Akses Jangan Ganggu",
            desc = "Supaya tombol Jangan Ganggu di panel bisa dipakai",
            granted = dndOk,
        ) {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(enabled = canDraw, onClick = { startOverlay(ctx) }) { Text("Tampilkan panel") }
            OutlinedButton(onClick = { ctx.stopService(Intent(ctx, OverlayService::class.java)) }) { Text("Sembunyikan") }
        }

        Text(
            "Gratis selamanya. Tanpa iklan, tanpa token, tanpa akun.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
    }
}

@Composable
fun PermissionCard(title: String, desc: String, granted: Boolean, onGrant: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(if (granted) "Sudah diizinkan" else desc, style = MaterialTheme.typography.bodySmall)
            }
            if (!granted) Button(onClick = onGrant) { Text("Izinkan") }
        }
    }
}
