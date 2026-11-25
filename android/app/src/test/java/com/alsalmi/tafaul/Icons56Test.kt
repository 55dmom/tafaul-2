package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v4.9.6: iOS-style solid tiles, fill glyphs, Fluent emoji pictures, star rule. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class Icons56Test {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private fun at(tab: String, route: String? = null) { Nav.tab.value = tab; Nav.stack(tab).clear(); route?.let { Nav.stack(tab).add(Route(it)) } }

    @Test fun logic() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        // every home tile has a fill glyph, none is a sparkle
        for (b in HomeLayout.builtins) { assertTrue(b.id, Ico.hasFill(Sf.name(b.icon))); assertTrue(b.id, Sf.name(b.icon) !in setOf("sparkle", "star-four", "moon-stars")) }
        assertEquals("gift", HomeLayout.builtin("gratitude")!!.icon)
        assertTrue(IconStyle.solid); IconStyle.set(false); assertTrue(!IconStyle.solid); IconStyle.set(true); assertTrue(IconStyle.solid)
        Prefs.setStr("lang", "en"); assertEquals("Icon style", L("شكل الأيقونات")); assertEquals("Translucent", L("شفافة")); Prefs.setStr("lang", "ar")
        assertEquals("leaf", Ico.safe("sparkle")); assertEquals("leaf", Ico.safe(Sf.name("sparkles")))
        // emoji pictures
        assertNotNull(EmojiImg.key("❤️")); assertNotNull(EmojiImg.key("👍")); assertNotNull(EmojiImg.key("🔥")); assertNotNull(EmojiImg.key("🤲🏻"))
        assertEquals("1f90d", EmojiImg.key("✨"))          // star rule
        assertNull(EmojiImg.key("🧭"))                     // compass rose not bundled
        assertNotNull(EmojiImg.bitmap(EmojiImg.key("😍")!!))
        assertTrue(Emoji.hasEmoji("نِعم اليوم ✨"))
        for (k in App.ctx.assets.list("emoji")!!) assertNotNull(k, EmojiImg.bitmap(k.removeSuffix(".webp")))
        // colours = Apple system colours
        assertEquals(0xFF34C759.toInt(), IcoColors.solid("green").toArgb())
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        PhraseStore.set(Phrases.all.first { it.kind == Kind.dhikr })
        for ((lang, dark) in listOf(AppLang.ar to false, AppLang.ar to true, AppLang.en to false)) {
            val sfx = "_" + lang.code + (if (dark) "_dark" else "_light")
            at("home"); Shots.shot(rule, "i56_home$sfx", dark, lang) { MainTabs() }
        }
        // his iPhone's tile order, cards hidden so the tiles are on screen (side by side with his screenshot)
        HomeLayout.order = listOf("adhkar", "mushaf", "quit", "daily_goals", "duas", "prayer", "poems", "gratitude", "occasions", "report", "khatma", "tasbeeh", "qibla", "habits", "challenge", "fasting", "progress", "favorites", "widget_design", "settings", "contact")
        HomeLayout.hidden = setOf("contact")
        HomeLayout.hiddenCards = setOf("suggest", "prayer_card", "verse_card")
        for (dark in listOf(false, true)) { at("home"); Shots.shot(rule, "i56_tiles_ar" + (if (dark) "_dark" else "_light"), dark, AppLang.ar) { MainTabs() } }
        ThemeStore.pick(Palette.violet)
        at("home"); Shots.shot(rule, "i56_tiles_ar_violet", true, AppLang.ar) { MainTabs() }
        ThemeStore.pickAuto()
        // «شفافة» mode
        IconStyle.set(false)
        for (dark in listOf(false, true)) { at("home"); Shots.shot(rule, "i56_tint_ar" + (if (dark) "_dark" else "_light"), dark, AppLang.ar) { MainTabs() } }
        at("settings", "theme"); Shots.shot(rule, "i56_theme_tint_ar", false, AppLang.ar) { MainTabs() }
        IconStyle.set(true)
        at("settings", "theme"); Shots.shot(rule, "i56_theme_solid_ar", false, AppLang.ar) { MainTabs() }
        at("settings", "theme"); Shots.shot(rule, "i56_theme_solid_en", false, AppLang.en) { MainTabs() }
        HomeLayout.reset()
        // his own look: violet theme, dark
        ThemeStore.pick(Palette.violet)
        at("home"); Shots.shot(rule, "i56_home_ar_violet", true, AppLang.ar) { MainTabs() }
        ThemeStore.pickAuto()
        at("settings"); Shots.shot(rule, "i56_settings_ar_light", false, AppLang.ar) { MainTabs() }
        for (dark in listOf(false, true)) Shots.shot(rule, "i56_emoji" + (if (dark) "_dark" else "_light"), dark, AppLang.ar) {
            Column(Modifier.fillMaxSize().padding(16.dp).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("ذكرني: ❤️ قلب · 👍 لايك · 😍 عجبني", size = 20.sp)
                Txt("🔥 ٣ أيام · ✅ تم · 🎉 مبروك · 🏅 إنجاز", size = 20.sp)
                Txt("🤲 دعاء · 📿 تسبيح · 📖 قرآن · 🕌 مسجد · 🌙 الوتر", size = 20.sp)
                Txt("🌅 الصباح · ☀️ الضحى · 🛏️ النوم · 😴 · 💪 · 🎯 · 💧 · 🌿", size = 20.sp)
                Txt("نِعم اليوم ✨ (يظهر 🤍) · 🧭 (أيقونة) · 🇾🇪", size = 20.sp)
                Txt("⭐ 💝 🤍 💚 🎁 🤝 🙌 📚 🔒 🔄 ⚠️ 🌱 🐑 ⛰️ 🕊️", size = 26.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (e in listOf("🌱", "🕌", "🤲", "📚", "🚶", "🥗", "🧹", "💪")) TrkEmojiBadge(e) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (b in HomeLayout.builtins.take(12)) TileIcon(b.icon, b.color, 34.dp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (b in HomeLayout.builtins.drop(12)) TileIcon(b.icon, b.color, 34.dp)
                }
            }
        }
    }
}
