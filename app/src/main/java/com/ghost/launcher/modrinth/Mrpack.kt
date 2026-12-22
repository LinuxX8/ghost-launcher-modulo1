package com.ghost.launcher.modrinth

import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.versions.Installer
import com.ghost.launcher.versions.Loader
import com.ghost.launcher.versions.Net
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileStore
import com.ghost.launcher.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile

/** Instala modpacks en formato .mrpack (el estándar de Modrinth) creando un perfil nuevo. */
object Mrpack {
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    private val allowedHosts = setOf("cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com")

    /** Descarga la versión del modpack y la instala. */
    suspend fun installVersion(v: MVersion, title: String): Profile {
        val f = v.primaryFile ?: throw IOException("El modpack no tiene archivo para descargar")
        try {
            _status.value = "Descargando $title…"
            val cache = File(ProfileStore.gameDir, "cache/mrpack").apply { mkdirs() }
            val dest = File(cache, f.filename.replace('/', '_'))
            Net.download(f.url, dest, f.sha1, f.size.takeIf { it > 0 })
            return installFile(dest)
        } finally {
            _status.value = null
        }
    }

    suspend fun installFile(file: File): Profile = withContext(Dispatchers.IO) {
        try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("modrinth.index.json") ?: throw IOException("No es un modpack .mrpack válido")
                val index = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
                val deps = index.getJSONObject("dependencies")
                val mc = deps.optString("minecraft").ifEmpty { throw IOException("El modpack no indica la versión de Minecraft") }
                var loader = Loader.VANILLA
                var loaderVersion: String? = null
                for ((key, l) in listOf("fabric-loader" to Loader.FABRIC, "quilt-loader" to Loader.QUILT, "forge" to Loader.FORGE, "neoforge" to Loader.NEOFORGE)) {
                    if (deps.has(key)) {
                        loader = l
                        loaderVersion = deps.getString(key)
                    }
                }
                val profile = Profile(
                    id = UUID.randomUUID().toString(),
                    name = index.optString("name", "Modpack"),
                    mcVersion = mc, loader = loader, loaderVersion = loaderVersion,
                    ramMb = 3072, jvmArgs = Settings.defaultJvm
                )
                ProfileStore.add(profile)
                val root = ProfileStore.instanceDir(profile.id)

                val files = index.getJSONArray("files")
                val jobs = ArrayList<Triple<File, String, String?>>()
                for (i in 0 until files.length()) {
                    val o = files.getJSONObject(i)
                    if (o.optJSONObject("env")?.optString("client") == "unsupported") continue
                    val dest = safeFile(root, o.getString("path"))
                    val urls = o.getJSONArray("downloads")
                    var url: String? = null
                    for (k in 0 until urls.length()) {
                        val u = urls.getString(k)
                        if (hostAllowed(u)) { url = u; break }
                    }
                    if (url == null) throw IOException("Descarga no permitida en ${o.getString("path")}")
                    jobs += Triple(dest, url, o.optJSONObject("hashes")?.optString("sha1")?.ifEmpty { null })
                }
                coroutineScopeBlocking(profile.name, jobs)

                // Archivos propios del modpack (configuración, recursos…)
                _status.value = "Copiando archivos del modpack…"
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val e = entries.nextElement()
                    if (e.isDirectory) continue
                    val rel = when {
                        e.name.startsWith("overrides/") -> e.name.removePrefix("overrides/")
                        e.name.startsWith("client-overrides/") -> e.name.removePrefix("client-overrides/")
                        else -> continue
                    }
                    val out = safeFile(root, rel)
                    out.parentFile?.mkdirs()
                    zip.getInputStream(e).use { input -> out.outputStream().use { input.copyTo(it) } }
                }
                GLog.i("Modpack", "Modpack ${profile.name} preparado (${jobs.size} archivos)")
                RecentActivity.add("Modpack instalado: ${profile.name}")
                Installer.install(profile)
                profile
            }
        } finally {
            _status.value = null
        }
    }

    private suspend fun coroutineScopeBlocking(name: String, jobs: List<Triple<File, String, String?>>) = coroutineScope {
        val sem = Semaphore(6)
        val done = AtomicInteger(0)
        jobs.map { (dest, url, sha1) ->
            async(Dispatchers.IO) {
                sem.withPermit { Net.download(url, dest, sha1) }
                _status.value = "Descargando archivos de $name · ${done.incrementAndGet()}/${jobs.size}"
            }
        }.awaitAll()
    }

    private fun hostAllowed(url: String): Boolean = try {
        val u = URI(url)
        u.scheme == "https" && (u.host ?: "") in allowedHosts
    } catch (e: Exception) {
        false
    }

    /** Evita que una ruta del modpack escape de la carpeta del perfil. */
    private fun safeFile(root: File, rel: String): File {
        val f = File(root, rel)
        val rootPath = root.canonicalPath + File.separator
        if (!f.canonicalPath.startsWith(rootPath)) throw IOException("Ruta no permitida en el modpack: $rel")
        return f
    }
}
