package com.ghost.launcher.versions

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Perfiles guardados (versión, cargador, RAM y JVM) y carpeta del juego. */
object ProfileStore {
    private lateinit var prefs: SharedPreferences
    lateinit var gameDir: File
        private set

    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("profiles", Context.MODE_PRIVATE)
        gameDir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "game").apply { mkdirs() }
        _profiles.value = load()
    }

    fun add(p: Profile) {
        _profiles.update { listOf(p) + it }
        save()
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
