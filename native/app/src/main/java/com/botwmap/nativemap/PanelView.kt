package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

private fun pill(fill: Long, stroke: Long, r: Float) = android.graphics.drawable.GradientDrawable().apply {
    setColor(fill.toInt()); setStroke(2, stroke.toInt()); cornerRadius = r
}

private class Row(
    val title: String, val sub: String = "", val icon: String = "", val trailing: String = "",
    val header: Boolean = false, val dim: Boolean = false,
    val onTrailing: (() -> Unit)? = null, val onClick: (() -> Unit)? = null
)

/** Panel: Jelajah, Bahan, Quest, Perlengkapan, Progres. */
@SuppressLint("ViewConstructor")
class PanelView(
    context: Context, search: Boolean,
    private val onLoadSave: (() -> Unit)?,
    private val onFocus: (Marker, IntArray) -> Unit,
    onClose: () -> Unit
) : LinearLayout(context) {
    private val db = Data.db(context)
    private var tab = 0
    private var query = ""
    private val open = HashSet<String>()
    private var rows: List<Row> = emptyList()
    private val icons = HashMap<String, Bitmap>()
    private val tabs = ArrayList<TextView>()
    private var input: EditText? = null
    private lateinit var list: ListView

    private val adapter = object : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(i: Int): Any = rows[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View = bind(old as? LinearLayout ?: rowView(), rows[i])
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun t(id: String, en: String) = if (Data.english(context)) en else id

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.TRANSPARENT)
        background = pill(0xF21B2E45, 0xFF4A6472, dp(16).toFloat())
        setPadding(dp(8), dp(8), dp(8), dp(8))
        isClickable = true
        val bar = LinearLayout(context)
        for (i in 0 until 2) {
            val v = TextView(context).apply {
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener { tab = i; reload() }
            }
            tabs.add(v)
            bar.addView(v, LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        }
        val close = TextView(context).apply {
            text = "✕"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { onClose() }
        }
        bar.addView(close, LayoutParams(dp(30), -1))
        addView(bar)
        if (search) {
            val e = EditText(context).apply {
                setSingleLine()
                textSize = 14f
                setTextColor(Color.WHITE)
                setHintTextColor(Color.parseColor("#7F8AA5"))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { query = s.toString().trim(); reload() }
                })
            }
            input = e
            e.background = context.glass(14)
            e.setPadding(dp(14), dp(10), dp(14), dp(10))
            addView(e, LayoutParams(-1, -2).apply { topMargin = dp(10) })
            addView(TextView(context).apply {
                text = "★  KATEGORI"; textSize = 13f; letterSpacing = 0.15f
                setTextColor(0xFFF2C94C.toInt()); setPadding(dp(6), dp(10), 0, dp(4))
            })
        }
        list = ListView(context)
        list.divider = null
        list.adapter = adapter
        list.setOnItemClickListener { _, _, i, _ -> rows[i].onClick?.invoke() }
        addView(list, LayoutParams(-1, 0, 1f))
        reload()
    }

    fun reload() {
        val names = listOf(t("Jelajah", "Explore"), t("Bahan", "Items"))
        tabs.forEachIndexed { i, v ->
            v.text = names[i]
            v.setTextColor(if (i == tab) 0xFF0B1A28.toInt() else 0xFFE8F4FF.toInt())
            v.background = pill(if (i == tab) 0xFF6CC6EE else 0xFF2A3F58, 0xFF4A6472, dp(22).toFloat())
        }
        input?.hint = t("Cari nama…", "Search name…")
        rows = if (tab == 1) materials() else if (query.length >= 2) results() + (quests() + equips()).filter { !it.header } else layers()
        adapter.notifyDataSetChanged()
    }

    private fun matches(name: String) = query.isEmpty() || name.contains(query, true)

    private fun group(key: String, title: String, trailing: String = "", onTrailing: (() -> Unit)? = null): Row {
        val shown = key in open || query.isNotEmpty()
        return Row((if (shown) "⌄   " else "›   ") + title, header = true, trailing = trailing, onTrailing = onTrailing,
            onClick = { if (!open.remove(key)) open.add(key); reload() })
    }

    private fun layers(): List<Row> {
        val out = ArrayList<Row>()
        val hidden = Data.hidden(context)
        val count = db.markers.groupingBy { it.cat }.eachCount()
        val iconOf = db.markers.associate { it.cat to it.icon }
        out.add(Row(t("Pilih semua", "Select all"), onClick = { Data.setHidden(context, emptySet()); reload() }))
        out.add(Row(t("Hapus semua", "Clear all"),
            onClick = { Data.setHidden(context, CATEGORIES.map { it.key }.toSet()); reload() }))
        for ((g, label) in GROUPS) {
            val cats = CATEGORIES.filter { it.group == g }
            val keys = cats.map { it.key }.toSet()
            if (g == "place") {
                out.add(group("eq", t("Perlengkapan", "Equipment")))
                if ("eq" in open) out.addAll(equips())
            }
            val on = keys.any { it !in hidden }
            out.add(group("g$g", t(label.first, label.second) + "   " + cats.size,
                if (on) t("Hapus", "Clear") else t("Pilih", "Select")) {
                Data.setHidden(context, if (on) Data.hidden(context) + keys else Data.hidden(context) - keys)
                reload()
            })
            if ("g$g" !in open) continue
            for (c in cats) out.add(Row(Data.categoryName(context, c.key), icon = iconOf[c.key].orEmpty(),
                trailing = "${count[c.key] ?: 0}", dim = c.key in hidden,
                onClick = {
                    val now = Data.hidden(context)
                    Data.setHidden(context, if (c.key in now) now - c.key else now + c.key)
                    reload()
                }))
        }
        out.add(group("ql", t("Daftar Quest", "Quest List")))
        if ("ql" in open) out.addAll(quests())
        out.add(group("prog", t("Progres", "Progress")))
        if ("prog" in open) out.addAll(progress())
        out.add(Row("BOTW Map Native · © yalincc (MIT)", t("Terjemahan Indonesia oleh jvrs-0", "Indonesian translation by jvrs-0"), dim = true))
        return out
    }

    fun showProgress() {
        tab = 0
        query = ""
        input?.setText("")
        open.add("prog")
        reload()
        list.setSelection(rows.indexOfFirst { it.title.endsWith(t("Progres", "Progress")) })
    }

    private fun results(): List<Row> = db.markers.filter {
        matches(it.name) || matches(Data.categoryName(context, it.cat))
    }.take(100).map { m ->
        Row(m.name, Data.categoryName(context, m.cat) + if (m.region.isEmpty()) "" else " · " + m.region, m.icon,
            onClick = {
                Data.setHidden(context, Data.hidden(context) - m.cat) // layer penanda ikut dinyalakan
                onFocus(m, IntArray(0))
            })
    }

    private fun materials(): List<Row> {
        val out = ArrayList<Row>()
        val selected = Data.materials(context)
        if (selected.isNotEmpty()) out.add(Row(t("Hapus semua pilihan", "Clear selection") + " (${selected.size})",
            onClick = { Data.setMaterials(context, emptySet()); reload() }))
        val groups = listOf("plant" to t("Tanaman", "Plants"), "mushroom" to t("Jamur", "Mushrooms"),
            "fruit" to t("Buah", "Fruit"), "insect" to t("Serangga", "Insects"),
            "fish" to t("Ikan", "Fish"), "ore" to t("Mineral", "Minerals"))
        for ((g, label) in groups) {
            val items = db.materials.filter { it.cat == g && matches(it.name) }
            if (items.isEmpty()) continue
            out.add(group("m$g", "$label (${items.size})"))
            if ("m$g" !in open && query.isEmpty()) continue
            for (m in items) out.add(Row(m.name,
                trailing = "${m.points.size / 2}  " + if (m.id in selected) "☑" else "☐",
                onClick = {
                    val now = Data.materials(context)
                    Data.setMaterials(context, if (m.id in now) now - m.id else now + m.id)
                    reload()
                }))
        }
        return out
    }

    private fun quests(): List<Row> {
        val out = ArrayList<Row>()
        val done = Data.done(context)
        val groups = listOf("main" to t("Quest Utama", "Main Quests"), "shrine" to t("Quest Shrine", "Shrine Quests"),
            "side" to t("Quest Sampingan", "Side Quests"))
        for ((g, label) in groups) {
            val all = db.quests.filter { it.cat == g }
            val items = all.filter { matches(it.name) }
            if (items.isEmpty()) continue
            out.add(group("q$g", label, "${all.count { "q:${it.key}" in done }}/${all.size}"))
            if ("q$g" !in open && query.isEmpty()) continue
            for (q in items) {
                val ok = "q:${q.key}" in done
                if (ok && Data.hideDone(context)) continue
                out.add(Row(q.name, trailing = if (ok) "✓" else "", dim = ok, onClick = { onFocus(q.marker(), IntArray(0)) }))
            }
        }
        return out
    }

    private fun equips(): List<Row> {
        val out = ArrayList<Row>()
        val done = Data.done(context)
        val groups = listOf("sword" to t("Pedang satu tangan", "One-handed"), "claymore" to t("Pedang dua tangan", "Two-handed"),
            "spear" to t("Tombak", "Spears"), "bow" to t("Busur", "Bows"), "shield" to t("Perisai", "Shields"),
            "arrow" to t("Panah", "Arrows"), "other" to t("Lainnya", "Other"), "head" to t("Armor kepala", "Head armor"),
            "body" to t("Armor badan", "Body armor"), "legs" to t("Armor kaki", "Leg armor"))
        for ((g, label) in groups) {
            val all = db.equips.filter { it.type == g }
            val items = all.filter { matches(it.name) }
            if (items.isEmpty()) continue
            out.add(group("e$g", label, "${all.count { "e:${it.key}" in done }}/${all.size}"))
            if ("e$g" !in open && query.isEmpty()) continue
            for (e in items) {
                val ok = "e:${e.key}" in done
                val stats = listOfNotNull(
                    if (e.atk > 0) "${t("Serang", "Attack")} ${e.atk}" else null,
                    if (e.def > 0) "${t("Tahan", "Defense")} ${e.def}" else null,
                    if (e.dur > 0) "${t("Daya tahan", "Durability")} ${e.dur}" else null
                ).joinToString(" · ")
                val places = e.spots.size / 2
                out.add(Row(e.name, stats + if (places > 0) " · $places " + t("peti", "chests") else "",
                    trailing = if (ok) "✓" else "", onClick = {
                        val x = if (places > 0) e.spots[0].toFloat() else -1f
                        val y = if (places > 0) e.spots[1].toFloat() else -1f
                        val note = if (places > 0) "" else t("Lokasi peti tidak ada di data.", "No chest location in the data.")
                        onFocus(Marker("e:${e.key}", "equip", e.name, x, y, "", kind = stats,
                            descEn = note, descId = note), e.spots)
                    }))
            }
        }
        return out
    }

    private fun progress(): List<Row> {
        val out = ArrayList<Row>()
        val done = Data.done(context)
        val load = onLoadSave
        if (load != null) out.add(Row("📂  " + t("Muat game_data.sav", "Load game_data.sav"),
            t("Hanya dibaca, file tidak diubah", "Read only, the file is not changed"), onClick = { load() }))
        val hide = Data.hideDone(context)
        out.add(Row(t("Sembunyikan yang selesai", "Hide completed"), trailing = if (hide) "☑" else "☐",
            onClick = { Data.setHideDone(context, !hide); reload() }))
        if (Data.saved(context).isNotEmpty()) out.add(Row(t("Hapus progres dari save", "Clear save progress"),
            onClick = { Data.clearSave(context); reload() }))
        fun line(name: String, keys: List<String>) =
            out.add(Row(name, trailing = "${keys.count { it in done }}/${keys.size}"))
        for (c in listOf("shrine", "tower", "beast", "seed", "memory", "treasure", "talus", "hinox", "molduga"))
            line(Data.categoryName(context, c), db.markers.filter { it.cat == c }.map { it.doneKey })
        line("Quest", db.quests.map { "q:${it.key}" })
        // yang tercatat di save hanya senjata dan perisai (kompendium)
        line(t("Senjata (kompendium)", "Weapons (compendium)"),
            db.equips.filter { it.key.startsWith("Weapon_") }.map { "e:${it.key}" })
        return out
    }

    private fun rowView(): LinearLayout = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        addView(ImageView(context), LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        texts.addView(TextView(context).apply { textSize = 14f })
        texts.addView(TextView(context).apply { textSize = 11f; setTextColor(Color.parseColor("#8A96B0")) })
        addView(texts, LayoutParams(0, -2, 1f))
        addView(TextView(context).apply {
            textSize = 13f
            setPadding(dp(8), dp(4), 0, dp(4))
            setTextColor(Color.parseColor("#4DE1FF"))
        })
    }

    private fun icon(name: String): Bitmap? = icons[name] ?: try {
        context.assets.open("app/assets/icons/$name").use { BitmapFactory.decodeStream(it) }?.also { icons[name] = it }
    } catch (e: Exception) { null }

    private fun bind(v: LinearLayout, r: Row): View {
        val image = v.getChildAt(0) as ImageView
        val texts = v.getChildAt(1) as LinearLayout
        val title = texts.getChildAt(0) as TextView
        val sub = texts.getChildAt(1) as TextView
        val trailing = v.getChildAt(2) as TextView
        image.visibility = if (r.icon.isEmpty()) View.GONE else View.VISIBLE
        image.setImageBitmap(if (r.icon.isEmpty()) null else icon(r.icon))
        title.text = r.title
        title.setTextColor(if (r.dim) Color.parseColor("#7F8AA5") else Color.WHITE)
        sub.text = r.sub
        sub.visibility = if (r.sub.isEmpty()) View.GONE else View.VISIBLE
        trailing.text = r.trailing
        val action = r.onTrailing
        trailing.setOnClickListener(if (action == null) null else View.OnClickListener { action() })
        // tanpa aksi sendiri, ketukan diteruskan ke baris
        trailing.isClickable = action != null
        v.background = if (r.header) android.graphics.drawable.InsetDrawable(pill(0xFF263C57, 0xFF4A6472, dp(12).toFloat()), 0, dp(3), 0, dp(3)) else null
        v.setPadding(dp(12), dp(if (r.header) 14 else 10), dp(12), dp(if (r.header) 14 else 10))
        trailing.background = if (action == null) null else pill(0x00000000, 0xFF5B7890, dp(14).toFloat())
        trailing.setPadding(dp(10), dp(3), if (action == null) 0 else dp(10), dp(3))
        return v
    }
}
