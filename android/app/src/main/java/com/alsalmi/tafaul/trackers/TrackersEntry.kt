package com.alsalmi.tafaul
// W4 (Trackers) owns this file and trackers/*.kt.
// Screens: Quit.kt (QuitTab, QuitScreen, QuitApi), Habits.kt, Challenge.kt, DailyGoals.kt, Gratitude.kt; helpers in TrkCommon.kt.

object TrackersFeature {
    fun init() {
        // iOS Notifications.plan: habits.daily / goals.daily / grat.daily (each feature plans its own id on Android).
        AppHooks.replanReminders += { _ -> planAll() }
        AppHooks.onInit += { _ -> runCatching { if (!Prefs.has("quit.widget")) QuitStore.publishWidget() } }
        AppHooks.onForeground += { _ -> runCatching { QuitStore.unlocked.value = QuitStore.unlocked.value; ChallengeStore.check() } }
    }
    fun planAll() {
        runCatching { HabitStore.plan() }
        runCatching { DailyGoalsStore.plan() }
        runCatching { GratitudeStore.plan() }
    }
}

/** Home tile subtitle for «تحدي الأسبوع»: this week's challenge (iOS: ChallengeStore.def.title). */
fun challengeHomeLine(): String? = runCatching { ChallengeStore.def.title }.getOrNull()
/** «هدف اليوم»: "done/count" when goals are chosen. */
fun dailyGoalsHomeLine(): String? = runCatching { DailyGoalsStore.chosen.takeIf { it.isNotEmpty() }?.let { "${trkN(DailyGoalsStore.doneToday)}/${trkN(it.size)}" } }.getOrNull()
/** «نِعم اليوم»: «🔥 N يوم» while a streak runs. */
fun gratitudeHomeLine(): String? = runCatching { GratitudeStore.streak.takeIf { it > 0 }?.let { L("🔥 {0} يوم", trkN(it)) } }.getOrNull()
/** «عاداتي»: "done/count". */
fun habitsHomeLine(): String? = runCatching { HabitStore.habits.takeIf { it.isNotEmpty() }?.let { "${trkN(HabitStore.doneToday)}/${trkN(it.size)}" } }.getOrNull()
