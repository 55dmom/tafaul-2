package com.alsalmi.tafaul

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** v4.6 vc46: «حول التطبيق» → «قنوات خاصة بالتطبيق» (app channels only, flags ON as on the server) and «تواصل مع المطور» (Telegram + email + Instagram, always). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class Contact46bTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun shots() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        Prefs.setBool("pf.done", true); Prefs.setBool("acct.welcomeDone", true)
        Prefs.setStr("lang", "ar")
        Remote.ensureLoaded()
        val cfg = RemoteConfig.parse("""{"ok":true,"flags":{"instagram_tafaulapp":true,"telegram_channel_tafaulapp":true,"youtube_tafaulapp":true}}""")
        assertNotNull(cfg)
        Remote.config.value = cfg!!
        assertNotNull(AppInfo.channelURL); assertNotNull(AppInfo.instagramURL); assertNotNull(AppInfo.youtubeURL)
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        Shots.shot(rule, "v46b_about_ar") { AboutScreen() }
        Shots.shot(rule, "v46b_dev_ar") { DeveloperScreen() }
    }
}
