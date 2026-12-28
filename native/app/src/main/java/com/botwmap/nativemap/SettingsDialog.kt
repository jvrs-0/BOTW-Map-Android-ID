package com.botwmap.nativemap

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private val DONE_TYPES = listOf(
    "Shrine" to listOf("shrine"), "Korok" to listOf("seed"), "Memory" to listOf("memory"),
    "Peti" to listOf("treasure"), "Tower" to listOf("tower"), "Divine Beast" to listOf("beast"),
    "Quest" to listOf("mainquest", "shrinequest", "sidequest", "objective"),
    "Boss" to listOf("talus", "hinox", "lynel", "molduga", "guardian")
)

/** Pengaturan tiga tab (Umum, Tampilan, Data) seperti APK lama. */
class SettingsDialog(
    private val activity: Activity,
    private val onOverlay: () -> Unit,
    private val onLanguage: () -> Unit,
    private val onVoice: () -> Unit,
    private val onToken: () -> Unit,
    private val onSave: () -> Unit
) {
    private val dialog = Dialog(activity)
    private var tab = 0
    private val prefs = Data.prefs(activity)
    private fun t(id: String, en: String) = if (Data.english(activity)) en else id
    private fun px(v: Int) = activity.px(v)

    fun show() {
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        build()
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            val screen = activity.resources.displayMetrics.widthPixels
            setLayout(minOf(px(360), screen - px(24)), ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
        }
    }

    private fun text(label: String, color: Int, size: Float = 14f) = TextView(activity).apply {
        text = label; textSize = size; setTextColor(color)
    }

    private fun option(label: String, on: Boolean, action: () -> Unit) =
        text(label, if (on) 0xFF4DE1FF.toInt() else 0xFFC9D6EA.toInt()).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(if (on) 0xFF152C40.toInt() else 0xFF111A33.toInt())
                cornerRadius = px(10).toFloat()
                setStroke(px(1), if (on) 0xFF4DE1FF.toInt() else 0xFF2A3A58.toInt())
            }
            setPadding(px(12), px(9), px(12), px(9))
            setOnClickListener { action(); build() }
        }

    /** Judul lalu pilihan, maksimal [perLine] per baris. */
    private fun LinearLayout.section(title: String, options: List<TextView>, perLine: Int = 2) {
        addView(text(title, 0xFFE8CF8C.toInt(), 15f).apply { setPadding(0, px(14), 0, px(6)) })
        for (group in options.chunked(perLine)) {
            val line = LinearLayout(activity)
            for (v in group) line.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = px(8) })
            addView(line, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) })
        }
    }

    private fun flag(key: String) = prefs.getBoolean(key, true)
    private fun toggle(label: String, key: String) =
        option(label, flag(key)) { prefs.edit().putBoolean(key, !flag(key)).apply() }

    private fun confirm(message: String, action: () -> Unit) {
        AlertDialog.Builder(activity).setMessage(message)
            .setPositiveButton("OK") { _, _ -> action() }
            .setNegativeButton(t("Batal", "Cancel"), null).show()
    }

    private fun leave(action: () -> Unit) { dialog.dismiss(); action() }

    private fun newProfile() {
        val input = android.widget.EditText(activity)
        AlertDialog.Builder(activity).setTitle(t("Nama profil", "Profile name")).setView(input)
            .setPositiveButton("OK") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val names = prefs.getStringSet("profiles", emptySet())!!
                    prefs.edit().putStringSet("profiles", names + name).putString("profile", name).apply()
                    build()
                }
            }.setNegativeButton(t("Batal", "Cancel"), null).show()
    }

    private fun names(label: String, group: String): List<TextView> {
        val on = prefs.getBoolean("name_$group", false)
        val zoom = prefs.getInt("zoom_$group", 1600)
        return listOf(
            option(label, on) { prefs.edit().putBoolean("name_$group", !on).apply() },
            option("≥$zoom%", false) {
                prefs.edit().putInt("zoom_$group", if (zoom >= 2000) 800 else if (zoom >= 1600) 2000 else 1600).apply()
            }
        )
    }

    private fun LinearLayout.sizes(title: String, key: String) {
        val size = prefs.getInt(key, 100)
        section(title, listOf(80 to t("Kecil", "Small"), 100 to t("Sedang", "Medium"), 140 to t("Besar", "Large")).map { (v, label) ->
            option(label, size == v) { prefs.edit().putInt(key, v).apply() }
        }, 3)
    }

    private fun advanced(body: LinearLayout) {
        val hz = prefs.getInt("adv_hz", 0)
        body.section(t("Refresh rate peta", "Map refresh rate"), listOf(0, 60, 90, 120).map { v ->
            option(if (v == 0) t("Sistem", "System") else "${v}Hz", hz == v) {
                prefs.edit().putInt("adv_hz", v).apply()
                activity.window.attributes = activity.window.attributes.apply { preferredRefreshRate = v.toFloat() }
            }
        }, 4)
        body.section(t("Bidang pandang", "View cone"), listOf(toggleOff(t("Tampilkan", "Show"), "layer_cone")), 1)
        body.sizes(t("Panah Link", "Link arrow"), "layer_arrow")
        body.sizes(t("Teks nama penanda", "Marker name text"), "layer_textsize")
        body.sizes(t("Teks nama wilayah", "Region name text"), "layer_regionsize")
    }

    private fun about(body: LinearLayout) {
        fun head(value: String) = body.addView(text(value, 0xFFE8CF8C.toInt(), 15f).apply { setPadding(0, px(14), 0, px(4)) })
        fun note(value: String) = body.addView(text(value, 0xFFC9D6EA.toInt(), 13f))
        val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
        head("BOTW Map Native")
        note(t("Versi ", "Version ") + version)
        head(t("Kredit", "Credits"))
        note(t("Peta asli, data, dan kode dasar: © 2026 yalincc (lisensi MIT).",
            "Original map, data and base code: © 2026 yalincc (MIT license)."))
        note(t("Port Android dan terjemahan Indonesia: jvrs-0.", "Android port and Indonesian translation: jvrs-0."))
        head(t("Suara", "Voices"))
        note(t("Semua suara buatan AI. Kakak dan Adik dibuat dengan elevenlabs.io. Zelda, Yujie, dan English berasal dari proyek asli.",
            "All voices are AI generated. Kakak and Adik were made with elevenlabs.io. Zelda, Yujie and English come from the original project."))
        head(t("Catatan", "Notice"))
        note(t("Proyek penggemar, tidak resmi, gratis, dan tidak berafiliasi dengan Nintendo. Konten dan aset game milik Nintendo.",
            "An unofficial, free fan project, not affiliated with Nintendo. Game content and assets belong to Nintendo."))
        body.section(t("Tautan", "Links"), listOf(
            option(t("Kode sumber", "Source code"), false) { open("https://github.com/jvrs-0/BOTW-Map-Android-ID") },
            option(t("Proyek asli", "Original project"), false) { open("https://github.com/yalincc/BOTWmap") }
        ))
    }

    private fun open(url: String) {
        try { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) { }
    }

    private fun toggleOff(label: String, key: String) =
        option(label, prefs.getBoolean(key, false)) { prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply() }

    private fun build() {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(14), px(16), px(16))
            background = GradientDrawable().apply {
                setColor(0xFA0D1224.toInt()); cornerRadius = px(16).toFloat(); setStroke(px(1), 0xFF2F5570.toInt())
            }
        }
        val head = LinearLayout(activity)
        head.addView(text(t("Pengaturan Peta", "Map Settings"), 0xFFF2C94C.toInt(), 17f), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(text("✕", 0xFF8FA6C4.toInt(), 18f).apply { setOnClickListener { dialog.dismiss() } })
        root.addView(head)
        val tabs = LinearLayout(activity)
        // 3 = pengaturan lanjutan (dibuka dari tautan di bawah), 4 = tentang
        listOf(0 to t("Umum", "General"), 1 to t("Tampilan", "Display"), 2 to "Data", 4 to t("Tentang", "About")).forEach { (i, label) ->
            val item = option(label, i == tab) { tab = i }.apply { maxLines = 1; setPadding(px(2), px(9), px(2), px(9)) }
            tabs.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = px(4) })
        }
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })

        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        when (tab) {
            0 -> {
                val english = Data.english(activity)
                body.section(t("Overlay mengambang", "Floating overlay"), listOf(
                    option(t("Nyalakan", "Start"), false) { leave(onOverlay) },
                    option(t("Suara navigasi", "Navigation voice"), false) { onVoice() }
                ))
                body.section(t("Bahasa", "Language"), listOf(
                    option("English", english) { if (!english) leave(onLanguage) },
                    option("Bahasa Indonesia", !english) { if (english) leave(onLanguage) }
                ))
                val hide = Data.hideDone(activity)
                val master = Data.master(activity)
                body.section(t("Mode Game", "Game mode") + " · " + t("Level musuh", "Enemy level") + " Lv" + Data.worldLevel(activity), listOf(
                    option(t("Mode Normal", "Normal Mode"), !master) { prefs.edit().putBoolean("master", false).apply() },
                    option("Master Mode", master) { prefs.edit().putBoolean("master", true).apply() }
                ))
                body.section(t("Penanda Selesai", "Completed markers"), listOf(
                    option("Default", !hide) { Data.setHideDone(activity, false) },
                    option(t("Sembunyikan", "Hide"), hide) { Data.setHideDone(activity, true) }
                ))
                if (hide) {
                    val keep = prefs.getStringSet("keepDone", emptySet())!!
                    body.section(t("Jenis yang disembunyikan", "Types to hide"), DONE_TYPES.map { (name, cats) ->
                        val on = cats.first() !in keep
                        option(name, on) {
                            prefs.edit().putStringSet("keepDone", if (on) keep + cats else keep - cats.toSet()).apply()
                        }
                    }, 3)
                }
                body.section("Token", listOf(option(t("Ubah token Recomp", "Change Recomp token"), false) { leave(onToken) }), 1)
            }
            1 -> {
                body.section(t("Tampilan Nama", "Marker names"), names(t("Jelajah", "Explore"), "explore") +
                    names(t("Peti", "Chests"), "chest") + names("Quest", "quest"))
                val size = prefs.getInt("layer_iconsize", 100)
                body.section(t("Ukuran ikon penanda", "Marker icon size"),
                    listOf(80 to t("Kecil", "Small"), 100 to t("Sedang", "Medium"), 130 to t("Besar", "Large")).map { (v, label) ->
                        option(label, size == v) { prefs.edit().putInt("layer_iconsize", v).apply() }
                    }, 3)
                body.section(t("Layer Tambahan", "Extra layers"), listOf(
                    toggle(t("Nama Wilayah", "Region names"), "layer_region"),
                    toggle(t("Jalur Naga", "Dragon paths"), "layer_dragon"),
                    toggle(t("Jejak Pemain", "Player trail"), "layer_trail"),
                    option(t("Musuh Trial DLC2", "DLC2 trial enemies"), Data.trial(activity)) {
                        prefs.edit().putBoolean("trial", !Data.trial(activity)).apply()
                    },
                    option(t("Jatuhan Naga", "Dragon drops"), prefs.getBoolean("layer_drops", false)) {
                        prefs.edit().putBoolean("layer_drops", !prefs.getBoolean("layer_drops", false)).apply()
                    },
                    option(t("Hapus Jejak", "Clear trail"), false) { Trail.points.clear(); prefs.edit().putLong("name_redraw", System.nanoTime()).apply() }
                ))
            }
            2 -> {
                body.section(t("Progres dari save", "Save progress"), listOf(
                    option(t("Muat Save", "Load save"), false) { leave(onSave) },
                    option(t("Hapus data save", "Clear save data"), false) {
                        confirm(t("Hapus progres dari save?", "Clear save progress?")) { Data.clearSave(activity) }
                    }
                ))
                val current = Data.profile(activity)
                val names = prefs.getStringSet("profiles", emptySet())!!
                body.section(t("Profil penanda manual", "Marker profile"), (listOf("") + names.sorted()).map { name ->
                    option(name.ifEmpty { t("Bawaan", "Default") }, name == current) {
                        prefs.edit().putString("profile", name).apply()
                    }
                } + option(t("+ Baru", "+ New"), false) { newProfile() })
                if (current.isNotEmpty()) body.section("", listOf(option(t("Hapus profil ini", "Delete this profile"), false) {
                    confirm(t("Hapus profil $current?", "Delete profile $current?")) {
                        prefs.edit().remove(Data.manualKey(activity)).remove("profile").putStringSet("profiles", names - current).apply()
                        build()
                    }
                }), 1)
                body.section(t("Penanda manual", "Manual marks"), listOf(
                    option(t("Kosongkan", "Clear all"), false) {
                        confirm(t("Hapus semua tanda Selesai manual?", "Remove all manual marks?")) {
                            prefs.edit().remove(Data.manualKey(activity)).apply()
                        }
                    }
                ), 1)
            }
        }
        if (tab == 3) advanced(body)
        if (tab == 4) about(body)
        val scroll = ScrollView(activity).apply { addView(body) }
        val max = activity.resources.displayMetrics.heightPixels * 55 / 100
        root.addView(object : android.widget.FrameLayout(activity) {
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, android.view.View.MeasureSpec.makeMeasureSpec(max, android.view.View.MeasureSpec.AT_MOST))
        }.apply { addView(scroll) })
        if (tab < 3) root.addView(text(t("Pengaturan lanjutan lainnya", "More advanced settings"), 0xFF8FA6C4.toInt(), 13f).apply {
            setPadding(0, px(12), 0, 0)
            setOnClickListener { tab = 3; build() }
        })
        if (tab != 4) root.addView(text(t("Kembalikan ke Default", "Restore defaults"), 0xFF8FA6C4.toInt(), 13f).apply {
            gravity = Gravity.END
            setPadding(0, px(12), 0, 0)
            setOnClickListener {
                prefs.edit().remove("hideDone").remove("keepDone").remove("layer_region").remove("layer_dragon").remove("layer_drops").remove("layer_iconsize").remove("layer_arrow").remove("layer_cone")
                    .remove("layer_textsize").remove("layer_regionsize").remove("adv_hz")
                    .remove("master").remove("trial").apply()
                build()
            }
        })
        dialog.setContentView(root)
    }
}
