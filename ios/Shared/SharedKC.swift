
import Foundation
import Security

/// v3.10 b21: a 4th channel from the app to its widget that needs no App Group: a Keychain item in a shared access group.
/// Signing apps sign the app and the widget with the same profile, whose entitlements usually carry
/// keychain-access-groups = [TEAMID.*]; both sides find TEAMID at run time and use "TEAMID.com.alsalmi.tafaul.shared".
/// If the profile grants no keychain group, every call quietly does nothing (the other channels still apply).
enum SharedKC {
    static let service = "com.alsalmi.tafaul.widget"
    static let account = "shared"
    private static let lock = NSLock()

    /// "TEAMID" read from the default access group of a probe item (cached).
    private static var _prefix: String??
    static var prefix: String? {
        lock.lock(); defer { lock.unlock() }
        if let p = _prefix { return p }
        let base: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service + ".probe",
                                   kSecAttrAccount as String: "probe"]
        var q = base
        q[kSecReturnAttributes as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: CFTypeRef?
        var st = SecItemCopyMatching(q as CFDictionary, &out)
        if st == errSecItemNotFound {
            var add = base
            add[kSecValueData as String] = Data("1".utf8)
            add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            add[kSecReturnAttributes as String] = true
            st = SecItemAdd(add as CFDictionary, &out)
        }
        var p: String? = nil
        if st == errSecSuccess, let a = out as? [String: Any], let g = a[kSecAttrAccessGroup as String] as? String,
           let dot = g.firstIndex(of: "."), dot != g.startIndex {
            let t = String(g[..<dot])
            if t.count >= 4, t.count <= 20, t.allSatisfy({ $0.isLetter || $0.isNumber }) { p = t }
        }
        _prefix = .some(p)
        return p
    }
    static var group: String? { prefix.map { $0 + ".com.alsalmi.tafaul.shared" } }

    private static func query(_ g: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
         kSecAttrAccount as String: account, kSecAttrAccessGroup as String: g]
    }

    /// App side: store the shared settings (plist dictionary). Returns true when the shared group accepted it.
    @discardableResult
    static func write(_ d: [String: Any]) -> Bool {
        guard let g = group, let data = try? PropertyListSerialization.data(fromPropertyList: d, format: .binary, options: 0) else { return false }
        let q = query(g)
        let upd: [String: Any] = [kSecValueData as String: data]
        var st = SecItemUpdate(q as CFDictionary, upd as CFDictionary)
        if st == errSecItemNotFound {
            var add = q
            add[kSecValueData as String] = data
            add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            st = SecItemAdd(add as CFDictionary, nil)
        }
        lastWriteOK = st == errSecSuccess
        cache = nil
        return lastWriteOK
    }
    static private(set) var lastWriteOK = false

    static func read() -> [String: Any]? {
        guard let g = group else { return nil }
        var q = query(g)
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return (try? PropertyListSerialization.propertyList(from: data, format: nil)) as? [String: Any]
    }
    private static var cache: (at: Date, d: [String: Any]?)?
    /// Widget side (the app reads its own defaults).
    static func cached() -> [String: Any]? {
        guard Bundle.main.bundleURL.pathExtension == "appex" else { return nil }
        lock.lock(); let c = cache; lock.unlock()
        if let c, Date().timeIntervalSince(c.at) < 5 { return c.d }
        let d = read()
        lock.lock(); cache = (Date(), d); lock.unlock()
        return d
    }
}
