package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Date

// v5.3.0 b72 «التقويم» + «خلفية الرئيسية» (Android parity with iOS Calendar72/HomeBg72).
// Himyarite months/seasons: documented agricultural tradition (months begin on the 14th,
// year begins 14 April with ذو الثابة; seasons دثا/خرف/سعسع/عليم) — Beeston + العنسي.

object Himyarite {
    val months = listOf(
        Triple("ذو الثابة", "أول الصيف وبدء الخصب وحرث الأرض", 4),
        Triple("ذو المبكر", "بداية البذر المبكر للذرة", 5),
        Triple("ذو القياظ", "شدة الحرارة ونمو المحاصيل", 6),
        Triple("ذو المذراء", "بذر الحبوب المتأخرة وأمطار الخريف", 7),
        Triple("ذو الخريف", "نضج الزرع وجني الثمار", 8),
        Triple("ذو علان", "ظهور الحبوب والحاجة إلى المطر", 9),
        Triple("ذو الصراب", "موسم حصاد الحبوب", 10),
        Triple("ذو المهلة", "راحة الأرض بعد الحصاد", 11),
        Triple("ذو الآل", "أول حرث الشتاء واشتداد البرد", 12),
        Triple("ذو الدثا", "بداية الدفء وخروج البرد", 1),
        Triple("ذو الحلة", "اكتساء الأشجار بالأوراق", 2),
        Triple("ذو المعين", "الاستعداد لبدء الموسم الجديد", 3),
    )
    val seasons = listOf("دثا" to "الصيف", "خرف" to "الخريف", "سعسع" to "الشتاء", "عليم" to "الربيع")

    class Now(val monthIndex: Int, val dayInMonth: Int, val seasonIndex: Int,
              val seasonElapsed: Int, val seasonRemaining: Int, val daysToSpring: Int, val daysToSummer: Int,
              val daysToAutumn: Int, val daysToWinter: Int,
              val year: Int, val completedYears: Int, val seasonStart: Long, val seasonEnd: Long)

    private fun startOfDay(c: Calendar) = c.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    private fun date(y: Int, m: Int): Long = startOfDay(Calendar.getInstance().apply { set(y, m - 1, 14) }).timeInMillis
    private fun daysBetween(a: Long, b: Long) = ((b - a) / 86_400_000L).toInt()

    fun now(t: Long = System.currentTimeMillis()): Now {
        val today = startOfDay(Calendar.getInstance().apply { timeInMillis = t }).timeInMillis
        val y = Calendar.getInstance().apply { timeInMillis = today }.get(Calendar.YEAR)
        val starts = ArrayList<Pair<Int, Long>>()
        for (base in listOf(y - 1, y)) for ((i, m) in months.withIndex()) {
            starts.add(i to date(if (m.third >= 4) base else base + 1, m.third))
        }
        starts.sortBy { it.second }
        val cur = starts.last { it.second <= today }
        val seasonIndex = cur.first / 3
        val seasonStart = starts.last { it.first == seasonIndex * 3 && it.second <= today }.second
        val nextSeason = startOfDay(Calendar.getInstance().apply {
            timeInMillis = seasonStart; add(Calendar.MONTH, 3)
        }).timeInMillis
        fun until(month: Int): Int {
            var target = date(y, month)
            if (target <= today) target = date(y + 1, month)
            return daysBetween(today, target)
        }
        // Era epoch 110 BCE (633 Himyarite = 523 CE); year from 14 April of Y is Y + 110.
        val eraYear = (if (today >= date(y, 4)) y else y - 1) + 110
        return Now(cur.first, daysBetween(cur.second, today) + 1, seasonIndex,
            daysBetween(seasonStart, today), daysBetween(today, nextSeason), until(1), until(4), until(7), until(10),
            eraYear, eraYear - 1, seasonStart, nextSeason - 86_400_000L)
    }
}

class CalendarInfo(
    val weekday: String, val hijri: String, val gregorian: String,
    val him: Himyarite.Now, val moon: PMoon, val hadith: Phrase?,
    val dateMs: Long = System.currentTimeMillis(),
) {
    /** b84: three labelled season systems (Himyarite / astronomical / Yemeni landmarks). */
    class SeasonSystem(val systemKey: String, val season: String, val start: Long,
                       val end: Long, val elapsed: Int, val remaining: Int)
    fun seasonSystems(): List<SeasonSystem> {
        fun dayMs(y: Int, m: Int, d: Int): Long =
            java.util.GregorianCalendar(y, m - 1, d).timeInMillis
        val cal = java.util.GregorianCalendar().apply { timeInMillis = dateMs }
        val today = dayMs(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        fun days(a: Long, b: Long) = ((b - a) / 86_400_000L).toInt()
        fun fixed(starts: List<Triple<Int, Int, String>>, key: String): SeasonSystem {
            val y = cal.get(Calendar.YEAR)
            val all = (y - 1..y + 1).flatMap { yy -> starts.map { (m, d, n) -> dayMs(yy, m, d) to n } }
                .sortedBy { it.first }
            val i = all.indexOfLast { it.first <= today }.coerceAtLeast(0)
            return SeasonSystem(key, L(all[i].second), all[i].first, all[i + 1].first - 86_400_000L,
                days(all[i].first, today), days(today, all[i + 1].first))
        }
        return listOf(
            SeasonSystem("الموسم الحميري الزراعي", seasonLine, him.seasonStart, him.seasonEnd,
                him.seasonElapsed, him.seasonRemaining),
            fixed(listOf(Triple(3, 21, "الربيع"), Triple(6, 21, "الصيف"),
                Triple(9, 23, "الخريف"), Triple(12, 21, "الشتاء")), "الفصل الفلكي"),
            fixed(listOf(Triple(3, 13, "الصيف"), Triple(6, 13, "الخريف"),
                Triple(9, 13, "الشتاء"), Triple(12, 13, "الربيع")), "المعالم الزراعية اليمنية"),
        )
    }
    fun seasonDatesLine(s: SeasonSystem): String {
        val df = java.text.SimpleDateFormat("d MMMM", Lang.numberLocale())
        return df.format(Date(s.start)) + " – " + df.format(Date(s.end))
    }
    /** b84 (Marco): days left to ALL FOUR Himyarite seasons + each start date. */
    class RemainingSeason(val titleKey: String, val icon: String, val days: Int, val start: Long)
    fun remainingSeasons(): List<RemainingSeason> {
        val cal = java.util.GregorianCalendar().apply { timeInMillis = dateMs }
        val y = cal.get(Calendar.YEAR)
        val today = java.util.GregorianCalendar(y, cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)).timeInMillis
        fun next(month: Int): Long {
            var t = java.util.GregorianCalendar(y, month - 1, 14).timeInMillis
            if (t <= today) t = java.util.GregorianCalendar(y + 1, month - 1, 14).timeInMillis
            return t
        }
        return listOf(
            RemainingSeason("باقي لربيع الحميري", "leaf", him.daysToSpring, next(1)),
            RemainingSeason("باقي لصيف الحميري", "sun-horizon", him.daysToSummer, next(4)),
            RemainingSeason("باقي لخريف الحميري", "wind", him.daysToAutumn, next(7)),
            RemainingSeason("باقي لشتاء الحميري", "snowflake", him.daysToWinter, next(10)),
        )
    }
    fun startDateLine(ms: Long): String = L("يبدأ {0}",
        java.text.SimpleDateFormat("d MMMM", Lang.numberLocale()).format(Date(ms)))
    val himyariteLine get() = L("{0} {1} {2}", Lang.num(him.dayInMonth), L(Himyarite.months[him.monthIndex].first), Lang.num(him.year))
    val himyariteYearsLine get() = L("مرت {0} سنة كاملة", Lang.num(him.completedYears))
    val seasonLine get() = L(Himyarite.seasons[him.seasonIndex].second) + " · " + L(Himyarite.seasons[him.seasonIndex].first)

    companion object {
        fun today(): CalendarInfo {
            val now = System.currentTimeMillis()
            val loc = Lang.numberLocale()
            val weekday = java.text.SimpleDateFormat("EEEE", loc).format(Date(now))
            val gregorian = java.text.SimpleDateFormat("d MMMM yyyy", loc).apply {
                calendar = java.util.GregorianCalendar()
            }.format(Date(now)) + " " + L("م")
            val hadiths = Phrases.all.filter { it.kind == Kind.hadith }
            val doy = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            return CalendarInfo(weekday, PHijri.string(now), gregorian, Himyarite.now(now),
                PMoon.at(now), hadiths.getOrNull(doy % maxOf(1, hadiths.size)), now)
        }
    }
}

// b78 (Marco): each element on its own, modern separated sections; colours follow the app theme.
@Composable
private fun CalSection(icon: String, title: String, modifier: Modifier = Modifier,
                       content: @Composable ColumnScope.() -> Unit) {
    val t = tt()
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(if (t.dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.72f))
        .border(1.dp, t.accent.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
        .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(t.accent),
            contentAlignment = Alignment.Center) { PIcon(icon, Color.White, 24.dp) }
        Txt(title, size = 13.5.sp, weight = FontWeight.Bold, color = t.accent, align = TextAlign.Center)
        content()
    }
}

@Composable
private fun CalStat(icon: String, title: String, days: Int, modifier: Modifier = Modifier,
                    sub: String? = null) {
    val t = tt()
    CalSection(icon, title, modifier) {
        Txt(L("{0} يوم", Lang.num(days)), size = 19.sp, weight = FontWeight.Black, color = t.fg)
        sub?.let { Txt(it, size = 12.5.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.72f)) }
    }
}

@Composable
private fun WeekdayPill(weekday: String) {
    val t = tt()
    Row(Modifier.clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.14f))
        .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(t.accent))
        Spacer(Modifier.width(6.dp))
        Txt(weekday, size = 13.sp, weight = FontWeight.Bold, color = t.fg)
    }
}

@Composable
fun CalendarScreen(r: Route) {
    Prefs.watch()
    val info = remember { CalendarInfo.today() }
    val t = tt()
    val accent = t.accent
    var share by remember { mutableStateOf(false) }
    if (share) {
        // b91 (Marco): calendar sharing is a full page, not a popup sheet.
        androidx.activity.compose.BackHandler { share = false }
        Screen(L("مشاركة التقويم"), icon = "calendar-blank", iconColor = "teal", back = false) {
            CalendarShareContent(info)
        }
        return
    }
    Screen(L("التقويم"), icon = "calendar-blank", iconColor = "teal") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CalSection("moon-stars", L("التاريخ الهجري"), Modifier.weight(1f)) {
                    Txt(info.hijri, size = 19.sp, weight = FontWeight.Black, color = t.fg, align = TextAlign.Center)
                    WeekdayPill(info.weekday)
                }
                CalSection("calendar-blank", L("التاريخ الميلادي"), Modifier.weight(1f)) {
                    Txt(info.gregorian, size = 19.sp, weight = FontWeight.Black, color = t.fg, align = TextAlign.Center)
                    WeekdayPill(info.weekday)
                }
            }
            CalSection("sun", L("التقويم اليمني القديم")) {
                Txt(info.himyariteLine, size = 21.sp, weight = FontWeight.Black, color = t.fg)
                Txt(info.himyariteYearsLine, size = 13.sp, weight = FontWeight.SemiBold,
                    color = t.fg.copy(alpha = 0.72f))
                Txt(L(Himyarite.months[info.him.monthIndex].second), size = 13.sp,
                    color = t.fg.copy(alpha = 0.65f))
            }
            info.hadith?.let { h ->
                CalSection("book-open", L("حديث اليوم")) {
                    Text(((h.prefix?.plus(" ") ?: "") + h.text), color = t.fg, fontSize = 19.sp, lineHeight = 30.sp)
                    Tr.text(h.trKey)?.let { tr ->
                        ApproxNote()
                        Text(tr, color = t.fg.copy(alpha = 0.85f), fontSize = 14.sp)
                    }
                    h.source?.let { Txt(L("المصدر") + ": " + it, size = 12.sp,
                        weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.7f)) }
                }
            }
            CalSection("leaf", L("الفصول")) {
                info.seasonSystems().forEachIndexed { idx, s ->
                    if (idx > 0) Spacer(Modifier.height(6.dp))
                    Txt(L(s.systemKey), size = 12.5.sp, weight = FontWeight.Bold, color = accent, align = TextAlign.Center)
                    Txt(s.season, size = 20.sp, weight = FontWeight.Black, color = t.fg, align = TextAlign.Center)
                    Txt(info.seasonDatesLine(s), size = 13.sp, weight = FontWeight.SemiBold,
                        color = t.fg.copy(alpha = 0.75f), align = TextAlign.Center)
                    LinearProgressIndicator(
                        progress = { s.elapsed.toFloat() / maxOf(1, s.elapsed + s.remaining) },
                        modifier = Modifier.fillMaxWidth(), color = accent,
                        trackColor = t.fg.copy(alpha = 0.15f))
                    Row(Modifier.fillMaxWidth()) {
                        Txt(L("مضى من الفصل") + ": " + L("{0} يوم", Lang.num(s.elapsed)),
                            size = 12.5.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.85f))
                        Spacer(Modifier.weight(1f))
                        Txt(L("باقي للفصل التالي") + ": " + L("{0} يوم", Lang.num(s.remaining)),
                            size = 12.5.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.85f))
                    }
                }
            }
            info.remainingSeasons().chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { r ->
                        CalStat(r.icon, L(r.titleKey), r.days, Modifier.weight(1f), info.startDateLine(r.start))
                    }
                }
            }
            CalSection("moon", L("طور القمر")) {
                Txt(info.moon.name, size = 17.sp, weight = FontWeight.Bold, color = t.fg)
                Txt(L("الإضاءة {0}٪", Lang.num(info.moon.percent)), size = 14.sp,
                    color = t.fg.copy(alpha = 0.75f))
            }
            Button(onClick = { share = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = accent)) {
                Txt(L("مشاركة التقويم"), size = 15.sp, weight = FontWeight.Bold, color = t.onAccent)
            }
        }
    }
}

// MARK: - «مشاركة التقويم» (image; calm editorial, no glass)

@Composable
private fun CalendarShareContent(info: CalendarInfo) {
    Prefs.watch()
    var square by remember { mutableStateOf(Prefs.bool("calcard.square")) }
    var extraKind by remember { mutableIntStateOf(Prefs.int("calcard.extra")) }   // 0 none, 1 dhikr, 2 hikma, 3 poetry, 4 ayah
    // b84 (Marco): his own chosen ayah + reciter, saved
    var chosenAyah by remember { mutableIntStateOf(Prefs.int("calcard.ayah", -1)) }
    var reciterId by remember { mutableStateOf(Prefs.str("calcard.reciter") ?: "") }
    var showAyahPicker by remember { mutableStateOf(false) }
    var reciterMenu by remember { mutableStateOf(false) }
    // b92 (Marco): calendar studio like iPhone — several ayat, echo, animated
    // backgrounds, image save + final video preview/share/save.
    var toAyah by remember { mutableIntStateOf(Prefs.int("calcard.toayah", -1)) }
    var toMenu by remember { mutableStateOf(false) }
    var echo by remember { mutableStateOf(Prefs.bool("calcard.echo")) }
    var sceneId by remember { mutableStateOf(Prefs.str("calcard.scene") ?: "") }
    var scenes by remember { mutableStateOf(TsbMedia.list()) }
    var videoBusy by remember { mutableStateOf(false) }
    var videoProgress by remember { mutableFloatStateOf(0f) }
    var videoNote by remember { mutableStateOf<String?>(null) }
    var videoFile by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(Unit) { TsbMedia.refresh { if (it.isNotEmpty()) scenes = it } }
    LaunchedEffect(Unit) { MushafData.loadAsync(); MushafMarks.ensure() }
    val ayahG = if (chosenAyah in 0 until MushafMeta.total) chosenAyah else (MushafMarks.last.value ?: 0)
    val reciter = Recite.allReciters.firstOrNull { it.id == reciterId }
        ?: Recite.reciterById(Prefs.str("story.reciter"))
    val (ayahSurah, ayahNum) = MushafData.locate(ayahG)
    val surahEndG = MushafData.global(ayahSurah, MushafMeta.surahs[ayahSurah - 1].ayas)
    val toG = if (toAyah in ayahG..surahEndG) toAyah else ayahG
    val ayahRange = (ayahG..minOf(toG, ayahG + StoryVideoPrefs.MAX_ITEMS - 1)).toList()
    var extraIdx by remember { mutableIntStateOf(0) }
    var presetIdx by remember { mutableIntStateOf(Prefs.int("calcard.preset", -1)) }   // -1 = app theme colours
    val t = tt()
    val kinds = listOf("بدون نص إضافي", "ذكر", "حكمة", "شعر وتحفيز", "آية قرآنية")
    val extra: Phrase? = when (extraKind) {
        1 -> Phrases.all.filter { it.kind == Kind.dhikr || it.kind == Kind.dua }
        2 -> Phrases.all.filter { it.category == Category.hikma }
        3 -> Phrases.all.filter { it.kind == Kind.verse }
        else -> emptyList()
    }.let { if (it.isEmpty()) null else it[kotlin.math.abs(extraIdx) % it.size] }
    // b80: every box show/hide + font size, saved (Marco)
    val opt = CalendarCardBitmap.Options(
        hijri = Prefs.bool("calcard.hijri", true), gregorian = Prefs.bool("calcard.gregorian", true),
        yemeni = Prefs.bool("calcard.yemeni", true), season = Prefs.bool("calcard.season", true),
        hadith = Prefs.bool("calcard.hadith", true), moon = Prefs.bool("calcard.moon", true),
        remSpring = Prefs.bool("calcard.remSpring", true), remSummer = Prefs.bool("calcard.remSummer", true),
        remAutumn = Prefs.bool("calcard.remAutumn", true), remWinter = Prefs.bool("calcard.remWinter", true),
        telegram = Prefs.bool("calcard.telegram", true),
        fontScale = Prefs.int("calcard.font", 100) / 100f)
    val colors = if (presetIdx >= 0) HomeBg.presets[presetIdx].second else t.palette.colors(true)
    val ayahOverride = if (extraKind == 4 && ayahG < MushafData.ayat.size)
        MushafData.split(ayahG).second to Mushaf.place(ayahG) else null
    // b91: render the 1080-wide card off the main thread (was freezing the UI).
    val previewState = produceState<Bitmap?>(null, info, square, presetIdx, extra, opt, ayahOverride) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                CalendarCardBitmap.render(info, square, colors, t.accent,
                    if (extraKind == 4) null else extra, opt, ayahOverride)
            }.getOrNull()
        }
    }
    val preview = previewState.value

        Column(Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(L("مشاركة التقويم"), size = 18.sp, weight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!square, { square = false; Prefs.setBool("calcard.square", false) }, { Txt(L("ستوري 9:16"), size = 13.sp) })
                FilterChip(square, { square = true; Prefs.setBool("calcard.square", true) }, { Txt(L("مربع 1:1"), size = 13.sp) })
            }
            if (preview == null) Txt(L("جارٍ تجهيز المعاينة…"), size = 13.sp)
            else Image(preview.asImageBitmap(), null,
                Modifier.fillMaxWidth(if (square) 0.82f else 0.62f)
                    .aspectRatio(if (square) 1f else 9f / 16f)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.FillBounds)
            Txt(L("الخلفية"), size = 14.sp, weight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeBg.presets.forEachIndexed { i, p ->
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(Brush.linearGradient(p.second))
                            .border(if (presetIdx == i) 2.5.dp else 1.dp,
                                if (presetIdx == i) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f), CircleShape)
                            .clickable { presetIdx = i; Prefs.setInt("calcard.preset", i) },
                    )
                }
            }
            if (scenes.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                scenes.forEach { b ->
                    FilterChip(sceneId == b.id, {
                        sceneId = if (sceneId == b.id) "" else b.id
                        Prefs.setStr("calcard.scene", sceneId)
                        if (sceneId.isNotEmpty() && !TsbMedia.ready(b)) {
                            videoNote = L("جارٍ تحميل الخلفية المتحركة…")
                            TsbMedia.fetch(b.lite ?: b.video) { f ->
                                Backend.main { videoNote = if (f == null) L("تعذّر تحميل الخلفية. تحقق من الاتصال.") else null }
                            }
                        }
                    }, { Txt(b.title, size = 12.sp) })
                }
            }
            Txt(L("نص إضافي واحد (اختياري)"), size = 14.sp, weight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEachIndexed { i, k ->
                    FilterChip(extraKind == i, { extraKind = i; extraIdx = 0; Prefs.setInt("calcard.extra", i) }, { Txt(L(k), size = 13.sp) })
                }
                if (extraKind != 0 && extraKind != 4) OutlinedButton(onClick = { extraIdx++ }) { Txt(L("تغيير النص"), size = 13.sp) }
            }
            if (extraKind == 4) {
                OutlinedButton(onClick = { showAyahPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Txt(L("الآية المختارة") + ": " + Mushaf.place(ayahG), size = 13.sp, weight = FontWeight.SemiBold)
                }
                Box {
                    OutlinedButton(onClick = { reciterMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Txt(L("القارئ المختار") + ": " + reciter.nameAr, size = 13.sp, weight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = reciterMenu, onDismissRequest = { reciterMenu = false }) {
                        Recite.allReciters.forEach { r ->
                            DropdownMenuItem(
                                text = { Txt((if (r.id == reciter.id) "✓ " else "") + r.nameAr, size = 14.sp) },
                                onClick = { reciterId = r.id; Prefs.setStr("calcard.reciter", r.id); reciterMenu = false })
                        }
                    }
                }
            }
            if (extraKind == 4) {
                // «عدة آيات»: إلى آية من الآية التالية حتى نهاية السورة؛ في الفيديو
                // تختفي الآية وتبدأ الثانية مع صوت القارئ دون تقطّع أبداً.
                Box {
                    OutlinedButton(onClick = { toMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Txt(L("عدة آيات في ستوري واحد") + " · " + L("إلى آية {0}", Lang.num(MushafData.locate(toG).second)) +
                            if (ayahRange.size > 1) " (" + Lang.num(ayahRange.size) + ")" else "", size = 13.sp, weight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = toMenu, onDismissRequest = { toMenu = false }) {
                        (ayahNum..MushafMeta.surahs[ayahSurah - 1].ayas).forEach { n ->
                            val g = MushafData.global(ayahSurah, n)
                            DropdownMenuItem(
                                text = { Txt((if (g == toG) "✓ " else "") + L("إلى آية {0}", Lang.num(n)), size = 14.sp) },
                                onClick = { toAyah = g; Prefs.setInt("calcard.toayah", g); toMenu = false })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("صدى صوت القارئ"), Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold)
                    Switch(echo, { echo = it; Prefs.setBool("calcard.echo", it) })
                }
                Txt(L("في الفيديو تُتلى الآية بصوت القارئ المختار."), size = 12.sp, color = t.fg.copy(alpha = 0.7f))
            }
            if (showAyahPicker) CalendarAyahPickerDialog(ayahG, onDismiss = { showAyahPicker = false }) { g ->
                chosenAyah = g; Prefs.setInt("calcard.ayah", g); showAyahPicker = false
            }
            Txt(L("تخصيص البطاقة"), size = 14.sp, weight = FontWeight.Bold)
            val toggles = listOf(
                "calcard.hijri" to "التاريخ الهجري", "calcard.gregorian" to "التاريخ الميلادي",
                "calcard.yemeni" to "التقويم اليمني القديم", "calcard.season" to "الفصول",
                "calcard.hadith" to "حديث اليوم", "calcard.moon" to "طور القمر",
                "calcard.remSpring" to "باقي لربيع الحميري", "calcard.remSummer" to "باقي لصيف الحميري",
                "calcard.remAutumn" to "باقي لخريف الحميري", "calcard.remWinter" to "باقي لشتاء الحميري",
                "calcard.telegram" to "سطر Telegram")
            toggles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (key, title) ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Txt(L(title), Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold)
                            Switch(Prefs.bool(key, true), { Prefs.setBool(key, it) })
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(L("حجم الخط"), size = 13.sp, weight = FontWeight.SemiBold)
                Slider(Prefs.int("calcard.font", 100).toFloat(),
                    { Prefs.setInt("calcard.font", it.toInt()) },
                    Modifier.weight(1f), valueRange = 85f..120f, steps = 6)
                Txt(Lang.num(Prefs.int("calcard.font", 100)) + "٪", size = 12.sp, weight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    preview?.let { if (StoryCardRenderer.saveToGallery(it)) videoNote = L("تم الحفظ") }
                }, modifier = Modifier.weight(1f)) { Txt(L("حفظ الصورة"), size = 14.sp, weight = FontWeight.SemiBold) }
                Button(onClick = { preview?.let { ShareHub.image(it) } }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = t.accent)) {
                    Txt(L("مشاركة الصورة"), size = 14.sp, weight = FontWeight.Bold, color = Color.White)
                }
            }
            Button(onClick = {
                if (!videoBusy) {
                    videoBusy = true; videoProgress = 0f; videoNote = null; videoFile = null
                    makeCalendarVideo(info, square, colors, t.accent, if (extraKind == 4) null else extra, opt,
                        if (extraKind == 4) ayahRange else emptyList(), reciter.id, echo, sceneId,
                        onProgress = { videoProgress = it },
                        onDone = { f, err -> videoBusy = false; videoFile = f; videoNote = err })
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = !videoBusy,
                colors = ButtonDefaults.buttonColors(containerColor = t.accent)) {
                Txt(if (videoBusy) L("جارٍ تجهيز الفيديو…") else L("معاينة الفيديو النهائي"),
                    size = 15.sp, weight = FontWeight.Bold, color = Color.White)
            }
            if (videoBusy) LinearProgressIndicator(progress = { videoProgress }, modifier = Modifier.fillMaxWidth(), color = t.accent)
            videoNote?.let { Txt(it, size = 12.5.sp, color = Color(0xFFE67E22)) }
            videoFile?.let { f ->
                AndroidView({ c -> VideoView(c).apply {
                    setVideoURI(Uri.fromFile(f)); setOnPreparedListener { it.isLooping = true; start() }
                } }, Modifier.fillMaxWidth(if (square) 0.82f else 0.62f)
                    .aspectRatio(if (square) 1f else 9f / 16f).align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(18.dp)))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        if (StoryVideoSession().saveToGallery(f)) videoNote = L("تم حفظ الفيديو في ألبوم الصور")
                    }, modifier = Modifier.weight(1f)) { Txt(L("حفظ الفيديو"), size = 14.sp, weight = FontWeight.SemiBold) }
                    Button(onClick = { StoryVideoSession().share(App.ctx, f) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = t.accent)) {
                        Txt(L("مشاركة الفيديو"), size = 14.sp, weight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
}

/**
 * b92 (Marco): calendar video like iPhone. Ayat are laid back-to-back in ONE
 * continuous recitation mix (StoryMixer trims silence, next ayah starts the
 * instant the previous ends — the reciter never cuts), and each ayah card
 * crossfades centred on that exact audio boundary (StoryVideoExporter).
 */
private fun makeCalendarVideo(info: CalendarInfo, square: Boolean, colors: List<Color>, accent: Color,
                              extra: Phrase?, opt: CalendarCardBitmap.Options, ayahRange: List<Int>,
                              reciterId: String, echo: Boolean, sceneId: String,
                              onProgress: (Float) -> Unit, onDone: (File?, String?) -> Unit) {
    Backend.io {
        fun fail(m: String) { Backend.main { onDone(null, m) } }
        try {
            MushafData.load()
            val parts = ArrayList<StoryMixer.Part>()
            if (ayahRange.isEmpty()) {
                parts.add(StoryMixer.Part(null, 8.0, null))
            } else for (g in ayahRange) {
                val (s, a) = MushafData.locate(g)
                val f = StoryAyahAudio.ensure(s, a, reciterId)
                    ?: return@io fail(L("تعذّر تحميل تلاوة الآية {0}. تحقق من الاتصال وأعد المحاولة.", Mushaf.ar(a)))
                parts.add(StoryMixer.Part(f, 8.0, null))
                Backend.main { onProgress(0.05f * parts.size / ayahRange.size) }
            }
            val wav = File(App.ctx.cacheDir, "calcard_mix.wav")
            val mixed = StoryMixer.build(parts, null, 0f, 1f, wav, echo = echo) { idx ->
                val g = ayahRange.getOrNull(idx) ?: return@build null
                val (s, a) = MushafData.locate(g)
                runCatching { Recite.file(s, a, reciterId).delete() }
                StoryAyahAudio.ensure(s, a, reciterId, preferDownload = true)
            } ?: return@io fail(L("تعذّر قراءة التلاوة على هذا الجهاز."))
            val scene = TsbMedia.list().firstOrNull { it.id == sceneId }?.takeIf { TsbMedia.ready(it) }
            val shown = scene?.let { TsbMedia.shown(it) } ?: TsbMedia.fallback
            val sceneFile: File = shown.video ?: File(App.ctx.cacheDir, "calcard_scene_${shown.id}.mp4").also { f ->
                if (!(f.exists() && f.length() > 0))
                    App.ctx.resources.openRawResource(shown.rawVideo.takeIf { it != 0 } ?: R.raw.tsb_fallback)
                        .use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
            val sceneMs = runCatching {
                val r = MediaMetadataRetriever()
                try { r.setDataSource(sceneFile.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() }
                finally { r.release() }
            }.getOrNull() ?: 0L
            if (sceneMs < 500) return@io fail(L("الخلفية غير صالحة. اختر خلفية أخرى."))
            val transparent = scene != null
            val cards = ArrayList<StoryVideoExporter.Card>()
            if (ayahRange.isEmpty()) {
                cards.add(StoryVideoExporter.Card(
                    CalendarCardBitmap.render(info, square, colors, accent, extra, opt, transparentBg = transparent),
                    mixed.slots[0].startSec, mixed.slots[0].durSec))
            } else for ((i, g) in ayahRange.withIndex()) {
                cards.add(StoryVideoExporter.Card(
                    CalendarCardBitmap.render(info, square, colors, accent, null, opt,
                        MushafData.split(g).second to Mushaf.place(g), transparentBg = transparent),
                    mixed.slots[i].startSec, mixed.slots[i].durSec))
            }
            val dir = File(App.ctx.cacheDir, "share").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("tafaul-calcard-") }?.forEach { it.delete() }
            val out = File(dir, "tafaul-calcard-${System.currentTimeMillis() % 100000}.mp4")
            Backend.main {
                onProgress(0.1f)
                runCatching {
                    StoryVideoExporter.export(App.ctx, sceneFile, sceneMs, wav, mixed.totalSec,
                        1080, if (square) 1080 else 1920, cards, out,
                        onProgress = { p -> onProgress(0.1f + p * 0.9f) },
                        done = { ok, msg ->
                            if (ok && out.exists() && out.length() > 1000) onDone(out, null)
                            else onDone(null, L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + (msg?.let { " ($it)" } ?: ""))
                        })
                }.onFailure { onDone(null, L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + " (${it.message})") }
            }
        } catch (e: Throwable) {
            fail(L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + " (${e.message})")
        }
    }
}

object CalendarCardBitmap {
    data class Options(val hijri: Boolean = true, val gregorian: Boolean = true, val yemeni: Boolean = true,
                  val season: Boolean = true, val hadith: Boolean = true, val moon: Boolean = true,
                  val remSpring: Boolean = true, val remSummer: Boolean = true,
                  val remAutumn: Boolean = true, val remWinter: Boolean = true,
                  val telegram: Boolean = true, val fontScale: Float = 1f) {
        val remaining get() = remSpring || remSummer || remAutumn || remWinter
        fun remEnabled(i: Int) = listOf(remSpring, remSummer, remAutumn, remWinter)[i]
    }

    fun render(info: CalendarInfo, square: Boolean, colors: List<Color>, accent: Color,
               extra: Phrase?, opt: Options = Options(),
               extraOverride: Pair<String, String>? = null, transparentBg: Boolean = false): Bitmap {
        val w = 1080; val h = if (square) 1080 else 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        fun argb(col: Color, a: Int = 255) = android.graphics.Color.argb(a,
            (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt())
        if (!transparentBg) {
            val cols = colors.map { argb(it) }.toIntArray()
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(),
                Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), cols, null, Shader.TileMode.CLAMP) })
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = android.graphics.Color.argb(56, 0, 0, 0) })
        }

        var fs = opt.fontScale * (if (square) 0.62f else 0.84f) * (if (extra == null && extraOverride == null) 1f else 0.90f)
        val margin = 54f; val gap = 24f; val colW = (w - margin * 2 - gap) / 2
        fun layout(text: String, size: Float, bold: Boolean, width: Float, maxLines: Int = 4): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textSize = size * fs
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(4f, 1.12f)
                .setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        }
        // One neat box: accent icon circle + title + lines. Returns its height.
        fun box(x: Float, y: Float, width: Float, icon: String, title: String?,
                lines: List<Triple<String, Float, Boolean>>, forcedH: Float = 0f,
                progress: Float = -1f, progressAfter: Int = -1): Float {
            val pad = 26f; val inner = width - pad * 2
            val titleL = title?.let { layout(it, 34f, true, inner, 1) }
            val ls = lines.map { layout(it.first, it.second, it.third, inner) }
            val iconD = 84f * fs
            val barH = if (progress >= 0f) 18f * fs + 26f else 0f
            val natural = pad * 2 + iconD + (titleL?.let { it.height + 14 } ?: 0) +
                ls.sumOf { it.height } + maxOf(0, ls.size - 1) * 12 + barH
            val height = maxOf(natural, forcedH)
            val rect = RectF(x, y, x + width, y + height)
            c.drawRoundRect(rect, 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(38, 255, 255, 255) })
            c.drawRoundRect(rect, 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.5f
                color = android.graphics.Color.argb(72, 255, 255, 255) })
            val cx = x + width / 2; var ly = y + pad + (height - natural) / 2
            c.drawCircle(cx, ly + iconD / 2, iconD / 2,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(accent) })
            val ip = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textSize = 44f * fs
                typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
            c.drawText(icon, cx, ly + iconD / 2 + 16f * fs, ip)
            ly += iconD + 14
            titleL?.let { c.save(); c.translate(x + pad, ly); it.draw(c); c.restore(); ly += it.height + 12 }
            ls.forEachIndexed { li, l ->
                c.save(); c.translate(x + pad, ly); l.draw(c); c.restore(); ly += l.height + 12
                if (li == progressAfter && progress >= 0f) {
                    // b84: season progress bar, clear of the text above/below it
                    ly += 8f
                    val bh = 18f * fs
                    val track = RectF(x + pad, ly, x + width - pad, ly + bh)
                    c.drawRoundRect(track, bh / 2, bh / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(56, 255, 255, 255) })
                    val fw = maxOf(bh, (width - pad * 2) * progress.coerceIn(0f, 1f))
                    c.drawRoundRect(RectF(x + pad, ly, x + pad + fw, ly + bh), bh / 2, bh / 2,
                        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(accent) })
                    ly += bh + 6f
                }
            }
            return height
        }
        fun measureBox(width: Float, title: String?, lines: List<Triple<String, Float, Boolean>>,
                       progress: Float = -1f): Float {
            val pad = 26f; val inner = width - pad * 2
            val titleL = title?.let { layout(it, 34f, true, inner, 1) }
            val ls = lines.map { layout(it.first, it.second, it.third, inner) }
            return pad * 2 + 84f * fs + (titleL?.let { it.height + 14 } ?: 0) +
                ls.sumOf { it.height } + maxOf(0, ls.size - 1) * 12 +
                if (progress >= 0f) 18f * fs + 26f else 0f
        }
        fun row(y: Float, left: (() -> Float)?, right: (() -> Float)?): Float {
            // RTL: first box on the right
            val hs = mutableListOf<Float>()
            right?.invoke()?.let { hs.add(it) }
            left?.invoke()?.let { hs.add(it) }
            return y + (hs.maxOrNull() ?: 0f) + gap
        }

        // b82 (Marco): measure first, shrink type if needed, stretch rows to fill
        // the card — every enabled box complete, no clipping, no empty bottom.
        class Spec(val x: Float, val width: Float, val icon: String, val title: String?,
                   val lines: List<Triple<String, Float, Boolean>>,
                   val progress: Float = -1f, val progressAfter: Int = -1)
        val rows = mutableListOf<List<Spec>>()
        val df = java.text.SimpleDateFormat("d MMMM", Lang.numberLocale())
        val seasonDates = df.format(Date(info.him.seasonStart)) + " – " + df.format(Date(info.him.seasonEnd))
        if (opt.hijri || opt.gregorian) rows.add(listOfNotNull(
            if (opt.hijri) Spec(margin + colW + gap, colW, "☾", L("التاريخ الهجري"),
                listOf(Triple(info.hijri, 46f, true), Triple(info.weekday, 34f, true))) else null,
            if (opt.gregorian) Spec(margin, colW, "▦", L("التاريخ الميلادي"),
                listOf(Triple(info.gregorian, 46f, true), Triple(info.weekday, 34f, true))) else null))
        if (opt.yemeni || opt.season) rows.add(listOfNotNull(
            if (opt.yemeni) Spec(margin + colW + gap, colW, "☀", L("التقويم اليمني القديم"), listOf(
                Triple(info.himyariteLine, 46f, true), Triple(info.himyariteYearsLine, 34f, false),
                Triple(L(Himyarite.months[info.him.monthIndex].second), 32f, false))) else null,
            if (opt.season) Spec(margin, colW, "❧", L("الفصول"),
                info.seasonSystems().flatMap { s -> listOf(
                    Triple(L(s.systemKey) + ": " + s.season, 36f, true),
                    Triple(info.seasonDatesLine(s) + " · " +
                        L("مضى {0} يوم · باقي {1} يوم", Lang.num(s.elapsed), Lang.num(s.remaining)), 30f, false)) },
                progress = info.him.seasonElapsed.toFloat() /
                    maxOf(1, info.him.seasonElapsed + info.him.seasonRemaining),
                progressAfter = 1) else null))
        if (opt.hadith) info.hadith?.let { hd ->
            val lines = mutableListOf(Triple((hd.prefix?.plus(" ") ?: "") + hd.text, 48f, false))
            Tr.text(hd.trKey)?.let { tr ->
                lines.add(Triple(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), 28f, true))
                lines.add(Triple(tr, 36f, false))
            }
            hd.source?.let { lines.add(Triple(L("المصدر") + ": " + it, 34f, true)) }
            rows.add(listOf(Spec(margin, w - margin * 2, "❦", L("حديث اليوم"), lines)))
        }
        if (opt.moon || opt.remaining) rows.add(listOfNotNull(
            if (opt.moon) Spec(margin + colW + gap, colW, "☾", L("طور القمر"), listOf(
                Triple(info.moon.name, 46f, true),
                Triple(L("الإضاءة {0}٪", Lang.num(info.moon.percent)), 36f, false))) else null,
            if (opt.remaining) Spec(margin, colW, "◷", L("باقي للفصول الحميرية"),
                info.remainingSeasons().mapIndexedNotNull { i, r ->
                    if (opt.remEnabled(i)) Triple(L(r.titleKey) + ": " + L("{0} يوم", Lang.num(r.days)) +
                        " · " + info.startDateLine(r.start), 34f, true) else null
                }) else null))
        if (extraOverride != null) {
            rows.add(listOf(Spec(margin, w - margin * 2, "✦", null, listOf(
                Triple(extraOverride.first, 48f, false),
                Triple(extraOverride.second, 34f, true)))))
        }
        extra?.let { e ->
            val lines = mutableListOf(Triple(e.text, 48f, false))
            Tr.text(e.trKey)?.let { tr ->
                lines.add(Triple(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), 28f, true))
                lines.add(Triple(tr, 36f, false))
            }
            lines.add(Triple(e.sourceLine, 34f, true))
            rows.add(listOf(Spec(margin, w - margin * 2, "✦", null, lines)))
        }
        val topPad = if (square) 40f else 72f
        val bottomPad = if (square) 36f else 56f
        val telegramH = if (opt.telegram) (if (square) 92f else 112f) else 0f
        fun headerH(): Float = (layout(L("التقويم"), 36f, true, w - margin * 2, 1).height + 8 +
            layout(info.weekday, 76f, true, w - margin * 2, 1).height + 22).toFloat()
        fun naturalRows(): List<Float> = rows.map { r -> r.maxOf { measureBox(it.width, it.title, it.lines, it.progress) } }
        var avail = h - topPad - bottomPad - telegramH - headerH() - gap * rows.size
        var nat = naturalRows()
        if (nat.sum() > avail && nat.sum() > 0) {
            fs *= (avail / nat.sum()).coerceIn(0.55f, 1f)
            avail = h - topPad - bottomPad - telegramH - headerH() - gap * rows.size
            nat = naturalRows()
        }
        val stretch = if (nat.sum() > 0) maxOf(1f, avail / nat.sum()) else 1f
        var y = topPad
        fun centered(text: String, size: Float, bold: Boolean) {
            val l = layout(text, size, bold, w - margin * 2, 1)
            c.save(); c.translate(margin, y); l.draw(c); c.restore(); y += l.height + 8
        }
        centered(L("التقويم"), 36f, true)
        centered(info.weekday, 76f, true)
        y += 14
        rows.forEachIndexed { idx, r ->
            val rh = nat[idx] * stretch
            r.forEach { sp -> box(sp.x, y, sp.width, sp.icon, sp.title, sp.lines, rh, sp.progress, sp.progressAfter) }
            y += rh + gap
        }
        if (opt.telegram) {
            // Verified in code: t.me/tafaulapp (NoAccounts51 / share cards).
            val fy = h - bottomPad - telegramH
            val rect = RectF(margin, fy, w - margin, h - bottomPad)
            c.drawRoundRect(rect, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(38, 255, 255, 255) })
            c.drawRoundRect(rect, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.5f
                color = android.graphics.Color.argb(72, 255, 255, 255) })
            val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textSize = 34f * fs; typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER }
            c.drawText(L("لتحميل تطبيق تفاؤل عبر Telegram"), w / 2f, fy + 44f * fs, fp)
            fp.textSize = 32f * fs; fp.typeface = Typeface.DEFAULT
            c.drawText("t.me/tafaulapp", w / 2f, fy + 84f * fs, fp)
        }
        return bmp
    }
}

// MARK: - «خلفية الرئيسية» library (animated scenes / static presets+posters / own photo, blur)

object HomeBg {
    val mode: String get() = Prefs.str("homebg.mode") ?: "none"
    val sceneID: String get() = Prefs.str("homebg.scene") ?: ""
    val preset: String get() = Prefs.str("homebg.preset") ?: ""
    val blur: Float get() = Prefs.int("homebg.blur", 12).toFloat()
    fun set(mode: String, scene: String = sceneID, preset: String = this.preset) {
        Prefs.setStr("homebg.scene", scene); Prefs.setStr("homebg.preset", preset); Prefs.setStr("homebg.mode", mode)
    }
    val customFile: File get() = File(App.ctx.filesDir, "homebg_custom.jpg")
    val presets: List<Pair<String, List<Color>>> = listOf(
        "emerald" to listOf(Color(0xFF05594A), Color(0xFF0D8C6B), Color(0xFFBF9E4D)),
        "night" to listOf(Color(0xFF080D29), Color(0xFF142457), Color(0xFF334D85)),
        "dawn" to listOf(Color(0xFFFAB88C), Color(0xFFF58C9E), Color(0xFF8C73BF)),
        "sea" to listOf(Color(0xFF0D5990), Color(0xFF1A99B3), Color(0xFFA6E0D9)),
        "forest" to listOf(Color(0xFF0D4724), Color(0xFF297A3D), Color(0xFF8CBF66)),
        "desert" to listOf(Color(0xFFD99E52), Color(0xFFF2C77A), Color(0xFFFAE6B3)),
        "sky" to listOf(Color(0xFF599EEB), Color(0xFF9ED1FA), Color(0xFFEBF7FF)),
        "lavender" to listOf(Color(0xFF6B52AD), Color(0xFFA685E0), Color(0xFFE0CCFA)),
        "rose" to listOf(Color(0xFFF5B3C7), Color(0xFFFAD6E0), Color(0xFFFFF2F5)),
        "slate" to listOf(Color(0xFF38424F), Color(0xFF6B7A8F), Color(0xFFB8C7D6)),
    )
    val presetTitles = mapOf(
        "emerald" to "زمردي إسلامي", "night" to "ليل ونجوم", "dawn" to "فجر وردي", "sea" to "بحر هادئ",
        "forest" to "غابة خضراء", "desert" to "رمال ذهبية", "sky" to "سماء صافية", "lavender" to "خزامى",
        "rose" to "وردي ناعم", "slate" to "رمادي هادئ",
    )
}

/** The chosen home background under the cards (blur + readability veil). */
@Composable
fun HomeBgLayer() {
    Prefs.watch()
    val mode = HomeBg.mode
    if (mode == "none") return
    val t = tt()
    Box(Modifier.fillMaxSize()) {
        val blurMod = if (Build.VERSION.SDK_INT >= 31 && HomeBg.blur > 0)
            Modifier.fillMaxSize().blur(HomeBg.blur.dp) else Modifier.fillMaxSize()
        Box(blurMod) {
            when (mode) {
                "custom" -> remember(HomeBg.customFile.lastModified()) {
                    runCatching { BitmapFactory.decodeFile(HomeBg.customFile.path) }.getOrNull()
                }?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                "still" -> {
                    val p = HomeBg.presets.firstOrNull { it.first == HomeBg.preset }
                    if (p != null) Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.second)))
                    else TsbMedia.list().firstOrNull { it.id == HomeBg.sceneID }?.let { s ->
                        remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                            ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                }
                "animated" -> TsbMedia.list().firstOrNull { it.id == HomeBg.sceneID }?.let { s ->
                    if (TsbMedia.ready(s)) TsbBackground(TsbMedia.shown(s))
                    else remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                        ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
        }
        Box(Modifier.fillMaxSize().background((if (t.dark) Color.Black else Color.White).copy(alpha = 0.38f)))
    }
}

@Composable
fun HomeBgScreen(r: Route) {
    Prefs.watch()
    var scenes by remember { mutableStateOf(TsbMedia.list()) }
    var note by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            App.ctx.contentResolver.openInputStream(uri)?.use { input ->
                HomeBg.customFile.outputStream().use { input.copyTo(it) }
            }
            HomeBg.set("custom")
        }
    }
    LaunchedEffect(Unit) { TsbMedia.refresh { if (it.isNotEmpty()) scenes = it } }
    Screen(L("خلفية الرئيسية"), icon = "image", iconColor = "indigo") {
        GCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable { HomeBg.set("none") }, verticalAlignment = Alignment.CenterVertically) {
                Txt(L("الخلفية الافتراضية"), Modifier.weight(1f), size = 15.sp)
                if (HomeBg.mode == "none") PIcon("check", tt().fg, 20.dp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Txt(L("درجة التغبيش"), Modifier.weight(1f), size = 14.sp)
                Txt(Lang.num(HomeBg.blur.toInt()), size = 14.sp)
            }
            Slider(value = HomeBg.blur, onValueChange = { Prefs.setInt("homebg.blur", it.toInt()) },
                valueRange = 0f..30f, steps = 29)
            Txt(L("التغبيش يبقي البطاقات والنصوص واضحة فوق الخلفية."), size = 12.sp, color = tt().fg.copy(alpha = 0.7f))
            note?.let { Txt(it, size = 12.sp, color = Color(0xFFE67E22)) }
        }
        SectionTitle(L("خلفيات متحركة"))
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.height(230.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(scenes, key = { "a" + it.id }) { s -> SceneCell(s, animated = true) { note = it } }
        }
        Txt(L("خفيفة وصامتة، وتتوقف في الخلفية حتى لا تستنزف البطارية. تُحمَّل عند اختيارها."),
            size = 12.sp, color = tt().fg.copy(alpha = 0.7f))
        SectionTitle(L("خلفيات ثابتة"))
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.height(340.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(HomeBg.presets, key = { it.first }) { p ->
                val selected = HomeBg.mode == "still" && HomeBg.preset == p.first
                Column(Modifier.clickable { HomeBg.set("still", preset = p.first) }) {
                    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(p.second))
                        .border(if (selected) 2.5.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)))
                    Txt(L(HomeBg.presetTitles[p.first] ?: p.first), size = 12.sp,
                        weight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
            items(scenes, key = { "s" + it.id }) { s -> SceneCell(s, animated = false) { note = it } }
        }
        SectionTitle(L("من صوري"))
        OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Txt(L("اختر صورة من مكتبة الصور"), size = 14.sp)
        }
        if (HomeBg.mode == "custom") Txt(L("صورتك هي خلفية الرئيسية الآن"), size = 13.sp)
    }
}

@Composable
private fun SceneCell(s: TsbMedia.Bg, animated: Boolean, onNote: (String?) -> Unit) {
    val selected = HomeBg.sceneID == s.id && HomeBg.mode == if (animated) "animated" else "still"
    Column(Modifier.clickable {
        HomeBg.set(if (animated) "animated" else "still", scene = s.id, preset = "")
        if (!TsbMedia.ready(s)) {
            onNote(L("جارٍ تحميل الخلفية…"))
            s.poster?.let { TsbMedia.fetch(it) {} }
            TsbMedia.fetch(s.lite ?: s.video) { f ->
                onNote(if (f == null) L("تعذّر تحميل الخلفية. تحقق من الاتصال.") else null)
            }
        } else onNote(null)
    }) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
            .border(if (selected) 2.5.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            PIcon(if (animated) "play-circle" else "image", Color.White, 26.dp)
        }
        Txt(s.title, size = 12.sp, weight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

/** b84 (Marco): choose the calendar card's ayah himself — search by surah name,
 *  ayah number («البقرة 255» / «2:255») or ayah text; browse surahs when empty. */
fun calAyahSearch(q: String): List<Int> {
    MushafData.load()
    val ascii = q.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
    val numbers = ascii.split(Regex("[^0-9]+")).mapNotNull { it.toIntOrNull() }
    val letters = ascii.filter { !it.isDigit() && it != ':' }.trim()
    val nq = MushafSearch.norm(letters)
    val surahHits = if (nq.length >= 2) MushafMeta.surahs.mapIndexedNotNull { i, s ->
        if (MushafSearch.norm(s.name).contains(nq) || s.tname.lowercase().contains(letters.lowercase())) i + 1 else null
    } else emptyList()
    val out = mutableListOf<Int>()
    fun add(g: Int) { if (g in 0 until MushafMeta.total && g !in out) out.add(g) }
    if (numbers.size >= 2 && numbers[0] in 1..114 &&
        numbers[1] in 1..MushafMeta.surahs[numbers[0] - 1].ayas)
        add(MushafData.global(numbers[0], numbers[1]))
    if (numbers.size == 1 && surahHits.isNotEmpty() &&
        numbers[0] in 1..MushafMeta.surahs[surahHits[0] - 1].ayas)
        add(MushafData.global(surahHits[0], numbers[0]))
    if (numbers.size == 1 && surahHits.isEmpty() && numbers[0] >= 1) {
        for ((i, s) in MushafMeta.surahs.withIndex()) {
            if (s.ayas >= numbers[0]) add(MushafData.global(i + 1, numbers[0]))
            if (out.size >= 40) break
        }
    }
    surahHits.take(2).forEach { s -> MushafData.surahRange(s).forEach { add(it) } }
    if (letters.length >= 2) MushafSearch.search(letters).take(80).forEach { add(it) }
    return out
}

@Composable
private fun CalendarAyahPickerDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(250)
        results = withContext(Dispatchers.IO) { calAyahSearch(query) }
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Txt(L("اختر آية"), size = 16.sp, weight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Txt(L("ابحث بالسورة أو رقم الآية أو نصها"), size = 13.sp) })
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (query.isBlank()) {
                        item {
                            Txt(L("الآية المختارة"), size = 13.sp, weight = FontWeight.Bold)
                            CalAyahRow(current, current, onPick)
                        }
                        items(MushafMeta.surahs.indices.toList()) { i ->
                            Row(Modifier.fillMaxWidth().clickable { query = MushafMeta.surahs[i].name }
                                .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Txt(Lang.num(i + 1), Modifier.width(36.dp), size = 12.sp)
                                Txt(L("سورة {0}", Mushaf.surahName(i + 1)), Modifier.weight(1f), size = 14.sp)
                                Txt(L("آياتها {0}", Lang.num(MushafMeta.surahs[i].ayas)), size = 12.sp)
                            }
                        }
                    } else if (results.isEmpty()) {
                        item { Txt(L("لا توجد نتائج"), size = 13.sp) }
                    } else {
                        items(results.take(200)) { g -> CalAyahRow(g, current, onPick) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Txt(L("إغلاق"), size = 14.sp) } })
}

@Composable
private fun CalAyahRow(g: Int, current: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onPick(g) }.padding(vertical = 8.dp)) {
        Txt((if (g == current) "✓ " else "") + Mushaf.place(g), size = 12.sp, weight = FontWeight.Bold)
        if (g < MushafData.ayat.size) Txt(MushafData.ayat[g], size = 15.sp, maxLines = 2)
    }
}
