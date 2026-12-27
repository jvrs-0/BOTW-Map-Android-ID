package com.botwmap.nativemap

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

private const val PICK_SAVE = 1

class MainActivity : Activity() {
    private lateinit var map: MapView
    private lateinit var poller: Poller
    private var token = ""
    private val labels = ArrayList<Pair<Button, () -> String>>()
    private lateinit var card: DetailCard
    private lateinit var panel: PanelView

    private fun t(id: String, en: String) = if (Data.english(this)) en else id
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        token = Data.prefs(this).getString("token", "") ?: ""
        map = MapView(this)
        poller = Poller(this, map)

        val wide = resources.configuration.orientation == 2
        fun box() = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xF0344650.toInt(), 0xF0121C24.toInt())
        ).apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0xFF4A6472.toInt())
        }
        val top = LinearLayout(this).apply { background = box(); gravity = Gravity.CENTER_VERTICAL }
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun button(parent: LinearLayout, label: () -> String, action: () -> Unit) {
            val b = Button(this).apply {
                text = label()
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setTextColor(0xFFE8F4FF.toInt())
                background = if (parent === side) box() else null
                setPadding(dp(10), 0, dp(10), 0)
                setOnClickListener { action() }
            }
            parent.addView(b, LinearLayout.LayoutParams(if (parent === side) dp(56) else -2, dp(48)).apply {
                if (parent === side) topMargin = dp(6)
            })
            labels.add(b to label)
        }
        top.addView(android.widget.TextView(this).apply {
            text = if (wide) "  ◉  HYRULE ATLAS" else "  ◉"
            textSize = 18f
            setTextColor(0xFFF2C94C.toInt())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        button(top, { if (wide) t("◎ Peta", "◎ Map") else "◎" }) { showPanel(false); map.followLink() }
        button(top, { if (wide) t("▥ Progres", "▥ Progress") else "▥" }) { showPanel(true); panel.showProgress() }
        button(top, { if (wide) t("⚙ Pengaturan", "⚙ Settings") else "⚙" }) { settings() }
        button(side, { "Layer" }) { showPanel(panel.visibility != View.VISIBLE) }
        button(side, { "+" }) { map.zoomBy(1.5f) }
        button(side, { "−" }) { map.zoomBy(1 / 1.5f) }
        button(side, { "⌂" }) { map.fit() }
        button(side, { "◎" }) { map.followLink() }
        button(side, { "Overlay" }) { startOverlay() }

        card = DetailCard(this) { map.select(null) }
        panel = PanelView(this, search = true, onLoadSave = { pickSave() },
            onFocus = { m, extra -> showPanel(false); map.focus(m, extra) },
            onClose = { showPanel(false) })
        panel.visibility = View.GONE
        card.onChanged = { panel.reload() }
        map.onSelect = { card.show(it) }

        val screen = resources.displayMetrics.widthPixels
        setContentView(FrameLayout(this).apply {
            addView(map)
            addView(side, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM).apply { setMargins(0, 0, dp(8), dp(8)) })
            addView(top, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { setMargins(dp(6), dp(6), dp(6), 0) })
            addView(Button(context).apply {
                text = "▥ Progres"
                isAllCaps = false
                setTextColor(0xFF9BE4F5.toInt())
                background = box()
                setOnClickListener { showPanel(true); panel.showProgress() }
            }, FrameLayout.LayoutParams(-2, dp(48), Gravity.START or Gravity.BOTTOM).apply { setMargins(dp(8), 0, 0, dp(8)) })
            addView(card, FrameLayout.LayoutParams(minOf(dp(340), screen - dp(72)), -2, Gravity.START or Gravity.BOTTOM).apply {
                setMargins(dp(8), dp(8), dp(72), dp(64))
            })
            addView(panel, FrameLayout.LayoutParams(minOf(dp(320), screen - dp(48)), -1, Gravity.START).apply { setMargins(dp(6), dp(68), 0, dp(6)) })
        })
        if (token.isEmpty()) askToken()
    }

    private fun settings() {
        val items = arrayOf(t("Bahasa: Indonesia → English", "Language: English → Indonesia"), "Token", "Overlay")
        AlertDialog.Builder(this).setItems(items) { _, i ->
            when (i) {
                0 -> switchLanguage()
                1 -> askToken()
                else -> startOverlay()
            }
        }.show()
    }

    private fun showPanel(on: Boolean) {
        if (on) {
            map.select(null)
            panel.reload()
        } else {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(panel.windowToken, 0)
        }
        panel.visibility = if (on) View.VISIBLE else View.GONE
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (panel.visibility == View.VISIBLE) showPanel(false)
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun pickSave() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(i, PICK_SAVE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_SAVE || resultCode != RESULT_OK || uri == null) return
        val count = try {
            contentResolver.openInputStream(uri)?.use { input ->
                // save BOTW sekitar 1 MB; file raksasa tidak perlu dibaca
                if (input.available() > 20_000_000) null else Data.readSave(this, input.readBytes())
            }
        } catch (e: Exception) { null }
        Toast.makeText(this,
            if (count == null) t("Bukan game_data.sav BOTW", "Not a BOTW game_data.sav")
            else t("Save dimuat: $count selesai", "Save loaded: $count completed"),
            Toast.LENGTH_LONG).show()
        panel.reload()
        card.refresh()
    }

    private fun switchLanguage() {
        Data.prefs(this).edit().putString("lang", if (Data.english(this)) "id" else "en").apply()
        for ((b, label) in labels) b.text = label()
        card.refresh()
        panel.reload()
    }

    override fun onStart() {
        super.onStart()
        poller.start()
    }

    override fun onStop() {
        poller.stop()
        super.onStop()
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        moveTaskToBack(true)
    }

    private fun askToken() {
        val input = EditText(this).apply { setText(token) }
        AlertDialog.Builder(this)
            .setTitle(t("Token Peta (32 karakter)", "Map token (32 characters)"))
            .setView(input)
            .setPositiveButton(t("Simpan", "Save")) { _, _ ->
                token = input.text.toString().trim()
                Data.prefs(this).edit().putString("token", token).apply()
            }
            .setNegativeButton(t("Batal", "Cancel"), null)
            .show()
    }
}
