package com.alsalmi.tafaul

// W6 — server-driven content & UI (port of App/ServerUI.swift + the decor parser of App/Decor310Model.swift).
// A content pack is DATA ONLY: known fields are read, everything else ignored; nothing is executed.

import org.json.JSONArray
import org.json.JSONObject

/** Text in several languages: a plain string (Arabic) or {"ar": "...", "en": "...", ...}. */
class LText(val map: Map<String, String>) {
    /** Current app language → its base language → Arabic → any. */
    val text: String get() {
        val c = Lang.current.code
        map[c]?.let { return it }
        val base = c.substringBefore('-')
        map.entries.firstOrNull { it.key.substringBefore('-') == base }?.let { return it.value }
        return map["ar"] ?: map.values.sorted().firstOrNull() ?: ""
    }
    /** Arabic original (for keys such as dua categories). */
    val ar: String get() = map["ar"] ?: text
    /** Only the exact app language (translations shown under an Arabic original). */
    val exact: String? get() = if (Lang.isArabic) null else map[Lang.current.code]
    override fun equals(other: Any?) = other is LText && other.map == map
    override fun hashCode() = map.hashCode()

    companion object {
        operator fun invoke(v: Any?): LText? {
            if (v is String) { val t = v.trim(); return if (t.isEmpty()) null else LText(mapOf("ar" to t)) }
            if (v is Map<*, *>) {
                val m = HashMap<String, String>()
                for ((k, x) in v) if (k is String && x is String) { val t = x.trim(); if (t.isNotEmpty()) m[k] = t }
                return if (m.isEmpty()) null else LText(m)
            }
            if (v is JSONObject) {
                val m = HashMap<String, String>()
                v.keys().forEach { k -> val x = v.opt(k); if (x is String) { val t = x.trim(); if (t.isNotEmpty()) m[k] = t } }
                return if (m.isEmpty()) null else LText(m)
            }
            return null
        }
    }
}

/** SF Symbols a pack may name (anything else falls back to "sparkles"); PIcon maps them to Phosphor. */
object ServerIcon {
    val allowed: Set<String> = setOf(
        "sparkles", "star.fill", "heart.fill", "sun.max.fill", "sunrise.fill", "sunset.fill", "moon.fill", "moon.stars.fill",
        "moon.circle", "book.fill", "book.closed.fill", "books.vertical.fill", "text.book.closed.fill", "text.quote",
        "quote.bubble.fill", "hands.and.sparkles.fill", "hand.raised.fill", "leaf.fill", "drop.fill", "flame.fill",
        "lightbulb.fill", "bell.fill", "megaphone.fill", "gift.fill", "calendar", "clock.fill", "checklist",
        "checkmark.seal.fill", "seal.fill", "building.columns.fill", "house.fill", "globe", "link", "info.circle.fill",
        "questionmark.circle.fill", "person.2.fill", "figure.walk", "graduationcap.fill", "music.note", "speaker.wave.2.fill",
        "play.circle.fill", "photo.fill", "square.grid.2x2.fill", "circle.hexagongrid.fill", "location.north.line.fill",
        "chart.bar.fill", "rosette", "crown.fill", "tree.fill", "cloud.sun.fill", "sparkle", "wand.and.stars",
    )
    fun name(v: Any?): String = (v as? String)?.takeIf { it in allowed } ?: "sparkles"
}

/** Built-in screens a pack action may open (ids are stable; = Android route names). */
object BuiltinScreen {
    val routes: Set<String> = setOf(
        "report", "prayer", "adhkar", "mushaf", "tasbeeh", "qibla", "quit", "duas", "habits", "occasions", "challenge", "fasting",
        "progress", "poems", "favorites", "widget_design", "settings", "home_customize", "packs", "notes", "khatma", "gratitude",
        "daily_goals", "profile", "prayer_settings", "home",
    )
}

sealed class ServerAction {
    data class Section(val id: String) : ServerAction()
    data class Url(val url: String) : ServerAction()
    data class Screen(val route: String) : ServerAction()

    /** Runs the action: a downloaded section, an https link (browser), or a built-in screen. */
    fun run() {
        when (this) {
            is Section -> Nav.go("server_section", id)
            is Url -> runCatching { App.ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            is Screen -> if (route == "packs") Nav.go("packs") else Nav.go(route)
        }
    }

    companion object {
        /** {"type":"section","id":"…"} · {"type":"url","url":"https://…"} · {"type":"screen","id":"prayer"} or "section:…", "url:https://…", "screen:…". */
        fun parse(v: Any?): ServerAction? {
            var type: String; var arg: String
            if (v is String && v.contains(':')) { type = v.substringBefore(':'); arg = v.substringAfter(':') }
            else if (v is JSONObject) { type = v.optString("type", ""); arg = (v.opt("id") as? String) ?: (v.opt("url") as? String) ?: "" }
            else return null
            return when (type) {
                "section" -> if (arg.isEmpty()) null else Section(arg)
                "url" -> if (arg.startsWith("https://") && runCatching { java.net.URI(arg).host }.getOrNull() != null) Url(arg) else null
                "screen" -> if (arg in BuiltinScreen.routes) Screen(arg) else null
                else -> null
            }
        }
    }
}

enum class ItemKind { dhikr, dua, hadith, poetry, text; companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } } }

class ServerItem(
    val id: String, val kind: ItemKind, val ar: String, val translations: Map<String, String>,
    val source: String?, val poet: String?, val count: Int?, val note: LText?,
) {
    val religious get() = kind == ItemKind.dhikr || kind == ItemKind.dua || kind == ItemKind.hadith
    val translation: String? get() = if (Lang.isArabic) null else translations[Lang.current.code]

    companion object {
        fun parse(o: JSONObject, defaultKind: ItemKind, index: Int): ServerItem? {
            val rawKind = (o.opt("type") as? String) ?: (o.opt("kind") as? String)
            if (rawKind != null && rawKind in setOf("quran", "ayah", "verse_quran")) return null   // Qur'an only from the verified built-in mushaf
            val k = ItemKind.of(rawKind) ?: defaultKind
            val ar = (o.opt("ar") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val src = (o.opt("source") as? String)?.trim()
            if ((k == ItemKind.dhikr || k == ItemKind.dua || k == ItemKind.hadith) && src.isNullOrEmpty()) return null   // religious text needs a source
            val tr = HashMap<String, String>()
            ((o.opt("translations") ?: o.opt("tr")) as? JSONObject)?.let { t -> t.keys().forEach { lk -> val s = t.opt(lk); if (s is String && s.isNotBlank() && lk != "ar") tr[lk] = s } }
            val id = (o.opt("id") as? String) ?: (o.opt("id") as? Int)?.toString() ?: "i$index"
            val count = (o.opt("count") as? Int)?.takeIf { it in 2..1000 }
            return ServerItem(id, k, ar, tr, src?.takeIf { it.isNotEmpty() }, (o.opt("poet") as? String)?.takeIf { it.isNotEmpty() }, count, LText(o.opt("note")))
        }
    }
}

/** v3.9: where a section's items live in the app. */
sealed class Placement {
    object Home : Placement()
    data class Adhkar(val time: String) : Placement()
    object AdhkarGroup : Placement()
    object Duas : Placement()
    object Poems : Placement()
    companion object {
        fun parse(raw: String?, kind: ItemKind): Placement = when ((raw ?: "").lowercase().trim()) {
            "morning", "sabah", "الصباح", "أذكار الصباح" -> Adhkar("sabah")
            "evening", "masa", "المساء", "أذكار المساء" -> Adhkar("masa")
            "morning_evening", "both", "sabah_masa" -> Adhkar("both")
            "after_prayer", "salah", "بعد الصلاة" -> Adhkar("salah")
            "sleep", "nawm", "النوم" -> Adhkar("nawm")
            "adhkar", "dhikr", "الأذكار" -> AdhkarGroup
            "duas", "dua", "الأدعية", "دعائي" -> Duas
            "poems", "poetry", "الشعر", "أبيات الشعر" -> Poems
            "home" -> Home
            else -> when (kind) { ItemKind.dhikr -> AdhkarGroup; ItemKind.dua -> Duas; ItemKind.poetry -> Poems; else -> Home }
        }
    }
}

private fun safeColor(v: Any?, def: SafeColor) = SafeColor.of(v as? String) ?: def

class ServerSection(
    val id: String, val title: LText, val subtitle: LText?, val intro: LText?, val icon: String, val color: SafeColor,
    val items: List<ServerItem>, val placement: Placement,
) {
    companion object {
        fun kind(s: String?): ItemKind? = when (s) {
            "adhkar", "dhikr" -> ItemKind.dhikr; "duas", "dua" -> ItemKind.dua; "hadith", "ahadith" -> ItemKind.hadith
            "poetry", "poems" -> ItemKind.poetry; "text", "texts" -> ItemKind.text; else -> null
        }
        fun parse(o: JSONObject, fallbackID: String? = null, fallbackTitle: LText? = null, defaultKind: ItemKind = ItemKind.text): ServerSection? {
            val id = (o.opt("id") as? String)?.takeIf { it.isNotEmpty() } ?: fallbackID ?: return null
            if (id.isEmpty()) return null
            val title = LText(o.opt("title")) ?: fallbackTitle ?: return null
            val cat = (o.opt("category") as? String) ?: (o.opt("placement") as? String)
            val catKind: ItemKind? = when (Placement.parse(cat, ItemKind.text)) {
                is Placement.Adhkar, Placement.AdhkarGroup -> ItemKind.dhikr
                Placement.Duas -> ItemKind.dua
                Placement.Poems -> ItemKind.poetry
                Placement.Home -> null
            }
            val k = kind((o.opt("item_type") as? String) ?: (o.opt("kind") as? String)) ?: catKind ?: defaultKind
            val raw = o.optJSONArray("items") ?: JSONArray()
            val items = (0 until raw.length()).mapNotNull { i -> raw.optJSONObject(i)?.let { ServerItem.parse(it, k, i) } }
            if (items.isEmpty()) return null
            return ServerSection(id, title, LText(o.opt("subtitle")), LText(o.opt("intro")), ServerIcon.name(o.opt("icon")),
                safeColor(o.opt("color"), SafeColor.teal), items.take(2000), Placement.parse(cat, k))
        }
    }
}

class ServerTile(val id: String, val title: LText, val subtitle: LText?, val icon: String, val color: SafeColor, val action: ServerAction) {
    companion object {
        fun of(s: ServerSection) = ServerTile(s.id, s.title, s.subtitle, s.icon, s.color, ServerAction.Section(s.id))
        fun parse(o: JSONObject): ServerTile? {
            val id = (o.opt("id") as? String)?.takeIf { it.isNotEmpty() } ?: return null
            val t = LText(o.opt("title")) ?: return null
            val a = ServerAction.parse(o.opt("action")) ?: return null
            return ServerTile(id, t, LText(o.opt("subtitle")), ServerIcon.name(o.opt("icon")), safeColor(o.opt("color"), SafeColor.teal), a)
        }
    }
}

class ServerCard(
    val id: String, val title: LText, val body: LText?, val icon: String, val color: SafeColor,
    val action: ServerAction?, val button: LText?, val dismissible: Boolean, val top: Boolean,
) {
    companion object {
        fun parse(o: JSONObject): ServerCard? {
            val id = (o.opt("id") as? String)?.takeIf { it.isNotEmpty() } ?: return null
            val t = LText(o.opt("title")) ?: return null
            return ServerCard(id, t, LText(o.opt("body")), (o.opt("icon") as? String)?.let { ServerIcon.name(it).takeIf { n -> n == it } ?: if (it in OccasionIcons) it else "sparkles" } ?: "sparkles",
                safeColor(o.opt("color"), SafeColor.gold), ServerAction.parse(o.opt("action")), LText(o.opt("button")),
                (o.opt("dismissible") as? Boolean) ?: true, o.opt("position") == "top")
        }
        /** The built-in occasion cards' icons (not all are in the pack allow-list). */
        private val OccasionIcons = setOf("moon.stars.fill", "gift.fill", "sun.max.fill", "sunrise.fill", "calendar", "moon.fill", "moon.circle", "flag.fill", "star.fill")
    }
}

class ServerTheme(val id: String, val palette: Palette?, val accent: SafeColor?, val force: Boolean, val decor: DecorSet?) {
    companion object {
        fun parse(o: JSONObject): ServerTheme? {
            val p = Palette.of(o.opt("palette") as? String)
            val a = SafeColor.of(o.opt("accent") as? String)
            val dc = ThemeDecorParser.parse(o.opt("decor"))
            if (p == null && a == null && dc == null) return null
            val force = (o.opt("force") as? Boolean) ?: false
            val id = (o.opt("id") as? String) ?: "${p?.name ?: "-"}.${a?.name ?: "-"}.$force"
            return ServerTheme(id, p, a, force, dc)
        }
    }
    fun withDecor(d: DecorSet?) = ServerTheme(id, palette, accent, force, d)
}

/** v3.9: a font file a pack adds to the font list. */
class ServerFontInfo(val id: String, val name: LText, val url: String, val sha256: String) {
    companion object {
        fun parse(o: JSONObject): ServerFontInfo? {
            val id = (o.opt("id") as? String)?.takeIf { Regex("^[a-z0-9][a-z0-9_-]{0,63}$").matches(it) } ?: return null
            val name = LText(o.opt("name") ?: o.opt("title")) ?: return null
            val u = (o.opt("url") as? String)?.takeIf { it.startsWith("https://") } ?: return null
            val sha = (o.opt("sha256") as? String)?.lowercase()?.takeIf { it.length == 64 } ?: return null
            return ServerFontInfo(id, name, u, sha)
        }
    }
}

class ServerPack(
    val title: LText?, val fonts: List<ServerFontInfo>, val minApp: String?, val sections: List<ServerSection>, val tiles: List<ServerTile>,
    val cards: List<ServerCard>, val theme: ServerTheme?, val texts: Map<String, Map<String, String>>, val config: Map<String, String>,
) {
    companion object {
        /** null = not a pack this build understands (not JSON, not an object, schema > 1, nothing usable). */
        fun parse(data: String, packID: String = "pack"): ServerPack? {
            val j = runCatching { JSONObject(data) }.getOrNull() ?: return null
            val schema = (j.opt("schema") as? Int) ?: 1
            if (schema != 1) return null
            val minApp = j.opt("min_app_version") as? String
            val title = LText(j.opt("title")) ?: LText(j.opt("name"))
            val fonts = j.optJSONArray("fonts")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(ServerFontInfo::parse) } } ?: emptyList()
            val kind = (j.opt("kind") as? String) ?: "bundle"
            val sections = ArrayList<ServerSection>()
            j.optJSONArray("sections")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { ServerSection.parse(it, "section$i") }?.let(sections::add) }
            // the contract's simple shape: {"kind":"adhkar","items":[…]} → one section named after the pack
            val k = ServerSection.kind(kind)
            if (j.has("items") && k != null) {
                ServerSection.parse(j, (j.opt("id") as? String) ?: packID, LText(j.opt("title")) ?: LText(L("محتوى جديد")), k)?.let(sections::add)
            }
            var tiles: List<ServerTile> = emptyList(); var cards: List<ServerCard> = emptyList()
            j.optJSONObject("home")?.let { h ->
                tiles = h.optJSONArray("tiles")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(ServerTile::parse) } } ?: emptyList()
                cards = h.optJSONArray("cards")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(ServerCard::parse) } } ?: emptyList()
            }
            var theme = j.optJSONObject("theme")?.let(ServerTheme::parse)
            // v3.10: a pack-level "decor" decorates the pack's theme (a theme's own "decor" wins)
            if (theme != null && theme.decor == null) ThemeDecorParser.parse(j.opt("decor"))?.let { theme = theme!!.withDecor(it) }
            val texts = HashMap<String, Map<String, String>>()
            j.optJSONObject("texts")?.let { t -> t.keys().forEach { key -> if (ServerUI.overridable(key)) LText(t.opt(key))?.let { texts[key] = it.map } } }
            val config = HashMap<String, String>()
            j.optJSONObject("config")?.let { c -> c.keys().forEach { key -> (c.opt(key) as? String)?.let { config[key] = it } } }
            if (sections.isEmpty() && tiles.isEmpty() && cards.isEmpty() && theme == null && texts.isEmpty() && fonts.isEmpty() && config.isEmpty() && kind !in setOf("bundle", "ui")) return null
            return ServerPack(title, fonts, minApp, sections, tiles, cards, theme, texts, config)
        }
    }
}

/** Everything from the installed packs, merged in pack-id order (a later pack replaces an earlier one's same id). */
class ServerUI(
    val sections: Map<String, ServerSection> = emptyMap(),
    val tiles: List<ServerTile> = emptyList(),
    val cards: List<ServerCard> = emptyList(),
    val textOverrides: Map<String, Map<String, String>> = emptyMap(),
    val config: Map<String, String> = emptyMap(),
    val packThemes: List<Pair<ServerTheme, LText?>> = emptyList(),
    val fonts: List<ServerFontInfo> = emptyList(),
) {
    fun withCards(c: List<ServerCard>) = ServerUI(sections, tiles, c, textOverrides, config, packThemes, fonts)

    companion object {
        fun merge(packs: List<ServerPack>, titles: List<LText?> = emptyList()): ServerUI {
            val sections = LinkedHashMap<String, ServerSection>()
            val tiles = ArrayList<ServerTile>(); val cards = ArrayList<ServerCard>(); val fonts = ArrayList<ServerFontInfo>()
            val texts = HashMap<String, HashMap<String, String>>(); val config = HashMap<String, String>()
            val packThemes = ArrayList<Pair<ServerTheme, LText?>>()
            packs.forEachIndexed { i, p ->
                for (s in p.sections) sections[s.id] = s
                p.theme?.let { packThemes.add(it to (p.title ?: titles.getOrNull(i))) }
                for (f in p.fonts) { fonts.removeAll { it.id == f.id }; fonts.add(f) }
                for (t in p.tiles) { tiles.removeAll { it.id == t.id }; tiles.add(t) }
                for (c in p.cards) { cards.removeAll { it.id == c.id }; cards.add(c) }
                for ((k, m) in p.texts) texts.getOrPut(k) { HashMap() }.putAll(m)
                config.putAll(p.config)
            }
            // a tile/card that points at a missing section is dropped
            tiles.removeAll { val a = it.action; a is ServerAction.Section && sections[a.id] == null }
            // every Home-placed section is reachable: one without a tile gets an automatic tile
            val linked = tiles.mapNotNull { (it.action as? ServerAction.Section)?.id }.toSet()
            for (id in sections.keys.sorted()) {
                val s = sections[id] ?: continue
                if (id !in linked && tiles.none { it.id == id } && s.placement == Placement.Home) tiles.add(ServerTile.of(s))
            }
            val okCards = cards.filter { c -> val a = c.action; a !is ServerAction.Section || sections[a.id] != null }
            return ServerUI(sections, tiles, okCards, texts, config, packThemes, fonts)
        }

        /** UI strings a pack may override: known UI keys of this build only, never the religious-text notes or the privacy texts. */
        val locked: Set<String> get() = setOf("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي",
            PrivacyText.full, PrivacyText.short, PrivacyText.account, PrivacyText.packs, PrivacyText.about, PrivacyText.more, PrivacyText.label)
        fun overridable(key: String): Boolean = key !in locked && Lang.table("en")[key] != null
    }
}

/** v3.10 decorations from JSON → core DecorSet. Remote https images are SHA-256 checked and cached under filesDir/decor. */
object ThemeDecorParser {
    private val nameRe = Regex("^[a-z0-9_]{1,40}$")
    private val pending = HashSet<String>()

    /** A bundled asset name, or an absolute path of a downloaded image (null = invalid or not downloaded yet). */
    private fun source(v: Any?): String? {
        if (v is String) { val n = v.removePrefix("asset:"); return n.takeIf { nameRe.matches(it) } }
        val o = v as? JSONObject ?: return null
        ((o.opt("asset") as? String) ?: (o.opt("builtin") as? String))?.let { return it.takeIf { n -> nameRe.matches(n) } }
        val u = (o.opt("url") as? String)?.takeIf { it.startsWith("https://") } ?: return null
        val sha = (o.opt("sha256") as? String)?.lowercase()?.takeIf { it.length == 64 && it.all { c -> c in "0123456789abcdef" } } ?: return null
        val f = java.io.File(App.ctx.filesDir, "decor/$sha.png")
        if (f.exists()) return f.absolutePath
        synchronized(pending) { if (!pending.add(sha)) return null }
        Backend.io {
            val data = Backend.getBytes(u, 2_000_000)
            if (data != null && Backend.sha256(data) == sha) { f.parentFile?.mkdirs(); f.writeBytes(data); Backend.main { Remote.rebuildUI() } }
            synchronized(pending) { pending.remove(sha) }
        }
        return null
    }

    private fun icon(v: Any?): String? {
        if (v is String) {
            if (v.startsWith("sf:")) return v.removePrefix("sf:").takeIf { Regex("^[a-z0-9.]{1,60}$").matches(it) }
            return source(v)?.let { "img:$it" }
        }
        return source(v)?.let { "img:$it" }
    }

    private fun item(v: Any?): DecorItem? {
        val o = v as? JSONObject ?: return null
        val s = source(o) ?: return null
        var p = ((o.opt("position") as? String) ?: "top-leading").lowercase()
        val ok = listOf("top", "top-leading", "top-center", "top-trailing", "bottom-leading", "bottom-center", "bottom-trailing")
        if (p !in ok) p = if (p.contains("trailing") || p.contains("right")) "top-trailing" else if (p.contains("center")) "top-center" else "top-leading"
        val x = (o.opt("x") as? Number)?.toDouble()?.coerceIn(0.0, 1.0)
        val w = (o.opt("width") as? Number)?.toDouble()?.coerceIn(12.0, 200.0)
        return DecorSets.item(s, p, x, w, o.opt("sway") as? Boolean)
    }

    /** A string naming a built-in set ("ramadan" / "set:ramadan"), or {"set"?, "overlay"?, "background"?, "icons"?, "height"?}. */
    fun parse(v: Any?): DecorSet? {
        if (v is String) return DecorSets.builtin[v.removePrefix("set:").removePrefix("builtin:")]
        val o = v as? JSONObject ?: return null
        var d = (o.opt("set") as? String)?.let { DecorSets.builtin[it] } ?: DecorSet("pack")
        o.optJSONArray("overlay")?.let { a -> d = d.copy(band = (0 until a.length()).mapNotNull { item(a.opt(it)) }.take(10)) }
        if (o.has("background") && o.isNull("background")) d = d.copy(pattern = null)
        o.optJSONObject("background")?.let { b ->
            source(b)?.let { s ->
                val op = (b.opt("opacity") as? Number)?.toDouble() ?: 0.07
                d = d.copy(pattern = s, patternOpacity = op.coerceIn(0.0, 0.3).toFloat(), patternTint = (b.opt("tint") as? Boolean) ?: false)
            }
        }
        o.optJSONObject("icons")?.let { ic ->
            val m = HashMap(d.icons)
            ic.keys().asSequence().take(80).forEach { k ->
                if (Regex("^[a-z0-9_:.-]{1,64}$").matches(k)) { if (ic.isNull(k)) m.remove(k) else icon(ic.opt(k))?.let { m[k] = it } }
            }
            d = d.copy(icons = m)
        }
        (o.opt("height") as? Number)?.toDouble()?.let { d = d.copy(height = it.coerceIn(36.0, 130.0).toFloat()) }
        return if (d.isEmpty) null else d
    }
}
