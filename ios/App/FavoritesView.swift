
import SwiftUI

struct FavoritesView: View {
    @EnvironmentObject var store: Store
    @EnvironmentObject var a: AdhkarStore

    var body: some View {
        Group {
                if store.favorites.isEmpty && a.favs.isEmpty {
                    VStack(spacing: 14) {
                        Image(systemName: "star")
                            .font(.system(size: 52, weight: .light))
                            .foregroundStyle(.yellow)
                        Text(L("ما فيه مفضلة للحين")).font(.title3.weight(.bold))
                        Text(L("اضغط ☆ تحت أي عبارة تعجبك عشان تحفظها هنا"))
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    .multilineTextAlignment(.center)
                    .padding()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List {
                        ForEach(store.favorites.compactMap(Phrase.byID)) { p in
                            Button { store.show(p) } label: {
                                HStack(alignment: .top, spacing: 12) {
                                    RoundedRectangle(cornerRadius: 3).fill(p.category.gradient).frame(width: 5)
                                    VStack(alignment: .leading, spacing: 6) {
                                        if let pre = p.prefix { Text(pre).font(.caption).foregroundStyle(.secondary) }
                                        Text(p.text).font(store.font.font(17)).foregroundStyle(.primary)
                                            .frame(maxWidth: .infinity, alignment: .leading).arabicText()
                                        TranslationBlock(key: "p\(p.id)", size: 13)
                                        HStack(spacing: 6) {
                                            Label(p.category.title, systemImage: p.category.symbol)
                                            Text("· " + p.sourceLine)
                                            if p.disputed { Text(L("· مختلف في درجته")).foregroundStyle(.orange) }
                                        }
                                        .font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                                .padding(.vertical, 4)
                            }
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) { withAnimation { store.toggleFavorite(p.id) } } label: {
                                    Label(L("حذف"), systemImage: "star.slash")
                                }
                            }
                            .swipeActions(edge: .leading) {
                                Button { store.storyCard = StoryCardPayload.fromPhrase(p) } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
                                    .tint(.blue)
                            }
                            .contextMenu {
                                Button { store.storyCard = StoryCardPayload.fromPhrase(p) } label: { Label(L("بطاقة ستوري"), systemImage: "sparkles") }
                                Button { store.shareText(p) } label: { Label(L("مشاركة كنص"), systemImage: "text.quote") }
                                Button { UIPasteboard.general.string = p.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
                                Button(role: .destructive) { store.toggleFavorite(p.id) } label: { Label(L("إزالة من المفضلة"), systemImage: "star.slash") }
                            }
                        }
                        let fx = a.favs.sorted().compactMap(a.byID)
                        if !fx.isEmpty {
                            Section(L("من أذكاري ودعائي")) {
                                ForEach(fx) { x in
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(x.text).font(x.isQuran ? .custom("AmiriQuran-Regular", size: 19, relativeTo: .body) : store.font.font(17, bold: false))
                                        Text(x.sourceLine).font(.caption).foregroundStyle(.secondary)
                                    }
                                    .padding(.vertical, 4)
                                        .swipeActions(edge: .trailing) {
                                            Button(role: .destructive) { withAnimation { a.toggleFav(x.id) } } label: { Label(L("حذف"), systemImage: "star.slash") }
                                        }
                                        .contextMenu {
                                            Button { UIPasteboard.general.string = x.text } label: { Label(L("نسخ"), systemImage: "doc.on.doc") }
                                        }
                                }
                            }
                        }
                    }
                }
            }
        .navigationTitle(L("المفضلة ⭐"))
    }
}
