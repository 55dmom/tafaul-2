
import WidgetKit
import SwiftUI

// MARK: - «تصميمي»: the widget the user designs in the app («تصميم الويدجت»)

struct CustomEntry: TimelineEntry {
    let date: Date
    let design: WidgetDesign
    var phrase: Phrase? = nil
    var snap: PrayerSnapshot? = nil
}

struct CustomProvider: TimelineProvider {
    func placeholder(in context: Context) -> CustomEntry {
        CustomEntry(date: Date(), design: WidgetDesign(), phrase: Phrase.pool(Set(Category.poetry), maxLength: 70).first)
    }
    func getSnapshot(in context: Context, completion: @escaping (CustomEntry) -> Void) {
        let d = SharedSettings.design
        completion(build(d, family: context.family, count: 1).first ?? CustomEntry(date: Date(), design: d))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<CustomEntry>) -> Void) {
        let d = SharedSettings.design
        if d.stamp > 0 { SharedBlob.ack(d.stamp) }
        let e = build(d, family: context.family, count: 120)
        completion(Timeline(entries: e.isEmpty ? [CustomEntry(date: Date(), design: d)] : e, policy: .atEnd))
    }

    private func build(_ d: WidgetDesign, family: WidgetFamily, count: Int) -> [CustomEntry] {
        let now = Date()
        switch d.kind {
        case .verse, .dhikr, .mixed:
            let pool = Phrase.pool(d.kind.categories, maxLength: PhraseProvider.maxLength(family))
            let start = Date(timeIntervalSince1970: floor(now.timeIntervalSince1970 / 60) * 60)
            let seq = Rotation.sequence(pool, count: count, seed: UInt64(start.timeIntervalSince1970) &+ 77)
            return seq.enumerated().map { i, p in CustomEntry(date: start.addingTimeInterval(Double(i) * 240), design: d, phrase: p) }
        case .next, .times:
            let loc = WidgetPrayerConfig.location()
            var out: [CustomEntry] = []
            var t = now
            for _ in 0..<min(count, 12) {
                guard let s = PrayerSnapshot.at(t, location: loc) else { break }
                out.append(CustomEntry(date: t, design: d, snap: s))
                t = s.nextTime.addingTimeInterval(1)
            }
            return out
        case .occasion:
            let cal = Calendar.current
            let day = cal.startOfDay(for: now)
            return (0..<min(count, 8)).compactMap { i in
                guard let t = cal.date(byAdding: .hour, value: i * 3, to: i == 0 ? now : day) else { return nil }
                return CustomEntry(date: i == 0 ? now : t, design: d)
            }
        }
    }
}

struct CustomWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: CustomEntry
    private var d: WidgetDesign { entry.design }
    private var accessory: Bool { family == .accessoryRectangular || family == .accessoryInline || family == .accessoryCircular }

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(url)
            .widgetBackground16 {
                if accessory { Color.clear } else { d.background }
            }
    }

    private var url: URL? {
        switch d.kind {
        case .next, .times: return URL(string: "tafaul://prayer")
        case .occasion: return URL(string: "tafaul://occasions")
        default: return URL(string: "tafaul://phrase/\(entry.phrase?.id ?? 0)")
        }
    }

    private var ink: Color { accessory ? .primary : d.color }
    private func f(_ s: CGFloat, bold: Bool = true) -> Font { d.appFont.font(s, bold: bold) }

    @ViewBuilder private var content: some View {
        if family == .accessoryInline {
            Text(verbatim: inlineText).font(d.appFont == .system ? nil : f(15, bold: false))
        } else {
            VStack(alignment: d.hAlign, spacing: accessory ? 1 : 6) {
                switch d.kind {
                case .verse, .dhikr, .mixed: phraseView
                case .next: nextView
                case .times: timesView
                case .occasion: occasionView
                }
            }
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: d.frameAlign)
            .widgetAccentable()
        }
    }

    private var inlineText: String {
        switch d.kind {
        case .next, .times:
            if let s = entry.snap { return s.next.title + " " + s.timeText }
            return L("مواقيت الصلاة")
        case .occasion:
            if let n = Occasion.upcoming(entry.date).first { return n.o.emoji + " " + n.o.title + " " + Occasion.countdown(n.date, now: entry.date) }
            return L("المناسبات")
        default:
            return (entry.phrase?.text ?? "").replacingOccurrences(of: "\n", with: " ··· ")
        }
    }

    @ViewBuilder private var phraseView: some View {
        if let p = entry.phrase {
            if let pre = p.prefix, !accessory { Text(pre).font(.system(size: 10, weight: .medium)).opacity(0.8) }
            Text(p.text)
                .font(f(accessory ? 15 : (family == .systemSmall ? 16 : 19)))
                .multilineTextAlignment(d.textAlign)
                .lineSpacing(accessory ? 0 : 4)
                .minimumScaleFactor(0.5)
                .lineLimit(accessory ? 3 : 6)
            if d.showSource, !accessory || p.plainLength <= 40, p.source != nil {
                Text(verbatim: p.kind == .verse ? "— " + p.sourceLine : p.sourceLine)
                    .font(.system(size: accessory ? 10 : 11, weight: .medium)).opacity(0.75).lineLimit(1)
            }
        }
    }

    @ViewBuilder private var nextView: some View {
        if let s = entry.snap {
            Text(verbatim: L("الصلاة القادمة")).font(.system(size: accessory ? 11 : 12, weight: .semibold)).opacity(0.8)
            Text(verbatim: s.next.title).font(f(accessory ? 17 : 26))
            Text(verbatim: s.timeText).font(.system(size: accessory ? 15 : 22, weight: .heavy, design: .rounded))
            if !accessory {
                Text(s.nextTime, style: .relative).font(.system(size: 12, weight: .semibold)).opacity(0.8)
                if d.showSource, !s.place.isEmpty { Text(verbatim: s.place).font(.system(size: 10, weight: .medium)).opacity(0.7).lineLimit(1) }
            }
        }
    }

    @ViewBuilder private var timesView: some View {
        if let s = entry.snap, let t = s.times {
            if !accessory {
                Text(verbatim: Hijri.string(entry.date, year: false)).font(f(13)).opacity(0.85).lineLimit(1)
            }
            ForEach(Prayer.five) { p in
                HStack(spacing: 6) {
                    Text(verbatim: p.title).font(f(accessory ? 11 : (family == .systemSmall ? 13 : 15)))
                    Spacer(minLength: 2)
                    Text(verbatim: PrayerSchedule.timeString(t.time(p), tz: s.tz))
                        .font(.system(size: accessory ? 11 : 14, weight: p == s.next ? .heavy : .semibold, design: .rounded))
                }
                .opacity(p == s.next ? 1 : 0.8)
            }
        }
    }

    @ViewBuilder private var occasionView: some View {
        if let n = Occasion.upcoming(entry.date).first {
            Text(verbatim: n.o.emoji + " " + n.o.title).font(f(accessory ? 15 : 22)).lineLimit(1).minimumScaleFactor(0.6)
            Text(verbatim: Occasion.countdown(n.date, now: entry.date)).font(.system(size: accessory ? 12 : 15, weight: .bold))
            if !accessory, d.showSource { Text(verbatim: Hijri.string(n.date)).font(.system(size: 11, weight: .medium)).opacity(0.75) }
        }
    }
}

struct CustomWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulCustom", provider: CustomProvider()) { e in CustomWidgetView(entry: e) }
            .configurationDisplayName(L("تصميمي"))
            .description(L("صمّمها من التطبيق: الرئيسية ← تصميم الويدجت (الخلفية، الخط، اللون، المحتوى، المحاذاة)."))
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
    }
}
