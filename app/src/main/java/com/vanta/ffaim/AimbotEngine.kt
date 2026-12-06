package com.vanta.ffaim

import android.util.Log
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.random.Random

class AimbotEngine(private val mem: MemReader, private val root: RootBridge) {
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val rng = Random(System.nanoTime())
    private var lastWriteNs = 0L

    fun start() { if (job?.isActive == true) return; job = scope.launch { loop() } }
    fun stop()  { job?.cancel(); job = null }
    fun shutdown() { scope.cancel(); stop() }

    private suspend fun loop() {
        while (currentCoroutineContext().isActive) {
            try {
                if (!Config.aimOn || !offsetsReady()) { delay(120); continue }
                if (mem.pid <= 0 || mem.base == 0L) { if (!mem.refresh()) { delay(500); continue } }
                tick()
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) { Log.w("FFAIM", "tick: ${e.message}"); delay(250) }
            delay((16L + if (Config.humanizer) rng.nextLong(-3, 5) else 0).coerceAtLeast(8))
        }
    }

    private suspend fun tick() {
        val (myPos, myTeam, myHp) = mem.readLocal() ?: return
        if (myHp <= 0f) return
        val camQ = mem.readCamQuat() ?: return
        val lookDir = fwd(camQ[0], camQ[1], camQ[2], camQ[3])
        val maxFovCos = cos(Math.toRadians(Config.fovDeg.toDouble()).toFloat())

        val best = mem.readEntities().asSequence()
            .filter { it.team != myTeam && it.hp > 1f }
            .map { e ->
                val dx = e.pos.x - myPos.x; val dy = e.pos.y - myPos.y; val dz = e.pos.z - myPos.z
                val d = sqrt(dx*dx + dy*dy + dz*dz)
                if (d < 0.5f || d > 250f) null
                else {
                    val dot = (dx*lookDir.x + dy*lookDir.y + dz*lookDir.z) / d
                    if (dot < maxFovCos) null else Triple(e, d + (1f - dot) * 100f, dot)
                }
            }
            .filterNotNull()
            .minByOrNull { it.second } ?: return

        val target = best.first
        val yOff = if (Config.part == Config.Part.BODY) -0.35f else 0f
        val aimPt = Vec3(target.pos.x, target.pos.y + yOff, target.pos.z)
        val desired = lookAt(myPos, aimPt) ?: return

        if (Config.humanizer && rng.nextFloat() < 0.03f) return
        val step = Config.smoothStep * (if (Config.humanizer) 0.75f + rng.nextFloat() * 0.5f else 1f)
        val jitDeg = if (Config.humanizer) rng.nextFloat() * 0.12f - 0.06f else 0f
        val desiredJ = jitterYaw(desired, jitDeg)
        val mixed = slerp(camQ, desiredJ, step.coerceIn(0.02f, 0.9f))

        val now = System.nanoTime()
        if (now - lastWriteNs < 15_000_000L) return
        lastWriteNs = now

        if (Config.mode == Config.Mode.SILENT) mem.writeCamQuat(desiredJ[0], desiredJ[1], desiredJ[2], desiredJ[3])
        else mem.writeCamQuat(mixed[0], mixed[1], mixed[2], mixed[3])
    }

    private fun fwd(w: Float, x: Float, y: Float, z: Float): Vec3 =
        Vec3(2f*(x*z+w*y), 2f*(y*z-w*x), 1f - 2f*(x*x+y*y))

    private fun lookAt(from: Vec3, to: Vec3): FloatArray? {
        val dx = to.x - from.x; val dy = to.y - from.y; val dz = to.z - from.z
        val yaw = atan2(dx, dz); val pitch = atan2(dy, sqrt(dx*dx + dz*dz))
        val cy = cos(yaw/2); val sy = sin(yaw/2)
        val cp = cos(pitch/2); val sp = sin(pitch/2)
        return floatArrayOf(cp*cy, sp*cy, -sp*sy, cp*sy)
    }

    private fun jitterYaw(q: FloatArray, deg: Float): FloatArray {
        if (deg == 0f) return q.copyOf()
        val rad = Math.toRadians(deg.toDouble()).toFloat()
        val j = floatArrayOf(cos(rad/2), 0f, sin(rad/2), 0f)
        return qmul(q, j)
    }

    private fun qmul(a: FloatArray, b: FloatArray): FloatArray {
        val (aw, ax, ay, az) = a; val (bw, bx, by, bz) = b
        return floatArrayOf(
            aw*bw - ax*bx - ay*by - az*bz,
            aw*bx + ax*bw + ay*bz - az*by,
            aw*by - ax*bz + ay*bw + az*bx,
            aw*bz + ax*by - ay*bx + az*bw,
        )
    }

    private fun slerp(q0: FloatArray, q1: FloatArray, t: Float): FloatArray {
        var d = q0[0]*q1[0]+q0[1]*q1[1]+q0[2]*q1[2]+q0[3]*q1[3]
        val q1c = q1.copyOf()
        if (d < 0f) { for (i in 0..3) q1c[i] = -q1c[i]; d = -d }
        if (d > 0.9995f) {
            val r = FloatArray(4); for (i in 0..3) r[i] = q0[i] + (q1c[i]-q0[i])*t
            return norm(r)
        }
        val th0 = acos(d.coerceIn(-1f, 1f)); val th = th0 * t
        val s1 = sin(th) / sin(th0); val s0 = cos(th) - d * s1
        val r = FloatArray(4); for (i in 0..3) r[i] = q0[i]*s0 + q1c[i]*s1
        return norm(r)
    }
    private fun norm(q: FloatArray): FloatArray {
        val n = sqrt(q[0]*q[0]+q[1]*q[1]+q[2]*q[2]+q[3]*q[3]).coerceAtLeast(1e-6f)
        return floatArrayOf(q[0]/n, q[1]/n, q[2]/n, q[3]/n)
    }
}
