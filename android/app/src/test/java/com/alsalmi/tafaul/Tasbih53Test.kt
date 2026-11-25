package com.alsalmi.tafaul

import android.graphics.BitmapFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app's bottom sheet as drawn by OverlayHost (ModalBottomSheet lives in its own window, which a decor-view capture can't see). */
@androidx.compose.runtime.Composable
fun SheetMock(content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val t = tt()
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f)))
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(if (t.dark) androidx.compose.ui.graphics.Color(0xFF15191F) else androidx.compose.ui.graphics.Color(0xFFF7F7F9)),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(vertical = 14.dp).size(width = 32.dp, height = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp)).background(t.fg.copy(alpha = 0.3f)))
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

/** v5.3 (vc53): scene prefetch / offline / picker, daily goal + streak, share card, Yemen cities + server list + GPS naming. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w428dp-h926dp-xxhdpi")
class Tasbih53Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val site = File(System.getProperty("tsb.posters") ?: "/home/user/tab/tasks/e71e13db-8843-4fdc-a8e6-0e180be437e8/website/project/site/tasbih/v2/bg")
    private val base get() = TsbMedia.manifestUrl.substringBeforeLast('/') + "/"
    private fun init() { App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); Backend.networkEnabled = false }
    private fun clearCache() { TsbMedia.dir.listFiles()?.forEach { it.delete() } }
    private val names = mapOf("storm_sea" to ("بحر عاصف" to "Stormy sea"), "moon_sea" to ("بحر مقمر" to "Moonlit sea"), "rain_clouds" to ("غيوم ماطرة" to "Rain clouds"),
        "misty_mountains" to ("جبال الضباب" to "Misty mountains"), "desert_night" to ("ليل الصحراء" to "Desert night"), "nebula" to ("سديم" to "Nebula"),
        "aurora" to ("الشفق القطبي" to "Aurora"), "sunset_sea" to ("غروب البحر" to "Sea sunset"))
    private fun manifest(ids: List<String>, occ: Map<String, String> = emptyMap()) = "{\"version\":2,\"backgrounds\":[" + ids.joinToString(",") { id ->
        val n = names[id] ?: (id to id)
        "{\"id\":\"$id\",\"name\":{\"ar\":\"${n.first}\",\"en\":\"${n.second}\"},\"video\":\"bg/$id.mp4\",\"video_lite\":\"bg/${id}_lite.mp4\",\"poster\":\"bg/$id.jpg\",\"sound\":\"snd/$id.m4a\"" +
            (occ[id]?.let { ",\"occasion\":\"$it\"" } ?: "") + "}" } + "]}"
    private fun seed(ids: List<String>, videos: Set<String>, posters: Set<String> = ids.toSet(), occ: Map<String, String> = emptyMap()) {
        clearCache()
        File(TsbMedia.dir, "manifest.json").writeText(manifest(ids, occ))
        for (id in videos) TsbMedia.local(base + "bg/$id.mp4").writeBytes(ByteArray(16))
        for (id in posters) File(site, "$id.jpg").takeIf { it.exists() }?.copyTo(TsbMedia.local(base + "bg/$id.jpg"), overwrite = true)
    }

    @Test fun prefetchSelection() {
        init()
        val l = TsbMedia.parse(manifest(listOf("storm_sea", "a", "b", "c", "d"), mapOf("c" to "friday")))
        assertEquals(base + "bg/a_lite.mp4", l[1].lite)
        val have = setOf(base + "bg/a.mp4", base + "bg/a.jpg", base + "snd/a.m4a", base + "bg/b_lite.mp4")
        val q = TsbPrefetch.queue(l, listOf("friday"), false, { it in have })
        // the bundled storm_sea is skipped; the active occasion (c) first; a is complete; b is playable (lite) → only its poster + sound
        assertEquals(listOf(base + "bg/c.mp4", base + "bg/c.jpg", base + "snd/c.m4a", base + "bg/b.jpg", base + "snd/b.m4a",
            base + "bg/d.mp4", base + "bg/d.jpg", base + "snd/d.m4a"), q)
        // no occasion → manifest order; data saver → lite videos
        val q2 = TsbPrefetch.queue(l, emptyList(), true, { false })
        assertEquals(base + "bg/a_lite.mp4", q2[0]); assertTrue(q2.none { it.endsWith("storm_sea.mp4") || it.endsWith("storm_sea_lite.mp4") })
        assertEquals(12, q2.size)
        // shared sound files are queued once
        val shared = TsbMedia.parse("{\"backgrounds\":[{\"id\":\"x\",\"video\":\"bg/x.mp4\",\"sound\":\"snd/s.m4a\"},{\"id\":\"y\",\"video\":\"bg/y.mp4\",\"sound\":\"snd/s.m4a\"}]}")
        assertEquals(3, TsbPrefetch.queue(shared, emptyList(), false, { false }, { false }).size)
        // everything on the phone → nothing to do
        assertEquals(emptyList<String>(), TsbPrefetch.queue(l, emptyList(), false, { true }))
    }

    @Test fun networkPolicy() {
        init()
        val ctx = App.ctx
        Backend.networkEnabled = true   // policy only; nothing is downloaded in this test
        try {
            TsbNet.dataSaver = false
            TsbNet.testUnmetered = true; assertTrue(TsbNet.prefetchAllowed(ctx)); assertTrue(TsbNet.autoAllowed(ctx))
            TsbNet.testUnmetered = false; assertFalse(TsbNet.prefetchAllowed(ctx)); assertTrue(TsbNet.autoAllowed(ctx))
            TsbNet.dataSaver = true; assertFalse(TsbNet.autoAllowed(ctx)); assertFalse(TsbNet.prefetchAllowed(ctx))
            TsbNet.testUnmetered = true; assertTrue(TsbNet.autoAllowed(ctx))
        } finally { Backend.networkEnabled = false; TsbNet.testUnmetered = null; TsbNet.dataSaver = false }
        assertFalse(TsbNet.autoAllowed(ctx)); assertFalse(TsbNet.prefetchAllowed(ctx))
    }

    @Test fun offline() {
        init()
        // first launch, never online: no manifest → the two bundled scenes, playable
        clearCache()
        val l0 = TsbMedia.list()
        assertEquals(listOf("storm_sea", "moon_sea"), l0.map { it.id })
        assertTrue(l0.all { TsbMedia.ready(it) })
        val s0 = TsbMedia.shown(l0[1]); assertNull(s0.video); assertEquals(R.raw.tsb_moon, s0.rawVideo); assertEquals(R.raw.tsb_moon_poster, s0.rawPoster); assertEquals(R.raw.tsb_moon_amb, s0.rawSound)
        repeat(30) { assertEquals("moon_sea", TsbChoice.choose(l0, emptyList(), "storm_sea", "") { TsbMedia.ready(it) }.now!!.id) }
        // entry with no network: shows a scene at once, never blocks, never the empty fallback
        var shown: TsbMedia.Shown? = null
        tsbStart(App.ctx, { shown }) { shown = it }
        assertNotNull(shown); assertFalse(shown!!.fallback)
        // a manifest with 8 scenes, 2 downloaded (one only as lite): only playable scenes are picked; the rest are not
        seed(names.keys.toList(), setOf("nebula"))
        TsbMedia.local(base + "bg/aurora_lite.mp4").writeBytes(ByteArray(16))
        val l = TsbMedia.list()
        val ready = l.filter { TsbMedia.ready(it) }.map { it.id }.toSet()
        assertEquals(setOf("storm_sea", "moon_sea", "nebula", "aurora"), ready)
        assertEquals(TsbMedia.local(base + "bg/aurora_lite.mp4"), TsbMedia.shown(l.first { it.id == "aurora" }).video)
        repeat(50) { assertTrue(TsbChoice.choose(l, emptyList(), null, "") { TsbMedia.ready(it) }.now!!.id in ready) }
        // picked by hand: downloaded → shown; not downloaded → a playable one now, the picked one wanted
        TsbChoice.picked = "nebula"
        assertEquals("nebula", TsbChoice.choose(l, emptyList(), "nebula", TsbChoice.picked) { TsbMedia.ready(it) }.now!!.id)
        val p = TsbChoice.choose(l, emptyList(), null, "rain_clouds") { TsbMedia.ready(it) }
        assertEquals("rain_clouds", p.want!!.id); assertTrue(p.now!!.id in ready)
        // a picked id the server removed → automatic
        assertNull(TsbChoice.choose(l, emptyList(), null, "gone") { TsbMedia.ready(it) }.want?.id?.takeIf { it == "gone" })
        TsbChoice.picked = ""
        // offline entry with the manifest: shows a playable scene
        shown = null; tsbStart(App.ctx, { shown }) { shown = it }
        assertTrue(shown!!.id in ready)
        // the bundled scenes stay playable even when the manifest lists them without files
        assertTrue(TsbMedia.ready(l.first { it.id == "storm_sea" }))
        clearCache()
    }

    @Test fun goalAndStreak() {
        init()
        val g = 100
        var s = TsbGoal.St("", 0, 0, "")
        s = TsbGoal.add(s, "2026-10-28", g, 99); assertEquals(0, TsbGoal.streakShown(s, "2026-10-28"))
        s = TsbGoal.add(s, "2026-10-28", g); assertEquals(1, s.streak); assertEquals("2026-10-28", s.lastMet)
        s = TsbGoal.add(s, "2026-10-28", g, 50); assertEquals(1, s.streak)            // more taps the same day: no double count
        s = TsbGoal.add(s, "2026-10-29", g, 100); assertEquals(2, s.streak)            // next day
        assertEquals(2, TsbGoal.streakShown(s, "2026-10-30"))                          // yesterday met → still alive today
        assertEquals(0, TsbGoal.countToday(s, "2026-10-30"))
        assertEquals(0, TsbGoal.streakShown(s, "2026-10-31"))                          // a whole day missed → lapsed
        s = TsbGoal.add(s, "2026-10-31", g, 100); assertEquals(1, s.streak); assertEquals(2, s.best)
        assertEquals("2026-02-28", TsbGoal.yesterday("2026-03-01")); assertEquals("2025-12-31", TsbGoal.yesterday("2026-01-01"))
        // live prefs: default goal 100, CtTasbeeh.increment feeds the goal, a lower goal already reached counts
        Prefs.setInt("tsb.goal", 0); assertEquals(100, TsbGoal.goal)
        for (k in listOf("tsb.g.day", "tsb.g.met")) Prefs.setStr(k, "")
        Prefs.setInt("tsb.g.count", 0); Prefs.setInt("tsb.g.streak", 0)
        repeat(40) { CtTasbeeh.increment() }
        assertEquals(40, TsbGoal.todayCount); assertFalse(TsbGoal.metToday)
        TsbGoal.goal = 33; assertTrue(TsbGoal.metToday); assertEquals(1, TsbGoal.streak)
        // Arabic number agreement
        Prefs.setStr("lang", "ar")
        assertEquals("يوم", TsbGoal.daysText(1)); assertEquals("يومان", TsbGoal.daysText(2)); assertEquals("٥ أيام", TsbGoal.daysText(5)); assertEquals("١١ يومًا", TsbGoal.daysText(11))
        Prefs.setStr("lang", "en"); assertEquals("5 days", TsbGoal.daysText(5)); assertEquals("1 day", TsbGoal.daysText(1))
        Prefs.setStr("lang", "ar")
    }

    @Test fun cities() {
        init()
        val b = PCity.builtIn
        val ye = b.filter { it.countryAr == "اليمن" }
        assertEquals(28, ye.size)
        assertTrue(ye.all { it.tz == "Asia/Aden" && it.lat in 12.0..17.5 && it.lon in 42.5..54.5 })
        assertEquals(ye.size, ye.map { it.nameAr }.toSet().size)
        // server list: invalid entries dropped; same Arabic name or < 3 km → not duplicated; new cities appended
        val srv = PCities.parse("""{"cities":[
            {"name_ar":"عدن","name_en":"Aden","country_ar":"اليمن","lat":12.8,"lon":45.03,"tz":"Asia/Aden"},
            {"name_ar":"كريتر","name_en":"Crater","country_ar":"اليمن","lat":12.785,"lon":45.04,"tz":"Asia/Aden"},
            {"name_ar":"المخا","name_en":"Mocha","country_ar":"اليمن","country_en":"Yemen","lat":13.3203,"lon":43.2500,"tz":"Asia/Aden","names":{"fr":"Moka"}},
            {"name_ar":"بلا إحداثيات","lat":"x","lon":1},
            {"name_ar":"خطأ","lat":95,"lon":1,"tz":"Asia/Aden"},
            {"name_ar":"منطقة","lat":10,"lon":10,"tz":"Mars/Base"},
            {"name_ar":"مخفية","lat":11,"lon":11,"tz":"Asia/Aden","disabled":true}]}""")
        assertEquals(listOf("عدن", "كريتر", "المخا", "منطقة"), srv.map { it.nameAr })
        assertEquals("UTC", srv[3].tz)
        val m = PCities.merge(b, srv)
        assertEquals(b.size + 2, m.size)
        assertEquals(listOf("المخا", "منطقة"), m.drop(b.size).map { it.nameAr })
        // cached server copy is merged on the phone (offline)
        File(App.ctx.filesDir, "prayer_cities.json").writeText("{\"cities\":[{\"name_ar\":\"المخا\",\"name_en\":\"Mocha\",\"country_ar\":\"اليمن\",\"lat\":13.32,\"lon\":43.25,\"tz\":\"Asia/Aden\",\"names\":{\"fr\":\"Moka\"}}]}")
        assertTrue(PCity.all.any { it.nameAr == "المخا" })
        // search: Arabic with/without «ال», hamza forms, English, the UI-language name
        Prefs.setStr("lang", "ar")
        assertTrue(PCities.search("حديدة").any { it.nameAr == "الحديدة" })
        assertTrue(PCities.search("اب").any { it.nameAr == "إب" })
        assertTrue(PCities.search("مارب").any { it.nameAr == "مأرب" })
        assertTrue(PCities.search("سقطرى").any { it.nameAr == "حديبو (سقطرى)" })
        assertTrue(PCities.search("aden").any { it.nameAr == "عدن" })
        assertTrue(PCities.search("Hudaydah").any { it.nameAr == "الحديدة" })
        assertTrue(PCities.search("mukalla").any { it.nameAr == "المكلا" })
        assertTrue(PCities.search("Radaa").any { it.nameAr == "رداع" })
        assertTrue(PCities.search("اليمن").size >= 29)
        Prefs.setStr("lang", "ru"); assertTrue(PCities.search("Аден").any { it.nameAr == "عدن" }); assertEquals("Аден", PCities.label("عدن"))
        Prefs.setStr("lang", "en"); assertEquals("Aden", PCities.label("عدن")); assertEquals("Mocha", PCities.label("المخا")); assertEquals("Sanaa", PCities.label("صنعاء"))
        Prefs.setStr("lang", "fr"); assertEquals("Moka", PCities.label("المخا"))
        Prefs.setStr("lang", "ar")
        // GPS naming: nearest known city within 50 km, else coordinates
        assertEquals("عدن", PCities.nearest(12.83, 44.98)!!.nameAr)
        assertEquals("تعز", PCities.nearest(13.60, 44.05)!!.nameAr)
        assertNull(PCities.nearest(18.0, 50.5))
        assertEquals("18.00°, 50.50°", PCities.coordName(18.0, 50.5))
        File(App.ctx.filesDir, "prayer_cities.json").delete()
    }

    /* ---------------- screenshots ---------------- */
    private fun setup(lang: AppLang) {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        init(); Prefs.setStr("lang", lang.code)
        TsbUi.testPosterOnly = true; TsbUi.testInsetsDp = 47 to 34
    }
    private fun goalState(count: Int, streak: Int) {
        val t = TsbGoal.today()
        Prefs.setStr("tsb.g.day", t); Prefs.setInt("tsb.g.count", count); Prefs.setInt("tsb.g.streak", streak)
        Prefs.setStr("tsb.g.met", TsbGoal.yesterday(t)); Prefs.setInt("tsb.g.best", 9); Prefs.setInt("tsb.goal", 100)
    }
    private fun tasbeeh(name: String, lang: AppLang, sheet: Boolean) {
        setup(lang)
        seed(names.keys.toList(), setOf("storm_sea", "nebula", "aurora", "desert_night", "sunset_sea"))
        TsbChoice.picked = if (sheet) "aurora" else ""
        Prefs.setStr("tsb.lastbg", "x"); Prefs.setInt("tsb.sel", 0); Prefs.setInt("tsb.target", 33); Prefs.setInt("tsb.count", 9)
        Prefs.setInt("tsb.total", 1243); Prefs.setInt("tsb.rounds", 37)
        goalState(43, 5)
        Shots.shot(rule, name, dark = true, lang = lang) {
            key(name) {
                CtTasbeehBody51()
                if (sheet) SheetMock { TsbScenePicker("aurora") {} }
            }
        }
        TsbChoice.picked = ""
        TsbUi.testPosterOnly = false; TsbUi.testInsetsDp = null
    }
    @Test fun shotTasbeehGoalAr() = tasbeeh("tsb53_goal_ar", AppLang.ar, false)
    @Test fun shotTasbeehGoalEn() = tasbeeh("tsb53_goal_en", AppLang.en, false)
    @Test fun shotPickerAr() = tasbeeh("tsb53_picker_ar", AppLang.ar, true)
    @Test fun shotPickerEn() = tasbeeh("tsb53_picker_en", AppLang.en, true)

    private fun card(name: String, lang: AppLang) {
        init(); Prefs.setStr("lang", lang.code)
        val poster = BitmapFactory.decodeFile(File(site, "storm_sea.jpg").path)
        val b = TsbShare.render(App.ctx, poster, CtTasbeeh.adhkar[0], 1243, 5, 1000)
        Shots.save(name, b)
        assertEquals(1080, b.width); assertEquals(1920, b.height)
    }
    @Test fun shotCardAr() = card("tsb53_card_ar", AppLang.ar)
    @Test fun shotCardEn() = card("tsb53_card_en", AppLang.en)

    private fun location(name: String, lang: AppLang, picking: Boolean) {
        setup(lang)
        PStore.location = if (picking) PLoc("صنعاء", 15.3694, 44.1910, "Asia/Aden") else PLoc("عدن", 12.81, 45.02, "Asia/Aden", automatic = true)
        Shots.shot(rule, name, dark = true, lang = lang) {
            key(name) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { PrayerCardView() }
                SheetMock { LocationSheetContent(startPicking = picking, startQuery = if (picking) (if (lang == AppLang.ar) "اليمن" else "Yemen") else "") }
            }
        }
        TsbUi.testPosterOnly = false; TsbUi.testInsetsDp = null
    }
    @Test fun shotCitiesAr() = location("pr53_cities_ar", AppLang.ar, true)
    @Test fun shotCitiesEn() = location("pr53_cities_en", AppLang.en, true)
    @Test fun shotGpsAr() = location("pr53_gps_ar", AppLang.ar, false)
    @Test fun shotGpsEn() = location("pr53_gps_en", AppLang.en, false)
}
