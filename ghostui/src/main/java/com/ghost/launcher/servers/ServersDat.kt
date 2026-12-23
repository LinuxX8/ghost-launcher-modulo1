package com.ghost.launcher.servers

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Lector y escritor mínimo de NBT sin comprimir, suficiente para servers.dat. */
private class NbtList(val type: Int, val items: MutableList<Any>)
private class NbtCompound(val map: LinkedHashMap<String, Pair<Int, Any>> = LinkedHashMap())

private fun readPayload(type: Int, i: DataInputStream): Any = when (type) {
    1 -> i.readByte()
    2 -> i.readShort()
    3 -> i.readInt()
    4 -> i.readLong()
    5 -> i.readFloat()
    6 -> i.readDouble()
    7 -> ByteArray(i.readInt()).also { i.readFully(it) }
    8 -> i.readUTF()
    9 -> {
        val t = i.readUnsignedByte()
        val n = i.readInt()
        NbtList(t, MutableList(n) { readPayload(t, i) })
    }
    10 -> {
        val c = NbtCompound()
        while (true) {
            val t = i.readUnsignedByte()
            if (t == 0) break
            val name = i.readUTF()
            c.map[name] = t to readPayload(t, i)
        }
        c
    }
    11 -> IntArray(i.readInt()) { i.readInt() }
    12 -> LongArray(i.readInt()) { i.readLong() }
    else -> throw java.io.IOException("Etiqueta NBT desconocida: $type")
}

private fun writePayload(type: Int, v: Any, o: DataOutputStream) {
    when (type) {
        1 -> o.writeByte((v as Byte).toInt())
        2 -> o.writeShort((v as Short).toInt())
        3 -> o.writeInt(v as Int)
        4 -> o.writeLong(v as Long)
        5 -> o.writeFloat(v as Float)
        6 -> o.writeDouble(v as Double)
        7 -> { val b = v as ByteArray; o.writeInt(b.size); o.write(b) }
        8 -> o.writeUTF(v as String)
        9 -> {
            val l = v as NbtList
            o.writeByte(l.type); o.writeInt(l.items.size)
            l.items.forEach { writePayload(l.type, it, o) }
        }
        10 -> {
            val c = v as NbtCompound
            c.map.forEach { (name, tv) -> o.writeByte(tv.first); o.writeUTF(name); writePayload(tv.first, tv.second, o) }
            o.writeByte(0)
        }
        11 -> { val a = v as IntArray; o.writeInt(a.size); a.forEach { o.writeInt(it) } }
        12 -> { val a = v as LongArray; o.writeInt(a.size); a.forEach { o.writeLong(it) } }
    }
}

object ServersDat {
    /**
     * Añade los servidores a la lista del juego (servers.dat del perfil) SIN borrar los que ya hay:
     * se conserva todo el contenido anterior, se omiten los repetidos y se guarda una copia servers.dat.bak.
     * Devuelve cuántos servidores nuevos se añadieron.
     */
    fun addTo(instanceDir: File, servers: List<Server>): Int {
        val f = File(instanceDir, "servers.dat")
        val root: NbtCompound
        if (f.exists() && f.length() > 0) {
            val data = f.readBytes()
            val i = DataInputStream(ByteArrayInputStream(data))
            if (i.readUnsignedByte() != 10) throw java.io.IOException("servers.dat no tiene el formato esperado")
            i.readUTF()
            root = readPayload(10, i) as NbtCompound
            f.copyTo(File(instanceDir, "servers.dat.bak"), overwrite = true)
        } else {
            root = NbtCompound()
        }
        val existing = root.map["servers"]
        val list: NbtList = if (existing != null && existing.first == 9) existing.second as NbtList else NbtList(10, mutableListOf())
        val ips = list.items.mapNotNull { ((it as? NbtCompound)?.map?.get("ip")?.second as? String) }.toMutableSet()
        var added = 0
        for (s in servers) {
            if (s.address in ips) continue
            val c = NbtCompound()
            c.map["name"] = 8 to s.name
            c.map["ip"] = 8 to s.address
            list.items.add(c)
            ips += s.address
            added++
        }
        // Si la lista estaba vacía y de otro tipo, se fija el tipo compuesto
        val fixed = if (list.type == 10) list else NbtList(10, list.items)
        root.map["servers"] = 9 to fixed
        val bos = ByteArrayOutputStream()
        val o = DataOutputStream(bos)
        o.writeByte(10); o.writeUTF("")
        writePayload(10, root, o)
        instanceDir.mkdirs()
        f.writeBytes(bos.toByteArray())
        return added
    }
}
