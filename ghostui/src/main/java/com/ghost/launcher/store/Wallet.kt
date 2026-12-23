package com.ghost.launcher.store

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.auth.SecureStore
import org.json.JSONArray
import org.json.JSONObject

data class Tx(val time: Long, val text: String, val delta: Int)

/**
 * Ghost Coins: moneda gratuita que se gana con misiones y la recompensa diaria.
 * Se guarda cifrada en el Android Keystore. Sin servidor no es infalsificable: si algún día hay backend,
 * el servidor debe validar recompensas y canjes.
 */
object Wallet {
    private lateinit var prefs: SharedPreferences

    var coins by mutableIntStateOf(0)
        private set
    var history by mutableStateOf<List<Tx>>(emptyList())
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("wallet", Context.MODE_PRIVATE)
        val json = prefs.getString("w", null)?.let { SecureStore.decrypt(it) } ?: return
        try {
            val o = JSONObject(json)
            coins = o.getInt("coins").coerceAtLeast(0)
            val a = o.getJSONArray("history")
            history = (0 until a.length()).map {
                val t = a.getJSONObject(it)
                Tx(t.getLong("t"), t.getString("s"), t.getInt("d"))
            }
        } catch (e: Exception) {
            coins = 0
            history = emptyList()
        }
    }

    fun earn(amount: Int, text: String) {
        if (amount <= 0) return
        coins += amount
        add(Tx(System.currentTimeMillis(), text, amount))
    }

    fun spend(amount: Int, text: String): Boolean {
        if (amount <= 0 || coins < amount) return false
        coins -= amount
        add(Tx(System.currentTimeMillis(), text, -amount))
        return true
    }

    private fun add(t: Tx) {
        history = (listOf(t) + history).take(100)
        save()
    }

    private fun save() {
        val a = JSONArray()
        history.forEach { a.put(JSONObject().put("t", it.time).put("s", it.text).put("d", it.delta)) }
        val o = JSONObject().put("coins", coins).put("history", a)
        prefs.edit().putString("w", SecureStore.encrypt(o.toString())).apply()
    }
}
