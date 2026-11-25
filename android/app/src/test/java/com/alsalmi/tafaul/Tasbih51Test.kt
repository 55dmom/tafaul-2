package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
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

/** v5.1 beta 2: cinematic المسبحة (glass beads on a wave, small counter, options sheet). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class Tasbih51Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val src = File(System.getProperty("tsb.posters") ?: "/tmp/tsb2/out/bg")

    private fun seedCache(ids: List<String>) {
        val base = TsbMedia.manifestUrl.substringBeforeLast('/') + "/"
        val arr = ids.joinToString(",") { "{\"id\":\"$it\",\"video\":\"bg/$it.mp4\",\"poster\":\"bg/$it.jpg\",\"sound\":\"snd/x.m4a\"}" }
        File(TsbMedia.dir, "manifest.json").writeText("{\"version\":1,\"backgrounds\":[$arr]}")
        for (id in ids) {
            TsbMedia.local(base + "bg/$id.mp4").writeBytes(ByteArray(16))
            File(src, "$id.jpg").takeIf { it.exists() }?.copyTo(TsbMedia.local(base + "bg/$id.jpg"), overwrite = true)
        }
    }

    @Test fun logic() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertTrue(TsbMedia.manifestUrl.endsWith("/tasbih/v2/manifest.json"))
        val l = TsbMedia.parse("{\"backgrounds\":[{\"id\":\"a\",\"video\":\"bg/a.mp4\",\"poster\":\"bg/a.jpg\"},{\"id\":\"b\",\"video\":\"https://x.y/b.mp4\"},{\"id\":\"c\",\"video\":\"bg/c.mp4\",\"disabled\":true}]}")
        assertEquals(listOf("a", "b"), l.map { it.id })
        assertEquals(Backend.base + "/tasbih/v2/bg/a.mp4", l[0].video)
        repeat(200) { assertTrue(TsbMedia.pick(l, "a")!!.id == "b") }
        // bead flow: continuous, ends exactly one spacing per tap, fast taps never jump backwards
        val f = TsbFlow(); f.to = 0.0; f.from = 0.0; f.t0 = 0.0
        f.tap(10.0); assertEquals(0.0, f.phase(10.0), 1e-9); assertEquals(1.0, f.phase(10.5), 1e-9)
        f.tap(10.1); val p = f.phase(10.1); assertTrue(p > 0.5 && p < 1.0); assertEquals(2.0, f.phase(11.0), 1e-9)
        var last = -1.0; var t = 11.0
        repeat(40) { f.tap(t); var k = 0.0; while (k < 0.08) { val q = f.phase(t + k); assertTrue(q >= last - 1e-9); last = q; k += 0.004 }; t += 0.08 }
        assertEquals(5, TsbUi.translit.size)
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val ids = listOf("storm_sea", "moon_sea", "rain_clouds", "misty_mountains", "desert_night", "nebula", "aurora", "sunset_sea")
        TsbUi.testPosterOnly = true
        val langs = listOf(AppLang.ar, AppLang.en, AppLang.id, AppLang.es, AppLang.fr, AppLang.pt, AppLang.ru, AppLang.hi, AppLang.bn, AppLang.ur, AppLang.zh)
        langs.forEachIndexed { i, lang ->
            Prefs.setStr("tsb.lastbg", ids[(i + ids.size - 1) % ids.size])
            seedCache(listOf(ids[i % ids.size], ids[(i + ids.size - 1) % ids.size]))
            Prefs.setInt("tsb.sel", i % 5); Prefs.setInt("tsb.target", if (i % 3 == 2) 100 else 33); Prefs.setInt("tsb.count", 7 + i * 2)
            Prefs.setInt("tsb.total", 1234 + i); Prefs.setInt("tsb.rounds", 37)
            Shots.shot(rule, "tsb51_${lang.code}", dark = true, lang = lang) { key(i) { CtTasbeehBody51() } }
        }
        TsbUi.testPosterOnly = false
    }

    /** UI frames at 30 fps over a transparent window (composited over the real background videos for the demo). */
    @Test fun frames() {
        rule.mainClock.autoAdvance = false
        val holder = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { holder.value?.let { c -> Shots.Frame(true, c) } }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        rule.runOnUiThread { rule.activity.window.setBackgroundDrawable(ColorDrawable(0)) }
        TsbUi.testNoBackground = true
        File(Shots.dir, "seq51").apply { mkdirs() }
        // segment, lang, dhikr, target, start count, frames, tap frames
        data class Seg(val name: String, val lang: String, val sel: Int, val target: Int, val start: Int, val frames: Int, val taps: List<Int>, val stepMs: Long = 33)
        val plan = listOf(
            Seg("A", "ar", 0, 33, 21, 225, (0 until 12).map { 42 + it * 14 }),
            Seg("B", "ar", 2, 33, 4, 120, (0 until 6).map { 30 + it * 14 }),
            Seg("C", "en", 1, 100, 57, 120, (0 until 6).map { 30 + it * 14 }),
            Seg("S", "ar", 0, 33, 12, 150, listOf(80, 108, 136), 17))
        val only = System.getProperty("tsb.seg")
        for (s in plan.filter { only == null || it.name in only }) {
            Prefs.setInt("tsb.sel", s.sel); Prefs.setInt("tsb.target", s.target); Prefs.setInt("tsb.count", s.start)
            Prefs.setInt("tsb.total", 2400); Prefs.setInt("tsb.rounds", 12)
            Prefs.setStr("lang", s.lang); Prefs.setStr("appearance", "dark")
            holder.value = null; repeat(3) { rule.mainClock.advanceTimeByFrame() }
            holder.value = { key(s.name) { CtTasbeehBody51() } }
            for (f in 0 until s.frames) {
                if (f in s.taps) rule.runOnUiThread { TsbUi.tapHook?.invoke() }
                rule.mainClock.advanceTimeBy(s.stepMs)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(s.stepMs))
                val bm = grabBitmap(0.5f); Shots.save("seq51/${s.name}_%04d".format(f), bm); bm.recycle(); if (f % 15 == 0) { System.gc(); System.runFinalization() }
            }
        }
        TsbUi.testNoBackground = false
    }
    private fun grabBitmap(scale: Float): Bitmap {
        var b: Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val full = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
            b = Bitmap.createScaledBitmap(full, (v.width * scale).toInt() / 2 * 2, (v.height * scale).toInt() / 2 * 2, true); full.recycle()
        }
        return b!!
    }
}
