package com.ghost.launcher.versions

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PStatus(val label: String) {
    NEW("Sin instalar"),
    INSTALLING("Instalando"),
    INSTALLED("Instalado"),
    INSTALLER_READY("Instalador descargado"),
    ERROR("Error")
}

data class Profile(
    val id: String,
    val name: String,
    val mc: String,
    val loader: Loader,
    val loaderVersion: String = "",
    val versionId: String = "",
    val ramMb: Int = 2048,
    val status: PStatus = PStatus.NEW,
    val error: String = ""
)

data class InstallResult(val versionId: String, val loaderVersion: String, val status: PStatus)

object Installer {
    /** Instala todo lo necesario para un perfil. Se puede repetir para reparar o actualizar. */
    fun run(p: Profile, onProgress: (String, Float) -> Unit): InstallResult {
        listOf("mods", "config", "saves", "resourcepacks", "shaderpacks", "screenshots", "logs")
            .forEach { java.io.File(GhostPaths.instance(p.id), it).mkdirs() }

        Mojang.installVanilla(p.mc) { s, f -> onProgress(s, f * 0.9f) }
        return when (p.loader) {
            Loader.VANILLA -> InstallResult(p.mc, "", PStatus.INSTALLED)
            Loader.FABRIC, Loader.QUILT -> {
                onProgress("Instalando ${p.loader.label}", 0.93f)
                val (vid, lv) = Loaders.installProfile(p.loader, p.mc)
                InstallResult(vid, lv, PStatus.INSTALLED)
            }
            Loader.FORGE, Loader.NEOFORGE -> {
                onProgress("Descargando el instalador de ${p.loader.label}", 0.93f)
                val lv = Loaders.downloadInstaller(p.loader, p.mc)
                InstallResult(p.mc, lv, PStatus.INSTALLER_READY)
            }
        }
    }
}

/** Perfiles independientes: cada uno tiene su carpeta de juego, su versión y su RAM. */
object ProfileStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles
    private val _progress = MutableStateFlow<Map<String, Pair<String, Float>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<String, Float>>> = _progress

    private lateinit var prefs: SharedPreferences
    var totalRamMb: Int = 3072
        private set

    val maxRamMb: Int get() = ((totalRamMb * 0.6).toInt() / 256 * 256).coerceAtLeast(1024)
    val recommendedRamMb: Int get() = ((totalRamMb * 0.4).toInt().coerceIn(1024, 4096) / 256 * 256)

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("profiles", Context.MODE_PRIVATE)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        totalRamMb = (mi.totalMem / 1048576L).toInt()
        _profiles.value = load()
    }

    fun create(name: String, mc: String, loader: Loader): String {
        val id = UUID.randomUUID().toString().take(8)
        val p = Profile(
            id = id,
            name = name.ifBlank { "${loader.label} $mc" },
            mc = mc,
            loader = loader,
            ramMb = recommendedRamMb
        )
        _profiles.update { listOf(p) + it }
        save()
        install(id)
        return id
    }

    fun install(id: String) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            val p = _profiles.value.firstOrNull { it.id == id } ?: return@launch
            patch(id) { it.copy(status = PStatus.INSTALLING, error = "") }
            try {
                val res = Installer.run(p) { stage, f -> _progress.update { m -> m + (id to (stage to f)) } }
                patch(id) { it.copy(status = res.status, loaderVersion = res.loaderVersion, versionId = res.versionId, error = "") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                patch(id) { it.copy(status = PStatus.ERROR, error = e.message ?: "Error desconocido") }
            } finally {
                _progress.update { m -> m - id }
            }
        }
    }

    fun setRam(id: String, mb: Int) = patch(id) { it.copy(ramMb = mb) }

    /** Borra el perfil y su carpeta de juego. Librerías y assets se conservan como caché compartida. */
    fun delete(id: String) {
        jobs.remove(id)?.cancel()
        val p = _profiles.value.firstOrNull { it.id == id } ?: return
        GhostPaths.instance(id).deleteRecursively()
        val shared = _profiles.value.any { it.id != id && it.versionId == p.versionId }
        if (p.versionId.isNotEmpty() && p.versionId != p.mc && !shared) {
            java.io.File(GhostPaths.versions, p.versionId).deleteRecursively()
        }
        _profiles.update { l -> l.filterNot { it.id == id } }
        _progress.update { m -> m - id }
        save()
    }

    private fun patch(id: String, f: (Profile) -> Profile) {
        _profiles.update { l -> l.map { if (it.id == id) f(it) else it } }
        save()
    }

    private fun save() {
        val arr = JSONArray()
        _profiles.value.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("mc", it.mc)
                    .put("loader", it.loader.name).put("lv", it.loaderVersion).put("vid", it.versionId)
                    .put("ram", it.ramMb).put("status", it.status.name).put("error", it.error)
            )
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    private fun load(): List<Profile> {
        val s = prefs.getString("list", null) ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                val st = PStatus.valueOf(o.getString("status"))
                Profile(
                    id = o.getString("id"), name = o.getString("name"), mc = o.getString("mc"),
                    loader = Loader.valueOf(o.getString("loader")), loaderVersion = o.getString("lv"),
                    versionId = o.getString("vid"), ramMb = o.getInt("ram"),
                    status = if (st == PStatus.INSTALLING) PStatus.ERROR else st,
                    error = if (st == PStatus.INSTALLING) "La instalación se interrumpió. Vuelve a instalar." else o.getString("error")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
