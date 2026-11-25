
import Foundation
import SwiftUI
import UIKit
import CoreText

// MARK: - v3.9: published content goes to its native place («كل شي يروح لصنفه»)

/// Adhkar → the built-in sessions or a new sub-category inside الأذكار; duas → «دعائي»; poems → «أبيات الشعر».
/// Only data is merged: the Arabic text exactly as published, its source, its translations. Items of a religious type
/// without a source were already dropped by ServerItem; Qur'an items are never accepted from a pack.
enum NativeMerge {
    static func apply(_ sections: [ServerSection]) {
        var dhikr: [Dhikr] = [], duas: [Dhikr] = [], groups: [ServerSection] = []
        var tr: [String: [String: String]] = [:]
        for s in sections {
            switch s.placement {
            case .adhkar(let time):
                for i in s.items where i.kind == .dhikr || i.kind == .dua || i.kind == .hadith {
                    if let x = make(i, section: s, time: time) { dhikr.append(x); if !i.translations.isEmpty { tr[x.id] = i.translations } }
                }
            case .duas:
                for i in s.items where i.kind == .dua || i.kind == .dhikr {
                    if let x = make(i, section: s, time: "dua") { duas.append(x); if !i.translations.isEmpty { tr[x.id] = i.translations } }
                }
            case .adhkarGroup: groups.append(s)
            case .poems, .home: break
            }
        }
        Tr.extra = tr
        AdhkarStore.shared.setServer(dhikr: dhikr, duas: duas, groups: groups)
    }

    static func make(_ i: ServerItem, section s: ServerSection, time: String) -> Dhikr? {
        var o: [String: Any] = ["id": "srv.\(s.id).\(i.id)", "time": time, "text": i.ar, "count": i.count ?? 1,
                                "kind": i.kind == .dua ? "dua" : (i.kind == .hadith ? "hadith" : "dhikr")]
        if let src = i.source { o["source"] = src; o["ref"] = src }
        if time == "dua" { o["category"] = s.title.text }
        if let n = i.note?.text { o["note"] = n }
        guard let data = try? JSONSerialization.data(withJSONObject: o) else { return nil }
        return try? JSONDecoder().decode(Dhikr.self, from: data)
    }

    /// Poems from packs (placement .poems), shown under the built-in verses.
    static func poems(_ r: Remote) -> [ServerItem] {
        r.ui.sections.values.sorted { $0.id < $1.id }.filter { $0.placement == .poems }
            .flatMap { $0.items.filter { $0.kind == .poetry || $0.kind == .text } }
    }
}

/// Fonts from packs: downloaded once (https, SHA-256 checked, TrueType/OpenType only), kept in Application Support,
/// registered for this app's process with CTFontManagerRegisterFontsForURL. A font is data; nothing in it runs as code.
enum FontRegistry {
    struct Entry: Identifiable, Equatable { let id: String; let name: LText; let ps: String }
    private(set) static var fonts: [Entry] = []
    private static var downloading = Set<String>()
    private static let dir = Backend.dir("remote/fonts")

    private static func file(_ f: ServerFontInfo) -> URL { dir.appendingPathComponent(f.id + "-" + String(f.sha256.prefix(12)) + ".font") }

    static func update(_ list: [ServerFontInfo], remote: Remote) {
        var out: [Entry] = []
        for f in list {
            let u = file(f)
            if let data = try? Data(contentsOf: u), Backend.sha256(data) == f.sha256, let ps = register(u) {
                out.append(Entry(id: f.id, name: f.name, ps: ps))
            } else if !downloading.contains(f.id) {
                downloading.insert(f.id)
                Backend.packSession.dataTask(with: f.url) { data, resp, _ in
                    DispatchQueue.main.async {
                        downloading.remove(f.id)
                        guard let data, (resp as? HTTPURLResponse)?.statusCode == 200, data.count <= 6_000_000,
                              Backend.sha256(data) == f.sha256, isFont(data) else { return }
                        try? data.write(to: u, options: .atomic)
                        update(list, remote: remote)
                        remote.fontsChanged()
                        Store.shared.objectWillChange.send()
                    }
                }.resume()
            }
        }
        fonts = out
        applySelection()
    }

    static func isFont(_ d: Data) -> Bool {
        guard d.count > 12 else { return false }
        let m = [UInt8](d.prefix(4))
        return m == [0, 1, 0, 0] || m == Array("OTTO".utf8) || m == Array("true".utf8)
    }

    private static func register(_ u: URL) -> String? {
        guard let descs = CTFontManagerCreateFontDescriptorsFromURL(u as CFURL) as? [CTFontDescriptor], let d = descs.first,
              let ps = CTFontDescriptorCopyAttribute(d, kCTFontNameAttribute) as? String, !ps.isEmpty else { return nil }
        if UIFont(name: ps, size: 12) == nil {
            CTFontManagerRegisterFontsForURL(u as CFURL, .process, nil)
        }
        return UIFont(name: ps, size: 12) != nil ? ps : nil
    }

    /// The font the user picked from a pack ("font.server"), or nil.
    static var selected: String? { UserDefaults.standard.string(forKey: "font.server") }
    static func select(_ id: String?) {
        if let id { UserDefaults.standard.set(id, forKey: "font.server") } else { UserDefaults.standard.removeObject(forKey: "font.server") }
        applySelection()
    }
    static func applySelection() {
        AppFont.custom = selected.flatMap { s in fonts.first { $0.id == s }?.ps }
    }
}
