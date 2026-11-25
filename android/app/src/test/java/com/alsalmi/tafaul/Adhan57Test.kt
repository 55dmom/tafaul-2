package com.alsalmi.tafaul

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** v4.9.6-adhan (vc57): adhan scheduling, the playing service, settings screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class Adhan57Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val log = StringBuilder()
    private fun fmt(tz: String) = SimpleDateFormat("EEE yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(tz) }
    private fun at(s: String, tz: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(tz) }.parse(s)!!.time
    private fun out() { File(Shots.dir, "adhan57_log.txt").appendText(log.toString()); log.clear() }

    @Test fun schedule() {
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)  // fresh Application per test
        val riyadh = PLoc.riyadh
        val sanaa = PLoc("صنعاء", 15.3694, 44.1910, "Asia/Aden")
        // Riyadh, Umm al-Qura, from midnight Sun 1 Nov 2026
        val n1 = at("2026-11-01 00:00", "Asia/Riyadh")
        val r = Adhan.upcoming(n1, 5, riyadh, PMethod.ummAlQura, PMadhab.shafi)
        log.append("Riyadh / Umm al-Qura, now = ${fmt("Asia/Riyadh").format(n1)}\n"); r.forEach { log.append("  ${it.first.name.padEnd(8)} ${fmt("Asia/Riyadh").format(it.second)}\n") }
        assertEquals(PSalah.five, r.map { it.first })
        val t = PCalc.times(n1 + 12 * 3_600_000L, riyadh, PMethod.ummAlQura, PMadhab.shafi)!!
        PSalah.five.forEachIndexed { i, p -> assertEquals(t.time(p), r[i].second) }
        assertEquals(90 * 60_000L, r[4].second - r[3].second)     // Umm al-Qura: Isha = Maghrib + 90 min
        // independent check: api.aladhan.com method 4 (Umm al-Qura) for Riyadh on 1 Nov 2026 = 04:41 / 11:37 / 14:50 / 17:13 / 18:43 — within 3 minutes
        val want = listOf("04:41", "11:37", "14:50", "17:13", "18:43")
        r.forEachIndexed { i, (_, x) -> val w = at("2026-11-01 " + want[i], "Asia/Riyadh"); assertTrue("${r[i].first} ${fmt("Asia/Riyadh").format(x)}", kotlin.math.abs(x - w) <= 3 * 60_000L) }
        // Sanaa, from 13:00 → Asr, Maghrib, Isha today, then Fajr + Dhuhr tomorrow
        val n2 = at("2026-11-01 13:00", "Asia/Aden")
        val s = Adhan.upcoming(n2, 5, sanaa, PMethod.ummAlQura, PMadhab.shafi)
        log.append("Sanaa / Umm al-Qura, now = ${fmt("Asia/Aden").format(n2)}\n"); s.forEach { log.append("  ${it.first.name.padEnd(8)} ${fmt("Asia/Aden").format(it.second)}\n") }
        assertEquals(listOf(PSalah.asr, PSalah.maghrib, PSalah.isha, PSalah.fajr, PSalah.dhuhr), s.map { it.first })
        assertTrue(s.zipWithNext().all { it.first.second < it.second.second })
        assertTrue(s.all { it.second > n2 })
        // independent check: api.aladhan.com method 4 for Sanaa = 1 Nov 15:07 / 17:34 / 19:04, 2 Nov 04:45 / 11:47 — within 3 minutes
        val want2 = listOf("2026-11-01 15:07", "2026-11-01 17:34", "2026-11-01 19:04", "2026-11-02 04:45", "2026-11-02 11:47")
        s.forEachIndexed { i, (_, x) -> val w = at(want2[i], "Asia/Aden"); assertTrue("${s[i].first} ${fmt("Asia/Aden").format(x)}", kotlin.math.abs(x - w) <= 3 * 60_000L) }
        // Sanaa with the Muslim World League method too
        val s2 = Adhan.upcoming(n2, 5, sanaa, PMethod.muslimWorldLeague, PMadhab.shafi)
        log.append("Sanaa / MWL, now = ${fmt("Asia/Aden").format(n2)}\n"); s2.forEach { log.append("  ${it.first.name.padEnd(8)} ${fmt("Asia/Aden").format(it.second)}\n") }
        assertEquals(s.map { it.first }, s2.map { it.first })
        // a prayer switched off is skipped; sunrise never appears
        val noAsr = Adhan.upcoming(n2, 5, sanaa, PMethod.ummAlQura, PMadhab.shafi) { it != PSalah.asr }
        assertEquals(listOf(PSalah.maghrib, PSalah.isha, PSalah.fajr, PSalah.dhuhr, PSalah.maghrib), noAsr.map { it.first })
        assertTrue(Adhan.upcoming(n1, 40, riyadh, PMethod.ummAlQura, PMadhab.shafi).none { it.first == PSalah.sunrise })
        assertEquals(40, Adhan.upcoming(n1, 40, riyadh, PMethod.ummAlQura, PMadhab.shafi).size)
        out()
    }

    @Test fun planAndFire() {
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)  // fresh Application per test
        PStore.location = PLoc.riyadh; PStore.method = PMethod.ummAlQura
        assertTrue(Adhan.on)                                  // on by default in this build
        assertEquals(AdhanVoice.makkah, Adhan.voice)          // default muezzin = Makkah
        val am = ctx.getSystemService(AlarmManager::class.java)
        val sam = shadowOf(am)
        // without the exact-alarm permission: still armed (inexact), no alarm clock
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Adhan.plan(ctx); assertEquals(2, sam.scheduledAlarms.size); assertEquals(null, am.nextAlarmClock)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Adhan.plan(ctx)
        val alarms = sam.scheduledAlarms
        assertEquals(2, alarms.size)
        val now = System.currentTimeMillis()
        val exp = Adhan.upcoming(now, 2, PStore.location, PStore.method, PStore.madhab)
        assertEquals(exp.map { it.second }.toSet(), alarms.map { it.triggerAtTime }.toSet())
        assertEquals(exp[0].second, am.nextAlarmClock?.triggerTime)
        assertEquals(exp[0].first, Adhan.next?.first)
        log.append("planned: " + alarms.map { fmt("Asia/Riyadh").format(it.triggerAtTime) } + " next=" + Adhan.next + "\n")
        // master switch off → nothing armed
        Adhan.on = false; assertEquals(0, sam.scheduledAlarms.size); Adhan.on = true; assertEquals(2, sam.scheduledAlarms.size)
        // a stale alarm (device was off) does not play; a fresh one plays once
        val sh = shadowOf(ctx as android.app.Application)
        while (sh.nextStartedService != null) {}
        assertFalse(Adhan.fired(ctx, "asr", now - 30 * 60_000L, now))
        assertEquals(null, sh.nextStartedService)
        assertTrue(Adhan.fired(ctx, "asr", now - 5_000L, now))
        val svc = sh.nextStartedService
        assertNotNull(svc); assertEquals(AdhanService.ACTION_PLAY, svc!!.action); assertEquals("asr", svc.getStringExtra("p"))
        assertFalse(Adhan.fired(ctx, "asr", now - 5_000L, now))          // the same alarm twice → once
        Adhan.setEnabled(PSalah.isha, false)
        assertFalse(Adhan.fired(ctx, "isha", now - 1_000L, now))
        Adhan.setEnabled(PSalah.isha, true)
        assertFalse(Adhan.fired(ctx, "sunrise", now - 1_000L, now))
        // the receiver re-plans on boot / time-zone change
        sam.scheduledAlarms.forEach { a -> a.operation?.let { am.cancel(it) } }
        AdhanReceiver().onReceive(ctx, Intent(Intent.ACTION_TIMEZONE_CHANGED)); assertEquals(2, sam.scheduledAlarms.size)
        // city change re-arms (Sanaa)
        PStore.location = PLoc("صنعاء", 15.3694, 44.1910, "Asia/Aden"); PNotif.build()
        val e2 = Adhan.upcoming(System.currentTimeMillis(), 1, PStore.location, PStore.method, PStore.madhab)
        assertEquals(e2[0].second, am.nextAlarmClock?.triggerTime)
        log.append("after city change to Sanaa: next=" + fmt("Asia/Aden").format(am.nextAlarmClock!!.triggerTime) + " " + e2[0].first + "\n")
        PStore.location = PLoc.riyadh
        // audio: every muezzin has a regular and a Fajr file
        for (v in AdhanVoice.entries) {
            assertNotEquals(v.id, 0, AdhanAudio.res(ctx, v, false))
            assertNotEquals(v.id, 0, AdhanAudio.res(ctx, v, true))
            log.append("audio ${v.id}: regular=${ctx.resources.getResourceEntryName(AdhanAudio.res(ctx, v, false))} fajr=${ctx.resources.getResourceEntryName(AdhanAudio.res(ctx, v, true))}\n")
        }
        out()
    }

    @Test fun service() {
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)  // fresh Application per test
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(180_000, 0) }
        val audio = ctx.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        // play
        val c = Robolectric.buildService(AdhanService::class.java, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", "fajr")).create()
        c.startCommand(0, 1)
        val s = shadowOf(c.get())
        val n = s.lastForegroundNotification
        assertNotNull(n)
        val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()
        val text = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        log.append("service notification: «$title» / «$text» / actions=${n.actions?.map { it.title }}\n")
        assertEquals("حان الآن وقت صلاة الفجر", title)
        assertEquals("إيقاف", n.actions!![0].title.toString())
        assertEquals("fajr", AdhanService.playing)
        assertEquals("adhan_malmo_fajr", ctx.resources.getResourceEntryName(AdhanAudio.res(ctx, Adhan.voice, true)))
        // «إيقاف»
        c.withIntent(Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)).startCommand(0, 2)
        assertTrue(s.isStoppedBySelf); assertEquals(null, AdhanService.playing)
        // power button (screen off) stops too
        val c2 = Robolectric.buildService(AdhanService::class.java, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", "dhuhr")).create()
        c2.startCommand(0, 1)
        assertEquals("dhuhr", AdhanService.playing)
        Thread.sleep(1700)
        ctx.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); ShadowLooper.idleMainLooper()
        assertTrue(shadowOf(c2.get()).isStoppedBySelf); assertEquals(null, AdhanService.playing)
        // silent phone → a quiet notification, no sound
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        val c3 = Robolectric.buildService(AdhanService::class.java, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", "maghrib")).create()
        c3.startCommand(0, 1)
        assertTrue(shadowOf(c3.get()).isStoppedBySelf); assertEquals(null, AdhanService.playing)
        val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java))
        val q = nm.getNotification(Adhan.NOTIF_ID + 1)
        assertNotNull(q)
        log.append("quiet notification: «${q.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)}» / «${q.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)}»\n")
        // … unless «يؤذن حتى في الوضع الصامت»
        Adhan.ignoreSilent = true
        val c4 = Robolectric.buildService(AdhanService::class.java, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", "isha")).create()
        c4.startCommand(0, 1)
        assertEquals("isha", AdhanService.playing)
        c4.withIntent(Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)).startCommand(0, 2)
        Adhan.ignoreSilent = false; audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        out()
    }

    @Test fun strings() {
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)  // fresh Application per test
        val keys = listOf("الأذان", ADHAN_T_MAKKAH, ADHAN_T_MADINAH, ADHAN_T_SYNAGDA, ADHAN_T_ANDREWLER, ADHAN_T_MALMO, ADHAN_T_GHANA, ADHAN_FAJR_TITLE, "حان الآن وقت صلاة {0}", "إيقاف", "الأذان في وقت كل صلاة",
            "الأذان القادم", "المؤذن", "يؤذن حتى في الوضع الصامت وعدم الإزعاج", "تجربة الأذان الآن", ADHAN_R_MAKKAH, ADHAN_R_MADINAH, ADHAN_R_SYNAGDA, ADHAN_R_ANDREWLER, ADHAN_R_MALMO, ADHAN_R_GHANA, ADHAN_NOTE_FAJR, ADHAN_NOTE_VOLUME, ADHAN_NOTE_OEM)
        for (lang in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh-Hans")) {
            Prefs.setStr("lang", lang)
            for (k in keys) { val v = L(k); assertTrue("$lang: $k", v != k && v.none { it in '\u0621'..'\u064A' } || lang == "ur") ; if (lang == "ur") assertTrue("ur: $k", Lang.table("ur").containsKey(k)) }
            log.append("$lang: ${AdhanVoice.entries.joinToString(" | ") { it.title + " / " + it.reciter }}\n")
        }
        Prefs.setStr("lang", "ar")
        out()
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(ctx); App::class.java.getDeclaredField("ctx").apply { isAccessible = true }.set(null, ctx.applicationContext)  // fresh Application per test
        fun go(route: String) { Nav.tab.value = "settings"; Nav.stack("settings").clear(); Nav.stack("settings").add(Route(route)) }
        Adhan.plan(ctx)
        for ((lang, dark) in listOf(AppLang.ar to false, AppLang.ar to true, AppLang.en to false)) {
            val sfx = "_" + lang.code + (if (dark) "_dark" else "_light")
            go("adhan"); Shots.shot(rule, "a57_adhan$sfx", dark, lang) { MainTabs() }
        }
        Nav.tab.value = "settings"; Nav.stack("settings").clear(); Shots.shot(rule, "a57_settings_ar", false, AppLang.ar) { MainTabs() }
        go("reminders"); Shots.shot(rule, "a57_reminders_ar", false, AppLang.ar) { MainTabs() }
        Adhan.voice = AdhanVoice.synagda; Adhan.fajrVoice = AdhanVoice.ghana; Adhan.setEnabled(PSalah.asr, false)
        go("adhan"); Shots.shot(rule, "a64_adhan_ar_synagda_ghana", false, AppLang.ar) { MainTabs() }
        Adhan.voice = AdhanVoice.makkah; Adhan.fajrVoice = AdhanVoice.malmo; Adhan.setEnabled(PSalah.asr, true)
        go("sources"); Shots.shot(rule, "a57_sources_ar", false, AppLang.ar) { MainTabs() }
    }
}
