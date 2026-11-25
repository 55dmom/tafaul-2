package com.alsalmi.tafaul

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

// Port of iOS App/Mushaf.swift (data, search, bookmarks, meanings) and App/MushafStop41.swift (the «وقفت هنا» store).
// Text: Tanzil Quran Text (Uthmani 1.1), assets/quran-uthmani.txt byte-for-byte. Its SHA-256 is checked before anything
// is shown; a file that does not match is never displayed. The characters are never changed.

object Mushaf {
    const val expectedSHA256 = "7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326"
    /** Arabic-Indic digits whatever the UI language (ayah numbers / page numbers in the mushaf). */
    fun digits(n: Int): String = buildString { for (c in n.toString()) append(if (c in '0'..'9') '\u0660' + (c - '0') else c) }
    fun surahName(s: Int): String { val i = MushafMeta.surahs[s - 1]; return if (Lang.isArabic) i.name else i.tname }
    fun place(g: Int): String { val (s, a) = MushafData.locate(g); return L("سورة {0}، الآية {1}", surahName(s), ar(a)) }
    /** iOS Int.ar: the number in the UI language's digits. */
    fun ar(n: Int): String = Lang.num(n)
    fun juzOf(g: Int): Int { var j = 1; MushafMeta.juz.forEachIndexed { i, (s, a) -> if (MushafData.global(s, a) <= g) j = i + 1 }; return j }
}

object MushafData {
    @Volatile var ayat: List<String> = emptyList(); private set
    @Volatile var verified = false; private set
    @Volatile var loaded = false; private set
    /** null = not loaded yet; true = verified; false = refused (the text is never shown). Compose state. */
    val ready = mutableStateOf<Boolean?>(null)
    private val lock = Any()

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Loads and verifies the bundled Tanzil file once (call off the main thread). */
    fun load(): Boolean = synchronized(lock) {
        if (loaded) return verified
        loaded = true
        val ok = runCatching {
            val data = App.ctx.assets.open("quran-uthmani.txt").use { it.readBytes() }
            if (sha256(data) != Mushaf.expectedSHA256) return@runCatching false
            val out = ArrayList<String>(MushafMeta.total)
            for (line in String(data, Charsets.UTF_8).split('\n')) {
                if (line.isEmpty() || line.startsWith("#")) continue
                val p = line.split('|', limit = 3)
                if (p.size != 3) continue
                val s = p[0].toIntOrNull() ?: continue
                val a = p[1].toIntOrNull() ?: continue
                if (s < 1 || s > 114) continue
                if (out.size != MushafMeta.surahs[s - 1].start + a - 1) return@runCatching false   // every ayah in sequence
                out.add(p[2].trimEnd('\r'))
            }
            if (out.size != MushafMeta.total) return@runCatching false
            ayat = out
            true
        }.getOrDefault(false)
        verified = ok
        ready.value = ok
        ok
    }
    suspend fun loadAsync(): Boolean = if (loaded) verified else withContext(Dispatchers.IO) { load() }

    fun global(s: Int, a: Int) = MushafMeta.surahs[s - 1].start + a - 1
    fun locate(g: Int): Pair<Int, Int> {
        var lo = 0; var hi = MushafMeta.surahs.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (MushafMeta.surahs[mid].start <= g) lo = mid else hi = mid - 1 }
        return (lo + 1) to (g - MushafMeta.surahs[lo].start + 1)
    }
    fun juzRange(j: Int): IntRange {
        val (s, a) = MushafMeta.juz[j - 1]
        val lo = global(s, a)
        val hi = if (j < 30) MushafMeta.juz[j].let { global(it.first, it.second) } - 1 else MushafMeta.total - 1
        return lo..hi
    }
    fun surahRange(s: Int): IntRange { val i = MushafMeta.surahs[s - 1]; return i.start until i.start + i.ayas }

    // Compared canonically (NFD), as Swift's String == does: the file has shadda+fatha where these literals have fatha+shadda.
    private fun canon(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
    private val basmalaTail = listOf("ٱللَّهِ", "ٱلرَّحْمَـٰنِ", "ٱلرَّحِيمِ").map { canon(it) }
    private val bism = listOf("بِسْمِ", "بِّسْمِ").map { canon(it) }
    /** Tanzil puts the basmala at the start of ayah 1 (surahs 2–114 except 9). It is shown as the surah's heading line,
     *  the remaining characters as ayah 1 — the characters themselves are not changed. */
    fun split(g: Int): Pair<String?, String> {
        val t = ayat[g]
        val (s, a) = locate(g)
        if (a != 1 || s == 1 || s == 9) return null to t
        val w = t.split(' ', limit = 5)
        if (w.size == 5 && canon(w[0]) in bism && w.subList(1, 4).map { canon(it) } == basmalaTail) return w.subList(0, 4).joinToString(" ") to w[4]
        return null to t
    }
}

/** Search tolerant of diacritics and of Uthmani spelling (port of MushafSearch). */
object MushafSearch {
    private var strictA: List<String> = emptyList(); private var strictB: List<String> = emptyList(); private var loose: List<String> = emptyList()
    private val lock = Any()

    fun norm(s: String, dagger: Boolean = true, loose: Boolean = false): String {
        val out = StringBuilder()
        var lastSpace = true
        var i = 0
        while (i < s.length) {
            val v = s.codePointAt(i); i += Character.charCount(v)
            if (v in 0x064B..0x065F || v in 0x06D6..0x06ED || v == 0x0640 || v in 0x08F0..0x08FF || v in 0x0610..0x061A || v == 0x0621) continue
            var c = v
            when (v) {
                0x0670 -> { if (!dagger) continue; c = 'ا'.code }
                0x0671, 0x0623, 0x0625, 0x0622, 0x0672, 0x0673 -> c = 'ا'.code
                0x0649, 0x0626, 0x06CC -> c = 'ي'.code
                0x0629 -> c = 'ه'.code
                0x0624 -> c = 'و'.code
                0x06A9 -> c = 'ك'.code
            }
            if (Character.isWhitespace(c)) { if (loose || lastSpace) continue; out.append(' '); lastSpace = true; continue }
            if (loose && (c == 'ا'.code || c == 'و'.code || c == 'ي'.code)) continue
            out.appendCodePoint(c); lastSpace = false
        }
        if (out.endsWith(" ")) out.setLength(out.length - 1)
        return out.toString()
    }
    private fun build() = synchronized(lock) {
        if (strictA.isNotEmpty()) return
        val ay = MushafData.ayat
        strictA = ay.map { norm(it) }; strictB = ay.map { norm(it, dagger = false) }; loose = ay.map { norm(it, loose = true) }
    }
    /** Global ayah indices: exact-letter matches first, then looser spelling matches. */
    fun search(q: String): List<Int> {
        if (!MushafData.verified) return emptyList()
        val a = norm(q); val b = norm(q, dagger = false); val l = norm(q, loose = true)
        if (a.codePointCount(0, a.length) < 2) return emptyList()
        build()
        val first = ArrayList<Int>(); val second = ArrayList<Int>()
        val useLoose = l.codePointCount(0, l.length) >= 3
        for (i in strictA.indices) {
            if (strictA[i].contains(a) || strictB[i].contains(b)) first.add(i)
            else if (useLoose && loose[i].contains(l)) second.add(i)
        }
        return first + second
    }
}

/** Bookmarks ("mushaf.marks", newest first) and the last reading position ("mushaf.last") — synced keys, same as iOS. */
object MushafMarks {
    val marks = mutableStateListOf<Int>()
    val last = mutableStateOf<Int?>(null)
    private var inited = false
    fun ensure() { if (!inited) { inited = true; reload() } }
    fun reload() {
        marks.clear(); marks.addAll(Prefs.intList("mushaf.marks").filter { it in 0 until MushafMeta.total })
        val l = if (Prefs.has("mushaf.last")) Prefs.int("mushaf.last", -1) else -1
        last.value = if (l in 0 until MushafMeta.total) l else null
    }
    fun contains(g: Int): Boolean { ensure(); return g in marks }
    fun toggle(g: Int) { ensure(); if (g in marks) marks.remove(g) else marks.add(0, g); Prefs.setIntList("mushaf.marks", marks.toList()) }
    fun remove(g: Int) { ensure(); marks.remove(g); Prefs.setIntList("mushaf.marks", marks.toList()) }
    fun setLast(g: Int) { ensure(); if (g == last.value || g !in 0 until MushafMeta.total) return; last.value = g; Prefs.setInt("mushaf.last", g) }
}

/** «وقفت هنا»: one reading-stop mark ("mushaf.stop" = global ayah index, "mushaf.stopAt" = when). On this phone only. */
object MushafStop {
    val g = mutableStateOf<Int?>(null)
    private var inited = false
    fun ensure() {
        if (inited) return; inited = true
        val v = if (Prefs.has("mushaf.stop")) Prefs.int("mushaf.stop", -1) else -1
        g.value = if (v in 0 until MushafMeta.total) v else null
    }
    fun set(ayah: Int) {
        if (ayah !in 0 until MushafMeta.total) return
        g.value = ayah; Prefs.setInt("mushaf.stop", ayah); Prefs.setDouble("mushaf.stopAt", System.currentTimeMillis() / 1000.0)
        Haptics.tick()
    }
    fun clear() { g.value = null; Prefs.remove("mushaf.stop"); Prefs.remove("mushaf.stopAt") }
    val page: Int? get() { ensure(); return g.value?.let { MushafPages.page(it) } }
    /** «البقرة ٢٥٥ — ص ٤٢» */
    val label: String? get() {
        ensure()
        val g = g.value ?: return null
        val (s, a) = MushafData.locate(g)
        return L("{0} {1} — ص {2}", Mushaf.surahName(s), Mushaf.ar(a), Mushaf.ar(MushafPages.page(g)))
    }
}

/** Translations of meaning (QuranEnc, fetched per surah on demand and cached on the device, shown verbatim). */
object MeaningStore {
    sealed class State { object Loading : State(); class Ok(val d: Map<Int, Pair<String, String>>, val v: String) : State(); object Failed : State() }
    val states = mutableStateMapOf<Int, State>()
    private var lang = ""
    private var latest: String? = null
    private var latestChecked = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    class Info(val key: String, val version: String, val title: String)
    val info: Info? get() = QuranMeaning.set()?.let { Info(it.optString("key"), it.optString("version"), it.optString("title")) }?.takeIf { it.key.isNotEmpty() }

    private fun resetIfLangChanged() { val c = Lang.current.code; if (c != lang) { lang = c; states.clear(); latest = null; latestChecked = false } }
    fun state(s: Int): State? { resetIfLangChanged(); return states[s] }

    private fun path(key: String, s: Int) = "quran/quranenc/$key/$s.json"
    fun readCache(key: String, s: Int): Pair<Map<Int, Pair<String, String>>, String>? = runCatching {
        val o = JSONObject(FileStore.read(path(key, s)) ?: return null)
        val t = o.getJSONArray("t"); val d = HashMap<Int, Pair<String, String>>()
        for (i in 0 until t.length()) { val r = t.getJSONArray(i); if (r.length() == 3) r.getString(0).toIntOrNull()?.let { d[it] = r.getString(1) to r.getString(2) } }
        d to o.getString("v")
    }.getOrNull()
    /** Writes the same JSON shape as iOS ({v, t:[[aya, translation, footnotes]]}). */
    fun writeCache(key: String, s: Int, v: String, rows: List<List<String>>) {
        FileStore.write(path(key, s), JSONObject().put("v", v).put("t", JSONArray(rows.map { JSONArray(it) })).toString())
    }

    fun ensure(s: Int) {
        resetIfLangChanged()
        if (states[s] != null) return
        val info = info ?: run { states[s] = State.Failed; return }
        readCache(info.key, s)?.let { (d, v) ->
            states[s] = State.Ok(d, v)
            if (Backend.online()) scope.launch { val lv = latestVersion(); if (lv != null && lv != v) fetch(info, s) }
            return
        }
        if (!Backend.online()) { states[s] = State.Failed; return }   // v5.1.1 offline: say so at once (Arabic text shown) instead of a long spinner
        states[s] = State.Loading
        scope.launch { fetch(info, s) }
    }
    fun retry(s: Int) { states.remove(s); ensure(s) }

    private fun get(url: String, timeout: Int): String? = runCatching {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = timeout; c.readTimeout = timeout
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
    }.getOrNull()

    private suspend fun latestVersion(): String? {
        if (latestChecked) return latest
        latestChecked = true
        val key = info?.key ?: return null
        val iso = if (Lang.current == AppLang.zh) "zh" else Lang.current.code
        latest = withContext(Dispatchers.IO) {
            get("https://quranenc.com/api/v1/translations/list/$iso", 15000)?.let { body ->
                runCatching { val a = JSONObject(body).getJSONArray("translations"); (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("key") == key }?.optString("version") }.getOrNull()
            }
        }
        return latest
    }

    private suspend fun fetch(info: Info, s: Int) {
        val code = lang
        val version = latestVersion() ?: info.version
        val rows = withContext(Dispatchers.IO) {
            get("https://quranenc.com/api/v1/translation/sura/${info.key}/$s", 30000)?.let { body ->
                runCatching {
                    val a = JSONObject(body).getJSONArray("result")
                    (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("sura").toIntOrNull() == s }
                        .map { listOf(it.optString("aya"), it.optString("translation"), if (it.isNull("footnotes")) "" else it.optString("footnotes")) }
                }.getOrNull()
            }
        }
        if (rows != null && rows.size == MushafMeta.surahs[s - 1].ayas) {
            writeCache(info.key, s, version, rows)
            if (code == lang) states[s] = State.Ok(rows.associate { it[0].toInt() to (it[1] to it[2]) }, version)
        } else if (code == lang && states[s] is State.Loading) states[s] = State.Failed
    }
}
