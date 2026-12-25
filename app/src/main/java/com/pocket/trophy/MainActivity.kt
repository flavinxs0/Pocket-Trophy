package com.pocket.trophy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay

private val Background = Color(0xFF090A12)
private val Panel = Color(0xFF171827)
private val Purple = Color(0xFF9B5CFF)
private val Gold = Color(0xFFFFC857)
private val Muted = Color(0xFF9A9BB0)
private val pages = listOf("INÍCIO", "BIBLIOTECA", "TROFÉUS", "PERFIL", "CONFIGURAÇÕES")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PocketTrophyApp() }
    }
}

private data class InstalledApp(val label: String, val packageName: String, val icon: Bitmap)
private data class GameAchievement(val id: Int, val name: String, val gamerscore: Int, val description: String, val group: String)

private fun loadGearsAchievements(context: Context): List<GameAchievement> = runCatching {
    val json = org.json.JSONObject(context.assets.open("gears_of_war_achievements.json").bufferedReader().use { it.readText() })
    val array = json.getJSONArray("achievements")
    (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        GameAchievement(item.getInt("id"), item.getString("name"), item.getInt("gamerscore"),
            item.getString("description"), item.getString("group"))
    }
}.getOrDefault(emptyList())

@Composable
private fun PocketTrophyApp() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val pm = context.packageManager
    val prefs = remember { context.getSharedPreferences("pocket_trophy", Context.MODE_PRIVATE) }
    var page by remember { mutableStateOf("INÍCIO") }
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    val gearsAchievements = remember { loadGearsAchievements(context) }
    var playerName by remember { mutableStateOf(prefs.getString("player_name", "Player") ?: "Player") }
    var xp by remember { mutableIntStateOf(prefs.getInt("xp", 0)) }
    var wallpaper by remember { mutableIntStateOf(prefs.getInt("wallpaper", 0)) }
    var showControl by remember { mutableStateOf(false) }
    var appCount by remember { mutableIntStateOf(0) }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f) }
    var brightness by remember { mutableFloatStateOf(.65f) }

    fun refreshApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .mapNotNull { info: ResolveInfo ->
                runCatching {
                    val drawable = info.loadIcon(pm)
                    val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, 96, 96)
                    drawable.draw(canvas)
                    InstalledApp(info.loadLabel(pm).toString(), info.activityInfo.packageName, bmp)
                }.getOrNull()
            }.sortedBy { it.label.lowercase() }
        appCount = apps.size
    }

    LaunchedEffect(Unit) { refreshApps() }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshApps()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Background, surface = Panel, primary = Purple,
        secondary = Gold, onBackground = Color.White, onSurface = Color.White
    )) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    when (wallpaper % 3) {
                        1 -> listOf(Color(0xFF17102D), Background, Color(0xFF25142D))
                        2 -> listOf(Color(0xFF101D31), Background, Color(0xFF25152A))
                        else -> listOf(Color(0xFF24132E), Background, Color(0xFF090A12))
                    }
                )
            ).onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> { page = pages[(pages.indexOf(page) - 1).mod(pages.size)]; true }
                        Key.DirectionRight -> { page = pages[(pages.indexOf(page) + 1).mod(pages.size)]; true }
                        Key.Escape, Key.Back -> { if (showControl) showControl = false else page = "INÍCIO"; true }
                        else -> false
                    }
                } else false
            }.focusable()
        ) {
            Row(Modifier.fillMaxSize().padding(24.dp)) {
                Column(Modifier.width(210.dp).fillMaxHeight()) {
                    Text("POCKET", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    Text("TROPHY", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(28.dp))
                    pages.forEach { item ->
                        val active = page == item
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .background(if (active) Purple.copy(alpha = .25f) else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { page = item }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                        ) {
                            Text(item, color = if (active) Color.White else Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("$playerName  •  Nível ${1 + xp / 100}", color = Gold, fontSize = 12.sp)
                    Text("$xp XP", color = Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.width(22.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(page, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("POCKET TROPHY  /  0.2.0", color = Muted, fontSize = 10.sp)
                            Spacer(Modifier.width(12.dp))
                            TextButton(onClick = { showControl = true }) { Text("CENTRAL  ⚙", color = Gold) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    AnimatedContent(targetState = page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { current ->
                        when (current) {
                            "INÍCIO" -> {
                                Column(Modifier.fillMaxSize()) {
                                    Text("SEU UNIVERSO GAMER", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(10.dp))
                                    Text("Tudo pronto para jogar?", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                    Text("Sua biblioteca, conquistas e perfil em um só lugar.", color = Muted)
                                    Spacer(Modifier.height(25.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        HomeTile("BIBLIOTECA", "$appCount aplicativos", { page = "BIBLIOTECA" }, Modifier.weight(1f))
                                        HomeTile("TROFÉUS", "Sua coleção", { page = "TROFÉUS" }, Modifier.weight(1f))
                                        HomeTile("PERFIL", "$xp XP • nível ${1 + xp / 100}", { page = "PERFIL" }, Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(22.dp))
                                    Text("ABERTOS RECENTEMENTE", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("Seus aplicativos aparecem na Biblioteca. Selecione um para iniciar.", color = Muted, fontSize = 12.sp)
                                }
                            }
                            "BIBLIOTECA" -> {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("$appCount aplicativos instalados", color = Muted, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { refreshApps() }) { Text("ATUALIZAR") }
                                    }
                                    LazyVerticalGrid(columns = GridCells.Adaptive(118.dp), contentPadding = PaddingValues(4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(apps, key = { it.packageName }) { app ->
                                            Column(
                                                Modifier.background(Panel.copy(alpha = .92f), RoundedCornerShape(14.dp))
                                                    .clickable { pm.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity) }
                                                    .padding(12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Image(app.icon.asImageBitmap(), contentDescription = app.label, modifier = Modifier.size(54.dp))
                                                Spacer(Modifier.height(8.dp))
                                                Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 2)
                                            }
                                        }
                                    }
                                }
                            }
                            "TROFÉUS" -> {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                    Text("SUA JORNADA, SUAS CONQUISTAS", color = Gold, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        StatTile("PLATINA", "0")
                                        StatTile("OURO", "0")
                                        StatTile("PRATA", "0")
                                        StatTile("BRONZE", "0")
                                    }
                                    Spacer(Modifier.height(18.dp))
                                    Text("GEARS OF WAR  •  XBOX 360", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Text("\${gearsAchievements.size}/57 conquistas no catálogo  •  0/1.250 G desbloqueados", color = Gold, fontSize = 12.sp)
                                    Text("Jogo base: 49 conquistas / 1.000 G  •  DLC: 8 conquistas / 250 G", color = Muted, fontSize = 11.sp)
                                    Spacer(Modifier.height(14.dp))
                                    if (gearsAchievements.isEmpty()) {
                                        Text("Não foi possível carregar o catálogo de conquistas.", color = Muted)
                                    } else {
                                        val groups = listOf(
                                            "base" to "JOGO BASE",
                                            "hidden_fronts" to "DLC — HIDDEN FRONTS",
                                            "title_update" to "DLC — TITLE UPDATE"
                                        )
                                        groups.forEach { (groupId, groupTitle) ->
                                            val groupItems = gearsAchievements.filter { it.group == groupId }
                                            if (groupItems.isNotEmpty()) {
                                                Text(groupTitle, color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                                    modifier = Modifier.padding(top = 12.dp, bottom = 7.dp))
                                                groupItems.forEach { achievement ->
                                                    Row(
                                                        Modifier.fillMaxWidth().padding(bottom = 7.dp)
                                                            .background(Panel, RoundedCornerShape(12.dp)).padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(Modifier.weight(1f)) {
                                                            Text(achievement.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                            Text(achievement.description, color = Muted, fontSize = 10.sp)
                                                            Text("BLOQUEADA", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                        Text("\${achievement.gamerscore} G", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Text("Os desbloqueios serão ativados conforme os eventos reais do jogo forem conectados ao Pocket Trophy. Nenhuma conquista é liberada automaticamente.", color = Muted, fontSize = 11.sp)
                                }
                            }
                            "PERFIL" -> {
                                Column {
                                    Text(playerName, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                    Text("PERFIL POCKET TROPHY", color = Gold)
                                    Spacer(Modifier.height(14.dp))
                                    Text("NÍVEL ${1 + xp / 100}", color = Purple, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    Text("$xp / 100 XP para o próximo nível", color = Muted)
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(progress = { (xp % 100) / 100f }, modifier = Modifier.width(260.dp), color = Gold)
                                    Spacer(Modifier.height(14.dp))
                                    Button(onClick = { xp += 25; prefs.edit().putInt("xp", xp).apply() }) { Text("REGISTRAR +25 XP") }
                                    OutlinedTextField(value = playerName, onValueChange = { playerName = it; prefs.edit().putString("player_name", it).apply() }, label = { Text("Nome do jogador") }, singleLine = true)
                                }
                            }
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("PERSONALIZAÇÃO", color = Gold, fontWeight = FontWeight.Bold)
                                    Text("Tema escuro • orientação horizontal • touchscreen e controle Bluetooth/teclado", color = Muted)
                                    Text("PAPEL DE PAREDE", color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("ROXO NEON", "AZUL CÓSMICO", "VIOLETA").forEachIndexed { index, name ->
                                            FilterChip(selected = wallpaper == index, onClick = { wallpaper = index; prefs.edit().putInt("wallpaper", index).apply() }, label = { Text(name) })
                                        }
                                    }
                                    Text("ATALHOS DO ANDROID", color = Color.White, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } }) { Text("TELA") }
                                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) } }) { Text("SOM") }
                                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } }) { Text("BLUETOOTH") }
                                        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } }) { Text("WI-FI") }
                                    }
                                    Text("A biblioteca acompanha instalações e remoções enquanto o launcher está aberto.", color = Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (showControl) {
                Dialog(onDismissRequest = { showControl = false }) {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("CENTRAL DE CONTROLE", color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showControl = false }) { Text("FECHAR") }
                        }
                        Text("VOLUME  ${volume.toInt()}/${maxVolume.toInt()}", color = Color.White)
                        Slider(value = volume, onValueChange = { volume = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }, valueRange = 0f..maxVolume)
                        Text("BRILHO  ${(brightness * 100).toInt()}%", color = Color.White)
                        Slider(value = brightness, onValueChange = {
                            brightness = it
                            activity?.window?.attributes = activity.window.attributes.apply { screenBrightness = it }
                        }, valueRange = .05f..1f)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("BLUETOOTH") }
                            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text("WI-FI") }
                            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }) { Text("SISTEMA") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTile(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel.copy(alpha = .94f), RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(18.dp)) {
        Text(title, color = Purple, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    Column(Modifier.background(Panel, RoundedCornerShape(14.dp)).padding(14.dp).width(92.dp)) {
        Text(value, color = Gold, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 10.sp)
    }
}
