package com.alsalmi.tafaul

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// W3 Content — المسبحة (TasbeehView.swift), المفضلة (FavoritesView.swift), أبيات الشعر (HomeView.swift PoemsView).

@Composable
fun CtTasbeehBody() {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val t = tt()
    val sel = CtTasbeeh.selected
    Screen(L("المسبحة"), icon = "circle.hexagongrid.fill", iconColor = "teal", spacing = 16.dp, actions = {
        RoundIconButton("dots-three", { Sheets.confirm(L("تصفير كل العدّادات"), destructive = true, confirm = L("تصفير")) { CtTasbeeh.resetAll() } })
    }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CtTasbeeh.adhkar.forEachIndexed { i, s ->
                val on = sel == i
                Box(Modifier.height(42.dp).clip(RoundedCornerShape(50)).background(if (on) t.accent else t.soft).then(clickMod({ CtTasbeeh.selected = i })).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(s, color = if (on) t.onAccent else t.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Txt(L("ذكر · ") + CtTasbeeh.refs[sel], Modifier.fillMaxWidth(), size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.7f), align = TextAlign.Center)
        TranslationBlock("t$sel", 13f, center = true)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Segmented(listOf(L("٣٣"), L("١٠٠")), if (CtTasbeeh.target == 100) 1 else 0, { CtTasbeeh.target = if (it == 1) 100 else 33 }, Modifier.widthIn(max = 220.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(270.dp).clip(CircleShape).background(t.soft).then(clickMod({ CtTasbeeh.increment() })), contentAlignment = Alignment.Center) {
                val p = CtTasbeeh.progress.coerceAtMost(1f)
                Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                    drawArc(t.fg.copy(alpha = 0.15f), 0f, 360f, false, style = Stroke(14.dp.toPx()))
                    drawArc(t.accent, -90f, 360f * p, false, style = Stroke(14.dp.toPx(), cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(CtTasbeeh.adhkar[sel], Modifier.padding(horizontal = 30.dp), color = t.fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                    Txt("${CtTasbeeh.count}", size = 76.sp, weight = FontWeight.ExtraBold)
                    Txt(if (CtTasbeeh.count >= CtTasbeeh.target) L("اكتملت ✓") else L("من {0}", CtTasbeeh.target), size = 15.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((title, n) in listOf(L("الدورات") to CtTasbeeh.rounds, L("المجموع") to CtTasbeeh.total))
                GCard(Modifier.weight(1f).height(68.dp), padding = PaddingValues(8.dp), corner = 18.dp) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Txt("$n", size = 20.sp, weight = FontWeight.Bold); Txt(title, size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                    }
                }
            GCard(Modifier.weight(1f).height(68.dp), onClick = { CtTasbeeh.reset() }, padding = PaddingValues(8.dp), corner = 18.dp) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    PIcon("arrow.counterclockwise", t.fg, 22.dp); Txt(L("تصفير"), size = 12.sp, weight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Actions for a phrase (share image / text / copy / favourite). */
@Composable
fun ColumnScope.CtPhraseMenu(p: Phrase) {
    Txt(p.typeTitle, size = 17.sp, weight = FontWeight.Bold)
    ListRow(L("بطاقة ستوري"), "sparkle", "pink", onClick = { Sheets.close(); showStoryCardSheet(StoryCardPayload.fromPhrase(p)) }, trailing = {})
    ListRow(L("مشاركة كنص"), "text.quote", "blue", onClick = { Sheets.close(); PhraseStore.shareText(p) }, trailing = {})
    ListRow(L("نسخ"), "doc.on.doc", "teal", onClick = { Sheets.close(); ctCopy(p.text) }, trailing = {})
    val fav = PhraseStore.isFavorite(p.id)
    ListRow(if (fav) L("إزالة من المفضلة") else L("المفضلة"), "star.fill", "yellow", onClick = { Sheets.close(); PhraseStore.toggleFavorite(p.id) }, trailing = {})
}

@Composable
fun CtFavoritesBody() {
    Prefs.watch(); CtAdhkar.ver.intValue
    val t = tt()
    val phrases = PhraseStore.favorites.mapNotNull { Phrases.byId(it) }
    val fx = CtAdhkar.favs.sorted().mapNotNull { CtAdhkar.byId(it) }
    Screen(L("المفضلة ⭐"), icon = "star.circle.fill", iconColor = "yellow") {
        if (phrases.isEmpty() && fx.isEmpty()) {
            Spacer(Modifier.height(60.dp))
            EmptyState("star", "yellow", L("ما فيه مفضلة للحين"), L("اضغط ☆ تحت أي عبارة تعجبك عشان تحفظها هنا"))
        }
        for (p in phrases) GCard(Modifier.fillMaxWidth(), onClick = { PhraseStore.set(p); Nav.go("home") }, onLongClick = { Sheets.show { CtPhraseMenu(p) } }, padding = PaddingValues(14.dp)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.width(5.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Brush.verticalGradient(p.category.colors)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CtArabic {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            p.prefix?.let { Text(it, Modifier.fillMaxWidth(), color = t.sub, fontSize = 12.sp) }
                            Text(p.text, Modifier.fillMaxWidth(), color = t.fg, fontFamily = AppFont.current.family, fontSize = AppFont.current.size(17f), lineHeight = 28.sp)
                        }
                    }
                    TranslationBlock(p.trKey, 13f)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PIcon(p.category.symbol, t.sub, 14.dp)
                        Txt(p.category.title + " · " + p.sourceLine, Modifier.weight(1f), size = 12.sp, color = t.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        RoundIconButton("star.fill", { PhraseStore.toggleFavorite(p.id) }, size = 32.dp, tint = CtStarColor)
                    }
                }
            }
        }
        if (fx.isNotEmpty()) {
            SectionTitle(L("من أذكاري ودعائي"), icon = "hands.sparkles.fill", color = "teal")
            for (x in fx) GCard(Modifier.fillMaxWidth(), onLongClick = { Sheets.show { Txt(x.typeTitle, size = 17.sp, weight = FontWeight.Bold); ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(x.text) }, trailing = {}); ListRow(L("إزالة من المفضلة"), "star.fill", "yellow", onClick = { Sheets.close(); CtAdhkar.toggleFav(x.id) }, trailing = {}) } }, padding = PaddingValues(14.dp)) {
                CtArabic {
                    Text(x.text, Modifier.fillMaxWidth(), color = t.fg, fontFamily = if (x.isQuran) Fonts.quran else AppFont.current.family,
                        fontSize = if (x.isQuran) 19.sp else AppFont.current.size(17f), lineHeight = if (x.isQuran) 36.sp else 28.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(x.sourceLine, Modifier.weight(1f), size = 12.sp, color = t.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RoundIconButton("star.fill", { CtAdhkar.toggleFav(x.id) }, size = 32.dp, tint = CtStarColor)
                }
            }
        }
    }
}

@Composable
fun CtPoemsBody() {
    Prefs.watch(); Extras.version.intValue
    val t = tt()
    var cat by remember { mutableStateOf<String?>(null) }
    val verses = remember { Phrases.all.filter { it.kind == Kind.verse } }
    val list = verses.filter { cat == null || it.category.name == cat }
    val extra = if (cat == null) Extras.poetry.filter { it.kind == "poetry" || it.kind == "text" } else emptyList()
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(L("أبيات الشعر ({0})", Lang.num(verses.size)), "quotes", "violet", Nav.depth > 0)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = TabBarSpace + 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item(key = "chips") { CtChips(listOf(L("الكل") to null) + Category.poetry.map { it.title to it.name }, cat) { cat = it } }
                if (list.isEmpty()) item { EmptyState("quotes", "violet", L("لا توجد أبيات")) }
                items(list, key = { it.id }) { p ->
                    GCard(Modifier.fillMaxWidth(), onLongClick = { Sheets.show { CtPhraseMenu(p) } }, padding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CtArabic { Text(p.text, Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Center, fontFamily = AppFont.current.family, fontSize = AppFont.current.size(18f), lineHeight = 32.sp) }
                            TranslationBlock(p.trKey, 14f, center = true)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("— " + p.sourceLine, Modifier.weight(1f), color = t.sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                val fav = PhraseStore.isFavorite(p.id)
                                RoundIconButton("star.fill", { PhraseStore.toggleFavorite(p.id) }, size = 34.dp, tint = if (fav) CtStarColor else t.sub)
                                PhraseInfoButton(p)
                            }
                        }
                    }
                }
                if (extra.isNotEmpty()) {
                    item(key = "extraHead") { SectionTitle(L("أبيات مضافة"), icon = "quotes", color = "violet") }
                    items(extra, key = { "x:" + it.id }) { p ->
                        GCard(Modifier.fillMaxWidth(), onLongClick = { Sheets.show { ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(p.ar) }, trailing = {}) } }, padding = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CtArabic { Text(p.ar, Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Center, fontFamily = AppFont.current.family, fontSize = AppFont.current.size(18f), lineHeight = 32.sp) }
                                p.translation?.let { tr -> if (Tr.enabled) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { ApproxNote(); Text(tr, color = t.fg, fontSize = 14.sp) } }
                                val line = listOfNotNull(p.poet, p.source).joinToString(" — ")
                                if (line.isNotEmpty()) Text("— $line", color = t.sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                item(key = "foot") {
                    Txt(L("كل بيت منقول حرفيًا من ديوان شاعره أو من مصدر موثوق فتحناه، مع اسم الشاعر والمصدر (اضغط ⓘ). ما كانت نسبته مشكوكًا فيها لم يُدرج."),
                        Modifier.fillMaxWidth().padding(8.dp), size = 12.sp, color = t.sub, align = TextAlign.Center)
                }
            }
        }
    }
}
