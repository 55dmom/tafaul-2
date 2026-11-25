import Foundation
// MARK: - v3.10 occasion decorations (images are DATA, never code)
// A theme can carry `decor`: hanging/overlay pictures in a band at the top of Home, a faint tiled pattern behind every
// screen, and Home tile icon overrides. Built-in themes use bundled PNGs (Decor/<name>@3x.png); packs may name the same
// bundled assets ({"asset":"lantern"}) or https images checked by SHA-256 and cached in Application Support/decor.

enum DecorSource: Equatable {
    case asset(String)
    case remote(URL, String)

    static func validName(_ n: String) -> Bool { n.range(of: "^[a-z0-9_]{1,40}$", options: .regularExpression) != nil }

    init?(_ v: Any?) {
        if let s = v as? String {
            let n = s.hasPrefix("asset:") ? String(s.dropFirst(6)) : s
            guard DecorSource.validName(n) else { return nil }
            self = .asset(n); return
        }
        guard let o = v as? [String: Any] else { return nil }
        if let n = (o["asset"] as? String) ?? (o["builtin"] as? String) {
            guard DecorSource.validName(n) else { return nil }
            self = .asset(n); return
        }
        guard let us = o["url"] as? String, let u = URL(string: us), u.scheme == "https",
              let sha = (o["sha256"] as? String)?.lowercased(), sha.count == 64, sha.allSatisfy({ $0.isHexDigit }) else { return nil }
        self = .remote(u, sha)
    }
}

struct DecorItem: Equatable {
    let src: DecorSource
    /// top (a full-width strip) · top-leading · top-center · top-trailing · bottom-leading · bottom-center · bottom-trailing
    let position: String
    /// 0…1 from the leading edge (overrides the corner's default spot)
    let x: Double?
    /// width in points (strips: always the full width)
    let width: Double?
    let sway: Bool

    init(_ src: DecorSource, _ position: String, x: Double? = nil, width: Double? = nil, sway: Bool? = nil) {
        self.src = src; self.position = position; self.x = x; self.width = width
        self.sway = sway ?? (position.hasPrefix("top") && position != "top")
    }
    init?(_ v: Any?) {
        guard let o = v as? [String: Any], let s = DecorSource(o) else { return nil }
        var p = ((o["position"] as? String) ?? "top-leading").lowercased()
        let ok = ["top", "top-leading", "top-center", "top-trailing", "bottom-leading", "bottom-center", "bottom-trailing"]
        if !ok.contains(p) { p = p.contains("trailing") || p.contains("right") ? "top-trailing" : (p.contains("center") ? "top-center" : "top-leading") }
        let x = (o["x"] as? NSNumber)?.doubleValue.clamped(0, 1)
        let w = (o["width"] as? NSNumber)?.doubleValue.clamped(12, 200)
        self.init(s, p, x: x, width: w, sway: o["sway"] as? Bool)
    }
    var isStrip: Bool { position == "top" }
    var atBottom: Bool { position.hasPrefix("bottom") }
}

struct DecorBackground: Equatable {
    let src: DecorSource
    let opacity: Double
    /// true: the picture is drawn in the text colour (white on dark, black on light) — for white line patterns
    let tint: Bool
}

enum DecorIcon: Equatable {
    case sf(String)
    case image(DecorSource, template: Bool)

    init?(_ v: Any?) {
        if let s = v as? String {
            if s.hasPrefix("sf:") {
                let n = String(s.dropFirst(3))
                guard n.range(of: "^[a-z0-9.]{1,60}$", options: .regularExpression) != nil else { return nil }
                self = .sf(n); return
            }
            guard let src = DecorSource(s) else { return nil }
            self = .image(src, template: true); return
        }
        guard let o = v as? [String: Any], let src = DecorSource(o) else { return nil }
        self = .image(src, template: (o["template"] as? Bool) ?? false)
    }
}

struct ThemeDecor: Equatable {
    var overlay: [DecorItem] = []
    var background: DecorBackground? = nil
    var icons: [String: DecorIcon] = [:]
    /// height of the decoration band at the top of Home (points)
    var height: Double = 72
    var isEmpty: Bool { overlay.isEmpty && background == nil && icons.isEmpty }

    /// From JSON: a string naming a built-in set ("ramadan" / "set:ramadan"), or an object
    /// {"set"?, "overlay"?, "background"?, "icons"?, "height"?}; keys given replace the set's.
    static func parse(_ v: Any?) -> ThemeDecor? {
        if let s = v as? String {
            let n = s.hasPrefix("set:") ? String(s.dropFirst(4)) : (s.hasPrefix("builtin:") ? String(s.dropFirst(8)) : s)
            return DecorSets.builtin[n]
        }
        guard let o = v as? [String: Any] else { return nil }
        var d = (o["set"] as? String).flatMap { DecorSets.builtin[$0] } ?? ThemeDecor()
        if let a = o["overlay"] as? [Any] { d.overlay = Array(a.compactMap(DecorItem.init).prefix(10)) }
        if o["background"] is NSNull { d.background = nil }
        if let b = o["background"] as? [String: Any], let s = DecorSource(b) {
            let op = (b["opacity"] as? NSNumber)?.doubleValue ?? 0.07
            d.background = DecorBackground(src: s, opacity: op.clamped(0, 0.3), tint: (b["tint"] as? Bool) ?? false)
        }
        if let ic = o["icons"] as? [String: Any] {
            var m = d.icons
            for (k, v) in ic.prefix(80) where k.range(of: "^[a-z0-9_:.-]{1,64}$", options: .regularExpression) != nil {
                if v is NSNull { m[k] = nil } else if let i = DecorIcon(v) { m[k] = i }
            }
            d.icons = m
        }
        if let h = (o["height"] as? NSNumber)?.doubleValue { d.height = h.clamped(36, 130) }
        return d.isEmpty ? nil : d
    }
}

extension Double {
    func clamped(_ lo: Double, _ hi: Double) -> Double { Swift.min(Swift.max(self, lo), hi) }
}

// MARK: - built-in sets (bundled art, flat 2D, no faces/people)

enum DecorSets {
    private static func a(_ n: String) -> DecorSource { .asset(n) }
    private static func bg(_ n: String, _ op: Double = 0.07) -> DecorBackground { DecorBackground(src: .asset(n), opacity: op, tint: true) }
    private static func tpl(_ n: String) -> DecorIcon { .image(.asset(n), template: true) }

    static let builtin: [String: ThemeDecor] = {
        var m: [String: ThemeDecor] = [:]
        m["ramadan"] = ThemeDecor(overlay: [
            DecorItem(a("lantern"), "top-leading", x: 0.07, width: 34),
            DecorItem(a("crescent"), "top-leading", x: 0.26, width: 34),
            DecorItem(a("lantern"), "top-trailing", x: 0.74, width: 26),
            DecorItem(a("lantern"), "top-trailing", x: 0.93, width: 34),
        ], background: bg("pattern_star"), icons: [
            "adhkar": tpl("icon_lantern"), "fasting": .sf("moon.stars.fill"), "tasbeeh": .sf("sparkles"), "duas": .sf("moon.stars"),
        ], height: 86)
        m["eid-fitr"] = ThemeDecor(overlay: [
            DecorItem(a("bunting_fitr"), "top"),
            DecorItem(a("balloons"), "bottom-trailing", x: 0.9, width: 34, sway: true),
            DecorItem(a("sparkles"), "bottom-leading", x: 0.1, width: 44),
        ], background: bg("pattern_dots"), icons: [
            "favorites": .sf("gift.fill"), "habits": .sf("party.popper.fill"), "poems": .sf("sparkles"),
        ], height: 82)
        m["eid-adha"] = ThemeDecor(overlay: [
            DecorItem(a("bunting_adha"), "top"),
            DecorItem(a("sheep"), "bottom-leading", x: 0.12, width: 50),
            DecorItem(a("sheep"), "bottom-trailing", x: 0.88, width: 42),
        ], background: bg("pattern_star", 0.06), icons: [
            "habits": tpl("icon_sheep"), "favorites": .sf("gift.fill"), "prayer": .sf("sun.max.fill"),
        ], height: 84)
        let sun = ThemeDecor(overlay: [
            DecorItem(a("sun_ornament"), "top-leading", x: 0.08, width: 30),
            DecorItem(a("sparkles"), "top-center", x: 0.5, width: 40, sway: false),
            DecorItem(a("sun_ornament"), "top-trailing", x: 0.92, width: 30),
        ], background: bg("pattern_lattice", 0.06), icons: ["adhkar": .sf("sun.max.fill"), "prayer": .sf("sunrise.fill")], height: 72)
        m["dhul-hijjah"] = sun
        var ar = sun; ar.icons = ["duas": .sf("sunrise.fill"), "prayer": .sf("sun.max.fill")]
        m["arafah"] = ar
        m["hijri-new-year"] = ThemeDecor(overlay: [
            DecorItem(a("crescent"), "top-leading", x: 0.09, width: 32),
            DecorItem(a("sparkles"), "top-center", x: 0.5, width: 40, sway: false),
            DecorItem(a("star_ornament"), "top-trailing", x: 0.91, width: 28),
        ], background: bg("pattern_star", 0.06), icons: ["report": .sf("calendar.badge.plus"), "fasting": .sf("moon.fill")], height: 72)
        m["ashura"] = ThemeDecor(overlay: [
            DecorItem(a("star_ornament"), "top-leading", x: 0.09, width: 28),
            DecorItem(a("star_ornament"), "top-trailing", x: 0.9, width: 24),
        ], background: bg("pattern_dots", 0.06), icons: ["fasting": .sf("moon.fill")], height: 70)
        m["white-days"] = ThemeDecor(overlay: [
            DecorItem(a("sparkles"), "top-leading", x: 0.14, width: 40, sway: false),
            DecorItem(a("moon_full"), "top-trailing", x: 0.88, width: 46, sway: false),
        ], background: bg("pattern_dots", 0.06), icons: ["fasting": .sf("moon.circle.fill")], height: 66)
        var ye = ThemeDecor(overlay: [
            DecorItem(a("bunting_ye"), "top"),
            DecorItem(a("flag_ye"), "bottom-leading", x: 0.08, width: 32),
            DecorItem(a("flag_ye"), "bottom-trailing", x: 0.92, width: 32),
        ], background: bg("pattern_lattice", 0.06), icons: [
            "favorites": .image(.asset("icon_flag_ye"), template: false), "habits": .sf("flag.fill"), "progress": .sf("star.fill"),
        ], height: 84)
        m["yemen-unity"] = ye
        m["yemen-sep26"] = ye
        // v3.10 b18: Saudi National Day — green/white bunting, palms, the palm-and-crossed-swords emblem (no flag, no writing)
        var sa = ThemeDecor(overlay: [
            DecorItem(a("bunting_sa"), "top"),
            DecorItem(a("palm_sa"), "bottom-leading", x: 0.08, width: 36),
            DecorItem(a("pennant_sa"), "bottom-leading", x: 0.22, width: 26),
            DecorItem(a("emblem_sa"), "bottom-center", x: 0.5, width: 42, sway: false),
            DecorItem(a("pennant_sa"), "bottom-trailing", x: 0.78, width: 26),
            DecorItem(a("palm_sa"), "bottom-trailing", x: 0.92, width: 36),
        ], background: bg("pattern_lattice", 0.06), icons: [
            "favorites": .image(.asset("icon_emblem_sa"), template: false), "habits": tpl("icon_palm"), "progress": .sf("star.fill"),
        ], height: 90)
        m["saudi-national"] = sa
        // v3.10 b20: a full icon set per occasion (the hand-picked ones above win)
        for (id, set) in ThemeIconSets.sets { if var d = m[id] { d.icons = set.merging(d.icons) { _, mine in mine }; m[id] = d } }
        // v3.10 b21: in-screen icons ("in:<symbol>") for the same sets
        for (id, set) in InScreenIcons.sets { if var d = m[id] { d.icons = set.merging(d.icons) { _, mine in mine }; m[id] = d } }
        sa.icons = m["saudi-national"]!.icons; ye.icons = m["yemen-unity"]!.icons
        // aliases the dashboard editor can name
        m["saudi"] = sa; m["national-day"] = sa
        m["yemen"] = ye; m["eid"] = m["eid-fitr"]
        return m
    }()
}


// MARK: - v3.10 b20: every button changes with the occasion theme (Home tiles, the 5 tab bar items, settings rows)
// Keys: Home tile ids · "tab:quit" "tab:adhkar" "tab:home" "tab:duas" "tab:settings" · "row:<symbol>" for settings rows.
// SF Symbols by default; a server theme's decor.icons can replace any key ("sf:<name>" or an image).
enum ThemeIconSets {
    static let tileKeys = ["occasions", "challenge", "report", "prayer", "adhkar", "mushaf", "tasbeeh", "qibla", "quit", "duas", "habits", "fasting",
                           "progress", "poems", "favorites", "widget_design", "settings", "notes"]
    static let tabKeys = ["tab:quit", "tab:adhkar", "tab:home", "tab:duas", "tab:settings"]

    /// A settings-row symbol → the tile whose themed icon it borrows (same meaning, same picture).
    static let rowToTile: [String: String] = [
        "calendar": "fasting", "checklist": "habits", "building.columns.fill": "prayer", "sunrise.fill": "adhkar",
        "moon.stars.fill": "duas", "square.on.square.squareshape.controlhandles": "widget_design", "square.grid.2x2.fill": "progress",
        "checkmark.circle.fill": "habits", "bed.double.fill": "notes",
    ]
    static func rowKey(_ symbol: String) -> String { rowToTile[symbol] ?? "row:" + symbol }

    private static func s(_ m: [String: String]) -> [String: DecorIcon] { m.mapValues { .sf($0) } }

    static let sets: [String: [String: DecorIcon]] = {
        var r: [String: [String: DecorIcon]] = [:]
        let common = ["widget_design": "square.grid.3x3.fill", "settings": "gearshape.2.fill", "tab:settings": "gearshape.2.fill",
                      "poems": "quote.bubble.fill", "mushaf": "book.closed.circle.fill", "qibla": "location.north.circle.fill",
                      "row:paintpalette.fill": "paintbrush.pointed.fill", "row:textformat": "character.book.closed.fill",
                      "row:globe": "globe.asia.australia.fill", "row:person.crop.circle.fill": "person.circle.fill",
                      "occasions": "calendar.circle.fill", "challenge": "flag.2.crossed.fill"]
        func make(_ m: [String: String], _ extra: [String: DecorIcon] = [:]) -> [String: DecorIcon] {
            var x = s(common.merging(m) { _, b in b }); for (k, v) in extra { x[k] = v }; return x
        }
        let lantern = DecorIcon.image(.asset("icon_lantern"), template: true)
        let sheep = DecorIcon.image(.asset("icon_sheep"), template: true)
        let palm = DecorIcon.image(.asset("icon_palm"), template: true)
        r["ramadan"] = make([
            "report": "moon.circle.fill", "prayer": "moon.haze.fill", "tasbeeh": "sparkles", "quit": "moon.zzz.fill",
            "duas": "moon.stars", "habits": "star.square.fill", "fasting": "moon.stars.fill", "progress": "star.leadinghalf.filled",
            "favorites": "star.circle.fill", "notes": "scroll.fill", "tab:quit": "moon.zzz.fill", "tab:home": "moon.stars.fill",
            "tab:duas": "moon.stars", "row:paintpalette.fill": "moon.stars.circle.fill", "occasions": "moon.stars.circle.fill"],
            ["adhkar": lantern, "tab:adhkar": lantern])
        r["eid-fitr"] = make([
            "report": "chart.bar.doc.horizontal.fill", "prayer": "sun.max.fill", "adhkar": "sparkles", "mushaf": "books.vertical.fill",
            "tasbeeh": "circle.grid.cross.fill", "quit": "balloon.fill", "duas": "hands.sparkles.fill", "habits": "party.popper.fill",
            "fasting": "birthday.cake.fill", "progress": "chart.line.uptrend.xyaxis", "favorites": "gift.fill", "notes": "envelope.fill",
            "tab:quit": "balloon.fill", "tab:adhkar": "sparkles", "tab:home": "gift.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "balloon.2.fill", "occasions": "balloon.2.fill", "challenge": "trophy.fill"])
        r["eid-adha"] = make([
            "report": "chart.bar.doc.horizontal.fill", "prayer": "sun.max.fill", "adhkar": "sparkles", "mushaf": "books.vertical.fill",
            "tasbeeh": "circle.grid.cross.fill", "qibla": "safari.fill", "quit": "leaf.circle.fill", "duas": "hands.sparkles.fill",
            "fasting": "calendar.circle.fill", "progress": "mountain.2.fill", "favorites": "gift.fill", "notes": "envelope.fill",
            "tab:adhkar": "sun.max.fill", "tab:home": "tent.fill", "tab:duas": "hands.sparkles.fill", "row:paintpalette.fill": "gift.fill", "occasions": "tent.fill"],
            ["habits": sheep, "tab:quit": sheep])
        let sunny: [String: String] = [
            "report": "chart.bar.doc.horizontal.fill", "prayer": "sunrise.fill", "adhkar": "sun.max.fill", "tasbeeh": "sun.dust.fill",
            "qibla": "safari.fill", "quit": "leaf.circle.fill", "duas": "hands.sparkles.fill", "habits": "checkmark.seal.fill",
            "fasting": "calendar.circle.fill", "progress": "mountain.2.fill", "favorites": "star.circle.fill", "notes": "scroll.fill",
            "tab:quit": "leaf.circle.fill", "tab:adhkar": "sun.max.fill", "tab:home": "tent.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "sun.max.circle.fill"]
        r["dhul-hijjah"] = make(sunny)
        r["arafah"] = make(sunny.merging([
            "prayer": "sun.max.fill", "adhkar": "sun.horizon.fill", "duas": "sunrise.fill", "fasting": "sunset.fill",
            "progress": "sun.and.horizon.fill", "tab:home": "mountain.2.fill", "tab:duas": "sunrise.fill", "tab:adhkar": "sun.horizon.fill"]) { _, b in b })
        r["hijri-new-year"] = make([
            "report": "calendar.badge.plus", "prayer": "moon.haze.fill", "adhkar": "moon.stars.fill", "tasbeeh": "star.circle.fill",
            "quit": "sparkle", "duas": "hands.sparkles.fill", "habits": "checkmark.seal.fill", "fasting": "moon.fill",
            "progress": "chart.line.uptrend.xyaxis", "favorites": "star.circle.fill", "notes": "scroll.fill",
            "tab:quit": "sparkle", "tab:adhkar": "moon.stars.fill", "tab:home": "moon.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "calendar.circle.fill"])
        r["ashura"] = make([
            "report": "chart.bar.doc.horizontal.fill", "prayer": "clock.badge.checkmark.fill", "adhkar": "star.square.fill",
            "tasbeeh": "sparkle", "quit": "leaf.circle.fill", "duas": "hands.sparkles.fill", "habits": "checkmark.seal.fill",
            "fasting": "moon.fill", "progress": "star.leadinghalf.filled", "favorites": "star.circle.fill", "notes": "scroll.fill",
            "tab:quit": "leaf.circle.fill", "tab:adhkar": "star.square.fill", "tab:home": "star.circle.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "star.circle.fill"])
        r["white-days"] = make([
            "report": "circle.lefthalf.filled", "prayer": "moon.haze.fill", "adhkar": "moon.stars.fill", "tasbeeh": "circle.circle.fill",
            "quit": "moon.zzz.fill", "duas": "hands.sparkles.fill", "habits": "checkmark.seal.fill", "fasting": "moon.circle.fill",
            "progress": "circle.lefthalf.filled", "favorites": "star.circle.fill", "notes": "scroll.fill",
            "tab:quit": "moon.zzz.fill", "tab:adhkar": "moon.stars.fill", "tab:home": "moon.circle.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "moon.circle.fill"])
        let ye: [String: String] = [
            "report": "chart.bar.doc.horizontal.fill", "prayer": "sun.max.fill", "adhkar": "star.square.fill", "tasbeeh": "star.circle.fill",
            "qibla": "safari.fill", "quit": "shield.lefthalf.filled", "duas": "hands.sparkles.fill", "habits": "flag.fill",
            "fasting": "calendar.circle.fill", "progress": "star.fill", "notes": "scroll.fill",
            "tab:quit": "shield.lefthalf.filled", "tab:adhkar": "star.square.fill", "tab:home": "flag.fill", "tab:duas": "hands.sparkles.fill",
            "row:paintpalette.fill": "flag.circle.fill"]
        let yeFlag = DecorIcon.image(.asset("icon_flag_ye"), template: false)
        r["yemen-unity"] = make(ye, ["favorites": yeFlag])
        r["yemen-sep26"] = make(ye.merging(["tab:home": "flame.fill", "progress": "flame.fill", "tab:quit": "shield.fill", "quit": "shield.fill"]) { _, b in b },
                                ["favorites": yeFlag])
        r["saudi-national"] = make([
            "report": "chart.bar.doc.horizontal.fill", "prayer": "sun.max.fill", "adhkar": "star.square.fill", "tasbeeh": "sparkle",
            "qibla": "safari.fill", "quit": "shield.fill", "duas": "hands.sparkles.fill", "fasting": "calendar.circle.fill",
            "progress": "star.fill", "notes": "scroll.fill", "tab:quit": "shield.fill", "tab:adhkar": "star.square.fill",
            "tab:duas": "hands.sparkles.fill", "row:paintpalette.fill": "star.circle.fill"],
            ["habits": palm, "tab:home": palm, "favorites": .image(.asset("icon_emblem_sa"), template: false)])
        return r
    }()
}
