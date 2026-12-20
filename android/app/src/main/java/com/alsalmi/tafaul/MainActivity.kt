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
            (fadeIn(androidx.compose.animation.core.tween(220)) + slideInHorizontally(androidx.compose.animation.core.tween(280)) { it / 14 } + scaleIn(androidx.compose.animation.core.tween(280), initialScale = 0.985f)) togetherWith
            (fadeOut(androidx.compose.animation.core.tween(140)) + slideOutHorizontally(androidx.compose.animation.core.tween(200)) { -it / 18 } + scaleOut(androidx.compose.animation.core.tween(200), targetScale = 0.99f))
        }, label = "nav") { (t, r) ->
            if (r == null) TabRoot(t) else RouteScreen(r)
        }
        if (!RootState.hideTabBar.value && RootState.tabBarHiders.intValue == 0) TabBar(Modifier.align(Alignment.BottomCenter))
    }
}

/** Tab bar (RTL right→left): الإقلاع • أذكاري • الرئيسية (golden circle + label) • دعائي • الإعدادات — v1 floating glass capsule. */
@Composable
fun TabBar(modifier: Modifier = Modifier) {
    val t = tt()
    val items = NavCfg.tabs.map { Triple(it, NavCfg.label(it), NavCfg.icon(it)) }
    val shape = RoundedCornerShape(34.dp)
    val glassBg = if (t.dark) Color(0xFF14161A).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.94f)
    val rimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (t.dark) 0.28f else 0.95f),
            Color.White.copy(alpha = if (t.dark) 0.08f else 0.18f),
        )
    )
    val activePillBg = if (t.dark) Color.Black.copy(alpha = 0.56f) else t.accent.copy(alpha = 0.14f)
    val inactiveColor = if (t.dark) Color.White else Color(0xFF1A1D22)

    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(66.dp)
            .shadow(20.dp, shape, ambientColor = Color.Black.copy(alpha = 0.42f), spotColor = Color.Black.copy(alpha = 0.42f))
            .clip(shape)
            .background(glassBg)
            .border(1.dp, rimBrush, shape)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((id, label, icon) in items) {
            val sel = Nav.tab.value == id
            val themed = ThemeIcons.lookup(t.decor, "tab:$id", icon)
            val pillShape = RoundedCornerShape(28.dp)
            val pillBg by animateColorAsState(if (sel) activePillBg else Color.Transparent, spring(stiffness = Spring.StiffnessMediumLow), label = "pill")
            val iconScale by animateFloatAsState(if (sel) 1.14f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "iconScale")
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(pillBg)
                    .then(if (sel) Modifier.border(0.7.dp, t.accent.copy(alpha = 0.35f), pillShape) else Modifier)
                    .then(clickMod({ Nav.selectTab(id) })),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (id == "home") {
                    Box(
                        Modifier.size(34.dp).scale(iconScale).shadow(if (sel) 9.dp else 5.dp, CircleShape, ambientColor = t.accent.copy(alpha = 0.5f), spotColor = t.accent.copy(alpha = 0.5f)).clip(CircleShape).background(Brush.linearGradient(listOf(t.accent, t.accent.copy(alpha = 0.78f)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (themed?.startsWith("img:") == true) DecorImage(themed.removePrefix("img:"), Modifier.size(19.dp))
                        else PIcon(themed ?: icon, Color.White, 19.dp, fill = true)
                    }
                    Spacer(Modifier.height(2.dp))
                    FixedFontScale {
                        Txt(
                            label, Modifier.padding(horizontal = 2.dp),
                            size = if (label.length > 9) 9.sp else 10.sp,
                            weight = if (sel) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (sel) t.accent else inactiveColor,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false, align = TextAlign.Center,
                        )
                    }
                } else {
                    Box(Modifier.scale(iconScale).offset(y = if (sel) (-1).dp else 0.dp)) {
                        if (themed?.startsWith("img:") == true) DecorImage(themed.removePrefix("img:"), Modifier.size(23.dp))
                        else PIcon(themed ?: icon, if (sel) t.accent else inactiveColor, 24.dp, fill = true)
                    }
                    Spacer(Modifier.height(3.dp))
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
                Box(Modifier.padding(top = 1.dp).size(4.dp).clip(CircleShape).background(if (sel) t.accent else Color.Transparent))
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
