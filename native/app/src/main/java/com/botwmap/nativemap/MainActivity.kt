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
        val cyan = 0xFF4DE1FF.toInt()
        val grey = 0xFF8FA6C4.toInt()
        val top = LinearLayout(this).apply { background = glass(28); gravity = Gravity.CENTER_VERTICAL }
        top.addView(tool("eye", cyan) { map.fit() }, LinearLayout.LayoutParams(px(56), -1))
        if (wide) top.addView(android.widget.TextView(this).apply {
            text = "HYRULE ATLAS"; textSize = 18f; setTextColor(0xFFF2C94C.toInt())
        })
        val status = chip("● Offline", 0xFFF2C94C.toInt()) { askToken() }
        top.addView(status, LinearLayout.LayoutParams(-2, px(30)))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        for ((icon, color, action) in listOf<Triple<String, Int, () -> Unit>>(
            Triple("target", cyan) { showPanel(false); map.followLink() },
            Triple("bars", grey) { showPanel(true); panel.showProgress() },
            Triple("gear", grey) { settings() }
        )) top.addView(tool(icon, color, action = action), LinearLayout.LayoutParams(px(56), -1))
        poller.onStatus = { live ->
            status.text = if (live) "● Live" else "● Offline"
            status.setTextColor(if (live) 0xFF7CE08A.toInt() else 0xFFF2C94C.toInt())
        }

        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        for (group in listOf(
            stack(tool("layers", label = "Layer") { showPanel(panel.visibility != View.VISIBLE) }),
            stack(tool("plus") { map.zoomBy(1.5f) }, tool("minus") { map.zoomBy(1 / 1.5f) }),
            stack(tool("home") { map.fit() }, tool("target") { map.followLink() }),
            stack(tool("eye", 0xFFF2C94C.toInt()) { startOverlay() })
        )) side.addView(group, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(7) })
        val zoomPill = chip("100%", 0xFF9BE4F5.toInt()) { map.fit() }
        side.addView(zoomPill, LinearLayout.LayoutParams(px(80), px(46)).apply { topMargin = px(12); gravity = Gravity.END })
        side.gravity = Gravity.END
        map.onZoom = { zoomPill.text = "⌂ $it%" }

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
            addView(context.chip("▥  Progres", 0xFF9BE4F5.toInt()) { showPanel(true); panel.showProgress() },
                FrameLayout.LayoutParams(-2, px(46), Gravity.START or Gravity.BOTTOM).apply { setMargins(px(8), 0, 0, px(8)) })
            tab = context.chip("›", 0xFF4DE1FF.toInt()) { showPanel(panel.visibility != View.VISIBLE) }
            addView(tab, FrameLayout.LayoutParams(px(28), px(56), Gravity.START or Gravity.CENTER_VERTICAL))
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

    private lateinit var tab: android.widget.TextView

    private fun showPanel(on: Boolean) {
        tab.text = if (on) "‹" else "›"
        tab.translationX = if (on) minOf(px(320), resources.displayMetrics.widthPixels - px(48)).toFloat() else 0f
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
        recreate()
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
