package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

/** v4.7 «القادم والماضي»: data (next / previous / iqama / alert), options, the bold Chronometers, and screenshots of every size × theme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class NextPrev47Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val tz = TimeZone.getTimeZone("Asia/Riyadh")
    private fun at(day: Int, h: Int, m: Int, s: Int = 0): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, day, h, m, s) }.timeInMillis

    private fun sample() {
        TimeZone.setDefault(tz)
        WSrc.prayerOverride = { t ->
            val d = Calendar.getInstance(tz).apply { timeInMillis = t }.get(Calendar.DAY_OF_MONTH)
            listOf("fajr" to (5 to 1), "sunrise" to (6 to 17), "dhuhr" to (11 to 56), "asr" to (15 to 14), "maghrib" to (17 to 36), "isha" to (19 to 17)).map { (k, hm) ->
                val ar = when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" }
                PrayerTime(k, if (Lang.isArabic) ar else when (k) { "maghrib" -> "Maghrib"; "isha" -> "Isha"; "fajr" -> "Fajr"; "dhuhr" -> "Dhuhr"; "asr" -> "Asr"; else -> "Sunrise" }, at(d, hm.first, hm.second))
            }
        }
        WSrc.placeOverride = "الطائف"
    }
    private val sizes = listOf("small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))
    private fun draw(sz: Pair<Float, Float>, now: Long, o: WKinds.NPOpt) =
        WKinds.nextPrev(sz.first, sz.second, 2f, WSize.of(sz.first, sz.second), now, true, optIn = o, preview = true).bitmap

    @Test fun nextPrev() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        App.init(ctx)
        Prefs.setStr("lang", "ar")
        sample()
        // like his reference: Isha + 2:16:32 → Fajr in 7:27:28
        val now = at(24, 21, 33, 32)
        assertEquals("fajr", WSrc.next(now)!!.key)
        assertEquals("isha", PrayerCounter.previous(now) { WSrc.day(it) }!!.key)
        assertEquals("٧:٢٧:٢٨", PrayerCounter.hoursMinutesSeconds(at(25, 5, 1) - now))
        // options round-trip + defaults
        assertEquals(WKinds.NPOpt(), WKinds.NPOpt.decode(null))
        assertEquals(WKinds.NPOpt("night", false, true, false), WKinds.NPOpt.decode(WKinds.NPOpt("night", false, true, false).encode()))
        assertEquals("sunset", WKinds.NPOpt.decode("bogus|1|1|1").theme)
        WKinds.NPOpt.save(7, WKinds.NPOpt("mint", true, false, true)); assertEquals("mint", WKinds.NPOpt.of(7).theme)
        // every size × theme (Arabic)
        for (id in WKinds.NP_IDS) for ((sn, wh) in sizes) Shots.save("v47_np_${sn}_${id}_ar", draw(wh, now, WKinds.NPOpt(id)))
        Shots.save("v47_np_strip_sunset_ar", draw(300f to 72f, now, WKinds.NPOpt()))
        Shots.save("v47_np_tiny_sunset_ar", draw(70f to 70f, now, WKinds.NPOpt()))
        // options: no previous row (bar instead), no seconds (h:mm)
        Shots.save("v47_np_small_noprev_ar", draw(155f to 155f, now, WKinds.NPOpt("dawn", true, false, true)))
        Shots.save("v47_np_medium_noprev_ar", draw(330f to 155f, now, WKinds.NPOpt("dawn", true, false, true)))
        Shots.save("v47_np_small_nosec_ar", draw(155f to 155f, now, WKinds.NPOpt("desert", false, true, true)))
        // iqama phase: 7 min after the Asr adhan → middle = Maghrib, bottom = since Asr, «إقامة العصر بعد»
        val iqNow = at(24, 15, 21, 0)
        assertEquals("maghrib", WSrc.next(iqNow)!!.key)
        assertEquals("asr", PrayerCounter.previous(iqNow) { WSrc.day(it) }!!.key)
        assertTrue(WSrc.phase(iqNow) is PrayerPhase.Iqama)
        for ((sn, wh) in sizes) Shots.save("v47_np_${sn}_iqama_ar", draw(wh, iqNow, WKinds.NPOpt("sunset")))
        // last 10 minutes before Maghrib → alert colour
        Shots.save("v47_np_small_hot_ar", draw(155f to 155f, at(24, 17, 29, 10), WKinds.NPOpt("night")))
        assertEquals(at(24, 17, 26), WKinds.npHotAt(at(24, 17, 0)))
        assertNull(WKinds.npHotAt(at(24, 17, 30)))
        // roll at the adhan: one second after Fajr the next is Dhuhr and the previous is Fajr
        val afterFajr = at(25, 5, 1, 1)
        assertEquals("dhuhr", WSrc.next(afterFajr)!!.key)
        assertEquals("fajr", PrayerCounter.previous(afterFajr) { WSrc.day(it) }!!.key)
        // live overlays: bold Chronometers, time alone; iqama = third timer; seconds off = no Chronometer
        WKinds.staticCountdown = false
        val live = WKinds.nextPrev(155f, 155f, 2f, WSize.small, now, true, optIn = WKinds.NPOpt())
        val c1 = live.chrono!!; val c2 = live.chrono2!!
        assertTrue(c1.bold && !c1.countUp && c1.prefix == "" && c1.target == at(25, 5, 1))
        assertTrue(c2.bold && c2.countUp && c2.prefix == "" && c2.target == at(24, 19, 17))
        val v1 = WGlance.chronoViews(ctx, c1, R.layout.widgets_chrono_b, R.id.widgets_chrono_b).apply(ctx, android.widget.FrameLayout(ctx)) as android.widget.Chronometer
        assertTrue(v1.isCountDown); assertEquals("%s", v1.format)
        val v2 = WGlance.chronoViews(ctx, c2, R.layout.widgets_chrono2_b, R.id.widgets_chrono2_b).apply(ctx, android.widget.FrameLayout(ctx)) as android.widget.Chronometer
        assertTrue(!v2.isCountDown)
        val iqLive = WKinds.nextPrev(155f, 155f, 2f, WSize.small, iqNow, true, optIn = WKinds.NPOpt())
        assertNotNull(iqLive.chrono3); assertEquals(at(24, 15, 34), iqLive.chrono3!!.target)
        assertNull(WKinds.nextPrev(155f, 155f, 2f, WSize.small, iqNow, true, optIn = WKinds.NPOpt(iqama = false)).chrono3)
        assertNull(WKinds.nextPrev(155f, 155f, 2f, WSize.small, now, true, optIn = WKinds.NPOpt(seconds = false)).chrono)
        val med = WKinds.nextPrev(330f, 155f, 2f, WSize.medium, now, true, optIn = WKinds.NPOpt())
        assertTrue(med.chrono!!.pad > 100f && med.chrono2!!.padEnd > 100f)
        WKinds.staticCountdown = true
        // English (mirrored)
        Prefs.setStr("lang", "en")
        WSrc.placeOverride = "Taif"
        Shots.save("v47_np_small_sunset_en", draw(155f to 155f, now, WKinds.NPOpt()))
        Shots.save("v47_np_medium_dawn_en", draw(330f to 155f, now, WKinds.NPOpt("dawn")))
        assertEquals("Next & Previous", WKind.nextPrev.title)
        Prefs.setStr("lang", "ar")
        assertEquals("القادم والماضي", WKind.nextPrev.title)
        WSrc.placeOverride = "الطائف"
        // the configure screen
        rule.setContent { NPConfigScreen(WKinds.NPOpt("sunset")) {} }
        rule.waitForIdle()
        WSrc.prayerOverride = null; WSrc.placeOverride = null
    }
}
