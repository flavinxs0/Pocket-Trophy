package com.pocket.trophy

import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Canvas
import android.graphics.Bitmap

private val Background = Color(0xFF090A12)
private val Panel = Color(0xFF171827)
private val Purple = Color(0xFF9B5CFF)
private val Gold = Color(0xFFFFC857)
private val Muted = Color(0xFF9A9BB0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PocketTrophyApp() }
    }
}

private data class InstalledApp(val label: String, val packageName: String, val icon: android.graphics.Bitmap)

@Composable
private fun PocketTrophyApp() {
    val context = LocalContext.current
    val pm = context.packageManager
    var page by remember { mutableStateOf("INÍCIO") }
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var selected by remember { mutableIntStateOf(0) }
    var playerName by remember { mutableStateOf("Player") }
    var xp by remember { mutableIntStateOf(0) }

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
        selected = 0
    }

    LaunchedEffect(Unit) { refreshApps() }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Background, surface = Panel, primary = Purple,
        secondary = Gold, onBackground = Color.White, onSurface = Color.White
    )) {
        Row(Modifier.fillMaxSize().background(Background).padding(24.dp)) {
            Column(Modifier.width(220.dp).fillMaxHeight()) {
                Text("POCKET", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                Text("TROPHY", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(30.dp))
                listOf("INÍCIO", "BIBLIOTECA", "TROFÉUS", "PERFIL", "CONFIGURAÇÕES").forEach { item ->
                    val active = page == item
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .background(if (active) Purple.copy(alpha = .22f) else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { page = item }
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                    ) {
                        Text(item, color = if (active) Color.White else Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("$playerName  •  Nível ${1 + xp / 100}", color = Gold, fontSize = 12.sp)
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(page, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("POCKET TROPHY  /  0.1.0", color = Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(22.dp))
                when (page) {
                    "INÍCIO" -> {
                        Text("SEU UNIVERSO GAMER", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Tudo pronto para jogar?", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("Abra seus jogos e acompanhe sua jornada.", color = Muted)
                        Spacer(Modifier.height(24.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            HomeTile("BIBLIOTECA", "${apps.size} aplicativos", { page = "BIBLIOTECA" }, Modifier.weight(1f))
                            HomeTile("TROFÉUS", "Sua coleção", { page = "TROFÉUS" }, Modifier.weight(1f))
                            HomeTile("PERFIL", "XP e progresso", { page = "PERFIL" }, Modifier.weight(1f))
                        }
                    }
                    "BIBLIOTECA" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${apps.size} aplicativos encontrados", color = Muted, modifier = Modifier.weight(1f))
                            TextButton(onClick = { refreshApps() }) { Text("ATUALIZAR") }
                        }
                        if (apps.isEmpty()) Text("Nenhum aplicativo encontrado.", color = Muted)
                        LazyVerticalGrid(columns = GridCells.Adaptive(130.dp), contentPadding = PaddingValues(4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(apps) { app ->
                                Column(
                                    Modifier.background(Panel, RoundedCornerShape(14.dp)).clickable {
                                        val launch = pm.getLaunchIntentForPackage(app.packageName)
                                        if (launch != null) context.startActivity(launch)
                                    }.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    androidx.compose.foundation.Image(app.icon.asImageBitmap(), contentDescription = app.label, modifier = Modifier.size(54.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text(app.label, color = Color.White, fontSize = 12.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                    "TROFÉUS" -> {
                        Text("SUA JORNADA, SUAS CONQUISTAS", color = Gold, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatTile("PLATINA", "0"); StatTile("OURO", "0"); StatTile("PRATA", "0"); StatTile("BRONZE", "0")
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Nenhum jogo sincronizado ainda. Esta tela receberá sua coleção de troféus.", color = Muted)
                    }
                    "PERFIL" -> {
                        Text(playerName, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("PERFIL POCKET TROPHY", color = Gold)
                        Spacer(Modifier.height(20.dp))
                        Text("NÍVEL ${1 + xp / 100}", color = Purple, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("$xp XP acumulados", color = Muted)
                        Button(onClick = { xp += 25 }) { Text("TESTAR GANHO DE 25 XP") }
                        OutlinedTextField(value = playerName, onValueChange = { playerName = it }, label = { Text("Nome do jogador") })
                    }
                    else -> {
                        Text("PERSONALIZAÇÃO", color = Gold, fontWeight = FontWeight.Bold)
                        Text("Interface horizontal • Tema escuro • Controles touchscreen e teclado/controle", color = Muted)
                        Spacer(Modifier.height(12.dp))
                        Text("Mais opções de visual, atalhos e wallpapers serão adicionadas nas próximas versões.", color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTile(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(18.dp)) {
        Text(title, color = Purple, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    Column(Modifier.background(Panel, RoundedCornerShape(14.dp)).padding(16.dp).width(100.dp)) {
        Text(value, color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 10.sp)
    }
}
