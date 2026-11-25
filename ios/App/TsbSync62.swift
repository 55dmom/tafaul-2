
import SwiftUI
import WidgetKit

// v5.0 b49: the app's side of the shared tasbeeh counter (see Shared/TsbShared62.swift).
extension TsbShared {
    private static var work: DispatchWorkItem?
    /// The app's counter changed: publish it to the widget (debounced).
    static func push(_ t: Tasbeeh) {
        work?.cancel()
        let w = DispatchWorkItem {
            let now = Date().timeIntervalSince1970
            save(State(count: t.count, total: t.total, rounds: t.rounds, target: t.target, sel: t.selected, at: now))
            UserDefaults.standard.set(now, forKey: "tsb.kc.at")
            if Remote.shared.flag("widget_tasbeeh_enabled", true) { WidgetCenter.shared.reloadTimelines(ofKind: "TsbTap62") }
        }
        work = w
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.8, execute: w)
    }
    /// Back in the app: taps made on the widget since the app's last write become the app's counter.
    static func pull(_ t: Tasbeeh) {
        guard let s = state(), s.at > UserDefaults.standard.double(forKey: "tsb.kc.at") + 0.5 else { return }
        UserDefaults.standard.set(s.at, forKey: "tsb.kc.at")
        if s.total >= t.total {
            let delta = min(s.total - t.total, 2000)
            if s.sel != t.selected, (0..<Tasbeeh.adhkar.count).contains(s.sel) { t.selected = s.sel }
            t.count = s.count; t.total = s.total; t.rounds = s.rounds
            for _ in 0..<delta { TsbGoal.tap() }          // the daily tasbeeh goal counts widget taps too
            t.today = TsbGoal.todayCount
        }
    }
}
