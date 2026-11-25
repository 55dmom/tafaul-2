
import Foundation

enum Category: String, CaseIterable, Identifiable, Codable {
    // v3.3: the motivational categories (تفاؤل/نجاح/ثقة) were removed; verses of classical poetry took their place.
    case hikma, sabr, amal, akhlaq, adhkar
    var id: String { rawValue }
    var title: String {
        switch self {
        case .hikma: return L("حكمة")
        case .sabr: return L("صبر")
        case .amal: return L("أمل")
        case .akhlaq: return L("أخلاق")
        case .adhkar: return L("أذكار")
        }
    }
    var symbol: String {
        switch self {
        case .hikma: return "lightbulb.fill"
        case .sabr: return "mountain.2.fill"
        case .amal: return "sunrise.fill"
        case .akhlaq: return "heart.fill"
        case .adhkar: return "moon.stars.fill"
        }
    }
    static let poetry: [Category] = [.hikma, .sabr, .amal, .akhlaq]
}

enum Kind: Int { case phrase, dhikr, dua, hadith, verse }

struct Phrase: Identifiable, Hashable {
    let id: Int
    let text: String
    let category: Category
    let kind: Kind
    let source: String?      // religious: short reference · verse: the poet

    /// Letters only (tashkeel and punctuation not counted) — used to pick phrases that fit a widget.
    var plainLength: Int {
        text.unicodeScalars.filter { s in
            !(0x064B...0x0652).contains(s.value) && s.value != 0x0670 && s.value != 0x0640
        }.count
    }

    var prefix: String? { kind == .hadith ? "قال رسول الله ﷺ:" : nil }

    static func byID(_ id: Int) -> Phrase? { all.first { $0.id == id } }

    /// `includeDisputed` is true only inside the app (where the ⓘ sheet shows the differing gradings);
    /// widgets, notifications and suggestions never show an item whose authenticity graders differ on.
    static func pool(_ cats: Set<Category>, maxLength: Int = .max, includeDisputed: Bool = false) -> [Phrase] {
        let ok: (Phrase) -> Bool = { includeDisputed || !$0.disputed }
        let p = all.filter { cats.contains($0.category) && $0.plainLength <= maxLength && ok($0) }
        return p.isEmpty ? all.filter { $0.plainLength <= maxLength && ok($0) } : p
    }

    /// v3.2: graders differ on these (sahih per some, weak/ma'lul per others) — see Tafaul_v3.2_Report.pdf.
    /// v3.3: the five items graders differed on (1016, 1020, 1028, 1029, 1034) were removed — sahih only.
    static let disputedIDs: Set<Int> = []
    var disputed: Bool { Phrase.disputedIDs.contains(id) }

    /// What the text is, so a motivational line never looks like a verse or a hadith.
    var typeTitle: String {
        switch kind {
        case .phrase: return L("عبارة تحفيزية")
        case .dhikr: return L("ذكر")
        case .dua: return L("دعاء")
        case .hadith: return L("حديث نبوي")
        case .verse: return L("بيت شعر")
        }
    }
    /// One short line: «ذكر · مسلم ٢٦٩٢» (religious) or «عبارة تحفيزية» (motivational).
    var sourceLine: String {
        if kind == .verse { return (source ?? "") + (Phrase.attributedOnly.contains(id) ? L(" (يُنسب إليه)") : "") }
        guard let s = source, kind != .phrase else { return typeTitle }
        return typeTitle + " · " + s
    }
}

/// Small deterministic RNG so a timeline is stable for the window it was built for.
struct SplitMix64: RandomNumberGenerator {
    var state: UInt64
    init(seed: UInt64) { state = seed }
    mutating func next() -> UInt64 {
        state &+= 0x9E3779B97F4A7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58476D1CE4E5B9
        z = (z ^ (z >> 27)) &* 0x94D049BB133111EB
        return z ^ (z >> 31)
    }
}

enum Rotation {
    /// `count` phrases with no repeats until the pool is exhausted.
    static func sequence(_ pool: [Phrase], count: Int, seed: UInt64) -> [Phrase] {
        guard !pool.isEmpty else { return [] }
        var rng = SplitMix64(seed: seed)
        var out: [Phrase] = []
        var bag: [Phrase] = []
        while out.count < count {
            if bag.isEmpty {
                bag = pool.shuffled(using: &rng)
                if let last = out.last, bag.count > 1, bag[0].id == last.id { bag.swapAt(0, 1) }
            }
            out.append(bag.removeFirst())
        }
        return out
    }
}
