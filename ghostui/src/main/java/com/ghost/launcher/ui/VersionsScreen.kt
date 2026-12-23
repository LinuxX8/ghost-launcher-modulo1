package com.ghost.launcher.ui

import android.app.ActivityManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.rememberCoroutineScope
import com.ghost.launcher.modrinth.Mrpack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.Catalog
import com.ghost.launcher.versions.DEFAULT_JVM
import com.ghost.launcher.versions.Installer
import com.ghost.launcher.versions.Loader
import com.ghost.launcher.versions.McVersion
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileState
import com.ghost.launcher.versions.ProfileStore
import java.util.UUID

// ───────────────────────── Versiones ─────────────────────────
@Composable
fun VersionsScreen() {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) NewProfileScreen(onClose = { creating = false })
    else ProfilesScreen(onNew = { creating = true })
}

/** Tope de RAM para el juego: 60 % de la memoria del equipo, entre 1,5 y 8 GB, en pasos de 512 MB. */
private fun deviceMaxRam(ctx: Context): Int {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val mb = (mi.totalMem / 1048576L).toInt()
    return (((mb * 6 / 10) / 512) * 512).coerceIn(1536, 8192)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfilesScreen(onNew: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    val progress by Installer.progress.collectAsState()
    val packStatus by Mrpack.status.collectAsState()
    var toDelete by remember { mutableStateOf<Profile?>(null) }
    var editing by remember { mutableStateOf<Profile?>(null) }
    var exporting by remember { mutableStateOf<Profile?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val selected = ProfileStore.pick(profiles)

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val p = exporting
        if (uri != null && p != null) {
            message = try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(ProfileStore.exportJson(p).toByteArray(Charsets.UTF_8)) }
                "Perfil exportado."
            } catch (e: Exception) {
                "No se pudo exportar: ${e.message}"
            }
        }
        exporting = null
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("No se pudo leer el archivo")
                    }
                    if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                        message = "Instalando modpack…"
                        val f = withContext(Dispatchers.IO) {
                            File(ProfileStore.gameDir, "cache/import.mrpack").also { it.parentFile?.mkdirs(); it.writeBytes(bytes) }
                        }
                        val created = Mrpack.installFile(f)
                        message = "Modpack importado como \"${created.name}\"."
                    } else {
                        val created = ProfileStore.importJson(String(bytes, Charsets.UTF_8))
                        message = "Perfil \"${created.name}\" importado. Pulsa Instalar."
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = "No se pudo importar: ${e.message}"
                }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onNew, modifier = Modifier.weight(1f)) { Text("＋ Nuevo perfil") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Importar") }
            }
        }
        if (message != null || packStatus != null) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(packStatus ?: message ?: "", fontSize = 13.sp)
                    if (packStatus != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
        if (profiles.isEmpty()) {
            item {
                Text(
                    "Aún no tienes perfiles. Crea uno para elegir la versión de Minecraft, el cargador, la RAM y los argumentos de JVM. También puedes importar un perfil exportado o un modpack .mrpack.",
                    color = cs.onSurfaceVariant
                )
            }
        }
        items(profiles, key = { it.id }) { p ->
            ProfileCard(
                p, progress[p.id], selected = p.id == selected?.id,
                onSelect = { ProfileStore.select(p.id) },
                onEdit = { editing = p }, onDelete = { toDelete = p },
                onDuplicate = { ProfileStore.duplicate(p.id); message = "Perfil duplicado con sus mods y ajustes." },
                onExport = { exporting = p; exportLauncher.launch(p.name.replace('/', '_') + ".ghostprofile.json") }
            )
        }
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminar perfil") },
            text = { Text("Se elimina \"${p.name}\" con sus mods, mundos y ajustes. Los archivos compartidos del juego (versiones, librerías) se conservan; puedes liberarlos desde Ajustes.") },
            confirmButton = {
                TextButton(onClick = {
                    Installer.cancel(p.id)
                    ProfileStore.remove(p.id)
                    scope.launch(Dispatchers.IO) { File(ProfileStore.gameDir, "instances/${p.id}").deleteRecursively() }
                    toDelete = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
    editing?.let { p -> EditDialog(p, onDismiss = { editing = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileCard(
    p: Profile, prog: Installer.Progress?, selected: Boolean,
    onSelect: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onDuplicate: () -> Unit, onExport: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            if (selected) Text("★ En uso", color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(p.summary, color = cs.onSurfaceVariant, fontSize = 13.sp)
        Text("RAM ${p.ramMb} MB", color = cs.onSurfaceVariant, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        val status = when (p.state) {
            ProfileState.PENDING -> "Sin instalar"
            ProfileState.INSTALLING ->
                if (prog == null) "Instalando…"
                else if (prog.total > 0) "${prog.stage} · ${prog.done}/${prog.total}"
                else prog.stage
            ProfileState.READY -> "✔ Instalado"
            ProfileState.WAITING_RUNTIME ->
                "Descargado. El instalador de ${p.loader.label} se ejecutará cuando exista el runtime de Java (módulo de lanzamiento)."
            ProfileState.FAILED -> "Error: ${p.error}"
        }
        Text(status, fontSize = 13.sp)
        if (p.state == ProfileState.INSTALLING) {
            Spacer(Modifier.height(6.dp))
            if (prog != null && prog.total > 0) {
                LinearProgressIndicator(progress = { prog.done.toFloat() / prog.total }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when (p.state) {
                ProfileState.PENDING -> Button(onClick = { Installer.install(p) }) { Text("Instalar") }
                ProfileState.FAILED -> Button(onClick = { Installer.install(p) }) { Text("Reintentar") }
                ProfileState.INSTALLING -> OutlinedButton(onClick = { Installer.cancel(p.id) }) { Text("Cancelar") }
                else -> OutlinedButton(onClick = { Installer.install(p) }) { Text("Reparar") }
            }
            if (!selected) OutlinedButton(onClick = onSelect) { Text("Usar") }
            TextButton(onClick = onEdit, enabled = p.state != ProfileState.INSTALLING) { Text("Editar") }
            TextButton(onClick = onDuplicate) { Text("Duplicar") }
            TextButton(onClick = onExport) { Text("Exportar") }
            TextButton(onClick = onDelete) { Text("Eliminar") }
        }
    }
}

@Composable
private fun RamJvmFields(ram: Float, onRam: (Float) -> Unit, jvm: String, onJvm: (String) -> Unit, maxRam: Int) {
    Text("Memoria RAM: ${ram.toInt()} MB", fontWeight = FontWeight.Bold)
    Slider(
        value = ram,
        onValueChange = onRam,
        valueRange = 1024f..maxRam.toFloat(),
        steps = ((maxRam - 1024) / 512 - 1).coerceAtLeast(0)
    )
    OutlinedTextField(
        value = jvm, onValueChange = onJvm,
        label = { Text("Argumentos de JVM") },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun EditDialog(p: Profile, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val maxRam = remember { deviceMaxRam(ctx) }
    var name by remember { mutableStateOf(p.name) }
    var ram by remember { mutableStateOf(p.ramMb.coerceIn(1024, maxRam).toFloat()) }
    var jvm by remember { mutableStateOf(p.jvmArgs) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar perfil") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                RamJvmFields(ram, { ram = it }, jvm, { jvm = it }, maxRam)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ProfileStore.update(p.id) {
                    it.copy(name = name.ifBlank { p.name }, ramMb = ram.toInt(), jvmArgs = jvm.trim())
                }
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewProfileScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var all by remember { mutableStateOf<List<McVersion>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        loading = true
        loadError = null
        try {
            all = Catalog.mcVersions(force = reload > 0)
        } catch (e: Exception) {
            loadError = e.message ?: "No se pudo obtener la lista de versiones"
        }
        loading = false
    }

    var name by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("release") }
    var query by remember { mutableStateOf("") }
    var mc by remember { mutableStateOf<McVersion?>(null) }
    var loader by remember { mutableStateOf(Loader.VANILLA) }
    var loaderVersions by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaderLoading by remember { mutableStateOf(false) }
    var loaderVer by remember { mutableStateOf<String?>(null) }
    val maxRam = remember { deviceMaxRam(ctx) }
    var ram by remember { mutableStateOf(minOf(2048, maxRam).toFloat()) }
    var jvm by remember { mutableStateOf(com.ghost.launcher.core.Settings.defaultJvm) }

    LaunchedEffect(mc?.id, loader) {
        loaderVersions = emptyList()
        loaderVer = null
        val v = mc
        if (v != null && loader != Loader.VANILLA) {
            loaderLoading = true
            try {
                loaderVersions = Catalog.loaderVersions(loader, v.id)
                loaderVer = loaderVersions.firstOrNull()
            } catch (e: Exception) {
                loaderVersions = emptyList()
            }
            loaderLoading = false
        }
    }

    val shown = remember(all, filter, query) {
        all.filter {
            val typeOk = when (filter) {
                "release" -> it.type == "release"
                "snapshot" -> it.type == "snapshot"
                else -> it.type.startsWith("old")
            }
            typeOk && it.id.contains(query.trim(), ignoreCase = true)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Nuevo perfil", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Cancelar") }
        }

        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Nombre (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )

        Text("Versión de Minecraft", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == "release", onClick = { filter = "release" }, label = { Text("Releases") })
            FilterChip(selected = filter == "snapshot", onClick = { filter = "snapshot" }, label = { Text("Snapshots") })
            FilterChip(selected = filter == "old", onClick = { filter = "old" }, label = { Text("Antiguas") })
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Buscar (ej. 1.20)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        when {
            loading -> Text("Cargando versiones…", color = cs.onSurfaceVariant)
            loadError != null -> {
                Text("Error: $loadError", color = cs.error)
                OutlinedButton(onClick = { reload++ }) { Text("Reintentar") }
            }
            else -> LazyColumn(Modifier.fillMaxWidth().height(240.dp)) {
                items(shown, key = { it.id }) { v ->
                    val sel = mc?.id == v.id
                    Row(
                        Modifier.fillMaxWidth()
                            .background(
                                if (sel) cs.primary.copy(alpha = 0.22f) else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { mc = v }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(v.id, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        Text(v.releaseTime.take(10), color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }

        Text("Cargador", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Loader.values().forEach { l ->
                FilterChip(selected = loader == l, onClick = { loader = l }, label = { Text(l.label) })
            }
        }
        if (loader != Loader.VANILLA) {
            when {
                mc == null -> Text("Elige primero una versión de Minecraft.", color = cs.onSurfaceVariant)
                loaderLoading -> Text("Buscando versiones de ${loader.label}…", color = cs.onSurfaceVariant)
                loaderVersions.isEmpty() ->
                    Text("No hay versiones de ${loader.label} para Minecraft ${mc?.id}.", color = cs.onSurfaceVariant)
                else -> Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    loaderVersions.take(15).forEach { lv ->
                        FilterChip(selected = loaderVer == lv, onClick = { loaderVer = lv }, label = { Text(lv) })
                    }
                }
            }
        }
        if (loader == Loader.FORGE || loader == Loader.NEOFORGE) {
            Text(
                "De ${loader.label} se descarga el instalador oficial. Se ejecutará cuando exista el runtime de Java (módulo de lanzamiento).",
                color = cs.onSurfaceVariant, fontSize = 13.sp
            )
        }

        RamJvmFields(ram, { ram = it }, jvm, { jvm = it }, maxRam)

        val ready = mc != null && (loader == Loader.VANILLA || loaderVer != null)
        Button(
            onClick = {
                val v = mc
                if (v != null) {
                    val profile = Profile(
                        id = UUID.randomUUID().toString(),
                        name = name.ifBlank { "${v.id} ${loader.label}" },
                        mcVersion = v.id,
                        loader = loader,
                        loaderVersion = if (loader == Loader.VANILLA) null else loaderVer,
                        ramMb = ram.toInt(),
                        jvmArgs = jvm.trim()
                    )
                    ProfileStore.add(profile)
                    Installer.install(profile)
                    onClose()
                }
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Crear e instalar") }
    }
}
