package com.botwmap.nativemap

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import org.json.JSONObject
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.roundToInt

private class Marker(val x: Float, val y: Float, val icon: String)

private val ICONS = ("tower:01 shrine:03 beast:31 lab:05 seed:04 memory:28 treasure:14 stable:10 village:08 " +
    "inn:07 store:06 armor:09 dye:11 jewelry:33 settlement:34 pot:16 raft:26 talus:20 hinox:12 lynel:24 " +
    "guardian:35 mainquest:31 shrinequest:30 sidequest:05 objective:32")
    .split(" ").associate { it.substringBefore(':') to "icons_${it.substringAfter(':')}.png" }

class MapView(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var scale = 0f
    private var ox = 0f
    private var oy = 0f
    private var follow = false
    private var showMarkers = true
    private var link: PointF? = null
    private var heading: Float? = null
    private var anchor: PointF? = null

    private val scroller = OverScroller(context)
    private val io = Executors.newFixedThreadPool(3)
    private val tiles = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pending = HashSet<String>()
    private val packs by lazy {
        val t = context.assets.open("app/assets/tiles/tiles_idx.js").bufferedReader().use { it.readText() }
        JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
    }
    private val markers: List<Marker> by lazy {
        val t = context.assets.open("app/js/data.js").bufferedReader().use { it.readText() }
        val a = JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1)).getJSONArray("markers")
        (0 until a.length()).map { i ->
            val m = a.getJSONObject(i)
            val px = m.getJSONArray("px")
            val cat = m.getString("cat")
            val own = m.optJSONObject("extra")?.optString("icon").orEmpty()
            Marker(px.getDouble(0).toFloat(), px.getDouble(1).toFloat(),
                own.ifEmpty { ICONS[cat] ?: "$cat.png" })
        }
    }
    private val icons = HashMap<String, Bitmap?>()

    private fun icon(name: String) = icons.getOrPut(name) {
        try { context.assets.open("app/assets/icons/$name").use { BitmapFactory.decodeStream(it) } }
        catch (e: Exception) { null }
    }

    private fun loadTile(key: String) {
        if (!pending.add(key)) return
        io.execute {
            val bmp = try { decode(key) } catch (e: Exception) { null }
            post {
                if (bmp != null) {
                    tiles.put(key, bmp)
                    pending.remove(key)
                    invalidate()
                }
                // tile yang gagal tetap di "pending" supaya tidak dicoba terus
            }
        }
    }

    private fun decode(key: String): Bitmap? {
        val entry = packs.getJSONObject("idx").optJSONArray(key)
            ?: return context.assets.open("app/assets/tiles/$key.webp").use { BitmapFactory.decodeStream(it) }
        val name = packs.getJSONArray("packs").getString(entry.getInt(0))
        val buf = ByteArray(entry.getInt(2))
        context.assets.openFd("app/assets/tiles/$name").use { fd ->
            FileInputStream(fd.fileDescriptor).use { s ->
                val bb = ByteBuffer.wrap(buf)
                var pos = fd.startOffset + entry.getLong(1)
                while (bb.hasRemaining()) {
                    val n = s.channel.read(bb, pos)
                    if (n < 0) break
                    pos += n
                }
            }
        }
        return BitmapFactory.decodeByteArray(buf, 0, buf.size)
    }

    private fun minScale() = minOf(width / 24000f, height / 20000f)

    fun fit() {
        follow = false
        scale = minScale()
        ox = (width - 24000 * scale) / 2
        oy = (height - 20000 * scale) / 2
        invalidate()
    }

    private fun zoomAt(factor: Float, fx: Float, fy: Float) {
        val next = (scale * factor).coerceIn(minScale(), 3f)
        ox = fx - (fx - ox) * next / scale
        oy = fy - (fy - oy) * next / scale
        scale = next
        invalidate()
    }

    fun zoomBy(factor: Float) = zoomAt(factor, width / 2f, height / 2f)
    fun toggleMarkers() { showMarkers = !showMarkers; invalidate() }
    fun followLink() { follow = true; center(); invalidate() }
    fun setLink(x: Float, y: Float) {
        link = PointF(x, y)
        // arah dari gerakan, sama seperti live.js: 0 = timur, searah jarum jam
        val a = anchor
        if (a == null) anchor = PointF(x, y)
        else {
            val d = hypot(x - a.x, y - a.y)
            if (d >= 2f) {
                // lompatan besar (teleport) tidak mengubah arah
                if (d <= 120f) heading = Math.toDegrees(atan2(y - a.y, x - a.x).toDouble()).toFloat()
                anchor = PointF(x, y)
            }
        }
        if (follow) center()
        invalidate()
    }

    private fun center() {
        val p = link ?: return
        ox = width / 2f - p.x * scale
        oy = height / 2f - p.y * scale
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (follow) center()
        else if (oldw == 0 || oldh == 0) fit()
        else {
            // ukuran berubah: zoom tetap, titik tengah tetap di tengah
            ox += (w - oldw) / 2f
            oy += (h - oldh) / 2f
        }
    }

    /** Untuk overlay: langsung dekat dan mengikuti Link. */
    fun startClose() {
        follow = true
        scale = 0.3f
        ox = width / 2f - 12000 * scale
        oy = height / 2f - 10000 * scale
        center()
        invalidate()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            ox = scroller.currX.toFloat()
            oy = scroller.currY.toFloat()
            postInvalidateOnAnimation()
        }
    }

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoomAt(d.scaleFactor, d.focusX, d.focusY)
            return true
        }
    })
    private val drag = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }
        override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
            if (pinch.isInProgress) return false
            // batas: tengah layar tidak keluar dari peta
            scroller.fling(ox.toInt(), oy.toInt(), vx.toInt(), vy.toInt(),
                (width / 2 - 24000 * scale).toInt(), width / 2,
                (height / 2 - 20000 * scale).toInt(), height / 2)
            postInvalidateOnAnimation()
            return true
        }
        override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean {
            follow = false
            ox -= dx
            oy -= dy
            invalidate()
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        drag.onTouchEvent(e)
        return true
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#0B1020"))
        drawTiles(c)
        if (showMarkers) drawMarkers(c)
        drawLink(c)
    }

    private fun drawTiles(c: Canvas) {
        // zoom 1..3 dulu sebagai dasar, lalu zoom yang pas di atasnya
        val z = (log2(scale).roundToInt() + 7).coerceIn(1, 7)
        for (level in listOf(minOf(z, 3), z).distinct()) {
            val size = 256f * (1 shl (7 - level))
            val x0 = ((maxOf(0f, -ox / scale) + 4384) / size).toInt()
            val y0 = ((maxOf(0f, -oy / scale) + 6384) / size).toInt()
            val x1 = ((minOf(24000f, (width - ox) / scale) + 4384) / size).toInt()
            val y1 = ((minOf(20000f, (height - oy) / scale) + 6384) / size).toInt()
            for (ty in y0..y1) for (tx in x0..x1) {
                val key = "${level}_${tx}_$ty"
                val bmp = tiles.get(key)
                if (bmp == null) { loadTile(key); continue }
                val left = ox + (tx * size - 4384) * scale
                val top = oy + (ty * size - 6384) * scale
                val side = size * scale + 0.6f
                c.drawBitmap(bmp, null, RectF(left, top, left + side, top + side), paint)
            }
        }
    }

    private fun drawMarkers(c: Canvas) {
        val cell = 36 * dp
        val used = HashMap<Long, IntArray>()
        val shown = ArrayList<Pair<Marker, IntArray>>()
        for (m in markers) {
            val sx = ox + m.x * scale
            val sy = oy + m.y * scale
            if (sx < -cell || sy < -cell || sx > width + cell || sy > height + cell) continue
            // sel dihitung pada koordinat peta, supaya kelompok tidak berubah saat digeser
            val key = ((m.x * scale / cell).toLong() shl 32) or (m.y * scale / cell).toLong()
            val count = used[key]
            if (count != null) { count[0]++; continue }
            val n = intArrayOf(1)
            used[key] = n
            shown.add(m to n)
        }
        paint.textSize = 11 * dp
        paint.textAlign = Paint.Align.CENTER
        val half = 13 * dp
        for ((m, n) in shown) {
            val sx = ox + m.x * scale
            val sy = oy + m.y * scale
            val bmp = icon(m.icon)
            paint.color = Color.WHITE
            if (bmp != null) {
                val w = half * bmp.width / maxOf(bmp.width, bmp.height)
                val h = half * bmp.height / maxOf(bmp.width, bmp.height)
                c.drawBitmap(bmp, null, RectF(sx - w, sy - h, sx + w, sy + h), paint)
            } else c.drawCircle(sx, sy, 4 * dp, paint)
            if (n[0] > 1) {
                paint.color = Color.parseColor("#E60B1020")
                c.drawCircle(sx + half, sy - half, 8 * dp, paint)
                paint.color = Color.WHITE
                c.drawText(n[0].toString(), sx + half, sy - half + 4 * dp, paint)
            }
        }
    }

    private fun drawLink(c: Canvas) {
        val p = link ?: return
        val sx = ox + p.x * scale
        val sy = oy + p.y * scale
        val r = 12 * dp
        paint.color = Color.parseColor("#4DE1FF")
        val h = heading
        if (h == null) {
            // belum bergerak: arah belum diketahui
            c.drawCircle(sx, sy, r * 0.6f, paint)
            return
        }
        c.save()
        c.rotate(h + 90f, sx, sy) // panah digambar menghadap atas
        c.drawPath(Path().apply {
            moveTo(sx, sy - r)
            lineTo(sx + r * 0.7f, sy + r)
            lineTo(sx, sy + r * 0.5f)
            lineTo(sx - r * 0.7f, sy + r)
            close()
        }, paint)
        c.restore()
    }
}
