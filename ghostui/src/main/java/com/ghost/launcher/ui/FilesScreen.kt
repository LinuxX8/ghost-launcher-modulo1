package com.ghost.launcher.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun inside(root: File, f: File): Boolean {
    val r = root.canonicalPath
    val p = f.canonicalPath
    return p == r || p.startsWith(r + File.separator)
}

private fun uniqueTarget(dir: File, name: String): File {
    var t = File(dir, name)
    var n = 1
    while (t.exists()) {
        val dot = name.lastIndexOf('.')
        t = if (dot > 0) File(dir, name.substring(0, dot) + " (copia $n)" + name.substring(dot)) else File(dir, "$name (copia $n)")
        n++
    }
    return t
}

private fun zipDir(src: File, out: java.io.OutputStream) {
    ZipOutputStream(out).use { z ->
        val base = src.parentFile ?: src
        src.walkTopDown().filter { it.isFile }.forEach { f ->
            z.putNextEntry(ZipEntry(f.relativeTo(base).path.replace(File.separatorChar, '/')))
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
    }
}

/**
 * Gestor de archivos limitado a la carpeta del juego (versiones, perfiles con sus mods, mundos, capturas…).
 * No pide permisos de almacenamiento: usa solo la carpeta de la app y el selector de archivos del sistema.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val root = remember { ProfileStore.gameDir.canonicalFile }
    var dir by remember { mutableStateOf(root) }
    var tick by remember { mutableIntStateOf(0) }
    var sort by remember { mutableStateOf("name") }
    var query by remember { mutableStateOf("") }
    var deep by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var clip by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var toDelete by remember { mutableStateOf<File?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<File?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dir, tick, sort, query, deep) {
        entries = withContext(Dispatchers.IO) {
            val base: List<File> = if (query.isNotBlank() && deep) {
                dir.walkTopDown().maxDepth(6).filter { it != dir && it.name.contains(query, true) }.take(500).toList()
            } else {
                (dir.listFiles()?.toList() ?: emptyList()).filter { query.isBlank() || it.name.contains(query, true) }
            }
            when (sort) {
                "size" -> base.sortedByDescending { if (it.isFile) it.length() else -1L }
                "date" -> base.sortedByDescending { it.lastModified() }
                else -> base.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            msg = try {
                withContext(Dispatchers.IO) {
                    var name = "importado"
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) name = c.getString(0) ?: name
                    }
                    val target = uniqueTarget(dir, name.replace('/', '_'))
                    ctx.contentResolver.openInputStream(uri)?.use { i -> target.outputStream().use { i.copyTo(it) } }
                }
                tick++
                "Archivo importado."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo importar: ${e.message}"
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val f = exporting
        if (uri != null && f != null) scope.launch {
            msg = try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { o ->
                        if (f.isDirectory) zipDir(f, o) else f.inputStream().use { it.copyTo(o) }
                    }
                }
                "Exportado."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo exportar: ${e.message}"
            }
        }
        exporting = null
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                Text("Archivos del juego", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(dir.relativeTo(root.parentFile ?: root).path, color = cs.onSurfaceVariant, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dir.parentFile?.let { if (inside(root, it)) dir = it } }, enabled = dir != root) { Text("⬆ Subir") }
                    Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Importar") }
                    OutlinedButton(onClick = { newFolder = true }) { Text("Nueva carpeta") }
                    val c = clip
                    if (c != null) {
                        Button(onClick = {
                            val (src, move) = c
                            scope.launch {
                                msg = try {
                                    withContext(Dispatchers.IO) {
                                        if (!inside(root, src) || !src.exists()) throw java.io.IOException("El origen ya no existe")
                                        if (src.isDirectory && inside(src, dir)) throw java.io.IOException("No se puede copiar una carpeta dentro de sí misma")
                                        val t = uniqueTarget(dir, src.name)
                                        if (move) {
                                            if (!src.renameTo(t)) { src.copyRecursively(t); src.deleteRecursively() }
                                            Unit
                                        } else src.copyRecursively(t)
                                    }
                                    clip = null
                                    tick++
                                    if (move) "Movido." else "Copiado."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    "No se pudo pegar: ${e.message}"
                                }
                            }
                        }) { Text("Pegar " + c.first.name.take(12)) }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("name" to "Nombre", "size" to "Tamaño", "date" to "Fecha").forEach { (k, l) -> FilterChip(sort == k, { sort = k }, { Text(l) }) }
                    FilterChip(deep, { deep = !deep }, { Text("Buscar en subcarpetas") })
                }
                OutlinedTextField(query, { query = it }, label = { Text("Buscar por nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                if (msg != null) Text(msg!!, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (entries.isEmpty()) item { Text("Carpeta vacía.", color = cs.onSurfaceVariant) }
        items(entries, key = { it.absolutePath }) { f ->
            GlassCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = f.isDirectory) { if (inside(root, f)) { dir = f; query = "" } },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (f.isDirectory) "📁" else "📄", fontSize = 22.sp)
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (f.isDirectory) "${f.listFiles()?.size ?: 0} elementos" else fmtBytes(f.length())) + " · " +
                                DateUtils.getRelativeTimeSpanString(f.lastModified(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                            color = cs.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { clip = f to false }) { Text("Copiar") }
                    TextButton(onClick = { clip = f to true }) { Text("Mover") }
                    TextButton(onClick = { renaming = f }) { Text("Renombrar") }
                    TextButton(onClick = { exporting = f; exportLauncher.launch(if (f.isDirectory) f.name + ".zip" else f.name) }) {
                        Text(if (f.isDirectory) "Exportar ZIP" else "Exportar")
                    }
                    TextButton(onClick = { toDelete = f }) { Text("Eliminar") }
                }
            }
        }
    }

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminar") },
            text = { Text("¿Eliminar \"${f.name}\"${if (f.isDirectory) " y todo su contenido" else ""}? No se puede deshacer. Si es un mundo o una captura, no tendrás copia.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        msg = try {
                            withContext(Dispatchers.IO) {
                                if (!inside(root, f) || f.canonicalPath == root.canonicalPath) throw java.io.IOException("Ruta no permitida")
                                f.deleteRecursively()
                            }
                            tick++
                            "Eliminado."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "No se pudo eliminar: ${e.message}"
                        }
                        toDelete = null
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
    renaming?.let { f ->
        var name by remember(f.absolutePath) { mutableStateOf(f.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Renombrar") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    msg = if (n.isEmpty() || n.contains('/') || n.contains('\\')) "Nombre no válido."
                    else if (File(f.parentFile, n).exists()) "Ya existe un elemento con ese nombre."
                    else if (f.renameTo(File(f.parentFile, n))) { tick++; "Renombrado." } else "No se pudo renombrar."
                    renaming = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } }
        )
    }
    if (newFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("Nueva carpeta") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    msg = if (n.isEmpty() || n.contains('/') || n.contains('\\')) "Nombre no válido."
                    else if (File(dir, n).mkdirs()) { tick++; "Carpeta creada." } else "No se pudo crear (¿ya existe?)."
                    newFolder = false
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Cancelar") } }
        )
    }
}
