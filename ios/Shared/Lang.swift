import SwiftUI
import Foundation

/// v3.5: in-app language. Arabic is the source language (the keys of every table are the Arabic UI strings).
/// Tables: <code>.lproj/Localizable.strings inside the app bundle (binary plist), read directly so the
/// in-app choice wins over the phone's language. The widget reads the same files from the host app bundle.
enum AppLang: String, CaseIterable, Identifiable {
    case ar, en, zh = "zh-Hans", hi, es, fr, bn, pt, ru, id, ur, ckb, kmr
    var id: String { rawValue }

    /// The language's own name (shown in the picker in every UI language).
    var native: String {
        switch self {
        case .ar: return "العربية"
        case .en: return "English"
        case .zh: return "简体中文"
        case .hi: return "हिन्दी"
        case .es: return "Español"
        case .fr: return "Français"
        case .bn: return "বাংলা"
        case .pt: return "Português"
        case .ru: return "Русский"
        case .id: return "Bahasa Indonesia"
        case .ur: return "اردو"
        case .ckb: return "کوردی (سۆرانی)"
        case .kmr: return "کوردی (بادینی)"
        }
    }
    var rtl: Bool { self == .ar || self == .ur || self == .ckb || self == .kmr }
    var locale: Locale { Locale(identifier: rawValue) }
}

enum Lang {
    static let isExtension = Bundle.main.bundlePath.hasSuffix(".appex")

    static var current: AppLang {
        let raw = isExtension ? (SharedSettings.value("lang") as? String) : UserDefaults.standard.string(forKey: "lang")
        return raw.flatMap(AppLang.init(rawValue:)) ?? .ar
    }
    static var isArabic: Bool { current == .ar }
    /// The app's name in running text: Arabic script for ar/ur, "Tafaul" elsewhere (the logo stays «تفاؤل»).
    static var appName: String { current.rtl ? "تفاؤل 2" : "Tafaul 2" }
    static var pct: String { current == .ar ? "٪" : "%" }
    static var rtl: Bool { current.rtl }
    static var direction: LayoutDirection { current.rtl ? .rightToLeft : .leftToRight }
    static var locale: Locale { current.locale }
    /// Leading/trailing for Arabic religious text inside a left-to-right layout.
    static var arabicAlign: TextAlignment { current.rtl ? .leading : .trailing }
    static var arabicFrame: Alignment { current.rtl ? .leading : .trailing }

    static func set(_ l: AppLang) {
        SharedSettings.set(l.rawValue, "lang")
        // System texts (permission prompts from InfoPlist.strings, share sheet) follow from the next launch.
        UserDefaults.standard.set([l.rawValue], forKey: "AppleLanguages")
    }

    /// The language picker rows (settings + onboarding).
    static func pickerRows(_ selected: AppLang, _ choose: @escaping (AppLang) -> Void) -> some View {
        ForEach(AppLang.allCases) { l in
            Button { choose(l) } label: {
                HStack {
                    Text(verbatim: l.native).font(.body.weight(.semibold))
                    Spacer()
                    if l == selected { Image(systemName: "checkmark").font(.body.weight(.bold)) }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .environment(\.layoutDirection, l.rtl ? .rightToLeft : .leftToRight)
        }
    }

    private static var tables: [String: [String: String]] = [:]
    private static let lock = NSLock()

    /// v3.7: UI text overrides from content packs: Arabic UI key → language code → text. Set by the app only.
    static var overrides: [String: [String: String]] = [:]

    static func table(_ code: String) -> [String: String] {
        lock.lock(); defer { lock.unlock() }
        if let t = tables[code] { return t }
        let base = isExtension ? Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent() : Bundle.main.bundleURL
        var t: [String: String] = [:]
        for b in [base, Bundle.main.bundleURL] {
            let url = b.appendingPathComponent("\(code).lproj/Localizable.strings")
            if let d = NSDictionary(contentsOf: url) as? [String: String] { t = d; break }
        }
        tables[code] = t
        return t
    }

    /// Arabic-Indic digits → ASCII (fallback for strings that are only numbers, or a missing translation).
    static func latinDigits(_ s: String) -> String {
        var out = ""
        for ch in s.unicodeScalars {
            switch ch.value {
            case 0x0660...0x0669: out.unicodeScalars.append(Unicode.Scalar(ch.value - 0x0660 + 48)!)
            case 0x06F0...0x06F9: out.unicodeScalars.append(Unicode.Scalar(ch.value - 0x06F0 + 48)!)
            case 0x066A: out += "%"
            default: out.unicodeScalars.append(ch)
            }
        }
        return out
    }
}

/// Translate an Arabic UI string into the app language.
func L(_ key: String) -> String {
    let c = Lang.current
    // v3.7: text overrides from a downloaded content pack (app only, allow-listed UI strings, exact language only)
    if !Lang.overrides.isEmpty, let v = Lang.overrides[key]?[c.rawValue], !v.isEmpty { return v }
    if c == .ar { return key }
    return Lang.table(c.rawValue)[key] ?? (c == .kmr ? Lang.table("ckb")[key] : nil) ?? Lang.latinDigits(key)
}

/// A string whose Arabic word is shared by two meanings (e.g. «المغرب» prayer / Morocco): Arabic shows `ar`,
/// other languages look up the separate key `id`.
func LX(_ ar: String, _ id: String) -> String { Lang.isArabic ? ar : L(id) }

/// Same, with {0} {1} … placeholders.
func L(_ key: String, _ args: Any...) -> String {
    var s = L(key)
    // Singular form for languages that need it ("1 day", "1 jour"): key + "|one" when the only argument is 1.
    if Lang.current != .ar, args.count == 1, Lang.latinDigits("\(args[0])") == "1",
       let one = Lang.table(Lang.current.rawValue)[key + "|one"] { s = one }
    for (i, a) in args.enumerated() { s = s.replacingOccurrences(of: "{\(i)}", with: "\(a)") }
    return s
}
