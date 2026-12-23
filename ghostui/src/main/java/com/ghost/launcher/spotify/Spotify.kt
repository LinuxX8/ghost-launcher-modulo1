package com.ghost.launcher.spotify

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.auth.SecureStore
import com.ghost.launcher.core.GLog
import com.ghost.launcher.versions.Net
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

data class NowPlaying(
    val title: String, val artist: String, val cover: String?,
    val progressMs: Long, val durationMs: Long, val playing: Boolean, val fetchedAt: Long
)

/**
 * Spotify con la API oficial (OAuth con PKCE: no hay contraseñas ni secretos en la app).
 * Mostrar la canción actual y los controles dependen de los permisos y del tipo de cuenta:
 * los controles de reproducción solo funcionan con Spotify Premium, según las reglas de Spotify.
 */
object Spotify {
    const val REDIRECT = "ghostlauncher://spotify"
    private const val SCOPE = "user-read-currently-playing user-read-playback-state user-modify-playback-state"
    private lateinit var prefs: SharedPreferences

    var clientId by mutableStateOf("")
        private set
    var connected by mutableStateOf(false)
        private set
    var now by mutableStateOf<NowPlaying?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var access = ""
    private var refreshToken = ""
    private var expiry = 0L

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("spotify", Context.MODE_PRIVATE)
        clientId = prefs.getString("cid", "") ?: ""
        val json = prefs.getString("tok", null)?.let { SecureStore.decrypt(it) }
        if (json != null) {
            try {
                val o = JSONObject(json)
                access = o.getString("a"); refreshToken = o.getString("r"); expiry = o.getLong("e")
                connected = refreshToken.isNotEmpty()
            } catch (e: Exception) {
                connected = false
            }
        }
    }

    fun updateClientId(id: String) {
        clientId = id.trim()
        prefs.edit().putString("cid", clientId).apply()
    }

    private fun saveTokens() {
        val o = JSONObject().put("a", access).put("r", refreshToken).put("e", expiry)
        prefs.edit().putString("tok", SecureStore.encrypt(o.toString())).apply()
        connected = refreshToken.isNotEmpty()
    }

    /** Dirección de autorización (se abre en el navegador). Guarda el verificador PKCE. */
    fun authUrl(): String {
        val bytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        prefs.edit().putString("verifier", verifier).apply()
        return "https://accounts.spotify.com/authorize?response_type=code&client_id=${Uri.encode(clientId)}" +
            "&scope=${Uri.encode(SCOPE)}&redirect_uri=${Uri.encode(REDIRECT)}" +
            "&code_challenge_method=S256&code_challenge=$challenge"
    }

    /** Termina el inicio de sesión con el código que devuelve Spotify. */
    suspend fun handleRedirect(uri: Uri) {
        val err = uri.getQueryParameter("error")
        if (err != null) { message = "Spotify canceló el acceso ($err)."; return }
        val code = uri.getQueryParameter("code") ?: return
        val verifier = prefs.getString("verifier", null) ?: run { message = "Falta el verificador; inténtalo de nuevo."; return }
        val r = Net.postForm(
            "https://accounts.spotify.com/api/token",
            mapOf("grant_type" to "authorization_code", "code" to code, "redirect_uri" to REDIRECT, "client_id" to clientId, "code_verifier" to verifier)
        )
        if (r.code != 200) { message = "Spotify rechazó el código (${r.code})."; return }
        val o = JSONObject(r.body)
        access = o.getString("access_token")
        refreshToken = o.optString("refresh_token")
        expiry = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000
        saveTokens()
        message = null
        GLog.i("Spotify", "Cuenta conectada")
    }

    private suspend fun token(): String {
        if (System.currentTimeMillis() < expiry - 30_000 && access.isNotEmpty()) return access
        val r = Net.postForm(
            "https://accounts.spotify.com/api/token",
            mapOf("grant_type" to "refresh_token", "refresh_token" to refreshToken, "client_id" to clientId)
        )
        if (r.code != 200) { disconnect(); throw IOException("La sesión de Spotify caducó; vuelve a conectar.") }
        val o = JSONObject(r.body)
        access = o.getString("access_token")
        o.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { refreshToken = it }
        expiry = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000
        saveTokens()
        return access
    }

    /** Lee la canción actual. Spotify responde 204 si no hay nada sonando. */
    suspend fun refreshNow() {
        if (!connected) return
        try {
            val r = Net.get("https://api.spotify.com/v1/me/player/currently-playing?additional_types=episode", mapOf("Authorization" to "Bearer ${token()}"))
            when (r.code) {
                200 -> {
                    val o = JSONObject(r.body)
                    val item = o.optJSONObject("item")
                    if (item == null) { now = null; return }
                    val artists = item.optJSONArray("artists")
                    val artist = if (artists != null && artists.length() > 0)
                        (0 until artists.length()).joinToString(", ") { artists.getJSONObject(it).optString("name") }
                    else item.optJSONObject("show")?.optString("name") ?: ""
                    val imgs = (item.optJSONObject("album") ?: item.optJSONObject("show"))?.optJSONArray("images")
                    now = NowPlaying(
                        item.optString("name"), artist, imgs?.takeIf { it.length() > 0 }?.getJSONObject(0)?.optString("url"),
                        o.optLong("progress_ms"), item.optLong("duration_ms"), o.optBoolean("is_playing"), System.currentTimeMillis()
                    )
                    message = null
                }
                204 -> now = null
                else -> message = "Spotify respondió ${r.code}."
            }
        } catch (e: IOException) {
            message = e.message
        }
    }

    /** action: play, pause, next, previous. Requiere Spotify Premium. */
    suspend fun control(action: String) {
        try {
            val (method, path) = when (action) {
                "play" -> "PUT" to "play"
                "pause" -> "PUT" to "pause"
                "next" -> "POST" to "next"
                else -> "POST" to "previous"
            }
            val r = Net.send(method, "https://api.spotify.com/v1/me/player/$path", mapOf("Authorization" to "Bearer ${token()}"))
            when (r.code) {
                in 200..299 -> message = null
                403 -> message = "Los controles de reproducción requieren Spotify Premium."
                404 -> message = "No hay un dispositivo de Spotify activo. Abre Spotify y reproduce algo."
                else -> message = "Spotify respondió ${r.code}."
            }
            refreshNow()
        } catch (e: IOException) {
            message = e.message
        }
    }

    fun disconnect() {
        access = ""; refreshToken = ""; expiry = 0L
        prefs.edit().remove("tok").apply()
        connected = false
        now = null
    }
}
