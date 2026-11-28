package com.alsalmi.tafaul

import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import kotlin.math.*

// v4.9.9 (vc61) — around «أسماء الله الحسنى»: «اسم اليوم» (home card, widget, morning notification), a share card for a name
// (story 1080×1920 + square 1080×1080 over the tasbeeh scene), and «احفظها» (meaning ↔ name quiz, progress saved on the phone).
// Same release: «حديث اليوم» (Bukhari/Muslim only, bundled + server copy) and «وضع الجمعة» (Friday card + reminders).
// Every text comes from the verified data files; nothing religious is written here.

/** Day number since an anchor date in the phone's own calendar day (both platforms: same index on the same date). */
object DayIndex {
    fun epochDay(now: Long = System.currentTimeMillis()): Long =
        java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
    fun of(anchor: String, count: Int, now: Long = System.currentTimeMillis()): Int {
        if (count <= 0) return 0
        val a = runCatching { java.time.LocalDate.parse(anchor).toEpochDay() }.getOrDefault(java.time.LocalDate.of(2026, 11, 2).toEpochDay())
        return Math.floorMod(epochDay(now) - a, count.toLong()).toInt()
    }
}

/** Server switches (dashboard flags, no row = on). */
object AsmaFeatures {
    val day get() = Remote.flag("asma_day_enabled", true)
    val share get() = Remote.flag("asma_share_enabled", true)
    val quiz get() = Remote.flag("asma_quiz_enabled", true)
}

object AsmaDay {
    const val NOTIF_ID = "asma.day"
    fun index(s: AsmaSet = AsmaData.get(), now: Long = System.currentTimeMillis()) = DayIndex.of(s.dayAnchor, AsmaData.COUNT, now)
    fun name(now: Long = System.currentTimeMillis()): AsmaName? = AsmaData.get().let { s -> if (s.names.size == AsmaData.COUNT) s.names[index(s, now)] else null }
    /** On by default (the app already asks for notification permission at launch). */
    var notifOn: Boolean
        get() = Prefs.bool("asma.notif", true)
        set(v) { Prefs.setBool("asma.notif", v); plan() }
    fun title(s: AsmaSet, lang: String) = s.ui("day_title", lang).ifBlank { "اسم اليوم" }
    fun body(n: AsmaName, lang: String): String = when (lang) {
        "ar" -> n.ar + " — " + n.meaningFor("ar")
        "ur" -> n.ar + " — " + n.meaningFor("ur")
        else -> n.translit(lang) + " (" + n.ar + ") — " + n.meaningFor(lang)
    }
    /** Daily at the hour the data names (server copy can move it), re-planned at launch / boot / foreground. */
    fun plan() {
        if (!App.ready) return
        runCatching {
            val s = AsmaData.get()
            if (AsmaFeatures.day && notifOn && s.names.size == AsmaData.COUNT) {
                val lang = AsmaData.lang(); val n = s.names[index(s)]
                Reminders.daily(NOTIF_ID, s.notifHour, s.notifMinute, title(s, lang), body(n, lang), "zad", null)   // v5.0: opens «زاد اليوم»
            } else if (Reminders.has(NOTIF_ID)) Reminders.cancel(NOTIF_ID)
        }
    }
    /** At fire time: today's name (the stored spec was written on an earlier day). */
    fun fresh(sp: Reminders.Spec): Reminders.Spec = runCatching {
        val s = AsmaData.get(); val lang = AsmaData.lang(); val n = s.names[index(s)]
        sp.copy(title = title(s, lang), body = body(n, lang))
    }.getOrDefault(sp)
}

/* ------------------------------------------------------------------ share card */

/**
 * One renderer for every share card of this release (a name, the name of the day, a hadith):
 * story 1080×1920 or square 1080×1080, the tasbeeh scene behind (softened), all text and marks drawn at full size (sharp),
 * the app's sun mark + «تفاؤل» at the bottom with t.me/tafaulapp. No stars, no figures.
 */
object CardShare {
    class Spec(
        val header: String,
        val main: String, val mainAmiri: Boolean = true, val mainSize: Float = 150f,
        val pre: String? = null,
        val sub: String? = null, val subLtr: Boolean = false,
        val bodyLabel: String? = null, val body: String? = null, val bodyRtl: Boolean = true,
        val ring: Int? = null,        // the name's position on a 99-tick dial (0…98); null = no dial
        val name: String = "tafaul",
    )

    fun forName(s: AsmaSet, n: AsmaName, lang: String, day: Boolean = false) = Spec(
        header = if (day) s.ui("day_title", lang).ifBlank { "اسم اليوم" } else s.ui("share_from", lang).ifBlank { "من أسماء الله الحسنى" },
        main = n.ar,
        sub = if (lang == "ar" || lang == "ur") null else n.translit(lang), subLtr = true,
        body = n.meaningFor(lang), bodyRtl = lang == "ar" || lang == "ur",
        ring = n.n - 1, name = "asma_${n.n}")

    fun forHadith(d: HadithSet, h: HadithItem, lang: String) = Spec(
        header = d.ui("title", lang).ifBlank { "حديث اليوم" },
        main = h.ar, mainSize = if (h.ar.length > 170) 54f else if (h.ar.length > 110) 62f else 70f,
        pre = h.narrator.takeIf { it.isNotBlank() },
        sub = h.refAr,
        bodyLabel = if (lang == "ar") null else d.ui("tr_label", lang).ifBlank { "ترجمة المعنى" },
        body = if (lang == "ar") null else h.meaningFor(lang), bodyRtl = lang == "ur",
        name = "hadith_${h.n}")

    private fun font(ctx: Context, id: Int, fb: Typeface) = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: fb

    /** A softened copy of the scene (centre-cropped): the photo stays recognisable, the text on top stays crisp. */
    fun soft(src: Bitmap, w: Int, h: Int): Bitmap {
        val sr = src.width / src.height.toFloat(); val dr = w / h.toFloat()
        val (cw, ch) = if (sr > dr) ((src.height * dr).toInt() to src.height) else (src.width to (src.width / dr).toInt())
        val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, max(cw, 1), max(ch, 1))
        val sw = 120; val shh = max(1, (120 / dr).toInt())
        var b = Bitmap.createScaledBitmap(crop, sw * 2, shh * 2, true)
        b = Bitmap.createScaledBitmap(b, sw, shh, true)
        b = Bitmap.createScaledBitmap(b, sw * 3, shh * 3, true)
        return Bitmap.createScaledBitmap(b, w, h, true)
    }

    fun poster(ctx: Context, shown: TsbMedia.Shown?): Bitmap? = runCatching {
        val sh = shown ?: TsbMedia.list().firstOrNull { it.id == Prefs.str("tsb.lastbg") }?.let { TsbMedia.shown(it) } ?: TsbMedia.fallback
        TsbMedia.posterBitmap(ctx, sh)
    }.getOrNull()

    fun render(ctx: Context, s: Spec, poster: Bitmap?, square: Boolean): Bitmap {
        val W = 1080; val H = if (square) 1080 else 1920
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        if (poster != null) c.drawBitmap(soft(poster, W, H), 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        else c.drawColor(android.graphics.Color.rgb(10, 9, 18))
        val shade = Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(0xA6000000.toInt(), 0x66000000, 0x73000000, 0xCC000000.toInt()), floatArrayOf(0f, 0.3f, 0.62f, 1f), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), shade)
        val tajB = font(ctx, R.font.tajawal_bold, Typeface.DEFAULT_BOLD)
        val tajM = font(ctx, R.font.tajawal_medium, Typeface.DEFAULT)
        val amiri = font(ctx, R.font.amiri, tajM)
        val white = android.graphics.Color.WHITE
        val red = 0xFFE5233D.toInt()

        fun layout(text: String, size: Float, tf: Typeface, color: Int, maxW: Int, rtl: Boolean, shadow: Boolean = true, spacing: Float = 1f): StaticLayout {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; isSubpixelText = true; if (shadow) setShadowLayer(16f, 0f, 3f, 0x80000000.toInt()) }
            return StaticLayout.Builder.obtain(text, 0, text.length, p, maxW).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR).setLineSpacing(0f, spacing).setIncludePad(true).build()
        }
        /** Largest size ≤ [size] whose layout fits [maxH] (and one line when [oneLine]). */
        fun fit(text: String, size: Float, minSize: Float, tf: Typeface, color: Int, maxW: Int, maxH: Float, rtl: Boolean, oneLine: Boolean = false, spacing: Float = 1f): StaticLayout {
            var sz = size
            while (true) {
                val l = layout(text, sz, tf, color, maxW, rtl, spacing = spacing)
                if ((l.height <= maxH && (!oneLine || l.lineCount == 1)) || sz <= minSize) return l
                sz -= 3f
            }
        }
        fun draw(l: StaticLayout, y: Float) { c.save(); c.translate((W - l.width) / 2f, y); l.draw(c); c.restore() }

        // header pill
        val hp = layout(s.header, if (square) 34f else 40f, tajB, 0xE6FFFFFF.toInt(), 900, true, shadow = false)
        val hw = (0 until hp.lineCount).maxOf { hp.getLineWidth(it) } + 64f
        val hy = if (square) 70f else 170f
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
        c.drawRoundRect(RectF(W / 2f - hw / 2, hy, W / 2f + hw / 2, hy + hp.height + 26f), 40f, 40f, pill)
        draw(hp, hy + 13f)

        var y: Float
        if (s.ring != null) {
            // the dial motif: 99 fine ticks, passed ones brighter, a red marker at this name
            val cx = W / 2f; val cy = if (square) 430f else 820f; val R = if (square) 250f else 345f
            val disk = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(cx, cy, R, intArrayOf(0x8C16161A.toInt(), 0xB3101014.toInt()), null, Shader.TileMode.CLAMP) }
            c.drawCircle(cx, cy, R, disk)
            val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x40FFFFFF }
            c.drawCircle(cx, cy, R - 1.5f, rim)
            val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
            for (k in 0 until 99) {
                val th = Math.toRadians(k * 360.0 / 99); val dx = sin(th).toFloat(); val dy = -cos(th).toFloat()
                val major = k % 11 == 0
                val on = k <= s.ring
                tick.color = if (on) (if (major) 0xF2FFFFFF.toInt() else 0xC7FFFFFF.toInt()) else (if (major) 0x6BFFFFFF else 0x38FFFFFF)
                tick.strokeWidth = if (major) 5f else 3f
                val r2 = R * 0.95f; val r1 = if (major) R * 0.87f else R * 0.905f
                c.drawLine(cx + dx * r1, cy + dy * r1, cx + dx * r2, cy + dy * r2, tick)
            }
            val th = Math.toRadians(s.ring * 360.0 / 99); val dx = sin(th).toFloat(); val dy = -cos(th).toFloat()
            val mk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red; strokeWidth = 7f; strokeCap = Paint.Cap.ROUND }
            c.drawLine(cx + dx * R * 0.84f, cy + dy * R * 0.84f, cx + dx * R * 0.97f, cy + dy * R * 0.97f, mk)
            c.drawCircle(cx + dx * R * 0.905f, cy + dy * R * 0.905f, 15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = 0xFFFF5A4E.toInt() })
            // the name, as large as fits inside the ring, fully vocalised (Amiri)
            val nl = fit(s.main, s.mainSize * (if (square) 0.82f else 1f), 60f, amiri, white, (R * 1.5f).toInt(), R * 0.9f, true, oneLine = true)
            draw(nl, cy - nl.height / 2f - 8f)
            val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red }
            c.drawRoundRect(RectF(cx - 34f, cy + nl.height / 2f + 2f, cx + 34f, cy + nl.height / 2f + 9f), 4f, 4f, lineP)
            y = cy + R + (if (square) 38f else 70f)
        } else {
            // text card (hadith): narrator · text · reference
            y = if (square) 170f else 380f
            val maxMain = if (square) 470f else 820f
            s.pre?.let { val l = layout(it, if (square) 34f else 40f, tajM, 0xCCFFFFFF.toInt(), 900, true); draw(l, y); y += l.height + 22f }
            val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x52000000 }
            val ml = fit(s.main, s.mainSize * (if (square) 0.8f else 1f), 34f, amiri, white, 880, maxMain, true, spacing = 1.08f)
            c.drawRoundRect(RectF(60f, y - 34f, W - 60f, y + ml.height + 34f), 46f, 46f, box)
            draw(ml, y); y += ml.height + 60f
        }
        s.sub?.let {
            val l = layout(it, if (s.ring != null) (if (square) 44f else 54f) else (if (square) 30f else 36f), if (s.ring != null && s.subLtr) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else tajB,
                if (s.ring != null) white else 0xB3FFFFFF.toInt(), 920, !s.subLtr)
            draw(l, y); y += l.height + (if (s.ring != null) 18f else 30f)
        }
        val footTop = if (square) 940f else 1640f
        s.bodyLabel?.let { val l = layout(it, if (square) 28f else 32f, tajB, 0x99FFFFFF.toInt(), 900, true, shadow = false); draw(l, y); y += l.height + 10f }
        s.body?.let {
            val tf = if (s.bodyRtl) tajM else Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            val l = fit(it, if (square) 38f else 46f, 26f, tf, 0xE6FFFFFF.toInt(), 900, footTop - y - 40f, s.bodyRtl, spacing = 1.12f)
            draw(l, y)
        }
        // brand: sun mark + «تفاؤل», t.me/tafaulapp under it
        val bl = layout("تفاؤل", if (square) 50f else 60f, tajB, white, 600, true, shadow = false)
        val bw = bl.getLineWidth(0)
        val markS = if (square) 54f else 64f
        val gap = 18f
        val total = markS + gap + bw
        val x0 = (W - total) / 2f
        val by = footTop
        sunMark(c, x0 + markS / 2f, by + bl.height / 2f, markS)
        c.save(); c.translate(x0 + markS + gap - (bl.width - bw) / 2f, by); bl.draw(c); c.restore()
        val ul = layout("t.me/tafaulapp", if (square) 28f else 32f, tajM, 0xA6FFFFFF.toInt(), 600, false, shadow = false)
        draw(ul, by + bl.height + 6f)
        return out
    }

    /** The app's mark (rising sun over two lines), white — same drawing as the dial's centre. */
    fun sunMark(c: android.graphics.Canvas, cx: Float, cy: Float, size: Float) {
        val u = size * 0.62f
        val y0 = cy + u * 0.10f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; strokeCap = Paint.Cap.ROUND }
        val sun = u * 0.36f
        c.drawArc(RectF(cx - sun, y0 - sun, cx + sun, y0 + sun), 180f, 180f, true, p)
        p.strokeWidth = u * 0.085f
        for (i in 0 until 5) {
            val th = Math.toRadians(-150.0 + i * 30.0); val dx = cos(th).toFloat(); val dy = sin(th).toFloat()
            c.drawLine(cx + dx * u * 0.52f, y0 + dy * u * 0.52f, cx + dx * u * 0.74f, y0 + dy * u * 0.74f, p)
        }
        p.strokeWidth = u * 0.075f
        c.drawLine(cx - u * 0.78f, y0 + u * 0.16f, cx + u * 0.78f, y0 + u * 0.16f, p)
        p.alpha = 180
        c.drawLine(cx - u * 0.46f, y0 + u * 0.34f, cx + u * 0.46f, y0 + u * 0.34f, p)
    }

    /** Test hook: the last rendered pair. */
    var last: Pair<Bitmap, Bitmap>? = null

    /** «مشاركة»: both shapes rendered, the person picks one, then the app's share hub (WhatsApp · Instagram · Snapchat · more). */
    fun pick(ctx: Context, s: Spec, shown: TsbMedia.Shown?) {
        val p = poster(ctx, shown)
        val story = render(ctx, s, p, false); val square = render(ctx, s, p, true)
        last = story to square
        val d = AsmaData.get(); val lang = AsmaData.lang()
        Sheets.show { CardShareChooser(story, square, d.ui("share_pick", lang).ifBlank { "اختر شكل الصورة" }, d.ui("share_story", lang).ifBlank { "ستوري" }, d.ui("share_square", lang).ifBlank { "مربع" }) }
    }
}

@Composable
fun CardShareChooser(story: Bitmap, square: Bitmap, title: String, storyLabel: String, squareLabel: String) {
    val t = tt()
    Txt(title, Modifier.fillMaxWidth().padding(bottom = 10.dp), size = 17.sp, weight = FontWeight.Bold, align = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        for ((b, label) in listOf(story to storyLabel, square to squareLabel)) {
            val img = remember(b) { b.asImageBitmap() }
            Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { Sheets.close(); ShareHub.image(b, "t.me/tafaulapp") }.padding(6.dp).testTag("share-$label"),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Image(img, null, Modifier.width(if (b.height > b.width) 128.dp else 168.dp).aspectRatio(b.width / b.height.toFloat()).clip(RoundedCornerShape(14.dp)).border(1.dp, t.cardStroke, RoundedCornerShape(14.dp)))
                Spacer(Modifier.height(8.dp))
                Txt(label, size = 14.sp, weight = FontWeight.SemiBold)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/* ------------------------------------------------------------------ «اسم اليوم» card */

/** Home card: today's name (Amiri, vocalised) with its meaning; tap = the dial on this name; share = the share card. */
@Composable
fun AsmaDayCard() {
    if (!AsmaFeatures.day) return
    Prefs.watch(); AsmaData.ver.intValue
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { AsmaData.refresh() }
    val s = remember(AsmaData.ver.intValue) { AsmaData.get() }
    if (s.names.size != AsmaData.COUNT) return
    val lang = AsmaData.lang()
    val n = s.names[AsmaDay.index(s)]
    val t = tt()
    GCard(Modifier.fillMaxWidth().testTag("asma-day-card"), onClick = { Nav.go("asma", "day") }, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(AsmaUi.red))
            Spacer(Modifier.width(7.dp))
            Txt(AsmaDay.title(s, lang), Modifier.weight(1f), size = 13.5.sp, weight = FontWeight.Bold, color = t.sub, maxLines = 1)
            if (AsmaFeatures.share) Box(Modifier.size(34.dp).clip(CircleShape).background(t.soft).clickable { CardShare.pick(ctx, CardShare.forName(s, n, lang, day = true), null) }.testTag("asma-day-share"),
                contentAlignment = Alignment.Center) { PIcon("share-network", t.fg, 17.dp) }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(n.ar, Modifier.fillMaxWidth(), color = t.fg, fontSize = 34.sp, fontFamily = AsmaUi.amiri, textAlign = TextAlign.Center, maxLines = 1, style = TextStyle(lineHeight = 56.sp))
        }
        Box(Modifier.align(Alignment.CenterHorizontally).width(26.dp).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(AsmaUi.red))
        Spacer(Modifier.height(8.dp))
        if (lang != "ar" && lang != "ur") Txt(n.translit(lang), Modifier.fillMaxWidth(), size = 15.sp, weight = FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1)
        Txt(n.meaningFor(lang), Modifier.fillMaxWidth(), size = 14.sp, color = t.fg.copy(alpha = 0.78f), align = TextAlign.Center, maxLines = 3, lineHeight = 21.sp,
            font = if (lang == "ar") AsmaUi.tajawal else null)
    }
}

/* ------------------------------------------------------------------ «احفظها» */

/**
 * Light quiz over the verified data only: a meaning → pick the name out of 4, and the reverse (name → meaning).
 * Per-name level 0…3 on the phone ("asma.q.lv", 99 digits): right +1, wrong → 0; mastered = level ≥ 2 (twice right in a row).
 * Day streak like the tasbeeh's (a day with at least one answer). Distractors never come from the same look-alike group
 * ("quiz_groups" in the data: e.g. الغفار / الغفور / العفو), so exactly one option is right.
 */
object AsmaQuiz {
    const val ROUND = 10
    class Q(val answer: Int, val options: List<Int>, val reverse: Boolean)
    var rnd: java.util.Random = java.util.Random()

    fun levels(): IntArray { val s = Prefs.str("asma.q.lv") ?: ""; return IntArray(AsmaData.COUNT) { i -> s.getOrNull(i)?.digitToIntOrNull()?.coerceIn(0, 3) ?: 0 } }
    fun saveLevels(lv: IntArray) = Prefs.setStr("asma.q.lv", lv.joinToString(""))
    fun mastered(lv: IntArray = levels()) = lv.count { it >= 2 }
    fun streak(today: String = TsbGoal.today()): Int {
        val last = Prefs.str("asma.q.day") ?: return 0
        return if (last == today || last == TsbGoal.yesterday(today)) Prefs.int("asma.q.streak") else 0
    }
    private fun touchDay(today: String = TsbGoal.today()) {
        val last = Prefs.str("asma.q.day")
        if (last == today) return
        Prefs.setInt("asma.q.streak", if (last == TsbGoal.yesterday(today)) Prefs.int("asma.q.streak") + 1 else 1)
        Prefs.setStr("asma.q.day", today)
    }
    fun confusable(s: AsmaSet, a: Int, b: Int): Boolean {
        val na = s.names[a].n; val nb = s.names[b].n
        return s.groups.any { na in it && nb in it }
    }
    /** Next question: unmastered names first (weights 6/4/1/½ by level), never one of the last few answers. */
    fun next(s: AsmaSet, lv: IntArray, recent: List<Int>, reverse: Boolean, lang: String): Q {
        val w = DoubleArray(AsmaData.COUNT) { i -> if (i in recent) 0.0 else when (lv[i]) { 0 -> 6.0; 1 -> 4.0; 2 -> 1.0; else -> 0.5 } }
        var r = rnd.nextDouble() * w.sum(); var ans = 0
        for (i in w.indices) { r -= w[i]; if (r <= 0) { ans = i; break } }
        val pool = (0 until AsmaData.COUNT).filter { it != ans && !confusable(s, ans, it) && s.names[it].meaningFor(lang) != s.names[ans].meaningFor(lang) }.toMutableList()
        val opts = ArrayList<Int>()
        while (opts.size < 3 && pool.isNotEmpty()) {
            val c = pool.removeAt(rnd.nextInt(pool.size))
            if (opts.none { confusable(s, it, c) }) opts += c
        }
        opts += ans
        java.util.Collections.shuffle(opts, rnd)
        return Q(ans, opts, reverse)
    }
    /** Records an answer; returns true when right. */
    fun answer(q: Q, chosen: Int): Boolean {
        val ok = chosen == q.answer
        val lv = levels(); lv[q.answer] = if (ok) min(lv[q.answer] + 1, 3) else 0; saveLevels(lv)
        touchDay()
        return ok
    }
}

@Composable
fun AsmaQuizPanel(data: AsmaSet, lang: String, modifier: Modifier, onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var lv by remember { mutableStateOf(AsmaQuiz.levels()) }
    val recent = remember { mutableStateListOf<Int>() }
    var q by remember { mutableStateOf(AsmaQuiz.next(data, lv, emptyList(), false, lang)) }
    var picked by remember { mutableStateOf<Int?>(null) }
    val ar = lang == "ar"
    val uiFont = if (ar) AsmaUi.tajawal else null
    fun choose(i: Int) {
        if (picked != null || finished) return
        picked = i
        val ok = AsmaQuiz.answer(q, i)
        lv = AsmaQuiz.levels()
        if (ok) { score++; TsbAudio.tap(); AsmaHaptic.light() } else Haptics.tick(strong = false)
    }
    AsmaUi.quizHook = { k -> choose(q.options[k.coerceIn(0, q.options.size - 1)]) }
    AsmaUi.quizAnswerIndex = { q.options.indexOf(q.answer) }
    LaunchedEffect(picked) {
        val p = picked ?: return@LaunchedEffect
        kotlinx.coroutines.delay(if (p == q.answer) 950L else 1900L)
        recent.add(q.answer); while (recent.size > 6) recent.removeAt(0)
        if (round + 1 >= AsmaQuiz.ROUND) { finished = true; TsbAudio.complete() }
        else { round++; q = AsmaQuiz.next(data, lv, recent.toList(), round % 2 == 1, lang) }
        picked = null
    }
    val m = AsmaQuiz.mastered(lv)
    val streak = AsmaQuiz.streak()
    Column(modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // progress: mastered x / 99 · day streak
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(data.ui("quiz_mastered", lang).ifBlank { "{0} / {1}" }.replace("{0}", Lang.num(m)).replace("{1}", Lang.num(AsmaData.COUNT)),
                Modifier.weight(1f), color = Color.White.copy(alpha = 0.9f), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, fontFamily = uiFont, maxLines = 1)
            if (streak > 0) Txt("🔥 " + data.ui("quiz_streak", lang) + ": " + Lang.num(streak), color = Color.White.copy(alpha = 0.85f), size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.12f))) {
            val f by animateFloatAsState(m / AsmaData.COUNT.toFloat(), tween(500), label = "mastered")
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(AsmaUi.red, AsmaUi.redHi))))
        }
        Spacer(Modifier.height(18.dp))
        if (finished) {
            Spacer(Modifier.weight(0.5f))
            Text(data.ui("quiz_result", lang).replace("{0}", Lang.num(score)).replace("{1}", Lang.num(AsmaQuiz.ROUND)), color = Color.White, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, fontFamily = uiFont, textAlign = TextAlign.Center, modifier = Modifier.testTag("quiz-result"))
            Spacer(Modifier.height(8.dp))
            Text(data.ui("quiz_mastered", lang).replace("{0}", Lang.num(m)).replace("{1}", Lang.num(AsmaData.COUNT)), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontFamily = uiFont)
            Spacer(Modifier.height(26.dp))
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(AsmaUi.red).clickable { round = 0; score = 0; finished = false; q = AsmaQuiz.next(data, lv, recent.toList(), false, lang) }
                .padding(horizontal = 26.dp, vertical = 11.dp)) { Text(data.ui("quiz_again", lang), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = uiFont) }
            Spacer(Modifier.height(12.dp))
            Text(data.ui("quiz_back", lang), Modifier.clip(RoundedCornerShape(16.dp)).clickable { onClose() }.padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, fontFamily = uiFont)
            Spacer(Modifier.weight(1f))
            return@Column
        }
        // round progress
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(data.ui("quiz_round", lang).replace("{0}", Lang.num(round + 1)).replace("{1}", Lang.num(AsmaQuiz.ROUND)), color = Color.White.copy(alpha = 0.6f), fontSize = 12.5.sp, fontFamily = uiFont)
            Spacer(Modifier.width(10.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0 until AsmaQuiz.ROUND) Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (i < round || (i == round && picked != null)) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f)))
            }
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(round to q, transitionSpec = {
            (fadeIn(tween(300, delayMillis = 60)) + slideInHorizontally(tween(340)) { if (Lang.rtl) -it / 8 else it / 8 }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { if (Lang.rtl) it / 10 else -it / 10 })
        }, label = "quiz-q") { (_, qq) ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val a = data.names[qq.answer]
                Text(data.ui(if (qq.reverse) "quiz_q_meaning" else "quiz_q_name", lang), color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, fontFamily = uiFont, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.34f)).border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                    if (qq.reverse) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(a.ar, color = Color.White, fontSize = 40.sp, fontFamily = AsmaUi.amiri, textAlign = TextAlign.Center, maxLines = 1, style = TextStyle(lineHeight = 64.sp), modifier = Modifier.testTag("quiz-prompt"))
                        }
                        if (lang != "ar" && lang != "ur") Text(a.translit(lang), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    } else Text(a.meaningFor(lang), color = Color.White, fontSize = 17.sp, fontFamily = uiFont, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, lineHeight = 26.sp, maxLines = 4,
                        modifier = Modifier.testTag("quiz-prompt"))
                }
                Spacer(Modifier.height(16.dp))
                for ((k, o) in qq.options.withIndex()) {
                    val on = data.names[o]
                    val state = when { picked == null -> 0; o == qq.answer -> 1; o == picked -> 2; else -> 3 }
                    val bg = when (state) { 1 -> Color(0xFF2FB36A).copy(alpha = 0.85f); 2 -> AsmaUi.red.copy(alpha = 0.85f); else -> Color.White.copy(alpha = if (state == 3) 0.05f else 0.10f) }
                    val sc by animateFloatAsState(if (state == 1) 1.03f else 1f, tween(220), label = "opt")
                    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).scale(sc).clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, Color.White.copy(alpha = if (state == 0) 0.14f else 0f), RoundedCornerShape(16.dp))
                        .clickable(enabled = picked == null) { choose(o) }.padding(horizontal = 14.dp, vertical = if (qq.reverse) 10.dp else 6.dp).testTag("quiz-opt-$k"),
                        contentAlignment = Alignment.Center) {
                        val alpha = if (state == 3) 0.45f else 1f
                        if (qq.reverse) Text(on.meaningFor(lang), color = Color.White.copy(alpha = alpha), fontSize = 14.5.sp, fontFamily = uiFont, textAlign = TextAlign.Center, lineHeight = 20.sp, maxLines = 3)
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(on.ar, color = Color.White.copy(alpha = alpha), fontSize = 26.sp, fontFamily = AsmaUi.amiri, maxLines = 1, style = TextStyle(lineHeight = 42.sp))
                            }
                            if (lang != "ar" && lang != "ur") Text("  " + on.translit(lang), color = Color.White.copy(alpha = alpha * 0.75f), fontSize = 13.5.sp, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val p = picked
                Text(if (p == null) " " else if (p == qq.answer) data.ui("quiz_correct", lang) else (if (qq.reverse) data.ui("quiz_wrong", lang) else data.ui("quiz_wrong", lang) + ": " + a.ar),
                    color = if (p == null) Color.Transparent else if (p == qq.answer) Color(0xFF7BE0A6) else Color.White.copy(alpha = 0.85f), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = uiFont, textAlign = TextAlign.Center)
            }
        }
    }
}

/* ------------------------------------------------------------------ «حديث اليوم» */

class HadithItem(val n: Int, val ar: String, val narrator: String, val refAr: String, val refEn: String, val meaning: Map<String, String>) {
    fun meaningFor(lang: String) = meaning[lang]?.takeIf { it.isNotBlank() } ?: meaning["en"] ?: ""
}
class HadithSet(val items: List<HadithItem>, val ui: Map<String, Map<String, String>>, val version: Int, val anchor: String) {
    fun ui(key: String, lang: String): String = ui[lang]?.get(key)?.takeIf { it.isNotBlank() } ?: ui["en"]?.get(key) ?: ui["ar"]?.get(key) ?: ""
}

/** Bundled assets/hadith/daily.json (Bukhari / Muslim only, each verified on sunnah.com and dorar.net); the server copy
 *  (<Backend.base>/hadith/v1/daily.json) replaces it when it validates and is at least as new — a fix needs no update. */
object HadithData {
    val url = Backend.base + "/hadith/v1/daily.json"
    private val cacheFile get() = File(App.ctx.filesDir, "hadith/daily.json")
    val ver = mutableIntStateOf(0)
    @Volatile private var cur: HadithSet? = null
    @Volatile private var fetching = false
    val enabled get() = Remote.flag("hadith_day_enabled", true)

    fun parse(text: String): HadithSet? = runCatching {
        val o = JSONObject(text)
        val arr = o.getJSONArray("items")
        val out = ArrayList<HadithItem>()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val m = HashMap<String, String>(); e.optJSONObject("meaning")?.let { mo -> mo.keys().forEach { k -> m[k] = mo.optString(k) } }
            out += HadithItem(e.getInt("n"), e.getString("ar"), e.optString("narrator_ar"), e.optString("ref_ar"), e.optString("ref_en"), m)
        }
        val ui = HashMap<String, Map<String, String>>()
        o.optJSONObject("ui")?.let { uo -> uo.keys().forEach { lang -> uo.optJSONObject(lang)?.let { lo -> val mm = HashMap<String, String>(); lo.keys().forEach { k -> mm[k] = lo.optString(k) }; ui[lang] = mm } } }
        val set = HadithSet(out.sortedBy { it.n }, ui, o.optInt("version", 1), o.optString("anchor").ifBlank { "2026-11-02" })
        if (set.items.isEmpty() || set.items.any { it.ar.isBlank() || it.refAr.isBlank() || it.meaningFor("en").isBlank() }) null else set
    }.getOrNull()

    fun bundled(): HadithSet? = runCatching { parse(App.ctx.assets.open("hadith/daily.json").bufferedReader().readText()) }.getOrNull()
    fun get(): HadithSet? {
        cur?.let { return it }
        val c = runCatching { if (cacheFile.exists()) parse(cacheFile.readText()) else null }.getOrNull()
        val b = bundled()
        val pick = if (c != null && (b == null || c.version >= b.version)) c else b
        cur = pick
        return pick
    }
    fun today(now: Long = System.currentTimeMillis()): HadithItem? = get()?.let { it.items[DayIndex.of(it.anchor, it.items.size, now)] }
    fun refresh() {
        if (fetching || !Backend.networkEnabled) return
        if (System.currentTimeMillis() - Prefs.long("hadith.fetchedAt") < 6 * 3_600_000L && cacheFile.exists()) return
        fetching = true
        Backend.io {
            try {
                val r = Backend.call("GET", url + "?v=" + (System.currentTimeMillis() / 3_600_000))
                val body = r.body
                if (r.code == 200 && body != null) parse(body)?.let { s ->
                    cacheFile.parentFile?.mkdirs(); cacheFile.writeText(body)
                    Backend.main { Prefs.setLong("hadith.fetchedAt", System.currentTimeMillis()); val b = bundled(); if (b == null || s.version >= b.version) { cur = s; ver.intValue++ } }
                }
            } finally { fetching = false }
        }
    }
}

/** Home card: the Arabic text as stored (Amiri), narrator and reference; other languages add «ترجمة المعنى». Share = the share card. */
@Composable
fun HadithDayCard() {
    if (!HadithData.enabled) return
    Prefs.watch(); HadithData.ver.intValue
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { HadithData.refresh() }
    val d = remember(HadithData.ver.intValue) { HadithData.get() } ?: return
    val h = remember(HadithData.ver.intValue, DayIndex.epochDay()) { HadithData.today() } ?: return
    val lang = AsmaData.lang()
    val t = tt()
    GCard(Modifier.fillMaxWidth().testTag("hadith-card"), padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PIcon("quotes", t.accent, 16.dp)
            Spacer(Modifier.width(7.dp))
            Txt(d.ui("title", lang).ifBlank { "حديث اليوم" }, Modifier.weight(1f), size = 13.5.sp, weight = FontWeight.Bold, color = t.sub, maxLines = 1)
            Box(Modifier.size(34.dp).clip(CircleShape).background(t.soft).clickable { showStoryCardSheet(StoryCardPayload.fromHadith(h.narrator, h.ar, h.refAr)) }.testTag("hadith-share"),
                contentAlignment = Alignment.Center) { PIcon("share-network", t.fg, 17.dp) }
        }
        Spacer(Modifier.height(6.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(Modifier.fillMaxWidth()) {
                if (h.narrator.isNotBlank()) Text(h.narrator, color = t.sub, fontSize = 13.sp, fontFamily = AsmaUi.tajawal, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                Text(h.ar, color = t.fg, fontSize = 20.sp, fontFamily = AsmaUi.amiri, lineHeight = 36.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                Text(h.refAr, color = t.sub, fontSize = 12.5.sp, fontFamily = AsmaUi.tajawal, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Start)
            }
        }
        if (lang != "ar") {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(0.8.dp).background(t.divider))
            Spacer(Modifier.height(8.dp))
            Txt(d.ui("tr_label", lang).ifBlank { "ترجمة المعنى" }, size = 12.sp, weight = FontWeight.Bold, color = t.sub)
            Txt(h.meaningFor(lang), size = 14.5.sp, color = t.fg.copy(alpha = 0.85f), lineHeight = 21.sp)
            if (h.refEn.isNotBlank()) Txt(h.refEn, size = 11.5.sp, color = t.sub)
        }
    }
}

/* ------------------------------------------------------------------ «وضع الجمعة» */

/**
 * Fridays: a home card (سورة الكهف → the Mushaf at al-Kahf · الصلاة على النبي ﷺ · the last hour before Maghrib, from the app's own
 * prayer times) and reminders: al-Kahf in the morning, salawat twice in the day, «آخر ساعة قبل المغرب». Plain wording, no hadith quoted.
 */
object FridayMode {
    val enabled get() = Remote.flag("friday_mode_enabled", true)
    /** On by default (the app already asks for notification permission at launch); replaces the older single Friday reminder. */
    var on: Boolean
        get() = Prefs.bool("fri.on", true)
        set(v) { Prefs.setBool("fri.on", v); PNotif.reschedule() }
    var testNow: Long? = null
    fun now() = testNow ?: System.currentTimeMillis()
    fun isFriday(t: Long = now()) = java.util.Calendar.getInstance().apply { timeInMillis = t }.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY
    /** [maghrib − 60 min, maghrib) of that day, or null without prayer times. */
    fun lastHour(t: Long = now()): Pair<Long, Long>? = runCatching { PrayerApi.day(t).firstOrNull { it.key == "maghrib" }?.time }.getOrNull()?.let { (it - 3_600_000L) to it }
    var kahfDone: Boolean
        get() = Prefs.str("fri.kahf") == PDay.of(PDay.today())
        set(v) { Prefs.setStr("fri.kahf", if (v) PDay.of(PDay.today()) else "") }
    val salawat = listOf(11 to 0, 14 to 30)

    fun plan() {
        runCatching {
            val active = enabled && on
            if (active && Reminders.has("rem.fri")) Reminders.cancel("rem.fri")
            if (!active) { Reminders.cancelPrefix("fri."); return }
            PRem.friday.let { (h, m) -> Reminders.weekly("fri.kahf", java.util.Calendar.FRIDAY, h, m, L("يوم الجمعة"), L("وقت قراءة سورة الكهف — اضغط لفتحها في المصحف."), "mushaf", "sura=18&ayah=1") }
            salawat.forEachIndexed { i, (h, m) -> Reminders.weekly("fri.sal$i", java.util.Calendar.FRIDAY, h, m, L("الصلاة على النبي ﷺ"), L("اللهم صلِّ وسلِّم على نبينا محمد"), "home", null) }
            // the last hour before Maghrib: one-off for the next two Fridays (Maghrib moves every week)
            val c = java.util.Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
            var planned = 0
            for (d in 0 until 15) {
                if (planned >= 2) break
                val day = (c.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, d); set(java.util.Calendar.HOUR_OF_DAY, 12) }
                if (day.get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.FRIDAY) continue
                val w = lastHour(day.timeInMillis) ?: continue
                if (w.first > System.currentTimeMillis()) {
                    Reminders.at("fri.hour.${PDay.of(day.timeInMillis)}", w.first, L("آخر ساعة قبل المغرب"), L("يوم الجمعة: بقيت ساعة على المغرب، أكثِر من الدعاء."), "home", null)
                }
                planned++
            }
        }
    }
}

@Composable
fun FridayCard() {
    if (!FridayMode.enabled || !FridayMode.isFriday()) return
    Prefs.watch()
    val t = tt()
    val now = FridayMode.now()
    val w = remember(now / 60_000) { FridayMode.lastHour(now) }
    val inHour = w != null && now >= w.first && now < w.second
    GCard(Modifier.fillMaxWidth().testTag("friday-card"), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), tint = Color(0xFF1FA48A)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ThemedTile("mosque", "teal", 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(L("يوم الجمعة"), size = 17.sp, weight = FontWeight.Bold)
                Txt(L("الكهف · الصلاة على النبي ﷺ · ساعة الدعاء"), size = 12.5.sp, color = t.sub, maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        FridayRow("book-open-text", L("سورة الكهف"), if (FridayMode.kahfDone) L("قرأتها اليوم ✓") else L("اقرأها اليوم — تفتح في المصحف"), done = FridayMode.kahfDone,
            onCheck = { FridayMode.kahfDone = !FridayMode.kahfDone }) { Nav.go("mushaf", "sura=18&ayah=1") }
        FridayRow("hand-heart", L("الصلاة على النبي ﷺ"), L("اللهم صلِّ وسلِّم على نبينا محمد")) { Phrases.byId(1039)?.let { PhraseStore.set(it) } }
        val hourSub = when {
            w == null -> L("يحتاج مواقيت الصلاة لمدينتك")
            inHour -> L("الآن — أكثِر من الدعاء حتى المغرب ({0})", Fmt.time(java.util.Date(w.second)))
            now >= w.second -> L("انتهت لهذا اليوم")
            else -> L("آخر ساعة قبل المغرب: {0} – {1}", Fmt.time(java.util.Date(w.first)), Fmt.time(java.util.Date(w.second)))
        }
        FridayRow("clock", L("ساعة الدعاء"), hourSub, highlight = inHour) { Nav.go("prayer") }
    }
}

@Composable
private fun FridayRow(icon: String, title: String, sub: String, done: Boolean = false, highlight: Boolean = false, onCheck: (() -> Unit)? = null, onClick: () -> Unit) {
    val t = tt()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(clickMod(onClick)).padding(vertical = 8.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (highlight) Color(0xFF1FA48A) else t.soft), contentAlignment = Alignment.Center) { PIcon(icon, if (highlight) Color.White else t.accent, 17.dp) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
            Txt(sub, size = 12.5.sp, color = if (highlight) t.fg else t.sub, maxLines = 2)
        }
        if (onCheck != null) Box(Modifier.size(30.dp).clip(CircleShape).background(if (done) Color(0xFF1FA48A) else Color.Transparent).border(1.5.dp, if (done) Color(0xFF1FA48A) else t.divider, CircleShape)
            .clickable { onCheck() }, contentAlignment = Alignment.Center) { if (done) PIcon("check", Color.White, 15.dp) }
    }
}

/* ------------------------------------------------------------------ القبلة (v4.9.9 look) */

/**
 * The Qibla screen in the tasbeeh / «أسماء الله الحسنى» look: the same moving scenes and picker, dark gradient, a translucent dial
 * with fine ticks (rotates with the phone), a RED needle to the Qibla, the sun mark in the centre, a soft glass tick + light haptic
 * when the top of the phone meets the Qibla. The bearing, heading and alignment logic are the previous screen's, unchanged.
 */
@Composable
fun QiblaStyled(fakeHeading: Float? = null) {
    Prefs.watch()
    val ctx = LocalContext.current
    val loc = PStore.location
    // v5.0.1 (vc63): the Qibla uses the phone's real position — it locates when the prayer location is still the built-in Riyadh
    // fallback (asking for permission once) or already «automatic»; a city the user chose is kept. The place line says which.
    val isDefault = PLocation.isDefault()
    var askedNo by remember { mutableStateOf(false) }
    val launcherQ = if (fakeHeading == null) androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) PLocation.fetch(ctx) else askedNo = true } else null
    LaunchedEffect(Unit) {
        if (fakeHeading == null && (isDefault || loc.automatic)) {
            if (PLocation.granted(ctx)) PLocation.fetch(ctx)
            else if (isDefault && !Prefs.bool("qibla.askedLoc")) { Prefs.setBool("qibla.askedLoc", true); runCatching { launcherQ?.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) } }
        }
    }
    val placeLabel = when {
        isDefault -> L("{0} (افتراضي)", PCities.label(loc.name))
        loc.automatic -> L("{0} (موقعك الحالي)", PCities.label(loc.name))
        else -> L("{0} (مدينة مختارة)", PCities.label(loc.name))
    }
    val bearing = PQibla.bearing(loc.latitude, loc.longitude)
    val live = rememberHeading(loc.latitude, loc.longitude)
    val hd = fakeHeading ?: live
    val heading = hd ?: 0f
    val rel = (bearing - heading).toFloat()
    val aligned = hd != null && abs(((rel + 540f) % 360f) - 180f) < 4f
    LaunchedEffect(aligned) { if (aligned) { TsbAudio.tap(); Haptics.tick(strong = true) } }
    var dialAcc by remember { mutableFloatStateOf(-heading) }
    var arrowAcc by remember { mutableFloatStateOf(rel) }
    fun near(acc: Float, target: Float): Float { var d = (target - acc) % 360f; if (d > 180) d -= 360; if (d < -180) d += 360; return acc + d }
    dialAcc = near(dialAcc, -heading); arrowAcc = near(arrowAcc, rel)
    val dial by animateFloatAsState(dialAcc, tween(250), label = "dial")
    val needle by animateFloatAsState(arrowAcc, tween(250), label = "needle")
    val glow by animateFloatAsState(if (aligned) 1f else 0f, tween(300), label = "glow")
    val pushed = Nav.depth > 0
    var shown by remember { mutableStateOf<TsbMedia.Shown?>(null) }
    var soundVer by remember { mutableIntStateOf(0) }
    val showScene: (TsbMedia.Shown) -> Unit = remember { { s -> shown = s; Prefs.setStr("tsb.lastbg", s.id); TsbAudio.ambient(ctx.applicationContext, s.sound, s.fallback, s.rawSound) } }
    LaunchedEffect(Unit) { TsbAudio.init(ctx.applicationContext); tsbStart(ctx, { shown }, showScene) }
    DisposableEffect(Unit) { onDispose { TsbAudio.leave() } }
    val openPicker = { Sheets.show { TsbScenePicker(shown?.id) { b -> tsbPick(ctx, b, { shown }, showScene) } } }
    val ar = Lang.isArabic
    val uiFont = if (ar) AsmaUi.tajawal else null
    BoxWithConstraints(Modifier.fillMaxSize().background(if (TsbUi.testNoBackground) Color.Transparent else Color(0xFF05040C)).testTag("qibla")) {
        if (!TsbUi.testNoBackground) androidx.compose.animation.Crossfade(shown, animationSpec = tween(900), label = "qibla-bg") { st -> if (st != null) TsbBackground(st) else Box(Modifier.fillMaxSize().background(Color(0xFF05040C))) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.18f to Color.Black.copy(alpha = 0.28f), 0.5f to Color.Black.copy(alpha = 0.25f), 1f to Color.Black.copy(alpha = 0.75f))))
        val ti = AsmaUi.testInsetsDp
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val statusTop = ti?.let { it.first.dp } ?: with(dens) { WindowInsets.statusBars.getTop(dens).toDp() }
        val W = maxWidth
        val R = min(W.value * 0.43f, (maxHeight.value - statusTop.value - 300f) / 2f).coerceAtLeast(110f).dp
        Column(Modifier.fillMaxSize().padding(top = statusTop), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp)) { if (pushed) AsmaGlassButton("caret-left") { Nav.back() } }
                Text(L("القبلة"), Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontFamily = uiFont, maxLines = 1)
                AsmaGlassButton("images") { openPicker() }
                Spacer(Modifier.width(8.dp))
                soundVer
                AsmaGlassButton(if (TsbAudio.muted) "speaker.slash.fill" else "speaker.wave.2.fill") { TsbAudio.muted = !TsbAudio.muted; soundVer++ }
            }
            Spacer(Modifier.height(10.dp))
            Text(if (aligned) L("أنت باتجاه القبلة ✓") else L("وجّه أعلى الجوال نحو السهم"), color = if (aligned) Color(0xFFFF7A6E) else Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                fontFamily = uiFont, textAlign = TextAlign.Center, modifier = Modifier.testTag("qibla-status"))
            Spacer(Modifier.height(18.dp))
            QiblaDial(R, dial, needle, glow, ar)
            Spacer(Modifier.height(22.dp))
            Text(L("اتجاه القبلة: {0}° من الشمال", Lang.num(Math.round(bearing))), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = uiFont, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(L("المسافة إلى مكة: {0} كم", Lang.num(Math.round(PQibla.distanceKm(loc.latitude, loc.longitude)), grouping = true)), color = Color.White.copy(alpha = 0.78f), fontSize = 15.sp, fontFamily = uiFont, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(if (PLocation.busy.value) L("جارٍ تحديد موقعك…") else L("الموقع: {0}", placeLabel), color = Color.White.copy(alpha = 0.62f), fontSize = 12.5.sp, fontFamily = uiFont, textAlign = TextAlign.Center)
            if (isDefault && !PLocation.busy.value) {
                Text(L("القبلة محسوبة من موقع افتراضي. فعّل الموقع لاتجاه أدق."), Modifier.padding(horizontal = 30.dp, vertical = 4.dp), color = Color.White.copy(alpha = 0.75f), fontSize = 12.5.sp, fontFamily = uiFont, textAlign = TextAlign.Center)
                val denied = askedNo || (Prefs.bool("qibla.askedLoc") && !PLocation.granted(ctx))
                Text(if (denied) L("افتح الإعدادات") else L("استخدم موقعي"), Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
                    .clickable {
                        if (PLocation.granted(ctx)) PLocation.fetch(ctx)
                        else if (denied) runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        else { Prefs.setBool("qibla.askedLoc", true); runCatching { launcherQ?.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) } }
                    }.padding(horizontal = 14.dp, vertical = 7.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = uiFont)
            }
            if (hd == null) Text(L("البوصلة غير متاحة — ضع الجوال مسطحًا وحرّكه على شكل ٨"), Modifier.padding(horizontal = 30.dp, vertical = 6.dp), color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp, fontFamily = uiFont, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun QiblaDial(R: androidx.compose.ui.unit.Dp, dial: Float, needle: Float, glow: Float, ar: Boolean) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val cardinals = remember(ar) { if (ar) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W") }
    androidx.compose.foundation.Canvas(Modifier.size(R * 2 + 24.dp)) {
        val c = center; val r = R.toPx()
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent), c, r * 1.3f), r * 1.3f, c)
        drawCircle(Brush.radialGradient(0.8f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent, center = c, radius = r * 1.07f), r * 1.07f, c)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1E1E22).copy(alpha = 0.78f), Color(0xFF111114).copy(alpha = 0.88f)), c, r), r, c)
        drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.10f)), androidx.compose.ui.geometry.Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Offset(c.x + r, c.y + r)),
            r - 1.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
        // the compass rose: 120 fine ticks (3°), majors every 30°, cardinal letters — rotates with the phone
        rotate(dial, c) {
            for (k in 0 until 120) {
                val th = Math.toRadians(k * 3.0); val d = androidx.compose.ui.geometry.Offset(sin(th).toFloat(), -cos(th).toFloat())
                val major = k % 10 == 0; val card = k % 30 == 0
                val r2 = r * 0.95f; val r1 = if (card) r * 0.85f else if (major) r * 0.875f else r * 0.91f
                drawLine(Color.White.copy(alpha = if (card) 0.95f else if (major) 0.7f else 0.28f), c + d * r1, c + d * r2, strokeWidth = (if (card) 2.2f else if (major) 1.6f else 1.0f).dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            cardinals.forEachIndexed { i, s ->
                val lay = measurer.measure(s, TextStyle(color = if (i == 0) Color(0xFFFF5A4E) else Color.White, fontSize = (r * 0.075f / density).sp, fontWeight = FontWeight.Bold))
                val th = Math.toRadians(i * 90.0); val d = androidx.compose.ui.geometry.Offset(sin(th).toFloat(), -cos(th).toFloat())
                val p = c + d * (r * 0.74f)
                rotate(i * 90f, p) {
                    drawText(lay, topLeft = androidx.compose.ui.geometry.Offset(p.x - lay.size.width / 2f, p.y - lay.size.height / 2f))
                }
            }
        }
        drawCircle(Color.White.copy(alpha = 0.06f), r * 0.62f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8.dp.toPx()))
        // the phone's heading: a small fixed index at the top
        val top = androidx.compose.ui.geometry.Offset(c.x, c.y - r - 4.dp.toPx())
        val tri = androidx.compose.ui.graphics.Path().apply { moveTo(top.x, top.y + 9.dp.toPx()); lineTo(top.x - 7.dp.toPx(), top.y - 3.dp.toPx()); lineTo(top.x + 7.dp.toPx(), top.y - 3.dp.toPx()); close() }
        drawPath(tri, Color.White.copy(alpha = 0.9f))
        // the needle to the Qibla (red), its marker on the rim
        val th = Math.toRadians(needle.toDouble()); val d = androidx.compose.ui.geometry.Offset(sin(th).toFloat(), -cos(th).toFloat())
        val hubR = r * 0.22f
        val p0 = c + d * (hubR + 4.dp.toPx()); val p1 = c + d * (r * 0.80f)
        drawLine(AsmaUi.red.copy(alpha = 0.22f + 0.25f * glow), p0, p1, strokeWidth = (7f + 5f * glow).dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(AsmaUi.red, p0, p1, strokeWidth = 2.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val tip = c + d * (r * 0.80f)
        val n = androidx.compose.ui.geometry.Offset(-d.y, d.x)
        val head = androidx.compose.ui.graphics.Path().apply { moveTo((tip + d * 14.dp.toPx()).x, (tip + d * 14.dp.toPx()).y); lineTo((tip + n * 7.dp.toPx()).x, (tip + n * 7.dp.toPx()).y); lineTo((tip - n * 7.dp.toPx()).x, (tip - n * 7.dp.toPx()).y); close() }
        drawPath(head, AsmaUi.redHi)
        val pm = c + d * (r * 0.912f)
        drawCircle(AsmaUi.red.copy(alpha = 0.25f + 0.3f * glow), (7.5f + 4f * glow).dp.toPx(), pm)
        drawCircle(AsmaUi.redHi, 5.5.dp.toPx(), pm, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8.dp.toPx()))
        // hub + sun mark
        if (glow > 0f) drawCircle(AsmaUi.red.copy(alpha = 0.35f * glow), hubR * (1f + 0.25f * glow), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF17171A), Color(0xFF0C0C0E)), c, hubR), hubR, c)
        drawCircle(Color.White.copy(alpha = 0.13f), hubR, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        drawIntoCanvas { CardShare.sunMark(it.nativeCanvas, c.x, c.y, hubR * 1.0f) }
    }
}
