package com.botwmap.nativemap

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class Poller(private val context: Context, private val map: MapView, private val interval: Long = 250) {
    @Volatile private var current: Thread? = null

    var onStatus: (Boolean) -> Unit = {}
    private var live = false
    // bukan map.post: peta yang sedang dilepas (gelembung) menahan antreannya
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun report(now: Boolean) {
        if (now != live) { live = now; main.post { onStatus(now) } }
    }

    fun start() {
        val t = thread(start = false) {
            val me = Thread.currentThread()
            while (current === me) {
                poll()
                Thread.sleep(interval)
            }
        }
        current = t
        t.start()
    }

    fun stop() { current = null }

    private fun poll() {
        val token = context.getSharedPreferences("p", Context.MODE_PRIVATE).getString("token", "").orEmpty()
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
            report(true)
            main.post { map.setLink(x * 2 + 12000, z * 2 + 10000) }
        } catch (e: Exception) {
            report(false)
            // Recomp tidak di depan atau token salah: posisi terakhir dipertahankan
        }
    }
}
