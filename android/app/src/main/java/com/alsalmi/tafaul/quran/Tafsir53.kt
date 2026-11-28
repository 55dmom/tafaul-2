package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/**
 * v5.3.0 — Complete offline Arabic Tafsirs from QuranEnc.com (6,236 ayahs each, verbatim & unmodified):
 *   1. التفسير الميسّر — مجمع الملك فهد لطباعة المصحف الشريف (arabic_moyassar)
 *   2. المختصر في التفسير — مركز تفسير للدراسات القرآنية (arabic_mokhtasar)
 */
enum class TafsirKind(
    val id: String,
    val asset: String,
    val titleKey: String,
    val sourceKey: String,
) {
    MOYASSAR(
        "moyassar",
        "tafsir_moyassar.json.gz",
        "التفسير الميسّر",
        "التفسير الميسّر — مجمع الملك فهد لطباعة المصحف الشريف (QuranEnc.com)",
    ),
    MOKHTASAR(
        "mokhtasar",
        "tafsir_mokhtasar.json.gz",
        "المختصر في التفسير",
        "المختصر في التفسير — مركز تفسير للدراسات القرآنية (QuranEnc.com)",
    );

    companion object {
        fun of(id: String?): TafsirKind = entries.firstOrNull { it.id == id } ?: MOYASSAR
    }
}

object TafsirStore {
    private val cache = HashMap<TafsirKind, Map<Int, List<String>>>()
    private val lock = Any()

    var selected: TafsirKind
        get() = TafsirKind.of(Prefs.str("tafsir.kind"))
        set(v) = Prefs.setStr("tafsir.kind", v.id)

    private fun load(kind: TafsirKind): Map<Int, List<String>> {
        synchronized(lock) {
            cache[kind]?.let { return it }
            val parsed = runCatching {
                val rawStream = runCatching { App.ctx.assets.open(kind.asset) }.getOrNull()
                    ?: App.ctx.assets.open(kind.asset.removeSuffix(".gz"))
                java.io.BufferedInputStream(rawStream).use { bis ->
                    bis.mark(4)
                    val b0 = bis.read()
                    val b1 = bis.read()
                    bis.reset()
                    val decoded = if (b0 == 0x1F && b1 == 0x8B) GZIPInputStream(bis) else bis
                    val text = BufferedReader(InputStreamReader(decoded, Charsets.UTF_8)).readText()
                    val root = JSONObject(text)
                    val out = HashMap<Int, List<String>>(114)
                    for (s in 1..114) {
                        val arr = root.optJSONArray(s.toString()) ?: continue
                        val list = ArrayList<String>(arr.length())
                        for (i in 0 until arr.length()) list.add(arr.optString(i, ""))
                        out[s] = list
                    }
                    out
                }
            }.getOrDefault(emptyMap())
            if (parsed.isNotEmpty()) cache[kind] = parsed
            return parsed
        }
    }

    /** Returns verbatim Arabic tafsir text for (surah 1..114, ayah 1..N), or null if unavailable. */
    fun text(kind: TafsirKind, surah: Int, ayah: Int): String? {
        if (surah !in 1..114 || ayah < 1) return null
        val list = load(kind)[surah] ?: return null
        return list.getOrNull(ayah - 1)?.takeIf { it.isNotBlank() }
    }

    /** Returns verbatim Arabic tafsir text for global ayah index 0..6235. */
    fun text(kind: TafsirKind, globalAyah: Int): String? {
        if (globalAyah !in 0 until MushafMeta.total) return null
        val (s, a) = MushafData.locate(globalAyah)
        return text(kind, s, a)
    }

    fun count(kind: TafsirKind): Int = load(kind).values.sumOf { it.size }
}

fun showAyahTafsirSheet(globalAyah: Int) {
    Sheets.show { AyahTafsirSheetContent(globalAyah) }
}

@Composable
fun AyahTafsirSheetContent(initialGlobalAyah: Int) {
    val t = tt()
    Prefs.watch()
    var g by remember(initialGlobalAyah) { mutableIntStateOf(initialGlobalAyah.coerceIn(0, MushafMeta.total - 1)) }
    var tab by remember { mutableIntStateOf(if (TafsirStore.selected == TafsirKind.MOKHTASAR) 1 else 0) }
    var copied by remember { mutableStateOf(false) }

    val (s, a) = remember(g) { MushafData.locate(g) }
    val ayahText = remember(g) { MushafData.split(g).second }
    val hasTranslationTab = !Lang.isArabic && MeaningStore.info != null
    LaunchedEffect(s, hasTranslationTab) { if (hasTranslationTab) MeaningStore.ensure(s) }

    val activeKind = if (tab == 1) TafsirKind.MOKHTASAR else TafsirKind.MOYASSAR
    val tafsirText = remember(g, activeKind) { TafsirStore.text(activeKind, s, a) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header with Surah/Ayah title + Prev/Next ayah controls
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PIcon("book-open-text", t.accent, 22.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Txt(L("سورة {0} · الآية {1}", Mushaf.surahName(s), Mushaf.ar(a)), size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
                Txt(L("ص {0} · الجزء {1}", Mushaf.ar(MushafPages.page(g)), Mushaf.ar(juzOfAyah(g))), size = 12.sp, color = t.sub)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(t.soft)
                        .clickable(enabled = g > 0) { g = (g - 1).coerceAtLeast(0); copied = false },
                    contentAlignment = Alignment.Center,
                ) {
                    PIcon("caret-right", if (g > 0) t.fg else t.sub.copy(alpha = 0.35f), 16.dp)
                }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(t.soft)
                        .clickable(enabled = g < MushafMeta.total - 1) { g = (g + 1).coerceAtMost(MushafMeta.total - 1); copied = false },
                    contentAlignment = Alignment.Center,
                ) {
                    PIcon("caret-left", if (g < MushafMeta.total - 1) t.fg else t.sub.copy(alpha = 0.35f), 16.dp)
                }
            }
        }

        // Authentic Uthmani Ayah preview box
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(t.accent.copy(alpha = if (t.dark) 0.12f else 0.08f))
                    .border(1.dp, t.accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = ayahText + " \u06DD" + Mushaf.digits(a),
                    color = t.fg,
                    fontFamily = Fonts.quran,
                    fontSize = 21.sp,
                    lineHeight = 40.sp,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Segmented Tafsir selector
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val segments = buildList {
                add(0 to L("التفسير الميسّر"))
                add(1 to L("المختصر في التفسير"))
                if (hasTranslationTab) add(2 to L("ترجمة المعنى"))
            }
            for ((idx, label) in segments) {
                val sel = tab == idx
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (sel) t.accent else Color.Transparent)
                        .clickable {
                            tab = idx
                            if (idx == 0) TafsirStore.selected = TafsirKind.MOYASSAR
                            else if (idx == 1) TafsirStore.selected = TafsirKind.MOKHTASAR
                        }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(
                        label,
                        size = 12.5.sp,
                        weight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) t.onAccent else t.fg.copy(alpha = 0.85f),
                        maxLines = 1,
                        align = TextAlign.Center,
                    )
                }
            }
        }

        // Scrollable Tafsir body
        Column(
            Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (t.dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f))
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tab == 2 && hasTranslationTab) {
                val st = MeaningStore.state(s)
                when (st) {
                    is MeaningStore.State.Ok -> {
                        val m = st.d[a]
                        if (m != null) {
                            Txt(m.first, size = 16.sp, color = t.fg, lineHeight = 26.sp)
                            if (m.second.isNotBlank()) Txt(m.second, size = 13.sp, color = t.sub, lineHeight = 20.sp)
                            Txt((MeaningStore.info?.title ?: "") + " · QuranEnc.com", size = 11.5.sp, color = t.sub)
                        } else {
                            Txt(L("لا توجد ترجمة متوفرة لهذه الآية."), size = 14.sp, color = t.sub)
                        }
                    }
                    is MeaningStore.State.Failed -> Txt(L("تعذّر تحميل ترجمة المعاني، تأكد من الإنترنت."), size = 14.sp, color = t.sub)
                    else -> Txt(L("جارٍ تحميل ترجمة المعاني…"), size = 14.sp, color = t.sub)
                }
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = tafsirText ?: L("تعذّر تحميل التفسير."),
                        color = t.fg,
                        fontFamily = Fonts.amiri,
                        fontSize = 18.sp,
                        lineHeight = 32.sp,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Txt(
                    text = L(activeKind.sourceKey),
                    size = 11.5.sp,
                    color = t.sub,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Action row: Listen, Copy, Story Share Card
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ReciteFeatures.on) {
                SecondaryButton(
                    L("استماع"),
                    { Sheets.close(); RecitePlayer.play(g) },
                    Modifier.weight(1f),
                    icon = "play",
                )
            }
            SecondaryButton(
                if (copied) L("تم النسخ") else L("نسخ"),
                {
                    val full = buildString {
                        append("﴿").append(ayahText).append("﴾\n")
                        append("[").append(Mushaf.surahName(s)).append(": ").append(a).append("]\n\n")
                        if (!tafsirText.isNullOrBlank()) {
                            append(L(activeKind.titleKey)).append(":\n").append(tafsirText)
                        }
                    }
                    ctCopy(full)
                    copied = true
                },
                Modifier.weight(1f),
                icon = if (copied) "check" else "copy",
            )
            PrimaryButton(
                L("بطاقة ستوري"),
                {
                    val payload = StoryCardPayload.fromAyah(g, activeKind)
                    Sheets.close()
                    showStoryCardSheet(payload)
                },
                Modifier.weight(1.25f),
                icon = "sparkle",
            )
        }
    }
}

fun juzOfAyah(g: Int): Int {
    var res = 1
    for (i in MushafMeta.juz.indices) {
        val (js, ja) = MushafMeta.juz[i]
        if (MushafData.global(js, ja) <= g) res = i + 1 else break
    }
    return res
}
