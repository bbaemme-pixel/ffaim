package com.vanta.ffaim

import android.content.Context
import org.json.JSONObject
import java.io.File

data class Offsets(
    val buildId: String, val pkg: String, val lib: String,
    val plListOff: Long, val camPtrOff: Long, val camRotOff: Long,
    val posOff: Long, val teamOff: Long, val hpOff: Long,
) {
    val ready: Boolean get() = plListOff != 0L && camPtrOff != 0L && camRotOff != 0L
            && posOff != 0L && teamOff != 0L && hpOff != 0L
}

object Config {
    @Volatile var aimOn       = false
    @Volatile var mode: Mode  = Mode.SMOOTH
    @Volatile var part: Part  = Part.BODY
    @Volatile var fovDeg      = 8.0f
    @Volatile var smoothStep  = 0.14f
    @Volatile var humanizer   = true

    enum class Mode { ASSIST, SMOOTH, SILENT }
    enum class Part { BODY, HEAD }

    private fun hexOrDec(s: String): Long =
        if (s.startsWith("0x", ignoreCase = true)) s.substring(2).toLong(16)
        else s.toLongOrNull() ?: 0L

    fun loadOffsets(ctx: Context): Offsets? {
        val files = listOf(
            File(ctx.getExternalFilesDir(null), "ff_offsets.json"),
            File(ctx.filesDir, "ff_offsets.json"),
        )
        val txt = files.firstOrNull { it.exists() }?.readText()
            ?: runCatching { ctx.assets.open("ff_offsets.json").bufferedReader().readText() }.getOrNull()
            ?: return null
        return runCatching {
            val j = JSONObject(txt)
            Offsets(
                j.optString("build_id"), j.optString("pkg", "com.dts.freefireth"),
                j.optString("lib", "libil2cpp.so"),
                hexOrDec(j.optString("pl_list_off")),
                hexOrDec(j.optString("cam_ptr_off")),
                hexOrDec(j.optString("cam_rot_off")),
                hexOrDec(j.optString("entity_pos_off")),
                hexOrDec(j.optString("entity_team_off")),
                hexOrDec(j.optString("entity_hp_off")),
            )
        }.getOrNull()
    }
}

object ConfigHolder { @Volatile var offsets: Offsets? = null }
fun offsetsReady() = ConfigHolder.offsets?.ready == true
