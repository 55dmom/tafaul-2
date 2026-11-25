
import WidgetKit
import SwiftUI

struct PhraseEntry: TimelineEntry {
    let date: Date
    let phrase: Phrase
    var font: AppFont = .system
}

struct PhraseProvider: TimelineProvider {
    let categories: Set<Category>
    /// nil = follow the app's choice (when an App Group is shared), else `fallback`
    var fixedFont: AppFont? = nil
    var fallback: AppFont = .system

    private var font: AppFont {
        if let f = fixedFont { return f }
        if SharedSettings.hasShared("font") { return SharedSettings.font }
        return fallback
    }

    /// How often the phrase changes. The whole day is handed to iOS in advance,
    /// so each time the screen wakes it shows the phrase for that moment.
    static let step: TimeInterval = 120          // every 2 minutes
    static let entries = 240                      // 8 hours

    static func maxLength(_ family: WidgetFamily) -> Int {
        switch family {
        case .accessoryInline: return 26
        case .accessoryRectangular: return 66
        case .accessoryCircular: return 12
        case .systemSmall: return 72
        default: return 110
        }
    }

    func placeholder(in context: Context) -> PhraseEntry {
        PhraseEntry(date: Date(), phrase: Phrase.pool(categories, maxLength: Self.maxLength(context.family)).first ?? Phrase.all[0], font: font)
    }

    func getSnapshot(in context: Context, completion: @escaping (PhraseEntry) -> Void) {
        let pool = Phrase.pool(categories, maxLength: Self.maxLength(context.family))
        completion(PhraseEntry(date: Date(), phrase: pool.randomElement() ?? Phrase.all[0], font: font))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<PhraseEntry>) -> Void) {
        let pool = Phrase.pool(categories, maxLength: Self.maxLength(context.family))
        let now = Date()
        let start = Date(timeIntervalSince1970: floor(now.timeIntervalSince1970 / 60) * 60)
        let seed = UInt64(start.timeIntervalSince1970) &+ UInt64(categories.map { $0.rawValue.hashValue }.reduce(0, ^).magnitude)
        let seq = Rotation.sequence(pool, count: Self.entries, seed: seed)
        let f = font
        let entries = seq.enumerated().map { i, p in
            PhraseEntry(date: start.addingTimeInterval(Double(i) * Self.step), phrase: p, font: f)
        }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct PhraseWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: PhraseEntry

    var body: some View {
        content
            .environment(\.layoutDirection, Lang.direction)
            .widgetURL(URL(string: "tafaul://phrase/\(entry.phrase.id)"))
    }

    @ViewBuilder private var content: some View {
        switch family {
        case .accessoryInline:
            Text(entry.phrase.text)
                .font(entry.font == .system ? nil : entry.font.font(15, bold: false))
                .widgetBackground16 { Color.clear }
        case .accessoryRectangular:
            let showSrc = entry.phrase.kind != .phrase && entry.phrase.source != nil && entry.phrase.plainLength <= 44
            VStack(spacing: 1) {
                Text(entry.phrase.text)
                    .font(entry.font == .system ? .system(size: 16, weight: .semibold) : entry.font.font(16, bold: true))
                    .multilineTextAlignment(.center)
                    .lineLimit(showSrc ? 2 : 3)
                    .minimumScaleFactor(0.55)
                if showSrc, let s = entry.phrase.source {
                    Text(verbatim: s).font(.system(size: 10, weight: .medium)).opacity(0.75).lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .widgetAccentable()
            .widgetBackground16 { Color.clear }
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                Image(systemName: entry.phrase.category.symbol).font(.title3)
            }
            .widgetBackground16 { Color.clear }
        default:
            homeView
                .widgetBackground16 {
                    SharedSettings.hasShared("palette") ? SharedSettings.palette.gradient(dark: true, category: entry.phrase.category) : entry.phrase.category.gradient
                }
        }
    }

    private var homeView: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 4) {
                Image(systemName: entry.phrase.category.symbol)
                Text(entry.phrase.category.title)
                Spacer(minLength: 0)
                Text(Hijri.string(entry.date, year: false))
            }
            .font(.system(size: 11, weight: .semibold))
            .foregroundStyle(.white.opacity(0.85))

            Spacer(minLength: 0)
            if let pre = entry.phrase.prefix {
                Text(pre).font(.system(size: 10, weight: .medium)).foregroundStyle(.white.opacity(0.8))
            }
            Text(entry.phrase.text)
                .font(entry.font.font(family == .systemSmall ? 17 : 20))
                .foregroundStyle(.white)
                .multilineTextAlignment(.leading)
                .minimumScaleFactor(0.5)
                .frame(maxWidth: .infinity, alignment: .leading)
            Spacer(minLength: 0)
            if entry.phrase.kind != .phrase, entry.phrase.source != nil {
                Text(verbatim: entry.phrase.sourceLine).font(.system(size: 10, weight: .medium)).foregroundStyle(.white.opacity(0.8)).lineLimit(1)
            }
        }
    }
}

private let families: [WidgetFamily] = [.accessoryRectangular, .accessoryInline, .systemSmall, .systemMedium]
private let allCats = Set(Category.allCases)

private func config(kind: String, name: String, desc: String, provider: PhraseProvider) -> some WidgetConfiguration {
    StaticConfiguration(kind: kind, provider: provider) { e in PhraseWidgetView(entry: e) }
        .configurationDisplayName(name)
        .description(desc)
        .supportedFamilies(families)
}

struct MixedWidget: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulMixed", name: L("تفاؤل · منوّع"), desc: L("أبيات شعر وأذكار، تتغيّر كل دقيقتين."),
               provider: PhraseProvider(categories: allCats))
    }
}

struct AdhkarWidget: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulAdhkar", name: L("أذكار"), desc: L("أذكار وأدعية ثابتة، تتغيّر كل دقيقتين."),
               provider: PhraseProvider(categories: [.adhkar], fallback: .amiri))
    }
}

struct MotivationWidget: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulMotivation", name: L("أبيات شعر"), desc: L("أبيات من عيون الشعر العربي القديم (حكمة، صبر، أمل، أخلاق)، كل بيت باسم شاعره."),
               provider: PhraseProvider(categories: Set(Category.poetry), fallback: .amiri))
    }
}

/// One widget kind per bundled font, so the Lock Screen font can be chosen
/// even when the installing signer gives the app and the widget no shared App Group.
struct FontWidgetAmiri: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulFontAmiri", name: L("منوّع · خط أميري"), desc: L("أبيات وأذكار بخط أميري."),
               provider: PhraseProvider(categories: allCats, fixedFont: .amiri))
    }
}
struct FontWidgetTajawal: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulFontTajawal", name: L("منوّع · خط تجوال"), desc: L("أبيات وأذكار بخط تجوال."),
               provider: PhraseProvider(categories: allCats, fixedFont: .tajawal))
    }
}
struct FontWidgetRuqaa: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulFontRuqaa", name: L("منوّع · خط الرقعة"), desc: L("أبيات وأذكار بخط الرقعة."),
               provider: PhraseProvider(categories: allCats, fixedFont: .ruqaa))
    }
}
struct FontWidgetKufi: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulFontKufi", name: L("منوّع · خط كوفي"), desc: L("أبيات وأذكار بخط كوفي."),
               provider: PhraseProvider(categories: allCats, fixedFont: .kufi))
    }
}
struct FontWidgetLalezar: Widget {
    var body: some WidgetConfiguration {
        config(kind: "TafaulFontLalezar", name: L("منوّع · خط لالزار"), desc: L("أبيات وأذكار بخط لالزار."),
               provider: PhraseProvider(categories: allCats, fixedFont: .lalezar))
    }
}

@main
struct TafaulWidgets: WidgetBundle {
    var body: some Widget {
        MixedWidget()
        AdhkarWidget()
        MotivationWidget()
        FontWidgetAmiri()
        FontWidgetTajawal()
        FontWidgetRuqaa()
        FontWidgetKufi()
        FontWidgetLalezar()
        NextPrayerWidget()
        PhrasePrayerWidget()
        HijriWidget()
        OccasionWidget()
        CustomWidget()
        LockPrayerWidget()       // v3.7
        LockDhikrWidget()
        MoonLockWidget()         // v3.10 b20
        QuitCounterWidget()
        DhikrDayWidget()         // v3.10 b21
        NextPrevWidget()         // v4.7 «القادم والماضي» (غروب + lock screen)
        NextPrevDawnWidget()
        NextPrevDesertWidget()
        NextPrevNightWidget()
        NextPrevMintWidget()
        NextPrevAppWidget()
        AsmaDayWidget()          // v4.9.9 b48 «اسم اليوم»
        TsbTapWidget()           // v5.0 b49 «ودجت التسبيح» (interactive on iOS 17+)
    }
}
