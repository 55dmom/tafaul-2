
import SwiftUI
import UIKit

// MARK: - v4.1 b24 «هدف اليوم»: a daily good-deeds checklist (his ask, Oct 23 5:35 PM). Separate from «عاداتي» and
// «تحدي الأسبوع». The streak is WEEKLY: a week (Saturday–Friday) counts when every chosen goal was done on at least
// DailyGoalsStore.daysPerWeek days of its 7; the streak is consecutive counted weeks, so one missed day never breaks it.
// Saved on this phone only (Application Support/goals/goals.json). Reminder ON by default at 21:00
// (UserDefaults "goals.remOn" / "goals.rem"). Not in SyncKeys.

struct DGoal: Codable, Identifiable, Equatable {
    var id: String
    var custom: String?        // nil = a preset (title from its id, translated)
    var on: Bool
    var title: String { custom ?? DailyGoalsStore.presetTitle(id) }
    var emoji: String { custom == nil ? DailyGoalsStore.presetEmoji(id) : "⭐️" }
}

struct DDay: Codable, Equatable {
    var active: [String]       // goals chosen that day
    var done: [String]
    var complete: Bool { !active.isEmpty && Set(active).isSubset(of: Set(done)) }
}

final class DailyGoalsStore: ObservableObject {
    static let shared = DailyGoalsStore()
    /// A week counts as achieved when all goals were done on at least this many of its 7 days.
    static let daysPerWeek = 5

    /// (id, Arabic title, emoji, on by default). His seven first, then three neutral extras.
    static let presets: [(String, String, String, Bool)] = [
        ("sadaqa", "صدقة", "💝", true),
        ("feed", "إطعام مسكين", "🍲", true),
        ("gift", "تهدي هدية", "🎁", true),
        ("respect", "تعامل الناس باحترام", "🤝", true),
        ("noinsult", "ما تشتم اليوم", "🤐", true),
        ("nocurse", "ما تلعن اليوم", "🕊️", true),
        ("nolie", "ما تكذب اليوم", "💬", true),
        ("family", "برّ الوالدين / تتصل بأهلك", "📞", false),
        ("smile", "تبتسم في وجه أحد", "😊", false),
        ("help", "تساعد أحد", "🙌", false),
    ]
    static func presetTitle(_ id: String) -> String {
        switch id {
        case "sadaqa": return L("صدقة")
        case "feed": return L("إطعام مسكين")
        case "gift": return L("تهدي هدية")
        case "respect": return L("تعامل الناس باحترام")
        case "noinsult": return L("ما تشتم اليوم")
        case "nocurse": return L("ما تلعن اليوم")
        case "nolie": return L("ما تكذب اليوم")
        case "family": return L("برّ الوالدين / تتصل بأهلك")
        case "smile": return L("تبتسم في وجه أحد")
        case "help": return L("تساعد أحد")
        default: return id
        }
    }
    static func presetEmoji(_ id: String) -> String { presets.first { $0.0 == id }?.2 ?? "⭐️" }

    @Published private(set) var goals: [DGoal] = []
    @Published private(set) var days: [String: DDay] = [:]
    @Published var remindOn: Bool {
        didSet {
            UserDefaults.standard.set(remindOn, forKey: "goals.remOn")
            if remindOn { Notifications.requestPermission() } else { Notifications.reschedule() }
        }
    }
    @Published var remindAt: Date {
        didSet { UserDefaults.standard.set(remindAt.timeIntervalSinceReferenceDate, forKey: "goals.rem"); Notifications.reschedule() }
    }

    private struct File: Codable { var goals: [DGoal]; var days: [String: DDay] }
    private let url = Backend.dir("goals").appendingPathComponent("goals.json")

    init() {
        let d = UserDefaults.standard
        remindOn = d.object(forKey: "goals.remOn") == nil ? true : d.bool(forKey: "goals.remOn")
        remindAt = d.object(forKey: "goals.rem") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "goals.rem")) : v41Time(21, 0)
        if let data = try? Data(contentsOf: url), let f = try? JSONDecoder().decode(File.self, from: data) {
            goals = f.goals
            days = f.days
        }
        // presets added in later versions appear (off) at the end; the first run gets his seven on
        let have = Set(goals.map(\.id))
        let first = goals.isEmpty
        for p in DailyGoalsStore.presets where !have.contains(p.0) {
            goals.append(DGoal(id: p.0, custom: nil, on: first ? p.3 : false))
        }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(File(goals: goals, days: days)) { try? data.write(to: url, options: .atomic) }
    }

    var chosen: [DGoal] { goals.filter(\.on) }
    var todayKey: String { DayKey.of(Date()) }

    func isDone(_ g: DGoal) -> Bool { days[todayKey]?.done.contains(g.id) ?? false }
    var doneToday: Int { chosen.filter { isDone($0) }.count }

    /// Today's record follows the current choice of goals; past days keep what was chosen then.
    private func touchToday() {
        let k = todayKey
        var d = days[k] ?? DDay(active: [], done: [])
        d.active = chosen.map(\.id)
        d.done = d.done.filter { d.active.contains($0) }
        if d.active.isEmpty && d.done.isEmpty { days[k] = nil } else { days[k] = d }
    }

    func toggle(_ g: DGoal) {
        let k = todayKey
        var d = days[k] ?? DDay(active: chosen.map(\.id), done: [])
        let wasComplete = d.complete
        if let i = d.done.firstIndex(of: g.id) { d.done.remove(at: i) } else { d.done.append(g.id) }
        d.active = chosen.map(\.id)
        days[k] = d
        save()
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        if !wasComplete && d.complete {
            Celebration.shared.fire(title: L("أنجزت أهداف اليوم 🎉"), subtitle: L("هذا الأسبوع: {0}/٧ أيام", weekDays().ar), withReward: false)
        }
    }

    func setOn(_ id: String, _ on: Bool) {
        guard let i = goals.firstIndex(where: { $0.id == id }) else { return }
        goals[i].on = on
        touchToday()
        save()
    }
    func addCustom(_ title: String) {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        goals.append(DGoal(id: "c-" + UUID().uuidString.lowercased().prefix(8), custom: String(t.prefix(80)), on: true))
        touchToday()
        save()
    }
    func remove(_ id: String) {
        guard let i = goals.firstIndex(where: { $0.id == id }), goals[i].custom != nil else { return }
        goals.remove(at: i)
        touchToday()
        save()
    }

    // MARK: weeks (Saturday … Friday)

    static var weekCal: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = .current
        c.firstWeekday = 7            // Saturday
        return c
    }
    static func weekStart(_ d: Date) -> Date {
        weekCal.dateInterval(of: .weekOfYear, for: d)?.start ?? Calendar.current.startOfDay(for: d)
    }
    /// Completed days in the week that holds `d`.
    func weekDays(_ d: Date = Date()) -> Int {
        let s = DailyGoalsStore.weekStart(d)
        return (0..<7).filter { days[DayKey.of(s.addingDays($0))]?.complete == true }.count
    }
    func achieved(_ weekOf: Date) -> Bool { weekDays(weekOf) >= DailyGoalsStore.daysPerWeek }

    /// Consecutive achieved weeks; the week in progress counts once achieved and never breaks the streak before it ends.
    var streak: Int {
        var w = DailyGoalsStore.weekStart(Date())
        var n = 0
        if achieved(w) { n = 1 }
        w = w.addingDays(-7)
        var guardN = 0
        while achieved(w) && guardN < 520 { n += 1; w = w.addingDays(-7); guardN += 1 }
        return n
    }

    /// The last weeks with any record (newest first, the current week included).
    func recentWeeks(_ count: Int = 8) -> [Date] {
        let cur = DailyGoalsStore.weekStart(Date())
        return (0..<count).map { cur.addingDays(-7 * $0) }
    }
}

final class GoalsModel: ObservableObject {
    @Published var editing = false
    @Published var newTitle = ""
}

struct DailyGoalsView: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var s = DailyGoalsStore.shared
    @StateObject private var m = GoalsModel()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .akhlaq)
            ScrollView {
                VStack(spacing: 12) {
                    summary(accent)
                    if s.chosen.isEmpty {
                        VStack(spacing: 10) {
                            ThemedGlyph(symbol: "target", size: 40)
                            Text(L("اختر أهدافك اليومية")).font(.headline)
                            Button { m.editing = true } label: { Text(L("اختيار الأهداف")).font(.headline) }
                        }
                        .padding(22).frame(maxWidth: .infinity).glassCard(24)
                    } else {
                        VStack(spacing: 8) {
                            HStack {
                                Text(L("أهداف اليوم")).font(.headline)
                                Spacer()
                                Text(verbatim: "\(s.doneToday.ar)/\(s.chosen.count.ar)").font(.subheadline.weight(.bold)).opacity(0.75)
                            }
                            ForEach(s.chosen) { g in row(g, fg, accent) }
                        }
                        .padding(16).glassCard(24)
                    }
                    Button { m.editing = true } label: {
                        Label(L("تعديل الأهداف"), systemImage: "slider.horizontal.3").font(.system(size: 16, weight: .bold))
                            .frame(maxWidth: .infinity).frame(height: 46)
                    }
                    .glassButtonStyle()
                    weeksCard(accent)
                    VStack(spacing: 8) {
                        Toggle(isOn: $s.remindOn) { ThemedLabel(L("تذكير يومي"), symbol: "bell.fill") }
                        if s.remindOn { DatePicker(L("الوقت"), selection: $s.remindAt, displayedComponents: .hourAndMinute) }
                    }
                    .padding(16).glassCard(22)
                    Text(L("تُحفظ على جوالك. يُحسب الأسبوع (السبت–الجمعة) إذا أنجزت كل أهدافك في {0} أيام منه على الأقل، فلا تنقطع السلسلة بيوم واحد.", DailyGoalsStore.daysPerWeek.ar))
                        .font(.caption).opacity(0.6).multilineTextAlignment(.center)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("هدف اليوم"))
        .sheet(isPresented: $m.editing) { GoalsEditor().environmentObject(theme) }
    }

    private func summary(_ accent: Color) -> some View {
        HStack(spacing: 10) {
            stat(L("🔥 {0} أسبوع", s.streak.ar), L("السلسلة"))
            stat(L("{0}/٧ أيام", s.weekDays().ar), L("هذا الأسبوع"))
            stat("\(s.doneToday.ar)/\(s.chosen.count.ar)", L("اليوم"))
        }
    }
    private func stat(_ v: String, _ t: String) -> some View {
        VStack(spacing: 4) {
            Text(verbatim: v).font(.system(size: 17, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
            Text(verbatim: t).font(.caption.weight(.semibold)).opacity(0.7)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 12).glassCard(18)
    }

    private func row(_ g: DGoal, _ fg: Color, _ accent: Color) -> some View {
        let on = s.isDone(g)
        return Button { withAnimation(.spring(duration: 0.3)) { s.toggle(g) } } label: {
            HStack(spacing: 12) {
                Text(verbatim: g.emoji).font(.system(size: 24)).frame(width: 42, height: 42).glassCircle(tint: on ? accent.opacity(0.4) : nil)
                Text(verbatim: g.title).font(.system(size: 16, weight: .bold)).multilineTextAlignment(.leading)
                Spacer()
                Image(systemName: on ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 28, weight: .semibold))
                    .foregroundStyle(on ? accent : fg.opacity(0.4))
                    .symbolReplace16()
            }
            .padding(10)
            .glassCard(20, tint: on ? accent.opacity(0.12) : nil, interactive: true)
        }
        .buttonStyle(.plain)
    }

    private func weeksCard(_ accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(L("الأسابيع")).font(.headline)
            ForEach(s.recentWeeks(), id: \.self) { w in
                let n = s.weekDays(w)
                let ok = n >= DailyGoalsStore.daysPerWeek
                let isCur = w == DailyGoalsStore.weekStart(Date())
                HStack(spacing: 10) {
                    Image(systemName: ok ? "checkmark.seal.fill" : (isCur ? "hourglass" : "circle"))
                        .foregroundStyle(ok ? Color.green : (isCur ? accent : Color.secondary))
                    Text(verbatim: isCur ? L("هذا الأسبوع") : L("أسبوع {0}", KhatmaStore.dateText(w)))
                        .font(.subheadline.weight(isCur ? .bold : .semibold)).lineLimit(1)
                    Spacer()
                    HStack(spacing: 3) {
                        ForEach(0..<7, id: \.self) { i in
                            let day = w.addingDays(i)
                            let c = s.days[DayKey.of(day)]?.complete == true
                            Circle().fill(c ? accent : Color.primary.opacity(day > Date() ? 0.06 : 0.15)).frame(width: 9, height: 9)
                        }
                    }
                    .environment(\.layoutDirection, Lang.direction)
                    Text(verbatim: L("{0}/٧", n.ar)).font(.caption.weight(.bold)).monospacedDigit().frame(minWidth: 30)
                }
            }
        }
        .padding(16).glassCard(24)
    }
}

struct GoalsEditor: View {
    @ObservedObject private var s = DailyGoalsStore.shared
    @StateObject private var newTitle = Box("")
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    ForEach(s.goals) { g in
                        Toggle(isOn: Binding(get: { g.on }, set: { s.setOn(g.id, $0) })) {
                            HStack(spacing: 10) {
                                Text(verbatim: g.emoji)
                                Text(verbatim: g.title)
                            }
                        }
                        .swipeActions {
                            if g.custom != nil {
                                Button(role: .destructive) { s.remove(g.id) } label: { Label(L("حذف"), systemImage: "trash") }
                            }
                        }
                    }
                } header: {
                    Text(L("اختر أهدافك"))
                } footer: {
                    Text(L("اسحب الهدف الخاص لحذفه."))
                }
                Section {
                    HStack {
                        TextField(L("هدف خاص فيك…"), text: $newTitle.v)
                        Button {
                            s.addCustom(newTitle.v)
                            newTitle.v = ""
                        } label: { Image(systemName: "plus.circle.fill").font(.title3) }
                        .disabled(newTitle.v.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                } header: {
                    Text(L("إضافة هدف"))
                }
            }
            .navigationTitle(L("تعديل الأهداف"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(L("تم")) { dismiss() }.font(.headline) }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}
