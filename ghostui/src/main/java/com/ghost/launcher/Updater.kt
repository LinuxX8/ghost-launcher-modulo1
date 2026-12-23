package com.ghost.launcher

import com.ghost.launcher.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Consulta la última release de tu repositorio de GitHub. */
object Updater {
    private val http = OkHttpClient()

    suspend fun check(current: String): String = withContext(Dispatchers.IO) {
        val repo = Settings.updateRepo
        if (!repo.contains('/')) {
            return@withContext "Escribe tu repositorio de GitHub (usuario/repositorio) para buscar actualizaciones."
        }
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()
            http.newCall(req).execute().use { r ->
                if (r.code == 404) return@use "Todavía no hay versiones publicadas."
                if (!r.isSuccessful) return@use "No se pudo consultar (HTTP ${r.code})."
                val tag = JSONObject(r.body!!.string()).getString("tag_name").removePrefix("v")
                if (tag == current) "Estás al día (versión $current)."
                else "Hay una versión nueva: $tag (tienes $current). Descárgala en Releases de tu repositorio."
            }
        } catch (e: Exception) {
            "Sin conexión o error: ${e.message}"
        }
    }
}
