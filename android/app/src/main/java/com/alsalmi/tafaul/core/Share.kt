package com.alsalmi.tafaul

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

/**
 * Share hub (port of App/ShareHub41.swift): preview + big round buttons واتساب · انستجرام · سناب شات · المزيد.
 * On Android all three apps take a direct ACTION_SEND with their package (each shown only if installed); «المزيد» = system chooser.
 */
object ShareHub {
    data class App(val pkg: String, val label: String, val icon: String, val color: String, val imageOnly: Boolean = false)
    val apps = listOf(
        App("com.whatsapp", "واتساب", "whatsapp-logo", "leaf"),
        App("com.instagram.android", "انستجرام", "instagram-logo", "pink", imageOnly = true),
        App("com.snapchat.android", "سناب شات", "snapchat-logo", "yellow", imageOnly = true),
    )
    fun installed(c: Context, pkg: String) = runCatching { c.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false) ||
        (pkg == "com.whatsapp" && runCatching { c.packageManager.getPackageInfo("com.whatsapp.w4b", 0); true }.getOrDefault(false))

    /** Show the share sheet for an image (with optional caption text) or a text. */
    fun image(b: Bitmap, text: String? = null, allowPost: Boolean = true) = Sheets.show { HubContent(b, text, allowPost) }
    fun text(t: String, allowPost: Boolean = true) = Sheets.show { HubContent(null, t, allowPost) }

    fun fileFor(c: Context, b: Bitmap): Uri {
        val dir = File(c.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "tafaul.jpg"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return FileProvider.getUriForFile(c, "${c.packageName}.files", f)
    }

    fun send(c: Context, pkg: String?, b: Bitmap?, text: String?) {
        val i = Intent(Intent.ACTION_SEND)
        if (b != null) { val u = fileFor(c, b); i.type = "image/jpeg"; i.putExtra(Intent.EXTRA_STREAM, u); i.clipData = ClipData.newRawUri("", u); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        else i.type = "text/plain"
        if (text != null) i.putExtra(Intent.EXTRA_TEXT, text)
        try {
            if (pkg != null) {
                val p = if (pkg == "com.whatsapp" && !runCatching { c.packageManager.getPackageInfo(pkg, 0) }.isSuccess) "com.whatsapp.w4b" else pkg
                c.startActivity(i.setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else c.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) { c.startActivity(Intent.createChooser(i.setPackage(null), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    @Composable
    fun HubContent(b: Bitmap?, text: String?, allowPost: Boolean = true) {
        val t = tt(); val ctx = LocalContext.current
        if (b != null) {
            val img = remember(b) { b.asImageBitmap() }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Image(img, null, Modifier.fillMaxWidth(0.62f).aspectRatio(b.width / b.height.toFloat()).clip(RoundedCornerShape(18.dp))) }
        } else if (text != null) {
            Txt(text, Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(16.dp)).padding(14.dp), size = 15.sp, maxLines = 8)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (a in apps) if ((b != null || !a.imageOnly) && (installed(ctx, a.pkg) || ShareHubTest.showAll)) RoundShare(a.label, a.icon, a.color) { Sheets.close(); send(ctx, a.pkg, b, text) }
            RoundShare(L("المزيد"), "dots-three", "slate") { Sheets.close(); send(ctx, null, b, text) }
        }
    }

    @Composable
    private fun RoundShare(label: String, icon: String, color: String, onClick: () -> Unit) {
        val t = tt()
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(62.dp).clip(CircleShape).background(IcoColors.bg(color, t.dark)).then(clickMod(onClick)), contentAlignment = Alignment.Center) { PIcon(icon, IcoColors.fg(color, t.dark), 32.dp) }
            Txt(L(label), size = 12.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
        }
    }
}
/** Test hook: show all app buttons in screenshots. */
object ShareHubTest { var showAll = false }

/**
 * Share images drawn on a Canvas (1080×1350 = iOS 360×450 @3x), the same layout as the iOS ShareCard.
 * body = the Arabic text EXACTLY as given (never altered); translation (if any) goes under it after the red approx line.
 */
object ShareImage {
    const val W = 1080; const val H = 1350
    class Spec(
        val gradient: List<Int>,
        val badge: String?, val badgeIcon: String?,
        val prefix: String?, val body: String, val bodyTypeface: Typeface, val bodySize: Float,
        val source: String?, val translation: String? = null, val footer: String = ShareBrand.footer,
        val rtlBody: Boolean = true,
    )

    fun phrase(p: Phrase, font: AppFont = AppFont.current): Bitmap = render(Spec(
        p.category.colors.map { it.argb }, p.category.title, Sf.name(if (p.category.symbol == "moon.stars.fill") "moon.fill" else p.category.symbol /* v4.6: no star motifs */), p.prefix, p.text, font.typeface(true),
        (if (p.plainLength > 80) 22f else 28f) * font.scale, if (p.kind != Kind.phrase && p.source != null) (if (p.kind == Kind.verse) "— " + p.sourceLine else p.sourceLine) else null,
        Tr.text(p.trKey)))

    fun render(s: Spec): Bitmap {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = Canvas(b); val k = 3f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), s.gradient.take(2).toIntArray(), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null
        p.color = Color.argb(18, 255, 255, 255); c.drawCircle(W / 2f + 150 * k, H / 2f - 190 * k, 150 * k, p)
        p.color = Color.argb(13, 255, 255, 255); c.drawCircle(W / 2f - 140 * k, H / 2f + 200 * k, 110 * k, p)
        val pad = 28 * k; val inner = (W - 2 * pad).toInt()
        // badge
        var y = pad
        if (s.badge != null) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13 * k; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val tw = tp.measureText(s.badge); val iw = if (s.badgeIcon != null) 16 * k else 0f; val bw = tw + iw + 24 * k + (if (iw > 0) 6 * k else 0f); val bh = 26 * k
            val x0 = (W - bw) / 2; p.color = Color.argb(46, 255, 255, 255); c.drawRoundRect(RectF(x0, y, x0 + bw, y + bh), bh / 2, bh / 2, p)
            val rtl = Lang.rtl
            val iconX = if (rtl) x0 + bw - 12 * k - iw else x0 + 12 * k
            if (s.badgeIcon != null) Ico.draw(c, s.badgeIcon, Color.WHITE, iconX, y + (bh - iw) / 2, iw)
            val textX = if (rtl) x0 + 12 * k else x0 + 12 * k + iw + 6 * k
            c.drawText(s.badge, textX, y + bh / 2 - (tp.descent() + tp.ascent()) / 2, tp)
            y += bh
        }
        // footer (v4.6: the Telegram download line, up to two lines) + «تطوير السالمي» in the top-left corner
        val fy = ShareBrand.drawFooter(c, W, H, k, s.footer)
        ShareBrand.drawDeveloper(c, W, k)
        // body block centred between
        val blocks = ArrayList<StaticLayout>()
        fun lay(text: CharSequence, size: Float, tf: Typeface, alpha: Int = 255, col: Int = Color.WHITE, spacing: Float = 0f): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = col; this.alpha = alpha; textSize = size; typeface = tf }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, inner).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(spacing, 1f).setIncludePad(false).build()
        }
        val top = y + 16 * k; val bottom = fy - 22 * k; val avail = bottom - top
        var bs = s.bodySize * k
        var body: StaticLayout
        while (true) {
            body = lay(s.body, bs, s.bodyTypeface, spacing = 7 * k)
            val total = body.height + (s.prefix?.let { 40 * k } ?: 0f) + (s.source?.let { 34 * k } ?: 0f) + (s.translation?.let { 120 * k } ?: 0f)
            if (total <= avail || bs < s.bodySize * k * 0.5f) break
            bs *= 0.92f
        }
        s.prefix?.let { blocks += lay(it, 15 * k, Typeface.create(Typeface.DEFAULT, Typeface.NORMAL), 217) }
        blocks += body
        s.source?.let { blocks += lay(it, 12 * k, Typeface.create(Typeface.DEFAULT, Typeface.BOLD), 191) }
        s.translation?.let { tr ->
            blocks += lay(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), 10.5f * k, Typeface.create(Typeface.DEFAULT, Typeface.BOLD), 255, Color.rgb(255, 120, 120))
            var ts = 13 * k; var tl = lay(tr, ts, Typeface.DEFAULT, 230)
            val used = blocks.sumOf { it.height } + 16 * k * blocks.size
            while (tl.height > avail - used && ts > 8 * k) { ts *= 0.9f; tl = lay(tr, ts, Typeface.DEFAULT, 230) }
            blocks += tl
        }
        val gap = 16 * k
        val totalH = blocks.sumOf { it.height } + gap * (blocks.size - 1)
        var yy = top + (avail - totalH) / 2
        for (l in blocks) { c.save(); c.translate(pad, yy); l.draw(c); c.restore(); yy += l.height + gap }
        return b
    }
}

/** v4.6: share-image branding on every share card: the Telegram download footer and «تطوير السالمي» in the top-left corner. */
object ShareBrand {
    /** «لتحميل تطبيق تفاؤل من قناة تيليجرام: @tafaulapp» in the app language; the handle is isolated LTR so it never flips. */
    val footer: String get() = L("لتحميل تطبيق تفاؤل من قناة تيليجرام: {0}", "\u2066@tafaulapp\u2069")
    val developer: String get() = L("تطوير السالمي")

    /** Draws the sun + footer (centred, at most two lines) at the bottom; returns the footer block's top y. */
    fun drawFooter(c: Canvas, W: Int, H: Int, k: Float, text: String = footer): Float {
        val col = Color.argb(217, 255, 255, 255)
        val icon = 14 * k; val gap = 6 * k
        val maxW = (W - 2 * 30 * k - icon - gap).toInt()
        var size = 11.5f * k
        var lay: StaticLayout
        while (true) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = col; textSize = size; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            lay = StaticLayout.Builder.obtain(text, 0, text.length, tp, maxW).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(1.5f * k, 1f).build()
            if (lay.lineCount <= 2 || size < 9f * k) break
            size *= 0.92f
        }
        var tw = 0f; for (i in 0 until lay.lineCount) tw = maxOf(tw, lay.getLineWidth(i))
        val blockW = icon + gap + tw
        val x0 = (W - blockW) / 2; val bottom = H - 24 * k; val top = bottom - lay.height
        val rtl = Lang.rtl
        val iconX = if (rtl) x0 + blockW - icon else x0
        val textX = if (rtl) x0 else x0 + icon + gap
        val firstMid = top + (lay.getLineTop(0) + lay.getLineBottom(0)) / 2f
        Ico.draw(c, "sun", col, iconX, firstMid - icon / 2, icon)
        // the layout is maxW wide with centred lines: shift so the text block (tw) starts at textX
        c.save(); c.translate(textX - (maxW - tw) / 2, top); lay.draw(c); c.restore()
        return top
    }

    /** Small muted «تطوير السالمي» in the physical top-left corner (whatever the language direction). */
    fun drawDeveloper(c: Canvas, W: Int, k: Float) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(153, 255, 255, 255); textSize = 10 * k; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val t = developer
        val maxW = W * 0.34f
        val s = if (tp.measureText(t) > maxW) android.text.TextUtils.ellipsize(t, tp, maxW, android.text.TextUtils.TruncateAt.END).toString() else t
        c.drawText(s, 13 * k, 11 * k - tp.ascent(), tp)
    }
}

val androidx.compose.ui.graphics.Color.argb: Int get() = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
