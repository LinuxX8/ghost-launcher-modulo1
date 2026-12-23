package com.ghost.launcher.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Registro del launcher: memoria (últimas líneas) + archivo launcher.log. Guarda también los cierres inesperados. */
object GLog {
    private var file: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    val path: String get() = file?.absolutePath ?: "(sin archivo)"

    fun init(ctx: Context) {
        if (file != null) return
        val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "logs").apply { mkdirs() }
        val f = File(dir, "launcher.log")
        if (f.exists() && f.length() > 512 * 1024) f.renameTo(File(dir, "launcher.old.log"))
        file = f
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            e("CRASH", "Hilo ${t.name}: ${trace(e)}")
            previous?.uncaughtException(t, e)
        }
        i("Ghost", "Launcher iniciado")
    }

    fun i(tag: String, msg: String) = add("I", tag, msg)
    fun w(tag: String, msg: String) = add("W", tag, msg)
    fun e(tag: String, msg: String, t: Throwable? = null) =
        add("E", tag, if (t == null) msg else "$msg · ${trace(t)}")

    private fun trace(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString().take(2000)
    }

    private fun add(level: String, tag: String, msg: String) {
        val line = "${fmt.format(Date())} $level/$tag: $msg"
        _lines.update { (it + line).takeLast(300) }
        try {
            file?.appendText(line + "\n")
        } catch (_: Exception) {
        }
    }

    fun readAll(): String = try {
        file?.takeIf { it.exists() }?.readText() ?: ""
    } catch (e: Exception) {
        ""
    }

    fun clear() {
        try {
            file?.writeText("")
        } catch (_: Exception) {
        }
        _lines.value = emptyList()
    }
}
