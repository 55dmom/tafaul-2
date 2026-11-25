
import WidgetKit
import SwiftUI

struct OccasionEntry: TimelineEntry { let date: Date }

struct OccasionProvider: TimelineProvider {
    func placeholder(in context: Context) -> OccasionEntry { OccasionEntry(date: Date()) }
    func getSnapshot(in context: Context, completion: @escaping (OccasionEntry) -> Void) { completion(OccasionEntry(date: Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<OccasionEntry>) -> Void) {
        let now = Date()
        let start = Date(timeIntervalSince1970: floor(now.timeIntervalSince1970 / 3600) * 3600)
        let entries = (0..<24).map { OccasionEntry(date: $0 == 0 ? now : start.addingTimeInterval(Double($0) * 3600)) }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct OccasionWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: OccasionEntry
    var body: some View {
        let next = Occasion.upcoming(entry.date).first
        let o = next?.o ?? .ramadan
        let d = next?.date ?? entry.date
        let left = Occasion.left(d, now: entry.date)
        Group {
            switch family {
            case .accessoryInline:
                Text("\(o.emoji) \(o.title) \(left.map { ($0.0 == 0 ? L("بعد {0} ساعة", Occasion.num($0.1)) : L("بعد {0} يوم", Occasion.num($0.0))) } ?? L("اليوم"))")
            case .accessoryCircular:
                ZStack {
                    AccessoryWidgetBackground()
                    VStack(spacing: -1) {
                        Text(o.emoji).font(.system(size: 11))
                        Text(left.map { Occasion.num($0.0) } ?? "🎉").font(.system(size: 19, weight: .heavy)).minimumScaleFactor(0.5)
                        Text(L("يوم")).font(.system(size: 9, weight: .bold))
                    }
                    .padding(2)
                }
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 1) {
                    Text("\(o.emoji) \(o.title)").font(.system(size: 15, weight: .heavy))
                    Text(Occasion.countdown(d, now: entry.date)).font(.system(size: 13, weight: .semibold)).minimumScaleFactor(0.7)
                    Text(Hijri.string(d)).font(.system(size: 11, weight: .medium)).opacity(0.8)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            default:
                VStack(alignment: .leading, spacing: 4) {
                    Text(o.emoji).font(.system(size: 26))
                    Text(o.title).font(.system(size: 16, weight: .heavy)).minimumScaleFactor(0.7)
                    Spacer(minLength: 0)
                    if let l = left {
                        Text(Occasion.num(l.0)).font(.system(size: 34, weight: .heavy, design: .rounded)) + Text(L(" يوم")).font(.system(size: 14, weight: .bold))
                    } else {
                        Text(L("اليوم 🎉")).font(.system(size: 24, weight: .heavy))
                    }
                    Text(Hijri.string(d)).font(.system(size: 11, weight: .semibold)).opacity(0.8).minimumScaleFactor(0.7)
                }
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            }
        }
        .widgetAccentable()
        .environment(\.layoutDirection, Lang.direction)
        .widgetBackground16 {
            if family == .systemSmall { SharedSettings.palette.gradient(dark: true, category: .amal) } else { Color.clear }
        }
        .widgetURL(URL(string: "tafaul://occasions"))
    }
}

struct OccasionWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulOccasion", provider: OccasionProvider()) { e in OccasionWidgetView(entry: e) }
            .configurationDisplayName(L("المناسبات"))
            .description(L("عدّ تنازلي لأقرب مناسبة (تقويم أم القرى)."))
            .supportedFamilies([.accessoryRectangular, .accessoryInline, .accessoryCircular, .systemSmall])
    }
}
