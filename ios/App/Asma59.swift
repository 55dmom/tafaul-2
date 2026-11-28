import SwiftUI
import UIKit
import AVFAudio

// v4.9.7 b46 — «أسماء الله الحسنى» (السالمي, Nov 2): a dark dial with 99 ticks and a red needle that glides to the next name on
// every tap; below, the name in Arabic (Amiri) and its meaning in the app language. Same screen as Android (Asma59.kt).
// Data: bundled asma_names.json; the server copy (<Backend.base>/asma/v1/names.json) replaces it when it validates and is at
// least as new — a wording fix needs no app update. No @State (iOS 27 SDK macro): view state lives in AsmaModel.

struct AsmaName {
    let n: Int; let ar: String; let plain: String; let tr: String
    let trLocal: [String: String]; let meaning: [String: String]
    func translit(_ l: String) -> String { trLocal[l] ?? tr }
    func meaningFor(_ l: String) -> String { if let m = meaning[l], !m.isEmpty { return m }; return meaning["en"] ?? "" }
}

struct AsmaSet {
    var names: [AsmaName] = []
    var ui: [String: [String: String]] = [:]
    var hadithAr = ""; var hadithRef = ""; var version = 0
    // v4.9.9: «اسم اليوم» settings ("day": anchor, notif_hour, notif_minute) and the quiz's look-alike groups ("quiz_groups")
    var dayAnchor = "2026-11-02"; var notifHour = 8; var notifMinute = 0
    var groups: [Set<Int>] = []
    func ui(_ k: String, _ l: String) -> String {
        if let v = ui[l]?[k], !v.isEmpty { return v }
        return ui["en"]?[k] ?? ui["ar"]?[k] ?? ""
    }
}

enum AsmaData {
    static let count = 99
    static let url = URL(string: Backend.base + "/asma/v1/names.json")!
    static var lang: String { String(Lang.current.rawValue.split(separator: "-").first ?? "ar") }
    static var cacheURL: URL {
        let d = (FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? URL(fileURLWithPath: NSTemporaryDirectory())).appendingPathComponent("asma", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d.appendingPathComponent("names.json")
    }
    static func strip(_ s: String) -> String {
        var v = String.UnicodeScalarView()
        for u in s.unicodeScalars where !(0x064B...0x065F).contains(u.value) && u.value != 0x0670 && u.value != 0x0640 { v.append(u.value == 0x0671 ? "\u{0627}" : u) }
        return String(v)
    }
    static func parse(_ data: Data) -> AsmaSet? {
        guard let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any], let arr = o["names"] as? [[String: Any]] else { return nil }
        var out: [AsmaName] = []
        for e in arr {
            guard let n = e["n"] as? Int, let ar = e["ar"] as? String else { return nil }
            let plain = (e["plain"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? strip(ar)
            out.append(AsmaName(n: n, ar: ar, plain: plain, tr: e["tr"] as? String ?? "", trLocal: e["tr_local"] as? [String: String] ?? [:], meaning: e["meaning"] as? [String: String] ?? [:]))
        }
        out.sort { $0.n < $1.n }
        var s = AsmaSet()
        s.names = out
        s.ui = o["ui"] as? [String: [String: String]] ?? [:]
        s.hadithAr = s.ui["ar"]?["hadith_ar"] ?? (o["hadith_ar"] as? String ?? "")
        s.hadithRef = s.ui["ar"]?["hadith_ref"] ?? (o["hadith_ref"] as? String ?? "")
        s.version = o["version"] as? Int ?? 1
        if let dy = o["day"] as? [String: Any] {
            if let a = dy["anchor"] as? String, DayIndex.date(a) != nil { s.dayAnchor = a }
            s.notifHour = min(max(dy["notif_hour"] as? Int ?? 8, 0), 23); s.notifMinute = min(max(dy["notif_minute"] as? Int ?? 0, 0), 59)
        }
        if let ga = o["quiz_groups"] as? [[Int]] { s.groups = ga.map { Set($0) } }
        guard s.names.count == count else { return nil }
        for (i, n) in s.names.enumerated() where n.n != i + 1 || n.ar.isEmpty || (n.meaning["ar"] ?? "").isEmpty || (n.meaning["en"] ?? "").isEmpty { return nil }
        return s
    }
    static func bundled() -> AsmaSet? { Bundle.main.url(forResource: "asma_names", withExtension: "json").flatMap { try? Data(contentsOf: $0) }.flatMap(parse) }
    static func load() -> AsmaSet {
        let b = bundled()
        if let d = try? Data(contentsOf: cacheURL), let c = parse(d), c.version >= (b?.version ?? 0) { return c }
        return b ?? AsmaSet()
    }
    /// At most every 6 h; the old copy stays on any error.
    static func refresh(_ done: @escaping (AsmaSet) -> Void) {
        let last = UserDefaults.standard.double(forKey: "asma.fetchedAt")
        if Date().timeIntervalSince1970 - last < 6 * 3600, FileManager.default.fileExists(atPath: cacheURL.path) { return }
        var req = URLRequest(url: URL(string: url.absoluteString + "?v=\(Int(Date().timeIntervalSince1970 / 3600))")!)
        req.timeoutInterval = 10; req.cachePolicy = .reloadIgnoringLocalCacheData
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            guard let data, (resp as? HTTPURLResponse)?.statusCode == 200, let s = parse(data) else { return }
            try? data.write(to: cacheURL, options: .atomic)
            DispatchQueue.main.async {
                UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "asma.fetchedAt")
                if s.version >= (bundled()?.version ?? 0) { done(s) }
            }
        }.resume()
    }
}

/// Soft dial tick (4 players so fast taps overlap) + the tasbeeh «done» cue (two soft knocks, no bell, no music).
/// v4.9.8: the same sounds and the same sound setting as the tasbeeh (glass ticks, the «done» cue, the scene's ambient loop; tsb.muted).
final class AsmaAudio {
    static let shared = AsmaAudio()
    var muted: Bool {
        get { TsbAudio.shared.muted }
        set { TsbAudio.shared.muted = newValue }
    }
    func prepare() { TsbAudio.shared.prepare() }
    func tick() { TsbAudio.shared.tap() }
    func complete() { TsbAudio.shared.complete() }
}

final class AsmaModel: ObservableObject {
    @Published var set = AsmaData.load()
    @Published var idx: Int = min(max(UserDefaults.standard.integer(forKey: "asma.idx"), 0), AsmaData.count - 1)
    @Published var done: Bool = UserDefaults.standard.bool(forKey: "asma.done")
    @Published var fwd = true
    @Published var muted = AsmaAudio.shared.muted
    @Published var shown: TsbMedia.Shown? = nil      // v4.9.8: the tasbeeh's moving scene behind the dial
    @Published var showScenes = false
    // needle motion (seconds, reference clock)
    var from = 0.0, to = 0.0, t0 = -100.0, dur = 0.46
    var pulseAt = -100.0, doneAt = -100.0
    private let light = UIImpactFeedbackGenerator(style: .light)
    @Published var quiz = false               // v4.9.9 «احفظها»
    init() {
        // v4.9.9: «اسم اليوم» (home card / widget / notification) opens on today's name; "quiz" opens «احفظها»
        if let p = AsmaIntent.pending {
            AsmaIntent.pending = nil
            if p == "day" { idx = AsmaDay.index(set); done = false; save() }
            if p == "quiz" { quiz = true }
        }
        from = Double(idx); to = from
    }
    static var now: Double { Date().timeIntervalSinceReferenceDate }
    static func ease(_ p: Double) -> Double { let c1 = 1.25, c3 = c1 + 1, q = p - 1; return 1 + c3 * q * q * q + c1 * q * q }
    func pos(_ t: Double) -> Double { let p = min(max((t - t0) / dur, 0), 1); return from + (to - from) * AsmaModel.ease(p) }
    private func go(_ target: Double, _ d: Double = 0.46) { let t = AsmaModel.now; from = pos(t); to = target; t0 = t; dur = d }
    func save() { UserDefaults.standard.set(idx, forKey: "asma.idx"); UserDefaults.standard.set(done, forKey: "asma.done") }
    func next() {
        let t = AsmaModel.now
        if done {
            fwd = true
            withAnimation(.easeOut(duration: 0.3)) { done = false; idx = 0 }
            go(0, 1.25); AsmaAudio.shared.tick(); light.impactOccurred(intensity: 0.7)
        } else if idx >= AsmaData.count - 1 {
            fwd = true
            withAnimation(.easeOut(duration: 0.3)) { done = true }
            doneAt = t; pulseAt = t; AsmaAudio.shared.complete(); UINotificationFeedbackGenerator().notificationOccurred(.success)
        } else {
            fwd = true
            withAnimation(.easeOut(duration: 0.3)) { idx += 1 }
            go(Double(idx)); pulseAt = t; AsmaAudio.shared.tick(); light.impactOccurred(intensity: 0.7)
        }
        save()
    }
    func prev() {
        if done { fwd = false; withAnimation(.easeOut(duration: 0.3)) { done = false }; AsmaAudio.shared.tick(); light.impactOccurred(intensity: 0.7) }
        else if idx > 0 { fwd = false; withAnimation(.easeOut(duration: 0.3)) { idx -= 1 }; go(Double(idx)); AsmaAudio.shared.tick(); light.impactOccurred(intensity: 0.7) }
        save()
    }
}

enum AsmaUI {
    static let red = Color(red: 0.898, green: 0.137, blue: 0.239)
    static let redHi = Color(red: 1.0, green: 0.353, blue: 0.306)
}

struct AsmaView: View {
    var hideBar = true
    @StateObject private var m = AsmaModel()

    var body: some View {
        GeometryReader { outer in
          let win = TsbSafe.window
          let top = max(outer.safeAreaInsets.top, win.top + 44)
          let bottom = max(outer.safeAreaInsets.bottom, win.bottom)
          GeometryReader { geo in
            let W = geo.size.width
            let H = geo.size.height
            let progH: CGFloat = 40
            let nameH: CGFloat = 214
            let avail = H - top - progH - nameH - bottom - 24
            let R = max(110, min(W * 0.47, avail / 2))
            let cy = top + progH + min(max((avail - 2 * R) * 0.45, 4), 60) + R
            let lang = AsmaData.lang
            let rtl = Lang.rtl
            ZStack(alignment: .top) {
                Color(red: 0.02, green: 0.016, blue: 0.05)
                if let sc = m.shown { TsbBackground(shown: sc).id(sc.video).transition(.opacity).frame(width: W, height: H).clipped() }
                // keeps the title, the dial and the name readable over any scene
                LinearGradient(stops: [.init(color: .black.opacity(0.55), location: 0), .init(color: .black.opacity(0.30), location: 0.16), .init(color: .black.opacity(0.22), location: 0.45),
                                       .init(color: .black.opacity(0.42), location: 0.62), .init(color: .black.opacity(0.72), location: 1)], startPoint: .top, endPoint: .bottom)
                    .allowsHitTesting(false)
                if m.set.names.count == AsmaData.count && m.quiz {
                    AsmaQuizView(set: m.set, lang: lang) { withAnimation(.easeInOut(duration: 0.3)) { m.quiz = false } }
                        .padding(.top, top + 6).padding(.bottom, bottom + 10)
                        .frame(width: W, height: H)
                        .transition(.opacity)
                } else if m.set.names.count == AsmaData.count {
                    AsmaDialCanvas(m: m, R: R, cy: cy, progTop: top + 6, progH: 12, rtl: rtl)
                        .frame(width: W, height: H)
                        .contentShape(Rectangle())
                        .onTapGesture { m.next() }
                        .gesture(DragGesture(minimumDistance: 24).onEnded { v in
                            let dx = v.translation.width
                            guard abs(dx) > 48, abs(dx) > abs(v.translation.height) else { return }
                            let forward = rtl ? dx > 0 : dx < 0
                            forward ? m.next() : m.prev()
                        })
                    // «١٨ / ٩٩» on the progress row (the bar itself is drawn in the canvas)
                    HStack(spacing: 0) {
                        Text(verbatim: "\((m.idx + 1).ar) / \(AsmaData.count.ar)")
                            .font(.system(size: 13, weight: .bold)).monospacedDigit().foregroundColor(.white.opacity(0.86))
                            .frame(width: 64, alignment: .leading)
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 26)
                    .frame(width: W, height: 24)
                    .padding(.top, top + 0)
                    .allowsHitTesting(false)
                    // name + meaning
                    ZStack {
                        if m.done { AsmaDoneBlock(set: m.set, lang: lang) { m.next() }.transition(trans) }
                        else { AsmaNameBlock(n: m.set.names[m.idx], lang: lang).id(m.idx).transition(trans) }
                    }
                    .frame(width: W, height: nameH, alignment: .top)
                    .contentShape(Rectangle())
                    .onTapGesture { m.next() }
                    .padding(.top, cy + R + 18)
                    // prev · «احفظها» «مشاركة» · next (v4.9.9); the tap hint only on the first name
                    VStack(spacing: 8) {
                        Spacer()
                        if m.idx == 0 && !m.done {
                            Text(verbatim: m.set.ui("tap_hint", lang)).font(lang == "ar" ? .custom("Tajawal-Medium", size: 12) : .system(size: 12)).foregroundColor(.white.opacity(0.34))
                                .multilineTextAlignment(.center).lineLimit(1)
                        }
                        HStack(spacing: 8) {
                            glass(rtl ? "chevron.right" : "chevron.left", enabled: m.idx > 0 || m.done) { m.prev() }
                            HStack(spacing: 10) {
                                if AsmaFeatures.quiz { pill("graduationcap.fill", m.set.ui("quiz", lang)) { withAnimation(.easeInOut(duration: 0.3)) { m.quiz = true } } }
                                if AsmaFeatures.share { pill("square.and.arrow.up", m.set.ui("share", lang)) {
                                    let n = m.set.names[m.done ? AsmaData.count - 1 : m.idx]
                                    CardShare.pick(CardShare.forName(m.set, n, lang), shown: m.shown)
                                } }
                            }
                            .frame(maxWidth: .infinity)
                            glass(rtl ? "chevron.left" : "chevron.right", enabled: true) { m.next() }
                        }
                        .padding(.horizontal, 22)
                        .padding(.bottom, bottom + 14)
                    }
                    .frame(width: W, height: H)
                }
            }
            .frame(width: W, height: H)
          }
          .ignoresSafeArea()
        }
        .environment(\.colorScheme, .dark)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbarColorScheme(.dark, for: .navigationBar)
        .toolbar(hideBar ? .hidden : .automatic, for: .tabBar)
            .onChange16(of: hideBar) { old, now in
                if now && !old { Store.shared.pushHideTabBar() }
                else if !now && old { Store.shared.popHideTabBar() }
            }
            .onDisappear { if hideBar { Store.shared.popHideTabBar() } }
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text(verbatim: m.quiz ? m.set.ui("quiz", AsmaData.lang) : (m.set.ui("title", AsmaData.lang).isEmpty ? L("أسماء الله الحسنى") : m.set.ui("title", AsmaData.lang)))
                    .font(AsmaData.lang == "ar" ? .custom("Tajawal-Bold", size: 17) : .system(size: 17, weight: .bold)).foregroundColor(.white).lineLimit(1).minimumScaleFactor(0.7)
            }
            ToolbarItem(placement: .navigationBarTrailing) {
                HStack(spacing: 14) {
                    Button { m.showScenes = true } label: {
                        Image(systemName: "photo.on.rectangle").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                    }
                    Button { m.muted.toggle(); AsmaAudio.shared.muted = m.muted } label: {
                        Image(systemName: m.muted ? "speaker.slash.fill" : "speaker.wave.2.fill").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                    }
                }
            }
        }
        .sheet(isPresented: $m.showScenes) {
            TsbScenePicker(current: m.shown?.id) { b in pickScene(b) }
                .presentationDetents([.large])
        }
        .onAppear {
            AsmaAudio.shared.prepare()
            startScene()
            AsmaData.refresh { s in m.set = s }
        }
        .onDisappear { TsbAudio.shared.leave() }
    }

    // v4.9.8: same scene choice as the tasbeeh (picked scene, else random/occasion among the scenes on the phone; never a download here)
    private func showScene(_ s: TsbMedia.Shown) {
        withAnimation(.easeInOut(duration: 0.9)) { m.shown = s }
        UserDefaults.standard.set(s.id, forKey: "tsb.lastbg")
        TsbAudio.shared.ambient(s.sound)
    }
    private func startScene() {
        let last = UserDefaults.standard.string(forKey: "tsb.lastbg")
        let p = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: last, picked: TsbChoice.picked, ready: { TsbMedia.ready($0) })
        if let n = p.now { showScene(TsbMedia.shown(n)) } else if let f = TsbMedia.fallback { showScene(f) }
    }
    private func pickScene(_ b: TsbMedia.Bg?) {
        TsbChoice.picked = b?.id ?? ""
        guard let b else {
            m.showScenes = false
            if let n = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: m.shown?.id, picked: "", ready: { TsbMedia.ready($0) }).now { showScene(TsbMedia.shown(n)) }
            return
        }
        if TsbMedia.ready(b) { m.showScenes = false; showScene(TsbMedia.shown(b)); return }
        TsbScenes.shared.downloadNow(b) { ok in
            if ok && TsbChoice.picked == b.id { showScene(TsbMedia.shown(b)) }
        }
    }

    private var trans: AnyTransition {
        let up: CGFloat = m.fwd ? 1 : -1
        return .asymmetric(insertion: AnyTransition.opacity.combined(with: .offset(y: 16 * up)).animation(.easeOut(duration: 0.36).delay(0.08)),
                           removal: AnyTransition.opacity.combined(with: .offset(y: -10 * up)).animation(.easeIn(duration: 0.18)))
    }

    private func pill(_ icon: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 13, weight: .semibold))
                Text(verbatim: label).font(AsmaData.lang == "ar" ? .custom("Tajawal-Bold", size: 13) : .system(size: 13, weight: .bold)).lineLimit(1)
            }
            .foregroundColor(.white)
            .padding(.horizontal, 13).padding(.vertical, 8)
            .background(Capsule().fill(Color.white.opacity(0.12)))
        }
        .buttonStyle(.plain)
    }

    private func glass(_ icon: String, enabled: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 15, weight: .semibold)).foregroundColor(.white.opacity(enabled ? 1 : 0.35))
                .frame(width: 36, height: 36).background(Circle().fill(Color.white.opacity(enabled ? 0.11 : 0.05)))
        }
        .buttonStyle(.plain).disabled(!enabled)
    }
}

struct AsmaNameBlock: View {
    let n: AsmaName
    let lang: String
    var body: some View {
        VStack(spacing: 0) {
            Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 44)).foregroundColor(.white.opacity(0.95)).lineLimit(1).minimumScaleFactor(0.6)
                .environment(\.layoutDirection, .rightToLeft)
                .frame(height: 70)
            RoundedRectangle(cornerRadius: 2).fill(AsmaUI.red).frame(width: 30, height: 2.5).padding(.top, 2)
            Spacer().frame(height: 12)
            if lang == "ar" {
                Text(verbatim: n.meaningFor("ar")).font(.custom("Tajawal-Medium", size: 16.5)).foregroundColor(.white.opacity(0.74))
                    .multilineTextAlignment(.center).lineSpacing(5).lineLimit(3)
            } else {
                if lang != "ur" {      // Urdu reads the Arabic name itself
                    Text(verbatim: n.translit(lang)).font(.system(size: 17, weight: .semibold)).foregroundColor(.white.opacity(0.9)).lineLimit(1)
                    Spacer().frame(height: 6)
                }
                Text(verbatim: n.meaningFor(lang)).font(.system(size: 14.5)).foregroundColor(.white.opacity(0.66))
                    .multilineTextAlignment(.center).lineSpacing(3).lineLimit(3)
            }
        }
        .padding(.horizontal, 26)
        .frame(maxWidth: .infinity)
    }
}

struct AsmaDoneBlock: View {
    let set: AsmaSet
    let lang: String
    let restart: () -> Void
    var body: some View {
        VStack(spacing: 0) {
            Text(verbatim: set.ui("done_title", lang)).font(lang == "ar" ? .custom("Tajawal-Bold", size: 18) : .system(size: 18, weight: .bold))
                .foregroundColor(.white).multilineTextAlignment(.center).lineLimit(2)
            Spacer().frame(height: 8)
            Text(verbatim: "«" + set.hadithAr + "»").font(.custom("Amiri-Regular", size: 16)).foregroundColor(.white.opacity(0.88)).multilineTextAlignment(.center).lineSpacing(5).lineLimit(3)
                .environment(\.layoutDirection, .rightToLeft)
            if lang == "ar" {
                Text(verbatim: set.hadithRef).font(.custom("Tajawal-Medium", size: 11.5)).foregroundColor(.white.opacity(0.42)).lineLimit(1)
            } else {
                Spacer().frame(height: 2)
                Text(verbatim: set.ui("done_sub", lang)).font(.system(size: 12)).foregroundColor(.white.opacity(0.6)).multilineTextAlignment(.center).lineLimit(4)
            }
            Spacer().frame(height: 10)
            Button(action: restart) {
                Text(verbatim: set.ui("restart", lang)).font(lang == "ar" ? .custom("Tajawal-Bold", size: 15) : .system(size: 15, weight: .bold)).foregroundColor(.white)
                    .padding(.horizontal, 22).padding(.vertical, 8).background(Capsule().fill(AsmaUI.red))
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 24)
        .frame(maxWidth: .infinity)
    }
}

/// The dial + the progress bar, redrawn every frame from the model's needle clock.
struct AsmaDialCanvas: View {
    @ObservedObject var m: AsmaModel
    let R: CGFloat
    let cy: CGFloat
    let progTop: CGFloat
    let progH: CGFloat
    let rtl: Bool

    var body: some View {
        let labelSize = R * 0.050
        let idx = m.idx
        let done = m.done
        TimelineView(.animation) { tl in
            Canvas { ctx, size in
                draw(&ctx, size: size, t: tl.date.timeIntervalSinceReferenceDate, idx: idx, done: done)
            } symbols: {
                ForEach(0..<m.set.names.count, id: \.self) { k in
                    Text(verbatim: m.set.names[k].plain).font(.custom("Tajawal-Bold", size: labelSize)).foregroundColor(.white).fixedSize().tag(k)
                }
            }
        }
    }

    private func dir(_ k: Double) -> CGPoint { let th = k * 2 * .pi / Double(AsmaData.count); return CGPoint(x: sin(th), y: -cos(th)) }

    private func draw(_ ctx: inout GraphicsContext, size: CGSize, t: Double, idx: Int, done: Bool) {
        let N = AsmaData.count
        let a = m.pos(t)
        let cx = size.width / 2
        let c = CGPoint(x: cx, y: cy)
        func pt(_ d: CGPoint, _ r: CGFloat) -> CGPoint { CGPoint(x: c.x + d.x * r, y: c.y + d.y * r) }
        func circle(_ r: CGFloat, _ at: CGPoint? = nil) -> Path { let p = at ?? c; return Path(ellipseIn: CGRect(x: p.x - r, y: p.y - r, width: 2 * r, height: 2 * r)) }

        // progress bar (10 segments) — fills with the needle
        do {
            let x0: CGFloat = rtl ? 26 : 100, x1 = rtl ? size.width - 100 : size.width - 26
            let segs = 10, gap: CGFloat = 2.5
            let sw = (x1 - x0 - gap * CGFloat(segs - 1)) / CGFloat(segs)
            let f = done ? 1.0 : min(max((a + 1) / Double(N), 0), 1)
            let filled = f * Double(segs)
            let y = progTop + 1, h: CGFloat = 10
            for s in 0..<segs {
                let xs = rtl ? x1 - CGFloat(s) * (sw + gap) - sw : x0 + CGFloat(s) * (sw + gap)
                ctx.fill(Path(roundedRect: CGRect(x: xs, y: y, width: sw, height: h), cornerRadius: h / 2), with: .color(.white.opacity(0.10)))
                let part = CGFloat(min(max(filled - Double(s), 0), 1))
                if part > 0 {
                    let w = sw * part
                    let xa = rtl ? xs + sw - w : xs
                    ctx.fill(Path(roundedRect: CGRect(x: xa, y: y, width: w, height: h), cornerRadius: h / 2),
                             with: .linearGradient(Gradient(colors: [AsmaUI.red, AsmaUI.redHi]), startPoint: CGPoint(x: xa, y: y), endPoint: CGPoint(x: xa + sw, y: y)))
                }
            }
        }
        // glow + shadow ring
        ctx.fill(circle(R * 1.35), with: .radialGradient(Gradient(colors: [.white.opacity(0.05), .clear]), center: c, startRadius: 0, endRadius: R * 1.35))
        ctx.fill(circle(R * 1.07), with: .radialGradient(Gradient(stops: [.init(color: .black.opacity(0.55), location: 0.80), .init(color: .clear, location: 1)]), center: c, startRadius: 0, endRadius: R * 1.07))
        // disk + bevel rim
        ctx.fill(circle(R), with: .radialGradient(Gradient(colors: [Color(red: 0.118, green: 0.118, blue: 0.133).opacity(0.80), Color(red: 0.086, green: 0.086, blue: 0.102).opacity(0.84), Color(red: 0.067, green: 0.067, blue: 0.078).opacity(0.90)]), center: c, startRadius: 0, endRadius: R))
        ctx.stroke(circle(R - 1), with: .linearGradient(Gradient(colors: [.white.opacity(0.22), .white.opacity(0.04), .white.opacity(0.10)]), startPoint: CGPoint(x: cx - R, y: cy - R), endPoint: CGPoint(x: cx + R, y: cy + R)), lineWidth: 1.6)
        ctx.stroke(circle(R * 0.975), with: .color(.black.opacity(0.35)), lineWidth: 1)
        ctx.stroke(circle(R * 0.685), with: .color(.white.opacity(0.06)), lineWidth: 0.8)
        ctx.stroke(circle(R * 0.865), with: .color(.white.opacity(0.045)), lineWidth: 0.8)
        // ticks
        let lit = done ? Double(N) : a + 0.5
        for k in 0..<N {
            let d = dir(Double(k))
            let major = k % 11 == 0
            let r2 = R * 0.952, r1 = major ? R * 0.872 : R * 0.905
            let on = Double(k) < lit
            let near = CGFloat(min(max(1 - abs(Double(k) - a), 0), 1))
            var p = Path(); p.move(to: pt(d, r1)); p.addLine(to: pt(d, r2))
            let col: Color = on ? .white.opacity(major ? 0.95 : 0.78) : .white.opacity(major ? 0.42 : 0.22)
            ctx.stroke(p, with: .color(col), style: StrokeStyle(lineWidth: (major ? 1.7 : 1.05) + near * 0.6, lineCap: .round))
        }
        // names around: right half reads outward, left half inward; outer ends aligned
        let rOut = R * 0.845
        let maxW = R * 0.33
        for k in 0..<N {
            guard let sym = ctx.resolveSymbol(id: k) else { continue }
            let deg = Double(k) * 360 / Double(N)
            let hl = done ? 0 : CGFloat(min(max(1 - abs(Double(k) - a), 0), 1))
            let passed = done || k <= idx
            let base: CGFloat = passed ? 0.80 : 0.40
            let alpha = base + hl * (1 - base)
            let w0 = sym.size.width, h0 = sym.size.height
            let fit = w0 > maxW ? maxW / w0 : 1
            let sc = fit * (1 + 0.30 * hl)
            let right = deg < 180
            var g = ctx
            g.translateBy(x: cx, y: cy)
            g.rotate(by: .degrees(right ? deg - 90 : deg + 90))
            let ax: CGFloat = right ? rOut : -rOut
            g.translateBy(x: ax, y: 0)
            g.scaleBy(x: sc, y: sc)
            if hl > 0.02 {
                let bx: CGFloat = right ? -w0 - 3 / sc : -3 / sc
                g.fill(Path(roundedRect: CGRect(x: bx, y: -h0 / 2 - 1 / sc, width: w0 + 6 / sc, height: h0 + 2 / sc), cornerRadius: 4 / sc), with: .color(.black.opacity(0.55 * hl)))
            }
            g.opacity = alpha
            g.draw(sym, at: .zero, anchor: right ? .trailing : .leading)
        }
        // centre hub + pulse
        let hubR = R * 0.245
        let pulse = (t - m.pulseAt) / 0.7
        if pulse >= 0 && pulse <= 1 {
            let pf = CGFloat(pulse)
            ctx.stroke(circle(hubR * (1 + 0.42 * pf)), with: .color(AsmaUI.red.opacity(0.35 * (1 - pulse))), lineWidth: 2.4 * (1 - pf) + 0.6)
        }
        ctx.fill(circle(hubR), with: .radialGradient(Gradient(colors: [Color(red: 0.09, green: 0.09, blue: 0.10), Color(red: 0.047, green: 0.047, blue: 0.055)]), center: c, startRadius: 0, endRadius: hubR))
        ctx.stroke(circle(hubR), with: .color(.white.opacity(0.13)), lineWidth: 1)
        sunMark(&ctx, c: c, hubR: hubR, s: (pulse >= 0 && pulse <= 1) ? 1 + 0.035 * CGFloat(sin(Double.pi * pulse)) : 1)
        // completion: a red light runs once around the rim
        let dp = (t - m.doneAt) / 1.6
        if done && dp >= 0 && dp <= 1 {
            let pc = pt(dir(dp * Double(N)), R * 0.93)
            ctx.fill(circle(R * 0.12, pc), with: .radialGradient(Gradient(colors: [AsmaUI.redHi.opacity(0.8 * (1 - dp)), .clear]), center: pc, startRadius: 0, endRadius: R * 0.12))
        }
        // needle
        let d = dir(a)
        let p0 = pt(d, hubR + 4), p1 = pt(d, R * 0.60)
        var nl = Path(); nl.move(to: p0); nl.addLine(to: p1)
        ctx.stroke(nl, with: .color(AsmaUI.red.opacity(0.22)), style: StrokeStyle(lineWidth: 7, lineCap: .round))
        ctx.stroke(nl, with: .color(AsmaUI.red), style: StrokeStyle(lineWidth: 2.3, lineCap: .round))
        ctx.fill(circle(5, p0), with: .color(Color(red: 0.055, green: 0.055, blue: 0.063)))
        ctx.stroke(circle(5, p0), with: .color(AsmaUI.red), lineWidth: 2)
        let pm = pt(d, R * 0.912)
        ctx.fill(circle(7.5, pm), with: .color(AsmaUI.red.opacity(0.25)))
        ctx.stroke(circle(5.5, pm), with: .color(AsmaUI.redHi), lineWidth: 1.8)
    }

    /// The app's mark (rising sun over two lines), white, drawn.
    private func sunMark(_ ctx: inout GraphicsContext, c: CGPoint, hubR: CGFloat, s: CGFloat) {
        let u = hubR * 0.62 * s
        let y0 = c.y + u * 0.10
        let white = Color.white.opacity(0.92)
        let sun = u * 0.36
        var half = Path()
        half.move(to: CGPoint(x: c.x - sun, y: y0))
        half.addArc(center: CGPoint(x: c.x, y: y0), radius: sun, startAngle: .degrees(180), endAngle: .degrees(360), clockwise: false)
        half.closeSubpath()
        ctx.fill(half, with: .color(white))
        for i in 0..<5 {
            let th = (-150.0 + Double(i) * 30.0) * .pi / 180
            let dx = CGFloat(cos(th)), dy = CGFloat(sin(th))
            var r = Path(); r.move(to: CGPoint(x: c.x + dx * u * 0.52, y: y0 + dy * u * 0.52)); r.addLine(to: CGPoint(x: c.x + dx * u * 0.74, y: y0 + dy * u * 0.74))
            ctx.stroke(r, with: .color(white), style: StrokeStyle(lineWidth: u * 0.085, lineCap: .round))
        }
        var l1 = Path(); l1.move(to: CGPoint(x: c.x - u * 0.78, y: y0 + u * 0.16)); l1.addLine(to: CGPoint(x: c.x + u * 0.78, y: y0 + u * 0.16))
        ctx.stroke(l1, with: .color(white), style: StrokeStyle(lineWidth: u * 0.075, lineCap: .round))
        var l2 = Path(); l2.move(to: CGPoint(x: c.x - u * 0.46, y: y0 + u * 0.34)); l2.addLine(to: CGPoint(x: c.x + u * 0.46, y: y0 + u * 0.34))
        ctx.stroke(l2, with: .color(white.opacity(0.7)), style: StrokeStyle(lineWidth: u * 0.075, lineCap: .round))
    }
}
