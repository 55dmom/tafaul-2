
import SwiftUI
import WidgetKit

// MARK: - «تصميم الويدجت»: the user designs the «تصميمي» widget (home screen + lock screen)

/// v4.7: «القادم والماضي» options (seconds / previous prayer / iqama countdown), shared with the widget.
final class NPBox: ObservableObject {
    @Published var o = NPOptions.stored
    func set(_ f: (inout NPOptions) -> Void) {
        var x = o; f(&x); o = x
        x.save()
        WidgetCenter.shared.reloadAllTimelines()
    }
}

final class DesignBox: ObservableObject {
    @Published var d: WidgetDesign = SharedSettings.design
    @Published var ack: Double? = SharedBlob.readAck()
}

struct WidgetDesignView: View {
    @StateObject private var m = DesignBox()
    @StateObject private var np = NPBox()
    @EnvironmentObject var store: Store

    var body: some View {
        List {
            Section {
                preview
                    .listRowInsets(EdgeInsets(top: 12, leading: 12, bottom: 12, trailing: 12))
                    .listRowBackground(Color.clear)
            }

            Section(L("المحتوى")) {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                    ForEach(WidgetContent.allCases) { c in
                        Button { set { $0.content = c.rawValue } } label: {
                            VStack(spacing: 4) {
                                Image(systemName: c.symbol).font(.title3)
                                Text(c.title).font(.caption.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.7)
                            }
                            .frame(maxWidth: .infinity).frame(height: 62)
                            .background(m.d.kind == c ? Color.accentColor.opacity(0.25) : Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(m.d.kind == c ? Color.accentColor : .clear, lineWidth: 2))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.vertical, 4)
            }

            Section(L("الخلفية")) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(Array(WidgetStyle.backgrounds.enumerated()), id: \.offset) { i, b in
                            Button { set { $0.bg = i } } label: {
                                VStack(spacing: 4) {
                                    LinearGradient(colors: b.colors, startPoint: .topLeading, endPoint: .bottomTrailing)
                                        .frame(width: 54, height: 54).clipShape(RoundedRectangle(cornerRadius: 14))
                                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(m.d.bg == i ? Color.accentColor : Color.primary.opacity(0.15), lineWidth: m.d.bg == i ? 3 : 1))
                                    Text(b.title).font(.caption2)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }

            Section(L("لون النص")) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(Array(WidgetStyle.inks.enumerated()), id: \.offset) { i, k in
                            Button { set { $0.ink = i } } label: {
                                VStack(spacing: 4) {
                                    Circle().fill(k.color).frame(width: 36, height: 36)
                                        .overlay(Circle().stroke(m.d.ink == i ? Color.accentColor : Color.primary.opacity(0.2), lineWidth: m.d.ink == i ? 3 : 1))
                                    Text(k.title).font(.caption2)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }

            Section(L("الخط")) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(AppFont.allCases) { f in
                            Button { set { $0.font = f.rawValue } } label: {
                                VStack(spacing: 2) {
                                    Text(verbatim: "أبجد").font(f.font(20))
                                    Text(f.title).font(.caption2)
                                }
                                .frame(width: 70, height: 60)
                                .background(m.d.appFont == f ? Color.accentColor.opacity(0.25) : Color.primary.opacity(0.06), in: RoundedRectangle(cornerRadius: 12))
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(m.d.appFont == f ? Color.accentColor : .clear, lineWidth: 2))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }

            Section(L("المحاذاة")) {
                Picker(L("المحاذاة"), selection: Binding(get: { m.d.align }, set: { v in set { $0.align = v } })) {
                    Text(L("يمين")).tag(0)
                    Text(L("وسط")).tag(1)
                    Text(L("يسار")).tag(2)
                }
                .pickerStyle(.segmented)
                Toggle(L("إظهار الشاعر / المصدر"), isOn: Binding(get: { m.d.showSource }, set: { v in set { $0.showSource = v } }))
            }

            Section {          // v4.7
                Toggle(L("إظهار الثواني"), isOn: Binding(get: { np.o.seconds }, set: { v in np.set { $0.seconds = v } }))
                Toggle(L("إظهار الصلاة السابقة"), isOn: Binding(get: { np.o.prev }, set: { v in np.set { $0.prev = v } }))
                Toggle(L("عدّاد الإقامة"), isOn: Binding(get: { np.o.iqama }, set: { v in np.set { $0.iqama = v } }))
            } header: {
                Text(L("القادم والماضي"))
            } footer: {
                Text(L("الألوان: اختر «القادم والماضي» باللون الذي تحبه من قائمة إضافة الويدجت (غروب، فجر، صحراء، ليل، نعناع، حسب ثيم التطبيق)."))
            }

            Section {
                Button {
                    var d = m.d
                    d.stamp = Date().timeIntervalSince1970
                    m.d = d
                    SharedSettings.design = d
                    WidgetCenter.shared.reloadAllTimelines()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 3) { m.ack = SharedBlob.readAck() }
                } label: {
                    Label(L("حفظ وتطبيق على الأداة"), systemImage: "checkmark.circle.fill").font(.headline).frame(maxWidth: .infinity)
                }
                Text(verbatim: status).font(.footnote).foregroundStyle(.secondary)
            } footer: {
                Text(L("أضف أداة «تصميمي» من شاشة القفل أو الشاشة الرئيسية (اضغط مطوّلًا ← تخصيص/تعديل ← إضافة أداة ← تفاؤل). على شاشة القفل يطبّق iOS لونه الخاص، فيتغيّر الخط والمحتوى والمحاذاة فقط."))
            }
        }
        .navigationTitle(L("تصميم الويدجت"))
        .onAppear { m.ack = SharedBlob.readAck() }
    }

    private func set(_ f: (inout WidgetDesign) -> Void) {
        var d = m.d; f(&d); withAnimation(.easeInOut(duration: 0.2)) { m.d = d }
    }

    private var status: String {
        if m.d.stamp > 0, let a = m.ack, abs(a - m.d.stamp) < 0.5 { return L("✓ الأداة استلمت تصميمك.") }
        if m.d.stamp == 0 { return L("اختر ثم اضغط «حفظ».") }
        return SharedSettings.channelNote + L(" إذا ما تغيّرت الأداة خلال دقائق، فتطبيق التوقيع على جوالك يمنع مشاركة البيانات بين التطبيق والأداة؛ عندها تعمل أداة «تصميمي» بالتصميم الافتراضي، وتبقى أدوات «منوّع · خط …» متاحة.")
    }

    // A faithful-enough preview of the home-screen widget (small + medium)
    private var sample: Phrase {
        let pool = Phrase.pool(m.d.kind.categories, maxLength: 72)
        return pool.first { $0.id == store.current.id } ?? pool.first ?? Phrase.all[0]
    }

    private var preview: some View {
        HStack(spacing: 12) {
            tile(small: true).frame(width: 150, height: 150)
            tile(small: false).frame(maxWidth: .infinity).frame(height: 150)
        }
    }

    private func tile(small: Bool) -> some View {
        let d = m.d
        return VStack(alignment: d.hAlign, spacing: 6) {
            switch d.kind {
            case .verse, .dhikr, .mixed:
                Text(sample.text).font(d.appFont.font(small ? 15 : 18)).multilineTextAlignment(d.textAlign).minimumScaleFactor(0.5).lineSpacing(3)
                if d.showSource, sample.source != nil {
                    Text(verbatim: sample.kind == .verse ? "— " + sample.sourceLine : sample.sourceLine).font(.system(size: 10, weight: .medium)).opacity(0.75).lineLimit(1)
                }
            case .next:
                let n = PrayerStore.shared.next()
                Text(L("الصلاة القادمة")).font(.system(size: 11, weight: .semibold)).opacity(0.8)
                Text(verbatim: n?.prayer.title ?? "—").font(d.appFont.font(24))
                Text(verbatim: n.map { PrayerStore.shared.timeString($0.time) } ?? "").font(.system(size: 20, weight: .heavy, design: .rounded))
            case .times:
                if let t = PrayerStore.shared.times() {
                    ForEach(Prayer.five) { p in
                        HStack { Text(verbatim: p.title).font(d.appFont.font(13)); Spacer(); Text(verbatim: PrayerStore.shared.timeString(t.time(p))).font(.system(size: 13, weight: .semibold)) }
                    }
                }
            case .occasion:
                if let n = Occasion.upcoming().first {
                    Text(verbatim: n.o.emoji + " " + n.o.title).font(d.appFont.font(20)).lineLimit(1).minimumScaleFactor(0.6)
                    Text(verbatim: Occasion.countdown(n.date)).font(.system(size: 13, weight: .bold))
                }
            }
        }
        .foregroundStyle(d.color)
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: d.frameAlign)
        .background(d.background, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .environment(\.layoutDirection, Lang.direction)
    }
}
