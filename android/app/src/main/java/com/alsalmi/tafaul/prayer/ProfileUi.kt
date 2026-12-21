package com.alsalmi.tafaul

import android.app.DatePickerDialog
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/* ------------------------------------------------------------------ Moon (iOS Moon310 + MoonPhase) */

/** The dark part of the disc (northern-hemisphere view: waxing = lit on the right), iOS MoonShadow. */
fun moonShadowPath(phase: Double, cx: Float, cy: Float, r: Float): android.graphics.Path {
    val waxing = phase <= 0.5
    val a = r * cos(2 * PI * phase)
    val side = if (waxing) 1.0 else -1.0
    val p = android.graphics.Path(); val steps = 48
    for (s in 0..steps) { val th = PI / 2 + PI * s / steps; val x = cx + side * r * cos(th); val y = cy - r * sin(th); if (s == 0) p.moveTo(x.toFloat(), y.toFloat()) else p.lineTo(x.toFloat(), y.toFloat()) }
    for (s in 0..steps) { val tt = -1 + 2.0 * s / steps; val x = cx + side * a * sqrt(max(0.0, 1 - tt * tt)); val y = cy - r * tt; p.lineTo(x.toFloat(), y.toFloat()) }
    p.close(); return p
}

/** Shaded NASA moon photo as a Bitmap (also used by widgets via MoonApi.bitmap). */
fun moonBitmap(moon: PMoon, px: Int): android.graphics.Bitmap {
    val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b); val r = px / 2f
    val clip = android.graphics.Path().apply { addCircle(r, r, r, android.graphics.Path.Direction.CW) }
    c.save(); c.clipPath(clip)
    c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D0F17.toInt() })   // night disc behind
    val photo = DecorImages.bitmap("moon_photo")
    if (photo != null) {
        // NASA disc is pale: gentle contrast so maria/craters stay visible on a white sheet
        val cm = android.graphics.ColorMatrix(floatArrayOf(1.14f,0f,0f,0f,-12f, 0f,1.14f,0f,0f,-12f, 0f,0f,1.14f,0f,-12f, 0f,0f,0f,1f,0f))
        c.drawBitmap(photo, null, android.graphics.RectF(0f, 0f, px.toFloat(), px.toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = android.graphics.ColorMatrixColorFilter(cm) })
    } else c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB8B8B8.toInt() })
    val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb((0.86f * 255).toInt(), 0, 0, 0); maskFilter = BlurMaskFilter(max(0.5f, px * 0.014f), BlurMaskFilter.Blur.NORMAL) }
    c.drawPath(moonShadowPath(moon.phase, r, r, r), shade)
    c.restore()
    c.drawCircle(r, r, r - 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = android.graphics.Color.argb(30, 255, 255, 255) })
    return b
}

@Composable
fun MoonPhotoView(moon: PMoon, size: Dp) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val img = remember(moon.phase, px) { moonBitmap(moon, px).asImageBitmap() }
    Box(Modifier.size(size).shadow((size.value * 0.12f * moon.illumination.toFloat()).dp, CircleShape, ambientColor = Color.White, spotColor = Color.White.copy(alpha = 0.35f))) {
        androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize())
    }
}

@Composable
fun MoonButtonView(fg: Color = tt().fg) {
    val m = remember { PMoon.at(System.currentTimeMillis()) }
    Column(Modifier.width(74.dp).then(clickMod({ openMoonSheet() })), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MoonPhotoView(m, 54.dp)
        Txt(m.name, size = 10.sp, weight = FontWeight.Bold, color = fg.copy(alpha = 0.85f), maxLines = 1, align = TextAlign.Center)
    }
}

fun openMoonSheet() = Sheets.show { MoonSheetContent() }

@Composable
fun MoonSheetContent() {
    val t = tt()
    val moon = remember { PMoon.at(System.currentTimeMillis()) }
    val days = remember { PMoon.daysToFull() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Txt(L("حالة القمر"), size = 17.sp, weight = FontWeight.Bold)
        MoonPhotoView(moon, 150.dp)
        Txt(moon.name, size = 26.sp, weight = FontWeight.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { PIcon("sun.max", t.fg, 16.dp); Txt(L("الإضاءة {0}٪", Lang.num(moon.percent)), size = 14.sp, weight = FontWeight.SemiBold) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { PIcon("moon.circle", t.fg, 16.dp); Txt(L("أيام حتى البدر القادم: {0}", Lang.num(days)), size = 14.sp, weight = FontWeight.SemiBold) }
        }
        Txt(L("حساب فلكي تقريبي على جهازك، وليس لتحديد بداية الشهر الهجري."), Modifier.padding(horizontal = 24.dp), size = 13.sp, color = t.sub, align = TextAlign.Center)
        Txt(L("صورة القمر: ناسا (NASA)"), size = 11.sp, color = t.sub)
        Spacer(Modifier.height(8.dp))
    }
}

/* ------------------------------------------------------------------ Profile (iOS Profile.swift) */

@Composable
fun ProfileMain() {
    Prefs.watch()
    val t = tt()
    Screen(L("الملف الشخصي"), icon = "person.crop.circle.fill", iconColor = "violet") {
        GCard {
            Txt(L("الجنس"), size = 15.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(LX("ذكر", "GENDER_MALE"), L("أنثى")), if (PProfile.gender == "female") 1 else 0, { PProfile.gender = if (it == 1) "female" else "male" }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Txt(L("العمر"), size = 15.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val opts = listOf(L("بدون")) + PProfile.ageRanges
            opts.chunked(3).forEachIndexed { ri, row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { ci, o -> val idx = ri * 3 + ci - 1
                        Box(Modifier.weight(1f)) { Pill(o, PProfile.age == idx, { PProfile.age = idx }, modifier = Modifier.fillMaxWidth()) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Txt(L("محفوظ على جوالك فقط."), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
        if (PProfile.isFemale) {
            SectionTitle(L("سجل الحيض والنفاس"))
            GCard { ExcuseLogList() }
            Txt(L("الأيام المسجّلة لا تُحسب في عدّ الصلوات ولا في مؤشر الالتزام، وتظهر «معذورة». التطبيق لا يعطي أحكامًا فقهية؛ يُستثنى من العد ما تسجّلينه فقط."),
                size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

private fun rangeText(p: PProfile.Period): String {
    val f = java.text.SimpleDateFormat("d MMM", Lang.numberLocale())
    return f.format(java.util.Date(p.start)) + " – " + (p.end?.let { f.format(java.util.Date(it)) } ?: L("مستمر"))
}

@Composable
fun ExcuseLogList() {
    Prefs.watch()
    val t = tt()
    val o = PProfile.ongoing
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (o != null) {
            Txt(L("{0} مستمر منذ {1} {2}", o.title, PHijri.weekday(o.start), PHijri.string(o.start, year = false)), size = 14.sp, weight = FontWeight.SemiBold)
            PrimaryButton(L("انتهت اليوم"), { PProfile.endOngoing(System.currentTimeMillis()) })
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(L("بدأ الحيض اليوم"), { PProfile.start("haid", System.currentTimeMillis()) }, Modifier.weight(1f))
            SecondaryButton(L("بدأ النفاس اليوم"), { PProfile.start("nifas", System.currentTimeMillis()) }, Modifier.weight(1f))
        }
        SecondaryButton(L("إضافة فترة سابقة"), { openAddExcuse() }, Modifier.fillMaxWidth(), icon = "plus.circle")
        PProfile.periods.forEach { p ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(t.soft).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(p.title, Modifier.weight(1f), size = 14.sp, weight = FontWeight.Bold)
                Txt(rangeText(p), size = 12.sp, color = t.sub)
                Spacer(Modifier.width(8.dp))
                RoundIconButton("trash", { Sheets.confirm(L("حذف"), null, L("حذف"), destructive = true) { PProfile.delete(p) } }, tint = Color(0xFFE5484D), size = 30.dp)
            }
        }
    }
}

fun openAddExcuse() = Sheets.show { AddExcuseContent() }

@Composable
fun AddExcuseContent() {
    val t = tt(); val ctx = LocalContext.current
    var kind by remember { mutableStateOf("haid") }
    var start by remember { mutableLongStateOf(PDay.today()) }
    var end by remember { mutableLongStateOf(PDay.today()) }
    var ongoing by remember { mutableStateOf(false) }
    val df = java.text.SimpleDateFormat("EEEE d MMMM y", Lang.numberLocale())
    fun pick(cur: Long, min: Long?, set: (Long) -> Unit) {
        val c = Calendar.getInstance().apply { timeInMillis = cur }
        DatePickerDialog(ctx, { _, y, m, d -> set(PDay.start(Calendar.getInstance().apply { set(y, m, d, 12, 0) }.timeInMillis)) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.maxDate = System.currentTimeMillis(); min?.let { datePicker.minDate = it }
        }.show()
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt(L("فترة جديدة"), Modifier.fillMaxWidth(), size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Segmented(listOf(L("الحيض"), L("النفاس")), if (kind == "nifas") 1 else 0, { kind = if (it == 1) "nifas" else "haid" }, Modifier.fillMaxWidth())
        GCard(padding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)) {
            PickRow(L("البداية"), df.format(java.util.Date(start)), "calendar", "pink") { pick(start, null) { start = it; if (end < it) end = it } }
            ToggleRow(L("مستمرة"), ongoing, { ongoing = it }, enabled = PProfile.ongoing == null, icon = "hourglass", iconColor = "amber")
            if (!ongoing) PickRow(L("النهاية"), df.format(java.util.Date(maxOf(end, start))), "calendar", "violet") { pick(maxOf(end, start), start) { end = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(L("إلغاء"), { Sheets.close() }, Modifier.weight(1f))
            PrimaryButton(L("حفظ"), {
                PProfile.add(PProfile.Period(java.util.UUID.randomUUID().toString(), kind, PDay.start(start), if (ongoing) null else PDay.start(maxOf(end, start))))
                Sheets.close()
            }, Modifier.weight(1f))
        }
    }
}

/** First launch: welcome + language, gender, age (iOS OnboardingView). */
@Composable
fun OnboardingFlow(initialStep: Int = 0, initialGender: String? = null, done: () -> Unit) {
    Prefs.watch()
    var step by remember { mutableIntStateOf(initialStep) }
    var gender by remember { mutableStateOf(initialGender) }
    var age by remember { mutableIntStateOf(-1) }
    val white = Color.White
    fun finish() {
        PProfile.gender = gender; PProfile.age = age
        val pal = Prefs.str("palette")
        if (pal == null || pal == "byCategory" || pal == "violet") ThemeStore.setUserPalette(if (gender == "female") Palette.blossom else Palette.steel)
        Prefs.setBool("pf.done", true)
        PNotif.reschedule()
        done()
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides Lang.direction) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF663DB8), Color(0xFF1A0D3D))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i -> Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(white.copy(alpha = if (i <= step) 0.95f else 0.3f))) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                when (step) {
                    0 -> {
                        PIcon("sun.max.fill", Color(0xFFFFD60A), 56.dp)
                        Txt(L("أهلًا بك في تفاؤل"), size = 28.sp, weight = FontWeight.Black, color = white, align = TextAlign.Center)
                        Txt(L("سؤالين سريعين عشان نجهّز التطبيق لك. كل شيء يبقى على جوالك فقط، وتقدر تغيّره بعدين من الإعدادات."), size = 16.sp, weight = FontWeight.Medium, color = white.copy(alpha = 0.85f), align = TextAlign.Center)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { PIcon("globe", white, 16.dp); Txt(L("اللغة"), size = 15.sp, weight = FontWeight.Bold, color = white.copy(alpha = 0.9f)) }
                        AppLang.entries.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { l -> val on = Lang.current == l
                                    Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(white.copy(alpha = if (on) 0.30f else 0.10f))
                                        .border(1.5.dp, white.copy(alpha = if (on) 0.9f else 0.15f), RoundedCornerShape(12.dp)).then(clickMod({ Lang.set(l) })), contentAlignment = Alignment.Center) {
                                        androidx.compose.material3.Text(l.native, color = white, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    1 -> {
                        Txt(L("الجنس"), size = 28.sp, weight = FontWeight.Black, color = white)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            listOf("male", "female").forEach { g -> val on = gender == g
                                Column(Modifier.weight(1f).height(150.dp).clip(RoundedCornerShape(24.dp)).background(white.copy(alpha = if (on) 0.28f else 0.10f))
                                    .border(2.dp, white.copy(alpha = if (on) 0.9f else 0.2f), RoundedCornerShape(24.dp)).then(clickMod({ gender = g })),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                                    Box(Modifier.size(64.dp).clip(CircleShape).background(if (g == "male") Color(0xFF5AA9FF).copy(alpha = 0.35f) else Color(0xFFFF8FC8).copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                                        PIcon(if (g == "male") "gender-male" else "gender-female", white, 36.dp)
                                    }
                                    Txt(if (g == "male") LX("ذكر", "GENDER_MALE") else L("أنثى"), size = 20.sp, weight = FontWeight.Bold, color = white)
                                }
                            }
                        }
                        Txt(if (gender == "female") L("في التقرير الشهري تقدرين تسجّلين أيام الحيض والنفاس، وما تنحسب عليك في عدّ الصلوات ومؤشر الالتزام.") else L("نختار لك ثيمًا مناسبًا، وتقدر تغيّره أي وقت."),
                            size = 13.sp, color = white.copy(alpha = 0.8f), align = TextAlign.Center)
                    }
                    else -> {
                        Txt(L("العمر"), size = 28.sp, weight = FontWeight.Black, color = white)
                        PProfile.ageRanges.chunked(2).forEachIndexed { ri, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { ci, a -> val i = ri * 2 + ci; val on = age == i
                                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(white.copy(alpha = if (on) 0.28f else 0.10f))
                                        .border(1.5.dp, white.copy(alpha = if (on) 0.9f else 0.2f), RoundedCornerShape(16.dp)).then(clickMod({ age = i })), contentAlignment = Alignment.Center) {
                                        Txt(a, size = 17.sp, weight = FontWeight.Bold, color = white)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            val disabled = step == 1 && gender == null
            Box(Modifier.fillMaxWidth().height(56.dp).alpha(if (disabled) 0.5f else 1f).clip(CircleShape).background(white).then(clickMod({ if (!disabled) { if (step < 2) step++ else finish() } })), contentAlignment = Alignment.Center) {
                Txt(if (step == 2) L("ابدأ") else L("التالي"), size = 19.sp, weight = FontWeight.Bold, color = Color(0xFF381F73))
            }
            if (step == 2) Txt(L("تخطّي العمر"), Modifier.fillMaxWidth().then(clickMod({ age = -1; finish() })).padding(8.dp), color = white.copy(alpha = 0.8f), align = TextAlign.Center)
        }
    }
    }
}

/* ------------------------------------------------------------------ «التنبيهات» */

@Composable
fun RemindersMain() {
    Prefs.watch()
    val t = tt(); val ctx = LocalContext.current
    var sent by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    Screen(L("التنبيهات"), icon = "bell.fill", iconColor = "gold") {
        GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
            ListRow(L("الأذان"), "speaker-high", "green", subtitle = if (Adhan.on) Adhan.voice.title else L("متوقف"), onClick = { Nav.push("adhan") })
            ToggleRow(L("«هل صليت؟» بعد كل صلاة"), PStore.checkReminders, { PStore.checkReminders = it }, icon = "checkmark.circle.fill", iconColor = "green")
            if (PStore.checkReminders) {
                val opts = PNotif.delayOptions
                PickRow(L("وقت السؤال"), opts.firstOrNull { it.first == PStore.checkDelay }?.second ?: "", "clock", "blue") {
                    pickSheet(L("وقت السؤال"), opts.map { it.second }, opts.indexOfFirst { it.first == PStore.checkDelay }) { PStore.checkDelay = opts[it].first }
                }
                Txt(nextCheckLine(), Modifier.padding(horizontal = 14.dp, vertical = 4.dp), size = 12.sp, color = t.sub)
            }
            ToggleRow(L("أذكار الصباح"), PRem.morningOn, { PRem.morningOn = it }, icon = "sunrise.fill", iconColor = "orange")
            if (PRem.morningOn) PRem.morning.let { (h, m) -> TimeRow(L("الوقت"), h, m, { a, b -> PRem.setMorning(a, b) }) }
            ToggleRow(L("أذكار المساء"), PRem.eveningOn, { PRem.eveningOn = it }, icon = "moon.stars.fill", iconColor = "indigo")
            if (PRem.eveningOn) PRem.evening.let { (h, m) -> TimeRow(L("الوقت"), h, m, { a, b -> PRem.setEvening(a, b) }) }
            ToggleRow(L("أذكار النوم"), PRem.nightOn, { PRem.nightOn = it }, icon = "bed.double.fill", iconColor = "purple")
            if (PRem.nightOn) PRem.night.let { (h, m) -> TimeRow(L("الوقت"), h, m, { a, b -> PRem.setNight(a, b) }) }
            if (FridayMode.enabled) {      // v4.9.9 «وضع الجمعة» replaces the single Friday reminder
                ToggleRow(L("وضع الجمعة"), FridayMode.on, { FridayMode.on = it }, subtitle = L("الكهف صباحًا · الصلاة على النبي ﷺ مرتين · آخر ساعة قبل المغرب"), icon = "building.columns.fill", iconColor = "teal")
                if (FridayMode.on) PRem.friday.let { (h, m) -> TimeRow(L("وقت تذكير الكهف"), h, m, { a, b -> PRem.setFriday(a, b) }) }
            } else {
                ToggleRow(L("يوم الجمعة (الكهف والصلاة على النبي ﷺ)"), PRem.fridayOn, { PRem.fridayOn = it }, icon = "building.columns.fill", iconColor = "teal")
                if (PRem.fridayOn) PRem.friday.let { (h, m) -> TimeRow(L("الوقت (كل جمعة)"), h, m, { a, b -> PRem.setFriday(a, b) }) }
            }
            if (AsmaFeatures.day) ToggleRow(AsmaData.get().ui("notif_day", AsmaData.lang()).ifBlank { "تنبيه «اسم اليوم» صباحًا" }, AsmaDay.notifOn, { AsmaDay.notifOn = it; PNotif.reschedule() }, icon = "sun.max.fill", iconColor = "red")
            ToggleRow(L("تذكير صيام التطوع (الليلة قبله)"), PStore.fastReminders, { PStore.fastReminders = it }, icon = "calendar", iconColor = "indigo")
            ToggleRow(L("تذكير عاداتي"), HabitStore.remindOn, { HabitStore.remindOn = it }, icon = "list-checks", iconColor = "leaf")
            if (!PNotif.enabled) ListRow(L("الإشعارات مقفلة — افتح الإعدادات وفعّلها"), "bell.slash.fill", "red", onClick = { openAppNotificationSettings(ctx) })
        }
        Txt(notifFooter(), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))

        SectionTitle(L("اختبار الإشعارات"))
        key(tick) {
            GCard(padding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
                ListRow(L("اختبار الإشعارات"), "bell.badge.fill", "red", onClick = {
                    sent = if (PNotif.sendTest()) L("✓ أُرسل — سيصلك إشعار بعد ٥ ثوانٍ (حتى لو كان التطبيق مفتوحًا).") else L("✗ لم يُرسل — الإشعارات غير مسموحة."); tick++
                })
                if (sent.isNotEmpty()) Txt(sent, Modifier.padding(horizontal = 14.dp, vertical = 4.dp), size = 13.sp)
                PickRow(L("إذن الإشعارات"), if (PNotif.enabled) L("✓ مسموح") else L("✗ مرفوض")) {}
                val ids = Reminders.ids()
                PickRow(L("المجدول الآن"), Lang.num(ids.size)) {}
                upcoming().forEach { Txt(it, Modifier.padding(horizontal = 14.dp, vertical = 2.dp), size = 12.sp, color = t.sub) }
                if (!PNotif.enabled) {
                    Txt(L("الإشعارات مقفلة لتطبيق تفاؤل. افتح الإعدادات ← الإشعارات ← تفاؤل وفعّل «السماح بالإشعارات»."), Modifier.padding(horizontal = 14.dp, vertical = 4.dp), size = 13.sp, color = Color(0xFFE5484D))
                    ListRow(L("فتح إعدادات الجوال"), "gearshape.fill", "slate", onClick = { openAppNotificationSettings(ctx) })
                }
                ListRow(L("تحديث الجدولة الآن"), "arrow.clockwise", "blue", onClick = { PNotif.build(); AppHooks.replan(ctx); tick++ })
            }
        }
        Txt(L("إذا وصلك إشعار الاختبار فالإشعارات تعمل، و«هل صليت؟» يأتي بعد كل صلاة في الوقت الذي اخترته (مثلًا بعد ٣٠ دقيقة من الأذان). لا يصل إذا سجّلت الصلاة قبل وقته، أو كان «التركيز / عدم الإزعاج» مفعّلًا."),
            size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

fun openAppNotificationSettings(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun upcoming(): List<String> {
    val f = java.text.SimpleDateFormat("EEEE d/M h:mm a", Lang.numberLocale())
    val specs = runCatching { org.json.JSONArray(Prefs.str("rem.specs") ?: "[]") }.getOrNull() ?: return emptyList()
    val list = (0 until specs.length()).mapNotNull { i -> runCatching { Reminders.Spec.of(specs.getJSONObject(i)) }.getOrNull() }
        .mapNotNull { s -> Reminders.next(s)?.let { it to Emoji.strip(s.title).trim() } }.sortedBy { it.first }.take(4)
    return list.map { f.format(java.util.Date(it.first)) + " — " + it.second }
}

private fun nextCheckLine(): String {
    val n = PNotif.nextCheck
    if (n == null || n.second <= System.currentTimeMillis()) return L("لا يوجد سؤال «هل صليت؟» مجدول حاليًا — افتح التطبيق مرة ليُجدوَل.")
    return L("أول سؤال قادم: «{0}» — {1}", n.first, java.text.SimpleDateFormat("EEEE h:mm a", Lang.numberLocale()).format(java.util.Date(n.second)))
}

private fun notifFooter(): String {
    var s = L("التذكيرات اليومية والجمعة تتكرر تلقائيًا ولا تتوقف. «هل صليت؟» يتغيّر وقته كل يوم، فيُجدوَل مسبقًا لعدة أيام ويتجدد كلما فتحت التطبيق (وأحيانًا في الخلفية).")
    PNotif.plannedUntil?.let { s += L(" مجدول حاليًا حتى {0}.", java.text.SimpleDateFormat("EEEE d MMMM", Lang.numberLocale()).format(java.util.Date(it))) }
    if (PProfile.ongoing != null) s += L(" لا يظهر خلال فترة العذر المسجّلة.")
    return s
}
