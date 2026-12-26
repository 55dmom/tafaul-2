
import SwiftUI

// MARK: - Home (v3.3): suggestion bar (title only) → prayer card → small verse card → feature grid (2 per row)

struct HomeView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var tasbeeh: Tasbeeh
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var layout: HomeLayout
    @Environment(\.colorScheme) private var scheme
    @Environment(\.openURL) private var openURL
    @StateObject private var suggest = Box(false)
    @StateObject private var full = Box(false)

    var body: some View {
        NavigationStack(path: store.pathBinding(0)) {
            content
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Route.self) { r in destination(r) }
        }
        .sheet(isPresented: $suggest.v) {
            SuggestView().environmentObject(AdhkarStore.shared).environmentObject(store).environmentObject(theme).environmentObject(tasbeeh)
        }
        .sheet(isPresented: $full.v) { VerseFullView().environmentObject(store).environmentObject(theme) }
    }

    @ViewBuilder private func destination(_ r: Route) -> some View {
        RouteDest481(r: r)          // 4.8.1 b38: one list of pushed screens, shared with the extra bar tabs
    }

    private var content: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        return ZStack {
            HomeBackgroundView(category: store.current.category)
            ScrollView(showsIndicators: false) {
                VStack(spacing: 14) {
                    DecorBand()             // v3.10: occasion decorations (lanterns, sheep, flags…)
                    header(fg)
                    // v3.7: one server message per session (closable), then the cards in the user's order
                    if let m = remote.banner {
                        MessageBanner(msg: m, latest: remote.config.latest) { remote.closeBanner() }
                    }
                    ForEach(layout.visibleCards(remote), id: \.self) { id in card(id, fg, dark: dark) }
                    FeatureGrid()
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 24)
            }
        }
    }

    @ViewBuilder private func card(_ id: String, _ fg: Color, dark: Bool) -> some View {
        switch id {
        case "suggest": SuggestionBar(openSheet: { suggest.v = true })
        case "prayer_card": PrayerCard(onOpen: { store.go(.prayer) })   // v4.6: labelled (onSettings is the last closure now)
        case "verse_card": VerseCard(openFull: { full.v = true })
        case "chips": chips(fg, dark: dark)
        case "friday_card": FridayCard()                                   // v4.9.9 «وضع الجمعة» (Fridays only)
        case "asma_day": if AsmaFeatures.day { AsmaDayCard() }              // v4.9.9 «اسم اليوم»
        case "hadith_day": HadithDayCard()                                 // v4.9.9 «حديث اليوم»
        default:
            if let c = remote.ui.cards.first(where: { "c:" + $0.id == id }) {
                ServerCardView(card: c, run: { HomeView.run($0, store: store, openURL: openURL) },
                               close: { withAnimation { _ = layout.dismissedCards.insert(c.id) } })
            }
        }
    }

    /// A server action: a downloaded section, an https link, or a built-in screen.
    static func run(_ a: ServerAction, store: Store, openURL: OpenURLAction) {
        switch a {
        case .section(let id): store.go(.section(id))
        case .url(let u): openURL(u)
        case .screen(let r): store.go(r)
        }
    }

    private func header(_ fg: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            // v3.7: user counter (only when the owner turns it on in the dashboard)
            if let n = remote.counterValue {
                CounterPill(value: n)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .transition(.scale(scale: 0.8).combined(with: .opacity))
            }
            titleRow(fg)
            if let a = remote.config.publicActivity { ActivityCard(a: a).padding(.top, 4) }   // v4.8 beta: only while the dashboard switch is ON
        }
        .animation(.spring(duration: 0.5), value: remote.counterValue)
        .contentShape(Rectangle())
        .onLongPressGesture(minimumDuration: 0.6) { store.go(.homeCustomize) }
    }

    private func titleRow(_ fg: Color) -> some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: "تفاؤل").font(.system(size: 30, weight: .heavy))
                Text(Hijri.weekday() + " · " + Hijri.string())
                    .font(.system(size: 14, weight: .semibold)).opacity(0.8)
            }
            Spacer()
            // v3.10: the settings gear moved to the tab bar; today's moon sits here (dashboard flag show_moon)
            if remote.flag("show_moon", true) { MoonButton(fg: fg) }
        }
        .foregroundStyle(fg)
        .padding(.top, 8)
    }

    private func chips(_ fg: Color, dark: Bool) -> some View {
        let accent = theme.palette.accent(dark: dark)
        return HStack(spacing: 6) {
            ForEach(Category.allCases) { c in
                let on = store.enabled.contains(c)
                Button { withAnimation { store.toggle(c) } } label: {
                    Text(c.title)
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1).minimumScaleFactor(0.8)
                        .padding(.horizontal, 6).frame(height: 32)
                        .frame(maxWidth: .infinity)
                        .foregroundStyle(fg.opacity(on ? 1 : 0.6))
                        .glassCapsule(tint: on ? accent.opacity(0.35) : nil)
                }
                .buttonStyle(.plain)
            }
        }
    }
}

// MARK: - Small verse / dhikr card (tap = next; ⭐ · share · ⓘ · expand folded in)

struct VerseCard: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @Environment(\.colorScheme) private var scheme
    var openFull: () -> Void

    var body: some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let p = store.current
        let fav = store.isFavorite(p.id)
        VStack(spacing: 8) {
            if let pre = p.prefix { Text(pre).font(.system(size: 12, weight: .medium)).opacity(0.8) }
            Text(p.text)
                .font(store.font.font(p.plainLength > 90 ? 16 : 19))
                .multilineTextAlignment(.center)
                .lineSpacing(5)
                .lineLimit(5)
                .minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity)
                .id(p.id)
                .transition(.opacity)
            HStack(spacing: 2) {
                Text(verbatim: p.kind == .verse ? "— " + p.sourceLine : p.sourceLine)
                    .font(.caption.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.7).opacity(0.75)
                Spacer(minLength: 4)
                icon(fav ? "star.fill" : "star", fav ? .yellow : fg) { withAnimation(.spring(duration: 0.3)) { store.toggleFavorite(p.id) } }
                Menu {
                    Button { store.storyCard = StoryCardPayload.fromPhrase(p) } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
                    Button { store.shareText(p) } label: { Label(L("مشاركة كنص"), systemImage: "text.quote") }
                    Button { UIPasteboard.general.string = p.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
                } label: { Image(systemName: "square.and.arrow.up").font(.system(size: 15, weight: .semibold)).frame(width: 34, height: 34) }
                InfoButton { p.detail }
                icon("arrow.up.left.and.arrow.down.right", fg) { openFull() }
                icon("arrow.forward", fg) { withAnimation(.easeInOut(duration: 0.3)) { store.next() } }
            }
        }
        .foregroundStyle(fg)
        .padding(.vertical, 12).padding(.horizontal, 14)
        .glassCard(22, interactive: true)
        .contentShape(Rectangle())
        .onTapGesture { withAnimation(.easeInOut(duration: 0.3)) { store.next() } }
        .simultaneousGesture(DragGesture(minimumDistance: 30).onEnded { v in
            if abs(v.translation.width) > abs(v.translation.height) * 1.5 { withAnimation(.easeInOut(duration: 0.3)) { store.next() } }
        })
        .sensoryFeedback16(.lightImpact, trigger: p.id)
    }

    private func icon(_ name: String, _ color: Color, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: name).font(.system(size: 15, weight: .semibold)).foregroundStyle(color).frame(width: 34, height: 34)
        }
        .buttonStyle(.borderless)
    }
}

/// Full-size reading of the current text (from the expand button).
struct VerseFullView: View {
    @EnvironmentObject var store: Store
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        let p = store.current
        ZStack {
            ThemedBackground(category: p.category)
            VStack(spacing: 18) {
                HStack { Spacer(); Button(L("تم")) { dismiss() }.font(.headline) }
                Spacer()
                if let pre = p.prefix { Text(pre).font(.system(size: 16, weight: .medium)).opacity(0.85) }
                Text(p.text).font(store.font.font(p.plainLength > 80 ? 26 : 32, scalable: true))
                    .multilineTextAlignment(.center).lineSpacing(10).minimumScaleFactor(0.5)
                    .id(p.id).transition(.opacity)
                TranslationBlock(key: "p\(p.id)", size: 16, center: true)
                HStack(spacing: 4) {
                    SourceChip(line: p.kind == .verse ? "— " + p.sourceLine : p.sourceLine).opacity(0.8)
                    InfoButton { p.detail }
                }
                Spacer()
                Button { withAnimation { store.next() } } label: {
                    Label(L("التالي"), systemImage: "arrow.forward").font(.headline).frame(maxWidth: .infinity).frame(height: 50)
                }
                .glassButtonStyle(prominent: true)
            }
            .foregroundStyle(Palette.fg(dark: true))
            .padding(24)
        }
        .environment(\.colorScheme, .dark)
        .environment(\.layoutDirection, Lang.direction)
    }
}

// MARK: - «اقتراح»: a small bar with a context-aware TITLE only; tapping opens the content

struct HomeTip: Identifiable {
    enum Action { case route(Route), adhkar(AdhkarSession), url(String), sheet, phrase(Int), tasbeeh(Int) }
    let id: String
    let title: String
    let icon: String
    let action: Action
}

enum HomeTips {
    static func list(_ now: Date = Date()) -> [HomeTip] {
        let ps = PrayerStore.shared, a = AdhkarStore.shared, pf = ProfileStore.shared
        let cal = Calendar.current
        let today = cal.startOfDay(for: now)
        var out: [HomeTip] = []
        let t = ps.times(now)
        // a prayer whose time began 20+ minutes ago and is not logged yet
        if let cur = ps.current(at: now), let t, now.timeIntervalSince(t.time(cur)) > 20 * 60,
           !ps.prayed(cur, on: today), !pf.excused(today) {
            out.append(HomeTip(id: "log", title: L("سجّل صلاة {0}", cur.title), icon: "checkmark.circle", action: .route(.prayer)))
        }
        if let t {
            if now >= t.fajr && now < t.dhuhr && !a.done(.sabah, on: today) {
                out.append(HomeTip(id: "sabah", title: L("أذكار الصباح"), icon: "sunrise.fill", action: .adhkar(.sabah)))
            }
            if now >= t.asr && now < t.isha.addingTimeInterval(3600) && !a.done(.masa, on: today) {
                out.append(HomeTip(id: "masa", title: L("أذكار المساء"), icon: "moon.stars.fill", action: .adhkar(.masa)))
            }
            let late = now >= t.isha.addingTimeInterval(3600) || now < t.fajr
            if late && a.sessions.contains(.nawm) {
                out.append(HomeTip(id: "nawm", title: L("أذكار النوم"), icon: "bed.double.fill", action: .adhkar(.nawm)))
            }
        }
        let wd = cal.component(.weekday, from: now)
        if wd == 6 {
            out.append(HomeTip(id: "kahf", title: L("لا تنسى سورة الكهف"), icon: "book.fill", action: .url("https://tanzil.net/#18:1")))
            out.append(HomeTip(id: "salawat", title: L("صلِّ على النبي ﷺ"), icon: "leaf.fill", action: .phrase(1039)))
        }
        // voluntary fasting: the evening before a highlighted day, or logging on the day itself
        if pf.ongoing == nil {
            let skip: Set<FastTag> = [.ramadan, .eid, .shawwal]
            if let tm = cal.date(byAdding: .day, value: 1, to: today), let tag = FastTag.tags(tm).first(where: { !skip.contains($0) }),
               let asr = t?.asr, now >= asr {
                out.append(HomeTip(id: "fastT", title: L("وش رأيك تصوم بكرة؟ ({0})", tag.title), icon: "moon.circle", action: .route(.fasting)))
            }
            if let tag = FastTag.tags(today).first(where: { !skip.contains($0) }), !ps.fasted(today), let mg = t?.maghrib, now < mg {
                out.append(HomeTip(id: "fastD", title: L("اليوم {0} — صايم؟ سجّل صيامك", tag.title), icon: "moon.circle", action: .route(.fasting)))
            }
        }
        if !QuitStore.shared.counters.isEmpty {
            out.append(HomeTip(id: "quit", title: L("هيا نتقدم في الإقلاع 💪"), icon: "leaf.fill", action: .route(.quit)))
        }
        out.append(HomeTip(id: "sadaqa", title: L("أنفق اليوم صدقة 💝"), icon: "heart.circle", action: .route(.habits)))
        out.append(HomeTip(id: "istighfar", title: L("دقيقة استغفار 📿"), icon: "circle.hexagongrid", action: .tasbeeh(4)))
        out.append(HomeTip(id: "random", title: L("اقترح عليّ ذكرًا أو دعاءً"), icon: "lightbulb.fill", action: .sheet))
        return out
    }
}

struct SuggestionBar: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var tasbeeh: Tasbeeh
    @Environment(\.colorScheme) private var scheme
    @Environment(\.openURL) private var openURL
    @StateObject private var i = Box(0)
    var openSheet: () -> Void

    var body: some View {
        let fg = Palette.fg(dark: scheme == .dark)
        TimelineView(.periodic(from: .now, by: 300)) { tl in
            let tips = HomeTips.list(tl.date)
            let tip = tips[i.v % max(tips.count, 1)]
            HStack(spacing: 10) {
                Image(systemName: "lightbulb.fill").font(.system(size: 13, weight: .bold)).opacity(0.8)   // v4.9.6 star rule
                Text(L("اقتراح")).font(.system(size: 12, weight: .bold)).opacity(0.7)
                Image(systemName: StarSafe56.sf(tip.icon)).font(.system(size: 15, weight: .semibold))
                Text(tip.title).font(.system(size: 15, weight: .bold)).lineLimit(1).minimumScaleFactor(0.75)
                    .id(tip.id).transition(.opacity)
                Spacer(minLength: 4)
                Button { withAnimation(.easeInOut(duration: 0.25)) { i.v += 1 } } label: {
                    Image(systemName: "arrow.triangle.2.circlepath").font(.system(size: 13, weight: .bold)).frame(width: 30, height: 30)
                }
                .buttonStyle(.borderless)
                .accessibilityLabel(L("اقتراح آخر"))
                Image(systemName: "chevron.forward").font(.system(size: 12, weight: .bold)).opacity(0.5)
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 14).frame(height: 48)
            .glassCard(16, interactive: true)
            .contentShape(Rectangle())
            .onTapGesture { run(tip.action) }
        }
    }

    private func run(_ a: HomeTip.Action) {
        switch a {
        case .route(let r): store.go(r)
        case .adhkar(let s): AdhkarStore.shared.switchTo(s); store.go(.adhkar)
        case .url(let u): if let url = URL(string: u) { openURL(url) }
        case .sheet: openSheet()
        case .phrase(let id): if let p = Phrase.byID(id) { withAnimation { store.current = p } }
        case .tasbeeh(let n): tasbeeh.selected = n; store.go(.tasbeeh)
        }
    }
}

// MARK: - Feature grid (smaller tiles, 2 per row)

extension HomeView {
    /// «رمضان · ١٠٧ يوم» for the one-cell المناسبات tile (v3.10 b20)
    static func occasionLine(_ now: Date = Date()) -> String? {
        guard let n = Occasion.upcoming(now).first else { return nil }
        if let l = Occasion.left(n.date, now: now) { return n.o.title + " · " + L("{0} يوم", l.0.ar) }
        return n.o.title + " · " + L("اليوم 🎉")
    }
}

struct FeatureGrid: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var theme: ThemeStore
    @EnvironmentObject var ps: PrayerStore
    @EnvironmentObject var habits: HabitStore
    @EnvironmentObject var tasbeeh: Tasbeeh
    @EnvironmentObject var remote: Remote
    @EnvironmentObject var layout: HomeLayout
    @Environment(\.colorScheme) private var scheme
    @Environment(\.openURL) private var openURL
    @ObservedObject private var khatmaS = KhatmaStore.shared          // v4.1: tile subtitles stay current
    @ObservedObject private var gratS = GratitudeStore.shared
    @ObservedObject private var goalsS = DailyGoalsStore.shared
    @ObservedObject private var newB = NewBadges.shared              // v5.2 b53: «جديد» pills

    @StateObject private var openCat = Box<HomeCategory?>(nil)
    @StateObject private var catAnchor = Box<CGRect>(.zero)   // b75: the tapped category tile's frame (global)
    @StateObject private var catShown = Box(false)            // b75: popup expansion state
    @StateObject private var catDrag = Box<CGFloat>(0)
    @AppStorage("cat.blur") private var catBlur = 22.0   // b75: backdrop blur % (20-25 default)

    var body: some View {
        let cols = [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
        LazyVGrid(columns: cols, spacing: 10) {
            if layout.grouped {
                // b74: المصحف + بطاقة ستوري pinned, then one tile per category, then uncategorized (server) tiles
                ForEach(Array(layout.pinnedTiles(remote).enumerated()), id: \.element) { idx, id in
                    tileView(id).riseIn(idx).contextMenu { tileMenu(id) }
                }
                ForEach(layout.visibleCategories(remote)) { c in
                    categoryTile(c)
                        .contextMenu {
                            Button { store.go(.homeCustomize) } label: { Label(L("تخصيص الشاشة الرئيسية"), systemImage: "square.grid.2x2") }
                            Button { withAnimation { layout.toggleCategory(c.id) } } label: { Label(L("إخفاء هذا المربع"), systemImage: "eye.slash") }
                        }
                }
                ForEach(layout.uncategorizedTiles(remote), id: \.self) { id in
                    tileView(id).contextMenu { tileMenu(id) }
                }
            } else {
                // v3.7: order, hidden tiles and server tiles come from «تخصيص الشاشة الرئيسية» + downloaded content
                ForEach(Array(layout.visibleTiles(remote).enumerated()), id: \.element) { idx, id in
                    tileView(id).riseIn(idx).contextMenu { tileMenu(id) }
                }
            }
        }
        .fullScreenCover(item: $openCat.v) { c in categoryPopup(c) }
    }

    @ViewBuilder private func tileMenu(_ id: String) -> some View {
        Button { store.go(.homeCustomize) } label: { Label(L("تخصيص الشاشة الرئيسية"), systemImage: "square.grid.2x2") }
        if id != "settings" {
            Button { withAnimation { layout.toggle(id) } } label: { Label(L("إخفاء هذا المربع"), systemImage: "eye.slash") }
        }
    }

    /// b74: one calm white tile per category; tapping opens its bottom sheet.
    private func categoryTile(_ c: HomeCategory) -> some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let n = layout.visibleCategoryTiles(c, remote).count
        return GeometryReader { geo in
          Button { catAnchor.v = geo.frame(in: .global); catShown.v = false; catDrag.v = 0; openCat.v = c } label: {
            HStack(spacing: 10) {
                SafeSymbol56(name: c.icon, size: 17)
                    .frame(width: 34, height: 34)
                    .tileStyle56(c.color, radius: 10)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: c.title).font(.system(size: 14, weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                    Text(verbatim: L("{0} أزرار", n.ar)).font(.system(size: 11, weight: .semibold)).opacity(0.65).lineLimit(1)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.forward").font(.system(size: 12, weight: .bold)).opacity(0.4)
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 12).frame(height: 64)
            .background(dark ? Color.white.opacity(0.08) : Color.white.opacity(0.94),
                        in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous)
                .strokeBorder(Color.primary.opacity(dark ? 0.14 : 0.08), lineWidth: 1))
        }
          }
          .buttonStyle(PressableStyle())
          .accessibilityLabel(Text(verbatim: c.title))
        }
        .frame(height: 64)
    }

    private func closeCategory(_ then: (() -> Void)? = nil) {
        withAnimation(.spring(response: 0.30, dampingFraction: 0.86)) { catShown.v = false; catDrag.v = 0 }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.30) { openCat.v = nil; then?() }
    }

    /// b75: category popup in the style Marco chose — tapping a category tile (icon + name)
    /// grows its buttons as an elegant vertical list out of the tile itself, the home behind
    /// blurs quietly, and tapping anywhere outside closes it back to Home. Complete inside
    /// safe margins (nothing clipped), light shadow only, no crystal glass.
    private func categoryPopup(_ c: HomeCategory) -> some View {
        let dark = scheme == .dark
        let fg = Palette.fg(dark: dark)
        let ids = layout.visibleCategoryTiles(c, remote)
        return GeometryReader { geo in
            let cardW = min(geo.size.width - 32, 360)
            let rowH: CGFloat = 56
            let listH = CGFloat(ids.count) * rowH + CGFloat(max(0, ids.count - 1)) * 8
            let cardH = min(geo.size.height - 64, 38 + 14 + listH + 36)
            let anchor = catAnchor.v
            // Grow from the tile: card sits just below it when there is room, else above it,
            // always clamped inside safe margins.
            let belowY = anchor.maxY + 10 + cardH / 2
            let aboveY = anchor.minY - 10 - cardH / 2
            let fitsBelow = anchor.maxY + 10 + cardH <= geo.size.height - 24
            let cy = anchor == .zero ? geo.size.height / 2
                : min(max(fitsBelow ? belowY : aboveY, cardH / 2 + 24), geo.size.height - cardH / 2 - 24)
            let cx = anchor == .zero ? geo.size.width / 2
                : min(max(anchor.midX, cardW / 2 + 16), geo.size.width - cardW / 2 - 16)
            let dx = anchor == .zero ? 0 : anchor.midX - cx
            let dy = anchor == .zero ? 0 : anchor.midY - cy
            ZStack {
                Rectangle().fill(.ultraThinMaterial)
                    .opacity(catShown.v ? min(max(catBlur, 0), 60) / 100 : 0)
                    .ignoresSafeArea()
                    .onTapGesture { closeCategory() }
                Color.black.opacity(catShown.v ? 0.18 : 0)
                    .ignoresSafeArea()
                    .onTapGesture { closeCategory() }
                VStack(spacing: 14) {
                    HStack(spacing: 10) {
                        SafeSymbol56(name: c.icon, size: 18)
                            .frame(width: 38, height: 38)
                            .tileStyle56(c.color, radius: 11)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: c.title).font(.system(size: 18, weight: .heavy))
                                .lineLimit(1).minimumScaleFactor(0.7)
                            Text(verbatim: L("{0} أزرار", ids.count.ar))
                                .font(.system(size: 12, weight: .semibold)).opacity(0.65).lineLimit(1)
                        }
                        Spacer(minLength: 0)
                        Button { closeCategory() } label: {
                            Image(systemName: "xmark").font(.system(size: 13, weight: .bold))
                                .frame(width: 32, height: 32)
                                .background(Color.primary.opacity(0.07), in: Circle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(L("إغلاق"))
                    }
                    ScrollView(showsIndicators: false) {
                        VStack(spacing: 8) {
                            ForEach(Array(ids.enumerated()), id: \.element) { idx, id in
                                tileView(id, plain: true) { act in closeCategory(act) }
                                    .frame(width: cardW - 36, height: rowH)
                                    .opacity(catShown.v ? 1 : 0)
                                    .offset(y: catShown.v ? 0 : 14)
                                    .animation(.spring(response: 0.38, dampingFraction: 0.74)
                                        .delay(Double(idx) * 0.035), value: catShown.v)
                            }
                        }
                    }
                    .frame(height: min(listH, max(rowH, cardH - 88)))
                }
                .foregroundStyle(fg)
                .padding(18)
                .frame(width: cardW, height: cardH)
                .background(dark ? Color(red: 0.11, green: 0.12, blue: 0.15) : Color.white,
                            in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .strokeBorder(Color.primary.opacity(dark ? 0.14 : 0.07), lineWidth: 1))
                .shadow(color: .black.opacity(0.10), radius: 12, y: 4)
                .scaleEffect(catShown.v ? 1 : max(0.30, anchor.width / max(cardW, 1)),
                             anchor: UnitPoint(x: 0.5 + dx / max(cardW, 1), y: 0.5 + dy / max(cardH, 1)))
                .offset(x: catShown.v ? 0 : dx, y: (catShown.v ? 0 : dy) + catDrag.v)
                .opacity(catShown.v ? 1 : 0)
                .position(x: cx, y: cy + catDrag.v * 0)
                .gesture(DragGesture(minimumDistance: 12)
                    .onChanged { v in if v.translation.height > 0 { catDrag.v = v.translation.height } }
                    .onEnded { v in
                        if v.translation.height > 90 { closeCategory() }
                        else { withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) { catDrag.v = 0 } }
                    })
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .background(ClearPopupBackground())
        .environment(\.layoutDirection, Lang.direction)
        .onAppear {
            DispatchQueue.main.async {
                withAnimation(.spring(response: 0.38, dampingFraction: 0.72)) { catShown.v = true }   // light professional pop
            }
        }
    }

    @ViewBuilder private func tileView(_ id: String, plain: Bool = false, wrap: @escaping (@escaping () -> Void) -> Void = { $0() }) -> some View {
        let dark = scheme == .dark
        let accent = theme.palette.accent(dark: dark)
        switch id {
        case "contact":    // v5.1 b52: opens the «تفاؤل» Telegram channel (nothing is stored)
            tile(id, plain, wrap, Nav481.contactTitle, "paperplane.fill", .blue, L("قناة تفاؤل في تيليجرام")) { LocalOnly51.openTelegram() }
        case "report":
            tile(id, plain, wrap, L("التقرير الشهري"), "chart.bar.fill", .teal, Commitment.month(Date()).map { L("الالتزام {0}٪", $0.percent.ar) }) { store.go(.report) }
        case "prayer":
            tile(id, plain, wrap, L("مواقيت الصلاة"), "clock.fill", .indigo, L("{0}/٥ اليوم", ps.prayedCount(on: Date()).ar)) { store.go(.prayer) }
        case "adhkar": tile(id, plain, wrap, L("الأذكار"), "book.closed.fill", .green, nil) { store.go(.adhkar) }
        case "mushaf":
            tile(id, plain, wrap, L("المصحف"), "book.fill", Color(red: 0.13, green: 0.45, blue: 0.33), MushafMarks.shared.last.map { Mushaf.place($0) }) { store.go(.mushaf) }
        case "story":    // same «بطاقة ستوري» studio as in the Mushaf ayah options, for the last-read ayah
            tile(id, plain, wrap, L("بطاقة ستوري"), "sparkles", .purple, MushafMarks.shared.last.map { Mushaf.place($0) } ?? L("آية كريمة")) {
                store.storyCard = StoryCardPayload.fromAyah(MushafMarks.shared.last ?? 0)
            }
        case "tasbeeh":
            tile(id, plain, wrap, L("المسبحة والاستغفار"), "circle.hexagongrid.fill", .orange, tasbeeh.total > 0 ? tasbeeh.total.ar : nil) { store.go(.tasbeeh) }
        case "zad": tile(id, plain, wrap, L("زاد اليوم"), "sun.horizon.fill", .orange, nil) { store.go(.zad) }    // v5.0 b49
        case "asma":       // v4.9.7 b46
            tile(id, plain, wrap, L("أسماء الله الحسنى"), StarSafe56.asmaGlyph, .red, UserDefaults.standard.bool(forKey: "asma.done") ? "\(99.ar) / \(99.ar)" : (UserDefaults.standard.integer(forKey: "asma.idx") > 0 ? "\((UserDefaults.standard.integer(forKey: "asma.idx") + 1).ar) / \(99.ar)" : nil)) { store.go(.asma) }
        case "wird":       // v5.0 b49
            tile(id, plain, wrap, L("الورد اليومي"), "text.book.closed.fill", Color(red: 0.18, green: 0.62, blue: 0.40), WirdStore.shared.isSet ? (WirdStore.shared.metToday() ? L("أتممت وردك اليوم ✅") : L("باقي {0} صفحات", max(0, WirdStore.shared.pages - WirdStore.shared.readToday()).ar)) : nil) { store.go(.wird) }
        case "hifz": tile(id, plain, wrap, L("وضع الحفظ"), "brain", .teal, nil) { store.go(.hifz(0)) }
        case "kids": tile(id, plain, wrap, L("وضع الأطفال"), "balloon.fill", .pink, Kids.total > 0 ? Kids.total.ar : nil) { store.go(.kids) }
        case "dal": tile(id, plain, wrap, L("الدال على الخير"), "link.circle.fill", .blue, DalStore.shared.code.map { _ in L("{0} فتحوا رابطك", DalStore.shared.opens.ar) }) { store.go(.dal(nil)) }
        case "qibla": tile(id, plain, wrap, L("القبلة"), "location.north.line.fill", .brown, nil) { store.go(.qibla) }
        case "quit": tile(id, plain, wrap, L("الإقلاع"), "leaf.fill", .mint, nil) { store.go(.quit) }
        case "duas": tile(id, plain, wrap, L("دعائي"), "hands.and.sparkles.fill", .cyan, nil) { store.go(.duas) }
        case "habits":
            tile(id, plain, wrap, L("عاداتي"), "checklist", .pink, habits.habits.isEmpty ? nil : "\(habits.doneToday.ar)/\(habits.habits.count.ar)") { store.go(.habits) }
        // v3.10 b20 (his ask: «خليهم بنفس شكل الخيارات الباقيه»): one-cell tiles like the others; the full cards live inside
        case "calendar": tile(id, plain, wrap, L("التقويم"), "calendar", Color(red: 0.03, green: 0.42, blue: 0.33), CalendarInfo.today().himyariteLine) { store.go(.calendar) }
        case "occasions": tile(id, plain, wrap, L("المناسبات"), "calendar.badge.clock", .orange, HomeView.occasionLine()) { store.go(.occasions) }
        case "challenge": tile(id, plain, wrap, L("تحدي الأسبوع"), "flag.checkered", .red, ChallengeStore.shared.def.title) { store.go(.challenge) }
        case "fasting": tile(id, plain, wrap, L("الصيام التطوعي"), "calendar", .purple, nil) { store.go(.fasting) }
        case "progress": tile(id, plain, wrap, L("تقدّمي"), "gauge.with.dots.needle.67percent", .blue, nil) { store.go(.progress) }
        case "poems": tile(id, plain, wrap, L("أبيات الشعر"), "text.quote", .yellow, nil) { store.go(.poems) }
        case "favorites": tile(id, plain, wrap, L("المفضلة"), "star.fill", .yellow, store.favorites.isEmpty ? nil : store.favorites.count.ar) { store.go(.favorites) }
        case "widget_design": tile(id, plain, wrap, L("تصميم الويدجت"), "square.on.square.squareshape.controlhandles", .purple, nil) { store.go(.widgetDesign) }
        case "settings": tile(id, plain, wrap, L("الإعدادات"), "gearshape.fill", .gray, nil) { store.go(.settings) }
        case "khatma":
            tile(id, plain, wrap, L("ختمتي"), "book.circle.fill", Color(red: 0.10, green: 0.55, blue: 0.45), HomeView.khatmaLine()) { store.go(.khatma) }
        case "gratitude":
            tile(id, plain, wrap, L("نِعم اليوم"), "gift.fill", .orange, GratitudeStore.shared.streak > 0 ? L("🔥 {0} يوم", GratitudeStore.shared.streak.ar) : nil) { store.go(.gratitude) }
        case "daily_goals":
            tile(id, plain, wrap, L("هدف اليوم"), "target", .green, DailyGoalsStore.shared.chosen.isEmpty ? nil : "\(DailyGoalsStore.shared.doneToday.ar)/\(DailyGoalsStore.shared.chosen.count.ar)") { store.go(.dailyGoals) }
        case "notes": tile(id, plain, wrap, L("ملاحظاتي"), "note.text", .orange, NotesStore.shared.notes.isEmpty ? nil : NotesStore.shared.notes.count.ar) { store.go(.notes) }
        case "countries":      // v4.5: off unless the dashboard switches show_countries ON
            tile(id, plain, wrap, L("الدول"), "globe.europe.africa.fill", .blue, CountriesModel.shared.list.first.map { CountriesModel.flag($0.code) + " " + CountriesModel.percent($0.pct) }) { store.go(.countries) }
        default:
            if let s = remote.ui.tiles.first(where: { "s:" + $0.id == id }) {
                tile(id, plain, wrap, s.title.text, s.icon, s.color.base, s.subtitle?.text) { HomeView.run(s.action, store: store, openURL: openURL) }
            }
        }
    }

    private func tile(_ id: String, _ plain: Bool, _ wrap: @escaping (@escaping () -> Void) -> Void, _ title: String, _ icon: String, _ color: Color, _ sub: String?, _ action: @escaping () -> Void) -> some View {
        let fg = Palette.fg(dark: scheme == .dark)
        let nt = remote.config.newTiles                                   // v5.2 b53
        return Button(action: { newB.opened(id, in: nt); wrap(action) }) {
            HStack(spacing: 10) {
                TileIcon(tileId: id, fallback: icon)      // v3.10: theme icon override
                    .frame(width: 34, height: 34)
                    .tileStyle56(color, radius: 10)        // v4.9.6: «صلبة» / «شفافة»
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 14, weight: .bold)).lineLimit(1).minimumScaleFactor(0.75)
                    if let s = sub { Text(verbatim: s).font(.system(size: 11, weight: .semibold)).opacity(0.7).lineLimit(1) }
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(fg)
            .padding(.horizontal, 12).frame(height: plain ? 56 : 64)
            .modifier(TileSurface75(plain: plain, dark: scheme == .dark))
            .overlay(alignment: .topTrailing) {                           // v5.2 b53: RTL → top-left corner (the icon is on the right)
                if newB.shows(id, in: nt, days: remote.config.newTilesDays) {
                    NewPill(color: theme.palette.accent(dark: scheme == .dark)).padding(.trailing, 10).offset(y: -8)   // sits on the top edge, clear of the title
                        .transition(.scale.combined(with: .opacity))
                }
            }
        }
        .buttonStyle(PressableStyle())
    }
}

// MARK: - أبيات الشعر (browse all verses)

final class PoemFilter: ObservableObject { @Published var cat: Category? = nil }

struct PoemsView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var remote: Remote
    @StateObject private var f = PoemFilter()
    var body: some View {
        let list = Phrase.verses.filter { f.cat == nil || $0.category == f.cat }
        List {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    chip(L("الكل"), nil)
                    ForEach(Category.poetry) { chip($0.title, $0) }
                }
            }
            .listRowBackground(Color.clear)
            if list.isEmpty { Text(L("لا توجد أبيات")).foregroundStyle(.secondary) }
            ForEach(list) { p in
                VStack(alignment: .leading, spacing: 6) {
                    Text(p.text).font(store.font.font(18)).lineSpacing(4).frame(maxWidth: .infinity, alignment: .center).multilineTextAlignment(.center)
                    TranslationBlock(key: "p\(p.id)", size: 14, center: true)
                    HStack(spacing: 4) {
                        Text(verbatim: "— " + p.sourceLine).font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                        Spacer()
                        Button { store.toggleFavorite(p.id) } label: { Image(systemName: store.isFavorite(p.id) ? "star.fill" : "star").foregroundStyle(store.isFavorite(p.id) ? Color.yellow : Color.secondary) }
                            .buttonStyle(.borderless)
                        InfoButton { p.detail }
                    }
                }
                .padding(.vertical, 4)
                .contextMenu {
                    Button { store.storyCard = StoryCardPayload.fromPhrase(p) } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
                    Button { store.shareText(p) } label: { Label(L("مشاركة كنص"), systemImage: "text.quote") }
                }
            }
            // v3.9: poems published from the dashboard join the list
            let extra = f.cat == nil ? NativeMerge.poems(remote) : []
            if !extra.isEmpty {
                Section(L("أبيات مضافة")) {
                    ForEach(extra) { p in
                        VStack(alignment: .leading, spacing: 6) {
                            Text(verbatim: p.ar).font(store.font.font(18)).lineSpacing(4).frame(maxWidth: .infinity, alignment: .center).multilineTextAlignment(.center)
                            if let t = p.translation, Tr.enabled {
                                VStack(alignment: .leading, spacing: 4) { ApproxNote(); Text(verbatim: t).font(.system(size: 14)) }
                            }
                            let line = [p.poet, p.source].compactMap { $0 }.joined(separator: " — ")
                            if !line.isEmpty { Text(verbatim: "— " + line).font(.caption.weight(.semibold)).foregroundStyle(.secondary) }
                        }
                        .padding(.vertical, 4)
                        .contextMenu {
                            Button { UIPasteboard.general.string = p.ar } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
                        }
                    }
                }
            }
            Section {
                Text(L("كل بيت منقول حرفيًا من ديوان شاعره أو من مصدر موثوق فتحناه، مع اسم الشاعر والمصدر (اضغط ⓘ). ما كانت نسبته مشكوكًا فيها لم يُدرج."))
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
        .navigationTitle(Text(verbatim: L("أبيات الشعر ({0})", Phrase.verses.count.ar)))
    }
    private func chip(_ t: String, _ c: Category?) -> some View {
        Button { withAnimation { f.cat = c } } label: {
            Text(t).font(.system(size: 14, weight: .semibold)).padding(.horizontal, 12).frame(height: 34)
                .foregroundStyle(f.cat == c ? Color.white : Color.primary)
                .background(f.cat == c ? Color.accentColor : Color.primary.opacity(0.08), in: Capsule())
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Share as image

struct ShareCard: View {
    let phrase: Phrase
    var font: AppFont = .system

    var body: some View {
        ZStack {
            phrase.category.gradient
            Circle().fill(.white.opacity(0.07)).frame(width: 300).offset(x: 150, y: -190)
            Circle().fill(.white.opacity(0.05)).frame(width: 220).offset(x: -140, y: 200)
            VStack(spacing: 16) {
                Label(phrase.category.title, systemImage: phrase.category.symbol == "moon.stars.fill" ? "moon.fill" : phrase.category.symbol)   // v4.6: no star motifs on share images
                    .font(.system(size: 13, weight: .semibold))
                    .padding(.horizontal, 12).padding(.vertical, 5)
                    .background(.white.opacity(0.18), in: Capsule())
                Spacer(minLength: 0)
                if let pre = phrase.prefix {
                    Text(pre).font(.system(size: 15, weight: .medium)).opacity(0.85)
                }
                Text(phrase.text)
                    .font(font.font(phrase.plainLength > 80 ? 22 : 28))
                    .multilineTextAlignment(.center)
                    .lineSpacing(7)
                    .minimumScaleFactor(0.5)
                if phrase.kind != .phrase, phrase.source != nil {
                    Text(verbatim: phrase.kind == .verse ? "— " + phrase.sourceLine : phrase.sourceLine).font(.system(size: 12, weight: .medium)).opacity(0.75)
                }
                Spacer(minLength: 0)
                ShareFooter()          // v4.6: Telegram download line
            }
            .foregroundStyle(.white)
            .padding(28)
        }
        .frame(width: 360, height: 450)
        .shareDeveloperMark()          // v4.6
        .environment(\.layoutDirection, Lang.direction)
        .environment(\.colorScheme, .dark)
    }

    @MainActor static func render(_ p: Phrase) -> UIImage? {
        let r = ImageRenderer(content: ShareCard(phrase: p, font: Store.shared.font))
        r.scale = 3          // 1080 × 1350
        return r.uiImage
    }
}


// v4.1 b24: «ختمتي» tile subtitle
extension HomeView {
    static func khatmaLine() -> String? {
        let k = KhatmaStore.shared
        guard let pl = k.plan else { return nil }
        if pl.finished != nil { return L("مبارك ختم القرآن 🎉") }
        guard let s = k.status else { return nil }
        if s.behindDays > 0 { return L("ورد اليوم {0} صفحة", s.duePages.count.ar) }
        if s.todayDone && !s.notStarted { return L("أتممت ورد اليوم ✅") }
        return "\(Int((s.progress * 100).rounded(.down)).ar)\(Lang.pct) · " + KhatmaStore.pagesText(s.todayPortion)
    }
}

// MARK: - b75 category popup helpers (plain surface, very light shadow; transparent cover)

private struct TileSurface75: ViewModifier {
    let plain: Bool; let dark: Bool
    func body(content: Content) -> some View {
        if plain {
            content
                .background(dark ? Color.white.opacity(0.07) : Color(red: 0.97, green: 0.97, blue: 0.98),
                            in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .strokeBorder(Color.primary.opacity(dark ? 0.12 : 0.07), lineWidth: 1))
                .shadow(color: .black.opacity(0.04), radius: 4, y: 2)
        } else {
            content.glassCard(18, interactive: true)
        }
    }
}

private struct ClearPopupBackground: UIViewRepresentable {
    func makeUIView(context: Context) -> UIView {
        let v = UIView()
        DispatchQueue.main.async {
            v.superview?.superview?.backgroundColor = .clear
            var p = v.superview
            while let cur = p { cur.backgroundColor = .clear; p = cur.superview }
        }
        return v
    }
    func updateUIView(_ uiView: UIView, context: Context) {}
}
