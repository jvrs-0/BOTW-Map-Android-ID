package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs

private const val BUBBLE = 0
private const val MINI = 1
private const val SHEET = 2
private val MINI_SIZES = intArrayOf(150, 200, 260)
private val ALPHAS = floatArrayOf(1f, 0.75f, 0.5f)

/** Overlay: gelembung -> minimap bulat -> panel (layer dan kartu detail). */
class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var ui: ContextThemeWrapper
    private lateinit var map: MapView
    private lateinit var poller: Poller
    private lateinit var bubble: ImageView
    private lateinit var mini: FrameLayout
    private lateinit var miniHold: FrameLayout
    private lateinit var sheet: FrameLayout
    private lateinit var sheetBody: FrameLayout
    private lateinit var layerList: ScrollView
    private lateinit var card: DetailCard
    private lateinit var unlock: ImageView
    private lateinit var bubbleLp: WindowManager.LayoutParams
    private lateinit var miniLp: WindowManager.LayoutParams
    private lateinit var sheetLp: WindowManager.LayoutParams
    private lateinit var unlockLp: WindowManager.LayoutParams
    private var shownWindow: View? = null
    private var mode = BUBBLE
    private var locked = false
    private var sizeIdx = 1
    private var alphaIdx = 0

    private val prefs by lazy { getSharedPreferences("ov", MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val screenW get() = resources.displayMetrics.widthPixels
    private val screenH get() = resources.displayMetrics.heightPixels
    private val orient get() = if (screenW > screenH) "L" else "P"

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WindowManager::class.java)
        ui = ContextThemeWrapper(this, android.R.style.Theme_Material)
        sizeIdx = prefs.getInt("size", 1).coerceIn(0, MINI_SIZES.size - 1)
        alphaIdx = prefs.getInt("alpha", 0).coerceIn(0, ALPHAS.size - 1)
        map = MapView(ui)
        poller = Poller(this, map)
        buildBubble()
        buildMini()
        buildSheet()
        map.onSelect = { m ->
            card.show(m)
            if (m != null) {
                layerList.visibility = View.GONE
                if (mode == MINI) map.post { showSheet() }
            }
        }
        map.startClose()
        showMini()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") stopSelf()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("ov", "Overlay", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "ov")
        } else @Suppress("DEPRECATION") Notification.Builder(this)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, OverlayService::class.java).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        @Suppress("DEPRECATION")
        builder.setContentTitle("BOTW Map Native")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .addAction(0, "Tutup", stop)
        startForeground(1, builder.build())
    }

    private fun params(w: Int, h: Int): WindowManager.LayoutParams {
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        return WindowManager.LayoutParams(w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.TOP or Gravity.START }
    }

    private fun circle() = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#E60B1020"))
        setStroke(dp(1), Color.parseColor("#3DD6F5"))
    }

    private fun iconButton(icon: Int, round: Boolean, action: (() -> Unit)? = null) = ImageView(ui).apply {
        setImageResource(icon)
        val pad = dp(6)
        setPadding(pad, pad, pad, pad)
        if (round) background = circle()
        if (action != null) setOnClickListener { action() }
    }

    /** Geser untuk memindahkan; ketuk tanpa geser menjalankan tap. */
    @SuppressLint("ClickableViewAccessibility")
    private fun dragToMove(handle: View, window: View, lp: WindowManager.LayoutParams, key: String, tap: () -> Unit) {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = lp.x; startY = lp.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) moved = true
                    if (moved) {
                        lp.x = startX + (e.rawX - downX).toInt()
                        lp.y = startY + (e.rawY - downY).toInt()
                        clamp(lp)
                        wm.updateViewLayout(window, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        // panel: posisi diingat terpisah untuk portrait dan landscape
                        val k = if (key == "sheet") key + orient else key
                        prefs.edit().putInt("x$k", lp.x).putInt("y$k", lp.y).apply()
                    } else tap()
                }
            }
            true
        }
    }

    private fun clamp(lp: WindowManager.LayoutParams) {
        lp.x = lp.x.coerceIn(0, maxOf(0, screenW - lp.width))
        lp.y = lp.y.coerceIn(0, maxOf(0, screenH - lp.height))
    }

    private fun buildBubble() {
        bubble = iconButton(R.drawable.ic_locate, true)
        bubbleLp = params(dp(48), dp(48))
        dragToMove(bubble, bubble, bubbleLp, "bubble") { showMini() }
    }

    private fun buildMini() {
        mini = FrameLayout(ui)
        miniHold = FrameLayout(ui).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, view.width / 2f)
                }
            }
            clipToOutline = true
        }
        mini.addView(miniHold, FrameLayout.LayoutParams(-1, -1))
        miniLp = params(dp(200), dp(200))
        fun corner(v: View, g: Int) = mini.addView(v, FrameLayout.LayoutParams(dp(32), dp(32), g))
        val move = iconButton(R.drawable.ic_move, true)
        corner(move, Gravity.TOP or Gravity.START)
        // ketuk tombol geser tanpa menggeser = ciutkan jadi gelembung
        dragToMove(move, mini, miniLp, "mini") { showBubble() }
        corner(iconButton(R.drawable.ic_menu, true) { showSheet() }, Gravity.TOP or Gravity.END)
        corner(iconButton(R.drawable.ic_locate, true) { map.followLink() }, Gravity.BOTTOM or Gravity.END)
        corner(iconButton(R.drawable.ic_size, true) { cycleSize() }, Gravity.BOTTOM or Gravity.START)
        corner(iconButton(R.drawable.ic_lock, true) { setLocked(true) }, Gravity.CENTER_VERTICAL or Gravity.START)
        corner(iconButton(R.drawable.ic_opacity, true) { cycleAlpha() }, Gravity.CENTER_VERTICAL or Gravity.END)

        unlock = iconButton(R.drawable.ic_lock, true) { setLocked(false) }
        unlockLp = params(dp(36), dp(36))
    }

    private fun buildSheet() {
        sheet = FrameLayout(ui)
        val column = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1020"))
        }
        val bar = LinearLayout(ui)
        fun add(v: View) = bar.addView(v, LinearLayout.LayoutParams(0, dp(36), 1f))
        sheetLp = params(dp(300), dp(360))
        val move = iconButton(R.drawable.ic_move, false)
        add(move)
        dragToMove(move, sheet, sheetLp, "sheet") {}
        add(iconButton(R.drawable.ic_layers, false) { toggleLayers() })
        add(iconButton(R.drawable.ic_locate, false) { map.followLink() })
        add(iconButton(R.drawable.ic_plus, false) { map.zoomBy(1.5f) })
        add(iconButton(R.drawable.ic_minus, false) { map.zoomBy(1 / 1.5f) })
        add(iconButton(R.drawable.ic_home, false) { map.fit() })
        add(iconButton(R.drawable.ic_mini, false) { showMini() })
        add(iconButton(R.drawable.ic_close, false) { stopSelf() })
        column.addView(bar, LinearLayout.LayoutParams(-1, -2))

        sheetBody = FrameLayout(ui)
        column.addView(sheetBody, LinearLayout.LayoutParams(-1, 0, 1f))
        sheet.addView(column, FrameLayout.LayoutParams(-1, -1))

        layerList = ScrollView(ui).apply {
            setBackgroundColor(Color.parseColor("#F00B1020"))
            visibility = View.GONE
        }
        sheet.addView(layerList, FrameLayout.LayoutParams(dp(220), -1, Gravity.START).apply { topMargin = dp(36) })
        card = DetailCard(ui) { map.select(null) }
        sheet.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        addResizeHandle()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addResizeHandle() {
        val handle = iconButton(R.drawable.ic_resize, false)
        var downX = 0f
        var downY = 0f
        var startW = 0
        var startH = 0
        handle.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startW = sheetLp.width; startH = sheetLp.height
                }
                MotionEvent.ACTION_MOVE -> {
                    sheetLp.width = (startW + e.rawX - downX).toInt().coerceIn(minOf(dp(260), screenW), screenW)
                    sheetLp.height = (startH + e.rawY - downY).toInt().coerceIn(minOf(dp(240), screenH), screenH)
                    wm.updateViewLayout(sheet, sheetLp)
                }
                MotionEvent.ACTION_UP ->
                    prefs.edit().putInt("w$orient", sheetLp.width).putInt("h$orient", sheetLp.height).apply()
            }
            true
        }
        sheet.addView(handle, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END))
    }

    private fun toggleLayers() {
        if (layerList.visibility == View.VISIBLE) {
            layerList.visibility = View.GONE
            return
        }
        map.select(null)
        val box = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
        val hidden = Data.hidden(this)
        for (c in CATEGORIES) {
            box.addView(CheckBox(ui).apply {
                text = Data.categoryName(this@OverlayService, c.key)
                isChecked = c.key !in hidden
                setOnCheckedChangeListener { _, on ->
                    val now = Data.hidden(this@OverlayService)
                    Data.setHidden(this@OverlayService, if (on) now - c.key else now + c.key)
                }
            })
        }
        layerList.removeAllViews()
        layerList.addView(box)
        layerList.visibility = View.VISIBLE
    }

    private fun attachMap(parent: ViewGroup) {
        (map.parent as? ViewGroup)?.removeView(map)
        parent.addView(map, FrameLayout.LayoutParams(-1, -1))
    }

    private fun show(window: View, lp: WindowManager.LayoutParams, newMode: Int) {
        shownWindow?.let { wm.removeView(it) }
        mode = newMode
        clamp(lp)
        wm.addView(window, lp)
        shownWindow = window
        // gelembung tidak menggambar peta dan tidak membaca posisi
        if (newMode == BUBBLE) poller.stop() else poller.start()
    }

    private fun showBubble() {
        bubbleLp.x = prefs.getInt("xbubble", screenW - dp(56))
        bubbleLp.y = prefs.getInt("ybubble", dp(120))
        show(bubble, bubbleLp, BUBBLE)
    }

    private fun showMini() {
        val size = minOf(dp(MINI_SIZES[sizeIdx]), (minOf(screenW, screenH) * 0.85f).toInt())
        miniLp.width = size
        miniLp.height = size
        miniLp.x = prefs.getInt("xmini", screenW - size - dp(8))
        miniLp.y = prefs.getInt("ymini", dp(8))
        miniLp.alpha = ALPHAS[alphaIdx]
        map.select(null)
        attachMap(miniHold)
        show(mini, miniLp, MINI)
    }

    private fun showSheet() {
        sheetLp.width = prefs.getInt("w$orient", (screenW * 0.9f).toInt().coerceAtMost(dp(360)))
            .coerceAtMost(screenW)
        sheetLp.height = prefs.getInt("h$orient", (screenH * 0.7f).toInt()).coerceAtMost(screenH)
        sheetLp.x = prefs.getInt("xsheet$orient", (screenW - sheetLp.width) / 2)
        sheetLp.y = prefs.getInt("ysheet$orient", (screenH - sheetLp.height) / 2)
        layerList.visibility = View.GONE
        attachMap(sheetBody)
        show(sheet, sheetLp, SHEET)
    }

    private fun cycleSize() {
        sizeIdx = (sizeIdx + 1) % MINI_SIZES.size
        prefs.edit().putInt("size", sizeIdx).apply()
        showMini()
    }

    private fun cycleAlpha() {
        alphaIdx = (alphaIdx + 1) % ALPHAS.size
        prefs.edit().putInt("alpha", alphaIdx).apply()
        miniLp.alpha = ALPHAS[alphaIdx]
        wm.updateViewLayout(mini, miniLp)
    }

    /** Terkunci: sentuhan tembus ke game, hanya tombol kunci yang bisa ditekan. */
    private fun setLocked(on: Boolean) {
        if (on == locked) return
        locked = on
        val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        miniLp.flags = if (on) miniLp.flags or through else miniLp.flags and through.inv()
        // Android 12+ menahan sentuhan tembus bila jendela lebih pekat dari 0.8
        miniLp.alpha = if (on) minOf(ALPHAS[alphaIdx], 0.8f) else ALPHAS[alphaIdx]
        wm.updateViewLayout(mini, miniLp)
        if (on) {
            unlockLp.x = miniLp.x
            unlockLp.y = miniLp.y + (miniLp.height - unlockLp.height) / 2
            wm.addView(unlock, unlockLp)
        } else wm.removeView(unlock)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setLocked(false)
        when (mode) {
            BUBBLE -> showBubble()
            MINI -> showMini()
            else -> showSheet()
        }
    }

    override fun onDestroy() {
        poller.stop()
        setLocked(false)
        shownWindow?.let { wm.removeView(it) }
        shownWindow = null
        super.onDestroy()
    }
}
