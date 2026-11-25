
import SwiftUI
import UIKit

// MARK: - v3.2 «المصدر والتصنيف»: every religious text carries its type, reference and grading,
// shown on demand (ⓘ) so the reading stays clean. Data: Phrase.source (short ref, shared with the widget),
// Resources/phrase_sources.json (full reference + grading, app only), and the ref/type/status fields of the adhkar JSON.

struct SourceDetail: Identifiable {
    let id = UUID()
    let type: String
    let text: String
    var ref: String? = nil
    var full: String? = nil
    var grade: String? = nil
    var note: String? = nil
    var disputed = false
    var motivational = false
    var quran = false
    var verse = false
    var url: String? = nil
}

enum SourceDB {
    struct Entry: Decodable { let ref: String?; let full: String?; let grade: String?; let note: String?; let status: String? }
    static let phrases: [String: Entry] = {
        guard let url = Bundle.main.url(forResource: "phrase_sources", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let d = try? JSONDecoder().decode([String: Entry].self, from: data) else { return [:] }
        return d
    }()
}

extension Phrase {
    var detail: SourceDetail {
        if kind == .phrase {
            return SourceDetail(type: typeTitle, text: text, motivational: true)
        }
        if kind == .verse {
            let m = Phrase.verseMeta[id]
            var who = source ?? ""
            if let e = m?.era, !e.isEmpty { who += " (" + e + ")" }
            let note: String? = Phrase.attributedOnly.contains(id) ? L("المصادر تذكره منسوبًا إلى الشاعر (يُنسب إليه)، لا من ديوانه المحقق.") : nil
            return SourceDetail(type: typeTitle, text: text, ref: who, full: m?.source, note: note, verse: true, url: m?.url)
        }
        let e = SourceDB.phrases[String(id)]
        return SourceDetail(type: typeTitle, text: text, ref: source, full: e?.full, grade: e?.grade, note: e?.note, disputed: disputed)
    }
}

extension Dhikr {
    var disputedLabel: String { isQuran ? L("حديث فضلها مختلف فيه") : L("مختلف في درجته") }
    var isQuran: Bool { kind == "quran" || type == "ayah" }
    var typeTitle: String {
        if isQuran { return L("آية قرآنية") }
        switch type ?? kind {
        case "dua": return L("دعاء")
        case "hadith": return L("حديث نبوي")
        default: return L("ذكر")
        }
    }
    var disputed: Bool { status == "disputed" }
    var sourceLine: String {
        guard let r = ref, !r.isEmpty else { return typeTitle }
        return typeTitle + " · " + r + (partial == true ? L(" (من الآية)") : "")
    }
    var detail: SourceDetail {
        if isQuran {
            var full = L("القرآن الكريم، سورة ") + (ref ?? surah ?? "")
            if partial == true { full += L(" — جزء من الآية") }
            full += L("\nالنص بالرسم العثماني من مشروع تنزيل (tanzil.net)، منقول حرفيًا دون تغيير.")
            let why: String? = (source?.hasPrefix("القرآن") ?? true) ? nil : source.map { L("سبب قراءتها هنا: ") + $0 }
            let g: String? = why.map { w in grade.map { w + L("\nالدرجة: ") + $0 } ?? w }
            return SourceDetail(type: typeTitle, text: text, ref: ref, full: full, grade: g, note: note, disputed: disputed, quran: true)
        }
        var n = [note, altNote].compactMap { $0 }.joined(separator: "\n")
        if n.isEmpty { n = "" }
        return SourceDetail(type: typeTitle, text: text, ref: ref, full: source, grade: grade, note: n.isEmpty ? nil : n, disputed: disputed)
    }
}

/// «ذكر · مسلم ٢٦٩٢» with an amber «مختلف في درجته» tag when graders differ.
struct SourceChip: View {
    let line: String
    var disputed = false
    var label = L("مختلف في درجته")
    var body: some View {
        HStack(spacing: 6) {
            Text(line)
                .font(.caption.weight(.semibold))
                .lineLimit(1).minimumScaleFactor(0.75)
            if disputed {
                Text(label)
                    .font(.caption2.weight(.bold))
                    .padding(.horizontal, 6).padding(.vertical, 2)
                    .background(Color.orange.opacity(0.28), in: Capsule())
            }
        }
        .accessibilityElement(children: .combine)
    }
}

/// The small ⓘ that opens the source sheet.
struct InfoButton: View {
    let detail: () -> SourceDetail
    @StateObject private var show = Box<SourceDetail?>(nil)
    var body: some View {
        Button { show.v = detail() } label: {
            Image(systemName: "info.circle")
                .font(.system(size: 18, weight: .semibold))
                .frame(width: 40, height: 40)
                .contentShape(Rectangle())
        }
        .buttonStyle(.borderless)
        .accessibilityLabel(L("المصدر والدرجة"))
        .sheet(item: $show.v) { SourceSheet(d: $0) }
    }
}

struct SourceSheet: View {
    let d: SourceDetail
    @Environment(\.dismiss) private var dismiss

    /// (title, body, isWarning) — one ForEach keeps the view lean.
    private var rows: [(String, String, Bool)] {
        var r: [(String, String, Bool)] = []
        if d.motivational { r.append(("", L("عبارة تحفيزية عامة من كتابة التطبيق. ليست آيةً ولا حديثًا، ولا قولًا منسوبًا لأحد."), false)) }
        if d.verse {
            if let w = d.ref { r.append((L("الشاعر"), w, false)) }
            if let f = d.full { r.append((L("المصدر"), f, false)) }
            if let u = d.url { r.append((L("رابط المصدر"), u, false)) }
            if let n = d.note { r.append((L("ملاحظة"), n, false)) }
            r.append(("", L("بيت من الشعر العربي القديم، منقول حرفيًا من المصدر المذكور (فتحناه وطابقناه)، ونسبته للشاعر مؤكدة من ديوانه أو من مصدر موثوق. ليس نصًا شرعيًا."), false))
            return r
        }
        if let f = d.full ?? d.ref { r.append((L("المصدر"), f, false)) }
        if let g = d.grade { r.append((d.quran ? L("سبب الذكر ودرجته") : L("الدرجة ومن حكم بها"), g, false)) }
        if d.disputed {
            r.append((L("تنبيه"), d.quran ? L("الآية من القرآن قطعًا، والخلاف إنما هو في الحديث الذي يذكر قراءتها في هذا الموضع: صححه بعض المحدّثين وتكلّم فيه غيرهم.") : L("اختلف المحدّثون في درجته: صححه بعضهم وضعّفه أو أعلّه غيرهم. أُبقي مع هذه العلامة ولا يظهر في الأدوات ولا الإشعارات."), true))
        }
        if let n = d.note { r.append((L("ملاحظة"), n, false)) }
        if !d.motivational { r.append(("", L("الألفاظ والأحكام رُوجعت في الدرر السنية (dorar.net) وsunnah.com، والآيات من نص مشروع تنزيل (tanzil.net). القاعدة: الصحيح فقط، وما اختلف فيه عليه علامة."), false)) }
        return r
    }

    private var statusText: String {
        if d.motivational { return L("ليست نصًا شرعيًا") }
        if d.verse { return L("✓ موثّق المصدر") }
        if d.disputed && !d.quran { return L("⚠︎ مختلف في درجته") }
        return d.quran ? L("✓ نص المصحف") : L("✓ صحيح")
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text(verbatim: d.type).font(.headline)
                    Spacer()
                    Text(verbatim: statusText).font(.caption.weight(.bold))
                        .foregroundStyle(d.motivational ? Color.secondary : d.verse ? Color.green : (d.disputed && !d.quran ? Color.orange : Color.green))
                    Button(L("تم")) { dismiss() }.font(.body.weight(.semibold)).padding(.leading, 8)
                }
                Text(verbatim: d.text)
                    .font(d.quran ? .custom("AmiriQuran-Regular", size: 20, relativeTo: .body) : .body)
                    .lineSpacing(6).lineLimit(6)
                    .padding(12).frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14))
                ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                    VStack(alignment: .leading, spacing: 4) {
                        if !row.0.isEmpty { Text(verbatim: row.0).font(.footnote.weight(.bold)).foregroundStyle(.secondary) }
                        Text(verbatim: row.1)
                            .font(row.0.isEmpty ? .footnote : .body)
                            .foregroundStyle(row.2 ? Color.orange : (row.0.isEmpty ? Color.secondary : Color.primary))
                            .fixedSize(horizontal: false, vertical: true)
                            .textSelection(.enabled)
                    }
                }
            }
            .padding(20)
        }
        .environment(\.layoutDirection, Lang.direction)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}
