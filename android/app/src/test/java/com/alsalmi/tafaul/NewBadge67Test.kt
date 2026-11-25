package com.alsalmi.tafaul

import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v5.1.2 (vc67): «جديد» pill on Home tiles, fed by the LIVE /v1/config answer for Android 5.1.2 (saved 2026-11-03 in nb67_config.json). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1640dp-xhdpi")
class NewBadge67Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun setup() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Riyadh"))
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load())
        Prefs.setBool("pf.done", true)
        Prefs.remove("home.order"); Prefs.remove("home.hidden")
        val txt = javaClass.classLoader!!.getResource("nb67_config.json")!!.readText()
        Remote.ensureLoaded()
        Remote.config.value = RemoteConfig.parse(txt)!!
    }
    private fun home() { Nav.tab.value = "home"; for (t in listOf("home", "quit", "adhkar", "duas", "settings")) Nav.stack(t).clear() }

    @Test fun logicAndShots() {
        setup()
        val nt = Remote.newTiles
        assertEquals(listOf("tasbeeh","asma","zad","wird","hifz","kids","dal","qibla"), nt.map { it.id })
        assertEquals(14, Remote.newTilesDays)
        val now = System.currentTimeMillis()
        for (t in nt) assertTrue(t.id, NewBadges.shows(t.id, nt, 14, now))
        assertFalse(NewBadges.shows("mushaf", nt, 14, now))
        assertFalse("expires after N days", NewBadges.shows("zad", nt, 14, now + 15L * 86_400_000L))
        assertTrue(NewBadges.shows("zad", nt, 14, now + 13L * 86_400_000L))
        val past = listOf(NewTile("report", "x", now - 1000))
        assertFalse("until in the past", NewBadges.shows("report", past, 14, now))
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        home(); Shots.shot(rule, "v67_home_new_ar_dark", dark = true, lang = AppLang.ar) { key(1) { MainTabs() } }
        home(); Shots.shot(rule, "v67_home_new_ar_light", dark = false, lang = AppLang.ar) { key(2) { MainTabs() } }
        home(); Shots.shot(rule, "v67_home_new_en_light", dark = false, lang = AppLang.en) { key(3) { MainTabs() } }
        // opening «زاد اليوم» once hides its pill for good on this phone
        NewBadges.opened("zad", nt)
        assertFalse(NewBadges.shows("zad", nt, 14, now))
        assertTrue(NewBadges.shows("asma", nt, 14, now))
        // re-marked in the panel (new stamp) → shows again
        val again = nt.map { if (it.id == "zad") NewTile("zad", "2026-12-01T00:00:00.000Z", null) else it }
        assertTrue(NewBadges.shows("zad", again, 14, now))
        home(); Shots.shot(rule, "v67_home_after_open_zad_ar_dark", dark = true, lang = AppLang.ar) { key(4) { MainTabs() } }
    }
}
