package com.ghost.launcher.versions

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Loader(val label: String) {
    VANILLA("Vanilla"), FABRIC("Fabric"), QUILT("Quilt"), FORGE("Forge"), NEOFORGE("NeoForge")
}

/** Instalación de Fabric y Quilt (APIs oficiales) y descarga de los instaladores de Forge y NeoForge. */
object Loaders {

    /** Fabric y Quilt: baja el perfil oficial y todas sus librerías. Devuelve (id de versión, versión del loader). */
    fun installProfile(loader: Loader, mc: String): Pair<String, String> {
        val listUrl: String
        val profUrl: String
        if (loader == Loader.FABRIC) {
            listUrl = "https://meta.fabricmc.net/v2/versions/loader/$mc"
            profUrl = "https://meta.fabricmc.net/v2/versions/loader/$mc/%s/profile/json"
        } else {
            listUrl = "https://meta.quiltmc.org/v3/versions/loader/$mc"
            profUrl = "https://meta.quiltmc.org/v3/versions/loader/$mc/%s/profile/json"
        }
        val arr = JSONArray(Net.getString(listUrl))
        if (arr.length() == 0) error("${loader.label} no está disponible para Minecraft $mc")

        var lv = arr.getJSONObject(0).getJSONObject("loader").getString("version")
        for (i in 0 until arr.length()) {
            val l = arr.getJSONObject(i).getJSONObject("loader")
            val v = l.getString("version")
            if (l.optBoolean("stable", !v.contains("-"))) {
                lv = v
                break
            }
        }

        val json = Net.getString(profUrl.format(lv))
        val j = JSONObject(json)
        val id = j.getString("id")
        val dir = File(GhostPaths.versions, id).apply { mkdirs() }
        File(dir, "$id.json").writeText(json)

        val libs = j.getJSONArray("libraries")
        for (i in 0 until libs.length()) {
            val l = libs.getJSONObject(i)
            val path = mavenPath(l.getString("name"))
            var base = l.optString("url", "https://libraries.minecraft.net/")
            if (!base.endsWith("/")) base += "/"
            Net.download(base + path, File(GhostPaths.libraries, path), l.optString("sha1").ifEmpty { null })
        }
        return id to lv
    }

    /**
     * Forge y NeoForge necesitan ejecutar su instalador con Java.
     * Aquí se descarga el instalador oficial; se ejecutará cuando exista el runtime de Java.
     * Devuelve la versión del loader elegida.
     */
    fun downloadInstaller(loader: Loader, mc: String): String {
        File(GhostPaths.installers.path).mkdirs()
        if (loader == Loader.FORGE) {
            val promos = JSONObject(
                Net.getString("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
            ).getJSONObject("promos")
            val fv = promos.optString("$mc-recommended").ifEmpty { promos.optString("$mc-latest") }
            if (fv.isEmpty()) error("Forge no está disponible para Minecraft $mc")
            val full = "$mc-$fv"
            Net.download(
                "https://maven.minecraftforge.net/net/minecraftforge/forge/$full/forge-$full-installer.jar",
                File(GhostPaths.installers, "forge-$full-installer.jar")
            )
            return fv
        }
        val parts = mc.split(".")
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        if (minor < 20 || (minor == 20 && patch < 2)) error("NeoForge solo está disponible desde Minecraft 1.20.2")
        val prefix = "$minor.$patch."
        val xml = Net.getString("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml")
        val vs = Regex("<version>([^<]+)</version>").findAll(xml)
            .map { it.groupValues[1] }.filter { it.startsWith(prefix) }.toList()
        val v = vs.lastOrNull { !it.contains("-") } ?: vs.lastOrNull()
            ?: error("NeoForge no está disponible para Minecraft $mc")
        Net.download(
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/$v/neoforge-$v-installer.jar",
            File(GhostPaths.installers, "neoforge-$v-installer.jar")
        )
        return v
    }

    private fun mavenPath(name: String): String {
        val p = name.substringBefore("@").split(":")
        val g = p[0].replace('.', '/')
        val cls = if (p.size > 3) "-${p[3]}" else ""
        return "$g/${p[1]}/${p[2]}/${p[1]}-${p[2]}$cls.jar"
    }
}
