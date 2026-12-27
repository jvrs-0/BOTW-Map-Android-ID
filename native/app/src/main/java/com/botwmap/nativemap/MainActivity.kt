package com.botwmap.nativemap

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var map: MapView
    @Volatile private var polling = false
    @Volatile private var token = ""

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        token = getSharedPreferences("p", MODE_PRIVATE).getString("token", "") ?: ""
        map = MapView(this)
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
        button("Token") { askToken() }
        setContentView(FrameLayout(this).apply {
            addView(map)
            addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM))
        })
        if (token.isEmpty()) askToken()
    }

    override fun onStart() {
        super.onStart()
        polling = true
        thread {
            val me = Thread.currentThread()
            poller = me
            while (polling && poller === me) {
                poll()
                Thread.sleep(250)
            }
        }
    }

    @Volatile private var poller: Thread? = null

    override fun onStop() {
        polling = false
        super.onStop()
    }

    private fun poll() {
        if (token.isEmpty()) return
        try {
            val c = URL("http://127.0.0.1:18880/v1/state.json?token=$token").openConnection() as HttpURLConnection
            c.connectTimeout = 500
            c.readTimeout = 500
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val p = j.optJSONObject("player") ?: return
            if (j.optString("status") != "ready" || p.isNull("x") || p.isNull("z")) return
            val x = p.getDouble("x").toFloat()
            val z = p.getDouble("z").toFloat()
            val heading = if (p.isNull("headingDegrees")) null else p.getDouble("headingDegrees").toFloat()
            runOnUiThread { map.setLink(x * 2 + 12000, z * 2 + 10000, heading) }
        } catch (e: Exception) {
            // Recomp tidak di depan atau token salah: posisi terakhir dipertahankan
        }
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
