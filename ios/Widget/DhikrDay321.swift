
import WidgetKit
import SwiftUI

// MARK: - v3.10 b21: «ذكر اليوم» on the Lock Screen (rectangular + inline).
// Text: ONLY the app's verified built-in adhkar/duas (Phrase.all, kinds dhikr/dua, no disputed items), shown exactly as stored,
// with their stored source. One item per calendar day, the same all day.

enum DhikrOfDay {
    static func pool(_ maxLen: Int) -> [Phrase] {
        Phrase.all.filter { $0.category == .adhkar && ($0.kind == .dhikr || $0.kind == .dua) && !$0.disputed && $0.plainLength <= maxLen }
    }
    static func dayNumber(_ d: Date) -> Int {
        let c = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: d)
        return (c.year ?? 2026) * 372 + (c.month ?? 1) * 31 + (c.day ?? 1)
    }
    static func pick(_ d: Date, inline: Bool) -> Phrase? {
        let p = pool(inline ? 28 : 70)
        guard !p.isEmpty else { return nil }
        return p[(dayNumber(d) * 11 + 5) % p.count]
    }
}

struct DhikrDayEntry: TimelineEntry { let date: Date; let phrase: Phrase? }

struct DhikrDayProvider: TimelineProvider {
    func placeholder(in context: Context) -> DhikrDayEntry { DhikrDayEntry(date: Date(), phrase: DhikrOfDay.pick(Date(), inline: false)) }
    func getSnapshot(in context: Context, completion: @escaping (DhikrDayEntry) -> Void) {
        completion(DhikrDayEntry(date: Date(), phrase: DhikrOfDay.pick(Date(), inline: context.family == .accessoryInline)))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<DhikrDayEntry>) -> Void) {
        let inline = context.family == .accessoryInline
        let cal = Calendar.current
        let now = Date()
        var list = [DhikrDayEntry(date: now, phrase: DhikrOfDay.pick(now, inline: inline))]
        for i in 1...3 {
            if let m = cal.date(byAdding: .day, value: i, to: cal.startOfDay(for: now)) {
                list.append(DhikrDayEntry(date: m, phrase: DhikrOfDay.pick(m, inline: inline)))
            }
        }
        completion(Timeline(entries: list, policy: .atEnd))
    }
}

struct DhikrDayView: View {
    @Environment(\.widgetFamily) private var family
    let entry: DhikrDayEntry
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
                        Image(systemName: "sun.max.fill").font(.system(size: 9, weight: .bold))
                        Text(L("ذكر اليوم")).font(.system(size: 10.5, weight: .heavy))
                        if let s = p.source { Text(verbatim: "· " + s).font(.system(size: 10, weight: .medium)).lineLimit(1) }
                    }
                    .opacity(0.75)
                    .environment(\.layoutDirection, Lang.direction)
                    Text(verbatim: p.text)
                        .font(.system(size: 15, weight: .bold))
                        .lineLimit(3).minimumScaleFactor(0.65)
                        .widgetAccentable()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            Text(L("افتح تفاؤل"))
        }
    }
}

struct DhikrDayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulDhikrDay", provider: DhikrDayProvider()) { e in DhikrDayView(entry: e) }
            .configurationDisplayName(L("ذكر اليوم"))
            .description(L("ذكر أو دعاء واحد لليوم كله من الأذكار الموثقة في التطبيق، بنصه ومصدره."))
            .supportedFamilies([.accessoryRectangular, .accessoryInline])
    }
}
