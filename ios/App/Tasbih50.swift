
import SwiftUI
import UIKit
import AVFAudio

// v5.0 beta (b39) — المسبحة redesign: moving backgrounds from the server (cached on the phone), beads on a string, sounds.
// Server: <Backend base>/tasbih/manifest.json {"version":1,"backgrounds":[{"id","video","poster","sound"}]} (paths relative to the manifest URL).
// New backgrounds are added on the server — no app update. Bundled fallback: tsb_fallback.mp4 / tsb_amb.m4a.

enum TsbMedia {
    static let manifestURL = URL(string: "https://tafaul-api.sites.tab.bot/tasbih/v2/manifest.json")!
    static let fallbackID = "storm_sea"
    /// v5.3 (b42): + names (scene picker) and an optional lighter "video_lite" (data saver).
    struct Bg { let id: String; let video: URL; let poster: URL?; let sound: URL?; var occ: [String] = []; var name: [String: String] = [:]; var lite: URL? = nil
        var title: String { name[Lang.current.rawValue] ?? (Lang.isArabic ? name["ar"] : name["en"]) ?? name["ar"] ?? name["en"] ?? id }
    }
    struct Shown: Equatable { let id: String; let video: URL; let poster: URL?; let sound: URL?; let fallback: Bool }
    static var dir: URL {
        let d = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("tasbih", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }
    static var mfile: URL { dir.appendingPathComponent("manifest.json") }
    static var refreshedAt: Date = .distantPast
    static var inFlight = Set<URL>()

    static func parse(_ data: Data) -> [Bg] {
        guard let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any], let a = o["backgrounds"] as? [[String: Any]] else { return [] }
        return a.compactMap { d in
            guard let id = d["id"] as? String, !id.isEmpty, let v = d["video"] as? String, !v.isEmpty, (d["disabled"] as? Bool) != true,
                  let vu = URL(string: v, relativeTo: manifestURL)?.absoluteURL else { return nil }
            func u(_ k: String) -> URL? { (d[k] as? String).flatMap { $0.isEmpty ? nil : URL(string: $0, relativeTo: manifestURL)?.absoluteURL } }
            // v5.2 (b41): optional "occasion": "friday" or ["eid-fitr","eid-adha"] — untagged = the general pool
            var occ: [String] = []
            if let o = d["occasion"] as? String { occ = [o] } else if let a = d["occasion"] as? [String] { occ = a } else if let a = d["occasions"] as? [String] { occ = a }
            var names: [String: String] = [:]
            if let n = d["name"] as? [String: String] { names = n } else if let n = d["name"] as? String, !n.isEmpty { names = ["ar": n] }
            return Bg(id: id, video: vu, poster: u("poster"), sound: u("sound"), occ: occ.map(norm).filter { !$0.isEmpty }, name: names, lite: u("video_lite"))
        }
    }
    /// v5.2: manifest top-level "occasion_override" (forces an occasion for testing / special days); "" or missing = none.
    static func override(_ data: Data?) -> String? {
        guard let data, let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any], let s = o["occasion_override"] as? String else { return nil }
        let n = norm(s)
        return n.isEmpty ? nil : n
    }
    static func cachedOverride() -> String? { override(try? Data(contentsOf: mfile)) }
    static let occAliases = ["flag.ramadan_theme": "ramadan", "ramadan_theme": "ramadan"]
    static func norm(_ s: String) -> String {
        let k = s.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return occAliases[k] ?? k
    }
    /// Active occasions, strongest first: manifest override → dashboard flags «tasbih_occasion_<id>» (on) → the theme in effect
    /// (forced occasion / pack theme, the one picked, or the legacy ramadan_theme flag) → «friday» on Fridays (local time).
    static func occasions(override: String?, flags: [String: Bool], theme: String?, date: Date = Date()) -> [String] {
        var c: [String] = []
        func add(_ s: String?) { if let s { let n = norm(s); if !n.isEmpty && !c.contains(n) { c.append(n) } } }
        add(override)
        for k in flags.keys.sorted() where flags[k] == true && k.hasPrefix("tasbih_occasion_") { add(String(k.dropFirst("tasbih_occasion_".count))) }
        add(theme)
        if Calendar(identifier: .gregorian).component(.weekday, from: date) == 6 { add("friday") }
        return c
    }
    /// The pool to pick from: backgrounds tagged with the first active occasion that has any; else the untagged ones
    /// (a manifest with no "occasion" fields → every background, exactly as b40).
    static func pool(_ list: [Bg], occasions: [String]) -> (pool: [Bg], occasion: String?) {
        for o in occasions {
            let p = list.filter { $0.occ.contains(o) }
            if !p.isEmpty { return (p, o) }
        }
        let g = list.filter { $0.occ.isEmpty }
        return (g.isEmpty ? list : g, nil)
    }
    static func cached() -> [Bg] { (try? Data(contentsOf: mfile)).map(parse) ?? [] }
    static func local(_ url: URL) -> URL {
        var hv: UInt64 = 0xcbf29ce484222325   // FNV-1a (no CryptoKit: no new framework)
        for b in url.absoluteString.utf8 { hv ^= UInt64(b); hv = hv &* 0x100000001b3 }
        let h = String(hv, radix: 16)
        let ext = url.pathExtension.isEmpty ? "bin" : url.pathExtension
        return dir.appendingPathComponent("\(h).\(ext)")
    }
    static func has(_ url: URL?) -> Bool {
        guard let url else { return false }
        let p = local(url).path
        guard FileManager.default.fileExists(atPath: p), let a = try? FileManager.default.attributesOfItem(atPath: p) else { return false }
        return ((a[.size] as? NSNumber)?.intValue ?? 0) > 0
    }
    /// v5.3: the scenes to choose from — the cached manifest, or (first launch, never online) the scenes bundled in the app.
    static func list() -> [Bg] { let c = cached(); return c.isEmpty ? TsbBundled.bgs() : c }
    /// v5.3: playable offline = the full or the lite file is on the phone, or the scene is bundled in the app.
    static func ready(_ b: Bg) -> Bool { has(b.video) || has(b.lite) || TsbBundled.of(b.id) != nil }
    static func downloaded(_ b: Bg) -> Bool { has(b.video) || has(b.lite) }
    static func shown(_ b: Bg) -> Shown {
        let bu = TsbBundled.of(b.id)
        let v: URL? = has(b.video) ? local(b.video) : (has(b.lite) ? local(b.lite!) : nil)
        let p: URL? = has(b.poster) ? local(b.poster!) : bu?.posterURL
        let s: URL? = has(b.sound) ? local(b.sound!) : bu?.soundURL
        if let v { return Shown(id: b.id, video: v, poster: p, sound: s, fallback: false) }
        if let bu, let bv = bu.videoURL { return Shown(id: b.id, video: bv, poster: p, sound: s, fallback: false) }
        return Shown(id: b.id, video: local(b.video), poster: p, sound: s, fallback: false)
    }
    static var fallback: Shown? {
        guard let v = Bundle.main.url(forResource: "tsb_fallback", withExtension: "mp4") else { return nil }
        return Shown(id: fallbackID, video: v, poster: Bundle.main.url(forResource: "tsb_fallback_poster", withExtension: "jpg"), sound: Bundle.main.url(forResource: "tsb_amb", withExtension: "m4a"), fallback: true)
    }
    /// Random, never the one shown last time.
    static func pick(_ list: [Bg], last: String?) -> Bg? {
        let pool = list.filter { $0.id != last }
        return (pool.isEmpty ? list : pool).randomElement()
    }
    /// v5.3 (b42): [expensive] false = Wi‑Fi only (the system refuses cellular / personal hotspot for this request; no new framework);
    /// an interrupted download keeps its resume data on disk and continues next time. [progress] gets 0…1 on the main thread.
    static func fetch(_ url: URL, expensive: Bool = true, progress: ((Double) -> Void)? = nil, _ done: @escaping (URL?) -> Void = { _ in }) {
        let f = local(url)
        if has(url) { done(f); return }
        if inFlight.contains(url) { return }
        inFlight.insert(url)
        let rf = f.appendingPathExtension("resume")
        let session = TsbNet.session(expensive: expensive)
        let finish: (URL?, URLResponse?, Error?) -> Void = { tmp, resp, err in
            var ok: URL? = nil
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            if let tmp, code == 200 || code == 206 {
                try? FileManager.default.removeItem(at: f)
                if (try? FileManager.default.moveItem(at: tmp, to: f)) != nil { ok = f }
                try? FileManager.default.removeItem(at: rf)
            } else if let data = (err as NSError?)?.userInfo[NSURLSessionDownloadTaskResumeData] as? Data {
                try? data.write(to: rf, options: .atomic)
            }
            DispatchQueue.main.async { inFlight.remove(url); done(ok) }
        }
        let task: URLSessionDownloadTask
        if let rd = try? Data(contentsOf: rf) { task = session.downloadTask(withResumeData: rd, completionHandler: finish) }
        else { var req = URLRequest(url: url); req.timeoutInterval = 25; task = session.downloadTask(with: req, completionHandler: finish) }
        if let progress {
            let t = Timer(timeInterval: 0.25, repeats: true) { tm in
                if task.state == .completed || task.state == .canceling { tm.invalidate(); return }
                let tot = task.countOfBytesExpectedToReceive
                if tot > 0 { progress(min(1, Double(task.countOfBytesReceived) / Double(tot))) }
            }
            RunLoop.main.add(t, forMode: .common)
        }
        task.resume()
    }
    static func busy(_ url: URL) -> Bool { inFlight.contains(url) }
    /// Fresh manifest (at most every 10 min).
    static func refresh(_ done: @escaping ([Bg]) -> Void) {
        if Date().timeIntervalSince(refreshedAt) < 600 { done(cached()); return }
        var c = URLComponents(url: manifestURL, resolvingAgainstBaseURL: false)!
        c.queryItems = [URLQueryItem(name: "v", value: String(Int(Date().timeIntervalSince1970 / 600)))]
        var req = URLRequest(url: c.url!); req.timeoutInterval = 10
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            var list = cached()
            if let data, (resp as? HTTPURLResponse)?.statusCode == 200 {
                let fresh = parse(data)
                if !fresh.isEmpty { try? data.write(to: mfile, options: .atomic); list = fresh; refreshedAt = Date() }
            }
            DispatchQueue.main.async { done(list) }
        }.resume()
    }
}

final class TsbAudio {
    static let shared = TsbAudio()
    var muted: Bool {
        get { UserDefaults.standard.bool(forKey: "tsb.muted") }
        set { UserDefaults.standard.set(newValue, forKey: "tsb.muted"); newValue ? pauseAmbient() : resumeAmbient() }
    }
    private var taps: [AVAudioPlayer] = []
    private var tapIdx = 0
    private var done: AVAudioPlayer?
    private var amb: AVAudioPlayer?
    private var ambURL: URL?
    private var active = false
    func prepare() {
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: [.mixWithOthers])
        try? AVAudioSession.sharedInstance().setActive(true)
        if taps.isEmpty {
            // v5.1: soft glass ticks (3 variants, 2 players each so fast taps overlap); the old wooden click if they are missing
            var urls = ["tsb_tick1", "tsb_tick2", "tsb_tick3"].compactMap { Bundle.main.url(forResource: $0, withExtension: "wav") }
            if urls.isEmpty, let u = Bundle.main.url(forResource: "tsb_tap", withExtension: "wav") { urls = [u] }
            taps = (0..<6).compactMap { i in let p = try? AVAudioPlayer(contentsOf: urls[i % max(urls.count, 1)]); p?.enableRate = true; p?.prepareToPlay(); return p }
        }
        if done == nil, let u = Bundle.main.url(forResource: "tsb_cue", withExtension: "wav") ?? Bundle.main.url(forResource: "tsb_complete", withExtension: "wav") { done = try? AVAudioPlayer(contentsOf: u); done?.prepareToPlay() }
    }
    func tap() {
        guard !muted, !taps.isEmpty else { return }
        let p = taps[tapIdx % taps.count]; tapIdx += 1
        p.currentTime = 0; p.volume = 0.7; p.rate = Float.random(in: 0.96...1.04); p.play()
    }
    func complete() { guard !muted else { return }; done?.currentTime = 0; done?.play() }
    func ambient(_ url: URL?) {
        active = true
        if url == ambURL, amb != nil { if !muted { amb?.play() }; return }
        amb?.stop(); amb = nil; ambURL = url
        guard let url, let p = try? AVAudioPlayer(contentsOf: url) else { return }
        p.numberOfLoops = -1; p.volume = 0
        amb = p
        if !muted { p.play(); p.setVolume(0.26, fadeDuration: 1.2) }
    }
    func pauseAmbient() { amb?.pause() }
    func resumeAmbient() { guard active, !muted, let p = amb else { return }; p.play(); p.setVolume(0.26, fadeDuration: 0.8) }
    func leave() { active = false; amb?.stop(); amb = nil; ambURL = nil }
}

/// Looping, muted, aspect-fill video; pauses in the background.
/// AVFoundation's player classes are looked up at run time (dlopen + NSClassFromString) so the app binary links no new framework.
final class TsbPlayerView: UIView {
    private static let avLoaded: Bool = { dlopen("/System/Library/Frameworks/AVFoundation.framework/AVFoundation", RTLD_NOW) != nil }()
    override class var layerClass: AnyClass { _ = avLoaded; return NSClassFromString("AVPlayerLayer") ?? super.layerClass }
    private var player: NSObject?
    private var looper: NSObject?
    private var obs: [NSObjectProtocol] = []
    private var poll: Timer?
    var onReady: (() -> Void)?
    private func cls(_ n: String) -> NSObject.Type? { _ = TsbPlayerView.avLoaded; return NSClassFromString(n) as? NSObject.Type }
    func load(_ url: URL) {
        guard let itemC = cls("AVPlayerItem"), let qpC = cls("AVQueuePlayer"), let loopC = cls("AVPlayerLooper"),
              layer.responds(to: NSSelectorFromString("setPlayer:")) else { return }
        guard let item = itemC.perform(NSSelectorFromString("playerItemWithURL:"), with: url)?.takeUnretainedValue() as? NSObject else { return }
        let p = qpC.init()
        p.setValue(true, forKey: "muted")
        p.setValue(false, forKey: "preventsDisplaySleepDuringVideoPlayback")
        looper = loopC.perform(NSSelectorFromString("playerLooperWithPlayer:templateItem:"), with: p, with: item)?.takeUnretainedValue() as? NSObject
        layer.setValue(p, forKey: "player")
        layer.setValue("AVLayerVideoGravityResizeAspectFill", forKey: "videoGravity")
        player = p
        _ = p.perform(NSSelectorFromString("play"))
        var n = 0
        poll = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] tm in
            n += 1
            guard let self else { tm.invalidate(); return }
            if (self.layer.value(forKey: "readyForDisplay") as? Bool) == true || n > 80 { tm.invalidate(); self.poll = nil; self.onReady?() }
        }
        let nc = NotificationCenter.default
        obs.append(nc.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in self?.pause(); TsbAudio.shared.pauseAmbient() })
        obs.append(nc.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { [weak self] _ in self?.play(); TsbAudio.shared.resumeAmbient() })
    }
    func play() { _ = player?.perform(NSSelectorFromString("play")) }
    func pause() { _ = player?.perform(NSSelectorFromString("pause")) }
    func stop() {
        poll?.invalidate(); poll = nil
        pause()
        _ = looper?.perform(NSSelectorFromString("disableLooping")); looper = nil
        if layer.responds(to: NSSelectorFromString("setPlayer:")) { layer.setValue(nil, forKey: "player") }
        player = nil
        obs.forEach { NotificationCenter.default.removeObserver($0) }; obs = []
    }
    deinit { stop() }
}

struct TsbVideo: UIViewRepresentable {
    let url: URL
    var onReady: () -> Void
    func makeUIView(context: Context) -> TsbPlayerView {
        let v = TsbPlayerView(); v.backgroundColor = .clear; v.onReady = onReady; v.load(url); return v
    }
    func updateUIView(_ v: TsbPlayerView, context: Context) {}
    static func dismantleUIView(_ v: TsbPlayerView, coordinator: ()) { v.stop() }
}

struct TsbBackground: View {
    let shown: TsbMedia.Shown
    @StateObject private var ready = Box(false)
    var body: some View {
        ZStack {
            Color(red: 0.02, green: 0.016, blue: 0.05)
            if let p = shown.poster, let img = UIImage(contentsOfFile: p.path) {
                Image(uiImage: img).resizable().scaledToFill()
            }
            TsbVideo(url: shown.video) { withAnimation(.easeOut(duration: 0.7)) { ready.v = true } }
                .opacity(ready.v ? 1 : 0)
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

/// Beads on a hanging, gently waving string. `phase` grows by 1 per tap (animated with a spring).
struct TsbBeads: View, Animatable {
    var phase: Double
    var markerBase: Double
    var target: Int
    var accent: Color
    var animatableData: Double { get { phase } set { phase = newValue } }
    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, n = 140
            var xs = [CGFloat](repeating: 0, count: n + 1), ys = xs, ls = xs
            let top = h * 0.18, sag = h * 0.52, wave = h * 0.06
            for i in 0...n {
                let u = CGFloat(i) / CGFloat(n)
                let x = -0.1 * w + u * 1.2 * w
                let q = (x / w) * 2 - 1
                xs[i] = x; ys[i] = top + sag * (1 - q * q) + wave * sin(u * .pi * 3)
                if i > 0 { ls[i] = ls[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]) }
            }
            let total = ls[n]
            func at(_ s: CGFloat) -> CGPoint {
                var lo = 0, hi = n
                while hi - lo > 1 { let m = (lo + hi) / 2; if ls[m] < s { lo = m } else { hi = m } }
                let f = min(max((s - ls[lo]) / max(ls[hi] - ls[lo], 0.001), 0), 1)
                return CGPoint(x: xs[lo] + (xs[hi] - xs[lo]) * f, y: ys[lo] + (ys[hi] - ys[lo]) * f)
            }
            var path = Path(); path.move(to: CGPoint(x: xs[0], y: ys[0])); for i in 1...n { path.addLine(to: CGPoint(x: xs[i], y: ys[i])) }
            ctx.stroke(path, with: .color(.white.opacity(0.18)), style: StrokeStyle(lineWidth: 4, lineCap: .round))
            ctx.stroke(path, with: .color(Color(red: 0.91, green: 0.85, blue: 0.72).opacity(0.75)), style: StrokeStyle(lineWidth: 1.6, lineCap: .round))
            let r = min(w * 0.052, h * 0.15), gap = r * 2.18, lc = total / 2
            let base = Int(floor(phase)), count = Int(total / gap) / 2 + 3
            let wood = Color(red: 0.61, green: 0.36, blue: 0.18), woodHi = Color(red: 0.95, green: 0.78, blue: 0.58), woodDark = Color(red: 0.23, green: 0.12, blue: 0.05)
            for k in (base - count)...(base + count) {
                let s = lc + CGFloat(Double(k) - phase) * gap
                if s < -r || s > total + r { continue }
                let p = at(min(max(s, 0), total))
                let d = (s - lc) / (gap * 1.1)
                let near = exp(-(d * d))
                let rr = r * (1 + 0.28 * near)
                let idx = k - Int(markerBase.rounded())
                let marker = target > 0 && ((idx % target) + target) % target == 0
                let hiPt = CGPoint(x: p.x - rr * 0.38, y: p.y - rr * 0.42)
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - rr * 1.02, y: p.y + rr * 0.28 - rr * 1.02, width: rr * 2.04, height: rr * 2.04)), with: .color(.black.opacity(0.35)))
                if near > 0.5 {
                    ctx.fill(Path(ellipseIn: CGRect(x: p.x - rr * 2.3, y: p.y - rr * 2.3, width: rr * 4.6, height: rr * 4.6)),
                             with: .radialGradient(Gradient(colors: [accent.opacity(0.45 * near), .clear]), center: p, startRadius: 0, endRadius: rr * 2.3))
                }
                let cols: [Color] = marker ? [.white, accent, accent.opacity(0.55)] : [woodHi, wood, woodDark]
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - rr, y: p.y - rr, width: rr * 2, height: rr * 2)),
                         with: .radialGradient(Gradient(colors: cols), center: hiPt, startRadius: 0, endRadius: rr * 1.55))
                let hr = rr * 0.18
                ctx.fill(Path(ellipseIn: CGRect(x: hiPt.x - hr, y: hiPt.y - hr, width: hr * 2, height: hr * 2)), with: .color(.white.opacity(0.55)))
            }
        }
    }
}

enum TsbText {
    static let translit = ["Subḥān Allāh", "Al-ḥamdu lillāh", "Allāhu Akbar", "Lā ilāha illā Allāh", "Astaghfiru Allāh"]
}
