
import SwiftUI
import UIKit

/// Bundled OFL Arabic fonts (files in both the app and the widget bundle, listed under UIAppFonts).
enum AppFont: String, CaseIterable, Identifiable {
    case system, amiri, tajawal, ruqaa, kufi, lalezar, cairo, naskh, messiri, changa, markazi, rakkas, almarai
    var id: String { rawValue }

    var title: String {
        switch self {
        case .system: return L("الافتراضي")
        case .amiri: return L("أميري")
        case .tajawal: return L("تجوال")
        case .ruqaa: return L("رقعة")
        case .kufi: return L("كوفي")
        case .lalezar: return L("لالزار")
        case .cairo: return L("القاهرة")
        case .naskh: return L("نسخ")
        case .messiri: return L("المسيري")
        case .changa: return L("تشانجا")
        case .markazi: return L("مركزي")
        case .rakkas: return L("ركّاس")
        case .almarai: return L("المراعي")
        }
    }

    private var names: (regular: String, bold: String)? {
        switch self {
        case .system: return nil
        case .amiri: return ("Amiri-Regular", "Amiri-Regular")
        case .tajawal: return ("Tajawal-Medium", "Tajawal-Bold")
        case .ruqaa: return ("ArefRuqaa-Regular", "ArefRuqaa-Regular")
        case .kufi: return ("ReemKufi", "ReemKufi")
        case .lalezar: return ("Lalezar-Regular", "Lalezar-Regular")
        case .cairo: return ("TafCairo", "TafCairo")
        case .naskh: return ("TafNaskh", "TafNaskh")
        case .messiri: return ("TafMessiri", "TafMessiri")
        case .changa: return ("TafChanga", "TafChanga")
        case .markazi: return ("TafMarkazi", "TafMarkazi")
        case .rakkas: return ("TafRakkas", "TafRakkas")
        case .almarai: return ("TafAlmarai", "TafAlmarai")
        }
    }

    /// Optical size correction so every font reads about the same size.
    private var scale: CGFloat {
        switch self {
        case .amiri: return 1.12
        case .ruqaa: return 1.12
        case .tajawal: return 1.08
        case .kufi: return 1.0
        case .lalezar: return 0.98
        case .system: return 1.0
        case .cairo, .changa, .almarai, .rakkas: return 1.0
        case .naskh: return 1.04
        case .messiri: return 1.06
        case .markazi: return 1.16
        }
    }

    /// `scalable` (reading screens only) follows Dynamic Type; cards and widgets keep a fixed size.
    /// v3.9 (app only): a font from a content pack chosen in «الخط»; it stands in for «الافتراضي».
    static var custom: String? = nil

    func font(_ size: CGFloat, bold: Bool = true, scalable: Bool = false) -> Font {
        if self == .system, let c = AppFont.custom {
            return scalable ? .custom(c, size: size, relativeTo: .body) : .custom(c, fixedSize: size)
        }
        guard let n = names else {
            let s = scalable ? UIFontMetrics(forTextStyle: .body).scaledValue(for: size) : size
            return .system(size: s, weight: bold ? .bold : .semibold)
        }
        return scalable ? .custom(bold ? n.bold : n.regular, size: size * scale, relativeTo: .body)
                        : .custom(bold ? n.bold : n.regular, fixedSize: size * scale)
    }
}

/// Settings the widget reads. Three channels, best first:
/// 1. an App Group — ours if the signer kept it, else the first group the installing profile grants
///    (re-signing apps often embed a profile with their own group; app and widget are signed with the same one);
/// 2. a named pasteboard (UIPasteboard(name:), shared by apps of the same team, no entitlement needed) holding a
///    copy of the settings — the app rewrites it on every launch and change;
/// 3. the widget's own defaults / built-in defaults.
enum SharedSettings {
    static let ourGroupID = "group.com.alsalmi.tafaul"
    static let groupID: String? = {
        var ids = [ourGroupID]
        for g in ProfileGroups.read() where !ids.contains(g) { ids.append(g) }
        for id in ids where FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: id) != nil { return id }
        return nil
    }()
    static var groupAvailable: Bool { groupID != nil }
    static let group: UserDefaults? = groupID.flatMap { UserDefaults(suiteName: $0) }

    /// Keys mirrored to the widget.
    static let keys = ["lang", "font", "palette", "pr.method", "pr.madhab", "pr.location", "wd.design", "quit.widget", "iqama", "np.opts"]

    /// App side: the value as saved by the app. Widget side: group → pasteboard copy → own defaults.
    static func value(_ key: String) -> Any? {
        if let v = group?.object(forKey: key) { return v }
        // v3.10 b21: the newer of the two copies (Keychain group / pasteboard), so a stale one never wins
        let kc = SharedKC.cached(), pb = SharedBlob.cached()
        let kcs = (kc?["stamp"] as? NSNumber)?.doubleValue ?? -1, pbs = (pb?["stamp"] as? NSNumber)?.doubleValue ?? -1
        for src in (kcs >= pbs ? [kc, pb] : [pb, kc]) { if let v = src?[key] { return v } }
        return UserDefaults.standard.object(forKey: key)
    }
    static func set(_ v: Any?, _ key: String) {
        UserDefaults.standard.set(v, forKey: key)
        group?.set(v, forKey: key)
        publish()
    }
    /// Writes the pasteboard copy (app only).
    static func publish() {
        var d: [String: Any] = [:]
        for k in keys { if let v = UserDefaults.standard.object(forKey: k) { d[k] = v } }
        d["stamp"] = Date().timeIntervalSince1970
        SharedBlob.write(d)
        SharedKC.write(d)          // v3.10 b21: Keychain copy (works when the signer's profile shares a keychain group)
    }
    /// Which channel the widget will most likely use, for the settings screens.
    static var channelNote: String {
        groupAvailable ? L("مشاركة التطبيق والأداة متاحة (App Group) ✓")
            : (SharedKC.lastWriteOK ? L("يُرسَل التصميم للأداة عبر سلسلة المفاتيح المشتركة ✓") : L("يُرسَل التصميم للأداة عبر قناة بديلة (لوحة مشتركة)."))
    }

    static var font: AppFont {
        get { (value("font") as? String).flatMap(AppFont.init(rawValue:)) ?? .system }
        set { set(newValue.rawValue, "font") }
    }
}

/// The App Groups the embedded provisioning profile grants (the profile the signing app installed with).
enum ProfileGroups {
    static func read() -> [String] {
        var urls = [Bundle.main.bundleURL.appendingPathComponent("embedded.mobileprovision")]
        // inside the widget: the host app's profile too
        let host = Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent()
        urls.append(host.appendingPathComponent("embedded.mobileprovision"))
        for u in urls {
            guard let data = try? Data(contentsOf: u),
                  let a = data.range(of: Data("<?xml".utf8)),
                  let b = data.range(of: Data("</plist>".utf8), in: a.lowerBound..<data.endIndex) else { continue }
            let xml = data.subdata(in: a.lowerBound..<b.upperBound)
            guard let plist = try? PropertyListSerialization.propertyList(from: xml, format: nil) as? [String: Any],
                  let ent = plist["Entitlements"] as? [String: Any],
                  let groups = ent["com.apple.security.application-groups"] as? [String] else { continue }
            return groups.filter { !$0.contains("*") }
        }
        return []
    }
}

/// A named pasteboard carrying a copy of the shared settings (no entitlement needed; same team only).
enum SharedBlob {
    static let name = UIPasteboard.Name("com.alsalmi.tafaul.shared")
    static let type = "com.alsalmi.tafaul.settings"
    static let ackName = UIPasteboard.Name("com.alsalmi.tafaul.ack")

    static func write(_ d: [String: Any]) {
        guard let data = try? PropertyListSerialization.data(fromPropertyList: d, format: .binary, options: 0) else { return }
        UIPasteboard(name: name, create: true)?.setData(data, forPasteboardType: type)
        cache = nil
    }
    static func read() -> [String: Any]? {
        guard let pb = UIPasteboard(name: name, create: false),
              let data = pb.data(forPasteboardType: type) else { return nil }
        return (try? PropertyListSerialization.propertyList(from: data, format: nil)) as? [String: Any]
    }
    private static var cache: (at: Date, d: [String: Any]?)?
    /// Only the widget reads the copy (the app has the originals in its own defaults).
    static func cached() -> [String: Any]? {
        guard Bundle.main.bundleURL.pathExtension == "appex" else { return nil }
        if let c = cache, Date().timeIntervalSince(c.at) < 5 { return c.d }
        let d = read()
        cache = (Date(), d)
        return d
    }

    /// The widget says which design stamp it rendered (group if any, else a second pasteboard).
    static func ack(_ stamp: Double) {
        if let g = SharedSettings.group { g.set(stamp, forKey: "wd.ack"); return }
        UIPasteboard(name: ackName, create: true)?.setData(Data(String(stamp).utf8), forPasteboardType: type)
    }
    static func readAck() -> Double? {
        if let g = SharedSettings.group, g.object(forKey: "wd.ack") != nil { return g.double(forKey: "wd.ack") }
        guard let data = UIPasteboard(name: ackName, create: false)?.data(forPasteboardType: type) else { return nil }
        return Double(String(decoding: data, as: UTF8.self))
    }
}


extension SharedSettings {
    static var palette: Palette {
        get { (value("palette") as? String).flatMap(Palette.init(rawValue:)) ?? .steel }   // identity default: navy (كحلي), not byCategory green
        set { set(newValue.rawValue, "palette") }
    }

    /// Prayer settings saved by the app (mirrored to the widget channels).
    static func store(location: SavedLocation?, method: CalcMethod, madhab: Madhab) {
        for d in [UserDefaults.standard, group].compactMap({ $0 }) {
            d.set(method.rawValue, forKey: "pr.method")
            d.set(madhab.rawValue, forKey: "pr.madhab")
            if let l = location, let data = try? JSONEncoder().encode(l) { d.set(data, forKey: "pr.location") }
        }
        publish()
    }
    static var method: CalcMethod { (value("pr.method") as? String).flatMap(CalcMethod.init(rawValue:)) ?? .ummAlQura }
    static var madhab: Madhab { (value("pr.madhab") as? String).flatMap(Madhab.init(rawValue:)) ?? .shafi }
    static var savedLocation: SavedLocation? {
        guard let data = value("pr.location") as? Data else { return nil }
        return try? JSONDecoder().decode(SavedLocation.self, from: data)
    }
    /// True when the widget can see a value the app saved (group or pasteboard copy).
    static func hasShared(_ key: String) -> Bool { group?.object(forKey: key) != nil || SharedBlob.cached()?[key] != nil || SharedKC.cached()?[key] != nil }
    /// True when the widget received the app's location through a shared channel.
    static var sharedLocationAvailable: Bool {
        group?.data(forKey: "pr.location") != nil || SharedBlob.cached()?["pr.location"] != nil || SharedKC.cached()?["pr.location"] != nil
    }

    static var design: WidgetDesign {
        get { (value("wd.design") as? Data).flatMap { try? JSONDecoder().decode(WidgetDesign.self, from: $0) } ?? WidgetDesign() }
        set { if let data = try? JSONEncoder().encode(newValue) { set(data, "wd.design") } }
    }
}

/// A place prayer times are computed for.
struct SavedLocation: Codable, Equatable {
    var name: String
    var latitude: Double
    var longitude: Double
    var timeZoneID: String?
    var automatic: Bool = false

    var coordinates: Coordinates { Coordinates(latitude: latitude, longitude: longitude) }
    var timeZone: TimeZone { timeZoneID.flatMap(TimeZone.init(identifier:)) ?? .current }

    static let riyadh = SavedLocation(name: "الرياض", latitude: 24.7136, longitude: 46.6753, timeZoneID: "Asia/Riyadh")
}

struct City: Identifiable {
    let name: String
    let country: String
    let lat: Double
    let lon: Double
    let tz: String
    /// v5.3 (b42): the Arabic name/country and the English name, for search in both languages (built-in and server cities).
    var ar: String = ""
    var countryAr: String = ""
    var en: String = ""
    var names: [String: String] = [:]
    var id: String { (ar.isEmpty ? name : ar) + (countryAr.isEmpty ? country : countryAr) + "|\(lat),\(lon)" }
    var location: SavedLocation { SavedLocation(name: ar.isEmpty ? name : ar, latitude: lat, longitude: lon, timeZoneID: tz) }

    static var builtIn: [City] { [
        City(name: L("الرياض"), country: L("السعودية"), lat: 24.7136, lon: 46.6753, tz: "Asia/Riyadh", ar: "الرياض", countryAr: "السعودية", en: "Riyadh"),
        City(name: L("مكة المكرمة"), country: L("السعودية"), lat: 21.3891, lon: 39.8579, tz: "Asia/Riyadh", ar: "مكة المكرمة", countryAr: "السعودية", en: "Makkah"),
        City(name: L("المدينة المنورة"), country: L("السعودية"), lat: 24.5247, lon: 39.5692, tz: "Asia/Riyadh", ar: "المدينة المنورة", countryAr: "السعودية", en: "Madinah"),
        City(name: L("جدة"), country: L("السعودية"), lat: 21.4858, lon: 39.1925, tz: "Asia/Riyadh", ar: "جدة", countryAr: "السعودية", en: "Jeddah"),
        City(name: L("الدمام"), country: L("السعودية"), lat: 26.4207, lon: 50.0888, tz: "Asia/Riyadh", ar: "الدمام", countryAr: "السعودية", en: "Dammam"),
        City(name: L("الخبر"), country: L("السعودية"), lat: 26.2172, lon: 50.1971, tz: "Asia/Riyadh", ar: "الخبر", countryAr: "السعودية", en: "Khobar"),
        City(name: L("الأحساء"), country: L("السعودية"), lat: 25.3830, lon: 49.5860, tz: "Asia/Riyadh", ar: "الأحساء", countryAr: "السعودية", en: "Al-Ahsa"),
        City(name: L("الطائف"), country: L("السعودية"), lat: 21.2703, lon: 40.4158, tz: "Asia/Riyadh", ar: "الطائف", countryAr: "السعودية", en: "Taif"),
        City(name: L("بريدة"), country: L("السعودية"), lat: 26.3260, lon: 43.9750, tz: "Asia/Riyadh", ar: "بريدة", countryAr: "السعودية", en: "Buraidah"),
        City(name: L("حائل"), country: L("السعودية"), lat: 27.5114, lon: 41.7208, tz: "Asia/Riyadh", ar: "حائل", countryAr: "السعودية", en: "Hail"),
        City(name: L("تبوك"), country: L("السعودية"), lat: 28.3838, lon: 36.5550, tz: "Asia/Riyadh", ar: "تبوك", countryAr: "السعودية", en: "Tabuk"),
        City(name: L("أبها"), country: L("السعودية"), lat: 18.2164, lon: 42.5053, tz: "Asia/Riyadh", ar: "أبها", countryAr: "السعودية", en: "Abha"),
        City(name: L("خميس مشيط"), country: L("السعودية"), lat: 18.3000, lon: 42.7333, tz: "Asia/Riyadh", ar: "خميس مشيط", countryAr: "السعودية", en: "Khamis Mushait"),
        City(name: L("جازان"), country: L("السعودية"), lat: 16.8892, lon: 42.5511, tz: "Asia/Riyadh", ar: "جازان", countryAr: "السعودية", en: "Jazan"),
        City(name: L("نجران"), country: L("السعودية"), lat: 17.5650, lon: 44.2289, tz: "Asia/Riyadh", ar: "نجران", countryAr: "السعودية", en: "Najran"),
        City(name: L("الباحة"), country: L("السعودية"), lat: 20.0129, lon: 41.4677, tz: "Asia/Riyadh", ar: "الباحة", countryAr: "السعودية", en: "Al-Baha"),
        City(name: L("الجوف (سكاكا)"), country: L("السعودية"), lat: 29.9697, lon: 40.2064, tz: "Asia/Riyadh", ar: "الجوف (سكاكا)", countryAr: "السعودية", en: "Al-Jouf (Sakaka)"),
        City(name: L("عرعر"), country: L("السعودية"), lat: 30.9753, lon: 41.0381, tz: "Asia/Riyadh", ar: "عرعر", countryAr: "السعودية", en: "Arar"),
        City(name: L("ينبع"), country: L("السعودية"), lat: 24.0895, lon: 38.0618, tz: "Asia/Riyadh", ar: "ينبع", countryAr: "السعودية", en: "Yanbu"),
        City(name: L("الجبيل"), country: L("السعودية"), lat: 27.0046, lon: 49.6460, tz: "Asia/Riyadh", ar: "الجبيل", countryAr: "السعودية", en: "Jubail"),
        City(name: L("الكويت"), country: L("الكويت"), lat: 29.3759, lon: 47.9774, tz: "Asia/Kuwait", ar: "الكويت", countryAr: "الكويت", en: "Kuwait"),
        City(name: L("الدوحة"), country: L("قطر"), lat: 25.2854, lon: 51.5310, tz: "Asia/Qatar", ar: "الدوحة", countryAr: "قطر", en: "Doha"),
        City(name: L("المنامة"), country: L("البحرين"), lat: 26.2285, lon: 50.5860, tz: "Asia/Bahrain", ar: "المنامة", countryAr: "البحرين", en: "Manama"),
        City(name: L("أبوظبي"), country: L("الإمارات"), lat: 24.4539, lon: 54.3773, tz: "Asia/Dubai", ar: "أبوظبي", countryAr: "الإمارات", en: "Abu Dhabi"),
        City(name: L("دبي"), country: L("الإمارات"), lat: 25.2048, lon: 55.2708, tz: "Asia/Dubai", ar: "دبي", countryAr: "الإمارات", en: "Dubai"),
        City(name: L("مسقط"), country: L("عُمان"), lat: 23.5880, lon: 58.3829, tz: "Asia/Muscat", ar: "مسقط", countryAr: "عُمان", en: "Muscat"),
        City(name: L("صنعاء"), country: L("اليمن"), lat: 15.3694, lon: 44.1910, tz: "Asia/Aden", ar: "صنعاء", countryAr: "اليمن", en: "Sanaa"),
        // v5.3 (b42): Yemen — governorate capitals and main cities (sources in memory/tafaul_app.md)
        City(name: L("عدن"), country: L("اليمن"), lat: 12.8000, lon: 45.0333, tz: "Asia/Aden", ar: "عدن", countryAr: "اليمن", en: "Aden"),
        City(name: L("تعز"), country: L("اليمن"), lat: 13.5789, lon: 44.0219, tz: "Asia/Aden", ar: "تعز", countryAr: "اليمن", en: "Taiz"),
        City(name: L("الحديدة"), country: L("اليمن"), lat: 14.8022, lon: 42.9511, tz: "Asia/Aden", ar: "الحديدة", countryAr: "اليمن", en: "Al Hudaydah"),
        City(name: L("إب"), country: L("اليمن"), lat: 13.9667, lon: 44.1667, tz: "Asia/Aden", ar: "إب", countryAr: "اليمن", en: "Ibb"),
        City(name: L("ذمار"), country: L("اليمن"), lat: 14.5500, lon: 44.4017, tz: "Asia/Aden", ar: "ذمار", countryAr: "اليمن", en: "Dhamar"),
        City(name: L("المكلا"), country: L("اليمن"), lat: 14.5333, lon: 49.1333, tz: "Asia/Aden", ar: "المكلا", countryAr: "اليمن", en: "Al Mukalla"),
        City(name: L("سيئون"), country: L("اليمن"), lat: 15.9667, lon: 48.7833, tz: "Asia/Aden", ar: "سيئون", countryAr: "اليمن", en: "Seiyun"),
        City(name: L("تريم"), country: L("اليمن"), lat: 16.0500, lon: 49.0000, tz: "Asia/Aden", ar: "تريم", countryAr: "اليمن", en: "Tarim"),
        City(name: L("الشحر"), country: L("اليمن"), lat: 14.7608, lon: 49.6069, tz: "Asia/Aden", ar: "الشحر", countryAr: "اليمن", en: "Ash Shihr"),
        City(name: L("الغيضة"), country: L("اليمن"), lat: 16.2106, lon: 52.1711, tz: "Asia/Aden", ar: "الغيضة", countryAr: "اليمن", en: "Al Ghaydah"),
        City(name: L("عتق"), country: L("اليمن"), lat: 14.5364, lon: 46.8331, tz: "Asia/Aden", ar: "عتق", countryAr: "اليمن", en: "Ataq"),
        City(name: L("مأرب"), country: L("اليمن"), lat: 15.4600, lon: 45.3276, tz: "Asia/Aden", ar: "مأرب", countryAr: "اليمن", en: "Marib"),
        City(name: L("البيضاء"), country: L("اليمن"), lat: 13.9764, lon: 45.5708, tz: "Asia/Aden", ar: "البيضاء", countryAr: "اليمن", en: "Al Bayda"),
        City(name: L("صعدة"), country: L("اليمن"), lat: 16.9400, lon: 43.7592, tz: "Asia/Aden", ar: "صعدة", countryAr: "اليمن", en: "Saada"),
        City(name: L("عمران"), country: L("اليمن"), lat: 15.6594, lon: 43.9439, tz: "Asia/Aden", ar: "عمران", countryAr: "اليمن", en: "Amran"),
        City(name: L("حجة"), country: L("اليمن"), lat: 15.6950, lon: 43.5975, tz: "Asia/Aden", ar: "حجة", countryAr: "اليمن", en: "Hajjah"),
        City(name: L("المحويت"), country: L("اليمن"), lat: 15.4694, lon: 43.5453, tz: "Asia/Aden", ar: "المحويت", countryAr: "اليمن", en: "Al Mahwit"),
        City(name: L("الجبين (ريمة)"), country: L("اليمن"), lat: 14.6897, lon: 43.6194, tz: "Asia/Aden", ar: "الجبين (ريمة)", countryAr: "اليمن", en: "Al Jabin (Raymah)"),
        City(name: L("الضالع"), country: L("اليمن"), lat: 13.6967, lon: 44.7308, tz: "Asia/Aden", ar: "الضالع", countryAr: "اليمن", en: "Ad Dali"),
        City(name: L("الحوطة (لحج)"), country: L("اليمن"), lat: 13.0500, lon: 44.8833, tz: "Asia/Aden", ar: "الحوطة (لحج)", countryAr: "اليمن", en: "Al Hawtah (Lahij)"),
        City(name: L("زنجبار"), country: L("اليمن"), lat: 13.1283, lon: 45.3803, tz: "Asia/Aden", ar: "زنجبار", countryAr: "اليمن", en: "Zinjibar"),
        City(name: L("الحزم (الجوف)"), country: L("اليمن"), lat: 16.1642, lon: 44.7767, tz: "Asia/Aden", ar: "الحزم (الجوف)", countryAr: "اليمن", en: "Al Hazm (Al Jawf)"),
        City(name: L("حديبو (سقطرى)"), country: L("اليمن"), lat: 12.6488, lon: 54.0190, tz: "Asia/Aden", ar: "حديبو (سقطرى)", countryAr: "اليمن", en: "Hadibu (Socotra)"),
        City(name: L("زبيد"), country: L("اليمن"), lat: 14.2000, lon: 43.3167, tz: "Asia/Aden", ar: "زبيد", countryAr: "اليمن", en: "Zabid"),
        City(name: L("باجل"), country: L("اليمن"), lat: 15.0590, lon: 43.2873, tz: "Asia/Aden", ar: "باجل", countryAr: "اليمن", en: "Bajil"),
        City(name: L("رداع"), country: L("اليمن"), lat: 14.4144, lon: 44.8403, tz: "Asia/Aden", ar: "رداع", countryAr: "اليمن", en: "Rada'a"),
        City(name: L("يريم"), country: L("اليمن"), lat: 14.2978, lon: 44.3778, tz: "Asia/Aden", ar: "يريم", countryAr: "اليمن", en: "Yarim"),
        City(name: L("عمّان"), country: L("الأردن"), lat: 31.9454, lon: 35.9284, tz: "Asia/Amman", ar: "عمّان", countryAr: "الأردن", en: "Amman"),
        City(name: L("القدس"), country: L("فلسطين"), lat: 31.7683, lon: 35.2137, tz: "Asia/Jerusalem", ar: "القدس", countryAr: "فلسطين", en: "Jerusalem"),
        City(name: L("دمشق"), country: L("سوريا"), lat: 33.5138, lon: 36.2765, tz: "Asia/Damascus", ar: "دمشق", countryAr: "سوريا", en: "Damascus"),
        // Tafaul 2: All Iraqi governorates & Kurdistan Region cities (including Zakho)
        City(name: CityServer.localName(ar: "زاخو", en: "Zakho", names: ["ckb": "زاخۆ", "kmr": "زاخۆ"]), country: L("العراق"), lat: 37.1436, lon: 42.6859, tz: "Asia/Baghdad", ar: "زاخو", countryAr: "العراق", en: "Zakho", names: ["ckb": "زاخۆ", "kmr": "زاخۆ"] ),
        City(name: CityServer.localName(ar: "دهوك", en: "Duhok", names: ["ckb": "دهۆک", "kmr": "دهۆک"]), country: L("العراق"), lat: 36.8671, lon: 42.9884, tz: "Asia/Baghdad", ar: "دهوك", countryAr: "العراق", en: "Duhok", names: ["ckb": "دهۆک", "kmr": "دهۆک"] ),
        City(name: CityServer.localName(ar: "أربيل", en: "Erbil", names: ["ckb": "هەولێر", "kmr": "هەولێر"]), country: L("العراق"), lat: 36.1911, lon: 44.0092, tz: "Asia/Baghdad", ar: "أربيل", countryAr: "العراق", en: "Erbil", names: ["ckb": "هەولێر", "kmr": "هەولێر"] ),
        City(name: CityServer.localName(ar: "السليمانية", en: "Sulaymaniyah", names: ["ckb": "سلێمانی", "kmr": "سلێمانی"]), country: L("العراق"), lat: 35.5613, lon: 45.4309, tz: "Asia/Baghdad", ar: "السليمانية", countryAr: "العراق", en: "Sulaymaniyah", names: ["ckb": "سلێمانی", "kmr": "سلێمانی"] ),
        City(name: CityServer.localName(ar: "حلبجة", en: "Halabja", names: ["ckb": "هەڵەبجە", "kmr": "هەڵەبجە"]), country: L("العراق"), lat: 35.1787, lon: 45.9853, tz: "Asia/Baghdad", ar: "حلبجة", countryAr: "العراق", en: "Halabja", names: ["ckb": "هەڵەبجە", "kmr": "هەڵەبجە"] ),
        City(name: CityServer.localName(ar: "عقرة", en: "Akre", names: ["ckb": "ئاکرێ", "kmr": "ئاکرێ"]), country: L("العراق"), lat: 36.7427, lon: 43.8933, tz: "Asia/Baghdad", ar: "عقرة", countryAr: "العراق", en: "Akre", names: ["ckb": "ئاکرێ", "kmr": "ئاکرێ"] ),
        City(name: CityServer.localName(ar: "سوران", en: "Soran", names: ["ckb": "سۆران", "kmr": "سۆران"]), country: L("العراق"), lat: 36.6532, lon: 44.5441, tz: "Asia/Baghdad", ar: "سوران", countryAr: "العراق", en: "Soran", names: ["ckb": "سۆران", "kmr": "سۆران"] ),
        City(name: CityServer.localName(ar: "العمادية", en: "Amedi", names: ["ckb": "ئامێدی", "kmr": "ئامێدی"]), country: L("العراق"), lat: 37.0921, lon: 43.4877, tz: "Asia/Baghdad", ar: "العمادية", countryAr: "العراق", en: "Amedi", names: ["ckb": "ئامێدی", "kmr": "ئامێدی"] ),
        City(name: CityServer.localName(ar: "سميل", en: "Semel", names: ["ckb": "سێمێل", "kmr": "سێمێل"]), country: L("العراق"), lat: 36.8583, lon: 42.8501, tz: "Asia/Baghdad", ar: "سميل", countryAr: "العراق", en: "Semel", names: ["ckb": "سێمێل", "kmr": "سێمێل"] ),
        City(name: CityServer.localName(ar: "شيخان", en: "Shekhan", names: ["ckb": "شێخان", "kmr": "شێخان"]), country: L("العراق"), lat: 36.696, lon: 43.3522, tz: "Asia/Baghdad", ar: "شيخان", countryAr: "العراق", en: "Shekhan", names: ["ckb": "شێخان", "kmr": "شێخان"] ),
        City(name: CityServer.localName(ar: "كوية", en: "Koya", names: ["ckb": "کۆیە", "kmr": "کۆیە"]), country: L("العراق"), lat: 36.0829, lon: 44.6287, tz: "Asia/Baghdad", ar: "كوية", countryAr: "العراق", en: "Koya", names: ["ckb": "کۆیە", "kmr": "کۆیە"] ),
        City(name: CityServer.localName(ar: "شقلاوة", en: "Shaqlawa", names: ["ckb": "شەقڵاوە", "kmr": "شەقڵاوە"]), country: L("العراق"), lat: 36.4042, lon: 44.3256, tz: "Asia/Baghdad", ar: "شقلاوة", countryAr: "العراق", en: "Shaqlawa", names: ["ckb": "شەقڵاوە", "kmr": "شەقڵاوە"] ),
        City(name: CityServer.localName(ar: "رانية", en: "Ranya", names: ["ckb": "ڕانیە", "kmr": "ڕانیە"]), country: L("العراق"), lat: 36.2551, lon: 44.8824, tz: "Asia/Baghdad", ar: "رانية", countryAr: "العراق", en: "Ranya", names: ["ckb": "ڕانیە", "kmr": "ڕانیە"] ),
        City(name: CityServer.localName(ar: "قلعة دزة", en: "Qaladiza", names: ["ckb": "قەڵادزێ", "kmr": "قەڵادزێ"]), country: L("العراق"), lat: 36.183, lon: 45.1211, tz: "Asia/Baghdad", ar: "قلعة دزة", countryAr: "العراق", en: "Qaladiza", names: ["ckb": "قەڵادزێ", "kmr": "قەڵادزێ"] ),
        City(name: CityServer.localName(ar: "كلار", en: "Kalar", names: ["ckb": "کەلار", "kmr": "کەلار"]), country: L("العراق"), lat: 34.629, lon: 45.322, tz: "Asia/Baghdad", ar: "كلار", countryAr: "العراق", en: "Kalar", names: ["ckb": "کەلار", "kmr": "کەلار"] ),
        City(name: CityServer.localName(ar: "جمجمال", en: "Chamchamal", names: ["ckb": "چەمچەماڵ", "kmr": "چەمچەماڵ"]), country: L("العراق"), lat: 35.5336, lon: 44.8343, tz: "Asia/Baghdad", ar: "جمجمال", countryAr: "العراق", en: "Chamchamal", names: ["ckb": "چەمچەماڵ", "kmr": "چەمچەماڵ"] ),
        City(name: CityServer.localName(ar: "بردرش", en: "Bardarash", names: ["ckb": "بەردەڕەش", "kmr": "بەردەڕەش"]), country: L("العراق"), lat: 36.5036, lon: 43.5868, tz: "Asia/Baghdad", ar: "بردرش", countryAr: "العراق", en: "Bardarash", names: ["ckb": "بەردەڕەش", "kmr": "بەردەڕەش"] ),
        City(name: CityServer.localName(ar: "بغداد", en: "Baghdad", names: ["ckb": "بەغدا", "kmr": "بەغدا"]), country: L("العراق"), lat: 33.3152, lon: 44.3661, tz: "Asia/Baghdad", ar: "بغداد", countryAr: "العراق", en: "Baghdad", names: ["ckb": "بەغدا", "kmr": "بەغدا"] ),
        City(name: CityServer.localName(ar: "البصرة", en: "Basra", names: ["ckb": "بەسرە", "kmr": "بەسرە"]), country: L("العراق"), lat: 30.5085, lon: 47.7804, tz: "Asia/Baghdad", ar: "البصرة", countryAr: "العراق", en: "Basra", names: ["ckb": "بەسرە", "kmr": "بەسرە"] ),
        City(name: CityServer.localName(ar: "الموصل", en: "Mosul", names: ["ckb": "مووسڵ", "kmr": "مووسڵ"]), country: L("العراق"), lat: 36.3489, lon: 43.1577, tz: "Asia/Baghdad", ar: "الموصل", countryAr: "العراق", en: "Mosul", names: ["ckb": "مووسڵ", "kmr": "مووسڵ"] ),
        City(name: CityServer.localName(ar: "كركوك", en: "Kirkuk", names: ["ckb": "کەرکووک", "kmr": "کەرکووک"]), country: L("العراق"), lat: 35.4681, lon: 44.3922, tz: "Asia/Baghdad", ar: "كركوك", countryAr: "العراق", en: "Kirkuk", names: ["ckb": "کەرکووک", "kmr": "کەرکووک"] ),
        City(name: CityServer.localName(ar: "النجف", en: "Najaf", names: ["ckb": "نەجەف", "kmr": "نەجەف"]), country: L("العراق"), lat: 31.9959, lon: 44.3146, tz: "Asia/Baghdad", ar: "النجف", countryAr: "العراق", en: "Najaf", names: ["ckb": "نەجەف", "kmr": "نەجەف"] ),
        City(name: CityServer.localName(ar: "كربلاء", en: "Karbala", names: ["ckb": "کەربەلا", "kmr": "کەربەلا"]), country: L("العراق"), lat: 32.616, lon: 44.0249, tz: "Asia/Baghdad", ar: "كربلاء", countryAr: "العراق", en: "Karbala", names: ["ckb": "کەربەلا", "kmr": "کەربەلا"] ),
        City(name: CityServer.localName(ar: "الحلة (بابل)", en: "Hillah (Babylon)", names: ["ckb": "حلە (بابل)", "kmr": "حلە (بابل)"]), country: L("العراق"), lat: 32.4637, lon: 44.4196, tz: "Asia/Baghdad", ar: "الحلة (بابل)", countryAr: "العراق", en: "Hillah (Babylon)", names: ["ckb": "حلە (بابل)", "kmr": "حلە (بابل)"] ),
        City(name: CityServer.localName(ar: "الرمادي", en: "Ramadi", names: ["ckb": "ڕەمادی", "kmr": "ڕەمادی"]), country: L("العراق"), lat: 33.4258, lon: 43.2992, tz: "Asia/Baghdad", ar: "الرمادي", countryAr: "العراق", en: "Ramadi", names: ["ckb": "ڕەمادی", "kmr": "ڕەمادی"] ),
        City(name: CityServer.localName(ar: "الفلوجة", en: "Fallujah", names: ["ckb": "فەلووجە", "kmr": "فەلووجە"]), country: L("العراق"), lat: 33.3491, lon: 43.786, tz: "Asia/Baghdad", ar: "الفلوجة", countryAr: "العراق", en: "Fallujah", names: ["ckb": "فەلووجە", "kmr": "فەلووجە"] ),
        City(name: CityServer.localName(ar: "تكريت", en: "Tikrit", names: ["ckb": "تکریت", "kmr": "تکریت"]), country: L("العراق"), lat: 34.6158, lon: 43.6786, tz: "Asia/Baghdad", ar: "تكريت", countryAr: "العراق", en: "Tikrit", names: ["ckb": "تکریت", "kmr": "تکریت"] ),
        City(name: CityServer.localName(ar: "سامراء", en: "Samarra", names: ["ckb": "سامەڕا", "kmr": "سامەڕا"]), country: L("العراق"), lat: 34.1983, lon: 43.8742, tz: "Asia/Baghdad", ar: "سامراء", countryAr: "العراق", en: "Samarra", names: ["ckb": "سامەڕا", "kmr": "سامەڕا"] ),
        City(name: CityServer.localName(ar: "بعقوبة", en: "Baqubah", names: ["ckb": "بەعقووبە", "kmr": "بەعقووبە"]), country: L("العراق"), lat: 33.7486, lon: 44.6436, tz: "Asia/Baghdad", ar: "بعقوبة", countryAr: "العراق", en: "Baqubah", names: ["ckb": "بەعقووبە", "kmr": "بەعقووبە"] ),
        City(name: CityServer.localName(ar: "الكوت", en: "Kut", names: ["ckb": "کووت", "kmr": "کووت"]), country: L("العراق"), lat: 32.5128, lon: 45.8182, tz: "Asia/Baghdad", ar: "الكوت", countryAr: "العراق", en: "Kut", names: ["ckb": "کووت", "kmr": "کووت"] ),
        City(name: CityServer.localName(ar: "الديوانية", en: "Diwaniyah", names: ["ckb": "دیوانیە", "kmr": "دیوانیە"]), country: L("العراق"), lat: 31.9879, lon: 44.9255, tz: "Asia/Baghdad", ar: "الديوانية", countryAr: "العراق", en: "Diwaniyah", names: ["ckb": "دیوانیە", "kmr": "دیوانیە"] ),
        City(name: CityServer.localName(ar: "الناصرية", en: "Nasiriyah", names: ["ckb": "ناسریە", "kmr": "ناسریە"]), country: L("العراق"), lat: 31.0439, lon: 46.2573, tz: "Asia/Baghdad", ar: "الناصرية", countryAr: "العراق", en: "Nasiriyah", names: ["ckb": "ناسریە", "kmr": "ناسریە"] ),
        City(name: CityServer.localName(ar: "العمارة", en: "Amarah", names: ["ckb": "عەمارە", "kmr": "عەمارە"]), country: L("العراق"), lat: 31.8356, lon: 47.1448, tz: "Asia/Baghdad", ar: "العمارة", countryAr: "العراق", en: "Amarah", names: ["ckb": "عەمارە", "kmr": "عەمارە"] ),
        City(name: CityServer.localName(ar: "السماوة", en: "Samawah", names: ["ckb": "سەماوە", "kmr": "سەماوە"]), country: L("العراق"), lat: 31.332, lon: 45.2944, tz: "Asia/Baghdad", ar: "السماوة", countryAr: "العراق", en: "Samawah", names: ["ckb": "سەماوە", "kmr": "سەماوە"] ),
        City(name: CityServer.localName(ar: "تلعفر", en: "Tal Afar", names: ["ckb": "تەلەعفەر", "kmr": "تەلەعفەر"]), country: L("العراق"), lat: 36.3742, lon: 42.4533, tz: "Asia/Baghdad", ar: "تلعفر", countryAr: "العراق", en: "Tal Afar", names: ["ckb": "تەلەعفەر", "kmr": "تەلەعفەر"] ),
        City(name: CityServer.localName(ar: "سنجار", en: "Sinjar", names: ["ckb": "شنگال", "kmr": "شنگال"]), country: L("العراق"), lat: 36.3209, lon: 41.8766, tz: "Asia/Baghdad", ar: "سنجار", countryAr: "العراق", en: "Sinjar", names: ["ckb": "شنگال", "kmr": "شنگال"] ),
        City(name: CityServer.localName(ar: "خانقين", en: "Khanaqin", names: ["ckb": "خانەقین", "kmr": "خانەقین"]), country: L("العراق"), lat: 34.3482, lon: 45.3907, tz: "Asia/Baghdad", ar: "خانقين", countryAr: "العراق", en: "Khanaqin", names: ["ckb": "خانەقین", "kmr": "خانەقین"] ),
        City(name: CityServer.localName(ar: "طوزخورماتو", en: "Tuz Khurmatu", names: ["ckb": "دووزخورماتوو", "kmr": "دووزخورماتوو"]), country: L("العراق"), lat: 34.8881, lon: 44.6326, tz: "Asia/Baghdad", ar: "طوزخورماتو", countryAr: "العراق", en: "Tuz Khurmatu", names: ["ckb": "دووزخورماتوو", "kmr": "دووزخورماتوو"] ),
        City(name: CityServer.localName(ar: "الزبير", en: "Zubayr", names: ["ckb": "زوبێر", "kmr": "زوبێر"]), country: L("العراق"), lat: 30.3921, lon: 47.7018, tz: "Asia/Baghdad", ar: "الزبير", countryAr: "العراق", en: "Zubayr", names: ["ckb": "زوبێر", "kmr": "زوبێر"] ),
        City(name: CityServer.localName(ar: "الفاو", en: "Faw", names: ["ckb": "فاو", "kmr": "فاو"]), country: L("العراق"), lat: 29.9742, lon: 48.4731, tz: "Asia/Baghdad", ar: "الفاو", countryAr: "العراق", en: "Faw", names: ["ckb": "فاو", "kmr": "فاو"] ),
        City(name: CityServer.localName(ar: "القائم", en: "Al-Qaim", names: ["ckb": "قائیم", "kmr": "قائیم"]), country: L("العراق"), lat: 34.3914, lon: 40.9885, tz: "Asia/Baghdad", ar: "القائم", countryAr: "العراق", en: "Al-Qaim", names: ["ckb": "قائیم", "kmr": "قائیم"] ),
        City(name: CityServer.localName(ar: "حديثة", en: "Haditha", names: ["ckb": "حەدیسە", "kmr": "حەدیسە"]), country: L("العراق"), lat: 34.1397, lon: 42.3781, tz: "Asia/Baghdad", ar: "حديثة", countryAr: "العراق", en: "Haditha", names: ["ckb": "حەدیسە", "kmr": "حەدیسە"] ),
        City(name: CityServer.localName(ar: "بيجي", en: "Baiji", names: ["ckb": "بێجی", "kmr": "بێجی"]), country: L("العراق"), lat: 34.9292, lon: 43.4932, tz: "Asia/Baghdad", ar: "بيجي", countryAr: "العراق", en: "Baiji", names: ["ckb": "بێجی", "kmr": "بێجی"] ),
        City(name: CityServer.localName(ar: "الكوفة", en: "Kufa", names: ["ckb": "کووفە", "kmr": "کووفە"]), country: L("العراق"), lat: 32.0297, lon: 44.4031, tz: "Asia/Baghdad", ar: "الكوفة", countryAr: "العراق", en: "Kufa", names: ["ckb": "کووفە", "kmr": "کووفە"] ),
        City(name: LX("القاهرة", "CITY_CAIRO"), country: L("مصر"), lat: 30.0444, lon: 31.2357, tz: "Africa/Cairo"),
        City(name: L("الخرطوم"), country: L("السودان"), lat: 15.5007, lon: 32.5599, tz: "Africa/Khartoum", ar: "الخرطوم", countryAr: "السودان", en: "Khartoum"),
        City(name: L("الرباط"), country: LX("المغرب", "COUNTRY_MOROCCO"), lat: 34.0209, lon: -6.8416, tz: "Africa/Casablanca"),
        City(name: LX("الجزائر", "CITY_ALGIERS"), country: LX("الجزائر", "COUNTRY_ALGERIA"), lat: 36.7538, lon: 3.0588, tz: "Africa/Algiers"),
        City(name: LX("تونس", "CITY_TUNIS"), country: LX("تونس", "COUNTRY_TUNISIA"), lat: 36.8065, lon: 10.1815, tz: "Africa/Tunis"),
        City(name: L("إسطنبول"), country: L("تركيا"), lat: 41.0082, lon: 28.9784, tz: "Europe/Istanbul", ar: "إسطنبول", countryAr: "تركيا", en: "Istanbul"),
        City(name: L("جاكرتا"), country: L("إندونيسيا"), lat: -6.2088, lon: 106.8456, tz: "Asia/Jakarta", ar: "جاكرتا", countryAr: "إندونيسيا", en: "Jakarta"),
        City(name: L("كوالالمبور"), country: L("ماليزيا"), lat: 3.1390, lon: 101.6869, tz: "Asia/Kuala_Lumpur", ar: "كوالالمبور", countryAr: "ماليزيا", en: "Kuala Lumpur"),
        City(name: L("لندن"), country: L("بريطانيا"), lat: 51.5074, lon: -0.1278, tz: "Europe/London", ar: "لندن", countryAr: "بريطانيا", en: "London"),
        City(name: L("نيويورك"), country: L("أمريكا"), lat: 40.7128, lon: -74.0060, tz: "America/New_York", ar: "نيويورك", countryAr: "أمريكا", en: "New York"),
    ] }
}

/// Prayer times for "now" with the saved settings, used by the app and the widgets.
enum PrayerSchedule {
    static func times(for day: Date, location: SavedLocation, method: CalcMethod, madhab: Madhab) -> PrayerTimes? {
        PrayerTimes(date: day, coordinates: location.coordinates, method: method, madhab: madhab, timeZone: location.timeZone)
    }

    /// The next obligatory prayer (or sunrise excluded) after `date`.
    static func next(after date: Date, location: SavedLocation, method: CalcMethod, madhab: Madhab) -> (prayer: Prayer, time: Date)? {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = location.timeZone
        for offset in 0...2 {
            guard let d = cal.date(byAdding: .day, value: offset, to: date),
                  let t = times(for: d, location: location, method: method, madhab: madhab) else { continue }
            for p in Prayer.five where t.time(p) > date { return (p, t.time(p)) }
        }
        return nil
    }

    static func timeString(_ d: Date, tz: TimeZone = .current) -> String {
        let f = DateFormatter()
        f.locale = Lang.locale
        f.timeZone = tz
        f.dateFormat = "h:mm"
        return f.string(from: d)
    }
    static func timeStringAmPm(_ d: Date, tz: TimeZone = .current) -> String {
        let f = DateFormatter()
        f.locale = Lang.locale
        f.timeZone = tz
        f.dateFormat = "h:mm a"
        return f.string(from: d)
    }
}
