package com.alsalmi.tafaul

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/*
 * W5 · Widgets — Glance layer. Each kind is one GlanceAppWidget drawing the bitmap from [WKinds] at the exact
 * placed size, plus a live Chronometer for prayer countdowns (bitmaps can't tick; iOS uses Text(.timer)).
 */

abstract class TWidget(private val kind: WKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        App.init(context)
        provideContent {
            val ctx = LocalContext.current
            val sz = LocalSize.current
            val w = sz.width.value.coerceAtLeast(40f); val h = sz.height.value.coerceAtLeast(40f)
            val wid = if (kind == WKind.nextPrev) runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(ctx).getAppWidgetId(id) }.getOrDefault(0) else 0
            val out = WKinds.draw(kind, w, h, WArt.density(ctx), wid = wid)
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("route", out.route).apply { out.routeArg?.let { putExtra("arg", it) } }
                .putExtra("widget", kind.id)
            Box(GlanceModifier.fillMaxSize()) {
                Image(ImageProvider(out.bitmap), contentDescription = kind.title, contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(open)))
                out.chrono?.let { c ->
                    Column(GlanceModifier.fillMaxSize()) {
                        Spacer(GlanceModifier.height(c.top.dp))
                        AndroidRemoteViews(if (c.bold) WGlance.chronoViews(ctx, c, R.layout.widgets_chrono_b, R.id.widgets_chrono_b) else WGlance.chronoViews(ctx, c), GlanceModifier.fillMaxWidth().height(c.height.dp))
                    }
                }
                out.chrono3?.let { c ->          // v4.7: iqama countdown on «القادم والماضي»
                    Column(GlanceModifier.fillMaxSize()) {
                        Spacer(GlanceModifier.height(c.top.dp))
                        AndroidRemoteViews(WGlance.chronoViews(ctx, c, R.layout.widgets_chrono3_b, R.id.widgets_chrono3_b), GlanceModifier.fillMaxWidth().height(c.height.dp))
                    }
                }
                out.chrono2?.let { c ->          // v4.5: time since the previous prayer (counts up)
                    Column(GlanceModifier.fillMaxSize()) {
                        Spacer(GlanceModifier.height(c.top.dp))
                        AndroidRemoteViews(if (c.bold) WGlance.chronoViews(ctx, c, R.layout.widgets_chrono2_b, R.id.widgets_chrono2_b) else WGlance.chronoViews(ctx, c, R.layout.widgets_chrono2, R.id.widgets_chrono2), GlanceModifier.fillMaxWidth().height(c.height.dp))
                    }
                }
            }
        }
    }
}

class WMixed : TWidget(WKind.mixed)
class WAdhkar : TWidget(WKind.adhkar)
class WPoetry : TWidget(WKind.poetry)
class WPrayer : TWidget(WKind.prayer)
class WCombo : TWidget(WKind.combo)
class WHijriW : TWidget(WKind.hijri)
class WOccasion : TWidget(WKind.occasion)
class WCustom : TWidget(WKind.custom)
class WMoonW : TWidget(WKind.moon)
class WQuit : TWidget(WKind.quit)
class WDhikrDay : TWidget(WKind.dhikrDay)
class WShortDhikr : TWidget(WKind.shortDhikr)
class WCommit : TWidget(WKind.commit)
class WNextPrev : TWidget(WKind.nextPrev)          // v4.7 «القادم والماضي»
class WAsmaDay : TWidget(WKind.asmaDay)            // v4.9.9 «اسم اليوم»

// Receivers. The four v3.0 class names are kept so widgets already placed by v3.0 users keep working after the update.
class PhraseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WMixed() }
class PrayerWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WPrayer() }
class QuitWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WQuit() }
class CommitWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WCommit() }
class WAdhkarReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WAdhkar() }
class WPoetryReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WPoetry() }
class WComboReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WCombo() }
class WHijriReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WHijriW() }
class WOccasionReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WOccasion() }
class WCustomReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WCustom() }
class WMoonReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WMoonW() }
class WDhikrDayReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WDhikrDay() }
class WShortDhikrReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WShortDhikr() }
class WNextPrevReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WNextPrev() }
class WAsmaDayReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WAsmaDay() }

object WGlance {
    val all: List<GlanceAppWidget> get() = listOf(WMixed(), WAdhkar(), WPoetry(), WPrayer(), WCombo(), WHijriW(), WOccasion(), WCustom(), WMoonW(), WQuit(), WDhikrDay(), WShortDhikr(), WCommit(), WNextPrev(), WAsmaDay())

    fun chronoViews(ctx: Context, c: WChrono, layout: Int = R.layout.widgets_chrono, id: Int = R.id.widgets_chrono): RemoteViews {
        val rv = RemoteViews(ctx.packageName, layout)
        val base = SystemClock.elapsedRealtime() + (c.target - System.currentTimeMillis())
        rv.setChronometer(id, base, if (c.prefix == "") "%s" else (c.prefix ?: L("بعد")) + " %s", true)
        if (android.os.Build.VERSION.SDK_INT >= 24) rv.setChronometerCountDown(id, !c.countUp)
        rv.setTextColor(id, c.color)
        rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, c.sizeDp)
        val rtl = Lang.rtl
        val g = when (c.align) {
            WAlign.CENTER -> Gravity.CENTER_HORIZONTAL
            WAlign.RIGHT -> Gravity.RIGHT
            WAlign.LEFT -> Gravity.LEFT
            WAlign.START -> if (rtl) Gravity.RIGHT else Gravity.LEFT
            WAlign.END -> if (rtl) Gravity.LEFT else Gravity.RIGHT
        } or Gravity.CENTER_VERTICAL
        rv.setInt(id, "setGravity", g)
        val px = (c.pad * ctx.resources.displayMetrics.density).toInt()
        val pe = if (c.padEnd >= 0f) (c.padEnd * ctx.resources.displayMetrics.density).toInt() else px      // v4.7: two-column widgets
        if (rtl) rv.setViewPadding(id, pe, 0, px, 0) else rv.setViewPadding(id, px, 0, pe, 0)
        return rv
    }

    /** Redraw every placed widget now (suspend). */
    suspend fun updateAll(ctx: Context) { for (w in all) runCatching { w.updateAll(ctx) } }

    /** Schedule: periodic 15-min redraw (phrase rotation, countdowns, day changes) + one redraw right after the next prayer. */
    fun ensure(ctx: Context) {
        runCatching {
            val wm = WorkManager.getInstance(ctx)
            wm.cancelUniqueWork("tafaul-widgets")          // v3.0's worker (class no longer exists)
            wm.enqueueUniquePeriodicWork("tafaul-w42", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WidgetsWork>(WRotation.STEP_MIN.toLong(), TimeUnit.MINUTES).build())
            scheduleNextPrayer(ctx)
        }
    }

    fun scheduleNextPrayer(ctx: Context) {
        runCatching {
            val now = System.currentTimeMillis()
            val n = WSrc.next(now) ?: return
            var end = WSrc.phase(now)?.end?.takeIf { it > now }?.let { minOf(it, n.time) } ?: n.time      // v4.5: also redraw at the iqama time
            WKinds.npHotAt(now)?.let { if (it < end && npPlaced(ctx)) end = it }                                  // v4.7: alert colour 10 min before
            val delay = (end - now + 2_000L).coerceAtLeast(5_000L)
            WorkManager.getInstance(ctx).enqueueUniqueWork("tafaul-w42-prayer", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetsWork>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build())
        }
    }

    /** v4.7: is a «القادم والماضي» widget placed? */
    fun npPlaced(ctx: Context): Boolean = npIds(ctx).isNotEmpty()
    fun npIds(ctx: Context): IntArray = runCatching {
        android.appwidget.AppWidgetManager.getInstance(ctx).getAppWidgetIds(android.content.ComponentName(ctx, WNextPrevReceiver::class.java))
    }.getOrDefault(IntArray(0))

    /** v4.7: a «القادم والماضي» widget with seconds off shows h:mm drawn in the bitmap → redraw it at each minute. */
    fun scheduleMinute(ctx: Context) {
        runCatching {
            val need = npIds(ctx).any { !WKinds.NPOpt.of(it).seconds }
            val wm = WorkManager.getInstance(ctx)
            if (!need) { wm.cancelUniqueWork("tafaul-np-min"); return }
            val now = System.currentTimeMillis()
            val delay = (60_000L - now % 60_000L) + 500L
            wm.enqueueUniqueWork("tafaul-np-min", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<NPMinuteWork>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build())
        }
    }

    /** Redraw soon (debounced through a unique one-time work). */
    fun refreshNow(ctx: Context, delayMs: Long = 0L) {
        runCatching {
            WorkManager.getInstance(ctx).enqueueUniqueWork("tafaul-w42-now", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetsWork>().setInitialDelay(delayMs, TimeUnit.MILLISECONDS).build())
        }
    }

    /** Is any widget of ours placed? */
    fun anyPlaced(ctx: Context): Boolean = runCatching {
        val m = android.appwidget.AppWidgetManager.getInstance(ctx)
        m.getInstalledProvidersForPackage(ctx.packageName, null).any { m.getAppWidgetIds(it.provider).isNotEmpty() }
    }.getOrDefault(true)

    /** Ask the launcher to pin a widget (Android 8+ launchers that support it). */
    fun pin(ctx: Context, receiver: Class<*>): Boolean = runCatching {
        val m = android.appwidget.AppWidgetManager.getInstance(ctx)
        if (!m.isRequestPinAppWidgetSupported) return false
        m.requestPinAppWidget(android.content.ComponentName(ctx, receiver), null, null)
    }.getOrDefault(false)
}

class WidgetsWork(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        App.init(applicationContext)
        WGlance.updateAll(applicationContext)
        WGlance.scheduleNextPrayer(applicationContext)
        WGlance.scheduleMinute(applicationContext)
        return Result.success()
    }
}

/** v4.7: minute redraw of «القادم والماضي» widgets whose seconds are off. */
class NPMinuteWork(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        App.init(applicationContext)
        runCatching { WNextPrev().updateAll(applicationContext) }
        WGlance.scheduleMinute(applicationContext)
        return Result.success()
    }
}
