package com.alsalmi.tafaul

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// W3 Content — data layer (port of App/AdhkarView.swift CtAdhkar + Dhikr, Adhkar321.swift CtTextScale/streak, TasbeehView.swift CtTasbeeh).

/** One entry of the verified adhkar files (adhkar_sabah_masa.json / adhkar_salah_nawm.json, shipped verbatim). */
class Dhikr(
    val id: String, val time: String, val text: String, val masaText: String?, val count: Int, val kind: String,
    val source: String?, val grade: String?, val reward: String?, val basmala: String?, val surah: String?, val note: String?,
    val category: String?, val title: String?, val altNote: String?, val ref: String?, val type: String?, val status: String?,
    val partial: Boolean?,
    /** Id in the translation tables (Content.strings / quran_meanings.json) = the id inside the JSON file. */
    val trBase: String,
    /** Item published from the dashboard (its translations travel with it). */
    val extra: ExtraItem? = null,
) {
    fun textFor(s: AdhkarSession): String = if (s == AdhkarSession.masa) (masaText ?: text) else text
    fun fits(s: AdhkarSession) = time == s.name || (time == "both" && (s == AdhkarSession.sabah || s == AdhkarSession.masa))
    val kindTitle: String get() = when (kind) {
        "quran" -> surah?.let { if (Lang.isArabic) "سورة $it" else L("قرآن") + " · " + it } ?: L("قرآن")
        "dua" -> L("دعاء")
        else -> L("ذكر")
    }
    val isQuran get() = kind == "quran" || type == "ayah"
    val typeTitle: String get() = if (isQuran) L("آية قرآنية") else when (type ?: kind) { "dua" -> L("دعاء"); "hadith" -> L("حديث نبوي"); else -> L("ذكر") }
    val disputed get() = status == "disputed"
    val disputedLabel: String get() = if (isQuran) L("حديث فضلها مختلف فيه") else L("مختلف في درجته")
    val sourceLine: String get() {
        val r = ref
        if (r.isNullOrEmpty()) return typeTitle
        return typeTitle + " · " + r + (if (partial == true) L(" (من الآية)") else "")
    }
    /** Translation key (adds «#m» for the evening wording). */
    fun trKey(s: AdhkarSession?) = trBase + (if (s == AdhkarSession.masa && masaText != null) "#m" else "")
    /** Translation text for this item (published items carry their own). */
    fun translation(s: AdhkarSession?): String? = if (extra != null) extra.translation else Tr.text(trKey(s))
    val detail: CtSourceDetail get() {
        if (isQuran) {
            var full = L("القرآن الكريم، سورة ") + (ref ?: surah ?: "")
            if (partial == true) full += L(" — جزء من الآية")
            full += L("\nالنص بالرسم العثماني من مشروع تنزيل (tanzil.net)، منقول حرفيًا دون تغيير.")
            val why: String? = if (source?.startsWith("القرآن") ?: true) null else source?.let { L("سبب قراءتها هنا: ") + it }
            val g: String? = why?.let { w -> grade?.let { w + L("\nالدرجة: ") + it } ?: w }
            return CtSourceDetail(typeTitle, text, ref = ref, full = full, grade = g, note = note, disputed = disputed, quran = true)
        }
        val n = listOfNotNull(note, altNote).joinToString("\n")
        return CtSourceDetail(typeTitle, text, ref = ref, full = source, grade = grade, note = n.ifEmpty { null }, disputed = disputed)
    }

    companion object {
        private fun JSONObject.s(k: String): String? = if (has(k) && !isNull(k)) opt(k)?.let { if (it is String) it else it.toString() } else null
        fun of(o: JSONObject, timeTag: String? = null): Dhikr {
            val raw = o.s("id") ?: "0"
            val alt = o.optJSONObject("alt")?.let { if (it.has("note") && !it.isNull("note")) it.getString("note") else null }
            return Dhikr(
                id = if (timeTag != null) "$timeTag.$raw" else raw, time = timeTag ?: (o.s("time") ?: "both"), text = o.getString("text"),
                masaText = o.s("masa_text"), count = maxOf(1, o.optInt("count", 1)), kind = o.s("kind") ?: "dhikr",
                source = o.s("source"), grade = o.s("grade") ?: o.s("grading"), reward = o.s("reward"), basmala = o.s("basmala"),
                surah = o.s("surah"), note = o.s("note"), category = o.s("category"), title = o.s("title") ?: o.s("label"),
                altNote = alt, ref = o.s("ref"), type = o.s("type"), status = o.s("status"),
                partial = if (o.has("partial") && !o.isNull("partial")) o.optBoolean("partial") else null, trBase = raw,
            )
        }
        /** v3.9 published content merged into its native place (Merge39.swift NativeMerge.make). Qur'an never accepted. */
        fun ofExtra(i: ExtraItem, time: String, category: String? = null): Dhikr? {
            if (i.kind == "quran") return null
            val kind = when (i.kind) { "dua" -> "dua"; "hadith" -> "hadith"; else -> "dhikr" }
            val id = if (i.id.startsWith("srv.")) i.id else "srv.${i.id}"
            return Dhikr(id, time, i.ar, null, maxOf(1, i.count ?: 1), kind, i.source, null, null, null, null, i.note, category, null, null,
                i.source, null, null, null, id, i)
        }
    }
}

enum class AdhkarSession(val symbol: String) {
    sabah("sunrise.fill"), masa("moon.stars.fill"), salah("hands.sparkles.fill"), nawm("bed.double.fill");
    val title: String get() = when (this) { sabah -> L("أذكار الصباح"); masa -> L("أذكار المساء"); salah -> L("أذكار بعد الصلاة"); nawm -> L("أذكار النوم") }
    val short: String get() = when (this) { sabah -> L("الصباح"); masa -> L("المساء"); salah -> L("بعد الصلاة"); nawm -> L("النوم") }
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } }
}

object CtDay {
    fun of(t: Long = System.currentTimeMillis()): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(t))
}

/** The adhkar store (port of CtAdhkar). Prefs keys as iOS: adhkar.favs, adhkar.left.<day>.<session>[.<prayer>], adhkar.done.<session>. */
object CtAdhkar {
    /** Bumped on every change; composables read it to recompose. */
    val ver = mutableIntStateOf(0)
    private fun bump() { ver.intValue++ }

    private val extraFile: Pair<List<Dhikr>, List<Dhikr>> by lazy {
        runCatching {
            val o = JSONObject(App.ctx.assets.open("adhkar_salah_nawm.json").bufferedReader().readText())
            fun tag(k: String, t: String): List<Dhikr> = o.optJSONArray(k)?.let { a -> List(a.length()) { Dhikr.of(a.getJSONObject(it), t) } } ?: emptyList()
            (tag("after_salah", "salah") + tag("sleep", "nawm")) to tag("duas", "dua")
        }.getOrDefault(emptyList<Dhikr>() to emptyList())
    }
    val baseAll: List<Dhikr> by lazy {
        val main = runCatching { val a = JSONArray(App.ctx.assets.open("adhkar_sabah_masa.json").bufferedReader().readText()); List(a.length()) { Dhikr.of(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        main + extraFile.first
    }
    val baseDuas: List<Dhikr> get() = extraFile.second

    private var serverKey = -1
    private var serverAll: List<Dhikr> = emptyList()
    private var serverDuas: List<Dhikr> = emptyList()
    private fun syncServer() {
        val v = Extras.version.intValue
        if (v == serverKey) return
        serverKey = v
        serverAll = AdhkarSession.entries.flatMap { s -> (Extras.adhkar[s.name] ?: emptyList()).filter { it.kind == "dhikr" || it.kind == "dua" || it.kind == "hadith" }.mapNotNull { Dhikr.ofExtra(it, s.name) } }
        serverDuas = Extras.duas.flatMap { (cat, l) -> l.filter { it.kind == "dua" || it.kind == "dhikr" }.mapNotNull { Dhikr.ofExtra(it, "dua", cat) } }
    }
    val all: List<Dhikr> get() { syncServer(); return baseAll + serverAll }
    val duas: List<Dhikr> get() { syncServer(); return baseDuas + serverDuas }
    val sessions: List<AdhkarSession> get() = AdhkarSession.entries.filter { s -> all.any { it.fits(s) } }
    fun byId(id: String): Dhikr? = all.firstOrNull { it.id == id } ?: duas.firstOrNull { it.id == id }

    // favourites (synced key)
    val favs: Set<String> get() = Prefs.strList("adhkar.favs").toSet()
    fun isFav(id: String) = id in favs
    fun toggleFav(id: String) {
        val f = Prefs.strList("adhkar.favs").toMutableList()
        if (id in f) f.remove(id) else f.add(id)
        Prefs.setStrList("adhkar.favs", f); Haptics.tick(); bump()
    }

    // session + counters
    val session = mutableStateOf(defaultSession())
    val focus = mutableStateOf<String?>(null)
    /** Bumped when a finished dhikr auto-advances the focus (the list scrolls to it). */
    val advanced = mutableIntStateOf(0)
    private var remaining: MutableMap<String, Int> = HashMap()
    private var stateKey = ""
    private var manualAt = 0L

    /** Morning from Fajr until Asr, evening from Asr until Fajr. */
    fun defaultSession(now: Long = System.currentTimeMillis()): AdhkarSession {
        val d = runCatching { PrayerApi.day(now) }.getOrDefault(emptyList())
        val fajr = d.firstOrNull { it.key == "fajr" }?.time; val asr = d.firstOrNull { it.key == "asr" }?.time
        if (fajr == null || asr == null) return if (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) < 14) AdhkarSession.sabah else AdhkarSession.masa
        return if (now >= fajr && now < asr) AdhkarSession.sabah else AdhkarSession.masa
    }
    /** The current obligatory prayer (iOS PrayerStore.current): rawValue fajr 0, dhuhr 2, asr 3, maghrib 4, isha 5; null after sunrise until Dhuhr. */
    fun currentPrayerRaw(now: Long = System.currentTimeMillis()): Int? {
        val d = runCatching { PrayerApi.day(now) }.getOrDefault(emptyList())
        if (d.isEmpty()) return null
        val raw = mapOf("fajr" to 0, "dhuhr" to 2, "asr" to 3, "maghrib" to 4, "isha" to 5)
        var cur: Int? = null
        for (p in d) { val r = raw[p.key] ?: continue; if (p.time <= now) cur = r }
        if (cur == 0) { val sr = d.firstOrNull { it.key == "sunrise" }?.time; if (sr != null && sr <= now) return null }
        return cur
    }
    private fun key(s: AdhkarSession = session.value): String {
        var k = "adhkar.left.${CtDay.of()}.${s.name}"
        if (s == AdhkarSession.salah) currentPrayerRaw()?.let { k += ".$it" }
        return k
    }
    val items: List<Dhikr> get() = all.filter { it.fits(session.value) }

    fun load() {
        stateKey = key()
        remaining = HashMap()
        Prefs.str(stateKey)?.let { s -> runCatching { val o = JSONObject(s); o.keys().forEach { remaining[it] = o.getInt(it) } } }
        focus.value = items.firstOrNull { left(it) > 0 }?.id
        bump()
    }
    fun ensureLoaded() { if (stateKey != key()) load() }
    private fun save() { Prefs.setStr(stateKey, JSONObject(remaining as Map<*, *>).toString()); bump() }

    fun switchTo(s: AdhkarSession, manual: Boolean = true) { session.value = s; if (manual) manualAt = System.currentTimeMillis(); load() }
    /** On returning to the app: follow the time of day unless the user picked a session recently (3 h). */
    fun autoSession() {
        if (manualAt > 0 && System.currentTimeMillis() - manualAt < 3 * 3600_000L) { load(); return }
        session.value = defaultSession(); load()
    }

    fun left(x: Dhikr): Int = remaining[x.id] ?: x.count
    val progress: Float get() {
        val it = items; val total = it.sumOf { d -> d.count }
        if (total == 0) return 0f
        return (total - it.sumOf { left(it) }).toFloat() / total
    }
    val finishedItems: Int get() = items.count { left(it) == 0 }

    private val main = Handler(Looper.getMainLooper())
    fun tap(x: Dhikr) {
        if (stateKey != key()) load()      // a new day began
        val l = left(x)
        if (l <= 0) return
        remaining[x.id] = l - 1
        save()
        if (l - 1 == 0) {
            Haptics.tick(strong = true)
            val next = items.firstOrNull { left(it) > 0 }
            if (next != null) main.postDelayed({ focus.value = next.id; advanced.intValue++; bump() }, 350) else markDone()
        } else Haptics.tick()
    }
    fun reset(x: Dhikr) { remaining[x.id] = x.count; save() }
    fun resetAll() { remaining = HashMap(); save(); focus.value = items.firstOrNull()?.id; Haptics.tick(strong = true) }

    private fun markDone() {
        val s = session.value
        val set = Prefs.strList("adhkar.done.${s.name}").toMutableSet()
        set.add(CtDay.of())
        Prefs.setStrList("adhkar.done.${s.name}", set.toList())
        bump()
        Celebrate.fire(L("أتممت {0}", s.title), L("تقبّل الله منك"), withReward = false)
    }
    fun done(s: AdhkarSession, dayMillis: Long): Boolean = CtDay.of(dayMillis) in Prefs.strList("adhkar.done.${s.name}")

    /** Consecutive days up to today on which this session was completed (still counts today when only yesterday is done). */
    fun streak(s: AdhkarSession, now: Long = System.currentTimeMillis()): Int {
        val doneSet = Prefs.strList("adhkar.done.${s.name}").toSet()
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }
        if (CtDay.of(c.timeInMillis) !in doneSet) c.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (CtDay.of(c.timeInMillis) in doneSet && n < 3660) { n++; c.add(Calendar.DAY_OF_YEAR, -1) }
        return n
    }
}

/** Text size for the adhkar and duas (pref Double "adhkar.textScale", 1 = normal). */
object CtTextScale {
    const val key = "adhkar.textScale"
    val steps = listOf(0.85, 1.0, 1.15, 1.3, 1.5, 1.75)
    fun clamp(v: Double) = v.coerceIn(steps.first(), steps.last())
    fun up(v: Double) = steps.firstOrNull { it > v + 0.001 } ?: steps.last()
    fun down(v: Double) = steps.lastOrNull { it < v - 0.001 } ?: steps.first()
    fun percent(v: Double) = Lang.num(Math.round(clamp(v) * 100).toInt()) + Lang.pct
    val value: Double get() = clamp(Prefs.double(key, 1.0))
    fun set(v: Double) = Prefs.setDouble(key, clamp(v))
}

/** المسبحة (port of CtTasbeeh). Prefs keys as iOS: tsb.sel tsb.target tsb.count tsb.total tsb.rounds. */
object CtTasbeeh {
    /** Exactly as TasbeehView.swift. */
    val adhkar: List<String> = listOf("سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "لاَ إِلَهَ إِلاَّ اللَّهُ", "أَسْتَغْفِرُ اللَّهَ")
    /** Short references (verified on dorar.net). */
    val refs: List<String> = listOf("مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٢١٣٧", "مسلم ٥٩١")
    val ver = mutableIntStateOf(0)
    var selected: Int
        get() = Prefs.int("tsb.sel").coerceIn(0, adhkar.size - 1)
        set(v) { Prefs.setInt("tsb.sel", v.coerceIn(0, adhkar.size - 1)); Prefs.setInt("tsb.count", 0); ver.intValue++ }
    var target: Int
        get() = Prefs.int("tsb.target").let { if (it == 33 || it == 100) it else 33 }
        set(v) { Prefs.setInt("tsb.target", v); ver.intValue++ }
    val count get() = Prefs.int("tsb.count")
    val total get() = Prefs.int("tsb.total")
    val rounds get() = Prefs.int("tsb.rounds")
    val progress: Float get() = count.toFloat() / target
    private val main = Handler(Looper.getMainLooper())
    fun increment() {
        val c = count + 1
        Prefs.setInt("tsb.count", c); Prefs.setInt("tsb.total", total + 1)
        runCatching { TsbGoal.tap() }   // v5.3: daily goal + streak
        if (c >= target) {
            Haptics.tick(strong = true)
            Prefs.setInt("tsb.rounds", rounds + 1)
            main.postDelayed({ if (count >= target) { Prefs.setInt("tsb.count", 0); ver.intValue++ } }, 600)
        } else Haptics.tick(strong = c % 10 == 0)
        ver.intValue++
    }
    fun reset() { Prefs.setInt("tsb.count", 0); Haptics.tick(strong = true); ver.intValue++ }
    fun resetAll() { Prefs.setInt("tsb.count", 0); Prefs.setInt("tsb.total", 0); Prefs.setInt("tsb.rounds", 0); Haptics.tick(strong = true); ver.intValue++ }
}

/** Letters only, for searching text with tashkeel (Duas.swift ctPlain). */
fun ctPlain(s: String): String = buildString {
    for (ch in s) {
        val u = ch.code
        when {
            u in 0x064B..0x065F || u == 0x0670 || u in 0x06D6..0x06ED || u == 0x0640 -> {}
            u == 0x0622 || u == 0x0623 || u == 0x0625 || u == 0x0671 -> append('ا')
            u == 0x0649 -> append('ي')
            u == 0x0629 -> append('ه')
            else -> append(ch)
        }
    }
}
