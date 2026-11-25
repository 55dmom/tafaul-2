package com.alsalmi.tafaul

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import androidx.compose.foundation.background as androidx_background
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ServerShotsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    companion object {
        /** The live config of Oct 23 2026 (GET /v1/config?v=4.2&lang=ar) + a counter, two messages and a pack. */
        val LIVE = """{"ok":true,"server_time":"2026-10-23T16:30:47.923Z","show_counter":false,"messages":[{"id":20,"type":"alert","title":"كن بخير","body":"صلي على محمد","lang":"ar","starts_at":null,"ends_at":null}],"latest_version":{"version":"4.1","min_version":null,"update_note":"ختمتي","download_url":"https://tafaul.sites.tab.bot/tafaul.ipa","published_at":"2026-10-23T15:20:07.075Z","update_available":false,"update_required":false},"flags":{"glass_default":false,"show_counter_card":true,"show_notes":true,"show_qibla":true,"telegram_channel_tafaul_app":true},"home_order":["adhkar","mushaf","quit","daily_goals","duas","prayer","poems","gratitude","occasions","report","khatma","tasbeeh","qibla","habits","challenge","fasting","progress","favorites","widget_design","settings","notes"],"themes":{},"content_packs":[]}"""
        val PACK = """{"schema":1,"title":{"ar":"أحاديث مختارة","en":"Selected hadith"},
          "sections":[
            {"id":"hadith-pack","title":{"ar":"أحاديث في حسن الخلق","en":"Hadith on good character"},"intro":{"ar":"أحاديث صحيحة مع مصادرها.","en":"Authentic hadith with their sources."},"icon":"book.fill","color":"teal","item_type":"hadith","placement":"home",
             "items":[
               {"id":"h1","ar":"إِنَّ مِنْ أَخْيَرِكُمْ أَحْسَنَكُمْ خُلُقًا","source":"صحيح البخاري ٦٠٣٥","translations":{"en":"The best of you are those best in character."}},
               {"id":"h2","ar":"نص بلا مصدر","note":"should be dropped"},
               {"id":"q1","type":"quran","ar":"قُلْ هُوَ اللَّهُ أَحَدٌ","source":"الإخلاص"},
               {"id":"t1","type":"text","ar":"الكلمة الطيبة صدقة في كل بيت 🌿","note":{"ar":"نص تحفيزي","en":"A motivational text"}}
             ]},
            {"id":"morning-extra","title":"أذكار إضافية","placement":"morning","items":[{"id":"m1","ar":"سُبْحَانَ اللَّهِ وَبِحَمْدِهِ","source":"صحيح مسلم ٢٦٩٢","count":100}]},
            {"id":"poems-extra","title":"أبيات","placement":"poems","items":[{"id":"p1","ar":"وَمَا نَيْلُ المَطَالِبِ بِالتَّمَنِّي","poet":"أحمد شوقي"}]}
          ],
          "home":{"tiles":[{"id":"hadith","title":{"ar":"أحاديث","en":"Hadith"},"icon":"book.fill","color":"gold","action":"section:hadith-pack"}],
                  "cards":[{"id":"welcome-pack","title":{"ar":"محتوى جديد 🎉","en":"New content 🎉"},"body":{"ar":"أضفنا أحاديث في حسن الخلق.","en":"We added hadith on good character."},"icon":"sparkles","color":"violet","action":"section:hadith-pack","button":{"ar":"افتح","en":"Open"}}]},
          "texts":{"ترجمة تقريبية للمعنى، وليست طبق الأصل — المرجع هو النص العربي":{"ar":"x"}}}"""
    }

    @Test fun parsing() {
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val c = RemoteConfig.parse(LIVE)!!
        assertEquals(21, c.homeOrder.size); assertEquals("adhkar", c.homeOrder.first())
        assertNull("iOS latest_version must not become an Android update", c.latest)
        assertEquals("https://t.me/tafaul_app", c.info["telegram_channel_url"])
        assertTrue(c.flags["show_qibla"] == true)
        val withAndroid = RemoteConfig.parse(LIVE.replace("\"themes\":{}", "\"themes\":{},\"android_latest_version\":{\"version\":\"9.0\",\"download_url\":\"https://tafaul-android.sites.tab.bot/\"}"))!!
        assertTrue(withAndroid.latest!!.available); assertEquals("android_latest_version", withAndroid.androidField)
        val p = ServerPack.parse(PACK, "p")!!
        val s = p.sections.first { it.id == "hadith-pack" }
        assertEquals(listOf("h1", "t1"), s.items.map { it.id })   // no-source hadith and Qur'an item rejected
        assertTrue("locked key not overridable", p.texts.isEmpty())
        val st = ThemeResolver.resolve(mapOf("saudi-national" to "forced", "ramadan" to "optional"), false, emptyList())
        assertEquals("saudi-national", st.forced!!.id); assertEquals(Palette.saudi, st.forced!!.palette)
        assertTrue(st.forced!!.decor!!.band.any { it.image == "emblem_sa" }); assertFalse(st.forced!!.decor!!.band.any { it.image.contains("flag_sa") })
        assertEquals(listOf("ramadan"), st.options.map { it.id })
        assertEquals(11, OccasionTheme.all.size)
        assertTrue(OccasionTheme.all.all { it.name.size == 11 && it.cardTitle.size == 11 && it.cardBody.size == 11 })
        assertFalse(Backend.networkEnabled)
    }

    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Shots.Host() }
        App.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        assertFalse("no network in tests", Backend.networkEnabled)
        Prefs.setBool("showTr", true)

        // message banner + counter pill (info message, newest unseen)
        Remote.setConfigForTest(LIVE.replace("\"show_counter\":false", "\"show_counter\":true,\"user_count\":1284")
            .replace("\"messages\":[", "\"messages\":[{\"id\":21,\"type\":\"info\",\"title\":\"جديد في تفاؤل 🌿\",\"body\":\"أضفنا ختمتي ونِعم اليوم — جرّبها من الرئيسية.\",\"starts_at\":null,\"ends_at\":null},"))
        assertEquals(1284, Remote.userCount)
        Shots.shot(rule, "server_banner_counter_dark") {
            Screen(L("الرئيسية"), back = false) {
                Remote.userCount?.let { CounterPill(it, Modifier.align(Alignment.CenterHorizontally)) }
                ServerHomeCards("top")
            }
        }
        Shots.shot(rule, "server_banner_counter_light_en", dark = false, lang = AppLang.en) {
            Screen(L("الرئيسية"), back = false) {
                Remote.userCount?.let { CounterPill(it, Modifier.align(Alignment.CenterHorizontally)) }
                MessageBanner(RemoteMessage(22, "info", "New in Tafaul 🌿", "Khatma and daily blessings are here — try them from Home.", null, null)) {}
            }
        }
        // alert sheet
        val alert = RemoteMessage(20, "alert", "كن بخير", "صلي على محمد ﷺ", null, null)
        // (the modal sheet window is not captured by the decor-view snapshot: draw the same content on a sheet-like surface)
        val fakeSheet: @androidx.compose.runtime.Composable () -> Unit = {
            val t = tt()
            Box(Modifier.fillMaxSize()) {
                ThemedBackground {}
                Box(Modifier.fillMaxSize().androidx_background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f)))
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .androidx_background(if (t.dark) androidx.compose.ui.graphics.Color(0xFF15191F) else androidx.compose.ui.graphics.Color(0xFFF7F7F9), androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 40.dp)) { AlertSheetContent(alert) }
            }
        }
        Shots.shot(rule, "server_alert_sheet_dark") { fakeSheet() }
        Shots.shot(rule, "server_alert_sheet_light", dark = false) { fakeSheet() }

        // packs
        Remote.installForTest("hadith-pack", PACK, "مخصص")
        assertEquals(listOf("s:hadith"), Remote.packTiles().map { it.id })
        assertEquals(1, Extras.adhkar["sabah"]?.size); assertEquals(1, Extras.poetry.size)
        Shots.shot(rule, "server_section_dark") { ServerSectionScreen(Route("server_section", "hadith-pack")) }
        Shots.shot(rule, "server_section_light_en", dark = false, lang = AppLang.en) { ServerSectionScreen(Route("server_section", "hadith-pack")) }
        Shots.shot(rule, "server_packs_dark") { PacksScreen(Route("packs")) }
        Shots.shot(rule, "server_packs_light_en", dark = false, lang = AppLang.en) { PacksScreen(Route("packs")) }
        Shots.shot(rule, "server_settings_rows_dark") { Screen(L("الإعدادات"), back = false) { GCard { ServerSettingsRows() } ; ServerHomeCards("bottom") } }

        // occasion greeting card of a forced theme
        Remote.installed.value.forEach { Remote.delete(it.id) }
        Remote.setConfigForTest(LIVE.replace("\"themes\":{}", "\"themes\":{\"ramadan\":\"forced\"}"))
        assertEquals("ramadan", ThemeStore.forced?.id)
        Shots.shot(rule, "server_occasion_ramadan_dark") { Screen(L("الرئيسية"), back = false) { ServerHomeCards("top") } }
        Shots.shot(rule, "server_occasion_ramadan_light_en", dark = false, lang = AppLang.en) { Screen(L("الرئيسية"), back = false) { ServerHomeCards("top") } }
        Remote.setConfigForTest(LIVE.replace("\"themes\":{}", "\"themes\":{\"saudi-national\":\"forced\"}"))
        Shots.shot(rule, "server_occasion_saudi_light", dark = false) { Screen(L("الرئيسية"), back = false) { ServerHomeCards("top") } }
        Shots.shot(rule, "server_occasion_saudi_dark_en", lang = AppLang.en) { Screen(L("الرئيسية"), back = false) { ServerHomeCards("top") } }
        Remote.setConfigForTest(LIVE)
    }
}
