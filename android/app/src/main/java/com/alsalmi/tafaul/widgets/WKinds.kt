package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.compose.ui.graphics.toArgb

/*
 * W5 · Widgets — every widget kind, drawn for a given size (dp). Ports of the iOS widget views
 * (TafaulWidget / PrayerWidgets / CustomWidget / OccasionWidget / DhikrDay321 / LockWidgets / LockWidgets310).
 * iOS Lock Screen families (rectangular / circular) map to the Android 4×1 strip and 1×1 tile sizes.
 */

enum class WKind(val id: String, val route: String) {
    mixed("TafaulMixed", "home"), adhkar("TafaulAdhkar", "home"), poetry("TafaulMotivation", "poems"),
    prayer("TafaulNextPrayer", "prayer"), combo("TafaulPhrasePrayer", "home"), hijri("TafaulHijri", "adhkar"),
    occasion("TafaulOccasion", "occasions"), custom("TafaulCustom", "home"), moon("TafaulMoon", "home"),
    quit("TafaulQuit", "quit"), dhikrDay("TafaulDhikrDay", "adhkar"), shortDhikr("TafaulLockDhikr", "adhkar"),
    commit("TafaulCommit", "progress"),
    nextPrev("TafaulNextPrev", "prayer"),          // v4.7 «القادم والماضي»
    asmaDay("TafaulAsmaDay", "asma");              // v4.9.9 «اسم اليوم»

    val title: String get() = when (this) {
        mixed -> L("تفاؤل · منوّع"); adhkar -> L("أذكار"); poetry -> L("أبيات شعر"); prayer -> L("الصلاة القادمة")
        combo -> L("عبارة + الصلاة القادمة"); hijri -> L("التاريخ الهجري"); occasion -> L("المناسبات"); custom -> L("تصميمي")
        moon -> L("حالة القمر"); quit -> L("عداد الإقلاع"); dhikrDay -> L("ذكر اليوم"); shortDhikr -> WStr.t("ذكر قصير"); commit -> L("مؤشر الالتزام")
        nextPrev -> L("القادم والماضي")
        asmaDay -> AsmaData.get().ui("day_title", AsmaData.lang()).ifBlank { "اسم اليوم" }
    }
}

/** Size class of a placed widget (Android cells ≈ 70–80 dp each). */
enum class WSize { tiny, strip, small, medium, large;
    companion object {
        fun of(w: Float, h: Float): WSize = when {
            minOf(w, h) < 95f -> if (w >= 200f) strip else tiny
            h < 115f && w >= 200f -> strip
            w < 250f -> small
            h < 250f -> medium
            else -> large
        }
    }
}

/** A live countdown the Glance layer overlays as a Chronometer (bitmaps can't tick). Position in dp from the top. */
data class WChrono(val top: Float, val height: Float, val target: Long, val sizeDp: Float, val color: Int, val align: WAlign, val pad: Float,
                   /** v4.5: count UP from a past [target] (time since the previous prayer), with this label before the time. */
                   val countUp: Boolean = false, val prefix: String? = null,
                   /** v4.7: bold digits (own layouts); [padEnd] ≥ 0 = a different padding on the end side (two-column widgets). An empty [prefix] = the time alone. */
                   val bold: Boolean = false, val padEnd: Float = -1f)

class WOut(val bitmap: Bitmap, val chrono: WChrono? = null, val route: String = "home", val routeArg: String? = null, val chrono2: WChrono? = null,
           /** v4.7: a third live timer (the iqama countdown on «القادم والماضي»). */ val chrono3: WChrono? = null)

object WKinds {
    /** Tests / designer preview: draw the countdown as static text instead of leaving room for the Chronometer. */
    @Volatile var staticCountdown = false

    /** Appearance: pref "appearance" (default dark); auto → the system's night mode. */
    fun isDark(ctx: android.content.Context = App.ctx): Boolean = when (Prefs.str("appearance")) {
        "light" -> false
        "auto" -> (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        else -> true
    }

    private fun col(c: androidx.compose.ui.graphics.Color) = c.toArgb()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** Colours for a palette-backed widget. */
    class Look(val bg: IntArray, val ink: Int, val dim: Int, val accent: Int, val dark: Boolean)
    fun look(dark: Boolean, cat: Category = Category.adhkar, palette: Palette = ThemeStore.userPalette): Look {
        val bg = palette.colors(dark, cat).map { col(it) }.toIntArray()
        val ink = if (dark) WHITE else col(Palette.fg(false))
        return Look(bg, ink, WArt.withAlpha(ink, if (dark) 0.82f else 0.70f), col(palette.ownAccent(dark)), dark)
    }
    private fun fixedLook(dark: Boolean, darkBg: IntArray, lightBg: IntArray, lightInk: Int, accentDark: Int, accentLight: Int): Look {
        val ink = if (dark) WHITE else lightInk
        return Look(if (dark) darkBg else lightBg, ink, WArt.withAlpha(ink, if (dark) 0.82f else 0.72f), if (dark) accentDark else accentLight, dark)
    }

    fun maxLength(s: WSize) = when (s) { WSize.tiny -> 26; WSize.strip -> 66; WSize.small -> 72; else -> 110 }

    /** The phrase font: the app's choice (pref "font") when set, else the widget's own default (iOS fallback). */
    fun phraseFont(fallback: AppFont): AppFont = if (Prefs.has("font")) AppFont.current else fallback

    fun draw(kind: WKind, wDp: Float, hDp: Float, d: Float, now: Long = System.currentTimeMillis(), dark: Boolean = isDark(), wid: Int = 0): WOut = runCatching {
        val s = WSize.of(wDp, hDp)
        when (kind) {
            WKind.mixed -> phrase(Category.entries.toSet(), AppFont.system, wDp, hDp, d, s, now, dark, 1)
            WKind.adhkar -> phrase(setOf(Category.adhkar), AppFont.amiri, wDp, hDp, d, s, now, dark, 2)
            WKind.poetry -> phrase(Category.poetry.toSet(), AppFont.amiri, wDp, hDp, d, s, now, dark, 3)
            WKind.prayer -> prayer(wDp, hDp, d, s, now, dark)
            WKind.combo -> combo(wDp, hDp, d, s, now, dark)
            WKind.hijri -> hijri(wDp, hDp, d, s, now, dark)
            WKind.occasion -> occasion(wDp, hDp, d, s, now, dark)
            WKind.custom -> custom(WDesign.current, wDp, hDp, d, s, now)
            WKind.moon -> moon(wDp, hDp, d, s, now, dark)
            WKind.quit -> quit(wDp, hDp, d, s, now, dark)
            WKind.dhikrDay -> dhikr(true, wDp, hDp, d, s, now, dark)
            WKind.shortDhikr -> dhikr(false, wDp, hDp, d, s, now, dark)
            WKind.commit -> commit(wDp, hDp, d, s, dark)
            WKind.nextPrev -> nextPrev(wDp, hDp, d, s, now, dark, wid)
            WKind.asmaDay -> asmaDay(wDp, hDp, d, s, now, dark)
        }.let { if (it.route == "home" && kind.route != "home") WOut(it.bitmap, it.chrono, kind.route, it.routeArg) else it }
    }.getOrElse { e ->
        android.util.Log.w("TafaulWidget", "draw ${kind.id} failed", e)
        val lk = look(dark)
        WOut(WArt.render(wDp, hDp, d, lk.bg, listOf(WItem.T(WArt.ui(L("افتح تفاؤل"), lk.dark), 15f, WArt.uiFont(), lk.ink, WAlign.CENTER))))
    }

    private fun T(text: (Float) -> CharSequence, size: Float, color: Int, tf: Typeface = WArt.uiFont(), align: WAlign = WAlign.START,
                  maxLines: Int = Int.MAX_VALUE, shrink: Boolean = false, minDp: Float = 8f, lineMult: Float = 1f, keepLines: Boolean = false) =
        WItem.T(text, size, tf, color, align, maxLines, shrink, minDp, lineMult, keepLines)

    private fun time(t: Long): String = Fmt.time(java.util.Date(t))

    /** «بعد ٢ س ١٤ دقيقة» — used where a live Chronometer can't be shown (previews, tests). */
    fun countdownText(target: Long, now: Long): String {
        val mins = ((target - now) / 60000L).coerceAtLeast(0)
        val h = mins / 60; val m = mins % 60
        return if (h > 0) L("بعد") + " " + L("{0} س", Lang.num(h)) + " " + Lang.num(m) + " " + L("دقيقة") else L("بعد") + " " + Lang.num(m) + " " + L("دقيقة")
    }

    /** A countdown line: a Box the Glance layer fills with a Chronometer (or static text in previews). */
    private fun countdown(target: Long, now: Long, sizeDp: Float, color: Int, align: WAlign, dark: Boolean, slot: (RectF) -> Unit): WItem =
        WItem.Box(sizeDp * 1.35f) { c, r ->
            slot(r)
            if (staticCountdown) {
                val t = T(WArt.ui(countdownText(target, now), dark), sizeDp, color, align = align, maxLines = 1)
                val l = WArt.layout(t, sizeDp * (r.height() / (sizeDp * 1.35f)), r.width().toInt(), 1)
                c.save(); c.translate(r.left, r.top + (r.height() - l.height) / 2); l.draw(c); c.restore()
            }
        }

    // MARK: phrase widgets (منوّع / أذكار / أبيات شعر) — TafaulWidget.swift

    private fun phrase(cats: Set<Category>, fallback: AppFont, w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean, salt: Int): WOut {
        val p = WRotation.current(cats, maxLength(s), now, salt) ?: Phrases.all.first()
        val lk = look(dark, p.category)
        val font = phraseFont(fallback)
        val out = when (s) {
            WSize.tiny -> WArt.render(w, h, d, lk.bg, emptyList(), pad = 6f) { c, dd ->
                val sz = minOf(w, h) * dd * 0.46f
                Ico.draw(c, Sf.name(p.category.symbol), lk.ink, (w * dd - sz) / 2, (h * dd - sz) / 2, sz)
            }
            WSize.strip -> {
                val showSrc = p.kind != Kind.phrase && p.source != null && p.plainLength <= 44
                WArt.render(w, h, d, lk.bg, listOfNotNull(
                    T(WArt.raw(p.text), 16f * font.scale, lk.ink, font.typeface(true), WAlign.CENTER, if (showSrc) 2 else 3, shrink = true, minDp = 9f, keepLines = p.kind == Kind.verse),
                    if (showSrc) T(WArt.raw(p.source!!), 10f, lk.dim, align = WAlign.CENTER, maxLines = 1) else null,
                ), pad = 10f)
            }
            else -> {
                val base = when (s) { WSize.small -> 17f; WSize.medium -> 20f; else -> 27f }
                WArt.render(w, h, d, lk.bg, listOfNotNull(
                    WItem.Row(T(WArt.label(p.category.symbol, lk.dim, p.category.title, dark), 11f, lk.dim, maxLines = 1),
                        T(WArt.raw(WSrc.hijri(now, false)), 11f, lk.dim, maxLines = 1)),
                    WItem.Flex(),
                    p.prefix?.let { T(WArt.raw(it), 10f, lk.dim, maxLines = 1) },
                    p.prefix?.let { WItem.Gap(2f) },
                    T(if (p.kind == Kind.phrase) WArt.ui(p.text, dark) else WArt.raw(p.text), base * font.scale, lk.ink, font.typeface(true), lineMult = 1.1f, shrink = true, minDp = 11f, keepLines = p.kind == Kind.verse),
                    WItem.Flex(),
                    if (p.kind != Kind.phrase && p.source != null) T(WArt.raw(p.sourceLine), 10f, lk.dim, maxLines = 1) else null,
                ))
            }
        }
        return WOut(out, route = "home", routeArg = "phrase=${p.id}")
    }

    // MARK: next prayer — PrayerWidgets.swift (+ LockPrayerView for the strip)

    /** v4.5: «مضى على العصر ٠:٤٢» drawn statically (previews/tests); live it is a count-up Chronometer. */
    fun sinceText(p: PrayerTime, now: Long): String = L("مضى على {0}", p.name) + " " + PrayerCounter.hoursMinutesSeconds(now - p.time)

    /** A count-up line (time since the previous prayer): a Box the Glance layer fills with a Chronometer (or static text). */
    private fun sinceLine(p: PrayerTime, now: Long, sizeDp: Float, color: Int, align: WAlign, dark: Boolean, slot: (RectF) -> Unit): WItem =
        WItem.Box(sizeDp * 1.35f) { c, r ->
            slot(r)
            if (staticCountdown) {
                val t = T(WArt.ui(sinceText(p, now), dark), sizeDp, color, align = align, maxLines = 1)
                val l = WArt.layout(t, sizeDp * (r.height() / (sizeDp * 1.35f)), r.width().toInt(), 1)
                c.save(); c.translate(r.left, r.top + (r.height() - l.height) / 2); l.draw(c); c.restore()
            }
        }

    private fun prayer(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = look(dark, Category.hikma)
        val n = WSrc.next(now) ?: return noData(w, h, d, lk, "prayer")
        // v4.5: adhan → iqama countdown; after the iqama → next prayer + time since the previous one (count-up)
        val phase = WSrc.phase(now)
        val iq = phase as? PrayerPhase.Iqama
        val prev = (phase as? PrayerPhase.Next)?.previous
        val target = iq?.iqama ?: n.time
        var chrono: WChrono? = null
        var chrono2: WChrono? = null
        val pad = if (s == WSize.tiny) 6f else 14f
        fun slot(size: Float, color: Int, align: WAlign) = { r: RectF -> chrono = WChrono(r.top / d, r.height() / d, target, size, color, align, pad) }
        fun slot2(p: PrayerTime, size: Float, color: Int, align: WAlign) = { r: RectF -> chrono2 = WChrono(r.top / d, r.height() / d, p.time, size, color, align, pad, countUp = true, prefix = L("مضى على {0}", p.name)) }
        val title = if (iq != null) L("إقامة {0}", iq.prayer.name) else n.name
        val titleTime = time(target)
        val bmp = when (s) {
            WSize.tiny -> WArt.render(w, h, d, lk.bg, listOf(
                T(WArt.raw(if (iq != null) L("الإقامة") else n.name), 12f, lk.ink, align = WAlign.CENTER, maxLines = 1, shrink = true),
                T(WArt.raw(titleTime), 15f, lk.ink, align = WAlign.CENTER, maxLines = 1, shrink = true),
            ), pad = pad)
            WSize.strip -> {
                val a = WSrc.after(n)
                WArt.render(w, h, d, lk.bg, listOfNotNull(
                    WItem.Row(T(WArt.label(icon(iq?.prayer?.key ?: n.key), lk.accent, title, dark), 16f, lk.ink, maxLines = 1), T(WArt.raw(titleTime), 16f, lk.ink, maxLines = 1)),
                    countdown(target, now, 12f, lk.dim, WAlign.START, dark, slot(12f, lk.dim, WAlign.START)),
                    if (iq == null && prev != null) sinceLine(prev, now, 11f, lk.dim, WAlign.START, dark, slot2(prev, 11f, lk.dim, WAlign.START))
                    else T(WArt.raw(WSrc.hijri(now, false) + (WSrc.place().takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "") +
                        (a?.let { " · " + it.name + " " + time(it.time) } ?: "")), 11f, lk.dim, maxLines = 1),
                ), pad = 12f)
            }
            else -> {
                val big = s == WSize.large
                val today = WSrc.five(now)
                val five = if (today.none { it.time > now }) WSrc.five(now + 86400_000L) else today
                val showRows = h >= 150f
                val hlKey = iq?.prayer?.key ?: n.key
                val hlTime = iq?.prayer?.time ?: n.time
                WArt.render(w, h, d, lk.bg, buildList {
                    add(WItem.Row(T(WArt.raw(WSrc.hijri(now, false)), 11f, lk.dim, maxLines = 1), T(WArt.raw(WSrc.place()), 10f, lk.dim, maxLines = 1)))
                    add(WItem.Gap(2f))
                    add(T(WArt.raw(title + "  " + titleTime), if (big) 26f else 20f, if (iq != null) lk.accent else lk.ink, maxLines = 1, shrink = true, minDp = 12f))
                    add(countdown(target, now, if (big) 15f else 13f, lk.dim, WAlign.START, dark, slot(if (big) 15f else 13f, lk.dim, WAlign.START)))
                    if (iq == null && prev != null) add(sinceLine(prev, now, if (big) 13f else 11f, lk.dim, WAlign.START, dark, slot2(prev, if (big) 13f else 11f, lk.dim, WAlign.START)))
                    add(WItem.Flex())
                    if (showRows) for (p in five) {
                        val isNext = p.key == hlKey && kotlin.math.abs(p.time - hlTime) < 3600_000L
                        add(WItem.Row(
                            T(WArt.raw(p.name), if (big) 15f else 11.5f, if (isNext) lk.accent else lk.dim, if (isNext) WArt.uiFont(true) else WArt.uiFont(false), maxLines = 1),
                            T(WArt.raw(time(p.time)), if (big) 15f else 11.5f, if (isNext) lk.accent else lk.dim, if (isNext) WArt.uiFont(true) else WArt.uiFont(false), maxLines = 1)))
                        if (big) add(WItem.Gap(5f)) else add(WItem.Gap(1.5f))
                    }
                })
            }
        }
        return WOut(bmp, if (staticCountdown) null else chrono, "prayer", chrono2 = if (staticCountdown) null else chrono2)
    }

    // MARK: v4.7 «القادم والماضي» (Next & Previous) — his reference widget + the 9:42 PM family (Oct 24, 2026)
    // Small = the reference (city + icon, NEXT prayer + time + live countdown, PREVIOUS prayer + live count-up).
    // Medium = previous | next side by side + a progress bar between them. Large = dates, next block, previous row, bar, 6 times.
    // Themes «غروب» «فجر» «صحراء» «ليل» «نعناع» «حسب ثيم التطبيق»; options: seconds, previous row, iqama countdown (per placed widget,
    // chosen in NPConfigActivity). The countdown turns the theme's alert colour in the last 10 minutes before the adhan.

    class NPTheme(val id: String, val bg: IntArray, val ink: Int, val dim: Int, val alert: Int, val track: Int, val fill: Int, val nightGlow: Boolean = false) {
        val title: String get() = when (id) {
            "dawn" -> L("فجر"); "desert" -> L("صحراء"); "night" -> L("ليل"); "mint" -> L("نعناع"); "app" -> L("حسب ثيم التطبيق"); else -> L("غروب")
        }
    }
    data class NPOpt(val theme: String = "sunset", val seconds: Boolean = true, val prev: Boolean = true, val iqama: Boolean = true) {
        fun encode() = "$theme|${if (seconds) 1 else 0}|${if (prev) 1 else 0}|${if (iqama) 1 else 0}"
        companion object {
            fun decode(s: String?): NPOpt {
                val p = s?.split("|") ?: return NPOpt()
                return NPOpt(p.getOrNull(0)?.takeIf { it in NP_IDS } ?: "sunset", p.getOrNull(1) != "0", p.getOrNull(2) != "0", p.getOrNull(3) != "0")
            }
            fun of(wid: Int): NPOpt = decode(Prefs.str("np.w.$wid"))
            fun save(wid: Int, o: NPOpt) = Prefs.setStr("np.w.$wid", o.encode())
        }
    }
    val NP_IDS = listOf("sunset", "dawn", "desert", "night", "mint", "app")

    private fun a(c: Int, f: Float) = WArt.withAlpha(c, f)
    fun npTheme(id: String, dark: Boolean = isDark()): NPTheme = when (id) {
        "dawn" -> NPTheme(id, intArrayOf(0xFF0E2340.toInt(), 0xFF12506A.toInt(), 0xFF1C8C8C.toInt()), WHITE, a(WHITE, 0.82f), 0xFFFFC46B.toInt(), a(WHITE, 0.22f), 0xFF8FE3D6.toInt())
        "desert" -> { val ink = 0xFF3A2810.toInt()
            NPTheme(id, intArrayOf(0xFFF7E9CC.toInt(), 0xFFEBD09B.toInt(), 0xFFD6A452.toInt()), ink, a(ink, 0.72f), 0xFFB3401A.toInt(), a(ink, 0.14f), 0xFFA8701E.toInt()) }
        "night" -> NPTheme(id, intArrayOf(0xFF07070D.toInt(), 0xFF11111D.toInt(), 0xFF1A1730.toInt()), WHITE, a(WHITE, 0.78f), 0xFFF5C66B.toInt(), a(WHITE, 0.16f), 0xFFB9A8FF.toInt(), nightGlow = true)
        "mint" -> { val ink = 0xFF0F3B2E.toInt()
            NPTheme(id, intArrayOf(0xFFBEEEDB.toInt(), 0xFFE3F7EF.toInt(), 0xFFFFFFFF.toInt()), ink, a(ink, 0.70f), 0xFFD1495B.toInt(), a(ink, 0.12f), 0xFF1F9E78.toInt()) }
        "app" -> { val lk = look(dark, Category.hikma)
            NPTheme(id, lk.bg, lk.ink, lk.dim, lk.accent, a(lk.ink, 0.20f), lk.accent) }
        else -> NPTheme("sunset", intArrayOf(0xFFCC5C87.toInt(), 0xFF854F82.toInt(), 0xFF403878.toInt()), WHITE, a(WHITE, 0.86f), 0xFFFFD27A.toInt(), a(WHITE, 0.22f), 0xFFFFC2D6.toInt())
    }

    /** Just an icon, as a text the layout engine can place (Row end, etc.). */
    private fun iconOnly(icon: String, color: Int): (Float) -> CharSequence = { px ->
        val sb = SpannableStringBuilder()
        val ip = (px * 1.15f).toInt().coerceAtLeast(8)
        val dr = android.graphics.drawable.BitmapDrawable(App.ctx.resources, Ico.bitmap(Sf.name(icon), color, ip)).apply { setBounds(0, 0, ip, ip) }
        sb.append("\uFFFC")
        sb.setSpan(android.text.style.ImageSpan(dr, if (android.os.Build.VERSION.SDK_INT >= 29) android.text.style.ImageSpan.ALIGN_CENTER else android.text.style.ImageSpan.ALIGN_BASELINE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb
    }

    /** One line of text inside [r] (vertically centred), scaled to the box. */
    private fun drawAt(c: Canvas, r: RectF, t: WItem.T) {
        val l = WArt.layout(t, t.sizeDp * (r.height() / (t.sizeDp * 1.4f)), r.width().toInt(), 1)
        c.save(); c.translate(r.left, r.top + (r.height() - l.height) / 2); l.draw(c); c.restore()
    }

    /** A rounded progress bar from the previous prayer (start side) to the next (end side). */
    private fun npBar(c: Canvas, r: RectF, p: Float, th: NPTheme, d: Float) {
        val bar = RectF(r.left, r.centerY() - 3f * d, r.right, r.centerY() + 3f * d)
        WArt.bar(c, bar, p, th.fill, th.track)
        val fx = if (WArt.rtl) bar.right - bar.width() * p.coerceIn(0f, 1f) else bar.left + bar.width() * p.coerceIn(0f, 1f)
        val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = th.ink }
        c.drawCircle(fx.coerceIn(bar.left + 4.5f * d, bar.right - 4.5f * d), bar.centerY(), 4.5f * d, dot)
    }

    private fun gregorian(now: Long): String = runCatching {
        val f = java.text.SimpleDateFormat(if (Lang.rtl) "EEEE، d MMMM" else "EEEE, d MMMM", Lang.numberLocale())
        f.calendar = java.util.GregorianCalendar(java.util.TimeZone.getDefault(), Lang.numberLocale())
        f.format(java.util.Date(now))
    }.getOrDefault("")

    fun nextPrev(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean, wid: Int = 0, optIn: NPOpt? = null, preview: Boolean = false): WOut {
        val o = optIn ?: NPOpt.of(wid)
        val th = npTheme(o.theme, dark)
        val ink = th.ink; val dim = th.dim
        val bold = WArt.uiFont(true); val reg = WArt.uiFont(false)
        val lk = Look(th.bg, ink, dim, th.alert, th.ink == WHITE)
        val n = WSrc.next(now) ?: return noData(w, h, d, lk, "prayer")
        val prev = runCatching { PrayerCounter.previous(now) { WSrc.day(it) } }.getOrNull()
        val iq = if (o.iqama) WSrc.phase(now) as? PrayerPhase.Iqama else null
        val hot = n.time - now <= 10 * 60_000L                         // last 10 minutes → alert colour
        val cdColor = if (hot) th.alert else ink
        val progress = prev?.let { ((now - it.time).toFloat() / (n.time - it.time).coerceAtLeast(1L)).coerceIn(0f, 1f) } ?: 0f
        val live = !preview && !staticCountdown && o.seconds
        var chrono: WChrono? = null; var chrono2: WChrono? = null; var chrono3: WChrono? = null
        val pad = when (s) { WSize.tiny -> 6f; WSize.strip -> 12f; WSize.large -> 16f; else -> 14f }
        fun cd(ms: Long) = if (o.seconds) PrayerCounter.hoursMinutesSeconds(ms) else PrayerCounter.hoursMinutes(ms)
        /** A live timer slot: static text when not live (previews, seconds off), else a Chronometer overlay. */
        fun timer(c: Canvas, r: RectF, target: Long, up: Boolean, size: Float, color: Int, align: WAlign, padStart: Float, padEnd: Float, which: Int) {
            if (live) {
                val ch = WChrono(r.top / d, r.height() / d, target, size, color, align, padStart, countUp = up, prefix = "", bold = true, padEnd = padEnd)
                when (which) { 1 -> chrono = ch; 2 -> chrono2 = ch; else -> chrono3 = ch }
            } else drawAt(c, r, T(WArt.raw(cd(if (up) now - target else target - now)), size, color, bold, align, maxLines = 1))
        }
        fun iqLabel(i: PrayerPhase.Iqama) = L("إقامة {0}", i.prayer.name) + " " + L("بعد")
        val bmp: Bitmap = when (s) {
            WSize.tiny -> WArt.render(w, h, d, th.bg, listOf(
                T(WArt.raw(n.name), 13f, ink, bold, align = WAlign.CENTER, maxLines = 1, shrink = true),
                T(WArt.raw(time(n.time)), 15f, ink, align = WAlign.CENTER, maxLines = 1, shrink = true),
            ), pad = pad, glow = !th.nightGlow) { c, dd -> if (th.nightGlow) nightGlow(c, w * dd, h * dd, dd) }
            WSize.strip -> WArt.render(w, h, d, th.bg, listOfNotNull(
                WItem.Box(16f * 1.4f) { c, r ->
                    drawAt(c, r, T(WArt.label(icon(n.key), ink, n.name + "  " + time(n.time), lk.dark), 15f, ink, bold, maxLines = 1))
                    timer(c, r, n.time, false, 16f, cdColor, WAlign.END, pad, pad, 1)
                },
                WItem.Gap(4f),
                if (o.prev && prev != null) WItem.Box(12.5f * 1.4f) { c, r ->
                    drawAt(c, r, T(WArt.raw(prev.name), 12.5f, dim, bold, maxLines = 1))
                    timer(c, r, prev.time, true, 12.5f, ink, WAlign.END, pad, pad, 2)
                } else WItem.Box(10f) { c, r -> npBar(c, r, progress, th, d) },
            ), pad = pad, glow = !th.nightGlow) { c, dd -> if (th.nightGlow) nightGlow(c, w * dd, h * dd, dd) }
            WSize.small -> {
                val big = !o.prev
                WArt.render(w, h, d, th.bg, buildList {
                    if (iq != null) add(WItem.Box(12.5f * 1.4f) { c, r ->
                        drawAt(c, r, T(WArt.raw(iqLabel(iq)), 12f, th.alert, bold, maxLines = 1))
                        timer(c, r, iq.iqama, false, 12.5f, th.alert, WAlign.END, pad, pad, 3)
                    })
                    else add(WItem.Row(T(WArt.raw(WSrc.place()), 12.5f, dim, maxLines = 1), T(iconOnly(icon(n.key), ink), 16f, ink, maxLines = 1)))
                    add(WItem.Flex())
                    add(T(WArt.raw(n.name), if (big) 26f else 22f, ink, bold, maxLines = 1, shrink = true, minDp = 14f))
                    add(T(WArt.raw(time(n.time)), 13.5f, dim, reg, maxLines = 1))
                    val sc = if (big) 26f else 22f
                    add(WItem.Box(sc * 1.3f) { c, r -> timer(c, r, n.time, false, sc, cdColor, WAlign.START, pad, pad, 1) })
                    add(WItem.Flex())
                    if (o.prev && prev != null) add(WItem.Box(13f * 1.45f) { c, r ->
                        drawAt(c, r, T(WArt.raw(prev.name), 13f, dim, bold, maxLines = 1))
                        timer(c, r, prev.time, true, 13f, ink, WAlign.END, pad, pad, 2)
                    }) else add(WItem.Box(10f) { c, r -> npBar(c, r, progress, th, d) })
                }, pad = pad, glow = !th.nightGlow) { c, dd -> if (th.nightGlow) nightGlow(c, w * dd, h * dd, dd) }
            }
            WSize.medium -> WArt.render(w, h, d, th.bg, emptyList(), pad = pad, glow = !th.nightGlow) { c, dd ->
                if (th.nightGlow) nightGlow(c, w * dd, h * dd, dd)
                val box = RectF(pad * dd, pad * dd, w * dd - pad * dd, h * dd - pad * dd)
                val rtl = WArt.rtl
                val half = (box.width() - 16f * dd) / 2
                val startCol = if (rtl) RectF(box.right - half, box.top, box.right, box.bottom) else RectF(box.left, box.top, box.left + half, box.bottom)
                val endCol = if (rtl) RectF(box.left, box.top, box.left + half, box.bottom) else RectF(box.right - half, box.top, box.right, box.bottom)
                // header: city · Hijri  |  iqama countdown when active
                val headH = 12f * 1.4f * dd
                val head = RectF(box.left, box.top, box.right, box.top + headH)
                if (iq != null) {
                    drawAt(c, head, T(WArt.raw(iqLabel(iq)), 12f, th.alert, bold, maxLines = 1))
                    timer(c, head, iq.iqama, false, 12.5f, th.alert, WAlign.END, pad, pad, 3)
                } else {
                    drawAt(c, head, T(WArt.raw(WSrc.place()), 12f, dim, bold, maxLines = 1))
                    drawAt(c, head, T(WArt.raw(WSrc.hijri(now, false)), 11.5f, dim, reg, WAlign.END, maxLines = 1))
                }
                val barH = 22f * dd
                val bodyTop = head.bottom + 6f * dd; val bodyBottom = box.bottom - barH
                // a column: label, name + icon, time, timer
                fun column(col: RectF, label: String, p: PrayerTime?, isNext: Boolean) {
                    var y = bodyTop
                    fun line(hDp: Float, f: (RectF) -> Unit) { val r = RectF(col.left, y, col.right, y + hDp * dd); f(r); y += hDp * dd }
                    line(11f * 1.4f) { drawAt(c, it, T(WArt.raw(label), 11f, dim, reg, maxLines = 1)) }
                    if (p == null) return
                    line(20f * 1.35f) { drawAt(c, it, T(WArt.label(icon(p.key), if (isNext) ink else dim, p.name, lk.dark), 19f, ink, bold, maxLines = 1)) }
                    line(12.5f * 1.4f) { drawAt(c, it, T(WArt.raw(time(p.time)), 12.5f, dim, reg, maxLines = 1)) }
                    val ps = if (rtl) (w * dd - col.right) / dd else col.left / dd
                    val pe = if (rtl) col.left / dd else (w * dd - col.right) / dd
                    val sz = if (isNext) 20f else 16f
                    if (isNext || o.prev) line(sz * 1.3f) { timer(c, it, p.time, !isNext, sz, if (isNext) cdColor else ink, WAlign.START, ps, pe, if (isNext) 1 else 2) }
                }
                if (o.prev) column(startCol, L("الماضي"), prev, false) else column(startCol, L("بعدها"), WSrc.after(n), false)
                column(endCol, L("القادم"), n, true)
                val div = android.graphics.Paint().apply { color = a(ink, 0.18f) }
                val dx = box.centerX(); c.drawRect(dx - 0.5f * dd, bodyTop + 4 * dd, dx + 0.5f * dd, bodyBottom - 4 * dd, div)
                npBar(c, RectF(box.left, box.bottom - barH, box.right, box.bottom - barH + 12f * dd), progress, th, dd)
            }
            else -> WArt.render(w, h, d, th.bg, emptyList(), pad = pad, glow = !th.nightGlow) { c, dd ->      // large
                if (th.nightGlow) nightGlow(c, w * dd, h * dd, dd)
                val box = RectF(pad * dd, pad * dd, w * dd - pad * dd, h * dd - pad * dd)
                WArt.drawItems(c, box, dd, buildList {
                    add(WItem.Row(T(WArt.raw(WSrc.hijri(now, true)), 13f, ink, bold, maxLines = 1), T(WArt.raw(WSrc.place()), 12.5f, dim, bold, maxLines = 1)))
                    add(T(WArt.raw(gregorian(now)), 11.5f, dim, reg, maxLines = 1))
                    add(WItem.Gap(6f))
                    add(WItem.Row(T(WArt.label(icon(n.key), ink, n.name, lk.dark), 26f, ink, bold, maxLines = 1), T(WArt.raw(time(n.time)), 16f, dim, reg, maxLines = 1)))
                    add(WItem.Box(26f * 1.3f) { cc, r -> timer(cc, r, n.time, false, 26f, cdColor, WAlign.START, pad, pad, 1) })
                    if (iq != null) add(WItem.Box(13f * 1.45f) { cc, r ->
                        drawAt(cc, r, T(WArt.raw(iqLabel(iq)), 13f, th.alert, bold, maxLines = 1))
                        timer(cc, r, iq.iqama, false, 13f, th.alert, WAlign.END, pad, pad, 3)
                    })
                    if (o.prev && prev != null) add(WItem.Box(13f * 1.45f) { cc, r ->
                        drawAt(cc, r, T(WArt.raw(L("مضى على {0}", prev.name)), 13f, dim, bold, maxLines = 1))
                        timer(cc, r, prev.time, true, 13f, ink, WAlign.END, pad, pad, 2)
                    })
                    add(WItem.Gap(4f))
                    add(WItem.Box(12f) { cc, r -> npBar(cc, r, progress, th, dd) })
                    if (prev != null && iq == null) add(WItem.Row(T(WArt.raw(prev.name + " " + time(prev.time)), 10.5f, dim, reg, maxLines = 1), T(WArt.raw(n.name + " " + time(n.time)), 10.5f, dim, reg, maxLines = 1)))
                    add(WItem.Flex())
                    val today = WSrc.day(now)
                    val six = if (today.none { it.time > now }) WSrc.day(now + 86400_000L) else today
                    for (p in six) {
                        val on = p.key == n.key && kotlin.math.abs(p.time - n.time) < 3600_000L
                        add(WItem.Box(15f * 1.5f) { cc, r ->
                            if (on) cc.drawRoundRect(RectF(r.left - 6 * dd, r.top, r.right + 6 * dd, r.bottom), 9 * dd, 9 * dd, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = a(ink, 0.16f) })
                            drawAt(cc, r, T(WArt.label(icon(p.key), if (on) ink else dim, p.name, lk.dark), 14f, if (on) ink else dim, if (on) bold else reg, maxLines = 1))
                            drawAt(cc, r, T(WArt.raw(time(p.time)), 14f, if (on) ink else dim, if (on) bold else reg, WAlign.END, maxLines = 1))
                        })
                    }
                })
            }
        }
        return WOut(bmp, chrono, "prayer", chrono2 = chrono2, chrono3 = chrono3)
    }

    private fun nightGlow(c: Canvas, w: Float, h: Float, d: Float) {
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val cx = if (WArt.rtl) w * 0.85f else w * 0.15f
        p.shader = android.graphics.RadialGradient(cx, h * 0.08f, maxOf(w, h) * 0.85f, intArrayOf(0x556A55C8, 0x00000000), null, android.graphics.Shader.TileMode.CLAMP)
        c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, w, h), 22f * d, 22f * d, android.graphics.Path.Direction.CW) }); c.drawRect(0f, 0f, w, h, p); c.restore()
    }

    /** The next redraw this widget needs on its own: 10 minutes before the adhan (alert colour). */
    fun npHotAt(now: Long): Long? = WSrc.next(now)?.time?.minus(10 * 60_000L)?.takeIf { it > now }


    fun icon(key: String) = when (key) {
        "fajr" -> "sun-horizon"; "sunrise" -> "sun-horizon"; "dhuhr" -> "sun"; "asr" -> "sun-dim"; "maghrib" -> "sun-horizon"; "isha" -> "moon"; else -> "clock"
    }

    private fun noData(w: Float, h: Float, d: Float, lk: Look, route: String): WOut =
        WOut(WArt.render(w, h, d, lk.bg, listOf(
            T(WArt.label("clock", lk.accent, L("مواقيت الصلاة"), lk.dark), 13f, lk.dim, align = WAlign.CENTER, maxLines = 1, shrink = true),
            WItem.Gap(4f),
            T(WArt.ui(L("افتح تفاؤل"), lk.dark), 15f, lk.ink, align = WAlign.CENTER, maxLines = 2, shrink = true),
        )), route = route)

    // MARK: phrase + next prayer — ComboWidgetView

    private fun combo(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        if (s == WSize.tiny) return prayer(w, h, d, s, now, dark)
        val strip = s == WSize.strip
        val p = WRotation.current(Category.entries.toSet(), if (strip) 40 else 90, now, 77) ?: Phrases.all.first()
        val lk = look(dark, p.category)
        val n = WSrc.next(now)
        val font = phraseFont(AppFont.system)
        val head = n?.let { it.name + " " + time(it.time) }
        val bmp = if (strip) WArt.render(w, h, d, lk.bg, listOfNotNull(
            head?.let { T(WArt.label(icon(n.key), lk.accent, "$it · " + WSrc.hijri(now, false), dark), 12f, lk.dim, maxLines = 1, shrink = true) },
            T(if (p.kind == Kind.phrase) WArt.ui(p.text, dark) else WArt.raw(p.text), 14f * font.scale, lk.ink, font.typeface(true), maxLines = 2, shrink = true, minDp = 9f),
        ), pad = 10f)
        else WArt.render(w, h, d, lk.bg, listOfNotNull(
            if (s == WSize.small) (head?.let { T(WArt.label(icon(n.key), lk.accent, it, dark), 12f, lk.ink, maxLines = 1) } ?: T(WArt.raw(WSrc.hijri(now, false)), 11f, lk.dim, maxLines = 1))
            else WItem.Row(T(WArt.raw(WSrc.hijri(now, false)), 11f, lk.dim, maxLines = 1),
                head?.let { T(WArt.label(icon(n.key), lk.accent, it, dark), 12f, lk.ink, maxLines = 1) } ?: T(WArt.raw(""), 12f, lk.ink)),
            WItem.Flex(),
            T(if (p.kind == Kind.phrase) WArt.ui(p.text, dark) else WArt.raw(p.text), (if (s == WSize.large) 25f else if (s == WSize.small) 17f else 19f) * font.scale, lk.ink, font.typeface(true), lineMult = 1.1f, shrink = true, minDp = 10f, keepLines = p.kind == Kind.verse),
            WItem.Flex(),
            if (p.kind != Kind.phrase && p.source != null) T(WArt.raw(p.sourceLine), 10f, lk.dim, maxLines = 1) else null,
        ))
        return WOut(bmp, route = "home", routeArg = "phrase=${p.id}")
    }

    // MARK: Hijri date — HijriWidgetView (Lock Screen on iOS → home-screen sizes here)

    private fun hijri(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = look(dark, Category.adhkar)
        val greg = runCatching { java.text.SimpleDateFormat("d MMMM y", Lang.numberLocale()).format(java.util.Date(now)) }.getOrDefault("")
        val items = when (s) {
            WSize.tiny -> listOf(
                T(WArt.raw(WHijri.day(now)), 24f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1, shrink = true),
                T(WArt.raw(WHijri.month(now)), 10f, lk.dim, align = WAlign.CENTER, maxLines = 1, shrink = true),
            )
            WSize.strip -> listOf(
                T(WArt.label("moon-stars", lk.accent, WHijri.weekday(now), dark), 13f, lk.dim, maxLines = 1),
                T(WArt.raw(WSrc.hijri(now)), 18f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true),
                T(WArt.raw(greg), 11f, lk.dim, maxLines = 1),
            )
            else -> listOf(
                WItem.Row(T(WArt.label("moon-stars", lk.accent, WHijri.weekday(now), dark), 13f, lk.ink, maxLines = 1),
                    T(WArt.raw(""), 10f, lk.dim, maxLines = 1)),
                WItem.Flex(),
                T(WArt.raw(WHijri.day(now)), if (s == WSize.large) 64f else 46f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true, minDp = 20f),
                T(WArt.raw(WHijri.month(now) + " " + WHijri.string(now).substringAfterLast(' ')), 16f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true),
                WItem.Flex(),
                T(WArt.raw(greg), 11f, lk.dim, maxLines = 1),
            )
        }
        return WOut(WArt.render(w, h, d, lk.bg, items, pad = if (s == WSize.tiny) 6f else 14f), route = "adhkar")
    }

    // MARK: occasions — OccasionWidgetView

    private fun occasion(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = look(dark, Category.amal)
        val n = WSrc.occasions(now).firstOrNull()
        val emoji = n?.let { WSrc.occasionEmoji(it.id) } ?: "🗓️"
        val title = n?.title ?: L("المناسبات")
        val left = n?.days
        val cd = when { n == null -> ""; left == null || left <= 0 -> L("اليوم 🎉"); else -> L("بعد {0} يوم", Lang.num(left)) }
        val items: List<WItem> = when (s) {
            WSize.tiny -> listOf(
                T(WArt.ui(emoji, dark), 12f, lk.ink, align = WAlign.CENTER, maxLines = 1),
                T(WArt.ui(if (left != null && left > 0) Lang.num(left) else "🎉", dark), 20f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1, shrink = true),
                T(WArt.raw(L("يوم")), 9f, lk.dim, align = WAlign.CENTER, maxLines = 1),
            )
            WSize.strip -> listOfNotNull(
                T(WArt.ui("$emoji $title", dark), 15f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true),
                T(WArt.ui(cd, dark), 13f, lk.ink, maxLines = 1),
                n?.dateText?.let { T(WArt.raw(it), 11f, lk.dim, maxLines = 1) },
            )
            else -> listOfNotNull(
                WItem.Box(30f) { c, r -> val sz = r.height(); Ico.draw(c, emojiIcon(emoji), iconColor(emoji, dark), if (WArt.rtl) r.right - sz else r.left, r.top, sz) },
                WItem.Gap(4f),
                T(WArt.raw(title), 16f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true),
                WItem.Flex(),
                if (left != null && left > 0) T({ px ->
                    val sb = SpannableStringBuilder(Lang.num(left)); val st = sb.length
                    sb.append(L(" يوم")); sb.setSpan(RelativeSizeSpan(0.42f), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); sb
                }, 36f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true, minDp = 18f)
                else if (n != null) T(WArt.ui(L("اليوم 🎉"), dark), 24f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true) else null,
                n?.dateText?.let { T(WArt.raw(it), 11f, lk.dim, maxLines = 1, shrink = true) },
                if (s == WSize.large) WItem.Gap(10f) else null,
                if (s == WSize.large) n?.note?.let { T(WArt.ui(it, dark), 12f, lk.dim, maxLines = 4, shrink = true) } else null,
            )
        }
        return WOut(WArt.render(w, h, d, lk.bg, items, pad = if (s == WSize.tiny) 6f else 14f), route = "occasions")
    }

    /** The Phosphor icon core's emoji table gives an emoji (for big standalone glyphs). */
    private fun emojiIcon(e: String): String = (Emoji.segments(e).firstOrNull { it is Emoji.Seg.I } as? Emoji.Seg.I)?.e?.icon ?: "calendar-dots"
    private fun iconColor(e: String, dark: Boolean): Int = ((Emoji.segments(e).firstOrNull { it is Emoji.Seg.I } as? Emoji.Seg.I)?.e?.color ?: "gold").let { col(IcoColors.fg(it, dark)) }

    // MARK: «تصميمي» — CustomWidgetView

    fun custom(dz: WDesign, w: Float, h: Float, d: Float, s: WSize, now: Long, preview: Phrase? = null): WOut {
        val ink = dz.inkColor
        val dim = WArt.withAlpha(ink, 0.78f)
        val inkDark = android.graphics.Color.luminance(ink) > 0.5f   // light ink → dark background → icons in dark style
        val al = when (dz.align) { 0 -> WAlign.RIGHT; 2 -> WAlign.LEFT; else -> WAlign.CENTER }
        val font = dz.appFont
        val small = s == WSize.small || s == WSize.tiny || s == WSize.strip
        var chrono: WChrono? = null
        var route = "home"; var arg: String? = null
        val items: List<WItem> = when (dz.kind) {
            "verse", "dhikr", "mixed" -> {
                val p = preview ?: WRotation.current(WContent.categories(dz.kind), maxLength(s), now, 77) ?: Phrases.all.first()
                arg = "phrase=${p.id}"
                listOfNotNull(
                    if (s != WSize.strip && s != WSize.tiny) p.prefix?.let { T(WArt.raw(it), 10f, dim, align = al, maxLines = 1) } else null,
                    T(if (p.kind == Kind.phrase) WArt.ui(p.text, inkDark) else WArt.raw(p.text), (if (s == WSize.strip) 15f else if (small) 16f else if (s == WSize.large) 23f else 19f) * font.scale,
                        ink, font.typeface(true), al, if (s == WSize.strip) 3 else 8, shrink = true, minDp = 9f, lineMult = 1.15f, keepLines = p.kind == Kind.verse),
                    if (dz.showSource && p.source != null && (s != WSize.strip || p.plainLength <= 40)) WItem.Gap(5f) else null,
                    if (dz.showSource && p.source != null && (s != WSize.strip || p.plainLength <= 40))
                        T(WArt.raw(if (p.kind == Kind.verse) "— " + p.sourceLine else p.sourceLine), if (s == WSize.strip) 10f else 11f, dim, align = al, maxLines = 1) else null,
                )
            }
            "next" -> {
                route = "prayer"
                val n = WSrc.next(now)
                if (n == null) listOf(T(WArt.ui(L("مواقيت الصلاة"), inkDark), 15f, ink, align = al)) else listOfNotNull(
                    T(WArt.raw(L("الصلاة القادمة")), if (s == WSize.strip) 11f else 12f, dim, align = al, maxLines = 1),
                    T(WArt.raw(n.name), (if (s == WSize.strip) 17f else 26f) * font.scale, ink, font.typeface(true), al, 1, shrink = true),
                    T(WArt.raw(time(n.time)), if (s == WSize.strip) 15f else 22f, ink, WArt.uiFont(true), al, 1, shrink = true),
                    if (s != WSize.strip && s != WSize.tiny) countdown(n.time, now, 12f, dim, al, inkDark) { r -> chrono = WChrono(r.top / d, r.height() / d, n.time, 12f, dim, al, 14f) } else null,
                    if (s != WSize.strip && dz.showSource && WSrc.place().isNotEmpty()) T(WArt.raw(WSrc.place()), 10f, WArt.withAlpha(ink, 0.7f), align = al, maxLines = 1) else null,
                )
            }
            "times" -> {
                route = "prayer"
                val n = WSrc.next(now)
                val five = WSrc.five(now)
                if (five.isEmpty()) listOf(T(WArt.ui(L("مواقيت الصلاة"), inkDark), 15f, ink, align = al))
                else if (s == WSize.strip || s == WSize.tiny) listOf(T({ _ ->
                    val sb = SpannableStringBuilder()
                    five.forEachIndexed { i, p ->
                        if (i > 0) sb.append("  ·  ")
                        val st = sb.length; sb.append(p.name + " " + time(p.time))
                        if (n != null && p.key == n.key) sb.setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        else sb.setSpan(android.text.style.ForegroundColorSpan(dim), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    sb
                }, 12f * font.scale, ink, font.typeface(false), al, 3, shrink = true, minDp = 8f, lineMult = 1.15f))
                else buildList {
                    val hdr = 13f * font.scale
                    add(T(WArt.raw(WSrc.hijri(now, false)), hdr, dim, font.typeface(true), al, 1)); add(WItem.Gap(4f))
                    val gap = if (s == WSize.large) 6f else 2f
                    val room = h - 28f - hdr * 1.4f - 4f
                    val fs = minOf(if (small) 13f else if (s == WSize.large) 17f else 15f, room / 5f / 1.45f - gap)
                    for (p in five) {
                        val isNext = n != null && p.key == n.key
                        add(WItem.Row(T(WArt.raw(p.name), fs, if (isNext) ink else dim, font.typeface(true), maxLines = 1),
                            T(WArt.raw(time(p.time)), fs * 0.95f, if (isNext) ink else dim, WArt.uiFont(isNext), maxLines = 1)))
                        add(WItem.Gap(gap))
                    }
                }
            }
            else -> {
                route = "occasions"
                val n = WSrc.occasions(now).firstOrNull()
                if (n == null) listOf(T(WArt.ui(L("المناسبات"), inkDark), 15f, ink, align = al)) else listOfNotNull(
                    T(WArt.ui(WSrc.occasionEmoji(n.id) + " " + n.title, inkDark), (if (s == WSize.strip) 15f else 22f) * font.scale, ink, font.typeface(true), al, 1, shrink = true),
                    T(WArt.ui(if (n.days <= 0) L("اليوم 🎉") else L("بعد {0} يوم", Lang.num(n.days)), inkDark), if (s == WSize.strip) 12f else 15f, ink, WArt.uiFont(true), al, 1),
                    if (s != WSize.strip && dz.showSource) T(WArt.raw(n.dateText), 11f, WArt.withAlpha(ink, 0.75f), align = al, maxLines = 1) else null,
                )
            }
        }
        val bmp = WArt.render(w, h, d, dz.bgColors, items, pad = if (s == WSize.tiny) 8f else 14f, glow = true)
        return WOut(bmp, if (staticCountdown) null else chrono, route, arg)
    }

    // MARK: moon — MoonWidgetView (LockWidgets310.swift)

    private fun moon(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val m = WSrc.moon(now)
        val night = intArrayOf(android.graphics.Color.rgb(18, 23, 51), android.graphics.Color.rgb(3, 5, 18))
        val dawn = intArrayOf(android.graphics.Color.rgb(222, 228, 250), android.graphics.Color.rgb(196, 206, 240))
        val lk = fixedLook(dark, night, dawn, android.graphics.Color.rgb(22, 28, 60), 0xFFFFD27A.toInt(), 0xFF3B4BA8.toInt())
        val full = if (m.daysToFull == 0) L("البدر الليلة") else L("البدر بعد {0} أيام", Lang.num(m.daysToFull))
        val pct = L("الإضاءة {0}٪", Lang.num(m.percent))
        val bmp = when (s) {
            WSize.tiny -> WArt.render(w, h, d, lk.bg, listOf(
                WItem.Box(minOf(w, h) * 0.5f) { c, r -> WArt.moonDisc(c, r.centerX(), r.centerY(), r.height() / 2, m.phase) },
                WItem.Gap(3f),
                T(WArt.raw(Lang.num(m.percent) + Lang.pct), 11f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1),
            ), pad = 6f, glow = false)
            WSize.small -> WArt.render(w, h, d, lk.bg, listOf(
                WItem.Box(minOf(74f, h * 0.48f)) { c, r -> WArt.moonDisc(c, r.centerX(), r.centerY(), r.height() / 2, m.phase) },
                WItem.Gap(8f),
                T(WArt.raw(m.name), 15f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1, shrink = true),
                WItem.Gap(2f),
                T(WArt.raw(pct), 12f, lk.dim, align = WAlign.CENTER, maxLines = 1),
            ), glow = false)
            else -> {
                val disc = when (s) { WSize.strip -> h - 24f; WSize.large -> minOf(w * 0.42f, h - 60f); else -> minOf(104f, h - 30f) }
                val textX = disc + 16f + 14f
                val textItems = listOfNotNull(
                    if (s != WSize.strip) T(WArt.label("moon-stars", lk.accent, L("حالة القمر"), dark), 12f, lk.dim, maxLines = 1) else null,
                    T(WArt.raw(m.name), if (s == WSize.strip) 16f else 21f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true),
                    T(WArt.raw(pct), if (s == WSize.strip) 12f else 14f, lk.dim, maxLines = 1),
                    T(WArt.raw(full), if (s == WSize.strip) 12f else 14f, lk.dim, maxLines = 1, shrink = true),
                    if (s != WSize.strip) T(WArt.raw(L("حساب فلكي تقريبي")), 10f, WArt.withAlpha(lk.ink, 0.55f), maxLines = 1) else null,
                )
                WArt.render(w, h, d, lk.bg, emptyList(), glow = false) { c, dd ->
                    val r = disc / 2 * dd
                    val cx = if (WArt.rtl) (w - 14f) * dd - r else 14f * dd + r
                    WArt.moonDisc(c, cx, h * dd / 2, r, m.phase)
                    val box = if (WArt.rtl) RectF(14f * dd, 12f * dd, (w - textX) * dd, (h - 12f) * dd) else RectF(textX * dd, 12f * dd, (w - 14f) * dd, (h - 12f) * dd)
                    WArt.drawItems(c, box, dd, textItems, 1)
                }
            }
        }
        return WOut(bmp, route = "home", routeArg = "moon")
    }

    // MARK: quit counter — QuitWidgetView

    private fun quit(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = fixedLook(dark, intArrayOf(android.graphics.Color.rgb(41, 140, 120), android.graphics.Color.rgb(18, 77, 77)),
            intArrayOf(android.graphics.Color.rgb(214, 242, 233), android.graphics.Color.rgb(184, 226, 218)), android.graphics.Color.rgb(12, 72, 64),
            0xFFB8F5DC.toInt(), 0xFF138A6E.toInt())
        val items = WSrc.quit()
        val header = { T(WArt.label("leaf", lk.accent, L("الإقلاع"), dark), if (s == WSize.small) 12f else 13f, lk.ink, WArt.uiFont(true), maxLines = 1) }
        val list: List<WItem> = when {
            items == null -> if (s == WSize.tiny) emptyList() else listOf(header(), WItem.Gap(6f),
                T(WArt.ui(L("مقفل 🔒 — افتح التطبيق"), dark), 14f, lk.ink, WArt.uiFont(true), maxLines = 2, shrink = true))
            items.isEmpty() -> if (s == WSize.tiny) emptyList() else listOf(header(), WItem.Gap(6f),
                T(WArt.ui(if (WSrc.quitKnown()) L("لا يوجد عداد — أضفه من التطبيق") else L("افتح تفاؤل مرة ليصل العداد للأداة"), dark), 12f, lk.dim, maxLines = 3, shrink = true))
            else -> {
                val first = items[0]
                fun days(c: QuitApi.Counter) = ((now - c.start) / 86400_000L).toInt().coerceAtLeast(0)
                fun name(c: QuitApi.Counter) = if (c.hiddenName) L("تحدٍّ شخصي") else c.name
                val dd = days(first)
                when (s) {
                    WSize.tiny -> listOf(
                        WItem.Box(minOf(w, h) - 14f) { c, r ->
                            val rad = r.height() / 2 - 4 * d
                            WArt.ring(c, r.centerX(), r.centerY(), rad, 5 * d, dd.toFloat() / maxOf(first.goalDays, 1), lk.accent, WArt.withAlpha(lk.ink, 0.22f))
                            val t = T(WArt.raw(Lang.num(dd)), 16f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1)
                            val l = WArt.layout(t, 16f * d, r.width().toInt(), 1); c.save(); c.translate(r.left, r.centerY() - l.height / 2f); l.draw(c); c.restore()
                        })
                    WSize.strip -> listOf(
                        T(WArt.raw(name(first)), 12f, lk.dim, maxLines = 1),
                        T(WArt.raw(L("{0} يوم", Lang.num(dd))), 20f, lk.ink, WArt.uiFont(true), maxLines = 1),
                        T(WArt.raw(L("الهدف {0} يوم", Lang.num(first.goalDays))), 11f, lk.dim, maxLines = 1),
                    )
                    WSize.small -> listOf(
                        header(), WItem.Flex(),
                        T(WArt.raw(Lang.num(dd)), 44f, lk.ink, WArt.uiFont(true), maxLines = 1, shrink = true, minDp = 22f),
                        T(WArt.raw(L("يوم")), 13f, lk.ink, WArt.uiFont(true), maxLines = 1),
                        T(WArt.raw(name(first)), 12f, lk.dim, maxLines = 1),
                        WItem.Gap(6f),
                        WItem.Box(5f) { c, r -> WArt.bar(c, r, dd.toFloat() / maxOf(first.goalDays, 1), lk.accent, WArt.withAlpha(lk.ink, 0.22f)) },
                    )
                    else -> buildList {
                        add(header()); add(WItem.Gap(8f))
                        for (c in items.take(if (s == WSize.large) 4 else 3)) {
                            add(WItem.Row(T(WArt.raw(name(c)), 14f, lk.ink, WArt.uiFont(false), maxLines = 1), T(WArt.raw(L("{0} يوم", Lang.num(days(c)))), 17f, lk.ink, WArt.uiFont(true), maxLines = 1)))
                            add(WItem.Gap(3f))
                            add(WItem.Box(4f) { cv, r -> WArt.bar(cv, r, days(c).toFloat() / maxOf(c.goalDays, 1), lk.accent, WArt.withAlpha(lk.ink, 0.2f)) })
                            add(WItem.Gap(if (s == WSize.large) 12f else 7f))
                        }
                        add(WItem.Flex())
                    }
                }
            }
        }
        val bmp = if (s == WSize.tiny && (items == null || items.isEmpty())) WArt.render(w, h, d, lk.bg, emptyList(), pad = 6f) { c, dd ->
            val sz = minOf(w, h) * dd * 0.44f
            Ico.draw(c, if (items == null) "lock" else "leaf", lk.ink, (w * dd - sz) / 2, (h * dd - sz) / 2, sz)
        } else WArt.render(w, h, d, lk.bg, list, pad = if (s == WSize.tiny) 6f else 14f, vAlign = 0)
        return WOut(bmp, route = "quit")
    }

    // MARK: «ذكر اليوم» (DhikrDay321) and «ذكر قصير» (LockDhikr): verified adhkar/duas only, exactly as stored

    fun dhikrOfDay(t: Long, maxLen: Int): Phrase? {
        val p = Phrases.all.filter { it.category == Category.adhkar && (it.kind == Kind.dhikr || it.kind == Kind.dua) && !it.disputed && it.plainLength <= maxLen }
        if (p.isEmpty()) return null
        val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
        val n = c.get(java.util.Calendar.YEAR) * 372 + (c.get(java.util.Calendar.MONTH) + 1) * 31 + c.get(java.util.Calendar.DAY_OF_MONTH)
        return p[(n * 11 + 5) % p.size]
    }
    fun shortDhikr(t: Long, maxLen: Int): Phrase? {
        val p = Phrases.all.filter { (it.kind == Kind.dhikr || it.kind == Kind.dua) && !it.disputed && it.plainLength <= maxLen }
        if (p.isEmpty()) return null
        val slot = (t / 900_000L).toInt()
        return p[((slot.toLong() * 7 + 3) % p.size).toInt()]
    }

    private fun dhikr(ofDay: Boolean, w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = look(dark, Category.adhkar)
        val maxLen = when (s) { WSize.tiny -> 28; WSize.strip, WSize.small -> if (ofDay) 70 else 60; else -> if (ofDay) 110 else 60 }
        val p = (if (ofDay) dhikrOfDay(now, maxLen) else shortDhikr(now, maxLen)) ?: return WOut(WArt.render(w, h, d, lk.bg,
            listOf(T(WArt.ui(L("افتح تفاؤل"), dark), 15f, lk.ink, align = WAlign.CENTER))), route = "adhkar")
        val font = phraseFont(AppFont.amiri)
        val head = if (ofDay) L("ذكر اليوم") else if (p.kind == Kind.dua) L("دعاء") else L("ذكر")
        val ic = if (ofDay) "sun" else "sparkle"
        val items = listOfNotNull(
            if (s != WSize.tiny) T(WArt.label(ic, lk.accent, head + (p.source?.let { " · $it" } ?: ""), dark), 10.5f, lk.dim, WArt.uiFont(true), maxLines = 1) else null,
            if (s != WSize.tiny && s != WSize.strip) WItem.Flex() else WItem.Gap(2f),
            T(WArt.raw(p.text), (when (s) { WSize.tiny -> 12f; WSize.strip -> 15f; WSize.small -> 17f; WSize.medium -> 20f; else -> 24f }) * font.scale, lk.ink, font.typeface(true),
                if (s == WSize.tiny) WAlign.CENTER else WAlign.START, if (s == WSize.strip) 3 else 8, shrink = true, minDp = 9f, lineMult = 1.1f),
            if (s != WSize.tiny && s != WSize.strip) WItem.Flex() else null,
        )
        return WOut(WArt.render(w, h, d, lk.bg, items, pad = if (s == WSize.tiny) 6f else if (s == WSize.strip) 10f else 14f, vAlign = 1), route = "adhkar")
    }

    // MARK: «اسم اليوم» (v4.9.9) — the name of the day (Amiri, vocalised) + its meaning in the app language; tap = the dial on that name.

    private fun asmaDay(w: Float, h: Float, d: Float, s: WSize, now: Long, dark: Boolean): WOut {
        val lk = fixedLook(dark, intArrayOf(0xFF1A1A20.toInt(), 0xFF0B0B0E.toInt()), intArrayOf(0xFFFFFFFF.toInt(), 0xFFF3EEEA.toInt()), 0xFF1C1C1E.toInt(), 0xFFFF5A4E.toInt(), 0xFFE5233D.toInt())
        val set = AsmaData.get()
        val n = AsmaDay.name(now) ?: return WOut(WArt.render(w, h, d, lk.bg, listOf(T(WArt.ui(L("افتح تفاؤل"), dark), 15f, lk.ink, align = WAlign.CENTER))), route = "asma")
        val lang = AsmaData.lang()
        val amiri = AppFont.amiri.typeface(true)
        val meaning = n.meaningFor(lang)
        val tr = if (lang == "ar" || lang == "ur") null else n.translit(lang)
        val items = when (s) {
            WSize.tiny -> listOf(WItem.Flex(), T(WArt.raw(n.ar), 22f, lk.ink, amiri, WAlign.CENTER, 1, shrink = true, minDp = 10f), WItem.Flex())
            WSize.strip -> listOfNotNull(
                T(WArt.label("sun", lk.accent, AsmaDay.title(set, lang), dark), 10.5f, lk.dim, WArt.uiFont(true), maxLines = 1),
                WItem.Gap(2f),
                T(WArt.raw(n.ar + "  ·  " + (tr ?: meaning)), 16f, lk.ink, amiri, WAlign.START, 2, shrink = true, minDp = 9f, lineMult = 1.05f),
            )
            else -> listOfNotNull(
                T(WArt.label("sun", lk.accent, AsmaDay.title(set, lang), dark), 10.5f, lk.dim, WArt.uiFont(true), maxLines = 1, align = WAlign.CENTER),
                WItem.Flex(),
                T(WArt.raw(n.ar), if (s == WSize.small) 30f else 36f, lk.ink, amiri, WAlign.CENTER, 1, shrink = true, minDp = 14f, lineMult = 1.25f),
                WItem.Box(4f) { c, r -> val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = lk.accent }; c.drawRoundRect(RectF(r.centerX() - r.height() * 3.5f, r.top, r.centerX() + r.height() * 3.5f, r.bottom), r.height() / 2, r.height() / 2, p) },
                WItem.Gap(5f),
                tr?.let { T(WArt.raw(it), 12.5f, lk.ink, WArt.uiFont(true), WAlign.CENTER, 1, shrink = true) },
                T(WArt.raw(meaning), if (s == WSize.small) 11.5f else 13f, lk.dim, if (lang == "ar") WArt.uiFont() else WArt.uiFont(), WAlign.CENTER, if (s == WSize.small) 3 else 3, shrink = true, minDp = 9f),
                WItem.Flex(),
            )
        }
        return WOut(WArt.render(w, h, d, lk.bg, items, pad = if (s == WSize.tiny) 6f else if (s == WSize.strip) 10f else 14f), route = "asma", routeArg = "day")
    }

    // MARK: «مؤشر الالتزام» (v3.0 widget kept so placed widgets keep working after the update)

    private fun commit(w: Float, h: Float, d: Float, s: WSize, dark: Boolean): WOut {
        val lk = look(dark, Category.hikma)
        val pct = runCatching { PrayerApi.commitmentPercent() }.getOrNull()
        val items = listOfNotNull(
            if (s != WSize.tiny) T(WArt.label("gauge", lk.accent, L("مؤشر الالتزام"), dark), 11f, lk.dim, maxLines = 1, align = if (s == WSize.small || s == WSize.strip) WAlign.START else WAlign.START) else null,
            WItem.Flex(),
            T(WArt.raw(pct?.let { Lang.num(it) + Lang.pct } ?: "—"), if (s == WSize.tiny) 22f else 38f, lk.ink, WArt.uiFont(true), if (s == WSize.tiny) WAlign.CENTER else WAlign.START, 1, shrink = true),
            if (s != WSize.tiny) WItem.Gap(6f) else null,
            if (s != WSize.tiny) WItem.Box(6f) { c, r -> WArt.bar(c, r, (pct ?: 0) / 100f, lk.accent, WArt.withAlpha(lk.ink, 0.2f)) } else null,
            WItem.Flex(),
        )
        return WOut(WArt.render(w, h, d, lk.bg, items, pad = if (s == WSize.tiny) 6f else 14f), route = "progress")
    }
}
