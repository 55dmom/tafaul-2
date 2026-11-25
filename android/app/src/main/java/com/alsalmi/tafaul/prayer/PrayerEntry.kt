package com.alsalmi.tafaul
// W2 (Prayer) owns this file. Names/signatures kept as declared by core; bodies are the real port (see PrayerCore/PrayerNotif/PrayerUi/ReportUi/ProfileUi).
import androidx.compose.runtime.Composable

object PrayerFeature {
    @Volatile private var done = false
    fun init() {
        if (done) return; done = true
        PNotif.init()
        AppHooks.onInit += { runCatching { PStore.trackStart } }
    }
}
@Composable fun PrayerScreen(r: Route) = PrayerMain()
@Composable fun QiblaScreen(r: Route) = QiblaStyled()          // v4.9.9: tasbeeh / Asma look (same logic)
@Composable fun FastingScreen(r: Route) = FastingMain()
@Composable fun ReportScreen(r: Route) = ReportMain()
@Composable fun ProgressScreen(r: Route) = ProgressMain()
@Composable fun PrayerSettingsScreen(r: Route) = PrayerSettingsMain()
@Composable fun ProfileScreen(r: Route) = ProfileMain()
@Composable fun RemindersScreen(r: Route) = RemindersMain()
/** Home: the prayer card (5 times + live countdown), as on iOS. */
@Composable fun PrayerHomeCard() = PrayerCardView(onOpen = { Nav.go("prayer") })
/** Home header: moon phase button (opens the moon sheet). */
@Composable fun MoonButton() = MoonButtonView()
/** Today's Hijri date line for the Home header (Umm al-Qura), e.g. «الجمعة · ١ جمادى الأولى ١٤٤٨ هـ» (iOS Home: weekday · Hijri). */
fun hijriTodayText(): String = PHijri.weekday() + " · " + PHijri.string()
/** Onboarding step (gender + age range) shown once after the splash; call done() when finished. */
@Composable fun ProfileOnboarding(done: () -> Unit) = OnboardingFlow(done = done)

/** One prayer time. key: fajr | sunrise | dhuhr | asr | maghrib | isha. */
data class PrayerTime(val key: String, val name: String, val time: Long)
/** Prayer data for Home, widgets, other features (on the saved settings: pr.method, pr.madhab, pr.location). */
object PrayerApi {
    /** The day's 6 times (incl. sunrise) for the saved place/method; empty if unavailable. */
    fun day(dayMillis: Long = System.currentTimeMillis()): List<PrayerTime> {
        val t = PStore.times(dayMillis) ?: return emptyList()
        return PSalah.entries.map { PrayerTime(it.name, it.title, t.time(it)) }
    }
    /** Next prayer after `now` (rolls over to tomorrow's Fajr). */
    fun next(now: Long = System.currentTimeMillis()): PrayerTime? = PStore.next(now)?.let { PrayerTime(it.first.name, it.first.title, it.second) }
    /** Place label (city name). */
    fun placeName(): String = PCities.label(PStore.location.name)
    /** Commitment indicator for the current month, 0..100, or null before any data. */
    fun commitmentPercent(): Int? = PCommitment.month(System.currentTimeMillis())?.percent
    /** Hijri date text for a day (Umm al-Qura), localized. */
    fun hijriText(dayMillis: Long = System.currentTimeMillis()): String = PHijri.string(dayMillis)

    // ---- extra helpers (W2): read-only views of the tracker for other features (challenge, widgets)
    /** Time string "h:mm" in the location's time zone (as the prayer card shows). */
    fun timeText(t: Long, ampm: Boolean = false): String = PCalc.timeString(t, PStore.location.timeZone, ampm)
    /** The saved location's time zone. */
    fun timeZone(): java.util.TimeZone = PStore.location.timeZone
    /** key = fajr|dhuhr|asr|maghrib|isha. */
    fun prayed(key: String, dayMillis: Long = System.currentTimeMillis()): Boolean = PSalah.entries.firstOrNull { it.name == key }?.let { PStore.prayed(it, dayMillis) } ?: false
    fun prayedCount(dayMillis: Long = System.currentTimeMillis()): Int = PStore.prayedCount(dayMillis)
    /** index 0..6 = fajrBefore, dhuhrBefore, dhuhrAfter, maghribAfter, ishaAfter, witr, duha. */
    fun sunnahDone(index: Int, dayMillis: Long = System.currentTimeMillis()): Boolean = PSunnah.entries.getOrNull(index)?.let { PStore.sunnahDone(it, dayMillis) } ?: false
    fun fasted(dayMillis: Long = System.currentTimeMillis()): Boolean = PStore.fasted(dayMillis)
    /** Day inside a marked period (female users only). */
    fun excused(dayMillis: Long = System.currentTimeMillis()): Boolean = PProfile.excused(dayMillis)
    fun fullStreak(): Int = PStore.fullStreak()
    /** Hijri (year, month, day) for a day, Umm al-Qura. */
    fun hijri(dayMillis: Long = System.currentTimeMillis()): Triple<Int, Int, Int> = PHijri.fields(dayMillis)
}
/** Moon phase (port of Shared/MoonPhase.swift). */
object MoonApi {
    /** Illuminated fraction 0..1. */
    fun illumination(t: Long = System.currentTimeMillis()): Double = PMoon.at(t).illumination
    /** Localized phase name (8 names, as iOS). */
    fun phaseName(t: Long = System.currentTimeMillis()): String = PMoon.at(t).name
    /** Days until the next full moon. */
    fun daysToFull(t: Long = System.currentTimeMillis()): Double = PMoon.daysToFull(t).toDouble()
    /** Phase angle 0..360 (0 = new, 180 = full), for drawing the lit part. */
    fun phaseAngle(t: Long = System.currentTimeMillis()): Double = PMoon.at(t).phase * 360.0
    /** Extra (W2): the shaded NASA moon photo as a square bitmap (as the app's moon button draws it). */
    fun bitmap(px: Int, t: Long = System.currentTimeMillis()): android.graphics.Bitmap = moonBitmap(PMoon.at(t), px)
}
