package com.alsalmi.tafaul

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.*

// v5.0 beta (vc50) — المسبحة redesign: moving backgrounds from the server (cached), beads on a string, sounds.
// Server: <Backend.base>/tasbih/manifest.json  {"version":1,"backgrounds":[{"id","video","poster","sound"}],"tap","complete"}
// (paths may be relative to the manifest URL). New backgrounds are added on the server, no app update.

object TsbMedia {
    val manifestUrl get() = Backend.base + "/tasbih/v2/manifest.json"
    /** v5.3 (vc53): + names (scene picker), optional lighter "video_lite" (data saver). */
    class Bg(val id: String, val video: String, val poster: String?, val sound: String?, val occ: List<String> = emptyList(),
             val name: Map<String, String> = emptyMap(), val lite: String? = null) {
        val title: String get() = name[Lang.current.code] ?: (if (Lang.isArabic) name["ar"] else name["en"]) ?: name["ar"] ?: name["en"] ?: id
    }
    /** A background as shown: local files, or raw resources of a scene bundled in the app (vc53: storm_sea, moon_sea). */
    class Shown(val id: String, val video: File?, val poster: File?, val sound: File?, val fallback: Boolean,
                val rawVideo: Int = 0, val rawPoster: Int = 0, val rawSound: Int = 0)
    const val FALLBACK_ID = "storm_sea"
    val dir: File get() = File(App.ctx.filesDir, "tasbih").also { it.mkdirs() }
    private val mfile get() = File(dir, "manifest.json")
    @Volatile private var refreshedAt = 0L
    private val inFlight = HashSet<String>()

    fun resolve(base: String, p: String): String = runCatching { URL(URL(base), p).toString() }.getOrDefault(p)
    fun parse(json: String, base: String = manifestUrl): List<Bg> = runCatching {
        val a = JSONObject(json).optJSONArray("backgrounds") ?: return emptyList()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id"); val v = o.optString("video")
            if (id.isEmpty() || v.isEmpty() || o.optBoolean("disabled")) null
            else Bg(id, resolve(base, v), o.optString("poster").takeIf { it.isNotEmpty() }?.let { resolve(base, it) }, o.optString("sound").takeIf { it.isNotEmpty() }?.let { resolve(base, it) },
                occOf(o), nameOf(o), o.optString("video_lite").takeIf { it.isNotEmpty() }?.let { resolve(base, it) })
        }
    }.getOrDefault(emptyList())

    private fun nameOf(o: JSONObject): Map<String, String> {
        val n = o.opt("name")
        return when (n) {
            is JSONObject -> n.keys().asSequence().mapNotNull { k -> n.optString(k).takeIf { it.isNotEmpty() }?.let { k to it } }.toMap()
            is String -> if (n.isNotEmpty()) mapOf("ar" to n) else emptyMap()
            else -> emptyMap()
        }
    }
    // v5.2 (vc52): occasion backgrounds. Entry field "occasion": "friday" or ["eid-fitr","eid-adha"]; untagged = the general pool.
    private fun occOf(o: JSONObject): List<String> {
        val raw = o.opt("occasion") ?: o.opt("occasions")
        val l = when (raw) {
            is String -> listOf(raw)
            is org.json.JSONArray -> (0 until raw.length()).mapNotNull { raw.opt(it) as? String }
            else -> emptyList()
        }
        return l.map { norm(it) }.filter { it.isNotEmpty() }
    }
    private val occAliases = mapOf("flag.ramadan_theme" to "ramadan", "ramadan_theme" to "ramadan")
    fun norm(s: String): String { val k = s.trim().lowercase(); return occAliases[k] ?: k }
    /** Manifest top-level "occasion_override" (forces an occasion); "" or missing = none. */
    fun overrideOf(json: String?): String? = runCatching { json?.let { JSONObject(it).optString("occasion_override") }?.let { norm(it) }?.takeIf { it.isNotEmpty() } }.getOrNull()
    fun cachedOverride(): String? = runCatching { if (mfile.exists()) overrideOf(mfile.readText()) else null }.getOrNull()
    /** Active occasions, strongest first: manifest override → dashboard flags tasbih_occasion_<id> (on) → the theme in effect → friday. */
    fun occasions(override: String?, flags: Map<String, Boolean>, theme: String?, cal: java.util.Calendar = java.util.Calendar.getInstance()): List<String> {
        val c = ArrayList<String>()
        fun add(s: String?) { if (s != null) { val n = norm(s); if (n.isNotEmpty() && n !in c) c.add(n) } }
        add(override)
        for (k in flags.keys.sorted()) if (flags[k] == true && k.startsWith("tasbih_occasion_")) add(k.removePrefix("tasbih_occasion_"))
        add(theme)
        if (cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY) add("friday")
        return c
    }
    /** Backgrounds tagged with the first active occasion that has any; else the untagged ones (no tags anywhere → all, as vc51). */
    fun pool(list: List<Bg>, occasions: List<String>): Pair<List<Bg>, String?> {
        for (o in occasions) { val p = list.filter { o in it.occ }; if (p.isNotEmpty()) return p to o }
        val g = list.filter { it.occ.isEmpty() }
        return (g.ifEmpty { list }) to null
    }
    fun currentOccasions(): List<String> = occasions(cachedOverride(), runCatching { Remote.config.value.flags }.getOrDefault(emptyMap()), runCatching { ThemeStore.active?.id }.getOrNull())
    fun cached(): List<Bg> = runCatching { if (mfile.exists()) parse(mfile.readText()) else emptyList() }.getOrDefault(emptyList())
    /** v5.3: the scenes to choose from — the cached manifest, or (first launch, never online) the scenes bundled in the app. */
    fun list(): List<Bg> = cached().ifEmpty { TsbBundled.bgs() }
    fun local(url: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
        val ext = url.substringAfterLast('/').substringAfterLast('.', "bin").take(5).filter { it.isLetterOrDigit() }
        return File(dir, "$h.$ext")
    }
    fun has(url: String?) = url != null && local(url).let { it.exists() && it.length() > 0 }
    /** v5.3: playable offline = the full or the lite file is on the phone, or the scene is bundled in the app. */
    fun ready(b: Bg) = has(b.video) || has(b.lite) || TsbBundled.of(b.id) != null
    /** Downloaded (not only bundled). */
    fun downloaded(b: Bg) = has(b.video) || has(b.lite)
    fun shown(b: Bg): Shown {
        val bu = TsbBundled.of(b.id)
        val v = when { has(b.video) -> local(b.video); has(b.lite) -> local(b.lite!!); else -> null }
        val p = b.poster?.takeIf { has(it) }?.let { local(it) }
        val s = b.sound?.takeIf { has(it) }?.let { local(it) }
        return if (v == null && bu != null) Shown(b.id, null, p, s, false, bu.video, bu.poster, bu.sound)
        else Shown(b.id, v, p, s, false, 0, if (p == null) bu?.poster ?: 0 else 0, if (s == null) bu?.sound ?: 0 else 0)
    }
    val fallback get() = Shown(FALLBACK_ID, null, null, null, true)

    /** Random, never the one shown last time. */
    fun pick(list: List<Bg>, last: String?): Bg? {
        if (list.isEmpty()) return null
        val pool = list.filter { it.id != last }.ifEmpty { list }
        return pool.random()
    }

    /** Download a file to the cache on the network pool; [done] runs on the main thread with the file or null. */
    fun fetch(url: String, done: (File?) -> Unit = {}) {
        val f = local(url)
        if (f.exists() && f.length() > 0) { done(f); return }
        if (!Backend.networkEnabled) { done(null); return }
        synchronized(inFlight) { if (!inFlight.add(url)) { return } }
        Backend.io {
            val ok = try { download(url) } catch (_: Throwable) { null }
            synchronized(inFlight) { inFlight.remove(url) }
            Backend.main { done(ok) }
        }
    }
    /** The poster of a shown scene (downloaded file, or the bundled one). */
    fun posterBitmap(ctx: Context, shown: Shown): android.graphics.Bitmap? = runCatching {
        if (shown.poster != null) BitmapFactory.decodeFile(shown.poster.path)
        else if (shown.rawPoster != 0) ctx.resources.openRawResource(shown.rawPoster).use { BitmapFactory.decodeStream(it) }
        else if (shown.fallback || shown.video == null) ctx.resources.openRawResource(R.raw.tsb_fallback_poster).use { BitmapFactory.decodeStream(it) }
        else null
    }.getOrNull()
    fun busy(url: String) = synchronized(inFlight) { url in inFlight }
    /** v5.3: blocking, resumable download (a ".part" file continues with an HTTP Range request). [progress] gets 0…1.
     *  [keepGoing] is asked between chunks (the Wi-Fi-only prefetch stops when the phone leaves Wi-Fi). */
    fun download(url: String, progress: (Float) -> Unit = {}, keepGoing: () -> Boolean = { true }): File? {
        val f = local(url)
        if (f.exists() && f.length() > 0) return f
        if (!Backend.networkEnabled) return null
        val tmp = File(dir, f.name + ".part")
        val have = if (tmp.exists()) tmp.length() else 0L
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 20000; c.useCaches = false
        if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
        try {
            val code = c.responseCode
            if (code == 416) { if (have > 0 && tmp.renameTo(f)) return f; tmp.delete(); return null }
            if (code != 200 && code != 206) return null
            val append = code == 206 && have > 0
            val total = (if (append) have else 0L) + c.contentLengthLong.coerceAtLeast(0L)
            var got = if (append) have else 0L
            c.inputStream.use { inp ->
                java.io.FileOutputStream(tmp, append).use { out ->
                    val buf = ByteArray(32768)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); got += n
                        if (total > 0) progress((got.toFloat() / total).coerceIn(0f, 1f))
                        if (!keepGoing()) return null
                    }
                }
            }
            if (total > 0 && got < total) return null
            return if (tmp.length() > 0 && tmp.renameTo(f)) f else null
        } finally { c.disconnect() }
    }
    /** Fresh manifest (at most every 10 min); [done] gets the list on the main thread. */
    fun refresh(done: (List<Bg>) -> Unit) {
        if (!Backend.networkEnabled || System.currentTimeMillis() - refreshedAt < 600_000) { done(cached()); return }
        Backend.io {
            var list = cached()
            try {
                val c = URL(manifestUrl + "?v=" + (System.currentTimeMillis() / 600_000)).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 10000
                if (c.responseCode == 200) {
                    val body = c.inputStream.bufferedReader().readText()
                    val fresh = parse(body)
                    if (fresh.isNotEmpty()) { File(dir, "manifest.tmp").apply { writeText(body); renameTo(mfile) }; list = fresh; refreshedAt = System.currentTimeMillis() }
                }
                c.disconnect()
            } catch (_: Throwable) {}
            Backend.main { done(list) }
        }
    }
}

object TsbAudio {
    var muted: Boolean
        get() = Prefs.bool("tsb.muted")
        set(v) { Prefs.setBool("tsb.muted", v); if (v) pauseAmbient() else resumeAmbient() }
    private var pool: SoundPool? = null
    private var tapId = 0; private var doneId = 0
    private var tickIds = IntArray(0); private var tickN = 0
    private var amb: MediaPlayer? = null
    private var ambKey: String? = null
    private var active = false
    fun init(ctx: Context) {
        if (pool != null) return
        runCatching {
            pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also {
                // v5.1: soft glass ticks (3 variants) and a soft cue; the old click / done sound if they are missing
                fun raw(n: String) = ctx.resources.getIdentifier(n, "raw", ctx.packageName)
                tickIds = listOf("tsb_tick1", "tsb_tick2", "tsb_tick3").map { n -> raw(n) }.filter { r -> r != 0 }.map { r -> it.load(ctx, r, 1) }.toIntArray()
                tapId = it.load(ctx, R.raw.tsb_tap, 1)
                doneId = raw("tsb_cue").takeIf { r -> r != 0 }?.let { r -> it.load(ctx, r, 1) } ?: it.load(ctx, R.raw.tsb_complete, 1)
            }
        }
    }
    fun tap() { if (!muted) runCatching { val id = if (tickIds.isNotEmpty()) tickIds[tickN++ % tickIds.size] else tapId; pool?.play(id, 0.7f, 0.7f, 1, 0, 0.96f + (0..8).random() / 100f) } }
    fun complete() { if (!muted) runCatching { pool?.play(doneId, 1f, 1f, 2, 0, 1f) } }
    /** Loop the ambient sound of the background on screen (file, or the bundled one when [file] is null and [bundled]). */
    fun ambient(ctx: Context, file: File?, bundled: Boolean, raw: Int = 0) {
        val key = file?.path ?: if (raw != 0) "raw$raw" else if (bundled) "raw" else null
        if (key == ambKey && amb != null) { if (active && !muted) runCatching { amb?.start() }; return }
        stopAmbient(); ambKey = key; active = true
        if (key == null) return
        runCatching {
            val mp = if (file != null) MediaPlayer().apply { setDataSource(file.path); prepare() } else MediaPlayer.create(ctx, raw.takeIf { it != 0 } ?: R.raw.tsb_amb)
            mp.isLooping = true
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setVolume(0f, 0f)
            amb = mp
            if (!muted) { mp.start(); fadeIn(mp) }
        }
    }
    private fun fadeIn(mp: MediaPlayer, step: Int = 0) {
        if (amb !== mp) return
        val v = (step / 20f).coerceAtMost(1f) * 0.26f
        runCatching { mp.setVolume(v, v) }
        if (step < 20) Backend.mainDelayed(60) { fadeIn(mp, step + 1) }
    }
    fun pauseAmbient() { runCatching { amb?.takeIf { it.isPlaying }?.pause() } }
    fun resumeAmbient() { if (active && !muted) runCatching { amb?.let { it.start(); fadeIn(it) } } }
    fun stopAmbient() { runCatching { amb?.release() }; amb = null; ambKey = null }
    fun leave() { active = false; stopAmbient() }
}

/** Looping, muted, centre-cropped video on a TextureView; pauses with the lifecycle. */
private class TsbPlayer(val ctx: Context, val shown: TsbMedia.Shown, val onFirstFrame: () -> Unit) : TextureView.SurfaceTextureListener {
    var view: TextureView? = null
    private var mp: MediaPlayer? = null
    private var surface: Surface? = null
    private var vw = 0; private var vh = 0
    var paused = false
    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st)
        runCatching {
            val p = MediaPlayer()
            if (shown.video != null) p.setDataSource(shown.video.path)
            else ctx.resources.openRawResourceFd(shown.rawVideo.takeIf { it != 0 } ?: R.raw.tsb_fallback).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setSurface(surface); p.isLooping = true; p.setVolume(0f, 0f)
            p.setOnVideoSizeChangedListener { _, a, b -> vw = a; vh = b; crop() }
            p.setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame(); false }
            p.setOnPreparedListener { if (!paused) it.start() }
            p.prepareAsync(); mp = p
        }
    }
    fun crop() {
        val v = view ?: return
        if (vw == 0 || vh == 0 || v.width == 0 || v.height == 0) return
        val s = max(v.width / vw.toFloat(), v.height / vh.toFloat())
        val m = Matrix(); m.setScale(vw * s / v.width, vh * s / v.height, v.width / 2f, v.height / 2f); v.setTransform(m)
    }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { crop() }
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { release(); return true }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    fun pause() { paused = true; runCatching { mp?.takeIf { it.isPlaying }?.pause() } }
    fun resume() { paused = false; runCatching { mp?.start() } }
    fun release() { runCatching { mp?.release() }; mp = null; runCatching { surface?.release() }; surface = null }
}

object TsbUi {
    /** Tests: draw no background (the UI over a transparent window, for compositing over the real video). */
    var testNoBackground = false
    /** Tests: poster only (Robolectric cannot draw a TextureView). */
    var testPosterOnly = false
    /** Tests: the screen's own tap action. */
    var tapHook: (() -> Unit)? = null
    /** Tests (vc52): fake system-bar insets in dp (top, bottom), as on a phone; null = the real insets. */
    var testInsetsDp: Pair<Int, Int>? = null
    val translit = listOf("Subḥān Allāh", "Al-ḥamdu lillāh", "Allāhu Akbar", "Lā ilāha illā Allāh", "Astaghfiru Allāh")
}

@Composable
internal fun TsbBackground(shown: TsbMedia.Shown) {
    val ctx = LocalContext.current
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var playing by remember(shown.id, shown.video) { mutableStateOf(false) }
    val vAlpha = remember(shown.id, shown.video) { Animatable(0f) }
    LaunchedEffect(playing) { if (playing) vAlpha.animateTo(1f, tween(700)) }
    val poster = remember(shown.poster, shown.fallback, shown.rawPoster) {
        runCatching {
            TsbMedia.posterBitmap(ctx, shown)?.asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF05040C))) {
        if (poster != null) Image(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        val player = remember(shown.id, shown.video) { TsbPlayer(ctx, shown) { Backend.main { playing = true } } }
        DisposableEffect(player, owner) {
            val obs = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_PAUSE -> { player.pause(); TsbAudio.pauseAmbient() }
                    Lifecycle.Event.ON_RESUME -> { player.resume(); TsbAudio.resumeAmbient() }
                    else -> {}
                }
            }
            owner.lifecycle.addObserver(obs)
            onDispose { owner.lifecycle.removeObserver(obs); player.release() }
        }
        if (!TsbUi.testPosterOnly) AndroidView({ c -> TextureView(c).also { it.surfaceTextureListener = player; it.isOpaque = false; player.view = it; it.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> player.crop() } } },
            Modifier.fillMaxSize().alpha(vAlpha.value))
    }
}

/** Beads on a hanging, gently waving string; [phase] grows by 1 per tap (animated). */
@Composable
fun TsbBeads(phase: Float, markerBase: Float, target: Int, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val n = 140
        val xs = FloatArray(n + 1); val ys = FloatArray(n + 1); val ls = FloatArray(n + 1)
        val top = h * 0.18f; val sag = h * 0.52f; val wave = h * 0.06f
        for (i in 0..n) {
            val u = i / n.toFloat()
            val x = -0.1f * w + u * 1.2f * w
            val q = (x / w) * 2f - 1f
            xs[i] = x; ys[i] = top + sag * (1f - q * q) + wave * sin(u * PI.toFloat() * 3f)
            if (i > 0) ls[i] = ls[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        }
        val total = ls[n]
        fun at(s: Float): Offset {
            var lo = 0; var hi = n
            while (hi - lo > 1) { val m = (lo + hi) / 2; if (ls[m] < s) lo = m else hi = m }
            val f = ((s - ls[lo]) / max(ls[hi] - ls[lo], 0.001f)).coerceIn(0f, 1f)
            return Offset(xs[lo] + (xs[hi] - xs[lo]) * f, ys[lo] + (ys[hi] - ys[lo]) * f)
        }
        val path = Path().apply { moveTo(xs[0], ys[0]); for (i in 1..n) lineTo(xs[i], ys[i]) }
        drawPath(path, Color.White.copy(alpha = 0.18f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, Color(0xFFE9D9B8).copy(alpha = 0.75f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
        val r = min(w * 0.052f, h * 0.15f)
        val gap = r * 2.18f
        val lc = total / 2f
        val base = floor(phase).toInt()
        val count = (total / gap).toInt() / 2 + 3
        for (k in (base - count)..(base + count)) {
            val s = lc + (k - phase) * gap
            if (s < -r || s > total + r) continue
            val p = at(s.coerceIn(0f, total))
            val near = exp(-((s - lc) / (gap * 1.1f)).pow(2))
            val rr = r * (1f + 0.28f * near)
            val idx = k - markerBase.roundToInt()
            val marker = target > 0 && Math.floorMod(idx, target) == 0
            val c0 = if (marker) accent else Color(0xFF9C5B2E)
            val hiC = if (marker) Color.White else Color(0xFFF2C893)
            val dark = if (marker) accent.copy(red = accent.red * 0.45f, green = accent.green * 0.45f, blue = accent.blue * 0.45f) else Color(0xFF3B1E0C)
            drawCircle(Color.Black.copy(alpha = 0.35f), rr * 1.02f, p + Offset(0f, rr * 0.28f))
            if (near > 0.5f) drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f * near), Color.Transparent), p, rr * 2.3f), rr * 2.3f, p)
            drawCircle(Brush.radialGradient(listOf(hiC, c0, dark), p + Offset(-rr * 0.38f, -rr * 0.42f), rr * 1.55f), rr, p)
            drawCircle(Color.White.copy(alpha = 0.55f), rr * 0.18f, p + Offset(-rr * 0.38f, -rr * 0.42f))
        }
    }
}

@Composable
fun CtTasbeehBody50() {
    Prefs.watch(); CtTasbeeh.ver.intValue
    val ctx = LocalContext.current
    val sel = CtTasbeeh.selected
    var shown by remember { mutableStateOf<TsbMedia.Shown?>(null) }
    // choose a background on every entry: random, not the last one; bundled fallback until a download lands
    LaunchedEffect(Unit) {
        TsbAudio.init(ctx.applicationContext)
        val last = Prefs.str("tsb.lastbg")
        fun show(s: TsbMedia.Shown) {
            shown = s; Prefs.setStr("tsb.lastbg", s.id)
            TsbAudio.ambient(ctx.applicationContext, s.sound, s.fallback)
        }
        val list = TsbMedia.cached()
        val want = TsbMedia.pick(list, last)
        val now = when {
            want != null && TsbMedia.ready(want) -> want
            else -> list.filter { it.id != last && TsbMedia.ready(it) }.randomOrNull()
        }
        show(now?.let { TsbMedia.shown(it) } ?: TsbMedia.fallback)
        TsbMedia.refresh { fresh ->
            val cur = shown
            val target = if (now == null) (want?.takeIf { w -> fresh.any { it.id == w.id } } ?: TsbMedia.pick(fresh, last)) else null
            if (target != null) {
                TsbMedia.fetch(target.video) { f ->
                    if (f != null && shown === cur) {
                        val go = { show(TsbMedia.shown(target)) }
                        if (target.poster != null) TsbMedia.fetch(target.poster) { go() } else go()
                    }
                }
            }
            // sound for what is on screen, then prefetch one more background for next time
            shown?.let { s -> if (s.sound == null && !s.fallback) fresh.firstOrNull { it.id == s.id }?.sound?.let { u -> TsbMedia.fetch(u) { f -> if (f != null && shown?.id == s.id) TsbAudio.ambient(ctx.applicationContext, f, false) } } }
            fresh.filter { !TsbMedia.ready(it) && it.id != target?.id }.randomOrNull()?.let { nb ->
                TsbMedia.fetch(nb.video) { nb.poster?.let { TsbMedia.fetch(it) }; nb.sound?.let { TsbMedia.fetch(it) } }
            }
            target?.sound?.let { TsbMedia.fetch(it) { f -> if (f != null && shown?.id == target.id) TsbAudio.ambient(ctx.applicationContext, f, false) } }
            target?.poster?.let { TsbMedia.fetch(it) }
        }
    }
    DisposableEffect(Unit) { onDispose { TsbAudio.leave() } }

    val dark = TTheme.resolve(true)
    CompositionLocalProvider(LocalTT provides dark) {
        val t = tt()
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        val phase = remember { Animatable(0f) }
        var markerBase by remember { mutableFloatStateOf(-CtTasbeeh.count.toFloat()) }
        val pulse = remember { Animatable(1f) }
        var taps by remember { mutableIntStateOf(0) }
        LaunchedEffect(taps) {
            if (taps > 0) {
                phase.animateTo(taps.toFloat(), spring(dampingRatio = 0.62f, stiffness = 260f))
            }
        }
        LaunchedEffect(taps) { if (taps > 0) { pulse.snapTo(1.07f); pulse.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) } }
        val onTap = {
            val before = CtTasbeeh.count
            CtTasbeeh.increment()
            if (before + 1 >= CtTasbeeh.target) TsbAudio.complete() else TsbAudio.tap()
            taps += 1
        }
        TsbUi.tapHook = onTap
        Box(Modifier.fillMaxSize()) {
            if (!TsbUi.testNoBackground) {
                val s = shown
                Crossfade(s, animationSpec = tween(900), label = "tsb-bg") { st -> if (st != null) TsbBackground(st) else Box(Modifier.fillMaxSize().background(Color(0xFF05040C))) }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.32f to Color.Black.copy(alpha = 0.12f), 0.6f to Color.Black.copy(alpha = 0.08f), 1f to Color.Black.copy(alpha = 0.62f))))
            Column(Modifier.fillMaxSize().statusBarsPadding().graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 40.dp.toPx() }) {
                TopBar(L("المسبحة"), "circle.hexagongrid.fill", "teal", Nav.depth > 0) {
                    RoundIconButton(if (TsbAudio.muted) "speaker.slash.fill" else "speaker.wave.2.fill", { TsbAudio.muted = !TsbAudio.muted; CtTasbeeh.ver.intValue++ })
                    RoundIconButton("dots-three", { Sheets.confirm(L("تصفير كل العدّادات"), destructive = true, confirm = L("تصفير")) { CtTasbeeh.resetAll(); markerBase = phase.targetValue } })
                }
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CtTasbeeh.adhkar.forEachIndexed { i, s ->
                            val on = sel == i
                            Box(Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(if (on) t.accent else Color.White.copy(alpha = 0.14f))
                                .then(clickMod({ if (CtTasbeeh.selected != i) { CtTasbeeh.selected = i; markerBase = phase.targetValue } })).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(s, color = if (on) t.onAccent else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(CtTasbeeh.adhkar[sel], Modifier.fillMaxWidth(), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                        style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 3f), 12f)))
                    Text(TsbUi.translit[sel], Modifier.fillMaxWidth().padding(top = 2.dp), color = Color.White.copy(alpha = 0.82f), fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1,
                        style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 8f)))
                    Txt(L("ذكر · ") + CtTasbeeh.refs[sel], Modifier.fillMaxWidth().padding(top = 6.dp), size = 12.sp, weight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.62f), align = TextAlign.Center)
                    TranslationBlock("t$sel", 12.5f, center = true, modifier = Modifier.padding(top = 4.dp))
                    // tap zone: beads + count circle
                    Box(Modifier.fillMaxWidth().weight(1f).clickable(remember { MutableInteractionSource() }, null) { onTap() }) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            TsbBeads(phase.value, markerBase, CtTasbeeh.target, t.accent, Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp))
                            Box(Modifier.size(150.dp).scale(pulse.value).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
                                val p = CtTasbeeh.progress.coerceAtMost(1f)
                                Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                                    drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, style = Stroke(8.dp.toPx()))
                                    drawArc(t.accent, -90f, 360f * p, false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Txt("${CtTasbeeh.count}", size = 50.sp, weight = FontWeight.ExtraBold, color = Color.White)
                                    Txt(if (CtTasbeeh.count >= CtTasbeeh.target) L("اكتملت ✓") else L("من {0}", CtTasbeeh.target), size = 13.sp, weight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Segmented(listOf(L("٣٣"), L("١٠٠")), if (CtTasbeeh.target == 100) 1 else 0, { CtTasbeeh.target = if (it == 1) 100 else 33; markerBase = phase.targetValue - CtTasbeeh.count }, Modifier.widthIn(max = 200.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for ((title, n) in listOf(L("الدورات") to CtTasbeeh.rounds, L("المجموع") to CtTasbeeh.total))
                            GCard(Modifier.weight(1f).height(60.dp), padding = PaddingValues(6.dp), corner = 18.dp) {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Txt("$n", size = 18.sp, weight = FontWeight.Bold); Txt(title, size = 11.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                                }
                            }
                        GCard(Modifier.weight(1f).height(60.dp), onClick = { CtTasbeeh.reset(); markerBase = phase.targetValue }, padding = PaddingValues(6.dp), corner = 18.dp) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                PIcon("arrow.counterclockwise", t.fg, 20.dp); Txt(L("تصفير"), size = 11.sp, weight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(TabBarSpace))
                }
            }
        }
    }
}
