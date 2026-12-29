package com.alsalmi.tafaul

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Tafaul2FeaturesTest {
    private fun init() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setBool("pr.method.manual", false)
        Prefs.setStr("pr.method", PMethod.ummAlQura.name)
        Prefs.setStr("pr.madhab", PMadhab.shafi.name)
        Lang.set(AppLang.ar)
    }

    private fun noonMillis(tz: String, y: Int, m: Int, d: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone(tz)).apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun fmtHM(ms: Long, tz: String): String =
        SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(tz) }.format(Date(ms))

    private fun mins(hm: String): Int {
        val (h, m) = hm.split(":").map { it.toInt() }
        return h * 60 + m
    }

    @Test
    fun kurdishSoraniAndBadiniLanguagesWorkWithRtl() {
        init()
        // Both Kurdish languages exist and are RTL
        assertTrue(AppLang.ckb.rtl)
        assertTrue(AppLang.kmr.rtl)
        assertEquals("کوردی (سۆرانی)", AppLang.ckb.native)
        assertEquals("کوردی (بادینی)", AppLang.kmr.native)

        // Sorani UI + Content
        Lang.set(AppLang.ckb)
        assertEquals(LayoutDirection.Rtl, Lang.direction)
        assertEquals("کاتەکانی نوێژ", L("مواقيت الصلاة"))
        assertEquals("بەیانی", PSalah.fajr.title)
        assertEquals("مەغریب", PSalah.maghrib.title)
        assertEquals("زاخۆ", PCities.label("زاخو"))
        assertTrue(Lang.table("ckb", "ui").size >= 1500)
        assertTrue(Lang.table("ckb", "content").size >= 250)
        assertNotNull(LC("sm-14"))
        assertNotNull(LC("du-49"))

        // Badini UI + Content
        Lang.set(AppLang.kmr)
        assertEquals(LayoutDirection.Rtl, Lang.direction)
        assertEquals("دەمێن نڤێژێ", L("مواقيت الصلاة"))
        assertEquals("سپێدێ", PSalah.fajr.title)
        assertEquals("مەغرەب", PSalah.maghrib.title)
        assertEquals("زاخۆ", PCities.label("زاخو"))
        assertTrue(Lang.table("kmr", "ui").size >= 1500)
        assertTrue(Lang.table("kmr", "content").size >= 250)
        assertNotNull(LC("sm-14"))
        assertNotNull(LC("du-52"))
    }

    @Test
    fun allIraqCitiesIncludingZakhoPresentAndSearchable() {
        init()
        val iraq = PCity.builtIn.filter { it.countryAr == "العراق" }
        assertTrue("Expected >= 44 Iraqi cities, got ${iraq.size}", iraq.size >= 44)

        val zakho = iraq.firstOrNull { it.nameAr == "زاخو" }
        assertNotNull("Zakho must exist", zakho)
        assertEquals(37.1436, zakho!!.lat, 0.001)
        assertEquals(42.6859, zakho.lon, 0.001)
        assertEquals("Asia/Baghdad", zakho.tz)
        assertEquals("زاخۆ", zakho.names["ckb"])
        assertEquals("زاخۆ", zakho.names["kmr"])

        // Searchable in Arabic, English, Kurdish
        assertTrue(PCities.search("زاخو").any { it.nameAr == "زاخو" })
        assertTrue(PCities.search("Zakho").any { it.nameAr == "زاخو" })
        assertTrue(PCities.search("زاخۆ").any { it.nameAr == "زاخو" })
        assertTrue(PCities.search("هەولێر").any { it.nameAr == "أربيل" })
        assertTrue(PCities.search("سلێمانی").any { it.nameAr == "السليمانية" })
        assertTrue(PCities.search("البصرة").any { it.nameAr == "البصرة" })
    }

    @Test
    fun exactIraqPrayerTimesNov25_2026() {
        init()
        val d = noonMillis("Asia/Baghdad", 2026, 11, 25)
        // Reference AlAdhan MWL (18/17) Nov 25, 2026 (within <= 2 min tolerance for rounding)
        val checks = listOf(
            Triple("زاخو", "05:27", "16:54"),
            Triple("أربيل", "05:20", "16:51"),
            Triple("بغداد", "05:16", "16:56"),
            Triple("البصرة", "04:59", "16:48"),
        )
        for ((nameAr, expFajr, expMaghrib) in checks) {
            val city = PCity.builtIn.first { it.nameAr == nameAr }
            val t = PCalc.times(d, city.location, PMethod.iraq, PMadhab.shafi)!!
            val gotFajr = fmtHM(t.fajr, "Asia/Baghdad")
            val gotMaghrib = fmtHM(t.maghrib, "Asia/Baghdad")
            assertTrue("$nameAr Fajr $gotFajr vs $expFajr", kotlin.math.abs(mins(gotFajr) - mins(expFajr)) <= 2)
            assertTrue("$nameAr Maghrib $gotMaghrib vs $expMaghrib", kotlin.math.abs(mins(gotMaghrib) - mins(expMaghrib)) <= 2)
        }
    }

    @Test
    fun instantPrayerTimesRefreshOnCitySwitch() {
        init()
        val baghdad = PCity.builtIn.first { it.nameAr == "بغداد" }
        val zakho = PCity.builtIn.first { it.nameAr == "زاخو" }
        val basra = PCity.builtIn.first { it.nameAr == "البصرة" }

        val r0 = PStore.revision.intValue
        PStore.selectCity(baghdad)
        assertTrue(PStore.revision.intValue > r0)
        assertEquals("بغداد", PStore.locationFlow.value.name)
        assertEquals(PMethod.iraq, PStore.method)
        val tBaghdad = PStore.timesFlow.value!!

        val r1 = PStore.revision.intValue
        PStore.selectCity(zakho)
        assertTrue(PStore.revision.intValue > r1)
        assertEquals("زاخو", PStore.locationFlow.value.name)
        val tZakho = PStore.timesFlow.value!!
        assertNotEquals("Zakho Fajr must differ from Baghdad immediately", tBaghdad.fajr, tZakho.fajr)
        assertNotNull(PStore.nextFlow.value)

        val r2 = PStore.revision.intValue
        PStore.selectCity(basra)
        assertTrue(PStore.revision.intValue > r2)
        assertEquals("البصرة", PStore.locationFlow.value.name)
        val tBasra = PStore.timesFlow.value!!
        assertNotEquals("Basra Fajr must differ from Zakho immediately", tZakho.fajr, tBasra.fajr)
        assertTrue("Basra is east of Zakho so Fajr must be earlier", tBasra.fajr < tZakho.fajr)
    }

    @Test
    fun completeAdhkarWithVerifiedSourcesLoaded() {
        init()
        val sabah = CtAdhkar.all.filter { it.fits(AdhkarSession.sabah) }
        val masa = CtAdhkar.all.filter { it.fits(AdhkarSession.masa) }
        val afterSalah = CtAdhkar.all.filter { it.fits(AdhkarSession.salah) }
        val sleep = CtAdhkar.all.filter { it.fits(AdhkarSession.nawm) }
        val duas = CtAdhkar.duas

        assertTrue("Sabah should include Ayat al-Kursi (sm-q0)", sabah.any { it.trBase == "sm-q0" })
        assertTrue("Masa should include Ayat al-Kursi (sm-q0)", masa.any { it.trBase == "sm-q0" })
        assertTrue("Sabah should include sm-14..sm-17", sabah.any { it.trBase == "sm-14" } && sabah.any { it.trBase == "sm-17" })
        assertTrue("After Salah should include Ayat al-Kursi & Surah Ikhlas", afterSalah.any { it.trBase == "as-08b" } && afterSalah.any { it.trBase == "as-08c" })
        assertTrue("After Salah count >= 15, got ${afterSalah.size}", afterSalah.size >= 15)
        assertTrue("Sleep count >= 16, got ${sleep.size}", sleep.size >= 16)
        assertTrue("Duas count >= 59, got ${duas.size}", duas.size >= 59)
        assertTrue("Duas should include الخروج من المنزل & أذكار الأذان & كفارة المجلس",
            duas.any { it.category == "الخروج من المنزل" } &&
            duas.any { it.category == "أذكار الأذان" } &&
            duas.any { it.category == "كفارة المجلس" }
        )
        // Every newly added dhikr has a verified source & ref
        val allNewIds = setOf("sm-q0", "sm-14", "sm-15", "sm-16", "sm-17", "as-08b", "as-08c", "as-14",
            "du-49", "du-50", "du-51", "du-52", "du-53", "du-54", "du-55", "du-56", "du-57", "du-58", "du-59", "du-60")
        val allLoaded = sabah + masa + afterSalah + sleep + duas
        for (id in allNewIds) {
            val d = allLoaded.firstOrNull { it.trBase == id }
            assertNotNull("Missing dhikr $id", d)
            assertFalse("Blank source for $id", d!!.source.isNullOrBlank())
            assertFalse("Blank ref for $id", d.ref.isNullOrBlank())
        }
    }

    @Test
    fun allRecitersConfiguredWithVerifiedBitratesAndIsolation() {
        init()
        assertEquals(10, Recite.allReciters.size)
        val ids = Recite.allReciters.map { it.id }.toSet()
        assertTrue("ar.alafasy" in ids)
        assertTrue("ar.husary" in ids)
        assertTrue("ar.mahermuaiqly" in ids)
        assertTrue("ar.abdurrahmaansudais" in ids)
        assertTrue("ar.saoodshuraym" in ids)
        assertTrue("ar.hudhaify" in ids)
        assertTrue("ar.abdulsamad" in ids)
        assertTrue("ar.muhammadayyoub" in ids)
        assertTrue("ar.shaatree" in ids)
        assertTrue("ar.aymanswoaid" in ids)
        assertFalse("ar.mossad" in ids)
        assertEquals(12, Recite.mossadSurahs.size)
        assertTrue(Recite.mossadHas(78))
        assertFalse(Recite.mossadHas(1))

        // ar.muhammadayyoub uses 128 kbps; others use 64 kbps
        assertEquals(128, Recite.reciterById("ar.muhammadayyoub").bitrate)
        assertTrue(Recite.url(1, 1, "ar.muhammadayyoub").contains("/128/ar.muhammadayyoub/1.mp3"))
        assertTrue(Recite.url(1, 1, "ar.husary").contains("/64/ar.husary/1.mp3"))
        assertTrue(Recite.isBundled(1, "ar.alafasy"))
        assertFalse(Recite.isBundled(1, "ar.husary"))

        // Backward compatible dlKey for alafasy vs scoped dlKey for others
        assertEquals("recite.dl.2", Recite.dlKey(2, "ar.alafasy"))
        assertEquals("recite.dl.ar.husary.2", Recite.dlKey(2, "ar.husary"))
    }

    @Test
    fun bothOfflineTafsirsHaveExact6236AyahsNonEmpty() {
        init()
        assertEquals(6236, TafsirStore.count(TafsirKind.MOYASSAR))
        assertEquals(6236, TafsirStore.count(TafsirKind.MOKHTASAR))
        for (kind in TafsirKind.entries) {
            val f1 = TafsirStore.text(kind, 1, 1)
            val kursi = TafsirStore.text(kind, 2, 255)
            val nas = TafsirStore.text(kind, 114, 6)
            assertNotNull("Missing 1:1 in $kind", f1)
            assertNotNull("Missing 2:255 in $kind", kursi)
            assertNotNull("Missing 114:6 in $kind", nas)
            assertTrue("Short 2:255 in $kind", kursi!!.length > 40)
        }
    }

    @Test
    fun storyCardRendersAllThemesAndAspectRatios() {
        init()
        val payload = StoryCardPayload(
            badge = "آية كريمة",
            text = "﴿اللَّهُ لَا إِلَـٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ﴾",
            reference = "سورة البقرة · الآية ٢٥٥",
            isQuran = true,
            tafsirSnippet = "الله الذي لا معبود بحق سواه، الحي الذي له جميع معاني الحياة الكاملة.",
            tafsirLabel = "التفسير الميسّر",
        )
        for (th in StoryTheme.entries) {
            for (ar in StoryAspect.entries) {
                val bmp = StoryCardRenderer.render(payload, th, ar, includeTafsir = true)
                assertEquals(ar.w * 3 / 2, bmp.width)   // 1080-wide sharp render
                assertEquals(ar.h * 3 / 2, bmp.height)
                bmp.recycle()
            }
        }
    }

    @Test
    fun hisnMuslimIsCompleteWithSources() {
        init()
        // v5.4 «حصن المسلم» كاملاً: 133 باباً (الصباح والمساء منفصلان) و302 ذكراً، كلها بمصدر وعدد.
        assertEquals(133, HisnMuslim.chapters.size)
        assertEquals(302, HisnMuslim.totalItems)
        assertTrue(HisnMuslim.chapters.all { it.title.isNotBlank() && it.items.isNotEmpty() })
        assertTrue(HisnMuslim.chapters.flatMap { it.items }.all { it.text.isNotBlank() && it.reference.isNotBlank() && it.count >= 1 })
        assertTrue(HomeLayout.builtin("hisn") != null)
        assertTrue(HomeLayout.categories.first { it.id == "adhkar_dua" }.tiles.contains("hisn"))
    }
}
