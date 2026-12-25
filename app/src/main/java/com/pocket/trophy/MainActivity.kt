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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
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
private val pages = listOf("INÍCIO", "JOGOS", "BIBLIOTECA", "COLEÇÕES", "TROFÉUS", "PERFIL", "CONFIGURAÇÕES")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PocketTrophyApp() }
    }
}

private data class InstalledApp(val label: String, val packageName: String, val icon: Bitmap)
private data class LocalPlayer(val id: String, val name: String, val xp: Int, val avatarUri: String?)

private fun readPlayers(prefs: android.content.SharedPreferences): List<LocalPlayer> = runCatching {
    val raw = prefs.getString("local_players", null) ?: return emptyList()
    val array = org.json.JSONArray(raw)
    (0 until array.length()).map { i ->
        val item = array.getJSONObject(i)
        LocalPlayer(item.getString("id"), item.getString("name"), item.optInt("xp", 0),
            item.optString("avatar", "").takeIf { it.isNotBlank() })
    }
}.getOrDefault(emptyList())

private fun writePlayers(prefs: android.content.SharedPreferences, players: List<LocalPlayer>, activeId: String) {
    val array = org.json.JSONArray()
    players.forEach { player ->
        array.put(org.json.JSONObject().put("id", player.id).put("name", player.name)
            .put("xp", player.xp).put("avatar", player.avatarUri ?: ""))
    }
    prefs.edit().putString("local_players", array.toString()).putString("active_player", activeId).apply()
}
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
    var players by remember {
        mutableStateOf(readPlayers(prefs).ifEmpty {
            if (prefs.contains("player_name") || prefs.contains("xp")) {
                val legacy = LocalPlayer(
                    java.util.UUID.randomUUID().toString(),
                    prefs.getString("player_name", "Player") ?: "Player",
                    prefs.getInt("xp", 0),
                    null
                )
                writePlayers(prefs, listOf(legacy), legacy.id)
                listOf(legacy)
            } else emptyList()
        })
    }
    var activePlayerId by remember { mutableStateOf(prefs.getString("active_player", "") ?: "") }
    var showAccountManager by remember { mutableStateOf(players.isEmpty()) }
    var creatingAccount by remember { mutableStateOf(false) }
    var newPlayerName by remember { mutableStateOf("") }
    var newAvatarUri by remember { mutableStateOf<String?>(null) }
    var playerName by remember { mutableStateOf(players.firstOrNull { it.id == activePlayerId }?.name ?: "Player") }
    var xp by remember { mutableIntStateOf(players.firstOrNull { it.id == activePlayerId }?.xp ?: 0) }
    val activePlayer = players.firstOrNull { it.id == activePlayerId }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            newAvatarUri = uri.toString()
        }
    }
    fun savePlayerProfile(name: String, points: Int, avatar: String?) {
        val updated = players.map { if (it.id == activePlayerId) it.copy(name = name, xp = points, avatarUri = avatar) else it }
        players = updated
        writePlayers(prefs, updated, activePlayerId)
    }
    fun createLocalPlayer() {
        val cleanName = newPlayerName.trim().ifBlank { "Player ${players.size + 1}" }
        val id = java.util.UUID.randomUUID().toString()
        val player = LocalPlayer(id, cleanName, 0, newAvatarUri)
        players = players + player
        activePlayerId = id
        playerName = cleanName
        xp = 0
        writePlayers(prefs, players, id)
        creatingAccount = false
        showAccountManager = false
        newPlayerName = ""
        newAvatarUri = null
    }
    var wallpaper by remember { mutableIntStateOf(prefs.getInt("wallpaper", 0)) }
    var showControl by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var collectionName by remember { mutableStateOf("") }
    var collections by remember { mutableStateOf<List<String>>(prefs.getStringSet("collections", emptySet<String>())?.toList()?.sorted() ?: emptyList()) }
    var favorites by remember { mutableStateOf<Set<String>>(prefs.getStringSet("favorites", emptySet<String>()) ?: emptySet()) }
    fun toggleFavorite(packageName: String) {
        favorites = if (packageName in favorites) favorites - packageName else favorites + packageName
        prefs.edit().putStringSet("favorites", favorites).apply()
    }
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
            var selectedAppIndex by remember { mutableIntStateOf(0) }
            val selectedApp = apps.getOrNull(selectedAppIndex.coerceIn(0, (apps.size - 1).coerceAtLeast(0)))
            if (page == "INÍCIO" && selectedApp != null) {
                Image(selectedApp.icon.asImageBitmap(), contentDescription = null,
                    modifier = Modifier.fillMaxSize().blur(54.dp).graphicsLayer {
                        alpha = 0.23f; scaleX = 1.45f; scaleY = 1.45f; translationX = size.width * 0.22f
                    })
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                    Background.copy(alpha = .98f), Background.copy(alpha = .82f),
                    Color(0xFF171022).copy(alpha = .52f), Background.copy(alpha = .72f)
                ))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                    Background.copy(alpha = .30f), Color.Transparent, Background.copy(alpha = .94f)
                ))))
            }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(Purple, Gold).forEach { Box(Modifier.size(9.dp).background(it, RoundedCornerShape(3.dp))) } }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(Color(0xFF6C43B5), Color(0xFFFFD98A)).forEach { Box(Modifier.size(9.dp).background(it, RoundedCornerShape(3.dp))) } }
                        }
                        Spacer(Modifier.width(14.dp)); Text("POCKET", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black); Text(" TROPHY", color = Gold, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(34.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("INÍCIO", "JOGOS", "BIBLIOTECA", "COLEÇÕES", "TROFÉUS").forEach { tab ->
                            Column(Modifier.clickable { page = tab }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (tab == "INÍCIO") "Jogos" else tab.lowercase().replaceFirstChar { it.uppercase() }, color = if (page == tab) Color.White else Muted, fontSize = 14.sp, fontWeight = if (page == tab) FontWeight.Bold else FontWeight.Normal)
                                Spacer(Modifier.height(5.dp)); Box(Modifier.width(if (page == tab) 28.dp else 0.dp).height(2.dp).background(Gold, RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                    TextButton(onClick = { showKeyboard = true }) { Text("⌕", color = Color.White, fontSize = 22.sp) }
                    TextButton(onClick = { page = "CONFIGURAÇÕES" }) { Text("⚙", color = Color.White, fontSize = 20.sp) }
                    Box(Modifier.clickable { showAccountManager = true }.padding(start = 8.dp)) { PlayerAvatar(activePlayer?.avatarUri, playerName, 38.dp) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .08f)))
                AnimatedContent(targetState = page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "ps5view") { current ->
                    when (current) {
                        "INÍCIO" -> {
                            Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(selected = searchText != "#FAVORITOS", onClick = { searchText = "" }, label = { Text("TODOS  " + apps.size) })
                                    FilterChip(selected = searchText == "#FAVORITOS", onClick = { searchText = "#FAVORITOS" }, label = { Text("FAVORITOS  " + favorites.size) })
                                    Spacer(Modifier.weight(1f)); Text(apps.size.toString() + " JOGOS E APLICATIVOS", color = Muted, fontSize = 10.sp)
                                }
                                val visibleApps = apps.filter { a -> if (searchText == "#FAVORITOS") a.packageName in favorites else searchText.isBlank() || a.label.contains(searchText, true) }
                                if (visibleApps.isNotEmpty()) {
                                    Row(Modifier.fillMaxWidth().height(166.dp).padding(start = 30.dp, top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        visibleApps.forEach { app ->
                                            val chosen = app.packageName == selectedApp?.packageName
                                            val tileScale by animateFloatAsState(if (chosen) 1.10f else 0.91f, animationSpec = spring(dampingRatio = .72f, stiffness = 280f), label = "tileScale")
                                            val tileGlow by animateFloatAsState(if (chosen) 1f else 0f, animationSpec = tween(260), label = "tileGlow")
                                            Column(Modifier.width(116.dp).graphicsLayer { scaleX = tileScale; scaleY = tileScale }
                                                .clickable { selectedAppIndex = apps.indexOf(app) }
                                                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .17f + .10f * tileGlow), Color.White.copy(alpha = .035f))), RoundedCornerShape(18.dp))
                                                .padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Image(app.icon.asImageBitmap(), contentDescription = app.label,
                                                    modifier = Modifier.size(78.dp).graphicsLayer { alpha = if (chosen) 1f else .76f })
                                                Spacer(Modifier.height(8.dp))
                                                Text(app.label, color = if (chosen) Color.White else Muted, fontSize = 10.sp, maxLines = 1, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 34.dp, top = 4.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("POCKET TROPHY  /  JOGOS", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp))
                                            AnimatedContent(targetState = selectedApp?.packageName, transitionSpec = {
                                                (fadeIn(tween(360)) + androidx.compose.animation.slideInVertically(tween(360)) { it / 5 }) togetherWith
                                                    (fadeOut(tween(180)) + androidx.compose.animation.slideOutVertically(tween(180)) { -it / 8 })
                                            }, label = "heroTitle") {
                                                Text(selectedApp?.label ?: "Sua biblioteca", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                            Spacer(Modifier.height(8.dp)); Text("Disponível neste dispositivo  •  Aplicativo Android", color = Color.White.copy(alpha = .68f), fontSize = 13.sp)
                                            Spacer(Modifier.height(22.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Button(onClick = { selectedApp?.let { pm.getLaunchIntentForPackage(it.packageName)?.let(context::startActivity) } }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Background), shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(horizontal = 28.dp, vertical = 13.dp)) { Text("▶  Jogar", fontWeight = FontWeight.Bold) }
                                                OutlinedButton(onClick = { selectedApp?.let { toggleFavorite(it.packageName) } }, shape = RoundedCornerShape(24.dp)) { Text(if (selectedApp?.packageName in favorites) "★ Favorito" else "☆ Favoritar", color = Color.White) }
                                                OutlinedButton(onClick = { page = "BIBLIOTECA" }, shape = RoundedCornerShape(24.dp)) { Text("Opções", color = Color.White) }
                                            }
                                            Spacer(Modifier.height(24.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                                                listOf("BIBLIOTECA" to (appCount.toString() + " itens"), "COLEÇÕES" to collections.size.toString(), "PERFIL" to ("Nível " + (1 + xp / 100)), "TROFÉUS" to "57 no catálogo").forEach { (k,v) -> Column { Text(k, color = Muted, fontSize = 9.sp); Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } }
                                            }
                                        }
                                        if (selectedApp != null) {
                                            AnimatedContent(targetState = selectedApp.packageName, transitionSpec = {
                                                (fadeIn(tween(420)) + androidx.compose.animation.scaleIn(initialScale = .82f, animationSpec = spring(dampingRatio = .68f))) togetherWith
                                                    (fadeOut(tween(220)) + androidx.compose.animation.scaleOut(targetScale = 1.12f, animationSpec = tween(220)))
                                            }, label = "heroArtwork") {
                                                Image(selectedApp.icon.asImageBitmap(), contentDescription = selectedApp.label,
                                                    modifier = Modifier.size(260.dp).padding(8.dp).graphicsLayer { shadowElevation = 24.dp.toPx() })
                                            }
                                        }
                                    }
                                } else { Column(Modifier.fillMaxSize().padding(42.dp), verticalArrangement = Arrangement.Center) { Text("Nenhum jogo encontrado", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold); Text("Instale aplicativos ou ajuste a pesquisa para preencher sua biblioteca.", color = Muted); Button(onClick = { page = "BIBLIOTECA"; searchText = "" }) { Text("Abrir biblioteca") } } }
                            }
                        }
                        "JOGOS", "BIBLIOTECA" -> Column(Modifier.fillMaxSize().padding(28.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("Biblioteca de jogos", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(apps.size.toString() + " aplicativos  •  " + favorites.size + " favoritos", color = Muted); TextButton(onClick = { showKeyboard = true }) { Text("PESQUISAR", color = Gold) }; TextButton(onClick = { refreshApps() }) { Text("ATUALIZAR", color = Gold) } }
                            LazyVerticalGrid(columns = GridCells.Adaptive(130.dp), contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { items(apps.filter { a -> if (searchText == "#FAVORITOS") a.packageName in favorites else searchText.isBlank() || a.label.contains(searchText, true) }, key = { it.packageName }) { app -> Column(Modifier.background(Color.White.copy(alpha = .07f), RoundedCornerShape(14.dp)).clickable { pm.getLaunchIntentForPackage(app.packageName)?.let(context::startActivity) }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Image(app.icon.asImageBitmap(), contentDescription = app.label, modifier = Modifier.size(64.dp)); Spacer(Modifier.height(9.dp)); Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 2); Text(if (app.packageName in favorites) "★ FAVORITO" else "☆ FAVORITAR", color = Gold, fontSize = 9.sp, modifier = Modifier.clickable { toggleFavorite(app.packageName) }.padding(6.dp)) } } }
                        }
                        "COLEÇÕES" -> Column(Modifier.fillMaxSize().padding(34.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text("Coleções", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold); Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(value = collectionName, onValueChange = { collectionName = it }, label = { Text("Nome da coleção") }, modifier = Modifier.weight(1f), singleLine = true); Button(onClick = { val n = collectionName.trim(); if (n.isNotEmpty()) { collections = (collections + n).distinct().sorted(); prefs.edit().putStringSet("collections", collections.toSet()).apply(); collectionName = "" } }) { Text("CRIAR") } }; collections.forEach { n -> Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Text(n, color = Color.White, modifier = Modifier.weight(1f)); TextButton(onClick = { collections = collections - n; prefs.edit().putStringSet("collections", collections.toSet()).apply() }) { Text("REMOVER", color = Gold) } } } }
                        "TROFÉUS" -> Column(Modifier.fillMaxSize().padding(30.dp).verticalScroll(rememberScrollState())) { Text("Troféus", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold); Text("CONQUISTAS POCKET TROPHY  •  GEARS OF WAR", color = Gold, modifier = Modifier.padding(top = 12.dp)); Text("57 conquistas catalogadas • desbloqueios aguardam integração com eventos reais do jogo.", color = Muted); gearsAchievements.forEach { a -> Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(Panel, RoundedCornerShape(10.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(a.name, color = Color.White, fontWeight = FontWeight.Bold); Text(a.description, color = Muted, fontSize = 10.sp); Text("BLOQUEADA", color = Muted, fontSize = 9.sp) }; Text(a.gamerscore.toString() + " G", color = Gold) } } }
                        "PERFIL" -> Column(Modifier.fillMaxSize().padding(34.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { PlayerAvatar(activePlayer?.avatarUri, playerName, 82.dp); Text(playerName, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold); Text("NÍVEL " + (1 + xp / 100) + "  •  " + xp + " XP", color = Gold); LinearProgressIndicator(progress = { (xp % 100) / 100f }, modifier = Modifier.width(280.dp), color = Gold); Button(onClick = { xp += 25; savePlayerProfile(playerName, xp, activePlayer?.avatarUri) }) { Text("REGISTRAR +25 XP") }; OutlinedTextField(value = playerName, onValueChange = { playerName = it; savePlayerProfile(it, xp, activePlayer?.avatarUri) }, label = { Text("Nome do jogador") }); TextButton(onClick = { showAccountManager = true }) { Text("TROCAR / GERENCIAR PERFIS", color = Gold) } }
                        else -> Column(Modifier.fillMaxSize().padding(34.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) { Text("Configurações", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold); Text("Interface adaptada do PS5 Emu Shell para Android • identidade Pocket Trophy.", color = Muted); Text("APARÊNCIA", color = Gold, fontWeight = FontWeight.Bold); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("ROXO NEON", "AZUL CÓSMICO", "VIOLETA").forEachIndexed { i,n -> FilterChip(selected = wallpaper == i, onClick = { wallpaper = i; prefs.edit().putInt("wallpaper", i).apply() }, label = { Text(n) }) } }; Text("ATALHOS DO ANDROID", color = Gold, fontWeight = FontWeight.Bold); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }) { Text("TELA") }; OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }) { Text("SOM") }; OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("BLUETOOTH") }; OutlinedButton(onClick = { showControl = true }) { Text("CENTRAL DE CONTROLE") }; OutlinedButton(onClick = { showAccountManager = true }) { Text("PERFIS") } } }
                    }
                }
            }
            if (showAccountManager) {
                Dialog(onDismissRequest = { if (players.isNotEmpty()) showAccountManager = false }) {
                    Column(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(22.dp)
                            .heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(if (players.isEmpty()) "BEM-VINDO AO POCKET TROPHY" else "QUEM VAI JOGAR?", color = Gold, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text(if (players.isEmpty()) "Crie seu perfil ou entre em uma conta já criada neste aparelho." else "Escolha um perfil para continuar.", color = Muted, fontSize = 12.sp)
                        if (creatingAccount) {
                            Text("CRIAR CONTA", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = newPlayerName, onValueChange = { newPlayerName = it }, label = { Text("Nome do jogador") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PlayerAvatar(newAvatarUri, newPlayerName.ifBlank { "Novo jogador" })
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("FOTO DE PERFIL", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Escolha uma imagem da galeria.", color = Muted, fontSize = 10.sp)
                                }
                                TextButton(onClick = { avatarPicker.launch(arrayOf("image/*")) }) { Text("ESCOLHER") }
                            }
                            Button(onClick = { createLocalPlayer() }, modifier = Modifier.fillMaxWidth()) { Text("CRIAR CONTA") }
                            TextButton(onClick = { creatingAccount = false }) { Text("VOLTAR") }
                        } else {
                            if (players.isEmpty()) {
                                Button(onClick = { creatingAccount = true }, modifier = Modifier.fillMaxWidth()) { Text("CRIAR CONTA") }
                                OutlinedButton(onClick = { creatingAccount = true }, modifier = Modifier.fillMaxWidth()) { Text("INICIAR SESSÃO") }
                                Text("Ainda não há perfis salvos neste aparelho. Para iniciar sessão, primeiro crie uma conta local.", color = Muted, fontSize = 10.sp)
                            } else {
                                players.forEach { player ->
                                    Row(
                                        Modifier.fillMaxWidth().background(if (player.id == activePlayerId) Purple.copy(alpha = .18f) else Background, RoundedCornerShape(14.dp))
                                            .clickable {
                                                activePlayerId = player.id
                                                playerName = player.name
                                                xp = player.xp
                                                writePlayers(prefs, players, player.id)
                                                showAccountManager = false
                                            }.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PlayerAvatar(player.avatarUri, player.name)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(player.name, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text("Nível \${1 + player.xp / 100}  •  \${player.xp} XP", color = Muted, fontSize = 10.sp)
                                        }
                                        if (player.id == activePlayerId) Text("ATIVO", color = Gold, fontSize = 9.sp)
                                    }
                                }
                                Button(onClick = { creatingAccount = true }, modifier = Modifier.fillMaxWidth()) { Text("ADICIONAR CONTA") }
                                TextButton(onClick = { showAccountManager = false }, modifier = Modifier.align(Alignment.End)) { Text("FECHAR") }
                            }
                        }
                    }
                }
            }

            if (showKeyboard) {
                Dialog(onDismissRequest = { showKeyboard = false }) {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("PESQUISAR JOGOS", color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { showKeyboard = false }) { Text("FECHAR") }
                        }
                        OutlinedTextField(value = searchText.takeUnless { it == "#FAVORITOS" } ?: "", onValueChange = { searchText = it }, label = { Text("Nome do jogo ou aplicativo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM").forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                row.forEach { key ->
                                    Box(Modifier.weight(1f).background(Background, RoundedCornerShape(7.dp)).clickable { searchText = (searchText.takeUnless { it == "#FAVORITOS" } ?: "") + key }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(key.toString(), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { searchText = "" }) { Text("LIMPAR") }
                            OutlinedButton(onClick = { searchText = searchText.dropLast(1) }) { Text("APAGAR") }
                            Button(onClick = { showKeyboard = false }) { Text("CONCLUIR") }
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

@Composable
private fun PlayerAvatar(uri: String?, name: String, size: androidx.compose.ui.unit.Dp = 42.dp) {
    val context = LocalContext.current
    val bitmap = remember(uri) {
        if (uri == null) null else runCatching {
            context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    Box(
        Modifier.size(size).background(Purple.copy(alpha = .28f), RoundedCornerShape(50)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = "Foto de $name", modifier = Modifier.fillMaxSize())
        } else {
            Text(name.trim().firstOrNull()?.uppercase() ?: "P", color = Gold, fontWeight = FontWeight.Black, fontSize = (size.value * .42f).sp)
        }
    }
}
