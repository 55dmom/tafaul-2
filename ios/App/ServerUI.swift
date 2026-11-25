
import Foundation
import SwiftUI

// MARK: - v3.7 server-driven content and UI (schema: /home/user/tab/files/tafaul_server_ui_schema.md)
// A content pack is DATA ONLY. The app reads known fields, ignores everything else, and renders the data in its own
// views. Nothing in a pack is executed, evaluated or loaded as code.

/// Text in several languages: a plain string (Arabic) or {"ar": "...", "en": "...", ...}.
struct LText: Equatable {
    var map: [String: String]
    init?(_ v: Any?) {
        if let s = v as? String { let t = s.trimmingCharacters(in: .whitespacesAndNewlines); if t.isEmpty { return nil }; map = ["ar": t]; return }
        guard let o = v as? [String: Any] else { return nil }
        var m: [String: String] = [:]
        for (k, x) in o { if let s = x as? String { let t = s.trimmingCharacters(in: .whitespacesAndNewlines); if !t.isEmpty { m[k] = t } } }
        if m.isEmpty { return nil }
        map = m
    }
    init?(_ m: [String: String]) { self.init(m as Any) }
    /// Current app language → its base language → Arabic → any.
    var text: String {
        let c = Lang.current.rawValue
        if let v = map[c] { return v }
        let base = c.split(separator: "-").first.map(String.init) ?? c
        if let v = map.first(where: { $0.key.split(separator: "-").first.map(String.init) == base })?.value { return v }
        return map["ar"] ?? map.values.sorted().first ?? ""
    }
    /// Only the exact app language (for translations shown under an Arabic original).
    var exact: String? { Lang.isArabic ? nil : map[Lang.current.rawValue] }
}

/// Bundled SF Symbols a pack may name (anything else falls back to "sparkles").
enum ServerIcon {
    static let allowed: Set<String> = [
        "sparkles", "star.fill", "heart.fill", "sun.max.fill", "sunrise.fill", "sunset.fill", "moon.fill", "moon.stars.fill",
        "moon.circle", "book.fill", "book.closed.fill", "books.vertical.fill", "text.book.closed.fill", "text.quote",
        "quote.bubble.fill", "hands.and.sparkles.fill", "hand.raised.fill", "leaf.fill", "drop.fill", "flame.fill",
        "lightbulb.fill", "bell.fill", "megaphone.fill", "gift.fill", "calendar", "clock.fill", "checklist",
        "checkmark.seal.fill", "seal.fill", "building.columns.fill", "house.fill", "globe", "link", "info.circle.fill",
        "questionmark.circle.fill", "person.2.fill", "figure.walk", "graduationcap.fill", "music.note", "speaker.wave.2.fill",
        "play.circle.fill", "photo.fill", "square.grid.2x2.fill", "circle.hexagongrid.fill", "location.north.line.fill",
        "chart.bar.fill", "rosette", "crown.fill", "tree.fill", "cloud.sun.fill", "sparkle", "wand.and.stars"
    ]
    static func name(_ v: Any?) -> String {
        guard let s = v as? String, allowed.contains(s) else { return "sparkles" }
        return s
    }
}

/// Built-in screens a pack action may open (ids are stable across versions).
enum BuiltinScreen {
    static let routes: [String: Route] = [
        "report": .report, "prayer": .prayer, "adhkar": .adhkar, "mushaf": .mushaf, "tasbeeh": .tasbeeh, "qibla": .qibla,
        "quit": .quit, "duas": .duas, "habits": .habits, "occasions": .occasions, "challenge": .challenge, "fasting": .fasting,
        "progress": .progress, "poems": .poems, "favorites": .favorites, "widget_design": .widgetDesign, "settings": .settings,
        "home_customize": .homeCustomize, "packs": .packs, "notes": .notes, "khatma": .khatma, "gratitude": .gratitude, "daily_goals": .dailyGoals, "profile": .profile, "prayer_settings": .prayerSettings, "home": .home
    ]
}

enum ServerAction: Equatable {
    case section(String), url(URL), screen(Route)

    /// {"type":"section","id":"…"} · {"type":"url","url":"https://…"} · {"type":"screen","id":"prayer"}
    /// or the short forms "section:…", "url:https://…", "screen:…".
    init?(_ v: Any?) {
        var type = "", arg = ""
        if let s = v as? String, let i = s.firstIndex(of: ":") {
            type = String(s[..<i]); arg = String(s[s.index(after: i)...])
        } else if let o = v as? [String: Any] {
            type = (o["type"] as? String) ?? ""
            arg = (o["id"] as? String) ?? (o["url"] as? String) ?? ""
        } else { return nil }
        switch type {
        case "section": guard !arg.isEmpty else { return nil }; self = .section(arg)
        case "url": guard let u = URL(string: arg), u.scheme == "https" else { return nil }; self = .url(u)
        case "screen": guard let r = BuiltinScreen.routes[arg] else { return nil }; self = .screen(r)
        default: return nil
        }
    }
}

struct ServerItem: Identifiable, Equatable {
    enum Kind: String { case dhikr, dua, hadith, poetry, text }
    let id: String
    let kind: Kind
    let ar: String
    let translations: [String: String]
    let source: String?
    let poet: String?
    let count: Int?
    let note: LText?
    var religious: Bool { kind == .dhikr || kind == .dua || kind == .hadith }
    var translation: String? { Lang.isArabic ? nil : translations[Lang.current.rawValue] }

    init?(_ o: [String: Any], defaultKind: Kind, index: Int) {
        let rawKind = (o["type"] as? String) ?? (o["kind"] as? String)
        if let r = rawKind, ["quran", "ayah", "verse_quran"].contains(r) { return nil }   // Qur'an only from the verified built-in mushaf
        let k = rawKind.flatMap(Kind.init(rawValue:)) ?? defaultKind
        guard let ar = (o["ar"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !ar.isEmpty else { return nil }
        let src = (o["source"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        // religious text without a source is not shown
        if k == .dhikr || k == .dua || k == .hadith, src?.isEmpty ?? true { return nil }
        var tr: [String: String] = [:]
        for (lk, v) in ((o["translations"] ?? o["tr"]) as? [String: Any]) ?? [:] {
            if let s = v as? String, !s.trimmingCharacters(in: .whitespaces).isEmpty, lk != "ar" { tr[lk] = s }
        }
        id = (o["id"] as? String) ?? (o["id"] as? Int).map { String($0) } ?? "i\(index)"
        kind = k; self.ar = ar; translations = tr
        source = (src?.isEmpty ?? true) ? nil : src
        poet = (o["poet"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        count = (o["count"] as? Int).flatMap { $0 > 1 && $0 <= 1000 ? $0 : nil }
        note = LText(o["note"])
    }
}

/// v3.9: where a section's items live in the app («كل شي يروح لصنفه»).
enum SectionPlacement: Equatable {
    case home                    // its own screen + an automatic Home tile (3.7 behaviour)
    case adhkar(String)          // merged into a built-in adhkar session: sabah | masa | both | salah | nawm
    case adhkarGroup             // a new sub-category inside الأذكار
    case duas                    // merged into «دعائي»
    case poems                   // merged into «أبيات الشعر»

    static func parse(_ raw: String?, kind: ServerItem.Kind) -> SectionPlacement {
        switch (raw ?? "").lowercased().trimmingCharacters(in: .whitespaces) {
        case "morning", "sabah", "الصباح", "أذكار الصباح": return .adhkar("sabah")
        case "evening", "masa", "المساء", "أذكار المساء": return .adhkar("masa")
        case "morning_evening", "both", "sabah_masa": return .adhkar("both")
        case "after_prayer", "salah", "بعد الصلاة": return .adhkar("salah")
        case "sleep", "nawm", "النوم": return .adhkar("nawm")
        case "adhkar", "dhikr", "الأذكار": return .adhkarGroup
        case "duas", "dua", "الأدعية", "دعائي": return .duas
        case "poems", "poetry", "الشعر", "أبيات الشعر": return .poems
        case "home": return .home
        default:
            switch kind {
            case .dhikr: return .adhkarGroup
            case .dua: return .duas
            case .poetry: return .poems
            case .hadith, .text: return .home
            }
        }
    }
}

struct ServerSection: Identifiable, Equatable {
    let id: String
    let title: LText
    let subtitle: LText?
    let intro: LText?
    let icon: String
    let color: SafeColor
    let items: [ServerItem]
    let placement: SectionPlacement

    init?(_ o: [String: Any], fallbackID: String? = nil, fallbackTitle: LText? = nil, defaultKind: ServerItem.Kind = .text) {
        guard let id = (o["id"] as? String) ?? fallbackID, !id.isEmpty, let title = LText(o["title"]) ?? fallbackTitle else { return nil }
        let cat = (o["category"] as? String) ?? (o["placement"] as? String)
        // v3.9: a section placed in adhkar/duas/poems defaults to that item type (so the source rule applies)
        let catKind: ServerItem.Kind? = {
            switch SectionPlacement.parse(cat, kind: .text) {
            case .adhkar, .adhkarGroup: return .dhikr
            case .duas: return .dua
            case .poems: return .poetry
            case .home: return nil
            }
        }()
        let k = ((o["item_type"] as? String) ?? (o["kind"] as? String)).flatMap(ServerSection.kind) ?? catKind ?? defaultKind
        let raw = (o["items"] as? [[String: Any]]) ?? []
        let items = raw.enumerated().compactMap { ServerItem($0.element, defaultKind: k, index: $0.offset) }
        guard !items.isEmpty else { return nil }
        self.id = id; self.title = title
        subtitle = LText(o["subtitle"]); intro = LText(o["intro"])
        icon = ServerIcon.name(o["icon"])
        color = (o["color"] as? String).flatMap(SafeColor.init(rawValue:)) ?? .teal
        self.items = Array(items.prefix(2000))
        placement = SectionPlacement.parse(cat, kind: k)
    }
    static func kind(_ s: String) -> ServerItem.Kind? {
        switch s {
        case "adhkar", "dhikr": return .dhikr
        case "duas", "dua": return .dua
        case "hadith", "ahadith": return .hadith
        case "poetry", "poems": return .poetry
        case "text", "texts": return .text
        default: return nil
        }
    }
}

struct ServerTile: Identifiable, Equatable {
    let id: String
    let title: LText
    let subtitle: LText?
    let icon: String
    let color: SafeColor
    let action: ServerAction
    /// A section that no tile points at still gets one (so a simple content pack shows up on Home by itself).
    init(section s: ServerSection) {
        id = s.id; title = s.title; subtitle = s.subtitle; icon = s.icon; color = s.color; action = .section(s.id)
    }
    init?(_ o: [String: Any]) {
        guard let id = o["id"] as? String, !id.isEmpty, let t = LText(o["title"]), let a = ServerAction(o["action"]) else { return nil }
        self.id = id; title = t; subtitle = LText(o["subtitle"])
        icon = ServerIcon.name(o["icon"])
        color = (o["color"] as? String).flatMap(SafeColor.init(rawValue:)) ?? .teal
        action = a
    }
}

struct ServerCard: Identifiable, Equatable {
    let id: String
    let title: LText
    let body: LText?
    let icon: String
    let color: SafeColor
    let action: ServerAction?
    let button: LText?
    let dismissible: Bool
    let top: Bool
    init?(_ o: [String: Any]) {
        guard let id = o["id"] as? String, !id.isEmpty, let t = LText(o["title"]) else { return nil }
        self.id = id; title = t; body = LText(o["body"])
        icon = ServerIcon.name(o["icon"])
        color = (o["color"] as? String).flatMap(SafeColor.init(rawValue:)) ?? .gold
        action = ServerAction(o["action"]); button = LText(o["button"])
        dismissible = (o["dismissible"] as? Bool) ?? true
        top = (o["position"] as? String) == "top"
    }
}

struct ServerTheme: Equatable {
    let id: String
    let palette: Palette?
    let accent: SafeColor?
    let force: Bool
    /// v3.10: decorations (see Decor310.swift); nil = the built-in set for this id, if any
    var decor: ThemeDecor? = nil
    init(id: String, palette: Palette?, accent: SafeColor?, force: Bool, decor: ThemeDecor? = nil) { self.id = id; self.palette = palette; self.accent = accent; self.force = force; self.decor = decor }
    init?(_ o: [String: Any]) {
        let p = (o["palette"] as? String).flatMap(Palette.init(rawValue:))
        let a = (o["accent"] as? String).flatMap(SafeColor.init(rawValue:))
        let dc = ThemeDecor.parse(o["decor"])
        if p == nil && a == nil && dc == nil { return nil }
        palette = p; accent = a; force = (o["force"] as? Bool) ?? false; decor = dc
        id = (o["id"] as? String) ?? "\(p?.rawValue ?? "-").\(a?.rawValue ?? "-").\(force)"
    }
}

/// One parsed pack.
/// v3.9: a font file a pack adds to the font list (registered at runtime for this app only; data, not code).
struct ServerFontInfo: Equatable {
    let id: String
    let name: LText
    let url: URL
    let sha256: String
    init?(_ o: [String: Any]) {
        guard let id = o["id"] as? String, id.range(of: "^[a-z0-9][a-z0-9_-]{0,63}$", options: .regularExpression) != nil,
              let name = LText(o["name"] ?? o["title"]), let us = o["url"] as? String, let u = URL(string: us), u.scheme == "https",
              let sha = (o["sha256"] as? String)?.lowercased(), sha.count == 64 else { return nil }
        self.id = id; self.name = name; url = u; sha256 = sha
    }
}

struct ServerPack {
    var title: LText?
    var fonts: [ServerFontInfo] = []
    var minApp: String?
    var sections: [ServerSection] = []
    var tiles: [ServerTile] = []
    var cards: [ServerCard] = []
    var theme: ServerTheme?
    var texts: [String: [String: String]] = [:]
    /// v3.10 b22: {"config": {"telegram_channel_url": "...", ...}} — the same string settings as config.app_info (AppInfo)
    var config: [String: String] = [:]

    /// nil = not a pack this build understands (not JSON, not an object, or schema > 1).
    init?(data: Data, packID: String = "pack") {
        guard let j = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return nil }
        let schema = (j["schema"] as? Int) ?? 1
        guard schema == 1 else { return nil }
        minApp = j["min_app_version"] as? String
        title = LText(j["title"]) ?? LText(j["name"])
        fonts = ((j["fonts"] as? [[String: Any]]) ?? []).compactMap(ServerFontInfo.init)
        let kind = (j["kind"] as? String) ?? "bundle"
        for (i, s) in ((j["sections"] as? [[String: Any]]) ?? []).enumerated() {
            if let x = ServerSection(s, fallbackID: "section\(i)") { sections.append(x) }
        }
        // the contract's simple shape: {"kind":"adhkar","items":[…]} → one section named after the pack
        if j["items"] != nil, let k = ServerSection.kind(kind),
           let x = ServerSection(j, fallbackID: (j["id"] as? String) ?? packID, fallbackTitle: LText(j["title"]) ?? LText(L("محتوى جديد")), defaultKind: k) {
            sections.append(x)
        }
        if let h = j["home"] as? [String: Any] {
            tiles = ((h["tiles"] as? [[String: Any]]) ?? []).compactMap(ServerTile.init)
            cards = ((h["cards"] as? [[String: Any]]) ?? []).compactMap(ServerCard.init)
        }
        theme = (j["theme"] as? [String: Any]).flatMap(ServerTheme.init)
        // v3.10: a pack-level "decor" decorates the pack's theme (a theme's own "decor" wins)
        if var t = theme, t.decor == nil, let dc = ThemeDecor.parse(j["decor"]) { t.decor = dc; theme = t }
        for (k, v) in (j["texts"] as? [String: Any]) ?? [:] {
            guard ServerUI.overridable(k), let m = LText(v)?.map else { continue }
            texts[k] = m
        }
        for (k, v) in (j["config"] as? [String: Any]) ?? [:] { if let s = v as? String { config[k] = s } }
        if sections.isEmpty && tiles.isEmpty && cards.isEmpty && theme == nil && texts.isEmpty && fonts.isEmpty && config.isEmpty && !["bundle", "ui"].contains(kind) { return nil }
    }
}

/// Everything from the installed packs, merged in pack-id order (a later pack replaces an earlier one's same id).
struct ServerUI {
    var sections: [String: ServerSection] = [:]
    var tiles: [ServerTile] = []
    var cards: [ServerCard] = []
    var theme: ServerTheme?
    var textOverrides: [String: [String: String]] = [:]
    var config: [String: String] = [:]          // v3.10 b22
    /// v3.9: every pack's theme (pack-id order) with the pack's title, for ThemeResolver
    var packThemes: [(theme: ServerTheme, title: LText?)] = []
    var fonts: [ServerFontInfo] = []

    static func merge(_ packs: [ServerPack], titles: [LText?] = []) -> ServerUI {
        var u = ServerUI()
        for (i, p) in packs.enumerated() {
            for s in p.sections { u.sections[s.id] = s }
            if let t = p.theme { u.packThemes.append((t, p.title ?? (i < titles.count ? titles[i] : nil))) }
            for f in p.fonts { u.fonts.removeAll { $0.id == f.id }; u.fonts.append(f) }
            for t in p.tiles { u.tiles.removeAll { $0.id == t.id }; u.tiles.append(t) }
            for c in p.cards { u.cards.removeAll { $0.id == c.id }; u.cards.append(c) }
            if let t = p.theme { u.theme = t }
            for (k, m) in p.texts { u.textOverrides[k, default: [:]].merge(m) { _, b in b } }
            for (k, v) in p.config { u.config[k] = v }
        }
        // a tile/card that points at a missing section is dropped
        u.tiles.removeAll { if case .section(let id) = $0.action { return u.sections[id] == nil }; return false }
        // every section is reachable: one without a tile gets an automatic tile
        let linked = Set(u.tiles.compactMap { t -> String? in if case .section(let id) = t.action { return id }; return nil })
        for id in u.sections.keys.sorted() where !linked.contains(id) && !u.tiles.contains(where: { $0.id == id }) && u.sections[id]?.placement == .home {
            if let s = u.sections[id] { u.tiles.append(ServerTile(section: s)) }
        }
        u.cards = u.cards.filter { c in if case .section(let id)? = c.action { return u.sections[id] != nil }; return true }
        return u
    }

    /// UI strings a pack may override: known UI keys of this build only, never the religious-text notes or the privacy text.
    static let locked: Set<String> = [
        "ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي",
        PrivacyText.full, PrivacyText.short, PrivacyText.packs, PrivacyText.about, PrivacyText.account, PrivacyText.more, PrivacyText.label
    ]
    static func overridable(_ key: String) -> Bool {
        !locked.contains(key) && Lang.table("en")[key] != nil
    }
}
