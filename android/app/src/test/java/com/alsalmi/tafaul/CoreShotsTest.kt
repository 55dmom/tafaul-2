package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class CoreShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun at(tab: String, route: String? = null) { Nav.tab.value = tab; Nav.stack(tab).clear(); route?.let { Nav.stack(tab).add(Route(it)) } }

    @Test fun core() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setIntList("favorites", listOf(Phrases.all[3].id, Phrases.all[10].id))
        Prefs.setInt("tsb.total", 1234)
        PhraseStore.set(Phrases.all.first { it.kind == Kind.dhikr })
        for ((lang, dark) in listOf(AppLang.ar to true, AppLang.ar to false, AppLang.en to true, AppLang.en to false)) {
            val sfx = (if (lang == AppLang.ar) "" else "_en") + (if (dark) "_dark" else "_light")
            at("home"); Shots.shot(rule, "core_home$sfx", dark, lang) { MainTabs() }
            at("settings"); Shots.shot(rule, "core_settings$sfx", dark, lang) { MainTabs() }
            at("settings", "theme"); Shots.shot(rule, "core_theme$sfx", dark, lang) { MainTabs() }
        }
        for (tb in listOf("adhkar", "duas")) for (dark in listOf(true, false)) { at(tb); Shots.shot(rule, "core_tab_${tb}" + (if (dark) "_dark" else "_light"), dark, AppLang.ar) { MainTabs() } }
        at("home", "quit"); Shots.shot(rule, "core_tab_quit_dark", true, AppLang.ar) { MainTabs() }
        at("home", "prayer"); Shots.shot(rule, "core_prayer_dark", true, AppLang.ar) { MainTabs() }
        at("home", "prayer"); Shots.shot(rule, "core_prayer_en_dark", true, AppLang.en) { MainTabs() }
        at("home", "widget_design"); Shots.shot(rule, "core_widget_design", true, AppLang.ar) { MainTabs() }
        val more = listOf("fonts", "language", "home_customize", "about", "developer", "app_icon")
        for (r in more) { at("settings", r); Shots.shot(rule, "core_$r", true, AppLang.ar) { MainTabs() } }
        // occasion decor + a forced theme (data normally from the server module)
        at("home")
        PhraseStore.set(Phrases.all.first { it.kind == Kind.verse })
        Shots.shot(rule, "core_home_verse_light", false, AppLang.ar) { MainTabs() }
        Shots.shot(rule, "core_verse_full", true, AppLang.ar) { MainTabs(); androidx.compose.runtime.LaunchedEffect(Unit) { verseFull() } }
    }
}
