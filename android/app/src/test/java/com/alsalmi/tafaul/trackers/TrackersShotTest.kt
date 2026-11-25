package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TrackersShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val day = 86_400_000L
    private val now get() = System.currentTimeMillis()

    /** A bottom-sheet look-alike (the real ModalBottomSheet is its own window, not in the activity capture). */
    @Composable private fun SheetFrame(content: @Composable ColumnScope.() -> Unit) {
        ThemedBackground {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) {
                Column(Modifier.fillMaxWidth().padding(top = 70.dp).fillMaxHeight().background(if (tt().dark) Color(0xFF15191F) else Color(0xFFF7F7F9), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }

    private fun seed() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        QuitStore.autoAuth = false
        QuitStore.counters = listOf(
            QuitCounter(name = L("التدخين"), icon = QuitPreset.smoking.icon, start = now - 12 * day - 5 * 3600_000L - 23 * 60_000L, goal = 30, best = 9.0 * 86400, resets = 2),
            QuitCounter(name = L("المواد الإباحية"), icon = QuitPreset.porn.icon, start = now - 47 * day, goal = 60, discreet = true, celebratedGoal = 30),
        )
        // habits with history
        val hs = HabitStore.presets.take(5).mapIndexed { i, p -> Habit(name = p.first, emoji = p.second, created = now - 40 * day) }
        HabitStore.habits = hs
        val log = HashMap<String, List<String>>()
        for (d in 0..30) { val k = TrkDay.key(now - d * day); log[k] = hs.filterIndexed { i, _ -> (d + i) % (i + 2) != 0 || d < 4 }.map { it.id }.let { if (d == 0) it.take(3) else it } }
        HabitStore.log = log
        // challenge: accepted, some days done
        val wk = TrkDay.key(TrkDay.weekStart())
        val past = (0 until 7).map { TrkDay.addDays(TrkDay.weekStart(), it) }.filter { it <= now }.map { TrkDay.key(it) }
        ChallengeStore.weeks = mapOf(wk to ChWeekState(3, accepted = true, manual = past.dropLast(1)))
        ChallengeStore.badges = listOf(
            ChBadge(1, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -7)), now - 3 * day), ChBadge(0, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -14)), now - 10 * day),
            ChBadge(7, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -21)), now - 17 * day), ChBadge(9, TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -28)), now - 24 * day))
        // daily goals: history over the last weeks
        val chosen = DailyGoalsStore.goals.filter { it.on }.map { it.id }
        val days = HashMap<String, DDay>()
        for (d in 1..40) if (d % 7 != 3) days[TrkDay.key(now - d * day)] = DDay(chosen, if (d % 5 == 0) chosen.take(3) else chosen)
        days[TrkDay.key(now)] = DDay(chosen, chosen.take(4))
        DailyGoalsStore.set(DailyGoalsStore.goals, days)
        // gratitude
        GratitudeStore.set(TrkDay.key(now), listOf("قهوة الصباح مع أمي", "خلصت مشروع الشغل", ""))
        GratitudeStore.set(TrkDay.key(now - day), listOf("صليت الفجر في المسجد", "اتصل علي صديق قديم", "جو المطر الحلو"))
        GratitudeStore.set(TrkDay.key(now - 2 * day), listOf("عشاء مع العائلة", "", ""))
        GratitudeStore.set(TrkDay.key(now - 3 * day), listOf("مشيت ساعة على البحر", "قرأت كتاب جديد", ""))
        GratitudeStore.set(TrkDay.key(now - 5 * day), listOf("الحمد لله على الصحة", "", ""))
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        seed()
        for ((suffix, dark, lang) in listOf(Triple("", true, AppLang.ar), Triple("_light", false, AppLang.ar), Triple("_en", true, AppLang.en))) {
            Shots.shot(rule, "trackers_quit_list$suffix", dark, lang) { QuitTab() }
            val id = QuitStore.counters.first().id
            Shots.shot(rule, "trackers_quit_detail$suffix", dark, lang) { QuitScreen(Route("quit", "id=$id")) }
            Shots.shot(rule, "trackers_quit_add$suffix", dark, lang) { SheetFrame { AddQuitSheet() } }
            Shots.shot(rule, "trackers_quit_nextgoal$suffix", dark, lang) { SheetFrame { NextGoalSheet(id) } }
            Shots.shot(rule, "trackers_habits$suffix", dark, lang) { HabitsScreen(Route("habits")) }
            Shots.shot(rule, "trackers_habits_add$suffix", dark, lang) { SheetFrame { AddHabitSheet() } }
            Shots.shot(rule, "trackers_challenge$suffix", dark, lang) { ChallengeScreen(Route("challenge")) }
            Shots.shot(rule, "trackers_goals$suffix", dark, lang) { DailyGoalsScreen(Route("daily_goals")) }
            Shots.shot(rule, "trackers_goals_editor$suffix", dark, lang) { SheetFrame { GoalsEditor() } }
            Shots.shot(rule, "trackers_gratitude$suffix", dark, lang) { GratitudeScreen(Route("gratitude")) }
        }
        // locked
        QuitStore.lockEnabled = true; QuitStore.unlocked.value = false
        Shots.shot(rule, "trackers_quit_locked") { QuitTab() }
        Shots.shot(rule, "trackers_quit_locked_light", dark = false) { QuitTab() }
        QuitStore.lockEnabled = false
        // challenge with this week's badge earned (all required days done)
        val wk = TrkDay.key(TrkDay.weekStart())
        ChallengeStore.weeks = mapOf(wk to ChWeekState(5, accepted = true, manual = (0 until 7).map { TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), it)) }, badged = true))
        ChallengeStore.badges = listOf(ChBadge(5, wk, now)) + ChallengeStore.badges
        Shots.shot(rule, "trackers_challenge_badge") { ChallengeScreen(Route("challenge")) }
        Shots.shot(rule, "trackers_challenge_badge_light", dark = false) { ChallengeScreen(Route("challenge")) }
        Shots.save("trackers_badge_share", BadgeCard.render(ChallengeDef.by(5), ChallengeStore.range(wk)))
        Prefs.setStr("lang", "en")
        Shots.save("trackers_badge_share_en", BadgeCard.render(ChallengeDef.by(0), ChallengeStore.range(wk)))
        // gratitude search + editor
        Shots.shot(rule, "trackers_gratitude_editor") { SheetFrame { GratitudeEditor(GratitudeStore.days[1]) } }
        Shots.shot(rule, "trackers_home_tile") { Screen("Home") { ChallengeHomeTile(); HabitsSummary(); QuitProgressCard() } }
    }

    @Test fun logic() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val fri = java.util.GregorianCalendar(2026, 9, 23, 15, 0).timeInMillis
        org.junit.Assert.assertEquals("2026-10-17", TrkDay.key(TrkDay.weekStart(fri)))
        val sat = java.util.GregorianCalendar(2026, 9, 17, 0, 5).timeInMillis
        org.junit.Assert.assertEquals("2026-10-17", TrkDay.key(TrkDay.weekStart(sat)))
        // quit json round-trip (iOS shape: seconds since 2001)
        val c = QuitCounter(name = "x", icon = "lungs.fill", start = 1_700_000_000_000L, goal = 60, best = 123.0, resets = 2, discreet = true)
        val back = QuitCounter.of(org.json.JSONObject(c.json().toString()))
        org.junit.Assert.assertEquals(c, back)
        org.junit.Assert.assertEquals(1_700_000_000.0 - 978307200.0, c.json().getDouble("start"), 0.001)
        // prayer records read with the iOS keys
        val k = TrkDay.key()
        Prefs.setStr("pr.records", org.json.JSONObject().put(k, 0x1F or (1 shl 21)).toString())
        Prefs.setStrList("fast.days", listOf(k)); Prefs.setStrList("adhkar.done.sabah", listOf(k)); Prefs.setStrList("adhkar.done.masa", listOf(k))
        val now = System.currentTimeMillis()
        org.junit.Assert.assertTrue(TrackRecords.prayedFajr(now) && TrackRecords.complete(now) && TrackRecords.witr(now) && TrackRecords.fasted(now) && TrackRecords.adhkar("masa", now))
        // challenge auto-check: «الصلوات الخمس» counts today automatically
        ChallengeStore.weeks = mapOf(TrkDay.key(TrkDay.weekStart()) to ChWeekState(7, accepted = true))
        org.junit.Assert.assertTrue(ChallengeStore.done(now))
        // daily goals weekly streak: 5 complete days in each of the last 2 full weeks + this week → streak ≥ 2
        val ids = DailyGoalsStore.chosen.map { it.id }
        val days = HashMap<String, DDay>()
        for (w in 1..2) for (d in 0 until 5) days[TrkDay.key(TrkDay.addDays(TrkDay.weekStart(), -7 * w + d))] = DDay(ids, ids)
        DailyGoalsStore.set(DailyGoalsStore.goals, days)
        org.junit.Assert.assertEquals(2, DailyGoalsStore.streak)
        // gratitude stays in its own file, never in Prefs
        GratitudeStore.set(k, listOf("a", "", ""))
        org.junit.Assert.assertTrue(Prefs.keys().none { Prefs.str(it)?.contains("\"lines\"") == true })
        org.junit.Assert.assertEquals(1, GratitudeStore.streak)
        // the locked section publishes no names to the widget
        QuitStore.lockEnabled = true
        org.junit.Assert.assertNull(QuitApi.widgetItems())
        org.junit.Assert.assertFalse(org.json.JSONObject(Prefs.str("quit.widget")!!).has("items"))
        QuitStore.lockEnabled = false
    }
}
