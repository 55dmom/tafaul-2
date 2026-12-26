import SwiftUI
import UIKit
import PhotosUI

// MARK: - v5.3.0 b72 «خلفية الرئيسية»: a backgrounds library in Settings.
// Animated = the app's own moving-background scenes (TsbMedia: bundled + server manifest,
// downloaded on demand, muted loop, pauses in background). Static = the same scenes' posters
// plus built-in Islamic/nature gradient presets (generated, no size) and the user's own photo.
// A blur slider + a readability veil keep cards/text clear over any background.

final class HomeBgStore: ObservableObject {
    static let shared = HomeBgStore()
    enum Mode: String { case none, animated, still, custom }
    @Published var mode: Mode { didSet { UserDefaults.standard.set(mode.rawValue, forKey: "homebg.mode") } }
    @Published var sceneID: String { didSet { UserDefaults.standard.set(sceneID, forKey: "homebg.scene") } }
    @Published var preset: String { didSet { UserDefaults.standard.set(preset, forKey: "homebg.preset") } }
    @Published var blur: Double { didSet { UserDefaults.standard.set(blur, forKey: "homebg.blur") } }
    @Published var customTick = 0

    private init() {
        mode = Mode(rawValue: UserDefaults.standard.string(forKey: "homebg.mode") ?? "") ?? .none
        sceneID = UserDefaults.standard.string(forKey: "homebg.scene") ?? ""
        preset = UserDefaults.standard.string(forKey: "homebg.preset") ?? ""
        blur = UserDefaults.standard.object(forKey: "homebg.blur") as? Double ?? 12
    }

    static var customURL: URL {
        let d = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d.appendingPathComponent("homebg_custom.jpg")
    }
    var customImage: UIImage? {
        _ = customTick
        return UIImage(contentsOfFile: Self.customURL.path)
    }
    func setCustom(_ img: UIImage) {
        if let d = img.jpegData(compressionQuality: 0.85) {
            try? d.write(to: Self.customURL, options: .atomic)
        }
        customTick += 1
        mode = .custom
    }

    /// Built-in static presets (generated gradients — Islamic & nature tones, zero size).
    static let presets: [(id: String, titleKey: String, colors: [Color])] = [
        ("emerald", "زمردي إسلامي", [Color(red: 0.02, green: 0.35, blue: 0.28), Color(red: 0.05, green: 0.55, blue: 0.42), Color(red: 0.75, green: 0.62, blue: 0.30)]),
        ("night", "ليل ونجوم", [Color(red: 0.03, green: 0.05, blue: 0.16), Color(red: 0.08, green: 0.14, blue: 0.34), Color(red: 0.20, green: 0.30, blue: 0.52)]),
        ("dawn", "فجر وردي", [Color(red: 0.98, green: 0.72, blue: 0.55), Color(red: 0.96, green: 0.55, blue: 0.62), Color(red: 0.55, green: 0.45, blue: 0.75)]),
        ("sea", "بحر هادئ", [Color(red: 0.05, green: 0.35, blue: 0.55), Color(red: 0.10, green: 0.60, blue: 0.70), Color(red: 0.65, green: 0.88, blue: 0.85)]),
        ("forest", "غابة خضراء", [Color(red: 0.05, green: 0.28, blue: 0.14), Color(red: 0.16, green: 0.48, blue: 0.24), Color(red: 0.55, green: 0.75, blue: 0.40)]),
        ("desert", "رمال ذهبية", [Color(red: 0.85, green: 0.62, blue: 0.32), Color(red: 0.95, green: 0.78, blue: 0.48), Color(red: 0.98, green: 0.90, blue: 0.70)]),
        ("sky", "سماء صافية", [Color(red: 0.35, green: 0.62, blue: 0.92), Color(red: 0.62, green: 0.82, blue: 0.98), Color(red: 0.92, green: 0.97, blue: 1.0)]),
        ("lavender", "خزامى", [Color(red: 0.42, green: 0.32, blue: 0.68), Color(red: 0.65, green: 0.52, blue: 0.88), Color(red: 0.88, green: 0.80, blue: 0.98)]),
        ("rose", "وردي ناعم", [Color(red: 0.96, green: 0.70, blue: 0.78), Color(red: 0.98, green: 0.84, blue: 0.88), Color(red: 1.0, green: 0.95, blue: 0.96)]),
        ("slate", "رمادي هادئ", [Color(red: 0.22, green: 0.26, blue: 0.32), Color(red: 0.42, green: 0.48, blue: 0.56), Color(red: 0.72, green: 0.78, blue: 0.84)]),
    ]
}

/// The home background itself (under the cards). Falls back to the themed background when off.
struct HomeBackgroundView: View {
    @ObservedObject private var bg = HomeBgStore.shared
    @Environment(\.colorScheme) private var scheme
    var category: Category = .adhkar

    var body: some View {
        ZStack {
            ThemedBackground(category: category)
            content
                .blur(radius: bg.blur)
                .scaleEffect(1.08)   // hide blurred edges
            // readability veil: cards and text stay clear over any background
            (scheme == .dark ? Color.black : Color.white).opacity(bg.mode == .none ? 0 : 0.38)
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }

    @ViewBuilder private var content: some View {
        switch bg.mode {
        case .none:
            Color.clear
        case .custom:
            if let img = bg.customImage {
                Image(uiImage: img).resizable().scaledToFill()
            }
        case .still:
            if let p = HomeBgStore.presets.first(where: { $0.id == bg.preset }) {
                LinearGradient(colors: p.colors, startPoint: .topLeading, endPoint: .bottomTrailing)
            } else if let scene = TsbMedia.list().first(where: { $0.id == bg.sceneID }),
                      let poster = TsbMedia.shown(scene).poster,
                      let img = UIImage(contentsOfFile: poster.path) {
                Image(uiImage: img).resizable().scaledToFill()
            }
        case .animated:
            if let scene = TsbMedia.list().first(where: { $0.id == bg.sceneID }), TsbMedia.ready(scene) {
                TsbVideo(url: TsbMedia.shown(scene).video) {}
            } else if let scene = TsbMedia.list().first(where: { $0.id == bg.sceneID }),
                      let poster = TsbMedia.shown(scene).poster,
                      let img = UIImage(contentsOfFile: poster.path) {
                Image(uiImage: img).resizable().scaledToFill()
            }
        }
    }
}

// MARK: - Library (Settings)

struct HomeBgLibraryView: View {
    @ObservedObject private var bg = HomeBgStore.shared
    @StateObject private var scenes = VBox<[TsbMedia.Bg]>(TsbMedia.list())
    @StateObject private var note = VBox<String?>(nil)
    @State private var photoItem: PhotosPickerItem? = nil

    private let cols = [GridItem(.adaptive(minimum: 96), spacing: 10)]

    var body: some View {
        List {
            Section {
                Button {
                    bg.mode = .none
                } label: {
                    HStack {
                        Label(L("الخلفية الافتراضية"), systemImage: "paintpalette")
                        Spacer()
                        if bg.mode == .none { Image(systemName: "checkmark").foregroundStyle(.tint) }
                    }
                }
                .foregroundStyle(.primary)
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        Text(L("درجة التغبيش")).font(.subheadline)
                        Spacer()
                        Text(verbatim: "\(Int(bg.blur).ar)").font(.subheadline.monospacedDigit()).foregroundStyle(.secondary)
                    }
                    Slider(value: $bg.blur, in: 0...30, step: 1)
                    Text(L("التغبيش يبقي البطاقات والنصوص واضحة فوق الخلفية."))
                        .font(.caption).foregroundStyle(.secondary)
                }
                if let n = note.v {
                    Text(verbatim: n).font(.caption).foregroundStyle(.orange)
                }
            } header: { Text(L("خلفية الرئيسية")) }

            Section(L("خلفيات متحركة")) {
                LazyVGrid(columns: cols, spacing: 10) {
                    ForEach(scenes.v, id: \.id) { s in
                        sceneCell(s, animated: true)
                    }
                }
                .padding(.vertical, 4)
                Text(L("خفيفة وصامتة، وتتوقف في الخلفية حتى لا تستنزف البطارية. تُحمَّل عند اختيارها."))
                    .font(.caption).foregroundStyle(.secondary)
            }

            Section(L("خلفيات ثابتة")) {
                LazyVGrid(columns: cols, spacing: 10) {
                    ForEach(HomeBgStore.presets, id: \.id) { p in
                        Button {
                            bg.preset = p.id; bg.mode = .still; note.v = nil
                        } label: {
                            cell(title: L(p.titleKey), selected: bg.mode == .still && bg.preset == p.id) {
                                LinearGradient(colors: p.colors, startPoint: .topLeading, endPoint: .bottomTrailing)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                    ForEach(scenes.v, id: \.id) { s in
                        sceneCell(s, animated: false)
                    }
                }
                .padding(.vertical, 4)
            }

            Section(L("من صوري")) {
                PhotosPicker(selection: $photoItem, matching: .images) {
                    Label(L("اختر صورة من مكتبة الصور"), systemImage: "photo.on.rectangle")
                }
                if bg.mode == .custom, let img = bg.customImage {
                    HStack(spacing: 10) {
                        Image(uiImage: img).resizable().scaledToFill()
                            .frame(width: 54, height: 72)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        Text(L("صورتك هي خلفية الرئيسية الآن")).font(.subheadline)
                        Spacer()
                        Image(systemName: "checkmark").foregroundStyle(.tint)
                    }
                }
            }
        }
        .navigationTitle(L("خلفية الرئيسية"))
        .navigationBarTitleDisplayMode(.inline)
        .environment(\.layoutDirection, Lang.direction)
        .onAppear {
            TsbMedia.refresh { list in if !list.isEmpty { scenes.v = list } }
        }
        .onChange(of: photoItem) { item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self),
                   let img = UIImage(data: data) {
                    await MainActor.run { bg.setCustom(img); note.v = nil }
                }
            }
        }
    }

    private func sceneCell(_ s: TsbMedia.Bg, animated: Bool) -> some View {
        let selected = bg.sceneID == s.id && bg.mode == (animated ? .animated : .still) && bg.preset.isEmpty || (bg.sceneID == s.id && bg.mode == (animated ? .animated : .still))
        return Button {
            bg.sceneID = s.id
            bg.preset = ""
            bg.mode = animated ? .animated : .still
            if !TsbMedia.ready(s) {
                note.v = L("جارٍ تحميل الخلفية…")
                if let poster = s.poster { TsbMedia.fetch(poster) { _ in } }
                TsbMedia.fetch(s.lite ?? s.video) { url in
                    note.v = url == nil ? L("تعذّر تحميل الخلفية. تحقق من الاتصال.") : nil
                    bg.objectWillChange.send()
                }
            } else {
                note.v = nil
            }
        } label: {
            cell(title: s.title, selected: selected) {
                ZStack {
                    Color.black.opacity(0.85)
                    if let poster = TsbMedia.shown(s).poster, let img = UIImage(contentsOfFile: poster.path) {
                        Image(uiImage: img).resizable().scaledToFill()
                    }
                    Image(systemName: animated ? "play.circle.fill" : "photo.fill")
                        .font(.title3).foregroundStyle(.white.opacity(0.9))
                        .shadow(radius: 4)
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func cell<Content: View>(title: String, selected: Bool, @ViewBuilder content: () -> Content) -> some View {
        VStack(spacing: 5) {
            content()
                .frame(height: 96)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(selected ? Color.accentColor : Color.primary.opacity(0.12),
                                  lineWidth: selected ? 2.5 : 1))
            Text(verbatim: title).font(.caption.weight(selected ? .bold : .regular))
                .lineLimit(1).foregroundStyle(.primary)
        }
    }
}
