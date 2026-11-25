import SwiftUI
import UIKit
import Photos

// v4.1 b25: direct share buttons — واتساب · انستجرام · سناب شات · المزيد
// WhatsApp image: UIDocumentInteractionController + .wai + net.whatsapp.image (WhatsApp's documented route).
// WhatsApp text: whatsapp://send?text=…
// Instagram image: save to Photos (add-only) → instagram://library?LocalIdentifier=… (opens the composer with that photo).
//   Stories need a Facebook App ID (instagram-stories://share?source_application=…), so they are not offered.
// Snapchat: no SDK here → the system sheet with the image (Snapchat is listed there when installed).
// Each app button appears only when canOpenURL answers yes (schemes in LSApplicationQueriesSchemes). «المزيد» always.

enum SocialShare {
    enum App: String, CaseIterable, Identifiable { case whatsapp, instagram, snapchat; var id: String { rawValue } }

    static func installed(_ a: App) -> Bool {
        guard let u = URL(string: a.rawValue + "://") else { return false }
        return UIApplication.shared.canOpenURL(u)
    }

    /// The app buttons shown for this payload, in display order.
    static func apps(image: Bool) -> [App] {
        App.allCases.filter { a in
            if a == .instagram && !image { return false }      // Instagram takes no text
            return installed(a)
        }
    }

    // MARK: presenting from SwiftUI

    @MainActor static func topVC() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let win = scenes.flatMap { $0.windows }.first { $0.isKeyWindow } ?? scenes.first?.windows.first
        var vc = win?.rootViewController
        while let p = vc?.presentedViewController, !p.isBeingDismissed { vc = p }
        return vc
    }

    @MainActor static func systemSheet(_ items: [Any]) {
        guard let vc = topVC() else { return }
        let a = UIActivityViewController(activityItems: items, applicationActivities: nil)
        if let pop = a.popoverPresentationController {
            pop.sourceView = vc.view
            pop.sourceRect = CGRect(x: vc.view.bounds.midX, y: vc.view.bounds.maxY - 80, width: 1, height: 1)
        }
        vc.present(a, animated: true)
    }

    // MARK: WhatsApp

    private static let urlSafe = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
    static func enc(_ s: String) -> String { s.addingPercentEncoding(withAllowedCharacters: urlSafe) ?? "" }

    @MainActor static func whatsappText(_ t: String) {
        guard let u = URL(string: "whatsapp://send?text=" + enc(t)) else { systemSheet([t]); return }
        UIApplication.shared.open(u, options: [:]) { ok in if !ok { Task { @MainActor in systemSheet([t]) } } }
    }

    @MainActor private static var doc: UIDocumentInteractionController?     // must stay alive while the menu is up

    @MainActor static func whatsappImage(_ img: UIImage) {
        guard let data = img.jpegData(compressionQuality: 0.92), let vc = topVC() else { systemSheet([img]); return }
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("wa", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let url = dir.appendingPathComponent("tafaul.wai")
        do { try data.write(to: url, options: .atomic) } catch { systemSheet([img]); return }
        let d = UIDocumentInteractionController(url: url)
        d.uti = "net.whatsapp.image"
        doc = d
        let r = CGRect(x: vc.view.bounds.midX, y: vc.view.bounds.maxY - 80, width: 1, height: 1)
        if !d.presentOpenInMenu(from: r, in: vc.view, animated: true) { doc = nil; systemSheet([img]) }
    }

    // MARK: Instagram

    enum IGResult { case opened, denied, failed }

    @MainActor static func instagram(_ img: UIImage, done: @escaping @MainActor (IGResult) -> Void) {
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { st in
            guard st == .authorized || st == .limited else { Task { @MainActor in done(.denied) }; return }
            final class IDBox: @unchecked Sendable { var id: String? }
            let box = IDBox()
            PHPhotoLibrary.shared().performChanges({
                box.id = PHAssetChangeRequest.creationRequestForAsset(from: img).placeholderForCreatedAsset?.localIdentifier
            }) { ok, _ in
                Task { @MainActor in
                    guard ok, let id = box.id,
                          let u = URL(string: "instagram://library?LocalIdentifier=" + enc(id)) else { done(.failed); return }
                    UIApplication.shared.open(u, options: [:]) { opened in
                        Task { @MainActor in done(opened ? .opened : .failed) }
                    }
                }
            }
        }
    }
}

/// The round buttons row. `image` or `text` is the payload; `items` is what «المزيد» hands the system sheet.
struct SocialShareRow: View {
    let image: UIImage?
    let text: String?
    var items: [Any]
    var showMore = true
    @StateObject private var alert = Box<String?>(nil)
    @StateObject private var busy = Box<Bool>(false)

    var body: some View {
        let apps = SocialShare.apps(image: image != nil)
        Group { if !apps.isEmpty || showMore { row(apps) } }
            .disabled(busy.v)
            .alert(L("تعذّر الحفظ في الصور"), isPresented: Binding(get: { alert.v != nil }, set: { if !$0 { alert.v = nil } })) {
                Button(L("الإعدادات")) {
                    if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                }
                Button(L("إغلاق"), role: .cancel) {}
            } message: { Text(verbatim: alert.v ?? "") }
    }

    private func row(_ apps: [SocialShare.App]) -> some View {
        HStack(alignment: .top, spacing: 18) {
            ForEach(apps) { a in
                button(a)
            }
            if showMore {
                round(L("المزيد"), bg: AnyShapeStyle(Color.primary.opacity(0.12)), fg: .primary, symbol: "ellipsis") {
                    SocialShare.systemSheet(items)
                }
            }
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder private func button(_ a: SocialShare.App) -> some View {
        switch a {
        case .whatsapp:
            round(L("واتساب"), bg: AnyShapeStyle(Color(red: 0.145, green: 0.827, blue: 0.4)), fg: .white, symbol: "message.fill") {
                if let img = image { SocialShare.whatsappImage(img) } else if let t = text { SocialShare.whatsappText(t) }
            }
        case .instagram:
            round(L("انستجرام"), bg: AnyShapeStyle(LinearGradient(colors: [Color(red: 0.98, green: 0.80, blue: 0.29), Color(red: 0.91, green: 0.25, blue: 0.40), Color(red: 0.55, green: 0.23, blue: 0.75)], startPoint: .bottomLeading, endPoint: .topTrailing)), fg: .white, symbol: "camera.fill") {
                guard let img = image else { return }
                busy.v = true
                SocialShare.instagram(img) { r in
                    busy.v = false
                    switch r {
                    case .opened: break
                    case .denied: alert.v = L("اسمح لتفاؤل بإضافة الصور من الإعدادات، ثم جرّب مرة ثانية.")
                    case .failed: SocialShare.systemSheet(items)
                    }
                }
            }
        case .snapchat:
            round(L("سناب شات"), bg: AnyShapeStyle(Color(red: 1.0, green: 0.988, blue: 0.0)), fg: .black, symbol: "camera.viewfinder") {
                SocialShare.systemSheet(items)
            }
        }
    }

    private func round(_ title: String, bg: AnyShapeStyle, fg: Color, symbol: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 7) {
                Image(systemName: symbol)
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(fg)
                    .frame(width: 62, height: 62)
                    .background(bg, in: Circle())
                    .shadow(color: .black.opacity(0.12), radius: 4, y: 2)
                Text(verbatim: title).font(.system(size: 12, weight: .semibold)).foregroundStyle(.primary)
                    .lineLimit(1).minimumScaleFactor(0.7)
            }
            .frame(width: 72)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: title))
    }
}

/// Replaces the bare system sheet for phrase/badge shares: a preview + the buttons row.
/// With none of the three apps installed it is exactly the old system sheet.
struct ShareHubSheet: View {
    let items: [Any]
    var allowPost = true                       // v5.4: «انشر في صفحات» is hidden when sharing a صفحات post
    var onClose: (() -> Void)? = nil           // v5.4: set when presented from UIKit (ShareInApp54.hub)
    @Environment(\.dismiss) private var dismiss
    private func close() { if let onClose { onClose() } else { dismiss() } }

    private var image: UIImage? { items.first { $0 is UIImage } as? UIImage }
    private var text: String? { items.first { $0 is String } as? String }

    var body: some View {
        if SocialShare.apps(image: image != nil).isEmpty {
            ActivityView(items: items)
                .presentationDetents([.medium, .large])
                .ignoresSafeArea()
        } else {
            hub.presentationDetents(image != nil ? [.large] : [.medium, .large])
        }
    }

    private var hub: some View {
        NavigationStack {
            VStack(spacing: 18) {
                ScrollView {
                    if let ui = image {
                        Image(uiImage: ui).resizable().scaledToFit()
                            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .shadow(radius: 8)
                            .padding(.horizontal, 32).padding(.top, 8)
                    } else if let t = text {
                        Text(verbatim: t)
                            .font(.system(size: 16))
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity)
                            .padding(18)
                            .background(Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .padding(.horizontal, 24).padding(.top, 8)
                    }
                }
                SocialShareRow(image: image, text: text, items: items)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
            }
            .navigationTitle(image != nil ? L("مشاركة كصورة") : L("مشاركة كنص"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("إغلاق")) { close() } } }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}
