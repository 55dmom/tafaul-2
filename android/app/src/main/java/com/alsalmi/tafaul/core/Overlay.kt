package com.alsalmi.tafaul

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Haptics {
    fun tap(v: View? = null) { v?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    fun long(v: View? = null) { v?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    /** A firmer tick (tasbeeh count, success). */
    fun tick(ctx: Context = App.ctx, strong: Boolean = false) {
        runCatching {
            val vib = ctx.getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 29) vib.vibrate(VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK))
            else vib.vibrate(VibrationEffect.createOneShot(if (strong) 40 else 15, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}

/** Global bottom sheet / dialog / toast host (rendered by MainActivity). */
object Sheets {
    val sheet = mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
    val floating = mutableStateOf(false)   // b76: floating capsules, no container box
    val dialog = mutableStateOf<DialogSpec?>(null)
    val toast = mutableStateOf<String?>(null)
    /** Show a modal bottom sheet. Close with Sheets.close(). */
    fun show(content: @Composable ColumnScope.() -> Unit) { floating.value = false; sheet.value = content }
    fun showFloating(content: @Composable ColumnScope.() -> Unit) { floating.value = true; sheet.value = content }
    fun close() { sheet.value = null; floating.value = false }
    fun confirm(title: String, text: String? = null, confirm: String = L("تأكيد"), destructive: Boolean = false, cancel: String = L("إلغاء"), onConfirm: () -> Unit) {
        dialog.value = DialogSpec(title, text, confirm, cancel, destructive, onConfirm)
    }
    fun alert(title: String, text: String? = null) { dialog.value = DialogSpec(title, text, L("حسناً"), null, false) {} }
    fun toast(t: String) { toast.value = t }
}
data class DialogSpec(val title: String, val text: String?, val confirm: String, val cancel: String?, val destructive: Boolean, val onConfirm: () -> Unit)

/** Decoration image from assets/decor (or an absolute file path from a downloaded pack). */
object DecorImages {
    private val cache = HashMap<String, ImageBitmap?>()
    fun bitmap(name: String): android.graphics.Bitmap? = runCatching {
        if (name.startsWith("/")) android.graphics.BitmapFactory.decodeFile(name)
        else App.ctx.assets.open("decor/${name.removeSuffix(".png")}.png").use { android.graphics.BitmapFactory.decodeStream(it) }
    }.getOrNull()
    fun get(name: String): ImageBitmap? = synchronized(cache) { cache.getOrPut(name) { bitmap(name)?.asImageBitmap() } }
}

@Composable
fun DecorImage(name: String, modifier: Modifier = Modifier, tint: Color? = null) {
    val b = remember(name) { DecorImages.get(name) } ?: return
    Image(b, null, modifier, contentScale = ContentScale.Fit, colorFilter = tint?.let { ColorFilter.tint(it) })
}

/** Tiled occasion pattern behind content (ThemedBackground). */
@Composable
fun DecorPatternLayer() {
    val t = tt()
    val name = t.decor?.pattern ?: return
    val img = remember(name) { DecorImages.get(name) } ?: return
    val tint = if (t.dark) Color.White else t.accent
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().alpha(t.decor.patternOpacity * (if (t.dark) 1.2f else 1f))) {
        val tile = 96.dp.toPx()
        var y = 0f
        while (y < size.height) { var x = 0f; while (x < size.width) {
            drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt()), dstSize = androidx.compose.ui.unit.IntSize(tile.toInt(), tile.toInt()), colorFilter = ColorFilter.tint(tint))
            x += tile }; y += tile }
    }
}

/** Themed icon lookup (port of ThemeIconSets / InScreenIcons): decor.icons[tile] → "in:<sf>" → null (use default). */
object ThemeIcons {
    fun lookup(decor: DecorSet?, tileId: String?, icon: String): String? {
        val m = decor?.icons ?: return null
        if (tileId != null) m[tileId]?.let { return it }
        m["in:$icon"]?.let { return it }
        m["row:$icon"]?.let { return it }
        return null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlayHost() {
    val t = tt()
    val sheet = Sheets.sheet.value
    if (sheet != null) {
        ModalBottomSheet(onDismissRequest = { Sheets.close() }, tonalElevation = 1.dp, scrimColor = Color.Black.copy(alpha = (Prefs.int("cat.blur35", 35).coerceIn(0, 60) / 100f * 1.4f).coerceAtMost(0.65f)), containerColor = if (Sheets.floating.value) Color.Transparent else if (t.dark) Color(0xFF15191F) else Color(0xFFF7F7F9), dragHandle = if (Sheets.floating.value) null else { { BottomSheetDefaults.DragHandle() } }, contentColor = t.fg) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { sheet() }
        }
    }
    val d = Sheets.dialog.value
    if (d != null) {
        AlertDialog(
            onDismissRequest = { Sheets.dialog.value = null },
            containerColor = if (t.dark) Color(0xFF1C2128) else Color.White,
            title = { Txt(d.title, size = 18.sp, weight = FontWeight.Bold) },
            text = d.text?.let { { Txt(it, size = 15.sp, color = t.sub) } },
            confirmButton = { TextButton({ Sheets.dialog.value = null; d.onConfirm() }) { Txt(d.confirm, color = if (d.destructive) Color(0xFFE5484D) else t.accent, weight = FontWeight.Bold) } },
            dismissButton = d.cancel?.let { { TextButton({ Sheets.dialog.value = null }) { Txt(it, color = t.sub) } } },
        )
    }
    val toast = Sheets.toast.value
    if (toast != null) {
        LaunchedEffect(toast) { kotlinx.coroutines.delay(2200); Sheets.toast.value = null }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 112.dp), contentAlignment = Alignment.BottomCenter) {   // v5.1.1: above the tab bar on phones with on-screen buttons
            Txt(toast, Modifier.background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(50)).padding(horizontal = 18.dp, vertical = 10.dp), color = Color.White, size = 14.sp, align = TextAlign.Center)
        }
    }
    CelebrationLayer()
}
