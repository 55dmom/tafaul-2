package com.alsalmi.tafaul

import android.app.Activity
import android.app.DatePickerDialog
import android.app.KeyguardManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/* ===================== Trackers (W4) shared helpers ===================== */

/** Swift's Date reference (2001-01-01) in Unix seconds: iOS Codable/UserDefaults dates are stored relative to it. */
internal const val TRK_REF = 978307200.0

/** Port of iOS DayKey: "yyyy-MM-dd" in the device's time zone, Gregorian. */
internal object TrkDay {
    private fun fmt() = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { calendar = GregorianCalendar() }
    fun key(ms: Long = System.currentTimeMillis()): String = fmt().format(java.util.Date(ms))
    fun parse(k: String): Long? = runCatching { fmt().parse(k)?.time }.getOrNull()
    fun cal(ms: Long) = GregorianCalendar().apply { timeInMillis = ms }
    fun startOfDay(ms: Long = System.currentTimeMillis()): Long = cal(ms).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun addDays(ms: Long, n: Int): Long = cal(ms).apply { add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
    /** Calendar weekday, 1 = Sunday … 7 = Saturday (as iOS). */
    fun weekday(ms: Long): Int = cal(ms).get(Calendar.DAY_OF_WEEK)
    /** Saturday that starts the week holding [ms] (weeks run Saturday → Friday). */
    fun weekStart(ms: Long = System.currentTimeMillis()): Long { val t = startOfDay(ms); return addDays(t, -(weekday(t) % 7)) }
    fun isToday(ms: Long) = key(ms) == key()
    /** «الجمعة ٢٣ أكتوبر» (iOS KhatmaStore.dateText: template EEEEdMMMM / dMMMMy). */
    fun dateText(ms: Long, year: Boolean = false): String {
        val loc = Lang.numberLocale()
        val pat = android.text.format.DateFormat.getBestDateTimePattern(loc, if (year) "dMMMMy" else "EEEEdMMMM")
        return java.text.SimpleDateFormat(pat, loc).apply { calendar = GregorianCalendar() }.format(java.util.Date(ms))
    }
    fun shortText(ms: Long): String = java.text.SimpleDateFormat("d MMM", Lang.numberLocale()).apply { calendar = GregorianCalendar() }.format(java.util.Date(ms))
    /** iOS time prefs are a Date (seconds since 2001); only hour/minute matter. */
    fun hm(prefKey: String, defH: Int, defM: Int): Pair<Int, Int> {
        if (!Prefs.has(prefKey)) return defH to defM
        val ms = ((Prefs.double(prefKey) + TRK_REF) * 1000).toLong()
        val c = cal(ms); return c.get(Calendar.HOUR_OF_DAY) to c.get(Calendar.MINUTE)
    }
    fun setHm(prefKey: String, h: Int, m: Int) {
        val ms = cal(System.currentTimeMillis()).apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        Prefs.setDouble(prefKey, ms / 1000.0 - TRK_REF)
    }
}

/** A stored preset name (saved in Arabic, as iOS) shown in the UI language when it is a known UI string. */
internal fun trkName(s: String): String = if (Lang.isArabic) s else Lang.table(Lang.current.code)[s] ?: s

/** Android-only strings (iOS says «Face ID»), with their own translations. */
internal fun trkL(ar: String): String {
    if (Lang.isArabic) return ar
    return trkStrings[ar]?.get(Lang.current.code) ?: L(ar)
}
private val trkStrings: Map<String, Map<String, String>> = mapOf(
    "قفل بالبصمة أو رمز الجوال" to mapOf(
        "en" to "Lock with fingerprint or phone passcode", "zh-Hans" to "使用指纹或手机密码锁定", "hi" to "फ़िंगरप्रिंट या फ़ोन पासकोड से लॉक करें",
        "es" to "Bloquear con huella o código del teléfono", "fr" to "Verrouiller par empreinte ou code du téléphone", "bn" to "আঙুলের ছাপ বা ফোনের পাসকোড দিয়ে লক করুন",
        "pt" to "Bloquear com digital ou código do telefone", "ru" to "Блокировка отпечатком или кодом телефона", "id" to "Kunci dengan sidik jari atau kode sandi ponsel",
        "ur" to "فنگر پرنٹ یا فون پاس کوڈ سے لاک کریں"),
)

/** Number in UI digits. */
internal fun trkN(v: Int): String = Lang.num(v)
internal fun trkPct(v: Double?): String = v?.let { "${Lang.num((it * 100).let { x -> Math.round(x).toInt() })}${Lang.pct}" } ?: "—"

/** Data-file changes must recompose Home tiles too. */
internal fun trkBump() { runCatching { Prefs.version.intValue++ } }

internal fun JSONArray.trkStrings(): List<String> = List(length()) { optString(it) }
internal fun trkJsonList(v: List<String>) = JSONArray(v)

/** Arabic-insensitive search key (iOS trkPlain): no tashkeel/tatweel, unified alef/yaa/taa marbuta, lower case. */
internal fun trkPlain(s: String): String = buildString {
    for (c in s) when {
        c.code in 0x064B..0x0652 || c.code == 0x0670 || c.code == 0x0640 -> {}
        c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> append('ا')
        c == 'ى' -> append('ي')
        c == 'ة' -> append('ه')
        else -> append(c.lowercaseChar())
    }
}

/** The icon an emoji maps to (the central table), for big standalone glyphs. */
internal fun trkEmojiIcon(emoji: String): Emoji.E? = Emoji.segments(emoji).firstNotNullOfOrNull { (it as? Emoji.Seg.I)?.e }

/** A habit/goal emoji as its coloured icon inside a soft circle (iOS: emoji in a glass circle). */
@Composable
internal fun TrkEmojiBadge(emoji: String, size: Dp = 46.dp, on: Boolean = false, fallback: String = "star", fallbackColor: String = "yellow") {
    val t = tt()
    val e = trkEmojiIcon(emoji)
    val color = e?.color ?: fallbackColor
    val pic = EmojiImg.key(emoji)?.let { EmojiImg.bitmap(it) }   // v4.9.6: the colour emoji picture in a glass circle, like iOS
    Box(Modifier.size(size).clip(CircleShape).background(if (pic != null) t.fg.copy(alpha = if (t.dark) 0.10f else 0.06f) else IcoColors.bg(color, t.dark)).then(if (on) Modifier.border(2.dp, t.accent, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
        if (pic != null) androidx.compose.foundation.Image(pic.asImageBitmap(), null, Modifier.size(size * 0.6f), filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        else PIcon(e?.icon ?: fallback, IcoColors.fg(color, t.dark), size * 0.56f)
    }
}

/** iOS TrkGoalRing: track + gradient arc + centred content. */
@Composable
internal fun TrkGoalRing(progress: Float, size: Dp, line: Dp, accent: Color? = null, content: @Composable BoxScope.() -> Unit = {}) {
    val t = tt()
    val a = accent ?: t.accent
    val p by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), androidx.compose.animation.core.spring(), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(line / 2)) {
            drawArc(t.fg.copy(alpha = 0.14f), 0f, 360f, false, style = Stroke(line.toPx()))
            rotate(-90f) {
                drawArc(Brush.sweepGradient(listOf(a.copy(alpha = 0.6f), a, a.copy(alpha = 0.6f))), 0f, 360f * maxOf(0.001f, p), false, style = Stroke(line.toPx(), cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** Small stat card (iOS stat(v, t)). */
@Composable
internal fun TrkStat(value: String, label: String, modifier: Modifier = Modifier, valueSize: Int = 21) {
    GCard(modifier.heightIn(min = 70.dp), padding = PaddingValues(horizontal = 6.dp, vertical = 12.dp), corner = 18.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt(value, size = valueSize.sp, weight = FontWeight.ExtraBold, maxLines = 1, align = TextAlign.Center)
            Txt(label, size = 12.sp, weight = FontWeight.SemiBold, color = tt().sub, maxLines = 1, align = TextAlign.Center)
        }
    }
}

/** A reminder card: toggle + time row (iOS Toggle + DatePicker hourAndMinute). */
@Composable
internal fun TrkReminderCard(title: String, on: Boolean, onChange: (Boolean) -> Unit, h: Int, m: Int, onTime: (Int, Int) -> Unit) {
    GCard(padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        ToggleRow(title, on, onChange, icon = "bell.fill", iconColor = "gold")
        if (on) { Hr(); TimeRow(L("الوقت"), h, m, onTime) }
    }
}

internal tailrec fun Context.trkActivity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.trkActivity(); else -> null }

/** Date + time pickers (system dialogs), never after now. */
internal fun trkPickDateTime(ctx: Context, current: Long, onPick: (Long) -> Unit) {
    val c = TrkDay.cal(current)
    val d = DatePickerDialog(ctx, { _, y, mo, day ->
        TimePickerDialog(ctx, { _, h, mi ->
            val r = GregorianCalendar(y, mo, day, h, mi).timeInMillis
            onPick(minOf(r, System.currentTimeMillis()))
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    d.datePicker.maxDate = System.currentTimeMillis()
    d.show()
}

/**
 * Device-owner authentication for the locked «الإقلاع» section (iOS LAContext .deviceOwnerAuthentication = Face ID OR passcode).
 * API 30+: BiometricPrompt with BIOMETRIC_WEAK | DEVICE_CREDENTIAL. API 29: BiometricPrompt + setDeviceCredentialAllowed.
 * API 26–28: KeyguardManager.createConfirmDeviceCredentialIntent (the phone's own PIN/pattern/password screen; some phones offer the fingerprint there too).
 * No screen lock on the phone → unlocks directly (as iOS when canEvaluatePolicy fails).
 */
internal object QuitAuth {
    fun authenticate(act: Activity?, launchCredential: (android.content.Intent) -> Unit, onOk: () -> Unit) {
        val a = act ?: run { onOk(); return }
        val km = a.getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isDeviceSecure) { onOk(); return }
        val title = Emoji.strip(L("عدّاد الإقلاع")); val reason = Emoji.strip(L("افتح عدّادات الإقلاع"))
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching {
                val b = android.hardware.biometrics.BiometricPrompt.Builder(a).setTitle(title).setSubtitle(reason)
                if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                else { @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true) }
                b.build().authenticate(CancellationSignal(), a.mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { onOk() }
                })
            }.onFailure { credential(km, title, reason, launchCredential, onOk) }
        } else credential(km, title, reason, launchCredential, onOk)
    }
    private fun credential(km: KeyguardManager, title: String, reason: String, launch: (android.content.Intent) -> Unit, onOk: () -> Unit) {
        @Suppress("DEPRECATION") val i = km.createConfirmDeviceCredentialIntent(title, reason)
        if (i == null) onOk() else runCatching { launch(i) }.onFailure { onOk() }
    }
}
