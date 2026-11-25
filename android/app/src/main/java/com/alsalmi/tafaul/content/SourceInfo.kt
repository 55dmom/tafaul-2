package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject

// W3 Content — «المصدر والتصنيف» (port of App/SourceInfo.swift): type, reference and grading shown on demand (ⓘ).

data class CtSourceDetail(
    val type: String, val text: String, val ref: String? = null, val full: String? = null, val grade: String? = null,
    val note: String? = null, val disputed: Boolean = false, val motivational: Boolean = false, val quran: Boolean = false,
    val verse: Boolean = false, val url: String? = null,
)

/** Resources/phrase_sources.json: full reference + grading per phrase id. */
object CtSourceDB {
    class Entry(val ref: String?, val full: String?, val grade: String?, val note: String?, val status: String?)
    val phrases: Map<String, Entry> by lazy {
        runCatching {
            val o = JSONObject(App.ctx.assets.open("phrase_sources.json").bufferedReader().readText())
            fun JSONObject.s(k: String) = if (has(k) && !isNull(k)) getString(k) else null
            o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Entry(it.s("ref"), it.s("full"), it.s("grade"), it.s("note"), it.s("status")) } }
        }.getOrDefault(emptyMap())
    }
}

val Phrase.sourceDetail: CtSourceDetail get() {
    if (kind == Kind.phrase) return CtSourceDetail(typeTitle, text, motivational = true)
    if (kind == Kind.verse) {
        val m = Phrases.verseMeta[id]
        var who = source ?: ""
        m?.era?.takeIf { it.isNotEmpty() }?.let { who += " ($it)" }
        val note = if (id in Phrases.attributedOnly) L("المصادر تذكره منسوبًا إلى الشاعر (يُنسب إليه)، لا من ديوانه المحقق.") else null
        return CtSourceDetail(typeTitle, text, ref = who, full = m?.source, note = note, verse = true, url = m?.url)
    }
    val e = CtSourceDB.phrases[id.toString()]
    return CtSourceDetail(typeTitle, text, ref = source, full = e?.full, grade = e?.grade, note = e?.note, disputed = disputed)
}

/** «ذكر · مسلم ٢٦٩٢» with an amber «مختلف في درجته» tag when graders differ. */
@Composable
fun CtSourceChip(line: String, disputed: Boolean = false, label: String = L("مختلف في درجته"), modifier: Modifier = Modifier, color: Color? = null) {
    val t = tt()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Txt(line, Modifier.weight(1f, fill = false), size = 12.sp, weight = FontWeight.SemiBold, color = color ?: t.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (disputed) Txt(label, Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF9500).copy(alpha = 0.28f)).padding(horizontal = 6.dp, vertical = 2.dp), size = 10.sp, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** The small ⓘ that opens the source sheet (a dialog, so it also works on top of a bottom sheet). */
@Composable
fun CtInfoButton(tint: Color? = null, detail: () -> CtSourceDetail) {
    var show by remember { mutableStateOf<CtSourceDetail?>(null) }
    RoundIconButton("info.circle", { show = detail() }, size = 34.dp, tint = tint ?: tt().sub)
    show?.let { d -> CtSourceDialog(d) { show = null } }
}

@Composable
fun CtSourceDialog(d: CtSourceDetail, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
            val t = tt()
            Column(
                Modifier.fillMaxWidth(0.94f).heightIn(max = 640.dp).clip(RoundedCornerShape(26.dp))
                    .background(if (t.dark) Color(0xFF15191F) else Color(0xFFF7F7F9)).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { CtSourceSheetContent(d, onClose) }
        }
    }
}

/** (title, body, isWarning) rows, as SourceSheet. */
fun CtSourceDetail.rows(): List<Triple<String, String, Boolean>> {
    val d = this
    val r = ArrayList<Triple<String, String, Boolean>>()
    if (d.motivational) r.add(Triple("", L("عبارة تحفيزية عامة من كتابة التطبيق. ليست آيةً ولا حديثًا، ولا قولًا منسوبًا لأحد."), false))
    if (d.verse) {
        d.ref?.let { r.add(Triple(L("الشاعر"), it, false)) }
        d.full?.let { r.add(Triple(L("المصدر"), it, false)) }
        d.url?.let { r.add(Triple(L("رابط المصدر"), it, false)) }
        d.note?.let { r.add(Triple(L("ملاحظة"), it, false)) }
        r.add(Triple("", L("بيت من الشعر العربي القديم، منقول حرفيًا من المصدر المذكور (فتحناه وطابقناه)، ونسبته للشاعر مؤكدة من ديوانه أو من مصدر موثوق. ليس نصًا شرعيًا."), false))
        return r
    }
    (d.full ?: d.ref)?.let { r.add(Triple(L("المصدر"), it, false)) }
    d.grade?.let { r.add(Triple(if (d.quran) L("سبب الذكر ودرجته") else L("الدرجة ومن حكم بها"), it, false)) }
    if (d.disputed) r.add(Triple(L("تنبيه"), if (d.quran) L("الآية من القرآن قطعًا، والخلاف إنما هو في الحديث الذي يذكر قراءتها في هذا الموضع: صححه بعض المحدّثين وتكلّم فيه غيرهم.") else L("اختلف المحدّثون في درجته: صححه بعضهم وضعّفه أو أعلّه غيرهم. أُبقي مع هذه العلامة ولا يظهر في الأدوات ولا الإشعارات."), true))
    d.note?.let { r.add(Triple(L("ملاحظة"), it, false)) }
    if (!d.motivational) r.add(Triple("", L("الألفاظ والأحكام رُوجعت في الدرر السنية (dorar.net) وsunnah.com، والآيات من نص مشروع تنزيل (tanzil.net). القاعدة: الصحيح فقط، وما اختلف فيه عليه علامة."), false))
    return r
}

@Composable
fun CtSourceSheetContent(d: CtSourceDetail, onClose: () -> Unit) {
    val t = tt()
    val green = Color(0xFF34C759); val orange = Color(0xFFFF9500)
    val status = when {
        d.motivational -> L("ليست نصًا شرعيًا")
        d.verse -> L("✓ موثّق المصدر")
        d.disputed && !d.quran -> L("⚠︎ مختلف في درجته")
        d.quran -> L("✓ نص المصحف")
        else -> L("✓ صحيح")
    }
    val statusColor = if (d.motivational) t.sub else if (d.disputed && !d.quran && !d.verse) orange else green
    Row(verticalAlignment = Alignment.CenterVertically) {
        PIcon("info.circle", t.accent, 20.dp); Spacer(Modifier.width(8.dp))
        Txt(d.type, Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold)
        Txt(status, size = 12.sp, weight = FontWeight.Bold, color = statusColor)
        Spacer(Modifier.width(10.dp))
        Txt(L("تم"), Modifier.clip(RoundedCornerShape(50)).then(clickMod(onClose)).padding(horizontal = 10.dp, vertical = 6.dp), size = 16.sp, weight = FontWeight.SemiBold, color = t.accent)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Text(
            d.text, Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(14.dp)).padding(12.dp),
            color = t.fg, fontSize = if (d.quran) 20.sp else 16.sp, lineHeight = if (d.quran) 36.sp else 26.sp,
            fontFamily = if (d.quran) Fonts.quran else Fonts.ui, maxLines = 6, overflow = TextOverflow.Ellipsis,
        )
    }
    for ((title, body, warn) in d.rows()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title.isNotEmpty()) Txt(title, size = 13.sp, weight = FontWeight.Bold, color = t.sub)
            SelectionContainer {
                // Source / grading lines are references (no emoji); plain Text keeps them selectable.
                Text(body, color = if (warn) orange else if (title.isEmpty()) t.sub else t.fg, fontSize = if (title.isEmpty()) 13.sp else 16.sp, lineHeight = if (title.isEmpty()) 19.sp else 24.sp)
            }
        }
    }
}
