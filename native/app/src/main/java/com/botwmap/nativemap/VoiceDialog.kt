package com.botwmap.nativemap

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** Pilihan suara navigasi dalam bentuk kartu, senada dengan Pengaturan. */
fun showVoiceDialog(activity: Activity) {
    val dialog = Dialog(activity)
    val english = Data.english(activity)
    fun px(v: Int) = activity.px(v)
    fun box(fill: Long, stroke: Long, r: Int) = GradientDrawable().apply {
        setColor(fill.toInt()); cornerRadius = px(r).toFloat(); setStroke(px(1), stroke.toInt())
    }
    fun text(label: String, color: Long, size: Float) = TextView(activity).apply {
        text = label; textSize = size; setTextColor(color.toInt())
    }

    val card = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = box(0xFA0D1224, 0xFF2F5570, 16)
        setPadding(px(16), px(14), px(16), px(12))
    }
    val head = LinearLayout(activity)
    head.addView(text(if (english) "Navigation Voice" else "Suara Navigasi", 0xFFF2C94C, 17f),
        LinearLayout.LayoutParams(0, -2, 1f))
    head.addView(text("✕", 0xFF8FA6C4, 18f).apply { setOnClickListener { dialog.dismiss() } })
    card.addView(head)

    val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    val now = Voice.pack(activity)

    val label = if (english) "Volume" else "Volume suara"
    val amount = text("$label: ${Voice.volume(activity)}%", 0xFFC9D6EA, 14f).apply {
        setPadding(px(14), px(10), px(14), px(4))
    }
    list.addView(amount)
    list.addView(SeekBar(activity).apply {
        max = 100
        progress = Voice.volume(activity)
        setPadding(px(18), px(8), px(18), px(8))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                amount.text = "$label: $value%"
                if (fromUser) Voice.setVolume(activity, value)
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) { Voice.sample(activity) }
        })
    }, LinearLayout.LayoutParams(-1, -2))
    for ((key, name) in Voice.PACKS) {
        val on = key == now
        val row = text((if (on) "●  " else "○  ") + name, if (on) 0xFF4DE1FF else 0xFFC9D6EA, 14f).apply {
            background = if (on) box(0xFF152C40, 0xFF4DE1FF, 10) else box(0xFF111A33, 0xFF2A3A58, 10)
            setPadding(px(14), px(11), px(14), px(11))
            setOnClickListener { Voice.choose(activity, key); dialog.dismiss() }
        }
        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
    }
    // bisa digulir supaya muat di landscape
    val height = activity.resources.displayMetrics.heightPixels
    card.addView(ScrollView(activity).apply { addView(list) },
        LinearLayout.LayoutParams(-1, if (height < px(520)) height - px(110) else -2))

    dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
    dialog.setContentView(card)
    dialog.show()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0))
        setLayout(minOf(px(340), activity.resources.displayMetrics.widthPixels - px(24)), -2)
        setGravity(Gravity.CENTER)
    }
}
