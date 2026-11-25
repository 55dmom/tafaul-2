package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ImageSpan

/*
 * W5 · Widgets — a tiny canvas layout engine. Widgets are drawn as one bitmap (like v3.0) so the user's Arabic
 * font, proper shaping, inline Phosphor icons (never system emoji) and gradients all work inside RemoteViews.
 */

/** Horizontal alignment: START/END follow the UI direction; LEFT/RIGHT are physical (the designer's يمين/يسار). */
enum class WAlign { START, CENTER, END, LEFT, RIGHT }

sealed class WItem {
    /**
     * A text block. [text] receives the final size in px (so emoji→icon spans are sized right).
     * [shrink] lets the engine scale it down (to [minDp]) when the widget is too small, like SwiftUI minimumScaleFactor.
     */
    class T(
        val text: (Float) -> CharSequence, val sizeDp: Float, val tf: Typeface, val color: Int,
        val align: WAlign = WAlign.START, val maxLines: Int = Int.MAX_VALUE, val shrink: Boolean = false, val minDp: Float = 8f,
        val lineMult: Float = 1f, val keepLines: Boolean = false,
    ) : WItem()
    /** Two texts on one line, at the start and end sides. */
    class Row(val start: T, val end: T) : WItem()
    class Gap(val dp: Float) : WItem()
    class Flex(val weight: Float = 1f) : WItem()
    /** Fixed-height custom drawing (moon disc, progress bar…). */
    class Box(val heightDp: Float, val draw: (Canvas, RectF) -> Unit) : WItem()
}

object WArt {
    /** Pixels per dp for widget bitmaps (capped so RemoteViews stays under the binder/bitmap limits). */
    fun density(ctx: android.content.Context): Float = ctx.resources.displayMetrics.density.coerceIn(1f, 2f)

    val rtl: Boolean get() = Lang.rtl

    /** UI text → CharSequence with coloured Phosphor icons in place of emoji. */
    fun ui(s: String, dark: Boolean): (Float) -> CharSequence = { px -> Emoji.spannable(s, px, dark) }
    /** Religious / phrase text: shown exactly as stored (no conversion; it has no emoji). */
    fun raw(s: String): (Float) -> CharSequence = { s }
    /** An icon followed by a UI text (SwiftUI Label(title, systemImage:)). */
    fun label(icon: String, iconColor: Int, s: String, dark: Boolean): (Float) -> CharSequence = { px ->
        val sb = SpannableStringBuilder()
        val ip = (px * 1.05f).toInt().coerceAtLeast(8)
        val bmp = Ico.bitmap(Sf.name(icon), iconColor, ip)
        val dr = BitmapDrawable(App.ctx.resources, bmp).apply { setBounds(0, 0, ip, ip) }
        sb.append("\uFFFC")
        sb.setSpan(ImageSpan(dr, if (android.os.Build.VERSION.SDK_INT >= 29) ImageSpan.ALIGN_CENTER else ImageSpan.ALIGN_BASELINE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" ").append(Emoji.spannable(s, px, dark))
        sb
    }

    fun uiFont(bold: Boolean = true): Typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)

    private fun layoutAlign(a: WAlign): Layout.Alignment = when (a) {
        WAlign.START -> Layout.Alignment.ALIGN_NORMAL
        WAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        WAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
        WAlign.RIGHT -> if (rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
        WAlign.LEFT -> if (rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
    }

    fun layout(t: WItem.T, sizePx: Float, width: Int, maxLines: Int = t.maxLines): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = t.tf; textSize = sizePx; color = t.color }
        val cs = t.text(sizePx)
        return StaticLayout.Builder.obtain(cs, 0, cs.length, p, width.coerceAtLeast(1))
            .setAlignment(layoutAlign(t.align))
            .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(0f, t.lineMult)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun truncated(l: StaticLayout): Boolean = (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 }

    /** Natural (single-line) width of a text in px. */
    fun naturalWidth(t: WItem.T, sizePx: Float): Float {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = t.tf; textSize = sizePx }
        val cs = t.text(sizePx)
        return StaticLayout.getDesiredWidth(cs, p)
    }

    /**
     * Draw a widget: background, then [items] laid out top→bottom inside [pad] dp.
     * [vAlign]: 0 top, 1 centre, 2 bottom (when there is no Flex item).
     */
    fun render(
        wDp: Float, hDp: Float, d: Float, bg: IntArray, items: List<WItem>, pad: Float = 14f, vAlign: Int = 1,
        glow: Boolean = true, corner: Float = 22f, onCanvas: ((Canvas, Float) -> Unit)? = null,
    ): Bitmap {
        val w = (wDp * d).toInt().coerceAtLeast(8); val h = (hDp * d).toInt().coerceAtLeast(8)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        background(c, w.toFloat(), h.toFloat(), bg, corner * d, glow)
        onCanvas?.invoke(c, d)
        drawItems(c, RectF(pad * d, pad * d, w - pad * d, h - pad * d), d, items, vAlign)
        return b
    }

    fun background(c: Canvas, w: Float, h: Float, bg: IntArray, r: Float, glow: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cols = if (bg.size == 1) intArrayOf(bg[0], bg[0]) else bg
        // top-leading → bottom-trailing (leading = right in RTL)
        val x0 = if (rtl) w else 0f; val x1 = if (rtl) 0f else w
        p.shader = LinearGradient(x0, 0f, x1, h, cols, null, Shader.TileMode.CLAMP)
        val rect = RectF(0f, 0f, w, h)
        c.drawRoundRect(rect, r, r, p)
        if (glow) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG)
            gp.shader = RadialGradient(x0 + (if (rtl) -w * 0.15f else w * 0.15f), h * 0.05f, maxOf(w, h) * 0.75f,
                intArrayOf(0x24FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            c.save(); val path = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }; c.clipPath(path)
            c.drawRect(rect, gp); c.restore()
        }
    }

    private class Placed(val item: WItem, var h: Float, var size: Float = 0f, var layout: StaticLayout? = null, var layout2: StaticLayout? = null)

    fun drawItems(c: Canvas, box: RectF, d: Float, items: List<WItem>, vAlign: Int = 1) {
        val width = box.width().toInt()
        fun measure(scale: Float): List<Placed> = items.map { it2 ->
            when (it2) {
                is WItem.T -> {
                    val sz = if (it2.shrink) maxOf(it2.sizeDp * scale, it2.minDp) * d else it2.sizeDp * d
                    val l = layout(it2, sz, width)
                    Placed(it2, l.height.toFloat(), sz, l)
                }
                is WItem.Row -> {
                    val sE = it2.end.sizeDp * d; val sS = it2.start.sizeDp * d
                    val ew = minOf(naturalWidth(it2.end, sE) + 2, width * 0.62f).toInt()
                    val le = layout(it2.end, sE, ew, 1)
                    val ls = layout(it2.start, sS, (width - ew - 6 * d).toInt(), 1)
                    Placed(it2, maxOf(le.height, ls.height).toFloat(), 0f, ls, le)
                }
                is WItem.Gap -> Placed(it2, it2.dp * d)
                is WItem.Flex -> Placed(it2, 0f)
                is WItem.Box -> Placed(it2, it2.heightDp * d)
            }
        }
        var scale = 1f
        var placed = measure(scale)
        val anyShrink = items.any { it is WItem.T && it.shrink }
        fun overflow(ps: List<Placed>) = ps.sumOf { it.h.toDouble() } > box.height() + 0.5 ||
            ps.any { p -> p.item is WItem.T && (p.item as WItem.T).shrink && p.layout?.let { truncated(it) } == true } ||
            ps.any { p -> val t = p.item as? WItem.T; t != null && t.keepLines && t.shrink && p.layout != null &&
                p.layout!!.lineCount > p.layout!!.text.count { it == '\n' } + 1 }
        var guard = 0
        while (anyShrink && overflow(placed) && guard < 30) {
            scale *= 0.93f; guard++
            placed = measure(scale)
            if (items.filterIsInstance<WItem.T>().filter { it.shrink }.all { it.sizeDp * scale <= it.minDp }) break
        }
        // still too tall: drop optional lines by clamping shrinkable texts' lines
        if (overflow(placed)) {
            val fixed = placed.filter { !(it.item is WItem.T && (it.item as WItem.T).shrink) }.sumOf { it.h.toDouble() }.toFloat()
            val room = box.height() - fixed
            placed.filter { it.item is WItem.T && (it.item as WItem.T).shrink }.forEach { p ->
                val t = p.item as WItem.T
                val lineH = (p.layout!!.height / p.layout!!.lineCount.coerceAtLeast(1)).toFloat()
                val lines = (room / lineH).toInt().coerceAtLeast(1)
                val l = layout(t, p.size, width, minOf(t.maxLines, lines)); p.layout = l; p.h = l.height.toFloat()
            }
        }
        val total = placed.sumOf { it.h.toDouble() }.toFloat()
        val free = (box.height() - total).coerceAtLeast(0f)
        val weights = placed.sumOf { p -> ((p.item as? WItem.Flex)?.weight ?: 0f).toDouble() }.toFloat()
        var y = box.top + if (weights > 0f) 0f else when (vAlign) { 0 -> 0f; 2 -> free; else -> free / 2 }
        for (p in placed) {
            when (val it2 = p.item) {
                is WItem.T -> { c.save(); c.translate(box.left, y); p.layout!!.draw(c); c.restore() }
                is WItem.Row -> {
                    val ls = p.layout!!; val le = p.layout2!!
                    val rowH = p.h
                    val startX = if (rtl) box.right - ls.width else box.left
                    val endX = if (rtl) box.left else box.right - le.width
                    c.save(); c.translate(startX, y + (rowH - ls.height) / 2); ls.draw(c); c.restore()
                    c.save(); c.translate(endX, y + (rowH - le.height) / 2); le.draw(c); c.restore()
                }
                is WItem.Flex -> { p.h = if (weights > 0) free * it2.weight / weights else 0f }
                is WItem.Box -> it2.draw(c, RectF(box.left, y, box.right, y + p.h))
                is WItem.Gap -> {}
            }
            y += p.h
        }
    }

    /** The dark part of the moon disc (port of MoonShadow). */
    fun moonShadow(cx: Float, cy: Float, r: Float, phase: Double): Path {
        val waxing = phase <= 0.5
        val a = r * Math.cos(2 * Math.PI * phase)
        val side = if (waxing) 1.0 else -1.0
        val p = Path(); val steps = 48
        for (s in 0..steps) {
            val th = Math.PI / 2 + Math.PI * s / steps
            val x = cx + side * r * Math.cos(th); val y = cy - r * Math.sin(th)
            if (s == 0) p.moveTo(x.toFloat(), y.toFloat()) else p.lineTo(x.toFloat(), y.toFloat())
        }
        for (s in 0..steps) {
            val tt = -1 + 2.0 * s / steps
            val x = cx + side * a * Math.sqrt(maxOf(0.0, 1 - tt * tt)); val y = cy - r * tt
            p.lineTo(x.toFloat(), y.toFloat())
        }
        p.close(); return p
    }

    private var moonPhoto: Bitmap? = null
    /** The NASA moon photo (assets/decor/moon_photo.png) at 240 px, shaded by the phase. */
    fun moonDisc(c: Canvas, cx: Float, cy: Float, r: Float, phase: Double, photo: Boolean = true) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val img = if (photo) (moonPhoto ?: runCatching {
            App.ctx.assets.open("decor/moon_photo.png").use { android.graphics.BitmapFactory.decodeStream(it) }?.let { Bitmap.createScaledBitmap(it, 240, 240, true) }
        }.getOrNull()?.also { moonPhoto = it }) else null
        // glow
        val gp = Paint(Paint.ANTI_ALIAS_FLAG); gp.shader = RadialGradient(cx, cy, r * 1.35f, intArrayOf(0x30FFFFFF, 0x00FFFFFF), floatArrayOf(0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 1.35f, gp)
        c.save()
        val clip = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }; c.clipPath(clip)
        if (img != null) c.drawBitmap(img, null, RectF(cx - r, cy - r, cx + r, cy + r), p)
        else { p.color = 0xFFDADADA.toInt(); c.drawCircle(cx, cy, r, p) }
        p.color = android.graphics.Color.argb(204, 0, 0, 0); p.shader = null
        c.drawPath(moonShadow(cx, cy, r, phase), p)
        c.restore()
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(1f, r / 60f); color = 0x40FFFFFF }
        c.drawCircle(cx, cy, r, sp)
    }

    /** Rounded progress bar; fills from the start side. */
    fun bar(c: Canvas, r: RectF, progress: Float, color: Int, track: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val rad = r.height() / 2
        p.color = track; c.drawRoundRect(r, rad, rad, p)
        val fw = r.width() * progress.coerceIn(0f, 1f)
        if (fw > 0f) {
            p.color = color
            val rr = if (rtl) RectF(r.right - fw, r.top, r.right, r.bottom) else RectF(r.left, r.top, r.left + fw, r.bottom)
            c.drawRoundRect(rr, rad, rad, p)
        }
    }

    /** Ring gauge (quit counter / iOS Gauge). */
    fun ring(c: Canvas, cx: Float, cy: Float, r: Float, stroke: Float, progress: Float, color: Int, track: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        p.color = track; c.drawCircle(cx, cy, r, p)
        p.color = color
        val sweep = 360f * progress.coerceIn(0f, 1f)
        if (sweep > 0) c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, if (rtl) -sweep else sweep, false, p)
    }

    fun withAlpha(color: Int, a: Float): Int = (color and 0x00FFFFFF) or ((255 * a).toInt().coerceIn(0, 255) shl 24)
}
