package com.ghost.launcher.versions

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Carpetas compartidas, con la misma estructura que el launcher oficial de Minecraft. */
object GhostPaths {
    lateinit var root: File
        private set

    fun init(ctx: Context) {
        root = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "minecraft").apply { mkdirs() }
    }

    val versions: File get() = File(root, "versions")
    val libraries: File get() = File(root, "libraries")
    val assets: File get() = File(root, "assets")
    val installers: File get() = File(root, "installers")
    fun instance(id: String): File = File(File(root, "instances"), id)
}

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private fun request(url: String) =
        Request.Builder().url(url).header("User-Agent", "GhostLauncher/0.2").build()

    fun getString(url: String): String {
        return http.newCall(request(url)).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} en $url")
            r.body!!.string()
        }
    }

    fun fileSha1(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { i ->
            val b = ByteArray(65536)
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Descarga a un archivo temporal, verifica el SHA-1 cuando existe y luego lo mueve.
     * Si el archivo ya está y coincide, no vuelve a descargarlo.
     */
    fun download(url: String, dest: File, sha1: String? = null, retries: Int = 3) {
        if (dest.exists() && (sha1 == null || fileSha1(dest).equals(sha1, ignoreCase = true))) return
        dest.parentFile?.mkdirs()
        var last: Exception? = null
        for (attempt in 1..retries) {
            val tmp = File(dest.path + ".tmp")
            try {
                http.newCall(request(url)).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code} en ${dest.name}")
                    r.body!!.byteStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                }
                if (sha1 != null && !fileSha1(tmp).equals(sha1, ignoreCase = true)) {
                    tmp.delete()
                    throw IOException("Archivo dañado: ${dest.name}")
                }
                dest.delete()
                if (!tmp.renameTo(dest)) throw IOException("No se pudo guardar ${dest.name}")
                return
            } catch (e: Exception) {
                last = e
                tmp.delete()
            }
        }
        throw last ?: IOException("Error al descargar ${dest.name}")
    }
}
