
import SwiftUI

/// Weekly challenge (Saturday → Friday). Labels only.
struct ChallengeDef {
    enum Auto { case fajr, five, adhkar, witr, fast }
    let id: Int
    let title: String
    let emoji: String
    var auto: Auto? = nil
    var weekdays: Set<Int>? = nil      // Calendar weekday numbers (1 = Sunday); nil = all 7 days

    static var list: [ChallengeDef] { [
        ChallengeDef(id: 0, title: L("صلّ الفجر في وقتها ٧ أيام"), emoji: "🌅", auto: .fajr),
        ChallengeDef(id: 1, title: L("أذكار الصباح والمساء كل يوم"), emoji: "📿", auto: .adhkar),
        ChallengeDef(id: 2, title: L("صدقة يومية ولو بسيطة"), emoji: "💝"),
        ChallengeDef(id: 3, title: L("ورد قرآن ٥ صفحات يومياً"), emoji: "📖"),
        ChallengeDef(id: 4, title: L("بدون أغاني أسبوع"), emoji: "🎧"),
        ChallengeDef(id: 5, title: L("صم الاثنين والخميس"), emoji: "🌙", auto: .fast, weekdays: [2, 5]),
        ChallengeDef(id: 6, title: L("النوم مبكراً"), emoji: "😴"),
        ChallengeDef(id: 7, title: L("الصلوات الخمس كاملة كل يوم"), emoji: "🕌", auto: .five),
        ChallengeDef(id: 8, title: L("صلاة الوتر كل ليلة"), emoji: "🌙", auto: .witr),
        ChallengeDef(id: 9, title: L("الاستغفار ١٠٠ مرة يومياً"), emoji: "🤲"),
        ChallengeDef(id: 10, title: L("تواصل مع قريب كل يوم"), emoji: "📞"),
        ChallengeDef(id: 11, title: L("بر الوالدين كل يوم"), emoji: "🤍"),
    ] }
    static func by(_ id: Int) -> ChallengeDef { list.first { $0.id == id } ?? list[0] }
    var autoNote: String? {
        switch auto {
        case .fajr: return L("يتسجّل تلقائياً من متابعة الصلاة")
        case .five: return L("يتسجّل تلقائياً من متابعة الصلاة")
        case .adhkar: return L("يتسجّل تلقائياً عند إتمام الأذكار")
        case .witr: return L("يتسجّل تلقائياً من متابعة السنن")
        case .fast: return L("يتسجّل تلقائياً من تقويم الصيام")
        case nil: return nil
        }
    }
}

struct WeekState: Codable { var cid: Int; var accepted = false; var manual: [String] = []; var badged = false }
struct Badge: Codable, Identifiable { var id: String { week }; let cid: Int; let week: String; let at: Date }

final class ChallengeStore: ObservableObject {
    static let shared = ChallengeStore()
    private let d = UserDefaults.standard
    @Published private(set) var weeks: [String: WeekState] { didSet { save() } }
    @Published private(set) var badges: [Badge] { didSet { save() } }

    init() {
        let d = UserDefaults.standard
        weeks = d.data(forKey: "ch.weeks").flatMap { try? JSONDecoder().decode([String: WeekState].self, from: $0) } ?? [:]
        badges = d.data(forKey: "ch.badges").flatMap { try? JSONDecoder().decode([Badge].self, from: $0) } ?? []
    }
    private func save() {
        if let a = try? JSONEncoder().encode(weeks) { d.set(a, forKey: "ch.weeks") }
        if let b = try? JSONEncoder().encode(badges) { d.set(b, forKey: "ch.badges") }
    }

    private var cal: Calendar { DayKey.cal }
    func weekStart(_ now: Date = Date()) -> Date {
        let t = cal.startOfDay(for: now)
        return cal.date(byAdding: .day, value: -(cal.component(.weekday, from: t) % 7), to: t)!   // Saturday
    }
    var key: String { DayKey.of(weekStart()) }
    var days: [Date] { (0..<7).map { cal.date(byAdding: .day, value: $0, to: weekStart())! } }

    var state: WeekState {
        if let s = weeks[key] { return s }
        let n = Int(weekStart().timeIntervalSince1970 / (7 * 86400))
        let won = Set(badges.map(\.cid))
        let order = (0..<ChallengeDef.list.count).map { ChallengeDef.list[($0 + n) % ChallengeDef.list.count] }
        return WeekState(cid: (order.first { !won.contains($0.id) } ?? order[0]).id)
    }
    var def: ChallengeDef { ChallengeDef.by(state.cid) }

    func accept() { var s = state; s.accepted = true; weeks[key] = s; check() }
    func choose(_ id: Int) { weeks[key] = WeekState(cid: id, accepted: true); check() }

    func required(_ day: Date) -> Bool { def.weekdays?.contains(cal.component(.weekday, from: day)) ?? true }
    func autoDone(_ day: Date) -> Bool {
        let ps = PrayerStore.shared, a = AdhkarStore.shared
        switch def.auto {
        case .fajr: return ps.prayed(.fajr, on: day)
        case .five: return ps.complete(day)
        case .adhkar: return a.done(.sabah, on: day) && a.done(.masa, on: day)
        case .witr: return ps.sunnahDone(.witr, on: day)
        case .fast: return ps.fasted(day)
        case nil: return false
        }
    }
    func done(_ day: Date) -> Bool { autoDone(day) || state.manual.contains(DayKey.of(day)) }
    var requiredDays: [Date] { days.filter(required) }
    var progress: Double {
        let r = requiredDays
        return r.isEmpty ? 0 : Double(r.filter(done).count) / Double(r.count)
    }
    var doneCount: Int { requiredDays.filter(done).count }

    func toggle(_ day: Date) {
        guard state.accepted, required(day), day <= Date(), !autoDone(day) else { return }
        var s = state
        let k = DayKey.of(day)
        if let i = s.manual.firstIndex(of: k) { s.manual.remove(at: i) } else { s.manual.append(k) }
        weeks[key] = s
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        check()
    }

    /// Awards the week's badge once every required day is done.
    func check() {
        var s = state
        guard s.accepted, !s.badged, !requiredDays.isEmpty, requiredDays.allSatisfy(done) else { return }
        s.badged = true
        weeks[key] = s
        badges.insert(Badge(cid: s.cid, week: key, at: Date()), at: 0)
        Celebration.shared.fire(title: L("🏅 وسام جديد!"), subtitle: L("أنجزت تحدي الأسبوع: {0}", def.title), withReward: false)
    }

    static func range(_ week: String) -> String {
        guard let s = DayKey.date(week), let e = DayKey.cal.date(byAdding: .day, value: 6, to: s) else { return "" }
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMM"
        return "\(f.string(from: s)) – \(f.string(from: e))"
    }
    @MainActor func share(_ b: Badge) {
        let r = ImageRenderer(content: BadgeShareCard(def: ChallengeDef.by(b.cid), range: ChallengeStore.range(b.week), font: Store.shared.font))
        r.scale = 3
        if let img = r.uiImage { Store.shared.shareItem = ShareItem(items: [img]) }
    }
}

/// Sat … Fri, one or two letters in the app language (v3.5).
private var dayLetters: [String] {
    var c = Calendar(identifier: .gregorian); c.locale = Lang.locale
    let s = c.veryShortStandaloneWeekdaySymbols      // Sun … Sat
    return Lang.isArabic ? ["س", "ح", "ن", "ث", "ر", "خ", "ج"] : [s[6], s[0], s[1], s[2], s[3], s[4], s[5]]
}

struct WeekDots: View {
    @EnvironmentObject var c: ChallengeStore
    var accent: Color
    var size: CGFloat = 16
    var tappable = false
    var body: some View {
        HStack(spacing: size * 0.35) {
            ForEach(Array(c.days.enumerated()), id: \.offset) { i, day in
                let req = c.required(day), ok = c.done(day)
                let today = DayKey.cal.isDateInToday(day)
                VStack(spacing: 3) {
                    ZStack {
                        Circle().fill(ok ? accent : Color.primary.opacity(req ? 0.14 : 0.05))
                        if ok { Image(systemName: "checkmark").font(.system(size: size * 0.5, weight: .heavy)).foregroundStyle(.white) }
                        if today { Circle().stroke(accent, lineWidth: 2).padding(-3) }
                    }
                    .frame(width: size, height: size)
                    if tappable { Text(verbatim: dayLetters[i]).font(.caption2.weight(.bold)).opacity(req ? 0.8 : 0.35) }
                }
                .frame(maxWidth: tappable ? .infinity : nil)
                .contentShape(Rectangle())
                .onTapGesture { if tappable { withAnimation(.spring(duration: 0.3)) { c.toggle(day) } } }
            }
        }
    }
}

/// Home tile.
struct ChallengeTile: View {
    @EnvironmentObject var c: ChallengeStore
    var accent: Color
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ThemedLabel(L("تحدي الأسبوع"), symbol: "flag.checkered").font(.system(size: 12, weight: .bold)).opacity(0.75)
            Text(verbatim: "\(c.def.emoji) \(c.def.title)").font(.system(size: 14, weight: .heavy)).lineLimit(2).minimumScaleFactor(0.8)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            if c.state.accepted {
                WeekDots(accent: accent, size: 13)
                ProgressView(value: c.progress).tint(accent)
            } else {
                Text(L("اقبل التحدي ←")).font(.system(size: 13, weight: .bold)).foregroundStyle(accent)
            }
        }
        .foregroundStyle(Palette.fg(dark: scheme == .dark))
        .frame(maxWidth: .infinity, minHeight: 128, alignment: .topLeading)
        .padding(14)
        .glassCard(24, interactive: true)
        .onAppear { c.check() }
    }
}

struct ChallengeScreen: View {
    @EnvironmentObject var c: ChallengeStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var picking = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let s = c.state, def = c.def
        ZStack {
            ThemedBackground(category: .hikma)
            ScrollView {
                VStack(spacing: 14) {
                    VStack(spacing: 12) {
                        Text(ChallengeStore.range(c.key)).font(.caption.weight(.semibold)).opacity(0.7)
                        Text(def.emoji).font(.system(size: 54))
                        Text(def.title).font(.title2.weight(.heavy)).multilineTextAlignment(.center)
                        if let n = def.autoNote { ThemedLabel(n, symbol: "wand.and.stars").font(.caption).opacity(0.7) }
                        if s.accepted {
                            WeekDots(accent: accent, size: 30, tappable: true).padding(.top, 4)
                            ProgressView(value: c.progress).tint(accent)
                            Text(verbatim: L("{0} من {1}", c.doneCount.ar, c.requiredDays.count.ar)).font(.headline).monospacedDigit()
                            if s.badged {
                                ThemedLabel(L("أنجزت التحدي 🏅"), symbol: "rosette").font(.headline).foregroundStyle(accent)
                                if let b = c.badges.first(where: { $0.week == c.key }) {
                                    Button { c.share(b) } label: { Label(L("مشاركة الإنجاز"), systemImage: "square.and.arrow.up").frame(maxWidth: .infinity).frame(height: 46) }
                                        .glassButtonStyle(prominent: true).tint(accent)
                                }
                            } else {
                                Text(L("اضغط على دائرة اليوم إذا أنجزته")).font(.caption).opacity(0.6)
                            }
                        } else {
                            Button { withAnimation { c.accept() } } label: {
                                Text(L("أقبل التحدي")).font(.headline).frame(maxWidth: .infinity).frame(height: 50)
                            }
                            .glassButtonStyle(prominent: true).tint(accent)
                        }
                        if !s.badged {
                            Button { picking.v = true } label: { Text(L("اختر تحدياً آخر")).font(.subheadline.weight(.bold)) }
                                .padding(.top, 2)
                        }
                    }
                    .padding(20).frame(maxWidth: .infinity).glassCard(28)

                    VStack(alignment: .leading, spacing: 12) {
                        Text(verbatim: L("أوسمتي ({0})", c.badges.count.ar)).font(.headline)
                        if c.badges.isEmpty {
                            Text(L("أنجز أول تحدي وتحصل على وسام 🏅")).font(.subheadline).opacity(0.7)
                        } else {
                            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 12) {
                                ForEach(c.badges) { b in
                                    let d = ChallengeDef.by(b.cid)
                                    Button { c.share(b) } label: {
                                        VStack(spacing: 5) {
                                            Text(d.emoji).font(.system(size: 28)).frame(width: 58, height: 58)
                                                .background(LinearGradient(colors: [.yellow, .orange], startPoint: .top, endPoint: .bottom).opacity(0.85), in: Circle())
                                                .overlay(Circle().stroke(.white.opacity(0.6), lineWidth: 2))
                                            Text(d.title).font(.system(size: 11, weight: .bold)).lineLimit(2).multilineTextAlignment(.center)
                                            Text(ChallengeStore.range(b.week)).font(.system(size: 9)).opacity(0.6)
                                        }
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            Text(L("اضغط على الوسام لمشاركته كصورة")).font(.caption2).opacity(0.55)
                        }
                    }
                    .padding(16).frame(maxWidth: .infinity, alignment: .leading).glassCard(24)
                }
                .foregroundStyle(fg)
                .padding(18)
            }
        }
        .navigationTitle(L("تحدي الأسبوع"))
        .onAppear { c.check() }
        .sheet(isPresented: $picking.v) {
            NavigationStack {
                List(ChallengeDef.list, id: \.id) { d in
                    Button { c.choose(d.id); picking.v = false } label: {
                        HStack { Text(d.emoji); Text(d.title).foregroundStyle(.primary); Spacer(); if d.id == s.cid { Image(systemName: "checkmark") } }
                    }
                }
                .navigationTitle(L("اختر التحدي"))
            }
            .environment(\.layoutDirection, Lang.direction)
            .presentationDetents([.medium, .large])
        }
    }
}

struct BadgeShareCard: View {
    let def: ChallengeDef
    let range: String
    var font: AppFont = .system
    var body: some View {
        ZStack {
            Category.hikma.gradient
            Circle().fill(.white.opacity(0.07)).frame(width: 300).offset(x: 150, y: -190)
            Circle().fill(.white.opacity(0.05)).frame(width: 220).offset(x: -140, y: 200)
            VStack(spacing: 16) {
                ThemedLabel(L("تحدي الأسبوع"), symbol: "flag.checkered")
                    .font(.system(size: 13, weight: .semibold))
                    .padding(.horizontal, 12).padding(.vertical, 5)
                    .background(.white.opacity(0.18), in: Capsule())
                Spacer(minLength: 0)
                Text(def.emoji).font(.system(size: 40)).frame(width: 96, height: 96)
                    .background(LinearGradient(colors: [.yellow, .orange], startPoint: .top, endPoint: .bottom), in: Circle())
                    .overlay(Circle().stroke(.white.opacity(0.7), lineWidth: 3))
                    .shadow(color: .black.opacity(0.25), radius: 10, y: 4)
                Text(L("🏅 وسام")).font(.system(size: 15, weight: .bold)).opacity(0.9)
                Text(L("أنجزت تحدي الأسبوع:")).font(font.font(20))
                Text(def.title).font(font.font(28, bold: true)).multilineTextAlignment(.center).minimumScaleFactor(0.6)
                Text(range).font(.system(size: 12, weight: .medium)).opacity(0.75)
                Spacer(minLength: 0)
                ShareFooter()          // v4.6: Telegram download line
            }
            .foregroundStyle(.white)
            .padding(28)
        }
        .frame(width: 360, height: 450)
        .shareDeveloperMark()          // v4.6
        .environment(\.layoutDirection, Lang.direction)
        .environment(\.colorScheme, .dark)
    }
}
