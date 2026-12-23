package com.ghost.launcher.versions

import android.net.Uri
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Consulta qué versiones de Minecraft y de cada cargador existen. */
object Catalog {
    private const val MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    private const val FABRIC = "https://meta.fabricmc.net/v2/versions/loader/"
    private const val QUILT = "https://meta.quiltmc.org/v3/versions/loader/"
    private const val FORGE_PROMOS = "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"
    private const val NEOFORGE_VERSIONS = "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge"

    private var cached: List<McVersion>? = null

    suspend fun mcVersions(force: Boolean = false): List<McVersion> {
        val c = cached
        if (c != null && !force) return c
        val cacheFile = File(ProfileStore.gameDir, "version_manifest_v2.json")
        val text = try {
            Net.getString(MANIFEST).also { cacheFile.writeText(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sin conexión: se usa la última copia guardada
            if (cacheFile.exists()) cacheFile.readText() else throw e
        }
        val a = JSONObject(text).getJSONArray("versions")
        val list = (0 until a.length()).map {
            val v = a.getJSONObject(it)
            McVersion(
                id = v.getString("id"), type = v.getString("type"), url = v.getString("url"),
                sha1 = v.optString("sha1").ifEmpty { null }, releaseTime = v.optString("releaseTime")
            )
        }
        cached = list
        return list
    }

    /** Versiones del cargador para una versión de Minecraft, de la más nueva a la más vieja. */
    suspend fun loaderVersions(loader: Loader, mc: String): List<String> = when (loader) {
        Loader.VANILLA -> emptyList()
        Loader.FABRIC, Loader.QUILT -> {
            val base = if (loader == Loader.FABRIC) FABRIC else QUILT
            val a = JSONArray(Net.getString(base + Uri.encode(mc)))
            (0 until a.length()).map { a.getJSONObject(it).getJSONObject("loader").getString("version") }
        }
        Loader.FORGE -> {
            val promos = JSONObject(Net.getString(FORGE_PROMOS)).getJSONObject("promos")
            val out = mutableListOf<String>()
            for (k in listOf("recommended", "latest")) {
                val key = "$mc-$k"
                if (promos.has(key)) {
                    val v = promos.getString(key)
                    if (v !in out) out += v
                }
            }
            out
        }
        Loader.NEOFORGE -> {
            val parts = mc.split('.')
            if (parts.size < 2 || parts[0] != "1") {
                emptyList()
            } else {
                // NeoForge 21.1.x es para Minecraft 1.21.1; 21.0.x para 1.21
                val prefix = "${parts[1]}.${parts.getOrElse(2) { "0" }}."
                val txt = Net.getString(NEOFORGE_VERSIONS).trim()
                val arr = if (txt.startsWith("[")) JSONArray(txt) else JSONObject(txt).getJSONArray("versions")
                (0 until arr.length()).map { arr.getString(it) }
                    .filter { it.startsWith(prefix) }
                    .sortedWith { a, b -> compareVersions(b, a) }
            }
        }
    }

    fun profileJsonUrl(loader: Loader, mc: String, loaderVersion: String): String {
        val base = if (loader == Loader.FABRIC) FABRIC else QUILT
        return base + Uri.encode(mc) + "/" + Uri.encode(loaderVersion) + "/profile/json"
    }

    /** Compara números separados por puntos o guiones; lo que no es número se compara como texto. */
    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.', '-', '+')
        val pb = b.split('.', '-', '+')
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrNull(i) ?: return -1
            val y = pb.getOrNull(i) ?: return 1
            val nx = x.toIntOrNull()
            val ny = y.toIntOrNull()
            val c = if (nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
            if (c != 0) return c
        }
        return 0
    }
}
