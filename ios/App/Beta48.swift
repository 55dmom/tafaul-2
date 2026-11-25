
import SwiftUI
import UIKit

// MARK: - v4.8 «نشاط التطبيق» card (only while the dashboard switch is ON) and usage-time reporting (POST /v1/session).

enum Beta48 {
    static let iso: ISO8601DateFormatter = { let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]; return f }()
    static func date(_ s: Any?) -> Date? { guard let s = s as? String else { return nil }; return iso.date(from: s) ?? ISO8601DateFormatter().date(from: s) }
    static func when(_ d: Date?) -> String {
        guard let d else { return "" }
        let f = DateFormatter(); f.locale = Lang.locale
        f.doesRelativeDateFormatting = true
        f.dateStyle = .medium; f.timeStyle = .short
        return f.string(from: d)
    }
    static let blue = Color(red: 0.11, green: 0.61, blue: 0.94)
}

/// The blue verified mark: a plain blue circle with a white check (no star / rosette outline).
struct VerifiedBadge: View {
    var size: CGFloat = 16
    var body: some View {
        ZStack {
            Circle().fill(Beta48.blue)
            CheckMark().stroke(Color.white, style: StrokeStyle(lineWidth: size * 0.13, lineCap: .round, lineJoin: .round))
                .frame(width: size * 0.5, height: size * 0.38)
        }
        .frame(width: size, height: size)
        .accessibilityLabel(Text(verbatim: L("حساب موثّق")))
    }
}
struct CheckMark: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: r.minX, y: r.minY + r.height * 0.55))
        p.addLine(to: CGPoint(x: r.minX + r.width * 0.37, y: r.maxY))
        p.addLine(to: CGPoint(x: r.maxX, y: r.minY))
        return p
    }
}

struct OfficialAvatar: View {
    var size: CGFloat = 40
    var body: some View {
        Group {
            if let icon = UIImage(named: "AppIcon60x60") { Image(uiImage: icon).resizable().scaledToFill() }
            else { Circle().fill(Beta48.blue.gradient) }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().strokeBorder(Color.primary.opacity(0.08), lineWidth: 0.5))
    }
}

enum Net49 {
    static func request(_ path: String, query: [URLQueryItem] = [], body: [String: Any]? = nil, auth: Bool = false) -> URLRequest? {
        var c = URLComponents(string: Backend.base + path)
        if !query.isEmpty { c?.queryItems = query }
        guard let url = c?.url else { return nil }
        var r = URLRequest(url: url)
        r.timeoutInterval = 40
        r.cachePolicy = .reloadIgnoringLocalCacheData
        if let body {
            r.httpMethod = "POST"
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
            r.httpBody = try? JSONSerialization.data(withJSONObject: body)
        }
        return r
    }
    static func send(_ r: URLRequest?, _ done: @escaping (Int, [String: Any]) -> Void) {
        guard let r else { done(0, [:]); return }
        Backend.session.dataTask(with: r) { data, resp, _ in
            let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
            let obj = data.flatMap { (try? JSONSerialization.jsonObject(with: $0)) as? [String: Any] } ?? [:]
            DispatchQueue.main.async { done(code, obj) }
        }.resume()
    }
    static func message(_ code: Int, _ obj: [String: Any]) -> String {
        let e = (obj["error"] as? String) ?? ""
        let srv = (obj["message"] as? String) ?? ""
        // Arabic: the server's own wording first (it may carry the exact wait time). Other languages: our translated text.
        if Lang.isArabic, !srv.isEmpty { return srv }
        let m: [String: String] = [
            "name_reserved": "هذا الاسم محجوز، اختر اسم ثاني",
            "name_too_short": "اكتب اسم من حرفين أو أكثر",
            "blocked": "تم إيقاف النشر لهذا الحساب",
            "too_many_posts": "تقدر تنشر منشور واحد كل ٢٤ ساعة",
            "too_many_comments": "علّقت كثير، جرّب بعد شوي",
            "too_many_uploads": "رفعت صور كثير اليوم، جرّب بكرة",
            "image_too_big": "الصورة كبيرة",
            "bad_image": "صورة غير صالحة", "bad_image_type": "صورة غير صالحة", "bad_photo": "اختر صورة الملف من جديد",
            "profile_required": "أنشئ ملفك (اسم وصورة) أول",
            "unauthorized": "انتهت الجلسة، سجّل دخولك من جديد",
            "empty": "اكتب شي أول",
            "not_found": "المنشور غير موجود (يمكن انحذف)",
            "rate_limited": "طلبات كثيرة، جرّب بعد شوي",
            "terms_required": "لازم توافق على شروط النشر أول",
            "pending_exists": "عندك طلب قيد المراجعة",
            "translate_failed": "تعذّرت الترجمة، حاول مرة ثانية",
        ]
        if let s = m[e] { return L(s) }
        if !srv.isEmpty { return L(srv) }
        return code == 0 ? L("تعذّر الاتصال، تأكد من الإنترنت") : L("صار خطأ، حاول مرة ثانية")
    }
    /// Resize (longest side ≤ maxSide) and JPEG-compress until ≤ maxBytes.
    /// v5.5: sizes in PIXELS (size × scale). ≤ v5.4 used img.size (points): a share card rendered at scale 3
    /// (360×450 pt = 1080×1350 px) was redrawn at scale 1 → uploaded as 360×450 px and looked blurry in the feed.
    static func jpeg(_ img: UIImage, maxSide: CGFloat, maxBytes: Int, quality: CGFloat = 0.85) -> (Data, Int, Int)? {
        let s = CGSize(width: img.size.width * max(1, img.scale), height: img.size.height * max(1, img.scale))
        guard s.width > 0, s.height > 0 else { return nil }
        let k = min(1, maxSide / max(s.width, s.height))
        let size = CGSize(width: max(1, (s.width * k).rounded()), height: max(1, (s.height * k).rounded()))
        let f = UIGraphicsImageRendererFormat(); f.scale = 1; f.opaque = true
        let out = UIGraphicsImageRenderer(size: size, format: f).image { _ in
            UIColor.white.setFill(); UIRectFill(CGRect(origin: .zero, size: size))
            img.draw(in: CGRect(origin: .zero, size: size))
        }
        var q: CGFloat = quality
        while q > 0.2 {
            if let d = out.jpegData(compressionQuality: q), d.count <= maxBytes { return (d, Int(size.width), Int(size.height)) }
            q -= 0.12
        }
        return out.jpegData(compressionQuality: 0.2).map { ($0, Int(size.width), Int(size.height)) }
    }
}

// MARK: «نشاط التطبيق» card (config "public_activity", present only while the dashboard switch is ON)

struct PublicActivity: Equatable {
    let activeToday: Int
    let hoursToday: Double
    let activeWeek: Int
    let hoursWeek: Double
    init?(_ any: Any?) {
        guard let j = any as? [String: Any] else { return nil }
        activeToday = (j["active_today"] as? NSNumber)?.intValue ?? 0
        hoursToday = (j["hours_today"] as? NSNumber)?.doubleValue ?? 0
        activeWeek = (j["active_week"] as? NSNumber)?.intValue ?? 0
        hoursWeek = (j["hours_week"] as? NSNumber)?.doubleValue ?? 0
    }
}

struct ActivityCard: View {
    let a: PublicActivity
    @Environment(\.colorScheme) private var scheme
    private func num(_ d: Double) -> String {
        let f = NumberFormatter(); f.locale = Lang.locale; f.maximumFractionDigits = d < 10 ? 1 : 0
        return f.string(from: NSNumber(value: d)) ?? "\(d)"
    }
    var body: some View {
        let fg = Palette.fg(dark: scheme == .dark)
        VStack(alignment: .leading, spacing: 8) {
            Label { Text(verbatim: L("نشاط التطبيق")).font(.system(size: 13, weight: .bold)) } icon: { Image(systemName: "chart.line.uptrend.xyaxis") }
            HStack(spacing: 0) {
                cell(CounterPill.number(a.activeToday), L("فتحوا التطبيق اليوم"))
                cell(num(a.hoursToday), L("ساعة استخدام اليوم"))
                cell(num(a.hoursWeek), L("ساعة هذا الأسبوع"))
            }
        }
        .foregroundStyle(fg)
        .padding(12)
        .glassCard(18, interactive: false)
    }
    private func cell(_ v: String, _ t: String) -> some View {
        VStack(spacing: 2) {
            Text(verbatim: v).font(.system(size: 20, weight: .heavy)).monospacedDigit()
            Text(verbatim: t).font(.system(size: 11, weight: .semibold)).opacity(0.75).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: usage time (foreground → background), sent to POST /v1/session

enum SessionClock {
    private static var start: Date? = nil
    static func began() { if start == nil { start = Date() } }
    static func ended() {
        guard let s = start else { return }
        start = nil
        if SafeMode.active { return }
        let secs = Int(Date().timeIntervalSince(s).rounded())
        guard secs >= 3, secs <= 4 * 3600, let url = URL(string: Backend.base + "/v1/session") else { return }
        var r = URLRequest(url: url)
        r.httpMethod = "POST"
        r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.httpBody = try? JSONSerialization.data(withJSONObject: ["install_id": InstallID.value, "seconds": secs, "platform": "ios", "app_version": Backend.appVersion])
        var task: UIBackgroundTaskIdentifier = .invalid
        task = UIApplication.shared.beginBackgroundTask(withName: "session48") { UIApplication.shared.endBackgroundTask(task); task = .invalid }
        Backend.session.dataTask(with: r) { _, _, _ in
            DispatchQueue.main.async { if task != .invalid { UIApplication.shared.endBackgroundTask(task); task = .invalid } }
        }.resume()
    }
}
