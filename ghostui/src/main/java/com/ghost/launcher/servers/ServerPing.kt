package com.ghost.launcher.servers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class PingResult(
    val ok: Boolean, val motd: String = "", val online: Int = 0, val max: Int = 0,
    val version: String = "", val latencyMs: Long = -1, val icon: Bitmap? = null, val error: String? = null
)

/**
 * Consulta de estado real con el protocolo "Server List Ping" de Minecraft Java (1.7 o superior).
 * No resuelve registros SRV: usa la dirección y el puerto tal cual.
 */
object ServerPing {
    private fun writeVarInt(out: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if (v and 0x7F.inv() == 0) { out.writeByte(v); return }
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(input: DataInputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = input.readUnsignedByte()
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw java.io.IOException("VarInt demasiado largo")
        }
    }

    private fun packet(body: ByteArrayOutputStream.() -> Unit): ByteArray {
        val inner = ByteArrayOutputStream().apply(body)
        val out = ByteArrayOutputStream()
        writeVarInt(DataOutputStream(out), inner.size())
        out.write(inner.toByteArray())
        return out.toByteArray()
    }

    /** Aplana un componente de chat (texto o JSON) a texto plano. */
    private fun flatten(any: Any?): String = when (any) {
        is String -> any
        is JSONObject -> {
            val sb = StringBuilder(any.optString("text"))
            val extra = any.optJSONArray("extra")
            if (extra != null) for (i in 0 until extra.length()) sb.append(flatten(extra.get(i)))
            sb.toString()
        }
        else -> ""
    }

    suspend fun ping(host: String, port: Int): PingResult = withContext(Dispatchers.IO) {
        try {
            Socket().use { s ->
                s.soTimeout = 5000
                s.connect(InetSocketAddress(host, port), 5000)
                val out = DataOutputStream(s.getOutputStream())
                val input = DataInputStream(s.getInputStream())

                out.write(packet {
                    val d = DataOutputStream(this)
                    writeVarInt(d, 0x00)
                    writeVarInt(d, 765) // número de protocolo de referencia; el servidor responde igual
                    val h = host.toByteArray(Charsets.UTF_8)
                    writeVarInt(d, h.size); d.write(h)
                    d.writeShort(port)
                    writeVarInt(d, 1)
                })
                out.write(packet { writeVarInt(DataOutputStream(this), 0x00) })
                out.flush()

                val t0 = System.currentTimeMillis()
                readVarInt(input) // longitud
                if (readVarInt(input) != 0x00) throw java.io.IOException("Respuesta inesperada")
                val len = readVarInt(input)
                if (len <= 0 || len > 1_000_000) throw java.io.IOException("Respuesta no válida")
                val buf = ByteArray(len)
                input.readFully(buf)
                val json = JSONObject(String(buf, Charsets.UTF_8))

                // Latencia real: ida y vuelta de un ping
                var latency = System.currentTimeMillis() - t0
                try {
                    val sent = System.currentTimeMillis()
                    out.write(packet { writeVarInt(DataOutputStream(this), 0x01); DataOutputStream(this).writeLong(sent) })
                    out.flush()
                    readVarInt(input); readVarInt(input); input.readLong()
                    latency = System.currentTimeMillis() - sent
                } catch (_: Exception) {
                }

                val players = json.optJSONObject("players")
                var icon: Bitmap? = null
                val fav = json.optString("favicon")
                if (fav.startsWith("data:image/png;base64,")) {
                    val bytes = Base64.decode(fav.removePrefix("data:image/png;base64,"), Base64.DEFAULT)
                    icon = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
                PingResult(
                    ok = true,
                    motd = flatten(json.opt("description")).replace(Regex("§."), "").trim(),
                    online = players?.optInt("online") ?: 0, max = players?.optInt("max") ?: 0,
                    version = json.optJSONObject("version")?.optString("name") ?: "",
                    latencyMs = latency, icon = icon
                )
            }
        } catch (e: Exception) {
            PingResult(ok = false, error = e.message ?: "Sin respuesta")
        }
    }
}
