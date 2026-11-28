package com.alsalmi.tafaul

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// W3 Content — «أذكاري» (port of App/AdhkarView.swift AdhkarView + DhikrCard, App/Adhkar321.swift).

/** Hijri helpers (Umm al-Qura), as iOS Hijri. */
object CtHijri {
    fun cal(t: Long = System.currentTimeMillis()): android.icu.util.IslamicCalendar =
        android.icu.util.IslamicCalendar().apply { calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA; timeInMillis = t }
    private fun uloc() = android.icu.util.ULocale.forLocale(Lang.numberLocale()).setKeywordValue("calendar", "islamic-umalqura")
    /** «٣ جمادى الأولى ١٤٤٨ هـ» */
    fun string(t: Long = System.currentTimeMillis(), year: Boolean = true): String = runCatching {
        val f = android.icu.text.SimpleDateFormat(if (year) "d MMMM y" else "d MMMM", uloc())
        f.calendar = android.icu.util.Calendar.getInstance(uloc()).also { (it as? android.icu.util.IslamicCalendar)?.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
        f.format(java.util.Date(t)) + (if (year) L(" هـ") else "")
    }.getOrDefault("")
    fun weekday(t: Long = System.currentTimeMillis()): String = java.text.SimpleDateFormat("EEEE", Lang.locale).format(java.util.Date(t))
}

/** Arabic content always lays out right-to-left, also in an LTR UI (iOS .arabicText()). */
@Composable
fun CtArabic(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)

fun ctCopy(text: String) {
    runCatching { (App.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("tafaul", text)) }
    Sheets.toast(L("نسخ") + " ✓")
}

/** «حجم النص» − / + control (used in أذكاري and دعائي). */
@Composable
fun CtTextSizeControl(compact: Boolean = false) {
    Prefs.watch()
    val t = tt()
    val v = CtTextScale.value
    Row(Modifier.clip(RoundedCornerShape(50)).background(t.soft).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val canDown = v > CtTextScale.steps.first() + 0.001; val canUp = v < CtTextScale.steps.last() - 0.001
        Box(Modifier.size(if (compact) 34.dp else 42.dp, 34.dp).clip(CircleShape).then(if (canDown) clickMod({ CtTextScale.set(CtTextScale.down(v)) }) else Modifier), contentAlignment = Alignment.Center) {
            Txt("A", size = 12.sp, weight = FontWeight.Bold, color = if (canDown) t.fg else t.sub.copy(alpha = 0.4f))
        }
        Txt(if (compact) CtTextScale.percent(v) else L("حجم النص") + " " + CtTextScale.percent(v), Modifier.widthIn(min = if (compact) 42.dp else 100.dp), size = 13.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Box(Modifier.size(if (compact) 34.dp else 42.dp, 34.dp).clip(CircleShape).then(if (canUp) clickMod({ CtTextScale.set(CtTextScale.up(v)) }) else Modifier), contentAlignment = Alignment.Center) {
            Txt("A", size = 18.sp, weight = FontWeight.Bold, color = if (canUp) t.fg else t.sub.copy(alpha = 0.4f))
        }
    }
}

/** 🔥 row: morning and evening streaks. */
@Composable
fun CtStreakRow() {
    CtAdhkar.ver.intValue
    val t = tt()
    val m = CtAdhkar.streak(AdhkarSession.sabah); val e = CtAdhkar.streak(AdhkarSession.masa)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt("🔥", size = 18.sp)
        for ((title, n, sym) in listOf(Triple(L("الصباح"), m, "sunrise.fill"), Triple(L("المساء"), e, "moon.stars.fill"))) {
            Row(Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(if (n > 0) t.accent.copy(alpha = 0.22f) else t.fg.copy(alpha = 0.08f)).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ThemedGlyph(sym, if (sym.startsWith("sun")) "orange" else "violet", 13.dp)
                Txt(title + " " + Lang.num(n), size = 13.sp, weight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

/** The adhkar screen: header (title, suggestion, دعائي, menu), session switcher, progress, streak, the cards. */
@Composable
fun CtAdhkarBody(initial: AdhkarSession?, asTab: Boolean) {
    LaunchedEffect(initial) { if (initial != null) CtAdhkar.switchTo(initial, manual = true) else CtAdhkar.ensureLoaded() }
    Prefs.watch(); Extras.version.intValue
    val ver = CtAdhkar.ver.intValue
    val t = tt()
    val session = CtAdhkar.session.value
    val items = remember(ver, session, Extras.version.intValue) { CtAdhkar.items }
    val list = rememberLazyListState()
    val focus = CtAdhkar.focus.value
    val adv = CtAdhkar.advanced.intValue
    val seen = remember { intArrayOf(adv) }
    LaunchedEffect(adv) {
        if (adv == seen[0]) return@LaunchedEffect      // scroll only when a finished dhikr moves the focus on, not on open
        seen[0] = adv
        val i = items.indexOfFirst { it.id == CtAdhkar.focus.value }
        if (i >= 0 && list.layoutInfo.totalItemsCount > 0) runCatching { list.animateScrollToItem(i + 1) }
    }
    ThemedBackground {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), state = list, contentPadding = PaddingValues(bottom = TabBarSpace + 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item(key = "header") { CtAdhkarHeader(asTab, session) }
            if (CtAdhkar.all.isEmpty()) item { Txt(L("تعذّر تحميل الأذكار"), Modifier.fillMaxWidth().padding(40.dp), align = TextAlign.Center) }
            items(items, key = { it.id }) { x -> Box(Modifier.padding(horizontal = 18.dp)) { CtDhikrCard(x, session, focus == x.id) } }
            item(key = "footer") {
                Txt(
                    if (session == AdhkarSession.sabah || session == AdhkarSession.masa) L("المرشّحات من حصن المسلم، والألفاظ والدرجات مراجعة في الدرر السنية وsunnah.com (الصحيح فقط). نص القرآن بالرسم العثماني من مشروع تنزيل (tanzil.net). اضغط ⓘ لترى مصدر كل ذكر.")
                    else L("الألفاظ والدرجات مراجعة في الدرر السنية وsunnah.com (الصحيح فقط). نص القرآن بالرسم العثماني من مشروع تنزيل (tanzil.net). اضغط ⓘ لترى مصدر كل ذكر."),
                    Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 20.dp), size = 12.sp, color = t.fg.copy(alpha = 0.6f), align = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CtAdhkarHeader(asTab: Boolean, session: AdhkarSession) {
    val t = tt()
    Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!asTab && Nav.depth > 0) RoundIconButton("caret-left", { Nav.back() }, size = 40.dp)
            ThemedTile("sunrise.fill", "orange", 42.dp, tileId = "adhkar")
            Column(Modifier.weight(1f)) {
                Txt(L("أذكاري"), size = if (Lang.isArabic) 26.sp else 22.sp, weight = FontWeight.ExtraBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Txt(CtHijri.weekday() + " · " + CtHijri.string(), size = 12.sp, color = t.sub, maxLines = 1)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(t.soft).then(clickMod({ openSuggestion() })), contentAlignment = Alignment.Center) { ThemedGlyph("lightbulb", "gold", 22.dp) }
            if (CtAdhkar.duas.isNotEmpty()) Row(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(t.soft).then(clickMod({ Nav.go("duas") })).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) { ThemedGlyph("hands.sparkles.fill", "teal", 18.dp, tileId = "duas"); if (Lang.isArabic || Lang.current == AppLang.ur || Lang.current == AppLang.ckb || Lang.current == AppLang.kmr) Txt(L("دعائي"), size = 15.sp, weight = FontWeight.Bold, maxLines = 1) }
            RoundIconButton("dots-three", { Sheets.show { CtAdhkarMenu() } }, size = 44.dp)
        }
        val sessions = CtAdhkar.sessions
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (s in sessions) {
                val on = s == session
                Column(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(50)).background(if (on) t.accent else t.soft).then(clickMod({ CtAdhkar.switchTo(s) })),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    PIcon(s.symbol, if (on) t.onAccent else t.fg, 15.dp)
                    Txt(if (sessions.size > 2) s.short else s.title, size = 13.sp, weight = FontWeight.Bold, maxLines = 1, color = if (on) t.onAccent else t.fg)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProgressBar(CtAdhkar.progress, Modifier.weight(1f), height = 6.dp)
            Txt(Lang.num(CtAdhkar.finishedItems) + " / " + Lang.num(CtAdhkar.items.size), size = 13.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.8f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (Prefs.bool("flag.adhkar_streak", true)) CtStreakRow()
            Spacer(Modifier.weight(1f))
            CtTextSizeControl(compact = true)
        }
        // Pack sub-categories inside «أذكاري» (iOS Merge39 adhkar groups) → the pack section screen.
        val groups = runCatching { Remote.adhkarGroups() }.getOrDefault(emptyList())
        for (g in groups) {
            val ck = g.color.name.takeIf { it in setOf("orange", "green", "blue", "pink", "violet", "gold", "teal", "purple", "red", "sky", "indigo", "brown") } ?: "teal"
            ListRow(g.title.text, g.icon, ck, subtitle = g.subtitle?.text, onClick = { Nav.push("server_section", g.id) })
        }
    }
}

@Composable
private fun ColumnScope.CtAdhkarMenu() {
    Txt(L("أذكاري"), size = 18.sp, weight = FontWeight.Bold)
    CtTextSizeControl()
    ListRow(L("تصغير الخط"), "textformat.size.smaller", "blue", onClick = { CtTextScale.set(CtTextScale.down(CtTextScale.value)) }, trailing = {})
    ListRow(L("تكبير الخط"), "textformat.size.larger", "blue", onClick = { CtTextScale.set(CtTextScale.up(CtTextScale.value)) }, trailing = {})
    ListRow(L("حجم النص") + " " + CtTextScale.percent(1.0), "textformat.size", "slate", onClick = { CtTextScale.set(1.0) }, trailing = {})
    ListRow(L("إعادة العدّ"), "arrow.counterclockwise", "red", onClick = { Sheets.close(); CtAdhkar.resetAll() }, trailing = {})
}

/** One dhikr card: tap to count, long-press for reset / copy / share. */
@Composable
fun CtDhikrCard(x: Dhikr, session: AdhkarSession, isFocus: Boolean) {
    Prefs.watch()
    val t = tt()
    val k = CtTextScale.value.toFloat()
    val left = CtAdhkar.left(x)
    val done = left == 0
    val sc by animateFloatAsState(if (isFocus && !done) 1f else 0.985f, label = "s")
    GCard(
        Modifier.fillMaxWidth().scale(sc).alpha(if (done) 0.62f else 1f).animateContentSize(),
        onClick = { CtAdhkar.tap(x) }, onLongClick = { Sheets.show { CtDhikrMenu(x, session) } },
        padding = PaddingValues(18.dp), corner = 26.dp, tint = if (isFocus && !done) t.accent else null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(x.kindTitle, Modifier.clip(RoundedCornerShape(50)).background(t.soft).padding(horizontal = 10.dp, vertical = 4.dp), size = 12.sp, weight = FontWeight.Bold, maxLines = 1)
                if (x.count > 1) Txt(L("{0} مرات", Lang.num(x.count)), size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.7f))
                Spacer(Modifier.weight(1f))
                if (done) ThemedGlyph("checkmark.seal.fill", "green", 22.dp)
            }
            CtArabic {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (x.kind == "quran" && x.basmala != null) Text(x.basmala, Modifier.fillMaxWidth().alpha(0.85f), color = t.fg, fontFamily = Fonts.quran, fontSize = (19 * k).sp, textAlign = TextAlign.Center)
                    Text(
                        x.textFor(session), Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Start,
                        fontFamily = if (x.kind == "quran") Fonts.quran else AppFont.current.family,
                        fontSize = if (x.kind == "quran") (24 * k).sp else AppFont.current.size(21 * k),
                        lineHeight = if (x.kind == "quran") (24 * k * 2.05f).sp else (21 * k * 1.75f).sp,
                    )
                }
            }
            if (x.kind == "quran") QuranMeaningView(x.trBase)
            else x.translation(session)?.let { tr ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { ApproxNote(); Text(tr, color = t.fg, fontSize = 15.sp, lineHeight = 22.sp) }
            }
            val r = x.reward
            if (!r.isNullOrEmpty()) {
                CtArabic { Text(r, Modifier.fillMaxWidth(), color = t.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp) }
                Tr.text(x.trBase + "#r")?.let { Text(it, color = t.accent.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CtSourceChip(x.sourceLine, x.disputed, x.disputedLabel, Modifier.weight(1f, fill = false), color = t.fg.copy(alpha = 0.85f))
                CtInfoButton { x.detail }
                if (Prefs.bool("flag.share_image", true)) RoundIconButton("square.and.arrow.up", { ctShareDhikr(x, session, t.palette) }, size = 34.dp, tint = t.fg.copy(alpha = 0.8f))
                Spacer(Modifier.weight(1f))
                CtCounterRing(x.count, left)
            }
        }
    }
}

@Composable
fun CtCounterRing(count: Int, left: Int, size: Dp = 58.dp) {
    val t = tt()
    val p = if (count > 0) (count - left).toFloat() / count else 1f
    val anim by animateFloatAsState(p, label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(2.5.dp)) {
            drawArc(t.fg.copy(alpha = 0.15f), 0f, 360f, false, style = Stroke(5.dp.toPx()))
            drawArc(t.accent, -90f, 360f * anim, false, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        }
        if (left == 0) PIcon("check", t.fg, 22.dp)
        else Txt(Lang.num(left), size = if (left >= 100) 15.sp else 19.sp, weight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ColumnScope.CtDhikrMenu(x: Dhikr, session: AdhkarSession) {
    val pal = tt().palette
    Txt(x.kindTitle, size = 17.sp, weight = FontWeight.Bold)
    ListRow(L("إعادة هذا الذكر"), "arrow.counterclockwise", "orange", onClick = { Sheets.close(); CtAdhkar.reset(x) }, trailing = {})
    ListRow(L("نسخ"), "doc.on.doc", "blue", onClick = { Sheets.close(); ctCopy(x.textFor(session)) }, trailing = {})
    if (Prefs.bool("flag.share_image", true)) ListRow(L("مشاركة كصورة"), "photo", "pink", onClick = { ctShareDhikr(x, session, pal) }, trailing = {})
}

/** The share picture (DhikrShareCard): Arabic exactly as stored, its source line, the translation only when Tr is enabled. */
fun ctDhikrImage(x: Dhikr, session: AdhkarSession?, palette: Palette): Bitmap {
    val text = if (session != null) x.textFor(session) else x.text
    val quran = x.kind == "quran"
    val font = AppFont.current
    val tr: String? = if (quran) QuranMeaning.shown(x.trBase)?.let { m ->
        m.lines.joinToString("\n") { "(" + Lang.latinDigits(it.ref) + ") " + it.text } + "\n" + m.title + " · v" + m.version + " · QuranEnc.com"
    } else x.translation(session)
    val long = text.length > 300
    return ShareImage.render(ShareImage.Spec(
        gradient = palette.colors(true, Category.adhkar).take(2).map { it.toArgb() },
        badge = x.kindTitle, badgeIcon = "leaf",          // v4.6: no sparkle shapes on share images
        prefix = if (quran) x.basmala else null, body = text,
        bodyTypeface = if (quran) (Fonts.quranTypeface ?: font.typeface(false)) else font.typeface(false),
        bodySize = if (quran) (if (long) 19f else 23f) else (if (long) 18f else 22f) * font.scale,
        source = "— " + x.sourceLine, translation = tr,
    ))
}

fun ctShareDhikr(x: Dhikr, session: AdhkarSession?, palette: Palette) {
    runCatching { showStoryCardSheet(StoryCardPayload.fromDhikr(x)) }
}
