
import SwiftUI

// MARK: - Commitment indicator

struct Commitment {
    let fard: Double, sunnah: Double, fasting: Double, adhkar: Double
    var score: Double { fard * 0.6 + sunnah * 0.2 + fasting * 0.1 + adhkar * 0.1 }
    var percent: Int { Int((score * 100).rounded()) }
    var label: String {
        switch percent {
        case 90...: return L("ممتاز")
        case 75..<90: return L("جيد جداً")
        case 50..<75: return L("جيد")
        default: return L("يحتاج همة")
        }
    }

    static let fastingTarget = 3   // days per month

    /// nil when no tracked day falls in the month.
    static func month(_ anyDay: Date) -> Commitment? {
        let ps = PrayerStore.shared, a = AdhkarStore.shared
        let cal = Calendar.current
        guard let iv = cal.dateInterval(of: .month, for: anyDay) else { return nil }
        let days = ps.countedDays(from: iv.start, to: iv.end.addingTimeInterval(-1))
        guard !days.isEmpty else { return nil }
        let f = ps.fardStats(days)
        let fard = f.due == 0 ? 0 : Double(f.prayed) / Double(f.due)
        let sunnah = Double(days.reduce(0) { $0 + ps.sunnahCount(on: $1) }) / Double(days.count * Sunnah.allCases.count)
        let fasted = days.filter { ps.fasted($0) }.count
        let fasting = min(1, Double(fasted) / Double(fastingTarget))
        let adhkar = Double(days.reduce(0) { $0 + (a.done(.sabah, on: $1) ? 1 : 0) + (a.done(.masa, on: $1) ? 1 : 0) }) / Double(days.count * 2)
        return Commitment(fard: fard, sunnah: sunnah, fasting: fasting, adhkar: adhkar)
    }
}

enum MonthName {
    static func of(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.calendar = Calendar(identifier: .gregorian); f.dateFormat = "MMMM y"
        return f.string(from: d)
    }
}

final class MonthCursor: ObservableObject {
    @Published var offset = 0
    var date: Date { Calendar.current.date(byAdding: .month, value: offset, to: Date()) ?? Date() }
}

// MARK: - Monthly prayer report

struct MonthlyReportView: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var profile: ProfileStore
    @EnvironmentObject var habits: HabitStore
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var a: AdhkarStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var cursor = MonthCursor()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let cal = Calendar.current
        let iv = cal.dateInterval(of: .month, for: cursor.date)!
        let days = ps.countedDays(from: iv.start, to: iv.end.addingTimeInterval(-1))
        ZStack {
            ThemedBackground(category: .hikma)
            ScrollView {
                VStack(spacing: 16) {
                    HStack {
                        Button { withAnimation { cursor.offset -= 1 } } label: { Image(systemName: "chevron.backward").frame(width: 40, height: 40).glassCircle() }
                        Spacer()
                        VStack(spacing: 2) {
                            Text(MonthName.of(cursor.date)).font(.title3.weight(.heavy))
                            Text(Hijri.string(iv.start, year: false) + " – " + Hijri.string(iv.end.addingTimeInterval(-1)))
                                .font(.caption).opacity(0.7)
                        }
                        Spacer()
                        Button { withAnimation { cursor.offset += 1 } } label: { Image(systemName: "chevron.forward").frame(width: 40, height: 40).glassCircle() }
                            .disabled(cursor.offset >= 0).opacity(cursor.offset >= 0 ? 0.3 : 1)
                    }
                    .buttonStyle(.plain)

                    MonthGrid(month: iv, accent: accent, fg: fg)
                        .padding(14).glassCard(24)

                    if profile.isFemale {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                Text(L("أيام العذر")).font(.headline)
                                Spacer()
                                let all = Self.allDays(iv)
                                Text(verbatim: L("{0} يوم «معذورة»", profile.excusedCount(all).ar)).font(.subheadline.weight(.bold))
                            }
                            ExcuseInline()
                            Text(L("الأيام المسجّلة لا تدخل في عدّ الصلوات ولا في مؤشر الالتزام.")).font(.caption2).opacity(0.65)
                        }
                        .padding(16).glassCard(24)
                    }

                    if days.isEmpty {
                        Text(L("ما فيه أيام مسجّلة في هذا الشهر")).padding(30).frame(maxWidth: .infinity).glassCard(24)
                    } else {
                        let total = ps.fardStats(days)
                        VStack(alignment: .leading, spacing: 14) {
                            HStack {
                                Text(L("الفرائض")).font(.headline)
                                Spacer()
                                Text(verbatim: L("{0} من {1}", total.prayed.ar, total.due.ar)).font(.subheadline.weight(.bold))
                            }
                            ForEach(Prayer.five) { p in
                                let s = ps.fardStats(days, only: p)
                                bar(p.title, s.prayed, s.due, accent: accent, fg: fg)
                            }
                        }
                        .padding(16).glassCard(24)

                        VStack(alignment: .leading, spacing: 14) {
                            Text(L("السنن والنوافل")).font(.headline)
                            ForEach(Sunnah.allCases) { s in
                                bar(s.title, days.filter { ps.sunnahDone(s, on: $0) }.count, days.count, accent: accent.opacity(0.8), fg: fg)
                            }
                        }
                        .padding(16).glassCard(24)

                        if !habits.habits.isEmpty {
                            HStack(spacing: 10) {
                                tile("\(days.filter { habits.allDone($0) }.count.ar)", L("أيام أنجزت فيها كل عاداتك"))
                                tile(habits.rate(from: iv.start, to: min(Date(), iv.end.addingTimeInterval(-1))).map { "\(Int(($0 * 100).rounded()).ar)\(Lang.pct)" } ?? "—", L("إنجاز العادات"))
                            }
                        }
                        HStack(spacing: 10) {
                            tile("\(days.filter { ps.fasted($0) }.count.ar)", L("أيام صيام تطوع"))
                            tile("\(days.filter { a.done(.sabah, on: $0) }.count.ar)", L("أذكار الصباح"))
                            tile("\(days.filter { a.done(.masa, on: $0) }.count.ar)", L("أذكار المساء"))
                        }
                        if let c = Commitment.month(cursor.date) {
                            HStack {
                                Text(L("مؤشر الالتزام")).font(.headline)
                                Spacer()
                                Text(verbatim: L("{0}٪ · {1}", c.percent.ar, c.label)).font(.headline).foregroundStyle(accent)
                            }
                            .padding(16).glassCard(22)
                        }
                    }
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("التقرير الشهري"))
        .navigationBarTitleDisplayMode(.inline)   // v3.5: the month header was half under the large title
    }

    static func allDays(_ iv: DateInterval) -> [Date] {
        let cal = Calendar.current
        var d = cal.startOfDay(for: iv.start), out: [Date] = []
        let end = min(iv.end.addingTimeInterval(-1), Date())
        while d <= end { out.append(d); d = cal.date(byAdding: .day, value: 1, to: d)! }
        return out
    }

    private func bar(_ title: String, _ n: Int, _ total: Int, accent: Color, fg: Color) -> some View {
        let p = total == 0 ? 0 : Double(n) / Double(total)
        return HStack(spacing: 10) {
            Text(title).font(.system(size: 14, weight: .bold)).frame(width: 82, alignment: .leading)
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(fg.opacity(0.12))
                    Capsule().fill(LinearGradient(colors: [accent.opacity(0.7), accent], startPoint: .leading, endPoint: .trailing))
                        .frame(width: max(8, g.size.width * p))
                }
            }
            .frame(height: 12)
            Text(verbatim: "\(n.ar)/\(total.ar)").font(.system(size: 13, weight: .semibold)).monospacedDigit().frame(width: 58, alignment: .trailing)
        }
    }

    private func tile(_ v: String, _ t: String) -> some View {
        VStack(spacing: 4) {
            Text(v).font(.system(size: 24, weight: .heavy, design: .rounded))
            Text(t).font(.caption.weight(.semibold)).opacity(0.75).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity).frame(height: 80)
        .glassCard(20)
    }
}

// MARK: - تقدّمي (progress summary + commitment gauge)

struct ProgressScreen: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var q: QuitStore
    @EnvironmentObject var t: Tasbeeh
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let now = Date()
        let c = Commitment.month(now)
        let lastMonth = Calendar.current.date(byAdding: .month, value: -1, to: now)!
        let prev = Commitment.month(lastMonth)
        ZStack {
            ThemedBackground(category: .sabr)
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 14) {
                        Text(verbatim: L("مؤشر الالتزام · {0}", MonthName.of(now))).font(.headline)
                        GoalRing(progress: c?.score ?? 0, accent: accent, fg: fg, line: 18) {
                            VStack(spacing: 0) {
                                Text(verbatim: "\((c?.percent ?? 0).ar)\(Lang.pct)").font(.system(size: 50, weight: .heavy, design: .rounded))
                                Text(c?.label ?? L("ابدأ اليوم")).font(.system(size: 17, weight: .bold)).foregroundStyle(accent)
                            }
                        }
                        .frame(width: 210, height: 210)
                        if let c, let prev {
                            let diff = c.percent - prev.percent
                            Text(diff == 0 ? L("نفس الشهر الماضي") : (diff > 0 ? L("▲ {0}٪ عن الشهر الماضي", diff.ar) : L("▼ {0}٪ عن الشهر الماضي", (-diff).ar)))
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(diff >= 0 ? Color.green : Color.orange)
                        }
                        if let c {
                            VStack(spacing: 10) {
                                part(L("الفرائض"), c.fard, L("٦٠٪"), accent: accent, fg: fg)
                                part(L("السنن"), c.sunnah, L("٢٠٪"), accent: accent, fg: fg)
                                part(L("صيام التطوع"), c.fasting, L("١٠٪"), accent: accent, fg: fg)
                                part(L("أذكار الصباح والمساء"), c.adhkar, L("١٠٪"), accent: accent, fg: fg)
                            }
                            Text(verbatim: L("صيام التطوع محسوب من هدف {0} أيام في الشهر.", Commitment.fastingTarget.ar)).font(.caption2).opacity(0.6)
                        }
                    }
                    .padding(18).glassCard(28)

                    HStack(spacing: 10) {
                        tile("🔥 \(ps.fullStreak().ar)", L("أيام صلاة كاملة متتالية"))
                        tile(t.total.ar, L("تسبيحة في المسبحة"))
                    }
                    VStack(alignment: .leading, spacing: 10) {
                        Text(L("عدّادات الإقلاع")).font(.headline)
                        if q.lockEnabled && !q.unlocked {
                            Label(L("مقفلة — افتحها من قسم العدّادات"), systemImage: "lock.fill").opacity(0.7)
                        } else if q.counters.isEmpty {
                            Text(L("ما فيه عدّادات بعد")).opacity(0.7)
                        } else {
                            ForEach(q.counters) { c in
                                HStack {
                                    Text(c.label).font(.system(size: 15, weight: .bold))
                                    Spacer()
                                    Text(verbatim: L("{0} / {1} يوم", c.days.ar, c.goal.ar)).monospacedDigit()
                                }
                                ProgressView(value: c.goalProgress).tint(accent)
                            }
                        }
                    }
                    .padding(16).glassCard(24)
                    HabitsSummary(accent: accent)
                    NavigationLink { MonthlyReportView() } label: {
                        ThemedLabel(L("التقرير الشهري التفصيلي"), symbol: "chart.bar.fill").frame(maxWidth: .infinity).frame(height: 48)
                    }
                    .glassButtonStyle(prominent: true)
                    .tint(accent)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("تقدّمي"))
    }

    private func part(_ title: String, _ v: Double, _ w: String, accent: Color, fg: Color) -> some View {
        VStack(spacing: 4) {
            HStack {
                Text(title).font(.system(size: 14, weight: .bold))
                Text(verbatim: L("(الوزن {0})", w)).font(.caption2).opacity(0.6)
                Spacer()
                Text(verbatim: "\(Int((v * 100).rounded()).ar)\(Lang.pct)").font(.system(size: 14, weight: .bold)).monospacedDigit()
            }
            ProgressView(value: v).tint(accent)
        }
    }

    private func tile(_ v: String, _ t: String) -> some View {
        VStack(spacing: 4) {
            Text(v).font(.system(size: 24, weight: .heavy, design: .rounded))
            Text(t).font(.caption.weight(.semibold)).opacity(0.75).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity).frame(height: 84)
        .glassCard(20)
    }
}

// MARK: - Voluntary fasting (Hijri month calendar)

final class HijriCursor: ObservableObject { @Published var offset = 0 }

struct FastingView: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var cursor = HijriCursor()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let h = Hijri.calendar()
        let anchor = h.date(byAdding: .month, value: cursor.offset, to: Date()) ?? Date()
        let iv = h.dateInterval(of: .month, for: anchor)!
        var days: [Date] = []
        var d = iv.start
        while d < iv.end { days.append(d); d = h.date(byAdding: .day, value: 1, to: d)! }
        let lead = (Calendar(identifier: .gregorian).component(.weekday, from: iv.start) - 1)   // Sunday first
        let today = Calendar.current.startOfDay(for: Date())
        let mf = DateFormatter()
        mf.calendar = h; mf.locale = Lang.locale; mf.dateFormat = "MMMM y"
        let gf = DateFormatter()
        gf.locale = Lang.locale; gf.dateFormat = "d"

        return ZStack {
            ThemedBackground(category: .hikma)
            ScrollView {
                VStack(spacing: 16) {
                    HStack {
                        Button { withAnimation { cursor.offset -= 1 } } label: { Image(systemName: "chevron.backward").frame(width: 40, height: 40).glassCircle() }
                        Spacer()
                        VStack(spacing: 2) {
                            Text(mf.string(from: iv.start) + L(" هـ")).font(.title3.weight(.heavy))
                            Text(verbatim: L("صمت {0} يوم", days.filter { ps.fasted($0) }.count.ar)).font(.caption).opacity(0.75)
                        }
                        Spacer()
                        Button { withAnimation { cursor.offset += 1 } } label: { Image(systemName: "chevron.forward").frame(width: 40, height: 40).glassCircle() }
                    }
                    .buttonStyle(.plain)

                    VStack(spacing: 8) {
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
                            ForEach([L("أحد"), L("إثنين"), L("ثلاثاء"), L("أربعاء"), L("خميس"), L("جمعة"), L("سبت")], id: \.self) { w in
                                Text(w).font(.system(size: 11, weight: .bold)).opacity(0.7)
                            }
                            ForEach(0..<lead, id: \.self) { _ in Color.clear.frame(height: 50) }
                            ForEach(days, id: \.self) { day in
                                let tags = FastTag.tags(day)
                                let fasted = ps.fasted(day)
                                let future = day > today
                                let isToday = Calendar.current.isDate(day, inSameDayAs: today)
                                Button {
                                    guard !future else { return }
                                    withAnimation(.spring(duration: 0.25)) { ps.toggleFast(day) }
                                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                } label: {
                                    VStack(spacing: 1) {
                                        Text(h.component(.day, from: day).ar).font(.system(size: 16, weight: .heavy))
                                        Text(gf.string(from: day)).font(.system(size: 9, weight: .semibold)).opacity(0.6)
                                        HStack(spacing: 2) {
                                            ForEach(Array(tags.prefix(3).enumerated()), id: \.offset) { _, t in
                                                Circle().fill(t.color).frame(width: 5, height: 5)
                                            }
                                        }
                                        .frame(height: 6)
                                    }
                                    .frame(maxWidth: .infinity).frame(height: 54)
                                    .foregroundStyle(fasted ? Color.black : fg)
                                    .background(fasted ? accent : Color.clear, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(isToday ? accent : Color.clear, lineWidth: 2))
                                    .opacity(future ? 0.55 : 1)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                    .padding(12).glassCard(24)

                    VStack(alignment: .leading, spacing: 8) {
                        Text(L("دليل الألوان")).font(.headline)
                        ForEach([FastTag.monThu, .white, .arafah, .ashura, .shawwal, .ramadan, .eid], id: \.self) { t in
                            HStack(spacing: 8) {
                                Circle().fill(t.color).frame(width: 10, height: 10)
                                Text(t == .ashura ? L("تاسوعاء وعاشوراء") : t.title).font(.subheadline)
                            }
                        }
                        Text(L("اضغط على اليوم لتسجيل صيامه.")).font(.caption).opacity(0.6)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16).glassCard(22)

                    Toggle(L("ذكّرني مساء اليوم السابق"), isOn: $ps.fastReminders)
                        .padding(16).glassCard(22)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("الصيام التطوعي"))
    }
}


// MARK: - v3.3 month view: one cell per day (prayers prayed, «م» = معذورة)

struct MonthGrid: View {
    let month: DateInterval
    let accent: Color
    let fg: Color
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var profile: ProfileStore
    @EnvironmentObject var a: AdhkarStore

    var body: some View {
        let cal = Calendar.current
        let first = cal.startOfDay(for: month.start)
        let n = cal.range(of: .day, in: .month, for: first)?.count ?? 30
        let lead = (cal.component(.weekday, from: first) - cal.firstWeekday + 7) % 7
        let today = cal.startOfDay(for: Date())
        let names = cal.veryShortWeekdaySymbols
        let order = (0..<7).map { names[(cal.firstWeekday - 1 + $0) % 7] }
        let cols = Array(repeating: GridItem(.flexible(), spacing: 4), count: 7)
        return VStack(spacing: 8) {
            LazyVGrid(columns: cols, spacing: 4) {
                ForEach(0..<7, id: \.self) { i in Text(verbatim: order[i]).font(.caption2.weight(.bold)).opacity(0.6) }
                ForEach(0..<(lead + n), id: \.self) { i in
                    if i < lead { Color.clear.frame(height: 38) } else {
                        let day = cal.date(byAdding: .day, value: i - lead, to: first)!
                        cell(day, today: today)
                    }
                }
            }
            HStack(spacing: 12) {
                legend(accent, L("٥/٥"))
                legend(accent.opacity(0.45), L("ناقص"))
                if profile.isFemale { legend(Color.pink.opacity(0.55), L("معذورة")) }
                legend(.green, L("أذكار ✓"), dot: true)
            }
            .font(.caption2).opacity(0.8)
        }
    }

    private func cell(_ day: Date, today: Date) -> some View {
        let future = day > today
        let ex = profile.excused(day)
        let c = ps.prayedCount(on: day)
        let adhkar = a.done(.sabah, on: day) && a.done(.masa, on: day)
        let fill: Color = ex ? Color.pink.opacity(0.55) : (c == 0 ? fg.opacity(0.08) : accent.opacity(0.25 + 0.75 * Double(c) / 5))
        return ZStack(alignment: .bottom) {
            RoundedRectangle(cornerRadius: 8, style: .continuous).fill(future ? fg.opacity(0.04) : fill)
            VStack(spacing: 0) {
                Text(verbatim: Calendar.current.component(.day, from: day).ar).font(.system(size: 12, weight: .bold))
                Text(verbatim: ex ? (Lang.isArabic ? "م" : "—") : (future || c == 0 ? " " : c.ar)).font(.system(size: 9, weight: .semibold)).opacity(0.8)
            }
            .frame(maxHeight: .infinity)
            if adhkar && !future { Circle().fill(Color.green).frame(width: 5, height: 5).padding(.bottom, 3) }
        }
        .frame(height: 38)
        .overlay(RoundedRectangle(cornerRadius: 8, style: .continuous).stroke(day == today ? fg.opacity(0.8) : .clear, lineWidth: 1.5))
        .opacity(future ? 0.5 : 1)
    }

    private func legend(_ c: Color, _ t: String, dot: Bool = false) -> some View {
        HStack(spacing: 4) {
            if dot { Circle().fill(c).frame(width: 7, height: 7) } else { RoundedRectangle(cornerRadius: 3).fill(c).frame(width: 12, height: 12) }
            Text(verbatim: t)
        }
    }
}

/// Start / end the current period right from the report (the full log is in الملف الشخصي).
struct ExcuseInline: View {
    @EnvironmentObject var profile: ProfileStore
    @StateObject private var add = Box(false)
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let o = profile.ongoing {
                Text(verbatim: L("{0} مستمر منذ {1}", o.title, Hijri.string(o.start, year: false))).font(.subheadline.weight(.semibold))
                Button(L("انتهت اليوم")) { withAnimation { profile.endOngoing(on: Date()) } }.glassButtonStyle(prominent: true)
            } else {
                HStack(spacing: 8) {
                    Button(L("بدأ الحيض اليوم")) { withAnimation { profile.start("haid", on: Date()) } }.glassButtonStyle()
                    Button(L("بدأ النفاس اليوم")) { withAnimation { profile.start("nifas", on: Date()) } }.glassButtonStyle()
                }
            }
            HStack {
                Button { add.v = true } label: { Label(L("فترة سابقة"), systemImage: "plus") }.glassButtonStyle()
                Spacer()
                NavigationLink { ProfileSettingsView() } label: { Label(L("السجل"), systemImage: "list.bullet") }.glassButtonStyle()
            }
        }
        .font(.system(size: 14, weight: .semibold))
        .sheet(isPresented: $add.v) { AddExcuseSheet().environmentObject(profile) }
    }
}
