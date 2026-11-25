package com.alsalmi.tafaul

import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/** v5.2 (vc52): layout fix (dhikr lower, totals higher) + occasion backgrounds. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w428dp-h926dp-xxhdpi")
class Tasbih52Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val src = File(System.getProperty("tsb.posters") ?: "/tmp/tsb2/out/bg")

    private fun seedCache(ids: List<String>) {
        val base = TsbMedia.manifestUrl.substringBeforeLast('/') + "/"
        val arr = ids.joinToString(",") { "{\"id\":\"$it\",\"video\":\"bg/$it.mp4\",\"poster\":\"bg/$it.jpg\",\"sound\":\"snd/x.m4a\"}" }
        File(TsbMedia.dir, "manifest.json").writeText("{\"version\":2,\"backgrounds\":[$arr]}")
        for (id in ids) {
            TsbMedia.local(base + "bg/$id.mp4").writeBytes(ByteArray(16))
            File(src, "$id.jpg").takeIf { it.exists() }?.copyTo(TsbMedia.local(base + "bg/$id.jpg"), overwrite = true)
        }
    }
    private fun cal(dow: Int): Calendar = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, dow) }

    @Test fun occasions() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        // an old (vc51) manifest: no occasion fields → the pool is every background, whatever occasion is active
        val old = TsbMedia.parse("{\"version\":2,\"backgrounds\":[{\"id\":\"a\",\"video\":\"bg/a.mp4\"},{\"id\":\"b\",\"video\":\"bg/b.mp4\"}]}")
        for (occ in listOf(emptyList(), listOf("friday"), listOf("ramadan", "friday"))) {
            val (p, o) = TsbMedia.pool(old, occ); assertEquals(listOf("a", "b"), p.map { it.id }); assertNull(o)
        }
        assertNull(TsbMedia.overrideOf("{\"version\":2,\"backgrounds\":[]}"))
        // tagged manifest
        val j = """{"version":2,"occasion_override":"","backgrounds":[
            {"id":"g1","video":"bg/g1.mp4"},{"id":"g2","video":"bg/g2.mp4"},
            {"id":"fri","video":"bg/fri.mp4","occasion":"friday"},
            {"id":"eid","video":"bg/eid.mp4","occasion":["eid-fitr","Eid-Adha"]},
            {"id":"ram","video":"bg/ram.mp4","occasion":"ramadan"},
            {"id":"off","video":"bg/off.mp4","occasion":"friday","disabled":true}]}"""
        val l = TsbMedia.parse(j)
        assertEquals(listOf("g1", "g2", "fri", "eid", "ram"), l.map { it.id })
        assertEquals(listOf("eid-fitr", "eid-adha"), l[3].occ)
        assertNull(TsbMedia.overrideOf(j))
        assertEquals("ashura", TsbMedia.overrideOf("{\"occasion_override\":\" Ashura \"}"))
        // no occasion → general pool only
        assertEquals(listOf("g1", "g2"), TsbMedia.pool(l, TsbMedia.occasions(null, emptyMap(), null, cal(Calendar.MONDAY))).first.map { it.id })
        // Friday → friday pool
        val fr = TsbMedia.occasions(null, emptyMap(), null, cal(Calendar.FRIDAY)); assertEquals(listOf("friday"), fr)
        assertEquals(listOf("fri"), TsbMedia.pool(l, fr).first.map { it.id })
        // forced theme beats Friday; legacy ramadan flag theme id maps to ramadan
        val th = TsbMedia.occasions(null, emptyMap(), "flag.ramadan_theme", cal(Calendar.FRIDAY)); assertEquals(listOf("ramadan", "friday"), th)
        assertEquals("ramadan", TsbMedia.pool(l, th).second)
        assertEquals(listOf("eid"), TsbMedia.pool(l, TsbMedia.occasions(null, emptyMap(), "eid-adha", cal(Calendar.MONDAY))).first.map { it.id })
        // theme with no tagged backgrounds (e.g. ashura) on a Friday → falls through to friday; on a Monday → general
        assertEquals(listOf("fri"), TsbMedia.pool(l, TsbMedia.occasions(null, emptyMap(), "ashura", cal(Calendar.FRIDAY))).first.map { it.id })
        assertEquals(listOf("g1", "g2"), TsbMedia.pool(l, TsbMedia.occasions(null, emptyMap(), "ashura", cal(Calendar.MONDAY))).first.map { it.id })
        // manifest override and dashboard flag beat the theme
        assertEquals(listOf("eid"), TsbMedia.pool(l, TsbMedia.occasions("eid-fitr", emptyMap(), "ramadan", cal(Calendar.FRIDAY))).first.map { it.id })
        assertEquals(listOf("ram"), TsbMedia.pool(l, TsbMedia.occasions(null, mapOf("tasbih_occasion_ramadan" to true, "tasbih_occasion_eid-fitr" to false), null, cal(Calendar.FRIDAY))).first.map { it.id })
        // random pick inside the pool, never the last one
        repeat(100) { assertEquals("g2", TsbMedia.pick(TsbMedia.pool(l, emptyList()).first, "g1")!!.id) }
        // only tagged backgrounds and no occasion → every background (never an empty screen)
        val onlyTagged = TsbMedia.parse("{\"backgrounds\":[{\"id\":\"x\",\"video\":\"bg/x.mp4\",\"occasion\":\"friday\"}]}")
        assertEquals(listOf("x"), TsbMedia.pool(onlyTagged, emptyList()).first.map { it.id })
        // the cached manifest's override drives currentOccasions()
        File(TsbMedia.dir, "manifest.json").writeText("{\"occasion_override\":\"arafah\",\"backgrounds\":[]}")
        assertEquals("arafah", TsbMedia.currentOccasions().first())
        File(TsbMedia.dir, "manifest.json").delete()
    }

    private fun shot(name: String, lang: AppLang, sel: Int, insets: Pair<Int, Int>, bg: String = "moon_sea", target: Int = 33, count: Int = 9) {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        TsbUi.testPosterOnly = true; TsbUi.testInsetsDp = insets
        Prefs.setStr("tsb.lastbg", "x")
        seedCache(listOf(bg))
        Prefs.setInt("tsb.sel", sel); Prefs.setInt("tsb.target", target); Prefs.setInt("tsb.count", count)
        Prefs.setInt("tsb.total", 217); Prefs.setInt("tsb.rounds", 11)
        Shots.shot(rule, name, dark = true, lang = lang) { key(name) { CtTasbeehBody51() } }
        TsbUi.testPosterOnly = false; TsbUi.testInsetsDp = null
    }
    // iPhone Pro Max size (his phone: 428×926 pt), status bar 47, home indicator 34
    @Test fun shotProMaxAr() = shot("tsb52_promax_ar", AppLang.ar, 0, 47 to 34)
    @Test fun shotProMaxEn() = shot("tsb52_promax_en", AppLang.en, 0, 47 to 34)
    @Test @Config(qualifiers = "w375dp-h667dp-xxhdpi") fun shotSeAr() = shot("tsb52_se_ar", AppLang.ar, 3, 20 to 0, "storm_sea")
    @Test @Config(qualifiers = "w375dp-h667dp-xxhdpi") fun shotSeEn() = shot("tsb52_se_en", AppLang.en, 3, 20 to 0, "storm_sea")
    @Test @Config(qualifiers = "w375dp-h667dp-xxhdpi") fun shotSeFr() = shot("tsb52_se_fr", AppLang.fr, 4, 20 to 0, "desert_night")
    @Test @Config(qualifiers = "w412dp-h915dp-xxhdpi") fun shotAndroidAr() = shot("tsb52_android_ar", AppLang.ar, 4, 24 to 24, "aurora", 100, 57)
    @Test @Config(qualifiers = "w360dp-h640dp-xxhdpi") fun shotSmallAndroidRu() = shot("tsb52_small_ru", AppLang.ru, 3, 24 to 48, "nebula")
    @Test @Config(qualifiers = "w393dp-h852dp-xxhdpi") fun shotProUr() = shot("tsb52_pro_ur", AppLang.ur, 1, 59 to 34, "rain_clouds")
}
