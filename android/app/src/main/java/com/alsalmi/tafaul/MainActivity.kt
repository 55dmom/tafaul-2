package com.alsalmi.tafaul

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.init(this)
        enableEdgeToEdge()
        handle(intent)
        if (Build.VERSION.SDK_INT >= 33 && (!Prefs.bool("perm.notif.asked") || (Adhan.on && !Prefs.bool("perm.notif.adhan") && !PNotif.enabled))) {
            Prefs.setBool("perm.notif.asked", true); Prefs.setBool("perm.notif.adhan", true)
            runCatching { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7) }
        }
        setContent { Root() }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    override fun onResume() {
        super.onResume(); AppHooks.foreground(this); Reminders.rearm(this)
        // v4.8: usage time (anonymous seconds)
        if (!SafeMode.active && android.os.Build.FINGERPRINT != "robolectric") runCatching { SessionClock.began() }
        // v5.3: Wi-Fi download of every tasbeeh scene (resumable) + the server city list for prayer times (cached for offline)
        if (!SafeMode.active && android.os.Build.FINGERPRINT != "robolectric") { runCatching { TsbPrefetch.onForeground(this) }; runCatching { PCities.refresh() } }
    }
    override fun onStop() { super.onStop(); runCatching { SessionClock.ended() } }

    private fun handle(i: Intent?) {
        i ?: return
        i.getStringExtra("act")?.let { a -> Reminders.actions[a]?.invoke(this, i.getStringExtra("notif") ?: "", i.getStringExtra("extra")) }
        i.getStringExtra("route")?.let { Nav.go(it, i.getStringExtra("arg")) }
        i.data?.let { u -> if (u.scheme == "tafaul") { val h = u.host ?: ""; Nav.go(h, u.lastPathSegment); } }
        AppHooks.onIntent.forEach { runCatching { it(this, i) } }
    }
}

/** Root: theme + direction + splash → (welcome) → tabs. */
@Composable
fun Root() {
    Prefs.watch()
    val sysDark = isSystemInDarkTheme()
    val dark = when (ThemeStore.appearance) { Appearance.auto -> sysDark; Appearance.light -> false; Appearance.dark -> true }
    val theme = TTheme.resolve(dark, RootState.category.value)
    CappedFontScale { CompositionLocalProvider(LocalTT provides theme, LocalLayoutDirection provides Lang.direction) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = theme.accent) else lightColorScheme(primary = theme.accent)) {
            var splash by remember { mutableStateOf(RootState.showSplash) }
            LaunchedEffect(Unit) { if (splash) { delay(1800); splash = false; RootState.showSplash = false } }
            Box(Modifier.fillMaxSize()) {
                when {
                    splash -> SplashView()
                    !Prefs.bool("pf.done") -> ProfileOnboarding { Prefs.setBool("pf.done", true) }
                    else -> MainTabs()
                }
                OverlayHost()
            }
        }
    } }
}

object RootState {
    var showSplash = true
    /** Category of the phrase on Home (byCategory palette follows it). */
    val category = mutableStateOf(Category.adhkar)
    /** Full-screen readers (Mushaf page mode) hide the tab bar. */
    val hideTabBar = mutableStateOf(false)
    /** v5.1.1: screens that called HideTabBar() and are still on screen. */
    val tabBarHiders = androidx.compose.runtime.mutableIntStateOf(0)
}

@Composable
fun MainTabs() {
    val tab = Nav.tab.value
    val stack = Nav.stack(tab)
    val bar = NavCfg.tabs
    BackHandler(enabled = stack.isNotEmpty() || tab != NavCfg.homeTab) { Nav.back() }
    LaunchedEffect(Unit) { Nav.start() }
    // v4.8.1: the dashboard removed the tab we are on (e.g. «صفحات» hidden) → go to the bar's home tab
    LaunchedEffect(bar) { val cur = Nav.tab.value; if (cur !in bar && cur != "home" && stack.isEmpty()) Nav.tab.value = NavCfg.homeTab; if (cur == "home" && "home" !in bar && stack.isEmpty()) Nav.tab.value = NavCfg.homeTab }
    Box(Modifier.fillMaxSize()) {
        val top = stack.lastOrNull()
        AnimatedContent(targetState = tab to top, transitionSpec = {
            fadeIn(androidx.compose.animation.core.tween(140)) togetherWith
            fadeOut(androidx.compose.animation.core.tween(90))
        }, label = "nav") { (t, r) ->
            if (r == null) TabRoot(t) else RouteScreen(r)
        }
        if (!RootState.hideTabBar.value && RootState.tabBarHiders.intValue == 0) TabBar(Modifier.align(Alignment.BottomCenter))
    }
}

/** Tab bar (RTL right→left) — original liquid glass: floating transparent capsule, glass selection lens
 *  that slides and stretches elastically between tabs (tap or drag), thin bright rim, no coloured glow.
 *  «تأثير الزجاج الشفاف» respected: off = solid theme-coloured capsule. */
@Composable
fun TabBar(modifier: Modifier = Modifier) {
    val t = tt()
    val items = NavCfg.tabs.map { Triple(it, NavCfg.label(it), NavCfg.icon(it)) }
    val shape = RoundedCornerShape(34.dp)
    val inactiveColor = if (t.dark) Color.White.copy(alpha = 0.88f) else Color(0xFF1A1D22)
    val selIdx = items.indexOfFirst { it.first == Nav.tab.value }.coerceAtLeast(0)
    val rtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // lens position in visual cells from the left (RTL: first tab sits at the right)
    val targetCell = if (rtl) (items.size - 1 - selIdx).toFloat() else selIdx.toFloat()
    val lensCell by animateFloatAsState(targetCell, spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow), label = "lens")
    val stretch = 1f + minOf(kotlin.math.abs(targetCell - lensCell), 1f) * 0.18f

    BoxWithConstraints(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(66.dp)
            .shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = if (t.dark) 0.38f else 0.16f), spotColor = Color.Black.copy(alpha = if (t.dark) 0.38f else 0.16f))
            .clip(shape)
            .background(
                if (t.glass) Brush.verticalGradient(
                    if (t.dark) listOf(Color(0xD019202B), Color(0xBA0F141C))
                    else listOf(Color(0xE2FFFFFF), Color(0xC6EFF4FA)),
                ) else Brush.verticalGradient(
                    listOf(if (t.dark) Color(0xFF1B1E24) else Color.White, if (t.dark) Color(0xFF14161A) else Color(0xFFF4F4F6)),
                )
            )
            .then(
                if (t.glass) Modifier.background(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (t.dark) 0.11f else 0.35f), Color.Transparent))
                ) else Modifier
            )
            .border(
                0.9.dp,
                Brush.verticalGradient(
                    if (t.glass) listOf(Color.White.copy(alpha = if (t.dark) 0.40f else 0.94f), Color.White.copy(alpha = if (t.dark) 0.08f else 0.24f))
                    else listOf(Color.White.copy(alpha = if (t.dark) 0.14f else 0.80f), Color.Black.copy(alpha = 0.06f))
                ),
                shape,
            )
            .pointerInput(items.size, rtl) {
                detectHorizontalDragGestures { change, _ ->
                    val cellW = (size.width.toFloat() / items.size).coerceAtLeast(1f)
                    var idx = (change.position.x / cellW).toInt()
                    if (rtl) idx = items.size - 1 - idx
                    idx = idx.coerceIn(0, items.size - 1)
                    if (Nav.tab.value != items[idx].first) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        Nav.selectTab(items[idx].first)
                    }
                }
            }
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        val cellW = (maxWidth - 12.dp) / items.size
        // glass selection lens behind the cells
        Box(
            Modifier
                .offset(x = cellW * lensCell)
                .width(cellW)
                .fillMaxHeight()
                .scale(scaleX = stretch, scaleY = 1f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    if (t.glass) Brush.verticalGradient(
                        if (t.dark) listOf(t.accent.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f))
                        else listOf(Color.White.copy(alpha = 0.78f), t.accent.copy(alpha = 0.14f)),
                    ) else Brush.verticalGradient(
                        listOf(t.accent.copy(alpha = if (t.dark) 0.18f else 0.11f), t.accent.copy(alpha = if (t.dark) 0.08f else 0.05f)),
                    )
                )
                .border(
                    0.8.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (t.dark) 0.45f else 0.95f), Color.White.copy(alpha = 0.10f))),
                    RoundedCornerShape(28.dp),
                ),
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            for ((id, label, icon) in items) {
                val sel = Nav.tab.value == id
                val themed = ThemeIcons.lookup(t.decor, "tab:$id", icon)
                val iconScale by animateFloatAsState(if (sel) 1.05f else 1f, androidx.compose.animation.core.tween(140), label = "iconScale")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).then(clickMod({ Nav.selectTab(id) })),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (id == "home") {
                        Box(
                            Modifier.size(34.dp).scale(iconScale).shadow(3.dp, CircleShape).clip(CircleShape).background(t.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (themed?.startsWith("img:") == true) DecorImage(themed.removePrefix("img:"), Modifier.size(19.dp))
                            else PIcon(themed ?: icon, Color.White, 19.dp, fill = true)
                        }
                        Spacer(Modifier.height(2.dp))
                    } else {
                        Box(Modifier.scale(iconScale)) {
                            if (themed?.startsWith("img:") == true) DecorImage(themed.removePrefix("img:"), Modifier.size(23.dp))
                            else PIcon(themed ?: icon, if (sel) t.accent else inactiveColor, 24.dp, fill = true)
                        }
                        Spacer(Modifier.height(3.dp))
                    }
                    FixedFontScale {
                        Txt(
                            label, Modifier.padding(horizontal = 2.dp),
                            size = if (label.length > 9) 9.sp else 10.sp,
                            weight = if (sel) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (sel) t.accent else inactiveColor,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false, align = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** Splash: icon, «تفاؤل», «تطوير السالمي», the dua line and © (port of SplashView). */
@Composable
fun SplashView() {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.mipmap.ic_launcher_bg), null, Modifier.size(112.dp).clip(RoundedCornerShape(26.dp)))
            Spacer(Modifier.height(6.dp))
            Txt("تفاؤل", size = 34.sp, weight = FontWeight.ExtraBold, color = Color.White)
            Txt(if (Lang.rtl) "تطوير السالمي" else L("تطوير السالمي"), size = 16.sp, weight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
            Txt("اللهم اكتب له الأجر والثواب 🤲", size = 14.sp, color = Color.White.copy(alpha = 0.75f), align = TextAlign.Center)
            Txt(L("© {0} جميع الحقوق محفوظة", Lang.digits("2026")), size = 12.sp, weight = FontWeight.Medium, color = Color.White.copy(alpha = 0.55f))
        }
    }
}
