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
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.log2

class MapView(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var scale = 0f
    private var ox = 0f
    private var oy = 0f
    private var follow = false
    private var link: PointF? = null
    private var heading: Float? = null
    private var anchor: PointF? = null

    private val scroller = OverScroller(context)
    private val io = Executors.newFixedThreadPool(3)
    private val tiles = object : LruCache<String, Bitmap>(80 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pending = HashSet<String>()
    private val packs by lazy {
        val t = context.assets.open("app/assets/tiles/tiles_idx.js").bufferedReader().use { it.readText() }
        JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
    }
    private val db = Data.db(context)
    private val markers = db.markers
    private var hidden = Data.hidden(context)
    private var done = Data.done(context)
    private var hideDone = Data.hideDone(context)
    private var mats = selectedMaterials()
    private var spots = IntArray(0)

    private fun selectedMaterials(): List<Material> {
        val ids = Data.materials(context)
        return db.materials.filter { it.id in ids }
    }

    private fun reload() {
        hidden = Data.hidden(context)
        done = Data.done(context)
        hideDone = Data.hideDone(context)
        mats = selectedMaterials()
        invalidate()
    }
    private var drawn: List<Pair<Marker, IntArray>> = emptyList()
    private var selected: Marker? = null
    var onSelect: ((Marker?) -> Unit)? = null

    // disimpan sebagai field: SharedPreferences hanya memegang referensi lemah
    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "hidden" || key == "done_save" || key == "done_manual" || key == "hideDone" || key == "mats") reload()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Data.prefs(context).registerOnSharedPreferenceChangeListener(prefsListener)
        reload()
    }

    override fun onDetachedFromWindow() {
        Data.prefs(context).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onDetachedFromWindow()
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

    var onZoom: ((Int) -> Unit)? = null
    private var percent = 0

    fun fit() {
        follow = false
        scale = minScale()
        ox = (width - 24000 * scale) / 2
        oy = (height - 20000 * scale) / 2
        invalidate()
    }

    private fun zoomAt(factor: Float, fx: Float, fy: Float) {
        val next = (scale * factor).coerceIn(minScale(), 1.5f)
        ox = fx - (fx - ox) * next / scale
        oy = fy - (fy - oy) * next / scale
        scale = next
        if (follow) center()
        invalidate()
    }

    fun zoomBy(factor: Float) = zoomAt(factor, width / 2f, height / 2f)

    fun select(m: Marker?) {
        selected = m
        spots = IntArray(0)
        onSelect?.invoke(m)
        invalidate()
    }

    /** Lompat ke penanda (dari panel). extra = titik lain yang ikut ditandai; x < 0 berarti tanpa lokasi. */
    fun focus(m: Marker, extra: IntArray = IntArray(0)) {
        scroller.forceFinished(true)
        if (m.x >= 0) {
            follow = false
            scale = maxOf(scale, if (extra.size > 2) minScale() else 0.5f)
            ox = width / 2f - m.x * scale
            oy = height / 2f - m.y * scale
        }
        select(m)
        spots = extra
    }

    private fun tap(x: Float, y: Float) {
        var best: Pair<Marker, IntArray>? = null
        var bestD = 22 * dp
        for (p in drawn) {
            val d = hypot(ox + p.first.x * scale - x, oy + p.first.y * scale - y)
            if (d < bestD) { best = p; bestD = d }
        }
        val hit = best
        when {
            hit == null -> select(dragonAt(x, y))
            // kelompok: perbesar dulu sampai terpisah
            hit.second[0] > 1 && scale < 1.45f -> {
                follow = false
                zoomAt(2f, ox + hit.first.x * scale, oy + hit.first.y * scale)
            }
            else -> select(hit.first)
        }
    }
    fun followLink() { follow = true; center(); invalidate() }
    fun setLink(x: Float, y: Float) {
        // Link diam: tidak perlu menggambar ulang
        if (link?.let { it.x == x && it.y == y } == true) return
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
        val p = link ?: PointF(12000f, 10000f) // belum ada posisi: tengah peta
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
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            tap(e.x, e.y)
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
        drawDragons(c)
        drawMarkers(c)
        drawRegions(c)
        drawMaterials(c)
        drawSpots(c)
        drawSelected(c)
        drawLink(c)
        val now = Math.round(scale / minScale() * 100)
        if (now != percent) { percent = now; post { onZoom?.invoke(now) } }
    }

    private fun drawTiles(c: Canvas) {
        // zoom 1..3 dulu sebagai dasar, lalu zoom yang pas di atasnya
        // dibulatkan ke atas supaya tile tidak diperbesar (buram); toleransi kecil agar tidak boros
        val z = (ceil(log2(scale) - 0.15f).toInt() + 7).coerceIn(1, 7)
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

    private val extra by lazy {
        JSONObject(context.assets.open("app/extra.json").bufferedReader().use { it.readText() })
    }

    private fun drawDragons(c: Canvas) {
        val all = extra.getJSONArray("dragons")
        for (i in 0 until all.length()) {
            val d = all.getJSONObject(i)
            val color = Color.parseColor(when (d.getString("c")) {
                "dinraal" -> "#EE6040"
                "naydra" -> "#58A8F0"
                else -> "#E8BE40"
            })
            val routes = d.getJSONArray("r")
            for (j in 0 until routes.length()) {
                val r = routes.getJSONObject(j)
                val p = dragonPoints.getOrPut(i * 100 + j) {
                    val a = r.getJSONArray("p")
                    FloatArray(a.length()) { a.getDouble(it).toFloat() }
                }
                val path = Path()
                val arrows = Path()
                var acc = 0f
                path.moveTo(ox + p[0] * scale, oy + p[1] * scale)
                for (k in 2 until p.size step 2) {
                    val x = ox + p[k] * scale
                    val y = oy + p[k + 1] * scale
                    path.lineTo(x, y)
                    val dx = (p[k] - p[k - 2]) * scale
                    val dy = (p[k + 1] - p[k - 1]) * scale
                    val len = hypot(dx, dy)
                    acc += len
                    if (acc < 48 * dp || len == 0f) continue
                    acc = 0f
                    val ux = dx / len * 6 * dp
                    val uy = dy / len * 6 * dp
                    arrows.moveTo(x + ux, y + uy)
                    arrows.lineTo(x - ux - uy * 0.7f, y - uy + ux * 0.7f)
                    arrows.lineTo(x - ux + uy * 0.7f, y - uy - ux * 0.7f)
                    arrows.close()
                }
                paint.style = Paint.Style.STROKE
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = Color.parseColor("#C0100C08")
                paint.strokeWidth = 5 * dp
                c.drawPath(path, paint)
                paint.color = color
                paint.strokeWidth = 3 * dp
                c.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                c.drawPath(arrows, paint)
                r.optJSONArray("e")?.let {
                    c.drawCircle(ox + it.getDouble(0).toFloat() * scale, oy + it.getDouble(1).toFloat() * scale, 6 * dp, paint)
                }
            }
            val s = d.getJSONArray("s")
            val sx = ox + s.getDouble(0).toFloat() * scale
            val sy = oy + s.getDouble(1).toFloat() * scale
            paint.color = color
            c.drawCircle(sx, sy, 14 * dp, paint)
            paint.color = Color.WHITE
            icon("icons_46.png")?.let { c.drawBitmap(it, null, RectF(sx - 12 * dp, sy - 12 * dp, sx + 12 * dp, sy + 12 * dp), paint) }
        }
    }

    private val dragonPoints = HashMap<Int, FloatArray>()

    /** Ketukan pada jalur atau kepala naga. Titik jalur sudah disiapkan oleh drawDragons. */
    private fun dragonAt(tx: Float, ty: Float): Marker? {
        val all = extra.getJSONArray("dragons")
        var best: Marker? = null
        var bestD = 18 * dp
        for (i in 0 until all.length()) {
            val d = all.getJSONObject(i)
            val routes = d.getJSONArray("r")
            val s = d.getJSONArray("s")
            val head = hypot(ox + s.getDouble(0).toFloat() * scale - tx, oy + s.getDouble(1).toFloat() * scale - ty)
            for (j in 0 until routes.length()) {
                val p = dragonPoints[i * 100 + j] ?: continue
                var near = if (j == 0) head else Float.MAX_VALUE
                for (k in p.indices step 2) near = minOf(near, hypot(ox + p[k] * scale - tx, oy + p[k + 1] * scale - ty))
                if (near >= bestD) continue
                bestD = near
                val r = routes.getJSONObject(j)
                best = Marker("", "dragon", r.getString("n"), (tx - ox) / scale, (ty - oy) / scale, "icons_46.png",
                    descEn = r.getString("de"), descId = r.getString("di"))
            }
        }
        return best
    }

    private fun drawRegions(c: Canvas) {
        if (scale > minScale() * 3) return
        val all = extra.getJSONArray("regions")
        paint.textSize = 14 * dp
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        for (i in 0 until all.length()) {
            val r = all.getJSONArray(i)
            val x = ox + r.getDouble(1).toFloat() * scale
            val y = oy + r.getDouble(2).toFloat() * scale
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * dp
            paint.color = Color.parseColor("#E0201808")
            c.drawText(r.getString(0), x, y, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#D9C27A")
            c.drawText(r.getString(0), x, y, paint)
        }
        paint.typeface = Typeface.DEFAULT
        paint.color = Color.WHITE
    }

    private fun drawMarkers(c: Canvas) {
        val cell = 36 * dp
        val used = HashMap<Long, IntArray>()
        val shown = ArrayList<Pair<Marker, IntArray>>()
        for (m in markers) {
            if (m.cat in hidden) continue
            if (hideDone && m.doneKey in done) continue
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
        drawn = shown
        paint.textSize = 11 * dp
        paint.textAlign = Paint.Align.CENTER
        val half = 13 * dp
        for ((m, n) in shown) {
            val sx = ox + m.x * scale
            val sy = oy + m.y * scale
            val bmp = icon(m.icon)
            paint.color = Color.WHITE
            // yang sudah selesai dibuat pudar
            if (n[0] == 1 && m.doneKey in done) paint.alpha = 90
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

    private fun drawMaterials(c: Canvas) {
        val cell = 24 * dp
        for (mat in mats) {
            val groups = HashMap<Long, IntArray>() // [jumlah, x, y]
            var i = 0
            while (i < mat.points.size) {
                val x = mat.points[i]
                val y = mat.points[i + 1]
                i += 2
                val sx = ox + x * scale
                val sy = oy + y * scale
                if (sx < -cell || sy < -cell || sx > width + cell || sy > height + cell) continue
                val key = ((x * scale / cell).toLong() shl 32) or (y * scale / cell).toLong()
                val g = groups[key]
                if (g != null) g[0]++ else groups[key] = intArrayOf(1, x, y)
            }
            val color = Color.parseColor(when (mat.cat) {
                "plant" -> "#6FD66F"
                "mushroom" -> "#E08A5A"
                "fruit" -> "#FF5E6C"
                "insect" -> "#D9E05A"
                "fish" -> "#5AB8FF"
                else -> "#C9A2FF"
            })
            paint.textSize = 9 * dp
            paint.textAlign = Paint.Align.CENTER
            for (g in groups.values) {
                val sx = ox + g[1] * scale
                val sy = oy + g[2] * scale
                val r = if (g[0] > 1) 9 * dp else 5 * dp
                paint.color = color
                c.drawCircle(sx, sy, r, paint)
                if (g[0] > 1) {
                    paint.color = Color.parseColor("#0B1020")
                    c.drawText(g[0].toString(), sx, sy + 3 * dp, paint)
                }
            }
        }
    }

    private fun drawSpots(c: Canvas) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.color = Color.parseColor("#FFD54A")
        for (i in 0 until spots.size / 2)
            c.drawCircle(ox + spots[i * 2] * scale, oy + spots[i * 2 + 1] * scale, 9 * dp, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
    }

    private fun drawSelected(c: Canvas) {
        val m = selected ?: return
        if (m.x < 0) return
        val sx = ox + m.x * scale
        val sy = oy + m.y * scale
        paint.color = Color.parseColor("#E60B1020")
        c.drawCircle(sx, sy, 19 * dp, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.color = Color.parseColor("#FFD54A")
        c.drawCircle(sx, sy, 19 * dp, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        val bmp = icon(m.icon) ?: return
        val half = 14 * dp
        val w = half * bmp.width / maxOf(bmp.width, bmp.height)
        val h = half * bmp.height / maxOf(bmp.width, bmp.height)
        c.drawBitmap(bmp, null, RectF(sx - w, sy - h, sx + w, sy + h), paint)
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
