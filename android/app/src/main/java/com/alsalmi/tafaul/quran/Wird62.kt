package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// v5.0 (vc62) — «الورد اليومي»: N pages a day, a daily reminder at the chosen time, opens the Mushaf on the page where the
// reader stopped, progress ring on Home. A page counts when the reader swipes on from it (as «ختمتي» does).

object WirdFeatures { val on get() = Remote.flag("wird_enabled", true) }
object WirdTest { var pick: ((Int) -> Unit)? = null }

object Wird {
    const val NOTIF_ID = "wird.rem"
    val isSet get() = Prefs.bool("wird.set")
    var pages: Int
        get() = Prefs.int("wird.pages", 2).coerceIn(1, 60)
        set(v) { Prefs.setInt("wird.pages", v.coerceIn(1, 60)); plan() }
    var remOn: Boolean
        get() = Prefs.bool("wird.rem", true)
        set(v) { Prefs.setBool("wird.rem", v); plan() }
    val hour get() = Prefs.int("wird.h", 20)
    val minute get() = Prefs.int("wird.m", 0)
    fun setTime(h: Int, m: Int) { Prefs.setInt("wird.h", h); Prefs.setInt("wird.m", m); plan() }
    /** The page where the reader stopped (1…604). */
    val pos: Int get() = Prefs.int("wird.pos", 0).takeIf { it in 1..MushafPages.count } ?: (MushafMarks.last.value?.let { MushafPages.page(it) } ?: 1)

    private fun today(now: Long = System.currentTimeMillis()) = CtDay.of(now)
    private fun roll(now: Long = System.currentTimeMillis()) { val d = today(now); if (Prefs.str("wird.day") != d) { Prefs.setStr("wird.day", d); Prefs.setIntList("wird.read", emptyList()) } }
    fun readToday(now: Long = System.currentTimeMillis()): Int { roll(now); return Prefs.intList("wird.read").size }
    fun progress(now: Long = System.currentTimeMillis()) = (readToday(now).toFloat() / pages).coerceIn(0f, 1f)
    fun metToday(now: Long = System.currentTimeMillis()) = readToday(now) >= pages
    val streak: Int get() {
        val last = Prefs.str("wird.met") ?: return 0
        val y = CtDay.of(System.currentTimeMillis() - 86_400_000L)
        return if (last == today() || last == y) Prefs.int("wird.streak") else 0
    }

    fun start(pagesPerDay: Int, from: Int? = null) {
        Prefs.setInt("wird.pages", pagesPerDay.coerceIn(1, 60)); Prefs.setBool("wird.set", true)
        Prefs.setInt("wird.pos", (from ?: pos).coerceIn(1, MushafPages.count)); plan()
    }
    fun stopWird() { Prefs.setBool("wird.set", false); plan() }

    /** Called by the paged reader on every page change (old = the page just left). */
    fun onPage(p: Int, old: Int, now: Long = System.currentTimeMillis()) {
        if (!isSet || !WirdFeatures.on) return
        Prefs.setInt("wird.pos", p)
        if (old > 0 && p == old + 1) markRead(old, now)
    }
    fun markRead(p: Int, now: Long = System.currentTimeMillis()) {
        roll(now)
        val l = Prefs.intList("wird.read")
        if (p in l) return
        val wasMet = l.size >= pages
        Prefs.setIntList("wird.read", l + p)
        if (!wasMet && l.size + 1 >= pages) {
            val d = today(now); val y = CtDay.of(now - 86_400_000L)
            val last = Prefs.str("wird.met")
            Prefs.setInt("wird.streak", if (last == y) Prefs.int("wird.streak") + 1 else if (last == d) Prefs.int("wird.streak") else 1)
            Prefs.setStr("wird.met", d)
            runCatching { Haptics.tick(strong = true) }
        }
    }
    /** Days to finish the whole Mushaf at this pace. */
    fun daysToKhatma(pp: Int = pages) = (MushafPages.count + pp - 1) / pp

    fun plan() {
        if (!App.ready) return
        runCatching {
            if (WirdFeatures.on && isSet && remOn) Reminders.daily(NOTIF_ID, hour, minute, L("وردك اليومي"), body(), "wird", "go")
            else if (Reminders.has(NOTIF_ID)) Reminders.cancel(NOTIF_ID)
        }
    }
    fun body() = L("{0} صفحات اليوم، تكمل من صفحة {1}", Lang.num(pages), Lang.num(pos))
    fun fresh(sp: Reminders.Spec): Reminders.Spec = sp.copy(title = L("وردك اليومي"), body = body())
    /** Today's pages already read → the reminder stays quiet today. */
    fun skipNow() = isSet && metToday()
}

/** Route "wird" (arg "go" = straight to the Mushaf on the stop page, from the reminder). */
@Composable
fun WirdScreen(r: Route) {
    if (r.arg == "go" && Wird.isSet) {
        LaunchedEffect(Unit) { val st = Nav.stack(); if (st.isNotEmpty()) st[st.lastIndex] = Route("mushaf", "page=" + Wird.pos) }
        return
    }
    val t = tt()
    Prefs.watch()
    MushafMarks.ensure()
    Screen(L("الورد اليومي"), icon = "book-bookmark", iconColor = "green") {
        if (Wird.isSet) {
            GCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProgressRing(Wird.progress(), size = 150.dp, stroke = 14.dp, color = Color(0xFF34C759)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(Lang.num(minOf(Wird.readToday(), Wird.pages)) + " / " + Lang.num(Wird.pages), size = 30.sp, weight = FontWeight.Black)
                            Txt(L("صفحات اليوم"), size = 13.sp, color = t.sub)
                        }
                    }
                    if (Wird.metToday()) Txt(L("أتممت وردك اليوم ✅"), size = 16.sp, weight = FontWeight.Bold, color = Color(0xFF34C759))
                    if (Wird.streak > 0) Txt(L("🔥 {0} أيام متتالية", Lang.num(Wird.streak)), size = 14.sp, weight = FontWeight.SemiBold, color = Color(0xFFF2994A))
                    PrimaryButton(L("تابع من صفحة {0}", Lang.num(Wird.pos)), { Nav.push("mushaf", "page=" + Wird.pos) }, Modifier.fillMaxWidth(), icon = "book-open")
                    Txt(L("تنقلب الصفحة = تُحسب من وردك"), size = 12.sp, color = t.sub, align = TextAlign.Center)
                }
            }
        } else {
            GCard(Modifier.fillMaxWidth()) {
                Txt(L("حدّد كم صفحة تقرأ كل يوم، ونذكّرك بالوقت اللي تختاره، ونفتح لك المصحف على الصفحة اللي وقفت عندها."), size = 15.sp)
            }
        }
        SectionTitle(L("كم صفحة باليوم؟"), icon = "book-open", color = "green")
        GCard(Modifier.fillMaxWidth()) {
            var pp by remember { mutableIntStateOf(Wird.pages) }
            WirdTest.pick = { pp = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (v in listOf(1, 2, 4, 5, 10, 20)) Pill(Lang.num(v), selected = pp == v, onClick = { pp = v; if (Wird.isSet) Wird.pages = v }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(L("صفحات"), Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold)
                Stepper(pp, { pp = it; if (Wird.isSet) Wird.pages = it }, 1..60)
            }
            Txt(L("بهذا تختم القرآن في {0} يوم تقريبًا", Lang.num(Wird.daysToKhatma(pp))), size = 13.sp, color = t.sub)
            if (!Wird.isSet) {
                Spacer(Modifier.height(10.dp))
                PrimaryButton(L("ابدأ الورد من صفحة {0}", Lang.num(Wird.pos)), { Wird.start(pp) }, Modifier.fillMaxWidth(), icon = "check")
            }
        }
        if (Wird.isSet) {
            SectionTitle(L("التذكير"), icon = "bell", color = "orange")
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(6.dp)) {
                ToggleRow(L("ذكّرني بوردي كل يوم"), Wird.remOn, { Wird.remOn = it }, icon = "bell", iconColor = "orange")
                TimeRow(L("وقت التذكير"), Wird.hour, Wird.minute, { h, m -> Wird.setTime(h, m) }, enabled = Wird.remOn)
            }
            SecondaryButton(L("إيقاف الورد"), { Wird.stopWird() }, Modifier.fillMaxWidth(), icon = "x")
        }
    }
}

/** Home card (only once a wird is set). */
@Composable
fun WirdCard() {
    if (!WirdFeatures.on || !Wird.isSet) return
    val t = tt()
    Prefs.watch()
    GCard(Modifier.fillMaxWidth(), onClick = { Nav.go("wird") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(Wird.progress(), size = 62.dp, stroke = 7.dp, color = Color(0xFF34C759)) {
                Txt(Lang.num(minOf(Wird.readToday(), Wird.pages)) + "/" + Lang.num(Wird.pages), size = 13.sp, weight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(L("الورد اليومي"), size = 13.sp, weight = FontWeight.SemiBold, color = t.sub)
                Txt(if (Wird.metToday()) L("أتممت وردك اليوم ✅") else L("باقي {0} صفحات", Lang.num(Wird.pages - Wird.readToday())), size = 16.sp, weight = FontWeight.Bold)
                Txt(L("تكمل من صفحة {0}", Lang.num(Wird.pos)), size = 12.sp, color = t.sub)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF34C759)).then(clickMod({ Nav.go("mushaf", "page=" + Wird.pos) })).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Txt(L("تابع"), size = 14.sp, weight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
