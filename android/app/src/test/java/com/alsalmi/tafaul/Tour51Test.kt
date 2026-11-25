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

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import java.io.File

/** 5.1 explainer video (Nov 2 2026): every 5.1 feature, Arabic, 390x844 @3x. Test-only, writes to -Dshots.dir. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class Tour51Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val day = 86_400_000L
    private val riyadh = PLoc("الرياض", 24.7136, 46.6753, "Asia/Riyadh")
    private fun atT(s: String): Long = java.time.LocalDateTime.parse(s).atZone(java.time.ZoneId.of("Asia/Riyadh")).toInstant().toEpochMilli()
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


    private fun base() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        fastIdle()
        seed()
        PStore.location = riyadh; PStore.method = PMethod.ummAlQura
        RecitePlayer.testNoAudio = true
        logf.writeText("")
        try { noSparkles() } catch (e: Throwable) { logf.appendText("noSparkles FAIL $e\n") }
        Prefs.setBool("palette.manual", true); Prefs.setStr("theme.choice", null); Prefs.setStr("palette", "steel")
        Prefs.setStr("lang", "ar"); Prefs.setBool("showTr", true)
        AsmaUi.testInsetsDp = 47 to 34
        TsbUi.testPosterOnly = true
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        base()
        val only = System.getProperty("tour.only")
        fun want(g: String) = only == null || g in only.split(",")
        if (want("home")) {
            Prefs.remove("wird.set"); Wird.start(4, 562); Wird.markRead(562)
            at("home"); if (s("h_home") { MainTabs() }) scroll("h_home", 4)
            FridayMode.testNow = atT("2026-11-06T09:30")
            at("home"); s("h_home_friday") { MainTabs() }
            s("h_friday_card") { ThemedBackground { Column(Modifier.fillMaxSize().padding(top = 80.dp, start = 18.dp, end = 18.dp)) { FridayCard() } } }
            at("home", "reminders"); if (s("h_reminders") { MainTabs() }) scroll("h_reminders", 2)
            FridayMode.testNow = null
        }
        if (want("prayer")) {
            at("home", "prayer"); if (s("p_prayer") { MainTabs() }) scroll("p_prayer", 2)
            at("home", "prayer_settings"); s("p_prayer_settings") { MainTabs() }
            at("home", "adhan"); if (s("p_adhan") { MainTabs() }) scroll("p_adhan", 2)
            val b = PQibla.bearing(riyadh.latitude, riyadh.longitude).toFloat()
            s("p_qibla") { QiblaStyled(fakeHeading = b - 40f) }
            s("p_qibla_aligned") { QiblaStyled(fakeHeading = b - 1f) }
        }
        if (want("quran")) {
            at("home", "mushaf"); s("q_mushaf_home") { MainTabs() }
            Prefs.setBool("mushaf.paged", true)
            s("q_mushaf_p1") { MushafScreen(Route("mushaf", "page=1")) }
            s("q_mushaf_p2") { MushafScreen(Route("mushaf", "page=2")) }
            RecitePlayer.play(MushafData.global(67, 3))
            s("q_mushaf_play") { key(1) { MushafReader(MushafRange(false, 67, focus = MushafData.global(67, 3))) } }
            RecitePlayer.stop()
            s("q_recite_dl") { key(4) { ReciteDownloadsScreen() } }
            at("home", "khatma"); s("q_khatma") { MainTabs() }
            Prefs.remove("wird.set")
            s("q_wird_setup") { key(20) { WirdScreen(Route("wird")) } }
            Wird.start(4, 562); Wird.markRead(562); Wird.markRead(563)
            s("q_wird") { key(21) { WirdScreen(Route("wird")) } }
            s("q_hifz_pick") { key(32) { HifzScreen(Route("hifz")) } }
            Prefs.setInt("kids.total", 7); Prefs.setInt("kids.st.112", 2); Prefs.setInt("kids.st.1", 3); Prefs.setInt("kids.st.114", 1)
            s("q_kids_home", dark = false) { key(10) { KidsScreen(Route("kids")) } }
            s("q_kids_adhkar", dark = false) { key(13) { KidsScreen(Route("kids", "adhkar")) } }
        }
        if (want("adhkar")) {
            at("adhkar"); s("a_adhkar_tab") { MainTabs() }
            CtAdhkar.switchTo(AdhkarSession.sabah); CtAdhkar.resetAll()
            CtAdhkar.items.take(3).forEach { x -> repeat(x.count) { CtAdhkar.tap(x) } }
            CtAdhkar.focus.value = CtAdhkar.items.first { CtAdhkar.left(it) > 0 }.id
            at("adhkar", "adhkar_session", "sabah"); s("a_sabah") { MainTabs() }
            CtAdhkar.switchTo(AdhkarSession.masa); CtAdhkar.resetAll()
            at("adhkar", "adhkar_session", "masa"); s("a_masa") { MainTabs() }
            at("duas"); if (s("a_duas") { MainTabs() }) scroll("a_duas", 1)
            runCatching { Shots.save("a_share_dua", ctDhikrImage(CtAdhkar.duas.first { it.kind == "dua" }, null, Palette.emerald)); logf.appendText("ok share\n") }
            Prefs.setInt("tsb.sel", 0); Prefs.setInt("tsb.target", 33); Prefs.setInt("tsb.count", 21); Prefs.setInt("tsb.total", 4250); Prefs.setInt("tsb.rounds", 37)
            s("a_tasbeeh") { key(5) { CtTasbeehBody51() } }
            Prefs.setInt("asma.idx", 5); Prefs.setBool("asma.done", false)
            s("a_asma") { key(30) { AsmaScreen(Route("asma")) } }
            AsmaQuiz.rnd = java.util.Random(3)
            s("a_asma_quiz") { key(40) { AsmaScreen(Route("asma", "quiz")) } }
            s("a_zad") { key(24) { ZadScreen(Route("zad")) } }
        }
        if (want("trackers")) {
            at("quit"); s("t_quit_tab") { MainTabs() }
            val id = QuitStore.counters.first().id
            at("quit", "quit", "id=$id"); s("t_quit_detail") { MainTabs() }
            QuitStore.lockEnabled = true; QuitStore.unlocked.value = false
            at("quit"); s("t_quit_locked") { MainTabs() }
            QuitStore.lockEnabled = false; QuitStore.unlocked.value = true
            at("home", "habits"); s("t_habits") { MainTabs() }
            at("home", "daily_goals"); s("t_goals") { MainTabs() }
            at("home", "challenge"); s("t_challenge") { MainTabs() }
            at("home", "gratitude"); s("t_gratitude") { MainTabs() }
            at("home", "report"); if (s("t_report") { MainTabs() }) scroll("t_report", 2)
            at("home", "progress"); s("t_progress") { MainTabs() }
            at("home", "fasting"); s("t_fasting") { MainTabs() }
            at("home", "occasions"); s("t_occasions") { MainTabs() }
            at("home", "notes"); s("t_notes") { MainTabs() }
            at("home", "favorites"); s("t_favorites") { MainTabs() }
            at("home", "poems"); s("t_poems") { MainTabs() }
        }
        if (want("look")) {
            at("home", "widget_design"); s("l_widget_design") { MainTabs() }
            at("settings"); if (s("l_settings") { MainTabs() }) scroll("l_settings", 2)
            at("settings", "theme"); s("l_theme") { MainTabs() }
            at("settings", "fonts"); s("l_fonts") { MainTabs() }
            at("settings", "language"); s("l_language") { MainTabs() }
            at("settings", "home_customize"); s("l_home_customize") { MainTabs() }
            at("settings", "about"); if (s("l_about") { MainTabs() }) scroll("l_about", 3)
            at("home", "contact"); s("l_contact") { MainTabs() }
            Prefs.setStr("dal.code", "K7QM2X"); Prefs.setInt("dal.opens", 12); Prefs.setInt("dal.installs", 4)
            s("l_dal") { key(40) { DalScreen(Route("dal")) } }
            for (p in listOf("emerald", "desert", "ocean", "violet", "blossom")) { Prefs.setStr("palette", p); at("home"); s("l_pal_$p") { MainTabs() } }
            Prefs.setStr("palette", "steel")
            at("home"); s("l_home_light", dark = false) { MainTabs() }
            for (lg in listOf(AppLang.en, AppLang.fr, AppLang.ur, AppLang.zh, AppLang.id, AppLang.ru)) { at("home"); s("l_home_${lg.code}", lang = lg) { MainTabs() } }
            // widgets
            Prefs.setStr("lang", "ar")
            val tz = TimeZone.getTimeZone("Asia/Riyadh")
            fun at2(d: Int, h: Int, m: Int): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.NOVEMBER, d, h, m) }.timeInMillis
            val t = at2(2, 15, 20)
            WSrc.prayerOverride = { x ->
                val c = Calendar.getInstance(tz).apply { timeInMillis = x }; val d = c.get(Calendar.DAY_OF_MONTH)
                listOf("fajr" to (4 to 55), "sunrise" to (6 to 13), "dhuhr" to (11 to 39), "asr" to (14 to 49), "maghrib" to (17 to 5), "isha" to (18 to 35)).map { (k, hm) ->
                    PrayerTime(k, when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" }, at2(d, hm.first, hm.second)) }
            }
            WSrc.placeOverride = "الرياض"
            WSrc.quitOverride = { listOf(QuitApi.Counter("a", L("التدخين"), at2(2, 9, 0) - 12L * 86400_000L, 30, false)) }
            WSrc.quitKnownOverride = true
            WKinds.staticCountdown = true
            val sizes = listOf("small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))
            for (k in listOf(WKind.prayer, WKind.combo, WKind.hijri, WKind.moon, WKind.adhkar, WKind.quit, WKind.mixed, WKind.asmaDay)) for ((sn, wh) in sizes) runCatching {
                Shots.save("w_${k.name}_$sn", WKinds.draw(k, wh.first, wh.second, 3f, t, true).bitmap)
            }.onFailure { logf.appendText("FAIL w_${k.name}_$sn $it\n") }
            Prefs.setInt("tsb.count", 21); Prefs.setInt("tsb.rounds", 3)
            runCatching { Shots.save("w_tasbeeh_small", TsbWidget.draw(170f, 170f, 3f, true)) }
        }
        AsmaUi.testInsetsDp = null; TsbUi.testPosterOnly = false
    }

    /** 30 fps transparent UI frames for the scene screens (composited over the app's own bundled background video): T tasbeeh taps, K qibla turning, Z zad. */
    @Test fun frames() {
        rule.mainClock.autoAdvance = false
        val holder = mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { holder.value?.let { c -> Shots.Frame(true, c) } }
        base()
        TsbUi.testPosterOnly = false
        rule.runOnUiThread { rule.activity.window.setBackgroundDrawable(ColorDrawable(0)) }
        TsbUi.testNoBackground = true
        val out = File(System.getProperty("t51.frames") ?: "/tmp/t51/frames").apply { mkdirs() }
        val segOnly = System.getProperty("t51.seg") ?: "TKZ"
        val heading = mutableFloatStateOf(0f)
        val b = PQibla.bearing(riyadh.latitude, riyadh.longitude).toFloat()
        data class Seg(val name: String, val frames: Int, val content: @Composable () -> Unit, val ev: (Int) -> Unit)
        val segs = listOf(
            Seg("T", 180, { CtTasbeehBody51() }) { f -> if (f in (0 until 13).map { 24 + it * 11 }) TsbUi.tapHook?.invoke() },
            Seg("K", 150, { QiblaStyled(fakeHeading = heading.floatValue) }) { f ->
                val p = (f / 110f).coerceIn(0f, 1f); val e = 1f - (1f - p) * (1f - p) * (1f - p)
                heading.floatValue = (b - 75f) + 74.5f * e
            },
            Seg("Z", 4, { ZadScreen(Route("zad")) }) { },
        )
        for (s in segs.filter { it.name in segOnly }) {
            Prefs.setStr("lang", "ar"); Prefs.setStr("appearance", "dark")
            Prefs.setInt("tsb.sel", 0); Prefs.setInt("tsb.target", 33); Prefs.setInt("tsb.count", 24); Prefs.setInt("tsb.total", 4250); Prefs.setInt("tsb.rounds", 37)
            holder.value = null; repeat(3) { rule.mainClock.advanceTimeByFrame() }
            if (s.name == "K") heading.floatValue = b - 75f
            holder.value = { key(s.name) { s.content() } }
            repeat(20) { rule.mainClock.advanceTimeBy(33) }
            for (f in 0 until s.frames) {
                rule.runOnUiThread { s.ev(f) }
                rule.mainClock.advanceTimeBy(33)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(33))
                val bm = grab2(0.6f)
                File(out, "${s.name}_%04d.png".format(f)).outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bm.recycle(); if (f % 15 == 0) { System.gc(); System.runFinalization() }
            }
        }
        TsbUi.testNoBackground = false
        AsmaUi.testInsetsDp = null
    }
    private fun grab2(scale: Float): Bitmap {
        var bb: Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val full = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
            bb = Bitmap.createScaledBitmap(full, (v.width * scale).toInt() / 2 * 2, (v.height * scale).toInt() / 2 * 2, true); full.recycle()
        }
        return bb!!
    }
}
