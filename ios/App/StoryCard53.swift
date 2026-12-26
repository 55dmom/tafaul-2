import SwiftUI
import UIKit
import Photos

/// Saving to Photos the safe way (b73): ask add-only permission first, save through
/// PHPhotoLibrary, and report failure with a message instead of the old
/// UIImageWriteToSavedPhotosAlbum(nil completion) which claimed «تم الحفظ» blindly
/// and could take the app down when permission/state was not what it assumed.
enum PhotoSaver {
    static func saveImage(_ img: UIImage, done: @escaping @MainActor (Bool, String?) -> Void) {
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { st in
            guard st == .authorized || st == .limited else {
                Task { @MainActor in done(false, L("اسمح لتفاؤل بإضافة الصور من الإعدادات، ثم جرّب مرة ثانية.")) }; return
            }
            PHPhotoLibrary.shared().performChanges({
                PHAssetChangeRequest.creationRequestForAsset(from: img)
            }) { ok, _ in
                Task { @MainActor in done(ok, ok ? nil : L("تعذّر الحفظ في الصور")) }
            }
        }
    }
    static func saveVideo(_ url: URL, done: @escaping @MainActor (Bool, String?) -> Void) {
        guard FileManager.default.fileExists(atPath: url.path) else {
            Task { @MainActor in done(false, L("تعذّر الحفظ في الصور")) }; return
        }
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { st in
            guard st == .authorized || st == .limited else {
                Task { @MainActor in done(false, L("اسمح لتفاؤل بإضافة الصور من الإعدادات، ثم جرّب مرة ثانية.")) }; return
            }
            PHPhotoLibrary.shared().performChanges({
                PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: url)
            }) { ok, _ in
                Task { @MainActor in done(ok, ok ? nil : L("تعذّر الحفظ في الصور")) }
            }
        }
    }
}

/// Which lazy list picker is open (b73: replaces giant SwiftUI Menus of up to 286 ayat
/// built on every render, which could hang/kill the studio on entry).
struct StoryPicker: Identifiable {
    enum Kind { case surah, ayah, multiTo, rangeFrom, rangeTo }
    let kind: Kind
    var id: String { String(describing: kind) }
}

// MARK: - v5.3.0 Story-Ready Share Card Studio (9:16 Story & 1:1 Square, 4 Tafaul themes)

enum StoryTheme: String, CaseIterable, Identifiable {
    case goldenNight = "golden_night"
    case emerald = "emerald"
    case warmSand = "warm_sand"
    case sereneDawn = "serene_dawn"
    case video = "quran_video"          // v5.4: «الستوري القرآني المتحرك 🎬» — moving scene behind a transparent card

    var id: String { rawValue }

    var titleKey: String {
        switch self {
        case .goldenNight: return "ليل ذهبي"
        case .emerald: return "أخضر زمردي"
        case .warmSand: return "رمل دافئ"
        case .sereneDawn: return "فجر هادئ"
        case .video: return "الستوري القرآني المتحرك 🎬"
        }
    }

    var bgColors: [Color] {
        switch self {
        case .goldenNight: return [Color(storyHex: 0x0A0F18), Color(storyHex: 0x141E2E), Color(storyHex: 0x080C14)]
        case .emerald: return [Color(storyHex: 0x06211B), Color(storyHex: 0x0D3B31), Color(storyHex: 0x051813)]
        case .warmSand: return [Color(storyHex: 0xF8F1E3), Color(storyHex: 0xEEE2CC), Color(storyHex: 0xF5EBDA)]
        case .sereneDawn: return [Color(storyHex: 0x18192C), Color(storyHex: 0x2E2747), Color(storyHex: 0x4B334E)]
        case .video: return [Color(storyHex: 0x0A0F18), Color(storyHex: 0x1B2A3F), Color(storyHex: 0x080C14)]
        }
    }

    var accent: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xE8C16E)
        case .emerald: return Color(storyHex: 0xE5C97B)
        case .warmSand: return Color(storyHex: 0x9A6E2A)
        case .sereneDawn: return Color(storyHex: 0xF2D28B)
        case .video: return Color(storyHex: 0xE8C16E)
        }
    }

    var textPrimary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xFAF6EE)
        case .emerald: return Color(storyHex: 0xF7FBF9)
        case .warmSand: return Color(storyHex: 0x1F1912)
        case .sereneDawn: return .white
        case .video: return .white
        }
    }

    var textSecondary: Color {
        switch self {
        case .goldenNight: return Color(storyHex: 0xDED3BE).opacity(0.85)
        case .emerald: return Color(storyHex: 0xD0E2DA).opacity(0.85)
        case .warmSand: return Color(storyHex: 0x5B4B36).opacity(0.85)
        case .sereneDawn: return Color(storyHex: 0xE6DDF0).opacity(0.88)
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
            badge: L("سورة {0}", Mushaf.surahName(s)),
            text: "﴿\(txt)﴾",
            reference: L("الآية {0}", a.ar),
            subtitle: nil,
            isQuran: true,
            tafsirSnippet: snippet,
            tafsirLabel: L(kind.titleKey),
            ayah: g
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

    /// Home verse/dhikr card share: same studio as the Qur'an story (background, font, colours).
    static func fromPhrase(_ p: Phrase) -> StoryCardPayload {
        let body = (p.prefix.map { $0 + " " } ?? "") + p.text
        return StoryCardPayload(
            badge: p.typeTitle,
            text: body,
            reference: p.sourceLine,
            subtitle: nil,
            isQuran: false,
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
    var font: AppFont = .amiri         // studio font choice (Qur'an text keeps the Mushaf font)
    var dim: Double = 0                // v5.4 video theme: dim over the moving scene
    var transparent = false            // v5.4 video theme: no background (the scene shows through)
    /// Video layers: 0 = full card, 1 = static frame/background only, 2 = ayah text only, 3 = tafsir only.
    /// The frame stays on screen for the whole video; only the ayah words change between ayat.
    var layerMode: Int = 0
    /// Word-by-word reveal: only the first N words of the body are visible (nil = all).
    var visibleWords: Int? = nil

    private var bodyAttributed: AttributedString {
        var out = AttributedString(payload.text)
        guard let n = visibleWords else { return out }
        // Colour unrevealed words clear while keeping the exact same layout.
        var word = 0
        var idx = out.startIndex
        while idx < out.endIndex {
            var end = idx
            while end < out.endIndex, out.characters[end] != " ", out.characters[end] != "\n" {
                end = out.characters.index(after: end)
            }
            if end > idx {
                if word >= n { out[idx..<end].foregroundColor = Color.clear }
                word += 1
            }
            idx = end
            while idx < out.endIndex, out.characters[idx] == " " || out.characters[idx] == "\n" {
                idx = out.characters.index(after: idx)
            }
        }
        return out
    }

    private var bodyFontSize: CGFloat {
        let n = payload.text.count
        let showTaf = includeTafsir && (payload.tafsirSnippet?.isEmpty == false)
        if aspect == .square {
            if n > 1400 { return 9 }
            if n > 900 { return 10.5 }
            if n > 600 { return 11.5 }
            if n > 280 { return 13 }
            if n > 180 { return 15 }
            if n > 100 { return showTaf ? 15.5 : 17.5 }
            return showTaf ? 18 : 21
        } else {
            if n > 1800 { return 10.5 }
            if n > 1200 { return 12 }
            if n > 900 { return 13.5 }
            if n > 600 { return 14.5 }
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
            // 1. Multi-stop gradient background (static frame layer only)
            if layerMode == 2 || layerMode == 3 {
                Color.clear
            } else if transparent {
                // light dim + a soft vignette so the ayah stays clear over the moving scene
                Color.black.opacity(dim)
                LinearGradient(colors: [Color.black.opacity(0.28), .clear, Color.black.opacity(0.34)], startPoint: .top, endPoint: .bottom)
            } else {
                LinearGradient(colors: theme.bgColors, startPoint: .topLeading, endPoint: .bottomTrailing)
            }

            // 2. Soft top ambient radial glow
            RadialGradient(
                colors: [theme.accent.opacity(theme == .warmSand ? 0.14 : 0.22), Color.clear],
                center: UnitPoint(x: 0.5, y: 0.22),
                startRadius: 10,
                endRadius: sz.width * 0.72
            )
            .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

            // 3. Double ornamental geometric frame
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .strokeBorder(theme.accent.opacity(0.42), lineWidth: 1.0)
                .padding(16)
                .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .strokeBorder(theme.accent.opacity(0.20), lineWidth: 0.6)
                .padding(21)
                .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

            // Corner diamond accents
            VStack {
                HStack { diamond; Spacer(); diamond }
                Spacer()
                HStack { diamond; Spacer(); diamond }
            }
            .padding(25)
            .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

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
                    .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

                ornamentDivider.opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

                Spacer(minLength: 4)

                VStack(spacing: aspect == .story ? 10 : 6) {
                    if let sub = payload.subtitle, !sub.isEmpty {
                        Text(verbatim: sub)
                            .font(.custom("Tajawal-Bold", size: 11))
                            .foregroundStyle(theme.accent)
                            .multilineTextAlignment(.center)
                            .environment(\.layoutDirection, .rightToLeft)
                            .opacity(layerMode == 1 || layerMode == 3 ? 0 : 1)
                    }

                    Text(bodyAttributed)
                        .font(payload.isQuran
                              ? .custom(Mushaf.font, size: bodyFontSize)
                              : font.font(bodyFontSize, bold: false))
                        .foregroundStyle(theme.textPrimary)
                        .lineSpacing(payload.isQuran ? bodyFontSize * 0.48 : bodyFontSize * 0.36)
                        .multilineTextAlignment(.center)
                        .minimumScaleFactor(0.65)
                        .environment(\.layoutDirection, .rightToLeft)
                        .opacity(layerMode == 1 || layerMode == 3 ? 0 : 1)

                    Text(verbatim: payload.reference)
                        .font(.custom("Tajawal-Bold", size: 11))
                        .foregroundStyle(theme.accent)
                        .multilineTextAlignment(.center)
                        .padding(.top, 2)
                        .opacity(layerMode == 1 || layerMode == 3 ? 0 : 1)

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
                        .opacity(layerMode == 1 || layerMode == 2 ? 0 : 1)
                    }
                }
                .padding(.horizontal, 30)

                Spacer(minLength: 4)

                ornamentDivider.opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)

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
                .opacity(layerMode == 2 || layerMode == 3 ? 0 : 1)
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
    static func render(payload: StoryCardPayload, theme: StoryTheme, aspect: StoryAspect, includeTafsir: Bool, font: AppFont = .amiri) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: theme, aspect: aspect, includeTafsir: includeTafsir, font: font)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        return renderer.uiImage
    }

    /// v5.4: the card alone on a transparent background (dim included) — laid over the moving scene in the exported video.
    @MainActor
    static func renderOverlay(payload: StoryCardPayload, aspect: StoryAspect, includeTafsir: Bool, dim: Double, font: AppFont = .amiri, scale: CGFloat = 3.0, layerMode: Int = 0, visibleWords: Int? = nil) -> UIImage? {
        let view = StoryCardGraphic(payload: payload, theme: .video, aspect: aspect, includeTafsir: includeTafsir, font: font, dim: dim, transparent: true, layerMode: layerMode, visibleWords: visibleWords)
        let renderer = ImageRenderer(content: view)
        renderer.scale = scale   // match the export render size exactly (no upscale blur)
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
    @StateObject private var storyFont = VBox<AppFont>(AppFont(rawValue: UserDefaults.standard.string(forKey: "story.font") ?? "") ?? .amiri)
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
    @StateObject private var saveError = VBox<String?>(nil)
    @StateObject private var picker = VBox<StoryPicker?>(nil)

    init(payload: StoryCardPayload) {
        _cur = StateObject(wrappedValue: VBox(payload))
        _includeTafsir = StateObject(wrappedValue: VBox(payload.tafsirSnippet != nil))
        if let g = payload.ayah {
            let a = MushafData.shared.locate(g).1
            _rangeFrom = StateObject(wrappedValue: VBox(a))
            _rangeTo = StateObject(wrappedValue: VBox(a))
        }
    }

    var body: some View {
        let dark = scheme == .dark
        // b73 white elegant base; b78 (Marco): studio colours follow the app theme + light/dark.
        let accent = ThemeStore.shared.palette.accent(dark: dark)
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // Studio header: white and elegant (Marco b73)
                    HStack(spacing: 10) {
                        Image(systemName: "sparkles")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(accent)
                            .frame(width: 42, height: 42)
                            .background(accent.opacity(0.10), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: L("الستوري القرآني")).font(.headline.weight(.bold)).foregroundStyle(.primary)
                            Text(verbatim: L("بطاقة مشاركة مرتبة للآية والتلاوة")).font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(14)
                    .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.08), lineWidth: 1))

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

                    // Tafsir + echo sit directly under the ستوري/مربع row (Marco's order)
                    if payload.tafsirSnippet != nil {
                        Toggle(isOn: Binding(get: { includeTafsir.v }, set: { includeTafsir.v = $0; saved.v = false })) {
                            Label(L("تضمين التفسير في البطاقة"), systemImage: "text.book.closed")
                                .font(.subheadline.weight(.semibold))
                        }
                        .tint(accent)
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .background(accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(accent.opacity(0.25), lineWidth: 1))
                    }
                    if payload.ayah != nil {
                        Toggle(isOn: Binding(get: { vm.echo }, set: { vm.echo = $0; saved.v = false })) {
                            VStack(alignment: .leading, spacing: 2) {
                                Label(L("صدى صوت القارئ"), systemImage: "waveform")
                                    .font(.subheadline.weight(.semibold))
                                Text(verbatim: L("صدى خفيف على التلاوة في فيديو الستوري"))
                                    .font(.caption2).foregroundStyle(.secondary)
                            }
                        }
                        .tint(accent)
                        .padding(.horizontal, 14).padding(.vertical, 10)
                        .background(accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(accent.opacity(0.25), lineWidth: 1))
                    }

                    ayahNavigator(accent)
                    multiSection(accent)

                    // Live scaled preview
                    let previewScale: CGFloat = aspect.v == .story ? 0.52 : 0.72
                    let sz = aspect.v.size
                    if selectedTheme.v == .video {
                        StoryVideoPreview(vm: vm, payload: payload, aspect: aspect.v, includeTafsir: includeTafsir.v)
                    } else {
                    StoryCardGraphic(
                        payload: staticPayload,
                        theme: selectedTheme.v,
                        aspect: aspect.v,
                        includeTafsir: includeTafsir.v,
                        font: storyFont.v
                    )
                    .scaleEffect(previewScale)
                    .frame(width: sz.width * previewScale, height: sz.height * previewScale)
                    .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.15), lineWidth: 1))
                    .shadow(color: .black.opacity(0.22), radius: 12, y: 6)
                    }

                    // 4 theme swatches
                    HStack(spacing: 8) {
                        ForEach(StoryTheme.allCases) { th in
                            let sel = selectedTheme.v == th
                            Button {
                                selectedTheme.v = th; saved.v = false
                                if th == .video { vm.loadScenes(); vm.ensureAudio(payload.ayah) } else { vm.preview.stop() }
                            } label: {
                                VStack(spacing: 6) {
                                    Circle()
                                        .fill(LinearGradient(colors: [th.bgColors[0], th.bgColors[1], th.accent], startPoint: .topLeading, endPoint: .bottomTrailing))
                                        .frame(width: 28, height: 28)
                                        .overlay(Circle().strokeBorder(th.accent, lineWidth: 1.6))
                                    Text(verbatim: L(th.titleKey))
                                        .font(.system(size: 11, weight: sel ? .bold : .medium))
                                        .lineLimit(th == .video ? 3 : 1).minimumScaleFactor(0.7)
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

                    // Font choice (background = theme above; font applies to dhikr/hadith/poetry text)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(AppFont.allCases) { f in
                                let sel = storyFont.v == f
                                Button {
                                    storyFont.v = f; vm.font = f; saved.v = false
                                    UserDefaults.standard.set(f.rawValue, forKey: "story.font")
                                } label: {
                                    Text(verbatim: f.title)
                                        .font(f.font(14))
                                        .padding(.horizontal, 12).padding(.vertical, 8)
                                        .foregroundStyle(sel ? Color.white : Color.primary)
                                        .background(sel ? accent : Color.primary.opacity(0.06), in: Capsule())
                                        .overlay(Capsule().strokeBorder(sel ? accent : Color.primary.opacity(0.12), lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 2)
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
                            if let img = StoryCardRenderer.render(payload: staticPayload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v, font: storyFont.v) {
                                PhotoSaver.saveImage(img) { ok, msg in saved.v = ok; saveError.v = msg }
                            } else {
                                saveError.v = L("تعذّر تجهيز البطاقة.")
                            }
                        } label: {
                            Label(saved.v ? L("تم الحفظ") : L("حفظ بالصور"), systemImage: saved.v ? "checkmark" : "square.and.arrow.down")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                        }
                        .buttonStyle(.bordered)

                        Button {
                            if let img = StoryCardRenderer.render(payload: staticPayload, theme: selectedTheme.v, aspect: aspect.v, includeTafsir: includeTafsir.v, font: storyFont.v) {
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
                .padding(16)
            }
            .background {
                ZStack {
                    Color(.systemBackground)
                    LinearGradient(colors: [accent.opacity(dark ? 0.20 : 0.12), Color.clear],
                                   startPoint: .top, endPoint: .center)
                }.ignoresSafeArea()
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
                                  onSave: { PhotoSaver.saveVideo(f.url) { ok, msg in saved.v = ok; saveError.v = msg } },
                                  onShare: { previewFile.v = nil; later { videoShare.v = StoryShareFile(url: f.url) } },
                                  saved: saved.v)
        }
        .sheet(item: $videoShare.v) { f in
            ActivityView(items: [f.url]).presentationDetents([.medium, .large]).ignoresSafeArea()
        }
        .sheet(isPresented: $showPromo.v) {
            AppPromoSheet().environmentObject(themeStore)
        }
        .sheet(item: $picker.v) { p in pickerSheet(p, accent: accent) }
        .alert(L("تعذّر الحفظ في الصور"), isPresented: Binding(get: { saveError.v != nil }, set: { if !$0 { saveError.v = nil } })) {
            Button(L("الإعدادات")) {
                if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
            }
            Button(L("إغلاق"), role: .cancel) {}
        } message: { Text(verbatim: saveError.v ?? "") }
        .onDisappear { vm.preview.stop() }
    }

    private func go(_ g: Int) {
        guard g >= 0, g < MushafMeta.total else { return }
        let p = StoryCardPayload.fromAyah(g)
        cur.v = p
        includeTafsir.v = p.tafsirSnippet != nil
        saved.v = false
        let (_, na) = MushafData.shared.locate(g)
        // Navigating ayat must not wipe a chosen multi range (1-7 used to collapse to one ayah).
        if multi.v { applyRange() } else { rangeFrom.v = na; rangeTo.v = na }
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
                    Button { picker.v = StoryPicker(kind: .surah) } label: { chip(L("سورة {0}", Mushaf.surahName(s)), accent) }
                        .buttonStyle(.plain)
                    Button { picker.v = StoryPicker(kind: .ayah) } label: { chip(L("الآية {0}", a.ar), accent) }
                        .buttonStyle(.plain)
                }
            }
        }
    }

    private func later(_ work: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: work) }

    /// Static card with several ayat stacked in order (same selection as the video).
    private var staticPayload: StoryCardPayload {
        guard multi.v, !sel.v.isEmpty, let g0 = sel.v.first?.payload.ayah else { return payload }
        let nums = sel.v.compactMap { $0.payload.ayah.map { MushafData.shared.locate($0).1 } }
        // Each ayah on its own line, stacked one under another, with its number.
        let body = sel.v.map { it -> String in
            let n = it.payload.ayah.map { MushafData.shared.locate($0).1 } ?? 0
            return it.payload.text + " ۝" + n.ar
        }.joined(separator: "\n")
        let ref = sel.v.count > 1
            ? L("من الآية {0} إلى الآية {1}", (nums.min() ?? 1).ar, (nums.max() ?? 1).ar)
            : payload.reference
        return StoryCardPayload(badge: payload.badge, text: body,
            reference: ref,
            subtitle: nil, isQuran: true, tafsirSnippet: nil, tafsirLabel: nil, ayah: g0)
    }
    private var staticTooLong: Bool { multi.v && sel.v.count > 1 && staticPayload.text.count > 1400 }

    /// What goes into the video: the picked list (multi mode) or just the current ayah / card (default).
    private var items: [StoryVideoModel.Item] {
        if multi.v {
            // Export exactly the chosen from/to range, even if the list went stale:
            // rebuild when the list does not match the range (the 7-ayat video used to end after one).
            if let g = payload.ayah {
                let (s, _) = MushafData.shared.locate(g)
                let count = MushafMeta.surahs[s - 1].ayas
                let lo = min(max(rangeFrom.v, 1), count)
                let hi = min(max(rangeTo.v, lo < count ? lo + 1 : lo), count)
                let want = (lo...hi).map { MushafData.shared.global(s, $0) }
                let have = sel.v.compactMap { $0.payload.ayah }
                // Pure: never mutate @State while computing (that could loop/crash the studio).
                if have != want {
                    return want.map { StoryVideoModel.Item(payload: StoryCardPayload.fromAyah($0)) }
                }
            }
            if !sel.v.isEmpty { return sel.v }
        }
        return [StoryVideoModel.Item(payload: payload)]
    }

    /// Choosing «from / to» applies at once: the list, the still preview and the
    /// exported image/video all show exactly that range, stacked in order.
    private func applyRange() {
        guard let g = payload.ayah else { return }
        let (s, _) = MushafData.shared.locate(g)
        let count = MushafMeta.surahs[s - 1].ayas
        let lo = min(max(rangeFrom.v, 1), count)
        let hi = min(max(rangeTo.v, lo < count ? lo + 1 : lo), count)
        rangeFrom.v = lo; rangeTo.v = hi   // «إلى» always after «من» (51 → 52…end)
        let manual = Dictionary(sel.v.compactMap { it in it.payload.ayah.map { ($0, it.manualSeconds) } },
                                uniquingKeysWith: { first, _ in first })
        var items: [StoryVideoModel.Item] = []
        var skipped = 0
        for n in lo...hi {
            if items.count >= StoryVideoModel.maxItems { skipped += 1; continue }
            let gg = MushafData.shared.global(s, n)
            var it = StoryVideoModel.Item(payload: StoryCardPayload.fromAyah(gg))
            it.manualSeconds = manual[gg] ?? nil
            items.append(it)
        }
        sel.v = items
        saved.v = false
        multiNote.v = skipped > 0 ? L("الحد الأقصى {0} آية؛ لم تُضف {1} آية.", String(StoryVideoModel.maxItems), String(skipped)) : nil
        vm.ensureAudio(payload.ayah)
    }

    /// v5.4: optional list of several ayat — add a range, reorder, remove, set the time of each; a single ayah stays the default.
    @ViewBuilder private func multiSection(_ accent: Color) -> some View {
        if let g = payload.ayah {
            let (s, _) = MushafData.shared.locate(g)
            let count = MushafMeta.surahs[s - 1].ayas
            VStack(alignment: .leading, spacing: 10) {
                // Always-present button (not an optional toggle): pressing it lists the
                // ayat remaining in this surah; picking one applies the range at once.
                let curA = MushafData.shared.locate(g).1
                Button { picker.v = StoryPicker(kind: .multiTo) } label: {
                    HStack(spacing: 8) {
                        Label(L("عدة آيات في ستوري واحد"), systemImage: "list.number")
                            .font(.subheadline.weight(.semibold))
                        Spacer(minLength: 4)
                        if multi.v {
                            Text(verbatim: L("من {0} إلى {1}", rangeFrom.v.ar, rangeTo.v.ar))
                                .font(.caption.weight(.bold))
                        }
                        Image(systemName: "chevron.up.chevron.down").font(.system(size: 11, weight: .bold))
                    }
                    .foregroundStyle(curA < count ? Color.white : Color.secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, 14).padding(.vertical, 11)
                    .background(curA < count ? accent : Color.primary.opacity(0.08),
                                in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                }
                .disabled(curA >= count)
                if curA >= count {
                    Text(verbatim: L("هذه آخر آية في السورة.")).font(.caption2).foregroundStyle(.secondary)
                }
                if multi.v {
                    HStack(spacing: 8) {
                        Button { picker.v = StoryPicker(kind: .rangeFrom) } label: { chip(L("من آية {0}", min(rangeFrom.v, count).ar), accent) }
                            .buttonStyle(.plain)
                        // «إلى» starts after «من»: from 51 the choices are 52…end of surah only.
                        Button { picker.v = StoryPicker(kind: .rangeTo) } label: { chip(L("إلى آية {0}", min(max(rangeTo.v, min(rangeFrom.v, count) < count ? min(rangeFrom.v, count) + 1 : count), count).ar), accent) }
                            .buttonStyle(.plain)
                    }
                    Button {
                        multi.v = false; sel.v = []; saved.v = false
                        rangeFrom.v = curA; rangeTo.v = curA
                    } label: {
                        Label(L("آية واحدة فقط"), systemImage: "xmark.circle").font(.footnote.weight(.semibold))
                    }
                    .buttonStyle(.bordered).tint(accent)
                    if let n = multiNote.v { Text(verbatim: n).font(.caption).foregroundStyle(.orange) }
                    if staticTooLong { Text(verbatim: L("النطاق طويل على بطاقة صورة واحدة؛ قلّل الآيات ليبقى الخط مقروءاً.")).font(.caption).foregroundStyle(.orange) }
                    ForEach(Array(sel.v.enumerated()), id: \.element.payload.id) { i, it in
                        multiRow(i, it, accent)
                    }
                    Text(verbatim: L("في الفيديو تظهر كل آية كاملة مع تلاوتها وتختفي عند انتهائها، وفي الصورة الثابتة تترتب الآيات فوق بعضها. التوقيت تلقائي متزامن مع نطق القارئ."))
                        .font(.caption2).foregroundStyle(.secondary)
                }
            }
            .padding(14)
            .background(accent.opacity(0.07), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(accent.opacity(0.28), lineWidth: 1))
        }
    }

    private func multiRow(_ i: Int, _ it: StoryVideoModel.Item, _ accent: Color) -> some View {
        HStack(spacing: 6) {
            Text(verbatim: "\(i + 1)").font(.caption.weight(.bold)).foregroundStyle(accent).frame(width: 20)
            Text(verbatim: it.payload.reference).font(.system(size: 12.5, weight: .medium)).lineLimit(1).minimumScaleFactor(0.7)
            Spacer(minLength: 4)
            Button { if i > 0 { sel.v.swapAt(i, i - 1); saved.v = false } } label: { Image(systemName: "arrow.up") }.disabled(i == 0)
            Button { if i < sel.v.count - 1 { sel.v.swapAt(i, i + 1); saved.v = false } } label: { Image(systemName: "arrow.down") }.disabled(i >= sel.v.count - 1)
            Button(role: .destructive) { sel.v.remove(at: i); saved.v = false } label: { Image(systemName: "trash") }
        }
        .font(.system(size: 14))
        .buttonStyle(.borderless)
        .padding(.vertical, 2)
    }

    /// Lazy list picker (b73): a List only builds visible rows, unlike a Menu of
    /// hundreds of ayat rebuilt on every render of the studio.
    @ViewBuilder private func pickerSheet(_ p: StoryPicker, accent: Color) -> some View {
        let g = payload.ayah ?? 0
        let (s, curA) = MushafData.shared.locate(g)
        let count = MushafMeta.surahs[s - 1].ayas
        NavigationStack {
            List {
                switch p.kind {
                case .surah:
                    ForEach(1...114, id: \.self) { n in
                        Button { picker.v = nil; go(MushafMeta.surahs[n - 1].start) } label: {
                            HStack { Text(verbatim: Mushaf.surahName(n)).foregroundStyle(.primary); Spacer()
                                if n == s { Image(systemName: "checkmark").foregroundStyle(accent) } }
                        }
                    }
                case .ayah:
                    ForEach(1...count, id: \.self) { n in
                        Button { picker.v = nil; go(MushafData.shared.global(s, n)) } label: {
                            HStack { Text(verbatim: n.ar).foregroundStyle(.primary); Spacer()
                                if n == curA { Image(systemName: "checkmark").foregroundStyle(accent) } }
                        }
                    }
                case .multiTo:
                    if curA < count {
                        ForEach(Array((curA + 1)...count), id: \.self) { n in
                            Button { picker.v = nil; rangeFrom.v = curA; rangeTo.v = n; multi.v = true; applyRange() } label: {
                                Text(verbatim: L("إلى آية {0}", n.ar)).foregroundStyle(.primary)
                            }
                        }
                    }
                case .rangeFrom:
                    ForEach(1...count, id: \.self) { n in
                        Button { picker.v = nil; rangeFrom.v = n; if rangeTo.v <= n { rangeTo.v = min(n + 1, count) }; applyRange() } label: {
                            HStack { Text(verbatim: n.ar).foregroundStyle(.primary); Spacer()
                                if n == rangeFrom.v { Image(systemName: "checkmark").foregroundStyle(accent) } }
                        }
                    }
                case .rangeTo:
                    let lo = min(rangeFrom.v, count)
                    ForEach(Array((lo < count ? lo + 1 : count)...count), id: \.self) { n in
                        Button { picker.v = nil; rangeTo.v = n; applyRange() } label: {
                            HStack { Text(verbatim: n.ar).foregroundStyle(.primary); Spacer()
                                if n == rangeTo.v { Image(systemName: "checkmark").foregroundStyle(accent) } }
                        }
                    }
                }
            }
            .navigationTitle(p.kind == .surah ? L("سورة {0}", Mushaf.surahName(s)) : L("عدة آيات في ستوري واحد"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { picker.v = nil } } }
        }
        .environment(\.layoutDirection, Lang.direction)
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
                            PhotoSaver.saveVideo(u) { ok, msg in saved.v = ok; saveError.v = msg }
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
