package com.alsalmi.tafaul

import org.json.JSONObject

/*
 * W5 · Widgets — data layer. Everything the widgets draw comes through [WSrc], so tests can feed sample data
 * while the prayer / content / trackers workers' APIs are still stubs (or when no location is set yet).
 */

/** «تصميم الويدجت» (port of Shared/WidgetDesign.swift). Saved in Prefs "wd.design" as JSON with the iOS field names. */
data class WDesign(
    val bg: Int = 0, val font: String = "amiri", val ink: Int = 0, val content: String = "verse",
    val align: Int = 1, val showSource: Boolean = true, val stamp: Double = 0.0,
) {
    val appFont: AppFont get() = AppFont.of(font) ?: AppFont.amiri
    val kind: String get() = if (content in WContent.ids) content else "verse"
    val bgColors: IntArray get() = WStyle.backgrounds[bg.coerceIn(0, WStyle.backgrounds.size - 1)].second
    val inkColor: Int get() = WStyle.inks[ink.coerceIn(0, WStyle.inks.size - 1)].second
    fun json(): String = JSONObject().put("bg", bg).put("font", font).put("ink", ink).put("content", content)
        .put("align", align).put("showSource", showSource).put("stamp", stamp).toString()

    companion object {
        const val KEY = "wd.design"
        fun parse(s: String?): WDesign = runCatching {
            val o = JSONObject(s!!)
            WDesign(o.optInt("bg", 0), o.optString("font", "amiri"), o.optInt("ink", 0), o.optString("content", "verse"),
                o.optInt("align", 1), o.optBoolean("showSource", true), o.optDouble("stamp", 0.0))
        }.getOrDefault(WDesign())
        val current: WDesign get() = parse(Prefs.str(KEY))
        fun save(d: WDesign) = Prefs.setStr(KEY, d.json())
    }
}

/** The six content kinds (WidgetContent). */
object WContent {
    val ids = listOf("verse", "dhikr", "mixed", "next", "times", "occasion")
    fun title(id: String) = when (id) {
        "verse" -> L("بيت شعر"); "dhikr" -> L("ذكر ودعاء"); "mixed" -> L("منوّع"); "next" -> L("الصلاة القادمة")
        "times" -> L("مواقيت اليوم"); else -> L("أقرب مناسبة")
    }
    fun symbol(id: String) = when (id) {
        "verse" -> "quotes"; "dhikr" -> "moon-stars"; "mixed" -> "sparkle"; "next" -> "clock"; "times" -> "list-bullets"; else -> "calendar-dots"
    }
    fun color(id: String) = when (id) {
        "verse" -> "violet"; "dhikr" -> "teal"; "mixed" -> "gold"; "next" -> "blue"; "times" -> "indigo"; else -> "orange"
    }
    fun categories(id: String): Set<Category> = when (id) {
        "verse" -> Category.poetry.toSet(); "dhikr" -> setOf(Category.adhkar); else -> Category.entries.toSet()
    }
}

/** Backgrounds and inks (WidgetStyle) — same colours as iOS. */
object WStyle {
    private fun c(r: Double, g: Double, b: Double): Int = android.graphics.Color.rgb((r * 255).toInt(), (g * 255).toInt(), (b * 255).toInt())
    val backgrounds: List<Pair<String, IntArray>> get() = listOf(
        L("بنفسجي") to intArrayOf(c(0.40, 0.24, 0.72), c(0.13, 0.07, 0.30)),
        L("كحلي") to intArrayOf(c(0.17, 0.24, 0.36), c(0.04, 0.06, 0.11)),
        L("فحمي") to intArrayOf(c(0.24, 0.25, 0.28), c(0.05, 0.05, 0.06)),
        L("زمرّدي") to intArrayOf(c(0.04, 0.42, 0.33), c(0.02, 0.16, 0.16)),
        L("بحري") to intArrayOf(c(0.04, 0.45, 0.66), c(0.02, 0.14, 0.30)),
        L("ذهبي") to intArrayOf(c(0.80, 0.58, 0.20), c(0.38, 0.22, 0.07)),
        L("غروب") to intArrayOf(c(0.98, 0.58, 0.30), c(0.78, 0.25, 0.42)),
        L("وردي") to intArrayOf(c(0.96, 0.62, 0.74), c(0.62, 0.30, 0.52)),
        L("لافندر") to intArrayOf(c(0.76, 0.66, 0.95), c(0.45, 0.36, 0.75)),
        L("رملي") to intArrayOf(c(0.98, 0.91, 0.78), c(0.88, 0.74, 0.55)),
        L("أبيض") to intArrayOf(c(0.99, 0.99, 1.00), c(0.90, 0.91, 0.94)),
        L("أسود") to intArrayOf(c(0.06, 0.06, 0.07), c(0.00, 0.00, 0.00)),
    )
    val inks: List<Pair<String, Int>> get() = listOf(
        L("أبيض") to android.graphics.Color.WHITE,
        L("أسود") to c(0.08, 0.08, 0.10),
        L("ذهبي") to c(0.98, 0.82, 0.45),
        L("كريمي") to c(1.00, 0.95, 0.85),
        L("نعناعي") to c(0.65, 0.95, 0.82),
        L("سماوي") to c(0.65, 0.86, 1.00),
        L("وردي") to c(1.00, 0.76, 0.86),
        L("كحلي") to c(0.12, 0.20, 0.38),
    )
}

/** Hijri (Umm al-Qura) and moon, computed locally (same formulas as iOS) when the prayer feature gives nothing. */
object WHijri {
    private fun uloc(): android.icu.util.ULocale {
        val l = Lang.current
        val base = if (l == AppLang.ar) "ar-SA" else if (l == AppLang.zh) "zh-Hans" else l.code
        return android.icu.util.ULocale("$base@calendar=islamic-umalqura" + if (l == AppLang.ar) ";numbers=arab" else "")
    }
    private fun fmt(pattern: String, t: Long): String = runCatching {
        val f = android.icu.text.SimpleDateFormat(pattern, uloc())
        f.calendar = android.icu.util.IslamicCalendar(uloc()).apply { calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
        f.format(java.util.Date(t)).replace(" هـ", "").replace(" AH", "").trim()
    }.getOrDefault("")
    /** «٢ جمادى الأولى» (year=false) or «٢ جمادى الأولى ١٤٤٨». */
    fun string(t: Long, year: Boolean = true): String = fmt(if (year) "d MMMM y" else "d MMMM", t)
    fun day(t: Long): String = fmt("d", t)
    fun month(t: Long): String = fmt("MMMM", t)
    fun weekday(t: Long): String = runCatching { java.text.SimpleDateFormat("EEEE", Lang.locale).format(java.util.Date(t)) }.getOrDefault("")
}

object WMoon {
    /** Meeus ch.48 (port of Shared/MoonPhase.swift): phase 0 new … 0.5 full, illumination 0…1. */
    fun at(t: Long): Pair<Double, Double> {
        val jd = t / 86400000.0 + 2440587.5
        val tt = (jd - 2451545.0) / 36525.0
        fun n(x: Double): Double { val y = x % 360; return if (y < 0) y + 360 else y }
        val r = Math.PI / 180
        val d = n(297.8501921 + 445267.1114034 * tt - 0.0018819 * tt * tt)
        val m = n(357.5291092 + 35999.0502909 * tt - 0.0001536 * tt * tt)
        val mp = n(134.9633964 + 477198.8675055 * tt + 0.0087414 * tt * tt)
        val i = 180 - d - 6.289 * Math.sin(mp * r) + 2.100 * Math.sin(m * r) - 1.274 * Math.sin((2 * d - mp) * r) -
            0.658 * Math.sin(2 * d * r) - 0.214 * Math.sin(2 * mp * r) - 0.110 * Math.sin(d * r)
        val k = (1 + Math.cos(i * r)) / 2
        return n(180 - i) / 360 to k.coerceIn(0.0, 1.0)
    }
    fun name(phase: Double): String = when (Math.round(phase * 8).toInt() % 8) {
        0 -> L("محاق"); 1 -> L("هلال"); 2 -> L("تربيع أول"); 3 -> L("أحدب متزايد"); 4 -> L("بدر"); 5 -> L("أحدب متناقص"); 6 -> L("تربيع ثاني"); else -> L("هلال أخير")
    }
    fun daysToFull(t: Long): Int {
        var prev = at(t).first
        if (prev in 0.48..0.52) return 0
        for (h in 1..31 * 24) {
            val p = at(t + h * 3600_000L).first
            if (prev < 0.5 && p >= 0.5) return Math.round(h / 24.0).toInt()
            prev = p
        }
        return 15
    }
}

/** One moon reading for the widget. */
data class WMoonInfo(val phase: Double, val percent: Int, val name: String, val daysToFull: Int)

/** Data sources (overridable in tests). */
object WSrc {
    /** Test hooks. */
    var prayerOverride: ((Long) -> List<PrayerTime>)? = null
    var placeOverride: String? = null
    var occasionsOverride: ((Long) -> List<OccasionsApi.Next>)? = null
    var quitOverride: (() -> List<QuitApi.Counter>?)? = null
    var quitKnownOverride: Boolean? = null

    fun day(t: Long): List<PrayerTime> = prayerOverride?.invoke(t) ?: runCatching { PrayerApi.day(t) }.getOrDefault(emptyList())

    /** The five prayers (no sunrise) of the day of [t]. */
    fun five(t: Long): List<PrayerTime> = day(t).filter { it.key != "sunrise" }

    /** Next prayer after t (the 5 prayers; rolls to tomorrow's Fajr). */
    fun next(t: Long): PrayerTime? {
        if (prayerOverride == null) runCatching { PrayerApi.next(t) }.getOrNull()?.let { if (it.key != "sunrise") return it }
        five(t).firstOrNull { it.time > t }?.let { return it }
        return five(t + 86400_000L).firstOrNull { it.time > t }
    }
    fun after(p: PrayerTime): PrayerTime? = next(p.time + 1000)
    /** v4.5: iqama countdown / next prayer + the previous one (sunrise skipped), with the dashboard's iqama minutes. */
    fun phase(t: Long): PrayerPhase? = runCatching { PrayerCounter.phase(t, IqamaOffsets.stored) { day(it) } }.getOrNull()
    fun place(): String = placeOverride ?: runCatching { PrayerApi.placeName() }.getOrDefault("")

    fun hijri(t: Long, year: Boolean = true): String = WHijri.string(t, year)

    fun moon(t: Long): WMoonInfo {
        val api = runCatching { MoonApi.phaseName(t) }.getOrDefault("")
        if (api.isNotEmpty()) {
            val ang = runCatching { MoonApi.phaseAngle(t) }.getOrDefault(0.0)
            val ill = runCatching { MoonApi.illumination(t) }.getOrDefault(0.0)
            val dtf = runCatching { MoonApi.daysToFull(t) }.getOrDefault(0.0)
            return WMoonInfo(ang / 360.0, Math.round(ill * 100).toInt(), api, Math.round(dtf).toInt())
        }
        val (ph, ill) = WMoon.at(t)
        return WMoonInfo(ph, Math.round(ill * 100).toInt(), WMoon.name(ph), WMoon.daysToFull(t))
    }

    fun occasions(t: Long): List<OccasionsApi.Next> = occasionsOverride?.invoke(t) ?: runCatching { OccasionsApi.upcoming(3, t) }.getOrDefault(emptyList())
        .ifEmpty { runCatching { listOfNotNull(OccasionsApi.next(t)) }.getOrDefault(emptyList()) }

    /** null = the section is locked. */
    fun quit(): List<QuitApi.Counter>? { quitOverride?.let { return it() }; return runCatching { QuitApi.widgetItems() }.getOrDefault(emptyList()) }
    /** Has the app ever published the counters (iOS "known")? */
    fun quitKnown(): Boolean = quitKnownOverride ?: (Prefs.has("quit.widget") || Prefs.has("quit.counters"))

    /** Occasion emoji as iOS (converted to icons by Emoji.spannable). */
    fun occasionEmoji(id: String): String = when (id.lowercase()) {
        "ramadan" -> "🌙"; "fitr", "eidfitr", "eid-fitr" -> "🎉"; "arafah" -> "⛰️"; "adha", "eidadha", "eid-adha" -> "🐑"; "ashura" -> "📿"; "newyear", "new-year", "hijri-new-year" -> "🌙"
        else -> "🗓️"
    }
}

/** Phrase rotation (port of Rotation.sequence with SplitMix64): no repeats until the pool is used up. */
object WRotation {
    fun sequence(pool: List<Phrase>, count: Int, seed: Long): List<Phrase> {
        if (pool.isEmpty()) return emptyList()
        val rng = SplitMix64(seed)
        val out = ArrayList<Phrase>(count); val bag = ArrayList<Phrase>()
        while (out.size < count) {
            if (bag.isEmpty()) {
                bag.addAll(pool)
                for (i in bag.size - 1 downTo 1) { val j = rng.nextInt(i + 1); val t = bag[i]; bag[i] = bag[j]; bag[j] = t }
                if (out.isNotEmpty() && bag.size > 1 && bag[0].id == out.last().id) { val t = bag[0]; bag[0] = bag[1]; bag[1] = t }
            }
            out += bag.removeAt(0)
        }
        return out
    }

    /** Minutes between phrase changes on Android (WorkManager's floor is 15 min; iOS changes every 2). */
    const val STEP_MIN = 15

    /** The phrase for this moment: a per-day no-repeat sequence, one item per 15-minute slot. Never Qur'an (phrases.json has none), no disputed items. */
    fun current(cats: Set<Category>, maxLength: Int, t: Long, salt: Int): Phrase? {
        val pool = Phrases.pool(cats, maxLength).filter { !it.disputed }
        if (pool.isEmpty()) return null
        val tz = java.util.TimeZone.getDefault()
        val local = t + tz.getOffset(t)
        val day = local / 86400_000L
        val slot = ((local % 86400_000L) / (STEP_MIN * 60_000L)).toInt()
        val seq = sequence(pool, slot + 1, day * 1_000_003L + salt * 7919L + cats.sumOf { it.ordinal * 31 })
        return seq.last()
    }
}
