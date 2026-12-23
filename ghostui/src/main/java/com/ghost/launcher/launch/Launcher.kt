package com.ghost.launcher.launch

import com.ghost.launcher.auth.Account
import com.ghost.launcher.auth.MsAuth
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.Settings
import com.ghost.launcher.versions.Installer
import com.ghost.launcher.versions.Profile
import com.ghost.launcher.versions.ProfileState
import com.ghost.launcher.versions.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class LaunchPlan(
    val javaMajor: Int,
    val mainClass: String,
    val classpath: List<File>,
    val jvmArgs: List<String>,
    val gameArgs: List<String>,
    val workDir: File,
    val missingFiles: List<String>,
    val planFile: File
)

sealed class LaunchResult {
    /** Todo está listo para lanzar; falta el motor que ejecuta Java en Android. */
    data class Prepared(val plan: LaunchPlan, val runtimeFound: Boolean) : LaunchResult()
    data class Failed(val message: String) : LaunchResult()
}

/** Busca el runtime de Java (JRE para ARM) que usaría el lanzamiento. */
object JavaRuntime {
    fun dir(major: Int) = File(ProfileStore.gameDir, "runtimes/jre$major")
    fun find(major: Int): File? = File(dir(major), "bin/java").takeIf { it.exists() }
}

/**
 * Prepara el lanzamiento real: valida la cuenta y los archivos, combina los JSON de versión
 * (vanilla + Fabric/Quilt), expande los argumentos y deja el comando completo guardado.
 */
object Launcher {
    suspend fun prepare(profile: Profile, account: Account, onStep: (String) -> Unit): LaunchResult =
        withContext(Dispatchers.IO) {
            try {
                if (profile.state != ProfileState.READY) {
                    return@withContext LaunchResult.Failed(
                        if (profile.state == ProfileState.WAITING_RUNTIME)
                            "Forge y NeoForge necesitan ejecutar su instalador, que requiere el runtime de Java."
                        else "Primero instala el perfil en la sección Versiones."
                    )
                }
                onStep("Verificando cuenta…")
                val acc = MsAuth.ensureFresh(account)
                val token = if (acc.local) "0" else acc.mcToken

                onStep("Leyendo archivos de la versión…")
                val root = ProfileStore.gameDir
                val meta = JSONObject(File(root, "versions/${profile.mcVersion}/${profile.mcVersion}.json").readText())
                val launchId = profile.launchId
                val loaderJson = if (launchId != profile.mcVersion)
                    JSONObject(File(root, "versions/$launchId/$launchId.json").readText()) else null

                onStep("Comprobando librerías…")
                val libs = LinkedHashMap<String, File>()
                val missing = ArrayList<String>()
                fun addLibs(a: JSONArray?) {
                    if (a == null) return
                    for (i in 0 until a.length()) {
                        val lf = Installer.libFile(a.getJSONObject(i)) ?: continue
                        val f = File(root, "libraries/${lf.path}")
                        if (!f.exists()) missing += lf.path
                        libs.putIfAbsent(lf.path, f)
                    }
                }
                addLibs(meta.optJSONArray("libraries"))
                addLibs(loaderJson?.optJSONArray("libraries"))
                val clientJar = File(root, "versions/${profile.mcVersion}/${profile.mcVersion}.jar")
                if (!clientJar.exists()) missing += clientJar.name
                val classpath = libs.values.toList() + clientJar

                onStep("Generando comando…")
                val instance = ProfileStore.instanceDir(profile.id)
                val natives = File(instance, "natives").apply { mkdirs() }
                GameOptions.apply(instance)

                val assetsIndex = meta.optJSONObject("assetIndex")?.optString("id") ?: meta.optString("assets", "legacy")
                val vars = mapOf(
                    "auth_player_name" to acc.name, "version_name" to launchId,
                    "game_directory" to instance.absolutePath, "assets_root" to File(root, "assets").absolutePath,
                    "assets_index_name" to assetsIndex, "auth_uuid" to acc.uuid, "auth_access_token" to token,
                    "clientid" to "", "auth_xuid" to "", "user_type" to (if (acc.local) "legacy" else "msa"),
                    "version_type" to meta.optString("type", "release"),
                    "natives_directory" to natives.absolutePath, "launcher_name" to "GhostLauncher",
                    "launcher_version" to "0.3.0",
                    "classpath" to classpath.joinToString(":") { it.absolutePath },
                    "library_directory" to File(root, "libraries").absolutePath, "classpath_separator" to ":",
                    "resolution_width" to Settings.resW.toString(), "resolution_height" to Settings.resH.toString(),
                    "user_properties" to "{}", "game_assets" to File(root, "assets").absolutePath
                )
                val features = if (Settings.resAuto) emptySet() else setOf("has_custom_resolution")

                val ram = profile.ramMb
                val jvm = ArrayList<String>()
                jvm += listOf("-Xmx${ram}M", "-Xms${ram / 2}M")
                jvm += profile.jvmArgs.split(' ').filter { it.isNotBlank() }
                val game = ArrayList<String>()

                val hasModern = meta.has("arguments")
                if (hasModern) {
                    jvm += expand(meta.getJSONObject("arguments").optJSONArray("jvm"), vars, features)
                    jvm += expand(loaderJson?.optJSONObject("arguments")?.optJSONArray("jvm"), vars, features)
                    game += expand(meta.getJSONObject("arguments").optJSONArray("game"), vars, features)
                    game += expand(loaderJson?.optJSONObject("arguments")?.optJSONArray("game"), vars, features)
                } else {
                    jvm += listOf("-Djava.library.path=${natives.absolutePath}", "-cp", vars.getValue("classpath"))
                    game += meta.optString("minecraftArguments").split(' ').filter { it.isNotBlank() }.map { subst(it, vars) }
                }
                if (!Settings.resAuto && !game.contains("--width")) game += listOf("--width", Settings.resW.toString(), "--height", Settings.resH.toString())

                val main = loaderJson?.optString("mainClass")?.ifEmpty { null } ?: meta.getString("mainClass")
                val major = meta.optJSONObject("javaVersion")?.optInt("majorVersion", 8) ?: 8

                val planFile = File(instance, "last-launch.txt")
                val shown = (listOf("java") + jvm + main + game).joinToString(" ") { if (it == token && token != "0") "***" else it }
                planFile.writeText(shown + "\n")
                GLog.i("Launch", "Plan listo para ${profile.name}: Java $major, ${classpath.size} archivos en classpath, ${missing.size} faltan")

                onStep("Buscando runtime de Java $major…")
                val plan = LaunchPlan(major, main, classpath, jvm, game, instance, missing, planFile)
                LaunchResult.Prepared(plan, JavaRuntime.find(major) != null)
            } catch (e: IOException) {
                GLog.e("Launch", "Falló la preparación", e)
                LaunchResult.Failed(e.message ?: "Error de red")
            } catch (e: Exception) {
                GLog.e("Launch", "Falló la preparación", e)
                LaunchResult.Failed(e.message ?: "Error inesperado")
            }
        }

    private fun subst(s: String, vars: Map<String, String>): String =
        Regex("\\$\\{(\\w+)}").replace(s) { m -> vars[m.groupValues[1]] ?: m.value }

    private fun rulesAllow(rules: JSONArray?, features: Set<String>): Boolean {
        if (rules == null) return true
        var ok = false
        for (i in 0 until rules.length()) {
            val r = rules.getJSONObject(i)
            var applies = true
            val os = r.optJSONObject("os")
            if (os != null) {
                val n = os.optString("name")
                if (n.isNotEmpty() && n != "linux") applies = false
                if (os.optString("arch") == "x86") applies = false
            }
            val feat = r.optJSONObject("features")
            if (feat != null) {
                for (k in feat.keys()) if ((k in features) != feat.getBoolean(k)) applies = false
            }
            if (applies) ok = r.getString("action") == "allow"
        }
        return ok
    }

    private fun expand(arr: JSONArray?, vars: Map<String, String>, features: Set<String>): List<String> {
        val out = ArrayList<String>()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val e = arr.get(i)
            if (e is String) {
                out += subst(e, vars)
            } else if (e is JSONObject) {
                if (!rulesAllow(e.optJSONArray("rules"), features)) continue
                val v = e.get("value")
                if (v is String) out += subst(v, vars)
                else if (v is JSONArray) for (k in 0 until v.length()) out += subst(v.getString(k), vars)
            }
        }
        return out
    }
}

/** Escribe en options.txt los FPS y la distancia de render del perfil de rendimiento si aún no existen. */
object GameOptions {
    fun apply(instance: File) {
        val f = File(instance, "options.txt")
        val lines = if (f.exists()) f.readLines().toMutableList() else mutableListOf()
        fun setIfMissing(key: String, value: String) {
            if (lines.none { it.startsWith("$key:") }) lines += "$key:$value"
        }
        val p = Settings.perf
        setIfMissing("renderDistance", p.renderDistance.toString())
        setIfMissing("maxFps", (if (Settings.fpsCap == 0) 260 else Settings.fpsCap).toString())
        f.writeText(lines.joinToString("\n") + "\n")
    }
}
