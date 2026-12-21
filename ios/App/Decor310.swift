
import SwiftUI
import UIKit
import CryptoKit

// v3.10 decorations: image cache + views (the data model is in Decor310Model.swift)

// MARK: - image cache

final class DecorImages: ObservableObject {
    static let shared = DecorImages()
    @Published private(set) var version = 0
    private var mem: [String: UIImage] = [:]
    private var loading = Set<String>()
    private var failed = Set<String>()
    private lazy var dir: URL = {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? FileManager.default.temporaryDirectory
        return base.appendingPathComponent("decor", isDirectory: true)
    }()

    static func hex(_ d: Data) -> String { SHA256.hash(data: d).map { String(format: "%02x", $0) }.joined() }

    /// PNG or JPEG only, at most 4096 px on a side; drawn as @3x.
    static func decode(_ d: Data) -> UIImage? {
        let b = [UInt8](d.prefix(4))
        let png = b.count == 4 && b[0] == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
        let jpg = b.count >= 3 && b[0] == 0xFF && b[1] == 0xD8 && b[2] == 0xFF
        guard png || jpg, let i = UIImage(data: d, scale: 3) else { return nil }
        guard i.size.width * 3 <= 4096, i.size.height * 3 <= 4096, i.size.width > 0, i.size.height > 0 else { return nil }
        return i
    }

    func image(_ s: DecorSource) -> UIImage? {
        switch s {
        case .asset(let n):
            if let i = mem["a:" + n] { return i }
            // Decor ships as a folder reference; fall back to a flat bundle copy so the moon/decor photo never silently vanishes
            let p = Bundle.main.path(forResource: n + "@3x", ofType: "png", inDirectory: "Decor")
                ?? Bundle.main.path(forResource: n + "@3x", ofType: "png")
            guard let p, let d = FileManager.default.contents(atPath: p), let i = DecorImages.decode(d) else { return nil }
            mem["a:" + n] = i
            return i
        case .remote(let u, let sha):
            if let i = mem[sha] { return i }
            let f = dir.appendingPathComponent(sha)
            if let d = try? Data(contentsOf: f), DecorImages.hex(d) == sha, let i = DecorImages.decode(d) { mem[sha] = i; return i }
            fetch(u, sha)
            return nil
        }
    }

    private func fetch(_ u: URL, _ sha: String) {
        guard !loading.contains(sha), !failed.contains(sha) else { return }
        loading.insert(sha)
        var req = URLRequest(url: u, timeoutInterval: 25)
        req.cachePolicy = .reloadIgnoringLocalCacheData
        URLSession.shared.dataTask(with: req) { [weak self] data, resp, _ in
            let ok = (resp as? HTTPURLResponse)?.statusCode == 200
            DispatchQueue.main.async {
                guard let self else { return }
                self.loading.remove(sha)
                guard ok, let d = data, d.count <= 2_000_000, DecorImages.hex(d) == sha, let i = DecorImages.decode(d) else {
                    self.failed.insert(sha); return
                }
                try? FileManager.default.createDirectory(at: self.dir, withIntermediateDirectories: true)
                try? d.write(to: self.dir.appendingPathComponent(sha), options: .atomic)
                self.mem[sha] = i
                self.version += 1
            }
        }.resume()
    }
}

// MARK: - views

/// The decoration band at the top of Home (scrolls with the page, so it never sits on top of content).
struct DecorBand: View {
    @EnvironmentObject var theme: ThemeStore
    @ObservedObject private var imgs = DecorImages.shared
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        if let d = theme.decor, !d.overlay.isEmpty {
            GeometryReader { g in
                ZStack(alignment: .top) {
                    ForEach(Array(d.overlay.enumerated()), id: \.offset) { i, it in
                        piece(it, i, width: g.size.width, height: g.size.height)
                    }
                }
                .frame(width: g.size.width, height: g.size.height, alignment: .top)
            }
            .frame(height: d.height)
            .padding(.horizontal, -18)
            .padding(.bottom, -10)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
            .transition(.opacity)
        }
    }

    @ViewBuilder private func picture(_ it: DecorItem) -> some View {
        let _ = imgs.version
        if let ui = imgs.image(it.src) {
            Image(uiImage: ui).resizable().interpolation(.high).scaledToFit()
        } else {
            Color.clear
        }
    }

    @ViewBuilder private func piece(_ it: DecorItem, _ i: Int, width W: CGFloat, height H: CGFloat) -> some View {
        if it.isStrip {
            picture(it).frame(width: W).frame(maxHeight: H * 0.75, alignment: .top)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        } else {
            let w = CGFloat(it.width ?? 40)
            let fx: Double = it.x ?? (it.position.hasSuffix("leading") ? 0.08 : (it.position.hasSuffix("trailing") ? 0.92 : 0.5))
            let lead = max(0, min(W - w, W * CGFloat(fx) - w / 2))
            swaying(picture(it).frame(width: w).frame(maxHeight: H, alignment: it.atBottom ? .bottom : .top), on: it.sway, phase: Double(i))
                .padding(.leading, lead)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: it.atBottom ? .bottomLeading : .topLeading)
        }
    }

    @ViewBuilder private func swaying<V: View>(_ v: V, on: Bool, phase: Double) -> some View {
        if on && !reduceMotion {
            TimelineView(.animation(minimumInterval: 1.0 / 24.0)) { ctx in
                let t = ctx.date.timeIntervalSinceReferenceDate
                v.rotationEffect(.degrees(sin(t * 1.5 + phase * 1.3) * 4.0), anchor: .top)
            }
        } else {
            v
        }
    }
}

/// The faint tiled pattern behind every screen (part of ThemedBackground).
struct DecorPattern: View {
    @EnvironmentObject var theme: ThemeStore
    @ObservedObject private var imgs = DecorImages.shared
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let _ = imgs.version
        if let b = theme.decor?.background, let ui = imgs.image(b.src) {
            Color.clear
                .overlay(
                    Image(uiImage: ui).renderingMode(b.tint ? .template : .original)
                        .resizable(resizingMode: .tile)
                        .foregroundStyle(scheme == .dark ? Color.white : Color.black)
                )
                .opacity(b.opacity)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }
}

/// A Home tile's icon: the theme's override when there is one (and it can be drawn), else the tile's own SF Symbol.
struct TileIcon: View {
    let tileId: String
    let fallback: String
    var size: CGFloat = 16
    @EnvironmentObject var theme: ThemeStore
    @ObservedObject private var imgs = DecorImages.shared

    var body: some View {
        let _ = imgs.version
        switch theme.decor?.icons[tileId] {
        case .some(.sf(let n)) where UIImage(systemName: n) != nil:
            SafeSymbol56(name: n, size: size)
        case .some(.image(let s, let tpl)):
            if let ui = imgs.image(s) {
                Image(uiImage: ui).renderingMode(tpl ? .template : .original).resizable().interpolation(.high).scaledToFit()
                    .frame(width: size + 6, height: size + 6)
            } else {
                SafeSymbol56(name: fallback, size: size)
            }
        default:
            SafeSymbol56(name: fallback, size: size)
        }
    }
}

// MARK: - v3.10 b20: themed tab bar glyphs
enum ThemeTabIcon {
    /// A themed glyph for a tab item: SF Symbols stay symbols (the bar sizes them); pictures are scaled to the bar's ≈24 pt.
    static func image(_ icon: DecorIcon?, _ fallback: String) -> Image {
        switch icon {
        case .some(.sf(let n)) where UIImage(systemName: n) != nil:
            return safe(n)
        case .some(.image(let s, _)):
            if let ui = DecorImages.shared.image(s) { return Image(uiImage: scaled(ui, height: 24).withRenderingMode(.alwaysTemplate)) }
            return safe(fallback)
        default:
            return safe(fallback)
        }
    }
    /// v4.9.6: star rule — sparkles never reach the tab bar; «دعائي» is the praying-hands picture.
    static func safe(_ n0: String) -> Image {
        let n = StarSafe56.sf(n0)
        if StarSafe56.isDua(n), let ui = StarSafe56.duaImage() { return Image(uiImage: scaled(ui, height: 24).withRenderingMode(.alwaysTemplate)) }
        return Image(systemName: n)
    }
    static func scaled(_ ui: UIImage, height h: CGFloat) -> UIImage {
        let w = ui.size.width * h / max(ui.size.height, 1)
        let f = UIGraphicsImageRendererFormat(); f.scale = 3; f.opaque = false
        return UIGraphicsImageRenderer(size: CGSize(width: ceil(w), height: h), format: f).image { _ in
            ui.draw(in: CGRect(x: 0, y: 0, width: w, height: h))
        }
    }
    /// White glyph for the «الرئيسية» accent circle.
    static func whiteGlyph(_ icon: DecorIcon?) -> UIImage? {
        let cfg = UIImage.SymbolConfiguration(pointSize: 17, weight: .semibold)
        switch icon {
        case .some(.sf(let n0)):
            let n = StarSafe56.sf(n0)
            if StarSafe56.isDua(n), let ui = StarSafe56.duaImage() { return scaled(ui, height: 18).withRenderingMode(.alwaysTemplate).withTintColor(.white, renderingMode: .alwaysOriginal) }
            if let u = UIImage(systemName: n, withConfiguration: cfg) { return u.withTintColor(.white, renderingMode: .alwaysOriginal) }
        case .some(.image(let s, _)):
            if let ui = DecorImages.shared.image(s) {
                return scaled(ui, height: 18).withRenderingMode(.alwaysTemplate).withTintColor(.white, renderingMode: .alwaysOriginal)
            }
        default: break
        }
        return UIImage(systemName: "house.fill", withConfiguration: cfg)?.withTintColor(.white, renderingMode: .alwaysOriginal)
    }
    static func key(_ icon: DecorIcon?) -> String {
        switch icon {
        case .some(.sf(let n)): return "sf:" + n
        case .some(.image(let s, _)):
            switch s { case .asset(let n): return "a:" + n
            case .remote(_, let sha): return "r:" + sha }
        default: return "house"
        }
    }
}


// MARK: - v3.10 b21: themed icons INSIDE screens (rows, section headers, empty states, big cards)
// Resolution for a symbol S: decor.icons["in:S"] (built-in in-screen set below, or a dashboard theme's decor.icons),
// else the Home tile with the same meaning (InScreenIcons.toTile), else S itself. A key given by `tile:` uses that tile's icon.
enum InScreenIcons {
    static let toTile: [String: String] = [
        "leaf.fill": "quit", "shield.lefthalf.filled": "quit", "note.text": "notes", "flag.checkered": "challenge",
        "calendar.badge.clock": "occasions", "hands.and.sparkles.fill": "duas", "hands.sparkles.fill": "duas",
        "circle.hexagongrid.fill": "tasbeeh", "location.north.fill": "qibla", "checklist": "habits", "chart.bar.fill": "report",
        "building.columns.fill": "prayer", "book.closed.fill": "mushaf", "heart.text.square.fill": "favorites",
        "calendar": "fasting", "location.north.line.fill": "qibla", "gauge.with.dots.needle.67percent": "progress",
        "gearshape.fill": "settings",
    ]
    private static func sfs(_ m: [String: String]) -> [String: DecorIcon] {
        var r: [String: DecorIcon] = [:]; for (k, v) in m { r["in:" + k] = .sf(v) }; return r
    }
    private static func img(_ n: String, _ tpl: Bool = true) -> DecorIcon { .image(.asset(n), template: tpl) }
    /// Built-in in-screen icons per occasion set (merged into the theme's icons; a dashboard theme can override any "in:" key).
    static let sets: [String: [String: DecorIcon]] = {
        var r: [String: [String: DecorIcon]] = [:]
        var ram = sfs(["checkmark.seal.fill": "moon.stars.circle.fill", "rosette": "star.circle.fill", "sunrise.fill": "sun.horizon.fill",
                       "moon.stars.fill": "moon.haze.fill", "bed.double.fill": "moon.zzz.fill", "moon.circle": "moon.stars.circle.fill",
                       "wand.and.stars": "sparkles", "sun.max.fill": "moon.stars.fill", "medal.fill": "star.circle.fill", "bell.fill": "moon.stars.fill"])
        ram["in:sparkles"] = img("icon_lantern")
        r["ramadan"] = ram
        r["eid-fitr"] = sfs(["sparkles": "party.popper.fill", "checkmark.seal.fill": "gift.fill", "rosette": "trophy.fill",
                             "sunrise.fill": "sun.max.fill", "bed.double.fill": "moon.zzz.fill", "moon.circle": "balloon.fill",
                             "wand.and.stars": "balloon.2.fill", "sun.max.fill": "gift.fill", "medal.fill": "trophy.fill", "bell.fill": "bell.badge.fill"])
        var adha = sfs(["checkmark.seal.fill": "gift.fill", "rosette": "trophy.fill", "sunrise.fill": "sun.max.fill",
                        "moon.stars.fill": "moon.haze.fill", "bed.double.fill": "tent.fill", "moon.circle": "tent.fill",
                        "wand.and.stars": "sparkles", "sun.max.fill": "tent.fill", "medal.fill": "trophy.fill"])
        adha["in:sparkles"] = img("icon_sheep")
        r["eid-adha"] = adha
        let sunny = sfs(["sparkles": "sun.dust.fill", "checkmark.seal.fill": "sun.max.circle.fill", "rosette": "mountain.2.fill",
                         "sunrise.fill": "sun.horizon.fill", "moon.stars.fill": "sunset.fill", "bed.double.fill": "moon.zzz.fill",
                         "moon.circle": "sun.haze.fill", "wand.and.stars": "sun.dust.fill", "sun.max.fill": "sun.horizon.fill", "medal.fill": "mountain.2.fill"])
        r["dhul-hijjah"] = sunny
        r["arafah"] = sunny.merging(sfs(["sun.max.fill": "mountain.2.fill", "rosette": "sun.max.circle.fill"])) { _, b in b }
        r["hijri-new-year"] = sfs(["sparkles": "sparkle", "checkmark.seal.fill": "calendar.badge.checkmark", "rosette": "star.circle.fill",
                                   "sunrise.fill": "sun.horizon.fill", "moon.stars.fill": "moon.fill", "bed.double.fill": "moon.zzz.fill",
                                   "moon.circle": "moon.fill", "wand.and.stars": "sparkle", "sun.max.fill": "calendar.circle.fill", "medal.fill": "star.circle.fill"])
        r["ashura"] = sfs(["sparkles": "sparkle", "checkmark.seal.fill": "star.circle.fill", "rosette": "star.square.fill",
                           "sunrise.fill": "sun.horizon.fill", "moon.stars.fill": "moon.fill", "bed.double.fill": "moon.zzz.fill",
                           "moon.circle": "moon.fill", "wand.and.stars": "sparkle", "sun.max.fill": "star.circle.fill", "medal.fill": "star.square.fill"])
        r["white-days"] = sfs(["sparkles": "moon.stars.fill", "checkmark.seal.fill": "moon.circle.fill", "rosette": "circle.circle.fill",
                               "sunrise.fill": "sun.horizon.fill", "moon.stars.fill": "moon.circle.fill", "bed.double.fill": "moon.zzz.fill",
                               "moon.circle": "moon.circle.fill", "wand.and.stars": "moon.stars.fill", "sun.max.fill": "moon.circle.fill", "medal.fill": "moon.circle.fill"])
        var ye = sfs(["sparkles": "star.fill", "checkmark.seal.fill": "checkmark.shield.fill", "sunrise.fill": "sun.max.fill",
                      "bed.double.fill": "moon.zzz.fill", "moon.circle": "star.circle.fill", "wand.and.stars": "star.fill",
                      "sun.max.fill": "flag.fill", "medal.fill": "star.circle.fill"])
        ye["in:rosette"] = img("icon_flag_ye", false)
        r["yemen-unity"] = ye
        r["yemen-sep26"] = ye.merging(sfs(["sparkles": "flame.fill", "sun.max.fill": "flame.fill"])) { _, b in b }
        var sa = sfs(["checkmark.seal.fill": "checkmark.shield.fill", "sunrise.fill": "sun.max.fill", "bed.double.fill": "moon.zzz.fill",
                      "moon.circle": "star.circle.fill", "wand.and.stars": "sparkle", "sun.max.fill": "star.fill", "medal.fill": "star.circle.fill"])
        sa["in:sparkles"] = img("icon_palm")
        sa["in:rosette"] = img("icon_emblem_sa", false)
        r["saudi-national"] = sa
        return r
    }()
}

/// A themed glyph for a symbol used inside a screen. Reads the shared ThemeStore (works in sheets too).
struct ThemedGlyph: View {
    let symbol: String
    var tile: String? = nil
    var size: CGFloat? = nil
    var weight: Font.Weight = .semibold
    @ObservedObject private var theme = ThemeStore.shared
    @ObservedObject private var imgs = DecorImages.shared

    static func icon(_ decor: ThemeDecor?, symbol: String, tile: String?) -> DecorIcon? {
        guard let icons = decor?.icons, !icons.isEmpty else { return nil }
        if let t = tile, let i = icons[t] { return i }
        if let i = icons["in:" + symbol] { return i }
        if let t = InScreenIcons.toTile[symbol], let i = icons[t] { return i }
        return nil
    }

    var body: some View {
        let _ = imgs.version
        switch ThemedGlyph.icon(theme.decor, symbol: symbol, tile: tile) {
        case .some(.sf(let n)) where UIImage(systemName: n) != nil:
            SafeSymbol56(name: n, size: size, weight: weight)
        case .some(.image(let s, let tpl)):
            if let ui = imgs.image(s) {
                let h = (size ?? 17) + 5
                Image(uiImage: ui).renderingMode(tpl ? .template : .original).resizable().interpolation(.high).scaledToFit()
                    .frame(width: h, height: h)
            } else { SafeSymbol56(name: symbol, size: size, weight: weight) }
        default:
            SafeSymbol56(name: symbol, size: size, weight: weight)
        }
    }
    @ViewBuilder private func sized(_ i: Image) -> some View {
        if let size { i.font(.system(size: size, weight: weight)) } else { i }
    }
}

/// Label whose icon follows the occasion theme.
struct ThemedLabel: View {
    let title: String
    let symbol: String
    var tile: String? = nil
    init(_ title: String, symbol: String, tile: String? = nil) { self.title = title; self.symbol = symbol; self.tile = tile }
    var body: some View {
        Label { Text(verbatim: title) } icon: { ThemedGlyph(symbol: symbol, tile: tile) }
    }
}

/// Section header with a themed icon (List sections inside screens).
struct ThemedHeader: View {
    let title: String
    let symbol: String
    var tile: String? = nil
    init(_ title: String, symbol: String, tile: String? = nil) { self.title = title; self.symbol = symbol; self.tile = tile }
    var body: some View {
        HStack(spacing: 6) {
            ThemedGlyph(symbol: symbol, tile: tile, size: 12, weight: .bold)
            Text(verbatim: title)
        }
    }
}
