package com.example.autodraw

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        val p = (24 * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(p, p * 2, p, p)
        }
        val sw = Switch(this).apply {
            text = "Floating icon  ON / OFF"
            textSize = 20f
            isChecked = OverlayService.instance != null
        }
        val acc = Button(this).apply {
            text = "Accessibility ON korun (draw er jonno)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        sw.setOnCheckedChangeListener { _, on ->
            if (on) {
                if (!Settings.canDrawOverlays(this)) {
                    sw.isChecked = false
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    startForegroundService(Intent(this, OverlayService::class.java))
                }
            } else {
                stopService(Intent(this, OverlayService::class.java))
            }
        }
        root.addView(sw)
        root.addView(acc)
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }
}
