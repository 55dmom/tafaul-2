package com.alsalmi.tafaul

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Calendar
import java.util.Date

// v5.3.0 b72 «التقويم» + «خلفية الرئيسية» (Android parity with iOS Calendar72/HomeBg72).
// Himyarite months/seasons: documented agricultural tradition (months begin on the 14th,
// year begins 14 April with ذو الثابة; seasons دثا/خرف/سعسع/عليم) — Beeston + العنسي.

object Himyarite {
    val months = listOf(
        Triple("ذو الثابة", "أول الصيف وبدء الخصب وحرث الأرض", 4),
        Triple("ذو المبكر", "بداية البذر المبكر للذرة", 5),
        Triple("ذو القياظ", "شدة الحرارة ونمو المحاصيل", 6),
        Triple("ذو المذراء", "بذر الحبوب المتأخرة وأمطار الخريف", 7),
        Triple("ذو الخريف", "نضج الزرع وجني الثمار", 8),
        Triple("ذو علان", "ظهور الحبوب والحاجة إلى المطر", 9),
        Triple("ذو الصراب", "موسم حصاد الحبوب", 10),
        Triple("ذو المهلة", "راحة الأرض بعد الحصاد", 11),
        Triple("ذو الآل", "أول حرث الشتاء واشتداد البرد", 12),
        Triple("ذو الدثا", "بداية الدفء وخروج البرد", 1),
        Triple("ذو الحلة", "اكتساء الأشجار بالأوراق", 2),
        Triple("ذو المعين", "الاستعداد لبدء الموسم الجديد", 3),
    )
    val seasons = listOf("دثا" to "الصيف", "خرف" to "الخريف", "سعسع" to "الشتاء", "عليم" to "الربيع")

    class Now(val monthIndex: Int, val dayInMonth: Int, val seasonIndex: Int,
              val seasonElapsed: Int, val seasonRemaining: Int, val daysToSummer: Int, val daysToWinter: Int)

    private fun startOfDay(c: Calendar) = c.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    private fun date(y: Int, m: Int): Long = startOfDay(Calendar.getInstance().apply { set(y, m - 1, 14) }).timeInMillis
    private fun daysBetween(a: Long, b: Long) = ((b - a) / 86_400_000L).toInt()

    fun now(t: Long = System.currentTimeMillis()): Now {
        val today = startOfDay(Calendar.getInstance().apply { timeInMillis = t }).timeInMillis
        val y = Calendar.getInstance().apply { timeInMillis = today }.get(Calendar.YEAR)
        val starts = ArrayList<Pair<Int, Long>>()
        for (base in listOf(y - 1, y)) for ((i, m) in months.withIndex()) {
            starts.add(i to date(if (m.third >= 4) base else base + 1, m.third))
        }
        starts.sortBy { it.second }
        val cur = starts.last { it.second <= today }
        val seasonIndex = cur.first / 3
        val seasonStart = starts.last { it.first == seasonIndex * 3 && it.second <= today }.second
        val nextSeason = startOfDay(Calendar.getInstance().apply {
            timeInMillis = seasonStart; add(Calendar.MONTH, 3)
        }).timeInMillis
        fun until(month: Int): Int {
            var target = date(y, month)
            if (target <= today) target = date(y + 1, month)
            return daysBetween(today, target)
        }
        return Now(cur.first, daysBetween(cur.second, today) + 1, seasonIndex,
            daysBetween(seasonStart, today), daysBetween(today, nextSeason), until(4), until(10))
    }
}

class CalendarInfo(
    val weekday: String, val hijri: String, val gregorian: String,
    val him: Himyarite.Now, val moon: PMoon, val hadith: Phrase?,
) {
    val himyariteLine get() = L("{0} {1}", Lang.num(him.dayInMonth), L(Himyarite.months[him.monthIndex].first))
    val seasonLine get() = L(Himyarite.seasons[him.seasonIndex].second) + " · " + L(Himyarite.seasons[him.seasonIndex].first)

    companion object {
        fun today(): CalendarInfo {
            val now = System.currentTimeMillis()
            val loc = Lang.numberLocale()
            val weekday = java.text.SimpleDateFormat("EEEE", loc).format(Date(now))
            val gregorian = java.text.SimpleDateFormat("d MMMM yyyy", loc).apply {
                calendar = java.util.GregorianCalendar()
            }.format(Date(now)) + " " + L("م")
            val hadiths = Phrases.all.filter { it.kind == Kind.hadith }
            val doy = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            return CalendarInfo(weekday, PHijri.string(now), gregorian, Himyarite.now(now),
                PMoon.at(now), hadiths.getOrNull(doy % maxOf(1, hadiths.size)))
        }
    }
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f))))
            .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.25f))), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
    )
}

@Composable
private fun CalRow(icon: String, title: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PIcon(icon, Color.White, 22.dp)
        Spacer(Modifier.width(10.dp))
        Txt(title, size = 14.sp, color = Color.White)
        Spacer(Modifier.weight(1f))
        Txt(value, size = 14.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.End)
    }
}

@Composable
fun CalendarScreen(r: Route) {
    Prefs.watch()
    val info = remember { CalendarInfo.today() }
    var share by remember { mutableStateOf(false) }
    Screen(L("التقويم"), icon = "calendar-blank", iconColor = "teal") {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(
                    listOf(Color(0xFF07333D), Color(0xFF0D5C52), Color(0xFF1A294D)),
                    start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)))
                .padding(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard {
                    Txt(info.weekday, Modifier.fillMaxWidth(), size = 22.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.Center)
                    Txt(info.hijri, Modifier.fillMaxWidth(), size = 16.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.Center)
                    Txt(info.gregorian, Modifier.fillMaxWidth(), size = 14.sp, color = Color.White.copy(alpha = 0.9f), align = TextAlign.Center)
                    Txt(L("التقويم اليمني القديم") + ": " + info.himyariteLine, Modifier.fillMaxWidth(),
                        size = 14.sp, weight = FontWeight.Bold, color = Color.White, align = TextAlign.Center)
                }
                info.hadith?.let { h ->
                    GlassCard {
                        Txt(L("حديث اليوم"), size = 13.sp, weight = FontWeight.Bold, color = Color.White)
                        Text(((h.prefix?.plus(" ") ?: "") + h.text), color = Color.White, fontSize = 18.sp,
                            lineHeight = 28.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Tr.text(h.trKey)?.let { tr ->
                            ApproxNote(center = true)
                            Text(tr, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                        h.source?.let { Txt(L("المصدر") + ": " + it, size = 12.sp, weight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.9f)) }
                    }
                }
                GlassCard {
                    CalRow("moon-stars", L("التاريخ الهجري"), info.hijri)
                    CalRow("calendar-blank", L("التاريخ الميلادي"), info.gregorian)
                    CalRow("leaf", L("الشهر الزراعي الحميري"),
                        L(Himyarite.months[info.him.monthIndex].first) + " · " + L("{0} يوم", Lang.num(info.him.dayInMonth)))
                    Txt(L(Himyarite.months[info.him.monthIndex].second), size = 12.sp, color = Color.White.copy(alpha = 0.85f))
                }
                GlassCard {
                    CalRow("sun", L("الموسم الحالي"), info.seasonLine)
                    val total = maxOf(1, info.him.seasonElapsed + info.him.seasonRemaining)
                    LinearProgressIndicator(
                        progress = { info.him.seasonElapsed.toFloat() / total },
                        modifier = Modifier.fillMaxWidth(), color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f))
                    CalRow("hourglass", L("مضى من الفصل"), L("{0} يوم", Lang.num(info.him.seasonElapsed)))
                    CalRow("hourglass", L("باقي للفصل التالي"), L("{0} يوم", Lang.num(info.him.seasonRemaining)))
                    CalRow("sun-horizon", L("باقي للصيف"), L("{0} يوم", Lang.num(info.him.daysToSummer)))
                    CalRow("snowflake", L("باقي للشتاء"), L("{0} يوم", Lang.num(info.him.daysToWinter)))
                }
                GlassCard {
                    CalRow("moon", L("طور القمر"), info.moon.name)
                    CalRow("moon-stars", L("الإضاءة {0}٪", Lang.num(info.moon.percent)), Lang.num(info.moon.percent) + Lang.pct)
                }
            }
        }
        Button(onClick = { share = true }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF086B54))) {
            Txt(L("مشاركة التقويم"), size = 15.sp, weight = FontWeight.Bold, color = Color.White)
        }
    }
    if (share) CalendarShareSheet(info) { share = false }
}

// MARK: - «مشاركة التقويم» (image; crystal glass over gradient/poster backgrounds)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarShareSheet(info: CalendarInfo, onDismiss: () -> Unit) {
    var square by remember { mutableStateOf(false) }
    var extraKind by remember { mutableIntStateOf(0) }   // 0 none, 1 dhikr, 2 hikma, 3 poetry
    var extraIdx by remember { mutableIntStateOf(0) }
    var presetIdx by remember { mutableIntStateOf(0) }
    val kinds = listOf("بدون نص إضافي", "ذكر", "حكمة", "شعر وتحفيز")
    val extra: Phrase? = when (extraKind) {
        1 -> Phrases.all.filter { it.kind == Kind.dhikr || it.kind == Kind.dua }
        2 -> Phrases.all.filter { it.category == Category.hikma }
        3 -> Phrases.all.filter { it.kind == Kind.verse }
        else -> emptyList()
    }.let { if (it.isEmpty()) null else it[kotlin.math.abs(extraIdx) % it.size] }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(L("مشاركة التقويم"), size = 18.sp, weight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!square, { square = false }, { Txt(L("ستوري 9:16"), size = 13.sp) })
                FilterChip(square, { square = true }, { Txt(L("مربع 1:1"), size = 13.sp) })
            }
            Txt(L("الخلفية"), size = 14.sp, weight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeBg.presets.forEachIndexed { i, p ->
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(Brush.linearGradient(p.second))
                            .border(if (presetIdx == i) 2.5.dp else 1.dp,
                                if (presetIdx == i) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f), CircleShape)
                            .clickable { presetIdx = i },
                    )
                }
            }
            Txt(L("نص إضافي واحد (اختياري)"), size = 14.sp, weight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEachIndexed { i, k ->
                    FilterChip(extraKind == i, { extraKind = i; extraIdx = 0 }, { Txt(L(k), size = 13.sp) })
                }
                if (extraKind != 0) OutlinedButton(onClick = { extraIdx++ }) { Txt(L("تغيير النص"), size = 13.sp) }
            }
            extra?.let { Text(it.text, fontSize = 15.sp, lineHeight = 24.sp, maxLines = 3) }
            Button(onClick = {
                ShareHub.image(CalendarCardBitmap.render(info, square, HomeBg.presets[presetIdx].second, extra))
            }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF086B54))) {
                Txt(L("مشاركة الصورة"), size = 15.sp, weight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

object CalendarCardBitmap {
    fun render(info: CalendarInfo, square: Boolean, colors: List<Color>, extra: Phrase?): Bitmap {
        val w = 1080; val h = if (square) 1080 else 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cols = colors.map { android.graphics.Color.argb(255,
            (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }.toIntArray()
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), cols, null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = android.graphics.Color.argb(56, 0, 0, 0) })

        var y = if (square) 70f else 130f
        fun glassCard(lines: List<Triple<String, Float, Boolean>>) {
            val pad = 44f; val innerW = w - 132f
            val layouts = lines.map { (text, size, bold) ->
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE; textSize = size
                    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                }
                StaticLayout.Builder.obtain(text, 0, text.length, tp, innerW.toInt())
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(6f, 1.15f).build()
            }
            val cardH = layouts.sumOf { it.height } + pad * 2 + (layouts.size - 1) * 18
            val rect = RectF(44f, y, w - 44f, y + cardH)
            c.drawRoundRect(rect, 56f, 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    android.graphics.Color.argb(88, 255, 255, 255), android.graphics.Color.argb(32, 255, 255, 255), Shader.TileMode.CLAMP)
            })
            c.drawRoundRect(rect, 56f, 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3f
                color = android.graphics.Color.argb(200, 255, 255, 255)
            })
            var ly = y + pad
            for (l in layouts) {
                c.save(); c.translate(66f, ly); l.draw(c); c.restore()
                ly += l.height + 18
            }
            y += cardH + 36f
        }

        glassCard(listOf(
            Triple(L("التقويم"), 36f, true),
            Triple(info.weekday, 74f, true),
            Triple(info.hijri, 48f, true),
            Triple(info.gregorian, 42f, false),
            Triple(L("التقويم اليمني القديم") + ": " + info.himyariteLine, 42f, true),
            Triple(info.seasonLine + " · " + L("باقي للصيف {0} يوم", Lang.num(info.him.daysToSummer)) +
                " · " + L("باقي للشتاء {0} يوم", Lang.num(info.him.daysToWinter)), 36f, false),
            Triple(info.moon.name + " · " + L("الإضاءة {0}٪", Lang.num(info.moon.percent)), 40f, true),
        ))
        info.hadith?.let { hd ->
            val lines = mutableListOf(Triple(L("حديث اليوم"), 34f, true),
                Triple((hd.prefix?.plus(" ") ?: "") + hd.text, 46f, false))
            Tr.text(hd.trKey)?.let { tr ->
                lines.add(Triple(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), 28f, true))
                lines.add(Triple(tr, 36f, false))
            }
            hd.source?.let { lines.add(Triple(L("المصدر") + ": " + it, 34f, true)) }
            glassCard(lines)
        }
        extra?.let { e ->
            val lines = mutableListOf(Triple(e.text, 48f, false))
            Tr.text(e.trKey)?.let { tr ->
                lines.add(Triple(L("ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي"), 28f, true))
                lines.add(Triple(tr, 36f, false))
            }
            lines.add(Triple(e.sourceLine, 34f, true))
            glassCard(lines)
        }
        // Verified in code: t.me/tafaulapp (NoAccounts51 / share cards).
        val footerY = h - 150f
        val rect = RectF(240f, footerY, w - 240f, footerY + 104f)
        c.drawRoundRect(rect, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(72, 255, 255, 255)
        })
        val fp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 34f; typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        c.drawText(L("لتحميل تطبيق تفاؤل عبر Telegram"), w / 2f, footerY + 46f, fp)
        fp.textSize = 32f; fp.typeface = Typeface.DEFAULT
        c.drawText("t.me/tafaulapp", w / 2f, footerY + 88f, fp)
        return bmp
    }
}

// MARK: - «خلفية الرئيسية» library (animated scenes / static presets+posters / own photo, blur)

object HomeBg {
    val mode: String get() = Prefs.str("homebg.mode") ?: "none"
    val sceneID: String get() = Prefs.str("homebg.scene") ?: ""
    val preset: String get() = Prefs.str("homebg.preset") ?: ""
    val blur: Float get() = Prefs.int("homebg.blur", 12).toFloat()
    fun set(mode: String, scene: String = sceneID, preset: String = this.preset) {
        Prefs.setStr("homebg.scene", scene); Prefs.setStr("homebg.preset", preset); Prefs.setStr("homebg.mode", mode)
    }
    val customFile: File get() = File(App.ctx.filesDir, "homebg_custom.jpg")
    val presets: List<Pair<String, List<Color>>> = listOf(
        "emerald" to listOf(Color(0xFF05594A), Color(0xFF0D8C6B), Color(0xFFBF9E4D)),
        "night" to listOf(Color(0xFF080D29), Color(0xFF142457), Color(0xFF334D85)),
        "dawn" to listOf(Color(0xFFFAB88C), Color(0xFFF58C9E), Color(0xFF8C73BF)),
        "sea" to listOf(Color(0xFF0D5990), Color(0xFF1A99B3), Color(0xFFA6E0D9)),
        "forest" to listOf(Color(0xFF0D4724), Color(0xFF297A3D), Color(0xFF8CBF66)),
        "desert" to listOf(Color(0xFFD99E52), Color(0xFFF2C77A), Color(0xFFFAE6B3)),
        "sky" to listOf(Color(0xFF599EEB), Color(0xFF9ED1FA), Color(0xFFEBF7FF)),
        "lavender" to listOf(Color(0xFF6B52AD), Color(0xFFA685E0), Color(0xFFE0CCFA)),
        "rose" to listOf(Color(0xFFF5B3C7), Color(0xFFFAD6E0), Color(0xFFFFF2F5)),
        "slate" to listOf(Color(0xFF38424F), Color(0xFF6B7A8F), Color(0xFFB8C7D6)),
    )
    val presetTitles = mapOf(
        "emerald" to "زمردي إسلامي", "night" to "ليل ونجوم", "dawn" to "فجر وردي", "sea" to "بحر هادئ",
        "forest" to "غابة خضراء", "desert" to "رمال ذهبية", "sky" to "سماء صافية", "lavender" to "خزامى",
        "rose" to "وردي ناعم", "slate" to "رمادي هادئ",
    )
}

/** The chosen home background under the cards (blur + readability veil). */
@Composable
fun HomeBgLayer() {
    Prefs.watch()
    val mode = HomeBg.mode
    if (mode == "none") return
    val t = tt()
    Box(Modifier.fillMaxSize()) {
        val blurMod = if (Build.VERSION.SDK_INT >= 31 && HomeBg.blur > 0)
            Modifier.fillMaxSize().blur(HomeBg.blur.dp) else Modifier.fillMaxSize()
        Box(blurMod) {
            when (mode) {
                "custom" -> remember(HomeBg.customFile.lastModified()) {
                    runCatching { BitmapFactory.decodeFile(HomeBg.customFile.path) }.getOrNull()
                }?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                "still" -> {
                    val p = HomeBg.presets.firstOrNull { it.first == HomeBg.preset }
                    if (p != null) Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.second)))
                    else TsbMedia.list().firstOrNull { it.id == HomeBg.sceneID }?.let { s ->
                        remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                            ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                }
                "animated" -> TsbMedia.list().firstOrNull { it.id == HomeBg.sceneID }?.let { s ->
                    if (TsbMedia.ready(s)) TsbBackground(TsbMedia.shown(s))
                    else remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                        ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
        }
        Box(Modifier.fillMaxSize().background((if (t.dark) Color.Black else Color.White).copy(alpha = 0.38f)))
    }
}

@Composable
fun HomeBgScreen(r: Route) {
    Prefs.watch()
    var scenes by remember { mutableStateOf(TsbMedia.list()) }
    var note by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            App.ctx.contentResolver.openInputStream(uri)?.use { input ->
                HomeBg.customFile.outputStream().use { input.copyTo(it) }
            }
            HomeBg.set("custom")
        }
    }
    LaunchedEffect(Unit) { TsbMedia.refresh { if (it.isNotEmpty()) scenes = it } }
    Screen(L("خلفية الرئيسية"), icon = "image", iconColor = "indigo") {
        GCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable { HomeBg.set("none") }, verticalAlignment = Alignment.CenterVertically) {
                Txt(L("الخلفية الافتراضية"), Modifier.weight(1f), size = 15.sp)
                if (HomeBg.mode == "none") PIcon("check", tt().fg, 20.dp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Txt(L("درجة التغبيش"), Modifier.weight(1f), size = 14.sp)
                Txt(Lang.num(HomeBg.blur.toInt()), size = 14.sp)
            }
            Slider(value = HomeBg.blur, onValueChange = { Prefs.setInt("homebg.blur", it.toInt()) },
                valueRange = 0f..30f, steps = 29)
            Txt(L("التغبيش يبقي البطاقات والنصوص واضحة فوق الخلفية."), size = 12.sp, color = tt().fg.copy(alpha = 0.7f))
            note?.let { Txt(it, size = 12.sp, color = Color(0xFFE67E22)) }
        }
        SectionTitle(L("خلفيات متحركة"))
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.height(230.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(scenes, key = { "a" + it.id }) { s -> SceneCell(s, animated = true) { note = it } }
        }
        Txt(L("خفيفة وصامتة، وتتوقف في الخلفية حتى لا تستنزف البطارية. تُحمَّل عند اختيارها."),
            size = 12.sp, color = tt().fg.copy(alpha = 0.7f))
        SectionTitle(L("خلفيات ثابتة"))
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.height(340.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(HomeBg.presets, key = { it.first }) { p ->
                val selected = HomeBg.mode == "still" && HomeBg.preset == p.first
                Column(Modifier.clickable { HomeBg.set("still", preset = p.first) }) {
                    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(p.second))
                        .border(if (selected) 2.5.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)))
                    Txt(L(HomeBg.presetTitles[p.first] ?: p.first), size = 12.sp,
                        weight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
            items(scenes, key = { "s" + it.id }) { s -> SceneCell(s, animated = false) { note = it } }
        }
        SectionTitle(L("من صوري"))
        OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Txt(L("اختر صورة من مكتبة الصور"), size = 14.sp)
        }
        if (HomeBg.mode == "custom") Txt(L("صورتك هي خلفية الرئيسية الآن"), size = 13.sp)
    }
}

@Composable
private fun SceneCell(s: TsbMedia.Bg, animated: Boolean, onNote: (String?) -> Unit) {
    val selected = HomeBg.sceneID == s.id && HomeBg.mode == if (animated) "animated" else "still"
    Column(Modifier.clickable {
        HomeBg.set(if (animated) "animated" else "still", scene = s.id, preset = "")
        if (!TsbMedia.ready(s)) {
            onNote(L("جارٍ تحميل الخلفية…"))
            s.poster?.let { TsbMedia.fetch(it) {} }
            TsbMedia.fetch(s.lite ?: s.video) { f ->
                onNote(if (f == null) L("تعذّر تحميل الخلفية. تحقق من الاتصال.") else null)
            }
        } else onNote(null)
    }) {
        Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
            .border(if (selected) 2.5.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            remember(s.id) { TsbMedia.posterBitmap(App.ctx, TsbMedia.shown(s)) }
                ?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            PIcon(if (animated) "play-circle" else "image", Color.White, 26.dp)
        }
        Txt(s.title, size = 12.sp, weight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}
