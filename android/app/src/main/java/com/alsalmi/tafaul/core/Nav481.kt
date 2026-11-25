package com.alsalmi.tafaul

import org.json.JSONObject

/**
 * v4.8.1: bottom bar / hide «صفحات» / «تواصل معنا» title from /v1/config "nav" (all optional).
 * Absent or invalid → exactly the 4.8 bar. The config itself is cached on disk by Remote, so the last good bar is
 * known at launch (no jump).
 */
object NavCfg {
    val default = listOf("quit", "adhkar", "home", "duas", "settings")   // v5.1: «الإقلاع» in the slot «صفحات» had
    val allowed = listOf("home", "quit", "adhkar", "duas", "settings", "mushaf", "prayer", "khatma", "tasbeeh", "qibla", "contact", "habits", "favorites", "notes")
    /** Tabs with their own root screen (everything else is the Home tile's screen shown as a tab root). */
    val coreTabs = setOf("home", "quit", "adhkar", "duas", "settings")

    data class Parsed(val tabs: List<String>, val hidePages: Boolean, val contactTitle: String?, val contactTitles: Map<String, String>)

    private var memo: Pair<JSONObject?, Parsed>? = null

    fun parse(n: JSONObject?): Parsed {
        if (n == null) return Parsed(default, false, null, emptyMap())
        val hide = n.opt("hide_pages") == true
        var tabs: List<String>? = null
        n.optJSONArray("tabs")?.let { a ->
            val out = ArrayList<String>()
            for (i in 0 until minOf(a.length(), 50)) { val id = (a.opt(i) as? String ?: continue).let { if (it == "pages") "quit" else it }; if (id in allowed && id !in out) out.add(id) }   // v5.1: a dashboard «صفحات» slot → «الإقلاع»
            if (out.isNotEmpty()) tabs = out.take(6)
        }
        var list = tabs ?: default
        if (list.isEmpty()) list = listOf("home")
        val titles = HashMap<String, String>()
        n.optJSONObject("contact_titles")?.let { o -> o.keys().forEach { k -> (o.opt(k) as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { titles[k] = it.take(40) } } }
        val ct = (n.opt("contact_title") as? String)?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
        return Parsed(list, hide, ct, titles)
    }

    val current: Parsed get() {
        val raw = runCatching { Remote.ensureLoaded(); Remote.config.value.nav }.getOrNull()
        memo?.let { if (it.first === raw) return it.second }
        val p = parse(raw); memo = raw to p
        return p
    }
    val tabs: List<String> get() = current.tabs
    val hidePages: Boolean get() = current.hidePages
    /** The tab the app opens on and returns to: «الرئيسية» when it is in the bar, else the first tab. */
    val homeTab: String get() = tabs.let { if ("home" in it) "home" else it.first() }

    /** «تواصل معنا» title: the dashboard's text for the app language, else the built-in translated title. */
    fun contactTitle(): String {
        val c = current
        val code = Lang.current.code
        val keys = listOf(code, code.substringBefore('-'), if (code == "id") "in" else code)
        for (k in keys) c.contactTitles[k]?.let { return it }
        return c.contactTitle ?: L("تواصل معنا")
    }

    fun label(id: String): String = when (id) {
        "quit" -> L("الإقلاع"); "adhkar" -> L("أذكاري"); "home" -> L("الرئيسية"); "duas" -> L("دعائي"); "settings" -> L("الإعدادات")
        "mushaf" -> L("المصحف"); "prayer" -> L("الصلاة"); "khatma" -> L("ختمتي"); "tasbeeh" -> L("المسبحة"); "qibla" -> L("القبلة")
        "contact" -> contactTitle(); "habits" -> L("عاداتي"); "favorites" -> L("المفضلة"); "notes" -> L("ملاحظاتي")
        else -> id
    }
    fun icon(id: String): String = when (id) {
        "quit" -> "leaf"; "adhkar" -> "book.closed.fill"; "home" -> "house"; "duas" -> "hands-praying"; "settings" -> "gear-six"   // v4.9.6: = iOS rectangle.stack.fill / book.closed.fill / gearshape.fill
        else -> HomeLayout.builtin(id)?.icon ?: "circle"
    }
}
