import SwiftUI
import CryptoKit
import Foundation

// MARK: - v3.6 المصحف الكامل
// Text: Tanzil Quran Text (Uthmani 1.1), the downloaded file bundled byte-for-byte as quran-uthmani.txt
// (marks, sajdah and rub-el-hizb signs, tatweel before superscript alef — the options of the download).
// Its SHA-256 is checked before anything is shown; a file that does not match is never displayed.
// Translations of meaning: QuranEnc.com, fetched per surah on demand and cached on the device, shown verbatim.

enum Mushaf {
    static let font = "AmiriQuran-Regular"
    static let expectedSHA256 = "7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326"

    /// Arabic-Indic digits whatever the UI language (ayah numbers in the mushaf).
    static func digits(_ n: Int) -> String {
        String(String(n).unicodeScalars.map { Character(Unicode.Scalar($0.value - 48 + 0x0660)!) })
    }
    static func surahName(_ s: Int) -> String {
        let i = MushafMeta.surahs[s - 1]
        return Lang.isArabic ? i.name : i.tname
    }
    static func place(_ g: Int) -> String {
        let (s, a) = MushafData.shared.locate(g)
        return L("سورة {0}، الآية {1}", surahName(s), a.ar)
    }
}

final class MushafData: @unchecked Sendable {
    static let shared = MushafData()
    private(set) var ayat: [String] = []
    private(set) var verified = false
    private(set) var loaded = false
    private let lock = NSLock()

    /// Loads and verifies the bundled Tanzil file once (call off the main thread).
    @discardableResult func load() -> Bool {
        lock.lock(); defer { lock.unlock() }
        if loaded { return verified }
        loaded = true
        guard let url = Bundle.main.url(forResource: "quran-uthmani", withExtension: "txt"),
              let data = try? Data(contentsOf: url) else { return false }
        let hex = SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
        guard hex == Mushaf.expectedSHA256, let text = String(data: data, encoding: .utf8) else { return false }
        var out: [String] = []
        out.reserveCapacity(MushafMeta.total)
        for line in text.split(separator: "\n", omittingEmptySubsequences: true) {
            if line.hasPrefix("#") { continue }
            let p = line.split(separator: "|", maxSplits: 2, omittingEmptySubsequences: false)
            guard p.count == 3, let s = Int(p[0]), let a = Int(p[1]), s >= 1, s <= 114 else { continue }
            // order check: every ayah in sequence
            guard out.count == MushafMeta.surahs[s - 1].start + a - 1 else { return false }
            out.append(String(p[2]))
        }
        guard out.count == MushafMeta.total else { return false }
        ayat = out
        verified = true
        return true
    }

    func global(_ s: Int, _ a: Int) -> Int { MushafMeta.surahs[s - 1].start + a - 1 }

    func locate(_ g: Int) -> (Int, Int) {
        var lo = 0, hi = MushafMeta.surahs.count - 1
        while lo < hi {
            let mid = (lo + hi + 1) / 2
            if MushafMeta.surahs[mid].start <= g { lo = mid } else { hi = mid - 1 }
        }
        return (lo + 1, g - MushafMeta.surahs[lo].start + 1)
    }

    func juzRange(_ j: Int) -> ClosedRange<Int> {
        let st = MushafMeta.juz[j - 1]
        let lo = global(st.s, st.a)
        let hi = j < 30 ? global(MushafMeta.juz[j].s, MushafMeta.juz[j].a) - 1 : MushafMeta.total - 1
        return lo...hi
    }
    func surahRange(_ s: Int) -> ClosedRange<Int> {
        let i = MushafMeta.surahs[s - 1]
        return i.start...(i.start + i.ayas - 1)
    }

    private static let basmalaTail = ["ٱللَّهِ", "ٱلرَّحْمَـٰنِ", "ٱلرَّحِيمِ"]
    /// Tanzil puts the basmala at the start of ayah 1 (surahs 2–114 except 9). It is shown as the surah's
    /// heading line, the remaining characters as ayah 1 — the characters themselves are not changed.
    func split(_ g: Int) -> (basmala: String?, text: String) {
        // v5.0.1 b50: «وضع الحفظ» and «وضع الأطفال» call this without having opened the Mushaf first; in b49 `ayat` was still empty
        // there and ayat[g] trapped (index out of range) → the app closed on the first tap. Load on demand (once, cheap after that)
        // and never index outside the verified text.
        load()
        guard g >= 0, g < ayat.count else { return (nil, "") }
        let t = ayat[g]
        let (s, a) = locate(g)
        guard a == 1, s != 1, s != 9 else { return (nil, t) }
        let w = t.split(separator: " ", maxSplits: 4, omittingEmptySubsequences: false)
        if w.count == 5, w[0] == "بِسْمِ" || w[0] == "بِّسْمِ", Array(w[1...3]).map(String.init) == Self.basmalaTail {
            return (w[0...3].joined(separator: " "), String(w[4]))
        }
        return (nil, t)
    }
}

// MARK: - Search (tolerant of diacritics and of Uthmani spelling)

enum MushafSearch {
    private static var strictA: [String] = [], strictB: [String] = [], loose: [String] = []
    private static let lock = NSLock()

    static func norm(_ s: String, dagger: Bool = true, loose: Bool = false) -> String {
        var out = String.UnicodeScalarView()
        var lastSpace = true
        for u in s.unicodeScalars {
            let v = u.value
            if (0x064B...0x065F).contains(v) || (0x06D6...0x06ED).contains(v) || v == 0x0640
                || (0x08F0...0x08FF).contains(v) || (0x0610...0x061A).contains(v) || v == 0x0621 { continue }
            var c = u
            switch v {
            case 0x0670: if !dagger { continue }; c = "ا"
            case 0x0671, 0x0623, 0x0625, 0x0622, 0x0672, 0x0673: c = "ا"
            case 0x0649, 0x0626, 0x06CC: c = "ي"
            case 0x0629: c = "ه"
            case 0x0624: c = "و"
            case 0x06A9: c = "ك"
            default: break
            }
            if c.properties.isWhitespace {
                if loose || lastSpace { continue }
                out.append(" "); lastSpace = true; continue
            }
            if loose && (c == "ا" || c == "و" || c == "ي") { continue }
            out.append(c); lastSpace = false
        }
        var r = String(out)
        if r.hasSuffix(" ") { r.removeLast() }
        return r
    }

    private static func buildIfNeeded() {
        lock.lock(); defer { lock.unlock() }
        guard strictA.isEmpty else { return }
        let ay = MushafData.shared.ayat
        strictA = ay.map { norm($0) }
        strictB = ay.map { norm($0, dagger: false) }
        loose = ay.map { norm($0, loose: true) }
    }

    /// Global ayah indices: exact-letter matches first, then looser spelling matches.
    static func search(_ q: String) -> [Int] {
        guard MushafData.shared.verified else { return [] }
        let a = norm(q), b = norm(q, dagger: false), l = norm(q, loose: true)
        guard a.unicodeScalars.count >= 2 else { return [] }
        buildIfNeeded()
        var first: [Int] = [], second: [Int] = []
        let useLoose = l.unicodeScalars.count >= 3
        for i in 0..<strictA.count {
            if strictA[i].range(of: a, options: .literal) != nil || strictB[i].range(of: b, options: .literal) != nil {
                first.append(i)
            } else if useLoose, loose[i].range(of: l, options: .literal) != nil {
                second.append(i)
            }
        }
        return first + second
    }
}

// MARK: - Bookmarks and last reading position

final class MushafMarks: ObservableObject {
    static let shared = MushafMarks()
    @Published private(set) var marks: [Int] = UserDefaults.standard.array(forKey: "mushaf.marks") as? [Int] ?? []
    @Published private(set) var last: Int? = UserDefaults.standard.object(forKey: "mushaf.last") as? Int

    func contains(_ g: Int) -> Bool { marks.contains(g) }
    /// v3.8: after a settings restore from the account.
    func reload() {
        marks = (UserDefaults.standard.array(forKey: "mushaf.marks") as? [Int] ?? []).filter { $0 >= 0 && $0 < MushafMeta.total }
        let l = UserDefaults.standard.object(forKey: "mushaf.last") as? Int
        last = (l ?? -1) >= 0 && (l ?? -1) < MushafMeta.total ? l : nil
    }
    func toggle(_ g: Int) {
        if let i = marks.firstIndex(of: g) { marks.remove(at: i) } else { marks.insert(g, at: 0) }
        UserDefaults.standard.set(marks, forKey: "mushaf.marks")
    }
    func remove(at offsets: IndexSet) {
        marks.remove(atOffsets: offsets)
        UserDefaults.standard.set(marks, forKey: "mushaf.marks")
    }
    func setLast(_ g: Int) {
        guard g != last, g >= 0, g < MushafMeta.total else { return }
        last = g
        UserDefaults.standard.set(g, forKey: "mushaf.last")
    }
}

// MARK: - Translations of meaning (QuranEnc, on demand, cached per surah)

@MainActor final class MeaningStore: ObservableObject {
    static let shared = MeaningStore()
    struct Cache: Codable { let v: String; let t: [[String]] }    // [aya, translation, footnotes]
    enum State { case loading, ok([Int: (String, String)], String), failed }
    @Published private(set) var states: [Int: State] = [:]
    private var lang = ""
    private var latest: String?
    private var latestChecked = false

    private struct Row: Decodable { let sura: String; let aya: String; let translation: String; let footnotes: String? }
    private struct Resp: Decodable { let result: [Row] }
    private struct ListItem: Decodable { let key: String; let version: String }
    private struct ListResp: Decodable { let translations: [ListItem] }

    var info: QuranMeaning.LangSet? { QuranMeaning.file?.langs[Lang.current.rawValue] }

    private func resetIfLangChanged() {
        let code = Lang.current.rawValue
        if code != lang { lang = code; states = [:]; latest = nil; latestChecked = false }
    }

    func state(_ s: Int) -> State? { states[s] }

    func ensure(_ s: Int) {
        resetIfLangChanged()
        guard states[s] == nil else { return }
        guard let info else { states[s] = .failed; return }
        if let c = readCache(info.key, s) {
            states[s] = .ok(Self.dict(c), c.v)
            Task { await self.refresh(info, s, cached: c.v) }
            return
        }
        states[s] = .loading
        Task { await self.fetch(info, s) }
    }

    func retry(_ s: Int) { states[s] = nil; ensure(s) }

    private static func dict(_ c: Cache) -> [Int: (String, String)] {
        var d: [Int: (String, String)] = [:]
        for r in c.t where r.count == 3 { if let a = Int(r[0]) { d[a] = (r[1], r[2]) } }
        return d
    }

    private func dir(_ key: String) -> URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return base.appendingPathComponent("quranenc/\(key)", isDirectory: true)
    }
    private func readCache(_ key: String, _ s: Int) -> Cache? {
        guard let d = try? Data(contentsOf: dir(key).appendingPathComponent("\(s).json")) else { return nil }
        return try? JSONDecoder().decode(Cache.self, from: d)
    }
    private func writeCache(_ key: String, _ s: Int, _ c: Cache) {
        let d = dir(key)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        if let data = try? JSONEncoder().encode(c) { try? data.write(to: d.appendingPathComponent("\(s).json"), options: .atomic) }
    }

    /// The version QuranEnc lists now for this translation (once per session), so the cache follows the latest issue.
    private func latestVersion(_ info: QuranMeaning.LangSet) async -> String? {
        if latestChecked { return latest }
        latestChecked = true
        let iso = Lang.current == .zh ? "zh" : Lang.current.rawValue
        guard let url = URL(string: "https://quranenc.com/api/v1/translations/list/\(iso)") else { return nil }
        var req = URLRequest(url: url); req.timeoutInterval = 15
        if let (data, resp) = try? await URLSession.shared.data(for: req), (resp as? HTTPURLResponse)?.statusCode == 200,
           let l = try? JSONDecoder().decode(ListResp.self, from: data) {
            latest = l.translations.first { $0.key == info.key }?.version
        }
        return latest
    }

    private func refresh(_ info: QuranMeaning.LangSet, _ s: Int, cached: String) async {
        if let v = await latestVersion(info), v != cached { await fetch(info, s) }
    }

    private func fetch(_ info: QuranMeaning.LangSet, _ s: Int) async {
        let code = lang
        let version = await latestVersion(info) ?? info.version
        guard let url = URL(string: "https://quranenc.com/api/v1/translation/sura/\(info.key)/\(s)") else { return }
        var req = URLRequest(url: url); req.timeoutInterval = 30
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard (resp as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
            let r = try JSONDecoder().decode(Resp.self, from: data)
            let rows = r.result.filter { Int($0.sura) == s }.map { [$0.aya, $0.translation, $0.footnotes ?? ""] }
            guard rows.count == MushafMeta.surahs[s - 1].ayas else { throw URLError(.cannotParseResponse) }
            let c = Cache(v: version, t: rows)
            writeCache(info.key, s, c)
            if code == lang { states[s] = .ok(Self.dict(c), version) }
        } catch {
            if code == lang, case .loading? = states[s] { states[s] = .failed }
        }
    }
}

// MARK: - Navigation value

struct MushafRange: Hashable {
    enum Kind: Hashable { case surah, juz }
    let kind: Kind
    let n: Int
    var focus: Int? = nil
    var page: Int? = nil          // v4.1 b24: open the paged reader at this page (khatma «ورد اليوم»)
}

// MARK: - Home of the mushaf: surahs · juz · bookmarks · search

/// (This SDK's @State is a macro the cross-compiler has no plugin for; screens keep their state in an ObservableObject.)
final class MushafHomeModel: ObservableObject {
    @Published var section = 0
    @Published var query = ""
    @Published var results: [Int] = []
    @Published var searching = false
    @Published var ready: Bool? = MushafData.shared.loaded ? MushafData.shared.verified : nil
}
/// v4.4: rows' offsets in the iOS 16 reader (block id → minY in the scroll view).
struct MushafTop16Key: PreferenceKey {
    static var defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) { value.merge(nextValue()) { $1 } }
}
final class MushafReaderModel: ObservableObject {
    @Published var pos: Int?
    @Published var jump16: Int?       // v4.4: iOS 16 only — a block to scroll to (iOS 17+ uses scrollPosition)
    @Published var page = 0           // v3.10 b21 paged reader: 1…604, 0 = not placed yet
    @Published var chrome = true      // v3.10 b22: header + page bar shown (tap the page to hide / show); visible on every open
    @Published var ready = MushafData.shared.verified
}

struct MushafHome: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var marks = MushafMarks.shared
    @ObservedObject private var stop = MushafStop.shared            // v4.1 b24 «وقفت هنا»
    @StateObject private var m = MushafHomeModel()

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        Group {
            switch m.ready {
            case .none:
                VStack(spacing: 12) { ProgressView(); Text(L("جارٍ فتح المصحف…")).foregroundStyle(.secondary) }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .some(false):
                VStack(spacing: 12) {
                    Image(systemName: "exclamationmark.shield").font(.largeTitle).foregroundStyle(.red)
                    Text(L("تعذّر التحقق من سلامة نص المصحف، لذلك لا يُعرض.")).multilineTextAlignment(.center)
                }
                .padding().frame(maxWidth: .infinity, maxHeight: .infinity)
            case .some(true):
                list(accent)
            }
        }
        .navigationTitle(Text(L("المصحف")))
        .environment(\.layoutDirection, .rightToLeft)
        .task {
            if m.ready == nil {
                let ok = await Task.detached(priority: .userInitiated) { MushafData.shared.load() }.value
                m.ready = ok
            }
        }
    }

    private func list(_ accent: Color) -> some View {
        List {
            if !m.query.trimmingCharacters(in: .whitespaces).isEmpty {
                searchSection(accent)
            } else {
                // v4.1 b24: «تابع من حيث وقفت» (the single «وقفت هنا» mark) and «ختمتي»
                if let sg = stop.g, let lab = stop.label {
                    Section {
                        Button { open(focus: sg) } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "bookmark.fill").foregroundStyle(.white)
                                    .frame(width: 36, height: 36).background(accent.gradient, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(L("تابع من حيث وقفت")).font(.headline)
                                    Text(verbatim: "(" + lab + ")").font(.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.forward").foregroundStyle(.tertiary)
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .swipeActions { Button(role: .destructive) { stop.clear() } label: { Label(L("حذف"), systemImage: "trash") } }
                    }
                }
                if Remote.shared.flag("show_khatma", true) {
                    Section { KhatmaMushafRow(accent: accent) }
                }
                if let g = marks.last {
                    Section {
                        Button { open(focus: g) } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "book.fill").foregroundStyle(.white)
                                    .frame(width: 36, height: 36).background(accent.gradient, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(L("آخر قراءة")).font(.headline)
                                    Text(verbatim: Mushaf.place(g)).font(.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.forward").foregroundStyle(.tertiary)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                }
                Section {
                    Picker(selection: $m.section) {
                        Text(L("السور")).tag(0)
                        Text(L("الأجزاء")).tag(1)
                        Text(L("العلامات")).tag(2)
                    } label: { EmptyView() }
                    .pickerStyle(.segmented)
                    .listRowBackground(Color.clear)
                }
                switch m.section {
                case 0: surahRows(accent)
                case 1: juzRows(accent)
                default: markRows()
                }
                Section {
                    Text(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."))
                        .font(.footnote).foregroundStyle(.secondary)
                    Link("tanzil.net", destination: URL(string: "https://tanzil.net")!).font(.footnote)
                }
            }
        }
        .searchable(text: $m.query, prompt: Text(L("ابحث في نص القرآن")))
        .task(id: m.query) {
            let q = m.query
            guard !q.trimmingCharacters(in: .whitespaces).isEmpty else { m.results = []; return }
            try? await Task.sleep(nanoseconds: 300_000_000)
            if Task.isCancelled { return }
            m.searching = true
            let r = await Task.detached(priority: .userInitiated) { MushafSearch.search(q) }.value
            if !Task.isCancelled { m.results = r; m.searching = false }
        }
    }

    @ViewBuilder private func searchSection(_ accent: Color) -> some View {
        Section {
            if m.searching && m.results.isEmpty {
                ProgressView()
            } else if m.results.isEmpty {
                Text(L("لا توجد نتائج")).foregroundStyle(.secondary)
            } else {
                ForEach(m.results.prefix(200), id: \.self) { g in
                    Button { open(focus: g) } label: {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(verbatim: Mushaf.place(g)).font(.caption.weight(.bold)).foregroundStyle(accent)
                            Text(verbatim: MushafData.shared.ayat[g])
                                .font(.custom(Mushaf.font, size: 19))
                                .lineLimit(3).lineSpacing(6)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                if m.results.count > 200 {
                    Text(L("تظهر أول {0} نتيجة", 200.ar)).font(.footnote).foregroundStyle(.secondary)
                }
            }
        } header: {
            if !m.results.isEmpty { Text(L("النتائج: {0}", m.results.count.ar)) }
        }
    }

    private func surahRows(_ accent: Color) -> some View {
        Section {
            ForEach(1...114, id: \.self) { s in
                let i = MushafMeta.surahs[s - 1]
                Button { store.path.append(.mushafRead(MushafRange(kind: .surah, n: s))) } label: {
                    HStack(spacing: 12) {
                        Text(verbatim: s.ar).font(.system(size: 13, weight: .bold)).foregroundStyle(accent)
                            .frame(width: 34, height: 34).overlay(Circle().stroke(accent.opacity(0.5), lineWidth: 1.5))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: i.name).font(.custom(Mushaf.font, size: 20))
                            Text(verbatim: (Lang.isArabic ? "" : i.tname + " · ") + (i.medinan ? L("مدنية") : L("مكية")) + " · " + L("آياتها {0}", i.ayas.ar))
                                .font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func juzRows(_ accent: Color) -> some View {
        Section {
            ForEach(1...30, id: \.self) { j in
                let st = MushafMeta.juz[j - 1]
                Button { store.path.append(.mushafRead(MushafRange(kind: .juz, n: j))) } label: {
                    HStack(spacing: 12) {
                        Text(verbatim: j.ar).font(.system(size: 13, weight: .bold)).foregroundStyle(accent)
                            .frame(width: 34, height: 34).overlay(Circle().stroke(accent.opacity(0.5), lineWidth: 1.5))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("الجزء {0}", j.ar)).font(.headline)
                            Text(verbatim: Mushaf.place(MushafData.shared.global(st.s, st.a))).font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder private func markRows() -> some View {
        Section {
            if marks.marks.isEmpty {
                Text(L("لا توجد علامات بعد. اضغط رمز العلامة أثناء القراءة لإضافة علامة.")).foregroundStyle(.secondary)
            }
            ForEach(marks.marks, id: \.self) { g in
                Button { open(focus: g) } label: {
                    VStack(alignment: .leading, spacing: 4) {
                        Label { Text(verbatim: Mushaf.place(g)).font(.subheadline.weight(.bold)) } icon: { Image(systemName: "bookmark.fill").foregroundStyle(.orange) }
                        Text(verbatim: MushafData.shared.ayat[g]).font(.custom(Mushaf.font, size: 17)).lineLimit(2)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            .onDelete { marks.remove(at: $0) }
        }
    }

    private func open(focus g: Int) {
        let (s, _) = MushafData.shared.locate(g)
        store.path.append(.mushafRead(MushafRange(kind: .surah, n: s, focus: g)))
    }
}

// MARK: - Reader

private struct MBlock: Identifiable {
    enum Kind { case header(Int), ayat([Int]) }
    let id: Int
    let kind: Kind
}

struct MushafReader: View {
    let range: MushafRange
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var marks = MushafMarks.shared
    @ObservedObject private var meanings = MeaningStore.shared
    @ObservedObject private var stop = MushafStop.shared            // v4.1 b24 «وقفت هنا»
    @ObservedObject private var khatma = KhatmaStore.shared         // v4.1 b24 «ختمتي»
    @ObservedObject private var player = RecitePlayer.shared        // v5.0 b49 «تلاوة العفاسي»: the ayah being recited is highlighted
    @ObservedObject private var ayahMenu = AyahMenuModel.shared     // v5.4: the ayah tapped (its menu sheet is open)
    @ObservedObject private var colorMarks = AyahColorMarks.shared  // v5.4: colour marks on ayat
    @Environment(\.dynamicTypeSize) private var dts
    @AppStorage("mushaf.size") private var size: Double = 26
    @AppStorage("showTr") private var showTr = true
    @AppStorage("mushaf.paged") private var paged = true       // v3.10 b21: pages like a printed mushaf (default)
    @StateObject private var m = MushafReaderModel()
    @StateObject private var tafsirItem = VBox<AyahTafsirItem?>(nil)
    @StateObject private var showReciters = VBox<Bool>(false)
    @StateObject private var barHidden = VBox<Bool>(false)

    private var data: MushafData { MushafData.shared }
    private var span: ClosedRange<Int> {
        range.kind == .surah ? data.surahRange(range.n) : data.juzRange(range.n)
    }
    private var trOn: Bool { !Lang.isArabic && showTr }

    private func blocks(perAyah: Bool) -> [MBlock] {
        var out: [MBlock] = []
        var chunk: [Int] = []
        var chars = 0
        func flush() { if let f = chunk.first { out.append(MBlock(id: f, kind: .ayat(chunk))) }; chunk = []; chars = 0 }
        for g in span {
            let (s, a) = data.locate(g)
            if a == 1 { flush(); out.append(MBlock(id: -s, kind: .header(s))) }
            if perAyah { out.append(MBlock(id: g, kind: .ayat([g]))); continue }
            let n = data.ayat[g].count
            if !chunk.isEmpty && (chars + n > 420 || chunk.count >= 7) { flush() }
            chunk.append(g); chars += n
        }
        flush()
        return out
    }

    private func firstAyah(_ id: Int?, _ bl: [MBlock]) -> Int? {
        guard let id else { return nil }
        if id >= 0 { return id }
        return data.global(-id, 1)
    }

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        Group {
            if m.ready {
                if paged { pager(accent) } else { reader(accent) }
            } else {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .environment(\.layoutDirection, .rightToLeft)
        .navigationTitle(Text(verbatim: paged && m.page > 0 ? pageTitle(m.page) : title))
        .navigationBarTitleDisplayMode(.inline)
        .safeAreaInset(edge: .bottom, spacing: 0) { if V62.reciteOn { RecitePlayerBar(accent: accent) } }   // v5.0 b49
        .onAppear { if !barHidden.v { barHidden.v = true; store.pushHideTabBar() } }
        .onDisappear {
            if barHidden.v { barHidden.v = false; store.popHideTabBar() }
            if !Self.keepPlaying { player.stop() }; Self.keepPlaying = false
        }
        .sheet(item: $tafsirItem.v) { item in
            AyahTafsirSheet(startAyah: item.globalAyah)
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
        .sheet(isPresented: Binding(get: { showReciters.v }, set: { showReciters.v = $0 })) {
            ReciterPickerSheet()
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
        .sheet(isPresented: Binding(get: { ayahMenu.g != nil }, set: { if !$0 { ayahMenu.g = nil } })) {   // v5.4: tap an ayah
            AyahMenuSheet()
                .environmentObject(theme)
                .environmentObject(store)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
        .task {
            if !m.ready { m.ready = await Task.detached(priority: .userInitiated) { MushafData.shared.load() }.value }
        }
    }

    private var title: String {
        range.kind == .surah ? (Lang.isArabic ? "سورة " + MushafMeta.surahs[range.n - 1].name : Mushaf.surahName(range.n))
                             : L("الجزء {0}", range.n.ar)
    }


    // MARK: v3.10 b21 — paged reader (Madani page boundaries from Tanzil; the text itself unchanged)

    private func pageTitle(_ p: Int) -> String {
        let (s, _) = data.locate(MushafPages.range(p).lowerBound)
        return Lang.isArabic ? "سورة " + MushafMeta.surahs[s - 1].name : Mushaf.surahName(s)
    }
    private func juzOf(_ g: Int) -> Int {
        var j = 1
        for (i, st) in MushafMeta.juz.enumerated() where data.global(st.s, st.a) <= g { j = i + 1 }
        return j
    }
    /// The page split into blocks: a surah header where a surah starts, then its ayat (one block per ayah with a translation).
    private func pageBlocks(_ p: Int, perAyah: Bool) -> [MBlock] {
        var out: [MBlock] = []
        var chunk: [Int] = []
        func flush() { if let f = chunk.first { out.append(MBlock(id: f, kind: .ayat(chunk))) }; chunk = [] }
        for g in MushafPages.range(p) {
            let (s, a) = data.locate(g)
            if a == 1 { flush(); out.append(MBlock(id: -s, kind: .header(s))) }
            if perAyah { out.append(MBlock(id: g, kind: .ayat([g]))); continue }
            chunk.append(g)
        }
        flush()
        return out
    }
    /// v3.10 b22: one Mushaf page laid out at font size fs, for MushafFitPage (no ScrollView: the page is fitted to the screen).
    private func pageContent(_ p: Int, _ accent: Color, _ tr: Bool, _ fs: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: fs * MushafFit.blockSpacing) {
            ForEach(pageBlocks(p, perAyah: tr)) { b in
                switch b.kind {
                case .header(let s): header(s, accent, tr, fs: fs)
                case .ayat(let ids): ayatView(ids, accent, tr, fs: fs)
                }
            }
            if p == MushafPages.count {
                Text(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."))
                    .font(.caption2).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity).padding(.top, 4)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.horizontal, MushafFit.padH).padding(.top, MushafFit.padV).padding(.bottom, MushafFit.padV)
    }
    /// The cache key: page · available size · the user's size (the cap) · translation state · text size setting.
    private func fitKey(_ p: Int, _ sz: CGSize, _ tr: Bool) -> String {
        var k = "\(p)|\(Int(sz.width.rounded()))x\(Int(sz.height.rounded()))|\(Int(size * 2))|\(dts)"
        if tr {
            k += "|\(Lang.current)"
            for s in Set(MushafPages.range(p).map { data.locate($0).0 }).sorted() {
                switch meanings.state(s) { case .ok?: k += "o"; case .failed?: k += "f"; default: k += "l" }
            }
        }
        return k
    }
    private func fittedPage(_ p: Int, _ cur: Int, _ accent: Color, _ tr: Bool) -> some View {
        GeometryReader { geo in
            MushafFitPage(key: fitKey(p, geo.size, tr), avail: geo.size, cap: CGFloat(size),
                          floor: tr ? MushafFit.floorTr : MushafFit.floor, scrollsAtUserSize: tr) { fs in
                pageContent(p, accent, tr, fs)
            }
            // fit the neighbours in the background so a swipe lands on a page that is already measured
            .background {
                if p == cur {
                    ForEach([p - 1, p + 1].filter { $0 >= 1 && $0 <= MushafPages.count }, id: \.self) { q in
                        MushafFitPage(key: fitKey(q, geo.size, tr), avail: geo.size, cap: CGFloat(size),
                                      floor: tr ? MushafFit.floorTr : MushafFit.floor, scrollsAtUserSize: tr, probeOnly: true) { fs in
                            pageContent(q, accent, tr, fs)
                        }
                    }
                }
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if Date().timeIntervalSince(AyahMenuModel.shared.openedAt) < 0.45 { return }   // that tap opened an ayah's menu
            withAnimation(.easeInOut(duration: 0.2)) { m.chrome.toggle() }
        }
    }
    private func pageBar(_ p: Int, _ accent: Color) -> some View {
        let g = MushafPages.range(p).lowerBound
        let (s, _) = data.locate(g)
        return HStack(spacing: 10) {
            Text(verbatim: "سورة " + MushafMeta.surahs[s - 1].name).font(.system(size: 14, weight: .semibold)).lineLimit(1)
            Spacer()
            Text(verbatim: Mushaf.digits(p)).font(.system(size: 15, weight: .heavy)).foregroundStyle(accent)
                .frame(minWidth: 36).padding(.horizontal, 8).padding(.vertical, 3)
                .background(accent.opacity(0.12), in: Capsule())
            Spacer()
            Text(verbatim: L("الجزء {0}", juzOf(g).ar)).font(.system(size: 13, weight: .semibold)).foregroundStyle(.secondary)
        }
        .padding(.horizontal, 18).padding(.vertical, 6)
        .background(.bar)
        .environment(\.layoutDirection, .rightToLeft)
    }

    private func pager(_ accent: Color) -> some View {
        let tr = trOn
        let cur = m.page > 0 ? m.page : (range.page.map { min(max($0, 1), MushafPages.count) }
            ?? MushafPages.page(of: range.focus ?? marks.last.flatMap { span.contains($0) ? $0 : nil } ?? span.lowerBound))
        let first = MushafPages.range(cur).lowerBound
        // v3.10 b22: the page area is exactly the space between the header and the page bar; nothing sits under a bar.
        return VStack(spacing: 0) {
            TabView(selection: Binding(get: { cur }, set: { m.page = $0 })) {
                ForEach(1...MushafPages.count, id: \.self) { p in
                    fittedPage(p, cur, accent, tr).tag(p)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .environment(\.layoutDirection, .rightToLeft)       // page 1 on the right; swiping left→right brings the next page
            if m.chrome {
                pageBar(cur, accent).transition(.opacity)
            } else {
                Text(verbatim: Mushaf.digits(cur)).font(.system(size: 12, weight: .semibold)).foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity).frame(height: 22)
                    .contentShape(Rectangle())
                    .onTapGesture { withAnimation(.easeInOut(duration: 0.2)) { m.chrome = true } }
            }
        }
        .toolbar(m.chrome ? .visible : .hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)                     // like a printed mushaf app: no tab bar while reading pages
        .onChange(of: player.cur) { g in                    // v5.0 b49: the page follows the recitation
            if let g { let p = MushafPages.page(of: g); if p != m.page { withAnimation { m.page = p } } }
        }
        .onAppear {
            if m.page == 0 {
                m.page = cur
                if range.page != nil { marks.setLast(MushafPages.range(cur).lowerBound) }
                else { marks.setLast(range.focus ?? marks.last.flatMap { span.contains($0) ? $0 : nil } ?? span.lowerBound) }
            }
        }
        .onChange16(of: m.page) { old, p in
            // v4.1 b24 «ختمتي»: swiping on to the next page counts the page just left as read
            if old > 0, p == old + 1, khatma.active { khatma.markRead(old) }
            WirdStore.shared.onPage(p, old)          // v5.0 b49 «الورد اليومي»
            let r = MushafPages.range(p)
            if let l = marks.last, r.contains(l) { return }
            marks.setLast(r.lowerBound)
        }
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                if khatma.active, let ks = khatma.status { khatmaMenu(ks, cur) }
                Button {
                    let g = range.focus.flatMap { MushafPages.range(cur).contains($0) ? $0 : nil } ?? stop.g.flatMap { MushafPages.range(cur).contains($0) ? $0 : nil } ?? first
                    tafsirItem.v = AyahTafsirItem(id: g)
                } label: { Label(L("التفسير"), systemImage: "text.book.closed") }
                if V62.reciteOn { listenButton(range.focus.flatMap { MushafPages.range(cur).contains($0) ? $0 : nil } ?? stop.g.flatMap { MushafPages.range(cur).contains($0) ? $0 : nil } ?? first, accent) }
                Button { marks.toggle(first) } label: {
                    Label(marks.contains(first) ? L("إزالة العلامة") : L("إضافة علامة"),
                          systemImage: marks.contains(first) ? "bookmark.fill" : "bookmark")
                }
                viewMenu
            }
        }
    }

    /// v4.1 b24: today's khatma portion and «أتممت ورد اليوم» while reading pages.
    private func khatmaMenu(_ ks: KhatmaStore.Status, _ cur: Int) -> some View {
        Menu {
            if ks.dayIndex < ks.days {
                Text(verbatim: KhatmaStore.dayText(min(max(ks.dayIndex, 0), max(ks.days - 1, 0)), ks.todayPortion))
            }
            if ks.behindDays > 0 { Text(verbatim: KhatmaStore.behindText(ks)) }
            else if ks.todayDone && !ks.notStarted { Text(L("أتممت ورد اليوم ✅")) }
            if !ks.todayDone || ks.notStarted {
                Button { khatma.completeToday() } label: { Label(L("أتممت ورد اليوم"), systemImage: "checkmark.circle") }
            }
            Button { store.path.append(.khatma) } label: { Label(L("ختمتي"), systemImage: "book.circle") }
        } label: {
            Label(L("ختمتي"), systemImage: khatma.isRead(cur) ? "book.circle.fill" : "book.circle")
        }
    }

    private var viewMenu: some View {
        Menu {
            ControlGroup {
                Button { size = max(18, size - 2) } label: { Label(L("تصغير الخط"), systemImage: "textformat.size.smaller") }
                Button { size = min(44, size + 2) } label: { Label(L("تكبير الخط"), systemImage: "textformat.size.larger") }
            }
            Toggle(L("عرض الصفحات"), isOn: $paged)
            if !Lang.isArabic {
                Toggle(L("إظهار الترجمة"), isOn: $showTr)
            }
        } label: { Label(L("حجم الخط"), systemImage: "textformat.size") }
    }

    /// v5.0 b49: set while a screen is pushed on top of the reader (the downloads list), so leaving for it does not stop the recitation.
    static var keepPlaying = false
    /// «استمع» in the top bar: from the ayah at hand (the focus, the «وقفت هنا» ayah on this page, or the page's first ayah).
    private func listenButton(_ from: Int, _ accent: Color) -> some View {
        Menu {
            Button { player.play(from) } label: { Label(L("استمع"), systemImage: "play.fill") }
            Button { showReciters.v = true } label: { Label(L("القارئ: {0}", Recite.currentReciter.shortAr), systemImage: "person.wave.2") }
            Toggle(L("تكرار الآية: يعمل"), isOn: Binding(get: { player.repeatAyah }, set: { player.repeatAyah = $0 }))
            Toggle(L("بعد السورة: التالية"), isOn: Binding(get: { player.continueNext }, set: { player.continueNext = $0 }))
            Button { Self.keepPlaying = true; store.path.append(.reciteDownloads) } label: { Label(L("تلاوات القرّاء"), systemImage: "icloud.and.arrow.down") }
        } label: { Label(Recite.currentReciter.shortAr, systemImage: player.cur != nil ? "headphones.circle.fill" : "headphones") }
        primaryAction: { if player.cur != nil { player.toggle() } else { player.play(from) } }
    }

    private func reader(_ accent: Color) -> some View {
        let tr = trOn
        let bl = blocks(perAyah: tr)
        let current = firstAyah(m.pos, bl) ?? range.focus ?? span.lowerBound
        return Group {
            if #available(iOS 17.0, *) {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 16) {
                        ForEach(bl) { b in
                            switch b.kind {
                            case .header(let s): header(s, accent, tr).id(b.id)
                            case .ayat(let ids): ayatView(ids, accent, tr).id(b.id)
                            }
                        }
                        footer(accent)
                    }
                    .scrollTargetLayout()
                    .padding(.horizontal, 16).padding(.vertical, 12)
                }
                .scrollPosition(id: $m.pos, anchor: .top)
            } else {
                reader16(bl, accent, tr)
            }
        }
        .onChange16(of: m.pos) { _, p in if let g = firstAyah(p, bl) { marks.setLast(g) } }
        .onChange(of: player.cur) { g in                    // v5.0 b49: the scroll follows the recitation
            guard let g, let b = bl.last(where: { $0.id >= 0 && $0.id <= g }), b.id != m.pos else { return }
            if #available(iOS 17.0, *) { withAnimation { m.pos = b.id } } else { m.jump16 = b.id }
        }
        .task(id: [tr ? 1 : 0, range.n, range.kind == .surah ? 0 : 1, range.focus ?? -1]) {
            m.pos = nil
            let target = range.focus ?? marks.last.flatMap { span.contains($0) ? $0 : nil }
            if let f = target, let b = bl.last(where: { $0.id >= 0 && $0.id <= f }) {
                try? await Task.sleep(nanoseconds: 120_000_000)
                m.pos = b.id
                if #unavailable(iOS 17.0) { m.jump16 = b.id }     // v4.4: iOS 16 scrolls through ScrollViewReader
            }
            marks.setLast(target ?? span.lowerBound)
        }
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { tafsirItem.v = AyahTafsirItem(id: current) } label: { Label(L("التفسير"), systemImage: "text.book.closed") }
                if V62.reciteOn { listenButton(current, accent) }
                Button { marks.toggle(current) } label: {
                    Label(marks.contains(current) ? L("إزالة العلامة") : L("إضافة علامة"),
                          systemImage: marks.contains(current) ? "bookmark.fill" : "bookmark")
                }
                Menu {
                    ControlGroup {
                        Button { size = max(18, size - 2) } label: { Label(L("تصغير الخط"), systemImage: "textformat.size.smaller") }
                        Button { size = min(44, size + 2) } label: { Label(L("تكبير الخط"), systemImage: "textformat.size.larger") }
                    }
                    Toggle(L("عرض الصفحات"), isOn: $paged)
                    if !Lang.isArabic {
                        Toggle(L("إظهار الترجمة"), isOn: $showTr)
                    }
                } label: { Label(L("حجم الخط"), systemImage: "textformat.size") }
            }
        }
    }

    /// v4.4 (iOS 16): scrollTargetLayout/scrollPosition are iOS 17. The same rows in a ScrollViewReader; the block at the
    /// top of the screen (each row reports its offset) is written to m.pos like scrollPosition does, and m.jump16 scrolls
    /// to a block (opening at the focus / «آخر موضع»).
    private func reader16(_ bl: [MBlock], _ accent: Color, _ tr: Bool) -> some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 16) {
                    ForEach(bl) { b in
                        Group {
                            switch b.kind {
                            case .header(let s): header(s, accent, tr)
                            case .ayat(let ids): ayatView(ids, accent, tr)
                            }
                        }
                        .id(b.id)
                        .background(GeometryReader { g in
                            Color.clear.preference(key: MushafTop16Key.self, value: [b.id: g.frame(in: .named("mushaf16")).minY])
                        })
                    }
                    footer(accent)
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
            }
            .coordinateSpace(name: "mushaf16")
            .onPreferenceChange(MushafTop16Key.self) { d in
                // the last block whose top has reached the top edge; before any has, the first one shown
                let top = d.filter { $0.value <= 1 }.max(by: { $0.value < $1.value })?.key ?? d.min(by: { $0.value < $1.value })?.key
                if let top, m.jump16 == nil, top != m.pos { m.pos = top }
            }
            .onChange(of: m.jump16) { j in
                guard let j else { return }
                proxy.scrollTo(j, anchor: .top)
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { m.jump16 = nil }
            }
        }
    }

    /// v5.4: the ayah-end sign is Tafaul's own badge (khatam star + number) placed inline after each ayah, instead of the font's
    /// U+06DD ornament. The ayah text itself is untouched. filled = the «وقفت هنا» ayah or the ayah whose menu is open.
    private func ayahBadge(_ g: Int, _ z: CGFloat, _ accent: Color, filled: Bool, stopped: Bool) -> Text {
        let a = data.locate(g).1
        let dark = scheme == .dark
        let img = TafaulBadge.image(a, side: z * 0.95, ring: UIColor(accent), ink: TafaulInk.inkUI(dark), filled: filled)
        var b = Text(Image(uiImage: img)).baselineOffset(-z * 0.15)
        if stopped, #available(iOS 18.0, *) { b = b.customAttribute(StopMarkAttr()) }
        return Text(verbatim: "\u{00A0}") + b + Text(verbatim: " ")
    }

    /// One ayah as a run of the page's Text: its characters (with the recitation / selection / colour highlight and a link that
    /// the ayah menu catches), then its badge.
    private func ayahRun(_ g: Int, _ accent: Color, _ z: CGFloat) -> Text {
        var t = AttributedString(data.split(g).text)
        let selected = ayahMenu.g == g
        if g == player.cur && !player.inBasmala { t.backgroundColor = accent.opacity(0.30) }
        else if selected { t.backgroundColor = accent.opacity(0.24) }
        else if g == range.focus { t.backgroundColor = accent.opacity(0.18) }
        else if let c = colorMarks.color(g) { t.backgroundColor = c.opacity(0.30) }
        t.link = URL(string: "tafaul-ayah://\(g)")
        let stopped = stop.g == g
        return Text(t) + ayahBadge(g, z, accent, filled: stopped || selected, stopped: stopped)
    }

    private func arabicText(_ ids: [Int], _ accent: Color, _ z: CGFloat) -> Text {
        var t = Text(verbatim: "")
        for g in ids { t = t + ayahRun(g, accent, z) }
        return t
    }
    /// «الآية ٢٥٥ — اللَّهُ لَا إِلَـٰهَ…» (the first words, characters unchanged) for the «وقفت هنا» list.
    private func stopLabel(_ g: Int) -> String {
        let a = data.locate(g).1
        let w = data.split(g).text.split(separator: " ")
        return L("الآية {0}", a.ar) + " — " + w.prefix(3).joined(separator: " ") + (w.count > 3 ? "…" : "")
    }

    /// fs: v3.10 b22 page mode (the fitted size, tighter line spacing); nil = the scrolling reader at the user's size.
    @ViewBuilder private func ayatView(_ ids: [Int], _ accent: Color, _ tr: Bool, fs: CGFloat? = nil) -> some View {
        let (s, a0) = data.locate(ids[0])
        let z = fs ?? CGFloat(size)
        VStack(alignment: .leading, spacing: 8) {
            arabicText(ids, accent, z)
                .font(.custom(Mushaf.font, size: z))
                .lineSpacing(z * (fs == nil ? 0.45 : MushafFit.lineSpacing))
                .multilineTextAlignment(.leading)
                .modifier(StopMarkMod(on: stop.g.map { ids.contains($0) } ?? false, tint: accent, em: z))
                .tint(Color.primary)                                    // the ayah links keep the text colour
                .environment(\.openURL, OpenURLAction { url in         // v5.4: a tap on an ayah opens its menu
                    let raw = url.absoluteString
                    guard raw.hasPrefix("tafaul-ayah://"), let g = Int(raw.dropFirst("tafaul-ayah://".count)),
                          g >= 0, g < MushafMeta.total else { return .systemAction }
                    AyahMenuModel.shared.open(g)
                    return .handled
                })
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
            if tr { meaning(s, a0, z) }
        }
        .contentShape(Rectangle())
        .contextMenu {
            // v4.1 b24 «وقفت هنا»: a long press lists this block's ayat (the whole page's in page view)
            if ids.count == 1 {
                Button { stop.set(ids[0]) } label: { Label(L("وقفت هنا"), systemImage: "bookmark.circle") }
            } else {
                Menu {
                    ForEach(ids, id: \.self) { g in
                        Button { stop.set(g) } label: { Text(verbatim: stopLabel(g)) }
                    }
                } label: { Label(L("وقفت هنا"), systemImage: "bookmark.circle") }
            }
            if let sg = stop.g, ids.contains(sg) {
                Button(role: .destructive) { stop.clear() } label: { Label(L("إزالة «وقفت هنا»"), systemImage: "bookmark.slash") }
            }
            if V62.reciteOn {                       // v5.0 b49
                if ids.count == 1 {
                    Button { player.play(ids[0]) } label: { Label(L("استمع"), systemImage: "play.circle") }
                } else {
                    Menu {
                        ForEach(ids, id: \.self) { g in Button { player.play(g) } label: { Text(verbatim: stopLabel(g)) } }
                    } label: { Label(L("استمع"), systemImage: "play.circle") }
                }
            }
            if ids.count == 1 {
                Button { tafsirItem.v = AyahTafsirItem(id: ids[0]) } label: { Label(L("التفسير"), systemImage: "text.book.closed") }
                Button { store.storyCard = StoryCardPayload.fromAyah(ids[0]) } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
            } else {
                Menu {
                    ForEach(ids, id: \.self) { g in
                        Button { tafsirItem.v = AyahTafsirItem(id: g) } label: { Text(verbatim: stopLabel(g)) }
                    }
                } label: { Label(L("التفسير"), systemImage: "text.book.closed") }
                Menu {
                    ForEach(ids, id: \.self) { g in
                        Button { store.storyCard = StoryCardPayload.fromAyah(g) } label: { Text(verbatim: stopLabel(g)) }
                    }
                } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
            }
            if V62.on("hifz_enabled") {
                Button { store.path.append(.hifz(-MushafPages.page(of: ids[0]))) } label: { Label(L("وضع الحفظ لهذه الآيات"), systemImage: "brain") }
            }
            Divider()
            ForEach(ids, id: \.self) { g in
                let a = data.locate(g).1
                Button { marks.toggle(g) } label: {
                    Label(marks.contains(g) ? L("إزالة العلامة عند الآية {0}", a.ar) : L("علامة عند الآية {0}", a.ar),
                          systemImage: marks.contains(g) ? "bookmark.slash" : "bookmark")
                }
            }
            Divider()
            Button(role: .cancel) {} label: { Label(L("إلغاء"), systemImage: "xmark") }
        }
        .onAppear { if tr { meanings.ensure(s) } }
    }

    @ViewBuilder private func meaning(_ s: Int, _ a: Int, _ size: CGFloat) -> some View {
        if case .ok(let d, _)? = meanings.state(s), let m = d[a] {
            VStack(alignment: .leading, spacing: 4) {
                Text(verbatim: "(\(Lang.latinDigits(String(a)))) " + m.0)
                    .font(.system(size: max(15, size * 0.62)))
                    .fixedSize(horizontal: false, vertical: true)
                if !m.1.isEmpty {
                    Text(verbatim: m.1).font(.system(size: max(12, size * 0.48))).foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.layoutDirection, Lang.direction)
        }
    }

    /// fs: v3.10 b22 page mode — the title, basmala and spacing follow the fitted size; nil = the scrolling reader.
    private func header(_ s: Int, _ accent: Color, _ tr: Bool, fs: CGFloat? = nil) -> some View {
        let i = MushafMeta.surahs[s - 1]
        let basmala = data.split(data.global(s, 1)).basmala
        let z = fs ?? CGFloat(size)
        let dark = scheme == .dark
        let bh: CGFloat = fs.map { min(44, max(30, $0 * 2.3)) } ?? 58          // v5.4: Tafaul's banner replaces the plain frame
        let bf: CGFloat = max(13, bh * 0.40)                                     // the name fits inside the cartouche, marks included
        return VStack(spacing: fs.map { $0 * 0.25 } ?? 10) {
            VStack(spacing: fs == nil ? 6 : 2) {
                TafaulSurahBanner(title: "سورة " + i.name, accent: accent, gold: TafaulInk.gold(dark), ink: TafaulInk.ink(dark),
                                  h: bh, fontSize: bf)
                Text(verbatim: (Lang.isArabic ? "" : i.tname + " · ") + (i.medinan ? L("مدنية") : L("مكية")) + " · " + L("آياتها {0}", i.ayas.ar))
                    .font(.caption.weight(.semibold)).foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity)
            if let b = basmala {
                Text(verbatim: b).font(.custom(Mushaf.font, size: z)).frame(maxWidth: .infinity)
            }
            if tr { meaningHeader(s) }
        }
        .onAppear { if tr { meanings.ensure(s) } }
    }

    @ViewBuilder private func meaningHeader(_ s: Int) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Label(L("ترجمة معاني القرآن الكريم"), systemImage: "character.book.closed")
                .font(.system(size: 12, weight: .bold)).opacity(0.75)
            switch meanings.state(s) {
            case .ok(_, let v)?:
                ApproxNote()
                if let info = meanings.info {
                    Text(verbatim: info.title + " · v" + v + " · QuranEnc.com").font(.system(size: 11, weight: .semibold)).opacity(0.6)
                }
            case .failed?:
                Text(L("تعذّر تحميل ترجمة المعاني الآن، فيظهر النص العربي فقط.")).font(.footnote).foregroundStyle(.secondary)
                Button(L("إعادة المحاولة")) { meanings.retry(s) }.font(.footnote.weight(.semibold))
            default:
                HStack(spacing: 8) { ProgressView(); Text(L("جارٍ تحميل ترجمة المعاني…")).font(.footnote).foregroundStyle(.secondary) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .environment(\.layoutDirection, Lang.direction)
    }

    private func footer(_ accent: Color) -> some View {
        VStack(spacing: 12) {
            if range.kind == .surah {
                HStack {
                    if range.n > 1 {
                        Button { go(range.n - 1) } label: { Label(L("السورة السابقة"), systemImage: "chevron.backward") }
                    }
                    Spacer()
                    if range.n < 114 {
                        Button { go(range.n + 1) } label: { Label(L("السورة التالية"), systemImage: "chevron.forward") }
                    }
                }
                .font(.subheadline.weight(.semibold)).foregroundStyle(accent)
            }
            Text(L("نص المصحف من مشروع تنزيل (tanzil.net) بالرسم العثماني، منقول دون أي تغيير."))
                .font(.caption2).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
        .padding(.top, 20)
        .frame(maxWidth: .infinity)
    }

    private func go(_ s: Int) {
        guard !store.path.isEmpty else { return }
        store.path[store.path.count - 1] = .mushafRead(MushafRange(kind: .surah, n: s))
    }
}
