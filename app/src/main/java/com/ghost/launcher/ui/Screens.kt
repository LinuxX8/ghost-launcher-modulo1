package com.ghost.launcher.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.Updater
import com.ghost.launcher.downloads.DlState
import com.ghost.launcher.downloads.DlTask
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.theme.GhostPalette
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.theme.Palettes
import com.ghost.launcher.theme.ThemeStore
import kotlinx.coroutines.launch

// ───────────────────────── Inicio ─────────────────────────
@Composable
fun HomeScreen(onGo: (Section) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val tasks by Downloads.tasks.collectAsState()
    val ver = remember { appVersion(ctx) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GhostLogo(Modifier.size(96.dp), cs.primary, cs.background)
        Text("GHOST LAUNCHER", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp)
        Text("Versión $ver", color = cs.onSurfaceVariant)

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Descargas", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "${tasks.count { it.state == DlState.RUNNING }} en curso · " +
                    "${tasks.count { it.state == DlState.DONE }} completadas",
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button({ onGo(Section.DOWNLOADS) }) { Text("Abrir descargas") }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Apariencia", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Tema actual: ${ThemeStore.palette.name}", color = cs.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            OutlinedButton({ onGo(Section.THEMES) }) { Text("Cambiar tema") }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Estado del proyecto", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Listos: temas, navegación, descargas, versiones y perfiles. " +
                    "Siguen: mods con Modrinth, modpacks, shaders y texturas, y login de Microsoft.",
                color = cs.onSurfaceVariant
            )
        }
    }
}

// ───────────────────────── Descargas ─────────────────────────
@Composable
fun DownloadsScreen() {
    val tasks by Downloads.tasks.collectAsState()
    var url by remember { mutableStateOf("") }
    val valid = url.trim().startsWith("https://")

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(Modifier.fillMaxWidth()) {
            OutlinedTextField(
                url, { url = it }, Modifier.fillMaxWidth(),
                label = { Text("URL de descarga (https)") }, singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            Button({ Downloads.start(url.trim()); url = "" }, enabled = valid) { Text("Descargar") }
        }
        if (tasks.any { it.state != DlState.RUNNING && it.state != DlState.PAUSED }) {
            TextButton({ Downloads.clearFinished() }) { Text("Limpiar historial") }
        }
        if (tasks.isEmpty()) {
            Text("Aún no hay descargas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tasks, key = { it.id }) { TaskCard(it) }
        }
    }
}

@Composable
private fun TaskCard(t: DlTask) {
    val cs = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth()) {
        Text(t.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val info = when (t.state) {
            DlState.RUNNING -> "${fmtBytes(t.bytes)} / ${fmtBytes(t.total)} · ${fmtBytes(t.speed)}/s · quedan ${fmtEta(t.etaSeconds)}"
            DlState.PAUSED -> "En pausa · ${fmtBytes(t.bytes)} / ${fmtBytes(t.total)}"
            DlState.DONE -> "Completada · ${fmtBytes(t.bytes)}"
            DlState.FAILED -> "Error: ${t.error}"
            DlState.CANCELED -> "Cancelada"
        }
        Text(info, color = cs.onSurfaceVariant, fontSize = 13.sp)
        if (t.state == DlState.RUNNING || t.state == DlState.PAUSED) {
            Spacer(Modifier.height(8.dp))
            if (t.total > 0) LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth())
            else if (t.state == DlState.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            when (t.state) {
                DlState.RUNNING -> {
                    TextButton({ Downloads.pause(t.id) }) { Text("Pausar") }
                    TextButton({ Downloads.cancel(t.id) }) { Text("Cancelar") }
                }
                DlState.PAUSED -> {
                    TextButton({ Downloads.resume(t.id) }) { Text("Reanudar") }
                    TextButton({ Downloads.cancel(t.id) }) { Text("Cancelar") }
                }
                DlState.FAILED -> {
                    TextButton({ Downloads.resume(t.id) }) { Text("Reintentar") }
                    TextButton({ Downloads.remove(t.id) }) { Text("Quitar") }
                }
                else -> TextButton({ Downloads.remove(t.id) }) { Text("Quitar del historial") }
            }
        }
    }
}

// ───────────────────────── Temas ─────────────────────────
@Composable
fun ThemesScreen() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) ThemeStore.setBackground(ctx, uri)
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(Palettes.all, key = { it.id }) { p ->
            ThemeCard(p, ThemeStore.themeId == p.id) { ThemeStore.setTheme(p.id) }
        }
        item {
            val custom = Palettes.custom(ThemeStore.customHue, ThemeStore.customDark)
            ThemeCard(custom, ThemeStore.themeId == "custom") { ThemeStore.setHue(ThemeStore.customHue) }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Tema personalizado", fontWeight = FontWeight.Bold)
                Text("Color principal", color = cs.onSurfaceVariant, fontSize = 13.sp)
                Slider(ThemeStore.customHue, { ThemeStore.setHue(it) }, valueRange = 0f..360f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Fondo oscuro", Modifier.weight(1f))
                    Switch(ThemeStore.customDark, { ThemeStore.updateCustomDark(it) })
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Efectos y fondo", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cristal (glassmorphism)")
                        Text("Paneles translúcidos con borde de luz", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Switch(ThemeStore.glass, { ThemeStore.updateGlass(it) })
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ picker.launch("image/*") }) { Text("Elegir fondo") }
                    if (ThemeStore.background != null) {
                        OutlinedButton({ ThemeStore.clearBackground() }) { Text("Quitar fondo") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(p: GhostPalette, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = p.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outline)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(p.bg, p.primary, p.text).forEach {
                    Surface(Modifier.size(28.dp), shape = CircleShape, color = it, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))) {}
                }
            }
            Text(
                p.name, Modifier.weight(1f).padding(start = 20.dp),
                color = p.text, fontWeight = FontWeight.Bold
            )
            if (selected) Text("Activo", color = p.primary, fontWeight = FontWeight.Bold)
        }
    }
}

// ───────────────────────── Ajustes ─────────────────────────
@Composable
fun SettingsScreen() {
    val ctx: Context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val ver = remember { appVersion(ctx) }
    var updateMsg by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(folderSize(Downloads.dir)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Almacenamiento", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Carpeta: ${Downloads.dir.absolutePath}", color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text("Espacio usado: ${fmtBytes(size)}", color = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedButton({ size = folderSize(Downloads.dir) }) { Text("Recalcular") }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Actualizaciones", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Versión instalada: $ver", color = cs.onSurfaceVariant)
            if (updateMsg.isNotEmpty()) Text(updateMsg, Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            Button(
                {
                    checking = true
                    scope.launch {
                        updateMsg = Updater.check(ver)
                        checking = false
                    }
                },
                enabled = !checking
            ) { Text(if (checking) "Buscando…" else "Buscar actualizaciones") }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Acerca de Ghost Launcher", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Launcher de Minecraft Java para Android, en desarrollo por módulos.\n" +
                    "Versión $ver · Módulos 1 y 2: temas, descargas, versiones y perfiles.",
                color = cs.onSurfaceVariant
            )
        }
    }
}

// ─────────────── Secciones de módulos futuros ───────────────
@Composable
fun PendingScreen(s: Section, module: Int, what: String) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(s.emoji, fontSize = 48.sp)
        Spacer(Modifier.height(12.dp))
        Text(s.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Esta sección se construye en el Módulo $module.\n$what",
            color = cs.onSurfaceVariant, textAlign = TextAlign.Center
        )
    }
}
