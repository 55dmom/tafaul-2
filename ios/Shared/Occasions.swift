
import Foundation

/// Islamic occasions, computed with the Umm al-Qura calendar (labels only).
enum Occasion: Int, CaseIterable, Identifiable {
    case ramadan, fitr, arafah, adha, ashura, newYear
    var id: Int { rawValue }
    var title: String {
        switch self {
        case .ramadan: return L("رمضان")
        case .fitr: return L("عيد الفطر")
        case .arafah: return L("يوم عرفة")
        case .adha: return L("عيد الأضحى")
        case .ashura: return L("عاشوراء")
        case .newYear: return L("رأس السنة الهجرية")
        }
    }
    var emoji: String {
        switch self {
        case .ramadan: return "🌙"
        case .fitr: return "🎉"
        case .arafah: return "⛰️"
        case .adha: return "🐑"
        case .ashura: return "📿"
        case .newYear: return "✨"
        }
    }
    private var md: (Int, Int) {
        switch self {
        case .ramadan: return (9, 1)
        case .fitr: return (10, 1)
        case .arafah: return (12, 9)
        case .adha: return (12, 10)
        case .ashura: return (1, 10)
        case .newYear: return (1, 1)
        }
    }

    static var note: String { L("حسب تقويم أم القرى، وقد يختلف يوم أو يومين حسب رؤية الهلال") }

    /// Start (local midnight) of the next occurrence; today's occasion stays current all day.
    func date(after now: Date = Date()) -> Date? {
        let h = Hijri.calendar()
        let today = h.startOfDay(for: now)
        let y = h.component(.year, from: now)
        for yy in y...(y + 1) {
            if let d = h.date(from: DateComponents(year: yy, month: md.0, day: md.1)) {
                let s = h.startOfDay(for: d)
                if s >= today { return s }
            }
        }
        return nil
    }

    static func upcoming(_ now: Date = Date()) -> [(o: Occasion, date: Date)] {
        var out: [(o: Occasion, date: Date)] = []
        for o in allCases {               // tiny insertion sort (6 items)
            guard let d = o.date(after: now) else { continue }
            var i = out.count
            while i > 0 && out[i - 1].date > d { i -= 1 }
            out.insert((o, d), at: i)
        }
        return out
    }

    static func num(_ n: Int) -> String {
        let f = NumberFormatter(); f.locale = Lang.locale
        return f.string(from: NSNumber(value: n)) ?? "\(n)"
    }
    /// (days, hours) left; nil when the day has arrived.
    static func left(_ d: Date, now: Date = Date()) -> (Int, Int)? {
        let s = d.timeIntervalSince(now)
        guard s > 0 else { return nil }
        return (Int(s / 86400), Int(s.truncatingRemainder(dividingBy: 86400) / 3600))
    }
    static func countdown(_ d: Date, now: Date = Date()) -> String {
        guard let (dd, hh) = left(d, now: now) else { return L("اليوم 🎉") }
        if dd == 0 { return L("بعد {0} ساعة", num(hh)) }
        return L("بعد {0} يوم و{1} ساعة", num(dd), num(hh))
    }
    static func gregorian(_ d: Date) -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Lang.locale
        f.dateFormat = "EEEE d MMMM y"
        return f.string(from: d)
    }
}
