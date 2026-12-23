package com.ghost.launcher.ui

import android.app.ActivityManager
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ghost.launcher.GhostUi
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.auth.MsAuth
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.downloads.DlState
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.launch.JavaRuntime
import com.ghost.launcher.launch.LaunchResult
import com.ghost.launcher.launch.Launcher
import com.ghost.launcher.modrinth.InstanceContent
import com.ghost.launcher.modrinth.MProject
import com.ghost.launcher.modrinth.Modrinth
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinAnim
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.skin.SkinViewer
import com.ghost.launcher.theme.GlassCard
import com.ghost.launcher.versions.Catalog
import com.ghost.launcher.versions.McVersion
import com.ghost.launcher.versions.Net
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileState
import com.ghost.launcher.versions.ProfileStore
import com.ghost.launcher.versions.Installer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

data class NewsItem(val title: String, val version: String, val text: String, val image: String?)

/** Notas de versión oficiales de Minecraft Java (launchercontent.mojang.com). */
private suspend fun fetchNews(): List<NewsItem> {
    val o = JSONObject(Net.getString("https://launchercontent.mojang.com/v2/javaPatchNotes.json"))
    val arr = o.getJSONArray("entries")
    return (0 until minOf(arr.length(), 6)).map {
        val e = arr.getJSONObject(it)
        val img = e.optJSONObject("image")?.optString("url")?.ifEmpty { null }
        NewsItem(
            e.optString("title"), e.optString("version"), e.optString("shortText"),
            img?.let { u -> if (u.startsWith("http")) u else "https://launchercontent.mojang.com$u" }
        )
    }
}

private fun stateLabel(p: Profile?): String = when (p?.state) {
    null -> "Sin perfil"
    ProfileState.PENDING -> "Sin instalar"
    ProfileState.INSTALLING -> "Instalando…"
    ProfileState.READY -> "Instalado"
    ProfileState.WAITING_RUNTIME -> "Instalador descargado"
    ProfileState.FAILED -> "Error de instalación"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onGo: (Section) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    val profile = ProfileStore.pick(profiles)
    val tasks by Downloads.tasks.collectAsState()
    val progress by Installer.progress.collectAsState()
    val player = currentPlayer()
    val skin = SkinStore.current()
    @Suppress("UNUSED_VARIABLE") val rev = SkinStore.revision

    var anim by remember { mutableStateOf(SkinAnim.IDLE) }
    var launching by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LaunchResult?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var localWarn by remember { mutableStateOf(false) }

    var news by remember { mutableStateOf<List<NewsItem>?>(null) }
    var newsError by remember { mutableStateOf(false) }
    var latest by remember { mutableStateOf<List<McVersion>>(emptyList()) }
    var mods by remember { mutableStateOf<List<MProject>>(emptyList()) }
    var packs by remember { mutableStateOf<List<MProject>>(emptyList()) }
    var availMb by remember { mutableLongStateOf(0L) }
    var totalMb by remember { mutableLongStateOf(1L) }

    LaunchedEffect(Unit) {
        try { news = fetchNews() } catch (e: CancellationException) { throw e } catch (e: Exception) { newsError = true }
    }
    LaunchedEffect(Unit) {
        try {
            val all = Catalog.mcVersions()
            latest = listOfNotNull(all.firstOrNull { it.type == "release" }, all.firstOrNull { it.type == "snapshot" })
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    LaunchedEffect(profile?.id) {
        try {
            val mc = profile?.mcVersion
            val loaders = if (profile != null) InstanceContent.loadersFilter(profile, "mod") else emptyList()
            mods = Modrinth.search("", "mod", mc, loaders, "follows", 0, 8).first
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        try {
            packs = Modrinth.search("", "modpack", null, emptyList(), "follows", 0, 8).first
        } catch (e: CancellationException) { throw e } catch (e: Exception) { }
    }
    LaunchedEffect(Unit) {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        while (true) {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            totalMb = mi.totalMem / 1048576L
            availMb = mi.availMem / 1048576L
            delay(4000)
        }
    }

    fun play() {
        val acc = AccountStore.active
        notice = null
        val eng = GhostUi.engine
        when {
            profile == null -> notice = "Crea un perfil en Versiones para poder jugar."
            acc == null -> notice = "Para jugar inicia sesión con Microsoft o crea un perfil local en Perfil."
            acc.local && !AccountStore.localAck -> localWarn = true
            eng.isAvailable() -> scope.launch {
                launching = true
                step = "Verificando cuenta…"
                try {
                    if (profile.state != ProfileState.READY) {
                        notice = if (profile.state == ProfileState.WAITING_RUNTIME)
                            "Forge y NeoForge todavía no se pueden lanzar desde Ghost. Usa Vanilla, Fabric o Quilt."
                        else "Primero instala el perfil en la sección Versiones."
                    } else {
                        val fresh = MsAuth.ensureFresh(acc)
                        val err = eng.launch(
                            profile.id, profile.name, profile.launchId, profile.jvmArgs, profile.ramMb,
                            ProfileStore.instanceDir(profile.id), fresh.name, fresh.uuid, fresh.mcToken,
                            fresh.refreshToken, fresh.mcExpiry, fresh.local
                        )
                        if (err != null) notice = err else com.ghost.launcher.store.Missions.emit("play_started")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    notice = e.message ?: "No se pudo iniciar"
                }
                launching = false
            }
            else -> scope.launch {
                launching = true
                step = ""
                result = Launcher.prepare(profile, acc) { step = it }
                launching = false
            }
        }
    }

    val hero: @Composable ColumnScope.() -> Unit = {
        GlassCard(Modifier.fillMaxWidth().enter(0)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SkinViewer(
                    SkinStore.bitmap(skin), SkinStore.isSlim(skin), anim,
                    Modifier.fillMaxWidth().height(280.dp), animate = Settings.fx
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(anim == SkinAnim.IDLE, { anim = SkinAnim.IDLE }, { Text("Reposo") })
                    FilterChip(anim == SkinAnim.WALK, { anim = SkinAnim.WALK }, { Text("Caminar") })
                }
                Spacer(Modifier.height(8.dp))
                Text(player.name, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Premium.badgeText?.let { Text(it, color = cs.primary, fontWeight = FontWeight.Bold) }
                Premium.titleText?.let { Text(it, color = cs.onSurfaceVariant, fontSize = 13.sp) }
                Text("Skin: ${skin.name}", color = cs.onSurfaceVariant, fontSize = 13.sp)
                Text(
                    if (profile != null) "${profile.name} · ${profile.summary}" else "Sin versión seleccionada",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center
                )
                if (profiles.size > 1) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        profiles.forEach { p -> FilterChip(p.id == profile?.id, { ProfileStore.select(p.id) }, { Text(p.name) }) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                PlayButton(
                    "JUGAR", enabled = profile != null, busy = launching || GhostUi.progressText != null,
                    onClick = { play() }, modifier = Modifier.fillMaxWidth()
                )
                if (launching) Text(step, color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                GhostUi.progressText?.let { t ->
                    Text(t, color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
                    if (GhostUi.progressPercent in 0..100) {
                        LinearProgressIndicator(progress = { GhostUi.progressPercent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
                if (notice != null) Text(notice!!, color = cs.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
            }
        }
    }

    val cards: @Composable ColumnScope.() -> Unit = {
        var i = 1
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Estado del launcher", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            StatusRow("Cuenta", if (player.microsoft) "Microsoft · ${player.name}" else "Invitado")
            StatusRow("Perfil", stateLabel(profile) + (progress[profile?.id]?.let { " · ${it.stage}" } ?: ""))
            StatusRow("Runtime de Java", listOf(8, 17, 21).joinToString(" · ") { "J$it ${if (JavaRuntime.find(it) != null) "✔" else "✘"}" })
            StatusRow("Descargas", "${tasks.count { it.state == DlState.RUNNING }} en curso · ${tasks.count { it.state == DlState.DONE }} listas")
            if (!GhostUi.engine.isAvailable() && JavaRuntime.find(17) == null && JavaRuntime.find(8) == null && JavaRuntime.find(21) == null) {
                Text(
                    "El motor de ejecución de Java para Android aún no está integrado: JUGAR prepara todo, pero Minecraft todavía no arranca.",
                    color = cs.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Memoria", fontWeight = FontWeight.Bold)
            val used = (totalMb - availMb).coerceAtLeast(0)
            Text("En uso: $used MB de $totalMb MB · libres $availMb MB", color = cs.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { (used.toFloat() / totalMb).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            if (profile != null) {
                Text(
                    "${profile.name} usará ${profile.ramMb} MB" + if (profile.ramMb > availMb) " · más de lo libre ahora" else "",
                    fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Últimas versiones", fontWeight = FontWeight.Bold)
            if (latest.isEmpty()) Text("Cargando…", color = cs.onSurfaceVariant, fontSize = 13.sp)
            latest.forEach {
                Text("${if (it.type == "release") "Release" else "Snapshot"} ${it.id} · ${it.releaseTime.take(10)}", fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { onGo(Section.VERSIONS) }) { Text("Crear perfil") }
        }
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Noticias de Minecraft", fontWeight = FontWeight.Bold)
            val n = news
            when {
                n != null && n.isNotEmpty() -> n.forEach {
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (it.image != null) {
                            AsyncImage(it.image, null, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(10.dp))
                        }
                        Column {
                            Text(it.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (it.text.isNotEmpty()) Text(it.text, color = cs.onSurfaceVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                newsError -> Text("No se pudieron cargar las noticias (sin conexión).", color = cs.onSurfaceVariant, fontSize = 13.sp)
                else -> Text("Cargando…", color = cs.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        ProjectStrip("Mods recomendados", mods, i++) { onGo(Section.MODS) }
        ProjectStrip("Modpacks destacados", packs, i++) { onGo(Section.MODPACKS) }
        SpotifyWidget(i++)
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Actividad reciente", fontWeight = FontWeight.Bold)
            if (RecentActivity.entries.isEmpty()) Text("Aún no hay actividad.", color = cs.onSurfaceVariant, fontSize = 13.sp)
            RecentActivity.entries.take(6).forEach {
                Text(
                    "${DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)} · ${it.text}",
                    fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
        GlassCard(Modifier.fillMaxWidth().enter(i++)) {
            Text("Acceso rápido", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onGo(Section.VERSIONS) }) { Text("Versiones") }
                OutlinedButton(onClick = { onGo(Section.SKINS) }) { Text("Skins") }
                OutlinedButton(onClick = { onGo(Section.MODS) }) { Text("Mods") }
                OutlinedButton(onClick = { onGo(Section.SERVERS) }) { Text("Multijugador") }
                OutlinedButton(onClick = { onGo(Section.CLIENT) }) { Text("Ghost Client") }
                OutlinedButton(onClick = { onGo(Section.STORE) }) { Text("Store") }
                OutlinedButton(onClick = { onGo(Section.THEMES) }) { Text("Temas") }
                OutlinedButton(onClick = { onGo(Section.SETTINGS) }) { Text("Ajustes") }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 720.dp) {
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(0.42f).verticalScroll(rememberScrollState())) { hero() }
                Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { cards() }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                hero()
                cards()
            }
        }
    }

    if (localWarn) {
        AlertDialog(
            onDismissRequest = { localWarn = false },
            title = { Text("Perfil local") },
            text = {
                Text(
                    "Estás jugando con un perfil local, no con una cuenta de Microsoft. Funciona en modo un jugador y en servidores que admiten modo sin conexión; no entra a servidores con autenticación oficial. Minecraft Java es un producto de pago de Mojang.",
                    fontSize = 13.sp
                )
            },
            confirmButton = { TextButton(onClick = { AccountStore.localAck = true; localWarn = false; play() }) { Text("Entendido, jugar") } },
            dismissButton = { TextButton(onClick = { localWarn = false }) { Text("Cancelar") } }
        )
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text(if (r is LaunchResult.Prepared) "Lanzamiento preparado" else "No se pudo preparar") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (r) {
                        is LaunchResult.Failed -> Text(r.message)
                        is LaunchResult.Prepared -> {
                            val pl = r.plan
                            Text("Clase principal: ${pl.mainClass}", fontSize = 13.sp)
                            Text("Java requerido: ${pl.javaMajor} · ${if (r.runtimeFound) "runtime encontrado" else "runtime no instalado"}", fontSize = 13.sp)
                            Text("Archivos en el classpath: ${pl.classpath.size}", fontSize = 13.sp)
                            if (pl.missingFiles.isNotEmpty()) {
                                Text("Faltan ${pl.missingFiles.size} archivos: abre Versiones y pulsa Reparar.", color = cs.error, fontSize = 13.sp)
                            }
                            Text("Comando completo guardado en: ${pl.planFile.absolutePath}", color = cs.onSurfaceVariant, fontSize = 12.sp)
                            Text(
                                "Cuenta y archivos verificados. Falta el motor que ejecuta Java dentro de Android (runtime ARM + capa gráfica); sin él, Minecraft todavía no arranca desde esta versión del launcher.",
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { result = null }) { Text("Entendido") } }
        )
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = cs.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.weight(0.38f))
        Text(value, fontSize = 13.sp, modifier = Modifier.weight(0.62f))
    }
}

@Composable
private fun ProjectStrip(title: String, list: List<MProject>, index: Int, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    GlassCard(Modifier.fillMaxWidth().enter(index)) {
        Text(title, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) {
            Text("Cargando…", color = cs.onSurfaceVariant, fontSize = 13.sp)
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { p ->
                    Column(Modifier.width(88.dp).pressable(onOpen), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(cs.primary.copy(alpha = 0.15f))) {
                            if (p.iconUrl != null) AsyncImage(p.iconUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Text(p.title, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
