
import SwiftUI
import AVFAudio     // AVAudioPlayer / AVAudioSession live in AVFAudio (already linked); AVFoundation itself is not linked

// v5.0 b49 «تلاوة العفاسي»: per-ayah recordings of Sheikh Mishary Alafasy. Bundled (offline): al-Fatiha, al-Kahf, Ya-Sin, al-Mulk and
// Juz Amma (794 files, AAC 40 kbps mono, in the app's "recite" folder). Every other surah: one tap downloads it (64 kbps MP3 from
// cdn.islamic.network/quran/audio/64/ar.alafasy/<ayah number>.mp3) into Application Support/recite; it can be deleted again.
// Source and terms: Licenses/Recitation-Alafasy.txt. AVAudioPlayer (AVFAudio, already linked) — no new framework.
enum V62 {
    static func on(_ k: String) -> Bool { Remote.shared.flag(k, true) }
    static var reciteOn: Bool { on("recite_enabled") }
    /// Home tiles of 5.0 follow their feature switch as well as show_<tile>.
    static func tileOn(_ id: String) -> Bool {
        switch id {
        case "wird": return on("wird_enabled")
        case "hifz": return on("hifz_enabled")
        case "kids": return on("kids_enabled")
        case "dal": return on("dal_enabled")
        default: return true
        }
    }
}

/// No @State in this build (the SDK's State macro has no plugin here): view state lives in a small observable box.
final class VBox<T>: ObservableObject { @Published var v: T; init(_ v: T) { self.v = v } }

enum Recite {
    static let bundled: Set<Int> = Set([1, 18, 36, 67] + Array(78...114))
    static func key(_ s: Int, _ a: Int) -> String { String(format: "%03d%03d", s, a) }
    static func ayas(_ s: Int) -> Int { MushafMeta.surahs[s - 1].ayas }
    /// cdn ayah number = 1-based global index
    static func url(_ s: Int, _ a: Int) -> URL { URL(string: "https://cdn.islamic.network/quran/audio/64/ar.alafasy/\(MushafData.shared.global(s, a) + 1).mp3")! }
    static var dir: URL {
        let d = (FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? URL(fileURLWithPath: NSTemporaryDirectory())).appendingPathComponent("recite", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }
    static func file(_ s: Int, _ a: Int) -> URL? {
        if bundled.contains(s) { return Bundle.main.url(forResource: key(s, a), withExtension: "m4a", subdirectory: "recite") }
        let f = dir.appendingPathComponent(key(s, a) + ".mp3")
        return FileManager.default.fileExists(atPath: f.path) ? f : nil
    }
    static func downloaded(_ s: Int) -> Bool {
        !bundled.contains(s) && (1...ayas(s)).allSatisfy { FileManager.default.fileExists(atPath: dir.appendingPathComponent(key(s, $0) + ".mp3").path) }
    }
    static func available(_ s: Int) -> Bool { bundled.contains(s) || downloaded(s) }
    static func bytes(_ s: Int) -> Int64 {
        (1...ayas(s)).reduce(Int64(0)) { t, a in t + ((try? FileManager.default.attributesOfItem(atPath: dir.appendingPathComponent(key(s, a) + ".mp3").path)[.size] as? NSNumber)?.int64Value ?? 0) }
    }
    static func sizeLabel(_ b: Int64) -> String {
        b >= 1_000_000 ? L("{0} م.ب", String(format: "%.1f", Double(b) / 1_000_000)) : L("{0} ك.ب", String(max(1, b / 1000)))
    }
}

/// One-tap surah downloads (sequential per ayah; a failed surah can be retried; partial files are kept for the retry).
final class ReciteDownloads: ObservableObject {
    static let shared = ReciteDownloads()
    @Published var progress: [Int: Double] = [:]
    @Published var failed: Set<Int> = []
    @Published var ver = 0
    private var cancelled: Set<Int> = []
    var on: Bool { V62.on("recite_download_enabled") }

    func start(_ s: Int) {
        guard progress[s] == nil, !Recite.available(s) else { return }
        failed.remove(s); cancelled.remove(s); progress[s] = 0
        Task.detached(priority: .utility) { [weak self] in
            let n = Recite.ayas(s)
            var ok = true
            for a in 1...n {
                if self?.cancelled.contains(s) == true { ok = false; break }
                let dst = Recite.dir.appendingPathComponent(Recite.key(s, a) + ".mp3")
                if !FileManager.default.fileExists(atPath: dst.path) {
                    var got = false
                    for _ in 0..<3 {
                        if let (tmp, resp) = try? await URLSession.shared.download(from: Recite.url(s, a)),
                           (resp as? HTTPURLResponse)?.statusCode == 200,
                           ((try? FileManager.default.attributesOfItem(atPath: tmp.path)[.size] as? NSNumber)?.intValue ?? 0) > 1000 {
                            try? FileManager.default.removeItem(at: dst)
                            if (try? FileManager.default.moveItem(at: tmp, to: dst)) != nil { got = true; break }
                        }
                    }
                    if !got { ok = false; break }
                }
                let p = Double(a) / Double(n)
                await MainActor.run { self?.progress[s] = p }
            }
            await MainActor.run {
                self?.progress[s] = nil
                if !ok && self?.cancelled.contains(s) != true { self?.failed.insert(s) }
                self?.ver += 1
            }
        }
    }
    func cancel(_ s: Int) { cancelled.insert(s) }
    func delete(_ s: Int) {
        guard !Recite.bundled.contains(s) else { return }
        if RecitePlayer.shared.cur.map({ MushafData.shared.locate($0).0 }) == s { RecitePlayer.shared.stop() }
        for a in 1...Recite.ayas(s) { try? FileManager.default.removeItem(at: Recite.dir.appendingPathComponent(Recite.key(s, a) + ".mp3")) }
        ver += 1
    }
}

/// The player: one AVAudioPlayer per ayah; the basmala (al-Fatiha 1:1) before ayah 1 of every surah but al-Fatiha and at-Tawba.
final class RecitePlayer: NSObject, ObservableObject, AVAudioPlayerDelegate {
    static let shared = RecitePlayer()
    @Published var cur: Int? = nil              // global index of the ayah being recited (highlighted)
    @Published var inBasmala = false
    @Published var playing = false
    @Published var needs: Int? = nil            // a surah that must be downloaded first
    @Published var turnUntil: Date? = nil       // teaching mode: the reader's turn to repeat
    var repeatAyah: Bool {
        get { UserDefaults.standard.bool(forKey: "recite.repeat") }
        set { objectWillChange.send(); UserDefaults.standard.set(newValue, forKey: "recite.repeat") }
    }
    var continueNext: Bool {
        get { UserDefaults.standard.object(forKey: "recite.next") as? Bool ?? true }
        set { objectWillChange.send(); UserDefaults.standard.set(newValue, forKey: "recite.next") }
    }
    var teach = false
    var onlySurah = false
    var onAyahDone: ((Int) -> Void)? = nil
    var onFinished: (() -> Void)? = nil
    private var player: AVAudioPlayer?
    private var gapWork: DispatchWorkItem?

    func play(_ g: Int, teachMode: Bool = false, onlySurah: Bool = false) {
        stopAudio()
        teach = teachMode; self.onlySurah = onlySurah
        let (s, a) = MushafData.shared.locate(g)
        guard Recite.available(s) else { needs = s; cur = nil; playing = false; return }
        needs = nil
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        cur = g
        if a == 1 && s != 1 && s != 9 { inBasmala = true; start(Recite.file(1, 1)) } else { inBasmala = false; start(Recite.file(s, a)) }
    }
    private func start(_ u: URL?) {
        guard let u, let p = try? AVAudioPlayer(contentsOf: u) else { playing = false; cur = nil; return }
        p.delegate = self
        player = p
        playing = p.play()
    }
    func toggle() {
        if let p = player, cur != nil {
            if p.isPlaying { p.pause(); playing = false } else { playing = p.play() }
        } else if let g = cur { play(g, teachMode: teach, onlySurah: onlySurah) }
    }
    private func stopAudio() { gapWork?.cancel(); gapWork = nil; player?.stop(); player = nil; turnUntil = nil }
    func stop() { stopAudio(); cur = nil; playing = false; inBasmala = false; needs = nil; teach = false; onAyahDone = nil; onFinished = nil }

    func audioPlayerDidFinishPlaying(_ p: AVAudioPlayer, successfully flag: Bool) {
        DispatchQueue.main.async { self.done(p.duration) }
    }
    private func done(_ dur: TimeInterval) {
        guard let g = cur else { return }
        let (s, a) = MushafData.shared.locate(g)
        if inBasmala { inBasmala = false; start(Recite.file(s, a)); return }
        onAyahDone?(g)
        if repeatAyah && !teach { start(Recite.file(s, a)); return }
        let next: () -> Void = { [weak self] in
            guard let self else { return }
            self.turnUntil = nil
            if a < Recite.ayas(s) { self.play(g + 1, teachMode: self.teach, onlySurah: self.onlySurah) }
            else if !self.onlySurah && self.continueNext && s < 114 { self.play(g + 1, teachMode: self.teach) }
            else { let f = self.onFinished; self.stop(); f?() }
        }
        if teach {
            playing = false
            let gap = min(max(dur + 1.2, 2.5), 14)
            turnUntil = Date().addingTimeInterval(gap)
            let w = DispatchWorkItem(block: next); gapWork = w
            DispatchQueue.main.asyncAfter(deadline: .now() + gap, execute: w)
        } else { next() }
    }
}

/// The bar under the mushaf while reciting: surah · ayah, play/pause, repeat, continue to the next surah, stop.
struct RecitePlayerBar: View {
    @ObservedObject var p = RecitePlayer.shared
    @ObservedObject var dl = ReciteDownloads.shared
    let accent: Color
    var body: some View {
        if let s = p.needs {
            HStack(spacing: 10) {
                Image(systemName: "icloud.and.arrow.down").foregroundStyle(accent)
                if let pr = dl.progress[s] {
                    Text(verbatim: L("جارٍ تحميل سورة {0}… {1}", Mushaf.surahName(s), "\(Int(pr * 100).ar)٪")).font(.footnote.weight(.semibold))
                    Spacer(); ProgressView(value: pr).frame(width: 70).tint(accent)
                } else {
                    Text(verbatim: dl.failed.contains(s) ? L("تعذّر التحميل، تأكد من الإنترنت") : L("سورة {0} غير محمّلة. حمّلها مرة وحدة وتشتغل بدون نت", Mushaf.surahName(s)))
                        .font(.footnote.weight(.semibold)).fixedSize(horizontal: false, vertical: true)
                    Spacer()
                    if dl.on { Button(L("تحميل السورة")) { dl.start(s) }.buttonStyle(.borderedProminent).tint(accent).font(.footnote.weight(.bold)) }
                }
                Button { p.needs = nil } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary) }
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .background(.bar)
            .onChange(of: dl.ver) { _ in if Recite.available(s) { p.needs = nil } }
        } else if let g = p.cur {
            let (s, a) = MushafData.shared.locate(g)
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: L("مشاري العفاسي")).font(.caption2.weight(.semibold)).foregroundStyle(.secondary)
                    Text(verbatim: p.inBasmala ? L("البسملة") : Mushaf.place(g)).font(.footnote.weight(.bold)).lineLimit(1)
                }
                Spacer()
                Button { p.repeatAyah.toggle() } label: { Image(systemName: "repeat.1").foregroundStyle(p.repeatAyah ? accent : .secondary) }
                    .accessibilityLabel(p.repeatAyah ? L("تكرار الآية: يعمل") : L("تكرار الآية: متوقف"))
                Button { p.toggle() } label: { Image(systemName: p.playing ? "pause.circle.fill" : "play.circle.fill").font(.system(size: 34)).foregroundStyle(accent) }
                Button { p.continueNext.toggle() } label: { Image(systemName: p.continueNext ? "forward.end.circle" : "stop.circle").foregroundStyle(p.continueNext ? accent : .secondary) }
                    .accessibilityLabel(p.continueNext ? L("بعد السورة: التالية") : L("بعد السورة: توقف"))
                Button { p.stop() } label: { Image(systemName: "xmark").foregroundStyle(.secondary) }
            }
            .padding(.horizontal, 16).padding(.vertical, 8)
            .background(.bar)
            .environment(\.layoutDirection, Lang.direction)
            .id(s * 1000 + a)
        }
    }
}

/// «تلاوات العفاسي»: what is on the phone, and one-tap download / delete per surah.
struct ReciteDownloadsView: View {
    @ObservedObject var dl = ReciteDownloads.shared
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        let total = (1...114).reduce(Int64(0)) { $0 + (Recite.downloaded($1) ? Recite.bytes($1) : 0) }
        List {
            Section {
                Text(verbatim: L("المضمّنة في التطبيق تعمل بدون نت: الفاتحة، الكهف، يس، الملك، وجزء عمّ. وباقي السور تحمّلها مرة وحدة وتبقى على جوالك.")).font(.footnote)
                Text(verbatim: L("المحمّل على جوالك: {0}", Recite.sizeLabel(total))).font(.footnote.weight(.semibold)).foregroundStyle(.secondary)
            }
            Section {
                ForEach(1...114, id: \.self) { s in row(s, accent) }
            }
        }
        .navigationTitle(L("تلاوات العفاسي"))
        .navigationBarTitleDisplayMode(.inline)
        .id(dl.ver)
    }
    @ViewBuilder private func row(_ s: Int, _ accent: Color) -> some View {
        HStack(spacing: 12) {
            Text(verbatim: s.ar).font(.caption.weight(.bold)).frame(width: 30, height: 30).background(accent.opacity(0.12), in: Circle())
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: Mushaf.surahName(s)).font(.body.weight(.semibold))
                Group {
                    if Recite.bundled.contains(s) { Text(verbatim: L("مضمّنة في التطبيق")) }
                    else if let p = dl.progress[s] { Text(verbatim: L("جارٍ التحميل… {0}", "\(Int(p * 100).ar)٪")) }
                    else if Recite.downloaded(s) { Text(verbatim: L("محمّلة · {0}", Recite.sizeLabel(Recite.bytes(s)))) }
                    else if dl.failed.contains(s) { Text(verbatim: L("تعذّر التحميل، تأكد من الإنترنت")) }
                    else { Text(verbatim: L("غير محمّلة")) }
                }.font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            if Recite.bundled.contains(s) || Recite.downloaded(s) {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
                if Recite.downloaded(s) { Button { dl.delete(s) } label: { Image(systemName: "trash").foregroundStyle(.red) }.buttonStyle(.borderless) }
            } else if dl.progress[s] != nil {
                Button { dl.cancel(s) } label: { Image(systemName: "stop.circle").foregroundStyle(.secondary) }.buttonStyle(.borderless)
            } else if dl.on {
                Button { dl.start(s) } label: { Image(systemName: "icloud.and.arrow.down").foregroundStyle(accent) }.buttonStyle(.borderless)
            }
        }
    }
}
