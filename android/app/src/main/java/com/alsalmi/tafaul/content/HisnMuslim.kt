package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import org.json.JSONObject
import java.text.Normalizer

// v5.4 «حصن المسلم» كاملاً: كل أبواب الكتاب بتصنيفاتها (الصباح والمساء بابان منفصلان
// كما في النسخة المنقولة) وكل ذكر بعدده ومصدره، داخل هوية تفاؤل وبطاقاتها.
// النصوص والمصادر من hisn_almuslim.json (حصن المسلم للقحطاني؛ نسخة منقولة MIT).

data class HisnItem(val text: String, val count: Int, val reference: String)
data class HisnChapter(val id: Int, val title: String, val items: List<HisnItem>)

object HisnMuslim {
    val chapters: List<HisnChapter> by lazy {
        runCatching {
            val root = JSONObject(App.ctx.assets.open("hisn_almuslim.json").bufferedReader().readText())
            val arr = root.getJSONArray("chapters")
            List(arr.length()) { i ->
                val c = arr.getJSONObject(i)
                val items = c.getJSONArray("items")
                HisnChapter(
                    c.getInt("id"), c.getString("title"),
                    List(items.length()) { j ->
                        val x = items.getJSONObject(j)
                        HisnItem(x.getString("text"), maxOf(1, x.optInt("count", 1)), x.optString("reference"))
                    },
                )
            }
        }.getOrDefault(emptyList())
    }
    val totalItems: Int get() = chapters.sumOf { it.items.size }

    /** بحث بلا تشكيل ولا همزات، في العنوان والنص. */
    fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKD)
        .replace(Regex("[\\u064B-\\u0652\\u0670\\u0640]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي').lowercase().trim()
}

@Composable
fun HisnMuslimScreen(r: Route) {
    val t = tt()
    var query by remember { mutableStateOf("") }
    var openId by remember { mutableStateOf<Int?>(r.param("chapter")?.toIntOrNull() ?: r.arg?.toIntOrNull()) }
    val chapters = HisnMuslim.chapters
    val open = chapters.firstOrNull { it.id == openId }

    if (open != null) {
        HisnChapterScreen(open) { openId = null }
        return
    }
    val q = HisnMuslim.norm(query)
    val shown = remember(q, chapters) {
        if (q.isEmpty()) chapters
        else chapters.filter { c ->
            HisnMuslim.norm(c.title).contains(q) || c.items.any { HisnMuslim.norm(it.text).contains(q) }
        }
    }
    Screen(L("حصن المسلم"), icon = "book.closed.fill", iconColor = "green", scroll = false, padding = 18.dp) {
        Txt(
            L("حصن المسلم من أذكار الكتاب والسنة") + " · " + Lang.num(chapters.size) + " " + L("باباً") +
                " · " + Lang.num(HisnMuslim.totalItems) + " " + L("ذكراً ودعاءً بمصادرها"),
            size = 13.sp, color = t.sub,
        )
        TField(query, { query = it }, L("ابحث في أبواب حصن المسلم وأذكاره…"))
        if (chapters.isEmpty()) {
            EmptyState("book.closed.fill", "green", L("تعذّر تحميل الأذكار"))
        } else if (shown.isEmpty()) {
            EmptyState("magnifying-glass", "green", L("لا نتائج"))
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = TabBarSpace + 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { c ->
                    GCard(Modifier.fillMaxWidth(), onClick = { openId = c.id }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) { Txt(Lang.num(c.id), size = 14.sp, weight = FontWeight.ExtraBold, color = t.accent) }
                            Column(Modifier.weight(1f)) {
                                Txt(c.title, size = 16.sp, weight = FontWeight.Bold)
                                Txt(Lang.num(c.items.size) + " " + L("من الأذكار"), size = 12.sp, color = t.sub)
                            }
                            PIcon("caret-right", t.sub, 16.dp)
                        }
                    }
                }
                item(key = "source") {
                    Txt(
                        L("حصن المسلم من أذكار الكتاب والسنة، سعيد بن علي بن وهف القحطاني. كل ذكر بمصدره كما في الكتاب."),
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
                        size = 12.sp, color = t.fg.copy(alpha = 0.6f), align = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun HisnChapterScreen(c: HisnChapter, onBack: () -> Unit) {
    val t = tt()
    // العدّاد داخل الجلسة فقط: اضغط البطاقة فينقص العدد حتى يكتمل، وطويلاً للإعادة.
    val left = remember(c.id) { mutableStateMapOf<Int, Int>() }
    Screen(c.title, icon = "book.closed.fill", iconColor = "green", back = false, scroll = false, padding = 18.dp,
        actions = { RoundIconButton("caret-left", onBack, size = 40.dp) }) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = TabBarSpace + 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(c.items.withIndex().toList(), key = { it.index }) { (i, x) ->
                val remain = left[i] ?: x.count
                val done = remain <= 0
                GCard(
                    Modifier.fillMaxWidth(),
                    onClick = { if (!done) left[i] = remain - 1 },
                    onLongClick = { left[i] = x.count },
                    padding = PaddingValues(18.dp),
                    corner = 26.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(t.soft)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) { Txt(Lang.num(i + 1), size = 12.sp, weight = FontWeight.Bold) }
                        if (x.count > 1) Txt(L("{0} مرات", Lang.num(x.count)), size = 12.sp, color = t.sub)
                        Spacer(Modifier.weight(1f))
                        if (done) ThemedGlyph("checkmark.seal.fill", "green", 20.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    CtArabic {
                        androidx.compose.material3.Text(
                            x.text, Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Start,
                            fontFamily = AppFont.current.family,
                            fontSize = AppFont.current.size(21f * CtTextScale.value.toFloat()),
                            lineHeight = (21f * CtTextScale.value.toFloat() * 1.75f).sp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            if (x.reference.isNotEmpty()) {
                                Txt(L("المصدر") + ": " + x.reference, size = 12.sp, color = t.sub)
                            }
                        }
                        RoundIconButton("copy", { ctCopy(x.text) }, size = 38.dp)
                        Box(
                            Modifier.size(58.dp).clip(CircleShape)
                                .background(if (done) t.accent.copy(alpha = 0.18f) else t.soft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(
                                if (done) "✓" else Lang.num(remain),
                                size = if (remain >= 100) 15.sp else 19.sp,
                                weight = FontWeight.ExtraBold,
                                color = if (done) t.accent else t.fg,
                            )
                        }
                    }
                }
            }
            item(key = "hint") {
                Txt(
                    L("اضغط البطاقة للعدّ، واضغط طويلاً لإعادة الذكر."),
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    size = 12.sp, color = t.fg.copy(alpha = 0.6f), align = TextAlign.Center,
                )
            }
        }
    }
}
