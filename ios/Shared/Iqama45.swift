
import Foundation

// MARK: - v4.5: iqama countdown + time since the previous prayer (home counter and widgets)
//
// After a prayer's adhan the counter counts down to its iqama (adhan + N minutes); when the iqama time has passed it counts
// down to the next prayer and shows how long ago the previous one began («مضى على العصر ٠:٤٢»). Sunrise is not a prayer:
// it has no iqama and is never "the previous prayer". Defaults (minutes): Fajr 25, Dhuhr 20, Asr 20, Maghrib 10, Isha 20.
// The dashboard overrides them per prayer (config "iqama": {"fajr": 25, …}, or flat "iqama_fajr": 25). 0 = no iqama phase.
// Friday Dhuhr uses the Dhuhr offset.

enum IqamaOffsets {
    static let defaults: [String: Int] = ["fajr": 25, "dhuhr": 20, "asr": 20, "maghrib": 10, "isha": 20]
    static let range = 0...120

    static func key(_ p: Prayer) -> String? {
        switch p {
        case .fajr: return "fajr"
        case .dhuhr: return "dhuhr"
        case .asr: return "asr"
        case .maghrib: return "maghrib"
        case .isha: return "isha"
        case .sunrise: return nil
        }
    }
    /// Minutes from adhan to iqama for `p`, server overrides first.
    static func minutes(_ p: Prayer, _ overrides: [String: Int]) -> Int {
        guard let k = key(p) else { return 0 }
        if let v = overrides[k], range.contains(v) { return v }
        return defaults[k] ?? 0
    }
    /// Reads {"fajr": 25, …} and/or {"iqama_fajr": 25, …} (numbers or numeric strings); anything else is ignored.
    static func parse(_ any: Any?) -> [String: Int] {
        guard let d = any as? [String: Any] else { return [:] }
        var out: [String: Int] = [:]
        for (rawK, v) in d {
            let k = rawK.hasPrefix("iqama_") ? String(rawK.dropFirst(6)) : rawK
            guard defaults[k] != nil else { continue }
            var n: Int?
            if let x = v as? Int { n = x } else if let x = v as? NSNumber { n = x.intValue } else if let s = v as? String { n = Int(s.trimmingCharacters(in: .whitespaces)) }
            if let n, range.contains(n) { out[k] = n }
        }
        return out
    }
}

enum PrayerPhase: Equatable {
    /// Between the adhan of `prayer` and its iqama.
    case iqama(prayer: Prayer, adhan: Date, iqama: Date)
    /// Counting down to `prayer` at `time`; `previous` began at `previousTime` (nil when unknown).
    case next(prayer: Prayer, time: Date, previous: Prayer?, previousTime: Date?)

    /// When this phase ends (the moment the counter switches).
    var end: Date {
        switch self {
        case .iqama(_, _, let i): return i
        case .next(_, let t, _, _): return t
        }
    }
}

enum PrayerCounter {
    typealias Slot = (prayer: Prayer, time: Date)

    /// The last obligatory prayer whose adhan is at or before `date` (sunrise skipped), looking back up to two days.
    static func previous(before date: Date, timeZone: TimeZone, times: (Date) -> PrayerTimes?) -> Slot? {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        for offset in [0, -1, -2] {
            guard let d = cal.date(byAdding: .day, value: offset, to: date), let t = times(d) else { continue }
            for p in Prayer.five.reversed() where t.time(p) <= date { return (p, t.time(p)) }
        }
        return nil
    }
    /// The first obligatory prayer whose adhan is after `date` (sunrise skipped), looking ahead up to two days.
    static func next(after date: Date, timeZone: TimeZone, times: (Date) -> PrayerTimes?) -> Slot? {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        for offset in 0...2 {
            guard let d = cal.date(byAdding: .day, value: offset, to: date), let t = times(d) else { continue }
            for p in Prayer.five where t.time(p) > date { return (p, t.time(p)) }
        }
        return nil
    }

    /// The pure state machine (unit-tested).
    static func phase(now: Date, previous: Slot?, next: Slot?, minutes: (Prayer) -> Int) -> PrayerPhase? {
        if let pv = previous {
            let m = minutes(pv.prayer)
            if m > 0 {
                var iq = pv.time.addingTimeInterval(TimeInterval(m * 60))
                if let n = next, n.time < iq { iq = n.time }      // never runs into the next adhan
                if now < iq { return .iqama(prayer: pv.prayer, adhan: pv.time, iqama: iq) }
            }
        }
        guard let n = next else { return nil }
        return .next(prayer: n.prayer, time: n.time, previous: previous?.prayer, previousTime: previous?.time)
    }

    static func phase(at date: Date, timeZone: TimeZone, overrides: [String: Int], times: (Date) -> PrayerTimes?) -> PrayerPhase? {
        phase(now: date, previous: previous(before: date, timeZone: timeZone, times: times),
              next: next(after: date, timeZone: timeZone, times: times),
              minutes: { IqamaOffsets.minutes($0, overrides) })
    }

    /// Successive phases starting at `date` (for widget timelines): each element is (start, phase).
    static func timeline(from date: Date, count: Int, timeZone: TimeZone, overrides: [String: Int],
                         times: (Date) -> PrayerTimes?) -> [(start: Date, phase: PrayerPhase)] {
        var out: [(start: Date, phase: PrayerPhase)] = []
        var t = date
        for _ in 0..<count {
            guard let ph = phase(at: t, timeZone: timeZone, overrides: overrides, times: times) else { break }
            out.append((t, ph))
            let e = ph.end
            guard e > t else { break }
            t = e
        }
        return out
    }

    /// v4.6: «١:٠٧:٢٣» — hours:minutes:seconds (live, ticks every second), digits in the app language's locale.
    static func hoursMinutesSeconds(_ s: TimeInterval, locale: Locale) -> String {
        let total = max(0, Int(s))
        let h = total / 3600, m = (total % 3600) / 60, sec = total % 60
        let f = NumberFormatter(); f.locale = locale
        let f2 = NumberFormatter(); f2.locale = locale; f2.minimumIntegerDigits = 2
        func two(_ x: Int) -> String { f2.string(from: NSNumber(value: x)) ?? String(format: "%02d", x) }
        return (f.string(from: NSNumber(value: h)) ?? "\(h)") + ":" + two(m) + ":" + two(sec)
    }

    /// «٠:٤٢» — hours:minutes, digits in the app language's locale.
    static func hoursMinutes(_ s: TimeInterval, locale: Locale) -> String {
        let total = max(0, Int(s)) / 60
        let h = total / 60, m = total % 60
        let f = NumberFormatter(); f.locale = locale
        let f2 = NumberFormatter(); f2.locale = locale; f2.minimumIntegerDigits = 2
        return (f.string(from: NSNumber(value: h)) ?? "\(h)") + ":" + (f2.string(from: NSNumber(value: m)) ?? String(format: "%02d", m))
    }
}
