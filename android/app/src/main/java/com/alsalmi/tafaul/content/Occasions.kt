package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar

// W3 Content — «المناسبات» (port of Shared/Occasions.swift + App/OccasionsView.swift), Umm al-Qura calendar.

enum class CtOccasion(val month: Int, val day: Int, val emoji: String) {
    ramadan(9, 1, "🌙"), fitr(10, 1, "🎉"), arafah(12, 9, "⛰️"), adha(12, 10, "🐑"), ashura(1, 10, "📿"), newYear(1, 1, "🌙");
    val title: String get() = when (this) {
        ramadan -> L("رمضان"); fitr -> L("عيد الفطر"); arafah -> L("يوم عرفة"); adha -> L("عيد الأضحى"); ashura -> L("عاشوراء"); newYear -> L("رأس السنة الهجرية")
    }
    /** Start (local midnight) of the next occurrence; today's occasion stays current all day. */
    fun date(now: Long = System.currentTimeMillis()): Long? {
        val today = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val y = CtHijri.cal(now).get(android.icu.util.Calendar.YEAR)
        for (yy in y..y + 1) {
            val h = CtHijri.cal(now)
            h.clear(); h.set(android.icu.util.Calendar.ERA, 0); h.set(yy, month - 1, day, 12, 0, 0)
            val g = Calendar.getInstance().apply { timeInMillis = h.timeInMillis; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            if (g >= today) return g
        }
        return null
    }
    companion object {
        val note: String get() = L("حسب تقويم أم القرى، وقد يختلف يوم أو يومين حسب رؤية الهلال")
        fun upcoming(now: Long = System.currentTimeMillis()): List<Pair<CtOccasion, Long>> =
            entries.mapNotNull { o -> o.date(now)?.let { o to it } }.sortedBy { it.second }
        /** (days, hours) left; null when the day has arrived. */
        fun left(d: Long, now: Long = System.currentTimeMillis()): Pair<Int, Int>? {
            val s = (d - now) / 1000.0
            if (s <= 0) return null
            return (s / 86400).toInt() to ((s % 86400) / 3600).toInt()
        }
        fun countdown(d: Long, now: Long = System.currentTimeMillis()): String {
            val (dd, hh) = left(d, now) ?: return L("اليوم 🎉")
            if (dd == 0) return L("بعد {0} ساعة", Lang.num(hh))
            return L("بعد {0} يوم و{1} ساعة", Lang.num(dd), Lang.num(hh))
        }
        fun gregorian(d: Long): String = java.text.SimpleDateFormat("EEEE d MMMM y", Lang.numberLocale()).apply { calendar = java.util.GregorianCalendar() }.format(java.util.Date(d))
    }
}

@Composable
fun CtOccasionsBody() {
    Prefs.watch()
    val t = tt()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val list = remember(now / 60_000) { CtOccasion.upcoming(now) }
    Screen(L("المناسبات"), icon = "calendar.badge.clock", iconColor = "amber") {
        list.forEachIndexed { i, (o, d) ->
            val first = i == 0
            val l = CtOccasion.left(d, now)
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(if (first) 18.dp else 14.dp), corner = 24.dp, tint = if (first) t.accent else null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(if (first) 64.dp else 52.dp).clip(CircleShape).background(if (first) t.accent.copy(alpha = 0.35f) else t.soft), contentAlignment = Alignment.Center) {
                        Txt(o.emoji, size = if (first) 34.sp else 27.sp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Txt(o.title, size = if (first) 21.sp else 17.sp, weight = FontWeight.ExtraBold)
                        Txt(CtHijri.string(d), size = 13.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.85f))
                        Txt(CtOccasion.gregorian(d), size = 12.sp, color = t.fg.copy(alpha = 0.65f))
                    }
                    Column(Modifier.widthIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (l != null) {
                            Txt(Lang.num(l.first), size = if (first) 32.sp else 24.sp, weight = FontWeight.ExtraBold)
                            Txt(L("يوم"), size = 12.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.75f))
                            Txt(L("{0} س", Lang.num(l.second)), size = 11.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.6f))
                        } else Txt(L("اليوم"), size = 20.sp, weight = FontWeight.ExtraBold, color = t.accent)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            ThemedGlyph("moon.circle", "violet", 16.dp); Spacer(Modifier.width(6.dp))
            Txt(CtOccasion.note, size = 12.sp, color = t.fg.copy(alpha = 0.7f), align = TextAlign.Center)
        }
    }
}
