package com.alsalmi.tafaul

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged

// Port of iOS MushafReader (App/Mushaf.swift): the paged Madani reader (604 pages, RTL swipe, auto-fit, bars toggle on tap,
// tab bar hidden) and the scrolling reader (mushaf.paged = off). The Qur'an characters are shown exactly as in the file.

/** What the reader was opened on (iOS MushafRange). */
class MushafRange(val juz: Boolean, val n: Int, val focus: Int? = null, val page: Int? = null) {
    val span: IntRange get() = if (juz) MushafData.juzRange(n) else MushafData.surahRange(n)
}

private sealed class MBlock(val id: Int) { class Header(val s: Int) : MBlock(-s); class Ayat(val ids: List<Int>) : MBlock(ids.first()) }

private val trOn: Boolean get() = !Lang.isArabic && Prefs.bool("showTr", true)
private val userSize: Float get() = Prefs.double("mushaf.size", 26.0).toFloat().coerceIn(18f, 44f)
private val pagedOn: Boolean get() = Prefs.bool("mushaf.paged", true)
/** Amiri Quran's own line is ≈2.449 em (ascent 1.815 + descent 0.634). */
private const val AMIRI_LINE = 2.449f

private fun pageBlocks(p: Int, perAyah: Boolean): List<MBlock> {
    val out = ArrayList<MBlock>(); val chunk = ArrayList<Int>()
    fun flush() { if (chunk.isNotEmpty()) out.add(MBlock.Ayat(chunk.toList())); chunk.clear() }
    for (g in MushafPages.range(p)) {
        val (s, a) = MushafData.locate(g)
        if (a == 1) { flush(); out.add(MBlock.Header(s)) }
        if (perAyah) { out.add(MBlock.Ayat(listOf(g))); continue }
        chunk.add(g)
    }
    flush(); return out
}

private fun rangeBlocks(span: IntRange, perAyah: Boolean): List<MBlock> {
    val out = ArrayList<MBlock>(); val chunk = ArrayList<Int>(); var chars = 0
    fun flush() { if (chunk.isNotEmpty()) out.add(MBlock.Ayat(chunk.toList())); chunk.clear(); chars = 0 }
    for (g in span) {
        val (s, a) = MushafData.locate(g)
        if (a == 1) { flush(); out.add(MBlock.Header(s)) }
        if (perAyah) { out.add(MBlock.Ayat(listOf(g))); continue }
        val n = MushafData.ayat[g].length
        if (chunk.isNotEmpty() && (chars + n > 420 || chunk.size >= 7)) flush()
        chunk.add(g); chars += n
    }
    flush(); return out
}

private fun pageTitle(p: Int): String {
    val (s, _) = MushafData.locate(MushafPages.range(p).first)
    return if (Lang.isArabic) "سورة " + MushafMeta.surahs[s - 1].name else Mushaf.surahName(s)
}

/** «الآية ٢٥٥ — اللَّهُ لَا إِلَـٰهَ…» parts: (label, first words — characters unchanged). */
private fun stopLabel(g: Int): Pair<String, String> {
    val a = MushafData.locate(g).second
    val w = MushafData.split(g).second.split(' ')
    return L("الآية {0}", Mushaf.ar(a)) to (w.take(3).joinToString(" ") + if (w.size > 3) "…" else "")
}

// ---------------------------------------------------------------- text blocks

/**
 * The ayat of one block as ONE Text in Amiri Quran: each ayah's characters exactly as in the file, then the app's ayah-end
 * ornament (like iOS " ۝" + Arabic-Indic number, accent colour). Android's text stack shapes "۝" + digits as two pieces
 * (the digits land beside the ornament, not inside it — measured in Robolectric), so the ornament is an inline element:
 * the font's own ۝ glyph with the number drawn centred inside it. When it is the «وقفت هنا» ayah, a small ribbon is drawn
 * above that ornament (iOS StopMarkRenderer geometry). The Qur'an characters, their order and their colour are untouched.
 */
@Composable
private fun AyatText(ids: List<Int>, accent: Color, fs: Float, lineMul: Float, focus: Int?, stopG: Int?) {
    val t = tt()
    val ranges = remember(ids) { ArrayList<Triple<Int, Int, Int>>() }   // (start, end, global ayah) in the annotated string
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val annot = remember(ids, accent, focus, stopG) {
        ranges.clear()
        buildAnnotatedString {
            for (g in ids) {
                val st0 = length
                val a = MushafData.locate(g).second
                val txt = MushafData.split(g).second
                if (g == focus) withStyle(SpanStyle(background = accent.copy(alpha = 0.18f))) { append(txt) } else append(txt)
                append(" ")
                appendInlineContent((if (g == stopG) "s" else "o") + a, "\u06DD" + Mushaf.digits(a))
                append(" ")
                ranges.add(Triple(st0, length, g))
            }
        }
    }
    val marks = ids.map { AyahMarks.color(it) }   // per-ayah colour mark (state read → recomposes on change)
    val inline = remember(ids, accent, stopG, fs, marks) {
        ids.associate { g ->
            val a = MushafData.locate(g).second
            val stop = g == stopG
            ((if (stop) "s" else "o") + a) to InlineTextContent(Placeholder(ORN_W.em, ORN_UP.em, PlaceholderVerticalAlign.AboveBaseline)) { AyahOrnament(a, AyahMarks.color(g) ?: accent, stop) }
        }
    }
    Text(
        annot, Modifier.fillMaxWidth().pointerInput(ids) {
            detectTapGestures(
                onTap = { pos ->
                    val l = layout ?: return@detectTapGestures
                    val off = l.getOffsetForPosition(pos)
                    ranges.firstOrNull { off >= it.first && off < it.second }?.let { showAyahMenu(it.third) }
                },
                onLongPress = { showStopSheet(ids) },
            )
        },
        onTextLayout = { layout = it },
        color = t.fg, fontFamily = Fonts.quran, fontSize = fs.sp, lineHeight = (fs * lineMul).sp, textAlign = TextAlign.Start,
        style = TextStyle(textDirection = TextDirection.Rtl, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)),
        inlineContent = inline,
    )
}

/** Amiri Quran U+06DD: advance 1.279 em, reaches 0.71 em above and 0.38 em below the baseline (read from the font). */
private const val ORN_W = 1.279f
private const val ORN_UP = 0.71f
private const val ORN_DOWN = 0.38f

/** The ornament box spans baseline−0.71em … baseline (the glyph's lower part hangs below, unclipped, like the glyph itself). */
@Composable
private fun AyahOrnament(a: Int, accent: Color, stop: Boolean) {
    val num = Mushaf.digits(a)
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val em = size.height / ORN_UP
        val base = size.height
        val tf = Fonts.quranTypeface
        val c = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; color = accent.toArgbInt(); textSize = em }
        val nc = drawContext.canvas.nativeCanvas
        val cy = base - em * (ORN_UP - ORN_DOWN) / 2f
        val ctr = Offset(size.width / 2f, cy)
        val rad = minOf(size.width / 2f, em * 0.60f)
        drawPath(TafaulShapes.octagram(ctr, rad), accent.copy(alpha = 0.16f))
        drawPath(TafaulShapes.octagram(ctr, rad), accent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = maxOf(1.2f, em * 0.05f)))
        val fsz = em * (if (num.length <= 2) 0.46f else 0.36f)
        c.textSize = fsz; c.textAlign = android.graphics.Paint.Align.CENTER
        nc.drawText(num, size.width / 2f, cy + fsz * 0.55f / 2f, c)
        if (stop) {
            val w = maxOf(5f, em * 0.30f); val h = w * 1.55f
            val x = size.width / 2f - w / 2f; val y = base - em * 0.80f - h
            val p = Path().apply { moveTo(x, y); lineTo(x + w, y); lineTo(x + w, y + h); lineTo(x + w / 2, y + h - w * 0.45f); lineTo(x, y + h); close() }
            drawPath(p, accent.copy(alpha = 0.85f))
        }
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

/** The translation of meaning of one ayah (QuranEnc, verbatim), in the UI language's direction. */
@Composable
private fun MeaningLine(s: Int, a: Int, z: Float) {
    val st = MeaningStore.state(s) as? MeaningStore.State.Ok ?: return
    val m = st.d[a] ?: return
    val t = tt()
    CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("(${Lang.latinDigits(a.toString())}) " + m.first, color = t.fg, fontSize = maxOf(15f, z * 0.62f).sp, fontFamily = Fonts.ui, lineHeight = (maxOf(15f, z * 0.62f) * 1.3f).sp)
            if (m.second.isNotEmpty()) Text(m.second, color = t.sub, fontSize = maxOf(12f, z * 0.48f).sp, fontFamily = Fonts.ui)
        }
    }
}

@Composable
private fun MeaningHeader(s: Int) {
    val t = tt()
    CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
        Column(Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { PIcon("translate", t.sub, 14.dp); Spacer(Modifier.width(4.dp)); Txt(L("ترجمة معاني القرآن الكريم"), size = 12.sp, weight = FontWeight.Bold, color = t.sub) }
            when (val st = MeaningStore.state(s)) {
                is MeaningStore.State.Ok -> {
                    ApproxNote()
                    MeaningStore.info?.let { Text(it.title + " · v" + st.v + " · QuranEnc.com", color = t.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                }
                is MeaningStore.State.Failed -> {
                    Txt(L("تعذّر تحميل ترجمة المعاني الآن، فيظهر النص العربي فقط."), size = 13.sp, color = t.sub)
                    Txt(L("إعادة المحاولة"), Modifier.clip(RoundedCornerShape(8.dp)).clickable { MeaningStore.retry(s) }.padding(vertical = 2.dp), size = 13.sp, weight = FontWeight.SemiBold, color = t.accent)
                }
                else -> Txt(L("جارٍ تحميل ترجمة المعاني…"), size = 13.sp, color = t.sub)
            }
        }
    }
}

/** Surah heading: the name box, the basmala line (its own characters from ayah 1), and the meanings header. fs = page mode. */
@Composable
private fun SurahHeader(s: Int, accent: Color, tr: Boolean, fs: Float?, z: Float) {
    val t = tt()
    val i = MushafMeta.surahs[s - 1]
    val basmala = MushafData.split(MushafData.global(s, 1)).first
    LaunchedEffect(s, tr) { if (tr) MeaningStore.ensure(s) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (fs != null) (fs * 0.25f).dp else 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val ts = if (fs != null) minOf(22f, fs) else 26f
        TafaulBanner(accent, if (fs != null) (ts * 2.5f).dp else 78.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("سورة " + i.name, color = t.fg, fontFamily = Fonts.quran, fontSize = ts.sp, lineHeight = (ts * 1.5f).sp, textAlign = TextAlign.Center, maxLines = 1)
                Txt((if (Lang.isArabic) "" else i.tname + " · ") + (if (i.medinan) L("مدنية") else L("مكية")) + " · " + L("آياتها {0}", Mushaf.ar(i.ayas)), size = if (fs != null) 10.sp else 12.sp, weight = FontWeight.SemiBold, color = t.sub, align = TextAlign.Center)
            }
        }
        if (basmala != null) Text(basmala, Modifier.fillMaxWidth(), color = t.fg, fontFamily = Fonts.quran, fontSize = z.sp, lineHeight = (z * (AMIRI_LINE * 0.92f)).sp, textAlign = TextAlign.Center)
        if (tr) MeaningHeader(s)
    }
}

/** One ayat block: Arabic first, then (with translation on) the red ApproxNote when the page has no header yet, then the meaning. */
@Composable
private fun AyatBlock(ids: List<Int>, accent: Color, tr: Boolean, fs: Float?, z: Float, focus: Int?, noteFirst: Boolean) {
    val stopG = MushafStop.g.value
    val (s, a0) = MushafData.locate(ids[0])
    LaunchedEffect(s, tr) { if (tr) MeaningStore.ensure(s) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AyatText(ids, accent, z, if (fs == null) AMIRI_LINE + 0.45f else AMIRI_LINE + MushafFit.lineSpacing, focus, stopG?.takeIf { it in ids })
        if (tr) {
            if (noteFirst && MeaningStore.state(s) is MeaningStore.State.Ok) CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) { ApproxNote() }
            MeaningLine(s, a0, z)
        }
    }
}

/** One Mushaf page laid out at font size fs (page mode; no ScrollView: the page is fitted to the area). */
@Composable
private fun PageContent(p: Int, accent: Color, tr: Boolean, fs: Float) {
    val t = tt()
    val blocks = remember(p, tr) { pageBlocks(p, tr) }
    val firstHeader = blocks.firstOrNull() is MBlock.Header
    Column(Modifier.fillMaxWidth().padding(horizontal = MushafFit.padH.dp, vertical = MushafFit.padV.dp), verticalArrangement = Arrangement.spacedBy((fs * MushafFit.blockSpacing).dp)) {
        blocks.forEachIndexed { i, b ->
            when (b) {
                is MBlock.Header -> SurahHeader(b.s, accent, tr, fs, fs)
                is MBlock.Ayat -> AyatBlock(b.ids, accent, tr, fs, fs, RecitePlayer.cur.value, noteFirst = i == 0 && !firstHeader)   // v5.0: the ayah being read aloud
            }
        }
        if (p == MushafPages.count) Txt(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."), Modifier.fillMaxWidth().padding(top = 4.dp), size = 11.sp, color = t.sub, align = TextAlign.Center)
    }
}

/** The cache key: page · the user's size (the cap) · translation state · font scale (the area is added by MushafFitPage). */
@Composable
private fun fitKey(p: Int, tr: Boolean): String {
    val fscale = LocalDensity.current.fontScale
    val sb = StringBuilder("$p|${(userSize * 2).toInt()}|$fscale|${tt().dark}")
    if (tr) {
        sb.append('|').append(Lang.current.code)
        for (s in MushafPages.range(p).map { MushafData.locate(it).first }.toSortedSet()) sb.append(when (MeaningStore.state(s)) { is MeaningStore.State.Ok -> 'o'; is MeaningStore.State.Failed -> 'f'; else -> 'l' })
        if (MushafStop.g.value != null) sb.append("|s")
    }
    return sb.toString()
}

// ---------------------------------------------------------------- sheets

/** «وقفت هنا» (iOS fallback approach): a long press lists that page's / block's ayat to pick; plus bookmarks per ayah. */
fun showStopSheet(ids: List<Int>) { Sheets.show { StopSheetContent(ids) } }

@Composable
fun StopSheetContent(ids: List<Int>) {
    run {
        val t = tt()
        Prefs.watch()
        val stopG = MushafStop.g.value
        Row(verticalAlignment = Alignment.CenterVertically) { PIcon("bookmark-simple", t.accent, 22.dp); Spacer(Modifier.width(8.dp)); Txt(L("وقفت هنا"), size = 19.sp, weight = FontWeight.Bold) }
        Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (g in ids) {
                val (lab, words) = stopLabel(g)
                val on = g == stopG
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) t.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { MushafStop.set(g); Sheets.close() }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PIcon(if (on) "bookmark-simple" else "circle", if (on) t.accent else t.sub.copy(alpha = 0.5f), 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Txt(lab, size = 14.sp, weight = FontWeight.Bold, color = t.accent)
                    Txt(" — ", size = 14.sp, color = t.sub)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(words, Modifier.weight(1f), color = t.fg, fontFamily = Fonts.quran, fontSize = 17.sp, maxLines = 1, lineHeight = 34.sp)
                    }
                    val marked = MushafMarks.contains(g)
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { showAyahTafsirSheet(g) }, contentAlignment = Alignment.Center) {
                        PIcon("book-open-text", t.accent, 17.dp)   // v5.3: offline tafsir (Moyassar & Mokhtasar)
                    }
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { showStoryCardSheet(StoryCardPayload.fromAyah(g)) }, contentAlignment = Alignment.Center) {
                        PIcon("sparkle", t.accent, 16.dp)          // v5.3: story share card
                    }
                    if (ReciteFeatures.on) Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { Sheets.close(); RecitePlayer.play(g) }, contentAlignment = Alignment.Center) {
                        PIcon("play", t.accent, 17.dp, fill = true)   // v5.0: listen from this ayah
                    }
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { MushafMarks.toggle(g) }, contentAlignment = Alignment.Center) {
                        PIcon("bookmark", if (marked) Color(0xFFF2994A) else t.sub, 17.dp)
                    }
                }
            }
        }
        if (stopG != null && stopG in ids) SecondaryButton(L("إزالة «وقفت هنا»"), { MushafStop.clear(); Sheets.close() }, Modifier.fillMaxWidth(), icon = "trash")
        if (HifzFeatures.on) SecondaryButton(L("وضع الحفظ لهذه الآيات"), { Sheets.close(); Nav.push("hifz", "page=" + MushafPages.page(ids.first())) }, Modifier.fillMaxWidth(), icon = "brain")
        SecondaryButton(L("إلغاء"), { Sheets.close() }, Modifier.fillMaxWidth())
    }
}

/** iOS viewMenu: text size (the cap), page view, translation toggle. */
private fun showViewSheet() {
    Sheets.show {
        val t = tt()
        Prefs.watch()
        Row(verticalAlignment = Alignment.CenterVertically) { PIcon("text-aa", t.accent, 22.dp); Spacer(Modifier.width(8.dp)); Txt(L("حجم الخط"), size = 19.sp, weight = FontWeight.Bold) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(L("تصغير الخط"), { Prefs.setDouble("mushaf.size", (userSize - 2).coerceAtLeast(18f).toDouble()) }, Modifier.weight(1f), icon = "minus")
            SecondaryButton(L("تكبير الخط"), { Prefs.setDouble("mushaf.size", (userSize + 2).coerceAtMost(44f).toDouble()) }, Modifier.weight(1f), icon = "plus")
        }
        Txt(Mushaf.ar(userSize.toInt()), Modifier.fillMaxWidth(), size = 13.sp, color = t.sub, align = TextAlign.Center)
        ToggleRow(L("عرض الصفحات"), pagedOn, { Prefs.setBool("mushaf.paged", it) }, icon = "book-open", iconColor = "green")
        if (!Lang.isArabic) ToggleRow(L("إظهار الترجمة"), Prefs.bool("showTr", true), { Prefs.setBool("showTr", it) }, icon = "translate", iconColor = "blue")
        if (ReciteFeatures.on) SecondaryButton(L("القارئ: {0}", Recite.currentReciter.shortAr), { showReciterSheet() }, Modifier.fillMaxWidth(), icon = "headphones")
    }
}

/** iOS khatmaMenu: today's portion, catch-up line, «أتممت ورد اليوم», open «ختمتي». */
private fun showKhatmaSheet() {
    Sheets.show {
        val t = tt()
        Khatma.watch()
        val ks = Khatma.status() ?: return@show
        Row(verticalAlignment = Alignment.CenterVertically) { PIcon("book-bookmark", t.accent, 22.dp); Spacer(Modifier.width(8.dp)); Txt(L("ختمتي"), size = 19.sp, weight = FontWeight.Bold) }
        if (ks.dayIndex < ks.days) Txt(Khatma.dayText(ks.dayIndex.coerceIn(0, maxOf(ks.days - 1, 0)), ks.todayPortion), size = 16.sp, weight = FontWeight.SemiBold)
        if (ks.behindDays > 0) Txt(Khatma.behindText(ks), size = 14.sp, weight = FontWeight.SemiBold, color = Color(0xFFF2994A))
        else if (ks.todayDone && !ks.notStarted) Txt(L("أتممت ورد اليوم ✅"), size = 14.sp, weight = FontWeight.SemiBold, color = Color(0xFF34C759))
        if (!ks.todayDone || ks.notStarted) PrimaryButton(L("أتممت ورد اليوم"), { Khatma.completeToday(); Sheets.close() }, Modifier.fillMaxWidth(), icon = "check")
        SecondaryButton(L("ختمتي"), { Sheets.close(); Nav.push("khatma") }, Modifier.fillMaxWidth(), icon = "book-bookmark")
    }
}

// ---------------------------------------------------------------- reader

@Composable
fun MushafReader(range: MushafRange) {
    Prefs.watch()
    MushafMarks.ensure(); MushafStop.ensure()
    if (MushafData.ready.value != true) {
        LaunchedEffect(Unit) { MushafData.loadAsync() }
        if (MushafData.ready.value == false) MushafRefused() else Screen(L("المصحف")) { Txt(L("جارٍ فتح المصحف…"), color = tt().sub) }
        return
    }
    DisposableEffect(Unit) { onDispose { if (Nav.stack().none { it.name == "mushaf" }) RecitePlayer.stop() } }   // v5.0: leaving the Mushaf ends the recitation
    if (pagedOn) MushafPager(range) else MushafScroll(range)
}

@Composable
fun MushafRefused() = Screen(L("المصحف")) { EmptyState("shield-warning", "red", L("تعذّر التحقق من سلامة نص المصحف، لذلك لا يُعرض.")) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MushafPager(range: MushafRange) {
    val t = tt()
    val accent = t.accent
    val tr = trOn
    val start = remember(range) {
        range.page?.coerceIn(1, MushafPages.count)
            ?: MushafPages.page(range.focus ?: MushafMarks.last.value?.takeIf { it in range.span } ?: range.span.first)
    }
    val state = rememberPagerState(initialPage = start - 1) { MushafPages.count }
    var chrome by remember { mutableStateOf(true) }
    val cur = state.currentPage + 1
    HideTabBar()
    LaunchedEffect(range) {
        if (range.page != null) MushafMarks.setLast(MushafPages.range(start).first)
        else MushafMarks.setLast(range.focus ?: MushafMarks.last.value?.takeIf { it in range.span } ?: range.span.first)
        var old = start
        snapshotFlow { state.currentPage + 1 }.distinctUntilChanged().collect { p ->
            // «ختمتي»: swiping on to the next page counts the page just left as read
            if (old > 0 && p == old + 1 && Khatma.active) Khatma.markRead(old)
            runCatching { Wird.onPage(p, old) }   // v5.0 «الورد اليومي»
            old = p
            val r = MushafPages.range(p)
            val l = MushafMarks.last.value
            if (l == null || l !in r) MushafMarks.setLast(r.first)
        }
    }
    LaunchedEffect(Unit) {   // v5.0: the page follows the ayah being read aloud
        snapshotFlow { RecitePlayer.cur.value }.distinctUntilChanged().collect { g -> if (g != null) { val p = MushafPages.page(g); if (p - 1 != state.currentPage) runCatching { state.animateScrollToPage(p - 1) } } }
    }
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (chrome) {
                val first = MushafPages.range(cur).first
                Khatma.watch()
                TopBar(pageTitle(cur), actions = {
                    if (Khatma.active && Khatma.status() != null) RoundIconButton("book-bookmark", { showKhatmaSheet() }, tint = if (Khatma.isRead(cur)) accent else null)
                    RoundIconButton("book-open-text", { showAyahTafsirSheet(MushafStop.g.value?.takeIf { it in MushafPages.range(cur) } ?: first) }, tint = accent)
                    if (ReciteFeatures.on) RoundIconButton("headphones", { reciteFrom(MushafStop.g.value?.takeIf { it in MushafPages.range(cur) } ?: first) }, tint = if (RecitePlayer.active) accent else null)
                    RoundIconButton("bookmark-simple", { MushafMarks.toggle(first) }, tint = if (MushafMarks.contains(first)) accent else null)
                    RoundIconButton("text-aa", { showViewSheet() })
                })
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                // RTL: page 1 on the right; page 2 comes in from the LEFT, like a printed mushaf
                HorizontalPager(state, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1, key = { it }) { idx ->
                    val p = idx + 1
                    Box(Modifier.fillMaxSize().pointerInput(p) {
                        detectTapGestures(onTap = { chrome = !chrome }, onLongPress = { showStopSheet(MushafPages.range(p).toList()) })
                    }) {
                        MushafFitPage(fitKey(p, tr), userSize, if (tr) MushafFit.floorTr else MushafFit.floor, scrollsAtUserSize = tr) { fs -> PageContent(p, accent, tr, fs) }
                    }
                }
                RecitePlayerBar(MushafPages.range(cur).first)
                if (chrome) PageBar(cur, accent)
                else Txt(Mushaf.digits(cur), Modifier.fillMaxWidth().height(22.dp).clickable { chrome = true }, size = 12.sp, weight = FontWeight.SemiBold, color = t.sub, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun PageBar(p: Int, accent: Color) {
    val t = tt()
    val g = MushafPages.range(p).first
    val (s, _) = MushafData.locate(g)
    Row(
        Modifier.fillMaxWidth().background(if (t.dark) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.55f)).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("سورة " + MushafMeta.surahs[s - 1].name, Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1)
        Txt(Mushaf.digits(p), Modifier.background(accent.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 3.dp), size = 15.sp, weight = FontWeight.Black, color = accent, align = TextAlign.Center)
        Txt(L("الجزء {0}", Mushaf.ar(Mushaf.juzOf(g))), Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, color = t.sub, align = TextAlign.End)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MushafScroll(range: MushafRange) {
    val t = tt()
    val accent = t.accent
    val tr = trOn
    val z = userSize
    val blocks = remember(range, tr) { rangeBlocks(range.span, tr) }
    val target = remember(range) { range.focus ?: MushafMarks.last.value?.takeIf { it in range.span } }
    val startIdx = remember(blocks) { target?.let { f -> blocks.indexOfLast { it.id in 0..f }.coerceAtLeast(0) } ?: 0 }
    val ls = rememberLazyListState(initialFirstVisibleItemIndex = startIdx)
    LaunchedEffect(range) { MushafMarks.setLast(target ?: range.span.first) }
    LaunchedEffect(blocks) {
        snapshotFlow { ls.firstVisibleItemIndex }.distinctUntilChanged().collect { i ->
            val b = blocks.getOrNull(i) ?: return@collect
            MushafMarks.setLast(if (b.id >= 0) b.id else MushafData.global(-b.id, 1))
        }
    }
    val current = blocks.getOrNull(ls.firstVisibleItemIndex)?.let { if (it.id >= 0) it.id else MushafData.global(-it.id, 1) } ?: range.span.first
    HideTabBar()   // v5.1.1: the floating tab bar covered the recitation bar (and its «تحميل السورة» button) in scroll view
    val title = if (range.juz) L("الجزء {0}", Mushaf.ar(range.n)) else if (Lang.isArabic) "سورة " + MushafMeta.surahs[range.n - 1].name else Mushaf.surahName(range.n)
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(title, actions = {
                RoundIconButton("book-open-text", { showAyahTafsirSheet(current) }, tint = accent)
                if (ReciteFeatures.on) RoundIconButton("headphones", { reciteFrom(current) }, tint = if (RecitePlayer.active) accent else null)
                RoundIconButton("bookmark-simple", { MushafMarks.toggle(current) }, tint = if (MushafMarks.contains(current)) accent else null)
                RoundIconButton("text-aa", { showViewSheet() })
            })
            LaunchedEffect(blocks) {   // v5.0: keep the ayah being read aloud in view
                snapshotFlow { RecitePlayer.cur.value }.distinctUntilChanged().collect { g -> if (g != null) { val i = blocks.indexOfLast { it.id in 0..g }; if (i >= 0 && (i < ls.firstVisibleItemIndex || i > ls.firstVisibleItemIndex + 1)) runCatching { ls.animateScrollToItem(i) } } }
            }
            Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LazyColumn(Modifier.fillMaxSize(), state = ls, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = TabBarSpace), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(blocks, key = { _, b -> b.id }) { _, b ->
                        when (b) {
                            is MBlock.Header -> SurahHeader(b.s, accent, tr, null, z)
                            is MBlock.Ayat -> Box(Modifier.combinedClickable(onClick = {}, onLongClick = { showStopSheet(b.ids) })) {
                                AyatBlock(b.ids, accent, tr, null, z, RecitePlayer.cur.value ?: range.focus, noteFirst = false)
                            }
                        }
                    }
                    item { ScrollFooter(range, accent) }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { RecitePlayerBar(current) }
            }
        }
    }
}

@Composable
private fun ScrollFooter(range: MushafRange, accent: Color) {
    val t = tt()
    fun go(s: Int) { val st = Nav.stack(); if (st.isNotEmpty()) st[st.lastIndex] = Route("mushaf", "sura=$s") }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!range.juz) CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
            Row(Modifier.fillMaxWidth()) {
                if (range.n > 1) Txt(L("السورة السابقة"), Modifier.clip(RoundedCornerShape(8.dp)).clickable { go(range.n - 1) }.padding(6.dp), size = 15.sp, weight = FontWeight.SemiBold, color = accent)
                Spacer(Modifier.weight(1f))
                if (range.n < 114) Txt(L("السورة التالية"), Modifier.clip(RoundedCornerShape(8.dp)).clickable { go(range.n + 1) }.padding(6.dp), size = 15.sp, weight = FontWeight.SemiBold, color = accent)
            }
        }
        Txt(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."), size = 11.sp, color = t.sub, align = TextAlign.Center)
    }
}
