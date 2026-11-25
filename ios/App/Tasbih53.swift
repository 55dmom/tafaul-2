import SwiftUI
import UIKit

// v5.3 beta (b42) — المسبحة: every scene downloaded in the background on Wi‑Fi (one at a time, resumable) and usable offline; two scenes
// bundled in the app; a scene picker; «توفير البيانات» (lite files, no downloads on mobile data); a daily goal with a streak; a share card.
// No new framework: Wi‑Fi-only = URLSessionConfiguration.allowsExpensiveNetworkAccess/allowsConstrainedNetworkAccess = false (Foundation).

/// Scenes shipped inside the app (they work on first launch with no internet).
enum TsbBundled {
    struct B { let id, ar, en, video, poster, sound, videoPath, posterPath, soundPath: String
        var videoURL: URL? { Bundle.main.url(forResource: video, withExtension: "mp4") }
        var posterURL: URL? { Bundle.main.url(forResource: poster, withExtension: "jpg") }
        var soundURL: URL? { Bundle.main.url(forResource: sound, withExtension: "m4a") }
    }
    static let all: [B] = [
        B(id: "storm_sea", ar: "بحر عاصف", en: "Stormy sea", video: "tsb_fallback", poster: "tsb_fallback_poster", sound: "tsb_amb", videoPath: "bg/storm_sea.mp4", posterPath: "bg/storm_sea.jpg", soundPath: "snd/storm.m4a"),
        B(id: "moon_sea", ar: "بحر مقمر", en: "Moonlit sea", video: "tsb_moon", poster: "tsb_moon_poster", sound: "tsb_moon_amb", videoPath: "bg/moon_sea.mp4", posterPath: "bg/moon_sea.jpg", soundPath: "snd/sea_calm.m4a"),
    ]
    static func of(_ id: String) -> B? { all.first { $0.id == id && $0.videoURL != nil } }
    /// As manifest entries (the same server URLs, so a later download of the same file is recognised).
    static func bgs() -> [TsbMedia.Bg] {
        all.compactMap { b in
            guard b.videoURL != nil, let v = URL(string: b.videoPath, relativeTo: TsbMedia.manifestURL)?.absoluteURL else { return nil }
            return TsbMedia.Bg(id: b.id, video: v, poster: URL(string: b.posterPath, relativeTo: TsbMedia.manifestURL)?.absoluteURL,
                               sound: URL(string: b.soundPath, relativeTo: TsbMedia.manifestURL)?.absoluteURL, occ: [], name: ["ar": b.ar, "en": b.en])
        }
    }
}

enum TsbNet {
    /// «توفير البيانات» (default off).
    static var dataSaver: Bool {
        get { UserDefaults.standard.bool(forKey: "tsb.datasaver") }
        set { UserDefaults.standard.set(newValue, forKey: "tsb.datasaver") }
    }
    private static let wifiOnly: URLSession = {
        let c = URLSessionConfiguration.default
        c.allowsExpensiveNetworkAccess = false; c.allowsConstrainedNetworkAccess = false; c.waitsForConnectivity = false
        c.timeoutIntervalForRequest = 25
        return URLSession(configuration: c)
    }()
    static func session(expensive: Bool) -> URLSession { expensive ? URLSession.shared : wifiOnly }
    /// Automatic downloads (the scene picked for this entry): any network, but Wi‑Fi only when the data saver is on.
    static var autoExpensive: Bool { !dataSaver }
}

/// The scene picked by hand ("" = automatic: random / occasion, as before).
enum TsbChoice {
    static var picked: String {
        get { UserDefaults.standard.string(forKey: "tsb.scene") ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: "tsb.scene") }
    }
    static func videoURL(_ b: TsbMedia.Bg, dataSaver: Bool) -> URL { (dataSaver ? b.lite : nil) ?? b.video }
    struct Pick { let now: TsbMedia.Bg?; let want: TsbMedia.Bg?; let occasion: String? }
    /// What to show at once (only scenes playable offline) and what to fetch (the wanted scene, if not on the phone). Pure.
    static func choose(_ list: [TsbMedia.Bg], occasions: [String], last: String?, picked: String, ready: (TsbMedia.Bg) -> Bool) -> Pick {
        let p = picked.isEmpty ? nil : list.first { $0.id == picked }
        let (pool, occ) = TsbMedia.pool(list, occasions: occasions)
        func auto() -> TsbMedia.Bg? {
            if let a = pool.filter({ $0.id != last && ready($0) }).randomElement() { return a }
            if occ != nil, let a = TsbMedia.pool(list, occasions: []).pool.filter({ $0.id != last && ready($0) }).randomElement() { return a }
            return list.filter { ready($0) }.randomElement()
        }
        if let p { return ready(p) ? Pick(now: p, want: nil, occasion: nil) : Pick(now: auto(), want: p, occasion: nil) }
        let want = TsbMedia.pick(pool, last: last)
        if let w = want, ready(w) { return Pick(now: w, want: nil, occasion: occ) }
        return Pick(now: auto(), want: want, occasion: occ)
    }
}

/// Background download of every scene (video + poster + sound): Wi‑Fi only, one file at a time, resumable, skipping what is on the phone;
/// the active occasion's scenes first; the bundled scenes skipped.
enum TsbPrefetch {
    static var running = false
    static func queue(_ list: [TsbMedia.Bg], occasions: [String], dataSaver: Bool, has: (URL) -> Bool, bundled: (String) -> Bool = { TsbBundled.of($0) != nil }) -> [URL] {
        let first = TsbMedia.pool(list, occasions: occasions).pool
        var seen = Set<String>(); var order: [TsbMedia.Bg] = []
        for b in first + list.filter({ $0.occ.isEmpty }) + list where !seen.contains(b.id) { seen.insert(b.id); order.append(b) }
        var out: [URL] = []
        func add(_ u: URL) { if !out.contains(u) { out.append(u) } }
        for b in order where !bundled(b.id) {
            let playable = has(b.video) || (b.lite.map(has) ?? false)
            if !playable { add(TsbChoice.videoURL(b, dataSaver: dataSaver)) }
            if let p = b.poster, !has(p) { add(p) }
            if let s = b.sound, !has(s) { add(s) }
        }
        return out
    }
    static func kick() {
        if running { return }
        running = true
        let q = queue(TsbMedia.list(), occasions: TsbScenes.occasions(), dataSaver: TsbNet.dataSaver, has: { TsbMedia.has($0) })
        func step(_ i: Int) {
            guard i < q.count else { running = false; return }
            if TsbMedia.busy(q[i]) { step(i + 1); return }
            TsbMedia.fetch(q[i], expensive: false) { f in
                TsbScenes.shared.ver += 1
                if f == nil { running = false; return }   // off Wi‑Fi or offline: stop; it continues next time (resume data kept)
                step(i + 1)
            }
        }
        step(0)
    }
    /// App foreground: refresh the manifest (≤ every 10 min, never blocking), then continue the Wi‑Fi download.
    static func onForeground() { TsbMedia.refresh { _ in kick() } }
}

final class TsbScenes: ObservableObject {
    static let shared = TsbScenes()
    @Published var ver = 0
    @Published var progress: [String: Double] = [:]
    static func occasions() -> [String] {
        TsbMedia.occasions(override: TsbMedia.cachedOverride(), flags: Remote.shared.config.flags, theme: ThemeStore.shared.active?.id)
    }
    /// Download a scene now because the user tapped it (any network).
    func downloadNow(_ b: TsbMedia.Bg, _ done: @escaping (Bool) -> Void) {
        if progress[b.id] != nil { return }
        progress[b.id] = 0
        TsbMedia.fetch(TsbChoice.videoURL(b, dataSaver: TsbNet.dataSaver), expensive: true, progress: { [weak self] p in self?.progress[b.id] = p }) { [weak self] f in
            if f != nil { if let p = b.poster { TsbMedia.fetch(p) }; if let s = b.sound { TsbMedia.fetch(s) } }
            self?.progress[b.id] = nil; self?.ver += 1
            done(f != nil)
        }
    }
}

/// Daily goal + streak (consecutive days the goal was met). Day = the phone's local date.
enum TsbGoal {
    static let presets = [33, 100, 300, 1000]
    private static let d = UserDefaults.standard
    static var goal: Int {
        get { let g = d.integer(forKey: "tsb.goal"); return g > 0 ? g : 100 }
        set {
            let g = min(max(newValue, 1), 100000); d.set(g, forKey: "tsb.goal")
            let s = state(), t = today()
            if s.day == t && s.count >= g && s.lastMet != t { save(met(s, today: t)) }
        }
    }
    struct St: Equatable { var day: String; var count: Int; var streak: Int; var lastMet: String; var best: Int = 0 }
    static func dayKey(_ date: Date) -> String {
        let c = Calendar(identifier: .gregorian).dateComponents(in: .current, from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }
    static func today() -> String { dayKey(Date()) }
    static func yesterday(_ day: String) -> String {
        let p = day.split(separator: "-").compactMap { Int($0) }
        guard p.count == 3 else { return "" }
        var cal = Calendar(identifier: .gregorian); cal.timeZone = TimeZone(identifier: "UTC")!
        guard let dt = cal.date(from: DateComponents(year: p[0], month: p[1], day: p[2])), let y = cal.date(byAdding: .day, value: -1, to: dt) else { return "" }
        let c = cal.dateComponents([.year, .month, .day], from: y)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }
    static func state() -> St { St(day: d.string(forKey: "tsb.g.day") ?? "", count: d.integer(forKey: "tsb.g.count"), streak: d.integer(forKey: "tsb.g.streak"), lastMet: d.string(forKey: "tsb.g.met") ?? "", best: d.integer(forKey: "tsb.g.best")) }
    private static func save(_ s: St) { d.set(s.day, forKey: "tsb.g.day"); d.set(s.count, forKey: "tsb.g.count"); d.set(s.streak, forKey: "tsb.g.streak"); d.set(s.lastMet, forKey: "tsb.g.met"); d.set(s.best, forKey: "tsb.g.best") }
    private static func met(_ s0: St, today: String) -> St {
        var s = s0
        s.streak = s.lastMet == today ? s.streak : (s.lastMet == yesterday(today) ? s.streak + 1 : 1)
        s.lastMet = today; s.best = max(s.best, s.streak)
        return s
    }
    static func add(_ s0: St, today: String, goal: Int, n: Int = 1) -> St {
        var s = s0
        if s.day != today { s.day = today; s.count = 0 }
        let before = s.count; s.count += n
        if before < goal && s.count >= goal && s.lastMet != today { s = met(s, today: today) }
        return s
    }
    static func streakShown(_ s: St, today: String) -> Int { (s.lastMet == today || s.lastMet == yesterday(today)) ? s.streak : 0 }
    static func tap() { save(add(state(), today: today(), goal: goal)) }
    static var todayCount: Int { let s = state(); return s.day == today() ? s.count : 0 }
    static var streak: Int { streakShown(state(), today: today()) }
    static func num(_ n: Int, grouping: Bool = false) -> String {
        let f = NumberFormatter(); f.locale = Lang.isArabic ? Locale(identifier: "ar-SA") : Locale(identifier: "en_US_POSIX"); f.usesGroupingSeparator = grouping
        return f.string(from: NSNumber(value: n)) ?? "\(n)"
    }
    /// «٥ أيام» — Arabic number agreement; other languages "{0} days" / "1 day".
    static func daysText(_ n: Int) -> String {
        if Lang.isArabic {
            if n == 1 { return "يوم" }
            if n == 2 { return "يومان" }
            return num(n) + " " + ((3...10).contains(n % 100) ? "أيام" : "يومًا")
        }
        if Lang.current == .ru {   // v5.4: 2–4 → «дня», 5–20 → «дней», 1/21/31… → «день»
            let a = n % 10, b = n % 100
            return num(n) + " " + ((a == 1 && b != 11) ? "день" : ((2...4).contains(a) && !(12...14).contains(b)) ? "дня" : "дней")
        }
        return n == 1 ? L("{0} أيام|one", num(n)) : L("{0} أيام", num(n))
    }
}

/// The share image (1080×1920), drawn with UIKit only: the scene's poster blurred, today's total, the streak, the dhikr, «تفاؤل», t.me/tafaulapp.
enum TsbShare {
    static func blurred(_ img: UIImage, _ size: CGSize) -> UIImage {
        func scaled(_ i: UIImage, _ w: CGFloat, _ h: CGFloat) -> UIImage {
            let f = UIGraphicsImageRendererFormat(); f.scale = 1
            return UIGraphicsImageRenderer(size: CGSize(width: w, height: h), format: f).image { _ in
                let ir = i.size.width / max(i.size.height, 1), dr = w / h
                let r = ir > dr ? CGRect(x: (w - h * ir) / 2, y: 0, width: h * ir, height: h) : CGRect(x: 0, y: (h - w / ir) / 2, width: w, height: w / ir)
                i.draw(in: r)
            }
        }
        var i = scaled(img, 180, 320); i = scaled(i, 45, 80); i = scaled(i, 18, 32); i = scaled(i, 90, 160)
        return scaled(i, size.width, size.height)
    }
    static func render(poster: UIImage?, dhikr: String, today: Int, streak: Int, goal: Int) -> UIImage {
        let W: CGFloat = 1080, H: CGFloat = 1920
        let f = UIGraphicsImageRendererFormat(); f.scale = 1; f.opaque = true
        return UIGraphicsImageRenderer(size: CGSize(width: W, height: H), format: f).image { ctx in
            let cg = ctx.cgContext
            if let poster { blurred(poster, CGSize(width: W, height: H)).draw(at: .zero) } else { UIColor(red: 0.03, green: 0.05, blue: 0.09, alpha: 1).setFill(); cg.fill(CGRect(x: 0, y: 0, width: W, height: H)) }
            let cols = [UIColor(white: 0, alpha: 0.53).cgColor, UIColor(white: 0, alpha: 0.2).cgColor, UIColor(white: 0, alpha: 0.27).cgColor, UIColor(white: 0, alpha: 0.73).cgColor] as CFArray
            if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cols, locations: [0, 0.35, 0.65, 1]) {
                cg.drawLinearGradient(g, start: .zero, end: CGPoint(x: 0, y: H), options: [])
            }
            let rtl = Lang.rtl
            func font(_ n: String, _ s: CGFloat, bold: Bool = false) -> UIFont { UIFont(name: n, size: s) ?? .systemFont(ofSize: s, weight: bold ? .bold : .medium) }
            func text(_ s: String, _ y: CGFloat, _ fnt: UIFont, _ color: UIColor = .white, width: CGFloat = W - 160, shadow: Bool = true) -> CGFloat {
                let ps = NSMutableParagraphStyle(); ps.alignment = .center; ps.baseWritingDirection = rtl ? .rightToLeft : .leftToRight
                var a: [NSAttributedString.Key: Any] = [.font: fnt, .foregroundColor: color, .paragraphStyle: ps]
                if shadow { let sh = NSShadow(); sh.shadowColor = UIColor(white: 0, alpha: 0.55); sh.shadowBlurRadius = 18; sh.shadowOffset = CGSize(width: 0, height: 4); a[.shadow] = sh }
                let str = NSAttributedString(string: s, attributes: a)
                let r = str.boundingRect(with: CGSize(width: width, height: 1000), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
                str.draw(with: CGRect(x: (W - width) / 2, y: y, width: width, height: ceil(r.height)), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
                return y + ceil(r.height)
            }
            _ = text(rtl ? "تفاؤل" : "Tafaul", 150, font("Tajawal-Bold", 76, bold: true))
            _ = text(dhikr, 430, font("Amiri-Regular", 112))
            let cx = W / 2, cy: CGFloat = 1010, r: CGFloat = 230
            UIColor(white: 0, alpha: 0.4).setFill(); cg.fillEllipse(in: CGRect(x: cx - r, y: cy - r, width: 2 * r, height: 2 * r))
            cg.setLineWidth(14); cg.setStrokeColor(UIColor(white: 1, alpha: 0.2).cgColor)
            cg.strokeEllipse(in: CGRect(x: cx - r + 18, y: cy - r + 18, width: 2 * (r - 18), height: 2 * (r - 18)))
            let prog = min(1, Double(today) / Double(max(goal, 1)))
            if prog > 0 {
                (prog >= 1 ? UIColor(red: 0.965, green: 0.76, blue: 0.48, alpha: 1) : UIColor(red: 0.8, green: 0.95, blue: 0.98, alpha: 1)).setStroke()
                let start = -CGFloat.pi / 2, sweep = CGFloat(prog) * 2 * .pi * (rtl ? -1 : 1)
                let arc = UIBezierPath(arcCenter: CGPoint(x: cx, y: cy), radius: r - 18, startAngle: start, endAngle: start + sweep, clockwise: !rtl)
                arc.lineWidth = 14; arc.lineCapStyle = .round; arc.stroke()
            }
            let n = TsbGoal.num(today, grouping: true)
            _ = text(n, cy - 120, font("Tajawal-Bold", n.count > 5 ? 120 : 150, bold: true), .white, width: 440, shadow: false)
            _ = text(L("تسبيحة اليوم"), cy + 70, font("Tajawal-Medium", 40), UIColor(white: 1, alpha: 0.85), width: 420, shadow: false)
            if streak > 0 { _ = text("🔥 " + TsbGoal.daysText(streak), 1300, font("Tajawal-Bold", 58, bold: true)) }
            _ = text(L("الهدف اليومي") + ": " + TsbGoal.num(goal), streak > 0 ? 1390 : 1320, font("Tajawal-Medium", 40), UIColor(white: 1, alpha: 0.8))
            UIColor(white: 1, alpha: 0.15).setFill()
            UIBezierPath(roundedRect: CGRect(x: cx - 300, y: 1660, width: 600, height: 110), cornerRadius: 55).fill()
            _ = text("t.me/tafaulapp", 1688, font("Tajawal-Bold", 46, bold: true), .white, width: 600, shadow: false)
        }
    }
    @MainActor static func share(shown: TsbMedia.Shown?, sel: Int) {
        let poster = shown?.poster.flatMap { UIImage(contentsOfFile: $0.path) }
        let img = render(poster: poster, dhikr: Tasbeeh.adhkar[sel], today: TsbGoal.todayCount, streak: TsbGoal.streak, goal: TsbGoal.goal)
        ShareInApp54.hub([img, "t.me/tafaulapp"])          // v5.4: + «شارك في ذكرني» · «انشر في صفحات»
    }
}

/* ------------------------------------------------------------------ UI */

/// «🔥 ٥ أيام · اليوم ٤٣ / ١٠٠» over a thin bar (inside the totals capsule).
struct TsbGoalLine: View {
    let count: Int   // today's count (redraws on every tap)
    var body: some View {
        let g = TsbGoal.goal, s = TsbGoal.streak
        let p = min(1, Double(count) / Double(max(g, 1)))
        let done = count >= g
        VStack(spacing: 5) {
            HStack(spacing: 5) {
                if s > 0 {
                    Text(verbatim: "🔥 " + TsbGoal.daysText(s)).fontWeight(.semibold)
                    Rectangle().fill(Color.white.opacity(0.45)).frame(width: 1, height: 11).padding(.horizontal, 3)
                }
                Text(L("اليوم"))
                Text(verbatim: "\u{200E}\(TsbGoal.num(count)) / \(TsbGoal.num(g))").fontWeight(.semibold)
                if done { Text(verbatim: "✓").fontWeight(.bold).foregroundColor(Color(red: 0.965, green: 0.76, blue: 0.48)) }
            }
            .font(.system(size: 13.5, weight: .medium, design: .rounded))
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.16))
                Capsule().fill(done ? Color(red: 0.965, green: 0.76, blue: 0.48) : Color(red: 0.8, green: 0.95, blue: 0.98)).frame(width: 150 * p)
            }
            .frame(width: 150, height: 3)
        }
    }
}

/// Options-sheet block: the daily goal (33 / 100 / 300 / 1000 / custom).
struct TsbGoalOptions: View {
    @ObservedObject var t: Tasbeeh
    @StateObject private var box = TsbGoalBox()
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(L("الهدف اليومي")).font(.system(size: 15, weight: .bold)).foregroundColor(.white)
            HStack(spacing: 6) {
                ForEach(TsbGoal.presets, id: \.self) { v in chip(TsbGoal.num(v), box.goal == v && !box.custom) { box.custom = false; box.set(v); t.objectWillChange.send() } }
                chip(L("مخصص"), box.custom || !TsbGoal.presets.contains(box.goal)) { box.custom = true }
            }
            if box.custom || !TsbGoal.presets.contains(box.goal) {
                TextField(L("العدد"), text: $box.text)
                    .keyboardType(.numberPad)
                    .padding(.horizontal, 12).frame(height: 40)
                    .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .onChange(of: box.text) { v in if let n = Int(Lang.latinDigits(v)), n > 0 { box.set(n); t.objectWillChange.send() } }
            }
            let s = TsbGoal.streak
            Text(verbatim: s > 0 ? "🔥 " + TsbGoal.daysText(s) + " · " + L("أفضل سلسلة") + " " + TsbGoal.num(max(TsbGoal.state().best, s)) : L("حقق هدفك اليوم لتبدأ سلسلة الأيام"))
                .font(.system(size: 12)).foregroundColor(.white.opacity(0.65))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
    private func chip(_ label: String, _ on: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(verbatim: label).font(.system(size: 14, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7)
                .foregroundColor(on ? .black : .white)
                .frame(maxWidth: .infinity).frame(height: 36)
                .background(on ? Color(red: 0.98, green: 0.66, blue: 0.36).opacity(0.9) : Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        }.buttonStyle(.plain)
    }
}
final class TsbGoalBox: ObservableObject {
    @Published var goal = TsbGoal.goal
    @Published var custom = false
    @Published var text = TsbGoal.presets.contains(TsbGoal.goal) ? "" : String(TsbGoal.goal)
    func set(_ v: Int) { TsbGoal.goal = v; goal = TsbGoal.goal }
}

/// The scene picker: «تلقائي» + a grid of posters with names; a download badge on scenes not on the phone yet.
struct TsbScenePicker: View {
    let current: String?
    let onPick: (TsbMedia.Bg?) -> Void
    @ObservedObject private var sc = TsbScenes.shared
    @StateObject private var st = TsbPickerState()
    var body: some View {
        let list = st.list
        let have = list.filter { TsbMedia.ready($0) }.count
        let picked = TsbChoice.picked
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Capsule().fill(Color.white.opacity(0.25)).frame(width: 38, height: 5).frame(maxWidth: .infinity).padding(.top, 8)
                HStack {
                    Text(L("المشاهد")).font(.system(size: 20, weight: .bold))
                    Spacer()
                    Text(verbatim: "\u{200E}\(TsbGoal.num(have)) / \(TsbGoal.num(list.count))").font(.system(size: 13)).opacity(0.6)
                }
                Text(have >= list.count ? L("كل المشاهد محفوظة وتشتغل بدون نت") : L("تنزل باقي المشاهد تلقائياً على الواي فاي، وتشتغل بعدها بدون نت"))
                    .font(.system(size: 12)).opacity(0.65)
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 10) {
                    tile(nil, selected: picked.isEmpty, onScreen: false)
                    ForEach(list, id: \.id) { b in tile(b, selected: picked == b.id, onScreen: b.id == current) }
                }
                Toggle(isOn: Binding(get: { TsbNet.dataSaver }, set: { TsbNet.dataSaver = $0; sc.ver += 1 })) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("توفير البيانات")).font(.system(size: 15, weight: .semibold))
                        Text(L("لا تنزيل على بيانات الجوال، وملفات أخف")).font(.system(size: 12)).opacity(0.6)
                    }
                }
                .padding(.horizontal, 14).padding(.vertical, 10)
                .background(Color.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .foregroundColor(.white)
            .padding(.horizontal, 18).padding(.bottom, 24)
        }
        .background(Color(red: 0.05, green: 0.07, blue: 0.10).ignoresSafeArea())
        .environment(\.colorScheme, .dark)
        .onAppear { st.load() }
    }
    @ViewBuilder private func tile(_ b: TsbMedia.Bg?, selected: Bool, onScreen: Bool) -> some View {
        let ready = b.map { TsbMedia.ready($0) } ?? true
        let prog = b.flatMap { sc.progress[$0.id] }
        Button { onPick(b) } label: {
            VStack(spacing: 5) {
                ZStack {
                    LinearGradient(colors: [Color(red: 0.11, green: 0.16, blue: 0.23), Color(red: 0.04, green: 0.07, blue: 0.09)], startPoint: .top, endPoint: .bottom)
                    if let b, let img = st.poster(b, ver: sc.ver) {
                        Image(uiImage: img).resizable().scaledToFill().opacity(ready ? 1 : 0.55)
                    }
                    if b == nil { Image(systemName: "shuffle").font(.system(size: 24, weight: .semibold)) }
                    if b != nil && !ready {
                        VStack { HStack { Spacer()
                            ZStack {
                                Circle().fill(Color.black.opacity(0.55)).frame(width: 26, height: 26)
                                if let prog { ProgressView(value: max(prog, 0.04)).progressViewStyle(.circular).scaleEffect(0.6).tint(.white) }
                                else { Image(systemName: "arrow.down").font(.system(size: 12, weight: .bold)) }
                            }.padding(6)
                        }; Spacer() }
                    }
                    if onScreen { VStack { Spacer(); Circle().fill(Color.white).frame(width: 6, height: 6).padding(6) } }
                }
                .aspectRatio(9.0 / 14.0, contentMode: .fit)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(selected ? Color(red: 0.98, green: 0.66, blue: 0.36) : Color.clear, lineWidth: 2.5))
                Text(verbatim: b?.title ?? L("تلقائي")).font(.system(size: 11.5, weight: selected ? .bold : .medium)).lineLimit(1).minimumScaleFactor(0.7)
            }
        }
        .buttonStyle(.plain)
    }
}
final class TsbPickerState: ObservableObject {
    @Published var list: [TsbMedia.Bg] = TsbMedia.list()
    private var cache: [String: UIImage] = [:]
    func load() {
        TsbMedia.refresh { [weak self] fresh in
            guard let self else { return }
            if !fresh.isEmpty { self.list = fresh }
            // posters for the picker: any network, Wi‑Fi only with the data saver on
            for b in self.list { if let p = b.poster, !TsbMedia.has(p) { TsbMedia.fetch(p, expensive: TsbNet.autoExpensive) { _ in TsbScenes.shared.ver += 1 } } }
            TsbPrefetch.kick()
        }
    }
    func poster(_ b: TsbMedia.Bg, ver: Int) -> UIImage? {
        let key = b.id + (TsbMedia.has(b.poster) ? "d" : "b")
        if let i = cache[key] { return i }
        let url: URL? = (b.poster.flatMap { TsbMedia.has($0) ? TsbMedia.local($0) : nil }) ?? TsbBundled.of(b.id)?.posterURL
        guard let url, let full = UIImage(contentsOfFile: url.path) else { return nil }
        let f = UIGraphicsImageRendererFormat(); f.scale = 1
        let small = UIGraphicsImageRenderer(size: CGSize(width: 180, height: 320), format: f).image { _ in full.draw(in: CGRect(x: 0, y: 0, width: 180, height: 320)) }
        cache[key] = small
        return small
    }
}
