package com.ghost.launcher.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Account(
    val uuid: String,          // UUID sin guiones
    val name: String,
    val mcToken: String,
    val mcExpiry: Long,        // milisegundos
    val refreshToken: String,
    val skinUrl: String?,
    val skinSlim: Boolean,
    /** Perfil local: sin sesión de Microsoft ni token. Solo sirve donde el juego o el servidor admiten modo sin conexión. */
    val local: Boolean = false
) {
    val dashedUuid: String
        get() = if (uuid.length == 32)
            "${uuid.substring(0, 8)}-${uuid.substring(8, 12)}-${uuid.substring(12, 16)}-${uuid.substring(16, 20)}-${uuid.substring(20)}"
        else uuid
}

/** Cuentas Microsoft guardadas (cifradas) y modo invitado. */
object AccountStore {
    private lateinit var prefs: SharedPreferences

    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var activeUuid by mutableStateOf<String?>(null)
        private set
    /** Explorar sin iniciar sesión. */
    var guest by mutableStateOf(false)
    /** El usuario pidió añadir otra cuenta: se muestra la pantalla de inicio de sesión. */
    var adding by mutableStateOf(false)

    val active: Account? get() = accounts.firstOrNull { it.uuid == activeUuid }

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("accounts", Context.MODE_PRIVATE)
        val enc = prefs.getString("data", null)
        val json = enc?.let { SecureStore.decrypt(it) }
        if (json != null) {
            try {
                val a = JSONArray(json)
                accounts = (0 until a.length()).map {
                    val o = a.getJSONObject(it)
                    Account(
                        o.getString("uuid"), o.getString("name"), o.getString("mc"), o.getLong("exp"),
                        o.getString("rt"), o.optString("skin").ifEmpty { null }, o.optBoolean("slim"), o.optBoolean("local")
                    )
                }
            } catch (e: Exception) {
                accounts = emptyList()
            }
        }
        activeUuid = prefs.getString("active", null)
        if (active == null) activeUuid = accounts.firstOrNull()?.uuid
    }

    fun upsert(a: Account) {
        accounts = accounts.filterNot { it.uuid == a.uuid } + a
        activeUuid = a.uuid
        guest = false
        adding = false
        save()
    }

    /** Nombre válido para un perfil local (las mismas reglas que usa Minecraft). */
    fun validLocalName(name: String) = Regex("^[A-Za-z0-9_]{3,16}$").matches(name)

    /** Crea un perfil local. Devuelve un mensaje de error o null si se creó. */
    fun addLocal(name: String): String? {
        val n = name.trim()
        if (!validLocalName(n)) return "El nombre debe tener de 3 a 16 caracteres: letras, números o guion bajo."
        if (accounts.any { it.name.equals(n, ignoreCase = true) }) return "Ya existe un perfil o cuenta con ese nombre."
        val uuid = offlineUuid(n).replace("-", "")
        upsert(Account(uuid, n, "", 0L, "", null, false, local = true))
        return null
    }

    /** El usuario ya leyó las limitaciones de los perfiles locales. */
    var localAck: Boolean
        get() = prefs.getBoolean("localAck", false)
        set(v) { prefs.edit().putBoolean("localAck", v).apply() }

    fun setActive(uuid: String) {
        activeUuid = uuid
        prefs.edit().putString("active", uuid).apply()
    }

    fun remove(uuid: String) {
        accounts = accounts.filterNot { it.uuid == uuid }
        if (activeUuid == uuid) activeUuid = accounts.firstOrNull()?.uuid
        save()
    }

    private fun save() {
        val a = JSONArray()
        accounts.forEach {
            a.put(
                JSONObject().put("uuid", it.uuid).put("name", it.name).put("mc", it.mcToken).put("exp", it.mcExpiry)
                    .put("rt", it.refreshToken).put("skin", it.skinUrl ?: "").put("slim", it.skinSlim).put("local", it.local)
            )
        }
        prefs.edit().putString("data", SecureStore.encrypt(a.toString())).putString("active", activeUuid).apply()
    }

    /** UUID de jugador sin conexión, el mismo que calcula Minecraft para un nombre. */
    fun offlineUuid(name: String): String =
        UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8)).toString()
}
