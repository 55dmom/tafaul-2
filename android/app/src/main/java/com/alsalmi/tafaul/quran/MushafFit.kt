package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Port of iOS App/MushafFit322.swift: every Mushaf page fits the screen.
// Each page is laid out at the largest Amiri Quran size (0.5 sp steps) whose height fits the page area, never above the
// user's own size (the cap). The size is found by measuring the SAME composable that is shown (SubcomposeLayout, so the
// measure is exact), first guesses by the square-root ratio then bisection, cached per page · area · cap · state.

object MushafFit {
    /** Fitted sizes; a negative value means "does not fit even at the floor" (translation pages only → scroll at the user's size). */
    val cache = HashMap<String, Float>()
    const val floor = 11f          // Arabic only
    const val floorTr = 16f        // with translation of meanings: below this, keep the user's size and scroll
    const val lineSpacing = 0.12f  // × size (Amiri Quran's own line is already ≈2.45 em tall)
    const val blockSpacing = 0.35f
    const val padH = 14            // dp
    const val padV = 4             // dp
    /** Every fitted result (page key → size) for the report / tests. */
    val log = LinkedHashMap<String, Float>()
}

/**
 * Lays [content] out at the fitted size. [key] identifies the page and everything but the available area (added here).
 * [content] must place its children in one Column-like block (it is measured with the full width, unbounded height).
 */
@Composable
fun MushafFitPage(key: String, cap: Float, floor: Float, scrollsAtUserSize: Boolean, modifier: Modifier = Modifier, content: @Composable (Float) -> Unit) {
    SubcomposeLayout(modifier.fillMaxSize().clipToBounds()) { cs ->
        val w = cs.maxWidth
        val h = cs.maxHeight
        val k = "$key|${w}x$h"
        val probe = Constraints(minWidth = w, maxWidth = w)
        fun heightAt(kk: Int): Int = subcompose("p$kk") { content(kk / 2f) }.sumOf { it.measure(probe).height }
        var fs = MushafFit.cache[k]
        if (fs == null) {
            val capK = maxOf(kotlin.math.floor(cap * 2).toInt(), 2)
            val floorK = minOf(kotlin.math.ceil(floor * 2).toInt(), capK)
            var lo = floorK - 1          // largest size known to fit (floorK-1 = none yet)
            var hi = capK + 1            // smallest size known not to fit
            var kk = capK
            var steps = 0
            var result: Float
            // v5.1.1 («علق»): showing/hiding the bars or the recitation player changes the height → every visible page was refitted
            // from scratch (5–7 full layouts of the page each, on the main thread). Start from this page's size at the old height.
            val seed = MushafFit.cache.entries.firstOrNull { it.key.startsWith("$key|${w}x") && it.value > 0 }
            val seedH = seed?.key?.substringAfterLast('x')?.toIntOrNull()
            if (seed != null && seedH != null && seedH > 0) kk = kotlin.math.floor(seed.value * 2 * kotlin.math.sqrt(h.toDouble() / seedH)).toInt().coerceIn(floorK, capK)
            val seeded = seed != null && seedH != null && seedH > 0
            while (true) {
                val ht = heightAt(kk)
                steps++
                val fits = ht <= h
                if (fits) lo = kk else hi = kk
                if (hi - lo <= 1) {
                    result = if (lo >= floorK) lo / 2f else -(if (scrollsAtUserSize) capK / 2f else floorK / 2f)
                    break
                }
                var next = (lo + hi) / 2
                if (seeded && steps == 1) next = if (fits) kk + 1 else kk - 1
                else if (!seeded && steps <= 2 && ht > 0) {
                    val est = kotlin.math.floor(kk * kotlin.math.sqrt(h.toDouble() / ht)).toInt()
                    next = if (fits) maxOf(est, lo + 1) else est
                }
                kk = next.coerceIn(lo + 1, hi - 1)
            }
            MushafFit.cache[k] = result
            MushafFit.log[k] = result
            fs = result
        }
        val size = fs
        if (size > 0) {
            val pl = subcompose("show") { content(size) }.map { it.measure(probe) }
            layout(w, h) { var y = 0; pl.forEach { it.place(0, y); y += it.height } }
        } else {
            val pl = subcompose("scroll") { ScrollingPage { content(-size) } }.map { it.measure(Constraints.fixed(w, h)) }
            layout(w, h) { pl.forEach { it.place(0, 0) } }
        }
    }
}

/** Only with translation of meanings on: the page cannot fit legibly, so it scrolls — and says so («تكملة الصفحة»). */
@Composable
private fun ScrollingPage(content: @Composable () -> Unit) {
    val st = rememberScrollState()
    val t = tt()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(st)) { content() }
        val more = st.maxValue > 0 && st.value < st.maxValue - 12
        if (more) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    .background(if (t.dark) Color(0xE61C2128) else Color(0xEBFFFFFF), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PIcon("caret-down", t.fg, 13.dp); Spacer(Modifier.width(4.dp))
                Txt(L("تكملة الصفحة"), size = 12.sp, weight = FontWeight.Bold)
            }
        }
    }
}
