package com.botwmap

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Overlay peta (prototipe): gelembung bulat melayang di atas game; ketuk = buka panel peta.
 * Berjalan sebagai foreground service. Dimatikan secara default, dinyalakan dari Pengaturan di app.
 *
 * Untuk uji FPS: ukuran panel (S/M/L) dan batas frame gambar (15/30/60) bisa diganti dari header
 * panel. Saat panel diciutkan jadi gelembung, WebView terlepas dari jendela sehingga tidak menggambar.
 */
class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var ui: Context
    private lateinit var bubbleLp: WindowManager.LayoutParams
    private lateinit var panelLp: WindowManager.LayoutParams
    private var web: WebView? = null
    private var bubble: FrameLayout? = null
    private var panel: LinearLayout? = null
    private var bubbleShown = false
    private var panelShown = false
    private var sizeIdx = 1
    private var fpsIdx = 1
    private var keyboardOn = false
    private var tvSize: TextView? = null
    private var tvFps: TextView? = null
    private var tvKb: TextView? = null
    internal var fileCb: ValueCallback<Array<Uri>>? = null
    private val prefs by lazy { getSharedPreferences("ov", Context.MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ui = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)
        sizeIdx = prefs.getInt("size", 1).coerceIn(0, SIZE_NAMES.size - 1)
        fpsIdx = prefs.getInt("fps", 1).coerceIn(0, FPS_OPTS.size - 1)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            return START_NOT_STICKY
        }
        // Wajib dipanggil cepat setelah startForegroundService
        startAsForeground()
        if (web == null) {
            if (!Settings.canDrawOverlays(this)) {
                toast("Izin \"Tampil di atas aplikasi lain\" belum diberikan")
                shutdown()
                return START_NOT_STICKY
            }
            if (!MapServer.start(this)) {
                toast("Port 8766 sedang dipakai aplikasi lain")
                shutdown()
                return START_NOT_STICKY
            }
            try {
                build()
                showBubble()
            } catch (e: Exception) {
                toast("Overlay gagal dimulai: ${e.message}")
                shutdown()
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (web == null) return
        applySize()
        val b = bubble
        if (b != null && bubbleShown) {
            clamp(bubbleLp, bubbleLp.width, bubbleLp.height)
            try { wm.updateViewLayout(b, bubbleLp) } catch (e: Exception) { }
        }
    }

    override fun onDestroy() {
        cleanup()
        running = false
        instance = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- notifikasi

    @Suppress("DEPRECATION")
    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Overlay peta", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), flags
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle("BOTW Map")
            .setContentText("Overlay peta aktif. Ketuk untuk membuka aplikasi.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Tutup", stop)
        val n = b.build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun shutdown() {
        cleanup()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanup() {
        bubble?.let { if (bubbleShown) try { wm.removeView(it) } catch (e: Exception) { } }
        panel?.let { if (panelShown) try { wm.removeView(it) } catch (e: Exception) { } }
        bubbleShown = false
        panelShown = false
        web?.let { w ->
            (w.parent as? ViewGroup)?.removeView(w)
            w.stopLoading()
            w.destroy()
        }
        web = null
        panel = null
        bubble = null
        fileCb?.onReceiveValue(null)
        fileCb = null
    }

    // ---------------------------------------------------------------- tampilan

    @SuppressLint("SetJavaScriptEnabled")
    private fun build() {
        val w = WebView(ui)
        w.setBackgroundColor(Color.parseColor("#0B1020"))
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        // Suara navigasi harus bisa bunyi tanpa menyentuh panel saat main
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) { applyFps() }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == "127.0.0.1") return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.toString())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) { }
                return true
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                return try {
                    // Pemilih file tidak bisa dibuka dari service: pakai Activity transparan
                    startActivity(Intent(this@OverlayService, FilePickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                } catch (e: Exception) {
                    fileCb = null
                    cb?.onReceiveValue(null)
                    false
                }
            }
        }
        web = w

        // Header panel: judul (pegangan geser) + tombol
        val header = LinearLayout(ui)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setBackgroundColor(Color.parseColor("#101A33"))
        val title = TextView(ui)
        title.text = "BOTW Map"
        title.setTextColor(Color.parseColor("#93A4C4"))
        title.textSize = 12f
        title.gravity = Gravity.CENTER_VERTICAL
        title.setPadding(dp(10), 0, dp(6), 0)
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        tvSize = hdrBtn(SIZE_NAMES[sizeIdx]) { cycleSize() }
        tvFps = hdrBtn("${FPS_OPTS[fpsIdx]}fps") { cycleFps() }
        tvKb = hdrBtn("Aa") { toggleKeyboard() }
        val tvMin = hdrBtn("\u2013") { collapse() }
        val tvClose = hdrBtn("\u00D7") { shutdown() }
        for (t in listOf(tvSize!!, tvFps!!, tvKb!!, tvMin, tvClose)) {
            header.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        val p = LinearLayout(ui)
        p.orientation = LinearLayout.VERTICAL
        val pbg = GradientDrawable()
        pbg.setColor(Color.parseColor("#0B1020"))
        pbg.setStroke(dp(1), Color.parseColor("#2A5F73"))
        p.background = pbg
        p.setPadding(dp(1), dp(1), dp(1), dp(1))
        p.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)))
        p.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        panel = p
        panelLp = newLp(dp(300), dp(200), false)
        panelLp.x = prefs.getInt("px", -1)
        panelLp.y = prefs.getInt("py", dp(8))
        drag(title, p, panelLp, null)

        // Gelembung
        val b = FrameLayout(ui)
        val bbg = GradientDrawable()
        bbg.shape = GradientDrawable.OVAL
        bbg.setColor(Color.parseColor("#0B1020"))
        bbg.setStroke(dp(2), Color.parseColor("#3DD6F5"))
        b.background = bbg
        val iv = ImageView(ui)
        iv.setImageResource(R.drawable.ic_launcher_foreground)
        iv.scaleX = 1.5f
        iv.scaleY = 1.5f
        b.addView(iv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        bubble = b
        val bs = dp(BUBBLE_DP)
        bubbleLp = newLp(bs, bs, false)
        val (sw, _) = screenSize()
        bubbleLp.x = prefs.getInt("bx", sw - bs - dp(8))
        bubbleLp.y = prefs.getInt("by", dp(120))
        drag(b, b, bubbleLp) { showPanel() }

        w.loadUrl(APP_URL)
    }

    private fun showBubble() {
        val b = bubble ?: return
        if (bubbleShown) return
        clamp(bubbleLp, bubbleLp.width, bubbleLp.height)
        try {
            wm.addView(b, bubbleLp)
            bubbleShown = true
        } catch (e: Exception) {
            toast("Overlay gagal: ${e.message}")
            shutdown()
        }
    }

    private fun hideBubble() {
        val b = bubble ?: return
        if (!bubbleShown) return
        try { wm.removeView(b) } catch (e: Exception) { }
        bubbleShown = false
    }

    private fun showPanel() {
        val p = panel ?: return
        if (panelShown) return
        hideBubble()
        applySize()
        try {
            wm.addView(p, panelLp)
            panelShown = true
        } catch (e: Exception) {
            toast("Overlay gagal: ${e.message}")
            shutdown()
            return
        }
        applyFps()
    }

    /** Panel dilepas dari jendela (WebView berhenti menggambar), tinggal gelembung. */
    private fun collapse() {
        val p = panel ?: return
        if (panelShown) {
            try { wm.removeView(p) } catch (e: Exception) { }
            panelShown = false
        }
        if (keyboardOn) setKeyboard(false)
        showBubble()
    }

    private fun applySize() {
        if (panel == null) return
        val (sw, sh) = screenSize()
        val f = SIZE_FRAC[sizeIdx]
        panelLp.width = minOf(sw, maxOf((sw * f[0]).toInt(), dp(260)))
        panelLp.height = minOf(sh, maxOf((sh * f[1]).toInt(), dp(180)))
        if (panelLp.x < 0) panelLp.x = sw - panelLp.width - dp(8)
        clamp(panelLp, panelLp.width, panelLp.height)
        val p = panel
        if (panelShown && p != null) {
            try { wm.updateViewLayout(p, panelLp) } catch (e: Exception) { }
        }
    }

    private fun cycleSize() {
        sizeIdx = (sizeIdx + 1) % SIZE_NAMES.size
        prefs.edit().putInt("size", sizeIdx).apply()
        tvSize?.text = SIZE_NAMES[sizeIdx]
        applySize()
    }

    private fun cycleFps() {
        fpsIdx = (fpsIdx + 1) % FPS_OPTS.size
        prefs.edit().putInt("fps", fpsIdx).apply()
        tvFps?.text = "${FPS_OPTS[fpsIdx]}fps"
        applyFps()
    }

    private fun applyFps() {
        web?.evaluateJavascript(FPS_JS.replace("__FPS__", FPS_OPTS[fpsIdx].toString()), null)
    }

    /** Default panel tidak fokus supaya game tetap menerima input; "Aa" memberi fokus agar keyboard bisa muncul. */
    private fun toggleKeyboard() = setKeyboard(!keyboardOn)

    private fun setKeyboard(on: Boolean) {
        keyboardOn = on
        tvKb?.setTextColor(Color.parseColor(if (on) "#F2C94C" else "#3DD6F5"))
        val p = panel ?: return
        val nf = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        panelLp.flags = if (on) panelLp.flags and nf.inv() else panelLp.flags or nf
        panelLp.softInputMode = if (on) WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
            else WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        if (panelShown) {
            try { wm.updateViewLayout(p, panelLp) } catch (e: Exception) { }
            val w = web
            if (on) {
                w?.requestFocus()
            } else if (w != null) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(w.windowToken, 0)
            }
        }
    }

    // ---------------------------------------------------------------- bantu

    @Suppress("DEPRECATION")
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

    private fun newLp(w: Int, h: Int, focusable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val lp = WindowManager.LayoutParams(w, h, overlayType(), flags, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        return lp
    }

    private fun hdrBtn(label: String, onClick: () -> Unit): TextView {
        val t = TextView(ui)
        t.text = label
        t.setTextColor(Color.parseColor("#3DD6F5"))
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.minWidth = dp(34)
        t.setPadding(dp(7), 0, dp(7), 0)
        t.setOnClickListener { onClick() }
        return t
    }

    /** Geser jendela lewat [handle]; ketukan tanpa geser memanggil [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun drag(handle: View, view: View, lp: WindowManager.LayoutParams, onTap: (() -> Unit)?) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - sx
                    val dy = e.rawY - sy
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) moved = true
                    if (moved) {
                        lp.x = ox + dx.toInt()
                        lp.y = oy + dy.toInt()
                        clamp(lp, if (lp.width > 0) lp.width else view.width, if (lp.height > 0) lp.height else view.height)
                        try { wm.updateViewLayout(view, lp) } catch (ex: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap?.invoke() else savePos()
                }
            }
            true
        }
    }

    private fun savePos() {
        val ed = prefs.edit()
        if (::bubbleLp.isInitialized) ed.putInt("bx", bubbleLp.x).putInt("by", bubbleLp.y)
        if (::panelLp.isInitialized) ed.putInt("px", panelLp.x).putInt("py", panelLp.y)
        ed.apply()
    }

    private fun clamp(lp: WindowManager.LayoutParams, w: Int, h: Int) {
        val (sw, sh) = screenSize()
        lp.x = lp.x.coerceIn(0, maxOf(0, sw - w))
        lp.y = lp.y.coerceIn(0, maxOf(0, sh - h))
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val dm = DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(dm)
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val ACTION_STOP = "com.botwmap.OVERLAY_STOP"
        private const val CHANNEL = "overlay"
        private const val NOTIF_ID = 8766
        private const val BUBBLE_DP = 52
        private const val APP_URL = "http://127.0.0.1:8766/app/index.html?follow=1"
        private val SIZE_NAMES = arrayOf("S", "M", "L")
        private val SIZE_FRAC = arrayOf(
            floatArrayOf(0.38f, 0.45f), floatArrayOf(0.52f, 0.62f), floatArrayOf(0.72f, 0.82f)
        )
        private val FPS_OPTS = intArrayOf(15, 30, 60)

        /**
         * Pembatas frame gambar: requestAnimationFrame dijadwal ulang agar callback jalan paling sering
         * N kali per detik. Dipasang sesudah halaman dimuat; pemanggilan berikutnya hanya mengganti N.
         */
        private val FPS_JS = """
            (function(f){
              if (window.__ovSetFps) { window.__ovSetFps(f); return; }
              var o = window.requestAnimationFrame.bind(window);
              var iv = 1000 / f, last = 0, q = [], sched = false, id = 0;
              function tick(t){
                if (t - last < iv - 2) { o(tick); return; }
                last = t; var run = q; q = []; sched = false;
                for (var i = 0; i < run.length; i++) {
                  try { run[i][1](t); } catch (e) { (function(x){ setTimeout(function(){ throw x; }); })(e); }
                }
              }
              window.__ovSetFps = function(n){ iv = 1000 / n; };
              window.requestAnimationFrame = function(cb){ id++; q.push([id, cb]); if (!sched) { sched = true; o(tick); } return id; };
              window.cancelAnimationFrame = function(i){ for (var k = 0; k < q.length; k++) { if (q[k][0] === i) { q.splice(k, 1); break; } } };
            })(__FPS__);
        """.trimIndent()

        @Volatile var running = false
        @Volatile private var instance: OverlayService? = null

        /** Hasil pemilih file dari FilePickActivity (null = dibatalkan). */
        fun deliverFile(r: Array<Uri>?) {
            val s = instance ?: return
            s.fileCb?.onReceiveValue(r)
            s.fileCb = null
        }
    }
}
