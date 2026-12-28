package com.botwmap.nativemap

import android.content.Context
import android.graphics.PointF
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Suara navigasi, mengikuti app/voice/voice-nav.js versi lama.
 * Satu untuk aplikasi dan overlay, jadi posisi yang masuk dua kali tidak diucapkan dua kali.
 */
object Voice {
    private const val ARRIVE_M = 35f
    private const val HYSTERESIS_M = 80f
    private const val OFF_WAIT = 6000L
    private const val OFF_COOLDOWN = 22000L

    /** Kode paket dan namanya; "" berarti suara mati. */
    val PACKS = listOf(
        "" to "Mati / Off",
        "id_kakak" to "Kakak (Indonesia, elevenlabs.io)",
        "id_adik" to "Adik (Indonesia, elevenlabs.io)",
        "zelda" to "Zelda (中文)",
        "yujie" to "Yujie (中文)",
        "en" to "English"
    )

    private var player: MediaPlayer? = null
    private val queue = java.util.ArrayDeque<String>()
    private var app: Context? = null

    private var target: Marker? = null
    private var passed300 = false
    private var passed100 = false
    private var passedArrive = false
    private var last: PointF? = null
    private var offSince = 0L
    private var offSpoken = 0L

    private fun prefs(c: Context) = c.getSharedPreferences("voice", Context.MODE_PRIVATE)

    fun pack(c: Context): String = prefs(c).getString("pack", null) ?: if (Data.english(c)) "en" else "id_kakak"

    /** Volume suara navigasi 0..100, di dalam batas volume media HP. */
    fun volume(c: Context): Int = prefs(c).getInt("volume", 100)

    fun setVolume(c: Context, value: Int) {
        prefs(c).edit().putInt("volume", value).apply()
        player?.let { val g = gain(c); it.setVolume(g, g) }
    }

    // dikuadratkan supaya perubahan di slider terasa merata di telinga
    private fun gain(c: Context) = (volume(c) / 100f).let { it * it }

    /** Contoh suara setelah slider dilepas. */
    fun sample(c: Context) = speak(c, listOf("dist_100"))

    fun choose(c: Context, pack: String) {
        prefs(c).edit().putString("pack", pack).apply()
        silence()
        speak(c, listOf("welcome", "dir_ne", "dist_100"))
    }

    private fun metres(a: PointF, m: Marker) = hypot(m.x - a.x, m.y - a.y) / 2

    private fun bearing(a: PointF, m: Marker) =
        (Math.toDegrees(atan2((m.x - a.x).toDouble(), (a.y - m.y).toDouble())) + 360) % 360

    private fun direction(deg: Double) =
        listOf("n", "ne", "e", "se", "s", "sw", "w", "nw")[((deg + 22.5) / 45).toInt() % 8].let { "dir_$it" }

    private fun distance(d: Float) = when {
        d <= 75 -> "dist_50"
        d <= 125 -> "dist_100"
        d <= 175 -> "dist_150"
        d <= 250 -> "dist_200"
        d <= 350 -> "dist_300"
        d <= 450 -> "dist_400"
        d <= 650 -> "dist_500"
        d <= 1000 -> "dist_800"
        else -> "dist_far"
    }

    private fun reset(m: Marker?, p: PointF?) {
        target = m
        val d = if (m != null && p != null) metres(p, m) else Float.MAX_VALUE
        passed300 = d <= 300
        passed100 = d <= 100
        passedArrive = d <= ARRIVE_M
        last = p?.let { PointF(it.x, it.y) }
        offSince = 0
    }

    /** Tujuan baru: kalimat pembuka, lalu arah dan jarak. */
    fun start(c: Context, prefix: String, m: Marker, p: PointF?) {
        reset(m, p)
        val clips = arrayListOf(prefix)
        if (p != null) {
            val d = metres(p, m)
            if (d <= ARRIVE_M) clips.add("arrived")
            else { clips.add(direction(bearing(p, m))); clips.add(distance(d)) }
        }
        speak(c, clips)
    }

    fun finished(c: Context) {
        target = null
        speak(c, listOf("all_done"))
    }

    fun stop() {
        target = null
        silence()
    }

    /** Dipanggil setiap posisi Link berubah. */
    fun update(c: Context, p: PointF, m: Marker) {
        if (target !== m) { reset(m, p); return }
        val d = metres(p, m)
        if (passedArrive && d > ARRIVE_M + HYSTERESIS_M) passedArrive = false
        if (passed100 && d > 100 + HYSTERESIS_M) passed100 = false
        if (passed300 && d > 300 + HYSTERESIS_M) passed300 = false
        val dir = direction(bearing(p, m))
        if (d <= ARRIVE_M && !passedArrive) {
            passedArrive = true; passed100 = true; passed300 = true
            val extra = when (m.cat) {
                "seed" -> "korok_near"
                "shrine" -> "shrine_near"
                "chest" -> "chest_near"
                "equip" -> "equip_near"
                else -> null
            }
            speak(c, listOfNotNull("arrived", extra))
        } else if (d <= 100 && !passed100) {
            passed100 = true; passed300 = true
            speak(c, listOf(dir, "dist_100"), interrupt = false)
        } else if (d <= 300 && !passed300) {
            passed300 = true
            speak(c, listOf(dir, "dist_300"), interrupt = false)
        }
        offCourse(c, p, m, d, dir)
    }

    private fun offCourse(c: Context, p: PointF, m: Marker, d: Float, dir: String) {
        val from = last ?: run { last = PointF(p.x, p.y); return }
        // gerakan dikumpulkan sampai cukup panjang untuk menentukan arah
        val step = hypot(p.x - from.x, p.y - from.y) / 2
        if (step < 1.2f) return
        last = PointF(p.x, p.y)
        if (d <= 60 || step > 150) return
        val heading = (Math.toDegrees(atan2((p.x - from.x).toDouble(), (from.y - p.y).toDouble())) + 360) % 360
        val diff = abs(((heading - bearing(p, m)) % 360 + 540) % 360 - 180)
        val now = SystemClock.elapsedRealtime()
        if (diff > 120) {
            if (offSince == 0L) offSince = now
            else if (now - offSince >= OFF_WAIT && now - offSpoken >= OFF_COOLDOWN) {
                offSpoken = now
                offSince = now
                speak(c, listOf("off_course", dir), interrupt = false)
            }
        } else if (diff < 85) offSince = 0
    }

    private fun silence() {
        queue.clear()
        player?.release()
        player = null
    }

    private fun speak(c: Context, clips: List<String>, interrupt: Boolean = true) {
        app = c.applicationContext
        if (pack(c).isEmpty()) return
        if (interrupt) silence()
        clips.forEach { queue.add(it) }
        if (player == null) next()
    }

    private fun next() {
        player?.release()
        player = null
        val c = app ?: return
        val clip = queue.poll() ?: return
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            c.assets.openFd("app/voice/${pack(c)}/$clip.mp3").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setOnCompletionListener { next() }
            p.prepare()
            val g = gain(c)
            p.setVolume(g, g)
            p.start()
            player = p
        } catch (e: Exception) {
            p.release()
            next()
        }
    }
}
