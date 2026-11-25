
import SwiftUI
import UIKit

// MARK: - v3.7 privacy wording (all 11 languages through L(); locked against pack overrides)

enum PrivacyText {
    static let full = "عند فتح التطبيق يرسل إلى خادمه معرّفًا عشوائيًا أنشأه التطبيق على جوالك (لا يدل على اسمك أو رقمك)، مع رقم إصدار التطبيق ولغته ونوع الجهاز (iOS)، ومدة استخدامك للتطبيق. ويعرف الخادم الدولة تقريبًا من الشبكة، ولا يحفظ عنوان IP. الغرض: معرفة عدد المستخدمين ونشاطهم، وإيصال الرسائل والتحديثات."
    static let short = "موقعك لا يخرج من جوالك، ويُستخدم فقط لمواقيت الصلاة والقبلة. لا إعلانات ولا أدوات تتبّع ولا مدفوعات. صلاتك وعدّاداتك وعاداتك وورْدك وحفظك ووضع الأطفال تبقى على جوالك، والتطبيق يعمل بدون إنترنت."
    /// v5.1 b52: no accounts, nothing personal on any server
    static let account = "لا توجد حسابات ولا تسجيل دخول: لا نطلب اسمك ولا بريدك ولا رقمك، ولا نحفظ أي بيانات شخصية على أي خادم. إعداداتك وملاحظاتك ومفضلتك وتقدّمك محفوظة على جوالك فقط، وتُحذف إذا حذفت التطبيق."
    static let packs = "المحتوى الجديد الذي ينشره التطبيق يُحمَّل تلقائيًا، ويتحقق التطبيق من بصمته (SHA-256) قبل استخدامه، وهو نصوص وبيانات وخطوط فقط، لا يُشغَّل منه أي كود."
    /// v5.1 b52: contact = Telegram, referral, speech, hosting — and the full policy on the web
    static let more = "«تواصل معنا» يفتح قناة تفاؤل في تيليجرام، ولا يحفظ التطبيق ولا خادمه أي رسالة. و«الدال على الخير» يحفظ رمز رابطك وعدّاداته مع نسخة مشفّرة من معرّف التثبيت فقط. وفي «وضع الحفظ» يتعرّف نظام جوالك على صوتك (على الجهاز نفسه إن أمكن)، ولا يصل صوتك إلى خادمنا. وخادم التطبيق لدى Cloudflare خارج السعودية، ولا يحمل إلا هذه العدّادات المجهولة."
    static let label = "سياسة الخصوصية"
    static let url = URL(string: "https://tafaul.sites.tab.bot/privacy")
    static let about = "الأذكار والأدعية روجعت حرفًا حرفًا مع مصادرها في كتب السنة، ودرجاتها في الدرر السنية وsunnah.com، والقاعدة: الصحيح فقط — وما اختلف المحدّثون في تصحيحه حُذف. الآيات بالرسم العثماني منقولة حرفيًا من نص مشروع تنزيل (tanzil.net) دون أي تغيير. أبيات الشعر من عيون الشعر العربي القديم، كل بيت منقول حرفيًا من ديوان شاعره أو مصدر موثوق، واسم الشاعر والمصدر في ⓘ. اضغط ⓘ عند أي نص لترى نوعه ومصدره. لا يوجد في التطبيق إعلانات ولا أدوات تتبّع، وبيانات عبادتك وعدّاداتك وعاداتك تبقى على جوالك. وما يرسله التطبيق لخادمه (عدّادات مجهولة فقط، بلا حسابات ولا بيانات شخصية) مشروح في «سياسة الخصوصية»."
}

// MARK: - Counter pill (Home header): «👥 ١٬٢٨٤ مستخدم»

struct CounterPill: View {
    let value: Int
    @StateObject private var shown = Box(0)
    @Environment(\.colorScheme) private var scheme

    static func number(_ n: Int) -> String {
        let f = NumberFormatter()
        f.numberStyle = .decimal
        f.locale = Lang.locale
        return f.string(from: NSNumber(value: n)) ?? "\(n)"
    }

    var body: some View {
        let fg = Palette.fg(dark: scheme == .dark)
        HStack(spacing: 5) {
            Text(verbatim: "👥").font(.system(size: 12))
            Text(verbatim: L("{0} مستخدم", CounterPill.number(shown.v)))
                .font(.system(size: 12.5, weight: .bold))
                .monospacedDigit()
                .numericText16(Double(shown.v))
        }
        .foregroundStyle(fg.opacity(0.92))
        .padding(.horizontal, 11).frame(height: 26)
        .glassCapsule(tint: Palette.accentOverride?.base.opacity(0.25), interactive: false)
        .overlay(Capsule().strokeBorder(fg.opacity(0.12), lineWidth: 0.5))
        .accessibilityElement(children: .combine)
        .onAppear { countUp(to: value, from: max(0, value - min(value, 40))) }
        .onChange16(of: value) { old, new in countUp(to: new, from: old) }
    }

    /// A short count-up so the number feels alive (≤ 12 steps, ~0.7 s).
    private func countUp(to target: Int, from start: Int) {
        let steps = min(12, max(1, abs(target - start)))
        for i in 1...steps {
            let v = start + (target - start) * i / steps
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.06 * Double(i)) {
                withAnimation(.snappy(duration: 0.25)) { shown.v = v }
            }
        }
    }
}

// MARK: - Home banner for an info / update message (closable; each id shown once)

struct MessageBanner: View {
    let msg: RemoteMessage
    var latest: LatestVersion?
    var close: () -> Void
    @Environment(\.colorScheme) private var scheme
    @Environment(\.openURL) private var openURL
    @EnvironmentObject var theme: ThemeStore

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let accent = theme.palette.accent(dark: dark)
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: msg.isUpdate ? "arrow.down.circle.fill" : "megaphone.fill")
                .font(.system(size: 17, weight: .semibold)).foregroundStyle(.white)
                .frame(width: 36, height: 36)
                .background((msg.isUpdate ? SafeColor.teal.base : SafeColor.gold.base).gradient, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                if !msg.title.isEmpty { Text(verbatim: msg.title).font(.system(size: 15, weight: .heavy)).fixedSize(horizontal: false, vertical: true) }
                Text(verbatim: msg.body).font(.system(size: 14, weight: .medium)).opacity(0.9).fixedSize(horizontal: false, vertical: true)
                if msg.isUpdate {
                    Button {
                        openURL(latest?.downloadURL ?? Backend.siteURL)
                    } label: {
                        Label(L("تحديث"), systemImage: "arrow.down.to.line").font(.system(size: 13, weight: .bold))
                            .padding(.horizontal, 14).frame(height: 32)
                            .background(accent.opacity(0.9), in: Capsule())
                            .foregroundStyle(dark ? Color.black : Color.white)
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: close) {
                Image(systemName: "xmark").font(.system(size: 12, weight: .bold)).frame(width: 28, height: 28)
                    .background(fg.opacity(0.08), in: Circle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(L("إغلاق"))
        }
        .foregroundStyle(fg)
        .padding(14)
        .glassCard(20)
        .transition(.move(edge: .top).combined(with: .opacity))
    }
}

// MARK: - Server-defined home card

struct ServerCardView: View {
    let card: ServerCard
    var run: (ServerAction) -> Void
    var close: (() -> Void)?
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: card.icon).font(.system(size: 17, weight: .semibold)).foregroundStyle(.white)
                .frame(width: 38, height: 38)
                .background(card.color.base.gradient, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                Text(verbatim: card.title.text).font(.system(size: 15, weight: .heavy)).fixedSize(horizontal: false, vertical: true)
                if let b = card.body { Text(verbatim: b.text).font(.system(size: 14, weight: .medium)).opacity(0.88).fixedSize(horizontal: false, vertical: true) }
                if let a = card.action, let btn = card.button {
                    Button { run(a) } label: {
                        Text(verbatim: btn.text).font(.system(size: 13, weight: .bold))
                            .padding(.horizontal, 14).frame(height: 30)
                            .background(card.color.color(dark: dark).opacity(0.9), in: Capsule())
                            .foregroundStyle(dark ? Color.black : Color.white)
                    }
                    .buttonStyle(.plain).padding(.top, 2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if card.dismissible, let close {
                Button(action: close) {
                    Image(systemName: "xmark").font(.system(size: 12, weight: .bold)).frame(width: 28, height: 28)
                        .background(fg.opacity(0.08), in: Circle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L("إغلاق"))
            } else if card.action != nil && card.button == nil {
                Image(systemName: "chevron.forward").font(.system(size: 12, weight: .bold)).opacity(0.5).padding(.top, 12)
            }
        }
        .foregroundStyle(fg)
        .padding(14)
        .glassCard(20, interactive: card.action != nil)
        .contentShape(Rectangle())
        .onTapGesture { if let a = card.action, card.button == nil { run(a) } }
    }
}

// MARK: - Sheets: update · alert · new content

struct RemoteSheetView: View {
    let sheet: RemoteSheet
    @EnvironmentObject var remote: Remote
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        Group {
            switch sheet {
            case .update(let lv): UpdateSheet(lv: lv)
            case .alert(let m): AlertSheet(msg: m)
            case .packs(let p): PackConsentSheet(packs: p)
            }
        }
        .environment(\.layoutDirection, Lang.direction)
    }
}

struct UpdateSheet: View {
    let lv: LatestVersion
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        VStack(spacing: 16) {
            Capsule().fill(Color.secondary.opacity(0.4)).frame(width: 40, height: 5).padding(.top, 8)
            ZStack {
                Circle().fill(LinearGradient(colors: [SafeColor.gold.base, SafeColor.teal.base], startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: 76, height: 76)
                Image(systemName: "arrow.down.app.fill").font(.system(size: 34, weight: .bold)).foregroundStyle(.white)
            }
            .shadow(color: accent.opacity(0.35), radius: 14, y: 6)
            Text(L("تحديث متوفر")).font(.system(size: 24, weight: .heavy))
            Text(verbatim: L("الإصدار {0}", lv.version) + " · " + L("نسختك {0}", Backend.appVersion))
                .font(.system(size: 13, weight: .semibold)).foregroundStyle(.secondary)
            if !lv.note.isEmpty {
                ScrollView {
                    Text(verbatim: lv.note).font(.system(size: 16, weight: .medium))
                        .multilineTextAlignment(.center).frame(maxWidth: .infinity)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxHeight: 180)
                .padding(14)
                .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
            if lv.required {
                Label(L("هذا التحديث مهم، وننصح بتثبيته الآن."), systemImage: "exclamationmark.shield.fill")
                    .font(.system(size: 13, weight: .bold)).foregroundStyle(.orange)
            }
            Text(L("بعد الضغط على «تحديث» يطلب الآيفون موافقتك على التثبيت، وتبقى بياناتك كما هي."))
                .font(.system(size: 12, weight: .medium)).foregroundStyle(.secondary).multilineTextAlignment(.center)
            Spacer(minLength: 0)
            Button {
                openURL(lv.downloadURL)
                remote.updateLater(lv)
                dismiss()
            } label: {
                Label(L("تحديث"), systemImage: "arrow.down.to.line").font(.headline)
                    .frame(maxWidth: .infinity).frame(height: 52)
                    .background(accent, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .foregroundStyle(dark ? Color.black : Color.white)
            }
            .buttonStyle(.plain)
            Button(lv.required ? L("لاحقاً اليوم") : L("لاحقاً")) {
                remote.updateLater(lv)
                dismiss()
            }
            .font(.system(size: 16, weight: .semibold))
            .frame(height: 40)
        }
        .padding(.horizontal, 24).padding(.bottom, 12)
        .presentationDetents([.fraction(0.85), .large])
        .interactiveDismissDisabled(true)      // closes only with the buttons (required: «لاحقاً اليوم», never a lock)
        .onDisappear { remote.sheetClosed() }
    }
}

struct AlertSheet: View {
    let msg: RemoteMessage
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        VStack(spacing: 16) {
            Capsule().fill(Color.secondary.opacity(0.4)).frame(width: 40, height: 5).padding(.top, 8)
            Image(systemName: "bell.badge.fill").font(.system(size: 38, weight: .bold))
                .foregroundStyle(.white).frame(width: 76, height: 76)
                .background(LinearGradient(colors: [SafeColor.coral.base, SafeColor.gold.base], startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
            if !msg.title.isEmpty { Text(verbatim: msg.title).font(.system(size: 22, weight: .heavy)).multilineTextAlignment(.center) }
            ScrollView {
                Text(verbatim: msg.body).font(.system(size: 17, weight: .medium)).multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity).fixedSize(horizontal: false, vertical: true)
            }
            Button { dismiss() } label: {
                Text(L("حسنًا")).font(.headline).frame(maxWidth: .infinity).frame(height: 52)
                    .background(accent, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .foregroundStyle(dark ? Color.black : Color.white)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 24).padding(.bottom, 12)
        .presentationDetents([.medium, .large])
        .onDisappear { remote.sheetClosed() }
    }
}

struct PackConsentSheet: View {
    let packs: [PackInfo]
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme
    @StateObject private var done = Box(false)

    var body: some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        let kb = max(1, packs.reduce(0) { $0 + $1.size } / 1024)
        VStack(spacing: 14) {
            Capsule().fill(Color.secondary.opacity(0.4)).frame(width: 40, height: 5).padding(.top, 8)
            Image(systemName: "square.and.arrow.down.on.square.fill").font(.system(size: 34, weight: .bold))
                .foregroundStyle(.white).frame(width: 72, height: 72)
                .background(LinearGradient(colors: [SafeColor.teal.base, SafeColor.emerald.base], startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
            Text(L("محتوى جديد متوفر — تحميل؟")).font(.system(size: 21, weight: .heavy)).multilineTextAlignment(.center)
            VStack(alignment: .leading, spacing: 8) {
                ForEach(packs) { p in
                    HStack {
                        Image(systemName: "leaf.fill").foregroundStyle(accent)   // v4.9.6 star rule
                        Text(verbatim: remote.packTitles[p.id] ?? p.title).font(.system(size: 15, weight: .semibold))
                        Spacer()
                        Text(verbatim: L("{0} ك.ب", max(1, p.size / 1024).ar)).font(.system(size: 12, weight: .semibold)).foregroundStyle(.secondary)
                    }
                }
            }
            .padding(14)
            .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            Text(verbatim: L("الحجم {0} ك.ب · نصوص وبيانات فقط، ويُتحقق منها قبل الاستخدام.", kb.ar))
                .font(.system(size: 12, weight: .medium)).foregroundStyle(.secondary).multilineTextAlignment(.center)
            Toggle(L("تحميل المحتوى الجديد تلقائيًا بعد ذلك"), isOn: $remote.autoPacks).font(.system(size: 14, weight: .semibold))
            if let n = remote.packNote { Text(verbatim: n).font(.system(size: 13, weight: .bold)).foregroundStyle(done.v ? .green : .orange) }
            Spacer(minLength: 0)
            Button {
                remote.download(packs) { ok in
                    done.v = ok
                    DispatchQueue.main.asyncAfter(deadline: .now() + (ok ? 0.8 : 2.0)) { dismiss() }
                }
            } label: {
                ZStack {
                    if remote.packBusy { ProgressView().tint(dark ? .black : .white) }
                    else { Label(L("تحميل"), systemImage: "arrow.down.circle.fill").font(.headline) }
                }
                .frame(maxWidth: .infinity).frame(height: 52)
                .background(accent, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .foregroundStyle(dark ? Color.black : Color.white)
            }
            .buttonStyle(.plain)
            .disabled(remote.packBusy)
            Button(L("لاحقاً")) { remote.packsLater(packs); dismiss() }
                .font(.system(size: 16, weight: .semibold)).frame(height: 40)
                .disabled(remote.packBusy)
        }
        .padding(.horizontal, 24).padding(.bottom, 12)
        .presentationDetents([.fraction(0.8), .large])
        .interactiveDismissDisabled(remote.packBusy)
        .onAppear { remote.packNote = nil }
        .onDisappear {
            if !done.v && !remote.packBusy && remote.installed.filter({ i in packs.contains { $0.id == i.id && $0.version == i.version } }).isEmpty {
                remote.packsLater(packs)          // swiped away = «لاحقاً»
            }
            remote.sheetClosed()
        }
    }
}

// MARK: - Settings: «المحتوى المحمّل»

struct PacksView: View {
    @EnvironmentObject var remote: Remote
    var body: some View {
        List {
            Section {
                if remote.installed.isEmpty {
                    Text(L("لا يوجد محتوى محمّل بعد.")).foregroundStyle(.secondary)
                }
                ForEach(remote.installed) { p in
                    VStack(alignment: .leading, spacing: 3) {
                        Text(verbatim: remote.packTitles[p.id] ?? p.title).font(.body.weight(.semibold))
                        Text(verbatim: L("الإصدار {0}", p.version.ar) + " · " + L("{0} ك.ب", max(1, p.size / 1024).ar))
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    .swipeActions {
                        Button(role: .destructive) { remote.delete(p.id) } label: { Label(L("حذف"), systemImage: "trash") }
                    }
                    .contextMenu {
                        Button(role: .destructive) { remote.delete(p.id) } label: { Label(L("حذف"), systemImage: "trash") }
                    }
                }
            } footer: { Text(L("اسحب الصف جانبًا للحذف.")) }
            Section {
                // v3.9: new content installs by itself; this row only appears when a download failed and can be retried now
                let todo = remote.packsToOffer()
                if !todo.isEmpty {
                    Button {
                        remote.download(todo)
                    } label: {
                        HStack {
                            Label(L("تحميل المحتوى الجديد ({0})", todo.count.ar), systemImage: "arrow.down.circle.fill")
                            if remote.packBusy { Spacer(); ProgressView() }
                        }
                    }
                    .disabled(remote.packBusy)
                }
                if let n = remote.packNote { Text(verbatim: n).font(.footnote).foregroundStyle(.secondary) }
            } footer: { Text(L(PrivacyText.packs)) }
        }
        .navigationTitle(L("المحتوى المحمّل"))
        .onAppear { remote.fetchConfig() }
    }
}

// MARK: - A server-defined content section (adhkar / duas / hadith / poetry / text)

struct SectionScreen: View {
    let id: String
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var store: Store
    @AppStorage("showTr") private var showTr = true
    @AppStorage("lang") private var lang = "ar"

    var body: some View {
        Group {
            if let s = remote.ui.sections[id] {
                List {
                    if let intro = s.intro {
                        Text(verbatim: intro.text).font(.subheadline).foregroundStyle(.secondary)
                    }
                    ForEach(s.items) { item in row(item) }
                }
                .navigationTitle(Text(verbatim: s.title.text))
                .toolbar {
                    if !Lang.isArabic {
                        ToolbarItem(placement: .topBarTrailing) {
                            Menu {
                                Toggle(L("إظهار الترجمة"), isOn: $showTr)
                            } label: { Image(systemName: "character.bubble") }
                        }
                    }
                }
            } else {
                Unavailable16(title: L("هذا المحتوى غير متوفر الآن"), systemImage: "tray")
            }
        }
    }

    @ViewBuilder private func row(_ item: ServerItem) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(verbatim: item.ar)
                .font(store.font.font(item.kind == .poetry ? 19 : 18, scalable: true))
                .lineSpacing(6)
                .multilineTextAlignment(item.kind == .poetry ? .center : Lang.arabicAlign)
                .frame(maxWidth: .infinity, alignment: item.kind == .poetry ? .center : Lang.arabicFrame)
                .fixedSize(horizontal: false, vertical: true)
                .textSelection(.enabled)
            if let c = item.count {
                Text(verbatim: L("{0} مرات", c.ar)).font(.caption.weight(.bold))
                    .padding(.horizontal, 8).padding(.vertical, 3)
                    .background(Color.accentColor.opacity(0.15), in: Capsule())
            }
            if showTr, let t = item.translation {
                VStack(alignment: .leading, spacing: 4) {
                    ApproxNote()
                    Text(verbatim: t).font(.system(size: 15)).fixedSize(horizontal: false, vertical: true)
                }
            }
            if let n = item.note { Text(verbatim: n.text).font(.footnote).foregroundStyle(.secondary) }
            if let line = sourceLine(item) {
                Label { Text(verbatim: line) } icon: { Image(systemName: "checkmark.seal") }
                    .font(.caption.weight(.semibold)).foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 6)
        .contextMenu {
            Button { UIPasteboard.general.string = shareText(item) } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
            ShareLink(item: shareText(item)) { Label(L("مشاركة كنص"), systemImage: "square.and.arrow.up") }
        }
    }

    private func sourceLine(_ i: ServerItem) -> String? {
        switch (i.poet, i.source) {
        case let (p?, s?): return p + " — " + s
        case let (p?, nil): return p
        case let (nil, s?): return (i.religious ? L("المصدر: ") : "") + s
        default: return nil
        }
    }
    private func shareText(_ i: ServerItem) -> String {
        var t = i.ar
        if let s = sourceLine(i) { t += "\n— " + s }
        return t + "\n\n" + L("تطبيق تفاؤل")
    }
}
