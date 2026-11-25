import SwiftUI

/// v3.5: translation of the meaning of the Qur'anic passages, shown under the Arabic (never instead of it)
/// when the app language is not Arabic. Source: QuranEnc.com — published translations, re-published verbatim
/// under QuranEnc's terms (no change, translator + version + source named). Hadith, adhkar, duas and poetry
/// have no translation in the app: they stay in their original Arabic.
enum QuranMeaning {
    struct Ayah: Decodable { let t: String; let f: String? }
    struct LangSet: Decodable { let title: String; let key: String; let version: String; let url: String; let ayat: [String: Ayah] }
    struct Item: Decodable { let ayat: [String]; let partial: Bool }
    struct File: Decodable { let items: [String: Item]; let langs: [String: LangSet] }

    static let file: File? = {
        guard let u = Bundle.main.url(forResource: "quran_meanings", withExtension: "json"),
              let d = try? Data(contentsOf: u) else { return nil }
        return try? JSONDecoder().decode(File.self, from: d)
    }()

    struct Shown { let lines: [(ref: String, text: String, note: String?)]; let partial: Bool; let set: LangSet }

    static func shown(_ id: String) -> Shown? {
        guard Tr.enabled, let f = file, let item = f.items[id], let set = f.langs[Lang.current.rawValue] else { return nil }
        let lines = item.ayat.compactMap { k -> (ref: String, text: String, note: String?)? in
            guard let a = set.ayat[k] else { return nil }
            return (k, a.t, a.f)
        }
        return lines.isEmpty ? nil : Shown(lines: lines, partial: item.partial, set: set)
    }
}

extension View {
    /// Arabic religious text keeps right-to-left alignment inside a left-to-right layout.
    func arabicText() -> some View { environment(\.layoutDirection, .rightToLeft) }
}

struct QuranMeaningView: View {
    let id: String
    var body: some View {
        if let m = QuranMeaning.shown(id) {
            VStack(alignment: .leading, spacing: 6) {
                Label(L("ترجمة معاني القرآن الكريم"), systemImage: "character.book.closed")
                    .font(.system(size: 12, weight: .bold)).opacity(0.75)
                ApproxNote()
                ForEach(Array(m.lines.enumerated()), id: \.offset) { _, l in
                    VStack(alignment: .leading, spacing: 3) {
                        Text(verbatim: "(\(Lang.latinDigits(l.ref))) " + l.text)
                            .font(.system(size: 16, weight: .regular))
                            .fixedSize(horizontal: false, vertical: true)
                        if let n = l.note, !n.isEmpty {
                            Text(verbatim: n).font(.system(size: 12)).opacity(0.65).fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }
                if m.partial {
                    Text(verbatim: L("النص العربي أعلاه جزء من الآية، والترجمة لمعنى الآية كاملة."))
                        .font(.system(size: 11, weight: .medium)).opacity(0.6)
                }
                Text(verbatim: m.set.title + " · v" + m.set.version + " · QuranEnc.com")
                    .font(.system(size: 11, weight: .semibold)).opacity(0.55)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }
}

/// v3.5 (his decision, Oct 22 10:04 PM): adhkar, duas, hadith and poetry get an approximate translation of the
/// meaning in the app language — always under the Arabic original, after a red line saying it is approximate and
/// that the Arabic is the reference. Tables: <code>.lproj/Content.strings, keyed by item id
/// (adhkar JSON id, "p<phrase id>", "t<tasbeeh index>", "<id>#m" evening wording, "<id>#r" virtue line).
enum Tr {
    static var enabled: Bool {
        !Lang.isArabic && (UserDefaults.standard.object(forKey: "showTr") as? Bool ?? true)
    }
    private static var tables: [String: [String: String]] = [:]
    private static let lock = NSLock()
    /// v3.9: translations that came with published adhkar/duas (id → language → text)
    static var extra: [String: [String: String]] = [:]
    static func text(_ key: String) -> String? {
        guard enabled else { return nil }
        let code = Lang.current.rawValue
        if let m = extra[key] { return m[code] }
        lock.lock(); defer { lock.unlock() }
        if tables[code] == nil {
            let url = Bundle.main.bundleURL.appendingPathComponent("\(code).lproj/Content.strings")
            tables[code] = (NSDictionary(contentsOf: url) as? [String: String]) ?? [:]
        }
        return tables[code]?[key]
    }
}

/// Red line between the Arabic and any translation.
struct ApproxNote: View {
    var body: some View {
        Text(verbatim: L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"))
            .font(.system(size: 11, weight: .bold)).foregroundStyle(.red)
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// Approximate translation of an adhkar / dua / hadith / verse text (nothing in Arabic or when turned off).
struct TranslationBlock: View {
    let key: String
    var size: CGFloat = 15
    var center = false
    var body: some View {
        if let t = Tr.text(key) {
            VStack(alignment: center ? .center : .leading, spacing: 4) {
                ApproxNote()
                Text(verbatim: t)
                    .font(.system(size: size, weight: .regular))
                    .multilineTextAlignment(center ? .center : .leading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity, alignment: center ? .center : .leading)
        }
    }
}
