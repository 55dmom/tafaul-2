
import WidgetKit
import SwiftUI

// MARK: - v3.7 Lock Screen widgets: «الصلاة القادمة» and «ذكر قصير» (accessoryRectangular + accessoryInline)
// Configurable widgets need an AppIntent configuration, which this toolchain cannot produce (no Xcode metadata
// processor), so the choice is made in the widget gallery: two kinds side by side.

struct LockPrayerEntry: TimelineEntry {
    let date: Date
    let snap: PrayerSnapshot?
    let after: (Prayer, Date)?
}

struct LockPrayerProvider: TimelineProvider {
    func placeholder(in context: Context) -> LockPrayerEntry { entry(Date(), .riyadh) }
    func getSnapshot(in context: Context, completion: @escaping (LockPrayerEntry) -> Void) {
        completion(entry(Date(), WidgetPrayerConfig.location()))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<LockPrayerEntry>) -> Void) {
        let loc = WidgetPrayerConfig.location()
        var list: [LockPrayerEntry] = []
        var t = Date()
        for _ in 0..<12 {
            let e = entry(t, loc)
            guard let s = e.snap else { break }
            list.append(e)
            t = s.nextTime.addingTimeInterval(1)
        }
        if list.isEmpty { list = [LockPrayerEntry(date: Date(), snap: nil, after: nil)] }
        completion(Timeline(entries: list, policy: .atEnd))
    }
    private func entry(_ d: Date, _ loc: SavedLocation) -> LockPrayerEntry {
        let s = PrayerSnapshot.at(d, location: loc)
        let after = s.flatMap { PrayerSnapshot.at($0.nextTime.addingTimeInterval(1), location: loc) }.map { ($0.next, $0.nextTime) }
        return LockPrayerEntry(date: d, snap: s, after: after)
    }
}

struct LockPrayerView: View {
    @Environment(\.widgetFamily) private var family
    let entry: LockPrayerEntry

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://prayer"))
            .widgetBackground16 { Color.clear }
    }

    @ViewBuilder private var content: some View {
        if let s = entry.snap {
            if family == .accessoryInline {
                Text("\(Image(systemName: s.next.symbol)) \(s.next.title) \(s.timeText)")
            } else {
                VStack(alignment: .leading, spacing: 0) {
                    Text(L("الصلاة القادمة")).font(.system(size: 11, weight: .semibold)).opacity(0.75)
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(s.next.title).font(.system(size: 19, weight: .heavy))
                        Text(s.timeText).font(.system(size: 19, weight: .heavy)).monospacedDigit()
                        Spacer(minLength: 0)
                    }
                    .widgetAccentable()
                    .minimumScaleFactor(0.7)
                    HStack(spacing: 3) {
                        Text(L("بعد"))
                        Text(s.nextTime, style: .relative)
                        if let a = entry.after {
                            Text(verbatim: "· " + a.0.title + " " + PrayerSchedule.timeString(a.1, tz: s.tz)).lineLimit(1)
                        }
                    }
                    .font(.system(size: 11.5, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7).opacity(0.85)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            Text(L("افتح تفاؤل"))
        }
    }
}

struct LockPrayerWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulLockPrayer", provider: LockPrayerProvider()) { e in LockPrayerView(entry: e) }
            .configurationDisplayName(L("شاشة القفل · الصلاة القادمة"))
            .description(L("الصلاة القادمة ووقتها والوقت المتبقي، ثم التي بعدها."))
            .supportedFamilies([.accessoryRectangular, .accessoryInline])
    }
}

// MARK: - «ذكر قصير»: short verified adhkar only (Arabic original), changes every 15 minutes

struct LockDhikrEntry: TimelineEntry {
    let date: Date
    let phrase: Phrase?
}

enum LockDhikr {
    /// Short adhkar/duas from the verified built-in list (no disputed items, no Qur'an).
    static func pool(_ maxLen: Int) -> [Phrase] {
        Phrase.all.filter { ($0.kind == .dhikr || $0.kind == .dua) && !$0.disputed && $0.plainLength <= maxLen }
    }
    static func pick(_ d: Date, inline: Bool) -> Phrase? {
        let p = pool(inline ? 28 : 60)
        guard !p.isEmpty else { return nil }
        let slot = Int(d.timeIntervalSince1970 / 900)
        return p[(slot * 7 + 3) % p.count]
    }
}

struct LockDhikrProvider: TimelineProvider {
    func placeholder(in context: Context) -> LockDhikrEntry { LockDhikrEntry(date: Date(), phrase: LockDhikr.pick(Date(), inline: false)) }
    func getSnapshot(in context: Context, completion: @escaping (LockDhikrEntry) -> Void) {
        completion(LockDhikrEntry(date: Date(), phrase: LockDhikr.pick(Date(), inline: context.family == .accessoryInline)))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<LockDhikrEntry>) -> Void) {
        let inline = context.family == .accessoryInline
        let start = Date(timeIntervalSince1970: floor(Date().timeIntervalSince1970 / 900) * 900)
        let list = (0..<48).map { i -> LockDhikrEntry in
            let t = start.addingTimeInterval(Double(i) * 900)
            return LockDhikrEntry(date: i == 0 ? Date() : t, phrase: LockDhikr.pick(t, inline: inline))
        }
        completion(Timeline(entries: list, policy: .atEnd))
    }
}

struct LockDhikrView: View {
    @Environment(\.widgetFamily) private var family
    let entry: LockDhikrEntry

    var body: some View {
        content
            .environment(\.layoutDirection, .rightToLeft)
            .widgetURL(URL(string: "tafaul://adhkar"))
            .widgetBackground16 { Color.clear }
    }

    @ViewBuilder private var content: some View {
        if let p = entry.phrase {
            if family == .accessoryInline {
                Text(verbatim: p.text)
            } else {
                VStack(alignment: .leading, spacing: 1) {
                    HStack(spacing: 3) {
                        Image(systemName: "sparkles").font(.system(size: 9, weight: .bold))
                        Text(verbatim: p.kind == .dua ? L("دعاء") : L("ذكر")).font(.system(size: 10.5, weight: .bold))
                        if let s = p.source { Text(verbatim: "· " + s).font(.system(size: 10, weight: .medium)).lineLimit(1) }
                    }
                    .opacity(0.75)
                    .environment(\.layoutDirection, Lang.direction)
                    Text(verbatim: p.text)
                        .font(.system(size: 15, weight: .bold))
                        .lineLimit(3).minimumScaleFactor(0.7)
                        .widgetAccentable()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            Text(L("افتح تفاؤل"))
        }
    }
}

struct LockDhikrWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulLockDhikr", provider: LockDhikrProvider()) { e in LockDhikrView(entry: e) }
            .configurationDisplayName(L("شاشة القفل · ذكر قصير"))
            .description(L("ذكر أو دعاء قصير من الأذكار الموثقة، يتغيّر كل ربع ساعة."))
            .supportedFamilies([.accessoryRectangular, .accessoryInline])
    }
}
