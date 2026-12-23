package com.ghost.launcher.premium

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class Cosmetic(val id: String, val name: String, val premium: Boolean)

/**
 * Ghost Premium: solo apariencia (temas, marcos, insignias, efectos de fondo).
 * Nada esencial de Minecraft ni las skins propias dependen de Premium.
 * La activación por pago todavía no existe: hace falta Google Play Billing o un servidor de licencias.
 */
object Premium {
    private lateinit var prefs: SharedPreferences

    var active by mutableStateOf(false)
        private set
    var frame by mutableStateOf("none")
        private set
    var badge by mutableStateOf("none")
        private set
    var bgEffect by mutableStateOf("none")
        private set

    val frames = listOf(
        Cosmetic("none", "Sin marco", false), Cosmetic("neon", "Neón", true),
        Cosmetic("aurora", "Aurora", true), Cosmetic("gold", "Dorado", true)
    )
    val badges = listOf(
        Cosmetic("none", "Sin insignia", false), Cosmetic("ghost", "👻 Fantasma", true),
        Cosmetic("star", "⭐ Estrella", true), Cosmetic("crown", "👑 Corona", true), Cosmetic("bolt", "⚡ Rayo", true)
    )
    val bgEffects = listOf(
        Cosmetic("none", "Ninguno", false), Cosmetic("particles", "Partículas", true),
        Cosmetic("aurora", "Aurora animada", true)
    )

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("premium", Context.MODE_PRIVATE)
        active = prefs.getBoolean("active", false)
        frame = prefs.getString("frame", "none") ?: "none"
        badge = prefs.getString("badge", "none") ?: "none"
        bgEffect = prefs.getString("bg", "none") ?: "none"
    }

    fun canUse(c: Cosmetic) = !c.premium || active

    /** Valores que realmente se aplican: sin Premium activo, todo vuelve a "none". */
    val effectiveFrame: String get() = if (active) frame else "none"
    val effectiveBg: String get() = if (active) bgEffect else "none"
    val badgeText: String? get() = if (active) badges.firstOrNull { it.id == badge && it.id != "none" }?.name else null

    fun updateActive(v: Boolean) { active = v; prefs.edit().putBoolean("active", v).apply() }
    fun chooseFrame(c: Cosmetic) { if (canUse(c)) { frame = c.id; prefs.edit().putString("frame", c.id).apply() } }
    fun chooseBadge(c: Cosmetic) { if (canUse(c)) { badge = c.id; prefs.edit().putString("badge", c.id).apply() } }
    fun chooseBg(c: Cosmetic) { if (canUse(c)) { bgEffect = c.id; prefs.edit().putString("bg", c.id).apply() } }
}
