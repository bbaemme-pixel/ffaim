package com.vanta.ffaim

import android.content.Context
import android.util.Log
import java.io.*

class RootBridge private constructor(
    private val proc: Process,
    private val w: BufferedWriter,
    private val r: BufferedReader,
) {
    private val lock = Any()

    fun call(cmd: String): String = synchronized(lock) {
        try { w.write(cmd); w.newLine(); w.flush(); r.readLine() ?: "ERR eof" }
        catch (e: IOException) { "ERR io" }
    }
    fun callMulti(cmd: String): List<String> = synchronized(lock) {
        try {
            w.write(cmd); w.newLine(); w.flush()
            val head = r.readLine() ?: return listOf("ERR eof")
            val n = head.toIntOrNull() ?: return listOf(head)
            val rows = ArrayList<String>(n)
            for (i in 0 until n) rows.add(r.readLine() ?: "-")
            rows
        } catch (e: IOException) { listOf("ERR io") }
    }
    fun close() { runCatching { call("quit"); proc.destroy() } }

    companion object {
        fun spawn(ctx: Context): RootBridge? {
            val bin = File(ctx.applicationInfo.nativeLibraryDir, "libmemtool.so")
            if (!bin.exists()) { Log.e("FFAIM", "libmemtool.so missing"); return null }
            val su = listOf("/system/bin/su","/system/xbin/su","/sbin/su","/debug_ramdisk/su","su")
                .firstOrNull { it == "su" || File(it).exists() } ?: return null
            return runCatching {
                val p = ProcessBuilder(su, "-c", bin.absolutePath).redirectErrorStream(true).start()
                val br = RootBridge(p, BufferedWriter(OutputStreamWriter(p.outputStream)),
                                       BufferedReader(InputStreamReader(p.inputStream)))
                if (br.call("pid com.dts.freefireth").startsWith("ERR")) { br.close(); null } else br
            }.getOrNull()
        }
    }
}
