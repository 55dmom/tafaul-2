
import Foundation
import Security

// v5.0 b49: the tasbeeh counter shared by the app and its interactive widget, as one Keychain item in the same shared access group as
// SharedKC (no App Group on these builds). Each side writes {count,total,rounds,target,sel,at}; the newer write wins.
// No shared group on this phone → the widget does not count by itself; its tap opens the app and counts there (tafaul://tsb/inc).
enum TsbShared {
    static let account = "tsb62"
    static var canShare: Bool { SharedKC.group != nil }
    private static func query(_ g: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: SharedKC.service,
         kSecAttrAccount as String: account, kSecAttrAccessGroup as String: g]
    }
    static func read() -> [String: Any]? {
        guard let g = SharedKC.group else { return nil }
        var q = query(g)
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return (try? PropertyListSerialization.propertyList(from: data, format: nil)) as? [String: Any]
    }
    @discardableResult static func write(_ d: [String: Any]) -> Bool {
        guard let g = SharedKC.group, let data = try? PropertyListSerialization.data(fromPropertyList: d, format: .binary, options: 0) else { return false }
        let q = query(g)
        var st = SecItemUpdate(q as CFDictionary, [kSecValueData as String: data] as CFDictionary)
        if st == errSecItemNotFound {
            var add = q; add[kSecValueData as String] = data; add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            st = SecItemAdd(add as CFDictionary, nil)
        }
        return st == errSecSuccess
    }
    struct State { var count: Int; var total: Int; var rounds: Int; var target: Int; var sel: Int; var at: Double }
    static func state() -> State? {
        guard let d = read() else { return nil }
        return State(count: d["count"] as? Int ?? 0, total: d["total"] as? Int ?? 0, rounds: d["rounds"] as? Int ?? 0,
                     target: d["target"] as? Int ?? 33, sel: d["sel"] as? Int ?? 0, at: d["at"] as? Double ?? 0)
    }
    static func save(_ s: State) {
        write(["count": s.count, "total": s.total, "rounds": s.rounds, "target": s.target, "sel": s.sel, "at": s.at])
    }
    /// Widget tap: +1; a finished round starts the next one at once (the widget has no 0.6 s animation).
    static func increment() -> State? {
        guard var s = state() ?? (canShare ? State(count: 0, total: 0, rounds: 0, target: 33, sel: 0, at: 0) : nil) else { return nil }
        s.count += 1; s.total += 1
        if s.count >= s.target { s.count = 0; s.rounds += 1 }
        s.at = Date().timeIntervalSince1970
        save(s)
        return s
    }
}
