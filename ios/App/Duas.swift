
import SwiftUI
import UIKit

/// Letters only, for searching text with tashkeel.
func plainArabic(_ s: String) -> String {
    var out = String.UnicodeScalarView()
    for u in s.unicodeScalars {
        switch u.value {
        case 0x064B...0x065F, 0x0670, 0x06D6...0x06ED, 0x0640: continue
        case 0x0622, 0x0623, 0x0625, 0x0671: out.append("ا")
        case 0x0649: out.append("ي")
        case 0x0629: out.append("ه")
        default: out.append(u)
        }
    }
    return String(out)
}

final class DuaFilter: ObservableObject {
    @Published var q = ""
    @Published var cat: String? = nil      // "★" = favourites
}

struct DuasView: View {
    var asTab = false
    @EnvironmentObject var a: AdhkarStore
    @EnvironmentObject var store: Store
    @StateObject private var f = DuaFilter()
    @StateObject private var shared = Box<ShareItem?>(nil)
    @StateObject private var shareD = Box<ShareDhikr?>(nil)     // v3.10 b21
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let cats = a.duas.reduce(into: [String]()) { r, x in let c = x.category ?? L("أدعية"); if !r.contains(c) { r.append(c) } }
        let q = plainArabic(f.q.trimmingCharacters(in: .whitespaces))
        let list = a.duas.filter { x in
            (f.cat == nil || (f.cat == "★" ? a.isFav(x.id) : (x.category ?? L("أدعية")) == f.cat))
                && (q.isEmpty || plainArabic(x.text + " " + (x.title ?? "") + " " + (x.category ?? "")).contains(q))
        }
        NavigationStack {
            List {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        chip(L("الكل"), nil)
                        chip(L("⭐ المفضلة"), "★")
                        ForEach(cats, id: \.self) { chip(L($0), $0) }
                    }
                    .padding(.vertical, 4)
                }
                .listRowBackground(Color.clear)
                if list.isEmpty {
                    Text(f.cat == "★" ? L("اضغط ☆ على أي دعاء لحفظه هنا") : L("ما فيه نتائج")).foregroundStyle(.secondary)
                }
                ForEach(cats.filter { c in list.contains { ($0.category ?? L("أدعية")) == c } }, id: \.self) { c in
                    Section(header: ThemedHeader(L(c), symbol: "hands.sparkles.fill")) {
                        ForEach(list.filter { ($0.category ?? L("أدعية")) == c }) { x in DuaRow(x: x) { shareD.v = ShareDhikr(x: x, text: x.text, trKey: x.id) } }
                    }
                }
            }
            .searchable(text: $f.q, prompt: L("ابحث في الأدعية"))
            .navigationTitle(L("دعائي"))
            .toolbar {
                if !asTab { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { dismiss() } } }
                ToolbarItem(placement: .primaryAction) {        // v3.10 b21: text size
                    Menu { TextSizeMenuItems() } label: { Image(systemName: "textformat.size") }
                        .accessibilityLabel(L("حجم النص"))
                }
            }
        }
        .environment(\.layoutDirection, Lang.direction)
        .sheet(item: $shared.v) { ShareHubSheet(items: $0.items) }
        .sheet(item: $shareD.v) { DhikrShareSheet(item: $0) }
    }

    private func shareImage(_ p: Phrase) { if let img = ShareCard.render(p) { shared.v = ShareItem(items: [img]) } }

    private func chip(_ t: String, _ v: String?) -> some View {
        Button { withAnimation { f.cat = v } } label: {
            Text(t).font(.system(size: 14, weight: .semibold)).padding(.horizontal, 12).frame(height: 34)
                .foregroundStyle(f.cat == v ? Color.white : Color.primary)
                .background(f.cat == v ? Color.accentColor : Color.primary.opacity(0.08), in: Capsule())
        }
        .buttonStyle(.plain)
    }
}

struct DuaRow: View {
    let x: Dhikr
    var onShare: () -> Void
    @EnvironmentObject var a: AdhkarStore
    @EnvironmentObject var store: Store
    @AppStorage(TextScale.key) private var scale: Double = 1.0       // v3.10 b21
    var body: some View {
        let k = CGFloat(TextScale.clamp(scale))
        VStack(alignment: .leading, spacing: 8) {
            if let t = x.title, !t.isEmpty { Text(t).font(.caption.weight(.bold)).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading).arabicText() }
            Text(x.text)
                .font(x.kind == "quran" ? .custom("AmiriQuran-Regular", size: 21 * k, relativeTo: .body) : store.font.font(19 * k, bold: false, scalable: true))
                .lineSpacing(x.kind == "quran" ? 10 * k : 7 * k)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
                .arabicText()
            if x.kind == "quran" { QuranMeaningView(id: x.id) } else { TranslationBlock(key: x.id, size: 14) }
            HStack(spacing: 14) {
                if x.count > 1 { Text(verbatim: L("{0} مرات", x.count.ar)).font(.caption.weight(.semibold)).foregroundStyle(.secondary) }
                Spacer()
                Button { a.toggleFav(x.id) } label: {
                    Image(systemName: a.isFav(x.id) ? "star.fill" : "star").foregroundStyle(a.isFav(x.id) ? Color.yellow : Color.secondary)
                }
                .buttonStyle(.borderless)
                Button(action: onShare) { Image(systemName: "square.and.arrow.up") }
                    .buttonStyle(.borderless)
            }
            HStack(spacing: 6) {
                SourceChip(line: x.sourceLine, disputed: x.disputed, label: x.disputedLabel).foregroundStyle(.secondary)
                InfoButton { x.detail }
            }
        }
        .padding(.vertical, 4)
        .contextMenu {
            Button { UIPasteboard.general.string = x.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
        }
    }
}

extension Dhikr {
    /// For the share-as-image card (text only, exactly as in the verified file).
    var asPhrase: Phrase { Phrase(id: 0, text: text, category: .adhkar, kind: (kind == "dua" || isQuran) ? .dua : .dhikr, source: ref.map { isQuran ? "سورة " + $0 : $0 }) }
}

// MARK: - اقتراح: a random dua / dhikr / tasbeeh from the app's verified content only

struct Suggestion: Identifiable {
    let id: String
    let text: String
    let label: String
    var count = 1
    var tasbeeh: Int? = nil
    var phraseID: Int? = nil
    var dhikrID: String? = nil
    var quran = false
    var ref: String? = nil
}

enum Suggest {
    static func pool(_ a: AdhkarStore) -> [Suggestion] {
        var out: [Suggestion] = []
        for (i, t) in Tasbeeh.adhkar.enumerated() {
            out.append(Suggestion(id: "t\(i)", text: t, label: L("تسبيح"), tasbeeh: i, phraseID: Phrase.all.first { $0.text == t }?.id, ref: Tasbeeh.refs[i]))
        }
        for p in Phrase.all where p.category == .adhkar && (p.kind == .dhikr || p.kind == .dua) && !p.disputed {
            out.append(Suggestion(id: "p\(p.id)", text: p.text, label: p.kind == .dua ? L("دعاء") : L("ذكر"), phraseID: p.id, ref: p.source))
        }
        for x in a.all + a.duas where (x.kind == "dhikr" || x.kind == "dua") && !x.disputed {
            out.append(Suggestion(id: "d" + x.id, text: x.text, label: x.kind == "dua" ? L("دعاء") : L("ذكر"), count: x.count, dhikrID: x.id, ref: x.ref))
        }
        return out
    }
}

final class SuggestState: ObservableObject {
    @Published var cur: Suggestion?
    var pool: [Suggestion] = []
    func next(_ a: AdhkarStore) {
        if pool.isEmpty { pool = Suggest.pool(a) }
        var n = pool.randomElement()
        if pool.count > 1 { while n?.id == cur?.id { n = pool.randomElement() } }
        withAnimation(.spring(duration: 0.4)) { cur = n }
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }
}

struct SuggestView: View {
    @EnvironmentObject var a: AdhkarStore
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var tasbeeh: Tasbeeh
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme
    @StateObject private var s = SuggestState()
    @StateObject private var shared = Box<ShareItem?>(nil)

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .adhkar)
            VStack(spacing: 18) {
                ThemedLabel(L("اقتراح"), symbol: "sparkles").font(.headline).padding(.top, 22)
                Spacer(minLength: 0)
                if let c = s.cur {
                    VStack(spacing: 14) {
                        Text(c.label).font(.system(size: 13, weight: .bold)).padding(.horizontal, 12).padding(.vertical, 5).glassCapsule(interactive: false)
                        Text(c.text).font(store.font.font(c.text.count > 120 ? 20 : 26)).multilineTextAlignment(.center)
                            .lineSpacing(8).minimumScaleFactor(0.5)
                            .id(c.id).transition(.opacity.combined(with: .scale(scale: 0.96)))
                        if c.count > 1 { Text(verbatim: L("التكرار: {0} مرات", c.count.ar)).font(.subheadline.weight(.semibold)).opacity(0.75) }
                        if let r = c.ref {
                            HStack(spacing: 4) {
                                Text(verbatim: r).font(.caption.weight(.semibold)).opacity(0.75)
                                InfoButton { detail(c) }
                            }
                        }
                    }
                    .padding(22).frame(maxWidth: .infinity).glassCard(30)
                }
                Spacer(minLength: 0)
                GlassGroup(spacing: 12) {
                    HStack(spacing: 12) {
                        Button { s.next(a) } label: {
                            Label(L("اقتراح آخر"), systemImage: "arrow.triangle.2.circlepath").font(.system(size: 17, weight: .bold))
                                .frame(maxWidth: .infinity).frame(height: 54)
                                .foregroundStyle(dark ? Color.black : Color.white)
                                .background(accent, in: Capsule()).glassCapsule(tint: accent)
                        }
                        .buttonStyle(.plain)
                        if let c = s.cur, c.phraseID != nil || c.dhikrID != nil {
                            let on = fav(c)
                            Button { toggleFav(c) } label: {
                                Image(systemName: on ? "star.fill" : "star").font(.title2).frame(width: 54, height: 54)
                                    .foregroundStyle(on ? Color.yellow : fg).glassCircle()
                            }
                            .buttonStyle(.plain)
                        }
                        if let c = s.cur {
                            Button { share(c) } label: {
                                Image(systemName: "square.and.arrow.up").font(.title2).frame(width: 54, height: 54).foregroundStyle(fg).glassCircle()
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                if let i = s.cur?.tasbeeh {
                    Button {
                        tasbeeh.selected = i
                        dismiss()
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { store.go(.tasbeeh) }
                    } label: {
                        ThemedLabel(L("ابدأ العد"), symbol: "circle.hexagongrid.fill").font(.headline).frame(maxWidth: .infinity).frame(height: 50)
                    }
                    .glassButtonStyle(prominent: false)
                }
                Text(L("من الأذكار والأدعية المدققة في التطبيق")).font(.caption2).opacity(0.55).padding(.bottom, 12)
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 20)
        }
        .onAppear { if s.cur == nil { s.next(a) } }
        .presentationDetents([.large])
        .environment(\.layoutDirection, Lang.direction)
        .sheet(item: $shared.v) { ShareHubSheet(items: $0.items) }
    }

    private func detail(_ c: Suggestion) -> SourceDetail {
        if let p = c.phraseID.flatMap(Phrase.byID) { return p.detail }
        if let d = c.dhikrID.flatMap({ a.byID($0) }) { return d.detail }
        return SourceDetail(type: c.label, text: c.text, ref: c.ref, full: c.ref, grade: L("صحيح — رواه مسلم"))
    }

    private func fav(_ c: Suggestion) -> Bool {
        if let p = c.phraseID { return store.isFavorite(p) }
        if let d = c.dhikrID { return a.isFav(d) }
        return false
    }
    private func toggleFav(_ c: Suggestion) {
        if let p = c.phraseID { store.toggleFavorite(p) } else if let d = c.dhikrID { a.toggleFav(d) }
    }
    private func share(_ c: Suggestion) {
        let p = c.phraseID.flatMap(Phrase.byID) ?? Phrase(id: 0, text: c.text, category: .adhkar, kind: c.label == L("دعاء") ? .dua : .dhikr, source: nil)
        if let img = ShareCard.render(p) { shared.v = ShareItem(items: [img]) }
    }
}
