package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser

/**
 * Phosphor duotone icons (MIT, @phosphor-icons/core 2.1.1), all 1512, from assets/icons.txt.
 * Each icon = paths in a 256×256 box; the "o" layer is drawn at 20 % (duotone), the "f" layer solid.
 * Use [PIcon] in Compose, [Ico.bitmap] for widgets/share images, [Sf] to map an iOS SF Symbol name.
 */
object Ico {
    class Layer(val path: Path, val alpha: Float)
    private var raw: Map<String, String>? = null
    private val cache = HashMap<String, List<Layer>>()

    private fun table(): Map<String, String> = raw ?: synchronized(this) {
        raw ?: run {
            val m = HashMap<String, String>(2048)
            App.ctx.assets.open("icons.txt").bufferedReader().forEachLine { l -> val i = l.indexOf('|'); if (i > 0) m[l.substring(0, i)] = l.substring(i + 1) }
            raw = m; m
        }
    }
    fun exists(name: String) = table().containsKey(name)

    /** v4.9.6 STAR RULE: Phosphor glyphs that draw 4-point sparkles (✦) or stars beside a crescent are never drawn; these stand in. */
    val starSafe = mapOf("sparkle" to "leaf", "star-four" to "circle", "moon-stars" to "moon", "shooting-star" to "moon", "magic-wand" to "paint-brush", "star-and-crescent" to "moon")
    fun safe(name: String) = starSafe[name] ?: name

    // v4.9.6: Phosphor FILL weight (MIT, @phosphor-icons/core 2.1.1 assets/fill) for the iOS-style solid tiles and the tab bar — assets/icons_fill.txt
    private var rawFill: Map<String, String>? = null
    private val fillCache = HashMap<String, List<Layer>>()
    private fun fillTable(): Map<String, String> = rawFill ?: synchronized(this) {
        rawFill ?: run {
            val m = HashMap<String, String>(512)
            runCatching { App.ctx.assets.open("icons_fill.txt").bufferedReader().forEachLine { l -> val i = l.indexOf('|'); if (i > 0) m[l.substring(0, i)] = l.substring(i + 1) } }
            rawFill = m; m
        }
    }
    fun hasFill(name: String) = fillTable().containsKey(safe(name))
    /** Solid (fill-weight) layers; a name without a fill glyph falls back to its duotone layers. */
    fun fillLayers(name: String): List<Layer> {
        val n = safe(name)
        val s = fillTable()[n] ?: return layers(n)
        return synchronized(fillCache) {
            fillCache.getOrPut(n) {
                s.split('|').mapNotNull { p -> if (p.length < 2) null else runCatching { Layer(PathParser.createPathFromPathData(p.substring(1)), 1f) }.getOrNull() }
            }
        }
    }

    fun layers(name0: String): List<Layer> = synchronized(cache) {
        val name = safe(name0)
        cache.getOrPut(name) {
            val s = table()[name] ?: table()["question"] ?: return@getOrPut emptyList()
            s.split('|').mapNotNull { p ->
                if (p.length < 2) null else runCatching { Layer(PathParser.createPathFromPathData(p.substring(1)), if (p[0] == 'o') 0.2f else 1f) }.getOrNull()
            }
        }
    }

    /** Draw an icon into a bitmap (widgets, share cards). bg = optional rounded pastel square behind it. */
    fun bitmap(name: String, color: Int, px: Int, bg: Int? = null, iconScale: Float = if (bg != null) 0.56f else 1f, mirror: Boolean = false): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        draw(ACanvas(b), name, color, 0f, 0f, px.toFloat(), bg, iconScale, mirror)
        return b
    }
    fun draw(c: ACanvas, name: String, color: Int, x: Float, y: Float, size: Float, bg: Int? = null, iconScale: Float = if (bg != null) 0.56f else 1f, mirror: Boolean = false) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (bg != null) { p.color = bg; c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.29f, size * 0.29f, p) }
        val s = size * iconScale; val off = (size - s) / 2
        val m = Matrix().apply { setScale(s / 256f, s / 256f); if (mirror) { postScale(-1f, 1f, s / 2, s / 2) }; postTranslate(x + off, y + off) }
        for (l in layers(name)) {
            val path = Path(l.path); path.transform(m)
            p.color = color; p.alpha = (Color(color).alpha * 255 * l.alpha).toInt()
            c.drawPath(path, p)
        }
    }

    /** Icons that point forward/backward and should mirror in RTL. */
    val directional = setOf("caret-right", "caret-left", "arrow-right", "arrow-left", "arrow-u-up-left", "caret-double-right", "caret-double-left", "arrow-circle-right", "arrow-circle-left", "sign-out", "sign-in", "paper-plane-tilt")
}

/** SF Symbol name (as used in the iOS source) → Phosphor icon name. Unknown names fall back to "circle". */
object Sf {
    val map: Map<String, String> = mapOf(
        "checklist" to "list-checks", "flag.checkered" to "flag-checkered", "rosette" to "seal-check",
        "arrow.clockwise" to "arrow-clockwise",
        "arrow.counterclockwise" to "arrow-counter-clockwise",
        "arrow.down.app.fill" to "download-simple",
        "arrow.down.circle.fill" to "arrow-circle-down",
        "arrow.down.to.line" to "arrow-line-down",
        "arrow.forward" to "arrow-right",
        "arrow.triangle.2.circlepath" to "arrows-clockwise",
        "arrow.up.left.and.arrow.down.right" to "arrows-out",
        "balloon.2.fill" to "balloon",
        "balloon.fill" to "balloon",
        "bed.double.fill" to "bed",
        "bell.badge.fill" to "bell-ringing",
        "bell.fill" to "bell",
        "birthday.cake.fill" to "cake",
        "book.circle" to "book-open",
        "book.circle.fill" to "book-open",
        "book.closed.circle.fill" to "book",
        "book.closed.fill" to "book",
        "book.fill" to "book-open",
        "book.pages" to "book-open-text",
        "bookmark.circle" to "bookmark-simple",
        "bookmark.fill" to "bookmark-simple",
        "bookmark.slash" to "bookmark-simple",
        "books.vertical.fill" to "books",
        "building.columns.fill" to "bank",
        "calendar.badge.checkmark" to "calendar-check",
        "calendar.badge.clock" to "calendar-dots",
        "calendar.badge.plus" to "calendar-plus",
        "calendar.circle.fill" to "calendar-blank",
        "camera.fill" to "camera",
        "camera.viewfinder" to "scan",
        "character.book.closed" to "translate",
        "character.book.closed.fill" to "translate",
        "character.bubble" to "chat-text",
        "chart.bar.doc.horizontal.fill" to "chart-bar-horizontal",
        "chart.bar.fill" to "chart-bar",
        "chart.line.uptrend.xyaxis" to "chart-line-up",
        "checkmark.circle" to "check-circle",
        "checkmark.circle.fill" to "check-circle",
        "checkmark.icloud" to "cloud-check",
        "checkmark.seal" to "seal-check",
        "checkmark.seal.fill" to "seal-check",
        "checkmark.shield.fill" to "shield-check",
        "chevron.backward" to "caret-left",
        "chevron.down" to "caret-down",
        "chevron.forward" to "caret-right",
        "circle.circle.fill" to "circle-half",
        "circle.grid.cross.fill" to "dots-nine",
        "circle.hexagongrid" to "hexagon",
        "circle.hexagongrid.fill" to "hexagon",
        "circle.lefthalf.filled" to "circle-half",
        "clock.badge.checkmark.fill" to "clock-clockwise",
        "clock.badge.exclamationmark" to "clock-countdown",
        "clock.fill" to "clock",
        "cloud.sun.fill" to "cloud-sun",
        "crown.fill" to "crown",
        "doc.on.doc" to "copy",
        "drop.fill" to "drop",
        "ellipsis.circle" to "dots-three-circle",
        "envelope.fill" to "envelope-simple",
        "exclamationmark.circle.fill" to "warning-circle",
        "exclamationmark.shield" to "shield-warning",
        "exclamationmark.shield.fill" to "shield-warning",
        "eye.slash" to "eye-slash",
        "eye.slash.fill" to "eye-slash",
        "figure.walk" to "person-simple-walk",
        "flame.fill" to "fire",
        "gauge.with.dots.needle.67percent" to "gauge",
        "gearshape.2.fill" to "gear-six",
        "gearshape.fill" to "gear",
        "gift.fill" to "gift",
        "globe.asia.australia.fill" to "globe-hemisphere-east",
        "graduationcap.fill" to "graduation-cap",
        "hand.raised.fill" to "hand-palm",
        "hands.and.sparkles.fill" to "hands-praying",
        "hands.sparkles.fill" to "hands-praying",
        "heart.circle" to "heart",
        "heart.fill" to "heart",
        "heart.text.square.fill" to "heart-half",
        "house.fill" to "house",
        "info.circle" to "info",
        "info.circle.fill" to "info",
        "leaf.circle.fill" to "leaf",
        "leaf.fill" to "leaf",
        "lightbulb.fill" to "lightbulb",
        "line.3.horizontal.decrease.circle.fill" to "funnel",
        "list.bullet" to "list-bullets",
        "location.fill" to "navigation-arrow",
        "location.north.circle.fill" to "compass",
        "location.north.fill" to "navigation-arrow",
        "location.north.line.fill" to "compass",
        "lock.fill" to "lock",
        "lock.iphone" to "device-mobile",
        "lungs.fill" to "wind",
        "medal.fill" to "medal",
        "megaphone.fill" to "megaphone",
        "message.fill" to "chat-circle",
        "moon.circle" to "moon",
        "moon.circle.fill" to "moon",
        "moon.fill" to "moon",
        "moon.haze.fill" to "moon-stars",
        "moon.stars" to "moon-stars",
        "moon.stars.circle.fill" to "moon-stars",
        "moon.stars.fill" to "moon-stars",
        "moon.zzz.fill" to "moon",
        "mountain.2.fill" to "mountains",
        "music.note" to "music-note",
        "note.text" to "note",
        "notes.dirty" to "note-pencil",
        "paintbrush.pointed.fill" to "paint-brush",
        "paintpalette.fill" to "palette",
        "paperplane.fill" to "paper-plane-tilt",
        "party.popper.fill" to "confetti",
        "person.2.fill" to "users",
        "person.circle.fill" to "user-circle",
        "person.crop.circle.badge.questionmark" to "user-circle",
        "person.crop.circle.fill" to "user-circle",
        "photo.fill" to "image",
        "play.circle.fill" to "play-circle",
        "play.fill" to "play",
        "plus.circle" to "plus-circle",
        "plus.circle.fill" to "plus-circle",
        "questionmark.circle.fill" to "question",
        "quote.bubble.fill" to "quotes",
        "rectangle.fill" to "rectangle",
        "safari.fill" to "compass",
        "scroll.fill" to "scroll",
        "seal.fill" to "seal",
        "shield.fill" to "shield",
        "shield.lefthalf.filled" to "shield-check",
        "slider.horizontal.3" to "sliders-horizontal",
        "speaker.slash.fill" to "speaker-slash",
        "speaker.wave.2.fill" to "speaker-high",
        "square.and.arrow.down" to "download-simple",
        "square.and.arrow.down.on.square.fill" to "download",
        "square.and.arrow.up" to "share-network",
        "square.and.arrow.up.fill" to "share-network",
        "square.grid.2x2" to "squares-four",
        "square.grid.2x2.fill" to "squares-four",
        "square.grid.3x3.fill" to "grid-nine",
        "square.on.square.squareshape.controlhandles" to "selection",
        "star.circle.fill" to "star",
        "star.fill" to "star",
        "star.leadinghalf.filled" to "star-half",
        "star.slash" to "star",
        "star.square.fill" to "star",
        "sun.and.horizon.fill" to "sun-horizon",
        "sun.dust.fill" to "sun-dim",
        "sun.haze" to "sun-dim",
        "sun.haze.fill" to "sun-dim",
        "sun.horizon" to "sun-horizon",
        "sun.horizon.fill" to "sun-horizon",
        "sun.max" to "sun",
        "sun.max.circle.fill" to "sun",
        "sun.max.fill" to "sun",
        "sun.min.fill" to "sun-dim",
        "sunrise.fill" to "sun-horizon",
        "sunset.fill" to "sun-horizon",
        "tent.fill" to "tent",
        "text.book.closed.fill" to "book-bookmark",
        "text.quote" to "quotes",
        "textformat.size" to "text-aa",
        "textformat.size.larger" to "text-aa",
        "textformat.size.smaller" to "text-aa",
        "tree.fill" to "tree",
        "trophy.fill" to "trophy",
        "wand.and.stars" to "magic-wand",
        "xmark.circle" to "x-circle",
        "xmark" to "x",
        "checkmark" to "check",
        "plus" to "plus",
        "minus" to "minus",
        "trash" to "trash",
        "trash.fill" to "trash",
        "pencil" to "pencil-simple",
        "magnifyingglass" to "magnifying-glass",
        "ellipsis" to "dots-three",
        "gear" to "gear",
        "person.fill" to "user",
        "house" to "house",
        "globe" to "globe",
        "link" to "link",
        "calendar" to "calendar-blank",
        "clock" to "clock",
        "bell" to "bell",
        "star" to "star",
        "heart" to "heart",
        "bookmark" to "bookmark-simple",
        "book" to "book-open",
        "moon" to "moon",
        "lock" to "lock",
        "lock.open.fill" to "lock-open",
        "faceid" to "scan-smiley",
        "hand.thumbsup.fill" to "thumbs-up",
        "sparkles" to "sparkle",
        "square.and.pencil" to "note-pencil",
        "list.number" to "list-numbers",
        "arrow.up.arrow.down" to "arrows-down-up",
        "line.3.horizontal" to "list",
        "circle" to "circle",
        "checkmark.square.fill" to "check-square",
        "square" to "square",
        "repeat" to "repeat",
        "timer" to "timer",
        "hourglass" to "hourglass",
        "flag.fill" to "flag",
        "map.fill" to "map-trifold",
        "phone.fill" to "phone",
        "paintbrush.fill" to "paint-brush",
        "textformat" to "text-aa",
        "a.magnify" to "magnifying-glass-plus",
        "arrow.left" to "arrow-left",
        "arrow.right" to "arrow-right",
        "chevron.left" to "caret-left",
        "chevron.right" to "caret-right",
        "chevron.up" to "caret-up",
        "hands.clap.fill" to "hands-clapping",
        "person.crop.circle" to "user-circle",
        "applelogo" to "apple-logo",
        "g.circle.fill" to "google-logo",
        "icloud.fill" to "cloud",
        "wifi.slash" to "wifi-slash",
        "exclamationmark.triangle.fill" to "warning",
        "exclamationmark.triangle" to "warning",
        "sparkle" to "sparkle",
        "fork.knife" to "fork-knife",
        "cup.and.saucer.fill" to "coffee",
        "figure.run" to "person-simple-run",
        "dumbbell.fill" to "barbell",
        "pills.fill" to "pill",
        "cross.case.fill" to "first-aid-kit",
        "smoke.fill" to "cigarette",
        "nosign" to "prohibit",
        "tv.fill" to "television",
        "gamecontroller.fill" to "game-controller",
        "iphone" to "device-mobile",
        "headphones" to "headphones",
        "dollarsign.circle.fill" to "currency-circle-dollar",
        "cart.fill" to "shopping-cart",
        "bag.fill" to "bag",
        "creditcard.fill" to "credit-card",
        "lightbulb" to "lightbulb",
        "brain.head.profile" to "brain",
        "brain" to "brain",
        "eye.fill" to "eye",
        "eye" to "eye",
        "hand.raised" to "hand-palm",
        "quote.opening" to "quotes",
        "text.alignright" to "text-align-right",
        "text.alignleft" to "text-align-left",
        "text.aligncenter" to "text-align-center",
        "photo" to "image",
        "doc.fill" to "file",
        "doc.text.fill" to "file-text",
        "folder.fill" to "folder",
        "tray.full.fill" to "tray",
        "archivebox.fill" to "archive",
        "paperclip" to "paperclip",
        "bolt.fill" to "lightning",
        "leaf" to "leaf",
        "drop" to "drop",
        "flame" to "fire",
        "snowflake" to "snowflake",
        "cloud.fill" to "cloud",
        "umbrella.fill" to "umbrella",
        "pawprint.fill" to "paw-print",
        "ant.fill" to "bug",
        "fish.fill" to "fish",
        "bird.fill" to "bird",
        "carrot.fill" to "carrot",
        "apple.logo" to "apple-logo"
    )
    /** Accepts an SF Symbol name or a Phosphor name. */
    fun name(sfOrPh: String): String = map[sfOrPh] ?: if (Ico.exists(sfOrPh)) sfOrPh else map[sfOrPh.removeSuffix(".fill")] ?: "circle"
}

/** Colour families for icons: name → (solid ARGB, pastel ARGB). Same set as the approved sample. */
object IcoColors {
    val map: Map<String, Pair<Int, Int>> = mapOf(
        "orange" to (0xFFE8743B.toInt() to 0xFFFFE3D3.toInt()),
        "green" to (0xFF2F8A5F.toInt() to 0xFFDDF0E6.toInt()),
        "blue" to (0xFF2D7FC1.toInt() to 0xFFDCEFFC.toInt()),
        "pink" to (0xFFD9486B.toInt() to 0xFFFCE1E7.toInt()),
        "violet" to (0xFF6B5BC4.toInt() to 0xFFE6E2FA.toInt()),
        "gold" to (0xFFC99A16.toInt() to 0xFFFFF4D1.toInt()),
        "teal" to (0xFF2A9387.toInt() to 0xFFE2F3F1.toInt()),
        "amber" to (0xFFE59A1C.toInt() to 0xFFFFF0D6.toInt()),
        "purple" to (0xFFB04AA3.toInt() to 0xFFF6E1F3.toInt()),
        "yellow" to (0xFFD4A20E.toInt() to 0xFFFFF6CC.toInt()),
        "red" to (0xFFD6534A.toInt() to 0xFFFFE2E0.toInt()),
        "leaf" to (0xFF4E9A3A.toInt() to 0xFFE3F5DD.toInt()),
        "slate" to (0xFF5B6B7F.toInt() to 0xFFE5EAF0.toInt()),
        "brown" to (0xFF9A6A3A.toInt() to 0xFFF3E6D8.toInt()),
        "sky" to (0xFF3A9BD9.toInt() to 0xFFDDF1FC.toInt()),
        "indigo" to (0xFF4A5BC4.toInt() to 0xFFE1E5FA.toInt()),
        "mint" to (0xFF14A397.toInt() to 0xFFDDF5F2.toInt()),      // v4.9.6 keys for the iOS-matched tiles
        "cyan" to (0xFF1C9CC4.toInt() to 0xFFDDF3FA.toInt()),
        "gray" to (0xFF5B6B7F.toInt() to 0xFFE5EAF0.toInt()),
        "mushaf" to (0xFF21734F.toInt() to 0xFFDDF0E6.toInt()),
        "khatma" to (0xFF1A8C73.toInt() to 0xFFDDF0EA.toInt())
    )
    /** v4.9.6: Apple system colours (iOS 26, light / dark) — sampled from his iPhone home screen, Oct 31. */
    private val ios: Map<String, Pair<Long, Long>> = mapOf(
        "green" to (0xFF34C759 to 0xFF30D158), "mint" to (0xFF00C8B3 to 0xFF00DAC3), "teal" to (0xFF00C3D0 to 0xFF00D2E0),
        "cyan" to (0xFF00C0E8 to 0xFF3CD3FE), "blue" to (0xFF0088FF to 0xFF0091FF), "indigo" to (0xFF6155F5 to 0xFF6D7CFF),
        "purple" to (0xFFCB30E0 to 0xFFDB34F2), "pink" to (0xFFFF2D55 to 0xFFFF375F), "red" to (0xFFFF383C to 0xFFFF4245),
        "orange" to (0xFFFF8D28 to 0xFFFF9230), "yellow" to (0xFFFFCC00 to 0xFFFFD600), "brown" to (0xFFAC7F5E to 0xFFB78A66),
        "gray" to (0xFF8E8E93 to 0xFF8E8E93),
        "mushaf" to (0xFF21734F to 0xFF21734F),   // iOS Color(0.13, 0.45, 0.33)
        "khatma" to (0xFF1A8C73 to 0xFF1A8C73),   // iOS Color(0.10, 0.55, 0.45)
    )
    private val iosAlias = mapOf("amber" to "orange", "gold" to "yellow", "violet" to "indigo", "leaf" to "green", "slate" to "gray", "sky" to "cyan")
    fun solid(name: String, dark: Boolean = false): Color {
        val p = ios[name] ?: ios[iosAlias[name] ?: ""] ?: ios.getValue("gray")
        return Color((if (dark) p.second else p.first).toInt())
    }
    /** «شفافة»: the same colour as a soft translucent tint (identical recipe on iOS: opacity 0.16 light / 0.26 dark, lighter at the top). */
    fun tintBrush(name: String, dark: Boolean = false): androidx.compose.ui.graphics.Brush {
        val c = solid(name, dark); val a = if (dark) 0.26f else 0.16f
        return androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.copy(alpha = a * 0.8f), c.copy(alpha = a)))
    }
    /** SwiftUI `color.gradient`: a little lighter at the top, the colour itself at the bottom. */
    fun solidBrush(name: String, dark: Boolean = false): androidx.compose.ui.graphics.Brush {
        val c = solid(name, dark)
        return androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, 0.18f), c))
    }
    fun fg(name: String, dark: Boolean = false): Color { val c = Color(map[name]?.first ?: map.getValue("slate").first); return if (dark) lighten(c) else c }
    fun bg(name: String, dark: Boolean = false): Color { val c = Color(map[name]?.second ?: map.getValue("slate").second); return if (dark) Color(map[name]?.first ?: 0xFF5B6B7F.toInt()).copy(alpha = 0.22f) else c }
    private fun lighten(c: Color) = Color(c.red + (1 - c.red) * 0.25f, c.green + (1 - c.green) * 0.25f, c.blue + (1 - c.blue) * 0.25f, 1f)
}

/**
 * A Phosphor duotone icon. [name] may be a Phosphor name ("fire") or an iOS SF Symbol name ("flame.fill").
 * Directional icons mirror automatically in RTL.
 */
@Composable
fun PIcon(name: String, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier, fill: Boolean = false) {
    val n = Sf.name(name)
    val layers = if (fill) Ico.fillLayers(n) else Ico.layers(n)
    val mirror = n in Ico.directional && LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.size(size).then(if (mirror) Modifier.scale(-1f, 1f) else Modifier)) {
        scale(this.size.width / 256f, this.size.height / 256f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            for (l in layers) drawPath(l.path.asComposePath(), tint, alpha = l.alpha * tint.alpha)
        }
    }
}

/** v4.9.6 «شكل الأيقونات» (his ask 7:57 PM): «صلبة» (default, iPhone-like) or «شفافة». Pref "ui.iconStyle" = "solid" | "tint". */
object IconStyle {
    const val KEY = "ui.iconStyle"
    val solid: Boolean get() = Prefs.str(KEY) != "tint"
    fun set(solid: Boolean) = Prefs.setStr(KEY, if (solid) "solid" else "tint")
}

/**
 * v4.9.6 — Standalone tile icon. «صلبة» = iOS style (his ask Oct 31: «خليها مثل آيفون»): a solid, saturated rounded square
 * (Apple's system colour for the same tile, with SwiftUI's soft top-light `.gradient`) and a WHITE fill-weight glyph.
 * «شفافة» = the same colour as a translucent tint behind the same glyph drawn in that colour.
 * Proportions = iOS HomeView tile: 34 pt square, corner 10 pt (continuous), glyph ≈ 0.57 of the square.
 */
@Composable
fun TileIcon(name: String, colorKey: String, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val dark = tt().dark
    Prefs.watch()
    val shape = RoundedCornerShape(size * 0.294f)
    if (IconStyle.solid) {
        Box(modifier.size(size).background(IcoColors.solidBrush(colorKey, dark), shape), contentAlignment = Alignment.Center) {
            PIcon(name, Color.White, size * 0.70f, fill = true)
        }
    } else {
        val c = IcoColors.solid(colorKey, dark)
        Box(modifier.size(size).background(IcoColors.tintBrush(colorKey, dark), shape), contentAlignment = Alignment.Center) {
            PIcon(name, if (dark) androidx.compose.ui.graphics.lerp(c, Color.White, if (c.luminance() < 0.2f) 0.42f else 0.12f) else c, size * 0.70f, fill = true)
        }
    }
}
