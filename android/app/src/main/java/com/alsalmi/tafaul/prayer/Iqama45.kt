package com.alsalmi.tafaul

import org.json.JSONObject

/* v4.5 — iqama countdown + time since the previous prayer (port of Shared/Iqama45.swift).
 * After a prayer's adhan the counter counts down to its iqama (adhan + N minutes); after the iqama it counts down to the
 * next prayer and shows how long ago the previous one began («مضى على العصر ٠:٤٢»). Sunrise is not a prayer.
 * Defaults: Fajr 25, Dhuhr 20, Asr 20, Maghrib 10, Isha 20 minutes; the dashboard overrides per prayer
 * (config "iqama": {"fajr": 25, …} or flat "iqama_fajr": 25; 0 = no iqama phase). Friday Dhuhr uses the Dhuhr offset. */

object IqamaOffsets {
    val defaults = mapOf("fajr" to 25, "dhuhr" to 20, "asr" to 20, "maghrib" to 10, "isha" to 20)
    val range = 0..120

    fun minutes(key: String, o: Map<String, Int>): Int = o[key]?.takeIf { it in range } ?: defaults[key] ?: 0

    /** {"fajr": 25, …} and/or {"iqama_fajr": 25, …} (numbers or numeric strings); anything else is ignored. */
    fun parse(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val out = HashMap<String, Int>()
        obj.keys().forEach { raw ->
            val k = if (raw.startsWith("iqama_")) raw.drop(6) else raw
            if (k !in defaults) return@forEach
            val n: Int? = when (val v = obj.opt(raw)) {
                is Int -> v
                is Long -> v.toInt()
                is Double -> if (v == Math.floor(v)) v.toInt() else null
                is String -> v.trim().toIntOrNull()
                else -> null
            }
            if (n != null && n in range) out[k] = n
        }
        return out
    }

    /** The dashboard's overrides as last saved (read by the Home card and the widgets). */
    val stored: Map<String, Int> get() = runCatching { Prefs.str("iqama")?.let { parse(JSONObject(it)) } }.getOrNull() ?: emptyMap()

    /** Save the overrides from the latest config; true when they changed. */
    fun save(o: Map<String, Int>): Boolean {
        if (o == stored) return false
        Prefs.setStr("iqama", if (o.isEmpty()) null else JSONObject(o as Map<*, *>).toString())
        return true
    }
}

sealed class PrayerPhase {
    /** Between the adhan of [prayer] and its iqama at [iqama]. */
    data class Iqama(val prayer: PrayerTime, val iqama: Long) : PrayerPhase()
    /** Counting down to [next]; [previous] began earlier (null when unknown). */
    data class Next(val next: PrayerTime, val previous: PrayerTime?) : PrayerPhase()

    val end: Long get() = when (this) { is Iqama -> iqama; is Next -> next.time }
}

object PrayerCounter {
    private const val DAY = 86_400_000L
    /** Test hook: the Home card's clock (null = real time). */
    @Volatile var nowOverride: Long? = null

    /** The last obligatory prayer whose adhan is at or before [now] (sunrise skipped), looking back up to two days. */
    fun previous(now: Long, day: (Long) -> List<PrayerTime>): PrayerTime? {
        for (off in 0 downTo -2) day(now + off * DAY).filter { it.key != "sunrise" }.lastOrNull { it.time <= now }?.let { return it }
        return null
    }
    /** The first obligatory prayer whose adhan is after [now], looking ahead up to two days. */
    fun next(now: Long, day: (Long) -> List<PrayerTime>): PrayerTime? {
        for (off in 0..2) day(now + off * DAY).filter { it.key != "sunrise" }.firstOrNull { it.time > now }?.let { return it }
        return null
    }

    /** The pure state machine (unit-tested). */
    fun phase(now: Long, previous: PrayerTime?, next: PrayerTime?, minutes: (String) -> Int): PrayerPhase? {
        if (previous != null) {
            val m = minutes(previous.key)
            if (m > 0) {
                var iq = previous.time + m * 60_000L
                if (next != null && next.time < iq) iq = next.time          // never runs into the next adhan
                if (now < iq) return PrayerPhase.Iqama(previous, iq)
            }
        }
        return next?.let { PrayerPhase.Next(it, previous) }
    }

    fun phase(now: Long, overrides: Map<String, Int>, day: (Long) -> List<PrayerTime>): PrayerPhase? =
        phase(now, previous(now, day), next(now, day)) { IqamaOffsets.minutes(it, overrides) }

    /** The Home card's day source (the saved place/method), as PrayerTime rows. */
    fun storeDay(t: Long): List<PrayerTime> = PrayerApi.day(t)

    /** v4.6: «١:٠٧:٢٣» — hours:minutes:seconds (live, ticks every second) in the app language's digits. */
    fun hoursMinutesSeconds(ms: Long): String {
        val total = maxOf(0L, ms / 1000L); val h = total / 3600; val m = (total % 3600) / 60; val sec = total % 60
        val loc = runCatching { Lang.numberLocale() }.getOrDefault(java.util.Locale.ENGLISH)
        val nf = java.text.NumberFormat.getIntegerInstance(loc).apply { isGroupingUsed = false }
        val nf2 = java.text.NumberFormat.getIntegerInstance(loc).apply { minimumIntegerDigits = 2; isGroupingUsed = false }
        return nf.format(h) + ":" + nf2.format(m) + ":" + nf2.format(sec)
    }

    /** «٠:٤٢» — hours:minutes in the app language's digits. */
    fun hoursMinutes(ms: Long): String {
        val total = maxOf(0L, ms / 60_000L); val h = total / 60; val m = total % 60
        val loc = runCatching { Lang.numberLocale() }.getOrDefault(java.util.Locale.ENGLISH)
        val nf = java.text.NumberFormat.getIntegerInstance(loc).apply { isGroupingUsed = false }
        val nf2 = java.text.NumberFormat.getIntegerInstance(loc).apply { minimumIntegerDigits = 2; isGroupingUsed = false }
        return nf.format(h) + ":" + nf2.format(m)
    }
}
