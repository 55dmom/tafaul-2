package com.alsalmi.tafaul

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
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

/** v4.9.9: «اسم اليوم» · share card · «احفظها» · «حديث اليوم» · «وضع الجمعة» · Qibla look — logic, shots, demo frames. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class Asma61Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val riyadh = PLoc("الرياض", 24.7136, 46.6753, "Asia/Riyadh")
    private fun at(s: String): Long = java.time.LocalDateTime.parse(s).atZone(java.time.ZoneId.of("Asia/Riyadh")).toInstant().toEpochMilli()
    private fun setup() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Riyadh"))
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        PStore.location = riyadh; PStore.method = PMethod.ummAlQura
    }

    @Test fun logic() {
        setup()
        val s = AsmaData.bundled()!!
        assertEquals(2, s.version); assertEquals("2026-11-02", s.dayAnchor); assertEquals(8, s.notifHour)
        assertTrue(s.groups.size > 10)
        // name of the day: «الله» on the anchor date, then in order, cycling after 99
        assertEquals(0, AsmaDay.index(s, at("2026-11-02T08:00")))
        assertEquals(1, AsmaDay.index(s, at("2026-11-03T00:01")))
        assertEquals(98, AsmaDay.index(s, at("2027-02-08T12:00")))
        assertEquals(0, AsmaDay.index(s, at("2027-02-09T12:00")))
        assertEquals(98, AsmaDay.index(s, at("2026-11-01T23:59")))
        for (l in listOf("ar", "en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh"))
            for (k in listOf("day_title", "share", "share_story", "share_square", "share_pick", "share_from", "quiz", "quiz_q_name", "quiz_q_meaning", "quiz_mastered", "quiz_streak",
                    "quiz_round", "quiz_correct", "quiz_wrong", "quiz_result", "quiz_again", "quiz_back", "notif_day", "widget_desc")) assertTrue("$l $k", s.ui(k, l).isNotBlank() && s.ui[l]?.get(k) != null)
        // quiz: 4 distinct options, the answer among them, never two look-alikes
        AsmaQuiz.rnd = java.util.Random(7)
        val lv = IntArray(99)
        repeat(600) { i ->
            val q = AsmaQuiz.next(s, lv, emptyList(), i % 2 == 1, if (i % 3 == 0) "ar" else "en")
            assertEquals(4, q.options.size); assertEquals(4, q.options.toSet().size); assertTrue(q.answer in q.options)
            for (a in q.options) for (b in q.options) if (a != b) assertTrue("${s.names[a].plain}/${s.names[b].plain}", !AsmaQuiz.confusable(s, a, b))
        }
        Prefs.remove("asma.q.lv"); Prefs.remove("asma.q.day")
        val q = AsmaQuiz.next(s, AsmaQuiz.levels(), emptyList(), false, "ar")
        assertTrue(AsmaQuiz.answer(q, q.answer)); assertTrue(AsmaQuiz.answer(q, q.answer))
        assertEquals(1, AsmaQuiz.mastered()); assertEquals(1, AsmaQuiz.streak())
        assertTrue(!AsmaQuiz.answer(q, q.options.first { it != q.answer })); assertEquals(0, AsmaQuiz.mastered())
        // the share card: story + square at full size
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val st = CardShare.render(ctx, CardShare.forName(s, s.names[2], "ar"), null, false); assertEquals(1080, st.width); assertEquals(1920, st.height)
        val sq = CardShare.render(ctx, CardShare.forName(s, s.names[2], "en"), null, true); assertEquals(1080, sq.height)
        // hadith of the day (bundled, Bukhari / Muslim only)
        HadithData.bundled()?.let { h ->
            assertTrue(h.items.size >= 60)
            h.items.forEachIndexed { i, it -> assertEquals(i + 1, it.n); assertTrue(it.refAr.contains("البخاري") || it.refAr.contains("مسلم")) }
            for (l in listOf("en", "id", "es", "fr", "pt", "ru", "hi", "bn", "ur", "zh")) h.items.forEach { assertTrue("${it.n} $l", it.meaningFor(l).isNotBlank()) }
        }
        // Friday: the last hour before Maghrib from the app's prayer times
        assertTrue(FridayMode.isFriday(at("2026-11-06T10:00"))); assertTrue(!FridayMode.isFriday(at("2026-11-05T10:00")))
        val w = FridayMode.lastHour(at("2026-11-06T10:00"))!!
        assertEquals(3_600_000L, w.second - w.first)
        // widget kind present + drawn
        val out = WKinds.draw(WKind.asmaDay, 170f, 170f, 3f, at("2026-11-02T09:00"))
        assertEquals("asma", out.route); assertEquals("day", out.routeArg)
    }

    /** Robolectric can't capture ModalBottomSheet windows: the chooser is drawn in place with the sheet's colours (as QuranTest.SheetMock). */
    @Composable private fun ChooserMock(on: Boolean, under: @Composable () -> Unit) {
        val t = tt()
        val p by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.tween(380), label = "mock")
        Box(Modifier.fillMaxSize()) {
            under()
            if (p > 0f) {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f * p)))
                val last = CardShare.last
                val d = AsmaData.get(); val lang = AsmaData.lang()
                if (last != null) Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
                    .graphicsLayer { translationY = (1f - p) * 900f }
                    .background(if (t.dark) androidx.compose.ui.graphics.Color(0xFF15191F) else androidx.compose.ui.graphics.Color(0xFFF7F7F9), androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 40.dp)) {
                    CardShareChooser(last.first, last.second, d.ui("share_pick", lang), d.ui("share_story", lang), d.ui("share_square", lang))
                }
            }
        }
    }

    @Composable private fun Cards() {
        ThemedBackground { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 60.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FridayCard(); AsmaDayCard(); HadithDayCard()
        } }
    }

    @Test fun shots() {
        setup()
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        setup()
        AsmaUi.testInsetsDp = 47 to 34
        TsbUi.testPosterOnly = true
        FridayMode.testNow = at("2026-11-06T16:35")
        val d = Shots.dir
        // cards (home)
        for ((i, lang) in listOf(AppLang.ar, AppLang.en, AppLang.ur, AppLang.zh).withIndex()) Shots.shot(rule, "v61_cards_${lang.code}", dark = i != 1, lang = lang) { key(10 + i) { Cards() } }
        Shots.shot(rule, "v61_home_ar", dark = true, lang = AppLang.ar) { key(20) { HomeScreen() } }
        // Asma screen with the new buttons; quiz
        Prefs.setInt("asma.idx", 5); Prefs.setBool("asma.done", false)
        Shots.shot(rule, "v61_asma_ar", dark = true, lang = AppLang.ar) { key(30) { AsmaScreen(Route("asma")) } }
        Shots.shot(rule, "v61_asma_en", dark = true, lang = AppLang.en) { key(31) { AsmaScreen(Route("asma")) } }
        AsmaQuiz.rnd = java.util.Random(3)
        for ((i, lang) in listOf(AppLang.ar, AppLang.en, AppLang.fr, AppLang.ur, AppLang.hi).withIndex()) Shots.shot(rule, "v61_quiz_${lang.code}", dark = true, lang = lang) { key(40 + i) { AsmaScreen(Route("asma", "quiz")) } }
        // share chooser (sheet, drawn in place) + the two images
        rule.runOnUiThread { val s = AsmaData.get(); CardShare.pick(rule.activity, CardShare.forName(s, s.names[5], "ar"), null); Sheets.close() }
        Shots.shot(rule, "v61_share_sheet_ar", dark = true, lang = AppLang.ar) { key(50) { ChooserMock(true) { AsmaScreen(Route("asma")) } } }
        CardShare.last?.let { (a, b) -> Shots.save("v61_share_story_ar", a); Shots.save("v61_share_square_ar", b) }
        val ctx = rule.activity
        val s = AsmaData.get()
        val poster = CardShare.poster(ctx, null)
        for ((n, lang) in listOf(1 to "ar", 30 to "en", 47 to "id", 82 to "ur", 19 to "zh")) {
            Prefs.setStr("lang", if (lang == "zh") "zh-Hans" else lang)
            Shots.save("v61_sharecard_${n}_${lang}_story", CardShare.render(ctx, CardShare.forName(s, s.names[n], lang), poster, false))
            Shots.save("v61_sharecard_${n}_${lang}_square", CardShare.render(ctx, CardShare.forName(s, s.names[n], lang), poster, true))
        }
        HadithData.get()?.let { h -> for (lang in listOf("ar", "en")) { Prefs.setStr("lang", lang); val it = HadithData.today(at("2026-11-02T09:00"))!!
            Shots.save("v61_hadithcard_${lang}_story", CardShare.render(ctx, CardShare.forHadith(h, it, lang), poster, false))
            Shots.save("v61_hadithcard_${lang}_square", CardShare.render(ctx, CardShare.forHadith(h, it, lang), poster, true)) } }
        // widgets: small 2×2, medium 4×2, strip 4×1, tiny — dark + light, ar + en
        for (lang in listOf("ar", "en")) { Prefs.setStr("lang", lang); for (dark in listOf(true, false)) {
            for ((nm, wh) in listOf("small" to (170f to 170f), "medium" to (340f to 170f), "strip" to (300f to 76f), "tiny" to (76f to 76f)))
                Shots.save("v61_widget_${lang}_${if (dark) "dark" else "light"}_$nm", WKinds.draw(WKind.asmaDay, wh.first, wh.second, 3f, at("2026-11-04T09:00"), dark).bitmap)
        } }
        Prefs.setStr("lang", "ar")
        Shots.save("widgets_prev_asmaday", WKinds.draw(WKind.asmaDay, 170f, 170f, 2f, at("2026-11-02T09:00"), true).bitmap)
        // Qibla: searching + aligned, ar + en
        val b = PQibla.bearing(riyadh.latitude, riyadh.longitude).toFloat()
        Shots.shot(rule, "v61_qibla_ar", dark = true, lang = AppLang.ar) { key(60) { QiblaStyled(fakeHeading = b - 52f) } }
        Shots.shot(rule, "v61_qibla_ar_aligned", dark = true, lang = AppLang.ar) { key(61) { QiblaStyled(fakeHeading = b - 1f) } }
        Shots.shot(rule, "v61_qibla_en", dark = true, lang = AppLang.en) { key(62) { QiblaStyled(fakeHeading = b + 40f) } }
        // reminders screen with the new rows
        Shots.shot(rule, "v61_reminders_ar", dark = true, lang = AppLang.ar) { key(70) { RemindersMain() } }
        AsmaUi.testInsetsDp = null; TsbUi.testPosterOnly = false; FridayMode.testNow = null
    }

    /** 30 fps frames for the demo: quiz (4 answers), share (sheet), qibla (turning to alignment). */
    @Test fun frames() {
        setup()
        rule.mainClock.autoAdvance = false
        val holder = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { holder.value?.let { c -> Shots.Frame(true, c) } }
        setup()
        AsmaUi.testInsetsDp = 47 to 34
        TsbUi.testPosterOnly = true
        val out = File(System.getProperty("asma.frames") ?: "/tmp/asma61/frames").apply { mkdirs() }
        val only = System.getProperty("asma.seg") ?: "QSK"
        val heading = mutableFloatStateOf(0f)
        val sheetOn = mutableStateOf(false)
        val b = PQibla.bearing(riyadh.latitude, riyadh.longitude).toFloat()
        data class Seg(val name: String, val frames: Int, val content: @Composable () -> Unit, val ev: (Int) -> Unit)
        val segs = listOf(
            Seg("Q", 300, { AsmaScreen(Route("asma", "quiz")) }) { f ->
                // answer at 40 (right), 110 (right), 180 (wrong), 260 (right)
                when (f) {
                    40, 110, 260 -> AsmaUi.quizHook?.invoke(AsmaUi.quizAnswerIndex?.invoke() ?: 0)
                    180 -> AsmaUi.quizHook?.invoke(((AsmaUi.quizAnswerIndex?.invoke() ?: 0) + 1) % 4)
                }
            },
            Seg("S", 150, { ChooserMock(sheetOn.value) { AsmaScreen(Route("asma")) } }) { f ->
                if (f == 30) { val s = AsmaData.get(); CardShare.pick(rule.activity, CardShare.forName(s, s.names[AsmaUi.idx], "ar"), null); Sheets.close(); sheetOn.value = true }
            },
            Seg("K", 180, { QiblaStyled(fakeHeading = heading.floatValue) }) { f ->
                val p = (f / 120f).coerceIn(0f, 1f); val e = 1f - (1f - p) * (1f - p) * (1f - p)
                heading.floatValue = (b - 75f) + 74.5f * e
            },
        )
        for (s in segs.filter { it.name in only }) {
            Prefs.setInt("asma.idx", 5); Prefs.setBool("asma.done", false); Prefs.setStr("lang", "ar"); Prefs.setStr("appearance", "dark")
            AsmaQuiz.rnd = java.util.Random(11)
            holder.value = null; repeat(3) { rule.mainClock.advanceTimeByFrame() }
            if (s.name == "K") heading.floatValue = b - 75f
            sheetOn.value = false
            holder.value = { key(s.name) { s.content() } }
            repeat(20) { rule.mainClock.advanceTimeBy(33) }
            for (f in 0 until s.frames) {
                rule.runOnUiThread { s.ev(f) }
                rule.mainClock.advanceTimeBy(33)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(33))
                val bm = grab(0.6f)
                File(out, "${s.name}_%04d.png".format(f)).outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bm.recycle(); if (f % 15 == 0) { System.gc(); System.runFinalization() }
            }
            rule.runOnUiThread { Sheets.close() }
        }
        AsmaUi.testInsetsDp = null; TsbUi.testPosterOnly = false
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
