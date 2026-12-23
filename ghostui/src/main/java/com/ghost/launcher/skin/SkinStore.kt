package com.ghost.launcher.skin

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.auth.Account
import com.ghost.launcher.core.GLog
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.versions.Net
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class SkinKind { BUILTIN, CUSTOM, ACCOUNT }

data class SkinEntry(val id: String, val name: String, val kind: SkinKind, val slim: Boolean, val premium: Boolean)

/**
 * Biblioteca de skins: las incluidas (gratis y Premium), las propias importadas desde el
 * dispositivo (siempre gratis) y la skin de la cuenta Microsoft activa.
 */
object SkinStore {
    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var dir: File
    private val cache = HashMap<String, Bitmap>()

    private val builtin = listOf(
        SkinEntry("ghost", "Ghost", SkinKind.BUILTIN, false, false),
        SkinEntry("ghost_blue", "Ghost Azul", SkinKind.BUILTIN, true, false),
        SkinEntry("shadow", "Sombra", SkinKind.BUILTIN, false, false),
        SkinEntry("neon", "Neón", SkinKind.BUILTIN, true, false),
        SkinEntry("aurora", "Aurora", SkinKind.BUILTIN, false, true),
        SkinEntry("royal", "Real", SkinKind.BUILTIN, true, true),
        SkinEntry("spectre", "Espectro", SkinKind.BUILTIN, false, true)
    )

    var custom by mutableStateOf<List<SkinEntry>>(emptyList())
        private set
    var accountSkin by mutableStateOf<SkinEntry?>(null)
        private set
    var currentId by mutableStateOf("ghost")
        private set
    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Cambia cada vez que se modifica una skin, para que la interfaz vuelva a pintarla. */
    var revision by mutableStateOf(0)
        private set

    val all: List<SkinEntry> get() = listOfNotNull(accountSkin) + custom + builtin

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        app = ctx.applicationContext
        prefs = ctx.getSharedPreferences("skins", Context.MODE_PRIVATE)
        dir = File(ctx.filesDir, "skins").apply { mkdirs() }
        custom = try {
            val a = JSONArray(prefs.getString("custom", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                SkinEntry(o.getString("id"), o.getString("name"), SkinKind.CUSTOM, o.optBoolean("slim"), false)
            }.filter { File(dir, it.id + ".png").exists() }
        } catch (e: Exception) {
            emptyList()
        }
        favorites = prefs.getStringSet("fav", emptySet())?.toSet() ?: emptySet()
        currentId = prefs.getString("current", "ghost") ?: "ghost"
        val acc = File(dir, "account.png")
        if (acc.exists()) accountSkin = SkinEntry("account", "Mi skin de Microsoft", SkinKind.ACCOUNT, prefs.getBoolean("accSlim", false), false)
        if (entry(currentId) == null) currentId = "ghost"
    }

    fun entry(id: String): SkinEntry? = all.firstOrNull { it.id == id }
    fun current(): SkinEntry = entry(currentId) ?: builtin[0]

    fun isSlim(e: SkinEntry): Boolean = prefs.getBoolean("slim_" + e.id, e.slim)

    fun setSlim(e: SkinEntry, slim: Boolean) {
        prefs.edit().putBoolean("slim_" + e.id, slim).apply()
        revision++
    }

    fun canUse(e: SkinEntry) = !e.premium || Premium.owns("skin:${e.id}")

    fun select(e: SkinEntry): Boolean {
        if (!canUse(e)) return false
        currentId = e.id
        prefs.edit().putString("current", e.id).apply()
        return true
    }

    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        prefs.edit().putStringSet("fav", favorites).apply()
    }

    fun bitmap(e: SkinEntry): Bitmap {
        val key = e.id + "#" + revision
        cache[key]?.let { return it }
        val opts = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = try {
            when (e.kind) {
                SkinKind.BUILTIN -> app.assets.open("skins/${e.id}.png").use { BitmapFactory.decodeStream(it, null, opts) }
                SkinKind.CUSTOM -> BitmapFactory.decodeFile(File(dir, e.id + ".png").path, opts)
                SkinKind.ACCOUNT -> BitmapFactory.decodeFile(File(dir, "account.png").path, opts)
            }
        } catch (ex: Exception) {
            null
        } ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        cache.keys.filter { it.startsWith(e.id + "#") }.forEach { cache.remove(it) }
        cache[key] = bmp
        return bmp
    }

    fun pngBytes(e: SkinEntry): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        bitmap(e).compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    /** Importa un PNG de 64x64 (o 64x32 antiguo) elegido por el usuario. */
    fun importPng(uri: Uri, name: String, slim: Boolean): Result<SkinEntry> = try {
        val bmp = app.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
        } ?: throw IllegalArgumentException("No se pudo leer el archivo")
        if (bmp.width != 64 || (bmp.height != 64 && bmp.height != 32)) {
            throw IllegalArgumentException("La skin debe ser un PNG de 64×64 (o 64×32). Este mide ${bmp.width}×${bmp.height}.")
        }
        val id = UUID.randomUUID().toString().take(8)
        File(dir, "$id.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val e = SkinEntry(id, name.ifBlank { "Mi skin" }, SkinKind.CUSTOM, slim, false)
        custom = listOf(e) + custom
        saveCustom()
        GLog.i("Skins", "Skin importada: ${e.name}")
        com.ghost.launcher.store.Missions.emit("skin_imported")
        Result.success(e)
    } catch (ex: Exception) {
        Result.failure(ex)
    }

    fun delete(e: SkinEntry) {
        if (e.kind != SkinKind.CUSTOM) return
        File(dir, e.id + ".png").delete()
        custom = custom.filterNot { it.id == e.id }
        favorites = favorites - e.id
        if (currentId == e.id) currentId = "ghost"
        saveCustom()
        prefs.edit().putStringSet("fav", favorites).putString("current", currentId).apply()
    }

    private fun saveCustom() {
        val a = JSONArray()
        custom.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("slim", it.slim)) }
        prefs.edit().putString("custom", a.toString()).apply()
    }

    /** Descarga la skin de la cuenta Microsoft activa (o la quita si no hay sesión). */
    suspend fun syncAccount(a: Account?) {
        val f = File(dir, "account.png")
        if (a == null || a.local || a.skinUrl == null) {
            f.delete()
            accountSkin = null
            if (currentId == "account") currentId = "ghost"
            return
        }
        try {
            f.delete()
            Net.download(a.skinUrl, f)
            prefs.edit().putBoolean("accSlim", a.skinSlim).apply()
            accountSkin = SkinEntry("account", "Mi skin de Microsoft", SkinKind.ACCOUNT, a.skinSlim, false)
            revision++
        } catch (e: Exception) {
            GLog.w("Skins", "No se pudo descargar la skin de la cuenta: ${e.message}")
        }
    }
}
