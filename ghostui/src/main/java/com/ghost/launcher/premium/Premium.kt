package com.ghost.launcher.premium

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.store.Wallet

/** Cosmético de Ghost UI. [premium] significa "de la tienda": se canjea con Ghost Coins (gratis de ganar). */
data class Cosmetic(val id: String, val name: String, val premium: Boolean)

data class StoreItem(val kind: String, val cosmetic: Cosmetic, val price: Int, val desc: String) {
    val key: String get() = "$kind:${cosmetic.id}"
    val rarity: String get() = when {
        price >= 250 -> "Legendario"
        price >= 180 -> "Épico"
        price >= 100 -> "Raro"
        else -> "Común"
    }
}

/**
 * Cosméticos de Ghost UI: inventario, equipados y favoritos. Todo es gratuito y solo cambia la apariencia
 * del launcher; no son cosméticos oficiales de Minecraft y no se verán en servidores.
 * (El nombre del objeto es histórico.)
 */
object Premium {
    private lateinit var prefs: SharedPreferences

    var owned by mutableStateOf<Set<String>>(emptySet())
        private set
    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set
    var frame by mutableStateOf("none")
        private set
    var badge by mutableStateOf("none")
        private set
    var bgEffect by mutableStateOf("none")
        private set
    var title by mutableStateOf("none")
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
    val titles = listOf(
        Cosmetic("none", "Sin título", false), Cosmetic("explorer", "Explorador", true),
        Cosmetic("miner", "Minero", true), Cosmetic("ghost", "Fantasma", true), Cosmetic("builder", "Constructor", true)
    )
    val themeNames = mapOf("aurora" to "Aurora", "eclipse" to "Eclipse", "sakura" to "Sakura", "goldrush" to "Oro negro")
    val skinNames = mapOf("aurora" to "Aurora", "royal" to "Real", "spectre" to "Espectro")

    /** Catálogo completo de la tienda. */
    val catalog: List<StoreItem> by lazy {
        listOf(
            StoreItem("frame", frames[1], 120, "Aro de luz que gira alrededor de tu avatar."),
            StoreItem("frame", frames[2], 200, "Aro verde-azulado con movimiento de aurora."),
            StoreItem("frame", frames[3], 300, "Aro dorado brillante."),
            StoreItem("badge", badges[1], 60, "Insignia junto a tu nombre."),
            StoreItem("badge", badges[2], 80, "Insignia junto a tu nombre."),
            StoreItem("badge", badges[4], 100, "Insignia junto a tu nombre."),
            StoreItem("badge", badges[3], 250, "Insignia junto a tu nombre."),
            StoreItem("bg", bgEffects[1], 150, "Partículas flotando en el fondo."),
            StoreItem("bg", bgEffects[2], 220, "Bandas de aurora animadas en el fondo."),
            StoreItem("theme", Cosmetic("aurora", "Tema Aurora", true), 200, "Paleta verde esmeralda sobre fondo azul noche."),
            StoreItem("theme", Cosmetic("eclipse", "Tema Eclipse", true), 200, "Paleta magenta sobre fondo violeta oscuro."),
            StoreItem("theme", Cosmetic("sakura", "Tema Sakura", true), 180, "Paleta rosa suave sobre fondo oscuro."),
            StoreItem("theme", Cosmetic("goldrush", "Tema Oro negro", true), 250, "Dorado sobre negro."),
            StoreItem("skin", Cosmetic("aurora", "Skin Aurora", true), 180, "Skin decorativa del launcher."),
            StoreItem("skin", Cosmetic("spectre", "Skin Espectro", true), 220, "Skin decorativa del launcher."),
            StoreItem("skin", Cosmetic("royal", "Skin Real", true), 260, "Skin decorativa del launcher."),
            StoreItem("title", titles[1], 40, "Título bajo tu nombre."),
            StoreItem("title", titles[2], 40, "Título bajo tu nombre."),
            StoreItem("title", titles[4], 60, "Título bajo tu nombre."),
            StoreItem("title", titles[3], 80, "Título bajo tu nombre.")
        )
    }

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("cosmetics", Context.MODE_PRIVATE)
        owned = prefs.getStringSet("owned", emptySet())?.toSet() ?: emptySet()
        favorites = prefs.getStringSet("fav", emptySet())?.toSet() ?: emptySet()
        frame = prefs.getString("frame", "none") ?: "none"
        badge = prefs.getString("badge", "none") ?: "none"
        bgEffect = prefs.getString("bg", "none") ?: "none"
        title = prefs.getString("title", "none") ?: "none"
    }

    fun owns(key: String) = key in owned
    fun isOwned(item: StoreItem) = item.key in owned

    /** Canjea un cosmético con Ghost Coins. Devuelve un mensaje de error o null si se compró. */
    fun buy(item: StoreItem): String? {
        if (isOwned(item)) return "Ya lo tienes."
        if (!Wallet.spend(item.price, "Canje: ${item.cosmetic.name}")) return "No tienes suficientes Ghost Coins."
        owned = owned + item.key
        prefs.edit().putStringSet("owned", owned).apply()
        RecentActivity.add("Canjeado ${item.cosmetic.name}")
        return null
    }

    fun toggleFavorite(item: StoreItem) {
        favorites = if (item.key in favorites) favorites - item.key else favorites + item.key
        prefs.edit().putStringSet("fav", favorites).apply()
    }

    private fun usable(kind: String, id: String) = id == "none" || owns("$kind:$id")

    val effectiveFrame: String get() = if (usable("frame", frame)) frame else "none"
    val effectiveBg: String get() = if (usable("bg", bgEffect)) bgEffect else "none"
    val badgeText: String? get() = badges.firstOrNull { it.id == badge && it.id != "none" && usable("badge", badge) }?.name
    val titleText: String? get() = titles.firstOrNull { it.id == title && it.id != "none" && usable("title", title) }?.name

    fun equip(kind: String, id: String): Boolean {
        if (!usable(kind, id)) return false
        when (kind) {
            "frame" -> { frame = id; prefs.edit().putString("frame", id).apply() }
            "badge" -> { badge = id; prefs.edit().putString("badge", id).apply() }
            "bg" -> { bgEffect = id; prefs.edit().putString("bg", id).apply() }
            "title" -> { title = id; prefs.edit().putString("title", id).apply() }
            else -> return false
        }
        return true
    }

    fun equipped(kind: String): String = when (kind) {
        "frame" -> frame; "badge" -> badge; "bg" -> bgEffect; "title" -> title; else -> "none"
    }
}
