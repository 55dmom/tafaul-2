package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Port of iOS MushafHome (App/Mushaf.swift): «تابع من حيث وقفت», «ختمتي», last reading, surahs · juz · bookmarks, search.

object MushafHomeState { val section = mutableIntStateOf(0); val query = mutableStateOf("") }

private fun openFocus(g: Int) { val (s, a) = MushafData.locate(g); Nav.push("mushaf", "sura=$s&ayah=$a") }

/** Card-like grouped rows inside a LazyColumn (iOS inset-grouped List). */
private fun Modifier.groupItem(i: Int, n: Int, bg: Color): Modifier {
    val r = 18.dp
    val shape = RoundedCornerShape(topStart = if (i == 0) r else 0.dp, topEnd = if (i == 0) r else 0.dp, bottomStart = if (i == n - 1) r else 0.dp, bottomEnd = if (i == n - 1) r else 0.dp)
    return this.clip(shape).background(bg)
}

@Composable
fun MushafHome() {
    Prefs.watch()
    MushafMarks.ensure(); MushafStop.ensure()
    val ready = MushafData.ready.value
    LaunchedEffect(Unit) { MushafData.loadAsync() }
    when (ready) {
        null -> Screen(L("المصحف"), icon = "book-open", iconColor = "green") { Txt(L("جارٍ فتح المصحف…"), Modifier.fillMaxWidth().padding(top = 40.dp), color = tt().sub, align = TextAlign.Center) }
        false -> MushafRefused()
        true -> HomeList()
    }
}

@Composable
private fun HomeList() {
    val t = tt()
    val accent = t.accent
    val rowBg = if (t.dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.82f)
    val q = MushafHomeState.query.value
    var results by remember { mutableStateOf<List<Int>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(q) {
        if (q.isBlank()) { results = emptyList(); searching = false; return@LaunchedEffect }
        delay(300); searching = true
        results = withContext(Dispatchers.Default) { MushafSearch.search(q) }
        searching = false
    }
    val uri = LocalUriHandler.current
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(L("المصحف"), icon = "book-open", iconColor = "green")
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = TabBarSpace), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    item { TField(q, { MushafHomeState.query.value = it }, L("ابحث في نص القرآن")); Spacer(Modifier.height(12.dp)) }
                    if (q.isNotBlank()) searchSection(results, searching, accent, rowBg)
                    else {
                        val sg = MushafStop.g.value
                        val lab = MushafStop.label
                        if (sg != null && lab != null) item {
                            Row(Modifier.fillMaxWidth().groupItem(0, 1, rowBg).clickable { openFocus(sg) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.75f)))), contentAlignment = Alignment.Center) { PIcon("bookmark-simple", Color.White, 20.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(L("تابع من حيث وقفت"), size = 17.sp, weight = FontWeight.Bold)
                                    Txt("($lab)", size = 14.sp, color = t.sub)
                                }
                                RoundIconButton("trash", { MushafStop.clear() }, size = 32.dp, tint = t.sub)
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        if (Remote.flag("show_khatma", true)) item { KhatmaMushafRow(); Spacer(Modifier.height(12.dp)) }
                        val last = MushafMarks.last.value
                        if (last != null) item {
                            Row(Modifier.fillMaxWidth().groupItem(0, 1, rowBg).clickable { openFocus(last) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.75f)))), contentAlignment = Alignment.Center) { PIcon("book-open", Color.White, 20.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(L("آخر قراءة"), size = 17.sp, weight = FontWeight.Bold)
                                    Txt(Mushaf.place(last), size = 14.sp, color = t.sub)
                                }
                                PIcon("caret-right", t.sub, 16.dp)
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        item {
                            Segmented(listOf(L("السور"), L("الأجزاء"), L("العلامات")), MushafHomeState.section.intValue, { MushafHomeState.section.intValue = it })
                            Spacer(Modifier.height(12.dp))
                        }
                        when (MushafHomeState.section.intValue) {
                            0 -> items(114, key = { "s$it" }) { i -> SurahRow(i + 1, i, 114, accent, rowBg) }
                            1 -> items(30, key = { "j$it" }) { i -> JuzRow(i + 1, i, 30, accent, rowBg) }
                            else -> markRows(accent, rowBg)
                        }
                        item {
                            Spacer(Modifier.height(16.dp))
                            Txt(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."), Modifier.padding(horizontal = 6.dp), size = 12.sp, color = t.sub)
                            Txt("tanzil.net", Modifier.padding(horizontal = 6.dp, vertical = 4.dp).clickable { runCatching { uri.openUri("https://tanzil.net") } }, size = 12.sp, color = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumBadge(n: Int, accent: Color) {
    Box(Modifier.size(34.dp).border(1.5.dp, accent.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
        Txt(Mushaf.ar(n), size = 13.sp, weight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun RowDivider(i: Int, n: Int, bg: Color) {
    if (i < n - 1) Box(Modifier.fillMaxWidth().background(bg).padding(start = 58.dp)) { Box(Modifier.fillMaxWidth().height(0.6.dp).background(tt().divider)) }
}

@Composable
private fun SurahRow(s: Int, i: Int, n: Int, accent: Color, bg: Color) {
    val t = tt()
    val info = MushafMeta.surahs[s - 1]
    Column {
        Row(Modifier.fillMaxWidth().groupItem(i, n, bg).clickable { Nav.push("mushaf", "sura=$s") }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NumBadge(s, accent); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(info.name, color = t.fg, fontFamily = Fonts.quran, fontSize = 20.sp, lineHeight = 36.sp)
                Txt((if (Lang.isArabic) "" else info.tname + " · ") + (if (info.medinan) L("مدنية") else L("مكية")) + " · " + L("آياتها {0}", Mushaf.ar(info.ayas)), size = 12.sp, color = t.sub)
            }
        }
        RowDivider(i, n, bg)
    }
}

@Composable
private fun JuzRow(j: Int, i: Int, n: Int, accent: Color, bg: Color) {
    val t = tt()
    val (s, a) = MushafMeta.juz[j - 1]
    Column {
        Row(Modifier.fillMaxWidth().groupItem(i, n, bg).clickable { Nav.push("mushaf", "juz=$j") }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            NumBadge(j, accent); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(L("الجزء {0}", Mushaf.ar(j)), size = 17.sp, weight = FontWeight.Bold)
                Txt(Mushaf.place(MushafData.global(s, a)), size = 12.sp, color = t.sub)
            }
        }
        RowDivider(i, n, bg)
    }
}

private fun LazyListScope.markRows(accent: Color, bg: Color) {
    val marks = MushafMarks.marks.toList()
    if (marks.isEmpty()) item { Txt(L("لا توجد علامات بعد. اضغط رمز العلامة أثناء القراءة لإضافة علامة."), Modifier.fillMaxWidth().groupItem(0, 1, bg).padding(14.dp), size = 15.sp, color = tt().sub) }
    items(marks.size, key = { "m${marks[it]}" }) { i ->
        val g = marks[i]
        val t = tt()
        Column {
            Row(Modifier.fillMaxWidth().groupItem(i, marks.size, bg).clickable { openFocus(g) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { PIcon("bookmark-simple", Color(0xFFF2994A), 16.dp); Spacer(Modifier.width(6.dp)); Txt(Mushaf.place(g), size = 14.sp, weight = FontWeight.Bold) }
                    Text(MushafData.ayat[g], color = t.fg, fontFamily = Fonts.quran, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 34.sp)
                }
                RoundIconButton("trash", { MushafMarks.remove(g) }, size = 32.dp, tint = t.sub)
            }
            RowDivider(i, marks.size, bg)
        }
    }
}

private fun LazyListScope.searchSection(results: List<Int>, searching: Boolean, accent: Color, bg: Color) {
    if (results.isNotEmpty()) item { Txt(L("النتائج: {0}", Mushaf.ar(results.size)), Modifier.padding(horizontal = 6.dp, vertical = 6.dp), size = 13.sp, weight = FontWeight.SemiBold, color = accent) }
    if (results.isEmpty()) item {
        if (searching) Box(Modifier.fillMaxWidth().groupItem(0, 1, bg).padding(14.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), color = accent, strokeWidth = 2.dp) }
        else Txt(L("لا توجد نتائج"), Modifier.fillMaxWidth().groupItem(0, 1, bg).padding(14.dp), size = 15.sp, color = tt().sub)
    }
    val shown = results.take(200)
    items(shown.size, key = { "r${shown[it]}" }) { i ->
        val g = shown[i]
        val t = tt()
        Column {
            Column(Modifier.fillMaxWidth().groupItem(i, shown.size, bg).clickable { openFocus(g) }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(Mushaf.place(g), size = 12.sp, weight = FontWeight.Bold, color = accent)
                Text(MushafData.ayat[g], Modifier.fillMaxWidth(), color = t.fg, fontFamily = Fonts.quran, fontSize = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 40.sp)
            }
            RowDivider(i, shown.size, bg)
        }
    }
    if (results.size > 200) item { Txt(L("تظهر أول {0} نتيجة", Mushaf.ar(200)), Modifier.padding(8.dp), size = 12.sp, color = tt().sub) }
}
