
import SwiftUI
import WidgetKit
import AppIntents     // weak-linked (-weak_framework AppIntents)

// v5.0 b49 «ودجت التسبيح»: an interactive tasbeeh counter. iOS 17+: the button counts right on the home screen through an App Intent
// (the counter is shared with the app through TsbShared). iOS 16, or no shared Keychain group on this install: a tap opens the app and
// counts there (tafaul://tsb/inc). NOTE: the App Intents metadata that Xcode normally generates is hand-written in this build
// (Metadata.appintents) — untested on a device; if the button does nothing, the whole widget still opens the app and counts.
private let tsbAdhkar = ["سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لاَ إِلَهَ إِلاَّ اللَّهُ", "أَسْتَغْفِرُ اللَّهَ"]

@available(iOS 17.0, *)
struct TsbIncIntent: AppIntent {
    static var title: LocalizedStringResource = "Tasbeeh +1"
    static var openAppWhenRun: Bool = false
    static var isDiscoverable: Bool = false
    init() {}
    func perform() async throws -> some IntentResult {
        _ = TsbShared.increment()
        return .result()
    }
}

struct TsbTapEntry: TimelineEntry { let date: Date; let s: TsbShared.State?; let shared: Bool }

struct TsbTapProvider: TimelineProvider {
    func placeholder(in context: Context) -> TsbTapEntry { TsbTapEntry(date: Date(), s: TsbShared.State(count: 12, total: 1234, rounds: 3, target: 33, sel: 0, at: 0), shared: true) }
    func getSnapshot(in context: Context, completion: @escaping (TsbTapEntry) -> Void) { completion(context.isPreview ? placeholder(in: context) : entry()) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<TsbTapEntry>) -> Void) {
        completion(Timeline(entries: [entry()], policy: .after(Date().addingTimeInterval(6 * 3600))))
    }
    private func entry() -> TsbTapEntry { TsbTapEntry(date: Date(), s: TsbShared.state(), shared: TsbShared.canShare) }
}

struct TsbTapView: View {
    let e: TsbTapEntry
    @Environment(\.widgetFamily) private var family
    var body: some View {
        let s = e.s ?? TsbShared.State(count: 0, total: 0, rounds: 0, target: 33, sel: 0, at: 0)
        let text = tsbAdhkar[min(max(s.sel, 0), tsbAdhkar.count - 1)]
        let ring = ZStack {
            Circle().stroke(Color.white.opacity(0.2), lineWidth: 7)
            Circle().trim(from: 0, to: CGFloat(Double(s.count) / Double(max(1, s.target)))).stroke(Color(red: 1, green: 0.8, blue: 0.35), style: StrokeStyle(lineWidth: 7, lineCap: .round)).rotationEffect(.degrees(-90))
            VStack(spacing: 0) {
                Text(verbatim: wAr(s.count)).font(.system(size: 30, weight: .heavy, design: .rounded)).monospacedDigit()
                Text(verbatim: "/ " + wAr(s.target)).font(.system(size: 11, weight: .semibold)).opacity(0.75)
            }
        }
        let content = VStack(spacing: 6) {
            Text(verbatim: text).font(.system(size: family == .systemSmall ? 14 : 17, weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
            if family == .systemSmall { ring.frame(width: 84, height: 84) }
            else { HStack(spacing: 16) { ring.frame(width: 92, height: 92); VStack(alignment: .leading, spacing: 4) { Text(verbatim: wL("اضغط للتسبيح")).font(.headline); Text(verbatim: wL("الدورات {0}").replacingOccurrences(of: "{0}", with: wAr(s.rounds))).font(.footnote).opacity(0.8) } } }
        }
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        Group {
            if #available(iOS 17.0, *), e.shared {
                Button(intent: TsbIncIntent()) { content }.buttonStyle(.plain)
            } else {
                content
            }
        }
        .widgetURL(URL(string: e.shared ? "tafaul://tsb/open" : "tafaul://tsb/inc"))
        .tsbBackground()
    }
    private func wAr(_ n: Int) -> String { String(String(n).unicodeScalars.map { Character(Unicode.Scalar($0.value - 48 + 0x0660)!) }) }
    private func wL(_ k: String) -> String { L(k) }
}

private extension View {
    @ViewBuilder func tsbBackground() -> some View {
        let g = LinearGradient(colors: [Color(red: 0.05, green: 0.42, blue: 0.36), Color(red: 0.03, green: 0.25, blue: 0.22)], startPoint: .topLeading, endPoint: .bottomTrailing)
        if #available(iOS 17.0, *) { self.containerBackground(for: .widget) { g } } else { self.background(g) }
    }
}

struct TsbTapWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TsbTap62", provider: TsbTapProvider()) { e in TsbTapView(e: e) }
            .configurationDisplayName(L("تسبيح"))
            .description(L("اضغط للتسبيح"))
            .supportedFamilies([.systemSmall, .systemMedium])
    }
}
