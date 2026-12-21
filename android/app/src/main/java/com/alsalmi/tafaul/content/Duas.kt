package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// W3 Content — «دعائي» + «اقتراح» (port of App/Duas.swift).

val CtStarColor = Color(0xFFFFCC00)

/** Horizontal filter chips. */
@Composable
fun CtChips(options: List<Pair<String, String?>>, selected: String?, onSelect: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((title, v) in options) Pill(title, selected == v, onClick = { onSelect(v) })
    }
}

/** Search field with a magnifier. */
@Composable
fun CtSearch(q: String, onChange: (String) -> Unit, placeholder: String) {
    val t = tt()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PIcon("magnifying-glass", t.sub, 18.dp)
        androidx.compose.foundation.text.BasicTextField(
            q, onChange, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 13.dp), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = t.fg, fontSize = 16.sp, fontFamily = Fonts.ui),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(t.accent),
            decorationBox = { inner -> Box { if (q.isEmpty()) Txt(placeholder, size = 16.sp, color = t.sub, maxLines = 1); inner() } },
        )
        if (q.isNotEmpty()) RoundIconButton("x", { onChange("") }, size = 30.dp, tint = t.sub)
        Spacer(Modifier.width(6.dp))
    }
}

private sealed class DuaLine { class Head(val cat: String) : DuaLine(); class Row(val x: Dhikr) : DuaLine() }

@Composable
fun CtDuasBody(initialQuery: String = "", initialCat: String? = null) {
    Prefs.watch(); Extras.version.intValue; CtAdhkar.ver.intValue
    val t = tt()
    var q by remember { mutableStateOf(initialQuery) }
    var cat by remember { mutableStateOf(initialCat) }    // "★" = favourites
    val all = CtAdhkar.duas
    val dflt = L("أدعية")
    val cats = remember(all) { all.map { it.category ?: dflt }.distinct() }
    val qq = ctPlain(q.trim())
    val favs = CtAdhkar.favs
    val list = all.filter { x ->
        (cat == null || (if (cat == "★") x.id in favs else (x.category ?: dflt) == cat)) &&
            (qq.isEmpty() || ctPlain(x.text + " " + (x.title ?: "") + " " + (x.category ?: "") + " " + L(x.category ?: "")).contains(qq, ignoreCase = true))
    }
    val lines = buildList { for (c in cats) { val l = list.filter { (it.category ?: dflt) == c }; if (l.isNotEmpty()) { add(DuaLine.Head(c)); l.forEach { add(DuaLine.Row(it)) } } } }
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(L("دعائي"), "hands.sparkles.fill", "teal", Nav.depth > 0) { RoundIconButton("textformat.size", { Sheets.show { Txt(L("حجم النص"), size = 18.sp, weight = FontWeight.Bold); CtTextSizeControl() } }) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = TabBarSpace + 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "search") { CtSearch(q, { q = it }, L("ابحث في الأدعية")) }
                item(key = "chips") { CtChips(listOf(L("الكل") to null, L("⭐ المفضلة") to "★") + cats.map { L(it) to it }, cat) { cat = it } }
                if (list.isEmpty()) item(key = "empty") {
                    if (cat == "★") EmptyState("star", "yellow", L("اضغط ☆ على أي دعاء لحفظه هنا"))
                    else EmptyState("magnifying-glass", "slate", L("ما فيه نتائج"))
                }
                items(lines, key = { if (it is DuaLine.Head) "h:" + it.cat else "d:" + (it as DuaLine.Row).x.id }) { l ->
                    when (l) {
                        is DuaLine.Head -> SectionTitle(L(l.cat), icon = "hands.sparkles.fill", color = "teal")
                        is DuaLine.Row -> GCard(Modifier.fillMaxWidth(), onLongClick = { Sheets.show { Txt(L("دعاء"), size = 17.sp, weight = FontWeight.Bold); ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(l.x.text) }, trailing = {}) } }, padding = PaddingValues(16.dp)) { CtDuaRow(l.x) }
                    }
                }
            }
        }
    }
}

@Composable
fun CtDuaRow(x: Dhikr) {
    val t = tt()
    val k = CtTextScale.value.toFloat()
    val pal = t.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CtArabic {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val ti = x.title
                if (!ti.isNullOrEmpty()) Text(ti, Modifier.fillMaxWidth(), color = t.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    x.text, Modifier.fillMaxWidth(), color = t.fg,
                    fontFamily = if (x.kind == "quran") Fonts.quran else AppFont.current.family,
                    fontSize = if (x.kind == "quran") (21 * k).sp else AppFont.current.size(19 * k),
                    lineHeight = if (x.kind == "quran") (21 * k * 2f).sp else (19 * k * 1.7f).sp,
                )
            }
        }
        if (x.kind == "quran") QuranMeaningView(x.trBase)
        else x.translation(null)?.let { tr -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { ApproxNote(); Text(tr, color = t.fg, fontSize = 14.sp, lineHeight = 21.sp) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (x.count > 1) Txt(L("{0} مرات", Lang.num(x.count)), size = 12.sp, weight = FontWeight.SemiBold, color = t.sub)
            Spacer(Modifier.weight(1f))
            val fav = CtAdhkar.isFav(x.id)
            RoundIconButton("star.fill", { CtAdhkar.toggleFav(x.id) }, size = 34.dp, tint = if (fav) CtStarColor else t.sub)
            RoundIconButton("square.and.arrow.up", { ctShareDhikr(x, null, pal) }, size = 34.dp, tint = t.fg.copy(alpha = 0.8f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CtSourceChip(x.sourceLine, x.disputed, x.disputedLabel, Modifier.weight(1f, fill = false))
            CtInfoButton { x.detail }
        }
    }
}

// MARK: «اقتراح»: a random dua / dhikr / tasbeeh from the app's verified content only

class CtSuggestion(val id: String, val text: String, val label: String, val count: Int = 1, val tasbeeh: Int? = null,
                   val phraseID: Int? = null, val dhikrID: String? = null, val ref: String? = null)

object CtSuggest {
    fun pool(): List<CtSuggestion> {
        val out = ArrayList<CtSuggestion>()
        CtTasbeeh.adhkar.forEachIndexed { i, s -> out.add(CtSuggestion("t$i", s, L("تسبيح"), tasbeeh = i, phraseID = Phrases.all.firstOrNull { it.text == s }?.id, ref = CtTasbeeh.refs[i])) }
        for (p in Phrases.all) if (p.category == Category.adhkar && (p.kind == Kind.dhikr || p.kind == Kind.dua) && !p.disputed)
            out.add(CtSuggestion("p${p.id}", p.text, if (p.kind == Kind.dua) L("دعاء") else L("ذكر"), phraseID = p.id, ref = p.source))
        for (x in CtAdhkar.all + CtAdhkar.duas) if ((x.kind == "dhikr" || x.kind == "dua") && !x.disputed)
            out.add(CtSuggestion("d" + x.id, x.text, if (x.kind == "dua") L("دعاء") else L("ذكر"), count = x.count, dhikrID = x.id, ref = x.ref))
        return out
    }
    val cur = mutableStateOf<CtSuggestion?>(null)
    private var cache: List<CtSuggestion> = emptyList()
    fun next() {
        if (cache.isEmpty()) cache = pool()
        var n = cache.randomOrNull()
        if (cache.size > 1) while (n?.id == cur.value?.id) n = cache.randomOrNull()
        cur.value = n; Haptics.tick()
    }
    fun detail(c: CtSuggestion): CtSourceDetail {
        c.phraseID?.let { Phrases.byId(it) }?.let { return it.sourceDetail }
        c.dhikrID?.let { CtAdhkar.byId(it) }?.let { return it.detail }
        return CtSourceDetail(c.label, c.text, ref = c.ref, full = c.ref, grade = L("صحيح — رواه مسلم"))
    }
    fun isFav(c: CtSuggestion): Boolean = c.phraseID?.let { PhraseStore.isFavorite(it) } ?: c.dhikrID?.let { CtAdhkar.isFav(it) } ?: false
    fun toggleFav(c: CtSuggestion) { val p = c.phraseID; if (p != null) PhraseStore.toggleFavorite(p) else c.dhikrID?.let { CtAdhkar.toggleFav(it) }; Haptics.tick() }
    fun share(c: CtSuggestion) {
        val p = c.phraseID?.let { Phrases.byId(it) } ?: Phrase(0, c.text, Category.adhkar, if (c.label == L("دعاء")) Kind.dua else Kind.dhikr, null)
        showStoryCardSheet(StoryCardPayload.fromPhrase(p))
    }
}

@Composable
fun ColumnScope.CtSuggestSheet() {
    Prefs.watch()
    val t = tt()
    LaunchedEffect(Unit) { if (CtSuggest.cur.value == null) CtSuggest.next() }
    val c = CtSuggest.cur.value
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        ThemedGlyph("lightbulb", "gold", 20.dp); Spacer(Modifier.width(6.dp)); Txt(L("اقتراح"), size = 17.sp, weight = FontWeight.Bold)
    }
    if (c != null) GCard(Modifier.fillMaxWidth(), padding = PaddingValues(22.dp), corner = 30.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt(c.label, Modifier.clip(RoundedCornerShape(50)).background(t.soft).padding(horizontal = 12.dp, vertical = 5.dp), size = 13.sp, weight = FontWeight.Bold)
            CtArabic {
                Text(c.text, Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Center, fontFamily = AppFont.current.family,
                    fontSize = AppFont.current.size(if (c.text.length > 120) 20f else 26f), fontWeight = FontWeight.Bold,
                    lineHeight = (if (c.text.length > 120) 34 else 44).sp)
            }
            if (c.count > 1) Txt(L("التكرار: {0} مرات", Lang.num(c.count)), size = 15.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.75f))
            if (c.ref != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.ref, color = t.fg.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                CtInfoButton { CtSuggest.detail(c) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PrimaryButton(L("اقتراح آخر"), { CtSuggest.next() }, Modifier.weight(1f), icon = "arrow.triangle.2.circlepath")
        if (c != null && (c.phraseID != null || c.dhikrID != null)) {
            val on = CtSuggest.isFav(c)
            Box(Modifier.size(54.dp).clip(CircleShape).background(t.soft).then(clickMod({ CtSuggest.toggleFav(c) })), contentAlignment = Alignment.Center) { PIcon("star.fill", if (on) CtStarColor else t.fg, 26.dp) }
        }
        if (c != null) Box(Modifier.size(54.dp).clip(CircleShape).background(t.soft).then(clickMod({ CtSuggest.share(c) })), contentAlignment = Alignment.Center) { PIcon("square.and.arrow.up", t.fg, 24.dp) }
    }
    val i = c?.tasbeeh
    if (i != null) SecondaryButton(L("ابدأ العد"), { CtTasbeeh.selected = i; Sheets.close(); Nav.go("tasbeeh") }, Modifier.fillMaxWidth(), icon = "circle.hexagongrid.fill")
    Txt(L("من الأذكار والأدعية المدققة في التطبيق"), Modifier.fillMaxWidth(), size = 11.sp, color = t.fg.copy(alpha = 0.55f), align = TextAlign.Center)
}
