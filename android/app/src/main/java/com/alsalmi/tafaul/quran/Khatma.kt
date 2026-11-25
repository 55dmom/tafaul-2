package com.alsalmi.tafaul

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Port of iOS App/Khatma41.swift «ختمتي»: a khatma planner over the 604 Madani pages (MushafPages).
// Saved on this phone only: FileStore "quran/khatma.json" (same JSON shape as iOS khatma.json; never synced — the account
// sync is "server wins" per key, which would roll reading progress back). Reminder: Prefs "khatma.remOn" / "khatma.rem"
// (seconds since 2001-01-01 like iOS timeIntervalSinceReferenceDate; not synced).

class KhatmaPlan(var id: String, var start: Double, var days: Int, var portions: List<List<Int>>, var read: List<Int>, var created: Double, var finished: Double?) {
    fun json(): JSONObject = JSONObject().put("id", id).put("start", start).put("days", days)
        .put("portions", JSONArray(portions.map { JSONArray(it) })).put("read", JSONArray(read)).put("created", created).apply { if (finished != null) put("finished", finished) }
    companion object {
        fun of(o: JSONObject) = KhatmaPlan(o.getString("id"), o.getDouble("start"), o.getInt("days"),
            o.getJSONArray("portions").let { a -> List(a.length()) { i -> a.getJSONArray(i).let { q -> List(q.length()) { q.getInt(it) } } } },
            o.optJSONArray("read")?.let { a -> List(a.length()) { a.getInt(it) } } ?: emptyList(), o.optDouble("created", 0.0),
            if (o.has("finished") && !o.isNull("finished")) o.getDouble("finished") else null)
    }
}

class KhatmaDone(val id: String, val start: Double, val end: Double, val days: Int) {
    fun json(): JSONObject = JSONObject().put("id", id).put("start", start).put("end", end).put("days", days)
    companion object { fun of(o: JSONObject) = KhatmaDone(o.getString("id"), o.getDouble("start"), o.getDouble("end"), o.getInt("days")) }
}

object Khatma {
    const val pages = MushafPages.count
    val presets = listOf(7, 10, 15, 30, 60)
    private const val FILE = "quran/khatma.json"
    private const val REF = 978307200.0   // 2001-01-01 in Unix seconds (iOS reference date)

    var plan: KhatmaPlan? = null; private set
    var history: List<KhatmaDone> = emptyList(); private set
    private var readSet = HashSet<Int>()
    private var loaded = false
    /** Compose state: bumped on every change. */
    val version = mutableIntStateOf(0)
    /** Tests can move the clock (epoch millis). */
    var now: () -> Long = { System.currentTimeMillis() }

    @Composable fun watch(): Int { ensure(); return version.intValue }

    fun ensure() {
        if (loaded) return; loaded = true
        runCatching {
            val o = JSONObject(FileStore.read(FILE) ?: return@runCatching)
            plan = o.optJSONObject("plan")?.let { KhatmaPlan.of(it) }
            history = o.optJSONArray("history")?.let { a -> List(a.length()) { KhatmaDone.of(a.getJSONObject(it)) } } ?: emptyList()
        }
        readSet = HashSet(plan?.read ?: emptyList())
    }
    /** For tests / a settings restore. */
    fun reload() { loaded = false; plan = null; history = emptyList(); ensure(); version.intValue++ }

    private fun save() {
        FileStore.write(FILE, JSONObject().put("plan", plan?.json() ?: JSONObject.NULL).put("history", JSONArray(history.map { it.json() })).toString())
        version.intValue++
    }

    // ---- reminder (default off, 20:00)
    var remindOn: Boolean
        get() = Prefs.bool("khatma.remOn", false)
        set(v) { Prefs.setBool("khatma.remOn", v); replan() }
    /** (hour, minute) of the daily reminder. */
    var remindAt: Pair<Int, Int>
        get() {
            if (!Prefs.has("khatma.rem")) return 20 to 0
            val d = java.time.LocalDateTime.ofInstant(Instant.ofEpochMilli(((Prefs.double("khatma.rem") + REF) * 1000).toLong()), ZoneId.systemDefault())
            return d.hour to d.minute
        }
        set(v) {
            val dt = LocalDate.now().atTime(v.first, v.second).atZone(ZoneId.systemDefault()).toEpochSecond().toDouble()
            Prefs.setDouble("khatma.rem", dt - REF); replan()
        }
    fun replan() {
        ensure()
        if (remindOn && active) { val (h, m) = remindAt; Reminders.daily("khatma.daily", h, m, L("ختمتي 📖"), L("حان ورد ختمتك اليوم 📖"), route = "khatma") }
        else Reminders.cancel("khatma.daily")
    }

    // ---- splitting
    /** Pages lo…hi split into n daily portions as evenly as possible (the first days take the extra page). */
    fun split(n0: Int, lo: Int = 1, hi: Int = pages): List<List<Int>> {
        val n = maxOf(1, n0); val total = maxOf(0, hi - lo + 1)
        val base = total / n; val extra = total % n
        val out = ArrayList<List<Int>>(); var p = lo
        for (i in 0 until n) { val c = base + if (i < extra) 1 else 0; if (c == 0) { out.add(emptyList()); continue }; out.add(listOf(p, p + c - 1)); p += c }
        return out
    }

    private fun zone() = ZoneId.systemDefault()
    private fun today(): LocalDate = Instant.ofEpochMilli(now()).atZone(zone()).toLocalDate()
    private fun dayOf(sec: Double): LocalDate = Instant.ofEpochMilli((sec * 1000).toLong()).atZone(zone()).toLocalDate()
    private fun midnight(d: LocalDate): Double = d.atStartOfDay(zone()).toEpochSecond().toDouble()

    // ---- actions
    fun start(days: Int, from: LocalDate) {
        ensure()
        val n = days.coerceIn(1, 365)
        plan = KhatmaPlan(java.util.UUID.randomUUID().toString().lowercase(), midnight(from), n, split(n), emptyList(), now() / 1000.0, null)
        readSet = HashSet(); save(); replan()
    }
    /** Ends the current plan without finishing it (kept out of the history). */
    fun cancel() { ensure(); plan = null; readSet = HashSet(); save(); replan() }
    /** After «مبارك»: back to the setup screen. The finished khatma stays in the history. */
    fun clearFinished() { ensure(); if (plan?.finished == null) return; plan = null; readSet = HashSet(); save() }

    val active: Boolean get() { ensure(); return plan != null && plan?.finished == null }

    /** Swiping past a page in the paged Mushaf. Returns true when this completed the khatma. */
    fun markRead(p: Int): Boolean = markRead(listOf(p))
    fun markRead(ps: List<Int>): Boolean {
        ensure()
        val pl = plan ?: return false
        if (pl.finished != null) return false
        val add = ps.filter { it in 1..pages && it !in readSet }
        if (add.isEmpty()) return false
        readSet.addAll(add)
        pl.read = readSet.sorted()
        var done = false
        if (readSet.size >= pages) {
            val nowS = now() / 1000.0
            pl.finished = nowS
            val used = maxOf(1, ChronoUnit.DAYS.between(dayOf(pl.start), today()).toInt() + 1)
            history = listOf(KhatmaDone(pl.id, pl.start, nowS, used)) + history
            done = true
        }
        save()
        if (done) {
            replan()
            Celebrate.fire(L("مبارك ختم القرآن 🎉"), L("أتممت ختمتك في {0} يوم", Mushaf.ar(history.firstOrNull()?.days ?: 1)), withReward = false)
        }
        return done
    }

    /** «أتممت ورد اليوم»: every page due up to today (including any catch-up) is marked as read. */
    fun completeToday(): Boolean {
        val s = status() ?: return false
        Haptics.tick()
        return markRead(if (s.duePages.isEmpty()) s.todayPages else s.duePages)
    }

    /** Spreads the unread pages (from the first unread page to the end) over the days left, today included. */
    fun respread() {
        ensure()
        val pl = plan ?: return
        if (pl.finished != null) return
        val s = status() ?: return
        val p0 = (1..pages).firstOrNull { it !in readSet } ?: return
        val t = maxOf(0, s.dayIndex)
        var left = pl.days - t
        if (left < 1) {
            // past the last day: keep the original daily pace
            val pace = maxOf(1, pages / maxOf(1, pl.days))
            val unread = pages - readSet.size
            left = maxOf(1, kotlin.math.ceil(unread.toDouble() / pace).toInt())
        }
        val portions = ArrayList<List<Int>>()
        for (i in 0 until minOf(t, pl.portions.size)) {
            // past days keep only the part before the first unread page (already read)
            val q = pl.portions[i]
            if (q.size == 2 && q[0] < p0) portions.add(listOf(q[0], minOf(q[1], p0 - 1))) else portions.add(emptyList())
        }
        while (portions.size < t) portions.add(emptyList())
        portions.addAll(split(left, p0, pages))
        pl.portions = portions; pl.days = portions.size
        save(); Haptics.tick(strong = true)
    }

    // ---- status
    class Status(val dayIndex: Int, val days: Int, val todayPortion: List<Int>, val todayPages: List<Int>, val duePages: List<Int>, val behindDays: Int, val readCount: Int, val daysLeft: Int) {
        val progress: Float get() = readCount.toFloat() / pages
        val notStarted: Boolean get() = dayIndex < 0
        val todayDone: Boolean get() = duePages.isEmpty()
    }

    private fun pagesOf(q: List<Int>): List<Int> = if (q.size == 2) (q[0]..q[1]).toList() else emptyList()

    fun status(): Status? {
        ensure()
        val pl = plan ?: return null
        val t = ChronoUnit.DAYS.between(dayOf(pl.start), today()).toInt()
        val ti = t.coerceIn(0, maxOf(pl.portions.size - 1, 0))
        val today = if (pl.portions.isEmpty()) emptyList() else pl.portions[ti]
        var due = ArrayList<Int>(); var behind = 0
        if (t >= 0) {
            val lastDue = if (t >= pl.portions.size) pl.portions.size - 1 else t
            for (i in 0..lastDue) {
                val un = pagesOf(pl.portions[i]).filter { it !in readSet }
                due.addAll(un)
                if (i < t && un.isNotEmpty()) behind++
            }
            // the plan's days are over: everything unread is due today
            if (t >= pl.portions.size) due = ArrayList((1..pages).filter { it !in readSet })
        }
        return Status(t, pl.days, today, pagesOf(today), due, behind, readSet.size, maxOf(0, pl.days - maxOf(t, 0)))
    }

    fun isRead(p: Int): Boolean { ensure(); return p in readSet }

    /** Where «ورد اليوم» opens: the first unread page due today, else today's first page, else the first unread page. */
    val wirdPage: Int get() {
        val s = status() ?: return 1
        s.duePages.minOrNull()?.let { return it }
        if (s.notStarted) plan?.portions?.firstOrNull { it.size == 2 }?.first()?.let { return it }
        s.todayPages.firstOrNull { it !in readSet }?.let { return it }
        return (1..pages).firstOrNull { it !in readSet } ?: 1
    }

    // ---- text
    fun suras(lo: Int, hi: Int): String {
        val a = MushafData.locate(MushafPages.range(lo).first).first
        val b = MushafData.locate(MushafPages.range(hi).last).first
        return if (a == b) Mushaf.surahName(a) else Mushaf.surahName(a) + " – " + Mushaf.surahName(b)
    }
    /** «ص ٨١ – ١٠١» */
    fun pagesText(q: List<Int>): String = if (q.size != 2) L("لا ورد") else if (q[0] == q[1]) L("ص {0}", Mushaf.ar(q[0])) else L("ص {0} – {1}", Mushaf.ar(q[0]), Mushaf.ar(q[1]))
    /** «اليوم ٥: ص ٨١ – ١٠١» */
    fun dayText(i: Int, q: List<Int>): String = L("اليوم {0}: {1}", Mushaf.ar(i + 1), pagesText(q))
    fun behindText(s: Status): String {
        val n = s.duePages.size
        return when (s.behindDays) {
            1 -> L("متأخر بيوم — ورد اليوم {0} صفحة لتلحق", Mushaf.ar(n))
            2 -> L("متأخر بيومين — ورد اليوم {0} صفحة لتلحق", Mushaf.ar(n))
            else -> L("متأخر {0} أيام — ورد اليوم {1} صفحة لتلحق", Mushaf.ar(s.behindDays), Mushaf.ar(n))
        }
    }
    fun dateText(d: LocalDate, year: Boolean = false): String =
        java.time.format.DateTimeFormatter.ofPattern(if (year) "d MMMM y" else "EEEE d MMMM", Lang.numberLocale()).withDecimalStyle(java.time.format.DecimalStyle.of(Lang.numberLocale())).format(d)
    fun dateText(sec: Double, year: Boolean = false) = dateText(dayOf(sec), year)
    fun startDate(): LocalDate? = plan?.let { dayOf(it.start) }

    /** Opens the paged Mushaf at page p (page view switched on: progress is counted page by page). */
    fun open(p: Int) { Prefs.setBool("mushaf.paged", true); Nav.push("mushaf", "page=$p") }

    /** iOS HomeView.khatmaLine(). */
    fun homeLine(): String? {
        val pl = plan ?: run { ensure(); plan } ?: return null
        if (pl.finished != null) return L("مبارك ختم القرآن 🎉")
        val s = status() ?: return null
        if (s.behindDays > 0) return L("ورد اليوم {0} صفحة", Mushaf.ar(s.duePages.size))
        if (s.todayDone && !s.notStarted) return L("أتممت ورد اليوم ✅")
        return Mushaf.ar((s.progress * 100).toInt()) + Lang.pct + " · " + pagesText(s.todayPortion)
    }
}

// ================================================================ screens

private val Orange = Color(0xFFF2994A)
private val Green = Color(0xFF34C759)

@Composable
fun KhatmaRing(progress: Float, size: Dp = 92.dp) {
    ProgressRing(progress.coerceIn(0.001f, 1f), size = size, stroke = size * 0.11f) {
        Txt(Mushaf.ar((progress * 100).toInt()) + Lang.pct, size = (size.value * 0.22f).sp, weight = FontWeight.Black)
    }
}

@Composable
fun KhatmaView() {
    Khatma.watch(); Prefs.watch()
    LaunchedEffect(Unit) { MushafData.loadAsync() }
    val pl = Khatma.plan
    Screen(L("ختمتي"), icon = "book-bookmark", iconColor = "green", actions = {
        if (Khatma.active) RoundIconButton("x-circle", {
            Sheets.confirm(L("إنهاء الختمة الحالية؟"), L("يُحذف تقدّمك في هذه الختمة."), L("إنهاء الختمة"), destructive = true) { Khatma.cancel() }
        })
    }) {
        val s = Khatma.status()
        when {
            pl != null && pl.finished != null -> FinishedCard(pl)
            pl != null && s != null -> { ProgressCard(s); TodayCard(s); ReminderCard(); DaysCard(pl, s) }
            else -> SetupCard()
        }
        if (Khatma.history.isNotEmpty()) HistoryCard()
        Txt(L("تُحفظ ختمتك في جهازك. تُحسب الصفحة مقروءة حين تتجاوزها بالسحب في عرض الصفحات، أو حين تضغط «أتممت ورد اليوم»."),
            Modifier.fillMaxWidth().padding(horizontal = 8.dp), size = 12.sp, color = tt().sub, align = TextAlign.Center)
    }
}

/** Setup state (tests may preset it). */
object KhatmaSetup { val days = mutableIntStateOf(30); val custom = mutableStateOf(false); val start = mutableStateOf<LocalDate?>(null) }

@Composable
private fun SetupCard() {
    val t = tt()
    val ctx = LocalContext.current
    val n = KhatmaSetup.days.intValue.coerceIn(1, 365)
    val start = KhatmaSetup.start.value ?: LocalDate.now()
    val perDay = Khatma.pages.toDouble() / n
    GCard(padding = PaddingValues(18.dp), corner = 24.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThemedGlyph("book-bookmark", "green", 34.dp); Spacer(Modifier.width(10.dp))
                Column {
                    Txt(L("خطّط لختم القرآن"), size = 20.sp, weight = FontWeight.Black)
                    Txt(L("اختر عدد الأيام، ونقسم لك صفحات المصحف (٦٠٤) وردًا يوميًا."), size = 14.sp, color = t.sub)
                }
            }
            Txt(L("بكم يوم تختم؟"), size = 17.sp, weight = FontWeight.Bold)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in Khatma.presets) Pill(L("{0} يوم", Mushaf.ar(d)), !KhatmaSetup.custom.value && n == d, { KhatmaSetup.custom.value = false; KhatmaSetup.days.intValue = d })
                Pill(L("مخصص"), KhatmaSetup.custom.value, { KhatmaSetup.custom.value = true })
            }
            if (KhatmaSetup.custom.value) Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(L("عدد الأيام"), Modifier.weight(1f), size = 16.sp)
                Stepper(n, { KhatmaSetup.days.intValue = it.coerceIn(1, 365) }, 1..365)
            }
            ListRow(L("تاريخ البدء"), "calendar", "blue", onClick = {
                DatePickerDialog(ctx, { _, y, m, d -> KhatmaSetup.start.value = LocalDate.of(y, m + 1, d) }, start.year, start.monthValue - 1, start.dayOfMonth).show()
            }, trailing = { Txt(Khatma.dateText(start), size = 15.sp, weight = FontWeight.SemiBold, color = t.accent) })
            val per = if (perDay < 10) String.format(java.util.Locale.US, "%.1f", perDay).replace(".", if (Lang.isArabic) "٫" else ".").let { Lang.digits(it) } else Mushaf.ar(Math.round(perDay).toInt())
            Row(verticalAlignment = Alignment.CenterVertically) { PIcon("book-open", t.sub, 18.dp); Spacer(Modifier.width(6.dp)); Txt(L("≈ {0} صفحة يوميًا", per), size = 14.sp, weight = FontWeight.SemiBold, color = t.sub) }
            ReminderRows()
            PrimaryButton(L("ابدأ الختمة"), { Khatma.start(n, start); Haptics.tick(strong = true) }, Modifier.fillMaxWidth().height(50.dp), icon = "play")
        }
    }
}

@Composable
private fun ReminderRows() {
    ToggleRow(L("تذكير يومي بالورد"), Khatma.remindOn, { Khatma.remindOn = it }, icon = "bell", iconColor = "gold")
    if (Khatma.remindOn) { val (h, m) = Khatma.remindAt; TimeRow(L("الوقت"), h, m, { hh, mm -> Khatma.remindAt = hh to mm }) }
}

@Composable
private fun ProgressCard(s: Khatma.Status) {
    val t = tt()
    GCard(corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KhatmaRing(s.progress)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(L("{0} من {1} صفحة", Mushaf.ar(s.readCount), Mushaf.ar(Khatma.pages)), size = 17.sp, weight = FontWeight.Bold)
                val st = Khatma.startDate()
                if (s.notStarted && st != null) Txt(L("تبدأ الختمة {0}", Khatma.dateText(st)), size = 14.sp, color = t.sub)
                else Txt(L("الأيام المتبقية: {0}", Mushaf.ar(s.daysLeft)), size = 14.sp, color = t.sub)
                ProgressBar(s.progress)
            }
        }
    }
}

@Composable
private fun TodayCard(s: Khatma.Status) {
    val t = tt()
    val ti = s.dayIndex.coerceIn(0, maxOf(s.days - 1, 0))
    GCard(corner = 24.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(L("ورد اليوم"), size = 17.sp, weight = FontWeight.Bold)
            if (s.dayIndex >= s.days) {
                Row(verticalAlignment = Alignment.CenterVertically) { PIcon("clock-countdown", Orange, 18.dp); Spacer(Modifier.width(6.dp)); Txt(L("انتهت أيام الخطة — باقي {0} صفحة", Mushaf.ar(s.duePages.size)), size = 14.sp, weight = FontWeight.SemiBold, color = Orange) }
            } else Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(Khatma.dayText(ti, s.todayPortion), size = 18.sp, weight = FontWeight.Bold)
                if (s.todayPortion.size == 2) Txt(Khatma.suras(s.todayPortion[0], s.todayPortion[1]), size = 14.sp, color = t.sub)
            }
            if (s.behindDays > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) { PIcon("warning-circle", Orange, 18.dp); Spacer(Modifier.width(6.dp)); Txt(Khatma.behindText(s), Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, color = Orange) }
                Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { Khatma.respread() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PIcon("arrows-clockwise", t.accent, 18.dp); Spacer(Modifier.width(6.dp)); Txt(L("أعد توزيع الباقي على الأيام المتبقية"), size = 14.sp, weight = FontWeight.Bold, color = t.accent)
                }
            } else if (s.todayDone && !s.notStarted) {
                Row(verticalAlignment = Alignment.CenterVertically) { PIcon("seal-check", Green, 18.dp); Spacer(Modifier.width(6.dp)); Txt(L("أتممت ورد اليوم ✅"), size = 14.sp, weight = FontWeight.SemiBold, color = Green) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(L("ورد اليوم"), { Khatma.open(Khatma.wirdPage) }, Modifier.weight(1f).height(48.dp), icon = "book-open")
                if (!s.todayDone || s.notStarted) SecondaryButton(L("أتممت ورد اليوم"), { Khatma.completeToday() }, Modifier.weight(1f).height(48.dp), icon = "check")
            }
        }
    }
}

@Composable
private fun ReminderCard() { GCard(corner = 22.dp, padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { ReminderRows() } }

@Composable
private fun DaysCard(pl: KhatmaPlan, s: Khatma.Status) {
    val t = tt()
    val today = s.dayIndex
    GCard(corner = 24.dp) {
        Txt(L("جدول الختمة"), Modifier.padding(bottom = 8.dp), size = 17.sp, weight = FontWeight.Bold)
        val start = Khatma.startDate() ?: LocalDate.now()
        pl.portions.forEachIndexed { i, q ->
            val pages = if (q.size == 2) (q[0]..q[1]).toList() else emptyList()
            val done = pages.isNotEmpty() && pages.all { Khatma.isRead(it) }
            val part = !done && pages.any { Khatma.isRead(it) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).then(if (q.size == 2) Modifier.clickable { Khatma.open(pages.firstOrNull { !Khatma.isRead(it) } ?: pages.first()) } else Modifier).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PIcon(if (done) "check-circle" else if (part) "circle-half" else "circle", if (done) Green else if (i < today) Orange else t.accent.copy(alpha = 0.7f), 20.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(Khatma.dayText(i, q), size = 15.sp, weight = if (i == today) FontWeight.Black else FontWeight.SemiBold)
                    if (q.size == 2) Txt(Khatma.suras(q[0], q[1]) + " · " + Khatma.dateText(start.plusDays(i.toLong())), size = 12.sp, color = t.sub, maxLines = 1)
                }
                if (i == today) Txt(L("اليوم"), Modifier.background(t.accent.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp), size = 12.sp, weight = FontWeight.Bold)
            }
            if (i < pl.portions.size - 1) Box(Modifier.fillMaxWidth().height(0.6.dp).background(t.divider))
        }
    }
}

@Composable
private fun FinishedCard(pl: KhatmaPlan) {
    val t = tt()
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(22.dp), corner = 26.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("🎉", size = 54.sp)
            Txt(L("مبارك ختم القرآن 🎉"), size = 22.sp, weight = FontWeight.Black, align = TextAlign.Center)
            pl.finished?.let { f -> Txt(L("من {0} إلى {1}", Khatma.dateText(pl.start, true), Khatma.dateText(f, true)), size = 14.sp, color = t.sub, align = TextAlign.Center) }
            PrimaryButton(L("ابدأ ختمة جديدة"), { Khatma.clearFinished() }, Modifier.fillMaxWidth().height(50.dp), icon = "arrow-clockwise")
        }
    }
}

@Composable
private fun HistoryCard() {
    val t = tt()
    GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Txt(L("ختماتي السابقة"), size = 17.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        for (h in Khatma.history) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PIcon("seal-check", Green, 20.dp); Spacer(Modifier.width(10.dp))
            Column {
                Txt(L("من {0} إلى {1}", Khatma.dateText(h.start, true), Khatma.dateText(h.end, true)), size = 14.sp, weight = FontWeight.SemiBold)
                Txt(L("{0} يوم", Mushaf.ar(h.days)), size = 12.sp, color = t.sub)
            }
        }
    }
}

/** The khatma row at the top of the Mushaf home (entry point inside the Mushaf). */
@Composable
fun KhatmaMushafRow() {
    val t = tt()
    Khatma.watch()
    val s = Khatma.status()
    GCard(Modifier.fillMaxWidth(), corner = 18.dp, padding = PaddingValues(12.dp)) {
        if (Khatma.active && s != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Nav.push("khatma") }, verticalAlignment = Alignment.CenterVertically) {
                KhatmaRing(s.progress, 44.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(L("ختمتي"), size = 17.sp, weight = FontWeight.Bold)
                    Txt(if (s.behindDays > 0) Khatma.behindText(s) else if (s.todayDone && !s.notStarted) L("أتممت ورد اليوم ✅") else Khatma.dayText(s.dayIndex.coerceIn(0, maxOf(s.days - 1, 0)), s.todayPortion),
                        size = 14.sp, color = if (s.behindDays > 0) Orange else t.sub, maxLines = 2)
                }
                PIcon("caret-right", t.sub, 16.dp)
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(L("ورد اليوم"), { Khatma.open(Khatma.wirdPage) }, Modifier.fillMaxWidth(), icon = "book-open")
        } else {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Nav.push("khatma") }, verticalAlignment = Alignment.CenterVertically) {
                TileIcon("book-bookmark", "green", 36.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(L("ختمتي"), size = 17.sp, weight = FontWeight.Bold)
                    Txt(if (Khatma.plan?.finished != null) L("مبارك ختم القرآن 🎉") else L("خطّط لختم القرآن"), size = 14.sp, color = t.sub)
                }
                PIcon("caret-right", t.sub, 16.dp)
            }
        }
    }
}
