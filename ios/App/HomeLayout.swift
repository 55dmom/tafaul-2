
import SwiftUI

// MARK: - v3.7 «تخصيص الشاشة الرئيسية»: tile order, hidden tiles, which card sits on top (saved on the phone)

struct BuiltinTile {
    let id: String
    let title: () -> String
    let icon: String
    let color: Color

    static let all: [BuiltinTile] = [
        BuiltinTile(id: "contact", title: { Nav481.contactTitle }, icon: "paperplane.fill", color: .blue), // v5.1 b52: → Telegram channel
        BuiltinTile(id: "report", title: { L("التقرير الشهري") }, icon: "chart.bar.fill", color: .teal),
        BuiltinTile(id: "prayer", title: { L("مواقيت الصلاة") }, icon: "clock.fill", color: .indigo),
        BuiltinTile(id: "adhkar", title: { L("الأذكار") }, icon: "book.closed.fill", color: .green),
        BuiltinTile(id: "hisn", title: { L("حصن المسلم") }, icon: "book.closed.fill", color: .green),   // v5.4: كل أبواب حصن المسلم بمصادرها
        BuiltinTile(id: "mushaf", title: { L("المصحف") }, icon: "book.fill", color: Color(red: 0.13, green: 0.45, blue: 0.33)),
        BuiltinTile(id: "story", title: { L("بطاقة ستوري") }, icon: "sparkles", color: .purple),   // «الستوري القرآني» from the Mushaf options, also on Home
        BuiltinTile(id: "khatma", title: { L("ختمتي") }, icon: "book.circle.fill", color: Color(red: 0.10, green: 0.55, blue: 0.45)),   // v4.1, flag show_khatma
        BuiltinTile(id: "countries", title: { L("الدول") }, icon: "globe.europe.africa.fill", color: .blue),     // v4.5, off unless show_countries
        BuiltinTile(id: "tasbeeh", title: { L("المسبحة والاستغفار") }, icon: "circle.hexagongrid.fill", color: .orange),
        BuiltinTile(id: "zad", title: { L("زاد اليوم") }, icon: "sun.horizon.fill", color: .orange),          // v5.0 b49 «زاد اليوم»
        BuiltinTile(id: "asma", title: { L("أسماء الله الحسنى") }, icon: StarSafe56.asmaGlyph, color: .red),     // v4.9.7 b46 dial glyph (Decor/icon_asma_dial)
        BuiltinTile(id: "wird", title: { L("الورد اليومي") }, icon: "text.book.closed.fill", color: Color(red: 0.18, green: 0.62, blue: 0.40)),   // v5.0 b49
        BuiltinTile(id: "hifz", title: { L("وضع الحفظ") }, icon: "brain", color: .teal),
        BuiltinTile(id: "kids", title: { L("وضع الأطفال") }, icon: "balloon.fill", color: .pink),
        BuiltinTile(id: "dal", title: { L("الدال على الخير") }, icon: "link.circle.fill", color: .blue),
        BuiltinTile(id: "qibla", title: { L("القبلة") }, icon: "location.north.line.fill", color: .brown),
        BuiltinTile(id: "quit", title: { L("الإقلاع") }, icon: "leaf.fill", color: .mint),
        BuiltinTile(id: "duas", title: { L("دعائي") }, icon: "hands.and.sparkles.fill", color: .cyan),
        BuiltinTile(id: "habits", title: { L("عاداتي") }, icon: "checklist", color: .pink),
        BuiltinTile(id: "daily_goals", title: { L("هدف اليوم") }, icon: "target", color: .green),          // v4.1, flag show_daily_goals
        BuiltinTile(id: "gratitude", title: { L("نِعم اليوم") }, icon: "gift.fill", color: .orange),        // v4.1, flag show_gratitude · v4.9.6: was sparkles (star rule)
        BuiltinTile(id: "calendar", title: { L("التقويم") }, icon: "calendar", color: Color(red: 0.03, green: 0.42, blue: 0.33)),   // v5.3.0 b72
        BuiltinTile(id: "occasions", title: { L("المناسبات") }, icon: "calendar.badge.clock", color: .orange),
        BuiltinTile(id: "challenge", title: { L("تحدي الأسبوع") }, icon: "flag.checkered", color: .red),
        BuiltinTile(id: "fasting", title: { L("الصيام التطوعي") }, icon: "calendar", color: .purple),
        BuiltinTile(id: "progress", title: { L("تقدّمي") }, icon: "gauge.with.dots.needle.67percent", color: .blue),
        BuiltinTile(id: "poems", title: { L("أبيات الشعر") }, icon: "text.quote", color: .yellow),
        BuiltinTile(id: "favorites", title: { L("المفضلة") }, icon: "star.fill", color: .yellow),
        BuiltinTile(id: "widget_design", title: { L("تصميم الويدجت") }, icon: "square.on.square.squareshape.controlhandles", color: .purple),
        BuiltinTile(id: "settings", title: { L("الإعدادات") }, icon: "gearshape.fill", color: .gray),
        BuiltinTile(id: "notes", title: { L("ملاحظاتي") }, icon: "note.text", color: .orange),     // v3.9, off unless show_notes
    ]
    /// Tiles the dashboard must switch ON (a missing flag means hidden).
    static let offByDefault: Set<String> = ["notes", "countries"]
    static func flagDefault(_ id: String) -> Bool { !offByDefault.contains(id) }
    static func get(_ id: String) -> BuiltinTile? { all.first { $0.id == id } }
}


// MARK: - b74 «تصنيف أزرار الرئيسية» (approved by Marco): two pinned tiles + six categories,
// each category one tile on Home opening a calm bottom sheet with its tiles.

struct HomeCategory: Identifiable {
    let id: String
    let titleKey: String
    let icon: String
    let color: Color
    let tiles: [String]
    var title: String { L(titleKey) }

    /// Always prominent on Home, outside the categories.
    static let pinned = ["mushaf", "story", "tasbeeh", "asma"]   // b81 (Marco): tasbeeh + Asma prominent beside Mushaf/story, out of adhkar category
    static let all: [HomeCategory] = [
        HomeCategory(id: "quran", titleKey: "القرآن والتلاوة", icon: "book.fill",
                     color: Color(red: 0.13, green: 0.45, blue: 0.33),
                     tiles: ["khatma", "wird", "hifz", "favorites"]),
        HomeCategory(id: "prayer_time", titleKey: "الصلاة والوقت", icon: "clock.fill", color: .indigo,
                     tiles: ["prayer", "qibla", "calendar", "occasions", "fasting", "countries"]),
        HomeCategory(id: "adhkar_dua", titleKey: "الأذكار والدعاء", icon: "hands.and.sparkles.fill", color: .green,
                     tiles: ["adhkar", "hisn", "duas", "zad"]),   // b81: tasbeeh/asma moved out to the pinned tiles
        HomeCategory(id: "habits_progress", titleKey: "عاداتي وتقدّمي", icon: "target", color: .orange,
                     tiles: ["daily_goals", "habits", "challenge", "progress", "report", "gratitude", "quit", "notes"]),
        HomeCategory(id: "content", titleKey: "محتوى وفائدة", icon: "lightbulb.fill", color: .teal,
                     tiles: ["kids", "poems", "dal"]),
        HomeCategory(id: "more", titleKey: "الإعدادات والمزيد", icon: "gearshape.fill", color: .gray,
                     tiles: ["settings", "widget_design", "contact"]),
    ]
    static func get(_ id: String) -> HomeCategory? { all.first { $0.id == id } }
    static var categorized: Set<String> { Set(pinned + all.flatMap(\.tiles)) }
}

/// Home cards: built-in ids, then server cards as "c:<id>".
enum HomeCards {
    static let builtin = ["suggest", "prayer_card", "friday_card", "verse_card"]   // b74: the wisdom/patience/hope chips row is gone from Home   // v5.0 b49: «اسم اليوم» + «حديث اليوم» moved behind the «زاد اليوم» tile   // v4.9.9: +friday_card, asma_day, hadith_day
    static func title(_ id: String, _ remote: Remote) -> String {
        switch id {
        case "suggest": return L("شريط الاقتراح")
        case "prayer_card": return L("بطاقة الصلاة القادمة")
        case "verse_card": return L("بطاقة العبارة")
        case "chips": return L("أزرار التصنيفات")
        case "friday_card": return L("يوم الجمعة")
        case "asma_day": return AsmaDay.title(AsmaData.load(), AsmaData.lang)
        case "hadith_day": return L("حديث اليوم")
        default:
            let sid = String(id.dropFirst(2))
            return remote.ui.cards.first { $0.id == sid }?.title.text ?? sid
        }
    }
    static func icon(_ id: String, _ remote: Remote) -> String {
        switch id {
        case "suggest": return "lightbulb.fill"   // v4.9.6 star rule
        case "prayer_card": return "clock.fill"
        case "verse_card": return "text.quote"
        case "chips": return "line.3.horizontal.decrease.circle.fill"
        case "friday_card": return "building.columns.fill"
        case "asma_day": return "circle.dotted"
        case "hadith_day": return "text.book.closed.fill"
        default: return remote.ui.cards.first { $0.id == String(id.dropFirst(2)) }?.icon ?? "rectangle.fill"
        }
    }
}

final class HomeLayout: ObservableObject {
    static let shared = HomeLayout()
    private let d = UserDefaults.standard

    @Published var order: [String] { didSet { d.set(order, forKey: "home.order") } }
    @Published var hidden: Set<String> { didSet { d.set(Array(hidden), forKey: "home.hidden") } }
    @Published var hiddenCards: Set<String> { didSet { d.set(Array(hiddenCards), forKey: "home.hiddenCards") } }
    @Published var topCard: String? { didSet { d.set(topCard, forKey: "home.topCard") } }
    @Published var dismissedCards: Set<String> { didSet { d.set(Array(dismissedCards), forKey: "home.dismissedCards") } }
    @Published var grouped: Bool { didSet { d.set(grouped, forKey: "home.grouped") } }              // b74 categories on Home
    @Published var catOrder: [String] { didSet { d.set(catOrder, forKey: "home.catOrder") } }
    @Published var hiddenCats: Set<String> { didSet { d.set(Array(hiddenCats), forKey: "home.hiddenCats") } }
    @Published var showSearch: Bool { didSet { d.set(showSearch, forKey: "home.showSearch") } }   // b84 home search bar
    @Published var favTiles: [String] { didSet { d.set(favTiles, forKey: "home.favTiles") } }        // b86 star-pinned on top of Home
    @Published var recentTiles: [String] { didSet { d.set(recentTiles, forKey: "home.recentTiles") } } // b86 last opened
    @Published var showRecent: Bool { didSet { d.set(showRecent, forKey: "home.showRecent") } }

    init() {
        order = (d.array(forKey: "home.order") as? [String]) ?? []
        hidden = Set((d.array(forKey: "home.hidden") as? [String]) ?? [])
        hiddenCards = Set((d.array(forKey: "home.hiddenCards") as? [String]) ?? [])
        topCard = d.string(forKey: "home.topCard")
        dismissedCards = Set((d.array(forKey: "home.dismissedCards") as? [String]) ?? [])
        grouped = d.object(forKey: "home.grouped") as? Bool ?? true
        catOrder = (d.array(forKey: "home.catOrder") as? [String]) ?? []
        hiddenCats = Set((d.array(forKey: "home.hiddenCats") as? [String]) ?? [])
        showSearch = d.object(forKey: "home.showSearch") as? Bool ?? true
        favTiles = (d.array(forKey: "home.favTiles") as? [String]) ?? []
        recentTiles = (d.array(forKey: "home.recentTiles") as? [String]) ?? []
        showRecent = d.object(forKey: "home.showRecent") as? Bool ?? true
    }

    /// v3.8: after a settings restore from the account.
    func reload() {
        order = (d.array(forKey: "home.order") as? [String]) ?? []
        hidden = Set((d.array(forKey: "home.hidden") as? [String]) ?? [])
        hiddenCards = Set((d.array(forKey: "home.hiddenCards") as? [String]) ?? [])
        topCard = d.string(forKey: "home.topCard")
        dismissedCards = Set((d.array(forKey: "home.dismissedCards") as? [String]) ?? [])
        grouped = d.object(forKey: "home.grouped") as? Bool ?? true
        catOrder = (d.array(forKey: "home.catOrder") as? [String]) ?? []
        hiddenCats = Set((d.array(forKey: "home.hiddenCats") as? [String]) ?? [])
        showSearch = d.object(forKey: "home.showSearch") as? Bool ?? true
        favTiles = (d.array(forKey: "home.favTiles") as? [String]) ?? []
        recentTiles = (d.array(forKey: "home.recentTiles") as? [String]) ?? []
        showRecent = d.object(forKey: "home.showRecent") as? Bool ?? true
    }

    /// Every tile available in this build + downloaded content, in default order (flags can switch built-ins off).
    func available(_ r: Remote) -> [String] {
        // v3.9: «ملاحظاتي» sits last on Home (after the server tiles)
        // b36: «صفحات» lives only in the bottom tab bar now (no Home tile)
        let builtins = BuiltinTile.all.map(\.id).filter { r.flag($0 == "contact" ? "show_contact_tg" : "show_" + $0, BuiltinTile.flagDefault($0)) && V62.tileOn($0) }   // v5.1: «تواصل معنا» (Telegram) has its own switch; show_contact=false only hides the old in-app chat of ≤ 5.0.2
        return builtins.filter { $0 != "notes" } + r.ui.tiles.map { "s:" + $0.id } + builtins.filter { $0 == "notes" }
    }
    /// All available tiles in the user's order (hidden ones included), new ones at the end.
    func ordered(_ r: Remote) -> [String] {
        let all = available(r)
        if SafeMode.active { return all }          // 3.7.1 safe mode: default order
        // v4.2: the dashboard's order is the base; the user's own order (set by dragging on the phone) wins over it
        let base = serverOrdered(all, r.config.homeOrder)
        var out = HomeLayout.merge(order.filter { base.contains($0) }, base)
        // v4.8 beta: «صفحات» and «تواصل معنا» open the grid until the user (or the dashboard) places them somewhere
        let front = ["contact"].filter { out.contains($0) && !order.contains($0) && !r.config.homeOrder.contains($0) }
        if !front.isEmpty { out.removeAll { front.contains($0) }; out.insert(contentsOf: front, at: 0) }
        return out
    }
    /// v4.5: `mine` (the user's order) plus every id of `base` it lacks, each placed right after its nearest predecessor in `base`
    /// (so a newly shown tile lands beside its group, e.g. «الدول» after «ختمتي»); no predecessor → at the end.
    static func merge(_ mine: [String], _ base: [String]) -> [String] {
        var out = mine
        for (i, id) in base.enumerated() where !out.contains(id) {
            var at: Int?
            var j = i - 1
            while j >= 0, at == nil { at = out.firstIndex(of: base[j]); j -= 1 }
            if let at { out.insert(id, at: at + 1) } else { out.append(id) }
        }
        return out
    }
    /// v4.2: `all` sorted by the dashboard's home_order (from the last config, cached for offline). Ids the server lists that this
    /// build doesn't have (or a flag hides) are skipped; tiles the list doesn't name keep their default order at the end.
    func serverOrdered(_ all: [String], _ server: [String]) -> [String] {
        if server.isEmpty { return all }
        let listed = server.filter { all.contains($0) }
        return HomeLayout.merge(listed, all)       // v4.9.7: a tile the dashboard does not list yet lands beside its group (asma → after tasbeeh)
    }
    func visibleTiles(_ r: Remote) -> [String] {
        // b85 (Marco): hiding every tile really hides them all (no resurrection fallback);
        // the panel stays reachable by long-pressing the Home title.
        ordered(r).filter { SafeMode.active || !hidden.contains($0) }
    }

    func move(_ r: Remote, from: IndexSet, to: Int) {
        var list = ordered(r)
        list.move(fromOffsets: from, toOffset: to)
        // keep ids of tiles that are unavailable right now (e.g. a pack removed) so their place comes back
        order = list + order.filter { !list.contains($0) }
    }
    func toggle(_ id: String) { if hidden.contains(id) { hidden.remove(id) } else { hidden.insert(id) } }
    func toggleCard(_ id: String) { if hiddenCards.contains(id) { hiddenCards.remove(id) } else { hiddenCards.insert(id) } }

    func availableCards(_ r: Remote) -> [String] {
        let server = r.ui.cards.filter { !dismissedCards.contains($0.id) }
        var list = HomeCards.builtin.filter { r.flag("show_" + $0) }
        let top = server.filter(\.top).map { "c:" + $0.id }
        let rest = server.filter { !$0.top }.map { "c:" + $0.id }
        // server cards: "position":"top" first, the others after the verse card
        if let i = list.firstIndex(of: "verse_card") { list.insert(contentsOf: rest, at: i + 1) } else { list += rest }
        return top + list
    }
    func visibleCards(_ r: Remote) -> [String] {
        if SafeMode.active { return HomeCards.builtin }
        var list = availableCards(r).filter { !hiddenCards.contains($0) }
        if let t = topCard, let i = list.firstIndex(of: t) { list.remove(at: i); list.insert(t, at: 0) }
        return list
    }

    // MARK: b74 categories
    func orderedCategories() -> [HomeCategory] {
        let ids = HomeCategory.all.map(\.id)
        let sorted = HomeLayout.merge(catOrder.filter { ids.contains($0) }, ids)
        return sorted.compactMap { HomeCategory.get($0) }
    }
    /// Tiles of a category in the user's order (hidden ones included, for customization).
    func categoryTiles(_ c: HomeCategory, _ r: Remote) -> [String] {
        ordered(r).filter { c.tiles.contains($0) }
    }
    func visibleCategoryTiles(_ c: HomeCategory, _ r: Remote) -> [String] {
        categoryTiles(c, r).filter { SafeMode.active || !hidden.contains($0) }
    }
    func visibleCategories(_ r: Remote) -> [HomeCategory] {
        orderedCategories().filter { r.flag("show_cat_" + $0.id) && (SafeMode.active || !hiddenCats.contains($0.id)) && !visibleCategoryTiles($0, r).isEmpty }
    }
    // b89: dashboard switches for Home additions (no flag row = shown, so nothing breaks pre-publish)
    func searchOn(_ r: Remote) -> Bool { showSearch && r.flag("show_search") }
    func recentOn(_ r: Remote) -> Bool { showRecent && r.flag("show_recent") }
    func favoritesSectionOn(_ r: Remote) -> Bool { r.flag("show_favorites_section") }
    func categoryOn(_ c: HomeCategory, _ r: Remote) -> Bool { r.flag("show_cat_" + c.id) }
    func pinnedTiles(_ r: Remote) -> [String] {
        // User order (customization) controls pinned order; hidden tiles stay hidden.
        visibleTiles(r).filter { HomeCategory.pinned.contains($0) }
    }
    /// Tiles in no category (downloaded/server tiles) stay on Home after the categories.
    func uncategorizedTiles(_ r: Remote) -> [String] {
        visibleTiles(r).filter { !HomeCategory.categorized.contains($0) }
    }
    /// b85: the four pinned tiles for the panel (hidden ones included, user order).
    func pinnedForCustomize(_ r: Remote) -> [String] {
        ordered(r).filter { HomeCategory.pinned.contains($0) }
    }
    /// b85: server/downloaded tiles for the panel (hidden ones included, user order).
    func uncategorizedForCustomize(_ r: Remote) -> [String] {
        ordered(r).filter { !HomeCategory.categorized.contains($0) }
    }
    /// b85: reorder inside one group (pinned / a category / loose tiles), keeping every other tile's place.
    func moveWithin(_ ids: [String], _ r: Remote, from: IndexSet, to: Int) {
        var mine = ids
        mine.move(fromOffsets: from, toOffset: to)
        let set = Set(ids)
        var it = mine.makeIterator()
        let global = ordered(r).map { set.contains($0) ? (it.next() ?? $0) : $0 }
        order = global + order.filter { !global.contains($0) }
    }
    func moveCategory(from: IndexSet, to: Int) {
        var list = orderedCategories().map(\.id)
        list.move(fromOffsets: from, toOffset: to)
        catOrder = list
    }
    func toggleCategory(_ id: String) { if hiddenCats.contains(id) { hiddenCats.remove(id) } else { hiddenCats.insert(id) } }
    /// Reorder inside one category, keeping every other tile's place in the global order.
    func moveInCategory(_ c: HomeCategory, _ r: Remote, from: IndexSet, to: Int) {
        var mine = categoryTiles(c, r)
        mine.move(fromOffsets: from, toOffset: to)
        var it = mine.makeIterator()
        let global = ordered(r).map { c.tiles.contains($0) ? (it.next() ?? $0) : $0 }
        order = global + order.filter { !global.contains($0) }
    }

    func reset() {
        order = []; hidden = []; hiddenCards = []; topCard = nil
        grouped = true; catOrder = []; hiddenCats = []; showSearch = true
        favTiles = []; recentTiles = []; showRecent = true
    }

    // MARK: b86 presets + favorites + recent (Marco) — all instant, destinations untouched
    func toggleFav(_ id: String) {
        if let i = favTiles.firstIndex(of: id) { favTiles.remove(at: i) } else { favTiles.append(id) }
    }
    func recordRecent(_ id: String) {
        guard recentTiles.first != id else { return }
        recentTiles = Array(([id] + recentTiles.filter { $0 != id }).prefix(6))
    }
    /// «التصنيفات كاملة»: every category + tile + pinned + search, original order.
    func presetFull() {
        grouped = true; hidden = []; hiddenCats = []; order = []; catOrder = []; showSearch = true
    }
    /// «عرض كل الأزرار بدون تصنيفات»: every tile flat, original order.
    func presetFlat() {
        grouped = false; hidden = []; hiddenCats = []; order = []; catOrder = []; showSearch = true
    }
    /// «بسيط»: only the most important buttons.
    func presetSimple(_ r: Remote) {
        let keep = ["mushaf", "story", "tasbeeh", "asma", "prayer", "adhkar"]
        grouped = false; showSearch = true; hiddenCats = []
        hidden = Set(available(r)).subtracting(keep)
        order = keep
    }
    /// «رمضان»: Mushaf, adhkar and prayer times up front; the rest tucked away.
    func presetRamadan(_ r: Remote) {
        let frontCats = ["prayer_time", "quran", "adhkar_dua"]
        let otherCats = HomeCategory.all.filter { !frontCats.contains($0.id) }
        grouped = true; showSearch = true
        hiddenCats = Set(otherCats.map(\.id))
        hidden = Set(otherCats.flatMap(\.tiles))
        catOrder = frontCats + otherCats.map(\.id)
        let front = ["mushaf", "tasbeeh", "asma", "story", "prayer", "adhkar"]
        order = front + available(r).filter { !front.contains($0) }
    }

    // MARK: b87 Ramadan mode (Marco): auto in Hijri Ramadan only, preview anytime,
    // user's own layout restored afterwards; suhur has its own time before Fajr.
    @Published var ramadanAuto: Bool = UserDefaults.standard.object(forKey: "ramadan.auto") as? Bool ?? true {
        didSet { d.set(ramadanAuto, forKey: "ramadan.auto"); Notifications.reschedule() }
    }
    @Published var ramadanPreview: Bool = UserDefaults.standard.bool(forKey: "ramadan.preview") {
        didSet { d.set(ramadanPreview, forKey: "ramadan.preview") }
    }
    @Published var suhurOn: Bool = UserDefaults.standard.object(forKey: "suhur.on") as? Bool ?? true {
        didSet { d.set(suhurOn, forKey: "suhur.on"); Notifications.reschedule() }
    }
    @Published var suhurMinutes: Int = { let v = UserDefaults.standard.integer(forKey: "suhur.minutes"); return v == 0 ? 60 : v }() {
        didSet { d.set(suhurMinutes, forKey: "suhur.minutes"); Notifications.reschedule() }
    }
    /// "default" | "adhan" | "silent"
    @Published var suhurSound: String = UserDefaults.standard.string(forKey: "suhur.sound") ?? "default" {
        didSet { d.set(suhurSound, forKey: "suhur.sound"); Notifications.reschedule() }
    }
    var isRamadanNow: Bool { Hijri.isRamadan(Date()) }
    var ramadanEffective: Bool { ramadanPreview || (ramadanAuto && isRamadanNow) }
    /// b89: the dashboard can stop Ramadan mode (and its card) for everyone.
    func ramadanEffective(_ r: Remote) -> Bool { r.flag("ramadan_mode_enabled") && ramadanEffective }
    var ramadanDay: Int { Hijri.calendar().component(.day, from: Date()) }

    /// Applies/restores the Ramadan layout. Safe to call on every Home/panel appearance:
    /// it only writes when the effective state actually changed since last time.
    func ramadanCheck(_ r: Remote) {
        let applied = d.bool(forKey: "ramadan.applied")
        if ramadanEffective(r) && !applied {
            let snap: [String: Any] = ["order": order, "hidden": Array(hidden), "hiddenCats": Array(hiddenCats),
                                       "catOrder": catOrder, "grouped": grouped, "showSearch": showSearch]
            d.set(snap, forKey: "ramadan.savedLayout")
            d.set(true, forKey: "ramadan.applied")
            presetRamadan(r)
            Notifications.reschedule()
        } else if !ramadanEffective(r) && applied {
            if let snap = d.dictionary(forKey: "ramadan.savedLayout") {
                order = snap["order"] as? [String] ?? []
                hidden = Set(snap["hidden"] as? [String] ?? [])
                hiddenCats = Set(snap["hiddenCats"] as? [String] ?? [])
                catOrder = snap["catOrder"] as? [String] ?? []
                grouped = snap["grouped"] as? Bool ?? true
                showSearch = snap["showSearch"] as? Bool ?? true
            }
            d.removeObject(forKey: "ramadan.savedLayout")
            d.set(false, forKey: "ramadan.applied")
            Notifications.reschedule()
        }
    }

    // MARK: b87 settings backup (Marco): share/restore as text, no account, no server.
    static let backupKeys = ["home.order", "home.hidden", "home.hiddenCards", "home.topCard", "home.grouped",
                             "home.catOrder", "home.hiddenCats", "home.showSearch", "home.favTiles",
                             "home.recentTiles", "home.showRecent", "theme.choice", "appearance",
                             "palette.manual", "ramadan.auto", "suhur.on", "suhur.minutes", "suhur.sound"]
    func backupText() -> String {
        var keys: [String: Any] = [:]
        for k in Self.backupKeys { if let v = d.object(forKey: k) { keys[k] = v } }
        if let pal = d.string(forKey: "palette") { keys["palette"] = pal }
        let obj: [String: Any] = ["app": "tafaul", "v": 1, "keys": keys]
        let data = (try? JSONSerialization.data(withJSONObject: obj)) ?? Data()
        return "TAFAUL-BACKUP-1:" + data.base64EncodedString()
    }
    @discardableResult func restoreBackup(_ text: String) -> Bool {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard t.hasPrefix("TAFAUL-BACKUP-1:"),
              let data = Data(base64Encoded: String(t.dropFirst("TAFAUL-BACKUP-1:".count))),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              obj["app"] as? String == "tafaul",
              let keys = obj["keys"] as? [String: Any] else { return false }
        for k in Self.backupKeys + ["palette"] {
            if let v = keys[k] { d.set(v, forKey: k) } else { d.removeObject(forKey: k) }
        }
        reload()
        ramadanAuto = d.object(forKey: "ramadan.auto") as? Bool ?? true
        suhurOn = d.object(forKey: "suhur.on") as? Bool ?? true
        suhurMinutes = { let v = d.integer(forKey: "suhur.minutes"); return v == 0 ? 60 : v }()
        suhurSound = d.string(forKey: "suhur.sound") ?? "default"
        ThemeStore.shared.reloadSynced()
        Notifications.reschedule()
        return true
    }
}

struct HomeCustomizeView: View {
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var layout: HomeLayout
    @StateObject private var confirm = Box(false)
    @StateObject private var importText = Box("")
    @StateObject private var importNote = Box<String?>(nil)

    var body: some View {
        List {
            // b86: live preview — reflects every change below in the same instant.
            Section {
                preview
            } header: { Text(L("معاينة حية")) }

            // b86: ready presets (Marco) — one tap, applied on Home immediately.
            Section {
                presetRow(L("التصنيفات كاملة"), "square.grid.2x2.fill", .teal) { layout.presetFull() }
                presetRow(L("بسيط"), "sparkles", .orange) { layout.presetSimple(remote) }
                presetRow(L("رمضان"), "moon.stars.fill", .indigo) { layout.presetRamadan(remote) }
                presetRow(L("عرض كل الأزرار بدون تصنيفات"), "rectangle.grid.1x2.fill", .blue) { layout.presetFlat() }
                presetRow(L("رجوع للافتراضي"), "arrow.counterclockwise", .red) { layout.reset() }
            } header: { Text(L("أوضاع جاهزة")) }

            // b87 (Marco): Ramadan mode + its own suhur time (Ramadan only; preview shows the card, no notification).
            Section {
                Toggle(L("وضع رمضان تلقائياً"), isOn: Binding(get: { layout.ramadanAuto },
                    set: { layout.ramadanAuto = $0; layout.ramadanCheck(remote) }))
                Button {
                    layout.ramadanPreview.toggle()
                    layout.ramadanCheck(remote)
                } label: {
                    Label(layout.ramadanPreview ? L("إنهاء تجربة وضع رمضان") : L("تجربة وضع رمضان الآن"),
                          systemImage: "moon.fill")
                }
                Toggle(L("تنبيه السحور"), isOn: Binding(get: { layout.suhurOn }, set: { layout.suhurOn = $0 }))
                Picker(L("وقت السحور قبل الفجر"), selection: Binding(get: { layout.suhurMinutes }, set: { layout.suhurMinutes = $0 })) {
                    ForEach([15, 30, 45, 60, 90, 120], id: \.self) { m in
                        Text(verbatim: L("{0} دقيقة", m.ar)).tag(m)
                    }
                }
                Picker(L("صوت تنبيه السحور"), selection: Binding(get: { layout.suhurSound }, set: { layout.suhurSound = $0 })) {
                    Text(L("صوت التنبيه")).tag("default")
                    Text(L("أذان الفجر")).tag("adhan")
                    Text(L("صامت")).tag("silent")
                }
            } header: { Text(L("رمضان والسحور")) } footer: {
                Text(L("وضع رمضان وتنبيه السحور يعملان في رمضان فقط، وبعده يرجع ترتيبك العادي تلقائياً. التجربة تعرض الوضع الآن دون تنبيه فعلي."))
            }

            // b87 (Marco): settings backup as shareable text — no account, no server.
            Section {
                ShareLink(item: layout.backupText()) {
                    Label(L("مشاركة نسخة الإعدادات"), systemImage: "square.and.arrow.up")
                }
                Button {
                    UIPasteboard.general.string = layout.backupText()
                    importNote.v = L("نُسخت النسخة الاحتياطية")
                } label: { Label(L("نسخ النسخة الاحتياطية"), systemImage: "doc.on.doc") }
                TextField(L("الصق النسخة الاحتياطية هنا للاستعادة"), text: Binding(get: { importText.v }, set: { importText.v = $0 }), axis: .vertical)
                    .lineLimit(2...4)
                Button {
                    importNote.v = layout.restoreBackup(importText.v) ? L("استُعيدت إعداداتك") : L("النص الملصق ليس نسخة احتياطية صحيحة")
                    if importNote.v == L("استُعيدت إعداداتك") { importText.v = "" }
                } label: { Label(L("استعادة الإعدادات"), systemImage: "arrow.down.doc") }
                if let note = importNote.v {
                    Text(verbatim: note).font(.footnote).foregroundStyle(.secondary)
                }
            } header: { Text(L("النسخ الاحتياطي للإعدادات")) } footer: {
                Text(L("تشمل الثيم وترتيب الرئيسية والمفضلة والتخصيص. شاركها بنفسك واحفظها أين تريد، بلا حساب ولا خادم."))
            }

            Section {
                Picker(L("البطاقة العلوية"), selection: Binding(get: { layout.topCard ?? "" }, set: { layout.topCard = $0.isEmpty ? nil : $0 })) {
                    Text(L("الافتراضي")).tag("")
                    ForEach(layout.availableCards(remote), id: \.self) { id in
                        Text(verbatim: HomeCards.title(id, remote)).tag(id)
                    }
                }
            } header: { Text(L("البطاقة العلوية")) } footer: { Text(L("اختر البطاقة التي تظهر أولًا تحت العنوان.")) }

            Section {
                ForEach(layout.availableCards(remote), id: \.self) { id in
                    rowView(icon: HomeCards.icon(id, remote), color: .accentColor, title: HomeCards.title(id, remote),
                            hidden: layout.hiddenCards.contains(id)) { layout.toggleCard(id) }
                }
            } header: { Text(L("البطاقات")) }

            Section {
                Toggle(L("شريط بحث الأزرار"), isOn: Binding(get: { layout.showSearch }, set: { layout.showSearch = $0 }))
                Toggle(L("عرض كل الأزرار بدون تصنيفات"), isOn: Binding(get: { !layout.grouped }, set: { layout.grouped = !$0 }))
                Toggle(L("آخر أزرار فُتحت"), isOn: Binding(get: { layout.showRecent }, set: { layout.showRecent = $0 }))
            } footer: { Text(L("كل زر هنا يظهر أو يختفي فوراً من الرئيسية، وترتيبه ينعكس عليها مباشرة.")) }

            if layout.grouped {
                // b85 (Marco): the four prominent tiles are in the panel too — hide/show + reorder.
                Section {
                    let pinned = layout.pinnedForCustomize(remote)
                    ForEach(pinned, id: \.self) { id in
                        let t = tileInfo(id)
                        rowView(icon: t.icon, color: t.color, title: t.title, hidden: layout.hidden.contains(id), favId: id) { layout.toggle(id) }
                    }
                    .onMove { from, to in layout.moveWithin(pinned, remote, from: from, to: to) }
                } header: { Text(L("الأزرار البارزة")) } footer: { Text(L("اسحب ☰ لتغيير الترتيب، واضغط العين للإظهار أو الإخفاء.")) }

                Section {
                    ForEach(layout.orderedCategories()) { c in
                        rowView(icon: c.icon, color: c.color, title: c.title, hidden: layout.hiddenCats.contains(c.id)) { layout.toggleCategory(c.id) }
                    }
                    .onMove { from, to in layout.moveCategory(from: from, to: to) }
                } header: { Text(L("التصنيفات")) } footer: { Text(L("اسحب ☰ لتغيير الترتيب، واضغط العين للإظهار أو الإخفاء.")) }

                ForEach(layout.orderedCategories()) { c in
                    Section {
                        let tiles = layout.categoryTiles(c, remote)
                        ForEach(tiles, id: \.self) { id in
                            let t = tileInfo(id)
                            rowView(icon: t.icon, color: t.color, title: t.title, hidden: layout.hidden.contains(id), favId: id) { layout.toggle(id) }
                        }
                        .onMove { from, to in layout.moveWithin(tiles, remote, from: from, to: to) }
                    } header: { Text(verbatim: c.title) }
                }

                // b85: downloaded/server tiles (outside every category) are in the panel too.
                let loose = layout.uncategorizedForCustomize(remote)
                if !loose.isEmpty {
                    Section {
                        ForEach(loose, id: \.self) { id in
                            let t = tileInfo(id)
                            rowView(icon: t.icon, color: t.color, title: t.title, hidden: layout.hidden.contains(id), favId: id) { layout.toggle(id) }
                        }
                        .onMove { from, to in layout.moveWithin(loose, remote, from: from, to: to) }
                    } header: { Text(L("أزرار إضافية")) }
                }
            } else {
                Section {
                    ForEach(layout.ordered(remote), id: \.self) { id in
                        let t = tileInfo(id)
                        rowView(icon: t.icon, color: t.color, title: t.title, hidden: layout.hidden.contains(id), favId: id) { layout.toggle(id) }
                    }
                    .onMove { from, to in layout.move(remote, from: from, to: to) }
                } header: { Text(L("المربعات")) } footer: { Text(L("اسحب ☰ لتغيير الترتيب، واضغط العين للإظهار أو الإخفاء.")) }
            }

            Section {
                Button(role: .destructive) { confirm.v = true } label: {
                    Label(L("استعادة الافتراضي"), systemImage: "arrow.counterclockwise")
                }
            }
        }
        .environment(\.editMode, .constant(.active))
        .onAppear { layout.ramadanCheck(remote) }
        .navigationTitle(L("تخصيص الشاشة الرئيسية"))
        .confirmationDialog(L("استعادة الافتراضي"), isPresented: $confirm.v, titleVisibility: .visible) {
            Button(L("استعادة الافتراضي"), role: .destructive) { layout.reset() }
            Button(L("إلغاء"), role: .cancel) {}
        } message: { Text(L("يرجع ترتيب المربعات والبطاقات كما كان في البداية.")) }
    }

    private func tileInfo(_ id: String) -> (title: String, icon: String, color: Color) {
        if let b = BuiltinTile.get(id) { return (b.title(), b.icon, b.color) }
        if let s = remote.ui.tiles.first(where: { "s:" + $0.id == id }) { return (s.title.text, s.icon, s.color.base) }
        return (id, "square", .gray)
    }

    private func presetRow(_ title: String, _ icon: String, _ color: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                SafeSymbol56(name: icon, size: 14).frame(width: 30, height: 30).tileStyle56(color, radius: 8)
                Text(verbatim: title).foregroundStyle(.primary)
                Spacer()
                Image(systemName: "chevron.forward").font(.system(size: 12, weight: .bold)).foregroundStyle(.secondary)
            }
        }
        .buttonStyle(.borderless)
    }

    /// b86 live preview: search, favorites, pinned and categories exactly as Home shows them now.
    private var preview: some View {
        let visible = layout.visibleTiles(remote)
        let fav = layout.favTiles.filter { visible.contains($0) }
        let rest = visible.filter { !fav.contains($0) }
        let pinned = rest.filter { HomeCategory.pinned.contains($0) }
        let cats: [(HomeCategory, Int)] = layout.orderedCategories().compactMap { c in
            guard !layout.hiddenCats.contains(c.id) else { return nil }
            let n = rest.filter { c.tiles.contains($0) }.count
            return n == 0 ? nil : (c, n)
        }
        return VStack(alignment: .leading, spacing: 8) {
            if layout.showSearch {
                Label(L("ابحث عن زر…"), systemImage: "magnifyingglass")
                    .font(.system(size: 13, weight: .semibold)).foregroundStyle(.secondary)
                    .padding(.horizontal, 10).frame(height: 34).frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            if !fav.isEmpty {
                previewLine("star.fill", .yellow, L("المفضلة") + ": " + fav.map { tileInfo($0).title }.joined(separator: " · "))
            }
            if layout.showRecent {
                let recent = layout.recentTiles.filter { visible.contains($0) && !fav.contains($0) }.prefix(4)
                if !recent.isEmpty {
                    previewLine("clock.arrow.circlepath", .gray, L("آخر أزرار فُتحت") + ": " + recent.map { tileInfo($0).title }.joined(separator: " · "))
                }
            }
            if layout.grouped {
                if !pinned.isEmpty {
                    previewLine("pin.fill", .orange, pinned.map { tileInfo($0).title }.joined(separator: " · "))
                }
                ForEach(cats, id: \.0.id) { c, n in
                    previewLine(c.icon, c.color, c.title + " · " + L("{0} أزرار", n.ar))
                }
            } else {
                previewLine("rectangle.grid.1x2.fill", .blue, L("{0} أزرار", rest.count.ar))
            }
        }
        .padding(.vertical, 4)
    }

    private func previewLine(_ icon: String, _ color: Color, _ text: String) -> some View {
        HStack(spacing: 8) {
            SafeSymbol56(name: icon, size: 12).frame(width: 24, height: 24).tileStyle56(color, radius: 6)
            Text(verbatim: text).font(.system(size: 13, weight: .semibold)).lineLimit(2)
            Spacer(minLength: 0)
        }
    }

    private func rowView(icon: String, color: Color, title: String, hidden: Bool, favId: String? = nil, toggle: @escaping () -> Void) -> some View {
        HStack(spacing: 12) {
            SafeSymbol56(name: icon, size: 14)     // v4.9.6 star rule
                .frame(width: 30, height: 30)
                .tileStyle56(color, radius: 8)
                .opacity(hidden ? 0.4 : 1)
            Text(verbatim: title).foregroundStyle(hidden ? .secondary : .primary)
            Spacer()
            if let favId {
                let isFav = layout.favTiles.contains(favId)
                Button { layout.toggleFav(favId) } label: {
                    Image(systemName: isFav ? "star.fill" : "star").font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(isFav ? Color.yellow : Color.secondary)
                        .frame(width: 36, height: 32)
                }
                .buttonStyle(.borderless)
                .accessibilityLabel(isFav ? L("إزالة من المفضلة") : L("تثبيت في المفضلة"))
            }
            Button(action: toggle) {
                Image(systemName: hidden ? "eye.slash" : "eye").font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(hidden ? Color.secondary : Color.accentColor)
                    .frame(width: 36, height: 32)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel(hidden ? L("إظهار") : L("إخفاء"))
        }
    }
}
