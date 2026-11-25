
import SwiftUI
import AVFoundation
import UIKit

// MARK: - Synthesized celebration pop (noise burst + falling "pop" + crackles; no instruments, no music)

enum PopSound {
    private static var player: AVAudioPlayer?
    private static let data: Data = makeWAV()

    static func play() {
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: [.mixWithOthers])
        try? AVAudioSession.sharedInstance().setActive(true)
        player = try? AVAudioPlayer(data: data)
        player?.volume = 0.9
        player?.play()
    }

    private static func makeWAV() -> Data {
        let rate = 44100.0
        let n = Int(rate * 0.55)
        var rng = SplitMix64(seed: 7)
        func noise() -> Double { Double(rng.next() % 20001) / 10000.0 - 1.0 }
        var s = [Double](repeating: 0, count: n)
        // 1) the pop: a sine sweeping down fast, very short
        var phase = 0.0
        for i in 0..<Int(rate * 0.09) {
            let t = Double(i) / rate
            let f = 160 + 900 * exp(-t * 45)
            phase += 2 * .pi * f / rate
            s[i] += sin(phase) * exp(-t * 38) * 0.9
        }
        // 2) the burst: filtered noise with a quick attack and a soft tail
        var lp = 0.0
        for i in 0..<n {
            let t = Double(i) / rate
            lp += (noise() - lp) * 0.35
            let env = min(1, t / 0.004) * exp(-t * 11)
            s[i] += lp * env * 0.55
        }
        // 3) paper crackles
        for k in 0..<14 {
            let start = Int(rate * (0.06 + Double(k) * 0.028 + Double(rng.next() % 100) / 9000))
            let len = Int(rate * 0.006)
            let amp = 0.35 * exp(-Double(k) * 0.12)
            for j in 0..<len where start + j < n {
                s[start + j] += noise() * amp * (1 - Double(j) / Double(len))
            }
        }
        let peak = s.map { abs($0) }.max() ?? 1
        var pcm = Data(capacity: n * 2)
        for v in s {
            var x = Int16(max(-1, min(1, v / peak * 0.92)) * 32767).littleEndian
            withUnsafeBytes(of: &x) { pcm.append(contentsOf: $0) }
        }
        var h = Data()
        func u32(_ v: UInt32) { var x = v.littleEndian; withUnsafeBytes(of: &x) { h.append(contentsOf: $0) } }
        func u16(_ v: UInt16) { var x = v.littleEndian; withUnsafeBytes(of: &x) { h.append(contentsOf: $0) } }
        h.append(contentsOf: Array("RIFF".utf8)); u32(UInt32(36 + pcm.count)); h.append(contentsOf: Array("WAVE".utf8))
        h.append(contentsOf: Array("fmt ".utf8)); u32(16); u16(1); u16(1); u32(UInt32(rate)); u32(UInt32(rate) * 2); u16(2); u16(16)
        h.append(contentsOf: Array("data".utf8)); u32(UInt32(pcm.count))
        return h + pcm
    }
}

// MARK: - Confetti (coloured paper pieces falling), drawn with Canvas + TimelineView

struct ConfettiPiece {
    var x: Double, y: Double          // start, in unit space
    var vx: Double, vy: Double        // unit/s
    var spin: Double, flip: Double
    var w: Double, h: Double
    var color: Color
    var delay: Double
    var circle: Bool
}

struct ConfettiView: View {
    let start: Date
    let pieces: [ConfettiPiece]
    var duration: Double = 4.2

    static func make(_ count: Int = 140) -> [ConfettiPiece] {
        let colors: [Color] = [.red, .orange, .yellow, .green, .mint, .cyan, .blue, .purple, .pink,
                               Color(red: 0.98, green: 0.80, blue: 0.40)]
        var rng = SystemRandomNumberGenerator()
        return (0..<count).map { i in
            let burst = i % 3 != 0          // two thirds burst from the middle, the rest rain from the top
            return ConfettiPiece(
                x: burst ? Double.random(in: 0.35...0.65, using: &rng) : Double.random(in: 0...1, using: &rng),
                y: burst ? 0.42 : Double.random(in: -0.25 ... -0.02, using: &rng),
                vx: burst ? Double.random(in: -0.55...0.55, using: &rng) : Double.random(in: -0.06...0.06, using: &rng),
                vy: burst ? Double.random(in: -1.25 ... -0.55, using: &rng) : Double.random(in: 0.12...0.3, using: &rng),
                spin: Double.random(in: -9...9, using: &rng),
                flip: Double.random(in: 3...11, using: &rng),
                w: Double.random(in: 7...12, using: &rng),
                h: Double.random(in: 11...19, using: &rng),
                color: colors[i % colors.count],
                delay: burst ? Double.random(in: 0...0.12, using: &rng) : Double.random(in: 0...0.9, using: &rng),
                circle: i % 9 == 0)
        }
    }

    var body: some View {
        TimelineView(.animation) { tl in
            Canvas { ctx, size in
                let t = tl.date.timeIntervalSince(start)
                for p in pieces {
                    let tt = t - p.delay
                    guard tt > 0 else { continue }
                    // linear drag towards a slow terminal fall speed: paper flutters down
                    let k = 2.6, vt = 0.2
                    let decay = (1 - exp(-k * tt)) / k
                    let x = p.x + p.vx * decay + sin(tt * 1.7 + p.flip) * 0.018
                    let y = p.y + vt * tt + (p.vy - vt) * decay
                    let px = x * size.width, py = y * size.height
                    guard py < size.height + 30 else { continue }
                    let fade = max(0, min(1, (duration - t) / 0.8))
                    var c = ctx
                    c.opacity = fade
                    c.translateBy(x: px, y: py)
                    c.rotate(by: .radians(p.spin * tt))
                    c.scaleBy(x: cos(p.flip * tt), y: 1)
                    let r = CGRect(x: -p.w / 2, y: -p.h / 2, width: p.w, height: p.h)
                    c.fill(p.circle ? Path(ellipseIn: r.insetBy(dx: 0, dy: (p.h - p.w) / 2)) : Path(roundedRect: r, cornerRadius: 2), with: .color(p.color))
                }
            }
        }
        .allowsHitTesting(false)
        .ignoresSafeArea()
    }
}

// MARK: - Celebration centre (one overlay for prayers and quit goals)

final class Celebration: ObservableObject {
    static let shared = Celebration()
    struct Item: Identifiable {
        let id = UUID()
        let title: String
        let subtitle: String?
        let reward: Phrase?
        let start = Date()
        let pieces = ConfettiView.make()
    }
    @Published var item: Item?

    /// Rewards: only the app's verified adhkar of kind dhikr / dua (never hadith, never Qur'an), short ones.
    static let rewards: [Phrase] = Phrase.all.filter { $0.category == .adhkar && ($0.kind == .dhikr || $0.kind == .dua) && $0.plainLength <= 120 }

    func fire(title: String, subtitle: String? = nil, withReward: Bool = true) {
        let reward = withReward ? Celebration.rewards.randomElement() : nil
        after = nil
        DispatchQueue.main.async {
            withAnimation(.spring(duration: 0.45, bounce: 0.35)) {
                self.item = Item(title: title, subtitle: subtitle, reward: reward)
            }
            PopSound.play()
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) { UIImpactFeedbackGenerator(style: .heavy).impactOccurred() }
        }
    }
    private var after: (() -> Void)?
    /// Runs once the popup is closed (e.g. ask for the next quit goal).
    func then(_ f: @escaping () -> Void) { after = f }
    func dismiss() {
        withAnimation(.easeOut(duration: 0.25)) { item = nil }
        if let f = after { after = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: f) }
    }
}

struct CelebrationOverlay: View {
    @EnvironmentObject var c: Celebration
    @EnvironmentObject var store: Store
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        ZStack {
            if let item = c.item {
                Color.black.opacity(0.35).ignoresSafeArea()
                    .onTapGesture { c.dismiss() }
                    .transition(.opacity)
                popup(item)
                    .padding(.horizontal, 28)
                    .transition(.scale(scale: 0.6).combined(with: .opacity))
                ConfettiView(start: item.start, pieces: item.pieces)
                    .id(item.id)
            }
        }
    }

    private func popup(_ item: Celebration.Item) -> some View {
        VStack(spacing: 14) {
            Text("🎉").font(.system(size: 54))
            Text(item.title).font(.system(size: 24, weight: .heavy)).multilineTextAlignment(.center)
            if let s = item.subtitle {
                Text(s).font(.system(size: 15, weight: .semibold)).opacity(0.8).multilineTextAlignment(.center)
            }
            if let r = item.reward {
                VStack(spacing: 8) {
                    Text(r.kind == .dua ? L("دعاء") : L("ذكر")).font(.caption.weight(.bold))
                        .padding(.horizontal, 10).padding(.vertical, 4)
                        .glassCapsule(interactive: false)
                    Text(r.text)
                        .font(store.font.font(21))
                        .multilineTextAlignment(.center)
                        .lineSpacing(6)
                        .minimumScaleFactor(0.6)
                    TranslationBlock(key: "p\(r.id)", size: 14, center: true)
                    if let src = r.source { Text(src).font(.caption).opacity(0.7) }
                }
                .padding(16)
                .frame(maxWidth: .infinity)
                .glassCard(20, interactive: false)
            }
            Button { c.dismiss() } label: {
                Text(verbatim: "الحمد لله").font(.system(size: 18, weight: .bold)).frame(maxWidth: .infinity).frame(height: 44)
            }
            .glassButtonStyle(prominent: true)
        }
        .foregroundStyle(Palette.fg(dark: scheme == .dark))
        .padding(22)
        .glassCard(32, interactive: false)
    }
}
