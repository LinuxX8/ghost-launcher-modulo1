package com.ghost.launcher.versions

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Instala un perfil: version.json, cliente, librerías y recursos (assets) de Minecraft,
 * más el perfil de Fabric/Quilt. Para Forge/NeoForge descarga el instalador oficial.
 * Los archivos que ya existen y coinciden se saltan, así reintentar es rápido.
 */
object Installer {
    data class Progress(val stage: String, val done: Int = 0, val total: Int = 0)

    private data class Item(val dest: File, val url: String, val sha1: String?, val size: Long?)
    internal data class LibFile(val path: String, val url: String, val sha1: String?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val progress: StateFlow<Map<String, Progress>> = _progress

    private fun setP(id: String, p: Progress?) {
        _progress.update { m -> if (p == null) m - id else m + (id to p) }
    }

    fun install(p: Profile) {
        if (jobs[p.id]?.isActive == true) return
        jobs[p.id] = scope.launch {
            ProfileStore.setState(p.id, ProfileState.INSTALLING, null)
            try {
                val end = doInstall(p)
                ProfileStore.setState(p.id, end, null)
                com.ghost.launcher.store.Missions.emit("version_installed")
            } catch (e: CancellationException) {
                ProfileStore.setState(p.id, ProfileState.PENDING, null)
                throw e
            } catch (e: Exception) {
                ProfileStore.setState(p.id, ProfileState.FAILED, e.message ?: "Error desconocido")
            } finally {
                setP(p.id, null)
            }
        }
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
    }

    private suspend fun doInstall(p: Profile): ProfileState {
        val root = ProfileStore.gameDir.apply { mkdirs() }
        if (root.usableSpace < 800L * 1024 * 1024) {
            throw IOException("Poco espacio libre: se necesitan unos 800 MB")
        }

        setP(p.id, Progress("Leyendo la versión…"))
        val mc = Catalog.mcVersions().firstOrNull { it.id == p.mcVersion }
            ?: throw IOException("No se encontró Minecraft ${p.mcVersion}")
        val vDir = File(root, "versions/${mc.id}")
        val vJson = File(vDir, "${mc.id}.json")
        Net.download(mc.url, vJson, mc.sha1)
        val meta = JSONObject(vJson.readText())

        val libs = LinkedHashMap<String, LibFile>()
        fun addLibs(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                libFile(arr.getJSONObject(i))?.let { libs.putIfAbsent(it.path, it) }
            }
        }
        addLibs(meta.optJSONArray("libraries"))

        // Fabric y Quilt: su perfil JSON añade librerías y la clase principal
        var launchId = mc.id
        if (p.loader == Loader.FABRIC || p.loader == Loader.QUILT) {
            val lv = p.loaderVersion ?: throw IOException("Falta la versión del cargador")
            setP(p.id, Progress("Descargando ${p.loader.label}…"))
            val txt = Net.getString(Catalog.profileJsonUrl(p.loader, mc.id, lv))
            val lj = JSONObject(txt)
            launchId = lj.getString("id")
            val f = File(root, "versions/$launchId/$launchId.json")
            f.parentFile?.mkdirs()
            f.writeText(txt)
            addLibs(lj.optJSONArray("libraries"))
        }

        // 1) Cliente
        val client = meta.getJSONObject("downloads").getJSONObject("client")
        fetchAll(
            p.id, "Cliente de Minecraft",
            listOf(
                Item(
                    File(vDir, "${mc.id}.jar"), client.getString("url"),
                    client.optString("sha1").ifEmpty { null },
                    client.optLong("size", -1L).takeIf { it > 0 }
                )
            ),
            1
        )

        // 2) Librerías
        fetchAll(
            p.id, "Librerías",
            libs.values.map { Item(File(root, "libraries/${it.path}"), it.url, it.sha1, null) },
            8
        )

        // 3) Recursos (sonidos, idiomas…)
        val ai = meta.getJSONObject("assetIndex")
        val idxFile = File(root, "assets/indexes/${ai.getString("id")}.json")
        Net.download(ai.getString("url"), idxFile, ai.optString("sha1").ifEmpty { null })
        val objs = JSONObject(idxFile.readText()).getJSONObject("objects")
        val assets = objs.keys().asSequence().map { k ->
            val o = objs.getJSONObject(k)
            val h = o.getString("hash")
            val pre = h.substring(0, 2)
            Item(
                File(root, "assets/objects/$pre/$h"),
                "https://resources.download.minecraft.net/$pre/$h", h,
                o.optLong("size", -1L).takeIf { it > 0 }
            )
        }.distinctBy { it.sha1 }.toList()
        fetchAll(p.id, "Recursos", assets, 16)

        // 4) Forge / NeoForge: solo se descarga el instalador oficial
        val end: ProfileState
        if (p.loader == Loader.FORGE || p.loader == Loader.NEOFORGE) {
            val lv = p.loaderVersion ?: throw IOException("Falta la versión del cargador")
            val name: String
            val url: String
            if (p.loader == Loader.FORGE) {
                val full = "${mc.id}-$lv"
                name = "forge-$full-installer.jar"
                url = "https://maven.minecraftforge.net/net/minecraftforge/forge/$full/$name"
            } else {
                name = "neoforge-$lv-installer.jar"
                url = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$lv/$name"
            }
            fetchAll(
                p.id, "Instalador de ${p.loader.label}",
                listOf(Item(File(root, "installers/$name"), url, null, null)), 1
            )
            end = ProfileState.WAITING_RUNTIME
        } else {
            end = ProfileState.READY
        }
        ProfileStore.update(p.id) { it.copy(launchId = launchId) }
        return end
    }

    private suspend fun fetchAll(pid: String, stage: String, items: List<Item>, parallel: Int) = coroutineScope {
        setP(pid, Progress(stage, 0, items.size))
        val sem = Semaphore(parallel)
        val done = AtomicInteger(0)
        items.map { item ->
            async {
                sem.withPermit { Net.download(item.url, item.dest, item.sha1, item.size) }
                val d = done.incrementAndGet()
                if (d % 8 == 0 || d == items.size) setP(pid, Progress(stage, d, items.size))
            }
        }.awaitAll()
    }

    /** Aplica las reglas de sistema operativo de Mojang; en Android se trata como Linux. */
    private fun allowed(lib: JSONObject): Boolean {
        val rules = lib.optJSONArray("rules") ?: return true
        var ok = false
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            val os = r.optJSONObject("os")
            val applies = os == null || os.optString("name") == "linux"
            if (applies) ok = r.getString("action") == "allow"
        }
        return ok
    }

    internal fun libFile(lib: JSONObject): LibFile? {
        if (!allowed(lib)) return null
        val name = lib.optString("name")
        // Las librerías nativas (.so) se resolverán para ARM en el módulo de lanzamiento
        if (name.contains(":natives-")) return null

        val art = lib.optJSONObject("downloads")?.optJSONObject("artifact")
        if (art != null) {
            val path = art.optString("path")
            val url = art.optString("url")
            if (path.isEmpty() || url.isEmpty()) return null
            return LibFile(path, url, art.optString("sha1").ifEmpty { null })
        }
        if (lib.has("downloads")) return null // solo trae nativos clásicos

        // Estilo Maven (Fabric/Quilt): grupo:artefacto:versión[:clasificador]
        val parts = name.split(':')
        if (parts.size < 3) return null
        val g = parts[0]
        val a = parts[1]
        val v = parts[2]
        val cl = if (parts.size >= 4) "-${parts[3]}" else ""
        val path = "${g.replace('.', '/')}/$a/$v/$a-$v$cl.jar"
        var base = lib.optString("url").ifEmpty { "https://libraries.minecraft.net/" }
        if (!base.endsWith("/")) base += "/"
        return LibFile(path, base + path, lib.optString("sha1").ifEmpty { null })
    }
}
