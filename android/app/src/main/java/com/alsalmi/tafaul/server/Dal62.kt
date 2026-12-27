package com.alsalmi.tafaul

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

// v5.0 (vc62) — «الدال على الخير»: a personal share link per install (short code made by the server), and two honest counters:
// how many times the link page was opened, and how many first app launches came with the code (from the link page's
// «فتح التطبيق» deep link, the code it copies on the download button, or a code typed in by hand). Nothing personal is stored:
// the server keeps the code, two counters, and one-way hashes of install ids (to count each install once).

object DalFeatures { val on get() = Remote.flag("dal_enabled", true) }

object Dal {
    val code get() = Prefs.str("dal.code")
    val opens get() = Prefs.int("dal.opens")
    val installs get() = Prefs.int("dal.installs")
    val busy = mutableStateOf(false)
    val err = mutableStateOf<String?>(null)
    // b84 (Marco): shown/shared link is the Telegram channel; the invite code
    // stays visible and rides in the share text to be typed in Dal.
    const val SHARE_LINK = "https://t.me/tafaulapp"
    fun link(c: String = code ?: "") = SHARE_LINK
    private val codeRe = Regex("(?:tafaul-ref:|/r/)([23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6})\\b")
    fun parse(s: String?): String? = s?.let { codeRe.find(it)?.groupValues?.get(1) } ?: s?.trim()?.uppercase()?.takeIf { Regex("^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6}$").matches(it) }

    private fun apply(o: JSONObject) {
        o.optString("code").takeIf { it.isNotBlank() }?.let { Prefs.setStr("dal.code", it) }
        if (o.has("opens")) Prefs.setInt("dal.opens", o.optInt("opens"))
        if (o.has("installs")) Prefs.setInt("dal.installs", o.optInt("installs"))
        Prefs.setLong("dal.at", System.currentTimeMillis())
    }
    /** Get (or make) this install's code, with the latest counts. */
    fun refresh() {
        if (busy.value) return
        if (Backend.networkEnabled && !Backend.online()) { err.value = L("تعذّر الاتصال الآن، حاول بعد شوي"); return }   // v5.1.1 offline: no waiting on a timeout
        busy.value = true; err.value = null
        Backend.io {
            val r = runCatching { Backend.call("POST", Backend.base + "/v1/ref/new", JSONObject().put("device_id", InstallID.value).toString()) }.getOrNull()
            val o = r?.json
            Backend.main {
                busy.value = false
                if (o != null && o.optBoolean("ok")) apply(o) else err.value = L("تعذّر الاتصال الآن، حاول بعد شوي")
            }
        }
    }
    val claimed get() = Prefs.str("dal.claimed")
    /** A first launch that carries a friend's code (once per install, never your own). */
    fun claim(c: String, via: String, done: (Boolean) -> Unit = {}) {
        if (claimed != null || c == code) { done(false); return }
        Backend.io {
            val r = runCatching { Backend.call("POST", Backend.base + "/v1/ref/install", JSONObject().put("code", c).put("device_id", InstallID.value).put("via", via).toString()) }.getOrNull()
            val ok = r?.json?.optBoolean("ok") == true
            Backend.main { if (ok) Prefs.setStr("dal.claimed", c); done(ok) }
        }
    }
    /** A fresh install (not an update) within its first two weeks may still enter a friend's code by hand. */
    fun canEnter(ctx: Context): Boolean = claimed == null && runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        pi.firstInstallTime == pi.lastUpdateTime || System.currentTimeMillis() - pi.firstInstallTime < 14 * 86_400_000L && Prefs.bool("dal.fresh")
    }.getOrDefault(false)
    /** First launch of a fresh install: the link page copied «tafaul-ref:XXXXXX» when the download button was tapped. */
    fun firstLaunch(ctx: Context) {
        if (Prefs.bool("dal.checked")) return
        Prefs.setBool("dal.checked", true)
        val fresh = runCatching { val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0); pi.firstInstallTime == pi.lastUpdateTime }.getOrDefault(false)
        if (!fresh || !DalFeatures.on) return
        Prefs.setBool("dal.fresh", true)
        runCatching {
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
            if (t != null && t.contains("tafaul-ref:")) parse(t)?.let { claim(it, "clipboard") }
        }
    }
    fun shareText(): String = L("حمّل تطبيق «تفاؤل»: أذكار، مصحف بصوت العفاسي، مسبحة، ومواقيت الصلاة — مجاني وبدون إعلانات") +
        "\n" + SHARE_LINK +
        (code?.let { "\n" + L("كود الدعوة: {0}", it) + "\n" + L("اكتب كود الدعوة في «الدال على الخير» ليُحسب لمن دعاك") } ?: "")
}

/** Route "dal" (arg = a friend's code from the deep link tafaul://dal/CODE). */
@Composable
fun DalScreen(r: Route) {
    val t = tt()
    val ctx = LocalContext.current
    Prefs.watch()
    LaunchedEffect(Unit) { Dal.refresh() }
    LaunchedEffect(r.arg) { Dal.parse(r.arg)?.let { c -> if (c != Dal.code) Dal.claim(c, "link") } }
    val gold = Color(0xFFE0A526)
    Screen(L("الدال على الخير"), icon = "share-network", iconColor = "blue") {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF0E6B5C), Color(0xFF14917A)))).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PIcon("share-network", Color.White, 40.dp, fill = true)
            Txt(L("انشر التطبيق بكود الدعوة، وتابع كم واحد وصله الخير من عندك"), size = 16.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.Center)
            val c = Dal.code
            if (c != null) {
                Txt(Dal.link(c), Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 8.dp), size = 14.sp, weight = FontWeight.SemiBold, color = Color.White, align = TextAlign.Center)
                Txt(L("كود دعوتك: {0}", c), Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 12.dp, vertical = 8.dp), size = 16.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(L("شارك رابطك"), { ShareHub.text(Dal.shareText()) }, Modifier.weight(1f), icon = "share-network", color = gold)
                    SecondaryButton(L("نسخ"), {
                        runCatching { ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("tafaul", Dal.shareText())) }
                        Sheets.toast(L("تم النسخ ✅"))
                    }, icon = "copy")
                }
            } else Txt(if (Dal.busy.value) L("جارٍ تجهيز رابطك…") else (Dal.err.value ?: ""), size = 14.sp, color = Color.White)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DalStat(Lang.num(Dal.opens), L("فتحوا رابطك"), "link", Modifier.weight(1f))
            DalStat(Lang.num(Dal.installs), L("حمّلوا وفتحوا التطبيق"), "download-simple", Modifier.weight(1f))
        }
        Txt(L("الأرقام تقريبية وصادقة: «فتحوا رابطك» عدد سابق من صفحة رابطك القديمة ولن يزيد مع رابط Telegram. «حمّلوا وفتحوا التطبيق» يُحسب حين يكتب من وصله التطبيق كود دعوتك في «الدال على الخير». لا نحفظ أي بيانات شخصية."), size = 12.sp, color = t.sub)
        if (Dal.busy.value) Txt(L("جارٍ التحديث…"), size = 12.sp, color = t.sub)
        else SecondaryButton(L("تحديث الأرقام"), { Dal.refresh() }, Modifier.fillMaxWidth(), icon = "arrows-clockwise")
        if (Dal.canEnter(ctx)) DalEnter()
        else Dal.claimed?.let { Txt(L("وصلك التطبيق من رابط صديق ({0}) — جزاه الله خيرًا", it), size = 12.sp, color = t.sub) }
    }
}

@Composable
private fun DalStat(n: String, label: String, icon: String, m: Modifier) {
    val t = tt()
    GCard(m, padding = PaddingValues(14.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PIcon(icon, t.accent, 22.dp)
            Txt(n, size = 34.sp, weight = FontWeight.Black, color = t.accent)
            Txt(label, size = 13.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
        }
    }
}

@Composable
private fun DalEnter() {
    val t = tt()
    var v by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    GCard(Modifier.fillMaxWidth()) {
        Txt(L("وصلك التطبيق من رابط صديق؟ اكتب رمزه (٦ أحرف) ليُحسب له"), size = 14.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TField(v, { v = it.uppercase().take(40) }, "ABC234", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            SecondaryButton(L("تأكيد"), {
                val c = Dal.parse(v)
                if (c == null) msg = L("الرمز غير صحيح") else Dal.claim(c, "typed") { ok -> msg = if (ok) L("شكرًا! حُسب لصاحب الرابط ✅") else L("ما قدرنا نحسبه، تأكد من الرمز") }
            })
        }
        msg?.let { Txt(it, size = 13.sp, color = t.sub) }
    }
}
