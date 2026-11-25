package com.alsalmi.tafaul

import android.graphics.drawable.BitmapDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * CENTRAL EMOJI → ICON RENDERER (his explicit wish: no system emoji anywhere in the Android UI).
 * Every emoji in a UI string is replaced by a Phosphor duotone icon in its own colour, at text height,
 * transparent, sitting on the baseline. Server texts are converted the same way at runtime.
 * NEVER pass Qur'an / hadith / dhikr text through this (they have no emoji; use plain Text for them).
 */
object Emoji {
    class E(val icon: String, val color: String)

    /** The mapping table (emoji cluster → icon, colour family). Unknown emoji are DROPPED (never the system glyph). */
    val map: Map<String, E> = mapOf(
        "✅" to E("check-circle", "green"),
        "☑️" to E("check-square", "green"),
        "✔️" to E("check", "green"),
        "🔥" to E("fire", "orange"),
        "🎉" to E("confetti", "gold"),
        "🎊" to E("confetti", "pink"),
        "🥳" to E("confetti", "purple"),
        "🏅" to E("medal", "gold"),
        "🥇" to E("medal", "gold"),
        "🏆" to E("trophy", "gold"),
        "🎖️" to E("medal-military", "gold"),
        "⭐" to E("star", "yellow"),
        "⭐️" to E("star", "yellow"),
        "🌟" to E("star-four", "yellow"),
        "✨" to E("sparkle", "gold"),
        "💫" to E("sparkle", "violet"),
        "📖" to E("book-open", "green"),
        "📚" to E("books", "brown"),
        "📕" to E("book", "red"),
        "📗" to E("book", "green"),
        "📘" to E("book", "blue"),
        "📒" to E("notebook", "gold"),
        "📝" to E("note-pencil", "blue"),
        "✍️" to E("pen-nib", "blue"),
        "💪" to E("barbell", "orange"),
        "🎯" to E("target", "red"),
        "🌙" to E("moon-stars", "violet"),
        "🌛" to E("moon", "violet"),
        "🌜" to E("moon", "violet"),
        "🌕" to E("moon", "gold"),
        "🌑" to E("moon", "slate"),
        "☪️" to E("star-and-crescent", "green"),
        "🕋" to E("cube", "slate"),
        "🕌" to E("mosque", "teal"),
        "💝" to E("heart", "pink"),
        "💖" to E("heart", "pink"),
        "💗" to E("heart", "pink"),
        "💕" to E("heart", "pink"),
        "❤️" to E("heart", "red"),
        "❤" to E("heart", "red"),
        "🤍" to E("heart", "slate"),
        "💚" to E("heart", "leaf"),
        "💙" to E("heart", "blue"),
        "💜" to E("heart", "purple"),
        "🧡" to E("heart", "orange"),
        "💛" to E("heart", "yellow"),
        "🖤" to E("heart", "slate"),
        "♥️" to E("heart", "red"),
        "📿" to E("circles-three", "teal"),
        "🌅" to E("sun-horizon", "amber"),
        "🌄" to E("sun-horizon", "amber"),
        "🌇" to E("sun-horizon", "orange"),
        "☀️" to E("sun", "amber"),
        "🌞" to E("sun", "amber"),
        "🌤️" to E("cloud-sun", "amber"),
        "⛅" to E("cloud-sun", "sky"),
        "🌤" to E("cloud-sun", "amber"),
        "🔒" to E("lock", "slate"),
        "🔐" to E("lock-key", "slate"),
        "🔓" to E("lock-open", "slate"),
        "🔑" to E("key", "gold"),
        "🛏️" to E("bed", "indigo"),
        "🛏" to E("bed", "indigo"),
        "😴" to E("moon", "indigo"),
        "💤" to E("moon", "indigo"),
        "🔄" to E("arrows-clockwise", "blue"),
        "🔁" to E("repeat", "blue"),
        "⚠︎" to E("warning", "amber"),
        "⚠️" to E("warning", "amber"),
        "⚠" to E("warning", "amber"),
        "🌿" to E("leaf", "leaf"),
        "🌱" to E("plant", "leaf"),
        "🍃" to E("leaf", "leaf"),
        "🌳" to E("tree", "leaf"),
        "🌴" to E("tree-palm", "leaf"),
        "🌸" to E("flower", "pink"),
        "🌺" to E("flower", "pink"),
        "🌹" to E("flower", "red"),
        "🌷" to E("flower-tulip", "pink"),
        "💐" to E("flower", "purple"),
        "🪷" to E("flower-lotus", "purple"),
        "🌻" to E("flower", "yellow"),
        "🌼" to E("flower", "yellow"),
        "🐑" to E("cow", "brown"),
        "🐏" to E("cow", "brown"),
        "🤲" to E("hands-praying", "teal"),
        "🙏" to E("hands-praying", "teal"),
        "📞" to E("phone", "green"),
        "☎️" to E("phone", "green"),
        "📱" to E("device-mobile", "slate"),
        "👥" to E("users", "blue"),
        "👤" to E("user", "blue"),
        "👨🏻" to E("user", "blue"),
        "👩🏻" to E("user", "pink"),
        "👨" to E("user", "blue"),
        "👩" to E("user", "pink"),
        "🧕" to E("user", "pink"),
        "🏃" to E("person-simple-run", "orange"),
        "🚶" to E("person-simple-walk", "leaf"),
        "💧" to E("drop", "sky"),
        "💦" to E("drop", "sky"),
        "🥗" to E("bowl-food", "leaf"),
        "🍲" to E("bowl-steam", "orange"),
        "🍽️" to E("fork-knife", "brown"),
        "🧹" to E("broom", "brown"),
        "🎧" to E("headphones", "violet"),
        "🎁" to E("gift", "red"),
        "🤝" to E("handshake", "teal"),
        "🤐" to E("chat-circle-slash", "slate"),
        "🕊️" to E("bird", "sky"),
        "🕊" to E("bird", "sky"),
        "💬" to E("chat-circle-dots", "blue"),
        "🗨️" to E("chat-circle", "blue"),
        "😊" to E("smiley", "leaf"),
        "🙂" to E("smiley", "leaf"),
        "😀" to E("smiley", "leaf"),
        "😃" to E("smiley", "leaf"),
        "😄" to E("smiley", "leaf"),
        "😁" to E("smiley", "leaf"),
        "☺️" to E("smiley", "leaf"),
        "🥰" to E("smiley", "pink"),
        "😍" to E("smiley", "pink"),
        "😇" to E("smiley-wink", "gold"),
        "😉" to E("smiley-wink", "gold"),
        "😢" to E("smiley-sad", "blue"),
        "😔" to E("smiley-sad", "blue"),
        "🥲" to E("smiley-sad", "blue"),
        "😂" to E("smiley", "gold"),
        "🙌" to E("hands-clapping", "gold"),
        "👏" to E("hands-clapping", "gold"),
        "👍" to E("thumbs-up", "blue"),
        "👌" to E("hand-pointing", "blue"),
        "✋" to E("hand-palm", "orange"),
        "✌️" to E("hand-peace", "blue"),
        "⛰️" to E("mountains", "brown"),
        "🏔️" to E("mountains", "brown"),
        "⛰" to E("mountains", "brown"),
        "🇾🇪" to E("flag", "red"),
        "🇸🇦" to E("flag", "leaf"),
        "🏳️" to E("flag", "slate"),
        "🚩" to E("flag-banner", "red"),
        "🎈" to E("balloon", "red"),
        "🎆" to E("sparkle", "violet"),
        "🎇" to E("sparkle", "gold"),
        "🏮" to E("lamp-pendant", "orange"),
        "🪔" to E("lamp-pendant", "gold"),
        "🕯️" to E("lamp", "gold"),
        "📅" to E("calendar-blank", "red"),
        "📆" to E("calendar-dots", "red"),
        "🗓️" to E("calendar-dots", "red"),
        "⏰" to E("alarm", "orange"),
        "⏳" to E("hourglass", "amber"),
        "⌛" to E("hourglass", "amber"),
        "⏱️" to E("timer", "orange"),
        "🕐" to E("clock", "blue"),
        "🔔" to E("bell", "gold"),
        "🔕" to E("bell-slash", "slate"),
        "📣" to E("megaphone", "orange"),
        "📢" to E("megaphone", "orange"),
        "💡" to E("lightbulb", "gold"),
        "🔍" to E("magnifying-glass", "blue"),
        "🔎" to E("magnifying-glass", "blue"),
        "📌" to E("push-pin", "red"),
        "📍" to E("map-pin", "red"),
        "🧭" to E("compass", "teal"),
        "🗺️" to E("map-trifold", "teal"),
        "🌍" to E("globe-hemisphere-east", "sky"),
        "🌎" to E("globe-hemisphere-west", "sky"),
        "🌏" to E("globe-hemisphere-east", "sky"),
        "🌐" to E("globe", "sky"),
        "🏠" to E("house", "teal"),
        "🏡" to E("house", "teal"),
        "📷" to E("camera", "slate"),
        "📸" to E("camera", "slate"),
        "🖼️" to E("image", "sky"),
        "🎨" to E("palette", "purple"),
        "✏️" to E("pencil-simple", "gold"),
        "🖊️" to E("pen", "blue"),
        "📊" to E("chart-bar", "blue"),
        "📈" to E("chart-line-up", "leaf"),
        "📉" to E("chart-line-down", "red"),
        "🧾" to E("receipt", "slate"),
        "📋" to E("clipboard-text", "brown"),
        "📄" to E("file-text", "slate"),
        "📩" to E("envelope-simple", "blue"),
        "📧" to E("envelope-simple", "blue"),
        "✉️" to E("envelope-simple", "blue"),
        "📬" to E("mailbox", "blue"),
        "📤" to E("upload-simple", "blue"),
        "📥" to E("download-simple", "blue"),
        "🆕" to E("seal", "green"),
        "🆗" to E("check-circle", "green"),
        "❌" to E("x-circle", "red"),
        "✖️" to E("x", "red"),
        "⛔" to E("prohibit", "red"),
        "🚫" to E("prohibit", "red"),
        "❗" to E("warning-circle", "red"),
        "❕" to E("warning-circle", "red"),
        "❓" to E("question", "blue"),
        "❔" to E("question", "blue"),
        "ℹ️" to E("info", "blue"),
        "➕" to E("plus-circle", "green"),
        "➖" to E("minus-circle", "red"),
        "💰" to E("coins", "gold"),
        "💵" to E("money", "leaf"),
        "💸" to E("money", "leaf"),
        "🪙" to E("coin", "gold"),
        "🛒" to E("shopping-cart", "blue"),
        "🎓" to E("graduation-cap", "indigo"),
        "🧠" to E("brain", "pink"),
        "🫀" to E("heartbeat", "red"),
        "💓" to E("heartbeat", "red"),
        "🩺" to E("stethoscope", "teal"),
        "💊" to E("pill", "red"),
        "🚭" to E("cigarette-slash", "red"),
        "🚬" to E("cigarette", "slate"),
        "🎵" to E("music-note", "violet"),
        "🎶" to E("music-notes", "violet"),
        "🎮" to E("game-controller", "indigo"),
        "📺" to E("television", "slate"),
        "☕" to E("coffee", "brown"),
        "🍵" to E("coffee", "leaf"),
        "🫖" to E("coffee", "brown"),
        "🥤" to E("pint-glass", "orange"),
        "🍯" to E("drop", "gold"),
        "🍎" to E("apple-logo", "red"),
        "🌧️" to E("cloud-rain", "sky"),
        "⛈️" to E("cloud-lightning", "indigo"),
        "❄️" to E("snowflake", "sky"),
        "⚡" to E("lightning", "yellow"),
        "🌈" to E("rainbow", "purple"),
        "🌊" to E("waves", "sky"),
        "⛺" to E("tent", "brown"),
        "🏕️" to E("tent", "leaf"),
        "👑" to E("crown", "gold"),
        "💎" to E("diamond", "sky"),
        "🔗" to E("link", "blue"),
        "⚙️" to E("gear", "slate"),
        "🛠️" to E("wrench", "slate"),
        "🔧" to E("wrench", "slate"),
        "🧩" to E("puzzle-piece", "violet"),
        "🎲" to E("dice-five", "red"),
        "🧸" to E("smiley", "brown"),
        "👶" to E("baby", "pink"),
        "👨‍👩‍👧" to E("users-three", "blue"),
        "👪" to E("users-three", "blue"),
        "🫂" to E("users", "pink"),
        "🌠" to E("shooting-star", "violet"),
        "🪐" to E("planet", "violet"),
        "🚀" to E("rocket", "orange"),
        "✈️" to E("airplane", "sky"),
        "🚗" to E("car", "blue"),
        "🕰️" to E("clock", "brown"),
        "🎀" to E("gift", "pink"),
        "🧁" to E("cake", "pink"),
        "🎂" to E("cake", "pink"),
        "🍰" to E("cake", "pink"),
        "🍪" to E("cookie", "brown"),
        "🥛" to E("pint-glass", "slate"),
        "🌾" to E("grains", "gold"),
        "🌵" to E("cactus", "leaf"),
        "🌲" to E("tree-evergreen", "leaf"),
        "🐪" to E("horse", "brown"),
        "🐫" to E("horse", "brown"),
        "🐎" to E("horse", "brown"),
        "🐱" to E("cat", "orange"),
        "🐶" to E("dog", "brown"),
        "🦋" to E("butterfly", "sky"),
        "🐝" to E("bug-beetle", "gold"),
        "🐟" to E("fish", "sky"),
        "🐦" to E("bird", "sky"),
        "⬆️" to E("arrow-up", "blue"),
        "⬇️" to E("arrow-down", "blue"),
        "➡️" to E("arrow-right", "blue"),
        "⬅️" to E("arrow-left", "blue"),
        "↩️" to E("arrow-u-up-left", "blue"),
        "🔙" to E("arrow-left", "blue"),
        "🔜" to E("arrow-right", "blue"),
        "🔝" to E("arrow-up", "blue"),
        "▶️" to E("play", "blue"),
        "⏸️" to E("pause", "blue"),
        "⏹️" to E("stop", "blue"),
        "🔊" to E("speaker-high", "blue"),
        "🔇" to E("speaker-slash", "slate"),
        "💯" to E("seal-check", "red"),
        "🆙" to E("arrow-fat-up", "blue"),
        "🔴" to E("circle", "red"),
        "🟢" to E("circle", "leaf"),
        "🔵" to E("circle", "blue"),
        "🟡" to E("circle", "yellow"),
        "🟠" to E("circle", "orange"),
        "🟣" to E("circle", "purple"),
        "⚪" to E("circle", "slate"),
        "⚫" to E("circle", "slate"),
        "🟤" to E("circle", "brown")
    )

    private fun lookup(cluster: String): E? = map[cluster] ?: map[cluster.replace("\uFE0F", "")] ?: map[cluster.replace("\uFE0E", "")]
        ?: map[cluster.replace("\uFE0E", "\uFE0F")] ?: map[cluster + "\uFE0F"]
        ?: cluster.codePoints().toArray().let { cps -> // skin tones / ZWJ sequences → first base emoji
            cps.firstOrNull { isPictographic(it) && it !in 0x1F3FB..0x1F3FF }?.let { map[String(Character.toChars(it))] ?: map[String(Character.toChars(it)) + "\uFE0F"] } }

    private fun isPictographic(cp: Int) = cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF ||
        cp in 0x2190..0x21FF || cp == 0x2934 || cp == 0x2935 || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 || cp == 0x2139 ||
        cp in 0x25AA..0x25FE || cp == 0x24C2 || cp in 0x1F1E6..0x1F1FF

    /** True if this grapheme cluster is an emoji we must not show as a system glyph. */
    fun isEmoji(cluster: String): Boolean {
        val cps = cluster.codePoints().toArray()
        if (cps.isEmpty()) return false
        if (cps.any { it in 0x1F000..0x1FAFF }) return true
        if (cps.any { it == 0xFE0F || it == 0x20E3 }) return cps.any { isPictographic(it) } || cps.size > 1
        // BMP dingbats/symbols: only the ones that default to emoji presentation (in our table)
        return isPictographic(cps[0]) && lookup(cluster) != null
    }

    sealed class Seg { class T(val s: String) : Seg(); class I(val e: E, val raw: String) : Seg() }

    /** Split text into text runs and icon runs. Unknown emoji are dropped (with one surrounding space). */
    fun segments(text: String): List<Seg> {
        if (text.none { it.code >= 0x2190 }) return listOf(Seg.T(text))
        val out = ArrayList<Seg>(); val sb = StringBuilder()
        val bi = java.text.BreakIterator.getCharacterInstance()
        val it2 = android.icu.text.BreakIterator.getCharacterInstance(); it2.setText(text)
        var start = it2.first(); var end = it2.next()
        while (end != android.icu.text.BreakIterator.DONE) {
            val c = text.substring(start, end)
            if (isEmoji(c)) {
                val e = lookup(c) ?: if (EmojiImg.key(c) != null) E("circle", "slate") else null
                if (e != null) { if (sb.isNotEmpty()) { out += Seg.T(sb.toString()); sb.clear() }; out += Seg.I(e, c) }
                else if (sb.endsWith(" ")) sb.setLength(sb.length - 1)
            } else if (c == "\u200D" || c == "\uFE0F") { /* stray joiners */ } else sb.append(c)
            start = end; end = it2.next()
        }
        if (sb.isNotEmpty()) out += Seg.T(sb.toString())
        return out
    }

    /** Text with emoji removed (notifications, places that cannot draw inline icons). */
    fun strip(text: String): String = segments(text).joinToString("") { if (it is Seg.T) it.s else "" }.replace(Regex(" {2,}"), " ").trim()

    fun hasEmoji(text: String) = segments(text).any { it is Seg.I }

    /** Compose: annotated string + inline content map (icons at 1 em, coloured, transparent). */
    fun annotate(text: String, dark: Boolean, iconScale: Float = 1f): Pair<AnnotatedString, Map<String, InlineTextContent>> {
        val segs = segments(text)
        val inline = HashMap<String, InlineTextContent>()
        val a = buildAnnotatedString {
            for (s in segs) when (s) {
                is Seg.T -> append(s.s)
                is Seg.I -> {
                    val ek = EmojiImg.key(s.raw)
                    if (ek != null) {
                        // v4.9.6: a colour emoji picture (Fluent Emoji 3D, MIT) — the same look on every Android phone
                        val id = "em:$ek"
                        appendInlineContent(id, s.raw)
                        if (id !in inline) {
                            inline[id] = InlineTextContent(Placeholder((1.14f * iconScale).em, (1.06f * iconScale).em, PlaceholderVerticalAlign.TextCenter)) {
                                EmojiImg.bitmap(ek)?.let { b -> androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), filterQuality = androidx.compose.ui.graphics.FilterQuality.High) }
                            }
                        }
                        continue
                    }
                    val id = "ic:${s.e.icon}:${s.e.color}"
                    appendInlineContent(id, s.raw)
                    if (id !in inline) {
                        val e = s.e
                        inline[id] = InlineTextContent(Placeholder((1.12f * iconScale).em, (1.0f * iconScale).em, PlaceholderVerticalAlign.TextCenter)) {
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                PIcon(e.icon, IcoColors.fg(e.color, dark), maxHeight)
                            }
                        }
                    }
                }
            }
        }
        return a to inline
    }

    /** Android Spannable with ImageSpans (StaticLayout on a Canvas: widgets, share images). sizePx = text size. */
    fun spannable(text: String, sizePx: Float, dark: Boolean = false): CharSequence {
        val segs = segments(text)
        if (segs.none { it is Seg.I }) return segs.joinToString("") { (it as Seg.T).s }
        val sb = SpannableStringBuilder()
        for (s in segs) when (s) {
            is Seg.T -> sb.append(s.s)
            is Seg.I -> {
                val px = (sizePx * 1.0f).toInt().coerceAtLeast(8)
                val ek = EmojiImg.key(s.raw)
                val img = ek?.let { EmojiImg.bitmap(it) }
                if (img != null) {
                    val q = (sizePx * 1.15f).toInt().coerceAtLeast(8)
                    val dr = BitmapDrawable(App.ctx.resources, img).apply { setBounds(0, 0, q, q) }
                    val st = sb.length; sb.append("\uFFFC")
                    sb.setSpan(ImageSpan(dr, if (android.os.Build.VERSION.SDK_INT >= 29) ImageSpan.ALIGN_CENTER else ImageSpan.ALIGN_BASELINE), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    continue
                }
                val bmp = Ico.bitmap(s.e.icon, IcoColors.fg(s.e.color, dark).let { android.graphics.Color.argb((it.alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }, px)
                val dr = BitmapDrawable(App.ctx.resources, bmp).apply { setBounds(0, 0, px, px) }
                val st = sb.length; sb.append("\uFFFC")
                sb.setSpan(ImageSpan(dr, if (android.os.Build.VERSION.SDK_INT >= 29) ImageSpan.ALIGN_CENTER else ImageSpan.ALIGN_BASELINE), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }
}

/**
 * THE text composable for every UI string (labels, titles, messages, server texts).
 * Converts emoji to inline icons. Defaults: theme foreground colour, UI font.
 * For Qur'an / hadith / dhikr text use plain material3 Text (never altered).
 */
@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    weight: FontWeight? = null,
    color: Color = Color.Unspecified,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    font: FontFamily? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    style: TextStyle? = null,
    softWrap: Boolean = true,
    onLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val t = tt()
    val dark = t.dark
    val (a, inline) = remember(text, dark) { Emoji.annotate(text, dark) }
    val c = if (color == Color.Unspecified) (style?.color?.takeIf { it != Color.Unspecified } ?: t.fg) else color
    Text(
        a, modifier, color = c, fontSize = if (style != null && size == 16.sp) style.fontSize else size, fontWeight = weight ?: style?.fontWeight,
        fontFamily = font ?: style?.fontFamily ?: Fonts.ui, textAlign = align ?: style?.textAlign, lineHeight = lineHeight,
        maxLines = maxLines, overflow = overflow, softWrap = softWrap, inlineContent = inline, onTextLayout = { onLayout?.invoke(it) },
    )
}


/**
 * v4.9.6 — colour emoji pictures (his ask Oct 31: «الايموجي … خليه صور شفافه مثل حق آيفون»).
 * Transparent 96 px WebP from Microsoft Fluent Emoji 3D (MIT licence, github.com/microsoft/fluentui-emoji),
 * only the emoji the app and its server texts use, in assets/emoji/<codepoints>.webp (FE0F and skin tones dropped).
 * Apple's emoji art is Apple's and is NOT used. STAR RULE: ✨ is drawn as 🤍; 🧭 (compass rose) is not bundled;
 * the ☀️ / 🌅 suns were redrawn with a smooth round edge (the original wavy rim read like a rosette).
 * An emoji without a picture keeps the old icon from [Emoji.map].
 */
object EmojiImg {
    private var names: Set<String>? = null
    private val cache = HashMap<String, android.graphics.Bitmap?>()
    private val alias = mapOf("2728" to "1f90d")   // ✨ → 🤍 (star rule)
    private fun names(): Set<String> = names ?: synchronized(this) {
        names ?: (runCatching { App.ctx.assets.list("emoji")?.map { it.removeSuffix(".webp") }?.toSet() }.getOrNull() ?: emptySet()).also { names = it }
    }
    private fun hex(cps: List<Int>) = cps.joinToString("_") { Integer.toHexString(it) }
    /** The asset key for this grapheme cluster, or null. */
    fun key(cluster: String): String? {
        val n = names(); if (n.isEmpty()) return null
        val cps = cluster.codePoints().toArray().filter { it != 0xFE0F && it != 0xFE0E && it !in 0x1F3FB..0x1F3FF }
        if (cps.isEmpty()) return null
        val full = hex(cps).let { alias[it] ?: it }
        if (full in n) return full
        val first = cps.firstOrNull { it != 0x200D }?.let { Integer.toHexString(it) }?.let { alias[it] ?: it } ?: return null
        return if (first in n) first else null
    }
    fun has(text: String) = key(text) != null
    fun bitmap(k: String): android.graphics.Bitmap? = synchronized(cache) {
        cache.getOrPut(k) { runCatching { App.ctx.assets.open("emoji/$k.webp").use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull() }
    }
}
