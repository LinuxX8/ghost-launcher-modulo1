package com.ghost.launcher.modrinth

import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.versions.Loader
import com.ghost.launcher.versions.Net
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class Installed(
    val file: File,
    val type: String,
    val projectId: String?,
    val versionId: String?,
    val title: String,
    val auto: Boolean,
    val enabled: Boolean
)

private data class Idx(
    val file: String, val type: String, val projectId: String?, val versionId: String?,
    val title: String, val auto: Boolean
)

/** Mods, shaders, resource packs y data packs de un perfil: instalar, quitar, activar y actualizar. */
object InstanceContent {
    fun loadersFor(p: Profile): List<String> = when (p.loader) {
        Loader.FABRIC -> listOf("fabric")
        Loader.QUILT -> listOf("quilt", "fabric")
        Loader.FORGE -> listOf("forge")
        Loader.NEOFORGE -> listOf("neoforge")
        Loader.VANILLA -> emptyList()
    }

    /** Solo los mods dependen del cargador. */
    fun loadersFilter(p: Profile, type: String): List<String> = if (type == "mod") loadersFor(p) else emptyList()

    fun dir(profileId: String, type: String): File {
        val sub = when (type) {
            "mod" -> "mods"
            "shader" -> "shaderpacks"
            "resourcepack" -> "resourcepacks"
            "datapack" -> "datapacks"
            else -> "misc"
        }
        return File(ProfileStore.instanceDir(profileId), sub).apply { mkdirs() }
    }

    private fun indexFile(profileId: String) = File(ProfileStore.instanceDir(profileId), "ghost-content.json")

    private fun readIndex(profileId: String): MutableList<Idx> {
        val f = indexFile(profileId)
        if (!f.exists()) return mutableListOf()
        return try {
            val a = JSONArray(f.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Idx(
                    o.getString("file"), o.getString("type"), o.optString("pid").ifEmpty { null },
                    o.optString("vid").ifEmpty { null }, o.optString("title"), o.optBoolean("auto")
                )
            }.toMutableList()
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun writeIndex(profileId: String, list: List<Idx>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("file", it.file).put("type", it.type).put("pid", it.projectId ?: "")
                    .put("vid", it.versionId ?: "").put("title", it.title).put("auto", it.auto)
            )
        }
        indexFile(profileId).writeText(a.toString())
    }

    private fun isContentFile(n: String): Boolean {
        val b = n.removeSuffix(".disabled")
        return b.endsWith(".jar") || b.endsWith(".zip")
    }

    fun list(profile: Profile, type: String): List<Installed> {
        val idx = readIndex(profile.id)
        val d = dir(profile.id, type)
        val files = d.listFiles()?.filter { it.isFile && isContentFile(it.name) } ?: emptyList()
        return files.map { f ->
            val base = f.name.removeSuffix(".disabled")
            val e = idx.firstOrNull { it.file == base && it.type == type }
            Installed(f, type, e?.projectId, e?.versionId, e?.title ?: base, e?.auto ?: false, !f.name.endsWith(".disabled"))
        }.sortedBy { it.title.lowercase() }
    }

    private fun installedProjectIds(profileId: String): Map<String, String> =
        readIndex(profileId).filter { it.projectId != null }.associate { it.projectId!! to it.title }

    /** Instala un proyecto con sus dependencias obligatorias. Devuelve avisos para mostrar. */
    suspend fun install(profile: Profile, project: MProject, onStatus: (String) -> Unit): List<String> {
        if (project.type == "mod" && profile.loader == Loader.VANILLA) {
            throw IOException("Este perfil es Vanilla: los mods necesitan Fabric, Quilt, Forge o NeoForge.")
        }
        val loaders = loadersFilter(profile, project.type)
        onStatus("Buscando una versión compatible…")
        val v = Modrinth.best(Modrinth.versions(project.id, profile.mcVersion, loaders))
            ?: throw IOException("${project.title} no tiene versión para Minecraft ${profile.mcVersion}" +
                if (loaders.isNotEmpty()) " con ${loaders.first()}." else ".")
        val notes = mutableListOf<String>()
        installVersion(profile, project.type, project.title, v, false, 0, notes, onStatus)
        RecentActivity.add("Instalado ${project.title} en ${profile.name}")
        if (project.type == "mod") com.ghost.launcher.store.Missions.emit("mod_installed")
        return notes
    }

    private suspend fun installVersion(
        profile: Profile, type: String, title: String, v: MVersion, auto: Boolean,
        depth: Int, notes: MutableList<String>, onStatus: (String) -> Unit
    ) {
        val installedIds = installedProjectIds(profile.id)
        if (installedIds.containsKey(v.projectId)) {
            if (!auto) throw IOException("$title ya está instalado. Usa Actualizar en la pestaña Instalados.")
            return
        }
        for (d in v.deps) {
            if (d.type == "incompatible" && d.projectId != null && installedIds.containsKey(d.projectId)) {
                throw IOException("$title es incompatible con ${installedIds[d.projectId]}, que ya está instalado.")
            }
        }
        val f = v.primaryFile ?: throw IOException("$title no tiene archivos para descargar")
        onStatus("Descargando ${f.filename}…")
        val dest = File(dir(profile.id, type), safeName(f.filename))
        Net.download(f.url, dest, f.sha1, f.size.takeIf { it > 0 })
        val idx = readIndex(profile.id)
        idx.removeAll { it.file == dest.name }
        idx += Idx(dest.name, type, v.projectId, v.id, title, auto)
        writeIndex(profile.id, idx)
        GLog.i("Modrinth", "Instalado $title (${v.number}) en ${profile.name}")

        if (depth >= 6) return
        val loaders = loadersFilter(profile, type)
        for (d in v.deps.filter { it.type == "required" && it.projectId != null }) {
            val pid = d.projectId!!
            if (installedProjectIds(profile.id).containsKey(pid)) continue
            try {
                val dv = if (d.versionId != null) Modrinth.version(d.versionId)
                else Modrinth.best(Modrinth.versions(pid, profile.mcVersion, loaders))
                if (dv == null) {
                    notes += "Dependencia sin versión compatible: $pid"
                    continue
                }
                val name = Modrinth.projects(listOf(pid)).firstOrNull()?.title ?: pid
                onStatus("Instalando dependencia $name…")
                installVersion(profile, type, name, dv, true, depth + 1, notes, onStatus)
                notes += "También se instaló la dependencia $name"
            } catch (e: IOException) {
                notes += "No se pudo instalar una dependencia: ${e.message}"
            }
        }
    }

    private fun safeName(n: String) = n.replace('/', '_').replace('\\', '_')

    fun remove(profile: Profile, item: Installed) {
        item.file.delete()
        val base = item.file.name.removeSuffix(".disabled")
        val idx = readIndex(profile.id)
        idx.removeAll { it.file == base && it.type == item.type }
        writeIndex(profile.id, idx)
        RecentActivity.add("Eliminado ${item.title} de ${profile.name}")
    }

    fun setEnabled(item: Installed, enabled: Boolean): Boolean {
        val target = if (enabled) File(item.file.parentFile, item.file.name.removeSuffix(".disabled"))
        else File(item.file.parentFile, item.file.name + ".disabled")
        return item.file.renameTo(target)
    }

    /** Reconoce por SHA-1 los archivos que el usuario puso a mano y los añade al índice. */
    suspend fun identify(profile: Profile, type: String) {
        val idx = readIndex(profile.id)
        val unknown = list(profile, type).filter { it.projectId == null }
        if (unknown.isEmpty()) return
        val hashes = withContext(Dispatchers.IO) { unknown.associateBy { Net.sha1Of(it.file) } }
        val found = Modrinth.versionsByHashes(hashes.keys.toList())
        if (found.isEmpty()) return
        val titles = Modrinth.projects(found.values.map { it.projectId }.distinct()).associate { it.id to it.title }
        for ((h, v) in found) {
            val it = hashes[h] ?: continue
            idx.removeAll { e -> e.file == it.file.name.removeSuffix(".disabled") && e.type == type }
            idx += Idx(it.file.name.removeSuffix(".disabled"), type, v.projectId, v.id, titles[v.projectId] ?: it.title, false)
        }
        writeIndex(profile.id, idx)
    }

    data class Update(val item: Installed, val version: MVersion)

    suspend fun checkUpdates(profile: Profile, type: String): List<Update> {
        identify(profile, type)
        val items = list(profile, type).filter { it.projectId != null && it.versionId != null }
        if (items.isEmpty()) return emptyList()
        val hashes = withContext(Dispatchers.IO) { items.associateBy { Net.sha1Of(it.file) } }
        val latest = Modrinth.latestFor(hashes.keys.toList(), loadersFilter(profile, type), profile.mcVersion)
        return hashes.mapNotNull { (h, item) ->
            val nv = latest[h]
            if (nv != null && nv.id != item.versionId) Update(item, nv) else null
        }
    }

    suspend fun applyUpdate(profile: Profile, u: Update) {
        val f = u.version.primaryFile ?: throw IOException("La nueva versión no tiene archivos")
        val dest = File(dir(profile.id, u.item.type), safeName(f.filename))
        Net.download(f.url, dest, f.sha1, f.size.takeIf { it > 0 })
        if (u.item.file.absolutePath != dest.absolutePath) u.item.file.delete()
        val oldBase = u.item.file.name.removeSuffix(".disabled")
        val idx = readIndex(profile.id)
        idx.removeAll { it.file == oldBase && it.type == u.item.type }
        idx += Idx(dest.name, u.item.type, u.version.projectId, u.version.id, u.item.title, u.item.auto)
        writeIndex(profile.id, idx)
        // Si estaba desactivado, se mantiene desactivado
        if (!u.item.enabled) dest.renameTo(File(dest.parentFile, dest.name + ".disabled"))
        RecentActivity.add("Actualizado ${u.item.title} a ${u.version.number}")
    }
}
