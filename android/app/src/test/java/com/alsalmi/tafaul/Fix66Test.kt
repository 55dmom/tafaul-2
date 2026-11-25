package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v5.1.1 (vc66): السالمي's Android report — overlap at the bottom, voice check in «وضع الحفظ», reciter audio, freeze, «تواصل معنا». */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class Fix66Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun setup() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Riyadh"))
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load())
        Prefs.setBool("pf.done", true)
    }
    private fun at(tab: String, route: String? = null, arg: String? = null) {
        Nav.tab.value = tab; for (t in listOf("home", "quit", "adhkar", "duas", "settings")) Nav.stack(t).clear()
        route?.let { Nav.stack(tab).add(if (arg != null) Route(it, arg) else Route(it)) }
    }
    /** A phone with on-screen buttons (Huawei 3-button bar ≈ 48 dp) and a 32 dp status bar. */
    private fun fakeBars(navDp: Int = 48, statusDp: Int = 32) {
        rule.runOnUiThread {
            val w = rule.activity.window
            WindowCompat.setDecorFitsSystemWindows(w, false)
            val d = rule.activity.resources.displayMetrics.density
            val ins = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (navDp * d).toInt()))
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (statusDp * d).toInt(), 0, 0)).build()
            fun walk(v: android.view.View) { ViewCompat.dispatchApplyWindowInsets(v, ins); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
            walk(w.decorView)
        }
        repeat(10) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
    }

    @Test fun logic() {
        setup()
        // the Qur'an text is untouched
        val bytes = App.ctx.assets.open("quran-uthmani.txt").use { it.readBytes() }
        assertEquals("7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326", MushafData.sha256(bytes))
        // «تواصل معنا» leads the Home grid even though the dashboard order lists it last
        Prefs.remove("home.order"); Prefs.remove("home.hidden")
        assertEquals("contact", HomeLayout.ordered().first())
        assertEquals("https://t.me/tafaulapp", AppInfo.channelURL)
        // memorisation self-check: «قلتها صح» counts the word, «اكشف» does not
        val ses = HifzSession(MushafData.surahRange(112).toList())
        repeat(4) { ses.said() }
        assertEquals(4, ses.pos); assertEquals(4, ses.recited)
        ses.reveal(); assertEquals(2, ses.state[4]); assertEquals(4, ses.recited)
        while (!ses.done) ses.said()
        assertEquals(ses.total - 1, ses.recited)
        // tab bar hider counter: two screens crossing never leave it hidden
        assertEquals(0, RootState.tabBarHiders.intValue)
    }

    /** The bug behind «صوت القارئ ما يشتغل… علق»: a player error was taken as the END of the ayah → next ayah at once → a tight loop. */
    @Test fun reciteErrorDoesNotLoop() {
        setup()
        RecitePlayer.testNoAudio = false
        Recite.opusBad = false; Prefs.setInt("recite.opusFails", 0)
        Prefs.setBool("recite.repeat", true)          // with «تكرار الآية» on, 5.1 never stopped
        RecitePlayer.play(MushafData.global(112, 1))
        repeat(40) { org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS) }
        // Robolectric's player cannot open the file → the error path: it stops, shows a message, does NOT run on
        assertNull(RecitePlayer.cur.value)
        assertFalse(RecitePlayer.playing.value)
        assertNotNull(RecitePlayer.error.value)
        assertFalse(Recite.opusBad)                    // one failure is not enough to give up the offline audio
        RecitePlayer.play(MushafData.global(112, 1))
        repeat(40) { org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS) }
        assertTrue(Recite.opusBad)                     // second failure: this phone's player refuses the bundled files
        assertEquals(112, RecitePlayer.needs.value)    // → the MP3 download is offered for this surah
        assertFalse(Recite.available(112))
        RecitePlayer.stop()
        Recite.opusBad = false; Prefs.setInt("recite.opusFails", 0); Prefs.remove("recite.repeat")
        assertTrue(Recite.available(112))
        RecitePlayer.testNoAudio = true
    }

    @Test fun fontCap() {
        setup()
        var seen = 0f
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(3f, 1.6f)) { CappedFontScale { seen = LocalDensity.current.fontScale } } }
        rule.waitForIdle()
        assertEquals(MAX_FONT_SCALE, seen, 0.001f)
    }

    @Test fun shots() {
        setup()
        RecitePlayer.testNoAudio = true
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        fakeBars()
        // 1 · Home bottom (the end of the grid must clear the tab bar on a 3-button phone)
        at("home"); Shots.shot(rule, "v66_home_ar", dark = true, lang = AppLang.ar) { key(1) { MainTabs() } }
        // 2 · memorisation mode, phone without a recogniser (Huawei without Google services) → self-check
        HifzSpeech.testAvailable = false
        at("home", "hifz", "sura=112"); Shots.shot(rule, "v66_hifz_selfcheck_ar", dark = true, lang = AppLang.ar) { key(2) { MainTabs() } }
        HifzSpeech.testAvailable = true
        at("home", "hifz", "sura=67"); Shots.shot(rule, "v66_hifz_mic_ar", dark = false, lang = AppLang.ar) { key(3) { MainTabs() } }
        HifzSpeech.testAvailable = null
        // 3 · kids lesson: «استمع» / «علّمني» above everything
        at("home", "kids", "s=112"); Shots.shot(rule, "v66_kids_lesson_ar", dark = false, lang = AppLang.ar) { key(4) { MainTabs() } }
        // 4 · Mushaf, scroll view, playing: the player bar is visible (it was under the tab bar)
        Prefs.setBool("mushaf.paged", false)
        at("home", "mushaf", "sura=112"); Shots.shot(rule, "v66_mushaf_scroll_play_ar", dark = true, lang = AppLang.ar) { key(5) { MainTabs(); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.play(MushafData.global(112, 1)) } } }
        RecitePlayer.stop()
        at("home", "mushaf", "sura=2"); Shots.shot(rule, "v66_mushaf_scroll_needs_ar", dark = true, lang = AppLang.ar) { key(6) { MainTabs(); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.play(MushafData.global(2, 1)) } } }
        RecitePlayer.stop()
        Prefs.setBool("mushaf.paged", true)
        at("home", "mushaf", "sura=112"); Shots.shot(rule, "v66_mushaf_page_play_ar", dark = false, lang = AppLang.ar) { key(7) { MainTabs(); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.play(MushafData.global(112, 1)) } } }
        RecitePlayer.stop()
        // 5 · the error message instead of silence
        at("home", "mushaf", "sura=112"); Shots.shot(rule, "v66_mushaf_error_ar", dark = true, lang = AppLang.ar) { key(8) { MainTabs(); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.error.value = L("تعذّر تشغيل التلاوة، اضغط تشغيل مرة ثانية.") } } }
        RecitePlayer.stop()
        // 6 · downloads screen with «تحميل الكل»
        at("home", "recite_dl"); Shots.shot(rule, "v66_recite_dl_ar", dark = true, lang = AppLang.ar) { key(9) { MainTabs() } }
        // 7 · settings: «تواصل معنا» row + the no-accounts footnotes
        at("settings"); Shots.shot(rule, "v66_settings_ar", dark = true, lang = AppLang.ar) { key(10) { MainTabs() } }
        // 8 · English home + large system font (capped)
        at("home"); Shots.shot(rule, "v66_home_en_bigfont", dark = false, lang = AppLang.en) { key(11) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, 1.45f)) { CappedFontScale { MainTabs() } } } }
    }
}
