package com.ghost.launcher.servers

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.store.Missions
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Server(
    val id: String, val name: String, val host: String, val port: Int,
    val favorite: Boolean = false, val lastUsed: Long = 0L
) {
    /** Dirección tal como la escribe Minecraft. */
    val address: String get() = if (port == 25565) host else "$host:$port"
}

/** Lista de servidores guardada por el usuario. No se inventa ningún servidor. */
object ServerStore {
    private lateinit var prefs: SharedPreferences

    var servers by mutableStateOf<List<Server>>(emptyList())
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("servers", Context.MODE_PRIVATE)
        servers = try {
            val a = JSONArray(prefs.getString("list", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Server(o.getString("id"), o.getString("name"), o.getString("host"), o.getInt("port"), o.optBoolean("fav"), o.optLong("used"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Separa "host" o "host:puerto". Devuelve null si no es una dirección válida. */
    fun parseAddress(text: String): Pair<String, Int>? {
        val t = text.trim()
        if (t.isEmpty() || t.contains(' ') || t.length > 253) return null
        val idx = t.lastIndexOf(':')
        val host: String
        var port = 25565
        if (idx > 0 && !t.endsWith("]") && t.count { it == ':' } == 1) {
            host = t.substring(0, idx)
            port = t.substring(idx + 1).toIntOrNull() ?: return null
        } else host = t
        if (port !in 1..65535 || !Regex("^[A-Za-z0-9.-]+$").matches(host)) return null
        return host to port
    }

    /** Devuelve un mensaje de error o null si se guardó. */
    fun add(name: String, address: String): String? {
        val (host, port) = parseAddress(address) ?: return "Dirección no válida. Usa nombre.com o nombre.com:25565."
        if (name.isBlank()) return "Escribe un nombre."
        servers = listOf(Server(UUID.randomUUID().toString(), name.trim(), host, port)) + servers
        save()
        RecentActivity.add("Servidor añadido: ${name.trim()}")
        Missions.emit("server_added")
        return null
    }

    fun update(id: String, name: String, address: String): String? {
        val (host, port) = parseAddress(address) ?: return "Dirección no válida."
        if (name.isBlank()) return "Escribe un nombre."
        servers = servers.map { if (it.id == id) it.copy(name = name.trim(), host = host, port = port) else it }
        save()
        return null
    }

    fun remove(id: String) {
        servers = servers.filterNot { it.id == id }
        save()
    }

    fun toggleFavorite(id: String) {
        servers = servers.map { if (it.id == id) it.copy(favorite = !it.favorite) else it }
        save()
    }

    fun markUsed(id: String) {
        servers = servers.map { if (it.id == id) it.copy(lastUsed = System.currentTimeMillis()) else it }
        save()
    }

    private fun save() {
        val a = JSONArray()
        servers.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("host", it.host).put("port", it.port).put("fav", it.favorite).put("used", it.lastUsed))
        }
        prefs.edit().putString("list", a.toString()).apply()
    }
}
