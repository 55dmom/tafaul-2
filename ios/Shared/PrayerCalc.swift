
import Foundation

// MARK: - Prayer times: a compact port of the adhan library (batoulapps/adhan-swift, MIT),
// astronomical algorithms from Jean Meeus. Pure Foundation so the app and the widget share it.

enum Prayer: Int, CaseIterable, Codable, Identifiable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha
    var id: Int { rawValue }
    var title: String {
        switch self {
        case .fajr: return L("الفجر")
        case .sunrise: return L("الشروق")
        case .dhuhr: return L("الظهر")
        case .asr: return L("العصر")
        case .maghrib: return Prayer.maghribTitle()
        case .isha: return L("العشاء")
        }
    }
    var symbol: String {
        switch self {
        case .fajr: return "sun.haze.fill"
        case .sunrise: return "sunrise.fill"
        case .dhuhr: return "sun.max.fill"
        case .asr: return "sun.min.fill"
        case .maghrib: return "sunset.fill"
        case .isha: return "moon.fill"          // v4.5: no star motifs (his rule)
        }
    }
    /// The five obligatory prayers (no sunrise).
    static let five: [Prayer] = [.fajr, .dhuhr, .asr, .maghrib, .isha]
    private static let maghribNames: [String: String] = [
        "en": "Maghrib", "zh-Hans": "昏礼", "hi": "मग़रिब", "es": "Maghrib", "fr": "Maghrib",
        "bn": "মাগরিব", "pt": "Maghrib", "ru": "Магриб", "id": "Magrib", "ur": "مغرب",
        "ckb": "مەغریب", "kmr": "مەغرەب"
    ]
    static func maghribTitle() -> String {
        if Lang.isArabic { return L("المغرب") }
        return Lang.overrides["المغرب"]?[Lang.current.rawValue] ?? maghribNames[Lang.current.rawValue] ?? L("المغرب")
    }
}

enum CalcMethod: String, CaseIterable, Identifiable, Codable {
    case ummAlQura, iraq, muslimWorldLeague, egyptian, karachi, northAmerica, dubai, kuwait, qatar, singapore, turkey
    var id: String { rawValue }
    var title: String {
        switch self {
        case .ummAlQura: return L("أم القرى (السعودية)")
        case .iraq: return L("العراق وإقليم كردستان")
        case .muslimWorldLeague: return L("رابطة العالم الإسلامي")
        case .egyptian: return L("الهيئة المصرية العامة للمساحة")
        case .karachi: return L("جامعة العلوم الإسلامية، كراتشي")
        case .northAmerica: return L("أمريكا الشمالية (ISNA)")
        case .dubai: return L("دبي")
        case .kuwait: return L("الكويت")
        case .qatar: return L("قطر")
        case .singapore: return L("سنغافورة وإندونيسيا وماليزيا")
        case .turkey: return L("تركيا (ديانت)")
        }
    }
    struct Params {
        var fajrAngle: Double
        var ishaAngle: Double
        var ishaInterval: Double = 0          // minutes after maghrib (0 = use angle)
        var adj: [Prayer: Double] = [:]       // method adjustments in minutes
    }
    var params: Params {
        switch self {
        case .ummAlQura: return Params(fajrAngle: 18.5, ishaAngle: 0, ishaInterval: 90)
        case .iraq: return Params(fajrAngle: 18, ishaAngle: 17, adj: [.dhuhr: 1])
        case .muslimWorldLeague: return Params(fajrAngle: 18, ishaAngle: 17, adj: [.dhuhr: 1])
        case .egyptian: return Params(fajrAngle: 19.5, ishaAngle: 17.5, adj: [.dhuhr: 1])
        case .karachi: return Params(fajrAngle: 18, ishaAngle: 18, adj: [.dhuhr: 1])
        case .northAmerica: return Params(fajrAngle: 15, ishaAngle: 15, adj: [.dhuhr: 1])
        case .dubai: return Params(fajrAngle: 18.2, ishaAngle: 18.2, adj: [.sunrise: -3, .dhuhr: 3, .asr: 3, .maghrib: 3])
        case .kuwait: return Params(fajrAngle: 18, ishaAngle: 17.5)
        case .qatar: return Params(fajrAngle: 18, ishaAngle: 0, ishaInterval: 90)
        case .singapore: return Params(fajrAngle: 20, ishaAngle: 18, adj: [.dhuhr: 1])
        case .turkey: return Params(fajrAngle: 18, ishaAngle: 17, adj: [.sunrise: -7, .dhuhr: 5, .asr: 4, .maghrib: 7])
        }
    }
}

enum Madhab: String, CaseIterable, Identifiable, Codable {
    case shafi, hanafi
    var id: String { rawValue }
    var title: String { self == .shafi ? L("الجمهور (ظل المثل)") : L("الحنفي (ظل المثلين)") }
    var shadow: Double { self == .shafi ? 1 : 2 }
}

struct Coordinates: Codable, Equatable {
    var latitude: Double
    var longitude: Double
}

private extension Double {
    var rad: Double { self * .pi / 180 }
    var deg: Double { self * 180 / .pi }
    func normalized(_ max: Double) -> Double { self - max * floor(self / max) }
    var unwound: Double { normalized(360) }
    var quadrantShifted: Double {
        if self >= -180 && self <= 180 { return self }
        return self - 360 * (self / 360).rounded()
    }
}

enum Astro {
    static func meanSolarLongitude(_ T: Double) -> Double { (280.4664567 + 36000.76983 * T + 0.0003032 * T * T).unwound }
    static func meanLunarLongitude(_ T: Double) -> Double { (218.3165 + 481267.8813 * T).unwound }
    static func ascendingLunarNode(_ T: Double) -> Double {
        (125.04452 - 1934.136261 * T + 0.0020708 * T * T + T * T * T / 450000).unwound
    }
    static func meanSolarAnomaly(_ T: Double) -> Double { (357.52911 + 35999.05029 * T - 0.0001537 * T * T).unwound }
    static func equationOfCenter(_ T: Double, _ M: Double) -> Double {
        let m = M.rad
        return (1.914602 - 0.004817 * T - 0.000014 * T * T) * sin(m) + (0.019993 - 0.000101 * T) * sin(2 * m) + 0.000289 * sin(3 * m)
    }
    static func apparentSolarLongitude(_ T: Double, _ L0: Double) -> Double {
        let lon = L0 + equationOfCenter(T, meanSolarAnomaly(T))
        let omega = 125.04 - 1934.136 * T
        return (lon - 0.00569 - 0.00478 * sin(omega.rad)).unwound
    }
    static func meanObliquity(_ T: Double) -> Double {
        23.439291 - 0.013004167 * T - 0.0000001639 * T * T + 0.0000005036 * T * T * T
    }
    static func apparentObliquity(_ T: Double, _ e0: Double) -> Double {
        e0 + 0.00256 * cos((125.04 - 1934.136 * T).rad)
    }
    static func meanSiderealTime(_ T: Double) -> Double {
        let jd = T * 36525 + 2451545.0
        return (280.46061837 + 360.98564736629 * (jd - 2451545) + 0.000387933 * T * T - T * T * T / 38710000).unwound
    }
    static func nutationInLongitude(_ L0: Double, _ Lp: Double, _ O: Double) -> Double {
        (-17.2 / 3600) * sin(O.rad) - (1.32 / 3600) * sin(2 * L0.rad) - (0.23 / 3600) * sin(2 * Lp.rad) + (0.21 / 3600) * sin(2 * O.rad)
    }
    static func nutationInObliquity(_ L0: Double, _ Lp: Double, _ O: Double) -> Double {
        (9.2 / 3600) * cos(O.rad) + (0.57 / 3600) * cos(2 * L0.rad) + (0.10 / 3600) * cos(2 * Lp.rad) - (0.09 / 3600) * cos(2 * O.rad)
    }
    static func altitude(_ phi: Double, _ delta: Double, _ H: Double) -> Double {
        asin(sin(phi.rad) * sin(delta.rad) + cos(phi.rad) * cos(delta.rad) * cos(H.rad)).deg
    }
    static func approximateTransit(_ L: Double, _ theta0: Double, _ a2: Double) -> Double {
        ((a2 - L - theta0) / 360).normalized(1)
    }
    static func interpolate(_ y2: Double, _ y1: Double, _ y3: Double, _ n: Double) -> Double {
        let a = y2 - y1, b = y3 - y2, c = b - a
        return y2 + (n / 2) * (a + b + n * c)
    }
    static func interpolateAngles(_ y2: Double, _ y1: Double, _ y3: Double, _ n: Double) -> Double {
        let a = (y2 - y1).unwound, b = (y3 - y2).unwound, c = b - a
        return y2 + (n / 2) * (a + b + n * c)
    }
    static func correctedTransit(_ m0: Double, _ L: Double, _ theta0: Double, _ a2: Double, _ a1: Double, _ a3: Double) -> Double {
        let Lw = -L
        let theta = (theta0 + 360.985647 * m0).unwound
        let a = interpolateAngles(a2, a1, a3, m0).unwound
        let H = (theta - Lw - a).quadrantShifted
        return (m0 + H / -360) * 24
    }
    static func correctedHourAngle(_ m0: Double, _ h0: Double, _ c: Coordinates, _ after: Bool,
                                   _ theta0: Double, _ a2: Double, _ a1: Double, _ a3: Double,
                                   _ d2: Double, _ d1: Double, _ d3: Double) -> Double {
        let Lw = -c.longitude
        let t1 = sin(h0.rad) - sin(c.latitude.rad) * sin(d2.rad)
        let t2 = cos(c.latitude.rad) * cos(d2.rad)
        let H0 = acos(t1 / t2).deg
        let m = after ? m0 + H0 / 360 : m0 - H0 / 360
        let theta = (theta0 + 360.985647 * m).unwound
        let a = interpolateAngles(a2, a1, a3, m).unwound
        let d = interpolate(d2, d1, d3, m)
        let H = theta - Lw - a
        let h = altitude(c.latitude, d, H)
        let dm = (h - h0) / (360 * cos(d.rad) * cos(c.latitude.rad) * sin(H.rad))
        return (m + dm) * 24
    }
    static func julianDay(_ year: Int, _ month: Int, _ day: Int, _ hours: Double = 0) -> Double {
        let Y = month > 2 ? year : year - 1
        let M = month > 2 ? month : month + 12
        let D = Double(day) + hours / 24
        let A = Y / 100
        let B = 2 - A + A / 4
        let i0 = Int(365.25 * Double(Y + 4716))
        let i1 = Int(30.6001 * Double(M + 1))
        return Double(i0) + Double(i1) + D + Double(B) - 1524.5
    }
}

struct SolarCoordinates {
    let declination: Double
    let rightAscension: Double
    let apparentSiderealTime: Double
    init(julianDay jd: Double) {
        let T = (jd - 2451545.0) / 36525
        let L0 = Astro.meanSolarLongitude(T)
        let Lp = Astro.meanLunarLongitude(T)
        let O = Astro.ascendingLunarNode(T)
        let lambda = Astro.apparentSolarLongitude(T, L0).rad
        let theta0 = Astro.meanSiderealTime(T)
        let dPsi = Astro.nutationInLongitude(L0, Lp, O)
        let dEps = Astro.nutationInObliquity(L0, Lp, O)
        let e0 = Astro.meanObliquity(T)
        let eApp = Astro.apparentObliquity(T, e0).rad
        declination = asin(sin(eApp) * sin(lambda)).deg
        rightAscension = atan2(cos(eApp) * sin(lambda), cos(lambda)).deg.unwound
        apparentSiderealTime = theta0 + (dPsi * 3600 * cos((e0 + dEps).rad)) / 3600
    }
}

struct SolarTime {
    let coords: Coordinates
    let solar, prev, next: SolarCoordinates
    let approxTransit: Double
    let transit, sunrise, sunset: Double     // hours UTC on the day

    init(year: Int, month: Int, day: Int, coordinates: Coordinates) {
        coords = coordinates
        let jd = Astro.julianDay(year, month, day)
        prev = SolarCoordinates(julianDay: jd - 1)
        solar = SolarCoordinates(julianDay: jd)
        next = SolarCoordinates(julianDay: jd + 1)
        let m0 = Astro.approximateTransit(coordinates.longitude, solar.apparentSiderealTime, solar.rightAscension)
        approxTransit = m0
        let h0 = -50.0 / 60.0
        transit = Astro.correctedTransit(m0, coordinates.longitude, solar.apparentSiderealTime,
                                         solar.rightAscension, prev.rightAscension, next.rightAscension)
        sunrise = Astro.correctedHourAngle(m0, h0, coordinates, false, solar.apparentSiderealTime,
                                           solar.rightAscension, prev.rightAscension, next.rightAscension,
                                           solar.declination, prev.declination, next.declination)
        sunset = Astro.correctedHourAngle(m0, h0, coordinates, true, solar.apparentSiderealTime,
                                          solar.rightAscension, prev.rightAscension, next.rightAscension,
                                          solar.declination, prev.declination, next.declination)
    }

    func hourAngle(_ angle: Double, after: Bool) -> Double {
        Astro.correctedHourAngle(approxTransit, angle, coords, after, solar.apparentSiderealTime,
                                 solar.rightAscension, prev.rightAscension, next.rightAscension,
                                 solar.declination, prev.declination, next.declination)
    }

    func afternoon(shadow: Double) -> Double {
        let tangent = abs(coords.latitude - solar.declination)
        let inverse = shadow + tan(tangent.rad)
        let angle = atan(1.0 / inverse).deg
        return hourAngle(angle, after: true)
    }
}

struct PrayerTimes {
    let date: Date          // local start of day the times belong to
    let fajr, sunrise, dhuhr, asr, maghrib, isha: Date

    func time(_ p: Prayer) -> Date {
        switch p {
        case .fajr: return fajr
        case .sunrise: return sunrise
        case .dhuhr: return dhuhr
        case .asr: return asr
        case .maghrib: return maghrib
        case .isha: return isha
        }
    }

    /// Times for the calendar day containing `date` in `timeZone`.
    init?(date day: Date, coordinates c: Coordinates, method: CalcMethod, madhab: Madhab, timeZone: TimeZone = .current) {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        let comps = cal.dateComponents([.year, .month, .day], from: day)
        guard let y = comps.year, let m = comps.month, let d = comps.day,
              let start = cal.date(from: comps),
              let tomorrow = cal.date(byAdding: .day, value: 1, to: start) else { return nil }
        let tc = cal.dateComponents([.year, .month, .day], from: tomorrow)
        date = start

        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        func at(_ yy: Int, _ mm: Int, _ dd: Int, _ hours: Double) -> Date? {
            guard hours.isFinite, let base = utc.date(from: DateComponents(year: yy, month: mm, day: dd)) else { return nil }
            return base.addingTimeInterval(hours * 3600)
        }

        let p = method.params
        let st = SolarTime(year: y, month: m, day: d, coordinates: c)
        let stT = SolarTime(year: tc.year!, month: tc.month!, day: tc.day!, coordinates: c)
        guard let transitD = at(y, m, d, st.transit),
              let sunriseD = at(y, m, d, st.sunrise),
              let sunsetD = at(y, m, d, st.sunset),
              let tomorrowSunrise = at(tc.year!, tc.month!, tc.day!, stT.sunrise),
              let asrD = at(y, m, d, st.afternoon(shadow: madhab.shadow)) else { return nil }

        let night = tomorrowSunrise.timeIntervalSince(sunsetD)
        // high-latitude safety (adhan's recommended rule)
        let rule7th = abs(c.latitude) > 48
        let fajrPortion = rule7th ? 1.0 / 7 : 0.5
        let ishaPortion = rule7th ? 1.0 / 7 : 0.5

        var fajrD = at(y, m, d, st.hourAngle(-p.fajrAngle, after: false))
        let safeFajr = sunriseD.addingTimeInterval(-fajrPortion * night)
        if fajrD == nil || safeFajr > fajrD! { fajrD = safeFajr }

        var ishaD: Date
        if p.ishaInterval > 0 {
            var interval = p.ishaInterval
            // Umm al-Qura: Isha is 120 minutes after Maghrib during Ramadan
            if method == .ummAlQura && Hijri.isRamadan(day, timeZone: timeZone) { interval = 120 }
            ishaD = sunsetD.addingTimeInterval(interval * 60)
        } else {
            let safeIsha = sunsetD.addingTimeInterval(ishaPortion * night)
            if let a = at(y, m, d, st.hourAngle(-p.ishaAngle, after: true)), a < safeIsha { ishaD = a } else { ishaD = safeIsha }
        }

        func fin(_ t: Date, _ pr: Prayer) -> Date {
            let shifted = t.addingTimeInterval((p.adj[pr] ?? 0) * 60)
            return Date(timeIntervalSince1970: (shifted.timeIntervalSince1970 / 60).rounded() * 60)
        }
        fajr = fin(fajrD!, .fajr)
        sunrise = fin(sunriseD, .sunrise)
        dhuhr = fin(transitD, .dhuhr)
        asr = fin(asrD, .asr)
        maghrib = fin(sunsetD, .maghrib)
        isha = fin(ishaD, .isha)
    }
}

// MARK: - Hijri

enum Hijri {
    static func calendar(_ tz: TimeZone = .current) -> Calendar {
        var c = Calendar(identifier: .islamicUmmAlQura)
        c.timeZone = tz
        c.locale = Lang.locale
        return c
    }
    static func isRamadan(_ d: Date, timeZone: TimeZone = .current) -> Bool {
        calendar(timeZone).component(.month, from: d) == 9
    }
    /// e.g. «٣ جمادى الأولى ١٤٤٨ هـ»
    static func string(_ d: Date = Date(), year: Bool = true, timeZone: TimeZone = .current) -> String {
        let f = DateFormatter()
        f.calendar = calendar(timeZone)
        f.locale = Lang.locale
        f.timeZone = timeZone
        f.dateFormat = year ? "d MMMM y" : "d MMMM"
        return f.string(from: d) + (year ? L(" هـ") : "")
    }
    static func day(_ d: Date = Date()) -> String {
        let f = DateFormatter()
        f.calendar = calendar()
        f.locale = Lang.locale
        f.dateFormat = "d"
        return f.string(from: d)
    }
    static func weekday(_ d: Date = Date()) -> String {
        let f = DateFormatter()
        f.locale = Lang.locale
        f.dateFormat = "EEEE"
        return f.string(from: d)
    }
}

// MARK: - Qibla

enum Qibla {
    static let kaaba = Coordinates(latitude: 21.4225241, longitude: 39.8261818)
    /// Bearing from true north, degrees.
    static func bearing(from c: Coordinates) -> Double {
        let phi = c.latitude * .pi / 180, lam = c.longitude * .pi / 180
        let phiK = kaaba.latitude * .pi / 180, lamK = kaaba.longitude * .pi / 180
        let y = sin(lamK - lam)
        let x = cos(phi) * tan(phiK) - sin(phi) * cos(lamK - lam)
        let b = atan2(y, x) * 180 / .pi
        return (b + 360).truncatingRemainder(dividingBy: 360)
    }
    static func distanceKm(from c: Coordinates) -> Double {
        let r = 6371.0
        let p1 = c.latitude * .pi / 180, p2 = kaaba.latitude * .pi / 180
        let dp = p2 - p1, dl = (kaaba.longitude - c.longitude) * .pi / 180
        let a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
