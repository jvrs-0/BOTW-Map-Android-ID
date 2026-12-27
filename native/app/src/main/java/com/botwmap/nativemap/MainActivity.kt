package com.botwmap.nativemap

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView

class MainActivity : Activity() {
    private lateinit var map: MapView
    private lateinit var poller: Poller
    private var token = ""
    private val labels = ArrayList<Pair<Button, () -> String>>()
    private lateinit var card: DetailCard

    private fun t(id: String, en: String) = if (Data.english(this)) en else id
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        token = Data.prefs(this).getString("token", "") ?: ""
        map = MapView(this)
        poller = Poller(this, map)

        val tools = LinearLayout(this)
        val zoom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun button(parent: LinearLayout, label: () -> String, action: () -> Unit) {
            val b = Button(this).apply {
                text = label()
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setOnClickListener { action() }
            }
            parent.addView(b)
            labels.add(b to label)
        }
        button(tools, { t("Cari", "Search") }) { search() }
        button(tools, { "Layer" }) { layers() }
        button(tools, { if (Data.english(this)) "EN" else "ID" }) { switchLanguage() }
        button(tools, { "Overlay" }) { startOverlay() }
        button(tools, { "Token" }) { askToken() }
        button(zoom, { "+" }) { map.zoomBy(1.5f) }
        button(zoom, { "−" }) { map.zoomBy(1 / 1.5f) }
        button(zoom, { "⌂" }) { map.fit() }
        button(zoom, { "◎" }) { map.followLink() }

        card = DetailCard(this) { map.select(null) }
        map.onSelect = { card.show(it) }
        setContentView(FrameLayout(this).apply {
            addView(map)
            addView(tools, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
            addView(zoom, FrameLayout.LayoutParams(dp(56), -2, Gravity.END or Gravity.BOTTOM))
            addView(card, FrameLayout.LayoutParams(minOf(dp(340), resources.displayMetrics.widthPixels - dp(72)), -2, Gravity.START or Gravity.BOTTOM).apply {
                setMargins(dp(8), dp(8), dp(64), dp(8))
            })
        })
        if (token.isEmpty()) askToken()
    }

    private fun switchLanguage() {
        Data.prefs(this).edit().putString("lang", if (Data.english(this)) "id" else "en").apply()
        for ((b, label) in labels) b.text = label()
        card.refresh()
    }

    private fun layers() {
        val hidden = HashSet(Data.hidden(this))
        val all = Data.markers(this)
        val names = CATEGORIES.map { c ->
            "${Data.categoryName(this, c.key)} (${all.count { it.cat == c.key }})"
        }.toTypedArray()
        val checked = BooleanArray(CATEGORIES.size) { CATEGORIES[it].key !in hidden }
        AlertDialog.Builder(this)
            .setTitle("Layer")
            .setMultiChoiceItems(names, checked) { _, i, on ->
                if (on) hidden.remove(CATEGORIES[i].key) else hidden.add(CATEGORIES[i].key)
                Data.setHidden(this, hidden)
            }
            .setPositiveButton("OK", null)
            .setNeutralButton(t("Semua", "All")) { _, _ -> Data.setHidden(this, emptySet()) }
            .setNegativeButton(t("Kosongkan", "None")) { _, _ ->
                Data.setHidden(this, CATEGORIES.map { it.key }.toSet())
            }
            .show()
    }

    private fun search() {
        val all = Data.markers(this)
        var found: List<Marker> = emptyList()
        val input = EditText(this).apply {
            hint = t("Nama tempat, quest, atau item", "Place, quest, or item")
            setSingleLine()
        }
        val adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, ArrayList())
        val list = ListView(this).apply { this.adapter = adapter }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(input)
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val dialog = AlertDialog.Builder(this).setView(box).create()
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim()
                found = if (q.length < 2) emptyList() else all.filter {
                    it.name.contains(q, true) || Data.categoryName(this@MainActivity, it.cat).contains(q, true)
                }.take(100)
                adapter.clear()
                adapter.addAll(found.map {
                    it.name + "\n" + Data.categoryName(this@MainActivity, it.cat) +
                        (if (it.region.isEmpty()) "" else " · " + it.region)
                })
            }
        })
        list.setOnItemClickListener { _, _, i, _ ->
            val m = found[i]
            Data.setHidden(this, Data.hidden(this) - m.cat) // layer penanda ikut dinyalakan
            dialog.dismiss()
            map.focus(m)
        }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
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
