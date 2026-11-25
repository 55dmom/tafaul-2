package com.alsalmi.tafaul

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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

/** v4.9.7 «أسماء الله الحسنى»: data, tile placement, screenshots ×11 languages, 30 fps frames for the demo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class Asma59Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val langs = listOf(AppLang.ar, AppLang.en, AppLang.id, AppLang.es, AppLang.fr, AppLang.pt, AppLang.ru, AppLang.hi, AppLang.bn, AppLang.ur, AppLang.zh)

    @Test fun logic() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val s = AsmaData.bundled()!!
        assertEquals(99, s.names.size)
        s.names.forEachIndexed { i, n -> assertEquals(i + 1, n.n); assertTrue(n.ar.isNotBlank() && n.plain.isNotBlank() && n.tr.isNotBlank()) }
        for (l in langs) {
            val c = l.code.substringBefore('-')
            for (n in s.names) assertTrue("meaning ${n.n} $c", n.meaningFor(c).isNotBlank())
            for (k in listOf("title", "tap_hint", "done_title", "restart")) assertTrue("ui $k $c", s.ui(k, c).isNotBlank())
            if (c != "ar") assertTrue("done_sub $c", s.ui("done_sub", c).isNotBlank())
        }
        assertTrue(s.hadithAr.isNotBlank() && s.hadithRef.isNotBlank())
        assertEquals("الله", s.names[0].plain); assertEquals("الرحمن", s.names[1].plain); assertEquals("الصبور", s.names[98].plain)
        assertTrue(s.names.none { it.plain == "الأحد" })   // the Tirmidhi 3507 text: «الواحد الصمد»
        // the server copy must validate the same way; a broken one is refused
        assertTrue(AsmaData.parse("{\"names\":[]}") == null)
        // needle easing: starts at 0, ends exactly at 1, small settle only
        assertEquals(0.0, AsmaFlow.ease(0.0), 1e-9); assertEquals(1.0, AsmaFlow.ease(1.0), 1e-9)
        var mx = 0.0; var p = 0.0; while (p <= 1.0) { mx = maxOf(mx, AsmaFlow.ease(p)); p += 0.01 }; assertTrue(mx < 1.08)
        val f = AsmaFlow(); f.jump(3.0); f.go(4.0, 10.0); assertEquals(3.0, f.pos(10.0), 1e-9); assertEquals(4.0, f.pos(11.0), 1e-9)
        // tile: built in, right after «المسبحة», also when the dashboard's home_order does not list it
        val av = HomeLayout.available()
        assertTrue(av.indexOf("asma") == av.indexOf("tasbeeh") + 1)
        val m = HomeLayout.merge(listOf("prayer", "tasbeeh", "qibla"), listOf("prayer", "tasbeeh", "asma", "qibla"))
        assertEquals(listOf("prayer", "tasbeeh", "asma", "qibla"), m)
        assertTrue(L("أسماء الله الحسنى").isNotBlank())
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        AsmaUi.testInsetsDp = 47 to 34
        TsbUi.testPosterOnly = true   // the scene's poster stands in for its video (Robolectric draws no TextureView)
        langs.forEachIndexed { i, lang ->
            Prefs.setInt("asma.idx", if (i == 0) 0 else 17 + i * 7); Prefs.setBool("asma.done", false)
            Shots.shot(rule, "asma_${lang.code}", dark = true, lang = lang) { key(i) { AsmaScreen(Route("asma")) } }
        }
        Prefs.setInt("asma.idx", 98); Prefs.setBool("asma.done", true)
        Shots.shot(rule, "asma_done_ar", dark = true, lang = AppLang.ar) { key(100) { AsmaScreen(Route("asma")) } }
        Shots.shot(rule, "asma_done_en", dark = true, lang = AppLang.en) { key(101) { AsmaScreen(Route("asma")) } }
        Prefs.setBool("asma.done", false); Prefs.setInt("asma.idx", 0)
        // home grid with the new tile (dark + light)
        Shots.shot(rule, "asma_home_ar", dark = true, lang = AppLang.ar) { key(200) { HomeScreen() } }
        Shots.shot(rule, "asma_home_en_light", dark = false, lang = AppLang.en) { key(201) { HomeScreen() } }
        AsmaUi.testInsetsDp = null; TsbUi.testPosterOnly = false
    }

    /** 30 fps frames: 10 taps in Arabic, a language switch to English, 3 more taps; then the completion + restart. */
    @Test fun frames() {
        rule.mainClock.autoAdvance = false
        val holder = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { holder.value?.let { c -> Shots.Frame(true, c) } }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        rule.runOnUiThread { rule.activity.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0)) }
        TsbUi.testNoBackground = true   // UI over a transparent window, composited over the real scene video for the demo
        AsmaUi.testInsetsDp = 47 to 34
        val out = File(System.getProperty("asma.frames") ?: "/tmp/asma/frames").apply { mkdirs() }
        data class Ev(val f: Int, val what: String)
        data class Seg(val name: String, val startIdx: Int, val frames: Int, val evs: List<Ev>)
        val a = (0 until 10).map { Ev(30 + it * 34, "tap") } + Ev(30 + 10 * 34 + 6, "lang:en") + (0 until 3).map { Ev(30 + 10 * 34 + 40 + it * 34, "tap") }
        val d = (0 until 8).map { Ev(45 + it * 30, "tap") } + Ev(300, "lang:en") + listOf(Ev(330, "tap"), Ev(362, "tap"))
        val plan = listOf(
            Seg("D", 0, 400, d),
            Seg("A", 0, 30 + 10 * 34 + 40 + 3 * 34 + 30, a),
            Seg("C", 96, 200, listOf(Ev(20, "tap"), Ev(54, "tap"), Ev(88, "tap"), Ev(160, "tap"))))
        val only = System.getProperty("asma.seg") ?: "D"
        for (s in plan.filter { it.name in only }) {
            Prefs.setInt("asma.idx", s.startIdx); Prefs.setBool("asma.done", false)
            Prefs.setStr("lang", "ar"); Prefs.setStr("appearance", "dark")
            holder.value = null; repeat(3) { rule.mainClock.advanceTimeByFrame() }
            holder.value = { key(s.name) { AsmaScreen(Route("asma")) } }
            repeat(20) { rule.mainClock.advanceTimeBy(33) }
            for (f in 0 until s.frames) {
                for (e in s.evs.filter { it.f == f }) rule.runOnUiThread {
                    if (e.what == "tap") AsmaUi.tapHook?.invoke() else Prefs.setStr("lang", e.what.substringAfter(':'))
                }
                rule.mainClock.advanceTimeBy(33)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(33))
                val bm = grab(0.6f)
                File(out, "${s.name}_%04d.png".format(f)).outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bm.recycle(); if (f % 15 == 0) { System.gc(); System.runFinalization() }
            }
        }
        AsmaUi.testInsetsDp = null; TsbUi.testNoBackground = false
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
