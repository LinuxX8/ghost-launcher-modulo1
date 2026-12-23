package com.ghost.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.servers.PingResult
import com.ghost.launcher.servers.Server
import com.ghost.launcher.servers.ServerPing
import com.ghost.launcher.servers.ServerStore
import com.ghost.launcher.servers.ServersDat
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Multijugador: lista propia de servidores, estado real por consulta directa y envío a la lista del juego. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiplayerScreen() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    val profile = ProfileStore.pick(profiles)
    val status = remember { mutableStateMapOf<String, PingResult>() }
    var editing by remember { mutableStateOf<Server?>(null) }
    var adding by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var favOnly by remember { mutableStateOf(false) }

    fun check(s: Server) {
        scope.launch { status[s.id] = ServerPing.ping(s.host, s.port) }
    }

    val shown = ServerStore.servers.filter { !favOnly || it.favorite }
    val recent = ServerStore.servers.filter { it.lastUsed > 0 }.sortedByDescending { it.lastUsed }.take(3)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(Modifier.fillMaxWidth().enter(0)) {
                Text("Multijugador", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(
                    "Guarda tus servidores, mira su estado real y envíalos a la lista del juego. Entras desde Multijugador dentro de Minecraft. Algunos servidores, plugins o anticheats pueden no ser compatibles; un perfil local no entra a servidores con autenticación oficial. No se resuelven registros SRV: usa la dirección y el puerto.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                if (profiles.isEmpty()) {
                    Text("Crea un perfil en Versiones para poder enviar servidores al juego.", fontSize = 13.sp)
                } else {
                    Text("Perfil de destino:", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        profiles.forEach { p -> FilterChip(p.id == profile?.id, { ProfileStore.select(p.id) }, { Text("${p.name} · ${p.summary}") }) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Button(onClick = { adding = true }) { Text("＋ Añadir servidor") }
                    OutlinedButton(onClick = {
                        scope.launch { ServerStore.servers.map { s -> async { status[s.id] = ServerPing.ping(s.host, s.port) } }.awaitAll() }
                    }, enabled = ServerStore.servers.isNotEmpty()) { Text("Actualizar estados") }
                    FilterChip(favOnly, { favOnly = !favOnly }, { Text("♥ Favoritos") })
                }
                if (msg != null) Text(msg!!, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (recent.isNotEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Recientes", fontWeight = FontWeight.Bold)
                    recent.forEach { Text("${it.name} · ${it.address}", fontSize = 13.sp, color = cs.onSurfaceVariant) }
                }
            }
        }
        if (ServerStore.servers.isEmpty()) {
            item { Text("Aún no guardaste ningún servidor.", color = cs.onSurfaceVariant) }
        }
        items(shown, key = { it.id }) { s ->
            val r = status[s.id]
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(cs.primary.copy(alpha = 0.15f))) {
                        r?.icon?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.address, color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                    TextButton(onClick = { ServerStore.toggleFavorite(s.id) }) { Text(if (s.favorite) "♥" else "♡") }
                }
                if (r != null) {
                    Spacer(Modifier.height(4.dp))
                    if (r.ok) {
                        Text("● En línea · ${r.online}/${r.max} jugadores · ${r.version} · ${r.latencyMs} ms", fontSize = 12.sp, color = cs.primary)
                        if (r.motd.isNotEmpty()) Text(r.motd, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text("○ Sin respuesta (${r.error})", fontSize = 12.sp, color = cs.error)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { check(s) }) { Text("Estado") }
                    OutlinedButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("servidor", s.address))
                        msg = "Dirección copiada."
                    }) { Text("Copiar") }
                    Button(onClick = {
                        val p = profile
                        if (p == null) msg = "Crea un perfil primero."
                        else scope.launch {
                            try {
                                val n = withContext(Dispatchers.IO) { ServersDat.addTo(ProfileStore.instanceDir(p.id), listOf(s)) }
                                ServerStore.markUsed(s.id)
                                RecentActivity.add("Servidor enviado al juego: ${s.name}")
                                msg = if (n > 0) "${s.name} se añadió a la lista de ${p.name}. Ábrelo desde Multijugador en Minecraft."
                                else "${s.name} ya estaba en la lista de ${p.name}."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                msg = "No se pudo escribir servers.dat: ${e.message}"
                            }
                        }
                    }) { Text("Añadir al juego") }
                    TextButton(onClick = { editing = s }) { Text("Editar") }
                    TextButton(onClick = { ServerStore.remove(s.id); status.remove(s.id) }) { Text("Eliminar") }
                }
            }
        }
    }

    if (adding || editing != null) {
        val e = editing
        var name by remember(e?.id) { mutableStateOf(e?.name ?: "") }
        var addr by remember(e?.id) { mutableStateOf(e?.address ?: "") }
        var err by remember(e?.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { adding = false; editing = null },
            title = { Text(if (e == null) "Añadir servidor" else "Editar servidor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        addr, { addr = it; err = null }, label = { Text("Dirección (nombre.com o nombre.com:25565)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), isError = err != null,
                        supportingText = { if (err != null) Text(err!!) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val result = if (e == null) ServerStore.add(name, addr) else ServerStore.update(e.id, name, addr)
                    if (result == null) { adding = false; editing = null } else err = result
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { adding = false; editing = null }) { Text("Cancelar") } }
        )
    }
}
