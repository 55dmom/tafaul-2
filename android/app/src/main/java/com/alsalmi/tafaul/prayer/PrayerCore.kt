package com.alsalmi.tafaul

import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.*

/* ===================== W2 prayer core: port of Shared/PrayerCalc.swift, PrayerStore.swift, Profile.swift, MoonPhase.swift ===================== */

/** Prayer (iOS enum Prayer). */
enum class PSalah(val sf: String) {
    fajr("sun.haze.fill"), sunrise("sunrise.fill"), dhuhr("sun.max.fill"), asr("sun.min.fill"), maghrib("sunset.fill"), isha("moon.fill");   // v4.5: no star motifs
    val title: String get() = when (this) {
        fajr -> L("الفجر"); sunrise -> L("الشروق"); dhuhr -> L("الظهر"); asr -> L("العصر"); maghrib -> maghribTitle(); isha -> L("العشاء")
    }
    companion object {
        val five = listOf(fajr, dhuhr, asr, maghrib, isha)
        /** The shared key «المغرب» is translated as the country (Morocco) in 7 of the 10 iOS tables — the prayer name is fixed here. */
        private val maghribNames = mapOf("en" to "Maghrib", "zh-Hans" to "昏礼", "hi" to "मग़रिब", "es" to "Maghrib", "fr" to "Maghrib", "bn" to "মাগরিব",
            "pt" to "Maghrib", "ru" to "Магриб", "id" to "Magrib", "ur" to "مغرب", "ckb" to "مەغریب", "kmr" to "مەغرەب")
        fun maghribTitle(): String = if (Lang.isArabic) L("المغرب") else Lang.overrides["المغرب"]?.get(Lang.current.code) ?: maghribNames[Lang.current.code] ?: L("المغرب")
    }
}

class PMethodParams(val fajrAngle: Double, val ishaAngle: Double, val ishaInterval: Int = 0, val adj: Map<PSalah, Int> = emptyMap())

/** Calculation method (iOS CalcMethod, same rawValues in "pr.method"). */
enum class PMethod {
    ummAlQura, iraq, muslimWorldLeague, egyptian, karachi, northAmerica, dubai, kuwait, qatar, singapore, turkey;
    val title: String get() = when (this) {
        ummAlQura -> L("أم القرى (السعودية)"); iraq -> L("العراق وإقليم كردستان"); muslimWorldLeague -> L("رابطة العالم الإسلامي"); egyptian -> L("الهيئة المصرية العامة للمساحة")
        karachi -> L("جامعة العلوم الإسلامية، كراتشي"); northAmerica -> L("أمريكا الشمالية (ISNA)"); dubai -> L("دبي"); kuwait -> L("الكويت")
        qatar -> L("قطر"); singapore -> L("سنغافورة وإندونيسيا وماليزيا"); turkey -> L("تركيا (ديانت)")
    }
    val params: PMethodParams get() = when (this) {
        ummAlQura -> PMethodParams(18.5, 0.0, 90)
        iraq -> PMethodParams(18.0, 17.0, adj = mapOf(PSalah.dhuhr to 1))
        muslimWorldLeague -> PMethodParams(18.0, 17.0, adj = mapOf(PSalah.dhuhr to 1))
        egyptian -> PMethodParams(19.5, 17.5, adj = mapOf(PSalah.dhuhr to 1))
        karachi -> PMethodParams(18.0, 18.0, adj = mapOf(PSalah.dhuhr to 1))
        northAmerica -> PMethodParams(15.0, 15.0, adj = mapOf(PSalah.dhuhr to 1))
        dubai -> PMethodParams(18.2, 18.2, adj = mapOf(PSalah.sunrise to -3, PSalah.dhuhr to 3, PSalah.asr to 3, PSalah.maghrib to 3))
        kuwait -> PMethodParams(18.0, 17.5)
        qatar -> PMethodParams(18.0, 0.0, 90)
        singapore -> PMethodParams(20.0, 18.0, adj = mapOf(PSalah.dhuhr to 1))
        turkey -> PMethodParams(18.0, 17.0, adj = mapOf(PSalah.sunrise to -7, PSalah.dhuhr to 5, PSalah.asr to 4, PSalah.maghrib to 7))
    }
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: ummAlQura }
}

enum class PMadhab {
    shafi, hanafi;
    val title: String get() = if (this == shafi) L("الجمهور (ظل المثل)") else L("الحنفي (ظل المثلين)")
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: shafi }
}

/** iOS SavedLocation (pref "pr.location", JSON; never synced). */
data class PLoc(val name: String, val latitude: Double, val longitude: Double, val timeZoneID: String?, val automatic: Boolean = false) {
    val timeZone: TimeZone get() = timeZoneID?.let { id -> TimeZone.getTimeZone(id).takeIf { it.id == id } } ?: TimeZone.getDefault()
    fun json(): String = JSONObject().put("name", name).put("latitude", latitude).put("longitude", longitude).put("timeZoneID", timeZoneID ?: JSONObject.NULL).put("automatic", automatic).toString()
    companion object {
        val riyadh = PLoc("الرياض", 24.7136, 46.6753, "Asia/Riyadh")
        fun parse(s: String?): PLoc? = runCatching { val o = JSONObject(s!!)
            PLoc(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude"), o.optString("timeZoneID").takeIf { it.isNotEmpty() && it != "null" }, o.optBoolean("automatic")) }.getOrNull()
    }
}

class PCity(val nameAr: String, val countryAr: String, val lat: Double, val lon: Double, val tz: String, val nameEn: String? = null, val countryEn: String? = null,
            val names: Map<String, String> = emptyMap()) {
    /** v5.3: the UI table first, then a name the city carries (server "names", name_en), then the Arabic. */
    val name get() = loc(nameAr, nameEn, names)
    val country get() = loc(countryAr, countryEn, emptyMap())
    val location get() = PLoc(nameAr, lat, lon, tz)
    companion object {
        private fun loc(ar: String, en: String?, names: Map<String, String>): String {
            if (Lang.isArabic) return ar
            names[Lang.current.code]?.takeIf { it.isNotBlank() }?.let { return it }
            val t = L(ar)
            if (t != ar && t != Lang.latinDigits(ar)) return t
            return en ?: names["en"] ?: t
        }
        /** v5.3: built-in list + the server list (cached for offline use). */
        val all: List<PCity> get() = PCities.merged()
        val builtIn: List<PCity> by lazy { listOf(
            PCity("الرياض", "السعودية", 24.7136, 46.6753, "Asia/Riyadh", "Riyadh", "Saudi Arabia"),
            PCity("مكة المكرمة", "السعودية", 21.3891, 39.8579, "Asia/Riyadh", "Makkah", "Saudi Arabia"),
            PCity("المدينة المنورة", "السعودية", 24.5247, 39.5692, "Asia/Riyadh", "Madinah", "Saudi Arabia"),
            PCity("جدة", "السعودية", 21.4858, 39.1925, "Asia/Riyadh", "Jeddah", "Saudi Arabia"),
            PCity("الدمام", "السعودية", 26.4207, 50.0888, "Asia/Riyadh", "Dammam", "Saudi Arabia"),
            PCity("الخبر", "السعودية", 26.2172, 50.1971, "Asia/Riyadh", "Khobar", "Saudi Arabia"),
            PCity("الأحساء", "السعودية", 25.3830, 49.5860, "Asia/Riyadh", "Al-Ahsa", "Saudi Arabia"),
            PCity("الطائف", "السعودية", 21.2703, 40.4158, "Asia/Riyadh", "Taif", "Saudi Arabia"),
            PCity("بريدة", "السعودية", 26.3260, 43.9750, "Asia/Riyadh", "Buraidah", "Saudi Arabia"),
            PCity("حائل", "السعودية", 27.5114, 41.7208, "Asia/Riyadh", "Hail", "Saudi Arabia"),
            PCity("تبوك", "السعودية", 28.3838, 36.5550, "Asia/Riyadh", "Tabuk", "Saudi Arabia"),
            PCity("أبها", "السعودية", 18.2164, 42.5053, "Asia/Riyadh", "Abha", "Saudi Arabia"),
            PCity("خميس مشيط", "السعودية", 18.3000, 42.7333, "Asia/Riyadh", "Khamis Mushait", "Saudi Arabia"),
            PCity("جازان", "السعودية", 16.8892, 42.5511, "Asia/Riyadh", "Jazan", "Saudi Arabia"),
            PCity("نجران", "السعودية", 17.5650, 44.2289, "Asia/Riyadh", "Najran", "Saudi Arabia"),
            PCity("الباحة", "السعودية", 20.0129, 41.4677, "Asia/Riyadh", "Al-Baha", "Saudi Arabia"),
            PCity("الجوف (سكاكا)", "السعودية", 29.9697, 40.2064, "Asia/Riyadh", "Al-Jouf (Sakaka)", "Saudi Arabia"),
            PCity("عرعر", "السعودية", 30.9753, 41.0381, "Asia/Riyadh", "Arar", "Saudi Arabia"),
            PCity("ينبع", "السعودية", 24.0895, 38.0618, "Asia/Riyadh", "Yanbu", "Saudi Arabia"),
            PCity("الجبيل", "السعودية", 27.0046, 49.6460, "Asia/Riyadh", "Jubail", "Saudi Arabia"),
            PCity("الكويت", "الكويت", 29.3759, 47.9774, "Asia/Kuwait", "Kuwait", "Kuwait"),
            PCity("الدوحة", "قطر", 25.2854, 51.5310, "Asia/Qatar", "Doha", "Qatar"),
            PCity("المنامة", "البحرين", 26.2285, 50.5860, "Asia/Bahrain", "Manama", "Bahrain"),
            PCity("أبوظبي", "الإمارات", 24.4539, 54.3773, "Asia/Dubai", "Abu Dhabi", "UAE"),
            PCity("دبي", "الإمارات", 25.2048, 55.2708, "Asia/Dubai", "Dubai", "UAE"),
            PCity("مسقط", "عُمان", 23.5880, 58.3829, "Asia/Muscat", "Muscat", "Oman"),
            PCity("صنعاء", "اليمن", 15.3694, 44.1910, "Asia/Aden", "Sanaa", "Yemen"),
            // v5.3 (vc53): Yemen — governorate capitals and main cities (sources in memory/tafaul_app.md)
            PCity("عدن", "اليمن", 12.8000, 45.0333, "Asia/Aden", "Aden", "Yemen"),
            PCity("تعز", "اليمن", 13.5789, 44.0219, "Asia/Aden", "Taiz", "Yemen"),
            PCity("الحديدة", "اليمن", 14.8022, 42.9511, "Asia/Aden", "Al Hudaydah", "Yemen"),
            PCity("إب", "اليمن", 13.9667, 44.1667, "Asia/Aden", "Ibb", "Yemen"),
            PCity("ذمار", "اليمن", 14.5500, 44.4017, "Asia/Aden", "Dhamar", "Yemen"),
            PCity("المكلا", "اليمن", 14.5333, 49.1333, "Asia/Aden", "Al Mukalla", "Yemen"),
            PCity("سيئون", "اليمن", 15.9667, 48.7833, "Asia/Aden", "Seiyun", "Yemen"),
            PCity("تريم", "اليمن", 16.0500, 49.0000, "Asia/Aden", "Tarim", "Yemen"),
            PCity("الشحر", "اليمن", 14.7608, 49.6069, "Asia/Aden", "Ash Shihr", "Yemen"),
            PCity("الغيضة", "اليمن", 16.2106, 52.1711, "Asia/Aden", "Al Ghaydah", "Yemen"),
            PCity("عتق", "اليمن", 14.5364, 46.8331, "Asia/Aden", "Ataq", "Yemen"),
            PCity("مأرب", "اليمن", 15.4600, 45.3276, "Asia/Aden", "Marib", "Yemen"),
            PCity("البيضاء", "اليمن", 13.9764, 45.5708, "Asia/Aden", "Al Bayda", "Yemen"),
            PCity("صعدة", "اليمن", 16.9400, 43.7592, "Asia/Aden", "Saada", "Yemen"),
            PCity("عمران", "اليمن", 15.6594, 43.9439, "Asia/Aden", "Amran", "Yemen"),
            PCity("حجة", "اليمن", 15.6950, 43.5975, "Asia/Aden", "Hajjah", "Yemen"),
            PCity("المحويت", "اليمن", 15.4694, 43.5453, "Asia/Aden", "Al Mahwit", "Yemen"),
            PCity("الجبين (ريمة)", "اليمن", 14.6897, 43.6194, "Asia/Aden", "Al Jabin (Raymah)", "Yemen"),
            PCity("الضالع", "اليمن", 13.6967, 44.7308, "Asia/Aden", "Ad Dali", "Yemen"),
            PCity("الحوطة (لحج)", "اليمن", 13.0500, 44.8833, "Asia/Aden", "Al Hawtah (Lahij)", "Yemen"),
            PCity("زنجبار", "اليمن", 13.1283, 45.3803, "Asia/Aden", "Zinjibar", "Yemen"),
            PCity("الحزم (الجوف)", "اليمن", 16.1642, 44.7767, "Asia/Aden", "Al Hazm (Al Jawf)", "Yemen"),
            PCity("حديبو (سقطرى)", "اليمن", 12.6488, 54.0190, "Asia/Aden", "Hadibu (Socotra)", "Yemen"),
            PCity("زبيد", "اليمن", 14.2000, 43.3167, "Asia/Aden", "Zabid", "Yemen"),
            PCity("باجل", "اليمن", 15.0590, 43.2873, "Asia/Aden", "Bajil", "Yemen"),
            PCity("رداع", "اليمن", 14.4144, 44.8403, "Asia/Aden", "Rada'a", "Yemen"),
            PCity("يريم", "اليمن", 14.2978, 44.3778, "Asia/Aden", "Yarim", "Yemen"),
            PCity("عمّان", "الأردن", 31.9454, 35.9284, "Asia/Amman", "Amman", "Jordan"),
            PCity("القدس", "فلسطين", 31.7683, 35.2137, "Asia/Jerusalem", "Jerusalem", "Palestine"),
            PCity("دمشق", "سوريا", 33.5138, 36.2765, "Asia/Damascus", "Damascus", "Syria"),
            // Tafaul 2: All Iraqi governorates & Kurdistan Region cities (including Zakho)
            PCity("زاخو", "العراق", 37.1436, 42.6859, "Asia/Baghdad", "Zakho", "Iraq", mapOf("ckb" to "زاخۆ", "kmr" to "زاخۆ")),
            PCity("دهوك", "العراق", 36.8671, 42.9884, "Asia/Baghdad", "Duhok", "Iraq", mapOf("ckb" to "دهۆک", "kmr" to "دهۆک")),
            PCity("أربيل", "العراق", 36.1911, 44.0092, "Asia/Baghdad", "Erbil", "Iraq", mapOf("ckb" to "هەولێر", "kmr" to "هەولێر")),
            PCity("السليمانية", "العراق", 35.5613, 45.4309, "Asia/Baghdad", "Sulaymaniyah", "Iraq", mapOf("ckb" to "سلێمانی", "kmr" to "سلێمانی")),
            PCity("حلبجة", "العراق", 35.1787, 45.9853, "Asia/Baghdad", "Halabja", "Iraq", mapOf("ckb" to "هەڵەبجە", "kmr" to "هەڵەبجە")),
            PCity("عقرة", "العراق", 36.7427, 43.8933, "Asia/Baghdad", "Akre", "Iraq", mapOf("ckb" to "ئاکرێ", "kmr" to "ئاکرێ")),
            PCity("سوران", "العراق", 36.6532, 44.5441, "Asia/Baghdad", "Soran", "Iraq", mapOf("ckb" to "سۆران", "kmr" to "سۆران")),
            PCity("العمادية", "العراق", 37.0921, 43.4877, "Asia/Baghdad", "Amedi", "Iraq", mapOf("ckb" to "ئامێدی", "kmr" to "ئامێدی")),
            PCity("سميل", "العراق", 36.8583, 42.8501, "Asia/Baghdad", "Semel", "Iraq", mapOf("ckb" to "سێمێل", "kmr" to "سێمێل")),
            PCity("شيخان", "العراق", 36.696, 43.3522, "Asia/Baghdad", "Shekhan", "Iraq", mapOf("ckb" to "شێخان", "kmr" to "شێخان")),
            PCity("كوية", "العراق", 36.0829, 44.6287, "Asia/Baghdad", "Koya", "Iraq", mapOf("ckb" to "کۆیە", "kmr" to "کۆیە")),
            PCity("شقلاوة", "العراق", 36.4042, 44.3256, "Asia/Baghdad", "Shaqlawa", "Iraq", mapOf("ckb" to "شەقڵاوە", "kmr" to "شەقڵاوە")),
            PCity("رانية", "العراق", 36.2551, 44.8824, "Asia/Baghdad", "Ranya", "Iraq", mapOf("ckb" to "ڕانیە", "kmr" to "ڕانیە")),
            PCity("قلعة دزة", "العراق", 36.183, 45.1211, "Asia/Baghdad", "Qaladiza", "Iraq", mapOf("ckb" to "قەڵادزێ", "kmr" to "قەڵادزێ")),
            PCity("كلار", "العراق", 34.629, 45.322, "Asia/Baghdad", "Kalar", "Iraq", mapOf("ckb" to "کەلار", "kmr" to "کەلار")),
            PCity("جمجمال", "العراق", 35.5336, 44.8343, "Asia/Baghdad", "Chamchamal", "Iraq", mapOf("ckb" to "چەمچەماڵ", "kmr" to "چەمچەماڵ")),
            PCity("بردرش", "العراق", 36.5036, 43.5868, "Asia/Baghdad", "Bardarash", "Iraq", mapOf("ckb" to "بەردەڕەش", "kmr" to "بەردەڕەش")),
            PCity("بغداد", "العراق", 33.3152, 44.3661, "Asia/Baghdad", "Baghdad", "Iraq", mapOf("ckb" to "بەغدا", "kmr" to "بەغدا")),
            PCity("البصرة", "العراق", 30.5085, 47.7804, "Asia/Baghdad", "Basra", "Iraq", mapOf("ckb" to "بەسرە", "kmr" to "بەسرە")),
            PCity("الموصل", "العراق", 36.3489, 43.1577, "Asia/Baghdad", "Mosul", "Iraq", mapOf("ckb" to "مووسڵ", "kmr" to "مووسڵ")),
            PCity("كركوك", "العراق", 35.4681, 44.3922, "Asia/Baghdad", "Kirkuk", "Iraq", mapOf("ckb" to "کەرکووک", "kmr" to "کەرکووک")),
            PCity("النجف", "العراق", 31.9959, 44.3146, "Asia/Baghdad", "Najaf", "Iraq", mapOf("ckb" to "نەجەف", "kmr" to "نەجەف")),
            PCity("كربلاء", "العراق", 32.616, 44.0249, "Asia/Baghdad", "Karbala", "Iraq", mapOf("ckb" to "کەربەلا", "kmr" to "کەربەلا")),
            PCity("الحلة (بابل)", "العراق", 32.4637, 44.4196, "Asia/Baghdad", "Hillah (Babylon)", "Iraq", mapOf("ckb" to "حلە (بابل)", "kmr" to "حلە (بابل)")),
            PCity("الرمادي", "العراق", 33.4258, 43.2992, "Asia/Baghdad", "Ramadi", "Iraq", mapOf("ckb" to "ڕەمادی", "kmr" to "ڕەمادی")),
            PCity("الفلوجة", "العراق", 33.3491, 43.786, "Asia/Baghdad", "Fallujah", "Iraq", mapOf("ckb" to "فەلووجە", "kmr" to "فەلووجە")),
            PCity("تكريت", "العراق", 34.6158, 43.6786, "Asia/Baghdad", "Tikrit", "Iraq", mapOf("ckb" to "تکریت", "kmr" to "تکریت")),
            PCity("سامراء", "العراق", 34.1983, 43.8742, "Asia/Baghdad", "Samarra", "Iraq", mapOf("ckb" to "سامەڕا", "kmr" to "سامەڕا")),
            PCity("بعقوبة", "العراق", 33.7486, 44.6436, "Asia/Baghdad", "Baqubah", "Iraq", mapOf("ckb" to "بەعقووبە", "kmr" to "بەعقووبە")),
            PCity("الكوت", "العراق", 32.5128, 45.8182, "Asia/Baghdad", "Kut", "Iraq", mapOf("ckb" to "کووت", "kmr" to "کووت")),
            PCity("الديوانية", "العراق", 31.9879, 44.9255, "Asia/Baghdad", "Diwaniyah", "Iraq", mapOf("ckb" to "دیوانیە", "kmr" to "دیوانیە")),
            PCity("الناصرية", "العراق", 31.0439, 46.2573, "Asia/Baghdad", "Nasiriyah", "Iraq", mapOf("ckb" to "ناسریە", "kmr" to "ناسریە")),
            PCity("العمارة", "العراق", 31.8356, 47.1448, "Asia/Baghdad", "Amarah", "Iraq", mapOf("ckb" to "عەمارە", "kmr" to "عەمارە")),
            PCity("السماوة", "العراق", 31.332, 45.2944, "Asia/Baghdad", "Samawah", "Iraq", mapOf("ckb" to "سەماوە", "kmr" to "سەماوە")),
            PCity("تلعفر", "العراق", 36.3742, 42.4533, "Asia/Baghdad", "Tal Afar", "Iraq", mapOf("ckb" to "تەلەعفەر", "kmr" to "تەلەعفەر")),
            PCity("سنجار", "العراق", 36.3209, 41.8766, "Asia/Baghdad", "Sinjar", "Iraq", mapOf("ckb" to "شنگال", "kmr" to "شنگال")),
            PCity("خانقين", "العراق", 34.3482, 45.3907, "Asia/Baghdad", "Khanaqin", "Iraq", mapOf("ckb" to "خانەقین", "kmr" to "خانەقین")),
            PCity("طوزخورماتو", "العراق", 34.8881, 44.6326, "Asia/Baghdad", "Tuz Khurmatu", "Iraq", mapOf("ckb" to "دووزخورماتوو", "kmr" to "دووزخورماتوو")),
            PCity("الزبير", "العراق", 30.3921, 47.7018, "Asia/Baghdad", "Zubayr", "Iraq", mapOf("ckb" to "زوبێر", "kmr" to "زوبێر")),
            PCity("الفاو", "العراق", 29.9742, 48.4731, "Asia/Baghdad", "Faw", "Iraq", mapOf("ckb" to "فاو", "kmr" to "فاو")),
            PCity("القائم", "العراق", 34.3914, 40.9885, "Asia/Baghdad", "Al-Qaim", "Iraq", mapOf("ckb" to "قائیم", "kmr" to "قائیم")),
            PCity("حديثة", "العراق", 34.1397, 42.3781, "Asia/Baghdad", "Haditha", "Iraq", mapOf("ckb" to "حەدیسە", "kmr" to "حەدیسە")),
            PCity("بيجي", "العراق", 34.9292, 43.4932, "Asia/Baghdad", "Baiji", "Iraq", mapOf("ckb" to "بێجی", "kmr" to "بێجی")),
            PCity("الكوفة", "العراق", 32.0297, 44.4031, "Asia/Baghdad", "Kufa", "Iraq", mapOf("ckb" to "کووفە", "kmr" to "کووفە")),
            PCity("الخرطوم", "السودان", 15.5007, 32.5599, "Africa/Khartoum", "Khartoum", "Sudan"),
            PCity("إسطنبول", "تركيا", 41.0082, 28.9784, "Europe/Istanbul", "Istanbul", "Turkey"),
            PCity("جاكرتا", "إندونيسيا", -6.2088, 106.8456, "Asia/Jakarta", "Jakarta", "Indonesia"),
            PCity("كوالالمبور", "ماليزيا", 3.1390, 101.6869, "Asia/Kuala_Lumpur", "Kuala Lumpur", "Malaysia"),
            PCity("لندن", "بريطانيا", 51.5074, -0.1278, "Europe/London", "London", "UK"),
            PCity("نيويورك", "أمريكا", 40.7128, -74.0060, "America/New_York", "New York", "USA")
        ) }
    }
}

/** v5.3 (vc53): prayer cities from the server (<api>/prayer/cities.json, editable in the panel), merged with the built-in list, cached on
 *  the phone for offline use. Server entry: {name_ar, name_en, country_ar, country_en, lat, lon, tz, names?{code: name}}. */
object PCities {
    val url get() = Backend.base + "/prayer/cities.json"
    private val file get() = java.io.File(App.ctx.filesDir, "prayer_cities.json")
    val ver = androidx.compose.runtime.mutableIntStateOf(0)
    @Volatile private var cache: List<PCity>? = null
    @Volatile private var fetchedAt = 0L

    fun parse(json: String): List<PCity> = runCatching {
        val o = json.trim().let { if (it.startsWith("[")) JSONObject().put("cities", org.json.JSONArray(it)) else JSONObject(it) }
        val a = o.optJSONArray("cities") ?: return emptyList()
        (0 until a.length()).mapNotNull { i ->
            val c = a.optJSONObject(i) ?: return@mapNotNull null
            if (c.optBoolean("disabled")) return@mapNotNull null
            val ar = c.optString("name_ar").trim(); val lat = c.optDouble("lat", Double.NaN); val lon = c.optDouble("lon", Double.NaN)
            val tz = c.optString("tz").trim()
            if (ar.isEmpty() || lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val okTz = tz.isNotEmpty() && java.util.TimeZone.getTimeZone(tz).id == tz
            val names = c.optJSONObject("names")?.let { n -> n.keys().asSequence().mapNotNull { k -> n.optString(k).takeIf { it.isNotBlank() }?.let { k to it } }.toMap() } ?: emptyMap()
            PCity(ar, c.optString("country_ar").trim().ifEmpty { "" }, lat, lon, if (okTz) tz else "UTC", c.optString("name_en").trim().ifEmpty { null },
                c.optString("country_en").trim().ifEmpty { null }, names)
        }
    }.getOrDefault(emptyList())

    /** Pure: built-in first (in order), then the server cities that aren't already there (same Arabic name, or within 3 km). */
    fun merge(builtIn: List<PCity>, server: List<PCity>): List<PCity> {
        val out = ArrayList(builtIn)
        for (c in server) {
            val dup = out.indexOfFirst { it.nameAr == c.nameAr || PGeo.km(it.lat, it.lon, c.lat, c.lon) < 3.0 }
            if (dup < 0) out.add(c)
        }
        return out
    }
    @Volatile private var cacheStamp = -1L
    fun cached(): List<PCity> {
        val stamp = runCatching { if (file.exists()) file.lastModified() + file.length() else 0L }.getOrDefault(0L)
        cache?.let { if (stamp == cacheStamp) return it }
        val l = runCatching { if (file.exists()) parse(file.readText()) else emptyList() }.getOrDefault(emptyList())
        cache = l; cacheStamp = stamp
        return l
    }
    fun merged(): List<PCity> = merge(PCity.builtIn, cached())

    /** Fetch the server list (≤ every 6 h, never blocking the UI); keeps the cached copy when offline. */
    fun refresh(force: Boolean = false) {
        if (!Backend.networkEnabled || (!force && System.currentTimeMillis() - fetchedAt < 6 * 3_600_000L)) return
        fetchedAt = System.currentTimeMillis()
        Backend.io {
            val r = Backend.call("GET", url, timeoutMs = 8000)
            val body = r.body
            if (r.code == 200 && body != null && runCatching { JSONObject(body).has("cities") }.getOrDefault(false)) {
                val list = parse(body)
                runCatching { java.io.File(App.ctx.filesDir, "prayer_cities.tmp").apply { writeText(body); renameTo(file) } }
                cache = null
                Backend.main { ver.intValue++ }
            }
        }
    }

    /** The name to show for a stored location name (a city's Arabic name → the UI language). */
    fun label(name: String): String = merged().firstOrNull { it.nameAr == name }?.name ?: L(name)

    private fun plainAr(s: String) = ctPlain(s).replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    /** Search Arabic (letters only, with or without «ال»), English and the UI-language name. */
    fun matches(c: PCity, q0: String): Boolean {
        val q = q0.trim(); if (q.isEmpty()) return true
        val qa = plainAr(q).removePrefix("ال")
        val hay = listOf(c.nameAr, c.countryAr)
        if (qa.isNotEmpty() && hay.any { plainAr(it).contains(qa) }) return true
        val ql = q.lowercase()
        val lat = listOfNotNull(c.nameEn, c.countryEn, c.name, c.country) + c.names.values
        return lat.any { it.lowercase().contains(ql) || it.lowercase().replace("'", "").replace("-", " ").contains(ql.replace("'", "").replace("-", " ")) }
    }
    /** Built-in + server first, then the embedded world database (GeoNames). Empty query: familiar list only. */
    fun search(q: String): List<PCity> {
        val base = merged().filter { matches(it, q) }
        if (q.isBlank()) return base
        val seen = base.mapTo(HashSet()) { "${(it.lat * 100).toInt()},${(it.lon * 100).toInt()}" }
        val out = ArrayList(base)
        for (c in PCityDB.search(q)) {
            if (seen.add("${(c.lat * 100).toInt()},${(c.lon * 100).toInt()}")) out.add(c)
            if (out.size >= 120) break
        }
        return out
    }

    /** The nearest known city within [maxKm] km, or null. */
    fun nearest(lat: Double, lon: Double, maxKm: Double = 50.0, list: List<PCity> = merged() + PCityDB.all()): PCity? =
        list.minByOrNull { PGeo.km(lat, lon, it.lat, it.lon) }?.takeIf { PGeo.km(lat, lon, it.lat, it.lon) <= maxKm }
    fun coordName(lat: Double, lon: Double) = String.format(java.util.Locale.US, "%.2f°, %.2f°", lat, lon)
}

object PGeo {
    fun km(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371.0; val p1 = Math.toRadians(a); val p2 = Math.toRadians(c)
        val dp = p2 - p1; val dl = Math.toRadians(d - b)
        val h = Math.sin(dp / 2).let { it * it } + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0)))
    }
}

/** Day keys "yyyy-MM-dd" (Gregorian, POSIX), device time zone — iOS DayKey. */
object PDay {
    private val fmt = ThreadLocal.withInitial { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { calendar = java.util.GregorianCalendar() } }
    fun of(t: Long): String { val f = fmt.get()!!; f.timeZone = TimeZone.getDefault(); return f.format(Date(t)) }
    fun date(k: String): Long? = runCatching { val f = fmt.get()!!; f.timeZone = TimeZone.getDefault(); f.parse(k)!!.time }.getOrNull()
    fun start(t: Long): Long = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun add(t: Long, days: Int): Long = Calendar.getInstance().apply { timeInMillis = t; add(Calendar.DAY_OF_YEAR, days) }.timeInMillis
    fun today() = start(System.currentTimeMillis())
    fun same(a: Long, b: Long) = start(a) == start(b)
    fun weekday(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_WEEK)
}

/** One day's times. */
class PTimes(val day: Long, val fajr: Long, val sunrise: Long, val dhuhr: Long, val asr: Long, val maghrib: Long, val isha: Long) {
    fun time(p: PSalah) = when (p) { PSalah.fajr -> fajr; PSalah.sunrise -> sunrise; PSalah.dhuhr -> dhuhr; PSalah.asr -> asr; PSalah.maghrib -> maghrib; PSalah.isha -> isha }
}

/** Prayer times on adhan-java 1.2.1, with the iOS method table (angles, intervals, minute adjustments, Umm al-Qura 120 min in Ramadan, 1/7 night above 48°). */
object PCalc {
    private val cache = object : LinkedHashMap<String, PTimes?>(64, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, PTimes?>) = size > 64 }

    fun times(day: Long, loc: PLoc, method: PMethod, madhab: PMadhab): PTimes? {
        val tz = loc.timeZone
        val c = Calendar.getInstance(tz).apply { timeInMillis = day }
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH) + 1; val d = c.get(Calendar.DAY_OF_MONTH)
        val key = "$y-$m-$d|${loc.latitude},${loc.longitude},${tz.id}|$method|$madhab"
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val r = runCatching {
            val p = method.params
            val ramadan = method == PMethod.ummAlQura && PHijri.month(Calendar.getInstance(tz).apply { set(y, m - 1, d, 12, 0, 0) }.timeInMillis, tz) == 9
            val cp = if (p.ishaInterval > 0) com.batoulapps.adhan.CalculationParameters(p.fajrAngle, if (ramadan) 120 else p.ishaInterval)
                     else com.batoulapps.adhan.CalculationParameters(p.fajrAngle, p.ishaAngle)
            cp.madhab = if (madhab == PMadhab.hanafi) com.batoulapps.adhan.Madhab.HANAFI else com.batoulapps.adhan.Madhab.SHAFI
            cp.highLatitudeRule = if (abs(loc.latitude) > 48) com.batoulapps.adhan.HighLatitudeRule.SEVENTH_OF_THE_NIGHT else com.batoulapps.adhan.HighLatitudeRule.MIDDLE_OF_THE_NIGHT
            cp.methodAdjustments = com.batoulapps.adhan.PrayerAdjustments(p.adj[PSalah.fajr] ?: 0, p.adj[PSalah.sunrise] ?: 0, p.adj[PSalah.dhuhr] ?: 0, p.adj[PSalah.asr] ?: 0, p.adj[PSalah.maghrib] ?: 0, p.adj[PSalah.isha] ?: 0)
            val t = com.batoulapps.adhan.PrayerTimes(com.batoulapps.adhan.Coordinates(loc.latitude, loc.longitude), com.batoulapps.adhan.data.DateComponents(y, m, d), cp)
            val start = Calendar.getInstance(tz).apply { set(y, m - 1, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            PTimes(start, t.fajr.time, t.sunrise.time, t.dhuhr.time, t.asr.time, t.maghrib.time, t.isha.time)
        }.getOrNull()
        synchronized(cache) { cache[key] = r }
        return r
    }
    fun clear() = synchronized(cache) { cache.clear() }

    /** Next obligatory prayer after `now` (iOS PrayerSchedule.next). */
    fun next(now: Long, loc: PLoc, method: PMethod, madhab: PMadhab): Pair<PSalah, Long>? {
        for (off in 0..2) {
            val t = times(now + off * 86_400_000L, loc, method, madhab) ?: continue
            for (p in PSalah.five) if (t.time(p) > now) return p to t.time(p)
        }
        return null
    }

    fun timeString(t: Long, tz: TimeZone, ampm: Boolean = false): String =
        java.text.SimpleDateFormat(if (ampm) "h:mm a" else "h:mm", Lang.numberLocale()).apply { timeZone = tz }.format(Date(t))
}

/** Umm al-Qura Hijri (iOS Hijri). */
object PHijri {
    private fun cal(tz: TimeZone = TimeZone.getDefault()): IslamicCalendar =
        IslamicCalendar(android.icu.util.TimeZone.getTimeZone(tz.id)).apply { calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
    private fun uloc(): ULocale {
        val base = if (Lang.current == AppLang.ar) "ar_SA" else ULocale.forLocale(Lang.locale).toString()
        return ULocale(base + "@calendar=islamic-umalqura" + if (Lang.current == AppLang.ar) ";numbers=arab" else "")
    }
    fun fields(t: Long, tz: TimeZone = TimeZone.getDefault()): Triple<Int, Int, Int> { val c = cal(tz); c.timeInMillis = t
        return Triple(c.get(android.icu.util.Calendar.YEAR), c.get(android.icu.util.Calendar.MONTH) + 1, c.get(android.icu.util.Calendar.DAY_OF_MONTH)) }
    fun month(t: Long, tz: TimeZone = TimeZone.getDefault()) = fields(t, tz).second
    fun day(t: Long) = fields(t).third
    fun format(t: Long, pattern: String): String = runCatching {
        val f = android.icu.text.SimpleDateFormat(pattern, uloc()); f.calendar = cal(); f.timeZone = android.icu.util.TimeZone.getDefault(); f.format(Date(t))
    }.getOrDefault("")
    /** «٣ جمادى الأولى ١٤٤٨ هـ» */
    fun string(t: Long = System.currentTimeMillis(), year: Boolean = true): String = format(t, if (year) "d MMMM y" else "d MMMM") + (if (year) L(" هـ") else "")
    fun weekday(t: Long = System.currentTimeMillis()): String = java.text.SimpleDateFormat("EEEE", Lang.locale).format(Date(t))
    /** Start (local midnight) of the Hijri month `offset` months from today, and its length in days. */
    fun monthDays(offset: Int): List<Long> {
        val c = cal(); c.timeInMillis = System.currentTimeMillis(); c.add(android.icu.util.Calendar.MONTH, offset); c.set(android.icu.util.Calendar.DAY_OF_MONTH, 1)
        val n = c.getActualMaximum(android.icu.util.Calendar.DAY_OF_MONTH)
        val first = PDay.start(c.timeInMillis)
        return List(n) { PDay.start(PDay.add(first, it)) }
    }
}

object PQibla {
    const val kLat = 21.4225241; const val kLon = 39.8261818
    fun bearing(lat: Double, lon: Double): Double {
        val phi = Math.toRadians(lat); val lam = Math.toRadians(lon); val phiK = Math.toRadians(kLat); val lamK = Math.toRadians(kLon)
        val b = Math.toDegrees(atan2(sin(lamK - lam), cos(phi) * tan(phiK) - sin(phi) * cos(lamK - lam)))
        return (b + 360) % 360
    }
    fun distanceKm(lat: Double, lon: Double): Double {
        val r = 6371.0; val p1 = Math.toRadians(lat); val p2 = Math.toRadians(kLat); val dp = p2 - p1; val dl = Math.toRadians(kLon - lon)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}

/** Moon phase (Meeus ch. 48), iOS MoonPhase. */
class PMoon(val phase: Double, val illumination: Double) {
    val index: Int get() = (Math.round(phase * 8).toInt()) % 8
    val name: String get() = when (index) { 0 -> L("محاق"); 1 -> L("هلال"); 2 -> L("تربيع أول"); 3 -> L("أحدب متزايد"); 4 -> L("بدر"); 5 -> L("أحدب متناقص"); 6 -> L("تربيع ثاني"); else -> L("هلال أخير") }
    val percent: Int get() = Math.round(illumination * 100).toInt()
    companion object {
        fun at(t: Long): PMoon {
            val jd = t / 86_400_000.0 + 2440587.5; val T = (jd - 2451545.0) / 36525.0
            fun n(x: Double): Double { val y = x % 360; return if (y < 0) y + 360 else y }
            val r = PI / 180
            val d = n(297.8501921 + 445267.1114034 * T - 0.0018819 * T * T)
            val m = n(357.5291092 + 35999.0502909 * T - 0.0001536 * T * T)
            val mp = n(134.9633964 + 477198.8675055 * T + 0.0087414 * T * T)
            val i = 180 - d - 6.289 * sin(mp * r) + 2.100 * sin(m * r) - 1.274 * sin((2 * d - mp) * r) - 0.658 * sin(2 * d * r) - 0.214 * sin(2 * mp * r) - 0.110 * sin(d * r)
            val k = (1 + cos(i * r)) / 2
            return PMoon(n(180 - i) / 360, k.coerceIn(0.0, 1.0))
        }
        fun daysToFull(t: Long = System.currentTimeMillis()): Int {
            var prev = at(t).phase
            if (prev in 0.48..0.52) return 0
            for (h in 1..31 * 24) { val p = at(t + h * 3_600_000L).phase; if (prev < 0.5 && p >= 0.5) return Math.round(h / 24.0).toInt(); prev = p }
            return 15
        }
    }
}

/** Sunnah prayers (iOS Sunnah). */
enum class PSunnah(val sf: String) {
    fajrBefore("sun.haze"), dhuhrBefore("sun.max"), dhuhrAfter("sun.max"), maghribAfter("sunset"), ishaAfter("moon.stars"), witr("moon"), duha("sun.horizon");
    val title: String get() = when (this) { fajrBefore -> L("قبل الفجر"); dhuhrBefore -> L("قبل الظهر"); dhuhrAfter -> L("بعد الظهر"); maghribAfter -> L("بعد المغرب"); ishaAfter -> L("بعد العشاء"); witr -> L("الوتر"); duha -> L("الضحى") }
    val rakat: String? get() = when (this) { fajrBefore, dhuhrAfter, maghribAfter, ishaAfter -> L("ركعتان"); dhuhrBefore -> L("٤ ركعات"); else -> null }
    val bit: Int get() = 1 shl (16 + ordinal)
}

/** Settings + tracker (iOS PrayerStore). Records are NOT synced. */
object PStore {
    /** Monotonic revision bumped immediately on any location, method, or madhab change so every Compose screen recomposes at once. */
    val revision = mutableIntStateOf(0)
    private val _locationFlow = MutableStateFlow(PLoc.riyadh)
    val locationFlow: StateFlow<PLoc> = _locationFlow.asStateFlow()
    private val _timesFlow = MutableStateFlow<PTimes?>(null)
    val timesFlow: StateFlow<PTimes?> = _timesFlow.asStateFlow()
    private val _nextFlow = MutableStateFlow<Pair<PSalah, Long>?>(null)
    val nextFlow: StateFlow<Pair<PSalah, Long>?> = _nextFlow.asStateFlow()

    var method: PMethod
        get() = PMethod.of(Prefs.str("pr.method")); set(v) { Prefs.setStr("pr.method", v.name); settingsChanged() }
    var madhab: PMadhab
        get() = PMadhab.of(Prefs.str("pr.madhab")); set(v) { Prefs.setStr("pr.madhab", v.name); settingsChanged() }
    var location: PLoc
        get() = PLoc.parse(Prefs.str("pr.location")) ?: PLoc.riyadh
        set(v) {
            Prefs.setStr("pr.location", v.json())
            autoMethodForLocation(v)
            settingsChanged()
        }
    var checkReminders: Boolean
        get() = Prefs.bool("pr.checks", true); set(v) { Prefs.setBool("pr.checks", v); PNotif.reschedule() }
    var checkDelay: Int
        get() = if (Prefs.has("pr.checkDelay")) Prefs.int("pr.checkDelay") else 30; set(v) { Prefs.setInt("pr.checkDelay", v); PNotif.reschedule() }
    var fastReminders: Boolean
        get() = Prefs.bool("fast.rem"); set(v) { Prefs.setBool("fast.rem", v); PNotif.reschedule() }

    /** Select a city from the picker and immediately refresh prayer times, countdown, Adhan alarms, notifications, and widgets. */
    fun selectCity(city: PCity) {
        Prefs.setBool("loc.userPicked", true)
        location = city.location
    }

    /** Record an explicit manual calculation method chosen by the user. */
    fun setMethodManual(v: PMethod) {
        Prefs.setBool("pr.method.manual", true)
        method = v
    }

    /** Auto-select exact official method when switching into Iraq (18°/17°) or Saudi Arabia (Umm Al-Qura), unless user locked a manual method. */
    private fun autoMethodForLocation(loc: PLoc) {
        if (Prefs.bool("pr.method.manual", false)) return
        // v5.3.0 b72: a suitable method per country/zone (manual choice always wins, above).
        val tz = loc.timeZoneID ?: ""
        val suggested = when (tz) {
            "Asia/Baghdad" -> PMethod.iraq
            "Asia/Riyadh" -> PMethod.ummAlQura
            "Africa/Cairo" -> PMethod.egyptian
            "Asia/Karachi" -> PMethod.karachi
            "Asia/Dubai" -> PMethod.dubai
            "Asia/Kuwait" -> PMethod.kuwait
            "Asia/Qatar" -> PMethod.qatar
            "Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura" -> PMethod.singapore
            "Europe/Istanbul", "Asia/Istanbul" -> PMethod.turkey
            else -> if (tz.startsWith("America/")) PMethod.northAmerica else PMethod.muslimWorldLeague
        }
        if (PMethod.of(Prefs.str("pr.method")) != suggested) {
            Prefs.setStr("pr.method", suggested.name)
        }
    }

    /** Synchronously clear cached prayer times, recompute and emit new state, and immediately reschedule Adhan, notifications, and Glance widgets. */
    fun refreshNow(now: Long = System.currentTimeMillis()) {
        PCalc.clear()
        val loc = location
        val m = method
        val md = madhab
        _locationFlow.value = loc
        _timesFlow.value = PCalc.times(now, loc, m, md)
        _nextFlow.value = PCalc.next(now, loc, m, md)
        revision.intValue++
    }

    private fun settingsChanged() {
        refreshNow()
        runCatching { Adhan.replan() }
        PNotif.reschedule()
        runCatching { AppHooks.widgets(App.ctx) }
    }

    val trackStart: Long get() {
        if (!Prefs.has("trackStart")) Prefs.setLong("trackStart", PDay.today())
        return Prefs.long("trackStart")
    }

    // ---- records
    @Volatile private var recCache: Pair<String?, MutableMap<String, Int>>? = null
    private fun records(): MutableMap<String, Int> {
        val raw = Prefs.str("pr.records")
        recCache?.let { if (it.first == raw) return it.second }
        val m = HashMap<String, Int>()
        runCatching { val o = JSONObject(raw ?: "{}"); o.keys().forEach { k -> m[k] = o.optInt(k) } }
        recCache = raw to m
        return m
    }
    private fun saveRecords(m: Map<String, Int>) { val s = JSONObject(m as Map<*, *>).toString(); recCache = s to m.toMutableMap(); Prefs.setStr("pr.records", s) }
    fun recordKeys(): Set<String> = records().keys

    fun times(day: Long = System.currentTimeMillis()) = PCalc.times(day, location, method, madhab)
    fun next(after: Long = System.currentTimeMillis()) = PCalc.next(after, location, method, madhab)
    fun timeString(t: Long) = PCalc.timeString(t, location.timeZone)

    private fun idx(p: PSalah) = PSalah.five.indexOf(p).coerceAtLeast(0)
    fun mask(day: Long) = records()[PDay.of(day)] ?: 0
    fun prayed(p: PSalah, day: Long = System.currentTimeMillis()) = mask(day) and (1 shl idx(p)) != 0
    fun missed(p: PSalah, day: Long = System.currentTimeMillis()) = mask(day) and (1 shl (5 + idx(p))) != 0
    fun prayedCount(day: Long) = PSalah.five.count { prayed(it, day) }
    fun complete(day: Long) = prayedCount(day) == 5
    fun set(p: PSalah, day: Long, yes: Boolean?) {
        val k = PDay.of(day); val m = records().toMutableMap(); var v = m[k] ?: 0; val i = idx(p)
        v = v and (1 shl i).inv() and (1 shl (5 + i)).inv()
        if (yes != null) v = v or (if (yes) 1 shl i else 1 shl (5 + i))
        m[k] = v; saveRecords(m)
        runCatching { Reminders.cancel("pray.$k.${p.ordinal}"); Reminders.cancel("pray.$k.${p.ordinal}.later")
            androidx.core.app.NotificationManagerCompat.from(App.ctx).cancel("pray.$k.${p.ordinal}".hashCode()) }
        runCatching { AppHooks.widgets(App.ctx) }
    }
    fun sunnahDone(s: PSunnah, day: Long = System.currentTimeMillis()) = mask(day) and s.bit != 0
    fun toggleSunnah(s: PSunnah, day: Long = System.currentTimeMillis()) { val k = PDay.of(day); val m = records().toMutableMap(); m[k] = (m[k] ?: 0) xor s.bit; saveRecords(m) }
    fun sunnahCount(day: Long) = PSunnah.entries.count { sunnahDone(it, day) }

    fun fullStreak() = streak { complete(it) }
    fun streak(p: PSalah) = streak { prayed(p, it) }
    private fun streak(ok: (Long) -> Boolean): Int {
        var day = PDay.today(); var n = 0
        if (ok(day)) n = 1
        day = PDay.add(day, -1)
        var g = 0
        while (g < 4000) { if (ok(day)) n++ else if (!PProfile.excused(day)) break; day = PDay.add(day, -1); g++ }
        return n
    }
    fun bestFullStreak(): Int {
        val first = records().keys.mapNotNull { PDay.date(it) }.minOrNull() ?: return 0
        var best = 0; var run = 0; var day = PDay.start(first); val end = PDay.today()
        while (day <= end) { if (complete(day)) { run++; best = max(best, run) } else if (!PProfile.excused(day)) run = 0; day = PDay.start(PDay.add(day, 1)) }
        return best
    }
    /** Days that count in a range (from first use, up to today, minus excused days). */
    fun countedDays(from: Long, to: Long): List<Long> {
        var day = max(PDay.start(from), trackStart); val end = min(PDay.start(to), PDay.today()); val out = ArrayList<Long>()
        while (day <= end) { if (!PProfile.excused(day)) out.add(day); day = PDay.start(PDay.add(day, 1)) }
        return out
    }
    fun fardStats(days: List<Long>, only: PSalah? = null): Pair<Int, Int> {
        val now = System.currentTimeMillis(); val today = PDay.today(); val tt = times(now); var pr = 0; var due = 0
        for (day in days) for (q in PSalah.five) if (only == null || only == q) {
            val isDue = if (day < today) true else (tt?.let { it.time(q) <= now } ?: true)
            val done = prayed(q, day)
            if (isDue || done) due++
            if (done) pr++
        }
        return pr to due
    }
    // ---- fasting
    fun fasted(day: Long) = Prefs.strList("fast.days").contains(PDay.of(day))
    fun toggleFast(day: Long) { val k = PDay.of(day); val s = Prefs.strList("fast.days").toMutableList(); if (!s.remove(k)) s.add(k); Prefs.setStrList("fast.days", s) }

    fun adhkarDone(session: String, day: Long) = Prefs.strList("adhkar.done.$session").contains(PDay.of(day))
}

/** Voluntary fasting day tags (iOS FastTag). */
enum class PFastTag(val color: Long) {
    monThu(0xFF59A6FF), white(0xFFF2F2D9), arafah(0xFFFFBF4D), ashura(0xFF8CE699), tasua(0xFF8CE699), shawwal(0xFFD999FF), ramadan(0xFFFACC66), eid(0xFFFF7380);
    val title: String get() = when (this) { monThu -> L("الاثنين والخميس"); white -> L("الأيام البيض"); arafah -> L("يوم عرفة"); ashura -> L("عاشوراء"); tasua -> L("تاسوعاء"); shawwal -> L("ست من شوال"); ramadan -> L("رمضان"); eid -> L("يوم عيد") }
    companion object {
        fun tags(day: Long): List<PFastTag> {
            val (_, hm, hd) = PHijri.fields(day + 12 * 3_600_000L)
            if ((hm == 10 && hd == 1) || (hm == 12 && hd in 10..13)) return listOf(eid)
            if (hm == 9) return listOf(ramadan)
            val out = ArrayList<PFastTag>()
            if (hm == 12 && hd == 9) out.add(arafah)
            if (hm == 1 && hd == 10) out.add(ashura)
            if (hm == 1 && hd == 9) out.add(tasua)
            if (hd in 13..15) out.add(white)
            if (hm == 10 && hd >= 2) out.add(shawwal)
            val wd = PDay.weekday(day); if (wd == Calendar.MONDAY || wd == Calendar.THURSDAY) out.add(monThu)
            return out
        }
    }
}

/** Commitment indicator 60/20/10/10 (iOS Commitment). */
class PCommitment(val fard: Double, val sunnah: Double, val fasting: Double, val adhkar: Double) {
    val score get() = fard * 0.6 + sunnah * 0.2 + fasting * 0.1 + adhkar * 0.1
    val percent get() = Math.round(score * 100).toInt()
    val label: String get() = when { percent >= 90 -> L("ممتاز"); percent >= 75 -> L("جيد جداً"); percent >= 50 -> L("جيد"); else -> L("يحتاج همة") }
    companion object {
        const val fastingTarget = 3
        fun monthBounds(anyDay: Long): Pair<Long, Long> {
            val c = Calendar.getInstance().apply { timeInMillis = anyDay; set(Calendar.DAY_OF_MONTH, 1) }
            val s = PDay.start(c.timeInMillis); c.timeInMillis = s; c.add(Calendar.MONTH, 1)
            return s to PDay.add(PDay.start(c.timeInMillis), -1)
        }
        fun month(anyDay: Long): PCommitment? {
            val (s, e) = monthBounds(anyDay)
            val days = PStore.countedDays(s, e)
            if (days.isEmpty()) return null
            val (pr, due) = PStore.fardStats(days)
            val fard = if (due == 0) 0.0 else pr.toDouble() / due
            val sunnah = days.sumOf { PStore.sunnahCount(it) }.toDouble() / (days.size * PSunnah.entries.size)
            val fasting = min(1.0, days.count { PStore.fasted(it) }.toDouble() / fastingTarget)
            val adhkar = days.sumOf { (if (PStore.adhkarDone("sabah", it)) 1 else 0) + (if (PStore.adhkarDone("masa", it)) 1 else 0) }.toDouble() / (days.size * 2)
            return PCommitment(fard, sunnah, fasting, adhkar)
        }
    }
}

/** Profile: gender / age / period log (iOS ProfileStore). gender/age/done are synced keys, periods stay local. */
object PProfile {
    val ageRanges: List<String> get() = listOf(L("أقل من ١٣"), L("١٣–١٧"), L("١٨–٢٤"), L("٢٥–٣٤"), L("٣٥–٤٤"), L("٤٥–٥٤"), L("٥٥ فأكثر"))
    class Period(val id: String, val kind: String, val start: Long, val end: Long?) {
        val title: String get() = if (kind == "nifas") L("النفاس") else L("الحيض")
        fun json() = JSONObject().put("id", id).put("kind", kind).put("start", start).put("end", end ?: JSONObject.NULL)
    }
    var gender: String?
        get() = Prefs.str("pf.gender")?.takeIf { it == "male" || it == "female" }
        set(v) { Prefs.setStr("pf.gender", v); PNotif.reschedule() }
    var age: Int
        get() = if (Prefs.has("pf.age")) Prefs.int("pf.age", -1) else -1
        set(v) { Prefs.setInt("pf.age", v) }
    val isFemale get() = gender == "female"
    val ageTitle get() = ageRanges.getOrNull(age) ?: "—"

    @Volatile private var cache: Pair<String?, List<Period>>? = null
    val periods: List<Period> get() {
        val raw = Prefs.str("pf.periods"); cache?.let { if (it.first == raw) return it.second }
        val l = runCatching { val a = JSONArray(raw ?: "[]"); List(a.length()) { a.getJSONObject(it).let { o -> Period(o.optString("id"), o.optString("kind", "haid"), o.getLong("start"), if (o.isNull("end")) null else o.optLong("end")) } } }.getOrDefault(emptyList())
        cache = raw to l; return l
    }
    private fun save(l: List<Period>) { Prefs.setStr("pf.periods", JSONArray(l.map { it.json() }).toString()); PNotif.reschedule() }

    fun excused(day: Long): Boolean {
        if (!isFemale) return false
        val ps = periods; if (ps.isEmpty()) return false
        val x = PDay.start(day); val today = PDay.today()
        return ps.any { p -> val s = PDay.start(p.start); val e = PDay.start(p.end ?: max(today, s)); x in s..e }
    }
    val ongoing: Period? get() = if (isFemale) periods.firstOrNull { it.end == null } else null
    fun start(kind: String, day: Long) { if (ongoing != null) return; save(listOf(Period(java.util.UUID.randomUUID().toString(), kind, PDay.start(day), null)) + periods) }
    fun endOngoing(day: Long) { save(periods.map { if (it.end == null) Period(it.id, it.kind, it.start, max(PDay.start(day), it.start)) else it }) }
    fun add(p: Period) { save((periods + p).sortedByDescending { it.start }) }
    fun delete(p: Period) { save(periods.filter { it.id != p.id }) }
    fun excusedCount(days: List<Long>) = days.count { excused(it) }
}

/** v5.3.0 b72: embedded world cities (GeoNames, CC BY 4.0): 35,832 cities, 245 countries, 364 time zones.
 *  assets/cities.tsv — time-zone table, then name / Arabic name / lat / lon / country code / tz index. */
object PCityDB {
    @Volatile private var cache: List<PCity>? = null
    @Volatile private var keys: List<String> = emptyList()

    fun all(): List<PCity> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val out = ArrayList<PCity>(); val ks = ArrayList<String>()
            runCatching {
                val text = App.ctx.assets.open("cities.tsv").bufferedReader(Charsets.UTF_8).readText()
                val parts = text.split("\n@@\n")
                if (parts.size == 2) {
                    val tzs = parts[0].split("\n")
                    val arLoc = java.util.Locale("ar"); val enLoc = java.util.Locale.ENGLISH
                    val countryCache = HashMap<String, Pair<String, String>>()
                    for (line in parts[1].split("\n")) {
                        val f = line.split("\t")
                        if (f.size != 6) continue
                        val lat = f[2].toDoubleOrNull() ?: continue
                        val lon = f[3].toDoubleOrNull() ?: continue
                        val tz = tzs.getOrNull(f[5].toIntOrNull() ?: -1) ?: continue
                        val (car, cen) = countryCache.getOrPut(f[4]) {
                            java.util.Locale("", f[4]).getDisplayCountry(arLoc) to java.util.Locale("", f[4]).getDisplayCountry(enLoc)
                        }
                        val ar = f[1].ifEmpty { f[0] }
                        out.add(PCity(ar, car, lat, lon, tz, f[0], cen))
                        ks.add((f[0] + " " + f[1] + " " + car + " " + cen).lowercase())
                    }
                }
            }
            keys = ks; cache = out
            return out
        }
    }

    fun search(q0: String, limit: Int = 100): List<PCity> {
        val q = q0.trim().lowercase()
        if (q.length < 2) return emptyList()
        val cities = all()
        val hits = ArrayList<Pair<Int, PCity>>()
        for (i in keys.indices) if (keys[i].contains(q)) {
            hits.add((if (keys[i].startsWith(q)) 0 else 1) to cities[i])
            if (hits.size >= limit * 4) break
        }
        return hits.sortedBy { it.first }.take(limit).map { it.second }
    }
}
