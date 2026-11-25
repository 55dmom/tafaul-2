
import SwiftUI
import UIKit
import Security

// MARK: - v5.1 b52 (OFFICIAL): no accounts, no user data on any server (السالمي, Nov 2 2026).
// «صفحات», «ذكرني», comments, Google sign-in and settings/notes sync are gone from the app. Everything stays on the phone.
// «تواصل معنا» opens the «تفاؤل» Telegram channel; nothing is stored. «الإقلاع» takes the bar slot «صفحات» had.

enum LocalOnly51 {
    static let telegram = URL(string: "https://t.me/tafaulapp")!
    static func openTelegram() { UIApplication.shared.open(telegram, options: [:], completionHandler: nil) }

    /// Run once per launch (cheap). Users of ≤ 5.0.2 who signed in keep every setting and note: they already live in
    /// UserDefaults / Application Support on this phone. Only the old sign-in leftovers go: the session token in the
    /// Keychain, the e-mail shown in Settings, the sync markers, and the «صفحات» / «ذكرني» / chat caches.
    static func migrate() {
        let d = UserDefaults.standard
        guard !d.bool(forKey: "local51.migrated") else { return }
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: "com.alsalmi.tafaul.account"]
        SecItemDelete(q as CFDictionary)
        for k in ["acct.email", "acct.lastSig", "acct.lastSync", "notes.dirty",
                  "beta48.pages.name", "beta48.pages.bio", "beta48.pages.new", "beta48.pages.hidden", "beta48.pages.reported", "beta48.pages.seen",
                  "beta48.chat.has", "beta48.chat.unread"] {
            d.removeObject(forKey: k)
        }
        for k in d.dictionaryRepresentation().keys where k.hasPrefix("beta48.") || k.hasPrefix("stories54.") || k.hasPrefix("st54.") {
            d.removeObject(forKey: k)
        }
        let fm = FileManager.default
        if let caches = fm.urls(for: .cachesDirectory, in: .userDomainMask).first {
            for name in ["pages48", "pages", "chat48", "stories54"] { try? fm.removeItem(at: caches.appendingPathComponent(name)) }
        }
        if let sup = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first {
            for name in ["pages48", "chat48", "stories54"] { try? fm.removeItem(at: sup.appendingPathComponent(name)) }
        }
        d.set(true, forKey: "local51.migrated")
    }
}

/// «تواصل معنا» (Home tile / bar tab): the Telegram channel. No message is written or stored by the app.
struct ContactView: View {
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                Image(systemName: "paperplane.circle.fill").font(.system(size: 64)).foregroundStyle(Color(red: 0.16, green: 0.63, blue: 0.87))
                    .padding(.top, 40)
                Text(L("تواصل معنا")).font(.title2.weight(.bold))
                Text(L("راسلنا على قناة تفاؤل في تيليجرام: اقتراح، سؤال، أو استفسار."))
                    .font(.callout).multilineTextAlignment(.center).foregroundStyle(.secondary).padding(.horizontal, 24)
                Button { LocalOnly51.openTelegram() } label: {
                    Label { Text(L("افتح قناة تفاؤل في تيليجرام")).font(.headline) } icon: { Image(systemName: "paperplane.fill") }
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .foregroundStyle(.white)
                        .background(Color(red: 0.16, green: 0.63, blue: 0.87), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
                .padding(.horizontal, 24)
                Text(verbatim: "t.me/tafaulapp").font(.footnote).foregroundStyle(.secondary).environment(\.layoutDirection, .leftToRight)
            }
            .frame(maxWidth: .infinity)
        }
        .navigationTitle(Nav481.contactTitle)
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// v5.4 «ShareInApp54.hub»: the share hub (preview + WhatsApp/Instagram/… + المزيد). The in-app «ذكرني» / «صفحات» targets are gone.
enum ShareInApp54 {
    @MainActor static func hub(_ items: [Any], allowPost: Bool = true) {
        guard let vc = SocialShare.topVC() else { SocialShare.systemSheet(items); return }
        var host: UIViewController? = nil
        let h = UIHostingController(rootView: ShareHubSheet(items: items, allowPost: allowPost, onClose: { host?.dismiss(animated: true) })); host = h
        vc.present(h, animated: true)
    }
}
