package com.alsalmi.tafaul

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ============================== UI KIT ==============================
 * Use these everywhere so all screens look like one app (and like the iPhone version).
 * Text: always Txt() for UI strings (emoji → icons). Religious text: material3 Text with Fonts.quran/AppFont.
 * Icons: PIcon(name = Phosphor or iOS SF name, tint) and TileIcon(name, colorKey) for pastel squares.
 */

/** Bottom padding every scrolling screen needs so content clears the floating tab bar.
 *  v5.1.1 (vc66): + the system navigation bar. The bar sits ABOVE the 3-button / gesture bar (Huawei, Samsung…), so a fixed 104 dp
 *  left the last lines of every list under the tab bar on phones with on-screen buttons. */
val TabBarSpace: Dp
    @Composable get() = 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()   // bar sits lower still (66 - 6 + air)

/** v5.1.1: full-screen screens with their own bottom controls (Mushaf reader, «وضع الحفظ», kids mode) hide the floating tab bar
 *  while they are on screen. A counter, so two screens crossing in the navigation animation never leave it in the wrong state. */
@Composable
fun HideTabBar() {
    DisposableEffect(Unit) {
        RootState.tabBarHiders.intValue++
        onDispose { RootState.tabBarHiders.intValue = (RootState.tabBarHiders.intValue - 1).coerceAtLeast(0) }
    }
}

/** v5.1.1: the app's text follows the phone's font size up to ×1.15 (Huawei «كبير»). Larger system sizes overflowed fixed rows
 *  (tab bar, buttons, cards) and made lines run into each other. */
const val MAX_FONT_SCALE = 1.15f
/** v5.1.1: compact fixed-height rows (tab bar, category chips) keep their designed text size whatever the phone's font size. */
@Composable
fun FixedFontScale(content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    if (d.fontScale == 1f) { content(); return }
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1f)) { content() }
}
@Composable
fun CappedFontScale(content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    if (d.fontScale <= MAX_FONT_SCALE) { content(); return }
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, MAX_FONT_SCALE)) { content() }
}

/** Themed gradient background + optional occasion pattern. */
@Composable
fun ThemedBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val t = tt()
    Box(modifier.fillMaxSize().background(Brush.linearGradient(t.bg, start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)))) {
        DecorPatternLayer()
        content()
    }
}

/** Card: solid theme colour, or "liquid glass" (translucent + light rim) when «تأثير الزجاج الشفاف» is on. */
@Composable
fun GCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    corner: Dp = 22.dp,
    tint: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = tt()
    val shape = RoundedCornerShape(corner)
    val fill: Brush = when {
        tint != null -> Brush.linearGradient(listOf(tint.copy(alpha = if (t.dark) 0.30f else 0.18f), tint.copy(alpha = if (t.dark) 0.16f else 0.08f)))
        t.glass -> Brush.linearGradient(if (t.dark) listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.02f)) else listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.14f)))
        else -> Brush.linearGradient(listOf(if (t.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.86f), if (t.dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.78f)))
    }
    val rim = if (t.glass) Brush.linearGradient(listOf(Color.White.copy(alpha = if (t.dark) 0.45f else 0.95f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = if (t.dark) 0.20f else 0.5f)))
              else Brush.linearGradient(listOf(t.cardStroke, t.cardStroke))
    Column(
        modifier
            .then(if (t.glass) Modifier.shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f)) else Modifier)
            .clip(shape)
            .background(fill)
            .border(BorderStroke(if (t.glass) 1.2.dp else 0.8.dp, rim), shape)
            .then(clickMod(onClick, onLongClick))
            .padding(padding),
        content = content,
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun clickMod(onClick: (() -> Unit)?, onLongClick: (() -> Unit)? = null): Modifier {
    if (onClick == null && onLongClick == null) return Modifier
    val view = LocalView.current
    return Modifier.combinedClickable(onClick = { Haptics.tap(view); onClick?.invoke() }, onLongClick = onLongClick?.let { { Haptics.long(view); it() } })
}

/** Standard screen: themed background, top bar (back / title with themed icon / actions), scrolling column. */
@Composable
fun Screen(
    title: String,
    icon: String? = null,
    iconColor: String = "teal",
    back: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    scroll: Boolean = true,
    padding: Dp = 16.dp,
    spacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    ThemedBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(title, icon, iconColor, back && Nav.depth > 0, actions)
            val col = Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = padding)
            Column(col, verticalArrangement = Arrangement.spacedBy(spacing)) {
                Spacer(Modifier.height(4.dp))
                content()
                if (scroll) Spacer(Modifier.height(TabBarSpace))
            }
        }
    }
}

@Composable
fun TopBar(title: String, icon: String? = null, iconColor: String = "teal", showBack: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    val t = tt()
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showBack) RoundIconButton("caret-left", onClick = { Nav.back() }) else Spacer(Modifier.width(8.dp))
        Spacer(Modifier.width(6.dp))
        if (icon != null) { ThemedGlyph(icon, iconColor, 26.dp); Spacer(Modifier.width(8.dp)) }
        Txt(title, Modifier.weight(1f), size = 21.sp, weight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

/** Round translucent icon button (toolbar actions). */
@Composable
fun RoundIconButton(icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null, size: Dp = 38.dp) {
    val t = tt()
    Box(modifier.size(size).clip(CircleShape).background(t.soft).then(clickMod(onClick)), contentAlignment = Alignment.Center) {
        PIcon(icon, tint ?: t.fg, size * 0.52f)
    }
}

/** An icon that follows the active occasion theme («in:<sf>» / tile ids), else the plain coloured icon. */
@Composable
fun ThemedGlyph(icon: String, colorKey: String = "teal", size: Dp = 22.dp, tileId: String? = null) {
    val t = tt()
    val themed = ThemeIcons.lookup(t.decor, tileId, icon)
    if (themed != null && themed.startsWith("img:")) DecorImage(themed.removePrefix("img:"), Modifier.size(size))
    else PIcon(themed ?: icon, IcoColors.fg(colorKey, t.dark), size)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, icon: String? = null, color: String = "teal") {
    Row(modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { ThemedGlyph(icon, color, 18.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, size = 15.sp, weight = FontWeight.Bold, color = tt().sub)
    }
}

/** Settings-style row: solid tile icon · title/subtitle · trailing (default chevron when clickable). */
@Composable
fun ListRow(
    title: String,
    icon: String? = null,
    iconColor: String = "teal",
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    tileId: String? = null,
) {
    val t = tt()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(clickMod(onClick)).padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { ThemedTile(icon, iconColor, 36.dp, tileId); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Txt(title, size = 16.sp, weight = FontWeight.SemiBold)
            if (subtitle != null) Txt(subtitle, size = 13.sp, color = t.sub)
        }
        if (trailing != null) trailing() else if (onClick != null) PIcon("caret-right", t.sub, 16.dp)
    }
}

/** Tile icon that follows the occasion theme (v4.9.6: iOS-style solid colour + white glyph). */
@Composable
fun ThemedTile(icon: String, colorKey: String, size: Dp = 44.dp, tileId: String? = null) {
    val t = tt()
    val themed = ThemeIcons.lookup(t.decor, tileId, icon)
    if (themed != null && themed.startsWith("img:")) {
        Prefs.watch()
        Box(Modifier.size(size).background(if (IconStyle.solid) IcoColors.solidBrush(colorKey, t.dark) else IcoColors.tintBrush(colorKey, t.dark), RoundedCornerShape(size * 0.294f)), contentAlignment = Alignment.Center) { DecorImage(themed.removePrefix("img:"), Modifier.size(size * 0.62f)) }
    } else TileIcon(themed ?: icon, colorKey, size)
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: String? = null, iconColor: String = "teal", enabled: Boolean = true) {
    ListRow(title, icon, iconColor, subtitle, onClick = if (enabled) ({ onChange(!checked) }) else null, trailing = { TSwitch(checked, onChange, enabled) })
}

@Composable
fun TSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val t = tt()
    Switch(checked, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = t.accent, checkedThumbColor = t.onAccent, uncheckedTrackColor = t.soft, uncheckedBorderColor = t.divider))
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null, enabled: Boolean = true, color: Color? = null) {
    val t = tt()
    val bg = color ?: t.accent
    Row(
        modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(16.dp)).background(if (enabled) bg else bg.copy(alpha = 0.35f)).then(if (enabled) clickMod(onClick) else Modifier).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (color != null) Color.White else t.onAccent
        if (icon != null) { PIcon(icon, fg, 20.dp); Spacer(Modifier.width(8.dp)) }
        Txt(text, size = 16.sp, weight = FontWeight.Bold, color = fg, align = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null, enabled: Boolean = true) {
    val t = tt()
    Row(
        modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(t.soft).border(1.dp, t.divider, RoundedCornerShape(14.dp)).then(if (enabled) clickMod(onClick) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { PIcon(icon, t.accent, 18.dp); Spacer(Modifier.width(8.dp)) }
        Txt(text, size = 15.sp, weight = FontWeight.SemiBold, color = if (enabled) t.fg else t.sub)
    }
}

/** Chip / pill (selectable). */
@Composable
fun Pill(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null, icon: String? = null, modifier: Modifier = Modifier) {
    val t = tt()
    Row(
        modifier.clip(RoundedCornerShape(50)).background(if (selected) t.accent else t.soft).then(clickMod(onClick)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { PIcon(icon, if (selected) t.onAccent else t.accent, 16.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, size = 14.sp, weight = FontWeight.SemiBold, color = if (selected) t.onAccent else t.fg, maxLines = 1)
    }
}

/** Segmented control. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val t = tt()
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.soft).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            // b76: liquid lens — colour flows and the pill springs, no screen blur
            val lens by animateColorAsState(if (i == selected) (if (t.dark) Color.White.copy(alpha = 0.18f) else Color.White) else Color.Transparent, spring(dampingRatio = 0.68f, stiffness = 220f), label = "lens")
            val pop by animateFloatAsState(if (i == selected) 1f else 0.96f, spring(dampingRatio = 0.68f, stiffness = 220f), label = "lensPop")
            Box(
                Modifier.weight(1f).scale(pop).clip(RoundedCornerShape(11.dp)).background(lens)
                    .then(clickMod({ onSelect(i) })).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(o, size = 14.sp, weight = if (i == selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, color = if (i == selected) t.fg else t.sub) }
        }
    }
}

/** Progress ring with centred content. */
@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier, size: Dp = 120.dp, stroke: Dp = 10.dp, color: Color? = null, track: Color? = null, content: @Composable BoxScope.() -> Unit = {}) {
    val t = tt()
    val c = color ?: t.accent
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            drawArc(track ?: t.soft, 0f, 360f, false, style = Stroke(stroke.toPx()))
            drawArc(c, -90f, 360f * progress.coerceIn(0f, 1f), false, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
        }
        content()
    }
}

/** Horizontal progress bar. */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 8.dp, color: Color? = null) {
    val t = tt()
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(t.soft)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color ?: t.accent))
    }
}

/** − value + stepper. */
@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, label: String? = null) {
    val t = tt()
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton("minus", { if (value > range.first) onChange(value - 1) }, size = 34.dp)
        Txt(label ?: Lang.num(value), Modifier.widthIn(min = 44.dp).padding(horizontal = 8.dp), size = 16.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        RoundIconButton("plus", { if (value < range.last) onChange(value + 1) }, size = 34.dp)
    }
}

/** A row showing a time that opens the system time picker. */
@Composable
fun TimeRow(title: String, hour: Int, minute: Int, onChange: (Int, Int) -> Unit, icon: String? = "clock", iconColor: String = "blue", enabled: Boolean = true) {
    val ctx = LocalContext.current
    ListRow(title, icon, iconColor, onClick = if (enabled) ({ TimePickerDialog(ctx, { _, h, m -> onChange(h, m) }, hour, minute, false).show() }) else null,
        trailing = { Txt(Fmt.time(hour, minute), size = 15.sp, weight = FontWeight.SemiBold, color = tt().accent) })
}

/** Thin divider. */
@Composable fun Hr(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(0.8.dp).background(tt().divider))

/** Empty state: big pastel icon + title + subtitle. */
@Composable
fun EmptyState(icon: String, color: String, title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ThemedTile(icon, color, 72.dp)
        Txt(title, size = 18.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        if (subtitle != null) Txt(subtitle, size = 14.sp, color = tt().sub, align = TextAlign.Center)
    }
}

/** Text input styled for the theme. */
@Composable
fun TField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1) {
    val t = tt()
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        placeholder = { Txt(placeholder, color = t.sub, size = 15.sp) },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.accent, unfocusedBorderColor = t.divider, focusedTextColor = t.fg, unfocusedTextColor = t.fg, cursorColor = t.accent, focusedContainerColor = t.soft, unfocusedContainerColor = t.soft),
    )
}

/** Formatting helpers. */
object Fmt {
    fun time(h: Int, m: Int): String {
        val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }
        return time(cal.time)
    }
    fun time(d: java.util.Date): String = java.text.SimpleDateFormat(if (Lang.current == AppLang.ar || Lang.current == AppLang.ur) "h:mm a" else "h:mm a", Lang.numberLocale()).format(d)
    fun date(d: java.util.Date, pattern: String = "d MMMM yyyy"): String = java.text.SimpleDateFormat(pattern, Lang.numberLocale()).format(d)
}
