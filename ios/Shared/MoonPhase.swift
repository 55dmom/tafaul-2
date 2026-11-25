import SwiftUI

// v3.10 b20: moved from App/Moon310.swift so the Lock Screen moon widget computes the same phase (offline, Meeus ch.48).
struct MoonPhase {
    /// 0 = new moon, 0.25 = first quarter, 0.5 = full, 0.75 = last quarter
    let phase: Double
    /// illuminated fraction 0…1
    let illumination: Double

    /// Meeus, Astronomical Algorithms ch. 48 (low-precision phase angle; good to well under 1%).
    static func at(_ date: Date) -> MoonPhase {
        let jd = date.timeIntervalSince1970 / 86400.0 + 2440587.5
        let t = (jd - 2451545.0) / 36525.0
        func n(_ x: Double) -> Double { let y = x.truncatingRemainder(dividingBy: 360); return y < 0 ? y + 360 : y }
        let r = Double.pi / 180
        let d = n(297.8501921 + 445267.1114034 * t - 0.0018819 * t * t)
        let m = n(357.5291092 + 35999.0502909 * t - 0.0001536 * t * t)
        let mp = n(134.9633964 + 477198.8675055 * t + 0.0087414 * t * t)
        let i = 180 - d - 6.289 * sin(mp * r) + 2.100 * sin(m * r) - 1.274 * sin((2 * d - mp) * r)
            - 0.658 * sin(2 * d * r) - 0.214 * sin(2 * mp * r) - 0.110 * sin(d * r)
        let k = (1 + cos(i * r)) / 2
        let elong = n(180 - i)            // 0 new … 180 full … 360
        return MoonPhase(phase: elong / 360, illumination: min(max(k, 0), 1))
    }
    static func now() -> MoonPhase { at(Date()) }

    /// 0 محاق · 1 هلال · 2 تربيع أول · 3 أحدب متزايد · 4 بدر · 5 أحدب متناقص · 6 تربيع ثاني · 7 هلال أخير
    var index: Int { Int((phase * 8).rounded()) % 8 }
    var name: String {
        switch index {
        case 0: return L("محاق")
        case 1: return L("هلال")
        case 2: return L("تربيع أول")
        case 3: return L("أحدب متزايد")
        case 4: return L("بدر")
        case 5: return L("أحدب متناقص")
        case 6: return L("تربيع ثاني")
        default: return L("هلال أخير")
        }
    }
    var percent: Int { Int((illumination * 100).rounded()) }

    /// Whole days until the next full moon (0 = tonight / within a day).
    static func daysToFull(from date: Date = Date()) -> Int {
        var prev = at(date).phase
        if prev >= 0.48 && prev <= 0.52 { return 0 }
        for h in 1...(31 * 24) {
            let p = at(date.addingTimeInterval(Double(h) * 3600)).phase
            if prev < 0.5 && p >= 0.5 { return Int((Double(h) / 24).rounded()) }
            prev = p
        }
        return 15
    }
}

/// The dark part of the disc for a phase (northern-hemisphere view: waxing = lit on the right).
struct MoonShadow: Shape {
    let phase: Double
    func path(in rect: CGRect) -> Path {
        let r = min(rect.width, rect.height) / 2, cx = rect.midX, cy = rect.midY
        let waxing = phase <= 0.5
        let a = r * cos(2 * Double.pi * phase)           // signed half-width of the terminator ellipse
        let side: Double = waxing ? 1 : -1                 // waxing: dark limb on the left
        var p = Path()
        let steps = 48
        // dark limb: a half circle from the top to the bottom on the dark side
        for s in 0...steps {
            let th = Double.pi / 2 + Double.pi * Double(s) / Double(steps)     // 90°…270°
            let x = cx + side * r * cos(th), y = cy - r * sin(th)
            if s == 0 { p.move(to: CGPoint(x: x, y: y)) } else { p.addLine(to: CGPoint(x: x, y: y)) }
        }
        // terminator back from the bottom to the top
        for s in 0...steps {
            let tt = -1 + 2 * Double(s) / Double(steps)
            let x = cx + side * a * sqrt(max(0, 1 - tt * tt)), y = cy - r * tt
            p.addLine(to: CGPoint(x: x, y: y))
        }
        p.closeSubpath()
        return p
    }
}

