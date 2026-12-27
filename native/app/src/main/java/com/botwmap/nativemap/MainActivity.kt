package com.botwmap.nativemap

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout

class MainActivity : Activity() {
    private lateinit var map: MapView
    private lateinit var poller: Poller
    private var token = ""

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        token = getSharedPreferences("p", MODE_PRIVATE).getString("token", "") ?: ""
        map = MapView(this)
        poller = Poller(this, map)
        val bar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun button(label: String, action: () -> Unit) = bar.addView(Button(this).apply {
            text = label
            setOnClickListener { action() }
        })
        button("+") { map.zoomBy(1.5f) }
        button("−") { map.zoomBy(1 / 1.5f) }
        button("⌂") { map.fit() }
        button("◎") { map.followLink() }
        button("Penanda") { map.toggleMarkers() }
        button("Overlay") { startOverlay() }
        button("Token") { askToken() }
        setContentView(FrameLayout(this).apply {
            addView(map)
            addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM))
        })
        if (token.isEmpty()) askToken()
    }

    override fun onStart() {
        super.onStart()
        poller.start()
    }

    override fun onStop() {
        poller.stop()
        super.onStop()
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        moveTaskToBack(true)
    }

    private fun askToken() {
        val input = EditText(this).apply { setText(token) }
        AlertDialog.Builder(this)
            .setTitle("Token Peta (32 karakter)")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                token = input.text.toString().trim()
                getSharedPreferences("p", MODE_PRIVATE).edit().putString("token", token).apply()
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
