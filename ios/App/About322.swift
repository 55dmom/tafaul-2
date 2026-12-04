
import SwiftUI
import UIKit

// MARK: - v3.10 b22: «حول التطبيق», «شارك التطبيق», «قناة تفاؤل للتحديثات», Instagram
//
// Every value can be set from the server without an app update; the constants below are the fallbacks.
// Where a value is read, first hit wins:
//   1. /v1/config → "app_info": {"<key>": "<string>"}
//   2. /v1/config → "flags": {"<key>": "<string>"}            (a string-valued flag)
//   3. /v1/config → "flags": {"telegram_channel_<user>": true} → https://t.me/<user>
//                            {"instagram_<user>": true}        → https://www.instagram.com/<user>/  ("_dot_" in the key = ".")
//   4. an installed content pack → "config": {"<key>": "<string>"}
// Keys: owner_name, owner_name_<lang>, contact_email, contact_telegram, telegram_channel_url, instagram_url, share_text, share_url.

enum AppInfo {
    /// The rights holder shown in «حول التطبيق». (Replace here, or set owner_name on the server.)
    static let OWNER_NAME = "السالمي"
    static let OWNER_NAME_LATIN = "Al-Salmi"
    /// The copyright year, used by «حول التطبيق» and the opening screen (v3.10 b23). Change it here only.
    static let COPYRIGHT_YEAR = 2026
    static let fallbackEmail = "Allethyeme@gmail.com"
    static let fallbackTelegram = "https://t.me/a16da"
    static let fallbackShareURL = "https://tafaul.sites.tab.bot/"

    static func value(_ k: String) -> String? {
        if let o = AppLinks.override(k) { return o }       // v5.4: links the owner typed in «روابط التطبيق»
        let r = Remote.shared
        for v in [r.config.info[k], r.ui.config[k]] {
            if let s = v?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty { return s }
        }
        return nil
    }
    private static func https(_ s: String?, hosts: [String]? = nil) -> URL? {
        guard let s, let u = URL(string: s), u.scheme?.lowercased() == "https", let h = u.host?.lowercased() else { return nil }
        if let hosts, !hosts.contains(where: { h == $0 || h.hasSuffix("." + $0) }) { return nil }
        return u
    }

    static var ownerName: String {
        let n = value("owner_name_" + Lang.current.rawValue) ?? value("owner_name") ?? (Lang.isArabic || Lang.current == .ur ? OWNER_NAME : OWNER_NAME_LATIN)
        return String(n.prefix(60))
    }
    static var copyright: String { L("© {1} {0} — جميع الحقوق محفوظة", ownerName, String(COPYRIGHT_YEAR)) }
    /// The short line under the دعاء on the opening screen (b23): «© 2026 جميع الحقوق محفوظة».
    static var splashCopyright: String { L("© {0} جميع الحقوق محفوظة", String(COPYRIGHT_YEAR)) }
    static var email: String {
        if let e = value("contact_email"), e.contains("@"), !e.contains(" "), e.count <= 100 { return e }
        return fallbackEmail
    }
    /// v4.6: the developer's personal official Instagram, always shown in «تواصل مع المطور».
    static let developerInstagram = URL(string: "https://www.instagram.com/55d_mom/")!
    static let developerInstagramHandle = "@55d_mom"
    static var telegram: URL { https(value("contact_telegram"), hosts: ["t.me", "telegram.me"]) ?? URL(string: fallbackTelegram)! }
    static var telegramHandle: String {
        let p = telegram.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return p.isEmpty ? telegram.absoluteString : "@" + p
    }
    /// nil = no channel yet → the row is hidden
    static var channelURL: URL? { https(value("telegram_channel_url"), hosts: ["t.me", "telegram.me"]) }
    /// nil = not set → the row is hidden. Opened as an https link: iOS opens the Instagram app when it is installed, else Safari.
    static var instagramURL: URL? { https(value("instagram_url"), hosts: ["instagram.com", "instagr.am"]) }
    static var instagramHandle: String {
        guard let u = instagramURL else { return "" }
        let p = u.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return p.isEmpty ? "Instagram" : "@" + p
    }
    /// v4.5: nil = not set → the YouTube rows are hidden. youtube.com / youtu.be over https only (set youtube_url, or flag youtube_<handle>).
    static var youtubeURL: URL? { https(value("youtube_url"), hosts: ["youtube.com", "youtu.be"]) }
    static var youtubeHandle: String {
        guard let u = youtubeURL else { return "" }
        let p = u.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if p.hasPrefix("@") { return String(p.split(separator: "/").first ?? Substring(p)) }
        return "YouTube"
    }
    static let youtubeRed = Color(red: 0.90, green: 0.11, blue: 0.10)
    static var shareText: String { value("share_text_" + Lang.current.rawValue) ?? value("share_text") ?? L("جرّب تطبيق تفاؤل 🌿 أذكار، مصحف، صلاة وعادات — للآيفون") }
    static var shareURL: URL { https(value("share_url")) ?? URL(string: fallbackShareURL)! }
    static var version: String {
        let v = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        let b = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? ""
        return b.isEmpty ? v : "\(v) (\(b))"
    }
    static var icon: UIImage? { UIImage(named: "AppIcon60x60") }
    static var mailURL: URL? {
        let subject = L("تطبيق تفاؤل").addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        return URL(string: "mailto:\(email)?subject=\(subject)")
    }
}

/// The system share sheet with the app's text, link and icon (no religious text).
struct AppShareLink<Label: View>: View {
    let label: Label
    init(@ViewBuilder label: () -> Label) { self.label = label() }
    var body: some View {
        let title = Lang.appName
        if let ic = AppInfo.icon {
            ShareLink(item: AppInfo.shareURL, subject: Text(verbatim: title), message: Text(verbatim: AppInfo.shareText),
                      preview: SharePreview(title, image: Image(uiImage: ic))) { label }
        } else {
            ShareLink(item: AppInfo.shareURL, subject: Text(verbatim: title), message: Text(verbatim: AppInfo.shareText)) { label }
        }
    }
}

/// An Instagram-style glyph (there is no Instagram SF Symbol): rounded square + lens + dot.
struct InstagramGlyph: View {
    var size: CGFloat = 22
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.3, style: .continuous).stroke(lineWidth: size * 0.11)
            Circle().stroke(lineWidth: size * 0.11).frame(width: size * 0.46, height: size * 0.46)
            Circle().frame(width: size * 0.13, height: size * 0.13).offset(x: size * 0.25, y: -size * 0.25)
        }
        .frame(width: size, height: size)
    }
}

struct AboutView: View {
    @ObservedObject private var remote = Remote.shared
    @Environment(\.openURL) private var openURL

    var body: some View {
        List {
            Section {
                VStack(spacing: 10) {
                    Group {
                        if let ic = AppInfo.icon { Image(uiImage: ic).resizable() }
                        else { Image(systemName: "sun.max.fill").font(.largeTitle).frame(maxWidth: .infinity, maxHeight: .infinity).background(.orange.gradient) }
                    }
                    .frame(width: 92, height: 92)
                    .clipShape(RoundedRectangle(cornerRadius: 21, style: .continuous))
                    .shadow(color: .black.opacity(0.25), radius: 10, y: 5)
                    Text(verbatim: Lang.appName).font(.system(size: 28, weight: .heavy))
                    Text(verbatim: L("الإصدار") + " " + AppInfo.version)
                        .font(.subheadline).foregroundStyle(.secondary)
                        .environment(\.layoutDirection, Lang.direction)
                    Text(verbatim: AppInfo.copyright)
                        .font(.footnote.weight(.semibold)).multilineTextAlignment(.center)
                        .padding(.top, 4)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
                .listRowBackground(Color.clear)
            }

            Section {
                AppShareLink {
                    Label { Text(L("شارك التطبيق")) } icon: { Image(systemName: "square.and.arrow.up") }
                }
            }

            if AppInfo.channelURL != nil || AppInfo.instagramURL != nil || AppInfo.youtubeURL != nil {
            Section {          // v4.6 b31: «قنوات خاصة بالتطبيق» — ONLY the app channels (Telegram channel, Instagram, YouTube), each flag-gated; no personal rows
                if let ch = AppInfo.channelURL {
                    link("megaphone.fill", Color(red: 0.16, green: 0.62, blue: 0.90), L("قناة تفاؤل للتحديثات"), nil) { openURL(ch) }
                }
                if let ig = AppInfo.instagramURL {
                    instagramRow(AppInfo.instagramHandle) { openURL(ig) }
                }
                if let yt = AppInfo.youtubeURL {        // v4.5: hidden until the server sets youtube_url / youtube_<handle>
                    link("play.rectangle.fill", AppInfo.youtubeRed, L("يوتيوب"), AppInfo.youtubeHandle) { openURL(yt) }
                }
            } header: { Text(L("قنوات خاصة بالتطبيق")) }
            }

            Section {          // v5.4: editable app links (Telegram channel, download link) — no code change needed
                NavigationLink { AppLinksView() } label: { Label(L("روابط التطبيق (تيليجرام والتحميل)"), systemImage: "link") }
            }

            Section {
                source(L("نص المصحف: مشروع تنزيل (tanzil.net) بالرسم العثماني، دون أي تغيير"))
                source(L("ترجمات معاني القرآن: QuranEnc.com"))
                source(L("الأذكار والأدعية: نصوص مراجعة مع مصدر كل نص"))
                source(L("صورة القمر: ناسا (NASA)"))
                if let pu = PrivacyText.url {   // v5.0.2 b51
                    Link(destination: pu) { Label(L(PrivacyText.label), systemImage: "hand.raised.fill") }
                }
                NavigationLink { LicensesView() } label: { Text(L("المصادر والتراخيص")) }
            } header: { Text(L("المصادر")) }
        }
        .navigationTitle(L("حول التطبيق"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                AppShareLink { Image(systemName: "square.and.arrow.up") }
                    .accessibilityLabel(Text(L("شارك التطبيق")))
            }
        }
    }

    private func source(_ t: String) -> some View {
        Text(verbatim: t).font(.footnote)
    }

    private func link(_ icon: String, _ color: Color, _ title: String, _ sub: String?, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                SafeSymbol56(name: icon, size: 15)     // v4.9.6 star rule
                    .frame(width: 30, height: 30)
                    .tileStyle56(color, radius: 8)
                Text(verbatim: title).foregroundStyle(.primary)
                Spacer()
                if let sub { Text(verbatim: sub).font(.footnote).foregroundStyle(.secondary).lineLimit(1).environment(\.layoutDirection, .leftToRight) }
            }
        }
    }

    private func instagramRow(_ sub: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                InstagramGlyph(size: 17).foregroundStyle(.white)
                    .frame(width: 30, height: 30)
                    .background(LinearGradient(colors: InstagramGlyph.colors, startPoint: .bottomLeading, endPoint: .topTrailing),
                                in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                Text(L("إنستغرام")).foregroundStyle(.primary)
                Spacer()
                Text(verbatim: sub).font(.footnote).foregroundStyle(.secondary).lineLimit(1).environment(\.layoutDirection, .leftToRight)
            }
        }
    }
}

extension InstagramGlyph {
    static let colors: [Color] = [Color(red: 0.99, green: 0.69, blue: 0.27), Color(red: 0.93, green: 0.20, blue: 0.40), Color(red: 0.51, green: 0.23, blue: 0.80)]
}
