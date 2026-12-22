
import SwiftUI
import UIKit
import WidgetKit

/// Tiny observable box: view-local state without @State (a macro in the iOS 27 SDK that needs Xcode's plugin).
final class Box<T>: ObservableObject {
    @Published var v: T
    init(_ v: T) { self.v = v }
}

final class ThemeStore: ObservableObject {
    static let shared = ThemeStore()
    private let d = UserDefaults.standard
    /// v3.9: the palette on screen. The user's own choice is SharedSettings.palette ("palette", synced, read by the widget);
    /// a dashboard theme (forced / picked from the optional list) changes only what is on screen.
    @Published private(set) var palette: Palette = SharedSettings.palette
    @Published var appearance: Appearance = Appearance(rawValue: UserDefaults.standard.string(forKey: "appearance") ?? "") ?? .light {
        didSet { UserDefaults.standard.set(appearance.rawValue, forKey: "appearance") }
    }
    /// The optional theme the user picked in «الثيم والألوان» ("theme.choice", synced), nil = their own palette.
    @Published private(set) var choice: String?
    @Published private(set) var state = ThemeState()

    /// v3.10: «زينة المناسبات» switch (on by default; stored as the plist Bool "decor.off")
    @Published var decorOn: Bool = !UserDefaults.standard.bool(forKey: "decor.off") {
        didSet { UserDefaults.standard.set(!decorOn, forKey: "decor.off") }
    }
    /// v3.10: the decorations of the theme in effect (nil = none, or switched off by the user)
    var decor: ThemeDecor? {
        guard decorOn, let d = active?.decor, !d.isEmpty else { return nil }
        return d
    }

    var userPalette: Palette { SharedSettings.palette }
    var forced: ThemeOption? { state.forced }
    /// The theme in effect (forced, picked, or the legacy soft Ramadan theme), nil = the user's own palette.
    var active: ThemeOption? {
        if let f = state.forced { return f }
        if let c = choice, let o = state.options.first(where: { $0.id == c }) { return o }
        if let s = state.soft, !d.bool(forKey: "palette.manual"), choice == nil { return s }
        return nil
    }

    init() {
        // 3.7/3.8 stored a server theme's palette as the user's palette and kept theirs in "palette.saved": give it back
        if d.string(forKey: "palette.serverApplied") != nil {
            if let raw = d.string(forKey: "palette.saved"), let p = Palette(rawValue: raw) { SharedSettings.palette = p }
            d.removeObject(forKey: "palette.serverApplied")
            d.removeObject(forKey: "palette.saved")
        }
        d.removeObject(forKey: "palette.declinedTheme")
        palette = SharedSettings.palette
        choice = d.string(forKey: "theme.choice")
    }

    private func reloadWidgets() { WidgetReload.all() }
    /// v3.8: after a settings restore from the account.
    func reloadSynced() {
        let a = Appearance(rawValue: d.string(forKey: "appearance") ?? "") ?? .light
        if a != appearance { appearance = a }
        choice = d.string(forKey: "theme.choice")
        recompute()
    }

    /// The user picked one of the app's own palettes (theme screen).
    func pick(_ p: Palette) {
        d.set(true, forKey: "palette.manual")
        setChoice(nil)
        SharedSettings.palette = p
        reloadWidgets()
        recompute()
    }
    /// The user picked an optional dashboard theme in «الثيم والألوان».
    func pickTheme(_ id: String) {
        d.set(true, forKey: "palette.manual")
        setChoice(id)
        recompute()
    }
    /// v3.9 b15 «تلقائي»: the palette the app gives this user by itself (the profile suggestion, else «حسب العبارة»).
    var autoPalette: Palette {
        switch d.string(forKey: "pf.gender") {
        case "female": return .blossom
        case "male": return .steel
        default: return .steel   // navy identity default for a fresh install
        }
    }
    /// «تلقائي» is in effect: nothing picked by hand (an old manual pick with no flag still counts as a pick).
    var isAuto: Bool { choice == nil && !d.bool(forKey: "palette.manual") && (userPalette == autoPalette || userPalette == .byCategory) }
    /// The user picked «تلقائي»: back to the original theme, and dashboard/occasion themes may apply again.
    func pickAuto() {
        d.set(false, forKey: "palette.manual")
        setChoice(nil)
        SharedSettings.palette = autoPalette
        reloadWidgets()
        recompute()
    }
    /// Profile setup suggests a palette (not counted as a pick by hand).
    func setUserPalette(_ p: Palette) {
        SharedSettings.palette = p
        reloadWidgets()
        recompute()
    }
    private func setChoice(_ id: String?) {
        choice = id
        if let id { d.set(id, forKey: "theme.choice") } else { d.removeObject(forKey: "theme.choice") }
    }

    /// v3.9: dashboard themes (built-in occasion themes + pack themes), resolved by ThemeResolver.
    func apply(_ s: ThemeState) {
        if s != state { state = s }
        recompute()
    }
    /// 3.7 entry point, kept for callers that only know one server theme.
    func applyServer(_ t: ServerTheme?) {
        var s = ThemeState()
        if let t {
            let o = ThemeOption(id: t.id, name: LText(t.palette?.title ?? t.id)!, palette: t.palette, accent: t.accent, builtin: false, decor: t.decor ?? DecorSets.builtin[t.id])
            if t.force { s.forced = o } else { s.options = [o] }
        }
        apply(s)
    }

    private func recompute() {
        let a = active
        Palette.accentOverride = a?.accent
        let p = a?.palette ?? userPalette
        if p != palette { palette = p }
        objectWillChange.send()
    }
}

enum WidgetReload {
    static func all() { WidgetCenter.shared.reloadAllTimelines() }
}

// MARK: - Background

struct ThemedBackground: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    var category: Category = .adhkar

    var body: some View {
        let dark = scheme == .dark
        ZStack {
            theme.palette.gradient(dark: dark, category: category)
            // soft light blobs give the glass something to refract
            Circle().fill(theme.palette.accent(dark: dark).opacity(dark ? 0.22 : 0.30))
                .frame(width: 320).blur(radius: 70).offset(x: 140, y: -260)
            Circle().fill(Color.white.opacity(dark ? 0.10 : 0.45))
                .frame(width: 260).blur(radius: 60).offset(x: -150, y: 240)
            DecorPattern()          // v3.10: the theme's faint pattern
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.6), value: category)
    }
}

// MARK: - Liquid Glass (whole app) with a material fallback for iOS 16–25
// (ViewModifiers, so each call site carries one small type instead of both branches)

/// «تأثير الزجاج الشفاف»: Liquid Glass across the whole app (Marco 2026-12-22), ON unless the user
/// explicitly switched it off in «الثيم والألوان» ("glass.mode" == "off"). The old dashboard default
/// ("glass.default") no longer decides. Off = solid theme-coloured cards, same radius and shadow.
enum GlassPref {
    static func on(mode: String, def: Bool) -> Bool { mode != "off" }
    /// solid card colour for the palette on screen
    static func fill(dark: Bool) -> Color {
        let c = ThemeStore.shared.palette.colors(dark: dark)
        return dark ? c[1] : c[2]
    }
    static func lift(dark: Bool) -> Color { Color.white.opacity(dark ? 0.09 : 0.72) }
}

private struct SolidBack<S: InsettableShape>: View {
    let shape: S; let tint: Color?; let dark: Bool
    var body: some View {
        ZStack {
            shape.fill(GlassPref.fill(dark: dark))
            shape.fill(GlassPref.lift(dark: dark))
            shape.fill((tint ?? .clear).opacity(dark ? 0.28 : 0.18))
            shape.strokeBorder(dark ? Color.white.opacity(0.12) : Color.black.opacity(0.06), lineWidth: 0.8)
        }
    }
}

/// Specular liquid rim: bright top edge fading down the sides, like light bending over real glass.
/// Drawn over every glass surface (cards, capsules, circles, buttons) in the whole app.
private struct LiquidRim<S: InsettableShape>: View {
    let shape: S; let dark: Bool
    var body: some View {
        ZStack {
            shape.strokeBorder(
                LinearGradient(colors: [Color.white.opacity(dark ? 0.55 : 0.80),
                                        Color.white.opacity(0.12),
                                        Color.white.opacity(dark ? 0.28 : 0.40)],
                               startPoint: .topLeading, endPoint: .bottomTrailing),
                lineWidth: 0.9)
            shape.inset(by: 1.2).strokeBorder(Color.white.opacity(dark ? 0.05 : 0.16), lineWidth: 0.6)
        }
        .allowsHitTesting(false)
    }
}

struct GlassCardMod: ViewModifier {
    let radius: CGFloat; let tint: Color?; let interactive: Bool
    @AppStorage("glass.mode") private var mode = ""
    @AppStorage("glass.default") private var def = false
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        if !GlassPref.on(mode: mode, def: def) {
            content.background(SolidBack(shape: RoundedRectangle(cornerRadius: radius, style: .continuous), tint: tint, dark: scheme == .dark))
                .shadow(color: .black.opacity(0.14), radius: 10, y: 5)
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26.0, *) {
                content.glassEffect(interactive ? Glass.clear.tint(tint).interactive() : Glass.clear.tint(tint),
                                    in: RoundedRectangle(cornerRadius: radius, style: .continuous))
                    .overlay(LiquidRim(shape: RoundedRectangle(cornerRadius: radius, style: .continuous), dark: scheme == .dark))
            } else {
                content.background(.ultraThinMaterial.opacity(0.55), in: RoundedRectangle(cornerRadius: radius, style: .continuous))
                    .background((tint ?? .clear).opacity(0.04), in: RoundedRectangle(cornerRadius: radius, style: .continuous))
                    .overlay(LiquidRim(shape: RoundedRectangle(cornerRadius: radius, style: .continuous), dark: scheme == .dark))
                    .shadow(color: .black.opacity(0.12), radius: 12, y: 6)
            }
            #else
            content.background(.ultraThinMaterial.opacity(0.55), in: RoundedRectangle(cornerRadius: radius, style: .continuous))
                .background((tint ?? .clear).opacity(0.04), in: RoundedRectangle(cornerRadius: radius, style: .continuous))
                .overlay(LiquidRim(shape: RoundedRectangle(cornerRadius: radius, style: .continuous), dark: scheme == .dark))
                .shadow(color: .black.opacity(0.12), radius: 12, y: 6)
            #endif
        }
    }
}

struct GlassCapsuleMod: ViewModifier {
    let tint: Color?; let interactive: Bool
    @AppStorage("glass.mode") private var mode = ""
    @AppStorage("glass.default") private var def = false
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        if !GlassPref.on(mode: mode, def: def) {
            content.background(SolidBack(shape: Capsule(), tint: tint, dark: scheme == .dark))
                .shadow(color: .black.opacity(0.10), radius: 6, y: 3)
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26.0, *) {
                content.glassEffect(interactive ? Glass.clear.tint(tint).interactive() : Glass.clear.tint(tint), in: Capsule())
                    .overlay(LiquidRim(shape: Capsule(), dark: scheme == .dark))
            } else {
                content.background(.ultraThinMaterial.opacity(0.38), in: Capsule())   // clearer glass (السالمي 2026-12-21)
                    .background((tint ?? .clear).opacity(0.03), in: Capsule())
                    .overlay(LiquidRim(shape: Capsule(), dark: scheme == .dark))
            }
            #else
            content.background(.ultraThinMaterial.opacity(0.38), in: Capsule())
                .background((tint ?? .clear).opacity(0.03), in: Capsule())
                .overlay(LiquidRim(shape: Capsule(), dark: scheme == .dark))
            #endif
        }
    }
}

struct GlassCircleMod: ViewModifier {
    let tint: Color?
    @AppStorage("glass.mode") private var mode = ""
    @AppStorage("glass.default") private var def = false
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        if !GlassPref.on(mode: mode, def: def) {
            content.background(SolidBack(shape: Circle(), tint: tint, dark: scheme == .dark))
                .shadow(color: .black.opacity(0.10), radius: 6, y: 3)
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26.0, *) {
                content.glassEffect(Glass.clear.tint(tint).interactive(), in: Circle())
                    .overlay(LiquidRim(shape: Circle(), dark: scheme == .dark))
            } else {
                content.background(.ultraThinMaterial.opacity(0.5), in: Circle())
                    .background((tint ?? .clear).opacity(0.05), in: Circle())
                    .overlay(LiquidRim(shape: Circle(), dark: scheme == .dark))
            }
            #else
            content.background(.ultraThinMaterial.opacity(0.5), in: Circle())
                .background((tint ?? .clear).opacity(0.05), in: Circle())
                .overlay(LiquidRim(shape: Circle(), dark: scheme == .dark))
            #endif
        }
    }
}

struct GlassButtonMod: ViewModifier {
    let prominent: Bool
    @AppStorage("glass.mode") private var mode = ""
    @AppStorage("glass.default") private var def = false
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        if !GlassPref.on(mode: mode, def: def) {
            if prominent { content.buttonStyle(.borderedProminent) } else { content.buttonStyle(.bordered) }
        } else {
            #if compiler(>=6.2)
            if #available(iOS 26.0, *) {
                if prominent { content.buttonStyle(.glassProminent) } else { content.buttonStyle(.glass) }
            } else {
                glassFallback(content)
            }
            #else
            glassFallback(content)
            #endif
        }
    }
    /// Pre-iOS 26: a clear glass capsule button with the same liquid rim as the cards.
    @ViewBuilder private func glassFallback(_ content: Content) -> some View {
        let dark = scheme == .dark
        let accent = ThemeStore.shared.palette.accent(dark: dark)
        content
            .buttonStyle(.plain)
            .padding(.horizontal, 16).padding(.vertical, 9)
            .foregroundStyle(prominent ? Color.white : Palette.fg(dark: dark))
            .background {
                if prominent {
                    Capsule().fill(accent.opacity(0.88))
                        .overlay(Capsule().fill(.ultraThinMaterial.opacity(0.25)))
                } else {
                    Capsule().fill(.ultraThinMaterial.opacity(0.5))
                }
            }
            .overlay(LiquidRim(shape: Capsule(), dark: dark))
            .contentShape(Capsule())
            .shadow(color: .black.opacity(0.10), radius: 6, y: 3)
    }
}

extension View {
    func glassCard(_ radius: CGFloat = 26, tint: Color? = nil, interactive: Bool = false) -> some View {
        modifier(GlassCardMod(radius: radius, tint: tint, interactive: interactive))
    }
    func glassCapsule(tint: Color? = nil, interactive: Bool = true) -> some View {
        modifier(GlassCapsuleMod(tint: tint, interactive: interactive))
    }
    func glassCircle(tint: Color? = nil) -> some View { modifier(GlassCircleMod(tint: tint)) }
    func glassButtonStyle(prominent: Bool = false) -> some View { modifier(GlassButtonMod(prominent: prominent)) }
}

struct GlassGroup<Content: View>: View {
    var spacing: CGFloat = 14
    @ViewBuilder var content: () -> Content
    var body: some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            GlassEffectContainer(spacing: spacing) { content() }
        } else {
            content()
        }
        #else
        content()
        #endif
    }
}

/// Large title row used at the top of themed screens.
struct ScreenTitle: View {
    let title: String
    var subtitle: String? = nil
    var icon: String? = nil          // v3.10 b21: a Home tile id whose themed icon sits beside the title
    var fallback: String = "sparkles"
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            if let icon {
                ThemedGlyph(symbol: fallback, tile: icon, size: 16, weight: .bold)
                    .frame(width: 34, height: 34)
                    .background(Palette.fg(dark: scheme == .dark).opacity(0.1), in: Circle())
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 30, weight: .heavy))
                if let s = subtitle { Text(s).font(.system(size: 14, weight: .semibold)).opacity(0.75) }
            }
            Spacer()
        }
        .foregroundStyle(Palette.fg(dark: scheme == .dark))
    }
}

extension Int {
    /// Arabic-Indic digits, e.g. ١٢
    var ar: String {
        let f = NumberFormatter()
        f.locale = Lang.locale
        return f.string(from: NSNumber(value: self)) ?? "\(self)"
    }
}

// MARK: - Smooth motion (press feedback + staggered entrance)

/// Soft press: the card dips a touch and springs back — used by Home tiles and other tappable cards.
struct PressableStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.982 : 1)
            .opacity(configuration.isPressed ? 0.96 : 1)
            .animation(.easeOut(duration: 0.16), value: configuration.isPressed)
    }
}

extension View {
    /// Staggered rise-in for grid/list items: fade + lift + slight scale, delayed by position (capped so long lists stay snappy).
    func riseIn(_ index: Int) -> some View {
        modifier(RiseIn(index: index))
    }
}

private struct RiseIn: ViewModifier {
    let index: Int
    @StateObject private var shown = Box(false)
    func body(content: Content) -> some View {
        content
            .opacity(shown.v ? 1 : 0)
            .offset(y: shown.v ? 0 : 6)
            .onAppear {
                withAnimation(.easeOut(duration: 0.26).delay(Double(min(index, 6)) * 0.02)) { shown.v = true }
            }
    }
}
