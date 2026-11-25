
import SwiftUI
import LocalAuthentication
import WidgetKit
import UIKit

struct QuitCounter: Codable, Identifiable, Equatable {
    var id = UUID()
    var name: String
    var icon: String
    var start: Date
    var goal: Int = 30
    var best: Double = 0            // longest run, seconds
    var resets: Int = 0
    var celebratedGoal: Int = 0     // goal already celebrated in this run
    var discreet: Bool = false

    var elapsed: TimeInterval { max(0, Date().timeIntervalSince(start)) }
    var days: Int { Int(elapsed / 86400) }
    var bestDays: Int { Int(max(best, elapsed) / 86400) }
    var label: String { discreet ? L("تحدٍّ شخصي") : name }
    var goalProgress: Double { min(1, elapsed / (Double(goal) * 86400)) }
}

enum QuitPreset: CaseIterable, Identifiable {
    case smoking, masturbation, porn, songs
    var id: String { name }
    var name: String {
        switch self {
        case .smoking: return L("التدخين")
        case .masturbation: return L("العادة السرية")
        case .porn: return L("المواد الإباحية")
        case .songs: return L("الأغاني")
        }
    }
    var icon: String {
        switch self {
        case .smoking: return "lungs.fill"
        case .masturbation: return "hand.raised.fill"
        case .porn: return "eye.slash.fill"
        case .songs: return "speaker.slash.fill"
        }
    }
    var discreetByDefault: Bool { self == .masturbation || self == .porn }
}

final class QuitStore: ObservableObject {
    static let shared = QuitStore()
    static let goals = [7, 15, 30, 60, 90, 120]
    static let badges = [1, 3, 7, 14, 30, 60, 90, 180, 365]
    private let d = UserDefaults.standard

    @Published var counters: [QuitCounter] { didSet { save(); publishWidget() } }
    @Published var lockEnabled: Bool { didSet { d.set(lockEnabled, forKey: "quit.lock"); publishWidget() } }
    @Published var unlocked = false
    @Published var nextGoalFor: UUID?          // asks for the next goal after a celebration

    init() {
        if let data = UserDefaults.standard.data(forKey: "quit.counters"),
           let list = try? JSONDecoder().decode([QuitCounter].self, from: data) { counters = list } else { counters = [] }
        lockEnabled = UserDefaults.standard.bool(forKey: "quit.lock")
    }
    private func save() {
        if let data = try? JSONEncoder().encode(counters) { d.set(data, forKey: "quit.counters") }
    }

    /// v3.10 b20: the الإقلاع widget's data through the App Group (plist types only). When the section is locked with a
    /// passcode / Face ID nothing but the lock state leaves the app, and the widget shows «مقفل 🔒 — افتح التطبيق».
    func publishWidget() {
        var w: [String: Any] = ["locked": lockEnabled, "stamp": Date().timeIntervalSince1970]
        if !lockEnabled {
            w["items"] = counters.prefix(4).map { c -> [String: Any] in
                ["name": c.label, "start": c.start.timeIntervalSince1970, "goal": c.goal]
            }
        }
        SharedSettings.set(w, "quit.widget")
        WidgetCenter.shared.reloadTimelines(ofKind: "TafaulQuit")
    }

    func add(_ c: QuitCounter) { counters.append(c) }
    func delete(_ id: UUID) { counters.removeAll { $0.id == id } }
    func update(_ id: UUID, _ f: (inout QuitCounter) -> Void) {
        guard let i = counters.firstIndex(where: { $0.id == id }) else { return }
        f(&counters[i])
    }
    func reset(_ id: UUID) {
        update(id) { c in
            c.best = max(c.best, c.elapsed)
            c.resets += 1
            c.start = Date()
            c.celebratedGoal = 0
        }
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
    }
    func setGoal(_ id: UUID, _ g: Int) {
        update(id) { c in
            c.goal = g
            if c.days < g { c.celebratedGoal = 0 }
        }
    }

    /// Celebrate any counter that reached its goal (once per goal per run).
    func checkGoals() {
        for c in counters where c.days >= c.goal && c.celebratedGoal != c.goal {
            update(c.id) { $0.celebratedGoal = $0.goal }
            Celebration.shared.fire(title: L("وصلت هدفك: {0} يوم 🎯", c.goal.ar), subtitle: L("{0} — استمر، أنت أقوى مما تظن", c.label), withReward: true)
            DispatchQueue.main.async { Celebration.shared.then { self.nextGoalFor = c.id } }
            break
        }
    }

    func motivation(for c: QuitCounter) -> Phrase? {
        let pool = Phrase.all.filter { $0.category != .adhkar }
        guard !pool.isEmpty else { return nil }
        let day = Int(Date().timeIntervalSince1970 / 86400)
        let h = abs(c.id.uuidString.hashValue % 997)
        return pool[(day * 7 + h) % pool.count]
    }

    func authenticate() {
        let ctx = LAContext()
        ctx.localizedCancelTitle = L("إلغاء")
        var err: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: &err) else { unlocked = true; return }
        ctx.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: L("افتح عدّادات الإقلاع")) { ok, _ in
            DispatchQueue.main.async { if ok { withAnimation { self.unlocked = true } } }
        }
    }
}

// MARK: - Views

struct QuitListView: View {
    @EnvironmentObject var q: QuitStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var showAdd = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .sabr)
            if q.lockEnabled && !q.unlocked {
                lockedView(fg: fg, accent: accent)
            } else {
                ScrollView {
                    VStack(spacing: 14) {
                        if q.counters.isEmpty {
                            VStack(spacing: 12) {
                                ThemedGlyph(symbol: "leaf.fill", size: 48).foregroundStyle(accent)
                                Text(L("ابدأ رحلة الإقلاع")).font(.title2.weight(.heavy))
                                Text(L("أضف عدّادًا، واختر هدفك، وخلّ التطبيق يحتفل معك بكل خطوة. كل شيء محفوظ على جوالك فقط."))
                                    .font(.subheadline).opacity(0.75).multilineTextAlignment(.center)
                            }
                            .padding(26).frame(maxWidth: .infinity).glassCard(28)
                        }
                        ForEach(q.counters) { c in
                            NavigationLink { QuitDetailView(id: c.id) } label: { row(c, fg: fg, accent: accent) }
                                .buttonStyle(.plain)
                        }
                        Button { showAdd.v = true } label: {
                            Label { Text(L("إضافة عدّاد")) } icon: { ThemedGlyph(symbol: "plus", tile: "tab:quit") }.font(.system(size: 17, weight: .bold))
                                .frame(maxWidth: .infinity).frame(height: 50)
                        }
                        .glassButtonStyle(prominent: true)
                        .tint(accent)
                        Toggle(isOn: $q.lockEnabled) {
                            Label(L("قفل بـ Face ID أو رمز الجوال"), systemImage: "faceid")
                        }
                        .padding(16).glassCard(22)
                        Text(L("خاص ومحلي: العدّادات لا تغادر جوالك."))
                            .font(.caption).opacity(0.6)
                    }
                    .foregroundStyle(fg)
                    .padding(18)
                }
            }
        }
        .navigationTitle(L("عدّاد الإقلاع"))
        .onAppear { q.checkGoals(); if q.lockEnabled && !q.unlocked { q.authenticate() } }
        .sheet(isPresented: $showAdd.v) { AddQuitSheet().environmentObject(q) }
        .sheet(isPresented: Binding(get: { q.nextGoalFor != nil }, set: { if !$0 { q.nextGoalFor = nil } })) {
            if let id = q.nextGoalFor { NextGoalSheet(id: id).environmentObject(q).presentationDetents([.medium]) }
        }
    }

    private func lockedView(fg: Color, accent: Color) -> some View {
        VStack(spacing: 18) {
            Image(systemName: "lock.fill").font(.system(size: 54)).foregroundStyle(accent)
            Text(L("القسم مقفل")).font(.title2.weight(.heavy))
            Button { q.authenticate() } label: {
                Label(L("افتح"), systemImage: "faceid").font(.headline).frame(width: 180, height: 48)
            }
            .glassButtonStyle(prominent: true)
            .tint(accent)
        }
        .foregroundStyle(fg)
        .padding(30).glassCard(30)
    }

    private func row(_ c: QuitCounter, fg: Color, accent: Color) -> some View {
        HStack(spacing: 14) {
            GoalRing(progress: c.goalProgress, accent: accent, fg: fg, line: 7) {
                ThemedGlyph(symbol: c.discreet ? "shield.lefthalf.filled" : c.icon, size: 20)
            }
            .frame(width: 62, height: 62)
            VStack(alignment: .leading, spacing: 4) {
                Text(c.label).font(.system(size: 18, weight: .bold))
                Text(verbatim: L("{0} / {1} يوم", c.days.ar, c.goal.ar)).font(.system(size: 15, weight: .semibold)).opacity(0.8).monospacedDigit()
                Text(verbatim: L("أفضل سلسلة: {0} يوم", c.bestDays.ar)).font(.caption).opacity(0.6)
            }
            Spacer()
            Image(systemName: "chevron.forward").opacity(0.5)
        }
        .padding(16)
        .glassCard(24, interactive: true)
    }
}

struct GoalRing<Inner: View>: View {
    let progress: Double
    let accent: Color
    let fg: Color
    var line: CGFloat = 14
    @ViewBuilder var inner: () -> Inner
    var body: some View {
        ZStack {
            Circle().stroke(fg.opacity(0.14), lineWidth: line)
            Circle().trim(from: 0, to: max(0.001, progress))
                .stroke(AngularGradient(colors: [accent.opacity(0.6), accent], center: .center),
                        style: StrokeStyle(lineWidth: line, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.spring(duration: 0.8), value: progress)
            inner()
        }
    }
}

struct QuitDetailView: View {
    let id: UUID
    @EnvironmentObject var q: QuitStore
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var store: Store
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss
    @StateObject private var confirmReset = Box(false)
    @StateObject private var confirmDelete = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .sabr)
            if let c = q.counters.first(where: { $0.id == id }) {
                ScrollView {
                    VStack(spacing: 16) {
                        TimelineView(.periodic(from: .now, by: 1)) { _ in
                            let e = c.elapsed
                            VStack(spacing: 16) {
                                GoalRing(progress: c.goalProgress, accent: accent, fg: fg, line: 16) {
                                    VStack(spacing: 2) {
                                        Text(c.days.ar).font(.system(size: 64, weight: .heavy, design: .rounded))
                                            .contentTransition(.numericText())
                                        Text(verbatim: L("من {0} يوم", c.goal.ar)).font(.system(size: 15, weight: .semibold)).opacity(0.75)
                                    }
                                }
                                .frame(width: 230, height: 230)
                                .padding(.top, 10)
                                HStack(spacing: 10) {
                                    stat(L("ساعة"), Int(e.truncatingRemainder(dividingBy: 86400) / 3600))
                                    stat(L("دقيقة"), Int(e.truncatingRemainder(dividingBy: 3600) / 60))
                                    stat(L("ثانية"), Int(e.truncatingRemainder(dividingBy: 60)))
                                }
                            }
                        }
                        .foregroundStyle(fg)

                        goalPicker(c, fg: fg, accent: accent)

                        HStack(spacing: 10) {
                            info(L("أفضل سلسلة"), L("{0} يوم", c.bestDays.ar))
                            info(L("مرات البدء من جديد"), c.resets.ar)
                        }

                        badges(c, accent: accent)

                        if let m = q.motivation(for: c) {
                            Text(m.text)
                                .font(store.font.font(20))
                                .multilineTextAlignment(.center)
                                .padding(20).frame(maxWidth: .infinity)
                                .glassCard(24)
                        }

                        VStack(spacing: 0) {
                            Toggle(L("اسم مخفي (تحدٍّ شخصي)"), isOn: Binding(get: { c.discreet }, set: { v in q.update(id) { $0.discreet = v } }))
                                .padding(16)
                            Divider().opacity(0.3)
                            DatePicker(L("تاريخ البداية"), selection: Binding(get: { c.start }, set: { v in q.update(id) { $0.start = min(v, Date()) } }),
                                       in: ...Date(), displayedComponents: [.date, .hourAndMinute])
                                .padding(16)
                        }
                        .glassCard(22)

                        Button(role: .destructive) { confirmReset.v = true } label: {
                            Label(L("بدء من جديد"), systemImage: "arrow.counterclockwise").frame(maxWidth: .infinity).frame(height: 46)
                        }
                        .glassButtonStyle()
                        Button(role: .destructive) { confirmDelete.v = true } label: {
                            Text(L("حذف العدّاد")).font(.footnote)
                        }
                        .padding(.bottom, 30)
                    }
                    .foregroundStyle(fg)
                    .padding(18)
                }
                .navigationTitle(c.label)
                .alert(L("متأكد تبدأ من جديد؟"), isPresented: $confirmReset.v) {
                    Button(L("ابدأ من جديد"), role: .destructive) { withAnimation { q.reset(id) } }
                    Button(L("إلغاء"), role: .cancel) {}
                } message: {
                    Text(verbatim: L("بنحفظ أفضل سلسلة لك ({0} يوم). كل بداية جديدة خطوة شجاعة.", c.bestDays.ar))
                }
                .alert(L("حذف العدّاد؟"), isPresented: $confirmDelete.v) {
                    Button(L("حذف"), role: .destructive) { q.delete(id); dismiss() }
                    Button(L("إلغاء"), role: .cancel) {}
                }
            }
        }
        .onAppear { q.checkGoals() }
    }

    private func stat(_ t: String, _ n: Int) -> some View {
        VStack(spacing: 2) {
            Text(n.ar).font(.system(size: 24, weight: .heavy, design: .rounded)).monospacedDigit().contentTransition(.numericText())
            Text(t).font(.caption.weight(.semibold)).opacity(0.7)
        }
        .frame(maxWidth: .infinity).frame(height: 68)
        .glassCard(18)
    }
    private func info(_ t: String, _ v: String) -> some View {
        VStack(spacing: 4) {
            Text(v).font(.system(size: 18, weight: .bold))
            Text(t).font(.caption).opacity(0.7)
        }
        .frame(maxWidth: .infinity).frame(height: 70)
        .glassCard(18)
    }

    private func goalPicker(_ c: QuitCounter, fg: Color, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(L("الهدف")).font(.headline)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(QuitStore.goals, id: \.self) { g in
                        let on = c.goal == g
                        Button { withAnimation { q.setGoal(id, g) } } label: {
                            Text(verbatim: L("{0} يوم", g.ar)).font(.system(size: 15, weight: .bold))
                                .padding(.horizontal, 14).frame(height: 38)
                                .foregroundStyle(on ? Color.black : fg)
                                .background(on ? accent : Color.clear, in: Capsule())
                                .glassCapsule()
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            ProgressView(value: c.goalProgress).tint(accent)
            Text(c.days >= c.goal ? L("حققت الهدف 🎉 اختر هدفًا أكبر") : L("باقي {0} يوم على هدفك", (c.goal - c.days).ar))
                .font(.footnote).opacity(0.75)
        }
        .padding(16)
        .glassCard(22)
    }

    private func badges(_ c: QuitCounter, accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(L("الأوسمة")).font(.headline)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 5), spacing: 8) {
                ForEach(QuitStore.badges, id: \.self) { b in
                    let got = c.days >= b
                    VStack(spacing: 2) {
                        ThemedGlyph(symbol: got ? "medal.fill" : "medal").font(.title3)
                            .foregroundStyle(got ? accent : Color.gray.opacity(0.6))
                        Text(verbatim: L("{0} يوم", b.ar)).font(.system(size: 11, weight: .semibold)).opacity(got ? 1 : 0.5)
                    }
                    .frame(maxWidth: .infinity).frame(height: 56)
                    .glassCard(14, tint: got ? accent.opacity(0.15) : nil)
                }
            }
        }
        .padding(16)
        .glassCard(22)
    }
}

final class AddQuitForm: ObservableObject {
    @Published var preset: QuitPreset? = .smoking
    @Published var custom = ""
    @Published var startNow = true
    @Published var start = Date()
    @Published var goal = 30
    @Published var discreet = false
}

struct AddQuitSheet: View {
    @EnvironmentObject var q: QuitStore
    @Environment(\.dismiss) private var dismiss
    @StateObject private var f = AddQuitForm()

    var body: some View {
        NavigationStack {
            Form {
                Section(header: ThemedHeader(L("عن ماذا تريد الإقلاع؟"), symbol: "leaf.fill")) {
                    ForEach(QuitPreset.allCases) { p in
                        Button {
                            f.preset = p
                            f.discreet = p.discreetByDefault
                        } label: {
                            HStack {
                                ThemedGlyph(symbol: p.icon).frame(width: 28)
                                Text(p.name).foregroundStyle(.primary)
                                Spacer()
                                if f.preset == p { Image(systemName: "checkmark.circle.fill") }
                            }
                        }
                    }
                    HStack {
                        Image(systemName: "pencil").frame(width: 28)
                        TextField(L("اسم مخصص"), text: $f.custom)
                            .onChange16(of: f.custom) { _, v in if !v.isEmpty { f.preset = nil } }
                        if f.preset == nil && !f.custom.isEmpty { Image(systemName: "checkmark.circle.fill").foregroundStyle(Color.accentColor) }
                    }
                }
                Section(header: ThemedHeader(L("البداية"), symbol: "sunrise.fill")) {
                    Toggle(L("من الآن"), isOn: $f.startNow)
                    if !f.startNow {
                        DatePicker(L("التاريخ"), selection: $f.start, in: ...Date(), displayedComponents: [.date, .hourAndMinute])
                    }
                }
                Section(header: ThemedHeader(L("الهدف"), symbol: "rosette")) {
                    Picker(L("الهدف"), selection: $f.goal) {
                        ForEach(QuitStore.goals, id: \.self) { g in Text(verbatim: L("{0} يوم", g.ar)).tag(g) }
                    }
                    .pickerStyle(.segmented)
                }
                Section {
                    Toggle(L("إخفاء الاسم (يظهر «تحدٍّ شخصي»)"), isOn: $f.discreet)
                }
            }
            .navigationTitle(L("عدّاد جديد"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(L("إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(L("إضافة")) {
                        let name = f.preset?.name ?? f.custom.trimmingCharacters(in: .whitespaces)
                        guard !name.isEmpty else { return }
                        q.add(QuitCounter(name: name, icon: f.preset?.icon ?? "star.fill",
                                          start: f.startNow ? Date() : f.start, goal: f.goal, discreet: f.discreet))
                        dismiss()
                    }
                    .bold()
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}

struct NextGoalSheet: View {
    let id: UUID
    @EnvironmentObject var q: QuitStore
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        let c = q.counters.first { $0.id == id }
        VStack(spacing: 16) {
            Text("🎯").font(.system(size: 44))
            Text(L("اختر هدفك الجاي")).font(.title2.weight(.heavy))
            let options = QuitStore.goals.filter { $0 > (c?.days ?? 0) }
            if options.isEmpty {
                Text(L("تجاوزت كل الأهداف، ما شاء الله! استمر 💪")).multilineTextAlignment(.center)
            }
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                ForEach(options, id: \.self) { g in
                    Button { q.setGoal(id, g); dismiss() } label: {
                        Text(verbatim: L("{0} يوم", g.ar)).font(.headline).frame(maxWidth: .infinity).frame(height: 48)
                    }
                    .glassButtonStyle(prominent: true)
                }
            }
            Button(L("لاحقًا")) { dismiss() }.padding(.top, 4)
        }
        .padding(24)
        .environment(\.layoutDirection, Lang.direction)
    }
}
