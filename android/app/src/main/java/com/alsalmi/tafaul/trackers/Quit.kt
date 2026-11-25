package com.alsalmi.tafaul

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/* ============ «الإقلاع» (port of App/QuitView.swift) ============ */

data class QuitCounter(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val name: String,
    val icon: String,
    val start: Long,                 // ms
    val goal: Int = 30,
    val best: Double = 0.0,          // longest run, seconds
    val resets: Int = 0,
    val celebratedGoal: Int = 0,
    val discreet: Boolean = false,
) {
    fun elapsed(now: Long = System.currentTimeMillis()): Double = maxOf(0.0, (now - start) / 1000.0)
    val days: Int get() = (elapsed() / 86400).toInt()
    val bestDays: Int get() = (maxOf(best, elapsed()) / 86400).toInt()
    val label: String get() = if (discreet) L("تحدٍّ شخصي") else trkName(name)
    val goalProgress: Float get() = minOf(1.0, elapsed() / (goal * 86400.0)).toFloat()

    /** Same JSON shape as iOS Codable (dates = seconds since 2001). */
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("icon", icon).put("start", start / 1000.0 - TRK_REF).put("goal", goal)
        .put("best", best).put("resets", resets).put("celebratedGoal", celebratedGoal).put("discreet", discreet)
    companion object {
        fun of(o: JSONObject) = QuitCounter(o.optString("id").ifEmpty { UUID.randomUUID().toString().uppercase() }, o.optString("name"), o.optString("icon", "star.fill"),
            ((o.optDouble("start", 0.0) + TRK_REF) * 1000).toLong(), o.optInt("goal", 30), o.optDouble("best", 0.0), o.optInt("resets"), o.optInt("celebratedGoal"), o.optBoolean("discreet"))
    }
}

enum class QuitPreset(val icon: String, val discreetByDefault: Boolean) {
    smoking("lungs.fill", false), masturbation("hand.raised.fill", true), porn("eye.slash.fill", true), songs("speaker.slash.fill", false);
    val title: String get() = when (this) { smoking -> L("التدخين"); masturbation -> L("العادة السرية"); porn -> L("المواد الإباحية"); songs -> L("الأغاني") }
}

object QuitStore {
    val goals = listOf(7, 15, 30, 60, 90, 120)
    val badges = listOf(1, 3, 7, 14, 30, 60, 90, 180, 365)
    private val _counters = mutableStateOf<List<QuitCounter>?>(null)
    var counters: List<QuitCounter>
        get() = _counters.value ?: load().also { _counters.value = it }
        internal set(v) { _counters.value = v; save(v); publishWidget() }
    val unlocked = mutableStateOf(false)
    /** Tests switch the automatic prompt off. */
    internal var autoAuth = true

    var lockEnabled: Boolean
        get() = Prefs.bool("quit.lock")
        set(v) { Prefs.setBool("quit.lock", v); if (v) unlocked.value = true; publishWidget() }

    private fun load(): List<QuitCounter> = runCatching { val a = JSONArray(Prefs.str("quit.counters") ?: "[]"); List(a.length()) { QuitCounter.of(a.getJSONObject(it)) } }.getOrDefault(emptyList())
    private fun save(v: List<QuitCounter>) = Prefs.setStr("quit.counters", JSONArray(v.map { it.json() }).toString())

    /** iOS publishWidget: "quit.widget" = {locked, stamp, items:[{name,start(unix s),goal}]} (items omitted while locked). */
    fun publishWidget() {
        val w = JSONObject().put("locked", lockEnabled).put("stamp", System.currentTimeMillis() / 1000.0)
        if (!lockEnabled) w.put("items", JSONArray(counters.take(4).map { JSONObject().put("name", it.label).put("start", it.start / 1000.0).put("goal", it.goal) }))
        Prefs.setStr("quit.widget", w.toString())
        runCatching { AppHooks.widgets(App.ctx) }
    }

    fun byId(id: String) = counters.firstOrNull { it.id == id }
    fun add(c: QuitCounter) { counters = counters + c }
    fun delete(id: String) { counters = counters.filter { it.id != id } }
    fun update(id: String, f: (QuitCounter) -> QuitCounter) { counters = counters.map { if (it.id == id) f(it) else it } }
    fun reset(id: String) {
        update(id) { c -> c.copy(best = maxOf(c.best, c.elapsed()), resets = c.resets + 1, start = System.currentTimeMillis(), celebratedGoal = 0) }
        Haptics.tick(strong = true)
    }
    fun setGoal(id: String, g: Int) = update(id) { c -> c.copy(goal = g, celebratedGoal = if (c.days < g) 0 else c.celebratedGoal) }

    /** Celebrate a counter that reached its goal (once per goal per run), then ask for the next goal. */
    fun checkGoals() {
        val c = counters.firstOrNull { it.days >= it.goal && it.celebratedGoal != it.goal } ?: return
        update(c.id) { it.copy(celebratedGoal = it.goal) }
        Celebrate.fire(L("وصلت هدفك: {0} يوم 🎯", trkN(c.goal)), L("{0} — استمر، أنت أقوى مما تظن", c.label), withReward = true)
        Celebrate.then { showNextGoal(c.id) }
    }

    fun motivation(c: QuitCounter): Phrase? {
        val pool = Phrases.all.filter { it.category != Category.adhkar }
        if (pool.isEmpty()) return null
        val day = (System.currentTimeMillis() / 1000 / 86400).toInt()
        val h = Math.abs(c.id.hashCode() % 997)
        return pool[(day * 7 + h) % pool.size]
    }
}

object QuitApi {
    data class Counter(val id: String, val name: String, val start: Long, val goalDays: Int, val hiddenName: Boolean)
    /** null = locked section → widget shows «مقفل». name is already the shown label (hidden → «تحدٍّ شخصي»). */
    fun widgetItems(): List<Counter>? = if (QuitStore.lockEnabled) null else QuitStore.counters.take(4).map { Counter(it.id, it.label, it.start, it.goal, it.discreet) }
}

/** Tab root «الإقلاع» (and the same list when opened from Home). */
@Composable
fun QuitTab() = QuitScreen(Route("quit"))

@Composable
fun QuitScreen(r: Route) {
    val id = r.param("id")
    if (id != null) QuitDetail(id) else QuitList()
}

@Composable
private fun rememberQuitUnlock(): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res -> if (res.resultCode == android.app.Activity.RESULT_OK) QuitStore.unlocked.value = true }
    return remember(ctx) { { QuitAuth.authenticate(ctx.trkActivity(), { launcher.launch(it) }) { QuitStore.unlocked.value = true } } }
}

@Composable
private fun QuitList() {
    Prefs.watch()
    val t = tt()
    val unlock = rememberQuitUnlock()
    val locked = QuitStore.lockEnabled && !QuitStore.unlocked.value
    LaunchedEffect(Unit) { QuitStore.checkGoals(); if (QuitStore.autoAuth && QuitStore.lockEnabled && !QuitStore.unlocked.value) unlock() }
    Screen(L("عدّاد الإقلاع"), icon = "leaf.fill", iconColor = "leaf", spacing = 14.dp) {
        if (locked) {
            Spacer(Modifier.height(40.dp))
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(30.dp), corner = 30.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    PIcon("lock.fill", t.accent, 54.dp)
                    Txt(L("القسم مقفل"), size = 22.sp, weight = FontWeight.ExtraBold)
                    PrimaryButton(L("افتح"), unlock, Modifier.width(180.dp), icon = "fingerprint")
                }
            }
            return@Screen
        }
        val list = QuitStore.counters
        if (list.isEmpty()) {
            GCard(Modifier.fillMaxWidth(), padding = PaddingValues(26.dp), corner = 28.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemedGlyph("leaf.fill", "leaf", 48.dp)
                    Txt(L("ابدأ رحلة الإقلاع"), size = 22.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center)
                    Txt(L("أضف عدّادًا، واختر هدفك، وخلّ التطبيق يحتفل معك بكل خطوة. كل شيء محفوظ على جوالك فقط."), size = 15.sp, color = t.sub, align = TextAlign.Center)
                }
            }
        }
        list.forEach { c -> QuitRow(c) }
        PrimaryButton(L("إضافة عدّاد"), { Sheets.show { AddQuitSheet() } }, Modifier.fillMaxWidth(), icon = "plus")
        GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            ToggleRow(trkL("قفل بالبصمة أو رمز الجوال"), QuitStore.lockEnabled, { QuitStore.lockEnabled = it }, icon = "fingerprint", iconColor = "indigo")
        }
        Txt(L("خاص ومحلي: العدّادات لا تغادر جوالك."), size = 12.sp, color = t.sub, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

@Composable
private fun QuitRow(c: QuitCounter) {
    val t = tt()
    GCard(Modifier.fillMaxWidth(), onClick = { Nav.push("quit", "id=${c.id}") }, corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrkGoalRing(c.goalProgress, 62.dp, 7.dp) { ThemedGlyph(if (c.discreet) "shield.lefthalf.filled" else c.icon, "leaf", 22.dp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(c.label, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                Txt(L("{0} / {1} يوم", trkN(c.days), trkN(c.goal)), size = 15.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                Txt(L("أفضل سلسلة: {0} يوم", trkN(c.bestDays)), size = 12.sp, color = t.sub)
            }
            PIcon("caret-right", t.sub, 16.dp)
        }
    }
}

@Composable
private fun QuitDetail(id: String) {
    Prefs.watch()
    val t = tt()
    val ctx = LocalContext.current
    val c = QuitStore.byId(id) ?: run { Screen(L("عدّاد الإقلاع")) { EmptyState("leaf", "leaf", L("عدّاد الإقلاع")) }; return }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { QuitStore.checkGoals(); while (true) { delay(1000); now = System.currentTimeMillis() } }
    val e = c.elapsed(now)
    val prog = minOf(1.0, e / (c.goal * 86400.0)).toFloat()
    Screen(c.label, spacing = 16.dp) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            TrkGoalRing(prog, 230.dp, 16.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(trkN((e / 86400).toInt()), size = 64.sp, weight = FontWeight.Black)
                    Txt(L("من {0} يوم", trkN(c.goal)), size = 15.sp, weight = FontWeight.SemiBold, color = t.sub)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrkStat(trkN(((e % 86400) / 3600).toInt()), L("ساعة"), Modifier.weight(1f), 24)
            TrkStat(trkN(((e % 3600) / 60).toInt()), L("دقيقة"), Modifier.weight(1f), 24)
            TrkStat(trkN((e % 60).toInt()), L("ثانية"), Modifier.weight(1f), 24)
        }
        // goal picker
        GCard(Modifier.fillMaxWidth()) {
            Txt(L("الهدف"), size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuitStore.goals.forEach { g -> Pill(L("{0} يوم", trkN(g)), c.goal == g, { QuitStore.setGoal(id, g) }) }
            }
            Spacer(Modifier.height(10.dp))
            ProgressBar(prog)
            Spacer(Modifier.height(8.dp))
            Txt(if (c.days >= c.goal) L("حققت الهدف 🎉 اختر هدفًا أكبر") else L("باقي {0} يوم على هدفك", trkN(c.goal - c.days)), size = 13.sp, color = t.sub)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuitInfoBox(L("أفضل سلسلة"), L("{0} يوم", trkN(c.bestDays)), Modifier.weight(1f))
            QuitInfoBox(L("مرات البدء من جديد"), trkN(c.resets), Modifier.weight(1f))
        }
        // badges
        GCard(Modifier.fillMaxWidth()) {
            Txt(L("الأوسمة"), size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuitStore.badges.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { b ->
                            val got = c.days >= b
                            GCard(Modifier.weight(1f).height(60.dp), padding = PaddingValues(2.dp), corner = 14.dp, tint = if (got) t.accent else null) {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    PIcon("medal", if (got) IcoColors.fg("gold", t.dark) else t.fg.copy(alpha = 0.35f), 24.dp)
                                    Txt(L("{0} يوم", trkN(b)), size = 11.sp, weight = FontWeight.SemiBold, color = if (got) t.fg else t.sub, maxLines = 1)
                                }
                            }
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        QuitStore.motivation(c)?.let { m ->
            GCard(Modifier.fillMaxWidth(), corner = 24.dp, padding = PaddingValues(20.dp)) {
                // phrase/verse text verbatim (plain Text, never altered)
                Text(m.text, Modifier.fillMaxWidth(), color = t.fg, fontSize = AppFont.current.size(20f), fontFamily = AppFont.current.family, textAlign = TextAlign.Center, lineHeight = AppFont.current.size(32f))
            }
        }
        GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            ToggleRow(L("اسم مخفي (تحدٍّ شخصي)"), c.discreet, { v -> QuitStore.update(id) { it.copy(discreet = v) } }, icon = "shield.lefthalf.filled", iconColor = "slate")
            Hr()
            ListRow(L("تاريخ البداية"), "calendar", "blue", onClick = { trkPickDateTime(ctx, c.start) { v -> QuitStore.update(id) { it.copy(start = v) } } },
                trailing = { Txt(TrkDay.shortText(c.start) + " · " + Fmt.time(java.util.Date(c.start)), size = 14.sp, weight = FontWeight.SemiBold, color = t.accent) })
        }
        SecondaryButton(L("بدء من جديد"), {
            Sheets.confirm(L("متأكد تبدأ من جديد؟"), L("بنحفظ أفضل سلسلة لك ({0} يوم). كل بداية جديدة خطوة شجاعة.", trkN(c.bestDays)), L("ابدأ من جديد"), destructive = true) { QuitStore.reset(id) }
        }, Modifier.fillMaxWidth(), icon = "arrow.counterclockwise")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Txt(L("حذف العدّاد"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({
                Sheets.confirm(L("حذف العدّاد؟"), null, L("حذف"), destructive = true) { QuitStore.delete(id); Nav.back() }
            })).padding(10.dp), size = 13.sp, color = Color(0xFFE5484D))
        }
    }
}

@Composable
private fun QuitInfoBox(title: String, value: String, modifier: Modifier) {
    GCard(modifier.height(70.dp), padding = PaddingValues(4.dp), corner = 18.dp) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Txt(value, size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
            Txt(title, size = 12.sp, color = tt().sub, maxLines = 1)
        }
    }
}

@Composable
internal fun AddQuitSheet() {
    val t = tt()
    val ctx = LocalContext.current
    var preset by remember { mutableStateOf<QuitPreset?>(QuitPreset.smoking) }
    var custom by remember { mutableStateOf("") }
    var startNow by remember { mutableStateOf(true) }
    var start by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var goal by remember { mutableIntStateOf(30) }
    var discreet by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(L("إلغاء"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.close() })).padding(8.dp), color = t.accent, size = 16.sp)
        Txt(L("عدّاد جديد"), Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        val name = preset?.title ?: custom.trim()
        Txt(L("إضافة"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({
            if (name.isNotEmpty()) {
                QuitStore.add(QuitCounter(name = name, icon = preset?.icon ?: "star.fill", start = if (startNow) System.currentTimeMillis() else start, goal = goal, discreet = discreet))
                Sheets.close()
            }
        })).padding(8.dp), color = if (name.isEmpty()) t.sub else t.accent, size = 16.sp, weight = FontWeight.Bold)
    }
    SectionTitle(L("عن ماذا تريد الإقلاع؟"), icon = "leaf.fill", color = "leaf")
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        QuitPreset.entries.forEach { p ->
            ListRow(p.title, p.icon, "leaf", onClick = { preset = p; discreet = p.discreetByDefault },
                trailing = { if (preset == p) PIcon("check-circle", t.accent, 24.dp) else Spacer(Modifier.size(24.dp)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
            TField(custom, { custom = it; if (it.isNotEmpty()) preset = null }, L("اسم مخصص"), Modifier.weight(1f))
            if (preset == null && custom.isNotEmpty()) { Spacer(Modifier.width(8.dp)); PIcon("check-circle", t.accent, 24.dp) }
        }
    }
    SectionTitle(L("البداية"), icon = "sunrise.fill", color = "amber")
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        ToggleRow(L("من الآن"), startNow, { startNow = it })
        if (!startNow) ListRow(L("التاريخ"), onClick = { trkPickDateTime(ctx, start) { start = it } },
            trailing = { Txt(TrkDay.shortText(start) + " · " + Fmt.time(java.util.Date(start)), size = 14.sp, weight = FontWeight.SemiBold, color = t.accent) })
    }
    SectionTitle(L("الهدف"), icon = "seal-check", color = "gold")
    Segmented(QuitStore.goals.map { L("{0} يوم", trkN(it)) }, QuitStore.goals.indexOf(goal), { goal = QuitStore.goals[it] })
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        ToggleRow(L("إخفاء الاسم (يظهر «تحدٍّ شخصي»)"), discreet, { discreet = it })
    }
}

/** iOS NextGoalSheet, shown after the goal celebration. */
fun showNextGoal(id: String) = Sheets.show { NextGoalSheet(id) }

@Composable
internal fun NextGoalSheet(id: String) {
    val c = QuitStore.byId(id)
    val options = QuitStore.goals.filter { it > (c?.days ?: 0) }
    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TileIcon("target", "red", 64.dp)
        Txt(L("اختر هدفك الجاي"), size = 22.sp, weight = FontWeight.ExtraBold)
        if (options.isEmpty()) Txt(L("تجاوزت كل الأهداف، ما شاء الله! استمر 💪"), align = TextAlign.Center)
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { g -> PrimaryButton(L("{0} يوم", trkN(g)), { QuitStore.setGoal(id, g); Sheets.close() }, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Txt(L("لاحقًا"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.close() })).padding(8.dp), color = tt().accent, size = 16.sp)
    }
}

/** For W2's «تقدّمي»: the quit counters block (iOS ProgressScreen «عدّادات الإقلاع»). */
@Composable
fun QuitProgressCard() {
    Prefs.watch()
    val t = tt()
    GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Txt(L("عدّادات الإقلاع"), size = 17.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        when {
            QuitStore.lockEnabled && !QuitStore.unlocked.value -> Row(verticalAlignment = Alignment.CenterVertically) { PIcon("lock.fill", t.sub, 18.dp); Spacer(Modifier.width(6.dp)); Txt(L("مقفلة — افتحها من قسم العدّادات"), color = t.sub) }
            QuitStore.counters.isEmpty() -> Txt(L("ما فيه عدّادات بعد"), color = t.sub)
            else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                QuitStore.counters.forEach { c ->
                    Row { Txt(c.label, Modifier.weight(1f), size = 15.sp, weight = FontWeight.Bold); Txt(L("{0} / {1} يوم", trkN(c.days), trkN(c.goal))) }
                    ProgressBar(c.goalProgress)
                }
            }
        }
    }
}
