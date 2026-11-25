import SwiftUI
import UIKit

// v4.4 (min iOS 16): app-only shims for iOS 17 APIs (see Shared/Compat16.swift).

enum Haptic16 { case lightImpact, success }

extension View {
    /// sensoryFeedback (iOS 17). iOS 16: the same haptic through UIKit's feedback generators when the trigger changes.
    @ViewBuilder func sensoryFeedback16<T: Equatable>(_ kind: Haptic16, trigger: T) -> some View {
        if #available(iOS 17.0, *) {
            switch kind {
            case .lightImpact: self.sensoryFeedback(.impact(weight: .light), trigger: trigger)
            case .success: self.sensoryFeedback(.success, trigger: trigger)
            }
        } else {
            self.onChange(of: trigger) { _ in
                switch kind {
                case .lightImpact: UIImpactFeedbackGenerator(style: .light).impactOccurred()
                case .success: UINotificationFeedbackGenerator().notificationOccurred(.success)
                }
            }
        }
    }

    /// .contentTransition(.symbolEffect(.replace)) (iOS 17). iOS 16: the symbol swaps without the replace animation.
    @ViewBuilder func symbolReplace16() -> some View {
        if #available(iOS 17.0, *) { self.contentTransition(.symbolEffect(.replace)) } else { self }
    }

    /// .contentTransition(.numericText(value:)) (iOS 17). iOS 16: .numericText() (iOS 16 API, same rolling digits).
    @ViewBuilder func numericText16(_ value: Double) -> some View {
        if #available(iOS 17.0, *) { self.contentTransition(.numericText(value: value)) } else { self.contentTransition(.numericText()) }
    }

    /// .contentMargins(.bottom, x, for: .scrollContent) (iOS 17). iOS 16 has the classic tab bar, whose inset the system
    /// already applies, so nothing is added.
    @ViewBuilder func scrollBottomMargin16(_ x: CGFloat) -> some View {
        if #available(iOS 17.0, *) { self.contentMargins(.bottom, x, for: .scrollContent) } else { self }
    }

    /// .scrollBounceBehavior(.basedOnSize) (iOS 16.4). iOS 16.0–16.3: the default bounce.
    @ViewBuilder func bounceBasedOnSize16() -> some View {
        if #available(iOS 16.4, *) { self.scrollBounceBehavior(.basedOnSize) } else { self }
    }
}

/// ContentUnavailableView(title, systemImage:) (iOS 17). iOS 16: the same icon + title, centred.
struct Unavailable16: View {
    let title: String
    let systemImage: String
    var body: some View {
        if #available(iOS 17.0, *) {
            ContentUnavailableView(title, systemImage: systemImage)
        } else {
            VStack(spacing: 12) {
                Image(systemName: systemImage).font(.system(size: 44)).foregroundStyle(.secondary)
                Text(verbatim: title).font(.title3.weight(.bold)).multilineTextAlignment(.center)
            }
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }
}
