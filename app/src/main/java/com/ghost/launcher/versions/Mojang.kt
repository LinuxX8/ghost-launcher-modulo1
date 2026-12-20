package com.ghost.launcher.versions

import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ExecutionException
import java.util.concurrent.atomic.AtomicInteger

/** Descarga de Minecraft Vanilla desde los servidores oficiales de Mojang. */
object Mojang {
    private const val MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

    data class McVersion(val id: String, val type: String, val url: String)

    fun versions(): List<McVersion> {
        val arr = JSONObject(Net.getString(MANIFEST)).getJSONArray("versions")
        return (0 until arr.length()).map {
            val v = arr.getJSONObject(it)
            McVersion(v.getString("id"), v.getString("type"), v.getString("url"))
        }
    }

    private class Job(val url: String, val file: File, val sha1: String?)

    /** Instala cliente, librerías y assets. Es idempotente: lo que ya está bien no se descarga otra vez. */
    fun installVanilla(id: String, onProgress: (String, Float) -> Unit) {
        val meta = versions().firstOrNull { it.id == id } ?: error("Minecraft $id no existe en el manifiesto de Mojang")
        val vdir = File(GhostPaths.versions, id).apply { mkdirs() }
        val jsonText = Net.getString(meta.url)
        File(vdir, "$id.json").writeText(jsonText)
        val j = JSONObject(jsonText)

        onProgress("Descargando el cliente de Minecraft", 0f)
        val client = j.getJSONObject("downloads").getJSONObject("client")
        Net.download(client.getString("url"), File(vdir, "$id.jar"), client.getString("sha1"))

        val jobs = mutableListOf<Job>()
        val libs = j.getJSONArray("libraries")
        for (i in 0 until libs.length()) {
            val l = libs.getJSONObject(i)
            if (!allowed(l)) continue
            val art = l.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            jobs += Job(
                art.getString("url"),
                File(GhostPaths.libraries, art.getString("path")),
                art.optString("sha1").ifEmpty { null }
            )
        }

        onProgress("Descargando el índice de recursos", 0.02f)
        val ai = j.getJSONObject("assetIndex")
        val idxFile = File(GhostPaths.assets, "indexes/${ai.getString("id")}.json")
        Net.download(ai.getString("url"), idxFile, ai.getString("sha1"))
        val objs = JSONObject(idxFile.readText()).getJSONObject("objects")
        for (k in objs.keys()) {
            val h = objs.getJSONObject(k).getString("hash")
            val p = h.substring(0, 2) + "/" + h
            jobs += Job("https://resources.download.minecraft.net/$p", File(GhostPaths.assets, "objects/$p"), h)
        }

        runParallel(jobs, 8) { done, total ->
            onProgress("Librerías y recursos: $done de $total", 0.05f + 0.95f * done / total)
        }
    }

    /** Reglas de librerías: solo se descargan las que aplican a Linux (base de Android). */
    private fun allowed(lib: JSONObject): Boolean {
        val rules = lib.optJSONArray("rules") ?: return true
        var ok = false
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            val os = r.optJSONObject("os")
            if (os == null || os.optString("name") == "linux") ok = r.getString("action") == "allow"
        }
        return ok
    }

    private fun runParallel(jobs: List<Job>, threads: Int, onStep: (Int, Int) -> Unit) {
        if (jobs.isEmpty()) return
        val pool = Executors.newFixedThreadPool(threads)
        val done = AtomicInteger(0)
        val total = jobs.size
        try {
            val futures = jobs.map { job ->
                pool.submit(Runnable {
                    Net.download(job.url, job.file, job.sha1)
                    val n = done.incrementAndGet()
                    if (n % 25 == 0 || n == total) onStep(n, total)
                })
            }
            futures.forEach { it.get() }
        } catch (e: ExecutionException) {
            throw (e.cause as? Exception) ?: e
        } finally {
            pool.shutdownNow()
        }
    }
}
