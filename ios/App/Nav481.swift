
import SwiftUI

// MARK: - 4.8.1 b38: the bottom bar, «صفحات» and «تواصل معنا» from the dashboard (/v1/config "nav", all optional).
// No "nav" (or nothing valid in it) → the 5.1 bar: الإقلاع · أذكاري · الرئيسية · دعائي · الإعدادات («الإقلاع» in the slot «صفحات» had).
// The config is cached on disk with the rest of /v1/config, so the bar does not jump at launch.

struct NavConfig481: Equatable {
    var tabs: [String]? = nil
    var hidePages = false
    var contactTitle: String? = nil
    var contactTitles: [String: String] = [:]

    init?(_ any: Any?) {
        guard let j = any as? [String: Any] else { return nil }
        if let t = j["tabs"] as? [Any] {
            var out: [String] = []
            for x in t { if var id = x as? String { if id == "pages" { id = "quit" }; if Nav481.known.contains(id), !out.contains(id) { out.append(id) } } }   // v5.1: a dashboard bar with «صفحات» gets «الإقلاع» in that slot
            if !out.isEmpty { tabs = Array(out.prefix(6)) }
        }
        hidePages = (j["hide_pages"] as? Bool) == true
        if let s = j["contact_title"] as? String {
            let v = s.trimmingCharacters(in: .whitespacesAndNewlines)
            if !v.isEmpty { contactTitle = String(v.prefix(40)) }
        }
        if let m = j["contact_titles"] as? [String: Any] {
            for (k, v) in m { if let s = v as? String, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { contactTitles[k.lowercased()] = String(s.prefix(40)) } }
        }
        if tabs == nil && !hidePages && contactTitle == nil && contactTitles.isEmpty { return nil }
    }
}

enum Nav481 {
    static let defaultTabs = ["quit", "adhkar", "home", "duas", "settings"]   // v5.1 b52: «الإقلاع» where «صفحات» was
    static let known: Set<String> = ["home", "quit", "adhkar", "duas", "settings", "mushaf", "prayer", "khatma", "tasbeeh", "qibla",
                                     "contact", "habits", "favorites", "notes"]

    /// The bar for this config: 1–6 known ids, «صفحات» removed when hidden, never empty.
    static func tabs(_ c: RemoteConfig) -> [String] {
        var t = c.nav?.tabs ?? defaultTabs
        if t.isEmpty { t = defaultTabs }
        return Array(t.prefix(6))
    }
    static var current: [String] { tabs(Remote.shared.config) }

    static func tag(_ id: String) -> Int {
        switch id {
        case "home": return 0
        case "quit": return 10
        case "adhkar": return 2
        case "duas": return 12
        case "settings": return 13
        case "mushaf": return 20
        case "prayer": return 21
        case "khatma": return 22
        case "tasbeeh": return 23
        case "qibla": return 24
        case "contact": return 25
        case "habits": return 26
        case "favorites": return 27
        case "notes": return 28
        default: return 0
        }
    }
    /// The bar id a route opens as a tab (when that tab is in the bar).
    static func tabID(_ r: Route) -> String? {
        switch r {
        case .home: return "home"
        case .quit: return "quit"
        case .adhkar: return "adhkar"
        case .duas: return "duas"
        case .settings: return "settings"
        case .mushaf: return "mushaf"
        case .prayer: return "prayer"
        case .khatma: return "khatma"
        case .tasbeeh: return "tasbeeh"
        case .qibla: return "qibla"
        case .contact: return "contact"
        case .habits: return "habits"
        case .favorites: return "favorites"
        case .notes: return "notes"
        default: return nil
        }
    }
    /// The tab that opens first: الرئيسية when it is in the bar, else the first tab.
    static func startTag(_ tabs: [String]) -> Int { tabs.contains("home") ? 0 : tag(tabs.first ?? "home") }
    /// A tab whose root is a NavigationStack we own (pushes from other screens land there when الرئيسية is not in the bar).
    static func pushHost(_ tabs: [String], current: Int) -> Int? {
        if tabs.contains("home") { return 0 }
        let stackable = tabs.filter { $0 != "adhkar" && $0 != "duas" }
        if let t = stackable.first(where: { tag($0) == current }) { return tag(t) }
        return stackable.first.map(tag)
    }

    /// «تواصل معنا» title: the dashboard's text for the app language, else the built-in translation.
    static var contactTitle: String {
        let n = Remote.shared.config.nav
        let code = Lang.current.rawValue.lowercased()
        let base = code.split(separator: "-").first.map(String.init) ?? code
        if let m = n?.contactTitles, let s = m[code] ?? m[base] { return s }
        if let s = n?.contactTitle { return s }
        return L("تواصل معنا")
    }

    static func label(_ id: String) -> String {
        switch id {
        case "home": return L("الرئيسية")
        case "quit": return L("الإقلاع")
        case "adhkar": return L("أذكاري")
        case "duas": return L("دعائي")
        case "settings": return L("الإعدادات")
        case "mushaf": return L("المصحف")
        case "prayer": return L("الصلاة")
        case "khatma": return L("ختمتي")
        case "tasbeeh": return L("المسبحة")
        case "qibla": return L("القبلة")
        case "contact": return contactTitle
        case "habits": return L("عاداتي")
        case "favorites": return L("المفضلة")
        case "notes": return L("ملاحظاتي")
        default: return id
        }
    }
    static func symbol(_ id: String) -> String {
        switch id {
        case "quit": return "leaf.fill"
        case "mushaf": return "book.fill"
        case "prayer": return "clock.fill"
        case "khatma": return "book.circle.fill"
        case "tasbeeh": return "circle.hexagongrid.fill"
        case "qibla": return "location.north.line.fill"
        case "contact": return "bubble.left.and.bubble.right.fill"
        case "habits": return "checklist"
        case "favorites": return "star.fill"
        case "notes": return "note.text"
        default: return "circle.fill"
        }
    }
}

/// Every pushed screen (Home stack and the extra bar tabs share it).
struct RouteDest481: View {
    let r: Route
    var body: some View {
        switch r {
        case .prayer: PrayerView()
        case .tasbeeh: TasbeehView(hideBar: true)
        case .asma: AsmaView(hideBar: true)
        case .report: MonthlyReportView()
        case .progress: ProgressScreen()
        case .fasting: FastingView()
        case .habits: HabitsScreen()
        case .challenge: ChallengeScreen()
        case .occasions: OccasionsScreen()
        case .calendar: CalendarView()
        case .favorites: FavoritesView()
        case .settings: MoreView()
        case .widgetDesign: WidgetDesignView()
        case .profile: ProfileSettingsView()
        case .poems: PoemsView()
        case .mushaf: MushafHome()
        case .mushafRead(let m): MushafReader(range: m)
        case .prayerSettings: PrayerSettingsView()
        case .section(let id): SectionScreen(id: id)
        case .homeCustomize: HomeCustomizeView()
        case .packs: PacksView()
        case .notes: NotesView()
        case .khatma: KhatmaView()
        case .gratitude: GratitudeView()
        case .dailyGoals: DailyGoalsView()
        case .countries: CountriesView()
        case .pages: QuitListView()        // v5.1 b52: «صفحات» is gone; an old link lands on «الإقلاع»
        case .contact: ContactView()
        case .quit: QuitListView()
        case .qibla: QiblaView()
        case .adhkar: AdhkarView()          // only pushed when أذكاري is not in the bar
        case .hisn: HisnMuslimView()        // v5.4 «حصن المسلم» كاملاً
        case .wird: WirdView()                  // v5.0 b49
        case .zad: ZadView()
        case .kids: KidsView()
        case .kidsLesson(let s): KidsLessonView(s: s)
        case .kidsAdhkar: KidsAdhkarView()
        case .hifz(let t): HifzView(target: t)
        case .dal(let c): DalView(code: c)
        case .reciteDownloads: ReciteDownloadsView()
        default: EmptyView()
        }
    }
}

/// An extra bar tab (not one of the 4.8 five): the same screen its Home tile opens, in its own NavigationStack.
struct ExtraTab481: View {
    let id: String
    @EnvironmentObject var store: Store
    var body: some View {
        NavigationStack(path: store.pathBinding(Nav481.tag(id))) {
            root.navigationDestination(for: Route.self) { RouteDest481(r: $0) }
        }
    }
    @ViewBuilder private var root: some View {
        switch id {
        case "mushaf": MushafHome()
        case "prayer": PrayerView()
        case "khatma": KhatmaView()
        case "tasbeeh": TasbeehView()
        case "qibla": QiblaView()
        case "quit": QuitListView()
        case "contact": ContactView()
        case "habits": HabitsScreen()
        case "favorites": FavoritesView()
        case "notes": NotesView()
        default: EmptyView()
        }
    }
}
