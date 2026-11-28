import SwiftUI
import UIKit
import UserNotifications
import CoreLocation

// v4.9.9 b48 — around «أسماء الله الحسنى» (same as Android Asma61.kt): «اسم اليوم» (home card, widget, morning notification),
// a share card for a name (story 1080×1920 + square 1080×1080 over the tasbeeh scene), «احفظها» (meaning ↔ name quiz),
// «حديث اليوم» (Bukhari / Muslim only, bundled + server copy), «وضع الجمعة» (Friday card + reminders), and the Qibla screen
// in the tasbeeh / Asma look. Every religious text comes from the verified data files. No @State (iOS 27 SDK macro).

enum AsmaIntent { static var pending: String? = nil }

/// Day number since an anchor date, in the phone's own calendar day (Android: DayIndex — same index on the same date).
enum DayIndex {
    static func date(_ s: String) -> Date? {
        let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = .current; f.dateFormat = "yyyy-MM-dd"
        return f.date(from: s)
    }
    static func of(_ anchor: String, _ count: Int, _ now: Date = Date()) -> Int {
        guard count > 0 else { return 0 }
        var g = Calendar(identifier: .gregorian); g.timeZone = .current
        let a = date(anchor) ?? date("2026-11-02") ?? now
        let d = g.dateComponents([.day], from: g.startOfDay(for: a), to: g.startOfDay(for: now)).day ?? 0
        return ((d % count) + count) % count
    }
}

/// Server switches (dashboard flags; no row = on).
enum AsmaFeatures {
    static var day: Bool { Remote.shared.flag("asma_day_enabled", true) }
    static var share: Bool { Remote.shared.flag("asma_share_enabled", true) }
    static var quiz: Bool { Remote.shared.flag("asma_quiz_enabled", true) }
}

enum AsmaDay {
    static func index(_ s: AsmaSet, _ now: Date = Date()) -> Int { DayIndex.of(s.dayAnchor, AsmaData.count, now) }
    static func name(_ s: AsmaSet, _ now: Date = Date()) -> AsmaName? { s.names.count == AsmaData.count ? s.names[index(s, now)] : nil }
    /// On by default; it only schedules when notifications are already allowed (no new permission prompt).
    static var notifOn: Bool {
        get { UserDefaults.standard.object(forKey: "asma.notif") == nil ? true : UserDefaults.standard.bool(forKey: "asma.notif") }
        set { UserDefaults.standard.set(newValue, forKey: "asma.notif"); Notifications.reschedule() }
    }
    static func title(_ s: AsmaSet, _ lang: String) -> String { let t = s.ui("day_title", lang); return t.isEmpty ? "اسم اليوم" : t }
    static func body(_ n: AsmaName, _ lang: String) -> String {
        switch lang {
        case "ar", "ur": return n.ar + " — " + n.meaningFor(lang)
        default: return n.translit(lang) + " (" + n.ar + ") — " + n.meaningFor(lang)
        }
    }
}

/* ------------------------------------------------------------------ share card */

/// One renderer for every share card of this release (Android CardShare): story 1080×1920 or square 1080×1080, the tasbeeh scene
/// behind (softened), text and marks drawn at full size, the sun mark + «تفاؤل» + t.me/tafaulapp. No stars, no figures.
enum CardShare {
    struct Spec {
        var header: String
        var main: String; var mainAmiri = true; var mainSize: CGFloat = 150
        var pre: String? = nil
        var sub: String? = nil; var subLtr = false
        var bodyLabel: String? = nil; var body: String? = nil; var bodyRtl = true
        var ring: Int? = nil
    }
    static func forName(_ s: AsmaSet, _ n: AsmaName, _ lang: String, day: Bool = false) -> Spec {
        let h = day ? AsmaDay.title(s, lang) : (s.ui("share_from", lang).isEmpty ? "من أسماء الله الحسنى" : s.ui("share_from", lang))
        return Spec(header: h, main: n.ar, sub: (lang == "ar" || lang == "ur") ? nil : n.translit(lang), subLtr: true,
                    body: n.meaningFor(lang), bodyRtl: lang == "ar" || lang == "ur", ring: n.n - 1)
    }
    static func forHadith(_ d: HadithSet, _ h: HadithItem, _ lang: String) -> Spec {
        let t = d.ui("title", lang)
        return Spec(header: t.isEmpty ? "حديث اليوم" : t, main: h.ar, mainSize: h.ar.count > 170 ? 54 : (h.ar.count > 110 ? 62 : 70),
                    pre: h.narrator.isEmpty ? nil : h.narrator, sub: h.refAr,
                    bodyLabel: lang == "ar" ? nil : (d.ui("tr_label", lang).isEmpty ? "ترجمة المعنى" : d.ui("tr_label", lang)),
                    body: lang == "ar" ? nil : h.meaningFor(lang), bodyRtl: lang == "ur")
    }

    static func poster(_ shown: TsbMedia.Shown?) -> UIImage? {
        var sh = shown
        if sh == nil {
            let last = UserDefaults.standard.string(forKey: "tsb.lastbg")
            if let b = TsbMedia.list().first(where: { $0.id == last }), TsbMedia.ready(b) { sh = TsbMedia.shown(b) } else { sh = TsbMedia.fallback }
        }
        return sh?.poster.flatMap { UIImage(contentsOfFile: $0.path) }
    }

    /// A softened, centre-cropped copy of the scene: recognisable, while all text on top stays crisp.
    static func soft(_ img: UIImage, _ size: CGSize) -> UIImage {
        func scaled(_ i: UIImage, _ w: CGFloat, _ h: CGFloat) -> UIImage {
            let f = UIGraphicsImageRendererFormat(); f.scale = 1
            return UIGraphicsImageRenderer(size: CGSize(width: w, height: h), format: f).image { _ in
                let ir = i.size.width / max(i.size.height, 1), dr = w / h
                let r = ir > dr ? CGRect(x: (w - h * ir) / 2, y: 0, width: h * ir, height: h) : CGRect(x: 0, y: (h - w / ir) / 2, width: w, height: w / ir)
                i.draw(in: r)
            }
        }
        let dr = size.width / size.height
        var i = scaled(img, 240, 240 / dr); i = scaled(i, 120, 120 / dr); i = scaled(i, 360, 360 / dr)
        return scaled(i, size.width, size.height)
    }

    /// A straight round-capped line (UIKit path: keeps the binary off the CoreGraphics Swift overlay dylib).
    static func seg(_ a: CGPoint, _ b: CGPoint, _ w: CGFloat, _ c: UIColor) {
        c.setStroke(); let p = UIBezierPath(); p.move(to: a); p.addLine(to: b); p.lineWidth = w; p.lineCapStyle = .round; p.stroke()
    }

    static func render(_ s: Spec, poster: UIImage?, square: Bool) -> UIImage {
        let W: CGFloat = 1080, H: CGFloat = square ? 1080 : 1920
        let f = UIGraphicsImageRendererFormat(); f.scale = 1; f.opaque = true
        return UIGraphicsImageRenderer(size: CGSize(width: W, height: H), format: f).image { ctx in
            let cg = ctx.cgContext
            if let poster { soft(poster, CGSize(width: W, height: H)).draw(at: .zero) } else { UIColor(red: 0.04, green: 0.035, blue: 0.07, alpha: 1).setFill(); cg.fill(CGRect(x: 0, y: 0, width: W, height: H)) }
            let cols = [UIColor(white: 0, alpha: 0.65).cgColor, UIColor(white: 0, alpha: 0.4).cgColor, UIColor(white: 0, alpha: 0.45).cgColor, UIColor(white: 0, alpha: 0.8).cgColor] as CFArray
            if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cols, locations: [0, 0.3, 0.62, 1]) { cg.drawLinearGradient(g, start: .zero, end: CGPoint(x: 0, y: H), options: []) }
            func font(_ n: String, _ sz: CGFloat, bold: Bool = false) -> UIFont { UIFont(name: n, size: sz) ?? .systemFont(ofSize: sz, weight: bold ? .bold : .medium) }
            func attr(_ t: String, _ fnt: UIFont, _ color: UIColor, rtl: Bool, shadow: Bool = true, spacing: CGFloat = 0) -> NSAttributedString {
                let ps = NSMutableParagraphStyle(); ps.alignment = .center; ps.baseWritingDirection = rtl ? .rightToLeft : .leftToRight; ps.lineSpacing = spacing
                var a: [NSAttributedString.Key: Any] = [.font: fnt, .foregroundColor: color, .paragraphStyle: ps]
                if shadow { let sh = NSShadow(); sh.shadowColor = UIColor(white: 0, alpha: 0.5); sh.shadowBlurRadius = 16; sh.shadowOffset = CGSize(width: 0, height: 3); a[.shadow] = sh }
                return NSAttributedString(string: t, attributes: a)
            }
            func height(_ a: NSAttributedString, _ w: CGFloat) -> CGFloat { ceil(a.boundingRect(with: CGSize(width: w, height: 3000), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).height) }
            @discardableResult func draw(_ a: NSAttributedString, _ y: CGFloat, _ w: CGFloat) -> CGFloat {
                let h = height(a, w); a.draw(with: CGRect(x: (W - w) / 2, y: y, width: w, height: h), options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil); return h
            }
            /// largest size ≤ sz whose text fits maxH (and one line when oneLine)
            func fit(_ t: String, _ name: String, _ sz: CGFloat, _ minSz: CGFloat, _ color: UIColor, _ w: CGFloat, _ maxH: CGFloat, rtl: Bool, oneLine: Bool = false, spacing: CGFloat = 0) -> NSAttributedString {
                var z = sz
                while true {
                    let a = attr(t, font(name, z), color, rtl: rtl, spacing: spacing)
                    let one = a.size().width <= w
                    if (height(a, w) <= maxH && (!oneLine || one)) || z <= minSz { return a }
                    z -= 3
                }
            }
            let red = UIColor(red: 0.898, green: 0.137, blue: 0.239, alpha: 1)
            // header pill
            let hp = attr(s.header, font("Tajawal-Bold", square ? 34 : 40, bold: true), UIColor(white: 1, alpha: 0.9), rtl: true, shadow: false)
            let hw = min(hp.size().width, 900) + 64, hy: CGFloat = square ? 70 : 170
            UIColor(white: 1, alpha: 0.18).setFill()
            UIBezierPath(roundedRect: CGRect(x: W / 2 - hw / 2, y: hy, width: hw, height: height(hp, 900) + 26), cornerRadius: 40).fill()
            draw(hp, hy + 13, 900)
            var y: CGFloat
            if let ring = s.ring {
                let cx = W / 2, cy: CGFloat = square ? 430 : 820, R: CGFloat = square ? 250 : 345
                UIColor(red: 0.07, green: 0.07, blue: 0.08, alpha: 0.62).setFill(); cg.fillEllipse(in: CGRect(x: cx - R, y: cy - R, width: 2 * R, height: 2 * R))
                cg.setStrokeColor(UIColor(white: 1, alpha: 0.25).cgColor); cg.setLineWidth(3); cg.strokeEllipse(in: CGRect(x: cx - R + 1.5, y: cy - R + 1.5, width: 2 * R - 3, height: 2 * R - 3))
                for k in 0..<99 {
                    let th = Double(k) * 2 * .pi / 99, dx = CGFloat(sin(th)), dy = CGFloat(-cos(th))
                    let major = k % 11 == 0, on = k <= ring
                    let r2 = R * 0.95, r1 = major ? R * 0.87 : R * 0.905
                    seg(CGPoint(x: cx + dx * r1, y: cy + dy * r1), CGPoint(x: cx + dx * r2, y: cy + dy * r2), major ? 5 : 3, UIColor(white: 1, alpha: on ? (major ? 0.95 : 0.78) : (major ? 0.42 : 0.22)))
                }
                let th = Double(ring) * 2 * .pi / 99, dx = CGFloat(sin(th)), dy = CGFloat(-cos(th))
                seg(CGPoint(x: cx + dx * R * 0.84, y: cy + dy * R * 0.84), CGPoint(x: cx + dx * R * 0.97, y: cy + dy * R * 0.97), 7, red)
                cg.setStrokeColor(UIColor(red: 1, green: 0.353, blue: 0.306, alpha: 1).cgColor); cg.setLineWidth(5)
                cg.strokeEllipse(in: CGRect(x: cx + dx * R * 0.905 - 15, y: cy + dy * R * 0.905 - 15, width: 30, height: 30))
                let nl = fit(s.main, "Amiri-Regular", s.mainSize * (square ? 0.82 : 1), 60, .white, R * 1.5, R * 0.9, rtl: true, oneLine: true)
                let nh = height(nl, R * 1.5)
                draw(nl, cy - nh / 2 - 8, R * 1.5)
                red.setFill(); UIBezierPath(roundedRect: CGRect(x: cx - 34, y: cy + nh / 2 + 2, width: 68, height: 7), cornerRadius: 4).fill()
                y = cy + R + (square ? 38 : 70)
            } else {
                y = square ? 170 : 380
                let maxMain: CGFloat = square ? 470 : 820
                if let p = s.pre { y += draw(attr(p, font("Tajawal-Medium", square ? 34 : 40), UIColor(white: 1, alpha: 0.8), rtl: true), y, 900) + 22 }
                let ml = fit(s.main, "Amiri-Regular", s.mainSize * (square ? 0.8 : 1), 34, .white, 880, maxMain, rtl: true, spacing: 8)
                let mh = height(ml, 880)
                UIColor(white: 0, alpha: 0.32).setFill(); UIBezierPath(roundedRect: CGRect(x: 60, y: y - 34, width: W - 120, height: mh + 68), cornerRadius: 46).fill()
                draw(ml, y, 880); y += mh + 60
            }
            if let sub = s.sub {
                let isName = s.ring != nil
                let f = isName && s.subLtr ? UIFont.systemFont(ofSize: square ? 44 : 54, weight: .bold) : font("Tajawal-Bold", isName ? (square ? 44 : 54) : (square ? 30 : 36), bold: true)
                y += draw(attr(sub, f, isName ? .white : UIColor(white: 1, alpha: 0.7), rtl: !s.subLtr), y, 920) + (isName ? 18 : 30)
            }
            let footTop: CGFloat = square ? 940 : 1640
            if let bl = s.bodyLabel { y += draw(attr(bl, font("Tajawal-Bold", square ? 28 : 32, bold: true), UIColor(white: 1, alpha: 0.6), rtl: true, shadow: false), y, 900) + 10 }
            if let b = s.body {
                let a = fit(b, s.bodyRtl ? "Tajawal-Medium" : ".SFUI-Regular", square ? 38 : 46, 26, UIColor(white: 1, alpha: 0.9), 900, footTop - y - 40, rtl: s.bodyRtl, spacing: 6)
                draw(a, y, 900)
            }
            // brand
            let bl = attr("تفاؤل", font("Tajawal-Bold", square ? 50 : 60, bold: true), .white, rtl: true, shadow: false)
            let bw = bl.size().width, markS: CGFloat = square ? 54 : 64, gap: CGFloat = 18
            let x0 = (W - (markS + gap + bw)) / 2, bh = bl.size().height
            sunMark(cg, CGPoint(x: x0 + markS / 2, y: footTop + bh / 2), markS)
            bl.draw(at: CGPoint(x: x0 + markS + gap, y: footTop))
            draw(attr("t.me/tafaulapp", font("Tajawal-Medium", square ? 28 : 32), UIColor(white: 1, alpha: 0.65), rtl: false, shadow: false), footTop + bh + 6, 600)
        }
    }

    /// The app's mark (rising sun over two lines), white — same drawing as the dial's centre.
    static func sunMark(_ cg: CGContext, _ c: CGPoint, _ size: CGFloat) {
        let u = size * 0.62, y0 = c.y + u * 0.10, sun = u * 0.36
        UIGraphicsPushContext(cg); defer { UIGraphicsPopContext() }
        UIColor.white.setFill()
        let p = UIBezierPath(); p.move(to: CGPoint(x: c.x - sun, y: y0)); p.addArc(withCenter: CGPoint(x: c.x, y: y0), radius: sun, startAngle: .pi, endAngle: 0, clockwise: true); p.close(); p.fill()
        for i in 0..<5 {
            let th = (-150.0 + Double(i) * 30.0) * .pi / 180, dx = CGFloat(cos(th)), dy = CGFloat(sin(th))
            seg(CGPoint(x: c.x + dx * u * 0.52, y: y0 + dy * u * 0.52), CGPoint(x: c.x + dx * u * 0.74, y: y0 + dy * u * 0.74), u * 0.085, .white)
        }
        seg(CGPoint(x: c.x - u * 0.78, y: y0 + u * 0.16), CGPoint(x: c.x + u * 0.78, y: y0 + u * 0.16), u * 0.075, .white)
        seg(CGPoint(x: c.x - u * 0.46, y: y0 + u * 0.34), CGPoint(x: c.x + u * 0.46, y: y0 + u * 0.34), u * 0.075, UIColor(white: 1, alpha: 0.7))
    }

    /// «مشاركة»: both shapes rendered, the person picks one, then the app's share hub (WhatsApp · Instagram · Snapchat · more).
    @MainActor static func pick(_ s: Spec, shown: TsbMedia.Shown?) {
        let p = poster(shown)
        let story = render(s, poster: p, square: false), square = render(s, poster: p, square: true)
        guard let vc = SocialShare.topVC() else { ShareInApp54.hub([story, "t.me/tafaulapp"]); return }
        let d = AsmaData.load(), lang = AsmaData.lang
        var host: UIViewController? = nil
        let v = CardShareChooser(story: story, square: square,
                                 title: d.ui("share_pick", lang), storyLabel: d.ui("share_story", lang), squareLabel: d.ui("share_square", lang)) { img in
            host?.dismiss(animated: true) { ShareInApp54.hub([img, "t.me/tafaulapp"]) }
        }
        let h = UIHostingController(rootView: v); host = h
        if let sheet = h.sheetPresentationController { sheet.detents = [.medium()]; sheet.prefersGrabberVisible = true }
        vc.present(h, animated: true)
    }
}

struct CardShareChooser: View {
    let story: UIImage; let square: UIImage
    let title: String; let storyLabel: String; let squareLabel: String
    let pick: (UIImage) -> Void
    var body: some View {
        VStack(spacing: 14) {
            Text(verbatim: title.isEmpty ? "اختر شكل الصورة" : title).font(.system(size: 17, weight: .bold)).padding(.top, 22)
            HStack(alignment: .bottom, spacing: 28) {
                option(story, storyLabel.isEmpty ? "ستوري" : storyLabel, width: 120)
                option(square, squareLabel.isEmpty ? "مربع" : squareLabel, width: 160)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
        .environment(\.layoutDirection, Lang.direction)
    }
    private func option(_ img: UIImage, _ label: String, width: CGFloat) -> some View {
        Button { pick(img) } label: {
            VStack(spacing: 8) {
                Image(uiImage: img).resizable().aspectRatio(img.size.width / img.size.height, contentMode: .fit).frame(width: width)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(Color.primary.opacity(0.15), lineWidth: 1))
                Text(verbatim: label).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
            }
        }
        .buttonStyle(.plain)
    }
}

/* ------------------------------------------------------------------ home card «اسم اليوم» */

struct AsmaDayCard: View {
    @EnvironmentObject var store: Store
    @StateObject private var data = Box(AsmaData.load())
    var body: some View {
        let s = data.v, lang = AsmaData.lang
        if let n = AsmaDay.name(s) {
            VStack(spacing: 6) {
                HStack(spacing: 8) {
                    Circle().fill(AsmaUI.red).frame(width: 7, height: 7)
                    Text(verbatim: AsmaDay.title(s, lang)).font(.system(size: 13, weight: .bold)).opacity(0.8)
                    Spacer()
                    if AsmaFeatures.share {
                        Button { CardShare.pick(CardShare.forName(s, n, lang, day: true), shown: nil) } label: {
                            Image(systemName: "square.and.arrow.up").font(.system(size: 14, weight: .semibold)).frame(width: 32, height: 32)
                        }.buttonStyle(.borderless)
                    }
                }
                Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 34)).lineLimit(1).minimumScaleFactor(0.6)
                    .environment(\.layoutDirection, .rightToLeft).frame(height: 54)
                if lang != "ar" && lang != "ur" { Text(verbatim: n.translit(lang)).font(.system(size: 14, weight: .semibold)).opacity(0.8) }
                Text(verbatim: n.meaningFor(lang)).font(.system(size: 14, weight: .medium)).multilineTextAlignment(.center).lineLimit(3).opacity(0.78)
            }
            .padding(.vertical, 12).padding(.horizontal, 14)
            .glassCard(22, interactive: true)
            .contentShape(Rectangle())
            .onTapGesture { AsmaIntent.pending = "day"; store.go(.asma) }
            .onAppear { AsmaData.refresh { data.v = $0 } }
        }
    }
}

/* ------------------------------------------------------------------ «احفظها» */

enum AsmaQuiz {
    static let round = 10
    struct Q: Equatable { let answer: Int; let options: [Int]; let reverse: Bool }
    static var d: UserDefaults { .standard }
    static func levels() -> [Int] {
        let s = Array(d.string(forKey: "asma.q.lv") ?? "")
        return (0..<AsmaData.count).map { i in i < s.count ? min(max(Int(String(s[i])) ?? 0, 0), 3) : 0 }
    }
    static func saveLevels(_ lv: [Int]) { d.set(lv.map(String.init).joined(), forKey: "asma.q.lv") }
    static func mastered(_ lv: [Int]) -> Int { lv.filter { $0 >= 2 }.count }
    static func today() -> String { DayKey.of(Date()) }
    static func yesterday() -> String { DayKey.of(Calendar.current.date(byAdding: .day, value: -1, to: Date()) ?? Date()) }
    static func streak() -> Int {
        guard let last = d.string(forKey: "asma.q.day") else { return 0 }
        return (last == today() || last == yesterday()) ? d.integer(forKey: "asma.q.streak") : 0
    }
    private static func touchDay() {
        let last = d.string(forKey: "asma.q.day")
        if last == today() { return }
        d.set(last == yesterday() ? d.integer(forKey: "asma.q.streak") + 1 : 1, forKey: "asma.q.streak")
        d.set(today(), forKey: "asma.q.day")
    }
    static func confusable(_ s: AsmaSet, _ a: Int, _ b: Int) -> Bool {
        let na = s.names[a].n, nb = s.names[b].n
        return s.groups.contains { $0.contains(na) && $0.contains(nb) }
    }
    /// Unmastered names first (weights 6/4/1/½ by level), never one of the last few answers; options never look alike.
    static func next(_ s: AsmaSet, _ lv: [Int], recent: [Int], reverse: Bool, lang: String) -> Q {
        let w: [Double] = (0..<AsmaData.count).map { i in recent.contains(i) ? 0 : [6.0, 4.0, 1.0, 0.5][lv[i]] }
        var r = Double.random(in: 0..<w.reduce(0, +)), ans = 0
        for i in w.indices { r -= w[i]; if r <= 0 { ans = i; break } }
        var pool = (0..<AsmaData.count).filter { $0 != ans && !confusable(s, ans, $0) && s.names[$0].meaningFor(lang) != s.names[ans].meaningFor(lang) }
        var opts: [Int] = []
        while opts.count < 3 && !pool.isEmpty {
            let c = pool.remove(at: Int.random(in: 0..<pool.count))
            if !opts.contains(where: { confusable(s, $0, c) }) { opts.append(c) }
        }
        opts.append(ans)
        return Q(answer: ans, options: opts.shuffled(), reverse: reverse)
    }
    static func answer(_ q: Q, _ chosen: Int) -> Bool {
        let ok = chosen == q.answer
        var lv = levels(); lv[q.answer] = ok ? min(lv[q.answer] + 1, 3) : 0; saveLevels(lv)
        touchDay()
        return ok
    }
}

final class AsmaQuizModel: ObservableObject {
    let set: AsmaSet; let lang: String
    @Published var round = 0
    @Published var score = 0
    @Published var finished = false
    @Published var lv: [Int] = AsmaQuiz.levels()
    @Published var q: AsmaQuiz.Q
    @Published var picked: Int? = nil
    var recent: [Int] = []
    private let light = UIImpactFeedbackGenerator(style: .light)
    private let soft = UINotificationFeedbackGenerator()
    init(set: AsmaSet, lang: String) {
        self.set = set; self.lang = lang
        q = AsmaQuiz.next(set, AsmaQuiz.levels(), recent: [], reverse: false, lang: lang)
        TsbAudio.shared.prepare()
    }
    func choose(_ o: Int) {
        guard picked == nil, !finished else { return }
        picked = o
        let ok = AsmaQuiz.answer(q, o)
        lv = AsmaQuiz.levels()
        if ok { score += 1; TsbAudio.shared.tap(); light.impactOccurred() } else { soft.notificationOccurred(.warning) }
        DispatchQueue.main.asyncAfter(deadline: .now() + (ok ? 0.95 : 1.9)) { [weak self] in self?.advance() }
    }
    private func advance() {
        recent.append(q.answer); if recent.count > 6 { recent.removeFirst() }
        withAnimation(.easeInOut(duration: 0.3)) {
            if round + 1 >= AsmaQuiz.round { finished = true; TsbAudio.shared.complete() }
            else { round += 1; q = AsmaQuiz.next(set, lv, recent: recent, reverse: round % 2 == 1, lang: lang) }
            picked = nil
        }
    }
    func again() {
        withAnimation { round = 0; score = 0; finished = false; q = AsmaQuiz.next(set, lv, recent: recent, reverse: false, lang: lang) }
    }
}

struct AsmaQuizView: View {
    let set: AsmaSet; let lang: String; let close: () -> Void
    @StateObject private var m: AsmaQuizModel
    init(set: AsmaSet, lang: String, close: @escaping () -> Void) {
        self.set = set; self.lang = lang; self.close = close
        _m = StateObject(wrappedValue: AsmaQuizModel(set: set, lang: lang))
    }
    private func f(_ size: CGFloat, bold: Bool = false) -> Font {
        lang == "ar" ? .custom(bold ? "Tajawal-Bold" : "Tajawal-Medium", size: size) : .system(size: size, weight: bold ? .bold : .medium)
    }
    private func fmt(_ k: String, _ a: Int, _ b: Int) -> String { set.ui(k, lang).replacingOccurrences(of: "{0}", with: a.ar).replacingOccurrences(of: "{1}", with: b.ar) }

    var body: some View {
        let mastered = AsmaQuiz.mastered(m.lv), streak = AsmaQuiz.streak()
        VStack(spacing: 0) {
            HStack {
                Text(verbatim: fmt("quiz_mastered", mastered, AsmaData.count)).font(f(13.5, bold: true)).foregroundColor(.white.opacity(0.9)).lineLimit(1)
                Spacer()
                if streak > 0 { Text(verbatim: "🔥 " + set.ui("quiz_streak", lang) + ": " + streak.ar).font(f(13)).foregroundColor(.white.opacity(0.85)).lineLimit(1) }
                Button(action: close) { Image(systemName: "xmark").font(.system(size: 13, weight: .bold)).foregroundColor(.white.opacity(0.8)).frame(width: 30, height: 30).background(Circle().fill(.white.opacity(0.12))) }
                    .buttonStyle(.plain).padding(.leading, 8)
            }
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(.white.opacity(0.12))
                    Capsule().fill(LinearGradient(colors: [AsmaUI.red, Color(red: 1, green: 0.35, blue: 0.31)], startPoint: .leading, endPoint: .trailing))
                        .frame(width: g.size.width * CGFloat(mastered) / CGFloat(AsmaData.count))
                }
            }
            .frame(height: 5).padding(.top, 6).animation(.easeOut(duration: 0.5), value: mastered)
            Spacer().frame(height: 18)
            if m.finished { result } else { question }
        }
        .padding(.horizontal, 20)
    }

    private var result: some View {
        VStack(spacing: 10) {
            Spacer()
            Text(verbatim: fmt("quiz_result", m.score, AsmaQuiz.round)).font(f(24, bold: true)).foregroundColor(.white).multilineTextAlignment(.center)
            Text(verbatim: fmt("quiz_mastered", AsmaQuiz.mastered(m.lv), AsmaData.count)).font(f(15)).foregroundColor(.white.opacity(0.7))
            Button { m.again() } label: {
                Text(verbatim: set.ui("quiz_again", lang)).font(f(16, bold: true)).foregroundColor(.white).padding(.horizontal, 26).padding(.vertical, 11).background(Capsule().fill(AsmaUI.red))
            }.buttonStyle(.plain).padding(.top, 16)
            Button(action: close) { Text(verbatim: set.ui("quiz_back", lang)).font(f(14)).foregroundColor(.white.opacity(0.75)).padding(8) }.buttonStyle(.plain)
            Spacer()
        }
    }

    private var question: some View {
        let q = m.q, a = set.names[q.answer]
        return VStack(spacing: 0) {
            HStack(spacing: 10) {
                Text(verbatim: fmt("quiz_round", m.round + 1, AsmaQuiz.round)).font(f(12.5)).foregroundColor(.white.opacity(0.6))
                HStack(spacing: 3) {
                    ForEach(0..<AsmaQuiz.round, id: \.self) { i in
                        Capsule().fill(.white.opacity(i < m.round || (i == m.round && m.picked != nil) ? 0.85 : 0.16)).frame(height: 3)
                    }
                }
            }
            Spacer().frame(height: 14)
            VStack(spacing: 10) {
                Text(verbatim: set.ui(q.reverse ? "quiz_q_meaning" : "quiz_q_name", lang)).font(f(14)).foregroundColor(.white.opacity(0.65)).multilineTextAlignment(.center)
                VStack(spacing: 4) {
                    if q.reverse {
                        Text(verbatim: a.ar).font(.custom("Amiri-Regular", size: 40)).foregroundColor(.white).lineLimit(1).minimumScaleFactor(0.6).environment(\.layoutDirection, .rightToLeft)
                        if lang != "ar" && lang != "ur" { Text(verbatim: a.translit(lang)).font(.system(size: 15, weight: .semibold)).foregroundColor(.white.opacity(0.8)) }
                    } else {
                        Text(verbatim: a.meaningFor(lang)).font(f(17)).foregroundColor(.white).multilineTextAlignment(.center).lineSpacing(6).lineLimit(4).minimumScaleFactor(0.7)
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 112)
                .padding(.horizontal, 18).padding(.vertical, 14)
                .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.black.opacity(0.34)))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(.white.opacity(0.10), lineWidth: 1))
                Spacer().frame(height: 6)
                ForEach(q.options, id: \.self) { o in option(o, q) }
            }
            .id("\(m.round)-\(q.answer)")
            .transition(.asymmetric(insertion: .opacity.combined(with: .offset(x: Lang.rtl ? -30 : 30)), removal: .opacity))
            Spacer(minLength: 0)
        }
    }

    private func option(_ o: Int, _ q: AsmaQuiz.Q) -> some View {
        let n = set.names[o]
        let state = m.picked == nil ? 0 : (o == q.answer ? 1 : (o == m.picked ? 2 : 3))
        let bg: Color = state == 1 ? Color(red: 0.18, green: 0.70, blue: 0.42).opacity(0.85) : (state == 2 ? AsmaUI.red.opacity(0.85) : .white.opacity(state == 3 ? 0.05 : 0.10))
        return Button { m.choose(o) } label: {
            Group {
                if q.reverse {
                    Text(verbatim: n.meaningFor(lang)).font(f(14.5)).multilineTextAlignment(.center).lineLimit(3).minimumScaleFactor(0.75).padding(.vertical, 10)
                } else {
                    Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 26)).lineLimit(1).environment(\.layoutDirection, .rightToLeft).padding(.vertical, 4)
                }
            }
            .foregroundColor(.white.opacity(state == 3 ? 0.45 : 1))
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 14)
            .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(bg))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(.white.opacity(state == 0 ? 0.14 : 0), lineWidth: 1))
            .scaleEffect(state == 1 ? 1.03 : 1)
            .animation(.easeOut(duration: 0.22), value: state)
        }
        .buttonStyle(.plain)
        .disabled(m.picked != nil)
        .padding(.vertical, 5)
    }
}

/* ------------------------------------------------------------------ «حديث اليوم» */

struct HadithItem {
    let n: Int; let ar: String; let narrator: String; let refAr: String; let refEn: String; let meaning: [String: String]
    func meaningFor(_ l: String) -> String { if let m = meaning[l], !m.isEmpty { return m }; return meaning["en"] ?? "" }
}
struct HadithSet {
    var items: [HadithItem] = []; var ui: [String: [String: String]] = [:]; var version = 0; var anchor = "2026-11-02"
    func ui(_ k: String, _ l: String) -> String {
        if let v = ui[l]?[k], !v.isEmpty { return v }
        return ui["en"]?[k] ?? ui["ar"]?[k] ?? ""
    }
}

/// Bundled hadith_daily.json (Bukhari / Muslim only, each verified on sunnah.com and dorar.net); the server copy replaces it when it
/// validates and is at least as new.
enum HadithData {
    static let url = URL(string: Backend.base + "/hadith/v1/daily.json")!
    static var enabled: Bool { Remote.shared.flag("hadith_day_enabled", true) }
    static var cacheURL: URL {
        let d = (FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? URL(fileURLWithPath: NSTemporaryDirectory())).appendingPathComponent("hadith", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d.appendingPathComponent("daily.json")
    }
    static func parse(_ data: Data) -> HadithSet? {
        guard let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any], let arr = o["items"] as? [[String: Any]] else { return nil }
        var s = HadithSet()
        for e in arr {
            guard let n = e["n"] as? Int, let ar = e["ar"] as? String else { return nil }
            s.items.append(HadithItem(n: n, ar: ar, narrator: e["narrator_ar"] as? String ?? "", refAr: e["ref_ar"] as? String ?? "", refEn: e["ref_en"] as? String ?? "",
                                      meaning: e["meaning"] as? [String: String] ?? [:]))
        }
        s.items.sort { $0.n < $1.n }
        s.ui = o["ui"] as? [String: [String: String]] ?? [:]
        s.version = o["version"] as? Int ?? 1
        if let a = o["anchor"] as? String, DayIndex.date(a) != nil { s.anchor = a }
        if s.items.isEmpty || s.items.contains(where: { $0.ar.isEmpty || $0.refAr.isEmpty || $0.meaningFor("en").isEmpty }) { return nil }
        return s
    }
    static func bundled() -> HadithSet? { Bundle.main.url(forResource: "hadith_daily", withExtension: "json").flatMap { try? Data(contentsOf: $0) }.flatMap(parse) }
    static func load() -> HadithSet? {
        let b = bundled()
        if let d = try? Data(contentsOf: cacheURL), let c = parse(d), c.version >= (b?.version ?? 0) { return c }
        return b
    }
    static func today(_ s: HadithSet, _ now: Date = Date()) -> HadithItem { s.items[DayIndex.of(s.anchor, s.items.count, now)] }
    static func refresh(_ done: @escaping (HadithSet) -> Void) {
        let last = UserDefaults.standard.double(forKey: "hadith.fetchedAt")
        if Date().timeIntervalSince1970 - last < 6 * 3600, FileManager.default.fileExists(atPath: cacheURL.path) { return }
        var r = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 15)
        r.setValue("application/json", forHTTPHeaderField: "Accept")
        URLSession.shared.dataTask(with: r) { data, resp, _ in
            guard let data, (resp as? HTTPURLResponse)?.statusCode == 200, let s = parse(data) else { return }
            try? data.write(to: cacheURL, options: .atomic)
            DispatchQueue.main.async {
                UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "hadith.fetchedAt")
                if s.version >= (bundled()?.version ?? 0) { done(s) }
            }
        }.resume()
    }
}

struct HadithDayCard: View {
    @StateObject private var data = Box(HadithData.load())
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        let lang = AsmaData.lang
        if HadithData.enabled, let s = data.v, !s.items.isEmpty {
            let h = HadithData.today(s)
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    Image(systemName: "text.book.closed.fill").font(.system(size: 14, weight: .semibold)).foregroundStyle(.teal)
                    Text(verbatim: s.ui("title", lang).isEmpty ? L("حديث اليوم") : s.ui("title", lang)).font(.system(size: 13, weight: .bold)).opacity(0.8)
                    Spacer()
                    Button { Store.shared.storyCard = StoryCardPayload.fromHadith(narrator: h.narrator, text: h.ar, ref: lang == "ar" ? h.refAr : h.refEn) } label: {
                        Image(systemName: "square.and.arrow.up").font(.system(size: 14, weight: .semibold)).frame(width: 32, height: 32)
                    }.buttonStyle(.borderless)
                }
                if !h.narrator.isEmpty { Text(verbatim: h.narrator).font(.system(size: 12, weight: .medium)).opacity(0.65).frame(maxWidth: .infinity, alignment: .trailing) }
                Text(verbatim: h.ar).font(.custom("Amiri-Regular", size: 19)).lineSpacing(6).multilineTextAlignment(.center).frame(maxWidth: .infinity)
                    .environment(\.layoutDirection, .rightToLeft)
                if lang != "ar" {
                    Text(verbatim: h.meaningFor(lang)).font(.system(size: 14, weight: .medium)).multilineTextAlignment(.center).opacity(0.8).frame(maxWidth: .infinity)
                }
                Text(verbatim: lang == "ar" ? h.refAr : h.refEn).font(.caption.weight(.semibold)).opacity(0.6).frame(maxWidth: .infinity)
            }
            .padding(.vertical, 12).padding(.horizontal, 14)
            .glassCard(22)
            .onAppear { HadithData.refresh { data.v = $0 } }
        }
    }
}

/* ------------------------------------------------------------------ «وضع الجمعة» */

enum FridayMode {
    static var enabled: Bool { Remote.shared.flag("friday_mode_enabled", true) }
    /// On by default; it only schedules when notifications are already allowed (no new permission prompt). Replaces «rem.fri».
    static var on: Bool {
        get { UserDefaults.standard.object(forKey: "fri.on") == nil ? true : UserDefaults.standard.bool(forKey: "fri.on") }
        set { UserDefaults.standard.set(newValue, forKey: "fri.on"); Notifications.reschedule() }
    }
    static var active: Bool { enabled && on }
    static func isFriday(_ d: Date = Date()) -> Bool { Calendar(identifier: .gregorian).component(.weekday, from: d) == 6 }
    static func lastHour(_ d: Date = Date()) -> (Date, Date)? {
        guard let t = PrayerStore.shared.times(d) else { return nil }
        return (t.maghrib.addingTimeInterval(-3600), t.maghrib)
    }
    static var kahfDone: Bool {
        get { UserDefaults.standard.string(forKey: "fri.kahf") == DayKey.of(Date()) }
        set { UserDefaults.standard.set(newValue ? DayKey.of(Date()) : "", forKey: "fri.kahf") }
    }
}

final class FridayTick: ObservableObject { @Published var n = 0 }

struct FridayCard: View {
    @EnvironmentObject var store: Store
    @StateObject private var tick = FridayTick()
    var body: some View {
        if FridayMode.enabled && FridayMode.isFriday() {
            let now = Date(), w = FridayMode.lastHour(now)
            let inHour = w.map { now >= $0.0 && now < $0.1 } ?? false
            let f: DateFormatter = { let x = DateFormatter(); x.locale = Lang.locale; x.timeStyle = .short; x.dateStyle = .none; return x }()
            let hourSub: String = {
                guard let w else { return L("يحتاج مواقيت الصلاة لمدينتك") }
                if inHour { return L("الآن — أكثِر من الدعاء حتى المغرب ({0})", f.string(from: w.1)) }
                if now >= w.1 { return L("انتهت لهذا اليوم") }
                return L("آخر ساعة قبل المغرب: {0} – {1}", f.string(from: w.0), f.string(from: w.1))
            }()
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 10) {
                    Image(systemName: "building.columns.fill").font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
                        .frame(width: 34, height: 34).background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Color.teal))
                    VStack(alignment: .leading, spacing: 1) {
                        Text(L("يوم الجمعة")).font(.system(size: 17, weight: .bold))
                        Text(L("الكهف · الصلاة على النبي ﷺ · ساعة الدعاء")).font(.system(size: 12.5)).opacity(0.7).lineLimit(1)
                    }
                    Spacer()
                }
                row("book.fill", L("سورة الكهف"), FridayMode.kahfDone ? L("قرأتها اليوم ✓") : L("اقرأها اليوم — تفتح في المصحف"), check: true) {
                    store.go(.mushafRead(MushafRange(kind: .surah, n: 18)))
                }
                row("heart.text.square.fill", L("الصلاة على النبي ﷺ"), L("اللهم صلِّ وسلِّم على نبينا محمد")) {
                    if let p = Phrase.byID(1039) { store.show(p) }
                }
                row("clock.fill", L("ساعة الدعاء"), hourSub, highlight: inHour) { store.go(.prayer) }
            }
            .padding(.vertical, 12).padding(.horizontal, 14)
            .glassCard(22, tint: Color.teal.opacity(0.25))
        }
    }
    private func row(_ icon: String, _ title: String, _ sub: String, check: Bool = false, highlight: Bool = false, _ action: @escaping () -> Void) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(highlight ? Color.white : Color.teal)
                .frame(width: 32, height: 32).background(Circle().fill(highlight ? Color.teal : Color.primary.opacity(0.08)))
            VStack(alignment: .leading, spacing: 1) {
                Text(verbatim: title).font(.system(size: 15, weight: .semibold)).lineLimit(1)
                Text(verbatim: sub).font(.system(size: 12.5)).opacity(highlight ? 0.95 : 0.65).lineLimit(2)
            }
            Spacer()
            if check {
                Button { FridayMode.kahfDone.toggle(); tick.n += 1 } label: {
                    Image(systemName: FridayMode.kahfDone ? "checkmark.circle.fill" : "circle").font(.system(size: 24)).foregroundStyle(FridayMode.kahfDone ? Color.teal : Color.secondary)
                }.buttonStyle(.borderless)
            }
        }
        .padding(.vertical, 6)
        .contentShape(Rectangle())
        .onTapGesture(perform: action)
    }
}

/* ------------------------------------------------------------------ القبلة (v4.9.9 look) */

final class QiblaSceneModel: ObservableObject {
    @Published var shown: TsbMedia.Shown? = nil
    @Published var showScenes = false
    @Published var wasAligned = false
    private let light = UIImpactFeedbackGenerator(style: .light)
    func start() {
        let last = UserDefaults.standard.string(forKey: "tsb.lastbg")
        let p = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: last, picked: TsbChoice.picked, ready: { TsbMedia.ready($0) })
        if let n = p.now { show(TsbMedia.shown(n)) } else if let f = TsbMedia.fallback { show(f) }
        TsbAudio.shared.prepare()
    }
    func show(_ s: TsbMedia.Shown) { withAnimation(.easeInOut(duration: 0.9)) { shown = s }; UserDefaults.standard.set(s.id, forKey: "tsb.lastbg") }
    func pick(_ b: TsbMedia.Bg?) {
        TsbChoice.picked = b?.id ?? ""
        guard let b else {
            showScenes = false
            if let n = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: shown?.id, picked: "", ready: { TsbMedia.ready($0) }).now { show(TsbMedia.shown(n)) }
            return
        }
        if TsbMedia.ready(b) { showScenes = false; show(TsbMedia.shown(b)); return }
        TsbScenes.shared.downloadNow(b) { [weak self] ok in if ok && TsbChoice.picked == b.id { self?.show(TsbMedia.shown(b)) } }
    }
    func aligned(_ a: Bool) {
        if a && !wasAligned { TsbAudio.shared.tap(); light.impactOccurred() }
        wasAligned = a
    }
}

struct QiblaView: View {
    var body: some View {
        if Remote.shared.flag("qibla_style_enabled", true) { QiblaStyledView() } else { QiblaClassicView() }
    }
}

struct QiblaStyledView: View {
    @EnvironmentObject var ps: PrayerStore
    @ObservedObject private var loc = LocationService.shared
    @StateObject private var m = QiblaSceneModel()

    /// v5.0.1 b50: the Qibla uses this session's GPS fix when there is one; otherwise the prayer location — and says which.
    private var coords: Coordinates {
        if let f = loc.fix { return Coordinates(latitude: f.coordinate.latitude, longitude: f.coordinate.longitude) }
        return ps.location.coordinates
    }
    private var placeLine: String {
        if let f = loc.fix {
            let c = f.coordinate
            let here = CLLocation(latitude: ps.location.latitude, longitude: ps.location.longitude)
            let name = (ps.location.automatic && f.distance(from: here) < 20_000) ? CityServer.label(ps.location.name)
                : (CityServer.nearest(lat: c.latitude, lon: c.longitude).map { CityServer.label($0.name) } ?? CityServer.coordName(lat: c.latitude, lon: c.longitude))
            return L("الموقع: {0}", L("{0} (موقعك الحالي)", name))
        }
        if ps.isDefaultLocation { return L("الموقع: {0}", L("{0} (افتراضي)", CityServer.label(ps.location.name))) }
        if ps.location.automatic { return L("الموقع: {0}", CityServer.label(ps.location.name)) }
        return L("الموقع: {0}", L("{0} (مدينة مختارة)", CityServer.label(ps.location.name)))
    }

    var body: some View {
        let bearing = Qibla.bearing(from: coords)
        let heading = loc.heading ?? 0
        let rel = bearing - heading
        let aligned = loc.heading != nil && abs(((rel + 540).truncatingRemainder(dividingBy: 360)) - 180) < 4
        let denied = loc.status == .denied || loc.status == .restricted
        GeometryReader { geo in
            let W = geo.size.width, R = min(W * 0.42, 170)
            ZStack {
                Color(red: 0.02, green: 0.016, blue: 0.05)
                if let sc = m.shown { TsbBackground(shown: sc).id(sc.video).transition(.opacity).frame(width: W, height: geo.size.height).clipped() }
                LinearGradient(stops: [.init(color: .black.opacity(0.55), location: 0), .init(color: .black.opacity(0.28), location: 0.3),
                                       .init(color: .black.opacity(0.42), location: 0.62), .init(color: .black.opacity(0.75), location: 1)], startPoint: .top, endPoint: .bottom)
                    .allowsHitTesting(false)
                VStack(spacing: 22) {
                    Spacer(minLength: 60)
                    Text(aligned ? L("أنت باتجاه القبلة ✓") : L("وجّه أعلى الجوال نحو السهم"))
                        .font(.system(size: 19, weight: .bold)).foregroundColor(aligned ? Color(red: 1, green: 0.42, blue: 0.4) : .white)
                    QiblaDial50(R: R, heading: heading, bearing: bearing, aligned: aligned)
                    VStack(spacing: 6) {
                        Text(verbatim: L("اتجاه القبلة: {0}° من الشمال", Int(bearing.rounded()).ar)).font(.system(size: 15, weight: .semibold))
                        Text(verbatim: L("المسافة إلى مكة: {0} كم", Int(Qibla.distanceKm(from: coords).rounded()).ar)).font(.system(size: 14)).opacity(0.75)
                        Text(verbatim: loc.fixing && loc.fix == nil ? L("جارٍ تحديد موقعك…") : placeLine).font(.caption).opacity(0.7)
                        if loc.fix == nil && !loc.fixing && (ps.isDefaultLocation || denied) {
                            Text(verbatim: L("القبلة محسوبة من موقع افتراضي. فعّل الموقع لاتجاه أدق.")).font(.caption).opacity(0.75)
                            Button {
                                if denied { if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) } }
                                else { loc.requestFix() }
                            } label: {
                                Label(denied ? L("افتح الإعدادات") : L("استخدم موقعي"), systemImage: "location.fill").font(.system(size: 14, weight: .semibold))
                                    .padding(.horizontal, 14).padding(.vertical, 7).background(Color.white.opacity(0.16), in: Capsule())
                            }.buttonStyle(.plain)
                        }
                        if loc.heading == nil { Text(L("البوصلة غير متاحة — ضع الجوال مسطحًا وحرّكه على شكل ٨")).font(.caption).opacity(0.7) }
                    }
                    .foregroundColor(.white).multilineTextAlignment(.center)
                    Spacer(minLength: 40)
                }
                .padding(.horizontal, 24)
            }
            .frame(width: W, height: geo.size.height)
        }
        .ignoresSafeArea()
        .environment(\.colorScheme, .dark)
        .navigationTitle(L("القبلة"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbarColorScheme(.dark, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button { m.showScenes = true } label: { Image(systemName: "photo.on.rectangle").font(.system(size: 15, weight: .semibold)).foregroundColor(.white) }
            }
        }
        .sheet(isPresented: $m.showScenes) { TsbScenePicker(current: m.shown?.id) { b in m.pick(b) }.presentationDetents([.large]) }
        .onChange(of: aligned) { a in m.aligned(a) }
        .onAppear { m.start(); loc.startHeading(); if !denied { loc.requestFix() } }   // v5.0.1 b50: real position (asks once if never asked)
        .onDisappear { loc.stopHeading() }
    }
}

/// v5.0.1 b50: the compass dial drawn with explicit trigonometry and pinned to left-to-right. In b49 the rose was built from
/// rotationEffect/offset under the app's right-to-left layout, which mirrored it: the letters ran ش غ ج ق clockwise (east and west
/// swapped) and the needle with them. Angles here are compass angles (0 = north, clockwise); the screen angle of anything on the
/// rose is (its angle − heading), so north is at the top when the phone faces north.
struct QiblaDial50: View {
    let R: CGFloat; let heading: Double; let bearing: Double; let aligned: Bool
    private func pt(_ deg: Double, _ r: CGFloat, _ c: CGPoint) -> CGPoint {
        let t = deg * .pi / 180
        return CGPoint(x: c.x + CGFloat(sin(t)) * r, y: c.y - CGFloat(cos(t)) * r)
    }
    var body: some View {
        let red = AsmaUI.red
        let S = 2 * R + 28
        ZStack {
            Canvas { ctx, size in
                let c = CGPoint(x: size.width / 2, y: size.height / 2)
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - R, y: c.y - R, width: 2 * R, height: 2 * R)), with: .color(Color(red: 0.07, green: 0.07, blue: 0.08).opacity(0.62)))
                ctx.stroke(Path(ellipseIn: CGRect(x: c.x - R, y: c.y - R, width: 2 * R, height: 2 * R)), with: .color(.white.opacity(0.22)), lineWidth: 1.2)
                // ticks every 5°, longer every 10°, major every 30°, cardinal every 90° (north red)
                for i in 0..<72 {
                    let a = Double(i) * 5
                    let card = i % 18 == 0, major = i % 6 == 0, ten = i % 2 == 0
                    let len: CGFloat = card ? 0.14 : (major ? 0.10 : (ten ? 0.065 : 0.04))
                    var p = Path(); p.move(to: pt(a - heading, R * 0.95, c)); p.addLine(to: pt(a - heading, R * (0.95 - len), c))
                    let col: Color = (i == 0) ? red : .white.opacity(card ? 0.95 : (major ? 0.8 : (ten ? 0.5 : 0.28)))
                    ctx.stroke(p, with: .color(col), style: StrokeStyle(lineWidth: card ? 3 : (major ? 2 : 1.2), lineCap: .round))
                }
                // fixed index at the top = where the phone points
                var tri = Path()
                tri.move(to: CGPoint(x: c.x, y: c.y - R + 1)); tri.addLine(to: CGPoint(x: c.x - 7, y: c.y - R - 11)); tri.addLine(to: CGPoint(x: c.x + 7, y: c.y - R - 11)); tri.closeSubpath()
                ctx.fill(tri, with: .color(.white.opacity(0.9)))
                // the Qibla: marker on the rim + needle from the hub to the ring at the true bearing
                let q = bearing - heading
                let hub = R * 0.22
                if aligned { ctx.stroke(Path(ellipseIn: CGRect(x: c.x - hub * 1.25, y: c.y - hub * 1.25, width: hub * 2.5, height: hub * 2.5)), with: .color(red.opacity(0.45)), lineWidth: 3) }
                var shaft = Path(); shaft.move(to: pt(q, hub + 3, c)); shaft.addLine(to: pt(q, R * 0.70, c))
                ctx.stroke(shaft, with: .color(red.opacity(aligned ? 0.5 : 0.25)), style: StrokeStyle(lineWidth: aligned ? 12 : 8, lineCap: .round))
                ctx.stroke(shaft, with: .color(red), style: StrokeStyle(lineWidth: 4, lineCap: .round))
                let tip = pt(q, R * 0.86, c), bl = pt(q - 7.5, R * 0.68, c), br = pt(q + 7.5, R * 0.68, c)
                var head = Path(); head.move(to: tip); head.addLine(to: bl); head.addLine(to: br); head.closeSubpath()
                ctx.fill(head, with: .color(red))
                let mk = pt(q, R * 1.0, c)
                ctx.fill(Path(ellipseIn: CGRect(x: mk.x - 6, y: mk.y - 6, width: 12, height: 12)), with: .color(red))
                ctx.stroke(Path(ellipseIn: CGRect(x: mk.x - 6, y: mk.y - 6, width: 12, height: 12)), with: .color(.white.opacity(0.9)), lineWidth: 1.5)
                // hub
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - hub, y: c.y - hub, width: 2 * hub, height: 2 * hub)), with: .color(Color.black.opacity(0.6)))
                ctx.stroke(Path(ellipseIn: CGRect(x: c.x - hub, y: c.y - hub, width: 2 * hub, height: 2 * hub)), with: .color(.white.opacity(0.25)), lineWidth: 1)
                ctx.withCGContext { cg in CardShare.sunMark(cg, c, R * 0.3 * 0.8) }
            }
            .frame(width: S, height: S)
            // cardinal letters exactly at 0/90/180/270 of the rose, degree numbers at the other 30° marks (upright, positioned by trig)
            ForEach(0..<12, id: \.self) { k in
                let a = Double(k) * 30
                let p = pt(a - heading, R * 0.66, CGPoint(x: S / 2, y: S / 2))
                Group {
                    if k % 3 == 0 {
                        Text(verbatim: [L("ش"), L("ق"), L("ج"), L("غ")][k / 3]).font(.system(size: 17, weight: .bold))
                            .foregroundColor(k == 0 ? red : .white.opacity(0.92))
                    } else {
                        Text(verbatim: Int(a).ar).font(.system(size: 10, weight: .medium)).foregroundColor(.white.opacity(0.5))
                    }
                }
                .fixedSize()
                .position(x: p.x, y: p.y)
            }
        }
        .frame(width: S, height: S)
        .environment(\.layoutDirection, .leftToRight)
    }
}
