package com.ghost.launcher.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class ActivityEntry(val time: Long, val text: String)

/** Historial corto de lo que hizo el usuario (instalaciones, mods, skins…). */
object RecentActivity {
    private lateinit var prefs: SharedPreferences
    var entries by mutableStateOf<List<ActivityEntry>>(emptyList())
        private set

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("activity", Context.MODE_PRIVATE)
        entries = try {
            val a = JSONArray(prefs.getString("list", "[]"))
            (0 until a.length()).map { ActivityEntry(a.getJSONObject(it).getLong("t"), a.getJSONObject(it).getString("s")) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(text: String) {
        entries = (listOf(ActivityEntry(System.currentTimeMillis(), text)) + entries).take(30)
        if (!::prefs.isInitialized) return
        val a = JSONArray()
        entries.forEach { a.put(JSONObject().put("t", it.time).put("s", it.text)) }
        prefs.edit().putString("list", a.toString()).apply()
    }
}
