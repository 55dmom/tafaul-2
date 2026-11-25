
import SwiftUI

extension Category {
    var colors: [Color] {
        switch self {
        case .amal:       return [Color(red: 0.98, green: 0.62, blue: 0.29), Color(red: 0.91, green: 0.33, blue: 0.45)]
        case .hikma:      return [Color(red: 0.10, green: 0.62, blue: 0.66), Color(red: 0.13, green: 0.36, blue: 0.70)]
        case .sabr:       return [Color(red: 0.49, green: 0.33, blue: 0.86), Color(red: 0.26, green: 0.20, blue: 0.62)]
        case .akhlaq:     return [Color(red: 0.75, green: 0.45, blue: 0.20), Color(red: 0.45, green: 0.22, blue: 0.12)]
        case .adhkar:     return [Color(red: 0.05, green: 0.42, blue: 0.33), Color(red: 0.03, green: 0.23, blue: 0.24)]
        }
    }
    var lightColors: [Color] {
        switch self {
        case .amal:       return [Color(red: 1.00, green: 0.90, blue: 0.78), Color(red: 0.99, green: 0.80, blue: 0.82)]
        case .hikma:      return [Color(red: 0.80, green: 0.94, blue: 0.93), Color(red: 0.78, green: 0.86, blue: 0.98)]
        case .sabr:       return [Color(red: 0.89, green: 0.85, blue: 1.00), Color(red: 0.82, green: 0.80, blue: 0.97)]
        case .akhlaq:     return [Color(red: 1.00, green: 0.92, blue: 0.82), Color(red: 0.96, green: 0.84, blue: 0.72)]
        case .adhkar:     return [Color(red: 0.84, green: 0.95, blue: 0.89), Color(red: 0.76, green: 0.89, blue: 0.86)]
        }
    }
    var gradient: LinearGradient {
        LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

/// Background palettes for the app (and the widgets when an App Group is shared).
enum Palette: String, CaseIterable, Identifiable {
    case byCategory, steel, blossom, emerald, midnight, desert, rose, ocean, violet, graphite, yemen, saudi
    var id: String { rawValue }

    var title: String {
        switch self {
        case .byCategory: return L("حسب العبارة")
        case .steel: return L("رجالي · كحلي فولاذي")
        case .blossom: return L("نسائي · وردي لافندر")
        case .emerald: return L("زمرّدي")
        case .midnight: return L("ليل")
        case .desert: return L("رملي ذهبي")
        case .rose: return L("وردي")
        case .ocean: return L("بحري")
        case .violet: return L("بنفسجي")
        case .graphite: return L("رمادي فاخر")
        case .yemen: return L("ألوان علم اليمن")
        case .saudi: return L("الأخضر السعودي")
        }
    }

    private static func c(_ r: Double, _ g: Double, _ b: Double) -> Color { Color(red: r, green: g, blue: b) }

    /// Three stops: top, middle, bottom.
    func colors(dark: Bool, category: Category = .adhkar) -> [Color] {
        let c = Palette.c
        switch (self, dark) {
        case (.byCategory, true): return category.colors + [category.colors[1].opacity(0.9)]
        case (.byCategory, false): return category.lightColors + [category.lightColors[1]]
        case (.steel, true): return [c(0.17, 0.24, 0.34), c(0.09, 0.13, 0.20), c(0.03, 0.05, 0.08)]
        case (.steel, false): return [c(0.84, 0.88, 0.93), c(0.72, 0.78, 0.86), c(0.91, 0.93, 0.96)]
        case (.blossom, true): return [c(0.62, 0.36, 0.58), c(0.38, 0.22, 0.42), c(0.17, 0.09, 0.20)]
        case (.blossom, false): return [c(1.00, 0.88, 0.93), c(0.93, 0.85, 0.99), c(1.00, 0.95, 0.97)]
        case (.emerald, true): return [c(0.04, 0.36, 0.30), c(0.02, 0.20, 0.20), c(0.01, 0.10, 0.12)]
        case (.emerald, false): return [c(0.86, 0.96, 0.91), c(0.74, 0.90, 0.84), c(0.93, 0.97, 0.94)]
        case (.midnight, true): return [c(0.10, 0.14, 0.30), c(0.05, 0.07, 0.17), c(0.01, 0.02, 0.06)]
        case (.midnight, false): return [c(0.88, 0.91, 0.99), c(0.80, 0.85, 0.97), c(0.94, 0.95, 0.99)]
        case (.desert, true): return [c(0.55, 0.38, 0.16), c(0.30, 0.18, 0.08), c(0.12, 0.07, 0.04)]
        case (.desert, false): return [c(1.00, 0.95, 0.84), c(0.98, 0.87, 0.68), c(1.00, 0.97, 0.91)]
        case (.rose, true): return [c(0.62, 0.20, 0.36), c(0.34, 0.09, 0.22), c(0.14, 0.03, 0.10)]
        case (.rose, false): return [c(1.00, 0.89, 0.92), c(0.98, 0.79, 0.86), c(1.00, 0.95, 0.96)]
        case (.ocean, true): return [c(0.04, 0.42, 0.62), c(0.03, 0.22, 0.40), c(0.01, 0.08, 0.18)]
        case (.ocean, false): return [c(0.83, 0.94, 1.00), c(0.72, 0.87, 0.97), c(0.92, 0.97, 1.00)]
        case (.violet, true): return [c(0.40, 0.24, 0.72), c(0.21, 0.12, 0.44), c(0.08, 0.04, 0.20)]
        case (.violet, false): return [c(0.92, 0.88, 1.00), c(0.84, 0.79, 0.98), c(0.96, 0.94, 1.00)]
        case (.graphite, true): return [c(0.24, 0.25, 0.28), c(0.12, 0.12, 0.14), c(0.03, 0.03, 0.04)]
        case (.graphite, false): return [c(0.95, 0.95, 0.96), c(0.86, 0.87, 0.89), c(0.97, 0.97, 0.98)]
        // v3.10: Yemeni flag colours (red · white · black), for the yemen-unity / yemen-sep26 occasion themes
        case (.yemen, true): return [c(0.62, 0.07, 0.12), c(0.22, 0.04, 0.06), c(0.02, 0.02, 0.02)]
        case (.yemen, false): return [c(1.00, 0.84, 0.85), c(0.99, 0.97, 0.97), c(0.86, 0.86, 0.87)]
        // v3.10 b18: Saudi green (#006C35) and white, for the saudi-national occasion theme
        case (.saudi, true): return [c(0.00, 0.42, 0.21), c(0.00, 0.24, 0.12), c(0.00, 0.08, 0.05)]
        case (.saudi, false): return [c(0.84, 0.94, 0.88), c(0.98, 0.99, 0.98), c(0.80, 0.90, 0.84)]
        }
    }

    func gradient(dark: Bool, category: Category = .adhkar) -> LinearGradient {
        LinearGradient(colors: colors(dark: dark, category: category), startPoint: .topLeading, endPoint: .bottomTrailing)
    }

    /// v3.7: accent from a content pack's theme (app only; nil = the palette's own accent).
    static var accentOverride: SafeColor? = nil

    /// Accent used for rings, highlights and prominent buttons.
    func accent(dark: Bool) -> Color {
        if let o = Palette.accentOverride { return o.color(dark: dark) }
        switch self {
        case .byCategory, .desert: return dark ? Color(red: 0.98, green: 0.80, blue: 0.40) : Color(red: 0.72, green: 0.48, blue: 0.08)
        case .steel: return dark ? Color(red: 0.62, green: 0.76, blue: 0.92) : Color(red: 0.16, green: 0.29, blue: 0.47)
        case .blossom: return dark ? Color(red: 1.00, green: 0.72, blue: 0.86) : Color(red: 0.71, green: 0.29, blue: 0.56)
        case .emerald: return dark ? Color(red: 0.45, green: 0.92, blue: 0.70) : Color(red: 0.03, green: 0.50, blue: 0.36)
        case .midnight: return dark ? Color(red: 0.62, green: 0.74, blue: 1.00) : Color(red: 0.18, green: 0.30, blue: 0.75)
        case .rose: return dark ? Color(red: 1.00, green: 0.66, blue: 0.78) : Color(red: 0.76, green: 0.18, blue: 0.40)
        case .ocean: return dark ? Color(red: 0.45, green: 0.86, blue: 1.00) : Color(red: 0.02, green: 0.42, blue: 0.66)
        case .violet: return dark ? Color(red: 0.80, green: 0.68, blue: 1.00) : Color(red: 0.42, green: 0.24, blue: 0.80)
        case .graphite: return dark ? Color(red: 0.98, green: 0.80, blue: 0.40) : Color(red: 0.20, green: 0.22, blue: 0.26)
        case .yemen: return dark ? Color(red: 1.00, green: 0.48, blue: 0.48) : Color(red: 0.75, green: 0.07, blue: 0.15)
        case .saudi: return dark ? Color(red: 0.42, green: 0.88, blue: 0.60) : Color(red: 0.00, green: 0.42, blue: 0.21)
        }
    }

    static func fg(dark: Bool) -> Color { dark ? .white : Color(red: 0.07, green: 0.09, blue: 0.12) }
}

enum Appearance: String, CaseIterable, Identifiable {
    case auto, light, dark
    var id: String { rawValue }
    var title: String {
        switch self {
        case .auto: return L("تلقائي")
        case .light: return L("فاتح")
        case .dark: return L("داكن")
        }
    }
    var scheme: ColorScheme? {
        switch self {
        case .auto: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

/// v3.7: the safe colour palette that server-driven tiles, cards and theme accents may name (data only).
enum SafeColor: String, CaseIterable {
    case gold, teal, emerald, green, mint, ocean, sky, blue, indigo, violet, purple, pink, rose, coral, orange, brown, sand, gray

    private static func c(_ r: Double, _ g: Double, _ b: Double) -> Color { Color(red: r, green: g, blue: b) }

    /// Solid colour for tile icons and card accents.
    var base: Color {
        let c = SafeColor.c
        switch self {
        case .gold: return c(0.85, 0.62, 0.15)
        case .teal: return c(0.05, 0.58, 0.60)
        case .emerald: return c(0.05, 0.50, 0.36)
        case .green: return c(0.20, 0.65, 0.30)
        case .mint: return c(0.22, 0.75, 0.62)
        case .ocean: return c(0.02, 0.42, 0.66)
        case .sky: return c(0.25, 0.62, 0.92)
        case .blue: return c(0.15, 0.40, 0.85)
        case .indigo: return c(0.30, 0.28, 0.78)
        case .violet: return c(0.48, 0.30, 0.85)
        case .purple: return c(0.58, 0.25, 0.72)
        case .pink: return c(0.92, 0.38, 0.62)
        case .rose: return c(0.80, 0.22, 0.42)
        case .coral: return c(0.96, 0.45, 0.38)
        case .orange: return c(0.95, 0.55, 0.15)
        case .brown: return c(0.55, 0.38, 0.22)
        case .sand: return c(0.78, 0.66, 0.45)
        case .gray: return c(0.45, 0.48, 0.52)
        }
    }
    /// Accent shade: lighter on dark backgrounds, deeper on light ones.
    func color(dark: Bool) -> Color {
        let c = SafeColor.c
        switch self {
        case .gold: return dark ? c(0.98, 0.80, 0.40) : c(0.72, 0.48, 0.08)
        case .teal: return dark ? c(0.40, 0.88, 0.88) : c(0.02, 0.45, 0.47)
        case .emerald: return dark ? c(0.45, 0.92, 0.70) : c(0.03, 0.50, 0.36)
        case .green: return dark ? c(0.55, 0.90, 0.55) : c(0.12, 0.50, 0.20)
        case .mint: return dark ? c(0.55, 0.95, 0.82) : c(0.08, 0.52, 0.42)
        case .ocean: return dark ? c(0.45, 0.86, 1.00) : c(0.02, 0.42, 0.66)
        case .sky: return dark ? c(0.60, 0.82, 1.00) : c(0.10, 0.45, 0.78)
        case .blue: return dark ? c(0.55, 0.70, 1.00) : c(0.12, 0.32, 0.75)
        case .indigo: return dark ? c(0.62, 0.66, 1.00) : c(0.22, 0.22, 0.68)
        case .violet: return dark ? c(0.80, 0.68, 1.00) : c(0.42, 0.24, 0.80)
        case .purple: return dark ? c(0.85, 0.62, 0.95) : c(0.48, 0.18, 0.62)
        case .pink: return dark ? c(1.00, 0.70, 0.85) : c(0.75, 0.22, 0.50)
        case .rose: return dark ? c(1.00, 0.66, 0.78) : c(0.76, 0.18, 0.40)
        case .coral: return dark ? c(1.00, 0.68, 0.60) : c(0.80, 0.30, 0.25)
        case .orange: return dark ? c(1.00, 0.72, 0.40) : c(0.78, 0.40, 0.05)
        case .brown: return dark ? c(0.90, 0.72, 0.52) : c(0.45, 0.28, 0.14)
        case .sand: return dark ? c(0.95, 0.85, 0.65) : c(0.55, 0.44, 0.25)
        case .gray: return dark ? c(0.82, 0.84, 0.88) : c(0.30, 0.32, 0.36)
        }
    }
}
