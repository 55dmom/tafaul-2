
import SwiftUI

/// Home tile: the nearest occasion with a live countdown.
struct OccasionTile: View {
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { tl in
            let n = Occasion.upcoming(tl.date).first
            VStack(alignment: .leading, spacing: 6) {
                ThemedLabel(L("المناسبات"), symbol: "calendar.badge.clock").font(.system(size: 12, weight: .bold)).opacity(0.75)
                if let n {
                    Text(verbatim: "\(n.o.emoji) \(n.o.title)").font(.system(size: 17, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.7)
                    if let l = Occasion.left(n.date, now: tl.date) {
                        (Text(l.0.ar).font(.system(size: 30, weight: .heavy, design: .rounded)) + Text(L(" يوم")).font(.system(size: 14, weight: .bold)))
                            .contentTransition(.numericText())
                        Text(verbatim: L("و{0} ساعة", l.1.ar)).font(.system(size: 12, weight: .semibold)).opacity(0.75)
                    } else {
                        Text(L("اليوم 🎉")).font(.system(size: 26, weight: .heavy))
                    }
                }
            }
            .foregroundStyle(Palette.fg(dark: scheme == .dark))
            .frame(maxWidth: .infinity, minHeight: 128, alignment: .topLeading)
            .padding(14)
            .glassCard(24, interactive: true)
        }
    }
}

struct OccasionsScreen: View {
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        ZStack {
            ThemedBackground(category: .amal)
            ScrollView {
                TimelineView(.periodic(from: .now, by: 30)) { tl in
                    VStack(spacing: 12) {
                        ForEach(Array(Occasion.upcoming(tl.date).enumerated()), id: \.element.o) { i, e in
                            row(e.o, e.date, now: tl.date, first: i == 0, accent: accent)
                        }
                        ThemedLabel(Occasion.note, symbol: "moon.circle")
                            .font(.footnote).opacity(0.7)
                            .multilineTextAlignment(.center)
                            .padding(.top, 6)
                    }
                    .foregroundStyle(fg)
                    .padding(18)
                }
            }
        }
        .navigationTitle(L("المناسبات"))
    }

    private func row(_ o: Occasion, _ d: Date, now: Date, first: Bool, accent: Color) -> some View {
        let l = Occasion.left(d, now: now)
        return HStack(spacing: 14) {
            Text(o.emoji).font(.system(size: first ? 38 : 30))
                .frame(width: first ? 64 : 52, height: first ? 64 : 52)
                .glassCircle(tint: first ? accent.opacity(0.35) : nil)
            VStack(alignment: .leading, spacing: 3) {
                Text(o.title).font(.system(size: first ? 21 : 17, weight: .heavy))
                Text(Hijri.string(d)).font(.system(size: 13, weight: .semibold)).opacity(0.85)
                Text(Occasion.gregorian(d)).font(.system(size: 12)).opacity(0.65)
            }
            Spacer(minLength: 4)
            VStack(spacing: 0) {
                if let l {
                    Text(l.0.ar).font(.system(size: first ? 32 : 24, weight: .heavy, design: .rounded)).monospacedDigit()
                    Text(L("يوم")).font(.caption.weight(.bold)).opacity(0.75)
                    Text(verbatim: L("{0} س", l.1.ar)).font(.caption2.weight(.semibold)).opacity(0.6)
                } else {
                    Text(L("اليوم")).font(.system(size: 20, weight: .heavy)).foregroundStyle(accent)
                }
            }
            .frame(minWidth: 56)
        }
        .padding(first ? 18 : 14)
        .overlay(alignment: .topTrailing) {               // v3.10 b21: the big card carries the theme's icon
            if first {
                ThemedGlyph(symbol: "calendar.badge.clock", tile: "occasions", size: 14, weight: .bold)
                    .foregroundStyle(accent)
                    .frame(width: 30, height: 30)
                    .background(accent.opacity(0.18), in: Circle())
                    .padding(8)
            }
        }
        .glassCard(24, tint: first ? accent.opacity(0.15) : nil)
    }
}
