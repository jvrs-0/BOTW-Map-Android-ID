package com.botwmap.nativemap

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class Marker(
    val cat: String, val name: String, val x: Float, val y: Float, val icon: String,
    val region: String, val tower: String, val kind: String, val descEn: String, val descId: String
)

/** Urutan di sini = urutan di daftar layer. */
class Category(val key: String, val id: String, val en: String)

val CATEGORIES = listOf(
    Category("tower", "Sheikah Tower", "Sheikah Tower"),
    Category("shrine", "Shrine", "Shrine"),
    Category("beast", "Divine Beast", "Divine Beast"),
    Category("lab", "Lab Kuno", "Tech Lab"),
    Category("seed", "Korok Seed", "Korok Seed"),
    Category("memory", "Memory", "Memory"),
    Category("treasure", "Peti Harta", "Treasure"),
    Category("mainquest", "Quest Utama", "Main Quest"),
    Category("shrinequest", "Quest Shrine", "Shrine Quest"),
    Category("sidequest", "Quest Sampingan", "Side Quest"),
    Category("objective", "Tujuan Quest", "Quest Objective"),
    Category("stable", "Stable", "Stable"),
    Category("village", "Desa", "Village"),
    Category("settlement", "Permukiman", "Settlement"),
    Category("inn", "Penginapan", "Inn"),
    Category("store", "Toko Umum", "General Store"),
    Category("armor", "Toko Armor", "Armor Shop"),
    Category("dye", "Toko Pewarna", "Dye Shop"),
    Category("jewelry", "Toko Permata", "Jewelry Shop"),
    Category("fountain", "Great Fairy", "Great Fairy"),
    Category("statue", "Patung Dewi", "Goddess Statue"),
    Category("pot", "Panci Masak", "Cooking Pot"),
    Category("talus", "Stone Talus", "Stone Talus"),
    Category("hinox", "Hinox", "Hinox"),
    Category("lynel", "Lynel", "Lynel"),
    Category("molduga", "Molduga", "Molduga"),
    Category("guardian", "Guardian", "Guardian")
)

object Data {
    @Volatile private var cache: List<Marker>? = null

    @Synchronized
    fun markers(context: Context): List<Marker> = cache ?: run {
        val t = context.assets.open("app/native.json").bufferedReader().use { it.readText() }
        val a = JSONObject(t).getJSONArray("markers")
        (0 until a.length()).map { i ->
            val m = a.getJSONObject(i)
            Marker(m.getString("c"), m.getString("n"), m.getDouble("x").toFloat(), m.getDouble("y").toFloat(),
                m.getString("i"), m.optString("r"), m.optString("t"), m.optString("k"),
                m.optString("de"), m.optString("di"))
        }.also { cache = it }
    }

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("p", Context.MODE_PRIVATE)
    fun english(context: Context) = prefs(context).getString("lang", "id") == "en"
    fun hidden(context: Context): Set<String> = HashSet(prefs(context).getStringSet("hidden", emptySet()).orEmpty())
    fun setHidden(context: Context, keys: Set<String>) = prefs(context).edit().putStringSet("hidden", HashSet(keys)).apply()

    fun categoryName(context: Context, key: String): String {
        val c = CATEGORIES.firstOrNull { it.key == key } ?: return key
        return if (english(context)) c.en else c.id
    }
}
