import SwiftUI
import UIKit
import CoreText

// MARK: - v5.4 «زخرفة تفاؤل» — the Mushaf's own identity
//
// 1. TafaulSurahBanner: the surah-name banner. Pointed cartouche in the middle, a «شمس تفاؤل» medallion at each end
//    (an eight-point khatam star holding the app icon's rising sun: half disc, rays, two horizon bars), a lattice band between.
// 2. TafaulBadge: the ayah-number badge (khatam star + inner ring + Arabic-Indic number), drawn once per number/size/colour
//    and placed inline in the Quran Text. The Qur'an letters themselves are never touched.
// 3. AyahMenuSheet: tap an ayah → a bottom sheet (colour marks, personal note, two tafsir options, actions, reciter bar).
//
// No @State anywhere (the SDK's State is a macro): view state lives in VBox / ObservableObjects, like the rest of the app.

enum TafaulInk {
    static func gold(_ dark: Bool) -> Color {
        dark ? Color(red: 0.93, green: 0.78, blue: 0.42) : Color(red: 0.74, green: 0.55, blue: 0.18)
    }
    static func ink(_ dark: Bool) -> Color {
        dark ? Color.white.opacity(0.94) : Color(red: 0.07, green: 0.09, blue: 0.12)
    }
    static func inkUI(_ dark: Bool) -> UIColor {
        dark ? UIColor(white: 1, alpha: 0.94) : UIColor(red: 0.07, green: 0.09, blue: 0.12, alpha: 1)
    }
}

// MARK: - Shapes

enum TafaulShape {
    /// Eight-point star made of two squares (khatam). k = inner radius / outer radius (0.765 for two plain squares).
    static func octagram(_ c: CGPoint, _ R: CGFloat, _ k: CGFloat = 0.765) -> Path {
        var p = Path()
        for i in 0..<16 {
            let a = -CGFloat.pi / 2 + CGFloat(i) * CGFloat.pi / 8
            let r = i % 2 == 0 ? R : R * k
            let pt = CGPoint(x: c.x + cos(a) * r, y: c.y + sin(a) * r)
            if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
        }
        p.closeSubpath()
        return p
    }

    /// The app icon's rising sun: half disc on a horizon, seven rays, a long bar and a shorter bar under it.
    static func sun(_ ctx: inout GraphicsContext, _ c: CGPoint, _ r: CGFloat, _ color: Color) {
        let hy = c.y + r * 0.16
        let rr = r * 0.30
        var disc = Path()
        disc.move(to: CGPoint(x: c.x - rr, y: hy))
        for i in 1...24 {
            let a = CGFloat.pi + CGFloat(i) / 24 * CGFloat.pi          // π → 2π : the upper half (y grows downwards)
            disc.addLine(to: CGPoint(x: c.x + cos(a) * rr, y: hy + sin(a) * rr))
        }
        disc.closeSubpath()
        ctx.fill(disc, with: .color(color))

        var rays = Path()
        for i in 0..<7 {
            let a = CGFloat.pi + CGFloat.pi * (CGFloat(i) + 0.5) / 7
            rays.move(to: CGPoint(x: c.x + cos(a) * r * 0.42, y: hy + sin(a) * r * 0.42))
            rays.addLine(to: CGPoint(x: c.x + cos(a) * r * 0.60, y: hy + sin(a) * r * 0.60))
        }
        ctx.stroke(rays, with: .color(color), style: StrokeStyle(lineWidth: max(1, r * 0.07), lineCap: .round))

        let bar1 = Path(roundedRect: CGRect(x: c.x - r * 0.52, y: hy + r * 0.07, width: r * 1.04, height: r * 0.09), cornerRadius: r * 0.045)
        ctx.fill(bar1, with: .color(color))
        let bar2 = Path(roundedRect: CGRect(x: c.x - r * 0.30, y: hy + r * 0.24, width: r * 0.60, height: r * 0.07), cornerRadius: r * 0.035)
        ctx.fill(bar2, with: .color(color.opacity(0.6)))
    }

    static func diamond(_ c: CGPoint, _ d: CGFloat) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: c.x, y: c.y - d))
        p.addLine(to: CGPoint(x: c.x + d, y: c.y))
        p.addLine(to: CGPoint(x: c.x, y: c.y + d))
        p.addLine(to: CGPoint(x: c.x - d, y: c.y))
        p.closeSubpath()
        return p
    }

    /// Six-sided cartouche with pointed ends.
    static func cartouche(cx: CGFloat, cy: CGFloat, width: CGFloat, height: CGFloat) -> Path {
        let x0 = cx - width / 2, x1 = cx + width / 2
        let tip = height * 0.5
        var p = Path()
        p.move(to: CGPoint(x: x0, y: cy))
        p.addLine(to: CGPoint(x: x0 + tip, y: cy - height / 2))
        p.addLine(to: CGPoint(x: x1 - tip, y: cy - height / 2))
        p.addLine(to: CGPoint(x: x1, y: cy))
        p.addLine(to: CGPoint(x: x1 - tip, y: cy + height / 2))
        p.addLine(to: CGPoint(x: x0 + tip, y: cy + height / 2))
        p.closeSubpath()
        return p
    }
}

// MARK: - Surah banner

struct TafaulSurahBanner: View {
    let title: String
    let accent: Color
    let gold: Color
    let ink: Color
    let h: CGFloat
    let fontSize: CGFloat

    var body: some View {
        ZStack {
            Canvas { context, size in
                TafaulSurahBanner.draw(&context, size, accent, gold)
            }
            Text(verbatim: title)
                .font(.custom(Mushaf.font, size: fontSize))
                .foregroundStyle(ink)
                .lineLimit(1)
                .minimumScaleFactor(0.5)
                .padding(.horizontal, h * 1.95)
                .offset(y: -fontSize * 0.10)
        }
        .frame(maxWidth: .infinity)
        .frame(height: h)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: title))
    }

    static func draw(_ ctx: inout GraphicsContext, _ size: CGSize, _ accent: Color, _ gold: Color) {
        let w = size.width, h = size.height
        guard w > h * 3, h > 12 else { return }
        let cy = h / 2

        // double frame
        let outer = Path(roundedRect: CGRect(x: 0.75, y: 0.75, width: w - 1.5, height: h - 1.5), cornerRadius: 4)
        ctx.fill(outer, with: .color(accent.opacity(0.07)))
        ctx.stroke(outer, with: .color(gold), lineWidth: 1.4)
        let inner = Path(roundedRect: CGRect(x: 4, y: 4, width: w - 8, height: h - 8), cornerRadius: 2)
        ctx.stroke(inner, with: .color(gold.opacity(0.55)), lineWidth: 0.7)

        // medallions: khatam star holding the Tafaul sun
        let r = h * 0.40
        let mx0 = h * 0.66
        let mxs = [mx0, w - mx0]
        for mx in mxs {
            let c = CGPoint(x: mx, y: cy)
            let star = TafaulShape.octagram(c, r * 1.12)
            ctx.fill(star, with: .color(accent.opacity(0.14)))
            ctx.stroke(star, with: .color(gold), lineWidth: 1.1)
            let ring = Path(ellipseIn: CGRect(x: c.x - r * 0.84, y: c.y - r * 0.84, width: r * 1.68, height: r * 1.68))
            ctx.stroke(ring, with: .color(accent.opacity(0.55)), lineWidth: 0.8)
            TafaulShape.sun(&ctx, c, r * 0.92, gold)
        }

        // cartouche
        let side = mx0 + r * 1.12 + 6
        let room = w - 2 * side
        let cw = min(max(room * 0.62, 120), 230)
        let ch = h * 0.66
        let cart = TafaulShape.cartouche(cx: w / 2, cy: cy, width: cw, height: ch)
        ctx.fill(cart, with: .color(accent.opacity(0.11)))
        ctx.stroke(cart, with: .color(gold), lineWidth: 1.2)
        let cartIn = TafaulShape.cartouche(cx: w / 2, cy: cy, width: cw - 7, height: ch - 7)
        ctx.stroke(cartIn, with: .color(accent.opacity(0.45)), lineWidth: 0.6)

        // lattice band on both sides (only when there is room for it)
        let leftA = side, leftB = w / 2 - cw / 2 - 5
        let rightA = w / 2 + cw / 2 + 5, rightB = w - side
        band(&ctx, leftA, leftB, cy, h, accent, gold)
        band(&ctx, rightA, rightB, cy, h, accent, gold)
    }

    private static func band(_ ctx: inout GraphicsContext, _ a: CGFloat, _ b: CGFloat, _ cy: CGFloat, _ h: CGFloat,
                             _ accent: Color, _ gold: Color) {
        let len = b - a
        guard len > h * 0.28 else { return }
        var lines = Path()
        lines.move(to: CGPoint(x: a, y: cy - h * 0.24)); lines.addLine(to: CGPoint(x: b, y: cy - h * 0.24))
        lines.move(to: CGPoint(x: a, y: cy + h * 0.24)); lines.addLine(to: CGPoint(x: b, y: cy + h * 0.24))
        ctx.stroke(lines, with: .color(gold.opacity(0.5)), lineWidth: 0.7)
        let n = max(1, Int(len / (h * 0.30)))
        let step = len / CGFloat(n)
        for i in 0..<n {
            let c = CGPoint(x: a + step * (CGFloat(i) + 0.5), y: cy)
            let d = TafaulShape.diamond(c, min(h * 0.11, step * 0.36))
            ctx.fill(d, with: .color(accent.opacity(0.22)))
            ctx.stroke(d, with: .color(gold.opacity(0.9)), lineWidth: 0.9)
        }
    }
}

// MARK: - Ayah-number badge

enum TafaulBadge {
    private static let cache: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>()
        c.countLimit = 1500
        return c
    }()

    private static func key(_ c: UIColor) -> String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        c.getRed(&r, green: &g, blue: &b, alpha: &a)
        return "\(Int(r * 255)),\(Int(g * 255)),\(Int(b * 255))"
    }

    /// side in points. filled = the «وقفت هنا» / selected ayah (solid star, white number).
    static func image(_ n: Int, side: CGFloat, ring: UIColor, ink: UIColor, filled: Bool) -> UIImage {
        let s = max(12, side.rounded())
        let k = "\(n)|\(Int(s))|\(key(ring))|\(key(ink))|\(filled ? 1 : 0)" as NSString
        if let hit = cache.object(forKey: k) { return hit }

        let fmt = UIGraphicsImageRendererFormat.default()
        fmt.opaque = false
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: s, height: s), format: fmt)
        let img = renderer.image { rc in
            let c = rc.cgContext
            let mid = CGPoint(x: s / 2, y: s / 2)
            let R = s / 2 - 0.6

            let star = UIBezierPath()
            for i in 0..<16 {
                let a = -CGFloat.pi / 2 + CGFloat(i) * CGFloat.pi / 8
                let rad = i % 2 == 0 ? R : R * 0.765
                let pt = CGPoint(x: mid.x + cos(a) * rad, y: mid.y + sin(a) * rad)
                if i == 0 { star.move(to: pt) } else { star.addLine(to: pt) }
            }
            star.close()
            star.lineJoinStyle = .round
            (filled ? ring : ring.withAlphaComponent(0.16)).setFill()
            star.fill()
            ring.setStroke()
            star.lineWidth = 1
            star.stroke()

            let ri = R * 0.60
            let circle = UIBezierPath(ovalIn: CGRect(x: mid.x - ri, y: mid.y - ri, width: ri * 2, height: ri * 2))
            (filled ? UIColor.white.withAlphaComponent(0.85) : ring.withAlphaComponent(0.55)).setStroke()
            circle.lineWidth = 0.8
            circle.stroke()

            // the number, centred on its own glyph bounds
            let str = Mushaf.digits(n)
            let digits = str.count
            let fs = s * (digits == 1 ? 0.44 : (digits == 2 ? 0.38 : 0.31))
            let font = UIFont(name: "Amiri-Bold", size: fs) ?? UIFont.boldSystemFont(ofSize: fs)
            let line = CTLineCreateWithAttributedString(NSAttributedString(string: str, attributes: [.font: font]))
            let b = CTLineGetBoundsWithOptions(line, .useGlyphPathBounds)
            c.saveGState()
            c.setFillColor((filled ? UIColor.white : ink).cgColor)
            c.textMatrix = .identity
            c.translateBy(x: 0, y: s)
            c.scaleBy(x: 1, y: -1)
            c.textPosition = CGPoint(x: mid.x - b.midX, y: s / 2 - b.midY)
            CTLineDraw(line, c)
            c.restoreGState()
        }
        img.accessibilityLabel = L("الآية {0}", n.ar)
        cache.setObject(img, forKey: k)
        return img
    }
}

// MARK: - Per-ayah data kept on this phone (UserDefaults, not synced)

/// Colour marks on ayat («علّم الآية بلون»). Key "mushaf.colormarks" = [global ayah: palette index].
final class AyahColorMarks: ObservableObject {
    static let shared = AyahColorMarks()
    static let palette: [Color] = [
        Color(red: 0.92, green: 0.27, blue: 0.27),   // red
        Color(red: 0.20, green: 0.45, blue: 0.95),   // blue
        Color(red: 0.20, green: 0.72, blue: 0.40),   // green
        Color(red: 0.97, green: 0.58, blue: 0.16),   // orange
        Color(red: 0.70, green: 0.32, blue: 0.88),   // purple
        Color(red: 0.12, green: 0.74, blue: 0.80),   // cyan
        Color(red: 0.98, green: 0.80, blue: 0.14)    // yellow
    ]
    @Published private(set) var map: [String: Int]

    init() {
        map = (UserDefaults.standard.dictionary(forKey: "mushaf.colormarks") as? [String: Int]) ?? [:]
    }
    func index(_ g: Int) -> Int? {
        guard let i = map[String(g)], i >= 0, i < AyahColorMarks.palette.count else { return nil }
        return i
    }
    func color(_ g: Int) -> Color? { index(g).map { AyahColorMarks.palette[$0] } }
    func set(_ g: Int, _ i: Int?) {
        if let i { map[String(g)] = i } else { map.removeValue(forKey: String(g)) }
        UserDefaults.standard.set(map, forKey: "mushaf.colormarks")
    }
}

/// «ملاحظتي على الآية». Key "mushaf.ayahnotes" = [global ayah: text]. Never leaves the phone.
final class AyahNotes: ObservableObject {
    static let shared = AyahNotes()
    @Published private(set) var map: [String: String]

    init() {
        map = (UserDefaults.standard.dictionary(forKey: "mushaf.ayahnotes") as? [String: String]) ?? [:]
    }
    func text(_ g: Int) -> String { map[String(g)] ?? "" }
    func set(_ g: Int, _ t: String) {
        if t.isEmpty { map.removeValue(forKey: String(g)) } else { map[String(g)] = t }
        UserDefaults.standard.set(map, forKey: "mushaf.ayahnotes")
    }
}

// MARK: - The ayah menu

final class AyahMenuModel: ObservableObject {
    static let shared = AyahMenuModel()
    @Published var g: Int? = nil
    /// a tap on an ayah must not also toggle the reader's bars
    var openedAt = Date.distantPast

    func open(_ g: Int) {
        openedAt = Date()
        self.g = g
        UISelectionFeedbackGenerator().selectionChanged()
    }
    func close() { g = nil }
}

struct AyahTafsirRequest: Identifiable {
    let g: Int
    let kind: TafsirKind
    var id: String { "\(g)-\(kind.rawValue)" }
}

struct AyahSheetPresentation: ViewModifier {
    @ViewBuilder func body(content: Content) -> some View {
        if #available(iOS 16.4, *) {
            content
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
                .presentationBackgroundInteraction(.enabled(upThrough: .medium))
        } else {
            content
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }
}

struct AyahMenuSheet: View {
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var store: Store
    @Environment(\.colorScheme) private var scheme
    @ObservedObject private var menu = AyahMenuModel.shared
    @ObservedObject private var colors = AyahColorMarks.shared
    @ObservedObject private var notes = AyahNotes.shared
    @ObservedObject private var marks = MushafMarks.shared
    @ObservedObject private var player = RecitePlayer.shared
    @ObservedObject private var stop = MushafStop.shared
    @StateObject private var openKind = VBox<TafsirKind?>(nil)
    @StateObject private var tafsirReq = VBox<AyahTafsirRequest?>(nil)
    @StateObject private var showReciters = VBox<Bool>(false)
    @StateObject private var copied = VBox<Bool>(false)

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        Group {
            if let g = menu.g { content(g, accent) } else { Color.clear }
        }
        .environment(\.layoutDirection, Lang.direction)
        .modifier(AyahSheetPresentation())
        .onChange(of: menu.g) { _ in copied.v = false }
        .sheet(item: $tafsirReq.v) { r in
            AyahTafsirSheet(startAyah: r.g, kind: r.kind)
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
        .sheet(isPresented: Binding(get: { showReciters.v }, set: { showReciters.v = $0 })) {
            ReciterPickerSheet()
                .environmentObject(theme)
                .environment(\.layoutDirection, Lang.direction)
                .environment(\.locale, Lang.locale)
        }
    }

    private func content(_ g: Int, _ accent: Color) -> some View {
        let dark = scheme == .dark
        let (s, _) = MushafData.shared.locate(g)
        return ScrollView {
            VStack(spacing: 16) {
                TafaulSurahBanner(title: "سورة " + MushafMeta.surahs[s - 1].name, accent: accent, gold: TafaulInk.gold(dark),
                                  ink: TafaulInk.ink(dark), h: 46, fontSize: 18.5)
                infoRow(g, accent)
                tafsirSection(g, accent)
                colorSection(g, accent)
                notesSection(g, accent)
                actionsSection(g, accent)
            }
            .padding(.horizontal, 16).padding(.top, 20).padding(.bottom, 12)
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if V62.reciteOn { playerBar(g, accent) }
        }
    }

    // MARK: header

    private func infoRow(_ g: Int, _ accent: Color) -> some View {
        let dark = scheme == .dark
        let (s, a) = MushafData.shared.locate(g)
        let img = TafaulBadge.image(a, side: 36, ring: UIColor(accent), ink: TafaulInk.inkUI(dark), filled: false)
        let words = MushafData.shared.split(g).text.split(separator: " ")
        let preview = words.prefix(5).joined(separator: " ") + (words.count > 5 ? "…" : "")
        let share = "﴿\(MushafData.shared.split(g).text)﴾\n[\(Mushaf.surahName(s)): \(a)]"
        return HStack(spacing: 12) {
            Image(uiImage: img)
            VStack(alignment: .leading, spacing: 3) {
                Text(verbatim: L("الآية {0}", a.ar) + " · " + L("ص {0} · الجزء {1}", MushafPages.page(of: g).ar, TafsirStore.juzOf(g).ar))
                    .font(.subheadline.weight(.bold))
                Text(verbatim: preview)
                    .font(.custom(Mushaf.font, size: 15))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer(minLength: 8)
            ShareLink(item: share) {
                Image(systemName: "square.and.arrow.up")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(accent)
                    .frame(width: 38, height: 38)
                    .background(Color.primary.opacity(0.08), in: Circle())
            }
        }
    }

    // MARK: tafsir — two options

    @ViewBuilder private func tafsirSection(_ g: Int, _ accent: Color) -> some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                tafsirChip(.moyassar, accent)
                tafsirChip(.mokhtasar, accent)
            }
            if let k = openKind.v {
                let (s, a) = MushafData.shared.locate(g)
                VStack(alignment: .leading, spacing: 10) {
                    Text(verbatim: TafsirStore.text(k, surah: s, ayah: a) ?? L("تعذّر تحميل التفسير."))
                        .font(.custom("Amiri-Regular", size: 17))
                        .lineSpacing(7)
                        .lineLimit(8)
                        .multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .environment(\.layoutDirection, .rightToLeft)
                    Button {
                        tafsirReq.v = AyahTafsirRequest(g: g, kind: k)
                    } label: {
                        Label(L("فتح التفسير كاملاً"), systemImage: "arrow.up.left.and.arrow.down.right")
                            .font(.footnote.weight(.bold))
                            .foregroundStyle(accent)
                    }
                    .buttonStyle(.plain)
                }
                .padding(14)
                .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .id(k.rawValue + "-\(g)")
            }
        }
    }

    private func tafsirChip(_ k: TafsirKind, _ accent: Color) -> some View {
        let sel = openKind.v == k
        return Button {
            withAnimation(.easeInOut(duration: 0.2)) { openKind.v = sel ? nil : k }
            TafsirStore.selected = k
        } label: {
            VStack(spacing: 5) {
                Image(systemName: k == .moyassar ? "book.closed.fill" : "text.book.closed.fill").font(.system(size: 18))
                Text(verbatim: L(k.titleKey)).font(.system(size: 13, weight: .bold)).lineLimit(1).minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12)
            .foregroundStyle(sel ? Color.white : accent)
            .background(sel ? accent : accent.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(accent.opacity(sel ? 0 : 0.35), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    // MARK: colour marks

    private func colorSection(_ g: Int, _ accent: Color) -> some View {
        let cur = colors.index(g)
        return VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: L("علّم الآية بلون")).font(.footnote.weight(.semibold)).foregroundStyle(.secondary)
            HStack(spacing: 0) {
                ForEach(0..<AyahColorMarks.palette.count, id: \.self) { i in
                    Button { pick(g, i) } label: {
                        VStack(spacing: 4) {
                            Image(systemName: "bookmark.fill")
                                .font(.system(size: 26))
                                .foregroundStyle(AyahColorMarks.palette[i])
                                .scaleEffect(cur == i ? 1.2 : 1)
                                .opacity(cur == nil || cur == i ? 1 : 0.5)
                            Circle().fill(cur == i ? AyahColorMarks.palette[i] : Color.clear).frame(width: 5, height: 5)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func pick(_ g: Int, _ i: Int) {
        let same = colors.index(g) == i
        colors.set(g, same ? nil : i)
        let has = marks.contains(g)
        if same { if has { marks.toggle(g) } } else { if !has { marks.toggle(g) } }
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }

    // MARK: note

    private func notesSection(_ g: Int, _ accent: Color) -> some View {
        let binding = Binding<String>(get: { notes.text(g) }, set: { notes.set(g, $0) })
        return VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: L("ملاحظتي على الآية")).font(.footnote.weight(.semibold)).foregroundStyle(.secondary)
            ZStack(alignment: .topLeading) {
                TextEditor(text: binding)
                    .scrollContentBackground(.hidden)
                    .padding(8)
                    .frame(height: 120)
                if notes.text(g).isEmpty {
                    Text(verbatim: L("اكتب تأملاتك أو ما استفدته من الآية…"))
                        .font(.callout)
                        .foregroundStyle(.tertiary)
                        .padding(.horizontal, 14).padding(.vertical, 16)
                        .allowsHitTesting(false)
                }
            }
            .id(g)
            .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(accent.opacity(0.25), lineWidth: 1))
            Text(verbatim: L("تُحفظ على جوالك فقط.")).font(.caption2).foregroundStyle(.secondary)
        }
    }

    // MARK: actions

    private func actionsSection(_ g: Int, _ accent: Color) -> some View {
        let isStop = stop.g == g
        let st = store
        return LazyVGrid(columns: [GridItem(.adaptive(minimum: 78), spacing: 10)], spacing: 10) {
            actionTile(isStop ? "bookmark.slash" : "bookmark.circle", isStop ? L("إزالة «وقفت هنا»") : L("وقفت هنا"), accent) {
                if isStop { stop.clear() } else { stop.set(g) }
            }
            actionTile("sparkles", L("بطاقة ستوري"), accent) {
                later { st.storyCard = StoryCardPayload.fromAyah(g) }
            }
            actionTile(copied.v ? "checkmark" : "doc.on.doc", copied.v ? L("تم النسخ") : L("نسخ"), accent) {
                let (s, a) = MushafData.shared.locate(g)
                UIPasteboard.general.string = "﴿\(MushafData.shared.split(g).text)﴾\n[\(Mushaf.surahName(s)): \(a)]"
                copied.v = true
            }
            if V62.on("hifz_enabled") {
                actionTile("brain", L("وضع الحفظ لهذه الآيات"), accent) {
                    later { st.path.append(.hifz(-MushafPages.page(of: g))) }
                }
            }
        }
    }

    private func actionTile(_ icon: String, _ title: String, _ accent: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 20)).foregroundStyle(accent)
                Text(verbatim: title).font(.system(size: 11, weight: .semibold)).lineLimit(2).multilineTextAlignment(.center)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity, minHeight: 64)
            .padding(.vertical, 6)
            .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .buttonStyle(.plain)
    }

    /// Screens that the app opens above everything (story card, hifz) need this sheet gone first.
    private func later(_ work: @escaping () -> Void) {
        menu.close()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: work)
    }

    // MARK: reciter bar

    private func playerBar(_ g: Int, _ accent: Color) -> some View {
        let active = player.cur != nil
        return HStack(spacing: 14) {
            Button { showReciters.v = true } label: {
                HStack(spacing: 4) {
                    Text(verbatim: Recite.currentReciter.shortAr).font(.caption.weight(.bold)).lineLimit(1)
                    Image(systemName: "chevron.down").font(.system(size: 9, weight: .bold))
                }
                .foregroundStyle(accent)
                .padding(.horizontal, 10).padding(.vertical, 6)
                .background(accent.opacity(0.14), in: Capsule())
            }
            .buttonStyle(.plain)
            Spacer(minLength: 4)
            HStack(spacing: 18) {
                Button { player.play(max(0, (player.cur ?? g) - 1)) } label: { Image(systemName: "backward.fill") }
                Button { if active { player.toggle() } else { player.play(g) } } label: {
                    Image(systemName: player.playing ? "pause.fill" : "play.fill")
                        .font(.system(size: 20))
                        .foregroundStyle(Color.white)
                        .frame(width: 46, height: 46)
                        .background(accent, in: Circle())
                }
                Button { player.play(min(MushafMeta.total - 1, (player.cur ?? g) + 1)) } label: { Image(systemName: "forward.fill") }
            }
            .buttonStyle(.plain)
            .foregroundStyle(accent)
            .environment(\.layoutDirection, .leftToRight)
            Spacer(minLength: 4)
            Button { player.repeatAyah.toggle() } label: {
                Image(systemName: "repeat.1").foregroundStyle(player.repeatAyah ? accent : Color.secondary)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .background(.bar)
    }
}
