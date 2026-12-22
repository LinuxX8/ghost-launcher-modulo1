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
    val skinSlim: Boolean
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
                        o.getString("rt"), o.optString("skin").ifEmpty { null }, o.optBoolean("slim")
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
                    .put("rt", it.refreshToken).put("skin", it.skinUrl ?: "").put("slim", it.skinSlim)
            )
        }
        prefs.edit().putString("data", SecureStore.encrypt(a.toString())).putString("active", activeUuid).apply()
    }

    /** UUID de jugador sin conexión, el mismo que calcula Minecraft para un nombre. */
    fun offlineUuid(name: String): String =
        UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8)).toString()
}
