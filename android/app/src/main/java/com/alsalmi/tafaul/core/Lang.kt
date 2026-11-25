package com.alsalmi.tafaul

import androidx.compose.ui.unit.LayoutDirection
import org.json.JSONObject
import java.util.Locale

/** In-app language (port of Shared/Lang.swift). Arabic is the source: every table is keyed by the Arabic UI string. */
enum class AppLang(val code: String, val native: String) {
    ar("ar", "العربية"), en("en", "English"), zh("zh-Hans", "简体中文"), hi("hi", "हिन्दी"), es("es", "Español"),
    fr("fr", "Français"), bn("bn", "বাংলা"), pt("pt", "Português"), ru("ru", "Русский"), id("id", "Bahasa Indonesia"), ur("ur", "اردو"),
    ckb("ckb", "کوردی (سۆرانی)"), kmr("kmr", "کوردی (بادینی)");
    val rtl get() = this == ar || this == ur || this == ckb || this == kmr
    val locale: Locale get() = Locale.forLanguageTag(if (this == zh) "zh-Hans" else code)
    companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } ?: ar }
}

object Lang {
    private val tables = HashMap<String, Map<String, String>>()
    /** v3.7: UI text overrides from content packs: Arabic key → lang code → text (set by Remote/packs). */
    @Volatile var overrides: Map<String, Map<String, String>> = emptyMap()

    fun init() {}
    /** Pref key "lang" (synced). */
    val current: AppLang get() = AppLang.of(Prefs.str("lang"))
    val isArabic get() = current == AppLang.ar
    val rtl get() = current.rtl
    val direction get() = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val locale: Locale get() = current.locale
    /** The app's name in running text. */
    val appName get() = if (rtl) "تفاؤل 2" else "Tafaul 2"
    val pct get() = if (current == AppLang.ar) "٪" else "%"
    fun set(l: AppLang) { Prefs.setStr("lang", l.code) }

    fun table(code: String, kind: String = "ui"): Map<String, String> = synchronized(tables) {
        tables.getOrPut("$code.$kind") {
            runCatching {
                val o = JSONObject(App.ctx.assets.open("i18n/$code.$kind.json").bufferedReader().readText())
                val m = HashMap<String, String>(o.length() * 2)
                o.keys().forEach { k -> m[k] = o.getString(k) }
                m as Map<String, String>
            }.getOrDefault(emptyMap())
        }
    }

    /** Arabic-Indic digits → ASCII. */
    fun latinDigits(s: String): String = buildString {
        for (ch in s) when (ch) {
            in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
            in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
            '\u066A' -> append('%')
            else -> append(ch)
        }
    }
    /** Number in the UI language's digits (Arabic-Indic for ar, like iOS NumberFormatter with the app locale). */
    fun num(n: Number, grouping: Boolean = false): String {
        val nf = java.text.NumberFormat.getInstance(numberLocale()); nf.isGroupingUsed = grouping
        nf.maximumFractionDigits = 1
        return nf.format(n)
    }
    /** Arabic-Indic digits for Arabic UI, Western elsewhere (Urdu uses Western like iOS default "ur"). */
    fun numberLocale(): Locale = if (current == AppLang.ar) Locale.forLanguageTag("ar-SA-u-nu-arab") else Locale.forLanguageTag(current.code)
    /** Convert ASCII digits in a string to the UI digits. */
    fun digits(s: String): String = if (current != AppLang.ar) s else buildString { for (c in s) append(if (c in '0'..'9') '\u0660' + (c - '0') else c) }
}

/** Translate an Arabic UI string into the app language (port of iOS L()). */
fun L(key: String): String {
    val c = Lang.current
    if (Lang.overrides.isNotEmpty()) Lang.overrides[key]?.get(c.code)?.takeIf { it.isNotEmpty() }?.let { return it }
    if (c == AppLang.ar) return key
    return Lang.table(c.code)[key] ?: (if (c == AppLang.kmr) Lang.table("ckb")[key] else null) ?: (if (c != AppLang.ur && c != AppLang.ckb && c != AppLang.kmr) Lang.table("en")[key] else null) ?: Lang.latinDigits(key)
}

/** With {0} {1} placeholders; singular "|one" form when the only argument is 1 (non-Arabic). */
fun L(key: String, vararg args: Any?): String {
    var s = L(key)
    if (Lang.current != AppLang.ar && args.size == 1 && Lang.latinDigits("${args[0]}") == "1") {
        Lang.table(Lang.current.code)["$key|one"]?.let { s = it }
    }
    args.forEachIndexed { i, a -> s = s.replace("{$i}", "$a") }
    return s
}

/** Arabic word shared by two meanings: Arabic shows ar, other languages look up id. */
fun LX(ar: String, id: String): String = if (Lang.isArabic) ar else L(id)

/** Content translation (Content.strings, keyed by item id such as "as-01" or a phrase id). Null in Arabic or when missing. */
fun LC(id: String): String? = if (Lang.isArabic) null else Lang.table(Lang.current.code, "content")[id]
