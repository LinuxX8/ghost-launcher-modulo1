package com.ghost.launcher.core

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ghost.launcher.versions.DEFAULT_JVM

data class PerfProfile(val id: String, val label: String, val renderDistance: Int, val maxFps: Int, val note: String)

/** Ajustes del launcher y del juego guardados en el dispositivo. */
object Settings {
    private lateinit var prefs: SharedPreferences

    val perfProfiles = listOf(
        PerfProfile("battery", "Ahorro", 6, 30, "Menos distancia de render y 30 FPS: gasta menos batería y calienta menos."),
        PerfProfile("balanced", "Equilibrado", 10, 60, "10 chunks y 60 FPS: buen punto medio."),
        PerfProfile("performance", "Rendimiento", 16, 0, "16 chunks y FPS sin límite: para equipos potentes.")
    )

    var reduceEffects by mutableStateOf(false)
        private set
    var perfProfile by mutableStateOf("balanced")
        private set
    /** 0 = sin límite */
    var fpsCap by mutableIntStateOf(60)
        private set
    var resAuto by mutableStateOf(true)
        private set
    var resW by mutableIntStateOf(1280)
        private set
    var resH by mutableIntStateOf(720)
        private set
    var defaultJvm by mutableStateOf(DEFAULT_JVM)
        private set
    var msClientId by mutableStateOf("")
        private set
    var updateRepo by mutableStateOf("")
        private set
    var devMode by mutableStateOf(false)
        private set

    val fx: Boolean get() = !reduceEffects

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (!prefs.contains("reduce")) {
            // Primera vez: se activan los efectos reducidos en equipos de poca memoria
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val low = am.isLowRamDevice || mi.totalMem < 3L * 1024 * 1024 * 1024
            prefs.edit().putBoolean("reduce", low).apply()
        }
        reduceEffects = prefs.getBoolean("reduce", false)
        perfProfile = prefs.getString("perf", "balanced") ?: "balanced"
        fpsCap = prefs.getInt("fps", 60)
        resAuto = prefs.getBoolean("resAuto", true)
        resW = prefs.getInt("resW", 1280)
        resH = prefs.getInt("resH", 720)
        defaultJvm = prefs.getString("jvm", DEFAULT_JVM) ?: DEFAULT_JVM
        msClientId = prefs.getString("msClientId", "") ?: ""
        updateRepo = prefs.getString("repo", "LinuxX8/ghost-launcher-modulo1")
            ?.ifBlank { "LinuxX8/ghost-launcher-modulo1" }
            ?: "LinuxX8/ghost-launcher-modulo1"
        devMode = prefs.getBoolean("dev", false)
    }

    fun updateReduceEffects(v: Boolean) { reduceEffects = v; prefs.edit().putBoolean("reduce", v).apply() }
    fun setPerf(id: String) {
        val p = perfProfiles.firstOrNull { it.id == id } ?: return
        perfProfile = id
        fpsCap = p.maxFps
        prefs.edit().putString("perf", id).putInt("fps", p.maxFps).apply()
    }
    fun setFps(v: Int) { fpsCap = v; prefs.edit().putInt("fps", v).apply() }
    fun setResolution(auto: Boolean, w: Int, h: Int) {
        resAuto = auto; resW = w; resH = h
        prefs.edit().putBoolean("resAuto", auto).putInt("resW", w).putInt("resH", h).apply()
    }
    fun updateDefaultJvm(v: String) { defaultJvm = v; prefs.edit().putString("jvm", v).apply() }
    fun updateMsClientId(v: String) { msClientId = v.trim(); prefs.edit().putString("msClientId", msClientId).apply() }
    fun updateUpdateRepo(v: String) { updateRepo = v.trim(); prefs.edit().putString("repo", updateRepo).apply() }
    fun updateDevMode(v: Boolean) { devMode = v; prefs.edit().putBoolean("dev", v).apply() }

    val perf: PerfProfile get() = perfProfiles.firstOrNull { it.id == perfProfile } ?: perfProfiles[1]
}
