package io.github.jvrs0.botw

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Cyan = Color(0xFF6FD3FF)
val Gold = Color(0xFFF2CC7A)
val Green = Color(0xFF7BE08A)
val Muted = Color(0xFF9DB4C6)
private val Night = Color(0xFF081420)
private val Panel = Color(0xFF12222F)

val Glassy = darkColorScheme(
    primary = Cyan, onPrimary = Color(0xFF06202E),
    secondaryContainer = Color(0xFF1E4054), onSecondaryContainer = Color(0xFFE8F4FB),
    background = Night, onBackground = Color(0xFFE8F1F8),
    surface = Panel, onSurface = Color(0xFFE8F1F8), onSurfaceVariant = Muted,
    surfaceVariant = Color(0xFF1B2E3D), outline = Color(0xFF52697A),
    surfaceContainerLow = Panel, surfaceContainer = Panel,
    surfaceContainerHigh = Panel, surfaceContainerHighest = Color(0xFF1B2E3D)
)

/** Latar dengan cahaya warna, supaya permukaan kaca terlihat. */
fun Modifier.glassBackground() = drawBehind {
    drawRect(Night)
    fun glow(color: Color, x: Float, y: Float, r: Float) {
        val center = Offset(size.width * x, size.height * y)
        drawRect(Brush.radialGradient(listOf(color, Color.Transparent), center, size.width * r))
    }
    glow(Color(0xFF0E5A6E), 0f, 0f, 1.0f)
    glow(Color(0xFF8A4F1E), 1.05f, 0.42f, 0.9f)
    glow(Color(0xFF12655F), 0.15f, 1f, 1.1f)
}

/**
 * Kaca cair. Android 13+: shader membiaskan latar di tepi permukaan.
 * Versi lebih lama: kaca tiruan (tembus pandang dan tepi berkilau).
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp), tint: Color = Color.White, strong: Boolean = false): Modifier {
    val surface = if (Build.VERSION.SDK_INT >= 33) clip(shape).liquid(shape, tint, strong) else clip(shape)
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = if (strong) 0.34f else 0.13f), tint.copy(alpha = if (strong) 0.16f else 0.05f))))
    return surface.border(1.dp, Brush.linearGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.08f), tint.copy(alpha = 0.3f))), shape)
}

// Warna latar di sini harus sama dengan glassBackground()
private const val LIQUID = """
uniform float2 size;
uniform float2 origin;
uniform float2 screen;
uniform float radius;
uniform float bezel;
uniform float fill;
layout(color) uniform half4 tint;

half3 glow(half3 base, float2 p, float2 c, float r, half3 color) {
    return mix(base, color, half(clamp(1.0 - distance(p, c * screen) / (r * screen.x), 0.0, 1.0)));
}
half3 back(float2 p) {
    half3 c = half3(0.031, 0.078, 0.125);
    c = glow(c, p, float2(0.0, 0.0), 1.0, half3(0.055, 0.353, 0.431));
    c = glow(c, p, float2(1.05, 0.42), 0.9, half3(0.541, 0.310, 0.118));
    return glow(c, p, float2(0.15, 1.0), 1.1, half3(0.071, 0.396, 0.373));
}
half4 main(float2 p) {
    float2 v = p - size * 0.5;
    float2 q = abs(v) - size * 0.5 + radius;
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    float2 n = max(q.x, q.y) > 0.0 ? normalize(max(q, 0.0)) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    n *= sign(v);
    float edge = clamp(1.0 + d / bezel, 0.0, 1.0);
    float2 bend = n * edge * edge * bezel * 4.0;
    float2 at = origin + p;
    half3 c = half3(back(at - bend * 1.25).r, back(at - bend).g, back(at - bend * 0.75).b);
    c = mix(c * 1.12, tint.rgb, half(fill * (1.2 - p.y / size.y * 0.6)));
    float light = abs(dot(n, float2(-0.6, -0.8)));
    c += half3(float(pow(edge, 4.0)) * (0.08 + 0.34 * light));
    return half4(c * 0.92, 0.92);
}
"""

@RequiresApi(33)
private fun Modifier.liquid(shape: Shape, tint: Color, strong: Boolean): Modifier = composed {
    val view = LocalView.current
    val shader = remember { RuntimeShader(LIQUID) }
    val brush = remember { ShaderBrush(shader) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val radius = when (val outline = shape.createOutline(size, layoutDirection, this)) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
            else -> 0f
        }
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("origin", origin.x, origin.y)
        shader.setFloatUniform("screen", view.width.toFloat(), view.height.toFloat())
        shader.setFloatUniform("radius", minOf(radius, size.minDimension / 2))
        shader.setFloatUniform("bezel", minOf(18.dp.toPx(), size.minDimension / 2))
        shader.setFloatUniform("fill", if (strong) 0.24f else 0.08f)
        shader.setColorUniform("tint", tint.toArgb())
        drawRect(brush)
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass().padding(14.dp), content = content)
}

@Composable
fun GlassChip(label: String, selected: Boolean = false, tint: Color = Color.White, onClick: () -> Unit) {
    val color = if (selected) Cyan else tint
    Box(
        Modifier.heightIn(min = 44.dp).glass(RoundedCornerShape(22.dp), color, selected)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (tint == Color.White) Color(0xFFE8F1F8) else tint, style = MaterialTheme.typography.labelLarge) }
}

enum class Glyph { OPEN, SAVE, SETTINGS, MINUS, PLUS, INFO, STATS, BAG, GLOBE, GEAR, HEART, SWORD, PIN }

/** Tombol ikon; ikonnya digambar sendiri supaya tidak perlu pustaka ikon. */
@Composable
fun GlassButton(glyph: Glyph, description: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val color = if (enabled) Color(0xFFE8F1F8) else Muted.copy(alpha = 0.4f)
    Box(
        Modifier.size(46.dp).glass(RoundedCornerShape(14.dp), if (primary) Cyan else Color.White, primary)
            .clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        GlyphIcon(glyph, color)
    }
}

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 24
        val width = 2 * u
        val pen = Stroke(width)
        fun at(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, at(x1, y1), at(x2, y2), width)
        fun box(x: Float, y: Float, w: Float, h: Float) = drawRect(color, at(x, y), Size(w * u, h * u), style = pen)
        fun ring(x: Float, y: Float, r: Float) = drawCircle(color, r * u, at(x, y), style = pen)
        when (glyph) {
            Glyph.OPEN -> { box(3f, 8f, 18f, 11f); line(3f, 8f, 3f, 5f); line(3f, 5f, 9f, 5f); line(9f, 5f, 11f, 8f) }
            Glyph.SAVE -> { box(4f, 4f, 16f, 16f); box(8f, 13f, 8f, 7f); line(8f, 8f, 15f, 8f) }
            Glyph.SETTINGS -> {
                line(3f, 7f, 21f, 7f); line(3f, 17f, 21f, 17f)
                drawCircle(color, 3 * u, at(9f, 7f)); drawCircle(color, 3 * u, at(15f, 17f))
            }
            Glyph.MINUS -> line(5f, 12f, 19f, 12f)
            Glyph.PLUS -> { line(5f, 12f, 19f, 12f); line(12f, 5f, 12f, 19f) }
            Glyph.INFO -> { ring(12f, 12f, 9f); line(12f, 11f, 12f, 17f); line(12f, 7f, 12f, 9f) }
            Glyph.STATS -> { line(6f, 20f, 6f, 14f); line(12f, 20f, 12f, 5f); line(18f, 20f, 18f, 10f) }
            Glyph.BAG -> { box(3f, 8f, 18f, 12f); box(9f, 4f, 6f, 4f); line(3f, 13f, 21f, 13f) }
            Glyph.GLOBE -> { ring(12f, 12f, 9f); line(3f, 12f, 21f, 12f); drawOval(color, at(8f, 3f), Size(8 * u, 18 * u), style = pen) }
            Glyph.GEAR -> {
                ring(12f, 12f, 6f); ring(12f, 12f, 2f)
                line(12f, 2f, 12f, 6f); line(12f, 18f, 12f, 22f); line(2f, 12f, 6f, 12f); line(18f, 12f, 22f, 12f)
                line(5f, 5f, 8f, 8f); line(16f, 16f, 19f, 19f); line(5f, 19f, 8f, 16f); line(16f, 8f, 19f, 5f)
            }
            Glyph.HEART -> drawPath(Path().apply {
                moveTo(12 * u, 21 * u)
                cubicTo(-4 * u, 11 * u, 5 * u, -1 * u, 12 * u, 7 * u)
                cubicTo(19 * u, -1 * u, 28 * u, 11 * u, 12 * u, 21 * u)
                close()
            }, color)
            Glyph.SWORD -> { val p = androidx.compose.ui.graphics.Path(); listOf(21f to 3f, 20f to 8f, 11f to 17f, 7f to 13f, 16f to 4f).forEachIndexed { i, (x, y) -> val o = at(x, y); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }; p.close(); drawPath(p, color); val cap = androidx.compose.ui.graphics.StrokeCap.Round; drawLine(color, at(5f, 12f), at(12f, 19f), 2.6f * u, cap); drawLine(color, at(8.5f, 15.5f), at(5f, 19f), 2.6f * u, cap); drawCircle(color, 1.9f * u, at(4.2f, 19.8f)) }
            Glyph.PIN -> { line(3f, 6f, 9f, 3f); line(9f, 3f, 15f, 6f); line(15f, 6f, 21f, 3f); line(21f, 3f, 21f, 18f); line(21f, 18f, 15f, 21f); line(15f, 21f, 9f, 18f); line(9f, 18f, 3f, 21f); line(3f, 21f, 3f, 6f); line(9f, 3f, 9f, 18f); line(15f, 6f, 15f, 21f) }
        }
    }
}
