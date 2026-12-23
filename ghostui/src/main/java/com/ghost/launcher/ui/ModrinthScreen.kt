package com.ghost.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ghost.launcher.core.GLog
import com.ghost.launcher.modrinth.InstanceContent
import com.ghost.launcher.modrinth.Installed
import com.ghost.launcher.modrinth.MProject
import com.ghost.launcher.modrinth.Modrinth
import com.ghost.launcher.modrinth.Mrpack
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun fmtCount(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000f)
    n >= 1_000 -> String.format("%.1fk", n / 1_000f)
    else -> n.toString()
}

/** Quita imágenes, HTML y marcas básicas de Markdown para mostrar una descripción legible. */
private fun plainText(md: String): String = md
    .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
    .replace(Regex("<[^>]+>"), "")
    .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
    .replace(Regex("[#*`>_]"), "")
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

/**
 * Explorador de Modrinth: buscar, filtrar por versión y cargador del perfil, instalar con
 * dependencias, y administrar lo instalado (activar, quitar, actualizar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModrinthScreen(types: List<Pair<String, String>>) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    val profile = ProfileStore.pick(profiles)
    val packStatus by Mrpack.status.collectAsState()

    var typeIdx by remember { mutableIntStateOf(0) }
    val type = types[typeIdx].first
    val isPack = type == "modpack"
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("relevance") }
    var onlyCompat by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<MProject>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<MProject?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var updates by remember { mutableStateOf<List<InstanceContent.Update>?>(null) }

    suspend fun load(reset: Boolean) {
        com.ghost.launcher.store.Missions.emit("modrinth_search")
        loading = true
        error = null
        try {
            val mc = if (onlyCompat && profile != null && !isPack) profile.mcVersion else null
            val loaders = if (onlyCompat && profile != null && !isPack) InstanceContent.loadersFilter(profile, type) else emptyList()
            val (hits, t) = Modrinth.search(query.trim(), type, mc, loaders, sort, if (reset) 0 else results.size)
            results = if (reset) hits else results + hits
            total = t
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "No se pudo conectar con Modrinth"
            GLog.w("Modrinth", "Búsqueda fallida: ${e.message}")
        }
        loading = false
    }

    LaunchedEffect(query, sort, onlyCompat, type, profile?.id, profile?.mcVersion, profile?.loader) {
        if (tab == 0) {
            if (query.isNotEmpty()) delay(400)
            load(true)
        }
    }

    fun install(p: MProject) {
        notes = emptyList()
        scope.launch {
            try {
                if (isPack) {
                    busy = "Buscando la última versión de ${p.title}…"
                    val v = Modrinth.best(Modrinth.versions(p.id, null, emptyList()))
                        ?: throw java.io.IOException("${p.title} no tiene versiones")
                    val created = Mrpack.installVersion(v, p.title)
                    notes = listOf("Modpack listo: se creó el perfil \"${created.name}\" y se está instalando Minecraft.")
                } else {
                    val pr = profile ?: throw java.io.IOException("Crea un perfil en la sección Versiones primero.")
                    notes = InstanceContent.install(pr, p) { busy = it }.ifEmpty { listOf("${p.title} instalado en ${pr.name}.") }
                    refresh++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                GLog.e("Modrinth", "Instalación fallida", e)
                notes = listOf("No se pudo instalar: ${e.message}")
            }
            busy = null
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(340.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                if (types.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEachIndexed { i, (_, label) ->
                            FilterChip(typeIdx == i, { typeIdx = i; tab = 0; updates = null }, { Text(label) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (isPack) {
                    Text("Cada modpack crea su propio perfil con su versión y cargador.", color = cs.onSurfaceVariant, fontSize = 13.sp)
                } else if (profiles.isEmpty()) {
                    Text("Crea un perfil en la sección Versiones para instalar contenido.", color = cs.onSurfaceVariant)
                } else {
                    Text("Instalar en:", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        profiles.forEach { p ->
                            FilterChip(p.id == profile?.id, { ProfileStore.select(p.id); updates = null }, { Text("${p.name} · ${p.summary}") })
                        }
                    }
                }
                if (!isPack) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(tab == 0, { tab = 0 }, { Text("Explorar") })
                        FilterChip(tab == 1, { tab = 1; updates = null }, { Text("Instalados") })
                    }
                }
                if (datapackNote(type)) {
                    Text(
                        "Los data packs se guardan en la carpeta datapacks del perfil; cópialos a la carpeta datapacks de un mundo para usarlos.",
                        color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }

        if (busy != null || packStatus != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(packStatus ?: busy ?: "", fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        if (notes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth()) {
                    notes.forEach { Text(it, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
        }

        if (tab == 0 || isPack) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    OutlinedTextField(
                        query, { query = it }, label = { Text("Buscar en Modrinth") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("relevance" to "Relevancia", "downloads" to "Descargas", "follows" to "Populares", "updated" to "Actualizados", "newest" to "Nuevos").forEach { (k, l) ->
                            FilterChip(sort == k, { sort = k }, { Text(l) })
                        }
                    }
                    if (!isPack && profile != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Text("Solo compatibles con ${profile.mcVersion}${if (type == "mod") " · ${profile.loader.label}" else ""}", Modifier.weight(1f), fontSize = 13.sp)
                            Switch(onlyCompat, { onlyCompat = it })
                        }
                    }
                }
            }
            if (error != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(error!!, color = cs.error)
                        OutlinedButton(onClick = { scope.launch { load(true) } }) { Text("Reintentar") }
                    }
                }
            }
            if (!loading && error == null && results.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Sin resultados.", color = cs.onSurfaceVariant) }
            }
            items(results, key = { it.id }) { p ->
                ProjectCard(p, onOpen = { detail = p }, onInstall = { install(p) }, enabled = busy == null && packStatus == null)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (results.isNotEmpty() && results.size < total) {
                    OutlinedButton(onClick = { scope.launch { load(false) } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cargar más (${results.size} de $total)")
                    }
                }
            }
        } else if (profile != null) {
            installedSection(type, profile, refresh, updates, { updates = it }, { refresh++ }, scope, { busy = it }, { notes = it })
        }
    }

    detail?.let { p ->
        DetailDialog(
            p, canInstall = busy == null && packStatus == null,
            onInstall = { install(p); detail = null },
            onClose = { detail = null }
        )
    }
}

private fun datapackNote(type: String) = type == "datapack"

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.installedSection(
    type: String,
    profile: com.ghost.launcher.versions.Profile,
    refresh: Int,
    updates: List<InstanceContent.Update>?,
    setUpdates: (List<InstanceContent.Update>?) -> Unit,
    bump: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    setBusy: (String?) -> Unit,
    setNotes: (List<String>) -> Unit
) {
    val rows = InstanceContent.list(profile, type)
    item(span = { GridItemSpan(maxLineSpan) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scope.launch {
                    setBusy("Buscando actualizaciones…")
                    try {
                        val u = InstanceContent.checkUpdates(profile, type)
                        setUpdates(u)
                        setNotes(if (u.isEmpty()) listOf("Todo está al día.") else listOf("${u.size} actualización(es) disponible(s)."))
                        bump()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        setNotes(listOf("No se pudo comprobar: ${e.message}"))
                    }
                    setBusy(null)
                }
            }) { Text("Buscar actualizaciones") }
            if (!updates.isNullOrEmpty()) {
                OutlinedButton(onClick = {
                    scope.launch {
                        setBusy("Actualizando…")
                        try {
                            updates.forEach { InstanceContent.applyUpdate(profile, it) }
                            setUpdates(null)
                            setNotes(listOf("Todo actualizado."))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            setNotes(listOf("No se pudo actualizar: ${e.message}"))
                        }
                        setBusy(null)
                        bump()
                    }
                }) { Text("Actualizar todo") }
            }
        }
    }
    if (rows.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("No hay nada instalado en ${profile.name}.", color = androidx.compose.ui.graphics.Color.Gray)
        }
    }
    items(rows, key = { it.file.absolutePath + refresh }) { row ->
        InstalledRow(row, updates?.firstOrNull { u -> u.item.file == row.file }, profile, bump, scope, setBusy, setNotes)
    }
}

@Composable
private fun InstalledRow(
    item: Installed,
    update: InstanceContent.Update?,
    profile: com.ghost.launcher.versions.Profile,
    bump: () -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    setBusy: (String?) -> Unit,
    setNotes: (List<String>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var enabled by remember(item.file.absolutePath) { mutableStateOf(item.enabled) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    item.file.name.removeSuffix(".disabled") + if (item.auto) " · dependencia" else "",
                    color = cs.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Switch(enabled, {
                if (InstanceContent.setEnabled(item, it)) {
                    enabled = it
                    bump()
                }
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (update != null) {
                Button(onClick = {
                    scope.launch {
                        setBusy("Actualizando ${item.title}…")
                        try {
                            InstanceContent.applyUpdate(profile, update)
                            setNotes(listOf("${item.title} actualizado a ${update.version.number}."))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            setNotes(listOf("No se pudo actualizar: ${e.message}"))
                        }
                        setBusy(null)
                        bump()
                    }
                }) { Text("Actualizar a ${update.version.number}") }
            }
            TextButton(onClick = {
                InstanceContent.remove(profile, item)
                bump()
            }) { Text("Quitar") }
        }
    }
}

@Composable
private fun ProjectCard(p: MProject, onOpen: () -> Unit, onInstall: () -> Unit, enabled: Boolean) {
    val cs = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth().pressable(onOpen)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(cs.primary.copy(alpha = 0.15f))) {
                if (p.iconUrl != null) {
                    AsyncImage(p.iconUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(p.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("por ${p.author}", color = cs.onSurfaceVariant, fontSize = 12.sp)
                Text(p.description, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("⬇ ${fmtCount(p.downloads)}   ♥ ${fmtCount(p.follows)}", color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onInstall, enabled = enabled) { Text("Instalar") }
            OutlinedButton(onClick = onOpen) { Text("Ver detalles") }
        }
    }
}

@Composable
private fun DetailDialog(p: MProject, canInstall: Boolean, onInstall: () -> Unit, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var body by remember { mutableStateOf<String?>(null) }
    var images by remember { mutableStateOf<List<String>>(emptyList()) }
    var fail by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(p.id) {
        try {
            val d = Modrinth.detail(p.id)
            body = plainText(d.body).take(1500)
            images = d.images
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail = e.message
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(p.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (images.isNotEmpty()) {
                    AsyncImage(
                        images.first(), null,
                        Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Text("por ${p.author}", color = cs.onSurfaceVariant, fontSize = 13.sp)
                Text("⬇ ${fmtCount(p.downloads)} descargas · ♥ ${fmtCount(p.follows)} seguidores", fontSize = 13.sp)
                if (p.categories.isNotEmpty()) Text(p.categories.joinToString(" · "), color = cs.primary, fontSize = 12.sp)
                Text(p.description, fontWeight = FontWeight.SemiBold)
                if (body != null) Text(body!!, fontSize = 13.sp)
                else if (fail != null) Text("No se pudo cargar la descripción completa.", color = cs.onSurfaceVariant, fontSize = 12.sp)
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = onInstall, enabled = canInstall) { Text("Instalar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cerrar") } }
    )
}
