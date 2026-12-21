import WidgetKit
import SwiftUI
import UIKit

// MARK: - v3.10 b20: Lock Screen moon + الإقلاع counter widgets

private func wnum(_ n: Int) -> String {
    let f = NumberFormatter(); f.locale = Lang.locale
    return f.string(from: NSNumber(value: n)) ?? "\(n)"
}

// MARK: moon (offline, same formula as the app; astronomical only — no Hijri claim)

struct MoonEntry: TimelineEntry {
    let date: Date
    let moon: MoonPhase
    let daysToFull: Int
}

struct MoonProvider: TimelineProvider {
    func entry(_ d: Date) -> MoonEntry { MoonEntry(date: d, moon: MoonPhase.at(d), daysToFull: MoonPhase.daysToFull(from: d)) }
    func placeholder(in context: Context) -> MoonEntry { entry(Date()) }
    func getSnapshot(in context: Context, completion: @escaping (MoonEntry) -> Void) { completion(entry(Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<MoonEntry>) -> Void) {
        let now = Date()
        var dates = (0..<8).map { now.addingTimeInterval(Double($0) * 6 * 3600) }     // every 6 h for 2 days
        let cal = Calendar.current
        for i in 1...2 { if let m = cal.date(byAdding: .day, value: i, to: cal.startOfDay(for: now)) { dates.append(m) } }   // + midnights
        dates.sort()
        completion(Timeline(entries: dates.map(entry), policy: .atEnd))
    }
}

/// v3.10 b21 Home Screen disc: the app's NASA LRO photo (read from the app bundle) shaded by MoonShadow, else the drawn glyph.
struct MoonDisc: View {
    let phase: Double
    static let photo: UIImage? = {
        let host = Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent()
        for b in [host, Bundle.main.bundleURL] {
            if let i = UIImage(contentsOfFile: b.appendingPathComponent("Decor/moon_photo@3x.png").path) ?? UIImage(contentsOfFile: b.appendingPathComponent("moon_photo@3x.png").path) {
                // widgets have a small memory budget: keep a 240 px copy
                let side: CGFloat = 240
                let r = UIGraphicsImageRenderer(size: CGSize(width: side, height: side))
                return r.image { _ in i.draw(in: CGRect(x: 0, y: 0, width: side, height: side)) }
            }
        }
        return nil
    }()
    var body: some View {
        ZStack {
            if let ui = MoonDisc.photo {
                Image(uiImage: ui).resizable().scaledToFill().clipShape(Circle())
            } else {
                Circle().fill(Color(white: 0.85))
            }
            MoonShadow(phase: phase).fill(Color.black.opacity(0.80))
            Circle().stroke(Color.white.opacity(0.25), lineWidth: 1)
        }
        .aspectRatio(1, contentMode: .fit)
        .shadow(color: .white.opacity(0.15), radius: 8)
    }
}

/// The disc: lit part bright, dark part dim (Lock Screen vibrancy turns brightness into opacity).
struct MoonGlyph: View {
    let phase: Double
    var body: some View {
        ZStack {
            Circle().fill(Color.white)
            MoonShadow(phase: phase).fill(Color.black.opacity(0.82))
            Circle().stroke(Color.white.opacity(0.5), lineWidth: 1)
        }
        .aspectRatio(1, contentMode: .fit)
    }
}

struct MoonWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: MoonEntry

    private var fullText: String {
        entry.daysToFull == 0 ? L("البدر الليلة") : L("البدر بعد {0} أيام", wnum(entry.daysToFull))
    }

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://moon"))
            .widgetBackground16 {
                if family == .systemSmall || family == .systemMedium {
                    LinearGradient(colors: [Color(red: 0.07, green: 0.09, blue: 0.20), Color(red: 0.01, green: 0.02, blue: 0.07)],
                                   startPoint: .top, endPoint: .bottom)
                } else { Color.clear }
            }
    }

    @ViewBuilder private var content: some View {
        switch family {
        case .systemSmall:
            VStack(spacing: 6) {
                MoonDisc(phase: entry.moon.phase).frame(width: 74, height: 74)
                Text(entry.moon.name).font(.system(size: 15, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                Text(L("الإضاءة {0}٪", wnum(entry.moon.percent))).font(.system(size: 12, weight: .semibold)).opacity(0.8).lineLimit(1)
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        case .systemMedium:
            HStack(spacing: 16) {
                MoonDisc(phase: entry.moon.phase).frame(width: 104, height: 104)
                VStack(alignment: .leading, spacing: 5) {
                    Label(L("حالة القمر"), systemImage: "moon.stars.fill").font(.system(size: 12, weight: .bold)).opacity(0.75)
                    Text(entry.moon.name).font(.system(size: 21, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                    Text(L("الإضاءة {0}٪", wnum(entry.moon.percent))).font(.system(size: 14, weight: .semibold)).opacity(0.9)
                    Text(fullText).font(.system(size: 14, weight: .semibold)).opacity(0.9).lineLimit(1).minimumScaleFactor(0.7)
                    Text(L("حساب فلكي تقريبي")).font(.system(size: 10, weight: .medium)).opacity(0.55)
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(.white)
        case .accessoryInline:
            Text(verbatim: "🌙 " + entry.moon.name + " · " + wnum(entry.moon.percent) + "٪")
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                VStack(spacing: 1) {
                    MoonGlyph(phase: entry.moon.phase).frame(width: 30, height: 30)
                    Text(verbatim: wnum(entry.moon.percent) + "٪").font(.system(size: 11, weight: .bold)).monospacedDigit()
                }
            }
        default:
            HStack(spacing: 8) {
                MoonGlyph(phase: entry.moon.phase).frame(width: 40, height: 40)
                VStack(alignment: .leading, spacing: 1) {
                    Text(entry.moon.name).font(.system(size: 16, weight: .heavy)).widgetAccentable().lineLimit(1).minimumScaleFactor(0.7)
                    Text(L("الإضاءة {0}٪", wnum(entry.moon.percent))).font(.system(size: 12, weight: .semibold)).opacity(0.85).lineLimit(1)
                    Text(fullText).font(.system(size: 12, weight: .semibold)).opacity(0.85).lineLimit(1).minimumScaleFactor(0.7)
                }
                Spacer(minLength: 0)
            }
        }
    }
}

struct MoonLockWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulMoon", provider: MoonProvider()) { e in MoonWidgetView(entry: e) }
            .configurationDisplayName(L("حالة القمر"))
            .description(L("طور القمر ونسبة إضاءته — حساب فلكي تقريبي على جهازك."))
            .supportedFamilies([.accessoryCircular, .accessoryRectangular, .accessoryInline, .systemSmall, .systemMedium])   // b21: + Home Screen
    }
}

// MARK: الإقلاع counter (data only when the section has no passcode / Face ID lock)

struct QuitItem { let name: String; let start: Date; let goal: Int
    func days(at d: Date) -> Int { max(0, Int(d.timeIntervalSince(start) / 86400)) }
}

struct QuitEntry: TimelineEntry {
    let date: Date
    let locked: Bool
    let items: [QuitItem]
    let known: Bool
}

struct QuitProvider: TimelineProvider {
    func read(_ d: Date) -> QuitEntry {
        guard let w = SharedSettings.value("quit.widget") as? [String: Any] else { return QuitEntry(date: d, locked: false, items: [], known: false) }
        let locked = (w["locked"] as? Bool) ?? true
        if locked { return QuitEntry(date: d, locked: true, items: [], known: true) }
        let items = ((w["items"] as? [[String: Any]]) ?? []).compactMap { o -> QuitItem? in
            guard let n = o["name"] as? String, let s = (o["start"] as? NSNumber)?.doubleValue else { return nil }
            return QuitItem(name: n, start: Date(timeIntervalSince1970: s), goal: (o["goal"] as? NSNumber)?.intValue ?? 30)
        }
        return QuitEntry(date: d, locked: false, items: items, known: true)
    }
    func placeholder(in context: Context) -> QuitEntry { QuitEntry(date: Date(), locked: false, items: [QuitItem(name: L("الإقلاع"), start: Date().addingTimeInterval(-12 * 86400), goal: 30)], known: true) }
    func getSnapshot(in context: Context, completion: @escaping (QuitEntry) -> Void) {
        let e = read(Date())
        // v3.10 b21: the widget gallery shows a sample when nothing has reached the widget yet
        completion(context.isPreview && !e.known ? placeholder(in: context) : e)
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<QuitEntry>) -> Void) {
        let now = Date()
        let base = read(now)
        // hourly for a day (a day count turns over at the counter's own start time), then ask again
        let entries = (0..<24).map { i in QuitEntry(date: now.addingTimeInterval(Double(i) * 3600), locked: base.locked, items: base.items, known: base.known) }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct QuitWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: QuitEntry

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://quit"))
            .widgetBackground16 {
                if family == .systemSmall || family == .systemMedium {
                    LinearGradient(colors: [Color(red: 0.16, green: 0.55, blue: 0.47), Color(red: 0.07, green: 0.30, blue: 0.30)],
                                   startPoint: .topLeading, endPoint: .bottomTrailing)
                } else { Color.clear }
            }
    }

    private var isHome: Bool { family == .systemSmall || family == .systemMedium }

    @ViewBuilder private var content: some View {
        if entry.locked {
            locked
        } else if entry.items.isEmpty {
            switch family {
            case .accessoryCircular: ZStack { AccessoryWidgetBackground(); Image(systemName: "leaf.fill").font(.system(size: 20)) }
            default:
                VStack(alignment: .leading, spacing: 4) {
                    Label(L("الإقلاع"), systemImage: "leaf.fill").font(.system(size: 13, weight: .bold))
                    Text(entry.known ? L("لا يوجد عداد — أضفه من التطبيق") : L("افتح تفاؤل مرة ليصل العداد للأداة"))
                        .font(.system(size: 12, weight: .semibold)).opacity(0.85)
                }
                .foregroundStyle(isHome ? Color.white : Color.primary)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            counters
        }
    }

    @ViewBuilder private var locked: some View {
        switch family {
        case .accessoryCircular:
            ZStack { AccessoryWidgetBackground(); Image(systemName: "lock.fill").font(.system(size: 20, weight: .semibold)) }
        default:
            VStack(alignment: .leading, spacing: 4) {
                Label(L("الإقلاع"), systemImage: "leaf.fill").font(.system(size: 13, weight: .bold)).opacity(0.85)
                Text(L("مقفل 🔒 — افتح التطبيق")).font(.system(size: 14, weight: .heavy)).lineLimit(2).minimumScaleFactor(0.7)
            }
            .foregroundStyle(isHome ? Color.white : Color.primary)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    @ViewBuilder private var counters: some View {
        let first = entry.items[0]
        let d = first.days(at: entry.date)
        switch family {
        case .accessoryCircular:
            Gauge(value: Double(min(d, first.goal)), in: 0...Double(max(first.goal, 1))) {
                Image(systemName: "leaf.fill")
            } currentValueLabel: {
                Text(verbatim: wnum(d)).font(.system(size: 16, weight: .heavy)).monospacedDigit()
            }
            .gaugeStyle(.accessoryCircular)
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                Text(verbatim: first.name).font(.system(size: 12, weight: .semibold)).opacity(0.8).lineLimit(1)
                Text(L("{0} يوم", wnum(d))).font(.system(size: 20, weight: .heavy)).widgetAccentable().monospacedDigit()
                Text(L("الهدف {0} يوم", wnum(first.goal))).font(.system(size: 11, weight: .semibold)).opacity(0.75)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        case .systemMedium:
            VStack(alignment: .leading, spacing: 8) {
                Label(L("الإقلاع"), systemImage: "leaf.fill").font(.system(size: 13, weight: .bold)).opacity(0.9)
                ForEach(Array(entry.items.prefix(3).enumerated()), id: \.offset) { _, it in
                    HStack {
                        Text(verbatim: it.name).font(.system(size: 14, weight: .semibold)).lineLimit(1)
                        Spacer()
                        Text(L("{0} يوم", wnum(it.days(at: entry.date)))).font(.system(size: 17, weight: .heavy)).monospacedDigit()
                    }
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(.white)
        default:
            VStack(alignment: .leading, spacing: 4) {
                Label(L("الإقلاع"), systemImage: "leaf.fill").font(.system(size: 12, weight: .bold)).opacity(0.9)
                Spacer(minLength: 0)
                Text(verbatim: wnum(d)).font(.system(size: 44, weight: .heavy, design: .rounded)).monospacedDigit().minimumScaleFactor(0.6)
                Text(L("يوم")).font(.system(size: 13, weight: .bold)).opacity(0.9)
                Text(verbatim: first.name).font(.system(size: 12, weight: .semibold)).opacity(0.8).lineLimit(1)
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

struct QuitCounterWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulQuit", provider: QuitProvider()) { e in QuitWidgetView(entry: e) }
            .configurationDisplayName(L("عداد الإقلاع"))
            .description(L("أيام الإقلاع على الشاشة والقفل. يظهر فقط إذا كان قسم الإقلاع بدون قفل."))
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}
