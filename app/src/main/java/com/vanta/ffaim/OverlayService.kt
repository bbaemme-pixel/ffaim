package com.vanta.ffaim

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var fab: View? = null
    private var panel: View? = null
    private var root: RootBridge? = null
    private var mem: MemReader? = null
    private var aim: AimbotEngine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startFg()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ConfigHolder.offsets = Config.loadOffsets(this)
        root = RootBridge.spawn(this)
        val off = ConfigHolder.offsets
        if (root != null && off != null) {
            mem = MemReader(root!!, off)
            aim = AimbotEngine(mem!!, root!!)
        }
        addFab()
    }

    private fun startFg() {
        val chId = "ffaim.fg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel(chId, "System", NotificationManager.IMPORTANCE_MIN))
        }
        val n = NotificationCompat.Builder(this, chId)
            .setContentTitle("System").setContentText("running")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setPriority(NotificationCompat.PRIORITY_MIN).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            startForeground(7, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, n)
    }

    private fun params(drag: Boolean = false): WindowManager.LayoutParams {
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                or (if (drag) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0),
            PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.TOP or Gravity.START
        p.x = (resources.displayMetrics.widthPixels * 0.78f).toInt()
        p.y = (resources.displayMetrics.heightPixels * 0.30f).toInt()
        return p
    }

    private fun addFab() {
        val tv = TextView(this).apply {
            text = "◆"; setTextColor(Color.parseColor("#00E5FF")); textSize = 22f
            setPadding(28, 12, 28, 12)
            setBackgroundColor(Color.parseColor("#33000000"))
        }
        val p = params()
        var dX = 0; var dY = 0; var lX = 0; var lY = 0
        tv.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dX = p.x; dY = p.y; lX = e.rawX.toInt(); lY = e.rawY.toInt(); false }
                MotionEvent.ACTION_MOVE -> { p.x = dX + (e.rawX - lX).toInt(); p.y = dY + (e.rawY - lY).toInt(); wm.updateViewLayout(v, p); true }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(e.rawX - lX) < 8 && kotlin.math.abs(e.rawY - lY) < 8) togglePanel()
                    true
                }
                else -> false
            }
        }
        wm.addView(tv, p); fab = tv
    }

    private fun togglePanel() {
        panel?.let { wm.removeView(it); panel = null; return }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT)
        p.gravity = Gravity.CENTER

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E6101418"))
            setPadding(32, 24, 32, 24)
        }
        fun hdr(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.parseColor("#00E5FF")); textSize = 12f; setPadding(0, 10, 0, 4)
        }

        box.addView(Switch(this).apply {
            text = "AIMBOT"; setTextColor(Color.WHITE); isChecked = Config.aimOn
            setOnCheckedChangeListener { _, v -> Config.aimOn = v; if (v) aim?.start() else aim?.stop() }
        })

        box.addView(hdr("MODE"))
        val mg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf(Config.Mode.ASSIST to "Assist", Config.Mode.SMOOTH to "Smooth",
               Config.Mode.SILENT to "Silent⚠").forEach { (m, l) ->
            mg.addView(RadioButton(this).apply {
                text = l; setTextColor(Color.WHITE); isChecked = Config.mode == m
                setOnCheckedChangeListener { _, v -> if (v) Config.mode = m }
            })
        }
        box.addView(mg)

        box.addView(hdr("TARGET"))
        val pg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf(Config.Part.BODY to "Body(safe)", Config.Part.HEAD to "Head⚠").forEach { (pt, l) ->
            pg.addView(RadioButton(this).apply {
                text = l; setTextColor(Color.WHITE); isChecked = Config.part == pt
                setOnCheckedChangeListener { _, v -> if (v) Config.part = pt }
            })
        }
        box.addView(pg)

        box.addView(hdr("FOV° = ${Config.fovDeg.toInt()}"))
        box.addView(SeekBar(this).apply {
            max = 40; progress = Config.fovDeg.toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, pg: Int, f: Boolean) { Config.fovDeg = pg.coerceAtLeast(1).toFloat() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        box.addView(hdr("SMOOTH = %.2f".format(Config.smoothStep)))
        box.addView(SeekBar(this).apply {
            max = 40; progress = (Config.smoothStep * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, pr: Int, f: Boolean) { Config.smoothStep = pr.coerceAtLeast(5) / 100f }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        box.addView(Switch(this).apply {
            text = "Humanizer"; setTextColor(Color.WHITE); isChecked = Config.humanizer
            setOnCheckedChangeListener { _, v -> Config.humanizer = v }
        })

        box.addView(TextView(this).apply {
            text = if (ConfigHolder.offsets?.ready == true) "offsets: ${ConfigHolder.offsets?.buildId}" else "OFFSETS MISSING"
            setTextColor(if (ConfigHolder.offsets?.ready == true) Color.parseColor("#88FF88") else Color.parseColor("#FF5555"))
            textSize = 10f; setPadding(0, 10, 0, 0)
        })

        box.addView(Button(this).apply {
            text = "Respawn root"
            setOnClickListener {
                root?.close(); root = RootBridge.spawn(this@OverlayService)
                val off = ConfigHolder.offsets
                if (root != null && off != null) {
                    mem = MemReader(root!!, off); aim?.shutdown()
                    aim = AimbotEngine(mem!!, root!!)
                    if (Config.aimOn) aim?.start()
                }
            }
        })

        box.addView(Button(this).apply { text = "Close"; setOnClickListener { togglePanel() } })

        wm.addView(box, p); panel = box
    }

    override fun onDestroy() {
        runCatching { aim?.shutdown() }; runCatching { root?.close() }
        panel?.let { runCatching { wm.removeView(it) } }
        fab?.let { runCatching { wm.removeView(it) } }
        super.onDestroy()
    }
}
