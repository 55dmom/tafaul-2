package com.alsalmi.tafaul

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

/** Ticks every second (Home card countdown). */
@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) { while (true) { delay(periodMs - System.currentTimeMillis() % periodMs); now = System.currentTimeMillis() } }
    return now
}

private fun countdown(ms: Long): String {
    val total = maxOf(0L, ms / 1000); val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    val nf = java.text.NumberFormat.getIntegerInstance(Lang.numberLocale()).apply { minimumIntegerDigits = 2; isGroupingUsed = false }
    return if (h > 0) "${nf.format(h)}:${nf.format(m)}:${nf.format(s)}" else "${nf.format(m)}:${nf.format(s)}"
}

/** iOS PrayerCard: next prayer + live countdown + the 5 times; ticks marked prayers. */
@Composable
fun PrayerCardView(onOpen: (() -> Unit)? = null) {
    Prefs.watch(); PStore.revision.intValue
    val t = tt()
    val tick = rememberNow()
    val now = PrayerCounter.nowOverride ?: tick       // v4.5: test hook (screenshots of the iqama state)
    val next = PStore.next(now)
    val times = PStore.times(now)
    val loc = PStore.location
    // v4.5: after the adhan → countdown to the iqama; after the iqama → next prayer + «مضى على …» since the previous one
    val phase = runCatching { PrayerCounter.phase(now, IqamaOffsets.stored) { PrayerCounter.storeDay(it) } }.getOrNull()
    val iq = phase as? PrayerPhase.Iqama
    val since = (phase as? PrayerPhase.Next)?.previous
    GCard(onClick = onOpen, corner = 26.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (iq != null) {
                    Txt(L("إقامة {0} بعد", iq.prayer.name), size = 13.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                    Txt(countdown(iq.iqama - now), size = 30.sp, weight = FontWeight.Black, color = t.accent)
                } else {
                    Txt(next?.let { L("الصلاة القادمة · {0}", it.first.title) } ?: L("مواقيت الصلاة"), size = 13.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f))
                    if (next != null) Txt(countdown(next.second - now), size = 30.sp, weight = FontWeight.Black)
                    if (since != null) Txt(L("مضى على {0}", since.name) + " " + PrayerCounter.hoursMinutesSeconds(now - since.time), size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.7f), maxLines = 1)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // v4.6: the city label + gear opens the «الموقع» sheet (current location / choose a city)
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = L("الموقع")) { Sheets.show { LocationSheetContent() } }.padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PIcon(if (loc.automatic) "navigation-arrow" else "map-pin", t.fg.copy(alpha = 0.8f), 13.dp)
                    Txt(PCities.label(loc.name), size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.8f), maxLines = 1)
                    PIcon("gear", t.fg.copy(alpha = 0.8f), 13.dp)
                }
                if (iq != null) {
                    Txt(L("الإقامة"), size = 11.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.75f))
                    Txt(PCalc.timeString(iq.iqama, loc.timeZone, ampm = true), size = 17.sp, weight = FontWeight.Bold)
                } else if (next != null) Txt(PCalc.timeString(next.second, loc.timeZone, ampm = true), size = 17.sp, weight = FontWeight.Bold)
            }
        }
        if (times != null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                for (p in PSalah.five) {
                    val isNext = if (iq != null) iq.prayer.key == p.name && PDay.same(iq.prayer.time, now) else next?.first == p && PDay.same(next.second, now)
                    val done = PStore.prayed(p, now)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (isNext) t.accent.copy(alpha = 0.22f) else Color.Transparent).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PIcon(if (done) "checkmark.circle.fill" else p.sf, if (done) t.accent else t.fg.copy(alpha = 0.85f), 16.dp)
                        Txt(p.title, size = 12.sp, weight = FontWeight.Bold, maxLines = 1)
                        Txt(PStore.timeString(times.time(p)), size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ Prayer screen */

@Composable
fun PrayerMain() {
    Prefs.watch(); PStore.revision.intValue
    val t = tt()
    var offset by remember { mutableIntStateOf(0) }
    Screen(L("الصلاة"), icon = "building.columns.fill", iconColor = "teal") {
        Txt(PHijri.weekday() + " · " + PHijri.string(), size = 14.sp, color = t.sub, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
        PrayerCardView()
        Checklist(offset) { offset = it }
        SunnahCard(PDay.add(System.currentTimeMillis(), offset))
        Streaks()
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            ListRow(L("تقرير الصلاة الشهري"), "chart.bar.fill", "blue", onClick = { Nav.push("report") })
            ListRow(L("مؤشر الالتزام وتقدّمي"), "gauge.with.dots.needle.67percent", "green", onClick = { Nav.push("progress") })
            ListRow(L("الصيام التطوعي"), "calendar", "amber", onClick = { Nav.push("fasting") })
            ListRow(L("اتجاه القبلة"), "location.north.line.fill", "gold", onClick = { Nav.push("qibla") })
            ListRow(L("إعدادات المواقيت"), "gearshape.fill", "slate", onClick = { Nav.push("prayer_settings") })
        }
    }
}

private fun streakLine(): String { val s = PStore.fullStreak(); return if (s > 0) L("سلسلة الأيام الكاملة: {0} يوم 🔥", Lang.num(s)) else L("كمّل صلوات اليوم وابدأ سلسلتك 🔥") }

@Composable
private fun Checklist(offset: Int, setOffset: (Int) -> Unit) {
    val t = tt()
    val now = System.currentTimeMillis()
    val day = PDay.add(now, offset)
    val times = PStore.times(day)
    GCard(corner = 26.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton("chevron.backward", { if (offset > -6) setOffset(offset - 1) }, tint = t.fg.copy(alpha = if (offset > -6) 1f else 0.3f), size = 34.dp)
            Txt(if (offset == 0) L("صلوات اليوم") else if (offset == -1) L("صلوات أمس") else PHijri.weekday(day) + " " + PHijri.string(day, year = false),
                Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold, align = TextAlign.Center)
            RoundIconButton("chevron.forward", { if (offset < 0) setOffset(offset + 1) }, tint = t.fg.copy(alpha = if (offset < 0) 1f else 0.3f), size = 34.dp)
        }
        Spacer(Modifier.height(8.dp))
        for (p in PSalah.five) {
            val yes = PStore.prayed(p, day); val no = PStore.missed(p, day)
            val started = times?.let { it.time(p) <= now } ?: true
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).then(if (started || yes) Modifier else Modifier.alpha(0.55f)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { PIcon(p.sf, t.fg, 20.dp) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(p.title, size = 17.sp, weight = FontWeight.Bold)
                    if (times != null) Txt(PStore.timeString(times.time(p)), size = 12.sp, color = t.fg.copy(alpha = 0.7f))
                }
                Capsule(L("لا"), selected = no, selColor = Color(0xFFE5484D).copy(alpha = 0.8f), selText = Color.White, width = 52.dp) { PStore.set(p, day, if (no) null else false) }
                Spacer(Modifier.width(8.dp))
                Capsule(L("صليت"), selected = yes, selColor = t.accent, selText = t.onAccent, icon = if (yes) "checkmark.circle.fill" else "circle") {
                    val was = yes
                    PStore.set(p, day, if (was) null else true)
                    if (!was) Celebrate.fire(L("تقبّل الله صلاة {0}", p.title), streakLine())
                }
            }
        }
    }
}


@Composable
fun Capsule(text: String, selected: Boolean, selColor: Color, selText: Color, icon: String? = null, width: androidx.compose.ui.unit.Dp? = null, onClick: () -> Unit) {
    val t = tt()
    Row(
        Modifier.then(if (width != null) Modifier.width(width) else Modifier).height(36.dp).clip(CircleShape)
            .background(if (selected) selColor else t.soft).border(0.8.dp, if (selected) Color.Transparent else t.cardStroke, CircleShape)
            .then(clickMod(onClick)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) PIcon(icon, if (selected) selText else t.fg, 16.dp)
        Txt(text, size = 15.sp, weight = FontWeight.Bold, color = if (selected) selText else t.fg, maxLines = 1)
    }
}

@Composable
private fun SunnahCard(day: Long) {
    val t = tt()
    GCard(corner = 26.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(L("السنن والنوافل"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
            Txt("${Lang.num(PStore.sunnahCount(day))} / ${Lang.num(PSunnah.entries.size)}", size = 14.sp, weight = FontWeight.Bold, color = t.fg.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(10.dp))
        PSunnah.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    val on = PStore.sunnahDone(s, day)
                    GCard(Modifier.weight(1f).height(54.dp), onClick = { PStore.toggleSunnah(s, day); Haptics.tick() }, corner = 16.dp,
                        padding = PaddingValues(horizontal = 12.dp), tint = if (on) t.accent else null) {
                        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PIcon(if (on) "checkmark.circle.fill" else "circle", if (on) t.accent else t.fg.copy(alpha = 0.6f), 18.dp)
                            Column { Txt(s.title, size = 14.sp, weight = FontWeight.Bold, maxLines = 1); s.rakat?.let { Txt(it, size = 11.sp, color = t.fg.copy(alpha = 0.7f)) } }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

fun pctText(s: Pair<Int, Int>): String = if (s.second == 0) "—" else "${Lang.num(Math.round(s.first * 100.0 / s.second))}${Lang.pct}"

@Composable
private fun Streaks() {
    val t = tt()
    val now = System.currentTimeMillis()
    val week = PStore.countedDays(PDay.add(now, -6), now)
    val month = PStore.countedDays(PCommitment.monthBounds(now).first, now)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigStat("🔥 ${Lang.num(PStore.fullStreak())}", L("أيام كاملة متتالية"), Modifier.weight(1f))
        BigStat(Lang.num(PStore.bestFullStreak()), L("أفضل سلسلة"), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigStat(pctText(PStore.fardStats(week)), L("هذا الأسبوع"), Modifier.weight(1f))
        BigStat(pctText(PStore.fardStats(month)), L("هذا الشهر"), Modifier.weight(1f))
    }
    GCard(corner = 22.dp, padding = PaddingValues(14.dp)) {
        Txt(L("سلسلة كل صلاة"), size = 17.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            for (p in PSalah.five) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(Lang.num(PStore.streak(p)), size = 20.sp, weight = FontWeight.Black)
                Txt(p.title, size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.75f), maxLines = 1)
            }
        }
    }
}

@Composable
fun BigStat(v: String, title: String, modifier: Modifier = Modifier, height: Int = 78) {
    val t = tt()
    GCard(modifier.height(height.dp), corner = 20.dp, padding = PaddingValues(6.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Txt(v, size = 24.sp, weight = FontWeight.Black, maxLines = 1)
            Txt(title, size = 12.sp, weight = FontWeight.SemiBold, color = t.fg.copy(alpha = 0.75f), align = TextAlign.Center, maxLines = 2)
        }
    }
}

/* ------------------------------------------------------------------ Settings */

object PLocation {
    val busy = mutableStateOf(false)
    /** v5.0.1 (vc63): still the built-in Riyadh fallback — never chosen by the user, never located. */
    fun isDefault(): Boolean {
        val l = PStore.location; val r = PLoc.riyadh
        return !l.automatic && l.name == r.name && kotlin.math.abs(l.latitude - r.latitude) < 1e-4 && kotlin.math.abs(l.longitude - r.longitude) < 1e-4 && !Prefs.bool("loc.userPicked")
    }
    fun granted(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun fetch(c: Context) {
        if (!granted(c)) return
        busy.value = true
        val lm = c.getSystemService(LocationManager::class.java) ?: run { busy.value = false; return }
        // v5.1.1 offline: without internet the network provider usually cannot answer → GPS first
        val providers = if (Backend.online()) listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            else listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var answered = false
        fun got(l: android.location.Location?) {
            if (answered) return
            answered = true
            if (l == null) { busy.value = false; return }
            // v5.3 (vc53): offline name = the nearest known city within 50 km (its time zone), else the coordinates; the system geocoder
            // only fills a name when no known city is near.
            val near = PCities.nearest(l.latitude, l.longitude)
            val tz = near?.tz ?: java.util.TimeZone.getDefault().id
            PStore.location = PLoc(near?.nameAr ?: PCities.coordName(l.latitude, l.longitude), l.latitude, l.longitude, tz, automatic = true)
            busy.value = false
            if (near == null) Thread {
                runCatching {
                    @Suppress("DEPRECATION")
                    val a = Geocoder(c, Lang.locale).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()
                    val name = a?.locality ?: a?.subAdminArea ?: a?.adminArea
                    if (!name.isNullOrBlank()) android.os.Handler(android.os.Looper.getMainLooper()).post { if (PStore.location.automatic) PStore.location = PLoc(name, l.latitude, l.longitude, tz, true) }
                }
            }.start()
        }
        try {
            val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
            if (last != null && System.currentTimeMillis() - last.time < 6 * 3_600_000L) { got(last); return }
            val pr = providers.firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) } ?: run { got(last); return }
            // v5.1.1 offline: never more than 20 s of spinner — the last known fix (or the manual city list) instead
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ got(last) }, 20_000)
            if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(pr, null, c.mainExecutor) { l -> got(l ?: last) }
            else @Suppress("DEPRECATION") lm.requestSingleUpdate(pr, { l -> got(l) }, android.os.Looper.getMainLooper())
        } catch (_: Exception) { busy.value = false }
    }
}

/** Opens a sheet with selectable options. */
fun pickSheet(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Sheets.show {
        val t = tt()
        Txt(title, Modifier.fillMaxWidth().padding(bottom = 8.dp), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        options.forEachIndexed { i, o ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (i == selected) t.accent.copy(alpha = 0.18f) else Color.Transparent)
                .then(clickMod({ onPick(i); Sheets.close() })).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(o, Modifier.weight(1f), size = 16.sp)
                if (i == selected) PIcon("checkmark", t.accent, 18.dp)
            }
        }
    }
}

/** v4.6: the «الموقع» sheet from the home prayer card's city + gear: the current city, «استخدم موقعي الحالي», and «اختر مدينة». */
@Composable
fun ColumnScope.LocationSheetContent(startPicking: Boolean = false, startQuery: String = "") {
    Prefs.watch(); PStore.revision.intValue
    val t = tt(); val ctx = LocalContext.current
    var picking by remember { mutableStateOf(startPicking) }
    var q by remember { mutableStateOf(startQuery) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) PLocation.fetch(ctx) else denied = true }
    val loc = PStore.location
    LaunchedEffect(Unit) { PCities.refresh() }   // v5.3: the server city list (cached for offline use)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (picking) { RoundIconButton("caret-left", { picking = false }); Spacer(Modifier.width(6.dp)) }
        Txt(if (picking) L("اختر مدينة") else L("الموقع"), Modifier.weight(1f), size = 20.sp, weight = FontWeight.Bold)
        androidx.compose.material3.TextButton({ Sheets.close() }) { Txt(L("تم"), color = t.accent, weight = FontWeight.Bold) }
    }
    androidx.compose.animation.AnimatedContent(targetState = picking, label = "loc46") { pick ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!pick) {
                GCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(t.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            PIcon(if (loc.automatic) "navigation-arrow" else "map-pin", t.accent, 20.dp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(L("المدينة الحالية"), size = 12.sp, color = t.sub)
                            Txt(PCities.label(loc.name), size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
                    ListRow(L("تحديد موقعي تلقائياً"), "location.fill", "blue", subtitle = L("من موقع الجوال، ويُظهر أقرب مدينة"),
                        onClick = { if (PLocation.granted(ctx)) PLocation.fetch(ctx) else launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                        trailing = when {
                            PLocation.busy.value -> ({ androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = t.accent) })
                            loc.automatic -> ({ PIcon("checkmark", t.accent, 18.dp) })
                            else -> null
                        })
                    if (denied) Txt(L("الموقع مقفل للتطبيق، فالمواقيت محسوبة لـ«{0}». فعّله من الإعدادات أو اختر مدينتك من القائمة.", PCities.label(loc.name)), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), size = 13.sp, color = t.sub)
                    ListRow(L("اختر مدينة"), "buildings", "violet", onClick = { picking = true },
                        trailing = { Txt(if (!loc.automatic) PCities.label(loc.name) else "", size = 14.sp, color = t.sub, maxLines = 1) })
                }
                Txt(L("يُطلب الموقع مرة واحدة لحساب المواقيت بدون إنترنت."), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
            } else {
                TField(q, { q = it }, L("بحث"), Modifier.fillMaxWidth())
                PCities.ver.intValue
                val cities = PCities.search(q)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(cities.size) { i ->
                        val c = cities[i]
                        ListRow(c.name, subtitle = c.country, onClick = { PStore.selectCity(c); Sheets.close() },
                            trailing = if (!loc.automatic && loc.name == c.nameAr) ({ PIcon("checkmark", t.accent, 18.dp) }) else null)
                    }
                }
            }
        }
    }
}

@Composable
fun PickRow(title: String, value: String, icon: String? = null, iconColor: String = "teal", onClick: () -> Unit) {
    ListRow(title, icon, iconColor, onClick = onClick, trailing = { Txt(value, size = 14.sp, color = tt().sub, maxLines = 2, align = TextAlign.End, modifier = Modifier.widthIn(max = 190.dp)) })
}

@Composable
fun PrayerSettingsMain() {
    Prefs.watch(); PStore.revision.intValue
    val t = tt(); val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) PLocation.fetch(ctx) else denied = true }
    val loc = PStore.location
    Screen(L("إعدادات المواقيت"), icon = "gearshape.fill", iconColor = "slate") {
        SectionTitle(L("الموقع"))
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            ListRow(L("تحديد موقعي تلقائياً"), "location.fill", "blue", subtitle = L("من موقع الجوال، ويُظهر أقرب مدينة"), onClick = { if (PLocation.granted(ctx)) PLocation.fetch(ctx) else launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                trailing = if (PLocation.busy.value) ({ androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = t.accent) }) else null)
            if (denied) Txt(L("الموقع مقفل للتطبيق، فالمواقيت محسوبة لـ«{0}». فعّله من الإعدادات أو اختر مدينتك من القائمة.", PCities.label(loc.name)), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), size = 13.sp, color = t.sub)
            PickRow(L("المدينة الحالية"), PCities.label(loc.name), "map-pin", "red") {}
        }
        Txt(L("يُطلب الموقع مرة واحدة لحساب المواقيت بدون إنترنت."), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))

        SectionTitle(L("طريقة الحساب"))
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            PickRow(L("الطريقة"), PStore.method.title, "function", "violet") { pickSheet(L("الطريقة"), PMethod.entries.map { it.title }, PStore.method.ordinal) { PStore.setMethodManual(PMethod.entries[it]) } }
            PickRow(L("العصر"), PStore.madhab.title, "sun.min.fill", "amber") { pickSheet(L("العصر"), PMadhab.entries.map { it.title }, PStore.madhab.ordinal) { PStore.madhab = PMadhab.entries[it] } }
        }
        SectionTitle(L("تفاصيل الحساب"))
        GCard {
            calcDetails().forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Txt(k, Modifier.weight(1f), size = 14.sp)
                    Txt(v, Modifier.weight(1.3f), size = 14.sp, color = t.sub, align = TextAlign.End)
                }
            }
        }
        Txt(L("المواقيت محسوبة على الجوال بالمعادلات الفلكية (منقولة من مكتبة adhan المفتوحة) ومقرّبة لأقرب دقيقة. قارنّاها بـ api.aladhan.com (طريقة أم القرى) للرياض ومكة وجدة والدمام في أربعة تواريخ: الفرق صفر في الفجر والشروق والظهر والمغرب والعشاء، ودقيقة إلى دقيقتين أحيانًا في العصر. قد تختلف المواقيت دقيقة أو دقيقتين عن التقويم الرسمي أو أذان مسجدك، فالمرجع هو الجهة الرسمية في بلدك."),
            size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))

        SectionTitle(L("الإشعارات"))
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            ToggleRow(L("اسألني «هل صليت؟» بعد كل صلاة"), PStore.checkReminders, { PStore.checkReminders = it }, icon = "checkmark.circle.fill", iconColor = "green")
            if (PStore.checkReminders) {
                val opts = PNotif.delayOptions
                PickRow(L("وقت السؤال"), opts.firstOrNull { it.first == PStore.checkDelay }?.second ?: "", "clock", "blue") {
                    pickSheet(L("وقت السؤال"), opts.map { it.second }, opts.indexOfFirst { it.first == PStore.checkDelay }) { PStore.checkDelay = opts[it].first }
                }
            }
            ToggleRow(L("تذكير صيام التطوع (مساء اليوم السابق)"), PStore.fastReminders, { PStore.fastReminders = it }, icon = "calendar", iconColor = "indigo")
        }
        Txt(PNotif.delayExplain(PStore.checkDelay), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))

        SectionTitle(L("اختر مدينة"))
        TField(q, { q = it }, L("بحث"), Modifier.fillMaxWidth())
        GCard(padding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)) {
            PCities.search(q).forEach { c ->
                ListRow(c.name, subtitle = c.country, onClick = { PStore.selectCity(c) },
                    trailing = if (!loc.automatic && loc.name == c.nameAr) ({ PIcon("checkmark", t.accent, 18.dp) }) else null)
            }
        }
    }
}

private fun deg(v: Double) = (if (v == Math.rint(v)) Lang.num(v.toInt()) else Lang.num(v)) + "°"

private fun calcDetails(): List<Pair<String, String>> {
    val m = PStore.method; val p = m.params; val loc = PStore.location
    val out = ArrayList<Pair<String, String>>()
    out += L("الطريقة") to m.title
    out += L("زاوية الفجر") to deg(p.fajrAngle)
    if (p.ishaInterval > 0) {
        var s = L("{0} دقيقة بعد المغرب", Lang.num(p.ishaInterval)); if (m == PMethod.ummAlQura) s += L(" (١٢٠ في رمضان)")
        out += L("العشاء") to s
    } else out += L("زاوية العشاء") to deg(p.ishaAngle)
    val adj = PSalah.entries.mapNotNull { pr -> p.adj[pr]?.takeIf { it != 0 }?.let { "${pr.title} ${if (it > 0) "+" else "−"}${Lang.num(kotlin.math.abs(it))}" } }
    if (adj.isNotEmpty()) out += L("تعديلات الطريقة (دقائق)") to adj.joinToString(L("، "))
    out += L("العصر") to PStore.madhab.title
    if (kotlin.math.abs(loc.latitude) > 48) out += L("خطوط العرض العالية") to L("سُبع الليل كحد أقصى للفجر والعشاء")
    out += L("الإحداثيات") to Lang.digits(String.format(Locale.US, "%.4f", loc.latitude)) + L("، ") + Lang.digits(String.format(Locale.US, "%.4f", loc.longitude))
    out += L("المنطقة الزمنية") to loc.timeZone.id
    out += L("التقويم الهجري") to L("أم القرى")
    return out
}

/* ------------------------------------------------------------------ Qibla */

/** True heading from the rotation-vector sensor (null when the phone has none). */
@Composable
fun rememberHeading(lat: Double, lon: Double): Float? {
    val ctx = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(lat, lon) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        val decl = runCatching { GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination }.getOrDefault(0f)
        val rot = FloatArray(9); val ori = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values); SensorManager.getOrientation(rot, ori)
                val h = ((Math.toDegrees(ori[0].toDouble()).toFloat() + decl) + 360f) % 360f
                val prev = heading
                heading = if (prev == null) h else { var d = h - prev; if (d > 180) d -= 360; if (d < -180) d += 360; (prev + d * 0.25f + 360f) % 360f }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { runCatching { sm?.unregisterListener(l) } }
    }
    return heading
}

@Composable
fun QiblaMain(fakeHeading: Float? = null) {
    Prefs.watch()
    val t = tt()
    val loc = PStore.location
    val bearing = PQibla.bearing(loc.latitude, loc.longitude)
    val live = rememberHeading(loc.latitude, loc.longitude)
    val hd = fakeHeading ?: live
    val heading = hd ?: 0f
    val rel = (bearing - heading).toFloat()
    val aligned = hd != null && kotlin.math.abs(((rel + 540f) % 360f) - 180f) < 4f
    LaunchedEffect(aligned) { if (aligned) Haptics.tick(strong = true) }
    // shortest-path animated angles
    var dialAcc by remember { mutableFloatStateOf(-heading) }
    var arrowAcc by remember { mutableFloatStateOf(rel) }
    fun near(acc: Float, target: Float): Float { var d = (target - acc) % 360f; if (d > 180) d -= 360; if (d < -180) d += 360; return acc + d }
    dialAcc = near(dialAcc, -heading); arrowAcc = near(arrowAcc, rel)
    val dial by animateFloatAsState(dialAcc, tween(250), label = "dial")
    val arrow by animateFloatAsState(arrowAcc, tween(250), label = "arrow")
    val green = Color(0xFF34C759)
    Screen(L("القبلة"), icon = "location.north.line.fill", iconColor = "gold") {
        Spacer(Modifier.height(8.dp))
        Txt(if (aligned) L("أنت باتجاه القبلة ✓") else L("وجّه أعلى الجوال نحو السهم"), Modifier.fillMaxWidth(), size = 20.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(290.dp).clip(CircleShape).background(t.soft).border(1.dp, t.cardStroke, CircleShape), contentAlignment = Alignment.Center) {
                val fg = t.fg
                Canvas(Modifier.fillMaxSize()) {
                    rotate(dial) {
                        val c = center; val r = size.minDimension / 2
                        for (i in 0 until 72) {
                            val major = i % 18 == 0
                            val a = Math.toRadians(i * 5.0 - 90)
                            val r1 = r - 17.dp.toPx(); val r2 = r1 - (if (major) 16 else 8).dp.toPx()
                            drawLine(fg.copy(alpha = if (major) 0.9f else 0.35f), Offset(c.x + (r1 * kotlin.math.cos(a)).toFloat(), c.y + (r1 * kotlin.math.sin(a)).toFloat()),
                                Offset(c.x + (r2 * kotlin.math.cos(a)).toFloat(), c.y + (r2 * kotlin.math.sin(a)).toFloat()), strokeWidth = (if (major) 3f else 1.5f).dp.toPx())
                        }
                    }
                }
                Box(Modifier.fillMaxSize().rotate(dial), contentAlignment = Alignment.TopCenter) { Txt(L("ش"), Modifier.padding(top = 44.dp), size = 17.sp, weight = FontWeight.Bold) }
                Box(Modifier.height(220.dp).fillMaxWidth().rotate(arrow), contentAlignment = Alignment.TopCenter) { QiblaArrow(if (aligned) green else t.accent) }
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1C1C1E)).border(2.dp, Color(0xFFD4AF37), RoundedCornerShape(16.dp)), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(7.dp).background(Color(0xFFD4AF37)))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Txt(L("اتجاه القبلة: {0}° من الشمال", Lang.num(Math.round(bearing))), size = 16.sp, align = TextAlign.Center)
            Txt(L("المسافة إلى مكة: {0} كم", Lang.num(Math.round(PQibla.distanceKm(loc.latitude, loc.longitude)), grouping = true)), size = 16.sp, color = t.fg.copy(alpha = 0.75f), align = TextAlign.Center)
            Txt(L("الموقع: {0}", PCities.label(loc.name)), size = 12.sp, color = t.fg.copy(alpha = 0.6f), align = TextAlign.Center)
            if (hd == null) Txt(L("البوصلة غير متاحة — ضع الجوال مسطحًا وحرّكه على شكل ٨"), size = 12.sp, color = t.fg.copy(alpha = 0.7f), align = TextAlign.Center)
        }
    }
}

/** Straight "north" arrow (iOS location.north.fill). */
@Composable
private fun QiblaArrow(c: Color) {
    Canvas(Modifier.size(width = 44.dp, height = 54.dp)) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply { moveTo(w / 2, 0f); lineTo(w, h); lineTo(w / 2, h * 0.74f); lineTo(0f, h); close() }
        drawPath(p, c)
        drawPath(p, Color.White.copy(alpha = 0.35f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }
}
