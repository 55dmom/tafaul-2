
import SwiftUI

// MARK: - الملف الشخصي (v3.3): age range + gender, asked once on first launch, editable in settings.
// For a woman, days she marks as الحيض or النفاس are left out of the prayer counts and the commitment
// index (shown as «معذورة»). Nothing else is inferred; everything stays on the device.

enum Gender: String, Codable, CaseIterable, Identifiable {
    case male, female
    var id: String { rawValue }
    var title: String { self == .male ? LX("ذكر", "GENDER_MALE") : L("أنثى") }
}

struct ExcusePeriod: Codable, Identifiable, Equatable {
    var id = UUID()
    var kind: String            // "haid" | "nifas"
    var start: Date
    var end: Date?              // nil = still ongoing
    var title: String { kind == "nifas" ? L("النفاس") : L("الحيض") }
}

final class ProfileStore: ObservableObject {
    static let shared = ProfileStore()
    static var ageRanges: [String] { [L("أقل من ١٣"), L("١٣–١٧"), L("١٨–٢٤"), L("٢٥–٣٤"), L("٣٥–٤٤"), L("٤٥–٥٤"), L("٥٥ فأكثر")] }
    private let d = UserDefaults.standard

    @Published var onboarded: Bool { didSet { d.set(onboarded, forKey: "pf.done") } }
    @Published var gender: Gender? { didSet { d.set(gender?.rawValue, forKey: "pf.gender"); changed() } }
    @Published var age: Int { didSet { d.set(age, forKey: "pf.age") } }          // index in ageRanges, -1 = not given
    @Published var periods: [ExcusePeriod] { didSet { save(); changed() } }

    init() {
        onboarded = d.bool(forKey: "pf.done")
        gender = d.string(forKey: "pf.gender").flatMap(Gender.init(rawValue:))
        age = d.object(forKey: "pf.age") == nil ? -1 : d.integer(forKey: "pf.age")
        periods = (d.data(forKey: "pf.periods")).flatMap { try? JSONDecoder().decode([ExcusePeriod].self, from: $0) } ?? []
    }
    /// v3.8: after a settings restore from the account (gender/age/onboarding only; excuse periods stay local).
    func reloadSynced() {
        let g = d.string(forKey: "pf.gender").flatMap(Gender.init(rawValue:))
        if g != gender { gender = g }
        let a = d.object(forKey: "pf.age") == nil ? -1 : d.integer(forKey: "pf.age")
        if a != age { age = a }
        let o = d.bool(forKey: "pf.done")
        if o && !onboarded { onboarded = true }
    }
    private func save() { if let data = try? JSONEncoder().encode(periods) { d.set(data, forKey: "pf.periods") } }
    private func changed() { Notifications.reschedule() }

    var isFemale: Bool { gender == .female }
    var ageTitle: String { age >= 0 && age < Self.ageRanges.count ? Self.ageRanges[age] : "—" }

    /// The day is inside a marked period (only for a woman).
    func excused(_ day: Date) -> Bool {
        guard isFemale, !periods.isEmpty else { return false }
        let cal = Calendar.current
        let x = cal.startOfDay(for: day)
        let today = cal.startOfDay(for: Date())
        return periods.contains { p in
            let s = cal.startOfDay(for: p.start)
            let e = cal.startOfDay(for: p.end ?? max(today, s))
            return x >= s && x <= e
        }
    }
    var ongoing: ExcusePeriod? { isFemale ? periods.first { $0.end == nil } : nil }

    func start(_ kind: String, on day: Date) {
        guard ongoing == nil else { return }
        periods.insert(ExcusePeriod(kind: kind, start: Calendar.current.startOfDay(for: day)), at: 0)
    }
    func endOngoing(on day: Date) {
        guard let i = periods.firstIndex(where: { $0.end == nil }) else { return }
        periods[i].end = max(Calendar.current.startOfDay(for: day), periods[i].start)
    }
    func add(_ p: ExcusePeriod) { periods.append(p); periods.sort { $0.start > $1.start } }
    func delete(_ p: ExcusePeriod) { periods.removeAll { $0.id == p.id } }
    func excusedCount(_ days: [Date]) -> Int { days.filter { excused($0) }.count }
}

// MARK: - First launch

final class OnbState: ObservableObject {
    @Published var step = 0
    @Published var gender: Gender? = nil
    @Published var age = -1
}

struct OnboardingView: View {
    @EnvironmentObject var profile: ProfileStore
    @EnvironmentObject var theme: ThemeStore
    @StateObject private var s = OnbState()
    @AppStorage("lang") private var lang = "ar"

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.40, green: 0.24, blue: 0.72), Color(red: 0.10, green: 0.05, blue: 0.24)],
                           startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea()
            VStack(spacing: 22) {
                HStack(spacing: 6) {
                    ForEach(0..<3) { i in Capsule().fill(.white.opacity(i <= s.step ? 0.95 : 0.3)).frame(height: 5) }
                }
                .padding(.top, 20)
                Spacer(minLength: 0)
                switch s.step {
                case 0: welcome
                case 1: genderStep
                default: ageStep
                }
                Spacer(minLength: 0)
                Button(action: nextTapped) {
                    Text(s.step == 2 ? L("ابدأ") : L("التالي"))
                        .font(.system(size: 19, weight: .bold))
                        .frame(maxWidth: .infinity).frame(height: 56)
                        .foregroundStyle(Color(red: 0.22, green: 0.12, blue: 0.45))
                        .background(.white, in: Capsule())
                }
                .buttonStyle(.plain)
                .disabled(s.step == 1 && s.gender == nil)
                .opacity(s.step == 1 && s.gender == nil ? 0.5 : 1)
                if s.step == 2 {
                    Button(L("تخطّي العمر")) { s.age = -1; finish() }.foregroundStyle(.white.opacity(0.8))
                }
            }
            .foregroundStyle(.white)
            .padding(24)
            .id(lang)
        }
        .environment(\.layoutDirection, Lang.direction)
        .environment(\.locale, Lang.locale)
        .animation(.easeInOut(duration: 0.3), value: s.step)
    }

    private var welcome: some View {
        VStack(spacing: 16) {
            Image(systemName: "sun.max.fill").font(.system(size: 52)).foregroundStyle(.yellow)
            Text(L("أهلًا بك في تفاؤل")).font(.system(size: 28, weight: .heavy)).multilineTextAlignment(.center)
            Text(L("سؤالين سريعين عشان نجهّز التطبيق لك. كل شيء يبقى على جوالك فقط، وتقدر تغيّره بعدين من الإعدادات."))
                .font(.system(size: 16, weight: .medium)).multilineTextAlignment(.center).opacity(0.85)
            // v3.5: language first
            Label(L("اللغة"), systemImage: "globe").font(.system(size: 15, weight: .bold)).opacity(0.9).padding(.top, 6)
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                ForEach(AppLang.allCases) { l in
                    Button { Lang.set(l) } label: {
                        Text(verbatim: l.native).font(.system(size: 15, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                            .frame(maxWidth: .infinity).frame(height: 40)
                            .background(.white.opacity(lang == l.rawValue ? 0.30 : 0.10), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(.white.opacity(lang == l.rawValue ? 0.9 : 0.15), lineWidth: 1.5))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var genderStep: some View {
        VStack(spacing: 18) {
            Text(L("الجنس")).font(.system(size: 28, weight: .heavy))
            HStack(spacing: 14) {
                ForEach(Gender.allCases) { g in
                    Button { s.gender = g } label: {
                        VStack(spacing: 10) {
                            Text(g == .male ? "👨🏻" : "👩🏻").font(.system(size: 46))
                            Text(g.title).font(.system(size: 20, weight: .bold))
                        }
                        .frame(maxWidth: .infinity).frame(height: 150)
                        .background(.white.opacity(s.gender == g ? 0.28 : 0.10), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(.white.opacity(s.gender == g ? 0.9 : 0.2), lineWidth: 2))
                    }
                    .buttonStyle(.plain)
                }
            }
            Text(s.gender == .female ? L("في التقرير الشهري تقدرين تسجّلين أيام الحيض والنفاس، وما تنحسب عليك في عدّ الصلوات ومؤشر الالتزام.")
                 : L("نختار لك ثيمًا مناسبًا، وتقدر تغيّره أي وقت."))
                .font(.footnote).multilineTextAlignment(.center).opacity(0.8)
        }
    }

    private var ageStep: some View {
        VStack(spacing: 16) {
            Text(L("العمر")).font(.system(size: 28, weight: .heavy))
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                ForEach(Array(ProfileStore.ageRanges.enumerated()), id: \.offset) { i, t in
                    Button { s.age = i } label: {
                        Text(t).font(.system(size: 17, weight: .bold))
                            .frame(maxWidth: .infinity).frame(height: 52)
                            .background(.white.opacity(s.age == i ? 0.28 : 0.10), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(.white.opacity(s.age == i ? 0.9 : 0.2), lineWidth: 1.5))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func nextTapped() {
        if s.step < 2 { s.step += 1 } else { finish() }
    }

    private func finish() {
        profile.gender = s.gender
        profile.age = s.age
        // preselect the theme that matches (the user can change it in المظهر)
        if theme.userPalette == .byCategory || theme.userPalette == .violet {
            theme.setUserPalette(s.gender == .female ? .blossom : .steel)
        }
        profile.onboarded = true
        Notifications.requestPermission()
    }
}

// MARK: - Settings: الملف الشخصي

struct ProfileSettingsView: View {
    @EnvironmentObject var profile: ProfileStore
    var body: some View {
        Form {
            Section {
                Picker(L("الجنس"), selection: Binding(get: { profile.gender ?? .male }, set: { profile.gender = $0 })) {
                    ForEach(Gender.allCases) { Text($0.title).tag($0) }
                }
                .pickerStyle(.segmented)
                Picker(L("العمر"), selection: $profile.age) {
                    Text(L("بدون")).tag(-1)
                    ForEach(Array(ProfileStore.ageRanges.enumerated()), id: \.offset) { i, t in Text(t).tag(i) }
                }
            } footer: {
                Text(L("محفوظ على جوالك فقط."))
            }
            if profile.isFemale {
                Section {
                    ExcuseLogList()
                } header: { Text(L("سجل الحيض والنفاس")) } footer: {
                    Text(L("الأيام المسجّلة لا تُحسب في عدّ الصلوات ولا في مؤشر الالتزام، وتظهر «معذورة». التطبيق لا يعطي أحكامًا فقهية؛ يُستثنى من العد ما تسجّلينه فقط."))
                }
            }
        }
        .navigationTitle(L("الملف الشخصي"))
    }
}

final class ExcuseDraft: ObservableObject {
    @Published var kind = "haid"
    @Published var start = Date()
    @Published var end = Date()
    @Published var ongoing = false
}

/// The period log: start/end of the current one, add a past one, delete.
struct ExcuseLogList: View {
    @EnvironmentObject var profile: ProfileStore
    @StateObject private var add = Box(false)
    var body: some View {
        Group {
            if let o = profile.ongoing {
                VStack(alignment: .leading, spacing: 6) {
                    Text(verbatim: L("{0} مستمر منذ {1} {2}", o.title, Hijri.weekday(o.start), Hijri.string(o.start, year: false))).font(.subheadline.weight(.semibold))
                    Button(L("انتهت اليوم")) { withAnimation { profile.endOngoing(on: Date()) } }
                        .buttonStyle(.borderedProminent)
                }
            } else {
                HStack {
                    Button(L("بدأ الحيض اليوم")) { withAnimation { profile.start("haid", on: Date()) } }
                    Spacer()
                    Button(L("بدأ النفاس اليوم")) { withAnimation { profile.start("nifas", on: Date()) } }
                }
                .buttonStyle(.bordered)
            }
            Button { add.v = true } label: { Label(L("إضافة فترة سابقة"), systemImage: "plus.circle") }
            ForEach(profile.periods) { p in
                HStack {
                    Text(p.title).font(.subheadline.weight(.bold))
                    Spacer()
                    Text(verbatim: Self.range(p)).font(.caption).foregroundStyle(.secondary)
                }
                .swipeActions { Button(role: .destructive) { profile.delete(p) } label: { Label(L("حذف"), systemImage: "trash") } }
            }
        }
        .sheet(isPresented: $add.v) { AddExcuseSheet().environmentObject(profile) }
    }
    static func range(_ p: ExcusePeriod) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d MMM"
        return f.string(from: p.start) + " – " + (p.end.map { f.string(from: $0) } ?? L("مستمر"))
    }
}

struct AddExcuseSheet: View {
    @EnvironmentObject var profile: ProfileStore
    @Environment(\.dismiss) private var dismiss
    @StateObject private var d = ExcuseDraft()
    var body: some View {
        NavigationStack {
            Form {
                Picker(L("النوع"), selection: $d.kind) {
                    Text(L("الحيض")).tag("haid")
                    Text(L("النفاس")).tag("nifas")
                }
                .pickerStyle(.segmented)
                DatePicker(L("البداية"), selection: $d.start, in: ...Date(), displayedComponents: .date)
                Toggle(L("مستمرة"), isOn: $d.ongoing).disabled(profile.ongoing != nil)
                if !d.ongoing {
                    DatePicker(L("النهاية"), selection: $d.end, in: d.start...Date(), displayedComponents: .date)
                }
            }
            .navigationTitle(L("فترة جديدة"))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(L("إلغاء")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(L("حفظ")) {
                        let cal = Calendar.current
                        profile.add(ExcusePeriod(kind: d.kind, start: cal.startOfDay(for: d.start),
                                                 end: d.ongoing ? nil : cal.startOfDay(for: max(d.end, d.start))))
                        dismiss()
                    }
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .presentationDetents([.medium])
    }
}
