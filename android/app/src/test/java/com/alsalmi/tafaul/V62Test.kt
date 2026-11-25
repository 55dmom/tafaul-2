package com.alsalmi.tafaul

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.ui.unit.dp

/** v5.0 (vc62): recitation, kids mode, wird, memorisation mode, tasbeeh widget, «الدال على الخير» — logic, shots, demo frames. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class V62Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun at(s: String): Long = java.time.LocalDateTime.parse(s).atZone(java.time.ZoneId.of("Asia/Riyadh")).toInstant().toEpochMilli()
    private fun setup() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Riyadh"))
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(MushafData.load())
        RecitePlayer.testNoAudio = true
    }

    @Test fun logic() {
        setup()
        // Qur'an file untouched
        val bytes = App.ctx.assets.open("quran-uthmani.txt").use { it.readBytes() }
        assertEquals(Mushaf.expectedSHA256, MushafData.sha256(bytes))
        // bundled recitation: every ayah of the bundled surahs is in the assets, nothing else
        val names = App.ctx.assets.list("recite")!!.toSet()
        var n = 0
        for (s in Recite.bundled) for (a in 1..Recite.ayas(s)) { assertTrue("${Recite.key(s, a)}", "${Recite.key(s, a)}.webm" in names); n++ }
        assertEquals(794, n); assertEquals(794, names.size)
        assertTrue(Recite.available(112)); assertFalse(Recite.available(2))
        assertEquals("https://cdn.islamic.network/quran/audio/64/ar.alafasy/8.mp3", Recite.url(2, 1))
        assertEquals("https://cdn.islamic.network/quran/audio/64/ar.alafasy/6236.mp3", Recite.url(114, 6))
        // player flow (no audio): basmala → ayah 1 → … → continue to next surah; repeat; download needed
        Prefs.remove("recite.repeat"); Prefs.remove("recite.next")
        RecitePlayer.play(MushafData.global(113, 1))
        assertEquals(MushafData.global(113, 1), RecitePlayer.cur.value); assertTrue(RecitePlayer.inBasmala.value)
        RecitePlayer.testDone(3000); assertFalse(RecitePlayer.inBasmala.value)
        repeat(5) { RecitePlayer.testDone(3000) }
        assertEquals(MushafData.global(114, 1), RecitePlayer.cur.value)
        RecitePlayer.repeatAyah = true; RecitePlayer.testDone(3000); RecitePlayer.testDone(3000)
        assertEquals(MushafData.global(114, 1), RecitePlayer.cur.value); RecitePlayer.repeatAyah = false
        RecitePlayer.stop()
        RecitePlayer.play(MushafData.global(2, 255)); assertEquals(2, RecitePlayer.needs.value); assertEquals(null, RecitePlayer.cur.value)
        RecitePlayer.stop()
        // al-Fatiha: no extra basmala
        RecitePlayer.play(MushafData.global(1, 1)); assertFalse(RecitePlayer.inBasmala.value); RecitePlayer.stop()
        // hifz matching
        val ikhlas = MushafData.surahRange(112).toList()
        val ses = HifzSession(ikhlas)
        assertEquals(15, ses.total)
        ses.speech("قل هو الله أحد", false); assertEquals(4, ses.pos)
        ses.speech("قل هو الله أحد الله الصمد", true); assertEquals(6, ses.pos)
        ses.speech("لم يلد ولم يولد", true); assertEquals(10, ses.pos)
        ses.speech("كلام لا علاقة له", true); assertEquals(10, ses.pos)
        ses.reveal(); assertEquals(2, ses.state[10]); assertEquals(11, ses.pos)
        ses.speech("له كفوا أحد", true); assertTrue(ses.done); assertEquals(3, ses.state[11]); assertEquals(13, ses.recited)
        val fat = HifzSession(MushafData.surahRange(1).toList())
        fat.speech("بسم الله الرحمن الرحيم الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين", true); assertEquals(13, fat.pos)
        fat.speech("اياك نعبد واياك نستعين اهدنا الصراط المستقيم", true); assertEquals(20, fat.pos)
        // a skipped word is passed only with two confirming words
        val kafirun = HifzSession(MushafData.surahRange(109).toList())
        kafirun.speech("قل يا أيها الكافرون", true)
        assertEquals(3, kafirun.pos)
        kafirun.speech("أعبد ما تعبدون", true)   // «لا» swallowed by the recogniser: still passes
        assertEquals(7, kafirun.pos)
        assertTrue(HifzMatch.same("الصلاة", "ٱلصَّلَوٰةَ")); assertTrue(HifzMatch.same("يا أيها", "يَـٰٓأَيُّهَا") || HifzMatch.advance(listOf("يَـٰٓأَيُّهَا"), 0, listOf("يا", "أيها")).pos == 1)
        assertFalse(HifzMatch.same("السماء", "الأرض"))
        // wird
        Prefs.remove("wird.set"); Prefs.remove("wird.met"); Prefs.remove("wird.streak"); Prefs.remove("wird.day")
        Wird.start(3, 50); assertTrue(Wird.isSet); assertEquals(50, Wird.pos); assertEquals(202, Wird.daysToKhatma(3))
        Wird.onPage(51, 50); Wird.onPage(52, 51); assertEquals(2, Wird.readToday()); assertFalse(Wird.metToday())
        Wird.onPage(51, 52); assertEquals(2, Wird.readToday())
        Wird.onPage(52, 51); Wird.onPage(53, 52); assertEquals(3, Wird.readToday()); assertTrue(Wird.metToday()); assertEquals(1, Wird.streak); assertEquals(53, Wird.pos)
        assertTrue(Reminders.has(Wird.NOTIF_ID) || !App.ready)
        // kids
        Prefs.remove("kids.total"); Prefs.remove("kids.st.112")
        repeat(4) { Kids.award(112) }; assertEquals(3, Kids.stars(112)); assertEquals(4, Kids.total)
        for (id in Kids.adhkar) assertTrue(id, Kids.dhikr(id) != null)
        // dal
        assertEquals("ABC234", Dal.parse("tafaul-ref:ABC234"))
        assertEquals("K7QM2X", Dal.parse("https://tafaul-api.sites.tab.bot/r/K7QM2X"))
        assertEquals(null, Dal.parse("tafaul-ref:ABC10O"))
        // tasbeeh widget: a tap from the widget counts in the app counter
        Prefs.setInt("tsb.count", 31); Prefs.setInt("tsb.total", 100); Prefs.setInt("tsb.rounds", 2); Prefs.setInt("tsb.target", 33)
        TsbWidget.inc(App.ctx); assertEquals(32, CtTasbeeh.count); assertEquals(101, CtTasbeeh.total)
        TsbWidget.inc(App.ctx); assertEquals(0, CtTasbeeh.count); assertEquals(3, CtTasbeeh.rounds); assertEquals(102, CtTasbeeh.total)
        val bm = TsbWidget.draw(170f, 170f, 3f, true); assertEquals(510, bm.width)
        // «زاد اليوم»: the two day cards left the home screen; one tile opens them
        assertFalse("asma_day" in HomeLayout.cardIds); assertFalse("hadith_day" in HomeLayout.cardIds)
        assertTrue(HomeLayout.builtin("zad") != null)
        for (code in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh-Hans")) assertTrue(code, Lang.table(code)[Zad.TITLE]?.isNotBlank() == true)
        // strings: every new key has all 10 translations
        val keys = File("src/main/java/com/alsalmi/tafaul").walk().filter { it.name.endsWith("62.kt") }.flatMap { f -> Regex("\\bL\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        for (code in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh-Hans")) {
            val tb = Lang.table(code)
            for (k in keys) assertTrue("$code: $k", tb[k.replace("\\\"", "\"")]?.isNotBlank() == true)
        }
    }

    @Composable private fun WidgetHome(count: Int) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {}
    }

    @Test fun shots() {
        setup()
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        setup()
        // Mushaf (paged) while reading al-Mulk ayah 3, with the player bar
        Prefs.setBool("mushaf.paged", true)
        RecitePlayer.play(MushafData.global(67, 3))
        Shots.shot(rule, "v62_mushaf_play_ar", dark = false, lang = AppLang.ar) { key(1) { MushafReader(MushafRange(false, 67, focus = MushafData.global(67, 3))) } }
        Shots.shot(rule, "v62_mushaf_play_en", dark = true, lang = AppLang.en) { key(2) { MushafReader(MushafRange(false, 67, focus = MushafData.global(67, 3))); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.play(MushafData.global(67, 3)) } } }
        RecitePlayer.stop()
        Shots.shot(rule, "v62_mushaf_needs_ar", dark = true, lang = AppLang.ar) { key(3) { MushafReader(MushafRange(false, 2, focus = MushafData.global(2, 255))); androidx.compose.runtime.LaunchedEffect(Unit) { RecitePlayer.play(MushafData.global(2, 255)) } } }
        RecitePlayer.stop()
        Shots.shot(rule, "v62_recite_dl_ar", dark = true, lang = AppLang.ar) { key(4) { ReciteDownloadsScreen() } }
        // kids
        Prefs.setInt("kids.total", 7); Prefs.setInt("kids.st.112", 2); Prefs.setInt("kids.st.1", 3); Prefs.setInt("kids.st.114", 1)
        Shots.shot(rule, "v62_kids_home_ar", dark = false, lang = AppLang.ar) { key(10) { KidsScreen(Route("kids")) } }
        Shots.shot(rule, "v62_kids_home_en", dark = false, lang = AppLang.en) { key(11) { KidsScreen(Route("kids")) } }
        Shots.shot(rule, "v62_kids_lesson_ar", dark = false, lang = AppLang.ar) { key(12) { KidsScreen(Route("kids", "s=112")) } }
        Shots.shot(rule, "v62_kids_adhkar_ar", dark = false, lang = AppLang.ar) { key(13) { KidsScreen(Route("kids", "adhkar")) } }
        Shots.shot(rule, "v62_kids_adhkar_fr", dark = false, lang = AppLang.fr) { key(14) { KidsScreen(Route("kids", "adhkar")) } }
        // wird
        Prefs.remove("wird.set")
        Shots.shot(rule, "v62_wird_setup_ar", dark = true, lang = AppLang.ar) { key(20) { WirdScreen(Route("wird")) } }
        Wird.start(4, 562); Wird.markRead(562); Wird.markRead(563)
        Shots.shot(rule, "v62_wird_ar", dark = true, lang = AppLang.ar) { key(21) { WirdScreen(Route("wird")) } }
        Shots.shot(rule, "v62_wird_ur", dark = true, lang = AppLang.ur) { key(22) { WirdScreen(Route("wird")) } }
        Shots.shot(rule, "v62_home_ar", dark = true, lang = AppLang.ar) { key(23) { HomeScreen() } }
        TsbUi.testNoBackground = true   // the scene video is a TextureView (no hardware renderer under Robolectric)
        Shots.shot(rule, "v62_zad_ar", dark = true, lang = AppLang.ar) { key(24) { ZadScreen(Route("zad")) } }
        Shots.shot(rule, "v62_zad_en", dark = false, lang = AppLang.en) { key(25) { ZadScreen(Route("zad")) } }
        TsbUi.testNoBackground = false
        Shots.shot(rule, "v62_grid_ar", dark = true, lang = AppLang.ar) { key(26) { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 18.dp)) { FeatureGrid() } } }
        // hifz
        HifzSpeech.testAvailable = true
        val ses = HifzSession(MushafData.surahRange(67).toList().take(5)); ses.speech("تبارك الذي بيده الملك وهو على كل شيء قدير الذي خلق الموت", true); ses.reveal()
        HifzUi.testSession = ses
        Shots.shot(rule, "v62_hifz_ar", dark = true, lang = AppLang.ar) { key(30) { HifzRun(MushafData.surahRange(67).toList().take(5), L("سورة {0}", Mushaf.surahName(67)), null) } }
        HifzSpeech.testAvailable = false
        Shots.shot(rule, "v62_hifz_nospeech_en", dark = false, lang = AppLang.en) { key(31) { HifzRun(MushafData.surahRange(67).toList().take(5), "Al-Mulk", null) } }
        HifzUi.testSession = null; HifzSpeech.testAvailable = null
        Shots.shot(rule, "v62_hifz_pick_ar", dark = true, lang = AppLang.ar) { key(32) { HifzScreen(Route("hifz")) } }
        // dal
        Prefs.setStr("dal.code", "K7QM2X"); Prefs.setInt("dal.opens", 12); Prefs.setInt("dal.installs", 4)
        Shots.shot(rule, "v62_dal_ar", dark = true, lang = AppLang.ar) { key(40) { DalScreen(Route("dal")) } }
        Shots.shot(rule, "v62_dal_en", dark = false, lang = AppLang.en) { key(41) { DalScreen(Route("dal")) } }
        // widget bitmaps
        Prefs.setInt("tsb.target", 33); Prefs.setInt("tsb.sel", 0)
        for (lang in listOf("ar", "en")) for (dark in listOf(true, false)) {
            Prefs.setStr("lang", lang); Prefs.setInt("tsb.count", 21); Prefs.setInt("tsb.rounds", 3)
            for ((nm, wh) in listOf("small" to (170f to 170f), "medium" to (340f to 170f), "tiny" to (76f to 76f)))
                Shots.save("v62_widget_${lang}_${if (dark) "dark" else "light"}_$nm", TsbWidget.draw(wh.first, wh.second, 3f, dark))
        }
        Prefs.setStr("lang", "ar"); Prefs.setInt("tsb.count", 12)
        Shots.save("widgets_prev_tasbeeh", TsbWidget.draw(170f, 170f, 2f, true))
        for (c in 0..6) { Prefs.setInt("tsb.count", 27 + c); Shots.save("v62_wframe_%02d".format(c), TsbWidget.draw(170f, 170f, 3f, true, cornerLeft = false)) }
        Prefs.setInt("tsb.count", 0); Prefs.setLong("tsb.w.done", System.currentTimeMillis()); Shots.save("v62_wframe_done", TsbWidget.draw(170f, 170f, 3f, true, cornerLeft = false))
    }

    /** 30 fps frames for the demo: M = Mushaf playback, K = kids teaching, W = wird setup, H = hifz, D = dal. */
    @Test fun frames() {
        setup()
        rule.mainClock.autoAdvance = false
        val holder = mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { holder.value?.let { c -> Shots.Frame(System.getProperty("v62.dark") != "0", c) } }
        setup()
        val out = File(System.getProperty("v62.frames") ?: "/tmp/v62/frames").apply { mkdirs() }
        val only = System.getProperty("v62.seg") ?: "MKWHD"
        // ayah timings (ms) passed in from the real recordings: "112001:3600,112002:..."
        val dur = (System.getProperty("v62.dur") ?: "").split(',').filter { it.contains(':') }.associate { it.substringBefore(':') to it.substringAfter(':').toLong() }
        fun d(s: Int, a: Int) = dur[Recite.key(s, a)] ?: 3000L
        val ses = mutableStateOf<HifzSession?>(null)
        data class Seg(val name: String, val frames: Int, val dark: Boolean, val content: @Composable () -> Unit, val ev: (Int) -> Unit)
        // M: al-Ikhlas page reading — basmala, 4 ayat
        val mT = ArrayList<Pair<Int, () -> Unit>>()
        run {
            var t = 15
            mT += t to { RecitePlayer.play(MushafData.global(112, 1)) }
            t += (d(1, 1) / 33.3).toInt(); mT += t to { RecitePlayer.testDone(d(1, 1)) }
            for (a in 1..4) { t += (d(112, a) / 33.3).toInt(); mT += t to { RecitePlayer.testDone(d(112, a)) } }
        }
        val mFrames = mT.last().first + 20
        // K: kids lesson 112, teaching ayah 1 → turn → ayah 2 → turn
        val kT = ArrayList<Pair<Int, () -> Unit>>()
        run {
            var t = 20
            kT += t to { KidsTest.teach?.invoke() }
            t += (d(1, 1) / 33.3).toInt(); kT += t to { RecitePlayer.testDone(d(1, 1)) }
            t += (d(112, 1) / 33.3).toInt(); kT += t to { RecitePlayer.testDone(d(112, 1)) }
            t += ((d(112, 1) + 1200).coerceIn(2500, 14000) / 33.3).toInt() + 2
            t += (d(112, 2) / 33.3).toInt(); kT += t to { RecitePlayer.testDone(d(112, 2)) }
        }
        val kFrames = kT.last().first + 75
        val segs = listOf(
            Seg("M", mFrames, false, { MushafReader(MushafRange(false, 112)) }) { f -> mT.filter { it.first == f }.forEach { it.second() } },
            Seg("K", kFrames, false, { KidsScreen(Route("kids", "s=112")) }) { f -> kT.filter { it.first == f }.forEach { it.second() } },
            Seg("W", 150, true, { WirdScreen(Route("wird")) }) { f ->
                when (f) { 25 -> WirdTest.pick?.invoke(4); 60 -> Wird.start(4, 562); 85 -> Wird.markRead(562); 105 -> Wird.markRead(563); 125 -> Wird.markRead(564) }
            },
            Seg("H", 210, true, { ses.value?.let { s -> key(s) { HifzUi.testSession = s; HifzRun(s.ids, L("سورة {0}", Mushaf.surahName(112)), null) } } }) { f ->
                val s = ses.value ?: return@Seg
                when (f) { 30 -> s.speech("قل", false); 45 -> s.speech("قل هو", false); 60 -> s.speech("قل هو الله", false); 75 -> s.speech("قل هو الله أحد", true)
                    100 -> s.speech("الله الصمد", true); 125 -> s.speech("لم يلد", false); 140 -> s.speech("لم يلد ولم يولد", true); 165 -> s.reveal(); 185 -> s.speech("له كفوا أحد", true) }
            },
            Seg("D", 90, true, { DalScreen(Route("dal")) }) { },
        )
        for (s in segs.filter { it.name in only }) {
            Prefs.setStr("lang", "ar"); Prefs.setStr("appearance", if (s.dark) "dark" else "light"); Prefs.setBool("mushaf.paged", true)
            RecitePlayer.stop(); Prefs.remove("recite.repeat")
            if (s.name == "W") { Prefs.remove("wird.set"); Prefs.remove("wird.day"); Prefs.setInt("wird.pages", 2) }
            if (s.name == "H") { HifzSpeech.testAvailable = true; HifzUi.testListening = true; ses.value = HifzSession(MushafData.surahRange(112).toList()) }
            if (s.name == "D") { Prefs.setStr("dal.code", "K7QM2X"); Prefs.setInt("dal.opens", 12); Prefs.setInt("dal.installs", 4) }
            if (s.name == "K") { Prefs.setInt("kids.total", 7); Prefs.setInt("kids.st.112", 2) }
            System.setProperty("v62.dark", if (s.dark) "1" else "0")
            holder.value = null; repeat(3) { rule.mainClock.advanceTimeByFrame() }
            holder.value = { key(s.name) { s.content() } }
            repeat(20) { rule.mainClock.advanceTimeBy(33) }
            for (f in 0 until s.frames) {
                rule.runOnUiThread { s.ev(f) }
                rule.mainClock.advanceTimeBy(33)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(33))
                val bm = grab(0.6f)
                File(out, "${s.name}_%04d.jpg".format(f)).outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                bm.recycle(); if (f % 15 == 0) { System.gc(); System.runFinalization() }
            }
            HifzUi.testListening = null; HifzSpeech.testAvailable = null; HifzUi.testSession = null
            RecitePlayer.stop()
        }
        File(out, "timings.txt").writeText("M " + mT.joinToString(" ") { it.first.toString() } + "\nK " + kT.joinToString(" ") { it.first.toString() } + "\n")
    }
    private fun grab(scale: Float): Bitmap {
        var b: Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val full = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
            b = Bitmap.createScaledBitmap(full, (v.width * scale).toInt() / 2 * 2, (v.height * scale).toInt() / 2 * 2, true); full.recycle()
        }
        return b!!
    }
}
