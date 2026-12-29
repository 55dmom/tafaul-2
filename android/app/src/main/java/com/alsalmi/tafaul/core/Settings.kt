package com.alsalmi.tafaul

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Isolate a Latin handle/e-mail so RTL text does not move its "@". */
fun ltr(s: String) = "\u2066" + s + "\u2069"

fun openUrl(url: String) = runCatching {
    App.ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) = GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), content = content)

@Composable
private fun Footnote(text: String) = Txt(text, Modifier.padding(horizontal = 6.dp), size = 12.5.sp, color = tt().sub, lineHeight = 19.sp)

// ───────────────────────────── الإعدادات ─────────────────────────────

@Composable
fun SettingsScreen() {
    Prefs.watch()
    Screen(L("الإعدادات"), icon = "gear-six", iconColor = "slate") {
        SettingsCard {
            ListRow(L("اللغة"), "globe", "blue", subtitle = Lang.current.native, onClick = { Nav.push("language") })
            Hr()
            ListRow(L("الملف الشخصي"), "user-circle", "indigo", onClick = { Nav.push("profile") })
        }
        SectionTitle(L("المظهر"))
        SettingsCard {
            val th = ThemeStore.forced?.name ?: if (ThemeStore.isAuto && ThemeStore.choice == null) LX("تلقائي", "AUTO_PICK")
                     else ThemeStore.active?.name ?: ThemeStore.userPalette.title
            ListRow(L("الثيم والألوان"), "palette", "pink", subtitle = th, onClick = { Nav.push("theme") })
            Hr()
            ListRow(L("الخط"), "text-aa", "orange", subtitle = if (FontAuto.isOn) LX("تلقائي", "AUTO_PICK") else AppFont.current.title, onClick = { Nav.push("fonts") })
            Hr()
            ListRow(L("أيقونة التطبيق"), "app-window", "violet", onClick = { Nav.push("app_icon") })
            Hr()
            ListRow(L("تصميم الويدجت"), "squares-four", "purple", onClick = { Nav.push("widget_design") })
            Hr()
            ListRow(L("خلفية الرئيسية"), "image", "indigo", onClick = { Nav.push("home_bg") })
            Hr()
            ListRow(L("تخصيص الشاشة الرئيسية"), "layout", "teal", onClick = { Nav.push("home_customize") })
        }
        SectionTitle(L("المحتوى والتحديثات"))
        SettingsCard { ServerSettingsRows() }
        SectionTitle(L("التنبيهات"))
        SettingsCard {
            ListRow(L("الأذان"), "speaker-high", "green", subtitle = if (Adhan.on) Adhan.voice.title else L("متوقف"), onClick = { Nav.push("adhan") })
            Hr()
            ListRow(L("التنبيهات"), "bell-ringing", "red", subtitle = L("«هل صليت؟» بعد كل صلاة"), onClick = { Nav.push("reminders") })
            Hr()
            ListRow(L("إعدادات الصلاة"), "mosque", "indigo", onClick = { Nav.push("prayer_settings") })
        }
        SectionTitle(L("النسخ الاحتياطي والنقل"))   // v5.4
        SettingsCard {
            ListRow(L("نسخة احتياطية كاملة"), "floppy-disk", "teal",
                subtitle = L("تصدير بياناتك لملف واستعادتها منه"),
                onClick = { Nav.push("backup") })
        }
        SectionTitle(L("عن التطبيق"))
        SettingsCard {
            ListRow(L("حول التطبيق"), "info", "indigo", onClick = { Nav.push("about") })
            Hr()
            ListRow(L("شارك التطبيق"), "share-network", "green", onClick = { AppInfo.shareApp() })
            AppInfo.channelURL?.let { ch -> Hr(); ListRow(L("قناة تفاؤل للتحديثات"), "megaphone", "sky", onClick = { openUrl(ch) }) }
            Hr()
            ListRow(L("روابط التطبيق"), "link", "sky", subtitle = L("قناة تيليجرام ورابط التحميل"), onClick = { Nav.push("app_links") })   // v5.4
            AppInfo.youtubeURL?.let { yt -> Hr(); ListRow(L("قناة تفاؤل على يوتيوب"), "youtube-logo", "red", onClick = { openUrl(yt) }) }     // v4.5: hidden until youtube_url / youtube_<handle>
            Hr()
            ListRow(NavCfg.contactTitle(), "telegram-logo", "blue", subtitle = L("قناة تفاؤل في تيليجرام"), onClick = { LocalOnly51.openTelegram() })   // v5.1.1
            Hr()
            ListRow(L("تواصل مع المطور"), "chat-circle-dots", "blue", onClick = { Nav.push("developer") })
            Hr()
            ListRow(L("طريقة إضافة الأداة"), "question", "green", onClick = { helpSheet() })
        }
        Footnote(L(PrivacyText.about))     // v5.1.1: the no-accounts wording (5.1 still showed the old Google / «صفحات» footnotes here)
        Footnote(L(PrivacyText.account))
        SettingsCard {
            ListRow(L("سياسة الخصوصية"), "shield-check", "green", onClick = { openUrl("https://tafaul.sites.tab.bot/privacy") })   // v5.0.2 vc64
            Hr()
            ListRow(L("المصادر والتراخيص"), "scroll", "brown", onClick = { Nav.push("licenses") })
            Hr()
            ListRow(L("الإصدار"), "tag", "slate", trailing = { Txt(AppInfo.version, color = tt().sub) })
        }
        Txt(AppInfo.copyright, Modifier.fillMaxWidth().padding(top = 4.dp), size = 12.sp, align = TextAlign.Center, color = tt().sub)
    }
}


fun helpSheet() = Sheets.show {
    SectionTitle(LX("إضافة الأداة للشاشة الرئيسية", "WIDGET_HELP_TITLE"), icon = "squares-four", color = "purple")
    val steps = listOf(
        "اضغط مطولًا على مكان فاضي في الشاشة الرئيسية",
        "اختر «الأدوات» أو «Widgets»",
        "ابحث عن «تفاؤل» واختر الأداة والحجم اللي يعجبك، واسحبها للشاشة",
        "أداة «تصميمي» تأخذ شكلها من «تصميم الويدجت» داخل التطبيق",
        "العبارة تتغيّر تلقائيًا، والضغط عليها يفتح التطبيق",
    )
    steps.map { L(it) }.forEachIndexed { i, s ->
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(tt().accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Txt(Lang.num(i + 1), size = 13.sp, weight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Txt(s, Modifier.weight(1f), size = 15.sp)
        }
    }
    Spacer(Modifier.height(8.dp))
}

// ───────────────────────────── الثيم والألوان ─────────────────────────────

@Composable
private fun Swatch(p: Palette, accent: SafeColor?, label: String, selected: Boolean, modifier: Modifier = Modifier, height: Dp = 86.dp) {
    val t = tt()
    val cols = p.colors(t.dark, Category.amal)
    Box(
        modifier.height(height).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(cols))
            .border(3.dp, if (selected) t.accent else Color.Transparent, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(22.dp).clip(CircleShape).background(accent?.color(t.dark) ?: p.ownAccent(t.dark)))
        Txt(label, Modifier.padding(horizontal = 8.dp), size = 15.sp, weight = FontWeight.Black, align = TextAlign.Center, maxLines = 2, color = Palette.fg(t.dark))
    }
}

@Composable
private fun CheckMark(on: Boolean) = PIcon(if (on) "check-circle" else "circle", if (on) tt().accent else tt().sub, 26.dp)

@Composable
fun ThemeScreen() {
    Prefs.watch()
    val t = tt()
    val forced = ThemeStore.forced
    val locked = forced != null
    Screen(L("الثيم والألوان"), icon = "palette", iconColor = "pink") {
        SettingsCard {
            Row(Modifier.fillMaxWidth().then(clickMod(if (locked) null else ({ ThemeStore.pickAuto() }))).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Swatch(ThemeStore.autoPalette, null, LX("تلقائي", "AUTO_PICK"), false, Modifier.width(110.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(LX("تلقائي", "AUTO_PICK"), size = 15.sp, weight = FontWeight.Bold)
                    Txt(L("الثيم الأصلي للتطبيق، ويتغيّر تلقائيًا مع ثيمات المناسبات."), size = 12.5.sp, color = t.sub)
                }
                CheckMark(!locked && ThemeStore.isAuto)
            }
        }
        SectionTitle(L("الوضع"))
        Segmented(Appearance.entries.map { it.title }, Appearance.entries.indexOf(ThemeStore.appearance), { ThemeStore.appearance = Appearance.entries[it]; AppHooks.widgets(App.ctx) })
        // v4.9.6: «شكل الأيقونات» — صلبة (iPhone-like, default) / شفافة
        SectionTitle(L("شكل الأيقونات"))
        Segmented(listOf(L("صلبة"), L("شفافة")), if (IconStyle.solid) 0 else 1, { IconStyle.set(it == 0) })
        SettingsCard {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (b in listOf("adhkar", "prayer", "duas", "tasbeeh", "favorites", "settings").mapNotNull { HomeLayout.builtin(it) }) TileIcon(b.icon, b.color, 40.dp)
            }
        }
        SettingsCard {
            ToggleRow(L("زينة المناسبات"), ThemeStore.decorOn, { ThemeStore.decorOn = it }, L("فوانيس وزخارف وأيقونات تتغيّر مع ثيم المناسبة."), "star-and-crescent", "gold")
            Hr()
            ToggleRow(L("تأثير الزجاج الشفاف"), ThemeStore.glassOn, { Prefs.setStr("glass.mode", if (it) "on" else "off") },
                L("البطاقات شفافة كالزجاج. عند إيقافه تصير بلون الثيم وأوضح للقراءة."), "drop", "sky")
            Hr()
            Row(Modifier.fillMaxWidth()) {
                Txt(L("تغبيش خلفية التصنيفات"), Modifier.weight(1f), size = 14.sp, weight = FontWeight.Bold)
                Txt(Lang.num(Prefs.int("cat.blur35", 35)) + Lang.pct, size = 14.sp)
            }
            Slider(value = Prefs.int("cat.blur35", 35).toFloat(),
                onValueChange = { Prefs.setInt("cat.blur35", it.toInt()) }, valueRange = 0f..60f, steps = 59)
            Txt(L("درجة تغبيش الشاشة خلف أزرار التصنيفات عند فتحها."), size = 12.sp, color = tt().fg.copy(alpha = 0.7f))
        }
        SettingsCard { ListRow(L("أيقونة التطبيق"), "app-window", "violet", subtitle = AppIcons.currentTitle(), onClick = { Nav.push("app_icon") }) }
        if (forced != null) {
            SettingsCard {
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Swatch(forced.palette ?: ThemeStore.userPalette, forced.accent, forced.name, false, Modifier.width(110.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(L("ثيم «{0}» مفعّل الآن", forced.name), size = 15.sp, weight = FontWeight.Bold)
                        Txt(L("فعّلته إدارة التطبيق لكل المستخدمين بمناسبة الوقت. يرجع ثيمك تلقائيًا لما ينتهي."), size = 12.5.sp, color = t.sub)
                    }
                }
            }
        }
        val opts = ThemeStore.state.value.options
        if (opts.isNotEmpty()) {
            SectionTitle(L("ثيمات المناسبات"))
            SwatchGrid(opts.size, locked) { i, m ->
                val o = opts[i]
                Column(m.then(clickMod(if (locked) null else ({ ThemeStore.pickTheme(o.id) }))), horizontalAlignment = Alignment.CenterHorizontally) {
                    Swatch(o.palette ?: ThemeStore.userPalette, o.accent, o.name, !locked && ThemeStore.choice == o.id, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp)); Txt(o.name, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        SectionTitle(L("الخلفية"))
        val pals = Palette.entries.filter { it != Palette.yemen && it != Palette.saudi }
        SwatchGrid(pals.size, locked) { i, m ->
            val p = pals[i]
            val label = when (p) { Palette.steel -> L("رجالي"); Palette.blossom -> L("نسائي"); else -> if (Lang.current.rtl) "تفاؤل" else "Tafaul" }
            Column(m.then(clickMod(if (locked) null else ({ ThemeStore.pick(p) }))), horizontalAlignment = Alignment.CenterHorizontally) {
                Swatch(p, null, label, !locked && ThemeStore.choice == null && !ThemeStore.isAuto && ThemeStore.userPalette == p, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp)); Txt(p.title, size = 13.sp, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        Footnote(L("«حسب العبارة» يغيّر اللون مع نوع النص. الثيم الرجالي والنسائي يُقترحان حسب اختيارك في البداية، وتقدر تغيّر متى شئت."))
    }
}

@Composable
private fun SwatchGrid(n: Int, dim: Boolean, cell: @Composable (Int, Modifier) -> Unit) {
    Column(Modifier.fillMaxWidth().then(if (dim) Modifier.graphicsAlpha(0.5f) else Modifier), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (r in (0 until n).chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (i in r) cell(i, Modifier.weight(1f))
            if (r.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
private fun Modifier.graphicsAlpha(a: Float): Modifier = this.alpha(a)

// ───────────────────────────── الخط ─────────────────────────────

object FontAuto {
    val isOn: Boolean get() = !Prefs.bool("font.manual") && AppFont.current == AppFont.system && PackFonts.selected == null
    fun pick() { Prefs.batch({ putBoolean("font.manual", false); putString("font", AppFont.system.name) }); PackFonts.select(null); AppHooks.widgets(App.ctx) }
}

@Composable
fun FontScreen() {
    Prefs.watch()
    val t = tt()
    val sample = (PhraseStore.current.value ?: PhraseStore.phrase()).text
    Screen(L("الخط"), icon = "text-aa", iconColor = "orange") {
        SettingsCard { FontRow(LX("تلقائي", "AUTO_PICK"), sample, AppFont.system.family, 20f, FontAuto.isOn) { FontAuto.pick() } }
        SettingsCard {
            AppFont.entries.forEachIndexed { i, f ->
                if (i > 0) Hr()
                FontRow(f.title, sample, if (f == AppFont.system) androidx.compose.ui.text.font.FontFamily.Default else f.family, 20f * f.scale,
                    AppFont.current == f && !FontAuto.isOn && (f != AppFont.system || PackFonts.selected == null)) {
                    Prefs.batch({ putBoolean("font.manual", true); putString("font", f.name) })
                    PackFonts.select(null)
                    AppHooks.widgets(App.ctx)
                }
            }
        }
        val packFonts = PackFonts.list
        if (packFonts.isNotEmpty()) {
            SectionTitle(L("خطوط مضافة"))
            SettingsCard {
                packFonts.forEachIndexed { i, (id, name) ->
                    if (i > 0) Hr()
                    FontRow(name, sample, Fonts.customFamily?.takeIf { PackFonts.selected == id } ?: androidx.compose.ui.text.font.FontFamily.Default, 20f, PackFonts.selected == id && AppFont.current == AppFont.system) {
                        Prefs.batch({ putBoolean("font.manual", true); putString("font", AppFont.system.name) })
                        PackFonts.select(id); AppHooks.widgets(App.ctx)
                    }
                }
            }
        }
        Footnote(L("{0} خطًا عربيًا مجانيًا (رخصة OFL) + خط الجوال. المعاينة على النص الحالي.", AppFont.entries.size - 1))
        SectionTitle(L("خط الأداة"))
        Footnote(LX("أداة «تصميمي» تأخذ خطها من «تصميم الويدجت»، والأدوات الأخرى تتبع خط التطبيق.", "WIDGET_FONT_NOTE"))
    }
}

@Composable
private fun FontRow(title: String, sample: String, family: androidx.compose.ui.text.font.FontFamily, size: Float, on: Boolean, onClick: () -> Unit) {
    val t = tt()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(clickMod(onClick)).padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Txt(title, size = 12.sp, weight = FontWeight.SemiBold, color = t.sub)
            Text(sample, color = t.fg, fontFamily = family, fontWeight = FontWeight.Bold, fontSize = size.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = (size * 1.5f).sp)
        }
        Spacer(Modifier.width(8.dp))
        CheckMark(on)
    }
}

// ───────────────────────────── اللغة ─────────────────────────────

@Composable
fun LanguageScreen() {
    Prefs.watch()
    Screen(L("اللغة"), icon = "globe", iconColor = "blue") {
        SettingsCard {
            AppLang.entries.forEachIndexed { i, l ->
                if (i > 0) Hr()
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(clickMod({ Lang.set(l); AppHooks.widgets(App.ctx); AppHooks.replan(App.ctx) })).padding(vertical = 12.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(l.native, Modifier.weight(1f), color = tt().fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    CheckMark(Lang.current == l)
                }
            }
        }
        if (!Lang.isArabic) {
            SettingsCard { ToggleRow(L("إظهار الترجمة"), Prefs.bool("showTr", true), { Prefs.setBool("showTr", it) }, icon = "translate", iconColor = "teal") }
            Footnote(L("النص العربي يظهر دائمًا أولًا. تحته ترجمة تقريبية للمعنى للأذكار والأدعية والأحاديث والشعر، وللآيات ترجمة معاني منشورة من موقع QuranEnc.com باسم مترجمها. المرجع دائمًا هو النص العربي."))
        }
    }
}

// ───────────────────────────── تخصيص الشاشة الرئيسية ─────────────────────────────

@Composable
private fun PreviewLine(icon: String, color: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemedTile(icon, color, 24.dp)
        Txt(text, Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CustomizeTileRow(id: String, title: String, icon: String, color: String, hidden: Boolean,
                             canUp: Boolean, canDown: Boolean, isFav: Boolean = false, onMove: (Int) -> Unit) {
    val t = tt()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ThemedTile(icon, color, 34.dp, tileId = id)
        Spacer(Modifier.width(10.dp))
        Txt(title, Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold,
            color = if (hidden) t.sub else t.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // b86: star pins the tile on top of Home.
        RoundIconButton("star", { HomeLayout.toggleFav(id) }, size = 32.dp, tint = if (isFav) IcoColors.fg("gold", t.dark) else t.sub.copy(alpha = 0.45f))
        Spacer(Modifier.width(4.dp))
        RoundIconButton("caret-up", { onMove(-1) }, size = 32.dp, tint = if (!canUp) t.sub.copy(alpha = 0.3f) else t.fg)
        Spacer(Modifier.width(4.dp))
        RoundIconButton("caret-down", { onMove(1) }, size = 32.dp, tint = if (!canDown) t.sub.copy(alpha = 0.3f) else t.fg)
        Spacer(Modifier.width(4.dp))
        // b85 (Marco): every tile hideable/showable from the panel, settings included.
        RoundIconButton(if (hidden) "eye-slash" else "eye", { HomeLayout.toggle(id) }, size = 32.dp, tint = if (hidden) t.sub else t.accent)
    }
}

@Composable
fun HomeCustomizeScreen() {
    Prefs.watch()
    val t = tt()
    // b85: snapshot every list/set once per recompose — reading HomeLayout.hidden etc.
    // per row re-parsed JSON each time and made taps feel delayed.
    val hidden = HomeLayout.hidden
    val hiddenCards = HomeLayout.hiddenCards
    val hiddenCats = HomeLayout.hiddenCats
    val orderedAll = HomeLayout.ordered()
    val favTiles = HomeLayout.favTiles
    val packs = HomeLayout.packTiles().associateBy { it.id }
    fun tileTitle(id: String): String {
        val b = HomeLayout.builtin(id)
        return b?.let { if (it.id == "contact") NavCfg.contactTitle() else L(it.titleKey) } ?: packs[id]?.title ?: id
    }
    @Composable
    fun tileRows(list: List<String>, onMove: (String, Int) -> Unit) {
        SettingsCard {
            list.forEachIndexed { i, id ->
                if (i > 0) Hr()
                val b = HomeLayout.builtin(id); val pk = packs[id]
                CustomizeTileRow(id, tileTitle(id), b?.icon ?: pk?.icon ?: "square", b?.color ?: pk?.color ?: "slate",
                    id in hidden, i > 0, i < list.lastIndex, id in favTiles) { d -> onMove(id, d) }
            }
        }
    }
    Screen(L("تخصيص الشاشة الرئيسية"), icon = "layout", iconColor = "teal") {
        // b86: live preview — reflects every change below in the same instant.
        SectionTitle(L("معاينة حية"))
        SettingsCard {
            val visible = orderedAll.filter { it !in hidden }
            val fav = favTiles.filter { it in visible }
            val rest = visible.filter { it !in fav }
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (HomeLayout.showSearch) PreviewLine("magnifying-glass", "teal", L("ابحث عن زر…"))
                if (fav.isNotEmpty()) PreviewLine("star", "gold", L("المفضلة") + ": " + fav.joinToString(" · ") { tileTitle(it) })
                if (HomeLayout.showRecent) {
                    val recent = HomeLayout.recentTiles.filter { it in visible && it !in fav }.take(4)
                    if (recent.isNotEmpty()) PreviewLine("clock-counter-clockwise", "slate", L("آخر أزرار فُتحت") + ": " + recent.joinToString(" · ") { tileTitle(it) })
                }
                if (HomeLayout.grouped) {
                    val pinned = rest.filter { it in HomeLayout.pinned }
                    if (pinned.isNotEmpty()) PreviewLine("push-pin", "orange", pinned.joinToString(" · ") { tileTitle(it) })
                    for (c in HomeLayout.orderedCategories()) {
                        if (c.id in hiddenCats) continue
                        val n = rest.count { it in c.tiles }
                        if (n > 0) PreviewLine(c.icon, c.color, L(c.titleKey) + " · " + L("{0} أزرار", Lang.num(n)))
                    }
                } else {
                    PreviewLine("squares-four", "blue", L("{0} أزرار", Lang.num(rest.size)))
                }
            }
        }
        // b86: ready presets (Marco) — one tap, applied on Home immediately.
        SectionTitle(L("أوضاع جاهزة"))
        SettingsCard {
            ListRow(L("التصنيفات كاملة"), "squares-four", "teal", onClick = { HomeLayout.presetFull() })
            Hr()
            ListRow(L("بسيط"), "sparkle", "orange", onClick = { HomeLayout.presetSimple() })
            Hr()
            ListRow(L("رمضان"), "moon-stars", "indigo", onClick = { HomeLayout.presetRamadan() })
            Hr()
            ListRow(L("عرض كل الأزرار بدون تصنيفات"), "layout", "blue", onClick = { HomeLayout.presetFlat() })
            Hr()
            ListRow(L("رجوع للافتراضي"), "arrow-counter-clockwise", "red", onClick = { HomeLayout.reset() })
        }
        // b87 (Marco): Ramadan mode + its own suhur time (Ramadan only; preview = card only, no notification).
        SectionTitle(L("رمضان والسحور"))
        SettingsCard {
            ToggleRow(L("وضع رمضان تلقائياً"), Ramadan87.auto, { Ramadan87.auto = it; Ramadan87.check() }, icon = "moon", iconColor = "indigo")
            Hr()
            ListRow(if (Ramadan87.preview) L("إنهاء تجربة وضع رمضان") else L("تجربة وضع رمضان الآن"), "moon", "indigo",
                onClick = { Ramadan87.preview = !Ramadan87.preview; Ramadan87.check() })
            Hr()
            ToggleRow(L("تنبيه السحور"), Ramadan87.suhurOn, { Ramadan87.suhurOn = it }, icon = "bell", iconColor = "teal")
            Hr()
            Txt(L("وقت السحور قبل الفجر"), Modifier.padding(vertical = 6.dp, horizontal = 4.dp), size = 15.sp, weight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in listOf(15, 30, 45, 60, 90, 120)) {
                    val on = Ramadan87.suhurMinutes == m
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (on) t.accent.copy(alpha = 0.3f) else t.fg.copy(alpha = 0.06f))
                        .then(clickMod({ Ramadan87.suhurMinutes = m })).padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center) {
                        Txt(Lang.num(m), size = 13.sp, weight = FontWeight.Bold)
                    }
                }
            }
            Txt(L("{0} دقيقة", Lang.num(Ramadan87.suhurMinutes)), Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                size = 12.sp, color = t.sub)
            Hr()
            Txt(L("صوت تنبيه السحور"), Modifier.padding(vertical = 6.dp, horizontal = 4.dp), size = 15.sp, weight = FontWeight.SemiBold)
            for ((id, title) in listOf("default" to L("صوت التنبيه"), "adhan" to L("أذان الفجر"), "silent" to L("صامت"))) {
                ListRow(title, if (id == "silent") "bell-slash" else "bell", "teal",
                    onClick = { Ramadan87.suhurSound = id }, trailing = { CheckMark(Ramadan87.suhurSound == id) })
            }
        }
        Footnote(L("وضع رمضان وتنبيه السحور يعملان في رمضان فقط، وبعده يرجع ترتيبك العادي تلقائياً. التجربة تعرض الوضع الآن دون تنبيه فعلي."))
        // b87 (Marco): settings backup as shareable text — no account, no server.
        SectionTitle(L("النسخ الاحتياطي للإعدادات"))
        SettingsCard {
            var importText by remember { mutableStateOf("") }
            var importNote by remember { mutableStateOf<String?>(null) }
            ListRow(L("مشاركة نسخة الإعدادات"), "share-network", "blue", onClick = { ShareHub.text(Ramadan87.backupText()) })
            Hr()
            ListRow(L("نسخ النسخة الاحتياطية"), "copy", "blue", onClick = {
                runCatching {
                    val cm = App.ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("tafaul", Ramadan87.backupText()))
                }
                importNote = L("نُسخت النسخة الاحتياطية")
            })
            Hr()
            OutlinedTextField(importText, { importText = it }, Modifier.fillMaxWidth(),
                placeholder = { Txt(L("الصق النسخة الاحتياطية هنا للاستعادة"), size = 14.sp) }, maxLines = 4)
            ListRow(L("استعادة الإعدادات"), "download-simple", "teal", onClick = {
                val ok = Ramadan87.restoreBackup(importText)
                importNote = if (ok) L("استُعيدت إعداداتك") else L("النص الملصق ليس نسخة احتياطية صحيحة")
                if (ok) importText = ""
            })
            importNote?.let { Footnote(it) }
        }
        Footnote(L("تشمل الثيم وترتيب الرئيسية والمفضلة والتخصيص. شاركها بنفسك واحفظها أين تريد، بلا حساب ولا خادم."))
        SectionTitle(L("البطاقة العلوية"))
        SettingsCard {
            val cards = HomeLayout.availableCards()
            val opts = listOf<String?>(null) + cards
            opts.forEachIndexed { i, id ->
                if (i > 0) Hr()
                ListRow(if (id == null) L("الافتراضي") else HomeLayout.cardTitle(id), if (id == null) "sparkle" else HomeLayout.cardIcon(id), "teal",
                    onClick = { HomeLayout.topCard = id }, trailing = { CheckMark(HomeLayout.topCard == id) })
            }
        }
        Footnote(L("اختر البطاقة التي تظهر أولًا تحت العنوان."))
        SectionTitle(L("البطاقات"))
        SettingsCard {
            HomeLayout.availableCards().forEachIndexed { i, id ->
                if (i > 0) Hr()
                val isHidden = id in hiddenCards
                ListRow(HomeLayout.cardTitle(id), HomeLayout.cardIcon(id), "teal", onClick = { HomeLayout.toggleCard(id) },
                    trailing = { PIcon(if (isHidden) "eye-slash" else "eye", if (isHidden) t.sub else t.accent, 22.dp) })
            }
        }
        SectionTitle(L("التصنيفات"))
        SettingsCard {
            ToggleRow(L("شريط بحث الأزرار"), HomeLayout.showSearch, { HomeLayout.showSearch = it }, icon = "magnifying-glass", iconColor = "teal")
            Hr()
            ToggleRow(L("عرض كل الأزرار بدون تصنيفات"), !HomeLayout.grouped, { HomeLayout.grouped = !it }, icon = "squares-four", iconColor = "teal")
            Hr()
            ToggleRow(L("آخر أزرار فُتحت"), HomeLayout.showRecent, { HomeLayout.showRecent = it }, icon = "clock-counter-clockwise", iconColor = "teal")
        }
        Footnote(L("كل زر هنا يظهر أو يختفي فوراً من الرئيسية، وترتيبه ينعكس عليها مباشرة."))
        if (HomeLayout.grouped) {
            // b85 (Marco): the four prominent tiles are in the panel too — hide/show + reorder.
            val pinned = orderedAll.filter { it in HomeLayout.pinned }
            SectionTitle(L("الأزرار البارزة"))
            tileRows(pinned) { id, d -> HomeLayout.moveAmong(pinned, id, d) }
            SectionTitle(L("التصنيفات"))
            SettingsCard {
                val cats = HomeLayout.orderedCategories()
                cats.forEachIndexed { i, c ->
                    if (i > 0) Hr()
                    val isHidden = c.id in hiddenCats
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ThemedTile(c.icon, c.color, 34.dp, tileId = "cat_" + c.id)
                        Spacer(Modifier.width(10.dp))
                        Txt(L(c.titleKey), Modifier.weight(1f), size = 15.sp, weight = FontWeight.SemiBold,
                            color = if (isHidden) t.sub else t.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RoundIconButton("caret-up", { HomeLayout.moveCategory(c.id, -1) }, size = 32.dp, tint = if (i == 0) t.sub.copy(alpha = 0.3f) else t.fg)
                        Spacer(Modifier.width(4.dp))
                        RoundIconButton("caret-down", { HomeLayout.moveCategory(c.id, 1) }, size = 32.dp, tint = if (i == cats.lastIndex) t.sub.copy(alpha = 0.3f) else t.fg)
                        Spacer(Modifier.width(4.dp))
                        RoundIconButton(if (isHidden) "eye-slash" else "eye", { HomeLayout.toggleCategory(c.id) }, size = 32.dp, tint = if (isHidden) t.sub else t.accent)
                    }
                }
            }
            for (c in HomeLayout.orderedCategories()) {
                val list = orderedAll.filter { it in c.tiles }
                SectionTitle(L(c.titleKey))
                tileRows(list) { id, d -> HomeLayout.moveAmong(list, id, d) }
            }
            // b85: downloaded/server tiles (outside every category) are in the panel too.
            val loose = orderedAll.filter { it !in HomeLayout.categorized }
            if (loose.isNotEmpty()) {
                SectionTitle(L("أزرار إضافية"))
                tileRows(loose) { id, d -> HomeLayout.moveAmong(loose, id, d) }
            }
        } else {
            SectionTitle(L("المربعات"))
            tileRows(orderedAll) { id, d -> HomeLayout.move(id, d) }
        }
        Footnote(LX("استخدم الأسهم لتغيير الترتيب، واضغط العين للإظهار أو الإخفاء.", "HOME_CUSTOMIZE_FOOTER_ANDROID"))
        SettingsCard {
            ListRow(L("استعادة الافتراضي"), "arrow-counter-clockwise", "red", onClick = {
                Sheets.confirm(L("استعادة الافتراضي"), L("يرجع ترتيب المربعات والبطاقات كما كان أول مرة."), L("استعادة الافتراضي"), destructive = true) { HomeLayout.reset() }
            })
        }
    }
}

// ───────────────────────────── حول التطبيق / المطور / التراخيص ─────────────────────────────

@Composable
fun AppIconImage(size: Dp, id: String? = null) {
    val res = AppIcons.mipmap(id)
    Image(painterResource(res), null, Modifier.size(size).shadow(10.dp, RoundedCornerShape(size * 0.23f)).clip(RoundedCornerShape(size * 0.23f)))
}

@Composable
fun AboutScreen() {
    Prefs.watch()
    val t = tt()
    Screen(L("حول التطبيق"), icon = "info", iconColor = "indigo", actions = { RoundIconButton("share-network", { AppInfo.shareApp() }) }) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIconImage(92.dp, AppIcons.current())
            Text(if (Lang.current.rtl) "تفاؤل" else "Tafaul", color = t.fg, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Txt(L("الإصدار") + " " + AppInfo.version, size = 14.sp, color = t.sub)
            Txt(AppInfo.copyright, size = 13.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
        }
        SettingsCard { ListRow(L("شارك التطبيق"), "share-network", "green", onClick = { AppInfo.shareApp() }) }
        SettingsCard { ListRow(L("روابط التطبيق"), "link", "sky", subtitle = L("قناة تيليجرام ورابط التحميل"), onClick = { Nav.push("app_links") }) }   // v5.4
        // v4.6 vc46: «قنوات خاصة بالتطبيق» — ONLY the app channels (Telegram channel, Instagram, YouTube), each flag-gated; no personal rows
        val rows = ArrayList<@Composable () -> Unit>()
        AppInfo.channelURL?.let { ch -> rows += { ListRow(L("قناة تفاؤل للتحديثات"), "megaphone", "sky", onClick = { openUrl(ch) }) } }
        AppInfo.instagramURL?.let { ig -> rows += { ListRow(L("إنستغرام"), "instagram-logo", "pink", subtitle = ltr(AppInfo.instagramHandle), onClick = { openUrl(ig) }) } }
        AppInfo.youtubeURL?.let { yt -> rows += { ListRow(L("يوتيوب"), "youtube-logo", "red", subtitle = ltr(AppInfo.youtubeHandle), onClick = { openUrl(yt) }) } }
        if (rows.isNotEmpty()) {
            SectionTitle(L("قنوات خاصة بالتطبيق"))
            SettingsCard { rows.forEachIndexed { i, r -> if (i > 0) Hr(); r() } }
        }
        SectionTitle(L("المصادر"))
        SettingsCard {
            for (s in listOf(L("نص المصحف: مشروع تنزيل (tanzil.net) بالرسم العثماني، دون أي تغيير"), L("ترجمات معاني القرآن: QuranEnc.com"),
                L("الأذكار والأدعية: نصوص مراجعة مع مصدر كل نص"), L("صورة القمر: ناسا (NASA)"), LX("الأيقونات: Phosphor Icons (رخصة MIT)", "ICONS_CREDIT"), "Emoji: Fluent Emoji — Microsoft (MIT)")) {
                Txt(s, Modifier.padding(vertical = 8.dp, horizontal = 4.dp), size = 13.sp)
            }
            Hr()
            ListRow(L("سياسة الخصوصية"), "shield-check", "green", onClick = { openUrl("https://tafaul.sites.tab.bot/privacy") })   // v5.0.2 vc64
            Hr()
            ListRow(L("المصادر والتراخيص"), "scroll", "brown", onClick = { Nav.push("licenses") })
        }
    }
}

fun mail() = runCatching {
    val subject = Uri.encode(L("تطبيق تفاؤل"))
    App.ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AppInfo.email}?subject=$subject")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.onFailure { PhraseStore.copy(AppInfo.email) }

@Composable
fun DeveloperScreen() {
    Prefs.watch()
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A243D), Color(0xFF080D1A))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(8.dp)) { RoundIconButton("caret-left", { Nav.back() }, tint = Color.White) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
                AppIconImage(96.dp, AppIcons.current())
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt(L("تواصل مع المطور"), size = 26.sp, weight = FontWeight.Black, color = Color.White)
                    Txt(L("عندك اقتراح أو ملاحظة؟ يسعدنا نسمع منك 🤍"), size = 15.sp, color = Color.White.copy(alpha = 0.7f), align = TextAlign.Center)
                }
                // v4.6 vc46: personal Telegram @a16da + email + personal Instagram @55d_mom — always shown, no flags.
                // The app's channel / Instagram / YouTube rows live in «قنوات خاصة بالتطبيق» (حول التطبيق).
                ContactButton("paper-plane-tilt", L("تيليجرام"), AppInfo.telegramHandle, listOf(Color(0xFF29ABED), Color(0xFF1778CC))) { openUrl(AppInfo.telegram) }
                ContactButton("envelope-simple", L("البريد الإلكتروني"), AppInfo.email, listOf(Color(0xFFF28C45), Color(0xFFDB4D4D))) { mail() }
                ContactButton("instagram-logo", L("إنستغرام"), AppInfo.developerInstagramHandle, listOf(Color(0xFFF58529), Color(0xFFDD2A7B))) { openUrl(AppInfo.developerInstagram) }
            }
        }
    }
}

@Composable
private fun ContactButton(icon: String, title: String, sub: String, colors: List<Color>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(22.dp), spotColor = colors[1]).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(colors)).then(clickMod(onClick)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) { PIcon(icon, Color.White, 26.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 18.sp, weight = FontWeight.Bold, color = Color.White)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Text(sub, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
        PIcon("caret-right", Color.White.copy(alpha = 0.7f), 18.dp)
    }
}

@Composable
fun LicensesScreen() = SourcesScreen(Route("sources"))

// ───────────────────────────── أيقونة التطبيق (activity-alias per occasion) ─────────────────────────────

object AppIcons {
    val ids = listOf("ramadan", "eid-fitr", "eid-adha", "dhul-hijjah", "arafah", "hijri-new-year", "ashura", "white-days", "yemen-unity", "yemen-sep26", "saudi-national")
    private val aliases = mapOf("saudi" to "saudi-national", "national-day" to "saudi-national", "yemen" to "yemen-unity", "eid" to "eid-fitr", "flag.ramadan_theme" to "ramadan")
    fun iconId(theme: String?): String? = theme?.let { aliases[it] ?: it }?.takeIf { it in ids }
    private fun alias(id: String?) = "com.alsalmi.tafaul.Icon_" + (id?.replace('-', '_') ?: "default")
    fun title(id: String?): String = when (id) {
        null -> L("الأصلية"); "ramadan" -> L("رمضان"); "eid-fitr" -> L("عيد الفطر"); "eid-adha" -> L("عيد الأضحى"); "dhul-hijjah" -> L("عشر ذي الحجة")
        "arafah" -> L("يوم عرفة"); "hijri-new-year" -> L("رأس السنة الهجرية"); "ashura" -> L("عاشوراء"); "white-days" -> L("الأيام البيض")
        "yemen-unity" -> L("العيد الوطني اليمني"); "yemen-sep26" -> L("ثورة ٢٦ سبتمبر"); "saudi-national" -> L("اليوم الوطني السعودي"); else -> id
    }
    fun mipmap(id: String?): Int = when (id) {
        "ramadan" -> R.mipmap.ic_launcher_ramadan_bg; "eid-fitr" -> R.mipmap.ic_launcher_eid_fitr_bg; "eid-adha" -> R.mipmap.ic_launcher_eid_adha_bg
        "dhul-hijjah" -> R.mipmap.ic_launcher_dhul_hijjah_bg; "arafah" -> R.mipmap.ic_launcher_arafah_bg; "hijri-new-year" -> R.mipmap.ic_launcher_hijri_new_year_bg
        "ashura" -> R.mipmap.ic_launcher_ashura_bg; "white-days" -> R.mipmap.ic_launcher_white_days_bg; "yemen-unity" -> R.mipmap.ic_launcher_yemen_unity_bg
        "yemen-sep26" -> R.mipmap.ic_launcher_yemen_sep26_bg; "saudi-national" -> R.mipmap.ic_launcher_saudi_national_bg; else -> R.mipmap.ic_launcher_bg
    }
    /** The icon the launcher shows now (the enabled alias). */
    fun current(): String? {
        val pm = App.ctx.packageManager
        return ids.firstOrNull { pm.getComponentEnabledSetting(ComponentName(App.ctx, alias(it))) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
    }
    fun currentTitle() = title(runCatching { current() }.getOrNull())
    /**
     * «تتغير مع الثيم»: "appicon.follow" = on/off. On Android the default is OFF (some launchers drop the home-screen
     * shortcut when the launcher component changes), so a change only happens when the person picks it.
     */
    val follow: Boolean get() = Prefs.str("appicon.follow") == "on"
    fun set(id: String?) {
        val pm = App.ctx.packageManager
        val want = alias(id)
        val all = listOf<String?>(null) + ids
        // enable the new one first, then disable the others, so there is never a moment with no launcher entry
        pm.setComponentEnabledSetting(ComponentName(App.ctx, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (o in all) { val a = alias(o); if (a != want) pm.setComponentEnabledSetting(ComponentName(App.ctx, a),
            if (o == null) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP) }
        if (id == null) pm.setComponentEnabledSetting(ComponentName(App.ctx, alias(null)), PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        Prefs.version.intValue++
    }
    /** Called on foreground / theme change: with «تتغير مع الثيم» on, the icon follows the active occasion theme. */
    fun sync() {
        if (!follow) return
        val want = iconId(ThemeStore.active?.id)
        if (runCatching { current() }.getOrNull() != want) runCatching { set(want) }
    }
}

@Composable
fun AppIconScreen() {
    Prefs.watch()
    val t = tt()
    val cur = remember(Prefs.version.intValue) { runCatching { AppIcons.current() }.getOrNull() }
    Screen(L("أيقونة التطبيق"), icon = "app-window", iconColor = "violet") {
        SettingsCard {
            ToggleRow(L("تتغير مع الثيم"), AppIcons.follow, { Prefs.setStr("appicon.follow", if (it) "on" else "off"); if (it) AppIcons.sync() },
                LX("تتغيّر أيقونة التطبيق تلقائيًا مع ثيم المناسبة.", "APPICON_FOLLOW_NOTE"), "arrows-clockwise", "violet")
        }
        Footnote(LX("ملاحظة: بعض الشاشات الرئيسية في أندرويد تشيل اختصار التطبيق لما تتغير الأيقونة، فتقدر ترجعه من قائمة التطبيقات.", "APPICON_ANDROID_NOTE"))
        val all = listOf<String?>(null) + AppIcons.ids
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for (r in all.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (id in r) Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(clickMod({ AppIcons.set(id) })).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.border(3.dp, if (cur == id) t.accent else Color.Transparent, RoundedCornerShape(20.dp)).padding(4.dp)) { AppIconImage(64.dp, id) }
                    Spacer(Modifier.height(6.dp))
                    Txt(AppIcons.title(id), size = 12.sp, weight = FontWeight.SemiBold, align = TextAlign.Center, maxLines = 2)
                }
                repeat(3 - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
