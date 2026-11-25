
import WidgetKit
import SwiftUI
import CoreLocation

// MARK: - Where the widget computes prayer times

enum WidgetPrayerConfig {
    /// App Group settings when the signer grants a group; otherwise the widget's own location
    /// (NSWidgetWantsLocation, shares the app's location permission), then the last one it saw, then Riyadh.
    static func location() -> SavedLocation {
        if SharedSettings.hasShared("pr.location"), let l = SharedSettings.savedLocation { return l }
        let d = UserDefaults.standard
        let m = CLLocationManager()
        if m.isAuthorizedForWidgetUpdates, let c = m.location?.coordinate {
            let l = SavedLocation(name: L("موقعي"), latitude: c.latitude, longitude: c.longitude,
                                  timeZoneID: TimeZone.current.identifier, automatic: true)
            if let data = try? JSONEncoder().encode(l) { d.set(data, forKey: "w.lastLocation") }
            return l
        }
        if let data = d.data(forKey: "w.lastLocation"), let l = try? JSONDecoder().decode(SavedLocation.self, from: data) { return l }
        if let l = SharedSettings.savedLocation { return l }
        return .riyadh
    }
    static var method: CalcMethod { SharedSettings.method }
    static var madhab: Madhab { SharedSettings.madhab }
}

struct PrayerSnapshot {
    let next: Prayer
    let nextTime: Date
    let times: PrayerTimes?
    let tz: TimeZone
    var place: String = ""
    /// v4.5: iqama countdown / time since the previous prayer
    var phase: PrayerPhase? = nil

    static func at(_ date: Date, location l: SavedLocation) -> PrayerSnapshot? {
        guard let n = PrayerSchedule.next(after: date, location: l, method: WidgetPrayerConfig.method, madhab: WidgetPrayerConfig.madhab) else { return nil }
        let t = PrayerSchedule.times(for: n.time, location: l, method: WidgetPrayerConfig.method, madhab: WidgetPrayerConfig.madhab)
        let ph = PrayerSchedule.phase(at: date, location: l, method: WidgetPrayerConfig.method, madhab: WidgetPrayerConfig.madhab)
        return PrayerSnapshot(next: n.prayer, nextTime: n.time, times: t, tz: l.timeZone, place: L(l.name), phase: ph)
    }
    var timeText: String { PrayerSchedule.timeString(nextTime, tz: tz) }
    var iqama: (prayer: Prayer, adhan: Date, time: Date)? {
        if case .iqama(let p, let a, let i)? = phase { return (p, a, i) }
        return nil
    }
    var since: (prayer: Prayer, time: Date)? {
        if case .next(_, _, let p?, let t?)? = phase { return (p, t) }
        return nil
    }
    /// When this snapshot stops being right (iqama time, or the next adhan).
    var end: Date { phase.map { min($0.end, nextTime) } ?? nextTime }
    func iqamaText(_ d: Date) -> String { PrayerSchedule.timeString(d, tz: tz) }
}

// MARK: - Next prayer widget

struct PrayerEntry: TimelineEntry {
    let date: Date
    let snap: PrayerSnapshot?
}

struct PrayerProvider: TimelineProvider {
    func placeholder(in context: Context) -> PrayerEntry { PrayerEntry(date: Date(), snap: PrayerSnapshot.at(Date(), location: .riyadh)) }
    func getSnapshot(in context: Context, completion: @escaping (PrayerEntry) -> Void) {
        completion(PrayerEntry(date: Date(), snap: PrayerSnapshot.at(Date(), location: WidgetPrayerConfig.location())))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<PrayerEntry>) -> Void) {
        let loc = WidgetPrayerConfig.location()
        var entries: [PrayerEntry] = []
        var t = Date()
        for _ in 0..<20 {      // v4.5: a new entry at each adhan and each iqama
            guard let s = PrayerSnapshot.at(t, location: loc) else { break }
            entries.append(PrayerEntry(date: t, snap: s))
            t = max(s.end, t.addingTimeInterval(1)).addingTimeInterval(1)
        }
        if entries.isEmpty { entries = [PrayerEntry(date: Date(), snap: nil)] }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct PrayerWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: PrayerEntry

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://prayer"))
    }

    @ViewBuilder private var content: some View {
        if let s = entry.snap {
            switch family {
            case .accessoryInline:
                if let iq = s.iqama {
                    Text("\(Image(systemName: iq.prayer.symbol)) \(L("إقامة {0}", iq.prayer.title)) \(s.iqamaText(iq.time))")
                        .widgetBackground16 { Color.clear }
                } else {
                    Text("\(Image(systemName: s.next.symbol)) \(s.next.title) \(s.timeText)")
                        .widgetBackground16 { Color.clear }
                }
            case .accessoryCircular:
                ZStack {
                    AccessoryWidgetBackground()
                    VStack(spacing: 0) {
                        if let iq = s.iqama {
                            Text(L("الإقامة")).font(.system(size: 10, weight: .bold)).minimumScaleFactor(0.6)
                            Text(s.iqamaText(iq.time)).font(.system(size: 15, weight: .heavy)).minimumScaleFactor(0.6)
                        } else {
                            Text(s.next.title).font(.system(size: 11, weight: .bold)).minimumScaleFactor(0.6)
                            Text(s.timeText).font(.system(size: 15, weight: .heavy)).minimumScaleFactor(0.6)
                        }
                    }
                    .padding(4)
                }
                .widgetAccentable()
                .widgetBackground16 { Color.clear }
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 1) {
                    if let iq = s.iqama {          // v4.5: between the adhan and the iqama
                        HStack(spacing: 4) {
                            Image(systemName: iq.prayer.symbol)
                            Text(L("إقامة {0}", iq.prayer.title)).font(.system(size: 15, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.7)
                            Spacer(minLength: 0)
                            Text(s.iqamaText(iq.time)).font(.system(size: 15, weight: .heavy))
                        }
                        .widgetAccentable()
                        HStack(spacing: 3) {
                            Text(L("بعد"))
                            Text(iq.time, style: .timer).monospacedDigit()
                        }
                        .font(.system(size: 13, weight: .semibold))
                    } else {
                        HStack(spacing: 4) {
                            Image(systemName: s.next.symbol)
                            Text(s.next.title).font(.system(size: 15, weight: .heavy))
                            Spacer(minLength: 0)
                            Text(s.timeText).font(.system(size: 15, weight: .heavy))
                        }
                        .widgetAccentable()
                        HStack(spacing: 3) {
                            Text(L("بعد"))
                            Text(s.nextTime, style: .relative)
                        }
                        .font(.system(size: 13, weight: .semibold))
                    }
                    if s.iqama == nil, let pv = s.since {          // v4.5: time since the previous prayer, counting up
                        HStack(spacing: 3) {
                            Text(L("مضى على {0}", pv.prayer.title))
                            Text(pv.time, style: .timer).monospacedDigit()
                        }
                        .font(.system(size: 11, weight: .medium)).opacity(0.8).lineLimit(1)
                    } else {
                        Text(verbatim: Hijri.string(entry.date, year: false) + (s.place.isEmpty ? "" : " · " + s.place))
                            .font(.system(size: 11, weight: .medium)).opacity(0.8).lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .widgetBackground16 { Color.clear }
            default:
                homeView(s)
                    .widgetBackground16 { SharedSettings.palette.gradient(dark: true, category: .hikma) }
            }
        } else {
            Text(L("افتح تفاؤل")).widgetBackground16 { Color.clear }
        }
    }

    private func homeView(_ s: PrayerSnapshot) -> some View {
        let hl = s.iqama?.prayer ?? s.next          // the highlighted row
        return VStack(alignment: .leading, spacing: 3) {
            HStack {
                Text(Hijri.string(entry.date, year: false)).font(.system(size: 11, weight: .semibold)).opacity(0.85)
                Spacer(minLength: 0)
                Text(verbatim: s.place).font(.system(size: 10, weight: .semibold)).opacity(0.8).lineLimit(1)
            }
            if let iq = s.iqama {              // v4.5: adhan → iqama countdown
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(L("إقامة {0}", iq.prayer.title)).font(.system(size: 17, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                    Text(s.iqamaText(iq.time)).font(.system(size: 17, weight: .heavy))
                }
                Text(iq.time, style: .timer).font(.system(size: 13, weight: .semibold)).opacity(0.9).monospacedDigit()
            } else {
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(s.next.title).font(.system(size: 20, weight: .heavy))
                    Text(s.timeText).font(.system(size: 20, weight: .heavy))
                }
                Text(s.nextTime, style: .timer).font(.system(size: 13, weight: .semibold)).opacity(0.85).monospacedDigit()
                if let pv = s.since {              // v4.5: time since the previous prayer
                    HStack(spacing: 3) {
                        Text(L("مضى على {0}", pv.prayer.title))
                        Text(pv.time, style: .timer).monospacedDigit()
                    }
                    .font(.system(size: 10, weight: .semibold)).opacity(0.75).lineLimit(1).minimumScaleFactor(0.7)
                }
            }
            Spacer(minLength: 1)
            if let t = s.times {
                ForEach(Prayer.five) { p in
                    HStack {
                        Text(p.title)
                        Spacer(minLength: 0)
                        Text(PrayerSchedule.timeString(t.time(p), tz: s.tz)).monospacedDigit()
                    }
                    .font(.system(size: 10.5, weight: p == hl ? .heavy : .medium))
                    .opacity(p == hl ? 1 : 0.8)
                }
            }
        }
        .foregroundStyle(.white)
    }
}

struct NextPrayerWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulNextPrayer", provider: PrayerProvider()) { e in PrayerWidgetView(entry: e) }
            .configurationDisplayName(L("الصلاة القادمة"))
            .description(L("الصلاة القادمة ووقتها والعد التنازلي، محسوبة بدون إنترنت."))      // v4.5: + iqama and time since the previous prayer
            .supportedFamilies([.accessoryRectangular, .accessoryInline, .accessoryCircular, .systemSmall])
    }
}

// MARK: - Phrase + next prayer (combined)

struct ComboEntry: TimelineEntry {
    let date: Date
    let phrase: Phrase
    let snap: PrayerSnapshot?
    var font: AppFont = .system
}

struct ComboProvider: TimelineProvider {
    static func maxLength(_ f: WidgetFamily) -> Int { f == .accessoryRectangular ? 40 : 90 }
    private var font: AppFont {
        if SharedSettings.hasShared("font") { return SharedSettings.font }
        return .system
    }
    func placeholder(in context: Context) -> ComboEntry {
        ComboEntry(date: Date(), phrase: Phrase.pool(Set(Category.allCases), maxLength: Self.maxLength(context.family)).first ?? Phrase.all[0],
                   snap: PrayerSnapshot.at(Date(), location: .riyadh))
    }
    func getSnapshot(in context: Context, completion: @escaping (ComboEntry) -> Void) {
        let pool = Phrase.pool(Set(Category.allCases), maxLength: Self.maxLength(context.family))
        completion(ComboEntry(date: Date(), phrase: pool.randomElement() ?? Phrase.all[0],
                              snap: PrayerSnapshot.at(Date(), location: WidgetPrayerConfig.location()), font: font))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<ComboEntry>) -> Void) {
        let loc = WidgetPrayerConfig.location()
        let pool = Phrase.pool(Set(Category.allCases), maxLength: Self.maxLength(context.family))
        let now = Date()
        let start = Date(timeIntervalSince1970: floor(now.timeIntervalSince1970 / 60) * 60)
        let seq = Rotation.sequence(pool, count: 180, seed: UInt64(start.timeIntervalSince1970) &+ 77)
        // prayer boundaries for the window, so each entry knows its next prayer cheaply
        var snaps: [PrayerSnapshot] = []
        var t = now
        for _ in 0..<8 {
            guard let s = PrayerSnapshot.at(t, location: loc) else { break }
            snaps.append(s); t = s.nextTime.addingTimeInterval(1)
        }
        let f = font
        let entries = seq.enumerated().map { i, p -> ComboEntry in
            let d = start.addingTimeInterval(Double(i) * PhraseProvider.step)
            return ComboEntry(date: d, phrase: p, snap: snaps.first { $0.nextTime > d }, font: f)
        }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct ComboWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: ComboEntry

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://phrase/\(entry.phrase.id)"))
    }

    @ViewBuilder private var content: some View {
        switch family {
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                if let s = entry.snap {
                    HStack(spacing: 3) {
                        Image(systemName: s.next.symbol)
                        Text("\(s.next.title) \(s.timeText)")
                        Text("·")
                        Text(Hijri.string(entry.date, year: false))
                    }
                    .font(.system(size: 12, weight: .bold))
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .widgetAccentable()
                }
                Text(entry.phrase.text)
                    .font(entry.font == .system ? .system(size: 14, weight: .semibold) : entry.font.font(14, bold: true))
                    .lineLimit(2)
                    .minimumScaleFactor(0.6)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .widgetBackground16 { Color.clear }
        default:
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(Hijri.string(entry.date, year: false)).font(.system(size: 11, weight: .semibold))
                    Spacer(minLength: 0)
                    if let s = entry.snap {
                        Label("\(s.next.title) \(s.timeText)", systemImage: s.next.symbol).font(.system(size: 12, weight: .bold))
                    }
                }
                .opacity(0.9)
                Spacer(minLength: 0)
                Text(entry.phrase.text)
                    .font(entry.font.font(19))
                    .minimumScaleFactor(0.5)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Spacer(minLength: 0)
                if entry.phrase.kind != .phrase, entry.phrase.source != nil {
                    Text(verbatim: entry.phrase.sourceLine).font(.system(size: 10, weight: .medium)).opacity(0.8).lineLimit(1)
                }
            }
            .foregroundStyle(.white)
            .widgetBackground16 {
                SharedSettings.hasShared("palette") ? SharedSettings.palette.gradient(dark: true, category: entry.phrase.category) : entry.phrase.category.gradient
            }
        }
    }
}

struct PhrasePrayerWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulPhrasePrayer", provider: ComboProvider()) { e in ComboWidgetView(entry: e) }
            .configurationDisplayName(L("عبارة + الصلاة القادمة"))
            .description(L("عبارة تتغيّر كل دقيقتين، ومعها الصلاة القادمة والتاريخ الهجري."))
            .supportedFamilies([.accessoryRectangular, .systemMedium])
    }
}

// MARK: - Hijri date

struct HijriEntry: TimelineEntry { let date: Date }

struct HijriProvider: TimelineProvider {
    func placeholder(in context: Context) -> HijriEntry { HijriEntry(date: Date()) }
    func getSnapshot(in context: Context, completion: @escaping (HijriEntry) -> Void) { completion(HijriEntry(date: Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<HijriEntry>) -> Void) {
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        let entries = (0..<3).compactMap { i -> HijriEntry? in
            guard let d = cal.date(byAdding: .day, value: i, to: today) else { return nil }
            return HijriEntry(date: i == 0 ? Date() : d)
        }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct HijriWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HijriEntry
    var body: some View {
        Group {
            switch family {
            case .accessoryInline:
                Text("\(Image(systemName: "moon.fill")) \(Hijri.string(entry.date))")
            case .accessoryCircular:
                ZStack {
                    AccessoryWidgetBackground()
                    VStack(spacing: -2) {
                        Text(Hijri.day(entry.date)).font(.system(size: 22, weight: .heavy))
                        Text(monthShort).font(.system(size: 9, weight: .bold)).minimumScaleFactor(0.5).lineLimit(1)
                    }
                    .padding(3)
                }
            default:
                VStack(alignment: .leading, spacing: 2) {
                    Text(Hijri.weekday(entry.date)).font(.system(size: 13, weight: .semibold))
                    Text(Hijri.string(entry.date)).font(.system(size: 17, weight: .heavy)).minimumScaleFactor(0.6)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .widgetAccentable()
        .environment(\.layoutDirection, Lang.direction)
        .widgetBackground16 { Color.clear }
        .widgetURL(URL(string: "tafaul://adhkar"))
    }
    private var monthShort: String {
        let f = DateFormatter(); f.calendar = Hijri.calendar(); f.locale = Lang.locale; f.dateFormat = "MMMM"
        return f.string(from: entry.date)
    }
}

struct HijriWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulHijri", provider: HijriProvider()) { e in HijriWidgetView(entry: e) }
            .configurationDisplayName(L("التاريخ الهجري"))
            .description(L("التاريخ الهجري (تقويم أم القرى)."))
            .supportedFamilies([.accessoryInline, .accessoryCircular, .accessoryRectangular])
    }
}
