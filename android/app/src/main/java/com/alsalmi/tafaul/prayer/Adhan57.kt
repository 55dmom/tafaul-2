package com.alsalmi.tafaul

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs

/* ===================== v4.9.6-adhan (vc57, special build): the adhan at each prayer time ===================== */

/** The muezzins. v5.0.2 (vc64): ONLY freely licensed recordings (Wikimedia Commons, CC0 / CC BY / CC BY-SA) — see assets/licenses/Adhan-recordings.txt
 *  and iosbuild/adhan_lic/SOURCES.md. Audio: res/raw/adhan_<id>.webm. None of the 4 regular voices has its own Fajr recording, so at Fajr the
 *  chosen «أذان الفجر» voice (fajrOnly entries, with «الصلاة خير من النوم») plays. The vc57–63 recordings (no licence) were removed.
 *  The enum names makkah/madinah are kept so old prefs/tests compile; ids changed, so a saved old id falls back to the default. */
enum class AdhanVoice(val id: String, val fajrOnly: Boolean = false) {
    makkah("makkah_haram_maghrib"), madinah("madinah_ejaz215"), synagda("synagda"), andrewler("andrewler"),
    malmo("malmo_fajr", true), ghana("ghana_fajr", true);
    val title: String get() = bidiIsolateLatin(when (this) {
        makkah -> L(ADHAN_T_MAKKAH); madinah -> L(ADHAN_T_MADINAH); synagda -> L(ADHAN_T_SYNAGDA); andrewler -> L(ADHAN_T_ANDREWLER)
        malmo -> L(ADHAN_T_MALMO); ghana -> L(ADHAN_T_GHANA)
    })
    val reciter: String get() = AdhanAudio.reciter(this)
    companion object {
        val regular: List<AdhanVoice> get() = entries.filter { !it.fajrOnly }
        val fajr: List<AdhanVoice> get() = entries.filter { it.fajrOnly }
        fun of(s: String?) = regular.firstOrNull { it.id == s } ?: makkah
        fun fajrOf(s: String?) = fajr.firstOrNull { it.id == s } ?: malmo
    }
}

/** Which file plays, and who recorded it (see assets/licenses/Adhan-recordings.txt). */
object AdhanAudio {
    fun res(c: Context, v: AdhanVoice, fajr: Boolean): Int {
        val r = c.resources
        if (fajr && !v.fajrOnly) {
            r.getIdentifier("adhan_${v.id}_fajr", "raw", c.packageName).takeIf { it != 0 }?.let { return it }
            r.getIdentifier("adhan_${Adhan.fajrVoice.id}", "raw", c.packageName).takeIf { it != 0 }?.let { return it }
        }
        return r.getIdentifier("adhan_${v.id}", "raw", c.packageName)
    }
    /** A Fajr recording plays at Fajr (the voice's own, or the chosen «أذان الفجر»). */
    fun hasFajr(c: Context, v: AdhanVoice) = c.resources.getIdentifier("adhan_${v.id}_fajr", "raw", c.packageName) != 0 ||
        c.resources.getIdentifier("adhan_${Adhan.fajrVoice.id}", "raw", c.packageName) != 0
    fun reciter(v: AdhanVoice): String = bidiIsolateLatin(when (v) {
        AdhanVoice.makkah -> L(ADHAN_R_MAKKAH)
        AdhanVoice.madinah -> L(ADHAN_R_MADINAH)
        AdhanVoice.synagda -> L(ADHAN_R_SYNAGDA)
        AdhanVoice.andrewler -> L(ADHAN_R_ANDREWLER)
        AdhanVoice.malmo -> L(ADHAN_R_MALMO)
        AdhanVoice.ghana -> L(ADHAN_R_GHANA)
    })
}

/** v5.1 (vc65): in an RTL language, each Latin run («3omar Faruq (2012)», «CC BY 3.0», «Adam-synagda») is wrapped in
 *  FIRST STRONG ISOLATE … POP DIRECTIONAL ISOLATE (U+2068 … U+2069) so it keeps its own order inside the Arabic line, and its spaces
 *  become no-break spaces so a run wraps as one piece. */
private val LATIN_RUN = Regex("[A-Za-z0-9][A-Za-z0-9 ._\\-()]*[A-Za-z0-9)]|[A-Za-z0-9]")
fun bidiIsolateLatin(s: String): String = if (!Lang.rtl) s else LATIN_RUN.replace(s) { "\u2068" + it.value.replace(' ', '\u00A0') + "\u2069" }   // no-break spaces: «CC BY 3.0» never splits across lines

object Adhan {
    const val CHANNEL = "tafaul.adhan"
    const val CHANNEL_QUIET = "tafaul.adhan.quiet"
    const val NOTIF_ID = 57057
    private const val RC = 57000
    private const val AHEAD = 2           // alarms kept armed (the next one + a spare)
    private const val STALE_MS = 10 * 60_000L
    /** v58: a prayer that began ≤ 3 min ago and never sounded (clock moved past it, alarm lost/killed) still gets its adhan. */
    const val CATCH_MS = 3 * 60_000L
    /** The wall clock (tests replace it to simulate a manual clock change). */
    @JvmStatic var clock: () -> Long = { System.currentTimeMillis() }

    var on: Boolean get() = Prefs.bool("adhan.on", true); set(v) { Prefs.setBool("adhan.on", v); replan() }
    var voice: AdhanVoice get() = AdhanVoice.of(Prefs.str("adhan.voice")); set(v) { Prefs.setStr("adhan.voice", v.id) }
    /** v5.0.2: the Fajr adhan (with «الصلاة خير من النوم») used when the chosen muezzin has no Fajr recording of his own. */
    var fajrVoice: AdhanVoice get() = AdhanVoice.fajrOf(Prefs.str("adhan.fajrVoice")); set(v) { if (v.fajrOnly) Prefs.setStr("adhan.fajrVoice", v.id) }
    /** Play even when the phone is on silent / vibrate / Do-Not-Disturb (off = a silent notification then). */
    var ignoreSilent: Boolean get() = Prefs.bool("adhan.ignoreSilent", false); set(v) { Prefs.setBool("adhan.ignoreSilent", v) }
    fun enabled(p: PSalah) = p != PSalah.sunrise && Prefs.bool("adhan.p.${p.name}", true)
    fun setEnabled(p: PSalah, v: Boolean) { Prefs.setBool("adhan.p.${p.name}", v); replan() }

    fun init() {
        AppHooks.replanReminders += { c -> runCatching { plan(c) } }
        AppHooks.onForeground += { c -> runCatching { plan(c) } }
        AppHooks.onInit += { c -> runCatching { watchClock(c) } }
    }

    /** v58: while the app's process is alive, hear every minute tick and every manual clock / zone change directly
     *  (a context-registered receiver gets these even when a phone's launch manager — Huawei, Xiaomi — blocks the manifest one),
     *  and re-arm whenever the armed adhan no longer matches the clock. */
    var watching = false
    fun watchClock(c: Context) {
        if (watching) return
        val f = IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED) }
        androidx.core.content.ContextCompat.registerReceiver(c.applicationContext, object : BroadcastReceiver() {
            override fun onReceive(cx: Context, i: Intent) { runCatching { if (i.action == Intent.ACTION_TIME_TICK) tick(cx) else plan(cx) } }
        }, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        watching = true
    }
    /** One minute passed: re-arm only when what is armed is not what the clock now expects. */
    fun tick(c: Context) {
        if (!on) return
        val now = clock()
        val exp = upcoming(now, 1, PStore.location, PStore.method, PStore.madhab, ::enabled).firstOrNull()?.second ?: 0L
        if (exp != Prefs.long("adhan.next") || justPassed(now) != null) plan(c)
    }
    /** An enabled prayer that began within [CATCH_MS] before [now] and has not sounded yet. */
    fun justPassed(now: Long): Pair<PSalah, Long>? =
        upcoming(now - CATCH_MS, 1, PStore.location, PStore.method, PStore.madhab, ::enabled).firstOrNull()
            ?.takeIf { it.second <= now && Prefs.str("adhan.last") != "${it.first.name}|${it.second}" }
    fun replan() { if (App.ready) runCatching { plan(App.ctx) } }

    /** The next [n] adhans after [now] for a place/method — pure, used by plan() and the tests. */
    fun upcoming(now: Long, n: Int, loc: PLoc, method: PMethod, madhab: PMadhab, ok: (PSalah) -> Boolean = { true }): List<Pair<PSalah, Long>> {
        val out = ArrayList<Pair<PSalah, Long>>()
        val cal = Calendar.getInstance(loc.timeZone).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -1); set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }
        for (d in 0 until 5 + n) {
            val t = PCalc.times(cal.timeInMillis, loc, method, madhab)
            if (t != null) for (p in PSalah.five) { val x = t.time(p); if (x > now && ok(p)) out += p to x }
            if (out.size >= n + 6) break
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return out.distinctBy { it.second }.sortedBy { it.second }.take(n)
    }

    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)
    private fun pi(c: Context, i: Int, p: PSalah?, t: Long) = PendingIntent.getBroadcast(c, RC + i,
        Intent(c, AdhanReceiver::class.java).setAction(ACTION_FIRE).apply { if (p != null) { putExtra("p", p.name); putExtra("t", t) } },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun exactAllowed(c: Context): Boolean = Build.VERSION.SDK_INT < 31 || runCatching { am(c).canScheduleExactAlarms() }.getOrDefault(true)

    /** Arm the next adhans (called at launch, foreground, boot, time/zone change, settings and city changes, and after each adhan). */
    @Synchronized fun plan(c: Context) {
        val m = am(c)
        for (i in 0..AHEAD) runCatching { m.cancel(pi(c, i, null, 0)) }
        if (!on) { Prefs.setLong("adhan.next", 0); return }
        val now = clock()
        // always relative to the wall clock as it is NOW (a manual change backwards or forwards re-targets the nearest prayer)
        val list = upcoming(now, AHEAD, PStore.location, PStore.method, PStore.madhab, ::enabled)
        val show = PendingIntent.getActivity(c, RC + 50, Intent(c, MainActivity::class.java).putExtra("route", "adhan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        list.forEachIndexed { i, (p, t) ->
            runCatching {
                if (exactAllowed(c)) m.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), pi(c, i, p, t))
                else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, i, p, t))
            }
        }
        // the clock was moved just past a prayer (or its alarm was lost): sound it now, through an alarm so Android lets the service start
        justPassed(now)?.let { (p, t) ->
            runCatching {
                if (exactAllowed(c)) m.setAlarmClock(AlarmManager.AlarmClockInfo(now + 1_000L, show), pi(c, AHEAD, p, t))
                else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + 1_000L, pi(c, AHEAD, p, t))
            }
        }
        Prefs.setLong("adhan.next", list.firstOrNull()?.second ?: 0L)
        Prefs.setStr("adhan.nextP", list.firstOrNull()?.first?.name ?: "")
        Prefs.setLong("adhan.plannedAt", now)
    }
    val next: Pair<PSalah, Long>? get() {
        val t = Prefs.long("adhan.next"); val p = PSalah.entries.firstOrNull { it.name == Prefs.str("adhan.nextP") }
        return if (t > clock() - 60_000 && p != null) p to t else null
    }

    /** The alarm fired: play (or show quietly), then arm the next ones. */
    @Synchronized fun fired(c: Context, pName: String?, t: Long, now: Long = clock()): Boolean {
        val p = PSalah.entries.firstOrNull { it.name == pName }
        val key = "$pName|$t"
        val fresh = now - t in -2 * 60_000L..STALE_MS          // early by ≤2 min (clock nudged) … late by ≤10 min
        val play = p != null && on && enabled(p) && fresh && Prefs.str("adhan.last") != key
        if (play) { Prefs.setStr("adhan.last", key); start(c, p!!, test = false, t = t) }
        else if (p != null && on && enabled(p) && !fresh && Prefs.str("adhan.last") != key) log(p, t, "late")
        plan(c)
        return play
    }

    fun start(c: Context, p: PSalah, test: Boolean, t: Long = clock()) {
        val i = Intent(c, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY).putExtra("p", p.name).putExtra("test", test).putExtra("t", t)
        runCatching { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) }
            .onFailure {
                // Android refused to start the service (background-start rule / launch manager): at least tell the person
                log(p, t, "blocked")
                runCatching {
                    channels(c)
                    val open = PendingIntent.getActivity(c, RC + 51, Intent(c, MainActivity::class.java).putExtra("route", "adhan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    NotificationManagerCompat.from(c).notify(NOTIF_ID + 1, NotificationCompat.Builder(c, CHANNEL_QUIET).setSmallIcon(R.drawable.ic_stat)
                        .setContentTitle(Emoji.strip(title(p))).setContentText(Emoji.strip(L(ADHAN_BLOCKED_TEXT))).setContentIntent(open).setAutoCancel(true)
                        .setPriority(NotificationCompat.PRIORITY_HIGH).build())
                }
            }
    }

    /** v58: the last few adhan events (shown in «الأذان» as «آخر أذان», so a missed one says why). */
    fun log(p: PSalah, t: Long, code: String) {
        val line = "${clock()}|${p.name}|$t|$code"
        Prefs.setStr("adhan.log", (listOf(line) + Prefs.str("adhan.log").orEmpty().split('\n').filter { it.isNotBlank() }).take(5).joinToString("\n"))
    }
    data class Event(val at: Long, val p: PSalah, val t: Long, val code: String)
    val events: List<Event> get() = Prefs.str("adhan.log").orEmpty().split('\n').mapNotNull { l ->
        val a = l.split('|'); if (a.size < 4) null else runCatching { Event(a[0].toLong(), PSalah.valueOf(a[1]), a[2].toLong(), a[3]) }.getOrNull() }
    fun eventText(code: String): String = L(when (code) {
        "played" -> "اشتغل الأذان"; "test" -> "تجربة"; "silent" -> "بدون صوت: الجوال على الصامت أو الهزاز"; "dnd" -> "بدون صوت: «عدم الإزعاج» مفعّل"
        "call" -> "بدون صوت: كنت في مكالمة"; "late" -> "وصل التنبيه متأخراً فلم يُشغَّل"; "blocked" -> "منع الجوال تشغيل الأذان"; else -> code })
    fun stop(c: Context) { runCatching { c.startService(Intent(c, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)) } }

    /** Silent / vibrate / Do-Not-Disturb / in a call → a notification without sound (unless «يؤذن حتى في الوضع الصامت»).
     *  A test («تجربة الأذان الآن») always sounds, except during a call. Returns the reason, or null to play. */
    fun quietReason(c: Context, test: Boolean = false): String? {
        val audio = c.getSystemService(AudioManager::class.java)
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) return "call"
        if (ignoreSilent || test) return null
        if (dndOn(c)) return "dnd"
        return if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) "silent" else null
    }
    fun quietNow(c: Context): Boolean = quietReason(c) != null
    fun dndOn(c: Context): Boolean {
        val f = runCatching { c.getSystemService(NotificationManager::class.java).currentInterruptionFilter }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }
    fun isHuawei(): Boolean = Build.MANUFACTURER.lowercase().let { it.contains("huawei") || it.contains("honor") } || Build.BRAND.lowercase().let { it.contains("huawei") || it.contains("honor") }
    /** Huawei / Honor «تشغيل التطبيقات» (App launch) screen, else the app's own settings page. */
    fun openAutoStart(c: Context) {
        val tries = listOf(
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.hihonor.systemmanager" to "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity")
        for ((pkg, cls) in tries) {
            val ok = runCatching { c.startActivity(Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (ok) return
        }
        runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun requestBattery(c: Context) {
        runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun channels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, Emoji.strip(L("الأذان")), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_QUIET, Emoji.strip(L("الأذان (بدون صوت)")), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(true) })
    }

    fun title(p: PSalah) = L("حان الآن وقت صلاة {0}", p.title)

    /** «الفجر · غداً الأحد 1/11 · 5:04 ص» — the day is always shown so a clock moved without its date is visible. */
    fun nextText(n: Pair<PSalah, Long>, now: Long = clock()): String {
        val tz = PStore.location.timeZone
        fun dayNo(x: Long) = Calendar.getInstance(tz).run { timeInMillis = x; get(Calendar.YEAR) * 400 + get(Calendar.DAY_OF_YEAR) }
        val date = java.text.SimpleDateFormat("d/M", Lang.numberLocale()).apply { timeZone = tz }.format(Date(n.second))
        val day = when (dayNo(n.second) - dayNo(now)) { 0 -> L("اليوم"); 1 -> L("غداً"); else -> "" }
        return n.first.title + " · " + (if (day.isEmpty()) date else "$day $date") + " · " + PrayerApi.timeText(n.second, ampm = true)
    }

    const val ACTION_FIRE = "tafaul.ADHAN"
}

class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        App.init(c)
        when (i.action) {
            Adhan.ACTION_FIRE -> Adhan.fired(c, i.getStringExtra("p"), i.getLongExtra("t", 0L))
            else -> Adhan.plan(c)
        }
    }
}

/** Plays the whole adhan on the alarm stream in a foreground service; «إيقاف», volume-down, or the power button stop it. */
class AdhanService : Service() {
    companion object {
        const val ACTION_PLAY = "tafaul.adhan.PLAY"
        const val ACTION_STOP = "tafaul.adhan.STOP"
        @Volatile var playing: String? = null
            private set
    }
    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private var focus: AudioFocusRequest? = null
    private var started = 0L
    private val main = Handler(Looper.getMainLooper())
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (System.currentTimeMillis() - started > 1500) finish() }
    }
    private var screenReg = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        App.init(this)
        if (intent?.action == ACTION_STOP) { finish(); return START_NOT_STICKY }
        val p = PSalah.entries.firstOrNull { it.name == intent?.getStringExtra("p") } ?: PSalah.dhuhr
        val test = intent?.getBooleanExtra("test", false) == true
        val t = intent?.getLongExtra("t", 0L) ?: 0L
        Adhan.channels(this)
        val n = notification(p, quiet = false)
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Adhan.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(Adhan.NOTIF_ID, n)
        }
        val why = Adhan.quietReason(this, test)
        if (why != null) {
            // no sound: leave a quiet notification «حان الآن وقت صلاة …» and end
            Adhan.log(p, t, why)
            stopForegroundCompat()
            runCatching { NotificationManagerCompat.from(this).notify(Adhan.NOTIF_ID + 1, notification(p, quiet = true)) }
            stopSelf(); return START_NOT_STICKY
        }
        play(p)
        Adhan.log(p, t, if (playing == null) "blocked" else if (test) "test" else "played")
        return START_NOT_STICKY
    }

    private fun play(p: PSalah) {
        release()
        val v = Adhan.voice
        val res = AdhanAudio.res(this, v, p == PSalah.fajr)
        if (res == 0) { finish(); return }
        started = System.currentTimeMillis()
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val audio = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).setOnAudioFocusChangeListener { }.build()
            runCatching { audio.requestAudioFocus(focus!!) }
        }
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                val afd = resources.openRawResourceFd(res)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length); afd.close()
                setWakeMode(this@AdhanService, PowerManager.PARTIAL_WAKE_LOCK)
                setOnCompletionListener { finish() }
                setOnErrorListener { _, _, _ -> finish(); true }
                prepare(); start()
            }
        }.getOrNull()
        if (player == null) { finish(); return }
        playing = p.name
        // volume-down stops (a session that owns the volume keys while it plays); volume-up raises the alarm volume
        session = runCatching {
            MediaSession(this, "tafaul-adhan").apply {
                setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                    override fun onAdjustVolume(direction: Int) {
                        if (direction < 0) finish() else if (direction > 0) runCatching { audio.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                    }
                })
                setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).setActions(PlaybackState.ACTION_STOP or PlaybackState.ACTION_PAUSE).build())
                setCallback(object : MediaSession.Callback() { override fun onStop() { finish() }; override fun onPause() { finish() } })
                isActive = true
            }
        }.getOrNull()
        runCatching { registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF)); screenReg = true }
        main.postDelayed({ finish() }, 8 * 60_000L)   // safety net: never longer than 8 minutes
    }

    private fun notification(p: PSalah, quiet: Boolean): Notification {
        val open = PendingIntent.getActivity(this, 57101, Intent(this, MainActivity::class.java).putExtra("route", "prayer").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 57102, Intent(this, AdhanService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, if (quiet) Adhan.CHANNEL_QUIET else Adhan.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(Emoji.strip(Adhan.title(p)))
            .setContentText(Emoji.strip(if (quiet) L("الجوال على الوضع الصامت، فلم يُشغَّل صوت الأذان.") else Adhan.voice.title + " · " + Adhan.voice.reciter))
            .setContentIntent(open).setCategory(if (quiet) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (quiet) b.setAutoCancel(true)
        else b.setOngoing(true).setDeleteIntent(stop).addAction(0, L("إيقاف"), stop)
        return b.build()
    }

    private fun stopForegroundCompat() {
        runCatching { if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true) }
    }

    private fun release() {
        main.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }; runCatching { player?.release() }; player = null
        runCatching { session?.isActive = false; session?.release() }; session = null
        if (screenReg) { runCatching { unregisterReceiver(screenOff) }; screenReg = false }
        if (Build.VERSION.SDK_INT >= 26) focus?.let { f -> runCatching { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(f) } }
        focus = null; playing = null
    }

    private fun finish() { release(); stopForegroundCompat(); stopSelf() }
    override fun onDestroy() { release(); super.onDestroy() }
}

/** ▶ preview in settings (media stream, inside the app only). */
object AdhanPreview {
    private var mp: MediaPlayer? = null
    val playing = mutableStateOf<String?>(null)
    fun toggle(c: Context, v: AdhanVoice) {
        val was = playing.value
        stop()
        if (was == v.id) return
        val res = AdhanAudio.res(c, v, false).takeIf { it != 0 } ?: return
        mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                val afd = c.resources.openRawResourceFd(res); setDataSource(afd.fileDescriptor, afd.startOffset, afd.length); afd.close()
                setOnCompletionListener { stop() }
                prepare(); start()
            }
        }.getOrNull()
        if (mp != null) playing.value = v.id
    }
    fun stop() { runCatching { mp?.stop() }; runCatching { mp?.release() }; mp = null; playing.value = null }
}

// ───────────────────────────── «الأذان» settings screen ─────────────────────────────

@Composable
fun AdhanScreen() {
    Prefs.watch()
    val t = tt(); val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { AdhanPreview.stop() } }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) openAppNotificationSettings(ctx); tick++ }
    // v58: re-arm against the clock as it is now every time this screen is open, and refresh the line every 20 s
    LaunchedEffect(Unit) { runCatching { Adhan.plan(ctx) }; while (true) { kotlinx.coroutines.delay(20_000); runCatching { Adhan.tick(ctx) }; tick++ } }
    Screen(L("الأذان"), icon = "speaker-high", iconColor = "green") {
        key(tick) {
            GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
                ToggleRow(L("الأذان في وقت كل صلاة"), Adhan.on, { Adhan.on = it; tick++ }, subtitle = L("بصوت المؤذن الذي تختاره، حسب مدينتك وطريقة الحساب"), icon = "speaker-high", iconColor = "green")
                if (Adhan.on) {
                    Hr()
                    val n = Adhan.next
                    PickRow(L("الأذان القادم"), if (n == null) "—" else Adhan.nextText(n), "alarm", "orange") {}
                    Txt(L("حسب مدينة {0}", L(PStore.location.name)), size = 12.sp, color = t.sub, modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp))
                    Adhan.events.firstOrNull()?.let { e ->
                        Hr()
                        PickRow(L("آخر أذان"), e.p.title + " " + PrayerApi.timeText(e.at, ampm = true) + " · " + Adhan.eventText(e.code), "clock", if (e.code == "played" || e.code == "test") "green" else "red") {}
                    }
                }
            }
            AdhanWarnings(ctx, onAskNotif = { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) else openAppNotificationSettings(ctx) }) { tick++ }
        }

        SectionTitle(L("المؤذن"), icon = "microphone", color = "indigo")
        val playingId by AdhanPreview.playing
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            val cur = Adhan.voice
            AdhanVoice.regular.forEachIndexed { i, v ->
                if (i > 0) Hr()
                AdhanVoiceRow(v, v == cur, playingId == v.id, { Adhan.voice = v; tick++ }) { AdhanPreview.toggle(ctx, v) }
            }
        }
        SectionTitle(L(ADHAN_FAJR_TITLE), icon = "sun-horizon", color = "orange")     // v5.0.2
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            val curF = Adhan.fajrVoice
            AdhanVoice.fajr.forEachIndexed { i, v ->
                if (i > 0) Hr()
                AdhanVoiceRow(v, v == curF, playingId == v.id, { Adhan.fajrVoice = v; tick++ }) { AdhanPreview.toggle(ctx, v) }
            }
        }
        Txt(L(ADHAN_NOTE_FAJR), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))

        SectionTitle(L("الصلوات"), icon = "mosque", color = "teal")
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            PSalah.five.forEach { p -> ToggleRow(p.title, Adhan.enabled(p), { Adhan.setEnabled(p, it); tick++ }, icon = p.sf, iconColor = "teal", enabled = Adhan.on) }
        }

        SectionTitle(L("الصوت"), icon = "speaker-high", color = "orange")
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            ToggleRow(L("يؤذن حتى في الوضع الصامت وعدم الإزعاج"), Adhan.ignoreSilent, { Adhan.ignoreSilent = it; tick++ }, icon = "bell-slash", iconColor = "red")
            Hr()
            ListRow(L("تجربة الأذان الآن"), "play", "green", subtitle = L("يشتغل الأذان كما سيشتغل في وقت الصلاة"), onClick = { Adhan.start(ctx, Adhan.next?.first ?: PSalah.dhuhr, test = true) })
        }
        Txt(L(ADHAN_NOTE_VOLUME),
            size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
        Txt(L(ADHAN_NOTE_OEM),
            size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
private fun AdhanVoiceRow(v: AdhanVoice, selected: Boolean, playing: Boolean, onPick: () -> Unit, onPlay: () -> Unit) {
    val t = tt()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(clickMod(onPick)).padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PIcon(if (selected) "check-circle" else "circle", if (selected) t.accent else t.sub, 26.dp, fill = selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(v.title, size = 16.sp, weight = FontWeight.SemiBold)
            Txt(v.reciter, size = 13.sp, color = t.sub)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (playing) t.accent else t.soft).then(clickMod(onPlay)), contentAlignment = Alignment.Center) {
            PIcon(if (playing) "stop" else "play", if (playing) t.onAccent else t.accent, 20.dp, fill = true)
        }
    }
}

@Composable
private fun AdhanWarnings(ctx: Context, onAskNotif: () -> Unit, changed: () -> Unit) {
    if (!Adhan.on) return
    val notifOk = PNotif.enabled
    val exactOk = Adhan.exactAllowed(ctx)
    val pm = ctx.getSystemService(PowerManager::class.java)
    val batteryOk = runCatching { pm.isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(true)
    val audio = ctx.getSystemService(android.media.AudioManager::class.java)
    val silent = !Adhan.ignoreSilent && runCatching { audio.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL }.getOrDefault(false)
    val dnd = !Adhan.ignoreSilent && Adhan.dndOn(ctx)
    val vol0 = runCatching { audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM) == 0 }.getOrDefault(false)
    val huawei = Adhan.isHuawei()
    GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
        var any = false
        fun sep() { any = true }
        if (!notifOk) { ListRow(L("اسمح بالإشعارات ليظهر زر «إيقاف» مع الأذان"), "bell-slash", "red", onClick = onAskNotif); sep() }
        if (!exactOk) { if (any) Hr(); ListRow(L("اسمح بـ«المنبّهات والتذكيرات» ليؤذن في الوقت بالضبط"), "alarm", "orange", onClick = {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; changed()
        }); sep() }
        if (!batteryOk) { if (any) Hr(); ListRow(L("استثنِ تفاؤل من توفير البطارية حتى لا يتأخر الأذان"), "battery-warning", "yellow", onClick = { Adhan.requestBattery(ctx); changed() }); sep() }
        if (huawei) { if (any) Hr(); ListRow(L(ADHAN_HUAWEI_TITLE), "lightning", "red", subtitle = L(ADHAN_HUAWEI_STEPS), onClick = { Adhan.openAutoStart(ctx); changed() }); sep() }
        if (silent || dnd) { if (any) Hr(); ListRow(L(if (dnd) ADHAN_DND_WARN else ADHAN_SILENT_WARN), "bell-slash", "orange", onClick = { Adhan.ignoreSilent = true; changed() }); sep() }
        if (vol0) { if (any) Hr(); ListRow(L("صوت المنبّه في جوالك على الصفر، ارفعه ليُسمع الأذان"), "speaker-high", "orange", onClick = {
            runCatching { audio.adjustStreamVolume(android.media.AudioManager.STREAM_ALARM, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI) }; changed()
        }); sep() }
        if (!any) ListRow(L("جاهز ليؤذن في وقته"), "check-circle", "green", subtitle = L("الإشعارات والمنبّهات والصوت كلها مسموحة"))
    }
}

const val ADHAN_BLOCKED_TEXT = "لم يسمح الجوال بتشغيل الأذان. افتح تفاؤل ← الإعدادات ← «الأذان» لتعرف السبب."
const val ADHAN_HUAWEI_TITLE = "جوالات هواوي وهونر: فعّل «التشغيل التلقائي» لتفاؤل"
const val ADHAN_HUAWEI_STEPS = "الإعدادات ← التطبيقات ← تشغيل التطبيقات ← تفاؤل ← إدارة يدوية، وفعّل: التشغيل التلقائي، والتشغيل الثانوي، والتشغيل في الخلفية."
const val ADHAN_SILENT_WARN = "الجوال على الصامت أو الهزاز: يصلك إشعار بدون صوت. اضغط هنا ليؤذن حتى في الوضع الصامت"
const val ADHAN_DND_WARN = "«عدم الإزعاج» مفعّل: يصلك إشعار بدون صوت. اضغط هنا ليؤذن حتى في وضع عدم الإزعاج"
const val ADHAN_T_MAKKAH = "المسجد الحرام — مكة المكرمة"
const val ADHAN_R_MAKKAH = "أذان المغرب، تسجيل 3omar Faruq (2012) · CC BY 3.0"
const val ADHAN_T_MADINAH = "المسجد النبوي — المدينة المنورة"
const val ADHAN_R_MADINAH = "تسجيل ejaz215 حسب وصفه · CC BY 3.0"
const val ADHAN_T_SYNAGDA = "مؤذن — تسجيل Adam-synagda"
const val ADHAN_R_SYNAGDA = "ملكية عامة · CC0"
const val ADHAN_T_ANDREWLER = "مؤذن — تسجيل Andrewler"
const val ADHAN_R_ANDREWLER = "رخصة حرة · CC BY-SA 4.0"
const val ADHAN_T_MALMO = "المركز الإسلامي في مالمو — السويد"
const val ADHAN_R_MALMO = "المؤذن بسيم عزمي · CC BY 3.0"
const val ADHAN_T_GHANA = "غانا — رمضان 2026"
const val ADHAN_R_GHANA = "تسجيل daSupremo · CC BY-SA 4.0"
const val ADHAN_FAJR_TITLE = "أذان الفجر"
const val ADHAN_NOTE_FAJR = "اضغط ▶ لتسمع الأذان، واضغط ■ لإيقافه. في الفجر يُرفع «أذان الفجر» الذي تختاره، وفيه «الصلاة خير من النوم». كل التسجيلات برخص حرة، ومصادرها في «المصادر والتراخيص»."
const val ADHAN_NOTE_VOLUME = "صوت الأذان يتبع مستوى «صوت المنبّه» في جوالك. لإيقافه: اضغط «إيقاف» في الإشعار، أو زر خفض الصوت، أو زر التشغيل. إذا كان الجوال على الصامت أو «عدم الإزعاج» يصلك إشعار بدون صوت، إلا إذا فعّلت الخيار أعلاه."
const val ADHAN_NOTE_OEM = "في بعض الجوالات (شاومي، هواوي، أوبو، سامسونج…) فعّل «التشغيل التلقائي» لتطبيق تفاؤل واستثنه من «توفير البطارية»، حتى لا يتأخر الأذان أو يتوقف."
