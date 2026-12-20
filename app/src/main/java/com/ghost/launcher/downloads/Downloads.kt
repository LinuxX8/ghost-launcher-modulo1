package com.ghost.launcher.downloads

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

enum class DlState { RUNNING, PAUSED, DONE, FAILED, CANCELED }

data class DlTask(
    val id: String,
    val url: String,
    val title: String,
    val path: String,
    val state: DlState = DlState.RUNNING,
    val bytes: Long = 0,
    val total: Long = -1,
    val speed: Long = 0,
    val error: String? = null,
    val finishedAt: Long = 0
) {
    val progress: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    val etaSeconds: Long get() = if (speed > 0 && total > 0) (total - bytes) / speed else -1L
}

/**
 * Motor de descargas real: progreso, velocidad, tiempo restante,
 * pausa y reanudación (cabecera HTTP Range), cancelación e historial.
 * Las descargas corren mientras la app está abierta.
 */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient()
    private val jobs = mutableMapOf<String, Job>()
    private val _tasks = MutableStateFlow<List<DlTask>>(emptyList())
    val tasks: StateFlow<List<DlTask>> = _tasks

    private lateinit var prefs: SharedPreferences
    lateinit var dir: File
        private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("downloads", Context.MODE_PRIVATE)
        dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "downloads").apply { mkdirs() }
        _tasks.value = load()
    }

    fun start(url: String, title: String? = null, subdir: String = ""): String {
        val name = url.substringBefore('?').substringAfterLast('/').ifBlank { "archivo" }
        val folder = File(dir, subdir).apply { mkdirs() }
        val task = DlTask(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title ?: name,
            path = File(folder, name).absolutePath
        )
        _tasks.update { listOf(task) + it }
        save()
        launchTask(task.id)
        return task.id
    }

    fun pause(id: String) {
        update(id) { it.copy(state = DlState.PAUSED, speed = 0) }
        jobs.remove(id)?.cancel()
    }

    fun resume(id: String) = launchTask(id)

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        _tasks.value.firstOrNull { it.id == id }?.let { File(it.path + ".part").delete() }
        update(id) { it.copy(state = DlState.CANCELED, speed = 0) }
    }

    fun remove(id: String) {
        _tasks.value.firstOrNull { it.id == id }?.let {
            if (it.state == DlState.RUNNING || it.state == DlState.PAUSED) cancel(id)
        }
        _tasks.update { l -> l.filterNot { it.id == id } }
        save()
    }

    fun clearFinished() {
        _tasks.update { l -> l.filter { it.state == DlState.RUNNING || it.state == DlState.PAUSED } }
        save()
    }

    private fun update(id: String, f: (DlTask) -> DlTask) {
        _tasks.update { l -> l.map { if (it.id == id) f(it) else it } }
        save()
    }

    private fun launchTask(id: String) {
        jobs[id]?.cancel()
        jobs[id] = scope.launch {
            val task = _tasks.value.firstOrNull { it.id == id } ?: return@launch
            val part = File(task.path + ".part")
            try {
                update(id) { it.copy(state = DlState.RUNNING, error = null, speed = 0) }
                var have = if (part.exists()) part.length() else 0L
                val req = Request.Builder()
                    .url(task.url)
                    .header("User-Agent", "GhostLauncher/0.1")
                    .apply { if (have > 0) header("Range", "bytes=$have-") }
                    .build()
                http.newCall(req).execute().use { r ->
                    if (r.code == 416) {
                        // El servidor no acepta el rango: se empieza de nuevo
                        part.delete()
                        launchTask(id)
                        return@launch
                    }
                    if (!r.isSuccessful) error("HTTP ${r.code}")
                    val body = r.body ?: error("Respuesta vacía")
                    val resumed = r.code == 206
                    if (!resumed) have = 0L
                    val len = body.contentLength()
                    val total = if (len > 0) len + have else -1L
                    update(id) { it.copy(total = total, bytes = have) }

                    RandomAccessFile(part, "rw").use { raf ->
                        if (resumed) raf.seek(have) else raf.setLength(0)
                        val buf = ByteArray(32 * 1024)
                        var done = have
                        var lastT = System.nanoTime()
                        var lastB = have
                        body.byteStream().use { input ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                raf.write(buf, 0, n)
                                done += n
                                val now = System.nanoTime()
                                if (now - lastT >= 500_000_000L) {
                                    val sp = (done - lastB) * 1_000_000_000L / (now - lastT)
                                    update(id) { it.copy(bytes = done, speed = sp) }
                                    lastT = now
                                    lastB = done
                                }
                            }
                        }
                    }
                }
                val finalFile = File(task.path)
                if (finalFile.exists()) finalFile.delete()
                if (!part.renameTo(finalFile)) error("No se pudo guardar el archivo")
                update(id) {
                    it.copy(
                        state = DlState.DONE, bytes = finalFile.length(), total = finalFile.length(),
                        speed = 0, finishedAt = System.currentTimeMillis()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                update(id) { it.copy(state = DlState.FAILED, speed = 0, error = e.message ?: "Error desconocido") }
            }
        }
    }

    private fun save() {
        val arr = JSONArray()
        _tasks.value.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("url", it.url).put("title", it.title).put("path", it.path)
                    .put("state", it.state.name).put("bytes", it.bytes).put("total", it.total)
                    .put("error", it.error ?: "").put("at", it.finishedAt)
            )
        }
        prefs.edit().putString("tasks", arr.toString()).apply()
    }

    private fun load(): List<DlTask> {
        val s = prefs.getString("tasks", null) ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                val st = DlState.valueOf(o.getString("state"))
                DlTask(
                    id = o.getString("id"), url = o.getString("url"),
                    title = o.getString("title"), path = o.getString("path"),
                    // Lo que estaba en curso al cerrar la app queda en pausa y se puede reanudar
                    state = if (st == DlState.RUNNING) DlState.PAUSED else st,
                    bytes = o.getLong("bytes"), total = o.getLong("total"),
                    error = o.getString("error").ifEmpty { null }, finishedAt = o.getLong("at")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
