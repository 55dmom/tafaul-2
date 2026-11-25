import SwiftUI

// v4.4 (min iOS 16): shims for iOS 17 SwiftUI APIs. On iOS 17+ every shim calls the iOS 17 API unchanged;
// the iOS 16 branch is the closest iOS 16 equivalent (or nothing).

extension View {
    /// onChange(of:) with (old, new). iOS 17+: the native two-value onChange. iOS 16: onChange(of:perform:) — the
    /// closure captures the previous view state, so `[value]` is the old value (Apple's documented iOS 14 pattern).
    @ViewBuilder func onChange16<V: Equatable>(of value: V, _ action: @escaping (V, V) -> Void) -> some View {
        if #available(iOS 17.0, iOSApplicationExtension 17.0, *) {
            self.onChange(of: value) { o, n in action(o, n) }
        } else {
            self.onChange(of: value) { [value] n in action(value, n) }
        }
    }
}
