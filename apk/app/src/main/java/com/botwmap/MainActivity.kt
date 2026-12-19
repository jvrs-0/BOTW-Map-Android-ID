package com.botwmap

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var web: WebView
    // Callback pemilih file dari <input type="file"> (Muat Save)
    private var fileCb: ValueCallback<Array<Uri>>? = null
    // Inset area notch (dp), dikirim ke halaman sebagai --cut-t/r/b/l
    private var cutT = 0; private var cutR = 0; private var cutB = 0; private var cutL = 0
    // Saat overlay aktif, WebView app dikosongkan begitu app ke latar (hindari dua halaman memantau posisi
    // dan dua suara navigasi sekaligus); dimuat ulang saat app dibuka lagi.
    private var blanked = false
    private var clearHistoryNext = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("p", MODE_PRIVATE)
        val serverOk = MapServer.start(this)
        setupFullscreen()
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#0B1020"))
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (clearHistoryNext && url != null && url.startsWith("http://127.0.0.1")) {
                    clearHistoryNext = false
                    view?.clearHistory()
                }
                pushInsets()
            }
            // Tautan luar (mis. GitHub di footer) dibuka di browser, bukan menimpa peta
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == "127.0.0.1") return false
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.toString()))) } catch (e: Exception) { }
                return true
            }
        }
        // Jembatan ke halaman: tombol putar layar (window.BotwNative.rotate). Harus dipasang sebelum loadUrl.
        web.addJavascriptInterface(NativeBridge(), "BotwNative")
        // Tanpa WebChromeClient, <input type="file"> di WebView tidak melakukan apa-apa (Muat Save mati)
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                // accept=".sav" bukan tipe MIME, jadi pakai */* supaya game_data.sav bisa dipilih
                val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                return try {
                    startActivityForResult(Intent.createChooser(pick, "Pilih game_data.sav"), REQ_FILE)
                    true
                } catch (e: Exception) {
                    fileCb = null
                    cb?.onReceiveValue(null)
                    false
                }
            }
        }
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
        web.loadUrl(APP_URL)
        if (prefs.getString("token", "").isNullOrEmpty()) askToken(prefs)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    override fun onStop() {
        super.onStop()
        if (OverlayService.running && ::web.isInitialized && !blanked) {
            blanked = true
            web.loadUrl("about:blank")
        }
    }

    override fun onStart() {
        super.onStart()
        if (blanked && ::web.isInitialized) {
            blanked = false
            clearHistoryNext = true
            web.loadUrl(APP_URL)
        }
    }

    /** Layar penuh: area notch dipakai, status bar + bar navigasi disembunyikan (muncul sebentar saat digesek dari tepi). */
    private fun setupFullscreen() {
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.parseColor("#0B1020")))
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        window.decorView.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 28) {
                val c = insets.displayCutout
                val d = resources.displayMetrics.density
                cutT = Math.round((c?.safeInsetTop ?: 0) / d)
                cutR = Math.round((c?.safeInsetRight ?: 0) / d)
                cutB = Math.round((c?.safeInsetBottom ?: 0) / d)
                cutL = Math.round((c?.safeInsetLeft ?: 0) / d)
                pushInsets()
            }
            v.onApplyWindowInsets(insets)
        }
        applyImmersive()
    }

    private fun applyImmersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    private fun pushInsets() {
        if (!::web.isInitialized) return
        val js = "(function(){var s=document.documentElement.style;" +
            "s.setProperty('--cut-t','${cutT}px');s.setProperty('--cut-r','${cutR}px');" +
            "s.setProperty('--cut-b','${cutB}px');s.setProperty('--cut-l','${cutL}px');})()"
        web.post { web.evaluateJavascript(js, null) }
    }

    /** Dipanggil dari JS (thread khusus WebView), jadi pindah ke thread UI dulu. */
    inner class NativeBridge {
        @JavascriptInterface
        fun rotate() {
            runOnUiThread {
                val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                requestedOrientation = if (land) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }

        @JavascriptInterface
        fun overlayRunning(): Boolean = OverlayService.running

        /** Menyalakan/mematikan overlay. Hasil: "on", "off", atau "perm" (izin tampil di atas aplikasi lain belum ada). */
        @JavascriptInterface
        fun overlayToggle(): String {
            if (OverlayService.running) {
                runOnUiThread { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
                return "off"
            }
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                runOnUiThread { openOverlayPermission() }
                return "perm"
            }
            runOnUiThread { startOverlay() }
            return "on"
        }
    }

    private fun openOverlayPermission() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            Toast.makeText(
                this, "Buka Pengaturan > Aplikasi > BOTW Map > Tampil di atas aplikasi lain", Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun startOverlay() {
        // Android 13+: tanpa izin notifikasi service tetap jalan, tapi notifikasi (tombol Tutup) tersembunyi
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
        try {
            val i = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Exception) {
            Toast.makeText(this, "Overlay gagal dimulai: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_FILE) {
            val r = if (resultCode == RESULT_OK && data != null)
                WebChromeClient.FileChooserParams.parseResult(resultCode, data) else null
            fileCb?.onReceiveValue(r)
            fileCb = null
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun askToken(prefs: SharedPreferences) {
        val et = EditText(this)
        et.hint = "Token 32 karakter"
        AlertDialog.Builder(this)
            .setTitle("Token Peta")
            .setMessage("Tempel token 32 karakter dari fitur peta di jam tangan (watch map) di Recomp.")
            .setView(et)
            .setCancelable(false)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putString("token", et.text.toString().trim()).apply()
                web.reload()
            }
            .show()
    }

    companion object {
        private const val REQ_FILE = 7701
        private const val REQ_NOTIF = 7703
        private const val APP_URL = "http://127.0.0.1:8766/app/index.html?follow=1"
    }
}
