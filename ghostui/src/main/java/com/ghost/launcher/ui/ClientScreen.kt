package com.ghost.launcher.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.client.ClientFeature
import com.ghost.launcher.client.GhostClient
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ghost Client: funciones reales (mods de Modrinth) para el perfil elegido, con compatibilidad consultada en línea. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientScreen() {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    val profile = ProfileStore.pick(profiles)
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Todas") }
    var favOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val compat = remember { mutableStateMapOf<String, Boolean?>() }

    LaunchedEffect(profile?.id, profile?.mcVersion, profile?.loader) {
        compat.clear()
        val p = profile ?: return@LaunchedEffect
        if (!GhostClient.supportsMods(p)) return@LaunchedEffect
        for (f in GhostClient.features) {
            try {
                compat[f.id] = GhostClient.compatible(p, f)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                compat[f.id] = null
            }
            delay(120)
        }
    }

    fun run(label: String, block: suspend () -> List<String>) {
        scope.launch {
            busy = label
            notes = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                listOf("No se pudo completar: ${e.message}")
            }
            busy = null
            refresh++
        }
    }

    val cats = listOf("Todas") + GhostClient.features.map { it.category }.distinct()
    val list = GhostClient.features.filter {
        (cat == "Todas" || it.category == cat) && (!favOnly || it.id in GhostClient.favorites) &&
            (query.isBlank() || it.title.contains(query, true) || it.what.contains(query, true))
    }
    @Suppress("UNUSED_VARIABLE") val r = refresh

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                Text("Ghost Client", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(
                    "Un conjunto curado de mods reales de Modrinth (rendimiento, HUD, cámara y visual) que se instala en tu perfil. Cada función es un mod con su propia licencia; la compatibilidad se consulta en Modrinth para la versión y el cargador de tu perfil. No hay trampas ni ventajas injustas.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                if (profiles.isEmpty()) {
                    Text("Crea un perfil con Fabric, Quilt, Forge o NeoForge en Versiones.", fontSize = 13.sp)
                } else {
                    Text("Perfil:", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        profiles.forEach { p -> FilterChip(p.id == profile?.id, { ProfileStore.select(p.id) }, { Text("${p.name} · ${p.summary}") }) }
                    }
                }
                if (profile != null && !GhostClient.supportsMods(profile)) {
                    Text("Este perfil es Vanilla: Ghost Client necesita un cargador de mods.", color = cs.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Text(
                    "Aviso: Android usa renderizadores propios; mods como Sodium o Iris pueden no funcionar. Prueba con el paquete Ligero primero.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        if (profile != null && GhostClient.supportsMods(profile)) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Paquetes", fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostClient.packs.forEach { pk ->
                            OutlinedButton(enabled = busy == null, onClick = {
                                run("Instalando paquete ${pk.title}…") {
                                    val out = mutableListOf<String>()
                                    for (id in pk.features) {
                                        val f = GhostClient.features.first { it.id == id }
                                        if (compat[f.id] == false) { out += "${f.title}: sin versión para ${profile.mcVersion}, omitido."; continue }
                                        try {
                                            out += GhostClient.install(profile, f) { busy = "${pk.title}: $it" }
                                        } catch (e: java.io.IOException) {
                                            out += "${f.title}: ${e.message}"
                                        }
                                    }
                                    out + "Paquete ${pk.title} terminado."
                                }
                            }) { Text(pk.title) }
                        }
                        TextButton(onClick = { confirmReset = true }, enabled = busy == null) { Text("Restaurar (quitar todo)") }
                    }
                }
            }
        }
        if (busy != null) item { GlassCard(Modifier.fillMaxWidth()) { Text(busy!!, fontSize = 13.sp); LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)) } }
        if (notes.isNotEmpty()) item { GlassCard(Modifier.fillMaxWidth()) { notes.forEach { Text(it, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) } } }
        item {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Buscar función") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
                    FilterChip(favOnly, { favOnly = !favOnly }, { Text("♥ Favoritas") })
                }
            }
        }
        items(list, key = { it.id }) { f -> FeatureRow(f, profile, compat[f.id], compat.containsKey(f.id), busy == null, refresh) { label, block -> run(label, block) } }
    }

    if (confirmReset && profile != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Restaurar") },
            text = { Text("Se quitarán de ${profile.name} solo los mods instalados con Ghost Client. No se tocan tus otros mods, mundos ni ajustes.") },
            confirmButton = { TextButton(onClick = { GhostClient.removeAll(profile); refresh++; confirmReset = false }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun FeatureRow(
    f: ClientFeature, profile: com.ghost.launcher.versions.Profile?, ok: Boolean?, checked: Boolean,
    idle: Boolean, refresh: Int, run: (String, suspend () -> List<String>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    @Suppress("UNUSED_VARIABLE") val r = refresh
    val installed = profile != null && GhostClient.isInstalled(profile, f)
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.title, fontWeight = FontWeight.Bold)
                Text(f.category, color = cs.primary, fontSize = 11.sp)
            }
            TextButton(onClick = { GhostClient.toggleFavorite(f.id) }) { Text(if (f.id in GhostClient.favorites) "♥" else "♡") }
        }
        Text(f.what, fontSize = 13.sp)
        if (f.androidNote != null) Text("⚠ ${f.androidNote}", color = cs.onSurfaceVariant, fontSize = 11.sp)
        if (profile != null && GhostClient.supportsMods(profile)) {
            val status = when {
                !checked -> "Comprobando compatibilidad…"
                ok == true -> "✔ Hay versión para ${profile.mcVersion} · ${profile.loader.label}"
                ok == false -> "✘ Sin versión para ${profile.mcVersion} · ${profile.loader.label}"
                else -> "No se pudo comprobar (sin conexión)"
            }
            Text(status, fontSize = 12.sp, color = if (ok == false) cs.error else cs.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            if (installed) OutlinedButton(onClick = { GhostClient.remove(profile, f); run("Quitando ${f.title}…") { listOf("${f.title} quitado.") } }, enabled = idle) { Text("Quitar") }
            else Button(onClick = { run("Instalando ${f.title}…") { GhostClient.install(profile, f) { } .ifEmpty { listOf("${f.title} instalado.") } } }, enabled = idle && ok != false) { Text("Instalar") }
        }
    }
}
