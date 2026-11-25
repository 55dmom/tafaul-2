package com.alsalmi.tafaul

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.launch

/** v4.7: «القادم والماضي» — per-widget colours and options (shown when the widget is placed, and on reconfigure). */
class NPConfigActivity : ComponentActivity() {
    private var wid = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.init(applicationContext)
        wid = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
        if (wid == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val start = WKinds.NPOpt.of(wid)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (Lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NPConfigScreen(start) { save(it) }
            }
        }
    }

    private fun save(o: WKinds.NPOpt) {
        WKinds.NPOpt.save(wid, o)
        kotlinx.coroutines.MainScope().launch {
            runCatching { WNextPrev().update(applicationContext, GlanceAppWidgetManager(applicationContext).getGlanceIdBy(wid)) }
            WGlance.scheduleNextPrayer(applicationContext)
            WGlance.scheduleMinute(applicationContext)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
            finish()
        }
    }
}

private fun c(i: Int) = Color(i)

@Composable
fun NPConfigScreen(start: WKinds.NPOpt, onSave: (WKinds.NPOpt) -> Unit) {
    var o by remember { mutableStateOf(start) }
    val bg = Color(0xFF15131C); val card = Color(0xFF221F2C); val ink = Color.White; val dim = Color(0xB3FFFFFF); val acc = Color(0xFFE48AB0)
    val now = System.currentTimeMillis()
    val small = remember(o) { WKinds.nextPrev(155f, 155f, 2f, WSize.small, now, true, optIn = o, preview = true).bitmap.asImageBitmap() }
    val medium = remember(o) { WKinds.nextPrev(330f, 155f, 2f, WSize.medium, now, true, optIn = o, preview = true).bitmap.asImageBitmap() }
    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(18.dp)) {
        Spacer(Modifier.height(18.dp))
        Text(L("القادم والماضي"), color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Image(medium, null, Modifier.fillMaxWidth().aspectRatio(330f / 155f))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Image(small, null, Modifier.size(155.dp)) }
        Spacer(Modifier.height(18.dp))
        Text(L("الألوان"), color = dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (id in WKinds.NP_IDS) {
                val th = WKinds.npTheme(id)
                val sel = o.theme == id
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { o = o.copy(theme = id) }) {
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(th.bg.map { c(it) }))
                        .border(if (sel) 3.dp else 1.dp, if (sel) acc else Color(0x33FFFFFF), RoundedCornerShape(16.dp)))
                    Spacer(Modifier.height(4.dp))
                    Text(th.title, color = if (sel) ink else dim, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(L("الخيارات"), color = dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(card).padding(horizontal = 14.dp, vertical = 4.dp)) {
            @Composable fun row(title: String, v: Boolean, set: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth().clickable { set(!v) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = v, onCheckedChange = set, colors = SwitchDefaults.colors(checkedTrackColor = acc))
                }
            }
            row(L("إظهار الثواني"), o.seconds) { o = o.copy(seconds = it) }
            row(L("إظهار الصلاة السابقة"), o.prev) { o = o.copy(prev = it) }
            row(L("عدّاد الإقامة"), o.iqama) { o = o.copy(iqama = it) }
        }
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(acc).clickable { onSave(o) }, contentAlignment = Alignment.Center) {
            Text(L("حفظ"), color = Color(0xFF2A1020), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }
}
