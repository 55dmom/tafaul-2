package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// W3 Content — «المصادر والتراخيص» (port of App/MoreView.swift LicensesView) with the licence files from assets/licenses.

object CtPrivacy {
    // Arabic keys exactly as iOS PrivacyText (RemoteViews.swift); the device word is adapted for Android.
    const val full = "عند فتح التطبيق يرسل إلى خادمه معرّفًا عشوائيًا أنشأه التطبيق على جوالك (لا يدل على اسمك أو رقمك)، مع رقم إصدار التطبيق ولغته ونوع الجهاز (iOS)، ومدة استخدامك للتطبيق. ويعرف الخادم الدولة تقريبًا من الشبكة، ولا يحفظ عنوان IP. الغرض: معرفة عدد المستخدمين ونشاطهم، وإيصال الرسائل والتحديثات."
    const val short = "موقعك لا يخرج من جوالك، ويُستخدم فقط لمواقيت الصلاة والقبلة. لا إعلانات ولا أدوات تتبّع ولا مدفوعات. صلاتك وعدّاداتك وعاداتك وورْدك وحفظك ووضع الأطفال تبقى على جوالك، والتطبيق يعمل بدون إنترنت."
    const val packs = "المحتوى الجديد الذي ينشره التطبيق يُحمَّل تلقائيًا، ويتحقق التطبيق من بصمته (SHA-256) قبل استخدامه، وهو نصوص وبيانات وخطوط فقط، لا يُشغَّل منه أي كود."
    fun android(s: String) = s.replace("(iOS)", "(Android)").replace("iOS", "Android")
}

object CtLicenses {
    fun files(): List<String> = runCatching { App.ctx.assets.list("licenses")?.sorted() ?: emptyList() }.getOrDefault(emptyList())
    fun read(name: String): String = runCatching { App.ctx.assets.open("licenses/$name").bufferedReader().readText() }.getOrDefault("")
    fun title(name: String): String = when {
        name.startsWith("Phosphor") -> "Phosphor Icons — MIT License"
        name.startsWith("Adhan-recordings") -> L("تسجيلات الأذان — المصادر")
        name.startsWith("Recitation-Alafasy") -> L("تلاوات القرآن الكريم — المصادر والشروط")
        name.startsWith("FluentEmoji") -> "Fluent Emoji (Microsoft) — MIT License"
        name.startsWith("Tanzil") -> "Tanzil Quran Text — CC BY 3.0"
        name.startsWith("QuranEnc") -> "QuranEnc.com — Terms"
        name.startsWith("OFL-Amiri") -> "Amiri Quran — SIL Open Font License 1.1"
        name.startsWith("OFL") -> "Arabic fonts — SIL Open Font License 1.1"
        name.startsWith("adhan") -> "Adhan (prayer times) — MIT License"
        else -> name.removeSuffix(".txt")
    }
}

@Composable
private fun CtMono(text: String, size: Int = 11) {
    val t = tt()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        SelectionContainer {
            Text(text, Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(12.dp)).padding(10.dp), color = t.fg.copy(alpha = 0.85f), fontSize = size.sp, lineHeight = (size * 1.45f).sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun CtLink(label: String, url: String) {
    val uri = LocalUriHandler.current
    Txt(label, Modifier.then(clickMod({ runCatching { uri.openUri(url) } })).padding(vertical = 4.dp), size = 15.sp, weight = FontWeight.SemiBold, color = tt().accent)
}

@Composable
fun CtSourcesBody() {
    Prefs.watch()
    val t = tt()
    Screen(L("المصادر والتراخيص"), icon = "doc.text.fill", iconColor = "slate") {
        SectionTitle(L("الخصوصية"), icon = "lock.shield", color = "green")
        GCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt(CtPrivacy.android(L(CtPrivacy.full)), size = 15.sp)
                Txt(CtPrivacy.android(L(CtPrivacy.short)), size = 15.sp)
                Txt(L(PrivacyText.account), size = 15.sp)     // v5.1.1: no-accounts wording (was the old Google / «صفحات» text)
                Txt(L(PrivacyText.more), size = 15.sp)     // v5.0.2 vc64
                Txt(L(CtPrivacy.packs), size = 13.sp, color = t.sub)
                CtLink(L(PrivacyText.label) + " ↗", PrivacyText.url)
            }
        }
        SectionTitle(L("القرآن الكريم"), icon = "book.closed.fill", color = "green")
        GCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt(L("نص الآيات بالرسم العثماني من مشروع تنزيل (Tanzil Project)، منقول حرفيًا دون أي تغيير."), size = 15.sp)
                CtLink("tanzil.net", "https://tanzil.net")
                CtMono(CtLicenses.read("Tanzil.txt"), 12)
                Txt(L("المصحف الكامل في التطبيق: ملف تنزيل نفسه (٦٢٣٦ آية) مضمَّن كما نُزِّل، ويتحقق التطبيق من بصمته (SHA-256) قبل عرضه."), size = 13.sp)
            }
        }
        SectionTitle(L("ترجمات معاني القرآن"), icon = "translate", color = "blue")
        GCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt(L("مع الآيات في اللغات غير العربية تظهر ترجمة معاني منشورة من موقع QuranEnc.com، منقولة حرفيًا باسم المترجم ورقم الإصدار، حسب شروط الموقع."), size = 15.sp)
                Txt(L("في المصحف تُحمَّل ترجمة المعاني من QuranEnc.com عند الطلب لكل سورة، وتُحفظ على الجهاز، وتُحدَّث إلى آخر إصدار."), size = 13.sp)
                CtLink("QuranEnc.com", "https://quranenc.com")
                CtMono(CtLicenses.read("QuranEnc.txt"))
            }
        }
        SectionTitle(L("الترجمات التقريبية"), icon = "character.bubble", color = "red")
        GCard(Modifier.fillMaxWidth()) { Txt(L("ترجمة الأذكار والأدعية والأحاديث والشعر إلى اللغات الأخرى ترجمة تقريبية للمعنى من إعداد التطبيق، راجعناها مرتين، وتظهر دائمًا تحت النص العربي مع تنبيه أحمر. المرجع هو النص العربي."), size = 15.sp) }
        SectionTitle(L("مكتبات وخطوط"), icon = "shippingbox.fill", color = "amber")
        GCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(L("مواقيت الصلاة محسوبة بمعادلات منقولة من مكتبة adhan-swift (رخصة MIT).").replace("adhan-swift", "adhan-java"), size = 15.sp)
                Txt(L("الخطوط العربية مجانية برخصة SIL Open Font License 1.1."), size = 15.sp)
                Txt("Phosphor Icons (MIT) — phosphoricons.com", size = 15.sp)
                Txt("Fluent Emoji, Microsoft (MIT) — github.com/microsoft/fluentui-emoji", size = 15.sp)   // v4.9.6
                Txt(L("نصوص الرخص كاملة داخل ملف التطبيق في مجلد Licenses."), size = 13.sp, color = t.sub)
                for (f in CtLicenses.files()) {
                    var open by remember(f) { mutableStateOf(false) }
                    ListRow(CtLicenses.title(f), "doc.text", "slate", onClick = { open = !open }, trailing = { PIcon(if (open) "caret-up" else "caret-down", t.sub, 16.dp) })
                    if (open) CtMono(CtLicenses.read(f), 10)
                }
            }
        }
        SectionTitle(L("النصوص"), icon = "text.book.closed", color = "teal")
        GCard(Modifier.fillMaxWidth()) { Txt(L("الأحاديث والأذكار والأدعية نصوص شرعية مراجعة مع مصادرها، وأبيات الشعر من الشعر العربي القديم، والمصدر في ⓘ عند كل نص."), size = 15.sp) }
    }
}
