
import SwiftUI
import AVFAudio
import Speech     // weak-linked (-weak_framework Speech): present on every iOS 16+, never required at launch

// v5.0 b49 «وضع الحفظ»: the ayat are shown with their words hidden; the reader recites from memory into the microphone and every
// word recognised correctly appears. Apple speech recognition, Arabic (ar-SA), on the device when the phone supports it.
// Matching is on normalised letters (no diacritics, alif/ya/waw forms folded; same rules as the Android build).
// No recogniser or no permission: «اكشف الكلمة» reveals the next word by tap. The Qur'an text is the app's verified file, unchanged.
enum HifzMatch {
    static func norm(_ s: String) -> String {
        var out = String.UnicodeScalarView()
        for u in s.unicodeScalars {
            let v = u.value
            if (0x064B...0x065F).contains(v) || (0x06D6...0x06ED).contains(v) || v == 0x0640 || (0x08F0...0x08FF).contains(v) || (0x0610...0x061A).contains(v) || v == 0x0621 { continue }
            var c = v
            switch v {
            case 0x0670, 0x0671, 0x0623, 0x0625, 0x0622, 0x0672, 0x0673: c = 0x0627
            case 0x0649, 0x0626, 0x06CC: c = 0x064A
            case 0x0629: c = 0x0647
            case 0x0624: c = 0x0648
            case 0x06A9: c = 0x0643
            default: break
            }
            if c == 0x0627 || c == 0x0648 || c == 0x064A { continue }   // loose: long vowels dropped
            if let sc = Unicode.Scalar(c), !CharacterSet.whitespacesAndNewlines.contains(sc) { out.append(sc) }
        }
        return String(out)
    }
    static func lev(_ a: [Character], _ b: [Character]) -> Int {
        if a.isEmpty { return b.count }; if b.isEmpty { return a.count }
        var d = Array(0...b.count)
        for i in 1...a.count {
            var prev = d[0]; d[0] = i
            for j in 1...b.count { let t = d[j]; d[j] = min(d[j] + 1, d[j - 1] + 1, prev + (a[i - 1] == b[j - 1] ? 0 : 1)); prev = t }
        }
        return d[b.count]
    }
    static func same(_ rec: String, _ target: String) -> Bool {
        let a = norm(rec), b = norm(target)
        if b.isEmpty { return true }
        if a.isEmpty { return false }
        if a == b { return true }
        let n = max(a.count, b.count), d = lev(Array(a), Array(b))
        return (n >= 4 && d <= 1) || (n >= 7 && d <= 2)
    }
    static func isMark(_ t: String) -> Bool { norm(t).isEmpty }
    struct Step { var pos: Int; var got: [Int]; var missed: [Int] }
    static func advance(_ targets: [String], _ from: Int, _ rec: [String]) -> Step {
        var p = from, i = 0, got: [Int] = [], missed: [Int] = []
        func skipMarks() { while p < targets.count && isMark(targets[p]) { got.append(p); p += 1 } }
        skipMarks()
        while i < rec.count && p < targets.count {
            let r = rec[i]
            if same(r, targets[p]) { got.append(p); p += 1; i += 1 }
            else if i + 1 < rec.count && norm(targets[p]).count >= 3 && same(r + rec[i + 1], targets[p]) { got.append(p); p += 1; i += 2 }
            else if p + 1 < targets.count && same(r, targets[p] + targets[p + 1]) { got += [p, p + 1]; p += 2; i += 1 }
            else if p + 2 < targets.count && i + 1 < rec.count && same(r, targets[p + 1]) && same(rec[i + 1], targets[p + 2]) { missed.append(p); got += [p + 1, p + 2]; p += 3; i += 2 }
            else { i += 1 }
            skipMarks()
        }
        return Step(pos: p, got: got, missed: missed)
    }
}

/// state: 0 hidden · 1 recited · 2 revealed by tap · 3 skipped (red)
final class HifzSession: ObservableObject {
    struct W { let g: Int; let text: String }
    let ids: [Int]
    let words: [W]
    private let marks: [Bool]
    @Published var state: [Int]
    @Published var pos = 0
    @Published var heard = ""
    private var uttFrom = 0
    init(_ ids: [Int]) {
        self.ids = ids
        words = ids.flatMap { g in MushafData.shared.split(g).text.split(separator: " ").map { W(g: g, text: String($0)) } }
        marks = words.map { HifzMatch.isMark($0.text) }
        state = Array(repeating: 0, count: words.count)
        skip()
    }
    var total: Int { marks.filter { !$0 }.count }
    var recited: Int { state.indices.filter { state[$0] == 1 && !marks[$0] }.count }
    var revealed: Int { state.filter { $0 == 2 || $0 == 3 }.count }
    var done: Bool { pos >= words.count }
    private func skip() { while pos < words.count && marks[pos] { state[pos] = 1; pos += 1 } }
    func speech(_ text: String, final: Bool) {
        heard = text
        let rec = text.split(whereSeparator: { $0 == " " || $0 == "\n" }).map(String.init)
        let st = HifzMatch.advance(words.map(\.text), uttFrom, rec)
        for i in st.got where i < state.count && state[i] == 0 { state[i] = 1 }
        for i in st.missed where i < state.count && state[i] == 0 { state[i] = 3 }
        if st.pos > pos { pos = st.pos; UIImpactFeedbackGenerator(style: .light).impactOccurred() }
        if final { uttFrom = pos }
    }
    /// «اكشف الكلمة»
    func reveal() {
        guard pos < words.count else { return }
        state[pos] = 2; pos += 1; skip(); uttFrom = pos
    }
    func restart() { state = Array(repeating: 0, count: words.count); pos = 0; uttFrom = 0; heard = ""; skip() }
}

/// Apple speech recognition (ar-SA). Each recognition request is restarted after a final result (Apple limits one request to ~1 min).
final class HifzSpeech: ObservableObject {
    @Published var listening = false
    @Published var error: String? = nil
    weak var session: HifzSession?
    private var recognizer: SFSpeechRecognizer?
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private let engine = AVAudioEngine()
    private var tapped = false
    var on: Bool { Remote.shared.flag("hifz_speech_enabled", true) }
    /// The Speech framework is weak-linked: check that the class is there before touching it.
    static var available: Bool {
        guard NSClassFromString("SFSpeechRecognizer") != nil else { return false }
        return SFSpeechRecognizer(locale: Locale(identifier: "ar-SA"))?.isAvailable ?? false
    }
    func toggle() { listening ? stop() : start() }
    func start() {
        // v5.0.1 b50: refused earlier → say so at once instead of asking again
        if NSClassFromString("SFSpeechRecognizer") != nil, [.denied, .restricted].contains(SFSpeechRecognizer.authorizationStatus()) {
            error = L("اسمح لتفاؤل باستخدام المايك من الإعدادات."); return
        }
        guard on, HifzSpeech.available else { error = L("التعرّف على الصوت غير متاح على هذا الجوال، استخدم «اكشف الكلمة»."); return }
        SFSpeechRecognizer.requestAuthorization { st in
            DispatchQueue.main.async {
                guard st == .authorized else { self.error = L("اسمح لتفاؤل باستخدام المايك من الإعدادات."); return }
                AVAudioSession.sharedInstance().requestRecordPermission { ok in
                    DispatchQueue.main.async { if ok { self.begin() } else { self.error = L("اسمح لتفاؤل باستخدام المايك من الإعدادات.") } }
                }
            }
        }
    }
    private func begin() {
        RecitePlayer.shared.stop()
        recognizer = SFSpeechRecognizer(locale: Locale(identifier: "ar-SA"))
        do {
            let s = AVAudioSession.sharedInstance()
            try s.setCategory(.record, mode: .measurement, options: .duckOthers)
            try s.setActive(true, options: .notifyOthersOnDeactivation)
            let input = engine.inputNode
            if tapped { input.removeTap(onBus: 0); tapped = false }
            // v5.0.1 b50: a 0 Hz / 0-channel input (mic busy in a call, no route) makes installTap raise an Objective-C exception,
            // which Swift cannot catch → check the format first and fall back to «اكشف الكلمة».
            let fmt = input.outputFormat(forBus: 0)
            guard fmt.sampleRate > 0, fmt.channelCount > 0 else { throw NSError(domain: "hifz", code: 1) }
            input.installTap(onBus: 0, bufferSize: 1024, format: fmt) { [weak self] b, _ in self?.request?.append(b) }
            tapped = true
            engine.prepare()
            try engine.start()
            error = nil; listening = true
            next()
        } catch { self.error = L("التعرّف يحتاج إنترنت أو حزمة العربية بدون نت. جرّب مرة ثانية أو استخدم «اكشف الكلمة»."); stop() }
    }
    private func next() {
        guard listening, let r = recognizer else { return }
        let req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        if r.supportsOnDeviceRecognition { req.requiresOnDeviceRecognition = true }
        request = req
        task = r.recognitionTask(with: req) { [weak self] res, err in
            DispatchQueue.main.async {
                guard let self else { return }
                if let res { self.session?.speech(res.bestTranscription.formattedString, final: res.isFinal) }
                if res?.isFinal == true || err != nil {
                    self.task = nil; self.request?.endAudio(); self.request = nil
                    if self.listening && !(self.session?.done ?? true) {
                        if err != nil && res == nil { self.fails += 1 } else { self.fails = 0 }
                        if self.fails >= 3 { self.error = L("التعرّف يحتاج إنترنت أو حزمة العربية بدون نت. جرّب مرة ثانية أو استخدم «اكشف الكلمة»."); self.stop() }
                        else { self.next() }
                    } else if self.session?.done ?? false { self.stop() }
                }
            }
        }
    }
    private var fails = 0
    func stop() {
        listening = false
        task?.cancel(); task = nil
        request?.endAudio(); request = nil
        if engine.isRunning { engine.stop() }
        if tapped { engine.inputNode.removeTap(onBus: 0); tapped = false }   // v5.0.1 b50: never touch the input node unless we used it
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

/// target: 0 = pick · > 0 = surah · < 0 = page (−page)
struct HifzView: View {
    let target: Int
    @EnvironmentObject var store: Store
    var body: some View {
        if target == 0 { HifzPicker() }
        else if !MushafData.shared.load() { MushafUnavailable62(title: L("وضع الحفظ")) }   // v5.0.1 b50: the text is loaded & verified first
        else if target > 0, target <= 114 { HifzRun(ids: Array(MushafData.shared.surahRange(target)), title: L("سورة {0}", Mushaf.surahName(target)), page: nil) }
        else if target < 0, -target <= MushafPages.count { HifzRun(ids: Array(MushafPages.range(-target)), title: L("صفحة {0}", (-target).ar), page: -target) }
        else { MushafUnavailable62(title: L("وضع الحفظ")) }
    }
}

/// v5.0.1 b50: shown instead of crashing when the bundled Mushaf text cannot be opened/verified.
struct MushafUnavailable62: View {
    let title: String
    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "book.closed").font(.system(size: 40)).foregroundStyle(.secondary)
            Text(verbatim: L("تعذّر فتح نص المصحف على هذا الجهاز. أعد تثبيت التطبيق.")).multilineTextAlignment(.center).padding(.horizontal, 30)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
    }
}


struct HifzPicker: View {
    @EnvironmentObject var store: Store
    var body: some View {
        List {
            Section {
                Text(verbatim: L("تظهر الآيات بدون كلمات. اقرأ من حفظك بالمايك، وكل كلمة تقولها صح تظهر.")).font(.footnote)
                if let l = MushafMarks.shared.last {
                    let p = MushafPages.page(of: l)
                    Button { store.path.append(.hifz(-p)) } label: { Label(L("صفحة {0} (آخر ما قرأت)", p.ar), systemImage: "bookmark.fill") }
                }
            }
            Section {
                ForEach([1] + Array((78...114).reversed()) + [67, 36, 18], id: \.self) { s in
                    Button { store.path.append(.hifz(s)) } label: {
                        HStack { Text(verbatim: L("سورة {0}", Mushaf.surahName(s))); Spacer(); Text(verbatim: L("آياتها {0}", MushafMeta.surahs[s - 1].ayas.ar)).font(.caption).foregroundStyle(.secondary) }
                    }
                }
            }
        }
        .navigationTitle(L("وضع الحفظ"))
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct HifzRun: View {
    let ids: [Int]; let title: String; let page: Int?
    @StateObject private var ses: HifzSession
    @StateObject private var sp = HifzSpeech()
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    @State private var barHidden = false
    init(ids: [Int], title: String, page: Int?) {
        self.ids = ids; self.title = title; self.page = page
        _ses = StateObject(wrappedValue: HifzSession(ids))
    }
    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        let green = Color(red: 0.18, green: 0.62, blue: 0.40)
        VStack(spacing: 0) {
            VStack(spacing: 6) {
                HStack {
                    Text(verbatim: L("{0} من {1} كلمة", ses.recited.ar, ses.total.ar)).font(.subheadline.weight(.bold)).foregroundStyle(green)
                    Spacer()
                    if ses.revealed > 0 { Text(verbatim: L("كُشفت {0}", ses.revealed.ar)).font(.footnote).foregroundStyle(.orange) }
                }
                ProgressView(value: ses.total == 0 ? 1 : Double(ses.recited) / Double(ses.total)).tint(green)
            }
            .padding(.horizontal, 16).padding(.vertical, 8)
            ScrollView {
                // one Text, like the mushaf page: hidden words keep their exact width (clear ink on a grey block), so the lines never jump
                Text(words(accent))
                    .font(.custom(Mushaf.font, size: 25)).lineSpacing(14)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .environment(\.layoutDirection, .rightToLeft)
                    .padding(16)
            }
            VStack(spacing: 8) {
                if ses.done {
                    Text(verbatim: L("ما شاء الله! أكملت")).font(.title3.weight(.heavy)).foregroundStyle(green)
                    Text(verbatim: L("{0} من {1} كلمة من حفظك", ses.recited.ar, ses.total.ar)).font(.subheadline)
                    HStack {
                        Button { ses.restart() } label: { Label(L("مرة ثانية"), systemImage: "arrow.counterclockwise") }.buttonStyle(.bordered)
                        if let p = page, p < MushafPages.count { Button { if !store.path.isEmpty { store.path.removeLast() }; store.path.append(.hifz(-(p + 1))) } label: { Text(verbatim: L("الصفحة التالية")) }.buttonStyle(.borderedProminent).tint(green) }
                    }
                } else {
                    if let e = sp.error { Text(verbatim: e).font(.footnote).foregroundStyle(.orange).multilineTextAlignment(.center) }
                    else if sp.listening { Text(verbatim: ses.heard.isEmpty ? L("أسمعك… اقرأ من حفظك") : ses.heard).font(.footnote).foregroundStyle(.secondary).lineLimit(2) }
                    else { Text(verbatim: speechOK ? L("اضغط المايك واقرأ") : L("اضغط «اكشف الكلمة» بعد ما تقولها")).font(.footnote).foregroundStyle(.secondary) }
                    HStack(spacing: 14) {
                        if speechOK {
                            Button { sp.session = ses; sp.toggle() } label: {
                                Image(systemName: sp.listening ? "stop.fill" : "mic.fill").font(.system(size: 26, weight: .bold)).foregroundStyle(.white)
                                    .frame(width: 66, height: 66).background(sp.listening ? Color.red : green, in: Circle())
                            }
                        }
                        Button { ses.reveal() } label: { Label(L("اكشف الكلمة"), systemImage: "eye").font(.headline) }.buttonStyle(.bordered).tint(.orange)
                    }
                }
            }
            .padding(14).frame(maxWidth: .infinity).background(.bar)
        }
        .navigationTitle(L("وضع الحفظ") + " · " + title)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { if !barHidden { barHidden = true; store.pushHideTabBar() } }   // mic panel must clear the floating glass bar
        .onDisappear { sp.stop(); if barHidden { barHidden = false; store.popHideTabBar() } }
    }
    private var speechOK: Bool { sp.on && HifzSpeech.available }
    private func words(_ accent: Color) -> AttributedString {
        var out = AttributedString()
        for i in ses.words.indices {
            let w = ses.words[i], st = ses.state[i]
            var t = AttributedString(w.text)
            switch st {
            case 0:
                t.foregroundColor = .clear
                t.backgroundColor = i == ses.pos ? accent.opacity(0.35) : Color.gray.opacity(0.25)
            case 2: t.foregroundColor = .orange
            case 3: t.foregroundColor = .red
            default: break
            }
            out += t
            if i + 1 == ses.words.count || ses.words[i + 1].g != w.g {
                var m = AttributedString(" \u{06DD}" + Mushaf.digits(MushafData.shared.locate(w.g).1) + " ")
                m.foregroundColor = accent
                out += m
            } else { out += AttributedString(" ") }
        }
        return out
    }
}
