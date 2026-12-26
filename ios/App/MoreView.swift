
import SwiftUI
import UserNotifications
import UIKit
import WidgetKit

// MARK: - Morning / evening adhkar reminders

final class Reminders: ObservableObject {
    static let shared = Reminders()
    private let d = UserDefaults.standard

    @Published var morningOn: Bool { didSet { d.set(morningOn, forKey: "rem.mOn"); changed(turnedOn: morningOn) } }
    @Published var eveningOn: Bool { didSet { d.set(eveningOn, forKey: "rem.eOn"); changed(turnedOn: eveningOn) } }
    @Published var morning: Date { didSet { d.set(morning.timeIntervalSinceReferenceDate, forKey: "rem.m"); schedule() } }
    @Published var evening: Date { didSet { d.set(evening.timeIntervalSinceReferenceDate, forKey: "rem.e"); schedule() } }
    @Published var nightOn: Bool { didSet { d.set(nightOn, forKey: "rem.nOn"); changed(turnedOn: nightOn) } }
    @Published var night: Date { didSet { d.set(night.timeIntervalSinceReferenceDate, forKey: "rem.n"); schedule() } }
    @Published var fridayOn: Bool { didSet { d.set(fridayOn, forKey: "rem.fOn"); changed(turnedOn: fridayOn) } }
    @Published var friday: Date { didSet { d.set(friday.timeIntervalSinceReferenceDate, forKey: "rem.f"); schedule() } }
    @Published var denied = false

    private static func time(_ h: Int, _ m: Int) -> Date {
        Calendar.current.date(bySettingHour: h, minute: m, second: 0, of: Date()) ?? Date()
    }

    init() {
        let d = UserDefaults.standard
        morningOn = d.bool(forKey: "rem.mOn")
        eveningOn = d.bool(forKey: "rem.eOn")
        morning = d.object(forKey: "rem.m") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "rem.m")) : Reminders.time(6, 0)
        evening = d.object(forKey: "rem.e") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "rem.e")) : Reminders.time(17, 0)
        nightOn = d.bool(forKey: "rem.nOn")
        night = d.object(forKey: "rem.n") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "rem.n")) : Reminders.time(22, 30)
        fridayOn = d.bool(forKey: "rem.fOn")
        friday = d.object(forKey: "rem.f") != nil ? Date(timeIntervalSinceReferenceDate: d.double(forKey: "rem.f")) : Reminders.time(9, 0)
    }

    /// Short adhkar from the app's own verified list (dhikr and dua only, never hadith).
    static let pool: [Phrase] = Phrase.all.filter { $0.category == .adhkar && ($0.kind == .dhikr || $0.kind == .dua) && $0.plainLength <= 90 && !$0.disputed }

    private func changed(turnedOn: Bool) {
        if turnedOn {
            UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { ok, _ in
                DispatchQueue.main.async {
                    self.denied = !ok
                    self.schedule()
                }
            }
        } else {
            schedule()
        }
    }

    /// Called on every launch: tops the queue back up to 30 days.
    func refresh() {
        UNUserNotificationCenter.current().getNotificationSettings { s in
            DispatchQueue.main.async {
                self.denied = (s.authorizationStatus == .denied) && (self.morningOn || self.eveningOn || self.nightOn || self.fridayOn || PrayerStore.shared.checkReminders)
                self.schedule()
            }
        }
    }

    /// All local notifications are planned together (adhkar reminders, prayer checks, fasting reminders).
    func schedule() { Notifications.reschedule() }
}

// MARK: - الإعدادات (pushed from the home grid / gear)

struct MoreView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var rem: Reminders
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var profile: ProfileStore
    @EnvironmentObject var adhkar: AdhkarStore
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var habits: HabitStore
    @EnvironmentObject var remote: Remote
    @Environment(\.openURL) private var openURL

    private static var delays: [(Int, String)] { [(15, L("بعد ١٥ دقيقة من الأذان")), (20, L("بعد ٢٠ دقيقة")), (30, L("بعد ٣٠ دقيقة")),
                                                  (45, L("بعد ٤٥ دقيقة")), (60, L("بعد ساعة")), (0, L("قبل خروج الوقت بـ١٠ دقائق"))] }

    var body: some View {
        List {
            Section {
                NavigationLink { LanguagePickerView() } label: { row("globe", .blue, L("اللغة"), trailing: Lang.current.native) }
            }

            Section {
                NavigationLink { ProfileSettingsView() } label: {
                    row("person.crop.circle.fill", .blue, L("الملف الشخصي"),
                        trailing: (profile.gender?.title ?? "—") + (profile.age >= 0 ? " · " + profile.ageTitle : ""))
                }
            }

            Section {
                NavigationLink { ThemePickerView() } label: { row("paintpalette.fill", .pink, L("الثيم والألوان"), trailing: theme.forced == nil && theme.isAuto ? LX("تلقائي", "AUTO_PICK") : theme.palette.title) }
                NavigationLink { FontPickerView() } label: { row("textformat", .orange, L("الخط"), trailing: FontAuto.isOn(store) ? LX("تلقائي", "AUTO_PICK") : store.font.title) }
                NavigationLink { WidgetDesignView() } label: { row("square.on.square.squareshape.controlhandles", .purple, L("تصميم الويدجت")) }
                NavigationLink { HomeBgLibraryView() } label: { row("photo.on.rectangle.angled", .indigo, L("خلفية الرئيسية")) }
                NavigationLink { HomeCustomizeView() } label: { row("square.grid.2x2.fill", .teal, L("تخصيص الشاشة الرئيسية")) }
            } header: { Text(L("المظهر")) }

            // v3.7: update + downloaded content
            Section {
                if let lv = remote.pendingUpdate {
                    Button { openURL(lv.downloadURL) } label: {
                        row("arrow.down.app.fill", .green, L("تحديث متوفر"), trailing: L("الإصدار {0}", lv.version))
                    }
                    .foregroundStyle(.primary)
                }
                NavigationLink { PacksView() } label: {
                    row("square.and.arrow.down.on.square.fill", .indigo, L("المحتوى المحمّل"), trailing: remote.installed.isEmpty ? nil : remote.installed.count.ar)
                }
            } header: { Text(L("المحتوى والتحديثات")) }

            Section {
                Toggle(isOn: $ps.checkReminders) { row("checkmark.circle.fill", .green, L("«هل صليت؟» بعد كل صلاة")) }
                if ps.checkReminders {
                    Picker(L("وقت السؤال"), selection: $ps.checkDelay) {
                        ForEach(Notifications.delayOptions, id: \.0) { Text(verbatim: $0.1).tag($0.0) }
                    }
                    Text(verbatim: nextCheckLine).font(.footnote).foregroundStyle(.secondary)
                }
                Toggle(isOn: $rem.morningOn) { row("sunrise.fill", .orange, L("أذكار الصباح")) }
                if rem.morningOn { DatePicker(L("الوقت"), selection: $rem.morning, displayedComponents: .hourAndMinute) }
                Toggle(isOn: $rem.eveningOn) { row("moon.stars.fill", .indigo, L("أذكار المساء")) }
                if rem.eveningOn { DatePicker(L("الوقت"), selection: $rem.evening, displayedComponents: .hourAndMinute) }
                if adhkar.sessions.contains(.nawm) {
                    Toggle(isOn: $rem.nightOn) { row("bed.double.fill", .purple, L("أذكار النوم")) }
                    if rem.nightOn { DatePicker(L("الوقت"), selection: $rem.night, displayedComponents: .hourAndMinute) }
                }
                if FridayMode.enabled {
                    // v4.9.9 «وضع الجمعة» (replaces the single Friday reminder): الكهف · الصلاة على النبي ﷺ · آخر ساعة قبل المغرب
                    Toggle(isOn: Binding(get: { FridayMode.on }, set: { FridayMode.on = $0; rem.objectWillChange.send() })) {
                        VStack(alignment: .leading, spacing: 2) {
                            row("building.columns.fill", .teal, L("وضع الجمعة"))
                            Text(L("الكهف صباحًا · الصلاة على النبي ﷺ مرتين · آخر ساعة قبل المغرب")).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    if FridayMode.on { DatePicker(L("وقت تذكير الكهف"), selection: $rem.friday, displayedComponents: .hourAndMinute) }
                } else {
                    Toggle(isOn: $rem.fridayOn) { row("building.columns.fill", .teal, L("يوم الجمعة (الكهف والصلاة على النبي ﷺ)")) }
                    if rem.fridayOn { DatePicker(L("الوقت (كل جمعة)"), selection: $rem.friday, displayedComponents: .hourAndMinute) }
                }
                if AsmaFeatures.day {
                    Toggle(isOn: Binding(get: { AsmaDay.notifOn }, set: { AsmaDay.notifOn = $0; rem.objectWillChange.send() })) {
                        row("circle.dotted", .red, AsmaDay.title(AsmaData.load(), AsmaData.lang))
                    }
                }
                Toggle(isOn: $ps.fastReminders) { row("calendar", .indigo, L("تذكير صيام التطوع (الليلة قبله)")) }
                Toggle(isOn: $habits.remindOn) { row("checklist", .mint, L("تذكير عاداتي")) }
                if rem.denied {
                    Button(L("الإشعارات مقفلة — افتح الإعدادات وفعّلها")) {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }
                    .foregroundStyle(.red)
                }
            } header: {
                Text(L("التنبيهات"))
            } footer: {
                Text(verbatim: notifFooter)
            }

            NotificationTestSection()

            Section {
                // v3.10 b22: «حول التطبيق», «شارك التطبيق», and the updates channel (hidden until the server sets telegram_channel_url)
                NavigationLink { AboutView() } label: { row("info.circle.fill", .indigo, L("حول التطبيق")) }
                AppShareLink { row("square.and.arrow.up.fill", .green, L("شارك التطبيق")).foregroundStyle(.primary) }
                if let ch = AppInfo.channelURL {
                    Button { openURL(ch) } label: {
                        row("megaphone.fill", Color(red: 0.16, green: 0.62, blue: 0.90), L("قناة تفاؤل للتحديثات")).foregroundStyle(.primary)
                    }
                }
                if let yt = AppInfo.youtubeURL {     // v4.5: hidden until the server sets youtube_url / youtube_<handle>
                    Button { openURL(yt) } label: {
                        row("play.rectangle.fill", AppInfo.youtubeRed, L("قناة تفاؤل على يوتيوب")).foregroundStyle(.primary)
                    }
                }
                NavigationLink { DeveloperView() } label: { row("person.crop.circle.badge.questionmark", .blue, L("تواصل مع المطور")) }
                NavigationLink { HelpView() } label: { row("questionmark.circle.fill", .green, L("طريقة إضافة الأداة")) }
            }

            Section {
                Text(L(PrivacyText.about))      // v3.7: the app now talks to its server (anonymous counter + messages)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                Text(L(PrivacyText.account))    // v3.8: optional Google sign-in
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                if let pu = PrivacyText.url {   // v5.0.2 b51: the full privacy policy on the web
                    Link(destination: pu) { Label(L(PrivacyText.label), systemImage: "hand.raised.fill") }
                }
                NavigationLink { LicensesView() } label: { Text(L("المصادر والتراخيص")) }
                HStack {
                    Text(L("الإصدار"))
                    Spacer()
                    Text(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")
                        .foregroundStyle(.secondary)
                }
            } header: { Text(L("عن التطبيق")) }
        }
        .navigationTitle(L("الإعدادات"))
        .onAppear { rem.refresh() }
    }

    private var nextCheckLine: String {
        guard let n = Notifications.nextCheck, n.date > Date() else {
            return L("لا يوجد سؤال «هل صليت؟» مجدول حاليًا — افتح التطبيق مرة ليُجدوَل.")
        }
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "EEEE h:mm a"
        return L("أول سؤال قادم: «{0}» — {1}", n.title, f.string(from: n.date))
    }

    private var notifFooter: String {
        var t = L("التذكيرات اليومية والجمعة تتكرر تلقائيًا ولا تتوقف. «هل صليت؟» يتغيّر وقته كل يوم، فيُجدوَل مسبقًا لعدة أيام ويتجدد كلما فتحت التطبيق (وأحيانًا في الخلفية).")
        if let u = Notifications.plannedUntil {
            let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "EEEE d MMMM"
            t += L(" مجدول حاليًا حتى {0}.", f.string(from: u))
        }
        if profile.ongoing != nil { t += L(" لا يظهر خلال فترة العذر المسجّلة.") }
        return t
    }

    private func row(_ icon: String, _ color: Color, _ title: String, trailing: String? = nil) -> some View {
        HStack(spacing: 12) {
            TileIcon(tileId: ThemeIconSets.rowKey(icon), fallback: icon, size: 15)     // v3.10 b20: follows the occasion theme
                .font(.system(size: 15, weight: .semibold))
                .frame(width: 30, height: 30)
                .tileStyle56(color, radius: 8)        // v4.9.6
            Text(title)
            if let t = trailing {
                Spacer()
                Text(t).foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Fonts

struct FontPickerView: View {
    @EnvironmentObject var store: Store

    var body: some View {
        List {
            // v3.9 b15: «تلقائي» first — the app's original font, and the default for everyone who never picked one
            Section {
                Button {
                    FontAuto.pick(store)
                } label: {
                    HStack(alignment: .center, spacing: 12) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(LX("تلقائي", "AUTO_PICK")).font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                            Text(store.current.text)
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(.primary)
                                .lineLimit(3)
                                .minimumScaleFactor(0.7)
                        }
                        Spacer(minLength: 8)
                        let on = FontAuto.isOn(store)
                        Image(systemName: on ? "checkmark.circle.fill" : "circle")
                            .font(.title2)
                            .foregroundStyle(on ? Color.accentColor : Color.secondary)
                    }
                    .padding(.vertical, 6)
                }
            }
            Section {
                ForEach(AppFont.allCases) { f in
                    Button {
                        UserDefaults.standard.set(true, forKey: "font.manual")
                        FontRegistry.select(nil)          // v3.9: a built-in font replaces a published one
                        withAnimation { store.font = f }
                        store.objectWillChange.send()
                        WidgetCenter.shared.reloadAllTimelines()
                    } label: {
                        HStack(alignment: .center, spacing: 12) {
                            VStack(alignment: .leading, spacing: 6) {
                                Text(f.title).font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                                Text(store.current.text)
                                    .font(f == .system ? .system(size: 20, weight: .bold) : f.font(20))
                                    .foregroundStyle(.primary)
                                    .lineLimit(3)
                                    .minimumScaleFactor(0.7)
                            }
                            Spacer(minLength: 8)
                            let on = store.font == f && (f != .system || AppFont.custom == nil) && !FontAuto.isOn(store)
                            Image(systemName: on ? "checkmark.circle.fill" : "circle")
                                .font(.title2)
                                .foregroundStyle(on ? Color.accentColor : Color.secondary)
                        }
                        .padding(.vertical, 6)
                    }
                }
            } footer: {
                Text(verbatim: L("{0} خطًا عربيًا مجانيًا (رخصة OFL) + خط الجوال. المعاينة على النص الحالي.", AppFont.allCases.count - 1))
            }

            // v3.9: fonts published from the dashboard join the list
            if !FontRegistry.fonts.isEmpty {
                Section(L("خطوط مضافة")) {
                    ForEach(FontRegistry.fonts) { f in
                        Button {
                            UserDefaults.standard.set(true, forKey: "font.manual")
                            withAnimation { store.font = .system }
                            FontRegistry.select(f.id)
                            store.objectWillChange.send()
                        } label: {
                            HStack(alignment: .center, spacing: 12) {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text(verbatim: f.name.text).font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                                    Text(store.current.text).font(.custom(f.ps, fixedSize: 20)).foregroundStyle(.primary)
                                        .lineLimit(3).minimumScaleFactor(0.7)
                                }
                                Spacer(minLength: 8)
                                let on = FontRegistry.selected == f.id && AppFont.custom != nil
                                Image(systemName: on ? "checkmark.circle.fill" : "circle").font(.title2)
                                    .foregroundStyle(on ? Color.accentColor : Color.secondary)
                            }
                            .padding(.vertical, 6)
                        }
                    }
                }
            }
            Section {
                Text(L("أداة «تصميمي» تأخذ خطها من «تصميم الويدجت». الأدوات الأخرى تتبع خط التطبيق إذا وصلها الإعداد، وأدوات «منوّع · خط …» لها خط ثابت."))
            } header: { Text(L("خط الأداة في شاشة القفل")) }
        }
        .navigationTitle(L("الخط"))
    }
}

/// v3.9 b15: «تلقائي» in «الخط» — the original font («الافتراضي», no pack font) and nothing picked by hand ("font.manual", a Bool).
enum FontAuto {
    static func isOn(_ store: Store) -> Bool {
        !UserDefaults.standard.bool(forKey: "font.manual") && store.font == .system && AppFont.custom == nil
    }
    static func pick(_ store: Store) {
        UserDefaults.standard.set(false, forKey: "font.manual")
        FontRegistry.select(nil)
        withAnimation { store.font = .system }
        store.objectWillChange.send()
        WidgetCenter.shared.reloadAllTimelines()
    }
}

// MARK: - Developer

struct DeveloperView: View {
    @Environment(\.openURL) private var openURL
    @ObservedObject private var remote = Remote.shared          // v3.10 b22: links can come from the server (AppInfo)
    private var telegram: URL { AppInfo.telegram }
    private var email: String { AppInfo.email }

    private var mailURL: URL? {
        let subject = L("تطبيق تفاؤل").addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        return URL(string: "mailto:\(email)?subject=\(subject)")
    }

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.10, green: 0.14, blue: 0.24), Color(red: 0.03, green: 0.05, blue: 0.10)],
                           startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            ScrollView {
                VStack(spacing: 22) {
                    Group {
                        if let icon = UIImage(named: "AppIcon60x60") {
                            Image(uiImage: icon).resizable()
                        } else {
                            Category.amal.gradient.overlay(Image(systemName: "sun.max.fill").font(.largeTitle).foregroundStyle(.white))
                        }
                    }
                    .frame(width: 96, height: 96)
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .shadow(color: .black.opacity(0.4), radius: 14, y: 6)
                    .padding(.top, 30)

                    VStack(spacing: 8) {
                        Text(L("تواصل مع المطور")).font(.system(size: 26, weight: .heavy))
                        Text(L("عندك اقتراح أو ملاحظة؟ يسعدنا نسمع منك 🤍"))
                            .font(.subheadline).foregroundStyle(.white.opacity(0.7))
                            .multilineTextAlignment(.center)
                    }
                    .foregroundStyle(.white)

                    VStack(spacing: 14) {
                        // v4.6 b31: «تواصل مع المطور» = personal Telegram @a16da + email + personal Instagram @55d_mom — always shown, no flags.
                        // The app's channel / Instagram / YouTube rows live in «حول التطبيق» → «قنوات خاصة بالتطبيق».
                        contactButton(icon: "paperplane.fill", title: L("تيليجرام"), subtitle: AppInfo.telegramHandle,
                                      colors: [Color(red: 0.16, green: 0.67, blue: 0.93), Color(red: 0.09, green: 0.47, blue: 0.80)]) {
                            openURL(telegram)
                        }
                        contactButton(icon: "envelope.fill", title: L("البريد الإلكتروني"), subtitle: email,
                                      colors: [Color(red: 0.95, green: 0.55, blue: 0.27), Color(red: 0.86, green: 0.30, blue: 0.30)]) {
                            if let u = mailURL { openURL(u) }
                        }
                        .contextMenu {
                            Button { UIPasteboard.general.string = email } label: { Label(L("نسخ الإيميل"), systemImage: "doc.on.doc") }
                        }
                        contactButton(icon: "", title: L("إنستغرام"), subtitle: AppInfo.developerInstagramHandle, colors: InstagramGlyph.colors.reversed()) {
                            openURL(AppInfo.developerInstagram)
                        }
                    }
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 40)
            }
        }
        .navigationTitle("")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func contactButton(icon: String, title: String, subtitle: String, colors: [Color], action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Group {
                    if icon.isEmpty { InstagramGlyph(size: 24) } else { Image(systemName: icon) }
                }
                    .font(.system(size: 22, weight: .semibold))
                    .frame(width: 48, height: 48)
                    .background(.white.opacity(0.22), in: Circle())
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.system(size: 18, weight: .bold))
                    Text(subtitle).font(.system(size: 14, weight: .medium)).opacity(0.85)
                        .environment(\.layoutDirection, .leftToRight)
                }
                Spacer()
                Image(systemName: "chevron.forward").font(.headline).opacity(0.7)
            }
            .foregroundStyle(.white)
            .padding(16)
            .background(LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing),
                        in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .shadow(color: colors[1].opacity(0.4), radius: 12, y: 6)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Help

struct HelpView: View {
    private let steps = [
        L("اضغط مطولًا على شاشة القفل ثم «تخصيص»"),
        L("اختر «شاشة القفل» واضغط على خانة الأدوات تحت الساعة"),
        L("ابحث عن «تفاؤل» واختر الشكل المستطيل"),
        L("اختر النوع: «تصميمي» (اللي صمّمته)، منوّع، أذكار، أبيات شعر، أو «منوّع · خط …»"),
        L("العبارة تتغيّر كل دقيقتين، واضغط عليها يفتح التطبيق"),
    ]
    var body: some View {
        List {
            Section(L("إضافة الأداة لشاشة القفل")) {
                ForEach(Array(steps.enumerated()), id: \.offset) { i, s in
                    HStack(alignment: .top, spacing: 12) {
                        Text(verbatim: "\(i + 1)").font(.headline).frame(width: 24)
                        Text(s)
                    }
                }
            }
            Section(L("الشاشة الرئيسية")) {
                Text(L("اضغط مطولًا على الشاشة الرئيسية ثم «تعديل» ← «إضافة أداة» وابحث عن «تفاؤل» واختر الحجم الصغير أو المتوسط."))
            }
            Section(L("ما طلع «تفاؤل» في قائمة الأدوات؟")) {
                Text(L("افتح التطبيق مرة بعد التثبيت، وتأكد إن تطبيق التوقيع ما حذف الإضافات (PlugIns) وقت التوقيع، وبعدها أعد تشغيل الجوال."))
            }
        }
        .navigationTitle(L("طريقة الإضافة"))
    }
}


// MARK: - Themes

struct ThemePickerView: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @AppStorage("glass.mode") private var glassMode = ""          // v3.10 b18
    @AppStorage("glass.default") private var glassDefault = false
    @AppStorage("cat.blur35") private var catBlur = 35.0   // b76: backdrop blur % (35 default, Marco)
    @Namespace private var modeLens

    // b76 (Marco): NO full-screen blur while switching appearance. The liquid-glass
    // lens slides and stretches between the options, the sun morphs to a crescent,
    // and the app colours flow light <-> dark in one smooth animation.
    private func switchAppearance(_ a: Appearance) {
        guard a != theme.appearance else { return }
        withAnimation(.spring(response: 0.55, dampingFraction: 0.68)) { theme.appearance = a }
    }

    var body: some View {
        let dark = scheme == .dark
        List {
            // v3.9 b15: «تلقائي» first — the original theme; occasion/dashboard themes may apply again
            Section {
                Button { withAnimation { theme.pickAuto() } } label: {
                    HStack(spacing: 12) {
                        swatch(theme.autoPalette, accent: nil, dark: dark, label: LX("تلقائي", "AUTO_PICK")).frame(width: 110)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(LX("تلقائي", "AUTO_PICK")).font(.subheadline.weight(.bold)).foregroundStyle(.primary)
                            Text(L("الثيم الأصلي للتطبيق، ويتغيّر تلقائيًا مع ثيمات المناسبات."))
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 4)
                        let on = theme.forced == nil && theme.isAuto
                        Image(systemName: on ? "checkmark.circle.fill" : "circle")
                            .font(.title2)
                            .foregroundStyle(on ? Color.accentColor : Color.secondary)
                    }
                    .padding(.vertical, 4)
                }
                .buttonStyle(.plain)
                .disabled(theme.forced != nil)
                .opacity(theme.forced != nil ? 0.5 : 1)
            }
            Section(L("الوضع")) {
                // b76: liquid-glass lens slides and stretches between تلقائي/فاتح/داكن;
                // no screen blur at all, colours flow smoothly — no abrupt cut.
                HStack(spacing: 4) {
                    ForEach(Appearance.allCases, id: \.rawValue) { a in
                        let sel = theme.appearance == a
                        Button { switchAppearance(a) } label: {
                            HStack(spacing: 6) {
                                // b75 sun/moon capsule: the icon morphs sun → eclipse → crescent
                                // as the lens slides; auto keeps its half-circle mark.
                                ZStack {
                                    Image(systemName: a == .dark ? "moon.fill" : (a == .light ? "sun.max.fill" : "circle.lefthalf.filled"))
                                        .font(.system(size: 14, weight: .semibold))
                                        .rotationEffect(.degrees(sel ? 0 : -40))
                                        .scaleEffect(sel ? 1.12 : 0.92)
                                    if a == .dark {
                                        Circle().fill(Color.black.opacity(sel ? 0.18 : 0))
                                            .frame(width: 13, height: 13)
                                            .offset(x: sel ? 5 : 12, y: -3)
                                    }
                                }
                                .animation(.spring(response: 0.45, dampingFraction: 0.72), value: sel)
                                Text(verbatim: a.title)
                                    .font(.system(size: 14, weight: sel ? .bold : .medium))
                            }
                            .frame(maxWidth: .infinity).padding(.vertical, 9)
                                .foregroundStyle(sel ? Color.white : Color.primary)
                                .background {
                                    if sel {
                                        // b76 liquid-glass lens: translucent accent with a
                                        // bright top sheen and a hairline rim; matchedGeometry
                                        // under the spring makes it stretch as it slides.
                                        Capsule()
                                            .fill(LinearGradient(colors: [Color.accentColor.opacity(0.92),
                                                                          Color.accentColor.opacity(0.72)],
                                                                 startPoint: .top, endPoint: .bottom))
                                            .overlay(Capsule().fill(LinearGradient(colors: [.white.opacity(0.38), .white.opacity(0.04)],
                                                                                   startPoint: .top, endPoint: .center)))
                                            .overlay(Capsule().stroke(.white.opacity(0.45), lineWidth: 0.8))
                                            .matchedGeometryEffect(id: "modeLens", in: modeLens)
                                            .shadow(color: Color.accentColor.opacity(0.28), radius: 7, y: 2)
                                    }
                                }
                                .contentShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(4)
                .background(Color.primary.opacity(0.08), in: Capsule())
                .animation(.spring(response: 0.55, dampingFraction: 0.68), value: theme.appearance)
            }
            IconStyleSection56()         // v4.9.6: «شكل الأيقونات»
            // v3.10: occasion decorations (lanterns, sheep, flags, patterns, tile icons)
            Section {
                Toggle(isOn: $theme.decorOn.animation()) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(L("زينة المناسبات")).font(.subheadline.weight(.bold))
                        Text(L("فوانيس وزخارف وأيقونات تتغيّر مع ثيم المناسبة.")).font(.footnote).foregroundStyle(.secondary)
                    }
                }
                // Liquid Glass switch for the whole app (Marco 2026-12-22): ON by default, choice saved in "glass.mode"
                Toggle(isOn: Binding(get: { GlassPref.on(mode: glassMode, def: glassDefault) },
                                     set: { v in withAnimation { glassMode = v ? "on" : "off" } })) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(L("تأثير الزجاج الشفاف")).font(.subheadline.weight(.bold))
                        Text(L("زجاج شفاف على البطاقات والشريط والأزرار في التطبيق كامل. عند إيقافه تصير بلون الثيم وأوضح للقراءة.")).font(.footnote).foregroundStyle(.secondary)
                    }
                }
                VStack(alignment: .leading, spacing: 3) {
                    HStack {
                        Text(L("تغبيش خلفية التصنيفات")).font(.subheadline.weight(.bold))
                        Spacer()
                        Text(verbatim: "\(Int(catBlur).ar)٪").font(.subheadline.weight(.semibold)).foregroundStyle(.secondary)
                    }
                    Slider(value: $catBlur, in: 0...60, step: 1)
                    Text(L("درجة تغبيش الشاشة خلف أزرار التصنيفات عند فتحها.")).font(.footnote).foregroundStyle(.secondary)
                }
            }
            AppIconPickerSection()       // v3.10 b20: «أيقونة التطبيق»
            // v3.9: a theme the dashboard made mandatory for everyone
            if let f = theme.forced {
                Section {
                    HStack(spacing: 12) {
                        swatch(f.palette ?? theme.userPalette, accent: f.accent, dark: dark, label: f.name.text).frame(width: 110)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(verbatim: L("ثيم «{0}» مفعّل الآن", f.name.text)).font(.subheadline.weight(.bold))
                            Text(L("فعّلته إدارة التطبيق لكل المستخدمين بمناسبة الوقت. يرجع ثيمك تلقائيًا لما ينتهي."))
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
            // v3.9: optional themes switched on in the dashboard (occasions + published themes)
            if !theme.state.options.isEmpty {
                Section {
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                        ForEach(theme.state.options) { o in
                            Button { withAnimation { theme.pickTheme(o.id) } } label: {
                                VStack(spacing: 8) {
                                    swatch(o.palette ?? theme.userPalette, accent: o.accent, dark: dark, label: o.name.text)
                                        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous)
                                            .stroke(theme.forced == nil && theme.choice == o.id ? Color.accentColor : Color.clear, lineWidth: 3))
                                    Text(verbatim: o.name.text).font(.footnote.weight(.semibold)).foregroundStyle(.primary).lineLimit(1).minimumScaleFactor(0.8)
                                }
                            }
                            .buttonStyle(.plain)
                            .disabled(theme.forced != nil)
                        }
                    }
                    .padding(.vertical, 6)
                    .opacity(theme.forced != nil ? 0.5 : 1)
                } header: { Text(L("ثيمات المناسبات")) }
            }
            Section {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    ForEach(Palette.allCases.filter { $0 != .yemen && $0 != .saudi }) { p in
                        Button { withAnimation { theme.pick(p) } } label: {
                            VStack(spacing: 8) {
                                ZStack {
                                    p.gradient(dark: dark, category: .amal)
                                    Circle().fill(p.accent(dark: dark)).frame(width: 22).offset(x: 34, y: -22)
                                    Text(p == .steel ? L("رجالي") : (p == .blossom ? L("نسائي") : Lang.appName)).font(.system(size: 18, weight: .heavy)).foregroundStyle(Palette.fg(dark: dark))
                                }
                                .frame(height: 86)
                                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous)
                                    .stroke(theme.forced == nil && theme.choice == nil && !theme.isAuto && theme.userPalette == p ? Color.accentColor : Color.clear, lineWidth: 3))
                                Text(p.title).font(.footnote.weight(.semibold)).foregroundStyle(.primary)
                            }
                        }
                        .buttonStyle(.plain)
                        .disabled(theme.forced != nil)
                    }
                }
                .padding(.vertical, 6)
                .opacity(theme.forced != nil ? 0.5 : 1)
            } header: { Text(L("الخلفية")) } footer: {
                Text(L("«حسب العبارة» يغيّر اللون مع نوع النص. الثيم الرجالي والنسائي يُقترحان حسب اختيارك في البداية، وتقدر تغيّر متى شئت."))
            }
        }
        .navigationTitle(L("الثيم والألوان"))
    }

    /// The palette with the theme's accent (accent colours of pack/occasion themes come from the safe list).
    private func swatch(_ p: Palette, accent: SafeColor?, dark: Bool, label: String) -> some View {
        ZStack {
            p.gradient(dark: dark, category: .amal)
            Circle().fill(accent?.color(dark: dark) ?? p.accent(dark: dark)).frame(width: 22).offset(x: 34, y: -22)
            Text(verbatim: label).font(.system(size: 15, weight: .heavy)).foregroundStyle(Palette.fg(dark: dark))
                .lineLimit(2).minimumScaleFactor(0.6).multilineTextAlignment(.center).padding(.horizontal, 8)
        }
        .frame(height: 86)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}


// MARK: - اختبار الإشعارات (diagnose on the device)

struct NotificationTestSection: View {
    @StateObject private var status = Box("")
    @StateObject private var pending = Box<[String]>([])
    @StateObject private var count = Box(-1)
    @StateObject private var denied = Box(false)
    @StateObject private var sent = Box("")

    var body: some View {
        Section {
            Button {
                sent.v = L("جاري الإرسال…")
                Notifications.sendTest { ok in
                    sent.v = ok ? L("✓ أُرسل — سيصلك إشعار بعد ٥ ثوانٍ (حتى لو كان التطبيق مفتوحًا).") : L("✗ لم يُرسل — الإشعارات غير مسموحة.")
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { load() }
                }
            } label: {
                Label(L("اختبار الإشعارات"), systemImage: "bell.badge.fill")
            }
            if !sent.v.isEmpty { Text(verbatim: sent.v).font(.footnote) }
            row(L("إذن الإشعارات"), status.v)
            row(L("المجدول الآن"), count.v < 0 ? "…" : L("{0} من {1}", count.v.ar, 64.ar))
            ForEach(pending.v, id: \.self) { Text(verbatim: $0).font(.caption).foregroundStyle(.secondary) }
            if let e = Notifications.lastError {
                Text(verbatim: L("آخر خطأ: ") + e).font(.caption).foregroundStyle(.red)
            }
            if denied.v {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("الإشعارات مقفلة لتطبيق تفاؤل. افتح الإعدادات ← الإشعارات ← تفاؤل وفعّل «السماح بالإشعارات»."))
                        .font(.footnote).foregroundStyle(.red)
                    Button(L("فتح إعدادات الآيفون")) {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }
                }
            }
            Button(L("تحديث الجدولة الآن")) {
                Notifications.reschedule()
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { load() }
            }
        } header: {
            Text(L("اختبار الإشعارات"))
        } footer: {
            VStack(alignment: .leading, spacing: 8) {
                Text(L("إذا وصلك إشعار الاختبار فالإشعارات تعمل، و«هل صليت؟» يأتي بعد كل صلاة في الوقت الذي اخترته (مثلًا بعد ٣٠ دقيقة من الأذان). لا يصل إذا سجّلت الصلاة قبل وقته، أو كان «التركيز / عدم الإزعاج» مفعّلًا."))
                Text(L("إذا كانت الإشعارات تتجمّع في «الملخص المجدول» وتتأخر: افتح الإعدادات ← الإشعارات ← الملخص المجدول، وأطفئ تفاؤل من القائمة. ويفضّل تفعيل «الإشعارات الحساسة للوقت» لتفاؤل."))
            }
        }
        .onAppear { load() }
    }

    private func row(_ k: String, _ v: String) -> some View {
        HStack { Text(k); Spacer(); Text(verbatim: v).foregroundStyle(.secondary) }
    }

    private func load() {
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { s in
            let t: String
            switch s.authorizationStatus {
            case .authorized: t = s.alertSetting == .enabled || s.lockScreenSetting == .enabled || s.notificationCenterSetting == .enabled ? L("✓ مسموح") : L("مسموح بدون تنبيهات ظاهرة")
            case .denied: t = L("✗ مرفوض")
            case .notDetermined: t = L("لم يُطلب بعد")
            case .provisional: t = L("مؤقت (بهدوء)")
            case .ephemeral: t = L("مؤقت")
            @unknown default: t = L("غير معروف")
            }
            DispatchQueue.main.async {
                status.v = t
                denied.v = s.authorizationStatus == .denied
            }
        }
        center.getPendingNotificationRequests { reqs in
            let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "EEEE d/M h:mm a"
            let next = reqs.compactMap { r -> (Date, String)? in
                if let t = r.trigger as? UNCalendarNotificationTrigger, let d = t.nextTriggerDate() { return (d, r.content.title) }
                if let t = r.trigger as? UNTimeIntervalNotificationTrigger, let d = t.nextTriggerDate() { return (d, r.content.title) }
                return nil
            }.sorted { $0.0 < $1.0 }.prefix(4).map { f.string(from: $0.0) + " — " + $0.1 }
            DispatchQueue.main.async {
                count.v = reqs.count
                pending.v = Array(next)
            }
        }
    }
}

// MARK: - اللغة (v3.5)

struct LanguagePickerView: View {
    @AppStorage("lang") private var lang = "ar"
    @AppStorage("showTr") private var showTr = true
    var body: some View {
        List {
            Section {
                Lang.pickerRows(AppLang(rawValue: lang) ?? .ar) { Lang.set($0) }
            }
            if lang != "ar" {
                Section {
                    Toggle(L("إظهار الترجمة"), isOn: $showTr)
                } footer: {
                    Text(verbatim: L("النص العربي يظهر دائمًا أولًا. تحته ترجمة تقريبية للمعنى للأذكار والأدعية والأحاديث والشعر، وللآيات ترجمة معاني منشورة من موقع QuranEnc.com باسم مترجمها. المرجع دائمًا هو النص العربي."))
                }
            }
        }
        .navigationTitle(L("اللغة"))
    }
}

// MARK: - المصادر والتراخيص

struct LicensesView: View {
    static let quranEnc = """
QuranEnc.com — Translations of the Meanings of the Noble Quran
Terms and Policies (quranenc.com/en/home/api/, read 22 Oct 2026):
Contents of the translations can be downloaded and re-published, with the following terms and conditions:
1. No modification, addition, or deletion of the content.
2. Clearly referring to the publisher and the source (QuranEnc.com).
3. Mentioning the version number when re-publishing the translation.
4. Keeping the transcript information inside the document.
5. Notifying the source (QuranEnc.com) of any note on the translation.
6. Updating the translation according to the latest version issued from the source (QuranEnc.com).
7. Inappropriate advertisements must not be included when displaying translations of the meanings of the Noble Quran.

Translations used in this app (verse texts copied verbatim from the QuranEnc API, with their footnotes):
- English Translation - Rowwad Translation Center — v1.0.20 — https://quranenc.com/en/browse/english_rwwad
- French Translation - Rachid Maach — v1.0.3 — https://quranenc.com/en/browse/french_rashid
- Spanish Translation - Isa Garcia — v1.0.2 — https://quranenc.com/en/browse/spanish_garcia
- Portuguese Translation - Helmi Nasr — v1.4.1 — https://quranenc.com/en/browse/portuguese_nasr
- Indonesian Translation - Ministry of Religious Affairs — v1.0.1 — https://quranenc.com/en/browse/indonesian_affairs
- Chinese Translation - Muhammad Makeen — v1.0.2 — https://quranenc.com/en/browse/chinese_makin
- Urdu Translation - Muhammad Junagarhi — v1.1.3 — https://quranenc.com/en/browse/urdu_junagarhi
- Hindi Translation - Azizul Haq Al-Omari — v1.1.5 — https://quranenc.com/en/browse/hindi_omari
- Bengali Translation - Rowwad Translation Center — v1.1.2 — https://quranenc.com/en/browse/bengali_rwwad
- Russian Translation - Rowwad Translation Center — v1.0.1 — https://quranenc.com/en/browse/russian_rwwad

Arabic Tafsirs bundled offline verbatim (all 6,236 ayahs each, unmodified):
- التفسير الميسّر (مجمع الملك فهد لطباعة المصحف الشريف) — arabic_moyassar — https://quranenc.com/ar/browse/arabic_moyassar
- المختصر في التفسير (مركز تفسير للدراسات القرآنية) — arabic_mokhtasar — https://quranenc.com/ar/browse/arabic_mokhtasar
"""
    static let tanzil = """
Tanzil Quran Text (Uthmani, Version 1.1)
Copyright (C) 2007-2026 Tanzil Project
License: Creative Commons Attribution 3.0

This copy of the Quran text is carefully produced, highly verified and continuously monitored by a group of specialists at Tanzil Project.

TERMS OF USE:

- Permission is granted to copy and distribute verbatim copies of this text, but CHANGING IT IS NOT ALLOWED.

- This Quran text can be used in any website or application, provided that its source (Tanzil Project) is clearly indicated, and a link is made to tanzil.net to enable users to keep track of changes.

- This copyright notice shall be included in all verbatim copies of the text, and shall be reproduced appropriately in all files derived from or containing substantial portion of this text.

Please check updates at: http://tanzil.net/updates/
"""
    var body: some View {
        List {
            // v3.7: what the app sends to its server, said plainly
            Section {
                Text(L(PrivacyText.full))
                Text(L(PrivacyText.short))
                Text(L(PrivacyText.account))          // v3.8
                Text(L(PrivacyText.more))             // v5.0.2 b51
                Text(L(PrivacyText.packs)).font(.footnote).foregroundStyle(.secondary)
                if let pu = PrivacyText.url {
                    Link(destination: pu) { Label(L(PrivacyText.label), systemImage: "hand.raised.fill") }
                }
            } header: { Text(L("الخصوصية")) }
            Section {
                Text(L("نص الآيات بالرسم العثماني من مشروع تنزيل (Tanzil Project)، منقول حرفيًا دون أي تغيير."))
                Link("tanzil.net", destination: URL(string: "https://tanzil.net")!)
                Text(verbatim: Self.tanzil)
                    .font(.system(size: 12, design: .monospaced))
                    .environment(\.layoutDirection, .leftToRight)
                    .multilineTextAlignment(.leading)
                    .textSelection(.enabled)
                Text(L("المصحف الكامل في التطبيق: ملف تنزيل نفسه (٦٢٣٦ آية) مضمَّن كما نُزِّل، ويتحقق التطبيق من بصمته (SHA-256) قبل عرضه."))
                    .font(.footnote)
            } header: { Text(L("القرآن الكريم")) }
            Section {
                Text(L("مع الآيات في اللغات غير العربية تظهر ترجمة معاني منشورة من موقع QuranEnc.com، منقولة حرفيًا باسم المترجم ورقم الإصدار، حسب شروط الموقع."))
                Text(L("في المصحف تُحمَّل ترجمة المعاني من QuranEnc.com عند الطلب لكل سورة، وتُحفظ على الجهاز، وتُحدَّث إلى آخر إصدار."))
                    .font(.footnote)
                Link("QuranEnc.com", destination: URL(string: "https://quranenc.com")!)
                Text(verbatim: Self.quranEnc)
                    .font(.system(size: 11, design: .monospaced))
                    .environment(\.layoutDirection, .leftToRight)
                    .multilineTextAlignment(.leading)
                    .textSelection(.enabled)
            } header: { Text(L("ترجمات معاني القرآن")) }
            Section {                                   // v5.0 b49
                Text(verbatim: (Bundle.main.url(forResource: "Recitation-Alafasy", withExtension: "txt", subdirectory: "Licenses")).flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? "")
                    .font(.system(size: 11, design: .monospaced))
                    .environment(\.layoutDirection, .leftToRight)
                    .multilineTextAlignment(.leading)
                    .textSelection(.enabled)
            } header: { Text(L("تلاوات القرآن الكريم — المصادر والشروط")) }
            Section {
                Text(L("ترجمة الأذكار والأدعية والأحاديث والشعر إلى اللغات الأخرى ترجمة تقريبية للمعنى من إعداد التطبيق، راجعناها مرتين، وتظهر دائمًا تحت النص العربي مع تنبيه أحمر. المرجع هو النص العربي."))
            } header: { Text(L("الترجمات التقريبية")) }
            Section {
                Text(L("مواقيت الصلاة محسوبة بمعادلات منقولة من مكتبة adhan-swift (رخصة MIT)."))
                Text(L("الخطوط العربية مجانية برخصة SIL Open Font License 1.1."))
                Text(verbatim: "Phosphor Icons (MIT) — phosphoricons.com")     // v4.9.6: «دعائي» praying-hands glyph
                Text(L("نصوص الرخص كاملة داخل ملف التطبيق في مجلد Licenses."))
                    .font(.footnote).foregroundStyle(.secondary)
            } header: { Text(L("مكتبات وخطوط")) }
            Section {
                Text(L("الأحاديث والأذكار والأدعية نصوص شرعية مراجعة مع مصادرها، وأبيات الشعر من الشعر العربي القديم، والمصدر في ⓘ عند كل نص."))
            } header: { Text(L("النصوص")) }
        }
        .navigationTitle(L("المصادر والتراخيص"))
    }
}

// b76 retrigger iOS build after queue cancellation
// b76 retrigger 2
// b76 retrigger 3
