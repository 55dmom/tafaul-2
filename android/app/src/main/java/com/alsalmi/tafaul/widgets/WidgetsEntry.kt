package com.alsalmi.tafaul
// W5 (Widgets) owns this file.

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object WidgetsFeature {
    /** Prefs that change what a widget shows → redraw (debounced). */
    private val watched = setOf("font", "palette", "palette.manual", "theme.choice", "appearance", "lang", WDesign.KEY,
        "quit.widget", "quit.counters", "quit.lock", "pf.gender", "favorites", "showTr")

    fun init() {
        AppHooks.refreshWidgets += { c -> WGlance.refreshNow(c) }
        AppHooks.onInit += { c -> WGlance.ensure(c) }
        AppHooks.onForeground += { c -> WGlance.ensure(c); WGlance.refreshNow(c, 1500) }
        Prefs.listeners += { key ->
            if (key in watched || key.startsWith("pr.") || key == "*") runCatching { WGlance.refreshNow(App.ctx, 2500) }
        }
    }
}

/** «تصميم الويدجت» (port of App/WidgetDesignView.swift): the user designs the «تصميمي» widget, with a live preview drawn by the widget's own renderer. */
@Composable
fun WidgetDesignScreen(r: Route) {
    Prefs.watch()
    val t = tt()
    val ctx = LocalContext.current
    var d by remember { mutableStateOf(WDesign.current) }
    var savedNow by remember { mutableStateOf(false) }
    fun set(f: (WDesign) -> WDesign) { d = f(d); savedNow = false }

    Screen(L("تصميم الويدجت"), icon = "paint-brush-broad", iconColor = "pink") {
        DesignPreview(d)

        SectionTitle(L("المحتوى"), icon = "squares-four", color = "gold")
        GCard(padding = PaddingValues(10.dp)) {
            for (row in WContent.ids.chunked(3)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (id in row) {
                        val sel = d.kind == id
                        Column(
                            Modifier.weight(1f).height(66.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (sel) t.accent.copy(alpha = 0.22f) else t.soft)
                                .border(2.dp, if (sel) t.accent else Color.Transparent, RoundedCornerShape(14.dp))
                                .then(clickMod({ set { it.copy(content = id) } })),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            PIcon(WContent.symbol(id), IcoColors.fg(WContent.color(id), t.dark), 24.dp)
                            Spacer(Modifier.height(4.dp))
                            Txt(WContent.title(id), size = 12.sp, weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.Center)
                        }
                    }
                }
            }
        }

        SectionTitle(L("الخلفية"), icon = "palette", color = "violet")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WStyle.backgrounds.forEachIndexed { i, (name, cols) ->
                val sel = d.bg == i
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).then(clickMod({ set { it.copy(bg = i) } }))) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(cols.map { Color(it) }))
                        .border(if (sel) 3.dp else 1.dp, if (sel) t.accent else t.divider, RoundedCornerShape(14.dp)))
                    Spacer(Modifier.height(4.dp))
                    Txt(name, size = 11.sp, color = if (sel) t.fg else t.sub, maxLines = 1)
                }
            }
        }

        SectionTitle(L("لون النص"), icon = "drop", color = "teal")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WStyle.inks.forEachIndexed { i, (name, c) ->
                val sel = d.ink == i
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).then(clickMod({ set { it.copy(ink = i) } }))) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c)).border(if (sel) 3.dp else 1.dp, if (sel) t.accent else t.divider, CircleShape))
                    Spacer(Modifier.height(4.dp))
                    Txt(name, size = 11.sp, color = if (sel) t.fg else t.sub, maxLines = 1)
                }
            }
        }

        SectionTitle(L("الخط"), icon = "text-aa", color = "blue")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in AppFont.entries) {
                val sel = d.appFont == f
                Column(
                    Modifier.width(74.dp).height(64.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) t.accent.copy(alpha = 0.22f) else t.soft)
                        .border(2.dp, if (sel) t.accent else Color.Transparent, RoundedCornerShape(12.dp)).then(clickMod({ set { it.copy(font = f.name) } })),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("أبجد", fontFamily = f.family, fontSize = f.size(19f), color = t.fg, maxLines = 1)
                    Txt(f.title, size = 11.sp, color = t.sub, maxLines = 1)
                }
            }
        }

        SectionTitle(L("المحاذاة"), icon = "text-align-center", color = "indigo")
        GCard {
            Segmented(listOf(L("يمين"), L("وسط"), L("يسار")), d.align.coerceIn(0, 2), { i -> set { it.copy(align = i) } })
            Spacer(Modifier.height(6.dp))
            ToggleRow(L("إظهار الشاعر / المصدر"), d.showSource, { v -> set { it.copy(showSource = v) } }, icon = "quotes", iconColor = "violet")
        }

        PrimaryButton(L("حفظ وتطبيق على الأداة"), {
            val nd = d.copy(stamp = System.currentTimeMillis() / 1000.0)
            d = nd; WDesign.save(nd); WGlance.refreshNow(ctx); savedNow = true
            Haptics.tick(ctx, true)
        }, Modifier.fillMaxWidth(), icon = "check-circle")
        val saved = WDesign.current
        val status = when {
            savedNow || (saved.stamp > 0 && saved.copy(stamp = 0.0) == d.copy(stamp = 0.0)) -> L("✓ الأداة استلمت تصميمك.")
            else -> L("اختر ثم اضغط «حفظ».")
        }
        Txt(status, size = 13.sp, color = t.sub, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
        if (remember { runCatching { android.appwidget.AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported }.getOrDefault(false) }) {
            SecondaryButton(WStr.t("أضف الأداة للشاشة الرئيسية"), {
                if (WDesign.current.stamp == 0.0 || WDesign.current.copy(stamp = 0.0) != d.copy(stamp = 0.0)) { val nd = d.copy(stamp = System.currentTimeMillis() / 1000.0); d = nd; WDesign.save(nd); savedNow = true }
                WGlance.pin(ctx, WCustomReceiver::class.java)
            }, Modifier.fillMaxWidth(), icon = "plus-circle")
        }
        Txt(WStr.t("أضف أداة «تصميمي» من الشاشة الرئيسية: اضغط مطوّلًا على مكان فارغ ← الأدوات ← تفاؤل. تتحدّث الأداة تلقائيًا كل ربع ساعة."),
            size = 12.sp, color = t.sub, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** The widget in two sizes (small + medium), drawn by the same code the home-screen widget uses. */
@Composable
fun DesignPreview(d: WDesign) {
    val dens = LocalDensity.current.density.coerceAtMost(3f)
    val lang = Lang.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val total = maxWidth.value
        val sm = 150f.coerceAtMost((total - 12f) / 2.1f)
        val md = (total - 12f - sm).coerceAtLeast(sm)
        val now = remember { System.currentTimeMillis() }
        val sample = remember(d.kind, lang) { WRotation.current(WContent.categories(d.kind), 72, now, 77) }
        val bmps = remember(d, lang, dens, sm, md) {
            WKinds.staticCountdown = true
            val a = WKinds.custom(d, sm, sm, dens, WSize.small, now, sample).bitmap
            val b = WKinds.custom(d, md, sm, dens, WSize.medium, now, sample).bitmap
            WKinds.staticCountdown = false
            a to b
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(bmps.first.asImageBitmap(), null, Modifier.size(sm.dp))
            Image(bmps.second.asImageBitmap(), null, Modifier.width(md.dp).height(sm.dp))
        }
    }
}
