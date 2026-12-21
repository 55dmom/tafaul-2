package com.alsalmi.tafaul

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// v5.4 «الستوري القرآني المتحرك 🎬» (Android) — the 5th story option. Same behaviour as the iPhone version:
//  · the moving scene comes from the Tasbih scene engine (TsbMedia / TsbScenesUi / TsbBackground), untouched; a scene downloads only when tapped;
//  · recitation: ONE ayah file per selected ayah from the chosen reciter (never the surah), kept and deletable;
//  · natural sounds only (the scene's own recording or a light generated texture), very low, ducked under the recitation, no music;
//  · optional list of several ayat (range, reorder, remove, time of each); a single ayah stays the default;
//  · the preview plays the REAL exported MP4; nothing is saved or shared until a button is pressed.
// Export: Media3 Transformer (looping scene + cards with fades) + one pre-mixed audio track written by StoryMixer.

// ======================================================================================= links

/** Links typed by the owner in «روابط التطبيق». Kept on this phone; they win over the server's values. Empty = back to the server / default. */
object AppLinks {
    const val CHANNEL = "telegram_channel_url"
    const val DOWNLOAD = "share_url_android"
    private fun k(key: String) = "applinks.$key"

    fun override(key: String): String? {
        if (key != CHANNEL && key != DOWNLOAD) return null
        val s = (Prefs.str(k(key)) ?: "").trim()
        return if (s.isEmpty() || check(key, s) != null) null else s
    }
    fun stored(key: String): String = Prefs.str(k(key)) ?: ""
    fun set(key: String, v: String) { val t = v.trim(); if (t.isEmpty()) Prefs.remove(k(key)) else Prefs.setStr(k(key), t) }

    /** null = valid (or empty); otherwise why not. */
    fun check(key: String, v: String): String? {
        val t = v.trim()
        if (t.isEmpty()) return null
        val u = runCatching { Uri.parse(t) }.getOrNull()
        val host = u?.host?.lowercase()
        if (u == null || u.scheme?.lowercase() != "https" || host.isNullOrEmpty()) return L("الرابط يجب أن يبدأ بـ https://")
        if (key == CHANNEL && !(host == "t.me" || host == "telegram.me" || host.endsWith(".t.me"))) return L("رابط تيليجرام يجب أن يكون من t.me")
        return null
    }
}

object AppPromo {
    val channel: String get() = AppInfo.channelURL ?: LocalOnly51.TELEGRAM
    val download: String get() = AppLinks.override(AppLinks.DOWNLOAD) ?: runCatching { Remote.config.value.latest?.downloadURL }.getOrNull()?.takeIf { it.startsWith("https://") } ?: AppInfo.shareURL
    val handle: String get() {
        val p = Uri.parse(channel).path?.trim('/') ?: ""
        return if (p.isEmpty()) (Uri.parse(channel).host ?: channel) else "@$p"
    }
    fun short(u: String): String {
        val x = Uri.parse(u)
        val p = x.path ?: ""
        return (x.host ?: u) + (if (p == "/" ) "" else p)
    }
    val blurb: String get() = L("أذكار، مصحف، مواقيت صلاة وعادات — بدون حسابات، وكل بياناتك على جوالك.")
    val shareText: String get() = AppInfo.shareText + "\n" + channel + "\n" + download

    fun telegramShare(c: Context) {
        val u = "https://t.me/share/url?url=" + Uri.encode(download) + "&text=" + Uri.encode(AppInfo.shareText + "\n" + channel)
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** The promo card as a 1080×1920 picture. */
    fun render(): Bitmap {
        val W = 1080; val H = 1920
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val gold = 0xFFE8C16E.toInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), intArrayOf(0xFF0A0F18.toInt(), 0xFF141E2E.toInt(), 0xFF080C14.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = RadialGradient(W / 2f, H * 0.3f, W * 0.7f, intArrayOf(0x38E8C16E, 0x00000000), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.color = 0x6EE8C16E; p.strokeWidth = 2.4f
        c.drawRoundRect(RectF(52f, 52f, W - 52f, H - 52f), 38f, 38f, p)
        p.strokeWidth = 1.2f; p.color = 0x37E8C16E
        c.drawRoundRect(RectF(68f, 68f, W - 68f, H - 68f), 28f, 28f, p)
        // eight-pointed star + sun
        val cx = W / 2f; val cy = 560f
        val star = Path()
        for (i in 0 until 16) { val r = if (i % 2 == 0) 170f else 98f; val a = -PI / 2 + i * PI / 8; val x = cx + (r * kotlin.math.cos(a)).toFloat(); val y = cy + (r * sin(a)).toFloat(); if (i == 0) star.moveTo(x, y) else star.lineTo(x, y) }
        star.close()
        p.style = Paint.Style.FILL; p.color = 0x24E8C16E; c.drawPath(star, p)
        p.style = Paint.Style.STROKE; p.color = gold; p.strokeWidth = 4f; c.drawPath(star, p)
        p.style = Paint.Style.FILL; p.color = gold; c.drawCircle(cx, cy, 44f, p)
        for (i in 0 until 12) { val a = i * PI / 6; c.drawCircle(cx + (70 * kotlin.math.cos(a)).toFloat(), cy + (70 * sin(a)).toFloat(), 7f, p) }
        val bold = AppFont.tajawal.typeface(true); val reg = AppFont.tajawal.typeface(false)
        fun centered(t: String, y: Float, size: Float, col: Int, tf: Typeface, maxW: Float = W - 220f) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = col; textSize = size; typeface = tf }
            while (tp.measureText(t) > maxW && tp.textSize > 14f) tp.textSize -= 1f
            c.drawText(t, (W - tp.measureText(t)) / 2f, y, tp)
        }
        centered(L("تفاؤل"), 940f, 130f, 0xFFFFFFFF.toInt(), bold)
        val lay = run {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDDFFFFFF.toInt(); textSize = 44f; typeface = reg }
            StaticLayout.Builder.obtain(blurb, 0, blurb.length, tp, W - 260).setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).setLineSpacing(0f, 1.3f).build()
        }
        c.save(); c.translate(130f, 1010f); lay.draw(c); c.restore()
        fun box(y: Float, title: String, value: String) {
            val r = RectF(110f, y, W - 110f, y + 190f)
            p.style = Paint.Style.FILL; p.color = 0x14FFFFFF; c.drawRoundRect(r, 36f, 36f, p)
            p.style = Paint.Style.STROKE; p.color = 0x40E8C16E; p.strokeWidth = 2f; c.drawRoundRect(r, 36f, 36f, p)
            centered(title, y + 70f, 38f, gold, bold, W - 280f)
            centered(value, y + 140f, 40f, 0xFFFFFFFF.toInt(), Typeface.DEFAULT_BOLD, W - 280f)
        }
        box(1330f, L("قناة تفاؤل على تيليجرام"), handle + "  ·  " + short(channel))
        box(1550f, L("رابط تحميل التطبيق"), short(download))
        return bmp
    }
}

fun showAppPromoSheet() { Sheets.show { AppPromoSheetContent() } }

@Composable
fun AppPromoSheetContent() {
    val t = tt(); val ctx = LocalContext.current
    val bmp = remember { AppPromo.render() }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt(L("حمّل تطبيق تفاؤل"), size = 18.sp, weight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(340.dp), contentAlignment = Alignment.Center) {
            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).border(1.dp, t.divider, RoundedCornerShape(18.dp)))
        }
        PrimaryButton(L("مشاركة عبر تيليجرام"), { AppPromo.telegramShare(ctx) }, Modifier.fillMaxWidth(), icon = "telegram-logo")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(L("مشاركة البطاقة"), { ShareHub.image(bmp, AppPromo.shareText) }, Modifier.weight(1f), icon = "share-network")
            SecondaryButton(L("افتح القناة"), { openUrl(AppPromo.channel) }, Modifier.weight(1f), icon = "megaphone")
        }
    }
}

/** Settings ▸ حول ▸ روابط التطبيق: the Telegram channel and the download link, editable without touching the code. */
@Composable
fun AppLinksScreen() {
    val t = tt()
    var channel by remember { mutableStateOf(AppLinks.stored(AppLinks.CHANNEL)) }
    var download by remember { mutableStateOf(AppLinks.stored(AppLinks.DOWNLOAD)) }
    var saved by remember { mutableStateOf(false) }
    Screen(L("روابط التطبيق"), icon = "link") {
        @Composable
        fun field(title: String, key: String, value: String, hint: String, onChange: (String) -> Unit) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(title, size = 14.sp, weight = FontWeight.SemiBold)
                OutlinedTextField(value, { onChange(it); saved = false }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Txt("https://", size = 13.sp, color = t.sub) })
                val e = AppLinks.check(key, value)
                if (e != null) Txt(e, size = 12.sp, color = Color(0xFFD9534F)) else Txt(hint, size = 12.sp, color = t.sub)
            }
        }
        field(L("رابط قناة تيليجرام"), AppLinks.CHANNEL, channel, L("الافتراضي: ") + (AppInfo.channelURL ?: "")) { channel = it }
        field(L("رابط تحميل التطبيق"), AppLinks.DOWNLOAD, download, L("الافتراضي: ") + AppInfo.shareURL) { download = it }
        Txt(L("تظهر هذه الروابط في تذييل بطاقات الستوري وبطاقة «حمّل تطبيق تفاؤل» وفي المشاركة. اترك الخانة فارغة للرجوع إلى القيمة الافتراضية."), size = 12.5.sp, color = t.sub, lineHeight = 19.sp)
        PrimaryButton(if (saved) L("تم الحفظ") else L("حفظ"), {
            if (AppLinks.check(AppLinks.CHANNEL, channel) == null && AppLinks.check(AppLinks.DOWNLOAD, download) == null) {
                AppLinks.set(AppLinks.CHANNEL, channel); AppLinks.set(AppLinks.DOWNLOAD, download); saved = true
            }
        }, Modifier.fillMaxWidth(), icon = if (saved) "check" else "floppy-disk")
        SecondaryButton(L("إعادة الافتراضي"), { channel = ""; download = ""; AppLinks.set(AppLinks.CHANNEL, ""); AppLinks.set(AppLinks.DOWNLOAD, ""); saved = false }, Modifier.fillMaxWidth(), icon = "arrow-counter-clockwise")
    }
}

// ======================================================================================= natural sounds

enum class StoryAmbient(val id: String, val titleKey: String) {
    SCENE("scene", "صوت المشهد"), WIND("wind", "رياح"), WAVES("waves", "أمواج"), RAIN("rain", "مطر"),
    THUNDER("thunder", "مطر ورعد"), BIRDS("birds", "عصافير"), NONE("none", "بدون صوت");
    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: SCENE }
}

/** Light generated nature textures (filtered noise / soft whistles): a 16 s seamless loop each, written once to the cache. No music, no licence, no app size. */
object NatureSynth {
    const val RATE = 22050
    private class Rng(var s: Long) {
        fun next(): Double { s = s xor (s shl 13); s = s xor (s ushr 7); s = s xor (s shl 17); return ((s ushr 1) % 2_000_001L).toDouble() / 1_000_000.0 - 1.0 }
    }

    fun file(kind: StoryAmbient): File? {
        if (kind == StoryAmbient.SCENE || kind == StoryAmbient.NONE) return null
        val dir = File(App.ctx.cacheDir, "story-ambient").apply { mkdirs() }
        val f = File(dir, kind.id + "-v1.wav")
        if (f.exists() && f.length() > 1000) return f
        return runCatching { f.writeBytes(StoryMixer.wavBytes(loop(kind), RATE)); f }.getOrNull()
    }

    private fun birds(count: Int): DoubleArray {
        val rng = Rng(0x51ED270BL)
        val out = DoubleArray(count)
        val tau = 2 * PI
        var air = 0.0
        for (i in 0 until count) { air += (rng.next() - air) * 0.01; out[i] = air * 0.12 }
        fun u() = (rng.next() + 1) / 2
        var t = 0.6
        val total = count.toDouble() / RATE
        while (t < total - 0.5) {
            val base = 2200 + u() * 2600
            val notes = 2 + (u() * 4).toInt()
            val up = u() > 0.5
            val amp = 0.25 + u() * 0.35
            var nt = t
            repeat(notes) {
                val dur = 0.07 + u() * 0.09
                val f0 = base * (0.9 + u() * 0.2); val f1 = f0 * (if (up) 1.25 else 0.8)
                val n0 = (nt * RATE).toInt(); val n1 = min(count, ((nt + dur) * RATE).toInt())
                var ph = 0.0
                for (i in n0 until n1) {
                    val x = (i - n0).toDouble() / (n1 - n0)
                    ph += tau * (f0 + (f1 - f0) * x) / RATE
                    out[i] += sin(ph) * sin(PI * x) * amp * (0.8 + 0.2 * sin(ph * 0.013))
                }
                nt += dur + 0.05 + u() * 0.07
            }
            t = nt + 0.9 + u() * 3.2
        }
        return out
    }

    private fun raw(kind: StoryAmbient, count: Int): DoubleArray {
        if (kind == StoryAmbient.BIRDS) return birds(count)
        val rng = Rng(0x1E3779B97F4A7C15L)
        val out = DoubleArray(count)
        var a = 0.0; var b = 0.0; var c = 0.0; var env = 0.0
        val tau = 2 * PI
        for (i in 0 until count) {
            val t = i.toDouble() / RATE
            val w = rng.next()
            when (kind) {
                StoryAmbient.WIND -> {
                    val gust = (0.5 + 0.5 * sin(tau * t / 8)) * (0.6 + 0.4 * sin(tau * t / 16 + 1))
                    val k = 0.012 + 0.05 * gust
                    a += (w - a) * k; b += (a - b) * k
                    out[i] = b * (0.35 + 0.65 * gust) * 9
                }
                StoryAmbient.WAVES -> {
                    val swell = (0.5 + 0.5 * sin(tau * t / 8 - 1.2)).pow(2.2)
                    a += (w - a) * 0.02; b += (a - b) * 0.02
                    c += (w - c) * 0.25
                    out[i] = b * (0.25 + 0.75 * swell) * 6 + (w - c) * swell.pow(2.5) * 0.18
                }
                StoryAmbient.RAIN, StoryAmbient.THUNDER -> {
                    a += (w - a) * 0.3
                    var v = (w - a) * 0.32
                    if ((rng.next() + 1) / 2 < 0.0015) env = 0.4 + 0.6 * (rng.next() + 1) / 2
                    env *= 0.992
                    v += rng.next() * env * 0.5
                    if (kind == StoryAmbient.THUNDER) {
                        b += (w - b) * 0.01; c += (b - c) * 0.02
                        var rumble = 0.0
                        for (t0 in doubleArrayOf(3.0, 10.5)) {
                            val dt = (t % 16) - t0
                            if (dt > 0) rumble += min(1.0, dt / 0.35) * exp(-dt / 2.4)
                        }
                        v = v * 0.55 + c * rumble * 26
                    }
                    out[i] = v
                }
                else -> out[i] = 0.0
            }
        }
        return out
    }

    /** 16 s loop; the last second is cross-faded into the first so the seam is silent. */
    private fun loop(kind: StoryAmbient): ShortArray {
        val n = RATE * 16; val m = RATE
        val x = raw(kind, n + m)
        val out = DoubleArray(n) { x[it] }
        for (i in 0 until m) { val w = i.toDouble() / m; out[i] = x[i] * sqrt(w) + x[n + i] * sqrt(1 - w) }
        val peak = max(out.maxOf { abs(it) }, 0.0001)
        return ShortArray(n) { (out[it] / peak * 0.85 * 32767).toInt().coerceIn(-32767, 32767).toShort() }
    }
}

// ======================================================================================= one ayah of recitation (never the surah)

object StoryAyahAudio {
    private const val LIST = "story.ayahfiles"
    fun tracked(): List<String> = Prefs.strList(LIST)

    /** Blocking (call off the main thread). The recitation file of this one ayah; downloads that ayah only if it is not on the phone. */
    fun ensure(s: Int, a: Int, rid: String, preferDownload: Boolean = false): File? {
        if (Recite.isMossad(rid)) {
            // Mossad: whole/partial surah file, bundled in the app; fallback download only if missing.
            if (!Recite.mossadHas(s)) return null
            Recite.mossadLocalFile(s)?.let { return it }
            if (!Backend.networkEnabled) return null
            return if (Recite.downloadMossadBlocking(s)) Recite.mossadLocalFile(s) else null
        }
        val f = Recite.file(s, a, rid)
        if (f.exists() && f.length() > 256) return f
        if (!preferDownload && Recite.useAsset(s, rid)) runCatching { return Recite.assetCopy(s, a) }
        if (!Backend.networkEnabled) return null
        for (t in 0 until 3) {
            val b = runCatching { Backend.getBytes(Recite.url(s, a, rid), 8_000_000, 30_000) }.getOrNull()
            if (b != null && b.size > 1000) {
                val tmp = File(f.parentFile, Recite.key(s, a) + ".part")
                if (runCatching { tmp.writeBytes(b); tmp.renameTo(f) }.getOrDefault(false)) {
                    val k = rid + "|" + Recite.key(s, a)
                    val l = tracked(); if (k !in l) Prefs.setStrList(LIST, l + k)
                    return f
                }
            }
            Thread.sleep(700L * (t + 1))
        }
        return null
    }

    private fun fileOf(k: String): Triple<File, Int, String>? {
        val p = k.split("|", limit = 2)
        if (p.size != 2 || p[1].length != 6) return null
        val s = p[1].take(3).toIntOrNull() ?: return null
        return Triple(File(Recite.dirFor(p[0]), p[1] + ".mp3"), s, p[0])
    }
    fun bytes(): Long = tracked().sumOf { k -> fileOf(k)?.first?.let { if (it.exists()) it.length() else 0L } ?: 0L }
    /** Deletes the single-ayah files this studio downloaded (a surah downloaded whole from the Mushaf is left alone). */
    fun clearAll() {
        for (k in tracked()) { val x = fileOf(k) ?: continue; if (!Recite.downloaded(x.second, x.third)) x.first.delete() }
        Prefs.remove(LIST)
    }
}

// ======================================================================================= audio decode + mix

object StoryMixer {
    const val RATE = 44100
    class Pcm(val s: FloatArray, val rate: Int) { val seconds get() = s.size.toDouble() / rate }

    fun wavBytes(pcm: ShortArray, rate: Int): ByteArray {
        val bb = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()); bb.putInt(36 + pcm.size * 2); bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1); bb.putInt(rate); bb.putInt(rate * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(pcm.size * 2)
        for (v in pcm) bb.putShort(v)
        return bb.array()
    }

    private fun parseWav(f: File): Pcm? {
        val b = f.readBytes()
        if (b.size < 46) return null
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val rate = bb.getInt(24)
        val n = (b.size - 44) / 2
        return Pcm(FloatArray(n) { bb.getShort(44 + it * 2) / 32768f }, rate)
    }

    /** Any audio file the phone can decode (mp3, aac/m4a, opus/webm, wav) → mono float PCM. */
    fun decode(f: File): Pcm? = runCatching {
        if (f.name.endsWith(".wav")) return@runCatching parseWav(f)
        val ex = MediaExtractor()
        ex.setDataSource(f.path)
        var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val m = ex.getTrackFormat(i)
            if (m.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { ex.selectTrack(i); fmt = m; break }
        }
        if (fmt == null) { ex.release(); return@runCatching null }
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0); codec.start()
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var buf = FloatArray(rate * 10); var n = 0
        val info = MediaCodec.BufferInfo()
        var inDone = false; var outDone = false; var guard = 0
        while (!outDone && guard++ < 2_000_000) {
            if (!inDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val ib = codec.getInputBuffer(i)!!
                    val sz = ex.readSampleData(ib, 0)
                    if (sz < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else { codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o >= 0) {
                val ob = codec.getOutputBuffer(o)!!
                ob.position(info.offset); ob.limit(info.offset + info.size)
                val sb = ob.order(ByteOrder.nativeOrder()).asShortBuffer()
                val frames = sb.remaining() / max(ch, 1)
                if (n + frames > buf.size) buf = buf.copyOf(max(buf.size * 2, n + frames))
                for (k in 0 until frames) {
                    var acc = 0f
                    for (c in 0 until ch) acc += sb.get() / 32768f
                    buf[n++] = acc / ch
                }
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
            } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val nf = codec.outputFormat
                rate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
        }
        codec.stop(); codec.release(); ex.release()
        if (n < 1000) null else Pcm(buf.copyOf(n), rate)
    }.getOrNull()

    private fun resample(p: Pcm): FloatArray {
        if (p.rate == RATE) return p.s
        val n = (p.s.size.toLong() * RATE / p.rate).toInt()
        val r = p.rate.toDouble() / RATE
        return FloatArray(n) { i -> val x = i * r; val i0 = x.toInt(); val i1 = min(i0 + 1, p.s.size - 1); val fr = (x - i0).toFloat(); p.s[i0] * (1 - fr) + p.s[i1] * fr }
    }

    class Slot(val startSec: Double, val durSec: Double)
    class Result(val wav: File, val slots: List<Slot>, val totalSec: Double)

    const val LEAD = 0.45
    const val FADE = 0.45
    const val TAIL = 1.4

    /** One entry per card: its recitation file (or null) and the time it stays when there is no recitation / a manual time. */
    class Part(val recitation: File?, val autoSec: Double, val manualSec: Double?, val sliceStartSec: Double = 0.0, val sliceDurSec: Double? = null)

    /** Lays the cards one after the other, mixes the recitations and the ducked ambient bed into one mono WAV. null = could not decode a recitation. */
    fun build(parts: List<Part>, ambient: File?, ambientVol: Float, recVol: Float, out: File, redownload: (Int) -> File?): Result? {
        val recs = ArrayList<FloatArray?>()
        for ((i, p) in parts.withIndex()) {
            if (p.recitation == null) { recs.add(null); continue }
            var d = decode(p.recitation)
            if (d == null) { val again = redownload(i); if (again != null) d = decode(again) }
            if (d == null) return null
            var pcm = resample(d)
            if (p.sliceDurSec == null) {
                // Trim head/tail silence so consecutive ayat join as ONE continuous recording.
                var peak = 0f
                for (v in pcm) { val a = kotlin.math.abs(v); if (a > peak) peak = a }
                if (peak > 0.001f) {
                    val th = max(0.004f, peak * 0.02f)
                    var first = 0; while (first < pcm.size && kotlin.math.abs(pcm[first]) <= th) first++
                    var last = pcm.size - 1; while (last > first && kotlin.math.abs(pcm[last]) <= th) last--
                    val pad = (0.03 * RATE).toInt()
                    val from = max(0, first - pad); val to = min(pcm.size, last + 1 + pad)
                    if (to - from > RATE / 5) pcm = pcm.copyOfRange(from, to)
                }
            }
            if (p.sliceDurSec != null) {
                val from = (p.sliceStartSec * RATE).toInt().coerceIn(0, pcm.size)
                val to = (from + (p.sliceDurSec * RATE).toInt()).coerceIn(from, pcm.size)
                pcm = pcm.copyOfRange(from, to)
            }
            recs.add(pcm)
        }
        val slots = ArrayList<Slot>()
        var cursor = LEAD
        for ((i, p) in parts.withIndex()) {
            val r = recs[i]
            // Recited ayat: slot = exactly the recitation; next ayah starts the instant it ends.
            val dur = if (r != null) max(0.4, r.size.toDouble() / RATE)
                      else max(2.5, p.manualSec ?: p.autoSec)
            slots.add(Slot(cursor, dur)); cursor += dur
        }
        val total = cursor + TAIL
        val n = ceil(total * RATE).toInt()
        val mix = FloatArray(n)
        val speaking = recs.any { it != null }
        val firstRec = slots.indices.firstOrNull { recs[it] != null }?.let { slots[it].startSec } ?: LEAD
        val lastEnd = slots.indices.lastOrNull { recs[it] != null }?.let { slots[it].startSec + slots[it].durSec } ?: LEAD
        // ambient: looped, fades in / out, ducked while any recitation is in the video
        val amb = if (ambient != null && ambientVol > 0f) decode(ambient)?.let { resample(it) } else null
        if (amb != null && amb.isNotEmpty()) {
            val d0 = max(0.8, firstRec - 0.4)
            for (i in 0 until n) {
                val t = i.toDouble() / RATE
                var g = 1.0
                if (t < 0.8) g = t / 0.8
                if (t > total - 1.5) g = min(g, max(0.0, (total - t) / 1.5))
                var duck = 1.0
                if (speaking) {
                    duck = when {
                        t < d0 -> 1.0
                        t < d0 + 0.4 -> 1.0 - 0.45 * (t - d0) / 0.4
                        t < lastEnd -> 0.55
                        t < lastEnd + 0.8 -> 0.55 + 0.45 * (t - lastEnd) / 0.8
                        else -> 1.0
                    }
                }
                mix[i] += amb[i % amb.size] * (ambientVol * g * duck).toFloat()
            }
        }
        for ((i, r) in recs.withIndex()) {
            if (r == null) continue
            val off = (slots[i].startSec * RATE).toInt()
            for (k in r.indices) { val j = off + k; if (j >= n) break; mix[j] += r[k] * recVol }
        }
        val pcm = ShortArray(n) { (mix[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
        out.writeBytes(wavBytes(pcm, RATE))
        return Result(out, slots, total)
    }
}

// ======================================================================================= export (Media3 Transformer)

@androidx.annotation.OptIn(UnstableApi::class)
object StoryVideoExporter {
    class Card(val bitmap: Bitmap, val startSec: Double, val durSec: Double,
               val wordFractions: List<Double> = emptyList(),
               val renderStep: ((Int) -> Bitmap)? = null,
               val tafsirBitmap: Bitmap? = null)

    /** Static frame/background dim: on screen for the whole video, never fades between ayat. */
    private class FrameOverlay(val bmp: Bitmap) : BitmapOverlay() {
        override fun getBitmap(presentationTimeUs: Long): Bitmap = bmp
        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
            OverlaySettings.Builder().setAlphaScale(1f).build()
    }

    /** Ayah text only: crossfades at the exact audio boundary; words appear one by one. */
    private class CardOverlay(val card: Card, val startUs: Long, val endUs: Long, val fadeUs: Long,
                              val isFirst: Boolean, val isLast: Boolean, val totalUs: Long) : BitmapOverlay() {
        private var step = -1
        private var bmp: Bitmap = card.bitmap
        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val render = card.renderStep
            if (render != null && card.wordFractions.isNotEmpty()) {
                val frac = if (endUs > startUs) (presentationTimeUs - startUs).toDouble() / (endUs - startUs) else 1.0
                var k = 0
                for ((i, f) in card.wordFractions.withIndex()) if (frac >= f) k = i
                if (k != step) { step = k; bmp = render(k) }
            }
            return bmp
        }
        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            val t = presentationTimeUs
            val trans = 350_000L
            val inStart = if (isFirst) max(0L, startUs - fadeUs) else startUs - trans / 2
            val inEnd = if (isFirst) startUs else startUs + trans / 2
            val outStart = if (isLast) endUs else endUs - trans / 2
            val outEnd = if (isLast) min(totalUs, endUs + fadeUs) else endUs + trans / 2
            val a = when {
                t < inStart || t > outEnd -> 0f
                t < inEnd -> (t - inStart).toFloat() / max(1L, inEnd - inStart)
                t > outStart -> (outEnd - t).toFloat() / max(1L, outEnd - outStart)
                else -> 1f
            }
            return OverlaySettings.Builder().setAlphaScale(a.coerceIn(0f, 1f)).build()
        }
    }

    /** Tafsir: fades in over the last fifth of the ayah, leaves with it. */
    private class TafsirOverlay(val bmp: Bitmap, val startUs: Long, val endUs: Long,
                                val isLast: Boolean, val totalUs: Long) : BitmapOverlay() {
        override fun getBitmap(presentationTimeUs: Long): Bitmap = bmp
        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            val t = presentationTimeUs
            val inStart = startUs + (endUs - startUs) * 4 / 5
            val outStart = if (isLast) endUs else endUs - 175_000L
            val outEnd = if (isLast) min(totalUs, endUs + 450_000L) else endUs + 175_000L
            val a = when {
                t < inStart || t > outEnd -> 0f
                t < endUs -> (t - inStart).toFloat() / max(1L, endUs - inStart)
                t > outStart -> (outEnd - t).toFloat() / max(1L, outEnd - outStart)
                else -> 1f
            }
            return OverlaySettings.Builder().setAlphaScale(a.coerceIn(0f, 1f)).build()
        }
    }

    /** Runs on the main thread; [onProgress] 0…1; [done] gets success and an error text. */
    fun export(ctx: Context, scene: File, sceneMs: Long, audio: File, totalSec: Double, w: Int, h: Int, cards: List<Card>, out: File, frameBitmap: Bitmap? = null,
               onProgress: (Float) -> Unit, done: (Boolean, String?) -> Unit) {
        val totalMs = (totalSec * 1000).toLong()
        val effects = Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)))
        val items = ArrayList<EditedMediaItem>()
        var covered = 0L
        while (covered < totalMs) {
            val take = min(sceneMs, totalMs - covered)
            val mi = MediaItem.Builder().setUri(Uri.fromFile(scene)).apply {
                if (take < sceneMs) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(take).build())
            }.build()
            items.add(EditedMediaItem.Builder(mi).setRemoveAudio(true).setEffects(effects).build())
            covered += take
        }
        val videoSeq = EditedMediaItemSequence(items)
        val audioSeq = EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audio))).build()))
        val overlays = ArrayList<TextureOverlay>()
        if (frameBitmap != null) overlays.add(FrameOverlay(frameBitmap))
        for ((idx, c) in cards.withIndex()) {
            val st = (c.startSec * 1_000_000).toLong(); val en = ((c.startSec + c.durSec) * 1_000_000).toLong()
            overlays.add(CardOverlay(c, st, en, (StoryMixer.FADE * 1_000_000).toLong(), idx == 0, idx == cards.size - 1, totalMs * 1000))
            c.tafsirBitmap?.let { overlays.add(TafsirOverlay(it, st, en, idx == cards.size - 1, totalMs * 1000)) }
        }
        val comp = Composition.Builder(listOf(videoSeq, audioSeq))
            .setEffects(Effects(emptyList(), listOf(OverlayEffect(ImmutableList.copyOf<TextureOverlay>(overlays)))))
            .build()
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val transformer = Transformer.Builder(ctx)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) { finished = true; done(true, null) }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { finished = true; done(false, exportException.message) }
            })
            .build()
        transformer.start(comp, out.path)
        val holder = ProgressHolder()
        val tick = object : Runnable {
            override fun run() {
                if (finished) return
                if (transformer.getProgress(holder) != Transformer.PROGRESS_STATE_NOT_STARTED) onProgress(holder.progress / 100f)
                handler.postDelayed(this, 250)
            }
        }
        handler.postDelayed(tick, 250)
    }
}

// ======================================================================================= studio state

data class VideoItem(val payload: StoryCardPayload, val manualSec: Int? = null)

/** Persisted choices of the video option. */
object StoryVideoPrefs {
    var sceneId by mutableStateOf(Prefs.str("story.scene") ?: "")
    var reciterId by mutableStateOf(Prefs.str("story.reciter") ?: Recite.reciterId)
    var withRecitation by mutableStateOf(Prefs.bool("story.withrec", true))
    var ambient by mutableStateOf(StoryAmbient.of(Prefs.str("story.ambient")))
    var ambientVol by mutableFloatStateOf(Prefs.int("story.ambvol", 18) / 100f)
    var recVol by mutableFloatStateOf(Prefs.int("story.recvol", 100) / 100f)
    var dim by mutableFloatStateOf(Prefs.int("story.dim", 38) / 100f)
    fun save() {
        Prefs.setStr("story.scene", sceneId); Prefs.setStr("story.reciter", reciterId); Prefs.setBool("story.withrec", withRecitation)
        Prefs.setStr("story.ambient", ambient.id); Prefs.setInt("story.ambvol", (ambientVol * 100).toInt())
        Prefs.setInt("story.recvol", (recVol * 100).toInt()); Prefs.setInt("story.dim", (dim * 100).toInt())
    }
    const val MAX_ITEMS = 10      // every card is a full-size picture held in memory while the file is written
}

class StoryVideoSession {
    var multi by mutableStateOf(false)
    val items = mutableStateListOf<VideoItem>()
    var rangeFrom by mutableIntStateOf(1)
    var rangeTo by mutableIntStateOf(1)
    var note by mutableStateOf<String?>(null)
    var progress by mutableStateOf<Float?>(null)
    var error by mutableStateOf<String?>(null)
    var previewFile by mutableStateOf<File?>(null)
    var saved by mutableStateOf(false)
    var audioNote by mutableStateOf<String?>(null)
    var storedBytes by mutableLongStateOf(StoryAyahAudio.bytes())
    private var lastKey: String? = null
    private var lastFile: File? = null

    fun itemsFor(current: StoryCardPayload): List<VideoItem> {
        if (multi) {
            // Export exactly the chosen from/to range even if the list went stale.
            current.ayah?.let { g ->
                val (s, _) = MushafData.locate(g)
                val count = MushafMeta.surahs[s - 1].ayas
                val lo = min(rangeFrom, rangeTo).coerceIn(1, count)
                val hi = max(rangeFrom, rangeTo).coerceIn(1, count)
                val want = (lo..hi).map { MushafData.global(s, it) }
                if (items.mapNotNull { it.payload.ayah } != want) applyRange(current)
            }
            if (items.isNotEmpty()) return items.toList()
        }
        return listOf(VideoItem(current))
    }

    /** Choosing «from / to» applies at once: list, still preview and export all show that range. */
    fun applyRange(current: StoryCardPayload) {
        val g = current.ayah ?: return
        val (s, _) = MushafData.locate(g)
        val count = MushafMeta.surahs[s - 1].ayas
        val lo = min(rangeFrom, rangeTo).coerceIn(1, count)
        val hi = max(rangeFrom, rangeTo).coerceIn(1, count)
        val manual = items.mapNotNull { it.payload.ayah?.let { a -> a to it.manualSec } }.toMap()
        val next = mutableListOf<VideoItem>()
        var skipped = 0
        for (n in lo..hi) {
            if (next.size >= StoryVideoPrefs.MAX_ITEMS) { skipped++; continue }
            val gg = MushafData.global(s, n)
            next.add(VideoItem(StoryCardPayload.fromAyah(gg), manual[gg]))
        }
        items.clear(); items.addAll(next)
        saved = false
        note = if (skipped > 0) L("الحد الأقصى {0} آية؛ لم تُضف {1} آية.", StoryVideoPrefs.MAX_ITEMS.toString(), skipped.toString()) else null
    }

    /** The scene file to play / export: the downloaded one, or a bundled one copied out of the app. */
    fun sceneShown(): TsbMedia.Shown {
        val list = TsbMedia.list()
        val b = list.firstOrNull { it.id == StoryVideoPrefs.sceneId }?.takeIf { TsbMedia.ready(it) } ?: list.firstOrNull { TsbMedia.ready(it) }
        return if (b != null) TsbMedia.shown(b) else TsbMedia.fallback
    }

    private fun rawToFile(ctx: Context, raw: Int, name: String): File {
        val f = File(ctx.cacheDir, name)
        if (!(f.exists() && f.length() > 0)) ctx.resources.openRawResource(raw).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f
    }

    /** Prepares everything off the main thread, then exports on the main thread. Same inputs → the same file is reused. */
    fun makeVideo(ctx: Context, current: StoryCardPayload, aspect: StoryAspect, includeTafsir: Boolean, font: AppFont = AppFont.amiri, ready: (File) -> Unit) {
        if (progress != null) return
        error = null; progress = 0f
        val its = itemsFor(current)
        if (its.size > StoryVideoPrefs.MAX_ITEMS) { progress = null; error = L("الحد الأقصى {0} آية في الفيديو الواحد حفاظاً على ذاكرة الجهاز.", StoryVideoPrefs.MAX_ITEMS.toString()); return }
        val sh = sceneShown()
        val rid = StoryVideoPrefs.reciterId; val withRec = StoryVideoPrefs.withRecitation
        val amb = StoryVideoPrefs.ambient; val ambVol = if (amb == StoryAmbient.NONE) 0f else StoryVideoPrefs.ambientVol
        val recVol = StoryVideoPrefs.recVol; val dim = StoryVideoPrefs.dim
        val key = (its.map { "continuous-words-v3:${it.payload.ayah}:${it.payload.text.hashCode()}:${it.manualSec}" } + listOf(rid, withRec, sh.id, amb.id, ambVol, recVol, dim, aspect.name, includeTafsir, font.name)).joinToString("|")
        lastFile?.let { f -> if (key == lastKey && f.exists()) { progress = null; ready(f); return } }
        Backend.io {
            fun fail(m: String) { Backend.main { progress = null; error = m } }
            try {
                val sceneFile: File = sh.video ?: rawToFile(ctx, sh.rawVideo.takeIf { it != 0 } ?: R.raw.tsb_fallback, "story_scene_${sh.id}.mp4")
                val ambFile: File? = when (amb) {
                    StoryAmbient.NONE -> null
                    StoryAmbient.SCENE -> sh.sound ?: sh.rawSound.takeIf { it != 0 }?.let { rawToFile(ctx, it, "story_scene_snd_${sh.id}.m4a") }
                    else -> NatureSynth.file(amb)
                }
                // recitation: one small file per selected ayah
                val parts = ArrayList<StoryMixer.Part>()
                for ((i, it) in its.withIndex()) {
                    var f: File? = null
                    val g = it.payload.ayah
                    if (withRec && g != null) {
                        val (s, a) = MushafData.locate(g)
                        if (Recite.isMossad(rid) && !Recite.mossadHas(s)) return@io fail(L("القارئ ليس لديه تلاوة لهذه الآيات"))
                        f = StoryAyahAudio.ensure(s, a, rid) ?: return@io fail(L("تعذّر تحميل تلاوة الآية {0}. تحقق من الاتصال وأعد المحاولة.", Mushaf.ar(a)))
                    }
                    val withTaf = includeTafsir && it.payload.tafsirSnippet != null
                    val auto = min(24, max(6, 4 + it.payload.text.length / 18)).toDouble() + (if (withTaf) 3 else 0)
                    // Mossad has no per-ayah timings (whole-surah file): slice proportionally to ayah length
                    var sliceStart = 0.0; var sliceDur: Double? = null
                    if (withRec && Recite.isMossad(rid) && its.size > 1 && f != null && g != null) {
                        val (s, a) = MushafData.locate(g)
                        val durMs = runCatching { val r = MediaMetadataRetriever(); try { r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() } finally { r.release() } }.getOrNull() ?: 0L
                        val allChars = (1..Recite.ayas(s)).map { MushafData.split(MushafData.global(s, it)).second.length }
                        val totalChars = max(1, allChars.sum())
                        if (durMs > 1000) {
                            sliceStart = durMs / 1000.0 * allChars.take(a - 1).sum() / totalChars
                            val nextAyah = its.getOrNull(i + 1)?.payload?.ayah?.let { MushafData.locate(it).second }
                            val endFrac = if (nextAyah != null && nextAyah > a) allChars.take(nextAyah - 1).sum().toDouble() / totalChars
                                          else allChars.take(a).sum().toDouble() / totalChars
                            sliceDur = max(0.4, durMs / 1000.0 * endFrac - sliceStart)
                        }
                    }
                    parts.add(StoryMixer.Part(f, auto, it.manualSec?.toDouble(), sliceStart, sliceDur))
                    Backend.main { progress = 0.05f * (i + 1) / its.size }
                }
                val wav = File(ctx.cacheDir, "story_mix.wav")
                val mixed = StoryMixer.build(parts, ambFile, ambVol, recVol, wav) { idx ->
                    val g = its[idx].payload.ayah ?: return@build null
                    val (s, a) = MushafData.locate(g)
                    runCatching { Recite.file(s, a, rid).delete() }
                    StoryAyahAudio.ensure(s, a, rid, preferDownload = true)
                } ?: return@io fail(L("تعذّر قراءة التلاوة على هذا الجهاز."))
                Backend.main { progress = 0.08f; storedBytes = StoryAyahAudio.bytes() }
                val frameBitmap = StoryCardRenderer.render(its[0].payload, StoryTheme.VIDEO, aspect, includeTafsir, font = font, overlayDim = dim, layerMode = 1)
                val cards = ArrayList<StoryVideoExporter.Card>()
                for ((i, it) in its.withIndex()) {
                    val words = it.payload.text.split(' ', '\n').filter { w -> w.isNotEmpty() }
                    val weights = words.map { w -> max(2, w.length).toDouble() }
                    val totalW = max(1.0, weights.sum())
                    val fracs = ArrayList<Double>(); var acc = 0.0
                    for (w in weights) { fracs.add(acc / totalW); acc += w }
                    val group = max(1, kotlin.math.ceil(words.size / 60.0).toInt())
                    val stepFracs = fracs.filterIndexed { idx, _ -> idx % group == 0 }
                    val payload = it.payload
                    val tafBmp = if (includeTafsir && payload.tafsirSnippet != null)
                        StoryCardRenderer.render(payload, StoryTheme.VIDEO, aspect, includeTafsir, font = font, overlayDim = dim, layerMode = 3) else null
                    cards.add(StoryVideoExporter.Card(
                        StoryCardRenderer.render(payload, StoryTheme.VIDEO, aspect, includeTafsir, font = font, overlayDim = dim, layerMode = 2, visibleWords = min(words.size, group)),
                        mixed.slots[i].startSec, mixed.slots[i].durSec,
                        wordFractions = stepFracs,
                        renderStep = { k -> StoryCardRenderer.render(payload, StoryTheme.VIDEO, aspect, includeTafsir, font = font, overlayDim = dim, layerMode = 2, visibleWords = min(words.size, (k + 1) * group)) },
                        tafsirBitmap = tafBmp))
                }
                val sceneMs = runCatching {
                    val r = MediaMetadataRetriever()
                    try { r.setDataSource(sceneFile.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() } finally { r.release() }
                }.getOrNull() ?: 0L
                if (sceneMs < 500) return@io fail(L("الخلفية غير صالحة. اختر خلفية أخرى."))
                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                dir.listFiles()?.filter { it.name.startsWith("tafaul-story-") }?.forEach { it.delete() }
                val out = File(dir, "tafaul-story-${System.currentTimeMillis() % 100000}.mp4")
                Backend.main {
                    runCatching {
                        StoryVideoExporter.export(ctx, sceneFile, sceneMs, wav, mixed.totalSec, aspect.w * 3 / 2, aspect.h * 3 / 2, cards, out, frameBitmap = frameBitmap,
                            onProgress = { p -> progress = 0.1f + p * 0.9f },
                            done = { ok, msg ->
                                progress = null
                                if (ok && out.exists() && out.length() > 1000) { lastKey = key; lastFile = out; ready(out) }
                                else error = L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + (msg?.let { " ($it)" } ?: "")
                            })
                    }.onFailure { progress = null; error = L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + " (${it.message})" }
                }
            } catch (e: Throwable) {
                fail(L("تعذّر إنشاء الفيديو. حاول مرة أخرى.") + " (${e.message})")
            }
        }
    }

    fun saveToGallery(f: File): Boolean = runCatching {
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Tafaul_Story_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Tafaul"); put(MediaStore.Video.Media.IS_PENDING, 1) }
        }
        val r = App.ctx.contentResolver
        val uri = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
        r.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { cv.clear(); cv.put(MediaStore.Video.Media.IS_PENDING, 0); r.update(uri, cv, null, null) }
        true
    }.getOrDefault(false)

    fun share(ctx: Context, f: File) {
        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val i = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

// ======================================================================================= studio UI

@Composable
private fun PickChip(label: String, count: Int, name: (Int) -> String, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val t = tt()
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(t.accent.copy(alpha = 0.12f)).clickable { open = true }.padding(vertical = 9.dp, horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
        ) { Txt(label, size = 13.sp, weight = FontWeight.SemiBold, color = t.accent, maxLines = 1) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (i in 0 until count) DropdownMenuItem(text = { Txt(name(i), size = 14.sp) }, onClick = { open = false; onPick(i) })
        }
    }
}

@Composable
private fun StoryCardBox(title: String, icon: String, content: @Composable ColumnScope.() -> Unit) {
    val t = tt()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { PIcon(icon, t.accent, 18.dp); Spacer(Modifier.width(8.dp)); Txt(title, size = 14.sp, weight = FontWeight.Bold) }
        content()
    }
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun SelChip(text: String, sel: Boolean, onClick: () -> Unit) {
    val t = tt()
    Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) t.accent else t.soft).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Txt(text, size = 12.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) t.onAccent else t.fg, maxLines = 1)
    }
}

/** Live preview of the video option: the scene (looping, muted — the Tasbih player) with the card on top. */
@Composable
fun StoryVideoLivePreview(overlay: Bitmap, aspect: StoryAspect, shown: TsbMedia.Shown) {
    val t = tt()
    val h = if (aspect == StoryAspect.STORY) 310.dp else 255.dp
    Box(Modifier.height(h).aspectRatio(aspect.w.toFloat() / aspect.h).clip(RoundedCornerShape(18.dp)).border(1.dp, t.divider, RoundedCornerShape(18.dp))) {
        TsbBackground(shown)
        Image(overlay.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
    }
}

/** Plays the exported MP4 itself — what you watch is exactly what «حفظ» / «مشاركة» will give. */
@Composable
fun StoryVideoPlayer(file: File, aspect: StoryAspect, onBack: () -> Unit) {
    val t = tt()
    var vv by remember { mutableStateOf<VideoView?>(null) }
    val h = if (aspect == StoryAspect.STORY) 310.dp else 255.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.height(h).aspectRatio(aspect.w.toFloat() / aspect.h).clip(RoundedCornerShape(18.dp)).border(1.dp, t.divider, RoundedCornerShape(18.dp)).background(Color.Black)) {
            AndroidView({ c -> VideoView(c).also { v -> v.setVideoURI(Uri.fromFile(file)); v.setOnPreparedListener { it.isLooping = false; v.start() }; vv = v } }, Modifier.fillMaxSize())
        }
        DisposableEffect(file) { onDispose { runCatching { vv?.stopPlayback() } } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(L("إعادة التشغيل"), { runCatching { vv?.seekTo(0); vv?.start() } }, Modifier.weight(1f), icon = "arrow-counter-clockwise")
            SecondaryButton(L("رجوع للتعديل"), { runCatching { vv?.stopPlayback() }; onBack() }, Modifier.weight(1f), icon = "sliders")
        }
    }
}

/** Everything the video option lets the person control (scene, reciter, sounds, dim, ayat list). Shown only when the video theme is selected. */
@Composable
fun StoryVideoControls(ses: StoryVideoSession, payload: StoryCardPayload, onGo: (Int) -> Unit, includeTafsir: Boolean, aspect: StoryAspect, video: Boolean = true) {
    val t = tt(); val ctx = LocalContext.current
    val P = StoryVideoPrefs
    val ver = TsbScenesUi.ver.intValue
    val list = remember(ver) { TsbMedia.list() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---- ayah navigator
        payload.ayah?.let { g ->
            val (s, a) = MushafData.locate(g)
            StoryCardBox(L("الآية"), "book-open-text") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickChip(L("سورة {0}", Mushaf.surahName(s)), 114, { Mushaf.surahName(it + 1) }, { onGo(MushafMeta.surahs[it].start) }, Modifier.weight(1f))
                    PickChip(L("الآية {0}", Mushaf.ar(a)), MushafMeta.surahs[s - 1].ayas, { Mushaf.ar(it + 1) }, { onGo(MushafData.global(s, it + 1)) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(L("الآية السابقة"), { if (g > 0) onGo(g - 1) }, Modifier.weight(1f), enabled = g > 0)
                    PrimaryButton(L("الآية التالية"), { if (g < MushafMeta.total - 1) onGo(g + 1) }, Modifier.weight(1f), enabled = g < MushafMeta.total - 1)
                }
                // ---- optional several ayat
                Row(Modifier.fillMaxWidth().clickable {
                    ses.multi = !ses.multi; ses.saved = false
                    if (ses.multi) ses.applyRange(payload)
                }, verticalAlignment = Alignment.CenterVertically) {
                    Txt(L("عدة آيات في ستوري واحد (اختياري)"), Modifier.weight(1f), size = 13.5.sp, weight = FontWeight.SemiBold)
                    Box(Modifier.size(24.dp).clip(CircleShape).background(if (ses.multi) t.accent else Color.Transparent).border(1.5.dp, if (ses.multi) t.accent else t.sub, CircleShape), contentAlignment = Alignment.Center) {
                        if (ses.multi) PIcon("check", t.onAccent, 14.dp)
                    }
                }
                if (ses.multi) {
                    val count = MushafMeta.surahs[s - 1].ayas
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickChip(L("من آية {0}", Mushaf.ar(min(ses.rangeFrom, count))), count, { Mushaf.ar(it + 1) }, { ses.rangeFrom = it + 1; ses.applyRange(payload) }, Modifier.weight(1f))
                        PickChip(L("إلى آية {0}", Mushaf.ar(min(ses.rangeTo, count))), count, { Mushaf.ar(it + 1) }, { ses.rangeTo = it + 1; ses.applyRange(payload) }, Modifier.weight(1f))
                    }
                    ses.note?.let { Txt(it, size = 12.sp, color = Color(0xFFE08A1E)) }
                    ses.items.forEachIndexed { i, it ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Txt("${i + 1}", Modifier.width(20.dp), size = 12.sp, weight = FontWeight.Bold, color = t.accent, align = TextAlign.Center)
                            Txt(it.payload.reference, Modifier.weight(1f), size = 12.5.sp, maxLines = 1)
                            var open by remember { mutableStateOf(false) }
                            Box {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.12f)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                    Txt(it.manualSec?.let { s2 -> L("{0} ث", s2.toString()) } ?: L("تلقائي"), size = 11.5.sp, weight = FontWeight.SemiBold, color = t.accent)
                                }
                                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                    DropdownMenuItem(text = { Txt(L("تلقائي"), size = 14.sp) }, onClick = { open = false; ses.items[i] = it.copy(manualSec = null); ses.saved = false })
                                    for (sec in listOf(4, 6, 8, 10, 15, 20, 30)) DropdownMenuItem(text = { Txt(L("{0} ثانية", sec.toString()), size = 14.sp) }, onClick = { open = false; ses.items[i] = it.copy(manualSec = sec); ses.saved = false })
                                }
                            }
                            Box(Modifier.size(28.dp).clip(CircleShape).clickable(enabled = i > 0) { ses.items.add(i - 1, ses.items.removeAt(i)); ses.saved = false }, contentAlignment = Alignment.Center) { PIcon("arrow-up", if (i > 0) t.fg else t.sub, 16.dp) }
                            Box(Modifier.size(28.dp).clip(CircleShape).clickable(enabled = i < ses.items.size - 1) { ses.items.add(i + 1, ses.items.removeAt(i)); ses.saved = false }, contentAlignment = Alignment.Center) { PIcon("arrow-down", if (i < ses.items.size - 1) t.fg else t.sub, 16.dp) }
                            Box(Modifier.size(28.dp).clip(CircleShape).clickable { ses.items.removeAt(i); ses.saved = false }, contentAlignment = Alignment.Center) { PIcon("trash", Color(0xFFD9534F), 16.dp) }
                        }
                    }
                    Txt(L("في الفيديو تظهر كل آية مع تلاوتها، وفي الصورة الثابتة تترتب الآيات فوق بعضها. الوقت تلقائي حسب التلاوة."), size = 11.5.sp, color = t.sub)
                }
            }
        }
        // ---- scene (video only)
        if (video) StoryCardBox(L("الخلفية المتحركة"), "film-strip") {
            LaunchedEffect(Unit) { TsbMedia.refresh { TsbScenesUi.ver.intValue++ } }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in list) {
                    val ready = TsbMedia.ready(b); val sel = P.sceneId == b.id
                    val prog = TsbScenesUi.progress[b.id]
                    val poster = remember(b.id, ver) { runCatching { TsbMedia.posterBitmap(ctx, TsbMedia.shown(b))?.asImageBitmap() }.getOrNull() }
                    Column(Modifier.width(66.dp).clickable {
                        P.sceneId = b.id; P.save(); ses.saved = false
                        if (!TsbMedia.ready(b)) TsbScenesUi.downloadNow(b) { }
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(62.dp, 98.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B1220)).border(if (sel) 2.5.dp else 0.5.dp, if (sel) t.accent else t.divider, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            if (poster != null) Image(poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (ready) 1f else 0.55f)
                            if (!ready) {
                                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                    if (prog != null) Txt("${(prog * 100).toInt()}", size = 9.sp, color = Color.White) else PIcon("arrow-down", Color.White, 13.dp)
                                }
                            }
                        }
                        Txt(b.title, size = 10.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1, align = TextAlign.Center)
                    }
                }
            }
            Txt(L("تُحمَّل الخلفية التي تختارها فقط، وتبقى على جوالك."), size = 11.sp, color = t.sub)
        }
        // ---- recitation
        if (video && payload.ayah != null) StoryCardBox(L("التلاوة"), "microphone") {
            Row(Modifier.fillMaxWidth().clickable { P.withRecitation = !P.withRecitation; P.save(); ses.saved = false }, verticalAlignment = Alignment.CenterVertically) {
                Txt(L("تضمين التلاوة في الفيديو"), Modifier.weight(1f), size = 13.5.sp)
                Box(Modifier.size(24.dp).clip(CircleShape).background(if (P.withRecitation) t.accent else Color.Transparent).border(1.5.dp, if (P.withRecitation) t.accent else t.sub, CircleShape), contentAlignment = Alignment.Center) {
                    if (P.withRecitation) PIcon("check", t.onAccent, 14.dp)
                }
            }
            if (P.withRecitation) {
                ChipRow { for (r in Recite.allReciters) SelChip(r.shortAr, P.reciterId == r.id) { P.reciterId = r.id; P.save(); ses.saved = false } }
                if (Recite.isMossad(P.reciterId)) {
                    SecondaryButton(L("السور والأجزاء المتوفرة بصوته"), { showMossadSheet() }, Modifier.fillMaxWidth(), icon = "list")
                    val sNow = payload.ayah?.let { MushafData.locate(it).first }
                    if (sNow != null && !Recite.mossadHas(sNow)) Txt(L("القارئ ليس لديه تلاوة لهذه الآيات"), size = 12.sp, weight = FontWeight.Bold, color = Color(0xFFE08A1E))
                    else Txt(L("عبدالرحمن مسعد سجّل سوراً مختارة فقط؛ تُحمَّل السورة المختارة وحدها إن لم تكن على جوالك."), size = 11.sp, color = t.sub)
                } else Txt(L("تُحمَّل تلاوة الآيات المختارة فقط، لا السورة كاملة."), size = 11.sp, color = t.sub)
                Column { Txt(L("مستوى التلاوة"), size = 11.5.sp, color = t.sub); Slider(P.recVol, { P.recVol = it }, valueRange = 0.4f..1f, onValueChangeFinished = { P.save() }) }
                if (ses.storedBytes > 0) SecondaryButton(L("حذف التلاوات المحمّلة للستوري") + " (" + Recite.sizeLabel(ses.storedBytes) + ")", { StoryAyahAudio.clearAll(); ses.storedBytes = StoryAyahAudio.bytes() }, Modifier.fillMaxWidth(), icon = "trash")
            }
        }
        // ---- sounds
        if (video) StoryCardBox(L("الأصوات الطبيعية"), "wind") {
            ChipRow { for (a in StoryAmbient.entries) SelChip(L(a.titleKey), P.ambient == a) { P.ambient = a; P.save(); ses.saved = false } }
            if (P.ambient != StoryAmbient.NONE) Column { Txt(L("مستوى الصوت الطبيعي"), size = 11.5.sp, color = t.sub); Slider(P.ambientVol, { P.ambientVol = it }, valueRange = 0.03f..0.4f, onValueChangeFinished = { P.save() }) }
            Txt(L("أصوات طبيعية فقط، بلا موسيقى. تنخفض تلقائياً أثناء التلاوة."), size = 11.sp, color = t.sub)
        }
        // ---- dim
        if (video) StoryCardBox(L("تعتيم الخلفية"), "circle-half") {
            Slider(P.dim, { P.dim = it; ses.saved = false }, valueRange = 0.1f..0.75f, onValueChangeFinished = { P.save() })
        }
    }
}
