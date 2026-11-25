import Foundation

// v5.3 (b42): prayer cities from the server (<api>/prayer/cities.json, editable in the panel «مدن مواقيت الصلاة»), merged with the built-in
// list and cached on the phone for offline use. Entry: {name_ar, name_en, country_ar, country_en, lat, lon, tz, names?{code: name}, disabled?}.
// Foundation only (this folder is shared with the widget).

enum CityServer {
    static let url = URL(string: "https://tafaul-api.sites.tab.bot/prayer/cities.json")!
    static var file: URL {
        let d = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d.appendingPathComponent("prayer_cities.json")
    }
    private static var cache: [City]? = nil
    private static var fetchedAt: Date = .distantPast
    static let changed = Notification.Name("tafaul.cities.changed")

    static func localName(ar: String, en: String, names: [String: String]) -> String {
        if Lang.isArabic { return ar }
        if let n = names[Lang.current.rawValue], !n.isEmpty { return n }
        let t = L(ar)
        if t != ar && t != Lang.latinDigits(ar) { return t }
        return en.isEmpty ? t : en
    }
    static func parse(_ data: Data) -> [City] {
        guard let o = try? JSONSerialization.jsonObject(with: data) else { return [] }
        let arr: [[String: Any]] = (o as? [String: Any])?["cities"] as? [[String: Any]] ?? (o as? [[String: Any]]) ?? []
        return arr.compactMap { c in
            if (c["disabled"] as? Bool) == true { return nil }
            let ar = ((c["name_ar"] as? String) ?? "").trimmingCharacters(in: .whitespaces)
            guard !ar.isEmpty, let lat = (c["lat"] as? NSNumber)?.doubleValue, let lon = (c["lon"] as? NSNumber)?.doubleValue,
                  (-90...90).contains(lat), (-180...180).contains(lon) else { return nil }
            let tz0 = ((c["tz"] as? String) ?? "").trimmingCharacters(in: .whitespaces)
            let tz = TimeZone(identifier: tz0) != nil ? tz0 : "UTC"
            let en = (c["name_en"] as? String) ?? "", car = (c["country_ar"] as? String) ?? "", cen = (c["country_en"] as? String) ?? ""
            let names = (c["names"] as? [String: String]) ?? [:]
            return City(name: localName(ar: ar, en: en, names: names), country: car.isEmpty ? "" : localName(ar: car, en: cen, names: [:]),
                        lat: lat, lon: lon, tz: tz, ar: ar, countryAr: car, en: en, names: names)
        }
    }
    static func km(_ a: Double, _ b: Double, _ c: Double, _ d: Double) -> Double {
        let r = 6371.0, p1 = a * .pi / 180, p2 = c * .pi / 180, dp = p2 - p1, dl = (d - b) * .pi / 180
        let h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * asin(min(1, max(0, h)).squareRoot())
    }
    /// Built-in first, then server cities that aren't there yet (same Arabic name or within 3 km).
    static func merge(_ builtIn: [City], _ server: [City]) -> [City] {
        var out = builtIn
        for c in server where !out.contains(where: { ($0.ar.isEmpty ? $0.name : $0.ar) == c.ar || km($0.lat, $0.lon, c.lat, c.lon) < 3 }) { out.append(c) }
        return out
    }
    static func cached() -> [City] {
        if let c = cache { return c }
        let c = (try? Data(contentsOf: file)).map(parse) ?? []
        cache = c; return c
    }
    static func merged() -> [City] { merge(City.builtIn, cached()) }
    /// Fetch (≤ every 6 h), in the background; the cached copy stays when offline.
    static func refresh(force: Bool = false) {
        if !force && Date().timeIntervalSince(fetchedAt) < 6 * 3600 { return }
        fetchedAt = Date()
        var req = URLRequest(url: url); req.timeoutInterval = 8; req.cachePolicy = .reloadIgnoringLocalCacheData
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            guard let data, (resp as? HTTPURLResponse)?.statusCode == 200,
                  let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any], o["cities"] != nil else { return }
            try? data.write(to: file, options: .atomic)
            let list = parse(data)
            DispatchQueue.main.async { cache = list; NotificationCenter.default.post(name: changed, object: nil) }
        }.resume()
    }
    private static func plain(_ s: String) -> String {
        var out = ""
        for u in s.unicodeScalars {
            let v = u.value
            if (0x064B...0x065F).contains(v) || v == 0x0670 || v == 0x0640 { continue }
            switch v { case 0x0622, 0x0623, 0x0625, 0x0671: out += "ا"; case 0x0649: out += "ي"; case 0x0629: out += "ه"; default: out.unicodeScalars.append(u) }
        }
        return out
    }
    /// Arabic (letters only, with or without «ال»), English, and the UI-language name.
    static func matches(_ c: City, _ q0: String) -> Bool {
        let q = q0.trimmingCharacters(in: .whitespaces)
        if q.isEmpty { return true }
        var qa = plain(q); if qa.hasPrefix("ال") { qa = String(qa.dropFirst(2)) }
        if !qa.isEmpty, ([c.ar, c.countryAr, c.name, c.country] + Array(c.names.values)).contains(where: { plain($0).contains(qa) }) { return true }
        let ql = q.lowercased().replacingOccurrences(of: "'", with: "").replacingOccurrences(of: "-", with: " ")
        return ([c.en, c.name, c.country] + Array(c.names.values)).contains { $0.lowercased().replacingOccurrences(of: "'", with: "").replacingOccurrences(of: "-", with: " ").contains(ql) }
    }
    static func search(_ q: String) -> [City] { merged().filter { matches($0, q) } }
    static func nearest(lat: Double, lon: Double, maxKm: Double = 50) -> City? {
        guard let c = merged().min(by: { km(lat, lon, $0.lat, $0.lon) < km(lat, lon, $1.lat, $1.lon) }), km(lat, lon, c.lat, c.lon) <= maxKm else { return nil }
        return c
    }
    static func coordName(lat: Double, lon: Double) -> String { String(format: "%.2f°, %.2f°", lat, lon) }
    /// The name to show for a stored location name: a city's name in any form → the UI language.
    static func label(_ name: String) -> String {
        if let c = merged().first(where: { $0.ar == name || $0.name == name || $0.en == name }) { return c.name }
        return L(name)
    }
}

extension City {
    static var all: [City] { CityServer.merged() }
}
