import SwiftUI
import UIKit

// MARK: - v4.9.6 b45 STAR RULE (السالمي): no ✦ sparkles, no 6/8-point stars, no rosettes, no stars beside a crescent — anywhere.
// Every SF Symbol that TileIcon / ThemedGlyph / ThemeTabIcon draws passes through StarSafe56.sf(_:).
// «دعائي» was hands.and.sparkles (✦ beside the hands): it is now the praying-hands glyph (Phosphor «hands-praying» fill, MIT),
// a white template PNG in Decor/icon_dua_hands@3x.png — the same glyph the Android app draws.
enum StarSafe56 {
    static let duaAsset = "icon_dua_hands"
    static func isDua(_ n: String) -> Bool { n.hasPrefix("hands.") && n.contains("sparkles") }
    /// v4.9.7 b46: «أسماء الله الحسنى» tile glyph (a dial with a needle) — white template PNG Decor/icon_asma_dial@3x.png, same as Android «asma-dial».
    static let asmaGlyph = "asma.dial"
    static func asmaImage() -> UIImage? { DecorImages.shared.image(.asset("icon_asma_dial")) }
    static func sf(_ n: String) -> String {
        switch n {
        case "sparkles", "sparkle", "wand.and.stars", "wand.and.stars.inverse": return "leaf.fill"
        case "moon.stars.fill", "moon.stars.circle.fill": return "moon.fill"
        case "moon.stars": return "moon"
        case "moon.stars.circle": return "moon.circle"
        case "rosette": return "medal.fill"
        default: return n
        }
    }
    static func duaImage() -> UIImage? { DecorImages.shared.image(.asset(duaAsset)) }
    /// ✨ inside a UI string (e.g. the gratitude reminder title) → 🤍
    static func text(_ s: String) -> String { s.replacingOccurrences(of: "✨", with: "🤍") }
}

/// An SF Symbol drawn star-safe: the dua hands picture for hands.and.sparkles, the mapped symbol otherwise.
struct SafeSymbol56: View {
    let name: String
    var size: CGFloat? = nil
    var weight: Font.Weight = .semibold
    var body: some View {
        let n = StarSafe56.sf(name)
        if n == StarSafe56.asmaGlyph {
            let h = (size ?? 17) + 4
            if let ui = StarSafe56.asmaImage() {
                Image(uiImage: ui).renderingMode(.template).resizable().interpolation(.high).scaledToFit().frame(width: h, height: h)
            } else {
                Image(systemName: "gauge.with.dots.needle.33percent").font(.system(size: size ?? 17, weight: weight))
            }
        } else if StarSafe56.isDua(n), let ui = StarSafe56.duaImage() {
            let h = (size ?? 17) + 4
            Image(uiImage: ui).renderingMode(.template).resizable().interpolation(.high).scaledToFit().frame(width: h, height: h)
        } else if let size {
            Image(systemName: n).font(.system(size: size, weight: weight))
        } else {
            Image(systemName: n)
        }
    }
}

// MARK: - v4.9.6 «شكل الأيقونات» (السالمي 7:57 PM): «صلبة» (default — solid colour + white glyph) / «شفافة» (translucent tint + coloured glyph).
// UserDefaults "ui.iconStyle" = "solid" | "tint". Same recipe as Android (IconStyle / IcoColors.tintBrush): tint opacity 0.16 light / 0.26 dark.
struct TileStyle56: ViewModifier {
    let color: Color
    let radius: CGFloat
    @AppStorage("ui.iconStyle") private var style = "solid"
    @Environment(\.colorScheme) private var scheme
    @ViewBuilder func body(content: Content) -> some View {
        if style == "tint" {
            let a: Double = scheme == .dark ? 0.26 : 0.16
            content.foregroundStyle(color).brightness(scheme == .dark ? 0.12 : 0)
                .background(LinearGradient(colors: [color.opacity(a * 0.8), color.opacity(a)], startPoint: .top, endPoint: .bottom),
                            in: RoundedRectangle(cornerRadius: radius, style: .continuous))
        } else {
            content.foregroundStyle(.white)
                .background(color.gradient, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
        }
    }
}
extension View {
    func tileStyle56(_ color: Color, radius: CGFloat) -> some View { modifier(TileStyle56(color: color, radius: radius)) }
}

/// Settings row: «شكل الأيقونات» segmented picker + a live preview of six tiles.
struct IconStyleSection56: View {
    @AppStorage("ui.iconStyle") private var style = "solid"
    var body: some View {
        Section(L("شكل الأيقونات")) {
            Picker(L("شكل الأيقونات"), selection: $style) {
                Text(L("صلبة")).tag("solid")
                Text(L("شفافة")).tag("tint")
            }
            .pickerStyle(.segmented)
            HStack {
                ForEach(["adhkar", "prayer", "duas", "tasbeeh", "favorites", "settings"], id: \.self) { id in
                    if let b = BuiltinTile.get(id) {
                        Spacer(minLength: 0)
                        SafeSymbol56(name: b.icon, size: 17).frame(width: 40, height: 40).tileStyle56(b.color, radius: 12)
                        Spacer(minLength: 0)
                    }
                }
            }
            .padding(.vertical, 4)
        }
    }
}
