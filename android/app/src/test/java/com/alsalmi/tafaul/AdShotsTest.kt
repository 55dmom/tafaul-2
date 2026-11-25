package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Calendar
import java.util.TimeZone

/** Marketing screenshots in the male (steel) and female (blossom) palettes. Test-only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class AdShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val day = 86_400_000L
    private val now get() = System.currentTimeMillis()
    private fun at(tab: String, route: String? = null) { Nav.tab.value = tab; Nav.stack(tab).clear(); route?.let { Nav.stack(tab).add(Route(it)) } }

    private fun seed() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setBool("pf.done", true); Prefs.setInt("pf.age", 2)
        Prefs.setBool("acct.welcomeDone", true)
        // trackers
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
        val chosen = DailyGoalsStore.goals.filter { it.on }.map { it.id }
        val days = HashMap<String, DDay>()
        for (d in 1..40) if (d % 7 != 3) days[TrkDay.key(now - d * day)] = DDay(chosen, if (d % 5 == 0) chosen.take(3) else chosen)
        days[TrkDay.key(now)] = DDay(chosen, chosen.take(4))
        DailyGoalsStore.set(DailyGoalsStore.goals, days)
        // prayer
        Prefs.setStr("pr.records", null)
        Prefs.setLong("trackStart", PDay.add(PDay.today(), -40))
        for (i in 0..35) { val d = PDay.add(now, -i); for ((j, p) in PSalah.five.withIndex()) if ((i + j) % 6 != 0 || i < 4) { if (i > 0 || j < 2) PStore.set(p, d, true) }
            if (i % 2 == 0) PStore.toggleSunnah(PSunnah.witr, d); if (i % 3 == 0) PStore.toggleSunnah(PSunnah.fajrBefore, d) }
        Prefs.setStrList("adhkar.done.sabah", (0..20 step 2).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setStrList("adhkar.done.masa", (0..20 step 3).map { PDay.of(PDay.add(now, -it)) })
        Prefs.setInt("tsb.total", 4250)
        Prefs.setIntList("favorites", listOf(Phrases.all[3].id, Phrases.all[10].id))
        PhraseStore.set(Phrases.all.first { it.kind == Kind.dhikr })
        // quran
        MushafData.load()
        for (k in listOf("mushaf.stop", "mushaf.stopAt", "mushaf.last", "khatma.remOn")) if (Prefs.has(k)) Prefs.remove(k)
        FileStore.delete("quran/khatma.json"); Khatma.reload(); MushafMarks.reload(); MushafStop.clear()
        Khatma.start(30, LocalDate.now().minusDays(4))
        Khatma.markRead((1..104).toList())
        Celebrate.dismiss()
        MushafMarks.setLast(MushafData.global(18, 10))
        MushafStop.set(MushafData.global(2, 255))
    }

    private fun widgets(tag: String) {
        val tz = TimeZone.getTimeZone("Asia/Riyadh")
        fun at(d: Int, h: Int, m: Int): Long = Calendar.getInstance(tz).apply { clear(); set(2026, Calendar.OCTOBER, d, h, m) }.timeInMillis
        val t = at(23, 15, 20)
        WSrc.prayerOverride = { x ->
            val c = Calendar.getInstance(tz).apply { timeInMillis = x }; val d = c.get(Calendar.DAY_OF_MONTH)
            listOf("fajr" to (4 to 41), "sunrise" to (5 to 58), "dhuhr" to (11 to 34), "asr" to (14 to 52), "maghrib" to (17 to 9), "isha" to (18 to 39)).map { (k, hm) ->
                PrayerTime(k, when (k) { "fajr" -> "الفجر"; "sunrise" -> "الشروق"; "dhuhr" -> "الظهر"; "asr" -> "العصر"; "maghrib" -> "المغرب"; else -> "العشاء" }, at(d, hm.first, hm.second)) }
        }
        WSrc.placeOverride = "الرياض"
        WSrc.occasionsOverride = { _ -> listOf(OccasionsApi.Next("ramadan", L("رمضان"), 108, WHijri.string(at(23, 12, 0) + 108L * 86400_000L), null)) }
        WSrc.quitOverride = { listOf(QuitApi.Counter("a", L("التدخين"), at(23, 9, 0) - 12L * 86400_000L, 30, false), QuitApi.Counter("b", L("الأغاني"), at(23, 9, 0) - 47L * 86400_000L, 60, false)) }
        WSrc.quitKnownOverride = true
        WKinds.staticCountdown = true
        val sizes = listOf("small" to (155f to 155f), "medium" to (330f to 155f), "large" to (330f to 330f))
        for (dark in listOf(true, false)) for (k in listOf(WKind.mixed, WKind.adhkar, WKind.prayer, WKind.combo, WKind.hijri, WKind.moon, WKind.quit, WKind.occasion, WKind.dhikrDay)) for ((sn, wh) in sizes) {
            Shots.save("ad_${tag}_w_${k.name}_${sn}_${if (dark) "dark" else "light"}", WKinds.draw(k, wh.first, wh.second, 2.6f, t, dark).bitmap)
        }
    }

    private fun run(tag: String, palette: String, gender: String) {
        fastIdle()
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        seed()
        Prefs.setStr("pf.gender", gender)
        Prefs.setBool("palette.manual", false); Prefs.setStr("theme.choice", null)
        Prefs.setStr("palette", palette)
        Prefs.setStr("lang", "ar")
        val logf = java.io.File("/home/user/tab/tasks/28065658-85e3-42d8-aaca-d0803e985a21/adshots_$tag.txt")
        logf.writeText("")
        for (dark in listOf(true, false)) {
            val m = if (dark) "dark" else "light"
            fun s(n: String, content: @androidx.compose.runtime.Composable () -> Unit): Boolean = try {
                Shots.shot(rule, "ad_${tag}_${n}_$m", dark, AppLang.ar, content); logf.appendText("ok $n $m\n"); true
            } catch (e: Throwable) { logf.appendText("FAIL $n $m ${e.javaClass.simpleName}\n"); false }
            at("home", "prayer"); s("prayer") { MainTabs() }
            s("prayer_plain") { PrayerMain() }
            s("qibla") { QiblaMain(fakeHeading = 230f) }
            s("mushaf_p1") { MushafScreen(Route("mushaf", "page=1")) }
            s("mushaf_p42") { MushafScreen(Route("mushaf", "page=42")) }
            s("mushaf_home") { MushafScreen(Route("mushaf")) }
            s("khatma") { KhatmaScreen(Route("khatma")) }
            CtAdhkar.switchTo(AdhkarSession.sabah); CtAdhkar.resetAll()
            CtAdhkar.items.take(3).forEach { x -> repeat(x.count) { CtAdhkar.tap(x) } }
            CtAdhkar.focus.value = CtAdhkar.items.first { CtAdhkar.left(it) > 0 }.id
            s("adhkar_session") { AdhkarSessionScreen(Route("adhkar_session", "sabah")) }
            s("adhkar_tab") { AdhkarTab() }
            Prefs.setInt("tsb.count", 0); repeat(21) { CtTasbeeh.increment() }
            s("tasbeeh") { TasbeehScreen(Route("tasbeeh")) }
            s("quit_tab") { QuitTab() }
            val id = QuitStore.counters.first().id
            s("quit_detail") { QuitScreen(Route("quit", "id=$id")) }
            s("habits") { HabitsScreen(Route("habits")) }
            s("goals") { DailyGoalsScreen(Route("daily_goals")) }
            s("widget_design") { WidgetDesignScreen(Route("widget_design")) }
            at("duas"); s("duas") { MainTabs() }
            at("settings", "theme"); s("theme") { MainTabs() }
            at("home")
            val home = { s("home") { MainTabs() } }
            if (!home()) {
                FileStore.delete("quran/khatma.json"); Khatma.reload()
                if (!home()) {
                    QuitStore.counters = emptyList()
                    if (!home()) { HabitStore.habits = emptyList(); HabitStore.log = HashMap(); home() }
                }
            }
        }
        widgets(tag)
    }


    private fun fastIdle() = try {
        val c = Class.forName("androidx.test.espresso.IdlingPolicies")
        for (m in listOf("setMasterPolicyTimeout", "setIdlingResourceTimeout")) c.getMethod(m, Long::class.javaPrimitiveType, java.util.concurrent.TimeUnit::class.java).invoke(null, 6L, java.util.concurrent.TimeUnit.SECONDS)
    } catch (e: Throwable) { println("fastIdle: $e") }

    @Test fun male() = run("steel", "steel", "male")
    @Test fun female() = run("blossom", "blossom", "female")
}
