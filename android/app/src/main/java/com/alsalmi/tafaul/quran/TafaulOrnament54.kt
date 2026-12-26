package com.alsalmi.tafaul

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** v5.4 · Tafaul ornaments (port of iOS TafaulOrnament.swift): an 8-point khatam ayah badge and a surah banner with no star in its ornament (b74). Decoration only; no Qur'an text is touched. */
object TafaulShapes {
    /** Octagram: two squares rotated 45° = 16 vertices alternating outer R / inner k·R (k = 0.765 like iOS). */
    fun octagram(c: Offset, r: Float, k: Float = 0.765f): Path {
        val p = Path()
        for (i in 0 until 16) {
            val rad = if (i % 2 == 0) r else r * k
            val ang = -PI / 2 + i * PI / 8
            val x = c.x + (rad * cos(ang)).toFloat(); val y = c.y + (rad * sin(ang)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close(); return p
    }

    fun diamond(c: Offset, r: Float): Path = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + r * 0.7f, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.7f, c.y); close()
    }

}

/** The surah banner (b74, Marco): calm and neat, no star of any kind — soft double frame,
 *  a round sun medallion at each end, one fine line and a single small diamond each side,
 *  and the name in a soft rounded cartouche. */
@Composable
fun TafaulBanner(accent: Color, height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val sw = maxOf(1.2f, h * 0.025f)
            drawRoundRect(accent.copy(alpha = 0.05f), Offset.Zero, size, CornerRadius(h * 0.30f))
            drawRoundRect(accent.copy(alpha = 0.75f), Offset(sw, sw), Size(w - 2 * sw, h - 2 * sw), CornerRadius(h * 0.30f), style = Stroke(sw))
            val i2 = h * 0.09f
            drawRoundRect(accent.copy(alpha = 0.35f), Offset(i2, i2), Size(w - 2 * i2, h - 2 * i2), CornerRadius(h * 0.24f), style = Stroke(sw * 0.7f))
            val cy = h / 2f; val r = h * 0.34f
            val cxL = h * 0.62f; val cxR = w - h * 0.62f
            for (cx in listOf(cxL, cxR)) {
                drawCircle(accent.copy(alpha = 0.10f), r, Offset(cx, cy))
                drawCircle(accent.copy(alpha = 0.85f), r, Offset(cx, cy), style = Stroke(sw))
                drawCircle(accent.copy(alpha = 0.45f), r * 0.78f, Offset(cx, cy), style = Stroke(sw * 0.7f))
                // rising sun: half disc, rays, horizon bar (the app icon's mark, no star)
                val hy = cy + r * 0.16f; val rr = r * 0.30f
                drawArc(accent, 180f, 180f, true, Offset(cx - rr, hy - rr), Size(rr * 2, rr * 2))
                for (i in 0 until 7) {
                    val a = PI + PI * (i + 0.5) / 7
                    drawLine(accent, Offset(cx + (r * 0.42f * cos(a)).toFloat(), hy + (r * 0.42f * sin(a)).toFloat()),
                        Offset(cx + (r * 0.60f * cos(a)).toFloat(), hy + (r * 0.60f * sin(a)).toFloat()), sw * 0.9f)
                }
                drawRoundRect(accent, Offset(cx - r * 0.52f, hy + r * 0.07f), Size(r * 1.04f, r * 0.09f), CornerRadius(r * 0.045f))
                drawRoundRect(accent.copy(alpha = 0.6f), Offset(cx - r * 0.30f, hy + r * 0.24f), Size(r * 0.60f, r * 0.07f), CornerRadius(r * 0.035f))
            }
            val side = cxL + r + 10f
            val room = w - 2 * side
            val cw = minOf(maxOf(room * 0.66f, 120.dp.toPx()), 240.dp.toPx()).coerceAtMost(maxOf(room, 40f))
            val ch = h * 0.64f; val mid = w / 2f
            drawRoundRect(accent.copy(alpha = 0.09f), Offset(mid - cw / 2f, cy - ch / 2f), Size(cw, ch), CornerRadius(ch * 0.5f))
            drawRoundRect(accent.copy(alpha = 0.85f), Offset(mid - cw / 2f, cy - ch / 2f), Size(cw, ch), CornerRadius(ch * 0.5f), style = Stroke(sw))
            for ((a, b) in listOf(side to mid - cw / 2f - 8f, mid + cw / 2f + 8f to w - side)) {
                if (b - a > 18f) {
                    drawLine(accent.copy(alpha = 0.55f), Offset(a, cy), Offset(b, cy), sw * 0.8f)
                    drawPath(TafaulShapes.diamond(Offset((a + b) / 2f, cy), h * 0.075f), accent.copy(alpha = 0.85f))
                }
            }
        }
        content()
    }
}
