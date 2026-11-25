
import SwiftUI
import UserNotifications

struct Habit: Codable, Identifiable, Equatable {
    var id = UUID()
    var name: String
    var emoji: String
    var created = Date()
}

final class HabitStore: ObservableObject {
    static let shared = HabitStore()
    static var presets: [(String, String)] { [
        (L("صدقة"), "💝"), (L("بر الوالدين"), "🤍"), (L("قراءة"), "📖"), (L("رياضة"), "🏃"),
        (L("صلة رحم"), "📞"), (L("الاستغفار"), "📿"), (L("شرب الماء"), "💧"), (L("النوم مبكراً"), "😴"),
    ] }
    private let d = UserDefaults.standard
    @Published var habits: [Habit] { didSet { save() } }
    @Published private(set) var log: [String: [String]] { didSet { save() } }   // day → habit ids done
    @Published var remindOn: Bool {
        didSet {
            d.set(remindOn, forKey: "hab.remOn")
            if remindOn { Notifications.requestPermission() } else { Notifications.reschedule() }
        }
    }
    @Published var remindAt: Date { didSet { d.set(remindAt.timeIntervalSinceReferenceDate, forKey: "hab.rem"); Notifications.reschedule() } }

    init() {
        let d = UserDefaults.standard
        habits = (d.data(forKey: "hab.list")).flatMap { try? JSONDecoder().decode([Habit].self, from: $0) } ?? []
        log = (d.dictionary(forKey: "hab.log") as? [String: [String]]) ?? [:]
        remindOn = d.bool(forKey: "hab.remOn")
        remindAt = d.object(forKey: "hab.rem") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "hab.rem"))
            : (Calendar.current.date(bySettingHour: 21, minute: 0, second: 0, of: Date()) ?? Date())
    }
    private func save() {
        if let data = try? JSONEncoder().encode(habits) { d.set(data, forKey: "hab.list") }
        d.set(log, forKey: "hab.log")
    }

    func add(_ name: String, _ emoji: String) {
        let n = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !n.isEmpty, !habits.contains(where: { $0.name == n }) else { return }
        habits.append(Habit(name: n, emoji: emoji.isEmpty ? "✅" : String(emoji.prefix(2))))
    }
    func delete(_ h: Habit) { habits.removeAll { $0.id == h.id } }

    func done(_ h: Habit, _ day: Date = Date()) -> Bool { log[DayKey.of(day)]?.contains(h.id.uuidString) ?? false }
    var doneToday: Int { habits.filter { done($0) }.count }
    func allDone(_ day: Date = Date()) -> Bool { !habits.isEmpty && habits.allSatisfy { done($0, day) } }

    func toggle(_ h: Habit) {
        let k = DayKey.of(Date())
        let was = allDone()
        var s = log[k] ?? []
        if let i = s.firstIndex(of: h.id.uuidString) { s.remove(at: i) } else { s.append(h.id.uuidString) }
        log[k] = s
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        if !was && allDone() {
            Celebration.shared.fire(title: L("أنجزت كل عاداتك اليوم 🎉"), subtitle: L("{0} من {1} ✅", habits.count.ar, habits.count.ar), withReward: false)
        }
    }

    private var cal: Calendar { Calendar.current }
    /// Consecutive days up to today (or yesterday while today is still open).
    func streak(_ h: Habit) -> Int {
        var day = cal.startOfDay(for: Date())
        if !done(h, day) { day = cal.date(byAdding: .day, value: -1, to: day)! }
        var n = 0
        while done(h, day) && n < 3650 { n += 1; day = cal.date(byAdding: .day, value: -1, to: day)! }
        return n
    }
    func best(_ h: Habit) -> Int {
        var day = cal.startOfDay(for: h.created)
        let end = cal.startOfDay(for: Date())
        if let first = log.keys.min().flatMap(DayKey.date), first < day { day = first }
        var run = 0, best = 0, guardN = 0
        while day <= end && guardN < 3650 {
            if done(h, day) { run += 1; best = max(best, run) } else { run = 0 }
            day = cal.date(byAdding: .day, value: 1, to: day)!; guardN += 1
        }
        return best
    }
    /// Completion between two days (inclusive), counting each habit from the day it was added.
    func rate(from: Date, to: Date, only h: Habit? = nil) -> Double? {
        var day = cal.startOfDay(for: from)
        let end = cal.startOfDay(for: to)
        var due = 0, got = 0
        while day <= end {
            for x in (h.map { [$0] } ?? habits) where cal.startOfDay(for: x.created) <= day {
                due += 1
                if done(x, day) { got += 1 }
            }
            day = cal.date(byAdding: .day, value: 1, to: day)!
        }
        return due == 0 ? nil : Double(got) / Double(due)
    }
    func week(_ h: Habit? = nil) -> Double? { rate(from: cal.date(byAdding: .day, value: -6, to: Date())!, to: Date(), only: h) }
    func month(_ h: Habit? = nil) -> Double? { rate(from: cal.dateInterval(of: .month, for: Date())!.start, to: Date(), only: h) }
}

func pct(_ v: Double?) -> String { v.map { "\(Int(($0 * 100).rounded()).ar)\(Lang.pct)" } ?? "—" }

struct HabitsScreen: View {
    @EnvironmentObject var h: HabitStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var showAdd = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .hikma)
            ScrollView {
                VStack(spacing: 12) {
                    if h.habits.isEmpty {
                        VStack(spacing: 10) {
                            ThemedGlyph(symbol: "checklist", size: 44)
                            Text(L("اختر عاداتك اليومية")).font(.title3.weight(.heavy))
                            Text(L("أضف من القائمة أو عادة خاصة فيك، وسجّلها كل يوم.")).font(.subheadline).opacity(0.75)
                        }
                        .multilineTextAlignment(.center).padding(24).frame(maxWidth: .infinity).glassCard(26)
                    } else {
                        HStack(spacing: 10) {
                            stat("\(h.doneToday.ar)/\(h.habits.count.ar)", L("اليوم"))
                            stat(pct(h.week()), L("هذا الأسبوع"))
                            stat(pct(h.month()), L("هذا الشهر"))
                        }
                        ForEach(h.habits) { x in row(x, fg: fg, accent: accent) }
                    }
                    Button { showAdd.v = true } label: {
                        Label { Text(L("إضافة عادة")) } icon: { ThemedGlyph(symbol: "plus", tile: "habits") }.font(.system(size: 17, weight: .bold)).frame(maxWidth: .infinity).frame(height: 50)
                    }
                    .glassButtonStyle(prominent: true).tint(accent)
                    VStack(spacing: 8) {
                        Toggle(isOn: $h.remindOn) { ThemedLabel(L("تذكير يومي"), symbol: "bell.fill") }
                        if h.remindOn { DatePicker(L("الوقت"), selection: $h.remindAt, displayedComponents: .hourAndMinute) }
                    }
                    .padding(16).glassCard(22)
                    Text(L("محفوظة على جوالك فقط. اضغط مطولاً على العادة لحذفها.")).font(.caption).opacity(0.6)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("عاداتي"))
        .sheet(isPresented: $showAdd.v) { AddHabitSheet().environmentObject(h) }
    }

    private func row(_ x: Habit, fg: Color, accent: Color) -> some View {
        let on = h.done(x)
        return Button { withAnimation(.spring(duration: 0.3)) { h.toggle(x) } } label: {
            HStack(spacing: 12) {
                Text(x.emoji).font(.system(size: 26)).frame(width: 46, height: 46).glassCircle(tint: on ? accent.opacity(0.4) : nil)
                VStack(alignment: .leading, spacing: 3) {
                    Text(x.name).font(.system(size: 17, weight: .bold))
                    Text(verbatim: L("🔥 {0} · الأفضل {1} · الأسبوع {2}", h.streak(x).ar, h.best(x).ar, pct(h.week(x))))
                        .font(.caption.weight(.semibold)).opacity(0.7)
                }
                Spacer()
                Image(systemName: on ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 30, weight: .semibold))
                    .foregroundStyle(on ? accent : fg.opacity(0.4))
                    .symbolReplace16()
            }
            .padding(12)
            .glassCard(22, tint: on ? accent.opacity(0.12) : nil, interactive: true)
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button(role: .destructive) { withAnimation { h.delete(x) } } label: { Label(L("حذف العادة"), systemImage: "trash") }
        }
    }

    private func stat(_ v: String, _ t: String) -> some View {
        VStack(spacing: 3) {
            Text(v).font(.system(size: 21, weight: .heavy, design: .rounded)).monospacedDigit()
            Text(t).font(.caption.weight(.semibold)).opacity(0.7)
        }
        .frame(maxWidth: .infinity).frame(height: 70).glassCard(18)
    }
}

final class HabitDraft: ObservableObject { @Published var name = ""; @Published var emoji = "⭐" }

struct AddHabitSheet: View {
    @EnvironmentObject var h: HabitStore
    @Environment(\.dismiss) private var dismiss
    @StateObject private var draft = HabitDraft()
    private let emojis = ["⭐", "🌱", "🕌", "🤲", "📚", "🚶", "🥗", "🧹", "💪", "🌙", "☀️", "❤️"]

    var body: some View {
        NavigationStack {
            Form {
                Section(header: ThemedHeader(L("من القائمة"), symbol: "checklist")) {
                    ForEach(HabitStore.presets, id: \.0) { p in
                        let has = h.habits.contains { $0.name == p.0 }
                        Button { h.add(p.0, p.1); dismiss() } label: {
                            HStack { Text(p.1); Text(p.0).foregroundStyle(.primary); Spacer(); if has { Image(systemName: "checkmark") } }
                        }
                        .disabled(has)
                    }
                }
                Section(header: ThemedHeader(L("عادة خاصة"), symbol: "sparkles")) {
                    TextField(L("اسم العادة"), text: $draft.name)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack {
                            ForEach(emojis, id: \.self) { e in
                                Button { draft.emoji = e } label: {
                                    Text(e).font(.title2).padding(6)
                                        .background(draft.emoji == e ? Color.accentColor.opacity(0.3) : .clear, in: Circle())
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                    TextField(L("أو اكتب إيموجي"), text: $draft.emoji)
                    Button(L("إضافة")) { h.add(draft.name, draft.emoji); dismiss() }
                        .disabled(draft.name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .navigationTitle(L("إضافة عادة"))
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إلغاء")) { dismiss() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}

/// Compact block for the تقدّمي screen.
struct HabitsSummary: View {
    @EnvironmentObject var h: HabitStore
    var accent: Color
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(L("عاداتي")).font(.headline)
                Spacer()
                NavigationLink { HabitsScreen() } label: { Label(L("فتح"), systemImage: "chevron.forward").labelStyle(.titleOnly).font(.subheadline.weight(.bold)) }
            }
            if h.habits.isEmpty {
                Text(L("ما أضفت عادات بعد")).opacity(0.7)
            } else {
                HStack {
                    Text(verbatim: L("اليوم {0}/{1}", h.doneToday.ar, h.habits.count.ar))
                    Spacer()
                    Text(verbatim: L("الأسبوع {0}", pct(h.week())))
                    Spacer()
                    Text(verbatim: L("الشهر {0}", pct(h.month())))
                }
                .font(.system(size: 14, weight: .bold)).monospacedDigit()
                ProgressView(value: h.month() ?? 0).tint(accent)
                ForEach(h.habits) { x in
                    HStack {
                        Text(verbatim: "\(x.emoji) \(x.name)").font(.system(size: 14, weight: .semibold))
                        Spacer()
                        Text(verbatim: L("🔥 {0} · الأفضل {1}", h.streak(x).ar, h.best(x).ar)).font(.caption.weight(.semibold)).opacity(0.75)
                    }
                }
            }
        }
        .padding(16).glassCard(24)
    }
}
