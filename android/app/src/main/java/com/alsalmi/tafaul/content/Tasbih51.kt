package com.alsalmi.tafaul

import androidx.compose.ui.platform.testTag
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

// v5.1 beta 2 (vc51) — المسبحة, cinematic: full-screen scene, thin wavy string of small glass beads, small counter, options in a sheet.
// Everything that moves is computed from the frame clock: the wave breathes, beads glide one spacing per tap (0.32 s ease-out from
// wherever they are, so fast taps stay continuous), ripple ring, "+1", counter pop, round light particles.

/** Bead flow state, in seconds on the frame clock. */
class TsbFlow {
    var from = -9.0; var to = 0.0; var t0 = 0.0; var dur = 1.25
    val taps = ArrayList<Double>()
    var done = -100.0
    fun phase(t: Double): Double {
        val k = ((t - t0) / dur).coerceIn(0.0, 1.0)
        val e = if (dur > 0.5) 1 - (1 - k).pow(3) else 1 - (1 - k).pow(2)
        return from + (to - from) * e
    }
    fun tap(t: Double) {
        from = phase(t); to = Math.round(to).toDouble() + 1; t0 = t; dur = 0.32
        taps.add(t); while (taps.size > 6) taps.removeAt(0)
    }
    fun enter(t: Double) { from = to - 9; t0 = t; dur = 1.25 }
    fun lastTap() = taps.lastOrNull() ?: -100.0
}

object TsbDraw {
    fun rnd(i: Int, salt: Int): Double {
        var x = (i.toLong() * 2654435761L + salt * 40503L) xor -0x61c8864680b583ebL
        x = (x xor (x ushr 30)) * -0x40a7b892e31b1a47L; x = (x xor (x ushr 27)) * -0x6b2fb644ecceee15L; x = x xor (x ushr 31)
        return ((x % 10000 + 10000) % 10000) / 10000.0
    }
    fun waveY(x: Float, w: Float, cy: Float, t: Double): Float {
        val a0 = w * 0.052
        val breathe = 1 + 0.10 * sin(2 * PI * t / 5.6)
        val q = ((x - w / 2) / w).toDouble()
        val main = cos(2 * PI * q) * a0 * breathe
        val drift = sin(2 * PI * (q * 1.4) - 2 * PI * t / 7.5) * a0 * 0.16
        return cy + (main + drift).toFloat()
    }
    private fun smooth(x: Float) = x * x * (3 - 2 * x)

    fun particles(d: DrawScope, t: Double) = with(d) {
        val w = size.width; val h = size.height
        for (i in 0 until 28) {
            val s1 = rnd(i, 1); val s2 = rnd(i, 2); val s3 = rnd(i, 3)
            val speed = (5 + 9 * s2) * density
            val span = h * 0.62
            val m = ((s1 * span + t * speed) % span)
            val yy = h - (h * 0.04f + m.toFloat())
            val xx = w * s3.toFloat() + (sin(t * (0.3 + s1 * 0.4) + i) * 14 * density).toFloat()
            val life = m / span
            val fade = sin(PI * life)
            val tw = 0.55 + 0.45 * sin(t * (1.2 + s2 * 1.6) + i * 1.7)
            val r = ((0.8 + 1.5 * s2) * density).toFloat()
            val a = (0.55 * fade * tw).toFloat()
            val p = Offset(xx, yy)
            drawCircle(Brush.radialGradient(listOf(Color(0.85f, 0.95f, 1f, a * 0.35f), Color.Transparent), p, r * 3), r * 3, p)
            drawCircle(Color(0.92f, 0.97f, 1f, a), r, p)
        }
    }

    fun string(d: DrawScope, t: Double, flow: TsbFlow, markerBase: Double, target: Int, cy: Float, plus: (Offset, Float, Float) -> Unit) = with(d) {
        val w = size.width
        val n = 180
        val x0 = -w * 0.06f; val x1 = w * 1.06f
        val px = FloatArray(n + 1); val py = FloatArray(n + 1); val len = FloatArray(n + 1)
        for (i in 0..n) {
            val x = x0 + (x1 - x0) * i / n
            px[i] = x; py[i] = waveY(x, w, cy, t)
            if (i > 0) len[i] = len[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1])
        }
        fun at(s: Float): Offset {
            if (s <= 0f) return Offset(px[0], py[0]); if (s >= len[n]) return Offset(px[n], py[n])
            var lo = 0; var hi = n
            while (hi - lo > 1) { val m = (lo + hi) / 2; if (len[m] < s) lo = m else hi = m }
            val k = (s - len[lo]) / max(len[hi] - len[lo], 0.0001f)
            return Offset(px[lo] + (px[hi] - px[lo]) * k, py[lo] + (py[hi] - py[lo]) * k)
        }
        var sc: Float
        run { var lo = 0; var hi = n; while (hi - lo > 1) { val m = (lo + hi) / 2; if (px[m] < w / 2) lo = m else hi = m }; sc = len[lo] }
        val path = Path().apply { moveTo(px[0], py[0]); for (i in 1..n) lineTo(px[i], py[i]) }
        drawPath(path, Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.White.copy(alpha = 0.42f), 0.5f to Color.White.copy(alpha = 0.55f),
            0.84f to Color.White.copy(alpha = 0.42f), 1f to Color.Transparent, startX = 0f, endX = w), style = Stroke(1.1f * density))

        val ph = flow.phase(t)
        val fl = floor(ph); val fr = ph - fl
        val gap = w / 22.5f
        val rb = w / 54f
        val since = t - flow.lastTap()
        val tapGlow = if (since < 0.6) (1 - since / 0.6).pow(2) else 0.0
        val centre = at(sc)
        val gr = rb * (5.2f + 1.6f * tapGlow.toFloat())
        drawOval(Brush.radialGradient(listOf(Color(0.80f, 0.96f, 1f, (0.26 + 0.30 * tapGlow).toFloat()), Color.Transparent), centre, gr),
            Offset(centre.x - gr, centre.y - gr * 0.9f), Size(gr * 2, gr * 1.8f))
        val doneK = t - flow.done
        if (doneK < 1.4) {
            val k = (doneK / 1.4).toFloat(); val rr = rb * (3 + 22 * k)
            drawCircle(Brush.radialGradient(listOf(Color(1f, 0.85f, 0.6f, 0.35f * (1 - k)), Color.Transparent), centre, rr), rr, centre)
        }
        val step = if (target == 100) 10 else 11
        val order = (-14..14).sortedByDescending { abs(it + fr) }
        for (k in order) {
            val u = k + fr
            val p = at(sc + (u * gap).toFloat())
            val ex = (p.x / (w * 0.16f)).coerceIn(0f, 1f); val ex2 = ((w - p.x) / (w * 0.16f)).coerceIn(0f, 1f)
            val edge = smooth(ex) * smooth(ex2)
            if (edge <= 0.01f) continue
            val dd = abs(u)
            val emph = 1 + 0.32 * exp(-(dd * dd) / 2.2)
            val j = fl.toLong() - k
            val rel = j - markerBase.roundToLong()
            val kind = if (((rel % target) + target) % target == 0L) 2 else if (((rel % step) + step) % step == 0L) 1 else 0
            val r = rb * emph.toFloat() * (if (kind == 2) 1.18f else 1f) * (0.88f + 0.12f * edge)
            bead(this, p, r, kind, edge, if (dd < 0.5) tapGlow.toFloat() else 0f)
        }
        val cr = rb * 1.32f
        drawCircle(Color.White.copy(alpha = 0.20f), cr * 1.75f, centre, style = Stroke(0.8f * density))
        for (tt in flow.taps) {
            val k = ((t - tt) / 0.5).toFloat(); if (k < 0f || k >= 1f) continue
            val e = 1 - (1 - k).pow(2)
            drawCircle(Color(0.86f, 0.98f, 1f, 0.75f * (1 - k) * (1 - k)), cr * (1.75f + 2.6f * e), centre, style = Stroke((1.6f * (1 - k) + 0.4f) * density))
        }
        for (tt in flow.taps) {
            val k = ((t - tt) / 0.75).toFloat(); if (k < 0f || k >= 1f) continue
            val pop = if (k < 0.18f) 0.7f + 0.3f * (k / 0.18f) * 1.15f else 1f
            plus(Offset(centre.x + cr * 2.3f, centre.y - cr * 2.6f - 26 * density * (1 - (1 - k).pow(2))), (1 - k) * (1 - k * 0.2f), pop)
        }
    }

    fun bead(d: DrawScope, p: Offset, r: Float, kind: Int, alpha: Float, lit: Float) = with(d) {
        drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.32f * alpha), Color.Transparent), Offset(p.x, p.y + r * 0.45f), r * 1.2f),
            Offset(p.x - r * 1.1f, p.y - r * 0.5f), Size(r * 2.2f, r * 2f))
        val cols = when (kind) {
            1 -> listOf(Color(1f, 0.86f, 0.80f), Color(0.95f, 0.42f, 0.28f), Color(0.62f, 0.13f, 0.08f), Color(0.25f, 0.04f, 0.03f))
            2 -> listOf(Color(1f, 0.95f, 0.82f), Color(1f, 0.74f, 0.38f), Color(0.78f, 0.42f, 0.12f), Color(0.32f, 0.15f, 0.04f))
            else -> listOf(Color(0.97f, 1f, 1f), Color(0.76f, 0.91f, 0.93f), Color(0.40f, 0.58f, 0.64f), Color(0.13f, 0.22f, 0.27f))
        }.map { it.copy(alpha = alpha) }
        val hl = Offset(p.x - r * 0.36f, p.y - r * 0.40f)
        drawCircle(Brush.radialGradient(0f to cols[0], 0.28f to cols[1], 0.72f to cols[2], 1f to cols[3], center = hl, radius = r * 1.75f), r, p)
        val bl = Offset(p.x + r * 0.30f, p.y + r * 0.42f)
        val bc = if (kind == 0) Color(0.75f, 1f, 1f) else Color(1f, 0.85f, 0.6f)
        drawCircle(Brush.radialGradient(listOf(bc.copy(alpha = 0.42f * alpha), Color.Transparent), bl, r * 0.75f), r, p)
        if (lit > 0f) drawCircle(Color.White.copy(alpha = 0.35f * lit * alpha), r, p)
        drawCircle(Color.White.copy(alpha = 0.28f * alpha), r, p, style = Stroke(max(0.5f * density, r * 0.07f)))
        drawOval(Color.White.copy(alpha = 0.92f * alpha), Offset(hl.x - r * 0.20f, hl.y - r * 0.13f), Size(r * 0.40f, r * 0.26f))
    }
}

/** Frame clock in seconds (the Compose frame time, so tests with a paused clock are deterministic). */
@Composable
private fun rememberFrameSeconds(): State<Double> {
    val s = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { s.doubleValue = it / 1e9 } }
    return s
}

@Composable
fun CtTasbeehBody51() {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val ctx = LocalContext.current
    val sel = CtTasbeeh.selected.coerceIn(0, CtTasbeeh.adhkar.size - 1)
    var shown by remember { mutableStateOf<TsbMedia.Shown?>(null) }
    // v5.3 (vc53): the scene picked by hand, or random/occasion; offline-first (bundled + downloaded scenes), see tsbStart()
    val showScene: (TsbMedia.Shown) -> Unit = remember { { s -> shown = s; Prefs.setStr("tsb.lastbg", s.id); TsbAudio.ambient(ctx.applicationContext, s.sound, s.fallback, s.rawSound) } }
    LaunchedEffect(Unit) {
        TsbAudio.init(ctx.applicationContext)
        tsbStart(ctx, { shown }, showScene)
    }
    val pushed = remember { Nav.depth > 0 }
    DisposableEffect(Unit) { onDispose { TsbAudio.leave() } }
    if (pushed) HideTabBar()   // v5.1.1: counter (two screens crossing in the animation left the bar hidden / shown wrongly)

    val dark = TTheme.resolve(true)
    CompositionLocalProvider(LocalTT provides dark) {
        val clock = rememberFrameSeconds()
        val flow = remember { TsbFlow() }
        var markerBase by remember { mutableDoubleStateOf(-CtTasbeeh.count.toDouble()) }
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { withFrameNanos { flow.enter(it / 1e9) }; enter.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        val measurer = rememberTextMeasurer()
        val warm = Color(0xFFFA9E52)
        val onTap = {
            val before = CtTasbeeh.count
            CtTasbeeh.increment()
            if (before + 1 >= CtTasbeeh.target) { TsbAudio.complete(); flow.done = clock.value } else TsbAudio.tap()
            flow.tap(clock.value)
        }
        val select = { i: Int -> if (CtTasbeeh.selected != i) { CtTasbeeh.selected = i; markerBase = flow.to - CtTasbeeh.count; Haptics.tick() } }
        val openSheet = { Sheets.show { TsbOptions51(select, { markerBase = flow.to - CtTasbeeh.count }, { markerBase = flow.to }) } }
        val openPicker = { Sheets.show { TsbScenePicker(shown?.id) { b -> tsbPick(ctx, b, { shown }, showScene) } } }
        TsbUi.tapHook = onTap
        BoxWithConstraints(Modifier.fillMaxSize().then(if (TsbUi.testNoBackground) Modifier else Modifier.background(Color(0xFF030408)))) {
            val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
            val dens = LocalDensity.current
            val cyR = 0.47f
            // v5.2 (vc52): dhikr block centred-high between the top buttons and the bead band (was a fixed 58dp under the status bar);
            // totals lifted clear of the gesture bar. Same rules as iOS b41.
            val ti = TsbUi.testInsetsDp
            val statusTop = ti?.let { with(dens) { it.first.dp.toPx() } } ?: WindowInsets.statusBars.getTop(dens).toFloat()
            val navBottom = ti?.let { with(dens) { it.second.dp.toPx() } } ?: WindowInsets.navigationBars.getBottom(dens).toFloat()
            var textHpx by remember { mutableIntStateOf(0) }
            val regTop = statusTop + with(dens) { 52.dp.toPx() }
            val bandTop = hPx * cyR - wPx * 0.075f
            val region = max(bandTop - regTop, with(dens) { 80.dp.toPx() })
            val th = if (textHpx > 0) textHpx.toFloat() else with(dens) { 180.dp.toPx() }
            val tsc = if (th > region) max(region / th, 0.72f) else 1f
            val ty = regTop + max(region - th * tsc, 0f) * 0.3f
            if (!TsbUi.testNoBackground) {
                Crossfade(shown, animationSpec = tween(900), label = "tsb-bg") { st -> if (st != null) TsbBackground(st) else Box(Modifier.fillMaxSize().background(Color(0xFF05040C))) }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.50f), 0.30f to Color.Black.copy(alpha = 0.18f), 0.46f to Color.Transparent,
                0.70f to Color.Black.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.55f))))
            // tap anywhere to count
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { onTap() })
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = enter.value }) {
                val t = clock.value
                TsbDraw.particles(this, t)
                TsbDraw.string(this, t, flow, markerBase, CtTasbeeh.target, size.height * cyR) { at, a, pop ->
                    val lay = measurer.measure("\u200E+1", TextStyle(color = Color(1f, 0.80f, 0.62f), fontSize = (15 * pop).sp, fontWeight = FontWeight.Bold))
                    drawText(lay, topLeft = Offset(at.x - lay.size.width / 2f, at.y - lay.size.height / 2f), alpha = a.coerceIn(0f, 1f))
                }
            }
            // top: back · mute · options (small, translucent)
            Row(Modifier.fillMaxWidth().then(if (ti != null) Modifier.padding(top = ti.first.dp) else Modifier.statusBarsPadding()).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pushed) SmallGlassButton("caret-left") { Nav.back() }
                Spacer(Modifier.weight(1f))
                // v5.3: scene picker · share card
                SmallGlassButton("images") { openPicker() }
                Spacer(Modifier.width(8.dp))
                SmallGlassButton("share-network") { TsbShare.share(ctx, shown, sel) }
                Spacer(Modifier.width(8.dp))
                SmallGlassButton(if (TsbAudio.muted) "speaker.slash.fill" else "speaker.wave.2.fill") { TsbAudio.muted = !TsbAudio.muted; CtTasbeeh.ver.intValue++ }
                Spacer(Modifier.width(8.dp))
                SmallGlassButton("sliders-horizontal") { openSheet() }
            }
            // dhikr text block
            Column(Modifier.fillMaxWidth().offset { IntOffset(0, ty.roundToInt()) }.padding(horizontal = 22.dp)
                .onSizeChanged { if (it.height != textHpx) textHpx = it.height }
                .graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * -14.dp.toPx(); scaleX = tsc; scaleY = tsc; transformOrigin = TransformOrigin(0.5f, 0f) }
                .pointerInput(sel) {
                    var dx = 0f
                    detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                        if (abs(dx) > 44.dp.toPx()) { val n = CtTasbeeh.adhkar.size; select((sel + (if (dx < 0) 1 else n - 1)) % n) }
                    }) { _, d -> dx += d }
                }
                .pointerInput(Unit) { detectTapGestures { onTap() } },
                horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(sel, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, label = "tsb-dhikr") { s ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(CtTasbeeh.adhkar[s], Modifier.fillMaxWidth(), color = Color.White, fontSize = 42.sp, fontFamily = Fonts.amiri, textAlign = TextAlign.Center, maxLines = 1,
                            softWrap = false, style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 3f), 18f)))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.size(5.dp).background(warm, CircleShape))
                        Spacer(Modifier.height(12.dp))
                        Text(TsbUi.translit[s], Modifier.fillMaxWidth(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 2f), 10f)))
                        val tr = Tr.text("t$s")
                        if (tr != null) {
                            Text(tr, Modifier.fillMaxWidth().padding(top = 7.dp), color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2,
                                fontFamily = Fonts.ui, style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 8f)))
                            Text(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), Modifier.fillMaxWidth().padding(top = 4.dp), color = Color(1f, 0.50f, 0.46f, 0.72f),
                                fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, fontFamily = Fonts.ui)
                        } else {
                            Text(CtTasbeeh.refs[s], Modifier.padding(top = 7.dp), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Fonts.ui)
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (i in CtTasbeeh.adhkar.indices) {
                        Box(Modifier.size(width = 16.dp, height = 22.dp).clickable(remember { MutableInteractionSource() }, null) { select(i) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(if (i == sel) 6.dp else 5.dp).background(Color.White.copy(alpha = if (i == sel) 0.85f else 0.25f), CircleShape))
                        }
                    }
                }
            }
            // counter under the string
            val cyDp = with(dens) { (hPx * cyR + wPx * 0.052f + 80.dp.toPx()).toDp() }
            Column(Modifier.align(Alignment.TopCenter).offset(y = cyDp - 43.dp).graphicsLayer { alpha = enter.value; val s = 0.9f + 0.1f * enter.value; scaleX = s; scaleY = s }
                .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onLongPress = { openSheet() }) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                val t = clock.value
                val k = (t - flow.lastTap()) / 0.24
                val pop = if (k in 0.0..1.0) 1 + 0.10 * sin(PI * k) else 1.0
                val dk = t - flow.done
                Box(Modifier.size(86.dp).testTag("tsb_ring"), contentAlignment = Alignment.Center) {
                    val p = (CtTasbeeh.count.toFloat() / CtTasbeeh.target).coerceIn(0f, 1f)
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension / 2
                        if (dk in 0.0..0.9) {
                            val q = (dk / 0.9).toFloat()
                            drawCircle(Color(1f, 0.86f, 0.62f, 0.6f * (1 - q)), r * (1 + 0.55f * q), c, style = Stroke(1.5f * density))
                        }
                        drawCircle(Color.Black.copy(alpha = 0.46f), r, c)
                        val sw = 2.5f * density; val inset = 3 * density + sw / 2
                        drawCircle(Color.White.copy(alpha = 0.13f), r - inset, c, style = Stroke(sw))
                        drawArc(Color(0.80f, 0.95f, 0.98f), -90f, 360f * p, false, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    Text(Lang.num(CtTasbeeh.count), Modifier.offset(y = 1.dp).scale(pop.toFloat()).testTag("tsb_count"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)   // v5.4: app numerals, centred
                }
                Spacer(Modifier.height(8.dp))
                Text("\u200E/" + Lang.num(CtTasbeeh.target), Modifier.width(120.dp).testTag("tsb_goal"), color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
            // totals, tiny, at the bottom (opens the options)
            // v5.2: higher (clear of the gesture bar, ~90dp above where b40/vc51 sat), a little larger and brighter; never into the counter
            val counterBottom = hPx * cyR + wPx * 0.052f + with(dens) { (80 + 43 + 8 + 18).dp.toPx() }
            // v5.3: the capsule is two lines now (goal + streak over the totals), so its centre sits a little higher; never into the counter
            val barReserve = if (pushed) 0f else with(dens) { 86.dp.toPx() }   // floating glass bar visible (tab version): stats capsule sits fully above it
            val statsY = min(max(hPx - navBottom - barReserve - with(dens) { 88.dp.toPx() }, counterBottom + with(dens) { 42.dp.toPx() }), hPx - navBottom - barReserve - with(dens) { 34.dp.toPx() })
            var statsH by remember { mutableIntStateOf(0) }
            Column(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (statsY - statsH / 2f).roundToInt()) }.onSizeChanged { statsH = it.height }.testTag("tsb_pill")
                .clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.26f))
                .clickable { openSheet() }.padding(horizontal = 18.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TsbGoalLine()
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    val c = Color.White.copy(alpha = 0.84f)
                    val sh = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 8f))
                    // v5.4: a thin bar between the two totals (the «·» read like an Arabic zero «٠» next to Arabic-Indic digits)
                    for ((i, w) in listOf(L("الدورات"), Lang.num(CtTasbeeh.rounds), "|", L("المجموع"), Lang.num(CtTasbeeh.total)).withIndex())
                        if (w == "|") Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(12.dp).background(c.copy(alpha = 0.45f)))
                        else Text(w, color = c, fontSize = 14.5.sp, fontWeight = if (i == 1 || i == 4) FontWeight.SemiBold else FontWeight.Medium, fontFamily = Fonts.ui, maxLines = 1, style = sh)
                }
            }
        }
    }
}

@Composable
private fun SmallGlassButton(icon: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        PIcon(icon, Color.White, 18.dp)
    }
}

/** Options sheet: dhikr list, 33/100, totals, reset (kept off the main screen). */
@Composable
fun ColumnScope.TsbOptions51(select: (Int) -> Unit, onTarget: () -> Unit, onReset: () -> Unit) {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val sel = CtTasbeeh.selected
    Txt(L("المسبحة"), size = 20.sp, weight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    for (i in CtTasbeeh.adhkar.indices) {
        val on = sel == i
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(tt().fg.copy(alpha = if (on) 0.12f else 0.05f))
            .clickable { select(i); Sheets.close() }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).background(if (on) Color(0xFFFAA85C) else tt().fg.copy(alpha = 0.18f), CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(CtTasbeeh.adhkar[i], color = tt().fg, fontSize = 20.sp, fontFamily = Fonts.amiri, maxLines = 1)
                Text(TsbUi.translit[i], color = tt().fg.copy(alpha = 0.65f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Segmented(listOf(L("٣٣"), L("١٠٠")), if (CtTasbeeh.target == 100) 1 else 0, { CtTasbeeh.target = if (it == 1) 100 else 33; onTarget() }, Modifier.widthIn(max = 220.dp))
    }
    Spacer(Modifier.height(10.dp))
    TsbGoalOptions()
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((title, n) in listOf(L("العدد") to CtTasbeeh.count, L("الدورات") to CtTasbeeh.rounds, L("المجموع") to CtTasbeeh.total))
            Column(Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(14.dp)).background(tt().fg.copy(alpha = 0.07f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Txt("$n", size = 19.sp, weight = FontWeight.Bold)
                Txt(title, size = 12.sp, weight = FontWeight.SemiBold, color = tt().fg.copy(alpha = 0.65f))
            }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(tt().fg.copy(alpha = 0.10f)).clickable { CtTasbeeh.reset(); onReset(); Sheets.close() }, contentAlignment = Alignment.Center) {
            Txt(L("تصفير"), size = 15.sp, weight = FontWeight.SemiBold)
        }
        Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(Color.Red.copy(alpha = 0.14f)).clickable {
            Sheets.close(); Sheets.confirm(L("تصفير كل العدّادات"), destructive = true, confirm = L("تصفير")) { CtTasbeeh.resetAll(); onReset() }
        }, contentAlignment = Alignment.Center) {
            Txt(L("تصفير كل العدّادات"), size = 15.sp, weight = FontWeight.SemiBold, color = Color(0xFFFF6B6B), maxLines = 1)
        }
    }
    Spacer(Modifier.height(8.dp))
}
