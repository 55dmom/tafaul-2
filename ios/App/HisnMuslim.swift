import SwiftUI
import UIKit

// v5.4 «حصن المسلم» كاملاً: كل أبواب الكتاب بتصنيفاتها (الصباح والمساء بابان منفصلان
// كما في النسخة المنقولة) وكل ذكر بعدده ومصدره، داخل هوية تفاؤل وبطاقاتها الزجاجية.
// النصوص والمصادر من hisn_almuslim.json (حصن المسلم للقحطاني؛ نسخة منقولة MIT).

struct HisnItem: Decodable, Identifiable {
    let text: String
    let count: Int
    let reference: String
    var id: String { text }
}

struct HisnChapter: Decodable, Identifiable {
    let id: Int
    let title: String
    let items: [HisnItem]
}

private struct HisnBook: Decodable {
    let chapters: [HisnChapter]
}

enum HisnMuslim {
    static let chapters: [HisnChapter] = {
        guard let url = Bundle.main.url(forResource: "hisn_almuslim", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let book = try? JSONDecoder().decode(HisnBook.self, from: data) else { return [] }
        return book.chapters
    }()
    static var totalItems: Int { chapters.reduce(0) { $0 + $1.items.count } }

    /// بحث بلا تشكيل ولا همزات، في العنوان والنص.
    static func norm(_ s: String) -> String {
        var out = s.folding(options: [.diacriticInsensitive], locale: Locale(identifier: "ar"))
        for (a, b) in [("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ة", "ه"), ("ى", "ي"), ("ـ", "")] {
            out = out.replacingOccurrences(of: a, with: b)
        }
        return out.lowercased().trimmingCharacters(in: .whitespaces)
    }
}

struct HisnMuslimView: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @State private var query = ""
    @State private var open: HisnChapter?

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .adhkar)
            if let c = open {
                HisnChapterView(chapter: c, fg: fg, accent: accent) { open = nil }
            } else {
                chapterList(fg: fg, accent: accent)
            }
        }
        .navigationTitle(L("حصن المسلم"))
        .navigationBarTitleDisplayMode(.inline)
    }

    private var shown: [HisnChapter] {
        let q = HisnMuslim.norm(query)
        guard !q.isEmpty else { return HisnMuslim.chapters }
        return HisnMuslim.chapters.filter { c in
            HisnMuslim.norm(c.title).contains(q) || c.items.contains { HisnMuslim.norm($0.text).contains(q) }
        }
    }

    @ViewBuilder
    private func chapterList(fg: Color, accent: Color) -> some View {
        ScrollView {
            LazyVStack(spacing: 10) {
                Text(verbatim: L("حصن المسلم من أذكار الكتاب والسنة") + " · " + HisnMuslim.chapters.count.ar + " " + L("باباً")
                     + " · " + HisnMuslim.totalItems.ar + " " + L("ذكراً ودعاءً بمصادرها"))
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(fg.opacity(0.7))
                    .frame(maxWidth: .infinity, alignment: .leading)
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").foregroundStyle(fg.opacity(0.55))
                    TextField(L("ابحث في أبواب حصن المسلم وأذكاره…"), text: $query)
                        .textFieldStyle(.plain)
                        .autocorrectionDisabled()
                    if !query.isEmpty {
                        Button { query = "" } label: { Image(systemName: "xmark.circle.fill") }
                            .buttonStyle(.plain).foregroundStyle(fg.opacity(0.5))
                    }
                }
                .padding(.horizontal, 14).padding(.vertical, 11)
                .glassCard(16, interactive: true)
                if HisnMuslim.chapters.isEmpty {
                    Text(L("تعذّر تحميل الأذكار")).foregroundStyle(fg.opacity(0.7)).padding(.top, 40)
                } else if shown.isEmpty {
                    Text(L("لا نتائج")).foregroundStyle(fg.opacity(0.7)).padding(.top, 40)
                }
                ForEach(shown) { c in
                    Button { open = c } label: {
                        HStack(spacing: 12) {
                            Text(c.id.ar)
                                .font(.system(size: 14, weight: .heavy, design: .rounded))
                                .foregroundStyle(accent)
                                .frame(width: 38, height: 38)
                                .background(accent.opacity(0.16), in: Circle())
                            VStack(alignment: .leading, spacing: 2) {
                                Text(c.title)
                                    .font(.system(size: 16, weight: .bold))
                                    .multilineTextAlignment(.leading)
                                    .arabicText()
                                Text(verbatim: c.items.count.ar + " " + L("من الأذكار"))
                                    .font(.system(size: 12))
                                    .foregroundStyle(fg.opacity(0.6))
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.forward").font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(fg.opacity(0.45))
                        }
                        .foregroundStyle(fg)
                        .padding(.horizontal, 16).padding(.vertical, 12)
                        .glassCard(22, interactive: true)
                    }
                    .buttonStyle(.plain)
                }
                Text(L("حصن المسلم من أذكار الكتاب والسنة، سعيد بن علي بن وهف القحطاني. كل ذكر بمصدره كما في الكتاب."))
                    .font(.system(size: 12))
                    .foregroundStyle(fg.opacity(0.6))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 10).padding(.vertical, 14)
            }
            .padding(.horizontal, 18).padding(.top, 12).padding(.bottom, 40)
        }
    }
}

private struct HisnChapterView: View {
    let chapter: HisnChapter
    let fg: Color
    let accent: Color
    let onBack: () -> Void
    @EnvironmentObject var store: Store
    @AppStorage(TextScale.key) private var scale: Double = 1.0
    /// العدّاد داخل الجلسة فقط: اضغط البطاقة فينقص العدد حتى يكتمل، وطويلاً للإعادة.
    @State private var left: [Int: Int] = [:]

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 14) {
                HStack(spacing: 10) {
                    Button { onBack() } label: {
                        Image(systemName: "chevron.backward")
                            .font(.system(size: 15, weight: .bold))
                            .frame(width: 40, height: 40)
                            .glassCapsule(interactive: true)
                    }
                    .buttonStyle(.plain)
                    Text(chapter.title)
                        .font(.system(size: 18, weight: .bold))
                        .multilineTextAlignment(.leading)
                        .arabicText()
                    Spacer(minLength: 0)
                }
                .foregroundStyle(fg)
                ForEach(Array(chapter.items.enumerated()), id: \.offset) { i, x in
                    card(i, x)
                }
                Text(L("اضغط البطاقة للعدّ، واضغط طويلاً لإعادة الذكر."))
                    .font(.system(size: 12))
                    .foregroundStyle(fg.opacity(0.6))
                    .padding(.vertical, 10)
            }
            .padding(.horizontal, 18).padding(.top, 12).padding(.bottom, 40)
        }
    }

    @ViewBuilder
    private func card(_ i: Int, _ x: HisnItem) -> some View {
        let k = CGFloat(TextScale.clamp(scale))
        let remain = left[i] ?? x.count
        let done = remain <= 0
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Text((i + 1).ar)
                    .font(.system(size: 12, weight: .bold))
                    .padding(.horizontal, 10).padding(.vertical, 4)
                    .glassCapsule(interactive: false)
                if x.count > 1 {
                    Text(verbatim: L("{0} مرات", x.count.ar))
                        .font(.system(size: 12, weight: .semibold)).opacity(0.7)
                }
                Spacer(minLength: 0)
                if done { ThemedGlyph(symbol: "checkmark.seal.fill").foregroundStyle(accent).font(.title3) }
            }
            Text(x.text)
                .font(store.font.font(21 * k, bold: false, scalable: true))
                .lineSpacing(9 * k)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
                .arabicText()
            HStack(alignment: .center, spacing: 8) {
                if !x.reference.isEmpty {
                    Text(verbatim: L("المصدر") + ": " + x.reference)
                        .font(.system(size: 12))
                        .foregroundStyle(fg.opacity(0.65))
                        .multilineTextAlignment(.leading)
                        .arabicText()
                }
                Spacer(minLength: 0)
                Button { UIPasteboard.general.string = x.text } label: {
                    Image(systemName: "doc.on.doc").font(.system(size: 15, weight: .semibold))
                }
                .buttonStyle(.plain).opacity(0.8)
                .accessibilityLabel(L("نسخ"))
                counter(remain: remain, done: done, total: x.count)
            }
        }
        .foregroundStyle(fg)
        .padding(18)
        .glassCard(26, tint: done ? nil : accent.opacity(0.10), interactive: true)
        .opacity(done ? 0.62 : 1)
        .contentShape(Rectangle())
        .onTapGesture {
            withAnimation(.spring(duration: 0.25)) { if !done { left[i] = remain - 1 } }
        }
        .contextMenu {
            Button { left[i] = x.count } label: { Label(L("إعادة هذا الذكر"), systemImage: "arrow.counterclockwise") }
            Button { UIPasteboard.general.string = x.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
        }
    }

    private func counter(remain: Int, done: Bool, total: Int) -> some View {
        let p = total > 0 ? Double(total - remain) / Double(total) : 1
        return ZStack {
            Circle().stroke(fg.opacity(0.15), lineWidth: 5)
            Circle().trim(from: 0, to: p)
                .stroke(accent, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                .rotationEffect(.degrees(-90))
            if done {
                Image(systemName: "checkmark").font(.system(size: 20, weight: .heavy))
            } else {
                Text(remain.ar).font(.system(size: remain >= 100 ? 15 : 19, weight: .heavy, design: .rounded))
                    .contentTransition(.numericText())
            }
        }
        .frame(width: 58, height: 58)
    }
}

// rerun iOS build after macOS runner queue (no app change)
