package id.gamespace

import android.app.NotificationManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val gloss = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.22f),
    0.5f to Color.White.copy(alpha = 0.03f),
    0.51f to Color.Transparent,
)

private fun Modifier.draggable(onDrag: (Offset) -> Unit) =
    pointerInput(Unit) { detectDragGestures { change, delta -> change.consume(); onDrag(delta) } }

/** Isi jendela mengambang: gelembung kecil, atau panel penuh saat [expanded]. */
@Composable
fun OverlayPanel(
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onDrag: (Offset) -> Unit,
    onClose: () -> Unit,
    onSettings: () -> Unit,
) {
    if (expanded) FullPanel(onExpand, onDrag, onClose, onSettings) else Bubble(onDrag) { onExpand(true) }
}

@Composable
private fun Bubble(onDrag: (Offset) -> Unit, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(10.dp)
            .size(58.dp)
            .draggable(onDrag)
            .shadow(16.dp, CircleShape, ambientColor = Red, spotColor = Red)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFB00000), Color(0xFF140404))))
            .drawBehind { drawRect(gloss) }
            .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFA0A0), Red)), CircleShape)
            .clickable(onClickLabel = "Buka panel game", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Image(painterResource(R.drawable.ic_fg), contentDescription = "Panel game", modifier = Modifier.fillMaxSize()) }
}

@Composable
private fun FullPanel(onExpand: (Boolean) -> Unit, onDrag: (Offset) -> Unit, onClose: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    val cpuH = remember { mutableStateListOf<Float>() }
    val ramH = remember { mutableStateListOf<Float>() }
    val tempH = remember { mutableStateListOf<Float>() }
    var dndOn by remember { mutableStateOf(nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) }
    var analytics by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val s = withContext(Dispatchers.IO) { Stats.read(ctx) }
            snap = s
            cpuH.push((s.cpu ?: 0).toFloat())
            ramH.push(s.ramPct.toFloat())
            tempH.push(s.tempTenths / 10f)
            delay(1000)
        }
    }

    Column(
        Modifier
            .padding(14.dp)
            .width(380.dp)
            .glowCard(RoundedCornerShape(28.dp), glow = 22.dp)
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
    ) {
        // Pegangan untuk menggeser panel.
        Box(Modifier.fillMaxWidth().height(22.dp).draggable(onDrag), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) { Box(Modifier.width(34.dp).height(3.dp).background(Color.White.copy(alpha = 0.85f), CircleShape)) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .shadow(10.dp, CircleShape, ambientColor = Red, spotColor = Red)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF3A0808), Color(0xFF0A0303))))
                    .drawBehind { drawRect(gloss) }
                    .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFF8A8A), Red)), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.RocketLaunch, contentDescription = null, tint = Red, modifier = Modifier.size(28.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White)) { append("Game ") }
                        withStyle(SpanStyle(color = Red)) { append("Booster") }
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                )
                Text("Main lebih lancar, tanpa lag", color = Muted, fontSize = 11.sp, fontStyle = FontStyle.Italic)
            }
            RoundButton(Icons.Filled.Remove, "Kecilkan panel") { onExpand(false) }
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.Filled.Close, "Tutup panel", onClose)
        }

        val s = snap
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().glowCard(RoundedCornerShape(20.dp), glow = 6.dp).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCell(Icons.Filled.Memory, s?.cpu?.let { "$it%" } ?: "—", "CPU")
            CellDivider()
            StatCell(Icons.Filled.DeveloperBoard, s?.let { "${it.ramPct}%" } ?: "—", "RAM")
            CellDivider()
            StatCell(Icons.Filled.Thermostat, s?.let { "%.0f°C".format(it.tempTenths / 10f) } ?: "—", "Suhu")
            CellDivider()
            StatCell(Icons.Filled.BatteryFull, s?.let { "${it.battery}%" } ?: "—", "Baterai")
        }

        if (analytics) {
            Column(
                Modifier.padding(top = 10.dp).fillMaxWidth().glowCard(RoundedCornerShape(20.dp), glow = 6.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MiniGraph("CPU", cpuH, 100f)
                MiniGraph("RAM", ramH, 100f)
                MiniGraph("Suhu", tempH, 60f)
            }
        }

        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OptimizeButton(result ?: "Optimalkan", Modifier.weight(1f)) {
                scope.launch {
                    result = "Membersihkan…"
                    val mb = withContext(Dispatchers.IO) { Stats.cleanRam(ctx) }
                    result = "+$mb MB bebas"
                    delay(2500)
                    result = null
                }
            }
            Tile(Icons.Filled.SportsEsports, "Mode\nGame", dndOn) {
                if (!nm.isNotificationPolicyAccessGranted) {
                    toast(ctx, "Beri izin Jangan Ganggu di tab Tentang dulu")
                } else {
                    nm.setInterruptionFilter(
                        if (dndOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    )
                    dndOn = !dndOn
                }
            }
            Tile(Icons.Filled.BarChart, "Analitik", analytics) { analytics = !analytics }
            Tile(Icons.Filled.Settings, "Pengaturan", false, onSettings)
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .glowCard(CircleShape, glow = 8.dp)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.StatCell(icon: ImageVector, value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = Red, modifier = Modifier.size(26.dp))
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(label, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun CellDivider() = Box(Modifier.width(1.dp).height(44.dp).background(Red.copy(alpha = 0.3f)))

@Composable
private fun MiniGraph(label: String, history: List<Float>, max: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.width(40.dp))
        Sparkline(history, max, Modifier.weight(1f).height(22.dp))
    }
}

@Composable
private fun OptimizeButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(64.dp)
            .shadow(16.dp, shape, ambientColor = Red, spotColor = Red)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF4A4A), Color(0xFFC80000), Color(0xFF5E0000))))
            .drawBehind { drawRect(gloss) }
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFB0B0), Color(0x33FF0000))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Text(
            label,
            Modifier.weight(1f),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .size(60.dp)
            .glowCard(shape, glow = if (active) 14.dp else 6.dp)
            .background(if (active) Red.copy(alpha = 0.28f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (active) Red else Color.White, modifier = Modifier.size(24.dp))
        Text(label, color = Color.White, fontSize = 10.sp, lineHeight = 11.sp, textAlign = TextAlign.Center)
    }
}
