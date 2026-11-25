package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class QuranTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The bundled Tanzil text must be byte-identical to the verified file. */
    @Test fun quranAssetSha256() {
        val f = File("src/main/assets/quran-uthmani.txt")
        val hex = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326", hex)
        assertEquals(Mushaf.expectedSHA256, hex)
        assertEquals(1396684L, f.length())
    }

    private fun sa(g: Int) = MushafData.locate(g).let { "${it.first}:${it.second}" }

    /** Same page table as iOS MushafPages321.swift. */
    @Test fun pageTable() {
        assertEquals(604, MushafPages.starts.size)
        assertEquals("1:1", sa(MushafPages.range(1).first)); assertEquals("1:7", sa(MushafPages.range(1).last))
        assertEquals("2:1", sa(MushafPages.range(2).first)); assertEquals("2:5", sa(MushafPages.range(2).last))
        assertEquals("3:1", sa(MushafPages.range(50).first))
        assertEquals("78:1", sa(MushafPages.range(582).first))
        assertEquals("112:1", sa(MushafPages.range(604).first)); assertEquals("114:6", sa(MushafPages.range(604).last))
        assertEquals(6235, MushafPages.range(604).last)
        var n = 0; for (p in 1..604) n += MushafPages.range(p).count(); assertEquals(6236, n)
        assertEquals(42, MushafPages.page(MushafData.global(2, 255)))
        val sp = Khatma.split(30); assertEquals(30, sp.size); assertEquals(listOf(1, 21), sp[0]); assertEquals(604, sp.last()[1])
        assertEquals(604, sp.sumOf { it[1] - it[0] + 1 })
        println("PAGETABLE p1=${sa(MushafPages.range(1).first)}..${sa(MushafPages.range(1).last)} p2=${sa(MushafPages.range(2).first)}..${sa(MushafPages.range(2).last)} p50=${sa(MushafPages.range(50).first)}..${sa(MushafPages.range(50).last)} p582=${sa(MushafPages.range(582).first)}..${sa(MushafPages.range(582).last)} p604=${sa(MushafPages.range(604).first)}..${sa(MushafPages.range(604).last)}")
    }

    /** The bottom sheet lives in its own window (not in the activity capture), so the shot draws its content the same way on top. */
    @androidx.compose.runtime.Composable
    private fun SheetMock(under: @androidx.compose.runtime.Composable () -> Unit) {
        val t = tt()
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            under()
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f)))
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
                    .background(if (t.dark) androidx.compose.ui.graphics.Color(0xFF15191F) else androidx.compose.ui.graphics.Color(0xFFF7F7F9), androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 28.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) { StopSheetContent(MushafPages.range(42).toList()) }
        }
    }

    private fun reset() {
        for (k in listOf("mushaf.stop", "mushaf.stopAt", "mushaf.last", "mushaf.marks", "mushaf.size", "mushaf.paged", "showTr", "khatma.remOn", "khatma.rem")) if (Prefs.has(k)) Prefs.remove(k)
        FileStore.delete("quran/khatma.json"); Khatma.reload(); MushafMarks.reload(); MushafStop.clear()
        MeaningStore.states.clear()
    }

    @Test fun screens() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load()); assertEquals(6236, MushafData.ayat.size)
        reset()
        // the basmala is split off ayah 1 of 112 surahs (not 1, not 9); the characters are unchanged
        var nb = 0
        for (s in 1..114) { val g = MushafData.global(s, 1); val (b, rest) = MushafData.split(g); if (b != null) { nb++; assertEquals(MushafData.ayat[g], "$b $rest") } }
        assertEquals(112, nb)
        // QuranEnc English (Rowwad) sura 3, fetched from quranenc.com, as the device cache
        MeaningStore.writeCache("english_rwwad", 3, "1.0.20", run {
            val o = org.json.JSONObject(File("src/test/java/com/alsalmi/tafaul/quran/quranenc_english_rwwad_3.json").readText()).getJSONArray("t")
            List(o.length()) { i -> o.getJSONArray(i).let { r -> listOf(r.getString(0), r.getString(1), r.getString(2)) } }
        })

        // pages (ar dark + light)
        for (p in listOf(1, 3, 604)) {
            Shots.shot(rule, "quran_page${p}_dark") { MushafScreen(Route("mushaf", "page=$p")) }
            Shots.shot(rule, "quran_page${p}_light", dark = false) { MushafScreen(Route("mushaf", "page=$p")) }
        }
        Shots.shot(rule, "quran_page50_dark") { MushafScreen(Route("mushaf", "page=50")) }
        Shots.shot(rule, "quran_page50_en_dark", lang = AppLang.en) { MushafScreen(Route("mushaf", "page=50")) }
        Shots.shot(rule, "quran_page50_en_light", dark = false, lang = AppLang.en) { MushafScreen(Route("mushaf", "page=50")) }
        // scroll reader (paged off)
        Prefs.setBool("mushaf.paged", false)
        Shots.shot(rule, "quran_scroll_dark") { MushafScreen(Route("mushaf", "sura=36")) }
        Prefs.setBool("mushaf.paged", true)

        // «وقفت هنا»: the sheet, then the marker (Al-Baqara 255, page 42) and on page 2 (2:5)
        Shots.shot(rule, "quran_stop_sheet_dark") { SheetMock { MushafScreen(Route("mushaf", "page=42")) } }
        Sheets.close()
        MushafStop.set(MushafData.global(2, 255))
        Shots.shot(rule, "quran_stop_marker_dark") { MushafScreen(Route("mushaf", "page=42")) }
        Shots.shot(rule, "quran_stop_marker_light", dark = false) { MushafScreen(Route("mushaf", "page=42")) }
        Shots.shot(rule, "quran_stop_sheet_light", dark = false) { SheetMock { MushafScreen(Route("mushaf", "page=42")) } }
        Sheets.close()

        // khatma setup
        Shots.shot(rule, "quran_khatma_setup_dark") { KhatmaScreen(Route("khatma")) }
        Shots.shot(rule, "quran_khatma_setup_light", dark = false) { KhatmaScreen(Route("khatma")) }
        Shots.shot(rule, "quran_khatma_setup_en", lang = AppLang.en) { KhatmaScreen(Route("khatma")) }
        // khatma behind: started 2 days ago, nothing read
        Khatma.start(30, LocalDate.now().minusDays(2))
        val st = Khatma.status()!!
        assertEquals(2, st.behindDays); assertEquals(63, st.duePages.size)
        println("KHATMA behind=" + Khatma.behindText(st) + " | wird=" + Khatma.wirdPage + " | line=" + Khatma.homeLine())
        Shots.shot(rule, "quran_khatma_behind_dark") { KhatmaScreen(Route("khatma")) }
        Shots.shot(rule, "quran_khatma_behind_light", dark = false) { KhatmaScreen(Route("khatma")) }
        Shots.shot(rule, "quran_khatma_behind_en", lang = AppLang.en) { KhatmaScreen(Route("khatma")) }

        // mushaf home with «تابع من حيث وقفت», khatma row, last read
        MushafMarks.setLast(MushafData.global(18, 10)); MushafMarks.toggle(MushafData.global(36, 1))
        Shots.shot(rule, "quran_home_dark") { MushafScreen(Route("mushaf")) }
        Shots.shot(rule, "quran_home_light", dark = false) { MushafScreen(Route("mushaf")) }
        Shots.shot(rule, "quran_home_en", lang = AppLang.en) { MushafScreen(Route("mushaf")) }
        assertTrue(MushafSearch.search("علم القران").contains(MushafData.global(55, 2)))
        MushafHomeState.query.value = "علم القران"
        Shots.shot(rule, "quran_home_search_dark") { MushafScreen(Route("mushaf")) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        Shots.shot(rule, "quran_home_search_dark") { MushafScreen(Route("mushaf")) }
        MushafHomeState.query.value = ""

        // respread after behind
        Khatma.respread(); assertEquals(0, Khatma.status()!!.behindDays)
        // khatma finished
        assertTrue(Khatma.markRead((1..604).toList()))
        Celebrate.dismiss()
        Shots.shot(rule, "quran_khatma_finished_dark") { KhatmaScreen(Route("khatma")) }
        Shots.shot(rule, "quran_khatma_finished_light", dark = false) { KhatmaScreen(Route("khatma")) }
        assertEquals(1, Khatma.history.size)

        // fit sizes on this screen (400×860 dp) for a spread of pages
        for (p in listOf(2, 50, 77, 106, 187, 262, 293, 300, 444, 582, 591)) Shots.shot(rule, "quran_zz_fit_$p") { MushafScreen(Route("mushaf", "page=$p")) }
        val log = MushafFit.log.entries.joinToString("\n") { "${it.key} -> ${it.value}" }
        File(Shots.dir, "quran_fit.txt").writeText(log)
        println("FITLOG\n$log")
        reset()
    }
}
