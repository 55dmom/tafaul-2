package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v4.8.1: dashboard bottom bar / hide «صفحات» / «تواصل معنا» title + comment replies. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class Nav481Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun nav(j: String?) { Remote.ensureLoaded(); Remote.config.value = RemoteConfig(nav = j?.let { JSONObject(it) }) }

    @Test fun parsing() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val d = listOf("quit", "adhkar", "home", "duas", "settings")   // v5.1: «الإقلاع» in the «صفحات» slot
        assertEquals(d, NavCfg.parse(null).tabs)
        assertEquals(d, NavCfg.parse(JSONObject()).tabs)
        assertEquals(d, NavCfg.parse(JSONObject("{\"tabs\":[]}")).tabs)
        assertEquals(d, NavCfg.parse(JSONObject("{\"tabs\":[\"bogus\",5]}")).tabs)
        assertEquals(d, NavCfg.parse(JSONObject("{\"tabs\":\"home\"}")).tabs)
        assertEquals(listOf("mushaf", "home"), NavCfg.parse(JSONObject("{\"tabs\":[\"mushaf\",\"x\",\"home\",\"mushaf\"]}")).tabs)
        assertEquals(6, NavCfg.parse(JSONObject("{\"tabs\":[\"home\",\"pages\",\"adhkar\",\"duas\",\"settings\",\"mushaf\",\"prayer\",\"qibla\"]}")).tabs.size)
        assertEquals(d, NavCfg.parse(JSONObject("{\"hide_pages\":true}")).tabs)
        assertEquals(listOf("quit", "home"), NavCfg.parse(JSONObject("{\"tabs\":[\"pages\",\"home\"]}")).tabs)   // an old dashboard «صفحات» slot → «الإقلاع»
        // runtime: absent nav = 4.8 bar, home tab = home
        nav(null); assertEquals(d, Nav.tabs); assertEquals("home", NavCfg.homeTab); assertTrue(!NavCfg.hidePages)
        Prefs.setStr("lang", "ar"); assertEquals("تواصل معنا", NavCfg.contactTitle())
        nav("{\"tabs\":[\"mushaf\",\"contact\"],\"contact_title\":\"راسلنا\",\"contact_titles\":{\"ar\":\"راسلنا\",\"en\":\"Write to us\"}}")
        assertEquals(listOf("mushaf", "contact"), Nav.tabs); assertEquals("mushaf", NavCfg.homeTab)
        assertEquals("راسلنا", NavCfg.contactTitle())
        Prefs.setStr("lang", "en"); assertEquals("Write to us", NavCfg.contactTitle())
        Prefs.setStr("lang", "fr"); assertEquals("راسلنا", NavCfg.contactTitle())
        Prefs.setStr("lang", "ar")
        // Nav.go: a configured tab is selected; a core screen outside the bar opens on the home tab's stack; hidden «صفحات» never opens
        Nav.go("mushaf"); assertEquals("mushaf", Nav.tab.value)
        Nav.go("duas"); assertEquals("mushaf", Nav.tab.value); assertEquals("duas", Nav.stack().last().name)
        nav(null); Nav.go("quit"); assertEquals("quit", Nav.tab.value); Nav.go("home")
        Nav.go("pages"); assertEquals("quit", Nav.tab.value); Nav.go("home")   // an old «صفحات» link lands on «الإقلاع»
        for (code in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh-Hans"))
            for (k in listOf("الإقلاع", "تواصل معنا", "قناة تفاؤل في تيليجرام", "افتح قناة تفاؤل في تيليجرام", "ملاحظاتك محفوظة على جوالك فقط.", "الصلاة", "المسبحة", "المصحف", "القبلة", "ختمتي", "عاداتي", "المفضلة", "ملاحظاتي", "إعادة المحاولة"))
                assertTrue("$code missing $k", Lang.table(code)[k] != null)
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val bar: @androidx.compose.runtime.Composable () -> Unit = { Box(Modifier.fillMaxSize()) { TabBar(Modifier.align(Alignment.BottomCenter)) } }
        nav(null); Shots.shot(rule, "n481_bar_default_ar", dark = false, content = bar)
        nav("{\"tabs\":[\"mushaf\",\"prayer\",\"home\",\"contact\",\"khatma\",\"settings\"],\"contact_titles\":{\"ar\":\"راسلنا\",\"en\":\"Write to us\"}}")
        Shots.shot(rule, "n481_bar_six_ar", dark = false, content = bar)
        Shots.shot(rule, "n481_bar_six_en", dark = true, lang = AppLang.en, content = bar)
        nav("{\"tabs\":[\"home\"]}"); Shots.shot(rule, "n481_bar_one_ar", dark = false, content = bar)
        nav(null); Shots.shot(rule, "n481_bar_default_ru", dark = false, lang = AppLang.ru, content = bar)
        nav("{\"tabs\":[\"home\",\"mushaf\"]}"); Nav.go("mushaf")
        Shots.shot(rule, "n481_tab_mushaf_ar", dark = false) { MainTabs() }
        nav(null); Nav.go("home")
    }
}
