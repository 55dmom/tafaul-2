import SwiftUI
import UIKit

// MARK: - v5.3.0 Story-Ready Share Card Studio (9:16 Story & 1:1 Square, 4 Tafaul themes)

enum StoryTheme: String, CaseIterable, Identifiable {
    case goldenNight = "golden_night"
    case emerald = "emerald"
    case warmSand = "warm_sand"
    case sereneDawn = "serene_dawn"

    var id: String { rawValue }

    var titleKey: String {
        switch self {
        case .goldenNight: return "ليل ذهبي"
        case .emerald: return "أخضر زمردي"
        case .warmSand: return "رمل دافئ"
        case .sereneDawn: return "فجر هادئ"
        }
    }

    var bgColors: [Color] {
        switch self {
        case .goldenNight: return [Color(storyHex: 0x0A0F18), Color(storyHex: 0x141E2E), Color(storyHex: 0x080C14)]
        case .emerald: return [Color(storyHex: 0x06211B), Color(storyHex: 0x0D3B31), Color(storyHex: 0x051813)]
        case .warmSand: return [Color(storyHex: 0xF8F1E3), Color(storyHex: 0xEEE2CC), Color(storyHex: 0xF5EBDA)]
        case .sereneDawn: return [Color(storyHex: 0x18192C), Color(storyHex: 0x2E2747), Color(storyHex: 0x4B334E)]
        }
    }

    var accent: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xE8C16E)
        case .emerald: return Color(storyHex: 0xE5C97B)
        case .warmSand: return Color(storyHex: 0x9A6E2A)
        case .sereneDawn: return Color(storyHex: 0xF2D28B)
        }
    }

    var textPrimary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xFAF6EE)
        case .emerald: return Color(storyHex: 0xF7FBF9)
        case .warmSand: return Color(storyHex: 0x1F1912)
        case .sereneDawn: return .white
        }
    }

    var textSecondary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xDED3BE).opacity(0.85)
        case .emerald: return Color(storyHex: 0xD0E2DA).opacity(0.85)
        case .warmSand: return Color(storyHex: 0x5B4B36).opacity(0.85)
        case .sereneDawn: return Color(storyHex: 0xE6DDF0).opacity(0.88)
        }
    }

    var cardFill: Color {
        accent.opacity(self == .warmSand ? 0.10 : 0.14)
    }
}

private extension Color {
    init(storyHex: UInt32) {
        self.init(
            red: Double((storyHex >> 16) & 0xFF) / 255.0,
            green: Double((storyHex >> 8) & 0xFF) / 255.0,
            blue: Double(storyHex & 0xFF) / 255.0
        )
    }
}

enum StoryAspect: String, CaseIterable, Identifiable {
    case story
    case square

    var id: String { rawValue }
    /// Logical points rendered at @3x => 1080×1920 (Story) or 1080×1080 (Square)
    var size: CGSize {
        switch self {
        case .story: return CGSize(width: 360, height: 640)
        case .square: return CGSize(width: 360, height: 360)
        }
    }
    var labelKey: String {
        switch self {
        case .story: return "ستوري 9:16"
        case .square: return "مربع 1:1"
        }
    }
}

struct StoryCardPayload: Identifiable {
    let id = UUID()
    let badge: String
    let text: String
    let reference: String
    let subtitle: String?
    let isQuran: Bool
    let tafsirSnippet: String?
    let tafsirLabel: String?

    static func fromAyah(_ g: Int, kind: TafsirKind = TafsirStore.selected) -> StoryCardPayload {
        let (s, a) = MushafData.shared.locate(g)
        let txt = MushafData.shared.split(g).text
        var snippet: String? = nil
        if let raw = TafsirStore.text(kind, surah: s, ayah: a), !raw.isEmpty {
            snippet = raw.count > 260 ? String(raw.prefix(257)).trimmingCharacters(in: .whitespacesAndNewlines) + "…" : raw
        }
        return StoryCardPayload(
            badge: L("آية كريمة"),
            text: "﴿\(txt)﴾",
            reference: L("سورة {0} · الآية {1}", Mushaf.surahName(s), a.ar),
            subtitle: nil,
            isQuran: true,
            tafsirSnippet: snippet,
            tafsirLabel: L(kind.titleKey)
        )
    }

    static func fromDhikr(_ x: Dhikr, textOverride: String? = nil) -> StoryCardPayload {
        let isQ = x.kind == "quran"
        let raw = textOverride ?? x.text
        let body = isQ ? "﴿\(raw)﴾" : raw
        return StoryCardPayload(
            badge: x.kindTitle,
            text: body,
            reference: x.sourceLine,
            subtitle: (x.title?.isEmpty == false) ? x.title : nil,
            isQuran: isQ,
            tafsirSnippet: nil,
            tafsirLabel: nil
        )
    }

    static func fromHadith(narrator: String?, text: String, ref: String?) -> StoryCardPayload {
        StoryCardPayload(
            badge: L("حديث نبوي"),
            text: text,
            reference: (ref?.isEmpty == false) ? ref! : L("حديث شريف"),
            subtitle: (narrator?.isEmpty == false) ? narrator : nil,
            isQuran: false,
            tafsirSnippet: nil,
            tafsirLabel: nil
        )
    }
}

struct StoryCardGraphic: View {
    let payload: StoryCardPayload
    let theme: StoryTheme
    let aspect: StoryAspect
    let includeTafsir: Bool

    private var bodyFontSize: CGFloat {
        let n = payload.text.count
        let showTaf = includeTafsir && (payload.tafsirSnippet?.isEmpty == false)
        if aspect == .square {
            if n > 280 { return 13 }
            if n > 180 { return 15 }
            if n > 100 { return showTaf ? 15.5 : 17.5 }
            return showTaf ? 18 : 21
        } else {
            if n > 340 { return 15.5 }
            if n > 200 { return 18 }
            if n > 110 { return showTaf ? 19 : 21.5 }
            return showTaf ? 21 : 25
        }
    }

    var body: some View {
        let sz = aspect.size
        let showTaf = includeTafsir && (payload.tafsirSnippet?.isEmpty == false)
        ZStack {
            // 1. Multi-stop gradient background
            LinearGradient(colors: theme.bgColors, startPoint: .topLeading, endPoint: .bottomTrailing)

            // 2. Soft top ambient radial glow
            RadialGradient(
                colors: [theme.accent.opacity(theme == .warmSand ? 0.14 : 0.22), Color.clear],
                center: UnitPoint(x: 0.5, y: 0.22),
                startRadius: 10,
                endRadius: sz.width * 0.72
            )

            // 3. Double ornamental geometric frame
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(theme.accent.opacity(0.42), lineWidth: 1.0)
                .padding(16)
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .strokeBorder(theme.accent.opacity(0.20), lineWidth: 0.6)
                .padding(21)

            // Corner diamond accents
            VStack {
                HStack { diamond; Spacer(); diamond }
                Spacer()
                HStack { diamond; Spacer(); diamond }
            }
            .padding(25)

            // 4. Main content column
            VStack(spacing: aspect == .story ? 14 : 8) {
                // Badge pill
                Text(verbatim: payload.badge)
                    .font(.custom("Tajawal-Bold", size: 11))
                    .foregroundStyle(theme.accent)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 5)
                    .background(theme.cardFill, in: Capsule())
                    .overlay(Capsule().strokeBorder(theme.accent.opacity(0.4), lineWidth: 0.7))

                ornamentDivider

                Spacer(minLength: 4)

                VStack(spacing: aspect == .story ? 10 : 6) {
                    if let sub = payload.subtitle, !sub.isEmpty {
                        Text(verbatim: sub)
                            .font(.custom("Tajawal-Bold", size: 11))
                            .foregroundStyle(theme.accent)
                            .multilineTextAlignment(.center)
                            .environment(\.layoutDirection, .rightToLeft)
                    }

                    Text(verbatim: payload.text)
                        .font(payload.isQuran
                              ? .custom(Mushaf.font, size: bodyFontSize)
                              : .custom("Amiri-Regular", size: bodyFontSize))
                        .foregroundStyle(theme.textPrimary)
                        .lineSpacing(payload.isQuran ? bodyFontSize * 0.48 : bodyFontSize * 0.36)
                        .multilineTextAlignment(.center)
                        .minimumScaleFactor(0.65)
                        .environment(\.layoutDirection, .rightToLeft)

                    Text(verbatim: payload.reference)
                        .font(.custom("Tajawal-Bold", size: 11))
                        .foregroundStyle(theme.accent)
                        .multilineTextAlignment(.center)
                        .padding(.top, 2)

                    if showTaf, let taf = payload.tafsirSnippet {
                        VStack(spacing: 4) {
                            Text(verbatim: payload.tafsirLabel ?? L("التفسير الميسّر"))
                                .font(.custom("Tajawal-Bold", size: 9.5))
                                .foregroundStyle(theme.accent)
                            Text(verbatim: taf)
                                .font(.custom("Amiri-Regular", size: aspect == .story ? 11.5 : 10))
                                .foregroundStyle(theme.textSecondary)
                                .lineSpacing(4)
                                .multilineTextAlignment(.center)
                                .lineLimit(aspect == .story ? 6 : 3)
                                .environment(\.layoutDirection, .rightToLeft)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .frame(maxWidth: .infinity)
                        .background(theme.cardFill, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).strokeBorder(theme.accent.opacity(0.28), lineWidth: 0.6))
                        .padding(.top, 4)
                    }
                }
                .padding(.horizontal, 30)

                Spacer(minLength: 4)

                ornamentDivider

                Text(verbatim: L("من تطبيق تفاؤل"))
                    .font(.custom("Tajawal-Bold", size: 10.5))
                    .foregroundStyle(theme.textSecondary)
            }
            .padding(.vertical, aspect == .story ? 42 : 30)
        }
        .frame(width: sz.width, height: sz.height)
        .clipped()
    }

    private var diamond: some View {
        Rectangle()
            .fill(theme.accent)
            .frame(width: 5, height: 5)
            .rotationEffect(.degrees(45))
    }

    private var ornamentDivider: some View {
        HStack(spacing: 6) {
            LinearGradient(colors: [.clear, theme.accent.opacity(0.65)], startPoint: .leading, endPoint: .trailing)
                .frame(width: 68, height: 0.8)
            diamond
            LinearGradient(colors: [theme.accent.opacity(0.65), .clear], startPoint: .leading, endPoint: .trailing)
                .frame(width: 68, height: 0.8)
        }
    }
}

enum StoryCardRenderer {
    @MainActor
    static func render(payload: StoryCardPayload, theme: StoryTheme, aspect: StoryAspect, includeTafsir: Bool) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: theme, aspect: aspect, includeTafsir: includeTafsir)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        return renderer.uiImage
    }
}

struct StoryCardStudioSheet: View {
    let payload: StoryCardPayload
    @EnvironmentObject var themeStore: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss

    @StateObject private var selectedTheme = VBox<StoryTheme>(.goldenNight)
    @StateObject private var aspect = VBox<StoryAspect>(.story)
    @StateObject private var includeTafsir: VBox<Bool>
    @StateObject private var saved = VBox<Bool>(false)
    @StateObject private var shareItem = VBox<ShareItem?>(nil)

    init(payload: StoryCardPayload) {
        self.payload = payload
        _includeTafsir = StateObject(wrappedValue: VBox(payload.tafsirSnippet != nil))
    }

    var body: some View {
        let dark = scheme == .dark
        let accent = themeStore.palette.accent(dark: dark)
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // Aspect ratio picker
                    HStack(spacing: 4) {
                        ForEach(StoryAspect.allCases) { a in
                            let sel = aspect.v == a
                            Button {
                                aspect.v = a; saved.v = false
                            } label: {
                                Text(verbatim: L(a.labelKey))
                                    .font(.system(size: 13, weight: sel ? .bold : .medium))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 7)
                                    .foregroundStyle(sel ? Color.white : Color.primary)
                                    .background(sel ? accent : Color.clear, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                    .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 13, style: .continuous))

                    // Live scaled preview
                    let previewScale: CGFloat = aspect.v == .story ? 0.52 : 0.72
                    let sz = aspect.v.size
                    StoryCardGraphic(
                        payload: payload,
                        theme: selectedTheme.v,
                        aspect: aspect.v,
                        includeTafsir: includeTafsir.v
                    )
                    .scaleEffect(previewScale)
                    .frame(width: sz.width * previewScale, height: sz.height * previewScale)
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.15), lineWidth: 1))
                    .shadow(color: .black.opacity(0.22), radius: 12, y: 6)

                    // 4 theme swatches
                    HStack(spacing: 8) {
                        ForEach(StoryTheme.allCases) { th in
                            let sel = selectedTheme.v == th
                            Button {
                                selectedTheme.v = th; saved.v = false
                            } label: {
                                VStack(spacing: 6) {
                                    Circle()
                                        .fill(LinearGradient(colors: [th.bgColors[0], th.bgColors[1], th.accent], startPoint: .topLeading, endPoint: .bottomTrailing))
                                        .frame(width: 28, height: 28)
                                        .overlay(Circle().strokeBorder(th.accent, lineWidth: 1.6))
                                    Text(verbatim: L(th.titleKey))
                                        .font(.system(size: 11, weight: sel ? .bold : .medium))
                                        .lineLimit(1).minimumScaleFactor(0.8)
                                        .foregroundStyle(Color.primary)
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                                .background(sel ? accent.opacity(0.15) : Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(sel ? accent : Color.clear, lineWidth: 1.5))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    // Optional tafsir toggle
                    if payload.tafsirSnippet != nil {
                        Toggle(isOn: Binding(get: { includeTafsir.v }, set: { includeTafsir.v = $0; saved.v = false })) {
                            Label(L("تضمين التفسير في البطاقة"), systemImage: "text.book.closed")
                                .font(.subheadline.weight(.semibold))
                        }
                        .tint(accent)
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }

                    // Actions: Save + Share
                    HStack(spacing: 10) {
                        Button {
                            if let img = StoryCardRenderer.render(payload: payload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v) {
                                UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                                saved.v = true
                            }
                        } label: {
                            Label(saved.v ? L("تم الحفظ") : L("حفظ بالصور"), systemImage: saved.v ? "checkmark" : "square.and.arrow.down")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                        }
                        .buttonStyle(.bordered)

                        Button {
                            if let img = StoryCardRenderer.render(payload: payload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v) {
                                shareItem.v = ShareItem(items: [img])
                            }
                        } label: {
                            Label(L("مشاركة البطاقة"), systemImage: "square.and.arrow.up")
                                .font(.subheadline.weight(.bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(accent)
                    }
                }
                .padding(16)
            }
            .navigationTitle(L("بطاقة مشاركة"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(L("إغلاق")) { dismiss() }
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .sheet(item: $shareItem.v) { item in
            ShareHubSheet(items: item.items)
        }
    }
}
