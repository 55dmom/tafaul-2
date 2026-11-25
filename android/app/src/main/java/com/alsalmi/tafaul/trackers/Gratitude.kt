package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/* ============ «نِعم اليوم» (port of App/Gratitude41.swift) ============
 * PRIVATE: FileStore "trackers/gratitude.json" only — never in Prefs, never synced, never sent anywhere (no network code here).
 * Reminder (default off, 21:30) in Prefs "grat.remOn" / "grat.rem". */

data class GratDay(val id: String, val lines: List<String>, val updated: Double) {
    val nonEmpty: List<String> get() = lines.map { it.trim() }.filter { it.isNotEmpty() }
    fun json(): JSONObject = JSONObject().put("id", id).put("lines", JSONArray(lines)).put("updated", updated)
}

object GratitudeStore {
    const val lineCount = 3
    private const val FILE = "trackers/gratitude.json"
    private val _days = mutableStateOf<List<GratDay>?>(null)
    /** newest first */
    val days: List<GratDay> get() = _days.value ?: load().also { _days.value = it }
    private fun load(): List<GratDay> = runCatching {
        val a = JSONArray(FileStore.read(FILE) ?: "[]")
        List(a.length()) { a.getJSONObject(it).let { o -> GratDay(o.getString("id"), o.optJSONArray("lines")?.trkStrings() ?: emptyList(), o.optDouble("updated", 0.0)) } }.sortedByDescending { it.id }
    }.getOrDefault(emptyList())
    private fun save(v: List<GratDay>) { _days.value = v; FileStore.write(FILE, JSONArray(v.map { it.json() }).toString()); trkBump() }

    var remindOn: Boolean
        get() = Prefs.bool("grat.remOn")
        set(v) { Prefs.setBool("grat.remOn", v); plan() }
    val remindAt: Pair<Int, Int> get() = TrkDay.hm("grat.rem", 21, 30)
    fun setRemindAt(h: Int, m: Int) { TrkDay.setHm("grat.rem", h, m); plan() }
    fun plan() {
        if (remindOn) { val (h, m) = remindAt; Reminders.daily("grat.daily", h, m, L("نِعم اليوم ✨"), L("ما الأشياء الجميلة اللي صارت لك اليوم؟"), route = "gratitude") }
        else Reminders.cancel("grat.daily")
    }

    fun day(key: String) = days.firstOrNull { it.id == key }
    val todayKey: String get() = TrkDay.key()

    fun set(key: String, lines: List<String>) {
        val clean = lines.take(lineCount).map { it.take(300) }
        if (clean.all { it.isBlank() }) { delete(key); return }
        val padded = clean + List(lineCount - clean.size) { "" }
        val now = System.currentTimeMillis() / 1000.0
        val i = days.indexOfFirst { it.id == key }
        if (i >= 0) {
            if (days[i].lines == padded) return
            save(days.toMutableList().also { it[i] = it[i].copy(lines = padded, updated = now) })
        } else save((days + GratDay(key, padded, now)).sortedByDescending { it.id })
    }
    fun delete(key: String) { if (days.any { it.id == key }) save(days.filter { it.id != key }) }

    val streak: Int get() {
        val filled = days.filter { it.nonEmpty.isNotEmpty() }.map { it.id }.toSet()
        var d = TrkDay.startOfDay()
        if (TrkDay.key(d) !in filled) d = TrkDay.addDays(d, -1)
        var c = 0
        while (TrkDay.key(d) in filled) { c++; d = TrkDay.addDays(d, -1) }
        return c
    }
    fun date(key: String): Long = TrkDay.parse(key) ?: System.currentTimeMillis()
}

@Composable
private fun LineField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val t = tt()
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), minLines = 1, maxLines = 4,
        textStyle = TextStyle(fontSize = 16.sp, color = t.fg),
        placeholder = { Txt(L("شيء جميل…"), color = t.sub, size = 15.sp) },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.accent, unfocusedBorderColor = Color.Transparent, focusedTextColor = t.fg, unfocusedTextColor = t.fg, cursorColor = t.accent, focusedContainerColor = t.soft, unfocusedContainerColor = t.soft))
}

@Composable
fun GratitudeScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    val g = GratitudeStore
    val todayKey = g.todayKey
    val lines = remember(todayKey) { mutableStateListOf<String>().apply { val l = g.day(todayKey)?.lines ?: emptyList(); addAll((l + List(GratitudeStore.lineCount) { "" }).take(GratitudeStore.lineCount)) } }
    var saved by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    DisposableEffect(todayKey) { onDispose { g.set(todayKey, lines.toList()) } }
    val q = query.trim()
    val past = g.days.filter { it.id != todayKey && it.nonEmpty.isNotEmpty() }.filter { d -> q.isEmpty() || d.nonEmpty.any { trkPlain(it).contains(trkPlain(q)) } }
    Screen(L("نِعم اليوم"), icon = "gift", iconColor = "orange") {
        // today
        GCard(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp), corner = 24.dp) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(L("ما الأشياء الجميلة اللي صارت لك اليوم؟"), size = 19.sp, weight = FontWeight.ExtraBold)
                    Txt(TrkDay.dateText(System.currentTimeMillis()), size = 14.sp, color = t.sub)
                }
                val st = g.streak
                if (st > 0) { Spacer(Modifier.width(8.dp)); Txt(L("🔥 {0} يوم", trkN(st)), Modifier.clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 5.dp), size = 14.sp, weight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until GratitudeStore.lineCount) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 12.dp).size(28.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Txt(trkN(i + 1), size = 15.sp, weight = FontWeight.ExtraBold, color = t.accent)
                        }
                        Spacer(Modifier.width(10.dp))
                        LineField(lines[i], { v -> lines[i] = v; saved = false; g.set(todayKey, lines.toList()) }, Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (saved) L("تم الحفظ ✅") else L("حفظ"), { g.set(todayKey, lines.toList()); saved = true; Haptics.tick(); focus.clearFocus() },
                Modifier.fillMaxWidth(), icon = if (saved) "check" else "square.and.arrow.down")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            PIcon("lock.iphone", t.sub, 16.dp); Spacer(Modifier.width(6.dp)); Txt(L("تُحفظ في جهازك فقط"), size = 13.sp, weight = FontWeight.SemiBold, color = t.sub)
        }
        if (g.days.any { it.id != todayKey }) {
            GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
                Txt(L("الأيام السابقة"), size = 17.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                TField(query, { query = it }, L("ابحث في نِعمك"))
                Spacer(Modifier.height(6.dp))
                if (past.isEmpty()) Txt(L("لا توجد نتائج"), size = 14.sp, color = t.sub)
                past.forEachIndexed { i, d ->
                    if (i > 0) Hr()
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.show { GratitudeEditor(d) } }, {
                        Sheets.confirm(L("حذف هذا اليوم؟"), TrkDay.dateText(GratitudeStore.date(d.id), true), L("حذف"), destructive = true) { g.delete(d.id) }
                    })).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(TrkDay.dateText(GratitudeStore.date(d.id)), size = 12.sp, weight = FontWeight.Bold, color = t.accent)
                        d.nonEmpty.forEach { l -> Txt("• $l", size = 14.sp, maxLines = 2) }
                    }
                }
            }
        }
        val (h, m) = g.remindAt
        TrkReminderCard(L("تذكير مسائي"), g.remindOn, { g.remindOn = it }, h, m) { hh, mm -> g.setRemindAt(hh, mm) }
    }
}

@Composable
internal fun GratitudeEditor(day: GratDay) {
    val t = tt()
    val lines = remember(day.id) { mutableStateListOf<String>().apply { addAll((day.lines + List(GratitudeStore.lineCount) { "" }).take(GratitudeStore.lineCount)) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(L("إلغاء"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.close() })).padding(8.dp), color = t.accent, size = 16.sp)
        Txt(L("تعديل"), Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Txt(L("حفظ"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ GratitudeStore.set(day.id, lines.toList()); Sheets.close() })).padding(8.dp), color = t.accent, size = 16.sp, weight = FontWeight.Bold)
    }
    SectionTitle(TrkDay.dateText(GratitudeStore.date(day.id), year = true), icon = "calendar", color = "orange")
    for (i in 0 until GratitudeStore.lineCount) LineField(lines[i], { lines[i] = it })
    Txt(L("تُحفظ في جهازك فقط"), size = 12.sp, color = t.sub)
    SecondaryButton(L("حذف هذا اليوم"), {
        Sheets.confirm(L("حذف هذا اليوم؟"), null, L("حذف"), destructive = true) { GratitudeStore.delete(day.id); Sheets.close() }
    }, Modifier.fillMaxWidth(), icon = "trash")
}
