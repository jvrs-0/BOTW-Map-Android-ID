package com.botwmap.nativemap

import android.graphics.PointF
import kotlin.math.hypot

/** Jejak Link, dipakai bersama aplikasi dan overlay; hilang saat aplikasi ditutup. */
object Trail {
    val points = ArrayList<PointF>()

    fun add(x: Float, y: Float) {
        val last = points.lastOrNull()
        if (last != null && hypot(x - last.x, y - last.y) < 6) return
        points.add(PointF(x, y))
        if (points.size > 4000) points.removeAt(0)
    }
}
