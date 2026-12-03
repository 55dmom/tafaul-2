import SwiftUI
import UIKit
import zlib

// MARK: - v5.3.0 Complete Offline Arabic Tafsirs (QuranEnc.com — 6,236 ayahs each, verbatim & unmodified)

enum TafsirKind: String, CaseIterable, Identifiable {
    case moyassar
    case mokhtasar

    var id: String { rawValue }

    var resourceName: String {
        switch self {
        case .moyassar: return "tafsir_moyassar"
        case .mokhtasar: return "tafsir_mokhtasar"
        }
    }

    var titleKey: String {
        switch self {
        case .moyassar: return "التفسير الميسّر"
        case .mokhtasar: return "المختصر في التفسير"
        }
    }

    var sourceKey: String {
        switch self {
        case .moyassar: return "التفسير الميسّر — مجمع الملك فهد لطباعة المصحف الشريف (QuranEnc.com)"
        case .mokhtasar: return "المختصر في التفسير — مركز تفسير للدراسات القرآنية (QuranEnc.com)"
        }
    }
}

final class TafsirStore {
    private static var cache: [TafsirKind: [Int: [String]]] = [:]
    private static let lock = NSLock()

    static var selected: TafsirKind {
        get { TafsirKind(rawValue: UserDefaults.standard.string(forKey: "tafsir.kind") ?? "") ?? .moyassar }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: "tafsir.kind") }
    }

    private static func gunzip(_ data: Data) -> Data? {
        guard !data.isEmpty else { return nil }
        var stream = z_stream()
        let status = data.withUnsafeBytes { (rawPtr: UnsafeRawBufferPointer) -> Int32 in
            guard let base = rawPtr.bindMemory(to: Bytef.self).baseAddress else { return Z_DATA_ERROR }
            stream.next_in = UnsafeMutablePointer<Bytef>(mutating: base)
            stream.avail_in = uInt(data.count)
            return inflateInit2_(&stream, 15 + 32, ZLIB_VERSION, Int32(MemoryLayout<z_stream>.size))
        }
        guard status == Z_OK else { return nil }
        defer { inflateEnd(&stream) }

        var out = Data(capacity: data.count * 4)
        let chunkSize = 65536
        var buffer = [UInt8](repeating: 0, count: chunkSize)

        var res: Int32 = Z_OK
        data.withUnsafeBytes { rawPtr in
            guard let base = rawPtr.bindMemory(to: Bytef.self).baseAddress else { res = Z_DATA_ERROR; return }
            stream.next_in = UnsafeMutablePointer<Bytef>(mutating: base)
            stream.avail_in = uInt(data.count)
            while res == Z_OK {
                buffer.withUnsafeMutableBytes { outBuf in
                    guard let outBase = outBuf.bindMemory(to: Bytef.self).baseAddress else { res = Z_MEM_ERROR; return }
                    stream.next_out = outBase
                    stream.avail_out = uInt(chunkSize)
                    res = inflate(&stream, Z_NO_FLUSH)
                    let produced = chunkSize - Int(stream.avail_out)
                    if produced > 0 {
                        out.append(outBase, count: produced)
                    }
                }
            }
        }
        return (res == Z_STREAM_END || res == Z_OK) ? out : nil
    }

    private static func load(_ kind: TafsirKind) -> [Int: [String]] {
        lock.lock()
        if let existing = cache[kind] {
            lock.unlock()
            return existing
        }
        lock.unlock()

        guard let url = Bundle.main.url(forResource: kind.resourceName, withExtension: "json.gz"),
              let gz = try? Data(contentsOf: url),
              let raw = gunzip(gz),
              let obj = (try? JSONSerialization.jsonObject(with: raw)) as? [String: [String]] else {
            return [:]
        }
        var parsed: [Int: [String]] = [:]
        parsed.reserveCapacity(114)
        for (k, v) in obj {
            if let s = Int(k) { parsed[s] = v }
        }
        lock.lock()
        cache[kind] = parsed
        lock.unlock()
        return parsed
    }

    static func text(_ kind: TafsirKind, surah: Int, ayah: Int) -> String? {
        guard surah >= 1, surah <= 114, ayah >= 1 else { return nil }
        let map = load(kind)
        guard let arr = map[surah], ayah <= arr.count else { return nil }
        let s = arr[ayah - 1]
        return s.isEmpty ? nil : s
    }

    static func text(_ kind: TafsirKind, globalAyah: Int) -> String? {
        guard globalAyah >= 0, globalAyah < MushafMeta.total else { return nil }
        let (s, a) = MushafData.shared.locate(globalAyah)
        return text(kind, surah: s, ayah: a)
    }

    static func juzOf(_ g: Int) -> Int {
        var res = 1
        for (idx, j) in MushafMeta.juz.enumerated() {
            if MushafData.shared.global(j.s, j.a) <= g { res = idx + 1 } else { break }
        }
        return res
    }
}

struct AyahTafsirItem: Identifiable {
    let id: Int
    var globalAyah: Int { id }
}

struct AyahTafsirSheet: View {
    let startAyah: Int
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss

    @StateObject private var curG: VBox<Int>
    @StateObject private var tab: VBox<Int>
    @StateObject private var copied = VBox<Bool>(false)
    @StateObject private var storyPayload = VBox<StoryCardPayload?>(nil)
    @ObservedObject private var meanings = MeaningStore.shared

    /// kind: which tafsir opens first (the ayah menu offers both); nil = the one the reader used last.
    init(startAyah: Int, kind: TafsirKind? = nil) {
        self.startAyah = max(0, min(MushafMeta.total - 1, startAyah))
        _curG = StateObject(wrappedValue: VBox(max(0, min(MushafMeta.total - 1, startAyah))))
        _tab = StateObject(wrappedValue: VBox<Int>((kind ?? TafsirStore.selected) == .mokhtasar ? 1 : 0))
    }

    var body: some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        let g = curG.v
        let (s, a) = MushafData.shared.locate(g)
        let ayahText = MushafData.shared.split(g).text
        let hasTr = !Lang.isArabic && QuranMeaning.file?.langs[Lang.current.rawValue] != nil
        let activeKind: TafsirKind = tab.v == 1 ? .mokhtasar : .moyassar
        let tafsirText = TafsirStore.text(activeKind, surah: s, ayah: a)

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    // Surah / Ayah header + prev/next navigation
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: L("سورة {0} · الآية {1}", Mushaf.surahName(s), a.ar))
                                .font(.headline.weight(.bold))
                            Text(verbatim: L("ص {0} · الجزء {1}", MushafPages.page(of: g).ar, TafsirStore.juzOf(g).ar))
                                .font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                        HStack(spacing: 8) {
                            Button {
                                if g > 0 { curG.v = g - 1; copied.v = false }
                            } label: {
                                Image(systemName: "chevron.right")
                                    .font(.system(size: 14, weight: .bold))
                                    .frame(width: 34, height: 34)
                                    .background(Color.primary.opacity(0.08), in: Circle())
                            }
                            .disabled(g <= 0)
                            Button {
                                if g < MushafMeta.total - 1 { curG.v = g + 1; copied.v = false }
                            } label: {
                                Image(systemName: "chevron.left")
                                    .font(.system(size: 14, weight: .bold))
                                    .frame(width: 34, height: 34)
                                    .background(Color.primary.opacity(0.08), in: Circle())
                            }
                            .disabled(g >= MushafMeta.total - 1)
                        }
                    }

                    // Uthmani Ayah card
                    Text(verbatim: ayahText + " \u{06DD}" + Mushaf.digits(a))
                        .font(.custom(Mushaf.font, size: 23))
                        .lineSpacing(12)
                        .multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(14)
                        .background(accent.opacity(dark ? 0.14 : 0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(accent.opacity(0.28), lineWidth: 1))
                        .environment(\.layoutDirection, .rightToLeft)

                    // Segmented Tafsir picker
                    HStack(spacing: 4) {
                        segButton(0, L("التفسير الميسّر"), accent: accent)
                        segButton(1, L("المختصر في التفسير"), accent: accent)
                        if hasTr { segButton(2, L("ترجمة المعنى"), accent: accent) }
                    }
                    .padding(4)
                    .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 14, style: .continuous))

                    // Tafsir body
                    VStack(alignment: .leading, spacing: 10) {
                        if tab.v == 2 && hasTr {
                            if case .ok(let d, _)? = meanings.state(s), let m = d[a] {
                                Text(verbatim: m.0)
                                    .font(.system(size: 16))
                                    .lineSpacing(5)
                                    .fixedSize(horizontal: false, vertical: true)
                                if !m.1.isEmpty {
                                    Text(verbatim: m.1).font(.footnote).foregroundStyle(.secondary)
                                }
                                Text(verbatim: "QuranEnc.com").font(.caption).foregroundStyle(.secondary)
                            } else {
                                Text(verbatim: L("جارٍ تحميل ترجمة المعاني…")).font(.subheadline).foregroundStyle(.secondary)
                                    .onAppear { meanings.ensure(s) }
                            }
                        } else {
                            Text(verbatim: tafsirText ?? L("تعذّر تحميل التفسير."))
                                .font(.custom("Amiri-Regular", size: 19))
                                .lineSpacing(9)
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .fixedSize(horizontal: false, vertical: true)
                                .environment(\.layoutDirection, .rightToLeft)
                            Text(verbatim: L(activeKind.sourceKey))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                    .padding(14)
                    .background(Color.primary.opacity(dark ? 0.06 : 0.04), in: RoundedRectangle(cornerRadius: 16, style: .continuous))

                    // Action buttons: Listen, Copy, Story Card
                    HStack(spacing: 8) {
                        if V62.reciteOn {
                            Button {
                                dismiss()
                                RecitePlayer.shared.play(g)
                            } label: {
                                Label(L("استماع"), systemImage: "play.fill")
                                    .font(.subheadline.weight(.semibold))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 11)
                            }
                            .buttonStyle(.bordered)
                        }

                        Button {
                            var full = "﴿\(ayahText)﴾\n[\(Mushaf.surahName(s)): \(a)]"
                            if let tf = tafsirText, !tf.isEmpty {
                                full += "\n\n\(L(activeKind.titleKey)):\n\(tf)"
                            }
                            UIPasteboard.general.string = full
                            copied.v = true
                        } label: {
                            Label(copied.v ? L("تم النسخ") : L("نسخ"), systemImage: copied.v ? "checkmark" : "doc.on.doc")
                                .font(.subheadline.weight(.semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                        }
                        .buttonStyle(.bordered)

                        Button {
                            storyPayload.v = StoryCardPayload.fromAyah(g, kind: activeKind)
                        } label: {
                            Label(L("بطاقة ستوري"), systemImage: "sparkles")
                                .font(.subheadline.weight(.bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(accent)
                    }
                }
                .padding(16)
            }
            .navigationTitle(L("التفسير"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(L("إغلاق")) { dismiss() }
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .sheet(item: $storyPayload.v) { payload in
            StoryCardStudioSheet(payload: payload)
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
    }

    private func segButton(_ idx: Int, _ label: String, accent: Color) -> some View {
        let sel = tab.v == idx
        return Button {
            tab.v = idx
            if idx == 0 { TafsirStore.selected = .moyassar }
            else if idx == 1 { TafsirStore.selected = .mokhtasar }
        } label: {
            Text(verbatim: label)
                .font(.system(size: 13, weight: sel ? .bold : .medium))
                .lineLimit(1).minimumScaleFactor(0.8)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8).padding(.horizontal, 6)
                .foregroundStyle(sel ? Color.white : Color.primary)
                .background(sel ? accent : Color.clear, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
        .buttonStyle(.plain)
    }
}
