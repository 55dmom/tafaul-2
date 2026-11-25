
import SwiftUI

// v5.0 b49 «وضع الأطفال»: short surahs with the reciter's voice — «استمع» (listen) and «علّمني» (the sheikh reads an ayah, a pause for the
// child to repeat it, then the next ayah) — and simple adhkar (text only: no recording with a clear licence). Bright colours;
// the only encouragement mark is a plain five-point star (no faces or figures, no 6/8-point stars, no sparkles).
enum Kids {
    static let surahs = [1] + Array((97...114).reversed())
    static let adhkar = ["du-01", "sl-09", "du-23", "du-25", "du-26", "du-27", "du-28", "du-02", "du-03", "as-01"]
    static func dhikr(_ id: String) -> Dhikr? { AdhkarStore.shared.byID(id) ?? (AdhkarStore.shared.all + AdhkarStore.shared.duas).first { $0.id.hasSuffix("." + id) } }
    static let palette: [Color] = [0xFF8A65, 0x4FC3F7, 0x81C784, 0xFFD54F, 0xBA68C8, 0xF06292, 0x4DB6AC, 0x7986CB, 0xAED581, 0xFFB74D].map {
        Color(red: Double(($0 >> 16) & 255) / 255, green: Double(($0 >> 8) & 255) / 255, blue: Double($0 & 255) / 255)
    }
    static func color(_ i: Int) -> Color { palette[((i % palette.count) + palette.count) % palette.count] }
    static let ink = Color(red: 0.15, green: 0.20, blue: 0.22)
    static let bg = LinearGradient(colors: [Color(red: 0.56, green: 0.77, blue: 0.99), Color(red: 0.72, green: 0.88, blue: 0.78), Color(red: 1, green: 0.95, blue: 0.72)], startPoint: .top, endPoint: .bottom)
    private static let d = UserDefaults.standard
    static func stars(_ s: Int) -> Int { min(max(d.integer(forKey: "kids.st.\(s)"), 0), 3) }
    static var total: Int { d.integer(forKey: "kids.total") }
    static func award(_ s: Int) { let n = stars(s); d.set(total + 1, forKey: "kids.total"); if n < 3 { d.set(n + 1, forKey: "kids.st.\(s)") } }
    static func dhikrDone(_ id: String) -> Bool { d.bool(forKey: "kids.dk.\(id)") }
    static func markDhikr(_ id: String) { if !dhikrDone(id) { d.set(true, forKey: "kids.dk.\(id)"); d.set(total + 1, forKey: "kids.total") } }
}

/// A plain five-point star.
struct KidStarShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        let c = CGPoint(x: r.midX, y: r.midY), R = min(r.width, r.height) / 2
        for i in 0..<10 {
            let rr = i % 2 == 0 ? R : R * 0.45
            let a = (-90.0 + Double(i) * 36.0) * .pi / 180
            let pt = CGPoint(x: c.x + rr * CGFloat(Foundation.cos(a)), y: c.y + rr * CGFloat(Foundation.sin(a)))
            if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
        }
        p.closeSubpath()
        return p
    }
}
struct KidStar: View {
    var size: CGFloat; var on = true
    var body: some View {
        KidStarShape().fill(on ? Color(red: 1, green: 0.76, blue: 0.03) : Color.white.opacity(0.55))
            .overlay(KidStarShape().stroke(on ? Color(red: 0.96, green: 0.55, blue: 0) : Color.gray.opacity(0.4), lineWidth: max(1, size / 18)))
            .frame(width: size, height: size)
    }
}

struct KidsView: View {
    @EnvironmentObject var store: Store
    @StateObject private var ver = VBox(0)
    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                HStack(spacing: 8) {
                    KidStar(size: 30)
                    Text(verbatim: Kids.total.ar).font(.system(size: 26, weight: .heavy, design: .rounded)).foregroundStyle(Kids.ink)
                    Spacer()
                }
                Text(verbatim: L("اختر سورة، واسمع الشيخ، وردّد بعده!")).font(.system(size: 17, weight: .bold, design: .rounded)).foregroundStyle(Kids.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Button { store.path.append(.kidsAdhkar) } label: {
                    HStack { Image(systemName: "heart.fill"); Text(verbatim: L("أذكار سهلة")) }
                        .font(.system(size: 20, weight: .heavy, design: .rounded)).foregroundStyle(.white)
                        .frame(maxWidth: .infinity).padding(.vertical, 16)
                        .background(Color(red: 0.15, green: 0.65, blue: 0.60), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }.buttonStyle(.plain)
                Text(verbatim: L("سور قصيرة")).font(.system(size: 20, weight: .heavy, design: .rounded)).foregroundStyle(Kids.ink).frame(maxWidth: .infinity, alignment: .leading)
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    ForEach(Array(Kids.surahs.enumerated()), id: \.offset) { i, s in
                        Button { store.path.append(.kidsLesson(s)) } label: {
                            VStack(spacing: 6) {
                                Text(verbatim: MushafMeta.surahs[s - 1].name).font(.custom(Mushaf.font, size: 24)).foregroundStyle(.white)
                                if !Lang.isArabic { Text(verbatim: MushafMeta.surahs[s - 1].tname).font(.caption.weight(.bold)).foregroundStyle(.white.opacity(0.9)) }
                                HStack(spacing: 3) { ForEach(0..<3, id: \.self) { k in KidStar(size: 16, on: k < Kids.stars(s)) } }
                            }
                            .frame(maxWidth: .infinity).padding(.vertical, 14)
                            .background(Kids.color(i), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                        }.buttonStyle(.plain)
                    }
                }
            }
            .padding(16)
            .id(ver.v)
        }
        .background(Kids.bg.ignoresSafeArea())
        .navigationTitle(L("وضع الأطفال"))
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { ver.v += 1 }
    }
}

final class KidsLessonState: ObservableObject { @Published var idx = 0; @Published var finished = false; @Published var teaching = false }

/// v5.0.1 b50: b49 read the ayah text before anything had loaded the Mushaf → index out of range → the app closed on the first
/// surah tap. Now the verified text is loaded first; if it cannot be opened, a message instead of a crash.
struct KidsLessonView: View {
    let s: Int
    var body: some View {
        if (1...114).contains(s), MushafData.shared.load() { KidsLessonBody(s: s) }
        else { MushafUnavailable62(title: L("وضع الأطفال")) }
    }
}

struct KidsLessonBody: View {
    let s: Int
    @ObservedObject var p = RecitePlayer.shared
    @StateObject private var st = KidsLessonState()
    private var range: ClosedRange<Int> { MushafData.shared.surahRange(s) }
    var body: some View {
        let c = Kids.color(Kids.surahs.firstIndex(of: s) ?? 0)
        let ids = Array(range)
        let g = ids[max(0, min(st.idx, ids.count - 1))]
        let split = MushafData.shared.split(g)
        ZStack {
            Kids.bg.ignoresSafeArea()
            VStack(spacing: 14) {
                HStack(spacing: 6) {
                    ForEach(0..<ids.count, id: \.self) { k in Capsule().fill(k <= st.idx ? c : Color.white.opacity(0.6)).frame(height: 8) }
                }
                Spacer(minLength: 0)
                VStack(spacing: 10) {
                    if let b = split.basmala, st.idx == 0 {
                        Text(verbatim: b).font(.custom(Mushaf.font, size: 20)).foregroundStyle(Kids.ink.opacity(p.inBasmala ? 1 : 0.55))
                    }
                    Text(verbatim: split.text).font(.custom(Mushaf.font, size: 34)).foregroundStyle(Kids.ink).multilineTextAlignment(.center)
                        .padding(18).frame(maxWidth: .infinity)
                        .background(RoundedRectangle(cornerRadius: 28, style: .continuous).fill(Color.white.opacity(0.92)))
                        .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(p.cur == g && !p.inBasmala ? c : Color.clear, lineWidth: 4))
                        .environment(\.layoutDirection, .rightToLeft)
                }
                if p.turnUntil != nil {
                    Label(L("دورك! ردّد الآية"), systemImage: "mic.fill").font(.system(size: 22, weight: .heavy, design: .rounded))
                        .foregroundStyle(.white).padding(.horizontal, 20).padding(.vertical, 12).background(Color.orange, in: Capsule())
                }
                Spacer(minLength: 0)
                if st.finished {
                    VStack(spacing: 10) {
                        HStack(spacing: 6) { ForEach(0..<3, id: \.self) { k in KidStar(size: 44, on: k < Kids.stars(s)) } }
                        Text(verbatim: L("أحسنت!")).font(.system(size: 30, weight: .heavy, design: .rounded)).foregroundStyle(Kids.ink)
                        Text(verbatim: L("ربحت نجمة في سورة {0}", Mushaf.surahName(s))).font(.headline).foregroundStyle(Kids.ink)
                        Button { st.finished = false; st.idx = 0 } label: { pill(L("مرة ثانية"), "arrow.counterclockwise", c) }.buttonStyle(.plain)
                    }
                    .padding(18).background(Color.white.opacity(0.9), in: RoundedRectangle(cornerRadius: 28, style: .continuous))
                } else {
                    HStack(spacing: 10) {
                        Button { run(teach: false, from: g) } label: { pill(L("استمع"), "play.fill", c) }.buttonStyle(.plain)
                        Button { if st.teaching { p.stop(); st.teaching = false } else { run(teach: true, from: g) } } label: {
                            pill(st.teaching ? L("إيقاف التعليم") : L("علّمني"), st.teaching ? "stop.fill" : "graduationcap.fill", Color.orange)
                        }.buttonStyle(.plain)
                    }
                    HStack {
                        Button { if st.idx > 0 { st.idx -= 1 } } label: { Image(systemName: "chevron.backward.circle.fill").font(.system(size: 40)) }.disabled(st.idx == 0)
                        Spacer()
                        Button { if st.idx < ids.count - 1 { st.idx += 1 } else { complete() } } label: { Image(systemName: "chevron.forward.circle.fill").font(.system(size: 40)) }
                    }.foregroundStyle(c).environment(\.layoutDirection, .rightToLeft)
                    Text(verbatim: L("«علّمني»: يقرأ الشيخ الآية، ثم يسكت لتردّدها أنت، ثم ينتقل للتي بعدها.")).font(.footnote).foregroundStyle(Kids.ink.opacity(0.7)).multilineTextAlignment(.center)
                }
            }
            .padding(18)
        }
        .navigationTitle(L("سورة {0}", Mushaf.surahName(s)))
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: p.cur) { cur in if let cur, range.contains(cur) { st.idx = cur - range.lowerBound } }
        .onAppear { if st.idx >= ids.count { st.idx = 0 } }
        .onDisappear { p.stop() }
    }
    private func run(teach: Bool, from g: Int) {
        st.teaching = teach
        p.play(g, teachMode: teach, onlySurah: true)
        p.onFinished = { st.teaching = false; complete() }
    }
    private func complete() { Kids.award(s); withAnimation(.spring()) { st.finished = true } }
    private func pill(_ t: String, _ icon: String, _ c: Color) -> some View {
        Label(t, systemImage: icon).font(.system(size: 19, weight: .heavy, design: .rounded)).foregroundStyle(.white)
            .frame(maxWidth: .infinity).padding(.vertical, 14).background(c, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}

struct KidsAdhkarView: View {
    @StateObject private var ver = VBox(0)
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ForEach(Array(Kids.adhkar.compactMap { Kids.dhikr($0) }.enumerated()), id: \.offset) { i, d in
                    let c = Kids.color(i + 3)
                    VStack(spacing: 8) {
                        HStack {
                            Text(verbatim: L(d.category ?? (d.id.contains("sl-") ? "النوم" : (d.id.contains("as-") ? "بعد الصلاة" : "ذكر"))))
                                .font(.footnote.weight(.bold)).foregroundStyle(.white).padding(.horizontal, 12).padding(.vertical, 4).background(c, in: Capsule())
                            Spacer()
                            if Kids.dhikrDone(d.id) { KidStar(size: 26) }
                        }
                        Text(verbatim: d.text).font(.custom(Mushaf.font, size: 24)).foregroundStyle(Kids.ink).multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity).environment(\.layoutDirection, .rightToLeft)
                        if let r = d.ref { Text(verbatim: r).font(.caption).foregroundStyle(Kids.ink.opacity(0.55)) }
                        if !Kids.dhikrDone(d.id) {
                            Button { Kids.markDhikr(d.id); UIImpactFeedbackGenerator(style: .medium).impactOccurred(); ver.v += 1 } label: {
                                Label(L("حفظته"), systemImage: "checkmark").font(.headline).foregroundStyle(.white).frame(maxWidth: .infinity).padding(.vertical, 10)
                                    .background(c, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            }.buttonStyle(.plain)
                        }
                    }
                    .padding(16)
                    .background(Color.white.opacity(0.92), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(c, lineWidth: 3))
                }
                Text(verbatim: L("الأذكار هنا نصّ فقط، بدون صوت.")).font(.caption).foregroundStyle(Kids.ink.opacity(0.6))
            }
            .padding(16)
            .id(ver.v)
        }
        .background(Kids.bg.ignoresSafeArea())
        .navigationTitle(L("أذكار سهلة"))
        .navigationBarTitleDisplayMode(.inline)
    }
}
