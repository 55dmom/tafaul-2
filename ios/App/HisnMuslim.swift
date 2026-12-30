import SwiftUI
import UIKit

// v5.4.1 «حصن المسلم» كاملاً بعدّاد يومي تفاعلي وشريط تقدّم وحفظ تلقائي لليوم
// النصوص والمصادر من hisn_almuslim.json (حصن المسلم للقحطاني؛ نسخة منقولة MIT).

struct HisnItem: Decodable, Identifiable {
    let id = UUID()
    let text: String
    let count: Int
    let reference: String

    private enum CodingKeys: String, CodingKey { case text, count, reference }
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

final class HisnProgressStore: ObservableObject {
    static let shared = HisnProgressStore()
    private let d = UserDefaults.standard
    @Published private(set) var version = 0

    private func dayStr(_ now: Date = Date()) -> String { DayKey.of(now) }
    private func key(_ chapterId: Int, _ now: Date = Date()) -> String { "hisn.left.\(dayStr(now)).\(chapterId)" }

    func remainMap(_ chapterId: Int) -> [Int: Int] {
        guard let raw = d.dictionary(forKey: key(chapterId)) as? [String: Int] else { return [:] }
        var out: [Int: Int] = [:]
        for (k, v) in raw { if let i = Int(k) { out[i] = v } }
        return out
    }

    private func saveMap(_ chapterId: Int, _ map: [Int: Int]) {
        let raw = Dictionary(uniqueKeysWithValues: map.map { (String($0.key), $0.value) })
        if raw.isEmpty { d.removeObject(forKey: key(chapterId)) } else { d.set(raw, forKey: key(chapterId)) }
        version += 1
    }

    func remain(_ c: HisnChapter, index: Int) -> Int {
        guard index >= 0, index < c.items.count else { return 0 }
        return remainMap(c.id)[index] ?? c.items[index].count
    }

    func finishedItems(_ c: HisnChapter) -> Int {
        let m = remainMap(c.id)
        return c.items.indices.filter { (m[$0] ?? c.items[$0].count) <= 0 }.count
    }

    func started(_ c: HisnChapter) -> Bool {
        let m = remainMap(c.id)
        return c.items.indices.contains { (m[$0] ?? c.items[$0].count) < c.items[$0].count }
    }

    func progress(_ c: HisnChapter) -> Double {
        let total = c.items.reduce(0) { $0 + $1.count }
        guard total > 0 else { return 0 }
        let m = remainMap(c.id)
        let left = c.items.indices.reduce(0) { $0 + max(0, m[$1] ?? c.items[$1].count) }
        return Double(total - left) / Double(total)
    }

    func firstUnfinished(_ c: HisnChapter) -> Int? {
        let m = remainMap(c.id)
        return c.items.indices.first { (m[$0] ?? c.items[$0].count) > 0 }
    }

    /// Returns next unfinished item index when the tapped item reaches 0.
    func tap(_ c: HisnChapter, index: Int) -> Int? {
        guard index >= 0, index < c.items.count else { return nil }
        var m = remainMap(c.id)
        let cur = m[index] ?? c.items[index].count
        guard cur > 0 else { return nil }
        let nextVal = cur - 1
        m[index] = nextVal
        saveMap(c.id, m)
        if nextVal == 0 {
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            if let nextIdx = c.items.indices.first(where: { (m[$0] ?? c.items[$0].count) > 0 }) {
                return nextIdx
            } else {
                Celebration.shared.fire(title: L("أتممت {0}", c.title), subtitle: L("تقبّل الله منك"), withReward: false)
                return nil
            }
        } else {
            UIImpactFeedbackGenerator(style: .light).impactOccurred(intensity: 0.8)
            return nil
        }
    }

    func resetItem(_ c: HisnChapter, index: Int) {
        guard index >= 0, index < c.items.count else { return }
        var m = remainMap(c.id)
        m.removeValue(forKey: index)
        saveMap(c.id, m)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }

    func resetChapter(_ c: HisnChapter) {
        saveMap(c.id, [:])
        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
    }
}

struct HisnMuslimView: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @StateObject private var prog = HisnProgressStore.shared
    @State private var query = ""
    @State private var open: HisnChapter?

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .adhkar)
            if let c = open {
                HisnChapterView(chapter: c, fg: fg, accent: accent, prog: prog) { open = nil }
            } else {
                chapterList(fg: fg, accent: accent)
            }
        }
        .navigationTitle(open?.title ?? L("حصن المسلم"))
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden(open != nil)
    }

    private var quickChapters: [HisnChapter] {
        let targets = ["الصباح", "المساء", "النوم"]
        return targets.compactMap { kw in
            HisnMuslim.chapters.first {
                let n = HisnMuslim.norm($0.title)
                return n.contains(kw) && !n.contains("الاستيقاظ")
            }
        }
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
        let _ = prog.version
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

                if query.isEmpty && !quickChapters.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(quickChapters) { qc in
                                let qDone = prog.finishedItems(qc) == qc.items.count
                                Button { open = qc } label: {
                                    HStack(spacing: 6) {
                                        Image(systemName: qDone ? "checkmark.circle.fill" : "sparkles")
                                            .font(.system(size: 12, weight: .bold))
                                            .foregroundStyle(accent)
                                        Text(qc.title)
                                            .font(.system(size: 13, weight: .bold))
                                            .arabicText()
                                    }
                                    .foregroundStyle(fg)
                                    .padding(.horizontal, 12).frame(height: 36)
                                    .glassCapsule(interactive: true)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                if HisnMuslim.chapters.isEmpty {
                    Text(L("تعذّر تحميل الأذكار")).foregroundStyle(fg.opacity(0.7)).padding(.top, 40)
                } else if shown.isEmpty {
                    Text(L("لا نتائج")).foregroundStyle(fg.opacity(0.7)).padding(.top, 40)
                }
                ForEach(shown) { c in
                    let doneCount = prog.finishedItems(c)
                    let total = c.items.count
                    let isDone = total > 0 && doneCount == total
                    let isStarted = !isDone && prog.started(c)
                    Button { open = c } label: {
                        HStack(spacing: 12) {
                            Text(c.id.ar)
                                .font(.system(size: 14, weight: .heavy, design: .rounded))
                                .foregroundStyle(isDone ? .white : accent)
                                .frame(width: 38, height: 38)
                                .background(isDone ? accent : accent.opacity(0.16), in: Circle())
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
                            if isDone {
                                Image(systemName: "checkmark.seal.fill")
                                    .font(.system(size: 16))
                                    .foregroundStyle(accent)
                            } else if isStarted {
                                Text(verbatim: "\(doneCount.ar)/\(total.ar)")
                                    .font(.system(size: 11, weight: .bold)).monospacedDigit()
                                    .foregroundStyle(accent)
                                    .padding(.horizontal, 8).padding(.vertical, 4)
                                    .background(accent.opacity(0.14), in: Capsule())
                            }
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
            .padding(.horizontal, 18).padding(.top, 12).padding(.bottom, 30)
        }
    }
}

private struct HisnChapterView: View {
    let chapter: HisnChapter
    let fg: Color
    let accent: Color
    @ObservedObject var prog: HisnProgressStore
    let onBack: () -> Void
    @EnvironmentObject var store: Store
    @AppStorage(TextScale.key) private var scale: Double = 1.0
    @State private var focusIdx: Int? = nil

    var body: some View {
        let _ = prog.version
        let activeFocus = focusIdx ?? prog.firstUnfinished(chapter)
        let doneCount = prog.finishedItems(chapter)
        let pct = prog.progress(chapter)

        VStack(spacing: 10) {
            VStack(spacing: 10) {
                HStack(spacing: 8) {
                    Button { onBack() } label: {
                        Image(systemName: "chevron.backward")
                            .font(.system(size: 15, weight: .bold))
                            .frame(width: 40, height: 40)
                            .glassCapsule(interactive: true)
                    }
                    .buttonStyle(.plain)
                    Text(chapter.title)
                        .font(.system(size: 17, weight: .bold))
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                        .arabicText()
                    Spacer(minLength: 0)
                    TextSizeControl(compact: true).foregroundStyle(fg)
                    Button {
                        withAnimation(.spring(duration: 0.3)) {
                            prog.resetChapter(chapter)
                            focusIdx = 0
                        }
                    } label: {
                        Image(systemName: "arrow.counterclockwise")
                            .font(.system(size: 14, weight: .bold))
                            .frame(width: 38, height: 38)
                            .glassCircle()
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(L("إعادة العدّ"))
                }
                .foregroundStyle(fg)

                HStack(spacing: 10) {
                    ProgressView(value: pct)
                        .tint(accent)
                    Text(verbatim: "\(doneCount.ar) / \(chapter.items.count.ar)")
                        .font(.system(size: 13, weight: .bold)).monospacedDigit()
                        .foregroundStyle(fg.opacity(0.8))
                }
            }
            .padding(.horizontal, 18).padding(.top, 8)

            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 14) {
                        ForEach(Array(chapter.items.enumerated()), id: \.offset) { i, x in
                            card(i, x, isFocus: activeFocus == i)
                                .id(i)
                        }
                        Text(L("اضغط البطاقة للعدّ، واضغط طويلاً لإعادة الذكر."))
                            .font(.system(size: 12))
                            .foregroundStyle(fg.opacity(0.6))
                            .padding(.vertical, 10)
                    }
                    .padding(.horizontal, 18).padding(.top, 4).padding(.bottom, 30)
                }
                .onChange16(of: focusIdx) { _, idx in
                    if let idx {
                        withAnimation(.easeInOut(duration: 0.42)) { proxy.scrollTo(idx, anchor: .top) }
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func card(_ i: Int, _ x: HisnItem, isFocus: Bool) -> some View {
        let k = CGFloat(TextScale.clamp(scale))
        let remain = prog.remain(chapter, index: i)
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
                if UserDefaults.standard.shareImageOn {
                    Button { openShare(x) } label: {
                        Image(systemName: "square.and.arrow.up").font(.system(size: 15, weight: .semibold))
                    }
                    .buttonStyle(.plain).opacity(0.8)
                    .accessibilityLabel(L("مشاركة كصورة"))
                }
                counter(remain: remain, done: done, total: x.count)
            }
        }
        .foregroundStyle(fg)
        .padding(18)
        .glassCard(26, tint: isFocus && !done ? accent.opacity(0.18) : nil, interactive: true)
        .opacity(done ? 0.62 : 1)
        .scaleEffect(isFocus && !done ? 1.0 : 0.985)
        .contentShape(Rectangle())
        .onTapGesture {
            guard !done else { return }
            withAnimation(.spring(duration: 0.25)) {
                if let nextIdx = prog.tap(chapter, index: i) {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.30) {
                        withAnimation(.easeInOut(duration: 0.42)) { focusIdx = nextIdx }
                    }
                }
            }
        }
        .contextMenu {
            Button { prog.resetItem(chapter, index: i) } label: { Label(L("إعادة هذا الذكر"), systemImage: "arrow.counterclockwise") }
            Button { UIPasteboard.general.string = x.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
            if UserDefaults.standard.shareImageOn {
                Button { openShare(x) } label: { Label(L("مشاركة كصورة"), systemImage: "photo") }
            }
        }
        .animation(.spring(duration: 0.28), value: remain)
    }

    private func openShare(_ x: HisnItem) {
        store.storyCard = StoryCardPayload(
            badge: L("حصن المسلم"),
            text: x.text,
            reference: x.reference,
            subtitle: chapter.title,
            isQuran: false,
            tafsirSnippet: nil,
            tafsirLabel: nil
        )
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
                    .numericText16(Double(remain))
            }
        }
        .frame(width: 58, height: 58)
    }
}
