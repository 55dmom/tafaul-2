package com.alsalmi.tafaul

import org.json.JSONObject

enum class Kind { phrase, dhikr, dua, hadith, verse }

/** Verified adhkar/duas/hadith + classical poetry verses (exact copy of iOS Phrases.swift + Poetry.swift, assets/phrases.json). */
data class Phrase(val id: Int, val text: String, val category: Category, val kind: Kind, val source: String?) {
    /** Letters only (tashkeel not counted). */
    val plainLength: Int get() = text.count { !(it.code in 0x064B..0x0652 || it.code == 0x0670 || it.code == 0x0640) }
    val prefix: String? get() = if (kind == Kind.hadith) "قال رسول الله ﷺ:" else null
    val disputed get() = false
    val typeTitle: String get() = when (kind) { Kind.phrase -> L("عبارة تحفيزية"); Kind.dhikr -> L("ذكر"); Kind.dua -> L("دعاء"); Kind.hadith -> L("حديث نبوي"); Kind.verse -> L("بيت شعر") }
    /** «ذكر · مسلم ٢٦٩٢» or the poet (+ «(يُنسب إليه)»). */
    val sourceLine: String get() {
        if (kind == Kind.verse) return (source ?: "") + (if (id in Phrases.attributedOnly) L(" (يُنسب إليه)") else "")
        val s = source ?: return typeTitle
        if (kind == Kind.phrase) return typeTitle
        return "$typeTitle · $s"
    }
    /** Translation key for Tr/TranslationBlock. */
    val trKey get() = "p$id"
}

class VerseMeta(val era: String, val source: String, val url: String)

object Phrases {
    private val data by lazy { JSONObject(App.ctx.assets.open("phrases.json").bufferedReader().readText()) }
    val all: List<Phrase> by lazy {
        val a = data.getJSONArray("phrases")
        List(a.length()) { i -> a.getJSONObject(i).let { o -> Phrase(o.getInt("id"), o.getString("text"), Category.of(o.getString("category")) ?: Category.adhkar, Kind.valueOf(o.getString("kind")), if (o.isNull("source")) null else o.getString("source")) } }
    }
    val verseMeta: Map<Int, VerseMeta> by lazy { val m = data.getJSONObject("verseMeta"); m.keys().asSequence().associate { k -> k.toInt() to m.getJSONObject(k).let { VerseMeta(it.getString("era"), it.getString("source"), it.getString("url")) } } }
    val attributedOnly: Set<Int> by lazy { val a = data.getJSONArray("attributedOnly"); (0 until a.length()).map { a.getInt(it) }.toSet() }
    fun byId(id: Int) = all.firstOrNull { it.id == id }
    fun pool(cats: Set<Category>, maxLength: Int = Int.MAX_VALUE): List<Phrase> {
        val p = all.filter { it.category in cats && it.plainLength <= maxLength }
        return p.ifEmpty { all.filter { it.plainLength <= maxLength } }
    }
    /** Rewards: verified adhkar of kind dhikr / dua only (never hadith, never Qur'an), short. */
    val rewards: List<Phrase> by lazy { all.filter { it.category == Category.adhkar && (it.kind == Kind.dhikr || it.kind == Kind.dua) && it.plainLength <= 120 } }
}

/** Deterministic RNG (port of SplitMix64) so a widget timeline is stable. */
class SplitMix64(var state: Long) {
    fun next(): Long { state += -0x61c8864680b583ebL; var z = state; z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L; z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L; return z xor (z ushr 31) }
    fun nextInt(n: Int): Int = ((next() ushr 1) % n).toInt()
}

/** Content from server packs merged into native categories (filled by W6 Remote/packs; read by W3 adhkar/duas/poetry). */
data class ExtraItem(val id: String, val kind: String, val ar: String, val translations: Map<String, String>, val source: String?, val poet: String?, val count: Int?, val note: String?) {
    val translation: String? get() = if (Lang.isArabic || !Prefs.bool("showTr", true)) null else translations[Lang.current.code]
}
object Extras {
    /** adhkar session id (sabah|masa|salah|nawm) → extra items. */
    @Volatile var adhkar: Map<String, List<ExtraItem>> = emptyMap()
    /** dua category title (Arabic) → extra items. */
    @Volatile var duas: Map<String, List<ExtraItem>> = emptyMap()
    @Volatile var poetry: List<ExtraItem> = emptyList()
    val version = androidx.compose.runtime.mutableIntStateOf(0)
    fun changed() { version.intValue++ }
}
