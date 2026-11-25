import SwiftUI
import WidgetKit

// v4.4 (min iOS 16): containerBackground(for: .widget) is iOS 17. On iOS 16 a home-screen widget gets the standard
// padding (iOS 17 adds the same default content margins itself) and the background behind it; lock-screen
// (accessory) widgets get the content as is.
struct WidgetBackground16<B: View>: ViewModifier {
    @Environment(\.widgetFamily) private var family
    let bg: B
    func body(content: Content) -> some View {
        if #available(iOSApplicationExtension 17.0, iOS 17.0, *) {
            content.containerBackground(for: .widget) { bg }
        } else {
            switch family {
            case .accessoryCircular, .accessoryRectangular, .accessoryInline:
                content
            default:
                content.padding()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(bg)
            }
        }
    }
}

extension View {
    func widgetBackground16<B: View>(@ViewBuilder _ bg: () -> B) -> some View {
        modifier(WidgetBackground16(bg: bg()))
    }
}
