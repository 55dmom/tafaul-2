import SwiftUI
import UIKit

// MARK: - v5.3.0 Story-Ready Share Card Studio (9:16 Story & 1:1 Square, 4 Tafaul themes)

enum StoryTheme: String, CaseIterable, Identifiable {
    case goldenNight = "golden_night"
    case emerald = "emerald"
    case warmSand = "warm_sand"
    case sereneDawn = "serene_dawn"
    case twilightRuby = "twilight_ruby" // v6.4 «ياقوت الشفق»
    case video = "quran_video"          // v5.4: «الستوري القرآني المتحرك 🎬» — moving scene behind a transparent card

    var id: String { rawValue }

    var titleKey: String {
        switch self {
        case .goldenNight: return "ليل ذهبي"
        case .emerald: return "أخضر زمردي"
        case .warmSand: return "رمل دافئ"
        case .sereneDawn: return "فجر هادئ"
        case .twilightRuby: return "ياقوت الشفق"
        case .video: return "الستوري القرآني المتحرك 🎬"
        }
    }

    var bgColors: [Color] {
        switch self {
        case .goldenNight: return [Color(storyHex: 0x0A0F18), Color(storyHex: 0x141E2E), Color(storyHex: 0x080C14)]
        case .emerald: return [Color(storyHex: 0x06211B), Color(storyHex: 0x0D3B31), Color(storyHex: 0x051813)]
        case .warmSand: return [Color(storyHex: 0xF8F1E3), Color(storyHex: 0xEEE2CC), Color(storyHex: 0xF5EBDA)]
        case .sereneDawn: return [Color(storyHex: 0x18192C), Color(storyHex: 0x2E2747), Color(storyHex: 0x4B334E)]
        case .twilightRuby: return [Color(storyHex: 0x0B2F3A), Color(storyHex: 0x3A4A5E), Color(storyHex: 0xB8695F)]
        case .video: return [Color(storyHex: 0x0A0F18), Color(storyHex: 0x1B2A3F), Color(storyHex: 0x080C14)]
        }
    }

    var accent: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xE8C16E)
        case .emerald: return Color(storyHex: 0xE5C97B)
        case .warmSand: return Color(storyHex: 0x9A6E2A)
        case .sereneDawn: return Color(storyHex: 0xF2D28B)
        case .twilightRuby: return Color(storyHex: 0xE8C77A)
        case .video: return Color(storyHex: 0xE8C16E)
        }
    }

    var textPrimary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xFAF6EE)
        case .emerald: return Color(storyHex: 0xF7FBF9)
        case .warmSand: return Color(storyHex: 0x1F1912)
        case .sereneDawn: return .white
        case .twilightRuby: return Color(storyHex: 0xFFF6E5)
        case .video: return .white
        }
    }

    var textSecondary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xDED3BE).opacity(0.85)
        case .emerald: return Color(storyHex: 0xD0E2DA).opacity(0.85)
        case .warmSand: return Color(storyHex: 0x5B4B36).opacity(0.85)
        case .sereneDawn: return Color(storyHex: 0xE6DDF0).opacity(0.88)
        case .twilightRuby: return Color(storyHex: 0xFFF6E5).opacity(0.86)
        case .video: return Color.white.opacity(0.88)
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
    var ayah: Int? = nil               // v5.4: global ayah index (recitation in the story video)

    static func fromAyah(_ g: Int, kind: TafsirKind = TafsirStore.selected) -> StoryCardPayload {
        let (s, a) = MushafData.shared.locate(g)
        let txt = MushafData.shared.split(g).text
        var snippet: String? = nil
        if let raw = TafsirStore.text(kind, surah: s, ayah: a), !raw.isEmpty {
            snippet = raw.count > 260 ? String(raw.prefix(257)).trimmingCharacters(in: .whitespacesAndNewlines) + "…" : raw
        }
        return StoryCardPayload(
            badge: L("سورة {0}", Mushaf.surahName(s)),      // v6.4: the surah of the ayah (was a fixed «آية كريمة»)
            text: "﴿\(txt)﴾",
            reference: L("سورة {0} · الآية {1}", Mushaf.surahName(s), a.ar),
            subtitle: nil,
            isQuran: true,
            tafsirSnippet: snippet,
            tafsirLabel: L(kind.titleKey),
            ayah: g
        )
    }

    /// v6.4: several ayat in ONE card (image) — each ayah on its own line, in the order picked; the Qur'an text itself is never altered.
    static func combine(_ ps: [StoryCardPayload]) -> StoryCardPayload {
        guard let first = ps.first, ps.count > 1 else { return ps.first ?? StoryCardPayload(badge: "", text: "", reference: "", subtitle: nil, isQuran: true, tafsirSnippet: nil, tafsirLabel: nil) }
        var ref = ps.map { $0.reference }.joined(separator: " ، ")
        let gs = ps.compactMap { $0.ayah }
        if gs.count == ps.count, let g0 = gs.first, let gl = gs.last {
            let (s0, a0) = MushafData.shared.locate(g0), (s1, a1) = MushafData.shared.locate(gl)
            if s0 == s1, gs.enumerated().allSatisfy({ $0.element == g0 + $0.offset }) {
                ref = L("سورة {0} · الآيات {1}–{2}", Mushaf.surahName(s0), a0.ar, a1.ar)
            }
        }
        return StoryCardPayload(badge: first.badge, text: ps.map { $0.text }.joined(separator: "\n"), reference: ref, subtitle: nil,
                                isQuran: true, tafsirSnippet: nil, tafsirLabel: nil, ayah: first.ayah)
    }

    /// v6.4: the home-screen card (dua / dhikr / hadith / verse / phrase) in the same studio as the ayah.
    static func fromPhrase(_ p: Phrase) -> StoryCardPayload {
        var t = p.text
        if let pre = p.prefix { t = pre + " " + t }
        return StoryCardPayload(badge: p.typeTitle, text: t, reference: p.sourceLine, subtitle: nil,
                                isQuran: false, tafsirSnippet: nil, tafsirLabel: nil)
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
    var dim: Double = 0                // v5.4 video theme: dim over the moving scene
    var transparent = false            // v5.4 video theme: no background (the scene shows through)
    enum Part { case all, chrome, content }
    /// v6.4 video: `.chrome` = everything that stays on screen the whole video (dim, frame, dots, badge, dividers, footer);
    /// `.content` = only the changing text. Both keep the same layout, so they line up exactly when laid over each other.
    var part: Part = .all
    var multiCount = 1                 // v6.4 image with several ayat: the font shrinks to fit

    private var bodyFontSize: CGFloat {
        let n = payload.text.count
        let showTaf = includeTafsir && (payload.tafsirSnippet?.isEmpty == false)
        if multiCount > 1 {                                  // chars per line ≈ 300/(0.5f), line height ≈ 1.45f
            let k: CGFloat = aspect == .story ? 120_000 : 52_000
            return min(21, max(8.5, (k / CGFloat(max(n, 1))).squareRoot()))
        }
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
            if part == .content {
                Color.clear
            } else if transparent {
                // light dim + a soft vignette so the ayah stays clear over the moving scene
                Color.black.opacity(dim)
                LinearGradient(colors: [Color.black.opacity(0.28), .clear, Color.black.opacity(0.34)], startPoint: .top, endPoint: .bottom)
            } else {
                LinearGradient(colors: theme.bgColors, startPoint: .topLeading, endPoint: .bottomTrailing)
            }

            // 2. Soft top ambient radial glow
            if part != .content {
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
            }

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
                    .opacity(part == .content ? 0 : 1)

                ornamentDivider.opacity(part == .content ? 0 : 1)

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
                        .lineSpacing(payload.isQuran ? bodyFontSize * (multiCount > 1 ? 0.34 : 0.48) : bodyFontSize * 0.36)
                        .multilineTextAlignment(.center)
                        .minimumScaleFactor(multiCount > 1 ? 0.5 : 0.65)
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
                .opacity(part == .chrome ? 0 : 1)

                Spacer(minLength: 4)

                ornamentDivider.opacity(part == .content ? 0 : 1)

                // v5.4: Telegram download line (same wording as the adhkar share card) + the channel link
                VStack(spacing: 2) {
                    HStack(spacing: 5) {
                        Image(systemName: "sun.max.fill")
                        Text(verbatim: L("لتحميل تطبيق تفاؤل من قناة تيليجرام: {0}", "\u{2066}" + AppPromo.handle + "\u{2069}"))
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                            .minimumScaleFactor(0.8)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .font(.system(size: 10.5, weight: .semibold))
                    Text(verbatim: AppPromo.short(AppPromo.channel))
                        .font(.system(size: 10, weight: .medium))
                        .opacity(0.8)
                        .environment(\.layoutDirection, .leftToRight)
                }
                .foregroundStyle(theme.textSecondary)
                .frame(maxWidth: 304)
                .opacity(part == .content ? 0 : 1)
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
    static func render(payload: StoryCardPayload, theme: StoryTheme, aspect: StoryAspect, includeTafsir: Bool, multiCount: Int = 1) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: theme, aspect: aspect, includeTafsir: includeTafsir, multiCount: multiCount)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        return renderer.uiImage
    }

    /// v6.4 video: the part that never changes (dim, frame, dots, badge, dividers, footer) — one image for the whole video.
    @MainActor
    static func renderChrome(payload: StoryCardPayload, aspect: StoryAspect, dim: Double) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: .video, aspect: aspect, includeTafsir: false, dim: dim, transparent: true, part: .chrome)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        return renderer.uiImage
    }

    /// v6.4 video: only the changing text of one ayah (and its tafsir), on a transparent background.
    @MainActor
    static func renderContent(payload: StoryCardPayload, aspect: StoryAspect, includeTafsir: Bool) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: .video, aspect: aspect, includeTafsir: includeTafsir, transparent: true, part: .content)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        return renderer.uiImage
    }
}

struct StoryCardStudioSheet: View {
    @StateObject private var cur: VBox<StoryCardPayload>      // v5.4: the ayah can be changed inside the studio
    private var payload: StoryCardPayload { cur.v }
    @EnvironmentObject var themeStore: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss

    @StateObject private var selectedTheme = VBox<StoryTheme>(.goldenNight)
    @StateObject private var aspect = VBox<StoryAspect>(.story)
    @StateObject private var includeTafsir: VBox<Bool>
    @StateObject private var saved = VBox<Bool>(false)
    @StateObject private var shareItem = VBox<ShareItem?>(nil)
    @StateObject private var vm = StoryVideoModel()
    @StateObject private var videoShare = VBox<StoryShareFile?>(nil)
    @StateObject private var showPromo = VBox<Bool>(false)
    @StateObject private var multi = VBox<Bool>(false)                              // v5.4: optional «عدة آيات»
    @StateObject private var sel = VBox<[StoryVideoModel.Item]>([])
    @StateObject private var rangeFrom = VBox<Int>(1)
    @StateObject private var rangeTo = VBox<Int>(1)
    @StateObject private var multiNote = VBox<String?>(nil)
    @StateObject private var previewFile = VBox<StoryShareFile?>(nil)
    @StateObject private var tab = VBox<Int>(0)                                     // v6.4: 0 صورة · 1 فيديو · 2 نص
    @StateObject private var imageTheme = VBox<StoryTheme>(.goldenNight)
    @StateObject private var textShare = VBox<ShareItem?>(nil)
    @StateObject private var copied = VBox<Bool>(false)

    init(payload: StoryCardPayload) {
        _cur = StateObject(wrappedValue: VBox(payload))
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

                    modeTabs(accent)
                    if tab.v == 2 { textTab(accent) } else {
                    ayahNavigator(accent)
                    multiSection(accent)

                    // Live scaled preview
                    let previewScale: CGFloat = aspect.v == .story ? 0.52 : 0.72
                    let sz = aspect.v.size
                    if selectedTheme.v == .video {
                        StoryVideoPreview(vm: vm, payload: payload, aspect: aspect.v, includeTafsir: includeTafsir.v)
                    } else {
                    StoryCardGraphic(
                        payload: imagePayload,
                        theme: selectedTheme.v,
                        aspect: aspect.v,
                        includeTafsir: includeTafsir.v && imageCount == 1,
                        multiCount: imageCount
                    )
                    .scaleEffect(previewScale)
                    .frame(width: sz.width * previewScale, height: sz.height * previewScale)
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.15), lineWidth: 1))
                    .shadow(color: .black.opacity(0.22), radius: 12, y: 6)
                    }

                    // theme swatches (the video has its own tab)
                    if tab.v == 0 {
                    HStack(spacing: 8) {
                        ForEach(StoryTheme.allCases.filter { $0 != .video }) { th in
                            let sel = selectedTheme.v == th
                            Button {
                                selectedTheme.v = th; imageTheme.v = th; saved.v = false
                            } label: {
                                VStack(spacing: 6) {
                                    Circle()
                                        .fill(LinearGradient(colors: [th.bgColors[0], th.bgColors[1], th.accent], startPoint: .topLeading, endPoint: .bottomTrailing))
                                        .frame(width: 28, height: 28)
                                        .overlay(Circle().strokeBorder(th.accent, lineWidth: 1.6))
                                    Text(verbatim: L(th.titleKey))
                                        .font(.system(size: 11, weight: sel ? .bold : .medium))
                                        .lineLimit(1).minimumScaleFactor(0.6)
                                        .multilineTextAlignment(.center)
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
                    }

                    // Optional tafsir toggle
                    if payload.tafsirSnippet != nil && !(tab.v == 0 && imageCount > 1) {
                        Toggle(isOn: Binding(get: { includeTafsir.v }, set: { includeTafsir.v = $0; saved.v = false })) {
                            Label(L("تضمين التفسير في البطاقة"), systemImage: "text.book.closed")
                                .font(.subheadline.weight(.semibold))
                        }
                        .tint(accent)
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }

                    if selectedTheme.v == .video {
                        StoryVideoControls(vm: vm, payload: payload, accent: accent)
                    }

                    // Actions: Save + Share
                    if selectedTheme.v == .video {
                        videoActions(accent)
                    } else {
                    HStack(spacing: 10) {
                        Button {
                            if let img = StoryCardRenderer.render(payload: imagePayload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v && imageCount == 1, multiCount: imageCount) {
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
                            if let img = StoryCardRenderer.render(payload: imagePayload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v && imageCount == 1, multiCount: imageCount) {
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

                    Button { showPromo.v = true } label: {
                        Label(L("حمّل تطبيق تفاؤل"), systemImage: "paperplane.fill")
                            .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 11)
                    }
                    .buttonStyle(.bordered).tint(accent)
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
        .sheet(item: $previewFile.v) { f in
            StoryVideoPlayerSheet(url: f.url,
                                  onSave: { Task { if let m = await StoryVideoSaver.save(f.url) { vm.exportError = m } else { saved.v = true } } },
                                  onShare: { previewFile.v = nil; later { videoShare.v = StoryShareFile(url: f.url) } },
                                  saved: saved.v)
        }
        .sheet(item: $textShare.v) { item in
            ShareHubSheet(items: item.items)
        }
        .sheet(item: $videoShare.v) { f in
            ActivityView(items: [f.url]).presentationDetents([.medium, .large]).ignoresSafeArea()
        }
        .sheet(isPresented: $showPromo.v) {
            AppPromoSheet().environmentObject(themeStore)
        }
        .onDisappear { vm.preview.stop() }
    }

    private func go(_ g: Int) {
        guard g >= 0, g < MushafMeta.total else { return }
        let p = StoryCardPayload.fromAyah(g)
        cur.v = p
        includeTafsir.v = p.tafsirSnippet != nil
        saved.v = false
        let (_, na) = MushafData.shared.locate(g)
        rangeFrom.v = na; rangeTo.v = na
        if multi.v { sel.v = [StoryVideoModel.Item(payload: p)]; multiNote.v = nil }     // the list restarts from the chosen ayah
        vm.preview.stop()
        if selectedTheme.v == .video { vm.ensureAudio(p.ayah) }
    }

    private func chip(_ t: String, _ accent: Color) -> some View {
        HStack(spacing: 6) {
            Text(verbatim: t).font(.system(size: 13, weight: .semibold)).lineLimit(1)
            Image(systemName: "chevron.up.chevron.down").font(.system(size: 10, weight: .bold))
        }
        .foregroundStyle(accent)
        .frame(maxWidth: .infinity).padding(.vertical, 9)
        .background(accent.opacity(0.12), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    /// v5.4: surah + ayah pickers and previous / next ayah (only for a Quran ayah card).
    @ViewBuilder private func ayahNavigator(_ accent: Color) -> some View {
        if let g = payload.ayah {
            let (s, a) = MushafData.shared.locate(g)
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    Menu {
                        ForEach(1...114, id: \.self) { n in
                            Button { go(MushafMeta.surahs[n - 1].start) } label: { Text(verbatim: Mushaf.surahName(n)) }
                        }
                    } label: { chip(L("سورة {0}", Mushaf.surahName(s)), accent) }
                    Menu {
                        ForEach(1...MushafMeta.surahs[s - 1].ayas, id: \.self) { n in
                            Button { go(MushafData.shared.global(s, n)) } label: { Text(verbatim: n.ar) }
                        }
                    } label: { chip(L("الآية {0}", a.ar), accent) }
                }
                HStack(spacing: 8) {
                    Button { go(g - 1) } label: {
                        Label(L("الآية السابقة"), systemImage: "chevron.right").font(.footnote.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 9)
                    }
                    .buttonStyle(.bordered).tint(accent).disabled(g <= 0)
                    Button { go(g + 1) } label: {
                        Label(L("الآية التالية"), systemImage: "chevron.left").font(.footnote.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 9)
                    }
                    .buttonStyle(.borderedProminent).tint(accent).disabled(g >= MushafMeta.total - 1)
                }
            }
        }
    }

    private func later(_ work: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: work) }

    /// What goes into the video: the picked list (multi mode) or just the current ayah / card (default).
    private var items: [StoryVideoModel.Item] {
        if multi.v && !sel.v.isEmpty { return sel.v }
        return [StoryVideoModel.Item(payload: payload)]
    }

    /// v6.4: the chosen ayah is always the start; «إلى آية» adds the ayat after it, never before.
    private func addRange() {
        guard let g = payload.ayah else { return }
        let (s, na) = MushafData.shared.locate(g)
        let hi = min(max(rangeTo.v, na), MushafMeta.surahs[s - 1].ayas)
        var added = 0, skipped = 0
        for n in na...hi {
            let gg = MushafData.shared.global(s, n)
            if sel.v.contains(where: { $0.payload.ayah == gg }) { continue }
            if sel.v.count >= StoryVideoModel.maxItems { skipped += 1; continue }
            sel.v.append(StoryVideoModel.Item(payload: StoryCardPayload.fromAyah(gg)))
            added += 1
        }
        saved.v = false
        multiNote.v = skipped > 0 ? L("الحد الأقصى {0} آية؛ لم تُضف {1} آية.", String(StoryVideoModel.maxItems), String(skipped)) : nil
        if added > 0 && tab.v == 1 { vm.ensureAudio(payload.ayah) }
    }

    /// The ayat going into the image (several, stacked) — or just the current card.
    private var imageItems: [StoryVideoModel.Item] { items }
    private var imageCount: Int { payload.ayah != nil ? imageItems.count : 1 }
    private var imagePayload: StoryCardPayload { imageCount > 1 ? StoryCardPayload.combine(imageItems.map { $0.payload }) : payload }

    @ViewBuilder private func modeTabs(_ accent: Color) -> some View {
        HStack(spacing: 4) {
            ForEach([(0, "صورة"), (1, "فيديو"), (2, "نص")], id: \.0) { t in
                let on = tab.v == t.0
                Button {
                    tab.v = t.0; saved.v = false; copied.v = false
                    if t.0 == 1 { selectedTheme.v = .video; vm.loadScenes(); vm.ensureAudio(payload.ayah) }
                    else { selectedTheme.v = imageTheme.v; vm.preview.stop() }
                } label: {
                    Text(verbatim: L(t.1)).font(.system(size: 14, weight: on ? .bold : .medium)).frame(maxWidth: .infinity).padding(.vertical, 8)
                        .foregroundStyle(on ? Color.white : Color.primary)
                        .background(on ? accent : Color.clear, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                }.buttonStyle(.plain)
            }
        }
        .padding(4)
        .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
    }

    /// v6.4 «نص» tab: the text as it will be sent, with share and copy.
    private var shareString: String {
        var t = payload.subtitle.map { $0 + "\n" } ?? ""
        t += (imageCount > 1 ? imagePayload.text : payload.text) + "\n\n" + (imageCount > 1 ? imagePayload.reference : payload.reference)
        if includeTafsir.v, imageCount == 1, let taf = payload.tafsirSnippet { t += "\n\n" + (payload.tafsirLabel ?? "") + ": " + taf }
        return t + "\n\n" + L("— من تطبيق تفاؤل") + "\n" + AppPromo.download.absoluteString
    }

    @ViewBuilder private func textTab(_ accent: Color) -> some View {
        VStack(spacing: 12) {
            if payload.ayah != nil { ayahNavigator(accent); multiSection(accent) }
            Text(verbatim: shareString)
                .font(.custom("Amiri-Regular", size: 17)).lineSpacing(6).multilineTextAlignment(.center)
                .environment(\.layoutDirection, .rightToLeft)
                .frame(maxWidth: .infinity).padding(14)
                .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            if payload.tafsirSnippet != nil && imageCount == 1 {
                Toggle(isOn: Binding(get: { includeTafsir.v }, set: { includeTafsir.v = $0 })) { Label(L("تضمين التفسير"), systemImage: "text.book.closed").font(.subheadline.weight(.semibold)) }
                    .tint(accent).padding(.horizontal, 14).padding(.vertical, 10)
                    .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            HStack(spacing: 10) {
                Button { UIPasteboard.general.string = shareString; copied.v = true } label: {
                    Label(copied.v ? L("تم النسخ") : L("نسخ"), systemImage: copied.v ? "checkmark" : "doc.on.doc")
                        .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                }.buttonStyle(.bordered)
                Button { textShare.v = ShareItem(items: [shareString]) } label: {
                    Label(L("مشاركة النص"), systemImage: "square.and.arrow.up").font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                }.buttonStyle(.borderedProminent).tint(accent)
            }
        }
    }

    /// v5.4: optional list of several ayat — the chosen ayah is the start; pick the last one, reorder, remove, set the time of each.
    @ViewBuilder private func multiSection(_ accent: Color) -> some View {
        if let g = payload.ayah {
            let (s, na) = MushafData.shared.locate(g)
            let count = MushafMeta.surahs[s - 1].ayas
            VStack(alignment: .leading, spacing: 10) {
                Toggle(isOn: Binding(get: { multi.v }, set: { on in
                    multi.v = on; saved.v = false
                    if on { sel.v = [StoryVideoModel.Item(payload: payload)]; rangeTo.v = na }
                })) {
                    Label(L("عدة آيات في بطاقة واحدة (اختياري)"), systemImage: "list.number").font(.subheadline.weight(.semibold))
                }
                .tint(accent)
                if multi.v {
                    HStack(spacing: 8) {
                        Menu {
                            ForEach(na...count, id: \.self) { n in Button { rangeTo.v = n } label: { Text(verbatim: n.ar) } }
                        } label: { chip(L("إلى آية {0}", max(na, min(rangeTo.v, count)).ar), accent) }
                        Button { addRange() } label: {
                            Label(L("إضافة إلى القائمة"), systemImage: "plus.circle.fill").font(.footnote.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 9)
                        }
                        .buttonStyle(.borderedProminent).tint(accent)
                    }
                    if let n = multiNote.v { Text(verbatim: n).font(.caption).foregroundStyle(.orange) }
                    ForEach(Array(sel.v.enumerated()), id: \.element.payload.id) { i, it in
                        multiRow(i, it, accent)
                    }
                    Text(verbatim: L("الآيات تظهر بالترتيب أعلاه. في الفيديو يبقى الإطار والخلفية ثابتين ويتغير النص فقط، وفي الصورة يصغر الخط ليتسع للآيات (حتى ١٠)."))
                        .font(.caption2).foregroundStyle(.secondary)
                }
            }
            .padding(14)
            .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private func multiRow(_ i: Int, _ it: StoryVideoModel.Item, _ accent: Color) -> some View {
        HStack(spacing: 6) {
            Text(verbatim: "\(i + 1)").font(.caption.weight(.bold)).foregroundStyle(accent).frame(width: 20)
            Text(verbatim: it.payload.reference).font(.system(size: 12.5, weight: .medium)).lineLimit(1).minimumScaleFactor(0.7)
            Spacer(minLength: 4)
            Menu {
                Button(L("تلقائي")) { sel.v[i].manualSeconds = nil; saved.v = false }
                ForEach([4.0, 6.0, 8.0, 10.0, 15.0, 20.0, 30.0], id: \.self) { sec in
                    Button(L("{0} ثانية", String(Int(sec)))) { sel.v[i].manualSeconds = sec; saved.v = false }
                }
            } label: {
                Text(verbatim: it.manualSeconds.map { L("{0} ث", String(Int($0))) } ?? L("تلقائي"))
                    .font(.caption.weight(.semibold)).foregroundStyle(accent)
                    .padding(.horizontal, 8).padding(.vertical, 4).background(accent.opacity(0.12), in: Capsule())
            }
            Button { if i > 0 { sel.v.swapAt(i, i - 1); saved.v = false } } label: { Image(systemName: "arrow.up") }.disabled(i == 0)
            Button { if i < sel.v.count - 1 { sel.v.swapAt(i, i + 1); saved.v = false } } label: { Image(systemName: "arrow.down") }.disabled(i >= sel.v.count - 1)
            Button(role: .destructive) { sel.v.remove(at: i); saved.v = false } label: { Image(systemName: "trash") }
        }
        .font(.system(size: 14))
        .buttonStyle(.borderless)
        .padding(.vertical, 2)
    }

    /// v5.4: save / share the finished MP4.
    @ViewBuilder private func videoActions(_ accent: Color) -> some View {
        VStack(spacing: 8) {
            if let p = vm.exportProgress {
                VStack(spacing: 4) {
                    ProgressView(value: min(max(p, 0.02), 1)).tint(accent)
                    Text(verbatim: L("جارٍ تجهيز الفيديو…")).font(.caption).foregroundStyle(.secondary)
                }
            }
            if let e = vm.exportError {
                Text(verbatim: e).font(.caption).foregroundStyle(.orange).multilineTextAlignment(.center)
            }
            Button {
                Task {
                    if let u = await vm.makeVideo(items: items, aspect: aspect.v, includeTafsir: includeTafsir.v) {
                        previewFile.v = StoryShareFile(url: u)
                    }
                }
            } label: {
                Label(L("معاينة الفيديو النهائي"), systemImage: "play.rectangle.fill")
                    .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
            }
            .buttonStyle(.borderedProminent).tint(accent)
            HStack(spacing: 10) {
                Button {
                    Task {
                        if let u = await vm.makeVideo(items: items, aspect: aspect.v, includeTafsir: includeTafsir.v) {
                            if let m = await StoryVideoSaver.save(u) { vm.exportError = m } else { saved.v = true }
                        }
                    }
                } label: {
                    Label(saved.v ? L("تم الحفظ") : L("حفظ الفيديو"), systemImage: saved.v ? "checkmark" : "square.and.arrow.down")
                        .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                }
                .buttonStyle(.bordered)
                Button {
                    Task {
                        if let u = await vm.makeVideo(items: items, aspect: aspect.v, includeTafsir: includeTafsir.v) {
                            videoShare.v = StoryShareFile(url: u)
                        }
                    }
                } label: {
                    Label(L("مشاركة الفيديو"), systemImage: "square.and.arrow.up")
                        .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                }
                .buttonStyle(.borderedProminent).tint(accent)
            }
            .disabled(vm.exportProgress != nil)
        }
    }
}
