package com.ghost.launcher.modrinth

import android.net.Uri
import com.ghost.launcher.versions.Net
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class MProject(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Int,
    val follows: Int,
    val iconUrl: String?,
    val type: String,
    val categories: List<String>
)

data class MFile(val url: String, val filename: String, val sha1: String?, val size: Long, val primary: Boolean)
data class MDep(val projectId: String?, val versionId: String?, val type: String)

data class MVersion(
    val id: String,
    val projectId: String,
    val name: String,
    val number: String,
    val channel: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val files: List<MFile>,
    val deps: List<MDep>
) {
    val primaryFile: MFile? get() = files.firstOrNull { it.primary } ?: files.firstOrNull()
}

data class MDetail(val body: String, val images: List<String>)

private fun JSONObject.s(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

/** Cliente de la API oficial de Modrinth (v2). No requiere clave para leer y descargar. */
object Modrinth {
    private const val API = "https://api.modrinth.com/v2"

    private suspend fun get(path: String): String {
        val r = Net.get(API + path)
        if (r.code == 429) throw IOException("Modrinth pidió esperar un momento (demasiadas solicitudes). Inténtalo en unos segundos.")
        if (r.code !in 200..299) throw IOException("Modrinth respondió ${r.code}")
        return r.body
    }

    private suspend fun post(path: String, json: String): String {
        val r = Net.postJson(API + path, json)
        if (r.code == 429) throw IOException("Modrinth pidió esperar un momento. Inténtalo en unos segundos.")
        if (r.code !in 200..299) throw IOException("Modrinth respondió ${r.code}")
        return r.body
    }

    private fun parseProject(h: JSONObject) = MProject(
        id = h.s("project_id") ?: h.getString("id"),
        slug = h.s("slug") ?: "",
        title = h.s("title") ?: "(sin título)",
        description = h.s("description") ?: "",
        author = h.s("author") ?: "",
        downloads = h.optInt("downloads"),
        follows = if (h.has("follows")) h.optInt("follows") else h.optInt("followers"),
        iconUrl = h.s("icon_url"),
        type = h.s("project_type") ?: "mod",
        categories = h.optJSONArray("categories").strings()
    )

    /** sort: relevance, downloads, follows, newest, updated. loaders: OR entre ellos. */
    suspend fun search(
        query: String, type: String, mc: String?, loaders: List<String>,
        sort: String, offset: Int, limit: Int = 20
    ): Pair<List<MProject>, Int> {
        val facets = JSONArray().put(JSONArray().put("project_type:$type"))
        if (mc != null) facets.put(JSONArray().put("versions:$mc"))
        if (loaders.isNotEmpty()) {
            val or = JSONArray()
            loaders.forEach { or.put("categories:$it") }
            facets.put(or)
        }
        val path = "/search?query=${Uri.encode(query)}&facets=${Uri.encode(facets.toString())}" +
            "&index=$sort&offset=$offset&limit=$limit"
        val o = JSONObject(get(path))
        val hits = o.getJSONArray("hits")
        return (0 until hits.length()).map { parseProject(hits.getJSONObject(it)) } to o.optInt("total_hits")
    }

    suspend fun detail(projectId: String): MDetail {
        val o = JSONObject(get("/project/$projectId"))
        val g = o.optJSONArray("gallery")
        val imgs = if (g == null) emptyList() else (0 until g.length()).mapNotNull { g.getJSONObject(it).s("url") }
        return MDetail(o.s("body") ?: "", imgs)
    }

    /** Datos básicos de varios proyectos (para mostrar nombres de dependencias). */
    suspend fun projects(ids: List<String>): List<MProject> {
        if (ids.isEmpty()) return emptyList()
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        val a = JSONArray(get("/projects?ids=${Uri.encode(arr.toString())}"))
        return (0 until a.length()).map { parseProject(a.getJSONObject(it)) }
    }

    private fun parseVersion(o: JSONObject): MVersion {
        val fa = o.getJSONArray("files")
        val files = (0 until fa.length()).map {
            val f = fa.getJSONObject(it)
            MFile(
                f.getString("url"), f.getString("filename"), f.optJSONObject("hashes")?.s("sha1"),
                f.optLong("size"), f.optBoolean("primary")
            )
        }
        val da = o.optJSONArray("dependencies")
        val deps = if (da == null) emptyList() else (0 until da.length()).map {
            val d = da.getJSONObject(it)
            MDep(d.s("project_id"), d.s("version_id"), d.optString("dependency_type"))
        }
        return MVersion(
            o.getString("id"), o.getString("project_id"), o.s("name") ?: "", o.s("version_number") ?: "",
            o.s("version_type") ?: "release", o.optJSONArray("game_versions").strings(),
            o.optJSONArray("loaders").strings(), files, deps
        )
    }

    /** Versiones compatibles, de la más nueva a la más vieja. */
    suspend fun versions(projectId: String, mc: String?, loaders: List<String>): List<MVersion> {
        val q = StringBuilder()
        if (mc != null) q.append("game_versions=").append(Uri.encode(JSONArray().put(mc).toString()))
        if (loaders.isNotEmpty()) {
            val a = JSONArray()
            loaders.forEach { a.put(it) }
            if (q.isNotEmpty()) q.append('&')
            q.append("loaders=").append(Uri.encode(a.toString()))
        }
        val arr = JSONArray(get("/project/$projectId/version" + if (q.isNotEmpty()) "?$q" else ""))
        return (0 until arr.length()).map { parseVersion(arr.getJSONObject(it)) }
    }

    suspend fun version(versionId: String): MVersion = parseVersion(JSONObject(get("/version/$versionId")))

    /** Reconoce archivos por su SHA-1: devuelve hash -> versión. */
    suspend fun versionsByHashes(hashes: List<String>): Map<String, MVersion> {
        if (hashes.isEmpty()) return emptyMap()
        val body = JSONObject().put("hashes", JSONArray(hashes)).put("algorithm", "sha1")
        val o = JSONObject(post("/version_files", body.toString()))
        return o.keys().asSequence().associateWith { parseVersion(o.getJSONObject(it)) }
    }

    /** Para cada hash instalado, la versión más reciente compatible. */
    suspend fun latestFor(hashes: List<String>, loaders: List<String>, mc: String?): Map<String, MVersion> {
        if (hashes.isEmpty()) return emptyMap()
        val body = JSONObject().put("hashes", JSONArray(hashes)).put("algorithm", "sha1")
        if (loaders.isNotEmpty()) body.put("loaders", JSONArray(loaders))
        if (mc != null) body.put("game_versions", JSONArray().put(mc))
        val o = JSONObject(post("/version_files/update", body.toString()))
        return o.keys().asSequence().associateWith { parseVersion(o.getJSONObject(it)) }
    }

    /** Elige la mejor versión: la primera "release", o la más nueva si no hay. */
    fun best(list: List<MVersion>): MVersion? = list.firstOrNull { it.channel == "release" } ?: list.firstOrNull()
}
