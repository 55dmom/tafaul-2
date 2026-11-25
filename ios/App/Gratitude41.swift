
import SwiftUI
import UIKit

// MARK: - v4.1 b24 «نِعم اليوم»: three short lines a day about the good things that happened.
// PRIVATE: saved only in this phone's Application Support/gratitude/gratitude.json. Never in UserDefaults, never in
// SyncKeys, never sent to the server or the account sync — there is no network code in this file.
// Reminder settings (default off) in UserDefaults "grat.remOn" / "grat.rem".

struct GratDay: Codable, Identifiable, Equatable {
    var id: String             // yyyy-MM-dd (DayKey)
    var lines: [String]
    var updated: Double
    var nonEmpty: [String] { lines.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty } }
}

final class GratitudeStore: ObservableObject {
    static let shared = GratitudeStore()
    static let lineCount = 3
    @Published private(set) var days: [GratDay] = []      // newest first
    @Published var remindOn: Bool {
        didSet {
            UserDefaults.standard.set(remindOn, forKey: "grat.remOn")
            if remindOn { Notifications.requestPermission() } else { Notifications.reschedule() }
        }
    }
    @Published var remindAt: Date {
        didSet { UserDefaults.standard.set(remindAt.timeIntervalSinceReferenceDate, forKey: "grat.rem"); Notifications.reschedule() }
    }
    private let url = Backend.dir("gratitude").appendingPathComponent("gratitude.json")

    init() {
        let d = UserDefaults.standard
        remindOn = d.bool(forKey: "grat.remOn")
        remindAt = d.object(forKey: "grat.rem") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "grat.rem")) : v41Time(21, 30)
        if let data = try? Data(contentsOf: url), let list = try? JSONDecoder().decode([GratDay].self, from: data) {
            days = list.sorted { $0.id > $1.id }
        }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(days) {
            try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        }
    }

    func day(_ key: String) -> GratDay? { days.first { $0.id == key } }
    var todayKey: String { DayKey.of(Date()) }

    func set(_ key: String, lines: [String]) {
        let clean = lines.prefix(GratitudeStore.lineCount).map { String($0.prefix(300)) }
        if clean.allSatisfy({ $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }) { delete(key); return }
        var padded = Array(clean)
        while padded.count < GratitudeStore.lineCount { padded.append("") }
        if let i = days.firstIndex(where: { $0.id == key }) {
            guard days[i].lines != padded else { return }
            days[i].lines = padded
            days[i].updated = Date().timeIntervalSince1970
        } else {
            days.append(GratDay(id: key, lines: padded, updated: Date().timeIntervalSince1970))
            days.sort { $0.id > $1.id }
        }
        save()
    }
    func delete(_ key: String) {
        guard let i = days.firstIndex(where: { $0.id == key }) else { return }
        days.remove(at: i)
        save()
    }

    /// Consecutive days with at least one line, ending today (or yesterday while today is still empty).
    var streak: Int {
        let filled = Set(days.filter { !$0.nonEmpty.isEmpty }.map(\.id))
        let cal = Calendar.current
        var d = cal.startOfDay(for: Date())
        if !filled.contains(DayKey.of(d)) { d = d.addingDays(-1) }
        var n = 0
        while filled.contains(DayKey.of(d)) { n += 1; d = d.addingDays(-1) }
        return n
    }

    static func date(_ key: String) -> Date { DayKey.fmt.date(from: key) ?? Date() }
}

final class GratitudeModel: ObservableObject {
    @Published var lines: [String] = Array(repeating: "", count: GratitudeStore.lineCount)
    @Published var loadedKey = ""
    @Published var query = ""
    @Published var editing: GratDay?
    @Published var saved = false
}

struct GratitudeView: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var g = GratitudeStore.shared
    @StateObject private var m = GratitudeModel()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let q = m.query.trimmingCharacters(in: .whitespaces)
        let past = g.days.filter { $0.id != g.todayKey && !$0.nonEmpty.isEmpty }
            .filter { q.isEmpty || $0.nonEmpty.contains { plainArabic($0).localizedCaseInsensitiveContains(plainArabic(q)) } }
        ZStack {
            ThemedBackground(category: .amal)
            ScrollView {
                VStack(spacing: 12) {
                    todayCard(accent)
                    privacyLine()
                    if g.days.contains(where: { $0.id != g.todayKey }) {
                        VStack(alignment: .leading, spacing: 10) {
                            Text(L("الأيام السابقة")).font(.headline)
                            HStack {
                                Image(systemName: "magnifyingglass").opacity(0.5)
                                TextField(L("ابحث في نِعمك"), text: $m.query)
                            }
                            .padding(10).background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 12))
                            if past.isEmpty {
                                Text(L("لا توجد نتائج")).font(.subheadline).opacity(0.6)
                            }
                            ForEach(past) { d in pastRow(d, accent) }
                        }
                        .padding(16).glassCard(24)
                    }
                    reminderCard()
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("نِعم اليوم"))
        .onAppear { loadToday() }
        .onDisappear { saveToday() }
        .onChange16(of: m.lines) { _, _ in saveToday() }        // saved as you type
        .sheet(item: $m.editing) { d in GratitudeEditor(day: d) }
    }

    private func loadToday() {
        let k = g.todayKey
        guard m.loadedKey != k else { return }
        var l = g.day(k)?.lines ?? []
        while l.count < GratitudeStore.lineCount { l.append("") }
        m.lines = Array(l.prefix(GratitudeStore.lineCount))
        m.loadedKey = k
    }
    private func saveToday() {
        guard !m.loadedKey.isEmpty else { return }
        g.set(m.loadedKey, lines: m.lines)
    }

    private func todayCard(_ accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(L("ما الأشياء الجميلة اللي صارت لك اليوم؟")).font(.title3.weight(.heavy))
                    Text(verbatim: KhatmaStore.dateText(Date())).font(.subheadline).opacity(0.7)
                }
                Spacer(minLength: 8)
                if g.streak > 0 {
                    Text(verbatim: L("🔥 {0} يوم", g.streak.ar)).font(.subheadline.weight(.bold))
                        .padding(.horizontal, 10).padding(.vertical, 5).background(accent.opacity(0.15), in: Capsule())
                }
            }
            ForEach(0..<GratitudeStore.lineCount, id: \.self) { i in
                HStack(alignment: .top, spacing: 10) {
                    Text(verbatim: (i + 1).ar).font(.system(size: 15, weight: .heavy)).foregroundStyle(accent)
                        .frame(width: 28, height: 28).background(accent.opacity(0.14), in: Circle())
                    TextField(L("شيء جميل…"), text: Binding(get: { m.lines.indices.contains(i) ? m.lines[i] : "" },
                                                            set: { v in if m.lines.indices.contains(i) { m.lines[i] = v; m.saved = false } }),
                              axis: .vertical)
                        .font(.body)
                        .lineLimit(1...4)
                        .padding(.vertical, 4)
                }
            }
            Button {
                saveToday()
                m.saved = true
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
            } label: {
                Label(m.saved ? L("تم الحفظ ✅") : L("حفظ"), systemImage: m.saved ? "checkmark" : "square.and.arrow.down")
                    .font(.system(size: 16, weight: .bold)).frame(maxWidth: .infinity).frame(height: 46)
            }
            .glassButtonStyle(prominent: true).tint(accent)
        }
        .padding(18).glassCard(24)
    }

    private func privacyLine() -> some View {
        Label(L("تُحفظ في جهازك فقط"), systemImage: "lock.iphone")
            .font(.footnote.weight(.semibold)).opacity(0.75)
            .frame(maxWidth: .infinity)
    }

    private func pastRow(_ d: GratDay, _ accent: Color) -> some View {
        Button { m.editing = d } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text(verbatim: KhatmaStore.dateText(GratitudeStore.date(d.id))).font(.caption.weight(.bold)).foregroundStyle(accent)
                ForEach(Array(d.nonEmpty.enumerated()), id: \.offset) { _, l in
                    Text(verbatim: "• " + l).font(.subheadline).lineLimit(2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 6)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button { m.editing = d } label: { Label(L("تعديل"), systemImage: "pencil") }
            Button(role: .destructive) { withAnimation { g.delete(d.id) } } label: { Label(L("حذف"), systemImage: "trash") }
        }
    }

    private func reminderCard() -> some View {
        VStack(spacing: 8) {
            Toggle(isOn: $g.remindOn) { ThemedLabel(L("تذكير مسائي"), symbol: "bell.fill") }
            if g.remindOn { DatePicker(L("الوقت"), selection: $g.remindAt, displayedComponents: .hourAndMinute) }
        }
        .padding(16).glassCard(22)
    }
}

struct GratitudeEditor: View {
    let day: GratDay
    @StateObject private var lines = Box<[String]>([])
    @StateObject private var confirm = Box(false)
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    ForEach(0..<GratitudeStore.lineCount, id: \.self) { i in
                        TextField(L("شيء جميل…"), text: Binding(get: { lines.v.indices.contains(i) ? lines.v[i] : "" },
                                                                set: { v in if lines.v.indices.contains(i) { lines.v[i] = v } }),
                                  axis: .vertical)
                    }
                } header: {
                    Text(verbatim: KhatmaStore.dateText(GratitudeStore.date(day.id), year: true))
                } footer: {
                    Text(L("تُحفظ في جهازك فقط"))
                }
                Section {
                    Button(role: .destructive) { confirm.v = true } label: { Label(L("حذف هذا اليوم"), systemImage: "trash") }
                }
            }
            .navigationTitle(L("تعديل"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(L("إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(L("حفظ")) { GratitudeStore.shared.set(day.id, lines: lines.v); dismiss() }.font(.headline)
                }
            }
            .confirmationDialog(L("حذف هذا اليوم؟"), isPresented: $confirm.v, titleVisibility: .visible) {
                Button(L("حذف"), role: .destructive) { GratitudeStore.shared.delete(day.id); dismiss() }
                Button(L("إلغاء"), role: .cancel) {}
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .onAppear {
            if lines.v.isEmpty {
                var l = day.lines
                while l.count < GratitudeStore.lineCount { l.append("") }
                lines.v = Array(l.prefix(GratitudeStore.lineCount))
            }
        }
    }
}
