import SwiftUI
import UIKit

// MARK: - v3.10 b20: «أيقونة التطبيق» — one alternate home-screen icon per occasion theme (CFBundleAlternateIcons)
// The icon follows the active occasion theme when «تتغير مع الثيم» is on (String "appicon.follow" = on/off; absent → the
// dashboard's Bool "appicon.follow.default", flag app_icon_follows_theme, default true). iOS shows its own small alert on a change.
enum AppIconManager {
    static let ids = ["ramadan", "eid-fitr", "eid-adha", "dhul-hijjah", "arafah", "hijri-new-year", "ashura", "white-days",
                      "yemen-unity", "yemen-sep26", "saudi-national"]
    static let aliases = ["saudi": "saudi-national", "national-day": "saudi-national", "yemen": "yemen-unity", "eid": "eid-fitr",
                          "flag.ramadan_theme": "ramadan"]

    static func iconId(forTheme id: String?) -> String? {
        guard let id else { return nil }
        let k = aliases[id] ?? id
        return ids.contains(k) ? k : nil
    }
    static func follows(mode: String, def: Bool) -> Bool { mode == "on" ? true : (mode == "off" ? false : def) }
    static var follow: Bool {
        let d = UserDefaults.standard
        return follows(mode: d.string(forKey: "appicon.follow") ?? "", def: (d.object(forKey: "appicon.follow.default") as? Bool) ?? true)
    }
    /// Notified after every icon change (the picker re-reads UIApplication.alternateIconName).
    static let changed = Notification.Name("tafaul.appicon.changed")
    private static var pending: String?? = nil
    /// Automatic change (theme follow): only when the icon differs. Verifies after the system answers and retries once.
    static func set(_ id: String?, done: ((String?) -> Void)? = nil) {
        guard UIApplication.shared.supportsAlternateIcons else { done?(nil); return }
        guard UIApplication.shared.alternateIconName != id else { done?(UIApplication.shared.alternateIconName); return }
        if let p = pending, p == id { return }           // the same change is already on its way
        pending = .some(id)
        UIApplication.shared.setAlternateIconName(id) { err in
            DispatchQueue.main.async {
                pending = nil
                if err != nil || UIApplication.shared.alternateIconName != id {
                    // iOS refuses a change while the app is still settling: try once more a little later
                    DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
                        if UIApplication.shared.applicationState == .active, UIApplication.shared.alternateIconName != id {
                            UIApplication.shared.setAlternateIconName(id) { _ in
                                DispatchQueue.main.async { NotificationCenter.default.post(name: changed, object: nil); done?(UIApplication.shared.alternateIconName) }
                            }
                        } else { NotificationCenter.default.post(name: changed, object: nil); done?(UIApplication.shared.alternateIconName) }
                    }
                } else {
                    NotificationCenter.default.post(name: changed, object: nil)
                    done?(UIApplication.shared.alternateIconName)
                }
            }
        }
    }
    /// v3.10 b21: a tap in the picker ALWAYS applies the icon, even the one already highlighted (the system's record can
    /// disagree with the Home Screen, e.g. after a theme was hidden): when the record already says this icon, step through
    /// another icon and back so the Home Screen is redrawn.
    static func apply(_ id: String?, done: ((String?) -> Void)? = nil) {
        guard UIApplication.shared.supportsAlternateIcons else { done?(nil); return }
        if UIApplication.shared.alternateIconName == id {
            let other = id == nil ? ids[0] : nil
            UIApplication.shared.setAlternateIconName(other) { _ in
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) {
                    UIApplication.shared.setAlternateIconName(id) { _ in
                        DispatchQueue.main.async { NotificationCenter.default.post(name: changed, object: nil); done?(UIApplication.shared.alternateIconName) }
                    }
                }
            }
        } else {
            UIApplication.shared.setAlternateIconName(id) { _ in
                DispatchQueue.main.async { NotificationCenter.default.post(name: changed, object: nil); done?(UIApplication.shared.alternateIconName) }
            }
        }
    }
    /// Called when the app becomes active and when the active theme changes. Follow on + no occasion theme → the original
    /// icon (setAlternateIconName(nil)). A theme forced from the dashboard never touches the user's «تتغير مع الثيم» switch.
    static func sync(themeId: String?) {
        let d = UserDefaults.standard
        if !d.bool(forKey: "appicon.migr21") {      // b20 left «تتغير مع الثيم» off after a tap on the already-highlighted icon
            d.set(true, forKey: "appicon.migr21")
            if d.string(forKey: "appicon.follow") == "off" && UIApplication.shared.alternateIconName == nil { d.removeObject(forKey: "appicon.follow") }
        }
        guard follow, UIApplication.shared.applicationState == .active else { return }
        set(iconId(forTheme: themeId))
    }
    static func preview(_ id: String) -> UIImage? {
        UIImage(named: id == "default" ? "AppIcon60x60" : "AppIcon-\(id)60x60")
    }
}

struct AppIconPickerSection: View {
    @EnvironmentObject var theme: ThemeStore
    @AppStorage("appicon.follow") private var mode = ""
    @AppStorage("appicon.follow.default") private var def = true
    @StateObject private var cur = Box<String>(UIApplication.shared.alternateIconName ?? "default")

    var body: some View {
        Section {
            Toggle(isOn: Binding(get: { AppIconManager.follows(mode: mode, def: def) }, set: { v in
                mode = v ? "on" : "off"
                if v {
                    AppIconManager.apply(AppIconManager.iconId(forTheme: theme.active?.id)) { cur.v = $0 ?? "default" }
                }
            })) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(L("تتغير مع الثيم")).font(.subheadline.weight(.bold))
                    Text(L("أيقونة التطبيق تأخذ شكل ثيم المناسبة تلقائيًا.")).font(.footnote).foregroundStyle(.secondary)
                }
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 12) {
                ForEach(["default"] + AppIconManager.ids, id: \.self) { id in
                    Button {
                        let target: String? = id == "default" ? nil : id
                        // a manual pick stops following the theme — unless it is exactly the icon the theme gives now
                        if target != AppIconManager.iconId(forTheme: theme.active?.id) { mode = "off" }
                        cur.v = id
                        AppIconManager.apply(target) { cur.v = $0 ?? "default" }
                    } label: {
                        Group {
                            if let ui = AppIconManager.preview(id) {
                                Image(uiImage: ui).resizable().interpolation(.high)
                            } else {
                                RoundedRectangle(cornerRadius: 13).fill(Color.gray.opacity(0.3))
                            }
                        }
                        .frame(width: 58, height: 58)
                        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 15, style: .continuous)
                            .stroke(cur.v == id ? Color.accentColor : Color.clear, lineWidth: 3).padding(-3))
                        .accessibilityLabel(id == "default" ? L("الأيقونة الأصلية") : id)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.vertical, 6)
        } header: {
            Text(L("أيقونة التطبيق"))
        } footer: {
            Text(L("يعرض الآيفون تنبيهًا صغيرًا عند تغيير الأيقونة."))
        }
        .onAppear { cur.v = UIApplication.shared.alternateIconName ?? "default" }
        .onReceive(NotificationCenter.default.publisher(for: AppIconManager.changed)) { _ in cur.v = UIApplication.shared.alternateIconName ?? "default" }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
            cur.v = UIApplication.shared.alternateIconName ?? "default"
        }
    }
}
