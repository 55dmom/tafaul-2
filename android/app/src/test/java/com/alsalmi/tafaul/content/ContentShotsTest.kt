package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ContentShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun init() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
    }

    /** A bottom-sheet look-alike drawn inline (real ModalBottomSheet/Dialog windows are not in the decor-view capture). */
    @Composable
    private fun FakeSheet(content: @Composable ColumnScope.() -> Unit) {
        val t = tt()
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().background(if (t.dark) Color(0xFF15191F) else Color(0xFFF7F7F9), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).padding(18.dp).padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }

    @Test fun counts() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val all = CtAdhkar.all
        val sm = all.count { it.time == "both" || it.time == "sabah" || it.time == "masa" }
        val sab = all.count { it.fits(AdhkarSession.sabah) }; val mas = all.count { it.fits(AdhkarSession.masa) }
        val sal = all.count { it.time == "salah" }; val nawm = all.count { it.time == "nawm" }
        val duas = CtAdhkar.duas.size; val cats = CtAdhkar.duas.map { it.category }.distinct().size
        val verses = Phrases.all.count { it.kind == Kind.verse }
        println("COUNTS sabah_masa_entries=$sm sabah=$sab masa=$mas salah=$sal nawm=$nawm duas=$duas cats=$cats verses=$verses pool=${CtSuggest.pool().size} occasions=${CtOccasion.upcoming().map { it.first.name + ":" + CtHijri.string(it.second) }}")
        assertEquals(16, sm); assertEquals(12, sal); assertEquals(16, nawm); assertEquals(47, duas); assertEquals(108, verses)
        // texts are byte-identical to the bundled files
        val raw = App.ctx.assets.open("adhkar_sabah_masa.json").bufferedReader().readText()
        assertTrue(all.filter { it.time == "both" || it.time == "sabah" || it.time == "masa" }.all { raw.contains(org.json.JSONObject.quote(it.text).trim('"')) || raw.contains(it.text) })
        assertEquals(6, CtOccasion.upcoming().size)
        // notes stay on the phone (v5.1: no sync)
        FileStore.delete("content/notes.json"); CtNotes.reload()
        CtNotes.add("ملاحظة أولى\nسطر"); assertEquals(1, CtNotes.notes.size)
        FileStore.delete("content/notes.json"); CtNotes.reload()
        Prefs.setStr("lang", "ar"); println("HIJRI " + CtHijri.string(System.currentTimeMillis()) + " | " + OccasionsApi.next()?.let { it.title + " " + it.dateText + " " + OccasionsApi.countdown(it) } + " | " + occasionHomeLine())
    }

    @Test fun adhkar() {
        init()
        Prefs.setStr("lang", "ar")
        CtAdhkar.switchTo(AdhkarSession.sabah)
        Shots.shot(rule, "content_adhkar_tab_dark") { AdhkarTab() }
        Shots.shot(rule, "content_adhkar_tab_light", dark = false) { AdhkarTab() }
        // mid-way: finish the first three items
        CtAdhkar.switchTo(AdhkarSession.sabah)
        CtAdhkar.items.take(3).forEach { x -> repeat(x.count) { CtAdhkar.tap(x) } }
        CtAdhkar.focus.value = CtAdhkar.items.first { CtAdhkar.left(it) > 0 }.id
        Prefs.setStrList("adhkar.done.sabah", listOf(CtDay.of(), CtDay.of(System.currentTimeMillis() - 86_400_000L)))
        Shots.shot(rule, "content_sabah_midway_dark") { AdhkarSessionScreen(Route("adhkar_session", "sabah")) }
        CtAdhkar.resetAll()
        Shots.shot(rule, "content_quran_item_en_dark", lang = AppLang.en) { AdhkarSessionScreen(Route("adhkar_session", "sabah")) }
        Shots.shot(rule, "content_adhkar_masa_en_light", dark = false, lang = AppLang.en) { AdhkarSessionScreen(Route("adhkar_session", "masa")) }
        Shots.shot(rule, "content_adhkar_salah_dark") { AdhkarSessionScreen(Route("adhkar_session", "salah")) }
        Prefs.setStr("lang", "en")
        Shots.save("content_share_quran_en", ctDhikrImage(CtAdhkar.all.first { it.kind == "quran" }, AdhkarSession.sabah, Palette.byCategory))
        Shots.save("content_share_dua_en", ctDhikrImage(CtAdhkar.duas.first { it.kind == "dua" }, null, Palette.ocean))
        Prefs.setStr("lang", "ar")
        Shots.save("content_share_dua_ar", ctDhikrImage(CtAdhkar.duas.first { it.kind == "dua" }, null, Palette.emerald))
        Shots.shot(rule, "content_tasbeeh_dark") { TasbeehScreen(Route("tasbeeh")) }
        CtTasbeeh.increment(); repeat(20) { CtTasbeeh.increment() }
        Shots.shot(rule, "content_tasbeeh_en_light", dark = false, lang = AppLang.en) { TasbeehScreen(Route("tasbeeh")) }
        CtSuggest.next()
        Shots.shot(rule, "content_suggest_dark") { Box { AdhkarTab(); FakeSheet { CtSuggestSheet() } } }
        CtSuggest.cur.value = CtSuggest.pool().first { it.tasbeeh != null }
        Shots.shot(rule, "content_suggest_en_light", dark = false, lang = AppLang.en) { Box { AdhkarTab(); FakeSheet { CtSuggestSheet() } } }
    }

    @Test fun lists() {
        init()
        Shots.shot(rule, "content_duas_dark") { DuasTab() }
        Shots.shot(rule, "content_duas_search_light", dark = false) { CtDuasBody(initialQuery = "الكرب") }
        Shots.shot(rule, "content_duas_en_dark", lang = AppLang.en) { DuasTab() }
        val verses = Phrases.all.filter { it.kind == Kind.verse }
        Prefs.setIntList("favorites", listOf(Phrases.all.first { it.kind == Kind.hadith }.id, verses[3].id, Phrases.all.first { it.kind == Kind.dua }.id))
        Prefs.setStrList("adhkar.favs", listOf(CtAdhkar.duas[2].id, CtAdhkar.all.first { it.kind == "quran" }.id))
        Shots.shot(rule, "content_favorites_dark") { FavoritesScreen(Route("favorites")) }
        Shots.shot(rule, "content_favorites_en_light", dark = false, lang = AppLang.en) { FavoritesScreen(Route("favorites")) }
        Prefs.setIntList("favorites", emptyList()); Prefs.setStrList("adhkar.favs", emptyList())
        Shots.shot(rule, "content_favorites_empty_light", dark = false) { FavoritesScreen(Route("favorites")) }
        Shots.shot(rule, "content_poems_dark") { PoemsScreen(Route("poems")) }
        Shots.shot(rule, "content_poems_en_light", dark = false, lang = AppLang.en) { PoemsScreen(Route("poems")) }
        Shots.shot(rule, "content_occasions_dark") { OccasionsScreen(Route("occasions")) }
        Shots.shot(rule, "content_occasions_en_light", dark = false, lang = AppLang.en) { OccasionsScreen(Route("occasions")) }
        FileStore.delete("content/notes.json"); CtNotes.reload()
        Shots.shot(rule, "content_notes_empty_dark") { NotesScreen(Route("notes")) }
        CtNotes.add("قائمة المشتريات\nتمر، قهوة، هيل 🌿")
        CtNotes.add("أهداف الأسبوع\nختم سورة الكهف يوم الجمعة، المشي ٣٠ دقيقة يوميًا")
        CtNotes.add("فكرة\nزيارة الوالدين يوم الخميس")
        Shots.shot(rule, "content_notes_dark") { NotesScreen(Route("notes")) }
        Shots.shot(rule, "content_notes_light", dark = false) { NotesScreen(Route("notes")) }
        Shots.shot(rule, "content_note_editor_dark") { NotesScreen(Route("notes", "edit=" + CtNotes.notes[1].id)) }
        val q = CtAdhkar.all.first { it.kind == "quran" }
        Shots.shot(rule, "content_source_sheet_dark") { Box { DuasTab(); FakeSheet { CtSourceSheetContent(CtAdhkar.duas[0].detail) {} } } }
        Shots.shot(rule, "content_source_quran_light", dark = false) { Box { DuasTab(); FakeSheet { CtSourceSheetContent(q.detail) {} } } }
        Shots.shot(rule, "content_source_verse_en_dark", lang = AppLang.en) { Box { PoemsScreen(Route("poems")); FakeSheet { CtSourceSheetContent(verses[0].sourceDetail) {} } } }
        Shots.shot(rule, "content_sources_dark") { SourcesScreen(Route("sources")) }
        Shots.shot(rule, "content_sources_en_light", dark = false, lang = AppLang.en) { SourcesScreen(Route("sources")) }
    }
}
