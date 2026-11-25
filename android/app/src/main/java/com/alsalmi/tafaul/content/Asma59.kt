package com.alsalmi.tafaul

import android.content.Context
import androidx.compose.animation.Crossfade
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import kotlin.math.*

// v4.9.7 (vc59) — «أسماء الله الحسنى»: a dark dial with 99 ticks, a red needle that glides to the next name on every tap,
// the name in Arabic (Amiri) below with its meaning in the app language. Data: bundled assets/asma/names.json, replaced by the
// server copy (tafaul-api /asma/v1/names.json) when one validates — so a wording fix needs no app update.

class AsmaName(val n: Int, val ar: String, val plain: String, val tr: String, val trLocal: Map<String, String>, val meaning: Map<String, String>) {
    fun translit(lang: String) = trLocal[lang] ?: tr
    fun meaningFor(lang: String) = meaning[lang]?.takeIf { it.isNotBlank() } ?: meaning["en"] ?: ""
}

class AsmaSet(val names: List<AsmaName>, val ui: Map<String, Map<String, String>>, val hadithAr: String, val hadithRef: String, val version: Int) {
    /** v4.9.9: «اسم اليوم» settings from the data ("day": {anchor, notif_hour, notif_minute}) and the quiz's look-alike groups ("quiz_groups"). */
    var dayAnchor: String = "2026-11-02"; var notifHour: Int = 8; var notifMinute: Int = 0
    var groups: List<Set<Int>> = emptyList()
    fun ui(key: String, lang: String): String = ui[lang]?.get(key)?.takeIf { it.isNotBlank() } ?: ui["en"]?.get(key) ?: ui["ar"]?.get(key) ?: ""
}

object AsmaData {
    const val COUNT = 99
    val url = Backend.base + "/asma/v1/names.json"
    private val cacheFile get() = File(App.ctx.filesDir, "asma/names.json")
    val ver = mutableIntStateOf(0)
    @Volatile private var cur: AsmaSet? = null
    @Volatile private var fetching = false

    /** App language → data key ("zh-Hans" → "zh"). */
    fun lang(): String = Lang.current.code.substringBefore('-')

    fun parse(text: String): AsmaSet? = runCatching {
        val o = JSONObject(text)
        val arr = o.getJSONArray("names")
        val out = ArrayList<AsmaName>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val m = HashMap<String, String>(); e.optJSONObject("meaning")?.let { mo -> mo.keys().forEach { k -> m[k] = mo.optString(k) } }
            val tl = HashMap<String, String>(); e.optJSONObject("tr_local")?.let { mo -> mo.keys().forEach { k -> tl[k] = mo.optString(k) } }
            out += AsmaName(e.getInt("n"), e.getString("ar"), e.optString("plain").ifBlank { strip(e.getString("ar")) }, e.optString("tr"), tl, m)
        }
        val ui = HashMap<String, Map<String, String>>()
        o.optJSONObject("ui")?.let { uo -> uo.keys().forEach { lang -> uo.optJSONObject(lang)?.let { lo -> val mm = HashMap<String, String>(); lo.keys().forEach { k -> mm[k] = lo.optString(k) }; ui[lang] = mm } } }
        val set = AsmaSet(out.sortedBy { it.n }, ui, o.optJSONObject("ui")?.optJSONObject("ar")?.optString("hadith_ar") ?: o.optString("hadith_ar"),
            o.optJSONObject("ui")?.optJSONObject("ar")?.optString("hadith_ref") ?: o.optString("hadith_ref"), o.optInt("version", 1))
        o.optJSONObject("day")?.let { dy ->
            dy.optString("anchor").takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess }?.let { set.dayAnchor = it }
            set.notifHour = dy.optInt("notif_hour", 8).coerceIn(0, 23); set.notifMinute = dy.optInt("notif_minute", 0).coerceIn(0, 59)
        }
        o.optJSONArray("quiz_groups")?.let { ga -> set.groups = (0 until ga.length()).mapNotNull { gi -> ga.optJSONArray(gi)?.let { g -> (0 until g.length()).map { g.optInt(it) }.toSet() } } }
        if (!valid(set)) null else set
    }.getOrNull()

    /** 99 names, numbered 1…99, each with Arabic and an Arabic + English meaning. */
    fun valid(s: AsmaSet): Boolean = s.names.size == COUNT && s.names.mapIndexed { i, n -> n.n == i + 1 && n.ar.isNotBlank() && !n.meaning["ar"].isNullOrBlank() && !n.meaning["en"].isNullOrBlank() }.all { it }

    fun strip(s: String) = s.filter { it !in '\u064B'..'\u065F' && it != '\u0670' && it != '\u0640' }.replace('\u0671', '\u0627')

    fun bundled(): AsmaSet? = runCatching { parse(App.ctx.assets.open("asma/names.json").bufferedReader().readText()) }.getOrNull()

    fun get(): AsmaSet {
        cur?.let { return it }
        val c = runCatching { if (cacheFile.exists()) parse(cacheFile.readText()) else null }.getOrNull()
        val b = bundled()
        // the server copy wins only when it is at least as new as the bundled one
        val pick = if (c != null && (b == null || c.version >= b.version)) c else b
        cur = pick
        return pick ?: AsmaSet(emptyList(), emptyMap(), "", "", 0)
    }

    /** At most every 6 h: the server copy (validated before use; the old one stays on any error). */
    fun refresh() {
        if (fetching || !Backend.networkEnabled) return
        val last = Prefs.long("asma.fetchedAt")
        if (System.currentTimeMillis() - last < 6 * 3_600_000L && cacheFile.exists()) return
        fetching = true
        Backend.io {
            try {
                val r = Backend.call("GET", url + "?v=" + (System.currentTimeMillis() / 3_600_000))
                val body = r.body
                if (r.code == 200 && body != null) {
                    val s = parse(body)
                    if (s != null) {
                        cacheFile.parentFile?.mkdirs(); cacheFile.writeText(body)
                        Backend.main { Prefs.setLong("asma.fetchedAt", System.currentTimeMillis()); val b = bundled(); if (b == null || s.version >= b.version) { cur = s; ver.intValue++ } }
                    }
                }
            } finally { fetching = false }
        }
    }
}

/** v4.9.8: the same sounds and the same sound setting as the tasbeeh (glass ticks, the «done» cue, the scene's ambient loop; tsb.muted). */
object AsmaAudio {
    var muted: Boolean
        get() = TsbAudio.muted
        set(v) { TsbAudio.muted = v }
    fun init(ctx: Context) = TsbAudio.init(ctx)
    fun tick() = TsbAudio.tap()
    fun done() = TsbAudio.complete()
}

object AsmaHaptic {
    fun light(ctx: Context = App.ctx) = runCatching {
        val vib = ctx.getSystemService(Vibrator::class.java) ?: return@runCatching
        if (Build.VERSION.SDK_INT >= 29) vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)) else vib.vibrate(VibrationEffect.createOneShot(8, 60))
    }
}

/** Needle motion on the frame clock (seconds): eased glide from wherever it is to [to] (in name units, 0…98). */
class AsmaFlow {
    var from = 0.0; var to = 0.0; var t0 = -10.0; var dur = 0.46
    var pulseAt = -10.0; var doneAt = -10.0
    fun pos(t: Double): Double {
        val p = ((t - t0) / dur).coerceIn(0.0, 1.0)
        return from + (to - from) * ease(p)
    }
    fun go(target: Double, t: Double, d: Double = 0.46) { from = pos(t); to = target; t0 = t; dur = d }
    fun jump(target: Double) { from = target; to = target; t0 = -10.0 }
    companion object {
        /** ease-out with a small settle (back, c1 = 1.25). */
        fun ease(p: Double): Double { val c1 = 1.25; val c3 = c1 + 1; val q = p - 1; return 1 + c3 * q * q * q + c1 * q * q }
    }
}

object AsmaUi {
    val red = Color(0xFFE5233D)
    val redHi = Color(0xFFFF5A4E)
    /** Tests: tap hook and fixed insets (top, bottom dp). */
    var tapHook: (() -> Unit)? = null
    var backHook: (() -> Unit)? = null
    var testInsetsDp: Pair<Int, Int>? = null
    /** Tests: answer option k of the current quiz question; index of the right option. */
    var quizHook: ((Int) -> Unit)? = null
    var quizAnswerIndex: (() -> Int)? = null
    val amiri: FontFamily by lazy { FontFamily(Font(R.font.amiri)) }
    val tajawal: FontFamily by lazy { FontFamily(Font(R.font.tajawal_medium, FontWeight.Medium), Font(R.font.tajawal_bold, FontWeight.Bold)) }
    var idx: Int
        get() = Prefs.int("asma.idx").coerceIn(0, AsmaData.COUNT - 1)
        set(v) { Prefs.setInt("asma.idx", v) }
    var done: Boolean
        get() = Prefs.bool("asma.done")
        set(v) { Prefs.setBool("asma.done", v) }
}

@Composable
private fun rememberAsmaClock(): State<Double> {
    val s = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { s.doubleValue = it / 1e9 } }
    return s
}

@Composable
fun AsmaScreen(r: Route) {
    Prefs.watch(); AsmaData.ver.intValue
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val data = remember(AsmaData.ver.intValue) { AsmaData.get() }
    val lang = AsmaData.lang()
    val pushed = remember { Nav.depth > 0 }
    // v4.9.8: the tasbeeh's moving scene behind the dial (same scenes, same picker, same ambient sound), see tsbStart()
    var shown by remember { mutableStateOf<TsbMedia.Shown?>(null) }
    var soundVer by remember { mutableIntStateOf(0) }
    val showScene: (TsbMedia.Shown) -> Unit = remember { { s -> shown = s; Prefs.setStr("tsb.lastbg", s.id); TsbAudio.ambient(ctx.applicationContext, s.sound, s.fallback, s.rawSound) } }
    LaunchedEffect(Unit) { AsmaAudio.init(ctx.applicationContext); tsbStart(ctx, { shown }, showScene); AsmaData.refresh() }
    DisposableEffect(Unit) { onDispose { TsbAudio.leave() } }
    if (pushed) HideTabBar()   // v5.1.1: counter (two screens crossing in the animation left the bar hidden / shown wrongly)
    if (data.names.size != AsmaData.COUNT) { Box(Modifier.fillMaxSize().background(Color(0xFF0C0C0E))); return }

    // v4.9.9: «اسم اليوم» (home card / widget / morning notification) opens the dial on today's name; "quiz" opens «احفظها»
    remember(r) { if (r.arg == "day") { AsmaUi.idx = AsmaDay.index(data); AsmaUi.done = false }; 0 }
    var quiz by remember { mutableStateOf(r.arg == "quiz") }
    androidx.activity.compose.BackHandler(enabled = quiz) { quiz = false }
    val clock = rememberAsmaClock()
    val flow = remember { AsmaFlow().apply { jump(AsmaUi.idx.toDouble()) } }
    var idx by remember { mutableIntStateOf(AsmaUi.idx) }
    var done by remember { mutableStateOf(AsmaUi.done) }
    var dirFwd by remember { mutableStateOf(true) }
    val next: () -> Unit = {
        val t = clock.value
        if (done) {
            // restart: the needle sweeps back to the first name
            done = false; AsmaUi.done = false; dirFwd = true
            idx = 0; AsmaUi.idx = 0; flow.go(0.0, t, 1.25); AsmaAudio.tick(); AsmaHaptic.light()
        } else if (idx >= AsmaData.COUNT - 1) {
            done = true; AsmaUi.done = true; dirFwd = true
            flow.doneAt = t; flow.pulseAt = t; AsmaAudio.done(); Haptics.tick(strong = true)
        } else {
            dirFwd = true; idx += 1; AsmaUi.idx = idx
            flow.go(idx.toDouble(), t); flow.pulseAt = t; AsmaAudio.tick(); AsmaHaptic.light()
        }
    }
    val prev: () -> Unit = {
        val t = clock.value
        if (done) { done = false; AsmaUi.done = false; dirFwd = false; AsmaAudio.tick(); AsmaHaptic.light() }
        else if (idx > 0) { dirFwd = false; idx -= 1; AsmaUi.idx = idx; flow.go(idx.toDouble(), t); AsmaAudio.tick(); AsmaHaptic.light() }
    }
    AsmaUi.tapHook = next; AsmaUi.backHook = prev
    val rtl = Lang.rtl
    val title = if (quiz) data.ui("quiz", lang).ifBlank { L("احفظها") } else data.ui("title", lang).ifBlank { L("أسماء الله الحسنى") }

    val openPicker = { Sheets.show { TsbScenePicker(shown?.id) { b -> tsbPick(ctx, b, { shown }, showScene) } } }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (TsbUi.testNoBackground) Color.Transparent else Color(0xFF05040C)).testTag("asma")) {
        if (!TsbUi.testNoBackground) {
            Crossfade(shown, animationSpec = tween(900), label = "asma-bg") { st -> if (st != null) TsbBackground(st) else Box(Modifier.fillMaxSize().background(Color(0xFF05040C))) }
        }
        // keeps the title, the dial and the name readable over any scene
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.16f to Color.Black.copy(alpha = 0.30f), 0.45f to Color.Black.copy(alpha = 0.22f),
            0.62f to Color.Black.copy(alpha = 0.42f), 1f to Color.Black.copy(alpha = 0.72f))))
        val dens = LocalDensity.current
        val W = maxWidth; val H = maxHeight
        val ti = AsmaUi.testInsetsDp
        val statusTop: Dp = ti?.let { it.first.dp } ?: with(dens) { WindowInsets.statusBars.getTop(dens).toDp() }
        val navBottom: Dp = ti?.let { it.second.dp } ?: with(dens) { WindowInsets.navigationBars.getBottom(dens).toDp() }
        val headerH = 98.dp
        val nameH = 214.dp
        val avail = (H - statusTop - headerH - nameH - navBottom).value - 24f
        val R: Dp = min(W.value * 0.47f, avail / 2f).coerceAtLeast(110f).dp
        val dialTop = statusTop + headerH + ((avail - 2 * R.value) * 0.45f).coerceIn(4f, 60f).dp
        val dialCy = dialTop + R + 4.dp

        if (quiz) {
            AsmaQuizPanel(data, lang, Modifier.fillMaxSize().padding(top = statusTop + 56.dp, bottom = navBottom + 10.dp)) { quiz = false }
        } else {
        // dial (tap = next)
        AsmaDial(flow, clock, data, idx, done, R, dialCy, Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { AsmaUi.tapHook?.invoke() } }
            .pointerInput(rtl) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                    if (abs(dx) > 48.dp.toPx()) { val fwd = if (rtl) dx > 0 else dx < 0; if (fwd) AsmaUi.tapHook?.invoke() else AsmaUi.backHook?.invoke() }
                }) { _, d -> dx += d }
            })
        }

        // header: back · title · sound
        Column(Modifier.fillMaxWidth().padding(top = statusTop)) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp)) { if (quiz) AsmaGlassButton("x") { quiz = false } else if (pushed) AsmaGlassButton("caret-left") { Nav.back() } }
                Text(title, Modifier.weight(1f).padding(horizontal = 6.dp), color = Color.White, fontSize = if (title.length > 20) 15.sp else 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                    fontFamily = if (lang == "ar") AsmaUi.tajawal else null)
                AsmaGlassButton("images") { openPicker() }
                Spacer(Modifier.width(8.dp))
                soundVer
                AsmaGlassButton(if (AsmaAudio.muted) "speaker.slash.fill" else "speaker.wave.2.fill") { AsmaAudio.muted = !AsmaAudio.muted; soundVer++ }
            }
            if (!quiz) AsmaProgress(flow, clock, idx, done, Modifier.padding(horizontal = 26.dp, vertical = 8.dp))
        }
        if (!quiz) {

        // name + meaning (crossfade/slide on every change)
        Box(Modifier.fillMaxWidth().padding(top = dialCy + R + 18.dp).height(nameH)
            .pointerInput(Unit) { detectTapGestures { AsmaUi.tapHook?.invoke() } }) {
            AnimatedContent(Triple(idx, done, lang), transitionSpec = {
                val up = if (dirFwd) 1 else -1
                (fadeIn(tween(320, delayMillis = 90)) + slideInVertically(tween(380, delayMillis = 60)) { it / 9 * up }) togetherWith
                    (fadeOut(tween(170)) + slideOutVertically(tween(220)) { -it / 14 * up })
            }, label = "asma-name") { (i, d, lg) ->
                if (d) AsmaDoneBlock(data, lg) { AsmaUi.tapHook?.invoke() } else AsmaNameBlock(data.names[i], lg)
            }
        }
        // prev · «احفظها» «مشاركة» · next (start side = back, end side = forward); the tap hint only on the first name
        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = navBottom + 14.dp).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (idx == 0 && !done) Text(data.ui("tap_hint", lang), Modifier.padding(bottom = 8.dp), color = Color.White.copy(alpha = 0.34f), fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1,
                fontFamily = if (lang == "ar") AsmaUi.tajawal else null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AsmaGlassButton("caret-left", enabled = idx > 0 || done) { AsmaUi.backHook?.invoke() }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (AsmaFeatures.quiz) AsmaPill("graduation-cap", data.ui("quiz", lang).ifBlank { "احفظها" }, lang, Modifier.testTag("asma-quiz")) { quiz = true }
                    if (AsmaFeatures.quiz && AsmaFeatures.share) Spacer(Modifier.width(10.dp))
                    if (AsmaFeatures.share) AsmaPill("share-network", data.ui("share", lang).ifBlank { "مشاركة" }, lang, Modifier.testTag("asma-share")) {
                        CardShare.pick(ctx, CardShare.forName(data, data.names[if (done) AsmaData.COUNT - 1 else idx], lang), shown)
                    }
                }
                AsmaGlassButton("caret-right") { AsmaUi.tapHook?.invoke() }
            }
        }
        }
    }
}

@Composable
internal fun AsmaPill(icon: String, label: String, lang: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.12f)).clickable { onClick() }.padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PIcon(icon, Color.White, 16.dp)
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, fontFamily = if (lang == "ar") AsmaUi.tajawal else null)
    }
}

@Composable
internal fun AsmaGlassButton(icon: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = if (enabled) 0.11f else 0.05f)).clickable(enabled = enabled) { onClick() }, contentAlignment = Alignment.Center) {
        PIcon(icon, Color.White.copy(alpha = if (enabled) 1f else 0.35f), 18.dp)
    }
}

/** «١٨ / ٩٩» and a 10-segment bar that fills with the needle. */
@Composable
private fun AsmaProgress(flow: AsmaFlow, clock: State<Double>, idx: Int, done: Boolean, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${Lang.num(idx + 1)} / ${Lang.num(AsmaData.COUNT)}", color = Color.White.copy(alpha = 0.86f), fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 58.dp))
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.weight(1f).height(10.dp)) {
            val segs = 10; val gap = 2.5.dp.toPx(); val sw = (size.width - gap * (segs - 1)) / segs
            val f = if (done) 1.0 else ((flow.pos(clock.value) + 1.0) / AsmaData.COUNT).coerceIn(0.0, 1.0)
            val filled = f * segs
            val cr = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            for (s in 0 until segs) {
                val x = s * (sw + gap)
                val xs = if (layoutDirection == LayoutDirection.Rtl) size.width - x - sw else x
                drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(xs, 0f), androidx.compose.ui.geometry.Size(sw, size.height), cr)
                val part = (filled - s).coerceIn(0.0, 1.0).toFloat()
                if (part > 0f) {
                    val w = sw * part
                    val x0 = if (layoutDirection == LayoutDirection.Rtl) xs + sw - w else xs
                    drawRoundRect(Brush.horizontalGradient(listOf(AsmaUi.red, AsmaUi.redHi), startX = x0, endX = x0 + sw), Offset(x0, 0f), androidx.compose.ui.geometry.Size(w, size.height), cr)
                }
            }
        }
    }
}

@Composable
private fun AsmaNameBlock(n: AsmaName, lang: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(n.ar, color = Color.White.copy(alpha = 0.95f), fontSize = 44.sp, fontFamily = AsmaUi.amiri, textAlign = TextAlign.Center, maxLines = 1,
                style = TextStyle(lineHeight = 70.sp), modifier = Modifier.testTag("asma-name"))
        }
        Box(Modifier.padding(top = 2.dp).width(30.dp).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(AsmaUi.red))
        Spacer(Modifier.height(12.dp))
        if (lang == "ar") {
            Text(n.meaningFor("ar"), color = Color.White.copy(alpha = 0.74f), fontSize = 16.5.sp, fontFamily = AsmaUi.tajawal, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, lineHeight = 26.sp, maxLines = 3)
        } else {
            // Urdu reads the Arabic name itself; the other languages get the transliteration
            if (lang != "ur") {
                Text(n.translit(lang), color = Color.White.copy(alpha = 0.90f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
                Spacer(Modifier.height(6.dp))
            }
            Text(n.meaningFor(lang), color = Color.White.copy(alpha = 0.66f), fontSize = 14.5.sp, textAlign = TextAlign.Center, lineHeight = 21.sp, maxLines = 3)
        }
    }
}

@Composable
private fun AsmaDoneBlock(data: AsmaSet, lang: String, restart: () -> Unit) {
    val rtl = Lang.rtl
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(data.ui("done_title", lang), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
            fontFamily = if (lang == "ar") AsmaUi.tajawal else null)
        Spacer(Modifier.height(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text("«" + data.hadithAr + "»", color = Color.White.copy(alpha = 0.88f), fontSize = 16.sp, fontFamily = AsmaUi.amiri, textAlign = TextAlign.Center, lineHeight = 27.sp, maxLines = 3)
        }
        if (lang == "ar") {
            Text(data.hadithRef, color = Color.White.copy(alpha = 0.42f), fontSize = 11.5.sp, textAlign = TextAlign.Center, maxLines = 1, fontFamily = AsmaUi.tajawal)
        } else {
            Spacer(Modifier.height(2.dp))
            Text(data.ui("done_sub", lang), color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 16.sp, maxLines = 4)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(AsmaUi.red).clickable { restart() }.padding(horizontal = 22.dp, vertical = 8.dp)) {
            Text(data.ui("restart", lang), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = if (lang == "ar") AsmaUi.tajawal else null)
        }
    }
}

/** The dial: raised dark disk, 99 ticks (passed = white), the names around, red needle + marker, the app's sun mark in the centre. */
@Composable
private fun AsmaDial(flow: AsmaFlow, clock: State<Double>, data: AsmaSet, idx: Int, done: Boolean, Rdp: Dp, cyDp: Dp, modifier: Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 120)
    val dens = LocalDensity.current
    val R = with(dens) { Rdp.toPx() }
    val labelPx = R * 0.050f
    val labels: List<TextLayoutResult> = remember(data, R) {
        val fs = with(dens) { labelPx.toSp() }
        data.names.map { measurer.measure(it.plain, TextStyle(color = Color.White, fontSize = fs, fontFamily = AsmaUi.tajawal, fontWeight = FontWeight.Bold)) }
    }
    Canvas(modifier) {
        val t = clock.value
        val a = flow.pos(t)
        val cx = size.width / 2f
        val cy = cyDp.toPx()
        val c = Offset(cx, cy)
        val N = AsmaData.COUNT
        val step = 360.0 / N
        fun dir(k: Double): Offset { val th = Math.toRadians(k * step); return Offset(sin(th).toFloat(), -cos(th).toFloat()) }
        // soft glow behind + drop shadow ring
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent), c, R * 1.35f), R * 1.35f, c)
        drawCircle(Brush.radialGradient(0.80f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = c, radius = R * 1.07f), R * 1.07f, c)
        // disk + bevel rim
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1E1E22).copy(alpha = 0.80f), Color(0xFF16161A).copy(alpha = 0.84f), Color(0xFF111114).copy(alpha = 0.90f)), c, R), R, c)
        drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.10f)), Offset(cx - R, cy - R), Offset(cx + R, cy + R)), R - 1.dp.toPx(), c, style = Stroke(1.6.dp.toPx()))
        drawCircle(Color.Black.copy(alpha = 0.35f), R * 0.975f, c, style = Stroke(1.dp.toPx()))
        // thin inner guide rings
        drawCircle(Color.White.copy(alpha = 0.06f), R * 0.685f, c, style = Stroke(0.8.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.045f), R * 0.865f, c, style = Stroke(0.8.dp.toPx()))
        // ticks
        val lit = if (done) N.toDouble() else a + 0.5
        for (k in 0 until N) {
            val d = dir(k.toDouble())
            val major = k % 11 == 0
            val r2 = R * 0.952f; val r1 = if (major) R * 0.872f else R * 0.905f
            val on = k < lit
            val near = (1.0 - abs(k - a)).coerceIn(0.0, 1.0).toFloat()
            val col = if (on) Color.White.copy(alpha = if (major) 0.95f else 0.78f) else Color.White.copy(alpha = if (major) 0.42f else 0.22f)
            drawLine(col, c + d * r1, c + d * r2, strokeWidth = (if (major) 1.7f else 1.05f).dp.toPx() + near * 0.6f, cap = StrokeCap.Round)
        }
        // names around (radial; right half reads outward, left half reads inward — always upright-ish), outer ends aligned
        val rOut = R * 0.845f
        for (k in 0 until N) {
            val lay = labels[k]
            val deg = (k * step).toFloat()
            val hl = if (done) 0f else (1.0 - abs(k - a)).coerceIn(0.0, 1.0).toFloat()
            val passed = done || k <= idx
            val base = if (passed) 0.80f else 0.40f
            val alpha = base + hl * (1f - base)
            val maxW = R * 0.33f
            val w0 = lay.size.width.toFloat(); val h0 = lay.size.height.toFloat()
            val fit = if (w0 > maxW) maxW / w0 else 1f
            val sc = fit * (1f + 0.30f * hl)
            val right = deg < 180f
            rotate(if (right) deg - 90f else deg + 90f, c) {
                val w = w0 * sc
                val x0 = if (right) cx + rOut - w else cx - rOut
                scale(sc, sc, Offset(x0, cy)) {
                    if (hl > 0.02f) drawRoundRect(Color.Black.copy(alpha = 0.55f * hl), Offset(x0 - 3.dp.toPx() / sc, cy - h0 / 2f - 1.dp.toPx() / sc),
                        androidx.compose.ui.geometry.Size(w0 + 6.dp.toPx() / sc, h0 + 2.dp.toPx() / sc), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx() / sc))
                    drawText(lay, color = Color.White, topLeft = Offset(x0, cy - h0 / 2f), alpha = alpha)
                }
            }
        }
        // centre hub
        val hubR = R * 0.245f
        val pulse = ((t - flow.pulseAt) / 0.7).toFloat()
        if (pulse in 0f..1f) drawCircle(AsmaUi.red.copy(alpha = 0.35f * (1f - pulse)), hubR * (1f + 0.42f * pulse), c, style = Stroke((2.4f * (1f - pulse) + 0.6f).dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF17171A), Color(0xFF0C0C0E)), c, hubR), hubR, c)
        drawCircle(Color.White.copy(alpha = 0.13f), hubR, c, style = Stroke(1.dp.toPx()))
        asmaSunMark(c, hubR, if (pulse in 0f..1f) 1f + 0.035f * sin(PI.toFloat() * pulse) else 1f)
        // completion: a red light runs once around the rim
        val dp = ((t - flow.doneAt) / 1.6).toFloat()
        if (done && dp in 0f..1f) {
            val d = dir(dp * N.toDouble())
            drawCircle(Brush.radialGradient(listOf(AsmaUi.redHi.copy(alpha = 0.8f * (1f - dp)), Color.Transparent), c + d * (R * 0.93f), R * 0.12f), R * 0.12f, c + d * (R * 0.93f))
        }
        // needle
        val d = dir(a)
        val p0 = c + d * (hubR + 4.dp.toPx())
        val p1 = c + d * (R * 0.60f)
        drawLine(AsmaUi.red.copy(alpha = 0.22f), p0, p1, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
        drawLine(AsmaUi.red, p0, p1, strokeWidth = 2.3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color(0xFF0E0E10), 5.dp.toPx(), p0)
        drawCircle(AsmaUi.red, 5.dp.toPx(), p0, style = Stroke(2.dp.toPx()))
        // marker ring on the tick band
        val pm = c + d * (R * 0.912f)
        drawCircle(AsmaUi.red.copy(alpha = 0.25f), 7.5.dp.toPx(), pm)
        drawCircle(AsmaUi.redHi, 5.5.dp.toPx(), pm, style = Stroke(1.8.dp.toPx()))
    }
}

/** The app's mark (rising sun over two lines), white, drawn — no image. */
private fun DrawScope.asmaSunMark(c: Offset, hubR: Float, s: Float) {
    val u = hubR * 0.62f * s
    val y0 = c.y + u * 0.10f
    val white = Color.White.copy(alpha = 0.92f)
    val sun = u * 0.36f
    drawArc(white, 180f, 180f, true, Offset(c.x - sun, y0 - sun), androidx.compose.ui.geometry.Size(sun * 2, sun * 2))
    for (i in 0 until 5) {
        val th = Math.toRadians(-150.0 + i * 30.0)
        val dx = cos(th).toFloat(); val dy = sin(th).toFloat()
        drawLine(white, Offset(c.x + dx * u * 0.52f, y0 + dy * u * 0.52f), Offset(c.x + dx * u * 0.74f, y0 + dy * u * 0.74f), strokeWidth = u * 0.085f, cap = StrokeCap.Round)
    }
    drawLine(white, Offset(c.x - u * 0.78f, y0 + u * 0.16f), Offset(c.x + u * 0.78f, y0 + u * 0.16f), strokeWidth = u * 0.075f, cap = StrokeCap.Round)
    drawLine(white.copy(alpha = 0.7f), Offset(c.x - u * 0.46f, y0 + u * 0.34f), Offset(c.x + u * 0.46f, y0 + u * 0.34f), strokeWidth = u * 0.075f, cap = StrokeCap.Round)
}
