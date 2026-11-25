package com.alsalmi.tafaul

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

/** Celebration centre (port of App/Celebration.swift): confetti + synthesized pop + popup with a short verified dhikr/dua. */
object Celebrate {
    class Item(val title: String, val subtitle: String?, val reward: Phrase?, val start: Long = System.nanoTime(), val pieces: List<Piece> = Piece.make())
    val item = mutableStateOf<Item?>(null)
    private var after: (() -> Unit)? = null

    fun fire(title: String, subtitle: String? = null, withReward: Boolean = true) {
        after = null
        item.value = Item(title, subtitle, if (withReward) Phrases.rewards.randomOrNull() else null)
        PopSound.play(); Haptics.tick(strong = true)
    }
    /** Runs once the popup is closed. */
    fun then(f: () -> Unit) { after = f }
    fun dismiss() { item.value = null; after?.let { after = null; it() } }

    class Piece(val x: Float, val y: Float, val vx: Float, val vy: Float, val spin: Float, val flip: Float, val w: Float, val h: Float, val color: Color, val delay: Float, val circle: Boolean) {
        companion object {
            private val colors = listOf(Color.Red, Color(0xFFFF9500), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF32ADE6), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF2D55), Color(0xFFFACC66))
            fun make(n: Int = 140): List<Piece> { val r = java.util.Random(); fun rf(a: Float, b: Float) = a + r.nextFloat() * (b - a)
                return List(n) { i -> val burst = i % 3 != 0
                    Piece(if (burst) rf(0.35f, 0.65f) else rf(0f, 1f), if (burst) 0.42f else rf(-0.25f, -0.02f), if (burst) rf(-0.55f, 0.55f) else rf(-0.06f, 0.06f),
                        if (burst) rf(-1.25f, -0.55f) else rf(0.12f, 0.3f), rf(-9f, 9f), rf(3f, 11f), rf(7f, 12f), rf(11f, 19f), colors[i % colors.size], if (burst) rf(0f, 0.12f) else rf(0f, 0.9f), i % 9 == 0) } }
        }
    }
}

object PopSound {
    private val pcm: ShortArray by lazy { make() }
    fun play() { runCatching {
        val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        t.write(pcm, 0, pcm.size); t.setVolume(0.9f); t.play()
        Thread { Thread.sleep(900); runCatching { t.release() } }.start()
    } }
    private fun make(): ShortArray {
        val rate = 44100.0; val n = (rate * 0.55).toInt(); val rng = SplitMix64(7)
        fun noise() = (((rng.next() ushr 1) % 20001).toDouble() / 10000.0) - 1.0
        val s = DoubleArray(n); var phase = 0.0
        for (i in 0 until (rate * 0.09).toInt()) { val t = i / rate; val f = 160 + 900 * exp(-t * 45); phase += 2 * PI * f / rate; s[i] += sin(phase) * exp(-t * 38) * 0.9 }
        var lp = 0.0
        for (i in 0 until n) { val t = i / rate; lp += (noise() - lp) * 0.35; s[i] += lp * min(1.0, t / 0.004) * exp(-t * 11) * 0.55 }
        for (k in 0 until 14) { val start = (rate * (0.06 + k * 0.028 + ((rng.next() ushr 1) % 100) / 9000.0)).toInt(); val len = (rate * 0.006).toInt(); val amp = 0.35 * exp(-k * 0.12)
            for (j in 0 until len) if (start + j < n) s[start + j] += noise() * amp * (1 - j.toDouble() / len) }
        val peak = s.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        return ShortArray(n) { (max(-1.0, min(1.0, s[it] / peak * 0.92)) * 32767).toInt().toShort() }
    }
}

@Composable
fun CelebrationLayer() {
    val item = Celebrate.item.value ?: return
    val t = tt()
    val clock = remember(item) { mutableLongStateOf(0L) }
    LaunchedEffect(item) { while (true) { withFrameNanos { clock.longValue = it } } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(remember { MutableInteractionSource() }, null) { Celebrate.dismiss() }, contentAlignment = Alignment.Center) {
        GCard(Modifier.padding(horizontal = 28.dp).fillMaxWidth(), corner = 32.dp, padding = PaddingValues(22.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TileIcon("confetti", "gold", 72.dp)
                Txt(item.title, size = 24.sp, weight = FontWeight.ExtraBold, align = TextAlign.Center)
                if (item.subtitle != null) Txt(item.subtitle, size = 15.sp, weight = FontWeight.SemiBold, color = t.sub, align = TextAlign.Center)
                item.reward?.let { r ->
                    Column(Modifier.fillMaxWidth().background(t.soft, RoundedCornerShape(20.dp)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(if (r.kind == Kind.dua) L("دعاء") else L("ذكر"))
                        Text(r.text, color = t.fg, fontSize = AppFont.current.size(21f), fontFamily = AppFont.current.family, textAlign = TextAlign.Center, lineHeight = 34.sp)
                        TranslationBlock(r.trKey, 14f, center = true)
                        r.source?.let { Text(it, color = t.sub, fontSize = 12.sp) }
                    }
                }
                PrimaryButton("الحمد لله", { Celebrate.dismiss() }, Modifier.fillMaxWidth())
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val tsec = ((clock.longValue - item.start).coerceAtLeast(0)) / 1e9f
            val fade = ((4.2f - tsec) / 0.8f).coerceIn(0f, 1f)
            if (fade <= 0f) return@Canvas
            for (p in item.pieces) {
                val tt2 = tsec - p.delay; if (tt2 <= 0) continue
                val k = 2.6f; val vt = 0.2f; val decay = (1 - exp(-k * tt2)) / k
                val x = p.x + p.vx * decay + sin(tt2 * 1.7f + p.flip) * 0.018f
                val y = p.y + vt * tt2 + (p.vy - vt) * decay
                val px = x * size.width; val py = y * size.height
                if (py > size.height + 30) continue
                translate(px, py) { rotate(Math.toDegrees((p.spin * tt2).toDouble()).toFloat(), Offset.Zero) { scale(cos(p.flip * tt2), 1f, Offset.Zero) {
                    val w = p.w * density / 2; val h = p.h * density / 2
                    if (p.circle) drawCircle(p.color.copy(alpha = fade), w / 2) else drawRect(p.color.copy(alpha = fade), Offset(-w / 2, -h / 2), Size(w, h))
                } } }
            }
        }
    }
}
