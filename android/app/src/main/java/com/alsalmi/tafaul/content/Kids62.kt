package com.alsalmi.tafaul

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

// v5.0 (vc62) — «وضع الأطفال»: short surahs with the reciter's TEACHING audio (listen to an ayah → the child repeats it in the pause
// → next ayah) and simple adhkar (text only — no recording with a clear licence), bright colours, five-point encouragement stars.
// No faces or figures, no 6/8-point stars, no sparkles. Qur'an text: the app's verified data, unchanged; adhkar: the app's
// verified adhkar items by id.

object KidsFeatures { val on get() = Remote.flag("kids_enabled", true) }
object KidsTest { var teach: (() -> Unit)? = null }

object Kids {
    val surahs = listOf(1) + (114 downTo 97)
    /** Short, everyday adhkar from the app's verified list (ids). */
    fun dhikr(id: String): Dhikr? = CtAdhkar.byId(id) ?: (CtAdhkar.all + CtAdhkar.duas).firstOrNull { it.trBase == id }
    val adhkar = listOf("du-01", "sl-09", "du-23", "du-25", "du-26", "du-27", "du-28", "du-02", "du-03", "as-01")
    val palette = listOf(0xFFFF8A65, 0xFF4FC3F7, 0xFF81C784, 0xFFFFD54F, 0xFFBA68C8, 0xFFF06292, 0xFF4DB6AC, 0xFF7986CB, 0xFFAED581, 0xFFFFB74D).map { Color(it) }
    fun color(i: Int) = palette[Math.floorMod(i, palette.size)]
    fun stars(s: Int) = Prefs.int("kids.st.$s").coerceIn(0, 3)
    val total get() = Prefs.int("kids.total")
    /** One star per finished lesson, up to three per surah. */
    fun award(s: Int): Boolean {
        val n = stars(s); Prefs.setInt("kids.total", total + 1)
        if (n < 3) Prefs.setInt("kids.st.$s", n + 1)
        return true
    }
    fun dhikrDone(id: String) = Prefs.bool("kids.dk.$id")
    fun markDhikr(id: String) { if (!dhikrDone(id)) { Prefs.setBool("kids.dk.$id", true); Prefs.setInt("kids.total", total + 1) } }
    val bg = Brush.verticalGradient(listOf(Color(0xFF8EC5FC), Color(0xFFB8E1C6), Color(0xFFFFF1B8)))
    val ink = Color(0xFF263238)
}

/** A plain five-point star (the encouragement mark). */
@Composable
fun KidStar(size: Dp, on: Boolean = true, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f; val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val p = Path()
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val a = Math.toRadians((-90 + i * 36).toDouble())
            val x = c.x + rr * cos(a).toFloat(); val y = c.y + rr * sin(a).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        if (on) { drawPath(p, Color(0xFFFFC107)); drawPath(p, Color(0xFFE09B00), style = Stroke(r * 0.08f)) }
        else drawPath(p, Color.White.copy(alpha = 0.55f), style = Stroke(r * 0.1f))
    }
}

@Composable
private fun KidsFrame(title: String, content: @Composable ColumnScope.() -> Unit) {
    HideTabBar()   // v5.1.1: the tab bar covered «استمع» / «علّمني»
    Box(Modifier.fillMaxSize().background(Kids.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
                Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)).clickable { RecitePlayer.stop(); Nav.back() }, contentAlignment = Alignment.Center) {
                        PIcon(if (Lang.rtl) "caret-right" else "caret-left", Kids.ink, 22.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(title, Modifier.weight(1f), color = Kids.ink, fontSize = 23.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        KidStar(22.dp); Spacer(Modifier.width(6.dp))
                        Text(Lang.num(Kids.total), color = Kids.ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** Route "kids": home (no arg) · "s=N" a surah lesson · "adhkar". */
@Composable
fun KidsScreen(r: Route) {
    Prefs.watch()
    val s = r.param("s")?.toIntOrNull()
    when {
        s != null && s in Kids.surahs -> KidsLesson(s)
        r.arg == "adhkar" -> KidsAdhkar()
        else -> KidsHome()
    }
}

@Composable
private fun KidsHome() {
    if (MushafData.ready.value != true) LaunchedEffect(Unit) { MushafData.loadAsync() }
    KidsFrame(L("وضع الأطفال")) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KidBig(L("سور قصيرة"), "book-open", Color(0xFFFF7043), Modifier.weight(1f)) {}
                    KidBig(L("أذكار سهلة"), "heart", Color(0xFF26A69A), Modifier.weight(1f)) { Nav.push("kids", "adhkar") }
                }
                Text(L("اختر سورة، واسمع الشيخ، وردّد بعده!"), color = Kids.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Kids.surahs.chunked(2).forEachIndexed { row, pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEachIndexed { j, s -> KidSurahCard(s, Kids.color(row * 2 + j), Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun KidBig(title: String, icon: String, c: Color, m: Modifier, onClick: () -> Unit) {
    Column(m.clip(RoundedCornerShape(26.dp)).background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.78f)))).border(3.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(26.dp))
        .clickable(onClick = onClick).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PIcon(icon, Color.White, 34.dp, fill = true)
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    }
}

@Composable
private fun KidSurahCard(s: Int, c: Color, m: Modifier) {
    val i = MushafMeta.surahs[s - 1]
    Column(m.clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.88f)).border(3.dp, c, RoundedCornerShape(24.dp))
        .clickable { Nav.push("kids", "s=$s") }.padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Text(Lang.num(s), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
        Text(i.name, color = Kids.ink, fontFamily = Fonts.quran, fontSize = 24.sp, lineHeight = 44.sp, textAlign = TextAlign.Center, maxLines = 1)
        if (!Lang.isArabic) Text(i.tname, color = Kids.ink.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(3) { KidStar(16.dp, on = it < Kids.stars(s)) } }
    }
}

/** One surah, ayah by ayah, big text; «استمع» plays the ayah, «علّمني» = listen → your turn → next, to the end. */
@Composable
private fun KidsLesson(s: Int) {
    if (MushafData.ready.value != true) { LaunchedEffect(Unit) { MushafData.loadAsync() }; KidsFrame(Mushaf.surahName(s)) {}; return }
    val range = MushafData.surahRange(s)
    var idx by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val cur = RecitePlayer.cur.value
    val teaching = RecitePlayer.teach && cur != null
    LaunchedEffect(cur) { if (cur != null && cur in range) idx = cur - range.first }
    DisposableEffect(s) {
        RecitePlayer.onFinished = { if (RecitePlayer.teach) { Kids.award(s); done = true; Haptics.tick(strong = true) } }
        onDispose { RecitePlayer.onFinished = null; RecitePlayer.onAyahDone = null; RecitePlayer.stop() }
    }
    val g = range.first + idx
    val c = Kids.color(s)
    KidsTest.teach = { done = false; RecitePlayer.onAyahDone = null; RecitePlayer.play(g, teachMode = true, onlySurah = true) }
    KidsFrame(L("سورة {0}", Mushaf.surahName(s))) {
        // progress dots
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                for (k in 0 until minOf(range.count(), 20)) Box(Modifier.size(if (k == idx) 14.dp else 10.dp).clip(CircleShape).background(if (k <= idx) c else Color.White.copy(alpha = 0.7f)))
            }
        }
        // the ayah card
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = 0.92f)).border(4.dp, c, RoundedCornerShape(30.dp)).padding(18.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val (bas, txt) = MushafData.split(g)
                if (bas != null) Text(bas, color = Kids.ink.copy(alpha = 0.6f), fontFamily = Fonts.quran, fontSize = 20.sp, lineHeight = 46.sp, textAlign = TextAlign.Center)
                val playingThis = cur == g && !RecitePlayer.inBasmala.value && RecitePlayer.teachUntil.longValue == 0L
                Text(txt, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (playingThis) c.copy(alpha = 0.18f) else Color.Transparent).padding(6.dp),
                    color = Kids.ink, fontFamily = Fonts.quran, fontSize = (if (txt.length > 90) 28 else 36).sp, lineHeight = (if (txt.length > 90) 64 else 80).sp, textAlign = TextAlign.Center,
                    style = TextStyle(textDirection = TextDirection.Rtl))
                Box(Modifier.padding(top = 6.dp).size(40.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Text(Mushaf.digits(idx + 1), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black) }
            }
            if (RecitePlayer.teachUntil.longValue > 0 && cur == g) YourTurn(c)
        }
        ReciteNotice()   // v5.1.1: «could not play» / download offer (kids mode had no feedback at all)
        // controls
        CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                KidRound("caret-right", Modifier, enabled = idx > 0 && !teaching) { idx--; RecitePlayer.stop() }
                KidPill(if (cur == g && RecitePlayer.playing.value && !teaching) L("إيقاف") else L("استمع"), "speaker-high", Color(0xFF29B6F6), Modifier.weight(1f)) {
                    if (cur == g && !teaching) RecitePlayer.stop() else { RecitePlayer.onAyahDone = null; RecitePlayer.play(g, teachMode = false, onlySurah = true); stopAfterThis(g) }
                }
                KidRound("caret-left", Modifier, enabled = idx < range.count() - 1 && !teaching) { idx++; RecitePlayer.stop() }
            }
        }
        KidPill(if (teaching) L("إيقاف التعليم") else L("علّمني"), if (teaching) "stop" else "graduation-cap", Color(0xFFFF7043), Modifier.fillMaxWidth()) {
            if (teaching) RecitePlayer.stop() else { done = false; RecitePlayer.onAyahDone = null; RecitePlayer.play(g, teachMode = true, onlySurah = true) }
        }
        if (!teaching) Text(L("«علّمني»: يقرأ الشيخ الآية، ثم يسكت لتردّدها أنت، ثم ينتقل للتي بعدها."), Modifier.fillMaxWidth(), color = Kids.ink.copy(alpha = 0.75f), fontSize = 13.sp, textAlign = TextAlign.Center)
        if (idx == range.count() - 1 && !teaching && !done) KidPill(L("أنهيت السورة"), "check", Color(0xFF66BB6A), Modifier.fillMaxWidth()) { Kids.award(s); done = true; Haptics.tick(strong = true) }
        Spacer(Modifier.height(16.dp))
    }
    if (done) WellDone(s) { done = false; idx = 0 }
}

/** «استمع» plays one ayah only. */
private fun stopAfterThis(g: Int) {
    RecitePlayer.onAyahDone = { done -> if (done == g) { RecitePlayer.onAyahDone = null; android.os.Handler(android.os.Looper.getMainLooper()).post { RecitePlayer.stop() } } }
}

@Composable
private fun YourTurn(c: Color) {
    val left = RecitePlayer.teachUntil.longValue
    val total = RecitePlayer.teachTotal.longValue.coerceAtLeast(1)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(left) { while (System.currentTimeMillis() < left) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(50) } }
    val p = ((left - now).toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.55f)), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.padding(bottom = 18.dp).clip(RoundedCornerShape(24.dp)).background(c).padding(horizontal = 22.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(p, size = 64.dp, stroke = 7.dp, color = Color.White, track = Color.White.copy(alpha = 0.3f)) { PIcon("microphone", Color.White, 28.dp) }
            }
            Text(L("دورك! ردّد الآية"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun KidRound(icon: String, m: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(m.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = if (enabled) 0.9f else 0.45f)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        PIcon(if (Lang.rtl) icon else (if (icon == "caret-right") "caret-left" else "caret-right"), Kids.ink.copy(alpha = if (enabled) 1f else 0.4f), 26.dp)
    }
}

@Composable
private fun KidPill(title: String, icon: String, c: Color, m: Modifier, onClick: () -> Unit) {
    Row(m.height(56.dp).clip(RoundedCornerShape(50)).background(c).border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        PIcon(icon, Color.White, 24.dp, fill = true); Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

/** «أحسنت!» with a burst of five-point stars. */
@Composable
private fun WellDone(s: Int, onAgain: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "wd")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "spin")
    val pop = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(enabled = true) {}, contentAlignment = Alignment.Center) {
        Box(Modifier.size(300.dp).rotate(spin), contentAlignment = Alignment.Center) {
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                KidStar((18 + (k % 3) * 8).dp, modifier = Modifier.offset((cos(a) * 125).dp, (sin(a) * 125).dp))
            }
        }
        Column(Modifier.scale(pop.value).clip(RoundedCornerShape(30.dp)).background(Color.White).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            KidStar(84.dp)
            Text(L("أحسنت!"), color = Kids.ink, fontSize = 32.sp, fontWeight = FontWeight.Black)
            Text(L("ربحت نجمة في سورة {0}", Mushaf.surahName(s)), color = Kids.ink, fontSize = 16.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { KidStar(26.dp, on = it < Kids.stars(s)) } }
            KidPill(L("مرة ثانية"), "arrow-counter-clockwise", Color(0xFF29B6F6), Modifier.fillMaxWidth()) { onAgain() }
            KidPill(L("سورة أخرى"), "book-open", Color(0xFFFF7043), Modifier.fillMaxWidth()) { Nav.back() }
        }
    }
}

/** Simple adhkar (text from the app's verified items; translation of meaning in other languages). */
@Composable
private fun KidsAdhkar() {
    KidsFrame(L("أذكار سهلة")) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Kids.adhkar.mapNotNull { Kids.dhikr(it) }.forEachIndexed { i, d ->
                val c = Kids.color(i + 3)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.92f)).border(3.dp, c, RoundedCornerShape(24.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(c).padding(horizontal = 12.dp, vertical = 4.dp)) {
                                Text(L(d.category ?: if (d.id.startsWith("sl")) "النوم" else if (d.id.startsWith("as")) "بعد الصلاة" else "ذكر"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            if (Kids.dhikrDone(d.id)) KidStar(26.dp)
                        }
                    }
                    Text(d.text, Modifier.fillMaxWidth(), color = Kids.ink, fontFamily = Fonts.amiri, fontSize = 26.sp, lineHeight = 46.sp, textAlign = TextAlign.Center, style = TextStyle(textDirection = TextDirection.Rtl))
                    if (!Lang.isArabic) d.translation(null)?.let { Text(it, Modifier.fillMaxWidth(), color = Kids.ink.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center) }
                    d.ref?.let { Text(it, Modifier.fillMaxWidth(), color = Kids.ink.copy(alpha = 0.55f), fontSize = 12.sp, textAlign = TextAlign.Center) }
                    if (!Kids.dhikrDone(d.id)) KidPill(L("حفظته"), "check", c, Modifier.fillMaxWidth()) { Kids.markDhikr(d.id); Haptics.tick(strong = true) }
                }
            }
            Text(L("الأذكار هنا نصّ فقط، بدون صوت."), Modifier.fillMaxWidth(), color = Kids.ink.copy(alpha = 0.6f), fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(30.dp))
        }
    }
}
