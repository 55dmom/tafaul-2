package com.alsalmi.tafaul

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

/** Adhkar / Friday reminder settings (iOS Reminders in MoreView.swift; same keys; times stored as iOS timeIntervalSinceReferenceDate). */
object PRem {
    private const val REF = 978_307_200_000L // 2001-01-01T00:00:00Z
    private fun hm(key: String, dh: Int, dm: Int): Pair<Int, Int> {
        if (!Prefs.has(key)) return dh to dm
        val c = Calendar.getInstance().apply { timeInMillis = REF + (Prefs.double(key) * 1000).toLong() }
        return c.get(Calendar.HOUR_OF_DAY) to c.get(Calendar.MINUTE)
    }
    private fun setHm(key: String, h: Int, m: Int) {
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        Prefs.setDouble(key, (c.timeInMillis - REF) / 1000.0); PNotif.reschedule()
    }
    var morningOn: Boolean get() = Prefs.bool("rem.mOn"); set(v) { Prefs.setBool("rem.mOn", v); PNotif.reschedule() }
    var eveningOn: Boolean get() = Prefs.bool("rem.eOn"); set(v) { Prefs.setBool("rem.eOn", v); PNotif.reschedule() }
    var nightOn: Boolean get() = Prefs.bool("rem.nOn"); set(v) { Prefs.setBool("rem.nOn", v); PNotif.reschedule() }
    var fridayOn: Boolean get() = Prefs.bool("rem.fOn"); set(v) { Prefs.setBool("rem.fOn", v); PNotif.reschedule() }
    val morning get() = hm("rem.m", 6, 0); fun setMorning(h: Int, m: Int) = setHm("rem.m", h, m)
    val evening get() = hm("rem.e", 17, 0); fun setEvening(h: Int, m: Int) = setHm("rem.e", h, m)
    val night get() = hm("rem.n", 22, 30); fun setNight(h: Int, m: Int) = setHm("rem.n", h, m)
    val friday get() = hm("rem.f", 9, 0); fun setFriday(h: Int, m: Int) = setHm("rem.f", h, m)
}

/**
 * Prayer-area notification plan (iOS Notifications.plan): adhkar morning/evening/sleep + Friday (repeating),
 * fasting eve reminders (one-off, max 4 in the next 14 days), «هل صليت X؟» for the next [DAYS] days with
 * actions صليت ✅ / لا / ذكّرني بعد ١٥ دقيقة, and the «افتح التطبيق» renewal notice. Re-planned at launch,
 * boot and every foreground. Other features (habits, khatma, gratitude, goals) plan their own ids.
 */
object PNotif {
    const val DAYS = 10
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val job = Runnable { runCatching { build() } }

    val delayOptions: List<Pair<Int, String>> get() = listOf(15 to L("بعد ١٥ دقيقة من الأذان"), 20 to L("بعد ٢٠ دقيقة من الأذان"), 30 to L("بعد ٣٠ دقيقة من الأذان"),
        45 to L("بعد ٤٥ دقيقة من الأذان"), 60 to L("بعد ساعة من الأذان"), 0 to L("قبل خروج وقت الصلاة بـ١٠ دقائق"))
    fun delayExplain(d: Int): String = if (d == 0)
        L("يصلك «هل صليت؟» قبل خروج وقت كل صلاة بـ١٠ دقائق: الفجر قبل الشروق، والظهر قبل العصر، والعصر قبل المغرب، والمغرب قبل العشاء، والعشاء قبل منتصف الليل.")
        else L("يصلك «هل صليت؟» بعد {0} دقيقة من أذان كل صلاة، ولا يتأخر عن آخر وقتها. لا يصلك عن صلاة سجّلتها قبل وقته.", Lang.num(d))

    /** Debounced re-plan (many settings change together). */
    fun reschedule() { if (!App.ready) return; runCatching { main.removeCallbacks(job); main.postDelayed(job, 400) } }

    fun init() {
        AppHooks.replanReminders += { runCatching { build() } }
        AppHooks.onForeground += { reschedule(); main.postDelayed({ pendingCelebrate() }, 700) }
        Reminders.actions["pr.yes"] = { _, _, extra -> parse(extra)?.let { (day, p) -> PStore.set(p, day, true); Prefs.setStr("pr.celebrate", p.name) } }
        Reminders.actions["pr.no"] = { _, _, extra -> parse(extra)?.let { (day, p) -> PStore.set(p, day, false) } }
        Reminders.actions["pr.later"] = { _, id, extra -> parse(extra)?.let { (_, p) -> snooze(id, p, extra!!) } }
    }

    private fun parse(extra: String?): Pair<Long, PSalah>? = runCatching {
        val (k, i) = extra!!.split('|'); PDay.date(k)!! to PSalah.entries[i.toInt()]
    }.getOrNull()

    private fun checkActions() = listOf(NotifAction("pr.yes", L("صليت ✅")), NotifAction("pr.no", L("لا")), NotifAction("pr.later", L("ذكّرني بعد ١٥ دقيقة")))

    fun snooze(id: String, p: PSalah, extra: String) {
        val base = id.removeSuffix(".later")
        Reminders.at("$base.later", System.currentTimeMillis() + 15 * 60_000L, L("هل صليت {0}؟", p.title), L("اضغط «صليت ✅» لتسجيلها، أو افتح التطبيق."), "prayer", null, checkActions(), extra)
    }

    /** The «نعم» answered from a notification: celebrate on the next app open, as iOS does. */
    fun pendingCelebrate() {
        val n = Prefs.str("pr.celebrate") ?: return
        Prefs.remove("pr.celebrate")
        val p = PSalah.entries.firstOrNull { it.name == n } ?: return
        val s = PStore.fullStreak()
        Celebrate.fire(L("تقبّل الله صلاة {0}", p.title), if (s > 0) L("سلسلة الأيام الكاملة: {0} يوم 🔥", Lang.num(s)) else null)
    }

    val enabled: Boolean get() = runCatching { NotificationManagerCompat.from(App.ctx).areNotificationsEnabled() }.getOrDefault(true)

    /** «اختبار الإشعارات»: one notification 5 seconds from now. */
    fun sendTest(): Boolean {
        if (!enabled) return false
        Reminders.at("test.${System.currentTimeMillis() / 1000}", System.currentTimeMillis() + 5_000L, L("تفاؤل — اختبار ✅"),
            L("الإشعارات تعمل. «هل صليت؟» يصلك بعد كل صلاة في الوقت الذي اخترته."))
        return true
    }

    private class Plan(val id: String, val fire: Long, val title: String, val body: String, val route: String?, val arg: String?, val acts: List<NotifAction> = emptyList(), val extra: String? = null)

    @Synchronized fun build() {
        val now = System.currentTimeMillis(); val today = PDay.today()
        // 1) repeating
        fun daily(on: Boolean, id: String, hm: Pair<Int, Int>, title: String, body: String, route: String?, arg: String?) {
            if (on) Reminders.daily(id, hm.first, hm.second, title, body, route, arg) else if (Reminders.has(id)) Reminders.cancel(id)
        }
        daily(PRem.morningOn, "rem.m", PRem.morning, L("أذكار الصباح 🌅"), L("حان وقت أذكار الصباح، افتحها من «أذكاري»."), "adhkar", "sabah")
        daily(PRem.eveningOn, "rem.e", PRem.evening, L("أذكار المساء 🌙"), L("حان وقت أذكار المساء، افتحها من «أذكاري»."), "adhkar", "masa")
        daily(PRem.nightOn, "rem.n", PRem.night, L("أذكار النوم 🛏️"), L("قبل النوم: أذكار النوم من «أذكاري»."), "adhkar", "nawm")
        if (PRem.fridayOn && !(FridayMode.enabled && FridayMode.on)) PRem.friday.let { Reminders.weekly("rem.fri", Calendar.FRIDAY, it.first, it.second, L("يوم الجمعة 🕌"), L("لا تنسَ قراءة سورة الكهف، والإكثار من الصلاة على النبي ﷺ.")) }
        else if (Reminders.has("rem.fri")) Reminders.cancel("rem.fri")
        FridayMode.plan()          // v4.9.9 «وضع الجمعة»: الكهف + الصلاة على النبي ﷺ ×2 + آخر ساعة قبل المغرب
        AsmaDay.plan()             // v4.9.9 «اسم اليوم» each morning

        // 2) one-off plans
        val plans = ArrayList<Plan>()
        if (PStore.fastReminders) {
            var n = 0
            for (d in 1 until 15) {
                val date = PDay.add(today, d)
                val first = PFastTag.tags(date).firstOrNull { it != PFastTag.shawwal && it != PFastTag.ramadan && it != PFastTag.eid } ?: continue
                val fire = Calendar.getInstance().apply { timeInMillis = PDay.add(date, -1); set(Calendar.HOUR_OF_DAY, 21); set(Calendar.MINUTE, 0) }.timeInMillis
                if (fire <= now) continue
                plans += Plan("fast.${PDay.of(date)}", fire, L("غدًا: {0}", first.title), L("تذكير بصيام التطوع غدًا {0}.", PHijri.string(date, year = false)), "fasting", null)
                if (++n >= 4) break
            }
        }
        val checks = ArrayList<Plan>()
        if (PStore.checkReminders) {
            val ongoing = PProfile.ongoing
            for (d in 0 until DAYS) {
                val date = PDay.add(today, d)
                val t = PStore.times(date + 12 * 3_600_000L) ?: continue
                val tn = PStore.times(PDay.add(date, 1) + 12 * 3_600_000L) ?: continue
                if (PProfile.excused(date) || (ongoing != null && date >= PDay.start(ongoing.start))) continue
                val midnight = t.maghrib + (tn.fajr - t.maghrib) / 2
                val ends = listOf(Triple(PSalah.fajr, t.fajr, t.sunrise), Triple(PSalah.dhuhr, t.dhuhr, t.asr), Triple(PSalah.asr, t.asr, t.maghrib), Triple(PSalah.maghrib, t.maghrib, t.isha), Triple(PSalah.isha, t.isha, midnight))
                val k = PDay.of(date)
                for ((p, start, end) in ends) {
                    if (PStore.prayed(p, date) || PStore.missed(p, date)) continue
                    var fire = if (PStore.checkDelay > 0) start + PStore.checkDelay * 60_000L else end - 10 * 60_000L
                    if (fire >= end) fire = end - 5 * 60_000L
                    if (fire <= now) continue
                    checks += Plan("pray.$k.${p.ordinal}", fire, L("هل صليت {0}؟", p.title), L("اضغط «صليت ✅» لتسجيلها، أو افتح التطبيق."), "prayer", null, checkActions(), "$k|${p.ordinal}")
                }
            }
        }
        checks.sortBy { it.fire }
        if (checks.isNotEmpty() && checks.size >= 20) {
            plans += Plan("renew", checks.last().fire + 20 * 60_000L, Lang.appName, L("افتح التطبيق لتجديد تنبيهات «هل صليت؟» للأيام القادمة 🔄"), null, null)
        }
        val all = checks + plans
        val want = all.map { it.id }.toSet()
        // drop our stale one-offs (a snooze ".later" and a test survive, like iOS)
        Reminders.ids().filter { (it.startsWith("pray.") && !it.endsWith(".later")) || it.startsWith("fast.") || it == "renew" }.filter { it !in want }.forEach { Reminders.cancel(it) }
        for (p in all) Reminders.at(p.id, p.fire, p.title, p.body, p.route, p.arg, p.acts, p.extra)
        Prefs.setLong("notif.until", checks.lastOrNull()?.fire ?: 0L)
        Prefs.setLong("notif.next", checks.firstOrNull()?.fire ?: 0L)
        Prefs.setStr("notif.nextTitle", checks.firstOrNull()?.title ?: "")
        Prefs.setInt("notif.checksPlanned", checks.size)
        runCatching { Adhan.plan(App.ctx) }      // v4.9.6-adhan: city / method / time changes re-arm the adhan too
    }

    val nextCheck: Pair<String, Long>? get() { val t = Prefs.long("notif.next"); return if (t > 0) (Prefs.str("notif.nextTitle") ?: "") to t else null }
    val plannedUntil: Long? get() = Prefs.long("notif.until").takeIf { it > 0 }
}
