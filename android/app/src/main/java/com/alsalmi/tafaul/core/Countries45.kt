package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/* v4.5 «الدول» (port of App/Countries45.swift): share of installs per country from GET /v1/countries (percentages only,
 * top 10 + «أخرى»). Hidden unless the dashboard switches show_countries ON. Nothing about this phone is sent. */

data class CountryShare(val code: String, val pct: Double)

object CountriesModel {
    val list = mutableStateOf<List<CountryShare>>(emptyList())
    val other = mutableStateOf(0.0)
    val loading = mutableStateOf(false)
    val failed = mutableStateOf(false)
    private var fetchedAt = 0L
    private var loadedCache = false
    private val codeRe = Regex("^[A-Z]{2}$")

    /** {"ok":true,"countries":[{"code":"SA","pct":45.9},…],"other_pct":3.2}; bad rows are skipped. */
    fun parse(text: String): Pair<List<CountryShare>, Double>? = runCatching {
        val j = JSONObject(text)
        if (!j.optBoolean("ok")) return null
        val a = j.optJSONArray("countries") ?: return null
        val out = ArrayList<CountryShare>()
        for (i in 0 until minOf(a.length(), 30)) {
            val r = a.optJSONObject(i) ?: continue
            val c = r.optString("code").uppercase()
            val p = r.optDouble("pct", -1.0)
            if (!codeRe.matches(c) || p < 0 || p > 100 || out.any { it.code == c }) continue
            out.add(CountryShare(c, p))
        }
        val o = j.optDouble("other_pct", 0.0).takeIf { it in 0.0..100.0 } ?: 0.0
        out to o
    }.getOrNull()

    fun ensureCache() {
        if (loadedCache) return
        loadedCache = true
        Prefs.str("countries.cache")?.let { parse(it) }?.let { (l, o) -> list.value = l; other.value = o }
    }

    fun refresh(force: Boolean = false) {
        ensureCache()
        if (SafeMode.active || loading.value) return
        if (!force && System.currentTimeMillis() - fetchedAt < 300_000L) return
        loading.value = true; failed.value = false
        Backend.io {
            val r = Backend.call("GET", Backend.base + "/v1/countries")
            val p = if (r.code == 200) r.body?.let { parse(it) } else null
            Backend.main {
                loading.value = false
                if (p != null) { list.value = p.first; other.value = p.second; fetchedAt = System.currentTimeMillis(); Prefs.setStr("countries.cache", r.body) }
                else failed.value = true
            }
        }
    }

    fun flag(code: String): String = code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    fun name(code: String): String = runCatching { java.util.Locale("", code).getDisplayCountry(Lang.numberLocale()) }.getOrNull()?.takeIf { it.isNotBlank() } ?: code
    fun percent(p: Double): String {
        val f = java.text.NumberFormat.getPercentInstance(Lang.numberLocale()).apply { maximumFractionDigits = if (p < 10) 1 else 0; minimumFractionDigits = 0 }
        return f.format(p / 100.0)
    }
    /** Home tile subtitle: the top country (from the last answer). */
    fun homeLine(): String? { ensureCache(); return list.value.firstOrNull()?.let { name(it.code) + " " + percent(it.pct) } }     // (Txt drops flag emoji)
}

@Composable
fun CountriesScreen(@Suppress("UNUSED_PARAMETER") r: Route) {
    Prefs.watch()
    val t = tt()
    LaunchedEffect(Unit) { CountriesModel.refresh() }
    val list by CountriesModel.list
    val other by CountriesModel.other
    val loading by CountriesModel.loading
    val failed by CountriesModel.failed
    Screen(L("الدول"), icon = "globe-hemisphere-east", iconColor = "blue") {
        GCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemedTile("globe-hemisphere-east", "blue", 44.dp)
                Txt(L("أكثر الدول استخداماً للتطبيق"), Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold)
            }
        }
        if (list.isNotEmpty()) {
            val maxP = maxOf(list.maxOf { it.pct }, other, 1.0)
            GCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (c in list) CountryRow(CountriesModel.flag(c.code), CountriesModel.name(c.code), c.pct, maxP, t.accent)
                    if (other > 0) CountryRow("🌐", L("أخرى"), other, maxP, t.accent.copy(alpha = 0.6f))
                }
            }
            Txt(L("النسب تقريبية، من التثبيتات حسب دولة الاتصال."), Modifier.fillMaxWidth(), size = 12.sp, color = t.sub, align = TextAlign.Center)
        } else if (loading) {
            EmptyState("hourglass", "blue", L("الدول"))
        } else if (failed) {
            EmptyState("wifi-slash", "slate", L("تعذّر التحميل، تحقق من الاتصال"))
            SecondaryButton(L("إعادة المحاولة"), { CountriesModel.refresh(force = true) }, Modifier.fillMaxWidth())
        } else {
            EmptyState("globe-hemisphere-east", "blue", L("لا توجد بيانات بعد"))
        }
    }
}

@Composable
private fun CountryRow(flag: String, name: String, pct: Double, maxP: Double, color: androidx.compose.ui.graphics.Color) {
    val t = tt()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(flag, fontSize = 26.sp)          // plain Text: Txt would turn the flag emoji into an icon
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(name, Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Txt(CountriesModel.percent(pct), size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(t.fg.copy(alpha = 0.10f))) {
                Box(Modifier.fillMaxWidth((pct / maxP).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
            }
        }
    }
}
