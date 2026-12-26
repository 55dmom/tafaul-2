package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PrayerTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun init() { App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()) }

    private fun day(tz: String, y: Int, m: Int, d: Int) = Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { set(y, m - 1, d, 12, 0, 0) }.timeInMillis

    /** adhan-java times for a few days, printed in the location's tz (compared against the iOS algorithm in the report). */
    @Test fun times() {
        init()
        val out = StringBuilder()
        val places = listOf(PLoc("Riyadh", 24.7136, 46.6753, "Asia/Riyadh"), PLoc("Sanaa", 15.3694, 44.1910, "Asia/Aden"), PLoc("Makkah", 21.3891, 39.8579, "Asia/Riyadh"), PLoc("London", 51.5074, -0.1278, "Europe/London"))
        val dates = listOf(Triple(2026, 10, 23), Triple(2026, 1, 15), Triple(2026, 3, 1), Triple(2026, 6, 21))
        for (p in places) for ((y, m, d) in dates) for (meth in listOf(PMethod.ummAlQura, PMethod.muslimWorldLeague)) {
            if (meth == PMethod.muslimWorldLeague && p.name != "Sanaa" && p.name != "London") continue
            val t = PCalc.times(day(p.timeZoneID!!, y, m, d), p, meth, PMadhab.shafi)!!
            val f = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply { timeZone = p.timeZone }
            out.append("${p.name} $y-$m-$d ${meth.name} " + PSalah.entries.joinToString(" ") { f.format(java.util.Date(t.time(it))) } + "\n")
        }
        File("/tmp/prayer_times_android.txt").writeText(out.toString())
        // Hijri: 2026-10-23 = 11 Jumada al-Ula 1448 (Umm al-Qura)
        val h = PHijri.fields(day("Asia/Riyadh", 2026, 10, 23), TimeZone.getTimeZone("Asia/Riyadh"))
        File("/tmp/prayer_hijri.txt").writeText("$h ${PHijri.string(day("Asia/Riyadh", 2026, 10, 23))} moon=${PMoon.at(day("UTC", 2026, 10, 23)).percent}")
        assertEquals(1448, h.first)
        // qibla from Riyadh ≈ 244.x°
        val b = PQibla.bearing(24.7136, 46.6753); assertTrue(b > 240 && b < 250)
    }


    /** v5.3.0 b72: our on-device calc vs api.aladhan.com reference (fetched 2026-12-26) for 2026-12-27,
     *  cities across time zones incl. DST (Sydney). Tolerance 2 min (London Fajr/Isha 3: high-latitude rule). */
    @Test fun aladhanReference() {
        init()
        data class Ref(val loc: PLoc, val method: PMethod, val expect: List<String>, val tol: Int = 2)
        val refs = listOf(
            Ref(PLoc("Riyadh", 24.7136, 46.6753, "Asia/Riyadh"), PMethod.ummAlQura, listOf("05:12","06:36","11:54","14:53","17:13","18:43")),
            Ref(PLoc("Sanaa", 15.3694, 44.1910, "Asia/Aden"), PMethod.muslimWorldLeague, listOf("05:11","06:28","12:04","15:17","17:41","18:53")),
            Ref(PLoc("Baghdad", 33.3152, 44.3661, "Asia/Baghdad"), PMethod.iraq, listOf("05:36","07:05","12:04","14:44","17:02","18:26")),
            Ref(PLoc("Cairo", 30.0444, 31.2357, "Africa/Cairo"), PMethod.egyptian, listOf("05:17","06:49","11:56","14:44","17:03","18:26")),
            Ref(PLoc("London", 51.5074, -0.1278, "Europe/London"), PMethod.muslimWorldLeague, listOf("06:02","08:06","12:02","13:40","15:57","17:55"), tol = 3),
            Ref(PLoc("NewYork", 40.7128, -74.0060, "America/New_York"), PMethod.northAmerica, listOf("05:57","07:19","11:57","14:17","16:35","17:58")),
            Ref(PLoc("Jakarta", -6.2088, 106.8456, "Asia/Jakarta"), PMethod.singapore, listOf("04:14","05:39","11:54","15:21","18:08","19:24")),
            Ref(PLoc("Sydney", -33.8688, 151.2093, "Australia/Sydney"), PMethod.muslimWorldLeague, listOf("04:00","05:44","12:56","16:41","20:08","21:45")),
        )
        val out = StringBuilder()
        for (r in refs) {
            val t = PCalc.times(day(r.loc.timeZoneID!!, 2026, 12, 27), r.loc, r.method, PMadhab.shafi)!!
            val f = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply { timeZone = r.loc.timeZone }
            val got = PSalah.entries.map { f.format(java.util.Date(t.time(it))) }
            out.append("${r.loc.name} ours=$got ref=${r.expect}\n")
            for (i in got.indices) {
                fun mins(x: String) = x.substring(0, 2).toInt() * 60 + x.substring(3, 5).toInt()
                val diff = kotlin.math.abs(mins(got[i]) - mins(r.expect[i]))
                assertTrue("${r.loc.name} ${PSalah.entries[i]} ours=${got[i]} ref=${r.expect[i]} diff=$diff", diff <= r.tol)
            }
        }
        // embedded cities database loads and searches (GeoNames)
        val db = PCityDB.all()
        out.append("citydb=${db.size} sanaa=${PCityDB.search("صنعاء").size} london=${PCityDB.search("london").size}\n")
        assertTrue(db.size > 35000)
        assertTrue(PCityDB.search("صنعاء").any { it.tz == "Asia/Aden" })
        assertTrue(PCityDB.search("london").any { it.tz == "Europe/London" })
        File("/tmp/prayer_aladhan.txt").writeText(out.toString())
    }

    @Test fun trackerAndPlan() {
        init()
        // Prefs is a process-wide singleton across Robolectric tests: start clean
        for (k in listOf("pr.records", "pf.gender", "pf.periods", "rem.specs", "pr.celebrate")) Prefs.setStr(k, null)
        Prefs.setLong("trackStart", PDay.add(PDay.today(), -20))
        val now = System.currentTimeMillis()
        for (i in 1..3) for (p in PSalah.five) PStore.set(p, PDay.add(now, -i), true)
        assertEquals(3, PStore.fullStreak())
        PStore.set(PSalah.fajr, now, false); assertTrue(PStore.missed(PSalah.fajr, now))
        PStore.toggleSunnah(PSunnah.witr, now); assertTrue(PStore.sunnahDone(PSunnah.witr, now))
        // the iOS bitmask: witr = bit 21
        val o = org.json.JSONObject(Prefs.str("pr.records")!!); assertTrue(o.getInt(PDay.of(now)) and (1 shl 21) != 0)
        // plan: «هل صليت؟» planned with 3 actions, none for an answered prayer
        Prefs.setBool("pr.checks", true); PNotif.build()
        val ids = Reminders.ids()
        assertTrue(ids.none { it == "pray.${PDay.of(now)}.0" })
        File("/tmp/prayer_plan0.txt").writeText(ids.sorted().joinToString("\n") + "\nchecks=" + Prefs.int("notif.checksPlanned") + " specs=" + (Prefs.str("rem.specs")?.length ?: -1))
        assertTrue(ids.count { it.startsWith("pray.") } >= 30)
        // notification «نعم» → recorded + pending celebration
        val tomorrow = PDay.of(PDay.add(now, 1))
        Reminders.actions["pr.yes"]!!.invoke(App.ctx, "pray.$tomorrow.2", "$tomorrow|2")
        assertTrue(PStore.prayed(PSalah.dhuhr, PDay.add(now, 1)))
        assertEquals("dhuhr", Prefs.str("pr.celebrate"))
        Reminders.actions["pr.no"]!!.invoke(App.ctx, "pray.$tomorrow.3", "$tomorrow|3")
        assertTrue(PStore.missed(PSalah.asr, PDay.add(now, 1)))
        Reminders.actions["pr.later"]!!.invoke(App.ctx, "pray.$tomorrow.4", "$tomorrow|4")
        assertTrue(Reminders.has("pray.$tomorrow.4.later"))
        PNotif.build(); assertTrue(Reminders.has("pray.$tomorrow.4.later")) // snooze survives a re-plan
        // excused days for a woman: no checks during an ongoing period, not counted
        Prefs.setStr("pf.gender", "female"); PProfile.start("haid", now)
        PNotif.build(); assertTrue(Reminders.ids().none { it.startsWith("pray.") && !it.endsWith(".later") })
        assertTrue(PProfile.excused(now))
        PProfile.endOngoing(now); Prefs.setStr("pf.periods", null); Prefs.setStr("pf.gender", null)
        PRem.morningOn = true; PRem.fridayOn = true; PNotif.build(); assertTrue(Reminders.has("rem.m"))
        // v4.9.9: «وضع الجمعة» (on by default) replaces rem.fri with fri.kahf + 2 salawat; off → the old single reminder comes back
        assertTrue(!Reminders.has("rem.fri") && Reminders.has("fri.kahf") && Reminders.has("fri.sal0") && Reminders.has("fri.sal1") && Reminders.has("asma.day"))
        FridayMode.on = false; PNotif.build(); assertTrue(Reminders.has("rem.fri") && !Reminders.has("fri.kahf")); FridayMode.on = true; PNotif.build()
        assertTrue(PNotif.sendTest() || !PNotif.enabled)
        File("/tmp/prayer_plan.txt").writeText(Reminders.ids().sorted().joinToString("\n"))
    }

    private fun seed() {
        Prefs.setStr("pr.records", null)
        Prefs.setLong("trackStart", PDay.add(PDay.today(), -40))
        val now = System.currentTimeMillis()
        for (i in 0..35) { val d = PDay.add(now, -i); for ((j, p) in PSalah.five.withIndex()) if ((i + j) % 6 != 0 || i < 4) { if (i > 0 || j < 2) PStore.set(p, d, true) }
            if (i % 2 == 0) PStore.toggleSunnah(PSunnah.witr, d); if (i % 3 == 0) PStore.toggleSunnah(PSunnah.fajrBefore, d) }
        Prefs.setStrList("fast.days", listOf(PDay.of(PDay.add(now, -3)), PDay.of(PDay.add(now, -7)), PDay.of(PDay.add(now, -10))))
        Prefs.setStrList("adhkar.done.sabah", (0..20 step 2).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setStrList("adhkar.done.masa", (0..20 step 3).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setInt("tsb.total", 4250)
    }

    @Test fun shots() {
        init(); rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        seed()
        for ((dark, lang, sfx) in listOf(Triple(true, AppLang.ar, "dark"), Triple(false, AppLang.ar, "light"), Triple(true, AppLang.en, "en"))) {
            Shots.shot(rule, "prayer_screen_$sfx", dark, lang) { PrayerMain() }
            Shots.shot(rule, "prayer_card_$sfx", dark, lang) { ThemedBackground { Column(Modifier.padding(16.dp).statusBarsPadding()) { PrayerCardView(); Spacer(Modifier.height(16.dp)); Row { MoonButtonView() } } } }
            Shots.shot(rule, "prayer_settings_$sfx", dark, lang) { PrayerSettingsMain() }
            Shots.shot(rule, "prayer_qibla_$sfx", dark, lang) { QiblaMain(fakeHeading = 230f) }
            Shots.shot(rule, "prayer_fasting_$sfx", dark, lang) { FastingMain() }
            Shots.shot(rule, "prayer_report_$sfx", dark, lang) { ReportMain() }
            Shots.shot(rule, "prayer_progress_$sfx", dark, lang) { ProgressMain() }
            Shots.shot(rule, "prayer_reminders_$sfx", dark, lang) { RemindersMain() }
            Shots.shot(rule, "prayer_moon_$sfx", dark, lang) { ThemedBackground { Column(Modifier.padding(20.dp).statusBarsPadding()) { MoonSheetContent() } } }
            Shots.shot(rule, "prayer_onboarding_$sfx", dark, lang) { OnboardingFlow(done = {}) }
        }
        Prefs.setStr("pf.gender", "female"); Prefs.setInt("pf.age", 2)
        PProfile.add(PProfile.Period("a", "haid", PDay.add(PDay.today(), -26), PDay.add(PDay.today(), -20)))
        PProfile.start("haid", PDay.add(PDay.today(), -1))
        for ((dark, lang, sfx) in listOf(Triple(true, AppLang.ar, "dark"), Triple(false, AppLang.ar, "light"), Triple(true, AppLang.en, "en"))) {
            Shots.shot(rule, "prayer_profile_$sfx", dark, lang) { ProfileMain() }
            Shots.shot(rule, "prayer_report_female_$sfx", dark, lang) { ReportMain() }
        }
        Shots.shot(rule, "prayer_onboarding_gender_dark") { OnboardingFlow(1, "female") {} }
        Shots.shot(rule, "prayer_onboarding_age_light", dark = false) { OnboardingFlow(2, "male") {} }
        Shots.shot(rule, "prayer_addexcuse_dark") { ThemedBackground { Column(Modifier.padding(20.dp).statusBarsPadding()) { AddExcuseContent() } } }
        Shots.save("prayer_moonbitmap", MoonApi.bitmap(300))
    }
}
