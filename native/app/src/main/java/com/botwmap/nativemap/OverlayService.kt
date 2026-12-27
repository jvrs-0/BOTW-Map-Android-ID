package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {
    private var root: LinearLayout? = null
    private var poller: Poller? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("ov", "Overlay", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "ov")
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        startForeground(1, builder.setContentTitle("BOTW Map Native")
            .setSmallIcon(android.R.drawable.ic_dialog_map).build())

        val wm = getSystemService(WindowManager::class.java)
        val dp = resources.displayMetrics.density
        val small = (200 * dp).toInt()
        val big = (300 * dp).toInt()
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(small, small, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        val map = MapView(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply { setBackgroundColor(Color.parseColor("#E60B1020")) }
        fun item(label: String) = TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            bar.addView(this, LinearLayout.LayoutParams(0, (36 * dp).toInt(), 1f))
        }
        var startX = 0f
        var startY = 0f
        item("✥").setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) {
                startX = e.rawX - lp.x
                startY = e.rawY - lp.y
            } else if (e.action == MotionEvent.ACTION_MOVE) {
                lp.x = (e.rawX - startX).toInt()
                lp.y = (e.rawY - startY).toInt()
                wm.updateViewLayout(box, lp)
            }
            true
        }
        item("◎").setOnClickListener { map.followLink() }
        item("+").setOnClickListener { map.zoomBy(1.5f) }
        item("−").setOnClickListener { map.zoomBy(1 / 1.5f) }
        item("⤢").setOnClickListener {
            lp.width = if (lp.width == small) big else small
            lp.height = lp.width
            wm.updateViewLayout(box, lp)
        }
        item("✕").setOnClickListener { stopSelf() }
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        box.addView(map, LinearLayout.LayoutParams(-1, 0, 1f))
        wm.addView(box, lp)
        root = box
        map.post { map.startClose() }
        poller = Poller(this, map).also { it.start() }
    }

    override fun onDestroy() {
        poller?.stop()
        root?.let { getSystemService(WindowManager::class.java).removeView(it) }
        super.onDestroy()
    }
}
