package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.junit.Assert.assertEquals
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

/** v4.5: iqama / elapsed state machine + screenshots (counter in iqama state, «مضى على», countries screen with fake data). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class Iqama45Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val tz = TimeZone.getTimeZone("Asia/Riyadh")
    private fun at(h: Int, m: Int, day: Int = 24): Long = Calendar.getInstance(tz).apply { clear(); set(2026, 9, day, h, m, 0) }.timeInMillis
    // synthetic day: F 4:50, sunrise 6:10, D 11:40, A 15:00, M 17:30, I 19:00
    private fun day(t: Long): List<PrayerTime> {
        val d = Calendar.getInstance(tz).apply { timeInMillis = t }.get(Calendar.DAY_OF_MONTH)
        return listOf(PrayerTime("fajr", "F", at(4, 50, d)), PrayerTime("sunrise", "S", at(6, 10, d)), PrayerTime("dhuhr", "D", at(11, 40, d)),
            PrayerTime("asr", "A", at(15, 0, d)), PrayerTime("maghrib", "M", at(17, 30, d)), PrayerTime("isha", "I", at(19, 0, d)))
    }
    private fun ph(t: Long, o: Map<String, Int> = emptyMap()) = PrayerCounter.phase(t, o) { day(it) }
    private fun iq(p: PrayerPhase?) = p as? PrayerPhase.Iqama
    private fun nx(p: PrayerPhase?) = p as? PrayerPhase.Next

    @Test fun stateMachine() {
        nx(ph(at(14, 59)))!!.let { assertEquals("asr", it.next.key); assertEquals("dhuhr", it.previous!!.key) }
        iq(ph(at(15, 0)))!!.let { assertEquals("asr", it.prayer.key); assertEquals(at(15, 20), it.iqama) }
        assertEquals(at(15, 20), iq(ph(at(15, 19)))!!.iqama)
        nx(ph(at(15, 20)))!!.let { assertEquals("maghrib", it.next.key); assertEquals("asr", it.previous!!.key) }
        assertEquals(at(5, 15), iq(ph(at(5, 14)))!!.iqama)                  // Fajr 25
        nx(ph(at(7, 0)))!!.let { assertEquals("dhuhr", it.next.key); assertEquals("fajr", it.previous!!.key) }   // sunrise skipped
        assertEquals(at(17, 40), iq(ph(at(17, 39)))!!.iqama)                // Maghrib 10
        assertEquals(at(12, 0), iq(ph(at(11, 59)))!!.iqama)                 // Dhuhr 20
        assertEquals(at(19, 20), iq(ph(at(19, 19)))!!.iqama)                // Isha 20
        nx(ph(at(0, 30, 25)))!!.let { assertEquals("fajr", it.next.key); assertEquals("isha", it.previous!!.key); assertEquals(at(19, 0, 24), it.previous!!.time) }
        assertEquals(at(17, 45), iq(ph(at(17, 44), mapOf("maghrib" to 15)))!!.iqama)
        assertNull(iq(ph(at(15, 1), mapOf("asr" to 0))))                   // 0 = no iqama phase
        assertEquals(at(17, 0), iq(ph(at(15, 0), mapOf("asr" to 120)))!!.iqama)
        assertEquals(mapOf("fajr" to 30, "isha" to 15), IqamaOffsets.parse(JSONObject("""{"fajr":30,"iqama_isha":"15","asr":500,"x":3,"dhuhr":-1}""")))
        assertEquals("0:42", Lang.latinDigits(PrayerCounter.hoursMinutes(42 * 60_000L + 59_000L)))
        assertEquals("0:42:59", Lang.latinDigits(PrayerCounter.hoursMinutesSeconds(42 * 60_000L + 59_000L)))      // v4.6
        assertEquals("1:07:23", Lang.latinDigits(PrayerCounter.hoursMinutesSeconds(3600_000L + 7 * 60_000L + 23_000L)))
        // home tile merge: a new tile lands right after its default predecessor
        assertEquals(listOf("adhkar", "khatma", "countries", "report"), HomeLayout.merge(listOf("adhkar", "khatma", "report"), listOf("report", "adhkar", "khatma", "countries")))
    }

    @Test fun shots() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setBool("pf.done", true); Prefs.setBool("acct.welcomeDone", true)
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        val now = System.currentTimeMillis()
        val asr = PStore.times(now)!!.asr
        PrayerCounter.nowOverride = asr + 7 * 60_000L + 26_000L        // 7 min after the Asr adhan → «إقامة العصر بعد 12:34»
        Shots.shot(rule, "v45_counter_iqama_ar") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding16()) { PrayerCardView() } }
        Shots.shot(rule, "v45_counter_iqama_en", lang = AppLang.en) { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding16()) { PrayerCardView() } }
        PrayerCounter.nowOverride = asr + 42 * 60_000L                 // after the iqama → next prayer + «مضى على العصر ٠:٤٢»
        Shots.shot(rule, "v45_counter_since_ar") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding16()) { PrayerCardView() } }
        PrayerCounter.nowOverride = asr + 3600_000L + 7 * 60_000L + 23_000L   // v4.6: «مضى على العصر ١:٠٧:٢٣» (h:mm:ss, live)
        Shots.shot(rule, "v46_counter_since_ar") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding16()) { PrayerCardView() } }
        PrayerCounter.nowOverride = null
        CountriesModel.list.value = listOf(CountryShare("SA", 34.2), CountryShare("IQ", 18.5), CountryShare("EG", 11.3), CountryShare("YE", 8.1), CountryShare("MA", 6.4),
            CountryShare("DE", 4.9), CountryShare("DZ", 3.8), CountryShare("ID", 3.1), CountryShare("PK", 2.6), CountryShare("US", 1.9))
        CountriesModel.other.value = 5.2
        Shots.shot(rule, "v45_countries_ar") { CountriesScreen(Route("countries")) }
        // v4.6: share images (Telegram footer + «تطوير السالمي») and the city sheet
        Prefs.setStr("lang", "ar")
        Shots.save("v46_share_verse_ar", ShareImage.phrase(Phrases.all.first { it.kind == Kind.verse }))
        Shots.save("v46_share_hadith_ar", ShareImage.phrase(Phrases.all.first { it.kind == Kind.hadith }))
        Prefs.setStr("lang", "en")
        Shots.save("v46_share_verse_en", ShareImage.phrase(Phrases.all.first { it.kind == Kind.verse }))
        Prefs.setStr("lang", "ar")
        Sheets.show { LocationSheetContent() }
        Shots.shot(rule, "v46_location_sheet_ar") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding16()) { PrayerCardView() } }
        Sheets.close()
    }
}

private fun androidx.compose.ui.Modifier.padding16() = this.padding(16.dp)
