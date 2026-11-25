package com.alsalmi.tafaul

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetGlanceTest {
    @Test fun chronometerInflates() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        App.init(ctx)
        val rv = WGlance.chronoViews(ctx, WChrono(40f, 18f, System.currentTimeMillis() + 3_600_000L, 13f, 0xD9FFFFFF.toInt(), WAlign.START, 14f))
        val v = rv.apply(ctx, android.widget.FrameLayout(ctx))
        assertTrue(v is android.widget.Chronometer)
        assertTrue((v as android.widget.Chronometer).isCountDown)
        assertEquals(15, WGlance.all.size)      // v4.9.9: + «اسم اليوم»
        assertEquals(15, WKind.entries.size)
        // every receiver in the manifest block exists as a class with a widget
        for (c in listOf("PhraseWidgetReceiver", "PrayerWidgetReceiver", "QuitWidgetReceiver", "CommitWidgetReceiver", "WAdhkarReceiver", "WPoetryReceiver",
            "WComboReceiver", "WHijriReceiver", "WOccasionReceiver", "WCustomReceiver", "WMoonReceiver", "WDhikrDayReceiver", "WShortDhikrReceiver", "WNextPrevReceiver", "WAsmaDayReceiver")) {
            val r = Class.forName("com.alsalmi.tafaul.$c").getDeclaredConstructor().newInstance() as androidx.glance.appwidget.GlanceAppWidgetReceiver
            assertTrue(r.glanceAppWidget is TWidget)
        }
        // installed providers registered from the manifest
        val m = android.appwidget.AppWidgetManager.getInstance(ctx)
        val n = m.getInstalledProvidersForPackage(ctx.packageName, null).size
        println("providers=$n")
    }
}
