package com.ghost.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.Updater
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.Settings
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.launch.JavaRuntime
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class Sizes(val versions: Long, val libraries: Long, val assets: Long, val instances: Long, val cache: Long, val downloads: Long)

private fun measure(ctx: Context): Sizes {
    val g = ProfileStore.gameDir
    return Sizes(
        folderSize(File(g, "versions")), folderSize(File(g, "libraries")), folderSize(File(g, "assets")),
        folderSize(File(g, "instances")), folderSize(File(g, "cache")) + folderSize(ctx.cacheDir), folderSize(Downloads.dir)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onGo: (Section) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val ver = remember { appVersion(ctx) }
    val profiles by ProfileStore.profiles.collectAsState()

    var sizes by remember { mutableStateOf<Sizes?>(null) }
    var storageMsg by remember { mutableStateOf("") }
    var updateMsg by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var clientId by remember { mutableStateOf(Settings.msClientId) }
    var jvm by remember { mutableStateOf(Settings.defaultJvm) }
    var repo by remember { mutableStateOf(Settings.updateRepo) }
    var resW by remember { mutableStateOf(Settings.resW.toString()) }
    var resH by remember { mutableStateOf(Settings.resH.toString()) }
    var taps by remember { mutableIntStateOf(0) }
    var tick by remember { mutableLongStateOf(0L) }

    androidx.compose.runtime.LaunchedEffect(tick) {
        sizes = withContext(Dispatchers.IO) { measure(ctx) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── Rendimiento y efectos ──
        GlassCard(Modifier.fillMaxWidth().enter(0)) {
            Text("Rendimiento y efectos", fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Reducir efectos")
                    Text("Fondo y animaciones quietos; ideal para equipos de gama baja", color = cs.onSurfaceVariant, fontSize = 12.sp)
                }
                Switch(Settings.reduceEffects, { Settings.updateReduceEffects(it) })
            }
            Spacer(Modifier.height(8.dp))
            Text("Perfil de rendimiento del juego", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Settings.perfProfiles.forEach { p ->
                    FilterChip(Settings.perfProfile == p.id, { Settings.setPerf(p.id) }, { Text(p.label) })
                }
            }
            Text(Settings.perf.note, fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            Text("Límite de FPS", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90, 120, 0).forEach { f ->
                    FilterChip(Settings.fpsCap == f, { Settings.setFps(f) }, { Text(if (f == 0) "Sin límite" else "$f") })
                }
            }
            Text(
                "Se escribe en options.txt del perfil la primera vez que lo lanzas (distancia de render y FPS máximos).",
                fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
            )
        }

        // ── Pantalla del juego ──
        GlassCard(Modifier.fillMaxWidth().enter(1)) {
            Text("Resolución del juego", fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Automática", Modifier.weight(1f))
                Switch(Settings.resAuto, { Settings.setResolution(it, resW.toIntOrNull() ?: 1280, resH.toIntOrNull() ?: 720) })
            }
            if (!Settings.resAuto) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        resW, { resW = it.filter(Char::isDigit).take(5) }, label = { Text("Ancho") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        resH, { resH = it.filter(Char::isDigit).take(5) }, label = { Text("Alto") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(onClick = {
                    Settings.setResolution(false, (resW.toIntOrNull() ?: 1280).coerceIn(320, 7680), (resH.toIntOrNull() ?: 720).coerceIn(240, 4320))
                }, modifier = Modifier.padding(top = 6.dp)) { Text("Guardar resolución") }
            }
        }

        // ── Java y JVM ──
        GlassCard(Modifier.fillMaxWidth().enter(2)) {
            Text("Java y argumentos JVM", fontWeight = FontWeight.Bold)
            Text("Runtimes instalados (Minecraft usa Java 8, 17 o 21 según la versión):", color = cs.onSurfaceVariant, fontSize = 12.sp)
            listOf(8, 17, 21).forEach {
                Text("Java $it: ${if (JavaRuntime.find(it) != null) "instalado" else "no instalado"}", fontSize = 13.sp)
            }
            Text("Carpeta de runtimes: ${File(ProfileStore.gameDir, "runtimes").absolutePath}", fontSize = 11.sp, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                jvm, { jvm = it }, label = { Text("Argumentos JVM para perfiles nuevos") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = { Settings.updateDefaultJvm(jvm.trim()) }, modifier = Modifier.padding(top = 6.dp)) { Text("Guardar") }
            Text("Cada perfil puede tener los suyos en Versiones → Editar.", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }

        // ── Cuenta Microsoft ──
        GlassCard(Modifier.fillMaxWidth().enter(3)) {
            Text("Cuenta Microsoft", fontWeight = FontWeight.Bold)
            Text(
                "Client ID de tu app de Azure, necesario para el inicio de sesión oficial.",
                color = cs.onSurfaceVariant, fontSize = 12.sp
            )
            OutlinedTextField(clientId, { clientId = it }, label = { Text("Client ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { Settings.updateMsClientId(clientId) }) { Text("Guardar") }
                OutlinedButton(onClick = { onGo(Section.PROFILE) }) { Text("Ir a Perfil") }
            }
        }

        // ── Spotify ──
        GlassCard(Modifier.fillMaxWidth().enter(4)) {
            var spId by remember { mutableStateOf(com.ghost.launcher.spotify.Spotify.clientId) }
            Text("Spotify", fontWeight = FontWeight.Bold)
            Text(
                "Crea una app en developer.spotify.com, añade esta Redirect URI exacta y pega su Client ID: ${com.ghost.launcher.spotify.Spotify.REDIRECT}",
                color = cs.onSurfaceVariant, fontSize = 12.sp
            )
            OutlinedTextField(spId, { spId = it }, label = { Text("Client ID de Spotify") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { com.ghost.launcher.spotify.Spotify.updateClientId(spId) }, modifier = Modifier.padding(top = 6.dp)) { Text("Guardar") }
        }

        // ── Archivos y almacenamiento ──
        GlassCard(Modifier.fillMaxWidth().enter(4)) {
            Text("Archivos y almacenamiento", fontWeight = FontWeight.Bold)
            Text("Directorio del juego:", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text(ProfileStore.gameDir.absolutePath, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            val s = sizes
            if (s == null) Text("Calculando…", color = cs.onSurfaceVariant, fontSize = 13.sp) else {
                listOf(
                    "Versiones" to s.versions, "Bibliotecas" to s.libraries, "Recursos (assets)" to s.assets,
                    "Perfiles (mods, mundos…)" to s.instances, "Caché" to s.cache, "Descargas" to s.downloads
                ).forEach { (n, v) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(n, Modifier.weight(1f), fontSize = 13.sp)
                        Text(fmtBytes(v), fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            val before = folderSize(File(ProfileStore.gameDir, "cache")) + folderSize(ctx.cacheDir)
                            File(ProfileStore.gameDir, "cache").deleteRecursively()
                            ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                            before
                        }
                        storageMsg = "Caché limpiada (${fmtBytes(freed)})."
                        tick++
                    }
                }) { Text("Limpiar caché") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            val used = profiles.flatMap { listOf(it.mcVersion, it.launchId) }.toSet()
                            var n = 0L
                            File(ProfileStore.gameDir, "versions").listFiles()?.filter { it.isDirectory && it.name !in used }?.forEach {
                                n += folderSize(it)
                                it.deleteRecursively()
                            }
                            n
                        }
                        storageMsg = "Versiones sin usar borradas (${fmtBytes(freed)})."
                        tick++
                    }
                }) { Text("Borrar versiones sin usar") }
                OutlinedButton(onClick = { tick++ }) { Text("Recalcular") }
            }
            if (storageMsg.isNotEmpty()) Text(storageMsg, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }

        // ── Interfaz ──
        GlassCard(Modifier.fillMaxWidth().enter(5)) {
            Text("Interfaz", fontWeight = FontWeight.Bold)
            Text("Temas, colores, fondo propio y cristal.", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { onGo(Section.THEMES) }) { Text("Temas") }
                OutlinedButton(onClick = { onGo(Section.STORE) }) { Text("Ghost Store") }
            }
        }

        // ── Motor de ejecución ──
        if (com.ghost.launcher.GhostUi.engine.isAvailable()) {
            GlassCard(Modifier.fillMaxWidth().enter(5)) {
                Text("Motor de ejecución", fontWeight = FontWeight.Bold)
                Text(
                    "Amethyst (LGPLv3) ejecuta Minecraft. Sus ajustes de renderizador, controles y Java siguen en su pantalla clásica.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp
                )
                OutlinedButton(
                    onClick = { com.ghost.launcher.GhostUi.engine.openClassic() },
                    modifier = Modifier.padding(top = 6.dp)
                ) { Text("Abrir pantallas clásicas del motor") }
            }
        }

        // ── Registros ──
        GlassCard(Modifier.fillMaxWidth().enter(6)) {
            Text("Registros", fontWeight = FontWeight.Bold)
            Text("Archivo: ${GLog.path}", fontSize = 11.sp, color = cs.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showLogs = true }) { Text("Ver") }
                OutlinedButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, GLog.readAll().takeLast(100_000))
                    }
                    ctx.startActivity(Intent.createChooser(send, "Compartir registros"))
                }) { Text("Compartir") }
                OutlinedButton(onClick = { GLog.clear() }) { Text("Borrar") }
            }
        }

        // ── Actualizaciones ──
        GlassCard(Modifier.fillMaxWidth().enter(7)) {
            Text("Actualizaciones", fontWeight = FontWeight.Bold)
            Text("Versión instalada: $ver", color = cs.onSurfaceVariant)
            OutlinedTextField(
                repo, { repo = it }, label = { Text("Repositorio de GitHub (usuario/repo)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (updateMsg.isNotEmpty()) Text(updateMsg, Modifier.padding(top = 6.dp), fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                Button(onClick = {
                    Settings.updateUpdateRepo(repo)
                    checking = true
                    scope.launch {
                        updateMsg = Updater.check(ver)
                        checking = false
                    }
                }, enabled = !checking) { Text(if (checking) "Buscando…" else "Buscar") }
                if (repo.contains('/')) {
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${repo.trim()}/releases")))
                    }) { Text("Abrir Releases") }
                }
            }
        }

        // ── Acerca de ──
        GlassCard(Modifier.fillMaxWidth().enter(8)) {
            Text("Acerca de Ghost Launcher", fontWeight = FontWeight.Bold)
            Text("Versión $ver. Launcher de Minecraft Java para Android, gratis.", color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showLogs) {
        val lines by GLog.lines.collectAsState()
        AlertDialog(
            onDismissRequest = { showLogs = false },
            title = { Text("Registros") },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(lines.asReversed()) { Text(it, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.padding(vertical = 1.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { showLogs = false }) { Text("Cerrar") } }
        )
    }
}
