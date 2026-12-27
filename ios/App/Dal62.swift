
import SwiftUI
import UIKit

// v5.0 b49 «الدال على الخير»: a personal share link made by the server (6-character code). The link page counts how many times it was
// opened (once per browser) and the app counts first launches that arrive carrying the code (the «عندي التطبيق» button, the link copied
// on the download tap, or the code typed in). Shown as «X فتحوا رابطك / Y حمّلوا وفتحوا التطبيق», labelled as approximate. Nothing personal
// is stored: the server keeps the code, two counters, and one-way hashes of install ids.
final class DalStore: ObservableObject {
    static let shared = DalStore()
    static let linkBase = Backend.base + "/r/"
    private let d = UserDefaults.standard
    @Published var busy = false
    @Published var failed = false
    @Published var ver = 0
    var on: Bool { Remote.shared.flag("dal_enabled", true) }
    var code: String? { d.string(forKey: "dal.code") }
    var opens: Int { d.integer(forKey: "dal.opens") }
    var installs: Int { d.integer(forKey: "dal.installs") }
    var claimed: String? { d.string(forKey: "dal.claimed") }
    /// b84 (Marco): the shown/shared link is the Telegram channel; his invite
    /// code stays visible and rides in the share text to be typed in Dal.
    static let shareLink = "https://t.me/tafaulapp"
    var link: String? { code.map { _ in Self.shareLink } }
    static func parse(_ s: String?) -> String? {
        guard let s else { return nil }
        let alpha = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
        if let r = s.range(of: #"(?:tafaul-ref:|/r/)([23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6})\b"#, options: .regularExpression) {
            let m = String(s[r]); return String(m.suffix(6))
        }
        let t = s.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return t.count == 6 && t.allSatisfy({ alpha.contains($0) }) ? t : nil
    }
    private func post(_ path: String, _ body: [String: Any], _ done: @escaping ([String: Any]?) -> Void) {
        guard let u = URL(string: Backend.base + path) else { done(nil); return }
        var r = URLRequest(url: u, timeoutInterval: 12)
        r.httpMethod = "POST"; r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.httpBody = try? JSONSerialization.data(withJSONObject: body)
        URLSession.shared.dataTask(with: r) { data, _, _ in
            let o = data.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
            DispatchQueue.main.async { done(o) }
        }.resume()
    }
    /// Get (or make) this install's code with the latest counts.
    func refresh() {
        guard on, !busy else { return }
        busy = true; failed = false
        post("/v1/ref/new", ["device_id": InstallID.value]) { o in
            self.busy = false
            guard let o, o["ok"] as? Bool == true else { self.failed = true; return }
            if let c = o["code"] as? String { self.d.set(c, forKey: "dal.code") }
            self.d.set(o["opens"] as? Int ?? 0, forKey: "dal.opens"); self.d.set(o["installs"] as? Int ?? 0, forKey: "dal.installs")
            self.ver += 1
        }
    }
    /// Count this install for a friend's code (once per install; never one's own code).
    func claim(_ c: String, via: String, _ done: @escaping (Bool) -> Void = { _ in }) {
        guard on, claimed == nil, c != code else { done(false); return }
        post("/v1/ref/install", ["code": c, "device_id": InstallID.value, "via": via]) { o in
            let ok = o?["ok"] as? Bool == true
            if ok { self.d.set(c, forKey: "dal.claimed"); self.ver += 1 }
            done(ok)
        }
    }
    /// First launch only: the link page copies its own address on the download tap. iOS shows nothing unless the clipboard holds a web
    /// address (detectPatterns does not read it); reading it then shows the system paste prompt once.
    func firstLaunch() {
        guard on, !d.bool(forKey: "dal.checked") else { return }
        d.set(true, forKey: "dal.checked")
        let pb = UIPasteboard.general
        guard pb.hasURLs || pb.hasStrings else { return }
        // -[UIPasteboard detectPatternsForPatterns:completionHandler:] called through the runtime: the Swift overlay's form does not link here
        let web = UIPasteboard.DetectionPattern.probableWebURL.rawValue
        let sel = NSSelectorFromString("detectPatternsForPatterns:completionHandler:")
        guard pb.responds(to: sel) else { return }
        let h: @convention(block) (NSSet?, NSError?) -> Void = { set, _ in
            guard let set, set.contains(web) else { return }
            DispatchQueue.main.async {
                guard let t = pb.string, t.contains("/r/"), t.contains("tafaul"), let c = DalStore.parse(t) else { return }
                self.claim(c, via: "clipboard")
            }
        }
        _ = pb.perform(sel, with: NSSet(object: web), with: unsafeBitCast(h, to: AnyObject.self))
    }
    var shareText: String {
        L("حمّل تطبيق «تفاؤل»: أذكار، مصحف بصوت العفاسي، مسبحة، ومواقيت الصلاة — مجاني وبدون إعلانات")
            + "\n" + Self.shareLink
            + (code.map { "\n" + L("كود الدعوة: {0}", $0) + "\n" + L("اكتب كود الدعوة في «الدال على الخير» ليُحسب لمن دعاك") } ?? "")
    }
}

struct DalView: View {
    var code: String? = nil      // arriving through tafaul://dal/CODE
    @ObservedObject var dal = DalStore.shared
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var typed = VBox("")
    @StateObject private var msg = VBox<String?>(nil)
    @StateObject private var copied = VBox(false)
    @StateObject private var share = VBox(false)
    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        ScrollView {
            VStack(spacing: 16) {
                Image(systemName: "point.3.connected.trianglepath.dotted").font(.system(size: 48)).foregroundStyle(accent).padding(.top, 10)
                Text(verbatim: L("انشر التطبيق بكود الدعوة، وتابع كم واحد وصله الخير من عندك")).multilineTextAlignment(.center).font(.subheadline)
                if let link = dal.link {
                    Text(verbatim: link).font(.footnote.monospaced()).padding(10).frame(maxWidth: .infinity)
                        .background(accent.opacity(0.08), in: RoundedRectangle(cornerRadius: 12)).textSelection(.enabled)
                        .environment(\.layoutDirection, .leftToRight)
                    if let c = dal.code {
                        Text(verbatim: L("كود دعوتك: {0}", c)).font(.headline.monospaced()).padding(10).frame(maxWidth: .infinity)
                            .background(accent.opacity(0.14), in: RoundedRectangle(cornerRadius: 12)).textSelection(.enabled)
                    }
                    HStack(spacing: 10) {
                        Button { share.v = true } label: { Label(L("شارك رابطك"), systemImage: "square.and.arrow.up").frame(maxWidth: .infinity) }.buttonStyle(.borderedProminent).tint(accent)
                        Button { UIPasteboard.general.string = dal.shareText; copied.v = true } label: { Image(systemName: copied.v ? "checkmark" : "doc.on.doc") }.buttonStyle(.bordered)
                    }
                    if copied.v { Text(verbatim: L("تم النسخ ✅")).font(.footnote) }
                    HStack(spacing: 12) {
                        stat(dal.opens, L("فتحوا رابطك"), "link", accent)
                        stat(dal.installs, L("حمّلوا وفتحوا التطبيق"), "arrow.down.app", .green)
                    }
                    Text(verbatim: L("الأرقام تقريبية وصادقة: «فتحوا رابطك» عدد سابق من صفحة رابطك القديمة ولن يزيد مع رابط Telegram. «حمّلوا وفتحوا التطبيق» يُحسب حين يكتب من وصله التطبيق كود دعوتك في «الدال على الخير». لا نحفظ أي بيانات شخصية."))
                        .font(.caption).foregroundStyle(.secondary)
                    Button { dal.refresh() } label: { Text(verbatim: dal.busy ? L("جارٍ التحديث…") : L("تحديث الأرقام")) }.disabled(dal.busy)
                } else if dal.failed {
                    Text(verbatim: L("تعذّر الاتصال الآن، حاول بعد شوي")).foregroundStyle(.secondary)
                    Button(L("تحديث الأرقام")) { dal.refresh() }
                } else {
                    ProgressView(); Text(verbatim: L("جارٍ تجهيز رابطك…")).font(.footnote).foregroundStyle(.secondary)
                }
                Divider().padding(.vertical, 6)
                if let c = dal.claimed {
                    Text(verbatim: L("وصلك التطبيق من رابط صديق ({0}) — جزاه الله خيرًا", c)).font(.footnote).multilineTextAlignment(.center)
                } else {
                    Text(verbatim: L("وصلك التطبيق من رابط صديق؟ اكتب رمزه (٦ أحرف) ليُحسب له")).font(.footnote).multilineTextAlignment(.center)
                    HStack {
                        TextField("K7QM2X", text: $typed.v).textInputAutocapitalization(.characters).autocorrectionDisabled().textFieldStyle(.roundedBorder)
                            .environment(\.layoutDirection, .leftToRight)
                        Button(L("تأكيد")) {
                            guard let c = DalStore.parse(typed.v) else { msg.v = L("الرمز غير صحيح"); return }
                            dal.claim(c, via: "typed") { ok in msg.v = ok ? L("شكرًا! حُسب لصاحب الرابط ✅") : L("ما قدرنا نحسبه، تأكد من الرمز") }
                        }.buttonStyle(.bordered)
                    }
                    if let m = msg.v { Text(verbatim: m).font(.footnote).foregroundStyle(.secondary) }
                }
            }
            .padding(20)
            .id(dal.ver)
        }
        .navigationTitle(L("الدال على الخير"))
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            dal.refresh()
            if let c = DalStore.parse(code), c != dal.code { dal.claim(c, via: "link") }
        }
        .sheet(isPresented: $share.v) { ActivityView(items: [dal.shareText]) }
    }
    private func stat(_ n: Int, _ t: String, _ icon: String, _ c: Color) -> some View {
        VStack(spacing: 4) {
            Image(systemName: icon).foregroundStyle(c)
            Text(verbatim: n.ar).font(.system(size: 30, weight: .heavy, design: .rounded))
            Text(verbatim: t).font(.caption.weight(.semibold)).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 14)
        .background(c.opacity(0.1), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}
