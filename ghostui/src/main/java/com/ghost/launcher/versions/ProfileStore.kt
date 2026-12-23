package com.ghost.launcher.versions

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Perfiles guardados (versión, cargador, RAM y JVM) y carpeta del juego. */
object ProfileStore {
    private lateinit var prefs: SharedPreferences
    lateinit var gameDir: File
        private set

    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles

    /** Perfil elegido para jugar (se muestra en Inicio). */
    var selectedId by mutableStateOf<String?>(null)
        private set

    /** [engineRoot]: carpeta .minecraft del motor; si es null se usa una carpeta propia de la app. */
    fun init(ctx: Context, engineRoot: File? = null) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("profiles", Context.MODE_PRIVATE)
        gameDir = (engineRoot ?: File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "game")).apply { mkdirs() }
        _profiles.value = load()
        selectedId = prefs.getString("selected", null)
    }

    /** El perfil elegido, o el primero si no hay elección válida. */
    fun pick(list: List<Profile>, id: String? = selectedId): Profile? =
        list.firstOrNull { it.id == id } ?: list.firstOrNull()

    fun get(id: String): Profile? = _profiles.value.firstOrNull { it.id == id }

    fun select(id: String) {
        selectedId = id
        prefs.edit().putString("selected", id).apply()
    }

    /** Carpeta propia del perfil: mods, shaders, resource packs, mundos y opciones. */
    fun instanceDir(id: String): File = File(gameDir, "instances/$id").apply { mkdirs() }

    fun add(p: Profile) {
        instanceDir(p.id)
        _profiles.update { listOf(p) + it }
        if (selectedId == null || get(selectedId!!) == null) select(p.id)
        save()
        com.ghost.launcher.store.Missions.emit("profile_created")
    }

    fun duplicate(id: String): Profile? {
        val src = get(id) ?: return null
        val copy = src.copy(id = UUID.randomUUID().toString(), name = src.name + " (copia)")
        try {
            val from = File(gameDir, "instances/${src.id}")
            if (from.exists()) from.copyRecursively(File(gameDir, "instances/${copy.id}"), true)
        } catch (_: Exception) {
        }
        add(copy)
        return copy
    }

    fun exportJson(p: Profile): String = JSONObject()
        .put("ghostProfile", 1).put("name", p.name).put("mc", p.mcVersion)
        .put("loader", p.loader.name).put("loaderVersion", p.loaderVersion ?: "")
        .put("ram", p.ramMb).put("jvm", p.jvmArgs).toString(2)

    /** Crea un perfil (sin instalar) a partir de un archivo exportado. */
    fun importJson(text: String): Profile {
        val o = JSONObject(text)
        if (o.optInt("ghostProfile", 0) != 1) throw IllegalArgumentException("No es un perfil de Ghost Launcher")
        val p = Profile(
            id = UUID.randomUUID().toString(),
            name = o.getString("name"),
            mcVersion = o.getString("mc"),
            loader = Loader.valueOf(o.getString("loader")),
            loaderVersion = o.optString("loaderVersion").ifEmpty { null },
            ramMb = o.optInt("ram", 2048).coerceIn(1024, 16384),
            jvmArgs = o.optString("jvm", DEFAULT_JVM)
        )
        add(p)
        return p
    }

    fun update(id: String, f: (Profile) -> Profile) {
        _profiles.update { l -> l.map { if (it.id == id) f(it) else it } }
        save()
    }

    fun setState(id: String, state: ProfileState, error: String?) =
        update(id) { it.copy(state = state, error = error) }

    /** Quita el perfil. Los archivos del juego se conservan porque otros perfiles pueden usarlos. */
    fun remove(id: String) {
        _profiles.update { l -> l.filterNot { it.id == id } }
        save()
    }

    private fun save() {
        val arr = JSONArray()
        _profiles.value.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("mc", it.mcVersion)
                    .put("loader", it.loader.name).put("loaderVersion", it.loaderVersion ?: "")
                    .put("ram", it.ramMb).put("jvm", it.jvmArgs)
                    .put("state", it.state.name).put("error", it.error ?: "")
                    .put("launchId", it.launchId)
            )
        }
        prefs.edit().putString("profiles", arr.toString()).apply()
    }

    private fun load(): List<Profile> {
        val s = prefs.getString("profiles", null) ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                val st = ProfileState.valueOf(o.getString("state"))
                Profile(
                    id = o.getString("id"), name = o.getString("name"), mcVersion = o.getString("mc"),
                    loader = Loader.valueOf(o.getString("loader")),
                    loaderVersion = o.getString("loaderVersion").ifEmpty { null },
                    ramMb = o.getInt("ram"), jvmArgs = o.getString("jvm"),
                    // Una instalación interrumpida vuelve a "pendiente" y se puede reintentar
                    state = if (st == ProfileState.INSTALLING) ProfileState.PENDING else st,
                    error = o.getString("error").ifEmpty { null },
                    launchId = o.optString("launchId", o.getString("mc"))
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
