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
    private var current: Marker? = null
    private val title = TextView(context).apply { textSize = 16f; setTextColor(Color.WHITE) }
    private val body = TextView(context).apply { textSize = 13f; setTextColor(Color.parseColor("#C8D0E0")) }

    init {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val close = TextView(context).apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(px(12), 0, px(4), px(8))
            setOnClickListener { onClose() }
        }
        val head = LinearLayout(context)
        head.addView(title, LayoutParams(0, -2, 1f))
        head.addView(close)
        // deskripsi quest bisa panjang: tinggi dibatasi dan bisa digulir
        val max = px(120)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST))
        }
        scroll.addView(body)
        orientation = VERTICAL
        setBackgroundColor(Color.parseColor("#F00B1020"))
        setPadding(px(12), px(8), px(12), px(8))
        isClickable = true
        visibility = View.GONE
        addView(head)
        addView(scroll)
    }

    private fun t(id: String, en: String) = if (Data.english(context)) en else id

    fun refresh() = show(current)

    fun show(m: Marker?) {
        current = m
        if (m == null) { visibility = View.GONE; return }
        title.text = m.name
        val lines = ArrayList<String>()
        lines.add(Data.categoryName(context, m.cat))
        if (m.kind.isNotEmpty()) lines.add(t("Jenis: ", "Type: ") + m.kind)
        if (m.region.isNotEmpty()) lines.add(t("Wilayah: ", "Region: ") + m.region)
        if (m.tower.isNotEmpty()) lines.add(t("Wilayah Tower: ", "Tower area: ") + m.tower)
        lines.add(t("Koordinat: ", "Coordinates: ") +
            "${Math.round((m.x - 12000) / 2)}, ${Math.round((m.y - 10000) / 2)}")
        val desc = if (Data.english(context)) m.descEn else m.descId
        if (desc.isNotEmpty()) lines.add("\n" + desc)
        body.text = lines.joinToString("\n")
        visibility = View.VISIBLE
    }
}
