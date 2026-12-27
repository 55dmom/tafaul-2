package com.alsalmi.tafaul
// W6 (Server & account) owns this file. Remote store (port of App/Remote.swift `Remote`), content packs, native merge (Merge39),
// pack fonts (FontRegistry). Views are in ServerViews.kt, the account in Account.kt, themes in ServerThemes.kt.

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import org.json.JSONArray

object ServerFeature {
    private var inited = false
    fun init() {
        if (inited) return
        inited = true
        AppHooks.onForeground += { _ -> Remote.appBecameActive() }
        (App.ctx as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStopped(a: Activity) { Remote.appWentBackground() }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        Prefs.listeners += { k -> if (k == "lang") Backend.main { Remote.languageChanged() } }
        runCatching { LocalOnly51.migrate() }   // v5.1: no accounts — old sign-in leftovers removed, local data kept
        Remote.ensureLoaded()
    }
}

/** Server config facade used by core (Home, theme, settings) + the remote store. */
object Remote {
    /** Last good config (cached on disk), or an empty one. */
    val config = mutableStateOf(RemoteConfig())
    val ui = mutableStateOf(ServerUI())
    /** The Home banner for this session (an info/update message), null when closed. */
    val banner = mutableStateOf<RemoteMessage?>(null)
    val installed = mutableStateOf<List<InstalledPack>>(emptyList())
    val packTitles = mutableStateOf<Map<String, String>>(emptyMap())
    val packBusy = mutableStateOf(false)
    val packNote = mutableStateOf<String?>(null)

    /** Whether sheets may be presented now (set when Home first shows, i.e. after the splash and onboarding). */
    var ready = false
    private var loaded = false
    private var sessionShown = false
    private var updateShownSession = false
    private var lastConfigFetch = 0L
    private var backgroundAt = 0L
    private var fetchSettled = false
    private var attempted = HashSet<String>()

    private val cacheName = "remote/config.json"
    private val packsDir get() = java.io.File(App.ctx.filesDir, "packs").also { it.mkdirs() }
    private val indexFile get() = java.io.File(packsDir, "index.json")

    /** Load the cached config + installed packs once (never in safe mode). */
    fun ensureLoaded() {
        if (loaded || !App.ready) return
        loaded = true
        if (SafeMode.active) return
        FileStore.read(cacheName)?.let { RemoteConfig.parse(it) }?.let { config.value = it }
        runCatching { val a = JSONArray(indexFile.readText()); installed.value = (0 until a.length()).mapNotNull { InstalledPack.of(a.getJSONObject(it)) } }
        rebuildUI()
    }

    // ---------------- facade ----------------

    /** Feature flag: flags[key] from the last known config, else [def] (missing = def; iOS default true). */
    fun flag(key: String, def: Boolean = true): Boolean { ensureLoaded(); return config.value.flags[key] ?: def }
    /** Admin home_order from /v1/config (cached), null = never set. Raw ids ("report", "s:<packTile>"). */
    val homeOrder: List<String>? get() { ensureLoaded(); return config.value.homeOrder.takeIf { it.isNotEmpty() } }
    /** v5.2 vc67: «جديد» tiles from the dashboard. */
    val newTiles: List<NewTile> get() { ensureLoaded(); return config.value.newTiles }
    val newTilesDays: Int get() = config.value.newTilesDays
    /** User counter pill value when show_counter (server) and show_counter_card (flag) are on, else null. */
    val userCount: Int? get() { ensureLoaded(); val c = config.value; return if (c.showCounter && flag("show_counter_card") && (c.userCount ?: 0) > 0) c.userCount else null }
    /** Tiles from installed content packs (ids "s:<tileId>", like iOS HomeLayout). */
    fun packTiles(): List<HomeTileSpec> { ensureLoaded(); return ui.value.tiles.map { t -> HomeTileSpec("s:" + t.id, t.title.text, t.icon, t.color.icoFamily, t.subtitle?.text) { t.action.run() } } }
    /** True when the server reports a newer ANDROID version (per-platform field only; never the iOS latest_version). */
    val updateAvailable: Boolean get() { ensureLoaded(); return config.value.latest?.available == true }
    /** App-info strings (owner_name, contact_email, telegram_channel_url, instagram_url, share_text, share_url…): config, then packs. */
    fun appInfo(key: String): String? {
        ensureLoaded()
        for (v in listOf(config.value.info[key], ui.value.config[key])) v?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return null
    }
    /** A pack section by id (ServerSectionScreen). */
    fun section(id: String): ServerSection? { ensureLoaded(); return ui.value.sections[id] }
    /** Pack sections that are new sub-categories inside «الأذكار» (their items are in Extras.adhkar["group:<id>"]). */
    fun adhkarGroups(): List<ServerSection> { ensureLoaded(); return ui.value.sections.values.filter { it.placement == Placement.AdhkarGroup }.sortedBy { it.id } }
    /** Server cards in Home order: "top" = position top (+ the occasion greeting card), "bottom" = the others. */
    fun cards(position: String): List<ServerCard> {
        ensureLoaded()
        if (SafeMode.active) return emptyList()
        val dismissed = Prefs.strList("home.dismissedCards").toSet(); val hidden = Prefs.strList("home.hiddenCards").toSet()
        return ui.value.cards.filter { it.id !in dismissed && "c:" + it.id !in hidden && (it.top == (position == "top")) }
    }
    fun dismissCard(id: String) { val l = Prefs.strList("home.dismissedCards"); if (id !in l) Prefs.setStrList("home.dismissedCards", l + id) }

    // ---------------- lifecycle ----------------

    fun appBecameActive() {
        SafeMode.arm()
        ensureLoaded()
        if (SafeMode.active) return
        if (backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > 30 * 60_000L) {
            sessionShown = false; updateShownSession = false; fetchSettled = false
        }
        backgroundAt = 0
        ping()
        fetchConfig()
    }
    fun appWentBackground() { backgroundAt = System.currentTimeMillis() }

    /** POST /v1/ping — fire and forget, at most once per 10 minutes unless the version or language changed. */
    fun ping() {
        if (SafeMode.active || !Backend.networkEnabled) return
        val lang = Lang.current.code; val ver = Backend.appVersion
        val last = Prefs.double("remote.pingAt")
        val sig = "$ver|$lang"
        if (System.currentTimeMillis() / 1000.0 - last < 600 && Prefs.str("remote.pingSig") == sig) return
        val body = org.json.JSONObject().put("install_id", InstallID.value).put("app_version", ver).put("lang", lang).put("platform", "android").toString()
        Prefs.setDouble("remote.pingAt", System.currentTimeMillis() / 1000.0)   // one attempt per window, success or not
        Prefs.setStr("remote.pingSig", sig)
        Backend.io { Backend.call("POST", Backend.base + "/v1/ping", body) }
    }

    /** GET /v1/config?v=&lang= (cached on disk; offline = the cache stands, silently). */
    fun fetchConfig(force: Boolean = false) {
        if (SafeMode.active) return
        if (!Backend.networkEnabled) { fetchSettled = true; evaluate(); return }
        if (!force && System.currentTimeMillis() - lastConfigFetch < 60_000) { evaluate(); return }
        lastConfigFetch = System.currentTimeMillis()
        val url = Backend.base + "/v1/config?v=" + Backend.enc(Backend.appVersion) + "&lang=" + Backend.enc(Lang.current.code)
        Backend.io {
            val r = Backend.call("GET", url)
            val cfg = if (r.code == 200) r.body?.let { RemoteConfig.parse(it) } else null
            if (cfg != null) FileStore.write(cacheName, r.body!!)
            Backend.main {
                fetchSettled = true
                if (cfg != null) {
                    val oldFlags = config.value.flags
                    config.value = cfg; removeUnpublished(cfg); rebuildUI()
                    // b89: dashboard Ramadan/suhur switches apply as soon as a fresh config lands
                    if (oldFlags["suhur_enabled"] != cfg.flags["suhur_enabled"]) runCatching { Ramadan87.scheduleSuhur() }
                    if (oldFlags["ramadan_mode_enabled"] != cfg.flags["ramadan_mode_enabled"]) runCatching { Ramadan87.check() }
                    if (IqamaOffsets.save(cfg.iqama)) runCatching { WGlance.refreshNow(App.ctx) }     // v4.5: iqama minutes → card + widgets
                }
                evaluate()
            }
        }
    }

    fun languageChanged() {
        banner.value = null
        Prefs.remove("remote.pingAt")
        ping()
        fetchConfig(force = true)
        rebuildUI()
    }

    // ---------------- what to show (one sheet at a time: update → alert; one message per session) ----------------

    private var seen: Set<Int>
        get() = Prefs.intList("remote.seenIDs").toSet()
        set(v) = Prefs.setIntList("remote.seenIDs", v.sorted().takeLast(500))   // a plain JSON int list

    fun evaluate() {
        if (SafeMode.active) return
        if (fetchSettled) installNewPacks()
        banner.value?.let { b -> if (config.value.messages.none { it.id == b.id } || !b.live) banner.value = null }
        if (!ready || !fetchSettled || Sheets.sheet.value != null) return
        val lv = config.value.latest
        if (!updateShownSession && lv != null && lv.available && shouldOfferUpdate(lv)) {
            updateShownSession = true
            Sheets.show { UpdateSheetContent(lv) }
            return
        }
        if (!sessionShown) {
            val s = seen
            // "update" messages announce the iPhone build; on Android they show only when an Android update is announced
            val m = config.value.messages.filter { it.live && it.id !in s && (!it.isUpdate || updateAvailable) }.maxByOrNull { it.id } ?: return
            sessionShown = true
            seen = s + m.id
            if (m.isAlert) { Sheets.show { AlertSheetContent(m) }; return }
            banner.value = m
        }
    }
    fun closeBanner() { banner.value = null }

    private fun today(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    private fun shouldOfferUpdate(lv: LatestVersion): Boolean =
        if (lv.required) Prefs.str("remote.updLaterDay") != today() + "|" + lv.version else Prefs.str("remote.updDismissed") != lv.version
    fun updateLater(lv: LatestVersion) { if (lv.required) Prefs.setStr("remote.updLaterDay", today() + "|" + lv.version) else Prefs.setStr("remote.updDismissed", lv.version) }
    val pendingUpdate: LatestVersion? get() = config.value.latest?.takeIf { it.available }

    // ---------------- packs (silent download → SHA-256 → filesDir/packs) ----------------

    fun packsToOffer(): List<PackInfo> {
        val removed = Prefs.strList("remote.userRemoved").toSet()
        return config.value.packs.filter { p ->
            val i = installed.value.firstOrNull { it.id == p.id }
            if (i != null && i.version >= p.version && (i.sha256 == p.sha256 || i.version > p.version)) false
            else "${p.id}@${p.sha256}" !in removed
        }
    }
    private fun installNewPacks() {
        val todo = packsToOffer().filter { "${it.id}@${it.sha256}" !in attempted }
        if (todo.isEmpty() || packBusy.value) return
        todo.forEach { attempted.add("${it.id}@${it.sha256}") }
        download(todo, quiet = true)
    }
    /** A pack the dashboard no longer lists is removed (only on a fresh config, never on the offline cache). */
    private fun removeUnpublished(cfg: RemoteConfig) {
        val listed = cfg.packs.map { it.id }.toSet()
        val gone = installed.value.filter { it.id !in listed }
        if (gone.isEmpty()) return
        gone.forEach { java.io.File(packsDir, it.id + ".json").delete() }
        installed.value = installed.value.filter { it.id in listed }
        saveIndex()
    }
    fun download(list: List<PackInfo>, quiet: Boolean = false, done: ((Boolean) -> Unit)? = null) {
        if (list.isEmpty()) { done?.invoke(true); return }
        packBusy.value = true; if (!quiet) packNote.value = null
        Backend.io {
            val ok = ArrayList<Pair<PackInfo, ByteArray>>(); var failed = 0
            for (p in list) {
                val data = Backend.getBytes(p.url, 1_000_000)
                if (data != null && Backend.sha256(data) == p.sha256 && ServerPack.parse(String(data), p.id) != null) ok.add(p to data) else failed++
            }
            Backend.main {
                for ((p, d) in ok) save(p, d)
                packBusy.value = false
                if (failed > 0) packNote.value = L("تعذّر تحميل بعض المحتوى — سنحاول لاحقًا")
                else if (ok.isNotEmpty() && !quiet) packNote.value = L("تم تحميل المحتوى الجديد ✓")
                rebuildUI()
                done?.invoke(failed == 0)
            }
        }
    }
    private fun save(p: PackInfo, data: ByteArray) {
        val f = java.io.File(packsDir, p.id + ".json")
        if (runCatching { val t = java.io.File(packsDir, p.id + ".tmp"); t.writeBytes(data); t.renameTo(f) }.getOrDefault(false) != true) return
        installed.value = (installed.value.filter { it.id != p.id } + InstalledPack(p.id, p.version, p.sha256, p.title, data.size, System.currentTimeMillis())).sortedBy { it.id }
        saveIndex()
    }
    fun delete(id: String) {
        java.io.File(packsDir, "$id.json").delete()
        installed.value = installed.value.filter { it.id != id }
        saveIndex()
        // this exact version stays removed on this phone; a newer version installs again
        config.value.packs.firstOrNull { it.id == id }?.let { p -> Prefs.setStrList("remote.userRemoved", (Prefs.strList("remote.userRemoved") + "${p.id}@${p.sha256}").takeLast(200)) }
        rebuildUI()
    }
    private fun saveIndex() { runCatching { indexFile.writeText(JSONArray(installed.value.map { it.json() }).toString()) } }

    /** Test hook: install a pack from text (no network). */
    fun installForTest(id: String, text: String, title: String = id) {
        val d = text.toByteArray(); val p = PackInfo(id, 1, "https://x/$id", Backend.sha256(d), title, d.size)
        config.value = RemoteConfig(config.value.showCounter, config.value.userCount, config.value.messages, config.value.latest, config.value.flags,
            config.value.packs.filter { it.id != id } + p, config.value.themes, config.value.info, config.value.homeOrder, config.value.androidField, config.value.iqama)
        save(p, d); rebuildUI()
    }
    fun setConfigForTest(text: String) { loaded = true; RemoteConfig.parse(text)?.let { config.value = it }; fetchSettled = true; rebuildUI() }

    // ---------------- merge everything into the UI ----------------

    fun isGeneric(t: String, id: String): Boolean {
        val x = t.trim().lowercase()
        return x.isEmpty() || x == id.lowercase() || x in setOf("مخصص", "مخصّص", "custom", "ثيم", "theme", "محتوى", "pack", "content", "جديد", "new")
    }
    fun describe(p: ServerPack): String? {
        p.theme?.let { t ->
            val name = OccasionTheme.get(t.id)?.let { LText(it.name)?.text } ?: t.palette?.title ?: L("ثيم إضافي")
            return L("ثيم «{0}»", name)
        }
        p.sections.firstOrNull()?.let { return it.title.text }
        p.cards.firstOrNull()?.let { return it.title.text }
        p.fonts.firstOrNull()?.let { return L("خط «{0}»", it.name.text) }
        p.tiles.firstOrNull()?.let { return it.title.text }
        return null
    }

    /** Merge every installed pack, then apply themes, cards, fonts, text overrides and the native-category merge. */
    fun rebuildUI() {
        if (!App.ready || SafeMode.active) return
        // dashboard defaults mirrored into prefs (the user's own switches win; same keys as iOS)
        val gd = flag("glass_default", false); if (!Prefs.has("glass.default") || Prefs.bool("glass.default") != gd) Prefs.setBool("glass.default", gd)
        val af = flag("app_icon_follows_theme", true); if (!Prefs.has("appicon.follow.default") || Prefs.bool("appicon.follow.default") != af) Prefs.setBool("appicon.follow.default", af)
        for ((f, k) in listOf("adhkar_streak" to "flag.adhkar_streak", "share_image" to "flag.share_image")) {
            val v = flag(f, true); if (!Prefs.has(k) || Prefs.bool(k) != v) Prefs.setBool(k, v)
        }
        val packs = ArrayList<ServerPack>(); val titles = ArrayList<LText?>(); val names = HashMap<String, String>()
        for (i in installed.value) {
            val f = java.io.File(packsDir, i.id + ".json")
            val data = runCatching { f.readBytes() }.getOrNull() ?: continue
            if (Backend.sha256(data) != i.sha256) continue
            val p = ServerPack.parse(String(data), i.id) ?: continue
            val cfgTitle = config.value.packs.firstOrNull { it.id == i.id }?.title ?: i.title
            names[i.id] = p.title?.text ?: (if (isGeneric(cfgTitle, i.id)) (describe(p) ?: cfgTitle) else cfgTitle)
            if (p.minApp != null && Backend.cmp(Backend.appVersion, p.minApp) < 0) continue   // needs a newer build
            packs.add(p)
            titles.add(p.title ?: (if (isGeneric(cfgTitle, i.id)) null else LText(cfgTitle)))
        }
        packTitles.value = names
        var u = ServerUI.merge(packs, titles)
        val ts = ThemeResolver.resolve(config.value.themes, flag("ramadan_theme", false), u.packThemes)
        val f = ts.forced
        if (f != null && f.builtin) {
            val o = OccasionTheme.get(f.id); val card = o?.card
            if (card != null && u.cards.none { it.id == card.id || it.id == o.id }) u = u.withCards(listOf(card) + u.cards)   // the forced occasion's greeting card, on top
        }
        ui.value = u
        Lang.overrides = u.textOverrides
        ThemeStore.apply(ts)
        PackFonts.update(u.fonts)
        NativeMerge.apply(u.sections.values.sortedBy { it.id })
    }
}

/** v3.9: published content goes to its native place (port of App/Merge39.swift NativeMerge) through core Extras + Tr.extra. */
object NativeMerge {
    fun apply(sections: List<ServerSection>) {
        val adhkar = HashMap<String, MutableList<ExtraItem>>(); val duas = LinkedHashMap<String, MutableList<ExtraItem>>(); val poetry = ArrayList<ExtraItem>()
        val tr = HashMap<String, Map<String, String>>()
        fun x(i: ServerItem, s: ServerSection): ExtraItem {
            val id = "srv.${s.id}.${i.id}"
            if (i.translations.isNotEmpty()) tr[id] = i.translations
            val kind = when (i.kind) { ItemKind.dua -> "dua"; ItemKind.hadith -> "hadith"; ItemKind.poetry -> "poetry"; ItemKind.text -> "text"; else -> "dhikr" }
            return ExtraItem(id, kind, i.ar, i.translations, i.source, i.poet, i.count ?: 1, i.note?.text)
        }
        for (s in sections) when (val p = s.placement) {
            is Placement.Adhkar -> for (i in s.items) if (i.religious) {
                val e = x(i, s)
                val times = if (p.time == "both") listOf("sabah", "masa") else listOf(p.time)
                times.forEach { adhkar.getOrPut(it) { ArrayList() }.add(e) }
            }
            Placement.AdhkarGroup -> for (i in s.items) if (i.religious) adhkar.getOrPut("group:${s.id}") { ArrayList() }.add(x(i, s))
            Placement.Duas -> for (i in s.items) if (i.kind == ItemKind.dua || i.kind == ItemKind.dhikr) duas.getOrPut(s.title.ar) { ArrayList() }.add(x(i, s))
            Placement.Poems -> for (i in s.items) if (i.kind == ItemKind.poetry || i.kind == ItemKind.text) poetry.add(x(i, s))
            Placement.Home -> {}
        }
        Tr.extra = tr
        Extras.adhkar = adhkar; Extras.duas = duas; Extras.poetry = poetry
        Extras.changed()
    }
}

/** Fonts from packs (port of FontRegistry): https, SHA-256 checked, TrueType/OpenType only, kept in filesDir/fonts. Pref "font.server". */
object PackFonts {
    class Entry(val id: String, val name: LText, val file: java.io.File)
    val fonts = mutableStateOf<List<Entry>>(emptyList())
    private val downloading = HashSet<String>()
    private val dir get() = java.io.File(App.ctx.filesDir, "fonts").also { it.mkdirs() }
    private fun file(f: ServerFontInfo) = java.io.File(dir, f.id + "-" + f.sha256.take(12) + ".font")

    /** For core «الخط»: (id, display name) of every ready pack font. */
    val list: List<Pair<String, String>> get() = fonts.value.map { it.id to it.name.text }
    val selected: String? get() = Prefs.str("font.server")
    fun select(id: String?) { Prefs.setStr("font.server", id); applySelection() }

    fun isFont(d: ByteArray): Boolean {
        if (d.size <= 12) return false
        val m = d.copyOfRange(0, 4)
        return m.contentEquals(byteArrayOf(0, 1, 0, 0)) || String(m) == "OTTO" || String(m) == "true"
    }
    fun update(list: List<ServerFontInfo>) {
        val out = ArrayList<Entry>()
        for (f in list) {
            val u = file(f)
            if (u.exists() && runCatching { Backend.sha256(u.readBytes()) == f.sha256 }.getOrDefault(false)) out.add(Entry(f.id, f.name, u))
            else if (downloading.add(f.id)) Backend.io {
                val data = Backend.getBytes(f.url, 6_000_000)
                Backend.main {
                    downloading.remove(f.id)
                    if (data != null && Backend.sha256(data) == f.sha256 && isFont(data)) { runCatching { u.writeBytes(data) }; update(list) }
                }
            }
        }
        fonts.value = out
        applySelection()
    }
    fun applySelection() {
        val e = selected?.let { s -> fonts.value.firstOrNull { it.id == s } }
        Fonts.customFamily = e?.let { runCatching { FontFamily(Font(it.file)) }.getOrNull() }
        Fonts.customTypeface = e?.let { runCatching { android.graphics.Typeface.createFromFile(it.file) }.getOrNull() }
        Prefs.version.intValue++
    }
}
