package com.ghost.launcher.auth

import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.Settings
import com.ghost.launcher.versions.Net
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Inicio de sesión oficial de Microsoft con "código de dispositivo":
 * el usuario abre microsoft.com/link, escribe el código y aprueba. Después se encadena
 * Xbox Live → XSTS → Minecraft Services, igual que el launcher oficial.
 * Requiere un Client ID de una app registrada en Azure (ver README).
 */
object MsAuth {
    private const val DEVICE = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
    private const val TOKEN = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
    private const val SCOPE = "XboxLive.signin offline_access"

    data class DeviceCode(val userCode: String, val verificationUri: String, val deviceCode: String, val interval: Int, val expiresIn: Int)
    data class MsTokens(val access: String, val refresh: String)

    private fun clientId(): String {
        val id = Settings.msClientId
        if (id.isBlank()) throw IOException("Falta el Client ID de Azure. Escríbelo en la pantalla de inicio de sesión o en Ajustes.")
        return id
    }

    suspend fun startDeviceCode(): DeviceCode {
        val r = Net.postForm(DEVICE, mapOf("client_id" to clientId(), "scope" to SCOPE))
        if (r.code != 200) throw IOException("Microsoft rechazó la solicitud (${r.code}): ${errorText(r.body)}")
        val o = JSONObject(r.body)
        return DeviceCode(
            o.getString("user_code"), o.getString("verification_uri"), o.getString("device_code"),
            o.optInt("interval", 5), o.optInt("expires_in", 900)
        )
    }

    /** Espera a que el usuario apruebe el código. */
    suspend fun pollForToken(dc: DeviceCode): MsTokens {
        var interval = dc.interval
        val deadline = System.currentTimeMillis() + dc.expiresIn * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val r = Net.postForm(
                TOKEN,
                mapOf(
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id" to clientId(), "device_code" to dc.deviceCode
                )
            )
            if (r.code == 200) {
                val o = JSONObject(r.body)
                return MsTokens(o.getString("access_token"), o.optString("refresh_token"))
            }
            when (JSONObject(r.body).optString("error")) {
                "authorization_pending" -> {}
                "slow_down" -> interval += 5
                "authorization_declined" -> throw IOException("Cancelaste el inicio de sesión.")
                "expired_token" -> throw IOException("El código expiró. Inténtalo de nuevo.")
                else -> throw IOException("Error de Microsoft: ${errorText(r.body)}")
            }
        }
        throw IOException("El código expiró. Inténtalo de nuevo.")
    }

    suspend fun refresh(refreshToken: String): MsTokens {
        val r = Net.postForm(
            TOKEN,
            mapOf("grant_type" to "refresh_token", "client_id" to clientId(), "refresh_token" to refreshToken, "scope" to SCOPE)
        )
        if (r.code != 200) throw IOException("La sesión caducó; vuelve a iniciar sesión (${errorText(r.body)})")
        val o = JSONObject(r.body)
        return MsTokens(o.getString("access_token"), o.optString("refresh_token", refreshToken))
    }

    /** Xbox Live → XSTS → Minecraft → perfil. */
    suspend fun completeLogin(ms: MsTokens): Account {
        val json = mapOf("Content-Type" to "application/json", "Accept" to "application/json")

        val xblBody = JSONObject()
            .put("Properties", JSONObject().put("AuthMethod", "RPS").put("SiteName", "user.auth.xboxlive.com").put("RpsTicket", "d=" + ms.access))
            .put("RelyingParty", "http://auth.xboxlive.com").put("TokenType", "JWT")
        val xbl = Net.postJson("https://user.auth.xboxlive.com/user/authenticate", xblBody.toString(), json)
        if (xbl.code != 200) throw IOException("Error de Xbox Live (${xbl.code})")
        val xblO = JSONObject(xbl.body)
        val xblToken = xblO.getString("Token")
        val uhs = xblO.getJSONObject("DisplayClaims").getJSONArray("xui").getJSONObject(0).getString("uhs")

        val xstsBody = JSONObject()
            .put("Properties", JSONObject().put("SandboxId", "RETAIL").put("UserTokens", JSONArray().put(xblToken)))
            .put("RelyingParty", "rp://api.minecraftservices.com/").put("TokenType", "JWT")
        val xsts = Net.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsBody.toString(), json)
        if (xsts.code != 200) throw IOException(xstsError(xsts.body))
        val xstsToken = JSONObject(xsts.body).getString("Token")

        val mcBody = JSONObject().put("identityToken", "XBL3.0 x=$uhs;$xstsToken")
        val mc = Net.postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mcBody.toString(), json)
        if (mc.code != 200) {
            if (mc.code == 403) {
                throw IOException(
                    "Mojang no aceptó esta app (403). Las apps nuevas de Azure deben pedir autorización en https://aka.ms/AppRegInfo antes de poder iniciar sesión en Minecraft."
                )
            }
            throw IOException("Error de Minecraft Services (${mc.code})")
        }
        val mcO = JSONObject(mc.body)
        val token = mcO.getString("access_token")
        val expiry = System.currentTimeMillis() + mcO.optLong("expires_in", 86400L) * 1000L

        val prof = Net.get("https://api.minecraftservices.com/minecraft/profile", mapOf("Authorization" to "Bearer $token"))
        if (prof.code == 404) throw IOException("Esta cuenta de Microsoft no tiene Minecraft Java Edition.")
        if (prof.code != 200) throw IOException("No se pudo leer el perfil (${prof.code})")
        val p = JSONObject(prof.body)
        var skinUrl: String? = null
        var slim = false
        val skins = p.optJSONArray("skins")
        if (skins != null) {
            for (i in 0 until skins.length()) {
                val s = skins.getJSONObject(i)
                if (s.optString("state") == "ACTIVE") {
                    skinUrl = s.optString("url").ifEmpty { null }
                    slim = s.optString("variant").equals("SLIM", ignoreCase = true)
                }
            }
        }
        GLog.i("Auth", "Sesión iniciada: ${p.getString("name")}")
        return Account(p.getString("id"), p.getString("name"), token, expiry, ms.refresh, skinUrl, slim)
    }

    /** Devuelve la cuenta con el token de Minecraft vigente, renovándolo si hace falta. */
    suspend fun ensureFresh(a: Account): Account {
        if (a.local) return a
        if (a.mcExpiry > System.currentTimeMillis() + 120_000L) return a
        val acc = completeLogin(refresh(a.refreshToken))
        AccountStore.upsert(acc)
        return acc
    }

    /** Sube la skin a la cuenta de Minecraft. */
    suspend fun uploadSkin(a: Account, png: ByteArray, slim: Boolean) {
        val fresh = ensureFresh(a)
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("variant", if (slim) "slim" else "classic")
            .addFormDataPart("file", "skin.png", png.toRequestBody("image/png".toMediaType()))
            .build()
        val r = Net.post(
            "https://api.minecraftservices.com/minecraft/profile/skins", body,
            mapOf("Authorization" to "Bearer ${fresh.mcToken}")
        )
        if (r.code !in 200..299) throw IOException("Mojang rechazó la skin (${r.code}): ${errorText(r.body)}")
    }

    private fun errorText(body: String): String = try {
        val o = JSONObject(body)
        o.optString("error_description").ifEmpty { o.optString("error").ifEmpty { o.optString("errorMessage") } }.take(200)
    } catch (e: Exception) {
        body.take(120)
    }

    private fun xstsError(body: String): String = try {
        when (JSONObject(body).optLong("XErr")) {
            2148916233L -> "Esta cuenta de Microsoft no tiene perfil de Xbox. Crea uno en xbox.com e inténtalo de nuevo."
            2148916235L -> "Xbox Live no está disponible en tu país."
            2148916238L -> "Cuenta de menor de edad: debe añadirse a una familia de Microsoft para jugar."
            else -> "Error de XSTS"
        }
    } catch (e: Exception) {
        "Error de XSTS"
    }
}
