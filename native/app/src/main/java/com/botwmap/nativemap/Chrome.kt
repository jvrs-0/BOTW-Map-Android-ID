package com.botwmap.nativemap

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

fun Context.px(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.glass(r: Int = 16, stroke: Int = 0xFF4A6472.toInt()) = GradientDrawable(
    GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xE6344650.toInt(), 0xF0121C24.toInt())
).apply { cornerRadius = px(r).toFloat(); setStroke(px(1), stroke) }

/** Ikon garis digambar sendiri pada bidang 24 x 24, supaya tidak bergantung pada emoji. */
class Icon(private val kind: String, private val color: Int, private val size: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun draw(c: Canvas) {
        c.save()
        c.translate(bounds.left.toFloat(), bounds.top.toFloat())
        c.scale(bounds.width() / 24f, bounds.height() / 24f)
        p.color = color
        p.strokeWidth = 2f
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        fun line(a: Float, b: Float, d: Float, e: Float) = c.drawLine(a, b, d, e, p)
        fun path(vararg v: Float) = c.drawPath(Path().apply {
            moveTo(v[0], v[1])
            for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1])
        }, p)
        when (kind) {
            "target" -> {
                c.drawCircle(12f, 12f, 7f, p); c.drawCircle(12f, 12f, 2f, p)
                line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f); line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f)
            }
            "bars" -> { p.strokeWidth = 3f; line(6f, 12f, 6f, 18f); line(12f, 5f, 12f, 18f); line(18f, 9f, 18f, 18f) }
            "gear" -> {
                p.strokeWidth = 3f
                c.drawCircle(12f, 12f, 5.5f, p)
                for (i in 0 until 8) { line(12f, 3f, 12f, 5f); c.rotate(45f, 12f, 12f) }
            }
            "home" -> { path(3f, 11f, 12f, 3f, 21f, 11f); path(6f, 10f, 6f, 20f, 18f, 20f, 18f, 10f) }
            "layers" -> {
                path(12f, 3f, 21f, 8f, 12f, 13f, 3f, 8f, 12f, 3f)
                path(3f, 13f, 12f, 18f, 21f, 13f)
            }
            "rotate" -> {
                c.drawArc(4f, 4f, 20f, 20f, -40f, 290f, false, p)
                path(14f, 3f, 19f, 7f, 14f, 10f)
            }
            "eye" -> {
                c.drawPath(Path().apply { moveTo(2f, 12f); quadTo(12f, 1f, 22f, 12f); quadTo(12f, 23f, 2f, 12f) }, p)
                c.drawCircle(12f, 12f, 3f, p)
            }
            "plus" -> { line(5f, 12f, 19f, 12f); line(12f, 5f, 12f, 19f) }
            "minus" -> line(5f, 12f, 19f, 12f)
        }
        c.restore()
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Tombol: ikon di atas, teks opsional di bawahnya. */
fun Context.tool(icon: String, color: Int = 0xFFE8F4FF.toInt(), label: String = "", action: () -> Unit) =
    TextView(this).apply {
        gravity = Gravity.CENTER
        textSize = 11f
        text = label
        setTextColor(color)
        val d = Icon(icon, color, px(24)).apply { setBounds(0, 0, px(24), px(24)) }
        setCompoundDrawables(null, d, null, null)
        setPadding(0, px(if (label.isEmpty()) 13 else 7), 0, 0)
        setOnClickListener { action() }
    }

/** Beberapa tombol menyatu dalam satu kotak, seperti + dan − di APK lama. */
fun Context.stack(vararg items: TextView) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = glass()
    for (v in items) addView(v, LinearLayout.LayoutParams(px(46), px(if (v.text.isEmpty()) 50 else 48)))
}

fun Context.chip(label: String, color: Int, action: () -> Unit) = TextView(this).apply {
    text = label
    textSize = 14f
    gravity = Gravity.CENTER
    setTextColor(color)
    background = glass(24)
    setPadding(px(16), 0, px(16), 0)
    setOnClickListener { action() }
}
