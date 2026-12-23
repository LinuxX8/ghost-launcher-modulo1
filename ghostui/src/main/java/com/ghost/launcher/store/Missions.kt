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
import java.util.Calendar

enum class Period(val label: String) { DAILY("Diarias"), WEEKLY("Semanales"), ACHIEVEMENT("Logros") }

data class Mission(
    val id: String, val title: String, val desc: String,
    val event: String, val target: Int, val reward: Int, val period: Period
)

/**
 * Misiones, logros y recompensa diaria. El progreso sale de acciones reales dentro del launcher
 * (Missions.emit). Cada misión se reclama una sola vez por periodo, para que no sirva repetir acciones en bucle.
 */
object Missions {
    private lateinit var prefs: SharedPreferences

    val all = listOf(
        Mission("d_open", "Abre Ghost", "Entra al launcher hoy.", "app_open", 1, 10, Period.DAILY),
        Mission("d_theme", "Personaliza", "Cambia el tema de la interfaz.", "theme_changed", 1, 15, Period.DAILY),
        Mission("d_search", "Explora Modrinth", "Haz 3 búsquedas en Modrinth.", "modrinth_search", 3, 10, Period.DAILY),
        Mission("w_mod", "Instala un mod", "Instala un mod compatible en un perfil.", "mod_installed", 1, 40, Period.WEEKLY),
        Mission("w_server", "Añade un servidor", "Guarda un servidor en Multijugador.", "server_added", 1, 30, Period.WEEKLY),
        Mission("w_profile", "Crea un perfil", "Crea un perfil de juego.", "profile_created", 1, 30, Period.WEEKLY),
        Mission("a_profile", "Primer perfil", "Crea tu primer perfil.", "profile_created", 1, 50, Period.ACHIEVEMENT),
        Mission("a_version", "Primera instalación", "Termina de instalar una versión de Minecraft.", "version_installed", 1, 60, Period.ACHIEVEMENT),
        Mission("a_skin", "Mi propia skin", "Importa una skin PNG.", "skin_imported", 1, 30, Period.ACHIEVEMENT),
        Mission("a_ms", "Cuenta oficial", "Inicia sesión con Microsoft.", "ms_login", 1, 50, Period.ACHIEVEMENT),
        Mission("a_play", "A jugar", "Pide al motor iniciar Minecraft.", "play_started", 1, 100, Period.ACHIEVEMENT),
        Mission("a_mods10", "Coleccionista", "Instala 10 mods.", "mod_installed", 10, 150, Period.ACHIEVEMENT),
        Mission("a_client", "Ghost Client", "Instala una función de Ghost Client.", "client_feature", 1, 50, Period.ACHIEVEMENT),
        Mission("a_streak7", "Constancia", "Alcanza una racha de 7 días.", "streak7", 1, 120, Period.ACHIEVEMENT)
    )

    private val progress = HashMap<String, Int>()
    private val claimed = HashSet<String>()
    var revision by mutableIntStateOf(0)
        private set
    var streak by mutableIntStateOf(0)
        private set
    private var lastDaily by mutableStateOf("")

    private fun dayKey(): String {
        val c = Calendar.getInstance()
        return "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun yesterdayKey(): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -1)
        return "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun periodKey(p: Period): String {
        val c = Calendar.getInstance()
        return when (p) {
            Period.DAILY -> dayKey()
            Period.WEEKLY -> "${c.get(Calendar.YEAR)}-w${c.get(Calendar.WEEK_OF_YEAR)}"
            Period.ACHIEVEMENT -> "all"
        }
    }

    private fun key(m: Mission) = "${m.id}|${periodKey(m.period)}"

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("missions", Context.MODE_PRIVATE)
        val json = prefs.getString("m", null)?.let { SecureStore.decrypt(it) } ?: return
        try {
            val o = JSONObject(json)
            val p = o.getJSONObject("progress")
            p.keys().forEach { progress[it] = p.getInt(it) }
            val c = o.getJSONArray("claimed")
            for (i in 0 until c.length()) claimed += c.getString(i)
            streak = o.optInt("streak")
            lastDaily = o.optString("lastDaily")
        } catch (e: Exception) {
            progress.clear(); claimed.clear()
        }
    }

    private fun save() {
        val p = JSONObject()
        progress.forEach { (k, v) -> p.put(k, v) }
        val c = JSONArray()
        claimed.forEach { c.put(it) }
        val o = JSONObject().put("progress", p).put("claimed", c).put("streak", streak).put("lastDaily", lastDaily)
        prefs.edit().putString("m", SecureStore.encrypt(o.toString())).apply()
        revision++
    }

    /** Registra una acción real del launcher. */
    fun emit(event: String, amount: Int = 1) {
        if (!::prefs.isInitialized) return
        var changed = false
        for (m in all.filter { it.event == event }) {
            val k = key(m)
            if (k in claimed) continue
            progress[k] = (progress[k] ?: 0) + amount
            changed = true
        }
        if (changed) save()
    }

    fun progressOf(m: Mission): Int = minOf(progress[key(m)] ?: 0, m.target)
    fun isClaimed(m: Mission) = key(m) in claimed
    fun canClaim(m: Mission) = !isClaimed(m) && progressOf(m) >= m.target

    fun claim(m: Mission): Boolean {
        if (!canClaim(m)) return false
        claimed += key(m)
        Wallet.earn(m.reward, "Misión: ${m.title}")
        save()
        return true
    }

    fun canClaimDaily() = lastDaily != dayKey()

    /** Recompensa diaria con racha: 20 monedas + 5 por día seguido, hasta 60. */
    fun claimDaily(): Int {
        if (!canClaimDaily()) return 0
        streak = if (lastDaily == yesterdayKey()) streak + 1 else 1
        lastDaily = dayKey()
        val reward = (20 + (streak - 1) * 5).coerceAtMost(60)
        Wallet.earn(reward, "Recompensa diaria (racha de $streak)")
        if (streak >= 7) emit("streak7")
        save()
        return reward
    }
}
