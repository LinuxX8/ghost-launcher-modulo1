package com.ghost.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.Loader
import com.ghost.launcher.versions.Mojang
import com.ghost.launcher.versions.PStatus
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun VersionsScreen() {
    val profiles by ProfileStore.profiles.collectAsState()
    val progress by ProfileStore.progress.collectAsState()
    var showNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Profile?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button({ showNew = true }) { Text("Nuevo perfil") }
        if (profiles.isEmpty()) {
            Text(
                "Aún no tienes perfiles. Crea uno para descargar Minecraft (Vanilla, Fabric, Quilt, Forge o NeoForge).",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(profiles, key = { it.id }) { p ->
                ProfileCard(p, progress[p.id], onDelete = { toDelete = p })
            }
        }
    }

    if (showNew) NewProfileDialog { showNew = false }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminar ${p.name}") },
            text = { Text("Se borrará la carpeta de juego de este perfil (mods, mundos y configuración). Las librerías descargadas se conservan.") },
            confirmButton = { Button({ ProfileStore.delete(p.id); toDelete = null }) { Text("Eliminar") } },
            dismissButton = { TextButton({ toDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ProfileCard(p: Profile, prog: Pair<String, Float>?, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val maxRam = ProfileStore.maxRamMb
    var ram by remember(p.ramMb) { mutableFloatStateOf(p.ramMb.toFloat().coerceIn(512f, maxRam.toFloat())) }
    val steps = (((maxRam - 512) / 256) - 1).coerceAtLeast(0)

    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                p.status.label,
                color = if (p.status == PStatus.ERROR) cs.error else cs.primary,
                fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
        }
        Text(
            "Minecraft ${p.mc} · ${p.loader.label}" + if (p.loaderVersion.isNotEmpty()) " ${p.loaderVersion}" else "",
            color = cs.onSurfaceVariant, fontSize = 13.sp
        )
        if (p.status == PStatus.INSTALLING) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { prog?.second ?: 0f }, modifier = Modifier.fillMaxWidth())
            Text(prog?.first ?: "Preparando…", color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
        if (p.status == PStatus.ERROR && p.error.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(p.error, color = cs.error, fontSize = 13.sp)
        }
        if (p.status == PStatus.INSTALLER_READY) {
            Spacer(Modifier.height(6.dp))
            Text(
                "El instalador oficial ya está descargado. Se ejecutará cuando el launcher tenga su runtime de Java.",
                color = cs.onSurfaceVariant, fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Memoria RAM: ${ram.roundToInt()} MB", fontSize = 13.sp)
        Slider(
            value = ram,
            onValueChange = { ram = it },
            onValueChangeFinished = { ProfileStore.setRam(p.id, (ram / 256f).roundToInt() * 256) },
            valueRange = 512f..maxRam.toFloat(),
            steps = steps
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (p.status) {
                PStatus.INSTALLING -> {}
                PStatus.NEW, PStatus.ERROR -> Button({ ProfileStore.install(p.id) }) { Text("Instalar") }
                else -> OutlinedButton({ ProfileStore.install(p.id) }) { Text("Reparar o actualizar") }
            }
            TextButton(onDelete) { Text("Eliminar") }
        }
    }
}

@Composable
private fun NewProfileDialog(onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var loader by remember { mutableStateOf(Loader.FABRIC) }
    var filter by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var versions by remember { mutableStateOf<List<Mojang.McVersion>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            versions = withContext(Dispatchers.IO) { Mojang.versions() }
        } catch (e: Exception) {
            err = "No se pudo cargar la lista de versiones: ${e.message}"
        }
    }
    val shown = remember(versions, showAll, filter) {
        versions.orEmpty()
            .filter { (showAll || it.type == "release") && it.id.contains(filter.trim()) }
            .take(80)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo perfil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre (opcional)") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Loader.values().forEach { l ->
                        FilterChip(selected = loader == l, onClick = { loader = l }, label = { Text(l.label) })
                    }
                }
                OutlinedTextField(filter, { filter = it }, label = { Text("Buscar versión") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(showAll, { showAll = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Mostrar snapshots y antiguas", fontSize = 13.sp)
                }
                val e = err
                if (e != null) Text(e, color = cs.error, fontSize = 13.sp)
                else if (versions == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.height(180.dp)) {
                    items(shown, key = { it.id }) { v ->
                        Text(
                            v.id + if (v.type != "release") "  (${v.type})" else "",
                            Modifier.fillMaxWidth()
                                .clickable { selected = v.id }
                                .background(if (selected == v.id) cs.primary.copy(alpha = 0.25f) else Color.Transparent)
                                .padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                { selected?.let { ProfileStore.create(name.trim(), it, loader) }; onDismiss() },
                enabled = selected != null
            ) { Text("Crear e instalar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } }
    )
}
