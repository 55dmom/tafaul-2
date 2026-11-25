
import SwiftUI

// v5.0 b49 «زاد اليوم» (his ask, Nov 2 2:43 PM): «اسم اليوم» and «حديث اليوم» left the home screen; one home tile opens this screen with
// both cards (same content, share buttons kept) over the tasbeeh look (its scene backgrounds, no ambient sound). The label is the UI key
// «زاد اليوم», so a content pack's "texts" can rename it per language without an update. The 8 AM notification opens this screen.
enum Zad { static let title = "زاد اليوم" }

final class ZadModel: ObservableObject {
    @Published var shown: TsbMedia.Shown? = nil
    func start() {
        guard shown == nil else { return }
        let p = TsbChoice.choose(TsbMedia.list(), occasions: TsbScenes.occasions(), last: UserDefaults.standard.string(forKey: "tsb.lastbg"), picked: TsbChoice.picked, ready: { TsbMedia.ready($0) })
        if let n = p.now { shown = TsbMedia.shown(n) } else { shown = TsbMedia.fallback }
    }
}

struct ZadView: View {
    @StateObject private var m = ZadModel()
    var body: some View {
        GeometryReader { geo in
            ZStack {
                Color(red: 0.02, green: 0.016, blue: 0.05)
                if let sc = m.shown { TsbBackground(shown: sc).id(sc.video).frame(width: geo.size.width, height: geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom).clipped() }
                LinearGradient(stops: [.init(color: .black.opacity(0.6), location: 0), .init(color: .black.opacity(0.25), location: 0.35), .init(color: .black.opacity(0.7), location: 1)],
                               startPoint: .top, endPoint: .bottom).allowsHitTesting(false)
                ScrollView {
                    VStack(spacing: 16) {
                        if AsmaFeatures.day { AsmaDayCard() }
                        HadithDayCard()
                    }
                    .padding(.horizontal, 16).padding(.top, 12).padding(.bottom, 40)
                }
            }
            .ignoresSafeArea(edges: .bottom)
        }
        .environment(\.colorScheme, .dark)
        .navigationTitle(L(Zad.title))
        .navigationBarTitleDisplayMode(.inline)
        .toolbarColorScheme(.dark, for: .navigationBar)
        .onAppear { m.start() }
    }
}
