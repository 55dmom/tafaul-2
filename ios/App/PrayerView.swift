
import SwiftUI
import CoreLocation

// MARK: - Compact card for the home screen

struct PrayerCard: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    var onOpen: () -> Void = {}
    /// v4.6: the city label + gear opens the «الموقع» sheet (current location / choose a city).
    @StateObject private var locSheet = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        TimelineView(.periodic(from: Date(timeIntervalSince1970: Date().timeIntervalSince1970.rounded(.up)), by: 1)) { tl in   // aligned to the second boundary: no lag
            let _ = ps.refreshToken
            let now = tl.date
            let next = ps.next(after: now)
            let t = ps.times(now)
            // v4.5: after the adhan → countdown to the iqama; after the iqama → next prayer + «مضى على …» since the previous one
            let phase = ps.phase(at: now)
            let iq = PrayerCardPhase.iqama(phase)
            let since = PrayerCardPhase.since(phase)
            VStack(spacing: 12) {
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 3) {
                        if let iq {
                            Text(L("إقامة {0} بعد", iq.prayer.title))
                                .font(.system(size: 13, weight: .semibold)).opacity(0.8)
                            Text(countdown(iq.time.timeIntervalSince(now)))
                                .font(.system(size: 30, weight: .heavy, design: .rounded))
                                .monospacedDigit()
                                .foregroundStyle(accent)
                                .contentTransition(.numericText())
                        } else {
                            Text(next.map { L("الصلاة القادمة · {0}", $0.prayer.title) } ?? L("مواقيت الصلاة"))
                                .font(.system(size: 13, weight: .semibold)).opacity(0.8)
                            if let n = next {
                                Text(countdown(n.time.timeIntervalSince(now)))
                                    .font(.system(size: 30, weight: .heavy, design: .rounded))
                                    .monospacedDigit()
                                    .contentTransition(.numericText())
                            }
                            if let s = since {
                                Text(verbatim: L("مضى على {0}", s.prayer.title) + " " + PrayerCounter.hoursMinutesSeconds(now.timeIntervalSince(s.time), locale: Lang.locale))   // v4.6: h:mm:ss, live
                                    .font(.system(size: 12, weight: .semibold)).monospacedDigit().opacity(0.7)
                            }
                        }
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 3) {
                        Button { locSheet.v = true } label: {          // v4.6: tap the city (gear) → the «الموقع» sheet
                            HStack(spacing: 4) {
                                Image(systemName: ps.location.automatic ? "location.fill" : "mappin")
                                Text(CityServer.label(ps.location.name)).lineLimit(1)
                                Image(systemName: "gearshape")
                            }
                            .font(.system(size: 12, weight: .semibold)).opacity(0.8)
                            .padding(.vertical, 4).padding(.horizontal, 2)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(Text(L("إعدادات المواقيت")))
                        if let iq {
                            Text(L("الإقامة")).font(.system(size: 11, weight: .semibold)).opacity(0.75)
                            Text(PrayerSchedule.timeStringAmPm(iq.time, tz: ps.location.timeZone))
                                .font(.system(size: 17, weight: .bold))
                        } else if let n = next {
                            Text(PrayerSchedule.timeStringAmPm(n.time, tz: ps.location.timeZone))
                                .font(.system(size: 17, weight: .bold))
                        }
                    }
                }
                if let t {
                    HStack(spacing: 0) {
                        ForEach(Prayer.five) { p in
                            let isNext = iq != nil ? (iq?.prayer == p && Calendar.current.isDate(iq!.adhan, inSameDayAs: now))
                                                   : (next?.prayer == p && Calendar.current.isDate(next!.time, inSameDayAs: now))
                            VStack(spacing: 4) {
                                Image(systemName: ps.prayed(p, on: now) ? "checkmark.circle.fill" : p.symbol)
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(ps.prayed(p, on: now) ? accent : fg.opacity(0.85))
                                Text(p.title).font(.system(size: 12, weight: .bold))
                                Text(ps.timeString(t.time(p))).font(.system(size: 13, weight: .semibold)).monospacedDigit()
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                            .background(isNext ? accent.opacity(0.22) : Color.clear, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                    }
                }
            }
            .foregroundStyle(fg)
            .padding(16)
            .glassCard(26, interactive: true)
            .contentShape(Rectangle())
            .onTapGesture { onOpen() }
        }
        .sheet(isPresented: $locSheet.v) { LocationSheet().environmentObject(ps).environmentObject(theme) }
    }

    private func countdown(_ s: TimeInterval) -> String {
        let total = max(0, Int(s))
        let h = total / 3600, m = (total % 3600) / 60, sec = total % 60
        let f = NumberFormatter(); f.locale = Lang.locale; f.minimumIntegerDigits = 2
        func n(_ x: Int) -> String { f.string(from: NSNumber(value: x)) ?? "\(x)" }
        return h > 0 ? "\(n(h)):\(n(m)):\(n(sec))" : "\(n(m)):\(n(sec))"
    }
}

/// v4.5: unpacks the counter phase for the home card.
enum PrayerCardPhase {
    static func iqama(_ p: PrayerPhase?) -> (prayer: Prayer, adhan: Date, time: Date)? {
        if case .iqama(let pr, let a, let i)? = p { return (pr, a, i) }
        return nil
    }
    static func since(_ p: PrayerPhase?) -> (prayer: Prayer, time: Date)? {
        if case .next(_, _, let pr?, let t?)? = p { return (pr, t) }
        return nil
    }
}

// MARK: - Prayer tab

final class DayCursor: ObservableObject {
    @Published var offset = 0   // 0 = today, -1 = yesterday …
    var date: Date { Calendar.current.date(byAdding: .day, value: offset, to: Date()) ?? Date() }
}

struct PrayerView: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var cursor = DayCursor()

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
                ThemedBackground(category: .hikma)
                ScrollView {
                    VStack(spacing: 16) {
                        ScreenTitle(title: L("الصلاة"), subtitle: Hijri.weekday() + " · " + Hijri.string(), icon: "prayer", fallback: "building.columns.fill")
                        PrayerCard()
                        checklist(fg: fg, accent: accent)
                        sunnah(fg: fg, accent: accent)
                        streaks(fg: fg, accent: accent)
                        GlassGroup {
                            VStack(spacing: 10) {
                                link(L("تقرير الصلاة الشهري"), "chart.bar.fill") { MonthlyReportView() }
                                link(L("مؤشر الالتزام وتقدّمي"), "gauge.with.dots.needle.67percent") { ProgressScreen() }
                                link(L("الصيام التطوعي"), "calendar") { FastingView() }
                                link(L("اتجاه القبلة"), "location.north.line.fill") { QiblaView() }
                                link(L("إعدادات المواقيت"), "gearshape.fill") { PrayerSettingsView() }
                            }
                        }
                    }
                    .foregroundStyle(fg)
                    .padding(18)
                    .padding(.bottom, 20)
                }
            }
        .navigationTitle(L("مواقيت الصلاة"))
        .navigationBarTitleDisplayMode(.inline)
    }

    private func link<D: View>(_ title: String, _ icon: String, @ViewBuilder _ dest: @escaping () -> D) -> some View {
        NavigationLink { dest() } label: {
            HStack(spacing: 12) {
                ThemedGlyph(symbol: icon, size: 17).frame(width: 30)
                Text(title).font(.system(size: 17, weight: .semibold))
                Spacer()
                Image(systemName: "chevron.forward").opacity(0.5)
            }
            .padding(.horizontal, 16).frame(height: 54)
            .glassCard(20, interactive: true)
        }
        .buttonStyle(.plain)
    }

    private func checklist(fg: Color, accent: Color) -> some View {
        let day = cursor.date
        let now = Date()
        let t = ps.times(day)
        return VStack(spacing: 10) {
            HStack {
                Button { if cursor.offset > -6 { withAnimation { cursor.offset -= 1 } } } label: { Image(systemName: "chevron.backward") }
                    .disabled(cursor.offset <= -6)
                Spacer()
                Text(cursor.offset == 0 ? L("صلوات اليوم") : (cursor.offset == -1 ? L("صلوات أمس") : Hijri.weekday(day) + " " + Hijri.string(day, year: false)))
                    .font(.headline)
                Spacer()
                Button { if cursor.offset < 0 { withAnimation { cursor.offset += 1 } } } label: { Image(systemName: "chevron.forward") }
                    .disabled(cursor.offset >= 0)
            }
            .font(.headline)
            ForEach(Prayer.five) { p in
                let yes = ps.prayed(p, on: day)
                let no = ps.missed(p, on: day)
                let started = t.map { $0.time(p) <= now } ?? true
                HStack(spacing: 12) {
                    Image(systemName: p.symbol).frame(width: 26)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(p.title).font(.system(size: 17, weight: .bold))
                        if let t { Text(ps.timeString(t.time(p))).font(.caption).opacity(0.7).monospacedDigit() }
                    }
                    Spacer()
                    Button {
                        withAnimation(.spring(duration: 0.3)) { ps.set(p, on: day, prayed: no ? nil : false) }
                    } label: {
                        Text(L("لا")).font(.system(size: 15, weight: .bold)).frame(width: 52, height: 36)
                            .foregroundStyle(no ? Color.white : fg)
                            .background(no ? Color.red.opacity(0.75) : Color.clear, in: Capsule())
                            .glassCapsule()
                    }
                    .buttonStyle(.plain)
                    Button {
                        let wasYes = yes
                        withAnimation(.spring(duration: 0.3)) { ps.set(p, on: day, prayed: wasYes ? nil : true) }
                        if !wasYes { Celebration.shared.fire(title: L("تقبّل الله صلاة {0}", p.title), subtitle: streakLine()) }
                    } label: {
                        Label(L("صليت"), systemImage: yes ? "checkmark.circle.fill" : "circle")
                            .font(.system(size: 15, weight: .bold)).padding(.horizontal, 12).frame(height: 36)
                            .foregroundStyle(yes ? Color.black : fg)
                            .background(yes ? accent : Color.clear, in: Capsule())
                            .glassCapsule()
                    }
                    .buttonStyle(.plain)
                }
                .opacity(started || yes ? 1 : 0.55)
                .padding(.vertical, 2)
            }
        }
        .padding(16)
        .glassCard(26)
    }

    private func streakLine() -> String {
        let s = ps.fullStreak()
        return s > 0 ? L("سلسلة الأيام الكاملة: {0} يوم 🔥", s.ar) : L("كمّل صلوات اليوم وابدأ سلسلتك 🔥")
    }

    private func sunnah(fg: Color, accent: Color) -> some View {
        let day = cursor.date
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(L("السنن والنوافل")).font(.headline)
                Spacer()
                Text(verbatim: "\(ps.sunnahCount(on: day).ar) / \(Sunnah.allCases.count.ar)").font(.subheadline.weight(.bold)).opacity(0.8)
            }
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)], spacing: 8) {
                ForEach(Sunnah.allCases) { s in
                    let on = ps.sunnahDone(s, on: day)
                    Button {
                        withAnimation(.spring(duration: 0.25)) { ps.toggleSunnah(s, on: day) }
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: on ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(on ? accent : fg.opacity(0.6))
                            VStack(alignment: .leading, spacing: 0) {
                                Text(s.title).font(.system(size: 14, weight: .bold))
                                if let r = s.rakat { Text(r).font(.system(size: 11)).opacity(0.7) }
                            }
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, 12).frame(height: 50)
                        .glassCard(16, tint: on ? accent.opacity(0.18) : nil, interactive: true)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(16)
        .glassCard(26)
    }

    private func streaks(fg: Color, accent: Color) -> some View {
        let cal = Calendar.current
        let today = Date()
        let week = ps.countedDays(from: cal.date(byAdding: .day, value: -6, to: today)!, to: today)
        let monthStart = cal.date(from: cal.dateComponents([.year, .month], from: today))!
        let month = ps.countedDays(from: monthStart, to: today)
        let w = ps.fardStats(week), m = ps.fardStats(month)
        func pct(_ s: (prayed: Int, due: Int)) -> String { s.due == 0 ? "—" : "\(Int((Double(s.prayed) / Double(s.due) * 100).rounded()).ar)\(Lang.pct)" }
        return VStack(spacing: 12) {
            HStack(spacing: 10) {
                bigStat("🔥 \(ps.fullStreak().ar)", L("أيام كاملة متتالية"))
                bigStat(ps.bestFullStreak().ar, L("أفضل سلسلة"))
            }
            HStack(spacing: 10) {
                bigStat(pct(w), L("هذا الأسبوع"))
                bigStat(pct(m), L("هذا الشهر"))
            }
            VStack(alignment: .leading, spacing: 8) {
                Text(L("سلسلة كل صلاة")).font(.headline)
                HStack(spacing: 0) {
                    ForEach(Prayer.five) { p in
                        VStack(spacing: 4) {
                            Text(ps.streak(for: p).ar).font(.system(size: 20, weight: .heavy, design: .rounded))
                            Text(p.title).font(.system(size: 12, weight: .semibold)).opacity(0.75)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
            }
            .padding(14)
            .glassCard(22)
        }
    }

    private func bigStat(_ v: String, _ t: String) -> some View {
        VStack(spacing: 4) {
            Text(v).font(.system(size: 24, weight: .heavy, design: .rounded))
            Text(t).font(.caption.weight(.semibold)).opacity(0.75)
        }
        .frame(maxWidth: .infinity).frame(height: 78)
        .glassCard(20)
    }
}

// MARK: - Settings

final class CitySearch: ObservableObject {
    @Published var q = ""
    private var tok: NSObjectProtocol?
    init() {   // v5.3: redraw when the server city list arrives
        tok = NotificationCenter.default.addObserver(forName: CityServer.changed, object: nil, queue: .main) { [weak self] _ in self?.objectWillChange.send() }
    }
}

struct PrayerSettingsView: View {
    @EnvironmentObject var ps: PrayerStore
    @ObservedObject private var loc = LocationService.shared
    @StateObject private var search = CitySearch()

    var body: some View {
        Form {
            Section {
                Button {
                    ps.useCurrentLocation()
                } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                                Label(L("تحديد موقعي تلقائياً"), systemImage: "location.fill")
                                Text(L("من موقع الجوال، ويُظهر أقرب مدينة")).font(.caption).foregroundStyle(.secondary)
                            }
                        Spacer()
                        if loc.busy { ProgressView() }
                    }
                }
                if loc.status == .denied || loc.status == .restricted {
                    Text(L("الموقع مقفل للتطبيق، فالمواقيت محسوبة لـ«{0}». فعّله من الإعدادات أو اختر مدينتك من القائمة.", CityServer.label(ps.location.name))).font(.footnote).foregroundStyle(.secondary)
                    Button(L("فتح إعدادات الجوال")) {
                        if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                    }
                }
                HStack {
                    Text(L("المدينة الحالية"))
                    Spacer()
                    Text(CityServer.label(ps.location.name)).foregroundStyle(.secondary)
                }
            } header: { Text(L("الموقع")) } footer: { Text(L("يُطلب الموقع مرة واحدة لحساب المواقيت بدون إنترنت.")) }

            Section(L("طريقة الحساب")) {
                Picker(L("الطريقة"), selection: Binding(get: { ps.method }, set: { ps.setMethodManual($0) })) {
                    ForEach(CalcMethod.allCases) { m in Text(m.title).tag(m) }
                }
                Picker(L("العصر"), selection: $ps.madhab) {
                    ForEach(Madhab.allCases) { m in Text(m.title).tag(m) }
                }
            }

            Section {
                ForEach(calcDetails, id: \.0) { k, v in
                    HStack(alignment: .top) {
                        Text(k)
                        Spacer()
                        Text(v).foregroundStyle(.secondary).multilineTextAlignment(.trailing)
                    }
                    .font(.subheadline)
                }
            } header: { Text(L("تفاصيل الحساب")) } footer: {
                Text(L("المواقيت محسوبة على الجوال بالمعادلات الفلكية (منقولة من مكتبة adhan المفتوحة) ومقرّبة لأقرب دقيقة. قارنّاها بـ api.aladhan.com (طريقة أم القرى) للرياض ومكة وجدة والدمام في أربعة تواريخ: الفرق صفر في الفجر والشروق والظهر والمغرب والعشاء، ودقيقة إلى دقيقتين أحيانًا في العصر. قد تختلف المواقيت دقيقة أو دقيقتين عن التقويم الرسمي أو أذان مسجدك، فالمرجع هو الجهة الرسمية في بلدك."))
            }

            Section {
                NavigationLink { AdhanView() } label: { Label(L("الأذان"), systemImage: "speaker.wave.3.fill") }
            }

            Section {
                Toggle(L("اسألني «هل صليت؟» بعد كل صلاة"), isOn: $ps.checkReminders)
                if ps.checkReminders {
                    Picker(L("وقت السؤال"), selection: $ps.checkDelay) {
                        ForEach(Notifications.delayOptions, id: \.0) { Text(verbatim: $0.1).tag($0.0) }
                    }
                }
                Toggle(L("تذكير صيام التطوع (مساء اليوم السابق)"), isOn: $ps.fastReminders)
            } header: { Text(L("الإشعارات")) } footer: {
                Text(verbatim: Notifications.delayExplain(ps.checkDelay))
            }

            Section(L("اختر مدينة")) {
                TextField(L("بحث"), text: $search.q)
                ForEach(CityServer.search(search.q)) { c in
                    Button {
                        ps.selectCity(c)
                    } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(c.name).foregroundStyle(.primary)
                                Text(c.country).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            if !ps.location.automatic && (ps.location.name == c.ar || ps.location.name == c.name) { Image(systemName: "checkmark") }
                        }
                    }
                }
            }
        }
        .navigationTitle(L("إعدادات المواقيت"))
    }

    private func deg(_ v: Double) -> String {
        (v == v.rounded() ? String(Int(v)) : String(format: "%.1f", v)) + "°"
    }

    /// Everything the calculation uses, shown plainly.
    private var calcDetails: [(String, String)] {
        let p = ps.method.params
        var out: [(String, String)] = [(L("الطريقة"), ps.method.title)]
        out.append((L("زاوية الفجر"), deg(p.fajrAngle)))
        if p.ishaInterval > 0 {
            var s = L("{0} دقيقة بعد المغرب", Int(p.ishaInterval).ar)
            if ps.method == .ummAlQura { s += L(" (١٢٠ في رمضان)") }
            out.append((L("العشاء"), s))
        } else {
            out.append((L("زاوية العشاء"), deg(p.ishaAngle)))
        }
        let adj = Prayer.allCases.compactMap { pr -> String? in
            guard let m = p.adj[pr], m != 0 else { return nil }
            return "\(pr.title) \(m > 0 ? "+" : "−")\(Int(abs(m)).ar)"
        }
        if !adj.isEmpty { out.append((L("تعديلات الطريقة (دقائق)"), adj.joined(separator: L("، ")))) }
        out.append((L("العصر"), ps.madhab.title))
        let lat = ps.location.latitude
        if abs(lat) > 48 { out.append((L("خطوط العرض العالية"), L("سُبع الليل كحد أقصى للفجر والعشاء"))) }
        out.append((L("الإحداثيات"), String(format: L("%.4f، %.4f"), lat, ps.location.longitude)))
        out.append((L("المنطقة الزمنية"), ps.location.timeZone.identifier))
        out.append((L("التقويم الهجري"), L("أم القرى")))
        return out
    }
}

// MARK: - Qibla

struct QiblaClassicView: View {   // v4.9.9: the old look, kept behind qibla_style_enabled = false
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var theme: ThemeStore
    @ObservedObject private var loc = LocationService.shared
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        let bearing = Qibla.bearing(from: ps.location.coordinates)
        let heading = loc.heading ?? 0
        let rel = bearing - heading
        let aligned = loc.heading != nil && abs(((rel + 540).truncatingRemainder(dividingBy: 360)) - 180) < 4
        ZStack {
            ThemedBackground(category: .hikma)
            VStack(spacing: 26) {
                Text(aligned ? L("أنت باتجاه القبلة ✓") : L("وجّه أعلى الجوال نحو السهم"))
                    .font(.title3.weight(.bold))
                ZStack {
                    Circle().fill(.clear).frame(width: 290, height: 290).glassCard(145)
                    // compass dial (rotates with the phone)
                    ZStack {
                        ForEach(0..<72) { i in
                            Rectangle().fill(fg.opacity(i % 18 == 0 ? 0.9 : 0.35))
                                .frame(width: i % 18 == 0 ? 3 : 1.5, height: i % 18 == 0 ? 16 : 8)
                                .offset(y: -128)
                                .rotationEffect(.degrees(Double(i) * 5))
                        }
                        Text(verbatim: L("ش")).font(.headline).offset(y: -104)
                    }
                    .rotationEffect(.degrees(-heading))
                    // qibla arrow
                    VStack(spacing: 0) {
                        ThemedGlyph(symbol: "location.north.fill", size: 54).foregroundStyle(aligned ? Color.green : accent)
                        Spacer()
                    }
                    .frame(height: 220)
                    .rotationEffect(.degrees(rel))
                    Text("🕋").font(.system(size: 44))
                }
                .animation(.easeOut(duration: 0.25), value: heading)
                .environment(\.layoutDirection, .leftToRight)   // v5.0.1 b50: the dial must not be mirrored by the RTL layout
                .sensoryFeedback16(.success, trigger: aligned)
                VStack(spacing: 6) {
                    Text(verbatim: L("اتجاه القبلة: {0}° من الشمال", Int(bearing.rounded()).ar))
                    Text(verbatim: L("المسافة إلى مكة: {0} كم", Int(Qibla.distanceKm(from: ps.location.coordinates).rounded()).ar)).opacity(0.75)
                    Text(verbatim: L("الموقع: {0}", CityServer.label(ps.location.name))).font(.caption).opacity(0.6)
                    if loc.heading == nil { Text(L("البوصلة غير متاحة — ضع الجوال مسطحًا وحرّكه على شكل ٨")).font(.caption).opacity(0.7) }
                }
                .multilineTextAlignment(.center)
            }
            .foregroundStyle(fg)
            .padding(24)
        }
        .navigationTitle(L("القبلة"))
        .onAppear { loc.startHeading() }
        .onDisappear { loc.stopHeading() }
    }
}
