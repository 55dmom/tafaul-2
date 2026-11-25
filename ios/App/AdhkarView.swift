
import SwiftUI
import UIKit

/// One entry of the verified adhkar file (adhkar_sabah_masa.json, shipped verbatim in the app bundle).
struct Dhikr: Decodable, Identifiable {
    var id: String
    var time: String          // sabah | masa | both | salah | nawm | dua
    let text: String
    let masa_text: String?
    let count: Int
    let kind: String          // dhikr | dua | quran | hadith
    let source: String?
    let grade: String?
    let reward: String?
    let basmala: String?
    let surah: String?
    let note: String?
    let category: String?
    let title: String?
    let altNote: String?
    let ref: String?          // v3.2 short reference («مسلم ٥٩١» / «البقرة: ٢٥٥»)
    let type: String?         // ayah | hadith | dhikr | dua
    let status: String?       // nil = verified, "disputed" = graders differ
    let partial: Bool?        // Qur'an excerpt that is part of an ayah

    private enum K: String, CodingKey { case id, time, text, masa_text, count, kind, source, grade, grading, reward, basmala, surah, note, category, title, label, alt, ref, type, status, partial }
    private struct Alt: Decodable { let note: String? }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: K.self)
        if let s = try? c.decode(String.self, forKey: .id) { id = s } else { id = String((try? c.decode(Int.self, forKey: .id)) ?? 0) }
        time = (try? c.decode(String.self, forKey: .time)) ?? "both"
        text = try c.decode(String.self, forKey: .text)
        masa_text = try? c.decode(String.self, forKey: .masa_text)
        count = max(1, (try? c.decode(Int.self, forKey: .count)) ?? 1)
        kind = (try? c.decode(String.self, forKey: .kind)) ?? "dhikr"
        source = try? c.decode(String.self, forKey: .source)
        grade = (try? c.decode(String.self, forKey: .grade)) ?? (try? c.decode(String.self, forKey: .grading))
        reward = try? c.decode(String.self, forKey: .reward)
        basmala = try? c.decode(String.self, forKey: .basmala)
        surah = try? c.decode(String.self, forKey: .surah)
        note = try? c.decode(String.self, forKey: .note)
        category = try? c.decode(String.self, forKey: .category)
        title = (try? c.decode(String.self, forKey: .title)) ?? (try? c.decode(String.self, forKey: .label))
        altNote = (try? c.decode(Alt.self, forKey: .alt))?.note
        ref = try? c.decode(String.self, forKey: .ref)
        type = try? c.decode(String.self, forKey: .type)
        status = try? c.decode(String.self, forKey: .status)
        partial = try? c.decode(Bool.self, forKey: .partial)
    }

    func text(for s: AdhkarSession) -> String { s == .masa ? (masa_text ?? text) : text }
    func fits(_ s: AdhkarSession) -> Bool { time == s.rawValue || (time == "both" && (s == .sabah || s == .masa)) }
    var kindTitle: String {
        switch kind {
        case "quran": return surah.map { Lang.isArabic ? "سورة " + $0 : L("قرآن") + " · " + $0 } ?? L("قرآن")
        case "dua": return L("دعاء")
        default: return L("ذكر")
        }
    }
}

enum AdhkarSession: String, CaseIterable, Identifiable {
    case sabah, masa, salah, nawm
    var id: String { rawValue }
    var title: String {
        switch self {
        case .sabah: return L("أذكار الصباح")
        case .masa: return L("أذكار المساء")
        case .salah: return L("أذكار بعد الصلاة")
        case .nawm: return L("أذكار النوم")
        }
    }
    var short: String {
        switch self {
        case .sabah: return L("الصباح")
        case .masa: return L("المساء")
        case .salah: return L("بعد الصلاة")
        case .nawm: return L("النوم")
        }
    }
    var symbol: String {
        switch self {
        case .sabah: return "sunrise.fill"
        case .masa: return "moon.stars.fill"
        case .salah: return "hands.sparkles.fill"
        case .nawm: return "bed.double.fill"
        }
    }
}

final class AdhkarStore: ObservableObject {
    static let shared = AdhkarStore()
    private let d = UserDefaults.standard
    private let baseAll: [Dhikr]
    private let baseDuas: [Dhikr]
    /// v3.9: published content merged into its native category
    @Published private(set) var serverAll: [Dhikr] = []
    @Published private(set) var serverDuas: [Dhikr] = []
    @Published private(set) var groups: [ServerSection] = []
    var all: [Dhikr] { baseAll + serverAll }
    var duas: [Dhikr] { baseDuas + serverDuas }
    @Published private(set) var favs: Set<String>

    @Published var session: AdhkarSession
    @Published private(set) var remaining: [String: Int]        // "id" → left, for today's session
    @Published var focus: String?
    @Published private(set) var doneDays: [String: Set<String>]  // session → day keys completed
    private var stateKey: String

    init() {
        if let url = Bundle.main.url(forResource: "adhkar_sabah_masa", withExtension: "json"),
           let data = try? Data(contentsOf: url),
           let list = try? JSONDecoder().decode([Dhikr].self, from: data) {
            baseAll = list + AdhkarStore.extra.0
        } else {
            baseAll = AdhkarStore.extra.0
        }
        baseDuas = AdhkarStore.extra.1
        favs = Set(UserDefaults.standard.stringArray(forKey: "adhkar.favs") ?? [])
        let s: AdhkarSession = AdhkarStore.defaultSession()
        session = s
        stateKey = ""
        remaining = [:]
        var dd: [String: Set<String>] = [:]
        for x in AdhkarSession.allCases { dd[x.rawValue] = Set(UserDefaults.standard.stringArray(forKey: "adhkar.done.\(x.rawValue)") ?? []) }
        doneDays = dd
        load()
    }

    /// Morning from Fajr until Asr, evening from Asr until Fajr.
    static func defaultSession(_ now: Date = Date()) -> AdhkarSession {
        guard let t = PrayerStore.shared.times(now) else { return Calendar.current.component(.hour, from: now) < 14 ? .sabah : .masa }
        return (now >= t.fajr && now < t.asr) ? .sabah : .masa
    }

    /// adhkar_salah_nawm.json (verified file, shipped verbatim): after-prayer + sleep adhkar, and situational duas.
    private struct Extra: Decodable { let after_salah: [Dhikr]?; let sleep: [Dhikr]?; let duas: [Dhikr]? }
    static let extra: ([Dhikr], [Dhikr]) = {
        guard let url = Bundle.main.url(forResource: "adhkar_salah_nawm", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let e = try? JSONDecoder().decode(Extra.self, from: data) else { return ([], []) }
        func tag(_ l: [Dhikr]?, _ t: String) -> [Dhikr] { (l ?? []).map { var x = $0; x.time = t; x.id = t + "." + x.id; return x } }
        return (tag(e.after_salah, "salah") + tag(e.sleep, "nawm"), tag(e.duas, "dua"))
    }()
    var sessions: [AdhkarSession] { AdhkarSession.allCases.filter { s in all.contains { $0.fits(s) } } }

    func setServer(dhikr: [Dhikr], duas: [Dhikr], groups: [ServerSection]) {
        serverAll = dhikr
        serverDuas = duas
        self.groups = groups
        if stateKey != "" { focus = items.first { left($0) > 0 }?.id }
    }

    func isFav(_ id: String) -> Bool { favs.contains(id) }
    /// v3.8: after a settings restore from the account.
    func reloadFavs() { favs = Set(UserDefaults.standard.stringArray(forKey: "adhkar.favs") ?? []) }
    func toggleFav(_ id: String) {
        if favs.contains(id) { favs.remove(id) } else { favs.insert(id) }
        d.set(Array(favs), forKey: "adhkar.favs")
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }
    func byID(_ id: String) -> Dhikr? { all.first { $0.id == id } ?? duas.first { $0.id == id } }

    var items: [Dhikr] { all.filter { $0.fits(session) } }

    /// After-prayer adhkar restart with each prayer; the others once a day.
    private func key(_ day: Date = Date()) -> String {
        var k = "adhkar.left.\(DayKey.of(day)).\(session.rawValue)"
        if session == .salah, let p = PrayerStore.shared.current() { k += ".\(p.rawValue)" }
        return k
    }

    func load() {
        stateKey = key()
        remaining = (d.dictionary(forKey: stateKey) as? [String: Int]) ?? [:]
        focus = items.first { left($0) > 0 }?.id
    }
    private var manualAt: Date?
    func switchTo(_ s: AdhkarSession) { session = s; manualAt = Date(); load() }
    /// On returning to the app: follow the time of day unless the user picked a session recently.
    func autoSession() {
        if let m = manualAt, Date().timeIntervalSince(m) < 3 * 3600 { load(); return }
        session = AdhkarStore.defaultSession()
        load()
    }

    func left(_ x: Dhikr) -> Int { remaining[x.id] ?? x.count }
    var progress: Double {
        let total = items.reduce(0) { $0 + $1.count }
        guard total > 0 else { return 0 }
        let left = items.reduce(0) { $0 + self.left($1) }
        return Double(total - left) / Double(total)
    }
    var finishedItems: Int { items.filter { left($0) == 0 }.count }

    func tap(_ x: Dhikr) {
        if stateKey != key() { load() }     // a new day began
        let l = left(x)
        guard l > 0 else { return }
        remaining[x.id] = l - 1
        d.set(remaining, forKey: stateKey)
        if l - 1 == 0 {
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            if let next = items.first(where: { left($0) > 0 }) {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    withAnimation(.easeInOut(duration: 0.45)) { self.focus = next.id }
                }
            } else {
                markDone()
            }
        } else {
            UIImpactFeedbackGenerator(style: .light).impactOccurred(intensity: 0.8)
        }
    }

    func reset(_ x: Dhikr) {
        remaining[x.id] = x.count
        d.set(remaining, forKey: stateKey)
    }
    func resetAll() {
        remaining = [:]
        d.set(remaining, forKey: stateKey)
        focus = items.first?.id
        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
    }

    private func markDone() {
        var set = doneDays[session.rawValue] ?? []
        set.insert(DayKey.of(Date()))
        doneDays[session.rawValue] = set
        d.set(Array(set), forKey: "adhkar.done.\(session.rawValue)")
        Celebration.shared.fire(title: L("أتممت {0}", session.title), subtitle: L("تقبّل الله منك"), withReward: false)
    }

    func done(_ s: AdhkarSession, on day: Date) -> Bool { doneDays[s.rawValue]?.contains(DayKey.of(day)) ?? false }
}

struct AdhkarView: View {
    @EnvironmentObject var a: AdhkarStore
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var tasbeeh: Tasbeeh
    @Environment(\.colorScheme) private var scheme
    @StateObject private var sheet = Box(0)      // 1 = دعائي, 2 = اقتراح
    @StateObject private var group = Box<String?>(nil)   // v3.9: a published adhkar sub-category

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        ZStack {
            ThemedBackground(category: .adhkar)
            VStack(spacing: 12) {
                header(fg: fg, dark: dark)
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 14) {
                            if a.all.isEmpty {
                                Text(L("تعذّر تحميل الأذكار")).padding(40)
                            }
                            ForEach(a.items) { x in
                                DhikrCard(x: x, fg: fg, accent: theme.palette.accent(dark: dark))
                                    .id(x.id)
                            }
                            Text(a.session == .sabah || a.session == .masa ? L("المرشّحات من حصن المسلم، والألفاظ والدرجات مراجعة في الدرر السنية وsunnah.com (الصحيح فقط). نص القرآن بالرسم العثماني من مشروع تنزيل (tanzil.net). اضغط ⓘ لترى مصدر كل ذكر.") : L("الألفاظ والدرجات مراجعة في الدرر السنية وsunnah.com (الصحيح فقط). نص القرآن بالرسم العثماني من مشروع تنزيل (tanzil.net). اضغط ⓘ لترى مصدر كل ذكر."))
                                .font(.caption).foregroundStyle(fg.opacity(0.6))
                                .multilineTextAlignment(.center)
                                .padding(.vertical, 20)
                        }
                        .padding(.horizontal, 18)
                        .padding(.bottom, 30)
                    }
                    .onChange16(of: a.focus) { _, id in
                        if let id { withAnimation(.easeInOut(duration: 0.45)) { proxy.scrollTo(id, anchor: .top) } }
                    }
                }
            }
        }
        .sheet(isPresented: Binding(get: { sheet.v == 1 }, set: { if !$0 { sheet.v = 0 } })) {
            DuasView().environmentObject(a).environmentObject(store).environmentObject(theme)
        }
        .sheet(isPresented: Binding(get: { sheet.v == 2 }, set: { if !$0 { sheet.v = 0 } })) {
            SuggestView().environmentObject(a).environmentObject(store).environmentObject(theme).environmentObject(tasbeeh)
        }
        .sheet(isPresented: Binding(get: { group.v != nil }, set: { if !$0 { group.v = nil } })) {
            NavigationStack {
                SectionScreen(id: group.v ?? "")
                    .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { group.v = nil } } }
            }
            .environmentObject(Remote.shared).environmentObject(store).environmentObject(theme)
            .environment(\.layoutDirection, Lang.direction)
        }
    }

    private func header(fg: Color, dark: Bool) -> some View {
        VStack(spacing: 12) {
            HStack {
                ScreenTitle(title: L("أذكاري"), subtitle: Hijri.weekday() + " · " + Hijri.string(), icon: "adhkar", fallback: "sunrise.fill")
                Button { sheet.v = 2 } label: {
                    ThemedGlyph(symbol: "sparkles").font(.title3.weight(.bold)).frame(width: 44, height: 44).glassCircle()
                }
                .foregroundStyle(fg)
                if !a.duas.isEmpty {
                    Button { sheet.v = 1 } label: {
                        ThemedLabel(L("دعائي"), symbol: "hands.and.sparkles.fill", tile: "duas").font(.system(size: 15, weight: .bold))
                            .padding(.horizontal, 12).frame(height: 44).glassCapsule()
                    }
                    .foregroundStyle(fg)
                }
                Menu {
                    TextSizeMenuItems()       // v3.10 b21
                    Button(role: .destructive) { withAnimation { a.resetAll() } } label: { Label(L("إعادة العدّ"), systemImage: "arrow.counterclockwise") }
                } label: {
                    Image(systemName: "ellipsis").font(.title3.weight(.bold)).frame(width: 44, height: 44).glassCircle()
                }
                .foregroundStyle(fg)
            }
            GlassGroup(spacing: 10) {
                HStack(spacing: 10) {
                    ForEach(a.sessions) { s in
                        let on = a.session == s
                        Button { withAnimation(.spring(duration: 0.35)) { a.switchTo(s) } } label: {
                            VStack(spacing: 2) {
                                ThemedGlyph(symbol: s.symbol, size: 14, weight: .bold)
                                Text(a.sessions.count > 2 ? s.short : s.title).font(.system(size: 13, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                            }
                                .frame(maxWidth: .infinity).frame(height: 50)
                                .foregroundStyle(on ? (dark ? Color.black : Color.white) : fg)
                                .background(on ? theme.palette.accent(dark: dark) : Color.clear, in: Capsule())
                                .glassCapsule()
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            if !a.groups.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(a.groups) { g in
                            Button { group.v = g.id } label: {
                                Label { Text(verbatim: g.title.text) } icon: { ThemedGlyph(symbol: g.icon) }
                                    .font(.system(size: 13, weight: .bold)).padding(.horizontal, 12).frame(height: 36)
                                    .glassCapsule()
                            }
                            .buttonStyle(.plain)
                            .foregroundStyle(fg)
                        }
                    }
                }
            }
            HStack(spacing: 10) {
                ProgressView(value: a.progress)
                    .tint(theme.palette.accent(dark: dark))
                Text(verbatim: "\(a.finishedItems.ar) / \(a.items.count.ar)")
                    .font(.system(size: 13, weight: .bold)).monospacedDigit()
                    .foregroundStyle(fg.opacity(0.8))
            }
            HStack(spacing: 8) {                             // v3.10 b21: streak 🔥 + text size
                if UserDefaults.standard.adhkarStreakOn {
                    AdhkarStreakRow(fg: fg, accent: theme.palette.accent(dark: dark))
                }
                Spacer(minLength: 0)
                TextSizeControl(compact: true).foregroundStyle(fg)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
    }
}

struct DhikrCard: View {
    let x: Dhikr
    let fg: Color
    let accent: Color
    @EnvironmentObject var a: AdhkarStore
    @EnvironmentObject var store: Store
    @AppStorage(TextScale.key) private var scale: Double = 1.0       // v3.10 b21
    @StateObject private var share = Box<ShareDhikr?>(nil)

    var body: some View {
        let k = CGFloat(TextScale.clamp(scale))
        let left = a.left(x)
        let done = left == 0
        let isFocus = a.focus == x.id
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(x.kindTitle)
                    .font(.system(size: 12, weight: .bold))
                    .padding(.horizontal, 10).padding(.vertical, 4)
                    .glassCapsule(interactive: false)
                if x.count > 1 {
                    Text(verbatim: L("{0} مرات", x.count.ar)).font(.system(size: 12, weight: .semibold)).opacity(0.7)
                }
                Spacer()
                if done { ThemedGlyph(symbol: "checkmark.seal.fill").foregroundStyle(accent).font(.title3) }
            }
            if x.kind == "quran", let b = x.basmala {
                Text(b)
                    .font(.custom("AmiriQuran-Regular", size: 19 * k, relativeTo: .body))
                    .frame(maxWidth: .infinity)
                    .opacity(0.85)
            }
            Text(x.text(for: a.session))
                .font(x.kind == "quran" ? .custom("AmiriQuran-Regular", size: 24 * k, relativeTo: .body) : store.font.font(21 * k, bold: false, scalable: true))
                .lineSpacing(x.kind == "quran" ? 14 * k : 9 * k)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
                .arabicText()
            if x.kind == "quran" { QuranMeaningView(id: x.id) }
            else { TranslationBlock(key: x.id + (a.session == .masa && x.masa_text != nil ? "#m" : "")) }
            if let r = x.reward, !r.isEmpty {
                Text(r)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(accent)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .arabicText()
                if let rt = Tr.text(x.id + "#r") {
                    Text(verbatim: rt).font(.system(size: 12, weight: .medium)).foregroundStyle(accent.opacity(0.85))
                        .frame(maxWidth: .infinity, alignment: .leading).fixedSize(horizontal: false, vertical: true)
                }
            }
            HStack(alignment: .center, spacing: 8) {
                SourceChip(line: x.sourceLine, disputed: x.disputed, label: x.disputedLabel)
                    .opacity(0.85)
                InfoButton { x.detail }
                if UserDefaults.standard.shareImageOn {
                    Button { openShare() } label: { Image(systemName: "square.and.arrow.up").font(.system(size: 15, weight: .semibold)) }
                        .buttonStyle(.plain).opacity(0.8)
                        .accessibilityLabel(L("مشاركة كصورة"))
                }
                Spacer(minLength: 0)
                counter(left: left, done: done)
            }
        }
        .foregroundStyle(fg)
        .padding(18)
        .glassCard(26, tint: isFocus && !done ? accent.opacity(0.18) : nil, interactive: true)
        .opacity(done ? 0.62 : 1)
        .scaleEffect(isFocus && !done ? 1.0 : 0.985)
        .contentShape(Rectangle())
        .onTapGesture { withAnimation(.spring(duration: 0.25)) { a.tap(x) } }
        .contextMenu {
            Button { a.reset(x) } label: { Label(L("إعادة هذا الذكر"), systemImage: "arrow.counterclockwise") }
            Button { UIPasteboard.general.string = x.text(for: a.session) } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
            if UserDefaults.standard.shareImageOn {
                Button { openShare() } label: { Label(L("مشاركة كصورة"), systemImage: "photo") }
            }
        }
        .animation(.spring(duration: 0.3), value: left)
        .sheet(item: $share.v) { DhikrShareSheet(item: $0).presentationDetents([.large]) }
    }

    private func openShare() {
        let masa = a.session == .masa && x.masa_text != nil
        share.v = ShareDhikr(x: x, text: x.text(for: a.session), trKey: x.id + (masa ? "#m" : ""))
    }

    private func counter(left: Int, done: Bool) -> some View {
        let p = x.count > 0 ? Double(x.count - left) / Double(x.count) : 1
        return ZStack {
            Circle().stroke(fg.opacity(0.15), lineWidth: 5)
            Circle().trim(from: 0, to: p)
                .stroke(accent, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                .rotationEffect(.degrees(-90))
            if done {
                Image(systemName: "checkmark").font(.system(size: 20, weight: .heavy))
            } else {
                Text(left.ar).font(.system(size: left >= 100 ? 15 : 19, weight: .heavy, design: .rounded))
                    .contentTransition(.numericText())
            }
        }
        .frame(width: 58, height: 58)
    }
}
