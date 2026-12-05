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

/** v5.4 · Tafaul ornaments (port of iOS TafaulOrnament.swift): an 8-point khatam star, a medallion and a surah banner. Decoration only; no Qur'an text is touched. */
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

    /** A medallion: filled star, ring, small sun in the middle. */
    fun DrawScope.medallion(c: Offset, r: Float, col: Color) {
        drawPath(octagram(c, r), col.copy(alpha = 0.16f))
        drawPath(octagram(c, r), col, style = Stroke(width = maxOf(1.2f, r * 0.07f)))
        drawCircle(col.copy(alpha = 0.55f), r * 0.50f, c, style = Stroke(width = maxOf(1f, r * 0.05f)))
        drawPath(octagram(c, r * 0.30f), col.copy(alpha = 0.85f))
    }
}

/** The surah banner: double frame, two medallions, a pointed cartouche in the middle (holds the name), lattice diamonds between. */
@Composable
fun TafaulBanner(accent: Color, height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val sw = maxOf(1.2f, h * 0.025f)
            drawRoundRect(accent.copy(alpha = 0.07f), Offset.Zero, size, CornerRadius(h * 0.22f))
            drawRoundRect(accent.copy(alpha = 0.85f), Offset(sw, sw), Size(w - 2 * sw, h - 2 * sw), CornerRadius(h * 0.22f), style = Stroke(sw * 1.4f))
            val i2 = h * 0.09f
            drawRoundRect(accent.copy(alpha = 0.45f), Offset(i2, i2), Size(w - 2 * i2, h - 2 * i2), CornerRadius(h * 0.16f), style = Stroke(sw))
            val cy = h / 2f; val r = h * 0.40f
            val cxL = h * 0.66f; val cxR = w - h * 0.66f
            with(TafaulShapes) { medallion(Offset(cxL, cy), r, accent); medallion(Offset(cxR, cy), r, accent) }
            val room = cxR - cxL - 2 * r
            val cw = minOf(maxOf(room * 0.62f, 120.dp.toPx()), 230.dp.toPx()).coerceAtMost(maxOf(room, 40f))
            val ch = h * 0.66f; val mid = w / 2f
            val cart = Path().apply {
                moveTo(mid - cw / 2f - ch * 0.35f, cy); lineTo(mid - cw / 2f, cy - ch / 2f); lineTo(mid + cw / 2f, cy - ch / 2f)
                lineTo(mid + cw / 2f + ch * 0.35f, cy); lineTo(mid + cw / 2f, cy + ch / 2f); lineTo(mid - cw / 2f, cy + ch / 2f); close()
            }
            drawPath(cart, accent.copy(alpha = 0.12f)); drawPath(cart, accent.copy(alpha = 0.8f), style = Stroke(sw))
            // lattice bands: a row of small diamonds on each side between the medallion and the cartouche
            val bandL = cxL + r + 4f; val bandR = mid - cw / 2f - ch * 0.35f - 4f
            if (bandR - bandL > 12f) {
                val step = h * 0.2f; val n = ((bandR - bandL) / step).toInt().coerceAtMost(14)
                for (b in 0 until n) {
                    val x = bandL + (b + 0.5f) * (bandR - bandL) / n
                    drawPath(TafaulShapes.diamond(Offset(x, cy), h * 0.07f), accent.copy(alpha = 0.55f))
                    drawPath(TafaulShapes.diamond(Offset(w - x, cy), h * 0.07f), accent.copy(alpha = 0.55f))
                }
            }
        }
        content()
    }
}
