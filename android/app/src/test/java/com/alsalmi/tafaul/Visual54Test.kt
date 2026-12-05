package com.alsalmi.tafaul

import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v5.4: screenshots of the Tafaul banner / ayah badge / ayah menu + colour & note persistence. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class Visual54Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun at(route: String, arg: String) {
        Nav.tab.value = "home"; for (t in listOf("home", "quit", "adhkar", "duas", "settings")) Nav.stack(t).clear()
        Nav.stack("home").add(Route(route, arg))
    }

    @Test fun colorsAndNotesPersist() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load())
        val g = MushafData.global(112, 2)
        val text0 = MushafData.split(g).second
        AyahMarks.setColor(g, 3); AyahMarks.setNote(g, "ملاحظة تجريبية")
        assertEquals(3, AyahMarks.index(g)); assertEquals("ملاحظة تجريبية", AyahMarks.note(g))
        assertTrue(Prefs.str("mushaf.colormarks")!!.contains("\"$g\":3"))
        assertTrue(Prefs.str("mushaf.ayahnotes")!!.contains("ملاحظة تجريبية"))
        AyahMarks.setColor(g, null); AyahMarks.setNote(g, "")
        assertNull(AyahMarks.index(g)); assertEquals("", AyahMarks.note(g))
        assertEquals(text0, MushafData.split(g).second)   // the Qur'an text is untouched
    }

    @Test fun shots() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Riyadh"))
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load())
        Prefs.setBool("pf.done", true)
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        val g = MushafData.global(112, 2)
        AyahMarks.setColor(MushafData.global(112, 3), 1)
        for ((i, dark) in listOf(false, true).withIndex()) {
            val sfx = if (dark) "dark" else "light"
            Prefs.setBool("mushaf.paged", false)
            at("mushaf", "sura=112"); Shots.shot(rule, "v54_mushaf_scroll_$sfx", dark = dark) { key(10 + i) { MainTabs() } }
            Prefs.setBool("mushaf.paged", true)
            at("mushaf", "sura=36"); Shots.shot(rule, "v54_mushaf_page_$sfx", dark = dark) { key(20 + i) { MainTabs() } }
            Shots.shot(rule, "v54_ayah_menu_$sfx", dark = dark) { key(30 + i) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(if (dark) androidx.compose.ui.graphics.Color(0xFF101418) else androidx.compose.ui.graphics.Color(0xFFF4F7F5)).padding(16.dp)) { AyahMenuContent(g) } } }
        }
    }
}
