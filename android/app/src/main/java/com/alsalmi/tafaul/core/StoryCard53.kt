package com.alsalmi.tafaul

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * v5.3.0 — Story-Ready Share Card Studio (9:16 Story & 1:1 Square, 4 Tafaul themes)
 * Works for Quran Ayahs (+ optional Tafsir snippet), Adhkar, Duas, and Daily Hadith.
 */
enum class StoryTheme(
    val id: String,
    val titleKey: String,
    val bgTop: Int,
    val bgMid: Int,
    val bgBot: Int,
    val glow: Int,
    val accent: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val cardFill: Int,
    val frameAlpha: Int,
) {
    GOLDEN_NIGHT(
        "golden_night", "ليل ذهبي",
        0xFF0A0F18.toInt(), 0xFF141E2E.toInt(), 0xFF080C14.toInt(),
        0x38E8C16E.toInt(), 0xFFE8C16E.toInt(), 0xFFFAF6EE.toInt(), 0xCCDED3BE.toInt(),
        0x1FE8C16E.toInt(), 110,
    ),
    EMERALD(
        "emerald", "أخضر زمردي",
        0xFF06211B.toInt(), 0xFF0D3B31.toInt(), 0xFF051813.toInt(),
        0x33E5C97B.toInt(), 0xFFE5C97B.toInt(), 0xFFF7FBF9.toInt(), 0xCCD0E2DA.toInt(),
        0x1CE5C97B.toInt(), 105,
    ),
    WARM_SAND(
        "warm_sand", "رمل دافئ",
        0xFFF8F1E3.toInt(), 0xFFEEE2CC.toInt(), 0xFFF5EBDA.toInt(),
        0x26A87A2D.toInt(), 0xFF9A6E2A.toInt(), 0xFF1F1912.toInt(), 0xCC5B4B36.toInt(),
        0x169A6E2A.toInt(), 95,
    ),
    SERENE_DAWN(
        "serene_dawn", "فجر هادئ",
        0xFF18192C.toInt(), 0xFF2E2747.toInt(), 0xFF4B334E.toInt(),
        0x33F2D28B.toInt(), 0xFFF2D28B.toInt(), 0xFFFFFFFF.toInt(), 0xCCE6DDF0.toInt(),
        0x1EF2D28B.toInt(), 105,
    ),
    /** v6.4: «ياقوت الشفق» — teal to rose dusk with a soft gold frame. */
    TWILIGHT_RUBY(
        "twilight_ruby", "ياقوت الشفق",
        0xFF0B2F3A.toInt(), 0xFF3A4A5E.toInt(), 0xFFB8695F.toInt(),
        0x33E8C77A.toInt(), 0xFFE8C77A.toInt(), 0xFFFFF6E5.toInt(), 0xCCF3E6CC.toInt(),
        0x1FE8C77A.toInt(), 108,
    ),
    /** v5.4: «الستوري القرآني المتحرك 🎬» — a moving scene behind a transparent card (see StoryVideo54.kt). */
    VIDEO(
        "quran_video", "الستوري القرآني المتحرك 🎬",
        0xFF0A0F18.toInt(), 0xFF1B2A3F.toInt(), 0xFF080C14.toInt(),
        0x38E8C16E.toInt(), 0xFFE8C16E.toInt(), 0xFFFFFFFF.toInt(), 0xE0FFFFFF.toInt(),
        0x1FE8C16E.toInt(), 110,
    );
}

enum class StoryAspect(val w: Int, val h: Int, val labelKey: String) {
    STORY(1080, 1920, "ستوري 9:16"),
    SQUARE(1080, 1080, "مربع 1:1"),
}

data class StoryCardPayload(
    val badge: String,
    val text: String,
    val reference: String,
    val subtitle: String? = null,
    val isQuran: Boolean = false,
    val tafsirSnippet: String? = null,
    val tafsirLabel: String? = null,
    val ayah: Int? = null,               // v5.4: global ayah index (recitation in the story video)
) {
    companion object {
        fun fromAyah(globalAyah: Int, kind: TafsirKind = TafsirStore.selected): StoryCardPayload {
            val (s, a) = MushafData.locate(globalAyah)
            val txt = MushafData.split(globalAyah).second
            val taf = TafsirStore.text(kind, s, a)?.let { raw ->
                if (raw.length > 260) raw.take(257).trimEnd() + "…" else raw
            }
            return StoryCardPayload(
                badge = L("سورة {0}", Mushaf.surahName(s)),
                text = "﴿$txt﴾",
                reference = L("سورة {0} · الآية {1}", Mushaf.surahName(s), Mushaf.ar(a)),
                isQuran = true,
                tafsirSnippet = taf,
                tafsirLabel = L(kind.titleKey),
                ayah = globalAyah,
            )
        }

        /** v6.4: several consecutive ayat of one surah as one card (image) — the text is one ayah per line. */
        fun combine(ps: List<StoryCardPayload>): StoryCardPayload {
            if (ps.size < 2) return ps.first()
            val gs = ps.mapNotNull { it.ayah }
            var ref = ps.joinToString(" ، ") { it.reference }
            if (gs.size == ps.size) {
                val (s0, a0) = MushafData.locate(gs.first()); val (s1, a1) = MushafData.locate(gs.last())
                if (s0 == s1 && gs.withIndex().all { (i, g) -> g == gs.first() + i })
                    ref = L("سورة {0} · الآيات {1}–{2}", Mushaf.surahName(s0), Mushaf.ar(a0), Mushaf.ar(a1))
            }
            return StoryCardPayload(ps.first().badge, ps.joinToString("\n") { it.text }, ref, null, true, null, null, ps.first().ayah)
        }

        /** v6.4: the home-screen card (dua / dhikr / hadith / verse / phrase) in the same studio as the ayah. */
        fun fromPhrase(p: Phrase): StoryCardPayload =
            StoryCardPayload(badge = p.typeTitle, text = (p.prefix?.let { "$it " } ?: "") + p.text, reference = p.sourceLine)

        fun fromDhikr(x: Dhikr): StoryCardPayload {
            val isQuran = x.kind == "quran"
            val body = if (isQuran) "﴿${x.text}﴾" else x.text
            return StoryCardPayload(
                badge = x.kindTitle,
                text = body,
                reference = x.sourceLine,
                subtitle = x.title?.takeIf { it.isNotBlank() },
                isQuran = isQuran,
            )
        }

        fun fromHadith(narrator: String?, text: String, ref: String?): StoryCardPayload = StoryCardPayload(
            badge = L("حديث نبوي"),
            text = text,
            reference = ref?.takeIf { it.isNotBlank() } ?: L("حديث شريف"),
            subtitle = narrator?.takeIf { it.isNotBlank() },
            isQuran = false,
        )
    }
}

/** v6.4: the video draws the static frame once and cross-fades only the text. */
enum class StoryPart { ALL, CHROME, CONTENT }

object StoryCardRenderer {
    fun render(
        payload: StoryCardPayload,
        theme: StoryTheme,
        aspect: StoryAspect,
        includeTafsir: Boolean,
        overlayDim: Float? = null,          // v5.4: video theme — no background, a light dim instead (the scene shows through)
        part: StoryPart = StoryPart.ALL,
        multiCount: Int = 1,                // v6.4: ayat stacked in one card — the font shrinks to fit
    ): Bitmap {
        val drawChrome = part != StoryPart.CONTENT
        val drawContent = part != StoryPart.CHROME
        val W = aspect.w
        val H = aspect.h
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        if (!drawChrome) {
            // text-only layer: transparent
        } else if (overlayDim == null) {
            // 1. Background multi-stop vertical gradient
            p.shader = LinearGradient(
                0f, 0f, W * 0.25f, H.toFloat(),
                intArrayOf(theme.bgTop, theme.bgMid, theme.bgBot),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)

            // 2. Soft ambient radial glow at top-center
            p.shader = RadialGradient(
                W / 2f, H * 0.24f, W * 0.72f,
                intArrayOf(theme.glow, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            p.shader = null
        } else {
            // video theme: a light dim + a soft vignette so the ayah stays clear over the moving scene
            p.color = android.graphics.Color.argb((overlayDim.coerceIn(0f, 1f) * 255).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(0x47000000, 0x00000000, 0x57000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
            p.shader = null
        }

        // 3. Double ornamental geometric frame with corner diamond accents
        val outer = 52f
        val inner = 68f
        if (drawChrome) {
        p.style = Paint.Style.STROKE
        p.color = android.graphics.Color.argb(theme.frameAlpha, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
        p.strokeWidth = 2.4f
        c.drawRoundRect(RectF(outer, outer, W - outer, H - outer), 38f, 38f, p)
        p.strokeWidth = 1.2f
        p.color = android.graphics.Color.argb(theme.frameAlpha / 2, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
        c.drawRoundRect(RectF(inner, inner, W - inner, H - inner), 28f, 28f, p)
        }

        // Corner stars/diamonds
        p.style = Paint.Style.FILL
        p.color = theme.accent
        fun drawDiamond(cx: Float, cy: Float, r: Float) {
            val path = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            c.drawPath(path, p)
        }
        if (drawChrome) for (cx in floatArrayOf(outer + 28f, W - outer - 28f)) {
            for (cy in floatArrayOf(outer + 28f, H - outer - 28f)) {
                drawDiamond(cx, cy, 6.5f)
            }
        }

        val uiTfBold = AppFont.tajawal.typeface(true)
        val uiTfReg = AppFont.tajawal.typeface(false)
        val quranTf = Fonts.quranTypeface ?: AppFont.amiri.typeface(false)
        val bodyTf = if (payload.isQuran) quranTf else AppFont.amiri.typeface(false)

        val contentW = (W - 220f).toInt()

        // 4. Top badge pill
        val topY = if (aspect == StoryAspect.STORY) 170f else 120f
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            textSize = 30f
            typeface = uiTfBold
        }
        val bw = badgePaint.measureText(payload.badge) + 64f
        val div1Y = topY + 58f + 38f
        val footerY = H - (if (aspect == StoryAspect.STORY) 160f else 135f)
        if (drawChrome) {
        val bh = 58f
        val bx = (W - bw) / 2f
        p.style = Paint.Style.FILL
        p.color = theme.cardFill
        c.drawRoundRect(RectF(bx, topY, bx + bw, topY + bh), bh / 2f, bh / 2f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        p.color = android.graphics.Color.argb(110, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
        c.drawRoundRect(RectF(bx, topY, bx + bw, topY + bh), bh / 2f, bh / 2f, p)
        p.style = Paint.Style.FILL
        val fmBadge = badgePaint.fontMetrics
        c.drawText(payload.badge, (W - badgePaint.measureText(payload.badge)) / 2f, topY + bh / 2f - (fmBadge.ascent + fmBadge.descent) / 2f, badgePaint)

        // Ornamental divider under badge
        drawOrnamentRule(c, W / 2f, div1Y, 260f, theme.accent)

        // Footer zone reserved at bottom
        drawOrnamentRule(c, W / 2f, footerY - 46f, 220f, theme.accent)
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = 28f
            typeface = uiTfBold
        }
        // v5.4: Telegram download line (same wording as the other share cards) + the channel link
        val footTxt = L("لتحميل تطبيق تفاؤل من قناة تيليجرام: {0}", "\u2066" + AppPromo.handle + "\u2069")
        footerPaint.textSize = 26f
        while (footerPaint.measureText(footTxt) > W - 200f && footerPaint.textSize > 15f) footerPaint.textSize -= 1f
        c.drawText(footTxt, (W - footerPaint.measureText(footTxt)) / 2f, footerY + 6f, footerPaint)
        val linkTxt = AppPromo.short(AppPromo.channel)
        footerPaint.textSize = 24f
        footerPaint.alpha = 205
        c.drawText(linkTxt, (W - footerPaint.measureText(linkTxt)) / 2f, footerY + 44f, footerPaint)
        }
        if (!drawContent) return bmp

        // Available vertical box for subtitle + body + optional tafsir + reference
        val boxTop = div1Y + 42f
        val boxBot = footerY - 82f
        val availH = (boxBot - boxTop).coerceAtLeast(320f)

        val showTafsir = includeTafsir && !payload.tafsirSnippet.isNullOrBlank()

        fun makeLayout(txt: String, size: Float, tf: Typeface, col: Int, lineMult: Float): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = col
                textSize = size
                typeface = tf
            }
            return StaticLayout.Builder.obtain(txt, 0, txt.length, tp, contentW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, lineMult)
                .setIncludePad(true)
                .build()
        }

        // Subtitle (optional narrator / title)
        val subLayout = payload.subtitle?.let { makeLayout(it, 31f, uiTfBold, theme.accent, 1.35f) }
        val refLayout = makeLayout(payload.reference, 30f, uiTfBold, theme.accent, 1.3f)

        // Auto-size main body text to fit gracefully inside availH
        var bodySize = if (payload.isQuran) (if (aspect == StoryAspect.STORY) 62f else 54f) else (if (aspect == StoryAspect.STORY) 52f else 46f)
        if (showTafsir) bodySize -= 8f
        if (multiCount > 1 && !showTafsir) bodySize = (bodySize * (1f - 0.04f * multiCount)).coerceAtLeast(minBodySize)
        val minBodySize = if (multiCount > 1) 12f else 26f
        val bodyLineMult = if (payload.isQuran) 1.55f else 1.48f

        var bodyLayout: StaticLayout
        var tafsirLayout: StaticLayout? = null
        var tafsirHeadLayout: StaticLayout? = null
        while (true) {
            bodyLayout = makeLayout(payload.text, bodySize, bodyTf, theme.textPrimary, bodyLineMult)
            var totalH = bodyLayout.height + refLayout.height + 42f
            if (subLayout != null) totalH += subLayout.height + 24f
            if (showTafsir) {
                val tSize = (bodySize * 0.56f).coerceIn(22f, 30f)
                tafsirHeadLayout = makeLayout(payload.tafsirLabel ?: L("التفسير الميسّر"), 24f, uiTfBold, theme.accent, 1.2f)
                tafsirLayout = makeLayout(payload.tafsirSnippet!!, tSize, AppFont.amiri.typeface(false), theme.textSecondary, 1.45f)
                totalH += tafsirHeadLayout.height + tafsirLayout.height + 64f
            }
            if (totalH <= availH || bodySize <= minBodySize) break
            bodySize -= 2.5f
        }

        var blockH = bodyLayout.height + refLayout.height + 36f
        if (subLayout != null) blockH += subLayout.height + 24f
        if (tafsirLayout != null && tafsirHeadLayout != null) blockH += tafsirHeadLayout.height + tafsirLayout.height + 64f

        var y = boxTop + ((availH - blockH) / 2f).coerceAtLeast(0f)
        val leftX = (W - contentW) / 2f

        if (subLayout != null) {
            c.save(); c.translate(leftX, y); subLayout.draw(c); c.restore()
            y += subLayout.height + 24f
        }

        c.save(); c.translate(leftX, y); bodyLayout.draw(c); c.restore()
        y += bodyLayout.height + 28f

        c.save(); c.translate(leftX, y); refLayout.draw(c); c.restore()
        y += refLayout.height + 26f

        if (tafsirLayout != null && tafsirHeadLayout != null) {
            val boxH = tafsirHeadLayout.height + tafsirLayout.height + 44f
            val rect = RectF(leftX - 24f, y, leftX + contentW + 24f, y + boxH)
            p.style = Paint.Style.FILL
            p.color = theme.cardFill
            c.drawRoundRect(rect, 26f, 26f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.2f
            p.color = android.graphics.Color.argb(80, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
            c.drawRoundRect(rect, 26f, 26f, p)
            c.save(); c.translate(leftX, y + 18f); tafsirHeadLayout.draw(c); c.restore()
            c.save(); c.translate(leftX, y + 22f + tafsirHeadLayout.height); tafsirLayout.draw(c); c.restore()
        }

        return bmp
    }

    private fun drawOrnamentRule(c: Canvas, cx: Float, cy: Float, halfW: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            cx - halfW, cy, cx + halfW, cy,
            intArrayOf(0x00000000, color, 0x00000000),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        p.strokeWidth = 2f
        c.drawLine(cx - halfW, cy, cx + halfW, cy, p)
        p.shader = null
        p.color = color
        p.style = Paint.Style.FILL
        val r = 6f
        val path = Path().apply {
            moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
        }
        c.drawPath(path, p)
    }

    fun saveToGallery(bmp: Bitmap): Boolean = runCatching {
        val resolver = App.ctx.contentResolver
        val name = "Tafaul_Card_${System.currentTimeMillis()}.png"
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Tafaul")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
        }
        true
    }.getOrDefault(false)
}

fun showStoryCardSheet(payload: StoryCardPayload) {
    Sheets.show { StoryCardSheetContent(payload) }
}

private enum class StudioMode(val labelKey: String) { IMAGE("صورة"), VIDEO("فيديو"), TEXT("نص") }

@Composable
fun StoryCardSheetContent(initial: StoryCardPayload) {
    val t = tt()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var cur by remember { mutableStateOf(initial) }          // the ayah can be changed inside the studio
    val payload = cur
    var mode by remember { mutableStateOf(StudioMode.IMAGE) }
    var imgTheme by remember { mutableStateOf(StoryTheme.GOLDEN_NIGHT) }
    var aspect by remember { mutableStateOf(StoryAspect.STORY) }
    var includeTafsir by remember { mutableStateOf(payload.tafsirSnippet != null) }
    var saved by remember { mutableStateOf(false) }
    val ses = remember { StoryVideoSession() }
    val isVideo = mode == StudioMode.VIDEO
    val theme = if (isVideo) StoryTheme.VIDEO else imgTheme

    // several ayat: stacked in ONE image card (font shrinks automatically); the video keeps one ayah per slide
    val multiItems = if (ses.multi && ses.items.first().payload.ayah == payload.ayah) ses.items.map { it.payload } else emptyList()
    val imagePayload = if (multiItems.size > 1) StoryCardPayload.combine(multiItems) else payload
    val imageCount = maxOf(1, multiItems.size)
    val tafsirOn = includeTafsir && imageCount == 1

    val overlayDim: Float? = if (isVideo) StoryVideoPrefs.dim else null
    val previewBitmap = remember(imagePayload, theme, aspect, tafsirOn, overlayDim, imageCount) {
        if (isVideo) StoryCardRenderer.render(payload, theme, aspect, includeTafsir, overlayDim = overlayDim)
        else StoryCardRenderer.render(imagePayload, theme, aspect, tafsirOn, overlayDim = overlayDim, multiCount = imageCount)
    }
    val shareText = remember(imagePayload) { imagePayload.text + "\n— " + imagePayload.reference }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PIcon("sparkle", t.accent, 22.dp)
            Spacer(Modifier.width(8.dp))
            Txt(L("بطاقة مشاركة"), size = 18.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (mode != StudioMode.TEXT) Row(Modifier.clip(RoundedCornerShape(12.dp)).background(t.soft).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (a in StoryAspect.entries) {
                    val sel = aspect == a
                    Box(
                        Modifier.clip(RoundedCornerShape(9.dp))
                            .background(if (sel) t.accent else Color.Transparent)
                            .clickable { aspect = a; saved = false; ses.previewFile = null }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Txt(L(a.labelKey), size = 11.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) t.onAccent else t.fg)
                    }
                }
            }
        }

        // tabs: image | video | text
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (m in StudioMode.entries) {
                val sel = mode == m
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (sel) t.accent else Color.Transparent)
                        .clickable { mode = m; saved = false; ses.saved = false; ses.previewFile = null }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) { Txt(L(m.labelKey), size = 13.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) t.onAccent else t.fg) }
            }
        }

        if (mode == StudioMode.TEXT) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(t.soft).padding(16.dp)) {
                Txt(shareText, Modifier.fillMaxWidth(), size = 16.sp, align = TextAlign.Center)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("نسخ"), { PhraseStore.copy(shareText) }, Modifier.weight(1f), icon = "copy")
                PrimaryButton(L("مشاركة النص"), { ShareHub.text(shareText) }, Modifier.weight(1.25f), icon = "share-network")
            }
        } else {
            // Live card preview
            Box(Modifier.fillMaxWidth().height(if (aspect == StoryAspect.STORY) 310.dp else 255.dp), contentAlignment = Alignment.Center) {
                val pf = ses.previewFile
                if (isVideo && pf != null) {
                    StoryVideoPlayer(pf, aspect) { ses.previewFile = null }
                } else if (isVideo) {
                    StoryVideoLivePreview(previewBitmap, aspect, ses.sceneShown())
                } else Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = payload.badge,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).border(1.dp, t.divider, RoundedCornerShape(18.dp)),
                )
            }

            // image themes (the video has its own animated background)
            if (!isVideo) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (th in StoryTheme.entries.filter { it != StoryTheme.VIDEO }) {
                    val sel = imgTheme == th
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (sel) t.accent.copy(alpha = 0.14f) else t.soft)
                            .border(if (sel) 1.5.dp else 0.5.dp, if (sel) t.accent else t.divider, RoundedCornerShape(14.dp))
                            .clickable { imgTheme = th; saved = false }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(th.bgTop), Color(th.bgMid), Color(th.accent))))
                                .border(1.5.dp, Color(th.accent), CircleShape),
                        )
                        Txt(L(th.titleKey), size = 10.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 2, align = TextAlign.Center)
                    }
                }
            }

            // ayah + «إلى آية» (image and video)
            if (payload.ayah != null) StoryAyahPicker(ses, payload, onGo = { g ->
                val np = StoryCardPayload.fromAyah(g)
                cur = np; includeTafsir = np.tafsirSnippet != null; saved = false; ses.saved = false; ses.previewFile = null
                ses.items.clear(); ses.note = null
                if (isVideo) ses.prefetch(g, null)
            })

            if (isVideo) StoryVideoControls(ses, payload, includeTafsir = includeTafsir, aspect = aspect)

            // Optional Tafsir toggle when sharing a single Ayah
            if (!payload.tafsirSnippet.isNullOrBlank() && !(ses.multi && !isVideo)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft)
                        .clickable { includeTafsir = !includeTafsir; saved = false; ses.saved = false }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PIcon("book-open-text", t.accent, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Txt(L("تضمين التفسير في البطاقة"), Modifier.weight(1f), size = 13.5.sp, weight = FontWeight.SemiBold)
                    Box(
                        Modifier.size(24.dp).clip(CircleShape)
                            .background(if (includeTafsir) t.accent else Color.Transparent)
                            .border(1.5.dp, if (includeTafsir) t.accent else t.sub, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (includeTafsir) PIcon("check", t.onAccent, 14.dp) }
                }
            }

            if (isVideo) {
                // preview the REAL video first; save / share only on a press
                ses.progress?.let { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        androidx.compose.material3.LinearProgressIndicator(progress = { p.coerceIn(0.02f, 1f) }, modifier = Modifier.fillMaxWidth(), color = t.accent)
                        Txt(L("جارٍ تجهيز الفيديو…"), size = 12.sp, color = t.sub)
                    }
                }
                ses.error?.let { Txt(it, size = 12.sp, color = Color(0xFFE08A1E)) }
                PrimaryButton(L("معاينة الفيديو النهائي"), {
                    ses.makeVideo(ctx, payload, aspect, includeTafsir) { f -> ses.previewFile = f }
                }, Modifier.fillMaxWidth(), icon = "play", enabled = ses.progress == null)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(if (ses.saved) L("تم الحفظ") else L("حفظ الفيديو"), {
                        ses.makeVideo(ctx, payload, aspect, includeTafsir) { f ->
                            if (ses.saveToGallery(f)) { ses.saved = true; Sheets.toast.value = L("تم حفظ الفيديو في ألبوم الصور") }
                        }
                    }, Modifier.weight(1f), icon = if (ses.saved) "check" else "floppy-disk", enabled = ses.progress == null)
                    SecondaryButton(L("مشاركة الفيديو"), {
                        ses.makeVideo(ctx, payload, aspect, includeTafsir) { f -> ses.share(ctx, f) }
                    }, Modifier.weight(1f), icon = "share-network", enabled = ses.progress == null)
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    if (saved) L("تم الحفظ") else L("حفظ بالصور"),
                    {
                        if (StoryCardRenderer.saveToGallery(previewBitmap)) {
                            saved = true
                            Sheets.toast.value = L("تم حفظ البطاقة في ألبوم الصور")
                        }
                    },
                    Modifier.weight(1f),
                    icon = if (saved) "check" else "floppy-disk",
                )
                PrimaryButton(L("مشاركة البطاقة"), { ShareHub.image(previewBitmap, null) }, Modifier.weight(1.25f), icon = "share-network")
            }
        }
        SecondaryButton(L("حمّل تطبيق تفاؤل"), { showAppPromoSheet() }, Modifier.fillMaxWidth(), icon = "telegram-logo")
    }
}
