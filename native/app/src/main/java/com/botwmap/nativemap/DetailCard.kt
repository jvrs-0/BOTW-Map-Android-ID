package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/** Kartu detail penanda, dipakai aplikasi utama dan overlay. */
@SuppressLint("ViewConstructor")
class DetailCard(context: Context, private val slot: String, onClose: () -> Unit) : LinearLayout(context) {
    /** Posisi dan ukuran bawaan, dipakai selama kartu belum digeser atau diubah ukurannya. */
    var home: () -> FrameLayout.LayoutParams = { FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM) }
    /** Batas atas, supaya kartu tidak menutupi bar tombol overlay. */
    var minTop = 0
    private val store = context.getSharedPreferences("card", Context.MODE_PRIVATE)
    private lateinit var scroll: ScrollView
    private var sized = false
    private var lastTap = 0L
    /** Dipanggil setelah status selesai diubah. */
    var onChanged: () -> Unit = {}
    private val mark = TextView(context).apply { textSize = 14f; setTextColor(Color.parseColor("#4DE1FF")) }
    private var current: Marker? = null
    private val title = TextView(context).apply { textSize = 16f; setTextColor(Color.WHITE) }
    private val body = TextView(context).apply { textSize = 13f; setTextColor(Color.parseColor("#C8D0E0")) }

    private val badge = TextView(context).apply { textSize = 13f; setTextColor(0xFF4DE1C8.toInt()) }

    private val photo = android.widget.ImageView(context).apply { adjustViewBounds = true }
    private val korok by lazy {
        org.json.JSONObject(context.assets.open("app/extra.json").bufferedReader().use { it.readText() }).getJSONObject("korok")
    }

    private val rows = LinearLayout(context).apply { orientation = VERTICAL }

    private fun row(label: String, value: String) {
        val line = LinearLayout(context)
        line.setPadding(0, context.px(4), 0, context.px(4))
        line.addView(TextView(context).apply { text = label; textSize = 13f; setTextColor(0xFF8FA6C4.toInt()) },
            LayoutParams(context.px(110), -2))
        line.addView(TextView(context).apply { text = value; textSize = 14f; setTextColor(Color.WHITE) },
            LayoutParams(0, -2, 1f))
        rows.addView(line)
    }

    init {
        val c = context
        val close = TextView(c).apply {
            text = "✕"; textSize = 18f; setTextColor(0xFF8FA6C4.toInt())
            setPadding(c.px(14), c.px(4), c.px(4), c.px(4))
            setOnClickListener { onClose() }
        }
        badge.background = c.glass(16, 0xFF2FA892.toInt())
        badge.setPadding(c.px(14), c.px(5), c.px(14), c.px(5))
        val head = LinearLayout(c).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(badge)
        head.addView(View(c), LayoutParams(0, 1, 1f))
        val copy = TextView(c).apply {
            text = "[Salin]"; textSize = 13f; setTextColor(0xFFC9B87A.toInt())
            setOnClickListener {
                val name = current?.name ?: return@setOnClickListener
                c.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("BOTW", name))
                android.widget.Toast.makeText(c, name, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        head.addView(copy)
        head.addView(close)
        val max = minOf(c.px(230), resources.displayMetrics.heightPixels * 2 / 5)
        scroll = object : ScrollView(c) {
            // tinggi dibatasi, kecuali kalau tinggi kartu diatur sendiri
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, if (sized) h else View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
        }
        val content = LinearLayout(c).apply { orientation = VERTICAL }
        content.addView(rows)
        content.addView(photo, LayoutParams(-1, -2))
        content.addView(body)
        scroll.addView(content)
        orientation = VERTICAL
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xF50D1224.toInt()); cornerRadius = c.px(16).toFloat(); setStroke(c.px(1), 0xFF3D6478.toInt())
        }
        setPadding(c.px(16), c.px(12), c.px(16), c.px(14))
        isClickable = true
        visibility = View.GONE
        addView(head)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        title.setPadding(0, c.px(12), 0, c.px(8))
        addView(title)
        addView(scroll)
        mark.gravity = android.view.Gravity.CENTER
        mark.setTextColor(0xFFE8F4FF.toInt())
        mark.background = c.glass(10, 0xFFF2C94C.toInt())
        mark.setOnClickListener {
            val m = current ?: return@setOnClickListener
            if (m.doneKey !in Data.saved(context)) {
                Data.toggleManual(context, m.doneKey)
                refresh()
                onChanged()
            }
        }
        addView(mark, LayoutParams(-1, c.px(44)).apply { topMargin = c.px(12) })
        // sudut kanan bawah untuk ubah ukuran; kepala dan judul untuk menggeser
        val corner = ImageView(c).apply {
            setImageResource(R.drawable.ic_resize)
            setPadding(c.px(6), c.px(6), 0, 0)
        }
        addView(corner, LayoutParams(c.px(34), c.px(30)).apply {
            gravity = Gravity.END
            rightMargin = -c.px(10)
            bottomMargin = -c.px(10)
        })
        grip(head, false)
        grip(title, false)
        grip(corner, true)
    }

    private fun key(name: String) = slot + resources.configuration.orientation + name

    /** Menaruh kartu di posisi tersimpan, dijepit supaya tetap di dalam induknya. */
    fun place() {
        val p = parent as? View ?: return
        val maxW = p.width - p.paddingLeft - p.paddingRight
        val maxH = p.height - p.paddingTop - p.paddingBottom
        if (maxW <= 0 || maxH <= minTop) return
        if (!store.contains(key("x"))) {
            useHeight(false)
            layoutParams = home()
            return
        }
        move(store.getInt(key("x"), 0), store.getInt(key("y"), 0),
            store.getInt(key("w"), maxW), store.getInt(key("h"), 0))
    }

    private fun useHeight(fixed: Boolean) {
        sized = fixed
        scroll.layoutParams = if (fixed) LayoutParams(-1, 0, 1f) else LayoutParams(-1, -2)
    }

    /** h = 0 berarti tinggi mengikuti isi. */
    private fun move(x: Int, y: Int, w: Int, h: Int) {
        val p = parent as? View ?: return
        val maxW = p.width - p.paddingLeft - p.paddingRight
        val maxH = p.height - p.paddingTop - p.paddingBottom
        if (maxW <= 0 || maxH <= minTop) return
        val width = w.coerceIn(minOf(context.px(220), maxW), maxW)
        val height = if (h > 0) h.coerceIn(minOf(context.px(240), maxH - minTop), maxH - minTop) else 0
        useHeight(height > 0)
        var tall = height
        if (tall == 0) {
            measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxH - minTop, View.MeasureSpec.AT_MOST))
            tall = measuredHeight
        }
        layoutParams = FrameLayout.LayoutParams(width, if (height > 0) height else -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = x.coerceIn(0, maxW - width)
            topMargin = y.coerceIn(minTop, maxOf(minTop, maxH - tall))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun grip(handle: View, resize: Boolean) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var x = 0
        var y = 0
        var w = 0
        var h = 0
        var fixed = false
        var moved = false
        handle.setOnTouchListener { _, e ->
            val p = parent as? View ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    x = left - p.paddingLeft; y = top - p.paddingTop
                    w = width; h = height; fixed = sized
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        if (resize) move(x, y, w + dx, maxOf(1, h + dy))
                        else move(x + dx, y + dy, w, if (fixed) h else 0)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val lp = layoutParams as FrameLayout.LayoutParams
                    if (moved) {
                        store.edit().putInt(key("x"), lp.leftMargin).putInt(key("y"), lp.topMargin)
                            .putInt(key("w"), lp.width).putInt(key("h"), maxOf(0, lp.height)).apply()
                    } else if (e.eventTime - lastTap < 300) {
                        // ketuk dua kali: kembali ke posisi dan ukuran bawaan
                        store.edit().remove(key("x")).remove(key("y")).remove(key("w")).remove(key("h")).apply()
                        place()
                    }
                    lastTap = e.eventTime
                }
            }
            true
        }
    }

    // induk berubah ukuran (layar diputar, panel overlay diubah): jepit ulang
    private val follow = View.OnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
        if (r - l != or - ol || b - t != ob - ot) post { place() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as? View)?.addOnLayoutChangeListener(follow)
    }

    override fun onDetachedFromWindow() {
        (parent as? View)?.removeOnLayoutChangeListener(follow)
        super.onDetachedFromWindow()
    }

    private fun t(id: String, en: String) = if (Data.english(context)) en else id

    fun refresh() = show(current)

    fun show(m: Marker?) {
        current = m
        if (m == null) { visibility = View.GONE; return }
        title.text = m.name
        rows.removeAllViews()
        val dragon = m.cat == "dragon"
        badge.text = if (dragon) t("Jalur Naga", "Dragon Path") else Data.categoryName(context, m.cat)
        if (m.region.isNotEmpty()) row(t("Wilayah", "Region"), m.region)
        if (m.tower.isNotEmpty()) row(t("Wilayah Tower", "Tower area"), m.tower)
        if (m.x >= 0 && !dragon) row(t("Koordinat", "Coordinates"),
            "X ${Math.round((m.x - 12000) / 2)} · Z ${Math.round((m.y - 10000) / 2)}")
        if (m.kind.isNotEmpty()) row(if (m.cat == "shrine") "Trial" else t("Jenis", "Type"), m.kind)
        val seed = if (m.cat == "seed") korok.optJSONArray(m.id) else null
        val picture = seed?.let {
            try {
                context.assets.open("app/assets/korok/" + it.getString(0)).use { s -> android.graphics.BitmapFactory.decodeStream(s) }
            } catch (e: Exception) { null }
        }
        photo.setImageBitmap(picture)
        photo.visibility = if (picture == null) View.GONE else View.VISIBLE
        if (seed != null) row(t("Solusi", "Solution"), seed.optString(if (Data.english(context)) 1 else 2))
        body.text = if (Data.english(context)) m.descEn else m.descId
        body.visibility = if (body.text.isEmpty()) View.GONE else View.VISIBLE
        mark.visibility = if (m.doneKey.isEmpty()) View.GONE else View.VISIBLE
        mark.text = when (m.doneKey) {
            in Data.saved(context) -> t("✓ Selesai (dari save)", "✓ Completed (from save)")
            in Data.done(context) -> t("✓ Selesai · ketuk untuk batal", "✓ Completed · tap to undo")
            else -> t("Tandai selesai", "Mark as done")
        }
        visibility = View.VISIBLE
        scroll.scrollTo(0, 0)
        place()
    }
}
