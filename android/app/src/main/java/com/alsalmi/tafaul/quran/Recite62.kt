package com.alsalmi.tafaul

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

// v5.0 (vc62) — «تلاوة القارئ»: Sheikh Mishary Rashid Alafasy, one file per ayah (so the ayah being read is highlighted).
// Bundled in the app (offline from install): al-Fatiha, al-Kahf, Ya-Sin, al-Mulk and Juz Amma (78–114) — assets/recite/SSSAAA.webm
// (Opus mono). Every other surah: one tap downloads its ayat (64 kbps MP3, the same recordings) into the app's own storage, then
// they play offline. Source + terms: assets/licenses/Recitation-Alafasy.txt. The Qur'an text is never touched here.

object ReciteFeatures {
    val on get() = Remote.flag("recite_enabled", true)
    val downloads get() = Remote.flag("recite_download_enabled", true)
}

data class Reciter(
    val id: String,
    val nameAr: String,
    val shortAr: String,
    val bitrate: Int,
    val hasBundled: Boolean = false,
    val partial: Boolean = false,        // only some surahs, as whole-surah files (Abdulrahman Mossad)
)

object Recite {
    val allReciters: List<Reciter> = listOf(
        Reciter("ar.alafasy", "مشاري راشد العفاسي", "مشاري العفاسي", 64, hasBundled = true),
        Reciter("ar.husary", "محمود خليل الحصري", "محمود الحصري", 64),
        Reciter("ar.mahermuaiqly", "ماهر المعيقلي", "ماهر المعيقلي", 64),
        Reciter("ar.abdurrahmaansudais", "عبدالرحمن السديس", "عبدالرحمن السديس", 64),
        Reciter("ar.saoodshuraym", "سعود الشريم", "سعود الشريم", 64),
        Reciter("ar.hudhaify", "علي الحذيفي", "علي الحذيفي", 64),
        Reciter("ar.abdulsamad", "عبدالباسط عبدالصمد", "عبدالباسط عبدالصمد", 64),
        Reciter("ar.muhammadayyoub", "محمد أيوب", "محمد أيوب", 128),
        Reciter("ar.shaatree", "أبو بكر الشاطري", "أبو بكر الشاطري", 64),
        Reciter("ar.aymanswoaid", "أيمن سويد", "أيمن سويد", 64),
        Reciter(MOSSAD_ID, "عبدالرحمن مسعد", "عبدالرحمن مسعد", 128, partial = true),
    )

    // عبدالرحمن مسعد: no complete mushaf, no per-ayah files. Verified 2026-12-21 against archive.org
    // item 010_20221110 (same files surahquran.com lists): exactly these 12 whole/partial surah MP3s.
    const val MOSSAD_ID = "ar.mossad"
    val mossadSurahs: List<Triple<Int, String, Boolean>> = listOf(
        Triple(10, "من سورة يونس", false), Triple(19, "أواخر سورة مريم", false), Triple(23, "من سورة المؤمنون", false),
        Triple(29, "سورة العنكبوت", true), Triple(32, "سورة السجدة", true), Triple(49, "سورة الحجرات", true),
        Triple(73, "سورة المزمل", true), Triple(78, "سورة النبأ", true), Triple(87, "سورة الأعلى", true),
        Triple(88, "سورة الغاشية", true), Triple(100, "سورة العاديات", true), Triple(107, "سورة الماعون", true),
    )
    fun isMossad(rid: String) = rid == MOSSAD_ID
    fun mossadHas(s: Int) = mossadSurahs.any { it.first == s }
    fun juzOf(s: Int): Int {
        val g = MushafData.global(s, 1); var j = 1
        MushafMeta.juz.forEachIndexed { i, st -> if (MushafData.global(st.first, st.second) <= g) j = i + 1 }
        return j
    }
    /** True extension (AAC from GitHub is .m4a; it used to be saved as .mp3, which broke iOS export
     *  and is wrong everywhere). Existing misnamed files are renamed in place. */
    fun surahFile(s: Int, rid: String = reciterId): File {
        val m4a = File(dirFor(rid), "surah%03d.m4a".format(s))
        val mp3 = File(dirFor(rid), "surah%03d.mp3".format(s))
        if (m4a.exists()) return m4a
        if (mp3.exists()) {
            val head = runCatching { mp3.inputStream().use { val b = ByteArray(8); if (it.read(b) == 8) b else ByteArray(0) } }.getOrNull()
            val isM4a = head != null && head.size == 8 && head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() && head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte()
            if (isM4a && mp3.renameTo(m4a)) return m4a
            return mp3
        }
        return m4a
    }
    fun surahRemoteUrl(s: Int) = surahRemoteUrls(s)[0]
    // GitHub CDN first (fast, AAC hosted on the repo mossad-audio branch), archive.org mirrors fallback.
    fun surahRemoteUrls(s: Int) = listOf(
        "https://raw.githubusercontent.com/55dmom/tafaul-2/mossad-audio/%03d.m4a".format(s),
        "https://ia600607.us.archive.org/12/items/010_20221110/%03d.mp3".format(s),
        "https://ia800607.us.archive.org/12/items/010_20221110/%03d.mp3".format(s),
        "https://dn720005.ca.archive.org/0/items/010_20221110/%03d.mp3".format(s),
        "https://archive.org/download/010_20221110/%03d.mp3".format(s),
    )
    /** Exact MP3 sizes on the archive.org item (verified 2026-12-21): real progress + resume validation. */
    val mossadSizes = mapOf(10 to 20822027L, 19 to 9751542L, 23 to 17494236L, 29 to 14604525L, 32 to 14582106L,
        49 to 5384301L, 73 to 8237485L, 78 to 8441867L, 87 to 2813838L, 88 to 4209404L, 100 to 2564316L, 107 to 1162481L)
    /** NOT bundled (small app): downloaded on demand, then kept locally. */
    fun mossadLocalFile(s: Int): File? = surahFile(s, MOSSAD_ID).takeIf { it.exists() && it.length() > 50_000 }
    fun isMp3(b: ByteArray) = b.size > 100_000 && ((b[0] == 'I'.code.toByte() && b[1] == 'D'.code.toByte() && b[2] == '3'.code.toByte()) || (b[0] == 0xFF.toByte() && (b[1].toInt() and 0xE0) == 0xE0))

    const val DEFAULT_RECITER_ID = "ar.alafasy"

    fun reciterById(id: String?): Reciter = allReciters.firstOrNull { it.id == id } ?: allReciters[0]

    var reciterId: String
        get() = Prefs.str("recite.reciter").takeIf { id -> allReciters.any { it.id == id } } ?: DEFAULT_RECITER_ID
        set(v) {
            val valid = reciterById(v).id
            if (Prefs.str("recite.reciter") != valid) {
                Prefs.setStr("recite.reciter", valid)
                ver.intValue++
            }
        }

    val currentReciter: Reciter get() = reciterById(reciterId)

    fun selectReciter(id: String) {
        val prev = reciterId
        val next = reciterById(id).id
        if (prev == next) return
        val wasPlayingAyah = RecitePlayer.cur.value
        val wasNeeds = RecitePlayer.needs.value
        reciterId = next
        if (wasPlayingAyah != null) {
            RecitePlayer.play(wasPlayingAyah)
        } else if (wasNeeds != null) {
            RecitePlayer.play(MushafData.global(wasNeeds, 1))
        }
    }

    val bundled: Set<Int> = setOf(1, 18, 36, 67) + (78..114)
    const val CDN = "https://cdn.islamic.network/quran/audio/64/ar.alafasy/"
    fun key(s: Int, a: Int) = "%03d%03d".format(s, a)
    fun asset(s: Int, a: Int) = "recite/" + key(s, a) + ".webm"
    fun dirFor(rid: String = reciterId): File = (if (rid == DEFAULT_RECITER_ID) File(App.ctx.filesDir, "recite") else File(File(App.ctx.filesDir, "recite"), rid)).apply { mkdirs() }
    val dir: File get() = dirFor(reciterId)
    fun file(s: Int, a: Int, rid: String = reciterId) = File(dirFor(rid), key(s, a) + ".mp3")
    fun dlKey(s: Int, rid: String = reciterId): String = if (rid == DEFAULT_RECITER_ID) "recite.dl.$s" else "recite.dl.$rid.$s"
    fun url(s: Int, a: Int, rid: String = reciterId): String {
        val rec = reciterById(rid)
        return "https://cdn.islamic.network/quran/audio/${rec.bitrate}/${rec.id}/${MushafData.global(s, a) + 1}.mp3"
    }
    fun ayas(s: Int) = MushafMeta.surahs[s - 1].ayas
    val ver = mutableIntStateOf(0)
    /** (reciterId:surah) or surah → download progress 0…1 while it downloads. */
    val progress = mutableStateMapOf<Int, Float>()
    val queued = mutableStateMapOf<Int, Boolean>()
    val failed = mutableStateMapOf<Int, Boolean>()
    fun isBundled(s: Int, rid: String = reciterId) = reciterById(rid).hasBundled && s in bundled
    /** v5.1.1: this phone's player could not play the bundled Opus recordings (twice, also from a plain file) → those surahs use the
     *  downloaded MP3 like every other surah. Only set after two separate failures, so one glitch never takes the offline audio away. */
    var opusBad: Boolean
        get() = Prefs.bool("recite.opusBad")
        set(v) = Prefs.setBool("recite.opusBad", v)
    /** The bundled recording is used for this surah (offline from install). */
    fun useAsset(s: Int, rid: String = reciterId) = isBundled(s, rid) && !opusBad
    fun downloaded(s: Int, rid: String = reciterId): Boolean =
        if (isMossad(rid)) mossadHas(s) && surahFile(s, rid).let { it.exists() && it.length() > 50_000 }
        else Prefs.bool(dlKey(s, rid)) && (1..ayas(s)).all { file(s, it, rid).let { f -> f.exists() && f.length() > 0 } }
    fun available(s: Int, rid: String = reciterId) = useAsset(s, rid) || downloaded(s, rid)
    fun bytes(s: Int, rid: String = reciterId): Long = when {
        isMossad(rid) -> surahFile(s, rid).let { if (it.exists()) it.length() else 0L }
        useAsset(s, rid) -> 0
        else -> (1..ayas(s)).sumOf { file(s, it, rid).let { f -> if (f.exists()) f.length() else 0L } }
    }
    fun downloadedList(rid: String = reciterId): List<Int> = (1..114).filter { !useAsset(it, rid) && Prefs.bool(dlKey(it, rid)) }
    /** v5.1.1: size of each surah's MP3 download in KB (64 kbps, measured on the CDN Nov 2 2026; the whole Qur'an ≈ 860 MB). */
    private val KB = intArrayOf(381, 58527, 38624, 38408, 30231, 34941, 38641, 14677, 29184, 21669, 22345, 20288, 9765, 9807, 7779, 20426, 16062, 16127, 10322, 13211, 12717, 14243, 12063, 15758, 9527, 16064, 13510, 16391, 10959, 9367, 5268, 3856, 12871, 8393, 7789, 8571, 11964, 8599, 13131, 12655, 9265, 9392, 9935, 4671, 5157, 7659, 5913, 5777, 3993, 4535, 4490, 3996, 3824, 3990, 5638, 5980, 6612, 4872, 5014, 3591, 2314, 1683, 2031, 2580, 2869, 2843, 3597, 3690, 3284, 2577, 2260, 2685, 1941, 2657, 1722, 2538, 2337, 2218, 1966, 1681, 1052, 921, 2352, 1199, 1475, 729, 793, 1010, 1606, 879, 606, 829, 456, 285, 486, 697, 294, 918, 411, 497, 442, 434, 165, 394, 323, 270, 395, 128, 365, 206, 261, 113, 198, 336)
    /** MB still to download for «تحميل الكل» (surahs not on the phone yet). */
    fun missingMB(): Int = ((1..114).filter { !available(it) }.sumOf { KB[it - 1] } + 999) / 1000
    /** A bundled recording copied to a plain file (second try when the player refuses the descriptor inside the APK). */
    fun assetCopy(s: Int, a: Int): File {
        val f = File(App.ctx.cacheDir, "recite_" + key(s, a) + ".webm")
        if (!(f.exists() && f.length() > 0)) App.ctx.assets.open(asset(s, a)).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f
    }
    /** Every surah that is not on the phone yet, one after the other (resumable). */
    fun downloadAll() { for (s in 1..114) if (!available(s) && (!isMossad(reciterId) || mossadHas(s))) download(s) }
    fun stopAll() { for (s in progress.keys.toList()) stop(s) }

    private val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var cancel = HashSet<Int>()
    // Mossad fallback queue: ONE download at a time; the surah just chosen jumps the queue (preempting the
    // active one, which keeps its .part and resumes later); Range resume across mirrors; stall/slow
    // detection switches mirror instead of hanging at 1%; progress is real bytes.
    private val mossadQueue = ArrayDeque<Int>()
    @Volatile private var mossadActive: Int? = null
    @Volatile private var mossadPreempt: Int? = null
    @Volatile private var mossadCancel = HashSet<Int>()

    fun downloadMossad(s: Int, priority: Boolean = false, done: (Boolean) -> Unit = {}) {
        if (!mossadHas(s)) { failed[s] = true; done(false); return }
        if (downloaded(s, MOSSAD_ID)) { done(true); return }
        synchronized(mossadQueue) {
            mossadCancel.remove(s); failed.remove(s)
            if (mossadActive == s) {
                // already downloading
            } else if (s in mossadQueue) {
                if (priority) { mossadQueue.remove(s); mossadQueue.addFirst(s) }
            } else {
                if (priority) mossadQueue.addFirst(s) else mossadQueue.addLast(s)
                Backend.main { queued[s] = true }
            }
            if (priority) mossadActive?.takeIf { it != s }?.let { if (mossadPreempt == null) mossadPreempt = it }
        }
        pumpMossad()
    }

    /** Blocking variant for the story exporter (call off the main thread). */
    fun downloadMossadBlocking(s: Int): Boolean {
        if (!mossadHas(s)) return false
        mossadLocalFile(s)?.let { return true }
        downloadMossad(s, priority = true)
        val until = System.currentTimeMillis() + 10 * 60_000
        while (System.currentTimeMillis() < until) {
            if (downloaded(s, MOSSAD_ID)) return true
            if (failed[s] == true && mossadActive != s && synchronized(mossadQueue) { s !in mossadQueue }) return false
            Thread.sleep(300)
        }
        return downloaded(s, MOSSAD_ID)
    }

    private fun pumpMossad() {
        val s: Int
        synchronized(mossadQueue) {
            if (mossadActive != null || mossadQueue.isEmpty()) return
            s = mossadQueue.removeFirst(); mossadActive = s
        }
        Backend.main { queued.remove(s); progress[s] = partFraction(s) }
        pool.execute {
            var ok = false
            outer@ for (round in 0 until 2) {
                for (u in surahRemoteUrls(s)) {
                    if (synchronized(mossadCancel) { s in mossadCancel } || mossadPreempt == s) break@outer
                    if (fetchMossad(u, s)) { ok = true; break@outer }
                }
            }
            synchronized(mossadQueue) {
                mossadActive = null
                if (!ok && mossadPreempt == s) {
                    mossadPreempt = null
                    if (synchronized(mossadCancel) { s !in mossadCancel } && !downloaded(s, MOSSAD_ID)) {
                        mossadQueue.add(minOf(1, mossadQueue.size), s)
                        Backend.main { queued[s] = true }
                    }
                }
            }
            Backend.main {
                progress.remove(s)
                if (ok) { Prefs.setBool(dlKey(s, MOSSAD_ID), true); failed.remove(s) }
                else if (synchronized(mossadCancel) { s !in mossadCancel } && synchronized(mossadQueue) { s !in mossadQueue }) failed[s] = true
                ver.intValue++
            }
            pumpMossad()
        }
    }

    private fun partFile(s: Int, aac: Boolean = true) = File(dirFor(MOSSAD_ID), "surah%03d.%s.part".format(s, if (aac) "m4a" else "mp3"))
    private fun partFraction(s: Int): Float = 0f

    private fun fetchMossad(url: String, s: Int): Boolean {
        val aac = url.endsWith(".m4a")
        var expected = if (aac) 0L else (mossadSizes[s] ?: return false)
        val part = partFile(s, aac)
        var have = if (part.exists()) part.length() else 0L
        if (expected > 0 && have > expected) { part.delete(); have = 0 }
        if (expected > 0 && have == expected) return finishMossad(s, aac)
        var conn: java.net.HttpURLConnection? = null
        return try {
            conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 15_000
                setRequestProperty("User-Agent", "Tafaul/5.3 (Android)")
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = conn.responseCode
            if (code != 200 && code != 206) return false
            if (code == 206) conn.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.let { expected = it }
            else if (conn.contentLengthLong > 0) expected = conn.contentLengthLong
            if (code == 200) { part.delete(); have = 0 }
            val started = System.currentTimeMillis(); val startHave = have
            var lastData = started
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, have > 0).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (synchronized(mossadCancel) { s in mossadCancel } || mossadPreempt == s) return false
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); have += n; lastData = System.currentTimeMillis()
                        val frac = if (expected > 0) (have.toFloat() / expected).coerceIn(0f, 1f) else 0f
                        Backend.main { if (progress.containsKey(s)) progress[s] = frac }
                        val elapsed = System.currentTimeMillis() - started
                        if (elapsed > 25_000 && have - startHave < 262_144) return false  // too slow: next mirror, resume kept
                        if (System.currentTimeMillis() - lastData > 15_000) return false
                    }
                }
            }
            have > 50_000 && (expected <= 0 || have == expected) && finishMossad(s, aac)
        } catch (e: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun finishMossad(s: Int, aac: Boolean = true): Boolean {
        val part = partFile(s, aac)
        val dst = File(dirFor(MOSSAD_ID), "surah%03d.%s".format(s, if (aac) "m4a" else "mp3"))
        val head = runCatching { part.inputStream().use { val b = ByteArray(8); val n = it.read(b); if (n == 8) b else ByteArray(0) } }.getOrNull() ?: return false
        val okHead = head.size == 8 && ((head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) ||
            (head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0) ||
            (head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() && head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte()))
        if (!okHead) return false
        dst.delete()
        File(dirFor(MOSSAD_ID), "surah%03d.%s".format(s, if (aac) "mp3" else "m4a")).delete()
        return part.renameTo(dst) && downloaded(s, MOSSAD_ID)
    }

    /** Ayat one by one (resumable: finished files are kept), then the surah is marked downloaded. */
    fun download(s: Int, done: (Boolean) -> Unit = {}) {
        val rid = reciterId
        if (isMossad(rid)) { downloadMossad(s, priority = true, done = done); return }
        if (useAsset(s, rid) || s in progress) return
        progress[s] = 0f; failed.remove(s)
        synchronized(cancel) { cancel.remove(s) }
        pool.execute {
            val n = ayas(s); var ok = true
            val d = dirFor(rid)
            // v5.1.1 / v5.3: the basmala recording (al-Fatiha 1) comes along when the bundled one is not used
            if (s != 1 && s != 9 && !useAsset(1, rid) && !file(1, 1, rid).let { it.exists() && it.length() > 0 })
                runCatching { Backend.getBytes(url(1, 1, rid), 8_000_000, 30_000)?.takeIf { it.size > 256 }?.let { b -> val tmp = File(d, key(1, 1) + ".part"); tmp.writeBytes(b); tmp.renameTo(file(1, 1, rid)) } }
            for (a in 1..n) {
                if (synchronized(cancel) { s in cancel }) { ok = false; break }
                val f = file(s, a, rid)
                if (!(f.exists() && f.length() > 0)) {
                    var b: ByteArray? = null
                    for (t in 0 until 3) { b = runCatching { Backend.getBytes(url(s, a, rid), 8_000_000, 30_000) }.getOrNull(); if (b != null && b.size > 256) break; Thread.sleep(800L * (t + 1)) }
                    if (b == null || b.size <= 256) { ok = false; break }
                    val tmp = File(d, key(s, a) + ".part"); tmp.writeBytes(b); tmp.renameTo(f)
                }
                Backend.main { progress[s] = a.toFloat() / n }
            }
            Backend.main {
                progress.remove(s)
                if (ok) { Prefs.setBool(dlKey(s, rid), true); failed.remove(s) } else if (synchronized(cancel) { s !in cancel }) failed[s] = true
                ver.intValue++; done(ok)
            }
        }
    }
    fun stop(s: Int) {
        synchronized(cancel) { cancel.add(s) }
        synchronized(mossadCancel) { mossadCancel.add(s) }
        synchronized(mossadQueue) { mossadQueue.remove(s) }
        Backend.main { queued.remove(s); if (mossadActive != s) progress.remove(s) }
    }
    fun delete(s: Int) {
        val rid = reciterId
        if (useAsset(s, rid)) return
        if (RecitePlayer.surah.intValue == s) RecitePlayer.stop()
        Prefs.remove(dlKey(s, rid)); if (isMossad(rid)) { File(dirFor(rid), "surah%03d.m4a".format(s)).delete(); File(dirFor(rid), "surah%03d.mp3".format(s)).delete() }; (1..ayas(s)).forEach { file(s, it, rid).delete() }; ver.intValue++
    }
    fun sizeLabel(b: Long): String = if (b >= 1_000_000) L("{0} م.ب", Lang.num((b / 100_000) / 10.0)) else L("{0} ك.ب", Lang.num(b / 1000))
}

/**
 * One MediaPlayer per ayah (bundled Opus asset or the downloaded MP3). The basmala (al-Fatiha's first ayah recording) is played
 * before ayah 1 of every surah except al-Fatiha and at-Tawba. Highlight = [cur]. Teaching mode (kids): after each ayah a pause
 * long enough to repeat it ([teachUntil]), then the next ayah.
 */
object RecitePlayer {
    val cur = mutableStateOf<Int?>(null)              // global ayah index being read (or about to be, during the basmala)
    val playing = mutableStateOf(false)
    val surah = mutableIntStateOf(0)
    val inBasmala = mutableStateOf(false)
    val needs = mutableStateOf<Int?>(null)            // a surah that has to be downloaded to go on
    val teachUntil = mutableLongStateOf(0L)           // kids teaching: the child's turn ends at this time
    val teachTotal = mutableLongStateOf(0L)
    var teach = false
    var stopAtSurahEnd = false
    var onAyahDone: ((Int) -> Unit)? = null
    var onFinished: (() -> Unit)? = null
    var repeatAyah: Boolean
        get() = Prefs.bool("recite.repeat")
        set(v) = Prefs.setBool("recite.repeat", v)
    var continueNext: Boolean
        get() = Prefs.bool("recite.next", true)
        set(v) = Prefs.setBool("recite.next", v)
    private var mp: MediaPlayer? = null
    private val h = Handler(Looper.getMainLooper())
    private var focus: AudioFocusRequest? = null
    var testNoAudio = false
    var surahMode = false        // Mossad: one whole-surah file, no per-ayah tracking

    val active get() = cur.value != null
    /** Tests: finish the current ayah (or the basmala) as if its recording ended after durMs. */
    fun testDone(durMs: Long) { val g = cur.value ?: return; val (s, a) = MushafData.locate(g); done(s, a, inBasmala.value, durMs) }

    /** Start reading at global ayah g (from this ayah). */
    fun play(g: Int, teachMode: Boolean = false, onlySurah: Boolean = false) {
        val (s, a) = MushafData.locate(g)
        teach = teachMode; stopAtSurahEnd = onlySurah
        if (!Recite.available(s)) { needs.value = s; stop(keepNeeds = true); return }
        needs.value = null
        surah.intValue = s
        if (Recite.isMossad(Recite.reciterId)) { surahMode = true; start(s, 1, basmala = false); return }
        surahMode = false
        start(s, a, basmala = a == 1 && s != 1 && s != 9)
    }
    fun toggle() {
        val m = mp
        if (m == null) { cur.value?.let { play(it, teach, stopAtSurahEnd) }; return }
        if (preparedSeq != seq) return   // v5.1.1: still opening the recording — a tap here used to throw and leave the bar wrong
        runCatching { if (m.isPlaying) { m.pause(); playing.value = false } else { m.start(); playing.value = true } }
        if (teachUntil.longValue > 0 && !playing.value) { h.removeCallbacksAndMessages(null); teachUntil.longValue = 0 }
    }
    fun next() { val g = cur.value ?: return; val (s, a) = MushafData.locate(g); if (a < Recite.ayas(s)) start(s, a + 1, false) else if (!stopAtSurahEnd && s < 114) play(MushafData.global(s + 1, 1), teach) }
    fun prev() { val g = cur.value ?: return; val (s, a) = MushafData.locate(g); if (a > 1) start(s, a - 1, false) else start(s, 1, s != 1 && s != 9) }
    fun stop(keepNeeds: Boolean = false) {
        seq++
        h.removeCallbacksAndMessages(null)
        runCatching { mp?.release() }; mp = null
        cur.value = null; playing.value = false; inBasmala.value = false; teachUntil.longValue = 0
        if (!keepNeeds) { needs.value = null; error.value = null }
        abandonFocus()
    }

    /** v5.1.1: a message under the player when a recording could not be played (instead of silence). */
    val error = mutableStateOf<String?>(null)
    private var seq = 0
    private var preparedSeq = -1

    /**
     * v5.1.1 (vc66) — why «صوت القارئ ما يشتغل / علّق» on 5.1:
     *  • a player error was handled like the END of the ayah → the next ayah started at once → on a phone whose player refused the
     *    recordings it raced through the whole surah (and the next ones), opening and closing a player on the main thread every few
     *    milliseconds: no sound and a frozen screen («علق»). With «تكرار الآية» on it never stopped.
     *  • prepare() ran on the main thread.
     * Now: prepareAsync (the screen never waits), an error is an error (a second try from a plain file, then a clear message and the
     * MP3 download offer), and an 8 s watchdog for a player that never answers.
     */
    private fun start(s: Int, a: Int, basmala: Boolean, viaCopy: Boolean = false) {
        h.removeCallbacksAndMessages(null); teachUntil.longValue = 0
        runCatching { mp?.release() }; mp = null
        if (!viaCopy) error.value = null
        // no basmala recording on this phone (bundled one not usable and not downloaded) → straight to the ayah
        if (basmala && !Recite.useAsset(1) && !Recite.file(1, 1).let { it.exists() && it.length() > 0 }) { start(s, a, false); return }
        cur.value = MushafData.global(s, a); surah.intValue = s; inBasmala.value = basmala
        if (testNoAudio) { playing.value = true; return }
        val ctx = App.ctx
        val my = ++seq
        val m = MediaPlayer()
        mp = m
        playing.value = false
        runCatching {
            m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            runCatching { m.setWakeMode(ctx, android.os.PowerManager.PARTIAL_WAKE_LOCK) }
            val (ss, aa) = if (basmala) 1 to 1 else s to a
            if (Recite.useAsset(ss)) {
                if (viaCopy) m.setDataSource(Recite.assetCopy(ss, aa).absolutePath)
                else ctx.assets.openFd(Recite.asset(ss, aa)).use { fd -> m.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            } else if (Recite.isMossad(Recite.reciterId)) m.setDataSource((Recite.mossadLocalFile(ss) ?: Recite.surahFile(ss)).absolutePath)
            else m.setDataSource(Recite.file(ss, aa).absolutePath)
            m.setOnPreparedListener { p ->
                if (my != seq || mp !== p) return@setOnPreparedListener
                preparedSeq = my
                runCatching { requestFocus(); p.start(); playing.value = true }.onFailure { failed(s, a, basmala, viaCopy, my) }
            }
            m.setOnCompletionListener { p -> if (my == seq && preparedSeq == my) { if (Recite.useAsset(if (basmala) 1 else s) && Prefs.int("recite.opusFails", 0) != 0) Prefs.setInt("recite.opusFails", 0); done(s, a, basmala, p.duration.toLong()) } }
            m.setOnErrorListener { _, _, _ -> h.post { failed(s, a, basmala, viaCopy, my) }; true }
            m.prepareAsync()
            h.postDelayed({ if (my == seq && preparedSeq != my) failed(s, a, basmala, viaCopy, my) }, 8000)
        }.onFailure { failed(s, a, basmala, viaCopy, my) }
    }

    private fun failed(s: Int, a: Int, basmala: Boolean, viaCopy: Boolean, my: Int) {
        if (my != seq) return
        seq++
        h.removeCallbacksAndMessages(null)
        runCatching { mp?.release() }; mp = null; playing.value = false
        val (ss, aa) = if (basmala) 1 to 1 else s to a
        if (Recite.useAsset(ss)) {
            if (!viaCopy) { start(s, a, basmala, viaCopy = true); return }   // second try: the same recording as a plain file
            val n = Prefs.int("recite.opusFails", 0) + 1
            Prefs.setInt("recite.opusFails", n)
            stop(keepNeeds = true)
            if (n >= 2) {
                Recite.opusBad = true; Recite.ver.intValue++
                if (ReciteFeatures.downloads) needs.value = s
                error.value = L("مشغّل الصوت في جوالك ما قدر يشغّل التلاوة المضمّنة. حمّل السورة مرة وحدة وتشتغل بعدها بدون نت.")
            } else error.value = L("تعذّر تشغيل التلاوة، اضغط تشغيل مرة ثانية.")
            return
        }
        // a downloaded file the player refused (broken / cut) → delete just that file and offer the download again
        runCatching { Recite.file(ss, aa).delete() }
        Prefs.remove(Recite.dlKey(ss)); Recite.ver.intValue++
        stop(keepNeeds = true)
        if (ReciteFeatures.downloads) needs.value = ss
        error.value = L("تعذّر تشغيل الآية، أعد تحميل السورة.")
    }

    private fun done(s: Int, a: Int, basmala: Boolean, durMs: Long) {
        if (surahMode) { surahMode = false; stop(); onFinished?.invoke(); return }
        if (basmala) { start(s, a, false); return }
        val g = MushafData.global(s, a)
        onAyahDone?.invoke(g)
        val goOn = {
            when {
                repeatAyah && !teach -> start(s, a, false)
                a < Recite.ayas(s) -> start(s, a + 1, false)
                stopAtSurahEnd || teach -> { stop(); onFinished?.invoke() }
                continueNext && s < 114 -> play(MushafData.global(s + 1, 1))
                else -> { stop(); onFinished?.invoke() }
            }
        }
        if (teach) {
            // the child's turn: as long as the ayah itself, plus a breath (2.5–14 s)
            val gap = (durMs + 1200).coerceIn(2500, 14000)
            teachTotal.longValue = gap; teachUntil.longValue = System.currentTimeMillis() + gap
            runCatching { mp?.release() }; mp = null; playing.value = true
            h.postDelayed({ teachUntil.longValue = 0; goOn() }, gap)
        } else goOn()
    }

    private fun requestFocus() {
        runCatching {
            val am = App.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (focus == null) focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener { c -> if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) h.post { runCatching { mp?.takeIf { it.isPlaying }?.pause() }; playing.value = false } }.build()
            am.requestAudioFocus(focus!!)
        }
    }
    private fun abandonFocus() { runCatching { focus?.let { (App.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it) } } }
}

// ---------------------------------------------------------------- UI inside the Mushaf

/** The player bar at the bottom of the reader (shown while reading aloud, or to offer the download). */
@Composable
fun RecitePlayerBar(firstOnPage: Int) {
    val t = tt()
    Prefs.watch(); Recite.ver.intValue
    val cur = RecitePlayer.cur.value
    val needs = RecitePlayer.needs.value
    val err = RecitePlayer.error.value
    if (cur == null && needs == null && err == null) return
    val accent = t.accent
    CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
                .background(if (t.dark) Color(0xFF1C2228).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.97f)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (needs != null || (cur == null && err != null)) { ReciteNoticeBody(); return@Column }
            if (err != null) Txt(err, size = 12.sp, color = Color(0xFFE5484D))
            val (s, a) = MushafData.locate(cur!!)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.14f))
                        .clickable { showReciterSheet() }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PIcon("headphones", accent, 14.dp)
                    Txt(Recite.currentReciter.shortAr, size = 11.5.sp, weight = FontWeight.Bold, color = accent, maxLines = 1)
                    PIcon("caret-down", accent, 11.dp)
                }
                Txt(Mushaf.surahName(s) + " " + Mushaf.ar(a) + (if (RecitePlayer.inBasmala.value) " · " + L("البسملة") else ""), Modifier.weight(1f), size = 12.sp, weight = FontWeight.SemiBold, color = t.sub, maxLines = 1)
                RoundIconButton("list", { Nav.push("recite_dl") }, size = 30.dp)
                RoundIconButton("x", { RecitePlayer.stop() }, size = 30.dp)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    val rep = RecitePlayer.repeatAyah
                    RoundIconButton("repeat-once", { RecitePlayer.repeatAyah = !rep }, tint = if (rep) accent else t.sub.copy(alpha = 0.6f), size = 36.dp)
                    RoundIconButton("skip-back", { RecitePlayer.prev() }, size = 40.dp)
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(50)).background(accent).clickable { RecitePlayer.toggle() }, contentAlignment = Alignment.Center) {
                        PIcon(if (RecitePlayer.playing.value) "pause" else "play", Color.White, 28.dp, fill = true)
                    }
                    RoundIconButton("skip-forward", { RecitePlayer.next() }, size = 40.dp)
                    val nx = RecitePlayer.continueNext
                    RoundIconButton("arrows-clockwise", { RecitePlayer.continueNext = !nx }, tint = if (nx) accent else t.sub.copy(alpha = 0.6f), size = 36.dp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt(if (RecitePlayer.repeatAyah) L("تكرار الآية: يعمل") else L("تكرار الآية: متوقف"), size = 11.sp, color = t.sub)
                Txt(if (RecitePlayer.continueNext) L("بعد السورة: التالية") else L("بعد السورة: توقف"), size = 11.sp, color = t.sub)
            }
        }
    }
}

/** v5.1.1: the «download this surah» / «could not play» part of the player, alone (kids mode has no player bar). */
@Composable
fun ReciteNotice(modifier: Modifier = Modifier) {
    val t = tt()
    Recite.ver.intValue
    if (RecitePlayer.needs.value == null && RecitePlayer.error.value == null) return
    CompositionLocalProvider(LocalLayoutDirection provides Lang.direction) {
        Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (t.dark) Color(0xFF1C2228).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.97f)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) { ReciteNoticeBody() }
    }
}

@Composable
private fun ReciteNoticeBody() {
    val t = tt()
    val accent = t.accent
    val needs = RecitePlayer.needs.value
    val err = RecitePlayer.error.value
    val p = needs?.let { Recite.progress[it] }
    Row(verticalAlignment = Alignment.CenterVertically) {
        PIcon(if (needs != null) "cloud-arrow-down" else "warning-circle", if (needs != null) accent else Color(0xFFE5484D), 20.dp); Spacer(Modifier.width(8.dp))
        Txt(when {
            needs != null && p != null -> L("جارٍ تحميل سورة {0}… {1}", Mushaf.surahName(needs), Lang.num((p * 100).toInt()) + Lang.pct)
            needs != null && Recite.currentReciter.partial && !Recite.mossadHas(needs) -> L("القارئ ليس لديه تلاوة لهذه الآيات")
            needs != null && Recite.failed[needs] == true -> L("تعذّر التحميل، تأكد من الإنترنت")
            err != null -> err
            needs != null -> L("سورة {0} غير محمّلة. حمّلها مرة وحدة وتشتغل بدون نت", Mushaf.surahName(needs))
            else -> ""
        }, Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold)
        RoundIconButton("x", { RecitePlayer.stop() }, size = 32.dp)
    }
    if (needs != null) {
        if (p != null) ProgressBar(p, height = 5.dp)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(Recite.currentReciter.shortAr, { showReciterSheet() }, Modifier.weight(1f), icon = "users")
            if (ReciteFeatures.downloads && !(Recite.currentReciter.partial && !Recite.mossadHas(needs))) PrimaryButton(L("تحميل السورة"), { RecitePlayer.error.value = null; Recite.download(needs) { ok -> if (ok && RecitePlayer.needs.value == needs) RecitePlayer.play(MushafData.global(needs, 1)) } }, Modifier.weight(1.2f), icon = "download-simple")
        }
    }
}

/** Top-bar button: read aloud from the stop mark / first ayah on this page. */
fun reciteFrom(g: Int) { if (RecitePlayer.cur.value == null) RecitePlayer.play(g) else RecitePlayer.toggle() }

/** Route "recite_dl": every surah with its audio state (in the app / downloaded / download / delete). */
@Composable
fun ReciteDownloadsScreen() {
    val t = tt()
    Prefs.watch(); Recite.ver.intValue
    Screen(L("تلاوات القرّاء"), icon = "headphones", iconColor = "mushaf", scroll = false) {
        val rec = Recite.currentReciter
        val dl = Recite.downloadedList()
        val total = dl.sumOf { Recite.bytes(it) }
        GCard(Modifier.fillMaxWidth(), onClick = { showReciterSheet() }, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PIcon("headphones", t.accent, 22.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(L("القارئ المختار"), size = 11.5.sp, color = t.sub)
                    Txt(rec.nameAr, size = 16.sp, weight = FontWeight.Bold)
                }
                Txt(L("تغيير القارئ"), size = 13.sp, weight = FontWeight.Bold, color = t.accent)
                Spacer(Modifier.width(4.dp))
                PIcon("caret-down", t.accent, 14.dp)
            }
        }
        Txt(
            if (rec.hasBundled) L("المضمّنة في التطبيق تعمل بدون نت: الفاتحة، الكهف، يس، الملك، وجزء عمّ. وباقي السور تحمّلها مرة وحدة وتبقى على جوالك.")
            else L("تلاوة {0} تُحمّل لكل سورة مرة واحدة وتبقى على جوالك للاستماع بدون نت.", rec.nameAr),
            size = 13.sp, color = t.sub,
        )
        if (dl.isNotEmpty()) Txt(L("المحمّل على جوالك: {0}", Recite.sizeLabel(total)), size = 13.sp, weight = FontWeight.SemiBold, color = t.accent)
        // v5.1.1: «تحميل الكل» — the whole Qur'an for listening without internet, size shown first
        val missing = (1..114).count { !Recite.available(it) }
        val busy = Recite.progress.isNotEmpty()
        if (ReciteFeatures.downloads && (missing > 0 || busy)) {
            if (busy) SecondaryButton(L("إيقاف التحميل") + " (" + Lang.num(Recite.progress.size) + ")", { Recite.stopAll() }, Modifier.fillMaxWidth(), icon = "x")
            else { val mb = Recite.missingMB(); PrimaryButton(L("تحميل الكل للاستماع بدون نت") + " (" + L("{0} م.ب", Lang.num(mb)) + ")",
                {
                    if (runCatching { App.ctx.filesDir.usableSpace }.getOrDefault(Long.MAX_VALUE) < mb * 1_100_000L) Sheets.toast.value = L("المساحة في جوالك ما تكفي، تحتاج تقريبًا {0}", L("{0} م.ب", Lang.num(mb)))
                    else Sheets.confirm(L("تحميل الكل للاستماع بدون نت"), L("يحمّل {0} سورة على جوالك، حجمها تقريبًا {1}. يُفضّل على الواي فاي.", Lang.num(missing), L("{0} م.ب", Lang.num(mb))), L("تحميل")) { Recite.downloadAll() }
                },
                Modifier.fillMaxWidth(), icon = "download-simple") }
        }
        if (Recite.opusBad) {
            Txt(L("التلاوة المضمّنة ما اشتغلت على جوالك، فكل السور تُحمّل مرة وحدة ثم تعمل بدون نت."), size = 12.sp, color = t.sub)
            SecondaryButton(L("جرّب التلاوة المضمّنة مرة ثانية"), { Recite.opusBad = false; Prefs.setInt("recite.opusFails", 0); Recite.ver.intValue++ }, Modifier.fillMaxWidth(), icon = "arrow-counter-clockwise")
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = TabBarSpace)) {
            items((1..114).toList(), key = { it }) { s ->
                val p = Recite.progress[s]
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(Mushaf.ar(s), Modifier.width(34.dp), size = 13.sp, weight = FontWeight.Bold, color = t.sub, align = TextAlign.Center)
                    Column(Modifier.weight(1f)) {
                        Txt(Mushaf.surahName(s), size = 15.sp, weight = FontWeight.SemiBold)
                        Txt(when {
                            rec.partial && !Recite.mossadHas(s) -> L("القارئ ليس لديه تلاوة لهذه الآيات")
                            Recite.useAsset(s) -> L("مضمّنة في التطبيق")
                            p != null -> L("جارٍ التحميل… {0}", Lang.num((p * 100).toInt()) + Lang.pct)
                            Recite.downloaded(s) -> L("محمّلة · {0}", Recite.sizeLabel(Recite.bytes(s)))
                            Recite.failed[s] == true -> L("تعذّر التحميل، تأكد من الإنترنت")
                            else -> L("غير محمّلة")
                        }, size = 12.sp, color = if (Recite.available(s)) Color(0xFF34C759) else t.sub)
                        if (p != null) ProgressBar(p, Modifier.padding(top = 4.dp), height = 4.dp)
                    }
                    when {
                        Recite.useAsset(s) -> PIcon("check-circle", Color(0xFF34C759), 22.dp, fill = true)
                        p != null -> RoundIconButton("x", { Recite.stop(s) }, size = 34.dp)
                        Recite.downloaded(s) -> RoundIconButton("trash", { Recite.delete(s) }, tint = Color(0xFFE5484D), size = 34.dp)
                        ReciteFeatures.downloads && !(rec.partial && !Recite.mossadHas(s)) -> RoundIconButton("download-simple", { Recite.download(s) }, tint = t.accent, size = 34.dp)
                    }
                    Spacer(Modifier.width(4.dp))
                    if (Recite.available(s)) RoundIconButton("play", { Nav.push("mushaf", "sura=$s"); RecitePlayer.play(MushafData.global(s, 1)) }, size = 34.dp)
                }
            }
        }
    }
}


/** v5.3.0: Reciter selector sheet (all 10 verified reciters). */
fun showReciterSheet() {
    Sheets.show { ReciterSheetContent() }
}

@Composable
fun ReciterSheetContent() {
    val t = tt()
    Prefs.watch(); Recite.ver.intValue
    val curId = Recite.reciterId
    Row(verticalAlignment = Alignment.CenterVertically) {
        PIcon("headphones", t.accent, 22.dp)
        Spacer(Modifier.width(8.dp))
        Txt(L("اختيار القارئ"), size = 19.sp, weight = FontWeight.Bold)
    }
    Txt(L("اختر القارئ المفضّل للتلاوة؛ العفاسي مضمّن بـ41 سورة بدون نت وباقي القرّاء يُحمّلون حسب السورة."), size = 12.5.sp, color = t.sub)
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(Recite.allReciters, key = { it.id }) { rec ->
            val sel = rec.id == curId
            val dlCount = Recite.downloadedList(rec.id).size
            val statusTxt = buildString {
                if (rec.partial) append(L("{0} سورة فقط — زر «المتوفر» بجانب الاسم", Lang.num(Recite.mossadSurahs.size)))
                if (rec.hasBundled) append(L("مضمّن 41 سورة"))
                if (dlCount > 0) {
                    if (isNotEmpty()) append(" · ")
                    append(L("{0} سورة محمّلة", Lang.num(dlCount)))
                }
                if (isEmpty()) append(L("تحميل عند الطلب"))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (sel) t.accent.copy(alpha = 0.16f) else t.soft)
                    .clickable { if (Recite.isMossad(rec.id)) NewBadges.openedCurrent("reciter:mossad"); Recite.selectReciter(rec.id); Sheets.close() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Txt(rec.nameAr, size = 15.5.sp, weight = if (sel) FontWeight.Bold else FontWeight.SemiBold, color = if (sel) t.accent else t.fg)
                        if (Recite.isMossad(rec.id) && NewBadges.showsCurrent("reciter:mossad")) NewPill(t.accent)
                    }
                    Txt(statusTxt, size = 12.sp, color = t.sub)
                }
                if (rec.partial) SecondaryButton(L("المتوفر"), { showMossadSheet() }, icon = "list")
                if (sel) PIcon("check-circle", t.accent, 22.dp, fill = true)
            }
        }
    }
}

/** «المتوفر بصوت عبدالرحمن مسعد»: exact surahs/ajza he recorded (side button beside his name). */
fun showMossadSheet() {
    Sheets.show {
        val t = tt()
        Prefs.watch(); Recite.ver.intValue
        Row(verticalAlignment = Alignment.CenterVertically) {
            PIcon("list", t.accent, 22.dp); Spacer(Modifier.width(8.dp))
            Txt(L("المتوفر بصوت عبدالرحمن مسعد"), size = 18.sp, weight = FontWeight.Bold)
        }
        Txt(L("هذه السور والأجزاء فقط متوفرة بصوت عبدالرحمن مسعد، وما عداها: القارئ ليس لديه تلاوة لهذه الآيات."), size = 12.5.sp, color = t.sub)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Recite.mossadSurahs, key = { it.first }) { (s, label, complete) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt(label, size = 15.sp, weight = FontWeight.SemiBold)
                        Txt(L("الجزء {0}", Lang.num(Recite.juzOf(s))) + " · " + if (complete) L("سورة كاملة") else L("مقطع من السورة"), size = 12.sp, color = t.sub)
                    }
                    when {
                        Recite.downloaded(s, Recite.MOSSAD_ID) -> PIcon("check-circle", Color(0xFF34C759), 22.dp, fill = true)
                        Recite.queued[s] == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(L("في الانتظار"), size = 12.sp, color = t.sub)
                            SecondaryButton(L("إلغاء"), { Recite.stop(s) }, icon = "x")
                        }
                        Recite.progress[s] != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(L("جارٍ التحميل… {0}", Lang.num(((Recite.progress[s] ?: 0f) * 100).toInt()) + "٪"), size = 12.sp, color = t.sub)
                            SecondaryButton(L("إلغاء"), { Recite.stop(s) }, icon = "x")
                        }
                        else -> SecondaryButton(if (Recite.failed[s] == true) L("إعادة التنزيل") else L("تنزيل"), { Recite.reciterId = Recite.MOSSAD_ID; Recite.download(s) }, icon = "download-simple")
                    }
                }
            }
        }
    }
}
