package com.alsalmi.tafaul

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.sin

// ───────────────────────────── Home layout (port of HomeLayout.swift) ─────────────────────────────

data class BuiltinTile(val id: String, val titleKey: String, val icon: String, val color: String)

object HomeLayout {
    // v4.9.6: icons + colours = the iOS tiles (HomeLayout.swift) — his ask «خليها مثل آيفون»; drawn solid with white fill glyphs.
    val builtins = listOf(
        BuiltinTile("contact", "تواصل معنا", "telegram-logo", "blue"),   // v5.1: → the «تفاؤل» Telegram channel
        BuiltinTile("report", "التقرير الشهري", "chart-bar", "teal"),
        BuiltinTile("prayer", "مواقيت الصلاة", "clock", "indigo"),
        BuiltinTile("adhkar", "الأذكار", "book.closed.fill", "green"),                    // iOS book.closed.fill
        BuiltinTile("hisn", "حصن المسلم", "book.closed.fill", "green"),                   // v5.4: كل أبواب حصن المسلم بمصادرها
        BuiltinTile("mushaf", "المصحف", "book-open", "mushaf"),              // iOS book.fill
        BuiltinTile("story", "بطاقة ستوري", "sparkle", "purple"),             // «الستوري القرآني» from the Mushaf options, also on Home
        BuiltinTile("khatma", "ختمتي", "book-open-text", "khatma"),
        BuiltinTile("countries", "الدول", "globe-hemisphere-east", "blue"),     // v4.5, off unless show_countries
        BuiltinTile("tasbeeh", "المسبحة والاستغفار", "dots-nine", "orange"),
        BuiltinTile("zad", "زاد اليوم", "sun-horizon", "orange"),               // v5.0 «زاد اليوم» (name + hadith of the day) · iOS sun.horizon.fill .orange
        BuiltinTile("asma", "أسماء الله الحسنى", "asma-dial", "red"),          // v4.9.7 · iOS dial.high.fill .red
        BuiltinTile("wird", "الورد اليومي", "book-bookmark", "green"),          // v5.0 · iOS book.closed.fill .green
        BuiltinTile("hifz", "وضع الحفظ", "brain", "teal"),                      // v5.0 · iOS brain.head.profile .teal
        BuiltinTile("kids", "وضع الأطفال", "balloon", "pink"),                   // v5.0 · iOS balloon.fill .pink
        BuiltinTile("dal", "الدال على الخير", "share-network", "blue"),          // v5.0 · iOS person.2.fill .blue
        BuiltinTile("qibla", "القبلة", "compass", "brown"),
        BuiltinTile("quit", "الإقلاع", "leaf", "mint"),
        BuiltinTile("duas", "دعائي", "hands-praying", "cyan"),
        BuiltinTile("habits", "عاداتي", "list-checks", "pink"),
        BuiltinTile("daily_goals", "هدف اليوم", "target", "green"),
        BuiltinTile("gratitude", "نِعم اليوم", "gift", "orange"),            // v4.9.6: was a sparkles glyph (star rule)
        BuiltinTile("calendar", "التقويم", "calendar-blank", "teal"),
        BuiltinTile("occasions", "المناسبات", "calendar-dots", "orange"),
        BuiltinTile("challenge", "تحدي الأسبوع", "flag-checkered", "red"),
        BuiltinTile("fasting", "الصيام التطوعي", "calendar-blank", "purple"),
        BuiltinTile("progress", "تقدّمي", "gauge", "blue"),
        BuiltinTile("poems", "أبيات الشعر", "quotes", "yellow"),
        BuiltinTile("favorites", "المفضلة", "star", "yellow"),
        BuiltinTile("widget_design", "تصميم الويدجت", "squares-four", "purple"),
        BuiltinTile("settings", "الإعدادات", "gear-six", "gray"),
        BuiltinTile("notes", "ملاحظاتي", "note", "orange"),
    )
    private val offByDefault = setOf("notes", "countries")
    fun flagDefault(id: String) = id !in offByDefault
    fun builtin(id: String) = builtins.firstOrNull { it.id == id }
    /** v5.0: a tile whose feature switch is off on the server is not shown. */
    fun featureOn(id: String): Boolean = runCatching { when (id) { "wird" -> WirdFeatures.on; "hifz" -> HifzFeatures.on; "kids" -> KidsFeatures.on; "dal" -> DalFeatures.on; else -> true } }.getOrDefault(true)

    val cardIds = listOf("suggest", "prayer_card", "friday_card", "wird_card", "verse_card")   // b74: chips row gone from Home   // v5.0: «اسم اليوم» + «حديث اليوم» moved behind the «زاد اليوم» tile   // v5.0: + «الورد اليومي» (once set)   // v4.9.9: + «وضع الجمعة» (Fridays only), «اسم اليوم», «حديث اليوم»
    fun cardTitle(id: String) = when (id) {
        "suggest" -> L("شريط الاقتراح"); "prayer_card" -> L("بطاقة الصلاة القادمة"); "verse_card" -> L("بطاقة العبارة"); "chips" -> L("أزرار التصنيفات")
        "friday_card" -> L("يوم الجمعة"); "wird_card" -> L("الورد اليومي"); "asma_day" -> AsmaData.get().ui("day_title", AsmaData.lang()).ifBlank { "اسم اليوم" }; "hadith_day" -> HadithData.get()?.ui("title", AsmaData.lang())?.ifBlank { null } ?: L("حديث اليوم"); else -> id
    }
    fun cardIcon(id: String) = when (id) { "suggest" -> "lightbulb"; "prayer_card" -> "clock"; "verse_card" -> "quotes"; "friday_card" -> "mosque"; "wird_card" -> "book-bookmark"; "asma_day" -> "asma-dial"; "hadith_day" -> "book-open-text"; else -> "funnel" }

    // b74 «تصنيف أزرار الرئيسية» (approved by Marco): two pinned tiles + six categories,
    // each category one tile on Home opening a calm bottom sheet with its tiles.
    data class HomeCategory(val id: String, val titleKey: String, val icon: String, val color: String, val tiles: List<String>)
    val pinned = listOf("mushaf", "story", "tasbeeh", "asma")   // b81 (Marco): tasbeeh + Asma prominent beside Mushaf/story, out of adhkar category
    val categories = listOf(
        HomeCategory("quran", "القرآن والتلاوة", "book-open", "mushaf", listOf("khatma", "wird", "hifz", "favorites")),
        HomeCategory("prayer_time", "الصلاة والوقت", "clock", "indigo", listOf("prayer", "qibla", "calendar", "occasions", "fasting", "countries")),
        HomeCategory("adhkar_dua", "الأذكار والدعاء", "hands-praying", "green", listOf("adhkar", "hisn", "duas", "zad")),
        HomeCategory("habits_progress", "عاداتي وتقدّمي", "target", "orange", listOf("daily_goals", "habits", "challenge", "progress", "report", "gratitude", "quit", "notes")),
        HomeCategory("content", "محتوى وفائدة", "lightbulb", "teal", listOf("kids", "poems", "dal")),
        HomeCategory("more", "الإعدادات والمزيد", "gear-six", "gray", listOf("settings", "widget_design", "contact")),
    )
    val categorized: Set<String> get() = (pinned + categories.flatMap { it.tiles }).toSet()
    var grouped: Boolean get() = Prefs.bool("home.grouped", true); set(v) = Prefs.setBool("home.grouped", v)
    var showSearch: Boolean get() = Prefs.bool("home.showSearch", true); set(v) = Prefs.setBool("home.showSearch", v)   // b84
    var favTiles: List<String> get() = Prefs.strList("home.favTiles"); set(v) = Prefs.setStrList("home.favTiles", v)          // b86 star-pinned
    var recentTiles: List<String> get() = Prefs.strList("home.recentTiles"); set(v) = Prefs.setStrList("home.recentTiles", v) // b86 last opened
    var showRecent: Boolean get() = Prefs.bool("home.showRecent", true); set(v) = Prefs.setBool("home.showRecent", v)
    fun toggleFav(id: String) { favTiles = favTiles.toMutableList().apply { if (!remove(id)) add(id) } }
    fun recordRecent(id: String) { if (recentTiles.firstOrNull() != id) recentTiles = (listOf(id) + recentTiles.filter { it != id }).take(6) }
    /** b86 «التصنيفات كاملة»: every category + tile + pinned + search, original order. */
    fun presetFull() { grouped = true; hidden = emptySet(); hiddenCats = emptySet(); order = emptyList(); catOrder = emptyList(); showSearch = true }
    /** b86 «عرض كل الأزرار بدون تصنيفات»: every tile flat, original order. */
    fun presetFlat() { grouped = false; hidden = emptySet(); hiddenCats = emptySet(); order = emptyList(); catOrder = emptyList(); showSearch = true }
    /** b86 «بسيط»: only the most important buttons. */
    fun presetSimple() {
        val keep = listOf("mushaf", "story", "tasbeeh", "asma", "prayer", "adhkar")
        grouped = false; showSearch = true; hiddenCats = emptySet()
        hidden = available().toSet() - keep.toSet(); order = keep
    }
    /** b86 «رمضان»: Mushaf, adhkar and prayer times up front; the rest tucked away. */
    fun presetRamadan() {
        val frontCats = listOf("prayer_time", "quran", "adhkar_dua")
        val others = categories.filter { it.id !in frontCats }
        grouped = true; showSearch = true
        hiddenCats = others.map { it.id }.toSet()
        hidden = others.flatMap { it.tiles }.toSet()
        catOrder = frontCats + others.map { it.id }
        val front = listOf("mushaf", "tasbeeh", "asma", "story", "prayer", "adhkar")
        order = front + available().filter { it !in front }
    }
    var catOrder: List<String> get() = Prefs.strList("home.catOrder"); set(v) = Prefs.setStrList("home.catOrder", v)
    var hiddenCats: Set<String> get() = Prefs.strList("home.hiddenCats").toSet(); set(v) = Prefs.setStrList("home.hiddenCats", v.toList())
    fun orderedCategories(): List<HomeCategory> {
        val ids = categories.map { it.id }
        return merge(catOrder.filter { it in ids }, ids).mapNotNull { id -> categories.firstOrNull { it.id == id } }
    }
    fun categoryTiles(c: HomeCategory): List<String> = ordered().filter { it in c.tiles }
    fun visibleCategoryTiles(c: HomeCategory): List<String> = categoryTiles(c).filter { it !in hidden }
    fun visibleCategories(): List<HomeCategory> = orderedCategories().filter { categoryOn(it) && it.id !in hiddenCats && visibleCategoryTiles(it).isNotEmpty() }
    // b89: dashboard switches for Home additions (no flag row = shown, so nothing breaks pre-publish)
    fun searchOn(): Boolean = showSearch && Remote.flag("show_search")
    fun recentOn(): Boolean = showRecent && Remote.flag("show_recent")
    fun favoritesSectionOn(): Boolean = Remote.flag("show_favorites_section")
    fun categoryOn(c: HomeCategory): Boolean = Remote.flag("show_cat_" + c.id)
    fun pinnedTiles(): List<String> = visibleTiles().filter { it in pinned }   // user order controls pinned order
    fun uncategorizedTiles(): List<String> = visibleTiles().filter { it !in categorized }
    fun moveCategory(id: String, delta: Int) {
        val l = orderedCategories().map { it.id }.toMutableList(); val i = l.indexOf(id); val j = i + delta
        if (i < 0 || j !in l.indices) return
        l.removeAt(i); l.add(j, id); catOrder = l
    }
    fun toggleCategory(id: String) { hiddenCats = hiddenCats.toMutableSet().apply { if (!add(id)) remove(id) } }
    /** Reorder inside one category (swap with the neighbour in that category), keeping other tiles in place. */
    fun moveInCategory(c: HomeCategory, id: String, delta: Int) = moveAmong(categoryTiles(c), id, delta)
    /** b85: the four pinned tiles for the panel (hidden ones included, user order). */
    fun pinnedForCustomize(): List<String> = ordered().filter { it in pinned }
    /** b85: server/pack tiles for the panel (hidden ones included, user order). */
    fun uncategorizedForCustomize(): List<String> = ordered().filter { it !in categorized }
    /** b85: reorder inside one group (pinned / a category / loose tiles), keeping other tiles in place. */
    fun moveAmong(mine: List<String>, id: String, delta: Int) {
        val i = mine.indexOf(id); val j = i + delta
        if (i < 0 || j !in mine.indices) return
        val other = mine[j]
        val global = ordered().map { if (it == id) other else if (it == other) id else it }
        order = global + order.filter { it !in global }
    }

    var order: List<String> get() = Prefs.strList("home.order"); set(v) = Prefs.setStrList("home.order", v)
    var hidden: Set<String> get() = Prefs.strList("home.hidden").toSet(); set(v) = Prefs.setStrList("home.hidden", v.toList())
    var hiddenCards: Set<String> get() = Prefs.strList("home.hiddenCards").toSet(); set(v) = Prefs.setStrList("home.hiddenCards", v.toList())
    var topCard: String? get() = Prefs.str("home.topCard"); set(v) = Prefs.setStr("home.topCard", v)

    fun packTiles(): List<HomeTileSpec> = runCatching { Remote.packTiles() }.getOrDefault(emptyList())

    /** Every tile available in this build + downloaded content, default order («ملاحظاتي» last, after the pack tiles). */
    fun available(): List<String> {
        val b = builtins.map { it.id }.filter { Remote.flag(if (it == "contact") "show_contact_tg" else "show_$it", flagDefault(it)) && featureOn(it) }   // v5.1: «تواصل معنا» (Telegram) has its own switch; show_contact=false only hides the old in-app chat of ≤ 5.0.2
        return b.filter { it != "notes" } + packTiles().map { it.id } + b.filter { it == "notes" }
    }
    /** v4.2: the dashboard's home_order is the base; the user's own order wins over it. */
    fun ordered(): List<String> {
        val all = available()
        val server = Remote.homeOrder.orEmpty()
        val base = if (server.isEmpty()) all else merge(server.filter { it in all }, all)   // v4.9.7: a tile the dashboard does not list yet lands beside its group (asma → after tasbeeh)
        val out = merge(order.filter { it in base }, base)
        // v4.8: «تواصل معنا» goes first unless the user or the dashboard placed it
        // v5.1.1: «تواصل معنا» (the Telegram channel) leads the grid unless the user moved it — the dashboard order of ≤ 5.0 put the old
        // in-app chat last, so on 5.1 it sat at the very bottom and looked switched off («فعّل تواصل معنا»)
        return if ("contact" in out && "contact" !in order) listOf("contact") + out.filter { it != "contact" } else out
    }
    /** v4.5: the user's order plus every id of [base] it lacks, each right after its nearest predecessor in [base] (a newly shown tile lands beside its group). */
    fun merge(mine: List<String>, base: List<String>): List<String> {
        val out = mine.toMutableList()
        base.forEachIndexed { i, id ->
            if (id in out) return@forEachIndexed
            var at = -1; var j = i - 1
            while (j >= 0 && at < 0) { at = out.indexOf(base[j]); j-- }
            if (at >= 0) out.add(at + 1, id) else out.add(id)
        }
        return out
    }
    fun visibleTiles(): List<String> {
        // b85 (Marco): hiding every tile really hides them all (no resurrection fallback);
        // the panel stays reachable by long-pressing the Home title.
        val h = hidden
        return ordered().filter { it !in h }
    }
    fun move(id: String, delta: Int) {
        val l = ordered().toMutableList(); val i = l.indexOf(id); val j = i + delta
        if (i < 0 || j !in l.indices) return
        l.removeAt(i); l.add(j, id)
        order = l + order.filter { it !in l }
    }
    fun toggle(id: String) { hidden = hidden.toMutableSet().apply { if (!add(id)) remove(id) } }
    fun toggleCard(id: String) { hiddenCards = hiddenCards.toMutableSet().apply { if (!add(id)) remove(id) } }
    fun availableCards() = cardIds.filter { Remote.flag("show_$it", true) }
    fun visibleCards(): List<String> {
        val hc = hiddenCards
        val l = availableCards().filter { it !in hc }.toMutableList()
        topCard?.let { t -> if (l.remove(t)) l.add(0, t) }
        return l
    }
    fun reset() { Prefs.batch({ remove("home.order"); remove("home.hidden"); remove("home.hiddenCards"); remove("home.topCard"); remove("home.grouped"); remove("home.catOrder"); remove("home.hiddenCats"); remove("home.showSearch"); remove("home.favTiles"); remove("home.recentTiles"); remove("home.showRecent") }) }

    fun open(id: String) {
        when (id) {
            "adhkar" -> Nav.go("adhkar"); "duas" -> Nav.go("duas"); "quit" -> Nav.go("quit"); "settings" -> Nav.go("settings")
            "contact" -> LocalOnly51.openTelegram()   // v5.1: nothing stored — the Telegram channel
            "story" -> runCatching { MushafMarks.ensure(); showStoryCardSheet(StoryCardPayload.fromAyah(MushafMarks.last.value ?: 0)) }   // same studio as the Mushaf ayah options, last-read ayah
            else -> if (builtin(id) != null) Nav.go(id) else packTiles().firstOrNull { it.id == id }?.onClick?.invoke()
        }
    }
}

/**
 * b87 (Marco): Ramadan mode — auto in Hijri Ramadan only, preview anytime (card only,
 * no real suhur notification in preview), user's own layout restored afterwards.
 * Suhur has its own time before Fajr, adjustable, with its own sound choice.
 */
object Ramadan87 {
    var auto: Boolean get() = Prefs.bool("ramadan.auto", true); set(v) { Prefs.setBool("ramadan.auto", v); scheduleSuhur() }
    var preview: Boolean get() = Prefs.bool("ramadan.preview"); set(v) = Prefs.setBool("ramadan.preview", v)
    var suhurOn: Boolean get() = Prefs.bool("suhur.on", true); set(v) { Prefs.setBool("suhur.on", v); scheduleSuhur() }
    var suhurMinutes: Int get() = Prefs.int("suhur.minutes", 60).takeIf { it > 0 } ?: 60
        set(v) { Prefs.setInt("suhur.minutes", v); scheduleSuhur() }
    /** "default" | "adhan" | "silent" */
    var suhurSound: String get() = Prefs.str("suhur.sound") ?: "default"; set(v) { Prefs.setStr("suhur.sound", v); scheduleSuhur() }
    fun isRamadan(now: Long = System.currentTimeMillis()) = PrayerApi.hijri(now).second == 9
    fun ramadanDay(now: Long = System.currentTimeMillis()) = PrayerApi.hijri(now).third
    val effective: Boolean get() = Remote.flag("ramadan_mode_enabled") && (preview || (auto && isRamadan()))   // b89: dashboard can stop Ramadan mode for everyone

    /** Applies/restores the Ramadan layout; only writes when the effective state changed. */
    fun check() {
        val applied = Prefs.bool("ramadan.applied")
        if (effective && !applied) {
            val snap = org.json.JSONObject()
                .put("order", org.json.JSONArray(HomeLayout.order))
                .put("hidden", org.json.JSONArray(HomeLayout.hidden.toList()))
                .put("hiddenCats", org.json.JSONArray(HomeLayout.hiddenCats.toList()))
                .put("catOrder", org.json.JSONArray(HomeLayout.catOrder))
                .put("grouped", HomeLayout.grouped).put("showSearch", HomeLayout.showSearch)
            Prefs.setStr("ramadan.savedLayout", snap.toString())
            Prefs.setBool("ramadan.applied", true)
            HomeLayout.presetRamadan()
            scheduleSuhur()
        } else if (!effective && applied) {
            runCatching {
                val snap = org.json.JSONObject(Prefs.str("ramadan.savedLayout") ?: "{}")
                fun list(k: String) = snap.optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
                HomeLayout.order = list("order"); HomeLayout.hidden = list("hidden").toSet()
                HomeLayout.hiddenCats = list("hiddenCats").toSet(); HomeLayout.catOrder = list("catOrder")
                HomeLayout.grouped = snap.optBoolean("grouped", true)
                HomeLayout.showSearch = snap.optBoolean("showSearch", true)
            }
            Prefs.setStr("ramadan.savedLayout", null)
            Prefs.setBool("ramadan.applied", false)
            scheduleSuhur()
        }
    }

    /** Suhur notifications: Ramadan days only (next 30), never outside Ramadan, never for preview. */
    fun scheduleSuhur() {
        runCatching {
            Reminders.cancelPrefix("suhur.")
            if (!suhurOn || !Remote.flag("suhur_enabled")) return   // b89: dashboard can stop suhur for everyone
            val now = System.currentTimeMillis()
            var n = 0
            for (day in 0..32) {
                if (n >= 30) break
                val date = now + day * 86_400_000L
                if (!isRamadan(date)) continue
                val fajr = PrayerApi.day(date).firstOrNull { it.key == "fajr" }?.time ?: continue
                val fire = fajr - suhurMinutes * 60_000L
                if (fire <= now) continue
                Reminders.at("suhur.$day", fire, L("وقت السحور"),
                    L("تسحّروا، فإن في السحور بركة. باقي على الإمساك (الفجر) {0} دقيقة.", Lang.num(suhurMinutes)),
                    "home", null, extra = "suhur:$suhurSound")
                n++
            }
        }
    }

    // b87 settings backup: share/restore as text, no account, no server.
    val backupKeys = listOf("home.order", "home.hidden", "home.hiddenCards", "home.topCard", "home.grouped",
        "home.catOrder", "home.hiddenCats", "home.showSearch", "home.favTiles", "home.recentTiles",
        "home.showRecent", "theme.choice", "appearance", "palette", "palette.manual",
        "ramadan.auto", "suhur.on", "suhur.minutes", "suhur.sound")
    fun backupText(): String {
        val keys = org.json.JSONObject()
        for (k in backupKeys) Prefs.raw(k)?.let { keys.put(k, it) }
        val obj = org.json.JSONObject().put("app", "tafaul").put("v", 1).put("keys", keys)
        return "TAFAUL-BACKUP-1:" + android.util.Base64.encodeToString(obj.toString().toByteArray(), android.util.Base64.NO_WRAP)
    }
    fun restoreBackup(text: String): Boolean = runCatching {
        val t = text.trim()
        require(t.startsWith("TAFAUL-BACKUP-1:"))
        val obj = org.json.JSONObject(String(android.util.Base64.decode(t.removePrefix("TAFAUL-BACKUP-1:"), android.util.Base64.DEFAULT)))
        require(obj.optString("app") == "tafaul")
        val keys = obj.getJSONObject("keys")
        Prefs.batch({
            for (k in backupKeys) {
                if (!keys.has(k) || keys.isNull(k)) { remove(k); continue }
                when (val v = keys.get(k)) {
                    is Boolean -> putBoolean(k, v)
                    is Int -> putInt(k, v)
                    is Long -> putLong(k, v)
                    is Double -> putFloat(k, v.toFloat())
                    else -> putString(k, v.toString())
                }
            }
        })
        scheduleSuhur()
        true
    }.getOrDefault(false)
}

/** Deep-link args for Home (widgets): "phrase=<id>" shows that phrase, "moon" opens the moon sheet. */
object HomeArgs {
    fun handle(arg: String) {
        when {
            arg.startsWith("phrase=") -> arg.removePrefix("phrase=").toIntOrNull()?.let { Phrases.byId(it) }?.let { PhraseStore.set(it) }
            arg == "moon" -> runCatching { openMoonSheet() }
        }
    }
}

// ───────────────────────────── Suggestion tips (port of HomeTips) ─────────────────────────────

data class HomeTip(val id: String, val title: String, val icon: String, val run: () -> Unit)

object HomeTips {
    fun list(now: Long = System.currentTimeMillis()): List<HomeTip> {
        val out = mutableListOf<HomeTip>()
        val times = runCatching { PrayerApi.day(now) }.getOrDefault(emptyList()).associateBy { it.key }
        val fajr = times["fajr"]?.time; val dhuhr = times["dhuhr"]?.time; val asr = times["asr"]?.time; val isha = times["isha"]?.time
        if (fajr != null && dhuhr != null && now >= fajr && now < dhuhr) out += HomeTip("sabah", L("أذكار الصباح"), "sun-horizon") { Nav.go("adhkar", "sabah") }
        if (asr != null && isha != null && now >= asr && now < isha + 3_600_000) out += HomeTip("masa", L("أذكار المساء"), "moon-stars") { Nav.go("adhkar", "masa") }
        if (isha != null && fajr != null && (now >= isha + 3_600_000 || now < fajr)) out += HomeTip("nawm", L("أذكار النوم"), "bed") { Nav.go("adhkar", "nawm") }
        if (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
            out += HomeTip("kahf", L("لا تنسى سورة الكهف"), "book-open-text") { Nav.go("mushaf", "sura=18&ayah=1") }
            out += HomeTip("salawat", L("صلِّ على النبي ﷺ"), "sparkle") { Phrases.byId(1039)?.let { PhraseStore.set(it) } }
        }
        if (runCatching { QuitApi.widgetItems()?.isNotEmpty() == true }.getOrDefault(false))
            out += HomeTip("quit", L("هيا نتقدم في الإقلاع 💪"), "leaf") { Nav.go("quit") }
        out += HomeTip("sadaqa", L("أنفق اليوم صدقة 💝"), "heart") { Nav.go("habits") }
        out += HomeTip("istighfar", L("دقيقة استغفار 📿"), "dots-nine") { Prefs.setInt("tsb.sel", 4); Nav.go("tasbeeh") }
        out += HomeTip("random", L("اقترح عليّ ذكرًا أو دعاءً"), "lightbulb") { openSuggestion() }
        return out
    }
}

// ───────────────────────────── Home screen ─────────────────────────────

@Composable
fun HomeScreen() {
    Prefs.watch()
    val t = tt()
    ThemedBackground {
        HomeBgLayer()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DecorBand()
            HomeHeader()
            ServerHomeCards("top")
            for (id in HomeLayout.visibleCards()) {
                when (id) {
                    "suggest" -> SuggestionBar()
                    "prayer_card" -> PrayerHomeCard()
                    "verse_card" -> { VerseCard(); ServerHomeCards("bottom") }
                    "chips" -> CategoryChips()
                    "friday_card" -> FridayCard()
                    "wird_card" -> WirdCard()
                    "asma_day" -> AsmaDayCard()
                    "hadith_day" -> HadithDayCard()
                }
            }
            if ("verse_card" !in HomeLayout.visibleCards()) ServerHomeCards("bottom")
            FeatureGrid()
            Spacer(Modifier.height(TabBarSpace))
        }
    }
}

@Composable
private fun HomeHeader() {
    val t = tt()
    Column(Modifier.fillMaxWidth().then(clickMod(null) { Nav.go("home_customize") }), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        runCatching { Remote.userCount }.getOrNull()?.let { n -> CounterPill(n, Modifier.align(Alignment.CenterHorizontally)) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("تفاؤل", color = t.fg, fontSize = 30.sp, fontWeight = FontWeight.Black)
                Txt(hijriLine(), size = 14.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
            }
            if (Remote.flag("show_moon", true)) MoonButton()
        }
    }
}

/** Weekday · Hijri (Umm al-Qura) — from the prayer module, else ICU's Umm al-Qura calendar. */
fun hijriLine(): String {
    runCatching { hijriTodayText() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
    return runCatching {
        val loc = Lang.current.locale
        val ic = android.icu.util.IslamicCalendar(android.icu.util.ULocale.forLocale(loc)).apply { calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
        val f = android.icu.text.SimpleDateFormat("EEEE · d MMMM y", android.icu.util.ULocale.forLocale(loc).setKeywordValue("calendar", "islamic-umalqura"))
        f.calendar = ic
        Lang.digits(f.format(java.util.Date()))
    }.getOrDefault("")
}

@Composable
fun CounterPill(value: Int, modifier: Modifier = Modifier) {
    val t = tt()
    var shown by remember { mutableIntStateOf(maxOf(0, value - minOf(value, 40))) }
    LaunchedEffect(value) {
        val from = shown; val steps = minOf(12, maxOf(1, abs(value - from)))
        for (s in 1..steps) { delay(55); shown = from + (value - from) * s / steps }
    }
    val num = remember(shown, Lang.current) { java.text.NumberFormat.getIntegerInstance(Lang.numberLocale()).format(shown) }
    Row(
        modifier.height(26.dp).clip(CircleShape).background((ThemeStore.accentOverride?.color(t.dark) ?: t.accent).copy(alpha = 0.22f))
            .border(0.5.dp, t.fg.copy(alpha = 0.12f), CircleShape).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Txt("👥 " + L("{0} مستخدم", num), size = 12.5.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.92f)) }
}

@Composable
private fun SuggestionBar() {
    val t = tt()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(300_000); now = System.currentTimeMillis() } }
    var i by remember { mutableIntStateOf(0) }
    val tips = remember(now, Prefs.version.intValue) { HomeTips.list(now) }
    val tip = tips[i % maxOf(tips.size, 1)]
    GCard(Modifier.fillMaxWidth().height(48.dp), onClick = { tip.run() }, padding = PaddingValues(horizontal = 14.dp), corner = 16.dp) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PIcon("lightbulb", t.fg.copy(alpha = 0.8f), 14.dp)
            Txt(L("اقتراح"), size = 12.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.7f))
            PIcon(tip.icon, t.accent, 17.dp)
            AnimatedContent(tip.id, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tip") { _ ->
                Txt(tip.title, size = 15.sp, weight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(30.dp).clip(CircleShape).then(clickMod({ i++ })), contentAlignment = Alignment.Center) { PIcon("arrows-clockwise", t.fg, 15.dp) }
            PIcon("caret-right", t.fg.copy(alpha = 0.5f), 13.dp)
        }
    }
}

@Composable
private fun CategoryChips() {
    val t = tt()
    val en = PhraseStore.enabled
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in Category.entries) {
            val on = c in en
            Box(
                Modifier.weight(1f).height(32.dp).clip(CircleShape)
                    .background(if (on) t.accent.copy(alpha = 0.35f) else t.soft)
                    .then(clickMod({ PhraseStore.toggle(c) })),
                contentAlignment = Alignment.Center,
            ) { FixedFontScale { Txt(c.title, Modifier.padding(horizontal = 3.dp), size = if (c.title.length > 8) 11.5.sp else 13.sp, weight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false, color = t.fg.copy(alpha = if (on) 1f else 0.6f)) } }   // v5.1.1
        }
    }
}

// ───────────────────────────── Verse / dhikr card ─────────────────────────────

@Composable
fun VerseCard() {
    val t = tt()
    val p = PhraseStore.current.value ?: PhraseStore.phrase()
    val font = AppFont.current
    val fav = PhraseStore.isFavorite(p.id)
    GCard(
        Modifier.fillMaxWidth().pointerInput(Unit) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (abs(dx) > 60f) PhraseStore.next() }) { _, d -> dx += d }
        },
        onClick = { PhraseStore.next() },
        padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        AnimatedContent(p.id, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) }, label = "verse") { _ ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.prefix?.let { Text(it, color = t.fg.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                Text(
                    p.text, Modifier.fillMaxWidth(), color = t.fg, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis,
                    fontFamily = font.family, fontWeight = FontWeight.Bold, fontSize = font.size(if (p.plainLength > 90) 16f else 19f),
                    lineHeight = font.size(if (p.plainLength > 90) 16f else 19f) * 1.55f,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (p.kind == Kind.verse) "— " + p.sourceLine else p.sourceLine, Modifier.weight(1f), color = t.fg.copy(alpha = 0.75f),
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            CardIcon("star", if (fav) IcoColors.fg("gold", t.dark) else t.fg) { PhraseStore.toggleFavorite(p.id) }
            CardIcon("export", t.fg) { shareMenu(p) }
            PhraseInfoButton(p)
            CardIcon("arrows-out-simple", t.fg) { verseFull() }
            CardIcon("arrow-right", t.fg) { PhraseStore.next() }
        }
    }
}

@Composable
private fun CardIcon(icon: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).then(clickMod(onClick)), contentAlignment = Alignment.Center) { PIcon(icon, tint, 17.dp) }
}

fun shareMenu(p: Phrase) = Sheets.show {
    SectionTitle(L("مشاركة"))
    ListRow(L("بطاقة ستوري"), "sparkle", "violet", onClick = { Sheets.close(); showStoryCardSheet(StoryCardPayload.fromPhrase(p)) })
    ListRow(L("مشاركة كنص"), "text-aa", "blue", onClick = { Sheets.close(); PhraseStore.shareText(p) })
    ListRow(L("نسخ"), "copy", "slate", onClick = { Sheets.close(); PhraseStore.copy(p.text) })
}

/** Full-size reading of the current text (expand button). */
fun verseFull() = Sheets.show {
    val t = tt()
    val p = PhraseStore.current.value ?: PhraseStore.phrase()
    val font = AppFont.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        p.prefix?.let { Text(it, color = t.fg.copy(alpha = 0.85f), fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        Text(p.text, color = t.fg, textAlign = TextAlign.Center, fontFamily = font.family, fontWeight = FontWeight.Bold,
            fontSize = font.size(if (p.plainLength > 80) 24f else 30f), lineHeight = font.size(if (p.plainLength > 80) 24f else 30f) * 1.6f)
        TranslationBlock("p${p.id}", 16f, center = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (p.kind == Kind.verse) "— " + p.sourceLine else p.sourceLine, color = t.fg.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            PhraseInfoButton(p)
        }
        PrimaryButton(L("التالي"), { PhraseStore.next() }, Modifier.fillMaxWidth(), icon = "arrow-right")
    }
}

// ───────────────────────────── Feature grid ─────────────────────────────

@Composable
internal fun FeatureGrid() {
    Prefs.watch()
    LaunchedEffect(Unit) { Ramadan87.check() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (Ramadan87.effective) RamadanCard()
        // b88 (Marco): tapping search opens its own page (sheet), bar at the top,
        // cancel in the corner, swipe down to close back to Home.
        if (HomeLayout.searchOn()) HomeSearchBar { Sheets.show { HomeSearchPage() } }
        FeatureGridBody()
    }
}

@Composable
private fun HomeSearchBar(onOpen: () -> Unit) {
    val t = tt()
    Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp))
        .background(if (t.dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.94f))
        .border(1.dp, t.fg.copy(alpha = if (t.dark) 0.14f else 0.08f), RoundedCornerShape(16.dp))
        .then(clickMod(onOpen)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PIcon("magnifying-glass", t.fg.copy(alpha = 0.55f), 18.dp)
        Txt(L("ابحث عن زر…"), size = 15.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.55f))
    }
}

/** b88: the search page itself — field pinned at the top, keyboard ready,
 *  suggestions underneath, clear cancel in the corner; swipe down closes. */
@Composable
private fun HomeSearchPage() {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxWidth().heightIn(min = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f).focusRequester(focus), singleLine = true,
                placeholder = { Txt(L("ابحث عن زر…"), size = 14.sp) },
                leadingIcon = { PIcon("magnifying-glass", tt().fg.copy(alpha = 0.55f), 18.dp) },
                trailingIcon = if (q.isNotEmpty()) {
                    { Box(Modifier.clickable { q = "" }.padding(6.dp)) { PIcon("x-circle", tt().fg.copy(alpha = 0.45f), 18.dp) } }
                } else null,
                shape = RoundedCornerShape(16.dp))
            TextButton(onClick = { Sheets.close() }) { Txt(L("إلغاء"), size = 15.sp, weight = FontWeight.Bold) }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (q.isBlank()) {
                Txt(L("ابحث عن زر…"), Modifier.fillMaxWidth().padding(top = 24.dp),
                    size = 14.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
            } else {
                HomeSearchSuggestions(q, onDone = { Sheets.close() })
            }
        }
    }
}

private val homeSearchKeywords = mapOf(
    "tasbeeh" to "مسبحة استغفار تسبيح ذكر", "mushaf" to "قرآن مصحف سورة آية",
    "story" to "ستوري بطاقة آية صورة فيديو", "prayer" to "صلاة مواقيت أذان",
    "calendar" to "تقويم هجري ميلادي يمني تاريخ", "qibla" to "قبلة اتجاه كعبة",
    "asma" to "أسماء الله الحسنى", "adhkar" to "أذكار صباح مساء نوم", "hisn" to "حصن المسلم أذكار أدعية أبواب",
    "duas" to "دعاء أدعية", "hifz" to "حفظ تحفيظ", "khatma" to "ختمة قرآن",
    "wird" to "ورد قراءة", "settings" to "إعدادات ثيم لغة", "notes" to "ملاحظات",
    "habits" to "عادات", "quit" to "إقلاع ترك", "favorites" to "مفضلة",
    "poems" to "شعر أبيات", "kids" to "أطفال", "fasting" to "صيام صوم",
    "occasions" to "مناسبات رمضان عيد", "gratitude" to "نعم شكر امتنان",
    "widget_design" to "ويدجت أداة", "contact" to "تيليجرام قناة تواصل")

/** b84: suggestions from the first letter over every tile + category (hidden too);
 *  tap opens the tile directly. Tolerant of hamzas/diacritics. */
@Composable
private fun HomeSearchSuggestions(q: String, onDone: () -> Unit) {
    val packs = HomeLayout.packTiles().associateBy { it.id }
    val nq = MushafSearch.norm(q.trim()).lowercase()
    if (nq.isEmpty()) return
    val cats = HomeLayout.orderedCategories().filter {
        HomeLayout.categoryOn(it) && MushafSearch.norm(L(it.titleKey)).lowercase().contains(nq) }
    val tiles = HomeLayout.ordered().withIndex().mapNotNull { (idx, id) ->
        val title = HomeLayout.builtin(id)?.let { if (id == "contact") NavCfg.contactTitle() else L(it.titleKey) }
            ?: packs[id]?.title ?: id
        val cat = HomeLayout.categories.firstOrNull { id in it.tiles }?.let { L(it.titleKey) } ?: ""
        val hay = MushafSearch.norm(title).lowercase() + " " + MushafSearch.norm(cat).lowercase() +
            " " + MushafSearch.norm(homeSearchKeywords[id] ?: "") + " " + id
        if (!hay.contains(nq)) null
        else Triple(when {
            MushafSearch.norm(title).lowercase().startsWith(nq) -> 0
            MushafSearch.norm(title).lowercase().contains(nq) -> 1
            else -> 2
        }, idx, id)
    }.sortedWith(compareBy({ it.first }, { it.second })).take(8).map { it.third }
    // b87 (Marco): surah name or a word from an ayah → tap opens that ayah in the Mushaf.
    var ayat by remember(q) { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(q) {
        val query = q.trim()
        if (query.length < 2) { ayat = emptyList(); return@LaunchedEffect }
        delay(250)
        ayat = withContext(Dispatchers.Default) { runCatching { calAyahSearch(query).take(6) }.getOrDefault(emptyList()) }
    }
    if (tiles.isEmpty() && cats.isEmpty() && ayat.isEmpty()) {
        Txt(L("لا توجد نتائج"), Modifier.fillMaxWidth().padding(vertical = 14.dp),
            size = 14.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (c in cats) CategoryHeader(c, false, HomeLayout.visibleCategoryTiles(c).size) {
            HomeLayout.grouped = true; Prefs.setStr("cat.open", c.id); onDone()
        }
        for (id in tiles) {
            val b = HomeLayout.builtin(id); val pk = packs[id]
            when {
                b != null -> HomeTile(id, if (id == "contact") NavCfg.contactTitle() else L(b.titleKey),
                    b.icon, b.color, tileSubtitle(id), Modifier.fillMaxWidth()) { onDone(); HomeLayout.open(id) }
                pk != null -> HomeTile(id, pk.title, pk.icon, pk.color, pk.subtitle,
                    Modifier.fillMaxWidth()) { onDone(); pk.onClick() }
            }
        }
        if (ayat.isNotEmpty()) {
            HomeSectionLabel(L("من القرآن"), "book-open")
            for (g in ayat) {
                val (s, a) = MushafData.locate(g)
                GCard(Modifier.fillMaxWidth(), onClick = { onDone(); Nav.go("mushaf", "sura=$s&ayah=$a") },
                    padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), corner = 18.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(Mushaf.place(g), size = 13.sp, weight = FontWeight.Bold)
                        if (g < MushafData.ayat.size) Txt(MushafData.ayat[g], size = 16.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** b87 (Marco): the Ramadan experience card — crescent, day counter, iftar/suhur/imsak countdown
 *  from his city's prayer times, khatma + wird, adhkar and qiyam. No music, no hexagram. */
@Composable
private fun RamadanCard() {
    val t = tt()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val today = PrayerApi.day(now).associateBy { it.key }
    val tomorrow = PrayerApi.day(now + 86_400_000L).associateBy { it.key }
    val fajr = today["fajr"]?.time; val maghrib = today["maghrib"]?.time
    val suhurToday = fajr?.minus(Ramadan87.suhurMinutes * 60_000L)
    val suhurTomorrow = tomorrow["fajr"]?.time?.minus(Ramadan87.suhurMinutes * 60_000L)
    val (phaseTitle, target) = when {
        fajr == null || maghrib == null -> L("باقي على الإفطار") to null
        suhurToday != null && now < suhurToday -> L("باقي على السحور") to suhurToday
        now < fajr -> L("باقي على الإمساك (الفجر)") to fajr
        now < maghrib -> L("باقي على الإفطار") to maghrib
        else -> L("باقي على السحور") to suhurTomorrow
    }
    fun countdown(to: Long): String {
        val s = maxOf(0L, (to - now) / 1000)
        return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp), corner = 22.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PIcon("moon", t.accent, 24.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(if (Ramadan87.isRamadan(now)) L("رمضان مبارك") else L("معاينة وضع رمضان"),
                        size = 17.sp, weight = FontWeight.Black)
                    Txt(if (Ramadan87.isRamadan(now))
                            L("اليوم {0} من رمضان", Lang.num(Ramadan87.ramadanDay(now))) + " · " + PrayerApi.placeName()
                        else PrayerApi.placeName(),
                        size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.75f))
                }
                if (target != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(phaseTitle, size = 12.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.8f))
                    Txt(countdown(target), size = 20.sp, weight = FontWeight.Black)
                }
            }
            if (fajr != null && maghrib != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RamadanChip(L("السحور"), PrayerApi.timeText((if (now < maghrib) suhurToday else suhurTomorrow) ?: fajr), Modifier.weight(1f))
                    RamadanChip(L("الإمساك (الفجر)"), PrayerApi.timeText(if (now < fajr) fajr else tomorrow["fajr"]?.time ?: fajr), Modifier.weight(1f))
                    RamadanChip(L("الإفطار (المغرب)"), PrayerApi.timeText(maghrib), Modifier.weight(1f))
                }
            }
            val ks = runCatching { Khatma.ensure(); Khatma.status() }.getOrNull()
            when {
                ks != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(L("ختمة رمضان") + " · " + if (ks.todayDone) L("أتممت وردك اليوم ✅")
                        else L("ورد اليوم {0} صفحة", Lang.num(ks.duePages.size)), size = 13.sp, weight = FontWeight.Bold)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(t.fg.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(ks.progress.coerceIn(0f, 1f)).fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp)).background(t.accent))
                    }
                }
                Wird.isSet -> Txt(L("ورد اليوم") + " · " + if (Wird.metToday()) L("أتممت وردك اليوم ✅")
                    else L("باقي {0} صفحات", Lang.num(maxOf(0, Wird.pages - Wird.readToday()))),
                    size = 13.sp, weight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RamadanButton(L("ختمتي"), "book-open-text", Modifier.weight(1f)) { Nav.go("khatma") }
                RamadanButton(L("الورد اليومي"), "book-bookmark", Modifier.weight(1f)) { Nav.go("wird") }
                RamadanButton(L("الأذكار"), "book.closed.fill", Modifier.weight(1f)) { Nav.go("adhkar") }
                RamadanButton(L("قيام الليل"), "moon", Modifier.weight(1f)) { Nav.go("mushaf") }
            }
        }
    }
}

@Composable
private fun RamadanChip(title: String, time: String, modifier: Modifier) {
    val t = tt()
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(t.fg.copy(alpha = 0.06f)).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Txt(title, size = 11.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Txt(time, size = 13.sp, weight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun RamadanButton(title: String, icon: String, modifier: Modifier, onClick: () -> Unit) {
    val t = tt()
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(t.fg.copy(alpha = 0.06f))
        .then(clickMod(onClick)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        PIcon(icon, t.accent, 16.dp)
        Txt(title, size = 11.sp, weight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** b86: favorites (star) pinned on top, then last opened — same tiles, same destinations. */
@Composable
private fun TopSections(visible: List<String>, tileCell: @Composable (String) -> Unit) {
    val fav = if (HomeLayout.favoritesSectionOn()) HomeLayout.favTiles.distinct().filter { it in visible } else emptyList()   // b88: never twice · b89: dashboard can hide the section
    if (fav.isNotEmpty()) {
        HomeSectionLabel(L("المفضلة"), "star")
        for (row in fav.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (id in row) tileCell(id)
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (HomeLayout.recentOn()) {
        val recent = HomeLayout.recentTiles.distinct().filter { it in visible && it !in fav }.take(4)
        if (recent.isNotEmpty()) {
            HomeSectionLabel(L("آخر أزرار فُتحت"), "clock-counter-clockwise")
            for (row in recent.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in row) tileCell(id)
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeSectionLabel(title: String, icon: String) {
    val t = tt()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PIcon(icon, t.accent, 14.dp)
        Txt(title, size = 13.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.75f))
    }
}

@Composable
internal fun FeatureGridBody() {
    val packs = HomeLayout.packTiles().associateBy { it.id }
    @Composable
    fun tileCell(id: String, modifier: Modifier) {
        val b = HomeLayout.builtin(id)
        val pk = packs[id]
        when {
            b != null -> HomeTile(id, if (id == "contact") NavCfg.contactTitle() else L(b.titleKey), b.icon, b.color, tileSubtitle(id), modifier) { HomeLayout.open(id) }
            pk != null -> HomeTile(id, pk.title, pk.icon, pk.color, pk.subtitle, modifier) { pk.onClick() }
            else -> Spacer(modifier)
        }
    }
    // b77 accordion (Marco): pinned tiles, then each category a full-width strip;
    // tapping it opens its tiles underneath, one category open at a time (last open saved).
    if (HomeLayout.grouped) {
        Prefs.watch()
        val openCat = Prefs.str("cat.open", "quran") ?: "quran"
        // b85: one snapshot per recompose (no repeated ordered()/JSON walks per category),
        // so a panel change reflects on Home immediately.
        val visibleAll = HomeLayout.visibleTiles()
        val topIds = (if (HomeLayout.favoritesSectionOn()) HomeLayout.favTiles.toSet() else emptySet()) + if (HomeLayout.recentOn())
            HomeLayout.recentTiles.distinct().filter { it in visibleAll && it !in HomeLayout.favTiles }.take(4) else emptyList()
        val visible = visibleAll.filter { it !in topIds }   // b88: favorites/recent on top only, never twice
        val hiddenCats = HomeLayout.hiddenCats
        val cats = HomeLayout.orderedCategories().mapNotNull { c ->
            if (!HomeLayout.categoryOn(c) || c.id in hiddenCats) null
            else visible.filter { it in c.tiles }.takeIf { it.isNotEmpty() }?.let { c to it }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TopSections(visibleAll) { id -> tileCell(id, Modifier.weight(1f)) }
            for (row in visible.filter { it in HomeLayout.pinned }.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in row) tileCell(id, Modifier.weight(1f))
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            for ((c, catTiles) in cats) {
                val open = openCat == c.id
                CategoryHeader(c, open, catTiles.size) { Prefs.setStr("cat.open", if (open) "" else c.id) }
                AnimatedVisibility(visible = open,
                    enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (row in catTiles.chunked(2)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (id in row) tileCell(id, Modifier.weight(1f))
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            for (row in visible.filter { it !in HomeLayout.categorized }.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in row) tileCell(id, Modifier.weight(1f))
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else {
        val visibleAll = HomeLayout.visibleTiles()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TopSections(visibleAll) { id -> tileCell(id, Modifier.weight(1f)) }
            val topIds = (if (HomeLayout.favoritesSectionOn()) HomeLayout.favTiles.toSet() else emptySet()) + if (HomeLayout.recentOn())
                HomeLayout.recentTiles.distinct().filter { it in visibleAll && it !in HomeLayout.favTiles }.take(4) else emptyList()
            for (row in visibleAll.filter { it !in topIds }.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (id in row) tileCell(id, Modifier.weight(1f))
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** b77: category strip (icon + name + count); tapping opens/closes its accordion. */
@Composable
private fun CategoryHeader(c: HomeLayout.HomeCategory, open: Boolean, n: Int, onClick: () -> Unit) {
    val t = tt()
    val rot by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "catChevron")
    Box(
        Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(18.dp))
            .background(if (t.dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.94f))
            .border(1.dp, t.fg.copy(alpha = if (t.dark) 0.14f else 0.08f), RoundedCornerShape(18.dp))
            .then(clickMod(onClick)),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            ThemedTile(c.icon, c.color, 34.dp, tileId = "cat_" + c.id)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(L(c.titleKey), size = 15.sp, weight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Txt(L("{0} أزرار", Lang.num(n)), size = 11.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.65f), maxLines = 1)
            }
            Box(Modifier.rotate(rot)) { PIcon("caret-down", t.fg.copy(alpha = 0.45f), 16.dp) }
        }
    }
}

private fun safe(f: () -> String?): String? = runCatching { f() }.getOrNull()?.takeIf { it.isNotBlank() }

fun tileSubtitle(id: String): String? = when (id) {
    "contact" -> L("قناة تفاؤل في تيليجرام")
    "report" -> safe { PrayerApi.commitmentPercent()?.let { L("الالتزام {0}٪", Lang.num(it)) } }
    "prayer" -> safe { if (PrayerApi.day().isEmpty()) null else L("{0}/٥ اليوم", Lang.num(PrayerApi.prayedCount(System.currentTimeMillis()))) }
    "mushaf" -> safe { mushafHomeLine() }
    "story" -> safe { mushafHomeLine() } ?: L("آية كريمة")
    "tasbeeh" -> Prefs.int("tsb.total").takeIf { it > 0 }?.let { Lang.num(it) }
    "wird" -> if (Wird.isSet) Lang.num(minOf(Wird.readToday(), Wird.pages)) + "/" + Lang.num(Wird.pages) else null
    "kids" -> Kids.total.takeIf { it > 0 }?.let { Lang.num(it) }
    "dal" -> Dal.installs.takeIf { it > 0 }?.let { Lang.num(it) }
    "asma" -> if (Prefs.bool("asma.done")) "${Lang.num(99)} / ${Lang.num(99)}" else Prefs.int("asma.idx").takeIf { it > 0 }?.let { "${Lang.num(it + 1)} / ${Lang.num(99)}" }
    "habits" -> safe { habitsHomeLine() }
    "occasions" -> safe { occasionHomeLine() }
    "challenge" -> safe { challengeHomeLine() }
    "khatma" -> safe { khatmaHomeLine() }
    "gratitude" -> safe { gratitudeHomeLine() }
    "daily_goals" -> safe { dailyGoalsHomeLine() }
    "favorites" -> PhraseStore.favorites.size.takeIf { it > 0 }?.let { Lang.num(it) }
    "countries" -> safe { CountriesModel.homeLine() }
    else -> null
}

@Composable
private fun HomeTile(id: String, title: String, icon: String, color: String, sub: String?, modifier: Modifier, capsule: Boolean = false, onClick: () -> Unit) {
    val t = tt()
    val nt = Remote.newTiles                                        // v5.2 vc67: «جديد» pill
    val isNew = NewBadges.shows(id, nt, Remote.newTilesDays)                             // reads NewBadges.seen (state) → recomposes when opened
    Box(modifier) {
    GCard(Modifier.fillMaxWidth().height(64.dp), onClick = { NewBadges.opened(id, nt); HomeLayout.recordRecent(id); onClick() }, onLongClick = {
        Sheets.show {
            SectionTitle(title)
            ListRow(L("تخصيص الشاشة الرئيسية"), "squares-four", "teal", onClick = { Sheets.close(); Nav.go("home_customize") })
            ListRow(if (id in HomeLayout.favTiles) L("إزالة من المفضلة") else L("تثبيت في المفضلة"), "star", "gold",
                onClick = { Sheets.close(); HomeLayout.toggleFav(id) })
            ListRow(L("إخفاء هذا المربع"), "eye-slash", "slate", onClick = { Sheets.close(); HomeLayout.toggle(id) })   // b85: every tile hideable, settings included
        }
    }, padding = PaddingValues(horizontal = if (capsule) 16.dp else 12.dp), corner = if (capsule) 32.dp else 18.dp) {   // b76: separate liquid capsule
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            ThemedTile(icon, color, 34.dp, tileId = id)   // v4.9.6: iOS 34 pt
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(title, size = 14.sp, weight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) Txt(sub, size = 11.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    // RTL: TopEnd = the top-left corner, away from the icon
    if (isNew) NewPill(t.accent, Modifier.align(Alignment.TopEnd).padding(end = 10.dp).offset(y = (-8).dp))   // on the top edge, clear of the title
    }
}

// ───────────────────────────── Decor band (port of Decor310 DecorBand) ─────────────────────────────

@Composable
fun DecorBand() {
    val d = tt().decor ?: return
    if (d.band.isEmpty()) return
    val inf = rememberInfiniteTransition(label = "sway")
    val phase by inf.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "ph")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 0.dp).offset(y = 0.dp).height(d.height.dp).layoutBleed()) {
        val W = maxWidth
        val H = maxHeight
        // The band is drawn left-to-right in screen coordinates (x fractions are physical, like iOS leading = left in its art)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            d.band.forEachIndexed { i, it ->
                if (it.strip) {
                    DecorImage(it.image, Modifier.width(W).heightIn(max = H * 0.75f).align(Alignment.TopCenter))
                } else {
                    val w = it.w.dp
                    val lead = (W * it.x - w / 2).coerceIn(0.dp, (W - w).coerceAtLeast(0.dp))
                    val rot = if (it.sway) (sin(phase * 1.5f + i * 1.3f) * 4f) else 0f
                    DecorImage(
                        it.image,
                        Modifier.align(if (it.bottom) Alignment.BottomStart else Alignment.TopStart)
                            .offset(x = lead, y = if (it.bottom) 0.dp else it.y.dp).width(w)
                            .graphicsLayer { rotationZ = rot; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f); scaleX = if (it.flip) -1f else 1f },
                    )
                }
            }
        }
    }
}

/** Lets the band reach the screen edges past the Home padding (18 dp each side). */
private fun Modifier.layoutBleed(): Modifier = this.layout { measurable, constraints ->
    val extra = (36 * density).toInt()
    val p = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
}
