package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** v5.4 · tap an ayah → this bottom menu (iOS AyahMenu): info, the two offline tafsirs, and the ayah actions. Qur'an text is shown verbatim from MushafData. */
fun showAyahMenu(g: Int) { Sheets.show { AyahMenuContent(g) } }

@Composable
fun AyahMenuContent(g: Int) {
    val t = tt()
    Prefs.watch()
    val (s, a) = MushafData.locate(g)
    val info = MushafMeta.surahs[s - 1]
    var kind by remember { mutableStateOf(TafsirStore.selected) }
    val tafsir = remember(kind, g) { TafsirStore.text(kind, s, a) }
    val stopOn = MushafStop.g.value == g
    val marked = MushafMarks.contains(g)
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
                    drawPath(TafaulShapes.octagram(c, size.width / 2), t.accent.copy(alpha = 0.16f))
                    drawPath(TafaulShapes.octagram(c, size.width / 2), t.accent, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                }
                Text(Mushaf.digits(a), color = t.accent, fontFamily = Fonts.quran, fontSize = 13.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Txt("سورة " + info.name, size = 17.sp, weight = FontWeight.Bold)
                Txt(L("الآية {0} · الجزء {1} · صفحة {2}", Mushaf.ar(a), Mushaf.ar(Mushaf.juzOf(g)), Mushaf.ar(MushafPages.page(g))), size = 12.sp, color = t.sub)
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(MushafData.split(g).second, Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(14.dp)).padding(12.dp), color = t.fg, fontFamily = Fonts.quran, fontSize = 22.sp, lineHeight = 44.sp, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (k in TafsirKind.values()) {
                val on = k == kind
                Txt(L(k.titleKey), Modifier.clip(RoundedCornerShape(50)).background(if (on) t.accent else t.soft).clickable { kind = k }.padding(horizontal = 14.dp, vertical = 7.dp),
                    size = 13.sp, weight = FontWeight.Bold, color = if (on) t.onAccent else t.fg)
            }
        }
        if (tafsir != null) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(tafsir, Modifier.fillMaxWidth(), color = t.fg, fontSize = 15.sp, lineHeight = 26.sp, maxLines = 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        } else Txt(L("لا يتوفر تفسير لهذه الآية."), size = 13.sp, color = t.sub)
        SecondaryButton(L("فتح التفسير كاملًا"), { showAyahTafsirSheet(g) }, Modifier.fillMaxWidth(), icon = "book-open-text")
        Txt(L("علّم الآية بلون"), size = 13.sp, weight = FontWeight.SemiBold, color = t.sub)
        val cur = AyahMarks.index(g)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            AyahMarks.palette.forEachIndexed { i, c ->
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(50)).clickable { AyahMarks.setColor(g, if (cur == i) null else i) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (cur == i) 32.dp else 26.dp).background(c.copy(alpha = if (cur == null || cur == i) 1f else 0.45f), RoundedCornerShape(50)))
                    if (cur == i) PIcon("check", Color.White, 16.dp)
                }
            }
        }
        var note by remember(g) { mutableStateOf(AyahMarks.note(g)) }
        OutlinedTextField(note, { note = it.take(2000); AyahMarks.setNote(g, note) }, Modifier.fillMaxWidth(), placeholder = { Text(L("ملاحظتك على هذه الآية")) }, minLines = 2, maxLines = 5)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(if (stopOn) L("إزالة وقفت هنا") else L("وقفت هنا"), "bookmark-simple", Modifier.weight(1f), stopOn) { if (stopOn) MushafStop.clear() else MushafStop.set(g); Sheets.close() }
            Tile(L("علامة"), "bookmark", Modifier.weight(1f), marked) { MushafMarks.toggle(g) }
            Tile(L("ستوري"), "sparkle", Modifier.weight(1f), false) { showStoryCardSheet(StoryCardPayload.fromAyah(g)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(L("نسخ"), "copy", Modifier.weight(1f), false) {
                val txt = MushafData.split(g).second + " ﴿" + Mushaf.digits(a) + "﴾ [" + info.name + "]"
                runCatching { (App.ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("ayah", txt)) }
                Sheets.close()
            }
            if (HifzFeatures.on) Tile(L("حفظ"), "brain", Modifier.weight(1f), false) { Sheets.close(); Nav.push("hifz", "page=" + MushafPages.page(g)) }
            if (ReciteFeatures.on) Tile(L("استماع"), "play", Modifier.weight(1f), false) { Sheets.close(); RecitePlayer.play(g) }
        }
        if (ReciteFeatures.on) SecondaryButton(L("القارئ: {0}", Recite.currentReciter.shortAr), { showReciterSheet() }, Modifier.fillMaxWidth(), icon = "headphones")
    }
}

@Composable
private fun Tile(label: String, icon: String, modifier: Modifier, on: Boolean, onClick: () -> Unit) {
    val t = tt()
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(if (on) t.accent.copy(alpha = 0.16f) else t.soft).clickable { onClick() }.padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PIcon(icon, if (on) t.accent else t.fg, 20.dp)
        Txt(label, size = 12.sp, weight = FontWeight.SemiBold, color = if (on) t.accent else t.fg)
    }
}
