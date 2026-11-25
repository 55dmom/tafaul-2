package com.alsalmi.tafaul

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/* ============ «عاداتي» (port of App/Habits.swift) ============ */

data class Habit(val id: String = UUID.randomUUID().toString().uppercase(), val name: String, val emoji: String, val created: Long = System.currentTimeMillis()) {
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("emoji", emoji).put("created", created / 1000.0 - TRK_REF)
    companion object { fun of(o: JSONObject) = Habit(o.optString("id"), o.optString("name"), o.optString("emoji", "✅"), ((o.optDouble("created", 0.0) + TRK_REF) * 1000).toLong()) }
}

object HabitStore {
    val presets: List<Pair<String, String>> get() = listOf(
        L("صدقة") to "💝", L("بر الوالدين") to "🤍", L("قراءة") to "📖", L("رياضة") to "🏃",
        L("صلة رحم") to "📞", L("الاستغفار") to "📿", L("شرب الماء") to "💧", L("النوم مبكراً") to "😴",
    )
    /** The custom-habit icon choices (iOS emoji list; drawn as coloured icons). */
    val emojis = listOf("⭐", "🌱", "🕌", "🤲", "📚", "🚶", "🥗", "🧹", "💪", "🌙", "☀️", "❤️")

    private val _habits = mutableStateOf<List<Habit>?>(null)
    private val _log = mutableStateOf<Map<String, List<String>>?>(null)
    var habits: List<Habit>
        get() = _habits.value ?: loadHabits().also { _habits.value = it }
        internal set(v) { _habits.value = v; Prefs.setStr("hab.list", JSONArray(v.map { it.json() }).toString()) }
    /** day key → habit ids done (iOS "hab.log"). */
    var log: Map<String, List<String>>
        get() = _log.value ?: loadLog().also { _log.value = it }
        internal set(v) { _log.value = v; Prefs.setStr("hab.log", JSONObject().apply { v.forEach { (k, l) -> put(k, JSONArray(l)) } }.toString()) }

    private fun loadHabits() = runCatching { val a = JSONArray(Prefs.str("hab.list") ?: "[]"); List(a.length()) { Habit.of(a.getJSONObject(it)) } }.getOrDefault(emptyList())
    private fun loadLog(): Map<String, List<String>> = runCatching { val o = JSONObject(Prefs.str("hab.log") ?: "{}"); o.keys().asSequence().associateWith { o.getJSONArray(it).trkStrings() } }.getOrDefault(emptyMap())

    var remindOn: Boolean
        get() = Prefs.bool("hab.remOn")
        set(v) { Prefs.setBool("hab.remOn", v); plan() }
    val remindAt: Pair<Int, Int> get() = TrkDay.hm("hab.rem", 21, 0)
    fun setRemindAt(h: Int, m: Int) { TrkDay.setHm("hab.rem", h, m); plan() }
    /** iOS Notifications.plan → "habits.daily". */
    fun plan() {
        if (remindOn) { val (h, m) = remindAt; Reminders.daily("habits.daily", h, m, L("عاداتي ✅"), L("سجّل عاداتك اليوم وحافظ على سلسلتك 🔥"), route = "habits") }
        else Reminders.cancel("habits.daily")
    }

    fun add(name: String, emoji: String) {
        val n = name.trim()
        if (n.isEmpty() || habits.any { it.name == n }) return
        habits = habits + Habit(name = n, emoji = emoji.ifEmpty { "✅" })
    }
    fun delete(h: Habit) { habits = habits.filter { it.id != h.id } }

    fun done(h: Habit, day: Long = System.currentTimeMillis()) = log[TrkDay.key(day)]?.contains(h.id) ?: false
    val doneToday: Int get() = habits.count { done(it) }
    fun allDone(day: Long = System.currentTimeMillis()) = habits.isNotEmpty() && habits.all { done(it, day) }

    fun toggle(h: Habit) {
        val k = TrkDay.key()
        val was = allDone()
        val s = (log[k] ?: emptyList()).toMutableList()
        if (!s.remove(h.id)) s.add(h.id)
        log = log + (k to s)
        Haptics.tick()
        if (!was && allDone()) Celebrate.fire(L("أنجزت كل عاداتك اليوم 🎉"), L("{0} من {1} ✅", trkN(habits.size), trkN(habits.size)), withReward = false)
    }

    fun streak(h: Habit): Int {
        var day = TrkDay.startOfDay()
        if (!done(h, day)) day = TrkDay.addDays(day, -1)
        var c = 0
        while (done(h, day) && c < 3650) { c++; day = TrkDay.addDays(day, -1) }
        return c
    }
    fun best(h: Habit): Int {
        var day = TrkDay.startOfDay(h.created)
        val end = TrkDay.startOfDay()
        log.keys.minOrNull()?.let { TrkDay.parse(it) }?.let { if (it < day) day = it }
        var run = 0; var best = 0; var g = 0
        while (day <= end && g < 3650) { if (done(h, day)) { run++; best = maxOf(best, run) } else run = 0; day = TrkDay.addDays(day, 1); g++ }
        return best
    }
    /** Completion between two days (inclusive), each habit counted from the day it was added. */
    fun rate(from: Long, to: Long, only: Habit? = null): Double? {
        var day = TrkDay.startOfDay(from); val end = TrkDay.startOfDay(to)
        var due = 0; var got = 0
        val list = only?.let { listOf(it) } ?: habits
        while (day <= end) {
            for (x in list) if (TrkDay.startOfDay(x.created) <= day) { due++; if (done(x, day)) got++ }
            day = TrkDay.addDays(day, 1)
        }
        return if (due == 0) null else got.toDouble() / due
    }
    fun week(h: Habit? = null) = rate(TrkDay.addDays(System.currentTimeMillis(), -6), System.currentTimeMillis(), h)
    fun month(h: Habit? = null): Double? {
        val c = TrkDay.cal(TrkDay.startOfDay()).apply { set(java.util.Calendar.DAY_OF_MONTH, 1) }
        return rate(c.timeInMillis, System.currentTimeMillis(), h)
    }
}

/** For other areas (W2 report/progress, widgets). */
object HabitsApi {
    fun count() = HabitStore.habits.size
    fun doneToday() = HabitStore.doneToday
    fun allDone(dayMillis: Long) = HabitStore.allDone(dayMillis)
    fun rate(fromMillis: Long, toMillis: Long) = HabitStore.rate(fromMillis, toMillis)
    fun week() = HabitStore.week()
    fun month() = HabitStore.month()
}

@Composable
fun HabitsScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    val list = HabitStore.habits
    HabitStore.log // observe
    Screen(L("عاداتي"), icon = "list-checks", iconColor = "pink") {
        if (list.isEmpty()) {
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(24.dp), corner = 26.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemedGlyph("list-checks", "pink", 44.dp)
                    Txt(L("اختر عاداتك اليومية"), size = 20.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center)
                    Txt(L("أضف من القائمة أو عادة خاصة فيك، وسجّلها كل يوم."), size = 14.sp, color = t.sub, align = TextAlign.Center)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TrkStat("${trkN(HabitStore.doneToday)}/${trkN(list.size)}", L("اليوم"), Modifier.weight(1f))
                TrkStat(trkPct(HabitStore.week()), L("هذا الأسبوع"), Modifier.weight(1f))
                TrkStat(trkPct(HabitStore.month()), L("هذا الشهر"), Modifier.weight(1f))
            }
            list.forEach { h -> HabitRow(h) }
        }
        PrimaryButton(L("إضافة عادة"), { Sheets.show { AddHabitSheet() } }, Modifier.fillMaxWidth(), icon = "plus")
        val (h, m) = HabitStore.remindAt
        TrkReminderCard(L("تذكير يومي"), HabitStore.remindOn, { HabitStore.remindOn = it }, h, m) { hh, mm -> HabitStore.setRemindAt(hh, mm) }
        Txt(L("محفوظة على جوالك فقط. اضغط مطولاً على العادة لحذفها."), size = 12.sp, color = t.sub, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun HabitRow(h: Habit) {
    val t = tt()
    val on = HabitStore.done(h)
    GCard(Modifier.fillMaxWidth(), onClick = { HabitStore.toggle(h) }, onLongClick = {
        Sheets.confirm(L("حذف العادة"), trkName(h.name), L("حذف"), destructive = true) { HabitStore.delete(h) }
    }, padding = PaddingValues(12.dp), tint = if (on) t.accent else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrkEmojiBadge(h.emoji, 46.dp, on)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(trkName(h.name), size = 17.sp, weight = FontWeight.Bold, maxLines = 2)
                Txt(L("🔥 {0} · الأفضل {1} · الأسبوع {2}", trkN(HabitStore.streak(h)), trkN(HabitStore.best(h)), trkPct(HabitStore.week(h))), size = 12.sp, weight = FontWeight.SemiBold, color = t.sub)
            }
            PIcon(if (on) "check-circle" else "circle", if (on) t.accent else t.fg.copy(alpha = 0.4f), 32.dp)
        }
    }
}

@Composable
internal fun AddHabitSheet() {
    val t = tt()
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("⭐") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(L("إلغاء"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.close() })).padding(8.dp), color = t.accent, size = 16.sp)
        Txt(L("إضافة عادة"), Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.width(48.dp))
    }
    SectionTitle(L("من القائمة"), icon = "list-checks", color = "pink")
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        HabitStore.presets.forEach { (title, e) ->
            val has = HabitStore.habits.any { it.name == title }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (has) Modifier else clickMod({ HabitStore.add(title, e); Sheets.close() })).padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TrkEmojiBadge(e, 36.dp)
                Spacer(Modifier.width(12.dp))
                Txt(title, Modifier.weight(1f), size = 16.sp, weight = FontWeight.SemiBold, color = if (has) t.sub else t.fg)
                if (has) PIcon("check", t.accent, 20.dp)
            }
        }
    }
    SectionTitle(L("عادة خاصة"), icon = "sparkles", color = "violet")
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
        TField(name, { name = it }, L("اسم العادة"))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HabitStore.emojis.forEach { e ->
                val sel = emoji == e
                Box(Modifier.clip(CircleShape).then(if (sel) Modifier.border(2.dp, t.accent, CircleShape) else Modifier).then(clickMod({ emoji = e })).padding(3.dp)) { TrkEmojiBadge(e, 40.dp) }
            }
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton(L("إضافة"), { HabitStore.add(name, emoji); Sheets.close() }, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
    }
}

/** Compact block for «تقدّمي» (iOS HabitsSummary) — W2 can place it in ProgressScreen. */
@Composable
fun HabitsSummary() {
    Prefs.watch()
    val t = tt()
    val list = HabitStore.habits
    GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(L("عاداتي"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
            Txt(L("فتح"), Modifier.clip(RoundedCornerShape(8.dp)).then(clickMod({ Nav.push("habits") })).padding(6.dp), size = 14.sp, weight = FontWeight.Bold, color = t.accent)
        }
        Spacer(Modifier.height(8.dp))
        if (list.isEmpty()) Txt(L("ما أضفت عادات بعد"), color = t.sub)
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                Txt(L("اليوم {0}/{1}", trkN(HabitStore.doneToday), trkN(list.size)), size = 14.sp, weight = FontWeight.Bold)
                Spacer(Modifier.weight(1f)); Txt(L("الأسبوع {0}", trkPct(HabitStore.week())), size = 14.sp, weight = FontWeight.Bold)
                Spacer(Modifier.weight(1f)); Txt(L("الشهر {0}", trkPct(HabitStore.month())), size = 14.sp, weight = FontWeight.Bold)
            }
            ProgressBar((HabitStore.month() ?: 0.0).toFloat())
            list.forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("${h.emoji} ${trkName(h.name)}", Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Txt(L("🔥 {0} · الأفضل {1}", trkN(HabitStore.streak(h)), trkN(HabitStore.best(h))), size = 12.sp, weight = FontWeight.SemiBold, color = t.sub)
                }
            }
        }
    }
}
