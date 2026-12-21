package com.alsalmi.tafaul

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private fun c(r: Double, g: Double, b: Double) = Color(r.toFloat(), g.toFloat(), b.toFloat())

/** Phrase categories (port of Shared/Model.swift Category). */
enum class Category(val symbol: String) {
    hikma("lightbulb.fill"), sabr("mountain.2.fill"), amal("sunrise.fill"), akhlaq("heart.fill"), adhkar("moon.stars.fill");
    val title: String get() = when (this) { hikma -> L("حكمة"); sabr -> L("صبر"); amal -> L("أمل"); akhlaq -> L("أخلاق"); adhkar -> L("أذكار") }
    val colors: List<Color> get() = when (this) {
        amal -> listOf(c(0.98, 0.62, 0.29), c(0.91, 0.33, 0.45)); hikma -> listOf(c(0.10, 0.62, 0.66), c(0.13, 0.36, 0.70))
        sabr -> listOf(c(0.49, 0.33, 0.86), c(0.26, 0.20, 0.62)); akhlaq -> listOf(c(0.75, 0.45, 0.20), c(0.45, 0.22, 0.12))
        adhkar -> listOf(c(0.05, 0.42, 0.33), c(0.03, 0.23, 0.24))
    }
    val lightColors: List<Color> get() = when (this) {
        amal -> listOf(c(1.00, 0.90, 0.78), c(0.99, 0.80, 0.82)); hikma -> listOf(c(0.80, 0.94, 0.93), c(0.78, 0.86, 0.98))
        sabr -> listOf(c(0.89, 0.85, 1.00), c(0.82, 0.80, 0.97)); akhlaq -> listOf(c(1.00, 0.92, 0.82), c(0.96, 0.84, 0.72))
        adhkar -> listOf(c(0.84, 0.95, 0.89), c(0.76, 0.89, 0.86))
    }
    companion object { val poetry = listOf(hikma, sabr, amal, akhlaq); fun of(s: String?) = entries.firstOrNull { it.name == s } }
}

/** Background palettes (port of Shared/Theme.swift Palette). Pref "palette" (synced). */
enum class Palette {
    byCategory, steel, blossom, emerald, midnight, desert, rose, ocean, violet, graphite, yemen, saudi;

    val title: String get() = when (this) {
        byCategory -> L("حسب العبارة"); steel -> L("رجالي · كحلي فولاذي"); blossom -> L("نسائي · وردي لافندر"); emerald -> L("زمرّدي")
        midnight -> L("ليل"); desert -> L("رملي ذهبي"); rose -> L("وردي"); ocean -> L("بحري"); violet -> L("بنفسجي")
        graphite -> L("رمادي فاخر"); yemen -> L("ألوان علم اليمن"); saudi -> L("الأخضر السعودي")
    }

    /** Three stops: top, middle, bottom. */
    fun colors(dark: Boolean, category: Category = Category.adhkar): List<Color> = when (this) {
        byCategory -> if (dark) category.colors + category.colors[1].copy(alpha = 0.9f) else category.lightColors + category.lightColors[1]
        steel -> if (dark) listOf(c(0.17, 0.24, 0.34), c(0.09, 0.13, 0.20), c(0.03, 0.05, 0.08)) else listOf(c(0.84, 0.88, 0.93), c(0.72, 0.78, 0.86), c(0.91, 0.93, 0.96))
        blossom -> if (dark) listOf(c(0.62, 0.36, 0.58), c(0.38, 0.22, 0.42), c(0.17, 0.09, 0.20)) else listOf(c(1.00, 0.88, 0.93), c(0.93, 0.85, 0.99), c(1.00, 0.95, 0.97))
        emerald -> if (dark) listOf(c(0.04, 0.36, 0.30), c(0.02, 0.20, 0.20), c(0.01, 0.10, 0.12)) else listOf(c(0.86, 0.96, 0.91), c(0.74, 0.90, 0.84), c(0.93, 0.97, 0.94))
        midnight -> if (dark) listOf(c(0.10, 0.14, 0.30), c(0.05, 0.07, 0.17), c(0.01, 0.02, 0.06)) else listOf(c(0.88, 0.91, 0.99), c(0.80, 0.85, 0.97), c(0.94, 0.95, 0.99))
        desert -> if (dark) listOf(c(0.55, 0.38, 0.16), c(0.30, 0.18, 0.08), c(0.12, 0.07, 0.04)) else listOf(c(1.00, 0.95, 0.84), c(0.98, 0.87, 0.68), c(1.00, 0.97, 0.91))
        rose -> if (dark) listOf(c(0.62, 0.20, 0.36), c(0.34, 0.09, 0.22), c(0.14, 0.03, 0.10)) else listOf(c(1.00, 0.89, 0.92), c(0.98, 0.79, 0.86), c(1.00, 0.95, 0.96))
        ocean -> if (dark) listOf(c(0.04, 0.42, 0.62), c(0.03, 0.22, 0.40), c(0.01, 0.08, 0.18)) else listOf(c(0.83, 0.94, 1.00), c(0.72, 0.87, 0.97), c(0.92, 0.97, 1.00))
        violet -> if (dark) listOf(c(0.40, 0.24, 0.72), c(0.21, 0.12, 0.44), c(0.08, 0.04, 0.20)) else listOf(c(0.92, 0.88, 1.00), c(0.84, 0.79, 0.98), c(0.96, 0.94, 1.00))
        graphite -> if (dark) listOf(c(0.24, 0.25, 0.28), c(0.12, 0.12, 0.14), c(0.03, 0.03, 0.04)) else listOf(c(0.95, 0.95, 0.96), c(0.86, 0.87, 0.89), c(0.97, 0.97, 0.98))
        yemen -> if (dark) listOf(c(0.62, 0.07, 0.12), c(0.22, 0.04, 0.06), c(0.02, 0.02, 0.02)) else listOf(c(1.00, 0.84, 0.85), c(0.99, 0.97, 0.97), c(0.86, 0.86, 0.87))
        saudi -> if (dark) listOf(c(0.00, 0.42, 0.21), c(0.00, 0.24, 0.12), c(0.00, 0.08, 0.05)) else listOf(c(0.84, 0.94, 0.88), c(0.98, 0.99, 0.98), c(0.80, 0.90, 0.84))
    }

    fun ownAccent(dark: Boolean): Color = when (this) {
        byCategory, desert -> if (dark) c(0.98, 0.80, 0.40) else c(0.72, 0.48, 0.08)
        steel -> if (dark) c(0.62, 0.76, 0.92) else c(0.16, 0.29, 0.47)
        blossom -> if (dark) c(1.00, 0.72, 0.86) else c(0.71, 0.29, 0.56)
        emerald -> if (dark) c(0.45, 0.92, 0.70) else c(0.03, 0.50, 0.36)
        midnight -> if (dark) c(0.62, 0.74, 1.00) else c(0.18, 0.30, 0.75)
        rose -> if (dark) c(1.00, 0.66, 0.78) else c(0.76, 0.18, 0.40)
        ocean -> if (dark) c(0.45, 0.86, 1.00) else c(0.02, 0.42, 0.66)
        violet -> if (dark) c(0.80, 0.68, 1.00) else c(0.42, 0.24, 0.80)
        graphite -> if (dark) c(0.98, 0.80, 0.40) else c(0.20, 0.22, 0.26)
        yemen -> if (dark) c(1.00, 0.48, 0.48) else c(0.75, 0.07, 0.15)
        saudi -> if (dark) c(0.42, 0.88, 0.60) else c(0.00, 0.42, 0.21)
    }

    companion object {
        fun of(s: String?) = entries.firstOrNull { it.name == s }
        /** User-pickable palettes (yemen/saudi are occasion-only). */
        val grid get() = entries.filter { it != yemen && it != saudi }
        fun fg(dark: Boolean): Color = if (dark) Color.White else c(0.07, 0.09, 0.12)
    }
}

enum class Appearance { auto, light, dark;
    val title get() = when (this) { auto -> L("تلقائي"); light -> L("فاتح"); dark -> L("داكن") }
}

/** Safe colours server tiles/cards/accents may name (port of SafeColor). */
enum class SafeColor(val r: Double, val g: Double, val b: Double) {
    gold(0.85, 0.62, 0.15), teal(0.05, 0.58, 0.60), emerald(0.05, 0.50, 0.36), green(0.20, 0.65, 0.30), mint(0.22, 0.75, 0.62),
    ocean(0.02, 0.42, 0.66), sky(0.25, 0.62, 0.92), blue(0.15, 0.40, 0.85), indigo(0.30, 0.28, 0.78), violet(0.48, 0.30, 0.85),
    purple(0.58, 0.25, 0.72), pink(0.92, 0.38, 0.62), rose(0.80, 0.22, 0.42), coral(0.96, 0.45, 0.38), orange(0.96, 0.55, 0.15),
    brown(0.55, 0.36, 0.20), sand(0.80, 0.68, 0.45), gray(0.50, 0.53, 0.58);
    val base get() = c(r, g, b)
    fun color(dark: Boolean): Color = if (dark) Color(base.red + (1 - base.red) * 0.3f, base.green + (1 - base.green) * 0.3f, base.blue + (1 - base.blue) * 0.3f) else base
    /** The icon colour family (IcoColors) closest to this safe colour. */
    val icoFamily: String get() = when (this) {
        gold, sand -> "gold"; teal, mint -> "teal"; emerald -> "green"; green -> "leaf"; ocean, sky -> "sky"; blue -> "blue"; indigo -> "indigo"
        violet -> "violet"; purple -> "purple"; pink, rose -> "pink"; coral -> "red"; orange -> "orange"; brown -> "brown"; gray -> "slate"
    }
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } }
}

/** A dashboard / occasion theme option (built-in occasion or content pack). */
data class ThemeOption(
    val id: String, val name: String, val palette: Palette?, val accent: SafeColor?, val builtin: Boolean,
    val decor: DecorSet? = null,
)
/** Resolved dashboard themes: forced (applies to all), optional (pickable), soft (legacy ramadan_theme). Set by Remote. */
data class ThemeState(val forced: ThemeOption? = null, val options: List<ThemeOption> = emptyList(), val soft: ThemeOption? = null)

/**
 * The theme on screen (port of ThemeStore, App/Glass.swift). Prefs: "palette" (user's own), "palette.manual",
 * "theme.choice", "appearance" (auto/light/dark, default dark), "decor.off", "glass.mode" (on/off/""), "glass.default".
 */
object ThemeStore {
    /** Dashboard themes, set by Remote (W6) via [apply]. */
    val state = mutableStateOf(ThemeState())
    fun apply(s: ThemeState) { if (s != state.value) state.value = s; Prefs.version.intValue++ }

    val userPalette: Palette get() = Palette.of(Prefs.str("palette")) ?: Palette.steel   // navy identity default
    val choice: String? get() = Prefs.str("theme.choice")
    val forced: ThemeOption? get() = state.value.forced
    val active: ThemeOption? get() {
        state.value.forced?.let { return it }
        choice?.let { ch -> state.value.options.firstOrNull { it.id == ch }?.let { return it } }
        val s = state.value.soft
        if (s != null && !Prefs.bool("palette.manual") && choice == null) return s
        return null
    }
    val palette: Palette get() = active?.palette ?: userPalette
    val accentOverride: SafeColor? get() = active?.accent
    var appearance: Appearance
        get() = Appearance.entries.firstOrNull { it.name == Prefs.str("appearance") } ?: Appearance.light
        set(v) = Prefs.setStr("appearance", v.name)
    var decorOn: Boolean
        get() = !Prefs.bool("decor.off")
        set(v) = Prefs.setBool("decor.off", !v)
    val decor: DecorSet? get() = if (!decorOn) null else active?.decor?.takeIf { !it.isEmpty }
    val autoPalette: Palette get() = when (Prefs.str("pf.gender")) { "female" -> Palette.blossom; "male" -> Palette.steel; else -> Palette.steel }
    val isAuto: Boolean get() = choice == null && !Prefs.bool("palette.manual") && (userPalette == autoPalette || userPalette == Palette.byCategory)

    fun pick(p: Palette) { Prefs.setBool("palette.manual", true); Prefs.setStr("theme.choice", null); Prefs.setStr("palette", p.name); AppHooks.widgets(App.ctx) }
    fun pickTheme(id: String) { Prefs.setBool("palette.manual", true); Prefs.setStr("theme.choice", id) }
    fun pickAuto() { Prefs.setBool("palette.manual", false); Prefs.setStr("theme.choice", null); Prefs.setStr("palette", autoPalette.name); AppHooks.widgets(App.ctx) }
    fun setUserPalette(p: Palette) { Prefs.setStr("palette", p.name); AppHooks.widgets(App.ctx) }

    /** «تأثير الزجاج الشفاف»: "glass.mode" on/off, absent → "glass.default" (server flag glass_default, default false). */
    val glassOn: Boolean get() { val m = Prefs.str("glass.mode") ?: ""; return m == "on" || (m != "off" && Prefs.bool("glass.default")) }
}

/** Resolved theme tokens for the current composition. Read with tt(). */
@Immutable
data class TTheme(
    val dark: Boolean,
    val palette: Palette,
    val category: Category,
    /** background gradient stops (top, middle, bottom) */
    val bg: List<Color>,
    val accent: Color,
    /** primary text */
    val fg: Color,
    /** secondary text */
    val sub: Color,
    /** solid card fill (glass off) */
    val card: Color,
    val cardStroke: Color,
    val glass: Boolean,
    val decor: DecorSet?,
) {
    /** A soft fill for chips / inner rows. */
    val soft: Color get() = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val divider: Color get() = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    /** Text/icon colour on top of the accent colour. */
    val onAccent: Color get() = if (dark) Color(0xFF0B1220) else Color.White
    companion object {
        fun resolve(dark: Boolean, category: Category = Category.adhkar): TTheme {
            val p = ThemeStore.palette
            val cols = p.colors(dark, category)
            val accent = ThemeStore.accentOverride?.color(dark) ?: p.ownAccent(dark)
            val fg = Palette.fg(dark)
            val card = if (dark) cols[1] else cols[2]
            return TTheme(dark, p, category, cols, accent, fg, fg.copy(alpha = 0.62f), card,
                if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f), ThemeStore.glassOn, ThemeStore.decor)
        }
    }
}

val LocalTT = staticCompositionLocalOf { TTheme.resolve(true) }
/** The current theme tokens. */
@Composable fun tt(): TTheme = LocalTT.current
