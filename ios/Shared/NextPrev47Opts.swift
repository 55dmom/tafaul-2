
import Foundation

// MARK: - v4.7: «القادم والماضي» options, shared app → widget (SharedSettings key "np.opts"): seconds, previous-prayer row, iqama countdown

struct NPOptions {
    var seconds = true, prev = true, iqama = true
    static var stored: NPOptions {
        let d = SharedSettings.value("np.opts") as? [String: Any] ?? [:]
        return NPOptions(seconds: d["seconds"] as? Bool ?? true, prev: d["prev"] as? Bool ?? true, iqama: d["iqama"] as? Bool ?? true)
    }
    func save() { SharedSettings.set(["seconds": seconds, "prev": prev, "iqama": iqama], "np.opts") }
}

