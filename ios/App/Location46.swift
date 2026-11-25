import SwiftUI
import CoreLocation

// MARK: - v4.6: the city sheet («الموقع») opened from the city label + gear on the home prayer card

struct LocationSheet: View {
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var theme: ThemeStore
    @ObservedObject private var loc = LocationService.shared
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let accent = theme.palette.accent(dark: scheme == .dark)
        NavigationStack {
            List {
                Section {
                    HStack(spacing: 12) {
                        Image(systemName: ps.location.automatic ? "location.fill" : "mappin.and.ellipse")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(accent)
                            .frame(width: 40, height: 40)
                            .background(accent.opacity(0.16), in: Circle())
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("المدينة الحالية")).font(.caption).foregroundStyle(.secondary)
                            Text(CityServer.label(ps.location.name)).font(.headline)
                                .contentTransition(.opacity)
                                .animation(.easeInOut(duration: 0.25), value: ps.location.name)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.vertical, 4)
                }
                Section {
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { ps.useCurrentLocation() }
                    } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Label(L("تحديد موقعي تلقائياً"), systemImage: "location.fill")
                                Text(L("من موقع الجوال، ويُظهر أقرب مدينة")).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            if loc.busy { ProgressView() }
                            else if ps.location.automatic { Image(systemName: "checkmark").foregroundStyle(accent) }
                        }
                    }
                    if loc.status == .denied || loc.status == .restricted {
                        Text(L("الموقع مقفل للتطبيق، فالمواقيت محسوبة لـ«{0}». فعّله من الإعدادات أو اختر مدينتك من القائمة.", CityServer.label(ps.location.name)))
                            .font(.footnote).foregroundStyle(.secondary)
                        Button(L("فتح إعدادات الجوال")) {
                            if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
                        }
                    }
                    NavigationLink {
                        CityPickerView { dismiss() }
                    } label: {
                        HStack {
                            Label(L("اختر مدينة"), systemImage: "building.2.fill")
                            Spacer()
                            if !ps.location.automatic { Text(CityServer.label(ps.location.name)).foregroundStyle(.secondary) }
                        }
                    }
                } footer: { Text(L("يُطلب الموقع مرة واحدة لحساب المواقيت بدون إنترنت.")) }
            }
            .navigationTitle(L("الموقع"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(L("تم")) { dismiss() } }
            }
        }
        .tint(accent)
        .onAppear { CityServer.refresh() }   // v5.3: the server city list (cached for offline use)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .environment(\.layoutDirection, Lang.direction)
    }
}

/// The manual city list (same data and behaviour as «اختر مدينة» in prayer settings); picking a city closes the sheet.
struct CityPickerView: View {
    @EnvironmentObject var ps: PrayerStore
    @StateObject private var search = CitySearch()
    var onPick: () -> Void = {}

    var body: some View {
        List {
            Section {
                TextField(L("بحث"), text: $search.q)
            }
            Section {
                ForEach(CityServer.search(search.q)) { c in
                    Button {
                        ps.selectCity(c)   // v5.2: instant refresh of prayer times, widgets, and notifications
                        onPick()
                    } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(c.name).foregroundStyle(.primary)
                                Text(c.country).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            if !ps.location.automatic && (ps.location.name == c.ar || ps.location.name == c.name) { Image(systemName: "checkmark") }
                        }
                    }
                }
            }
        }
        .navigationTitle(L("اختر مدينة"))
    }
}
