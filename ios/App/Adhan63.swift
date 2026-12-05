import SwiftUI
import AVFoundation
import UserNotifications

// v6.3 · The adhan voices (parity with Android «الأذان»). The same six freely-licensed recordings as Android (see Licenses/Adhan-recordings.txt).
// iOS limits a notification sound to 30 s, so the notification at the prayer time plays the first 29 s of the chosen recording
// (adhan_<id>_n.caf); the full recording plays in the app (adhan_<id>.m4a) when the user previews it or opens the app.

enum AdhanVoice: String, CaseIterable, Identifiable {
    case makkah = "makkah_haram_maghrib", madinah = "madinah_ejaz215", synagda, andrewler, malmo = "malmo_fajr", ghana = "ghana_fajr"
    var id: String { rawValue }
    var fajrOnly: Bool { self == .malmo || self == .ghana }
    static var regular: [AdhanVoice] { allCases.filter { !$0.fajrOnly } }
    static var fajr: [AdhanVoice] { allCases.filter { $0.fajrOnly } }
    var title: String {
        switch self {
        case .makkah: return L("المسجد الحرام — مكة المكرمة")
        case .madinah: return L("المسجد النبوي — المدينة المنورة")
        case .synagda: return L("مؤذن — تسجيل Adam-synagda")
        case .andrewler: return L("مؤذن — تسجيل Andrewler")
        case .malmo: return L("المركز الإسلامي في مالمو — السويد")
        case .ghana: return L("غانا — رمضان 2026")
        }
    }
    var credit: String {
        switch self {
        case .makkah: return L("أذان المغرب، تسجيل 3omar Faruq (2012) · CC BY 3.0")
        case .madinah: return L("تسجيل ejaz215 حسب وصفه · CC BY 3.0")
        case .synagda: return L("ملكية عامة · CC0")
        case .andrewler: return L("رخصة حرة · CC BY-SA 4.0")
        case .malmo: return L("المؤذن بسيم عزمي · CC BY 3.0")
        case .ghana: return L("تسجيل daSupremo · CC BY-SA 4.0")
        }
    }
    var fullURL: URL? { Bundle.main.url(forResource: "adhan_" + rawValue, withExtension: "m4a") }
    var soundName: String { "adhan_" + rawValue + "_n.caf" }
}

enum AdhanSettings {
    static var on: Bool {
        get { UserDefaults.standard.object(forKey: "adhan.on") as? Bool ?? false }   // off until the user chooses it (a sound at prayer time is an explicit opt-in)
        set { UserDefaults.standard.set(newValue, forKey: "adhan.on"); Notifications.reschedule() }
    }
    static var voice: AdhanVoice {
        get { AdhanVoice.regular.first { $0.rawValue == UserDefaults.standard.string(forKey: "adhan.voice") } ?? .makkah }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: "adhan.voice"); Notifications.reschedule() }
    }
    static var fajrVoice: AdhanVoice {
        get { AdhanVoice.fajr.first { $0.rawValue == UserDefaults.standard.string(forKey: "adhan.fajrVoice") } ?? .malmo }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: "adhan.fajrVoice"); Notifications.reschedule() }
    }
    static func enabled(_ p: Prayer) -> Bool { p != .sunrise && (UserDefaults.standard.object(forKey: "adhan.p.\(p.rawValue)") as? Bool ?? true) }
    static func setEnabled(_ p: Prayer, _ v: Bool) { UserDefaults.standard.set(v, forKey: "adhan.p.\(p.rawValue)"); Notifications.reschedule() }
    static func voice(for p: Prayer) -> AdhanVoice { p == .fajr ? fajrVoice : voice }
}

final class AdhanPreview: ObservableObject {
    static let shared = AdhanPreview()
    @Published var playing: AdhanVoice? = nil
    private var player: AVAudioPlayer?
    func toggle(_ v: AdhanVoice) {
        if playing == v { stop(); return }
        stop()
        guard let u = v.fullURL, let p = try? AVAudioPlayer(contentsOf: u) else { return }
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: [])
        try? AVAudioSession.sharedInstance().setActive(true)
        player = p; p.play(); playing = v
        DispatchQueue.main.asyncAfter(deadline: .now() + p.duration + 0.3) { [weak self] in if self?.playing == v, self?.player?.isPlaying == false { self?.stop() } }
    }
    func stop() { player?.stop(); player = nil; playing = nil }
}

struct AdhanView: View {
    @State private var on = AdhanSettings.on
    @State private var voice = AdhanSettings.voice
    @State private var fajr = AdhanSettings.fajrVoice
    @State private var perPrayer: [Int: Bool] = Dictionary(uniqueKeysWithValues: [Prayer.fajr, .dhuhr, .asr, .maghrib, .isha].map { ($0.rawValue, AdhanSettings.enabled($0)) })
    @ObservedObject private var pv = AdhanPreview.shared

    var body: some View {
        Form {
            Section {
                Toggle(L("الأذان عند دخول الوقت"), isOn: Binding(get: { on }, set: { on = $0; AdhanSettings.on = $0 }))
            } footer: {
                Text(L("يصلك إشعار بصوت الأذان عند دخول كل وقت. يسمح نظام iOS بمقطع صوتي حتى ٣٠ ثانية في الإشعار، فيُسمع أول ٢٩ ثانية منه؛ والأذان كاملًا تسمعه من هنا داخل التطبيق. صوت الإشعار يتبع وضع الجوال (الصامت/عدم الإزعاج)."))
            }
            if on {
                Section(L("الصلوات")) {
                    ForEach([Prayer.fajr, .dhuhr, .asr, .maghrib, .isha]) { p in
                        Toggle(p.title, isOn: Binding(get: { perPrayer[p.rawValue] ?? true }, set: { perPrayer[p.rawValue] = $0; AdhanSettings.setEnabled(p, $0) }))
                    }
                }
            }
            Section(L("المؤذن")) {
                ForEach(AdhanVoice.regular) { v in row(v, selected: voice == v) { voice = v; AdhanSettings.voice = v } }
            }
            Section {
                ForEach(AdhanVoice.fajr) { v in row(v, selected: fajr == v) { fajr = v; AdhanSettings.fajrVoice = v } }
            } header: { Text(L("أذان الفجر")) } footer: { Text(L("أذان الفجر فيه «الصلاة خير من النوم»، ويُسمع عند الفجر مهما كان المؤذن المختار.")) }
            Section {
                Text(L("تسجيلات بشرية حرة الترخيص (ويكيميديا كومنز: CC0 / CC BY / CC BY-SA)، مع تقليم الصمت وضبط مستوى الصوت. التفاصيل في «التراخيص».")).font(.footnote).foregroundStyle(.secondary)
            }
        }
        .navigationTitle(L("الأذان"))
        .onDisappear { pv.stop() }
    }

    private func row(_ v: AdhanVoice, selected: Bool, pick: @escaping () -> Void) -> some View {
        HStack {
            Button(action: pick) {
                HStack {
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle").foregroundStyle(selected ? Color.accentColor : .secondary)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: v.title).foregroundStyle(.primary)
                        Text(verbatim: v.credit).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                }
            }.buttonStyle(.plain)
            Button { pv.toggle(v) } label: { Image(systemName: pv.playing == v ? "stop.circle.fill" : "play.circle.fill").font(.title2) }.buttonStyle(.plain)
        }
    }
}
