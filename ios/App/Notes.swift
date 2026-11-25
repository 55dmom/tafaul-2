
import Foundation
import SwiftUI
import UIKit

// MARK: - v3.9 «ملاحظاتي»: personal notes. Saved on the phone (Application Support/notes.json, never UserDefaults);
// v5.1 b52: on this phone only — no account, no sync, nothing on any server.
// Shown on Home only when the dashboard turns on show_notes (default off).

struct Note: Codable, Identifiable, Equatable {
    var id: String
    var text: String
    var created: Double
    var updated: Double
    var deleted: Bool?

    var title: String {
        let first = text.split(separator: "\n", omittingEmptySubsequences: true).first.map(String.init) ?? ""
        return first.trimmingCharacters(in: .whitespaces)
    }
    var preview: String {
        let lines = text.split(separator: "\n", omittingEmptySubsequences: true).dropFirst()
        return lines.joined(separator: " ").trimmingCharacters(in: .whitespaces)
    }
}

final class NotesStore: ObservableObject {
    static let shared = NotesStore()
    /// All notes including deletion markers (kept 90 days so a delete reaches the account).
    @Published private(set) var all: [Note] = []
    var notes: [Note] { all.filter { $0.deleted != true }.sorted { $0.updated > $1.updated } }

    private let url = Backend.dir("notes").appendingPathComponent("notes.json")

    init() {
        if let d = try? Data(contentsOf: url), let list = try? JSONDecoder().decode([Note].self, from: d) { all = list }
    }

    private func save() {
        let cutoff = Date().timeIntervalSince1970 - 90 * 86400
        all.removeAll { $0.deleted == true && $0.updated < cutoff }
        if let d = try? JSONEncoder().encode(all) { try? d.write(to: url, options: .atomic) }
    }

    // MARK: edit
    @discardableResult func add(_ text: String) -> Note? {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return nil }
        let now = Date().timeIntervalSince1970
        let n = Note(id: UUID().uuidString.lowercased(), text: String(t.prefix(20000)), created: now, updated: now, deleted: nil)
        all.append(n)
        changed()
        return n
    }
    func update(_ id: String, text: String) {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let i = all.firstIndex(where: { $0.id == id }) else { return }
        if t.isEmpty { delete(id); return }
        guard all[i].text != t else { return }
        all[i].text = String(t.prefix(20000))
        all[i].updated = Date().timeIntervalSince1970
        changed()
    }
    func delete(_ id: String) {
        guard let i = all.firstIndex(where: { $0.id == id }) else { return }
        all[i].deleted = true
        all[i].text = ""
        all[i].updated = Date().timeIntervalSince1970
        changed()
    }
    private func changed() {
        save()
    }

    // v5.1 b52: notes live on this phone only (no accounts, no sync).
    func appBecameActive() {}
    private func schedulePush() {}
}

// MARK: - Screens

struct NotesView: View {
    @ObservedObject private var s = NotesStore.shared
    @StateObject private var q = Box("")
    @StateObject private var editing = Box<Note?>(nil)
    @StateObject private var adding = Box(false)

    var body: some View {
        let query = q.v.trimmingCharacters(in: .whitespaces)
        let list = s.notes.filter { query.isEmpty || plainArabic($0.text).localizedCaseInsensitiveContains(plainArabic(query)) }
        List {
            if s.notes.isEmpty {
                VStack(spacing: 10) {
                    ThemedGlyph(symbol: "note.text", size: 40).foregroundStyle(.orange)
                    Text(L("لا توجد ملاحظات بعد")).font(.headline)
                    Text(L("اضغط + لكتابة أول ملاحظة.")).font(.subheadline).foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 30)
                .listRowBackground(Color.clear)
            }
            ForEach(list) { n in
                Button { editing.v = n } label: {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(verbatim: n.title).font(.body.weight(.semibold)).lineLimit(1)
                        if !n.preview.isEmpty { Text(verbatim: n.preview).font(.subheadline).foregroundStyle(.secondary).lineLimit(2) }
                        Text(Date(timeIntervalSince1970: n.updated), format: .dateTime.day().month().hour().minute())
                            .font(.caption2).foregroundStyle(.tertiary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button(role: .destructive) { withAnimation { s.delete(n.id) } } label: { Label(L("حذف"), systemImage: "trash") }
                }
                .contextMenu {
                    Button { UIPasteboard.general.string = n.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
                    ShareLink(item: n.text) { Label(L("مشاركة كنص"), systemImage: "square.and.arrow.up") }
                    Button(role: .destructive) { withAnimation { s.delete(n.id) } } label: { Label(L("حذف"), systemImage: "trash") }
                }
            }
            Section {
                Label(L("ملاحظاتك محفوظة على جوالك فقط."), systemImage: "iphone")
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
        .searchable(text: $q.v, prompt: L("ابحث في الملاحظات"))
        .navigationTitle(L("ملاحظاتي"))
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button { adding.v = true } label: { ThemedGlyph(symbol: "plus.circle.fill", tile: "notes").font(.title3) }
                    .accessibilityLabel(L("ملاحظة جديدة"))
            }
        }
        .sheet(isPresented: $adding.v) { NoteEditor(note: nil) }
        .sheet(item: $editing.v) { n in NoteEditor(note: n) }
        .onAppear { s.appBecameActive() }
    }
}

struct NoteEditor: View {
    let note: Note?
    @StateObject private var text = Box("")
    @StateObject private var loaded = Box(false)
    @StateObject private var confirm = Box(false)
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            TextEditor(text: $text.v)
                .font(.system(size: 18))
                .padding(.horizontal, 12)
                .scrollContentBackground(.hidden)
                .navigationTitle(note == nil ? L("ملاحظة جديدة") : L("تعديل الملاحظة"))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button(L("إلغاء")) { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button(L("حفظ")) {
                            if let n = note { NotesStore.shared.update(n.id, text: text.v) } else { NotesStore.shared.add(text.v) }
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            dismiss()
                        }
                        .font(.headline)
                        .disabled(note == nil && text.v.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    if note != nil {
                        ToolbarItem(placement: .bottomBar) {
                            Button(role: .destructive) { confirm.v = true } label: { Label(L("حذف الملاحظة"), systemImage: "trash") }
                                .foregroundStyle(.red)
                        }
                    }
                }
                .confirmationDialog(L("حذف الملاحظة؟"), isPresented: $confirm.v, titleVisibility: .visible) {
                    Button(L("حذف"), role: .destructive) { if let n = note { NotesStore.shared.delete(n.id) }; dismiss() }
                    Button(L("إلغاء"), role: .cancel) {}
                }
        }
        .environment(\.layoutDirection, Lang.direction)
        .onAppear { if !loaded.v { text.v = note?.text ?? ""; loaded.v = true } }
    }
}
