
import SwiftUI

/// «تصميم الويدجت»: what the custom widget («تصميمي») shows and how. Saved by the app, read by the widget
/// through SharedSettings (App Group or the pasteboard copy).
struct WidgetDesign: Codable, Equatable {
    var bg = 0                 // WidgetStyle.backgrounds index
    var font = "amiri"         // AppFont raw value
    var ink = 0                // WidgetStyle.inks index
    var content = WidgetContent.verse.rawValue
    var align = 1              // 0 right, 1 centre, 2 left
    var showSource = true
    var stamp: Double = 0      // changes on every save (the widget echoes it back)

    var appFont: AppFont { AppFont(rawValue: font) ?? .amiri }
    var kind: WidgetContent { WidgetContent(rawValue: content) ?? .verse }
    var background: LinearGradient {
        let c = WidgetStyle.backgrounds[min(max(bg, 0), WidgetStyle.backgrounds.count - 1)].colors
        return LinearGradient(colors: c, startPoint: .topLeading, endPoint: .bottomTrailing)
    }
    var color: Color { WidgetStyle.inks[min(max(ink, 0), WidgetStyle.inks.count - 1)].color }
    var hAlign: HorizontalAlignment { align == 0 ? .leading : (align == 2 ? .trailing : .center) }
    var textAlign: TextAlignment { align == 0 ? .leading : (align == 2 ? .trailing : .center) }
    var frameAlign: Alignment { align == 0 ? .leading : (align == 2 ? .trailing : .center) }
}

enum WidgetContent: String, CaseIterable, Identifiable {
    case verse, dhikr, mixed, next, times, occasion
    var id: String { rawValue }
    var title: String {
        switch self {
        case .verse: return L("بيت شعر")
        case .dhikr: return L("ذكر ودعاء")
        case .mixed: return L("منوّع")
        case .next: return L("الصلاة القادمة")
        case .times: return L("مواقيت اليوم")
        case .occasion: return L("أقرب مناسبة")
        }
    }
    var symbol: String {
        switch self {
        case .verse: return "text.quote"
        case .dhikr: return "moon.stars.fill"
        case .mixed: return "sparkles"
        case .next: return "clock.fill"
        case .times: return "list.bullet"
        case .occasion: return "calendar.badge.clock"
        }
    }
    var categories: Set<Category> {
        switch self {
        case .verse: return Set(Category.poetry)
        case .dhikr: return [.adhkar]
        default: return Set(Category.allCases)
        }
    }
}

enum WidgetStyle {
    struct Bg { let title: String; let colors: [Color] }
    struct Ink { let title: String; let color: Color }
    private static func c(_ r: Double, _ g: Double, _ b: Double) -> Color { Color(red: r, green: g, blue: b) }
    static var backgrounds: [Bg] { [
        Bg(title: L("بنفسجي"), colors: [c(0.40, 0.24, 0.72), c(0.13, 0.07, 0.30)]),
        Bg(title: L("كحلي"), colors: [c(0.17, 0.24, 0.36), c(0.04, 0.06, 0.11)]),
        Bg(title: L("فحمي"), colors: [c(0.24, 0.25, 0.28), c(0.05, 0.05, 0.06)]),
        Bg(title: L("زمرّدي"), colors: [c(0.04, 0.42, 0.33), c(0.02, 0.16, 0.16)]),
        Bg(title: L("بحري"), colors: [c(0.04, 0.45, 0.66), c(0.02, 0.14, 0.30)]),
        Bg(title: L("ذهبي"), colors: [c(0.80, 0.58, 0.20), c(0.38, 0.22, 0.07)]),
        Bg(title: L("غروب"), colors: [c(0.98, 0.58, 0.30), c(0.78, 0.25, 0.42)]),
        Bg(title: L("وردي"), colors: [c(0.96, 0.62, 0.74), c(0.62, 0.30, 0.52)]),
        Bg(title: L("لافندر"), colors: [c(0.76, 0.66, 0.95), c(0.45, 0.36, 0.75)]),
        Bg(title: L("رملي"), colors: [c(0.98, 0.91, 0.78), c(0.88, 0.74, 0.55)]),
        Bg(title: L("أبيض"), colors: [c(0.99, 0.99, 1.00), c(0.90, 0.91, 0.94)]),
        Bg(title: L("أسود"), colors: [c(0.06, 0.06, 0.07), c(0.00, 0.00, 0.00)]),
    ] }
    static var inks: [Ink] { [
        Ink(title: L("أبيض"), color: .white),
        Ink(title: L("أسود"), color: c(0.08, 0.08, 0.10)),
        Ink(title: L("ذهبي"), color: c(0.98, 0.82, 0.45)),
        Ink(title: L("كريمي"), color: c(1.00, 0.95, 0.85)),
        Ink(title: L("نعناعي"), color: c(0.65, 0.95, 0.82)),
        Ink(title: L("سماوي"), color: c(0.65, 0.86, 1.00)),
        Ink(title: L("وردي"), color: c(1.00, 0.76, 0.86)),
        Ink(title: L("كحلي"), color: c(0.12, 0.20, 0.38)),
    ] }
}
