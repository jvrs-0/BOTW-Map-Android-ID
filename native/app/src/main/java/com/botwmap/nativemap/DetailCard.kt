package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Kartu detail penanda, dipakai aplikasi utama dan overlay. */
@SuppressLint("ViewConstructor")
class DetailCard(context: Context, onClose: () -> Unit) : LinearLayout(context) {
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
        head.addView(close)
        val max = minOf(c.px(230), resources.displayMetrics.heightPixels * 2 / 5)
        val scroll = object : ScrollView(c) {
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
        }
        val content = LinearLayout(c).apply { orientation = VERTICAL }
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
    }

    private fun t(id: String, en: String) = if (Data.english(context)) en else id

    fun refresh() = show(current)

    fun show(m: Marker?) {
        current = m
        if (m == null) { visibility = View.GONE; return }
        title.text = m.name
        val lines = ArrayList<String>()
        badge.text = if (m.cat == "dragon") t("Jalur Naga", "Dragon Path") else Data.categoryName(context, m.cat)
        val seed = if (m.cat == "seed") korok.optJSONArray(m.id) else null
        val picture = seed?.let {
            try {
                context.assets.open("app/assets/korok/" + it.getString(0)).use { s -> android.graphics.BitmapFactory.decodeStream(s) }
            } catch (e: Exception) { null }
        }
        photo.setImageBitmap(picture)
        photo.visibility = if (picture == null) View.GONE else View.VISIBLE
        if (seed != null) lines.add(t("Solusi: ", "Solution: ") + seed.optString(1))
        if (m.kind.isNotEmpty()) lines.add(t("Jenis: ", "Type: ") + m.kind)
        if (m.region.isNotEmpty()) lines.add(t("Wilayah: ", "Region: ") + m.region)
        if (m.tower.isNotEmpty()) lines.add(t("Wilayah Tower: ", "Tower area: ") + m.tower)
        if (m.x >= 0) lines.add(t("Koordinat: ", "Coordinates: ") +
            "${Math.round((m.x - 12000) / 2)}, ${Math.round((m.y - 10000) / 2)}")
        val desc = if (Data.english(context)) m.descEn else m.descId
        if (desc.isNotEmpty()) lines.add("\n" + desc)
        body.text = lines.joinToString("\n")
        mark.visibility = if (m.doneKey.isEmpty()) View.GONE else View.VISIBLE
        mark.text = when (m.doneKey) {
            in Data.saved(context) -> t("✓ Selesai (dari save)", "✓ Completed (from save)")
            in Data.done(context) -> t("✓ Selesai · ketuk untuk batal", "✓ Completed · tap to undo")
            else -> t("Tandai selesai", "Mark as done")
        }
        visibility = View.VISIBLE
    }
}
