
import SwiftUI
import UIKit

// MARK: - v3.10 b21: adhkar streak 🔥, text size, share a dhikr / dua as a themed image

/// Text size for the adhkar and duas (plist Double "adhkar.textScale", 1 = the app's normal size).
enum TextScale {
    static let key = "adhkar.textScale"
    static let steps: [Double] = [0.85, 1.0, 1.15, 1.3, 1.5, 1.75]
    static func clamp(_ v: Double) -> Double { min(max(v, steps.first!), steps.last!) }
    static func up(_ v: Double) -> Double { steps.first { $0 > v + 0.001 } ?? steps.last! }
    static func down(_ v: Double) -> Double { steps.last { $0 < v - 0.001 } ?? steps.first! }
    static func percent(_ v: Double) -> String { "\(Int((clamp(v) * 100).rounded()).ar)\(Lang.pct)" }
}

/// «حجم النص» control: − / + steps with the current size (used in أذكاري and دعائي).
struct TextSizeControl: View {
    var compact = false
    @AppStorage(TextScale.key) private var scale: Double = 1.0
    var body: some View {
        HStack(spacing: 10) {
            Button { withAnimation { scale = TextScale.down(scale) } } label: {
                Image(systemName: "textformat.size.smaller").font(.system(size: 15, weight: .bold)).frame(width: compact ? 30 : 40, height: 30)
            }
            .buttonStyle(.plain).disabled(scale <= TextScale.steps.first! + 0.001)
            Text(verbatim: compact ? TextScale.percent(scale) : L("حجم النص") + " " + TextScale.percent(scale))
                .font(.system(size: 13, weight: .bold)).monospacedDigit()
                .frame(minWidth: compact ? 40 : 96)
            Button { withAnimation { scale = TextScale.up(scale) } } label: {
                Image(systemName: "textformat.size.larger").font(.system(size: 15, weight: .bold)).frame(width: compact ? 30 : 40, height: 30)
            }
            .buttonStyle(.plain).disabled(scale >= TextScale.steps.last! - 0.001)
        }
        .padding(.horizontal, 6)
        .glassCapsule()
    }
}

/// Menu items for a toolbar / «…» menu.
struct TextSizeMenuItems: View {
    @AppStorage(TextScale.key) private var scale: Double = 1.0
    var body: some View {
        ControlGroup {
            Button { scale = TextScale.down(scale) } label: { Label(L("تصغير الخط"), systemImage: "textformat.size.smaller") }
            Button { scale = TextScale.up(scale) } label: { Label(L("تكبير الخط"), systemImage: "textformat.size.larger") }
        }
        Button { scale = 1.0 } label: { Label(L("حجم النص") + " " + TextScale.percent(scale), systemImage: "textformat.size") }
    }
}

extension AdhkarStore {
    /// Consecutive days, up to today, on which this session's adhkar were completed (a streak still counts until the
    /// end of today when only yesterday is done).
    func streak(_ s: AdhkarSession, now: Date = Date()) -> Int {
        let cal = Calendar.current
        var day = cal.startOfDay(for: now)
        if !done(s, on: day) { day = cal.date(byAdding: .day, value: -1, to: day) ?? day }
        var n = 0
        while done(s, on: day), n < 3660 {
            n += 1
            guard let p = cal.date(byAdding: .day, value: -1, to: day) else { break }
            day = p
        }
        return n
    }
}

/// «🔥» row under the progress bar: morning and evening streaks.
struct AdhkarStreakRow: View {
    @EnvironmentObject var a: AdhkarStore
    let fg: Color
    let accent: Color
    var body: some View {
        let m = a.streak(.sabah), e = a.streak(.masa)
        HStack(spacing: 8) {
            Text(verbatim: "🔥").font(.system(size: 18))
            chip(L("الصباح"), m, "sunrise.fill")
            chip(L("المساء"), e, "moon.stars.fill")
        }
        .accessibilityLabel(L("أيام متتالية"))
        .foregroundStyle(fg)
    }
    private func chip(_ t: String, _ n: Int, _ sym: String) -> some View {
        HStack(spacing: 4) {
            ThemedGlyph(symbol: sym, size: 11, weight: .bold)
            Text(verbatim: t + " " + n.ar).font(.system(size: 13, weight: .heavy)).monospacedDigit()
        }
        .padding(.horizontal, 10).frame(height: 30)
        .background(n > 0 ? accent.opacity(0.22) : fg.opacity(0.08), in: Capsule())
    }
}

// MARK: share as image

/// The picture: the Arabic exactly as stored, its source line, and the translation (with the red line) only when
/// «إظهار الترجمة» is on. Colours from the theme on screen.
struct DhikrShareCard: View {
    let x: Dhikr
    let text: String
    let trKey: String
    let palette: Palette
    let font: AppFont
    var body: some View {
        let accent = palette.accent(dark: true)
        let quran = x.kind == "quran"
        VStack(spacing: 16) {
            HStack(spacing: 6) {
                ThemedGlyph(symbol: "leaf.fill", size: 12, weight: .bold)          // v4.6: no sparkle shapes on share images
                Text(verbatim: x.kindTitle)
            }
            .font(.system(size: 13, weight: .bold))
            .padding(.horizontal, 12).padding(.vertical, 5)
            .background(.white.opacity(0.18), in: Capsule())
            if quran, let b = x.basmala {
                Text(b).font(.custom("AmiriQuran-Regular", size: 18)).opacity(0.9)
            }
            Text(text)
                .font(quran ? .custom("AmiriQuran-Regular", size: text.count > 300 ? 19 : 23) : font.font(text.count > 300 ? 18 : 22, bold: false))
                .lineSpacing(quran ? 12 : 8)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .environment(\.layoutDirection, .rightToLeft)
            Text(verbatim: "— " + x.sourceLine).font(.system(size: 12, weight: .semibold)).foregroundStyle(accent)
            if quran { QuranMeaningView(id: x.id) } else { TranslationBlock(key: trKey, size: 13, center: true) }
            ShareFooter()          // v4.6: Telegram download line
                .padding(.top, 4)
        }
        .foregroundStyle(.white)
        .padding(.horizontal, 26).padding(.vertical, 30)
        .frame(width: 360)
        .frame(minHeight: 450)
        .background(
            ZStack {
                LinearGradient(colors: palette.colors(dark: true, category: .adhkar), startPoint: .topLeading, endPoint: .bottomTrailing)
                Circle().fill(accent.opacity(0.22)).frame(width: 300).blur(radius: 40).offset(x: 140, y: -200)
                Circle().fill(.white.opacity(0.06)).frame(width: 220).offset(x: -140, y: 220)
            }
        )
        .shareDeveloperMark()          // v4.6
        .environment(\.layoutDirection, Lang.direction)
        .environment(\.colorScheme, .dark)
    }

    @MainActor static func render(_ x: Dhikr, text: String, trKey: String) -> UIImage? {
        let r = ImageRenderer(content: DhikrShareCard(x: x, text: text, trKey: trKey, palette: ThemeStore.shared.palette, font: Store.shared.font))
        r.scale = 3          // 1080 px wide
        return r.uiImage
    }
}

struct ShareDhikr: Identifiable { let id = UUID(); let x: Dhikr; let text: String; let trKey: String }

/// Preview + ShareLink.
struct DhikrShareSheet: View {
    let item: ShareDhikr
    @StateObject private var img = Box<UIImage?>(nil)
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if let ui = img.v {
                    ScrollView {
                        Image(uiImage: ui).resizable().scaledToFit()
                            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .shadow(radius: 8)
                            .padding(.horizontal, 24)
                    }
                    // v4.1 b25: direct app buttons; the big button below stays the system sheet («المزيد»)
                    SocialShareRow(image: ui, text: nil, items: [ui], showMore: false)
                        .padding(.horizontal, 16)
                    ShareLink(item: Image(uiImage: ui), preview: SharePreview(L("مشاركة كصورة"), image: Image(uiImage: ui))) {
                        Label(L("مشاركة كصورة"), systemImage: "square.and.arrow.up")
                            .font(.system(size: 17, weight: .bold)).frame(maxWidth: .infinity).frame(height: 50)
                    }
                    .buttonStyle(.borderedProminent)
                    .padding(.horizontal, 24)
                } else {
                    ProgressView().frame(maxHeight: .infinity)
                }
            }
            .padding(.vertical, 16)
            .navigationTitle(L("مشاركة كصورة"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
        .onAppear { if img.v == nil { img.v = DhikrShareCard.render(item.x, text: item.text, trKey: item.trKey) } }
    }
}

extension UserDefaults {
    /// v3.10 b21 dashboard switches (written by Remote.rebuildUI; default on)
    var adhkarStreakOn: Bool { (object(forKey: "flag.adhkar_streak") as? Bool) ?? true }
    var shareImageOn: Bool { (object(forKey: "flag.share_image") as? Bool) ?? true }
}
