
import SwiftUI

// MARK: - v3.10 b22: every Mushaf page fits the screen
//
// b21 put each page in a ScrollView; on most pages the last lines sat under the page bar and the tab bar.
// Now each page is laid out at the largest Amiri Quran size (0.5 pt steps) whose height fits the space
// between the header and the page bar, never above the user's own size (the cap). The size is found by
// laying the page out invisibly at trial sizes (the same view that is shown, so the measure is exact),
// and cached per page · screen area · cap, so swiping back and forth costs nothing.

enum MushafFit {
    /// fitted sizes; a negative value means "does not fit even at the floor" (translation pages only → scroll at the user's size)
    static var cache: [String: CGFloat] = [:]
    static let floor: CGFloat = 11        // Arabic only: the longest page on an iPhone SE needs ≈12.5 pt
    static let floorTr: CGFloat = 16      // with translation of meanings: below this, keep the user's size and scroll
    static let lineSpacing: CGFloat = 0.12 // × size (Amiri Quran's own line is already 2.45 em tall)
    static let blockSpacing: CGFloat = 0.35
    static let padH: CGFloat = 14
    static let padV: CGFloat = 4
}

/// The trial-size search for one page (an ObservableObject: this SDK's @State is a macro without its plugin here).
final class MushafFitModel: ObservableObject {
    @Published var probe: Int = 0          // the trial size in half points (0 = idle)
    @Published var result: CGFloat?
    var key = ""
    var lo = 0, hi = 0, floorK = 0, capK = 0, steps = 0
    var avail: CGFloat = 0
    var scrollsAtUserSize = false

    func begin(key: String, avail: CGFloat, cap: CGFloat, floor: CGFloat, scrolls: Bool) {
        if key == self.key, result != nil || probe != 0 { return }
        self.key = key
        if let c = MushafFit.cache[key] { result = c; probe = 0; return }
        result = nil
        self.avail = avail
        scrollsAtUserSize = scrolls
        capK = max(Int((cap * 2).rounded(.down)), 2)
        floorK = min(Int((floor * 2).rounded(.up)), capK)
        lo = floorK - 1          // largest size known to fit (floorK-1 = none yet)
        hi = capK + 1            // smallest size known not to fit
        steps = 0
        probe = capK
    }

    func measured(_ h: CGFloat, for k: Int, key: String) {
        guard key == self.key, k == probe, result == nil else { return }
        steps += 1
        let fits = h <= avail + 0.5
        if fits { lo = k } else { hi = k }
        if hi - lo <= 1 {
            if lo >= floorK { finish(CGFloat(lo) / 2) }
            else { finish(-(scrollsAtUserSize ? CGFloat(capK) / 2 : CGFloat(floorK) / 2)) }
            return
        }
        // text height grows ≈ with size², so the first guesses aim straight at the fit; then plain bisection
        var next = (lo + hi) / 2
        if steps <= 2, h > 0 {
            let est = Int((CGFloat(k) * (avail / h).squareRoot()).rounded(.down))
            next = fits ? max(est, lo + 1) : est
        }
        probe = min(max(next, lo + 1), hi - 1)
    }

    private func finish(_ v: CGFloat) {
        MushafFit.cache[key] = v
        result = v
        probe = 0
    }
}

struct MushafFitPage<Content: View>: View {
    let key: String
    let avail: CGSize
    let cap: CGFloat
    let floor: CGFloat
    let scrollsAtUserSize: Bool
    var probeOnly = false
    let content: (CGFloat) -> Content
    @StateObject private var f = MushafFitModel()
    @StateObject private var more = Box(true)

    init(key: String, avail: CGSize, cap: CGFloat, floor: CGFloat, scrollsAtUserSize: Bool, probeOnly: Bool = false,
         @ViewBuilder content: @escaping (CGFloat) -> Content) {
        self.key = key; self.avail = avail; self.cap = cap; self.floor = floor
        self.scrollsAtUserSize = scrollsAtUserSize; self.probeOnly = probeOnly; self.content = content
    }

    private var done: CGFloat? {
        if f.key == key, let r = f.result { return r }
        return MushafFit.cache[key]
    }

    var body: some View {
        ZStack(alignment: .top) {
            if !probeOnly, let s = done {
                if s > 0 {
                    content(s)
                        .frame(width: avail.width)
                        .fixedSize(horizontal: false, vertical: true)
                } else {
                    // only with translation of meanings on: the page cannot fit legibly, so it scrolls — and says so
                    ScrollView(.vertical) {
                        content(-s).frame(width: avail.width).fixedSize(horizontal: false, vertical: true)
                    }
                    .bounceBasedOnSize16()
                    .modifier(MoreBelowProbe(more: more))
                    .overlay(alignment: .bottom) {
                        if more.v {
                            Label(L("تكملة الصفحة"), systemImage: "chevron.down")
                                .font(.caption.weight(.bold))
                                .padding(.horizontal, 12).padding(.vertical, 6)
                                .background(.thinMaterial, in: Capsule())
                                .padding(.bottom, 6)
                                .allowsHitTesting(false)
                        }
                    }
                }
            }
        }
        .frame(width: avail.width, height: avail.height, alignment: .top)
        .clipped()
        .background(alignment: .top) {
            if done == nil, f.key == key, f.probe > 0 {
                let k = f.probe
                content(CGFloat(k) / 2)
                    .frame(width: avail.width)
                    .fixedSize(horizontal: false, vertical: true)
                    .background(GeometryReader { g in
                        Color.clear.onAppear { f.measured(g.size.height, for: k, key: key) }
                    })
                    .opacity(0)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
                    .id(k)
            }
        }
        .onAppear { start() }
        .onChange16(of: key) { _, _ in start() }
    }

    private func start() {
        guard avail.width > 40, avail.height > 80 else { return }
        f.begin(key: key, avail: avail.height, cap: cap, floor: floor, scrolls: scrollsAtUserSize)
    }
}


/// v4.3: onScrollGeometryChange is iOS 18+. On iOS 17 the «تكملة الصفحة» hint keeps its initial state (shown, since this
/// scrolling path is only used when the page is taller than the screen) and simply doesn't hide at the bottom.
struct MoreBelowProbe: ViewModifier {
    @ObservedObject var more: Box<Bool>
    func body(content: Content) -> some View {
        if #available(iOS 18.0, *) {
            content.onScrollGeometryChange(for: Bool.self) { g in
                g.contentOffset.y + g.containerSize.height < g.contentSize.height - 12
            } action: { _, v in more.v = v }
        } else {
            content
        }
    }
}
