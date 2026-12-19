package com.botwmap

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.os.Bundle
import android.os.SystemClock
import android.webkit.WebView
import android.widget.EditText
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("p", MODE_PRIVATE)
        val serverOk = startServer(prefs)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        if (!serverOk) {
            // Port 8766 dipakai aplikasi lain (mis. Termux): tampilkan pesan, bukan layar putih
            web.loadDataWithBaseURL(
                null,
                "<body style='background:#101418;color:#e8f0e4;font:16px sans-serif;padding:24px'>" +
                    "<h3>Port 8766 sedang dipakai</h3>" +
                    "<p>Matikan aplikasi lain yang memakai port itu (mis. Termux / bridge.py), " +
                    "lalu buka ulang BOTW Map.</p></body>",
                "text/html", "utf-8", null
            )
            return
        }
        web.loadUrl("http://127.0.0.1:8766/app/index.html?follow=1")
        if (prefs.getString("token", "").isNullOrEmpty()) askToken(prefs)
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun askToken(prefs: SharedPreferences) {
        val et = EditText(this)
        et.hint = "Token 32 karakter"
        AlertDialog.Builder(this)
            .setTitle("Token Mapa no relogio")
            .setView(et)
            .setCancelable(false)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putString("token", et.text.toString().trim()).apply()
                web.reload()
            }
            .show()
    }

    /** Bind port secara sinkron supaya halaman baru dimuat setelah server siap. */
    private fun startServer(prefs: SharedPreferences): Boolean {
        if (started) return true
        val ss = try {
            ServerSocket(8766, 50, InetAddress.getByName("127.0.0.1"))
        } catch (e: Exception) {
            return false
        }
        started = true
        thread {
            while (true) {
                try {
                    val s = ss.accept()
                    thread { try { handle(s, prefs) } catch (e: Exception) { } }
                } catch (e: Exception) {
                    if (ss.isClosed) break
                }
            }
        }
        return true
    }

    private fun handle(s: Socket, prefs: SharedPreferences) {
        s.use {
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val out = BufferedOutputStream(s.getOutputStream())
            val line = reader.readLine() ?: return
            while (true) {
                val h = reader.readLine()
                if (h == null || h.isEmpty()) break
            }
            val parts = line.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = URLDecoder.decode(parts[1].substringBefore("?"), "UTF-8")
            when {
                method == "OPTIONS" -> send(out, 204, "application/json", "{}".toByteArray())
                path == "/pos" ->
                    send(out, 200, "application/json", pos(prefs.getString("token", "") ?: "").toByteArray())
                path == "/ui-prefs" || path == "/config" || path == "/target" ->
                    send(out, 200, "application/json", "{\"ok\":true,\"uiPrefsGen\":0}".toByteArray())
                method != "GET" -> send(out, 200, "application/json", "{\"ok\":true}".toByteArray())
                else -> {
                    var name = if (path == "/") "app/index.html" else path.trimStart('/')
                    if (name.endsWith("/")) name += "index.html"
                    try {
                        assets.open(name).use { ins ->
                            head(out, 200, mime(name), -1)
                            ins.copyTo(out)
                        }
                    } catch (e: IOException) {
                        send(out, 404, "text/plain", "not found".toByteArray())
                    }
                }
            }
            out.flush()
        }
    }

    private fun head(out: BufferedOutputStream, code: Int, type: String, len: Int) {
        val sb = StringBuilder("HTTP/1.1 $code OK\r\nContent-Type: $type\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\n")
        sb.append("Access-Control-Allow-Private-Network: true\r\nConnection: close\r\n")
        if (len >= 0) sb.append("Content-Length: $len\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray())
    }

    private fun send(out: BufferedOutputStream, code: Int, type: String, body: ByteArray) {
        head(out, code, type, body.size)
        out.write(body)
    }

    private fun mime(n: String): String = when (n.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html; charset=utf-8"
        "js" -> "text/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        else -> "application/octet-stream"
    }

    /* ---------------- /pos ----------------
     * - Balasan Recomp di-cache CACHE_MS (peta memanggil /pos ~12x/detik, POLL_MS = 80).
     * - Saat status bukan "ready" (interior / unavailable) tapi Recomp masih terjangkau:
     *   balas ok:true dengan posisi terakhir dan verified:false, supaya polling peta
     *   tidak berhenti (peta menghentikan polling setelah 3x ok:false berturut-turut).
     * - Saat Recomp tak terjangkau: posisi terakhir dipertahankan paling lama OFFLINE_KEEP_MS,
     *   setelah itu ok:false.
     * - headingDegrees null tidak lagi membuat seluruh balasan gagal (NaN di JSONObject melempar).
     */
    private fun pos(token: String): String = synchronized(lock) {
        val now = SystemClock.elapsedRealtime()
        if (cacheBody != null && cacheToken == token && now - cacheAt < CACHE_MS) {
            return cacheBody!!
        }
        val body = fetchPos(token, now)
        cacheBody = body
        cacheToken = token
        cacheAt = SystemClock.elapsedRealtime()
        body
    }

    private fun fetchPos(token: String, now: Long): String {
        if (token.isEmpty()) return NOT_READY
        var reachable = false
        try {
            val c = URL("http://127.0.0.1:18880/v1/state.json?token=$token")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 800
            c.readTimeout = 800
            val txt = try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
            val j = JSONObject(txt)
            reachable = true
            lastReachableAt = now
            val p = j.optJSONObject("player")
            if (j.optString("status") == "ready" && p != null && !p.isNull("x") && !p.isNull("z")) {
                val hd = if (p.isNull("headingDegrees")) Double.NaN else p.optDouble("headingDegrees")
                lastX = p.getDouble("x")
                lastY = if (p.isNull("y")) 0.0 else p.optDouble("y", 0.0)
                lastZ = p.getDouble("z")
                lastHeading = hd
                lastGoodAt = now
                hasLast = true
                return build(verified = true)
            }
        } catch (e: Exception) {
            // jatuh ke logika posisi terakhir di bawah
        }
        if (!hasLast) return NOT_READY
        // Recomp terjangkau tapi bukan "ready" (shrine / loading): pertahankan tanpa batas.
        // Recomp tak terjangkau: pertahankan OFFLINE_KEEP_MS sejak terakhir terjangkau.
        if (!reachable && now - lastReachableAt > OFFLINE_KEEP_MS) return NOT_READY
        return build(verified = false)
    }

    private fun build(verified: Boolean): String {
        val o = JSONObject()
        o.put("app", "xnavi").put("ok", true).put("verified", verified).put("hasCam", false)
        o.put("gx", lastX).put("gy", lastY).put("gz", lastZ)
        o.put("mx", lastX * 2 + 12000).put("my", lastZ * 2 + 10000)
        if (!lastHeading.isNaN()) o.put("rawHeading", lastHeading)
        if (!verified) o.put("stale", true)
        return o.toString()
    }

    companion object {
        @Volatile var started = false

        private const val CACHE_MS = 250L
        private const val OFFLINE_KEEP_MS = 60_000L
        private const val NOT_READY = "{\"app\":\"xnavi\",\"ok\":false,\"verified\":false}"

        private val lock = Any()
        private var cacheBody: String? = null
        private var cacheToken = ""
        private var cacheAt = 0L
        private var hasLast = false
        private var lastX = 0.0
        private var lastY = 0.0
        private var lastZ = 0.0
        private var lastHeading = Double.NaN
        private var lastGoodAt = 0L
        private var lastReachableAt = 0L
    }
}
