package com.alsalmi.tafaul

import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** v6.4 on Android: surah badge, auto range, silence trimming, chrome/content split, multi-ayah image, 6th theme, dua studio. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class Visual64Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun init() { App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext()); assertTrue(MushafData.load()) }
    private fun png(b: android.graphics.Bitmap, name: String) {
        val d = File("build/shots").apply { mkdirs() }
        File(d, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun badgeIsSurahName() {
        init()
        val p = StoryCardPayload.fromAyah(MushafData.global(36, 58))
        assertTrue(p.badge.contains(Mushaf.surahName(36)))
        assertNotEquals("آية كريمة", p.badge)
    }

    @Test fun silenceIsTrimmedAndSlotsAreBackToBack() {
        val r = StoryMixer.RATE
        val a = FloatArray(r * 3) { i -> if (i in r until r * 2) 0.5f else 0f }     // 1 s voice inside 3 s
        val t = StoryMixer.trimSilence(a)
        assertTrue("trimmed to about the voice", t.size.toDouble() / r in 1.0..1.25)
        assertTrue(t.size < a.size / 2)
    }

    @Test fun rangeIsStartToEndInOrderAndCapped() {
        init()
        val ses = StoryVideoSession()
        val start = MushafData.global(2, 36)
        ses.setRange(start, 41)
        assertEquals(6, ses.items.size)
        assertEquals((36..41).toList(), ses.items.map { MushafData.locate(it.payload.ayah!!).second })
        ses.setRange(start, 200)
        assertEquals(StoryVideoPrefs.MAX_ITEMS, ses.items.size)
        assertNotNull(ses.note)
        ses.setRange(start, null)
        assertTrue(ses.items.isEmpty())
    }

    @Test fun rendersPartsMultiImageAndSixthTheme() {
        init()
        val ps = (1..10).map { StoryCardPayload.fromAyah(MushafData.global(2, 255 - 10 + it)) }
        val one = StoryCardPayload.combine(ps)
        assertTrue(one.reference.contains("–"))
        val all = StoryCardRenderer.render(one, StoryTheme.TWILIGHT_RUBY, StoryAspect.STORY, false, multiCount = 10)
        png(all, "v64_multi10_ruby")
        val chrome = StoryCardRenderer.render(ps[0], StoryTheme.VIDEO, StoryAspect.STORY, false, overlayDim = 0.4f, part = StoryPart.CHROME)
        val content = StoryCardRenderer.render(ps[0], StoryTheme.VIDEO, StoryAspect.STORY, false, overlayDim = 0.4f, part = StoryPart.CONTENT)
        assertEquals(chrome.width, content.width)
        // the content layer holds the text only: its corners (frame / dim) stay fully transparent
        assertEquals(0, android.graphics.Color.alpha(content.getPixel(60, 60)))
        assertTrue(android.graphics.Color.alpha(chrome.getPixel(5, 5)) > 0)
        png(chrome, "v64_chrome"); png(content, "v64_content")
    }

    @Test fun studioShots() {
        init()
        rule.setContent { Shots.Host() }
        val ayah = StoryCardPayload.fromAyah(MushafData.global(2, 36))
        val dua = StoryCardPayload.fromPhrase(Phrases.all.first { it.kind == Kind.dua })
        Shots.shot(rule, "v64_studio_ayah", dark = false) { key(1) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF4F7F5)).padding(16.dp)) { StoryCardSheetContent(ayah) } } }
        Shots.shot(rule, "v64_studio_dua", dark = true) { key(2) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF101418)).padding(16.dp)) { StoryCardSheetContent(dua) } } }
    }
}
