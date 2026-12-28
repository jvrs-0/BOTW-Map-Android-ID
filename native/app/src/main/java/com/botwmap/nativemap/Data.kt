package com.botwmap.nativemap

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Marker(
    val id: String, val cat: String, val name: String, val x: Float, val y: Float, val icon: String,
    val region: String = "", val tower: String = "", val kind: String = "",
    val descEn: String = "", val descId: String = "", val quest: String = "",
    val masterOnly: Boolean = false
) {
    /** Kunci di daftar "selesai". Penanda quest ikut status quest-nya. */
    val doneKey get() = if (quest.isEmpty()) id else "q:$quest"
}

class Quest(val key: String, val cat: String, val name: String, val x: Float, val y: Float,
            val descEn: String, val descId: String) {
    fun marker() = Marker("", cat + "quest", name, x, y,
        if (cat == "shrine") "icons_30.png" else if (cat == "main") "icons_31.png" else "icons_05.png",
        descEn = descEn, descId = descId, quest = key)
}

class Material(val id: String, val name: String, val cat: String, val points: IntArray)

class Equip(val key: String, val name: String, val type: String, val atk: Int, val dur: Int, val def: Int,
            val spots: IntArray)

/** Penanda untuk satu perlengkapan; x < 0 berarti tanpa lokasi peti. */
fun Equip.marker(context: Context): Marker {
    val en = Data.english(context)
    val stats = listOfNotNull(
        if (atk > 0) "${if (en) "Attack" else "Serang"} $atk" else null,
        if (def > 0) "${if (en) "Defense" else "Tahan"} $def" else null,
        if (dur > 0) "${if (en) "Durability" else "Daya tahan"} $dur" else null
    ).joinToString(" · ")
    val has = spots.size >= 2
    val note = if (has) "" else if (en) "No chest location in the data." else "Lokasi peti tidak ada di data."
    return Marker("e:$key", "equip", name, if (has) spots[0].toFloat() else -1f, if (has) spots[1].toFloat() else -1f,
        "", kind = stats, descEn = note, descId = note)
}

class Db(val markers: List<Marker>, val quests: List<Quest>, val materials: List<Material>,
         val equips: List<Equip>, val flags: JSONObject)

/** Urutan di sini = urutan di daftar layer. */
class Category(val key: String, val group: String, val id: String, val en: String)

val GROUPS = listOf("explore" to ("Jelajah" to "Explore"), "collect" to ("Koleksi" to "Collectibles"),
    "quest" to ("Quest" to "Quests"), "place" to ("Lokasi" to "Places"),
    "boss" to ("Boss" to "Bosses"), "monster" to ("Monster" to "Monsters"))

val CATEGORIES = listOf(
    Category("tower", "explore", "Sheikah Tower", "Sheikah Tower"),
    Category("shrine", "explore", "Shrine", "Shrine"),
    Category("beast", "explore", "Divine Beast", "Divine Beast"),
    Category("lab", "explore", "Lab Kuno", "Tech Lab"),
    Category("fountain", "explore", "Great Fairy", "Great Fairy"),
    Category("seed", "collect", "Korok Seed", "Korok Seed"),
    Category("memory", "collect", "Memory", "Memory"),
    Category("treasure", "collect", "Peti Harta", "Treasure"),
    Category("mainquest", "quest", "Quest Utama", "Main Quest"),
    Category("shrinequest", "quest", "Quest Shrine", "Shrine Quest"),
    Category("sidequest", "quest", "Quest Sampingan", "Side Quest"),
    Category("objective", "quest", "Tujuan Quest", "Quest Objective"),
    Category("stable", "place", "Stable", "Stable"),
    Category("village", "place", "Desa", "Village"),
    Category("settlement", "place", "Permukiman", "Settlement"),
    Category("inn", "place", "Penginapan", "Inn"),
    Category("store", "place", "Toko Umum", "General Store"),
    Category("armor", "place", "Toko Armor", "Armor Shop"),
    Category("dye", "place", "Toko Pewarna", "Dye Shop"),
    Category("jewelry", "place", "Toko Permata", "Jewelry Shop"),
    Category("statue", "place", "Patung Dewi", "Goddess Statue"),
    Category("pot", "place", "Panci Masak", "Cooking Pot"),
    Category("talus", "boss", "Stone Talus", "Stone Talus"),
    Category("hinox", "boss", "Hinox", "Hinox"),
    Category("lynel", "boss", "Lynel", "Lynel"),
    Category("molduga", "boss", "Molduga", "Molduga"),
    Category("guardian", "monster", "Guardian", "Guardian"),
    Category("bokoblin", "monster", "Bokoblin", "Bokoblin"),
    Category("moblin", "monster", "Moblin", "Moblin"),
    Category("lizalfos", "monster", "Lizalfos", "Lizalfos"),
    Category("keese", "monster", "Keese", "Keese"),
    Category("chuchu", "monster", "Chuchu", "Chuchu"),
    Category("octorok", "monster", "Octorok", "Octorok"),
    Category("airoctarock", "monster", "Sky Octorok", "Sky Octorok"),
    Category("wizzrobe", "monster", "Wizzrobe", "Wizzrobe"),
    Category("yiga", "monster", "Yiga Clan", "Yiga Clan")
)

private fun <T> JSONArray.objects(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }
private fun JSONArray.ints() = IntArray(length()) { getInt(it) }

// versi format save yang dikenal (sama dengan save_upload.js)
private val SAVE_VERSIONS = intArrayOf(0x24E2, 0x24EE, 0x2588, 0x29C0, 0x2A46, 0x3EF8, 0x3EF9,
    0x471A, 0x471B, 0x471E, 0x4730)

object Data {
    @Volatile private var cache: Db? = null

    @Synchronized
    fun db(context: Context): Db = cache ?: run {
        val j = JSONObject(context.assets.open("app/native.json").bufferedReader().use { it.readText() })
        Db(
            j.getJSONArray("markers").objects { m ->
                Marker(m.getString("id"), m.getString("c"), m.getString("n"),
                    m.getDouble("x").toFloat(), m.getDouble("y").toFloat(), m.getString("i"),
                    m.optString("r"), m.optString("t"), m.optString("k"),
                    m.optString("de"), m.optString("di"), m.optString("q"), m.has("h"))
            },
            j.getJSONArray("quests").objects { q ->
                Quest(q.getString("k"), q.getString("c"), q.getString("n"),
                    q.getDouble("x").toFloat(), q.getDouble("y").toFloat(), q.getString("de"), q.getString("di"))
            },
            j.getJSONArray("materials").objects { m ->
                Material(m.getString("id"), m.getString("n"), m.getString("c"), m.getJSONArray("p").ints())
            },
            j.getJSONArray("equips").objects { e ->
                val p = e.getJSONArray("p")
                val spots = IntArray(p.length() * 2) { p.getJSONArray(it / 2).getInt(it % 2) }
                Equip(e.getString("k"), e.getString("n"), e.getString("t"),
                    e.getInt("atk"), e.getInt("dur"), e.getInt("def"), spots)
            },
            j.getJSONObject("flags")
        ).also { cache = it }
    }

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("p", Context.MODE_PRIVATE)
    fun english(context: Context) = prefs(context).getString("lang", "id") == "en"

    private fun set(context: Context, key: String): Set<String> =
        HashSet(prefs(context).getStringSet(key, emptySet()).orEmpty())
    private fun put(context: Context, key: String, value: Set<String>) =
        prefs(context).edit().putStringSet(key, HashSet(value)).apply()

    // lapisan musuh ribuan titik: mati secara bawaan, dimatikan sekali saja
    private val ENEMY_LAYERS = setOf("bokoblin", "moblin", "lizalfos", "keese", "chuchu", "octorok",
        "airoctarock", "wizzrobe", "yiga")

    fun hidden(context: Context): Set<String> {
        if (!prefs(context).getBoolean("enemyInit", false)) {
            prefs(context).edit().putStringSet("hidden", HashSet(set(context, "hidden") + ENEMY_LAYERS))
                .putBoolean("enemyInit", true).apply()
        }
        return set(context, "hidden")
    }

    fun master(context: Context) = prefs(context).getBoolean("master", false)
    fun trial(context: Context) = prefs(context).getBoolean("trial", false)
    private fun points(context: Context) = prefs(context).getInt("points", 0)

    /** Level dunia 1..4 dari catatan kill di save; Master Mode naik satu. */
    fun worldLevel(context: Context): Int {
        val power = points(context) * 0.014
        val level = if (power >= 48) 4 else if (power >= 32) 3 else if (power >= 16) 2 else 1
        return if (master(context)) minOf(4, level + 1) else level
    }

    private var enemyFile: JSONObject? = null

    @Synchronized
    private fun enemies(context: Context): JSONObject = enemyFile
        ?: JSONObject(context.assets.open("app/enemies.json").bufferedReader().use { it.readText() })
            .also { enemyFile = it }

    private var markerKey = ""
    private var markerList: List<Marker> = emptyList()

    /** Semua penanda untuk mode, trial, dan level musuh saat ini. */
    @Synchronized
    fun markers(context: Context): List<Marker> {
        val master = master(context)
        val trial = trial(context)
        val points = points(context)
        val key = "$master/$trial/$points"
        if (key == markerKey) return markerList
        val file = enemies(context)
        val out = ArrayList<Marker>(db(context).markers.filter { master || !it.masterOnly })
        val power = points * 0.014
        val chains = file.getJSONObject("chains")
        fun add(list: String, prefix: String) {
            val all = file.getJSONArray(list)
            for (i in 0 until all.length()) {
                val e = all.getJSONObject(i)
                val species = e.optString("s")
                var tier = 0
                val steps = chains.optJSONArray(species)
                if (steps != null) {
                    for (t in 0 until steps.length()) if (power >= steps.getDouble(t)) tier = t
                    tier = minOf(3, tier)
                    if (master) tier = if (species == "AssassinSeries") minOf(1, tier + 1) else tier + 1
                }
                val variants = e.getJSONArray("v")
                val v = variants.getJSONArray(minOf(tier, variants.length() - 1))
                val gold = e.optString("g")
                val name = if (tier >= 4 && gold.isNotEmpty()) gold else v.getString(0)
                val weapons = v.getString(1)
                val x = e.getInt("x")
                val y = e.getInt("y")
                out.add(Marker("$prefix:${e.getString("c")}:$x:$y", e.getString("c"), name,
                    x.toFloat(), y.toFloat(), e.getString("i"),
                    descEn = if (weapons.isEmpty()) "" else "Weapons: $weapons",
                    descId = if (weapons.isEmpty()) "" else "Senjata: $weapons"))
            }
        }
        add("base", "en")
        if (trial) add("trial", "et")
        if (master) add("master", "em")
        markerKey = key
        markerList = out
        return out
    }
    fun setHidden(context: Context, keys: Set<String>) = put(context, "hidden", keys)
    fun materials(context: Context) = set(context, "mats")
    fun setMaterials(context: Context, ids: Set<String>) = put(context, "mats", ids)
    fun hideDone(context: Context) = prefs(context).getBoolean("hideDone", false)
    fun setHideDone(context: Context, on: Boolean) = prefs(context).edit().putBoolean("hideDone", on).apply()

    fun saved(context: Context) = set(context, "done_save")
    fun done(context: Context): Set<String> = saved(context) + set(context, manualKey(context))
    // profil bawaan memakai kunci lama, jadi tanda yang sudah ada tidak hilang
    fun profile(context: Context) = prefs(context).getString("profile", "") ?: ""
    fun manualKey(context: Context, name: String = profile(context)) = if (name.isEmpty()) "done_manual" else "done_manual:$name"
    fun toggleManual(context: Context, key: String) {
        val now = set(context, manualKey(context))
        put(context, manualKey(context), if (key in now) now - key else now + key)
    }
    fun clearSave(context: Context) {
        prefs(context).edit().remove("points").apply()
        put(context, "done_save", emptySet())
    }

    /** Membaca game_data.sav (hanya baca). Mengembalikan jumlah yang selesai, atau null bila bukan save BOTW. */
    fun readSave(context: Context, bytes: ByteArray): Int? {
        if (bytes.size < 1024) return null
        val buf = ByteBuffer.wrap(bytes)
        // Switch = little endian, Wii U (Cemu) = big endian
        val order = listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)
            .firstOrNull { buf.order(it).getInt(0) in SAVE_VERSIONS } ?: return null
        buf.order(order)
        // caption.sav dan option.sav jauh lebih kecil dari save utama
        if ((bytes.size - 12) / 8 < 10000) return null
        val flags = db(context).flags
        val found = HashSet<String>()
        val kills = enemies(context).getJSONObject("kills")
        var points = 0
        var o = 12
        while (o + 8 <= bytes.size) {
            if (buf.getInt(o + 4) != 0) {
                val hash = (buf.getInt(o).toLong() and 0xFFFFFFFFL).toString()
                val kill = kills.optJSONArray(hash)
                if (kill != null) points += kill.getInt(0) * buf.getInt(o + 4).coerceIn(0, kill.getInt(1))
                val keys = flags.optJSONArray(hash)
                if (keys != null) for (i in 0 until keys.length()) found.add(keys.getString(i))
            }
            o += 8
        }
        prefs(context).edit().putInt("points", points).apply()
        put(context, "done_save", found)
        return found.size
    }

    fun categoryName(context: Context, key: String): String {
        val en = english(context)
        if (key == "equip") return if (en) "Equipment" else "Perlengkapan"
        val c = CATEGORIES.firstOrNull { it.key == key } ?: return key
        return if (en) c.en else c.id
    }
}
