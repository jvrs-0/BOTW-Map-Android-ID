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
class DetailCard(context: Context, private val map: MapView, private val slot: String, onClose: () -> Unit) :
    LinearLayout(context) {
    private var expanded = false
    private val grow: TextView = small("⤢") { toggleSize() }
    private val nav = action { withLink { map.toggleNav(it) } }
    private val collect = action { withLink { map.toggleCollect(it) } }
    private val original = TextView(context).apply { textSize = 12f; setTextColor(Color.WHITE) }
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
        badge.background = c.glass(16, 0xFF2FA892.toInt())
        badge.setPadding(c.px(10), c.px(5), c.px(10), c.px(5))
        val head = LinearLayout(c).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        badge.setSingleLine()
        badge.ellipsize = android.text.TextUtils.TruncateAt.END
        val left = LinearLayout(c)
        left.addView(badge)
        head.addView(left, LayoutParams(0, -2, 1f))
        fun top(v: View) = head.addView(v, LayoutParams(c.px(34), c.px(32)).apply { marginStart = c.px(4) })
        top(small("‹") { current?.let { map.step(it, -1) } })
        top(small("›") { current?.let { map.step(it, 1) } })
        top(grow)
        top(small("✕", onClose))
        val copy = TextView(c).apply {
            text = "[Salin]"; textSize = 13f; setTextColor(0xFFC9B87A.toInt())
            setPadding(c.px(8), c.px(8), 0, c.px(8))
            setOnClickListener {
                val name = current?.name ?: return@setOnClickListener
                c.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("BOTW", name))
                android.widget.Toast.makeText(c, name, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        val max = minOf(c.px(230), resources.displayMetrics.heightPixels * 2 / 5)
        scroll = object : ScrollView(c) {
            // tinggi dibatasi, kecuali kalau tinggi kartu diatur sendiri
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, if (sized) h else View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
        }
        val content = LinearLayout(c).apply { orientation = VERTICAL }
        content.addView(rows)
        content.addView(photo, LayoutParams(-1, -2))
        original.background = c.glass(14)
        original.setPadding(c.px(12), c.px(6), c.px(12), c.px(6))
        original.setOnClickListener { showOriginal() }
        content.addView(original, LayoutParams(-2, -2).apply { gravity = Gravity.END; topMargin = c.px(4) })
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
        title.setPadding(0, c.px(8), 0, c.px(8))
        val titleRow = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
        titleRow.addView(title, LayoutParams(0, -2, 1f))
        titleRow.addView(copy)
        addView(titleRow)
        addView(scroll)
        mark.gravity = android.view.Gravity.CENTER
        mark.setTextColor(0xFFE8F4FF.toInt())
        mark.background = c.glass(10, 0xFFF2C94C.toInt())
        mark.textSize = 12f
        mark.setOnClickListener {
            val m = current ?: return@setOnClickListener
            if (m.doneKey !in Data.saved(context)) {
                Data.toggleManual(context, m.doneKey)
                refresh()
                onChanged()
            }
        }
        // tombol ubah ukuran sebaris dengan tombol selesai, di dalam kartu supaya tidak terpotong
        val corner = ImageView(c).apply {
            setImageResource(R.drawable.ic_resize)
            setPadding(c.px(10), c.px(10), c.px(10), c.px(10))
            background = c.glass(10)
        }
        // tanpa ini tombol dua baris turun sebelah karena diratakan pada baris teks pertama
        val foot = LinearLayout(c).apply { gravity = Gravity.END; isBaselineAligned = false }
        for (v in listOf(nav, collect, mark))
            foot.addView(v, LayoutParams(0, c.px(48), 1f).apply { marginEnd = c.px(6) })
        foot.addView(corner, LayoutParams(c.px(40), c.px(48)))
        addView(foot, LayoutParams(-1, -2).apply { topMargin = c.px(12) })
        // sudut itu untuk ubah ukuran; kepala dan judul untuk menggeser
        grip(head, false)
        grip(title, false)
        grip(corner, true)
    }

    private fun toggleSize() {
        expanded = !expanded
        grow.text = if (expanded) "⤡" else "⤢"
        place()
    }

    private fun withLink(run: (Marker) -> Unit) {
        val m = current ?: return
        if (!map.hasLink) {
            android.widget.Toast.makeText(context, t("Belum terhubung ke game", "Not connected to the game"),
                android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        run(m)
        refresh()
    }

    private fun small(label: String, action: () -> Unit) = TextView(context).apply {
        text = label
        textSize = 17f
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(0xFFE8F4FF.toInt())
        background = context.glass(8)
        setOnClickListener { action() }
    }

    private fun action(run: () -> Unit) = TextView(context).apply {
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = context.glass(10, 0xFFF2C94C.toInt())
        setOnClickListener { run() }
    }

    private var picture: android.graphics.Bitmap? = null

    /** Foto utuh selayar; ketuk untuk menutup. */
    private fun showOriginal() {
        val bitmap = picture ?: return
        val dialog = android.app.Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val image = ImageView(context).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener { dialog.dismiss() }
        }
        dialog.setContentView(image)
        // dari overlay (service) dialog harus berjenis jendela overlay
        if (context !is android.app.Activity) {
            @Suppress("DEPRECATION")
            dialog.window?.setType(if (android.os.Build.VERSION.SDK_INT >= 26)
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else android.view.WindowManager.LayoutParams.TYPE_PHONE)
        }
        dialog.show()
    }

    private fun key(name: String) = slot + resources.configuration.orientation + name

    /** Menaruh kartu di posisi tersimpan, dijepit supaya tetap di dalam induknya. */
    fun place() {
        val p = parent as? View ?: return
        val maxW = p.width - p.paddingLeft - p.paddingRight
        val maxH = p.height - p.paddingTop - p.paddingBottom
        if (maxW <= 0 || maxH <= minTop) return
        if (expanded) {
            move(0, minTop, maxW, maxH - minTop)
            return
        }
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
        val width = w.coerceIn(minOf(context.px(300), maxW), maxW)
        val height = if (h > 0) h.coerceIn(minOf(context.px(200), maxH - minTop), maxH - minTop) else 0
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
                        expanded = false
                        grow.text = "⤢"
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
        picture = seed?.let {
            try {
                context.assets.open("app/assets/korok/" + it.getString(0)).use { s -> android.graphics.BitmapFactory.decodeStream(s) }
            } catch (e: Exception) { null }
        }
        photo.setImageBitmap(picture)
        photo.visibility = if (picture == null) View.GONE else View.VISIBLE
        original.visibility = photo.visibility
        original.text = t("Lihat Gambar Asli", "View Original")
        if (seed != null) row(t("Solusi", "Solution"), seed.optString(if (Data.english(context)) 1 else 2))
        body.text = if (Data.english(context)) m.descEn else m.descId
        body.visibility = if (body.text.isEmpty()) View.GONE else View.VISIBLE
        mark.visibility = if (m.doneKey.isEmpty()) View.GONE else View.VISIBLE
        mark.text = when (m.doneKey) {
            in Data.saved(context) -> t("✓ Selesai\n(save)", "✓ Done\n(save)")
            in Data.done(context) -> t("✓ Selesai\n(batal)", "✓ Done\n(undo)")
            else -> t("Tandai\nSelesai", "Mark\nDone")
        }
        // navigasi perlu lokasi; kumpulkan hanya untuk penanda di peta
        nav.visibility = if (m.x < 0) View.GONE else View.VISIBLE
        collect.visibility = if (m.x < 0 || m.id.isEmpty() || dragon || m.cat == "equip") View.GONE else View.VISIBLE
        nav.text = if (map.isNav(m)) t("Stop\nNavigasi", "Stop\nNavigation") else t("Navigasi", "Navigate")
        collect.text = if (map.isCollecting(m)) t("Berhenti", "Stop") else t("Kumpulkan", "Collect")
        val online = map.hasLink
        nav.alpha = if (online) 1f else 0.45f
        collect.alpha = nav.alpha
        visibility = View.VISIBLE
        scroll.scrollTo(0, 0)
        place()
    }
}
