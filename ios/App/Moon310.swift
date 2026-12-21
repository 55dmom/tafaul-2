
import SwiftUI
import UIKit

// MARK: - v3.10 «حالة القمر»: today's moon phase, computed on the phone (no network), drawn over a real NASA moon photo
// Photo: built from NASA's Lunar Reconnaissance Orbiter colour mosaic (NASA Scientific Visualization Studio, CGI Moon Kit,
// svs.gsfc.nasa.gov/4720, public domain), rendered once as a full-moon disc (Decor/moon_photo@3x.png) and shaded here.
// Purely astronomical: nothing here decides the Hijri month.

struct MoonPhotoView: View {
    let moon: MoonPhase
    let size: CGFloat
    var body: some View {
        ZStack {
            Circle().fill(Color(red: 0.05, green: 0.06, blue: 0.09))   // night disc behind, so the lit part reads with real contrast
            if let ui = DecorImages.shared.image(.asset("moon_photo")) {
                Image(uiImage: ui).resizable().interpolation(.high).scaledToFit()
                    .contrast(1.14).brightness(-0.045)   // NASA disc is pale; keep its maria/craters visible on a white sheet
            } else {
                Circle().fill(Color(white: 0.72))
            }
            MoonShadow(phase: moon.phase).fill(Color.black.opacity(0.88)).blur(radius: max(0.5, size * 0.014))
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(Color.black.opacity(0.14), lineWidth: 0.6))
        .shadow(color: Color.white.opacity(moon.illumination * 0.35), radius: size * 0.12)
        .accessibilityHidden(true)
    }
}

/// Top corner of Home (where the settings gear was). Hidden with the dashboard flag show_moon.
struct MoonButton: View {
    let fg: Color
    @StateObject private var open = Box(false)
    var body: some View {
        let m = MoonPhase.now()
        Button { open.v = true } label: {
            VStack(spacing: 3) {
                MoonPhotoView(moon: m, size: 54)
                Text(m.name).font(.system(size: 10, weight: .bold)).foregroundStyle(fg.opacity(0.85))
                    .lineLimit(1).minimumScaleFactor(0.6)
            }
            .frame(width: 74)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(L("حالة القمر") + ": " + m.name + " · " + L("الإضاءة {0}٪", m.percent.ar))
        .sheet(isPresented: $open.v) {
            MoonSheet(moon: m)
                .environment(\.layoutDirection, Lang.direction)
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
        }
    }
}

struct MoonSheet: View {
    let moon: MoonPhase
    var body: some View {
        let days = MoonPhase.daysToFull()
        VStack(spacing: 14) {
            Text(L("حالة القمر")).font(.headline).padding(.top, 18)
            MoonPhotoView(moon: moon, size: 150)
            Text(moon.name).font(.system(size: 26, weight: .heavy))
            HStack(spacing: 18) {
                Label(L("الإضاءة {0}٪", moon.percent.ar), systemImage: "sun.max")
                Label(L("أيام حتى البدر القادم: {0}", days.ar), systemImage: "moon.circle")
            }
            .font(.subheadline.weight(.semibold))
            Text(L("حساب فلكي تقريبي على جهازك، وليس لتحديد بداية الشهر الهجري."))
                .font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center).padding(.horizontal, 24)
            Text(L("صورة القمر: ناسا (NASA)")).font(.caption2).foregroundStyle(.secondary)
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
    }
}
