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
    /// Exact MP3 sizes on the archive.org item (verified 2026-12-21): real progress + resume validation.
    static let mossadSizes: [Int: Int64] = [10: 20822027, 19: 9751542, 23: 17494236, 29: 14604525, 32: 14582106,
                                            49: 5384301, 73: 8237485, 78: 8441867, 87: 2813838, 88: 4209404,
                                            100: 2564316, 107: 1162481]
    /// Mossad surahs are NOT bundled (Marco wants a small app): AAC 40 kbps mono hosted on the repo's
    /// mossad-audio branch, downloaded on demand from GitHub's CDN; archive.org mirrors are fallback only
    /// (near-stalled from some networks: even one surah stuck at 1% for half an hour).
    /// The downloaded Mossad file with its TRUE extension. The GitHub copy is AAC/M4A and used to be
    /// saved as surah107.mp3: AVAudioPlayer sniffed the content and played it, but AVURLAsset /
    /// AVAssetExportSession trust the extension, so story-video creation failed for Mossad only.
    /// Existing misnamed files are renamed in place (no re-download).
    static func surahFile(_ s: Int, rid: String) -> URL {
        let d = dirFor(rid)
        let m4a = d.appendingPathComponent(String(format: "surah%03d.m4a", s))
        let mp3 = d.appendingPathComponent(String(format: "surah%03d.mp3", s))
        if FileManager.default.fileExists(atPath: m4a.path) { return m4a }
        if FileManager.default.fileExists(atPath: mp3.path) {
            if isM4A(mp3), (try? FileManager.default.moveItem(at: mp3, to: m4a)) != nil { return m4a }
            return mp3
        }
        return m4a
    }
    static func isM4A(_ f: URL) -> Bool {
        guard let h = try? FileHandle(forReadingFrom: f), let d = try? h.read(upToCount: 8), d.count >= 8 else { return false }
        try? h.close()
        let b = [UInt8](d)
        return b[4] == 0x66 && b[5] == 0x74 && b[6] == 0x79 && b[7] == 0x70   // ftyp
    }
    static func surahRemoteURL(_ s: Int) -> URL { surahRemoteURLs(s)[0] }
    /// GitHub CDN first (fast), then archive.org mirrors as fallback.
    static func surahRemoteURLs(_ s: Int) -> [URL] {
        [String(format: "https://raw.githubusercontent.com/55dmom/tafaul-2/mossad-audio/%03d.m4a", s),
         String(format: "https://ia600607.us.archive.org/12/items/010_20221110/%03d.mp3", s),
         String(format: "https://ia800607.us.archive.org/12/items/010_20221110/%03d.mp3", s),
         String(format: "https://dn720005.ca.archive.org/0/items/010_20221110/%03d.mp3", s),
         String(format: "https://archive.org/download/010_20221110/%03d.mp3", s)].compactMap { URL(string: $0) }
    }
    static func isMP3(_ f: URL) -> Bool {
        guard let h = try? FileHandle(forReadingFrom: f), let d = try? h.read(upToCount: 8), d.count >= 3 else { return false }
        try? h.close()
        let b = [UInt8](d)
        if b.count >= 8 && b[4] == 0x66 && b[5] == 0x74 && b[6] == 0x79 && b[7] == 0x70 { return true }  // M4A ftyp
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
        if isMossad(rid) { return (try? FileManager.default.attributesOfItem(atPath: surahFile(s, rid: rid).path)[.size] as? NSNumber)?.int64Value ?? 0 }
        if isBundled(s, rid: rid) { return 0 }
        let d = dirFor(rid)
        return (1...ayas(s)).reduce(Int64(0)) { t, a in t + ((try? FileManager.default.attributesOfItem(atPath: d.appendingPathComponent(key(s, a) + ".mp3").path)[.size] as? NSNumber)?.int64Value ?? 0) }
    }

    static func sizeLabel(_ b: Int64) -> String {
        b >= 1_000_000 ? L("{0} م.ب", String(format: "%.1f", Double(b) / 1_000_000)) : L("{0} ك.ب", String(max(1, b / 1000)))
    }
}

/// Streaming Mossad fallback download into a .part file: Range resume, real progress, stall/slow detection.
final class MossadFetchDelegate: NSObject, URLSessionDataDelegate {
    let part: URL
    var expected: Int64
    private(set) var written: Int64
    private(set) var lastData = Date()
    let started = Date()
    private(set) var startWritten: Int64
    var continuation: CheckedContinuation<Bool, Never>?
    var task: URLSessionDataTask?
    private var handle: FileHandle?
    private var finished = false
    private let onProgress: (Double) -> Void
    init(part: URL, expected: Int64, written: Int64, onProgress: @escaping (Double) -> Void) {
        self.part = part; self.expected = expected; self.written = written; self.startWritten = written
        self.onProgress = onProgress
    }
    func cancel() { task?.cancel() }
    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        if let http = response as? HTTPURLResponse {
            if code == 206, let cr = http.value(forHTTPHeaderField: "Content-Range"),
               let total = cr.split(separator: "/").last, let n = Int64(total) { expected = n }
            else if code == 200, http.expectedContentLength > 0 { expected = http.expectedContentLength }
        }
        if code == 206 {
            // resume: append to the .part we already have
        } else if code == 200 {
            written = 0; startWritten = 0
            try? FileManager.default.removeItem(at: part)
            FileManager.default.createFile(atPath: part.path, contents: nil)
        } else { completionHandler(.cancel); return }
        if !FileManager.default.fileExists(atPath: part.path) { FileManager.default.createFile(atPath: part.path, contents: nil) }
        handle = try? FileHandle(forWritingTo: part)
        _ = try? handle?.seekToEnd()
        lastData = Date()
        completionHandler(.allow)
    }
    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        try? handle?.write(contentsOf: data)
        written += Int64(data.count)
        lastData = Date()
        if expected > 0 { onProgress(min(1, Double(written) / Double(expected))) }
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        try? handle?.close()
        guard !finished else { return }
        finished = true
        continuation?.resume(returning: error == nil && written > 100_000 && (expected <= 0 || written == expected))
        continuation = nil
    }
}

/// One-tap surah downloads (sequential per ayah; a failed surah can be retried; partial files are kept for the retry).
final class ReciteDownloads: ObservableObject {
    static let shared = ReciteDownloads()
    @Published var progress: [Int: Double] = [:]
    @Published var queued: Set<Int> = []
    @Published var failed: Set<Int> = []
    @Published var ver = 0
    private var cancelled: Set<Int> = []
    private var mossadQueue: [Int] = []
    private var mossadActive: Int?
    private var mossadDelegate: MossadFetchDelegate?
    private var mossadPreempted: Int?
    var on: Bool { V62.on("recite_download_enabled") }

    /// Mossad on-demand download from GitHub CDN: ONE at a time in a queue,
    /// the surah the user just chose jumps the queue (preempting the active one, which keeps its .part and
    /// resumes later), Range resume across mirrors, stall/slow detection switches mirror instead of hanging
    /// at 1% forever, and progress is real bytes — never a fake 1%.
    func downloadMossad(_ s: Int, priority: Bool = false) async -> Bool {
        let rid = Recite.mossadID
        guard Recite.mossadHas(s) else { await MainActor.run { self.failed.insert(s); self.ver += 1 }; return false }
        if Recite.downloaded(s, rid: rid) { return true }
        await MainActor.run {
            self.failed.remove(s); self.cancelled.remove(s)
            if self.mossadActive == s {
                // already downloading
            } else if self.mossadQueue.contains(s) {
                if priority { self.mossadQueue.removeAll { $0 == s }; self.mossadQueue.insert(s, at: 0) }
            } else {
                if priority { self.mossadQueue.insert(s, at: 0) } else { self.mossadQueue.append(s) }
                self.queued.insert(s)
            }
            if priority, let active = self.mossadActive, active != s, self.mossadPreempted == nil {
                self.mossadPreempted = active
                self.mossadDelegate?.cancel()
            }
            self.ver += 1
            self.pumpMossad()
        }
        while true {
            if Recite.downloaded(s, rid: rid) { return true }
            let done = await MainActor.run { self.cancelled.contains(s) || (self.failed.contains(s) && self.mossadActive != s && !self.mossadQueue.contains(s)) }
            if done { return Recite.downloaded(s, rid: rid) }
            try? await Task.sleep(nanoseconds: 300_000_000)
        }
    }

    @MainActor private func pumpMossad() {
        guard mossadActive == nil, let s = mossadQueue.first else { return }
        mossadQueue.removeFirst(); queued.remove(s)
        mossadActive = s
        let part = Recite.dirFor(Recite.mossadID).appendingPathComponent("surah\(String(format: "%03d", s)).m4a.part")
        let have = ((try? FileManager.default.attributesOfItem(atPath: part.path)[.size] as? NSNumber)?.int64Value ?? 0)
        progress[s] = 0
        ver += 1
        Task {
            let ok = await self.performMossad(s)
            await MainActor.run {
                self.mossadActive = nil; self.mossadDelegate = nil; self.progress[s] = nil
                if ok {
                    self.failed.remove(s)
                } else if self.mossadPreempted == s {
                    self.mossadPreempted = nil
                    if !self.cancelled.contains(s) && !Recite.downloaded(s, rid: Recite.mossadID) {
                        self.mossadQueue.insert(s, at: min(1, self.mossadQueue.count)); self.queued.insert(s)
                    }
                } else if !self.cancelled.contains(s) {
                    self.failed.insert(s)
                }
                self.ver += 1
                self.pumpMossad()
            }
        }
    }

    private func performMossad(_ s: Int) async -> Bool {
        for _ in 0..<2 {
            for url in Recite.surahRemoteURLs(s) {
                if await MainActor.run(body: { self.cancelled.contains(s) || self.mossadPreempted == s }) { return false }
                if await fetch(url, surah: s) { return true }
            }
        }
        return Recite.downloaded(s, rid: Recite.mossadID)
    }

    private func fetch(_ url: URL, surah s: Int) async -> Bool {
        let isAAC = url.pathExtension == "m4a"
        let dst = Recite.dirFor(Recite.mossadID).appendingPathComponent("surah\(String(format: "%03d", s)).\(isAAC ? "m4a" : "mp3")")
        let part = Recite.dirFor(Recite.mossadID).appendingPathComponent("surah\(String(format: "%03d", s)).\(isAAC ? "m4a" : "mp3").part")
        let expected: Int64 = isAAC ? 0 : (Recite.mossadSizes[s] ?? 0)
        var have = ((try? FileManager.default.attributesOfItem(atPath: part.path)[.size] as? NSNumber)?.int64Value ?? 0)
        if expected > 0 && have > expected { try? FileManager.default.removeItem(at: part); have = 0 }
        if have == expected, expected > 0 {
            try? FileManager.default.removeItem(at: dst)
            return (try? FileManager.default.moveItem(at: part, to: dst)) != nil && Recite.isMP3(dst)
        }
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 20
        cfg.timeoutIntervalForResource = 600
        cfg.waitsForConnectivity = false
        cfg.httpAdditionalHeaders = ["User-Agent": "Tafaul/5.3 (iOS)"]
        let delegate = MossadFetchDelegate(part: part, expected: expected, written: have, onProgress: { p in
            Task { @MainActor in if self.progress[s] != nil { self.progress[s] = p } }
        })
        let session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: nil)
        defer { session.finishTasksAndInvalidate() }
        var req = URLRequest(url: url)
        req.timeoutInterval = 20
        if have > 0 { req.setValue("bytes=\(have)-", forHTTPHeaderField: "Range") }
        let task = session.dataTask(with: req)
        delegate.task = task
        await MainActor.run { self.mossadDelegate = delegate }
        let watchdog = Task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                if Task.isCancelled { break }
                let stalled = Date().timeIntervalSince(delegate.lastData) > 15
                let tooSlow = Date().timeIntervalSince(delegate.started) > 25 && delegate.written - delegate.startWritten < 262_144
                if stalled || tooSlow { delegate.cancel(); break }
            }
        }
        let ok = await withCheckedContinuation { (c: CheckedContinuation<Bool, Never>) in
            delegate.continuation = c
            task.resume()
        }
        watchdog.cancel()
        guard ok, Recite.isMP3(part) else { return false }
        try? FileManager.default.removeItem(at: dst)
        try? FileManager.default.removeItem(at: dst.deletingPathExtension().appendingPathExtension(isAAC ? "mp3" : "m4a"))
        guard (try? FileManager.default.moveItem(at: part, to: dst)) != nil else { return false }
        return Recite.downloaded(s, rid: Recite.mossadID)
    }

    func start(_ s: Int) {
        let rid = Recite.reciterId
        if Recite.isMossad(rid) {
            Task { _ = await self.downloadMossad(s, priority: true) }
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
    func cancel(_ s: Int) {
        cancelled.insert(s)
        mossadQueue.removeAll { $0 == s }; queued.remove(s)
        if mossadActive == s { mossadDelegate?.cancel() } else { progress[s] = nil }
        ver += 1
    }
    func delete(_ s: Int) {
        let rid = Recite.reciterId
        guard !Recite.isBundled(s, rid: rid) else { return }
        if RecitePlayer.shared.cur.map({ MushafData.shared.locate($0).0 }) == s { RecitePlayer.shared.stop() }
        let d = Recite.dirFor(rid)
        if Recite.isMossad(rid) {
            for ext in ["m4a", "mp3"] { try? FileManager.default.removeItem(at: d.appendingPathComponent(String(format: "surah%03d.\(ext)", s))) }
        }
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
                            if Recite.isMossad(rec.id) { NewBadges.shared.openedCurrent("reciter:mossad") }
                            Recite.selectReciter(rec.id)
                            dismiss()
                        } label: {
                            HStack(spacing: 12) {
                                VStack(alignment: .leading, spacing: 3) {
                                    HStack(spacing: 6) {
                                        Text(verbatim: rec.nameAr)
                                            .font(.body.weight(sel ? .bold : .semibold))
                                            .foregroundStyle(sel ? accent : Color.primary)
                                        if Recite.isMossad(rec.id), NewBadges.shared.showsCurrent("reciter:mossad") {
                                            NewPill(color: accent)
                                        }
                                    }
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
                            } else if dl.queued.contains(it.s) {
                                HStack(spacing: 6) {
                                    Text(verbatim: L("في الانتظار")).font(.caption).foregroundStyle(.secondary)
                                    Button { dl.cancel(it.s) } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }.buttonStyle(.borderless)
                                }
                            } else if let p = dl.progress[it.s] {
                                HStack(spacing: 6) {
                                    ProgressView(value: max(p, 0.02)).frame(width: 44)
                                    Text(verbatim: "\(Int(p * 100))٪").font(.caption.weight(.bold))
                                    Button { dl.cancel(it.s) } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }.buttonStyle(.borderless)
                                }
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
