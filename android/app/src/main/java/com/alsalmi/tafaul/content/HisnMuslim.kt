package com.alsalmi.tafaul

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.text.Normalizer

// v5.4.1 «حصن المسلم» كاملاً بعدّاد يومي تفاعلي وشريط تقدّم وحفظ تلقائي لليوم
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

object HisnStore {
    private fun key(chapterId: Int): String = "hisn.left.${PDay.of(System.currentTimeMillis())}.$chapterId"

    fun remainMap(chapterId: Int): Map<Int, Int> {
        val raw = Prefs.str(key(chapterId)) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val m = HashMap<Int, Int>(o.length())
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                k.toIntOrNull()?.let { idx -> m[idx] = o.getInt(k) }
            }
            m
        }.getOrDefault(emptyMap())
    }

    private fun saveMap(chapterId: Int, map: Map<Int, Int>) {
        if (map.isEmpty()) { Prefs.remove(key(chapterId)); return }
        val o = JSONObject()
        for ((k, v) in map) o.put(k.toString(), v)
        Prefs.setStr(key(chapterId), o.toString())
    }

    fun remain(c: HisnChapter, index: Int): Int {
        if (index !in c.items.indices) return 0
        return remainMap(c.id)[index] ?: c.items[index].count
    }

    fun finishedItems(c: HisnChapter): Int {
        val m = remainMap(c.id)
        return c.items.indices.count { (m[it] ?: c.items[it].count) <= 0 }
    }

    fun started(c: HisnChapter): Boolean {
        val m = remainMap(c.id)
        return c.items.indices.any { (m[it] ?: c.items[it].count) < c.items[it].count }
    }

    fun progress(c: HisnChapter): Float {
        val total = c.items.sumOf { it.count }
        if (total <= 0) return 0f
        val m = remainMap(c.id)
        val left = c.items.indices.sumOf { maxOf(0, m[it] ?: c.items[it].count) }
        return (total - left).toFloat() / total.toFloat()
    }

    fun firstUnfinished(c: HisnChapter): Int? {
        val m = remainMap(c.id)
        return c.items.indices.firstOrNull { (m[it] ?: c.items[it].count) > 0 }
    }

    /** Returns next unfinished index if this item just reached 0. */
    fun tap(c: HisnChapter, index: Int): Int? {
        if (index !in c.items.indices) return null
        val m = remainMap(c.id).toMutableMap()
        val cur = m[index] ?: c.items[index].count
        if (cur <= 0) return null
        val nextVal = cur - 1
        m[index] = nextVal
        saveMap(c.id, m)
        if (nextVal == 0) {
            Haptics.tick(strong = true)
            val nextIdx = c.items.indices.firstOrNull { (m[it] ?: c.items[it].count) > 0 }
            if (nextIdx == null) {
                Celebrate.fire(L("أتممت {0}", c.title), L("تقبّل الله منك"), withReward = false)
            }
            return nextIdx
        } else {
            Haptics.tick(strong = false)
            return null
        }
    }

    fun resetItem(c: HisnChapter, index: Int) {
        if (index !in c.items.indices) return
        val m = remainMap(c.id).toMutableMap()
        m.remove(index)
        saveMap(c.id, m)
    }

    fun resetChapter(c: HisnChapter) {
        saveMap(c.id, emptyMap())
        Haptics.tick(strong = true)
    }
}

@Composable
fun HisnMuslimScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    var query by remember { mutableStateOf("") }
    var openId by remember { mutableStateOf<Int?>(r.param("chapter")?.toIntOrNull() ?: r.arg?.toIntOrNull()) }
    val chapters = HisnMuslim.chapters
    val open = chapters.firstOrNull { it.id == openId }

    if (open != null) {
        BackHandler { openId = null }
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
    val quickChapters = remember(chapters) {
        listOf("الصباح", "المساء", "النوم").mapNotNull { kw ->
            chapters.firstOrNull {
                val n = HisnMuslim.norm(it.title)
                n.contains(kw) && !n.contains("الاستيقاظ")
            }
        }
    }
    Screen(L("حصن المسلم"), icon = "book.closed.fill", iconColor = "green", scroll = false, padding = 18.dp) {
        Txt(
            L("حصن المسلم من أذكار الكتاب والسنة") + " · " + Lang.num(chapters.size) + " " + L("باباً") +
                " · " + Lang.num(HisnMuslim.totalItems) + " " + L("ذكراً ودعاءً بمصادرها"),
            size = 13.sp, color = t.sub,
        )
        TField(query, { query = it }, L("ابحث في أبواب حصن المسلم وأذكاره…"))
        if (q.isEmpty() && quickChapters.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (qc in quickChapters) {
                    val qDone = HisnStore.finishedItems(qc) == qc.items.size
                    GCard(
                        Modifier,
                        onClick = { openId = qc.id },
                        padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        corner = 50.dp,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PIcon(if (qDone) "checkmark.circle.fill" else "sparkles", t.accent, 14.dp)
                            Txt(qc.title, size = 13.sp, weight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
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
                    val doneCount = HisnStore.finishedItems(c)
                    val total = c.items.size
                    val isDone = total > 0 && doneCount == total
                    val isStarted = !isDone && HisnStore.started(c)
                    GCard(Modifier.fillMaxWidth(), onClick = { openId = c.id }, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(if (isDone) t.accent else t.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Txt(
                                    Lang.num(c.id),
                                    size = 14.sp,
                                    weight = FontWeight.ExtraBold,
                                    color = if (isDone) Color.White else t.accent,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Txt(c.title, size = 16.sp, weight = FontWeight.Bold)
                                Txt(Lang.num(c.items.size) + " " + L("من الأذكار"), size = 12.sp, color = t.sub)
                            }
                            if (isDone) {
                                ThemedGlyph("checkmark.seal.fill", "green", 18.dp)
                            } else if (isStarted) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Txt(Lang.num(doneCount) + "/" + Lang.num(total), size = 11.sp, weight = FontWeight.Bold, color = t.accent)
                                }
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
    Prefs.watch()
    val t = tt()
    val listState = rememberLazyListState()
    var focusIdx by remember(c.id) { mutableStateOf<Int?>(null) }
    var scrollTick by remember(c.id) { mutableIntStateOf(0) }
    val activeFocus = focusIdx ?: HisnStore.firstUnfinished(c)
    val doneCount = HisnStore.finishedItems(c)
    val pct = HisnStore.progress(c)

    LaunchedEffect(scrollTick) {
        if (scrollTick == 0) return@LaunchedEffect
        val target = focusIdx ?: return@LaunchedEffect
        if (target in c.items.indices && listState.layoutInfo.totalItemsCount > 0) {
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    Screen(c.title, icon = "book.closed.fill", iconColor = "green", back = false, scroll = false, padding = 18.dp,
        actions = {
            CtTextSizeControl(compact = true)
            RoundIconButton("arrow.counterclockwise", { HisnStore.resetChapter(c); focusIdx = 0; scrollTick++ }, size = 38.dp)
            RoundIconButton("caret-left", onBack, size = 38.dp)
        }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProgressBar(pct, Modifier.weight(1f), height = 6.dp)
            Txt(Lang.num(doneCount) + " / " + Lang.num(c.items.size), size = 13.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.8f))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = TabBarSpace + 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(c.items.withIndex().toList(), key = { it.index }) { (i, x) ->
                val remain = HisnStore.remain(c, i)
                val done = remain <= 0
                val isFocus = activeFocus == i
                val sc by animateFloatAsState(if (isFocus && !done) 1f else 0.985f, label = "hisnScale")
                GCard(
                    Modifier.fillMaxWidth().scale(sc).alpha(if (done) 0.62f else 1f).animateContentSize(),
                    onClick = {
                        if (!done) {
                            val nextIdx = HisnStore.tap(c, i)
                            if (nextIdx != null) { focusIdx = nextIdx; scrollTick++ }
                        }
                    },
                    onLongClick = {
                        Sheets.show {
                            Txt(c.title, size = 17.sp, weight = FontWeight.Bold)
                            ListRow(L("إعادة هذا الذكر"), "arrow.counterclockwise", "orange", onClick = { Sheets.close(); HisnStore.resetItem(c, i) }, trailing = {})
                            ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(x.text) }, trailing = {})
                            if (Prefs.bool("flag.share_image", true)) {
                                ListRow(L("مشاركة كصورة"), "photo", "pink", onClick = { shareHisnCard(c, x) }, trailing = {})
                            }
                        }
                    },
                    padding = PaddingValues(18.dp),
                    corner = 26.dp,
                    tint = if (isFocus && !done) t.accent else null,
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) {
                            if (x.reference.isNotEmpty()) {
                                Txt(L("المصدر") + ": " + x.reference, size = 12.sp, color = t.sub)
                            }
                        }
                        RoundIconButton("doc.on.doc", { ctCopy(x.text) }, size = 36.dp)
                        if (Prefs.bool("flag.share_image", true)) {
                            RoundIconButton("square.and.arrow.up", { shareHisnCard(c, x) }, size = 36.dp, tint = t.fg.copy(alpha = 0.8f))
                        }
                        CtCounterRing(x.count, remain)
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

private fun shareHisnCard(c: HisnChapter, x: HisnItem) {
    runCatching {
        showStoryCardSheet(
            StoryCardPayload(
                badge = L("حصن المسلم"),
                text = x.text,
                reference = x.reference,
                subtitle = c.title,
                isQuran = false,
            )
        )
    }
}
