package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/* ============ «هدف اليوم» (port of App/DailyGoals41.swift) ============
 * Weekly streak: a week (Sat–Fri) counts when all chosen goals were done on ≥ daysPerWeek days. On this phone only:
 * FileStore "trackers/goals.json" (same shape as iOS goals.json). Reminder ON by default 21:00 ("goals.remOn"/"goals.rem"). Not synced. */

data class DGoal(val id: String, val custom: String?, val on: Boolean) {
    val title: String get() = custom ?: DailyGoalsStore.presetTitle(id)
    val emoji: String get() = if (custom == null) DailyGoalsStore.presetEmoji(id) else "⭐️"
    fun json(): JSONObject = JSONObject().put("id", id).put("on", on).apply { if (custom != null) put("custom", custom) }
}
data class DDay(val active: List<String>, val done: List<String>) {
    val complete: Boolean get() = active.isNotEmpty() && done.toSet().containsAll(active)
    fun json(): JSONObject = JSONObject().put("active", JSONArray(active)).put("done", JSONArray(done))
}

object DailyGoalsStore {
    const val daysPerWeek = 5
    /** (id, Arabic title, emoji, on by default): his seven first, then three extras. */
    val presets = listOf(
        listOf("sadaqa", "صدقة", "💝", true), listOf("feed", "إطعام مسكين", "🍲", true), listOf("gift", "تهدي هدية", "🎁", true),
        listOf("respect", "تعامل الناس باحترام", "🤝", true), listOf("noinsult", "ما تشتم اليوم", "🤐", true), listOf("nocurse", "ما تلعن اليوم", "🕊️", true),
        listOf("nolie", "ما تكذب اليوم", "💬", true), listOf("family", "برّ الوالدين / تتصل بأهلك", "📞", false), listOf("smile", "تبتسم في وجه أحد", "😊", false),
        listOf("help", "تساعد أحد", "🙌", false),
    )
    fun presetTitle(id: String): String = presets.firstOrNull { it[0] == id }?.let { L(it[1] as String) } ?: id
    fun presetEmoji(id: String): String = presets.firstOrNull { it[0] == id }?.get(2) as? String ?: "⭐️"

    private const val FILE = "trackers/goals.json"
    private class Data(val goals: List<DGoal>, val days: Map<String, DDay>)
    private val data = mutableStateOf<Data?>(null)
    private fun d(): Data = data.value ?: load().also { data.value = it }
    val goals: List<DGoal> get() = d().goals
    val days: Map<String, DDay> get() = d().days

    private fun load(): Data {
        var goals = mutableListOf<DGoal>(); var days = mutableMapOf<String, DDay>()
        runCatching {
            val o = JSONObject(FileStore.read(FILE) ?: "{}")
            o.optJSONArray("goals")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { g -> goals += DGoal(g.getString("id"), if (g.isNull("custom") || !g.has("custom")) null else g.getString("custom"), g.optBoolean("on")) } }
            o.optJSONObject("days")?.let { m -> m.keys().forEach { k -> m.getJSONObject(k).let { x -> days[k] = DDay(x.optJSONArray("active")?.trkStrings() ?: emptyList(), x.optJSONArray("done")?.trkStrings() ?: emptyList()) } } }
        }
        val have = goals.map { it.id }.toSet(); val first = goals.isEmpty()
        for (p in presets) if ((p[0] as String) !in have) goals += DGoal(p[0] as String, null, if (first) p[3] as Boolean else false)
        return Data(goals, days)
    }
    internal fun set(goals: List<DGoal> = this.goals, days: Map<String, DDay> = this.days) {
        data.value = Data(goals, days)
        FileStore.write(FILE, JSONObject().put("goals", JSONArray(goals.map { it.json() })).put("days", JSONObject().apply { days.forEach { (k, v) -> put(k, v.json()) } }).toString())
        trkBump()
    }

    var remindOn: Boolean
        get() = if (Prefs.has("goals.remOn")) Prefs.bool("goals.remOn") else true
        set(v) { Prefs.setBool("goals.remOn", v); plan() }
    val remindAt: Pair<Int, Int> get() = TrkDay.hm("goals.rem", 21, 0)
    fun setRemindAt(h: Int, m: Int) { TrkDay.setHm("goals.rem", h, m); plan() }
    fun plan() {
        if (remindOn) { val (h, m) = remindAt; Reminders.daily("goals.daily", h, m, L("هدف اليوم ✅"), L("كيف كان يومك؟ سجّل أهدافك اليوم ✅"), route = "daily_goals") }
        else Reminders.cancel("goals.daily")
    }

    val chosen: List<DGoal> get() = goals.filter { it.on }
    val todayKey: String get() = TrkDay.key()
    fun isDone(g: DGoal) = days[todayKey]?.done?.contains(g.id) ?: false
    val doneToday: Int get() = chosen.count { isDone(it) }

    private fun touchToday(goals: List<DGoal>): Map<String, DDay> {
        val k = todayKey; val active = goals.filter { it.on }.map { it.id }
        val old = days[k] ?: DDay(emptyList(), emptyList())
        val nd = DDay(active, old.done.filter { it in active })
        return if (nd.active.isEmpty() && nd.done.isEmpty()) days - k else days + (k to nd)
    }

    fun toggle(g: DGoal) {
        val k = todayKey
        val old = days[k] ?: DDay(chosen.map { it.id }, emptyList())
        val was = old.complete
        val done = old.done.toMutableList(); if (!done.remove(g.id)) done.add(g.id)
        val nd = DDay(chosen.map { it.id }, done)
        set(days = days + (k to nd))
        Haptics.tick()
        if (!was && nd.complete) Celebrate.fire(L("أنجزت أهداف اليوم 🎉"), L("هذا الأسبوع: {0}/٧ أيام", trkN(weekDays())), withReward = false)
    }
    fun setOn(id: String, on: Boolean) { val g = goals.map { if (it.id == id) it.copy(on = on) else it }; set(g, touchToday(g)) }
    fun addCustom(title: String) {
        val t = title.trim(); if (t.isEmpty()) return
        val g = goals + DGoal("c-" + UUID.randomUUID().toString().lowercase().take(8), t.take(80), true)
        set(g, touchToday(g))
    }
    fun remove(id: String) { if (goals.none { it.id == id && it.custom != null }) return; val g = goals.filter { it.id != id }; set(g, touchToday(g)) }

    fun weekStart(ms: Long) = TrkDay.weekStart(ms)
    fun weekDays(ms: Long = System.currentTimeMillis()): Int { val s = weekStart(ms); return (0 until 7).count { days[TrkDay.key(TrkDay.addDays(s, it))]?.complete == true } }
    fun achieved(ms: Long) = weekDays(ms) >= daysPerWeek
    val streak: Int get() {
        var w = weekStart(System.currentTimeMillis()); var c = 0
        if (achieved(w)) c = 1
        w = TrkDay.addDays(w, -7); var g = 0
        while (achieved(w) && g < 520) { c++; w = TrkDay.addDays(w, -7); g++ }
        return c
    }
    fun recentWeeks(count: Int = 8): List<Long> { val cur = weekStart(System.currentTimeMillis()); return (0 until count).map { TrkDay.addDays(cur, -7 * it) } }
}

@Composable
fun DailyGoalsScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    val s = DailyGoalsStore
    Screen(L("هدف اليوم"), icon = "target", iconColor = "green") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrkStat(L("🔥 {0} أسبوع", trkN(s.streak)), L("السلسلة"), Modifier.weight(1f), 17)
            TrkStat(L("{0}/٧ أيام", trkN(s.weekDays())), L("هذا الأسبوع"), Modifier.weight(1f), 17)
            TrkStat("${trkN(s.doneToday)}/${trkN(s.chosen.size)}", L("اليوم"), Modifier.weight(1f), 17)
        }
        if (s.chosen.isEmpty()) {
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(22.dp), corner = 24.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemedGlyph("target", "green", 40.dp)
                    Txt(L("اختر أهدافك اليومية"), size = 17.sp, weight = FontWeight.Bold)
                    Txt(L("اختيار الأهداف"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.show { GoalsEditor() } })).padding(6.dp), size = 17.sp, weight = FontWeight.Bold, color = t.accent)
                }
            }
        } else {
            GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("أهداف اليوم"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
                    Txt("${trkN(s.doneToday)}/${trkN(s.chosen.size)}", size = 14.sp, weight = FontWeight.Bold, color = t.sub)
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { s.chosen.forEach { g -> GoalRow(g) } }
            }
        }
        SecondaryButton(L("تعديل الأهداف"), { Sheets.show { GoalsEditor() } }, Modifier.fillMaxWidth(), icon = "slider.horizontal.3")
        WeeksCard()
        val (h, m) = s.remindAt
        TrkReminderCard(L("تذكير يومي"), s.remindOn, { s.remindOn = it }, h, m) { hh, mm -> s.setRemindAt(hh, mm) }
        Txt(L("تُحفظ على جوالك. يُحسب الأسبوع (السبت–الجمعة) إذا أنجزت كل أهدافك في {0} أيام منه على الأقل، فلا تنقطع السلسلة بيوم واحد.", trkN(DailyGoalsStore.daysPerWeek)),
            size = 12.sp, color = t.sub, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun GoalRow(g: DGoal) {
    val t = tt()
    val on = DailyGoalsStore.isDone(g)
    GCard(Modifier.fillMaxWidth(), onClick = { DailyGoalsStore.toggle(g) }, padding = PaddingValues(10.dp), corner = 20.dp, tint = if (on) t.accent else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrkEmojiBadge(g.emoji, 42.dp, on)
            Spacer(Modifier.width(12.dp))
            Txt(g.title, Modifier.weight(1f), size = 16.sp, weight = FontWeight.Bold)
            PIcon(if (on) "check-circle" else "circle", if (on) t.accent else t.fg.copy(alpha = 0.4f), 30.dp)
        }
    }
}

@Composable
private fun WeeksCard() {
    val t = tt()
    val s = DailyGoalsStore
    val cur = s.weekStart(System.currentTimeMillis())
    val now = System.currentTimeMillis()
    GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Txt(L("الأسابيع"), size = 17.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.recentWeeks().forEach { w ->
                val cnt = s.weekDays(w); val ok = cnt >= DailyGoalsStore.daysPerWeek; val isCur = w == cur
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PIcon(if (ok) "seal-check" else if (isCur) "hourglass" else "circle", if (ok) Color(0xFF34C759) else if (isCur) t.accent else t.sub, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Txt(if (isCur) L("هذا الأسبوع") else L("أسبوع {0}", TrkDay.dateText(w)), Modifier.weight(1f), size = 14.sp, weight = if (isCur) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in 0 until 7) {
                            val day = TrkDay.addDays(w, i)
                            val c = s.days[TrkDay.key(day)]?.complete == true
                            Box(Modifier.size(9.dp).clip(CircleShape).background(if (c) t.accent else t.fg.copy(alpha = if (day > now) 0.06f else 0.15f)))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Txt(L("{0}/٧", trkN(cnt)), Modifier.widthIn(min = 30.dp), size = 12.sp, weight = FontWeight.Bold, align = TextAlign.End)
                }
            }
        }
    }
}

@Composable
internal fun GoalsEditor() {
    Prefs.watch()
    val t = tt()
    var newTitle by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(48.dp))
        Txt(L("تعديل الأهداف"), Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Txt(L("تم"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.close() })).padding(8.dp), size = 16.sp, weight = FontWeight.Bold, color = t.accent)
    }
    SectionTitle(L("اختر أهدافك"))
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        DailyGoalsStore.goals.forEach { g ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TrkEmojiBadge(g.emoji, 34.dp)
                Spacer(Modifier.width(10.dp))
                Txt(g.title, Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold)
                if (g.custom != null) { RoundIconButton("trash", { DailyGoalsStore.remove(g.id) }, size = 32.dp, tint = Color(0xFFE5484D)); Spacer(Modifier.width(6.dp)) }
                TSwitch(g.on, { DailyGoalsStore.setOn(g.id, it) })
            }
        }
    }
    SectionTitle(L("إضافة هدف"))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TField(newTitle, { newTitle = it }, L("هدف خاص فيك…"), Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        RoundIconButton("plus", { if (newTitle.isNotBlank()) { DailyGoalsStore.addCustom(newTitle); newTitle = "" } }, size = 44.dp, tint = t.accent)
    }
}
