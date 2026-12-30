
import SwiftUI
import WidgetKit
import UserNotifications
import UIKit
import CoreText
import BackgroundTasks

// MARK: - Store (no @State: the iOS 27 SDK makes it a macro that needs Xcode's plugin)

final class Store: ObservableObject {
    static let shared = Store()
    private let d = UserDefaults.standard

    @Published var enabled: Set<Category> {
        didSet { d.set(enabled.map(\.rawValue), forKey: "enabled") }
    }
    @Published var favorites: [Int] {
        didSet { d.set(favorites, forKey: "favorites") }
    }
    @Published var current: Phrase
    /// Tabs: 0 home (centre), 10 الإقلاع, 11 القبلة, 2 أذكاري, 12 دعائي. Everything else is pushed on the home stack.
    @Published var tab: Int = 0          // RootView moves it to the first tab when الرئيسية is not in the dashboard's bar
    /// 4.8.1 b38: one navigation path per bar tab (the extra tabs from the dashboard have their own stacks).
    /// `path` is the current tab's path, so `store.path.append(…)` keeps working from any screen.
    @Published var paths: [Int: [Route]] = [:]
    var path: [Route] {
        get { paths[tab] ?? [] }
        set { paths[tab] = newValue }
    }
    func pathBinding(_ tag: Int) -> Binding<[Route]> {
        Binding(get: { self.paths[tag] ?? [] }, set: { self.paths[tag] = $0 })
    }
    @Published var duasSheet = false          // 4.8.1 b38: «دعائي» opens as a sheet when it is not in the bar
    @Published var font: AppFont = SharedSettings.font {
        didSet { SharedSettings.font = font }
    }
    @Published var shareItem: ShareItem?
    @Published var storyCard: StoryCardPayload?
    @Published var tabBarHiders: Int = 0
    func pushHideTabBar() { tabBarHiders += 1 }
    func popHideTabBar() { tabBarHiders = max(0, tabBarHiders - 1) }
    private var recent: [Int] = []

    init() {
        Store.registerFonts()
        UITabBar.appearance().isHidden = true
        // v3.5: system texts (pickers, share sheet, permission prompts) follow the app language from the next launch
        if UserDefaults.standard.string(forKey: "lang.sys") != Lang.current.rawValue {
            UserDefaults.standard.set([Lang.current.rawValue], forKey: "AppleLanguages")
            UserDefaults.standard.set(Lang.current.rawValue, forKey: "lang.sys")
        }
        let saved = (UserDefaults.standard.stringArray(forKey: "enabled") ?? []).compactMap(Category.init(rawValue:))
        let en = saved.isEmpty ? Set(Category.allCases) : Set(saved)
        enabled = en
        // drop ids that no longer exist (removed after the religious-text review)
        favorites = (UserDefaults.standard.array(forKey: "favorites") as? [Int] ?? []).filter { Phrase.byID($0) != nil }
        current = Phrase.pool(en, includeDisputed: true).randomElement() ?? Phrase.all[0]
    }

    /// v4.3: the font files ship in the app's own bundle (Fonts/, listed in the app's UIAppFonts), so the app never
    /// depends on the widget bundle; the widget keeps its own copy. The widget folder is only a fallback for a font
    /// that is somehow missing from the app copy (e.g. a re-signer that dropped a file).
    static func registerFonts() {
        if UIFont(name: "AmiriQuran-Regular", size: 12) == nil,
           let q = Bundle.main.url(forResource: "AmiriQuran-Regular", withExtension: "ttf") {
            CTFontManagerRegisterFontsForURL(q as CFURL, .process, nil)
        }
        let fm = FileManager.default
        var done = Set<String>()
        var dirs: [URL] = []
        if let r = Bundle.main.resourceURL { dirs.append(r.appendingPathComponent("Fonts")) }
        if let p = Bundle.main.builtInPlugInsURL { dirs.append(p.appendingPathComponent("TafaulWidget.appex")) }
        for dir in dirs {
            guard let files = try? fm.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else { continue }
            for url in files where url.pathExtension.lowercased() == "ttf" {
                let name = url.lastPathComponent
                guard !done.contains(name) else { continue }
                done.insert(name)
                let ps = url.deletingPathExtension().lastPathComponent
                if UIFont(name: ps, size: 12) == nil {
                    CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
                }
            }
        }
    }

    func next() {
        let pool = Phrase.pool(enabled, includeDisputed: true)
        let fresh = pool.filter { $0.id != current.id && !recent.contains($0.id) }
        let pick = (fresh.isEmpty ? pool.filter { $0.id != current.id } : fresh).randomElement() ?? current
        recent.append(pick.id)
        if recent.count > min(40, pool.count / 2) { recent.removeFirst() }
        current = pick
    }

    func toggle(_ c: Category) {
        if enabled.contains(c) {
            guard enabled.count > 1 else { return }
            enabled.remove(c)
        } else {
            enabled.insert(c)
        }
        if !enabled.contains(current.category) { next() }
    }

    /// v3.8: after a settings restore from the account.
    func reloadSynced() {
        let saved = (UserDefaults.standard.stringArray(forKey: "enabled") ?? []).compactMap(Category.init(rawValue:))
        let en = saved.isEmpty ? Set(Category.allCases) : Set(saved)
        if en != enabled { enabled = en }
        let fav = (UserDefaults.standard.array(forKey: "favorites") as? [Int] ?? []).filter { Phrase.byID($0) != nil }
        if fav != favorites { favorites = fav }
        let f = SharedSettings.font
        if f != font { font = f }
        FontRegistry.applySelection()            // v3.9: a published font picked on another install
        if !enabled.contains(current.category) { next() }
    }

    func isFavorite(_ id: Int) -> Bool { favorites.contains(id) }

    func toggleFavorite(_ id: Int) {
        if let i = favorites.firstIndex(of: id) { favorites.remove(at: i) } else { favorites.insert(id, at: 0) }
    }

    func show(_ p: Phrase) {
        current = p
        tab = Nav481.startTag(Nav481.current)
        path = []
    }

    /// One place that knows where every feature lives (tab or home stack).
    func go(_ r: Route) {
        // 4.8.1 b38: the bar comes from the dashboard. A screen that is a tab opens its tab; everything else is pushed on الرئيسية
        // (or, when الرئيسية is not in the bar, on the current/first tab that has its own stack). With no "nav" this is exactly 4.8:
        // settings → tab 13, أذكاري → tab 2, دعائي → tab 12, home → tab 0, the rest pushed on the home stack.
        let tabs = Nav481.current
        if let id = Nav481.tabID(r), tabs.contains(id) {
            tab = Nav481.tag(id)
            if r != .adhkar && r != .duas { path = [] }
            return
        }
        if r == .duas { duasSheet = true; return }
        if r == .home { tab = Nav481.startTag(tabs); path = []; return }
        guard let host = Nav481.pushHost(tabs, current: tab) else { return }
        tab = host
        path = [r]
    }

    func open(_ url: URL) {
        guard url.scheme == "tafaul" else { return }
        switch url.host {
        case "prayer": go(.prayer)
        case "adhkar": go(.adhkar)
        case "occasions": go(.occasions)
        case "quit": go(.quit)
        case "report": go(.report)
        case "qibla": go(.qibla)
        case "asma":                                    // v4.9.9: tafaul://asma/day (widget «اسم اليوم»), tafaul://asma/quiz
            AsmaIntent.pending = url.lastPathComponent == "quiz" ? "quiz" : (url.lastPathComponent == "day" ? "day" : nil)
            go(.asma)
        case "dal": go(.dal(DalStore.parse(url.lastPathComponent)))      // v5.0 b49: tafaul://dal/CODE (the link page's «عندي التطبيق»)
        case "wird": go(.wird)
        case "kids": go(.kids)
        case "hifz": go(.hifz(0))
        case "tsb":                                     // v5.0 b49: the tasbeeh widget (iOS 16 / no interactive button): +1 and open the counter
            if url.lastPathComponent == "inc" { Tasbeeh.current?.increment() }
            go(.tasbeeh)
        default:
            if let id = Int(url.lastPathComponent), let p = Phrase.byID(id) { show(p) }
        }
    }

    @MainActor func shareImage(_ p: Phrase) {
        if let img = ShareCard.render(p) { shareItem = ShareItem(items: [img]) }
    }

    func shareText(_ p: Phrase) {
        var t = p.text
        if let pre = p.prefix { t = pre + " " + t }
        if let src = p.source { t += "\n(" + src + ")" }
        shareItem = ShareItem(items: [t + L("\n— من تطبيق تفاؤل")])
    }
}

final class ShareItem: Identifiable {
    let id = UUID()
    let items: [Any]
    init(items: [Any]) { self.items = items }
}

struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

// MARK: - App

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        Notifications.registerCategories()
        Notifications.registerBackgroundRefresh()
        return true
    }
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list, .sound])
    }
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        let info = response.notification.request.content.userInfo
        if response.notification.request.content.categoryIdentifier == Notifications.prayerCategory,
           let k = info["day"] as? String, let raw = info["prayer"] as? Int,
           let p = Prayer(rawValue: raw), let day = DayKey.date(k) {
            DispatchQueue.main.async {
                switch response.actionIdentifier {
                case "yes":
                    PrayerStore.shared.set(p, on: day, prayed: true)
                    Store.shared.go(.prayer)
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) {
                        let s = PrayerStore.shared.fullStreak()
                        Celebration.shared.fire(title: L("تقبّل الله صلاة {0}", p.title),
                                                subtitle: s > 0 ? L("سلسلة الأيام الكاملة: {0} يوم 🔥", s.ar) : nil)
                    }
                case "no":
                    PrayerStore.shared.set(p, on: day, prayed: false)
                case "done":
                    // «صليت ✅» from the notification: marked without opening the app
                    PrayerStore.shared.set(p, on: day, prayed: true)
                    WidgetCenter.shared.reloadAllTimelines()
                case "later":
                    Notifications.snooze(response.notification.request.content, prayer: p, day: k)
                default:
                    Store.shared.go(.prayer)
                }
                completionHandler()
            }
            return
        }
        DispatchQueue.main.async {
            if let open = info["open"] as? String {
                switch open {
                case "sabah": AdhkarStore.shared.switchTo(.sabah); Store.shared.go(.adhkar)
                case "masa": AdhkarStore.shared.switchTo(.masa); Store.shared.go(.adhkar)
                case "nawm": AdhkarStore.shared.switchTo(.nawm); Store.shared.go(.adhkar)
                case "habits": Store.shared.go(.habits)
                case "asma_day": Store.shared.go(.zad)          // v5.0 b49: the 8 AM «اسم اليوم» notification opens «زاد اليوم»
                case "kahf": Store.shared.go(.mushafRead(MushafRange(kind: .surah, n: 18)))   // v4.9.9 «وضع الجمعة»
                case "wird": Store.shared.go(.wird)                // v5.0 b49
                case "khatma": Store.shared.go(.khatma)            // v4.1
                case "gratitude": Store.shared.go(.gratitude)      // v4.1
                case "goals": Store.shared.go(.dailyGoals)         // v4.1
                case "fasting": Store.shared.go(.fasting)
                case "friday": Store.shared.go(.home)
                default: break
                }
            } else if let id = info["phrase"] as? Int, let p = Phrase.byID(id) {
                Store.shared.show(p)
            }
            completionHandler()
        }
    }
}

@main
struct TafaulApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @Environment(\.scenePhase) private var phase
    @StateObject private var store = Store.shared
    @StateObject private var reminders = Reminders.shared
    @StateObject private var tasbeeh = Tasbeeh()
    @StateObject private var theme = ThemeStore.shared
    @StateObject private var prayers = PrayerStore.shared
    @StateObject private var adhkar = AdhkarStore.shared
    @StateObject private var quit = QuitStore.shared
    @StateObject private var celebration = Celebration.shared
    @StateObject private var habits = HabitStore.shared
    @StateObject private var challenge = ChallengeStore.shared
    @StateObject private var profile = ProfileStore.shared
    @StateObject private var remote = Remote.shared          // v3.7
    @StateObject private var layout = HomeLayout.shared

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .environmentObject(reminders)
                .environmentObject(tasbeeh)
                .environmentObject(theme)
                .environmentObject(prayers)
                .environmentObject(adhkar)
                .environmentObject(quit)
                .environmentObject(celebration)
                .environmentObject(habits)
                .environmentObject(challenge)
                .environmentObject(profile)
                .environmentObject(remote)
                .environmentObject(layout)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
                .preferredColorScheme(theme.appearance.scheme)
                // b76: light <-> dark flows smoothly with the liquid-glass lens, no blur, no cut
                .animation(.easeInOut(duration: 0.55), value: theme.appearance)
                .onOpenURL { store.open($0) }
                .onAppear {
                    remote.appBecameActive()
                    SessionClock.began()          // v4.8 beta: the cold launch's session
                    LocalOnly51.migrate()                 // v5.1 b52: no accounts — old sign-in leftovers removed, local data kept
                    WidgetCenter.shared.reloadAllTimelines()
                    reminders.refresh()
                    SharedSettings.store(location: prayers.location, method: prayers.method, madhab: prayers.madhab)
                    WirdStore.shared.plan()                 // v5.0 b49
                    TsbShared.pull(tasbeeh)                 // v5.0 b49: taps made on the widget
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { DalStore.shared.firstLaunch() }
                }
        }
        .onChange(of: theme.active?.id) { id in      // v4.4: scene-level, the iOS 14+ form (no old value needed) · v3.10 b20: the app icon follows a theme change
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) { AppIconManager.sync(themeId: id) }
        }
        .onChange(of: phase) { p in            // v4.4: scene-level, the iOS 14+ form
            if p == .active {
                remote.appBecameActive()          // v3.7: ping (≤ 1 per 10 min) + config, in the background
                SessionClock.began()              // v4.8 beta: usage time
                if !SafeMode.active { TsbPrefetch.onForeground(); CityServer.refresh() }   // v5.3: scenes on Wi‑Fi + server prayer cities
                NotesStore.shared.appBecameActive()   // v3.9
                TsbShared.pull(tasbeeh)               // v5.0 b49: taps made on the tasbeeh widget
                adhkar.autoSession()
                quit.checkGoals()
                challenge.check()
                Notifications.reschedule()
                SharedSettings.publish()
                quit.publishWidget()                  // v3.10 b20: الإقلاع widget (data only when not locked)
                WidgetCenter.shared.reloadAllTimelines()
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { AppIconManager.sync(themeId: theme.active?.id) }   // v3.10 b20
            } else if p == .background {
                remote.appWentBackground()
                SessionClock.ended()              // v4.8 beta
                quit.unlocked = false
                Notifications.scheduleBackgroundRefresh()
            }
        }
    }
}

/// v3.10 b18: the «الرئيسية» tab icon drawn ≈1.35× the other three. The tab bar sizes SF Symbols itself, but draws a plain
/// bitmap at its own point size, so house.fill is pre-rendered into a template bitmap (the bar still tints it when selected).
enum BigTabIcon {
    static let home: UIImage = {
        let cfg = UIImage.SymbolConfiguration(pointSize: 40, weight: .medium)
        guard let sym = UIImage(systemName: "house.fill", withConfiguration: cfg)?.withTintColor(.black, renderingMode: .alwaysOriginal) else {
            return UIImage(systemName: "house.fill") ?? UIImage()
        }
        let h: CGFloat = 29                       // the other tab glyphs are ≈21–22 pt tall
        let w = sym.size.width * h / max(sym.size.height, 1)
        let box = CGSize(width: ceil(w) + 2, height: h + 3)   // 3 pt of air under the glyph keeps it off the label
        let f = UIGraphicsImageRendererFormat()
        f.scale = 3; f.opaque = false
        let img = UIGraphicsImageRenderer(size: box, format: f).image { _ in
            sym.draw(in: CGRect(x: (box.width - w) / 2, y: 0, width: w, height: h))
        }
        return img.withRenderingMode(.alwaysTemplate)
    }()

    /// v3.10 b19 (his ask «بحجم اكبر بارز شوي»): a filled accent circle with a white house, soft shadow, drawn as an original-colour
    /// bitmap so the system tab bar keeps its own layout, label and tap target (no overlay that could drift off the bar).
    private static var circleCache: [String: UIImage] = [:]
    static func homeCircle(_ accent: UIColor, icon: DecorIcon? = nil) -> UIImage {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        accent.getRed(&r, green: &g, blue: &b, alpha: &a)
        let key = String(format: "%.3f-%.3f-%.3f", r, g, b) + ThemeTabIcon.key(icon)
        if let c = circleCache[key] { return c }
        let d: CGFloat = 32                         // circle diameter (other glyphs ≈21–22 pt)
        let box = CGSize(width: d + 6, height: d + 5)
        let f = UIGraphicsImageRendererFormat()
        f.scale = 3; f.opaque = false
        let house = ThemeTabIcon.whiteGlyph(icon)      // v3.10 b20: the occasion theme's own glyph (house by default)
        let img = UIGraphicsImageRenderer(size: box, format: f).image { ctx in
            let cg = ctx.cgContext
            let circle = CGRect(x: 3, y: 0.5, width: d, height: d)
            cg.saveGState()
            cg.setShadow(offset: CGSize(width: 0, height: 1.5), blur: 3, color: UIColor.black.withAlphaComponent(0.28).cgColor)
            cg.setFillColor(UIColor(red: r, green: g, blue: b, alpha: 1).cgColor)
            cg.fillEllipse(in: circle)
            cg.restoreGState()
            if let h = house {
                var hh: CGFloat = 16
                var hw = h.size.width * hh / max(h.size.height, 1)
                if hw > 19 { hh = hh * 19 / hw; hw = 19 }          // wide glyphs stay inside the circle
                h.draw(in: CGRect(x: circle.midX - hw / 2, y: circle.midY - hh / 2 - 0.5, width: hw, height: hh))
            }
        }.withRenderingMode(.alwaysOriginal)
        circleCache[key] = img
        return img
    }
}

struct RootView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var profile: ProfileStore
    @EnvironmentObject var adhkar: AdhkarStore
    @EnvironmentObject var remote: Remote
    @Environment(\.colorScheme) private var scheme
    @StateObject private var splash = Box(!RootView.splashShown)
    @AppStorage("lang") private var lang = "ar"
    static var splashShown = false

    private var barTabs: [String] { Nav481.tabs(remote.config) }

    @ViewBuilder private func tabView(_ id: String) -> some View {
        switch id {
        case "quit":   // v5.1 b52: «الإقلاع» in the slot «صفحات» had (same tag 10)
            NavigationStack(path: store.pathBinding(10)) { QuitListView().navigationDestination(for: Route.self) { RouteDest481(r: $0) } }
                .tabItem { Label { Text(L("الإقلاع")) } icon: { ThemeTabIcon.image(theme.decor?.icons["tab:quit"], "leaf.fill") } }
                .toolbar(.hidden, for: .tabBar)
                .tag(10)
        case "adhkar":
            AdhkarView()
                .tabItem { Label { Text(L("أذكاري")) } icon: { ThemeTabIcon.image(theme.decor?.icons["tab:adhkar"], "book.closed.fill") } }
                .toolbar(.hidden, for: .tabBar)
                .tag(2)
        case "home":
            HomeView()
                .tabItem { Label { Text(L("الرئيسية")) } icon: { Image(uiImage: BigTabIcon.homeCircle(UIColor(theme.palette.accent(dark: scheme == .dark)), icon: theme.decor?.icons["tab:home"])) } }   // v3.10 b19: raised accent circle
                .toolbar(.hidden, for: .tabBar)
                .tag(0)
        case "duas":
            DuasView(asTab: true)
                .tabItem { Label { Text(L("دعائي")) } icon: { ThemeTabIcon.image(theme.decor?.icons["tab:duas"], "hands.and.sparkles.fill") } }
                .toolbar(.hidden, for: .tabBar)
                .tag(12)
        case "settings":
            NavigationStack(path: store.pathBinding(13)) { MoreView().navigationDestination(for: Route.self) { RouteDest481(r: $0) } }
                .tabItem { Label { Text(L("الإعدادات")) } icon: { ThemeTabIcon.image(theme.decor?.icons["tab:settings"], "gearshape.fill") } }
                .toolbar(.hidden, for: .tabBar)
                .tag(13)
        default:
            ExtraTab481(id: id)
                .tabItem { Label { Text(Nav481.label(id)) } icon: { Image(systemName: Nav481.symbol(id)) } }
                .toolbar(.hidden, for: .tabBar)
                .tag(Nav481.tag(id))
        }
    }
    private func fixTab(_ tabs: [String]) {
        if !tabs.map(Nav481.tag).contains(store.tab) { store.tab = Nav481.startTag(tabs) }
    }

    var body: some View {
        ZStack {
            // v3.10 b19 (RTL, right → left): الإقلاع • أذكاري • الرئيسية • دعائي • الإعدادات. القبلة is a Home tile only;
            // الإقلاع is both a tab and a Home tile (same QuitListView).
            TabView(selection: $store.tab) {
                // v4.8 beta b34: «صفحات» takes the «الإقلاع» tab (الإقلاع stays as a Home tile → QuitListView).
                // 4.8.1 b38: the order / set of tabs can come from the dashboard (nav.tabs, 1–6); none → the five below, unchanged.
                ForEach(barTabs, id: \.self) { id in tabView(id) }
            }
            .scrollBottomMargin16(78)   // last rows clear the floating glass capsule bar cleanly
            .id(lang)          // v3.5: a language change rebuilds every screen with the new strings and direction
            // v3.7: «تحديث متوفر» / alert message / «محتوى جديد متوفر» — one at a time, never over onboarding
            .sheet(item: $remote.sheet) { s in
                RemoteSheetView(sheet: s)
                    .environmentObject(remote).environmentObject(theme)
                    .environment(\.locale, Lang.locale)
            }
            if store.tabBarHiders == 0 && !splash.v {
                VStack {
                    Spacer(minLength: 0)
                    FloatingGlassTabBar(tabs: barTabs)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .zIndex(5)
            }
            CelebrationOverlay()
            if splash.v {
                SplashView().transition(.opacity).zIndex(10)
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .environment(\.locale, Lang.locale)
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.8) {
                RootView.splashShown = true
                withAnimation(.easeOut(duration: 0.4)) { splash.v = false }
                remoteReady()
            }
        }
        .onChange16(of: profile.onboarded) { _, _ in remoteReady() }
        .onAppear { fixTab(barTabs) }                                   // 4.8.1 b38
        .onChange16(of: barTabs) { _, t in fixTab(t) }
        .sheet(isPresented: $store.duasSheet) {                           // 4.8.1 b38: «دعائي» when it is not in the bar
            DuasView().environmentObject(adhkar).environmentObject(store).environmentObject(theme)
        }
        .onChange16(of: lang) { _, _ in
            remote.languageChanged()
            Notifications.reschedule()           // notification texts are written in the app language
            SharedSettings.publish()
            WidgetCenter.shared.reloadAllTimelines()
        }
        .tint(theme.palette.accent(dark: scheme == .dark))
        .sheet(item: $store.shareItem) { item in
            ShareHubSheet(items: item.items)      // v4.1 b25: preview + واتساب · انستجرام · سناب شات · المزيد
        }
        .sheet(item: $store.storyCard) { payload in
            StoryCardStudioSheet(payload: payload)
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
        // v5.1 b52: no sign-in screen any more — only the first-run onboarding
        .fullScreenCover(isPresented: Binding(get: { !profile.onboarded && !splash.v }, set: { _ in })) {
            Group {
                OnboardingView()
            }
            .environmentObject(profile).environmentObject(theme)
            .environment(\.layoutDirection, Lang.direction)
        }
    }
}

extension RootView {
    /// Sheets from the server wait for the splash and the first-run onboarding.
    func remoteReady() {
        remote.ready = profile.onboarded && !splash.v
        if remote.ready { DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) { remote.evaluate() } }
    }
}

/// Screens pushed on the home stack (the grid, the suggestion bar, notifications).
enum Route: Hashable {
    case home, prayer, tasbeeh, report, progress, fasting, habits, challenge, occasions, favorites, calendar
    case settings, widgetDesign, profile, poems, prayerSettings
    case mushaf, mushafRead(MushafRange)   // v3.6
    case quit, qibla, adhkar, duas          // tabs
    case section(String), homeCustomize, packs   // v3.7: server content section, home customization, downloaded content
    case notes                                  // v3.9 «ملاحظاتي»
    case khatma, gratitude, dailyGoals          // v4.1 «ختمتي» · «نِعم اليوم» · «هدف اليوم»
    case countries                              // v4.5 «الدول» (hidden unless show_countries)
    case pages, contact                         // v4.8 beta «صفحات» · «تواصل معنا»
    case asma                                   // v4.9.7 b46 «أسماء الله الحسنى»
    case wird, kids, kidsAdhkar, reciteDownloads, zad  // v5.0 b49
    case kidsLesson(Int), hifz(Int), dal(String?)  // v5.0 b49: hifz 0 pick · >0 surah · <0 page
    case hisn                                   // v5.4 «حصن المسلم» كاملاً
}

/// Opening screen (1–2 s): the icon, the name, and the developer's line (his request, Oct 22).
struct SplashView: View {
    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()      // like the reference he sent: black, small centred icon + name
            VStack(spacing: 14) {
                Spacer()
                Group {
                    if let icon = UIImage(named: "AppIcon60x60") {
                        Image(uiImage: icon).resizable()
                    } else {
                        Category.amal.gradient.overlay(Image(systemName: "sun.max.fill").font(.largeTitle).foregroundStyle(.white))
                    }
                }
                .frame(width: 76, height: 76)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                Text(verbatim: "تفاؤل").font(.system(size: 26, weight: .bold))
                Spacer()
                VStack(spacing: 6) {
                    // His words, always in Arabic (v3.5). Other languages get one translated line underneath.
                    Text(verbatim: "تطوير السالمي").font(.system(size: 17, weight: .bold))
                    Text(verbatim: "اللهم اكتب له الأجر والثواب 🤲").font(.system(size: 15, weight: .medium)).opacity(0.85)
                    if !Lang.isArabic {
                        Text(verbatim: L("SPLASH_DEV")).font(.system(size: 13, weight: .medium)).opacity(0.6).padding(.top, 4)
                    }
                    // b23 (his ask, Oct 23): small copyright line, localized; the year is AppInfo.COPYRIGHT_YEAR.
                    Text(verbatim: AppInfo.splashCopyright).font(.system(size: 12, weight: .medium)).opacity(0.55).padding(.top, 2)
                }
                .padding(.bottom, 40)
            }
            .foregroundStyle(.white)
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}


// MARK: - v5.4.1 Liquid Glass Floating Capsule Bottom Bar (native iOS 26 GlassEffectContainer + crisp frosted iOS 16–25)

struct FloatingGlassTabBar: View {
    let tabs: [String]
    @Namespace private var pillNS   // sliding selection pill glides between tabs
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @AppStorage("glass.mode") private var glassMode = ""
    @AppStorage("glass.default") private var glassDef = false

    var body: some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        let inactiveColor: Color = dark ? .white.opacity(0.86) : Color(white: 0.14)
        let glassOn = GlassPref.on(mode: glassMode, def: glassDef)

        GeometryReader { geo in
            barContainer(dark: dark, accent: accent, inactive: inactiveColor, glassOn: glassOn)
                .simultaneousGesture(
                    DragGesture(minimumDistance: 14)
                        .onChanged { v in
                            guard !tabs.isEmpty, geo.size.width > 12 else { return }
                            let pad: CGFloat = 6
                            let usable = max(geo.size.width - pad * 2, 1)
                            let cell = usable / CGFloat(tabs.count)
                            var idx = Int((v.location.x - pad) / cell)
                            if Lang.direction == .rightToLeft { idx = tabs.count - 1 - idx }
                            idx = min(max(idx, 0), tabs.count - 1)
                            let tag = Nav481.tag(tabs[idx])
                            if store.tab != tag {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                withAnimation(.interactiveSpring(response: 0.32, dampingFraction: 0.80)) { store.tab = tag }
                            }
                        }
                )
        }
        .frame(height: 64)
        .padding(.horizontal, 16)
        .padding(.bottom, 2)
        .environment(\.layoutDirection, Lang.direction)
    }

    @ViewBuilder
    private func barContainer(dark: Bool, accent: Color, inactive: Color, glassOn: Bool) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *), glassOn {
            GlassEffectContainer(spacing: 4) {
                tabButtons(dark: dark, accent: accent, inactive: inactive, native26: true, glassOn: true)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 5)
                    .frame(height: 64)
                    .glassEffect(Glass.regular.interactive(), in: Capsule())
            }
        } else {
            fallbackBar(dark: dark, accent: accent, inactive: inactive, glassOn: glassOn)
        }
        #else
        fallbackBar(dark: dark, accent: accent, inactive: inactive, glassOn: glassOn)
        #endif
    }

    @ViewBuilder
    private func fallbackBar(dark: Bool, accent: Color, inactive: Color, glassOn: Bool) -> some View {
        tabButtons(dark: dark, accent: accent, inactive: inactive, native26: false, glassOn: glassOn)
            .padding(.horizontal, 6)
            .padding(.vertical, 5)
            .frame(height: 64)
            .glassCapsule()
    }

    @ViewBuilder
    private func tabButtons(dark: Bool, accent: Color, inactive: Color, native26: Bool, glassOn: Bool) -> some View {
        HStack(spacing: 2) {
            ForEach(tabs, id: \.self) { id in
                let tag = Nav481.tag(id)
                let sel = store.tab == tag
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    withAnimation(.interactiveSpring(response: 0.34, dampingFraction: 0.78)) {
                        if store.tab == tag { store.paths[tag] = [] } else { store.tab = tag }
                    }
                } label: {
                    tabCell(id: id, sel: sel, accent: accent, inactive: inactive)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background {
                            if sel {
                                selectionLens(dark: dark, accent: accent, native26: native26, glassOn: glassOn)
                            }
                        }
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text(verbatim: Nav481.label(id)))
                .accessibilityAddTraits(sel ? [.isButton, .isSelected] : .isButton)
            }
        }
        .animation(.interactiveSpring(response: 0.34, dampingFraction: 0.78), value: store.tab)
    }

    @ViewBuilder
    private func selectionLens(dark: Bool, accent: Color, native26: Bool, glassOn: Bool) -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *), native26, glassOn {
            Capsule()
                .fill(Color.clear)
                .glassEffect(Glass.regular.tint(accent.opacity(0.18)).interactive(), in: Capsule())
                .glassEffectID("tabLens", in: pillNS)
        } else {
            fallbackLens(dark: dark, accent: accent, glassOn: glassOn)
        }
        #else
        fallbackLens(dark: dark, accent: accent, glassOn: glassOn)
        #endif
    }

    @ViewBuilder
    private func fallbackLens(dark: Bool, accent: Color, glassOn: Bool) -> some View {
        Capsule()
            .fill(glassOn ? AnyShapeStyle(.thinMaterial) : AnyShapeStyle(accent.opacity(dark ? 0.16 : 0.10)))
            .overlay(
                Capsule()
                    .fill(
                        LinearGradient(
                            colors: glassOn
                                ? [Color.white.opacity(dark ? 0.14 : 0.52), accent.opacity(dark ? 0.18 : 0.11)]
                                : [accent.opacity(dark ? 0.12 : 0.08), accent.opacity(dark ? 0.05 : 0.03)],
                            startPoint: .top, endPoint: .bottom
                        )
                    )
            )
            .overlay(
                Capsule().strokeBorder(
                    LinearGradient(
                        colors: [Color.white.opacity(dark ? 0.45 : 0.92), Color.white.opacity(dark ? 0.08 : 0.22)],
                        startPoint: .top, endPoint: .bottom
                    ),
                    lineWidth: 0.75
                )
            )
            .shadow(color: .black.opacity(dark ? 0.18 : 0.06), radius: 5, y: 2)
            .matchedGeometryEffect(id: "tabLens", in: pillNS)
    }

    @ViewBuilder
    private func tabCell(id: String, sel: Bool, accent: Color, inactive: Color) -> some View {
        let label = Nav481.label(id)
        let color = sel ? accent : inactive
        VStack(spacing: id == "home" ? 2 : 3) {
            if id == "home" {
                ZStack {
                    Circle()
                        .fill(accent)
                        .frame(width: 34, height: 34)
                        .shadow(color: Color.black.opacity(0.18), radius: 2.5, y: 1)
                        .scaleEffect(sel ? 1.04 : 1)
                        .animation(.easeOut(duration: 0.2), value: sel)
                    if let custom = ThemeTabIcon.whiteGlyph(theme.decor?.icons["tab:home"]) {
                        Image(uiImage: custom)
                            .resizable()
                            .renderingMode(.template)
                            .scaledToFit()
                            .foregroundStyle(Color.white)
                            .frame(width: 17, height: 17)
                    } else {
                        Image(systemName: "house.fill")
                            .font(.system(size: 15.5, weight: .semibold))
                            .foregroundStyle(Color.white)
                    }
                }
            } else {
                iconView(id)
                    .font(.system(size: 20, weight: .medium))
                    .foregroundStyle(color)
                    .frame(height: 24)
                    .scaleEffect(sel ? 1.05 : 1)
                    .animation(.easeOut(duration: 0.2), value: sel)
            }
            Text(verbatim: label)
                .font(.system(size: label.count > 9 ? 9.5 : 10.5, weight: sel ? .bold : .semibold))
                .foregroundStyle(color)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
    }

    @ViewBuilder
    private func iconView(_ id: String) -> some View {
        switch id {
        case "quit": ThemeTabIcon.image(theme.decor?.icons["tab:quit"], "leaf.fill")
        case "adhkar": ThemeTabIcon.image(theme.decor?.icons["tab:adhkar"], "book.closed.fill")
        case "duas": ThemeTabIcon.image(theme.decor?.icons["tab:duas"], "hands.and.sparkles.fill")
        case "settings": ThemeTabIcon.image(theme.decor?.icons["tab:settings"], "gearshape.fill")
        default: Image(systemName: Nav481.symbol(id))
        }
    }
}
