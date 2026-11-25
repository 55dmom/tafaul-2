package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Calendar
import java.util.TimeZone

/** App-tour video screens (Oct 31 2026): every feature, Arabic, phone size 390x844 @3x. Test-only, writes to -Dshots.dir. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class TourTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val day = 86_400_000L
    private val now get() = System.currentTimeMillis()
    private fun at(tab: String, route: String? = null, arg: String? = null) { Nav.tab.value = tab; Nav.stack(tab).clear(); route?.let { Nav.stack(tab).add(if (arg != null) Route(it, arg) else Route(it)) } }
    private val logf = java.io.File(Shots.dir, "log.txt")

    @Composable private fun SheetFrame(content: @Composable ColumnScope.() -> Unit) {
        ThemedBackground {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) {
                Column(Modifier.fillMaxWidth().padding(top = 90.dp).fillMaxHeight().background(if (tt().dark) Color(0xFF15191F) else Color(0xFFF7F7F9), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }

    private fun seed() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setBool("pf.done", true); Prefs.setInt("pf.age", 2); Prefs.setStr("pf.gender", "male")
        Prefs.setBool("acct.welcomeDone", true)
        QuitStore.autoAuth = false
        QuitStore.counters = listOf(
            QuitCounter(name = L("التدخين"), icon = QuitPreset.smoking.icon, start = now - 12 * day - 5 * 3600_000L - 23 * 60_000L, goal = 30, best = 9.0 * 86400, resets = 2),
            QuitCounter(name = L("الأغاني"), icon = QuitPreset.songs.icon, start = now - 47 * day, goal = 60, celebratedGoal = 30),
        )
        val hs = HabitStore.presets.take(5).mapIndexed { i, p -> Habit(name = p.first, emoji = p.second, created = now - 40 * day) }
        HabitStore.habits = hs
        val log = HashMap<String, List<String>>()
        for (d in 0..30) { val k = TrkDay.key(now - d * day); log[k] = hs.filterIndexed { i, _ -> (d + i) % (i + 2) != 0 || d < 4 }.map { it.id }.let { if (d == 0) it.take(3) else it } }
        HabitStore.log = log
        val wk = TrkDay.key(TrkDay.weekStart())
        val past = (0 until 7).map { TrkDay.addDays(TrkDay.weekStart(), it) }.filter { it <= now }.map { TrkDay.key(it) }
        ChallengeStore.weeks = mapOf(wk to ChWeekState(3, accepted = true, manual = past.dropLast(1)))
        ChallengeStore.badges = listOf(
            ChBadge(1, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -7)), now - 3 * day), ChBadge(0, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -14)), now - 10 * day),
            ChBadge(7, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -21)), now - 17 * day))
        val chosen = DailyGoalsStore.goals.filter { it.on }.map { it.id }
        val days = HashMap<String, DDay>()
        for (d in 1..40) if (d % 7 != 3) days[TrkDay.key(now - d * day)] = DDay(chosen, if (d % 5 == 0) chosen.take(3) else chosen)
        days[TrkDay.key(now)] = DDay(chosen, chosen.take(4))
        DailyGoalsStore.set(DailyGoalsStore.goals, days)
        GratitudeStore.set(TrkDay.key(now), listOf("صليت الفجر في المسجد", "اتصل علي صديق قديم", ""))
        GratitudeStore.set(TrkDay.key(now - day), listOf("عشاء مع العائلة", "قرأت كتاب جديد", ""))
        GratitudeStore.set(TrkDay.key(now - 2 * day), listOf("الحمد لله على الصحة", "", ""))
        Prefs.setStr("pr.records", null)
        Prefs.setLong("trackStart", PDay.add(PDay.today(), -40))
        for (i in 0..35) { val d = PDay.add(now, -i); for ((j, p) in PSalah.five.withIndex()) if ((i + j) % 6 != 0 || i < 4) { if (i > 0 || j < 2) PStore.set(p, d, true) }
            if (i % 2 == 0) PStore.toggleSunnah(PSunnah.witr, d); if (i % 3 == 0) PStore.toggleSunnah(PSunnah.fajrBefore, d) }
        Prefs.setStrList("adhkar.done.sabah", (0..20 step 2).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setStrList("adhkar.done.masa", (0..20 step 3).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setInt("tsb.total", 4250)
        Prefs.setIntList("favorites", listOf(Phrases.all[3].id, Phrases.all[10].id))
        PhraseStore.set(Phrases.all.first { it.kind == Kind.dhikr })
        MushafData.load()
        for (k in listOf("mushaf.stop", "mushaf.stopAt", "mushaf.last", "khatma.remOn")) if (Prefs.has(k)) Prefs.remove(k)
        FileStore.delete("quran/khatma.json"); Khatma.reload(); MushafMarks.reload(); MushafStop.clear()
        Khatma.start(30, LocalDate.now().minusDays(4))
        Khatma.markRead((1..104).toList())
        Celebrate.dismiss()
        MushafMarks.setLast(MushafData.global(18, 10))
        MushafStop.set(MushafData.global(2, 255))
        FileStore.delete("content/notes.json"); CtNotes.reload()
        CtNotes.add("قائمة المشتريات\nتمر، قهوة، هيل")
        CtNotes.add("أهداف الأسبوع\nقراءة سورة الكهف يوم الجمعة، المشي ٣٠ دقيقة يوميًا")
        CtNotes.add("فكرة\nزيارة الوالدين يوم الخميس")
    }

    private fun grab(name: String) {
        var b: android.graphics.Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        }
        Shots.save(name, b!!); b!!.recycle()
    }
    private fun settle() { repeat(40) { rule.mainClock.advanceTimeByFrame() }; rule.waitForIdle(); repeat(20) { rule.mainClock.advanceTimeByFrame() } }

    private fun s(n: String, dark: Boolean = true, lang: AppLang = AppLang.ar, content: @Composable () -> Unit): Boolean = try {
        Shots.shot(rule, n, dark, lang, content); logf.appendText("ok $n\n"); true
    } catch (e: Throwable) { logf.appendText("FAIL $n ${e.javaClass.simpleName} ${e.message?.take(200)}\n"); false }

    /** n slow swipes up after the shot, each followed by a capture (fake scroll positions for the video). */
    private fun scroll(n: String, count: Int, frac: Float = 0.45f) {
        for (i in 1..count) try {
            rule.onRoot().performTouchInput { val x = width / 2f; swipe(Offset(x, height * 0.78f), Offset(x, height * (0.78f - frac)), 1400) }
            settle(); grab("${n}_s$i"); logf.appendText("ok ${n}_s$i\n")
        } catch (e: Throwable) { logf.appendText("FAIL ${n}_s$i ${e.javaClass.simpleName} ${e.message?.take(200)}\n") }
    }


    /** Video-only: his star rule (no ✦ sparkles, no star clusters) → swap those two icon glyphs in the renders. */
    private fun noSparkles() {
        Ico.exists("leaf")
        val c = Ico::class.java
        val fr = c.getDeclaredField("raw").apply { isAccessible = true }
        val owner: Any? = if (java.lang.reflect.Modifier.isStatic(fr.modifiers)) null else Ico
        @Suppress("UNCHECKED_CAST") val m = HashMap(fr.get(owner) as Map<String, String>)
        m["sparkle"] = m.getValue("sun-horizon"); m["moon-stars"] = m.getValue("moon"); m["magic-wand"] = m.getValue("paint-brush")
        fr.set(owner, m)
        val fc = c.getDeclaredField("cache").apply { isAccessible = true }
        (fc.get(if (java.lang.reflect.Modifier.isStatic(fc.modifiers)) null else Ico) as HashMap<*, *>).clear()
        logf.appendText("noSparkles ok\n")
    }

    private fun fastIdle() = try {
        val c = Class.forName("androidx.test.espresso.IdlingPolicies")
        for (m in listOf("setMasterPolicyTimeout", "setIdlingResourceTimeout")) c.getMethod(m, Long::class.javaPrimitiveType, java.util.concurrent.TimeUnit::class.java).invoke(null, 6L, java.util.concurrent.TimeUnit.SECONDS)
    } catch (e: Throwable) { println("fastIdle: $e") }

    @Test fun tour() {
        fastIdle()
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        seed()
        logf.writeText("")
        try { noSparkles() } catch (e: Throwable) { logf.appendText("noSparkles FAIL $e\n") }
        val pal = System.getProperty("tour.palette") ?: "steel"
        Prefs.setBool("palette.manual", true); Prefs.setStr("theme.choice", null); Prefs.setStr("palette", pal)
        Prefs.setStr("lang", "ar")
        Prefs.setBool("showTr", true)
        val only = System.getProperty("tour.only")
        fun want(g: String) = only == null || g in only.split(",")

        if (want("home")) {
            at("home"); if (s("t_home") { MainTabs() }) scroll("t_home", 4)
            at("home", "prayer"); if (s("t_prayer") { MainTabs() }) scroll("t_prayer", 2)
            at("home", "prayer_settings"); s("t_prayer_settings") { MainTabs() }
            at("home", "reminders"); s("t_reminders") { MainTabs() }
        }
        if (want("adhkar")) {
            at("adhkar"); s("t_adhkar_tab") { MainTabs() }
            CtAdhkar.switchTo(AdhkarSession.sabah); CtAdhkar.resetAll()
            CtAdhkar.items.take(3).forEach { x -> repeat(x.count) { CtAdhkar.tap(x) } }
            CtAdhkar.focus.value = CtAdhkar.items.first { CtAdhkar.left(it) > 0 }.id
            at("adhkar", "adhkar_session", "sabah"); s("t_sabah") { MainTabs() }
            CtAdhkar.switchTo(AdhkarSession.masa); CtAdhkar.resetAll()
            at("adhkar", "adhkar_session", "masa"); s("t_masa") { MainTabs() }
            at("adhkar", "adhkar_session", "salah"); s("t_salah") { MainTabs() }
            at("adhkar", "adhkar_session", "nawm"); s("t_nawm") { MainTabs() }
            at("duas"); if (s("t_duas") { MainTabs() }) scroll("t_duas", 1)
            CtSuggest.next(); runCatching { CtSuggest.cur.value = CtSuggest.pool().first { it.tasbeeh != null } }
            s("t_suggest") { Box { AdhkarTab(); SheetFrame { CtSuggestSheet() } } }
            at("home", "favorites"); s("t_favorites") { MainTabs() }
            at("home", "notes"); s("t_notes") { MainTabs() }
            at("home", "poems"); s("t_poems") { MainTabs() }
            at("home", "sources"); s("t_sources") { MainTabs() }
        }
        if (want("quran")) {
            at("home", "mushaf"); s("t_mushaf_home") { MainTabs() }
            s("t_mushaf_p1") { MushafScreen(Route("mushaf", "page=1")) }
            s("t_mushaf_p2") { MushafScreen(Route("mushaf", "page=2")) }
            s("t_mushaf_p42") { MushafScreen(Route("mushaf", "page=42")) }
            at("home", "khatma"); s("t_khatma") { MainTabs() }
        }
        if (want("trackers")) {
            at("home", "habits"); s("t_habits") { MainTabs() }
            at("home", "challenge"); s("t_challenge") { MainTabs() }
            at("home", "daily_goals"); s("t_goals") { MainTabs() }
            at("home", "gratitude"); s("t_gratitude") { MainTabs() }
            at("quit"); s("t_quit_tab") { MainTabs() }
            val id = QuitStore.counters.first().id
            at("quit", "quit", "id=$id"); s("t_quit_detail") { MainTabs() }
            QuitStore.lockEnabled = true; QuitStore.unlocked.value = false
            at("quit"); s("t_quit_locked") { MainTabs() }
            QuitStore.lockEnabled = false; QuitStore.unlocked.value = true
        }
        if (want("report")) {
            at("home", "report"); if (s("t_report") { MainTabs() }) scroll("t_report", 2)
            at("home", "progress"); if (s("t_progress") { MainTabs() }) scroll("t_progress", 1)
        }
        if (want("occ")) {
            at("home", "occasions"); s("t_occasions") { MainTabs() }
            at("home", "fasting"); s("t_fasting") { MainTabs() }
            s("t_qibla") { QiblaMain(fakeHeading = 230f) }
            at("home", "qibla"); s("t_qibla_tabs") { MainTabs() }
        }
        if (want("look")) {
            at("home", "widget_design"); s("t_widget_design") { MainTabs() }
            at("settings"); s("t_settings") { MainTabs() }
            at("settings", "theme"); s("t_theme") { MainTabs() }
            at("settings", "fonts"); s("t_fonts") { MainTabs() }
            at("settings", "language"); s("t_language") { MainTabs() }
            at("settings", "home_customize"); s("t_home_customize") { MainTabs() }
            for (p in listOf("steel", "emerald", "desert", "ocean", "violet", "midnight", "blossom")) {
                Prefs.setStr("palette", p); at("home"); s("t_pal_$p") { MainTabs() }
            }
            Prefs.setStr("palette", pal)
            at("home"); s("t_home_light", dark = false) { MainTabs() }
            at("home"); s("t_home_en", lang = AppLang.en) { MainTabs() }
            at("home"); s("t_home_ur", lang = AppLang.ur) { MainTabs() }
            at("home"); s("t_home_fr", lang = AppLang.fr) { MainTabs() }
            for ((i, f) in listOf("amiri", "tajawal", "ruqaa", "kufi").withIndex()) runCatching { Prefs.setStr("font", f); at("home", "fonts"); s("t_font_$i") { MainTabs() } }
            Prefs.remove("font")
            // widgets
            val tz = TimeZone.getTimeZone("Asia/Riyadh")
            fun at2(d: Int, h: Int, m: Int): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, d, h, m) }.timeInMillis
            val t = at2(31, 15, 20)
            WSrc.prayerOverride = { x ->
                val c = Calendar.getInstance(tz).apply { timeInMillis = x }; val d = c.get(Calendar.DAY_OF_MONTH)
                listOf("fajr" to (4 to 51), "sunrise" to (6 to 9), "dhuhr" to (11 to 39), "asr" to (14 to 51), "maghrib" to (17 to 9), "isha" to (18 to 39)).map { (k, hm) ->
                    PrayerTime(k, when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" }, at2(d, hm.first, hm.second)) }
            }
            WSrc.placeOverride = "الرياض"
            WSrc.quitOverride = { listOf(QuitApi.Counter("a", L("التدخين"), at2(31, 9, 0) - 12L * 86400_000L, 30, false)) }
            WSrc.quitKnownOverride = true
            WKinds.staticCountdown = true
            val sizes = listOf("small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))
            for (k in listOf(WKind.mixed, WKind.adhkar, WKind.prayer, WKind.combo, WKind.hijri, WKind.moon, WKind.quit, WKind.occasion, WKind.dhikrDay, WKind.poetry)) for ((sn, wh) in sizes) runCatching {
                Shots.save("w_${k.name}_$sn", WKinds.draw(k, wh.first, wh.second, 3f, t, true).bitmap)
            }
        }

        if (want("extra")) {
            runCatching { Shots.save("t_share_dua", ctDhikrImage(CtAdhkar.duas.first { it.kind == "dua" }, null, Palette.emerald)); logf.appendText("ok share\n") }
            at("quit"); s("t_quit_tab") { MainTabs() }
            for (th in listOf("saudi-national", "yemen-unity", "dhul-hijjah", "white-days", "hijri-new-year")) {
                Remote.setConfigForTest(ServerShotsTest.LIVE.replace("\"themes\":{}", "\"themes\":{\"$th\":\"forced\"}"))
                at("home"); s("t_th_$th") { MainTabs() }
            }
            Remote.setConfigForTest(ServerShotsTest.LIVE)
        }
        if (want("server")) {
            Remote.setConfigForTest(ServerShotsTest.LIVE.replace("\"themes\":{}", "\"themes\":{\"ramadan\":\"forced\"}"))
            at("home"); s("t_ramadan_home") { MainTabs() }
            Remote.setConfigForTest(ServerShotsTest.LIVE.replace("\"themes\":{}", "\"themes\":{\"eid-fitr\":\"forced\"}"))
            at("home"); s("t_eid_home") { MainTabs() }
            Remote.setConfigForTest(ServerShotsTest.LIVE.replace("\"messages\":[", "\"messages\":[{\"id\":21,\"type\":\"info\",\"title\":\"جديد في تفاؤل\",\"body\":\"أضفنا أحاديث مختارة في حسن الخلق — جرّبها من الرئيسية.\",\"starts_at\":null,\"ends_at\":null},"))
            Remote.installForTest("hadith-pack", ServerShotsTest.PACK, "مخصص")
            at("home"); s("t_home_msg") { MainTabs() }
            at("home", "server_section", "hadith-pack"); s("t_section") { MainTabs() }
            at("settings", "packs"); s("t_packs") { MainTabs() }
            Remote.installed.value.forEach { Remote.delete(it.id) }
            Remote.setConfigForTest(ServerShotsTest.LIVE)
        }
    }

    @Test fun quitFix() {
        fastIdle()
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        seed()
        try { noSparkles() } catch (e: Throwable) { logf.appendText("noSparkles FAIL $e\n") }
        Prefs.setBool("palette.manual", true); Prefs.setStr("theme.choice", null); Prefs.setStr("palette", "steel"); Prefs.setStr("lang", "ar")
        at("home", "quit"); s("t_quit_tab") { MainTabs() }
        QuitStore.lockEnabled = true; QuitStore.unlocked.value = false
        at("home", "quit"); s("t_quit_locked") { MainTabs() }
        QuitStore.lockEnabled = false; QuitStore.unlocked.value = true
        Prefs.setInt("tsb.count", 0); repeat(21) { CtTasbeeh.increment() }
        at("home", "tasbeeh"); s("t_tasbeeh_entry") { MainTabs() }
    }

    @Test fun widgetsFix() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        seed()
        try { noSparkles() } catch (e: Throwable) { logf.appendText("noSparkles FAIL $e\n") }
        Prefs.setBool("palette.manual", true); Prefs.setStr("palette", "steel"); Prefs.setStr("lang", "ar")
        val tz = TimeZone.getTimeZone("Asia/Riyadh")
        fun at2(d: Int, h: Int, m: Int): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, d, h, m) }.timeInMillis
        val t = at2(31, 15, 20)
        WSrc.prayerOverride = { x ->
            val c = Calendar.getInstance(tz).apply { timeInMillis = x }; val d = c.get(Calendar.DAY_OF_MONTH)
            listOf("fajr" to (4 to 51), "sunrise" to (6 to 9), "dhuhr" to (11 to 39), "asr" to (14 to 51), "maghrib" to (17 to 9), "isha" to (18 to 39)).map { (k, hm) ->
                PrayerTime(k, when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" }, at2(d, hm.first, hm.second)) }
        }
        WSrc.placeOverride = "الرياض"
        WSrc.quitOverride = { listOf(QuitApi.Counter("a", L("التدخين"), at2(31, 9, 0) - 12L * 86400_000L, 30, false)) }
        WSrc.quitKnownOverride = true
        WKinds.staticCountdown = true
        val sizes = listOf("small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))
        for (k in listOf(WKind.prayer, WKind.combo, WKind.mixed)) for ((sn, wh) in sizes) runCatching {
            Shots.save("w_${k.name}_$sn", WKinds.draw(k, wh.first, wh.second, 3f, t, true).bitmap)
        }
        logf.appendText("widgetsFix ok\n")
    }
}
