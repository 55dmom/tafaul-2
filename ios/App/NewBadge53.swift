import SwiftUI

// v5.2 b53 «جديد» badges (السالمي 2026-11-03: «اي ميزه او إضافه تنطاق للتطبيق تريد عليها علامها عشان يشوفونها ويدخلون»).
// The dashboard lists the Home tiles that are new in /v1/config "new_tiles": [{"id":"zad","since":"2026-11-03","until":"2026-11-17T21:00:00Z"}].
// "new_tiles_days": N (default 14). A tile shows a small «جديد» pill while it is listed, `until` has not passed, fewer than N days
// have gone by since THIS phone first showed it, and this phone has not opened it under the same `since` stamp. Opening the tile once
// hides it on this phone for good (re-listing it with a new `since` shows it again).
// Stored on the phone only (UserDefaults "nb.seen"); nothing is sent anywhere.

struct NewTileInfo: Equatable {
    let id: String
    let since: String
    let until: Date?

    static func parse(_ v: Any?) -> [NewTileInfo] {
        guard let a = v as? [[String: Any]] else { return [] }
        let f1 = ISO8601DateFormatter(); f1.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let f2 = ISO8601DateFormatter()
        var out: [NewTileInfo] = []
        for o in a.prefix(60) {
            guard let id = o["id"] as? String, id.range(of: "^[a-z0-9][a-z0-9_:.-]{0,69}$", options: .regularExpression) != nil,
                  !out.contains(where: { $0.id == id }) else { continue }
            let since = String(((o["since"] as? String) ?? "").prefix(40))
            let until = (o["until"] as? String).flatMap { f1.date(from: $0) ?? f2.date(from: $0) }
            out.append(NewTileInfo(id: id, since: since, until: until))
        }
        return out
    }
}

final class NewBadges: ObservableObject {
    static let shared = NewBadges()
    /// 5.3.0 (السالمي 2026-12-21): «جديد» only for THIS update — بطاقة ستوري on Home and
    /// عبدالرحمن مسعد in the reciter list. Every older badge (المسبحة، وضع الحفظ، زاد اليوم،
    /// الورد اليومي، هدف اليوم…) is cancelled here in the app, whatever the dashboard still lists.
    static let currentUpdate: [NewTileInfo] = [
        NewTileInfo(id: "story", since: "5.3.0-2026-12-21", until: nil),
        NewTileInfo(id: "reciter:mossad", since: "5.3.0-2026-12-21", until: nil),
    ]
    private let d = UserDefaults.standard
    /// tile id → the `since` stamp it was opened under
    @Published private(set) var seen: [String: String]
    /// "id|since" → the first time this phone showed the pill (seconds since 1970); not published — it never changes what is on screen now
    private var first: [String: Double]

    private init() {
        seen = (UserDefaults.standard.dictionary(forKey: "nb.seen") as? [String: String]) ?? [:]
        first = (UserDefaults.standard.dictionary(forKey: "nb.first") as? [String: Double]) ?? [:]
    }

    func shows(_ id: String, in list: [NewTileInfo], days: Int, now: Date = Date()) -> Bool {
        // Only this update's badges may show; the remote list may still carry older ones.
        guard let t = Self.currentUpdate.first(where: { $0.id == id }) else { return false }
        if let u = t.until, u <= now { return false }
        if seen[id] == t.since { return false }
        let k = id + "|" + t.since, n = now.timeIntervalSince1970
        if let f = first[k] { return n < f + Double(max(1, days)) * 86400 }
        first[k] = n
        if first.count > 200 { first = first.filter { k, _ in Self.currentUpdate.contains(where: { k.hasPrefix($0.id + "|") }) } }
        d.set(first, forKey: "nb.first")
        return true
    }

    func showsCurrent(_ id: String) -> Bool { shows(id, in: Self.currentUpdate, days: 14) }
    func openedCurrent(_ id: String) { opened(id, in: Self.currentUpdate) }

    func opened(_ id: String, in list: [NewTileInfo]) {
        guard let t = Self.currentUpdate.first(where: { $0.id == id }), seen[id] != t.since else { return }
        var s = seen; s[id] = t.since
        if s.count > 200 { s = s.filter { k, _ in Self.currentUpdate.contains(where: { $0.id == k }) } }   // stays tiny
        seen = s
        d.set(s, forKey: "nb.seen")
    }
}

/// The pill: app accent, white bold text, thin white rim so it reads on glass and solid tiles alike. No stars or sparkles.
struct NewPill: View {
    var color: Color
    var body: some View {
        Text(L("جديد"))
            .font(.system(size: 10, weight: .heavy))
            .foregroundStyle(.white)
            .lineLimit(1).fixedSize()
            .padding(.horizontal, 7).padding(.vertical, 2.5)
            .background(Capsule().fill(color))
            .overlay(Capsule().stroke(Color.white.opacity(0.9), lineWidth: 1))
            .shadow(color: color.opacity(0.35), radius: 3, y: 1)
            .accessibilityLabel(L("جديد"))
    }
}
