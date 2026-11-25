package com.alsalmi.tafaul

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Bundled OFL Arabic fonts (port of Shared/Fonts.swift AppFont). Pref "font" (synced), "font.manual". */
enum class AppFont(val scale: Float) {
    system(1f), amiri(1.12f), tajawal(1.08f), ruqaa(1.12f), kufi(1f), lalezar(0.98f), cairo(1f), naskh(1.04f), messiri(1.06f), changa(1f), markazi(1.16f), rakkas(1f), almarai(1f);

    val title: String get() = when (this) {
        system -> L("الافتراضي"); amiri -> L("أميري"); tajawal -> L("تجوال"); ruqaa -> L("رقعة"); kufi -> L("كوفي"); lalezar -> L("لالزار")
        cairo -> L("القاهرة"); naskh -> L("نسخ"); messiri -> L("المسيري"); changa -> L("تشانجا"); markazi -> L("مركزي"); rakkas -> L("ركّاس"); almarai -> L("المراعي")
    }
    /** Font resource ids (regular, bold). null = system. */
    val res: Pair<Int, Int>? get() = when (this) {
        system -> null
        amiri -> R.font.amiri to R.font.amiri
        tajawal -> R.font.tajawal_medium to R.font.tajawal_bold
        ruqaa -> R.font.aref_ruqaa to R.font.aref_ruqaa
        kufi -> R.font.reem_kufi to R.font.reem_kufi
        lalezar -> R.font.lalezar to R.font.lalezar
        cairo -> R.font.taf_cairo to R.font.taf_cairo
        naskh -> R.font.taf_naskh to R.font.taf_naskh
        messiri -> R.font.taf_messiri to R.font.taf_messiri
        changa -> R.font.taf_changa to R.font.taf_changa
        markazi -> R.font.taf_markazi to R.font.taf_markazi
        rakkas -> R.font.taf_rakkas to R.font.taf_rakkas
        almarai -> R.font.taf_almarai to R.font.taf_almarai
    }
    /** Compose family (regular + bold). */
    val family: FontFamily get() = res?.let { (r, b) -> if (r == b) FontFamily(Font(r)) else FontFamily(Font(r, FontWeight.Normal), Font(r, FontWeight.Medium), Font(b, FontWeight.SemiBold), Font(b, FontWeight.Bold)) }
        ?: Fonts.customFamily ?: FontFamily.Default
    /** Size corrected for the font's optical size. */
    fun size(s: Float): TextUnit = (s * scale).sp
    /** android.graphics.Typeface for Canvas drawing (widgets, share images). */
    fun typeface(bold: Boolean = true): android.graphics.Typeface = res?.let { (r, b) -> runCatching { androidx.core.content.res.ResourcesCompat.getFont(App.ctx, if (bold) b else r) }.getOrNull() }
        ?: Fonts.customTypeface ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)

    companion object {
        fun of(s: String?) = entries.firstOrNull { it.name == s }
        /** The user's phrase font (pref "font"). */
        val current: AppFont get() = of(Prefs.str("font")) ?: system
    }
}

object Fonts {
    /** UI chrome font (system font, like SF on iOS). */
    val ui: FontFamily = FontFamily.Default
    /** Qur'an text: Amiri Quran (OFL). */
    val quran: FontFamily by lazy { FontFamily(Font(R.font.amiri_quran)) }
    /** Classical Arabic text (adhkar, duas, poetry) when no user font applies. */
    val amiri: FontFamily by lazy { FontFamily(Font(R.font.amiri)) }
    /** A font from a content pack picked in «الخط» (stands in for «الافتراضي»); set by Remote/packs (W6). */
    var customFamily: FontFamily? = null
    var customTypeface: android.graphics.Typeface? = null
    val quranTypeface: android.graphics.Typeface? by lazy { runCatching { androidx.core.content.res.ResourcesCompat.getFont(App.ctx, R.font.amiri_quran) }.getOrNull() }
}
