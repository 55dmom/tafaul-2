package com.alsalmi.tafaul

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// v5.0 (vc62) — «تسبيح من الويدجت»: a home-screen widget whose tap adds one to the app's tasbeeh counter (same prefs as the
// in-app مسبحة: tsb.count / tsb.total / tsb.rounds / daily goal) without opening the app; the small corner opens the tasbeeh.
// The in-app counter redraws the widget on every change (debounced). Server switch widget_tasbeeh_enabled = off → a tap opens the app.

object TsbWidget {
    val on get() = Remote.flag("widget_tasbeeh_enabled", true)
    /** One tap from the widget (a completed round resets at once — there is no screen to show the 600 ms «تم»). */
    fun inc(ctx: Context) {
        val c = CtTasbeeh.count + 1
        Prefs.setInt("tsb.total", CtTasbeeh.total + 1)
        runCatching { TsbGoal.tap() }
        if (c >= CtTasbeeh.target) { Prefs.setInt("tsb.rounds", CtTasbeeh.rounds + 1); Prefs.setInt("tsb.count", 0); Prefs.setLong("tsb.w.done", System.currentTimeMillis()); Haptics.tick(ctx, strong = true) }
        else { Prefs.setInt("tsb.count", c); Haptics.tick(ctx, strong = c % 10 == 0) }
        CtTasbeeh.ver.intValue++
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending = false
    private var hooked = false
    /** The app's own counter changed → redraw the widget (≤ 3 per second). */
    fun hook() {
        if (hooked) return; hooked = true
        Prefs.listeners += { k -> if (k == "tsb.count" || k == "tsb.sel" || k == "tsb.target" || k == "lang") schedule() }
    }
    private fun schedule() {
        if (pending || !App.ready) return
        pending = true
        scope.launch { kotlinx.coroutines.delay(300); pending = false; runCatching { WTasbeehW().updateAll(App.ctx) } }
    }

    /** The widget picture: ring (count / target), the dhikr, the count, rounds, a «اضغط» hint. */
    fun draw(wDp: Float, hDp: Float, d: Float, dark: Boolean = true, cornerLeft: Boolean = !Lang.rtl, now: Long = System.currentTimeMillis()): Bitmap {
        val w = (wDp * d).toInt().coerceAtLeast(40); val h = (hDp * d).toInt().coerceAtLeast(40)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = 22f * d
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), if (dark) intArrayOf(0xFF0F2A2E.toInt(), 0xFF173C33.toInt()) else intArrayOf(0xFFFFF4E0.toInt(), 0xFFE7F5EC.toInt()), null, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, bg)
        val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF1E2A28.toInt()
        val dim = if (dark) 0xB3FFFFFF.toInt() else 0x991E2A28.toInt()
        val accent = 0xFF34C759.toInt()
        val target = CtTasbeeh.target; val count = CtTasbeeh.count
        val justDone = now - Prefs.long("tsb.w.done") < 1500 && count == 0
        val small = minOf(wDp, hDp) < 100f
        val cx = w / 2f
        val ringR = minOf(w, h) * (if (small) 0.36f else 0.27f)
        val cy = if (small) h / 2f else h * 0.42f
        WArt.ring(c, cx, cy, ringR, ringR * 0.13f, if (justDone) 1f else count.toFloat() / target, accent, WArt.withAlpha(ink, 0.15f))
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        p.textSize = ringR * (if (justDone) 0.55f else 0.62f)
        val num = if (justDone) "✓" else Lang.num(count)
        c.drawText(num, cx, cy - (p.descent() + p.ascent()) / 2f, p)
        p.textSize = ringR * 0.2f; p.color = dim; p.typeface = Typeface.DEFAULT
        c.drawText("/ " + Lang.num(target), cx, cy + ringR * 0.52f, p)
        if (!small) {
            val dhikr = CtTasbeeh.adhkar[CtTasbeeh.selected]
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = minOf(17f * d, h * 0.11f); typeface = runCatching { androidx.core.content.res.ResourcesCompat.getFont(App.ctx, R.font.amiri) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
            val lay = StaticLayout.Builder.obtain(dhikr, 0, dhikr.length, tp, (w * 0.9f).toInt()).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(1).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
            c.save(); c.translate(w * 0.05f, cy + ringR + 6f * d); lay.draw(c); c.restore()
            p.textSize = minOf(11f * d, h * 0.075f); p.color = dim
            c.drawText(L("اضغط للتسبيح") + " · " + L("الدورات {0}", Lang.num(CtTasbeeh.rounds)), cx, h - 10f * d, p)
        }
        // the «open» corner
        val oc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WArt.withAlpha(ink, 0.14f) }
        val s = 26f * d; val x0 = if (cornerLeft) 8f * d else w - 8f * d - s
        c.drawRoundRect(RectF(x0, 8f * d, x0 + s, 8f * d + s), s / 2, s / 2, oc)
        val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = 2f * d; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val mx = x0 + s / 2; val my = 8f * d + s / 2; val a = s * 0.18f
        c.drawLine(mx - a, my + a, mx + a, my - a, ap); c.drawLine(mx + a, my - a, mx - a * 0.1f, my - a, ap); c.drawLine(mx + a, my - a, mx + a, my + a * 0.1f, ap)
        return b
    }
}

class TsbIncAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        App.init(context)
        TsbWidget.inc(context)
        runCatching { WTasbeehW().update(context, glanceId) }
        runCatching { WTasbeehW().updateAll(context) }
    }
}

class WTasbeehW : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        App.init(context)
        provideContent {
            val ctx = LocalContext.current
            val sz = LocalSize.current
            val w = sz.width.value.coerceAtLeast(40f); val h = sz.height.value.coerceAtLeast(40f)
            val dark = runCatching { WKinds.isDark(ctx) }.getOrDefault(true)
            val sysRtl = ctx.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
            val bm = TsbWidget.draw(w, h, WArt.density(ctx), dark, cornerLeft = !sysRtl)
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("route", "tasbeeh").putExtra("widget", "TafaulTasbeeh")
            Box(GlanceModifier.fillMaxSize()) {
                Image(ImageProvider(bm), contentDescription = L("تسبيح"), contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxSize().clickable(if (TsbWidget.on) actionRunCallback<TsbIncAction>() else actionStartActivity(open)))
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                    Box(GlanceModifier.size(44.dp).clickable(actionStartActivity(open))) {}
                }
            }
        }
    }
}

class WTasbeehReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WTasbeehW() }
