import WidgetKit
import SwiftUI

// v4.9.9 b48 «اسم اليوم» widget: today's name from the 99 (starting with «الله» on 2026-11-02, the same index as the app,
// Android and the morning notification), with its meaning. Data: the host app's verified asma_names.json (read from the app bundle).

enum AsmaDayW {
    struct Name { let n: Int; let ar: String; let tr: String; let meaning: String }
    static var lang: String { String(Lang.current.rawValue.split(separator: "-").first ?? "ar") }
    static func load() -> (names: [[String: Any]], ui: [String: [String: String]], anchor: String)? {
        let app = Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent()
        let urls = [app.appendingPathComponent("asma_names.json"), Bundle.main.url(forResource: "asma_names", withExtension: "json")].compactMap { $0 }
        for u in urls {
            guard let d = try? Data(contentsOf: u), let o = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
                  let arr = o["names"] as? [[String: Any]], arr.count == 99 else { continue }
            let anchor = (o["day"] as? [String: Any])?["anchor"] as? String ?? "2026-11-02"
            return (arr.sorted { ($0["n"] as? Int ?? 0) < ($1["n"] as? Int ?? 0) }, o["ui"] as? [String: [String: String]] ?? [:], anchor)
        }
        return nil
    }
    static func index(_ anchor: String, _ d: Date) -> Int {
        let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.timeZone = .current; f.dateFormat = "yyyy-MM-dd"
        var g = Calendar(identifier: .gregorian); g.timeZone = .current
        let a = f.date(from: anchor) ?? f.date(from: "2026-11-02") ?? d
        let k = g.dateComponents([.day], from: g.startOfDay(for: a), to: g.startOfDay(for: d)).day ?? 0
        return ((k % 99) + 99) % 99
    }
    static func ui(_ k: String) -> String? { guard let s = load() else { return nil }; return s.ui[lang]?[k] ?? s.ui["ar"]?[k] }
    static func name(_ d: Date) -> (Name, String)? {
        guard let s = load() else { return nil }
        let l = lang
        let e = s.names[index(s.anchor, d)]
        let m = e["meaning"] as? [String: String] ?? [:]
        let trl = e["tr_local"] as? [String: String] ?? [:]
        let title = s.ui[l]?["day_title"] ?? s.ui["ar"]?["day_title"] ?? "اسم اليوم"
        return (Name(n: e["n"] as? Int ?? 1, ar: e["ar"] as? String ?? "", tr: trl[l] ?? (e["tr"] as? String ?? ""),
                     meaning: (m[l]?.isEmpty == false ? m[l] : m["en"]) ?? ""), title)
    }
}

struct AsmaDayEntry: TimelineEntry { let date: Date; let name: AsmaDayW.Name?; let title: String }

struct AsmaDayProvider: TimelineProvider {
    func entry(_ d: Date) -> AsmaDayEntry { let x = AsmaDayW.name(d); return AsmaDayEntry(date: d, name: x?.0, title: x?.1 ?? "اسم اليوم") }
    func placeholder(in context: Context) -> AsmaDayEntry { entry(Date()) }
    func getSnapshot(in context: Context, completion: @escaping (AsmaDayEntry) -> Void) { completion(entry(Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<AsmaDayEntry>) -> Void) {
        let cal = Calendar.current, now = Date()
        var list = [entry(now)]
        for i in 1...3 { if let m = cal.date(byAdding: .day, value: i, to: cal.startOfDay(for: now)) { list.append(entry(m)) } }
        completion(Timeline(entries: list, policy: .atEnd))
    }
}

struct AsmaDayWView: View {
    @Environment(\.widgetFamily) private var family
    let entry: AsmaDayEntry
    private let red = Color(red: 0.898, green: 0.137, blue: 0.239)
    var body: some View {
        content
            .widgetURL(URL(string: "tafaul://asma/day"))
            .widgetBackground16 {
                LinearGradient(colors: [Color(red: 0.10, green: 0.05, blue: 0.08), Color(red: 0.03, green: 0.025, blue: 0.05)], startPoint: .top, endPoint: .bottom)
            }
    }
    @ViewBuilder private var content: some View {
        if let n = entry.name {
            let ar = AsmaDayW.lang == "ar" || AsmaDayW.lang == "ur"
            switch family {
            case .accessoryInline:
                Text(verbatim: n.ar)
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 0) {
                    Text(verbatim: entry.title).font(.system(size: 10.5, weight: .heavy)).opacity(0.75)
                    Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 20)).lineLimit(1).minimumScaleFactor(0.6).widgetAccentable()
                    Text(verbatim: n.meaning).font(.system(size: 11, weight: .medium)).lineLimit(1).opacity(0.8)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            case .systemMedium:
                HStack(spacing: 14) {
                    VStack(spacing: 4) {
                        Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 38)).foregroundColor(.white).lineLimit(1).minimumScaleFactor(0.5)
                        RoundedRectangle(cornerRadius: 2).fill(red).frame(width: 26, height: 2.5)
                        if !ar { Text(verbatim: n.tr).font(.system(size: 13, weight: .semibold)).foregroundColor(.white.opacity(0.8)).lineLimit(1) }
                    }
                    .frame(width: 140)
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 5) { Circle().fill(red).frame(width: 6, height: 6); Text(verbatim: entry.title).font(.system(size: 12, weight: .bold)).foregroundColor(.white.opacity(0.7)) }
                        Text(verbatim: n.meaning).font(.system(size: 14, weight: .medium)).foregroundColor(.white.opacity(0.9)).lineLimit(4).minimumScaleFactor(0.7)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .environment(\.layoutDirection, Lang.direction)
                }
                .environment(\.layoutDirection, .rightToLeft)
            default:
                VStack(spacing: 4) {
                    HStack(spacing: 5) { Circle().fill(red).frame(width: 6, height: 6); Text(verbatim: entry.title).font(.system(size: 11.5, weight: .bold)).foregroundColor(.white.opacity(0.7)) }
                    Spacer(minLength: 0)
                    Text(verbatim: n.ar).font(.custom("Amiri-Regular", size: 34)).foregroundColor(.white).lineLimit(1).minimumScaleFactor(0.5)
                    RoundedRectangle(cornerRadius: 2).fill(red).frame(width: 24, height: 2.5)
                    if !ar { Text(verbatim: n.tr).font(.system(size: 12, weight: .semibold)).foregroundColor(.white.opacity(0.8)).lineLimit(1) }
                    Text(verbatim: n.meaning).font(.system(size: 11.5, weight: .medium)).foregroundColor(.white.opacity(0.75)).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.7)
                    Spacer(minLength: 0)
                }
            }
        } else {
            Text(L("افتح تفاؤل"))
        }
    }
}

struct AsmaDayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TafaulAsmaDay", provider: AsmaDayProvider()) { e in AsmaDayWView(entry: e) }
            .configurationDisplayName(AsmaDayW.name(Date())?.1 ?? "اسم اليوم")
            .description(AsmaDayW.ui("widget_desc") ?? "اسم من أسماء الله الحسنى كل يوم، بمعناه.")
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
    }
}
