package com.alsalmi.tafaul

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * v5.4 · «النسخ الاحتياطي والنقل» screen (Settings → backup). Export the full local data to one
 * .tafaul.zip file (save it anywhere or share it), and restore from such a file after a verified
 * summary + explicit confirmation. Engine + format: Backup54.kt (TafaulBackup).
 */
@Composable
fun BackupScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var restored by remember { mutableStateOf(false) }

    fun fail(t: Throwable) {
        status = (t as? TafaulBackup.BackupException)?.message
            ?: L("صار خطأ غير متوقع: {0}", t.message ?: t.javaClass.simpleName)
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(TafaulBackup.MIME)
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; status = L("جارٍ تجهيز النسخة…")
        scope.launch {
            try {
                val s = withContext(Dispatchers.IO) {
                    val out = ctx.contentResolver.openOutputStream(uri, "wt")
                        ?: throw TafaulBackup.BackupException("تعذر فتح مكان الحفظ المختار")
                    BufferedOutputStream(out).use { TafaulBackup.exportTo(ctx, it) }
                }
                status = L(
                    "تم حفظ النسخة: {0} من الإعدادات ({1} قيمة) و{2} ملف، الحجم {3}. احفظ الملف في مكان آمن خارج التطبيق.",
                    Lang.num(s.prefFiles), Lang.num(s.prefKeys), Lang.num(s.fileCount),
                    TafaulBackup.humanBytes(s.totalBytes),
                )
            } catch (t: Throwable) { fail(t) } finally { busy = false }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; status = L("جارٍ فحص سلامة النسخة…")
        scope.launch {
            try {
                val s = withContext(Dispatchers.IO) { TafaulBackup.inspect(ctx, uri) }
                busy = false; status = null
                val whenText = if (s.createdAt > 0) {
                    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(s.createdAt))
                } else "؟"
                Sheets.confirm(
                    title = L("استعادة هذه النسخة؟"),
                    text = L(
                        "نسخة بتاريخ {0} من إصدار {1}: {2} من الإعدادات ({3} قيمة) و{4} ملف، الحجم {5}. فحص السلامة ناجح.\n\nالاستعادة تستبدل بياناتك الحالية كلها (إعدادات وسجلات وتقارير) ببيانات النسخة. قبل الاستبدال نحفظ نسخة من بياناتك الحالية داخل التطبيق للرجوع لها لو صار خطأ.",
                        whenText, s.appVersionName, Lang.num(s.prefFiles), Lang.num(s.prefKeys),
                        Lang.num(s.fileCount), TafaulBackup.humanBytes(s.totalBytes),
                    ),
                    confirm = L("استعادة واستبدال"),
                    destructive = true,
                ) {
                    busy = true; status = L("جارٍ الاستعادة… لا تقفل التطبيق")
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { TafaulBackup.restore(ctx, uri) }
                            restored = true
                            status = L("تمت الاستعادة بنجاح. أعد تشغيل التطبيق حتى تظهر بياناتك في كل الشاشات.")
                        } catch (t: Throwable) { fail(t) } finally { busy = false }
                    }
                }
            } catch (t: Throwable) { fail(t); busy = false }
        }
    }

    fun shareBackup() {
        busy = true; status = L("جارٍ تجهيز النسخة…")
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                    val file = File(dir, TafaulBackup.suggestedName())
                    BufferedOutputStream(file.outputStream()).use { TafaulBackup.exportTo(ctx, it) }
                    FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = TafaulBackup.MIME
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, L("نسخة احتياطية من تطبيق تفاؤل"))
                    clipData = ClipData.newRawUri("", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(intent, L("مشاركة النسخة الاحتياطية")))
                status = L("اختر وين ترسل النسخة أو تحفظها. الملف فيه بياناتك الشخصية، لا ترسله لأحد ما تثق فيه.")
            } catch (t: Throwable) { fail(t) } finally { busy = false }
        }
    }

    Screen(L("النسخ الاحتياطي والنقل"), icon = "floppy-disk", iconColor = "teal") {
        Txt(
            L("نسخة كاملة من بياناتك في ملف واحد: كل الإعدادات والسجلات والتقارير والملاحظات، تقدر تحفظه أو ترسله لنفسك، وتسترجعه بعد التحديث أو على جوال ثاني."),
            size = 14.sp, color = tt().sub, lineHeight = 21.sp,
        )

        SectionTitle(L("خطوات النقل للإصدار الجديد"))
        SettingsCard {
            BackupStep(1, L("تصدير من القديمة/الحالية"),
                L("من هذا الإعدادات في نسختك الحالية: «حفظ النسخة في ملف» أو «مشاركة النسخة»."))
            BackupStep(2, L("حفظ الملف"),
                L("احفظ ملف النسخة (.tafaul.zip) خارج التطبيق: في ملفاتك أو أرسله لنفسك، وتأكد أنه وصل كامل قبل أي حذف."))
            BackupStep(3, L("تثبيت 5.4"),
                L("ثبّت الإصدار الجديد 5.4. لو ثبت فوق القديمة بدون حذف فبياناتك باقية أصلاً، والنسخة زيادة أمان."))
            BackupStep(4, L("استعادة"),
                L("في 5.4: الإعدادات ← النسخ الاحتياطي والنقل ← «استعادة من ملف»، واختر ملف النسخة."))
        }

        SectionTitle(L("تصدير"))
        SettingsCard {
            ListRow(L("حفظ النسخة في ملف"), "download-simple", "green",
                subtitle = L("اختر مكان الحفظ في جوالك"),
                onClick = if (busy) null else ({ saveLauncher.launch(TafaulBackup.suggestedName()) }))
            Hr()
            ListRow(L("مشاركة النسخة"), "share-network", "blue",
                subtitle = L("أرسلها لنفسك أو احفظها في تطبيق ملفات"),
                onClick = if (busy) null else ({ shareBackup() }))
        }

        SectionTitle(L("استعادة"))
        SettingsCard {
            ListRow(L("استعادة من ملف"), "upload-simple", "orange",
                subtitle = L("نفحص سلامة الملف ونعرض ملخصه قبل أي استبدال"),
                onClick = if (busy) null else ({ openLauncher.launch(arrayOf("*/*")) }))
            if (restored) {
                Hr()
                ListRow(L("إعادة تشغيل التطبيق الآن"), "arrow-clockwise", "teal",
                    subtitle = L("حتى تظهر البيانات المستعادة في كل الشاشات"),
                    onClick = {
                        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            ctx.startActivity(launch)
                        }
                        exitProcess(0)
                    })
            }
        }

        status?.let {
            SettingsCard { Txt(it, size = 14.sp, lineHeight = 21.sp) }
        }

        SectionTitle(L("وش تشمل النسخة؟"))
        SettingsCard {
            Txt(
                L("تشمل: كل الإعدادات (اللغة والثيم والتنبيهات ومواقيت الصلاة والمفضلة وعلامات الآيات وملاحظاتها…)، وسجلاتك وتقاريرك (الصلاة والأهداف والامتنان والإقلاع والعادات)، والختمة، وملاحظاتك، وصورة خلفية الرئيسية اللي اخترتها.\n\nما تشمل: الصوتيات والخلفيات المحمّلة والكاش، لأنها تنزّل من جديد عند الحاجة وما تكبّر حجم النسخة."),
                size = 13.5.sp, color = tt().sub, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(8.dp))
            Txt(
                L("تنبيه خصوصية: ملف النسخة غير مشفّر وفيه بياناتك الشخصية كما هي. احفظه في مكان آمن ولا ترسله إلا لنفسك."),
                size = 13.5.sp, color = tt().sub, lineHeight = 20.sp,
            )
        }

        SectionTitle(L("إذا نسختك القديمة ما فيها زر التصدير"))
        SettingsCard {
            Txt(
                L("النسخة المثبتة عندك لو كانت أقدم من هذه الميزة فما تقدر تصدّر ملفاً بنفسها، ولا فيه طريقة من داخلها. الحل العملي: ثبّت 5.4 فوقها مباشرة بدون حذف التطبيق أولاً — لو قبل الجوال التثبيت فوقها فبياناتك تنتقل كما هي، وبعدها صدّر نسخة من 5.4 نفسها.\n\nلو رفض الجوال التثبيت فوق القديمة (اختلاف توقيع النسختين) لا تحذف القديمة: الحذف يمسح البيانات نهائياً، ويلزم وقتها نسخة وسيطة موقّعة بنفس توقيع نسختك القديمة فيها زر التصدير، تثبّتها فوقها وتصدّر منها ثم تثبّت 5.4 وتستعيد."),
                size = 13.5.sp, color = tt().sub, lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun BackupStep(number: Int, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(tt().accent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Txt(Lang.num(number), size = 13.sp, weight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 15.sp, weight = FontWeight.Bold)
            Txt(body, size = 13.sp, color = tt().sub, lineHeight = 19.sp)
        }
    }
}
