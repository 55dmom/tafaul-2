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
    /// Built-in + server cities first (the familiar list), then the embedded world database.
    /// Empty query shows only the familiar list so the picker never renders tens of thousands of rows.
    static func search(_ q: String) -> [City] {
        let base = merged().filter { matches($0, q) }
        if q.trimmingCharacters(in: .whitespaces).isEmpty { return base }
        var seen = Set(base.map { "\(Int($0.lat * 100)),\(Int($0.lon * 100))" })
        var out = base
        for c in CityDB.search(q) where seen.insert("\(Int(c.lat * 100)),\(Int(c.lon * 100))").inserted {
            out.append(c)
            if out.count >= 120 { break }
        }
        return out
    }
    static func nearest(lat: Double, lon: Double, maxKm: Double = 50) -> City? {
        let pool = merged() + CityDB.all()
        guard let c = pool.min(by: { km(lat, lon, $0.lat, $0.lon) < km(lat, lon, $1.lat, $1.lon) }), km(lat, lon, c.lat, c.lon) <= maxKm else { return nil }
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

// MARK: - v5.3.0 b72: embedded world cities database (GeoNames, CC BY 4.0 — geonames.org).
// 35,832 cities in 245 countries / 364 time zones: every city ≥15,000 people or a capital /
// first-order seat worldwide, plus every ≥1,000-person town in Yemen, Iraq and Saudi Arabia.
// File: cities.tsv in the app bundle (time-zone table, then name / Arabic name / lat / lon /
// country code / tz index). Loaded lazily once; the widget (no file) simply has none.
enum CityDB {
    private static var cache: [City]? = nil
    private static var keys: [String] = []        // normalized search text per city
    private static let lock = NSLock()

    static func all() -> [City] {
        lock.lock(); defer { lock.unlock() }
        if let c = cache { return c }
        var out: [City] = []
        var ks: [String] = []
        let base = Lang.isExtension ? Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent() : Bundle.main.bundleURL
        if let text = try? String(contentsOf: base.appendingPathComponent("cities.tsv"), encoding: .utf8) {
            let parts = text.components(separatedBy: "\n@@\n")
            if parts.count == 2 {
                let tzs = parts[0].components(separatedBy: "\n")
                let loc = Lang.locale
                var countryCache: [String: String] = [:]
                for line in parts[1].components(separatedBy: "\n") {
                    let f = line.components(separatedBy: "\t")
                    guard f.count == 6, let lat = Double(f[2]), let lon = Double(f[3]),
                          let ti = Int(f[5]), tzs.indices.contains(ti) else { continue }
                    let en = f[0], ar = f[1], cc = f[4]
                    let country = countryCache[cc] ?? {
                        let s = loc.localizedString(forRegionCode: cc) ?? cc
                        countryCache[cc] = s; return s
                    }()
                    let name = (Lang.isArabic && !ar.isEmpty) ? ar : en
                    out.append(City(name: name, country: country, lat: lat, lon: lon, tz: tzs[ti],
                                    ar: ar, countryAr: "", en: en, names: [:]))
                    ks.append((en + " " + ar + " " + country).lowercased())
                }
            }
        }
        cache = out; keys = ks
        return out
    }

    /// Fast substring search over precomputed keys (Arabic letters normalized like CityServer).
    static func search(_ q0: String, limit: Int = 100) -> [City] {
        let q = q0.trimmingCharacters(in: .whitespaces).lowercased()
        guard q.count >= 2 else { return [] }
        let cities = all()
        var hits: [(Int, City)] = []
        for (i, k) in keys.enumerated() where k.contains(q) {
            hits.append((k.hasPrefix(q) ? 0 : 1, cities[i]))
            if hits.count >= limit * 4 { break }
        }
        return hits.sorted { $0.0 < $1.0 }.prefix(limit).map(\.1)
    }
}
