
import SwiftUI

// MARK: - v4.1 b24 «وقفت هنا»: one reading-stop mark in the Mushaf (separate from the bookmarks).
// Saved on this phone only (UserDefaults "mushaf.stop" = global ayah index, "mushaf.stopAt" = when). Not in SyncKeys.
// The Qur'an text is never changed: the mark is a small ribbon DRAWN above the ayah-end ornament by a TextRenderer
// that first draws every line exactly as SwiftUI laid it out (same glyphs, same colours, same layout).

final class MushafStop: ObservableObject {
    static let shared = MushafStop()
    @Published private(set) var g: Int?

    init() {
        let v = UserDefaults.standard.object(forKey: "mushaf.stop") as? Int
        g = (v ?? -1) >= 0 && (v ?? -1) < MushafMeta.total ? v : nil
    }
    func set(_ ayah: Int) {
        guard ayah >= 0, ayah < MushafMeta.total else { return }
        g = ayah
        UserDefaults.standard.set(ayah, forKey: "mushaf.stop")
        UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "mushaf.stopAt")
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
    }
    func clear() {
        g = nil
        UserDefaults.standard.removeObject(forKey: "mushaf.stop")
        UserDefaults.standard.removeObject(forKey: "mushaf.stopAt")
    }
    var page: Int? { g.map { MushafPages.page(of: $0) } }
    /// «البقرة ٢٥٥ — ص ٤٢»
    var label: String? {
        guard let g else { return nil }
        let (s, a) = MushafData.shared.locate(g)
        return L("{0} {1} — ص {2}", Mushaf.surahName(s), a.ar, MushafPages.page(of: g).ar)
    }
}

/// Marks the ayah-end ornament of the stopped ayah inside a Text (an attribute only; no visual change by itself).
@available(iOS 18.0, *)
struct StopMarkAttr: TextAttribute {}

/// Draws the text unchanged, then a small ribbon above the marked ayah-end ornament.
@available(iOS 18.0, *)
struct StopMarkRenderer: TextRenderer {
    var tint: Color

    func draw(layout: Text.Layout, in ctx: inout GraphicsContext) {
        for line in layout { ctx.draw(line) }          // the Qur'an text exactly as laid out
        for line in layout {
            var box: CGRect? = nil
            var em: CGFloat = 0
            var baseline: CGFloat = 0
            for run in line where run[StopMarkAttr.self] != nil {
                let b = run.typographicBounds
                let h = b.ascent + b.descent
                guard h > 0 else { continue }
                let e = h / 2.449                     // Amiri Quran: ascent 1.815 + descent 0.634 em
                if b.width < e * 0.5 { continue }      // the spaces around the ornament
                if e > em { em = e; baseline = b.origin.y }
                let r = CGRect(x: b.origin.x, y: b.origin.y - b.ascent, width: b.width, height: h)
                box = box.map { $0.union(r) } ?? r
            }
            guard let r = box, em > 0 else { continue }
            // the ornament reaches ≈0.70 em above the baseline; the ribbon hangs in the free space above it
            let w = max(5, em * 0.30), h = w * 1.55
            let x = r.midX - w / 2
            let y = baseline - em * 0.80 - h
            var p = Path()
            p.move(to: CGPoint(x: x, y: y))
            p.addLine(to: CGPoint(x: x + w, y: y))
            p.addLine(to: CGPoint(x: x + w, y: y + h))
            p.addLine(to: CGPoint(x: x + w / 2, y: y + h - w * 0.45))
            p.addLine(to: CGPoint(x: x, y: y + h))
            p.closeSubpath()
            ctx.fill(p, with: .color(tint.opacity(0.85)))
            break
        }
    }
}

/// Applies StopMarkRenderer only to the Text that holds the «وقفت هنا» ayah; every other block renders as before.
struct StopMarkMod: ViewModifier {
    let on: Bool
    let tint: Color
    @ViewBuilder func body(content: Content) -> some View {
        // v4.3: TextRenderer is iOS 18+; on iOS 17 the ornament carries a light tint instead (see Mushaf.arabicText).
        if on, #available(iOS 18.0, *) { content.textRenderer(StopMarkRenderer(tint: tint)) } else { content }
    }
}
