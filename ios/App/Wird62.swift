
import SwiftUI
import UserNotifications

// v5.0 b49 «الورد اليومي»: pages per day, a daily reminder at the user's time, the mushaf opens where they stopped, a progress ring.
// A page counts when the reader swipes on from it to the next page in the mushaf (the same rule as «ختمتي»).
// UserDefaults keys as Android: wird.set/pages/rem/h/m/pos/day/read/met/streak.
final class WirdStore: ObservableObject {
    static let shared = WirdStore()
    static let notifId = "wird.rem"
    private let d = UserDefaults.standard
    @Published var ver = 0
    var isSet: Bool { d.bool(forKey: "wird.set") }
    var pages: Int { max(1, d.integer(forKey: "wird.pages") == 0 ? 2 : d.integer(forKey: "wird.pages")) }
    var pos: Int { min(max(d.integer(forKey: "wird.pos"), 1), MushafPages.count) }
    var reminder: Bool { d.bool(forKey: "wird.rem") }
    var hour: Int { d.object(forKey: "wird.h") == nil ? 20 : d.integer(forKey: "wird.h") }
    var minute: Int { d.integer(forKey: "wird.m") }
    var streak: Int { d.integer(forKey: "wird.streak") }
    private var today: String { DayKey.of(Date()) }
    func readToday() -> Int { d.string(forKey: "wird.day") == today ? d.integer(forKey: "wird.read") : 0 }
    func metToday() -> Bool { d.string(forKey: "wird.met") == today }
    static func daysToKhatma(_ p: Int) -> Int { (MushafPages.count + p - 1) / max(1, p) }

    func start(_ pages: Int, from page: Int) {
        d.set(true, forKey: "wird.set"); d.set(pages, forKey: "wird.pages"); d.set(page, forKey: "wird.pos")
        ver += 1; plan()
    }
    func setPages(_ p: Int) { d.set(p, forKey: "wird.pages"); ver += 1; plan() }
    func stop() { d.set(false, forKey: "wird.set"); UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [Self.notifId]); ver += 1 }
    func setReminder(_ on: Bool, h: Int? = nil, m: Int? = nil) {
        d.set(on, forKey: "wird.rem"); if let h { d.set(h, forKey: "wird.h") }; if let m { d.set(m, forKey: "wird.m") }
        if on { UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in DispatchQueue.main.async { self.plan() } } }
        else { plan() }
        ver += 1
    }
    /// The page the reader just left (old) counted as read when they move on to old + 1.
    func onPage(_ new: Int, _ old: Int) {
        guard isSet, old > 0, new == old + 1 else { return }
        markRead(old)
        d.set(new, forKey: "wird.pos")
    }
    func markRead(_ page: Int) {
        guard isSet else { return }
        if d.string(forKey: "wird.day") != today { d.set(today, forKey: "wird.day"); d.set(0, forKey: "wird.read") }
        d.set(d.integer(forKey: "wird.read") + 1, forKey: "wird.read")
        d.set(max(pos, min(page + 1, MushafPages.count)), forKey: "wird.pos")
        if !metToday() && readToday() >= pages {
            let y = DayKey.of(Date().addingTimeInterval(-86400))
            d.set(d.string(forKey: "wird.met") == y ? streak + 1 : 1, forKey: "wird.streak")
            d.set(today, forKey: "wird.met")
            plan()
        }
        DispatchQueue.main.async { self.ver += 1 }
    }
    /// One repeating daily notification; on a day the wird is done, it is moved to start tomorrow.
    func plan() {
        let c = UNUserNotificationCenter.current()
        c.removePendingNotificationRequests(withIdentifiers: [Self.notifId])
        guard isSet, reminder else { return }
        let n = UNMutableNotificationContent()
        n.title = L("وردك اليومي")
        n.body = L("{0} صفحات اليوم، تكمل من صفحة {1}", pages.ar, pos.ar)
        n.sound = .default
        n.userInfo = ["open": "wird"]
        var hm = DateComponents(); hm.hour = hour; hm.minute = minute
        if metToday() {
            // today's is done: a one-off for tomorrow; the next app open re-plans the repeating one
            var t = Calendar.current.dateComponents([.year, .month, .day], from: Date().addingTimeInterval(86400)); t.hour = hour; t.minute = minute
            c.add(UNNotificationRequest(identifier: Self.notifId, content: n, trigger: UNCalendarNotificationTrigger(dateMatching: t, repeats: false)))
        } else {
            c.add(UNNotificationRequest(identifier: Self.notifId, content: n, trigger: UNCalendarNotificationTrigger(dateMatching: hm, repeats: true)))
        }
    }
}

struct WirdRing: View {
    let done: Int, of: Int, color: Color, size: CGFloat
    var body: some View {
        ZStack {
            Circle().stroke(color.opacity(0.15), lineWidth: size * 0.1)
            Circle().trim(from: 0, to: CGFloat(min(1, Double(done) / Double(max(1, of)))))
                .stroke(color, style: StrokeStyle(lineWidth: size * 0.1, lineCap: .round)).rotationEffect(.degrees(-90))
            Text(verbatim: "\(min(done, of).ar) / \(of.ar)").font(.system(size: size * 0.2, weight: .bold)).monospacedDigit()
        }
        .frame(width: size, height: size)
        .animation(.easeOut(duration: 0.4), value: done)
    }
}

struct WirdView: View {
    @ObservedObject var w = WirdStore.shared
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var ppB = VBox(0)
    @StateObject private var timeB = VBox(Date())
    private var pp: Int { get { ppB.v } nonmutating set { ppB.v = newValue } }
    private var time: Date { get { timeB.v } nonmutating set { timeB.v = newValue } }
    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        let green = Color(red: 0.18, green: 0.62, blue: 0.40)
        ScrollView {
            VStack(spacing: 18) {
                if w.isSet {
                    WirdRing(done: w.readToday(), of: w.pages, color: green, size: 170).padding(.top, 12)
                    Text(verbatim: w.metToday() ? L("أتممت وردك اليوم ✅") : L("باقي {0} صفحات", max(0, w.pages - w.readToday()).ar)).font(.title3.weight(.bold))
                    if w.streak > 1 { Text(verbatim: L("🔥 {0} أيام متتالية", w.streak.ar)).font(.subheadline.weight(.semibold)).foregroundStyle(.orange) }
                    Button { store.go(.mushafRead(MushafRange(kind: .surah, n: MushafData.shared.locate(MushafPages.range(w.pos).lowerBound).0, page: w.pos))) } label: {
                        Label(L("تابع من صفحة {0}", w.pos.ar), systemImage: "book.fill").font(.headline).frame(maxWidth: .infinity).padding(.vertical, 6)
                    }.buttonStyle(.borderedProminent).tint(green)
                    Text(verbatim: L("تنقلب الصفحة = تُحسب من وردك")).font(.footnote).foregroundStyle(.secondary)
                    settings(accent)
                    Button(role: .destructive) { w.stop() } label: { Text(verbatim: L("إيقاف الورد")) }.padding(.top, 8)
                } else {
                    Image(systemName: "book.circle.fill").font(.system(size: 64)).foregroundStyle(green).padding(.top, 16)
                    Text(verbatim: L("حدّد كم صفحة تقرأ كل يوم، ونذكّرك بالوقت اللي تختاره، ونفتح لك المصحف على الصفحة اللي وقفت عندها."))
                        .multilineTextAlignment(.center).font(.subheadline)
                    pagesPicker(accent)
                    let from = MushafMarks.shared.last.map { MushafPages.page(of: $0) } ?? 1
                    Button { w.start(pp == 0 ? 2 : pp, from: from) } label: {
                        Text(verbatim: L("ابدأ الورد من صفحة {0}", from.ar)).font(.headline).frame(maxWidth: .infinity).padding(.vertical, 6)
                    }.buttonStyle(.borderedProminent).tint(green)
                }
            }
            .padding(20)
            .id(w.ver)
        }
        .navigationTitle(L("الورد اليومي"))
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if pp == 0 { pp = w.pages }
            time = Calendar.current.date(bySettingHour: w.hour, minute: w.minute, second: 0, of: Date()) ?? Date()
            w.plan()
        }
    }
    private func pagesPicker(_ accent: Color) -> some View {
        VStack(spacing: 8) {
            Text(verbatim: L("كم صفحة باليوم؟")).font(.headline)
            HStack(spacing: 8) {
                ForEach([1, 2, 4, 5, 10, 20], id: \.self) { n in
                    Button { pp = n; if w.isSet { w.setPages(n) } } label: {
                        Text(verbatim: n.ar).font(.headline).frame(width: 44, height: 40)
                            .background((pp == n ? accent : accent.opacity(0.12)), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .foregroundStyle(pp == n ? Color.white : Color.primary)
                    }.buttonStyle(.plain)
                }
            }
            Text(verbatim: L("بهذا تختم القرآن في {0} يوم تقريبًا", WirdStore.daysToKhatma(pp == 0 ? 2 : pp).ar)).font(.footnote).foregroundStyle(.secondary)
        }
    }
    private func settings(_ accent: Color) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            pagesPicker(accent).frame(maxWidth: .infinity)
            Divider()
            Text(verbatim: L("التذكير")).font(.headline)
            Toggle(L("ذكّرني بوردي كل يوم"), isOn: Binding(get: { w.reminder }, set: { w.setReminder($0) }))
            if w.reminder {
                DatePicker(L("وقت التذكير"), selection: Binding(get: { time }, set: { t in
                    time = t; let c = Calendar.current.dateComponents([.hour, .minute], from: t); w.setReminder(true, h: c.hour, m: c.minute)
                }), displayedComponents: .hourAndMinute)
            }
        }
        .padding(16)
        .background(accent.opacity(0.06), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}
