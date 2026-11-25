package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/**
 * Approximate translations of adhkar / duas / hadith / poetry (port of `Tr`, App/QuranMeaning.swift).
 * RULE: always under the Arabic original, after the red ApproxNote line. Nothing in Arabic UI or when "showTr" is off.
 * Keys: adhkar JSON id, "p<phrase id>", "t<tasbeeh index>", "<id>#m" evening wording, "<id>#r" virtue line.
 */
object Tr {
    val enabled: Boolean get() = !Lang.isArabic && Prefs.bool("showTr", true)
    /** Translations that came with published adhkar/duas (id → language → text), set by packs (W6). */
    @Volatile var extra: Map<String, Map<String, String>> = emptyMap()
    fun text(key: String): String? {
        if (!enabled) return null
        extra[key]?.let { return it[Lang.current.code] }
        return Lang.table(Lang.current.code, "content")[key]
    }
}

/** Red line between the Arabic and any translation. */
@Composable
fun ApproxNote(center: Boolean = false) {
    Txt(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), size = 11.sp, weight = FontWeight.Bold, color = Color(0xFFE5484D), align = if (center) TextAlign.Center else null)
}

/** Approximate translation of an adhkar / dua / hadith / verse text. Renders nothing in Arabic or when off. */
@Composable
fun TranslationBlock(key: String, size: Float = 15f, center: Boolean = false, modifier: Modifier = Modifier) {
    val t = Tr.text(key) ?: return
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ApproxNote(center)
        Text(t, color = tt().fg, fontSize = size.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start, fontFamily = Fonts.ui)
    }
}

/** QuranEnc translations of the meanings (assets/quran_meanings.json). */
object QuranMeaning {
    class Line(val ref: String, val text: String, val note: String?)
    class Shown(val lines: List<Line>, val partial: Boolean, val title: String, val version: String)
    private val file: JSONObject? by lazy { runCatching { JSONObject(App.ctx.assets.open("quran_meanings.json").bufferedReader().readText()) }.getOrNull() }
    /** The language set for the current UI language (title/version/url and ayat map "s:a" → {t,f}). */
    fun set(): JSONObject? = file?.optJSONObject("langs")?.optJSONObject(Lang.current.code)
    fun shown(id: String): Shown? {
        if (!Tr.enabled) return null
        val f = file ?: return null
        val item = f.optJSONObject("items")?.optJSONObject(id) ?: return null
        val set = set() ?: return null
        val ayat = set.optJSONObject("ayat") ?: return null
        val arr = item.optJSONArray("ayat") ?: return null
        val lines = (0 until arr.length()).mapNotNull { i -> val k = arr.getString(i); ayat.optJSONObject(k)?.let { Line(k, it.optString("t"), it.optString("f").takeIf { s -> s.isNotEmpty() }) } }
        if (lines.isEmpty()) return null
        return Shown(lines, item.optBoolean("partial"), set.optString("title"), set.optString("version"))
    }
}

/** Translation of the meaning of a Qur'an passage, under the Arabic. */
@Composable
fun QuranMeaningView(id: String) {
    val m = QuranMeaning.shown(id) ?: return
    val t = tt()
    Column(Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { PIcon("translate", t.sub, 14.dp); Spacer(Modifier.width(4.dp)); Txt(L("ترجمة معاني القرآن الكريم"), size = 12.sp, weight = FontWeight.Bold, color = t.sub) }
        ApproxNote()
        for (l in m.lines) {
            Text("(${Lang.latinDigits(l.ref)}) " + l.text, color = t.fg, fontSize = 16.sp)
            if (l.note != null) Text(l.note, color = t.sub, fontSize = 12.sp)
        }
        if (m.partial) Txt(L("النص العربي أعلاه جزء من الآية، والترجمة لمعنى الآية كاملة."), size = 11.sp, color = t.sub)
        Text(m.title + " · v" + m.version + " · QuranEnc.com", color = t.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
