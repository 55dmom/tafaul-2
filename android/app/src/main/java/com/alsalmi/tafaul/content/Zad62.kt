package com.alsalmi.tafaul

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// v5.0 «زاد اليوم» (his ask, Nov 2 2:43 PM): the «اسم اليوم» and «حديث اليوم» cards left the home screen; one home tile opens this
// screen with both cards (same content, share buttons kept) over the tasbeeh look (the same scene backgrounds, no ambient sound).
// The tile label is the UI key «زاد اليوم», so a content pack's "texts" can rename it per language without an update.
object Zad {
    const val TITLE = "زاد اليوم"
    /** The scene the tasbeeh would show now (no download, no sound). */
    fun scene(): TsbMedia.Shown = runCatching {
        val pk = TsbChoice.choose(TsbMedia.list(), TsbMedia.currentOccasions(), Prefs.str("tsb.lastbg"), TsbChoice.picked) { TsbMedia.ready(it) }
        pk.now?.let { TsbMedia.shown(it) }
    }.getOrNull() ?: TsbMedia.fallback
}

@Composable
fun ZadScreen(r: Route) {
    val shown = remember { Zad.scene() }
    val dark = TTheme.resolve(true)
    CompositionLocalProvider(LocalTT provides dark) {
        Box(Modifier.fillMaxSize().background(Color(0xFF05040C)).testTag("zad")) {
            if (!TsbUi.testNoBackground) TsbBackground(shown)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x33000000), Color(0xAA000000)))))
            Column(Modifier.fillMaxSize()) {
                TopBar(L(Zad.TITLE))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Spacer(Modifier.height(4.dp))
                    AsmaDayCard()
                    HadithDayCard()
                    Spacer(Modifier.height(TabBarSpace))
                }
            }
        }
    }
}
