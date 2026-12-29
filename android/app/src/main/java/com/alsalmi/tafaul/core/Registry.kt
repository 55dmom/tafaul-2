package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * ROUTE TABLE — the single place that maps route names to screens. Owned by core.
 * Feature entry composables live in the feature files (see each feature's Entry file); their names are fixed.
 */
@Composable
fun TabRoot(tab: String) = when (tab) {
    "quit" -> QuitTab()
    "adhkar" -> AdhkarTab()
    "duas" -> DuasTab()
    "settings" -> SettingsScreen()
    "contact" -> ContactScreen()
    // v4.8.1: a dashboard tab that is a Home tile → the same screen the tile opens, as this tab's root
    else -> if (tab != "home" && tab in NavCfg.allowed) RouteScreen(Route(tab)) else HomeScreen()
}

@Composable
fun RouteScreen(r: Route) = when (r.name) {
    // W1 Quran
    "mushaf" -> MushafScreen(r)
    "khatma" -> KhatmaScreen(r)
    // W2 Prayer
    "prayer" -> PrayerScreen(r)
    "qibla" -> QiblaScreen(r)
    "fasting" -> FastingScreen(r)
    "report" -> ReportScreen(r)
    "progress" -> ProgressScreen(r)
    "prayer_settings" -> PrayerSettingsScreen(r)
    "profile" -> ProfileScreen(r)
    "reminders" -> RemindersScreen(r)
    "adhan" -> AdhanScreen()                    // v4.9.6-adhan
    // W3 Content
    "adhkar_session" -> AdhkarSessionScreen(r)
    "hisn" -> HisnMuslimScreen(r)              // v5.4 «حصن المسلم» كاملاً
    "tasbeeh" -> TasbeehScreen(r)
    "asma" -> AsmaScreen(r)                    // v4.9.7 «أسماء الله الحسنى»
    // v5.0
    "recite_dl" -> ReciteDownloadsScreen()
    "zad" -> ZadScreen(r)
    "kids" -> KidsScreen(r)
    "wird" -> WirdScreen(r)
    "hifz" -> HifzScreen(r)
    "dal" -> DalScreen(r)
    "favorites" -> FavoritesScreen(r)
    "poems" -> PoemsScreen(r)
    "occasions" -> OccasionsScreen(r)
    "calendar" -> CalendarScreen(r)
    "story_card" -> StoryCardScreen(r)
    "home_bg" -> HomeBgScreen(r)
    "notes" -> NotesScreen(r)
    "sources" -> SourcesScreen(r)
    // W4 Trackers
    "quit" -> QuitScreen(r)
    "habits" -> HabitsScreen(r)
    "challenge" -> ChallengeScreen(r)
    "daily_goals" -> DailyGoalsScreen(r)
    "gratitude" -> GratitudeScreen(r)
    // W5 Widgets
    "widget_design" -> WidgetDesignScreen(r)
    // W6 Server & account
    "packs" -> PacksScreen(r)
    "server_section" -> ServerSectionScreen(r)
    // core
    "duas" -> DuasTab()
    "adhkar" -> AdhkarTab()
    "settings" -> SettingsScreen()
    "theme" -> ThemeScreen()
    "fonts" -> FontScreen()
    "language" -> LanguageScreen()
    "home_customize" -> HomeCustomizeScreen()
    "about" -> AboutScreen()
    "developer" -> DeveloperScreen()
    "licenses" -> LicensesScreen()
    "app_links" -> AppLinksScreen()          // v5.4: Telegram channel + download link, editable
    "backup" -> BackupScreen()               // v5.4: full local backup export / restore
    "countries" -> CountriesScreen(r)          // v4.5 (hidden unless show_countries)
    "app_icon" -> AppIconScreen()
    // v5.1: «صفحات» / «ذكرني» are gone — an old link lands on «الإقلاع»; «تواصل معنا» = the Telegram channel
    "pages", "pages_profile", "pages_compose", "pages_comments", "pages_terms", "pages_verify", "story_compose", "story_view", "share_inapp" -> QuitScreen(Route("quit"))
    "contact" -> ContactScreen()
    else -> Screen(r.name) { EmptyState("question", "slate", r.name) }
}

/** Every feature's init (register hooks, reminders, widget refreshers, notification actions). Called from App.init. */
object Features {
    fun initAll() {
        runCatching { QuranFeature.init() }; runCatching { PrayerFeature.init() }; runCatching { ContentFeature.init() }
        runCatching { TrackersFeature.init() }; runCatching { WidgetsFeature.init() }; runCatching { ServerFeature.init() }
        runCatching { Adhan.init() }
        runCatching { V62.init() }
    }
}

/** A Home grid tile (built-in or from a content pack). */
data class HomeTileSpec(val id: String, val title: String, val icon: String, val color: String, val subtitle: String? = null, val onClick: () -> Unit)

/** Placeholder used by stubs until a feature is ported. */
@Composable
fun Stub(title: String) = Screen(title) { EmptyState("hourglass", "amber", title, "…") }
