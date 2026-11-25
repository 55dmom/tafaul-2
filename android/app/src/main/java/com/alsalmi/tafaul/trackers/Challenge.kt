package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/* ============ «تحدي الأسبوع» (port of App/Challenge.swift) — weeks Saturday → Friday ============ */

enum class ChAuto { fajr, five, adhkar, witr, fast }

class ChallengeDef(val id: Int, private val ar: String, val emoji: String, val auto: ChAuto? = null, val weekdays: Set<Int>? = null) {
    val title: String get() = L(ar)
    val autoNote: String? get() = when (auto) {
        ChAuto.fajr, ChAuto.five -> L("يتسجّل تلقائياً من متابعة الصلاة")
        ChAuto.adhkar -> L("يتسجّل تلقائياً عند إتمام الأذكار")
        ChAuto.witr -> L("يتسجّل تلقائياً من متابعة السنن")
        ChAuto.fast -> L("يتسجّل تلقائياً من تقويم الصيام")
        null -> null
    }
    companion object {
        val list = listOf(
            ChallengeDef(0, "صلّ الفجر في وقتها ٧ أيام", "🌅", ChAuto.fajr),
            ChallengeDef(1, "أذكار الصباح والمساء كل يوم", "📿", ChAuto.adhkar),
            ChallengeDef(2, "صدقة يومية ولو بسيطة", "💝"),
            ChallengeDef(3, "ورد قرآن ٥ صفحات يومياً", "📖"),
            ChallengeDef(4, "بدون أغاني أسبوع", "🎧"),
            ChallengeDef(5, "صم الاثنين والخميس", "🌙", ChAuto.fast, setOf(2, 5)),
            ChallengeDef(6, "النوم مبكراً", "😴"),
            ChallengeDef(7, "الصلوات الخمس كاملة كل يوم", "🕌", ChAuto.five),
            ChallengeDef(8, "صلاة الوتر كل ليلة", "🌙", ChAuto.witr),
            ChallengeDef(9, "الاستغفار ١٠٠ مرة يومياً", "🤲"),
            ChallengeDef(10, "تواصل مع قريب كل يوم", "📞"),
            ChallengeDef(11, "بر الوالدين كل يوم", "🤍"),
        )
        fun by(id: Int) = list.firstOrNull { it.id == id } ?: list[0]
    }
}

data class ChWeekState(val cid: Int, val accepted: Boolean = false, val manual: List<String> = emptyList(), val badged: Boolean = false) {
    fun json() = JSONObject().put("cid", cid).put("accepted", accepted).put("manual", JSONArray(manual)).put("badged", badged)
    companion object { fun of(o: JSONObject) = ChWeekState(o.optInt("cid"), o.optBoolean("accepted"), o.optJSONArray("manual")?.trkStrings() ?: emptyList(), o.optBoolean("badged")) }
}
data class ChBadge(val cid: Int, val week: String, val at: Long) {
    fun json() = JSONObject().put("cid", cid).put("week", week).put("at", at / 1000.0 - TRK_REF)
    companion object { fun of(o: JSONObject) = ChBadge(o.optInt("cid"), o.optString("week"), ((o.optDouble("at", 0.0) + TRK_REF) * 1000).toLong()) }
}

/**
 * Records written by the prayer / adhkar areas under the iOS UserDefaults keys:
 * "pr.records" {day: bitmask} (bit i = prayer i of fajr…isha, bit 16+5 = witr), "fast.days" [day], "adhkar.done.<session>" [day].
 * Dictionaries are read as a JSON-object string, arrays as a JSON-array string (Prefs.strList).
 */
internal object TrackRecords {
    private fun records(): JSONObject = runCatching {
        when (val v = Prefs.raw("pr.records")) { is String -> JSONObject(v); else -> JSONObject() }
    }.getOrDefault(JSONObject())
    fun mask(day: Long): Int = records().optInt(TrkDay.key(day), 0)
    fun prayedFajr(day: Long) = mask(day) and 1 != 0
    fun complete(day: Long) = mask(day) and 0x1F == 0x1F
    fun witr(day: Long) = mask(day) and (1 shl (16 + 5)) != 0
    fun fasted(day: Long) = TrkDay.key(day) in Prefs.strList("fast.days")
    fun adhkar(session: String, day: Long) = TrkDay.key(day) in Prefs.strList("adhkar.done.$session")
}

object ChallengeStore {
    private val _weeks = mutableStateOf<Map<String, ChWeekState>?>(null)
    private val _badges = mutableStateOf<List<ChBadge>?>(null)
    var weeks: Map<String, ChWeekState>
        get() = _weeks.value ?: load().also { _weeks.value = it }
        internal set(v) { _weeks.value = v; Prefs.setStr("ch.weeks", JSONObject().apply { v.forEach { (k, s) -> put(k, s.json()) } }.toString()) }
    var badges: List<ChBadge>
        get() = _badges.value ?: loadBadges().also { _badges.value = it }
        internal set(v) { _badges.value = v; Prefs.setStr("ch.badges", JSONArray(v.map { it.json() }).toString()) }
    private fun load(): Map<String, ChWeekState> = runCatching { val o = JSONObject(Prefs.str("ch.weeks") ?: "{}"); o.keys().asSequence().associateWith { ChWeekState.of(o.getJSONObject(it)) } }.getOrDefault(emptyMap())
    private fun loadBadges(): List<ChBadge> = runCatching { val a = JSONArray(Prefs.str("ch.badges") ?: "[]"); List(a.length()) { ChBadge.of(a.getJSONObject(it)) } }.getOrDefault(emptyList())

    fun weekStart() = TrkDay.weekStart()
    val key: String get() = TrkDay.key(weekStart())
    val days: List<Long> get() = (0 until 7).map { TrkDay.addDays(weekStart(), it) }

    val state: ChWeekState get() {
        weeks[key]?.let { return it }
        val nW = (weekStart() / 1000 / (7 * 86400)).toInt()
        val won = badges.map { it.cid }.toSet()
        val l = ChallengeDef.list
        val order = l.indices.map { l[(it + nW) % l.size] }
        return ChWeekState((order.firstOrNull { it.id !in won } ?: order[0]).id)
    }
    val def: ChallengeDef get() = ChallengeDef.by(state.cid)

    fun accept() { weeks = weeks + (key to state.copy(accepted = true)); check() }
    fun choose(id: Int) { weeks = weeks + (key to ChWeekState(id, accepted = true)); check() }

    fun required(day: Long) = def.weekdays?.contains(TrkDay.weekday(day)) ?: true
    fun autoDone(day: Long): Boolean = when (def.auto) {
        ChAuto.fajr -> TrackRecords.prayedFajr(day)
        ChAuto.five -> TrackRecords.complete(day)
        ChAuto.adhkar -> TrackRecords.adhkar("sabah", day) && TrackRecords.adhkar("masa", day)
        ChAuto.witr -> TrackRecords.witr(day)
        ChAuto.fast -> TrackRecords.fasted(day)
        null -> false
    }
    fun done(day: Long) = autoDone(day) || TrkDay.key(day) in state.manual
    val requiredDays: List<Long> get() = days.filter { required(it) }
    val progress: Float get() { val r = requiredDays; return if (r.isEmpty()) 0f else r.count { done(it) }.toFloat() / r.size }
    val doneCount: Int get() = requiredDays.count { done(it) }

    fun toggle(day: Long) {
        val s = state
        if (!s.accepted || !required(day) || day > System.currentTimeMillis() || autoDone(day)) return
        val k = TrkDay.key(day)
        val m = s.manual.toMutableList(); if (!m.remove(k)) m.add(k)
        weeks = weeks + (key to s.copy(manual = m))
        Haptics.tick()
        check()
    }

    /** Awards the week's badge once every required day is done. */
    fun check() {
        val s = state
        if (!s.accepted || s.badged || requiredDays.isEmpty() || !requiredDays.all { done(it) }) return
        weeks = weeks + (key to s.copy(badged = true))
        badges = listOf(ChBadge(s.cid, key, System.currentTimeMillis())) + badges
        Celebrate.fire(L("🏅 وسام جديد!"), L("أنجزت تحدي الأسبوع: {0}", def.title), withReward = false)
    }

    fun range(week: String): String {
        val s = TrkDay.parse(week) ?: return ""
        return "${TrkDay.shortText(s)} – ${TrkDay.shortText(TrkDay.addDays(s, 6))}"
    }
    fun share(b: ChBadge) { runCatching { ShareHub.image(BadgeCard.render(ChallengeDef.by(b.cid), range(b.week))) } }
}

/** Sat … Fri letters. */
private fun dayLetters(): List<String> {
    if (Lang.isArabic) return listOf("س", "ح", "ن", "ث", "ر", "خ", "ج")
    val s = java.text.DateFormatSymbols.getInstance(Lang.locale).shortWeekdays // 1=Sun..7=Sat
    return listOf(7, 1, 2, 3, 4, 5, 6).map { s[it].take(if (Lang.current == AppLang.zh) 1 else 2) }
}

@Composable
fun WeekDots(size: Dp = 16.dp, tappable: Boolean = false) {
    val t = tt()
    val letters = dayLetters()
    Row(Modifier.then(if (tappable) Modifier.fillMaxWidth() else Modifier), horizontalArrangement = Arrangement.spacedBy(size * 0.35f)) {
        ChallengeStore.days.forEachIndexed { i, day ->
            val req = ChallengeStore.required(day); val ok = ChallengeStore.done(day); val today = TrkDay.isToday(day)
            Column(Modifier.then(if (tappable) Modifier.weight(1f) else Modifier).clip(RoundedCornerShape(10.dp)).then(if (tappable) clickMod({ ChallengeStore.toggle(day) }) else Modifier).padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(size + 6.dp).then(if (today) Modifier.border(2.dp, t.accent, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(size).clip(CircleShape).background(if (ok) t.accent else t.fg.copy(alpha = if (req) 0.14f else 0.05f)), contentAlignment = Alignment.Center) {
                        if (ok) PIcon("check", t.onAccent, size * 0.55f)
                    }
                }
                if (tappable) Txt(letters[i], size = 11.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = if (req) 0.8f else 0.35f))
            }
        }
    }
}

@Composable
fun ChallengeScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    LaunchedEffect(Unit) { ChallengeStore.check() }
    val s = ChallengeStore.state; val def = ChallengeStore.def
    Screen(L("تحدي الأسبوع"), icon = "flag-checkered", iconColor = "red", spacing = 14.dp) {
        GCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp), corner = 28.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt(ChallengeStore.range(ChallengeStore.key), size = 12.sp, weight = FontWeight.SemiBold, color = t.sub)
                MedalGlyph(def.emoji, 84.dp)
                Txt(def.title, size = 22.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center)
                def.autoNote?.let { nt -> Row(verticalAlignment = Alignment.CenterVertically) { ThemedGlyph("wand.and.stars", "violet", 16.dp); Spacer(Modifier.width(6.dp)); Txt(nt, size = 12.sp, color = t.sub) } }
                if (s.accepted) {
                    WeekDots(30.dp, tappable = true)
                    ProgressBar(ChallengeStore.progress)
                    Txt(L("{0} من {1}", trkN(ChallengeStore.doneCount), trkN(ChallengeStore.requiredDays.size)), size = 17.sp, weight = FontWeight.Bold)
                    if (s.badged) {
                        Row(verticalAlignment = Alignment.CenterVertically) { ThemedGlyph("seal-check", "gold", 20.dp); Spacer(Modifier.width(6.dp)); Txt(L("أنجزت التحدي 🏅"), size = 17.sp, weight = FontWeight.Bold, color = t.accent) }
                        ChallengeStore.badges.firstOrNull { it.week == ChallengeStore.key }?.let { b ->
                            PrimaryButton(L("مشاركة الإنجاز"), { ChallengeStore.share(b) }, Modifier.fillMaxWidth(), icon = "square.and.arrow.up")
                        }
                    } else Txt(L("اضغط على دائرة اليوم إذا أنجزته"), size = 12.sp, color = t.sub)
                } else PrimaryButton(L("أقبل التحدي"), { ChallengeStore.accept() }, Modifier.fillMaxWidth())
                if (!s.badged) Txt(L("اختر تحدياً آخر"), Modifier.clip(RoundedCornerShape(10.dp)).then(clickMod({ Sheets.show { ChallengePicker() } })).padding(6.dp), size = 14.sp, weight = FontWeight.Bold, color = t.accent)
            }
        }
        GCard(Modifier.fillMaxWidth(), corner = 24.dp) {
            Txt(L("أوسمتي ({0})", trkN(ChallengeStore.badges.size)), size = 17.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (ChallengeStore.badges.isEmpty()) Txt(L("أنجز أول تحدي وتحصل على وسام 🏅"), size = 14.sp, color = t.sub)
            else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChallengeStore.badges.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { b ->
                                val d = ChallengeDef.by(b.cid)
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).then(clickMod({ ChallengeStore.share(b) })).padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    MedalGlyph(d.emoji, 58.dp)
                                    Txt(d.title, size = 11.sp, weight = FontWeight.Bold, maxLines = 2, align = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                                    Txt(ChallengeStore.range(b.week), size = 9.sp, color = t.sub, maxLines = 1)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Txt(L("اضغط على الوسام لمشاركته كصورة"), size = 11.sp, color = t.sub)
            }
        }
    }
}

/** The challenge's icon on a gold medal disc (iOS: emoji on a yellow→orange circle with a white rim). */
@Composable
internal fun MedalGlyph(emoji: String, size: Dp) {
    val e = trkEmojiIcon(emoji)
    Box(Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFFD60A).copy(alpha = 0.9f), Color(0xFFFF9500).copy(alpha = 0.9f))))
        .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
        PIcon(e?.icon ?: "medal", Color.White, size * 0.5f)
    }
}

@Composable
private fun ChallengePicker() {
    val t = tt()
    Txt(L("اختر التحدي"), Modifier.fillMaxWidth(), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        ChallengeDef.list.forEach { d ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(clickMod({ ChallengeStore.choose(d.id); Sheets.close() })).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TrkEmojiBadge(d.emoji, 36.dp)
                Spacer(Modifier.width(12.dp))
                Txt(d.title, Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold)
                if (d.id == ChallengeStore.state.cid) PIcon("check", t.accent, 20.dp)
            }
        }
    }
}

/** Home tile (iOS ChallengeTile) — core may use it instead of a plain tile. */
@Composable
fun ChallengeHomeTile(modifier: Modifier = Modifier) {
    Prefs.watch()
    val t = tt()
    val s = ChallengeStore.state
    GCard(modifier.fillMaxWidth().heightIn(min = 128.dp), onClick = { Nav.go("challenge") }, padding = PaddingValues(14.dp), corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { ThemedGlyph("flag-checkered", "red", 14.dp); Spacer(Modifier.width(5.dp)); Txt(L("تحدي الأسبوع"), size = 12.sp, weight = FontWeight.Bold, color = t.sub) }
        Spacer(Modifier.height(6.dp))
        Txt("${ChallengeStore.def.emoji} ${ChallengeStore.def.title}", size = 14.sp, weight = FontWeight.ExtraBold, maxLines = 2)
        Spacer(Modifier.weight(1f, fill = false).height(6.dp))
        if (s.accepted) { WeekDots(13.dp); Spacer(Modifier.height(6.dp)); ProgressBar(ChallengeStore.progress, height = 6.dp) }
        else Txt(L("اقبل التحدي ←"), size = 13.sp, weight = FontWeight.Bold, color = t.accent)
    }
}

/** BadgeShareCard 360×450 @3x = 1080×1350, drawn on a Canvas (no emoji glyphs: icons). */
internal object BadgeCard {
    fun render(def: ChallengeDef, range: String): Bitmap {
        val W = 1080; val H = 1350; val k = 3f
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val g = Category.hikma.colors.map { it.argb }
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), g.toIntArray(), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null
        p.color = android.graphics.Color.argb(18, 255, 255, 255); c.drawCircle(W / 2f + 150 * k, H / 2f - 190 * k, 150 * k, p)
        p.color = android.graphics.Color.argb(13, 255, 255, 255); c.drawCircle(W / 2f - 140 * k, H / 2f + 200 * k, 110 * k, p)
        val rtl = Lang.rtl
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val white = android.graphics.Color.WHITE
        // top pill «تحدي الأسبوع» with flag icon
        run {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = white; textSize = 13 * k; typeface = bold }
            val txt = Emoji.strip(L("تحدي الأسبوع")); val tw = tp.measureText(txt); val iw = 15 * k; val bw = tw + iw + 30 * k; val bh = 27 * k
            val x0 = (W - bw) / 2; val y0 = 28 * k
            p.color = android.graphics.Color.argb(46, 255, 255, 255); c.drawRoundRect(RectF(x0, y0, x0 + bw, y0 + bh), bh / 2, bh / 2, p)
            val ix = if (rtl) x0 + bw - 12 * k - iw else x0 + 12 * k
            Ico.draw(c, "flag-checkered", white, ix, y0 + (bh - iw) / 2, iw)
            c.drawText(txt, if (rtl) x0 + 12 * k else x0 + 12 * k + iw + 6 * k, y0 + bh / 2 - (tp.descent() + tp.ascent()) / 2, tp)
        }
        val inner = (W - 56 * k).toInt()
        fun lay(text: CharSequence, size: Float, tf: Typeface, alpha: Int = 255): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = white; this.alpha = alpha; textSize = size; typeface = tf }
            return StaticLayout.Builder.obtain(text, 0, text.length, tp, inner).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(4 * k, 1f).build()
        }
        val font = AppFont.current
        val medal = 96 * k
        val l1 = lay(Emoji.spannable(L("🏅 وسام"), 15 * k, true), 15 * k, bold, 230)
        val l2 = lay(L("أنجزت تحدي الأسبوع:"), 20 * k * font.scale, font.typeface(false))
        var ts = 28 * k * font.scale; var l3 = lay(def.title, ts, font.typeface(true))
        while (l3.lineCount > 3 && ts > 16 * k) { ts *= 0.9f; l3 = lay(def.title, ts, font.typeface(true)) }
        val l4 = lay(range, 12 * k, Typeface.DEFAULT, 191)
        val gap = 16 * k
        val total = medal + gap + l1.height + gap + l2.height + gap + l3.height + gap + l4.height
        var y = (H - total) / 2
        // medal disc
        val cx = W / 2f; val cy = y + medal / 2
        p.color = android.graphics.Color.argb(64, 0, 0, 0); c.drawCircle(cx, cy + 4 * k, medal / 2, p)
        p.color = android.graphics.Color.WHITE; p.shader = LinearGradient(0f, y, 0f, y + medal, android.graphics.Color.rgb(255, 214, 10), android.graphics.Color.rgb(255, 149, 0), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, medal / 2, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3 * k; p.color = android.graphics.Color.argb(178, 255, 255, 255); c.drawCircle(cx, cy, medal / 2 - 1.5f * k, p); p.style = Paint.Style.FILL
        val e = trkEmojiIcon(def.emoji)
        Ico.draw(c, e?.icon ?: "medal", white, cx - 22 * k, cy - 22 * k, 44 * k)
        y += medal + gap
        for (l in listOf(l1, l2, l3, l4)) { c.save(); c.translate(28 * k, y); l.draw(c); c.restore(); y += l.height + gap }
        // footer (v4.6: the Telegram download line) + «تطوير السالمي» in the top-left corner
        ShareBrand.drawFooter(c, W, H, k)
        ShareBrand.drawDeveloper(c, W, k)
        return b
    }
}
