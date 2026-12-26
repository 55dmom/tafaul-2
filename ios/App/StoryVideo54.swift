import SwiftUI
import UIKit
import AVFoundation

// MARK: - v5.4 «الستوري القرآني المتحرك 🎬»
//
// The fifth option of the story studio. It reuses the Tasbih scene engine as it is: the manifest (TsbMedia.list / refresh), the scene files
// (TsbMedia.shown / ready / fetch, downloaded only when the person taps a scene), the looping player (TsbVideo) and the scene's own sound.
// Nothing of the Tasbih code is changed.
//
//   · Recitation: the chosen reciter, ONE ayah file (never the surah) from the same source the Mushaf uses (Recite.url), kept on the phone
//     in the Mushaf's own folder, listed here so it can be deleted («حذف التلاوات المحمّلة»).
//   · Sounds: only the scene's own recording or a light generated texture (wind / waves / rain / rain + thunder). No music. Very low level,
//     and ducked automatically while the recitation plays.
//   · Output: a vertical 1080×1920 (or 1080×1080) MP4 — looping scene + dim + the ayah card + recitation + ambient — for WhatsApp status,
//     Telegram, Instagram… Built with AVMutableComposition + AVVideoCompositionCoreAnimationTool + AVAssetExportSession.

// MARK: - Ambient sounds

enum StoryAmbient: String, CaseIterable, Identifiable {
    case scene, wind, waves, rain, thunder, birds, none
    var id: String { rawValue }
    var titleKey: String {
        switch self {
        case .scene: return "صوت المشهد"
        case .wind: return "رياح"
        case .waves: return "أمواج"
        case .rain: return "مطر"
        case .thunder: return "مطر ورعد"
        case .birds: return "عصافير"
        case .none: return "بدون صوت"
        }
    }
    var icon: String {
        switch self {
        case .scene: return "leaf"
        case .wind: return "wind"
        case .waves: return "water.waves"
        case .rain: return "cloud.rain"
        case .thunder: return "cloud.bolt.rain"
        case .birds: return "bird"
        case .none: return "speaker.slash"
        }
    }
}

/// Light, generated nature textures (filtered noise): a 16 s seamless loop each, ≈700 KB written once to Caches. Not recordings, no licence, no app size.
enum NatureSynth {
    static let rate = 22050.0

    static func file(_ kind: StoryAmbient) -> URL? {
        guard kind == .wind || kind == .waves || kind == .rain || kind == .thunder || kind == .birds else { return nil }
        let base = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first ?? URL(fileURLWithPath: NSTemporaryDirectory())
        let dir = base.appendingPathComponent("story-ambient", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let f = dir.appendingPathComponent(kind.rawValue + "-v1.wav")
        if FileManager.default.fileExists(atPath: f.path) { return f }
        guard (try? wav(loop(kind)).write(to: f, options: .atomic)) != nil else { return nil }
        return f
    }

    private struct Rng {
        var s: UInt64
        mutating func next() -> Double {            // xorshift64, white noise in [-1, 1]
            s ^= s << 13; s ^= s >> 7; s ^= s << 17
            return Double(s % 2_000_001) / 1_000_000.0 - 1.0
        }
    }

    /// n + m samples of the raw texture.
    /// Soft morning birdsong: short rising/falling whistles in small phrases, far apart, over a very quiet air bed. No melody, no music.
    private static func birds(_ count: Int) -> [Double] {
        var rng = Rng(s: 0x51ED270B)
        var out = [Double](repeating: 0, count: count)
        let tau = 2 * Double.pi
        var air = 0.0
        for i in 0..<count { air += (rng.next() - air) * 0.01; out[i] = air * 0.12 }
        func u() -> Double { (rng.next() + 1) / 2 }
        var t = 0.6
        let total = Double(count) / rate
        while t < total - 0.5 {
            let base = 2200 + u() * 2600
            let notes = 2 + Int(u() * 4)
            let up = u() > 0.5
            let amp = 0.25 + u() * 0.35
            var nt = t
            for _ in 0..<notes {
                let dur = 0.07 + u() * 0.09
                let f0 = base * (0.9 + u() * 0.2), f1 = f0 * (up ? 1.25 : 0.8)
                let n0 = Int(nt * rate), n1 = min(count, Int((nt + dur) * rate))
                var ph = 0.0
                if n0 < n1 {
                    for i in n0..<n1 {
                        let x = Double(i - n0) / Double(n1 - n0)
                        let f = f0 + (f1 - f0) * x
                        ph += tau * f / rate
                        out[i] += sin(ph) * sin(Double.pi * x) * amp * (0.8 + 0.2 * sin(ph * 0.013))
                    }
                }
                nt += dur + 0.05 + u() * 0.07
            }
            t = nt + 0.9 + u() * 3.2
        }
        return out
    }

    private static func raw(_ kind: StoryAmbient, _ count: Int) -> [Double] {
        if kind == .birds { return birds(count) }
        var rng = Rng(s: 0x9E3779B97F4A7C15)
        var out = [Double](repeating: 0, count: count)
        var a = 0.0, b = 0.0, c = 0.0, env = 0.0
        let tau = 2 * Double.pi
        for i in 0..<count {
            let t = Double(i) / rate
            let w = rng.next()
            switch kind {
            case .wind:
                let gust = (0.5 + 0.5 * sin(tau * t / 8)) * (0.6 + 0.4 * sin(tau * t / 16 + 1))
                let k = 0.012 + 0.05 * gust
                a += (w - a) * k; b += (a - b) * k
                out[i] = b * (0.35 + 0.65 * gust) * 9
            case .waves:
                let swell = pow(0.5 + 0.5 * sin(tau * t / 8 - 1.2), 2.2)
                a += (w - a) * 0.02; b += (a - b) * 0.02
                c += (w - c) * 0.25
                out[i] = b * (0.25 + 0.75 * swell) * 6 + (w - c) * pow(swell, 2.5) * 0.18
            case .rain, .thunder:
                a += (w - a) * 0.3
                var v = (w - a) * 0.32
                if (rng.next() + 1) / 2 < 0.0015 { env = 0.4 + 0.6 * (rng.next() + 1) / 2 }
                env *= 0.992
                v += rng.next() * env * 0.5
                if kind == .thunder {
                    // two distant rumbles per 16 s: slow attack, long decay, low-passed
                    b += (w - b) * 0.01; c += (b - c) * 0.02
                    var rumble = 0.0
                    for t0 in [3.0, 10.5] {
                        let dt = t.truncatingRemainder(dividingBy: 16) - t0
                        if dt > 0 { rumble += min(1, dt / 0.35) * exp(-dt / 2.4) }
                    }
                    v = v * 0.55 + c * rumble * 26
                }
                out[i] = v
            default:
                out[i] = 0
            }
        }
        return out
    }

    /// 16 s loop; the last second is cross-faded into the first so the seam is silent.
    private static func loop(_ kind: StoryAmbient) -> [Double] {
        let n = Int(rate * 16), m = Int(rate)
        let x = raw(kind, n + m)
        var out = Array(x[0..<n])
        for i in 0..<m {
            let w = Double(i) / Double(m)
            out[i] = x[i] * sqrt(w) + x[n + i] * sqrt(1 - w)
        }
        let peak = max(out.map { abs($0) }.max() ?? 1, 0.0001)
        return out.map { $0 / peak * 0.85 }
    }

    private static func wav(_ s: [Double]) -> Data {
        var pcm = Data(capacity: s.count * 2)
        for v in s {
            var x = Int16(max(-1, min(1, v)) * 32767).littleEndian
            withUnsafeBytes(of: &x) { pcm.append(contentsOf: $0) }
        }
        var h = Data()
        func u32(_ v: UInt32) { var x = v.littleEndian; withUnsafeBytes(of: &x) { h.append(contentsOf: $0) } }
        func u16(_ v: UInt16) { var x = v.littleEndian; withUnsafeBytes(of: &x) { h.append(contentsOf: $0) } }
        h.append(contentsOf: Array("RIFF".utf8)); u32(UInt32(36 + pcm.count)); h.append(contentsOf: Array("WAVE".utf8))
        h.append(contentsOf: Array("fmt ".utf8)); u32(16); u16(1); u16(1); u32(UInt32(rate)); u32(UInt32(rate) * 2); u16(2); u16(16)
        h.append(contentsOf: Array("data".utf8)); u32(UInt32(pcm.count))
        h.append(pcm)
        return h
    }
}

// MARK: - One ayah of recitation (never the whole surah)

enum StoryAyahAudio {
    private static let listKey = "story.ayahfiles"          // "<reciter>|<SSSAAA>" for every file this studio downloaded

    static func tracked() -> [String] { UserDefaults.standard.stringArray(forKey: listKey) ?? [] }

    /// The local file for this ayah and reciter; downloads that one ayah if it is not on the phone (bundled and already-downloaded files are used as they are).
    static func ensure(_ s: Int, _ a: Int, rid: String) async -> URL? {
        if let f = Recite.file(s, a, rid: rid) { return f }
        let dst = Recite.dirFor(rid).appendingPathComponent(Recite.key(s, a) + ".mp3")
        for _ in 0..<3 {
            if let (tmp, resp) = try? await URLSession.shared.download(from: Recite.url(s, a, rid: rid)),
               (resp as? HTTPURLResponse)?.statusCode == 200,
               ((try? FileManager.default.attributesOfItem(atPath: tmp.path)[.size] as? NSNumber)?.intValue ?? 0) > 1000 {
                try? FileManager.default.removeItem(at: dst)
                if (try? FileManager.default.moveItem(at: tmp, to: dst)) != nil {
                    var t = tracked()
                    let k = rid + "|" + Recite.key(s, a)
                    if !t.contains(k) { t.append(k); UserDefaults.standard.set(t, forKey: listKey) }
                    return dst
                }
            }
        }
        return nil
    }

    private static func path(_ k: String) -> (url: URL, surah: Int, rid: String)? {
        let p = k.split(separator: "|", maxSplits: 1).map(String.init)
        guard p.count == 2, p[1].count == 6, let s = Int(p[1].prefix(3)) else { return nil }
        return (Recite.dirFor(p[0]).appendingPathComponent(p[1] + ".mp3"), s, p[0])
    }

    static func bytes() -> Int64 {
        tracked().reduce(Int64(0)) { t, k in
            guard let p = path(k), let n = (try? FileManager.default.attributesOfItem(atPath: p.url.path)[.size] as? NSNumber)?.int64Value else { return t }
            return t + n
        }
    }

    /// Deletes the single-ayah files this studio downloaded (a surah the person downloaded whole from the Mushaf is left alone).
    static func clearAll() {
        for k in tracked() {
            guard let p = path(k), !Recite.downloaded(p.surah, rid: p.rid) else { continue }
            try? FileManager.default.removeItem(at: p.url)
        }
        UserDefaults.standard.removeObject(forKey: listKey)
    }
}

// MARK: - Preview sound (ambient + recitation, ducked)

final class StoryPreviewAudio: ObservableObject {
    @Published var playing = false
    private var amb: AVAudioPlayer?
    private var rec: AVAudioPlayer?
    private var timer: Timer?
    private var ambVol: Float = 0.18

    func start(ambient: URL?, ambientVol: Float, recitation: URL?, recitationVol: Float) {
        stop()
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: [.mixWithOthers])
        try? AVAudioSession.sharedInstance().setActive(true)
        ambVol = ambientVol
        if let a = ambient, ambientVol > 0, let p = try? AVAudioPlayer(contentsOf: a) {
            p.numberOfLoops = -1; p.volume = 0; p.prepareToPlay(); p.play()
            p.setVolume(recitation == nil ? ambientVol : ambientVol * 0.55, fadeDuration: 0.8)
            amb = p
        }
        if let r = recitation, let p = try? AVAudioPlayer(contentsOf: r) {
            p.volume = recitationVol; p.prepareToPlay(); p.play()
            rec = p
            timer = Timer.scheduledTimer(withTimeInterval: 0.3, repeats: true) { [weak self] _ in
                guard let self else { return }
                if self.rec?.isPlaying != true { self.stop() }
            }
        }
        playing = amb != nil || rec != nil
    }

    func setVolumes(ambient: Float, recitation: Float) {
        ambVol = ambient
        amb?.volume = rec == nil ? ambient : ambient * 0.55
        rec?.volume = recitation
    }

    func stop() {
        timer?.invalidate(); timer = nil
        amb?.stop(); amb = nil
        rec?.stop(); rec = nil
        if playing { playing = false }
    }
}

// MARK: - Model

final class StoryVideoModel: ObservableObject {
    enum AudioState { case idle, loading, ready, failed, unavailable }

    @Published var sceneID: String = UserDefaults.standard.string(forKey: "story.scene") ?? "" {
        didSet { UserDefaults.standard.set(sceneID, forKey: "story.scene") }
    }
    @Published var reciterID: String = Recite.reciter(for: UserDefaults.standard.string(forKey: "story.reciter")).id {
        didSet { UserDefaults.standard.set(reciterID, forKey: "story.reciter") }
    }
    @Published var withRecitation: Bool = (UserDefaults.standard.object(forKey: "story.withrec") as? Bool) ?? true {
        didSet { UserDefaults.standard.set(withRecitation, forKey: "story.withrec") }
    }
    @Published var ambient: StoryAmbient = StoryAmbient(rawValue: UserDefaults.standard.string(forKey: "story.ambient") ?? "") ?? .scene {
        didSet { UserDefaults.standard.set(ambient.rawValue, forKey: "story.ambient") }
    }
    @Published var ambientVol: Double = (UserDefaults.standard.object(forKey: "story.ambvol") as? Double) ?? 0.18 {
        didSet { UserDefaults.standard.set(ambientVol, forKey: "story.ambvol") }
    }
    @Published var recVol: Double = (UserDefaults.standard.object(forKey: "story.recvol") as? Double) ?? 1.0 {
        didSet { UserDefaults.standard.set(recVol, forKey: "story.recvol") }
    }
    /// «صدى صوت القارئ»: light echo taps on the recitation in the exported story video.
    @Published var echo: Bool = (UserDefaults.standard.object(forKey: "story.echo") as? Bool) ?? false {
        didSet { UserDefaults.standard.set(echo, forKey: "story.echo") }
    }
    @Published var dim: Double = (UserDefaults.standard.object(forKey: "story.dim") as? Double) ?? 0.38 {
        didSet { UserDefaults.standard.set(dim, forKey: "story.dim") }
    }
    @Published var list: [TsbMedia.Bg] = TsbMedia.list()
    @Published var ver = 0
    @Published var audio: AudioState = .idle
    @Published var font: AppFont = AppFont(rawValue: UserDefaults.standard.string(forKey: "story.font") ?? "") ?? .amiri   // studio font, must reach preview + exported video
    @Published var exportProgress: Double? = nil
    @Published var exportError: String? = nil
    @Published var storedBytes: Int64 = StoryAyahAudio.bytes()

    let preview = StoryPreviewAudio()
    private var pendingPreview: Int? = nil
    private var lastExport: (key: String, url: URL)? = nil
    private var posters: [String: UIImage] = [:]

    // MARK: scenes

    var scene: TsbMedia.Bg? { list.first { $0.id == sceneID } }

    /// What plays now: the picked scene when it is on the phone, else the first scene that is (the bundled ones always are).
    var shown: TsbMedia.Shown? {
        if let b = scene, TsbMedia.ready(b) { return TsbMedia.shown(b) }
        if let b = list.first(where: { TsbMedia.ready($0) }) { return TsbMedia.shown(b) }
        return TsbMedia.fallback
    }

    /// Manifest + the small posters only. The big scene files are never fetched here until the person taps a scene.
    func loadScenes() {
        TsbMedia.refresh { [weak self] fresh in
            guard let self else { return }
            if !fresh.isEmpty { self.list = fresh }
            for b in self.list {
                if let p = b.poster, !TsbMedia.has(p) { TsbMedia.fetch(p, expensive: TsbNet.autoExpensive) { _ in self.ver += 1 } }
            }
        }
    }

    func pick(_ b: TsbMedia.Bg) {
        preview.stop()
        sceneID = b.id
        if !TsbMedia.ready(b) { TsbScenes.shared.downloadNow(b) { [weak self] _ in self?.ver += 1 } }
        ver += 1
    }

    func poster(_ b: TsbMedia.Bg) -> UIImage? {
        let key = b.id + (TsbMedia.has(b.poster) ? "d" : "b")
        if let i = posters[key] { return i }
        let url: URL? = (b.poster.flatMap { TsbMedia.has($0) ? TsbMedia.local($0) : nil }) ?? TsbBundled.of(b.id)?.posterURL
        guard let url, let full = UIImage(contentsOfFile: url.path) else { return nil }
        let f = UIGraphicsImageRendererFormat(); f.scale = 1
        let small = UIGraphicsImageRenderer(size: CGSize(width: 124, height: 196), format: f).image { _ in full.draw(in: CGRect(x: 0, y: 0, width: 124, height: 196)) }
        posters[key] = small
        return small
    }

    // MARK: recitation

    var ambientURL: URL? {
        switch ambient {
        case .scene: return shown?.sound
        case .none: return nil
        default: return NatureSynth.file(ambient)
        }
    }

    func recitationURL(_ g: Int?) -> URL? {
        guard withRecitation, let g else { return nil }
        let (s, a) = MushafData.shared.locate(g)
        if Recite.isMossad(reciterID) {
            let f = Recite.surahFile(s, rid: reciterID)
            return FileManager.default.fileExists(atPath: f.path) ? f : nil
        }
        return Recite.file(s, a, rid: reciterID)
    }

    /// Makes sure the recitation of THIS ayah is on the phone (one small file), and tells the screen how it is going.
    func ensureAudio(_ g: Int?) {
        guard withRecitation, let g else { audio = .idle; return }
        let (s, a) = MushafData.shared.locate(g)
        let rid = reciterID
        if Recite.isMossad(rid) {
            // Mossad recorded whole/partial surahs only: download the chosen surah file alone,
            // and say plainly when he has no recitation for these ayat.
            guard Recite.mossadHas(s) else { audio = .unavailable; return }
            if FileManager.default.fileExists(atPath: Recite.surahFile(s, rid: rid).path) { audio = .ready; return }
            audio = .loading
            Task {
                let ok = await ReciteDownloads.shared.downloadMossad(s, priority: true)
                await MainActor.run {
                    if rid == self.reciterID { self.audio = ok ? .ready : .failed }
                    if ok, let g = self.pendingPreview { self.pendingPreview = nil; self.togglePreview(g) }
                }
            }
            return
        }
        if Recite.file(s, a, rid: rid) != nil { audio = .ready; return }
        audio = .loading
        Task {
            let u = await StoryAyahAudio.ensure(s, a, rid: rid)
            await MainActor.run {
                if rid == self.reciterID { self.audio = u == nil ? .failed : .ready }
                self.storedBytes = StoryAyahAudio.bytes()
            }
        }
    }

    func setReciter(_ id: String, _ g: Int?) {
        preview.stop()
        reciterID = id
        ensureAudio(g)
    }

    func clearStored() {
        StoryAyahAudio.clearAll()
        storedBytes = StoryAyahAudio.bytes()
        lastExport = nil
    }

    // MARK: preview sound

    func togglePreview(_ g: Int?) {
        if preview.playing { preview.stop(); return }
        if withRecitation, recitationURL(g) == nil, Recite.isMossad(reciterID), let g {
            pendingPreview = g; ensureAudio(g); return   // download first, then play by itself
        }
        let ambVol: Float = ambient == .none ? 0 : Float(ambientVol)
        preview.start(ambient: ambientURL, ambientVol: ambVol, recitation: recitationURL(g), recitationVol: Float(recVol))
    }

    // MARK: the video

    private func fail(_ m: String) async -> URL? {
        await MainActor.run { self.exportProgress = nil; self.exportError = m }
        return nil
    }

    /// One card of the video: a Quran ayah (or any payload) and an optional manual time on screen (seconds).
    struct Item { var payload: StoryCardPayload; var manualSeconds: Double? = nil }

    /// Longest selection we render: every card is a full-size image held in memory while the file is written.
    static let maxItems = 20

    /// Builds the REAL file that will be saved / shared (the preview plays this very file). Same inputs = same file, reused.
    func makeVideo(items: [Item], aspect: StoryAspect, includeTafsir: Bool) async -> URL? {
        await MainActor.run { self.preview.stop(); self.exportError = nil; self.exportProgress = 0 }
        guard !items.isEmpty else { return await fail(L("لم تُختر أي آية.")) }
        guard items.count <= Self.maxItems else { return await fail(L("الحد الأقصى {0} آية في الفيديو الواحد حفاظاً على ذاكرة الجهاز.", String(Self.maxItems))) }
        let sh = await MainActor.run { self.shown }
        guard let sh, FileManager.default.fileExists(atPath: sh.video.path) else {
            return await fail(L("الخلفية غير محمّلة بعد. اختر خلفية وانتظر اكتمال تحميلها."))
        }
        let rid = reciterID, withRec = withRecitation
        let key = (items.map { "\($0.payload.ayah ?? -1):\($0.payload.text.hashValue)" }
                   + ["continuous-ayah-v4", rid, withRec ? "1" : "0", sh.id, ambient.rawValue, String(ambientVol), String(recVol), String(dim), aspect.rawValue, includeTafsir ? "1" : "0", font.rawValue, echo ? "echo1" : "echo0"]).joined(separator: "|")
        if let l = lastExport, l.key == key, FileManager.default.fileExists(atPath: l.url.path) {
            await MainActor.run { self.exportProgress = nil }
            return l.url
        }
        // recitation: one small file per selected ayah, never the surah
        var recs = [URL?](repeating: nil, count: items.count)
        var recSlices: [(start: Double, dur: Double)?] = Array(repeating: nil, count: items.count)
        if withRec {
            for (i, it) in items.enumerated() {
                guard let g = it.payload.ayah else { continue }
                let (s, a) = MushafData.shared.locate(g)
                if Recite.isMossad(rid) {
                    guard Recite.mossadHas(s) else { return await fail(L("القارئ ليس لديه تلاوة لهذه الآيات")) }
                    // whole/partial surah file, downloaded alone if it is not on the phone yet
                    if !FileManager.default.fileExists(atPath: Recite.surahFile(s, rid: rid).path) {
                        let okDl = await ReciteDownloads.shared.downloadMossad(s, priority: true)
                        guard okDl else { return await fail(L("تعذّر تحميل تلاوة السورة. تحقق من الاتصال وأعد المحاولة.")) }
                    }
                    recs[i] = Recite.surahFile(s, rid: rid)
                    continue
                }
                guard let u = await StoryAyahAudio.ensure(s, a, rid: rid) else {
                    return await fail(L("تعذّر تحميل تلاوة الآية {0}. تحقق من الاتصال وأعد المحاولة.", a.ar))
                }
                recs[i] = u
                await MainActor.run { self.exportProgress = 0.04 * Double(i + 1) / Double(items.count) }
            }
            await MainActor.run { self.storedBytes = StoryAyahAudio.bytes(); self.audio = .ready }
        }
        if withRec, Recite.isMossad(rid), items.count > 1, let f = recs.compactMap({ $0 }).first,
           let g0 = items.first?.payload.ayah {
            // No per-ayah timings exist for Mossad (whole-surah file): slice it in proportion to each
            // ayah's length within the whole surah, so each card appears as its ayah is being recited.
            let (s, _) = MushafData.shared.locate(g0)
            let totalDur = CMTimeGetSeconds((try? await AVURLAsset(url: f).load(.duration)) ?? .zero)
            let allChars = (1...Recite.ayas(s)).map { MushafData.shared.split(MushafData.shared.global(s, $0)).text.count }
            let totalChars = max(1, allChars.reduce(0, +))
            if totalDur.isFinite, totalDur > 1 {
                // Contiguous slices of the one recording: each slice ends exactly where the next begins.
                var starts: [Double] = []
                for it in items {
                    guard let g = it.payload.ayah else { starts.append(0); continue }
                    let a = MushafData.shared.locate(g).1
                    let before = allChars.prefix(max(0, a - 1)).reduce(0, +)
                    starts.append(totalDur * Double(before) / Double(totalChars))
                }
                for (i, it) in items.enumerated() {
                    guard let g = it.payload.ayah else { continue }
                    let a = MushafData.shared.locate(g).1
                    let end = i + 1 < starts.count && starts[i + 1] > starts[i]
                        ? starts[i + 1]
                        : totalDur * Double(allChars.prefix(a).reduce(0, +)) / Double(totalChars)
                    recSlices[i] = (start: starts[i], dur: max(0.4, end - starts[i]))
                }
            }
        }
        // Sharp export: 1080×1920 highest quality for up to 8 ayat (Marco: 720 medium was «مشوشة مرة»).
        // Overlays render at the same scale so text is never upscaled. More ayat -> 720 to bound memory.
        let hiRes = items.count <= 8
        let renderW: CGFloat = hiRes ? 1080 : 720
        // Static frame/background layer: rendered once, stays for the whole video.
        guard let frameOverlay = await MainActor.run(body: {
            StoryCardRenderer.renderOverlay(payload: items[0].payload, aspect: aspect, includeTafsir: includeTafsir, dim: self.dim, font: self.font, scale: renderW / 360, layerMode: 1)
        }) else { return await fail(L("تعذّر تجهيز البطاقة.")) }
        var segs: [StoryVideoExporter.Segment] = []
        for (i, it) in items.enumerated() {
            // The whole ayah at once (Marco cancelled word-by-word): one full text overlay
            // that fades in with its recitation and out at its end, inside the static frame.
            guard let overlay = await MainActor.run(body: {
                StoryCardRenderer.renderOverlay(payload: it.payload, aspect: aspect, includeTafsir: includeTafsir, dim: self.dim, font: self.font, scale: renderW / 360, layerMode: 2)
            }) else { return await fail(L("تعذّر تجهيز البطاقة.")) }
            let tafOverlay: UIImage? = (includeTafsir && it.payload.tafsirSnippet != nil) ? await MainActor.run {
                StoryCardRenderer.renderOverlay(payload: it.payload, aspect: aspect, includeTafsir: includeTafsir, dim: self.dim, font: self.font, scale: renderW / 360, layerMode: 3)
            } : nil
            let chars = it.payload.text.count
            let withTaf = includeTafsir && it.payload.tafsirSnippet != nil
            let auto = Double(min(24, max(6, 4 + chars / 18))) + (withTaf ? 3 : 0)       // time on screen when there is no recitation
            segs.append(.init(overlay: overlay, tafsirOverlay: tafOverlay, recitation: recs[i], autoSeconds: auto, manualSeconds: nil, recStart: recSlices[i]?.start ?? 0, recDur: recSlices[i]?.dur, trimSilence: recSlices[i] == nil))
        }
        let amb: URL? = await MainActor.run { self.ambientURL }
        let input = StoryVideoExporter.Input(
            sceneVideo: sh.video,
            ambient: amb, ambientVol: ambient == .none ? 0 : Float(ambientVol),
            recitationVol: Float(recVol), echo: echo,
            segments: segs, frameOverlay: frameOverlay,
            size: CGSize(width: renderW, height: aspect == .story ? renderW * 16 / 9 : renderW),
            preset: AVAssetExportPresetHighestQuality)
        // Try sharp first, then step down only on failure (never crash, never blurry-by-default).
        let attempts: [(CGSize, String)] = hiRes
            ? [(input.size, AVAssetExportPresetHighestQuality),
               (CGSize(width: 720, height: aspect == .story ? 1280 : 720), AVAssetExportPresetHighestQuality),
               (CGSize(width: 540, height: aspect == .story ? 960 : 540), AVAssetExportPresetMediumQuality)]
            : [(input.size, AVAssetExportPresetHighestQuality),
               (CGSize(width: 540, height: aspect == .story ? 960 : 540), AVAssetExportPresetMediumQuality)]
        for (sz, preset) in attempts {
            var attempt = input
            attempt.size = sz
            attempt.preset = preset
            if let url = try? await StoryVideoExporter.export(attempt, progress: { p in
                DispatchQueue.main.async { self.exportProgress = 0.05 + p * 0.95 }
            }) {
                await MainActor.run { self.lastExport = (key, url); self.exportProgress = nil }
                return url
            }
        }
        return await fail(L("تعذّر إنشاء الفيديو. قلّل عدد الآيات أو جرّب خلفية أخرى ثم حاول مرة أخرى."))
    }
}

// MARK: - Exporter

enum StoryVideoExporter {
    struct Segment {
        var overlay: UIImage
        var tafsirOverlay: UIImage? = nil
        var recitation: URL?
        var autoSeconds: Double
        var manualSeconds: Double?
        var recStart: Double = 0
        var recDur: Double? = nil
        var trimSilence: Bool = true
    }
    struct Input {
        var sceneVideo: URL
        var ambient: URL?
        var ambientVol: Float
        var recitationVol: Float
        var echo: Bool = false
        var segments: [Segment]
        var frameOverlay: UIImage? = nil
        var size: CGSize
        var preset: String = AVAssetExportPresetHighestQuality
    }
    enum Failure: Error { case noVideo, build, export(String) }

    private static func cm(_ s: Double) -> CMTime { CMTime(seconds: s, preferredTimescale: 600) }

    /// Copy with the extension matching the actual container (ftyp -> .m4a, ID3/frame-sync -> .mp3).
    private static func normalizedAudio(_ url: URL) -> URL {
        guard let h = try? FileHandle(forReadingFrom: url), let d = try? h.read(upToCount: 8), d.count >= 3 else { return url }
        try? h.close()
        let b = [UInt8](d)
        let isM4A = b.count >= 8 && b[4] == 0x66 && b[5] == 0x74 && b[6] == 0x79 && b[7] == 0x70
        let want = isM4A ? "m4a" : "mp3"
        if url.pathExtension.lowercased() == want { return url }
        let dst = FileManager.default.temporaryDirectory.appendingPathComponent("tafaul-rec-\(url.deletingPathExtension().lastPathComponent).\(want)")
        if !FileManager.default.fileExists(atPath: dst.path) {
            guard (try? FileManager.default.copyItem(at: url, to: dst)) != nil else { return url }
        }
        return dst
    }

    /// Head/tail silence of a per-ayah file (seconds to keep), so consecutive ayat join as one
    /// continuous recording with no artificial gap. Keeps a 30 ms pad; internal pauses untouched.
    private static func trimmedRange(_ asset: AVURLAsset, fullDur: Double) async -> (start: Double, dur: Double) {
        guard let track = (try? await asset.loadTracks(withMediaType: .audio))?.first,
              let reader = try? AVAssetReader(asset: asset) else { return (0, fullDur) }
        let settings: [String: Any] = [
            AVFormatIDKey: kAudioFormatLinearPCM,
            AVSampleRateKey: 22050,
            AVNumberOfChannelsKey: 1,
            AVLinearPCMBitDepthKey: 16,
            AVLinearPCMIsFloatKey: false,
            AVLinearPCMIsBigEndianKey: false,
            AVLinearPCMIsNonInterleaved: false,
        ]
        let out = AVAssetReaderTrackOutput(track: track, outputSettings: settings)
        guard reader.canAdd(out) else { return (0, fullDur) }
        reader.add(out)
        guard reader.startReading() else { return (0, fullDur) }
        let win = 220  // ~10 ms
        var peaks: [Float] = []
        var cur: Float = 0, cnt = 0
        while let sb = out.copyNextSampleBuffer() {
            guard let bb = CMSampleBufferGetDataBuffer(sb) else { continue }
            var len = 0
            var ptr: UnsafeMutablePointer<Int8>? = nil
            guard CMBlockBufferGetDataPointer(bb, atOffset: 0, lengthAtOffsetOut: nil, totalLengthOut: &len, dataPointerOut: &ptr) == kCMBlockBufferNoErr, let ptr else { continue }
            let n = len / 2
            ptr.withMemoryRebound(to: Int16.self, capacity: n) { p in
                for i in 0..<n {
                    let v = abs(Float(p[i]) / 32768)
                    if v > cur { cur = v }
                    cnt += 1
                    if cnt >= win { peaks.append(cur); cur = 0; cnt = 0 }
                }
            }
        }
        if cnt > 0 { peaks.append(cur) }
        guard let peak = peaks.max(), peak > 0.001 else { return (0, fullDur) }
        let threshold = max(Float(0.004), peak * 0.02)
        guard let first = peaks.firstIndex(where: { $0 > threshold }),
              let last = peaks.lastIndex(where: { $0 > threshold }) else { return (0, fullDur) }
        let winSec = Double(win) / 22050.0
        let start = max(0, Double(first) * winSec - 0.03)
        let end = min(fullDur, Double(last + 1) * winSec + 0.03)
        guard end - start > 0.2 else { return (0, fullDur) }
        return (start, end - start)
    }

    static func export(_ inp: Input, progress: @escaping (Double) -> Void) async throws -> URL {
        // --- sources
        let bg = AVURLAsset(url: inp.sceneVideo)
        guard let bgTrack = try await bg.loadTracks(withMediaType: .video).first else { throw Failure.noVideo }
        let bgDur = CMTimeGetSeconds(try await bg.load(.duration))
        let nat = try await bgTrack.load(.naturalSize)
        let pt = try await bgTrack.load(.preferredTransform)
        guard bgDur.isFinite, bgDur > 0.2, nat.width > 0, nat.height > 0, !inp.segments.isEmpty else { throw Failure.noVideo }

        // --- timeline: recited ayat are ONE continuous recording — a slot lasts exactly its
        // (silence-trimmed) recitation, the next ayah starts the instant the previous ends.
        // No breath, no gap, not even a fraction of a second. Manual times apply only without recitation.
        let fade = 0.45, lead = fade, tail = inp.echo ? 2.2 : 1.4
        struct Slot { var start: Double; var dur: Double; var rec: AVURLAsset?; var recDur: CMTime; var recStart: Double }
        var slots: [Slot] = []
        var cursor = lead
        for sg in inp.segments {
            var rec: AVURLAsset? = nil
            var rd = CMTime.zero
            var slotsTrimStart = sg.recStart
            if let r = sg.recitation {
                // AVFoundation trusts the file extension: a misnamed recitation (AAC saved as .mp3)
                // throws on load and used to fail the whole export. Normalize by content first,
                // and never let one unreadable recitation file throw out of the exporter.
                let a = AVURLAsset(url: Self.normalizedAudio(r))
                let d = (try? await a.load(.duration)) ?? .zero
                if CMTimeGetSeconds(d).isFinite, CMTimeGetSeconds(d) > 0.2 {
                    rec = a
                    if sg.trimSilence, sg.recDur == nil {
                        let tr = await Self.trimmedRange(a, fullDur: CMTimeGetSeconds(d))
                        rd = cm(tr.dur)
                        slotsTrimStart = tr.start
                    } else {
                        let avail = max(0.2, CMTimeGetSeconds(d) - sg.recStart - 0.05)
                        rd = cm(min(sg.recDur ?? avail, avail))
                        slotsTrimStart = sg.recStart
                    }
                }
            }
            // Clamp to the real track: insertTimeRange throws an uncatchable NSException
            // if the range runs past the source, which kills the app on save/export.
            if let recAsset = rec {
                let trackDur = CMTimeGetSeconds((try? await recAsset.load(.duration)) ?? .zero)
                if trackDur.isFinite, trackDur > 0.2 {
                    slotsTrimStart = min(max(0, slotsTrimStart), max(0, trackDur - 0.25))
                    rd = cm(max(0.2, min(CMTimeGetSeconds(rd), trackDur - slotsTrimStart - 0.02)))
                } else { rec = nil; rd = .zero }
            }
            let dur = rec != nil ? max(0.4, CMTimeGetSeconds(rd))
                                 : max(2.5, sg.manualSeconds ?? sg.autoSeconds)
            slots.append(Slot(start: cursor, dur: dur, rec: rec, recDur: rd, recStart: slotsTrimStart))
            cursor += dur
        }
        let total = cursor + tail

        // --- composition: the scene looped to the full length
        let comp = AVMutableComposition()
        guard let vOut = comp.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid) else { throw Failure.build }
        var at = 0.0
        while at < total - 0.001 {
            let seg = min(bgDur, total - at)
            try vOut.insertTimeRange(CMTimeRange(start: CMTime.zero, duration: cm(seg)), of: bgTrack, at: cm(at))
            at += seg
        }

        var mixParams: [AVMutableAudioMixInputParameters] = []
        let speaking = slots.contains { $0.rec != nil }
        let firstRec = slots.first { $0.rec != nil }?.start ?? lead
        let lastEnd = slots.last { $0.rec != nil }.map { $0.start + $0.dur } ?? lead

        // ambient: looped, fades in / out, ducked while any recitation is in the video
        if let am = inp.ambient, inp.ambientVol > 0 {
            let asset = AVURLAsset(url: am)
            if let aTrack = try await asset.loadTracks(withMediaType: .audio).first {
                let aDur = CMTimeGetSeconds(try await asset.load(.duration))
                if aDur.isFinite, aDur > 0.5, let aOut = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid) {
                    var t = 0.0
                    while t < total - 0.001 {
                        let seg = min(aDur, total - t)
                        try aOut.insertTimeRange(CMTimeRange(start: CMTime.zero, duration: cm(seg)), of: aTrack, at: cm(t))
                        t += seg
                    }
                    let p = AVMutableAudioMixInputParameters(track: aOut)
                    let level = inp.ambientVol
                    let duck = level * 0.55
                    p.setVolume(0, at: CMTime.zero)
                    p.setVolumeRamp(fromStartVolume: 0, toEndVolume: level, timeRange: CMTimeRange(start: CMTime.zero, duration: cm(0.8)))
                    // Ramps must NEVER overlap in time: overlapping setVolumeRamp ranges throw an
                    // NSException that kills the app the moment export starts (ambient + recitation).
                    var rampEnd = 0.8
                    if speaking {
                        let duckStart = max(rampEnd, firstRec - 0.4)
                        p.setVolumeRamp(fromStartVolume: level, toEndVolume: duck, timeRange: CMTimeRange(start: cm(duckStart), duration: cm(0.4)))
                        rampEnd = duckStart + 0.4
                        let restoreStart = max(rampEnd, lastEnd)
                        let restoreDur = max(0.1, min(0.8, total - 1.0 - restoreStart))
                        if restoreStart + restoreDur < total {
                            p.setVolumeRamp(fromStartVolume: duck, toEndVolume: level, timeRange: CMTimeRange(start: cm(restoreStart), duration: cm(restoreDur)))
                            rampEnd = restoreStart + restoreDur
                        }
                    }
                    let fadeStart = max(rampEnd, total - 1.5)
                    if fadeStart < total {
                        p.setVolumeRamp(fromStartVolume: speaking ? level : level, toEndVolume: 0,
                                        timeRange: CMTimeRange(start: cm(fadeStart), duration: cm(total - fadeStart)))
                    }
                    mixParams.append(p)
                }
            }
        }

        // recitations: back-to-back, each starts exactly where the previous ended
        if speaking, let rOut = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid) {
            for sl in slots {
                guard let ra = sl.rec, let rTrack = (try? await ra.loadTracks(withMediaType: .audio))?.first else { continue }
                try rOut.insertTimeRange(CMTimeRange(start: cm(sl.recStart), duration: sl.recDur), of: rTrack, at: cm(sl.start))
            }
            let p = AVMutableAudioMixInputParameters(track: rOut)
            p.setVolume(inp.recitationVol, at: CMTime.zero)
            mixParams.append(p)
            // Light echo: the same continuous recitation repeated softer at short delays,
            // one track per tap so inserts never overlap on a single track. Ayah timing
            // and the dry recitation are untouched.
            if inp.echo {
                for (delay, gain) in [(0.18, Float(0.22)), (0.36, Float(0.12)), (0.54, Float(0.06))] {
                    guard let eOut = comp.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid) else { continue }
                    for sl in slots {
                        guard let ra = sl.rec, let rTrack = (try? await ra.loadTracks(withMediaType: .audio))?.first,
                              sl.start + delay + CMTimeGetSeconds(sl.recDur) <= total + 0.001 else { continue }
                        try eOut.insertTimeRange(CMTimeRange(start: cm(sl.recStart), duration: sl.recDur), of: rTrack, at: cm(sl.start + delay))
                    }
                    let ep = AVMutableAudioMixInputParameters(track: eOut)
                    ep.setVolume(inp.recitationVol * gain, at: CMTime.zero)
                    mixParams.append(ep)
                }
            }
        }
        let mix = AVMutableAudioMix()
        mix.inputParameters = mixParams

        // --- picture: aspect-fill the scene into the render size
        let W = inp.size.width, H = inp.size.height
        func apply(_ p: CGPoint) -> CGPoint { CGPoint(x: pt.a * p.x + pt.c * p.y + pt.tx, y: pt.b * p.x + pt.d * p.y + pt.ty) }
        let corners = [CGPoint(x: 0, y: 0), CGPoint(x: nat.width, y: 0), CGPoint(x: 0, y: nat.height), CGPoint(x: nat.width, y: nat.height)].map(apply)
        let minX = corners.map { $0.x }.min() ?? 0, maxX = corners.map { $0.x }.max() ?? nat.width
        let minY = corners.map { $0.y }.min() ?? 0, maxY = corners.map { $0.y }.max() ?? nat.height
        let w0 = max(maxX - minX, 1), h0 = max(maxY - minY, 1)
        let s = max(W / w0, H / h0)
        let cx = minX + w0 / 2, cy = minY + h0 / 2
        let fill = CGAffineTransform(a: pt.a * s, b: pt.b * s, c: pt.c * s, d: pt.d * s, tx: (pt.tx - cx) * s + W / 2, ty: (pt.ty - cy) * s + H / 2)

        let layer = AVMutableVideoCompositionLayerInstruction(assetTrack: vOut)
        layer.setTransform(fill, at: CMTime.zero)
        let instruction = AVMutableVideoCompositionInstruction()
        instruction.timeRange = CMTimeRange(start: CMTime.zero, duration: cm(total))
        instruction.layerInstructions = [layer]

        let vc = AVMutableVideoComposition()
        vc.renderSize = inp.size
        vc.frameDuration = CMTime(value: 1, timescale: 24)
        vc.instructions = [instruction]

        // Static frame/background dim layer: present for the WHOLE video, never fades between ayat.
        // Only the ayah text (and then its tafsir) changes, crossfading quickly at the exact audio boundary.
        let parent = CALayer()
        parent.frame = CGRect(x: 0, y: 0, width: W, height: H)
        let videoLayer = CALayer()
        videoLayer.frame = parent.frame
        parent.addSublayer(videoLayer)
        if let frameImg = inp.frameOverlay {
            let fl = CALayer()
            fl.frame = parent.frame
            fl.contents = frameImg.cgImage
            fl.opacity = 1
            parent.addSublayer(fl)
        }
        func opacityAnim(_ points: [(Double, Double)]) -> CAKeyframeAnimation {
            let a = CAKeyframeAnimation(keyPath: "opacity")
            a.values = points.map { $0.1 }
            var kt = points.map { min(1.0, max(0.0, $0.0 / total)) }
            for i in 1..<kt.count { kt[i] = min(1.0, max(kt[i], kt[i - 1] + 0.0001)) }
            a.keyTimes = kt.map { NSNumber(value: $0) }
            a.beginTime = AVCoreAnimationBeginTimeAtZero
            a.duration = total
            a.isRemovedOnCompletion = false
            a.fillMode = .both
            return a
        }
        let transition = 0.25   // quick, light fade centred on the audio boundary; the frame never moves
        for (i, sl) in slots.enumerated() {
            let isFirst = i == 0, isLast = i == slots.count - 1
            let inStart = isFirst ? max(0, sl.start - fade) : sl.start - transition / 2
            let inEnd = isFirst ? sl.start : sl.start + transition / 2
            let outStart = isLast ? sl.start + sl.dur : sl.start + sl.dur - transition / 2
            let outEnd = isLast ? min(total, sl.start + sl.dur + fade) : sl.start + sl.dur + transition / 2
            // The complete ayah, shown for exactly its recitation slot.
            let card = CALayer()
            card.frame = parent.frame
            card.opacity = 0
            card.contents = inp.segments[i].overlay.cgImage
            card.add(opacityAnim([(0, 0), (inStart, 0), (inEnd, 1), (outStart, 1), (outEnd, 0), (total, 0)]), forKey: "show")
            parent.addSublayer(card)
            // tafsir appears once the ayah is complete, stays with it, leaves with it
            if let taf = inp.segments[i].tafsirOverlay {
                let tl = CALayer()
                tl.frame = parent.frame
                tl.contents = taf.cgImage
                tl.opacity = 0
                let tafIn = sl.start + sl.dur * 0.8
                tl.add(opacityAnim([(0, 0), (tafIn, 0), (sl.start + sl.dur, 1), (max(sl.start + sl.dur, outStart), 1), (outEnd, 0), (total, 0)]), forKey: "tafsir")
                parent.addSublayer(tl)
            }
        }
        vc.animationTool = AVVideoCompositionCoreAnimationTool(postProcessingAsVideoLayer: videoLayer, in: parent)

        // --- export
        let tmp = FileManager.default.temporaryDirectory
        if let old = try? FileManager.default.contentsOfDirectory(atPath: tmp.path) {
            for f in old where f.hasPrefix("tafaul-story-") { try? FileManager.default.removeItem(at: tmp.appendingPathComponent(f)) }
        }
        let out = tmp.appendingPathComponent("tafaul-story-\(UUID().uuidString.prefix(8)).mp4")
        guard let ses = AVAssetExportSession(asset: comp, presetName: inp.preset) else { throw Failure.build }
        ses.outputURL = out
        ses.outputFileType = .mp4
        ses.videoComposition = vc
        ses.audioMix = mixParams.isEmpty ? nil : mix
        ses.shouldOptimizeForNetworkUse = true

        let ticker = Task {
            while !Task.isCancelled {
                progress(Double(ses.progress))
                try? await Task.sleep(nanoseconds: 200_000_000)
            }
        }
        await withCheckedContinuation { (c: CheckedContinuation<Void, Never>) in
            ses.exportAsynchronously { c.resume() }
        }
        ticker.cancel()
        guard ses.status == .completed else { throw Failure.export(ses.error?.localizedDescription ?? "export failed") }
        progress(1)
        return out
    }
}

// MARK: - Preview of the real file

final class StoryPlayerBox: ObservableObject {
    let player: AVPlayer
    private var endObs: NSObjectProtocol?
    init(_ url: URL) {
        player = AVPlayer(url: url)
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: [])
        try? AVAudioSession.sharedInstance().setActive(true)
    }
    func play() {
        player.seek(to: .zero) { [weak self] _ in self?.player.play() }
    }
    func stop() { player.pause() }
}

final class StoryPlayerUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
}

struct StoryPlayerView: UIViewRepresentable {
    let player: AVPlayer
    func makeUIView(context: Context) -> StoryPlayerUIView {
        let v = StoryPlayerUIView()
        v.backgroundColor = .black
        v.playerLayer.player = player
        v.playerLayer.videoGravity = .resizeAspect
        return v
    }
    func updateUIView(_ v: StoryPlayerUIView, context: Context) {}
}

/// Plays the exported MP4 itself — what you watch is exactly what «حفظ» / «مشاركة» will give. Nothing is saved or sent until a button is pressed.
struct StoryVideoPlayerSheet: View {
    let url: URL
    let onSave: () -> Void
    let onShare: () -> Void
    let saved: Bool
    @Environment(\.dismiss) private var dismiss
    @StateObject private var box: VBox<StoryPlayerBox?> = VBox(nil)

    var body: some View {
        NavigationStack {
            VStack(spacing: 14) {
                if let b = box.v {
                    StoryPlayerView(player: b.player)
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .padding(.horizontal, 16)
                } else {
                    Spacer()
                }
                HStack(spacing: 10) {
                    Button { box.v?.play() } label: {
                        Label(L("إعادة التشغيل"), systemImage: "arrow.counterclockwise").font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 11)
                    }
                    .buttonStyle(.bordered)
                    Button { box.v?.stop(); dismiss() } label: {
                        Label(L("رجوع للتعديل"), systemImage: "slider.horizontal.3").font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 11)
                    }
                    .buttonStyle(.bordered)
                }
                .padding(.horizontal, 16)
                HStack(spacing: 10) {
                    Button { onSave() } label: {
                        Label(saved ? L("تم الحفظ") : L("حفظ الفيديو"), systemImage: saved ? "checkmark" : "square.and.arrow.down")
                            .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                    }
                    .buttonStyle(.bordered)
                    Button { box.v?.stop(); onShare() } label: {
                        Label(L("مشاركة الفيديو"), systemImage: "square.and.arrow.up").font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                    }
                    .buttonStyle(.borderedProminent)
                }
                .padding(.horizontal, 16).padding(.bottom, 12)
            }
            .navigationTitle(L("معاينة الفيديو"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { box.v?.stop(); dismiss() } } }
            .onAppear { if box.v == nil { let b = StoryPlayerBox(url); box.v = b; b.play() } }
            .onDisappear { box.v?.stop() }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}

// MARK: - Studio parts

struct StoryShareFile: Identifiable {
    let id = UUID()
    let url: URL
}

/// Live preview: the scene (looping, muted — the Tasbih player) with the card on top.
struct StoryVideoPreview: View {
    @ObservedObject var vm: StoryVideoModel
    let payload: StoryCardPayload
    let aspect: StoryAspect
    let includeTafsir: Bool

    var body: some View {
        let sz = aspect.size
        let k: CGFloat = aspect == .story ? 0.52 : 0.72
        ZStack {
            Color.black
            if let sh = vm.shown {
                TsbVideo(url: sh.video) { }
                    .id(sh.video.path)
                    .frame(width: sz.width * k, height: sz.height * k)
            }
            StoryCardGraphic(payload: payload, theme: .video, aspect: aspect, includeTafsir: includeTafsir, font: vm.font, dim: vm.dim, transparent: true)
                .scaleEffect(k)
                .frame(width: sz.width * k, height: sz.height * k)
        }
        .frame(width: sz.width * k, height: sz.height * k)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(Color.primary.opacity(0.15), lineWidth: 1))
        .shadow(color: .black.opacity(0.22), radius: 12, y: 6)
    }
}

/// Everything the fifth option lets the person control.
struct StoryVideoControls: View {
    @ObservedObject var vm: StoryVideoModel
    @StateObject private var showMossad = VBox<Bool>(false)
    @ObservedObject private var scenes = TsbScenes.shared
    let payload: StoryCardPayload
    let accent: Color

    var body: some View {
        VStack(spacing: 12) {
            sceneBlock
            if payload.ayah != nil { reciterBlock }
            soundBlock
            dimBlock
            previewButton
        }
    }

    private func card<C: View>(_ title: String, _ icon: String, @ViewBuilder _ content: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Label(title, systemImage: icon).font(.subheadline.weight(.bold))
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }

    // MARK: scenes

    private var sceneBlock: some View {
        card(L("الخلفية المتحركة"), "film") {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(vm.list, id: \.id) { b in tile(b) }
                }
                .padding(.vertical, 2)
            }
            Text(verbatim: L("تُحمَّل الخلفية التي تختارها فقط، وتبقى على جوالك."))
                .font(.caption2).foregroundStyle(.secondary)
        }
    }

    private func tile(_ b: TsbMedia.Bg) -> some View {
        let ready = TsbMedia.ready(b)
        let sel = vm.sceneID == b.id
        let prog = scenes.progress[b.id]
        return Button { vm.pick(b) } label: {
            VStack(spacing: 5) {
                ZStack {
                    LinearGradient(colors: [Color(red: 0.11, green: 0.16, blue: 0.23), Color(red: 0.04, green: 0.07, blue: 0.09)], startPoint: .top, endPoint: .bottom)
                    if let img = vm.poster(b) { Image(uiImage: img).resizable().scaledToFill().opacity(ready ? 1 : 0.55) }
                    if !ready {
                        ZStack {
                            Circle().fill(Color.black.opacity(0.55)).frame(width: 26, height: 26)
                            if let prog { ProgressView(value: max(prog, 0.04)).progressViewStyle(.circular).scaleEffect(0.6).tint(.white) }
                            else { Image(systemName: "arrow.down").font(.system(size: 12, weight: .bold)).foregroundStyle(.white) }
                        }
                    }
                }
                .frame(width: 62, height: 98)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(sel ? accent : Color.clear, lineWidth: 2.5))
                Text(verbatim: b.title).font(.system(size: 10.5, weight: sel ? .bold : .medium)).lineLimit(1).minimumScaleFactor(0.7)
                    .foregroundStyle(Color.primary).frame(width: 62)
            }
        }
        .buttonStyle(.plain)
    }

    // MARK: reciter

    private var reciterBlock: some View {
        card(L("التلاوة"), "mic") {
            Toggle(isOn: Binding(get: { vm.withRecitation }, set: { vm.withRecitation = $0; vm.preview.stop(); vm.ensureAudio(payload.ayah) })) {
                Text(verbatim: L("تضمين التلاوة في الفيديو")).font(.subheadline)
            }
            .tint(accent)
            if vm.withRecitation {
                Menu {
                    ForEach(Recite.allReciters) { r in
                        Button { vm.setReciter(r.id, payload.ayah) } label: {
                            if r.id == vm.reciterID { Label(r.nameAr, systemImage: "checkmark") } else { Text(verbatim: r.nameAr) }
                        }
                    }
                } label: {
                    HStack {
                        Text(verbatim: Recite.reciter(for: vm.reciterID).nameAr).font(.subheadline.weight(.semibold))
                        Spacer()
                        Image(systemName: "chevron.up.chevron.down").font(.system(size: 11, weight: .bold))
                    }
                    .foregroundStyle(accent)
                    .padding(.horizontal, 12).padding(.vertical, 10)
                    .background(accent.opacity(0.12), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                if Recite.isMossad(vm.reciterID) {
                    Button { showMossad.v = true } label: {
                        Label(L("السور والأجزاء المتوفرة بصوته"), systemImage: "list.bullet")
                            .font(.footnote.weight(.bold))
                    }
                    .buttonStyle(.bordered)
                    .sheet(isPresented: Binding(get: { showMossad.v }, set: { showMossad.v = $0 })) { MossadAvailabilitySheet() }
                }
                statusLine
                volumeRow(L("مستوى التلاوة"), $vm.recVol, 0.4...1.0)
                if vm.storedBytes > 0 {
                    Button(role: .destructive) { vm.clearStored() } label: {
                        Label(L("حذف التلاوات المحمّلة للستوري") + " (" + Recite.sizeLabel(vm.storedBytes) + ")", systemImage: "trash")
                            .font(.footnote.weight(.semibold))
                    }
                }
            }
        }
    }

    @ViewBuilder private var statusLine: some View {
        switch vm.audio {
        case .loading:
            HStack(spacing: 6) {
                ProgressView().scaleEffect(0.7)
                Text(verbatim: L("جارٍ تحميل التلاوة…") + (Recite.isMossad(vm.reciterID) ? " \(Int((ReciteDownloads.shared.progress[MushafData.shared.locate(payload.ayah ?? 0).0] ?? 0) * 100))٪" : "")).font(.caption)
            }.foregroundStyle(.secondary)
        case .ready:
            Label(L("تلاوة الآية جاهزة على جوالك"), systemImage: "checkmark.circle.fill").font(.caption).foregroundStyle(.green)
        case .failed:
            Button { vm.ensureAudio(payload.ayah) } label: {
                Label(L("تعذّر التحميل — اضغط لإعادة التنزيل"), systemImage: "arrow.clockwise").font(.footnote.weight(.bold))
            }.buttonStyle(.borderedProminent).tint(.orange)
        case .unavailable:
            Label(L("القارئ ليس لديه تلاوة لهذه الآيات"), systemImage: "exclamationmark.circle.fill").font(.caption).foregroundStyle(.orange)
        case .idle:
            Button { vm.ensureAudio(payload.ayah) } label: {
                Label(L("تنزيل التلاوة"), systemImage: "arrow.down.circle.fill").font(.footnote.weight(.bold))
            }.buttonStyle(.borderedProminent)
            .onAppear { vm.ensureAudio(payload.ayah) }   // auto-download the chosen surah/ayah
        }
    }

    // MARK: sounds

    private var soundBlock: some View {
        card(L("الأصوات الطبيعية"), "wind") {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(StoryAmbient.allCases) { a in
                        let sel = vm.ambient == a
                        Button { vm.ambient = a; vm.preview.stop() } label: {
                            Label(L(a.titleKey), systemImage: a.icon)
                                .font(.system(size: 12.5, weight: sel ? .bold : .medium))
                                .padding(.horizontal, 11).padding(.vertical, 8)
                                .foregroundStyle(sel ? Color.white : Color.primary)
                                .background(sel ? accent : Color.primary.opacity(0.08), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            if vm.ambient != .none { volumeRow(L("مستوى الصوت الطبيعي"), $vm.ambientVol, 0.03...0.4) }
            Text(verbatim: L("أصوات طبيعية فقط، بلا موسيقى. تنخفض تلقائياً أثناء التلاوة."))
                .font(.caption2).foregroundStyle(.secondary)
        }
    }

    private func volumeRow(_ title: String, _ value: Binding<Double>, _ range: ClosedRange<Double>) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(verbatim: title).font(.caption).foregroundStyle(.secondary)
            Slider(value: value, in: range) { _ in
                vm.preview.setVolumes(ambient: vm.ambient == .none ? 0 : Float(vm.ambientVol), recitation: Float(vm.recVol))
            }
            .tint(accent)
        }
    }

    // MARK: dim + preview

    private var dimBlock: some View {
        card(L("تعتيم الخلفية"), "circle.lefthalf.filled") {
            Slider(value: $vm.dim, in: 0.1...0.75).tint(accent)
        }
    }

    private var previewButton: some View {
        Button { vm.togglePreview(payload.ayah) } label: {
            Label(vm.preview.playing ? L("إيقاف معاينة الصوت") : L("معاينة الصوت"), systemImage: vm.preview.playing ? "stop.fill" : "speaker.wave.2.fill")
                .font(.subheadline.weight(.semibold))
                .frame(maxWidth: .infinity).padding(.vertical, 11)
        }
        .buttonStyle(.bordered)
        .tint(accent)
    }
}

// MARK: - «حمّل تطبيق تفاؤل»

/// The official links, as the app already holds them: the channel from the server config (fallback: the channel the app already links to),
/// the download link from the server's version record (fallback: the share URL set in About / the dashboard). Nothing is invented here.
enum AppPromo {
    static var channel: URL { AppInfo.channelURL ?? LocalOnly51.telegram }
    static var download: URL { AppLinks.url(AppLinks.downloadKey) ?? Remote.shared.config.latest?.downloadURL ?? AppInfo.shareURL }
    static var handle: String {
        let p = channel.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return p.isEmpty ? channel.host ?? "" : "@" + p
    }
    static func short(_ u: URL) -> String {
        (u.host ?? "") + (u.path == "/" ? "" : u.path)
    }
    static var blurb: String { L("أذكار، مصحف، مواقيت صلاة وعادات — بدون حسابات، وكل بياناتك على جوالك.") }
    static var shareText: String { AppInfo.shareText + "\n" + channel.absoluteString + "\n" + download.absoluteString }

    /// Telegram's own share page: opens the Telegram app (or the web) with the link and text ready to send.
    static var telegramShareURL: URL? {
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        guard let u = download.absoluteString.addingPercentEncoding(withAllowedCharacters: allowed),
              let t = (AppInfo.shareText + "\n" + channel.absoluteString).addingPercentEncoding(withAllowedCharacters: allowed) else { return nil }
        return URL(string: "https://t.me/share/url?url=\(u)&text=\(t)")
    }
}

struct AppPromoGraphic: View {
    private let gold = Color(red: 0.91, green: 0.76, blue: 0.43)
    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.04, green: 0.06, blue: 0.09), Color(red: 0.08, green: 0.12, blue: 0.18), Color(red: 0.03, green: 0.05, blue: 0.08)],
                           startPoint: .topLeading, endPoint: .bottomTrailing)
            RadialGradient(colors: [gold.opacity(0.22), .clear], center: UnitPoint(x: 0.5, y: 0.28), startRadius: 10, endRadius: 260)
            RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(gold.opacity(0.42), lineWidth: 1).padding(16)
            RoundedRectangle(cornerRadius: 10, style: .continuous).strokeBorder(gold.opacity(0.2), lineWidth: 0.6).padding(21)
            VStack(spacing: 14) {
                Spacer(minLength: 20)
                Canvas { ctx, size in
                    let c = CGPoint(x: size.width / 2, y: size.height / 2)
                    let star = TafaulShape.octagram(c, 52)
                    ctx.fill(star, with: .color(gold.opacity(0.14)))
                    ctx.stroke(star, with: .color(gold), lineWidth: 1.4)
                    TafaulShape.sun(&ctx, c, 46, gold)
                }
                .frame(width: 120, height: 120)
                Text(verbatim: L("تفاؤل")).font(.custom("Tajawal-Bold", size: 40)).foregroundStyle(Color.white)
                Text(verbatim: AppPromo.blurb)
                    .font(.custom("Tajawal-Medium", size: 14)).foregroundStyle(Color.white.opacity(0.85))
                    .multilineTextAlignment(.center).padding(.horizontal, 36).fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 10)
                VStack(spacing: 8) {
                    link("paperplane.fill", L("قناة تفاؤل على تيليجرام"), AppPromo.handle + "  ·  " + AppPromo.short(AppPromo.channel))
                    link("arrow.down.circle.fill", L("رابط تحميل التطبيق"), AppPromo.short(AppPromo.download))
                }
                .padding(.horizontal, 32)
                Spacer(minLength: 30)
            }
        }
        .frame(width: 360, height: 640)
        .clipped()
        .environment(\.layoutDirection, Lang.direction)
    }

    private func link(_ icon: String, _ title: String, _ value: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 16)).foregroundStyle(gold)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: title).font(.custom("Tajawal-Bold", size: 11)).foregroundStyle(gold)
                Text(verbatim: value).font(.system(size: 11.5, weight: .medium)).foregroundStyle(Color.white.opacity(0.9))
                    .environment(\.layoutDirection, .leftToRight).lineLimit(1).minimumScaleFactor(0.7)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12).padding(.vertical, 9)
        .background(Color.white.opacity(0.07), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(gold.opacity(0.25), lineWidth: 0.6))
    }
}

struct AppPromoSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @StateObject private var shareItem = VBox<ShareItem?>(nil)
    @EnvironmentObject var themeStore: ThemeStore
    @Environment(\.colorScheme) private var scheme

    @MainActor private func image() -> UIImage? {
        let r = ImageRenderer(content: AppPromoGraphic())
        r.scale = 3
        return r.uiImage
    }

    var body: some View {
        let accent = themeStore.palette.accent(dark: scheme == .dark)
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    AppPromoGraphic()
                        .scaleEffect(0.62)
                        .frame(width: 360 * 0.62, height: 640 * 0.62)
                        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .shadow(color: .black.opacity(0.22), radius: 12, y: 6)
                    Button {
                        if let u = AppPromo.telegramShareURL { openURL(u) }
                    } label: {
                        Label(L("مشاركة عبر تيليجرام"), systemImage: "paperplane.fill")
                            .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Color(red: 0.16, green: 0.63, blue: 0.87))
                    HStack(spacing: 10) {
                        Button {
                            if let img = image() { shareItem.v = ShareItem(items: [img, AppPromo.shareText]) }
                        } label: {
                            Label(L("مشاركة البطاقة"), systemImage: "square.and.arrow.up")
                                .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                        }
                        .buttonStyle(.bordered).tint(accent)
                        Button { openURL(AppPromo.channel) } label: {
                            Label(L("افتح القناة"), systemImage: "arrow.up.right.square")
                                .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                        }
                        .buttonStyle(.bordered).tint(accent)
                    }
                }
                .padding(16)
            }
            .navigationTitle(L("حمّل تطبيق تفاؤل"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
        .sheet(item: $shareItem.v) { item in ShareHubSheet(items: item.items) }
    }
}

// MARK: - روابط التطبيق (editable without touching the code)

/// Links the owner types in «حول التطبيق ▸ روابط التطبيق». They are kept on this phone and win over the server's values; empty = back to the server / default.
enum AppLinks {
    static let channelKey = "telegram_channel_url"
    static let downloadKey = "download_url"
    private static func k(_ key: String) -> String { "applinks." + key }

    static func override(_ key: String) -> String? {
        guard key == channelKey || key == downloadKey || key == "share_url" else { return nil }
        let s = (UserDefaults.standard.string(forKey: k(key)) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return nil }
        if key == "share_url" { return UserDefaults.standard.string(forKey: k(downloadKey)).flatMap { $0.isEmpty ? nil : $0 } }
        return s
    }
    static func url(_ key: String) -> URL? {
        guard let s = override(key), let u = URL(string: s), u.scheme?.lowercased() == "https", u.host != nil else { return nil }
        return u
    }
    static func stored(_ key: String) -> String { UserDefaults.standard.string(forKey: k(key)) ?? "" }
    static func set(_ key: String, _ v: String) {
        let t = v.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { UserDefaults.standard.removeObject(forKey: k(key)) } else { UserDefaults.standard.set(t, forKey: k(key)) }
    }
    /// nil = valid (or empty); otherwise the reason.
    static func check(_ key: String, _ v: String) -> String? {
        let t = v.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { return nil }
        guard let u = URL(string: t), u.scheme?.lowercased() == "https", let h = u.host?.lowercased() else { return L("الرابط يجب أن يبدأ بـ https://") }
        if key == channelKey, !(h == "t.me" || h == "telegram.me" || h.hasSuffix(".t.me")) { return L("رابط تيليجرام يجب أن يكون من t.me") }
        return nil
    }
}

struct AppLinksView: View {
    @StateObject private var channel = VBox<String>(AppLinks.stored(AppLinks.channelKey))
    @StateObject private var download = VBox<String>(AppLinks.stored(AppLinks.downloadKey))
    @StateObject private var savedNote = VBox<Bool>(false)

    private func field(_ title: String, _ key: String, _ box: VBox<String>, _ hint: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(verbatim: title).font(.subheadline.weight(.semibold))
            TextField("https://", text: Binding(get: { box.v }, set: { box.v = $0; savedNote.v = false }))
                .textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.URL)
                .environment(\.layoutDirection, .leftToRight)
            if let e = AppLinks.check(key, box.v) { Text(verbatim: e).font(.caption).foregroundStyle(.red) }
            else { Text(verbatim: hint).font(.caption).foregroundStyle(.secondary) }
        }
    }

    var body: some View {
        Form {
            Section {
                field(L("رابط قناة تيليجرام"), AppLinks.channelKey, channel, L("الافتراضي: ") + AppPromo.channel.absoluteString)
                field(L("رابط تحميل التطبيق"), AppLinks.downloadKey, download, L("الافتراضي: ") + AppPromo.download.absoluteString)
            } footer: { Text(verbatim: L("تظهر هذه الروابط في تذييل بطاقات الستوري وبطاقة «حمّل تطبيق تفاؤل» وفي المشاركة. اترك الخانة فارغة للرجوع إلى القيمة الافتراضية.")) }
            Section {
                Button {
                    guard AppLinks.check(AppLinks.channelKey, channel.v) == nil, AppLinks.check(AppLinks.downloadKey, download.v) == nil else { return }
                    AppLinks.set(AppLinks.channelKey, channel.v)
                    AppLinks.set(AppLinks.downloadKey, download.v)
                    savedNote.v = true
                } label: { Label(savedNote.v ? L("تم الحفظ") : L("حفظ"), systemImage: savedNote.v ? "checkmark" : "tray.and.arrow.down") }
                Button(role: .destructive) {
                    channel.v = ""; download.v = ""
                    AppLinks.set(AppLinks.channelKey, ""); AppLinks.set(AppLinks.downloadKey, "")
                    savedNote.v = false
                } label: { Label(L("إعادة الافتراضي"), systemImage: "arrow.uturn.backward") }
            }
        }
        .navigationTitle(L("روابط التطبيق"))
        .navigationBarTitleDisplayMode(.inline)
    }
}
