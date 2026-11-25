
import SwiftUI

// MARK: - v4.5 «الدول»: share of installs per country (GET /v1/countries → percentages only, top 10 + «أخرى»).
// Hidden unless the dashboard switches show_countries ON. Nothing about this phone is sent; the server answers the same list to everyone.

struct CountryShare: Codable, Equatable {
    let code: String
    let pct: Double
}

final class CountriesModel: ObservableObject {
    static let shared = CountriesModel()
    @Published private(set) var list: [CountryShare] = []
    @Published private(set) var other: Double = 0
    @Published private(set) var loading = false
    @Published private(set) var failed = false
    private var fetchedAt: Date?
    private let cacheKey = "countries.cache"

    init() {
        if let data = UserDefaults.standard.data(forKey: cacheKey), let p = CountriesModel.parse(data) { list = p.list; other = p.other }
    }

    /// Accepts {"ok":true,"countries":[{"code":"SA","pct":45.9},…],"other_pct":3.2}; bad rows are skipped.
    static func parse(_ data: Data) -> (list: [CountryShare], other: Double)? {
        guard let j = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], (j["ok"] as? Bool) == true,
              let arr = j["countries"] as? [[String: Any]] else { return nil }
        var out: [CountryShare] = []
        for r in arr.prefix(30) {
            guard let c = (r["code"] as? String)?.uppercased(), c.range(of: "^[A-Z]{2}$", options: .regularExpression) != nil,
                  let p = (r["pct"] as? NSNumber)?.doubleValue, p >= 0, p <= 100, !out.contains(where: { $0.code == c }) else { continue }
            out.append(CountryShare(code: c, pct: p))
        }
        let o = (j["other_pct"] as? NSNumber)?.doubleValue ?? 0
        return (out, (0...100).contains(o) ? o : 0)
    }

    func refresh(force: Bool = false) {
        if SafeMode.active || loading { return }
        if !force, let f = fetchedAt, Date().timeIntervalSince(f) < 300 { return }
        guard let url = URL(string: Backend.base + "/v1/countries") else { return }
        loading = true
        failed = false
        Backend.session.dataTask(with: url) { [weak self] data, resp, _ in
            let ok = (resp as? HTTPURLResponse)?.statusCode == 200
            let p = ok ? data.flatMap(CountriesModel.parse) : nil
            DispatchQueue.main.async {
                guard let self else { return }
                self.loading = false
                if let p, let data {
                    self.list = p.list; self.other = p.other; self.fetchedAt = Date()
                    UserDefaults.standard.set(data, forKey: self.cacheKey)
                } else {
                    self.failed = true
                }
            }
        }.resume()
    }

    static func flag(_ code: String) -> String {
        var s = ""
        for u in code.unicodeScalars { if let f = Unicode.Scalar(0x1F1E6 + u.value - 65) { s.unicodeScalars.append(f) } }
        return s
    }
    static func name(_ code: String) -> String { Lang.locale.localizedString(forRegionCode: code) ?? code }
    static func percent(_ p: Double) -> String {
        let f = NumberFormatter()
        f.numberStyle = .percent
        f.locale = Lang.locale
        f.maximumFractionDigits = p < 10 ? 1 : 0
        f.minimumFractionDigits = 0
        return f.string(from: NSNumber(value: p / 100)) ?? "\(p)%"
    }
}

struct CountriesView: View {
    @ObservedObject private var m = CountriesModel.shared
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .amal)
            ScrollView {
                VStack(spacing: 12) {
                    HStack(spacing: 12) {
                        Image(systemName: "globe.europe.africa.fill")
                            .font(.system(size: 22, weight: .semibold)).foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                            .background(Color.blue.gradient, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        Text(L("أكثر الدول استخداماً للتطبيق")).font(.system(size: 17, weight: .bold))
                        Spacer(minLength: 0)
                    }
                    .padding(16).glassCard(24)

                    if !m.list.isEmpty {
                        let maxP = max(m.list.map(\.pct).max() ?? 1, m.other, 1)
                        VStack(spacing: 14) {
                            ForEach(m.list, id: \.code) { c in
                                row(CountriesModel.flag(c.code), CountriesModel.name(c.code), c.pct, maxP, accent)
                            }
                            if m.other > 0 { row("🌐", L("أخرى"), m.other, maxP, accent.opacity(0.6)) }
                        }
                        .padding(16).glassCard(24)
                        Text(L("النسب تقريبية، من التثبيتات حسب دولة الاتصال."))
                            .font(.caption).opacity(0.6).multilineTextAlignment(.center)
                    } else if m.loading {
                        ProgressView().padding(30)
                    } else if m.failed {
                        VStack(spacing: 10) {
                            Text(L("تعذّر التحميل، تحقق من الاتصال")).font(.subheadline.weight(.semibold))
                            Button(L("إعادة المحاولة")) { m.refresh(force: true) }.buttonStyle(.bordered)
                        }
                        .padding(20).frame(maxWidth: .infinity).glassCard(24)
                    } else {
                        Text(L("لا توجد بيانات بعد")).font(.subheadline.weight(.semibold))
                            .padding(20).frame(maxWidth: .infinity).glassCard(24)
                    }
                }
                .foregroundStyle(fg)
                .padding(18)
            }
            .refreshable { m.refresh(force: true) }
        }
        .navigationTitle(L("الدول"))
        .onAppear { m.refresh() }
    }

    private func row(_ flag: String, _ name: String, _ pct: Double, _ maxP: Double, _ color: Color) -> some View {
        HStack(spacing: 12) {
            Text(verbatim: flag).font(.system(size: 28))
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(verbatim: name).font(.system(size: 15, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.8)
                    Spacer(minLength: 8)
                    Text(verbatim: CountriesModel.percent(pct)).font(.system(size: 15, weight: .bold)).monospacedDigit()
                }
                GeometryReader { g in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Color.primary.opacity(0.10))
                        Capsule().fill(color).frame(width: max(6, g.size.width * CGFloat(pct / maxP)))
                    }
                }
                .frame(height: 7)
            }
        }
    }
}
