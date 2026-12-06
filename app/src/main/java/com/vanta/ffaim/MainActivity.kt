package com.vanta.ffaim

import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48)
        }
        box.addView(TextView(this).apply {
            text = "FFAIM-ROOT\n1) izinkan overlay\n2) root Magisk\n3) taruh ff_offsets.json\n4) start Service"
            textSize = 15f; setPadding(0, 0, 0, 32)
        })
        box.addView(Button(this).apply {
            text = "Izin overlay"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        })
        box.addView(Button(this).apply {
            text = "Start Service"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Overlay belum diizinkan", Toast.LENGTH_SHORT).show(); return@setOnClickListener
                }
                startForegroundService(Intent(this@MainActivity, OverlayService::class.java))
                Toast.makeText(this@MainActivity, "running", Toast.LENGTH_SHORT).show()
            }
        })
        box.addView(Button(this).apply { text = "Stop"; setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) } })
        setContentView(box)
    }
}
