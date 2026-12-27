
import SwiftUI
import CoreLocation
import UserNotifications
import UIKit
import BackgroundTasks

// MARK: - Sunnah prayers (labels only)

enum Sunnah: Int, CaseIterable, Identifiable {
    case fajrBefore, dhuhrBefore, dhuhrAfter, maghribAfter, ishaAfter, witr, duha
    var id: Int { rawValue }
    var title: String {
        switch self {
        case .fajrBefore: return L("قبل الفجر")
        case .dhuhrBefore: return L("قبل الظهر")
        case .dhuhrAfter: return L("بعد الظهر")
        case .maghribAfter: return L("بعد المغرب")
        case .ishaAfter: return L("بعد العشاء")
        case .witr: return L("الوتر")
        case .duha: return L("الضحى")
        }
    }
    var rakat: String? {
        switch self {
        case .fajrBefore: return L("ركعتان")
        case .dhuhrBefore: return L("٤ ركعات")
        case .dhuhrAfter, .maghribAfter, .ishaAfter: return L("ركعتان")
        case .witr, .duha: return nil
        }
    }
    var symbol: String {
        switch self {
        case .fajrBefore: return "sun.haze"
        case .dhuhrBefore, .dhuhrAfter: return "sun.max"
        case .maghribAfter: return "sunset"
        case .ishaAfter: return "moon.stars"
        case .witr: return "moon"
        case .duha: return "sun.horizon"
        }
    }
    var bit: Int { 1 << (16 + rawValue) }
}

enum DayKey {
    static let fmt: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()
    static func of(_ d: Date) -> String { fmt.string(from: d) }
    static func date(_ k: String) -> Date? { fmt.date(from: k) }
    static var cal: Calendar { Calendar(identifier: .gregorian) }
}

// MARK: - Location

final class LocationService: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = LocationService()
    let manager = CLLocationManager()
    @Published var status: CLAuthorizationStatus
    @Published var heading: Double?          // true heading, degrees
    @Published var headingAccuracy: Double = -1
    @Published var busy = false
    var onLocation: ((CLLocation) -> Void)?
    /// v5.0.1 b50: a fresh position for the Qibla (asked by the Qibla screen; the prayer location only follows it when it is still
    /// the untouched default or already «automatic»). nil = no fix this session.
    @Published var fix: CLLocation?
    @Published var fixing = false
    var onFix: ((CLLocation) -> Void)?
    private var wantFix = false
    func requestFix() {
        switch manager.authorizationStatus {
        case .notDetermined: wantFix = true; fixing = true; manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse: wantFix = true; fixing = true; manager.requestLocation()
        default: wantFix = false; fixing = false
        }
    }

    override init() {
        status = manager.authorizationStatus
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func requestOnce() {
        busy = true
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedAlways, .authorizedWhenInUse: manager.requestLocation()
        default: busy = false
        }
    }

    func startHeading() {
        if manager.authorizationStatus == .notDetermined { manager.requestWhenInUseAuthorization() }
        manager.headingFilter = 1
        manager.startUpdatingHeading()
    }
    func stopHeading() { manager.stopUpdatingHeading() }

    func locationManagerDidChangeAuthorization(_ m: CLLocationManager) {
        status = m.authorizationStatus
        if busy || wantFix, status == .authorizedWhenInUse || status == .authorizedAlways { m.requestLocation() }
        else if status == .denied || status == .restricted { busy = false; wantFix = false; fixing = false }
    }
    func locationManager(_ m: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let forPrayer = busy
        busy = false; wantFix = false; fixing = false
        guard let l = locations.last else { return }
        fix = l
        if forPrayer { onLocation?(l) } else { onFix?(l) }
    }
    func locationManager(_ m: CLLocationManager, didFailWithError error: Error) { busy = false; wantFix = false; fixing = false }
    func locationManager(_ m: CLLocationManager, didUpdateHeading h: CLHeading) {
        heading = h.trueHeading >= 0 ? h.trueHeading : h.magneticHeading
        headingAccuracy = h.headingAccuracy
    }
    func locationManagerShouldDisplayHeadingCalibration(_ manager: CLLocationManager) -> Bool { true }
}

// MARK: - Prayer store: settings, today's times, completion tracker, sunnah, fasting

final class PrayerStore: ObservableObject {
    static let shared = PrayerStore()
    private let d = UserDefaults.standard

    @Published var method: CalcMethod { didSet { saveSettings() } }
    @Published var madhab: Madhab { didSet { saveSettings() } }
    @Published var location: SavedLocation { didSet { autoMethodForLocation(location); saveSettings() } }
    @Published private(set) var todayTimes: PrayerTimes?
    @Published private(set) var nextPrayer: (prayer: Prayer, time: Date)?
    @Published private(set) var refreshToken: Int = 0
    private var isAutoUpdatingMethod = false
    @Published var checkReminders: Bool { didSet { d.set(checkReminders, forKey: "pr.checks"); Notifications.reschedule() } }
    /// Minutes after the adhan for «هل صليت؟» (0 = when the prayer's time ends).
    @Published var checkDelay: Int { didSet { d.set(checkDelay, forKey: "pr.checkDelay"); Notifications.reschedule() } }
    @Published var fastReminders: Bool { didSet { d.set(fastReminders, forKey: "fast.rem"); Notifications.reschedule() } }

    /// day key → bitmask (bits 0–4 prayed, 5–9 answered "no", 16–22 sunnah)
    @Published private(set) var records: [String: Int]
    @Published private(set) var fasting: Set<String>
    let trackStart: Date

    init() {
        method = SharedSettings.method
        madhab = SharedSettings.madhab
        location = SharedSettings.savedLocation ?? .riyadh
        checkReminders = d.object(forKey: "pr.checks") == nil ? true : d.bool(forKey: "pr.checks")
        fastReminders = d.bool(forKey: "fast.rem")
        checkDelay = d.object(forKey: "pr.checkDelay") == nil ? 30 : d.integer(forKey: "pr.checkDelay")
        records = (d.dictionary(forKey: "pr.records") as? [String: Int]) ?? [:]
        fasting = Set(d.stringArray(forKey: "fast.days") ?? [])
        if let t = d.object(forKey: "trackStart") as? Date { trackStart = t } else {
            let t = Calendar.current.startOfDay(for: Date())
            d.set(t, forKey: "trackStart")
            trackStart = t
        }
        LocationService.shared.onLocation = { [weak self] l in self?.gotLocation(l) }
        LocationService.shared.onFix = { [weak self] l in self?.gotFix(l) }
    }

    /// v5.0.1 b50: still the built-in Riyadh fallback (never chosen by the user, never located)?
    var isDefaultLocation: Bool {
        let r = SavedLocation.riyadh
        return !location.automatic && location.name == r.name && abs(location.latitude - r.latitude) < 0.0001
            && abs(location.longitude - r.longitude) < 0.0001 && !d.bool(forKey: "loc.userPicked")
    }
    /// A Qibla fix: the prayer location follows it only when it is the untouched default, or «automatic» and > 20 km away.
    private func gotFix(_ l: CLLocation) {
        let here = CLLocation(latitude: location.latitude, longitude: location.longitude)
        if isDefaultLocation || (location.automatic && l.distance(from: here) > 20_000) { gotLocation(l) }
    }

    /// v3.8: after a settings restore from the account (method/madhab only; the location stays local).
    func reloadMethod() {
        let m = SharedSettings.method
        if m != method { method = m }
        let h = SharedSettings.madhab
        if h != madhab { madhab = h }
    }
    /// Select a city and immediately recompute & publish prayer times, next prayer, widgets, and notifications.
    func selectCity(_ city: City) {
        d.set(true, forKey: "loc.userPicked")
        location = city.location
    }

    func setMethodManual(_ m: CalcMethod) {
        d.set(true, forKey: "pr.method.manual")
        method = m
    }

    private func autoMethodForLocation(_ loc: SavedLocation) {
        if d.bool(forKey: "pr.method.manual") || isAutoUpdatingMethod { return }
        // v5.3.0 b72: a suitable method per country/zone (manual choice always wins, above).
        let tz = loc.timeZoneID ?? ""
        let suggested: CalcMethod?
        switch tz {
        case "Asia/Baghdad": suggested = .iraq
        case "Asia/Riyadh": suggested = .ummAlQura
        case "Africa/Cairo": suggested = .egyptian
        case "Asia/Karachi": suggested = .karachi
        case "Asia/Dubai": suggested = .dubai
        case "Asia/Kuwait": suggested = .kuwait
        case "Asia/Qatar": suggested = .qatar
        case "Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura": suggested = .singapore
        case "Europe/Istanbul", "Asia/Istanbul": suggested = .turkey
        default:
            suggested = tz.hasPrefix("America/") ? .northAmerica : .muslimWorldLeague
        }
        if let s = suggested, method != s {
            isAutoUpdatingMethod = true
            method = s
            isAutoUpdatingMethod = false
        }
    }

    func refreshTimesNow(_ now: Date = Date()) {
        todayTimes = PrayerSchedule.times(for: now, location: location, method: method, madhab: madhab)
        nextPrayer = PrayerSchedule.next(after: now, location: location, method: method, madhab: madhab)
        refreshToken &+= 1
        objectWillChange.send()
    }

    private func saveSettings() {
        refreshTimesNow()
        SharedSettings.store(location: location, method: method, madhab: madhab)
        WidgetReload.all()
        Notifications.reschedule()
    }

    // MARK: location
    func useCurrentLocation() { LocationService.shared.requestOnce() }

    private func gotLocation(_ l: CLLocation) {
        let c = l.coordinate
        // v5.3 (b42): offline name = the nearest known city within 50 km (with its time zone), else the coordinates;
        // the system geocoder only names the place when no known city is near.
        let near = CityServer.nearest(lat: c.latitude, lon: c.longitude)
        var loc = SavedLocation(name: near?.name ?? CityServer.coordName(lat: c.latitude, lon: c.longitude), latitude: c.latitude, longitude: c.longitude,
                                timeZoneID: near?.tz ?? TimeZone.current.identifier, automatic: true)
        DispatchQueue.main.async { self.location = loc }
        if near != nil { return }
        CLGeocoder().reverseGeocodeLocation(l, preferredLocale: Lang.locale) { [weak self] marks, _ in
            guard let self, let m = marks?.first else { return }
            if let name = m.locality ?? m.subAdministrativeArea ?? m.administrativeArea { loc.name = name }
            if let tz = m.timeZone { loc.timeZoneID = tz.identifier }
            DispatchQueue.main.async { self.location = loc }
        }
    }

    // MARK: times
    func times(_ day: Date = Date()) -> PrayerTimes? {
        PrayerSchedule.times(for: day, location: location, method: method, madhab: madhab)
    }
    func next(after date: Date = Date()) -> (prayer: Prayer, time: Date)? {
        PrayerSchedule.next(after: date, location: location, method: method, madhab: madhab)
    }
    /// v4.5: iqama countdown / next prayer + time since the previous one.
    func phase(at date: Date = Date()) -> PrayerPhase? {
        PrayerSchedule.phase(at: date, location: location, method: method, madhab: madhab)
    }
    /// The obligatory prayer whose time we are in right now (nil before Fajr).
    func current(at date: Date = Date()) -> Prayer? {
        guard let t = times(date) else { return nil }
        var cur: Prayer?
        for p in Prayer.five where t.time(p) <= date { cur = p }
        if cur == .fajr, t.sunrise <= date { return nil }
        return cur
    }
    func timeString(_ d: Date) -> String { PrayerSchedule.timeString(d, tz: location.timeZone) }

    // MARK: tracker
    private func idx(_ p: Prayer) -> Int { Prayer.five.firstIndex(of: p) ?? 0 }
    func mask(_ day: Date) -> Int { records[DayKey.of(day)] ?? 0 }
    func prayed(_ p: Prayer, on day: Date = Date()) -> Bool { mask(day) & (1 << idx(p)) != 0 }
    func missed(_ p: Prayer, on day: Date = Date()) -> Bool { mask(day) & (1 << (5 + idx(p))) != 0 }
    func prayedCount(on day: Date) -> Int { Prayer.five.filter { prayed($0, on: day) }.count }
    func complete(_ day: Date) -> Bool { prayedCount(on: day) == 5 }

    func set(_ p: Prayer, on day: Date, prayed yes: Bool?) {
        let k = DayKey.of(day)
        var m = records[k] ?? 0
        let i = idx(p)
        m &= ~(1 << i); m &= ~(1 << (5 + i))
        if let yes { m |= yes ? (1 << i) : (1 << (5 + i)) }
        records[k] = m
        d.set(records, forKey: "pr.records")
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ["pray.\(k).\(p.rawValue)"])
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: ["pray.\(k).\(p.rawValue)"])
    }

    func sunnahDone(_ s: Sunnah, on day: Date = Date()) -> Bool { mask(day) & s.bit != 0 }
    func toggleSunnah(_ s: Sunnah, on day: Date = Date()) {
        let k = DayKey.of(day)
        records[k] = (records[k] ?? 0) ^ s.bit
        d.set(records, forKey: "pr.records")
    }
    func sunnahCount(on day: Date) -> Int { Sunnah.allCases.filter { sunnahDone($0, on: day) }.count }

    /// Consecutive days with all five prayers (today counts once complete, never breaks the run).
    func fullStreak() -> Int { streak { self.complete($0) } }
    func streak(for p: Prayer) -> Int { streak { self.prayed(p, on: $0) } }
    private func streak(_ ok: (Date) -> Bool) -> Int {
        let cal = Calendar.current
        var day = cal.startOfDay(for: Date())
        var n = 0
        if ok(day) { n = 1 }
        day = cal.date(byAdding: .day, value: -1, to: day)!
        let pf = ProfileStore.shared
        var guardN = 0
        // marked (معذورة) days neither count nor break the run
        while guardN < 4000 {
            if ok(day) { n += 1 } else if !pf.excused(day) { break }
            day = cal.date(byAdding: .day, value: -1, to: day)!
            guardN += 1
        }
        return n
    }
    func bestFullStreak() -> Int {
        let days = records.keys.compactMap(DayKey.date).sorted()
        guard let first = days.first else { return 0 }
        let cal = Calendar.current
        var best = 0, run = 0
        var day = first
        let end = cal.startOfDay(for: Date())
        while day <= end {
            if complete(day) { run += 1; best = max(best, run) } else if !ProfileStore.shared.excused(day) { run = 0 }
            day = cal.date(byAdding: .day, value: 1, to: day)!
        }
        return best
    }

    /// Days of a range that count (from the first day the app was used, up to today).
    func countedDays(from: Date, to: Date) -> [Date] {
        let cal = Calendar.current
        var day = max(cal.startOfDay(for: from), trackStart)
        let end = min(cal.startOfDay(for: to), cal.startOfDay(for: Date()))
        var out: [Date] = []
        let pf = ProfileStore.shared
        while day <= end {
            if !pf.excused(day) { out.append(day) }          // v3.3: days marked الحيض/النفاس are not counted
            day = cal.date(byAdding: .day, value: 1, to: day)!
        }
        return out
    }

    /// Fard prayers that were due (time already passed) in the range, and how many were prayed.
    func fardStats(_ days: [Date], only p: Prayer? = nil) -> (prayed: Int, due: Int) {
        let now = Date()
        var prayedN = 0, due = 0
        let today = Calendar.current.startOfDay(for: now)
        let tt = times(now)
        for day in days {
            for q in Prayer.five where p == nil || p == q {
                let isDue: Bool = day < today ? true : (tt.map { $0.time(q) <= now } ?? true)
                let done = prayed(q, on: day)
                if isDue || done { due += 1 }
                if done { prayedN += 1 }
            }
        }
        return (prayedN, due)
    }

    // MARK: fasting
    func fasted(_ day: Date) -> Bool { fasting.contains(DayKey.of(day)) }
    func toggleFast(_ day: Date) {
        let k = DayKey.of(day)
        if fasting.contains(k) { fasting.remove(k) } else { fasting.insert(k) }
        d.set(Array(fasting), forKey: "fast.days")
    }
}

// MARK: - Voluntary fasting days (labels only)

enum FastTag: Hashable {
    case monThu, white, arafah, ashura, tasua, shawwal, ramadan, eid
    var title: String {
        switch self {
        case .monThu: return L("الاثنين والخميس")
        case .white: return L("الأيام البيض")
        case .arafah: return L("يوم عرفة")
        case .ashura: return L("عاشوراء")
        case .tasua: return L("تاسوعاء")
        case .shawwal: return L("ست من شوال")
        case .ramadan: return L("رمضان")
        case .eid: return L("يوم عيد")
        }
    }
    var color: Color {
        switch self {
        case .monThu: return Color(red: 0.35, green: 0.65, blue: 1.0)
        case .white: return Color(red: 0.95, green: 0.95, blue: 0.85)
        case .arafah: return Color(red: 1.0, green: 0.75, blue: 0.3)
        case .ashura, .tasua: return Color(red: 0.55, green: 0.9, blue: 0.6)
        case .shawwal: return Color(red: 0.85, green: 0.6, blue: 1.0)
        case .ramadan: return Color(red: 0.98, green: 0.80, blue: 0.40)
        case .eid: return Color(red: 1.0, green: 0.45, blue: 0.5)
        }
    }

    static func tags(_ day: Date) -> [FastTag] {
        let h = Hijri.calendar()
        let hm = h.component(.month, from: day), hd = h.component(.day, from: day)
        if (hm == 10 && hd == 1) || (hm == 12 && (10...13).contains(hd)) { return [.eid] }
        if hm == 9 { return [.ramadan] }
        var out: [FastTag] = []
        if hm == 12 && hd == 9 { out.append(.arafah) }
        if hm == 1 && hd == 10 { out.append(.ashura) }
        if hm == 1 && hd == 9 { out.append(.tasua) }
        if (13...15).contains(hd) { out.append(.white) }
        if hm == 10 && hd >= 2 { out.append(.shawwal) }
        let wd = Calendar(identifier: .gregorian).component(.weekday, from: day)
        if wd == 2 || wd == 5 { out.append(.monThu) }
        return out
    }
}

// MARK: - All local notifications
// iOS keeps at most 64 pending requests per app. v3.3:
// • fixed-time reminders (أذكار الصباح/المساء/النوم, الجمعة, عاداتي) are REPEATING requests — one slot each, they never run out;
// • «هل صليت؟» changes time every day, so it is planned ahead one by one (as many days as fit), plus one last
//   «افتح التطبيق» notice at the end of the window; the plan is rebuilt on every launch/foreground and from
//   background refresh when iOS grants it.

enum Notifications {
    static let prayerCategory = "PRAYER_CHECK"
    static let refreshID = "com.alsalmi.tafaul.refresh"

    static func registerCategories() {
        let done = UNNotificationAction(identifier: "done", title: L("صليت ✅"), options: [])
        let later = UNNotificationAction(identifier: "later", title: L("ذكّرني بعد ١٥ دقيقة"), options: [])
        let cat = UNNotificationCategory(identifier: prayerCategory, actions: [done, later], intentIdentifiers: [], options: [])
        UNUserNotificationCenter.current().setNotificationCategories([cat])
    }

    static func requestPermission(_ done: ((Bool) -> Void)? = nil) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { ok, err in
            if let err { record(L("الإذن: ") + err.localizedDescription) }
            DispatchQueue.main.async { done?(ok); reschedule() }
        }
    }

    /// Any toggle that needs a notification is on.
    static var anyOn: Bool {
        let r = Reminders.shared
        return AdhanSettings.on || PrayerStore.shared.checkReminders || r.morningOn || r.eveningOn || r.nightOn || r.fridayOn
            || (HomeLayout.shared.suhurOn && Remote.shared.flag("suhur_enabled") && Hijri.isRamadan(Date()))   // b89: dashboard can stop suhur for everyone
            || PrayerStore.shared.fastReminders || HabitStore.shared.remindOn
            || (KhatmaStore.shared.remindOn && KhatmaStore.shared.active) || GratitudeStore.shared.remindOn || DailyGoalsStore.shared.remindOn
    }

    /// Last scheduling error (shown on the test screen so problems are visible on the device).
    static func record(_ e: String) {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "d/M h:mm a"
        UserDefaults.standard.set(f.string(from: Date()) + " — " + e, forKey: "notif.lastError")
    }
    static var lastError: String? { UserDefaults.standard.string(forKey: "notif.lastError") }

    /// Gregorian components in the device's time zone, with the calendar stated explicitly
    /// (a device set to the Hijri or another calendar must not change what the trigger means).
    static func comps(_ c: Set<Calendar.Component>, from d: Date) -> DateComponents {
        var g = Calendar(identifier: .gregorian)
        g.timeZone = .current
        var x = g.dateComponents(c, from: d)
        x.calendar = g
        x.timeZone = .current
        return x
    }

    static func add(_ r: UNNotificationRequest) {
        UNUserNotificationCenter.current().add(r) { err in
            if let err { record(r.identifier + ": " + err.localizedDescription) }
        }
    }

    /// «اختبار الإشعارات»: one notification 5 seconds from now.
    static func sendTest(_ done: @escaping (Bool) -> Void) {
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { s in
            func fire() {
                let c = UNMutableNotificationContent()
                c.title = L("تفاؤل — اختبار ✅")
                c.body = L("الإشعارات تعمل. «هل صليت؟» يصلك بعد كل صلاة في الوقت الذي اخترته.")
                c.sound = .default
                center.add(UNNotificationRequest(identifier: "test.\(Int(Date().timeIntervalSince1970))", content: c,
                                                 trigger: UNTimeIntervalNotificationTrigger(timeInterval: 5, repeats: false))) { err in
                    if let err { record(L("اختبار: ") + err.localizedDescription) }
                    DispatchQueue.main.async { done(err == nil) }
                }
            }
            if s.authorizationStatus == .notDetermined {
                center.requestAuthorization(options: [.alert, .sound, .badge]) { ok, _ in
                    if ok { fire() } else { DispatchQueue.main.async { done(false) } }
                    DispatchQueue.main.async { reschedule() }
                }
            } else {
                // make room first so the test never pushes a «هل صليت؟» out of iOS's 64
                center.getPendingNotificationRequests { reqs in
                    if reqs.count >= 62 {
                        let far = reqs.filter { $0.identifier.hasPrefix("pray.") && !$0.identifier.hasSuffix(".later") }
                            .compactMap { r -> (String, Date)? in (r.trigger as? UNCalendarNotificationTrigger)?.nextTriggerDate().map { (r.identifier, $0) } }
                            .sorted { $0.1 > $1.1 }.prefix(reqs.count - 61).map(\.0)
                        center.removePendingNotificationRequests(withIdentifiers: Array(far))
                    }
                    fire()
                }
            }
        }
    }

    // MARK: background refresh (iOS decides when; usually a few times a day for apps that are used)
    static func registerBackgroundRefresh() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: refreshID, using: nil) { task in
            scheduleBackgroundRefresh()
            DispatchQueue.main.async {
                build()
                DispatchQueue.main.asyncAfter(deadline: .now() + 4) { task.setTaskCompleted(success: true) }
            }
            task.expirationHandler = { task.setTaskCompleted(success: false) }
        }
    }
    static func scheduleBackgroundRefresh() {
        let r = BGAppRefreshTaskRequest(identifier: refreshID)
        r.earliestBeginDate = Date().addingTimeInterval(6 * 3600)
        try? BGTaskScheduler.shared.submit(r)
    }

    static func snooze(_ content: UNNotificationContent, prayer: Prayer, day: String) {
        guard let c = content.mutableCopy() as? UNMutableNotificationContent else { return }
        add(UNNotificationRequest(identifier: "pray.\(day).\(prayer.rawValue).later", content: c,
                                  trigger: UNTimeIntervalNotificationTrigger(timeInterval: 15 * 60, repeats: false)))
    }

    private static var pending: DispatchWorkItem?
    /// Debounced: many settings change together.
    static func reschedule() {
        pending?.cancel()
        let w = DispatchWorkItem { build() }
        pending = w
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: w)
    }

    private struct Plan { let id: String; let fire: Date; let content: UNMutableNotificationContent }

    private static func content(_ title: String, _ body: String, open: String? = nil) -> UNMutableNotificationContent {
        let c = UNMutableNotificationContent()
        c.title = title
        c.body = body
        c.sound = .default
        if let o = open { c.userInfo = ["open": o] }
        return c
    }

    private static var askedThisLaunch = false

    /// Rebuilds every pending request. Reads the permission first (asks once if never asked and a reminder is on),
    /// then removes only our planned requests — a «ذكّرني بعد ١٥ دقيقة» snooze or a test notification survives.
    static func build() {
        let center = UNUserNotificationCenter.current()
        registerCategories()
        center.getNotificationSettings { s in
            DispatchQueue.main.async {
                UserDefaults.standard.set(s.authorizationStatus.rawValue, forKey: "notif.auth")
                Reminders.shared.denied = s.authorizationStatus == .denied && anyOn
                if s.authorizationStatus == .notDetermined && anyOn && !askedThisLaunch {
                    askedThisLaunch = true
                    requestPermission()          // its answer calls reschedule() again
                    return
                }
                center.getPendingNotificationRequests { reqs in
                    let ids = reqs.map(\.identifier)
                    let keep = ids.filter { $0.hasSuffix(".later") || $0.hasPrefix("test.") }
                    let drop = ids.filter { !keep.contains($0) }
                    DispatchQueue.main.async { plan(drop: drop, keeping: keep.count) }
                }
            }
        }
    }

    private static func plan(drop: [String], keeping: Int) {
        let now = Date()
        let cal = Calendar.current
        let today = cal.startOfDay(for: now)
        let ps = PrayerStore.shared
        let rem = Reminders.shared
        let pf = ProfileStore.shared
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: drop)

        // 1) repeating, fixed-time reminders (never run out)
        var repeating = 0
        func daily(_ id: String, _ time: Date, _ c: UNMutableNotificationContent, weekday: Int? = nil) {
            var hm = comps([.hour, .minute], from: time)
            if let w = weekday { hm.weekday = w }
            add(UNNotificationRequest(identifier: id, content: c, trigger: UNCalendarNotificationTrigger(dateMatching: hm, repeats: true)))
            repeating += 1
        }
        if rem.morningOn { daily("rem.m", rem.morning, content(L("أذكار الصباح 🌅"), L("حان وقت أذكار الصباح، افتحها من «أذكاري»."), open: "sabah")) }
        if rem.eveningOn { daily("rem.e", rem.evening, content(L("أذكار المساء 🌙"), L("حان وقت أذكار المساء، افتحها من «أذكاري»."), open: "masa")) }
        if rem.nightOn && AdhkarStore.shared.sessions.contains(.nawm) {
            daily("rem.n", rem.night, content(L("أذكار النوم 🛏️"), L("قبل النوم: أذكار النوم من «أذكاري»."), open: "nawm"))
        }
        if rem.fridayOn && !FridayMode.active {     // v4.9.9: «وضع الجمعة» replaces the single Friday reminder
            daily("rem.fri", rem.friday, content(L("يوم الجمعة 🕌"), L("لا تنسَ قراءة سورة الكهف، والإكثار من الصلاة على النبي ﷺ."), open: "friday"), weekday: 6)
        }
        let hs = HabitStore.shared
        if hs.remindOn { daily("habits.daily", hs.remindAt, content(L("عاداتي ✅"), L("سجّل عاداتك اليوم وحافظ على سلسلتك 🔥"), open: "habits")) }
        // v4.1 b24: plain-text reminders only (no Qur'an or hadith text)
        let kh = KhatmaStore.shared
        if kh.remindOn && kh.active { daily("khatma.daily", kh.remindAt, content(L("ختمتي 📖"), L("حان ورد ختمتك اليوم 📖"), open: "khatma")) }
        let gr = GratitudeStore.shared
        if gr.remindOn { daily("grat.daily", gr.remindAt, content(StarSafe56.text(L("نِعم اليوم ✨")), L("ما الأشياء الجميلة اللي صارت لك اليوم؟"), open: "gratitude")) }
        let dg = DailyGoalsStore.shared
        if dg.remindOn { daily("goals.daily", dg.remindAt, content(L("هدف اليوم ✅"), L("كيف كان يومك؟ سجّل أهدافك اليوم ✅"), open: "goals")) }

        // v4.9.9 «وضع الجمعة»: الكهف at the chosen Friday time, الصلاة على النبي ﷺ at 11:00 and 14:30 (weekly)
        if FridayMode.active {
            daily("fri.kahf", rem.friday, content(L("يوم الجمعة"), L("وقت قراءة سورة الكهف — اضغط لفتحها في المصحف."), open: "kahf"), weekday: 6)
            for (k, hm) in [(11, 0), (14, 30)].enumerated() {
                if let t = cal.date(bySettingHour: hm.0, minute: hm.1, second: 0, of: now) {
                    daily("fri.sal\(k)", t, content(L("الصلاة على النبي ﷺ"), L("اللهم صلِّ وسلِّم على نبينا محمد"), open: "friday"), weekday: 6)
                }
            }
        }
        // v4.9.9 one-offs that change daily: «اسم اليوم» for the next 3 mornings, the last hour before Maghrib on the next Friday
        var extras: [Plan] = []
        let asma = AsmaData.load()
        if AsmaFeatures.day && AsmaDay.notifOn && asma.names.count == AsmaData.count {
            let lang = AsmaData.lang
            for day in 0..<4 where extras.count < 3 {
                guard let date = cal.date(byAdding: .day, value: day, to: today),
                      let fire = cal.date(bySettingHour: asma.notifHour, minute: asma.notifMinute, second: 0, of: date), fire > now,
                      let n = AsmaDay.name(asma, fire) else { continue }
                extras.append(Plan(id: "asma.day.\(DayKey.of(date))", fire: fire, content: content(AsmaDay.title(asma, lang), AsmaDay.body(n, lang), open: "asma_day")))
            }
        }
        if FridayMode.active {
            for day in 0..<8 {
                guard let date = cal.date(byAdding: .day, value: day, to: today), FridayMode.isFriday(date),
                      let w = FridayMode.lastHour(cal.date(bySettingHour: 12, minute: 0, second: 0, of: date) ?? date) else { continue }
                if w.0 > now {
                    extras.append(Plan(id: "fri.hour.\(DayKey.of(date))", fire: w.0, content: content(L("آخر ساعة قبل المغرب"), L("يوم الجمعة: بقيت ساعة على المغرب، أكثِر من الدعاء."), open: "friday")))
                }
                break
            }
        }
        for p in extras {
            let dc = comps([.year, .month, .day, .hour, .minute, .second], from: p.fire)
            add(UNNotificationRequest(identifier: p.id, content: p.content, trigger: UNCalendarNotificationTrigger(dateMatching: dc, repeats: false)))
            repeating += 1      // counted against the 61 so «هل صليت؟» never pushes past iOS's 64
        }

        // v6.3 · the adhan at each prayer time (opt-in): the next 3 days, ≤ 15 requests, counted against the 61 budget below
        if AdhanSettings.on {
            var n = 0
            adhanLoop: for day in 0..<4 {
                guard let date = cal.date(byAdding: .day, value: day, to: today), let t = ps.times(date) else { continue }
                for (p, at) in [(Prayer.fajr, t.fajr), (.dhuhr, t.dhuhr), (.asr, t.asr), (.maghrib, t.maghrib), (.isha, t.isha)] where AdhanSettings.enabled(p) && at > now {
                    if n >= 15 { break adhanLoop }
                    let c = content(L("حان وقت صلاة {0}", p.title), L("حيّ على الصلاة"), open: nil)
                    c.sound = UNNotificationSound(named: UNNotificationSoundName(AdhanSettings.voice(for: p).soundName))
                    c.interruptionLevel = .timeSensitive
                    let dc = comps([.year, .month, .day, .hour, .minute, .second], from: at)
                    add(UNNotificationRequest(identifier: "adhan.\(DayKey.of(date)).\(p.rawValue)", content: c, trigger: UNCalendarNotificationTrigger(dateMatching: dc, repeats: false)))
                    repeating += 1
                    n += 1
                }
            }
        }

        // b87 (Marco): suhur has its own time before Fajr — Ramadan days only, never outside Ramadan
        // (preview does not schedule a real notification). Next 14 Ramadan days, counted in the budget.
        if HomeLayout.shared.suhurOn && Remote.shared.flag("suhur_enabled") {   // b89
            var n = 0
            for day in 0..<32 where n < 14 {
                guard let date = cal.date(byAdding: .day, value: day, to: today),
                      Hijri.isRamadan(date), let t = ps.times(date) else { continue }
                let fire = t.fajr.addingTimeInterval(-Double(HomeLayout.shared.suhurMinutes) * 60)
                guard fire > now else { continue }
                let c = content(L("وقت السحور"), L("تسحّروا، فإن في السحور بركة. باقي على الإمساك (الفجر) {0} دقيقة.", HomeLayout.shared.suhurMinutes.ar), open: nil)
                switch HomeLayout.shared.suhurSound {
                case "adhan": c.sound = UNNotificationSound(named: UNNotificationSoundName(AdhanSettings.fajrVoice.soundName))
                case "silent": c.sound = nil
                default: c.sound = .default
                }
                c.interruptionLevel = .timeSensitive
                let dc = comps([.year, .month, .day, .hour, .minute, .second], from: fire)
                add(UNNotificationRequest(identifier: "suhur.\(DayKey.of(date))", content: c,
                                          trigger: UNCalendarNotificationTrigger(dateMatching: dc, repeats: false)))
                repeating += 1
                n += 1
            }
        }

        // 2) one-off plans
        var fasting: [Plan] = []
        if ps.fastReminders {
            for day in 1..<15 {
                guard let date = cal.date(byAdding: .day, value: day, to: today) else { continue }
                let tags = FastTag.tags(date).filter { $0 != .shawwal && $0 != .ramadan && $0 != .eid }
                guard let first = tags.first,
                      let eve = cal.date(byAdding: .day, value: -1, to: date),
                      let fire = cal.date(bySettingHour: 21, minute: 0, second: 0, of: eve), fire > now else { continue }
                fasting.append(Plan(id: "fast.\(DayKey.of(date))", fire: fire,
                                    content: content(L("غدًا: {0}", first.title), L("تذكير بصيام التطوع غدًا {0}.", Hijri.string(date, year: false)), open: "fasting")))
                if fasting.count >= 4 { break }
            }
        }

        var checks: [Plan] = []
        if ps.checkReminders {
            let ongoing = pf.ongoing
            for day in 0..<14 {
                guard let date = cal.date(byAdding: .day, value: day, to: today),
                      let t = ps.times(date),
                      let tomorrow = cal.date(byAdding: .day, value: 1, to: date),
                      let tn = ps.times(tomorrow) else { continue }
                if pf.excused(date) || (ongoing != nil && date >= cal.startOfDay(for: ongoing!.start)) { continue }
                let midnight = t.maghrib.addingTimeInterval(tn.fajr.timeIntervalSince(t.maghrib) / 2)
                let ends: [(Prayer, Date, Date)] = [(.fajr, t.fajr, t.sunrise), (.dhuhr, t.dhuhr, t.asr), (.asr, t.asr, t.maghrib),
                                                    (.maghrib, t.maghrib, t.isha), (.isha, t.isha, midnight)]
                let k = DayKey.of(date)
                for (p, start, end) in ends where !ps.prayed(p, on: date) && !ps.missed(p, on: date) {
                    // N minutes after the adhan, but never after the prayer's time has ended
                    var fire = ps.checkDelay > 0 ? start.addingTimeInterval(Double(ps.checkDelay) * 60) : end.addingTimeInterval(-10 * 60)
                    if fire >= end { fire = end.addingTimeInterval(-5 * 60) }
                    guard fire > now else { continue }
                    let c = content(L("هل صليت {0}؟", p.title), L("اضغط «صليت ✅» لتسجيلها، أو افتح التطبيق."))
                    c.categoryIdentifier = prayerCategory
                    c.interruptionLevel = .timeSensitive   // shown through a Focus when the user allowed «حساسة للوقت»; otherwise normal
                    c.threadIdentifier = "pray"
                    c.userInfo = ["day": k, "prayer": p.rawValue]
                    checks.append(Plan(id: "pray.\(k).\(p.rawValue)", fire: fire, content: c))
                }
            }
        }

        // iOS keeps at most 64 pending requests; going over silently drops one (v3.4 on his phone: the test
        // notification made it 65 and Friday's Fajr question disappeared). v3.5 plans at most 61 so a test,
        // a snooze and the «افتح التطبيق» notice always fit, and «هل صليت؟» comes before fasting reminders.
        let sortedChecks = checks.sorted { $0.fire < $1.fire }
        let room = 61 - repeating - keeping
        let fastKept = Array(fasting.prefix(max(0, min(fasting.count, room - 1 - min(sortedChecks.count, 15)))))
        let budget = room - 1 - fastKept.count          // one slot kept for the «افتح التطبيق» notice
        let keptChecks = Array(sortedChecks.prefix(max(0, budget)))
        for p in (keptChecks + fastKept) {
            let dc = comps([.year, .month, .day, .hour, .minute, .second], from: p.fire)
            add(UNNotificationRequest(identifier: p.id, content: p.content,
                                      trigger: UNCalendarNotificationTrigger(dateMatching: dc, repeats: false)))
        }
        if let last = keptChecks.last, keptChecks.count < checks.count || checks.count >= 40 {
            let c = content(Lang.appName, L("افتح التطبيق لتجديد تنبيهات «هل صليت؟» للأيام القادمة 🔄"))
            let dc = comps([.year, .month, .day, .hour, .minute, .second], from: last.fire.addingTimeInterval(20 * 60))
            add(UNNotificationRequest(identifier: "renew", content: c, trigger: UNCalendarNotificationTrigger(dateMatching: dc, repeats: false)))
        }
        UserDefaults.standard.set(keptChecks.last?.fire.timeIntervalSince1970 ?? 0, forKey: "notif.until")
        UserDefaults.standard.set(keptChecks.first?.fire.timeIntervalSince1970 ?? 0, forKey: "notif.next")
        UserDefaults.standard.set(keptChecks.first?.content.title ?? "", forKey: "notif.nextTitle")
        UserDefaults.standard.set(checks.count, forKey: "notif.checksPlanned")
    }

    /// «وقت السؤال» choices — one list for the notification settings and the prayer settings (v3.5).
    static var delayOptions: [(Int, String)] {
        [(15, L("بعد ١٥ دقيقة من الأذان")), (20, L("بعد ٢٠ دقيقة من الأذان")), (30, L("بعد ٣٠ دقيقة من الأذان")),
         (45, L("بعد ٤٥ دقيقة من الأذان")), (60, L("بعد ساعة من الأذان")), (0, L("قبل خروج وقت الصلاة بـ١٠ دقائق"))]
    }
    /// One sentence that matches the chosen setting.
    static func delayExplain(_ d: Int) -> String {
        if d == 0 {
            return L("يصلك «هل صليت؟» قبل خروج وقت كل صلاة بـ١٠ دقائق: الفجر قبل الشروق، والظهر قبل العصر، والعصر قبل المغرب، والمغرب قبل العشاء، والعشاء قبل منتصف الليل.")
        }
        return L("يصلك «هل صليت؟» بعد {0} دقيقة من أذان كل صلاة، ولا يتأخر عن آخر وقتها. لا يصلك عن صلاة سجّلتها قبل وقته.", d.ar)
    }

    /// The first planned «هل صليت؟» (for the settings screen).
    static var nextCheck: (title: String, date: Date)? {
        let t = UserDefaults.standard.double(forKey: "notif.next")
        guard t > 0 else { return nil }
        return (UserDefaults.standard.string(forKey: "notif.nextTitle") ?? "", Date(timeIntervalSince1970: t))
    }

    /// Until when «هل صليت؟» is planned (for the settings screen).
    static var plannedUntil: Date? {
        let t = UserDefaults.standard.double(forKey: "notif.until")
        return t > 0 ? Date(timeIntervalSince1970: t) : nil
    }
}
