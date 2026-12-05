package com.alsalmi.tafaul

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * The phrase store (port of iOS Store: enabled categories, current phrase, favourites). Prefs keys = iOS:
 * "enabled" (category raw values), "favorites" (phrase ids).
 */
object PhraseStore {
    val current = mutableStateOf<Phrase?>(null)
    private val recent = ArrayDeque<Int>()

    val enabled: Set<Category> get() {
        val s = Prefs.strList("enabled").mapNotNull { Category.of(it) }.toSet()
        return s.ifEmpty { Category.entries.toSet() }
    }
    fun phrase(): Phrase {
        current.value?.let { return it }
        val p = Phrases.pool(enabled).randomOrNull() ?: Phrases.all.first()
        current.value = p; RootState.category.value = p.category
        return p
    }
    fun set(p: Phrase) { current.value = p; RootState.category.value = p.category }
    fun next() {
        val cur = phrase()
        val pool = Phrases.pool(enabled)
        val fresh = pool.filter { it.id != cur.id && it.id !in recent }
        val pick = (fresh.ifEmpty { pool.filter { it.id != cur.id } }).randomOrNull() ?: cur
        recent.addLast(pick.id)
        if (recent.size > minOf(40, pool.size / 2)) recent.removeFirst()
        set(pick)
    }
    fun toggle(c: Category) {
        val e = enabled.toMutableSet()
        if (c in e) { if (e.size <= 1) return; e.remove(c) } else e.add(c)
        Prefs.setStrList("enabled", Category.entries.filter { it in e }.map { it.name })
        if (phrase().category !in e) next()
    }

    val favorites: List<Int> get() = Prefs.intList("favorites").filter { Phrases.byId(it) != null }
    fun isFavorite(id: Int) = id in Prefs.intList("favorites")
    fun toggleFavorite(id: Int) {
        val f = Prefs.intList("favorites").toMutableList()
        if (id in f) f.remove(id) else f.add(id)
        Prefs.setIntList("favorites", f)
    }

    /** Text share: the phrase, its source line, and the translation when one is shown. */
    fun shareTextOf(p: Phrase): String = buildString {
        p.prefix?.let { append(it).append('\n') }
        append(p.text)
        append("\n— ").append(p.sourceLine)
        Tr.text("p${p.id}")?.let { append("\n\n").append(it) }
    }
    fun shareImage(p: Phrase) = ShareHub.image(ShareImage.phrase(p), null)
    fun shareText(p: Phrase) = ShareHub.text(shareTextOf(p))
    fun copy(text: String) {
        runCatching { (App.ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("tafaul", text)) }
        Sheets.toast(L("تم النسخ"))
    }
}

/** App info with server overrides (port of About322 AppInfo). */
object AppInfo {
    const val OWNER_NAME = "السالمي"
    const val OWNER_NAME_LATIN = "Al-Salmi"
    const val COPYRIGHT_YEAR = 2026
    const val fallbackEmail = "Allethyeme@gmail.com"
    const val fallbackTelegram = "https://t.me/a16da"
    const val fallbackShareURL = "https://tafaul-android.sites.tab.bot/"

    private fun value(k: String): String? = AppLinks.override(k) ?: runCatching { Remote.appInfo(k) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }   // v5.4: links typed in «روابط التطبيق» win
    private fun https(s: String?, hosts: List<String>? = null): String? {
        val u = runCatching { android.net.Uri.parse(s ?: return null) }.getOrNull() ?: return null
        if (u.scheme?.lowercase() != "https") return null
        val h = u.host?.lowercase() ?: return null
        if (hosts != null && hosts.none { h == it || h.endsWith(".$it") }) return null
        return s
    }
    val ownerName: String get() = (value("owner_name_" + Lang.current.code) ?: value("owner_name") ?: if (Lang.isArabic || Lang.current == AppLang.ur) OWNER_NAME else OWNER_NAME_LATIN).take(60)
    val copyright: String get() = L("© {1} {0} — جميع الحقوق محفوظة", ownerName, COPYRIGHT_YEAR.toString())
    val email: String get() = value("contact_email")?.takeIf { it.contains("@") && !it.contains(" ") && it.length <= 100 } ?: fallbackEmail
    /** v4.6: the developer's personal official Instagram, always shown in «تواصل مع المطور». */
    const val developerInstagram = "https://www.instagram.com/55d_mom/"
    const val developerInstagramHandle = "@55d_mom"
    val telegram: String get() = https(value("contact_telegram"), listOf("t.me", "telegram.me")) ?: fallbackTelegram
    val telegramHandle: String get() { val p = android.net.Uri.parse(telegram).path?.trim('/') ?: ""; return if (p.isEmpty()) telegram else "@$p" }
    val channelURL: String? get() = https(value("telegram_channel_url"), listOf("t.me", "telegram.me")) ?: LocalOnly51.TELEGRAM   // v5.1.1: always on (also offline / before the first config)
    val instagramURL: String? get() = https(value("instagram_url"), listOf("instagram.com", "instagr.am"))
    val instagramHandle: String get() { val p = instagramURL?.let { android.net.Uri.parse(it).path?.trim('/') } ?: ""; return if (p.isEmpty()) "Instagram" else "@$p" }
    /** v4.5: hidden unless the server sets youtube_url / flag youtube_<handle>; youtube.com / youtu.be over https only. */
    val youtubeURL: String? get() = https(value("youtube_url"), listOf("youtube.com", "youtu.be"))
    val youtubeHandle: String get() { val p = youtubeURL?.let { android.net.Uri.parse(it).path?.trim('/') } ?: ""; return if (p.startsWith("@")) p.substringBefore('/') else "YouTube" }
    /** The Android share text: the server's (android first) or the iOS line without its «للآيفون» tail. */
    val shareText: String get() = value("share_text_android_" + Lang.current.code) ?: value("share_text_android")
        ?: run { val s = L("جرّب تطبيق تفاؤل 🌿 أذكار، مصحف، صلاة وعادات — للآيفون"); val i = s.lastIndexOf(" — "); if (i > 0) s.substring(0, i) else s }
    val shareURL: String get() = https(value("share_url_android")) ?: fallbackShareURL
    val version: String get() = runCatching { App.ctx.packageManager.getPackageInfo(App.ctx.packageName, 0).let { "${it.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it)})" } }.getOrDefault("4.2")
    fun shareApp() = ShareHub.text(shareText + "\n" + shareURL)
}
