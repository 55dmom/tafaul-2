package com.alsalmi.tafaul
// W1 (Quran) owns this file: the entry points core calls (names/signatures fixed).
import androidx.compose.runtime.Composable

object QuranFeature {
    fun init() {
        // «ختمتي» daily reminder (plain text, default off 20:00), re-planned at boot/launch.
        AppHooks.replanReminders += { _ -> runCatching { Khatma.replan() } }
    }
}

/** Route "mushaf": args "page=N" (paged reader at page N), "sura=S&ayah=A" / "sura=S" / "juz=J" (reader), none → Mushaf home. */
@Composable
fun MushafScreen(r: Route) = androidx.compose.runtime.key(r.arg) { MushafRoute(r) }

@Composable
private fun MushafRoute(r: Route) {
    val page = r.param("page")?.toIntOrNull()
    val sura = r.param("sura")?.toIntOrNull()?.takeIf { it in 1..114 }
    val juz = r.param("juz")?.toIntOrNull()?.takeIf { it in 1..30 }
    when {
        page != null -> {
            val p = page.coerceIn(1, MushafPages.count)
            MushafReader(MushafRange(false, MushafData.locate(MushafPages.range(p).first).first, page = p))
        }
        sura != null -> {
            val a = r.param("ayah")?.toIntOrNull()?.takeIf { it in 1..MushafMeta.surahs[sura - 1].ayas }
            MushafReader(MushafRange(false, sura, focus = a?.let { MushafData.global(sura, it) }))
        }
        juz != null -> MushafReader(MushafRange(true, juz))
        else -> MushafHome()
    }
}

/** Route "khatma": «ختمتي». */
@Composable
fun KhatmaScreen(r: Route) = KhatmaView()

/** Home tile subtitle for «ختمتي» (iOS HomeView.khatmaLine), null = none. */
fun khatmaHomeLine(): String? = Khatma.homeLine()

/** Home tile subtitle for «المصحف» (iOS: Mushaf.place(last read)), null = none. */
fun mushafHomeLine(): String? { MushafMarks.ensure(); return MushafMarks.last.value?.let { Mushaf.place(it) } }
