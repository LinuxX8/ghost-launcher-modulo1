package com.ghost.launcher.versions

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val UA = "GhostLauncher/0.2"

    suspend fun getString(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} en $url")
            r.body?.string() ?: throw IOException("Respuesta vacía de $url")
        }
    }

    fun sha1Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun alreadyOk(dest: File, sha1: String?, size: Long?): Boolean {
        if (!dest.exists() || dest.length() <= 0) return false
        if (size != null) return dest.length() == size
        if (sha1 != null) return sha1Of(dest).equals(sha1, ignoreCase = true)
        return true
    }

    /**
     * Descarga a un .part y lo renombra al terminar. Se salta el archivo si ya existe y coincide
     * (por tamaño o SHA-1). Verifica el SHA-1 si se conoce. Reintenta 3 veces.
     */
    suspend fun download(url: String, dest: File, sha1: String? = null, size: Long? = null): Unit =
        withContext(Dispatchers.IO) {
            if (alreadyOk(dest, sha1, size)) return@withContext
            var last: Exception? = null
            for (attempt in 0 until 3) {
                try {
                    dest.parentFile?.mkdirs()
                    val part = File(dest.path + ".part")
                    val req = Request.Builder().url(url).header("User-Agent", UA).build()
                    http.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) throw IOException("HTTP ${r.code} en $url")
                        val body = r.body ?: throw IOException("Respuesta vacía")
                        body.byteStream().use { input ->
                            part.outputStream().use { out -> input.copyTo(out) }
                        }
                    }
                    if (sha1 != null && !sha1Of(part).equals(sha1, ignoreCase = true)) {
                        part.delete()
                        throw IOException("El SHA-1 de ${dest.name} no coincide")
                    }
                    if (dest.exists()) dest.delete()
                    if (!part.renameTo(dest)) throw IOException("No se pudo guardar ${dest.name}")
                    return@withContext
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    last = e
                    delay(500L * (attempt + 1))
                }
            }
            throw last ?: IOException("Error desconocido al descargar $url")
        }
}
