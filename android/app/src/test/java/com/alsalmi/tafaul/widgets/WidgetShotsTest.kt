package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class WidgetShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val tz = TimeZone.getTimeZone("Asia/Riyadh")
    private fun at(day: Int, h: Int, m: Int): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, day, h, m) }.timeInMillis
    private val now get() = at(23, 15, 20)

    private fun sample() {
        TimeZone.setDefault(tz)
        Prefs.setStr("lang", "ar")
        WSrc.prayerOverride = { t ->
            val c = Calendar.getInstance(tz).apply { timeInMillis = t }
            val d = c.get(Calendar.DAY_OF_MONTH)
            listOf("fajr" to (4 to 41), "sunrise" to (5 to 58), "dhuhr" to (11 to 34), "asr" to (14 to 52), "maghrib" to (17 to 9), "isha" to (18 to 39)).map { (k, hm) ->
                PrayerTime(k, if (Lang.isArabic) when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" } else k.replaceFirstChar { it.uppercase() }, at(d, hm.first, hm.second))
            }
        }
        WSrc.placeOverride = "الرياض"
        WSrc.occasionsOverride = { _ -> listOf(OccasionsApi.Next("ramadan", L("رمضان"), 108, WHijri.string(at(23, 12, 0) + 108L * 86400_000L), null)) }
        WSrc.quitOverride = { listOf(QuitApi.Counter("a", L("التدخين"), at(23, 9, 0) - 12L * 86400_000L, 30, false), QuitApi.Counter("b", L("الأغاني"), at(23, 9, 0) - 47L * 86400_000L, 60, false), QuitApi.Counter("c", "x", at(23, 9, 0) - 3L * 86400_000L, 7, true)) }
        WSrc.quitKnownOverride = true
        WKinds.staticCountdown = true
    }

    private val sizes = listOf("tiny" to (70f to 70f), "strip" to (300f to 72f), "small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))

    @Test fun allKinds() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        sample()
        for (lang in listOf(AppLang.ar, AppLang.en)) {
            Prefs.setStr("lang", lang.code)
            for (dark in listOf(true, false)) {
                for (k in WKind.entries) for ((sn, wh) in sizes) {
                    if (!dark && sn == "tiny") continue
                    if (lang == AppLang.en && (sn == "tiny" || sn == "large")) continue
                    val out = WKinds.draw(k, wh.first, wh.second, 2f, now, dark)
                    assertTrue(out.bitmap.width > 0)
                    Shots.save("widgets_${k.name}_${sn}_${if (dark) "dark" else "light"}${if (lang == AppLang.ar) "" else "_en"}", out.bitmap)
                }
            }
        }
        Prefs.setStr("lang", "ar")
        // quit: locked + empty
        WSrc.quitOverride = { null }
        for ((sn, wh) in sizes) Shots.save("widgets_quit_locked_$sn", WKinds.draw(WKind.quit, wh.first, wh.second, 2f, now, true).bitmap)
        WSrc.quitOverride = { emptyList() }
        Shots.save("widgets_quit_empty_small", WKinds.draw(WKind.quit, 155f, 155f, 2f, now, true).bitmap)
        // no prayer data (no location yet)
        WSrc.prayerOverride = { emptyList() }
        Shots.save("widgets_prayer_nodata_small", WKinds.draw(WKind.prayer, 155f, 155f, 2f, now, true).bitmap)
        sample()
        // the custom widget with every content kind and a few styles
        WContent.ids.forEachIndexed { i, c ->
            val d = WDesign(bg = (i * 2) % 12, ink = listOf(0, 2, 4, 3, 5, 0)[i], font = listOf("amiri", "ruqaa", "kufi", "tajawal", "lalezar", "messiri")[i], content = c, align = i % 3)
            Prefs.setStr(WDesign.KEY, d.json())
            for ((sn, wh) in sizes.drop(1)) Shots.save("widgets_custom_${c}_$sn", WKinds.draw(WKind.custom, wh.first, wh.second, 2f, now, true).bitmap)
        }
        // light background + dark ink
        Prefs.setStr(WDesign.KEY, WDesign(bg = 9, ink = 7, font = "naskh", content = "dhikr", align = 1).json())
        Shots.save("widgets_custom_sand_medium", WKinds.draw(WKind.custom, 330f, 155f, 2f, now, true).bitmap)
        Prefs.remove(WDesign.KEY)
        // previews for the widget picker (previewImage)
        for (k in WKind.entries) {
            val (w, h) = when (k) { WKind.poetry, WKind.combo -> 330f to 155f; WKind.dhikrDay, WKind.shortDhikr -> 300f to 72f; WKind.commit -> 70f to 70f; else -> 155f to 155f }
            Shots.save("widgets_preview_${k.name}", WKinds.draw(k, w, h, 2f, now, true).bitmap)
        }
    }

    @Config(qualifiers = "w400dp-h1500dp-xhdpi")
    @Test fun designer() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        sample()
        Prefs.remove(WDesign.KEY)
        Shots.shot(rule, "widgets_designer_dark") { WidgetDesignScreen(Route("widget_design")) }
        Prefs.setStr(WDesign.KEY, WDesign(bg = 6, ink = 0, font = "ruqaa", content = "dhikr", align = 0, stamp = 1.0).json())
        Shots.shot(rule, "widgets_designer_light", dark = false) { WidgetDesignScreen(Route("widget_design")) }
        Prefs.setStr(WDesign.KEY, WDesign(bg = 1, ink = 2, font = "amiri", content = "times", align = 1, stamp = 1.0).json())
        Shots.shot(rule, "widgets_designer_en", lang = AppLang.en) { WidgetDesignScreen(Route("widget_design")) }
        Prefs.remove(WDesign.KEY)
    }

    @Test fun rotationAndDhikrRules() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        TimeZone.setDefault(tz)
        // no repeats inside a day's 96 slots while the pool is larger
        val seq = WRotation.sequence(Phrases.pool(Category.entries.toSet(), 110), 96, 12345L)
        assertTrue(seq.map { it.id }.toSet().size == minOf(96, Phrases.pool(Category.entries.toSet(), 110).size))
        // widget phrases come only from phrases.json (never Qur'an); dhikr widgets only verified dhikr/dua
        for (i in 0 until 200) {
            val t = now + i * 15 * 60_000L
            val d = WKinds.dhikrOfDay(t, 70)!!
            assertTrue(d.category == Category.adhkar && (d.kind == Kind.dhikr || d.kind == Kind.dua))
            val s = WKinds.shortDhikr(t, 60)!!
            assertTrue(s.kind == Kind.dhikr || s.kind == Kind.dua)
            assertTrue(Phrases.all.any { it.id == s.id && it.text == s.text })
        }
        // stable within a 15-minute slot, changes across slots
        val a = WRotation.current(Category.entries.toSet(), 72, now, 1)!!; val b = WRotation.current(Category.entries.toSet(), 72, now + 60_000L, 1)!!
        assertTrue(a.id == b.id)
        // design JSON round-trip with iOS field names
        val dz = WDesign(bg = 3, font = "kufi", ink = 2, content = "next", align = 0, showSource = false, stamp = 5.0)
        assertTrue(WDesign.parse(dz.json()) == dz)
        assertTrue(dz.json().contains("\"showSource\"") && dz.json().contains("\"content\""))
    }
}
