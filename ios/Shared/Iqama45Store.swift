
import Foundation

// MARK: - v4.5: iqama offsets shared between the app and the widget (SharedSettings key "iqama"), and the phase for the saved place

extension IqamaOffsets {
    /// The dashboard's overrides as last saved by the app (App Group / Keychain / pasteboard copy for the widget).
    static var stored: [String: Int] {
        if let c = cache, Date().timeIntervalSince(c.at) < 30 { return c.v }
        let v = parse(SharedSettings.value("iqama"))
        cache = (Date(), v)
        return v
    }
    private static var cache: (at: Date, v: [String: Int])?

    /// App side: save the overrides from the latest config. Returns true when they changed.
    @discardableResult static func save(_ o: [String: Int]) -> Bool {
        let cur = parse(SharedSettings.value("iqama"))
        cache = nil
        if cur == o { return false }
        SharedSettings.set(o.isEmpty ? nil : (o as [String: Any]), "iqama")
        cache = nil
        return true
    }
}

extension PrayerSchedule {
    static func phase(at date: Date, location: SavedLocation, method: CalcMethod, madhab: Madhab) -> PrayerPhase? {
        PrayerCounter.phase(at: date, timeZone: location.timeZone, overrides: IqamaOffsets.stored,
                            times: { times(for: $0, location: location, method: method, madhab: madhab) })
    }
    static func phases(from date: Date, count: Int, location: SavedLocation, method: CalcMethod, madhab: Madhab) -> [(start: Date, phase: PrayerPhase)] {
        PrayerCounter.timeline(from: date, count: count, timeZone: location.timeZone, overrides: IqamaOffsets.stored,
                               times: { times(for: $0, location: location, method: method, madhab: madhab) })
    }
}
