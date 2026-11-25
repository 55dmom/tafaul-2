
import SwiftUI
import UIKit

// MARK: - v4.1 b24 «ختمتي»: a khatma planner over the 604 Madani pages (MushafPages, Tanzil's page table).
// Saved on this phone only: Application Support/khatma/khatma.json (never UserDefaults, never synced — the account
// sync is "server wins" per key, which would roll reading progress back). Reminder settings live in UserDefaults
// "khatma.remOn" / "khatma.rem" (not in SyncKeys).

struct KhatmaPlan: Codable, Equatable {
    var id: String
    var start: Double          // start of the first day (local midnight), seconds since 1970
    var days: Int
    var portions: [[Int]]      // per day: [first page, last page]; [] = nothing that day
    var read: [Int]            // pages read (1…604), sorted, unique
    var created: Double
    var finished: Double?
}

struct KhatmaDone: Codable, Identifiable, Equatable {
    var id: String
    var start: Double
    var end: Double
    var days: Int
}

final class KhatmaStore: ObservableObject {
    static let shared = KhatmaStore()
    static let pages = MushafPages.count
    static let presets = [7, 10, 15, 30, 60]

    @Published private(set) var plan: KhatmaPlan?
    @Published private(set) var history: [KhatmaDone] = []
    @Published var remindOn: Bool {
        didSet {
            UserDefaults.standard.set(remindOn, forKey: "khatma.remOn")
            if remindOn { Notifications.requestPermission() } else { Notifications.reschedule() }
        }
    }
    @Published var remindAt: Date {
        didSet { UserDefaults.standard.set(remindAt.timeIntervalSinceReferenceDate, forKey: "khatma.rem"); Notifications.reschedule() }
    }

    private struct File: Codable { var plan: KhatmaPlan?; var history: [KhatmaDone] }
    private let url = Backend.dir("khatma").appendingPathComponent("khatma.json")
    private var readSet: Set<Int> = []

    init() {
        let d = UserDefaults.standard
        remindOn = d.bool(forKey: "khatma.remOn")
        remindAt = d.object(forKey: "khatma.rem") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "khatma.rem")) : v41Time(20, 0)
        if let data = try? Data(contentsOf: url), let f = try? JSONDecoder().decode(File.self, from: data) {
            plan = f.plan
            history = f.history
        }
        readSet = Set(plan?.read ?? [])
    }

    private func save() {
        if let data = try? JSONEncoder().encode(File(plan: plan, history: history)) { try? data.write(to: url, options: .atomic) }
    }

    // MARK: splitting

    /// Pages lo…hi split into n daily portions as evenly as possible (the first days take the extra page).
    static func split(_ n: Int, from lo: Int = 1, to hi: Int = pages) -> [[Int]] {
        let n = max(1, n)
        let total = max(0, hi - lo + 1)
        let base = total / n, extra = total % n
        var out: [[Int]] = []
        var p = lo
        for i in 0..<n {
            let c = base + (i < extra ? 1 : 0)
            if c == 0 { out.append([]); continue }
            out.append([p, p + c - 1])
            p += c
        }
        return out
    }

    static var cal: Calendar { Calendar.current }

    // MARK: actions

    func start(days: Int, from date: Date) {
        let n = min(max(days, 1), 365)
        let st = KhatmaStore.cal.startOfDay(for: date)
        plan = KhatmaPlan(id: UUID().uuidString.lowercased(), start: st.timeIntervalSince1970, days: n,
                          portions: KhatmaStore.split(n), read: [], created: Date().timeIntervalSince1970, finished: nil)
        readSet = []
        save()
        Notifications.reschedule()
    }

    /// Ends the current plan without finishing it (kept out of the history).
    func cancel() {
        plan = nil
        readSet = []
        save()
        Notifications.reschedule()
    }

    /// After «مبارك»: back to the setup screen. The finished khatma stays in the history.
    func clearFinished() {
        guard plan?.finished != nil else { return }
        plan = nil
        readSet = []
        save()
    }

    var active: Bool { plan != nil && plan?.finished == nil }

    /// Swiping past a page in the paged Mushaf. Returns true when this completed the khatma.
    @discardableResult func markRead(_ p: Int) -> Bool { markRead([p]) }

    @discardableResult func markRead(_ ps: [Int]) -> Bool {
        guard var pl = plan, pl.finished == nil else { return false }
        let add = ps.filter { $0 >= 1 && $0 <= KhatmaStore.pages && !readSet.contains($0) }
        guard !add.isEmpty else { return false }
        readSet.formUnion(add)
        pl.read = readSet.sorted()
        var done = false
        if readSet.count >= KhatmaStore.pages {
            let now = Date()
            pl.finished = now.timeIntervalSince1970
            let used = max(1, (KhatmaStore.cal.dateComponents([.day], from: Date(timeIntervalSince1970: pl.start), to: KhatmaStore.cal.startOfDay(for: now)).day ?? 0) + 1)
            history.insert(KhatmaDone(id: pl.id, start: pl.start, end: now.timeIntervalSince1970, days: used), at: 0)
            done = true
        }
        plan = pl
        save()
        if done {
            Notifications.reschedule()
            Celebration.shared.fire(title: L("مبارك ختم القرآن 🎉"), subtitle: L("أتممت ختمتك في {0} يوم", (history.first?.days ?? 1).ar), withReward: false)
        }
        return done
    }

    /// «أتممت ورد اليوم»: every page due up to today (including any catch-up) is marked as read.
    @discardableResult func completeToday() -> Bool {
        guard let s = status else { return false }
        let due = s.duePages
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        return markRead(due.isEmpty ? s.todayPages : due)
    }

    /// Spreads the unread pages (from the first unread page to the end) over the days left, today included.
    func respread() {
        guard var pl = plan, pl.finished == nil, let s = status, let p0 = (1...KhatmaStore.pages).first(where: { !readSet.contains($0) }) else { return }
        let t = max(0, s.dayIndex)
        var left = pl.days - t
        if left < 1 {
            // past the last day: keep the original daily pace
            let pace = max(1, KhatmaStore.pages / max(1, pl.days))
            let unread = KhatmaStore.pages - readSet.count
            left = max(1, Int((Double(unread) / Double(pace)).rounded(.up)))
        }
        var portions: [[Int]] = []
        for i in 0..<min(t, pl.portions.count) {
            // past days keep only the part before the first unread page (already read)
            let q = pl.portions[i]
            if q.count == 2, q[0] < p0 { portions.append([q[0], min(q[1], p0 - 1)]) } else { portions.append([]) }
        }
        while portions.count < t { portions.append([]) }
        portions += KhatmaStore.split(left, from: p0, to: KhatmaStore.pages)
        pl.portions = portions
        pl.days = portions.count
        plan = pl
        save()
        UINotificationFeedbackGenerator().notificationOccurred(.success)
    }

    // MARK: status

    struct Status {
        let dayIndex: Int          // 0-based day of the plan today (negative: not started yet)
        let days: Int
        let todayPortion: [Int]    // [lo, hi] or []
        let todayPages: [Int]
        let duePages: [Int]        // unread pages due by the end of today
        let behindDays: Int        // past days with unread pages
        let readCount: Int
        let daysLeft: Int          // today included
        var progress: Double { Double(readCount) / Double(KhatmaStore.pages) }
        var notStarted: Bool { dayIndex < 0 }
        var todayDone: Bool { duePages.isEmpty }
    }

    var status: Status? {
        guard let pl = plan else { return nil }
        let cal = KhatmaStore.cal
        let st = Date(timeIntervalSince1970: pl.start)
        let t = cal.dateComponents([.day], from: cal.startOfDay(for: st), to: cal.startOfDay(for: Date())).day ?? 0
        let ti = min(max(t, 0), max(pl.portions.count - 1, 0))
        let today = pl.portions.isEmpty ? [] : pl.portions[ti]
        func pages(_ q: [Int]) -> [Int] { q.count == 2 ? Array(q[0]...q[1]) : [] }
        var due: [Int] = []
        var behind = 0
        if t >= 0 {
            let lastDue = t >= pl.portions.count ? pl.portions.count - 1 : t
            if lastDue >= 0 {
                for i in 0...lastDue {
                    let un = pages(pl.portions[i]).filter { !readSet.contains($0) }
                    due += un
                    if i < t && !un.isEmpty { behind += 1 }
                }
            }
            if t >= pl.portions.count {
                // the plan's days are over: everything unread is due today
                due = (1...KhatmaStore.pages).filter { !readSet.contains($0) }
            }
        }
        return Status(dayIndex: t, days: pl.days, todayPortion: today, todayPages: pages(today), duePages: due,
                      behindDays: behind, readCount: readSet.count, daysLeft: max(0, pl.days - max(t, 0)))
    }

    func isRead(_ p: Int) -> Bool { readSet.contains(p) }

    /// Where «ورد اليوم» opens: the first unread page due today, else today's first page, else the first unread page.
    var wirdPage: Int {
        guard let s = status else { return 1 }
        if let p = s.duePages.min() { return p }
        if s.notStarted, let p = plan?.portions.first(where: { $0.count == 2 })?.first { return p }
        if let p = s.todayPages.first(where: { !readSet.contains($0) }) { return p }
        return (1...KhatmaStore.pages).first { !readSet.contains($0) } ?? 1
    }

    // MARK: text

    static func suras(_ lo: Int, _ hi: Int) -> String {
        let d = MushafData.shared
        let a = d.locate(MushafPages.range(lo).lowerBound).0
        let b = d.locate(MushafPages.range(hi).upperBound).0
        return a == b ? Mushaf.surahName(a) : Mushaf.surahName(a) + " – " + Mushaf.surahName(b)
    }
    /// «ص ٨١ – ١٠١»
    static func pagesText(_ q: [Int]) -> String {
        guard q.count == 2 else { return L("لا ورد") }
        return q[0] == q[1] ? L("ص {0}", q[0].ar) : L("ص {0} – {1}", q[0].ar, q[1].ar)
    }
    /// «اليوم ٥: ص ٨١ – ١٠١»
    static func dayText(_ i: Int, _ q: [Int]) -> String {
        L("اليوم {0}: {1}", (i + 1).ar, pagesText(q))
    }
    static func behindText(_ s: Status) -> String {
        let n = s.duePages.count
        switch s.behindDays {
        case 1: return L("متأخر بيوم — ورد اليوم {0} صفحة لتلحق", n.ar)
        case 2: return L("متأخر بيومين — ورد اليوم {0} صفحة لتلحق", n.ar)
        default: return L("متأخر {0} أيام — ورد اليوم {1} صفحة لتلحق", s.behindDays.ar, n.ar)
        }
    }
    static func dateText(_ d: Date, year: Bool = false) -> String {
        let f = DateFormatter()
        f.locale = Lang.locale
        f.calendar = Calendar(identifier: .gregorian)
        f.setLocalizedDateFormatFromTemplate(year ? "dMMMMy" : "EEEEdMMMM")
        return f.string(from: d)
    }

    /// Opens the paged Mushaf at page p (page view switched on: progress is counted page by page).
    static func open(page p: Int, store: Store) {
        UserDefaults.standard.set(true, forKey: "mushaf.paged")
        let s = MushafData.shared.locate(MushafPages.range(p).lowerBound).0
        store.path.append(.mushafRead(MushafRange(kind: .surah, n: s, page: p)))
    }
}

// MARK: - Screens

final class KhatmaSetupModel: ObservableObject {
    @Published var days = 30
    @Published var custom = false
    @Published var start = Date()
    @Published var confirmCancel = false
}

struct KhatmaRing: View {
    let progress: Double
    let accent: Color
    var size: CGFloat = 92
    var body: some View {
        ZStack {
            Circle().stroke(accent.opacity(0.18), lineWidth: size * 0.11)
            Circle().trim(from: 0, to: max(0.001, min(progress, 1)))
                .stroke(accent, style: StrokeStyle(lineWidth: size * 0.11, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Text(verbatim: "\(Int((progress * 100).rounded(.down)).ar)\(Lang.pct)")
                .font(.system(size: size * 0.22, weight: .heavy)).monospacedDigit()
        }
        .frame(width: size, height: size)
    }
}

struct KhatmaView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var k = KhatmaStore.shared
    @StateObject private var m = KhatmaSetupModel()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .hikma)
            ScrollView {
                VStack(spacing: 12) {
                    if let pl = k.plan, pl.finished != nil {
                        finishedCard(pl, accent)
                    } else if k.plan != nil, let s = k.status {
                        progressCard(s, accent, fg)
                        todayCard(s, accent)
                        reminderCard()
                        daysCard(accent)
                    } else {
                        setupCard(accent, fg)
                    }
                    if !k.history.isEmpty { historyCard() }
                    Text(L("تُحفظ ختمتك في جهازك. تُحسب الصفحة مقروءة حين تتجاوزها بالسحب في عرض الصفحات، أو حين تضغط «أتممت ورد اليوم»."))
                        .font(.caption).opacity(0.6).multilineTextAlignment(.center)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("ختمتي"))
        .toolbar {
            if k.active {
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button(role: .destructive) { m.confirmCancel = true } label: { Label(L("إنهاء الختمة"), systemImage: "xmark.circle") }
                    } label: { Image(systemName: "ellipsis.circle") }
                }
            }
        }
        .confirmationDialog(L("إنهاء الختمة الحالية؟"), isPresented: $m.confirmCancel, titleVisibility: .visible) {
            Button(L("إنهاء الختمة"), role: .destructive) { k.cancel() }
            Button(L("إلغاء"), role: .cancel) {}
        } message: { Text(L("يُحذف تقدّمك في هذه الختمة.")) }
    }

    // MARK: setup

    private func setupCard(_ accent: Color, _ fg: Color) -> some View {
        let n = min(max(m.days, 1), 365)
        let perDay = Double(KhatmaStore.pages) / Double(n)
        return VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                ThemedGlyph(symbol: "book.circle.fill", size: 34).foregroundStyle(accent)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("خطّط لختم القرآن")).font(.title3.weight(.heavy))
                    Text(L("اختر عدد الأيام، ونقسم لك صفحات المصحف (٦٠٤) وردًا يوميًا.")).font(.subheadline).opacity(0.75)
                }
            }
            Text(L("بكم يوم تختم؟")).font(.headline)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(KhatmaStore.presets, id: \.self) { d in
                        chip(L("{0} يوم", d.ar), on: !m.custom && m.days == d, accent) { m.custom = false; m.days = d }
                    }
                    chip(L("مخصص"), on: m.custom, accent) { m.custom = true }
                }
            }
            if m.custom {
                Stepper(value: $m.days, in: 1...365) {
                    HStack {
                        Text(L("عدد الأيام"))
                        Spacer()
                        TextField("", value: $m.days, format: .number)
                            .keyboardType(.numberPad).multilineTextAlignment(.center)
                            .frame(width: 64).padding(.vertical, 4)
                            .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 8))
                    }
                }
            }
            DatePicker(L("تاريخ البدء"), selection: $m.start, displayedComponents: .date)
            Label(L("≈ {0} صفحة يوميًا", perDay < 10 ? String(format: "%.1f", perDay).replacingOccurrences(of: ".", with: Lang.isArabic ? "٫" : ".") : Int(perDay.rounded()).ar),
                  systemImage: "book.pages")
                .font(.subheadline.weight(.semibold)).opacity(0.8)
            Toggle(isOn: $k.remindOn) { ThemedLabel(L("تذكير يومي بالورد"), symbol: "bell.fill") }
            if k.remindOn { DatePicker(L("الوقت"), selection: $k.remindAt, displayedComponents: .hourAndMinute) }
            Button {
                k.start(days: n, from: m.start)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
            } label: {
                Label(L("ابدأ الختمة"), systemImage: "play.fill").font(.system(size: 17, weight: .bold))
                    .frame(maxWidth: .infinity).frame(height: 50)
            }
            .glassButtonStyle(prominent: true).tint(accent)
        }
        .padding(18).glassCard(24)
    }

    private func chip(_ t: String, on: Bool, _ accent: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(verbatim: t).font(.system(size: 15, weight: .bold))
                .padding(.horizontal, 14).frame(height: 38)
                .background(on ? accent.opacity(0.85) : Color.primary.opacity(0.07), in: Capsule())
                .foregroundStyle(on ? Color.white : Color.primary)
        }
        .buttonStyle(.plain)
    }

    // MARK: running plan

    private func progressCard(_ s: KhatmaStore.Status, _ accent: Color, _ fg: Color) -> some View {
        HStack(spacing: 16) {
            KhatmaRing(progress: s.progress, accent: accent)
            VStack(alignment: .leading, spacing: 6) {
                Text(L("{0} من {1} صفحة", s.readCount.ar, KhatmaStore.pages.ar)).font(.headline)
                if s.notStarted, let st = k.plan.map({ Date(timeIntervalSince1970: $0.start) }) {
                    Text(L("تبدأ الختمة {0}", KhatmaStore.dateText(st))).font(.subheadline).opacity(0.75)
                } else {
                    Text(L("الأيام المتبقية: {0}", s.daysLeft.ar)).font(.subheadline).opacity(0.75)
                }
                ProgressView(value: s.progress).tint(accent)
            }
        }
        .padding(16).glassCard(24)
    }

    private func todayCard(_ s: KhatmaStore.Status, _ accent: Color) -> some View {
        let ti = min(max(s.dayIndex, 0), max(s.days - 1, 0))
        return VStack(alignment: .leading, spacing: 12) {
            Text(L("ورد اليوم")).font(.headline)
            if s.dayIndex >= s.days {
                Label(L("انتهت أيام الخطة — باقي {0} صفحة", s.duePages.count.ar), systemImage: "clock.badge.exclamationmark")
                    .font(.subheadline.weight(.semibold)).foregroundStyle(.orange)
            } else {
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: KhatmaStore.dayText(ti, s.todayPortion)).font(.system(size: 18, weight: .bold))
                    if s.todayPortion.count == 2 {
                        Text(verbatim: KhatmaStore.suras(s.todayPortion[0], s.todayPortion[1])).font(.subheadline).opacity(0.75)
                    }
                }
            }
            if s.behindDays > 0 {
                VStack(alignment: .leading, spacing: 8) {
                    Label(KhatmaStore.behindText(s), systemImage: "exclamationmark.circle.fill")
                        .font(.subheadline.weight(.semibold)).foregroundStyle(.orange)
                    Button { withAnimation { k.respread() } } label: {
                        Label(L("أعد توزيع الباقي على الأيام المتبقية"), systemImage: "arrow.triangle.2.circlepath").font(.subheadline.weight(.bold))
                    }
                }
            } else if s.todayDone && !s.notStarted {
                Label(L("أتممت ورد اليوم ✅"), systemImage: "checkmark.seal.fill").font(.subheadline.weight(.semibold)).foregroundStyle(.green)
            }
            HStack(spacing: 10) {
                Button { KhatmaStore.open(page: k.wirdPage, store: store) } label: {
                    Label(L("ورد اليوم"), systemImage: "book.fill").font(.system(size: 16, weight: .bold))
                        .frame(maxWidth: .infinity).frame(height: 48)
                }
                .glassButtonStyle(prominent: true).tint(accent)
                if !s.todayDone || s.notStarted {
                    Button { withAnimation { _ = k.completeToday() } } label: {
                        Label(L("أتممت ورد اليوم"), systemImage: "checkmark").font(.system(size: 15, weight: .bold))
                            .frame(maxWidth: .infinity).frame(height: 48)
                    }
                    .glassButtonStyle()
                }
            }
        }
        .padding(16).glassCard(24)
    }

    private func reminderCard() -> some View {
        VStack(spacing: 8) {
            Toggle(isOn: $k.remindOn) { ThemedLabel(L("تذكير يومي بالورد"), symbol: "bell.fill") }
            if k.remindOn { DatePicker(L("الوقت"), selection: $k.remindAt, displayedComponents: .hourAndMinute) }
        }
        .padding(16).glassCard(22)
    }

    private func daysCard(_ accent: Color) -> some View {
        let pl = k.plan
        let today = k.status?.dayIndex ?? 0
        return VStack(alignment: .leading, spacing: 0) {
            Text(L("جدول الختمة")).font(.headline).padding(.bottom, 8)
            if let pl {
                LazyVStack(spacing: 0) {
                    ForEach(Array(pl.portions.enumerated()), id: \.offset) { i, q in
                        let pages = q.count == 2 ? Array(q[0]...q[1]) : []
                        let done = !pages.isEmpty && pages.allSatisfy { k.isRead($0) }
                        let part = !done && pages.contains { k.isRead($0) }
                        Button {
                            if let p = pages.first(where: { !k.isRead($0) }) ?? pages.first { KhatmaStore.open(page: p, store: store) }
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: done ? "checkmark.circle.fill" : (part ? "circle.lefthalf.filled" : "circle"))
                                    .foregroundStyle(done ? Color.green : (i < today ? Color.orange : accent.opacity(0.7)))
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(verbatim: KhatmaStore.dayText(i, q)).font(.system(size: 15, weight: i == today ? .heavy : .semibold))
                                    if q.count == 2 {
                                        Text(verbatim: KhatmaStore.suras(q[0], q[1]) + " · " + KhatmaStore.dateText(Date(timeIntervalSince1970: pl.start).addingDays(i)))
                                            .font(.caption).opacity(0.65).lineLimit(1)
                                    }
                                }
                                Spacer(minLength: 0)
                                if i == today { Text(L("اليوم")).font(.caption.weight(.bold)).padding(.horizontal, 8).padding(.vertical, 3).background(accent.opacity(0.18), in: Capsule()) }
                            }
                            .padding(.vertical, 8)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .disabled(q.count != 2)
                        if i < pl.portions.count - 1 { Divider().opacity(0.5) }
                    }
                }
            }
        }
        .padding(16).glassCard(24)
    }

    // MARK: finished · history

    private func finishedCard(_ pl: KhatmaPlan, _ accent: Color) -> some View {
        VStack(spacing: 12) {
            Text(verbatim: "🎉").font(.system(size: 54))
            Text(L("مبارك ختم القرآن 🎉")).font(.title2.weight(.heavy)).multilineTextAlignment(.center)
            if let f = pl.finished {
                Text(L("من {0} إلى {1}", KhatmaStore.dateText(Date(timeIntervalSince1970: pl.start), year: true),
                       KhatmaStore.dateText(Date(timeIntervalSince1970: f), year: true)))
                    .font(.subheadline).opacity(0.75).multilineTextAlignment(.center)
            }
            Button { withAnimation { k.clearFinished() } } label: {
                Label(L("ابدأ ختمة جديدة"), systemImage: "arrow.clockwise").font(.system(size: 17, weight: .bold))
                    .frame(maxWidth: .infinity).frame(height: 50)
            }
            .glassButtonStyle(prominent: true).tint(accent)
        }
        .padding(22).frame(maxWidth: .infinity).glassCard(26)
    }

    private func historyCard() -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(L("ختماتي السابقة")).font(.headline)
            ForEach(k.history) { h in
                HStack(spacing: 10) {
                    Image(systemName: "checkmark.seal.fill").foregroundStyle(.green)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(L("من {0} إلى {1}", KhatmaStore.dateText(Date(timeIntervalSince1970: h.start), year: true),
                               KhatmaStore.dateText(Date(timeIntervalSince1970: h.end), year: true)))
                            .font(.subheadline.weight(.semibold))
                        Text(L("{0} يوم", h.days.ar)).font(.caption).opacity(0.65)
                    }
                    Spacer(minLength: 0)
                }
                .padding(.vertical, 4)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16).glassCard(24)
    }
}

/// Today at hh:mm (default reminder times).
func v41Time(_ h: Int, _ m: Int) -> Date {
    Calendar.current.date(bySettingHour: h, minute: m, second: 0, of: Date()) ?? Date()
}

extension Date {
    func addingDays(_ n: Int) -> Date { Calendar.current.date(byAdding: .day, value: n, to: self) ?? self }
}

/// The khatma row at the top of the Mushaf home (entry point inside the Mushaf).
struct KhatmaMushafRow: View {
    @EnvironmentObject var store: Store
    @ObservedObject private var k = KhatmaStore.shared
    let accent: Color
    var body: some View {
        if k.active, let s = k.status {
            VStack(alignment: .leading, spacing: 10) {
                Button { store.path.append(.khatma) } label: {
                    HStack(spacing: 12) {
                        KhatmaRing(progress: s.progress, accent: accent, size: 44)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("ختمتي")).font(.headline)
                            Text(verbatim: s.behindDays > 0 ? KhatmaStore.behindText(s)
                                 : (s.todayDone && !s.notStarted ? L("أتممت ورد اليوم ✅") : KhatmaStore.dayText(min(max(s.dayIndex, 0), max(s.days - 1, 0)), s.todayPortion)))
                                .font(.subheadline).foregroundStyle(s.behindDays > 0 ? Color.orange : Color.secondary).lineLimit(2)
                        }
                        Spacer()
                        Image(systemName: "chevron.forward").foregroundStyle(.tertiary)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                Button { KhatmaStore.open(page: k.wirdPage, store: store) } label: {
                    Label(L("ورد اليوم"), systemImage: "book.fill").font(.subheadline.weight(.bold))
                        .frame(maxWidth: .infinity).frame(height: 36)
                }
                .buttonStyle(.borderedProminent).tint(accent)
            }
        } else {
            Button { store.path.append(.khatma) } label: {
                HStack(spacing: 12) {
                    Image(systemName: "book.circle.fill").font(.title3).foregroundStyle(.white)
                        .frame(width: 36, height: 36).background(accent.gradient, in: RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("ختمتي")).font(.headline)
                        Text(k.plan?.finished != nil ? L("مبارك ختم القرآن 🎉") : L("خطّط لختم القرآن")).font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: "chevron.forward").foregroundStyle(.tertiary)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }
}
