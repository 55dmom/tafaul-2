
import Foundation
import Security
import CryptoKit
import SwiftUI
import UIKit

// MARK: - v3.7 backend connection (tafaul_backend_contract.md)
// Offline first: every call runs in the background with a 10 s timeout, nothing blocks the UI, no error is ever shown
// for it, and the last good config is cached on disk. With no cache the app behaves exactly like v3.6.

enum Backend {
    static let base = "https://tafaul-api.sites.tab.bot"
    static let siteURL: URL = URL(string: "https://tafaul.sites.tab.bot/") ?? URL(fileURLWithPath: "/")
    static var appVersion: String { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "3.7" }
    static let session: URLSession = {
        let c = URLSessionConfiguration.ephemeral
        c.timeoutIntervalForRequest = 10
        c.timeoutIntervalForResource = 20
        c.waitsForConnectivity = false
        c.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: c)
    }()
    static let packSession: URLSession = {
        let c = URLSessionConfiguration.ephemeral
        c.timeoutIntervalForRequest = 20
        c.timeoutIntervalForResource = 60
        c.requestCachePolicy = .reloadIgnoringLocalCacheData
        return URLSession(configuration: c)
    }()

    /// Application Support/remote (created on demand).
    static func dir(_ sub: String) -> URL {
        let base = (try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true))
            ?? FileManager.default.temporaryDirectory
        let u = base.appendingPathComponent(sub, isDirectory: true)
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }

    /// Numeric comparison per dot component ("3.10" > "3.9").
    static func cmp(_ a: String, _ b: String) -> Int {
        let pa = a.split(separator: ".").map { Int($0) ?? 0 }, pb = b.split(separator: ".").map { Int($0) ?? 0 }
        for i in 0..<max(pa.count, pb.count) {
            let x = i < pa.count ? pa[i] : 0, y = i < pb.count ? pb[i] : 0
            if x != y { return x < y ? -1 : 1 }
        }
        return 0
    }

    static func date(_ v: Any?) -> Date? {
        guard let s = v as? String, !s.isEmpty else { return nil }
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = f.date(from: s) { return d }
        f.formatOptions = [.withInternetDateTime]
        return f.date(from: s)
    }

    static func sha256(_ d: Data) -> String { SHA256.hash(data: d).map { String(format: "%02x", $0) }.joined() }
}

// MARK: - 3.7.1 safe mode
// A flag is set when a launch starts and cleared after 5 s of running. If it is still set at the next launch, the previous
// launch died early: this launch skips the server config, cached config, content packs, theme/text overrides and the home
// customization, and shows the built-in content only. The next normal launch tries everything again.
enum SafeMode {
    private static let key = "safe.launching"
    static let active: Bool = {
        let d = UserDefaults.standard
        let crashed = d.bool(forKey: key)
        d.set(true, forKey: key)
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { UserDefaults.standard.set(false, forKey: key) }
        return crashed
    }()
}

// MARK: - Install ID: random, generated on the device, kept in the Keychain (UserDefaults copy as a fallback)

enum InstallID {
    private static let service = "com.alsalmi.tafaul.install"
    private static let account = "install_id"
    private static let defaultsKey = "remote.installID"

    static let value: String = {
        if let k = keychainRead(), UUID(uuidString: k) != nil {
            UserDefaults.standard.set(k, forKey: defaultsKey)
            return k
        }
        if let u = UserDefaults.standard.string(forKey: defaultsKey), UUID(uuidString: u) != nil {
            keychainWrite(u)
            return u
        }
        let n = UUID().uuidString.lowercased()
        keychainWrite(n)
        UserDefaults.standard.set(n, forKey: defaultsKey)
        return n
    }()

    private static func query() -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account]
    }
    private static func keychainRead() -> String? {
        var q = query()
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: AnyObject?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let d = out as? Data else { return nil }
        return String(data: d, encoding: .utf8)
    }
    private static func keychainWrite(_ v: String) {
        SecItemDelete(query() as CFDictionary)
        var q = query()
        q[kSecValueData as String] = Data(v.utf8)
        q[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        _ = SecItemAdd(q as CFDictionary, nil)     // a re-signer without keychain access: the UserDefaults copy keeps the id
    }
}

// MARK: - Config (lenient: a missing or ill-typed field means "nothing to show")

struct RemoteMessage: Identifiable, Equatable {
    let id: Int
    let type: String          // info | alert | update (unknown → info)
    let title: String
    let body: String
    let startsAt: Date?
    let endsAt: Date?
    var isAlert: Bool { type == "alert" }
    var isUpdate: Bool { type == "update" }
    var live: Bool {
        let now = Date()
        if let s = startsAt, s > now { return false }
        if let e = endsAt, e <= now { return false }
        return true
    }
}

struct LatestVersion: Equatable {
    let version: String
    let minVersion: String?
    let note: String
    let downloadURL: URL
    let available: Bool
    let required: Bool
}

struct PackInfo: Identifiable, Equatable {
    let id: String
    let version: Int
    let url: URL
    let sha256: String
    let title: String
    let size: Int
}

struct RemoteConfig {
    var showCounter = false
    var userCount: Int? = nil
    var messages: [RemoteMessage] = []
    var latest: LatestVersion? = nil
    var flags: [String: Bool] = [:]
    var packs: [PackInfo] = []
    /// v3.9: dashboard mode per theme id: "forced" | "optional" (missing = hidden). From config.themes, or string flags theme_<id>.
    var themes: [String: String] = [:]
    /// v3.10 b22: string settings for «حول التطبيق» / share / channel links (see AppInfo). From the top-level "app_info" object,
    /// from string-valued flags, or from flag keys that carry the value in their name (telegram_channel_<user>, instagram_<user>).
    var info: [String: String] = [:]
    /// v4.2: the dashboard's Home tile order (config.home_order; empty = never set → the app's default order). Cached with the config.
    var homeOrder: [String] = []
    /// v4.5: iqama minutes per prayer from the dashboard (config "iqama": {"fajr": 25, …} and/or flat "iqama_fajr": 25); empty = app defaults.
    var iqama: [String: Int] = [:]
    /// v4.8 beta: «نشاط التطبيق» numbers; the key is present only while the dashboard switch is ON.
    var publicActivity: PublicActivity? = nil
    /// 4.8.1 b38: bottom bar / hide «صفحات» / «تواصل معنا» title from the dashboard (nil = the 4.8 defaults).
    var nav: NavConfig481? = nil
    /// v5.2 b53: Home tiles the dashboard marks «جديد» (config.new_tiles; empty = none). See NewBadge53.swift.
    var newTiles: [NewTileInfo] = []
    var newTilesDays = 14

    init() {}

    init?(data: Data) {
        guard let j = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], (j["ok"] as? Bool) == true else { return nil }
        showCounter = (j["show_counter"] as? Bool) ?? false
        publicActivity = PublicActivity(j["public_activity"])
        nav = NavConfig481(j["nav"])
        newTiles = NewTileInfo.parse(j["new_tiles"])          // v5.2 b53
        if let n = j["new_tiles_days"] as? Int { newTilesDays = min(120, max(1, n)) }
        if showCounter, let n = j["user_count"] as? Int, n >= 0 { userCount = n }
        for m in (j["messages"] as? [[String: Any]]) ?? [] {
            guard let id = m["id"] as? Int else { continue }
            let body = (m["body"] as? String) ?? ""
            let title = (m["title"] as? String) ?? ""
            if body.isEmpty && title.isEmpty { continue }
            var type = (m["type"] as? String) ?? "info"
            if !["info", "alert", "update"].contains(type) { type = "info" }
            messages.append(RemoteMessage(id: id, type: type, title: title, body: body,
                                          startsAt: Backend.date(m["starts_at"]), endsAt: Backend.date(m["ends_at"])))
        }
        if let lv = j["latest_version"] as? [String: Any], let v = lv["version"] as? String, !v.isEmpty {
            let app = Backend.appVersion
            let minV = (lv["min_version"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            let url = (lv["download_url"] as? String).flatMap(URL.init(string:)).flatMap { $0.scheme == "https" ? $0 : nil }
                ?? Backend.siteURL
            // computed locally from this build's own version (the server's answer used v= of the request)
            let avail = Backend.cmp(app, v) < 0
            let req = minV.map { Backend.cmp(app, $0) < 0 } ?? false
            latest = LatestVersion(version: v, minVersion: minV, note: (lv["update_note"] as? String) ?? "",
                                   downloadURL: url, available: avail, required: req && avail)
        }
        var keyed: [String: String] = [:]
        if let f = j["flags"] as? [String: Any] {
            for (k, v) in f {
                if let b = v as? Bool {
                    flags[k] = b
                    // v3.10 b22: the dashboard's flags are on/off only, so a link can ride in the key itself
                    if b, k.hasPrefix("telegram_channel_"), k.count > 17 { keyed["telegram_channel_url"] = "https://t.me/" + k.dropFirst(17) }
                    if b, k.hasPrefix("youtube_"), k.count > 8, k != "youtube_url" {     // v4.5: youtube_<handle> → https://www.youtube.com/@<handle>
                        keyed["youtube_url"] = "https://www.youtube.com/@" + k.dropFirst(8).replacingOccurrences(of: "_dot_", with: ".")
                    }
                    if b, k.hasPrefix("instagram_"), k.count > 10 {
                        keyed["instagram_url"] = "https://www.instagram.com/" + k.dropFirst(10).replacingOccurrences(of: "_dot_", with: ".") + "/"
                    }
                }
                else if let s = v as? String, k.hasPrefix("theme_"), ["forced", "optional", "hidden"].contains(s) { themes[String(k.dropFirst(6))] = s }
                else if let s = v as? String { info[k] = s }
            }
        }
        if let a = j["app_info"] as? [String: Any] {
            for (k, v) in a { if let s = v as? String { info[k] = s } }
        }
        for (k, v) in keyed where (info[k] ?? "").trimmingCharacters(in: .whitespaces).isEmpty { info[k] = v }
        if let t = j["themes"] as? [String: Any] {
            for (k, v) in t { if let s = v as? String, ["forced", "optional", "hidden"].contains(s) { themes[k] = s } }
        }
        do {   // v4.5
            var iq = IqamaOffsets.parse(j["iqama"])
            var flat: [String: Any] = [:]
            for (k, v) in j where k.hasPrefix("iqama_") { flat[k] = v }
            for (k, v) in IqamaOffsets.parse(flat) where iq[k] == nil { iq[k] = v }
            iqama = iq
        }
        if let ho = j["home_order"] as? [Any] {
            var seen = Set<String>()
            for x in ho.prefix(200) {
                guard let id = x as? String, id.range(of: "^[a-z0-9][a-z0-9_:.-]{0,69}$", options: .regularExpression) != nil, !seen.contains(id) else { continue }
                seen.insert(id); homeOrder.append(id)
            }
        }
        for p in (j["content_packs"] as? [[String: Any]]) ?? [] {
            guard let id = p["id"] as? String, id.range(of: "^[a-z0-9][a-z0-9_-]{0,63}$", options: .regularExpression) != nil,
                  let ver = p["version"] as? Int, let us = p["url"] as? String, let url = URL(string: us), url.scheme == "https",
                  let sha = (p["sha256"] as? String)?.lowercased(), sha.count == 64 else { continue }
            packs.append(PackInfo(id: id, version: ver, url: url, sha256: sha, title: (p["title"] as? String) ?? id, size: (p["size"] as? Int) ?? 0))
        }
    }
}

// MARK: - Remote store

enum RemoteSheet: Identifiable, Equatable {
    case update(LatestVersion)
    case alert(RemoteMessage)
    case packs([PackInfo])
    var id: String {
        switch self {
        case .update(let l): return "u" + l.version
        case .alert(let m): return "a\(m.id)"
        case .packs(let p): return "p" + p.map { "\($0.id)\($0.version)" }.joined()
        }
    }
}

struct InstalledPack: Codable, Identifiable, Equatable {
    let id: String
    let version: Int
    let sha256: String
    let title: String
    let size: Int
    let installedAt: Date
}

final class Remote: ObservableObject {
    static let shared = Remote()
    private let d = UserDefaults.standard

    /// Last good config (cached on disk), or an empty one.
    @Published private(set) var config = RemoteConfig() {
        didSet {   // v4.5: the dashboard's iqama minutes → shared with the widget
            if IqamaOffsets.save(config.iqama) { WidgetReload.all() }
            // b89: dashboard Ramadan/suhur switches apply as soon as a fresh config lands
            if oldValue.flags["suhur_enabled"] != config.flags["suhur_enabled"] { Notifications.reschedule() }
            if oldValue.flags["ramadan_mode_enabled"] != config.flags["ramadan_mode_enabled"] { HomeLayout.shared.ramadanCheck(self) }
        }
    }
    /// The home banner for this session (an info/update message), nil when closed.
    @Published var banner: RemoteMessage?
    @Published var sheet: RemoteSheet?
    @Published private(set) var installed: [InstalledPack] = []
    @Published private(set) var ui = ServerUI()
    @Published var packBusy = false
    @Published var packNote: String?
    @Published var autoPacks: Bool { didSet { d.set(autoPacks, forKey: "remote.autoPacks") } }

    /// Whether the root view may present sheets now (after the splash and onboarding).
    var ready = false
    private var sessionShown = false          // one message per launch / foreground session
    private var updateShownSession = false
    private var packsAskedSession = false
    private var lastConfigFetch: Date?
    private var backgroundAt: Date?
    /// Nothing is shown before this session's first config attempt has finished (fresh data, or the cache when offline).
    private var fetchSettled = false

    private let cacheURL = Backend.dir("remote").appendingPathComponent("config.json")
    private let packsDir = Backend.dir("remote/packs")
    private var indexURL: URL { packsDir.appendingPathComponent("index.json") }

    init() {
        autoPacks = UserDefaults.standard.bool(forKey: "remote.autoPacks")
        if SafeMode.active { return }        // 3.7.1: the last launch crashed → built-in content only for this launch
        if let data = try? Data(contentsOf: cacheURL), let c = RemoteConfig(data: data) { config = c }
        if let data = try? Data(contentsOf: indexURL), let list = try? JSONDecoder().decode([InstalledPack].self, from: data) { installed = list }
        rebuildUI()
    }

    // MARK: flags

    /// A built-in feature flag: `flags[key]` from the last known config, else the built-in default.
    func flag(_ key: String, _ def: Bool = true) -> Bool { config.flags[key] ?? def }

    var counterValue: Int? {
        guard config.showCounter, flag("show_counter_card"), let n = config.userCount, n > 0 else { return nil }
        return n
    }

    // MARK: lifecycle

    func appBecameActive() {
        if SafeMode.active { return }        // 3.7.1: no network/config work in safe mode
        if let b = backgroundAt, Date().timeIntervalSince(b) > 30 * 60 {
            sessionShown = false; updateShownSession = false; packsAskedSession = false; fetchSettled = false
        }
        backgroundAt = nil
        ping()
        fetchConfig()
    }
    func appWentBackground() { backgroundAt = Date() }

    // MARK: ping (fire and forget, at most once per 10 minutes unless the version or language changed)

    func ping() {
        if SafeMode.active { return }
        let lang = Lang.current.rawValue, ver = Backend.appVersion
        let last = d.double(forKey: "remote.pingAt")
        let sig = ver + "|" + lang
        if Date().timeIntervalSince1970 - last < 600, d.string(forKey: "remote.pingSig") == sig { return }
        guard let url = URL(string: Backend.base + "/v1/ping") else { return }
        var r = URLRequest(url: url)
        r.httpMethod = "POST"
        r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let body: [String: Any] = ["install_id": InstallID.value, "app_version": ver, "lang": lang, "platform": "ios"]
        r.httpBody = try? JSONSerialization.data(withJSONObject: body)
        d.set(Date().timeIntervalSince1970, forKey: "remote.pingAt")      // one attempt per window, success or not
        d.set(sig, forKey: "remote.pingSig")
        Backend.session.dataTask(with: r) { _, _, _ in }.resume()
    }

    // MARK: config

    func fetchConfig(force: Bool = false) {
        if SafeMode.active { return }
        if !force, let l = lastConfigFetch, Date().timeIntervalSince(l) < 60 { evaluate(); return }
        lastConfigFetch = Date()
        guard var c = URLComponents(string: Backend.base + "/v1/config") else { return }
        c.queryItems = [URLQueryItem(name: "v", value: Backend.appVersion), URLQueryItem(name: "lang", value: Lang.current.rawValue)]
        guard let url = c.url else { return }
        Backend.session.dataTask(with: url) { [weak self] data, resp, _ in
            guard let self else { return }
            guard let data, (resp as? HTTPURLResponse)?.statusCode == 200, let cfg = RemoteConfig(data: data) else {
                DispatchQueue.main.async { self.fetchSettled = true; self.evaluate() }   // offline / server down: the cache stands, silently
                return
            }
            try? data.write(to: self.cacheURL, options: .atomic)
            DispatchQueue.main.async {
                self.config = cfg
                self.fetchSettled = true
                self.removeUnpublished(cfg)          // v3.9: unpublished in the dashboard = uninstalled here
                self.rebuildUI()
                self.evaluate()
            }
        }.resume()
    }

    /// The language changed: messages and pack titles come back in the new language.
    func languageChanged() {
        banner = nil
        d.removeObject(forKey: "remote.pingAt")
        ping()
        fetchConfig(force: true)
        rebuildUI()
    }

    // MARK: what to show (one sheet at a time: update → alert → packs; one message per session)

    private var seen: Set<Int> {
        get { Set(((d.array(forKey: "remote.seenIDs") ?? []) as [Any]).compactMap { ($0 as? NSNumber)?.intValue ?? ($0 as? Int) }) }
        set { d.set(Array(Array(newValue).sorted().suffix(500)), forKey: "remote.seenIDs") }   // 3.7.1: a plain [Int] (an ArraySlice crashed UserDefaults)
    }

    func evaluate() {
        if SafeMode.active { return }
        if fetchSettled { installNewPacks() }      // v3.9: content installs by itself, no «تحميل» prompt
        // the banner disappears when the server no longer lists it
        if let b = banner, !config.messages.contains(where: { $0.id == b.id }) || !b.live { banner = nil }
        guard ready, fetchSettled, sheet == nil else { return }
        if !updateShownSession, let lv = config.latest, lv.available, shouldOfferUpdate(lv) {
            updateShownSession = true
            sheet = .update(lv)
            return
        }
        if !sessionShown {
            let s = seen
            if let m = config.messages.filter({ $0.live && !s.contains($0.id) }).sorted(by: { $0.id > $1.id }).first {
                sessionShown = true
                seen = s.union([m.id])               // marked seen when displayed; never shown again
                if m.isAlert { sheet = .alert(m); return }
                withAnimation(.spring(duration: 0.45)) { banner = m }
            }
        }
    }

    /// Called when a sheet closes: the next item (if any) after a short pause.
    func sheetClosed() {
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { self.evaluate() }
    }

    func closeBanner() { withAnimation(.easeInOut(duration: 0.25)) { banner = nil } }

    // MARK: update offer

    private static var today: String {
        let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
    }
    private func shouldOfferUpdate(_ lv: LatestVersion) -> Bool {
        if lv.required { return d.string(forKey: "remote.updLaterDay") != Remote.today + "|" + lv.version }
        return d.string(forKey: "remote.updDismissed") != lv.version
    }
    /// «لاحقاً» (optional update): remembered per version.
    func updateLater(_ lv: LatestVersion) {
        if lv.required { d.set(Remote.today + "|" + lv.version, forKey: "remote.updLaterDay") }
        else { d.set(lv.version, forKey: "remote.updDismissed") }
    }
    /// Settings row: an update is announced and newer than this build.
    var pendingUpdate: LatestVersion? { config.latest.flatMap { $0.available ? $0 : nil } }

    // MARK: packs (consent → download → SHA-256 check → Application Support/remote/packs)

    private func laterKey(_ p: PackInfo) -> String { "remote.packLater.\(p.id).\(p.version)" }

    func packsToOffer() -> [PackInfo] {
        let removed = Set(d.stringArray(forKey: "remote.userRemoved") ?? [])
        return config.packs.filter { p in
            if let i = installed.first(where: { $0.id == p.id }), i.version >= p.version, i.sha256 == p.sha256 || i.version > p.version { return false }
            return !removed.contains(p.id + "@" + p.sha256)
        }
    }

    /// v3.9: every listed pack that isn't installed (or has a newer version) downloads silently; the SHA-256 and
    /// min-version checks stay. A failed download is tried again in the next session.
    private var attempted = Set<String>()
    private func installNewPacks() {
        let todo = packsToOffer().filter { !attempted.contains($0.id + "@" + $0.sha256) }
        guard !todo.isEmpty, !packBusy else { return }
        for p in todo { attempted.insert(p.id + "@" + p.sha256) }
        download(todo, quiet: true)
    }

    /// v3.9: a pack the dashboard no longer lists (unpublished or deleted) is removed, and its theme/content with it.
    /// Only on a fresh config from the server (never on the offline cache).
    private func removeUnpublished(_ cfg: RemoteConfig) {
        let listed = Set(cfg.packs.map(\.id))
        let gone = installed.filter { !listed.contains($0.id) }
        guard !gone.isEmpty else { return }
        for p in gone { try? FileManager.default.removeItem(at: packsDir.appendingPathComponent(p.id + ".json")) }
        installed.removeAll { !listed.contains($0.id) }
        saveIndex()
    }

    /// «لاحقاً» on the consent sheet: ask again after 7 days or on a new version.
    func packsLater(_ list: [PackInfo]) {
        for p in list { d.set(Date().timeIntervalSince1970, forKey: laterKey(p)) }
    }

    func download(_ list: [PackInfo], quiet: Bool = false, done: ((Bool) -> Void)? = nil) {
        guard !list.isEmpty else { done?(true); return }
        packBusy = true; if !quiet { packNote = nil }
        let group = DispatchGroup()
        var ok: [(PackInfo, Data)] = []
        var failed = 0
        let lock = NSLock()
        for p in list {
            group.enter()
            Backend.packSession.dataTask(with: p.url) { data, resp, _ in
                defer { group.leave() }
                lock.lock(); defer { lock.unlock() }
                guard let data, (resp as? HTTPURLResponse)?.statusCode == 200, data.count <= 1_000_000,
                      Backend.sha256(data) == p.sha256,                         // exact bytes received vs the config's sha256
                      ServerPack(data: data, packID: p.id) != nil else { failed += 1; return }
                ok.append((p, data))
            }.resume()
        }
        group.notify(queue: .main) {
            for (p, data) in ok { self.save(p, data) }
            self.packBusy = false
            if failed > 0 { self.packNote = L("تعذّر تحميل بعض المحتوى — سنحاول لاحقًا") }
            else if !ok.isEmpty && !quiet { self.packNote = L("تم تحميل المحتوى الجديد ✓") }
            self.rebuildUI()
            done?(failed == 0)
        }
    }

    private func save(_ p: PackInfo, _ data: Data) {
        let file = packsDir.appendingPathComponent(p.id + ".json")
        guard (try? data.write(to: file, options: .atomic)) != nil else { return }
        installed.removeAll { $0.id == p.id }
        installed.append(InstalledPack(id: p.id, version: p.version, sha256: p.sha256, title: p.title, size: data.count, installedAt: Date()))
        installed.sort { $0.id < $1.id }
        saveIndex()
    }

    func delete(_ id: String) {
        try? FileManager.default.removeItem(at: packsDir.appendingPathComponent(id + ".json"))
        installed.removeAll { $0.id == id }
        saveIndex()
        // v3.9: this exact version stays removed on this phone; a newer version installs again
        if let p = config.packs.first(where: { $0.id == id }) {
            var list = d.stringArray(forKey: "remote.userRemoved") ?? []
            list.append(p.id + "@" + p.sha256)
            d.set(Array(list.suffix(200)), forKey: "remote.userRemoved")
        }
        rebuildUI()
    }

    private func saveIndex() {
        if let data = try? JSONEncoder().encode(installed) { try? data.write(to: indexURL, options: .atomic) }
    }

    /// v3.9: the name shown in «المحتوى المحمّل» (the pack's own "title", else the dashboard title unless it is a
    /// generic word like «مخصص», else what the pack contains: its theme, first section or first card).
    @Published private(set) var packTitles: [String: String] = [:]
    static func isGeneric(_ t: String, id: String) -> Bool {
        let x = t.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return x.isEmpty || x == id.lowercased() || ["مخصص", "مخصّص", "custom", "ثيم", "theme", "محتوى", "pack", "content", "جديد", "new"].contains(x)
    }
    static func describe(_ p: ServerPack) -> String? {
        if let t = p.theme {
            let name = OccasionTheme.get(t.id).flatMap { LText($0.name)?.text } ?? t.palette?.title ?? L("ثيم إضافي")
            return L("ثيم «{0}»", name)
        }
        if let s = p.sections.first { return s.title.text }
        if let c = p.cards.first { return c.title.text }
        if let f = p.fonts.first { return L("خط «{0}»", f.name.text) }
        if let t = p.tiles.first { return t.title.text }
        return nil
    }

    /// Merge every installed pack (id order) into the server-driven UI, then apply themes, cards, fonts, text overrides
    /// and the native-category merge (adhkar / duas / poems).
    func rebuildUI() {
        if SafeMode.active { return }
        // v3.10 b18: the dashboard's default for «تأثير الزجاج الشفاف» (plist Bool; the user's own switch "glass.mode" wins)
        let gd = flag("glass_default", false)
        if UserDefaults.standard.object(forKey: "glass.default") as? Bool != gd { UserDefaults.standard.set(gd, forKey: "glass.default") }
        // v3.10 b20: «أيقونة التطبيق تتبع الثيم» (plist Bool; the user's own switch "appicon.follow" wins)
        let af = flag("app_icon_follows_theme", true)
        if UserDefaults.standard.object(forKey: "appicon.follow.default") as? Bool != af { UserDefaults.standard.set(af, forKey: "appicon.follow.default") }
        // v3.10 b21: dashboard switches for the adhkar streak and share-as-image (default on; plist Bools)
        for (f, k) in [("adhkar_streak", "flag.adhkar_streak"), ("share_image", "flag.share_image")] {
            let v = flag(f, true)
            if UserDefaults.standard.object(forKey: k) as? Bool != v { UserDefaults.standard.set(v, forKey: k) }
        }
        var packs: [ServerPack] = []
        var titles: [LText?] = []
        var names: [String: String] = [:]
        for i in installed {
            let f = packsDir.appendingPathComponent(i.id + ".json")
            guard let data = try? Data(contentsOf: f), Backend.sha256(data) == i.sha256, let p = ServerPack(data: data, packID: i.id) else { continue }
            let cfgTitle = config.packs.first { $0.id == i.id }?.title ?? i.title
            let shown = p.title?.text ?? (Remote.isGeneric(cfgTitle, id: i.id) ? (Remote.describe(p) ?? cfgTitle) : cfgTitle)
            names[i.id] = shown
            if let m = p.minApp, Backend.cmp(Backend.appVersion, m) < 0 { continue }   // needs a newer build
            packs.append(p)
            titles.append(p.title ?? (Remote.isGeneric(cfgTitle, id: i.id) ? nil : LText(cfgTitle)))
        }
        packTitles = names
        var u = ServerUI.merge(packs, titles: titles)
        // themes: built-in occasion themes by dashboard mode + pack themes + the legacy ramadan_theme flag
        let ts = ThemeResolver.resolve(modes: config.themes, legacyRamadan: flag("ramadan_theme", false), packThemes: u.packThemes)
        if let f = ts.forced, f.builtin, let o = OccasionTheme.get(f.id), let card = o.card,
           !u.cards.contains(where: { $0.id == card.id || $0.id == o.id }) {
            u.cards.insert(card, at: 0)                // the forced occasion's greeting card, on top
        }
        u.theme = nil
        ui = u
        Lang.overrides = u.textOverrides
        ThemeStore.shared.apply(ts)
        FontRegistry.update(u.fonts, remote: self)
        let sections = Array(u.sections.values).sorted { $0.id < $1.id }
        DispatchQueue.main.async { NativeMerge.apply(sections) }    // async: never touch other stores while one is initialising
    }

    /// v3.9: called by FontRegistry when a font file finished downloading.
    func fontsChanged() { objectWillChange.send() }
}
