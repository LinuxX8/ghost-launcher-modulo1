package com.ghost.launcher.client

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.modrinth.InstanceContent
import com.ghost.launcher.modrinth.Modrinth
import com.ghost.launcher.store.Missions
import com.ghost.launcher.versions.Loader
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileStore
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class ClientFeature(
    val id: String, val category: String, val title: String, val slug: String,
    val what: String, val androidNote: String? = null
)

data class ClientPack(val id: String, val title: String, val features: List<String>, val note: String)

/**
 * Ghost Client = un conjunto curado de mods reales de Modrinth que se instalan en el perfil elegido.
 * No es un cliente propio ni inyecta código: cada función es un mod con su licencia y su compatibilidad,
 * que se consulta en Modrinth para la versión y el cargador del perfil. Nada de trampas ni ventajas injustas.
 */
object GhostClient {
    private lateinit var prefs: SharedPreferences

    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set

    val features = listOf(
        ClientFeature("sodium", "Rendimiento", "Sodium", "sodium", "Motor de dibujo optimizado para subir los FPS.", "Necesita OpenGL moderno; en muchos renderizadores de Android puede no funcionar."),
        ClientFeature("lithium", "Rendimiento", "Lithium", "lithium", "Optimiza la lógica del juego (físicas, IA, ticks) sin cambiar la jugabilidad."),
        ClientFeature("ferritecore", "Rendimiento", "FerriteCore", "ferrite-core", "Reduce el uso de memoria RAM."),
        ClientFeature("entityculling", "Rendimiento", "Entity Culling", "entityculling", "No dibuja entidades que no se ven."),
        ClientFeature("dynamicfps", "Rendimiento", "Dynamic FPS", "dynamic-fps", "Baja los FPS cuando el juego está en segundo plano para ahorrar batería."),
        ClientFeature("appleskin", "HUD y utilidades", "AppleSkin", "appleskin", "Muestra en el HUD el hambre y la saciedad que da cada comida."),
        ClientFeature("minimap", "HUD y utilidades", "Xaero's Minimap", "xaeros-minimap", "Minimapa con coordenadas y marcas propias."),
        ClientFeature("modmenu", "HUD y utilidades", "Mod Menu", "modmenu", "Lista y configura los mods instalados desde el juego."),
        ClientFeature("zoomify", "Cámara", "Zoomify", "zoomify", "Zoom configurable con una tecla."),
        ClientFeature("iris", "Visual", "Iris Shaders", "iris", "Permite usar shaders (necesita Sodium).", "Los shaders son muy pesados y a menudo incompatibles con los renderizadores de Android.")
    )

    val packs = listOf(
        ClientPack("light", "Ligero", listOf("sodium", "lithium", "ferritecore", "entityculling"), "Solo rendimiento."),
        ClientPack("balanced", "Equilibrado", listOf("sodium", "lithium", "ferritecore", "entityculling", "dynamicfps", "appleskin", "modmenu"), "Rendimiento más utilidades básicas."),
        ClientPack("full", "Completo", listOf("sodium", "lithium", "ferritecore", "entityculling", "dynamicfps", "appleskin", "modmenu", "zoomify", "minimap", "iris"), "Todo el catálogo.")
    )

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("ghostclient", Context.MODE_PRIVATE)
        favorites = prefs.getStringSet("fav", emptySet())?.toSet() ?: emptySet()
    }

    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        prefs.edit().putStringSet("fav", favorites).apply()
    }

    fun supportsMods(p: Profile) = p.loader != Loader.VANILLA

    private fun recordFile(p: Profile) = File(ProfileStore.instanceDir(p.id), "ghost-client.json")

    private fun readRecord(p: Profile): JSONObject = try {
        recordFile(p).takeIf { it.exists() }?.let { JSONObject(it.readText()) } ?: JSONObject()
    } catch (e: Exception) {
        JSONObject()
    }

    /** ¿Hay una versión de este mod para la versión de Minecraft y el cargador del perfil? */
    suspend fun compatible(p: Profile, f: ClientFeature): Boolean =
        Modrinth.versions(f.slug, p.mcVersion, InstanceContent.loadersFor(p)).isNotEmpty()

    fun isInstalled(p: Profile, f: ClientFeature): Boolean {
        val pid = readRecord(p).optString(f.id).ifEmpty { return false }
        return InstanceContent.list(p, "mod").any { it.projectId == pid }
    }

    /** Instala la función con sus dependencias. Devuelve los avisos. */
    suspend fun install(p: Profile, f: ClientFeature, onStatus: (String) -> Unit): List<String> {
        if (!supportsMods(p)) throw IOException("Este perfil es Vanilla: necesita Fabric, Quilt, Forge o NeoForge.")
        val project = Modrinth.projects(listOf(f.slug)).firstOrNull() ?: throw IOException("No se encontró ${f.title} en Modrinth.")
        if (isInstalled(p, f)) return emptyList()
        val notes = InstanceContent.install(p, project, onStatus)
        val rec = readRecord(p)
        rec.put(f.id, project.id)
        recordFile(p).writeText(rec.toString())
        Missions.emit("client_feature")
        return notes
    }

    fun remove(p: Profile, f: ClientFeature) {
        val pid = readRecord(p).optString(f.id).ifEmpty { return }
        InstanceContent.list(p, "mod").firstOrNull { it.projectId == pid }?.let { InstanceContent.remove(p, it) }
        val rec = readRecord(p)
        rec.remove(f.id)
        recordFile(p).writeText(rec.toString())
    }

    /** Quita todas las funciones instaladas con Ghost Client (no toca otros mods). */
    fun removeAll(p: Profile) {
        features.filter { isInstalled(p, it) }.forEach { remove(p, it) }
    }
}
