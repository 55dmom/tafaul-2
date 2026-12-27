package com.alsalmi.tafaul

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** A notification action button. background=true → handled without opening the app (AppHooks via Reminders.actions). */
data class NotifAction(val id: String, val title: String, val background: Boolean = true)

/**
 * Local reminders (iOS UNUserNotificationCenter equivalent) on AlarmManager.
 * - daily(...) repeats every day at h:m; weekly(...) on a weekday (Calendar.SUNDAY..SATURDAY); at(...) once.
 * - Specs persist (pref "rem.specs") and are re-armed on boot / time change / app update.
 * - Title/body: emoji are stripped automatically (no system emoji anywhere). Plain text only, never Qur'an/hadith.
 * - route: opened when the notification is tapped (Nav.go(route, arg)).
 * - Feature actions: register Reminders.actions["<actionId>"] = { ctx, reminderId, extra -> }.
 */
object Reminders {
    const val CHANNEL = "tafaul.reminders"
    val actions = HashMap<String, (Context, String, String?) -> Unit>()

    data class Spec(val id: String, val kind: String, val time: Long, val hour: Int, val minute: Int, val weekday: Int, val title: String, val body: String,
                    val route: String?, val arg: String?, val acts: List<NotifAction>, val extra: String?) {
        fun json() = JSONObject().put("id", id).put("kind", kind).put("time", time).put("hour", hour).put("minute", minute).put("weekday", weekday).put("title", title).put("body", body)
            .put("route", route ?: "").put("arg", arg ?: "").put("extra", extra ?: "").put("acts", JSONArray(acts.map { JSONObject().put("id", it.id).put("title", it.title).put("bg", it.background) }))
        companion object { fun of(o: JSONObject) = Spec(o.getString("id"), o.getString("kind"), o.optLong("time"), o.optInt("hour"), o.optInt("minute"), o.optInt("weekday"), o.optString("title"), o.optString("body"),
            o.optString("route").ifEmpty { null }, o.optString("arg").ifEmpty { null }, o.optJSONArray("acts")?.let { a -> List(a.length()) { a.getJSONObject(it).let { x -> NotifAction(x.getString("id"), x.getString("title"), x.optBoolean("bg", true)) } } } ?: emptyList(), o.optString("extra").ifEmpty { null }) }
    }

    private fun load(): MutableMap<String, Spec> = runCatching { val a = JSONArray(Prefs.str("rem.specs") ?: "[]"); (0 until a.length()).map { Spec.of(a.getJSONObject(it)) }.associateBy { it.id }.toMutableMap() }.getOrDefault(mutableMapOf())
    private fun save(m: Map<String, Spec>) = Prefs.setStr("rem.specs", JSONArray(m.values.map { it.json() }).toString())

    fun daily(id: String, hour: Int, minute: Int, title: String, body: String, route: String? = null, arg: String? = null, actions: List<NotifAction> = emptyList()) =
        put(Spec(id, "daily", 0, hour, minute, 0, title, body, route, arg, actions, null))
    fun weekly(id: String, weekday: Int, hour: Int, minute: Int, title: String, body: String, route: String? = null, arg: String? = null) =
        put(Spec(id, "weekly", 0, hour, minute, weekday, title, body, route, arg, emptyList(), null))
    fun at(id: String, timeMillis: Long, title: String, body: String, route: String? = null, arg: String? = null, actions: List<NotifAction> = emptyList(), extra: String? = null) {
        if (timeMillis < System.currentTimeMillis() - 60_000) { cancel(id); return }
        put(Spec(id, "once", timeMillis, 0, 0, 0, title, body, route, arg, actions, extra))
    }
    fun cancel(id: String) { val m = load(); m.remove(id); save(m); alarm(App.ctx).cancel(pi(App.ctx, id)) }
    fun cancelPrefix(prefix: String) { val m = load(); m.keys.filter { it.startsWith(prefix) }.forEach { m.remove(it); alarm(App.ctx).cancel(pi(App.ctx, it)) }; save(m) }
    fun ids(): Set<String> = load().keys
    fun has(id: String) = load().containsKey(id)

    private fun put(s: Spec) { val m = load(); m[s.id] = s; save(m); arm(App.ctx, s) }

    fun next(s: Spec, now: Long = System.currentTimeMillis()): Long? = when (s.kind) {
        "once" -> s.time.takeIf { it > now - 60_000 }
        else -> Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); set(Calendar.HOUR_OF_DAY, s.hour); set(Calendar.MINUTE, s.minute)
            if (s.kind == "weekly") { while (get(Calendar.DAY_OF_WEEK) != s.weekday || timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1) }
            else if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }

    private fun alarm(c: Context) = c.getSystemService(AlarmManager::class.java)
    private fun pi(c: Context, id: String) = PendingIntent.getBroadcast(c, id.hashCode(), Intent(c, ReminderReceiver::class.java).setAction("tafaul.REMIND").putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun arm(c: Context, s: Spec) {
        val t = next(s) ?: return
        val am = alarm(c)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, s.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c, s.id))
        }
    }
    /** Re-arm everything (boot, time change, app start). */
    fun rearm(c: Context) { val m = load(); val now = System.currentTimeMillis(); m.values.filter { it.kind == "once" && it.time < now - 60_000 }.forEach { m.remove(it.id) }; save(m); m.values.forEach { arm(c, it) } }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, Emoji.strip(L("التنبيهات")), NotificationManager.IMPORTANCE_HIGH))
    }

    internal fun fire(c: Context, id: String) {
        val m = load(); val s0 = m[id] ?: return
        val s = if (id == AsmaDay.NOTIF_ID) AsmaDay.fresh(s0) else if (id == Wird.NOTIF_ID) Wird.fresh(s0) else s0      // v4.9.9: «اسم اليوم» shows the name of the day it fires on; v5.0 wird: today's pages
        if (!(id == Wird.NOTIF_ID && runCatching { Wird.skipNow() }.getOrDefault(false))) show(c, s)   // v5.0: the wird is done today → quiet
        if (s.kind == "once") { m.remove(id); save(m) } else arm(c, s)
    }

    /** b87: suhur sound channels (default / fajr adhan / silent), chosen in settings. */
    private fun suhurChannel(c: Context, sound: String): String {
        val id = "tafaul.suhur.$sound"
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(id, Emoji.strip(L("تنبيه السحور")), NotificationManager.IMPORTANCE_HIGH)
            when (sound) {
                "silent" -> ch.setSound(null, null)
                "adhan" -> {
                    val res = c.resources.getIdentifier("adhan_malmo_fajr", "raw", c.packageName)
                    if (res != 0) ch.setSound(android.net.Uri.parse("android.resource://${c.packageName}/$res"),
                        android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                }
            }
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return id
    }

    fun show(c: Context, s: Spec) {
        channel(c)
        val chan = if (s.extra?.startsWith("suhur:") == true) suhurChannel(c, s.extra.removePrefix("suhur:")) else CHANNEL
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route", s.route).putExtra("arg", s.arg).putExtra("notif", s.id)
        val b = NotificationCompat.Builder(c, chan).setSmallIcon(R.drawable.ic_stat).setContentTitle(Emoji.strip(s.title)).setContentText(Emoji.strip(s.body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Emoji.strip(s.body))).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(PendingIntent.getActivity(c, s.id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        s.acts.forEachIndexed { i, a ->
            val pi = if (a.background) PendingIntent.getBroadcast(c, (s.id + a.id).hashCode(), Intent(c, ReminderReceiver::class.java).setAction("tafaul.ACTION").putExtra("id", s.id).putExtra("act", a.id).putExtra("extra", s.extra), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                     else PendingIntent.getActivity(c, (s.id + a.id).hashCode(), Intent(open).putExtra("act", a.id).putExtra("extra", s.extra), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, Emoji.strip(a.title), pi)
        }
        runCatching { NotificationManagerCompat.from(c).notify(s.id.hashCode(), b.build()) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        App.init(c)
        when (i.action) {
            "tafaul.REMIND" -> Reminders.fire(c, i.getStringExtra("id") ?: return)
            "tafaul.ACTION" -> {
                val id = i.getStringExtra("id") ?: return
                NotificationManagerCompat.from(c).cancel(id.hashCode())
                Reminders.actions[i.getStringExtra("act")]?.invoke(c, id, i.getStringExtra("extra"))
            }
            else -> { Reminders.rearm(c); AppHooks.replan(c); AppHooks.widgets(c) } // boot / time change / update
        }
    }
}
