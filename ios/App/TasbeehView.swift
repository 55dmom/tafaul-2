
import SwiftUI
import UIKit

final class Tasbeeh: ObservableObject {
    static let adhkar = [
        "سُبْحَانَ اللَّهِ",
        "الْحَمْدُ لِلَّهِ",
        "اللَّهُ أَكْبَرُ",
        "لاَ إِلَهَ إِلاَّ اللَّهُ",
        "أَسْتَغْفِرُ اللَّهَ",
    ]
    /// v3.2 short references (verified on dorar.net): the four words — Muslim 2137; istighfar after prayer — Muslim 591.
    static let refs = ["مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٥٩١"]
    private let d = UserDefaults.standard
    @Published var selected: Int { didSet { d.set(selected, forKey: "tsb.sel"); count = 0 } }
    @Published var target: Int { didSet { d.set(target, forKey: "tsb.target") } }
    @Published var count: Int { didSet { d.set(count, forKey: "tsb.count") } }
    @Published var total: Int { didSet { d.set(total, forKey: "tsb.total") } }
    @Published var rounds: Int { didSet { d.set(rounds, forKey: "tsb.rounds") } }
    /// v5.3: today's count for the daily goal (TsbGoal keeps it; this redraws the line).
    @Published var today: Int = TsbGoal.todayCount

    /// v3.8: the app's one instance, for a settings restore.
    static weak var current: Tasbeeh?
    func reload() {
        let d = UserDefaults.standard
        let s = min(max(d.integer(forKey: "tsb.sel"), 0), Tasbeeh.adhkar.count - 1)
        let t = d.integer(forKey: "tsb.target")
        let tt = (t == 33 || t == 100) ? t : 33
        let tot = d.integer(forKey: "tsb.total"), r = d.integer(forKey: "tsb.rounds")
        if s != selected { selected = s }
        if tt != target { target = tt }
        if tot != total { total = tot }
        if r != rounds { rounds = r }
    }

    private let tap = UIImpactFeedbackGenerator(style: .medium)
    private let done = UINotificationFeedbackGenerator()

    init() {
        let d = UserDefaults.standard
        selected = min(max(d.integer(forKey: "tsb.sel"), 0), Tasbeeh.adhkar.count - 1)
        let t = d.integer(forKey: "tsb.target")
        target = (t == 33 || t == 100) ? t : 33
        count = d.integer(forKey: "tsb.count")
        total = d.integer(forKey: "tsb.total")
        rounds = d.integer(forKey: "tsb.rounds")
        Tasbeeh.current = self
    }

    var progress: Double { Double(count) / Double(target) }

    func increment() {
        count += 1
        total += 1
        TsbGoal.tap(); today = TsbGoal.todayCount
        if count >= target {
            done.notificationOccurred(.success)
            rounds += 1
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { [weak self] in
                guard let self else { return }
                withAnimation(.easeOut(duration: 0.3)) { if self.count >= self.target { self.count = 0 } }
            }
        } else {
            tap.impactOccurred(intensity: count % 10 == 0 ? 1.0 : 0.6)
        }
        TsbShared.push(self)          // v5.0 b49: the interactive widget shows the same counter
    }

    func reset() {
        defer { TsbShared.push(self) }
        count = 0
        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
    }

    func resetAll() {
        defer { TsbShared.push(self) }
        count = 0; total = 0; rounds = 0
        UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
    }
}

final class TsbModel: ObservableObject {
    @Published var shown: TsbMedia.Shown? = nil
    @Published var markerBase: Double = 0
    @Published var entered = false
    @Published var muted = TsbAudio.shared.muted
    @Published var showSheet = false
    @Published var showScenes = false   // v5.3 scene picker
    /// v5.2 (b41): measured height of the dhikr block (to centre it between the top bar and the beads)
    @Published var textH: CGFloat = 0
    @Published var pillH: CGFloat = 0
    let flow = TsbFlow()
    var started = false
}

/// v5.2 (b41): height of the dhikr block, measured.
struct TsbPillH: PreferenceKey {      // v5.4: the totals pill's height (it is placed by its centre)
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}
struct TsbTextH: PreferenceKey {
    static var defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

/// v5.2 (b41): the window's safe-area insets (status bar / home indicator), a floor when the view's own insets read zero.
enum TsbSafe {
    static var window: UIEdgeInsets {
        let ws = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap { $0.windows }
        return (ws.first { $0.isKeyWindow } ?? ws.first)?.safeAreaInsets ?? .zero
    }
}

struct TasbeehView: View {
    /// true when pushed from Home (hide the tab bar so the scene is full screen); a bar tab keeps its bar.
    var hideBar = false
    @EnvironmentObject var t: Tasbeeh
    @StateObject private var m = TsbModel()
    private static let warm = Color(red: 0.98, green: 0.62, blue: 0.32)

    var body: some View {
        // v5.2 (b41): b40 read the insets from a reader that ignores the safe area, so they were always 0 — the dhikr sat under the
        // status bar / top buttons and the totals on the home indicator. The outer reader keeps the safe area (status bar + nav bar,
        // home indicator); the inner one fills the whole screen.
        GeometryReader { outer in
          let win = TsbSafe.window
          let top = max(outer.safeAreaInsets.top, win.top + 44)
          let bottom = max(outer.safeAreaInsets.bottom, win.bottom)
          GeometryReader { geo in
            let W = geo.size.width
            let H = geo.size.height
            let cyR: CGFloat = 0.47
            let cy = H * cyR
            // dhikr block: centred-high in the space between the top bar and the bead band; shrunk a little only if it does not fit
            let regTop = top + 8
            let bandTop = cy - W * 0.075
            let region = max(bandTop - regTop, 80)
            let th = m.textH > 0 ? m.textH : 180
            let tsc = th > region ? max(region / th, 0.72) : 1
            let ty = regTop + max(region - th * tsc, 0) * 0.3
            // totals: lifted clear of the home indicator, never into the counter
            let counterBottom = cy + W * 0.052 + 80 + 43 + 8 + 18
            let barReserve: CGFloat = hideBar ? 0 : 86   // floating glass bar height when it stays visible (tab version)
            let statsY = min(max(H - bottom - barReserve - 92, counterBottom + 42), H - bottom - barReserve - 34)   // v5.3: two-line capsule, fully above the floating bar
            ZStack(alignment: .top) {
                Color(red: 0.01, green: 0.015, blue: 0.03)
                if let s = m.shown { TsbBackground(shown: s).id(s.video).transition(.opacity) }
                LinearGradient(stops: [.init(color: .black.opacity(0.50), location: 0), .init(color: .black.opacity(0.18), location: 0.30),
                                       .init(color: .black.opacity(0.0), location: 0.46), .init(color: .black.opacity(0.10), location: 0.70),
                                       .init(color: .black.opacity(0.55), location: 1)], startPoint: .top, endPoint: .bottom)
                    .allowsHitTesting(false)
                // tap anywhere to count
                Color.clear.contentShape(Rectangle()).onTapGesture(perform: tap)
                TsbScene(flow: m.flow, markerBase: m.markerBase, target: t.target, count: t.count, cyRatio: cyR)
                    .frame(width: W, height: H)
                    .opacity(m.entered ? 1 : 0)
                textBlock
                    .frame(width: max(W - 44, 100))
                    .background(GeometryReader { g in Color.clear.preference(key: TsbTextH.self, value: g.size.height) })
                    .scaleEffect(tsc, anchor: .top)
                    .padding(.top, ty)
                    .animation(.easeInOut(duration: 0.3), value: ty)
                    .opacity(m.entered ? 1 : 0)
                    .offset(y: m.entered ? 0 : -14)
                // v5.4 (b43): no .position() here — in Arabic (RTL) it put the counter and the totals pill ~47 pt right of centre on iPhone.
                // Both now sit in the ZStack's own horizontal centre (like the dhikr text) and are moved down with padding only.
                TsbCounter(flow: m.flow, count: t.count, target: t.target)
                    .frame(width: TsbCounter.boxW, height: TsbCounter.boxH, alignment: .top)
                    .contentShape(Rectangle())
                    .onTapGesture(perform: tap)
                    .onLongPressGesture(minimumDuration: 0.5) { m.showSheet = true }
                    .scaleEffect(m.entered ? 1 : 0.9)
                    .frame(width: W)
                    .padding(.top, cy + W * 0.052 + 80 - TsbCounter.legacyHalf)
                    .opacity(m.entered ? 1 : 0)
                Button { m.showSheet = true } label: {
                    VStack(spacing: 6) {
                    TsbGoalLine(count: t.today)   // v5.3: «🔥 ٥ أيام · اليوم ٤٣ / ١٠٠»
                    HStack(spacing: 5) {
                        Text(L("الدورات"))
                        Text(verbatim: TsbGoal.num(t.rounds)).fontWeight(.semibold)     // v5.4: one digit style (the app's numerals)
                        Rectangle().fill(Color.white.opacity(0.45)).frame(width: 1, height: 12).padding(.horizontal, 6)   // v5.4: not «·» (reads as «٠»)
                        Text(L("المجموع"))
                        Text(verbatim: TsbGoal.num(t.total)).fontWeight(.semibold)
                    }
                    .font(.system(size: 14.5, weight: .medium, design: .rounded))
                    }
                    .monospacedDigit()
                    .lineLimit(1).minimumScaleFactor(0.8)
                    .foregroundColor(.white.opacity(0.84))
                    .shadow(color: .black.opacity(0.6), radius: 4, y: 1)
                    .padding(.horizontal, 16).padding(.vertical, 8)
                    .background(Capsule().fill(Color.black.opacity(0.24)))
                }
                .buttonStyle(.plain)
                .background(GeometryReader { g in Color.clear.preference(key: TsbPillH.self, value: g.size.height) })
                .frame(width: W)
                .padding(.top, statsY - (m.pillH > 0 ? m.pillH : 58) / 2)
                .opacity(m.entered ? 1 : 0)
            }
            .frame(width: W, height: H)
            .onPreferenceChange(TsbTextH.self) { v in if abs(v - m.textH) > 0.5 { m.textH = v } }
            .onPreferenceChange(TsbPillH.self) { v in if abs(v - m.pillH) > 0.5 { m.pillH = v } }
          }
          .ignoresSafeArea()
        }
        .environment(\.colorScheme, .dark)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbarColorScheme(.dark, for: .navigationBar)
        .toolbar(hideBar ? .hidden : .automatic, for: .tabBar)
            .onAppear { if hideBar { Store.shared.pushHideTabBar() } }   // onChange never fires for the initial true: the floating bar covered the bottom stats
            .onDisappear { if hideBar { Store.shared.popHideTabBar() } }
        .toolbar {
            ToolbarItemGroup(placement: .navigationBarTrailing) {
                Button { TsbShare.share(shown: m.shown, sel: sel) } label: {
                    Image(systemName: "square.and.arrow.up").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                }
                Button { m.showScenes = true } label: {
                    Image(systemName: "photo.on.rectangle").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                }
                Button { m.muted.toggle(); TsbAudio.shared.muted = m.muted } label: {
                    Image(systemName: m.muted ? "speaker.slash.fill" : "speaker.wave.2.fill").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                }
                Button { m.showSheet = true } label: {
                    Image(systemName: "slider.horizontal.3").font(.system(size: 15, weight: .semibold)).foregroundColor(.white)
                }
            }
        }
        .sheet(isPresented: $m.showSheet) {
            TsbOptionsSheet(t: t, onSelect: { i in select(i) }, onTarget: { m.markerBase = m.flow.to - Double(t.count) },
                            onReset: { t.reset(); m.markerBase = m.flow.to }, onResetAll: { t.resetAll(); m.markerBase = m.flow.to })
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $m.showScenes) {
            TsbScenePicker(current: m.shown?.id) { b in pickScene(b) }
                .presentationDetents([.large])
        }
        .onAppear(perform: start)
        .onDisappear { TsbAudio.shared.leave(); m.started = false }
    }

    private var sel: Int { min(max(t.selected, 0), Tasbeeh.adhkar.count - 1) }

    private var textBlock: some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) {
                Text(Tasbeeh.adhkar[sel])
                    .font(.custom("Amiri-Regular", size: 42))
                    .lineLimit(1).minimumScaleFactor(0.5)
                    .shadow(color: .black.opacity(0.55), radius: 10, y: 3)
                Circle().fill(TasbeehView.warm).frame(width: 5, height: 5)
                    .shadow(color: TasbeehView.warm.opacity(0.9), radius: 4)
                    .padding(.top, 8).padding(.bottom, 12)
                Text(verbatim: TsbText.translit[sel])
                    .font(.system(size: 20, weight: .bold))
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .shadow(color: .black.opacity(0.5), radius: 6, y: 2)
                if let tr = Tr.text("t\(sel)") {
                    Text(verbatim: tr)
                        .font(.system(size: 14, weight: .regular))
                        .opacity(0.74).lineLimit(2).minimumScaleFactor(0.8)
                        .fixedSize(horizontal: false, vertical: true)
                        .shadow(color: .black.opacity(0.5), radius: 5, y: 1)
                        .padding(.top, 7)
                    Text(verbatim: L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"))
                        .font(.system(size: 9, weight: .medium)).foregroundColor(Color(red: 1, green: 0.50, blue: 0.46).opacity(0.72))
                        .lineLimit(2).fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 4)
                } else {
                    Text(verbatim: Tasbeeh.refs[sel])
                        .font(.system(size: 12, weight: .medium)).opacity(0.5)
                        .padding(.top, 7)
                }
            }
            .id(sel)
            .transition(.opacity)
            HStack(spacing: 7) {
                ForEach(0..<Tasbeeh.adhkar.count, id: \.self) { i in
                    Circle().fill(Color.white.opacity(i == sel ? 0.85 : 0.25)).frame(width: i == sel ? 6 : 5, height: i == sel ? 6 : 5)
                        .frame(width: 14, height: 20).contentShape(Rectangle())
                        .onTapGesture { select(i) }
                }
            }
            .padding(.top, 12)
        }
        .foregroundColor(.white)
        .multilineTextAlignment(.center)
        .contentShape(Rectangle())
        .onTapGesture(perform: tap)
        .gesture(DragGesture(minimumDistance: 24).onEnded { v in
            guard abs(v.translation.width) > 44, abs(v.translation.width) > abs(v.translation.height) else { return }
            let n = Tasbeeh.adhkar.count
            select((sel + (v.translation.width < 0 ? 1 : n - 1)) % n)
        })
    }

    private func select(_ i: Int) {
        guard t.selected != i else { return }
        withAnimation(.easeInOut(duration: 0.35)) { t.selected = i }
        m.markerBase = m.flow.to - Double(t.count)
        UISelectionFeedbackGenerator().selectionChanged()
    }

    private func tap() {
        let before = t.count
        t.increment()
        if before + 1 >= t.target { TsbAudio.shared.complete(); m.flow.done = TsbFlow.now() } else { TsbAudio.shared.tap() }
        m.flow.tap()
    }

    private func showScene(_ s: TsbMedia.Shown) {
        withAnimation(.easeInOut(duration: 0.9)) { m.shown = s }
        UserDefaults.standard.set(s.id, forKey: "tsb.lastbg")
        TsbAudio.shared.ambient(s.sound)
    }

    /// v5.3 (b42): every entry shows at once a scene that is on the phone (downloaded or bundled) — nothing waits on the network.
    /// A picked scene (picker) wins; «تلقائي» = random / occasion as before. The wanted scene, if missing, downloads (Wi‑Fi only with the
    /// data saver on) and cross-fades in; then the Wi‑Fi background download of the other scenes continues.
    private func start() {
        if m.started { return }
        m.started = true
        m.markerBase = m.flow.to - Double(t.count)
        t.today = TsbGoal.todayCount   // a new day starts at 0
        m.flow.enter()
        withAnimation(.easeOut(duration: 0.8)) { m.entered = true }
        TsbAudio.shared.prepare()
        let last = UserDefaults.standard.string(forKey: "tsb.lastbg")
        let p = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: last, picked: TsbChoice.picked, ready: { TsbMedia.ready($0) })
        if let n = p.now { showScene(TsbMedia.shown(n)) } else if let f = TsbMedia.fallback { showScene(f) }
        let firstID = m.shown?.id
        TsbMedia.refresh { fresh in
            let q = TsbChoice.choose(fresh.isEmpty ? TsbMedia.list() : fresh, occasions: TsbScenes.occasions(), last: last, picked: TsbChoice.picked, ready: { TsbMedia.ready($0) })
            if let w = q.want ?? p.want, !TsbMedia.ready(w) {
                TsbMedia.fetch(TsbChoice.videoURL(w, dataSaver: TsbNet.dataSaver), expensive: TsbNet.autoExpensive) { f in
                    guard f != nil, m.started, m.shown?.id == firstID else { TsbPrefetch.kick(); return }
                    if let pu = w.poster, !TsbMedia.has(pu) { TsbMedia.fetch(pu, expensive: TsbNet.autoExpensive) { _ in showScene(TsbMedia.shown(w)) } } else { showScene(TsbMedia.shown(w)) }
                    if let su = w.sound, !TsbMedia.has(su) { TsbMedia.fetch(su, expensive: TsbNet.autoExpensive) { f in if f != nil, m.started, m.shown?.id == w.id { TsbAudio.shared.ambient(TsbMedia.shown(w).sound) } } }
                    TsbPrefetch.kick()
                }
            } else {
                TsbPrefetch.kick()
            }
        }
    }

    /// From the picker: show a scene that is on the phone at once; else download it now (any network — the user asked) and show it when it lands.
    private func pickScene(_ b: TsbMedia.Bg?) {
        TsbChoice.picked = b?.id ?? ""
        guard let b else {
            m.showScenes = false
            let last = m.shown?.id
            if let n = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: last, picked: "", ready: { TsbMedia.ready($0) }).now { showScene(TsbMedia.shown(n)) }
            return
        }
        if TsbMedia.ready(b) { m.showScenes = false; showScene(TsbMedia.shown(b)); return }
        TsbScenes.shared.downloadNow(b) { ok in
            if ok && TsbChoice.picked == b.id && m.started { showScene(TsbMedia.shown(b)) }
        }
    }
}
