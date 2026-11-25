package com.alsalmi.tafaul

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

// v5.3 beta (vc53) — المسبحة: every scene downloaded in the background on Wi-Fi (resumable, one at a time) and usable offline;
// two scenes bundled in the app; a scene picker; «توفير البيانات» (lite files, no downloads on mobile data); a daily goal with a
// streak; a share card.

/** Scenes shipped inside the app (work on first launch with no internet). */
object TsbBundled {
    class B(val id: String, val ar: String, val en: String, val video: Int, val poster: Int, val sound: Int, val videoPath: String, val posterPath: String, val soundPath: String)
    val all: List<B> by lazy {
        listOf(
            B("storm_sea", "بحر عاصف", "Stormy sea", R.raw.tsb_fallback, R.raw.tsb_fallback_poster, R.raw.tsb_amb, "bg/storm_sea.mp4", "bg/storm_sea.jpg", "snd/storm.m4a"),
            B("moon_sea", "بحر مقمر", "Moonlit sea", R.raw.tsb_moon, R.raw.tsb_moon_poster, R.raw.tsb_moon_amb, "bg/moon_sea.mp4", "bg/moon_sea.jpg", "snd/sea_calm.m4a"),
        )
    }
    fun of(id: String) = all.firstOrNull { it.id == id }
    /** The bundled scenes as manifest entries (same server URLs, so a later download of the same file is recognised). */
    fun bgs(): List<TsbMedia.Bg> {
        val base = TsbMedia.manifestUrl
        return all.map { TsbMedia.Bg(it.id, TsbMedia.resolve(base, it.videoPath), TsbMedia.resolve(base, it.posterPath), TsbMedia.resolve(base, it.soundPath), emptyList(), mapOf("ar" to it.ar, "en" to it.en)) }
    }
}

object TsbNet {
    /** Tests: force the network type (true = Wi-Fi / unmetered, false = mobile data); null = ask the system. */
    var testUnmetered: Boolean? = null
    fun unmetered(ctx: Context): Boolean {
        testUnmetered?.let { return it }
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }.getOrDefault(false)
    }
    /** «توفير البيانات» (default off). */
    var dataSaver: Boolean
        get() = Prefs.bool("tsb.datasaver")
        set(v) { Prefs.setBool("tsb.datasaver", v) }
    /** Automatic downloads (the scene picked for this entry, posters): any network, except mobile data when the data saver is on. */
    fun autoAllowed(ctx: Context) = Backend.networkEnabled && (!dataSaver || unmetered(ctx))
    /** The background download of every scene: Wi-Fi (unmetered) only. */
    fun prefetchAllowed(ctx: Context) = Backend.networkEnabled && unmetered(ctx)
}

/** The scene picked by hand ("" = automatic: random / occasion, as before). */
object TsbChoice {
    var picked: String
        get() = Prefs.str("tsb.scene") ?: ""
        set(v) { Prefs.setStr("tsb.scene", v) }
    /** The video to download for a scene: the lite one when the data saver is on and the manifest offers it. */
    fun videoUrl(b: TsbMedia.Bg, dataSaver: Boolean) = if (dataSaver && b.lite != null) b.lite else b.video

    /** What to show on entry (only scenes playable offline) and what to fetch (the wanted scene, if it isn't on the phone yet).
     *  Pure (tests): [ready] says whether a scene can play offline. */
    class Pick(val now: TsbMedia.Bg?, val want: TsbMedia.Bg?, val occasion: String?)
    fun choose(list: List<TsbMedia.Bg>, occasions: List<String>, last: String?, picked: String, ready: (TsbMedia.Bg) -> Boolean): Pick {
        val p = list.firstOrNull { it.id == picked && picked.isNotEmpty() }
        val (pool, occId) = TsbMedia.pool(list, occasions)
        val auto: () -> TsbMedia.Bg? = {
            pool.filter { it.id != last && ready(it) }.randomOrNull()
                ?: (if (occId != null) TsbMedia.pool(list, emptyList()).first.filter { it.id != last && ready(it) }.randomOrNull() else null)
                ?: list.filter { ready(it) }.randomOrNull()
        }
        if (p != null) return if (ready(p)) Pick(p, null, null) else Pick(auto(), p, null)
        val want = TsbMedia.pick(pool, last)
        return if (want != null && ready(want)) Pick(want, null, occId) else Pick(auto(), want, occId)
    }
}

/** Background download of every scene in the manifest (video + poster + sound): Wi-Fi only, one file at a time, resumable,
 *  skipping what is already on the phone; the active occasion's scenes first. */
object TsbPrefetch {
    @Volatile var running = false
    /** Pure (tests): the URLs still to download, in order. [has] = the file is on the phone. Bundled scenes are skipped. */
    fun queue(list: List<TsbMedia.Bg>, occasions: List<String>, dataSaver: Boolean, has: (String) -> Boolean, bundled: (String) -> Boolean = { TsbBundled.of(it) != null }): List<String> {
        val first = TsbMedia.pool(list, occasions).first
        val general = list.filter { it.occ.isEmpty() }
        val order = (first + general + list).distinctBy { it.id }
        val out = LinkedHashSet<String>()
        for (b in order) {
            if (bundled(b.id)) continue
            val playable = has(b.video) || (b.lite != null && has(b.lite))
            if (!playable) out.add(TsbChoice.videoUrl(b, dataSaver)!!)
            b.poster?.let { if (!has(it)) out.add(it) }
            b.sound?.let { if (!has(it)) out.add(it) }
        }
        return out.toList()
    }
    /** Start (or continue) the background download; returns at once. */
    fun kick(ctx: Context) {
        val app = ctx.applicationContext
        if (running || !TsbNet.prefetchAllowed(app)) return
        running = true
        Backend.io {
            try {
                var list = TsbMedia.cached()
                if (list.isEmpty()) list = TsbBundled.bgs()
                val q = queue(list, TsbMedia.currentOccasions(), TsbNet.dataSaver, { TsbMedia.has(it) })
                for (u in q) {
                    if (!TsbNet.prefetchAllowed(app)) break
                    if (TsbMedia.busy(u)) continue
                    runCatching { TsbMedia.download(u, keepGoing = { TsbNet.prefetchAllowed(app) }) }
                    Backend.main { TsbScenesUi.ver.intValue++ }
                }
            } finally { running = false }
        }
    }
    /** App foreground: refresh the manifest (≤ every 10 min, never blocking) and continue the Wi-Fi download. */
    fun onForeground(ctx: Context) {
        if (!Backend.networkEnabled) return
        val app = ctx.applicationContext
        runCatching { TsbMedia.refresh { kick(app) } }
    }
}

/** Download progress for the picker (scene id → 0…1). */
object TsbScenesUi {
    val ver = mutableIntStateOf(0)
    val progress = mutableStateMapOf<String, Float>()
    /** Download one scene now because the user tapped it (any network); [done] on the main thread with success. */
    fun downloadNow(b: TsbMedia.Bg, done: (Boolean) -> Unit) {
        if (progress.containsKey(b.id)) return
        val v = TsbChoice.videoUrl(b, TsbNet.dataSaver)!!
        progress[b.id] = 0f
        Backend.io {
            val ok = runCatching { TsbMedia.download(v, progress = { p -> Backend.main { if (progress.containsKey(b.id)) progress[b.id] = p } }) }.getOrNull() != null
            if (ok) { b.poster?.let { runCatching { TsbMedia.download(it) } }; b.sound?.let { runCatching { TsbMedia.download(it) } } }
            Backend.main { progress.remove(b.id); ver.intValue++; done(ok) }
        }
    }
}

/** Daily goal + streak (consecutive days the goal was met). Day = the phone's local date. */
object TsbGoal {
    val presets = listOf(33, 100, 300, 1000)
    var goal: Int
        get() = Prefs.int("tsb.goal").let { if (it > 0) it else 100 }
        set(v) {
            val g = v.coerceIn(1, 100000); Prefs.setInt("tsb.goal", g)
            // a lower goal that today's count already reaches counts as met today
            val s = state(); val t = today()
            if (s.day == t && s.count >= g && s.lastMet != t) save(met(s, t))
            CtTasbeeh.ver.intValue++
        }
    data class St(val day: String, val count: Int, val streak: Int, val lastMet: String, val best: Int = 0)
    fun today(): String = PDay.of(System.currentTimeMillis())
    fun yesterday(day: String): String = runCatching { LocalDate.parse(day).minusDays(1).toString() }.getOrDefault("")
    fun state() = St(Prefs.str("tsb.g.day") ?: "", Prefs.int("tsb.g.count"), Prefs.int("tsb.g.streak"), Prefs.str("tsb.g.met") ?: "", Prefs.int("tsb.g.best"))
    private fun save(s: St) { Prefs.setStr("tsb.g.day", s.day); Prefs.setInt("tsb.g.count", s.count); Prefs.setInt("tsb.g.streak", s.streak); Prefs.setStr("tsb.g.met", s.lastMet); Prefs.setInt("tsb.g.best", s.best) }
    private fun met(s: St, today: String): St {
        val streak = when (s.lastMet) { today -> s.streak; yesterday(today) -> s.streak + 1; else -> 1 }
        return s.copy(streak = streak, lastMet = today, best = max(s.best, streak))
    }
    /** Pure: [n] more taps today. */
    fun add(s0: St, today: String, goal: Int, n: Int = 1): St {
        var s = if (s0.day != today) s0.copy(day = today, count = 0) else s0
        val before = s.count
        s = s.copy(count = before + n)
        if (before < goal && s.count >= goal && s.lastMet != today) s = met(s, today)
        return s
    }
    /** Pure: the streak to show (it lapses after a whole day without reaching the goal). */
    fun streakShown(s: St, today: String) = if (s.lastMet == today || s.lastMet == yesterday(today)) s.streak else 0
    fun countToday(s: St, today: String) = if (s.day == today) s.count else 0
    fun tap() { save(add(state(), today(), goal)) }
    val todayCount get() = countToday(state(), today())
    val streak get() = streakShown(state(), today())
    val metToday get() = state().lastMet == today()
    /** «٥ أيام» — Arabic number agreement; other languages "{0} days" / "1 day". */
    fun daysText(n: Int): String = if (Lang.isArabic) {
        val w = when { n == 1 -> "يوم"; n == 2 -> "يومان"; n % 100 in 3..10 -> "أيام"; else -> "يومًا" }
        if (n == 1 || n == 2) w else "${Lang.num(n)} $w"
    } else if (Lang.current == AppLang.ru) "${Lang.num(n)} ${ruDays(n)}"   // v5.4 fix: 1 день · 2–4 дня · 5+ дней (21 день, 22 дня, 11–14 дней)
    else L("{0} أيام", Lang.num(n))
    fun ruDays(n: Int): String { val m10 = n % 10; val m100 = n % 100; return when { m10 == 1 && m100 != 11 -> "день"; m10 in 2..4 && m100 !in 12..14 -> "дня"; else -> "дней" } }
}

/** The share image (1080×1920): the scene's poster blurred, today's total, the streak, the dhikr, «تفاؤل» and t.me/tafaulapp. No personal data. */
object TsbShare {
    fun blur(src: Bitmap, w: Int, h: Int): Bitmap {
        // centre-crop to w:h, then down to a few dozen pixels and back up with filtering (a soft, cheap blur)
        val sr = src.width / src.height.toFloat(); val dr = w / h.toFloat()
        val (cw, ch) = if (sr > dr) ((src.height * dr).toInt() to src.height) else (src.width to (src.width / dr).toInt())
        val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, max(cw, 1), max(ch, 1))
        var b = Bitmap.createScaledBitmap(crop, 180, 320, true)
        b = Bitmap.createScaledBitmap(b, 45, 80, true)
        b = Bitmap.createScaledBitmap(b, 18, 32, true)
        b = Bitmap.createScaledBitmap(b, 90, 160, true)
        return Bitmap.createScaledBitmap(b, w, h, true)
    }
    fun render(ctx: Context, poster: Bitmap?, dhikr: String, today: Int, streak: Int, goal: Int): Bitmap {
        val W = 1080; val H = 1920
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = ACanvas(out)
        if (poster != null) c.drawBitmap(blur(poster, W, H), 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        else c.drawColor(android.graphics.Color.rgb(8, 14, 24))
        val shade = Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(0x88000000.toInt(), 0x33000000, 0x44000000, 0xBB000000.toInt()), floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), shade)
        val rtl = Lang.rtl
        val tajB = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.tajawal_bold) }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
        val tajM = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.tajawal_medium) }.getOrNull() ?: android.graphics.Typeface.DEFAULT
        val amiri = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.amiri) }.getOrNull() ?: tajM
        fun text(s: String, y: Float, size: Float, tf: android.graphics.Typeface, color: Int, maxW: Int = W - 160, shadow: Boolean = true): Float {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; if (shadow) setShadowLayer(18f, 0f, 4f, 0x88000000.toInt()) }
            val cs = runCatching { Emoji.spannable(s, size, dark = true) }.getOrDefault(s)
            val l = StaticLayout.Builder.obtain(cs, 0, cs.length, p, maxW).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.FIRSTSTRONG_RTL else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).setIncludePad(false).build()
            c.save(); c.translate((W - maxW) / 2f, y); l.draw(c); c.restore()
            return y + l.height
        }
        val white = android.graphics.Color.WHITE
        // app name
        var y = text(if (rtl) "تفاؤل" else "Tafaul", 150f, 76f, tajB, white)
        // dhikr
        y = text(dhikr, 430f, 112f, amiri, white)
        // progress ring + today's number
        val cx = W / 2f; val cy = 1010f; val r = 230f
        val ringBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14f; color = 0x33FFFFFF }
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
        c.drawCircle(cx, cy, r, disc); c.drawCircle(cx, cy, r - 18f, ringBg)
        val prog = (today.toFloat() / max(goal, 1)).coerceIn(0f, 1f)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14f; strokeCap = Paint.Cap.ROUND; color = if (prog >= 1f) 0xFFF6C27A.toInt() else 0xFFCCF2FA.toInt() }
        if (prog > 0f) c.drawArc(RectF(cx - r + 18f, cy - r + 18f, cx + r - 18f, cy + r - 18f), -90f, 360f * prog * (if (rtl) -1 else 1), false, ring)
        val num = Lang.num(today, grouping = true)
        val np = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tajB; textSize = if (num.length > 5) 120f else 150f; color = white; textAlign = Paint.Align.CENTER }
        val fm = np.fontMetrics
        c.drawText(num, cx, cy - (fm.ascent + fm.descent) / 2f - 20f, np)
        text(L("تسبيحة اليوم"), cy + 70f, 40f, tajM, 0xD9FFFFFF.toInt(), 420, shadow = false)
        // streak
        if (streak > 0) text("🔥 " + TsbGoal.daysText(streak), 1300f, 58f, tajB, white)
        text(L("الهدف اليومي") + ": " + Lang.num(goal), if (streak > 0) 1390f else 1320f, 40f, tajM, 0xCCFFFFFF.toInt())
        // footer
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        c.drawRoundRect(RectF(cx - 300f, 1660f, cx + 300f, 1770f), 55f, 55f, fp)
        text("t.me/tafaulapp", 1688f, 46f, tajB, white, 600, shadow = false)
        return out
    }
    fun share(ctx: Context, shown: TsbMedia.Shown?, sel: Int) {
        val poster = shown?.let { TsbMedia.posterBitmap(ctx, it) }
        val b = render(ctx, poster, CtTasbeeh.adhkar[sel], TsbGoal.todayCount, TsbGoal.streak, TsbGoal.goal)
        ShareHub.image(b, "t.me/tafaulapp")
    }
}

/* ------------------------------------------------------------------ UI */

/** The goal + streak line inside the totals capsule: «🔥 ٥ أيام · اليوم ٤٣ / ١٠٠» over a thin bar. */
@Composable
fun TsbGoalLine() {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val g = TsbGoal.goal; val n = TsbGoal.todayCount; val s = TsbGoal.streak
    val p = (n.toFloat() / g).coerceIn(0f, 1f)
    val done = n >= g
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val c = Color.White.copy(alpha = 0.84f)
            if (s > 0) {
                Txt("🔥 " + TsbGoal.daysText(s), color = c, size = 13.5.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(11.dp).background(c.copy(alpha = 0.45f)))   // v5.4: not «·» (reads as «٠»)
            }
            Text(L("اليوم"), color = c, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, fontFamily = Fonts.ui, maxLines = 1)
            Text("\u200E${Lang.num(n)} / ${Lang.num(g)}", color = c, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.ui, maxLines = 1)
            if (done) Text("✓", color = Color(0xFFF6C27A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.width(150.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(p).clip(RoundedCornerShape(2.dp)).background(if (done) Color(0xFFF6C27A) else Color(0xFFCCF2FA)))
        }
    }
}

/** Options-sheet block: the daily goal (33 / 100 / 300 / 1000 / custom). */
@Composable
fun TsbGoalOptions() {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val g = TsbGoal.goal
    var custom by remember { mutableStateOf(false) }
    var txt by remember { mutableStateOf(if (g in TsbGoal.presets) "" else "$g") }
    Txt(L("الهدف اليومي"), size = 15.sp, weight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (v in TsbGoal.presets) Chip(Lang.num(v), g == v && !custom, Modifier.weight(1f)) { custom = false; TsbGoal.goal = v }
        Chip(L("مخصص"), custom || g !in TsbGoal.presets, Modifier.weight(1.3f)) { custom = true }
    }
    if (custom || g !in TsbGoal.presets) {
        Spacer(Modifier.height(6.dp))
        TField(txt, { s -> txt = s.filter { it.isDigit() || it in '\u0660'..'\u0669' }.take(5); Lang.latinDigits(txt).toIntOrNull()?.takeIf { it > 0 }?.let { TsbGoal.goal = it } }, L("العدد"), Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(4.dp))
    val s = TsbGoal.streak
    Txt(if (s > 0) "🔥 " + TsbGoal.daysText(s) + " · " + L("أفضل سلسلة") + " " + Lang.num(max(TsbGoal.state().best, s)) else L("حقق هدفك اليوم لتبدأ سلسلة الأيام"), size = 12.sp, color = tt().fg.copy(alpha = 0.65f))
}

@Composable
private fun Chip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0xFFFAA85C).copy(alpha = 0.85f) else tt().fg.copy(alpha = 0.08f)).clickable { onClick() },
        contentAlignment = Alignment.Center) {
        Text(label, color = if (on) Color.Black else tt().fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.ui, maxLines = 1)
    }
}

/** The scene picker: «تلقائي» + a grid of posters with names; a download badge on scenes not on the phone yet. */
@Composable
fun ColumnScope.TsbScenePicker(current: String?, onPick: (TsbMedia.Bg?) -> Unit) {
    Prefs.watch(); TsbScenesUi.ver.intValue
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(TsbMedia.list()) }
    LaunchedEffect(Unit) {
        TsbMedia.refresh { fresh -> if (fresh.isNotEmpty()) list = fresh; if (TsbNet.autoAllowed(ctx)) fresh.forEach { b -> b.poster?.let { u -> if (!TsbMedia.has(u)) TsbMedia.fetch(u) { TsbScenesUi.ver.intValue++ } } }; TsbPrefetch.kick(ctx) }
    }
    val picked = TsbChoice.picked
    val total = list.size; val have = list.count { TsbMedia.ready(it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(L("المشاهد"), Modifier.weight(1f), size = 20.sp, weight = FontWeight.Bold)
        Txt("\u200E${Lang.num(have)} / ${Lang.num(total)}", size = 13.sp, color = tt().fg.copy(alpha = 0.6f))
    }
    Txt(if (have >= total) L("كل المشاهد محفوظة وتشتغل بدون نت") else L("تنزل باقي المشاهد تلقائياً على الواي فاي، وتشتغل بعدها بدون نت"), size = 12.sp, color = tt().fg.copy(alpha = 0.65f))
    Spacer(Modifier.height(10.dp))
    val tiles: List<TsbMedia.Bg?> = listOf<TsbMedia.Bg?>(null) + list
    Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
        tiles.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (b in row) Box(Modifier.weight(1f)) { SceneTile(b, if (b == null) picked.isEmpty() else picked == b.id, b != null && b.id == current) { onPick(b) } }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(tt().fg.copy(alpha = 0.06f)).clickable { TsbNet.dataSaver = !TsbNet.dataSaver }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(L("توفير البيانات"), size = 15.sp, weight = FontWeight.SemiBold)
            Txt(L("لا تنزيل على بيانات الجوال، وملفات أخف"), size = 12.sp, color = tt().fg.copy(alpha = 0.6f))
        }
        androidx.compose.material3.Switch(TsbNet.dataSaver, { TsbNet.dataSaver = it })
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SceneTile(b: TsbMedia.Bg?, selected: Boolean, onScreen: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    TsbScenesUi.ver.intValue
    val prog = b?.let { TsbScenesUi.progress[it.id] }
    val ready = b == null || TsbMedia.ready(b)
    val img = remember(b?.id, TsbScenesUi.ver.intValue) {
        runCatching {
            if (b == null) null
            else {
                val p = b.poster?.takeIf { TsbMedia.has(it) }?.let { android.graphics.BitmapFactory.decodeFile(TsbMedia.local(it).path) }
                    ?: TsbBundled.of(b.id)?.let { bu -> ctx.resources.openRawResource(bu.poster).use { android.graphics.BitmapFactory.decodeStream(it) } }
                p?.let { Bitmap.createScaledBitmap(it, 180, 320, true).asImageBitmap() }
            }
        }.getOrNull()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1C2A3A), Color(0xFF0B1118))))
            .border(if (selected) 2.5.dp else 0.dp, if (selected) Color(0xFFFAA85C) else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable { onClick() }, contentAlignment = Alignment.Center) {
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (ready) 1f else 0.55f)
            if (b == null) PIcon("shuffle", Color.White, 30.dp)
            if (b != null && !ready) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    if (prog != null) androidx.compose.material3.CircularProgressIndicator(progress = { max(prog, 0.04f) }, modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else PIcon("download-simple", Color.White, 15.dp)
                }
            }
            if (onScreen) Box(Modifier.align(Alignment.BottomCenter).padding(6.dp).size(6.dp).clip(CircleShape).background(Color.White))
        }
        Spacer(Modifier.height(5.dp))
        Text(if (b == null) L("تلقائي") else b.title, color = tt().fg, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontFamily = Fonts.ui,
            maxLines = 1, textAlign = TextAlign.Center)
    }
}


/** v5.3 (vc53): entry. Shows at once a scene that plays offline (the picked one, else random / occasion, never the last one; the bundled
 *  scenes when nothing is downloaded), then refreshes the manifest in the background (never blocking), fetches the wanted scene if it isn't
 *  on the phone (any network, except mobile data with the data saver on) and continues the Wi-Fi download of every scene. */
fun tsbStart(ctx: Context, current: () -> TsbMedia.Shown?, show: (TsbMedia.Shown) -> Unit) {
    val app = ctx.applicationContext
    val last = Prefs.str("tsb.lastbg")
    val pk = TsbChoice.choose(TsbMedia.list(), TsbMedia.currentOccasions(), last, TsbChoice.picked) { TsbMedia.ready(it) }
    show(pk.now?.let { TsbMedia.shown(it) } ?: TsbMedia.fallback)
    TsbMedia.refresh { fresh0 ->
        val fresh = fresh0.ifEmpty { TsbBundled.bgs() }
        val cur = current()
        val p2 = TsbChoice.choose(fresh, TsbMedia.currentOccasions(), last, TsbChoice.picked) { TsbMedia.ready(it) }
        val target = p2.want?.takeIf { it.id != cur?.id }
        if (target != null && TsbNet.autoAllowed(app)) {
            TsbMedia.fetch(TsbChoice.videoUrl(target, TsbNet.dataSaver)!!) { f ->
                if (f != null && current() === cur) {
                    val go = { show(TsbMedia.shown(target)) }
                    if (target.poster != null) TsbMedia.fetch(target.poster) { go() } else go()
                }
            }
            target.sound?.let { u -> TsbMedia.fetch(u) { f -> if (f != null && current()?.id == target.id) TsbAudio.ambient(app, f, false) } }
        }
        current()?.let { s ->
            if (s.sound == null && s.rawSound == 0 && !s.fallback && TsbNet.autoAllowed(app))
                fresh.firstOrNull { it.id == s.id }?.sound?.let { u -> TsbMedia.fetch(u) { f -> if (f != null && current()?.id == s.id) TsbAudio.ambient(app, f, false) } }
        }
        TsbPrefetch.kick(app)
    }
}

/** v5.3: the picker's choice. null = automatic. */
fun tsbPick(ctx: Context, b: TsbMedia.Bg?, current: () -> TsbMedia.Shown?, show: (TsbMedia.Shown) -> Unit) {
    if (b == null) {
        TsbChoice.picked = ""
        val pk = TsbChoice.choose(TsbMedia.list(), TsbMedia.currentOccasions(), current()?.id, "") { TsbMedia.ready(it) }
        pk.now?.let { if (it.id != current()?.id) show(TsbMedia.shown(it)) }
        Sheets.close(); return
    }
    TsbChoice.picked = b.id
    if (TsbMedia.ready(b)) { if (b.id != current()?.id) show(TsbMedia.shown(b)); Sheets.close(); return }
    TsbScenesUi.downloadNow(b) { ok -> if (ok && TsbChoice.picked == b.id) show(TsbMedia.shown(b)) }
}
