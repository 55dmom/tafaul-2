package com.alsalmi.tafaul

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** v4.9.6-adhan2 (vc58): a manual clock change (back or forward), the catch-up rule, the plain path, silent/test, the «الأذان القادم» line. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class Adhan58Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val log = StringBuilder()
    private val tz = "Asia/Riyadh"
    private val f = SimpleDateFormat("EEE yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone(tz) }
    private fun at(s: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(tz) }.parse(s)!!.time
    private fun out() { File(Shots.dir, "adhan58_log.txt").appendText(log.toString()); log.clear() }
    private val taif = PLoc("الطائف", 21.2703, 40.4158, "Asia/Riyadh")
    private val am get() = ctx.getSystemService(AlarmManager::class.java)
    private val sam get() = shadowOf(am)
    private val app get() = shadowOf(ctx as android.app.Application)

    @After fun restoreClock() { Adhan.clock = { System.currentTimeMillis() }; Adhan.ignoreSilent = false }

    private fun reset() {
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)
        Prefs.setStr("lang", "ar"); PStore.location = taif; PStore.method = PMethod.ummAlQura; PStore.madhab = PMadhab.shafi
        Prefs.setStr("adhan.last", ""); Prefs.setStr("adhan.log", ""); Adhan.on = true; Adhan.ignoreSilent = false
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ctx.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_NORMAL
        while (app.nextStartedService != null) {}
    }
    private fun armed() = sam.scheduledAlarms.map { a -> val i = shadowOf(a.operation).savedIntent; Triple(a.triggerAtTime, i.getStringExtra("p"), i.getLongExtra("t", 0)) }.sortedBy { it.first }
    private fun dump(label: String) { log.append("$label  clock=${f.format(Adhan.clock())}\n"); armed().forEach { log.append("    armed ${f.format(it.first)}  ${it.second} (t=${f.format(it.third)})\n") }
        log.append("    «الأذان القادم» = ${Adhan.next?.let { Adhan.nextText(it) }}\n"); out() }
    /** Android delivers the earliest alarm when the clock reaches it. */
    private fun deliverFirst(): Pair<String?, Boolean> {
        val a = sam.scheduledAlarms.minByOrNull { it.triggerAtTime }!!
        val i = shadowOf(a.operation).savedIntent
        val p = i.getStringExtra("p"); val copy = Intent(i)
        Adhan.clock = { a.triggerAtTime }
        AdhanReceiver().onReceive(ctx, copy)
        val s = app.nextStartedService
        return p to (s != null && s.action == AdhanService.ACTION_PLAY && s.getStringExtra("p") == p)
    }

    @Test fun clockJumps() {
        reset()
        val d31 = PCalc.times(at("2026-10-31 12:00"), taif, PMethod.ummAlQura, PMadhab.shafi)!!
        val d1 = PCalc.times(at("2026-11-01 12:00"), taif, PMethod.ummAlQura, PMadhab.shafi)!!
        log.append("Taif / Umm al-Qura  31 Oct: ${PSalah.five.joinToString { it.name + " " + f.format(d31.time(it)).takeLast(8) }}\n")
        log.append("Taif Fajr 31 Oct exact ms = ${d31.fajr} (${d31.fajr % 60_000L} ms past the minute)\n")
        log.append("Taif / Umm al-Qura   1 Nov: ${PSalah.five.joinToString { it.name + " " + f.format(d1.time(it)).takeLast(8) }}\n")

        // A) the real moment: Sat 31 Oct 23:25 → the armed adhan is Fajr of Sun 1 Nov
        Adhan.clock = { at("2026-10-31 23:25") }; Adhan.plan(ctx); dump("A) real clock")
        assertEquals(d1.fajr, am.nextAlarmClock!!.triggerTime)
        assertTrue(Adhan.nextText(Adhan.next!!).contains("غداً"))

        // B) he sets only the TIME to 05:03 (date stays 31 Oct). Before the receiver runs, the armed alarm is still 1 Nov → nothing on 31 Oct (vc57 symptom when the
        //    manifest receiver is blocked by the phone's launch manager and the app is not opened).
        Adhan.clock = { at("2026-10-31 05:03") }
        assertEquals(d1.fajr, armed().first().first)
        //    B1) the manifest TIME_SET receiver re-targets the nearest prayer after the NEW clock
        AdhanReceiver().onReceive(ctx, Intent(Intent.ACTION_TIME_CHANGED)); dump("B1) clock moved back to 31 Oct 05:03, TIME_SET")
        val firstB = armed().first()
        assertEquals("fajr", firstB.second); assertEquals(d31.fajr, firstB.third)
        val (pB, playedB) = deliverFirst(); log.append("    → delivered ${pB}: played=$playedB\n")
        assertEquals("fajr", pB); assertTrue(playedB)
        assertFalse("same adhan never twice", Adhan.fired(ctx, "fajr", d31.fajr, d31.fajr + 30_000))

        //    B2) the same jump when only the in-process minute tick hears it (manifest receiver blocked)
        reset(); Adhan.clock = { at("2026-10-31 23:25") }; Adhan.plan(ctx)
        Adhan.watching = false; Adhan.watchClock(ctx)
        Adhan.clock = { at("2026-10-31 05:03") }
        ctx.sendBroadcast(Intent(Intent.ACTION_TIME_TICK)); ShadowLooper.idleMainLooper(); dump("B2) same jump, heard by the minute tick")
        assertEquals(d31.fajr, armed().first().third)
        //    B3) … or when he simply opens the app (onResume)
        reset(); Adhan.clock = { at("2026-10-31 23:25") }; Adhan.plan(ctx)
        Adhan.clock = { at("2026-10-31 05:03") }; AppHooks.foreground(ctx); dump("B3) same jump, app opened")
        assertEquals(d31.fajr, armed().first().third)

        // C) clock jumped 2 minutes PAST a prayer (Dhuhr 1 Nov) → a catch-up alarm 1 s later, the adhan plays once
        reset(); Adhan.clock = { at("2026-10-31 23:25") }; Adhan.plan(ctx)
        Adhan.clock = { d1.dhuhr + 2 * 60_000L }
        AdhanReceiver().onReceive(ctx, Intent(Intent.ACTION_TIME_CHANGED)); dump("C) clock moved to Dhuhr + 2 min")
        val c0 = armed().first(); assertEquals("dhuhr", c0.second); assertEquals(d1.dhuhr, c0.third); assertEquals(Adhan.clock() + 1_000L, c0.first)
        val (pC, playedC) = deliverFirst(); log.append("    → delivered $pC: played=$playedC\n")
        assertTrue(playedC); assertTrue(armed().none { it.third == d1.dhuhr })
        assertFalse(Adhan.fired(ctx, "dhuhr", d1.dhuhr, Adhan.clock()))     // a second delivery (old alarm) → no double adhan

        // D) clock jumped 30 minutes past → no catch-up; a late alarm stays quiet and says why in «آخر أذان»
        reset(); Adhan.clock = { d1.asr + 30 * 60_000L }; Adhan.plan(ctx); dump("D) clock moved to Asr + 30 min")
        assertTrue(armed().none { it.third == d1.asr })
        assertFalse(Adhan.fired(ctx, "asr", d1.asr, Adhan.clock()))
        assertEquals("late", Adhan.events.first().code); log.append("    «آخر أذان» = ${Adhan.eventText(Adhan.events.first().code)}\n")

        // E) the plain path: clock 2 min before Maghrib → armed for Maghrib → plays at Maghrib
        reset(); Adhan.clock = { d1.maghrib - 2 * 60_000L }; Adhan.plan(ctx); dump("E) clock = Maghrib − 2 min")
        assertEquals(d1.maghrib, am.nextAlarmClock!!.triggerTime)
        val (pE, playedE) = deliverFirst(); log.append("    → delivered $pE at ${f.format(Adhan.clock())}: played=$playedE\n")
        assertEquals("maghrib", pE); assertTrue(playedE)
        assertEquals(d1.isha, am.nextAlarmClock!!.triggerTime)   // re-armed for the next one
        out()
    }

    @Test fun silentAndTest() {
        reset()
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(180_000, 0) }
        val audio = ctx.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        fun svc(test: Boolean) = Robolectric.buildService(AdhanService::class.java, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", "isha").putExtra("test", test).putExtra("t", 1L)).create().also { it.startCommand(0, 1) }
        // vibrate + real adhan → quiet notification, logged as "silent"
        svc(false); assertNull(AdhanService.playing); assertEquals("silent", Adhan.events.first().code)
        log.append("vibrate, real adhan → ${Adhan.eventText(Adhan.events.first().code)}\n")
        // vibrate + «تجربة الأذان الآن» → it SOUNDS (vc57 stayed silent here)
        val c = svc(true); assertEquals("isha", AdhanService.playing); assertEquals("test", Adhan.events.first().code)
        log.append("vibrate, test button → playing=${AdhanService.playing}\n")
        c.withIntent(Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)).startCommand(0, 2)
        // normal ringer → plays and logs "played"
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val c2 = svc(false); assertEquals("isha", AdhanService.playing); assertEquals("played", Adhan.events.first().code)
        c2.withIntent(Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)).startCommand(0, 2)
        out()
    }

    @Test fun strings() {
        reset()
        val keys = listOf("غداً", "حسب مدينة {0}", "آخر أذان", "اشتغل الأذان", "تجربة", "بدون صوت: الجوال على الصامت أو الهزاز", "بدون صوت: «عدم الإزعاج» مفعّل",
            "بدون صوت: كنت في مكالمة", "وصل التنبيه متأخراً فلم يُشغَّل", "منع الجوال تشغيل الأذان", ADHAN_BLOCKED_TEXT, ADHAN_HUAWEI_TITLE, ADHAN_HUAWEI_STEPS, ADHAN_SILENT_WARN,
            ADHAN_DND_WARN, "صوت المنبّه في جوالك على الصفر، ارفعه ليُسمع الأذان", "جاهز ليؤذن في وقته", "الإشعارات والمنبّهات والصوت كلها مسموحة")
        for (lang in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh-Hans")) {
            Prefs.setStr("lang", lang)
            for (k in keys) { val v = L(k); assertTrue("$lang: $k", v != k && v.none { it in '\u0621'..'\u064A' } || lang == "ur"); if (lang == "ur") assertTrue("ur: $k", Lang.table("ur").containsKey(k)) }
            log.append("$lang: ${L(ADHAN_HUAWEI_TITLE)}\n")
        }
        Prefs.setStr("lang", "ar")
        out()
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        reset()
        fun go(route: String) { Nav.tab.value = "settings"; Nav.stack("settings").clear(); Nav.stack("settings").add(Route(route)) }
        Adhan.clock = { System.currentTimeMillis() }
        Adhan.plan(ctx)
        // a played event so «آخر أذان» shows
        Adhan.log(PSalah.isha, System.currentTimeMillis() - 3_600_000L, "played")
        ctx.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, 5, 0)
        shadowOf(ctx.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(ctx.packageName, true)
        go("adhan"); Shots.shot(rule, "a58_adhan_ar_ready", false, AppLang.ar) { MainTabs() }
        // Huawei phone on vibrate
        ReflectionHelpers.setStaticField(Build::class.java, "MANUFACTURER", "HUAWEI")
        ctx.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_VIBRATE
        Adhan.log(PSalah.isha, System.currentTimeMillis() - 60_000L, "silent")
        go("adhan"); Shots.shot(rule, "a58_adhan_ar_huawei_silent", false, AppLang.ar) { MainTabs() }
        go("adhan"); Shots.shot(rule, "a58_adhan_en_huawei_silent", true, AppLang.en) { MainTabs() }
        ReflectionHelpers.setStaticField(Build::class.java, "MANUFACTURER", "robolectric")
        ctx.getSystemService(AudioManager::class.java).ringerMode = AudioManager.RINGER_MODE_NORMAL
    }
}
