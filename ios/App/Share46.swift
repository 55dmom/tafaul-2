import SwiftUI

// MARK: - v4.6: share-image branding (every share card): Telegram download footer + «تطوير السالمي» in the top-left corner

enum ShareBrand {
    /// «لتحميل تطبيق تفاؤل من قناة تيليجرام: @tafaulapp» in the app language; the handle is isolated LTR so it never flips.
    static var footer: String { L("لتحميل تطبيق تفاؤل من قناة تيليجرام: {0}", "\u{2066}@tafaulapp\u{2069}") }
    static var developer: String { L("تطوير السالمي") }
}

/// The footer line: sun icon + the download text, centred, at most two lines.
struct ShareFooter: View {
    var body: some View {
        HStack(alignment: .center, spacing: 6) {
            Image(systemName: "sun.max.fill")
            Text(verbatim: ShareBrand.footer)
                .multilineTextAlignment(.center)
                .lineLimit(2)
                .minimumScaleFactor(0.8)
                .fixedSize(horizontal: false, vertical: true)
        }
        .font(.system(size: 11.5, weight: .semibold))
        .opacity(0.85)
        .frame(maxWidth: 304)
    }
}

extension View {
    /// Small muted «تطوير السالمي» in the card's physical top-left corner (whatever the language direction).
    func shareDeveloperMark() -> some View {
        overlay(alignment: Lang.direction == .rightToLeft ? .topTrailing : .topLeading) {
            Text(verbatim: ShareBrand.developer)
                .font(.system(size: 10, weight: .semibold))
                .foregroundStyle(.white.opacity(0.6))
                .lineLimit(1)
                .padding(.top, 11).padding(.horizontal, 13)
        }
    }
}
