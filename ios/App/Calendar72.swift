import SwiftUI
import UIKit
import AVFoundation

// MARK: - v5.3.0 b72 «التقويم»: hadith of the day, Hijri + Gregorian dates, the Himyarite
// (ancient Yemeni solar/agricultural) calendar, seasons and the moon — with a calm editorial share card (image or video, 9:16 / 1:1) over the app's own backgrounds.
// Himyarite months/seasons follow the documented agricultural tradition (months begin on the
// 14th of the Gregorian month; year begins 14 April with ذو الثابة; seasons دثا/خرف/سعسع/عليم),
// as listed by Beeston's Himyaritic calendar study and Yemeni agricultural references
// (العنسي، التقويم الزراعي الحميري في اليمن). Everything follows the app language (L keys);
// religious texts stay Arabic-first, any translation is approximate with ApproxNote.

struct HimyariteMonth {
    let nameKey: String        // Arabic source name (translation key)
    let meaningKey: String
    let startMonth: Int        // Gregorian month whose 14th begins this Himyarite month
}

enum Himyarite {
    /// In year order, starting 14 April.
    static let months: [HimyariteMonth] = [
        .init(nameKey: "ذو الثابة", meaningKey: "أول الصيف وبدء الخصب وحرث الأرض", startMonth: 4),
        .init(nameKey: "ذو المبكر", meaningKey: "بداية البذر المبكر للذرة", startMonth: 5),
        .init(nameKey: "ذو القياظ", meaningKey: "شدة الحرارة ونمو المحاصيل", startMonth: 6),
        .init(nameKey: "ذو المذراء", meaningKey: "بذر الحبوب المتأخرة وأمطار الخريف", startMonth: 7),
        .init(nameKey: "ذو الخريف", meaningKey: "نضج الزرع وجني الثمار", startMonth: 8),
        .init(nameKey: "ذو علان", meaningKey: "ظهور الحبوب والحاجة إلى المطر", startMonth: 9),
        .init(nameKey: "ذو الصراب", meaningKey: "موسم حصاد الحبوب", startMonth: 10),
        .init(nameKey: "ذو المهلة", meaningKey: "راحة الأرض بعد الحصاد", startMonth: 11),
        .init(nameKey: "ذو الآل", meaningKey: "أول حرث الشتاء واشتداد البرد", startMonth: 12),
        .init(nameKey: "ذو الدثا", meaningKey: "بداية الدفء وخروج البرد", startMonth: 1),
        .init(nameKey: "ذو الحلة", meaningKey: "اكتساء الأشجار بالأوراق", startMonth: 2),
        .init(nameKey: "ذو المعين", meaningKey: "الاستعداد لبدء الموسم الجديد", startMonth: 3),
    ]
    /// (Himyarite name, Arabic season name) for month indices 0-2, 3-5, 6-8, 9-11.
    static let seasons: [(String, String)] = [
        ("دثا", "الصيف"), ("خرف", "الخريف"), ("سعسع", "الشتاء"), ("عليم", "الربيع"),
    ]

    struct Now {
        let monthIndex: Int
        let dayInMonth: Int          // 1-based
        let seasonIndex: Int
        let seasonElapsed: Int       // days since season start (0-based count of full days)
        let seasonRemaining: Int     // days until next season
        let daysToSpring: Int
        let daysToSummer: Int
        let daysToAutumn: Int
        let daysToWinter: Int
        let year: Int                // Himyarite era year (epoch 110 BCE; year begins 14 April)
        let completedYears: Int      // full years elapsed since the epoch
        let seasonStart: Date
        let seasonEnd: Date          // last day of the season
    }

    static func now(_ date: Date = Date()) -> Now {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.startOfDay(for: date)
        let y = cal.component(.year, from: today)
        func d(_ yy: Int, _ m: Int) -> Date { cal.date(from: DateComponents(year: yy, month: m, day: 14))! }
        // month starts in year order from April of (y-1 or y)
        var starts: [(idx: Int, date: Date)] = []
        for baseYear in [y - 1, y] {
            for (i, m) in months.enumerated() {
                let yy = m.startMonth >= 4 ? baseYear : baseYear + 1
                starts.append((i, d(yy, m.startMonth)))
            }
        }
        starts.sort { $0.date < $1.date }
        let cur = starts.last { $0.date <= today } ?? starts[0]
        let dayInMonth = cal.dateComponents([.day], from: cur.date, to: today).day! + 1
        let seasonIndex = cur.idx / 3
        // season start = start of its first month in the current cycle
        let seasonFirstIdx = seasonIndex * 3
        let seasonStart = starts.last { $0.idx == seasonFirstIdx && $0.date <= today }?.date ?? cur.date
        let nextSeasonStart = cal.date(byAdding: .month, value: 3, to: seasonStart)!
        let elapsed = cal.dateComponents([.day], from: seasonStart, to: today).day!
        let remaining = cal.dateComponents([.day], from: today, to: nextSeasonStart).day!
        func daysUntil(month: Int) -> Int {
            var t = d(y, month)
            if t <= today { t = d(y + 1, month) }
            return cal.dateComponents([.day], from: today, to: t).day!
        }
        // Era epoch 110 BCE (Beeston/Jamme/Robin; 633 Himyarite = 523 CE), so the year
        // that began 14 April of Gregorian year Y is Y + 110. 26 Dec 2026 → 2136, 2135 full years.
        let baseYear = today >= d(y, 4) ? y : y - 1
        let eraYear = baseYear + 110
        return Now(monthIndex: cur.idx, dayInMonth: dayInMonth, seasonIndex: seasonIndex,
                   seasonElapsed: elapsed, seasonRemaining: remaining,
                   daysToSpring: daysUntil(month: 1), daysToSummer: daysUntil(month: 4),
                   daysToAutumn: daysUntil(month: 7), daysToWinter: daysUntil(month: 10),
                   year: eraYear, completedYears: eraYear - 1,
                   seasonStart: seasonStart,
                   seasonEnd: cal.date(byAdding: .day, value: -1, to: nextSeasonStart)!)
    }
}

struct CalendarInfo {
    var date: Date = Date()
    let weekday: String
    let hijri: String
    let gregorian: String
    let himyarite: Himyarite.Now
    let moon: MoonPhase
    let hadith: Phrase?

    static func today() -> CalendarInfo {
        let now = Date()
        let loc = Lang.locale
        let wf = DateFormatter(); wf.locale = loc; wf.dateFormat = "EEEE"
        let hf = DateFormatter(); hf.locale = loc; hf.calendar = Calendar(identifier: .islamicUmmAlQura)
        hf.dateFormat = "d MMMM yyyy"
        let gf = DateFormatter(); gf.locale = loc; gf.dateFormat = "d MMMM yyyy"
        let hadiths = Phrase.all.filter { $0.kind == .hadith && !$0.disputed }
        let doy = Calendar(identifier: .gregorian).ordinality(of: .day, in: .year, for: now) ?? 1
        return CalendarInfo(
            date: now,
            weekday: wf.string(from: now),
            hijri: hf.string(from: now) + " " + L("هـ"),
            gregorian: gf.string(from: now) + " " + L("م"),
            himyarite: Himyarite.now(now),
            moon: MoonPhase.now(),
            hadith: hadiths.isEmpty ? nil : hadiths[doy % hadiths.count]
        )
    }

    var himyariteLine: String {
        let m = Himyarite.months[himyarite.monthIndex]
        return L("{0} {1} {2}", himyarite.dayInMonth.ar, L(m.nameKey), himyarite.year.ar)
    }
    var himyariteYearsLine: String { L("مرت {0} سنة كاملة", himyarite.completedYears.ar) }
    var seasonLine: String {
        let s = Himyarite.seasons[himyarite.seasonIndex]
        return L(s.1) + " · " + L(s.0)
    }

    /// b84 (Marco was confused winter/spring): the three season systems, each
    /// labelled — Himyarite agricultural, astronomical, Yemeni agricultural
    /// landmarks (ريف اليمن: winter from 13 Sep, spring from 13 Dec, quarterly).
    struct SeasonSystem {
        let systemKey: String
        let season: String          // localized season name (+ Himyarite name)
        let start: Date
        let end: Date               // last day
        let elapsed: Int
        let remaining: Int
    }
    func seasonSystems() -> [SeasonSystem] {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.startOfDay(for: date)
        func fixed(_ starts: [(Int, Int, String)], _ systemKey: String) -> SeasonSystem {
            let y = cal.component(.year, from: today)
            var all: [(Date, String)] = []
            for yy in [y - 1, y, y + 1] {
                for (m, d, name) in starts {
                    all.append((cal.date(from: DateComponents(year: yy, month: m, day: d))!, name))
                }
            }
            all.sort { $0.0 < $1.0 }
            let i = all.lastIndex { $0.0 <= today } ?? 0
            let start = all[i].0, next = all[i + 1].0
            return SeasonSystem(systemKey: systemKey, season: L(all[i].1), start: start,
                                end: cal.date(byAdding: .day, value: -1, to: next)!,
                                elapsed: cal.dateComponents([.day], from: start, to: today).day!,
                                remaining: cal.dateComponents([.day], from: today, to: next).day!)
        }
        let him = SeasonSystem(systemKey: "الموسم الحميري الزراعي", season: seasonLine,
                               start: himyarite.seasonStart, end: himyarite.seasonEnd,
                               elapsed: himyarite.seasonElapsed, remaining: himyarite.seasonRemaining)
        let astro = fixed([(3, 21, "الربيع"), (6, 21, "الصيف"), (9, 23, "الخريف"), (12, 21, "الشتاء")],
                          "الفصل الفلكي")
        let land = fixed([(3, 13, "الصيف"), (6, 13, "الخريف"), (9, 13, "الشتاء"), (12, 13, "الربيع")],
                         "المعالم الزراعية اليمنية")
        return [him, astro, land]
    }
    func seasonDatesLine(_ s: SeasonSystem) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMMM"
        return f.string(from: s.start) + " – " + f.string(from: s.end)
    }
    /// b84 (Marco): days left to ALL FOUR Himyarite seasons + each start date.
    struct RemainingSeason { let titleKey: String; let icon: String; let days: Int; let start: Date }
    func remainingSeasons() -> [RemainingSeason] {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.startOfDay(for: date)
        let y = cal.component(.year, from: today)
        func next(_ month: Int) -> Date {
            var t = cal.date(from: DateComponents(year: y, month: month, day: 14))!
            if t <= today { t = cal.date(from: DateComponents(year: y + 1, month: month, day: 14))! }
            return t
        }
        return [
            .init(titleKey: "باقي لربيع الحميري", icon: "leaf", days: himyarite.daysToSpring, start: next(1)),
            .init(titleKey: "باقي لصيف الحميري", icon: "sun.horizon", days: himyarite.daysToSummer, start: next(4)),
            .init(titleKey: "باقي لخريف الحميري", icon: "wind", days: himyarite.daysToAutumn, start: next(7)),
            .init(titleKey: "باقي لشتاء الحميري", icon: "snowflake", days: himyarite.daysToWinter, start: next(10)),
        ]
    }
    func startDateLine(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMMM"
        return L("يبدأ {0}", f.string(from: d))
    }
}


// MARK: - Calendar screen (b75: calm editorial, no glass, no blur, no repeated boxes)

struct CalendarView: View {
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var themeStore = ThemeStore.shared
    @StateObject private var showShare = VBox<Bool>(false)
    private var info: CalendarInfo { CalendarInfo.today() }

    var body: some View {
        let i = info
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        // b78 (Marco): colours follow the app theme + light/dark, never fixed green.
        let accent = themeStore.palette.accent(dark: dark)
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // Each element on its own, modern separated sections (Marco b78)
                HStack(alignment: .top, spacing: 12) {
                    section(accent, dark, icon: "moon.stars", title: L("التاريخ الهجري")) {
                        Text(verbatim: i.hijri).font(.system(size: 19, weight: .heavy))
                            .lineLimit(2).minimumScaleFactor(0.7).multilineTextAlignment(.center)
                        weekdayPill(accent, i.weekday)
                    }
                    section(accent, dark, icon: "calendar", title: L("التاريخ الميلادي")) {
                        Text(verbatim: i.gregorian).font(.system(size: 19, weight: .heavy))
                            .lineLimit(2).minimumScaleFactor(0.7).multilineTextAlignment(.center)
                        weekdayPill(accent, i.weekday)
                    }
                }
                section(accent, dark, icon: "sun.max", title: L("التقويم اليمني القديم")) {
                    Text(verbatim: i.himyariteLine).font(.system(size: 21, weight: .heavy))
                    Text(verbatim: i.himyariteYearsLine)
                        .font(.system(size: 13.5, weight: .semibold)).opacity(0.72)
                    Text(verbatim: L(Himyarite.months[i.himyarite.monthIndex].meaningKey))
                        .font(.system(size: 13)).opacity(0.65)
                }
                if let h = i.hadith {
                    section(accent, dark, icon: "book.closed", title: L("حديث اليوم")) {
                        Text(verbatim: (h.prefix.map { $0 + " " } ?? "") + h.text)
                            .font(.custom("Amiri-Regular", size: 20)).lineSpacing(7)
                            .environment(\.layoutDirection, .rightToLeft)
                        if let t = Tr.text("p\(h.id)") {
                            ApproxNote()
                            Text(verbatim: t).font(.system(size: 14)).opacity(0.85)
                        }
                        if let src = h.source {
                            Text(verbatim: L("المصدر") + ": " + src)
                                .font(.caption.weight(.semibold)).opacity(0.7)
                        }
                    }
                }
                section(accent, dark, icon: "leaf", title: L("الفصول")) {
                    ForEach(Array(i.seasonSystems().enumerated()), id: \.offset) { idx, s in
                        if idx > 0 { Divider().opacity(0.5) }
                        VStack(spacing: 4) {
                            Text(verbatim: L(s.systemKey)).font(.system(size: 12.5, weight: .bold))
                                .foregroundStyle(accent)
                            Text(verbatim: s.season).font(.system(size: 20, weight: .heavy))
                            Text(verbatim: i.seasonDatesLine(s)).font(.system(size: 13, weight: .semibold)).opacity(0.75)
                            ProgressView(value: Double(s.elapsed),
                                         total: Double(max(1, s.elapsed + s.remaining)))
                                .tint(accent).padding(.vertical, 3)
                            HStack(spacing: 10) {
                                Text(verbatim: L("مضى من الفصل") + ": " + L("{0} يوم", s.elapsed.ar))
                                Spacer(minLength: 6)
                                Text(verbatim: L("باقي للفصل التالي") + ": " + L("{0} يوم", s.remaining.ar))
                            }
                            .font(.system(size: 12.5, weight: .semibold)).opacity(0.85)
                        }
                    }
                }
                ForEach([0, 2], id: \.self) { row in
                    HStack(alignment: .top, spacing: 12) {
                        ForEach(Array(i.remainingSeasons()[row..<(row + 2)].enumerated()), id: \.offset) { _, r in
                            statTile(accent, dark, r.icon, L(r.titleKey), r.days, sub: i.startDateLine(r.start))
                        }
                    }
                }
                section(accent, dark, icon: "moon", title: L("طور القمر")) {
                    HStack(spacing: 16) {
                        MoonPhotoView(moon: i.moon, size: 64)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(verbatim: i.moon.name).font(.headline)
                            Text(verbatim: L("الإضاءة {0}٪", i.moon.percent.ar))
                                .font(.subheadline).opacity(0.75)
                        }
                        Spacer(minLength: 0)
                    }
                }
                Button { showShare.v = true } label: {
                    Label(L("مشاركة التقويم"), systemImage: "square.and.arrow.up")
                        .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 13)
                }
                .buttonStyle(.borderedProminent)
                .tint(accent)
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 18).padding(.vertical, 18)
        }
        .background(themeStore.palette.gradient(dark: dark).ignoresSafeArea())
        .navigationTitle(L("التقويم"))
        .navigationBarTitleDisplayMode(.inline)
        .environment(\.layoutDirection, Lang.direction)
        .sheet(isPresented: $showShare.v) { CalendarShareSheet(info: i) }
    }

    private func section<C: View>(_ accent: Color, _ dark: Bool, icon: String, title: String,
                                  @ViewBuilder content: () -> C) -> some View {
        VStack(alignment: .center, spacing: 8) {
            Image(systemName: icon).font(.system(size: 19, weight: .semibold)).foregroundStyle(.white)
                .frame(width: 46, height: 46)
                .background(accent, in: Circle())
            Text(verbatim: title).font(.system(size: 13.5, weight: .bold)).foregroundStyle(accent)
                .multilineTextAlignment(.center)
            content()
        }
        .frame(maxWidth: .infinity, alignment: .center)
        .padding(16)
        .background(dark ? Color.white.opacity(0.07) : Color.white.opacity(0.72),
                    in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous)
            .strokeBorder(accent.opacity(0.18), lineWidth: 1))
    }

    private func weekdayPill(_ accent: Color, _ weekday: String) -> some View {
        HStack(spacing: 6) {
            Circle().fill(accent).frame(width: 7, height: 7)
            Text(verbatim: weekday).font(.system(size: 13, weight: .bold))
        }
        .padding(.horizontal, 12).padding(.vertical, 5)
        .background(accent.opacity(0.14), in: Capsule())
    }

    private func seasonDates(_ i: CalendarInfo) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMMM"
        return f.string(from: i.himyarite.seasonStart) + " – " + f.string(from: i.himyarite.seasonEnd)
    }

    private func statTile(_ accent: Color, _ dark: Bool, _ icon: String, _ title: String, _ days: Int,
                          sub: String? = nil) -> some View {
        section(accent, dark, icon: icon, title: title) {
            Text(verbatim: L("{0} يوم", days.ar)).font(.system(size: 19, weight: .heavy))
            if let sub {
                Text(verbatim: sub).font(.system(size: 12.5, weight: .semibold)).opacity(0.72)
            }
        }
    }
}

// MARK: - «مشاركة التقويم»: calm editorial card, image or video, 9:16 / 1:1

enum CalendarExtraKind: String, CaseIterable, Identifiable {
    case none, ayah, dhikr, hikma, poetry
    var id: String { rawValue }
    var titleKey: String {
        switch self {
        case .none: return "بدون نص إضافي"
        case .ayah: return "آية قرآنية"
        case .dhikr: return "ذكر"
        case .hikma: return "حكمة"
        case .poetry: return "شعر وتحفيز"
        }
    }
}

struct CalendarExtra {
    var text: String
    var source: String?
    var translation: String?     // approximate meaning, only when the app already has it
    var ayah: Int? = nil
}

/// b80 (Marco): share-card customization — every box show/hide, font size, Telegram line.
/// Persisted in the sheet (AppStorage) and reflected instantly in preview/image/video.
struct CalendarCardOptions: Equatable {
    var hijri = true, gregorian = true, yemeni = true, season = true
    var hadith = true, moon = true, telegram = true
    var remSpring = true, remSummer = true, remAutumn = true, remWinter = true
    var remaining: Bool { remSpring || remSummer || remAutumn || remWinter }
    func remEnabled(_ idx: Int) -> Bool { [remSpring, remSummer, remAutumn, remWinter][idx] }
    var fontScale = 1.0
}

struct CalendarCardGraphic: View {
    let info: CalendarInfo
    let aspect: StoryAspect
    var scenePoster: UIImage? = nil     // moving-background poster (image) / nil = theme gradient
    var theme: StoryTheme = .emerald
    var appColors: [Color]? = nil   // b78: default card follows the app theme
    var accent: Color? = nil        // app-theme accent (boxes/icons), else the card theme's
    var extra: CalendarExtra? = nil
    var options = CalendarCardOptions()
    var transparent = false             // video: the moving scene shows behind the text

    private var story: Bool { aspect == .story }
    /// Rows actually shown (pairs count once) — drives the fit.
    private var rowCount: Int {
        var n = 0
        if options.hijri || options.gregorian { n += 1 }
        if options.yemeni || options.season { n += 1 }
        if options.hadith && info.hadith != nil { n += 1 }
        if options.moon || options.remaining { n += 1 }
        if extra != nil { n += 1 }
        return n
    }
    /// b84 (Marco): all boxes + extra text is the densest card — the season box
    /// overlapped its progress bar because the column overflowed the fixed frame
    /// and SwiftUI compressed it. Dense cards get smaller type and tighter
    /// chrome so nothing is squeezed, clipped or overlapped.
    private var dense: Bool { rowCount >= 5 }
    private var fs: CGFloat {
        let base: CGFloat
        if story {
            base = rowCount <= 3 ? 1.02 : rowCount == 4 ? 0.90 : 0.76
        } else {
            base = rowCount <= 2 ? 0.92 : rowCount == 3 ? 0.76 : rowCount == 4 ? 0.63 : 0.52
        }
        let cap: CGFloat = story ? (rowCount <= 3 ? 1.10 : rowCount == 4 ? 0.96 : 0.82)
                                 : (rowCount <= 3 ? 0.90 : rowCount == 4 ? 0.69 : 0.56)
        return min(CGFloat(options.fontScale) * base, cap)
    }
    private var light: Bool { scenePoster == nil && appColors == nil && theme == .warmSand && !transparent }
    private var fg: Color { light ? theme.textPrimary : .white }
    private var acc: Color { accent ?? theme.accent }
    private var boxFill: Color { light ? Color.white.opacity(0.62) : Color.white.opacity(0.14) }
    private var boxStroke: Color { light ? acc.opacity(0.30) : Color.white.opacity(0.28) }

    var body: some View {
        let sz = aspect.size
        ZStack {
            if transparent {
                Color.black.opacity(0.38)
            } else if let p = scenePoster {
                Image(uiImage: p).resizable().scaledToFill()
                Color.black.opacity(0.38)
            } else if let appColors {
                LinearGradient(colors: appColors, startPoint: .topLeading, endPoint: .bottomTrailing)
                Color.black.opacity(0.22)
            } else {
                LinearGradient(colors: theme.bgColors, startPoint: .topLeading, endPoint: .bottomTrailing)
            }
            VStack(spacing: dense ? 7 : (story ? 9 : 7)) {
                // Header
                if !story && rowCount >= 5 {
                    Text(verbatim: L("التقويم") + " · " + info.weekday)
                        .font(.system(size: 17 * fs, weight: .heavy))
                        .lineLimit(1).minimumScaleFactor(0.7)
                } else {
                    VStack(spacing: 2) {
                        Text(verbatim: L("التقويم")).font(.system(size: 12 * fs, weight: .bold)).opacity(0.9)
                        Text(verbatim: info.weekday)
                            .font(.system(size: (dense && story ? 22 : story ? 26 : 20) * fs, weight: .heavy))
                            .lineLimit(1).minimumScaleFactor(0.7)
                        HStack(spacing: 6) {
                            Capsule().fill(acc.opacity(0.35)).frame(width: 34 * fs, height: 2)
                            Circle().fill(acc).frame(width: 5 * fs, height: 5 * fs)
                            Capsule().fill(acc.opacity(0.35)).frame(width: 34 * fs, height: 2)
                        }
                    }
                }
                // Hijri | Gregorian
                if options.hijri || options.gregorian {
                    HStack(alignment: .top, spacing: 9) {
                        if options.hijri {
                            box(icon: "moon.stars", title: L("التاريخ الهجري")) {
                                value(info.hijri)
                                if story && !dense { weekdayPill }
                            }
                        }
                        if options.gregorian {
                            box(icon: "calendar", title: L("التاريخ الميلادي")) {
                                value(info.gregorian)
                                if story && !dense { weekdayPill }
                            }
                        }
                    }
                }
                // Yemeni | Season
                if options.yemeni || options.season {
                    HStack(alignment: .top, spacing: 9) {
                        if options.yemeni {
                            box(icon: "sun.max", title: L("التقويم اليمني القديم")) {
                                value(info.himyariteLine)
                                if story {
                                    sub(info.himyariteYearsLine)
                                    sub(L(Himyarite.months[info.himyarite.monthIndex].meaningKey))
                                } else {
                                    sub(info.himyariteYearsLine + " · " + L(Himyarite.months[info.himyarite.monthIndex].meaningKey))
                                }
                            }
                        }
                        if options.season {
                            box(icon: "leaf", title: L("الفصول")) {
                                // b84: three labelled season systems, each two clear lines.
                                ForEach(Array(info.seasonSystems().enumerated()), id: \.offset) { idx, s in
                                    Text(verbatim: L(s.systemKey) + ": " + s.season)
                                        .font(.system(size: 10.5 * fs, weight: .heavy))
                                        .lineLimit(1).minimumScaleFactor(0.55)
                                    Text(verbatim: info.seasonDatesLine(s) + " · "
                                        + L("مضى {0} يوم · باقي {1} يوم", s.elapsed.ar, s.remaining.ar))
                                        .font(.system(size: 9.5 * fs, weight: .semibold)).opacity(0.88)
                                        .lineLimit(1).minimumScaleFactor(0.5)
                                    if idx == 0 { seasonBar.padding(.vertical, 1.5 * fs) }
                                }
                            }
                        }
                    }
                }
                // Hadith (wide)
                if options.hadith, let h = info.hadith {
                    box(icon: "book.closed", title: !story && info.hadith?.source != nil ? L("حديث اليوم") + " · " + L("المصدر") + ": " + (info.hadith?.source ?? "") : L("حديث اليوم")) {
                        Text(verbatim: (h.prefix.map { $0 + " " } ?? "") + h.text)
                            .font(.custom("Amiri-Regular", size: (dense ? 15 : story ? 17 : 14.5) * fs)).lineSpacing(5)
                            .multilineTextAlignment(.center)
                            .lineLimit(extra == nil ? (story ? 5 : 3) : (story ? 4 : 2))
                            .minimumScaleFactor(0.75)
                            .environment(\.layoutDirection, .rightToLeft)
                        if let t = Tr.text("p\(h.id)") {
                            approxNote
                            Text(verbatim: t).font(.system(size: 11 * fs)).lineLimit(2)
                                .multilineTextAlignment(.center).opacity(0.92)
                        }
                        if story, let src = h.source { sub(L("المصدر") + ": " + src) }
                    }
                }
                // Moon | Remaining summer/winter
                if options.moon || options.remaining {
                    HStack(alignment: .top, spacing: 9) {
                        if options.moon {
                            box(icon: "moon", title: L("طور القمر")) {
                                MoonPhotoView(moon: info.moon, size: (dense ? 30 : story ? 42 : 30) * fs)
                                value(info.moon.name)
                                sub(L("الإضاءة {0}٪", info.moon.percent.ar))
                            }
                        }
                        if options.remaining {
                            box(icon: "calendar.badge.clock", title: L("باقي للفصول الحميرية")) {
                                ForEach(Array(info.remainingSeasons().enumerated()), id: \.offset) { idx, r in
                                    if options.remEnabled(idx) {
                                        Text(verbatim: L(r.titleKey) + ": " + L("{0} يوم", r.days.ar)
                                            + " · " + info.startDateLine(r.start))
                                            .font(.system(size: 10.5 * fs, weight: .bold))
                                            .lineLimit(1).minimumScaleFactor(0.5)
                                    }
                                }
                            }
                        }
                    }
                }
                // Optional extra text (wide)
                if let e = extra {
                    box(icon: "sparkles", title: nil) {
                        Text(verbatim: e.text)
                            .font(.custom("Amiri-Regular", size: (dense ? 15 : story ? 17 : 14.5) * fs)).lineSpacing(5)
                            .multilineTextAlignment(.center).lineLimit(story ? 4 : 2)
                            .minimumScaleFactor(0.75)
                            .environment(\.layoutDirection, .rightToLeft)
                        if let t = e.translation {
                            approxNote
                            Text(verbatim: t).font(.system(size: 11 * fs)).lineLimit(2)
                                .multilineTextAlignment(.center).opacity(0.92)
                        }
                        if let src = e.source { sub(src) }
                    }
                }
                if options.telegram {
                    // Verified in code: NoAccounts51.telegram = https://t.me/tafaulapp
                    Group {
                        if rowCount >= 5 {
                            Text(verbatim: L("لتحميل تطبيق تفاؤل عبر Telegram") + " · t.me/tafaulapp")
                                .font(.system(size: 11.5 * fs, weight: .bold))
                                .lineLimit(1).minimumScaleFactor(0.7)
                        } else {
                            VStack(spacing: 1) {
                                Text(verbatim: L("لتحميل تطبيق تفاؤل عبر Telegram"))
                                    .font(.system(size: 11.5 * fs, weight: .bold))
                                    .lineLimit(1).minimumScaleFactor(0.8)
                                Text(verbatim: "t.me/tafaulapp")
                                    .font(.system(size: 11 * fs, weight: .semibold)).opacity(0.92)
                                    .environment(\.layoutDirection, .leftToRight)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                    .background(boxFill, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .strokeBorder(LinearGradient(colors: [acc.opacity(0.55), boxStroke],
                                                     startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1))
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, dense ? 14 : story ? 24 : 12)
            .padding(.bottom, dense ? 12 : story ? 20 : 12)
            .frame(width: sz.width, height: sz.height)
            .foregroundStyle(fg)
        }
        .frame(width: sz.width, height: sz.height)
        .clipped()
    }

    /// Fixed-height progress bar (ProgressView compressed/overlapped in the dense card).
    private var seasonBar: some View {
        let total = max(1, info.himyarite.seasonElapsed + info.himyarite.seasonRemaining)
        let frac = min(1, max(0, Double(info.himyarite.seasonElapsed) / Double(total)))
        return GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(light ? 0.35 : 0.22))
                Capsule().fill(acc).frame(width: max(6 * fs, geo.size.width * frac))
            }
        }
        .frame(height: 6 * fs)
        .environment(\.layoutDirection, .leftToRight)
    }

    private var seasonDates: String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMMM"
        return f.string(from: info.himyarite.seasonStart) + " – " + f.string(from: info.himyarite.seasonEnd)
    }

    private var weekdayPill: some View {
        HStack(spacing: 5) {
            Circle().fill(acc).frame(width: 6, height: 6)
            Text(verbatim: info.weekday).font(.system(size: 11.5 * fs, weight: .bold))
                .lineLimit(1).minimumScaleFactor(0.8)
        }
        .padding(.horizontal, 10).padding(.vertical, 4)
        .background(acc.opacity(0.22), in: Capsule())
    }

    private var approxNote: some View {
        Text(verbatim: L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"))
            .font(.system(size: 8.5 * fs, weight: .bold))
            .foregroundStyle(Color(red: 1, green: 0.62, blue: 0.55))
            .multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
    }

    private func value(_ t: String) -> some View {
        Text(verbatim: t).font(.system(size: (story ? 16.5 : 14) * fs, weight: .heavy))
            .multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.65)
    }

    private func sub(_ t: String) -> some View {
        Text(verbatim: t).font(.system(size: 11 * fs, weight: .semibold)).opacity(0.88)
            .multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.75)
    }

    private func box<C: View>(icon: String, title: String?, @ViewBuilder content: () -> C) -> some View {
        VStack(spacing: (dense ? 4 : 5) * fs) {
            HStack(spacing: 7 * fs) {
                Image(systemName: icon).font(.system(size: (story ? 13 : 11) * fs, weight: .semibold)).foregroundStyle(.white)
                    .frame(width: (story ? 27 : 22) * fs, height: (story ? 27 : 22) * fs)
                    .background(LinearGradient(colors: [acc, acc.opacity(0.65)], startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
                if let title {
                    Text(verbatim: title).font(.system(size: 12 * fs, weight: .bold))
                        .foregroundStyle(light ? acc : fg.opacity(0.92))
                        .lineLimit(1).minimumScaleFactor(0.8)
                }
            }
            content()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
        .padding(.horizontal, 10).padding(.vertical, (dense ? 6 : story ? 9 : 6) * fs)
        .background(LinearGradient(colors: [boxFill, boxFill.opacity(0.55)],
                                   startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous)
            .strokeBorder(LinearGradient(colors: [acc.opacity(0.50), boxStroke],
                                         startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1))
    }
}

struct CalendarShareSheet: View {
    let info: CalendarInfo
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var themeStore = ThemeStore.shared
    @StateObject private var themePicked = VBox<Bool>(false)
    @Environment(\.dismiss) private var dismiss
    @StateObject private var vm = StoryVideoModel()
    @StateObject private var aspect = VBox<StoryAspect>(.story)
    @StateObject private var theme = VBox<StoryTheme>(.emerald)
    @StateObject private var sceneID = VBox<String>("")          // "" = normal theme background
    @StateObject private var extraKind = VBox<CalendarExtraKind>(.none)
    @StateObject private var extraIdx = VBox<Int>(0)
    @StateObject private var saved = VBox<Bool>(false)
    @StateObject private var shareItem = VBox<ShareItem?>(nil)
    @StateObject private var previewFile = VBox<StoryShareFile?>(nil)
    @StateObject private var videoShare = VBox<StoryShareFile?>(nil)
    @StateObject private var busy = VBox<Bool>(false)
    @StateObject private var note = VBox<String?>(nil)
    // b80: card customization, saved and reflected instantly (Marco)
    @AppStorage("calcard.hijri") private var showHijri = true
    @AppStorage("calcard.gregorian") private var showGregorian = true
    @AppStorage("calcard.yemeni") private var showYemeni = true
    @AppStorage("calcard.season") private var showSeason = true
    @AppStorage("calcard.hadith") private var showHadith = true
    @AppStorage("calcard.moon") private var showMoon = true
    @AppStorage("calcard.remSpring") private var showRemSpring = true
    @AppStorage("calcard.remSummer") private var showRemSummer = true
    @AppStorage("calcard.remAutumn") private var showRemAutumn = true
    @AppStorage("calcard.remWinter") private var showRemWinter = true
    @AppStorage("calcard.telegram") private var showTelegram = true
    @AppStorage("calcard.fontScale") private var fontScale = 1.0
    @AppStorage("calcard.aspect") private var savedAspect = "story"
    @AppStorage("calcard.theme") private var savedTheme = ""
    @AppStorage("calcard.scene") private var savedScene = ""
    @AppStorage("calcard.extra") private var savedExtra = "none"
    // b84 (Marco): his own chosen ayah + reciter for the calendar card, saved.
    @AppStorage("calcard.ayah") private var savedAyah = -1
    @AppStorage("calcard.ayahTo") private var savedAyahTo = -1
    @AppStorage("calcard.reciter") private var savedReciter = ""
    @StateObject private var showAyahPicker = VBox<Bool>(false)

    private var options: CalendarCardOptions {
        CalendarCardOptions(hijri: showHijri, gregorian: showGregorian, yemeni: showYemeni,
                            season: showSeason, hadith: showHadith, moon: showMoon,
                            telegram: showTelegram, remSpring: showRemSpring, remSummer: showRemSummer,
                            remAutumn: showRemAutumn, remWinter: showRemWinter, fontScale: fontScale)
    }
    private var cardAccent: Color {
        themePicked.v && sceneID.v.isEmpty ? theme.v.accent
            : themeStore.palette.accent(dark: true)
    }

    private var previewKey: String {
        [aspect.v.rawValue, theme.v.rawValue, sceneID.v, extraKind.v.rawValue,
         String(extraIdx.v), String(showHijri), String(showGregorian), String(showYemeni),
         String(showSeason), String(showHadith), String(showMoon), String(showRemSpring),
         String(showRemSummer), String(showRemAutumn), String(showRemWinter),
         String(showTelegram), String(fontScale), String(savedAyah), String(savedAyahTo), savedReciter].joined(separator: "|")
    }
    private var scene: TsbMedia.Bg? { vm.list.first { $0.id == sceneID.v } }
    private var poster: UIImage? { scene.flatMap { vm.poster($0) } }

    /// Marco's chosen ayah (saved), else his last-read ayah.
    private var chosenAyah: Int {
        savedAyah >= 0 && savedAyah < MushafMeta.total ? savedAyah : (MushafMarks.shared.last ?? 0)
    }
    /// Marco's chosen reciter for this card (saved; app reciters only, no Mossad),
    /// else the story studio's reciter.
    private var chosenReciterID: String {
        Recite.allReciters.contains { $0.id == savedReciter } ? savedReciter
            : Recite.reciter(for: vm.reciterID).id
    }
    /// b94 (Marco): several ayat in the calendar video too, like the story studio
    /// and Android — from the chosen ayah to «إلى آية» in the same surah (max 10),
    /// each ayah fading out as the next begins, recitation one continuous piece.
    private var ayahRange: [Int] {
        let g = chosenAyah
        let (surah, _) = MushafData.shared.locate(g)
        let surahEnd = MushafData.shared.surahRange(surah).last ?? g
        let to = savedAyahTo >= g && savedAyahTo <= surahEnd ? savedAyahTo : g
        return Array(g...min(to, g + 9))
    }
    private var ayahRangeOptions: [Int] {
        let g = chosenAyah
        let (surah, _) = MushafData.shared.locate(g)
        let surahEnd = MushafData.shared.surahRange(surah).last ?? g
        return Array(g...min(surahEnd, g + 9))
    }
    private func extraAyah(_ g: Int) -> CalendarExtra {
        let p = StoryCardPayload.fromAyah(g)
        let (s, a) = MushafData.shared.locate(g)
        let tr = QuranMeaning.file?.langs[Lang.current.rawValue]?.ayat["\(s):\(a)"]?.t
        return CalendarExtra(text: p.text, source: p.reference,
                             translation: Tr.enabled ? tr : nil, ayah: g)
    }
    private var extra: CalendarExtra? {
        switch extraKind.v {
        case .none: return nil
        case .ayah:
            return extraAyah(chosenAyah)
        case .dhikr, .hikma, .poetry:
            let pool: [Phrase]
            switch extraKind.v {
            case .dhikr: pool = Phrase.all.filter { $0.kind == .dhikr || $0.kind == .dua }
            case .hikma: pool = Phrase.all.filter { $0.category == .hikma }
            default: pool = Phrase.all.filter { $0.kind == .verse }
            }
            guard !pool.isEmpty else { return nil }
            let p = pool[abs(extraIdx.v) % pool.count]
            return CalendarExtra(text: p.text, source: p.sourceLine,
                                 translation: Tr.text("p\(p.id)"))
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    HStack(spacing: 4) {
                        ForEach(StoryAspect.allCases) { a in
                            let sel = aspect.v == a
                            Button { aspect.v = a; savedAspect = a.rawValue; saved.v = false } label: {
                                Text(verbatim: L(a.labelKey))
                                    .font(.system(size: 13, weight: sel ? .bold : .medium))
                                    .frame(maxWidth: .infinity).padding(.vertical, 7)
                                    .foregroundStyle(sel ? Color.white : Color.primary)
                                    .background(sel ? themeStore.palette.accent(dark: scheme == .dark) : Color.clear,
                                                in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(4)
                    .background(Color.primary.opacity(0.08), in: RoundedRectangle(cornerRadius: 13, style: .continuous))

                    // Preview
                    let k: CGFloat = aspect.v == .story ? 0.52 : 0.72
                    // b83 (Marco): clean redraw — identity per state, animations off,
                    // no shadow/compositing leftovers stacking old and new previews.
                    CalendarCardGraphic(info: info, aspect: aspect.v, scenePoster: poster,
                                        theme: theme.v, appColors: themePicked.v ? nil : themeStore.palette.colors(dark: true), accent: cardAccent, extra: extra, options: options)
                        .scaleEffect(k)
                        .frame(width: aspect.v.size.width * k, height: aspect.v.size.height * k)
                        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .id(previewKey)
                        .transaction { $0.animation = nil }

                    // Backgrounds: the app's normal themes + its moving-background library
                    Text(verbatim: L("الخلفية")).font(.subheadline.weight(.bold))
                        .frame(maxWidth: .infinity, alignment: .leading)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(StoryTheme.allCases.filter { $0 != .video }) { th in
                                let sel = sceneID.v.isEmpty && theme.v == th
                                Button { theme.v = th; themePicked.v = true; sceneID.v = ""; savedTheme = th.rawValue; savedScene = ""; saved.v = false } label: {
                                    VStack(spacing: 5) {
                                        Circle().fill(LinearGradient(colors: [th.bgColors[0], th.bgColors[1], th.accent],
                                                                     startPoint: .topLeading, endPoint: .bottomTrailing))
                                            .frame(width: 30, height: 30)
                                        Text(verbatim: L(th.titleKey)).font(.system(size: 10.5, weight: sel ? .bold : .medium))
                                            .foregroundStyle(Color.primary).lineLimit(1)
                                    }
                                    .padding(8)
                                    .background(sel ? Color.primary.opacity(0.12) : Color.primary.opacity(0.05),
                                                in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                }
                                .buttonStyle(.plain)
                            }
                            ForEach(vm.list, id: \.id) { b in
                                let sel = sceneID.v == b.id
                                Button {
                                    sceneID.v = b.id; savedScene = b.id; saved.v = false
                                    if !TsbMedia.ready(b) { vm.pick(b); note.v = L("جارٍ تحميل الخلفية المتحركة…") }
                                } label: {
                                    VStack(spacing: 5) {
                                        ZStack {
                                            Color.black
                                            if let img = vm.poster(b) { Image(uiImage: img).resizable().scaledToFill() }
                                        }
                                        .frame(width: 34, height: 52)
                                        .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                                        Text(verbatim: b.title).font(.system(size: 10.5, weight: sel ? .bold : .medium))
                                            .foregroundStyle(Color.primary).lineLimit(1).frame(width: 58)
                                    }
                                    .padding(8)
                                    .background(sel ? Color.primary.opacity(0.12) : Color.primary.opacity(0.05),
                                                in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 2)
                    }

                    // One optional extra text only
                    Text(verbatim: L("نص إضافي واحد (اختياري)")).font(.subheadline.weight(.bold))
                        .frame(maxWidth: .infinity, alignment: .leading)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(CalendarExtraKind.allCases) { kd in
                                let sel = extraKind.v == kd
                                Button { extraKind.v = kd; extraIdx.v = 0; savedExtra = kd.rawValue; saved.v = false } label: {
                                    Text(verbatim: L(kd.titleKey))
                                        .font(.system(size: 12.5, weight: sel ? .bold : .medium))
                                        .padding(.horizontal, 12).padding(.vertical, 8)
                                        .foregroundStyle(sel ? Color.white : Color.primary)
                                        .background(sel ? themeStore.palette.accent(dark: scheme == .dark) : Color.primary.opacity(0.06),
                                                    in: Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                            if extraKind.v != .none && extraKind.v != .ayah {
                                Button { extraIdx.v += 1; saved.v = false } label: {
                                    Label(L("تغيير النص"), systemImage: "arrow.triangle.2.circlepath")
                                        .font(.system(size: 12.5, weight: .semibold))
                                        .padding(.horizontal, 12).padding(.vertical, 8)
                                }
                                .buttonStyle(.bordered)
                            }
                        }
                        .padding(.horizontal, 2)
                    }
                    if extraKind.v == .ayah {
                        // b84 (Marco): pick the ayah himself (search surah / number / text)
                        // and the reciter himself; both saved, recitation in the video.
                        Button { showAyahPicker.v = true } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "magnifyingglass")
                                Text(verbatim: L("الآية المختارة") + ": " + Mushaf.place(chosenAyah))
                                    .font(.subheadline.weight(.semibold)).lineLimit(1)
                                Spacer()
                                Image(systemName: "chevron.up.chevron.down").font(.system(size: 11, weight: .bold))
                            }
                            .foregroundStyle(themeStore.palette.accent(dark: scheme == .dark))
                            .padding(.horizontal, 12).padding(.vertical, 10)
                            .background(themeStore.palette.accent(dark: scheme == .dark).opacity(0.12),
                                        in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                        Menu {
                            ForEach(Recite.allReciters) { r in
                                Button { savedReciter = r.id; saved.v = false } label: {
                                    if r.id == chosenReciterID { Label(r.nameAr, systemImage: "checkmark") }
                                    else { Text(verbatim: r.nameAr) }
                                }
                            }
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "mic")
                                Text(verbatim: L("القارئ المختار") + ": " + Recite.reciter(for: chosenReciterID).nameAr)
                                    .font(.subheadline.weight(.semibold)).lineLimit(1)
                                Spacer()
                                Image(systemName: "chevron.up.chevron.down").font(.system(size: 11, weight: .bold))
                            }
                            .foregroundStyle(themeStore.palette.accent(dark: scheme == .dark))
                            .padding(.horizontal, 12).padding(.vertical, 10)
                            .background(themeStore.palette.accent(dark: scheme == .dark).opacity(0.12),
                                        in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        Menu {
                            ForEach(ayahRangeOptions, id: \.self) { g in
                                Button { savedAyahTo = g; saved.v = false } label: {
                                    if g == ayahRange.last { Label(Mushaf.place(g), systemImage: "checkmark") }
                                    else { Text(verbatim: Mushaf.place(g)) }
                                }
                            }
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "list.number")
                                Text(verbatim: L("عدة آيات في ستوري واحد") + ": " + Mushaf.place(ayahRange.last ?? chosenAyah))
                                    .font(.subheadline.weight(.semibold)).lineLimit(1)
                                Spacer()
                                Image(systemName: "chevron.up.chevron.down").font(.system(size: 11, weight: .bold))
                            }
                            .foregroundStyle(themeStore.palette.accent(dark: scheme == .dark))
                            .padding(.horizontal, 12).padding(.vertical, 10)
                            .background(themeStore.palette.accent(dark: scheme == .dark).opacity(0.12),
                                        in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        Toggle(L("صدى صوت القارئ"), isOn: $vm.echo)
                            .font(.subheadline.weight(.semibold))
                        Text(verbatim: L("في الفيديو تُتلى الآية بصوت القارئ المختار."))
                            .font(.caption).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if let n = note.v {
                        Text(verbatim: n).font(.caption).foregroundStyle(.orange)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }

                    // b80: customize every box (saved, instant preview)
                    Text(verbatim: L("تخصيص البطاقة")).font(.subheadline.weight(.bold))
                        .frame(maxWidth: .infinity, alignment: .leading)
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        Toggle(L("التاريخ الهجري"), isOn: $showHijri)
                        Toggle(L("التاريخ الميلادي"), isOn: $showGregorian)
                        Toggle(L("التقويم اليمني القديم"), isOn: $showYemeni)
                        Toggle(L("الفصول"), isOn: $showSeason)
                        Toggle(L("حديث اليوم"), isOn: $showHadith)
                        Toggle(L("طور القمر"), isOn: $showMoon)
                        Toggle(L("باقي لربيع الحميري"), isOn: $showRemSpring)
                        Toggle(L("باقي لصيف الحميري"), isOn: $showRemSummer)
                        Toggle(L("باقي لخريف الحميري"), isOn: $showRemAutumn)
                        Toggle(L("باقي لشتاء الحميري"), isOn: $showRemWinter)
                        Toggle(L("سطر Telegram"), isOn: $showTelegram)
                    }
                    .font(.system(size: 13, weight: .semibold))
                    .tint(themeStore.palette.accent(dark: scheme == .dark))
                    HStack(spacing: 10) {
                        Text(verbatim: L("حجم الخط")).font(.system(size: 13, weight: .semibold))
                        Slider(value: $fontScale, in: 0.85...1.2, step: 0.05)
                        Text(verbatim: "\(Int(fontScale * 100))٪").font(.system(size: 12, weight: .bold))
                            .frame(width: 44)
                    }
                    .tint(themeStore.palette.accent(dark: scheme == .dark))

                    HStack(spacing: 10) {
                        Button {
                            if let img = renderImage() {
                                PhotoSaver.saveImage(img) { ok, msg in saved.v = ok; note.v = msg }
                            }
                        } label: {
                            Label(saved.v ? L("تم الحفظ") : L("حفظ الصورة"), systemImage: saved.v ? "checkmark" : "square.and.arrow.down")
                                .font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                        }
                        .buttonStyle(.bordered)
                        Button {
                            if let img = renderImage() { shareItem.v = ShareItem(items: [img]) }
                        } label: {
                            Label(L("مشاركة الصورة"), systemImage: "square.and.arrow.up")
                                .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(themeStore.palette.accent(dark: scheme == .dark))
                    }
                    Button {
                        Task { await makeVideo() }
                    } label: {
                        Label(busy.v ? L("جارٍ تجهيز الفيديو…") : L("معاينة الفيديو النهائي"), systemImage: "play.rectangle.fill")
                            .font(.subheadline.weight(.bold)).frame(maxWidth: .infinity).padding(.vertical, 12)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(themeStore.palette.accent(dark: scheme == .dark))
                    .disabled(busy.v)
                }
                .padding(16)
                .transaction { $0.animation = nil }
            }
            .navigationTitle(L("مشاركة التقويم"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
        .onAppear {
            vm.loadScenes()
            aspect.v = StoryAspect(rawValue: savedAspect) ?? .story
            if let th = StoryTheme(rawValue: savedTheme) { theme.v = th; themePicked.v = true }
            sceneID.v = savedScene
            extraKind.v = CalendarExtraKind(rawValue: savedExtra) ?? .none
        }
        .sheet(isPresented: Binding(get: { showAyahPicker.v }, set: { showAyahPicker.v = $0 })) {
            CalendarAyahPicker(current: chosenAyah) { g in savedAyah = g; saved.v = false }
        }
        .sheet(item: $shareItem.v) { item in ShareHubSheet(items: item.items) }
        .sheet(item: $previewFile.v) { f in
            StoryVideoPlayerSheet(url: f.url,
                                  onSave: { PhotoSaver.saveVideo(f.url) { ok, msg in saved.v = ok; note.v = msg } },
                                  onShare: { previewFile.v = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { videoShare.v = StoryShareFile(url: f.url) } },
                                  saved: saved.v)
        }
        .sheet(item: $videoShare.v) { f in
            ActivityView(items: [f.url]).presentationDetents([.medium, .large]).ignoresSafeArea()
        }
    }

    @MainActor private func renderImage() -> UIImage? {
        let r = ImageRenderer(content: CalendarCardGraphic(info: info, aspect: aspect.v,
                                                           scenePoster: poster, theme: theme.v, appColors: themePicked.v ? nil : themeStore.palette.colors(dark: true), accent: cardAccent, extra: extra, options: options))
        r.scale = 3
        return r.uiImage
    }

    private func makeVideo() async {
        await MainActor.run { busy.v = true; note.v = nil }
        defer { Task { @MainActor in busy.v = false } }
        let sh: TsbMedia.Shown? = await MainActor.run {
            if let b = scene, TsbMedia.ready(b) { return TsbMedia.shown(b) }
            return vm.shown
        }
        guard let sh, FileManager.default.fileExists(atPath: sh.video.path) else {
            await MainActor.run { note.v = L("الخلفية غير محمّلة بعد. اختر خلفية وانتظر اكتمال تحميلها.") }
            return
        }
        // Ayah extra (b94): several ayat, one segment each. The exporter joins the
        // silence-trimmed recitations back to back with no gap, so the reciter is
        // never cut, and fades each card out/in centred on the audio boundary.
        let renderW: CGFloat = 1080
        var segments: [StoryVideoExporter.Segment] = []
        var frameOverlay: UIImage? = nil
        if extraKind.v == .ayah {
            for g in ayahRange {
                let (s, a) = MushafData.shared.locate(g)
                guard let recURL = await StoryAyahAudio.ensure(s, a, rid: chosenReciterID) else {
                    await MainActor.run { note.v = L("تعذّر تحميل تلاوة الآية. تحقق من الاتصال وأعد المحاولة.") }
                    return
                }
                let card: UIImage? = await MainActor.run {
                    let r = ImageRenderer(content: CalendarCardGraphic(
                        info: info, aspect: aspect.v, scenePoster: nil, theme: theme.v, appColors: themePicked.v ? nil : themeStore.palette.colors(dark: true), accent: cardAccent, extra: extraAyah(g), options: options,
                        transparent: !sceneID.v.isEmpty))
                    r.scale = renderW / 360
                    return r.uiImage
                }
                guard let card else { return }
                segments.append(.init(overlay: card, tafsirOverlay: nil, recitation: recURL,
                                      autoSeconds: 8, manualSeconds: nil))
            }
        } else {
            let frame: UIImage? = await MainActor.run {
                let r = ImageRenderer(content: CalendarCardGraphic(
                    info: info, aspect: aspect.v, scenePoster: nil, theme: theme.v, appColors: themePicked.v ? nil : themeStore.palette.colors(dark: true), accent: cardAccent, extra: extra, options: options,
                    transparent: !sceneID.v.isEmpty))
                r.scale = renderW / 360
                return r.uiImage
            }
            guard let frame else { return }
            frameOverlay = frame
            let clear = UIGraphicsImageRenderer(size: CGSize(width: 8, height: 8)).image { _ in }
            segments = [.init(overlay: clear, tafsirOverlay: nil, recitation: nil,
                              autoSeconds: 8, manualSeconds: nil)]
        }
        let input = StoryVideoExporter.Input(
            sceneVideo: sh.video, ambient: nil, ambientVol: 0,
            recitationVol: Float(vm.recVol), echo: vm.echo,
            segments: segments,
            frameOverlay: frameOverlay,
            size: CGSize(width: renderW, height: aspect.v == .story ? renderW * 16 / 9 : renderW),
            preset: AVAssetExportPresetHighestQuality)
        do {
            let url = try await StoryVideoExporter.export(input) { _ in }
            await MainActor.run { previewFile.v = StoryShareFile(url: url) }
        } catch {
            await MainActor.run { note.v = L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") }
        }
    }
}

/// b84 (Marco): choose the calendar card's ayah himself — search by surah name,
/// ayah number (e.g. «البقرة 255» or «2:255») or ayah text; browse surahs when empty.
/// Lazy rows only; search runs off the main thread like the Mushaf search.
struct CalendarAyahPicker: View {
    let current: Int
    let onPick: (Int) -> Void
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var themeStore = ThemeStore.shared
    @StateObject private var query = VBox<String>("")
    @StateObject private var results = VBox<[Int]>([])
    @StateObject private var searching = VBox<Bool>(false)

    var body: some View {
        NavigationStack {
            List {
                if query.v.trimmingCharacters(in: .whitespaces).isEmpty {
                    Section {
                        ayahRow(current)
                    } header: { Text(verbatim: L("الآية المختارة")) }
                    Section {
                        ForEach(Array(MushafMeta.surahs.enumerated()), id: \.offset) { idx, s in
                            Button { query.v = s.name } label: {
                                HStack {
                                    Text(verbatim: "\(idx + 1)").font(.caption.weight(.bold))
                                        .foregroundStyle(.secondary).frame(width: 34)
                                    Text(verbatim: L("سورة {0}", Mushaf.surahName(idx + 1)))
                                        .foregroundStyle(Color.primary)
                                    Spacer()
                                    Text(verbatim: L("آياتها {0}", s.ayas.ar))
                                        .font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    } header: { Text(verbatim: L("ابحث بالسورة أو رقم الآية أو نصها")) }
                } else if searching.v && results.v.isEmpty {
                    HStack { Spacer(); ProgressView(); Spacer() }
                } else if results.v.isEmpty {
                    Text(verbatim: L("لا توجد نتائج")).foregroundStyle(.secondary)
                } else {
                    ForEach(results.v.prefix(200), id: \.self) { g in ayahRow(g) }
                }
            }
            .listStyle(.plain)
            .searchable(text: Binding(get: { query.v }, set: { query.v = $0 }),
                        prompt: Text(L("ابحث بالسورة أو رقم الآية أو نصها")))
            .task(id: query.v) {
                let q = query.v
                guard !q.trimmingCharacters(in: .whitespaces).isEmpty else { results.v = []; return }
                try? await Task.sleep(nanoseconds: 250_000_000)
                if Task.isCancelled { return }
                searching.v = true
                let r = await Task.detached(priority: .userInitiated) { Self.search(q) }.value
                if !Task.isCancelled { results.v = r; searching.v = false }
            }
            .navigationTitle(L("اختر آية"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
        .onAppear { Task.detached(priority: .userInitiated) { MushafData.shared.load() } }
    }

    private func ayahRow(_ g: Int) -> some View {
        Button { onPick(g); dismiss() } label: {
            VStack(alignment: .leading, spacing: 5) {
                HStack {
                    Text(verbatim: Mushaf.place(g)).font(.caption.weight(.bold))
                        .foregroundStyle(themeStore.palette.accent(dark: false))
                    if g == current { Image(systemName: "checkmark").font(.caption.weight(.bold)) }
                }
                if g < MushafData.shared.ayat.count {
                    Text(verbatim: MushafData.shared.ayat[g])
                        .font(.custom("Amiri-Regular", size: 16)).lineLimit(2)
                        .foregroundStyle(Color.primary)
                        .environment(\.layoutDirection, .rightToLeft)
                }
            }
            .padding(.vertical, 3)
        }
    }

    /// Surah-name, «surah ayah» / «2:255», ayah-number and full-text matches.
    static func search(_ q: String) -> [Int] {
        MushafData.shared.load()
        let digits: [Character: Character] = ["٠":"0","١":"1","٢":"2","٣":"3","٤":"4","٥":"5","٦":"6","٧":"7","٨":"8","٩":"9"]
        let ascii = String(q.map { digits[$0] ?? $0 })
        let numbers = ascii.split(whereSeparator: { !$0.isNumber }).compactMap { Int($0) }
        let letters = ascii.filter { !$0.isNumber && $0 != ":" }
            .trimmingCharacters(in: .whitespaces)
        let nq = MushafSearch.norm(letters)
        var surahHits: [Int] = []
        if nq.count >= 2 {
            for (i, s) in MushafMeta.surahs.enumerated() {
                let name = MushafSearch.norm(s.name)
                if name.contains(nq) || s.tname.lowercased().contains(letters.lowercased()) {
                    surahHits.append(i + 1)
                }
            }
        }
        var out: [Int] = []
        func add(_ g: Int) { if g >= 0, g < MushafMeta.total, !out.contains(g) { out.append(g) } }
        if numbers.count >= 2, (1...114).contains(numbers[0]),
           numbers[1] >= 1, numbers[1] <= MushafMeta.surahs[numbers[0] - 1].ayas {
            add(MushafData.shared.global(numbers[0], numbers[1]))
        }
        if numbers.count == 1, let s = surahHits.first,
           numbers[0] >= 1, numbers[0] <= MushafMeta.surahs[s - 1].ayas {
            add(MushafData.shared.global(s, numbers[0]))
        }
        if numbers.count == 1, surahHits.isEmpty, numbers[0] >= 1 {
            for (i, s) in MushafMeta.surahs.enumerated() where s.ayas >= numbers[0] {
                add(MushafData.shared.global(i + 1, numbers[0]))
                if out.count >= 40 { break }
            }
        }
        for s in surahHits.prefix(2) {
            for g in MushafData.shared.surahRange(s) { add(g) }
        }
        if letters.count >= 2 {
            for g in MushafSearch.search(letters).prefix(80) { add(g) }
        }
        return out
    }
}
