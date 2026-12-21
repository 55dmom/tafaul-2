import SwiftUI
import AVFAudio     // AVAudioPlayer / AVAudioSession live in AVFAudio (already linked); AVFoundation itself is not linked

// v5.0 b49 / v5.3.0 b56 «تلاوات القرّاء»: per-ayah recordings for 10 verified reciters via Islamic Network / EveryAyah.
// Default reciter: Sheikh Mishary Alafasy (ar.alafasy) with 794 bundled offline AAC ayahs (al-Fatiha, al-Kahf, Ya-Sin,
// al-Mulk, Juz Amma). Every other surah & reciter downloads per surah into Application Support/recite for offline listening.
// Source and terms: Licenses/Recitation-Alafasy.txt.
enum V62 {
    static func on(_ k: String) -> Bool { Remote.shared.flag(k, true) }
    static var reciteOn: Bool { on("recite_enabled") }
    /// Home tiles of 5.0 follow their feature switch as well as show_<tile>.
    static func tileOn(_ id: String) -> Bool {
        switch id {
        case "wird": return on("wird_enabled")
        case "hifz": return on("hifz_enabled")
        case "kids": return on("kids_enabled")
        case "dal": return on("dal_enabled")
        default: return true
        }
    }
}

/// No @State in this build (the SDK's State macro has no plugin here): view state lives in a small observable box.
final class VBox<T>: ObservableObject { @Published var v: T; init(_ v: T) { self.v = v } }

struct Reciter: Identifiable, Equatable {
    let id: String
    let nameAr: String
    let shortAr: String
    let bitrate: Int
    let hasBundled: Bool
    var partial: Bool = false        // only some surahs, as whole-surah files (Abdulrahman Mossad)
}

enum Recite {
    static let defaultReciterId = "ar.alafasy"

    static let allReciters: [Reciter] = [
        Reciter(id: "ar.alafasy", nameAr: "مشاري راشد العفاسي", shortAr: "مشاري العفاسي", bitrate: 64, hasBundled: true),
        Reciter(id: "ar.husary", nameAr: "محمود خليل الحصري", shortAr: "محمود الحصري", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.mahermuaiqly", nameAr: "ماهر المعيقلي", shortAr: "ماهر المعيقلي", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.abdurrahmaansudais", nameAr: "عبدالرحمن السديس", shortAr: "عبدالرحمن السديس", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.saoodshuraym", nameAr: "سعود الشريم", shortAr: "سعود الشريم", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.hudhaify", nameAr: "علي الحذيفي", shortAr: "علي الحذيفي", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.abdulsamad", nameAr: "عبدالباسط عبدالصمد", shortAr: "عبدالباسط عبدالصمد", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.muhammadayyoub", nameAr: "محمد أيوب", shortAr: "محمد أيوب", bitrate: 128, hasBundled: false),
        Reciter(id: "ar.shaatree", nameAr: "أبو بكر الشاطري", shortAr: "أبو بكر الشاطري", bitrate: 64, hasBundled: false),
        Reciter(id: "ar.aymanswoaid", nameAr: "أيمن سويد", shortAr: "أيمن سويد", bitrate: 64, hasBundled: false),
        Reciter(id: mossadID, nameAr: "عبدالرحمن مسعد", shortAr: "عبدالرحمن مسعد", bitrate: 128, hasBundled: false, partial: true),
    ]

    // عبدالرحمن مسعد: no complete mushaf and no per-ayah files. Verified 2026-12-21 against the
    // archive.org item 010_20221110 (the same files surahquran.com lists for him): exactly these 12
    // whole-surah / partial-surah MP3s. Anything else is honestly «القارئ ليس لديه تلاوة لهذه الآيات».
    static let mossadID = "ar.mossad"
    static let mossadSurahs: [(s: Int, label: String, complete: Bool)] = [
        (10, "من سورة يونس", false), (19, "أواخر سورة مريم", false), (23, "من سورة المؤمنون", false),
        (29, "سورة العنكبوت", true), (32, "سورة السجدة", true), (49, "سورة الحجرات", true),
        (73, "سورة المزمل", true), (78, "سورة النبأ", true), (87, "سورة الأعلى", true),
        (88, "سورة الغاشية", true), (100, "سورة العاديات", true), (107, "سورة الماعون", true),
    ]
    static func isMossad(_ rid: String) -> Bool { rid == mossadID }
    static func mossadHas(_ s: Int) -> Bool { mossadSurahs.contains { $0.s == s } }
    static func mossadLabel(_ s: Int) -> String? { mossadSurahs.first { $0.s == s }?.label }
    static func juzOf(_ s: Int) -> Int {
        let g = MushafData.shared.global(s, 1)
        var j = 1
        for (i, st) in MushafMeta.juz.enumerated() where MushafData.shared.global(st.s, st.a) <= g { j = i + 1 }
        return j
    }
    static func surahFile(_ s: Int, rid: String) -> URL { dirFor(rid).appendingPathComponent(String(format: "surah%03d.mp3", s)) }
    static func surahRemoteURL(_ s: Int) -> URL { surahRemoteURLs(s)[0] }
    /// archive.org redirects /download/ to a mirror; that redirect is slow/flaky on some networks
    /// (Marco: Al-Ma'un would not download at all), so try the item's mirrors directly, then /download/.
    static func surahRemoteURLs(_ s: Int) -> [URL] {
        [String(format: "https://ia600607.us.archive.org/12/items/010_20221110/%03d.mp3", s),
         String(format: "https://ia800607.us.archive.org/12/items/010_20221110/%03d.mp3", s),
         String(format: "https://dn720005.ca.archive.org/0/items/010_20221110/%03d.mp3", s),
         String(format: "https://archive.org/download/010_20221110/%03d.mp3", s)].compactMap { URL(string: $0) }
    }
    static func isMP3(_ f: URL) -> Bool {
        guard let h = try? FileHandle(forReadingFrom: f), let d = try? h.read(upToCount: 3), d.count == 3 else { return false }
        try? h.close()
        let b = [UInt8](d)
        return (b[0] == 0x49 && b[1] == 0x44 && b[2] == 0x33) || (b[0] == 0xFF && (b[1] & 0xE0) == 0xE0)  // ID3 or MPEG frame sync
    }

    static func reciter(for id: String?) -> Reciter {
        allReciters.first(where: { $0.id == id }) ?? allReciters[0]
    }

    static var reciterId: String {
        get {
            let saved = UserDefaults.standard.string(forKey: "recite.reciter")
            return allReciters.contains(where: { $0.id == saved }) ? saved! : defaultReciterId
        }
        set {
            let valid = reciter(for: newValue).id
            UserDefaults.standard.set(valid, forKey: "recite.reciter")
            DispatchQueue.main.async { ReciteDownloads.shared.ver += 1 }
        }
    }

    static var currentReciter: Reciter { reciter(for: reciterId) }

    static func selectReciter(_ id: String) {
        let prev = reciterId
        let next = reciter(for: id).id
        guard prev != next else { return }
        let wasPlayingAyah = RecitePlayer.shared.cur
        let wasNeeds = RecitePlayer.shared.needs
        reciterId = next
        if let g = wasPlayingAyah {
            RecitePlayer.shared.play(g)
        } else if let s = wasNeeds {
            RecitePlayer.shared.play(MushafData.shared.global(s, 1))
        }
    }

    static let bundled: Set<Int> = Set([1, 18, 36, 67] + Array(78...114))
    static func isBundled(_ s: Int, rid: String = reciterId) -> Bool { reciter(for: rid).hasBundled && bundled.contains(s) }
    static func key(_ s: Int, _ a: Int) -> String { String(format: "%03d%03d", s, a) }
    static func ayas(_ s: Int) -> Int { MushafMeta.surahs[s - 1].ayas }

    /// cdn ayah number = 1-based global index
    static func url(_ s: Int, _ a: Int, rid: String = reciterId) -> URL {
        let rec = reciter(for: rid)
        return URL(string: "https://cdn.islamic.network/quran/audio/\(rec.bitrate)/\(rec.id)/\(MushafData.shared.global(s, a) + 1).mp3")!
    }

    static func dirFor(_ rid: String = reciterId) -> URL {
        let base = (FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? URL(fileURLWithPath: NSTemporaryDirectory())).appendingPathComponent("recite", isDirectory: true)
        let d = (rid == defaultReciterId) ? base : base.appendingPathComponent(rid, isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }

    static var dir: URL { dirFor(reciterId) }

    static func file(_ s: Int, _ a: Int, rid: String = reciterId) -> URL? {
        if isBundled(s, rid: rid) { return Bundle.main.url(forResource: key(s, a), withExtension: "m4a", subdirectory: "recite") }
        let f = dirFor(rid).appendingPathComponent(key(s, a) + ".mp3")
        return FileManager.default.fileExists(atPath: f.path) ? f : nil
    }

    static func downloaded(_ s: Int, rid: String = reciterId) -> Bool {
        if isMossad(rid) { return mossadHas(s) && FileManager.default.fileExists(atPath: surahFile(s, rid: rid).path) }
        let d = dirFor(rid)
        return !isBundled(s, rid: rid) && (1...ayas(s)).allSatisfy { FileManager.default.fileExists(atPath: d.appendingPathComponent(key(s, $0) + ".mp3").path) }
    }

    static func downloadedCount(rid: String) -> Int {
        (1...114).filter { downloaded($0, rid: rid) }.count
    }

    static func available(_ s: Int, rid: String = reciterId) -> Bool { isBundled(s, rid: rid) || downloaded(s, rid: rid) }

    static func bytes(_ s: Int, rid: String = reciterId) -> Int64 {
        if isMossad(rid) { return ((try? FileManager.default.attributesOfItem(atPath: surahFile(s, rid: rid).path)[.size] as? NSNumber)?.int64Value ?? 0) }
        if isBundled(s, rid: rid) { return 0 }
        let d = dirFor(rid)
        return (1...ayas(s)).reduce(Int64(0)) { t, a in t + ((try? FileManager.default.attributesOfItem(atPath: d.appendingPathComponent(key(s, a) + ".mp3").path)[.size] as? NSNumber)?.int64Value ?? 0) }
    }

    static func sizeLabel(_ b: Int64) -> String {
        b >= 1_000_000 ? L("{0} م.ب", String(format: "%.1f", Double(b) / 1_000_000)) : L("{0} ك.ب", String(max(1, b / 1000)))
    }
}

final class MossadProgressDelegate: NSObject, URLSessionDownloadDelegate {
    private let onProgress: (Double) -> Void
    init(_ onProgress: @escaping (Double) -> Void) { self.onProgress = onProgress }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        if totalBytesExpectedToWrite > 0 { onProgress(Double(totalBytesWritten) / Double(totalBytesExpectedToWrite)) }
    }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {}
}

/// One-tap surah downloads (sequential per ayah; a failed surah can be retried; partial files are kept for the retry).
final class ReciteDownloads: ObservableObject {
    static let shared = ReciteDownloads()
    @Published var progress: [Int: Double] = [:]
    @Published var failed: Set<Int> = []
    @Published var ver = 0
    private var cancelled: Set<Int> = []
    var on: Bool { V62.on("recite_download_enabled") }

    /// Mossad surah download, deduped: concurrent callers (story auto-download + sheet button + retry)
    /// share ONE download instead of racing moves/deletes on the same destination file.
    func downloadMossad(_ s: Int) async -> Bool {
        let rid = Recite.mossadID
        guard Recite.mossadHas(s) else { await MainActor.run { self.failed.insert(s); self.ver += 1 }; return false }
        if Recite.downloaded(s, rid: rid) { return true }
        let already = await MainActor.run { () -> Bool in
            if self.progress[s] != nil { return true }
            self.failed.remove(s); self.cancelled.remove(s); self.progress[s] = 0.01; self.ver += 1
            return false
        }
        if already {
            for _ in 0..<2400 {
                if Recite.downloaded(s, rid: rid) { return true }
                if await MainActor.run(body: { self.progress[s] == nil }) { break }
                try? await Task.sleep(nanoseconds: 500_000_000)
            }
            return Recite.downloaded(s, rid: rid)
        }
        var ok = false
        for url in Recite.surahRemoteURLs(s) {
            if await Self.fetch(url, surah: s, progress: { p in
                Task { @MainActor in if self.progress[s] != nil { self.progress[s] = max(0.01, p) } }
            }) { ok = true; break }
        }
        await MainActor.run {
            self.progress[s] = nil
            if ok { self.failed.remove(s) } else { self.failed.insert(s) }
            self.ver += 1
        }
        return ok && Recite.downloaded(s, rid: rid)
    }

    private static func fetch(_ url: URL, surah s: Int, progress: @escaping (Double) -> Void) async -> Bool {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 45
        cfg.timeoutIntervalForResource = 900
        cfg.waitsForConnectivity = true
        cfg.httpAdditionalHeaders = ["User-Agent": "Tafaul/5.3 (iOS)"]
        let delegate = MossadProgressDelegate(progress)
        let session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }
        var req = URLRequest(url: url)
        req.timeoutInterval = 45
        guard let (tmp, resp) = try? await session.download(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              ((try? FileManager.default.attributesOfItem(atPath: tmp.path)[.size] as? NSNumber)?.intValue ?? 0) > 100_000,
              Recite.isMP3(tmp) else { return false }
        let dst = Recite.surahFile(s, rid: Recite.mossadID)
        let part = dst.deletingLastPathComponent().appendingPathComponent("surah\(String(format: "%03d", s)).part")
        try? FileManager.default.removeItem(at: part)
        guard (try? FileManager.default.moveItem(at: tmp, to: part)) != nil else { return false }
        try? FileManager.default.removeItem(at: dst)
        guard (try? FileManager.default.moveItem(at: part, to: dst)) != nil else { return false }
        return Recite.downloaded(s, rid: Recite.mossadID)
    }

    func start(_ s: Int) {
        let rid = Recite.reciterId
        if Recite.isMossad(rid) {
            Task { _ = await self.downloadMossad(s) }
            return
        }
        guard progress[s] == nil, !Recite.available(s, rid: rid) else { return }
        failed.remove(s); cancelled.remove(s); progress[s] = 0
        Task.detached(priority: .utility) { [weak self] in
            let n = Recite.ayas(s)
            let targetDir = Recite.dirFor(rid)
            // Download basmala (1:1) alongside non-bundled surahs so ayah 1 opens with basmala
            if s != 1 && s != 9 && !Recite.isBundled(1, rid: rid) {
                let basDst = targetDir.appendingPathComponent(Recite.key(1, 1) + ".mp3")
                if !FileManager.default.fileExists(atPath: basDst.path) {
                    if let (tmp, resp) = try? await URLSession.shared.download(from: Recite.url(1, 1, rid: rid)),
                       (resp as? HTTPURLResponse)?.statusCode == 200,
                       ((try? FileManager.default.attributesOfItem(atPath: tmp.path)[.size] as? NSNumber)?.intValue ?? 0) > 1000 {
                        try? FileManager.default.removeItem(at: basDst)
                        try? FileManager.default.moveItem(at: tmp, to: basDst)
                    }
                }
            }
            var ok = true
            for a in 1...n {
                if self?.cancelled.contains(s) == true { ok = false; break }
                let dst = targetDir.appendingPathComponent(Recite.key(s, a) + ".mp3")
                if !FileManager.default.fileExists(atPath: dst.path) {
                    var got = false
                    for _ in 0..<3 {
                        if let (tmp, resp) = try? await URLSession.shared.download(from: Recite.url(s, a, rid: rid)),
                           (resp as? HTTPURLResponse)?.statusCode == 200,
                           ((try? FileManager.default.attributesOfItem(atPath: tmp.path)[.size] as? NSNumber)?.intValue ?? 0) > 1000 {
                            try? FileManager.default.removeItem(at: dst)
                            if (try? FileManager.default.moveItem(at: tmp, to: dst)) != nil { got = true; break }
                        }
                    }
                    if !got { ok = false; break }
                }
                let p = Double(a) / Double(n)
                await MainActor.run { self?.progress[s] = p }
            }
            await MainActor.run {
                self?.progress[s] = nil
                if !ok && self?.cancelled.contains(s) != true { self?.failed.insert(s) }
                self?.ver += 1
            }
        }
    }
    func cancel(_ s: Int) { cancelled.insert(s) }
    func delete(_ s: Int) {
        let rid = Recite.reciterId
        guard !Recite.isBundled(s, rid: rid) else { return }
        if RecitePlayer.shared.cur.map({ MushafData.shared.locate($0).0 }) == s { RecitePlayer.shared.stop() }
        let d = Recite.dirFor(rid)
        if Recite.isMossad(rid) { try? FileManager.default.removeItem(at: Recite.surahFile(s, rid: rid)) }
        for a in 1...Recite.ayas(s) { try? FileManager.default.removeItem(at: d.appendingPathComponent(Recite.key(s, a) + ".mp3")) }
        ver += 1
    }
}

/// The player: one AVAudioPlayer per ayah; the basmala (al-Fatiha 1:1) before ayah 1 of every surah but al-Fatiha and at-Tawba.
final class RecitePlayer: NSObject, ObservableObject, AVAudioPlayerDelegate {
    static let shared = RecitePlayer()
    @Published var cur: Int? = nil              // global index of the ayah being recited (highlighted)
    @Published var inBasmala = false
    @Published var playing = false
    @Published var needs: Int? = nil            // a surah that must be downloaded first
    @Published var turnUntil: Date? = nil       // teaching mode: the reader's turn to repeat
    var repeatAyah: Bool {
        get { UserDefaults.standard.bool(forKey: "recite.repeat") }
        set { objectWillChange.send(); UserDefaults.standard.set(newValue, forKey: "recite.repeat") }
    }
    var continueNext: Bool {
        get { UserDefaults.standard.object(forKey: "recite.next") as? Bool ?? true }
        set { objectWillChange.send(); UserDefaults.standard.set(newValue, forKey: "recite.next") }
    }
    var teach = false
    var onlySurah = false
    var onAyahDone: ((Int) -> Void)? = nil
    var onFinished: (() -> Void)? = nil
    private var player: AVAudioPlayer?
    private var surahMode = false        // Mossad: one whole-surah file, no per-ayah tracking
    private var gapWork: DispatchWorkItem?

    func play(_ g: Int, teachMode: Bool = false, onlySurah: Bool = false) {
        stopAudio()
        teach = teachMode; self.onlySurah = onlySurah
        let (s, a) = MushafData.shared.locate(g)
        guard Recite.available(s) else { needs = s; cur = nil; playing = false; return }
        needs = nil
        if Recite.isMossad(Recite.reciterId) {
            surahMode = true
            try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
            try? AVAudioSession.sharedInstance().setActive(true)
            cur = MushafData.shared.global(s, 1); inBasmala = false
            start(Recite.surahFile(s, rid: Recite.reciterId))
            return
        }
        surahMode = false
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        cur = g
        if a == 1 && s != 1 && s != 9, let bas = Recite.file(1, 1) {
            inBasmala = true; start(bas)
        } else {
            inBasmala = false; start(Recite.file(s, a))
        }
    }
    private func start(_ u: URL?) {
        guard let u, let p = try? AVAudioPlayer(contentsOf: u) else { playing = false; cur = nil; return }
        p.delegate = self
        player = p
        playing = p.play()
    }
    func toggle() {
        if let p = player, cur != nil {
            if p.isPlaying { p.pause(); playing = false } else { playing = p.play() }
        } else if let g = cur { play(g, teachMode: teach, onlySurah: onlySurah) }
    }
    private func stopAudio() { gapWork?.cancel(); gapWork = nil; player?.stop(); player = nil; turnUntil = nil }
    func stop() { stopAudio(); cur = nil; playing = false; inBasmala = false; needs = nil; teach = false; onAyahDone = nil; onFinished = nil }

    func audioPlayerDidFinishPlaying(_ p: AVAudioPlayer, successfully flag: Bool) {
        DispatchQueue.main.async { self.done(p.duration) }
    }
    private func done(_ dur: TimeInterval) {
        if surahMode { surahMode = false; let f = onFinished; stop(); f?(); return }
        guard let g = cur else { return }
        let (s, a) = MushafData.shared.locate(g)
        if inBasmala { inBasmala = false; start(Recite.file(s, a)); return }
        onAyahDone?(g)
        if repeatAyah && !teach { start(Recite.file(s, a)); return }
        let next: () -> Void = { [weak self] in
            guard let self else { return }
            self.turnUntil = nil
            if a < Recite.ayas(s) { self.play(g + 1, teachMode: self.teach, onlySurah: self.onlySurah) }
            else if !self.onlySurah && self.continueNext && s < 114 { self.play(g + 1, teachMode: self.teach) }
            else { let f = self.onFinished; self.stop(); f?() }
        }
        if teach {
            playing = false
            let gap = min(max(dur + 1.2, 2.5), 14)
            turnUntil = Date().addingTimeInterval(gap)
            let w = DispatchWorkItem(block: next); gapWork = w
            DispatchQueue.main.asyncAfter(deadline: .now() + gap, execute: w)
        } else { next() }
    }
}

/// v5.3.0: Reciter selector sheet (all 10 verified reciters).
struct ReciterPickerSheet: View {
    @ObservedObject var dl = ReciteDownloads.shared
    @StateObject private var showMossad = VBox<Bool>(false)
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        let curId = Recite.reciterId
        NavigationStack {
            List {
                Section {
                    ForEach(Recite.allReciters) { rec in
                        let sel = rec.id == curId
                        let cnt = Recite.downloadedCount(rid: rec.id)
                        Button {
                            Recite.selectReciter(rec.id)
                            dismiss()
                        } label: {
                            HStack(spacing: 12) {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(verbatim: rec.nameAr)
                                        .font(.body.weight(sel ? .bold : .semibold))
                                        .foregroundStyle(sel ? accent : Color.primary)
                                    Text(verbatim: statusText(rec, cnt))
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                if rec.partial {
                                    Button { showMossad.v = true } label: {
                                        Label(L("المتوفر"), systemImage: "list.bullet")
                                            .font(.caption.weight(.bold))
                                    }
                                    .buttonStyle(.bordered)
                                }
                                if sel {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(accent)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                        .buttonStyle(.plain)
                    }
                } header: {
                    Text(verbatim: L("اختر القارئ المفضّل للتلاوة؛ العفاسي مضمّن بـ41 سورة بدون نت وباقي القرّاء يُحمّلون حسب السورة."))
                        .font(.caption)
                        .textCase(nil)
                }
            }
            .sheet(isPresented: Binding(get: { showMossad.v }, set: { showMossad.v = $0 })) { MossadAvailabilitySheet() }
            .navigationTitle(L("اختيار القارئ"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(L("إغلاق")) { dismiss() }
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
    }

    private func statusText(_ rec: Reciter, _ dlCount: Int) -> String {
        var parts: [String] = []
        if rec.partial { parts.append(L("{0} سورة فقط — زر «المتوفر» بجانب الاسم", Recite.mossadSurahs.count.ar)) }
        if rec.hasBundled { parts.append(L("مضمّن 41 سورة")) }
        if dlCount > 0 { parts.append(L("{0} سورة محمّلة", dlCount.ar)) }
        if parts.isEmpty { parts.append(L("تحميل عند الطلب")) }
        return parts.joined(separator: " · ")
    }
}

/// The bar under the mushaf while reciting: reciter pill, surah · ayah, play/pause, repeat, continue to the next surah, stop.
struct RecitePlayerBar: View {
    @ObservedObject var p = RecitePlayer.shared
    @ObservedObject var dl = ReciteDownloads.shared
    @StateObject private var showReciters = VBox<Bool>(false)
    let accent: Color
    var body: some View {
        Group {
            if let s = p.needs {
                VStack(spacing: 8) {
                    HStack(spacing: 10) {
                        if let pr = dl.progress[s] {
                            Text(verbatim: L("جارٍ تحميل سورة {0}… {1}", Mushaf.surahName(s), "\(Int(pr * 100).ar)٪")).font(.footnote.weight(.semibold))
                            Spacer(); ProgressView(value: pr).frame(width: 70).tint(accent)
                        } else {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(verbatim: Recite.currentReciter.shortAr).font(.caption2.weight(.bold)).foregroundStyle(accent)
                                Text(verbatim: (Recite.currentReciter.partial && !Recite.mossadHas(s))
                                     ? L("القارئ ليس لديه تلاوة لهذه الآيات")
                                     : dl.failed.contains(s) ? L("تعذّر التحميل، تأكد من الإنترنت") : L("سورة {0} غير محمّلة. حمّلها مرة وحدة وتشتغل بدون نت", Mushaf.surahName(s)))
                                    .font(.footnote.weight(.semibold)).fixedSize(horizontal: false, vertical: true)
                            }
                            Spacer()
                            Button { showReciters.v = true } label: {
                                Image(systemName: "person.wave.2").foregroundStyle(accent)
                            }.buttonStyle(.bordered)
                            if dl.on && !(Recite.currentReciter.partial && !Recite.mossadHas(s)) { Button(L("تحميل السورة")) { dl.start(s) }.buttonStyle(.borderedProminent).tint(accent).font(.footnote.weight(.bold)) }
                        }
                        Button { p.needs = nil } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }
                    }
                }
                .padding(.horizontal, 14).padding(.vertical, 10)
                .background(.bar)
                .onChange(of: dl.ver) { _ in if Recite.available(s) { p.needs = nil; p.play(MushafData.shared.global(s, 1)) } }
            } else if let g = p.cur {
                let (s, a) = MushafData.shared.locate(g)
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 3) {
                        Button { showReciters.v = true } label: {
                            HStack(spacing: 4) {
                                Text(verbatim: Recite.currentReciter.shortAr).font(.caption2.weight(.bold))
                                Image(systemName: "chevron.down").font(.system(size: 8, weight: .bold))
                            }
                            .foregroundStyle(accent)
                            .padding(.horizontal, 7).padding(.vertical, 2)
                            .background(accent.opacity(0.14), in: Capsule())
                        }
                        .buttonStyle(.plain)
                        Text(verbatim: p.inBasmala ? L("البسملة") : Mushaf.place(g)).font(.footnote.weight(.bold)).lineLimit(1)
                    }
                    Spacer()
                    Button { p.repeatAyah.toggle() } label: { Image(systemName: "repeat.1").foregroundStyle(p.repeatAyah ? accent : .secondary) }
                        .accessibilityLabel(p.repeatAyah ? L("تكرار الآية: يعمل") : L("تكرار الآية: متوقف"))
                    Button { p.toggle() } label: { Image(systemName: p.playing ? "pause.circle.fill" : "play.circle.fill").font(.system(size: 34)).foregroundStyle(accent) }
                    Button { p.continueNext.toggle() } label: { Image(systemName: p.continueNext ? "forward.end.circle" : "stop.circle").foregroundStyle(p.continueNext ? accent : .secondary) }
                        .accessibilityLabel(p.continueNext ? L("بعد السورة: التالية") : L("بعد السورة: توقف"))
                    Button { p.stop() } label: { Image(systemName: "xmark").foregroundStyle(.secondary) }
                }
                .padding(.horizontal, 16).padding(.vertical, 8)
                .background(.bar)
                .environment(\.layoutDirection, Lang.direction)
                .id("\(s)-\(a)-\(dl.ver)")
            }
        }
        .sheet(isPresented: Binding(get: { showReciters.v }, set: { showReciters.v = $0 })) {
            ReciterPickerSheet()
        }
    }
}

/// Download manager for all 10 reciters (opened from the Mushaf player menu).
struct ReciteDownloadsView: View {
    @ObservedObject var dl = ReciteDownloads.shared
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var showReciters = VBox<Bool>(false)

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        let rec = Recite.currentReciter
        let total = (1...114).filter { Recite.downloaded($0) }.reduce(Int64(0)) { $0 + Recite.bytes($1) }
        List {
            Section {
                Button { showReciters.v = true } label: {
                    HStack {
                        Image(systemName: "headphones").foregroundStyle(accent)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: L("القارئ المختار")).font(.caption).foregroundStyle(.secondary)
                            Text(verbatim: rec.nameAr).font(.headline.weight(.bold)).foregroundStyle(Color.primary)
                        }
                        Spacer()
                        Text(verbatim: L("تغيير القارئ")).font(.footnote.weight(.bold)).foregroundStyle(accent)
                        Image(systemName: "chevron.down").font(.caption2.weight(.bold)).foregroundStyle(accent)
                    }
                }
                .buttonStyle(.plain)
            }
            Section {
                Text(verbatim: rec.hasBundled
                     ? L("المضمّنة في التطبيق تعمل بدون نت: الفاتحة، الكهف، يس، الملك، وجزء عمّ. وباقي السور تحمّلها مرة وحدة وتبقى على جوالك.")
                     : L("تلاوة {0} تُحمّل لكل سورة مرة واحدة وتبقى على جوالك للاستماع بدون نت.", rec.nameAr))
                    .font(.footnote).foregroundStyle(.secondary)
                Text(verbatim: L("المحمّل على جوالك: {0}", Recite.sizeLabel(total))).font(.footnote.weight(.semibold)).foregroundStyle(.secondary)
            }
            Section {
                ForEach(1...114, id: \.self) { s in row(s, accent) }
            }
        }
        .navigationTitle(L("تلاوات القرّاء"))
        .navigationBarTitleDisplayMode(.inline)
        .id(dl.ver)
        .sheet(isPresented: Binding(get: { showReciters.v }, set: { showReciters.v = $0 })) {
            ReciterPickerSheet()
        }
    }
    @ViewBuilder private func row(_ s: Int, _ accent: Color) -> some View {
        HStack(spacing: 12) {
            Text(verbatim: s.ar).font(.caption.weight(.bold)).frame(width: 30, height: 30).background(accent.opacity(0.12), in: Circle())
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: Mushaf.surahName(s)).font(.body.weight(.semibold))
                Group {
                    if Recite.currentReciter.partial && !Recite.mossadHas(s) { Text(verbatim: L("القارئ ليس لديه تلاوة لهذه الآيات")) }
                    else if Recite.isBundled(s) { Text(verbatim: L("مضمّنة في التطبيق")) }
                    else if let p = dl.progress[s] { Text(verbatim: L("جارٍ التحميل… {0}", "\(Int(p * 100).ar)٪")) }
                    else if Recite.downloaded(s) { Text(verbatim: L("محمّلة · {0}", Recite.sizeLabel(Recite.bytes(s)))) }
                    else if dl.failed.contains(s) { Text(verbatim: L("تعذّر التحميل، تأكد من الإنترنت")) }
                    else { Text(verbatim: L("غير محمّلة")) }
                }.font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            if Recite.isBundled(s) || Recite.downloaded(s) {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
                if Recite.downloaded(s) { Button { dl.delete(s) } label: { Image(systemName: "trash").foregroundStyle(.red) }.buttonStyle(.borderless) }
            } else if dl.progress[s] != nil {
                Button { dl.cancel(s) } label: { Image(systemName: "stop.circle").foregroundStyle(.secondary) }.buttonStyle(.borderless)
            } else if dl.on && !(Recite.currentReciter.partial && !Recite.mossadHas(s)) {
                Button { dl.start(s) } label: { Image(systemName: "icloud.and.arrow.down").foregroundStyle(accent) }.buttonStyle(.borderless)
            }
        }
    }
}

/// «المتوفر بصوت عبدالرحمن مسعد»: the exact surahs/ajza he recorded (side button beside his name).
struct MossadAvailabilitySheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var dl = ReciteDownloads.shared
    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(Recite.mossadSurahs, id: \.s) { it in
                        HStack(spacing: 12) {
                            Text(verbatim: it.s.ar).font(.caption.weight(.bold))
                                .frame(width: 34, height: 34)
                                .background(Color.accentColor.opacity(0.12), in: Circle())
                            VStack(alignment: .leading, spacing: 2) {
                                Text(verbatim: it.label).font(.body.weight(.semibold))
                                Text(verbatim: L("الجزء {0}", Recite.juzOf(it.s).ar) + " · " + (it.complete ? L("سورة كاملة") : L("مقطع من السورة")))
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            if Recite.downloaded(it.s, rid: Recite.mossadID) {
                                Label(L("محمّلة"), systemImage: "checkmark.circle.fill").font(.footnote.weight(.bold)).foregroundStyle(.green)
                            } else if let p = dl.progress[it.s] {
                                HStack(spacing: 6) { ProgressView(value: max(p, 0.02)).frame(width: 44); Text(verbatim: "\(Int(p * 100))٪").font(.caption.weight(.bold)) }
                            } else {
                                Button { Recite.reciterId = Recite.mossadID; dl.start(it.s) } label: {
                                    Label(dl.failed.contains(it.s) ? L("إعادة التنزيل") : L("تنزيل"), systemImage: "arrow.down.circle.fill")
                                        .font(.footnote.weight(.bold))
                                }.buttonStyle(.borderedProminent)
                            }
                        }
                    }
                } header: {
                    Text(verbatim: L("هذه السور والأجزاء فقط متوفرة بصوت عبدالرحمن مسعد، وما عداها: القارئ ليس لديه تلاوة لهذه الآيات."))
                        .font(.caption).textCase(nil)
                }
            }
            .navigationTitle(L("المتوفر بصوت عبدالرحمن مسعد"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}
