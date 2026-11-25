package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Date

object PMonthName {
    fun of(t: Long): String = java.text.SimpleDateFormat("MMMM y", Lang.numberLocale()).apply { calendar = java.util.GregorianCalendar() }.format(Date(t))
}

@Composable
private fun MonthHeader(title: String, sub: String, canNext: Boolean, prev: () -> Unit, next: () -> Unit) {
    val t = tt()
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton("chevron.backward", prev, size = 40.dp)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, size = 20.sp, weight = FontWeight.Black, align = TextAlign.Center)
            Txt(sub, size = 12.sp, color = t.fg.copy(alpha = 0.7f), align = TextAlign.Center)
        }
        Box(Modifier.alpha(if (canNext) 1f else 0.3f)) { RoundIconButton("chevron.forward", { if (canNext) next() }, size = 40.dp) }
    }
}

/* ------------------------------------------------------------------ monthly report */

@Composable
fun ReportMain() {
    Prefs.watch()
    val t = tt()
    var offset by remember { mutableIntStateOf(0) }
    val anchor = Calendar.getInstance().apply { add(Calendar.MONTH, offset) }.timeInMillis
    val (ms, me) = PCommitment.monthBounds(anchor)
    val days = PStore.countedDays(ms, me)
    Screen(L("التقرير الشهري"), icon = "chart.bar.fill", iconColor = "blue") {
        MonthHeader(PMonthName.of(ms), PHijri.string(ms, year = false) + " – " + PHijri.string(me), offset < 0, { offset-- }, { offset++ })
        GCard(corner = 24.dp, padding = PaddingValues(14.dp)) { MonthGridView(ms, me) }
        if (HabitStore.habits.isNotEmpty()) HabitsSummary()
        if (PProfile.isFemale) {
            GCard(corner = 24.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("أيام العذر"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
                    Txt(L("{0} يوم «معذورة»", Lang.num(PProfile.excusedCount(allDays(ms, me)))), size = 14.sp, weight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                ExcuseInline()
                Spacer(Modifier.height(8.dp))
                Txt(L("الأيام المسجّلة لا تدخل في عدّ الصلوات ولا في مؤشر الالتزام."), size = 11.sp, color = t.fg.copy(alpha = 0.65f))
            }
        }
        if (days.isEmpty()) {
            GCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = PaddingValues(30.dp)) { Txt(L("ما فيه أيام مسجّلة في هذا الشهر"), Modifier.fillMaxWidth(), align = TextAlign.Center) }
        } else {
            val total = PStore.fardStats(days)
            GCard(corner = 24.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("الفرائض"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
                    Txt(L("{0} من {1}", Lang.num(total.first), Lang.num(total.second)), size = 14.sp, weight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                for (p in PSalah.five) { val s = PStore.fardStats(days, p); StatBar(p.title, s.first, s.second, t.accent); Spacer(Modifier.height(12.dp)) }
            }
            GCard(corner = 24.dp) {
                Txt(L("السنن والنوافل"), size = 17.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                for (s in PSunnah.entries) { StatBar(s.title, days.count { PStore.sunnahDone(s, it) }, days.size, t.accent.copy(alpha = 0.8f)); Spacer(Modifier.height(12.dp)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigStat(Lang.num(days.count { PStore.fasted(it) }), L("أيام صيام تطوع"), Modifier.weight(1f), 80)
                BigStat(Lang.num(days.count { PStore.adhkarDone("sabah", it) }), L("أذكار الصباح"), Modifier.weight(1f), 80)
                BigStat(Lang.num(days.count { PStore.adhkarDone("masa", it) }), L("أذكار المساء"), Modifier.weight(1f), 80)
            }
            PCommitment.month(anchor)?.let { c ->
                GCard(corner = 22.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(L("مؤشر الالتزام"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
                        Txt(L("{0}٪ · {1}", Lang.num(c.percent), c.label), size = 17.sp, weight = FontWeight.Bold, color = t.accent)
                    }
                }
            }
        }
    }
}

fun allDays(s: Long, e: Long): List<Long> { val out = ArrayList<Long>(); var d = PDay.start(s); val end = minOf(e, System.currentTimeMillis()); while (d <= end) { out += d; d = PDay.start(PDay.add(d, 1)) }; return out }

@Composable
fun StatBar(title: String, n: Int, total: Int, color: Color) {
    val t = tt()
    val p = if (total == 0) 0f else n.toFloat() / total
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt(title, Modifier.width(86.dp), size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
        BoxWithConstraints(Modifier.weight(1f).height(12.dp).clip(CircleShape).background(t.fg.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxHeight().width(maxOf(8.dp, maxWidth * p)).clip(CircleShape).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color))))
        }
        Txt("${Lang.num(n)}/${Lang.num(total)}", Modifier.width(58.dp), size = 13.sp, weight = FontWeight.SemiBold, align = TextAlign.End, maxLines = 1)
    }
}

/** v3.3 month view: one cell per day (prayers prayed, «م» = معذورة, green dot = morning+evening adhkar). */
@Composable
fun MonthGridView(ms: Long, me: Long) {
    val t = tt()
    val cal = Calendar.getInstance()
    val fw = cal.firstDayOfWeek
    val count = allDaysUntil(ms, me).size
    val lead = (PDay.weekday(ms) - fw + 7) % 7
    val today = PDay.today()
    val names = runCatching { android.icu.text.DateFormatSymbols(android.icu.util.ULocale.forLocale(Lang.locale)).getWeekdays(android.icu.text.DateFormatSymbols.STANDALONE, android.icu.text.DateFormatSymbols.NARROW) }.getOrNull()
    val order = (0 until 7).map { names?.getOrNull(((fw - 1 + it) % 7) + 1) ?: "" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { order.forEach { Txt(it, Modifier.weight(1f), size = 11.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.6f), align = TextAlign.Center) } }
        val cells = lead + count
        for (r in 0 until (cells + 6) / 7) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (c in 0 until 7) { val i = r * 7 + c
                if (i < lead || i >= cells) Spacer(Modifier.weight(1f).height(38.dp)) else DayCell(PDay.add(ms, i - lead), today, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(t.accent, L("٥/٥")); Legend(t.accent.copy(alpha = 0.45f), L("ناقص"))
            if (PProfile.isFemale) Legend(Color(0xFFFF2D92).copy(alpha = 0.55f), L("معذورة"))
            Legend(Color(0xFF34C759), L("أذكار ✓"), dot = true)
        }
    }
}

private fun allDaysUntil(s: Long, e: Long): List<Long> { val out = ArrayList<Long>(); var d = PDay.start(s); while (d <= e) { out += d; d = PDay.start(PDay.add(d, 1)) }; return out }

@Composable
private fun DayCell(day: Long, today: Long, modifier: Modifier) {
    val t = tt()
    val future = day > today
    val ex = PProfile.excused(day)
    val c = PStore.prayedCount(day)
    val adhkar = PStore.adhkarDone("sabah", day) && PStore.adhkarDone("masa", day)
    val fill = if (future) t.fg.copy(alpha = 0.04f) else if (ex) Color(0xFFFF2D92).copy(alpha = 0.55f) else if (c == 0) t.fg.copy(alpha = 0.08f) else t.accent.copy(alpha = 0.25f + 0.75f * c / 5f)
    Box(modifier.height(38.dp).alpha(if (future) 0.5f else 1f).clip(RoundedCornerShape(8.dp)).background(fill)
        .border(1.5.dp, if (day == today) t.fg.copy(alpha = 0.8f) else Color.Transparent, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(Lang.num(Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH)), size = 12.sp, weight = FontWeight.Bold, lineHeight = 13.sp)
            Txt(if (ex) (if (Lang.isArabic) "م" else "—") else if (future || c == 0) " " else Lang.num(c), size = 9.sp, weight = FontWeight.SemiBold, lineHeight = 10.sp, color = t.fg.copy(alpha = 0.8f))
        }
        if (adhkar && !future) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).clip(CircleShape).background(Color(0xFF34C759)))
    }
}

@Composable
private fun Legend(c: Color, text: String, dot: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(if (dot) 7.dp else 12.dp).clip(if (dot) CircleShape else RoundedCornerShape(3.dp)).background(c))
        Txt(text, size = 11.sp, color = tt().fg.copy(alpha = 0.8f))
    }
}

/** Start / end the current period right from the report. */
@Composable
fun ExcuseInline() {
    Prefs.watch()
    val o = PProfile.ongoing
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (o != null) {
            Txt(L("{0} مستمر منذ {1}", o.title, PHijri.string(o.start, year = false)), size = 14.sp, weight = FontWeight.SemiBold)
            PrimaryButton(L("انتهت اليوم"), { PProfile.endOngoing(System.currentTimeMillis()) })
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(L("بدأ الحيض اليوم"), { PProfile.start("haid", System.currentTimeMillis()) }, Modifier.weight(1f))
            SecondaryButton(L("بدأ النفاس اليوم"), { PProfile.start("nifas", System.currentTimeMillis()) }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(L("فترة سابقة"), { openAddExcuse() }, Modifier.weight(1f), icon = "plus")
            SecondaryButton(L("السجل"), { Nav.push("profile") }, Modifier.weight(1f), icon = "list.bullet")
        }
    }
}

/* ------------------------------------------------------------------ تقدّمي */

@Composable
fun ProgressMain() {
    Prefs.watch()
    val t = tt()
    val now = System.currentTimeMillis()
    val c = PCommitment.month(now)
    val prev = PCommitment.month(Calendar.getInstance().apply { add(Calendar.MONTH, -1) }.timeInMillis)
    Screen(L("تقدّمي"), icon = "gauge.with.dots.needle.67percent", iconColor = "green") {
        GCard(corner = 28.dp, padding = PaddingValues(18.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Txt(L("مؤشر الالتزام · {0}", PMonthName.of(now)), size = 17.sp, weight = FontWeight.Bold, align = TextAlign.Center)
                ProgressRing((c?.score ?: 0.0).toFloat(), size = 210.dp, stroke = 18.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("${Lang.num(c?.percent ?: 0)}${Lang.pct}", size = 50.sp, weight = FontWeight.Black)
                        Txt(c?.label ?: L("ابدأ اليوم"), size = 17.sp, weight = FontWeight.Bold, color = t.accent)
                    }
                }
                if (c != null && prev != null) {
                    val diff = c.percent - prev.percent
                    Txt(if (diff == 0) L("نفس الشهر الماضي") else if (diff > 0) L("▲ {0}٪ عن الشهر الماضي", Lang.num(diff)) else L("▼ {0}٪ عن الشهر الماضي", Lang.num(-diff)),
                        size = 14.sp, weight = FontWeight.SemiBold, color = if (diff >= 0) Color(0xFF34C759) else Color(0xFFFF9500))
                }
                if (c != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Part(L("الفرائض"), c.fard, L("٦٠٪")); Part(L("السنن"), c.sunnah, L("٢٠٪"))
                        Part(L("صيام التطوع"), c.fasting, L("١٠٪")); Part(L("أذكار الصباح والمساء"), c.adhkar, L("١٠٪"))
                    }
                    Txt(L("صيام التطوع محسوب من هدف {0} أيام في الشهر.", Lang.num(PCommitment.fastingTarget)), size = 11.sp, color = t.fg.copy(alpha = 0.6f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("🔥 ${Lang.num(PStore.fullStreak())}", L("أيام صلاة كاملة متتالية"), Modifier.weight(1f), 84)
            BigStat(Lang.num(Prefs.int("tsb.total")), L("تسبيحة في المسبحة"), Modifier.weight(1f), 84)
        }
        GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
            Txt(L("عدّادات الإقلاع"), size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            val items = runCatching { QuitApi.widgetItems() }.getOrDefault(emptyList())
            when {
                items == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { PIcon("lock.fill", t.fg.copy(alpha = 0.7f), 16.dp); Txt(L("مقفلة — افتحها من قسم العدّادات"), color = t.fg.copy(alpha = 0.7f)) }
                items.isEmpty() -> Txt(L("ما فيه عدّادات بعد"), color = t.fg.copy(alpha = 0.7f))
                else -> items.forEach { q ->
                    val d = ((now - q.start) / 86_400_000L).toInt().coerceAtLeast(0)
                    Row(Modifier.fillMaxWidth()) {
                        Txt(q.name, Modifier.weight(1f), size = 15.sp, weight = FontWeight.Bold)
                        Txt(L("{0} / {1} يوم", Lang.num(d), Lang.num(q.goalDays)))
                    }
                    ProgressBar(if (q.goalDays <= 0) 0f else (d.toFloat() / q.goalDays).coerceIn(0f, 1f), Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp))
                }
            }
        }
        PrimaryButton(L("التقرير الشهري التفصيلي"), { Nav.push("report") }, Modifier.fillMaxWidth().height(48.dp), icon = "chart.bar.fill")
    }
}

@Composable
private fun Part(title: String, v: Double, w: String) {
    val t = tt()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(title, size = 14.sp, weight = FontWeight.Bold); Spacer(Modifier.width(6.dp))
            Txt(L("(الوزن {0})", w), Modifier.weight(1f), size = 11.sp, color = t.fg.copy(alpha = 0.6f))
            Txt("${Lang.num(Math.round(v * 100))}${Lang.pct}", size = 14.sp, weight = FontWeight.Bold)
        }
        ProgressBar(v.toFloat().coerceIn(0f, 1f), Modifier.fillMaxWidth())
    }
}

/* ------------------------------------------------------------------ voluntary fasting (Hijri calendar) */

@Composable
fun FastingMain() {
    Prefs.watch()
    val t = tt()
    var offset by remember { mutableIntStateOf(0) }
    val days = remember(offset, Lang.current) { PHijri.monthDays(offset) }
    val first = days.first()
    val lead = PDay.weekday(first) - 1 // Sunday first
    val today = PDay.today()
    val gf = java.text.SimpleDateFormat("d", Lang.numberLocale())
    Screen(L("الصيام التطوعي"), icon = "calendar", iconColor = "amber") {
        MonthHeader(PHijri.format(first, "MMMM y") + L(" هـ"), L("صمت {0} يوم", Lang.num(days.count { PStore.fasted(it) })), true, { offset-- }, { offset++ })
        GCard(corner = 24.dp, padding = PaddingValues(12.dp)) {
            val heads = listOf(L("أحد"), L("إثنين"), L("ثلاثاء"), L("أربعاء"), L("خميس"), L("جمعة"), L("سبت"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { heads.forEach { Txt(it, Modifier.weight(1f), size = 10.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.7f), align = TextAlign.Center, maxLines = 1) } }
            Spacer(Modifier.height(6.dp))
            val cells = lead + days.size
            for (r in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until 7) { val i = r * 7 + c
                        if (i < lead || i >= cells) Spacer(Modifier.weight(1f).height(54.dp)) else {
                            val day = days[i - lead]; val tags = PFastTag.tags(day); val fasted = PStore.fasted(day); val future = day > today; val isToday = day == today
                            Box(Modifier.weight(1f).height(54.dp).alpha(if (future) 0.55f else 1f).clip(RoundedCornerShape(12.dp)).background(if (fasted) t.accent else Color.Transparent)
                                .border(2.dp, if (isToday) t.accent else Color.Transparent, RoundedCornerShape(12.dp))
                                .then(clickMod({ if (!future) { PStore.toggleFast(day); Haptics.tick() } })), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Txt(Lang.num(i - lead + 1), size = 16.sp, weight = FontWeight.Black, color = if (fasted) t.onAccent else t.fg, lineHeight = 17.sp)
                                    Txt(gf.format(Date(day)), size = 9.sp, weight = FontWeight.SemiBold, color = (if (fasted) t.onAccent else t.fg).copy(alpha = 0.6f), lineHeight = 10.sp)
                                    Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        tags.take(3).forEach { tg -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color(tg.color))) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        GCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Txt(L("دليل الألوان"), size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            listOf(PFastTag.monThu, PFastTag.white, PFastTag.arafah, PFastTag.ashura, PFastTag.shawwal, PFastTag.ramadan, PFastTag.eid).forEach { tg ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(tg.color)))
                    Txt(if (tg == PFastTag.ashura) L("تاسوعاء وعاشوراء") else tg.title, size = 14.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Txt(L("اضغط على اليوم لتسجيل صيامه."), size = 12.sp, color = t.fg.copy(alpha = 0.6f))
        }
        GCard(corner = 22.dp, padding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)) {
            ToggleRow(L("ذكّرني مساء اليوم السابق"), PStore.fastReminders, { PStore.fastReminders = it }, icon = "bell.fill", iconColor = "indigo")
        }
    }
}
