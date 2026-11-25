package com.alsalmi.tafaul

// W6 — screens and Home pieces for the server & account (port of App/RemoteViews.swift + App/Account.swift views).

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** v3.7 privacy wording (all languages through L(); locked against pack overrides). Same Arabic keys as iOS. */
object PrivacyText {
    const val full = "عند فتح التطبيق يرسل إلى خادمه معرّفًا عشوائيًا أنشأه التطبيق على جوالك (لا يدل على اسمك أو رقمك)، مع رقم إصدار التطبيق ولغته ونوع الجهاز (iOS)، ومدة استخدامك للتطبيق. ويعرف الخادم الدولة تقريبًا من الشبكة، ولا يحفظ عنوان IP. الغرض: معرفة عدد المستخدمين ونشاطهم، وإيصال الرسائل والتحديثات."
    const val short = "موقعك لا يخرج من جوالك، ويُستخدم فقط لمواقيت الصلاة والقبلة. لا إعلانات ولا أدوات تتبّع ولا مدفوعات. صلاتك وعدّاداتك وعاداتك وورْدك وحفظك ووضع الأطفال تبقى على جوالك، والتطبيق يعمل بدون إنترنت."
    const val account = "لا توجد حسابات ولا تسجيل دخول: لا نطلب اسمك ولا بريدك ولا رقمك، ولا نحفظ أي بيانات شخصية على أي خادم. إعداداتك وملاحظاتك ومفضلتك وتقدّمك محفوظة على جوالك فقط، وتُحذف إذا حذفت التطبيق."
    const val packs = "المحتوى الجديد الذي ينشره التطبيق يُحمَّل تلقائيًا، ويتحقق التطبيق من بصمته (SHA-256) قبل استخدامه، وهو نصوص وبيانات وخطوط فقط، لا يُشغَّل منه أي كود."
    const val about = "الأذكار والأدعية روجعت حرفًا حرفًا مع مصادرها في كتب السنة، ودرجاتها في الدرر السنية وsunnah.com، والقاعدة: الصحيح فقط — وما اختلف المحدّثون في تصحيحه حُذف. الآيات بالرسم العثماني منقولة حرفيًا من نص مشروع تنزيل (tanzil.net) دون أي تغيير. أبيات الشعر من عيون الشعر العربي القديم، كل بيت منقول حرفيًا من ديوان شاعره أو مصدر موثوق، واسم الشاعر والمصدر في ⓘ. اضغط ⓘ عند أي نص لترى نوعه ومصدره. لا يوجد في التطبيق إعلانات ولا أدوات تتبّع، وبيانات عبادتك وعدّاداتك وعاداتك تبقى على جوالك. وما يرسله التطبيق لخادمه (عدّادات مجهولة فقط، بلا حسابات ولا بيانات شخصية) مشروح في «سياسة الخصوصية»."
    /** v5.1 (vc65): contact = Telegram, referral, speech, hosting — and the full policy on the web. */
    const val more = "«تواصل معنا» يفتح قناة تفاؤل في تيليجرام، ولا يحفظ التطبيق ولا خادمه أي رسالة. و«الدال على الخير» يحفظ رمز رابطك وعدّاداته مع نسخة مشفّرة من معرّف التثبيت فقط. وفي «وضع الحفظ» يتعرّف نظام جوالك على صوتك (على الجهاز نفسه إن أمكن)، ولا يصل صوتك إلى خادمنا. وخادم التطبيق لدى Cloudflare خارج السعودية، ولا يحمل إلا هذه العدّادات المجهولة."
    const val label = "سياسة الخصوصية"
    const val url = "https://tafaul.sites.tab.bot/privacy"
    /** The ping wording on Android names the device type Android (the translated tables say iOS). */
    val fullAndroid: String get() = L(full).replace("iOS", "Android")
}


// ---------------- Home pieces ----------------

/** Home: server cards for a position ("top" | "bottom"): message banner, occasion greeting card, pack cards. */
@Composable
fun ServerHomeCards(position: String) {
    Prefs.watch()
    LaunchedEffect(Unit) { if (!Remote.ready) { Remote.ready = true; Remote.evaluate() } }
    val cards = Remote.cards(position)
    val banner = if (position == "top") Remote.banner.value else null
    if (banner == null && cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (banner != null) MessageBanner(banner) { Remote.closeBanner() }
        for (c in cards) ServerCardView(c, close = { Remote.dismissCard(c.id) })
    }
}

@Composable
private fun SquareIcon(icon: String, colors: List<Color>, size: Int = 36) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.31f).dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
        PIcon(icon, Color.White, (size * 0.5f).dp)
    }
}

@Composable
private fun CloseX(onClick: () -> Unit) {
    val t = tt()
    Box(Modifier.size(28.dp).clip(CircleShape).background(t.fg.copy(alpha = 0.08f)).then(clickMod(onClick)), contentAlignment = Alignment.Center) { PIcon("x", t.fg, 13.dp) }
}

/** Home banner for an info / update message (closable; each id shown once). */
@Composable
fun MessageBanner(msg: RemoteMessage, close: () -> Unit) {
    val t = tt()
    GCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp), corner = 20.dp) {
        Row(verticalAlignment = Alignment.Top) {
            SquareIcon(if (msg.isUpdate) "arrow.down.circle.fill" else "megaphone.fill",
                if (msg.isUpdate) listOf(SafeColor.teal.base, SafeColor.teal.color(true)) else listOf(SafeColor.gold.base, SafeColor.gold.color(true)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (msg.title.isNotEmpty()) Txt(msg.title, size = 15.sp, weight = FontWeight.ExtraBold)
                Txt(msg.body, size = 14.sp, weight = FontWeight.Medium, color = t.fg.copy(alpha = 0.9f))
                if (msg.isUpdate) {
                    Row(Modifier.padding(top = 2.dp).height(32.dp).clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.9f))
                        .then(clickMod({ openUrl(Remote.config.value.latest?.downloadURL ?: Backend.androidSite) })).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PIcon("arrow.down.to.line", t.onAccent, 14.dp); Spacer(Modifier.width(6.dp))
                        Txt(L("تحديث"), size = 13.sp, weight = FontWeight.Bold, color = t.onAccent)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            CloseX(close)
        }
    }
}

/** A server-defined Home card (pack card or the occasion greeting card). */
@Composable
fun ServerCardView(card: ServerCard, close: (() -> Unit)?) {
    val t = tt()
    val tap = if (card.action != null && card.button == null) ({ card.action.run() }) else null
    GCard(Modifier.fillMaxWidth(), onClick = tap, padding = PaddingValues(14.dp), corner = 20.dp) {
        Row(verticalAlignment = Alignment.Top) {
            SquareIcon(card.icon, listOf(card.color.base, card.color.color(true)), 38)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(card.title.text, size = 15.sp, weight = FontWeight.ExtraBold)
                card.body?.let { Txt(it.text, size = 14.sp, weight = FontWeight.Medium, color = t.fg.copy(alpha = 0.88f)) }
                if (card.action != null && card.button != null) {
                    Box(Modifier.padding(top = 2.dp).height(30.dp).clip(RoundedCornerShape(50)).background(card.color.color(t.dark).copy(alpha = 0.9f))
                        .then(clickMod({ card.action.run() })).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Txt(card.button.text, size = 13.sp, weight = FontWeight.Bold, color = if (t.dark) Color.Black else Color.White)
                    }
                }
            }
            if (card.dismissible && close != null) { Spacer(Modifier.width(8.dp)); CloseX(close) }
            else if (tap != null) PIcon("caret-right", t.sub, 12.dp, Modifier.padding(top = 12.dp))
        }
    }
}

// ---------------- Sheets ----------------

@Composable
fun AlertSheetContent(msg: RemoteMessage) {
    val t = tt()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(Brush.linearGradient(listOf(SafeColor.coral.base, SafeColor.gold.base))), contentAlignment = Alignment.Center) {
            PIcon("bell.badge.fill", Color.White, 38.dp)
        }
        if (msg.title.isNotEmpty()) Txt(msg.title, size = 22.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center)
        Txt(msg.body, size = 17.sp, weight = FontWeight.Medium, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        PrimaryButton(L("حسنًا"), { Sheets.close(); Backend.mainDelayed(600) { Remote.evaluate() } }, Modifier.fillMaxWidth())
    }
}

@Composable
fun UpdateSheetContent(lv: LatestVersion) {
    val t = tt()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(76.dp).shadow(14.dp, CircleShape).clip(CircleShape).background(Brush.linearGradient(listOf(SafeColor.gold.base, SafeColor.teal.base))), contentAlignment = Alignment.Center) {
            PIcon("arrow.down.app.fill", Color.White, 34.dp)
        }
        Txt(L("تحديث متوفر"), size = 24.sp, weight = FontWeight.ExtraBold)
        Txt(L("الإصدار {0}", Lang.digits(lv.version)) + " · " + L("نسختك {0}", Lang.digits(Backend.appVersion)), size = 13.sp, weight = FontWeight.SemiBold, color = t.sub)
        if (lv.note.isNotEmpty()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(t.soft).padding(14.dp)) {
            Txt(lv.note, size = 16.sp, weight = FontWeight.Medium, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (lv.required) Row(verticalAlignment = Alignment.CenterVertically) {
            PIcon("exclamationmark.shield.fill", Color(0xFFF59E0B), 16.dp); Spacer(Modifier.width(6.dp))
            Txt(L("هذا التحديث مهم، وننصح بتثبيته الآن."), size = 13.sp, weight = FontWeight.Bold, color = Color(0xFFF59E0B))
        }
        PrimaryButton(L("تحديث"), { openUrl(lv.downloadURL); Remote.updateLater(lv); Sheets.close() }, Modifier.fillMaxWidth(), icon = "arrow.down.to.line")
        SecondaryButton(if (lv.required) L("لاحقاً اليوم") else L("لاحقاً"), { Remote.updateLater(lv); Sheets.close() }, Modifier.fillMaxWidth())
    }
}

// ---------------- Settings ----------------

/** Settings rows contributed by the server module: «تحديث متوفر» (Android update announced) and «المحتوى المحمّل». */
@Composable
fun ServerSettingsRows() {
    Prefs.watch()
    Remote.pendingUpdate?.let { lv ->
        ListRow(L("تحديث متوفر"), "arrow.down.app.fill", "teal", subtitle = L("الإصدار {0}", Lang.digits(lv.version)), onClick = { Sheets.show { UpdateSheetContent(lv) } })
    }
    ListRow(L("المحتوى المحمّل"), "square.and.arrow.down.on.square.fill", "teal",
        subtitle = Remote.installed.value.size.takeIf { it > 0 }?.let { Lang.num(it) }, onClick = { Nav.push("packs") })
}

/** «المحتوى المحمّل»: installed packs with delete, retry row for failed downloads, the packs privacy line. */
@Composable
fun PacksScreen(r: Route) {
    val t = tt()
    LaunchedEffect(Unit) { Remote.fetchConfig() }
    val installed = Remote.installed.value
    Screen(L("المحتوى المحمّل"), icon = "square.and.arrow.down.on.square.fill") {
        GCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            if (installed.isEmpty()) Txt(L("لا يوجد محتوى محمّل بعد."), color = t.sub, modifier = Modifier.padding(vertical = 12.dp))
            installed.forEachIndexed { i, p ->
                if (i > 0) Hr()
                ListRow(Remote.packTitles.value[p.id] ?: p.title, "sparkles", "teal",
                    subtitle = L("الإصدار {0}", Lang.num(p.version)) + " · " + L("{0} ك.ب", Lang.num(maxOf(1, p.size / 1024))),
                    trailing = { RoundIconButton("trash", { Sheets.confirm(L("حذف"), Remote.packTitles.value[p.id] ?: p.title, L("حذف"), destructive = true) { Remote.delete(p.id) } }, tint = Color(0xFFE5484D), size = 34.dp) })
            }
        }
        val todo = Remote.packsToOffer()
        if (todo.isNotEmpty()) {
            SecondaryButton(L("تحميل المحتوى الجديد ({0})", Lang.num(todo.size)), { Remote.download(todo) }, Modifier.fillMaxWidth(), icon = "arrow.down.circle.fill", enabled = !Remote.packBusy.value)
        }
        if (Remote.packBusy.value) CircularProgressIndicator(Modifier.size(22.dp).align(Alignment.CenterHorizontally), color = t.accent, strokeWidth = 2.dp)
        Remote.packNote.value?.let { Txt(it, size = 13.sp, color = t.sub) }
        Txt(L(PrivacyText.packs), size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** A server-defined content section (adhkar / duas / hadith / poetry / text). Arg = section id. Religious text is plain Text. */
@Composable
fun ServerSectionScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    val s = Remote.section(r.arg ?: r.param("id") ?: "")
    if (s == null) { Screen(L("المحتوى المحمّل")) { EmptyState("tray", "slate", L("هذا المحتوى غير متوفر الآن")) }; return }
    val showTr = Prefs.bool("showTr", true)
    Screen(s.title.text, icon = s.icon, iconColor = s.color.icoFamily, actions = {
        if (!Lang.isArabic) RoundIconButton("translate", { Prefs.setBool("showTr", !showTr) }, tint = if (showTr) t.accent else t.sub)
    }) {
        s.intro?.let { Txt(it.text, size = 14.sp, color = t.sub, modifier = Modifier.padding(horizontal = 4.dp)) }
        for (item in s.items) SectionItemCard(item, showTr)
    }
}

@Composable
private fun SectionItemCard(item: ServerItem, showTr: Boolean) {
    val t = tt()
    val poetry = item.kind == ItemKind.poetry
    val font = AppFont.current
    GCard(Modifier.fillMaxWidth(), onLongClick = { ShareHub.text(shareText(item)) }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val fam = if (font == AppFont.system) Fonts.amiri else font.family
            val sz = font.size(if (poetry) 19f else 18f)
            if (item.religious || poetry) SelectionContainer {
                // religious text / poetry: plain Text, exactly as published (no conversion)
                Text(item.ar, color = t.fg, fontSize = sz, lineHeight = sz * 1.6f, fontFamily = fam,
                    textAlign = if (poetry) TextAlign.Center else TextAlign.Right, modifier = Modifier.fillMaxWidth())
            } else Txt(item.ar, Modifier.fillMaxWidth(), size = sz, font = fam, lineHeight = sz * 1.6f, align = TextAlign.Right)
            item.count?.let {
                Box(Modifier.clip(RoundedCornerShape(50)).background(t.accent.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Txt(L("{0} مرات", Lang.num(it)), size = 12.sp, weight = FontWeight.Bold)
                }
            }
            val tr = item.translation
            if (showTr && tr != null) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { ApproxNote(); Text(tr, color = t.fg, fontSize = 15.sp) }
            item.note?.let { Txt(it.text, size = 13.sp, color = t.sub) }
            sourceLine(item)?.let { line ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PIcon("checkmark.seal", t.sub, 13.dp); Spacer(Modifier.width(4.dp))
                    Text(line, color = t.sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundIconButton("copy", { copy(shareText(item)) }, size = 32.dp, tint = t.sub)
                RoundIconButton("share-network", { ShareHub.text(shareText(item)) }, size = 32.dp, tint = t.sub)
            }
        }
    }
}

private fun sourceLine(i: ServerItem): String? = when {
    i.poet != null && i.source != null -> i.poet + " — " + i.source
    i.poet != null -> i.poet
    i.source != null -> (if (i.religious) L("المصدر: ") else "") + i.source
    else -> null
}
private fun shareText(i: ServerItem): String { var s = i.ar; sourceLine(i)?.let { s += "\n— $it" }; return s + "\n\n" + L("تطبيق تفاؤل") }
private fun copy(s: String) {
    runCatching { (App.ctx.getSystemService(android.content.ClipboardManager::class.java)).setPrimaryClip(android.content.ClipData.newPlainText("tafaul", s)) }
    Sheets.toast(L("نسخ") + " ✓")
}
