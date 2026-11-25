
import WidgetKit
import SwiftUI

// MARK: - v4.7: «القادم والماضي» (Next & Previous) — his reference widget (Oct 24, 9:34 PM) + the family he asked for at 9:42 PM
//
// Small = the reference: city + the next prayer's icon, NEXT prayer + time + live countdown, PREVIOUS prayer + live count-up.
// Medium = previous | next side by side + a live progress bar between them. Large = Hijri + Gregorian dates, the next prayer
// with its countdown, «مضى على» the previous one, the bar, and the six times (sunrise included) with the next highlighted.
// Lock screen (rectangular + inline) on the «غروب» kind. Colours = separate widget kinds (no AppIntent configuration on this
// toolchain): غروب, فجر, صحراء, ليل, نعناع, حسب ثيم التطبيق. Options (app → «تصميم الويدجت» → «القادم والماضي», shared key
// "np.opts"): seconds, the previous-prayer row, the iqama countdown. The countdown turns the theme's alert colour in the last
// 10 minutes. A timeline entry at every adhan, iqama and 10-minutes-before; every minute when seconds are off.

enum NPTheme: String, CaseIterable {
    case sunset, dawn, desert, night, mint, app

    var title: String {
        switch self {
        case .sunset: return L("غروب")
        case .dawn: return L("فجر")
        case .desert: return L("صحراء")
        case .night: return L("ليل")
        case .mint: return L("نعناع")
        case .app: return L("حسب ثيم التطبيق")
        }
    }
    private static func rgb(_ h: UInt32) -> Color { Color(red: Double((h >> 16) & 0xFF) / 255, green: Double((h >> 8) & 0xFF) / 255, blue: Double(h & 0xFF) / 255) }

    @ViewBuilder var background: some View {
        switch self {
        case .app:
            SharedSettings.palette.gradient(dark: true, category: .hikma)
        case .night:
            ZStack {
                LinearGradient(colors: [NPTheme.rgb(0x07070D), NPTheme.rgb(0x11111D), NPTheme.rgb(0x1A1730)], startPoint: UnitPoint(x: 1, y: 0), endPoint: UnitPoint(x: 0, y: 1))
                RadialGradient(colors: [NPTheme.rgb(0x6A55C8).opacity(0.38), .clear], center: UnitPoint(x: 0.85, y: 0.05), startRadius: 0, endRadius: 260)
            }
        default:
            LinearGradient(colors: stops, startPoint: UnitPoint(x: 1, y: 0), endPoint: UnitPoint(x: 0, y: 1))
        }
    }
    private var stops: [Color] {
        switch self {
        case .dawn: return [0x1C8C8C, 0x12506A, 0x0E2340].map(NPTheme.rgb).reversed()
        case .desert: return [0xF7E9CC, 0xEBD09B, 0xD6A452].map(NPTheme.rgb)
        case .mint: return [0xBEEEDB, 0xE3F7EF, 0xFFFFFF].map(NPTheme.rgb)
        default: return [0xCC5C87, 0x854F82, 0x403878].map(NPTheme.rgb)
        }
    }
    var ink: Color {
        switch self {
        case .desert: return NPTheme.rgb(0x3A2810)
        case .mint: return NPTheme.rgb(0x0F3B2E)
        default: return .white
        }
    }
    var alert: Color {
        switch self {
        case .dawn: return NPTheme.rgb(0xFFC46B)
        case .desert: return NPTheme.rgb(0xB3401A)
        case .night: return NPTheme.rgb(0xF5C66B)
        case .mint: return NPTheme.rgb(0xD1495B)
        case .app: return SharedSettings.palette.accent(dark: true)
        case .sunset: return NPTheme.rgb(0xFFD27A)
        }
    }
    var fill: Color {
        switch self {
        case .dawn: return NPTheme.rgb(0x8FE3D6)
        case .desert: return NPTheme.rgb(0xA8701E)
        case .night: return NPTheme.rgb(0xB9A8FF)
        case .mint: return NPTheme.rgb(0x1F9E78)
        case .app: return SharedSettings.palette.accent(dark: true)
        case .sunset: return NPTheme.rgb(0xFFC2D6)
        }
    }
}

struct NextPrevSnap {
    let place: String
    let next: Prayer
    let nextTime: Date
    let prev: Prayer?
    let prevTime: Date?
    let after: (prayer: Prayer, time: Date)?
    let iqama: (prayer: Prayer, time: Date)?
    let times: PrayerTimes?
    let tz: TimeZone
    let opts: NPOptions

    static func at(_ date: Date, location l: SavedLocation, opts: NPOptions = .stored) -> NextPrevSnap? {
        let m = WidgetPrayerConfig.method, mh = WidgetPrayerConfig.madhab
        let times: (Date) -> PrayerTimes? = { PrayerSchedule.times(for: $0, location: l, method: m, madhab: mh) }
        guard let n = PrayerCounter.next(after: date, timeZone: l.timeZone, times: times) else { return nil }
        let pv = PrayerCounter.previous(before: date, timeZone: l.timeZone, times: times)
        let af = PrayerCounter.next(after: n.time, timeZone: l.timeZone, times: times)
        var iq: (prayer: Prayer, time: Date)? = nil
        if opts.iqama {
            let o = IqamaOffsets.stored
            if case .iqama(let p, _, let i)? = PrayerCounter.phase(now: date, previous: pv, next: n, minutes: { IqamaOffsets.minutes($0, o) }) { iq = (p, i) }
        }
        return NextPrevSnap(place: L(l.name), next: n.prayer, nextTime: n.time, prev: pv?.prayer, prevTime: pv?.time,
                            after: af.map { ($0.prayer, $0.time) }, iqama: iq, times: times(n.time), tz: l.timeZone, opts: opts)
    }
    /// The next moment this snapshot changes on its own (iqama time, 10 minutes before the adhan, the adhan).
    func end(after t: Date) -> Date {
        var e = nextTime
        if let i = iqama?.time, i > t { e = min(e, i) }
        let hot = nextTime.addingTimeInterval(-600)
        if hot > t { e = min(e, hot) }
        return e
    }
    var timeText: String { PrayerSchedule.timeString(nextTime, tz: tz) }
    func time(_ d: Date) -> String { PrayerSchedule.timeString(d, tz: tz) }
}

struct NextPrevEntry: TimelineEntry {
    let date: Date
    let snap: NextPrevSnap?
    var hot: Bool { snap.map { $0.nextTime.timeIntervalSince(date) <= 600 } ?? false }
}

struct NextPrevProvider: TimelineProvider {
    func placeholder(in context: Context) -> NextPrevEntry { NextPrevEntry(date: Date(), snap: NextPrevSnap.at(Date(), location: .riyadh, opts: NPOptions())) }
    func getSnapshot(in context: Context, completion: @escaping (NextPrevEntry) -> Void) {
        completion(NextPrevEntry(date: Date(), snap: NextPrevSnap.at(Date(), location: WidgetPrayerConfig.location())))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<NextPrevEntry>) -> Void) {
        let loc = WidgetPrayerConfig.location()
        let opts = NPOptions.stored
        var entries: [NextPrevEntry] = []
        let now = Date()
        var t = now
        if opts.seconds {
            for _ in 0..<30 {          // adhan, iqama and 10-minutes-before boundaries (≈ 2 days)
                guard let s = NextPrevSnap.at(t, location: loc, opts: opts) else { break }
                entries.append(NextPrevEntry(date: t, snap: s))
                t = max(s.end(after: t), t.addingTimeInterval(1)).addingTimeInterval(1)
            }
        } else {
            // h:mm drawn as text → an entry every minute for 6 hours (plus the boundaries inside them)
            var cur = NextPrevSnap.at(t, location: loc, opts: opts)
            var nextChange = cur?.end(after: t) ?? t
            var minute = Date(timeIntervalSince1970: (floor(now.timeIntervalSince1970 / 60) + 1) * 60)
            if let c = cur { entries.append(NextPrevEntry(date: t, snap: c)) }
            let stop = now.addingTimeInterval(6 * 3600)
            while minute < stop, cur != nil {
                if minute >= nextChange {
                    let b = nextChange.addingTimeInterval(1)
                    cur = NextPrevSnap.at(b, location: loc, opts: opts)
                    if let c = cur { entries.append(NextPrevEntry(date: b, snap: c)); nextChange = c.end(after: b) }
                    if b >= minute { minute = Date(timeIntervalSince1970: (floor(b.timeIntervalSince1970 / 60) + 1) * 60); continue }
                }
                if let c = cur { entries.append(NextPrevEntry(date: minute, snap: c)) }
                minute = minute.addingTimeInterval(60)
            }
        }
        if entries.isEmpty { entries = [NextPrevEntry(date: now, snap: nil)] }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct NextPrevView: View {
    @Environment(\.widgetFamily) private var family
    let entry: NextPrevEntry
    let theme: NPTheme

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .environment(\.locale, Lang.locale)
            .widgetURL(URL(string: "tafaul://prayer"))
    }

    @ViewBuilder private var content: some View {
        if let s = entry.snap {
            switch family {
            case .accessoryInline:
                inline(s).widgetBackground16 { Color.clear }
            case .accessoryRectangular:
                rect(s).widgetBackground16 { Color.clear }
            case .systemMedium:
                medium(s).foregroundColor(theme.ink).widgetBackground16 { theme.background }
            case .systemLarge:
                large(s).foregroundColor(theme.ink).widgetBackground16 { theme.background }
            default:
                small(s).foregroundColor(theme.ink).widgetBackground16 { theme.background }
            }
        } else {
            VStack(spacing: 6) {
                Image(systemName: "clock.fill").font(.system(size: 22, weight: .semibold))
                Text(L("افتح تفاؤل")).font(.system(size: 15, weight: .bold))
            }
            .foregroundColor(theme.ink)
            .widgetBackground16 { theme.background }
        }
    }

    // MARK: timers (live with seconds, or h:mm text redrawn every minute)

    @ViewBuilder private func down(_ to: Date, _ s: NextPrevSnap, size: CGFloat, align: TextAlignment = .leading) -> some View {
        if s.opts.seconds {
            Text(to, style: .timer).font(.system(size: size, weight: .heavy)).monospacedDigit()
                .multilineTextAlignment(align).lineLimit(1).minimumScaleFactor(0.6)
        } else {
            Text(verbatim: PrayerCounter.hoursMinutes(to.timeIntervalSince(entry.date), locale: Lang.locale))
                .font(.system(size: size, weight: .heavy)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
        }
    }
    @ViewBuilder private func up(_ from: Date, _ s: NextPrevSnap, size: CGFloat, align: TextAlignment = .trailing) -> some View {
        if s.opts.seconds {
            Text(from, style: .timer).font(.system(size: size, weight: .bold)).monospacedDigit()
                .multilineTextAlignment(align).lineLimit(1).minimumScaleFactor(0.7)
        } else {
            Text(verbatim: PrayerCounter.hoursMinutes(entry.date.timeIntervalSince(from), locale: Lang.locale))
                .font(.system(size: size, weight: .bold)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7)
        }
    }
    private func cdColor(_ s: NextPrevSnap) -> Color { entry.hot ? theme.alert : theme.ink }

    @ViewBuilder private func bar(_ s: NextPrevSnap) -> some View {
        if let pt = s.prevTime, pt < s.nextTime {
            ProgressView(timerInterval: pt...s.nextTime, countsDown: false, label: { EmptyView() }, currentValueLabel: { EmptyView() })
                .progressViewStyle(.linear)
                .tint(theme.fill)
        }
    }

    @ViewBuilder private func iqamaRow(_ s: NextPrevSnap, size: CGFloat) -> some View {
        if let iq = s.iqama {
            HStack(spacing: 4) {
                Text(L("إقامة {0}", iq.prayer.title) + " " + L("بعد")).font(.system(size: size, weight: .bold)).lineLimit(1).fixedSize()
                down(iq.time, s, size: size + 0.5, align: .trailing).frame(maxWidth: .infinity, alignment: .trailing)
            }
            .foregroundColor(theme.alert)
        }
    }

    // MARK: small — the reference layout

    private func small(_ s: NextPrevSnap) -> some View {
        let big = !s.opts.prev
        return VStack(alignment: .leading, spacing: 0) {
            if s.iqama != nil {
                iqamaRow(s, size: 12)
            } else {
                HStack(alignment: .center, spacing: 4) {
                    Text(verbatim: s.place).font(.system(size: 13, weight: .semibold)).opacity(0.9).lineLimit(1).minimumScaleFactor(0.7)
                    Spacer(minLength: 4)
                    Image(systemName: s.next.symbol).font(.system(size: 17, weight: .semibold))
                }
            }
            Spacer(minLength: 2)
            Text(s.next.title).font(.system(size: big ? 26 : 22, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
            Text(verbatim: s.timeText).font(.system(size: 14, weight: .semibold)).opacity(0.85).lineLimit(1)
            down(s.nextTime, s, size: big ? 26 : 22).foregroundColor(cdColor(s)).frame(maxWidth: .infinity, alignment: .leading)
            Spacer(minLength: 2)
            if s.opts.prev, let p = s.prev, let pt = s.prevTime {
                HStack(alignment: .firstTextBaseline, spacing: 4) {
                    Text(p.title).font(.system(size: 13, weight: .semibold)).opacity(0.85).lineLimit(1).fixedSize()
                    up(pt, s, size: 13).frame(maxWidth: .infinity, alignment: .trailing)
                }
            } else {
                bar(s)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    // MARK: medium — previous | next + progress bar

    private func medium(_ s: NextPrevSnap) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            if s.iqama != nil {
                iqamaRow(s, size: 12)
            } else {
                HStack {
                    Text(verbatim: s.place).font(.system(size: 12, weight: .semibold)).opacity(0.85).lineLimit(1)
                    Spacer(minLength: 4)
                    Text(verbatim: Hijri.string(entry.date, year: false)).font(.system(size: 11.5, weight: .medium)).opacity(0.8).lineLimit(1)
                }
            }
            HStack(alignment: .top, spacing: 14) {
                if s.opts.prev {
                    column(L("الماضي"), s.prev, s.prevTime, s, isNext: false)
                } else {
                    column(L("بعدها"), s.after?.prayer, s.after?.time, s, isNext: false)
                }
                Rectangle().fill(theme.ink.opacity(0.18)).frame(width: 1).padding(.vertical, 2)
                column(L("القادم"), s.next, s.nextTime, s, isNext: true)
            }
            Spacer(minLength: 0)
            bar(s)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    private func column(_ label: String, _ p: Prayer?, _ t: Date?, _ s: NextPrevSnap, isNext: Bool) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.system(size: 11, weight: .medium)).opacity(0.75)
            if let p, let t {
                HStack(spacing: 4) {
                    Image(systemName: p.symbol).font(.system(size: 15, weight: .semibold)).opacity(isNext ? 1 : 0.8)
                    Text(p.title).font(.system(size: 19, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                }
                Text(verbatim: s.time(t)).font(.system(size: 12.5, weight: .medium)).opacity(0.8)
                if isNext {
                    down(t, s, size: 20).foregroundColor(cdColor(s)).frame(maxWidth: .infinity, alignment: .leading)
                } else if s.opts.prev {
                    up(t, s, size: 16, align: .leading).frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: large — dates, next, previous, bar, six times

    private func large(_ s: NextPrevSnap) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack(alignment: .firstTextBaseline) {
                Text(verbatim: Hijri.string(entry.date, year: true)).font(.system(size: 13, weight: .bold)).lineLimit(1)
                Spacer(minLength: 4)
                Text(verbatim: s.place).font(.system(size: 12.5, weight: .semibold)).opacity(0.85).lineLimit(1)
            }
            Text(verbatim: NextPrevView.gregorian(entry.date, tz: s.tz)).font(.system(size: 11.5, weight: .medium)).opacity(0.78)
            Spacer(minLength: 4).frame(maxHeight: 8)
            HStack(alignment: .firstTextBaseline) {
                Label { Text(s.next.title) } icon: { Image(systemName: s.next.symbol) }
                    .font(.system(size: 26, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                Spacer(minLength: 4)
                Text(verbatim: s.timeText).font(.system(size: 16, weight: .medium)).opacity(0.85)
            }
            down(s.nextTime, s, size: 28).foregroundColor(cdColor(s)).frame(maxWidth: .infinity, alignment: .leading)
            iqamaRow(s, size: 13)
            if s.opts.prev, let p = s.prev, let pt = s.prevTime {
                HStack(spacing: 4) {
                    Text(L("مضى على {0}", p.title)).font(.system(size: 13, weight: .semibold)).opacity(0.85).lineLimit(1).fixedSize()
                    up(pt, s, size: 13).frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
            bar(s).padding(.top, 2)
            if s.iqama == nil, let p = s.prev, let pt = s.prevTime {
                HStack {
                    Text(verbatim: p.title + " " + s.time(pt))
                    Spacer(minLength: 2)
                    Text(verbatim: s.next.title + " " + s.timeText)
                }
                .font(.system(size: 10.5, weight: .medium)).opacity(0.75)
            }
            Spacer(minLength: 4)
            if let t = s.times {
                ForEach(Prayer.allCases, id: \.self) { p in
                    let on = p == s.next
                    HStack {
                        Label { Text(p.title) } icon: { Image(systemName: p.symbol) }
                        Spacer(minLength: 0)
                        Text(verbatim: s.time(t.time(p))).monospacedDigit()
                    }
                    .font(.system(size: 13.5, weight: on ? .heavy : .medium))
                    .opacity(on ? 1 : 0.75)
                    .padding(.horizontal, 6).padding(.vertical, 1.5)
                    .background(RoundedRectangle(cornerRadius: 8).fill(theme.ink.opacity(on ? 0.16 : 0)))
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    static func gregorian(_ d: Date, tz: TimeZone) -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Lang.locale
        f.timeZone = tz
        f.setLocalizedDateFormatFromTemplate("EEEEdMMMM")
        return f.string(from: d)
    }

    // MARK: lock screen

    private func rect(_ s: NextPrevSnap) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            HStack(spacing: 4) {
                Image(systemName: s.next.symbol)
                Text(s.next.title).font(.system(size: 15, weight: .heavy))
                Spacer(minLength: 0)
                Text(verbatim: s.timeText).font(.system(size: 15, weight: .heavy))
            }
            .widgetAccentable()
            down(s.nextTime, s, size: 14).frame(maxWidth: .infinity, alignment: .leading)
            if s.opts.prev, let p = s.prev, let pt = s.prevTime {
                HStack(spacing: 3) {
                    Text(L("مضى على {0}", p.title)).lineLimit(1).fixedSize()
                    up(pt, s, size: 11, align: .leading).frame(maxWidth: .infinity, alignment: .leading)
                }
                .font(.system(size: 11, weight: .medium)).opacity(0.85)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func inline(_ s: NextPrevSnap) -> Text {
        if s.opts.seconds {
            return Text("\(Image(systemName: s.next.symbol)) \(s.next.title) ") + Text(s.nextTime, style: .timer)
        }
        return Text("\(Image(systemName: s.next.symbol)) \(s.next.title) \(PrayerCounter.hoursMinutes(s.nextTime.timeIntervalSince(entry.date), locale: Lang.locale))")
    }
}

private func npConfig(_ theme: NPTheme, kind: String, families: [WidgetFamily]) -> some WidgetConfiguration {
    StaticConfiguration(kind: kind, provider: NextPrevProvider()) { e in NextPrevView(entry: e, theme: theme) }
        .configurationDisplayName(theme == .sunset ? L("القادم والماضي") : L("القادم والماضي") + " · " + theme.title)
        .description(L("الصلاة القادمة وعدّاد تنازلي بالثواني، وكم مضى على الصلاة السابقة."))
        .supportedFamilies(families)
}

struct NextPrevWidget: Widget {          // «غروب» (the reference colours) + the lock screen
    var body: some WidgetConfiguration { npConfig(.sunset, kind: "TafaulNextPrev", families: [.systemSmall, .systemMedium, .systemLarge, .accessoryRectangular, .accessoryInline]) }
}
struct NextPrevDawnWidget: Widget {
    var body: some WidgetConfiguration { npConfig(.dawn, kind: "TafaulNextPrevDawn", families: [.systemSmall, .systemMedium, .systemLarge]) }
}
struct NextPrevDesertWidget: Widget {
    var body: some WidgetConfiguration { npConfig(.desert, kind: "TafaulNextPrevDesert", families: [.systemSmall, .systemMedium, .systemLarge]) }
}
struct NextPrevNightWidget: Widget {
    var body: some WidgetConfiguration { npConfig(.night, kind: "TafaulNextPrevNight", families: [.systemSmall, .systemMedium, .systemLarge]) }
}
struct NextPrevMintWidget: Widget {
    var body: some WidgetConfiguration { npConfig(.mint, kind: "TafaulNextPrevMint", families: [.systemSmall, .systemMedium, .systemLarge]) }
}
struct NextPrevAppWidget: Widget {
    var body: some WidgetConfiguration { npConfig(.app, kind: "TafaulNextPrevApp", families: [.systemSmall, .systemMedium, .systemLarge]) }
}
