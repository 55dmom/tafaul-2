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
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
    /** v5.4: «الستوري القرآني المتحرك 🎬» — a moving scene behind a transparent card (see StoryVideo54.kt). */
    VIDEO(
        "quran_video", "الستوري القرآني المتحرك 🎬",
        0xFF0A0F18.toInt(), 0xFF1B2A3F.toInt(), 0xFF080C14.toInt(),
        0x38E8C16E.toInt(), 0xFFE8C16E.toInt(), 0xFFFFFFFF.toInt(), 0xE0FFFFFF.toInt(),
        0x1FE8C16E.toInt(), 110,
    );
}

enum class StoryAspect(val w: Int, val h: Int, val labelKey: String) {
    STORY(720, 1280, "ستوري 9:16"),
    SQUARE(720, 720, "مربع 1:1"),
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
        fun fromAyah(globalAyahIn: Int, kind: TafsirKind = TafsirStore.selected): StoryCardPayload {
            // b91: entering the story before the Mushaf data loaded crashed the app
            // (ayat[g] on an empty list). Load first and clamp the index.
            MushafData.load()
            val globalAyah = globalAyahIn.coerceIn(0, MushafMeta.total - 1)
            val (s, a) = MushafData.locate(globalAyah)
            val txt = MushafData.split(globalAyah).second
            val taf = TafsirStore.text(kind, s, a)?.let { raw ->
                if (raw.length > 260) raw.take(257).trimEnd() + "…" else raw
            }
            return StoryCardPayload(
                badge = L("سورة {0}", Mushaf.surahName(s)),
                text = "﴿$txt﴾",
                reference = L("الآية {0}", Mushaf.ar(a)),
                isQuran = true,
                tafsirSnippet = taf,
                tafsirLabel = L(kind.titleKey),
                ayah = globalAyah,
            )
        }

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

        /** Home verse/dhikr card share: same studio as the Qur'an story (background, font, colours). */
        fun fromPhrase(p: Phrase): StoryCardPayload = StoryCardPayload(
            badge = p.typeTitle,
            text = (p.prefix?.let { "$it " } ?: "") + p.text,
            reference = p.sourceLine,
            isQuran = false,
        )

        fun fromHadith(narrator: String?, text: String, ref: String?): StoryCardPayload = StoryCardPayload(
            badge = L("حديث نبوي"),
            text = text,
            reference = ref?.takeIf { it.isNotBlank() } ?: L("حديث شريف"),
            subtitle = narrator?.takeIf { it.isNotBlank() },
            isQuran = false,
        )
    }
}

object StoryCardRenderer {
    fun render(
        payload: StoryCardPayload,
        theme: StoryTheme,
        aspect: StoryAspect,
        includeTafsir: Boolean,
        font: AppFont = AppFont.amiri,
        overlayDim: Float? = null,          // v5.4: video theme — no background, a light dim instead (the scene shows through)
        layerMode: Int = 0,                 // video layers: 0 full, 1 static frame only, 2 ayah text only, 3 tafsir only
        visibleWords: Int? = null,          // word-by-word reveal: only first N body words visible
    ): Bitmap {
        val W = aspect.w
        val H = aspect.h
        // Render at 1080 wide (1.5x the 720 design size) so exported text is sharp, not upscaled.
        val bmp = Bitmap.createBitmap(W * 3 / 2, H * 3 / 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(1.5f, 1.5f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        if (layerMode == 2 || layerMode == 3) {
            // text/tafsir layer: fully transparent, frame layer underneath stays put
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

        // 3. Double ornamental geometric frame with corner diamond accents (static frame layer)
        val outer = 52f
        if (layerMode != 2 && layerMode != 3) {
        val inner = 68f
        p.style = Paint.Style.STROKE
        p.color = android.graphics.Color.argb(theme.frameAlpha, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
        p.strokeWidth = 2.4f
        c.drawRoundRect(RectF(outer, outer, W - outer, H - outer), 38f, 38f, p)
        p.strokeWidth = 1.2f
        p.color = android.graphics.Color.argb(theme.frameAlpha / 2, android.graphics.Color.red(theme.accent), android.graphics.Color.green(theme.accent), android.graphics.Color.blue(theme.accent))
        c.drawRoundRect(RectF(inner, inner, W - inner, H - inner), 28f, 28f, p)

        // Corner stars/diamonds
        p.style = Paint.Style.FILL
        p.color = theme.accent
        fun drawDiamond(cx: Float, cy: Float, r: Float) {
            val path = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            c.drawPath(path, p)
        }
        for (cx in floatArrayOf(outer + 28f, W - outer - 28f)) {
            for (cy in floatArrayOf(outer + 28f, H - outer - 28f)) {
                drawDiamond(cx, cy, 6.5f)
            }
        }
        }

        val uiTfBold = AppFont.tajawal.typeface(true)
        val uiTfReg = AppFont.tajawal.typeface(false)
        val quranTf = Fonts.quranTypeface ?: AppFont.amiri.typeface(false)
        val bodyTf = if (payload.isQuran) quranTf else font.typeface(false)

        val contentW = (W - 220f).toInt()

        // 4. Top badge pill
        val topY = if (aspect == StoryAspect.STORY) 170f else 120f
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            textSize = 30f
            typeface = uiTfBold
        }
        val bw = badgePaint.measureText(payload.badge) + 64f
        val bh = 58f
        val div1Y = topY + bh + 38f
        if (layerMode != 2 && layerMode != 3) {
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
        }

        // Footer zone reserved at bottom
        val footerY = H - (if (aspect == StoryAspect.STORY) 160f else 135f)
        if (layerMode != 2 && layerMode != 3) drawOrnamentRule(c, W / 2f, footerY - 46f, 220f, theme.accent)
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = 28f
            typeface = uiTfBold
        }
        // v5.4: Telegram download line (same wording as the other share cards) + the channel link
        val footTxt = L("لتحميل تطبيق تفاؤل من قناة تيليجرام: {0}", "\u2066" + AppPromo.handle + "\u2069")
        footerPaint.textSize = 26f
        while (footerPaint.measureText(footTxt) > W - 200f && footerPaint.textSize > 15f) footerPaint.textSize -= 1f
        if (layerMode != 2 && layerMode != 3) c.drawText(footTxt, (W - footerPaint.measureText(footTxt)) / 2f, footerY + 6f, footerPaint)
        val linkTxt = AppPromo.short(AppPromo.channel)
        footerPaint.textSize = 24f
        footerPaint.alpha = 205
        if (layerMode != 2 && layerMode != 3) c.drawText(linkTxt, (W - footerPaint.measureText(linkTxt)) / 2f, footerY + 44f, footerPaint)

        // Available vertical box for subtitle + body + optional tafsir + reference
        val boxTop = div1Y + 42f
        val boxBot = footerY - 82f
        val availH = (boxBot - boxTop).coerceAtLeast(320f)

        val showTafsir = includeTafsir && !payload.tafsirSnippet.isNullOrBlank()

        fun makeLayout(txt: CharSequence, size: Float, tf: Typeface, col: Int, lineMult: Float): StaticLayout {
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
        val minBodySize = 26f
        val bodyLineMult = if (payload.isQuran) 1.55f else 1.48f

        var bodyLayout: StaticLayout
        var tafsirLayout: StaticLayout? = null
        var tafsirHeadLayout: StaticLayout? = null
        while (true) {
            val bodyText: CharSequence = if (visibleWords == null) payload.text else {
                val sp = SpannableString(payload.text)
                var word = 0; var i = 0
                while (i < payload.text.length) {
                    while (i < payload.text.length && (payload.text[i] == ' ' || payload.text[i] == '\n')) i++
                    if (i >= payload.text.length) break
                    var j = i
                    while (j < payload.text.length && payload.text[j] != ' ' && payload.text[j] != '\n') j++
                    if (word >= visibleWords) sp.setSpan(ForegroundColorSpan(0x00000000), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    word++; i = j
                }
                sp
            }
            bodyLayout = makeLayout(bodyText, bodySize, bodyTf, theme.textPrimary, bodyLineMult)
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
            if (layerMode == 0 || layerMode == 2) { c.save(); c.translate(leftX, y); subLayout.draw(c); c.restore() }
            y += subLayout.height + 24f
        }

        if (layerMode == 0 || layerMode == 2) { c.save(); c.translate(leftX, y); bodyLayout.draw(c); c.restore() }
        y += bodyLayout.height + 28f

        if (layerMode == 0 || layerMode == 2) { c.save(); c.translate(leftX, y); refLayout.draw(c); c.restore() }
        y += refLayout.height + 26f

        if ((layerMode == 0 || layerMode == 3) && tafsirLayout != null && tafsirHeadLayout != null) {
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

// b91 (Marco): the story studio opens as a full page, not a popup sheet.
object StoryPage { var payload: StoryCardPayload? = null }

fun showStoryCardSheet(payload: StoryCardPayload) {
    StoryPage.payload = payload
    Sheets.close()
    Nav.push("story_card")
}

@Composable
fun StoryCardScreen(r: Route) {
    val payload = StoryPage.payload ?: runCatching {
        MushafMarks.ensure()
        StoryCardPayload.fromAyah(MushafMarks.last.value ?: 0)
    }.getOrNull()
    Screen(L("الستوري القرآني"), icon = "sparkle", iconColor = "purple") {
        if (payload != null) StoryCardSheetContent(payload)
        else EmptyState("sparkle", "purple", L("الستوري القرآني"))
    }
}

@Composable
fun StoryCardSheetContent(initial: StoryCardPayload) {
    val t = tt()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var cur by remember { mutableStateOf(initial) }          // v5.4: the ayah can be changed inside the studio
    val payload = cur
    var theme by remember { mutableStateOf(StoryTheme.GOLDEN_NIGHT) }
    var storyFont by remember { mutableStateOf(AppFont.of(Prefs.str("story.font")) ?: AppFont.amiri) }
    var aspect by remember { mutableStateOf(StoryAspect.STORY) }
    var includeTafsir by remember { mutableStateOf(payload.tafsirSnippet != null) }
    var saved by remember { mutableStateOf(false) }
    val ses = remember { StoryVideoSession().also { s ->
        initial.ayah?.let { g -> val a = MushafData.locate(g).second; s.rangeFrom = a; s.rangeTo = a }
    } }

    val overlayDim: Float? = if (theme == StoryTheme.VIDEO) StoryVideoPrefs.dim else null
    // Static card: several ayat stacked in order (same selection as the video)
    val staticPayload = if (theme != StoryTheme.VIDEO && ses.multi && ses.items.isNotEmpty() && ses.items.first().payload.ayah != null) {
        val g0 = ses.items.first().payload.ayah!!
        val nums = ses.items.mapNotNull { it.payload.ayah?.let { g -> MushafData.locate(g).second } }
        payload.copy(
            text = ses.items.joinToString("\n") { it ->
                val n = it.payload.ayah?.let { g -> MushafData.locate(g).second } ?: 0
                it.payload.text + " ۝" + Mushaf.ar(n)
            },
            reference = if (ses.items.size > 1)
                L("من الآية {0} إلى الآية {1}", Mushaf.ar(nums.minOrNull() ?: 1), Mushaf.ar(nums.maxOrNull() ?: 1))
            else payload.reference,
            subtitle = null, tafsirSnippet = null, tafsirLabel = null,
        )
    } else payload
    // b91: render the 1080-wide preview off the main thread — doing it in
    // composition froze/hung the app on entry and on every option change.
    val previewState = produceState<Bitmap?>(null, staticPayload, theme, aspect, includeTafsir, storyFont, overlayDim, ses.multi, ses.items.map { it.payload.ayah }) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                StoryCardRenderer.render(staticPayload, theme, aspect, includeTafsir, font = storyFont, overlayDim = overlayDim)
            }.getOrNull()
        }
    }
    val previewBitmap = previewState.value

    // b73 white elegant base; b78 (Marco): studio colours follow the app theme.
    val studio = t.accent
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(t.card)
                .border(1.dp, t.fg.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PIcon("sparkle", studio, 24.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(L("الستوري القرآني"), size = 17.sp, weight = FontWeight.Bold, color = t.fg)
                Txt(L("بطاقة مشاركة مرتبة للآية والتلاوة"), size = 11.5.sp, color = t.sub)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PIcon("sparkle", studio, 22.dp)
            Spacer(Modifier.width(8.dp))
            Txt(L("بطاقة مشاركة"), size = 18.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
            // Aspect ratio pill toggle
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(t.soft).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (a in StoryAspect.entries) {
                    val sel = aspect == a
                    Box(
                        Modifier.clip(RoundedCornerShape(9.dp))
                            .background(if (sel) studio else Color.Transparent)
                            .clickable { aspect = a; saved = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Txt(L(a.labelKey), size = 11.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) Color.White else t.fg)
                    }
                }
            }
        }

        // Tafsir + echo directly under the ستوري/مربع row (Marco's order)
        if (!payload.tafsirSnippet.isNullOrBlank()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(studio.copy(alpha = 0.08f))
                    .border(1.dp, studio.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .clickable { includeTafsir = !includeTafsir; saved = false }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PIcon("book-open-text", studio, 18.dp)
                Spacer(Modifier.width(8.dp))
                Txt(L("تضمين التفسير في البطاقة"), Modifier.weight(1f), size = 13.5.sp, weight = FontWeight.SemiBold)
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(if (includeTafsir) studio else Color.Transparent)
                        .border(1.5.dp, if (includeTafsir) studio else t.sub, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (includeTafsir) PIcon("check", Color.White, 14.dp) }
            }
        }
        if (payload.ayah != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(studio.copy(alpha = 0.08f))
                    .border(1.dp, studio.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .clickable { StoryVideoPrefs.echo = !StoryVideoPrefs.echo; StoryVideoPrefs.save(); saved = false }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PIcon("waveform", studio, 18.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Txt(L("صدى صوت القارئ"), size = 13.5.sp, weight = FontWeight.SemiBold)
                    Txt(L("صدى خفيف على التلاوة في فيديو الستوري"), size = 11.sp, color = t.sub)
                }
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(if (StoryVideoPrefs.echo) studio else Color.Transparent)
                        .border(1.5.dp, if (StoryVideoPrefs.echo) studio else t.sub, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (StoryVideoPrefs.echo) PIcon("check", Color.White, 14.dp) }
            }
        }

        // Live card preview
        Box(
            Modifier.fillMaxWidth().height(if (aspect == StoryAspect.STORY) 310.dp else 255.dp),
            contentAlignment = Alignment.Center,
        ) {
            val pf = ses.previewFile
            if (theme == StoryTheme.VIDEO && pf != null) {
                StoryVideoPlayer(pf, aspect) { ses.previewFile = null }
            } else if (theme == StoryTheme.VIDEO) {
                previewBitmap?.let { StoryVideoLivePreview(it, aspect, ses.sceneShown()) }
                    ?: Txt(L("جارٍ تجهيز المعاينة…"), size = 13.sp, color = t.sub)
            } else if (previewBitmap == null) {
                Txt(L("جارٍ تجهيز المعاينة…"), size = 13.sp, color = t.sub)
            } else Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = payload.badge,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp))
                    .border(1.dp, t.divider, RoundedCornerShape(18.dp)),
            )
        }

        // 4 theme swatches
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (th in StoryTheme.entries) {
                val sel = theme == th
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (sel) t.accent.copy(alpha = 0.14f) else t.soft)
                        .border(if (sel) 1.5.dp else 0.5.dp, if (sel) t.accent else t.divider, RoundedCornerShape(14.dp))
                        .clickable { theme = th; saved = false; ses.previewFile = null }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier.size(26.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(th.bgTop), Color(th.bgMid), Color(th.accent))))
                            .border(1.5.dp, Color(th.accent), CircleShape),
                    )
                    Txt(L(th.titleKey), size = if (th == StoryTheme.VIDEO) 9.5.sp else 11.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = if (th == StoryTheme.VIDEO) 3 else 1, align = TextAlign.Center)
                }
            }
        }

        // Font choice (background = theme above; font applies to dhikr/hadith/poetry text)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (f in AppFont.entries) {
                val sel = storyFont == f
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) t.accent else t.soft)
                        .border(1.dp, if (sel) t.accent else t.divider, RoundedCornerShape(50))
                        .clickable { storyFont = f; saved = false; Prefs.setStr("story.font", f.name) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Txt(f.title, size = 13.sp, weight = FontWeight.Bold, color = if (sel) t.onAccent else t.fg, font = f.family)
                }
            }
        }

        // ayah / several-ayat controls (static card stacks them; video syncs them) + video controls
        if (payload.ayah != null) {
            StoryVideoControls(ses, payload, onGo = { g ->
                val np = StoryCardPayload.fromAyah(g)
                cur = np; includeTafsir = np.tafsirSnippet != null; saved = false; ses.saved = false; ses.previewFile = null
                val a = MushafData.locate(g).second
                if (ses.multi) ses.applyRange(np) else { ses.rangeFrom = a; ses.rangeTo = a }
            }, includeTafsir = includeTafsir, aspect = aspect, video = theme == StoryTheme.VIDEO)
        }

        if (theme == StoryTheme.VIDEO) {
            // preview the REAL video first; save / share only on a press
            ses.progress?.let { p ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.material3.LinearProgressIndicator(progress = { p.coerceIn(0.02f, 1f) }, modifier = Modifier.fillMaxWidth(), color = t.accent)
                    Txt(L("جارٍ تجهيز الفيديو…"), size = 12.sp, color = t.sub)
                }
            }
            ses.error?.let { Txt(it, size = 12.sp, color = Color(0xFFE08A1E)) }
            PrimaryButton(L("معاينة الفيديو النهائي"), {
                ses.makeVideo(ctx, payload, aspect, includeTafsir, storyFont) { f -> ses.previewFile = f }
            }, Modifier.fillMaxWidth(), icon = "play", enabled = ses.progress == null)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(if (ses.saved) L("تم الحفظ") else L("حفظ الفيديو"), {
                    ses.makeVideo(ctx, payload, aspect, includeTafsir, storyFont) { f ->
                        if (ses.saveToGallery(f)) { ses.saved = true; Sheets.toast.value = L("تم حفظ الفيديو في ألبوم الصور") }
                    }
                }, Modifier.weight(1f), icon = if (ses.saved) "check" else "floppy-disk", enabled = ses.progress == null)
                SecondaryButton(L("مشاركة الفيديو"), {
                    ses.makeVideo(ctx, payload, aspect, includeTafsir, storyFont) { f -> ses.share(ctx, f) }
                }, Modifier.weight(1f), icon = "share-network", enabled = ses.progress == null)
            }
        } else
        // Action buttons: Save to Photos + Share
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(
                if (saved) L("تم الحفظ") else L("حفظ بالصور"),
                {
                    if (previewBitmap != null && StoryCardRenderer.saveToGallery(previewBitmap)) {
                        saved = true
                        Sheets.toast.value = L("تم حفظ البطاقة في ألبوم الصور")
                    }
                },
                Modifier.weight(1f),
                icon = if (saved) "check" else "floppy-disk",
            )
            PrimaryButton(
                L("مشاركة البطاقة"),
                { previewBitmap?.let { ShareHub.image(it, null) } },
                Modifier.weight(1.25f),
                icon = "share-network",
            )
        }
        SecondaryButton(L("حمّل تطبيق تفاؤل"), { showAppPromoSheet() }, Modifier.fillMaxWidth(), icon = "telegram-logo")
    }
}
