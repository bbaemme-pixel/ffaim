package com.vanta.ffaim

import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)
data class Entity(val pos: Vec3, val team: Int, val hp: Float)

class MemReader(private val root: RootBridge, private val off: Offsets) {
    @Volatile var pid = -1; private set
    @Volatile var base = 0L; private set

    fun refresh(): Boolean {
        val p = root.call("pid ${off.pkg}").trim().toIntOrNull() ?: -1
        if (p <= 0) { pid = -1; base = 0; return false }
        val b = root.call("base $p ${off.lib}").trim().toLongOrNull() ?: 0L
        if (b == 0L) return false
        pid = p; base = b; return true
    }

    fun readLocal(): Triple<Vec3, Int, Float>? {
        if (pid <= 0 || base == 0L) return null
        val s = root.call("local $pid $base ${off.plListOff} ${off.posOff} ${off.teamOff} ${off.hpOff}").trim()
        if (s.startsWith("ERR")) return null
        val p = s.split(" "); if (p.size < 5) return null
        return Triple(Vec3(p[0].toFloat(), p[1].toFloat(), p[2].toFloat()), p[3].toInt(), p[4].toFloat())
    }

    fun readEntities(max: Int = 96): List<Entity> {
        if (pid <= 0 || base == 0L) return emptyList()
        val rows = root.callMulti("entities $pid $base ${off.plListOff} ${off.posOff} ${off.teamOff} ${off.hpOff} $max")
        val out = ArrayList<Entity>(rows.size)
        for (r in rows) {
            if (r == "-" || r.startsWith("ERR")) continue
            val p = r.split(" "); if (p.size < 5) continue
            out.add(Entity(Vec3(p[0].toFloat(), p[1].toFloat(), p[2].toFloat()), p[3].toInt(), p[4].toFloat()))
        }
        return out
    }

    fun readCamQuat(): FloatArray? {
        if (pid <= 0 || base == 0L) return null
        val s = root.call("camq $pid $base ${off.camPtrOff} ${off.camRotOff}").trim()
        if (s.startsWith("ERR")) return null
        val p = s.split(" "); if (p.size < 4) return null
        return floatArrayOf(p[0].toFloat(), p[1].toFloat(), p[2].toFloat(), p[3].toFloat())
    }

    fun writeCamQuat(w: Float, x: Float, y: Float, z: Float): Boolean {
        if (pid <= 0 || base == 0L) return false
        val camPtr = root.call("r64 $pid ${base + off.camPtrOff}").trim().toLongOrNull() ?: return false
        if (camPtr == 0L) return false
        return root.call("wquat $pid ${camPtr + off.camRotOff} $w $x $y $z").trim() == "OK"
    }
}
